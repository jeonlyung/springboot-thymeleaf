package com.project.springboot_thymeleaf.global.util;

/**
 * SQL LIKE 검색어 이스케이프. 사용자가 % 나 _ 를 입력해도 글자 그대로 검색되게 한다.
 * mapper XML 에서 LIKE CONCAT('%', #{kw}, '%') ESCAPE '!' 와 함께 쓴다.
 */
public final class LikeEscape {

    private LikeEscape() {
    }

    public static String of(String keyword) {
        if (keyword == null) return null;
        String k = keyword.strip();
        if (k.isEmpty()) return null;
        if (k.length() > 50) k = k.substring(0, 50);
        return k.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
