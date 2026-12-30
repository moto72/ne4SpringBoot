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

import com.tmsps.ne4springboot.storage.LocalStorageService;
import com.tmsps.ne4springboot.storage.StorageService;

import cn.hutool.core.util.IdUtil;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 上传文件命名与分类工具。
 */
public final class UploadUtil {
    private static final Logger log = LoggerFactory.getLogger(UploadUtil.class);

    /** 图片后缀白名单（不可变集合，默认存储实现的默认值）。 */
    public static final List<String> MEDIA_IMG_SUFFIXES = LocalStorageService.DEFAULT_IMG_SUFFIXES;
    /** 视频后缀白名单（不可变集合，默认存储实现的默认值）。 */
    public static final List<String> MEDIA_VIDEO_SUFFIXES = LocalStorageService.DEFAULT_VIDEO_SUFFIXES;
    /** 文本后缀白名单（不可变集合，默认存储实现的默认值）。 */
    public static final List<String> MEDIA_TXT_SUFFIXES = LocalStorageService.DEFAULT_TXT_SUFFIXES;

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

    /** 未注入自定义实现时使用的默认本地存储（根路径 = File.separator，白名单为默认常量）。 */
    private static final StorageService DEFAULT_STORAGE = new LocalStorageService();
    private static volatile StorageService storageService;

    private UploadUtil() {
    }

    /**
     * 注入自定义上传存储实现（由自动配置或业务显式调用）；传 {@code null} 恢复默认本地实现。
     */
    public static void setStorageService(StorageService service) {
        storageService = service;
    }

    /**
     * 当前生效的上传存储实现：优先使用注入的 bean，未注入时回退默认本地实现（行为与历史一致）。
     */
    public static StorageService getStorageService() {
        StorageService service = storageService;
        return service != null ? service : DEFAULT_STORAGE;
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
        return getStorageService().getUploadPath(fileName, date);
    }

    /**
     * 按后缀返回分类编码：0 图片、1 视频、2 文本、9 其他。
     * <p>
     * 委托当前 {@link StorageService}（默认实现读取不可变常量
     * {@code MEDIA_IMG_SUFFIXES}/{@code MEDIA_VIDEO_SUFFIXES}/{@code MEDIA_TXT_SUFFIXES}），
     * 不受已弃用的 {@code _MEDIA_*} 字段影响；需要自定义白名单请使用
     * {@link #isAllowedSuffix(String, String...)}。
     *
     * @param type 后缀（如 {@code ".jpg"}）或文件名后缀文本
     * @return 分类编码
     */
    public static Integer MatchType(String type) {
        return getStorageService().matchType(type);
    }

    /**
     * 判断文件名后缀是否在允许的白名单内（忽略大小写，白名单项可带或不带前导点），
     * 委托当前 {@link StorageService} 实现。
     *
     * @param fileName 原始文件名，仅按最后一个点提取后缀，不使用其路径部分
     * @param allowedSuffixes 允许的后缀白名单，如 {@code ".jpg", ".png"}；为空时不放行
     * @return 后缀在白名单内返回 true
     */
    public static boolean isAllowedSuffix(String fileName, String... allowedSuffixes) {
        return getStorageService().isAllowedSuffix(fileName, allowedSuffixes);
    }

    /**
     * 校验文件内容魔数是否与扩展名匹配（委托当前 {@link StorageService}）。
     *
     * @param fileName 文件名（取扩展名）
     * @param content 文件内容
     * @return 是否通过校验
     */
    public static boolean isValidMagicNumber(String fileName, byte[] content) {
        return getStorageService().isValidMagicNumber(fileName, content);
    }

    /**
     * 校验上传内容（类型、魔数与单文件上限，委托当前 {@link StorageService}）。
     *
     * @param fileName 文件名
     * @param content 文件内容
     * @throws IllegalArgumentException 校验失败时抛出
     */
    public static void validateUpload(String fileName, byte[] content) {
        getStorageService().validateUpload(fileName, content);
    }

    /**
     * 校验上传内容（类型、魔数、单文件上限与总配额，委托当前 {@link StorageService}）。
     *
     * @param fileName 文件名
     * @param content 文件内容
     * @param usedTotalBytes 已使用总大小（字节）
     * @throws IllegalArgumentException 校验失败时抛出
     */
    public static void validateUpload(String fileName, byte[] content, long usedTotalBytes) {
        getStorageService().validateUpload(fileName, content, usedTotalBytes);
    }

    /**
     * 当前生效存储实现的上传根目录路径解析（防穿越，越界抛 {@link IllegalArgumentException}）。
     *
     * @param relativePath 相对路径
     * @return 规范化后的路径
     */
    public static Path resolveUploadPath(String relativePath) {
        return getStorageService().resolvePath(relativePath);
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

