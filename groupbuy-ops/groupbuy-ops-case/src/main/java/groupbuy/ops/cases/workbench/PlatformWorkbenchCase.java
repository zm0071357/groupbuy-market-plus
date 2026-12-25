package groupbuy.ops.cases.workbench;

import groupbuy.ops.domain.mall.onboarding.model.valobj.MallOnboardingPermissionEnum;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.domain.workbench.OperationsWorkbenchRepository;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import groupbuy.ops.domain.workbench.WorkbenchViews.*;
import org.springframework.stereotype.Service;

import java.time.Instant;

/** 团一团运营的商城入驻首页。 */
@Service
public class PlatformWorkbenchCase {
    private final OperationsWorkbenchRepository repository;

    public PlatformWorkbenchCase(OperationsWorkbenchRepository repository) {
        this.repository = repository;
    }

    /** 只对有权查看商城入驻的员工显示待办统计。 */
    public Inbox inbox(SessionIdentityVO actor) {
        MallOnboardingPermissionEnum.LIST.require(actor);
        return repository.inbox();
    }

    /** 按更新时间及编号分页，稳定展示等待最久的申请。 */
    public QueuePage queue(SessionIdentityVO actor, String status, String cursor, int limit) {
        MallOnboardingPermissionEnum.LIST.require(actor);
        if (limit < 1 || limit > 100) {
            throw invalid();
        }
        if (!"PENDING_REVIEW".equals(status) && !"PENDING_ACTIVATION".equals(status)) {
            throw invalid();
        }
        var after = cursor(cursor);
        var rows = repository.queue(status, after.time(), after.id(), limit + 1);
        var page = rows.stream().limit(limit).toList();
        if (rows.size() <= limit) {
            return new QueuePage(page, null);
        }
        var last = page.get(page.size() - 1);
        return new QueuePage(page, last.queuedAt().toEpochMilli() + ":" + last.id());
    }

    private static Cursor cursor(String value) {
        if (value == null) {
            return new Cursor(null, null);
        }
        if (!value.matches("[0-9]{1,15}:[1-9][0-9]{0,18}")) {
            throw invalid();
        }
        try {
            int split = value.indexOf(':');
            return new Cursor(Instant.ofEpochMilli(Long.parseLong(value.substring(0, split))),
                    Long.parseLong(value.substring(split + 1)));
        } catch (NumberFormatException failure) {
            throw invalid();
        }
    }

    private static OpsException invalid() {
        return new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
    }

    private record Cursor(Instant time, Long id) {}
}
