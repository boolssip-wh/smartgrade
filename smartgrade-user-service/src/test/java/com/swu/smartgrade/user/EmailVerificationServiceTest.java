package com.swu.smartgrade.user;

import com.swu.smartgrade.common.api.ApiResponse;
import com.swu.smartgrade.user.api.dto.RegistrationCodeRequest;
import com.swu.smartgrade.user.application.EmailVerificationService;
import com.swu.smartgrade.user.domain.EmailVerificationCode;
import com.swu.smartgrade.user.domain.EmailVerificationCodeRepository;
import com.swu.smartgrade.user.domain.TeacherRepository;
import com.swu.smartgrade.user.infrastructure.client.NotificationClient;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EmailVerificationServiceTest {
    @Test
    void sameEmailCanIssueIndependentCodesForDifferentAccountsAndCodeIsNotStoredPlain() {
        List<EmailVerificationCode> store = new ArrayList<>();
        EmailVerificationCodeRepository codes = mock(EmailVerificationCodeRepository.class);
        TeacherRepository teachers = mock(TeacherRepository.class);
        NotificationClient notifications = mock(NotificationClient.class);
        when(teachers.findByAccount(any())).thenReturn(Optional.empty());
        when(codes.save(any())).thenAnswer(invocation -> {
            EmailVerificationCode item = invocation.getArgument(0);
            for (int index = 0; index < store.size(); index++) {
                if (store.get(index).getCodeId().equals(item.getCodeId())) {
                    store.set(index, item);
                    return item;
                }
            }
            store.add(item);
            return item;
        });
        when(codes.findByEmailAndPurposeAndTargetAccountAndUsedFalseOrderByCreatedAtDesc(
                any(), any(), any())).thenAnswer(invocation -> store.stream()
                .filter(item -> item.getEmail().equals(invocation.getArgument(0)))
                .filter(item -> item.getPurpose().equals(invocation.getArgument(1)))
                .filter(item -> item.getTargetAccount().equals(invocation.getArgument(2)))
                .filter(item -> !item.getUsed())
                .toList());
        when(codes.findTopByEmailAndPurposeAndTargetAccountOrderByCreatedAtDesc(
                any(), any(), any())).thenAnswer(invocation -> store.stream()
                .filter(item -> item.getEmail().equals(invocation.getArgument(0)))
                .filter(item -> item.getPurpose().equals(invocation.getArgument(1)))
                .filter(item -> item.getTargetAccount().equals(invocation.getArgument(2)))
                .findFirst());
        when(notifications.sendVerificationCode(any())).thenAnswer(invocation -> {
            NotificationClient.MailRequest request = invocation.getArgument(0);
            return ApiResponse.ok(new NotificationClient.MailResult("MOCKED", request.code()), "test");
        });
        var service = new EmailVerificationService(codes, teachers, notifications);

        var first = service.sendRegistrationCode(new RegistrationCodeRequest("accountone", "same@qq.com"));
        var second = service.sendRegistrationCode(new RegistrationCodeRequest("accounttwo", "same@qq.com"));

        assertThat(first.demoCode()).matches("\\d{6}");
        assertThat(second.demoCode()).matches("\\d{6}");
        assertThat(store).hasSize(2);
        assertThat(store.get(0).getCodeHash()).isNotEqualTo(first.demoCode());
        assertThat(store).extracting(EmailVerificationCode::getTargetAccount)
                .containsExactly("accountone", "accounttwo");

        service.verify("same@qq.com", EmailVerificationService.REGISTER,
                first.demoCode(), null, "accountone");
        assertThat(store.get(0).getUsed()).isTrue();
        assertThat(store.get(1).getUsed()).isFalse();
    }
}
