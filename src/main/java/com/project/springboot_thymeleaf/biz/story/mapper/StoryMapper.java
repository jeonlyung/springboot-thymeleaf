package com.project.springboot_thymeleaf.biz.story.mapper;

import com.project.springboot_thymeleaf.biz.community.dto.CmntCommentDbDto;
import com.project.springboot_thymeleaf.biz.file.dto.FileDbDto;
import com.project.springboot_thymeleaf.biz.story.dto.StoryCountDbDto;
import com.project.springboot_thymeleaf.biz.story.dto.StoryListReqDto;
import com.project.springboot_thymeleaf.biz.story.dto.StoryPostDbDto;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface StoryMapper {

    List<StoryPostDbDto> selectStoryList(StoryListReqDto req);

    long selectStoryCount(StoryListReqDto req);

    /** 오늘의 스토리: 최근 30일 안에서 공감이 가장 많은 사진 있는 글 (없으면 전체에서) */
    StoryPostDbDto selectFeatured();

    /** 인기 스토리 (공감·조회 순) */
    List<StoryPostDbDto> selectPopular(@Param("limit") int limit);

    List<StoryCountDbDto> selectCategoryCounts();

    StoryPostDbDto selectStory(@Param("postId") Long postId);

    List<StoryPostDbDto> selectWriterOthers(@Param("writerId") String writerId, @Param("postId") Long postId,
                                            @Param("limit") int limit);

    StoryPostDbDto selectPrev(@Param("postId") Long postId);

    StoryPostDbDto selectNext(@Param("postId") Long postId);

    int insertStory(StoryPostDbDto post);

    int updateStory(StoryPostDbDto post);

    int deleteStory(@Param("postId") Long postId, @Param("writerId") String writerId);

    int increaseViewCount(@Param("postId") Long postId);

    List<FileDbDto> selectStoryImages(@Param("postId") Long postId);

    int insertStoryImage(@Param("postId") Long postId, @Param("sortOrd") int sortOrd,
                         @Param("fileId") Long fileId, @Param("regId") String regId);

    int deleteStoryImages(@Param("postId") Long postId);

    int refreshImageCount(@Param("postId") Long postId);

    int insertLike(@Param("postId") Long postId, @Param("usrId") String usrId);

    int deleteLike(@Param("postId") Long postId, @Param("usrId") String usrId);

    int existsLike(@Param("postId") Long postId, @Param("usrId") String usrId);

    int refreshLikeCount(@Param("postId") Long postId);

    List<CmntCommentDbDto> selectComments(@Param("postId") Long postId);

    CmntCommentDbDto selectComment(@Param("cmntId") Long cmntId);

    int insertComment(CmntCommentDbDto comment);

    int deleteComment(@Param("cmntId") Long cmntId, @Param("writerId") String writerId);

    int refreshCommentCount(@Param("postId") Long postId);
}
