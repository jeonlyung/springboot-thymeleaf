package com.project.springboot_thymeleaf.biz.story.dto;

import java.util.Arrays;

/** 댕스토리 카테고리 (TB_STRY_POST_M.CTGY_CD). 코드를 추가하면 DDL 주석도 같이 고칠 것 */
public enum StoryCategory {
    DAILY("일상", "☀️"),
    WALK("산책·여행", "🌳"),
    FOOD("맛있는 기록", "🍖"),
    GROW("성장일기", "🌱"),
    TIP("집사 꿀팁", "💡");

    private final String label;
    private final String emoji;

    StoryCategory(String label, String emoji) {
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
    public static StoryCategory of(String code) {
        return Arrays.stream(values()).filter(c -> c.name().equals(code)).findFirst().orElse(null);
    }
}
