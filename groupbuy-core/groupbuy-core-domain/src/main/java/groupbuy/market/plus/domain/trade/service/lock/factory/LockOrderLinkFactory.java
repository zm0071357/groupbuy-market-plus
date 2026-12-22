package groupbuy.market.plus.domain.trade.service.lock.factory;

import groupbuy.market.plus.domain.trade.model.entity.ActivityEntity;
import groupbuy.market.plus.domain.trade.model.entity.CheckLockEntity;
import groupbuy.market.plus.domain.trade.model.entity.CheckLockResEntity;
import groupbuy.market.plus.domain.trade.model.entity.InviteEntity;
import groupbuy.market.plus.domain.trade.model.entity.GroupBuyTeamEntity;
import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import groupbuy.market.plus.domain.trade.service.lock.filter.ActivityFilter;
import groupbuy.market.plus.domain.trade.service.lock.filter.CustomerEligibilityFilter;
import groupbuy.market.plus.domain.trade.service.lock.filter.InviteFilter;
import groupbuy.market.plus.domain.trade.service.lock.filter.TeamFilter;
import groupbuy.market.plus.domain.trade.service.lock.filter.TeamStockFilter;
import groupbuy.market.plus.domain.trade.service.lock.filter.UserFilter;
import groupbuy.market.plus.types.common.GroupBuyConstants;
import groupbuy.market.plus.types.design.framework.link.multition.LinkArmory;
import groupbuy.market.plus.types.design.framework.link.multition.chain.BusinessLinkedList;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Service;

/**
 * 锁单责任链工厂
 */
@Service
public class LockOrderLinkFactory {

    @Bean("lockOrderLink")
    public BusinessLinkedList<CheckLockEntity, DynamicContext, CheckLockResEntity> lockOrderLink(ActivityFilter activityFilter, InviteFilter inviteFilter, TeamFilter teamFilter, UserFilter userFilter, CustomerEligibilityFilter customerEligibilityFilter, TeamStockFilter teamStockFilter) {
        // 组装链 - 邀请码节点在组队、用户节点之前，确保仅凭邀请码参团时，组队有效性与「不可参与同一组队」校验同样生效
        LinkArmory<CheckLockEntity, DynamicContext, CheckLockResEntity> linkArmory = new LinkArmory<>("锁单责任链", activityFilter, inviteFilter, teamFilter, userFilter, customerEligibilityFilter, teamStockFilter);
        return linkArmory.getLogicLink();
    }

    /**
     * 动态上下文信息
     */
    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class DynamicContext {

        /**
         * 活动实体
         */
        private ActivityEntity activityEntity;

        /**
         * 邀请返利实体
         */
        private InviteEntity inviteEntity;

        /** 通过活动、商品与有效期校验的参团组队。 */
        private GroupBuyTeamEntity joinedTeam;

        /** 通过开团资格校验的老带新门槛。 */
        private CustomerRuleVO openingCustomerRule;

        /**
         * 获取抢占key
         * @param teamId 拼团组队ID
         * @return
         */
        public String getTeamStockOccupyKey(String teamId) {
            return LockOrderLinkFactory.getTeamStockOccupyKey(activityEntity.getActivityId(), teamId);
        }

        /**
         * 获取恢复Key
         * @param teamId 拼团组队ID
         * @return
         */
        public String getTeamStockRecoverKey(String teamId) {
            return LockOrderLinkFactory.getTeamStockRecoverKey(activityEntity.getActivityId(), teamId);
        }

    }

    /**
     * 获取抢占key
     * @param activityId 活动ID
     * @param teamId 拼团组队ID
     * @return
     */
    public static String getTeamStockOccupyKey(Long activityId, String teamId) {
        return GroupBuyConstants.TeamStockKey + activityId + "_" + teamId + "_occupy";
    }


    /**
     * 获取恢复Key
     * @param activityId 活动ID
     * @param teamId 拼团组队ID
     * @return
     */
    public static String getTeamStockRecoverKey(Long activityId, String teamId) {
        return GroupBuyConstants.TeamStockKey + activityId + "_" + teamId + "_recovery";
    }

}
