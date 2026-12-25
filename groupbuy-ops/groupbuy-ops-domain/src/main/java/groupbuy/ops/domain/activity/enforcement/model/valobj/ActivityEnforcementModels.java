package groupbuy.ops.domain.activity.enforcement.model.valobj;

import groupbuy.ops.domain.account.ops.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;

import java.time.Instant;
import java.util.List;

/** 平台处置对象、执行队列及监管查询结果。 */
public final class ActivityEnforcementModels {
    public static final String PERMISSION = "activity:enforcement";
    public static final String AUDIT_ACTION = "PLATFORM_ACTIVITY_TAKEDOWN";

    private ActivityEnforcementModels() {}

    /** 监管对象的业务类型。 */
    public enum Type { DAILY, CAMPAIGN_SKU }

    /** 日常活动使用排期编号，大促商品使用报名编号，商城及店铺限定归属。 */
    public record Key(Type type, String id, Long campaignId, String mallId, String merchantId) {
        /** 商城直接创建的普通活动使用核心活动编号。 */
        public boolean directActivity() {
            return type == Type.DAILY && id.startsWith("direct-");
        }

        /** 取直接创建活动的核心活动编号。 */
        public long directActivityId() {
            return Long.parseLong(id.substring("direct-".length()));
        }

        /** 旧版报名与新版使用不同的自增空间，监管 ID 以此前缀区分。 */
        public boolean legacySubmission() {
            return type == Type.CAMPAIGN_SKU && id.startsWith("legacy-");
        }

        /** 取大促所属版本的实际报名编号。 */
        public long submissionId() {
            return Long.parseLong(legacySubmission() ? id.substring("legacy-".length()) : id);
        }

        public String auditTarget() {
            return mallId + "/" + type.name() + "/" + id;
        }
    }

    /** 保存原操作人和原因，处理成功后记录确认时间。 */
    public record Takedown(Key key, String skuId, long operatorId, String reason, Instant requestedAt, Instant completedAt) {}

    /** 可用于监管筛选和展示的活动数据。 */
    public record View(Key key, String name, String status, String activityId, String skuId, String reason,
                       Long operatorId, Instant requestedAt, Instant completedAt) {}

    /** 监管列表按开始时间及对象编号分页。 */
    public record Page(List<View> items, boolean hasMore) {}

    /** 团一团平台运营和超级管理员均可进入活动监管。 */
    public static void requireOperator(SessionIdentityVO actor) {
        if (actor == null || !canOperate(actor)) {
            throw new OpsException(OpsErrorCodeEnum.FORBIDDEN);
        }
        actor.requirePermission(PERMISSION);
    }

    /** 系统会话只向平台运营角色发布监管菜单权限。 */
    public static boolean canOperate(SessionIdentityVO actor) {
        return actor.roles().contains(RoleCodeEnum.OPERATOR) || actor.roles().contains(RoleCodeEnum.SUPER_ADMIN);
    }
}
