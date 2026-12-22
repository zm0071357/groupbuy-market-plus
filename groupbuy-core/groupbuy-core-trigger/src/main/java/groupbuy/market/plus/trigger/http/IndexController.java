package groupbuy.market.plus.trigger.http;

import groupbuy.market.plus.api.IndexService;
import groupbuy.market.plus.api.dto.IndexRequestDTO;
import groupbuy.market.plus.api.dto.IndexResponseDTO;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.cases.IIndexCaseService;
import groupbuy.market.plus.domain.activity.model.entity.MarketProductEntity;
import groupbuy.market.plus.domain.activity.model.entity.TrialBalanceEntity;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.StatisticsVO;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/index")
public class IndexController implements IndexService {

    @Resource
    private IIndexCaseService indexCaseService;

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

            IIndexCaseService.Result result = indexCaseService.trial(MarketProductEntity.builder()
                    .userId(indexRequestDTO.getUserId())
                    .goodsId(goodsId)
                    .source(source)
                    .channel(channel)
                    .owner(owner)
                    .build());
            return Response.<IndexResponseDTO>builder()
                    .code(ResponseCodeEnum.SUCCESS.getCode())
                    .info(ResponseCodeEnum.SUCCESS.getInfo())
                    .data(toResponse(goodsId, result))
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

    private IndexResponseDTO toResponse(String goodsId, IIndexCaseService.Result result) {
        TrialBalanceEntity trial = result.trial();
        IndexResponseDTO.Goods goods = IndexResponseDTO.Goods.builder()
                .goodsId(goodsId)
                .originalPrice(trial.getOriginalPrice())
                .deductionPrice(trial.getDeductionPrice())
                .payPrice(trial.getPayPrice())
                .build();
        List<IndexResponseDTO.Tier> tiers = result.tiers().stream()
                .map(tier -> IndexResponseDTO.Tier.builder()
                        .tierId(tier.tierId())
                        .targetCount(tier.targetCount())
                        .memberPrice(tier.memberPrice())
                        .leaderPrice(tier.payableByLeader())
                        .build())
                .toList();
        List<IndexResponseDTO.Team> teams = result.teams().stream()
                .map(team -> IndexResponseDTO.Team.builder()
                        .teamId(team.getTeamId())
                        .tierId(team.getTierId())
                        .memberPrice(team.getMemberPrice())
                        .canJoin(team.getCanJoin())
                        .joinRejectCode(team.getJoinRejection() == null ? null : team.getJoinRejection().getCode())
                        .targetCount(team.getTargetCount())
                        .completeCount(team.getCompleteCount())
                        .lockCount(team.getLockCount())
                        .startTime(team.getStartTime())
                        .endTime(team.getEndTime())
                        .validTimeCountdown(IndexResponseDTO.Team.getValidTimeCountdown(
                                team.getStartTime(), team.getEndTime(), result.teamSnapshotTimeMillis()))
                        .build())
                .toList();
        StatisticsVO statistics = result.statistics();
        IIndexCaseService.SkipGroup skipGroup = result.skipGroup();
        return IndexResponseDTO.builder()
                .activityId(trial.getActivityVO().getActivityId())
                .goods(goods)
                .tiers(tiers)
                .skipGroup(skipGroup == null ? null : new IndexResponseDTO.SkipGroup(skipGroup.payPrice(),
                        skipGroup.balance().available(), skipGroup.balance().ordersUntilNext()))
                .customerEligibility(toEligibility(result.customerEligibility()))
                .teamList(teams)
                .statistics(IndexResponseDTO.Statistics.builder()
                        .allTeamCount(statistics.getAllTeamCount())
                        .allTeamCompleteCount(statistics.getAllTeamCompleteCount())
                        .allTeamUserCount(statistics.getAllTeamUserCount())
                        .build())
                .build();
    }

    private IndexResponseDTO.CustomerEligibility toEligibility(IIndexCaseService.CustomerEligibility eligibility) {
        if (eligibility == null) {
            return null;
        }
        ResponseCodeEnum open = eligibility.openRejection();
        ResponseCodeEnum join = eligibility.joinRejection();
        return new IndexResponseDTO.CustomerEligibility(open == null, join == null,
                open == null ? null : open.getCode(), join == null ? null : join.getCode());
    }
}
