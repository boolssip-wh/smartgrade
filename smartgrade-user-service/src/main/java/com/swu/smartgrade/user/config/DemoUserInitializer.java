package com.swu.smartgrade.user.config;

import com.swu.smartgrade.user.application.PasswordHasher;
import com.swu.smartgrade.user.domain.Teacher;
import com.swu.smartgrade.user.domain.TeacherNotificationChannel;
import com.swu.smartgrade.user.domain.TeacherNotificationChannelRepository;
import com.swu.smartgrade.user.domain.TeacherRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDateTime;
import java.util.List;

@Configuration
public class DemoUserInitializer {
    private static final String DEMO_EMAIL = "3865327010@qq.com";
    private static final List<DemoAccount> DEMO_ACCOUNTS = List.of(
            new DemoAccount(1L, "teacher1", "李超", "TEACHER", "Teach2026"),
            new DemoAccount(2L, "assistant1", "周助教", "ASSISTANT", "Assist2026"));

    @Bean
    CommandLineRunner seedUsers(TeacherRepository repository,
                                TeacherNotificationChannelRepository channels) {
        return args -> {
            for (DemoAccount demo : DEMO_ACCOUNTS) {
                Teacher teacher = repository.findByAccount(demo.account()).orElse(null);
                if (teacher == null) {
                    teacher = teacher(demo.accountId(), demo.account(), demo.name(), demo.role(), demo.password());
                    repository.save(teacher);
                } else if (PasswordHasher.matches("123456",
                        teacher.getPasswordSalt(), teacher.getPasswordHash())) {
                    // 只升级仍使用初始演示密码的账号，不覆盖用户后来修改的密码。
                    teacher.setPasswordHash(PasswordHasher.hash("Teach2026", teacher.getPasswordSalt()));
                    repository.save(teacher);
                }
                ensureDemoBinding(teacher, repository, channels);
            }
        };
    }

    private void ensureDemoBinding(Teacher teacher, TeacherRepository repository,
                                   TeacherNotificationChannelRepository channels) {
        if (teacher.getEmail() == null || teacher.getEmail().isBlank()) {
            teacher.setEmail(DEMO_EMAIL);
            repository.save(teacher);
        }
        TeacherNotificationChannel channel = channels.findById(teacher.getTeacherId()).orElse(null);
        if (channel == null || channel.getContact() == null || channel.getContact().isBlank()) {
            if (channel == null) {
                channel = new TeacherNotificationChannel();
                channel.setTeacherId(teacher.getTeacherId());
            }
            channel.setPhone(DEMO_EMAIL);
            channel.setContact(DEMO_EMAIL);
            channel.setSmsEnabled(true);
            channel.setUpdatedAt(LocalDateTime.now());
            channels.save(channel);
        }
    }

    private Teacher teacher(Long id, String account, String name, String role, String password) {
        Teacher teacher = new Teacher();
        teacher.setTeacherId(id);
        teacher.setAccount(account);
        teacher.setDisplayName(name);
        teacher.setRole(role);
        teacher.setStatus("ACTIVE");
        teacher.setEmail(DEMO_EMAIL);
        teacher.setFailedLoginAttempts(0);
        teacher.setLockedUntil(null);
        String salt = PasswordHasher.newSalt();
        teacher.setPasswordSalt(salt);
        teacher.setPasswordHash(PasswordHasher.hash(password, salt));
        teacher.setCreatedAt(LocalDateTime.now());
        return teacher;
    }

    private record DemoAccount(Long accountId, String account, String name, String role, String password) {
    }
}
