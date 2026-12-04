package groupbuy.market.plus.domain.trade.model.entity;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 校验邀请实体
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CheckInviteEntity {
    /** 已认证的商城及商家归属。空值供历史流程使用。 */
    private ActivityOwnerVO owner;


    /**
     * 邀请人ID
     */
    private String inviteUserId;

    /**
     * 拼团组队ID
     */
    private String teamId;

}
