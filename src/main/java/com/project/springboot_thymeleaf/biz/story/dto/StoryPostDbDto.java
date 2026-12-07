package com.project.springboot_thymeleaf.biz.story.dto;

import com.project.springboot_thymeleaf.global.util.TimeAgo;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

/**
 * 댕스토리 글 (TB_STRY_POST_M) — 목록·상세·저장 공용.
 * 목록 조회에서는 CNTS 를 앞부분만 가져오고(요약용), 전체 길이는 cntsLen 으로 받는다.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StoryPostDbDto {

    /** 본문 안의 사진 자리 표시: [사진1], [사진 2] */
    public static final Pattern PHOTO_MARK = Pattern.compile("\\[사진\\s*(\\d{1,2})]");

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy년 M월 d일");
    private static final int EXCERPT_MAX = 110;
    /** 읽는 속도 (분당 글자 수) */
    private static final int CHARS_PER_MIN = 500;

    private Long postId;
    private String ctgyCd;
    private String title;
    private String cnts;
    private String dogNm;
    private String writerId;
    private String writerNm;
    private int viewCnt;
    private int likeCnt;
    private int cmntCnt;
    private int imgCnt;
    /** 본문 전체 글자 수 (읽는 시간 계산용) */
    private int cntsLen;
    private LocalDateTime fstRegDtm;
    private LocalDateTime lstChgDtm;
    /** 대표 사진 (첫 번째 사진) */
    private Long thumbFileId;

    public String getCategoryLabel() {
        StoryCategory c = StoryCategory.of(ctgyCd);
        return c == null ? ctgyCd : c.getLabel();
    }

    public String getCategoryEmoji() {
        StoryCategory c = StoryCategory.of(ctgyCd);
        return c == null ? "" : c.getEmoji();
    }

    public String getTimeAgo() {
        return TimeAgo.of(fstRegDtm);
    }

    public String getRegDate() {
        return fstRegDtm == null ? "" : fstRegDtm.format(DATE);
    }

    public String getRegDateTime() {
        return TimeAgo.dateTime(fstRegDtm);
    }

    /** 등록 후 1분 넘게 지나 수정됐으면 "수정됨" (카운터 갱신은 LST_CHG_DTM 을 바꾸지 않는다) */
    public boolean isEdited() {
        return fstRegDtm != null && lstChgDtm != null && lstChgDtm.isAfter(fstRegDtm.plusMinutes(1));
    }

    /** 목록 카드의 요약: 사진 표시를 빼고 줄바꿈을 한 칸으로 */
    public String getExcerpt() {
        if (cnts == null) return "";
        String s = PHOTO_MARK.matcher(cnts).replaceAll(" ").replaceAll("\\s+", " ").strip();
        return s.length() > EXCERPT_MAX ? s.substring(0, EXCERPT_MAX).stripTrailing() + "…" : s;
    }

    /** 읽는 데 걸리는 시간(분, 최소 1) */
    public int getReadMinutes() {
        int len = cntsLen > 0 ? cntsLen : (cnts == null ? 0 : cnts.length());
        return Math.max(1, Math.round(len / (float) CHARS_PER_MIN));
    }

    /** 아바타에 쓸 첫 글자 */
    public String getWriterInitial() {
        return writerNm == null || writerNm.isEmpty() ? "?" : writerNm.substring(0, 1);
    }
}
