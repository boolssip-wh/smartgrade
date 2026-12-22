package com.swu.smartgrade.notification;

import com.swu.smartgrade.common.api.ApiResponse;
import com.swu.smartgrade.common.event.DomainEvent;
import com.swu.smartgrade.notification.application.SmsDispatchService;
import com.swu.smartgrade.notification.domain.SmsDelivery;
import com.swu.smartgrade.notification.domain.SmsDeliveryRepository;
import com.swu.smartgrade.notification.infrastructure.client.NotificationChannelClient;
import com.swu.smartgrade.notification.api.dto.VerificationCodeMailRequest;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SmsDispatchServiceTest {
    @Test
    void mockGatewayRecordsOnlyMaskedTarget() {
        FakeDeliveries store = new FakeDeliveries();
        var service = service("13800138000", store);

        var view = service.test(1L);

        assertThat(view.status()).isEqualTo("MOCKED");
        assertThat(view.targetMasked()).isEqualTo("138****8000");
        assertThat(store.items).hasSize(1);
        assertThat(store.items.get(0).getTargetMasked()).isEqualTo("138****8000");
        assertThat(store.items.get(0).getMessage()).doesNotContain("13800138000");
    }

    @Test
    void gradingFailureEndEventAlsoProducesAnEmailRecord() {
        FakeDeliveries store = new FakeDeliveries();
        var service = service("teacher@qq.com", store);

        service.dispatch(new DomainEvent("evt-failed", "grading.failed", 1L, "B1",
                "识别结束", "部分答卷需要人工处理。"));

        assertThat(store.items).hasSize(1);
        assertThat(store.items.get(0).getEventType()).isEqualTo("grading.failed");
        assertThat(store.items.get(0).getStatus()).isEqualTo("MOCKED");
    }

    @Test
    void verificationCodeMailReturnsDemoCodeOnlyForMockAndDoesNotPersistPlainCode() {
        FakeDeliveries store = new FakeDeliveries();
        var service = service("teacher@qq.com", store);

        var response = service.sendVerificationCode(
                new VerificationCodeMailRequest(1L, "teacher@qq.com", "123456", "REGISTER"));

        assertThat(response.status()).isEqualTo("MOCKED");
        assertThat(response.demoCode()).isEqualTo("123456");
        assertThat(store.items).hasSize(1);
        assertThat(store.items.get(0).getMessage()).doesNotContain("123456");
        assertThat(store.items.get(0).getEventType()).isEqualTo("email.code.register");
    }

    private SmsDispatchService service(String contact, FakeDeliveries store) {
        NotificationChannelClient channelClient = (NotificationChannelClient) Proxy.newProxyInstance(
                NotificationChannelClient.class.getClassLoader(), new Class<?>[]{NotificationChannelClient.class},
                (proxy, method, arguments) -> ApiResponse.ok(
                        new NotificationChannelClient.Channel(true, true, contact), "test"));
        return new SmsDispatchService(channelClient, store.repository(), "service-token", "mock", "",
                "smtp.qq.com", 465, "", "", "");
    }

    private static class FakeDeliveries {
        final List<SmsDelivery> items = new ArrayList<>();

        SmsDeliveryRepository repository() {
            return (SmsDeliveryRepository) Proxy.newProxyInstance(
                    SmsDeliveryRepository.class.getClassLoader(), new Class<?>[]{SmsDeliveryRepository.class},
                    (proxy, method, arguments) -> switch (method.getName()) {
                        case "existsByTeacherIdAndEventId" -> items.stream()
                                .anyMatch(item -> arguments[0].equals(item.getTeacherId())
                                        && arguments[1].equals(item.getEventId()));
                        case "save" -> {
                            SmsDelivery delivery = (SmsDelivery) arguments[0];
                            items.add(delivery);
                            yield delivery;
                        }
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
        }
    }
}
