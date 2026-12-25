package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.catalog.MallAudienceTagDTO.Create;
import groupbuy.ops.api.mall.catalog.MallAudienceTagDTO.Page;
import groupbuy.ops.api.mall.catalog.MallAudienceTagDTO.Tag;
import groupbuy.ops.api.mall.catalog.MallAudienceTagDTO.Update;
import groupbuy.ops.api.mall.catalog.MallOperationsAudienceTagApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.mall.catalog.MallOperationsAudienceTagCase;
import groupbuy.ops.cases.mall.operations.MallOperationsSsoCaseService;
import groupbuy.ops.cases.shop.access.ShopSsoCaseService;
import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag.Scope;
import groupbuy.ops.domain.mall.catalog.service.MallAudienceTagService;
import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.trigger.http.exception.ShopSsoEndpoint;
import groupbuy.ops.trigger.http.security.ShopWorkspaceTokens;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.function.Function;

import static groupbuy.ops.trigger.http.MallAudienceTagDtoAssembler.page;
import static groupbuy.ops.trigger.http.MallAudienceTagDtoAssembler.response;
import static groupbuy.ops.trigger.http.MallAudienceTagDtoAssembler.tag;

/** 验证运营或店铺工作区的当前授权，再访问对应商城的人群标签。 */
@MerchantFeatureComponent
@ShopSsoEndpoint
@RestController
public class WorkspaceAudienceTagController implements MallOperationsAudienceTagApi {
    private final MallAudienceTagService tags;
    private final MallOperationsAudienceTagCase management;
    private final MallOperationsSsoCaseService mallSessions;
    private final ShopSsoCaseService shopSessions;
    private final HttpServletRequest request;

    public WorkspaceAudienceTagController(MallAudienceTagService tags, MallOperationsAudienceTagCase management,
                                          MallOperationsSsoCaseService mallSessions, ShopSsoCaseService shopSessions,
                                          HttpServletRequest request) {
        this.tags = tags;
        this.management = management;
        this.mallSessions = mallSessions;
        this.shopSessions = shopSessions;
        this.request = request;
    }

    @Override
    public ResponseEntity<Response<Page>> list(String keyword, String cursor, int limit, boolean includeDisabled) {
        return inMallWorkspace(session -> page(management.list(session, keyword, cursor, limit, includeDisabled)));
    }

    @Override
    public ResponseEntity<Response<Tag>> create(Create input) {
        return inMallWorkspace(session -> response(tag(management.create(session, input.tagId(), input.tagName(),
                input.enabled(), input.availableToShops()))));
    }

    @Override
    public ResponseEntity<Response<Tag>> edit(String tagId, Update input) {
        return inMallWorkspace(session -> response(tag(management.edit(session, tagId, input.tagName(),
                input.enabled(), input.availableToShops()))));
    }

    /** 查询商城对当前单店工作区开放的标签。 */
    @GetMapping("/workspace/api/v1/shop/audience-tags")
    public ResponseEntity<Response<Page>> shop(@RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String cursor,
                                               @RequestParam(defaultValue = "20") int limit) {
        String token = ShopWorkspaceTokens.require(request);
        var session = shopSessions.authorize(token, false);
        try {
            var result = page(tags.list(session.mallId(), keyword, cursor, limit, Scope.SHOP));
            if (isInteractive()) {
                shopSessions.recordActivity(token, session);
            }
            return result;
        } catch (MerchantException failure) {
            throw workspaceError(failure);
        }
    }

    private <T> ResponseEntity<Response<T>> inMallWorkspace(
            Function<MallOperationsSession, ResponseEntity<Response<T>>> operation) {
        String token = ShopWorkspaceTokens.require(request);
        var session = mallSessions.authorize(token);
        try {
            var result = operation.apply(session);
            if (isInteractive()) {
                mallSessions.recordActivity(token);
            }
            return result;
        } catch (MerchantException failure) {
            throw workspaceError(failure);
        }
    }

    private static ShopSsoException workspaceError(MerchantException failure) {
        return switch (failure.getError()) {
            case INVALID_PARAMETER -> new ShopSsoException(400, failure.getError().getCode(), failure.getMessage());
            case NOT_FOUND -> new ShopSsoException(404, failure.getError().getCode(), failure.getMessage());
            case CONFLICT -> new ShopSsoException(409, failure.getError().getCode(), failure.getMessage());
            default -> ShopSsoException.workspaceUnavailable();
        };
    }

    private boolean isInteractive() {
        return "interactive".equals(request.getHeader("X-Workspace-Activity"));
    }
}
