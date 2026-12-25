package groupbuy.ops.trigger.http;

import groupbuy.ops.api.activity.enforcement.ActivityEnforcementApi;
import groupbuy.ops.api.activity.enforcement.dto.ActivityEnforcementDTO.*;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.activity.enforcement.ActivityEnforcementCaseService;
import groupbuy.ops.domain.activity.enforcement.model.valobj.ActivityEnforcementModels.*;
import groupbuy.ops.trigger.http.security.OpsSessionInterceptor;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** 从运营会话取得平台身份，并将监管请求转换到领域模型。 */
@RestController
public class ActivityEnforcementController implements ActivityEnforcementApi {
    private final ActivityEnforcementCaseService service;

    public ActivityEnforcementController(ActivityEnforcementCaseService service) {
        this.service = service;
    }

    @Override
    public ResponseEntity<Response<PageResponse>> list(String mallId, String merchantId, String type, String keyword,
                                                       int page, int size) {
        var actor = OpsSessionInterceptor.requireIdentity();
        var result = service.list(actor, mallId, merchantId, type == null ? null : parseType(type), keyword, page, size);
        return ok(new PageResponse(result.items().stream().map(ActivityEnforcementController::response).toList(),
                result.hasMore()));
    }

    @Override
    public ResponseEntity<Response<ActivityResponse>> takedown(TakedownRequest request) {
        var actor = OpsSessionInterceptor.requireIdentity();
        var key = new Key(parseType(request.type()), request.id(), parseCampaignId(request.campaignId()),
                request.mallId(), request.merchantId());
        return ok(response(service.takedown(actor, key, request.reason())));
    }

    private static Type parseType(String type) {
        try {
            return Type.valueOf(type);
        } catch (IllegalArgumentException failure) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "活动类型不合法");
        }
    }

    private static Long parseCampaignId(String id) {
        if (id == null) {
            return null;
        }
        try {
            long value = Long.parseLong(id);
            if (value > 0 && id.equals(Long.toString(value))) {
                return value;
            }
        } catch (NumberFormatException ignored) {
            // 把超出范围或格式不符的编号统一映射到参数错误。
        }
        throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "大促编号不合法");
    }

    private static ActivityResponse response(View row) {
        Key key = row.key();
        return new ActivityResponse(key.type().name(), key.id(), string(key.campaignId()), key.mallId(), key.merchantId(),
                row.name(), row.status(), row.activityId(), row.skuId(), row.reason(), string(row.operatorId()),
                row.requestedAt(), row.completedAt());
    }

    private static String string(Long id) {
        return id == null ? null : id.toString();
    }

    private static <T> ResponseEntity<Response<T>> ok(T result) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(result));
    }
}
