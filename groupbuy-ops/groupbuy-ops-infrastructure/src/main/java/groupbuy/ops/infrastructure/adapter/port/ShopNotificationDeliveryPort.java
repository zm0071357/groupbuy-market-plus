package groupbuy.ops.infrastructure.adapter.port;

import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopNotificationDeliveryPort;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopNotificationVO;
import groupbuy.ops.infrastructure.gateway.ShopCallbackGatewayService;
import groupbuy.ops.infrastructure.gateway.dto.ShopReviewCallbackDTO;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** 将已持久化的审核事件按渠道转换为商家邮件或商城回调。 */
@Component
public class ShopNotificationDeliveryPort implements IShopNotificationDeliveryPort {

    @Resource
    private ShopCallbackGatewayService callback;

    @Resource
    private ObjectProvider<JavaMailSender> mailSender;

    @Value("${groupbuy.merchant.registration.mail-from:}")
    private String from;

    @Value("${GROUPBUY_SHOP_PLATFORM_LOGIN_URL:}")
    private String loginUrl;

    @Override
    public void send(ShopNotificationVO notice) {
        switch (notice.channel()) {
            case EMAIL -> email(notice);
            case CALLBACK -> callback.send(new ShopReviewCallbackDTO(notice.eventId(), "SHOP_ONBOARDING_REVIEWED",
                    notice.applicationId(), notice.applicationVersion(), notice.mallId(), notice.externalShopId(),
                    notice.shopAccountId(), notice.result(), notice.rejectionReason(), notice.occurredAt().toString()));
        }
    }

    private void email(ShopNotificationVO notice) {
        var sender = mailSender.getIfAvailable();
        if (sender == null || from.isBlank() || loginUrl.isBlank()) {
            throw new IllegalStateException("商铺开户邮件未配置");
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(notice.email());
        message.setSubject("团一团开放平台商铺已开通");
        message.setText("""
                您好，商铺「%s」已在团一团开放平台开通。
                所属商城编号：%s
                申请编号：%d
                请打开 %s，使用申请时登记的邮箱和验证码登录。
                首次登录时，页面会引导您查看用户名并设置密码。
                """.formatted(notice.shopName(), notice.mallId(), notice.applicationId(), loginUrl));
        sender.send(message);
    }
}
