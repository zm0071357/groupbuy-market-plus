package groupbuy.market.plus.test.unit.mall;

import groupbuy.market.plus.domain.mall.adapter.repository.MallAccessRepository;
import groupbuy.market.plus.domain.mall.model.entity.MallConnectionEntity;
import groupbuy.market.plus.domain.mall.model.valobj.MallNotificationConfigVO;
import groupbuy.market.plus.domain.mall.model.valobj.MallScope;
import groupbuy.market.plus.domain.mall.service.MallAccessService;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

public class MallAccessUnitTest {

    private final MallAccessRepository repository = mock(MallAccessRepository.class);
    private final MallAccessService service = new MallAccessService();

    public MallAccessUnitTest() {
        ReflectionTestUtils.setField(service, "repository", repository);
    }

    @Test
    public void credentialsAreIssuedOnceAndOnlyTheirHashIsStored() {
        doAnswer(call -> {
            String digest = call.getArgument(1);
            when(repository.findActiveMallIdByCredentialHash(digest)).thenReturn("mall-a");
            when(repository.findMallIdByCredentialHash(digest)).thenReturn("mall-a");
            return null;
        }).when(repository).register(any(MallConnectionEntity.class), anyString());
        String token = service.register(MallScope.EXTERNAL, "mall-a", "试点商城", null, null).token();
        assertTrue(token.matches("[A-Za-z0-9_-]{32}"));
        assertEquals("mall-a", service.authenticate(token));
        assertEquals("mall-a", service.authenticateExistingTrade(token));

        when(repository.rotateCredential(eq(MallScope.EXTERNAL), isNull(), eq("mall-a"), anyString())).thenAnswer(call -> {
            reset(repository);
            String digest = call.getArgument(3);
            assertNotEquals(token, digest);
            assertTrue(digest.matches("[a-f0-9]{64}"));
            when(repository.findActiveMallIdByCredentialHash(digest)).thenReturn("mall-a");
            when(repository.findMallIdByCredentialHash(digest)).thenReturn("mall-a");
            return true;
        });
        String replacement = service.rotateCredential(MallScope.EXTERNAL, null, "mall-a").token();
        assertTrue(replacement.matches("[A-Za-z0-9_-]{32}"));
        assertNotEquals(token, replacement);
        assertEquals("mall-a", service.authenticate(replacement));
        assertEquals("mall-a", service.authenticateExistingTrade(replacement));
        assertEquals(ResponseCodeEnum.E0043.getCode(), assertThrows(AppException.class, () -> service.authenticate(token)).getCode());
        assertEquals(ResponseCodeEnum.E0043.getCode(),
                assertThrows(AppException.class, () -> service.authenticateExistingTrade(token)).getCode());
    }

    @Test
    public void replayOfAnOnboardingApplicationDoesNotReturnASecondCredential() {
        String applicationId = "d1ce5d52-8225-4030-b2fd-a8201bc365a5";
        String callback = "https://mall.example.com/group-buy";
        when(repository.registerOnboarding(any(MallConnectionEntity.class), anyString(), eq(applicationId)))
                .thenReturn(true);
        String token = service.registerOnboarding(applicationId, "mall-a", "试点商城", callback).token();
        assertTrue(token.matches("[A-Za-z0-9_-]{32}"));

        when(repository.findByOnboardingId(applicationId))
                .thenReturn(new MallConnectionEntity("mall-a", "试点商城", true, callback));
        assertNull(service.registerOnboarding(applicationId, "mall-a", "试点商城", callback).token());
        assertEquals(ResponseCodeEnum.INDEX_EXCEPTION.getCode(),
                assertThrows(AppException.class, () ->
                        service.registerOnboarding(applicationId, "mall-b", "试点商城", callback)).getCode());
        verify(repository, times(1)).registerOnboarding(any(MallConnectionEntity.class), anyString(), eq(applicationId));
    }

    @Test
    public void onboardingCanRegisterWithoutAnApplicationWebhook() {
        String registrationId = "d1ce5d52-8225-4030-b2fd-a8201bc365a5";
        when(repository.registerOnboarding(any(MallConnectionEntity.class), anyString(), eq(registrationId)))
                .thenReturn(true);
        assertNotNull(service.registerOnboarding(registrationId, "mall-a", "试点商城", null).token());
        verify(repository).registerOnboarding(
                argThat(mall -> mall.enabled() && mall.callbackUrl() == null), anyString(), eq(registrationId));
    }

    @Test
    public void onboardingAllocatesATenDigitIdAndRetriesIfThatIdIsOccupied() {
        String applicationId = "d1ce5d52-8225-4030-b2fd-a8201bc365a5";
        when(repository.registerOnboarding(any(MallConnectionEntity.class), anyString(), eq(applicationId)))
                .thenReturn(false, true);

        var issued = service.registerOnboarding(applicationId, null, "试点商城", null);

        ArgumentCaptor<MallConnectionEntity> mall = ArgumentCaptor.forClass(MallConnectionEntity.class);
        verify(repository, times(2)).registerOnboarding(mall.capture(), anyString(), eq(applicationId));
        assertTrue(mall.getAllValues().stream().allMatch(value -> value.mallId().matches("[1-9][0-9]{9}")));
        assertEquals(mall.getValue().mallId(), issued.mallId());
        assertTrue(issued.token().matches("[A-Za-z0-9_-]{32}"));
    }

    @Test
    public void concurrentOnboardingReplayReturnsTheAlreadyAllocatedIdWithoutIssuingACredential() {
        String applicationId = "d1ce5d52-8225-4030-b2fd-a8201bc365a5";
        when(repository.findByOnboardingId(applicationId)).thenReturn(null,
                new MallConnectionEntity("1234567890", "试点商城", true, null));

        var replay = service.registerOnboarding(applicationId, null, "试点商城", null);

        assertEquals("1234567890", replay.mallId());
        assertNull(replay.token());
        verify(repository, times(1)).registerOnboarding(any(MallConnectionEntity.class), anyString(), eq(applicationId));
    }

    @Test
    public void onboardingReturnsARetryableFailureWhenRandomIdAllocationExhaustsItsAttempts() {
        String applicationId = "d1ce5d52-8225-4030-b2fd-a8201bc365a5";
        assertEquals(ResponseCodeEnum.UN_ERROR.getCode(), assertThrows(AppException.class,
                () -> service.registerOnboarding(applicationId, null, "试点商城", null)).getCode());
        verify(repository, times(8)).registerOnboarding(any(MallConnectionEntity.class), anyString(), eq(applicationId));
    }

    @Test
    public void onboardingConflictDistinguishesOtherRegistrationsFromDisabledReplay() {
        String applicationId = "d1ce5d52-8225-4030-b2fd-a8201bc365a5";
        String callback = "https://mall.example.com/group-buy";
        assertEquals(ResponseCodeEnum.E0054.getCode(), assertThrows(AppException.class,
                () -> service.registerOnboarding(applicationId, "mall-a", "试点商城", callback)).getCode());
        when(repository.findByOnboardingId(applicationId))
                .thenReturn(new MallConnectionEntity("mall-a", "试点商城", false, callback));
        assertEquals(ResponseCodeEnum.INDEX_EXCEPTION.getCode(), assertThrows(AppException.class,
                () -> service.registerOnboarding(applicationId, "mall-a", "试点商城", callback)).getCode());
    }

    @Test
    public void internalRegistrationRequiresADeveloperAndLeavesNotificationUnconfigured() {
        var config = new MallNotificationConfigVO("MQ", null, null, null);
        var manualRoute = new MallNotificationConfigVO("MQ", null, "mall.events", "mall-a.trade");
        assertEquals(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode(), assertThrows(AppException.class,
                () -> service.register(MallScope.INTERNAL, "mall-a", "内部商城", config, null)).getCode());
        assertEquals(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode(), assertThrows(AppException.class,
                () -> service.register(MallScope.INTERNAL, "mall-a", "内部商城", manualRoute, 42L)).getCode());
        assertEquals(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode(), assertThrows(AppException.class,
                () -> service.register(MallScope.EXTERNAL, "mall-a", "外部商城", null, 42L)).getCode());
        verifyNoInteractions(repository);

        assertEquals(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode(), assertThrows(AppException.class,
                () -> service.register(MallScope.INTERNAL, "mall-a", "内部商城", config, 42L)).getCode());
        assertEquals(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode(), assertThrows(AppException.class,
                () -> service.register(MallScope.INTERNAL, "mall-a", "内部商城",
                        new MallNotificationConfigVO("HTTP", "https://mall.example.com/notify", null, null), 42L)).getCode());
        assertNotNull(service.register(MallScope.INTERNAL, "mall-a", "内部商城", null, 42L).token());
        verify(repository).register(argThat(mall -> mall.scope() == MallScope.INTERNAL
                && Long.valueOf(42).equals(mall.ownerAccountId())
                && mall.callbackUrl() == null
                && mall.notificationConfig().equals(new MallNotificationConfigVO(
                        "HTTP", null, null, null))), anyString());
    }

    @Test
    public void internalMqDoesNotUseAReservedOrLegacyExchange() {
        var config = new MallNotificationConfigVO("MQ", null, null, null);
        ReflectionTestUtils.setField(service, "legacyExchange", "legacy.exchange");
        for (String invalid : new String[]{"amq.topic", "legacy.exchange", " "}) {
            ReflectionTestUtils.setField(service, "internalMqExchange", invalid);
            assertEquals(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode(), assertThrows(AppException.class,
                    () -> service.updateProfile(MallScope.INTERNAL, 42L, "mall-a", "内部商城", config)).getCode());
        }
        verifyNoInteractions(repository);
    }

    @Test
    public void invalidCredentialOrCallbackIsRejectedBeforeRepositoryAccess() {
        assertEquals(ResponseCodeEnum.E0043.getCode(),
                assertThrows(AppException.class, () -> service.authenticate("admin-token")).getCode());
        assertEquals(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode(),
                assertThrows(AppException.class, () -> service.registerOnboarding("d1ce5d52-8225-4030-b2fd-a8201bc365a5", "mall-a", "试点商城", "http://mall.example.com/hooks")).getCode());
        assertEquals(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode(),
                assertThrows(AppException.class, () -> service.registerOnboarding("d1ce5d52-8225-4030-b2fd-a8201bc365a5", "mall-a", "试点商城", "https://user@mall.example.com/hooks")).getCode());
        verifyNoInteractions(repository);
    }
}
