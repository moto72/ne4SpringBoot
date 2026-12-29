package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.tmsps.ne4springboot.util.FileUtil;
import com.tmsps.ne4springboot.util.UploadUtil;

import jakarta.servlet.http.HttpServletRequest;

class UploadSecurityTest {

    @TempDir
    Path tempDir;

    @Test
    void moveFileRejectsTargetNameTraversal() throws Exception {
        Path source = tempDir.resolve("source.txt");
        Path uploadDirectory = tempDir.resolve("uploads");
        Files.writeString(source, "content");

        assertFalse(UploadUtil.moveFile(source.toString(), uploadDirectory.toString(), "../escaped.txt"));
        assertTrue(Files.exists(source));
        assertFalse(Files.exists(tempDir.resolve("escaped.txt")));
    }

    @Test
    void getTdCodeRejectsPathTraversalVideoIds() {
        redirectBasePathTo(tempDir);
        Timestamp now = Timestamp.valueOf(LocalDateTime.of(2026, 12, 29, 10, 0));

        assertThrows(IllegalArgumentException.class, () -> FileUtil.getTdCode(now, "../escape"));
        assertThrows(IllegalArgumentException.class, () -> FileUtil.getTdCode(now, "..\\escape"));
        assertThrows(IllegalArgumentException.class,
                () -> FileUtil.getTdCode(now, tempDir.resolve("evil").toAbsolutePath().toString()));
        assertThrows(IllegalArgumentException.class, () -> FileUtil.getTdCode(now, "/etc/passwd"));
        assertThrows(IllegalArgumentException.class, () -> FileUtil.getTdCode(now, "nested/dir"));
        assertThrows(IllegalArgumentException.class, () -> FileUtil.getTdCode(now, ".."));
        assertThrows(IllegalArgumentException.class, () -> FileUtil.getTdCode(now, " "));
    }

    @Test
    void getRealPathIsDeprecatedForEmbeddedContainers() throws Exception {
        Method method = UploadUtil.class.getMethod("getRealPath", HttpServletRequest.class);
        assertTrue(method.isAnnotationPresent(Deprecated.class));
    }

    @Test
    void uploadSuffixConfigurationIsFinalAndImmutable() throws Exception {
        for (String name : new String[] { "_MEDIA_IMG", "_MEDIA_VIDEO", "_MEDIA_TXT", "BASEPATH" }) {
            Field field = UploadUtil.class.getField(name);
            assertTrue(Modifier.isFinal(field.getModifiers()), name + " 应为 public static final");
        }
        Field imageField = UploadUtil.class.getField("_MEDIA_IMG");
        Object value = imageField.get(null);
        assertTrue(value instanceof java.util.Collection);
        java.util.Collection<?> suffixes = (java.util.Collection<?>) value;
        assertTrue(suffixes.contains(".jpg"));
        assertThrows(UnsupportedOperationException.class,
                () -> ((java.util.Collection<Object>) suffixes).add(".exe"));
    }

    @Test
    void deleteRecursivelyStaysInsideRoot() throws Exception {
        Path root = Files.createDirectories(tempDir.resolve("root"));
        Path target = Files.createDirectories(root.resolve("a/b"));
        Files.writeString(target.resolve("f.txt"), "x");
        Path outside = tempDir.resolve("outside.txt");
        Files.writeString(outside, "keep");
        Path sibling = Files.createDirectories(tempDir.resolve("root2"));
        Files.writeString(sibling.resolve("keep.txt"), "keep");

        assertFalse(FileUtil.deleteRecursively(root, root));
        assertFalse(FileUtil.deleteRecursively(root, root.resolve("..").resolve("outside.txt")));
        if (File.separatorChar == '\\') {
            assertFalse(FileUtil.deleteRecursively(root, root.resolve("..\\outside.txt")));
        }
        assertFalse(FileUtil.deleteRecursively(root, outside.toAbsolutePath()));
        assertFalse(FileUtil.deleteRecursively(root, sibling.resolve("keep.txt")));
        assertTrue(Files.exists(outside));
        assertTrue(Files.exists(sibling.resolve("keep.txt")));
        assertTrue(Files.exists(target));

        assertTrue(FileUtil.deleteRecursively(root, target));
        assertFalse(Files.exists(target));
        assertTrue(Files.exists(root));
    }

    @Test
    void isAllowedSuffixUsesWhitelist() {
        assertTrue(UploadUtil.isAllowedSuffix("photo.PNG", ".jpg", ".png"));
        assertTrue(UploadUtil.isAllowedSuffix("a.jpg", "jpg"));
        assertFalse(UploadUtil.isAllowedSuffix("shell.html", ".jpg", ".png"));
        assertFalse(UploadUtil.isAllowedSuffix("noext", ".jpg"));
        assertFalse(UploadUtil.isAllowedSuffix("a.png"));
        assertFalse(UploadUtil.isAllowedSuffix(null, ".png"));
        assertFalse(UploadUtil.isAllowedSuffix("a.png", (String[]) null));
    }

    @Test
    void delDirOnlyRemovesEmptyDirectory() throws Exception {
        Path empty = Files.createDirectories(tempDir.resolve("emptyDir"));
        assertTrue(FileUtil.DelDir(empty.toString()));
        assertFalse(Files.exists(empty));

        Path nonEmpty = Files.createDirectories(tempDir.resolve("nonEmpty"));
        Files.writeString(nonEmpty.resolve("f.txt"), "x");
        assertFalse(FileUtil.DelDir(nonEmpty.toString()));
        assertTrue(Files.exists(nonEmpty.resolve("f.txt")));
        assertTrue(FileUtil.deleteRecursively(tempDir, nonEmpty));
        assertFalse(Files.exists(nonEmpty));
    }

    /**
     * 旧版 BASEPATH 可写：把它重定向到临时目录避免写盘到磁盘根目录；
     * 新版 BASEPATH 为 final 且校验先于写盘，无需重定向。
     */
    private static void redirectBasePathTo(Path directory) {
        try {
            Field field = UploadUtil.class.getField("BASEPATH");
            field.set(null, directory.toAbsolutePath().toString());
        } catch (Exception ignored) {
            // 新版为 final，无需重定向
        }
    }
}
