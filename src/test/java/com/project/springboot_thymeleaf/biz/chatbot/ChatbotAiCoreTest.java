package com.project.springboot_thymeleaf.biz.chatbot;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.project.springboot_thymeleaf.biz.chatbot.config.ChatbotProperties;
import com.project.springboot_thymeleaf.biz.chatbot.dto.ChatbotMessageDto;
import com.project.springboot_thymeleaf.biz.chatbot.service.ChatbotService;
import com.project.springboot_thymeleaf.biz.chatbot.service.impl.ChatbotServiceImpl;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** provider=aicore: 가짜 ai-core(/v1/chat/stream, SSE) 로 요청 형식과 이벤트 처리를 검증한다. */
class ChatbotAiCoreTest {

    private HttpServer server;
    private final AtomicReference<String> seenBody = new AtomicReference<>();
    private final AtomicReference<String> seenAuth = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String payload = "";
    private ChatbotProperties props;
    private final ObjectMapper om = new ObjectMapper();

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/stream", ex -> {
            seenBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            seenAuth.set(ex.getRequestHeaders().getFirst("Authorization"));
            byte[] out = payload.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", status == 200 ? "text/event-stream" : "application/json");
            ex.sendResponseHeaders(status, out.length);
            try (OutputStream os = ex.getResponseBody()) { os.write(out); }
        });
        server.start();
        props = new ChatbotProperties();
        props.setProvider("aicore");
        props.setAiCoreBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/");
        props.setAiCoreApiKey("svc-token");
        props.setResponseTimeoutSeconds(5);
    }

    @AfterEach
    void stop() { server.stop(0); }

    private ChatbotServiceImpl svc() {
        return new ChatbotServiceImpl(props, om, WebClient.builder());
    }

    private static String ev(String json) {
        return "data: " + json + "\n\n";
    }

    private static final List<ChatbotMessageDto> HISTORY = List.of(
            new ChatbotMessageDto("user", "안녕"),
            new ChatbotMessageDto("assistant", "반가워요"),
            new ChatbotMessageDto("user", "룰렛 몇 번 돌려요?"));

    @Test
    void streamsTokensAndSendsQuestionHistoryWorkflow() throws Exception {
        payload = ev("{\"type\":\"step\",\"step\":{\"id\":\"route\"}}")
                + ev("{\"type\":\"token\",\"text\":\"하루에 \"}")
                + ev("{\"type\":\"token\",\"text\":\"한 번이에요\"}")
                + ev("{\"type\":\"citations\",\"citations\":[]}")
                + ev("{\"type\":\"final\",\"response\":{\"answer\":\"하루에 한 번이에요\"}}")
                + "data: [DONE]\n\n";
        List<String> parts = svc().stream(HISTORY).collectList().block();

        assertEquals(List.of("하루에 ", "한 번이에요"), parts);        // final 은 토큰이 있었으므로 다시 보내지 않음
        assertEquals("Bearer svc-token", seenAuth.get());
        JsonNode body = om.readTree(seenBody.get());
        assertEquals("룰렛 몇 번 돌려요?", body.get("question").asText());
        assertEquals("dangdang_chat", body.get("workflow").asText());
        assertEquals(2, body.get("history").size());                    // 이번 질문을 뺀 앞 대화
        assertEquals("assistant", body.get("history").get(1).get("role").asText());
        assertNull(body.get("messages"));                                // 시스템 프롬프트는 ai-core 가 맡는다
    }

    @Test
    void usesFinalAnswerWhenNoTokens() {
        // "자료 없음" 안내처럼 ai-core 가 모델을 부르지 않으면 토큰 없이 final 만 온다
        payload = ev("{\"type\":\"final\",\"response\":{\"answer\":\"그 부분은 아직 안내 자료가 없어요.\"}}") + "data: [DONE]\n\n";
        assertEquals(List.of("그 부분은 아직 안내 자료가 없어요."), svc().stream(HISTORY).collectList().block());
    }

    @Test
    void errorsBecomeUpstreamException() {
        payload = ev("{\"type\":\"error\",\"message\":\"Traceback ...\"}") + "data: [DONE]\n\n";
        assertThrows(ChatbotService.ChatUpstreamException.class, () -> svc().stream(HISTORY).collectList().block());

        status = 403;
        payload = "{\"detail\":\"실행 권한이 없습니다\"}";
        assertThrows(ChatbotService.ChatUpstreamException.class, () -> svc().stream(HISTORY).collectList().block());
    }

    @Test
    void aiCoreDownIsUpstreamException() {
        ChatbotServiceImpl s = svc();
        server.stop(0);
        assertThrows(ChatbotService.ChatUpstreamException.class, () -> s.stream(HISTORY).collectList().block());
    }
}
