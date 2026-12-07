package com.project.springboot_thymeleaf.biz.market.dto;

/**
 * AI 판매글 초안 (화면의 글쓰기 칸에 채워 넣을 값)
 *
 * @param price    추천가(원). 모르면 null
 * @param mock     ai-core 가 모델 없이 만든 테스트 초안인지 (AICORE_LLM_MODE=mock)
 * @param degraded 모델 장애·출력 오류로 기본 틀만 채운 것인지
 */
public record MktAiDraftResDto(String title, String cnts, String ctgyCd, Integer price,
                               boolean mock, boolean degraded) {
}
