package groupbuy.market.plus.infrastructure.adapter.repository;

import com.alibaba.fastjson.JSON;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.adapter.repository.TradeRepository;
import groupbuy.market.plus.domain.trade.model.aggregate.LockOrderAggregate;
import groupbuy.market.plus.domain.trade.model.aggregate.RefundOrderAggregate;
import groupbuy.market.plus.domain.trade.model.aggregate.RefundThreadTaskAggregate;
import groupbuy.market.plus.domain.trade.model.aggregate.SettleOrderAggregate;
import groupbuy.market.plus.domain.trade.model.entity.*;
import groupbuy.market.plus.domain.trade.model.valobj.*;
import groupbuy.market.plus.domain.trade.service.task.MallTradeNotificationService;
import groupbuy.market.plus.infrastructure.dao.*;
import groupbuy.market.plus.infrastructure.dao.po.*;
import groupbuy.market.plus.infrastructure.dcc.DCCServiceImpl;
import groupbuy.market.plus.infrastructure.id.SnowflakeTeamIdGenerator;
import groupbuy.market.plus.types.common.Constants;
import groupbuy.market.plus.types.common.GroupBuyConstants;
import groupbuy.market.plus.types.common.WebhookAddress;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyPrice;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.RandomStringUtils;
import org.apache.commons.lang3.StringUtils;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.Supplier;

@Slf4j
@Service
public class TradeRepositoryImpl implements TradeRepository {

    private static final int TEAM_ID_INSERT_ATTEMPTS = 3;

    @Resource
    private SnowflakeTeamIdGenerator teamIdGenerator;

    @Resource
    private ActivityDao activityDao;

    @Resource
    private MallAccessDao mallAccessDao;

    @Resource
    private GroupBuyTeamDao groupBuyTeamDao;

    @Resource
    private GroupBuyTeamOrderDao groupBuyTeamOrderDao;

    @Resource
    private NotifyTaskDao notifyTaskDao;

    @Resource
    private MallTradeNotificationService mallTradeNotificationService;

    @Resource
    private SkipGroupLedger skipGroupLedger;

    @Resource
    private SkipGroupDao skipGroupDao;

    @Resource
    private InviteDao inviteDao;

    @Resource
    private DCCServiceImpl dccServiceImpl;

    @Value("${spring.rabbitmq.config.producer.topic_team_success.routing_key}")
    private String teamSuccessTopic;

    @Value("${spring.rabbitmq.config.producer.topic_order_refund.routing_key}")
    private String orderRefundTopic;

    @Value("${spring.rabbitmq.config.producer.topic_header_refund.routing_key}")
    private String headerRefundTopic;

    @Resource
    private RedissonClient redissonClient;

    @Override
    public ActivityEntity getActivityById(Long activityId) {
        return toActivity(activityDao.getActivityById(activityId));
    }

    @Override
    public ActivityEntity getActivityById(ActivityOwnerVO owner, Long activityId) {
        return scoped(owner) ? toActivity(activityDao.getScopedActivityById(activityId, owner)) : getActivityById(activityId);
    }

    private ActivityEntity toActivity(Activity activity) {
        if (activity == null) {
            return null;
        }
        var audience = ActivityAudienceRuleMapper.read(activity);
        return ActivityEntity.builder()
                .activityId(activity.getActivityId())
                .openingEnabled(activity.getOpeningEnabled())
                .activityName(activity.getActivityName())
                .discountExpr(activity.getDiscountExpr())
                .groupType(activity.getGroupType())
                .takeLimitCount(activity.getTakeLimitCount())
                .target(activity.getTarget())
                .validTime(activity.getValidTime())
                .activityStatusEnum(ActivityStatusEnum.valueOf(activity.getStatus()))
                .startTime(activity.getStartTime())
                .endTime(activity.getEndTime())
                .tagId(activity.getTagId())
                .tagScope(activity.getTagScope())
                .requiredAudienceTagId(audience.singleTagId())
                .requiredAudienceTagIds(audience.tagIds())
                .audienceTagMatchMode(audience.matchMode())
                .build();
    }

    @Override
    public Integer checkUserTakeActivityCount(Long activityId, String userId) {
        GroupBuyTeamOrder groupBuyTeamOrderReq = new GroupBuyTeamOrder();
        groupBuyTeamOrderReq.setActivityId(activityId);
        groupBuyTeamOrderReq.setUserId(userId);
        return groupBuyTeamOrderDao.checkUserTakeActivityCount(groupBuyTeamOrderReq);
    }

    @Override
    public Integer checkUserTakeActivityCount(ActivityOwnerVO owner, Long activityId, String userId) {
        if (!scoped(owner)) {
            return checkUserTakeActivityCount(activityId, userId);
        }
        GroupBuyTeamOrder order = ownedOrder(owner, null, null);
        order.setActivityId(activityId);
        order.setUserId(userId);
        return groupBuyTeamOrderDao.checkUserTakeActivityCount(order);
    }

    @Override
    public Integer checkUserTakeTeamCount(String teamId, String userId) {
        GroupBuyTeamOrder groupBuyTeamOrderReq = new GroupBuyTeamOrder();
        groupBuyTeamOrderReq.setTeamId(teamId);
        groupBuyTeamOrderReq.setUserId(userId);
        return groupBuyTeamOrderDao.checkUserTakeTeamCount(groupBuyTeamOrderReq);
    }

    @Override
    public Integer checkUserTakeTeamCount(ActivityOwnerVO owner, String teamId, String userId) {
        if (!scoped(owner)) {
            return checkUserTakeTeamCount(teamId, userId);
        }
        GroupBuyTeamOrder order = ownedOrder(owner, null, teamId);
        order.setUserId(userId);
        return groupBuyTeamOrderDao.checkUserTakeTeamCount(order);
    }

    @Override
    @Transactional(timeout = 500)
    public LockOrderEntity lockOrder(LockOrderAggregate lockOrderAggregate) {
        UserEntity userEntity = lockOrderAggregate.getUserEntity();
        GroupBuyTeamEntity groupBuyTeamEntity = lockOrderAggregate.getGroupBuyTeamEntity();
        OrderDetailEntity orderDetailEntity = lockOrderAggregate.getOrderDetailEntity();
        ActivityOwnerVO owner = groupBuyTeamEntity.getOwner();
        boolean scoped = scoped(owner);
        CheckLockResEntity checkLockResEntity = lockOrderAggregate.getCheckLockResEntity();
        if (scoped && !Integer.valueOf(1).equals(mallAccessDao.lockEnabledMall(owner.getMallId()))) {
            // 商城状态行的共享锁持有到事务提交，避免停用已经提交后仍落库新单。
            throw failure(ResponseCodeEnum.E0056);
        }
        log.info("锁单开始，用户ID：{}", userEntity.getUserId());

        // 计算拼团组队的有效期
        Date currentTime = new Date();
        if (scoped) {
            currentTime = atSecondPrecision(currentTime);
        }
        Calendar calender = Calendar.getInstance();
        calender.setTime(currentTime);
        calender.add(Calendar.MINUTE, groupBuyTeamEntity.getValidTime());
        String teamId = groupBuyTeamEntity.getTeamId();

        Date activityEndTime = groupBuyTeamEntity.getEndTime();
        if (groupBuyTeamEntity.getOpeningEnabled() != null) {
            Activity activity = scoped
                    ? activityDao.getScopedManagedOpeningForShare(groupBuyTeamEntity.getActivityId(), owner)
                    : activityDao.getManagedOpeningForShare(groupBuyTeamEntity.getActivityId());
            Date now = new Date();
            if (activity == null || !Boolean.TRUE.equals(activity.getOpeningEnabled())
                    || now.before(activity.getStartTime()) || !now.before(activity.getEndTime())) {
                throw failure(ResponseCodeEnum.E0038);
            }
            activityEndTime = activity.getEndTime();
        }
        if (activityEndTime != null && activityEndTime.before(calender.getTime())) {
            calender.setTime(activityEndTime);
        }

        // 团长 - 新建一个团，锁单量为1
        if (checkLockResEntity.getIsHeader() && StringUtils.isBlank(teamId)) {
            NotifyConfigVO notifyConfig = groupBuyTeamEntity.getNotifyConfigVO();
            NotifyTypeEnum notifyType = notifyConfig == null ? null : notifyConfig.getNotifyTypeEnum();
            boolean http = notifyType == NotifyTypeEnum.HTTP;
            boolean mq = notifyType == NotifyTypeEnum.MQ;
            if (scoped && (notifyType == null || (http && !WebhookAddress.isValid(notifyConfig.getNotifyUrl()))
                    || (mq && StringUtils.isAnyBlank(notifyConfig.getNotifyExchange(), notifyConfig.getNotifyMQ())))) {
                throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
            }
            log.info("用户ID：{}为团长，新建一个团", userEntity.getUserId());
            CustomerRuleVO customerRule = checkLockResEntity.getOpeningCustomerRule();
            // 组队写入成功后，才使用最终团号写订单。
            teamId = insertNewTeam(GroupBuyTeam.builder()
                    .mallId(scoped ? owner.getMallId() : null)
                    .merchantId(scoped ? owner.getMerchantId() : null)
                    .activityId(groupBuyTeamEntity.getActivityId())
                    .goodsId(groupBuyTeamEntity.getGoodsId())
                    .tierId(groupBuyTeamEntity.getTierId())
                    .tiered(orderDetailEntity.getTiers() != null && orderDetailEntity.getTiers().size() > 1)
                    .skipGroup(false)
                    .eligibilityShopId(groupBuyTeamEntity.getEligibilityShopId())
                    .customerNewDays(customerRule == null ? null : customerRule.newCustomerDays())
                    .customerMaxCompletedOrders(customerRule == null ? null : customerRule.maxCompletedOrders())
                    .minimumRealPaidCount(scoped ? groupBuyTeamEntity.getMinimumRealPaidCount() : null)
                    .source(orderDetailEntity.getSource())
                    .channel(orderDetailEntity.getChannel())
                    .originalPrice(orderDetailEntity.getOriginalPrice())
                    .deductionPrice(orderDetailEntity.getDeductionPrice())
                    .payPrice(orderDetailEntity.getPayPrice())
                    .targetCount(groupBuyTeamEntity.getTargetCount())
                    .completeCount(0)
                    .lockCount(1)
                    .startTime(currentTime)
                    .endTime(calender.getTime())
                    .notifyType(notifyType.getType())
                    .notifyUrl(http ? notifyConfig.getNotifyUrl() : null)
                    .notifyExchange(scoped && mq ? notifyConfig.getNotifyExchange() : null)
                    .notifyMQ(mq ? (scoped ? notifyConfig.getNotifyMQ() : teamSuccessTopic) : null)
                    .refundNotifyMQ(!scoped && mq ? orderRefundTopic : null)
                    .headerRefundNotifyUrl(!scoped && http ? notifyConfig.getHeaderRefundNotifyUrl() : null)
                    .headerRefundNotifyMQ(!scoped && mq ? headerRefundTopic : null)
                    .build());
        } else {
            // 团员 - 更新锁单量
            log.info("用户ID：{}为团员，更新锁单数", userEntity.getUserId());
            Integer updateCount = scoped ? groupBuyTeamDao.incrementScopedLockCount(ownedTeam(owner, teamId))
                    : groupBuyTeamDao.updateLockCount(teamId);
            if (updateCount != 1) {
                throw new AppException(ResponseCodeEnum.E0011.getCode(), ResponseCodeEnum.E0011.getInfo());
            }
        }

        // 用户拼团订单写入数据库
        String orderId = GroupBuyConstants.ORDER.concat(RandomStringUtils.randomNumeric(12));
        BigDecimal payPrice = checkLockResEntity.getIsHeader()
                ? GroupBuyPrice.leaderPrice(orderDetailEntity.getPayPrice(), orderDetailEntity.getLeaderPrice())
                : orderDetailEntity.getPayPrice();
        BigDecimal deductionPrice = orderDetailEntity.getOriginalPrice().subtract(payPrice);
        String sign = checkLockResEntity.getIsHeader() ? GroupBuyConstants.HEADER : GroupBuyConstants.MEMBER;
        String bizId = groupBuyTeamEntity.getActivityId() + Constants.UNDERSCORE +
                userEntity.getUserId() + Constants.UNDERSCORE +
                teamId + Constants.UNDERSCORE +
                sign;
        Date startTime = groupBuyTeamEntity.getStartTime();
        Date endTime = groupBuyTeamEntity.getEndTime();
        if (checkLockResEntity.getIsHeader()) {
            startTime = currentTime;
            endTime = calender.getTime();
        } else if (checkLockResEntity.getJoinedTeam() != null) {
            endTime = checkLockResEntity.getJoinedTeam().getEndTime();
        }
        try {
            groupBuyTeamOrderDao.insert(GroupBuyTeamOrder.builder()
                    .mallId(scoped ? owner.getMallId() : null)
                    .merchantId(scoped ? owner.getMerchantId() : null)
                    .externalGoodsId(orderDetailEntity.getExternalGoodsId())
                    .requestedTeamId(orderDetailEntity.getRequestedTeamId())
                    .requestedInviteId(orderDetailEntity.getRequestedInviteId())
                    .requestedTierId(orderDetailEntity.getRequestedTierId())
                    .userId(userEntity.getUserId())
                    .teamId(teamId)
                    .orderId(orderId)
                    .inviteUserId(checkLockResEntity.getInviteUserId())
                    .activityId(groupBuyTeamEntity.getActivityId())
                    .startTime(startTime)
                    .endTime(endTime)
                    .goodsId(orderDetailEntity.getGoodsId())
                    .source(orderDetailEntity.getSource())
                    .channel(orderDetailEntity.getChannel())
                    .originalPrice(orderDetailEntity.getOriginalPrice())
                    .deductionPrice(deductionPrice)
                    .payPrice(payPrice)
                    .isHeader(checkLockResEntity.getIsHeader() ? 1 : 0)
                    .status(OrderStatusEnum.CREATE.getCode())
                    .outTradeNo(orderDetailEntity.getOutTradeNo())
                    .bizId(bizId)
                    .build());
        } catch (DuplicateKeyException e) {
            throw new AppException(ResponseCodeEnum.INDEX_EXCEPTION.getCode(), ResponseCodeEnum.INDEX_EXCEPTION.getInfo());
        }

        return LockOrderEntity.builder()
                .owner(owner)
                .activityId(groupBuyTeamEntity.getActivityId())
                .goodsId(orderDetailEntity.getGoodsId())
                .externalGoodsId(orderDetailEntity.getExternalGoodsId())
                .userId(userEntity.getUserId())
                .outTradeNo(orderDetailEntity.getOutTradeNo())
                .requestedTeamId(orderDetailEntity.getRequestedTeamId())
                .requestedInviteId(orderDetailEntity.getRequestedInviteId())
                .requestedTierId(orderDetailEntity.getRequestedTierId())
                .createTime(currentTime)
                .startTime(startTime)
                .endTime(endTime)
                .teamId(teamId)
                .orderId(orderId)
                .isHeader(checkLockResEntity.getIsHeader())
                .originalPrice(orderDetailEntity.getOriginalPrice())
                .deductionPrice(deductionPrice)
                .payPrice(payPrice)
                .orderStatusEnum(OrderStatusEnum.CREATE)
                .build();
    }

    private String insertNewTeam(GroupBuyTeam team) {
        for (int attempt = 1; attempt <= TEAM_ID_INSERT_ATTEMPTS; attempt++) {
            String teamId = teamIdGenerator.nextTeamId();
            team.setTeamId(teamId);
            try {
                groupBuyTeamDao.insert(team);
                return teamId;
            } catch (DuplicateKeyException exception) {
                String message = exception.getMostSpecificCause().getMessage();
                // MySQL 可返回索引名或表名限定的索引名，只对组队号唯一键冲突重新发号。
                if (message == null || !(message.endsWith("'uk_group_buy_team_id'")
                        || message.endsWith("'group_buy_team.uk_group_buy_team_id'"))) {
                    throw exception;
                }
                log.warn("组队编号写入冲突，组队ID：{}，尝试次数：{}", teamId, attempt);
            }
        }
        throw failure(ResponseCodeEnum.E0031);
    }

    @Override
    public LockOrderEntity getNoPayLockOrderByOutTradeNo(String userId, String outTradeNo) {
        GroupBuyTeamOrder groupBuyTeamOrderReq = new GroupBuyTeamOrder();
        groupBuyTeamOrderReq.setUserId(userId);
        groupBuyTeamOrderReq.setOutTradeNo(outTradeNo);
        GroupBuyTeamOrder groupBuyTeamOrder = groupBuyTeamOrderDao.getNoPayLockOrderByOutTradeNo(groupBuyTeamOrderReq);
        if (groupBuyTeamOrder == null) {
            return null;
        }
        BigDecimal originalPrice = groupBuyTeamOrder.getOriginalPrice();
        BigDecimal payPrice = groupBuyTeamOrder.getPayPrice();
        // 历史团长订单可能只保存了活动优惠，重试按订单实际金额重算。
        BigDecimal deductionPrice = originalPrice != null && payPrice != null
                ? originalPrice.subtract(payPrice) : groupBuyTeamOrder.getDeductionPrice();
        return LockOrderEntity.builder()
                .teamId(groupBuyTeamOrder.getTeamId())
                .orderId(groupBuyTeamOrder.getOrderId())
                .isHeader(Integer.valueOf(1).equals(groupBuyTeamOrder.getIsHeader()))
                .originalPrice(groupBuyTeamOrder.getOriginalPrice())
                .deductionPrice(deductionPrice)
                .payPrice(groupBuyTeamOrder.getPayPrice())
                .endTime(orderPaymentDeadline(groupBuyTeamOrder))
                .orderStatusEnum(OrderStatusEnum.valueOf(groupBuyTeamOrder.getStatus()))
                .build();
    }

    @Override
    public SkipGroupBalanceVO getSkipGroupBalance(String userId, String source, String channel) {
        return skipGroupLedger.balance(userId, source, channel);
    }

    @Override
    public SkipGroupBalanceVO getSkipGroupBalance(ActivityOwnerVO owner, String userId, String source, String channel) {
        return skipGroupLedger.balance(owner, userId, source, channel);
    }

    @Override
    public TeamProgressVO getTeamProgress(String teamId)  {
        return toTeamProgress(groupBuyTeamDao.getTeamProgress(teamId));
    }

    @Override
    public TeamProgressVO getTeamProgress(ActivityOwnerVO owner, String teamId) {
        return scoped(owner) ? toTeamProgress(groupBuyTeamDao.getScopedTeam(ownedTeam(owner, teamId))) : getTeamProgress(teamId);
    }

    private TeamProgressVO toTeamProgress(GroupBuyTeam groupBuyTeam) {
        if (groupBuyTeam == null) {
            return null;
        }
        return TeamProgressVO.builder()
                .status(groupBuyTeam.getStatus())
                .skipGroup(groupBuyTeam.getSkipGroup())
                .targetCount(groupBuyTeam.getTargetCount())
                .completeCount(groupBuyTeam.getCompleteCount())
                .lockCount(groupBuyTeam.getLockCount())
                .endTime(groupBuyTeam.getEndTime())
                .build();
    }

    @Override
    public LockOrderEntity checkLockOrderStatusByOutTradeNo(String userId, String outTradeNo) {
        GroupBuyTeamOrder groupBuyTeamOrderReq = new GroupBuyTeamOrder();
        groupBuyTeamOrderReq.setUserId(userId);
        groupBuyTeamOrderReq.setOutTradeNo(outTradeNo);
        GroupBuyTeamOrder groupBuyTeamOrder = groupBuyTeamOrderDao.checkLockOrderStatusByOutTradeNo(groupBuyTeamOrderReq);
        if (groupBuyTeamOrder == null) {
            return null;
        }
        return LockOrderEntity.builder()
                .teamId(groupBuyTeamOrder.getTeamId())
                .orderId(groupBuyTeamOrder.getOrderId())
                .isHeader(Integer.valueOf(1).equals(groupBuyTeamOrder.getIsHeader()))
                .payPrice(groupBuyTeamOrder.getPayPrice())
                .outTradeNo(groupBuyTeamOrder.getOutTradeNo())
                .outTradeNoPayTime(groupBuyTeamOrder.getOutTradeNoPayTime())
                .source(groupBuyTeamOrder.getSource())
                .channel(groupBuyTeamOrder.getChannel())
                .orderStatusEnum(OrderStatusEnum.valueOf(groupBuyTeamOrder.getStatus()))
                .build();
    }

    @Override
    public GroupBuyTeamEntity getTeamById(String teamId) {
        return toTeam(null, teamId, groupBuyTeamDao.getTeamById(teamId));
    }

    @Override
    public GroupBuyTeamEntity getTeamById(ActivityOwnerVO owner, String teamId) {
        return scoped(owner) ? toTeam(owner, teamId, groupBuyTeamDao.getScopedTeam(ownedTeam(owner, teamId))) : getTeamById(teamId);
    }

    private GroupBuyTeamEntity toTeam(ActivityOwnerVO owner, String teamId, GroupBuyTeam groupBuyTeam) {
        if (groupBuyTeam == null) {
            return null;
        }
        return GroupBuyTeamEntity.builder()
                .owner(owner)
                .teamId(teamId)
                .activityId(groupBuyTeam.getActivityId())
                .goodsId(groupBuyTeam.getGoodsId())
                .tierId(groupBuyTeam.getTierId())
                .eligibilityShopId(groupBuyTeam.getEligibilityShopId())
                .customerRule(groupBuyTeam.getEligibilityShopId() == null ? null
                        : CustomerRuleVO.fromSnapshot(groupBuyTeam.getCustomerNewDays(), groupBuyTeam.getCustomerMaxCompletedOrders()))
                .skipGroup(groupBuyTeam.getSkipGroup())
                .source(groupBuyTeam.getSource())
                .channel(groupBuyTeam.getChannel())
                .originalPrice(groupBuyTeam.getOriginalPrice())
                .memberPrice(groupBuyTeam.getPayPrice())
                .startTime(groupBuyTeam.getStartTime())
                .endTime(groupBuyTeam.getEndTime())
                .targetCount(groupBuyTeam.getTargetCount())
                .completeCount(groupBuyTeam.getCompleteCount())
                .lockCount(groupBuyTeam.getLockCount())
                .teamStatusEnum(TeamStatusEnum.valueOf(groupBuyTeam.getStatus()))
                .notifyConfigVO(scoped(owner) ? mallTeamNotifyTarget(groupBuyTeam) : NotifyConfigVO.builder()
                        .notifyTypeEnum(NotifyTypeEnum.getByType(groupBuyTeam.getNotifyType()))
                        .notifyUrl(groupBuyTeam.getNotifyUrl())
                        .notifyMQ(teamSuccessTopic)
                        .build())
                .build();
    }

    @Override
    public LockOrderEntity findMallOrder(ActivityOwnerVO owner, String outTradeNo) {
        if (!scoped(owner)) {
            return null;
        }
        GroupBuyTeamOrder key = ownedOrder(owner, null, null);
        key.setOutTradeNo(outTradeNo);
        GroupBuyTeamOrder order = groupBuyTeamOrderDao.findMallOrder(key);
        // 兼容历史数据库排序规则，单号的大小写必须与已保存值一致。
        if (order == null || !Objects.equals(outTradeNo, order.getOutTradeNo())) {
            return null;
        }
        return toMallOrder(owner, order);
    }

    @Override
    public LockOrderEntity findMallOrderForReplay(ActivityOwnerVO owner, String outTradeNo) {
        GroupBuyTeamOrder order = groupBuyTeamOrderDao.findMallOrderForReplay(owner.getMallId(), outTradeNo);
        if (order == null) {
            return null;
        }
        // 商城内单号唯一，其他店铺的订单只作为占用冲突处理。历史排序规则下仍按原始单号核对大小写。
        if (!Objects.equals(owner.getMerchantId(), order.getMerchantId())
                || !Objects.equals(outTradeNo, order.getOutTradeNo())) {
            throw failure(ResponseCodeEnum.E0051);
        }
        return toMallOrder(owner, order);
    }

    private LockOrderEntity toMallOrder(ActivityOwnerVO owner, GroupBuyTeamOrder order) {
        return LockOrderEntity.builder()
                .owner(owner)
                .userId(order.getUserId())
                .teamId(order.getTeamId())
                .orderId(order.getOrderId())
                .activityId(order.getActivityId())
                .goodsId(order.getGoodsId())
                .externalGoodsId(order.getExternalGoodsId())
                .requestedTeamId(order.getRequestedTeamId())
                .requestedInviteId(order.getRequestedInviteId())
                .requestedTierId(order.getRequestedTierId())
                .source(order.getSource())
                .channel(order.getChannel())
                .isHeader(Integer.valueOf(1).equals(order.getIsHeader()))
                .originalPrice(order.getOriginalPrice())
                .deductionPrice(order.getDeductionPrice())
                .payPrice(order.getPayPrice())
                .outTradeNo(order.getOutTradeNo())
                .outTradeNoPayTime(order.getOutTradeNoPayTime())
                .reportedPaidAmount(order.getReportedPaidAmount())
                .reportedPaidAt(order.getReportedPaidAt())
                .createTime(order.getCreateTime())
                .startTime(order.getStartTime())
                .endTime(orderPaymentDeadline(order))
                .orderStatusEnum(OrderStatusEnum.valueOf(order.getStatus()))
                .build();
    }

    private boolean scoped(ActivityOwnerVO owner) {
        return owner != null && !owner.isLegacy();
    }

    private GroupBuyTeam ownedTeam(ActivityOwnerVO owner, String teamId) {
        return GroupBuyTeam.builder().mallId(owner.getMallId()).merchantId(owner.getMerchantId()).teamId(teamId).build();
    }

    private Date orderPaymentDeadline(GroupBuyTeamOrder order) {
        Date teamDeadline = order.getTeamSalesEndTime();
        Date orderDeadline = order.getEndTime();
        return teamDeadline != null && (orderDeadline == null || teamDeadline.before(orderDeadline))
                ? teamDeadline : orderDeadline;
    }

    private GroupBuyTeamOrder ownedOrder(ActivityOwnerVO owner, String orderId, String teamId) {
        return GroupBuyTeamOrder.builder().mallId(owner.getMallId()).merchantId(owner.getMerchantId())
                .orderId(orderId).teamId(teamId).build();
    }

    @Override
    public boolean isBlack(String resource, String channel) {
        return dccServiceImpl.isBlack(resource, channel);
    }

    @Override
    @Transactional(timeout = 500)
    public NotifyTaskEntity settleOrder(SettleOrderAggregate settleOrderAggregate) {
        UserEntity userEntity = settleOrderAggregate.getUserEntity();
        GroupBuyTeamEntity groupBuyTeamEntity = settleOrderAggregate.getGroupBuyTeamEntity();
        OrderPaySuccessEntity orderPaySuccessEntity = settleOrderAggregate.getOrderPaySuccessEntity();
        LockOrderEntity orderSnapshot = settleOrderAggregate.getLockOrderEntity();
        if (orderSnapshot != null && scoped(orderSnapshot.getOwner())) {
            return settleMallOrder(orderSnapshot, orderPaySuccessEntity);
        }
        log.info("结算开始，用户ID：{}，外部交易单号：{}", userEntity.getUserId(), orderPaySuccessEntity.getOutTradeNo());

        GroupBuyTeam lockedTeam = groupBuyTeamDao.getTeamByIdForUpdate(groupBuyTeamEntity.getTeamId());

        if (lockedTeam != null && lockedTeam.getEndTime() != null) {
            validatePaymentReportWindow(lockedTeam, orderPaySuccessEntity.getOutTradeNoPayTime());
        }

        // 更新订单状态为消费完成
        GroupBuyTeamOrder groupBuyTeamOrderReq = new GroupBuyTeamOrder();
        groupBuyTeamOrderReq.setUserId(orderPaySuccessEntity.getUserId());
        groupBuyTeamOrderReq.setOutTradeNo(orderPaySuccessEntity.getOutTradeNo());
        groupBuyTeamOrderReq.setOutTradeNoPayTime(orderPaySuccessEntity.getOutTradeNoPayTime());
        Integer updateOrderStatusCount = groupBuyTeamOrderDao.updateOrderStatusComplete(groupBuyTeamOrderReq);
        if (updateOrderStatusCount != 1) {
            throw new AppException(ResponseCodeEnum.UPDATE_ZERO.getCode(), ResponseCodeEnum.UPDATE_ZERO.getInfo());
        }

        // 更新拼团组队进度
        Integer updateTeamProgressCount = groupBuyTeamDao.updateTeamAddCompleteCount(groupBuyTeamEntity.getTeamId());
        if (updateTeamProgressCount != 1) {
            throw new AppException(ResponseCodeEnum.UPDATE_ZERO.getCode(), ResponseCodeEnum.UPDATE_ZERO.getInfo());
        }

        log.info("结算完成，用户ID：{}，外部交易单号：{}", userEntity.getUserId(), orderPaySuccessEntity.getOutTradeNo());

        // 尝试更新拼团组队为完成 - 由数据库按最新完成量判断是否为最后一笔，
        // 不使用事务外查询的完成量，避免并发结算时无人判定为最后一笔导致组队无法完成
        Integer updateTeamStatusCount = groupBuyTeamDao.updateTeamStatusComplete(groupBuyTeamEntity.getTeamId());
        // 最后一笔 - 拼团成功
        if (updateTeamStatusCount == 1) {
            log.info("拼团目标完成，组队ID：{}", groupBuyTeamEntity.getTeamId());
            // 回调任务
            List<GroupBuyTeamOrder> groupBuyTeamOrderList = groupBuyTeamOrderDao.getCompleteTeamOutTradeNoList(groupBuyTeamEntity.getTeamId());
            settlePaidOrders(ownedOrder(ActivityOwnerVO.LEGACY, null, groupBuyTeamEntity.getTeamId()), groupBuyTeamOrderList);
            if (lockedTeam != null && Boolean.TRUE.equals(lockedTeam.getSkipGroup())) {
                if (groupBuyTeamOrderList.size() != 1) {
                    throw new AppException(ResponseCodeEnum.UPDATE_ZERO.getCode(), ResponseCodeEnum.UPDATE_ZERO.getInfo());
                }
                skipGroupLedger.consume(groupBuyTeamOrderList.get(0).getOrderId());
            } else {
                skipGroupLedger.earn(groupBuyTeamOrderList);
            }
            List<String> outTradeNoList = new ArrayList<>();
            List<String> inviteUserIdList = new ArrayList<>();
            for (GroupBuyTeamOrder groupBuyTeamOrder : groupBuyTeamOrderList) {
                outTradeNoList.add(groupBuyTeamOrder.getOutTradeNo());
                if (StringUtils.isNotBlank(groupBuyTeamOrder.getInviteUserId())) {
                    inviteUserIdList.add(groupBuyTeamOrder.getInviteUserId());
                }
            }
            NotifyTypeEnum notifyTypeEnum = groupBuyTeamEntity.getNotifyConfigVO().getNotifyTypeEnum();
            String taskId = groupBuyTeamEntity.getTeamId() + Constants.UNDERSCORE + NotifyTaskTypeEnum.SETTLE.getType();
            NotifyTask notifyTask = NotifyTask.builder()
                    .activityId(groupBuyTeamEntity.getActivityId())
                    .teamId(groupBuyTeamEntity.getTeamId())
                    .taskId(taskId)
                    .taskType(NotifyTaskTypeEnum.SETTLE.getType())
                    .notifyType(notifyTypeEnum.getType())
                    .notifyUrl(notifyTypeEnum.equals(NotifyTypeEnum.HTTP) ? groupBuyTeamEntity.getNotifyConfigVO().getNotifyUrl() : null)
                    .notifyMQ(notifyTypeEnum.equals(NotifyTypeEnum.MQ) ? groupBuyTeamEntity.getNotifyConfigVO().getNotifyMQ() : null)
                    .notifyCount(0)
                    .notifyStatus(0)
                    .parameterJson(JSON.toJSONString(new HashMap<String, Object>(){{
                        put("teamId", groupBuyTeamEntity.getTeamId());
                        put("outTradeNoList", outTradeNoList);
                        put("inviteUserIdList", inviteUserIdList);
                    }}))
                    .build();
            notifyTaskDao.insert(notifyTask);

            return NotifyTaskEntity.builder()
                    .taskId(taskId)
                    .teamId(notifyTask.getTeamId())
                    .notifyTypeEnum(NotifyTypeEnum.getByType(notifyTask.getNotifyType()))
                    .notifyMQ(notifyTask.getNotifyMQ())
                    .notifyUrl(notifyTask.getNotifyUrl())
                    .notifyCount(notifyTask.getNotifyCount())
                    .parameterJson(notifyTask.getParameterJson())
                    .build();
        }
        return null;
    }

    private NotifyTaskEntity settleMallOrder(LockOrderEntity order, OrderPaySuccessEntity payment) {
        ActivityOwnerVO owner = order.getOwner();
        GroupBuyTeam teamKey = ownedTeam(owner, order.getTeamId());
        GroupBuyTeam team = groupBuyTeamDao.getScopedTeamForUpdate(teamKey);
        GroupBuyTeamOrder orderKey = ownedOrder(owner, order.getOrderId(), order.getTeamId());
        GroupBuyTeamOrder currentOrder = groupBuyTeamOrderDao.getScopedOrderForUpdate(orderKey);
        if (team == null || currentOrder == null) {
            throw failure(ResponseCodeEnum.UPDATE_ZERO);
        }
        validatePaymentTime(currentOrder, payment.getOutTradeNoPayTime());
        Date storedPaymentTime = payment.paymentTimeAtSecondPrecision();
        if ((OrderStatusEnum.COMPLETE.getCode().equals(currentOrder.getStatus())
                || OrderStatusEnum.SETTLED.getCode().equals(currentOrder.getStatus()))
                && Objects.equals(currentOrder.getOutTradeNoPayTime(), storedPaymentTime)) {
            return null;
        }
        if (!OrderStatusEnum.CREATE.getCode().equals(currentOrder.getStatus())
                || !TeamStatusEnum.PROGRESS.getStatus().equals(team.getStatus())) {
            throw failure(ResponseCodeEnum.UPDATE_ZERO);
        }
        validatePaymentReportWindow(team, payment.getOutTradeNoPayTime());
        orderKey.setOutTradeNoPayTime(storedPaymentTime);
        if (groupBuyTeamOrderDao.updateScopedOrderStatusComplete(orderKey) != 1
                || groupBuyTeamDao.incrementScopedCompleteCount(teamKey) != 1) {
            throw failure(ResponseCodeEnum.UPDATE_ZERO);
        }
        if (groupBuyTeamDao.completeScopedTeam(teamKey) != 1) {
            return null;
        }
        if (Boolean.TRUE.equals(team.getSkipGroup())) {
            // 升级前已锁定的免拼单继续核销原占用，原流水不能再重复记为贡献。
            skipGroupLedger.consume(currentOrder.getOrderId());
            settlePaidOrders(orderKey, List.of(currentOrder));
            mallTradeNotificationService.enqueueTeamCompleted(owner, team.getActivityId(), team.getTeamId(),
                    List.of(currentOrder.getOutTradeNo()), mallTeamNotifyTarget(team));
        } else {
            finishMallTeam(owner, team, orderKey, team.getTargetCount());
        }
        // 商城任务已写入独立投递队列，领域用返回值判断本笔结算促成成团。
        return NotifyTaskEntity.builder().teamId(team.getTeamId()).build();
    }

    private void validatePaymentReportWindow(GroupBuyTeam team, Date paidAt) {
        if (!paidAt.before(team.getEndTime())) {
            throw failure(ResponseCodeEnum.E0016);
        }
        Instant now = Instant.now();
        if (now.isBefore(team.getEndTime().toInstant())) {
            return;
        }
        Date deadline = team.getPaymentReportDeadline();
        if (deadline == null) {
            groupBuyTeamDao.openTeamPaymentWindow(team.getTeamId());
            deadline = groupBuyTeamDao.getPaymentReportDeadline(team.getTeamId());
        }
        if (deadline == null || !now.isBefore(deadline.toInstant())) {
            throw failure(ResponseCodeEnum.E0016);
        }
    }

    @Override
    @Transactional(timeout = 500)
    public boolean recordLatePayment(LockOrderEntity order, Date payTime) {
        ActivityOwnerVO owner = order.getOwner();
        if (!scoped(owner)) {
            return false;
        }
        GroupBuyTeam team = groupBuyTeamDao.getScopedTeamForUpdate(ownedTeam(owner, order.getTeamId()));
        if (team == null) {
            return false;
        }
        GroupBuyTeamOrder key = ownedOrder(owner, order.getOrderId(), order.getTeamId());
        GroupBuyTeamOrder current = groupBuyTeamOrderDao.getScopedOrderForUpdate(key);
        if (current == null || (!OrderStatusEnum.CLOSE.getCode().equals(current.getStatus())
                && !OrderStatusEnum.REFUND.getCode().equals(current.getStatus()))) {
            return false;
        }
        validatePaymentTime(current, payTime);
        Date storedPaymentTime = atSecondPrecision(payTime);
        if (current.getOutTradeNoPayTime() != null) {
            return Objects.equals(current.getOutTradeNoPayTime(), storedPaymentTime);
        }
        key.setOutTradeNoPayTime(storedPaymentTime);
        return groupBuyTeamOrderDao.recordScopedLatePayment(key) == 1;
    }

    private Date atSecondPrecision(Date time) {
        return new Date(Math.floorDiv(time.getTime(), 1000) * 1000);
    }

    private void validatePaymentTime(GroupBuyTeamOrder order, Date payTime) {
        if (payTime == null || order.getCreateTime() == null || payTime.before(order.getCreateTime())) {
            throw failure(ResponseCodeEnum.E0016);
        }
    }

    private AppException failure(ResponseCodeEnum code) {
        return new AppException(code.getCode(), code.getInfo());
    }

    @Override
    public int updateNotifyTaskSuccess(String taskId) {
        return notifyTaskDao.updateNotifyTaskSuccess(taskId);
    }

    @Override
    public int updateNotifyTaskRetry(String taskId) {
        return notifyTaskDao.updateNotifyTaskRetry(taskId);
    }

    @Override
    public int updateNotifyTaskFail(String taskId) {
        return notifyTaskDao.updateNotifyTaskFail(taskId);
    }

    // 团长已占一个位置。只给获准的请求递增计数，避免失败回减与其他请求交错。
    private static final String OCCUPY_TEAM_STOCK_SCRIPT = """
            local requested = tonumber(redis.call('get', KEYS[1]) or '0') + 1
            local recovered = tonumber(redis.call('get', KEYS[2]) or '0')
            if requested + 1 > tonumber(ARGV[1]) + recovered then
                return 0
            end
            redis.call('incr', KEYS[1])
            redis.call('pexpire', KEYS[1], ARGV[2])
            redis.call('pexpire', KEYS[2], ARGV[2])
            return 1
            """;

    @Override
    public boolean occupyTeamStock(Integer target, Integer validTime, String teamStockOccupyKey, String teamStockRecoverKey) {
        Long occupied = redissonClient.getScript(StringCodec.INSTANCE).eval(RScript.Mode.READ_WRITE,
                OCCUPY_TEAM_STOCK_SCRIPT, RScript.ReturnType.INTEGER,
                Arrays.asList(teamStockOccupyKey, teamStockRecoverKey),
                String.valueOf(target), String.valueOf(getTeamStockExpire(validTime).toMillis()));
        return Long.valueOf(1).equals(occupied);
    }

    @Override
    public Long recoverTeamStock(String teamStockRecoverKey, Integer validTime) {
        // teamID为空 - 团长锁单失败，不需要恢复
        if (StringUtils.isBlank(teamStockRecoverKey)) {
            return 0L;
        }
        RAtomicLong teamStockRecover = redissonClient.getAtomicLong(teamStockRecoverKey);
        long recoverCount = teamStockRecover.incrementAndGet();
        teamStockRecover.expire(getTeamStockExpire(validTime));
        return recoverCount;
    }

    /**
     * 组队库存相关 Key 的过期时间：拼团有效时间 + 60分钟
     */
    private Duration getTeamStockExpire(Integer validTime) {
        return Duration.ofMinutes((validTime == null ? 0 : validTime) + 60L);
    }

    /**
     * 按订单幂等恢复可用位置：防重标记写入成功才将恢复量+1，两步在同一 Lua 脚本中原子执行
     * KEYS[1] 防重标记Key，KEYS[2] 恢复Key，ARGV[1] 防重标记与恢复Key的过期时间（毫秒）
     */
    private static final String RECOVER_TEAM_STOCK_ONCE_SCRIPT =
            "if redis.call('set', KEYS[1], '1', 'NX', 'PX', ARGV[1]) then " +
            "    local recoverCount = redis.call('incr', KEYS[2]) " +
            "    redis.call('pexpire', KEYS[2], ARGV[1]) " +
            "    return recoverCount " +
            "end " +
            "return -1";

    @Override
    public Long recoverTeamStockOnce(String teamStockRecoverKey, String orderId, Integer validTime) {
        // 防重标记与库存计数使用相同的过期时间。
        long expireMillis = getTeamStockExpire(validTime).toMillis();
        String recoverOnceKey = teamStockRecoverKey + Constants.UNDERSCORE + orderId;
        Long recoverCount = redissonClient.getScript(StringCodec.INSTANCE).eval(RScript.Mode.READ_WRITE,
                RECOVER_TEAM_STOCK_ONCE_SCRIPT, RScript.ReturnType.INTEGER,
                Arrays.asList(recoverOnceKey, teamStockRecoverKey), String.valueOf(expireMillis));
        return recoverCount == null || recoverCount < 0 ? null : recoverCount;
    }

    @Override
    public RefundThreadTaskAggregate getRefundThreadTaskResAggregate(PreRefundEntity preRefundEntity) {
        ActivityOwnerVO owner = preRefundEntity.getOwner();
        boolean scoped = scoped(owner);
        GroupBuyTeamOrder groupBuyTeamOrderReq = scoped ? ownedOrder(owner, null, null) : new GroupBuyTeamOrder();
        groupBuyTeamOrderReq.setUserId(preRefundEntity.getUserId());
        groupBuyTeamOrderReq.setOutTradeNo(preRefundEntity.getOutTradeNo());
        groupBuyTeamOrderReq.setSource(preRefundEntity.getSource());
        groupBuyTeamOrderReq.setChannel(preRefundEntity.getChannel());
        GroupBuyTeamOrder groupBuyTeamOrder = scoped ? groupBuyTeamOrderDao.findMallOrder(groupBuyTeamOrderReq)
                : groupBuyTeamOrderDao.getPreRefundOrder(groupBuyTeamOrderReq);
        if (groupBuyTeamOrder == null || (scoped && (!Objects.equals(groupBuyTeamOrder.getOutTradeNo(), preRefundEntity.getOutTradeNo())
                || !Objects.equals(groupBuyTeamOrder.getUserId(), preRefundEntity.getUserId())
                || (preRefundEntity.getOrderId() != null && !preRefundEntity.getOrderId().equals(groupBuyTeamOrder.getOrderId()))))) {
            return null;
        }
        GroupBuyTeam groupBuyTeam = null;
        if (StringUtils.isNotBlank(groupBuyTeamOrder.getTeamId())) {
            groupBuyTeam = scoped ? groupBuyTeamDao.getScopedTeam(ownedTeam(owner, groupBuyTeamOrder.getTeamId()))
                    : groupBuyTeamDao.getTeamById(groupBuyTeamOrder.getTeamId());
        }
        return RefundThreadTaskAggregate.builder()
                .preRefundOrderEntity(PreRefundOrderEntity.builder()
                        .userId(groupBuyTeamOrder.getUserId())
                        .teamId(groupBuyTeamOrder.getTeamId())
                        .orderId(groupBuyTeamOrder.getOrderId())
                        .isHeader(Integer.valueOf(1).equals(groupBuyTeamOrder.getIsHeader()))
                        .orderStatusEnum(OrderStatusEnum.valueOf(groupBuyTeamOrder.getStatus()))
                        .build())
                .groupBuyTeamEntity(groupBuyTeam == null ? null : GroupBuyTeamEntity.builder()
                        .owner(owner)
                        .teamId(groupBuyTeam.getTeamId())
                        .activityId(groupBuyTeam.getActivityId())
                        .teamStatusEnum(TeamStatusEnum.valueOf(groupBuyTeam.getStatus()))
                        .notifyConfigVO(NotifyConfigVO.builder()
                                .notifyTypeEnum(NotifyTypeEnum.getByType(groupBuyTeam.getNotifyType()))
                                .refundNotifyMQ(groupBuyTeam.getRefundNotifyMQ())
                                .headerRefundNotifyUrl(groupBuyTeam.getHeaderRefundNotifyUrl())
                                .headerRefundNotifyMQ(groupBuyTeam.getHeaderRefundNotifyMQ())
                                .build())
                        .build())
                .build();
    }

    private NotifyTaskEntity transferHeaderOrEndEmptyTeam(RefundOrderEntity refundOrder, GroupBuyTeam team) {
        if (refundOrder.isTimeoutRefund() || endTeamIfEmpty(refundOrder, team)) {
            return null;
        }
        if (!Integer.valueOf(1).equals(groupBuyTeamOrderDao.getOrderHeaderFlag(refundOrder.getTeamId(), refundOrder.getOrderId()))) {
            return null;
        }
        String newHeaderUserId = groupBuyTeamOrderDao.getNewHeaderUserId(refundOrder.getTeamId());
        if (StringUtils.isBlank(newHeaderUserId)) {
            return null;
        }
        Integer updated = groupBuyTeamOrderDao.updateUserIsHeader(refundOrder.getTeamId(), newHeaderUserId);
        if (updated != 1) {
            throw new AppException(ResponseCodeEnum.UPDATE_ZERO.getCode(), ResponseCodeEnum.UPDATE_ZERO.getInfo());
        }
        return scoped(refundOrder.getOwner()) ? null : insertHeaderNotify(newHeaderUserId, refundOrder.getOrderId(), team);
    }

    private boolean endTeamIfEmpty(RefundOrderEntity refundOrder, GroupBuyTeam team) {
        ActivityOwnerVO owner = refundOrder.getOwner();
        String teamId = refundOrder.getTeamId();
        GroupBuyTeam teamKey = scoped(owner) ? ownedTeam(owner, teamId) : GroupBuyTeam.builder().teamId(teamId).build();
        if (groupBuyTeamDao.failEmptyTeam(teamKey) == 0) {
            return false;
        }
        inviteDao.inviteExpire(List.of(teamId));
        if (scoped(owner)) {
            // 超时任务可能已处理部分订单，主动退单收尾时仍须通知这些订单。
            List<String> timedOutOrders = groupBuyTeamOrderDao.listScopedTimeoutTradeNos(ownedOrder(owner, null, teamId));
            if (!timedOutOrders.isEmpty()) {
                mallTradeNotificationService.enqueueTeamTimeout(owner, team.getActivityId(), teamId,
                        timedOutOrders, mallTeamNotifyTarget(team));
            }
        }
        return true;
    }

    private GroupBuyTeam lockRefundTeam(RefundOrderEntity order) {
        ActivityOwnerVO owner = order.getOwner();
        if (!scoped(owner)) {
            return groupBuyTeamDao.getTeamByIdForUpdate(order.getTeamId());
        }
        GroupBuyTeam team = groupBuyTeamDao.getScopedTeamForUpdate(ownedTeam(owner, order.getTeamId()));
        if (team == null || (order.isTimeoutRefund() && !TeamStatusEnum.PROGRESS.getStatus().equals(team.getStatus()))) {
            throw failure(ResponseCodeEnum.UPDATE_ZERO);
        }
        return team;
    }

    private GroupBuyTeamOrder updateRefundedOrder(RefundOrderEntity refund, OrderStatusEnum expected, OrderStatusEnum target) {
        ActivityOwnerVO owner = refund.getOwner();
        boolean scoped = scoped(owner);
        GroupBuyTeamOrder key = scoped ? ownedOrder(owner, refund.getOrderId(), refund.getTeamId()) : new GroupBuyTeamOrder();
        key.setUserId(refund.getUserId());
        key.setOrderId(refund.getOrderId());
        key.setStatus(expected.getCode());
        key.setTargetStatus(target.getCode());
        key.setTimeoutRefund(refund.isTimeoutRefund());
        GroupBuyTeamOrder scopedOrder = scoped ? groupBuyTeamOrderDao.getScopedOrderForUpdate(key) : null;
        if (scoped && scopedOrder == null) {
            throw failure(ResponseCodeEnum.UPDATE_ZERO);
        }
        if (groupBuyTeamOrderDao.updateOrderStatusRefund(key) != 1) {
            throw failure(ResponseCodeEnum.UPDATE_ZERO);
        }
        return scopedOrder;
    }

    private String refundTaskPayload(RefundOrderEntity order, NotifyTaskTypeEnum taskType) {
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("type", taskType.getType());
        parameters.put("userId", order.getUserId());
        parameters.put("teamId", order.getTeamId());
        parameters.put("orderId", order.getOrderId());
        parameters.put("outTradeNo", order.getOutTradeNo());
        parameters.put("activityId", order.getActivityId());
        if (scoped(order.getOwner())) {
            parameters.put("mallId", order.getOwner().getMallId());
            parameters.put("merchantId", order.getOwner().getMerchantId());
        }
        return JSON.toJSONString(parameters);
    }

    @Override
    @Transactional(timeout = 500)
    public RefundNotifyTasks teamInCompleteUnPaidRefund(RefundOrderAggregate teamInCompleteUnPaidRefundAggregate) {
        // 与结算、参团使用相同的组队写入顺序。
        GroupBuyTeam lockedTeam = lockRefundTeam(teamInCompleteUnPaidRefundAggregate.getRefundOrderEntity());
        return closeUnpaidOrder(teamInCompleteUnPaidRefundAggregate, lockedTeam);
    }

    private RefundNotifyTasks closeUnpaidOrder(RefundOrderAggregate teamInCompleteUnPaidRefundAggregate,
                                              GroupBuyTeam lockedTeam) {
        // 更新订单状态为退单
        RefundOrderEntity refundOrderEntity = teamInCompleteUnPaidRefundAggregate.getRefundOrderEntity();
        TeamProgressVO teamProgressVO = teamInCompleteUnPaidRefundAggregate.getTeamProgressVO();
        // 未支付退单 - 原状态必须为已创建，与结算并发已变为已支付时更新失败并回滚
        GroupBuyTeamOrder scopedOrder = updateRefundedOrder(refundOrderEntity, OrderStatusEnum.CREATE, OrderStatusEnum.CLOSE);

        // 更新拼团组队 - 锁单量-1
        GroupBuyTeam groupBuyTeamReq = scopedOrder == null ? new GroupBuyTeam()
                : ownedTeam(refundOrderEntity.getOwner(), refundOrderEntity.getTeamId());
        groupBuyTeamReq.setLockCount(teamProgressVO.getLockCount());
        groupBuyTeamReq.setTeamId(refundOrderEntity.getTeamId());
        Integer updateTeamCount = groupBuyTeamDao.updateTeamByTeamInCompleteUnPaidRefund(groupBuyTeamReq);
        if (updateTeamCount != 1) {
            throw new AppException(ResponseCodeEnum.UPDATE_ZERO.getCode(), ResponseCodeEnum.UPDATE_ZERO.getInfo());
        }

        if (lockedTeam != null && Boolean.TRUE.equals(lockedTeam.getSkipGroup())) {
            skipGroupLedger.release(refundOrderEntity.getOrderId());
        }
        NotifyTaskEntity headerTask = transferHeaderOrEndEmptyTeam(refundOrderEntity, lockedTeam);

        // 回调任务
        String taskId = refundOrderEntity.getTeamId() + Constants.UNDERSCORE +
                NotifyTaskTypeEnum.TEAM_INCOMPLETE_UNPAID_REFUND.getType() + Constants.UNDERSCORE +
                refundOrderEntity.getOrderId();
        NotifyTask notifyTask = NotifyTask.builder()
                .activityId(refundOrderEntity.getActivityId())
                .teamId(refundOrderEntity.getTeamId())
                .taskId(taskId)
                .taskType(NotifyTaskTypeEnum.TEAM_INCOMPLETE_UNPAID_REFUND.getType())
                .notifyType(NotifyTypeEnum.MQ.getType())
                .notifyMQ(orderRefundTopic)
                .notifyStatus(0)
                .notifyCount(0)
                .parameterJson(refundTaskPayload(refundOrderEntity, NotifyTaskTypeEnum.TEAM_INCOMPLETE_UNPAID_REFUND))
                .build();
        notifyTaskDao.insert(notifyTask);

        NotifyTaskEntity refundTask = NotifyTaskEntity.builder()
                .taskId(taskId)
                .teamId(notifyTask.getTeamId())
                .notifyTypeEnum(NotifyTypeEnum.getByType(notifyTask.getNotifyType()))
                .notifyMQ(notifyTask.getNotifyMQ())
                .notifyCount(notifyTask.getNotifyCount())
                .parameterJson(notifyTask.getParameterJson())
                .build();
        return new RefundNotifyTasks(refundTask, headerTask);
    }

    @Override
    @Transactional(timeout = 500)
    public RefundNotifyTasks teamInCompletePaidRefund(RefundOrderAggregate teamInCompletePaidRefundAggregate) {
        // 更新订单状态为退单
        RefundOrderEntity refundOrderEntity = teamInCompletePaidRefundAggregate.getRefundOrderEntity();
        // 与结算、参团使用相同的组队写入顺序。
        GroupBuyTeam lockedTeam = lockRefundTeam(refundOrderEntity);
        TeamProgressVO teamProgressVO = teamInCompletePaidRefundAggregate.getTeamProgressVO();
        // 已支付退单 - 原状态必须为已支付
        GroupBuyTeamOrder scopedOrder = updateRefundedOrder(refundOrderEntity, OrderStatusEnum.COMPLETE, OrderStatusEnum.REFUND);

        // 更新拼团组队 - 锁单量-1，完成量-1
        GroupBuyTeam groupBuyTeamReq = scopedOrder == null ? new GroupBuyTeam()
                : ownedTeam(refundOrderEntity.getOwner(), refundOrderEntity.getTeamId());
        groupBuyTeamReq.setLockCount(teamProgressVO.getLockCount());
        groupBuyTeamReq.setCompleteCount(teamProgressVO.getCompleteCount());
        groupBuyTeamReq.setTeamId(refundOrderEntity.getTeamId());
        Integer updateTeamCount = groupBuyTeamDao.updateTeamByTeamInCompletePaidRefund(groupBuyTeamReq);
        if (updateTeamCount != 1) {
            throw new AppException(ResponseCodeEnum.UPDATE_ZERO.getCode(), ResponseCodeEnum.UPDATE_ZERO.getInfo());
        }

        NotifyTaskEntity headerTask = transferHeaderOrEndEmptyTeam(refundOrderEntity, lockedTeam);

        // 回调任务
        String taskId = refundOrderEntity.getTeamId() + Constants.UNDERSCORE +
                NotifyTaskTypeEnum.TEAM_INCOMPLETE_PAID_REFUND.getType() + Constants.UNDERSCORE +
                refundOrderEntity.getOrderId();
        NotifyTask notifyTask = NotifyTask.builder()
                .taskId(taskId)
                .activityId(refundOrderEntity.getActivityId())
                .teamId(refundOrderEntity.getTeamId())
                .taskType(NotifyTaskTypeEnum.TEAM_INCOMPLETE_PAID_REFUND.getType())
                .notifyType(NotifyTypeEnum.MQ.getType())
                .notifyMQ(orderRefundTopic)
                .notifyStatus(0)
                .notifyCount(0)
                .parameterJson(refundTaskPayload(refundOrderEntity, NotifyTaskTypeEnum.TEAM_INCOMPLETE_PAID_REFUND))
                .build();
        notifyTaskDao.insert(notifyTask);

        NotifyTaskEntity refundTask = NotifyTaskEntity.builder()
                .taskId(taskId)
                .teamId(notifyTask.getTeamId())
                .notifyTypeEnum(NotifyTypeEnum.getByType(notifyTask.getNotifyType()))
                .notifyMQ(notifyTask.getNotifyMQ())
                .notifyCount(notifyTask.getNotifyCount())
                .parameterJson(notifyTask.getParameterJson())
                .build();
        return new RefundNotifyTasks(refundTask, headerTask);
    }

    @Override
    @Transactional(timeout = 500)
    public NotifyTaskEntity teamCompletePaidRefund(RefundOrderAggregate teamCompletePaidRefundAggregate) {
        // 更新订单状态为退单
        RefundOrderEntity refundOrderEntity = teamCompletePaidRefundAggregate.getRefundOrderEntity();
        // 与结算、参团使用相同的组队写入顺序。
        lockRefundTeam(refundOrderEntity);
        TeamProgressVO teamProgressVO = teamCompletePaidRefundAggregate.getTeamProgressVO();
        // 新成团订单从结算完成退单，历史成团订单仍从已支付退单。
        OrderStatusEnum expected = refundOrderEntity.getExpectedStatus() == OrderStatusEnum.SETTLED
                ? OrderStatusEnum.SETTLED : OrderStatusEnum.COMPLETE;
        GroupBuyTeamOrder scopedOrder = updateRefundedOrder(refundOrderEntity, expected, OrderStatusEnum.REFUND);

        // 更新拼团组队 - 锁单量-1，完成量-1，拼团组队状态由数据库按扣减后的完成量判断（全部退完为失败，否则为完成 - 存在退单）
        GroupBuyTeam groupBuyTeamReq = scopedOrder == null ? new GroupBuyTeam()
                : ownedTeam(refundOrderEntity.getOwner(), refundOrderEntity.getTeamId());
        groupBuyTeamReq.setLockCount(teamProgressVO.getLockCount());
        groupBuyTeamReq.setCompleteCount(teamProgressVO.getCompleteCount());
        groupBuyTeamReq.setTeamId(refundOrderEntity.getTeamId());
        Integer updateTeamCount = groupBuyTeamDao.updateTeamByTeamCompletePaidRefund(groupBuyTeamReq);
        if (updateTeamCount != 1) {
            throw new AppException(ResponseCodeEnum.UPDATE_ZERO.getCode(), ResponseCodeEnum.UPDATE_ZERO.getInfo());
        }


        // 回调任务
        String taskId = refundOrderEntity.getTeamId() + Constants.UNDERSCORE +
                NotifyTaskTypeEnum.TEAM_COMPLETE_PAID_REFUND.getType() + Constants.UNDERSCORE +
                refundOrderEntity.getOrderId();
        NotifyTask notifyTask = NotifyTask.builder()
                .taskId(taskId)
                .activityId(refundOrderEntity.getActivityId())
                .teamId(refundOrderEntity.getTeamId())
                .taskType(NotifyTaskTypeEnum.TEAM_COMPLETE_PAID_REFUND.getType())
                .notifyType(NotifyTypeEnum.MQ.getType())
                .notifyMQ(orderRefundTopic)
                .notifyStatus(0)
                .notifyCount(0)
                .parameterJson(refundTaskPayload(refundOrderEntity, NotifyTaskTypeEnum.TEAM_COMPLETE_PAID_REFUND))
                .build();
        notifyTaskDao.insert(notifyTask);

        return NotifyTaskEntity.builder()
                .taskId(taskId)
                .teamId(notifyTask.getTeamId())
                .notifyTypeEnum(NotifyTypeEnum.getByType(notifyTask.getNotifyType()))
                .notifyMQ(notifyTask.getNotifyMQ())
                .notifyCount(notifyTask.getNotifyCount())
                .parameterJson(notifyTask.getParameterJson())
                .build();
    }

    private NotifyTaskEntity insertHeaderNotify(String newLeaderUserId, String orderId, GroupBuyTeam team) {
        NotifyTypeEnum notifyType = NotifyTypeEnum.getByType(team.getNotifyType());
        // HTTP 回调方式且商户未配置团长退单补偿回调地址 - 商户不接收该通知，不生成回调任务
        if (NotifyTypeEnum.HTTP.equals(notifyType)
                && StringUtils.isBlank(team.getHeaderRefundNotifyUrl())) {
            log.info("未配置团长退单补偿回调地址，不生成新团长回调任务，组队ID：{}，新团长ID：{}", team.getTeamId(), newLeaderUserId);
            return null;
        }
        // 回调任务
        String taskId = team.getTeamId() + Constants.UNDERSCORE +
                NotifyTaskTypeEnum.NEW_HEADER.getType() + Constants.UNDERSCORE +
                orderId;
        NotifyTask notifyTask = NotifyTask.builder()
                .taskId(taskId)
                .activityId(team.getActivityId())
                .teamId(team.getTeamId())
                .taskType(NotifyTaskTypeEnum.NEW_HEADER.getType())
                .notifyType(notifyType.getType())
                .notifyUrl(notifyType.equals(NotifyTypeEnum.HTTP) ? team.getHeaderRefundNotifyUrl() : null)
                .notifyMQ(notifyType.equals(NotifyTypeEnum.MQ) ? headerRefundTopic : null)
                .notifyStatus(0)
                .notifyCount(0)
                .parameterJson(JSON.toJSONString(new HashMap<String, Object>() {{
                    put("type", NotifyTaskTypeEnum.NEW_HEADER.getType());
                    put("userId", newLeaderUserId);
                    put("teamId", team.getTeamId());
                    put("teamStatus", team.getStatus());
                }}))
                .build();
        notifyTaskDao.insert(notifyTask);
        return NotifyTaskEntity.builder()
                .taskId(taskId)
                .teamId(team.getTeamId())
                .notifyTypeEnum(notifyType)
                .notifyMQ(notifyTask.getNotifyMQ())
                .notifyUrl(notifyTask.getNotifyUrl())
                .notifyCount(notifyTask.getNotifyCount())
                .parameterJson(notifyTask.getParameterJson())
                .build();
    }

    @Override
    public Date getTimeoutScanCutoff() {
        return groupBuyTeamDao.getTimeoutScanCutoff();
    }

    @Override
    public int openExpiredPaymentWindows(Date cutoff, int limit) {
        return groupBuyTeamDao.openExpiredPaymentWindows(cutoff, limit);
    }

    @Override
    public List<TimeoutTeamVO> getTimeoutTeamPage(Date cutoff, TimeoutTeamVO afterTeam, int limit) {
        Date afterDeadline = afterTeam == null ? null : afterTeam.deadline();
        Long afterTeamId = afterTeam == null ? null : afterTeam.id();
        return groupBuyTeamDao.getTimeoutTeamPage(cutoff, afterDeadline, afterTeamId, limit).stream()
                .map(team -> new TimeoutTeamVO(team.getId(), team.getTeamId(), team.getPaymentReportDeadline()))
                .toList();
    }

    @Override
    public List<TimedOutMallTeamVO> findMallTeamsReadyForVirtualCompletion(List<String> timeoutTeamIdList) {
        if (timeoutTeamIdList.isEmpty()) {
            return List.of();
        }
        return groupBuyTeamDao.listVirtualTeamsReadyToComplete(timeoutTeamIdList).stream()
                .map(team -> new TimedOutMallTeamVO(ActivityOwnerVO.merchant(team.getMallId(), team.getMerchantId()),
                        team.getActivityId(), team.getTeamId(), mallTeamNotifyTarget(team)))
                .toList();
    }

    @Override
    @Transactional(timeout = 500)
    public boolean completeExpiredVirtualTeam(ActivityOwnerVO owner, String teamId) {
        if (!scoped(owner)) {
            return false;
        }
        // 结算、退单、关停与虚拟成团都通过组队行锁串行化。
        GroupBuyTeam teamKey = ownedTeam(owner, teamId);
        GroupBuyTeam team = groupBuyTeamDao.getScopedTeamForUpdate(teamKey);
        if (team == null || !TeamStatusEnum.PROGRESS.getStatus().equals(team.getStatus())
                || Boolean.TRUE.equals(team.getSkipGroup()) || Boolean.TRUE.equals(team.getVirtualCompletionBlocked())
                || team.getMinimumRealPaidCount() == null || team.getMinimumRealPaidCount() < 2
                || team.getCompleteCount() < team.getMinimumRealPaidCount()
                || team.getCompleteCount() >= team.getTargetCount()
                || Instant.now().isBefore(team.getEndTime().toInstant())) {
            return false;
        }
        Date deadline = team.getPaymentReportDeadline();
        if (deadline == null) {
            groupBuyTeamDao.openTeamPaymentWindow(teamId);
            deadline = groupBuyTeamDao.getPaymentReportDeadline(teamId);
        }
        if (deadline == null || Instant.now().isBefore(deadline.toInstant())) {
            return false;
        }

        GroupBuyTeamOrder orderKey = ownedOrder(owner, null, teamId);
        List<GroupBuyTeamOrder> paidOrders = groupBuyTeamOrderDao.getScopedCompleteTeamOrders(orderKey);
        if (paidOrders.size() != team.getCompleteCount()) {
            throw failure(ResponseCodeEnum.UPDATE_ZERO);
        }
        NotifyConfigVO notifyTarget = mallTeamNotifyTarget(team);
        for (GroupBuyTeamOrder order : groupBuyTeamOrderDao.listScopedUnpaidTeamOrders(orderKey)) {
            RefundOrderEntity unpaid = RefundOrderEntity.builder().owner(owner)
                    .teamId(teamId).activityId(team.getActivityId()).orderId(order.getOrderId())
                    .userId(order.getUserId()).outTradeNo(order.getOutTradeNo()).timeoutRefund(true).build();
            // 同一事务内复用关单和库存回补任务，保留已付款订单。
            closeUnpaidOrder(RefundOrderAggregate.buildTeamInCompleteUnPaidRefundAggregate(unpaid, -1), team);
            mallTradeNotificationService.enqueueOrderClose(owner, team.getActivityId(), teamId, order.getOrderId(),
                    order.getOutTradeNo(), notifyTarget);
        }
        teamKey.setCompleteCount(paidOrders.size());
        if (groupBuyTeamDao.completeVirtualTeam(teamKey) != 1) {
            throw failure(ResponseCodeEnum.UPDATE_ZERO);
        }
        inviteDao.inviteExpire(List.of(teamId));
        settlePaidOrders(orderKey, paidOrders);
        skipGroupLedger.earn(paidOrders);
        mallTradeNotificationService.enqueueVirtuallyCompletedTeam(owner, team.getActivityId(), teamId,
                paidOrders.stream().map(GroupBuyTeamOrder::getOutTradeNo).toList(),
                team.getTargetCount() - paidOrders.size(), notifyTarget);
        return true;
    }

    @Override
    public int failExpiredLegacyTeams(List<String> timeoutTeamIdList) {
        return timeoutTeamIdList.isEmpty() ? 0 : groupBuyTeamDao.updateTimeoutTeamFail(timeoutTeamIdList);
    }

    private NotifyConfigVO mallTeamNotifyTarget(GroupBuyTeam team) {
        String type = team.getNotifyType();
        return NotifyConfigVO.builder()
                .notifyTypeEnum(type == null ? NotifyTypeEnum.HTTP : NotifyTypeEnum.getByType(type))
                .notifyUrl(team.getNotifyUrl())
                .notifyExchange(team.getNotifyExchange())
                .notifyMQ(team.getNotifyMQ())
                .build();
    }

    @Override
    public List<TimedOutMallTeamVO> findMallTeamsReadyToFail(List<String> timeoutTeamIdList) {
        if (timeoutTeamIdList.isEmpty()) {
            return List.of();
        }
        return groupBuyTeamDao.listScopedTeamsReadyToFail(timeoutTeamIdList).stream()
                .map(team -> new TimedOutMallTeamVO(ActivityOwnerVO.merchant(team.getMallId(), team.getMerchantId()),
                        team.getActivityId(), team.getTeamId(), mallTeamNotifyTarget(team)))
                .toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<List<String>> failTimedOutMallTeam(ActivityOwnerVO owner, String teamId) {
        if (groupBuyTeamDao.failScopedTimeoutTeam(ownedTeam(owner, teamId)) != 1) {
            return Optional.empty();
        }
        return Optional.of(groupBuyTeamOrderDao.listScopedTimeoutTradeNos(ownedOrder(owner, null, teamId)));
    }

    @Override
    public List<TimeoutOrderVO> getTimeoutOrderPage(List<String> timeoutTeamIdList, long afterOrderId, int limit) {
        if (timeoutTeamIdList.isEmpty()) {
            return List.of();
        }
        List<GroupBuyTeamOrder> orders = groupBuyTeamOrderDao.getTimeoutOrderPage(timeoutTeamIdList, afterOrderId, limit);
        List<TimeoutOrderVO> result = new ArrayList<>(orders.size());
        for (GroupBuyTeamOrder order : orders) {
            ActivityOwnerVO owner = StringUtils.isBlank(order.getMallId()) ? null
                    : ActivityOwnerVO.merchant(order.getMallId(), order.getMerchantId());
            PreRefundEntity preRefund = PreRefundEntity.builder()
                    .owner(owner)
                    .orderId(order.getOrderId())
                    .userId(order.getUserId())
                    .outTradeNo(order.getOutTradeNo())
                    .source(order.getSource())
                    .channel(order.getChannel())
                    .build();
            result.add(new TimeoutOrderVO(order.getId(), preRefund));
        }
        return result;
    }

    @Override
    public List<NotifyTaskEntity> getUnNotifyTeamSuccessTask() {
        return getTaskList(notifyTaskDao::getUnNotifyTeamSuccessTaskList, teamSuccessTopic);
    }

    @Override
    public List<NotifyTaskEntity> getUnNotifyOrderRefundTask() {
        return getTaskList(notifyTaskDao::getUnNotifyOrderRefundTaskList, orderRefundTopic);
    }

    @Override
    public List<NotifyTaskEntity> getUnNotifyHeaderRefundTask() {
        return getTaskList(notifyTaskDao::getUnNotifyHeaderRefundTaskList, headerRefundTopic);
    }

    /**
     * 通用获取未回调任务集合
     * @param taskSupplier 函数式接口 - 获取任务列表
     * @param topic 主题
     * @return
     */
    public List<NotifyTaskEntity> getTaskList(Supplier<List<NotifyTask>> taskSupplier, String topic) {
        List<NotifyTask> notifyTaskList = taskSupplier.get();
        if (notifyTaskList == null || notifyTaskList.isEmpty()) {
            return null;
        }
        List<NotifyTaskEntity> notifyTaskEntityList = new ArrayList<>();
        for (NotifyTask notifyTask : notifyTaskList) {
            notifyTaskEntityList.add(NotifyTaskEntity.builder()
                    .taskId(notifyTask.getTaskId())
                    .teamId(notifyTask.getTeamId())
                    .notifyTypeEnum(NotifyTypeEnum.getByType(notifyTask.getNotifyType()))
                    .notifyUrl(notifyTask.getNotifyUrl())
                    .notifyMQ(topic)
                    .notifyCount(notifyTask.getNotifyCount())
                    .parameterJson(notifyTask.getParameterJson())
                    .build());
        }
        return notifyTaskEntityList;
    }

    @Override
    @Transactional
    public boolean updateRefundNoAndRefundTime(String userId, String outTradeNo, String outRefundNo, Date outRefundNoCompleteTime) {
        if (StringUtils.isAnyBlank(userId, outTradeNo, outRefundNo) || outRefundNoCompleteTime == null) {
            return false;
        }
        GroupBuyTeamOrder groupBuyTeamOrderReq = new GroupBuyTeamOrder();
        groupBuyTeamOrderReq.setUserId(userId);
        groupBuyTeamOrderReq.setOutTradeNo(outTradeNo);
        groupBuyTeamOrderReq.setOutRefundNo(outRefundNo);
        groupBuyTeamOrderReq.setOutRefundNoCompleteTime(outRefundNoCompleteTime);
        List<GroupBuyTeamOrder> matches = groupBuyTeamOrderDao.legacyRefundCandidates(groupBuyTeamOrderReq);
        if (matches.size() != 1) {
            return false;
        }
        GroupBuyTeamOrder matched = matches.get(0);
        if (!userId.equals(matched.getUserId()) || !outTradeNo.equals(matched.getOutTradeNo())) {
            return false;
        }
        if (matched.getOutRefundNo() != null) {
            return outRefundNo.equals(matched.getOutRefundNo());
        }
        groupBuyTeamOrderReq.setOrderId(matched.getOrderId());
        if (groupBuyTeamOrderDao.updateRefundNoAndRefundTime(groupBuyTeamOrderReq) != 1) {
            throw failure(ResponseCodeEnum.UPDATE_ZERO);
        }
        skipGroupLedger.revokeEarning(matched.getOrderId());
        return true;
    }

    @Override
    @Transactional(timeout = 500)
    public InviteEntity invite(String userId, String teamId) {
        return invite(null, userId, teamId);
    }

    @Override
    @Transactional(timeout = 500)
    public InviteEntity invite(ActivityOwnerVO owner, String userId, String teamId) {
        // 签发邀请码与空团结束使用同一组队行锁，防止失效后又写入有效邀请码。
        GroupBuyTeam team = scoped(owner) ? groupBuyTeamDao.getScopedTeamForUpdate(ownedTeam(owner, teamId))
                : groupBuyTeamDao.getTeamByIdForUpdate(teamId);
        if (team == null || !TeamStatusEnum.PROGRESS.getStatus().equals(team.getStatus())
                || team.getEndTime().before(new Date()) || checkUserInTeam(owner, userId, teamId) < 1) {
            throw failure(ResponseCodeEnum.E0015);
        }
        return createInvite(userId, teamId, team);
    }

    private InviteEntity createInvite(String userId, String teamId, GroupBuyTeam groupBuyTeam) {
        Invite inviteReq = new Invite();
        inviteReq.setInviteUserId(userId);
        inviteReq.setTeamId(teamId);
        Invite invite = inviteDao.getInviteByUserIdWithTeamId(inviteReq);
        if (invite != null) {
            return InviteEntity.builder()
                    .inviteUserId(userId)
                    .teamId(teamId)
                    .inviteId(invite.getInviteId())
                    .startTime(invite.getStartTime())
                    .endTime(invite.getEndTime())
                    .build();
        }

        String inviteId = getInviteId(userId, teamId);
        Date startTime = new Date();
        inviteDao.insert(Invite.builder()
                        .inviteUserId(userId)
                        .teamId(teamId)
                        .inviteId(inviteId)
                        .inviteSuccessCount(0)
                        .startTime(startTime)
                        .endTime(groupBuyTeam.getEndTime())
                        .status(InviteStatusEnum.AVAILABLE.getStatus())
                .build());
        return InviteEntity.builder()
                .inviteUserId(userId)
                .teamId(teamId)
                .inviteId(inviteId)
                .startTime(startTime)
                .endTime(groupBuyTeam.getEndTime())
                .build();
    }

    /**
     * 生成唯一邀请码
     * @param userId 用户ID
     * @param teamId 拼团组队ID
     * @return
     */
    private String getInviteId(String userId, String teamId) {
        try {
            String input = userId + teamId + UUID.randomUUID();
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = md.digest(input.getBytes());
            String base64 = Base64.getUrlEncoder().withoutPadding().encodeToString(hashBytes);
            return base64.substring(0, 7); // 取前7个字符
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("生成唯一邀请码异常", e);
        }
    }

    @Override
    public Integer checkUserInTeam(String inviteUserId, String teamId) {
        GroupBuyTeamOrder groupBuyTeamOrderReq = new GroupBuyTeamOrder();
        groupBuyTeamOrderReq.setUserId(inviteUserId);
        groupBuyTeamOrderReq.setTeamId(teamId);
        return groupBuyTeamOrderDao.checkUserInTeam(groupBuyTeamOrderReq);
    }

    @Override
    public Integer checkUserInTeam(ActivityOwnerVO owner, String userId, String teamId) {
        if (!scoped(owner)) {
            return checkUserInTeam(userId, teamId);
        }
        GroupBuyTeamOrder key = ownedOrder(owner, null, teamId);
        key.setUserId(userId);
        return groupBuyTeamOrderDao.checkUserInTeam(key);
    }

    @Override
    public InviteEntity getInvite(String inviteId) {
        return toInvite(inviteId, inviteDao.getInviteByInviteId(inviteId));
    }

    @Override
    public InviteEntity getInvite(ActivityOwnerVO owner, String inviteId) {
        return scoped(owner) ? toInvite(inviteId, inviteDao.getScopedInvite(owner, inviteId)) : getInvite(inviteId);
    }

    private InviteEntity toInvite(String inviteId, Invite invite) {
        if (invite == null) {
            return null;
        }
        return InviteEntity.builder()
                .inviteUserId(invite.getInviteUserId())
                .teamId(invite.getTeamId())
                .inviteId(inviteId)
                .startTime(invite.getStartTime())
                .endTime(invite.getEndTime())
                .inviteStatusEnum(InviteStatusEnum.valueOf(invite.getStatus()))
                .build();
    }

    @Override
    public void inviteExpire(List<String> timeoutTeamIdList) {
        inviteDao.inviteExpire(timeoutTeamIdList);
    }


    @Override
    public SkipGroupPolicyVO skipGroupPolicy(String mallId) {
        SkipGroupPolicyVO policy = skipGroupDao.policy(mallId, false);
        return policy == null ? new SkipGroupPolicyVO(false, 2) : policy;
    }

    @Override
    public SkipGroupBalanceVO mallSkipGroupBalance(String mallId, String userId, int threshold) {
        SkipGroupAccount account = skipGroupDao.getAccount(new SkipGroupRecord(null, userId, "", "", null, mallId, "").account());
        return account == null ? SkipGroupBalanceVO.from(0, 0, 0, threshold)
                : SkipGroupBalanceVO.from(account.getEarnedCount(), account.getHeldCount(), account.getUsedCount(), threshold);
    }

    @Override
    @Transactional
    public void skipGroup(LockOrderEntity order) {
        ActivityOwnerVO owner = order.getOwner();
        GroupBuyTeam key = ownedTeam(owner, order.getTeamId());
        GroupBuyTeam team = groupBuyTeamDao.getScopedTeamForUpdate(key);
        GroupBuyTeamOrder orderKey = ownedOrder(owner, order.getOrderId(), order.getTeamId());
        GroupBuyTeamOrder current = groupBuyTeamOrderDao.getScopedOrderForUpdate(orderKey);
        if (team == null || current == null || !Objects.equals(order.getUserId(), current.getUserId())
                || !Objects.equals(order.getOutTradeNo(), current.getOutTradeNo())) {
            throw failure(ResponseCodeEnum.E0013);
        }
        if (!Integer.valueOf(1).equals(current.getIsHeader())) {
            throw failure(ResponseCodeEnum.E0046);
        }
        // 同单重放只确认已完成的结果，不能因后续关停、余额变动再扣一次。
        if (Boolean.TRUE.equals(team.getSkipGroup()) && TeamStatusEnum.COMPLETE.getStatus().equals(team.getStatus())
                && OrderStatusEnum.SETTLED.getCode().equals(current.getStatus())) {
            return;
        }
        if (!OrderStatusEnum.COMPLETE.getCode().equals(current.getStatus())
                || !TeamStatusEnum.PROGRESS.getStatus().equals(team.getStatus())
                || !Boolean.FALSE.equals(team.getTiered()) || team.getEligibilityShopId() != null
                || !Integer.valueOf(1).equals(team.getLockCount()) || !Integer.valueOf(1).equals(team.getCompleteCount())
                || groupBuyTeamDao.completeBySkipping(key) != 1) {
            throw failure(ResponseCodeEnum.E0046);
        }
        skipGroupLedger.spend(owner.getMallId(), current.getUserId());
        finishMallTeam(owner, team, orderKey, 1);
    }

    private void finishMallTeam(ActivityOwnerVO owner, GroupBuyTeam team, GroupBuyTeamOrder key, int expected) {
        List<GroupBuyTeamOrder> paid = groupBuyTeamOrderDao.getScopedCompleteTeamOrders(key);
        if (paid.size() != expected) {
            throw failure(ResponseCodeEnum.UPDATE_ZERO);
        }
        settlePaidOrders(key, paid);
        skipGroupLedger.earn(paid);
        mallTradeNotificationService.enqueueTeamCompleted(owner, team.getActivityId(), team.getTeamId(),
                paid.stream().map(GroupBuyTeamOrder::getOutTradeNo).toList(), mallTeamNotifyTarget(team));
    }

    private void settlePaidOrders(GroupBuyTeamOrder key, List<GroupBuyTeamOrder> paid) {
        if (paid.isEmpty() || groupBuyTeamOrderDao.settlePaidTeamOrders(key) != paid.size()) {
            throw failure(ResponseCodeEnum.UPDATE_ZERO);
        }
    }
}
