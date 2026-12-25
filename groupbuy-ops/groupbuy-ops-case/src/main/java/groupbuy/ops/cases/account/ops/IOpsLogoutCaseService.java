package groupbuy.ops.cases.account.ops;

/** 运营会话退出及补偿入口。 */
public interface IOpsLogoutCaseService {

    /** 持久化退出请求，撤销指定运营会话。 */
    void logout(String token, long actorId);

    /** 执行到期任务并清理过期的完成标记。 */
    void retryDue();
}
