package groupbuy.sdk.server.security;

import java.util.List;

/** 从当前绑定商城的安全配置取得一到两把 Base64 密钥，支持滚动轮换。 */
@FunctionalInterface
public interface WebhookKeyProvider {
    List<String> verificationKeys();
}
