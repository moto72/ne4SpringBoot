package com.tmsps.ne4springboot.util;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

import org.springframework.util.DigestUtils;

/**
 * MD5 摘要兼容工具。MD5 不应用于新密码存储或签名场景。
 */
public final class MD5Util {
    private static final String MD5_SALT = "NE_CORE";

    private MD5Util() {
    }

    public static String MD5(final String str, final String salt) {
        Objects.requireNonNull(str, "str must not be null");
        Objects.requireNonNull(salt, "salt must not be null");
        return DigestUtils.md5DigestAsHex(str.concat(salt).getBytes(StandardCharsets.UTF_8));
    }

    public static String MD5(final String str) {
        return MD5(str, MD5_SALT);
    }

    public static String MD5Normal(final String str) {
        Objects.requireNonNull(str, "str must not be null");
        return DigestUtils.md5DigestAsHex(str.getBytes(StandardCharsets.UTF_8));
    }
}
