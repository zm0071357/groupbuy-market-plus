package groupbuy.ops.cases.shop.onboarding;

import groupbuy.ops.cases.shop.onboarding.impl.ShopNotificationCaseService;
import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopNotificationDeliveryPort;
import groupbuy.ops.domain.shop.onboarding.adapter.repository.IShopNotificationRepository;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopNotificationChannelEnum;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopNotificationVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

class ShopNotificationCaseServiceTest {

    private final IShopNotificationRepository repository = mock(IShopNotificationRepository.class);
    private final IShopNotificationDeliveryPort delivery = mock(IShopNotificationDeliveryPort.class);
    private final ShopNotificationCaseService service = new ShopNotificationCaseService();

    @BeforeEach
    void configure() {
        ReflectionTestUtils.setField(service, "notifications", repository);
        ReflectionTestUtils.setField(service, "delivery", delivery);
    }

    @Test
    void mailFailureDoesNotStopCallbackAndOnlyReschedulesMail() {
        ShopNotificationVO email = task(1, ShopNotificationChannelEnum.EMAIL, 0);
        ShopNotificationVO callback = task(2, ShopNotificationChannelEnum.CALLBACK, 0);
        when(repository.due(any(), eq(8), eq(20))).thenReturn(List.of(email, callback));
        when(repository.claim(eq(1L), anyString(), any(), any(), eq(0), eq(8))).thenReturn(true);
        when(repository.claim(eq(2L), anyString(), any(), any(), eq(0), eq(8))).thenReturn(true);
        doThrow(new IllegalStateException()).when(delivery).send(email);

        service.retryDue();

        verify(repository).fail(eq(1L), anyString(), any(), eq(false), any());
        verify(delivery).send(callback);
        verify(repository).succeed(eq(2L), anyString(), any());
    }

    @Test
    void taskWithNoLeaseIsNotSentAndFinalFailureEndsRetries() {
        ShopNotificationVO owned = task(1, ShopNotificationChannelEnum.EMAIL, 1);
        ShopNotificationVO last = task(2, ShopNotificationChannelEnum.CALLBACK, 7);
        when(repository.due(any(), eq(8), eq(20))).thenReturn(List.of(owned, last));
        when(repository.claim(eq(2L), anyString(), any(), any(), eq(7), eq(8))).thenReturn(true);
        doThrow(new IllegalStateException()).when(delivery).send(last);

        service.retryDue();

        verify(delivery, never()).send(owned);
        verify(repository).fail(eq(2L), anyString(), any(), eq(true), any());
    }

    @Test
    void lastAttemptWithLostWritebackCanReplayTheSameEvent() {
        ShopNotificationVO callback = task(2, ShopNotificationChannelEnum.CALLBACK, 7);
        when(repository.due(any(), eq(8), eq(20))).thenReturn(List.of(callback));
        when(repository.claim(eq(2L), anyString(), any(), any(), eq(7), eq(8))).thenReturn(true);
        when(repository.succeed(eq(2L), anyString(), any()))
                .thenThrow(new IllegalStateException("状态写回失败")).thenReturn(true);

        service.retryDue();
        service.retryDue();

        verify(delivery, times(2)).send(callback);
        verify(repository, never()).fail(eq(2L), anyString(), any(), eq(true), any());
    }

    private ShopNotificationVO task(long id, ShopNotificationChannelEnum channel, int attempts) {
        return new ShopNotificationVO(id, "stable-event", 10, 2, "mall-a", "shop-01",
                21L, "书店", "shop@example.test", "OPENED", null, channel, attempts, Instant.EPOCH);
    }
}
