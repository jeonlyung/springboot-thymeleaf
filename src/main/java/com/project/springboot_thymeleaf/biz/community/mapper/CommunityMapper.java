package com.project.springboot_thymeleaf.biz.community.mapper;

import com.project.springboot_thymeleaf.biz.community.dto.CmntCommentDbDto;
import com.project.springboot_thymeleaf.biz.community.dto.CmntListReqDto;
import com.project.springboot_thymeleaf.biz.community.dto.CmntPostDbDto;
import com.project.springboot_thymeleaf.biz.file.dto.FileDbDto;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface CommunityMapper {

    List<CmntPostDbDto> selectPostList(CmntListReqDto req);

    long selectPostCount(CmntListReqDto req);

    List<CmntPostDbDto> selectNoticeList();

    CmntPostDbDto selectPost(@Param("postId") Long postId);

    int insertPost(CmntPostDbDto post);

    int updatePost(CmntPostDbDto post);

    int deletePost(@Param("postId") Long postId, @Param("writerId") String writerId);

    int increaseViewCount(@Param("postId") Long postId);

    List<FileDbDto> selectPostImages(@Param("postId") Long postId);

    int insertPostImage(@Param("postId") Long postId, @Param("sortOrd") int sortOrd,
                        @Param("fileId") Long fileId, @Param("regId") String regId);

    int deletePostImages(@Param("postId") Long postId);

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
