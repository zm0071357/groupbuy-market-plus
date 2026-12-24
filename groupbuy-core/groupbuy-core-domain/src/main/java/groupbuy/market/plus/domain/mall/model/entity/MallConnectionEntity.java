package groupbuy.market.plus.domain.mall.model.entity;

import groupbuy.market.plus.domain.mall.model.valobj.MallNotificationConfigVO;
import groupbuy.market.plus.domain.mall.model.valobj.MallScope;

/** 商城接入配置，通知目标由对应平台的运营维护。 */
public record MallConnectionEntity(String mallId, String name, boolean enabled, String callbackUrl, MallScope scope,
                                   MallNotificationConfigVO notificationConfig, Long ownerAccountId) {

    public MallConnectionEntity(String mallId, String name, boolean enabled, String callbackUrl, MallScope scope,
                                MallNotificationConfigVO notificationConfig) {
        this(mallId, name, enabled, callbackUrl, scope, notificationConfig, null);
    }

    public MallConnectionEntity(String mallId, String name, boolean enabled, String callbackUrl) {
        this(mallId, name, enabled, callbackUrl, MallScope.EXTERNAL,
                new MallNotificationConfigVO(MallNotificationConfigVO.HTTP, null, null, null), null);
    }

}
