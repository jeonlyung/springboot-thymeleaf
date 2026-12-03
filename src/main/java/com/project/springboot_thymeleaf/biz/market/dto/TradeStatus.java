package com.project.springboot_thymeleaf.biz.market.dto;

import java.util.Arrays;

/** 거래 상태 (TB_MKT_ITEM_M.TRADE_STAT_CD) */
public enum TradeStatus {
    SALE("판매중"),
    RESERVED("예약중"),
    SOLD("거래완료");

    private final String label;

    TradeStatus(String label) {
        this.label = label;
    }

    public String getCode() {
        return name();
    }

    public String getLabel() {
        return label;
    }

    public static TradeStatus of(String code) {
        return Arrays.stream(values()).filter(s -> s.name().equals(code)).findFirst().orElse(null);
    }
}
