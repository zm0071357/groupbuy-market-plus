package groupbuy.market.plus.trigger.http;

import groupbuy.market.plus.api.ShopOnboardingApi;
import groupbuy.market.plus.api.dto.ShopOnboardingDTO.ApplicationResponseDTO;
import groupbuy.market.plus.api.dto.ShopOnboardingDTO.ResubmitRequestDTO;
import groupbuy.market.plus.api.dto.ShopOnboardingDTO.SubmitRequestDTO;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.domain.mall.model.valobj.ShopOnboardingDetailsVO;
import groupbuy.market.plus.domain.mall.model.valobj.ShopOnboardingRelayResultVO;
import groupbuy.market.plus.domain.mall.service.ShopOnboardingRelayService;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletResponse;
import java.util.Locale;
import java.util.regex.Pattern;

import static groupbuy.market.plus.trigger.http.MallAccessAuthConfig.MALL_ID_ATTRIBUTE;

/** 接收已鉴权商城提交的商铺入驻资料。 */
@RestController
@RequestMapping("/open/v1/group-buy/shop-onboarding/applications")
public class ShopOnboardingController implements ShopOnboardingApi {

    private static final Pattern SHOP_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");
    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9._-]{1,64}");
    private static final Pattern PHONE = Pattern.compile("[+0-9][0-9 ()-]{2,31}");

    @Resource
    private ShopOnboardingRelayService relay;
    @Resource
    private HttpServletResponse servletResponse;

    @Override
    @PostMapping
    public Response<ApplicationResponseDTO> submit(@RequestAttribute(MALL_ID_ATTRIBUTE) String mallId,
                                                  @RequestHeader(value = "Idempotency-Key", required = false) String key,
                                                  @RequestBody SubmitRequestDTO request) {
        if (!matches(SHOP_ID, request.externalShopId()) || !matches(KEY, key)
                || !validContact(request.shopName(), request.phone(), request.email())) {
            return invalid();
        }
        return response(relay.submit(mallId, key, details(request.externalShopId(), request.shopName(),
                request.phone(), request.email(), null)));
    }

    @Override
    @GetMapping("/{applicationId}")
    public Response<ApplicationResponseDTO> detail(@RequestAttribute(MALL_ID_ATTRIBUTE) String mallId,
                                                  @PathVariable("applicationId") long applicationId) {
        if (applicationId < 1) {
            return invalid();
        }
        return response(relay.detail(mallId, applicationId));
    }

    @Override
    @PostMapping("/{applicationId}/resubmit")
    public Response<ApplicationResponseDTO> resubmit(@RequestAttribute(MALL_ID_ATTRIBUTE) String mallId,
                                                    @PathVariable("applicationId") long applicationId,
                                                    @RequestBody ResubmitRequestDTO request) {
        if (applicationId < 1 || request.version() == null || request.version() < 0
                || !validContact(request.shopName(), request.phone(), request.email())) {
            return invalid();
        }
        return response(relay.resubmit(mallId, applicationId,
                details(null, request.shopName(), request.phone(), request.email(), request.version())));
    }

    private static ShopOnboardingDetailsVO details(String id, String name, String phone, String email, Long version) {
        return new ShopOnboardingDetailsVO(id, name.strip(), phone.strip(), email.strip().toLowerCase(Locale.ROOT), version);
    }

    private static boolean validContact(String name, String phone, String email) {
        return validText(name, 120) && phone != null && matches(PHONE, phone.strip()) && validText(email, 254);
    }

    private static boolean validText(String value, int max) {
        return value != null && !value.isBlank() && value.strip().length() <= max
                && value.strip().codePoints().noneMatch(Character::isISOControl);
    }

    private static boolean matches(Pattern pattern, String value) {
        return value != null && pattern.matcher(value).matches();
    }

    /** 将 JSON 或路径解析错误统一返回商城 API 的参数错误。 */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public Response<ApplicationResponseDTO> invalid() {
        return response(new ShopOnboardingRelayResultVO(400, "0002", "请核对商铺入驻申请参数", null));
    }

    private Response<ApplicationResponseDTO> response(ShopOnboardingRelayResultVO result) {
        servletResponse.setStatus(result.status());
        var row = result.application();
        ApplicationResponseDTO data = row == null ? null : new ApplicationResponseDTO(row.applicationId(), row.mallId(),
                row.externalShopId(), row.shopName(), row.phone(), row.email(), row.status(), row.version(),
                row.rejectionReason(), row.shopAccountId(), row.createdAt(), row.updatedAt());
        return Response.<ApplicationResponseDTO>builder().code(result.code()).info(result.info()).data(data).build();
    }
}
