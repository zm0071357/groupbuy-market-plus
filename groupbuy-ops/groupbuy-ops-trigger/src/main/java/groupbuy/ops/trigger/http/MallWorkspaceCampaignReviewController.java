package groupbuy.ops.trigger.http;

import groupbuy.ops.api.activity.campaign.dto.ShopCampaignEnrollmentDTO.*;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.activity.campaign.ShopCampaignEnrollmentCase;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.trigger.http.exception.MerchantApiEndpoint;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import static groupbuy.ops.trigger.http.ShopCampaignEnrollmentDtoAssembler.page;

/** 原商城大促审核页读取和处理新版工作区报名。 */
@RestController
@MerchantApiEndpoint
@MerchantFeatureComponent
@RequestMapping("/merchant/api/v1/malls/{mallId}/campaigns/{campaignId}/workspace-submissions")
public class MallWorkspaceCampaignReviewController {
    private final ShopCampaignEnrollmentCase enrollments;

    public MallWorkspaceCampaignReviewController(ShopCampaignEnrollmentCase enrollments) {
        this.enrollments = enrollments;
    }

    /** 根据首次报名、复审或全部筛选本场商品。 */
    @GetMapping
    public ResponseEntity<Response<Page<Submission>>> list(@PathVariable("mallId") String mallId,
            @PathVariable("campaignId") long campaignId, @RequestParam(value = "reviewType", required = false) String reviewType,
            @RequestParam(value = "page", defaultValue = "1") int pageNumber, @RequestParam(value = "size", defaultValue = "20") int size) {
        return success(page(enrollments.listMall(MerchantSessionInterceptor.requireIdentity(), mallId, campaignId,
                reviewType, pageNumber, size), ShopCampaignEnrollmentDtoAssembler::submission));
    }

    /** 使用现有商城大促审核权限处理指定版本。 */
    @PostMapping("/{id}/review")
    public ResponseEntity<Response<Submission>> review(@PathVariable("mallId") String mallId,
            @PathVariable("campaignId") long campaignId, @PathVariable("id") long id, @Valid @RequestBody Review body) {
        return success(ShopCampaignEnrollmentDtoAssembler.submission(enrollments.review(
                MerchantSessionInterceptor.requireIdentity(), mallId, campaignId, id, body.version(), body.approved(), body.reason())));
    }

    /** 商城按已有权限下架指定在售 SKU。 */
    @PostMapping("/{id}/offline")
    public ResponseEntity<Response<Submission>> offline(@PathVariable("mallId") String mallId,
            @PathVariable("campaignId") long campaignId, @PathVariable("id") long id, @Valid @RequestBody Change change) {
        return success(ShopCampaignEnrollmentDtoAssembler.submission(enrollments.mallOffline(
                MerchantSessionInterceptor.requireIdentity(), mallId, campaignId, id, change.version())));
    }

    /** 保留新版报名的业务异常和用户可读提示。 */
    @ExceptionHandler(ShopSsoException.class)
    public ResponseEntity<Response<Void>> failure(ShopSsoException failure) {
        return ResponseEntity.status(failure.status()).cacheControl(CacheControl.noStore())
                .body(new Response<>(failure.code(), failure.getMessage(), null));
    }

    private static <T> ResponseEntity<Response<T>> success(T value) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(value));
    }
}
