package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.catalog.InternalActivitySkuApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.trigger.http.exception.ShopSsoEndpoint;
import groupbuy.ops.trigger.http.security.ShopIntakeServiceInterceptor;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 在核心服务的可信商城归属内，复用店铺 SKU 复核。 */
@MerchantFeatureComponent
@ShopSsoEndpoint
@RestController
public class InternalActivitySkuController implements InternalActivitySkuApi {

    private final ShopSkuPort catalog;

    /** 由运营服务持有商城复核配置和凭证。 */
    public InternalActivitySkuController(ShopSkuPort catalog) {
        this.catalog = catalog;
    }

    @Override
    public ResponseEntity<Response<Product>> verify(String merchantId, String skuId) {
        String mallId = ShopIntakeServiceInterceptor.requireMallId();
        if (merchantId.isBlank() || !merchantId.equals(merchantId.strip())
                || merchantId.codePointCount(0, merchantId.length()) > 128
                || merchantId.codePoints().anyMatch(ch -> Character.isISOControl(ch) || ch >= 0xD800 && ch <= 0xDFFF)) {
            throw ShopSsoException.invalidRequest();
        }
        var verification = catalog.verify(mallId, merchantId, List.of(skuId));
        Product product = null;
        if ("ACTIVE".equals(verification.shopEligibility())) {
            var sku = verification.items().get(0);
            if ("RETRY".equals(sku.status())) {
                throw ShopSkuPort.unavailable();
            }
            if ("SELLABLE".equals(sku.status())) {
                product = new Product(sku.skuId(), sku.name(), sku.originalPrice());
            }
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(product));
    }
}
