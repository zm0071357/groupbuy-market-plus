package groupbuy.merchant.infrastructure.adapter.port;

import groupbuy.merchant.domain.account.adapter.port.RegistrationMailPort;
import jakarta.annotation.Resource;
import jakarta.mail.MessagingException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/** 通过部署侧 SMTP 服务发送团一团商家平台注册邮件。 */
@Component
public class SmtpRegistrationMailPort implements RegistrationMailPort {

    private static final String SUBJECT = "团一团商家平台账号注册验证码";

    @Resource
    private JavaMailSender sender;
    @Value("${groupbuy.merchant.registration.mail-from}")
    private String from;

    @Override
    public void send(String email, String verificationCode, long validityMinutes) {
        var message = sender.createMimeMessage();
        try {
            var helper = new MimeMessageHelper(message, "UTF-8");
            helper.setFrom(from);
            helper.setTo(email);
            helper.setSubject(SUBJECT);
            helper.setText(html(verificationCode, validityMinutes), true);
        } catch (MessagingException failure) {
            throw new MailPreparationException(failure);
        }
        sender.send(message);
    }

    /** 渲染参考项目验证码邮件的布局，并应用团一团配色。 */
    static String html(String verificationCode, long validityMinutes) {
        return """
                <!DOCTYPE html>
                <html lang="zh-CN">
                <head>
                  <meta charset="UTF-8">
                  <title>团一团商家平台账号注册验证码</title>
                </head>
                <body style="font-family:'Segoe UI',Tahoma,Geneva,Verdana,sans-serif;line-height:1.6;color:#2C221E;max-width:600px;margin:0 auto;padding:15px;">
                  <div style="text-align:center;padding:15px 0;border-bottom:2px solid #B84624;margin-bottom:25px;">
                    <div style="font-size:24px;font-weight:bold;color:#B84624;">团一团商家平台</div>
                  </div>
                  <p>您好，您正在注册团一团商家平台账号，请输入以下验证码。</p>
                  <div style="background-color:#FFF5ED;border:2px dashed #B84624;border-radius:8px;padding:20px;text-align:center;margin:25px 0;">
                    <div style="font-size:32px;font-weight:bold;letter-spacing:5px;color:#B84624;margin:15px 0;padding:10px;display:inline-block;">%s</div>
                  </div>
                  <div style="background-color:#FFF5ED;border-left:4px solid #B84624;padding:12px;margin:20px 0;">
                    验证码在 <strong>%d 分钟</strong>内有效。如果您未发起注册，可以忽略此邮件。
                  </div>
                  <p>感谢您使用团一团商家平台。</p>
                  <div style="margin-top:30px;padding-top:15px;border-top:1px solid #EAD9CF;font-size:12px;color:#6E5850;text-align:center;">
                    <p>此邮件由系统发送，请勿直接回复。</p>
                  </div>
                </body>
                </html>
                """.formatted(verificationCode, validityMinutes);
    }
}
