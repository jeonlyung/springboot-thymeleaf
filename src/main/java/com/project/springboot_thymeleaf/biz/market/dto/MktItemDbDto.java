package com.project.springboot_thymeleaf.biz.market.dto;

import com.project.springboot_thymeleaf.global.util.TimeAgo;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.util.Locale;

/** 중고장터 상품 (TB_MKT_ITEM_M) — 목록·상세·저장 공용 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MktItemDbDto {
    private Long itemId;
    private String sellerId;
    private String sellerNm;
    private String ctgyCd;
    private String title;
    private String cnts;
    private int price;
    private String priceOfferYn;
    private String regionNm;
    private String tradeStatCd;
    private String buyerId;
    private int viewCnt;
    private int likeCnt;
    private int chatCnt;
    private LocalDateTime bumpDtm;
    private LocalDateTime fstRegDtm;
    /** 대표 이미지(첫 장) */
    private Long thumbFileId;

    /** "15,000원" / 0원이면 "나눔 🧡" */
    public String getPriceText() {
        return price <= 0 ? "나눔 🧡" : NumberFormat.getNumberInstance(Locale.KOREA).format(price) + "원";
    }

    public boolean isPriceOffer() {
        return "Y".equals(priceOfferYn);
    }

    public String getCategoryLabel() {
        MarketCategory c = MarketCategory.of(ctgyCd);
        return c == null ? ctgyCd : c.getLabel();
    }

    public String getStatusLabel() {
        TradeStatus s = TradeStatus.of(tradeStatCd);
        return s == null ? "" : s.getLabel();
    }

    public boolean isSold() {
        return TradeStatus.SOLD.name().equals(tradeStatCd);
    }

    public boolean isReserved() {
        return TradeStatus.RESERVED.name().equals(tradeStatCd);
    }

    /** 목록 시간은 끌어올린 시각 기준 (당근과 같음) */
    public String getTimeAgo() {
        return TimeAgo.of(bumpDtm != null ? bumpDtm : fstRegDtm);
    }

    /** 끌어올린 적 있으면 true (등록 후 1분 넘게 지나 BUMP 가 바뀜) */
    public boolean isBumped() {
        return bumpDtm != null && fstRegDtm != null && bumpDtm.isAfter(fstRegDtm.plusMinutes(1));
    }

    /** 동네 이름의 마지막 단어 (예: "서울 강남구 역삼동" → "역삼동") */
    public String getShortRegion() {
        if (regionNm == null) return "";
        String[] p = regionNm.strip().split("\\s+");
        return p[p.length - 1];
    }
}
