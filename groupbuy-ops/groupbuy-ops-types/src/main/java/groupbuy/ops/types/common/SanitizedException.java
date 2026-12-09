package groupbuy.ops.types.common;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** 为日志保留异常类型、堆栈和原因链，移除可能携带凭据或请求值的消息。 */
public final class SanitizedException {
    private static final int MAX_LOGGED_FAILURES = 32;

    private SanitizedException() {
    }

    /** 构建脱敏副本，原异常由调用方按既有规则继续处理。 */
    public static Throwable forLogging(Throwable failure) {
        return sanitizedFailure(failure, Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    private static Throwable sanitizedFailure(Throwable failure, Set<Throwable> seen) {
        if (failure == null || seen.size() >= MAX_LOGGED_FAILURES || !seen.add(failure)) {
            return null;
        }
        // 异常消息可能包含密码、令牌或 SQL 参数，仅复制类型和堆栈。
        Throwable sanitized = new Throwable(failure.getClass().getName());
        sanitized.setStackTrace(failure.getStackTrace());
        sanitized.initCause(sanitizedFailure(failure.getCause(), seen));
        for (Throwable suppressed : failure.getSuppressed()) {
            if (seen.size() >= MAX_LOGGED_FAILURES) {
                break;
            }
            Throwable sanitizedSuppressed = sanitizedFailure(suppressed, seen);
            if (sanitizedSuppressed != null) {
                sanitized.addSuppressed(sanitizedSuppressed);
            }
        }
        return sanitized;
    }
}
