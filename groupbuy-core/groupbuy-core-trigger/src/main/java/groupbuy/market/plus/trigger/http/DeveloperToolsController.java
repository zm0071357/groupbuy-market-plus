package groupbuy.market.plus.trigger.http;

import groupbuy.market.plus.api.dto.DeveloperToolsDTO.*;
import groupbuy.market.plus.api.dto.DeveloperTraceDTO;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.domain.mall.model.valobj.MallScope;
import groupbuy.market.plus.domain.mall.service.MallAccessService;
import groupbuy.market.plus.domain.mall.service.MallDiagnostics;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

/** 沿用管理面凭证，所有读写只对外部商城开放。 */
@RestController
@RequestMapping("/admin/group-buy/malls/{mallId}/diagnostics")
public class DeveloperToolsController {
    private final MallAccessService malls;
    private final MallDiagnostics diagnostics;
    @javax.annotation.Resource
    private groupbuy.market.plus.domain.trade.service.DeveloperTraceService traces;

    /** 按当前商城范围返回真实快照，不做投递、补偿或退款。 */
    @GetMapping("/trace")
    public ResponseEntity<Response<DeveloperTraceDTO>> trace(@PathVariable String mallId,
            @RequestHeader(OpsMallScope.HEADER) String scope,@RequestParam String type,@RequestParam String key) {
        check(mallId,scope);
        var result = traces.trace(mallId,type,key);
        var t = result.team();
        var team = t == null ? null : new DeveloperTraceDTO.Team(t.teamId(),t.status(),t.targetCount(),
                t.completeCount(),t.lockCount(),t.virtualCompleted(),t.createdAt(),t.changedAt(),t.deadline());
        var orders = result.orders().stream().map(o -> new DeveloperTraceDTO.Order(o.outTradeNo(),o.orderId(),
                o.status(),o.createdAt(),o.paidAt(),o.refundAt())).toList();
        var tasks = result.tasks().stream().map(n -> new DeveloperTraceDTO.Task(n.eventId(),n.taskType(),n.status(),
                n.attempts(),n.createdAt(),n.changedAt(),n.nextAt())).toList();
        return ok(new DeveloperTraceDTO(team,orders,tasks,result.truncated()));
    }

    public DeveloperToolsController(MallAccessService malls, MallDiagnostics diagnostics) {
        this.malls = malls;
        this.diagnostics = diagnostics;
    }

    /** 查询签名准备状态和隔离地址。 */
    @GetMapping
    public ResponseEntity<Response<Readiness>> status(@PathVariable String mallId, @RequestHeader(OpsMallScope.HEADER) String scope) {
        check(mallId,scope);
        var s = diagnostics.status(mallId);
        return ok(new Readiness(s.signingReady(),s.testConfigured(),s.testApproved(),s.testUrl()));
    }

    /** 保存地址不影响实际交易通知。 */
    @PutMapping("/target")
    public ResponseEntity<Response<Readiness>> target(@PathVariable String mallId, @RequestHeader(OpsMallScope.HEADER) String scope,
            @RequestBody TestTarget input) {
        check(mallId,scope);
        diagnostics.configure(mallId,input.testUrl());
        return status(mallId,scope);
    }

    /** 用实际用户资格网关进行只读检查。 */
    @PostMapping("/profile")
    public ResponseEntity<Response<List<String>>> profile(@PathVariable String mallId, @RequestHeader(OpsMallScope.HEADER) String scope,
            @RequestBody Profile input) {
        check(mallId,scope);
        var attributes = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (attributes != null) attributes.setAttribute("groupbuy.developer.probe",Boolean.TRUE,0);
        return ok(diagnostics.profile(mallId,input.userId()));
    }

    /** 不接收用户传入的事件和回调地址。 */
    @PostMapping("/simulate")
    public ResponseEntity<Response<List<Step>>> simulate(@PathVariable String mallId, @RequestHeader(OpsMallScope.HEADER) String scope,
            @RequestBody Scenario input) {
        check(mallId,scope);
        return ok(diagnostics.simulate(mallId,input.scenario()).stream().map(s -> new Step(
                s.event().eventId(),s.event().action(),s.event().orders(),s.result().httpStatus(),s.result().code(),s.elapsedMs())).toList());
    }

    private void check(String id, String scope) {
        if (OpsMallScope.parse(scope) != MallScope.EXTERNAL || malls.find(MallScope.EXTERNAL,null,id) == null) {
            throw new AppException("0004","未找到商城");
        }
    }

    @ExceptionHandler(AppException.class)
    public Response<Void> refused(AppException ex) {
        return Response.<Void>builder().code(ex.getCode()).info(ex.getInfo()).build();
    }

    private <T> ResponseEntity<Response<T>> ok(T data) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.<T>builder()
                .code(ResponseCodeEnum.SUCCESS.getCode()).info("成功").data(data).build());
    }
}
