package com.project.springboot_thymeleaf.global.util;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** "방금 전 / 5분 전 / 3시간 전 / 2일 전 / 2026.12.03" 형식의 상대 시간 (당근·커뮤니티 목록 표시용) */
public final class TimeAgo {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm");

    private TimeAgo() {
    }

    public static String of(LocalDateTime at) {
        return of(at, LocalDateTime.now());
    }

    public static String of(LocalDateTime at, LocalDateTime now) {
        if (at == null) return "";
        long sec = Duration.between(at, now).getSeconds();
        if (sec < 60) return "방금 전";
        if (sec < 3600) return (sec / 60) + "분 전";
        if (sec < 86400) return (sec / 3600) + "시간 전";
        if (sec < 86400L * 7) return (sec / 86400) + "일 전";
        return at.format(DATE);
    }

    public static String dateTime(LocalDateTime at) {
        return at == null ? "" : at.format(DATE_TIME);
    }

    /** 채팅 말풍선 옆 시각 (오늘이면 시:분, 아니면 월.일 시:분) */
    public static String chatTime(LocalDateTime at, LocalDateTime now) {
        if (at == null) return "";
        if (at.toLocalDate().equals(now.toLocalDate())) {
            return at.format(DateTimeFormatter.ofPattern("a h:mm").withLocale(java.util.Locale.KOREAN));
        }
        return at.format(DateTimeFormatter.ofPattern("M.d a h:mm").withLocale(java.util.Locale.KOREAN));
    }
}
