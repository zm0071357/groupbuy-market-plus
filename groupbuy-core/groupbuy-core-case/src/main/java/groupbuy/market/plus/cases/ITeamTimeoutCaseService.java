package groupbuy.market.plus.cases;

import java.util.function.BooleanSupplier;

/** 拼团超时后的退单和组队关闭用例。 */
public interface ITeamTimeoutCaseService {

    /** 处理超时组队，步骤执行失败时将异常交给调用入口处理。 */
    void processTimeoutTeams(BooleanSupplier lockHeld) throws InterruptedException;
}
