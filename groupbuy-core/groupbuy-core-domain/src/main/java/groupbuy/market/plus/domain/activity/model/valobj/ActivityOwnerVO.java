package groupbuy.market.plus.domain.activity.model.valobj;

import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import lombok.Value;

import java.util.regex.Pattern;

/** 活动管理的归属，商城身份来自服务端鉴权。 */
@Value
public class ActivityOwnerVO {
    private static final Pattern MALL_ID = Pattern.compile("[a-z0-9][a-z0-9_-]{0,31}");
    private static final Pattern MERCHANT_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");
    public static final ActivityOwnerVO LEGACY = new ActivityOwnerVO("", "");
    public static final String OPEN_SOURCE = "open";
    public static final String OPEN_CHANNEL = "default";

    String mallId;
    String merchantId;

    private ActivityOwnerVO(String mallId, String merchantId) {
        this.mallId = mallId;
        this.merchantId = merchantId;
    }

    /** 商城调用时必须指定该商城下的商家标识。 */
    public static ActivityOwnerVO merchant(String mallId, String merchantId) {
        if (!isValidMallId(mallId)
                || merchantId == null || !MERCHANT_ID.matcher(merchantId).matches()) {
            throw new AppException(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode(), ResponseCodeEnum.ILLEGAL_PARAMETER.getInfo());
        }
        return new ActivityOwnerVO(mallId, merchantId);
    }

    /** 开放商城编号格式校验，供可信商城级查询复用。 */
    public static boolean isValidMallId(String mallId) {
        return mallId != null && MALL_ID.matcher(mallId).matches();
    }

    /** 历史商城活动使用空归属并继续沿用原有商品号。 */
    public boolean isLegacy() {
        return mallId.isEmpty();
    }
}
