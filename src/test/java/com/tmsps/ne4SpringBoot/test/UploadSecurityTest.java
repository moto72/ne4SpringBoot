package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import java.util.Collection;
import java.util.List;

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
    void uploadSuffixWhitelistsUseNewImmutableConstantsAndLegacyFieldsStayCompatible() throws Exception {
        // 旧字段保持 String 签名、取值与可变性，并标记弃用
        Field legacyImg = UploadUtil.class.getField("_MEDIA_IMG");
        assertEquals(String.class, legacyImg.getType());
        assertFalse(Modifier.isFinal(legacyImg.getModifiers()));
        assertTrue(legacyImg.isAnnotationPresent(Deprecated.class));
        assertEquals(".jpg,.jpeg,.png,.gif,.bmp", legacyImg.get(null));
        Field legacyVideo = UploadUtil.class.getField("_MEDIA_VIDEO");
        assertEquals(String.class, legacyVideo.getType());
        assertEquals(".flv,.avi,.mp4", legacyVideo.get(null));
        assertTrue(legacyVideo.isAnnotationPresent(Deprecated.class));
        Field legacyTxt = UploadUtil.class.getField("_MEDIA_TXT");
        assertEquals(String.class, legacyTxt.getType());
        assertEquals(".txt", legacyTxt.get(null));
        assertTrue(legacyTxt.isAnnotationPresent(Deprecated.class));
        Field basePath = UploadUtil.class.getField("BASEPATH");
        assertEquals(String.class, basePath.getType());
        assertFalse(Modifier.isFinal(basePath.getModifiers()));
        assertTrue(basePath.isAnnotationPresent(Deprecated.class));

        // 新常量 final 且不可变
        Field imgField = UploadUtil.class.getField("MEDIA_IMG_SUFFIXES");
        assertTrue(Modifier.isFinal(imgField.getModifiers()));
        Collection<?> imgSuffixes = (Collection<?>) imgField.get(null);
        assertTrue(imgSuffixes.contains(".jpg"));
        assertThrows(UnsupportedOperationException.class,
                () -> ((Collection<Object>) imgSuffixes).add(".exe"));
        assertEquals(List.of(".flv", ".avi", ".mp4"), UploadUtil.MEDIA_VIDEO_SUFFIXES);
        assertEquals(List.of(".txt"), UploadUtil.MEDIA_TXT_SUFFIXES);

        // 内部匹配使用新常量：外部改写旧字段不再影响分类
        legacyImg.set(null, ".html");
        try {
            assertEquals("image", UploadUtil.getSuffixType("photo.jpg"));
            assertEquals(".jpg", UploadUtil.checkSuffix("photo.jpg"));
        } finally {
            legacyImg.set(null, ".jpg,.jpeg,.png,.gif,.bmp");
        }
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
    @SuppressWarnings("deprecation")
    void legacySuffixFieldsDoNotAffectInternalClassificationOrPaths() {
        String originalImage = UploadUtil._MEDIA_IMG;
        String originalBasePath = UploadUtil.BASEPATH;
        try {
            UploadUtil._MEDIA_IMG = ".jpg,.webp";
            UploadUtil.BASEPATH = "/custom/root/";
            // 改写旧字段不影响内部常量驱动的分类结果
            assertEquals(Integer.valueOf(9), UploadUtil.MatchType(".webp"));
            assertEquals("other", UploadUtil.getSuffixType("a.webp"));
            assertEquals("image", UploadUtil.getSuffixType("a.jpg"));
            // BASEPATH 改写不影响 getUploadPath 的路径前缀
            String path = UploadUtil.getUploadPath("a.jpg", new java.util.Date(0));
            assertFalse(path.startsWith("/custom/root/"));
            // 需要自定义白名单时用 isAllowedSuffix，分类由业务自行判断
            assertTrue(UploadUtil.isAllowedSuffix("a.webp", ".jpg", ".webp"));
            assertFalse(UploadUtil.isAllowedSuffix("a.html", ".jpg", ".webp"));
        } finally {
            UploadUtil._MEDIA_IMG = originalImage;
            UploadUtil.BASEPATH = originalBasePath;
        }
    }

    @Test
    void unguardedRecursiveDeleteEntriesAreDeprecated() throws Exception {
        assertTrue(FileUtil.class.getMethod("DelAllFilesOnDir", String.class).isAnnotationPresent(Deprecated.class));
        assertTrue(FileUtil.class.getMethod("DleALLFiles", File.class).isAnnotationPresent(Deprecated.class));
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

}
