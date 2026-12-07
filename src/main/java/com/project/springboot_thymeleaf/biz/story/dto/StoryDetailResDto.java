package com.project.springboot_thymeleaf.biz.story.dto;

import com.project.springboot_thymeleaf.biz.community.dto.CmntCommentDbDto;
import com.project.springboot_thymeleaf.biz.file.dto.FileDbDto;

import java.util.List;

/**
 * 스토리 상세 화면 데이터
 *
 * @param cover        맨 위 대표 사진 (본문에서 [사진1] 을 직접 쓴 경우엔 null → 본문 그 자리에 나온다)
 * @param blocks       본문 (글·사진 순서대로)
 * @param writerOthers 같은 집사의 다른 스토리
 * @param prev         이전(더 오래된) 글, 없으면 null
 * @param next         다음(더 최근) 글, 없으면 null
 */
public record StoryDetailResDto(StoryPostDbDto post, List<FileDbDto> images, FileDbDto cover,
                                List<StoryBlock> blocks, boolean liked, boolean mine,
                                List<CmntCommentDbDto> comments, List<StoryPostDbDto> writerOthers,
                                StoryPostDbDto prev, StoryPostDbDto next) {
}
