package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.Date;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import com.tmsps.ne4springboot.config.Ne4AutoConfiguration;
import com.tmsps.ne4springboot.storage.LocalStorageService;
import com.tmsps.ne4springboot.storage.StorageService;
import com.tmsps.ne4springboot.util.UploadUtil;

/**
 * WP-2.6 StorageService 测试：默认本地实现与历史行为一致、自定义实现可注入、自动配置注册与未启用自动配置回退。
 */
class StorageServiceTest {

    @AfterEach
    void resetStorage() {
        UploadUtil.setStorageService(null);
    }

    @Test
    void defaultLocalStorageMatchesLegacyUploadUtilBehavior() {
        LocalStorageService storage = new LocalStorageService();
        assertEquals("pic/", UploadUtil.getUploadPath("a.jpg", new Date(0)).substring(File.separator.length(),
                File.separator.length() + 4));
        assertEquals(storage.getUploadPath("a.jpg", new Date(0)), UploadUtil.getUploadPath("a.jpg", new Date(0)));
        assertEquals(storage.matchType(".jpg"), UploadUtil.MatchType(".jpg"));
        assertEquals(Integer.valueOf(0), storage.matchType(".jpg"));
        assertEquals(Integer.valueOf(1), storage.matchType(".MP4"));
        assertEquals(Integer.valueOf(2), storage.matchType(".txt"));
        assertEquals(Integer.valueOf(9), storage.matchType(".exe"));
        assertTrue(storage.isAllowedSuffix("a.PNG", ".jpg", ".png"));
        assertFalse(storage.isAllowedSuffix("a.html", ".jpg", ".png"));
    }

    @Test
    void customStorageServiceOverridesUploadUtilBehaviorAndCanBeReset() {
        StorageService custom = new LocalStorageService("/custom/root/", List.of(".webp"), List.of(".mkv"),
                List.of(".md"));
        UploadUtil.setStorageService(custom);

        assertEquals(Integer.valueOf(0), UploadUtil.MatchType(".webp"));
        assertEquals("other", UploadUtil.getSuffixType("a.avi"));
        String path = UploadUtil.getUploadPath("a.webp", new Date(0));
        assertTrue(path.startsWith("/custom/root/pic/"), path);
        assertTrue(UploadUtil.isAllowedSuffix("a.webp", ".webp"));

        UploadUtil.setStorageService(null);
        assertEquals(Integer.valueOf(9), UploadUtil.MatchType(".webp"));
        assertEquals("image", UploadUtil.getSuffixType("a.jpg"));
        assertFalse(UploadUtil.getUploadPath("a.jpg", new Date(0)).startsWith("/custom/root/"));
    }

    @Test
    void autoConfigurationRegistersDefaultStorageServiceAndWiresStaticEntry() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(Ne4AutoConfiguration.class))
                .run(context -> {
                    StorageService bean = context.getBean(StorageService.class);
                    assertNotNull(bean);
                    assertTrue(bean instanceof LocalStorageService);
                    assertEquals(bean, UploadUtil.getStorageService());
                });
    }

    @Test
    void customBeanFromContextOverridesDefaultAndIsWiredIntoUploadUtil() {
        StorageService custom = new LocalStorageService("/ctx/root/", List.of(".webp"), List.of(), List.of());
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(Ne4AutoConfiguration.class))
                .withBean(StorageService.class, () -> custom)
                .run(context -> {
                    assertEquals(custom, context.getBean(StorageService.class));
                    assertEquals(custom, UploadUtil.getStorageService());
                    assertTrue(UploadUtil.getUploadPath("a.webp", new Date(0)).startsWith("/ctx/root/pic/"));
                });
    }
}
