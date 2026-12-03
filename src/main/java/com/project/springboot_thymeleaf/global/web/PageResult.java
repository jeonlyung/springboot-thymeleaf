package com.project.springboot_thymeleaf.global.web;

import java.util.List;
import java.util.stream.IntStream;

/**
 * 목록 + 페이지 정보. 화면 페이지 번호는 1부터.
 *
 * @param items 이번 페이지 항목
 * @param page  현재 페이지(1부터)
 * @param size  페이지 크기
 * @param total 전체 건수
 */
public record PageResult<T>(List<T> items, int page, int size, long total) {

    /** 화면 아래 페이지 번호 줄에 보여 줄 번호 개수 */
    private static final int WINDOW = 5;

    public int totalPages() {
        return (int) Math.max(1, (total + size - 1) / size);
    }

    public boolean hasPrev() {
        return page > 1;
    }

    public boolean hasNext() {
        return page < totalPages();
    }

    /** 현재 페이지를 가운데 두고 최대 5개 (예: 3 4 [5] 6 7) */
    public List<Integer> pageNumbers() {
        int start = Math.max(1, page - WINDOW / 2);
        int end = Math.min(totalPages(), start + WINDOW - 1);
        start = Math.max(1, end - WINDOW + 1);
        return IntStream.rangeClosed(start, end).boxed().toList();
    }

    /** 요청 page 값을 1 이상으로 맞춘다 */
    public static int normalize(Integer page) {
        return page == null || page < 1 ? 1 : Math.min(page, 10_000);
    }
}
