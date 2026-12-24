package groupbuy.market.plus.domain.trade.model.valobj;

import java.util.List;

/** 商城通知首次投递失败后，按固定间隔最多重试四次。 */
public final class MallNotifyRetryPolicy {

    private static final List<Integer> RETRY_DELAYS_SECONDS = List.of(30, 120, 300, 900);

    private MallNotifyRetryPolicy() {
    }

    /** 首次投递加四次重试，已登记的尝试均计入额度。 */
    public static boolean hasRemainingAttempts(int previousAttempts) {
        return previousAttempts <= RETRY_DELAYS_SECONDS.size();
    }

    /** 入参是本次尝试登记前的投递次数，返回本次失败后等待的秒数。耗尽重试时返回 null。 */
    public static Integer delayAfterFailure(int previousAttempts) {
        return previousAttempts < RETRY_DELAYS_SECONDS.size() ? RETRY_DELAYS_SECONDS.get(previousAttempts) : null;
    }
}
