package groupbuy.market.plus.domain.mall.model.valobj;

/** 登记或轮换成功后一次性返回的接入凭证。 */
public record IssuedMallCredentialVO(String mallId, String token) {

    @Override
    public String toString() {
        return "IssuedMallCredentialVO[mallId=" + mallId + "]";
    }
}
