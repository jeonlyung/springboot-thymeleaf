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

/** 채팅방 (TB_MKT_CHAT_ROOM_M) + 목록 표시용 상품 정보 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MktChatRoomDbDto {
    private Long roomId;
    private Long itemId;
    private String sellerId;
    private String sellerNm;
    private String buyerId;
    private String buyerNm;
    private String lastMsg;
    private LocalDateTime lastMsgDtm;
    private Long sellerReadMsgId;
    private Long buyerReadMsgId;
    private LocalDateTime fstRegDtm;

    // 상품 정보 (조인)
    private String itemTitle;
    private Integer itemPrice;
    private String itemTradeStatCd;
    private String itemRegionNm;
    private String itemUseYn;
    private Long itemThumbFileId;

    /** 나 기준 안 읽은 메시지 수 (목록 조회 시 계산) */
    private int unreadCnt;

    /** 상대방 이름 */
    public String otherName(String me) {
        return me.equals(sellerId) ? buyerNm : sellerNm;
    }

    public boolean isSeller(String me) {
        return me.equals(sellerId);
    }

    public String getTimeAgo() {
        return TimeAgo.of(lastMsgDtm != null ? lastMsgDtm : fstRegDtm);
    }

    public String getItemPriceText() {
        int p = itemPrice == null ? 0 : itemPrice;
        return p <= 0 ? "나눔 🧡" : NumberFormat.getNumberInstance(Locale.KOREA).format(p) + "원";
    }

    public String getItemStatusLabel() {
        TradeStatus s = TradeStatus.of(itemTradeStatCd);
        return s == null ? "" : s.getLabel();
    }

    public boolean isItemDeleted() {
        return !"Y".equals(itemUseYn);
    }
}
