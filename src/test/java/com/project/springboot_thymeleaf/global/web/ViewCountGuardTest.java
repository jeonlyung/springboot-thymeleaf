package com.project.springboot_thymeleaf.global.web;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ViewCountGuardTest {

    @Test
    void countsOncePerWindowPerKey() {
        ViewCountGuard g = new ViewCountGuard();
        long t = 1_000_000L;
        assertTrue(g.shouldCount("board:1:a", t));
        assertFalse(g.shouldCount("board:1:a", t + 1000), "30분 안 재조회는 세지 않음");
        assertTrue(g.shouldCount("board:1:b", t + 1000), "다른 사람은 따로");
        assertTrue(g.shouldCount("board:2:a", t + 1000), "다른 글은 따로");
        assertTrue(g.shouldCount("board:1:a", t + ViewCountGuard.WINDOW_MS + 1), "30분 지나면 다시 셈");
    }
}
