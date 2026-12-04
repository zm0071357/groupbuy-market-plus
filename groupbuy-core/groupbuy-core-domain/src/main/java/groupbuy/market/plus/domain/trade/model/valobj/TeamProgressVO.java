package groupbuy.market.plus.domain.trade.model.valobj;

import java.util.Date;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 拼团组队进度值对象
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TeamProgressVO {
    /** 组队截止时间。 */
    private Date endTime;


    /**
     * 拼团状态
     */
    private Integer status;

    /** 是否为免拼交易，缺省走现有拼团规则。 */
    private Boolean skipGroup;

    /**
     * 目标量
     */
    private Integer targetCount;

    /**
     * 完成量
     */
    private Integer completeCount;

    /**
     * 锁单量
     */
    private Integer lockCount;

}
