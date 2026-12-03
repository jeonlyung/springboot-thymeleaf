package com.project.springboot_thymeleaf.biz.file.web;

import com.project.springboot_thymeleaf.biz.file.dto.FileDbDto;
import com.project.springboot_thymeleaf.biz.file.service.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.concurrent.TimeUnit;

/**
 * 업로드 이미지 보기. GET /files/{fileId}
 * 로그인 사용자만 (SecurityConfig 기본 규칙). 파일 ID 는 순번이지만 내용은 공개 게시물 사진이라 소유자 검사는 하지 않는다.
 */
@RestController
@RequiredArgsConstructor
public class FileController {

    private final FileStorageService fileStorageService;

    @GetMapping("/files/{fileId}")
    public ResponseEntity<Resource> file(@PathVariable Long fileId) {
        FileDbDto file = fileStorageService.get(fileId);
        if (file == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        Resource body = fileStorageService.load(file);
        if (!body.exists()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.getMimeType()))
                // 한 번 올린 파일은 바뀌지 않는다(수정 시 새 파일) → 길게 캐시
                .cacheControl(CacheControl.maxAge(7, TimeUnit.DAYS).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Disposition", "inline")
                .body(body);
    }
}
