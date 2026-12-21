package groupbuy.ops.domain.mall.developer.adapter.port;

/** 将商城邀请通知发送到指定邮箱。 */
public interface IDeveloperInvitationMailPort {
    void send(String email, String mallName);
}
