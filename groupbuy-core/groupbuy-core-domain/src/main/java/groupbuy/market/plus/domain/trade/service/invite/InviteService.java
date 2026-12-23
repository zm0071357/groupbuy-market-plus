package groupbuy.market.plus.domain.trade.service.invite;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.model.entity.InviteEntity;

import java.util.List;

public interface InviteService {

    /** 为指定商城和商家所属的组队生成邀请码。 */
    InviteEntity invite(ActivityOwnerVO owner, String userId, String teamId) throws Exception;


    /**
     * 生成唯一邀请码
     * @param userId 邀请人ID
     * @param teamId 拼团组队ID
     * @return
     */
    InviteEntity invite(String userId, String teamId) throws Exception;

    /**
     * 邀请返利失效
     */
    void inviteExpire(List<String> timeoutTeamIdList);
}
