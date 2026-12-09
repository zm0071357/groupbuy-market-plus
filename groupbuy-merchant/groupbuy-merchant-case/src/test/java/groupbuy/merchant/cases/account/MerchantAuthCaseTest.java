package groupbuy.merchant.cases.account;

import groupbuy.merchant.types.MerchantException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MerchantAuthCaseTest {

    @Test
    void unusableEmailIsRejectedBeforeLookingUpAccount() {
        assertThatThrownBy(() -> new MerchantAuthCase().sendRegistrationCode("abc@", "127.0.0.1"))
                .isInstanceOf(MerchantException.class)
                .hasMessage("请输入有效的邮箱地址");
    }
}
