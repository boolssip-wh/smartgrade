package com.swu.smartgrade.user.application;

import com.swu.smartgrade.common.api.BusinessException;
import com.swu.smartgrade.common.security.JwtService;
import com.swu.smartgrade.user.api.dto.CurrentUserResponse;
import com.swu.smartgrade.user.api.dto.LoginRequest;
import com.swu.smartgrade.user.api.dto.LoginResponse;
import com.swu.smartgrade.user.api.dto.PasswordResetCodeRequest;
import com.swu.smartgrade.user.api.dto.PasswordResetRequest;
import com.swu.smartgrade.user.api.dto.RegistrationCodeRequest;
import com.swu.smartgrade.user.api.dto.RegisterRequest;
import com.swu.smartgrade.user.api.dto.RegisterResponse;
import com.swu.smartgrade.user.api.dto.VerificationCodeResponse;
import com.swu.smartgrade.user.domain.Teacher;
import com.swu.smartgrade.user.domain.TeacherNotificationChannel;
import com.swu.smartgrade.user.domain.TeacherNotificationChannelRepository;
import com.swu.smartgrade.user.domain.TeacherRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.Duration;

@Service
public class AuthApplicationService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final TeacherRepository teacherRepository;
    private final JwtService jwtService;
    private final EmailVerificationService verificationService;
    private final TeacherNotificationChannelRepository notificationChannels;

    public AuthApplicationService(TeacherRepository teacherRepository, JwtService jwtService,
                                  EmailVerificationService verificationService,
                                  TeacherNotificationChannelRepository notificationChannels) {
        this.teacherRepository = teacherRepository;
        this.jwtService = jwtService;
        this.verificationService = verificationService;
        this.notificationChannels = notificationChannels;
    }

    public LoginResponse login(LoginRequest request) {
        if (request == null || request.username() == null || request.username().isBlank()) {
            throw BusinessException.unauthorized("账号或密码错误");
        }
        Teacher teacher = teacherRepository.findByAccount(request.username())
                .orElseThrow(() -> new BusinessException(40401, 404, "账号未注册，请先注册"));
        LocalDateTime now = LocalDateTime.now();
        boolean hadFailedState = teacher.getLockedUntil() != null
                || (teacher.getFailedLoginAttempts() != null && teacher.getFailedLoginAttempts() > 0);
        if (teacher.getLockedUntil() != null && teacher.getLockedUntil().isAfter(now)) {
            long seconds = Math.max(1, Duration.between(now, teacher.getLockedUntil()).getSeconds());
            throw new BusinessException(42301, 423,
                    "账号已锁定，请在" + seconds + "秒后重试或通过邮箱找回密码");
        }
        if (teacher.getLockedUntil() != null) {
            teacher.setLockedUntil(null);
            teacher.setFailedLoginAttempts(0);
        }
        if (request.password() == null || request.password().isBlank()
                || !"ACTIVE".equals(teacher.getStatus())
                || !PasswordHasher.matches(request.password(), teacher.getPasswordSalt(), teacher.getPasswordHash())) {
            int attempts = (teacher.getFailedLoginAttempts() == null
                    ? 0 : teacher.getFailedLoginAttempts()) + 1;
            teacher.setFailedLoginAttempts(attempts);
            if (attempts >= 3) {
                teacher.setFailedLoginAttempts(3);
                teacher.setLockedUntil(now.plusMinutes(1));
                teacherRepository.save(teacher);
                throw new BusinessException(42301, 423,
                        "密码连续错误3次，账号已锁定1分钟；可通过邮箱找回密码立即解锁");
            }
            teacherRepository.save(teacher);
            int remaining = 3 - attempts;
            throw BusinessException.unauthorized("账号或密码错误，还可尝试" + remaining + "次");
        }
        if (hadFailedState) {
            teacher.setFailedLoginAttempts(0);
            teacher.setLockedUntil(null);
            teacherRepository.save(teacher);
        }
        if (!teacher.getPasswordHash().startsWith("$2")) {
            teacher.setPasswordHash(PasswordHasher.hash(request.password(), teacher.getPasswordSalt()));
            teacherRepository.save(teacher);
        }
        String token = jwtService.issue(teacher.getTeacherId(), teacher.getAccount(),
                teacher.getDisplayName(), teacher.getRole());
        return new LoginResponse(token, teacher.getRole(), jwtService.expiresAt(token),
                teacher.getTeacherId(), teacher.getDisplayName());
    }

    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        if (!request.password().equals(request.confirmPassword())) {
            throw BusinessException.badRequest("两次输入的密码不一致");
        }
        if (teacherRepository.findByAccount(request.username()).isPresent()) {
            throw BusinessException.conflict("账号已存在，请更换账号或直接登录");
        }
        String email = EmailPolicy.normalize(request.email());
        verificationService.verify(email, EmailVerificationService.REGISTER,
                request.emailCode(), null, request.username());
        // 正式上线启用“一邮箱一账号”时取消下面注释，并同时启用
        // V5__teacher_email_and_login_lock.sql 中注释掉的唯一索引。
        /*
        if (teacherRepository.existsByEmail(email)) {
            throw BusinessException.conflict("该邮箱已绑定其他账号，请更换邮箱");
        }
        */
        Teacher teacher = new Teacher();
        long id;
        do {
            // 保持在网关身份头允许的 18 位正整数范围内。
            id = RANDOM.nextLong(100_000_000_000_000_000L, 1_000_000_000_000_000_000L);
        } while (teacherRepository.existsById(id));
        teacher.setTeacherId(id);
        teacher.setAccount(request.username());
        teacher.setDisplayName(request.displayName());
        teacher.setRole(request.role());
        teacher.setStatus("ACTIVE");
        teacher.setEmail(email);
        teacher.setFailedLoginAttempts(0);
        teacher.setLockedUntil(null);
        String salt = PasswordHasher.newSalt();
        teacher.setPasswordSalt(salt);
        teacher.setPasswordHash(PasswordHasher.hash(request.password(), salt));
        teacher.setCreatedAt(LocalDateTime.now());
        try {
            teacherRepository.saveAndFlush(teacher);
        } catch (DataIntegrityViolationException ex) {
            throw BusinessException.conflict("账号已存在，请更换账号或直接登录");
        }
        TeacherNotificationChannel channel = new TeacherNotificationChannel();
        channel.setTeacherId(teacher.getTeacherId());
        channel.setPhone(email);
        channel.setContact(email);
        channel.setSmsEnabled(true);
        channel.setUpdatedAt(LocalDateTime.now());
        notificationChannels.save(channel);
        return new RegisterResponse(teacher.getTeacherId(), teacher.getAccount(), teacher.getDisplayName());
    }

    public VerificationCodeResponse sendRegistrationCode(RegistrationCodeRequest request) {
        return verificationService.sendRegistrationCode(request);
    }

    public VerificationCodeResponse sendPasswordResetCode(PasswordResetCodeRequest request) {
        return verificationService.sendPasswordResetCode(request);
    }

    @Transactional
    public void resetPassword(PasswordResetRequest request) {
        if (!request.newPassword().equals(request.confirmPassword())) {
            throw BusinessException.badRequest("两次输入的新密码不一致");
        }
        String email = EmailPolicy.normalize(request.email());
        Teacher teacher = teacherRepository.findByAccount(request.account())
                .orElseThrow(() -> BusinessException.badRequest("账号与绑定邮箱不匹配"));
        if (teacher.getEmail() == null || !email.equals(teacher.getEmail())) {
            throw BusinessException.badRequest("账号与绑定邮箱不匹配");
        }
        verificationService.verify(email, EmailVerificationService.PASSWORD_RESET,
                request.code(), teacher.getTeacherId(), teacher.getAccount());
        String salt = PasswordHasher.newSalt();
        teacher.setPasswordSalt(salt);
        teacher.setPasswordHash(PasswordHasher.hash(request.newPassword(), salt));
        teacher.setFailedLoginAttempts(0);
        teacher.setLockedUntil(null);
        teacherRepository.save(teacher);
    }

    public CurrentUserResponse me(Long teacherId, String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw BusinessException.unauthorized("请提供 Bearer 令牌");
        }
        Teacher teacher = find(teacherId);
        return new CurrentUserResponse(teacher.getTeacherId(), teacher.getDisplayName(),
                teacher.getAccount(), teacher.getRole(), teacher.getDisplayName(),
                jwtService.expiresAt(authorization.substring(7)));
    }

    public Teacher find(Long teacherId) {
        return teacherRepository.findById(teacherId)
                .orElseThrow(() -> BusinessException.notFound("教师不存在"));
    }
}
