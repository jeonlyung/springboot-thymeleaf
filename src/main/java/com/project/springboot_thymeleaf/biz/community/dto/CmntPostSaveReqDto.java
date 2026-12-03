package com.project.springboot_thymeleaf.biz.community.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

/** 게시글 작성/수정 폼 (multipart) */
@Getter
@Setter
@NoArgsConstructor
public class CmntPostSaveReqDto {
    private String ctgyCd;
    private String title;
    private String cnts;
    /** 새로 올리는 사진 */
    private List<MultipartFile> images = new ArrayList<>();
    /** 수정 시 남겨 둘 기존 사진 파일 ID (화면에서 ✕ 누른 것은 빠진다) */
    private List<Long> keepFileIds = new ArrayList<>();
}
