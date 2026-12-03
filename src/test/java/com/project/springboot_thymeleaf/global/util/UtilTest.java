package com.project.springboot_thymeleaf.global.util;

import com.project.springboot_thymeleaf.global.web.PageResult;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UtilTest {

    @Test
    void timeAgo() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 3, 12, 0);
        assertEquals("방금 전", TimeAgo.of(now.minusSeconds(30), now));
        assertEquals("5분 전", TimeAgo.of(now.minusMinutes(5), now));
        assertEquals("3시간 전", TimeAgo.of(now.minusHours(3), now));
        assertEquals("2일 전", TimeAgo.of(now.minusDays(2), now));
        assertEquals("2026.11.01", TimeAgo.of(LocalDateTime.of(2026, 11, 1, 9, 0), now));
        assertEquals("", TimeAgo.of(null, now));
    }

    @Test
    void likeEscapeKeepsWildcardsLiteral() {
        assertEquals("100!%", LikeEscape.of("100%"));
        assertEquals("a!_b!!c", LikeEscape.of("a_b!c"));
        assertNull(LikeEscape.of("   "));
        assertEquals(50, LikeEscape.of("x".repeat(80)).length());
    }

    @Test
    void pageNumbers() {
        PageResult<String> p = new PageResult<>(List.of(), 7, 15, 300);   // 20페이지
        assertEquals(20, p.totalPages());
        assertEquals(List.of(5, 6, 7, 8, 9), p.pageNumbers());
        assertEquals(List.of(1), new PageResult<>(List.of(), 1, 15, 0).pageNumbers());
        assertEquals(List.of(16, 17, 18, 19, 20), new PageResult<>(List.of(), 20, 15, 300).pageNumbers());
        assertEquals(1, PageResult.normalize(-3));
    }
}
