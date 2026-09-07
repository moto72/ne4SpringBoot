package com.tmsps.ne4SpringBoot.test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.tmsps.ne4springboot.util.UploadUtil;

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
}
