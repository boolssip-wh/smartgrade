package com.swu.smartgrade.user.application;

import com.swu.smartgrade.common.api.BusinessException;
import com.swu.smartgrade.common.security.AuthPrincipal;
import com.swu.smartgrade.user.api.dto.NotificationEnabledRequest;
import com.swu.smartgrade.user.api.dto.NotificationChannelRequest;
import com.swu.smartgrade.user.api.dto.NotificationChannelView;
import com.swu.smartgrade.user.domain.Teacher;
import com.swu.smartgrade.user.domain.TeacherNotificationChannel;
import com.swu.smartgrade.user.domain.TeacherNotificationChannelRepository;
import com.swu.smartgrade.user.domain.TeacherRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;

@Service
public class NotificationChannelApplicationService {
    private final TeacherNotificationChannelRepository channels;
    private final TeacherRepository teachers;

    public NotificationChannelApplicationService(TeacherNotificationChannelRepository channels,
                                                 TeacherRepository teachers) {
        this.channels = channels;
        this.teachers = teachers;
    }

    @Transactional(readOnly = true)
    public NotificationChannelView getFor(AuthPrincipal principal) {
        requireTeacher(principal);
        return view(principal.userId());
    }

    @Transactional
    public NotificationChannelView saveFor(AuthPrincipal principal, NotificationChannelRequest request) {
        requireTeacher(principal);
        if (!teachers.existsById(principal.userId())) {
            // B1 统一异常示例：找不到教师时抛 BusinessException，由公共异常处理器返回 40400。
            throw BusinessException.notFound("教师账号不存在");
        }
        TeacherNotificationChannel channel = channels.findById(principal.userId())
                .orElseGet(() -> {
                    TeacherNotificationChannel created = new TeacherNotificationChannel();
                    created.setTeacherId(principal.userId());
                    return created;
                });
        String normalizedContact = normalizeContact(request.contact());
        if (normalizedContact.contains("@")) {
            throw BusinessException.badRequest("绑定或更换邮箱须先获取邮箱验证码，请通过邮箱验证流程完成");
        }
        boolean contactChanged = channel.getContact() == null
                || !normalizedContact.equals(channel.getContact());
        channel.setContact(normalizedContact);
        if (channel.getPhone() == null) {
            channel.setPhone(channel.getContact());
        }
        // 首次绑定或更换邮箱后默认开启，之后由教师通过开关单独控制。
        channel.setSmsEnabled(contactChanged || Boolean.TRUE.equals(request.enabled()));
        channel.setUpdatedAt(LocalDateTime.now());
        channels.save(channel);
        return view(principal.userId());
    }

    @Transactional
    public NotificationChannelView setEnabledFor(AuthPrincipal principal,
                                                 NotificationEnabledRequest request) {
        requireTeacher(principal);
        TeacherNotificationChannel channel = channels.findById(principal.userId())
                .filter(item -> item.getContact() != null && !item.getContact().isBlank())
                .orElseThrow(() -> BusinessException.badRequest("请先绑定邮箱"));
        channel.setSmsEnabled(Boolean.TRUE.equals(request.enabled()));
        channel.setUpdatedAt(LocalDateTime.now());
        channels.save(channel);
        return view(principal.userId());
    }

    @Transactional(readOnly = true)
    public NotificationChannelView view(Long teacherId) {
        Teacher teacher = teachers.findById(teacherId).orElse(null);
        String email = teacher == null ? null : teacher.getEmail();
        return channels.findById(teacherId)
                .map(channel -> {
                    String contact = email != null && !email.isBlank()
                            ? email
                            : (channel.getContact() == null ? channel.getPhone() : channel.getContact());
                    boolean bound = contact != null && !contact.isBlank();
                    return new NotificationChannelView(
                            teacherId,
                            bound,
                            email,
                            mask(contact),
                            channel.isSmsEnabled(),
                            channel.getUpdatedAt() == null ? null
                                    : channel.getUpdatedAt().atZone(ZoneId.systemDefault()).toOffsetDateTime());
                })
                .orElseGet(() -> {
                    boolean bound = email != null && !email.isBlank();
                    return new NotificationChannelView(teacherId, bound, email,
                            mask(email), bound, null);
                });
    }

    @Transactional(readOnly = true)
    public RawChannel raw(Long teacherId) {
        Teacher teacher = teachers.findById(teacherId).orElse(null);
        String email = teacher == null ? null : teacher.getEmail();
        return channels.findById(teacherId)
                .map(channel -> new RawChannel(true, channel.isSmsEnabled(),
                        email != null && !email.isBlank()
                                ? email
                                : (channel.getContact() == null ? channel.getPhone() : channel.getContact())))
                .orElseGet(() -> email != null && !email.isBlank()
                        ? new RawChannel(true, true, email)
                        : new RawChannel(false, false, null));
    }

    @Transactional
    public NotificationChannelView bindVerifiedEmail(Long teacherId, String rawEmail) {
        String email = EmailPolicy.normalize(rawEmail);
        Teacher teacher = teachers.findById(teacherId)
                .orElseThrow(() -> BusinessException.notFound("教师账号不存在"));
        // 正式上线启用“一邮箱一账号”时取消下面注释，并同时启用
        // V5__teacher_email_and_login_lock.sql 中注释掉的唯一索引。
        /*
        if (!email.equals(teacher.getEmail()) && teachers.existsByEmail(email)) {
            throw BusinessException.conflict("该邮箱已绑定其他账号，请更换邮箱");
        }
        */
        teacher.setEmail(email);
        teachers.save(teacher);
        TeacherNotificationChannel channel = channels.findById(teacherId)
                .orElseGet(() -> {
                    TeacherNotificationChannel created = new TeacherNotificationChannel();
                    created.setTeacherId(teacherId);
                    return created;
                });
        channel.setContact(email);
        channel.setPhone(email);
        channel.setSmsEnabled(true);
        channel.setUpdatedAt(LocalDateTime.now());
        channels.save(channel);
        return view(teacherId);
    }

    private String normalizeContact(String value) {
        String contact = value == null ? "" : value.replaceAll("\\s+", "");
        if (contact.contains("@")) {
            return EmailPolicy.normalize(contact);
        }
        if (contact.startsWith("+86")) {
            contact = contact.substring(3);
        } else if (contact.startsWith("86") && contact.length() == 13) {
            contact = contact.substring(2);
        }
        if (!contact.matches("1[3-9]\\d{9}")) {
            // B1 统一异常示例：输入格式错误时返回 40000，而不是由 Controller 手写错误 JSON。
            throw BusinessException.badRequest("请输入有效的手机号或邮箱");
        }
        return contact;
    }

    private String mask(String contact) {
        if (contact == null || contact.isBlank()) return null;
        if (contact.contains("@")) {
            int at = contact.indexOf('@');
            String local = contact.substring(0, at);
            String shown = local.length() <= 2 ? local : local.substring(0, 2);
            return shown + "***" + contact.substring(at);
        }
        if (contact.length() != 11) return null;
        return contact.substring(0, 3) + "****" + contact.substring(7);
    }

    private void requireTeacher(AuthPrincipal principal) {
        if (!principal.isTeacher()) {
            throw BusinessException.forbidden("仅教师可以配置任务通知");
        }
    }

    public record RawChannel(boolean bound, boolean enabled, String contact) {
    }
}
