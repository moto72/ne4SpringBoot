package com.tmsps.ne4springboot.util;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.Timestamp;
import java.util.Comparator;
import java.util.stream.Stream;

import lombok.extern.slf4j.Slf4j;

/**
 * 文件兼容工具。保留历史方法名，新实现统一使用 NIO 和 UTF-8。
 */
@Slf4j
public class FileUtil {

    public static boolean createDirs(String dirPath) {
        try {
            Files.createDirectories(Path.of(dirPath));
            return true;
        } catch (IOException | RuntimeException e) {
            log.warn("文件夹创建失败: {}", dirPath, e);
            return false;
        }
    }

    /**
     * 删除目录（仅能删除空目录或文件）。
     * <p>
     * 内部使用 {@link Files#deleteIfExists(Path)}，目录非空时删除失败并返回 {@code false}；
     * 需要递归删除目录树时，请使用 {@link #deleteRecursively(Path, Path)} 并传入受控的根目录。
     *
     * @param dirPath 目录路径
     * @return 删除成功或目标本就不存在时返回 true
     */
    public static boolean DelDir(String dirPath) {
        try {
            return Files.deleteIfExists(Path.of(dirPath)) || !Files.exists(Path.of(dirPath));
        } catch (IOException | RuntimeException e) {
            log.warn("文件夹删除失败: {}", dirPath, e);
            return false;
        }
    }

    public static boolean CreateFile(String filePath) {
        Path path = Path.of(filePath);
        if (Files.exists(path)) {
            return true;
        }
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.createFile(path);
            return true;
        } catch (IOException | RuntimeException e) {
            log.warn("文件创建失败: {}", filePath, e);
            return false;
        }
    }

    public static void WriteFile(String filePath, String txtValue) {
        Path path = Path.of(filePath);
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(path, txtValue, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException | RuntimeException e) {
            log.warn("文件写入失败: {}", filePath, e);
        }
    }

    public static void WriteAddFile(String filePath, String txtValue) {
        Path path = Path.of(filePath);
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(path, txtValue + System.lineSeparator(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException | RuntimeException e) {
            log.warn("文件追加失败: {}", filePath, e);
        }
    }

    /**
     * 读取文件全部内容（UTF-8），保留原始换行符；读取失败返回空字符串。
     *
     * @param filePath 文件路径
     * @return 文件内容（含换行符）
     */
    public static String readString(String filePath) {
        try {
            return Files.readString(Path.of(filePath), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            log.warn("文件读取失败: {}", filePath, e);
            return "";
        }
    }

    /**
     * 读取文件并按行拼接内容（丢弃所有换行符）。
     *
     * @deprecated 会丢弃换行符，请使用保留换行的 {@link #readString(String)}；
     *             本方法保持原有拼接语义以兼容旧调用。
     */
    @Deprecated(forRemoval = false, since = "4.2.0.1")
    public static String FileToString(String filePath) {
        try {
            return Files.readString(Path.of(filePath), StandardCharsets.UTF_8)
                    .lines()
                    .reduce("", String::concat);
        } catch (IOException | RuntimeException e) {
            log.warn("文件读取失败: {}", filePath, e);
            return "";
        }
    }

    public static boolean DelFile(String filePath) {
        try {
            return Files.deleteIfExists(Path.of(filePath)) || !Files.exists(Path.of(filePath));
        } catch (IOException | RuntimeException e) {
            log.warn("文件删除失败: {}", filePath, e);
            return false;
        }
    }

    /**
     * 递归删除指定目录及其全部内容（无根目录约束）。
     *
     * @param dirPath 目录路径
     * @return 删除成功返回 true
     * @deprecated 本方法没有受控根目录约束，传入来自请求参数或外部拼接的路径可能导致越权删除；
     *             请改用 {@link #deleteRecursively(Path, Path)} 并传入受控的 {@code root} 与待删除的 {@code target}。
     */
    @Deprecated(forRemoval = false, since = "4.2.0.1")
    public static boolean DelAllFilesOnDir(String dirPath) {
        try {
            deleteRecursively(Path.of(dirPath));
            return true;
        } catch (IOException | RuntimeException e) {
            log.warn("文件夹递归删除失败: {}", dirPath, e);
            return false;
        }
    }

    /**
     * 递归删除指定文件或目录（无根目录约束）。
     *
     * @param file 待删除目标
     * @deprecated 本方法没有受控根目录约束，传入来自请求参数或外部拼接的路径可能导致越权删除；
     *             请改用 {@link #deleteRecursively(Path, Path)} 并传入受控的 {@code root} 与待删除的 {@code target}。
     */
    @Deprecated(forRemoval = false, since = "4.2.0.1")
    public void DleALLFiles(File file) {
        try {
            deleteRecursively(file.toPath());
        } catch (IOException | RuntimeException e) {
            log.warn("文件递归删除失败: {}", file, e);
        }
    }

    public static long GetFileSize(String filePath) {
        try {
            return Files.size(Path.of(filePath));
        } catch (IOException | RuntimeException e) {
            return 0L;
        }
    }

    public static String GetFileNameNotSuffix(String fname) {
        if (ChkUtil.isNull(fname)) {
            return "";
        }
        int index = fname.lastIndexOf('.');
        return index <= 0 ? fname : fname.substring(0, index);
    }

    /**
     * 创建或复用二维码图片文件（{@code <videoId>.png}）。
     * <p>
     * {@code videoId} 必须是单段文件名称（不含路径分隔符、不是 {@code .}/{@code ..}），
     * 且解析后的文件父目录必须等于目标目录，否则抛 {@link IllegalArgumentException}。
     *
     * @param date 日期，用于生成按日分类的目录
     * @param videoId 视频标识，必须为单段名称
     * @return 二维码文件
     * @throws IllegalArgumentException videoId 非法或解析后越出目标目录时抛出
     */
    public static File getTdCode(Timestamp date, String videoId) {
        if (videoId == null || videoId.isBlank() || ".".equals(videoId) || "..".equals(videoId)
                || videoId.indexOf('/') >= 0 || videoId.indexOf('\\') >= 0) {
            throw new IllegalArgumentException("videoId 必须为单段文件名称");
        }
        String fileName = videoId + ".png";
        Path segment;
        try {
            segment = Path.of(fileName);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("videoId 必须为单段文件名称");
        }
        if (segment.isAbsolute() || segment.getNameCount() != 1
                || !segment.getFileName().toString().equals(fileName)) {
            throw new IllegalArgumentException("videoId 必须为单段文件名称");
        }
        Path directory = Path.of(UploadUtil.getUploadPath(fileName, date)).toAbsolutePath().normalize();
        Path file = directory.resolve(segment).normalize();
        if (file.getParent() == null || !file.getParent().equals(directory)) {
            throw new IllegalArgumentException("videoId 解析后不在目标目录内");
        }
        try {
            Files.createDirectories(directory);
            if (Files.notExists(file)) {
                Files.createFile(file);
            }
        } catch (IOException | RuntimeException e) {
            log.warn("二维码文件创建失败: {}", file, e);
        }
        return file.toFile();
    }

    /**
     * 在受控根目录内递归删除目标路径。
     * <p>
     * {@code target} 规范化后必须严格位于 {@code root} 之内（不能等于 root 本身，也不能是 root 外的兄弟路径），
     * 否则不删除任何内容并返回 {@code false}。
     *
     * @param root 受控根目录
     * @param target 待删除目标
     * @return 删除成功返回 true；目标越界或删除失败返回 false
     */
    public static boolean deleteRecursively(Path root, Path target) {
        if (root == null || target == null) {
            return false;
        }
        try {
            Path normalizedRoot = root.toAbsolutePath().normalize();
            Path normalizedTarget = target.toAbsolutePath().normalize();
            if (normalizedTarget.equals(normalizedRoot) || !normalizedTarget.startsWith(normalizedRoot)) {
                log.warn("递归删除被拒绝：目标不在受控根目录内");
                return false;
            }
            deleteRecursively(normalizedTarget);
            return true;
        } catch (IOException | RuntimeException e) {
            log.warn("文件夹递归删除失败", e);
            return false;
        }
    }

    public static void close(OutputStream outputStream) {
        closeResource(outputStream);
    }

    public static void close(InputStream inputStream) {
        closeResource(inputStream);
    }

    private static void closeResource(AutoCloseable resource) {
        if (resource != null) {
            try {
                resource.close();
            } catch (Exception e) {
                log.debug("关闭资源失败", e);
            }
        }
    }

    private static void deleteRecursively(Path path) throws IOException {
        if (Files.notExists(path)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(path)) {
            for (Path item : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(item);
            }
        }
    }
}
