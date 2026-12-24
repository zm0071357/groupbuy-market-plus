package groupbuy.market.plus.infrastructure.id;

import groupbuy.market.plus.types.common.GroupBuyConstants;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import lombok.extern.slf4j.Slf4j;

import java.time.Clock;
import java.time.Instant;

/** 按毫秒时间、节点编号和同毫秒序列生成组队编号，每个实例只使用一个生成器。 */
@Slf4j
public final class SnowflakeTeamIdGenerator {

    private static final long EPOCH_MILLIS = Instant.parse("2024-01-01T00:00:00Z").toEpochMilli();
    private static final long MAX_TIMESTAMP = (1L << 41) - 1;
    private static final int WORKER_BITS = 10;
    private static final int SEQUENCE_BITS = 12;
    private static final int MAX_WORKER_ID = (1 << WORKER_BITS) - 1;
    private static final int MAX_SEQUENCE = (1 << SEQUENCE_BITS) - 1;

    private final Clock clock;
    private final long workerBits;
    private long lastTimestamp = -1;
    private int sequence;

    /** 使用固定节点编号和指定时钟创建发号器，节点编号范围为 0 至 1023。 */
    public SnowflakeTeamIdGenerator(int workerId, Clock clock) {
        if (workerId < 0 || workerId > MAX_WORKER_ID) {
            throw new IllegalArgumentException("组队编号的节点编号须在 0 至 1023 之间");
        }
        this.clock = clock;
        this.workerBits = (long) workerId << SEQUENCE_BITS;
    }

    /** 返回 TEAM 加十进制正整数。时钟回拨或当前毫秒序列耗尽时，调用方可重试。 */
    public synchronized String nextTeamId() {
        long timestamp = clock.millis() - EPOCH_MILLIS;
        if (timestamp <= 0 || timestamp > MAX_TIMESTAMP || timestamp < lastTimestamp
                || (timestamp == lastTimestamp && sequence == MAX_SEQUENCE)) {
            log.warn("组队编号暂不可生成，节点编号：{}，当前时间偏移：{}，上次时间偏移：{}，当前序列：{}",
                    workerBits >>> SEQUENCE_BITS, timestamp, lastTimestamp, sequence);
            throw new AppException(ResponseCodeEnum.E0031.getCode(), ResponseCodeEnum.E0031.getInfo());
        }
        sequence = timestamp == lastTimestamp ? sequence + 1 : 0;
        lastTimestamp = timestamp;
        long id = (timestamp << (WORKER_BITS + SEQUENCE_BITS)) | workerBits | sequence;
        return GroupBuyConstants.TEAM + id;
    }
}
