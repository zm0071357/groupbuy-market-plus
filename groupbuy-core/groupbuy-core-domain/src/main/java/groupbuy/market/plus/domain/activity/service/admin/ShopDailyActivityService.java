package groupbuy.market.plus.domain.activity.service.admin;

import groupbuy.market.plus.domain.activity.adapter.repository.ShopDailyActivityRepository;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityDraftVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.CampaignProductOfferVO.PlayType;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyPrice;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyTierVO;
import groupbuy.market.plus.domain.activity.model.valobj.ShopDailyOfferVO;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/** 按店铺最后确认的商品和价格执行日常拼团。 */
@Service
public class ShopDailyActivityService {
    private static final Pattern DAILY_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");
    private static final BigDecimal MAX_ORIGINAL_PRICE = new BigDecimal("999999.99");
    private final ShopDailyActivityRepository repository;

    public ShopDailyActivityService(ShopDailyActivityRepository repository) {
        this.repository = repository;
    }

    /** 将排期对应的活动编号、已保存原价及分档最终价格交给一次生效事务。 */
    public long publish(String dailyId, ActivityOwnerVO owner, ShopDailyOfferVO offer) {
        requireScopedId(dailyId, owner);
        if (offer == null || !text(offer.skuId(), 32) || !text(offer.goodsName(), 128)
                || !text(offer.name(), 100) || offer.startTime() == null || offer.endTime() == null
                || !offer.startTime().isBefore(offer.endTime()) || !between(offer.validMinutes(), 1, 1440)
                || !between(offer.userLimit(), 1, 100) || !GroupBuyPrice.isValidOffer(offer.originalPrice(), MAX_ORIGINAL_PRICE)) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        PlayType type = parseType(offer.playType());
        var configuredTiers = offer.tiers();
        if (configuredTiers == null || (type == PlayType.LADDER
                ? configuredTiers.size() < 2 || configuredTiers.size() > 10 : configuredTiers.size() != 1)) {
            throw failure(ResponseCodeEnum.E0036);
        }
        BigDecimal originalPrice = offer.originalPrice().setScale(2);
        ActivityDraftVO draft = type == PlayType.SKIP_GROUP
                ? skipGroupDraft(offer, originalPrice) : regularDraft(owner, offer, type, originalPrice);
        return repository.publish(dailyId, owner, offer.goodsName(), originalPrice, draft);
    }

    /** 对账查询返回过去已生效的核心活动编号。 */
    public long findActivityId(String dailyId, ActivityOwnerVO owner) {
        requireScopedId(dailyId, owner);
        Long activityId = repository.findActivityId(dailyId, owner);
        if (activityId == null) {
            throw failure(ResponseCodeEnum.E0039);
        }
        return activityId;
    }

    /** 提前发现核心已有活动的排期冲突，正式生效仍在事务内再次检查。 */
    public boolean hasSaleConflict(ActivityOwnerVO owner, String skuId, Instant startTime, Instant endTime) {
        if (owner == null || owner.isLegacy() || !text(skuId, 32) || startTime == null || endTime == null
                || !startTime.isBefore(endTime)) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        return repository.hasSaleConflict(owner, skuId, startTime, endTime);
    }

    /** 提前结束归属内的活动，重复结束无需再次截断组队。 */
    public void end(String dailyId, ActivityOwnerVO owner) {
        requireScopedId(dailyId, owner);
        if (!repository.stopSales(dailyId, owner)) {
            throw failure(ResponseCodeEnum.E0039);
        }
    }

    private ActivityDraftVO skipGroupDraft(ShopDailyOfferVO offer, BigDecimal originalPrice) {
        var tier = offer.tiers().get(0);
        if (tier == null || !Integer.valueOf(1).equals(tier.targetCount())) {
            throw failure(ResponseCodeEnum.E0036);
        }
        BigDecimal price = offer.skipGroupPrice() == null ? tier.memberPrice() : offer.skipGroupPrice();
        if (!GroupBuyPrice.isValidOffer(price, originalPrice)) {
            throw failure(ResponseCodeEnum.E0044);
        }
        if (tier.leaderPrice() != null && price.compareTo(tier.leaderPrice()) != 0) {
            throw failure(ResponseCodeEnum.E0036);
        }
        return draft(offer, List.of(), price.setScale(2), null);
    }

    private ActivityDraftVO regularDraft(ActivityOwnerVO owner, ShopDailyOfferVO offer, PlayType type,
                                         BigDecimal originalPrice) {
        if (offer.skipGroupPrice() != null) {
            throw failure(ResponseCodeEnum.E0044);
        }
        List<ShopDailyOfferVO.Tier> ordered = new ArrayList<>(offer.tiers());
        if (ordered.stream().anyMatch(tier -> tier == null || !between(tier.targetCount(), 2, 100))) {
            throw failure(ResponseCodeEnum.E0036);
        }
        ordered.sort(Comparator.comparing(ShopDailyOfferVO.Tier::targetCount));
        List<GroupBuyTierVO> tiers = new ArrayList<>();
        for (var tier : ordered) {
            BigDecimal leader = tier.leaderPrice() == null ? tier.memberPrice() : tier.leaderPrice();
            tiers.add(new GroupBuyTierVO(tiers.size() + 1L, tier.targetCount(), tier.memberPrice(), leader));
        }
        return draft(offer, GroupBuyTierVO.validate(tiers, originalPrice), null,
                type == PlayType.OLD_BRINGS_NEW ? owner.getMerchantId() : null);
    }

    private ActivityDraftVO draft(ShopDailyOfferVO offer, List<GroupBuyTierVO> tiers, BigDecimal skipPrice,
                                  String eligibilityShopId) {
        return new ActivityDraftVO(offer.name(), offer.skuId(), ActivityOwnerVO.OPEN_SOURCE,
                ActivityOwnerVO.OPEN_CHANNEL, offer.startTime(), offer.endTime(), offer.validMinutes(),
                offer.userLimit(), tiers, skipPrice != null, skipPrice, eligibilityShopId);
    }

    private PlayType parseType(String type) {
        try {
            return PlayType.valueOf(type == null ? "" : type);
        } catch (IllegalArgumentException failure) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
    }

    private void requireScopedId(String dailyId, ActivityOwnerVO owner) {
        if (dailyId == null || !DAILY_ID.matcher(dailyId).matches() || owner == null || owner.isLegacy()) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
    }

    private boolean between(Integer value, int min, int max) {
        return value != null && value >= min && value <= max;
    }

    private boolean text(String value, int max) {
        return value != null && !value.isBlank() && value.codePointCount(0, value.length()) <= max && value.equals(value.strip())
                && value.codePoints().noneMatch(Character::isISOControl);
    }

    private AppException failure(ResponseCodeEnum code) {
        return new AppException(code.getCode(), code.getInfo());
    }
}
