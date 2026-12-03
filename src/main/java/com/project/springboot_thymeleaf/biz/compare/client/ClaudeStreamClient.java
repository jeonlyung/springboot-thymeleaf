package com.project.springboot_thymeleaf.biz.compare.client;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.http.StreamResponse;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.RawMessageStreamEvent;
import com.anthropic.models.messages.ThinkingConfigDisabled;
import com.fasterxml.jackson.databind.JsonNode;
import com.project.springboot_thymeleaf.biz.compare.config.CompareProperties;
import com.project.springboot_thymeleaf.biz.compare.dto.CompareMessageDto;
import io.netty.channel.ChannelOption;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.netty.http.client.HttpClient;

import java.util.List;

/**
 * Claude(Anthropic API) 클라이언트.
 *   답변 스트림 : Anthropic SDK (챗봇 ChatbotServiceImpl.streamClaude 와 같은 방식)
 *   모델 목록   : GET {baseUrl}/v1/models (SDK 대신 WebClient — 다른 대상과 같은 방식으로 테스트하려고)
 */
public class ClaudeStreamClient implements LlmStreamClient {

    static final String DEFAULT_BASE_URL = "https://api.anthropic.com";
    static final String API_VERSION = "2023-06-01";

    private final int maxTokens;
    private final AnthropicClient claude;
    private final WebClient http;

    public ClaudeStreamClient(CompareProperties.Target target, int maxTokens, int connectTimeoutMs,
                              WebClient.Builder builder) {
        this.maxTokens = maxTokens;
        String base = target.getBaseUrl() == null || target.getBaseUrl().isBlank()
                ? DEFAULT_BASE_URL : OpenAiCompatStreamClient.stripSlash(target.getBaseUrl());
        AnthropicOkHttpClient.Builder sdk = AnthropicOkHttpClient.builder().apiKey(target.getApiKey());
        if (!DEFAULT_BASE_URL.equals(base)) {
            sdk.baseUrl(base);
        }
        this.claude = sdk.build();
        this.http = builder.clone()
                .baseUrl(base)
                .clientConnector(new ReactorClientHttpConnector(
                        HttpClient.create().option(ChannelOption.CONNECT_TIMEOUT_MILLIS, connectTimeoutMs)))
                .defaultHeader("x-api-key", target.getApiKey())
                .defaultHeader("anthropic-version", API_VERSION)
                .build();
    }

    /**
     * 요청 구성. OpenAI 형식과 다른 점:
     *  - system 프롬프트가 별도 필드다.
     *  - temperature 는 보내지 않는다. 지금 쓰는 SDK(anthropic-java 3.3.0)에 해당 옵션이 없어서
     *    compare.targets[].temperature 를 적어도 Claude 대상에는 적용되지 않는다.
     *  - thinking 은 끈다. 켜면 첫 글자가 늦게 나와 다른 모델과 속도 비교가 불공정해지고 토큰도 더 쓴다.
     */
    public MessageCreateParams buildParams(String model, String systemPrompt, List<CompareMessageDto> messages) {
        MessageCreateParams.Builder b = MessageCreateParams.builder()
                .model(model)
                .maxTokens((long) maxTokens)
                .system(systemPrompt)
                .thinking(ThinkingConfigDisabled.builder().build());
        for (CompareMessageDto m : messages) {
            if ("assistant".equals(m.getRole())) {
                b.addAssistantMessage(m.getContent());
            } else {
                b.addUserMessage(m.getContent());
            }
        }
        return b.build();
    }

    @Override
    public Flux<String> stream(String model, String systemPrompt, List<CompareMessageDto> messages) {
        return Flux.<String>create(sink -> {
                    StreamResponse<RawMessageStreamEvent> res =
                            claude.messages().createStreaming(buildParams(model, systemPrompt, messages));
                    // 사용자가 중지하거나 페이지를 떠나면 Claude 스트림도 닫는다. 안 닫으면 아무도 안 보는 답에 토큰이 나간다
                    sink.onDispose(res::close);
                    try {
                        res.stream().forEach(ev -> ev.contentBlockDelta()
                                .flatMap(d -> d.delta().text())
                                .ifPresent(t -> sink.next(t.text())));
                        sink.complete();
                    } catch (Exception e) {
                        sink.error(e);
                    }
                })
                .subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Mono<List<String>> listModels() {
        return http.get()
                .uri("/v1/models?limit=100")
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .map(OpenAiCompatStreamClient::ids);
    }
}
