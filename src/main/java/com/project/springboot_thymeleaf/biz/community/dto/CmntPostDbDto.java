package com.project.springboot_thymeleaf.biz.community.dto;

import com.project.springboot_thymeleaf.global.util.TimeAgo;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** 커뮤니티 게시글 (TB_CMNT_POST_M) — 목록·상세·저장 공용 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CmntPostDbDto {
    private Long postId;
    private String ctgyCd;
    private String title;
    private String cnts;
    private String writerId;
    private String writerNm;
    private String noticeYn;
    private int viewCnt;
    private int likeCnt;
    private int cmntCnt;
    private int imgCnt;
    private LocalDateTime fstRegDtm;
    private LocalDateTime lstChgDtm;
    /** 목록 썸네일(첫 이미지) */
    private Long thumbFileId;

    public String getCategoryLabel() {
        CommunityCategory c = CommunityCategory.of(ctgyCd);
        return c == null ? ctgyCd : c.getLabel();
    }

    public String getTimeAgo() {
        return TimeAgo.of(fstRegDtm);
    }

    public String getRegDateTime() {
        return TimeAgo.dateTime(fstRegDtm);
    }

    /** 등록 후 1분 넘게 지나 수정됐으면 "수정됨" 표시 (카운터 갱신은 LST_CHG_DTM 을 바꾸지 않는다) */
    public boolean isEdited() {
        return fstRegDtm != null && lstChgDtm != null && lstChgDtm.isAfter(fstRegDtm.plusMinutes(1));
    }

    public boolean isNotice() {
        return "Y".equals(noticeYn);
    }
}
