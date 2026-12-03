package com.project.springboot_thymeleaf.biz.compare.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.project.springboot_thymeleaf.biz.compare.config.CompareProperties;
import com.project.springboot_thymeleaf.biz.compare.dto.CompareMessageDto;
import io.netty.channel.ChannelOption;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI 호환 API 클라이언트.
 * OpenAI, Gemini(OpenAI 호환 주소), ai-serving 라우터, vLLM, Ollama 가 모두 같은 형식이라 이 하나로 붙는다.
 *   POST {baseUrl}/chat/completions  (stream)
 *   GET  {baseUrl}/models            (모델 목록)
 * 대상마다 주소·키가 달라서 대상 1개당 인스턴스 1개를 만든다.
 */
public class OpenAiCompatStreamClient implements LlmStreamClient {

    private final CompareProperties.Target target;
    private final int maxTokens;
    private final ObjectMapper mapper;
    private final WebClient client;

    public OpenAiCompatStreamClient(CompareProperties.Target target, int maxTokens, int connectTimeoutMs,
                                    WebClient.Builder builder, ObjectMapper mapper) {
        this.target = target;
        this.maxTokens = maxTokens;
        this.mapper = mapper;
        // 연결 타임아웃만 짧게: 서버가 죽어 있으면 그 패널만 빨리 실패하게
        HttpClient http = HttpClient.create().option(ChannelOption.CONNECT_TIMEOUT_MILLIS, connectTimeoutMs);
        WebClient.Builder b = builder.clone()
                .baseUrl(stripSlash(target.getBaseUrl()))
                .clientConnector(new ReactorClientHttpConnector(http));
        if (target.getApiKey() != null && !target.getApiKey().isBlank()) {
            b.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + target.getApiKey());
        }
        this.client = b.build();
    }

    /** 요청 본문. system 프롬프트는 messages 맨 앞에 넣는 게 OpenAI 형식이다 */
    public Map<String, Object> buildBody(String model, String systemPrompt, List<CompareMessageDto> messages) {
        List<Map<String, String>> msgs = new ArrayList<>();
        msgs.add(Map.of("role", "system", "content", systemPrompt));
        for (CompareMessageDto m : messages) {
            msgs.add(Map.of("role", m.getRole(), "content", m.getContent()));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", msgs);
        body.put("stream", true);
        body.put(target.getMaxTokensField(), maxTokens);
        if (target.getTemperature() != null) {
            body.put("temperature", target.getTemperature());
        }
        return body;
    }

    @Override
    public Flux<String> stream(String model, String systemPrompt, List<CompareMessageDto> messages) {
        return client.post()
                .uri("/chat/completions")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM)
                .bodyValue(buildBody(model, systemPrompt, messages))
                .retrieve()
                .bodyToFlux(String.class)                    // text/event-stream → data 페이로드 단위
                .takeWhile(data -> !"[DONE]".equals(data.strip()))
                .mapNotNull(this::extractDelta);
    }

    @Override
    public Mono<List<String>> listModels() {
        return client.get()
                .uri("/models")
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .map(OpenAiCompatStreamClient::ids);
    }

    /** {"data":[{"id":"..."}]} 형식에서 id 만 뽑는다. OpenAI·Gemini·Anthropic 이 모두 이 형식이다 */
    static List<String> ids(JsonNode root) {
        List<String> out = new ArrayList<>();
        for (JsonNode m : root.path("data")) {
            String id = m.path("id").asText("");
            if (!id.isBlank()) out.add(id);
        }
        return out;
    }

    String extractDelta(String data) {
        try {
            JsonNode content = mapper.readTree(data).path("choices").path(0).path("delta").path("content");
            return content.isTextual() ? content.asText() : null;
        } catch (Exception e) {
            return null;   // keep-alive 주석 등 JSON 이 아닌 조각은 무시
        }
    }

    static String stripSlash(String url) {
        return url != null && url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
