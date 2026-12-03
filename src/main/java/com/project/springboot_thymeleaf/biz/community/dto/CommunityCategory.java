package com.project.springboot_thymeleaf.biz.community.dto;

import java.util.Arrays;

/** 커뮤니티 카테고리 (TB_CMNT_POST_M.CTGY_CD). 코드를 추가하면 DDL 주석도 같이 고칠 것 */
public enum CommunityCategory {
    FREE("자유", "💬"),
    QNA("질문/답변", "🙋"),
    DAILY("일상/공유", "🐾"),
    HEALTH("건강/케어", "🩺"),
    INFO("정보", "📌");

    private final String label;
    private final String emoji;

    CommunityCategory(String label, String emoji) {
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

    /** 모르는 코드면 null */
    public static CommunityCategory of(String code) {
        return Arrays.stream(values()).filter(c -> c.name().equals(code)).findFirst().orElse(null);
    }
}
