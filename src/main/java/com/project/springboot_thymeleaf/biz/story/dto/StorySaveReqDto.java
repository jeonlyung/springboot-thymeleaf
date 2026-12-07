package com.project.springboot_thymeleaf.biz.story.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

/** 스토리 작성/수정 폼 (multipart) */
@Getter
@Setter
@NoArgsConstructor
public class StorySaveReqDto {
    private String ctgyCd;
    private String title;
    private String dogNm;
    private String cnts;
    /** 새로 올리는 사진 (기존 사진 뒤에 붙는다) */
    private List<MultipartFile> images = new ArrayList<>();
    /** 수정 시 남겨 둘 기존 사진 파일 ID (화면 순서대로) */
    private List<Long> keepFileIds = new ArrayList<>();
}
