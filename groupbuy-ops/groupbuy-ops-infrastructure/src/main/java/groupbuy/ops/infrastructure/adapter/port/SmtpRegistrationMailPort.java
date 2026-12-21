package groupbuy.ops.infrastructure.adapter.port;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.domain.account.merchant.adapter.port.IRegistrationMailPort;
import groupbuy.ops.domain.account.merchant.model.valobj.VerificationPurposeEnum;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.MessagingException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/** 通过部署侧 SMTP 服务发送团一团开放平台注册邮件。 */
@MerchantFeatureComponent
@Component
public class SmtpRegistrationMailPort implements IRegistrationMailPort {

    @Resource(name = "merchantMailSender")
    private JavaMailSender sender;
    @Value("${groupbuy.merchant.registration.mail-from}")
    private String from;

    @PostConstruct
    void validateSender() throws MessagingException {
        if (from.isBlank()) {
            throw new IllegalStateException("启用商家认证须设置发件邮箱");
        }
        new InternetAddress(from, true).validate();
    }

    @Override
    public void send(VerificationPurposeEnum purpose, String email, String verificationCode, long validityMinutes) {
        String action = switch (purpose) {
            case REGISTRATION -> "注册账号";
            case LOGIN -> "登录";
            case OPERATOR_BINDING -> "绑定邮箱";
        };
        deliver(email, "团一团开放平台" + action + "验证码", html(action, verificationCode, validityMinutes), true);
    }

    @Override
    public void sendWelcome(String email, String username) {
        deliver(email, "团一团开放平台账号注册成功", "用户名为 " + username, false);
    }

    private void deliver(String email, String subject, String body, boolean html) {
        var message = sender.createMimeMessage();
        try {
            var helper = new MimeMessageHelper(message, "UTF-8");
            helper.setFrom(from);
            helper.setTo(email);
            helper.setSubject(subject);
            helper.setText(body, html);
        } catch (MessagingException failure) {
            throw new MailPreparationException(failure);
        }
        sender.send(message);
    }

    /** 渲染参考项目验证码邮件的布局，并应用团一团配色。 */
    static String html(String action, String verificationCode, long validityMinutes) {
        return """
                <!DOCTYPE html>
                <html lang="zh-CN">
                <head>
                  <meta charset="UTF-8">
                  <title>团一团开放平台验证码</title>
                </head>
                <body style="font-family:'Segoe UI',Tahoma,Geneva,Verdana,sans-serif;line-height:1.6;color:#2C221E;max-width:600px;margin:0 auto;padding:15px;">
                  <div style="text-align:center;padding:15px 0;border-bottom:2px solid #B84624;margin-bottom:25px;">
                    <div style="font-size:24px;font-weight:bold;color:#B84624;">团一团开放平台</div>
                  </div>
                  <p>您好，您正在团一团开放平台%s，请输入以下验证码。</p>
                  <div style="background-color:#FFF5ED;border:2px dashed #B84624;border-radius:8px;padding:20px;text-align:center;margin:25px 0;">
                    <div style="font-size:32px;font-weight:bold;letter-spacing:5px;color:#B84624;margin:15px 0;padding:10px;display:inline-block;">%s</div>
                  </div>
                  <div style="background-color:#FFF5ED;border-left:4px solid #B84624;padding:12px;margin:20px 0;">
                    验证码在 <strong>%d 分钟</strong>内有效。如果您未执行此操作，可以忽略此邮件。
                  </div>
                  <p>感谢您使用团一团开放平台。</p>
                  <div style="margin-top:30px;padding-top:15px;border-top:1px solid #EAD9CF;font-size:12px;color:#6E5850;text-align:center;">
                    <p>此邮件由系统发送，请勿直接回复。</p>
                  </div>
                </body>
                </html>
                """.formatted(action, verificationCode, validityMinutes);
    }
}
