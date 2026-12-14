package com.project.springboot_thymeleaf.biz.market;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.project.springboot_thymeleaf.biz.market.config.MarketAiProperties;
import com.project.springboot_thymeleaf.biz.market.dto.MktItemDbDto;
import com.project.springboot_thymeleaf.biz.market.dto.TradeStatus;
import com.project.springboot_thymeleaf.biz.market.service.impl.MarketAiFeedbackServiceImpl;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** 판매글 결과 → ai-core 학습 데이터 전송 (가짜 ai-core 서버 사용) */
class MarketAiFeedbackServiceTest {

    private HttpServer server;
    private final BlockingQueue<String[]> calls = new LinkedBlockingQueue<>();   // [경로, 본문, 인증]
    private final ObjectMapper om = new ObjectMapper();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/market/listings", ex -> {
            calls.add(new String[]{ex.getRequestURI().getPath(),
                    new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8),
                    ex.getRequestHeaders().getFirst("Authorization")});
            byte[] out = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private MarketAiFeedbackServiceImpl svc(boolean enabled, boolean feedback) {
        MarketAiProperties p = new MarketAiProperties();
        p.setEnabled(enabled);
        p.setFeedbackEnabled(feedback);
        p.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        p.setApiKey("svc-token");
        return new MarketAiFeedbackServiceImpl(p, WebClient.builder());
    }

    private static MktItemDbDto item(long id, String stat) {
        return MktItemDbDto.builder().itemId(id).ctgyCd("WEAR").title("니트 조끼 S").price(15000)
                .tradeStatCd(stat).sellerId("seller@test.com").build();
    }

    private JsonNode next() throws Exception {
        String[] c = calls.poll(5, TimeUnit.SECONDS);
        assertNotNull(c, "ai-core 로 보내지 않았다");
        assertEquals("Bearer svc-token", c[2]);
        JsonNode n = om.readTree(c[1]);
        ((com.fasterxml.jackson.databind.node.ObjectNode) n).put("_path", c[0]);
        return n;
    }

    @Test
    void postedWithDraftIdAndNoSellerInfo() throws Exception {
        svc(true, true).posted(item(7, "SALE"), "a1b2c3d4e5f6");
        JsonNode n = next();
        assertEquals("/v1/market/listings/events", n.get("_path").asText());
        assertEquals("posted", n.get("event").asText());
        assertEquals("7", n.get("item_id").asText());
        assertEquals("a1b2c3d4e5f6", n.get("draft_request_id").asText());
        assertEquals(15000, n.get("price").asInt());
        assertFalse(n.toString().contains("seller"));   // 판매자 정보는 보내지 않는다
    }

    @Test
    void badDraftIdIsDropped() throws Exception {
        svc(true, true).posted(item(8, "SALE"), "../../etc");
        assertFalse(next().has("draft_request_id"));
    }

    @Test
    void soldAndUnsold() throws Exception {
        var s = svc(true, true);
        s.statusChanged(item(9, "SALE"), TradeStatus.SALE, TradeStatus.SOLD);
        assertEquals("sold", next().get("event").asText());
        s.statusChanged(item(9, "SOLD"), TradeStatus.SOLD, TradeStatus.SALE);
        assertEquals("unsold", next().get("event").asText());
        s.statusChanged(item(9, "SALE"), TradeStatus.SALE, TradeStatus.RESERVED);   // 예약은 보내지 않음
        assertNull(calls.poll(500, TimeUnit.MILLISECONDS));
    }

    @Test
    void offMeansNoCall() throws Exception {
        svc(false, true).posted(item(1, "SALE"), null);
        svc(true, false).deleted(1L);
        assertEquals(0, svc(true, false).backfill(List.of(item(1, "SALE"))));
        assertNull(calls.poll(500, TimeUnit.MILLISECONDS));
    }

    @Test
    void backfillSendsSoldAsSold() throws Exception {
        int n = svc(true, true).backfill(List.of(item(1, "SALE"), item(2, "SOLD")));
        assertEquals(2, n);
        JsonNode body = next();
        assertEquals("/v1/market/listings/import", body.get("_path").asText());
        assertEquals("posted", body.get("items").get(0).get("event").asText());
        assertEquals("sold", body.get("items").get(1).get("event").asText());
    }
}
