package com.project.springboot_thymeleaf.biz.community.dto;

import com.project.springboot_thymeleaf.biz.file.dto.FileDbDto;

import java.util.List;

/** 게시글 상세 화면 데이터 */
public record CmntPostDetailResDto(CmntPostDbDto post, List<FileDbDto> images, boolean liked,
                                   boolean mine, List<CmntCommentDbDto> comments) {
}
