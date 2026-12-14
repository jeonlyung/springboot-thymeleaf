package com.project.springboot_thymeleaf.biz.market.service.impl;

import com.project.springboot_thymeleaf.biz.market.config.MarketAiProperties;
import com.project.springboot_thymeleaf.biz.market.dto.MktItemDbDto;
import com.project.springboot_thymeleaf.biz.market.dto.TradeStatus;
import com.project.springboot_thymeleaf.biz.market.service.MarketAiFeedbackService;
import io.netty.channel.ChannelOption;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class MarketAiFeedbackServiceImpl implements MarketAiFeedbackService {

    static final int BATCH = 1000;
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private final MarketAiProperties props;
    private final WebClient client;

    public MarketAiFeedbackServiceImpl(MarketAiProperties props, WebClient.Builder builder) {
        this.props = props;
        HttpClient http = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, props.getConnectTimeoutMs())
                .responseTimeout(TIMEOUT);
        WebClient.Builder b = builder.clone()
                .baseUrl(props.getBaseUrl() == null ? "" : props.getBaseUrl().replaceAll("/+$", ""))
                .clientConnector(new ReactorClientHttpConnector(http))
                .codecs(c -> c.defaultCodecs().maxInMemorySize(4 * 1024 * 1024));
        if (props.getApiKey() != null && !props.getApiKey().isBlank()) {
            b.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.getApiKey());
        }
        this.client = b.build();
    }

    boolean on() {
        return props.isEnabled() && props.isFeedbackEnabled();
    }

    @Override
    public void posted(MktItemDbDto item, String aiDraftId) {
        Map<String, Object> e = event("posted", item);
        if (aiDraftId != null && MarketAiServiceImpl.DRAFT_ID.matcher(aiDraftId).matches()) {
            e.put("draft_request_id", aiDraftId);
        }
        sendAfterCommit("/v1/market/listings/events", e);
    }

    @Override
    public void updated(MktItemDbDto item) {
        sendAfterCommit("/v1/market/listings/events", event("updated", item));
    }

    @Override
    public void statusChanged(MktItemDbDto item, TradeStatus before, TradeStatus after) {
        if (after == TradeStatus.SOLD && before != TradeStatus.SOLD) {
            sendAfterCommit("/v1/market/listings/events", event("sold", item));
        } else if (before == TradeStatus.SOLD && after != TradeStatus.SOLD) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("event", "unsold");
            e.put("item_id", String.valueOf(item.getItemId()));
            sendAfterCommit("/v1/market/listings/events", e);
        }
    }

    @Override
    public void deleted(Long itemId) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("event", "deleted");
        e.put("item_id", String.valueOf(itemId));
        sendAfterCommit("/v1/market/listings/events", e);
    }

    @Override
    public int backfill(List<MktItemDbDto> items) {
        if (!on() || items.isEmpty()) {
            return 0;
        }
        int sent = 0;
        for (int i = 0; i < items.size(); i += BATCH) {
            List<Map<String, Object>> batch = new ArrayList<>();
            for (MktItemDbDto it : items.subList(i, Math.min(i + BATCH, items.size()))) {
                batch.add(event(it.isSold() ? "sold" : "posted", it));
            }
            try {
                client.post().uri("/v1/market/listings/import").contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(Map.of("items", batch)).retrieve().toBodilessEntity().block(TIMEOUT);
                sent += batch.size();
            } catch (RuntimeException ex) {
                log.warn("ai-core 학습 데이터 보내기 실패 ({}건 중 {}건 보냄): {}", items.size(), sent, ex.toString());
                break;
            }
        }
        return sent;
    }

    // ------------------------------------------------------------------

    static Map<String, Object> event(String type, MktItemDbDto item) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("event", type);
        e.put("item_id", String.valueOf(item.getItemId()));
        e.put("category", item.getCtgyCd());
        e.put("title", item.getTitle());
        e.put("price", Math.max(item.getPrice(), 0));
        return e;
    }

    /** DB 저장이 확정된 뒤에만 보낸다 (롤백된 글이 학습 데이터로 가지 않게) */
    void sendAfterCommit(String uri, Map<String, Object> body) {
        if (!on()) {
            return;
        }
        Runnable send = () -> client.post().uri(uri).contentType(MediaType.APPLICATION_JSON).bodyValue(body)
                .retrieve().toBodilessEntity().timeout(TIMEOUT)
                .subscribe(ok -> { }, ex -> log.info("ai-core 판매글 결과 전송 실패 ({}): {}", body.get("event"), ex.toString()));
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }
}
