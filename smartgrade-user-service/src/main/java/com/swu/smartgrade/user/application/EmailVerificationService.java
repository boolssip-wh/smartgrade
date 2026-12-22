package com.swu.smartgrade.user.application;

import com.swu.smartgrade.common.api.BusinessException;
import com.swu.smartgrade.common.security.AuthPrincipal;
import com.swu.smartgrade.user.api.dto.PasswordResetCodeRequest;
import com.swu.smartgrade.user.api.dto.RegistrationCodeRequest;
import com.swu.smartgrade.user.api.dto.VerificationCodeResponse;
import com.swu.smartgrade.user.domain.EmailVerificationCode;
import com.swu.smartgrade.user.domain.EmailVerificationCodeRepository;
import com.swu.smartgrade.user.domain.Teacher;
import com.swu.smartgrade.user.domain.TeacherRepository;
import com.swu.smartgrade.user.infrastructure.client.NotificationClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class EmailVerificationService {
    public static final String REGISTER = "REGISTER";
    public static final String PASSWORD_RESET = "PASSWORD_RESET";
    public static final String CHANGE_EMAIL = "CHANGE_EMAIL";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final EmailVerificationCodeRepository codes;
    private final TeacherRepository teachers;
    private final NotificationClient notifications;

    public EmailVerificationService(EmailVerificationCodeRepository codes,
                                    TeacherRepository teachers,
                                    NotificationClient notifications) {
        this.codes = codes;
        this.teachers = teachers;
        this.notifications = notifications;
    }

    @Transactional
    public VerificationCodeResponse sendRegistrationCode(RegistrationCodeRequest request) {
        if (teachers.findByAccount(request.username()).isPresent()) {
            throw BusinessException.conflict("账号已存在，请直接登录或更换账号");
        }
        return issue(EmailPolicy.normalize(request.email()), REGISTER, null, request.username());
    }

    @Transactional
    public VerificationCodeResponse sendPasswordResetCode(PasswordResetCodeRequest request) {
        String email = EmailPolicy.normalize(request.email());
        Teacher teacher = teachers.findByAccount(request.account()).orElse(null);
        if (teacher == null || teacher.getEmail() == null || !email.equals(teacher.getEmail())) {
            // 不向调用方暴露账号与邮箱是否匹配。
            return new VerificationCodeResponse(true, 300, null);
        }
        return issue(email, PASSWORD_RESET, teacher.getTeacherId(), teacher.getAccount());
    }

    @Transactional
    public VerificationCodeResponse sendEmailChangeCode(AuthPrincipal principal, String rawEmail) {
        if (principal == null || !principal.isTeacher()) {
            throw BusinessException.forbidden("仅教师可以更换绑定邮箱");
        }
        return issue(EmailPolicy.normalize(rawEmail), CHANGE_EMAIL,
                principal.userId(), principal.username());
    }

    @Transactional
    public void verify(String rawEmail, String purpose, String code,
                       Long teacherId, String targetAccount) {
        String email = EmailPolicy.normalize(rawEmail);
        EmailVerificationCode latest = codes
                .findByEmailAndPurposeAndTargetAccountAndUsedFalseOrderByCreatedAtDesc(
                        email, purpose, targetAccount)
                .stream()
                .filter(item -> teacherId == null || teacherId.equals(item.getTeacherId()))
                .findFirst()
                .orElseThrow(() -> BusinessException.badRequest("验证码不存在，请先获取邮箱验证码"));
        if (!latest.getUsed() && latest.getExpiresAt().isBefore(LocalDateTime.now())) {
            latest.setUsed(true);
            codes.save(latest);
            throw BusinessException.badRequest("验证码已过期，请重新获取");
        }
        if (latest.getAttempts() >= 5) {
            latest.setUsed(true);
            codes.save(latest);
            throw BusinessException.badRequest("验证码错误次数过多，请重新获取");
        }
        if (!PasswordHasher.matches(code, latest.getCodeSalt(), latest.getCodeHash())) {
            latest.setAttempts(latest.getAttempts() + 1);
            if (latest.getAttempts() >= 5) {
                latest.setUsed(true);
            }
            codes.save(latest);
            throw BusinessException.badRequest(latest.getUsed()
                    ? "验证码错误次数过多，请重新获取" : "邮箱验证码错误");
        }
        latest.setUsed(true);
        codes.save(latest);
    }

    private VerificationCodeResponse issue(String email, String purpose,
                                           Long teacherId, String targetAccount) {
        LocalDateTime now = LocalDateTime.now();
        codes.findTopByEmailAndPurposeAndTargetAccountOrderByCreatedAtDesc(
                email, purpose, targetAccount).ifPresent(latest -> {
            if (latest.getCreatedAt() != null && latest.getCreatedAt().plusSeconds(60).isAfter(now)) {
                throw BusinessException.badRequest("验证码发送过于频繁，请60秒后再试");
            }
        });
        codes.findByEmailAndPurposeAndTargetAccountAndUsedFalseOrderByCreatedAtDesc(
                email, purpose, targetAccount).forEach(item -> {
                    item.setUsed(true);
                    codes.save(item);
                });
        String rawCode = String.format("%06d", RANDOM.nextInt(1_000_000));
        EmailVerificationCode record = new EmailVerificationCode();
        record.setCodeId("EC" + UUID.randomUUID().toString().replace("-", "")
                .substring(0, 16).toUpperCase());
        record.setEmail(email);
        record.setPurpose(purpose);
        record.setTargetAccount(targetAccount);
        record.setTeacherId(teacherId);
        String salt = PasswordHasher.newSalt();
        record.setCodeSalt(salt);
        record.setCodeHash(PasswordHasher.hash(rawCode, salt));
        record.setExpiresAt(now.plusMinutes(5));
        record.setAttempts(0);
        record.setUsed(false);
        record.setCreatedAt(now);
        codes.save(record);

        NotificationClient.MailResult result;
        try {
            var response = notifications.sendVerificationCode(
                    new NotificationClient.MailRequest(teacherId, email, rawCode, purpose));
            result = response == null ? null : response.data();
        } catch (Exception ex) {
            result = null;
        }
        if (result == null || "FAILED".equals(result.status())) {
            record.setUsed(true);
            codes.save(record);
            throw BusinessException.unavailable("验证码邮件发送失败，请稍后重试");
        }
        return new VerificationCodeResponse(true, 300,
                "MOCKED".equals(result.status()) ? result.demoCode() : null);
    }
}
