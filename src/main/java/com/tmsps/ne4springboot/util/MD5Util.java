package com.tmsps.ne4springboot.util;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

import org.springframework.util.DigestUtils;

/**
 * MD5 摘要兼容工具。
 * <p>
 * 仅保留给历史数据比对使用；MD5 已不适合作为安全摘要，禁止用于新密码存储与签名场景。
 *
 * @deprecated 请勿用于新口令或签名设计；存量比对场景继续使用本类，新代码应迁移到带盐的强哈希方案。
 */
@Deprecated(forRemoval = false, since = "4.2.0.1")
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
