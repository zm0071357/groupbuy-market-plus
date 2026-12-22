package groupbuy.ops.trigger.http;

import groupbuy.ops.api.activity.campaign.dto.ShopCampaignEnrollmentDTO.*;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.activity.campaign.ShopCampaignEnrollmentCase;
import groupbuy.ops.cases.shop.access.ShopSsoCaseService;
import groupbuy.ops.domain.shop.access.model.valobj.ShopWorkspaceSession;
import groupbuy.ops.trigger.http.exception.ShopSsoEndpoint;
import groupbuy.ops.trigger.http.security.ShopWorkspaceTokens;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.function.Function;

import static groupbuy.ops.trigger.http.ShopCampaignEnrollmentDtoAssembler.page;

/** 新版单店大促页面，商城与店铺范围均来自实时核验后的会话。 */
@RestController
@ShopSsoEndpoint
@MerchantFeatureComponent
@RequestMapping("/workspace/api/v1/shop/campaigns")
public class ShopWorkspaceCampaignController {
    private final ShopSsoCaseService authentication;
    private final ShopCampaignEnrollmentCase enrollments;
    private final HttpServletRequest request;

    public ShopWorkspaceCampaignController(ShopSsoCaseService authentication, ShopCampaignEnrollmentCase enrollments,
                                           HttpServletRequest request) {
        this.authentication = authentication;
        this.enrollments = enrollments;
        this.request = request;
    }

    /** 查询当前可报名或全部已发布的大促。 */
    @GetMapping
    public ResponseEntity<Response<Page<Campaign>>> campaigns(@RequestParam(value = "status", defaultValue = "available") String status,
            @RequestParam(value = "page", defaultValue = "1") int pageNumber, @RequestParam(value = "size", defaultValue = "20") int size) {
        return read(shop -> page(enrollments.listCampaigns(shop, status, pageNumber, size),
                ShopCampaignEnrollmentDtoAssembler::campaign));
    }

    /** 读取该商城大促的固定报名规则和排期。 */
    @GetMapping("/{campaignId}")
    public ResponseEntity<Response<Campaign>> detail(@PathVariable("campaignId") long campaignId) {
        return read(shop -> ShopCampaignEnrollmentDtoAssembler.campaign(enrollments.campaignDetail(shop, campaignId)));
    }

    /** 按商城 SKU 接口查询当前店铺可选商品。 */
    @GetMapping("/{campaignId}/skus")
    public ResponseEntity<Response<SkuPage>> skus(@PathVariable("campaignId") long campaignId,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "cursor", required = false) String cursor,
            @RequestParam(value = "limit", defaultValue = "20") int limit) {
        return read(shop -> ShopCampaignEnrollmentDtoAssembler.skus(enrollments.search(shop, campaignId, keyword, cursor, limit)));
    }

    /** 分页查看本店在全部或指定大促中的报名。 */
    @GetMapping({"/submissions", "/{campaignId}/submissions"})
    public ResponseEntity<Response<Page<Submission>>> submissions(@PathVariable(value = "campaignId", required = false) Long campaignId,
            @RequestParam(value = "page", defaultValue = "1") int pageNumber, @RequestParam(value = "size", defaultValue = "20") int size) {
        return read(shop -> page(enrollments.listShop(shop, campaignId, pageNumber, size),
                ShopCampaignEnrollmentDtoAssembler::submission));
    }

    /** 创建报名或提交同 SKU 的完整待审方案。 */
    @PostMapping("/{campaignId}/submissions")
    public ResponseEntity<Response<Submission>> submit(@PathVariable("campaignId") long campaignId,
                                                       @Valid @RequestBody Submit body) {
        return execute(true, shop -> ShopCampaignEnrollmentDtoAssembler.submission(enrollments.submit(shop, campaignId,
                ShopCampaignEnrollmentDtoAssembler.input(body), body.version())));
    }

    /** 开场前撤回本店 SKU 并释放排期。 */
    @PostMapping("/{campaignId}/submissions/{id}/withdraw")
    public ResponseEntity<Response<Submission>> withdraw(@PathVariable("campaignId") long campaignId,
            @PathVariable("id") long id, @Valid @RequestBody Change change) {
        return execute(true, shop -> ShopCampaignEnrollmentDtoAssembler.submission(enrollments.withdraw(shop, campaignId, id, change.version())));
    }

    /** 下架本店已在售的单个 SKU。 */
    @PostMapping("/{campaignId}/submissions/{id}/offline")
    public ResponseEntity<Response<Submission>> offline(@PathVariable("campaignId") long campaignId,
            @PathVariable("id") long id, @Valid @RequestBody Change change) {
        return execute(true, shop -> ShopCampaignEnrollmentDtoAssembler.submission(enrollments.offline(shop, campaignId, id, change.version())));
    }

    private <T> ResponseEntity<Response<T>> read(Function<ShopWorkspaceSession,T> action) {
        return execute(false, action);
    }

    private <T> ResponseEntity<Response<T>> execute(boolean write, Function<ShopWorkspaceSession,T> action) {
        String token = ShopWorkspaceTokens.require(request);
        var session = authentication.authorize(token, false);
        T value = action.apply(session);
        if (write || "interactive".equals(request.getHeader("X-Workspace-Activity"))) {
            authentication.recordActivity(token, session);
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(value));
    }
}
