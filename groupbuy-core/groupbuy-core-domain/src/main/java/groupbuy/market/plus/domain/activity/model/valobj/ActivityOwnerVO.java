package groupbuy.market.plus.domain.activity.model.valobj;

import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import lombok.Value;

import java.util.regex.Pattern;

/** 活动管理的归属，商城身份来自服务端鉴权。 */
@Value
public class ActivityOwnerVO {
    private static final Pattern MALL_ID = Pattern.compile("[a-z0-9][a-z0-9_-]{0,31}");
    private static final int MAX_SHOP_ID_LENGTH = 128;
    public static final ActivityOwnerVO LEGACY = new ActivityOwnerVO("", "");
    public static final String OPEN_SOURCE = "open";
    public static final String OPEN_CHANNEL = "default";

    String mallId;
    String merchantId;

    private ActivityOwnerVO(String mallId, String merchantId) {
        this.mallId = mallId;
        this.merchantId = merchantId;
    }

    /** 按认证商城和该商城分配的店铺标识组成归属。 */
    public static ActivityOwnerVO merchant(String mallId, String merchantId) {
        if (!isValidMallId(mallId) || !isValidShopId(merchantId)) {
            throw new AppException(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode(), ResponseCodeEnum.ILLEGAL_PARAMETER.getInfo());
        }
        return new ActivityOwnerVO(mallId, merchantId);
    }

    /** 店铺编号沿用商城授权协议，按 Unicode 字符数校验并保留原值。 */
    public static boolean isValidShopId(String shopId) {
        return shopId != null && !shopId.isBlank() && shopId.equals(shopId.strip())
                && shopId.codePointCount(0, shopId.length()) <= MAX_SHOP_ID_LENGTH
                && shopId.codePoints().noneMatch(ch -> Character.isISOControl(ch) || ch >= 0xD800 && ch <= 0xDFFF);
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
