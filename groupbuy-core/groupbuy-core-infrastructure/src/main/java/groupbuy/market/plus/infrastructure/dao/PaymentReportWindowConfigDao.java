package groupbuy.market.plus.infrastructure.dao;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Insert;

/** 保存支付补报配置的生效历史，供已经停止售卖的组队还原当时的配置。 */
@Mapper
public interface PaymentReportWindowConfigDao {

    /** 返回当前生效的窗口秒数。 */
    @Select("select window_seconds from group_buy_payment_window_config order by effective_at desc, id desc limit 1")
    Integer findCurrent();

    /** 使用数据库时钟记录配置生效时点。 */
    @Insert("insert into group_buy_payment_window_config (effective_at, window_seconds) values (now(3), #{seconds})")
    int append(@Param("seconds") int seconds);
}
