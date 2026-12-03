package com.project.springboot_thymeleaf.biz.market.dto;

import java.util.Arrays;

/** 중고장터 카테고리 (TB_MKT_ITEM_M.CTGY_CD). 코드를 추가하면 DDL 주석도 같이 고칠 것 */
public enum MarketCategory {
    FOOD("사료/간식", "🦴"),
    TOY("장난감", "🧸"),
    WEAR("의류/액세서리", "🎀"),
    WALK("산책용품", "🦮"),
    HOUSE("하우스/방석", "🏠"),
    CARE("위생/미용", "🛁"),
    CARRIER("이동장/카시트", "🧳"),
    ETC("기타", "📦");

    private final String label;
    private final String emoji;

    MarketCategory(String label, String emoji) {
        this.label = label;
        this.emoji = emoji;
    }

    public String getCode() {
        return name();
    }

    public String getLabel() {
        return label;
    }

    public String getEmoji() {
        return emoji;
    }

    public static MarketCategory of(String code) {
        return Arrays.stream(values()).filter(c -> c.name().equals(code)).findFirst().orElse(null);
    }
}
