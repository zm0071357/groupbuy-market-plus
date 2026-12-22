package groupbuy.ops.api.activity.enforcement;

import groupbuy.ops.api.activity.enforcement.dto.ActivityEnforcementDTO.*;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** 平台运营活动监管接口。 */
@RequestMapping(ActivityEnforcementApi.BASE)
public interface ActivityEnforcementApi {
    String BASE = "/ops/api/v1/activity-enforcement";

    /** 分页查询可下架活动和历史处置结果。 */
    @GetMapping
    ResponseEntity<Response<PageResponse>> list(@RequestParam(name = "mallId", required = false) String mallId,
            @RequestParam(name = "merchantId", required = false) String merchantId,
            @RequestParam(name = "type", required = false) String type,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "size", defaultValue = "20") int size);

    /** 下架指定活动并返回当前处理结果。 */
    @PostMapping("/takedowns")
    ResponseEntity<Response<ActivityResponse>> takedown(@Valid @RequestBody TakedownRequest request);
}
