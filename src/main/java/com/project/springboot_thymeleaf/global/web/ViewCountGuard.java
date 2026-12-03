package com.project.springboot_thymeleaf.global.web;

import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 조회 수 중복 방지: 같은 사람이 같은 글을 WINDOW 안에 다시 열면(새로고침, 댓글 쓰고 돌아오기 등) 세지 않는다.
 * 서버 메모리에만 두므로 서버를 여러 대로 늘리면 대수만큼 더 셀 수 있다(그땐 Redis 로 옮길 것).
 */
@Component
public class ViewCountGuard {

    static final long WINDOW_MS = 30 * 60 * 1000L;
    private static final int CLEANUP_THRESHOLD = 50_000;

    private final ConcurrentHashMap<String, Long> lastSeen = new ConcurrentHashMap<>();

    /** 이번 조회를 셀지. key 예: "board:12:user@x.com" */
    public boolean shouldCount(String key) {
        return shouldCount(key, System.currentTimeMillis());
    }

    boolean shouldCount(String key, long now) {
        if (lastSeen.size() > CLEANUP_THRESHOLD) {
            lastSeen.values().removeIf(t -> now - t > WINDOW_MS);
        }
        boolean[] counted = {false};
        lastSeen.compute(key, (k, prev) -> {
            if (prev == null || now - prev > WINDOW_MS) {
                counted[0] = true;
                return now;
            }
            return prev;
        });
        return counted[0];
    }
}
