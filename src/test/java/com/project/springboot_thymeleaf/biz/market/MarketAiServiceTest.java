package com.project.springboot_thymeleaf.biz.market;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.project.springboot_thymeleaf.biz.market.config.MarketAiProperties;
import com.project.springboot_thymeleaf.biz.market.dto.MktAiDraftResDto;
import com.project.springboot_thymeleaf.biz.market.service.MarketAiService.MarketAiException;
import com.project.springboot_thymeleaf.biz.market.service.impl.MarketAiServiceImpl;
import com.project.springboot_thymeleaf.global.web.LoginUser;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.reactive.function.client.WebClient;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** AI 판매글 초안: 켜고 끄기, 사진 검사, ai-core 호출 형식, 응답 검사, 오류 처리 (가짜 ai-core 서버 사용) */
class MarketAiServiceTest {

    private HttpServer server;
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private final AtomicReference<String> lastAuth = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String reply = "{}";
    private final LoginUser user = new LoginUser("seller@test.com", "판매자");
    private final ObjectMapper om = new ObjectMapper();

    @BeforeEach
    void startFakeAiCore() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/drafts/listing", ex -> {
            lastBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            lastAuth.set(ex.getRequestHeaders().getFirst("Authorization"));
            byte[] out = reply.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(status, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private MarketAiServiceImpl svc(boolean enabled, String key) {
        MarketAiProperties p = new MarketAiProperties();
        p.setEnabled(enabled);
        p.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/");
        p.setApiKey(key);
        p.setResponseTimeoutSeconds(5);
        p.setRateLimitPerMinute(3);
        p.setMaxImages(3);
        return new MarketAiServiceImpl(p, WebClient.builder());
    }

    @Test
    void defaultsSuitCpuModel() {
        MarketAiProperties p = new MarketAiProperties();
        assertEquals(1, p.getMaxImages());               // CPU 모델은 사진 1장에 약 50초
        assertEquals(120, p.getResponseTimeoutSeconds());
        p.setMaxImages(0);
        assertEquals(1, new MarketAiServiceImpl(p, WebClient.builder()).maxImages());   // 0 이하로 설정해도 1장
    }

    private static MultipartFile png(int w, int h) throws IOException {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return new MockMultipartFile("images", "a.png", "image/png", out.toByteArray());
    }

    @Test
    void disabledIs404AndNoCall() throws IOException {
        MarketAiServiceImpl s = svc(false, "");
        assertFalse(s.isEnabled());
        MarketAiException e = assertThrows(MarketAiException.class, () -> s.draft(List.of(png(10, 10)), "", user));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatus());
        assertNull(lastBody.get());
    }

    @Test
    void sendsShrunkJpegsWithCategoriesAndToken() throws Exception {
        reply = """
                {"title":"산책 리드줄 3m","content":"깨끗해요","category":"WALK","price":12000,"mock":false,"degraded":false}""";
        MarketAiServiceImpl s = svc(true, "svc-token");
        MktAiDraftResDto d = s.draft(List.of(png(3000, 1500), png(20, 20), png(20, 20), png(20, 20)), "  리드줄 ", user);

        assertEquals("산책 리드줄 3m", d.title());
        assertEquals("WALK", d.ctgyCd());
        assertEquals(12000, d.price());
        assertEquals("Bearer svc-token", lastAuth.get());

        JsonNode body = om.readTree(lastBody.get());
        assertEquals(3, body.get("images").size());                  // 앞에서 3장만
        String first = body.get("images").get(0).asText();
        assertTrue(first.startsWith("data:image/jpeg;base64,"));
        byte[] jpeg = java.util.Base64.getDecoder().decode(first.substring(first.indexOf(',') + 1));
        BufferedImage sent = ImageIO.read(new java.io.ByteArrayInputStream(jpeg));
        assertEquals(1024, sent.getWidth());                          // 긴 변 1024 로 줄여서
        assertEquals("리드줄", body.get("hint").asText());
        assertEquals("FOOD", body.get("categories").fieldNames().next());
        assertEquals("ETC", lastKey(body.get("categories")));        // 마지막 카테고리가 '기타' (ai-core 규칙)
    }

    private static String lastKey(JsonNode n) {
        String last = null;
        for (var it = n.fieldNames(); it.hasNext(); ) last = it.next();
        return last;
    }

    @Test
    void responseIsCheckedAgain() throws IOException {
        reply = """
                {"title":"%s","content":"설명","category":"WEAPON","price":-5,"mock":true}""".formatted("가".repeat(80));
        MktAiDraftResDto d = svc(true, "").draft(List.of(png(10, 10)), null, user);
        assertEquals(60, d.title().length());
        assertEquals("ETC", d.ctgyCd());       // 모르는 카테고리는 기타
        assertNull(d.price());                 // 음수 가격은 버림
        assertTrue(d.mock());
        assertNull(lastAuth.get());            // 키가 없으면 헤더도 안 보낸다
    }

    @Test
    void readsMlFieldsAndDraftId() throws IOException {
        reply = """
                {"request_id":"a1b2c3d4e5f6","title":"니트 조끼","content":"x","category":"WEAR","price":14000,
                 "price_range":[12000,16000],"price_source":"ml","category_source":"ml"}""";
        MktAiDraftResDto d = svc(true, "").draft(List.of(png(10, 10)), null, user);
        assertEquals("a1b2c3d4e5f6", d.requestId());
        assertEquals(12000, d.priceMin());
        assertEquals(16000, d.priceMax());
        assertEquals("ml", d.priceSource());
        assertEquals("ml", d.ctgySource());
    }

    @Test
    void dropsOddMlFields() throws IOException {
        reply = """
                {"request_id":"<script>","title":"t","content":"x","category":"WEAR","price":1000,
                 "price_range":[5000,100],"price_source":"hack","category_source":null}""";
        MktAiDraftResDto d = svc(true, "").draft(List.of(png(10, 10)), null, user);
        assertNull(d.requestId());              // 형식이 다른 ID 는 버린다 (폼으로 되돌아가는 값)
        assertNull(d.priceMin());               // 하한 > 상한 이면 범위를 버린다
        assertNull(d.priceSource());
        assertNull(d.ctgySource());
    }

    @Test
    void rejectsNonImagesAndEmpty() {
        MarketAiServiceImpl s = svc(true, "");
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(MarketAiException.class,
                () -> s.draft(List.of(), "", user)).getStatus());
        MultipartFile text = new MockMultipartFile("images", "a.png", "image/png", "hello".getBytes());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(MarketAiException.class,
                () -> s.draft(List.of(text), "", user)).getStatus());
        assertNull(lastBody.get());
    }

    @Test
    void aiCoreErrorsBecomeFriendlyMessages() throws IOException {
        MarketAiServiceImpl s = svc(true, "");
        status = 400;
        reply = "{\"detail\":\"사진은 4장까지 보낼 수 있어요.\"}";
        MarketAiException e = assertThrows(MarketAiException.class, () -> s.draft(List.of(png(10, 10)), "", user));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals("사진은 4장까지 보낼 수 있어요.", e.getMessage());

        status = 500;
        reply = "{\"detail\":\"Traceback internal\"}";
        e = assertThrows(MarketAiException.class, () -> s.draft(List.of(png(10, 10)), "", user));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, e.getStatus());
        assertFalse(e.getMessage().contains("Traceback"));          // 내부 오류는 숨긴다
    }

    @Test
    void aiCoreDownIs503() throws IOException {
        MarketAiServiceImpl s = svc(true, "");
        server.stop(0);
        MarketAiException e = assertThrows(MarketAiException.class, () -> s.draft(List.of(png(10, 10)), "", user));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, e.getStatus());
    }

    @Test
    void rateLimitedPerUser() throws IOException {
        reply = "{\"title\":\"t\",\"content\":\"c\",\"category\":\"TOY\"}";
        MarketAiServiceImpl s = svc(true, "");
        for (int i = 0; i < 3; i++) s.draft(List.of(png(10, 10)), "", user);
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, assertThrows(MarketAiException.class,
                () -> s.draft(List.of(png(10, 10)), "", user)).getStatus());
        s.draft(List.of(png(10, 10)), "", new LoginUser("other@test.com", "다른사람"));   // 다른 사람은 별도
    }
}
