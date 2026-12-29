package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.context.request.RequestContextHolder;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.tmsps.ne4SpringBoot.test.model.app_user;
import com.tmsps.ne4springboot.orm.ClassUtil;
import com.tmsps.ne4springboot.orm.MySQLUtil;
import com.tmsps.ne4springboot.orm.param.NeParamList;
import com.tmsps.ne4springboot.util.FileUtil;
import com.tmsps.ne4springboot.util.JsonUtil;
import com.tmsps.ne4springboot.util.MD5Util;
import com.tmsps.ne4springboot.util.UploadUtil;
import com.tmsps.ne4springboot.util.WebUtil;

class FrameworkRegressionTest {

    @TempDir
    Path tempDir;

    @Test
    void arrayParametersKeepIndependentNullState() {
        NeParamList params = NeParamList.makeParams().add(new Object[] {"first", null, "third"});

        assertEquals(3, params.getParamList().size());
        assertNotSame(params.getParamList().get(0), params.getParamList().get(1));
        assertTrue(params.getParamList().get(0).isNotNull());
        assertFalse(params.getParamList().get(1).isNotNull());
        assertTrue(params.getParamList().get(2).isNotNull());
        assertArrayEquals(new Object[] {"first", "third"}, params.getParamValues());
    }

    @Test
    void fastjsonContractKeepsLongAndAllStringModes() {
        app_user user = new app_user().setUser_id(9_007_199_254_740_993L).setStatus(1);

        JSONObject normal = JSON.parseObject(JsonUtil.toJsonString(user));
        JSONObject allString = JSON.parseObject(JsonUtil.toAllStringJson(user));

        assertEquals("9007199254740993", normal.getString("user_id"));
        assertEquals("1", allString.getString("status"));
        assertFalse(normal.containsKey("PK"));
        assertFalse(normal.containsKey("tableName"));
    }

    @Test
    void mysqlSqlGenerationRemainsStable() {
        assertEquals("app_user", ClassUtil.getTableName(app_user.class));
        assertEquals(
                "delete from app_user where user_id = ?",
                MySQLUtil.getDelRealSQL(app_user.class));
    }

    @SuppressWarnings("deprecation")
    @Test
    void fileUtilitiesUseUtf8AndCloseResources() throws Exception {
        Path file = tempDir.resolve("nested").resolve("测试.txt");

        FileUtil.WriteFile(file.toString(), "第一行" + System.lineSeparator() + "第二行");

        assertTrue(Files.exists(file));
        assertEquals("第一行" + System.lineSeparator() + "第二行", FileUtil.readString(file.toString()));
        // 旧方法保持原有丢弃换行的拼接语义
        assertEquals("第一行第二行", FileUtil.FileToString(file.toString()));
        assertTrue(FileUtil.GetFileSize(file.toString()) > 0);

        Path appended = tempDir.resolve("appended.txt");
        FileUtil.WriteFile(appended.toString(), "A");
        FileUtil.WriteAddFile(appended.toString(), "B");
        assertEquals("AB" + System.lineSeparator(), FileUtil.readString(appended.toString()));
    }

    @Test
    void uploadSuffixMatchingRequiresExactExtension() {
        assertEquals(".jpg", UploadUtil.checkSuffix("PHOTO.JPG"));
        assertEquals("image", UploadUtil.getSuffixType("PHOTO.JPG"));
        assertEquals("other", UploadUtil.getSuffixType("broken.jp"));
        assertEquals(".nosuffix", UploadUtil.checkSuffix(null));
    }

    @Test
    void webContextFailureExplainsAsyncUsage() {
        RequestContextHolder.resetRequestAttributes();
        IllegalStateException exception = assertThrows(IllegalStateException.class, WebUtil::getRequest);
        assertTrue(exception.getMessage().contains("异步任务"));
    }

    @SuppressWarnings("deprecation")
    @Test
    void md5UsesStableUtf8Encoding() {
        assertEquals("e10adc3949ba59abbe56e057f20f883e", MD5Util.MD5Normal("123456"));
    }
}
