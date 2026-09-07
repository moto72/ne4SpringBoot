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

    public static boolean DelAllFilesOnDir(String dirPath) {
        try {
            deleteRecursively(Path.of(dirPath));
            return true;
        } catch (IOException | RuntimeException e) {
            log.warn("文件夹递归删除失败: {}", dirPath, e);
            return false;
        }
    }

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

    public static File getTdCode(Timestamp date, String videoId) {
        String fileName = videoId + ".png";
        Path directory = Path.of(UploadUtil.getUploadPath(fileName, date));
        Path file = directory.resolve(fileName);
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
