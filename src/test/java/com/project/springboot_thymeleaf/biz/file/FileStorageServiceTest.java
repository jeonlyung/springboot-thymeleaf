package com.project.springboot_thymeleaf.biz.file;

import com.project.springboot_thymeleaf.biz.file.config.FileStorageProperties;
import com.project.springboot_thymeleaf.biz.file.dto.FileDbDto;
import com.project.springboot_thymeleaf.biz.file.mapper.FileMapper;
import com.project.springboot_thymeleaf.biz.file.service.impl.FileStorageServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** 업로드: 이미지 판별은 내용(매직 넘버)으로, 경로 탈출 차단, 큰 사진 축소 */
class FileStorageServiceTest {

    @TempDir
    Path dir;
    private FileMapper mapper;
    private FileStorageServiceImpl svc;

    @BeforeEach
    void setUp() {
        FileStorageProperties props = new FileStorageProperties();
        props.setDir(dir.toString());
        props.setMaxImageMb(1);
        props.setMaxImageSide(800);
        mapper = mock(FileMapper.class);
        svc = new FileStorageServiceImpl(props, mapper);
    }

    private static byte[] png(int w, int h) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    @Test
    void storesImageWithRandomNameInsideUploadDir() throws Exception {
        FileDbDto f = svc.storeImage(new MockMultipartFile("images", "../../etc/우리개.png", "image/png", png(100, 80)),
                "MKT_ITEM", "u@test.com");
        assertEquals("image/png", f.getMimeType());
        assertEquals("우리개.png", f.getOrgFileNm(), "원본 이름의 경로 부분은 버린다");
        assertTrue(f.getSaveFileNm().matches("[0-9a-f]{32}\\.png"));
        assertTrue(Files.exists(dir.resolve(f.getSavePath())));
        assertEquals(100, f.getImgWidth());
        verify(mapper).insertFile(any());
    }

    @Test
    void largeImageIsResized() throws Exception {
        FileDbDto f = svc.storeImage(new MockMultipartFile("images", "big.png", "image/png", png(1600, 400)), "CMNT_POST", "u");
        assertEquals(800, f.getImgWidth());
        assertEquals(200, f.getImgHeight());
    }

    @Test
    void disguisedNonImageRejected() {
        // 확장자·Content-Type 은 이미지라고 속였지만 내용은 HTML
        byte[] html = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
        assertThrows(IllegalArgumentException.class,
                () -> svc.storeImage(new MockMultipartFile("images", "evil.jpg", "image/jpeg", html), "MKT_ITEM", "u"));
        byte[] svg = "<svg xmlns='http://www.w3.org/2000/svg' onload='alert(1)'/>".getBytes(StandardCharsets.UTF_8);
        assertThrows(IllegalArgumentException.class,
                () -> svc.storeImage(new MockMultipartFile("images", "x.svg", "image/svg+xml", svg), "MKT_ITEM", "u"));
        verify(mapper, never()).insertFile(any());
    }

    @Test
    void tooLargeRejected() {
        byte[] big = new byte[2 * 1024 * 1024];
        big[0] = (byte) 0xFF; big[1] = (byte) 0xD8; big[2] = (byte) 0xFF;
        assertThrows(IllegalArgumentException.class,
                () -> svc.storeImage(new MockMultipartFile("images", "a.jpg", "image/jpeg", big), "MKT_ITEM", "u"));
    }

    @Test
    void maxCountEnforcedAndEmptySlotsSkipped() throws Exception {
        MockMultipartFile empty = new MockMultipartFile("images", "", "application/octet-stream", new byte[0]);
        MockMultipartFile img = new MockMultipartFile("images", "a.png", "image/png", png(10, 10));
        assertEquals(1, svc.storeImages(List.of(empty, img), "MKT_ITEM", "u", 1).size());
        assertThrows(IllegalArgumentException.class, () -> svc.storeImages(List.of(img, img), "MKT_ITEM", "u", 1));
    }

    @Test
    void pathTraversalOnLoadRejected() {
        FileDbDto evil = FileDbDto.builder().savePath("../../../etc/passwd").build();
        assertThrows(IllegalArgumentException.class, () -> svc.load(evil));
    }

    @Test
    void dbFailureRemovesStoredFile() throws Exception {
        doThrow(new RuntimeException("db down")).when(mapper).insertFile(any());
        assertThrows(RuntimeException.class,
                () -> svc.storeImage(new MockMultipartFile("images", "a.png", "image/png", png(10, 10)), "MKT_ITEM", "u"));
        try (var walk = Files.walk(dir)) {
            assertEquals(0, walk.filter(Files::isRegularFile).count(), "고아 파일이 남으면 안 된다");
        }
    }
}
