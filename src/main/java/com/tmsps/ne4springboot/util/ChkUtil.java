package com.tmsps.ne4springboot.util;

import com.alibaba.fastjson2.JSONObject;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 各种null校验工具
 *
 * @author 冯晓东 398479251@qq.com
 */
public class ChkUtil {

    public static boolean isNull(Integer num) {
        if (num == null || num == 0) {
            return true;
        } else {
            return false;
        }
    }// #isNull

    public static boolean isNull(CharSequence str) {
        if (str == null || "".equals(str.toString().trim())) {
            return true;
        } else {
            return false;
        }
    }// #isNull

    public static boolean isNull(Map<?, ?> map) {
        if (map == null || map.isEmpty()) {
            return true;
        } else {
            return false;
        }
    }// #isNull

    public static boolean isNull(JSONObject json) {
        if (json == null || json.size() == 0) {
            return true;
        }
        Set<String> keys = json.keySet();
        for (String key : keys) {
            Object val = json.get(key);
            if (val == null) {
                continue;
            }
            if ("".equals(val + "")) {
                continue;
            }
            return false;
        }

        return true;
    }// #isNull

    /**
     * 判断对象是否为空 修正之前 object 如果为空字符串情况
     *
     * @param obj
     * @return
     */
    public static boolean isNull(Object obj) {
        return Objects.isNull(obj) ? true : isNull(obj.toString());
    }// #isNull

    public static boolean isNull(Object... strs) {
        if (strs == null || strs.length == 0) {
            return true;
        } else {
            return false;
        }
    }// #isNull

    public static boolean isNull(String... strs) {
        if (strs == null || strs.length == 0) {
            return true;
        } else {
            return false;
        }
    }// #isNull

    public static boolean isNull(String str) {
        if (str == null || "".equals(str.toString())) {
            return true;
        } else {
            return false;
        }
    }

    public static boolean isNull(List<?> list) {
        if (list == null || list.size() == 0) {
            return true;
        } else {
            return false;
        }
    }// #isNull

    public static boolean isNotNull(List<?> list) {
        return !isNull(list);
    }// #isNotNull

    public static boolean isNotNull(Object str) {
        return !isNull(str);
    }// #isNotNull

    public static boolean isNotNull(Object... str) {
        return !isNull(str);
    }// #isNotNull

    public static boolean isNotNull(Integer num) {
        return !isNull(num);
    }// #isNotNull

    public static boolean isNotNull(Map<?, ?> map) {
        return !isNull(map);
    }// #isNotNull

    public static boolean isNotNull(JSONObject json) {
        return !isNull(json);
    }// #isNotNull

    public static boolean isNotNull(String str) {
        return !isNull(str);
    }

    public static boolean listIsNull(List<?> list) {
        return ChkUtil.isNull(list) || list.isEmpty();
    }// #判断集合为空

    public static boolean listIsNotNull(List<?> list) {
        return !listIsNull(list);
    }

    /**
     * 验证密码
     */
    public static boolean isPassword(String arg) {
        if (isNull(arg)) {
            return false;
        }
        return arg.matches("\\w{6,16}");
    }

    /** 默认手机号前缀白名单：1[3-9] 开头（含 166、199 等号段）。 */
    private static final Set<String> DEFAULT_MOBILE_PREFIXES = Set.of("13", "14", "15", "16", "17", "18", "19");
    private static volatile Set<String> mobilePrefixes = DEFAULT_MOBILE_PREFIXES;

    /**
     * 配置手机号前缀白名单（如 "13"、"166"）；入参为空或没有合法前缀时恢复默认 13~19 号段。
     * 前缀须以 1 开头且为 2~3 位数字。
     */
    public static void setMobilePrefixes(String... prefixes) {
        if (prefixes == null || prefixes.length == 0) {
            mobilePrefixes = DEFAULT_MOBILE_PREFIXES;
            return;
        }
        Set<String> configured = new java.util.HashSet<>();
        for (String prefix : prefixes) {
            if (prefix == null) {
                continue;
            }
            String normalized = prefix.trim();
            if (normalized.matches("1\\d{1,2}")) {
                configured.add(normalized);
            }
        }
        mobilePrefixes = configured.isEmpty() ? DEFAULT_MOBILE_PREFIXES : Set.copyOf(configured);
    }

    /**
     * 验证手机号码：11 位数字且以 1 开头，前缀命中可配置白名单（默认 13~19 号段）。
     */
    public static boolean isMobile(String arg) {
        if (isNull(arg) || !arg.matches("1\\d{10}")) {
            return false;
        }
        Set<String> prefixes = mobilePrefixes;
        return prefixes.contains(arg.substring(0, 2)) || prefixes.contains(arg.substring(0, 3));
    }

    public static boolean isIngteger(String arg) {
        if (isNull(arg)) {
            return false;
        }
        return arg.matches("-{0,1}\\d+");
    }

    public static Integer getInteger(String arg) {
        return getInteger(arg, 0);
    }

    /**
     * 解析整数字符串；格式非法或超出 int 范围时返回默认值，不抛出异常。
     */
    public static Integer getInteger(String arg, Integer defaultVal) {
        if (!isIngteger(arg)) {
            return defaultVal;
        }
        try {
            return Integer.parseInt(arg);
        } catch (NumberFormatException e) {
            return defaultVal;
        }
    }

    public static BigDecimal getBd(BigDecimal bd) {
        return bd == null ? BigDecimal.ZERO : bd;
    }// #getBd

    /**
     * 如果为空，返回默认值
     */
    public static <T extends CharSequence> T defaultIfNull(final T str, final T defaultVal) {
        return isNull(str) ? defaultVal : str;
    }

    public static String getMap(Map<String, Object> map, String key, String defaultValue) {
        if (ChkUtil.isNull(map)) {
            return defaultValue;
        }
        Object val = map.get(key);
        return ChkUtil.isNotNull(val) ? val.toString() : defaultValue;
    }

    public static String getMapStr(Map<String, String> map, String key, String defaultValue) {
        if (ChkUtil.isNull(map)) {
            return defaultValue;
        }
        Object val = map.get(key);
        return ChkUtil.isNotNull(val) ? val.toString() : defaultValue;
    }

    public static boolean in(int val, int... strs) {
        for (int str : strs) {
            if (val == str) {
                return true;
            }
        }
        return false;
    }

    public static boolean in(String val, String... strs) {
        if (strs == null) {
            return false;
        }
        for (String str : strs) {
            if (Objects.equals(val, str)) {
                return true;
            }
        }
        return false;
    }
}
