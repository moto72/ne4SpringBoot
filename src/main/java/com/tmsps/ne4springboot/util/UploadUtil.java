package com.tmsps.ne4springboot.util;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import cn.hutool.core.util.IdUtil;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 上传文件命名与分类工具。
 */
public final class UploadUtil {
    private static final Logger log = LoggerFactory.getLogger(UploadUtil.class);

    /** 图片后缀白名单（不可变集合）。 */
    public static final List<String> MEDIA_IMG_SUFFIXES = List.of(".jpg", ".jpeg", ".png", ".gif", ".bmp");
    /** 视频后缀白名单（不可变集合）。 */
    public static final List<String> MEDIA_VIDEO_SUFFIXES = List.of(".flv", ".avi", ".mp4");
    /** 文本后缀白名单（不可变集合）。 */
    public static final List<String> MEDIA_TXT_SUFFIXES = List.of(".txt");

    /**
     * 图片后缀配置（历史字段）。
     *
     * @deprecated 保持原签名与取值仅为二进制兼容，内部已不再读取；白名单请使用不可变的
     *             {@link #MEDIA_IMG_SUFFIXES}。
     */
    @Deprecated(forRemoval = false, since = "4.2.0.1")
    public static String _MEDIA_IMG = ".jpg,.jpeg,.png,.gif,.bmp";

    /**
     * 视频后缀配置（历史字段）。
     *
     * @deprecated 保持原签名与取值仅为二进制兼容，内部已不再读取；白名单请使用不可变的
     *             {@link #MEDIA_VIDEO_SUFFIXES}。
     */
    @Deprecated(forRemoval = false, since = "4.2.0.1")
    public static String _MEDIA_VIDEO = ".flv,.avi,.mp4";

    /**
     * 文本后缀配置（历史字段）。
     *
     * @deprecated 保持原签名与取值仅为二进制兼容，内部已不再读取；白名单请使用不可变的
     *             {@link #MEDIA_TXT_SUFFIXES}。
     */
    @Deprecated(forRemoval = false, since = "4.2.0.1")
    public static String _MEDIA_TXT = ".txt";

    /**
     * 上传根路径前缀（历史字段）。
     *
     * @deprecated 保持非 final 原签名仅为二进制兼容，运行时可被外部修改；新代码请使用自己的上传根目录配置，
     *             删除操作请使用 {@code FileUtil.deleteRecursively(Path root, Path target)} 约束范围。
     */
    @Deprecated(forRemoval = false, since = "4.2.0.1")
    public static String BASEPATH = File.separator;

    /** 内部实际使用的上传根路径前缀（不读取已弃用的 {@link #BASEPATH}）。 */
    private static final String UPLOAD_BASE_PATH = File.separator;

    private UploadUtil() {
    }

    /**
     * 获取 Web 应用根目录的真实磁盘路径。
     *
     * @deprecated 嵌入式容器（如可执行 jar）中 {@code ServletContext#getRealPath("/")} 可能返回
     *             {@code null} 或不稳定，且把上传文件写入 Web 应用目录存在安全风险；
     *             请改用外部配置的上传根目录，并使用 {@code FileUtil.deleteRecursively(root, target)}
     *             约束删除范围。
     */
    @Deprecated(forRemoval = false, since = "4.2.0.1")
    public static String getRealPath(HttpServletRequest request) {
        return request.getServletContext().getRealPath("/");
    }

    public static String getUploadPath(String savePath) {
        return new StringBuilder(savePath)
                .append(TimeUtil.getCurrentTime("yyyy/MM/dd/"))
                .toString();
    }

    public static String getUploadPath(String fileName, Date date) {
        String suffix = checkSuffix(fileName);
        int type = MatchType(suffix);
        String timestamp = TimeUtil.getTiemModle(date, "yyyy/MM/dd");
        String folder = switch (type) {
            case 0 -> "pic/";
            case 1 -> "video/";
            case 2 -> "txt/";
            default -> "other/";
        };
        return new StringBuilder(UPLOAD_BASE_PATH).append(folder).append(timestamp).append('/').toString();
    }

    /**
     * 按后缀返回分类编码：0 图片、1 视频、2 文本、9 其他。
     * <p>
     * 读取不可变常量 {@code MEDIA_IMG_SUFFIXES}/{@code MEDIA_VIDEO_SUFFIXES}/{@code MEDIA_TXT_SUFFIXES}，
     * 不受已弃用的 {@code _MEDIA_*} 字段影响；需要自定义白名单请使用
     * {@link #isAllowedSuffix(String, String...)}。
     *
     * @param type 后缀（如 {@code ".jpg"}）或文件名后缀文本
     * @return 分类编码
     */
    public static Integer MatchType(String type) {
        if (type == null) {
            return 9;
        }
        String normalized = type.toLowerCase(Locale.ROOT);
        if (MEDIA_IMG_SUFFIXES.contains(normalized)) {
            return 0;
        }
        if (MEDIA_VIDEO_SUFFIXES.contains(normalized)) {
            return 1;
        }
        if (MEDIA_TXT_SUFFIXES.contains(normalized)) {
            return 2;
        }
        return 9;
    }

    /**
     * 判断文件名后缀是否在允许的白名单内（忽略大小写，白名单项可带或不带前导点）。
     *
     * @param fileName 原始文件名，仅按最后一个点提取后缀，不使用其路径部分
     * @param allowedSuffixes 允许的后缀白名单，如 {@code ".jpg", ".png"}；为空时不放行
     * @return 后缀在白名单内返回 true
     */
    public static boolean isAllowedSuffix(String fileName, String... allowedSuffixes) {
        if (fileName == null || fileName.isBlank() || allowedSuffixes == null || allowedSuffixes.length == 0) {
            return false;
        }
        String suffix = checkSuffix(fileName);
        for (String allowed : allowedSuffixes) {
            if (allowed == null) {
                continue;
            }
            String normalized = allowed.trim().toLowerCase(Locale.ROOT);
            if (normalized.isEmpty()) {
                continue;
            }
            if (!normalized.startsWith(".")) {
                normalized = "." + normalized;
            }
            if (suffix.equals(normalized)) {
                return true;
            }
        }
        return false;
    }

    protected static String reFileName() {
        return IdUtil.getSnowflakeNextIdStr();
    }

    public static String getNewFileName(String fileName) {
        return reFileName() + checkSuffix(fileName);
    }

    public static String checkSuffix(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return ".nosuffix";
        }
        int index = fileName.lastIndexOf('.');
        if (index < 0 || index == fileName.length() - 1) {
            return ".nosuffix";
        }
        return fileName.substring(index).toLowerCase(Locale.ROOT);
    }

    public static boolean moveFile(String sourceFile, String targetPath, String newFileName) {
        Path source = Path.of(sourceFile);
        if (!Files.isRegularFile(source) || newFileName == null || newFileName.isBlank()) {
            return false;
        }
        try {
            Path fileName = Path.of(newFileName);
            if (fileName.isAbsolute() || fileName.getNameCount() != 1) {
                return false;
            }
            Path targetDirectory = Files.createDirectories(Path.of(targetPath)).toAbsolutePath().normalize();
            Path target = targetDirectory.resolve(fileName).normalize();
            if (!target.getParent().equals(targetDirectory)) {
                return false;
            }
            Files.move(source, target);
            return true;
        } catch (IOException | RuntimeException e) {
            log.warn("移动文件失败: source={}, target={}", sourceFile, targetPath, e);
            return false;
        }
    }

    public static String getSuffixType(String fileName) {
        return switch (MatchType(checkSuffix(fileName))) {
            case 0 -> "image";
            case 1 -> "video";
            case 2 -> "txt";
            default -> "other";
        };
    }

}

