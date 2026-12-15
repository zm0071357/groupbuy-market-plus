package groupbuy.market.plus.trigger.http;

import com.alibaba.fastjson.JSON;
import groupbuy.market.plus.api.TradeService;
import groupbuy.market.plus.api.dto.*;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.domain.activity.model.entity.MarketProductEntity;
import groupbuy.market.plus.domain.activity.model.entity.TrialBalanceEntity;
import groupbuy.market.plus.domain.activity.service.IndexGroupBuyMarketService;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.service.MallTradeQueryService;
import groupbuy.market.plus.domain.trade.service.task.MallTradeNotificationService;
import groupbuy.market.plus.domain.trade.model.valobj.MallRefundResultVO;
import groupbuy.market.plus.domain.trade.model.entity.*;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyConfigVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyTypeEnum;
import groupbuy.market.plus.domain.trade.model.valobj.TeamProgressVO;
import groupbuy.market.plus.domain.trade.service.invite.InviteService;
import groupbuy.market.plus.domain.trade.service.lock.LockOrderService;
import groupbuy.market.plus.domain.trade.service.refund.RefundOrderService;
import groupbuy.market.plus.domain.trade.service.settle.SettleOrderService;
import groupbuy.market.plus.types.common.WebhookAddress;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.regex.Pattern;

@Slf4j
@RestController
@RequestMapping("/trade")
public class TradeController implements TradeService {

    private static final Pattern MALL_ORDER_NO = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");
    private static final BigDecimal MAX_REPORTED_PAYMENT = new BigDecimal("999999999999.99");

    @Resource
    private LockOrderService lockOrderService;

    @Resource
    private SettleOrderService settleOrderService;

    @Resource
    private RefundOrderService refundOrderService;

    @Resource
    private InviteService inviteService;

    @Resource
    private IndexGroupBuyMarketService indexGroupBuyMarketService;

    @Resource
    private MallTradeQueryService mallTradeQueryService;

    @Resource
    private MallTradeNotificationService mallTradeNotificationService;

    /** 商城为本商家商品锁单或查询相同订单的原锁单结果。 */
    @PostMapping("/lock_order")
    public Response<LockOrderResponseDTO> lockMallOrder(
            @RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId,
            @RequestBody LockOrderRequestDTO request) {
        return lockOrder(ActivityOwnerVO.merchant(mallId, request.getMerchantId()), request);
    }

    @Override
    public Response<LockOrderResponseDTO> lockOrder(LockOrderRequestDTO request) {
        return lockOrder(null, request);
    }

    private Response<LockOrderResponseDTO> lockOrder(ActivityOwnerVO owner, LockOrderRequestDTO lockOrderRequestDTO) {
        try {
            validateLockRequest(owner, lockOrderRequestDTO);
            String userId = lockOrderRequestDTO.getUserId();
            String outTradeNo = lockOrderRequestDTO.getOutTradeNo();
            String source = owner == null ? lockOrderRequestDTO.getSource() : ActivityOwnerVO.OPEN_SOURCE;
            String channel = owner == null ? lockOrderRequestDTO.getChannel() : ActivityOwnerVO.OPEN_CHANNEL;
            MallTradeQueryService.LockIntent intent = owner == null ? null : lockIntent(lockOrderRequestDTO);
            LockOrderEntity lockOrderEntity = owner == null
                    ? lockOrderService.getNoPayLockOrderByOutTradeNo(userId, outTradeNo)
                    : mallTradeQueryService.findLockReplay(owner, outTradeNo, intent);
            if (lockOrderEntity != null) {
                return lockResponse(lockOrderEntity);
            }

            boolean openingMallTeam = owner != null && StringUtils.isBlank(lockOrderRequestDTO.getTeamId())
                    && StringUtils.isBlank(lockOrderRequestDTO.getInviteId());
            if (openingMallTeam && !WebhookAddress.isValid(lockOrderRequestDTO.getTeamResultCallbackUrl())) {
                throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
            }

            // 拼团目标量是否完成
            if (!Boolean.TRUE.equals(lockOrderRequestDTO.getSkipGroup()) && !StringUtils.isBlank(lockOrderRequestDTO.getTeamId())) {
                log.info("查询当前组队拼团进度，组队ID：{}", lockOrderRequestDTO.getTeamId());
                TeamProgressVO teamProgressVO = owner == null
                        ? lockOrderService.getTeamProgress(lockOrderRequestDTO.getTeamId())
                        : mallTradeQueryService.teamProgress(owner, lockOrderRequestDTO.getTeamId());
                if (teamProgressVO == null) {
                    return Response.<LockOrderResponseDTO>builder()
                            .code(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode())
                            .info(ResponseCodeEnum.ILLEGAL_PARAMETER.getInfo())
                            .build();
                }
                if (Boolean.TRUE.equals(teamProgressVO.getSkipGroup())) {
                    throw new AppException(ResponseCodeEnum.E0046.getCode(), ResponseCodeEnum.E0046.getInfo());
                }
                if (teamProgressVO.getLockCount() >= teamProgressVO.getTargetCount()) {
                    return Response.<LockOrderResponseDTO>builder()
                            .code(ResponseCodeEnum.E0012.getCode())
                            .info(ResponseCodeEnum.E0012.getInfo())
                            .build();
                }
            }

            // 活动试算
            TrialBalanceEntity trialBalanceEntity = indexGroupBuyMarketService.indexMarketTrial(MarketProductEntity.builder()
                            .owner(owner)
                            .userId(lockOrderRequestDTO.getUserId())
                            .goodsId(lockOrderRequestDTO.getGoodsId())
                            .activityId(lockOrderRequestDTO.getActivityId())
                            .source(source)
                            .channel(channel)
                            .build());

            // 校验请求活动与商品匹配的活动一致 - 试算按商品、来源、渠道匹配活动，防止传入其他活动ID绕过本活动的参与限制
            Long trialActivityId = trialBalanceEntity.getActivityVO() == null ? null : trialBalanceEntity.getActivityVO().getActivityId();
            if (!lockOrderRequestDTO.getActivityId().equals(trialActivityId)) {
                log.info("锁单活动与商品不匹配，用户ID：{}，请求活动ID：{}，商品匹配活动ID：{}", lockOrderRequestDTO.getUserId(), lockOrderRequestDTO.getActivityId(), trialActivityId);
                return Response.<LockOrderResponseDTO>builder()
                        .code(ResponseCodeEnum.E0027.getCode())
                        .info(ResponseCodeEnum.E0027.getInfo())
                        .build();
            }

            if (!Boolean.TRUE.equals(trialBalanceEntity.getIsEnable())) {
                throw new AppException(ResponseCodeEnum.E0033.getCode(), ResponseCodeEnum.E0033.getInfo());
            }

            var selectedActivity = trialBalanceEntity.getActivityVO();
            if (openingMallTeam && selectedActivity.getCampaignOriginalPrice() != null
                    && selectedActivity.getTiers().size() > 1 && lockOrderRequestDTO.getTierId() == null) {
                throw failure(ResponseCodeEnum.E0035);
            }
            boolean skipOnly = selectedActivity.isCampaignSkipOnly();
            if (owner != null && Boolean.TRUE.equals(lockOrderRequestDTO.getSkipGroup()) != skipOnly) {
                throw failure(ResponseCodeEnum.E0044);
            }

            // 锁单
            lockOrderEntity = lockOrderService.lockOrder(
                    UserEntity.builder()
                            .userId(lockOrderRequestDTO.getUserId())
                            .inviteId(lockOrderRequestDTO.getInviteId())
                            .build(),
                    GroupBuyTeamEntity.builder()
                            .owner(owner)
                            .teamId(lockOrderRequestDTO.getTeamId())
                            .tierId(owner == null ? lockOrderRequestDTO.getTierId() : scopedTier(lockOrderRequestDTO))
                            .skipGroup(lockOrderRequestDTO.getSkipGroup())
                            .eligibilityShopId(trialBalanceEntity.getActivityVO().getEligibilityShopId())
                            .openingEnabled(trialBalanceEntity.getActivityVO().getOpeningEnabled())
                            .activityId(lockOrderRequestDTO.getActivityId())
                            .goodsId(owner == null ? lockOrderRequestDTO.getGoodsId() : trialBalanceEntity.getGoodsId())
                            .startTime(trialBalanceEntity.getActivityVO().getStartTime())
                            .endTime(trialBalanceEntity.getActivityVO().getEndTime())
                            .validTime(trialBalanceEntity.getActivityVO().getValidTime())
                            .targetCount(trialBalanceEntity.getActivityVO().getTarget())
                            .notifyConfigVO(lockNotifyConfig(owner, lockOrderRequestDTO.getNotifyConfig(),
                                    openingMallTeam ? lockOrderRequestDTO.getTeamResultCallbackUrl() : null))
                            .build(),
                    OrderDetailEntity.builder()
                            .owner(owner)
                            .externalGoodsId(owner == null ? null : intent.goodsId())
                            .requestedTeamId(owner == null ? null : intent.teamId())
                            .requestedInviteId(owner == null ? null : intent.inviteId())
                            .requestedTierId(owner == null ? null : intent.tierId())
                            .outTradeNo(lockOrderRequestDTO.getOutTradeNo())
                            .source(source)
                            .channel(channel)
                            .goodsId(trialBalanceEntity.getGoodsId())
                            .tiers(trialBalanceEntity.getActivityVO().getTiers())
                            .skipGroupPrice(trialBalanceEntity.getActivityVO().getSkipGroupPrice())
                            .goodsName(trialBalanceEntity.getGoodsName())
                            .originalPrice(trialBalanceEntity.getOriginalPrice())
                            .deductionPrice(trialBalanceEntity.getDeductionPrice())
                            .payPrice(trialBalanceEntity.getPayPrice())
                            .build()
            );
            return lockResponse(lockOrderEntity);
        } catch (AppException e) {
            if (owner != null && (ResponseCodeEnum.INDEX_EXCEPTION.getCode().equals(e.getCode())
                    || ResponseCodeEnum.E0056.getCode().equals(e.getCode()))) {
                LockOrderEntity replay = mallTradeQueryService.findLockReplay(owner, lockOrderRequestDTO.getOutTradeNo(),
                        lockIntent(lockOrderRequestDTO));
                if (replay != null) {
                    return lockResponse(replay);
                }
            }
            log.info("锁单拒绝，商城订单号：{}，业务码：{}", lockOrderRequestDTO.getOutTradeNo(), e.getCode());
            return Response.<LockOrderResponseDTO>builder()
                    .code(e.getCode())
                    .info(e.getInfo())
                    .build();
        } catch (Exception e) {
            log.error("锁单失败，商城订单号：{}", lockOrderRequestDTO.getOutTradeNo(), e);
            return Response.<LockOrderResponseDTO>builder()
                    .code(ResponseCodeEnum.UN_ERROR.getCode())
                    .info(ResponseCodeEnum.UN_ERROR.getInfo())
                    .build();
        }
    }

    /** 提交商城已确认的付款结果。 */
    @PostMapping("/settle_order")
    public Response<SettleOrderResponseDTO> settleMallOrder(
            @RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId,
            @RequestBody SettleOrderRequestDTO request) {
        return settleOrder(ActivityOwnerVO.merchant(mallId, request.getMerchantId()), request);
    }

    @Override
    public Response<SettleOrderResponseDTO> settleOrder(SettleOrderRequestDTO request) {
        return settleOrder(null, request);
    }

    private Response<SettleOrderResponseDTO> settleOrder(ActivityOwnerVO owner, SettleOrderRequestDTO settleOrderRequestDTO) {
        try {
            // 参数校验
            if (StringUtils.isBlank(settleOrderRequestDTO.getUserId()) || StringUtils.isBlank(settleOrderRequestDTO.getOutTradeNo())
                    || settleOrderRequestDTO.getOutTradeNoPayTime() == null
                    || (owner == null && unboundRoute(settleOrderRequestDTO.getSource(), settleOrderRequestDTO.getChannel()))
                    || (owner != null && (!validId(settleOrderRequestDTO.getUserId(), 32)
                    || !validMallOrderNo(settleOrderRequestDTO.getOutTradeNo())
                    || !validPaidAmount(settleOrderRequestDTO.getPaidAmount())))) {
                return Response.<SettleOrderResponseDTO>builder()
                        .code(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode())
                        .info(ResponseCodeEnum.ILLEGAL_PARAMETER.getInfo())
                        .build();
            }
            // 结算
            SettleOrderEntity settleOrderEntity = settleOrderService.settleOrder(OrderPaySuccessEntity.builder()
                            .owner(owner)
                            .paidAmount(settleOrderRequestDTO.getPaidAmount())
                            .userId(settleOrderRequestDTO.getUserId())
                            .outTradeNo(settleOrderRequestDTO.getOutTradeNo())
                            .outTradeNoPayTime(settleOrderRequestDTO.getOutTradeNoPayTime())
                            .source(settleOrderRequestDTO.getSource())
                            .channel(settleOrderRequestDTO.getChannel())
                            .build());
            return Response.<SettleOrderResponseDTO>builder()
                    .code(ResponseCodeEnum.SUCCESS.getCode())
                    .info(ResponseCodeEnum.SUCCESS.getInfo())
                    .data(SettleOrderResponseDTO.builder()
                            .userId(settleOrderEntity.getUserId())
                            .teamId(settleOrderEntity.getTeamId())
                            .activityId(settleOrderEntity.getActivityId())
                            .outTradeNo(settleOrderEntity.getOutTradeNo())
                            .outTradeNoPayTime(settleOrderEntity.getOutTradeNoPayTime())
                            .isComplete(settleOrderEntity.getIsComplete())
                            .orderStatus(settleOrderEntity.getOrderStatus())
                            .teamStatus(settleOrderEntity.getTeamStatus())
                            .refundRequired(settleOrderEntity.getRefundRequired())
                            .build())
                    .build();
        } catch (AppException e) {
            log.error("结算业务异常：{} 结算请求信息：{} 错误信息：{}", settleOrderRequestDTO.getUserId(), JSON.toJSONString(settleOrderRequestDTO), e.getInfo());
            return Response.<SettleOrderResponseDTO>builder()
                    .code(e.getCode())
                    .info(e.getInfo())
                    .build();
        } catch (Exception e) {
            log.error("结算业务异常：{} 结算请求信息：{}", settleOrderRequestDTO.getUserId(), JSON.toJSONString(settleOrderRequestDTO), e);
            return Response.<SettleOrderResponseDTO>builder()
                    .code(ResponseCodeEnum.UN_ERROR.getCode())
                    .info(ResponseCodeEnum.UN_ERROR.getInfo())
                    .build();
        }
    }

    /** 处理归属内订单的退单。 */
    @PostMapping("/refund_order")
    public Response<RefundOrderResponseDTO> refundMallOrder(
            @RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId,
            @RequestBody RefundOrderRequestDTO request) {
        return refundOrder(ActivityOwnerVO.merchant(mallId, request.getMerchantId()), request);
    }

    @Override
    public Response<RefundOrderResponseDTO> refundOrder(RefundOrderRequestDTO request) {
        return refundOrder(null, request);
    }

    private Response<RefundOrderResponseDTO> refundOrder(ActivityOwnerVO owner, RefundOrderRequestDTO refundOrderRequestDTO) {
        try {
            // 参数校验
            if (StringUtils.isBlank(refundOrderRequestDTO.getUserId()) || StringUtils.isBlank(refundOrderRequestDTO.getOutTradeNo())
                    || (owner == null && unboundRoute(refundOrderRequestDTO.getSource(), refundOrderRequestDTO.getChannel()))
                    || (owner != null && (!validId(refundOrderRequestDTO.getUserId(), 32)
                    || !validMallOrderNo(refundOrderRequestDTO.getOutTradeNo())))) {
                return Response.<RefundOrderResponseDTO>builder()
                        .code(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode())
                        .info(ResponseCodeEnum.ILLEGAL_PARAMETER.getInfo())
                        .build();
            }
            LockOrderEntity order = owner == null ? null : mallTradeQueryService.order(owner, refundOrderRequestDTO.getOutTradeNo());
            if (order != null && !Objects.equals(refundOrderRequestDTO.getUserId(), order.getUserId())) {
                throw failure(ResponseCodeEnum.E0013);
            }
            RefundResEntity refundResEntity = refundOrderService.refundOrder(PreRefundEntity.builder()
                            .owner(owner)
                            .orderId(order == null ? null : order.getOrderId())
                            .userId(refundOrderRequestDTO.getUserId())
                            .outTradeNo(refundOrderRequestDTO.getOutTradeNo())
                            .source(order == null ? refundOrderRequestDTO.getSource() : order.getSource())
                            .channel(order == null ? refundOrderRequestDTO.getChannel() : order.getChannel())
                            .build());
            return Response.<RefundOrderResponseDTO>builder()
                    .code(ResponseCodeEnum.SUCCESS.getCode())
                    .data(RefundOrderResponseDTO.builder()
                            .userId(refundResEntity.getUserId())
                            .orderId(refundResEntity.getOrderId())
                            .outTradeNo(refundOrderRequestDTO.getOutTradeNo())
                            .teamId(refundResEntity.getTeamId())
                            .refundCode(refundResEntity.getRefundStatusEnum().getCode())
                            .refundInfo(refundResEntity.getRefundStatusEnum().getInfo())
                            .build())
                    .info(ResponseCodeEnum.SUCCESS.getInfo())
                    .build();
        } catch (AppException e) {
            log.error("退单业务异常：{} 退单请求信息：{} 错误信息：{}", refundOrderRequestDTO.getUserId(), JSON.toJSONString(refundOrderRequestDTO), e.getInfo());
            return Response.<RefundOrderResponseDTO>builder()
                    .code(e.getCode())
                    .info(e.getInfo())
                    .build();
        } catch (Exception e) {
            log.error("退单业务异常：{} 退单请求信息：{}", refundOrderRequestDTO.getUserId(), JSON.toJSONString(refundOrderRequestDTO), e);
            return Response.<RefundOrderResponseDTO>builder()
                    .code(ResponseCodeEnum.UN_ERROR.getCode())
                    .info(ResponseCodeEnum.UN_ERROR.getInfo())
                    .build();
        }
    }

    /** 查询本商家组队的进度。 */
    @PostMapping("/team_progress/{teamId}")
    public Response<TeamProgressResponseDTO> getMallTeamProgress(
            @RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId,
            @RequestParam(value = "merchantId", required = false) String merchantId, @PathVariable("teamId") String teamId) {
        return getTeamProgress(ActivityOwnerVO.merchant(mallId, merchantId), teamId);
    }

    @Override
    public Response<TeamProgressResponseDTO> getTeamProgress(String teamId) {
        return getTeamProgress(null, teamId);
    }

    private Response<TeamProgressResponseDTO> getTeamProgress(ActivityOwnerVO owner, String teamId) {
        try {
            // 参数校验
            if (StringUtils.isBlank(teamId)) {
                return Response.<TeamProgressResponseDTO>builder()
                        .code(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode())
                        .info(ResponseCodeEnum.ILLEGAL_PARAMETER.getInfo())
                        .build();
            }
            // 获取拼团组队进度
            TeamProgressVO teamProgressVO = owner == null
                    ? refundOrderService.getTeamProgress(teamId)
                    : mallTradeQueryService.teamProgress(owner, teamId);
            if (teamProgressVO == null) {
                return Response.<TeamProgressResponseDTO>builder()
                        .code(ResponseCodeEnum.E0015.getCode())
                        .info(ResponseCodeEnum.E0015.getInfo())
                        .build();
            }
            return Response.<TeamProgressResponseDTO>builder()
                    .code(ResponseCodeEnum.SUCCESS.getCode())
                    .data(TeamProgressResponseDTO.builder()
                            .status(teamProgressVO.getStatus())
                            .targetCount(teamProgressVO.getTargetCount())
                            .completeCount(teamProgressVO.getCompleteCount())
                            .lockCount(teamProgressVO.getLockCount())
                            .endTime(teamProgressVO.getEndTime())
                            .build())
                    .info(ResponseCodeEnum.SUCCESS.getInfo())
                    .build();
        } catch (AppException e) {
            log.error("查询拼团组队进度异常，拼团组队ID：{} 错误信息：{}", teamId, e.getInfo());
            return Response.<TeamProgressResponseDTO>builder()
                    .code(e.getCode())
                    .info(e.getInfo())
                    .build();
        } catch (Exception e) {
            log.error("查询拼团组队进度异常，拼团组队ID：{}", teamId, e);
            return Response.<TeamProgressResponseDTO>builder()
                    .code(ResponseCodeEnum.UN_ERROR.getCode())
                    .info(ResponseCodeEnum.UN_ERROR.getInfo())
                    .build();
        }
    }

    /** 为本商家的组队生成邀请码。 */
    @PostMapping("/invite")
    public Response<InviteResponseDTO> inviteMallMember(
            @RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId,
            @RequestBody InviteRequestDTO request) {
        return invite(ActivityOwnerVO.merchant(mallId, request.getMerchantId()), request);
    }

    @Override
    public Response<InviteResponseDTO> invite(InviteRequestDTO request) {
        return invite(null, request);
    }

    private Response<InviteResponseDTO> invite(ActivityOwnerVO owner, InviteRequestDTO inviteRequestDTO) {
        try {
            // 参数校验
            if (StringUtils.isBlank(inviteRequestDTO.getUserId()) || StringUtils.isBlank(inviteRequestDTO.getTeamId())) {
                return Response.<InviteResponseDTO>builder()
                        .code(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode())
                        .info(ResponseCodeEnum.ILLEGAL_PARAMETER.getInfo())
                        .build();
            }
            // 生成唯一邀请码
            InviteEntity inviteEntity = owner == null
                    ? inviteService.invite(inviteRequestDTO.getUserId(), inviteRequestDTO.getTeamId())
                    : inviteService.invite(owner, inviteRequestDTO.getUserId(), inviteRequestDTO.getTeamId());
            return Response.<InviteResponseDTO>builder()
                    .code(ResponseCodeEnum.SUCCESS.getCode())
                    .data(InviteResponseDTO.builder()
                            .inviteUserId(inviteEntity.getInviteUserId())
                            .teamId(inviteEntity.getTeamId())
                            .inviteId(inviteEntity.getInviteId())
                            .startTime(inviteEntity.getStartTime())
                            .endTime(inviteEntity.getEndTime())
                            .build())
                    .info(ResponseCodeEnum.SUCCESS.getInfo())
                    .build();
        } catch (AppException e) {
            log.error("生成邀请码异常，用户ID：{}，拼团组队ID：{}，错误信息：{}", inviteRequestDTO.getUserId(), inviteRequestDTO.getTeamId(), e.getInfo());
            return Response.<InviteResponseDTO>builder()
                    .code(e.getCode())
                    .info(e.getInfo())
                    .build();
        } catch (Exception e) {
            log.error("生成邀请码异常，用户ID：{}，拼团组队ID：{}", inviteRequestDTO.getUserId(), inviteRequestDTO.getTeamId(), e);
            return Response.<InviteResponseDTO>builder()
                    .code(ResponseCodeEnum.UN_ERROR.getCode())
                    .info(ResponseCodeEnum.UN_ERROR.getInfo())
                    .build();
        }
    }

    /** 按商城订单号补查拼团结果和退款状态。 */
    @GetMapping("/orders/{outTradeNo}")
    public Response<MallOrderStatusResponseDTO> order(
            @RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId,
            @RequestParam(value = "merchantId", required = false) String merchantId, @PathVariable String outTradeNo) {
        ActivityOwnerVO owner = ActivityOwnerVO.merchant(mallId, merchantId);
        if (!validMallOrderNo(outTradeNo)) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        LockOrderEntity order = mallTradeQueryService.order(owner, outTradeNo);
        TeamProgressVO team = mallTradeQueryService.teamProgress(owner, order.getTeamId());
        MallRefundResultVO refund = mallTradeNotificationService.getRefundResult(owner, outTradeNo);
        MallOrderStatusResponseDTO data = new MallOrderStatusResponseDTO(
                order.getOutTradeNo(), order.getOrderId(), order.getTeamId(), order.getActivityId(),
                order.getOrderStatusEnum().getCode(), team == null ? null : team.getStatus(),
                order.getPayPrice(), order.getEndTime(), refund == null ? null : refund.status(),
                refund == null ? null : refund.outRefundNo(), refund == null ? null : refund.completedAt(),
                order.getReportedPaidAmount(), order.getReportedPaidAt());
        return Response.<MallOrderStatusResponseDTO>builder()
                .code(ResponseCodeEnum.SUCCESS.getCode()).info(ResponseCodeEnum.SUCCESS.getInfo()).data(data).build();
    }

    /** 鉴权后的参数或归属校验失败时，仍使用统一响应体。 */
    @ExceptionHandler(AppException.class)
    public Response<Void> businessError(AppException exception) {
        return Response.<Void>builder().code(exception.getCode()).info(exception.getInfo()).build();
    }

    private void validateLockRequest(ActivityOwnerVO owner, LockOrderRequestDTO request) {
        if (StringUtils.isAnyBlank(request.getUserId(), request.getGoodsId(), request.getOutTradeNo())
                || request.getActivityId() == null) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        if (owner != null) {
            if (!validId(request.getUserId(), 32) || !validId(request.getGoodsId(), 32)
                    || !validMallOrderNo(request.getOutTradeNo())
                    || (StringUtils.isNotBlank(request.getTeamId()) && !validId(request.getTeamId(), 32))
                    || (StringUtils.isNotBlank(request.getInviteId()) && !validId(request.getInviteId(), 32))
                    || Boolean.TRUE.equals(request.getSkipGroup()) && (StringUtils.isNotBlank(request.getTeamId())
                        || StringUtils.isNotBlank(request.getInviteId()) || request.getTierId() != null)
                    || request.getNotifyConfig() != null) {
                throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
            }
            return;
        }
        LockOrderRequestDTO.NotifyConfig config = request.getNotifyConfig();
        if (unboundRoute(request.getSource(), request.getChannel()) || config == null) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        Integer type = config.getNotifyType();
        if (!Integer.valueOf(2).equals(type)
                && (!Integer.valueOf(1).equals(type) || StringUtils.isBlank(config.getNotifyUrl()))) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
    }

    private boolean unboundRoute(String source, String channel) {
        return StringUtils.isAnyBlank(source, channel);
    }

    private boolean validId(String value, int limit) {
        return value != null && !value.isBlank() && value.length() <= limit && value.equals(value.strip())
                && value.codePoints().noneMatch(Character::isISOControl);
    }

    private boolean validMallOrderNo(String outTradeNo) {
        return outTradeNo != null && MALL_ORDER_NO.matcher(outTradeNo).matches();
    }

    private boolean validPaidAmount(BigDecimal amount) {
        return amount != null && amount.signum() > 0 && amount.compareTo(MAX_REPORTED_PAYMENT) <= 0
                && amount.stripTrailingZeros().scale() <= 2;
    }

    private Long scopedTier(LockOrderRequestDTO request) {
        if (Boolean.TRUE.equals(request.getSkipGroup())) {
            return null;
        }
        if (request.getTierId() != null) {
            return request.getTierId();
        }
        if (StringUtils.isBlank(request.getTeamId()) && StringUtils.isBlank(request.getInviteId())) {
            return 1L;
        }
        return null;
    }

    private MallTradeQueryService.LockIntent lockIntent(LockOrderRequestDTO request) {
        return new MallTradeQueryService.LockIntent(request.getUserId(), request.getGoodsId(), request.getActivityId(),
                StringUtils.defaultIfBlank(request.getTeamId(), null), StringUtils.defaultIfBlank(request.getInviteId(), null),
                Boolean.TRUE.equals(request.getSkipGroup()) ? 0L : scopedTier(request));
    }

    private NotifyConfigVO lockNotifyConfig(ActivityOwnerVO owner, LockOrderRequestDTO.NotifyConfig config,
                                                  String teamResultCallbackUrl) {
        if (owner != null) {
            return NotifyConfigVO.builder().notifyTypeEnum(NotifyTypeEnum.HTTP).notifyUrl(teamResultCallbackUrl).build();
        }
        return NotifyConfigVO.builder()
                .notifyTypeEnum(NotifyTypeEnum.getByNotifyCode(config.getNotifyType()))
                .notifyUrl(config.getNotifyUrl())
                .notifyMQ(config.getNotifyMQ())
                .refundNotifyMQ(config.getRefundNotifyMQ())
                .headerRefundNotifyUrl(config.getHeaderRefundNotifyUrl())
                .headerRefundNotifyMQ(config.getHeaderRefundNotifyMQ())
                .build();
    }

    private Response<LockOrderResponseDTO> lockResponse(LockOrderEntity order) {
        return Response.<LockOrderResponseDTO>builder()
                .code(ResponseCodeEnum.SUCCESS.getCode())
                .info(ResponseCodeEnum.SUCCESS.getInfo())
                .data(LockOrderResponseDTO.builder()
                        .teamId(order.getTeamId())
                        .orderId(order.getOrderId())
                        .originalPrice(order.getOriginalPrice())
                        .deductionPrice(order.getDeductionPrice())
                        .payPrice(order.getPayPrice())
                        .isHeader(Boolean.TRUE.equals(order.getIsHeader()) ? 1 : 0)
                        .tradeOrderStatus(order.getOrderStatusEnum().getCode())
                        .payDeadline(order.getEndTime())
                        .build())
                .build();
    }

    private AppException failure(ResponseCodeEnum code) {
        return new AppException(code.getCode(), code.getInfo());
    }
}
