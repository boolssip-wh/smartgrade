package com.swu.smartgrade.user;

import com.swu.smartgrade.common.api.BusinessException;
import com.swu.smartgrade.common.security.JwtService;
import com.swu.smartgrade.user.api.dto.LoginRequest;
import com.swu.smartgrade.user.api.dto.RegisterRequest;
import com.swu.smartgrade.user.application.AuthApplicationService;
import com.swu.smartgrade.user.application.EmailVerificationService;
import com.swu.smartgrade.user.application.PasswordHasher;
import com.swu.smartgrade.user.domain.Teacher;
import com.swu.smartgrade.user.domain.TeacherNotificationChannelRepository;
import com.swu.smartgrade.user.domain.TeacherRepository;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class RegistrationAndLoginTest {
    @Test
    void thirdWrongPasswordLocksAccountForOneMinute() {
        FakeTeachers store = new FakeTeachers();
        Teacher teacher = new Teacher();
        teacher.setTeacherId(1L);
        teacher.setAccount("teacher1");
        teacher.setDisplayName("李超");
        teacher.setStatus("ACTIVE");
        teacher.setPasswordSalt(PasswordHasher.newSalt());
        teacher.setPasswordHash(PasswordHasher.hash("Teach2026", teacher.getPasswordSalt()));
        store.items.put("teacher1", teacher);
        AuthApplicationService service = service(store);

        String[] expectedMessages = {
                "账号或密码错误，还可尝试2次",
                "账号或密码错误，还可尝试1次"
        };
        String[] wrongPasswords = {"111", "Teacher2"};
        for (int index = 0; index < wrongPasswords.length; index++) {
            String expectedMessage = expectedMessages[index];
            String wrongPassword = wrongPasswords[index];
            assertThatThrownBy(() -> service.login(new LoginRequest("teacher1", wrongPassword)))
                    .isInstanceOf(BusinessException.class)
                    .hasMessage(expectedMessage)
                    .extracting(ex -> ((BusinessException) ex).getHttpStatus()).isEqualTo(401);
        }
        assertThatThrownBy(() -> service.login(new LoginRequest("teacher1", "123456789012345678901")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("账号已锁定1分钟")
                .extracting(ex -> ((BusinessException) ex).getHttpStatus()).isEqualTo(423);
        assertThat(store.items.get("teacher1").getLockedUntil()).isNotNull();
        assertThatThrownBy(() -> service.login(new LoginRequest("unknown1", "111")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("账号未注册，请先注册")
                .extracting(ex -> ((BusinessException) ex).getCode()).isEqualTo(40401);

        assertThatThrownBy(() -> service.login(new LoginRequest("teacher1", "Teach2026")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("账号已锁定")
                .extracting(ex -> ((BusinessException) ex).getHttpStatus()).isEqualTo(423);

        store.items.get("teacher1").setLockedUntil(LocalDateTime.now().minusSeconds(1));
        int savesBeforeRecovery = store.saves;
        assertThat(service.login(new LoginRequest("teacher1", "Teach2026")).name()).isEqualTo("李超");
        assertThat(store.saves).isEqualTo(savesBeforeRecovery + 1);
        assertThat(store.items.get("teacher1").getFailedLoginAttempts()).isZero();
        assertThat(store.items.get("teacher1").getLockedUntil()).isNull();
    }

    @Test
    void registrationEnforcesPasswordRulesAndCreatesTeacherOrAssistant() {
        var validator = Validation.buildDefaultValidatorFactory().getValidator();
        assertThat(validator.validate(new RegisterRequest("newteacher", "新老师", "111", "111",
                "123456@qq.com", "123456", "TEACHER")))
                .anySatisfy(v -> assertThat(v.getPropertyPath().toString()).isEqualTo("password"));
        assertThat(validator.validate(new RegisterRequest("newteacher", "Teacher", "Teach2026", "Teach2026",
                "123456@qq.com", "123456", "TEACHER")))
                .anySatisfy(v -> assertThat(v.getPropertyPath().toString()).isEqualTo("displayName"));
        assertThat(validator.validate(new RegisterRequest("newteacher", "这是一个超过十个字的姓名", "Teach2026", "Teach2026",
                "123456@qq.com", "123456", "TEACHER")))
                .anySatisfy(v -> assertThat(v.getPropertyPath().toString()).isEqualTo("displayName"));
        assertThat(validator.validate(new RegisterRequest("newteacher", "一二三四五六七八九十", "Teach2026", "Teach2026",
                "123456@qq.com", "123456", "TEACHER")))
                .isEmpty();
        assertThat(validator.validate(new RegisterRequest("newteacher", "新老师", "Teach2026", "Teach2026",
                "123456@qq.com", "123456", "ADMIN")))
                .anySatisfy(v -> assertThat(v.getPropertyPath().toString()).isEqualTo("role"));

        FakeTeachers store = new FakeTeachers();
        var result = service(store).register(
                new RegisterRequest("newteacher", "新老师", "Teach2026", "Teach2026",
                        "123456@qq.com", "123456", "TEACHER"));
        Teacher saved = store.items.get("newteacher");
        assertThat(result.username()).isEqualTo("newteacher");
        assertThat(result.teacherId()).isBetween(100_000_000_000_000_000L, 999_999_999_999_999_999L);
        assertThat(saved.getRole()).isEqualTo("TEACHER");
        assertThat(PasswordHasher.matches("Teach2026", saved.getPasswordSalt(), saved.getPasswordHash())).isTrue();
        assertThat(saved.getEmail()).isEqualTo("123456@qq.com");
        service(store).register(new RegisterRequest("newassistant", "新助教", "Teach2026", "Teach2026",
                "123456@qq.com", "123456", "ASSISTANT"));
        assertThat(store.items.get("newassistant").getRole()).isEqualTo("ASSISTANT");
    }

    @Test
    void duplicateAccountAndMismatchedConfirmationDoNotCreateUser() {
        FakeTeachers store = new FakeTeachers();
        store.items.put("teacher1", new Teacher());
        AuthApplicationService service = service(store);

        assertThatThrownBy(() -> service.register(
                new RegisterRequest("teacher1", "新老师", "Teach2026", "Teach2026",
                        "123456@qq.com", "123456", "TEACHER")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("账号已存在");
        assertThatThrownBy(() -> service.register(
                new RegisterRequest("newteacher", "新老师", "Teach2026", "Other2026",
                        "123456@qq.com", "123456", "TEACHER")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("不一致");
        assertThat(store.saves).isZero();
    }

    private AuthApplicationService service(FakeTeachers store) {
        return new AuthApplicationService(store.repository(),
                new JwtService("smartgrade-platform-demo-secret-key-2026-change-me", 8),
                mock(EmailVerificationService.class),
                mock(TeacherNotificationChannelRepository.class));
    }

    private static class FakeTeachers {
        final Map<String, Teacher> items = new HashMap<>();
        int saves;

        TeacherRepository repository() {
            return (TeacherRepository) Proxy.newProxyInstance(
                    TeacherRepository.class.getClassLoader(), new Class<?>[]{TeacherRepository.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "findByAccount" -> Optional.ofNullable(items.get(args[0]));
                        case "existsById" -> items.values().stream()
                                .anyMatch(item -> args[0].equals(item.getTeacherId()));
                        case "save", "saveAndFlush" -> {
                            Teacher teacher = (Teacher) args[0];
                            items.put(teacher.getAccount(), teacher);
                            saves++;
                            yield teacher;
                        }
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
        }
    }
}
