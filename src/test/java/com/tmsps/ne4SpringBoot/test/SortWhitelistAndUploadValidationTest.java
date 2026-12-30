package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import com.tmsps.ne4springboot.config.Ne4AutoConfiguration;
import com.tmsps.ne4springboot.config.Ne4UploadProperties;
import com.tmsps.ne4springboot.orm.SortWhitelist;
import com.tmsps.ne4springboot.storage.LocalStorageService;
import com.tmsps.ne4springboot.storage.StorageService;
import com.tmsps.ne4springboot.util.UploadUtil;

/**
 * WP-3.9 测试：SortWhitelist、上传魔数校验、大小配额、根目录防穿越与 ne4.upload 配置绑定。
 */
class SortWhitelistAndUploadValidationTest {

    @TempDir
    Path tempDir;

    @AfterEach
    void reset() {
        UploadUtil.setStorageService(null);
    }

    @Test
    void sortWhitelistResolvesKnownColumnsAndRejectsInjection() {
        SortWhitelist whitelist = SortWhitelist.of(Map.of("createdAt", "created_at", "id", "id"));
        assertEquals("created_at desc", whitelist.resolve("createdAt DESC"));
        assertEquals("id asc", whitelist.resolve("id"));
        assertEquals("order by created_at asc, id desc",
                whitelist.toOrderBy(List.of("createdAt", "id desc")));
        assertTrue(whitelist.isAllowed("id desc"));
        assertFalse(whitelist.isAllowed("unknown"));
        assertFalse(whitelist.isAllowed("id sideways"));
        assertTrue(whitelist.tryResolve("id").isPresent());
        assertTrue(whitelist.tryResolve("id; drop table t").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> whitelist.resolve("id; drop table t"));
        assertThrows(IllegalArgumentException.class, () -> whitelist.resolve("unknown"));
        assertThrows(IllegalArgumentException.class, () -> SortWhitelist.of("id;drop"));
        assertThrows(IllegalArgumentException.class, () -> SortWhitelist.of());
    }

    @Test
    void magicNumberValidationCoversImagesVideosAndText() {
        LocalStorageService storage = new LocalStorageService();
        assertTrue(storage.isValidMagicNumber("a.jpg", bytes(0xFF, 0xD8, 0xFF, 0xE0)));
        assertTrue(storage.isValidMagicNumber("a.PNG", bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)));
        assertTrue(storage.isValidMagicNumber("a.gif", "GIF89a".getBytes(StandardCharsets.US_ASCII)));
        assertTrue(storage.isValidMagicNumber("a.bmp", "BM....".getBytes(StandardCharsets.US_ASCII)));
        LocalStorageService webpStorage = new LocalStorageService(null, List.of(".webp"), null, null);
        assertTrue(webpStorage.isValidMagicNumber("a.webp", "RIFF1234WEBP".getBytes(StandardCharsets.US_ASCII)));
        assertTrue(storage.isValidMagicNumber("a.flv", "FLV....".getBytes(StandardCharsets.US_ASCII)));
        assertTrue(storage.isValidMagicNumber("a.avi", "RIFF1234AVI ".getBytes(StandardCharsets.US_ASCII)));
        assertTrue(storage.isValidMagicNumber("a.mp4", "0000ftyp".getBytes(StandardCharsets.US_ASCII)));
        assertTrue(storage.isValidMagicNumber("a.txt", "hello".getBytes(StandardCharsets.UTF_8)));

        assertFalse(storage.isValidMagicNumber("a.jpg", "<html>".getBytes(StandardCharsets.US_ASCII)));
        assertFalse(storage.isValidMagicNumber("a.png", bytes(0xFF, 0xD8, 0xFF)));
        assertFalse(storage.isValidMagicNumber("a.txt", bytes(0x41, 0x00, 0x42)));
        assertFalse(storage.isValidMagicNumber("a.exe", "MZ".getBytes(StandardCharsets.US_ASCII)));
        assertFalse(storage.isValidMagicNumber("a.jpg", null));
        assertFalse(storage.isValidMagicNumber(null, bytes(0xFF, 0xD8, 0xFF)));
    }

    @Test
    void sizeQuotaAndValidationAreEnforced() {
        Ne4UploadProperties properties = new Ne4UploadProperties();
        properties.setMaxFileSize(4);
        properties.setMaxTotalSize(10);
        LocalStorageService storage = new LocalStorageService(properties);
        byte[] jpeg = bytes(0xFF, 0xD8, 0xFF, 0xE0);

        storage.validateUpload("a.jpg", jpeg);
        storage.validateUpload("a.jpg", jpeg, 6);
        assertThrows(IllegalArgumentException.class, () -> storage.validateUpload("a.jpg", bytes(0xFF, 0xD8, 0xFF, 0xE0, 0x00)));
        assertThrows(IllegalArgumentException.class, () -> storage.validateUpload("a.txt", "ok".getBytes(StandardCharsets.UTF_8), 9));
        assertThrows(IllegalArgumentException.class, () -> storage.validateUpload("a.jpg", "not-jpeg".getBytes(StandardCharsets.US_ASCII), 0));
        assertThrows(IllegalArgumentException.class, () -> storage.validateUpload("a.exe", "MZ".getBytes(StandardCharsets.US_ASCII), 0));
        assertThrows(IllegalArgumentException.class, () -> storage.validateUpload("a.jpg", null, 0));
    }

    @Test
    void resolvePathStaysInsideUploadRoot() {
        LocalStorageService storage = new LocalStorageService(tempDir.toString(), null, null, null);
        Path inside = storage.resolvePath("pic/2026/a.jpg");
        assertTrue(inside.startsWith(tempDir.toAbsolutePath().normalize()));
        assertThrows(IllegalArgumentException.class, () -> storage.resolvePath("../escape.txt"));
        assertThrows(IllegalArgumentException.class, () -> storage.resolvePath("pic/../../escape.txt"));
        assertThrows(IllegalArgumentException.class, () -> storage.resolvePath(" "));
    }

    @Test
    void uploadConfigurationPropertiesBindToStorageBeanAndUploadUtil() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(Ne4AutoConfiguration.class))
                .withPropertyValues(
                        "ne4.upload.base-path=" + tempDir.toString().replace('\\', '/'),
                        "ne4.upload.max-file-size=4",
                        "ne4.upload.max-total-size=10",
                        "ne4.upload.img-suffixes[0]=.webp")
                .run(context -> {
                    Ne4UploadProperties properties = context.getBean(Ne4UploadProperties.class);
                    assertEquals(4L, properties.getMaxFileSize());
                    assertEquals(10L, properties.getMaxTotalSize());
                    assertEquals(List.of(".webp"), properties.getImgSuffixes());
                    StorageService bean = context.getBean(StorageService.class);
                    assertTrue(bean instanceof LocalStorageService);
                    assertEquals(4L, bean.getMaxFileSize());
                    assertEquals(10L, bean.getMaxTotalSize());
                    assertTrue(UploadUtil.isValidMagicNumber("a.webp", "RIFF1234WEBP".getBytes(StandardCharsets.US_ASCII)));
                    assertThrows(IllegalArgumentException.class,
                            () -> UploadUtil.validateUpload("a.jpg", bytes(0xFF, 0xD8, 0xFF, 0xE0, 0x00)));
                });
    }

    private static byte[] bytes(int... values) {
        byte[] result = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            result[i] = (byte) values[i];
        }
        return result;
    }
}
