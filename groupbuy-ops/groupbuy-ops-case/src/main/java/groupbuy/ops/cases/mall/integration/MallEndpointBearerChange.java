package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;

/** 计算单个商城服务地址的凭证更新及所属接口的开关。 */
record MallEndpointBearerChange(boolean enabled, boolean retainCredential) {
    static MallEndpointBearerChange resolve(String serviceName, String address, String credential,
                                            Boolean requestedEnabled, String previousAddress,
                                            boolean previousEnabled, boolean credentialConfigured,
                                            boolean globalEnabled) {
        boolean enabled = requestedEnabled == null ? previousEnabled : requestedEnabled;
        boolean retain = credential == null && credentialConfigured && address != null
                && address.equals(previousAddress);
        if (address == null && (credential != null || enabled)) {
            throw invalid(serviceName + "请先配置 HTTPS 地址");
        }
        if (address != null && (globalEnabled || enabled) && credential == null && !retain) {
            throw invalid(serviceName + "已启用 Bearer，请填写该地址的服务凭证");
        }
        return new MallEndpointBearerChange(enabled, retain);
    }

    private static MerchantException invalid(String message) {
        return new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, message);
    }

    boolean hasCredential(String newCredential) {
        return retainCredential || newCredential != null;
    }
}
