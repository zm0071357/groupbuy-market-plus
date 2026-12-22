package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.developer.dto.DeveloperMallDTO.*;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Access;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallInvitationEntity;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallVO.Member;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService.Page;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;

import java.util.function.Function;

/** 为开发者及运营 HTTP 入口转换商城协作领域视图。 */
final class DeveloperMallDtoAssembler {
    private DeveloperMallDtoAssembler() {
    }

    static AccessResponseDTO access(Access row) {
        return new AccessResponseDTO(row.mallId(), row.mallName(), row.owner(),
                row.permissions().stream().map(Enum::name).sorted().toList());
    }

    static MemberResponseDTO member(Member row) {
        return new MemberResponseDTO(Long.toString(row.accountId()), row.displayName(), row.owner(),
                row.permissions().stream().map(Enum::name).sorted().toList());
    }

    static InvitationResponseDTO invitation(DeveloperMallInvitationEntity row) {
        return new InvitationResponseDTO(Long.toString(row.id()), row.mallId(), row.mallName(), row.email(),
                row.permissions().stream().map(Enum::name).sorted().toList(), row.expiresAt().toString(), row.status().name());
    }

    static TransferResponseDTO transfer(DeveloperMallTransferEntity row) {
        return new TransferResponseDTO(Long.toString(row.id()), row.mallId(), row.mallName(), row.type().name(),
                row.status().name(), Long.toString(row.fromAccountId()), Long.toString(row.toAccountId()), row.evidence(),
                row.reviewNote(), row.createdAt().toString());
    }

    static <T, R> PageResponseDTO<R> page(Page<T> result, Function<T, R> mapping) {
        return new PageResponseDTO<>(result.items().stream().map(mapping).toList(),
                result.nextAfter() == null ? null : result.nextAfter().toString());
    }

    static <T> ResponseEntity<Response<T>> response(T data) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(data));
    }
}
