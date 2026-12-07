package groupbuy.ops.domain.campaign;

import java.time.Instant;
import java.util.List;

/** 运营统一发布的大促及各报名商品共享的规则。 */
public record Campaign(long id, Draft draft, Status status) {
    public enum Status { DRAFT, PUBLISHED, ENDING, ENDED }

    /** 成团时限以分钟计，各时间点统一用 UTC 存储。 */
    public record Draft(String name, List<String> mallIds, Instant registrationStart, Instant registrationEnd,
                        Instant startTime, Instant endTime, Integer targetCount, Integer validMinutes, String rules) {}
}
