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
 * 실제 모델을 붙이는 건 ai-core 쪽 설정(AICORE_LLM_MODE=openai, AICORE_MODEL_VISION)이라 여기서는 바꿀 게 없다.
 * API 키는 코드/yml 에 두지 않고 환경변수(AI_CORE_API_KEY)로만 넣는다.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "market.ai")
public class MarketAiProperties {
    private boolean enabled = false;
    /** ai-core 주소 (끝에 /v1 없이). 예: http://localhost:8000 */
    private String baseUrl = "http://localhost:8000";
    /** ai-core 서비스 계정 토큰. 비어 있으면 Authorization 헤더를 보내지 않는다 */
    private String apiKey = "";
    /** ai-core 로 보낼 사진 수 (앞에서부터) */
    private int maxImages = 3;
    /** 보내기 전에 줄이는 긴 변(px). 모델은 큰 사진이 필요 없고 전송량만 는다 */
    private int imageMaxSide = 1024;
    private int connectTimeoutMs = 3000;
    private int responseTimeoutSeconds = 40;
    /** 사용자당 분당 요청 수 */
    private int rateLimitPerMinute = 6;
}
