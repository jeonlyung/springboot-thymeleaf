package com.project.springboot_thymeleaf.biz.market.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 중고장터 "AI 로 판매글 쓰기" ↔ ai-core 연동 설정. prefix = market.ai
 *
 * 켜고 끄기는 MARKET_AI_ENABLED 하나로 한다.
 *   false : 글쓰기 화면에 AI 버튼이 안 보이고 /market/ai/draft 는 404
 *   true  : ai-core(/v1/drafts/listing)에 사진을 보내 제목·설명·카테고리·가격 초안을 받는다
 *           + 글 등록·판매 결과를 ai-core 에 알려 추천 가격·카테고리 모델을 학습시킨다 (feedbackEnabled)
 * 실제 모델을 붙이는 건 ai-core 쪽 설정(AICORE_LLM_MODE=openai, AICORE_MODEL_VISION)이라 여기서는 바꿀 게 없다.
 * API 키는 코드/yml 에 두지 않고 환경변수(AI_CORE_API_KEY)로만 넣는다.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "market.ai")
public class MarketAiProperties {
    private boolean enabled = false;
    /** ai-core 주소 (끝에 /v1 없이). 예: http://localhost:8010 */
    private String baseUrl = "http://localhost:8010";
    /** ai-core 서비스 계정 토큰. 비어 있으면 Authorization 헤더를 보내지 않는다 */
    private String apiKey = "";
    /** ai-core 로 보낼 사진 수 (앞에서부터). CPU 모델은 장당 수십 초라 기본 1장 */
    private int maxImages = 1;
    /** 보내기 전에 줄이는 긴 변(px). 모델은 큰 사진이 필요 없고 전송량만 는다 */
    private int imageMaxSide = 1024;
    private int connectTimeoutMs = 3000;
    /** CPU 모델은 사진 1장에 약 50초, 처음 호출(모델 로딩)은 더 걸린다 */
    private int responseTimeoutSeconds = 120;
    /** 사용자당 분당 요청 수 */
    private int rateLimitPerMinute = 6;
    /** 글 등록·수정·판매완료·삭제 결과를 ai-core 에 보내 추천 가격·카테고리 모델을 학습시킬지 */
    private boolean feedbackEnabled = true;
    /** 기동할 때 지금 있는 글을 학습 데이터로 한 번 보낼지 (처음 연동할 때만 true) */
    private boolean backfillOnStart = false;
}
