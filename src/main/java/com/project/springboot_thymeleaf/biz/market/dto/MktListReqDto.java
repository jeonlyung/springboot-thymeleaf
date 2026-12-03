package com.project.springboot_thymeleaf.biz.market.dto;

import com.project.springboot_thymeleaf.global.util.LikeEscape;
import com.project.springboot_thymeleaf.global.web.PageResult;
import lombok.Getter;
import lombok.Setter;

/**
 * 중고장터 목록 조건 (GET /market 쿼리 파라미터)
 *   ctgy     카테고리 코드
 *   region   동네 (부분 일치, 예: "강남구")
 *   q        검색어 (제목)
 *   onSale   true 면 거래완료 제외
 *   page     1부터 ("더 보기")
 * 서버가 채우는 값: sellerId(나의 판매), likedBy(관심목록)
 */
@Getter
@Setter
public class MktListReqDto {
    public static final int PAGE_SIZE = 20;

    private String ctgy;
    private String region;
    private String q;
    /** 래퍼 타입: ?onSale= (빈 값)이 와도 바인딩 오류(400)가 나지 않게 */
    private Boolean onSale;
    private Integer page;

    private String sellerId;
    private String likedBy;
    private Long excludeItemId;
    private Integer limit;

    public String getCtgyCd() {
        return MarketCategory.of(ctgy) == null ? null : ctgy;
    }

    public String getRegionLike() {
        return LikeEscape.of(region);
    }

    public String getKeywordLike() {
        return LikeEscape.of(q);
    }

    public int getPageNo() {
        return PageResult.normalize(page);
    }

    /** 다음 페이지가 있는지 알려고 1건 더 가져온다 */
    public int getFetchSize() {
        return (limit != null ? limit : PAGE_SIZE) + 1;
    }

    public int getOffset() {
        return (getPageNo() - 1) * PAGE_SIZE;
    }

    public boolean isOnSaleOnly() {
        return Boolean.TRUE.equals(onSale);
    }

    public boolean isFiltered() {
        return getCtgyCd() != null || getRegionLike() != null || getKeywordLike() != null || isOnSaleOnly();
    }
}
