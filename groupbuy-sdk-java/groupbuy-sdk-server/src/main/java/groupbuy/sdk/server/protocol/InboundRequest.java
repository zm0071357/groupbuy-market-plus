package groupbuy.sdk.server.protocol;

import java.util.*;
import lombok.Getter;

/** 原始请求，保留重复头以便拒绝含糊的认证输入。 */
@Getter
public final class InboundRequest {
    private final String method, path, userId;
    private final Map<String,List<String>> headers;
    private final byte[] body;
    public InboundRequest(String method, String path, Map<String,List<String>> headers, String userId, byte[] body) {
        this.method = method;
        this.path = path;
        this.userId = userId;
        this.body = body.clone();
        Map<String,List<String>> copy = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        headers.forEach((k,v) -> copy.computeIfAbsent(k, ignore -> new ArrayList<>()).addAll(v));
        copy.replaceAll((k,v) -> Collections.unmodifiableList(v));
        this.headers = Collections.unmodifiableMap(copy);
    }
    public byte[] getBody() { return body.clone(); }
    public int size() { return body.length; }

    /** 认证头必须唯一。 */
    public String single(String name) {
        List<String> values = headers.get(name);
        return values == null || values.size() != 1 ? null : values.get(0);
    }
}
