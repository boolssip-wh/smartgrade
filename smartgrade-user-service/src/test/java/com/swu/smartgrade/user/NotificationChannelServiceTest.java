package com.swu.smartgrade.user;

import com.swu.smartgrade.common.security.AuthPrincipal;
import com.swu.smartgrade.user.api.dto.NotificationChannelRequest;
import com.swu.smartgrade.user.api.dto.NotificationEnabledRequest;
import com.swu.smartgrade.user.application.NotificationChannelApplicationService;
import com.swu.smartgrade.user.domain.TeacherNotificationChannel;
import com.swu.smartgrade.user.domain.TeacherNotificationChannelRepository;
import com.swu.smartgrade.user.domain.Teacher;
import com.swu.smartgrade.user.domain.TeacherRepository;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NotificationChannelServiceTest {
    @Test
    void bindsChinaMobileNumberAndOnlyReturnsMaskedValue() {
        FakeChannels store = new FakeChannels();
        TeacherNotificationChannel channel = channel(1L, "13800000000", false);
        store.items.put(1L, channel);
        var service = service(store);

        var view = service.saveFor(principal(),
                new NotificationChannelRequest("+8613800138000", true));

        assertThat(view.bound()).isTrue();
        assertThat(view.enabled()).isTrue();
        assertThat(view.maskedPhone()).isEqualTo("138****8000");
        assertThat(store.items.get(1L).getContact()).isEqualTo("13800138000");
    }

    @Test
    void rejectsInvalidPhoneWithoutPersistingIt() {
        FakeChannels store = new FakeChannels();
        var service = service(store);
        assertThatThrownBy(() -> service.saveFor(principal(),
                new NotificationChannelRequest("12345", true)))
                .hasMessageContaining("手机号");
        assertThat(store.saves).isZero();
    }

    @Test
    void firstEmailBindingDefaultsToEnabledEvenIfRequestSaysFalse() {
        FakeChannels store = new FakeChannels();
        var service = service(store);

        var view = service.bindVerifiedEmail(1L, "Teacher@QQ.com");

        assertThat(view.bound()).isTrue();
        assertThat(view.enabled()).isTrue();
        assertThat(view.maskedPhone()).isEqualTo("te***@qq.com");
        assertThat(store.items.get(1L).getContact()).isEqualTo("teacher@qq.com");
        assertThat(store.items.get(1L).isSmsEnabled()).isTrue();
    }

    @Test
    void boundTeacherCanTurnReminderOffAndOnSeparatelyFromBinding() {
        FakeChannels store = new FakeChannels();
        store.items.put(1L, channel(1L, "teacher@qq.com", true));
        var service = service(store);

        assertThat(service.setEnabledFor(principal(), new NotificationEnabledRequest(false)).enabled()).isFalse();
        assertThat(service.setEnabledFor(principal(), new NotificationEnabledRequest(true)).enabled()).isTrue();
    }

    @Test
    void changingBoundEmailAutomaticallyTurnsReminderBackOn() {
        FakeChannels store = new FakeChannels();
        TeacherNotificationChannel channel = channel(1L, "old@qq.com", false);
        store.items.put(1L, channel);
        var service = service(store);

        var view = service.bindVerifiedEmail(1L, "new@qq.com");

        assertThat(view.enabled()).isTrue();
        assertThat(channel.getContact()).isEqualTo("new@qq.com");
    }

    private AuthPrincipal principal() {
        return new AuthPrincipal(1L, "teacher1", "李超", "TEACHER");
    }

    private NotificationChannelApplicationService service(FakeChannels store) {
        return new NotificationChannelApplicationService(store.channelRepository(), store.teacherRepository());
    }

    private TeacherNotificationChannel channel(Long teacherId, String contact, boolean enabled) {
        TeacherNotificationChannel channel = new TeacherNotificationChannel();
        channel.setTeacherId(teacherId);
        channel.setPhone(contact);
        channel.setContact(contact);
        channel.setSmsEnabled(enabled);
        channel.setUpdatedAt(LocalDateTime.now());
        return channel;
    }

    private static class FakeChannels {
        final Map<Long, TeacherNotificationChannel> items = new HashMap<>();
        Teacher teacher = new Teacher();
        int saves;

        FakeChannels() {
            teacher.setTeacherId(1L);
            teacher.setAccount("teacher1");
        }

        TeacherNotificationChannelRepository channelRepository() {
            return (TeacherNotificationChannelRepository) Proxy.newProxyInstance(
                    TeacherNotificationChannelRepository.class.getClassLoader(),
                    new Class<?>[]{TeacherNotificationChannelRepository.class},
                    (proxy, method, arguments) -> switch (method.getName()) {
                        case "findById" -> Optional.ofNullable(items.get(arguments[0]));
                        case "save" -> {
                            TeacherNotificationChannel channel = (TeacherNotificationChannel) arguments[0];
                            items.put(channel.getTeacherId(), channel);
                            saves++;
                            yield channel;
                        }
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
        }

        TeacherRepository teacherRepository() {
            return (TeacherRepository) Proxy.newProxyInstance(
                    TeacherRepository.class.getClassLoader(), new Class<?>[]{TeacherRepository.class},
                    (proxy, method, arguments) -> switch (method.getName()) {
                        case "existsById" -> true;
                        case "findById" -> Optional.of(teacher);
                        case "save" -> {
                            teacher = (Teacher) arguments[0];
                            yield teacher;
                        }
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
        }
    }
}
