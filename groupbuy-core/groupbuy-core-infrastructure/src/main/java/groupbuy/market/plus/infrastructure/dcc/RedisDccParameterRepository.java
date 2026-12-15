package groupbuy.market.plus.infrastructure.dcc;

import groupbuy.market.plus.domain.configuration.adapter.repository.DccParameterRepository;
import groupbuy.market.plus.domain.configuration.model.valobj.DccParameter;
import groupbuy.market.plus.infrastructure.dao.PaymentReportWindowConfigDao;
import groupbuy.market.plus.types.common.Constants;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Repository;

import javax.annotation.Resource;

/** 通过统一 DCC 管理入口保存 Redis 参数，支付补报参数保留数据库生效历史。 */
@Slf4j
@Repository
public class RedisDccParameterRepository implements DccParameterRepository {

    /** 全局参数广播主题。 */
    public static final String TOPIC = "groupbuy_market_plus_dcc";
    /** 参数值在 Redis 中的键前缀。 */
    public static final String REDIS_KEY_PREFIX = TOPIC + Constants.UNDERSCORE;
    /** 刷新通知只包含参数名，由接收者重新读取已保存值。 */
    public static final String REFRESH_PREFIX = "refresh:";

    @Resource
    private RedissonClient redissonClient;

    @Resource
    private RTopic dccTopicPublisher;

    @Resource
    private PaymentReportWindowConfigDao paymentReportWindowConfigDao;

    /** 读取与应用初始化一致的 Redis 参数键。 */
    @Override
    public String findValue(DccParameter parameter) {
        if (parameter == DccParameter.PAYMENT_REPORT_WINDOW) {
            Integer current = paymentReportWindowConfigDao.findCurrent();
            return current == null ? null : current.toString();
        }
        return redissonClient.<String>getBucket(REDIS_KEY_PREFIX + parameter.key()).get();
    }

    /** 保存已校验值并通知实例刷新，发布失败时保留可重试的持久化值。 */
    @Override
    public void saveAndRefresh(DccParameter parameter, String value) {
        if (parameter == DccParameter.PAYMENT_REPORT_WINDOW) {
            if (paymentReportWindowConfigDao.append(Integer.parseInt(value)) != 1) {
                ResponseCodeEnum code = ResponseCodeEnum.UPDATE_ZERO;
                throw new AppException(code.getCode(), code.getInfo());
            }
            return;
        }
        redissonClient.getBucket(REDIS_KEY_PREFIX + parameter.key()).set(value);
        try {
            dccTopicPublisher.publish(REFRESH_PREFIX + parameter.key() + Constants.SPLIT);
        } catch (RuntimeException exception) {
            log.warn("动态参数已保存，刷新通知发送失败，参数：{}，异常类型：{}",
                    parameter.key(), exception.getClass().getSimpleName());
            ResponseCodeEnum code = ResponseCodeEnum.E0053;
            throw new AppException(code.getCode(), code.getInfo(), exception);
        }
    }
}
