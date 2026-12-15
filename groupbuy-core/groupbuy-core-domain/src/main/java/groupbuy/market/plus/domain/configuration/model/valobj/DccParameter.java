package groupbuy.market.plus.domain.configuration.model.valobj;

import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.regex.Pattern;

/** 运营可管理的全局拼团参数及其合法值。 */
public enum DccParameter {
    DOWNGRADE_SWITCH("downgradeSwitch", "0"),
    CUT_RANGE("cutRange", "100"),
    SC_BLACK("scBlack", "s02,c02"),
    PAYMENT_REPORT_WINDOW("paymentReportWindowSeconds", "300"),
    ;

    private static final Pattern PERCENT = Pattern.compile("[0-9]{1,3}");
    private static final Pattern SOURCE_OR_CHANNEL = Pattern.compile("[A-Za-z0-9_-]{1,32}");
    private static final int MAX_BLACKLIST_LENGTH = 1024;

    private final String key;
    private final String defaultValue;

    DccParameter(String key, String defaultValue) {
        this.key = key;
        this.defaultValue = defaultValue;
    }

    /** 返回兼容既有 Redis Key 的管理标识。 */
    public String key() {
        return key;
    }

    /** 返回未设置时采用的参数值。 */
    public String defaultValue() {
        return defaultValue;
    }

    /** 按白名单精确匹配参数。 */
    public static DccParameter forKey(String key) {
        return Arrays.stream(values())
                .filter(parameter -> parameter.key.equals(key))
                .findFirst()
                .orElseThrow(DccParameter::invalidParameter);
    }

    /** 校验并返回写入 Redis 的参数值，空黑名单表示清除限制。 */
    public String normalize(String value) {
        if (value == null) {
            throw invalidParameter();
        }
        return switch (this) {
            case DOWNGRADE_SWITCH -> {
                if (!"0".equals(value) && !"1".equals(value)) {
                    throw invalidParameter();
                }
                yield value;
            }
            case CUT_RANGE -> {
                if (!PERCENT.matcher(value).matches() || Integer.parseInt(value) > 100) {
                    throw invalidParameter();
                }
                yield Integer.toString(Integer.parseInt(value));
            }
            case SC_BLACK -> normalizeBlacklist(value);
            case PAYMENT_REPORT_WINDOW -> {
                if (!value.matches("[0-9]{1,4}")) {
                    throw invalidParameter();
                }
                int seconds = Integer.parseInt(value);
                if (seconds < 1 || seconds > 3600) {
                    throw invalidParameter();
                }
                yield Integer.toString(seconds);
            }
        };
    }

    private static String normalizeBlacklist(String value) {
        if (value.length() > MAX_BLACKLIST_LENGTH) {
            throw invalidParameter();
        }
        if (value.isBlank()) {
            return "";
        }

        // 逐项去除首尾空白并保留大小写及原有顺序。
        LinkedHashSet<String> entries = new LinkedHashSet<>();
        for (String entry : value.split(",", -1)) {
            String code = entry.strip();
            if (!SOURCE_OR_CHANNEL.matcher(code).matches()) {
                throw invalidParameter();
            }
            entries.add(code);
        }
        return String.join(",", entries);
    }

    private static AppException invalidParameter() {
        ResponseCodeEnum code = ResponseCodeEnum.ILLEGAL_PARAMETER;
        return new AppException(code.getCode(), code.getInfo());
    }
}
