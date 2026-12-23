package groupbuy.ops.api.mall.catalog;

import groupbuy.ops.api.response.Response;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;

/** 供已认证的拼团核心复核指定店铺的单个 SKU。 */
@RequestMapping(InternalActivitySkuApi.BASE)
public interface InternalActivitySkuApi {
    String BASE = "/internal/merchant/v1/shop-intake/activity-sku";

    /** 返回可售 SKU，商品或店铺不可售时 data 为空。 */
    @GetMapping
    ResponseEntity<Response<Product>> verify(@RequestParam("merchantId") String merchantId,
                                              @RequestParam("skuId") String skuId);

    /** 商城复核得到的商品编号、名称和单件原价，金额单位为元。 */
    record Product(String skuId, String name, BigDecimal originalPrice) {}
}
