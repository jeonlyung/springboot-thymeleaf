package com.project.springboot_thymeleaf.biz.story.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 카테고리별 글 수 (목록 사이드바) */
@Getter
@Setter
@NoArgsConstructor
public class StoryCountDbDto {
    private String ctgyCd;
    private long cnt;
}
