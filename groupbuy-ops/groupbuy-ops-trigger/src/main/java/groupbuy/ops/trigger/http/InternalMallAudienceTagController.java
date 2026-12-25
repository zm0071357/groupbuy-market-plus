package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.catalog.InternalMallAudienceTagApi;
import groupbuy.ops.api.mall.catalog.MallAudienceTagDTO.Page;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.domain.mall.catalog.model.valobj.MallAudienceTag.Scope;
import groupbuy.ops.domain.mall.catalog.service.MallAudienceTagService;
import groupbuy.ops.trigger.http.security.ShopIntakeServiceInterceptor;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** 接受已通过独立服务鉴权的核心商城标签查询。 */
@MerchantFeatureComponent
@RestController
public class InternalMallAudienceTagController implements InternalMallAudienceTagApi {
    private final MallAudienceTagService tags;

    public InternalMallAudienceTagController(MallAudienceTagService tags) {
        this.tags = tags;
    }

    @Override
    public ResponseEntity<Response<Page>> list(String keyword, String cursor, int limit) {
        String mallId = ShopIntakeServiceInterceptor.requireMallId();
        try {
            return MallAudienceTagDtoAssembler.page(tags.list(mallId, keyword, cursor, limit, Scope.ALL));
        } catch (MerchantException failure) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, failure.getMessage());
        }
    }
}
