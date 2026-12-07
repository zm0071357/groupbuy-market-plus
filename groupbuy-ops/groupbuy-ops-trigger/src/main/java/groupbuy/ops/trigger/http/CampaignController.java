package groupbuy.ops.trigger.http;

import cn.dev33.satoken.annotation.SaCheckPermission;
import groupbuy.ops.api.OpsResponse;
import groupbuy.ops.api.dto.CampaignDTO;
import groupbuy.ops.domain.campaign.Campaign;
import groupbuy.ops.domain.campaign.CampaignService;
import groupbuy.ops.domain.system.SessionIdentity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static groupbuy.ops.domain.campaign.CampaignService.LIST;
import static groupbuy.ops.domain.campaign.CampaignService.WRITE;

/** 运营创建、发布和结束整场大促。 */
@RestController
@RequestMapping(OpsWebSecurityConfig.API_BASE + "/campaigns")
public class CampaignController {
    private final CampaignService service;

    public CampaignController(CampaignService service) {
        this.service = service;
    }

    /** 查询运营可见的大促。 */
    @GetMapping
    @SaCheckPermission(LIST)
    public OpsResponse<List<CampaignDTO.Detail>> list(@RequestParam(defaultValue = "0") long afterId,
                                                      @RequestParam(defaultValue = "30") int limit) {
        return OpsResponse.success(service.list(afterId, limit, null).stream().map(CampaignController::toDto).toList());
    }

    /** 查看大促配置。 */
    @GetMapping("/{id}")
    @SaCheckPermission(LIST)
    public OpsResponse<CampaignDTO.Detail> detail(@PathVariable long id) {
        return OpsResponse.success(toDto(service.detail(id)));
    }

    /** 创建未发布的大促草稿。 */
    @PostMapping
    @SaCheckPermission(WRITE)
    public OpsResponse<CampaignDTO.Detail> create(@RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor,
                                                   @RequestBody CampaignDTO.Draft d) {
        return OpsResponse.success(toDto(service.save(actor.id(), null, toDomain(d))));
    }

    /** 编辑尚未发布的规则。 */
    @PutMapping("/{id}")
    @SaCheckPermission(WRITE)
    public OpsResponse<CampaignDTO.Detail> update(@RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor,
                                                   @PathVariable long id, @RequestBody CampaignDTO.Draft d) {
        return OpsResponse.success(toDto(service.save(actor.id(), id, toDomain(d))));
    }

    /** 发布规则并开放报名。 */
    @PostMapping("/{id}/publish")
    @SaCheckPermission(WRITE)
    public OpsResponse<CampaignDTO.Detail> publish(@RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor,
                                                    @PathVariable long id) {
        return OpsResponse.success(toDto(service.changeStatus(actor.id(), id, Campaign.Status.PUBLISHED)));
    }

    /** 结束大促，由后台任务下架其已发布商品。 */
    @PostMapping("/{id}/end")
    @SaCheckPermission(WRITE)
    public OpsResponse<CampaignDTO.Detail> end(@RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor,
                                                @PathVariable long id) {
        return OpsResponse.success(toDto(service.changeStatus(actor.id(), id, Campaign.Status.ENDED)));
    }

    static CampaignDTO.Detail toDto(Campaign c) {
        return toDto(c, c.draft().mallIds());
    }

    static CampaignDTO.Detail toDto(Campaign c, List<String> malls) {
        Campaign.Draft d = c.draft();
        return new CampaignDTO.Detail(c.id(), d.name(), malls, d.registrationStart(), d.registrationEnd(),
                d.startTime(), d.endTime(), d.targetCount(), d.validMinutes(), d.rules(), c.status().name());
    }

    private static Campaign.Draft toDomain(CampaignDTO.Draft d) {
        return new Campaign.Draft(d.name(), d.mallIds(), d.registrationStart(), d.registrationEnd(),
                d.startTime(), d.endTime(), d.targetCount(), d.validMinutes(), d.rules());
    }
}
