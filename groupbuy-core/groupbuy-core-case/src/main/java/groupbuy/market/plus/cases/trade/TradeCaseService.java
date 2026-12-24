package groupbuy.market.plus.cases.trade;

import groupbuy.market.plus.cases.ITradeCaseService;
import groupbuy.market.plus.domain.activity.model.entity.MarketProductEntity;
import groupbuy.market.plus.domain.activity.model.entity.TrialBalanceEntity;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityVO;
import groupbuy.market.plus.domain.activity.service.IndexGroupBuyMarketService;
import groupbuy.market.plus.domain.mall.model.entity.MallConnectionEntity;
import groupbuy.market.plus.domain.mall.model.valobj.MallNotificationConfigVO;
import groupbuy.market.plus.domain.mall.model.valobj.MallScope;
import groupbuy.market.plus.domain.mall.service.MallAccessService;
import groupbuy.market.plus.domain.trade.model.entity.GroupBuyTeamEntity;
import groupbuy.market.plus.domain.trade.model.entity.LockOrderEntity;
import groupbuy.market.plus.domain.trade.model.entity.OrderDetailEntity;
import groupbuy.market.plus.domain.trade.model.entity.PreRefundEntity;
import groupbuy.market.plus.domain.trade.model.entity.RefundResEntity;
import groupbuy.market.plus.domain.trade.model.entity.UserEntity;
import groupbuy.market.plus.domain.trade.model.valobj.MallRefundResultVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyConfigVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyTypeEnum;
import groupbuy.market.plus.domain.trade.model.valobj.TeamProgressVO;
import groupbuy.market.plus.domain.trade.service.MallTradeQueryService;
import groupbuy.market.plus.domain.trade.service.lock.LockOrderService;
import groupbuy.market.plus.domain.trade.service.refund.RefundOrderService;
import groupbuy.market.plus.domain.trade.service.task.MallTradeNotificationService;
import groupbuy.market.plus.types.common.WebhookAddress;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.Objects;

/** 编排试算后锁单、商城退单和商城查单，交易状态变更由领域服务执行。 */
@Slf4j
@Service
public class TradeCaseService implements ITradeCaseService {

    @Resource
    private LockOrderService lockOrderService;

    @Resource
    private RefundOrderService refundOrderService;

    @Resource
    private IndexGroupBuyMarketService indexGroupBuyMarketService;

    @Resource
    private MallTradeQueryService mallTradeQueryService;

    @Resource
    private MallTradeNotificationService mallTradeNotificationService;

    @Resource
    private MallAccessService mallAccessService;

    @Override
    public LockOrderEntity lockOrder(LockOrderCommand command) throws Exception {
        ActivityOwnerVO owner = command.owner();
        MallTradeQueryService.LockIntent intent = owner == null ? null : lockIntent(command);
        boolean openingMallTeam = intent != null && intent.teamId() == null && intent.inviteId() == null;
        if (intent != null && !openingMallTeam && command.notifyConfig() != null) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        LockOrderEntity existing = owner == null
                ? lockOrderService.getNoPayLockOrderByOutTradeNo(command.userId(), command.outTradeNo())
                : mallTradeQueryService.findLockReplay(owner, command.outTradeNo(), intent);
        if (existing != null) {
            return existing;
        }
        try {
            return lockNewOrder(command, intent, openingMallTeam);
        } catch (AppException exception) {
            if (owner == null) {
                throw exception;
            }
            // 首次查询后，同单号的并发锁单可能已经提交，并改变参与次数、组队等校验结果。
            LockOrderEntity replay;
            try {
                replay = mallTradeQueryService.findLockReplay(owner, command.outTradeNo(), intent);
            } catch (AppException conflict) {
                throw conflict;
            } catch (RuntimeException lookupFailure) {
                String code = exception.getCode();
                if (ResponseCodeEnum.INDEX_EXCEPTION.getCode().equals(code) || ResponseCodeEnum.E0056.getCode().equals(code)) {
                    throw new LockReplayLookupException(lookupFailure);
                }
                log.warn("锁单校验失败后重查不可用，商城编号：{}，商城订单号：{}，业务码：{}，异常类型：{}",
                        owner.getMallId(), command.outTradeNo(), code, lookupFailure.getClass().getSimpleName());
                throw exception;
            }
            if (replay != null) {
                return replay;
            }
            throw exception;
        }
    }

    private LockOrderEntity lockNewOrder(LockOrderCommand command, MallTradeQueryService.LockIntent intent,
                                         boolean openingMallTeam) throws Exception {
        ActivityOwnerVO owner = command.owner();
        NotifyConfigVO notifyConfig = command.notifyConfig();
        if (openingMallTeam) {
            notifyConfig = mallOpeningNotifyConfig(command);
        }

        checkTeamProgress(command);
        String source = owner == null ? command.source() : ActivityOwnerVO.OPEN_SOURCE;
        String channel = owner == null ? command.channel() : ActivityOwnerVO.OPEN_CHANNEL;
        TrialBalanceEntity trial = indexGroupBuyMarketService.indexMarketTrial(MarketProductEntity.builder()
                .owner(owner)
                .userId(command.userId())
                .goodsId(command.goodsId())
                .activityId(command.activityId())
                .source(source)
                .channel(channel)
                .build());

        // 仅使用该商品在当前来源、渠道和归属下实际匹配的活动试算结果。
        ActivityVO activity = trial.getActivityVO();
        Long trialActivityId = activity == null ? null : activity.getActivityId();
        if (trialActivityId == null || !trialActivityId.equals(command.activityId())) {
            log.info("锁单活动与商品不匹配，用户ID：{}，请求活动ID：{}，商品匹配活动ID：{}",
                    command.userId(), command.activityId(), trialActivityId);
            throw failure(ResponseCodeEnum.E0027);
        }
        if (!Boolean.TRUE.equals(trial.getIsEnable())) {
            throw failure(ResponseCodeEnum.E0033);
        }

        if (openingMallTeam && activity.getCampaignOriginalPrice() != null
                && activity.getTiers().size() > 1 && command.tierId() == null) {
            throw failure(ResponseCodeEnum.E0035);
        }
        if (owner != null && Boolean.TRUE.equals(command.skipGroup()) != activity.isCampaignSkipOnly()) {
            throw failure(ResponseCodeEnum.E0044);
        }

        return lockOrderService.lockOrder(
                UserEntity.builder()
                        .userId(command.userId())
                        .inviteId(command.inviteId())
                        .build(),
                GroupBuyTeamEntity.builder()
                        .owner(owner)
                        .teamId(command.teamId())
                        .tierId(intent == null ? command.tierId() : Boolean.TRUE.equals(command.skipGroup()) ? null : intent.tierId())
                        .skipGroup(command.skipGroup())
                        .eligibilityShopId(activity.getEligibilityShopId())
                        .customerRule(activity.getCustomerRule())
                        .openingEnabled(activity.getOpeningEnabled())
                        .activityId(command.activityId())
                        .goodsId(owner == null ? command.goodsId() : trial.getGoodsId())
                        .startTime(activity.getStartTime())
                        .endTime(activity.getEndTime())
                        .validTime(activity.getValidTime())
                        .targetCount(activity.getTarget())
                        .notifyConfigVO(notifyConfig)
                        .build(),
                OrderDetailEntity.builder()
                        .owner(owner)
                        .externalGoodsId(intent == null ? null : intent.goodsId())
                        .requestedTeamId(intent == null ? null : intent.teamId())
                        .requestedInviteId(intent == null ? null : intent.inviteId())
                        .requestedTierId(intent == null ? null : intent.tierId())
                        .outTradeNo(command.outTradeNo())
                        .source(source)
                        .channel(channel)
                        .goodsId(trial.getGoodsId())
                        .tiers(activity.getTiers())
                        .skipGroupPrice(activity.getSkipGroupPrice())
                        .goodsName(trial.getGoodsName())
                        .originalPrice(trial.getOriginalPrice())
                        .deductionPrice(trial.getDeductionPrice())
                        .payPrice(trial.getPayPrice())
                        .build());
    }

    private NotifyConfigVO mallOpeningNotifyConfig(LockOrderCommand command) {
        MallConnectionEntity mall = mallAccessService.find(command.owner().getMallId());
        if (mall == null) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        MallNotificationConfigVO config = mall.notificationConfig();
        NotifyTypeEnum type = mall.scope() == MallScope.INTERNAL && MallNotificationConfigVO.MQ.equals(config.notifyType())
                ? NotifyTypeEnum.MQ : NotifyTypeEnum.HTTP;
        String requestedUrl = command.teamResultCallbackUrl();
        if (command.notifyConfig() != null && command.notifyConfig().getNotifyTypeEnum() != type) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }

        if (type == NotifyTypeEnum.MQ) {
            if (requestedUrl == null && StringUtils.isNotBlank(config.mqExchange()) && StringUtils.isNotBlank(config.mqRoutingKey())) {
                return NotifyConfigVO.builder().notifyTypeEnum(type)
                        .notifyExchange(config.mqExchange()).notifyMQ(config.mqRoutingKey()).build();
            }
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }

        // 体系外旧版商城允许按团传 HTTPS 地址，体系内使用平台登记的地址。
        String callbackUrl = mall.scope() == MallScope.EXTERNAL && requestedUrl != null ? requestedUrl : config.callbackUrl();
        if (!WebhookAddress.isValid(callbackUrl) || (requestedUrl != null && !requestedUrl.equals(callbackUrl))) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        return NotifyConfigVO.builder().notifyTypeEnum(type).notifyUrl(callbackUrl).build();
    }

    private void checkTeamProgress(LockOrderCommand command) {
        if (Boolean.TRUE.equals(command.skipGroup()) || StringUtils.isBlank(command.teamId())) {
            return;
        }
        log.info("查询当前组队拼团进度，组队ID：{}", command.teamId());
        TeamProgressVO progress = command.owner() == null
                ? lockOrderService.getTeamProgress(command.teamId())
                : mallTradeQueryService.teamProgress(command.owner(), command.teamId());
        if (progress == null) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        if (Boolean.TRUE.equals(progress.getSkipGroup())) {
            throw failure(ResponseCodeEnum.E0046);
        }
        if (progress.getLockCount() >= progress.getTargetCount()) {
            throw failure(ResponseCodeEnum.E0012);
        }
    }

    private MallTradeQueryService.LockIntent lockIntent(LockOrderCommand command) {
        String teamId = StringUtils.defaultIfBlank(command.teamId(), null);
        String inviteId = StringUtils.defaultIfBlank(command.inviteId(), null);
        Long tierId = command.tierId();
        if (Boolean.TRUE.equals(command.skipGroup())) {
            tierId = 0L;
        } else if (tierId == null && teamId == null && inviteId == null) {
            tierId = 1L;
        }
        return new MallTradeQueryService.LockIntent(command.userId(), command.goodsId(), command.activityId(),
                teamId, inviteId, tierId);
    }

    @Override
    public RefundResEntity refundMallOrder(PreRefundEntity request) throws Exception {
        LockOrderEntity order = mallTradeQueryService.order(request.getOwner(), request.getOutTradeNo());
        if (!Objects.equals(request.getUserId(), order.getUserId())) {
            throw failure(ResponseCodeEnum.E0013);
        }
        return refundOrderService.refundOrder(PreRefundEntity.builder()
                .owner(request.getOwner())
                .orderId(order.getOrderId())
                .userId(request.getUserId())
                .outTradeNo(request.getOutTradeNo())
                .source(order.getSource())
                .channel(order.getChannel())
                .build());
    }

    @Override
    public MallOrderStatus queryMallOrder(ActivityOwnerVO owner, String outTradeNo) {
        LockOrderEntity order = mallTradeQueryService.order(owner, outTradeNo);
        TeamProgressVO team = mallTradeQueryService.teamProgress(owner, order.getTeamId());
        MallRefundResultVO refund = mallTradeNotificationService.getRefundResult(owner, outTradeNo);
        return new MallOrderStatus(order, team, refund);
    }

    private AppException failure(ResponseCodeEnum code) {
        return new AppException(code.getCode(), code.getInfo());
    }
}
