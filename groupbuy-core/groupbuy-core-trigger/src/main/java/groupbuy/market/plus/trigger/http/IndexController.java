package groupbuy.market.plus.trigger.http;

import com.alibaba.fastjson.JSON;
import groupbuy.market.plus.api.IndexService;
import groupbuy.market.plus.api.dto.IndexRequestDTO;
import groupbuy.market.plus.api.dto.IndexResponseDTO;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.domain.activity.model.entity.IndexTeamEntity;
import groupbuy.market.plus.domain.activity.model.entity.MarketProductEntity;
import groupbuy.market.plus.domain.activity.model.entity.TrialBalanceEntity;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyPrice;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyTierVO;
import groupbuy.market.plus.domain.activity.model.valobj.StatisticsVO;
import groupbuy.market.plus.domain.activity.service.IndexGroupBuyMarketService;
import groupbuy.market.plus.domain.trade.model.valobj.SkipGroupBalanceVO;
import groupbuy.market.plus.domain.trade.service.lock.LockOrderService;
import groupbuy.market.plus.domain.trade.service.lock.CustomerEligibilityService;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/index")
public class IndexController implements IndexService {

    @Resource
    private IndexGroupBuyMarketService indexGroupBuyMarketService;

    @Resource
    private LockOrderService lockOrderService;

    @Resource
    private CustomerEligibilityService customerEligibilityService;

    /** 使用认证商城及请求指定商家试算拼团商品。 */
    @PostMapping("/calc")
    public Response<IndexResponseDTO> index(@RequestAttribute(MallAccessAuthConfig.MALL_ID_ATTRIBUTE) String mallId,
                                            @RequestBody IndexRequestDTO indexRequestDTO) {
        try {
            return index(indexRequestDTO, ActivityOwnerVO.merchant(mallId, indexRequestDTO.getMerchantId()));
        } catch (AppException exception) {
            return Response.<IndexResponseDTO>builder().code(exception.getCode()).info(exception.getInfo()).build();
        }
    }

    @Override
    public Response<IndexResponseDTO> index(IndexRequestDTO indexRequestDTO) {
        return index(indexRequestDTO, ActivityOwnerVO.LEGACY);
    }

    private Response<IndexResponseDTO> index(IndexRequestDTO indexRequestDTO, ActivityOwnerVO owner) {
        try {
            String goodsId = indexRequestDTO.getGoodsId();
            String source = owner.isLegacy() ? indexRequestDTO.getSource() : ActivityOwnerVO.OPEN_SOURCE;
            String channel = owner.isLegacy() ? indexRequestDTO.getChannel() : ActivityOwnerVO.OPEN_CHANNEL;
            // 参数校验
            if (StringUtils.isBlank(indexRequestDTO.getUserId()) || StringUtils.isBlank(goodsId)
                    || StringUtils.isBlank(source) || StringUtils.isBlank(channel)
                    || !owner.isLegacy() && (goodsId.length() > 32 || !goodsId.equals(goodsId.strip())
                    || goodsId.codePoints().anyMatch(Character::isISOControl))) {
                return Response.<IndexResponseDTO>builder()
                        .code(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode())
                        .info(ResponseCodeEnum.ILLEGAL_PARAMETER.getInfo())
                        .build();
            }
            log.info("获取商品详情页面数据开始，商品ID：{}", indexRequestDTO.getGoodsId());

            // 试算获取优惠价格
            TrialBalanceEntity trialBalanceEntity = indexGroupBuyMarketService.indexMarketTrial(MarketProductEntity.builder()
                            .userId(indexRequestDTO.getUserId())
                            .goodsId(indexRequestDTO.getGoodsId())
                            .source(source)
                            .channel(channel)
                            .owner(owner)
                            .build());

            Long activityId = trialBalanceEntity.getActivityVO().getActivityId();
            boolean eligible = Boolean.TRUE.equals(trialBalanceEntity.getIsEnable());
            Date now = new Date();
            var activity = trialBalanceEntity.getActivityVO();
            boolean oldBringsNewEnabled = activity.getEligibilityShopId() != null;
            boolean canOpen = activity.getOpeningEnabled() == null || (activity.getOpeningEnabled()
                    && !now.before(activity.getStartTime()) && now.before(activity.getEndTime()));
            List<IndexResponseDTO.Tier> tiers = eligible && canOpen
                    ? GroupBuyTierVO.validate(trialBalanceEntity.getActivityVO().getTiers(), trialBalanceEntity.getOriginalPrice())
                            .stream()
                            .map(tier -> IndexResponseDTO.Tier.builder()
                                    .tierId(tier.tierId())
                                    .targetCount(tier.targetCount())
                                    .memberPrice(tier.memberPrice())
                                    .leaderPrice(GroupBuyPrice.leaderPrice(tier.memberPrice()))
                                    .build())
                            .toList()
                    : List.of();
            // 活动和内部商品已按归属定位，后续组队查询使用中台标识。
            String internalGoodsId = owner.isLegacy() ? goodsId : trialBalanceEntity.getGoodsId();
            List<IndexTeamEntity> teamEntityList = indexGroupBuyMarketService.getTeamList(
                    activityId, indexRequestDTO.getUserId(), internalGoodsId, source, channel, 1, 2, owner);
            // 查询统计信息
            StatisticsVO statisticsVO = indexGroupBuyMarketService.getStatistics(activityId, internalGoodsId, owner);

            // 组装响应体 - 商品信息
            IndexResponseDTO.Goods goods = IndexResponseDTO.Goods.builder()
                    .goodsId(goodsId)
                    .originalPrice(trialBalanceEntity.getOriginalPrice())
                    .deductionPrice(trialBalanceEntity.getDeductionPrice())
                    .payPrice(trialBalanceEntity.getPayPrice())
                    .build();
            // 组装响应体 - 拼团组队信息
            List<IndexResponseDTO.Team> teamList = new ArrayList<>();
            if (teamEntityList != null && !teamEntityList.isEmpty()) {
                for (IndexTeamEntity indexTeamEntity : teamEntityList) {
                    teamList.add(IndexResponseDTO.Team.builder()
                                    .teamId(indexTeamEntity.getTeamId())
                                    .tierId(eligible ? indexTeamEntity.getTierId() : null)
                                    .memberPrice(eligible ? indexTeamEntity.getMemberPrice() : null)
                                    .targetCount(indexTeamEntity.getTargetCount())
                                    .completeCount(indexTeamEntity.getCompleteCount())
                                    .lockCount(indexTeamEntity.getLockCount())
                                    .startTime(indexTeamEntity.getStartTime())
                                    .endTime(indexTeamEntity.getEndTime())
                                    .validTimeCountdown(IndexResponseDTO.Team.getValidTimeCountdown(indexTeamEntity.getStartTime(), indexTeamEntity.getEndTime()))
                                    .build());
                }
            }
            // 组装响应体 - 统计信息
            IndexResponseDTO.Statistics statistics = IndexResponseDTO.Statistics.builder()
                    .allTeamCount(statisticsVO.getAllTeamCount())
                    .allTeamCompleteCount(statisticsVO.getAllTeamCompleteCount())
                    .allTeamUserCount(statisticsVO.getAllTeamUserCount())
                    .build();

            IndexResponseDTO.SkipGroup skipGroup = null;
            if ((owner.isLegacy() || activity.isCampaignSkipOnly()) && eligible && canOpen && !oldBringsNewEnabled
                    && GroupBuyPrice.isValidOffer(activity.getSkipGroupPrice(), trialBalanceEntity.getOriginalPrice())) {
                SkipGroupBalanceVO balance = owner.isLegacy()
                        ? lockOrderService.getSkipGroupBalance(indexRequestDTO.getUserId(), source, channel)
                        : lockOrderService.getSkipGroupBalance(owner, indexRequestDTO.getUserId(), source, channel);
                skipGroup = new IndexResponseDTO.SkipGroup(activity.getSkipGroupPrice(), balance.available(), balance.ordersUntilNext());
            }
            IndexResponseDTO indexResponseDTO = IndexResponseDTO.builder()
                    .activityId(activityId)
                    .goods(goods)
                    .tiers(tiers)
                    .skipGroup(skipGroup)
                    .customerEligibility(owner.isLegacy() || oldBringsNewEnabled
                            ? customerEligibility(indexRequestDTO.getUserId(), oldBringsNewEnabled, eligible, canOpen)
                            : null)
                    .teamList(teamList)
                    .statistics(statistics)
                    .build();
            log.info("获取商品详情页面数据完成：{}", JSON.toJSONString(indexResponseDTO));
            return Response.<IndexResponseDTO>builder()
                    .code(ResponseCodeEnum.SUCCESS.getCode())
                    .info(ResponseCodeEnum.SUCCESS.getInfo())
                    .data(indexResponseDTO)
                    .build();

        } catch (Exception e) {
            if (e instanceof AppException appException) {
                log.warn("商品拼团试算被拒绝，商品ID：{}，错误码：{}", indexRequestDTO.getGoodsId(), appException.getCode());
                return Response.<IndexResponseDTO>builder().code(appException.getCode()).info(appException.getInfo()).build();
            }
            log.info("获取商品详情页面数据失败，商品ID：{}，错误信息：{}", indexRequestDTO.getGoodsId(), e);
            return Response.<IndexResponseDTO>builder()
                    .code(ResponseCodeEnum.UN_ERROR.getCode())
                    .info(ResponseCodeEnum.UN_ERROR.getInfo())
                    .build();
        }
    }

    private IndexResponseDTO.CustomerEligibility customerEligibility(String userId, boolean oldBringsNewEnabled,
                                                                      boolean eligible, boolean canOpen) {
        if (!oldBringsNewEnabled) {
            return null;
        }
        if (!eligible) {
            String code = ResponseCodeEnum.E0033.getCode();
            return new IndexResponseDTO.CustomerEligibility(false, false, code, code);
        }
        CustomerEligibilityService.Qualification qualification = customerEligibilityService.qualify(userId);
        ResponseCodeEnum openRejection = canOpen ? qualification.rejection(false) : ResponseCodeEnum.E0038;
        ResponseCodeEnum joinRejection = qualification.rejection(true);
        return new IndexResponseDTO.CustomerEligibility(openRejection == null, joinRejection == null,
                openRejection == null ? null : openRejection.getCode(), joinRejection == null ? null : joinRejection.getCode());
    }

}
