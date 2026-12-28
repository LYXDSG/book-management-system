package org.example.demo08.service;

import org.example.demo08.common.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

public class FileStorageServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void saveBookCover_validPng_shouldPersistWithUuidNameAndReturnRelativeUrl() {
        FileStorageService storage = new FileStorageService(tempDir.toString());
        byte[] content = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 1, 2, 3, 4};
        MockMultipartFile file = new MockMultipartFile("file", "三体.PNG", "image/png", content);

        String url = storage.saveBookCover(file);

        assertTrue(url.startsWith("/uploads/covers/"), "应返回相对路径，实际=" + url);
        assertTrue(url.endsWith(".png"), "大写扩展名应归一化为小写 .png，实际=" + url);
        String savedName = url.substring("/uploads/covers/".length());
        assertNotEquals("三体.png", savedName, "必须用 UUID 重命名而非原文件名");
        Path savedPath = tempDir.resolve("covers").resolve(savedName);
        assertTrue(Files.exists(savedPath), "文件必须真实落盘在 covers 目录下");
    }

    @Test
    void saveBookCover_emptyFile_shouldThrow400() {
        FileStorageService storage = new FileStorageService(tempDir.toString());
        MockMultipartFile empty = new MockMultipartFile("file", "a.png", "image/png", new byte[0]);

        BusinessException ex = assertThrows(BusinessException.class, () -> storage.saveBookCover(empty));
        assertEquals(400, ex.getCode());
    }

    @Test
    void saveBookCover_over2MB_shouldThrow400() {
        FileStorageService storage = new FileStorageService(tempDir.toString());
        byte[] big = new byte[2 * 1024 * 1024 + 1];
        MockMultipartFile file = new MockMultipartFile("file", "big.jpg", "image/jpeg", big);

        BusinessException ex = assertThrows(BusinessException.class, () -> storage.saveBookCover(file));
        assertEquals(400, ex.getCode());
    }

    @Test
    void saveBookCover_pathTraversalYml_shouldThrow400() {
        FileStorageService storage = new FileStorageService(tempDir.toString());
        MockMultipartFile evil = new MockMultipartFile("file", "../../application.yml", "text/plain", "secret".getBytes());

        BusinessException ex = assertThrows(BusinessException.class, () -> storage.saveBookCover(evil));
        assertEquals(400, ex.getCode());
    }

    @Test
    void saveBookCover_scriptExtension_shouldThrow400() {
        FileStorageService storage = new FileStorageService(tempDir.toString());
        MockMultipartFile jsp = new MockMultipartFile("file", "shell.jsp", "image/png", "evil".getBytes());

        BusinessException ex = assertThrows(BusinessException.class, () -> storage.saveBookCover(jsp));
        assertEquals(400, ex.getCode());
    }

    @Test
    void saveBookCover_spoofedMimeWithPngExt_shouldThrow400() {
        FileStorageService storage = new FileStorageService(tempDir.toString());
        MockMultipartFile fake = new MockMultipartFile("file", "fake.png", "text/html", "<script>".getBytes());

        BusinessException ex = assertThrows(BusinessException.class, () -> storage.saveBookCover(fake));
        assertEquals(400, ex.getCode());
    }
}
