package com.project.springboot_thymeleaf.biz.community.dto;

import com.project.springboot_thymeleaf.global.util.TimeAgo;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** 커뮤니티 댓글 (TB_CMNT_CMNT_F). replies 는 서비스가 채운다(대댓글 1단계) */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CmntCommentDbDto {
    private Long cmntId;
    private Long postId;
    private Long parentCmntId;
    private String cnts;
    private String writerId;
    private String writerNm;
    private String useYn;
    private LocalDateTime fstRegDtm;
    @Builder.Default
    private List<CmntCommentDbDto> replies = new ArrayList<>();

    public boolean isDeleted() {
        return !"Y".equals(useYn);
    }

    public String getTimeAgo() {
        return TimeAgo.of(fstRegDtm);
    }
}
