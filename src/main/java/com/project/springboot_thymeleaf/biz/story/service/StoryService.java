package com.project.springboot_thymeleaf.biz.story.service;

import com.project.springboot_thymeleaf.biz.story.dto.StoryDetailResDto;
import com.project.springboot_thymeleaf.biz.story.dto.StoryListReqDto;
import com.project.springboot_thymeleaf.biz.story.dto.StoryPostDbDto;
import com.project.springboot_thymeleaf.biz.story.dto.StorySaveReqDto;
import com.project.springboot_thymeleaf.global.web.LoginUser;
import com.project.springboot_thymeleaf.global.web.PageResult;

import java.util.List;
import java.util.Map;

/**
 * 댕스토리 (블로그형 반려견 이야기) 서비스.
 * 수정·삭제·댓글 삭제는 작성자 본인만 (다르면 403). 없는 글은 404.
 * 입력이 잘못되면 IllegalArgumentException (메시지는 화면에 그대로 보여 줄 문구).
 */
public interface StoryService {

    int MAX_IMAGES = 10;

    PageResult<StoryPostDbDto> list(StoryListReqDto req);

    /** 오늘의 스토리 (없으면 null) */
    StoryPostDbDto featured();

    /** 인기 스토리 TOP N */
    List<StoryPostDbDto> popular(int limit);

    /** 카테고리 코드 → 글 수 (사이드바) */
    Map<String, Long> categoryCounts();

    /** 상세. 작성자가 아닌 사람이 보면 조회 수 +1 (30분에 한 번) */
    StoryDetailResDto detail(Long postId, LoginUser viewer);

    /** 수정 화면용 (작성자만) */
    StoryDetailResDto editForm(Long postId, LoginUser user);

    Long create(StorySaveReqDto form, LoginUser user);

    void update(Long postId, StorySaveReqDto form, LoginUser user);

    void delete(Long postId, LoginUser user);

    LikeResult toggleLike(Long postId, LoginUser user);

    void addComment(Long postId, Long parentCmntId, String cnts, LoginUser user);

    /** @return 댓글이 달린 글 ID (삭제 후 돌아갈 곳) */
    Long deleteComment(Long cmntId, LoginUser user);

    record LikeResult(boolean liked, int likeCount) {}
}
