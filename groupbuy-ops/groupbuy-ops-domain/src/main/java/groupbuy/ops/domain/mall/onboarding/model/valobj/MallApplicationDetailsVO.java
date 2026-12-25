package groupbuy.ops.domain.mall.onboarding.model.valobj;

import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** 商城申请资料。历史商铺审核回调仅用于恢复已有登记。 */
public record MallApplicationDetailsVO(String name, String callbackUrl, String contactName, String contactInfo,
                                       String legalEntity, String website) {
    public MallApplicationDetailsVO {
        name = requiredText(name, 100, "请核对商城名称");
        if (callbackUrl != null) {
            callbackUrl = validateCallback(callbackUrl);
        }
        contactName = requiredText(contactName, 100, "请核对联系人");
        contactInfo = requiredText(contactInfo, 200, "请核对联系方式");
        if (legalEntity != null || website != null) {
            legalEntity = requiredText(legalEntity, 200, "请核对商城主体");
            website = validateWebsite(website);
        }
    }

    /** 供历史申请和旧版调用入口保留原始审核回调。 */
    public MallApplicationDetailsVO(String name, String callbackUrl, String contactName, String contactInfo) {
        this(name, callbackUrl, contactName, contactInfo, null, null);
    }

    /** 新申请声明经营主体和站点，在运营审核时核验归属。 */
    public static MallApplicationDetailsVO developerApplication(String name, String legalEntity, String website,
                                                               String contactName, String contactInfo) {
        if (legalEntity == null && website == null) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "请核对商城主体及站点");
        }
        return new MallApplicationDetailsVO(name, null, contactName, contactInfo, legalEntity, website);
    }

    private static String validateWebsite(String address) {
        String value = requiredText(address, 2048, "请填写有效的商城网站地址");
        try {
            URI uri = URI.create(value);
            if (("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getRawUserInfo() == null
                    && uri.getPort() != 0 && uri.getPort() <= 65535) {
                return value;
            }
        } catch (IllegalArgumentException ignored) {
            // 统一返回商城站点地址错误。
        }
        throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "请填写有效的商城网站地址");
    }

    /** 校验历史商铺审核回调地址。 */
    public static String validateCallback(String address) {
        if (address != null && address.length() <= 2048) {
            try {
                URI uri = URI.create(address);
                if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                        && uri.getPort() != 0 && uri.getPort() <= 65535 && uri.getRawUserInfo() == null
                        && uri.getRawQuery() == null && uri.getRawFragment() == null) {
                    return address;
                }
            } catch (IllegalArgumentException failure) {
                throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "请填写有效的 HTTPS 回调地址");
            }
        }
        throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "请填写有效的 HTTPS 回调地址");
    }

    /** 保存首次提交的摘要。历史请求保留原编码，使已提交的申请仍可重放。 */
    public String fingerprint() {
        String payload = legalEntity == null
                ? String.join("\n", name, callbackUrl, contactName, contactInfo)
                : String.join("\n", name, legalEntity, website, contactName, contactInfo);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("运行环境缺少 SHA-256", failure);
        }
    }

    /** 校验申请与审核文本，禁止在业务字段中写入控制字符。 */
    public static String requiredText(String value, int max, String errorMessage) {
        if (value == null || value.isBlank() || value.length() > max
                || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, errorMessage);
        }
        return value.strip();
    }
}
