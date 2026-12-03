package com.project.springboot_thymeleaf.biz.community.dto;

import com.project.springboot_thymeleaf.global.util.LikeEscape;
import com.project.springboot_thymeleaf.global.web.PageResult;
import lombok.Getter;
import lombok.Setter;

/**
 * 커뮤니티 목록 검색 조건 (GET /board 쿼리 파라미터)
 *   ctgy   : 카테고리 코드 (없으면 전체)
 *   field  : all(제목+내용) | title | content | writer
 *   q      : 검색어
 *   page   : 1부터
 */
@Getter
@Setter
public class CmntListReqDto {
    public static final int PAGE_SIZE = 15;

    private String ctgy;
    private String field = "all";
    private String q;
    private Integer page;

    /** 유효한 카테고리만 (이상한 값이면 전체) */
    public String getCtgyCd() {
        return CommunityCategory.of(ctgy) == null ? null : ctgy;
    }

    public String getSearchField() {
        return switch (field == null ? "" : field) {
            case "title", "content", "writer" -> field;
            default -> "all";
        };
    }

    /** LIKE 용으로 이스케이프한 검색어 (없으면 null) */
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
}
