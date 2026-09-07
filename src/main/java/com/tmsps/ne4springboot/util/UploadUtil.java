package com.tmsps.ne4springboot.util;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Date;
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

    public static String _MEDIA_IMG = ".jpg,.jpeg,.png,.gif,.bmp";
    public static String _MEDIA_VIDEO = ".flv,.avi,.mp4";
    public static String _MEDIA_TXT = ".txt";
    public static String BASEPATH = File.separator;

    private UploadUtil() {
    }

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
        return new StringBuilder(BASEPATH).append(folder).append(timestamp).append('/').toString();
    }

    public static Integer MatchType(String type) {
        if (type == null) {
            return 9;
        }
        String normalized = type.toLowerCase(Locale.ROOT);
        if (containsSuffix(_MEDIA_IMG, normalized)) {
            return 0;
        }
        if (containsSuffix(_MEDIA_VIDEO, normalized)) {
            return 1;
        }
        if (containsSuffix(_MEDIA_TXT, normalized)) {
            return 2;
        }
        return 9;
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

    private static boolean containsSuffix(String configuredSuffixes, String suffix) {
        return Arrays.stream(configuredSuffixes.split(","))
                .map(String::trim)
                .anyMatch(suffix::equals);
    }
}
