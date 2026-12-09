package groupbuy.merchant.types;

/** 商家端接口返回的业务错误和默认提示。 */
public enum MerchantError {
    INTERNAL_ERROR("E2000", "系统处理失败"),
    INVALID_PARAMETER("E2001", "请求参数不合法"),
    UNAUTHENTICATED("E2002", "登录凭证无效或会话已失效"),
    FORBIDDEN("E2003", "没有操作权限"),
    NOT_FOUND("E2004", "记录不存在"),
    CONFLICT("E2005", "记录状态冲突"),
    OPS_UNAVAILABLE("E2006", "暂时无法访问团一团运营服务"),
    OPS_WRITE_UNCERTAIN("E2007", "提交结果待确认，请使用原资料重试"),
    INVALID_VERIFICATION_CODE("E2010", "验证码无效或已过期，请检查后重试或重新获取"),
    ACCOUNT_EXISTS("E2011", "该邮箱已有账号，请直接登录"),
    ACCOUNT_CREATED("E2012", "账号已注册，请使用邮箱和密码登录"),
    INVALID_CREDENTIALS("E2013", "邮箱或密码错误"),
    AUTH_UNAVAILABLE("E2014", "认证服务暂时不可用，请稍后重试");

    private final String code;
    private final String message;

    MerchantError(String code, String message) {
        this.code = code;
        this.message = message;
    }

    /** 返回供前端识别的业务错误码。 */
    public String getCode() {
        return code;
    }

    /** 返回可展示给调用方的描述。 */
    public String getMessage() {
        return message;
    }
}
