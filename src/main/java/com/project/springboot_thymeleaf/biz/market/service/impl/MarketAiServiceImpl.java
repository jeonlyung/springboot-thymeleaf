package com.project.springboot_thymeleaf.biz.market.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.project.springboot_thymeleaf.biz.market.config.MarketAiProperties;
import com.project.springboot_thymeleaf.biz.market.dto.MarketCategory;
import com.project.springboot_thymeleaf.biz.market.dto.MktAiDraftResDto;
import com.project.springboot_thymeleaf.biz.market.service.MarketAiService;
import com.project.springboot_thymeleaf.global.web.LoginUser;
import io.netty.channel.ChannelOption;
import lombok.extern.slf4j.Slf4j;
import net.coobird.thumbnailator.Thumbnails;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.netty.http.client.HttpClient;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
@Service
public class MarketAiServiceImpl implements MarketAiService {

    static final int TITLE_MAX = 60;
    static final int CONTENT_MAX = 5000;
    static final int HINT_MAX = 100;
    static final long IMAGE_MAX_BYTES = 10L * 1024 * 1024;
    /** 이보다 큰 해상도는 읽기 전에 거절 (압축 폭탄 방지) */
    static final long IMAGE_MAX_PIXELS = 50_000_000L;
    private static final int RATE_CLEANUP_THRESHOLD = 5_000;

    private record RateWindow(long minute, AtomicInteger count) {}

    private final MarketAiProperties props;
    private final WebClient client;
    private final ConcurrentHashMap<String, RateWindow> rateWindows = new ConcurrentHashMap<>();

    public MarketAiServiceImpl(MarketAiProperties props, WebClient.Builder builder) {
        this.props = props;
        HttpClient http = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, props.getConnectTimeoutMs());
        WebClient.Builder b = builder.clone()
                .baseUrl(trimSlash(props.getBaseUrl()))
                .clientConnector(new ReactorClientHttpConnector(http))
                // 사진 base64 가 실린 요청이라 기본 버퍼(256KB)로는 부족할 수 있다
                .codecs(c -> c.defaultCodecs().maxInMemorySize(2 * 1024 * 1024));
        if (props.getApiKey() != null && !props.getApiKey().isBlank()) {
            b.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.getApiKey());
        }
        this.client = b.build();
    }

    @Override
    public boolean isEnabled() {
        return props.isEnabled();
    }

    @Override
    public int maxImages() {
        return Math.max(1, props.getMaxImages());
    }

    @Override
    public MktAiDraftResDto draft(List<MultipartFile> images, String hint, LoginUser user) {
        if (!props.isEnabled()) {
            throw new MarketAiException(HttpStatus.NOT_FOUND, "AI 글쓰기가 꺼져 있어요.");
        }
        if (!allow(user.usrId(), System.currentTimeMillis())) {
            throw new MarketAiException(HttpStatus.TOO_MANY_REQUESTS, "잠시 후 다시 시도해 주세요. (1분에 "
                    + props.getRateLimitPerMinute() + "번까지)");
        }
        List<String> dataUrls = toDataUrls(images);

        Map<String, String> categories = new LinkedHashMap<>();   // 마지막이 '기타' (ai-core 규칙)
        for (MarketCategory c : MarketCategory.values()) {
            categories.put(c.getCode(), c.getLabel());
        }
        String h = hint == null ? "" : hint.strip();
        Map<String, Object> body = Map.of("images", dataUrls, "categories", categories,
                "hint", h.length() > HINT_MAX ? h.substring(0, HINT_MAX) : h);

        JsonNode res;
        try {
            res = client.post().uri("/v1/drafts/listing")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block(Duration.ofSeconds(props.getResponseTimeoutSeconds()));
        } catch (WebClientResponseException e) {
            throw fromAiCoreError(e);
        } catch (RuntimeException e) {
            // 연결 실패·시간 초과. 원인은 로그에만 남긴다
            log.warn("ai-core 판매글 초안 호출 실패: {}", e.toString());
            throw new MarketAiException(HttpStatus.SERVICE_UNAVAILABLE, "AI 가 지금 응답하지 않아요. 잠시 후 다시 시도해 주세요.");
        }
        if (res == null) {
            throw new MarketAiException(HttpStatus.SERVICE_UNAVAILABLE, "AI 응답이 비어 있어요.");
        }
        return toDraft(res);
    }

    // ------------------------------------------------------------------

    /** 앞에서부터 maxImages 장을 JPEG 로 줄여 data URL 로 만든다. 이미지가 아니면 거절 */
    List<String> toDataUrls(List<MultipartFile> images) {
        List<MultipartFile> files = images == null ? List.of()
                : images.stream().filter(f -> f != null && !f.isEmpty()).limit(props.getMaxImages()).toList();
        if (files.isEmpty()) {
            throw new MarketAiException(HttpStatus.BAD_REQUEST, "사진을 먼저 1장 이상 올려 주세요.");
        }
        List<String> out = new ArrayList<>();
        for (MultipartFile f : files) {
            if (f.getSize() > IMAGE_MAX_BYTES) {
                throw new MarketAiException(HttpStatus.BAD_REQUEST, "사진 1장은 10MB 까지 쓸 수 있어요.");
            }
            out.add("data:image/jpeg;base64," + Base64.getEncoder().encodeToString(shrink(f)));
        }
        return out;
    }

    private byte[] shrink(MultipartFile f) {
        try {
            byte[] bytes = f.getBytes();
            checkDimensions(bytes);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            // 어떤 형식이든 RGB JPEG 로 바꿔 보낸다 (휴대폰 사진의 EXIF 회전도 반영된다)
            Thumbnails.of(new ByteArrayInputStream(bytes))
                    .size(props.getImageMaxSide(), props.getImageMaxSide()).keepAspectRatio(true)
                    .imageType(java.awt.image.BufferedImage.TYPE_INT_RGB)
                    .outputFormat("jpg").outputQuality(0.85).toOutputStream(out);
            return out.toByteArray();
        } catch (IOException | RuntimeException e) {
            if (e instanceof MarketAiException m) throw m;
            throw new MarketAiException(HttpStatus.BAD_REQUEST, "사진 파일(JPG, PNG, GIF, WEBP)만 쓸 수 있어요.");
        }
    }

    private static void checkDimensions(byte[] bytes) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = in == null ? null : ImageIO.getImageReaders(in);
            if (readers == null || !readers.hasNext()) {
                throw new MarketAiException(HttpStatus.BAD_REQUEST, "사진 파일(JPG, PNG, GIF, WEBP)만 쓸 수 있어요.");
            }
            ImageReader r = readers.next();
            try {
                r.setInput(in);
                if ((long) r.getWidth(0) * r.getHeight(0) > IMAGE_MAX_PIXELS) {
                    throw new MarketAiException(HttpStatus.BAD_REQUEST, "사진 해상도가 너무 커요.");
                }
            } finally {
                r.dispose();
            }
        }
    }

    /** ai-core 응답 → 화면 값. 길이·카테고리·가격을 이쪽 규칙으로 한 번 더 맞춘다 */
    static MktAiDraftResDto toDraft(JsonNode res) {
        String title = text(res, "title");
        String cnts = text(res, "content");
        MarketCategory c = MarketCategory.of(text(res, "category"));
        Integer price = price(res.get("price"));
        Integer min = null;
        Integer max = null;
        JsonNode range = res.get("price_range");
        if (range != null && range.isArray() && range.size() == 2) {
            min = price(range.get(0));
            max = price(range.get(1));
            if (min == null || max == null || min > max) {
                min = max = null;
            }
        }
        String rid = text(res, "request_id");
        return new MktAiDraftResDto(
                title.length() > TITLE_MAX ? title.substring(0, TITLE_MAX) : title,
                cnts.length() > CONTENT_MAX ? cnts.substring(0, CONTENT_MAX) : cnts,
                (c == null ? MarketCategory.ETC : c).getCode(),
                price,
                res.path("mock").asBoolean(false),
                res.path("degraded").asBoolean(false),
                DRAFT_ID.matcher(rid).matches() ? rid : null,
                min, max,
                oneOf(text(res, "price_source"), "ml", "llm"),
                oneOf(text(res, "category_source"), "ml", "llm"));
    }

    /** ai-core 초안 ID 형식 (화면 → 글 등록 폼으로 돌아오는 값이라 형식을 묶어 둔다) */
    public static final java.util.regex.Pattern DRAFT_ID = java.util.regex.Pattern.compile("^[0-9a-f]{8,32}$");

    private static Integer price(JsonNode p) {
        if (p != null && p.isNumber() && p.asLong() >= 0 && p.asLong() <= 100_000_000L) {
            return p.asInt();
        }
        return null;
    }

    private static String oneOf(String v, String... allowed) {
        for (String a : allowed) {
            if (a.equals(v)) return a;
        }
        return null;
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n.get(field);
        return v == null || v.isNull() ? "" : v.asText("").strip();
    }

    private MarketAiException fromAiCoreError(WebClientResponseException e) {
        int code = e.getStatusCode().value();
        if (code == 400) {
            // ai-core 의 입력 검사 문구는 사용자에게 보여도 되는 말이다
            String detail = "";
            try {
                JsonNode n = new com.fasterxml.jackson.databind.ObjectMapper().readTree(e.getResponseBodyAsByteArray());
                detail = text(n, "detail");
            } catch (IOException ignore) {
                // 그대로 기본 문구
            }
            return new MarketAiException(HttpStatus.BAD_REQUEST, detail.isEmpty() ? "사진을 확인해 주세요." : detail);
        }
        if (code == 401 || code == 403) {
            log.warn("ai-core 인증/권한 오류({}). AI_CORE_API_KEY 와 ai-core 의 listing_draft 권한을 확인하세요.", code);
        } else {
            log.warn("ai-core 판매글 초안 오류: HTTP {}", code);
        }
        return new MarketAiException(HttpStatus.SERVICE_UNAVAILABLE, "AI 가 지금 응답하지 않아요. 잠시 후 다시 시도해 주세요.");
    }

    boolean allow(String key, long nowMillis) {
        long minute = nowMillis / 60_000;
        if (rateWindows.size() > RATE_CLEANUP_THRESHOLD) {
            rateWindows.values().removeIf(w -> w.minute() < minute);
        }
        RateWindow w = rateWindows.compute(key, (k, old) ->
                old == null || old.minute() != minute ? new RateWindow(minute, new AtomicInteger()) : old);
        return w.count().incrementAndGet() <= props.getRateLimitPerMinute();
    }

    private static String trimSlash(String url) {
        return url == null ? "" : url.replaceAll("/+$", "");
    }
}
