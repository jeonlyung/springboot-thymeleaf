package com.project.springboot_thymeleaf.biz.compare.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * AI 답변 비교(ChatHub 방식) 설정. prefix = compare
 *
 * 같은 질문을 여러 LLM 에 동시에 보내고 답을 나란히 보여 준다.
 * 화면의 패널 하나 = (연결 대상 target + 모델). 같은 대상의 다른 모델끼리도 비교할 수 있다.
 *
 * 외부 LLM 은 "키만 넣으면 동작"하도록 설계했다.
 *   키가 들어오면 서버가 그 회사의 모델 목록 API 를 직접 조회해서 쓸 수 있는 모델을 화면 드롭다운에 채운다.
 *   그래서 모델명이 바뀌어도 코드·설정을 고칠 필요가 없다. (목록 조회가 안 되면 preferred-models 로 대신 동작)
 * API 키는 yml 에 적지 말고 환경변수로만 넣는다.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "compare")
public class CompareProperties {

    private boolean enabled = true;
    /** 한 화면에 띄울 수 있는 최대 패널 수 */
    private int maxPanels = 4;
    /** 질문 최대 글자 수 */
    private int maxQuestionLength = 2000;
    /** 패널별로 모델에 보내는 최근 대화 메시지 수 (이번 질문 포함) */
    private int maxHistory = 10;
    private int maxTokens = 1024;
    private int connectTimeoutMs = 3000;
    /** 이 시간(초) 동안 다음 글자가 안 오면 그 패널만 시간 초과로 끝낸다 */
    private int responseTimeoutSeconds = 120;
    /** 모델 목록을 다시 조회하는 주기(분). 목록 API 를 매번 부르지 않으려고 캐시한다 */
    private int modelCacheMinutes = 10;
    /**
     * 사용자당 분당 비교 요청 수.
     * 한 번 비교에 패널 수만큼(최대 4번) 외부 API 가 불리므로 챗봇보다 낮게 잡았다.
     */
    private int rateLimitPerMinute = 10;
    /** 모든 패널에 똑같이 붙이는 system 프롬프트. 조건이 같아야 비교가 공정하다 */
    private String systemPrompt = """
            당신은 업무를 돕는 AI 어시스턴트입니다.
            - 한국어로 정확하고 간결하게 답하세요.
            - 모르는 내용은 추측하지 말고 모른다고 답하세요.
            """;
    private List<Target> targets = new ArrayList<>();

    /** 연결 대상 1개 (= 사이드바의 그룹 1개. 예: OpenAI, Claude) */
    @Getter
    @Setter
    public static class Target {
        /** 화면/요청에서 쓰는 식별자. 영문 소문자·숫자·-·_ 만 */
        private String id;
        /** 화면에 보이는 이름 */
        private String name;
        /**
         * 연결 방식.
         *   openai : OpenAI 호환 API. OpenAI, Gemini(OpenAI 호환 주소), ai-serving, vLLM, Ollama 모두 이걸로 붙는다.
         *   claude : Anthropic API.
         */
        private String provider = "openai";
        /** API 주소. openai 는 끝의 /v1 까지, claude 는 비우면 https://api.anthropic.com */
        private String baseUrl = "";
        private String apiKey = "";
        /** 키를 넣을 환경변수 이름. 화면에 "이 변수에 키를 넣으세요" 안내용 (값이 아니라 이름) */
        private String keyEnv = "";
        /** 화면 아이콘 색 */
        private String color = "#8A94A6";
        /** 기본 모델. 비우면 목록에서 preferred-models 순서로 자동 선택 */
        private String model = "";
        /** 기본으로 고를 모델 우선순위. 모델 목록 조회가 안 될 때는 이 목록을 그대로 쓴다 */
        private List<String> preferredModels = new ArrayList<>();
        /** 모델 목록 API 를 조회할지. false 면 preferred-models 만 쓴다 */
        private boolean discover = true;
        /** 목록에서 남길 모델 id 정규식 (대소문자 무시). 비우면 전부 */
        private String modelInclude = "";
        /** 목록에서 뺄 모델 id 정규식. 임베딩·음성·이미지 모델 같은 채팅이 안 되는 모델을 거른다 */
        private String modelExclude = "";
        /** null 이면 temperature 를 보내지 않는다(기본값만 허용하는 모델이 있어서). openai 방식에만 적용, claude 는 무시 */
        private Double temperature;
        /** 최대 토큰 필드 이름. OpenAI 최신 모델은 max_completion_tokens 를 요구한다 */
        private String maxTokensField = "max_tokens";
        private boolean enabled = true;

        public boolean isClaude() {
            return "claude".equalsIgnoreCase(provider);
        }

        /** 설정만 보고 판단한 호출 불가 이유. 가능하면 null. 화면에 그대로 보여 준다(키 값은 절대 넣지 말 것) */
        public String unavailableReason() {
            if (!enabled) return "비활성화됨";
            if (isClaude()) {
                return isBlank(apiKey) ? "API 키 미설정" : null;
            }
            if (isBlank(baseUrl)) return "주소 미설정";
            // 외부(https) API 는 키가 없으면 어차피 401 이라 미리 막는다. 사내 http 서버(ai-serving 등)는 키 없이도 허용
            if (baseUrl.startsWith("https://") && isBlank(apiKey)) return "API 키 미설정";
            return null;
        }

        static boolean isBlank(String s) {
            return s == null || s.isBlank();
        }
    }
}
