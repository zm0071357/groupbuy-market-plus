package groupbuy.market.plus.api;

import groupbuy.market.plus.api.dto.ShopOnboardingDTO.ApplicationResponseDTO;
import groupbuy.market.plus.api.dto.ShopOnboardingDTO.ResubmitRequestDTO;
import groupbuy.market.plus.api.dto.ShopOnboardingDTO.SubmitRequestDTO;
import groupbuy.market.plus.api.response.Response;

/** 商城服务端代旗下商铺提交入驻的开放接口。 */
public interface ShopOnboardingApi {

    /** 提交商铺入驻申请。 */
    Response<ApplicationResponseDTO> submit(String mallId, String submissionKey, SubmitRequestDTO request);

    /** 查询当前商城的申请。 */
    Response<ApplicationResponseDTO> detail(String mallId, long applicationId);

    /** 沿用原申请编号补交。 */
    Response<ApplicationResponseDTO> resubmit(String mallId, long applicationId, ResubmitRequestDTO request);
}
