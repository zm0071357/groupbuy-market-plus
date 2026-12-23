package groupbuy.market.plus.trigger.http;

import com.alibaba.fastjson.JSON;
import groupbuy.market.plus.api.TradeService;
import groupbuy.market.plus.api.dto.*;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.cases.ITradeCaseService;
import groupbuy.market.plus.cases.ITradeCaseService.LockOrderCommand;
import groupbuy.market.plus.cases.ITradeCaseService.LockReplayLookupException;
import groupbuy.market.plus.cases.ITradeCaseService.MallOrderStatus;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.model.entity.*;
import groupbuy.market.plus.domain.trade.model.valobj.MallRefundResultVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyConfigVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyTypeEnum;
import groupbuy.market.plus.domain.trade.model.valobj.TeamProgressVO;
import groupbuy.market.plus.domain.trade.service.MallTradeQueryService;
import groupbuy.market.plus.domain.trade.service.invite.InviteService;
import groupbuy.market.plus.domain.trade.service.refund.RefundOrderService;
import groupbuy.market.plus.domain.trade.service.settle.SettleOrderService;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.regex.Pattern;

@Slf4j
@RestController
@RequestMapping("/trade")
public class TradeController implements TradeService {

    private static final Pattern MALL_ORDER_NO = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");
    private static final BigDecimal MAX_REPORTED_PAYMENT = new BigDecimal("999999999999.99");

    @Resource
    private ITradeCaseService tradeCaseService;

    @Resource
    private SettleOrderService settleOrderService;

    @Resource
    private RefundOrderService refundOrderService;

    @Resource
    private InviteService inviteService;

    @Resource
    private MallTradeQueryService mallTradeQueryService;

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
            LockOrderCommand command = LockOrderCommand.builder()
                    .owner(owner)
                    .userId(lockOrderRequestDTO.getUserId())
                    .outTradeNo(lockOrderRequestDTO.getOutTradeNo())
                    .goodsId(lockOrderRequestDTO.getGoodsId())
                    .activityId(lockOrderRequestDTO.getActivityId())
                    .teamId(lockOrderRequestDTO.getTeamId())
                    .inviteId(lockOrderRequestDTO.getInviteId())
                    .tierId(lockOrderRequestDTO.getTierId())
                    .skipGroup(lockOrderRequestDTO.getSkipGroup())
                    .source(lockOrderRequestDTO.getSource())
                    .channel(lockOrderRequestDTO.getChannel())
                    .teamResultCallbackUrl(lockOrderRequestDTO.getTeamResultCallbackUrl())
                    .notifyConfig(toNotifyConfig(lockOrderRequestDTO.getNotifyConfig()))
                    .build();
            return lockResponse(tradeCaseService.lockOrder(command));
        } catch (LockReplayLookupException e) {
            // 重查失败沿用原入口的异常处理，保留商城按 HTTP 5xx 重试的行为。
            throw e.originalFailure();
        } catch (AppException e) {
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
            PreRefundEntity refundRequest = PreRefundEntity.builder()
                    .owner(owner)
                    .userId(refundOrderRequestDTO.getUserId())
                    .outTradeNo(refundOrderRequestDTO.getOutTradeNo())
                    .source(refundOrderRequestDTO.getSource())
                    .channel(refundOrderRequestDTO.getChannel())
                    .build();
            RefundResEntity refundResEntity = owner == null
                    ? refundOrderService.refundOrder(refundRequest)
                    : tradeCaseService.refundMallOrder(refundRequest);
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
        MallOrderStatus status = tradeCaseService.queryMallOrder(owner, outTradeNo);
        LockOrderEntity order = status.order();
        TeamProgressVO team = status.team();
        MallRefundResultVO refund = status.refund();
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
                        || StringUtils.isNotBlank(request.getInviteId()) || request.getTierId() != null)) {
                throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
            }
            validateMallNotifyConfig(request.getNotifyConfig());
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

    private void validateMallNotifyConfig(LockOrderRequestDTO.NotifyConfig config) {
        if (config == null) {
            return;
        }
        Integer type = config.getNotifyType();
        if ((!Integer.valueOf(1).equals(type) && !Integer.valueOf(2).equals(type))
                || config.getNotifyUrl() != null || config.getNotifyMQ() != null
                || config.getRefundNotifyMQ() != null || config.getHeaderRefundNotifyUrl() != null
                || config.getHeaderRefundNotifyMQ() != null) {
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

    private NotifyConfigVO toNotifyConfig(LockOrderRequestDTO.NotifyConfig config) {
        if (config == null) {
            return null;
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
