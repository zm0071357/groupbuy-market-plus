package groupbuy.merchant.cases.onboarding;

import groupbuy.merchant.domain.onboarding.adapter.port.OpsOnboardingPort;
import groupbuy.merchant.domain.onboarding.adapter.repository.SubmissionKeyRepository;
import groupbuy.merchant.domain.onboarding.model.valobj.ApplicationDetailsVO;
import groupbuy.merchant.domain.onboarding.model.valobj.ApplicationProgressVO;
import groupbuy.merchant.types.MerchantError;
import groupbuy.merchant.types.MerchantException;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.UUID;

/** 编排商家平台的商城入驻申请和本人查询。 */
@Service
public class MerchantOnboardingCase {

    @Resource
    private SubmissionKeyRepository keys;
    @Resource
    private OpsOnboardingPort ops;

    /** 确认资料合法，保存提交幂等键后发起运营请求。 */
    public ApplicationProgressVO submit(long applicantId, String submissionId, ApplicationDetailsVO details) {
        ApplicationDetailsVO validDetails = validateDetails(details);
        String key = keys.getOrCreate(applicantId, submissionUuid(submissionId));
        return ops.submit(applicantId, key, validDetails);
    }

    /** 按申请编号升序查询从指定游标之后的本人申请。 */
    public List<ApplicationProgressVO> list(long applicantId, long afterId, int limit) {
        if (afterId < 0 || limit < 1 || limit > 100) {
            throw invalid("分页参数不正确");
        }
        return ops.list(applicantId, afterId, limit);
    }

    /** 查看本人申请的进度。 */
    public ApplicationProgressVO detail(long applicantId, long id) {
        return ops.detail(applicantId, applicationId(id));
    }

    /** 通过原编号补交整份资料。 */
    public ApplicationProgressVO resubmit(long applicantId, long id, Long version, ApplicationDetailsVO details) {
        return ops.resubmit(applicantId, applicationId(id), requireVersion(version), validateDetails(details));
    }

    /** 校验 HTTPS 地址后更新本人申请的回调地址。 */
    public ApplicationProgressVO updateCallback(long applicantId, long id, Long version, String callbackUrl) {
        return ops.updateCallback(applicantId, applicationId(id), requireVersion(version), validateCallback(callbackUrl));
    }

    private ApplicationDetailsVO validateDetails(ApplicationDetailsVO details) {
        return new ApplicationDetailsVO(required(details.name(), 100, "商城名称"),
                validateCallback(details.callbackUrl()), required(details.contactName(), 100, "联系人"),
                required(details.contactInfo(), 200, "联系方式"));
    }

    private String validateCallback(String value) {
        String callbackUrl = required(value, 2048, "回调地址");
        try {
            URI uri = new URI(callbackUrl);
            if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && uri.getRawUserInfo() == null && uri.getRawQuery() == null && uri.getRawFragment() == null
                    && (uri.getPort() == -1 || uri.getPort() >= 1 && uri.getPort() <= 65535)) {
                return callbackUrl;
            }
        } catch (URISyntaxException ignored) {
            // 只返回对外统一的地址错误。
        }
        throw invalid("回调地址必须是有效的 HTTPS 地址，且不含账号信息、查询参数或片段");
    }

    private String required(String value, int max, String field) {
        if (value == null || value.isBlank() || value.strip().length() > max) {
            throw invalid(field + "不能为空且长度不能超过 " + max);
        }
        return value.strip();
    }

    private long applicationId(long id) {
        if (id <= 0) {
            throw invalid("申请编号不正确");
        }
        return id;
    }

    private long requireVersion(Long version) {
        if (version == null || version < 0) {
            throw invalid("缺少有效的申请资料版本");
        }
        return version;
    }

    private UUID submissionUuid(String id) {
        try {
            if (id != null && id.length() == 36) {
                UUID uuid = UUID.fromString(id);
                if (uuid.toString().equalsIgnoreCase(id)) {
                    return uuid;
                }
            }
        } catch (IllegalArgumentException ignored) {
            // 请求标识由页面产生，非法格式不得写入数据库。
        }
        throw invalid("提交标识不正确");
    }

    private MerchantException invalid(String message) {
        return new MerchantException(MerchantError.INVALID_PARAMETER, message);
    }
}
