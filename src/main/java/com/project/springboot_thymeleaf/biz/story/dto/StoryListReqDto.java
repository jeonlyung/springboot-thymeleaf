package com.project.springboot_thymeleaf.biz.story.dto;

import com.project.springboot_thymeleaf.global.util.LikeEscape;
import com.project.springboot_thymeleaf.global.web.PageResult;
import lombok.Getter;
import lombok.Setter;

/**
 * 댕스토리 목록 조건 (GET /gallery 쿼리 파라미터)
 *   ctgy : 카테고리 코드 (없으면 전체)
 *   sort : latest(최신) | popular(공감 많은 순)
 *   q    : 검색어 (제목·내용·댕댕이 이름)
 *   page : 1부터
 */
@Getter
@Setter
public class StoryListReqDto {
    public static final int PAGE_SIZE = 8;

    private String ctgy;
    private String sort = "latest";
    private String q;
    private Integer page;

    public String getCtgyCd() {
        return StoryCategory.of(ctgy) == null ? null : ctgy;
    }

    public String getSortKey() {
        return "popular".equals(sort) ? "popular" : "latest";
    }

    public String getKeywordLike() {
        return LikeEscape.of(q);
    }

    public int getPageNo() {
        return PageResult.normalize(page);
    }

    public int getSize() {
        return PAGE_SIZE;
    }

    public int getOffset() {
        return (getPageNo() - 1) * PAGE_SIZE;
    }

    public boolean isFiltered() {
        return getCtgyCd() != null || getKeywordLike() != null;
    }

    /** 맨 위 "오늘의 스토리" 를 보여 줄지: 첫 페이지 · 필터 없음 · 최신순일 때만 */
    public boolean isShowFeatured() {
        return getPageNo() == 1 && !isFiltered() && "latest".equals(getSortKey());
    }
}
