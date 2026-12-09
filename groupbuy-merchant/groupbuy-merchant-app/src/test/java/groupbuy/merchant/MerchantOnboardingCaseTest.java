package groupbuy.merchant;

import groupbuy.merchant.cases.onboarding.MerchantOnboardingCase;
import groupbuy.merchant.domain.onboarding.adapter.port.OpsOnboardingPort;
import groupbuy.merchant.domain.onboarding.adapter.repository.SubmissionKeyRepository;
import groupbuy.merchant.domain.onboarding.model.valobj.ApplicationDetailsVO;
import groupbuy.merchant.types.MerchantException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MerchantOnboardingCaseTest {

    private final MerchantOnboardingCase onboarding = new MerchantOnboardingCase();
    private final SubmissionKeyRepository keys = mock(SubmissionKeyRepository.class);
    private final OpsOnboardingPort ops = mock(OpsOnboardingPort.class);
    private final UUID browserSubmission = UUID.fromString("68ae670f-9411-4b0c-8c1a-a50a32a60e2f");
    private final ApplicationDetailsVO details =
            new ApplicationDetailsVO("测试商城", "https://mall.example.com/callback", "张三", "merchant@example.com");

    @BeforeEach
    void assemble() {
        ReflectionTestUtils.setField(onboarding, "keys", keys);
        ReflectionTestUtils.setField(onboarding, "ops", ops);
    }

    @Test
    void repeatedSubmissionUsesSameBackendKeyAndAuthenticatedActor() {
        when(keys.getOrCreate(42L, browserSubmission)).thenReturn("server-key");
        onboarding.submit(42L, browserSubmission.toString(), details);
        onboarding.submit(42L, browserSubmission.toString(), details);
        verify(ops, times(2)).submit(42L, "server-key", details);
    }

    @Test
    void invalidInputIsRejectedBeforeCreatingKeyOrCallingOps() {
        assertThrows(MerchantException.class, () -> onboarding.submit(42L, "invalid", details));
        assertThrows(MerchantException.class, () -> onboarding.submit(42L, null, details));
        assertThrows(MerchantException.class, () -> onboarding.submit(42L, browserSubmission.toString(),
                new ApplicationDetailsVO("测试商城", "http://mall.example.com", "张三", "merchant@example.com")));
        assertThrows(MerchantException.class, () -> onboarding.resubmit(42L, 19L, null, details));
        assertThrows(MerchantException.class, () -> onboarding.updateCallback(42L, 19L, -1L, details.callbackUrl()));
        verifyNoInteractions(keys, ops);
    }
}
