package groupbuy.ops.domain.mall.model.valobj;

import groupbuy.ops.types.OpsErrorCodeEnum;
import groupbuy.ops.types.OpsException;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** 申请人提交的商城资料，长度及回调地址约束与核心登记兼容。 */
public record MallApplicationDetailsVO(String name, String callbackUrl, String contactName, String contactInfo) {
    public MallApplicationDetailsVO {
        name = requiredText(name, 100, "请核对商城名称");
        callbackUrl = validateCallback(callbackUrl);
        contactName = requiredText(contactName, 100, "请核对联系人");
        contactInfo = requiredText(contactInfo, 200, "请核对联系方式");
    }

    /** 校验回调地址并保留传入的准确值，用于区分联调地址版本。 */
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

    /** 保存首次提交的摘要，补交或回调变化后仍可识别首次请求重试。 */
    public String fingerprint() {
        String payload = String.join("\n", name, callbackUrl, contactName, contactInfo);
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
