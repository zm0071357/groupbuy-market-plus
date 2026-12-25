package groupbuy.ops.infrastructure.adapter.port;

import groupbuy.ops.domain.mall.developer.adapter.port.IDeveloperInvitationMailPort;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** 复用已配置的开放平台发件服务发送开发者协作通知。 */
@MerchantFeatureComponent
@Component
public class SmtpDeveloperInvitationMailPort implements IDeveloperInvitationMailPort {
    @Resource(name = "merchantMailSender")
    private JavaMailSender sender;
    @Value("${groupbuy.merchant.registration.mail-from}")
    private String from;

    @Override
    public void send(String email, String mallName) {
        var message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject("团一团开放平台商城协作邀请");
        message.setText("""
                您收到了「%s」的开发者协作邀请，有效期为 72 小时。

                请在团一团开放平台使用本邮箱注册或登录，在开发者中心的「邀请与交接」中查看并接受邀请。
                """.formatted(mallName));
        try {
            sender.send(message);
        } catch (MailException failure) {
            throw new MerchantException(MerchantErrorCodeEnum.OPS_UNAVAILABLE, "邀请已保存，邮件发送失败，请重试发送");
        }
    }
}
