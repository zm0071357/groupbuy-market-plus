package groupbuy.ops.cases.mall.developer;

/** 开发者确认加入商城或接任商城负责人的用例。 */
public interface IDeveloperMallCollaborationCaseService {

    /** 只允许邮箱经过验证的原受邀人加入商城。 */
    void acceptInvitation(long accountId, long invitationId);

    /** 只允许交接指定的接任人在状态有效时确认。 */
    void acceptTransfer(long accountId, long transferId);
}
