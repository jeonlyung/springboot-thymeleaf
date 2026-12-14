package com.project.springboot_thymeleaf.biz.market.dto;

/**
 * AI 판매글 초안 (화면의 글쓰기 칸에 채워 넣을 값)
 *
 * @param price       추천가(원). 모르면 null
 * @param mock        ai-core 가 모델 없이 만든 테스트 초안인지 (AICORE_LLM_MODE=mock)
 * @param degraded    모델 장애·출력 오류로 기본 틀만 채운 것인지
 * @param requestId   ai-core 초안 ID. 글을 등록할 때 같이 보내면 ai-core 가 초안과 실제 글을 맞춰 보고 학습한다
 * @param priceMin    학습된 가격 모델의 추천 범위 하한 (없으면 null)
 * @param priceMax    추천 범위 상한
 * @param priceSource ml(등록·판매 데이터로 학습한 모델) | llm(사진을 보고 짐작) | null
 * @param ctgySource  ml | llm
 */
public record MktAiDraftResDto(String title, String cnts, String ctgyCd, Integer price,
                               boolean mock, boolean degraded,
                               String requestId, Integer priceMin, Integer priceMax,
                               String priceSource, String ctgySource) {
}
