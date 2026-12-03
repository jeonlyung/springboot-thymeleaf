package com.project.springboot_thymeleaf.biz.community.service;

import com.project.springboot_thymeleaf.biz.community.dto.CmntListReqDto;
import com.project.springboot_thymeleaf.biz.community.dto.CmntPostDbDto;
import com.project.springboot_thymeleaf.biz.community.dto.CmntPostDetailResDto;
import com.project.springboot_thymeleaf.biz.community.dto.CmntPostSaveReqDto;
import com.project.springboot_thymeleaf.global.web.LoginUser;
import com.project.springboot_thymeleaf.global.web.PageResult;

import java.util.List;

/**
 * 커뮤니티 서비스.
 * 글 수정·삭제·댓글 삭제는 작성자 본인만 (다르면 403). 없는 글은 404.
 * 입력이 잘못되면 IllegalArgumentException (메시지는 화면에 그대로 보여 줄 문구).
 */
public interface CommunityService {

    int MAX_IMAGES = 5;

    PageResult<CmntPostDbDto> list(CmntListReqDto req);

    /** 상단 고정 공지 (첫 페이지·필터 없을 때만 보여 준다) */
    List<CmntPostDbDto> notices();

    /** 상세. 작성자가 아닌 사람이 보면 조회 수 +1 */
    CmntPostDetailResDto detail(Long postId, LoginUser viewer);

    /** 수정 화면용 (작성자만) */
    CmntPostDetailResDto editForm(Long postId, LoginUser user);

    Long create(CmntPostSaveReqDto form, LoginUser user);

    void update(Long postId, CmntPostSaveReqDto form, LoginUser user);

    void delete(Long postId, LoginUser user);

    /** 좋아요 토글. 결과 [liked(1/0), likeCount] */
    LikeResult toggleLike(Long postId, LoginUser user);

    void addComment(Long postId, Long parentCmntId, String cnts, LoginUser user);

    /** @return 댓글이 달린 게시글 ID (삭제 후 돌아갈 곳) */
    Long deleteComment(Long cmntId, LoginUser user);

    record LikeResult(boolean liked, int likeCount) {}
}
