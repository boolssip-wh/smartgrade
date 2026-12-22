package com.swu.smartgrade.user.config;

import com.swu.smartgrade.user.application.PasswordHasher;
import com.swu.smartgrade.user.domain.Teacher;
import com.swu.smartgrade.user.domain.TeacherNotificationChannel;
import com.swu.smartgrade.user.domain.TeacherNotificationChannelRepository;
import com.swu.smartgrade.user.domain.TeacherRepository;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DemoUserInitializerTest {
    @Test
    void restartPreservesChangedEmailAndDisabledNotificationSwitch() throws Exception {
        TeacherRepository teachers = mock(TeacherRepository.class);
        TeacherNotificationChannelRepository channels = mock(TeacherNotificationChannelRepository.class);
        Map<String, Teacher> demoTeachers = Map.of(
                "teacher1", teacher(1L, "teacher1", "new-teacher@qq.com"),
                "assistant1", teacher(2L, "assistant1", "3865327010@qq.com"));

        when(teachers.findByAccount(anyString()))
                .thenAnswer(invocation -> Optional.ofNullable(demoTeachers.get(invocation.getArgument(0))));
        when(channels.findById(anyLong())).thenAnswer(invocation ->
                Optional.of(disabledChannel((Long) invocation.getArgument(0))));

        new DemoUserInitializer().seedUsers(teachers, channels).run();

        assertThat(demoTeachers.values()).extracting(Teacher::getEmail)
                .containsExactlyInAnyOrder(
                        "new-teacher@qq.com",
                        "3865327010@qq.com");
        verify(teachers, never()).save(any());
        verify(channels, never()).save(any());
    }

    private Teacher teacher(Long id, String account, String email) {
        Teacher teacher = new Teacher();
        teacher.setTeacherId(id);
        teacher.setAccount(account);
        teacher.setStatus("ACTIVE");
        teacher.setEmail(email);
        teacher.setFailedLoginAttempts(0);
        String salt = PasswordHasher.newSalt();
        teacher.setPasswordSalt(salt);
        teacher.setPasswordHash(PasswordHasher.hash("Teach2026", salt));
        return teacher;
    }

    private TeacherNotificationChannel disabledChannel(Long teacherId) {
        TeacherNotificationChannel channel = new TeacherNotificationChannel();
        channel.setTeacherId(teacherId);
        channel.setContact("existing@qq.com");
        channel.setPhone("existing@qq.com");
        channel.setSmsEnabled(false);
        return channel;
    }
}
