package groupbuy.ops.cases.shop.onboarding;

import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.domain.shop.onboarding.model.valobj.AuthorizedShopVO;

import java.util.List;

/** 提供当前账号的商铺工作区和邮箱验证后的授权确认。 */
public interface IShopMembershipCaseService {

    /** 获取当前账号的一批已授权商铺。 */
    Page listActive(MerchantIdentityVO actor, long after);

    /** 获取当前账号的一批待本人确认的商铺。 */
    Page listPending(MerchantIdentityVO actor, long after);

    /** 校验账号具有该商铺的当前授权，并确认所属商城启用。 */
    AuthorizedShopVO requireActiveShop(MerchantIdentityVO actor, long shopAccountId);

    /** 验证短期邮箱证明，并确认当前账号的待确认授权。 */
    AuthorizedShopVO accept(MerchantIdentityVO actor, long shopAccountId, String proofToken);

    /** 查询结果按商铺编号分页，游标为空时已到末页。 */
    record Page(List<AuthorizedShopVO> items, Long nextAfter) {
    }
}
