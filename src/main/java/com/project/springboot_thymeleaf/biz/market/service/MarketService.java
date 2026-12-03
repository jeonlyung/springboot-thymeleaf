package com.project.springboot_thymeleaf.biz.market.service;

import com.project.springboot_thymeleaf.biz.market.dto.MktItemDbDto;
import com.project.springboot_thymeleaf.biz.market.dto.MktItemDetailResDto;
import com.project.springboot_thymeleaf.biz.market.dto.MktItemSaveReqDto;
import com.project.springboot_thymeleaf.biz.market.dto.MktListReqDto;
import com.project.springboot_thymeleaf.global.web.LoginUser;

import java.util.List;

/**
 * 중고장터 상품 서비스 (당근 방식).
 * 수정·삭제·상태 변경·끌어올리기는 판매자 본인만 (다르면 403). 없는/삭제된 상품은 404.
 * 입력 오류는 IllegalArgumentException (화면에 보여 줄 문구).
 */
public interface MarketService {

    int MAX_IMAGES = 10;
    int MAX_PRICE = 100_000_000;
    /** 끌어올리기 간격(시간) */
    int BUMP_INTERVAL_HOURS = 24;

    /** 목록 한 페이지 + 다음 페이지 여부 */
    Slice list(MktListReqDto req);

    MktItemDetailResDto detail(Long itemId, LoginUser viewer);

    /** 수정 화면용 (판매자만) */
    MktItemDetailResDto editForm(Long itemId, LoginUser user);

    /** 글쓰기 기본 동네 (최근 등록한 상품의 동네) */
    String lastRegion(LoginUser user);

    Long create(MktItemSaveReqDto form, LoginUser user);

    void update(Long itemId, MktItemSaveReqDto form, LoginUser user);

    void delete(Long itemId, LoginUser user);

    /** 관심 토글. */
    LikeResult toggleLike(Long itemId, LoginUser user);

    /**
     * 거래 상태 변경
     *
     * @param buyerId 거래완료일 때 고른 구매자 (이 상품으로 채팅한 사람만 허용, 없으면 null)
     */
    void changeStatus(Long itemId, String status, String buyerId, LoginUser user);

    /** 끌어올리기 (24시간에 한 번) */
    void bump(Long itemId, LoginUser user);

    record Slice(List<MktItemDbDto> items, boolean hasNext, int page) {}

    record LikeResult(boolean liked, int likeCount) {}
}
