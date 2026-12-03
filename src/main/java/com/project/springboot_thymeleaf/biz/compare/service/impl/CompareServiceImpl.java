package com.project.springboot_thymeleaf.biz.compare.service.impl;

import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.project.springboot_thymeleaf.biz.compare.client.ClaudeStreamClient;
import com.project.springboot_thymeleaf.biz.compare.client.LlmStreamClient;
import com.project.springboot_thymeleaf.biz.compare.client.OpenAiCompatStreamClient;
import com.project.springboot_thymeleaf.biz.compare.config.CompareProperties;
import com.project.springboot_thymeleaf.biz.compare.dto.CompareChatReqDto;
import com.project.springboot_thymeleaf.biz.compare.dto.CompareEventDto;
import com.project.springboot_thymeleaf.biz.compare.dto.CompareMessageDto;
import com.project.springboot_thymeleaf.biz.compare.dto.ComparePanelReqDto;
import com.project.springboot_thymeleaf.biz.compare.dto.CompareTargetResDto;
import com.project.springboot_thymeleaf.biz.compare.service.CompareService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

/**
 * AI 답변 비교 서비스.
 *
 * 흐름: 요청 검증(prepare) → 패널별 대화 정리 → 패널마다 LLM 호출을 동시에 시작(run)
 *      → 각 답변 조각에 패널 id 를 붙여 하나의 스트림으로 섞어서 내보낸다.
 *
 * "키만 넣으면 동작": 대상별 모델 목록을 그 회사의 모델 목록 API 로 조회해 쓴다(modelCacheMinutes 캐시).
 *   조회 결과에서 채팅이 안 되는 모델(임베딩·음성 등)은 model-include / model-exclude 로 거르고,
 *   preferred-models 순서로 기본 모델을 고른다. 조회가 안 되면 preferred-models 를 그대로 쓴다.
 *
 * 공정한 비교를 위해 모든 패널에 같은 system 프롬프트·최대 토큰을 쓴다.
 * 패널별로 첫 글자까지 걸린 시간(TTFT), 전체 시간, 글자 수를 재서 done 이벤트에 담는다.
 *
 * 주의: 질문·답변 내용은 로그에 남기지 않는다. 로그에는 대상 id 와 예외 종류만 찍는다.
 */
@Slf4j
@Service
public class CompareServiceImpl implements CompareService {

    private static final Set<String> ALLOWED_ROLES = Set.of("user", "assistant");
    private static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9_-]{1,32}");
    private static final Pattern MODEL_PATTERN = Pattern.compile("[A-Za-z0-9._:/@-]{1,128}");
    private static final int RATE_LIMIT_CLEANUP_THRESHOLD = 10_000;
    private static final int MAX_MODELS_PER_TARGET = 40;
    private static final Duration LIST_TIMEOUT = Duration.ofSeconds(6);
    /** 조회 실패한 목록은 짧게만 캐시해서 키를 고치면 금방 반영되게 */
    private static final long FAILED_CACHE_MS = 60_000;

    private record RateWindow(long minute, AtomicInteger count) {}

    /**
     * 대상별 모델 목록 캐시 항목.
     * blockReason 이 있으면 그 대상은 사용 불가 (예: 키 인증 실패)
     */
    record ModelCatalog(List<String> models, String defaultModel, String note, String blockReason, long expiresAt) {}

    private final CompareProperties props;
    /** 설정 순서를 유지한 대상 목록 (id → 설정). 잘못된 설정은 기동 시 걸러진다 */
    private final Map<String, CompareProperties.Target> targets = new LinkedHashMap<>();
    /** 설정상 호출 가능한 대상의 클라이언트 (id → 클라이언트) */
    private final Map<String, LlmStreamClient> clients = new LinkedHashMap<>();
    private final ConcurrentHashMap<String, ModelCatalog> catalogs = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, RateWindow> rateWindows = new ConcurrentHashMap<>();

    public CompareServiceImpl(CompareProperties props, ObjectMapper mapper, WebClient.Builder builder) {
        this.props = props;
        for (CompareProperties.Target t : props.getTargets()) {
            // 설정 실수로 앱이 안 뜨면 곤란하니, 잘못된 대상은 경고만 남기고 건너뛴다
            if (t.getId() == null || !ID_PATTERN.matcher(t.getId()).matches()) {
                log.warn("[CompareService] 잘못된 대상 id 무시: {}", t.getId());
                continue;
            }
            if (targets.containsKey(t.getId())) {
                log.warn("[CompareService] 중복 대상 id 무시: {}", t.getId());
                continue;
            }
            if (t.getName() == null || t.getName().isBlank()) {
                t.setName(t.getId());
            }
            targets.put(t.getId(), t);
            if (t.unavailableReason() == null) {
                clients.put(t.getId(), t.isClaude()
                        ? new ClaudeStreamClient(t, props.getMaxTokens(), props.getConnectTimeoutMs(), builder)
                        : new OpenAiCompatStreamClient(t, props.getMaxTokens(), props.getConnectTimeoutMs(), builder, mapper));
            } else {
                log.info("[CompareService] 대상 '{}' 사용 불가: {}", t.getId(), t.unavailableReason());
            }
        }
    }

    // ------------------------------------------------------------------
    // 대상 · 모델 목록
    // ------------------------------------------------------------------

    @Override
    public List<CompareTargetResDto> targets() {
        refreshCatalogs(clients.keySet());
        List<CompareTargetResDto> out = new ArrayList<>();
        for (CompareProperties.Target t : targets.values()) {
            String reason = t.unavailableReason();
            ModelCatalog c = reason == null ? catalogs.get(t.getId()) : null;
            if (reason == null && c == null) reason = "모델 목록을 불러오지 못함";
            if (c != null && c.blockReason() != null) reason = c.blockReason();
            out.add(CompareTargetResDto.builder()
                    .id(t.getId())
                    .name(t.getName())
                    .provider(t.isClaude() ? "claude" : "openai")
                    .color(t.getColor())
                    .keyEnv(t.getKeyEnv())
                    .available(reason == null)
                    .reason(reason)
                    .models(c == null ? List.of() : c.models())
                    .defaultModel(c == null ? null : c.defaultModel())
                    .note(c == null ? null : c.note())
                    .build());
        }
        return out;
    }

    /** 만료된 대상의 목록을 동시에 다시 조회한다 (대상이 4개여도 한 번 기다리면 끝나게) */
    private void refreshCatalogs(Set<String> ids) {
        long now = System.currentTimeMillis();
        List<String> stale = ids.stream()
                .filter(id -> {
                    ModelCatalog c = catalogs.get(id);
                    return c == null || c.expiresAt() <= now;
                })
                .toList();
        if (stale.isEmpty()) return;
        try {
            Flux.fromIterable(stale)
                    .flatMap(id -> loadCatalog(targets.get(id), clients.get(id)).doOnNext(c -> catalogs.put(id, c)))
                    .then()
                    .block(LIST_TIMEOUT.plusSeconds(2));
        } catch (Exception e) {
            log.warn("[CompareService] 모델 목록 갱신 실패: {}", e.toString());
        }
    }

    private ModelCatalog catalog(String id) {
        refreshCatalogs(Set.of(id));
        return catalogs.get(id);
    }

    Mono<ModelCatalog> loadCatalog(CompareProperties.Target t, LlmStreamClient client) {
        long ttl = Math.max(1, props.getModelCacheMinutes()) * 60_000L;
        if (!t.isDiscover()) {
            return Mono.just(fallbackCatalog(t, null, System.currentTimeMillis() + ttl));
        }
        return client.listModels()
                .timeout(LIST_TIMEOUT)
                .map(raw -> {
                    List<String> list = organize(raw, t);
                    long exp = System.currentTimeMillis() + ttl;
                    if (list.isEmpty()) {
                        return fallbackCatalog(t, "조회된 목록에 채팅 모델이 없어 기본 목록을 씁니다", exp);
                    }
                    return new ModelCatalog(list, pickDefault(list, t), null, null, exp);
                })
                .onErrorResume(e -> {
                    long exp = System.currentTimeMillis() + FAILED_CACHE_MS;
                    Integer status = statusOf(e);
                    log.warn("[CompareService] 대상 '{}' 모델 목록 조회 실패: {}", t.getId(), e.toString());
                    if (status != null && (status == 401 || status == 403)) {
                        // 키가 틀리면 답변 호출도 어차피 실패하니 사용 불가로 표시한다
                        return Mono.just(new ModelCatalog(List.of(), null, null,
                                "API 키 인증 실패 (HTTP " + status + ")", exp));
                    }
                    return Mono.just(fallbackCatalog(t, "모델 목록 조회 실패 — 기본 목록을 씁니다", exp));
                });
    }

    /** 목록 조회를 못 할 때: 설정한 model + preferred-models 로 동작 */
    ModelCatalog fallbackCatalog(CompareProperties.Target t, String note, long expiresAt) {
        LinkedHashSet<String> list = new LinkedHashSet<>();
        if (t.getModel() != null && !t.getModel().isBlank()) list.add(t.getModel().strip());
        t.getPreferredModels().stream().filter(m -> m != null && !m.isBlank()).map(String::strip).forEach(list::add);
        if (list.isEmpty()) {
            return new ModelCatalog(List.of(), null, note,
                    "사용할 모델을 알 수 없음 (model 또는 preferred-models 설정 필요)", expiresAt);
        }
        List<String> models = List.copyOf(list);
        return new ModelCatalog(models, models.get(0), note, null, expiresAt);
    }

    /**
     * 조회한 원본 목록 정리:
     *  - "models/gemini-..." 처럼 접두어가 붙은 id 는 떼어 낸다 (Gemini OpenAI 호환 주소가 이렇게 준다)
     *  - include / exclude 정규식으로 채팅 모델만 남긴다
     *  - preferred-models 를 앞에, 나머지는 이름 역순(대체로 최신 버전이 위로)
     */
    List<String> organize(List<String> raw, CompareProperties.Target t) {
        Pattern include = compile(t.getModelInclude());
        Pattern exclude = compile(t.getModelExclude());
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (String id : raw) {
            if (id == null) continue;
            String m = id.strip();
            if (m.startsWith("models/")) m = m.substring("models/".length());
            if (m.isEmpty() || !MODEL_PATTERN.matcher(m).matches()) continue;
            if (include != null && !include.matcher(m).find()) continue;
            if (exclude != null && exclude.matcher(m).find()) continue;
            set.add(m);
        }
        List<String> preferred = t.getPreferredModels();
        List<String> out = new ArrayList<>(set);
        out.sort(Comparator.<String>comparingInt(m -> {
                    int i = preferred.indexOf(m);
                    return i < 0 ? Integer.MAX_VALUE : i;
                })
                .thenComparing(Comparator.<String>reverseOrder()));
        // 설정에서 model 을 직접 지정했으면 목록에 없어도 맨 앞에 둔다 (목록 API 에 안 나오는 모델 대비)
        if (t.getModel() != null && !t.getModel().isBlank() && !out.contains(t.getModel().strip())) {
            out.add(0, t.getModel().strip());
        }
        return out.size() > MAX_MODELS_PER_TARGET ? new ArrayList<>(out.subList(0, MAX_MODELS_PER_TARGET)) : out;
    }

    static String pickDefault(List<String> models, CompareProperties.Target t) {
        if (t.getModel() != null && !t.getModel().isBlank()) return t.getModel().strip();
        for (String p : t.getPreferredModels()) {
            if (models.contains(p)) return p;
        }
        return models.get(0);
    }

    private static Pattern compile(String regex) {
        return regex == null || regex.isBlank() ? null : Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
    }

    // ------------------------------------------------------------------
    // 호출 제한
    // ------------------------------------------------------------------

    @Override
    public boolean checkRateLimit(String key) {
        return checkRateLimit(key, System.currentTimeMillis());
    }

    /** 현재 시각을 직접 넘기는 버전 (테스트용) */
    public boolean checkRateLimit(String key, long nowMillis) {
        long minute = nowMillis / 60_000;
        if (rateWindows.size() > RATE_LIMIT_CLEANUP_THRESHOLD) {
            rateWindows.values().removeIf(w -> w.minute() < minute);
        }
        RateWindow w = rateWindows.compute(key, (k, old) ->
                old == null || old.minute() != minute ? new RateWindow(minute, new AtomicInteger()) : old);
        return w.count().incrementAndGet() <= props.getRateLimitPerMinute();
    }

    // ------------------------------------------------------------------
    // 요청 검증
    // ------------------------------------------------------------------

    @Override
    public Plan prepare(CompareChatReqDto req) {
        if (req == null || req.getQuestion() == null || req.getQuestion().isBlank()) {
            throw new IllegalArgumentException("질문을 입력해 주세요.");
        }
        String question = req.getQuestion().strip();
        if (question.length() > props.getMaxQuestionLength()) {
            throw new IllegalArgumentException("질문은 " + props.getMaxQuestionLength() + "자 이하로 입력해 주세요.");
        }
        List<ComparePanelReqDto> panels = req.getPanels() == null ? List.of()
                : req.getPanels().stream().filter(p -> p != null).toList();
        if (panels.isEmpty()) {
            throw new IllegalArgumentException("비교할 패널을 하나 이상 선택해 주세요.");
        }
        if (panels.size() > props.getMaxPanels()) {
            throw new IllegalArgumentException("한 번에 " + props.getMaxPanels() + "개까지 비교할 수 있습니다.");
        }
        Set<String> seen = new HashSet<>();
        List<Lane> lanes = new ArrayList<>();
        for (ComparePanelReqDto p : panels) {
            if (p.getId() == null || !ID_PATTERN.matcher(p.getId()).matches() || !seen.add(p.getId())) {
                throw new IllegalArgumentException("패널 id 가 잘못되었습니다.");
            }
            CompareProperties.Target t = targets.get(p.getTarget());
            if (t == null) {
                throw new IllegalArgumentException("알 수 없는 대상입니다: " + p.getTarget());
            }
            if (!clients.containsKey(t.getId())) {
                throw new IllegalArgumentException(t.getName() + " 은(는) 사용할 수 없습니다: " + t.unavailableReason());
            }
            ModelCatalog c = catalog(t.getId());
            if (c != null && c.blockReason() != null) {
                throw new IllegalArgumentException(t.getName() + " 은(는) 사용할 수 없습니다: " + c.blockReason());
            }
            String model = p.getModel() == null || p.getModel().isBlank()
                    ? (c == null ? null : c.defaultModel()) : p.getModel().strip();
            if (model == null || !MODEL_PATTERN.matcher(model).matches()) {
                throw new IllegalArgumentException(t.getName() + ": 모델이 올바르지 않습니다.");
            }
            // 목록을 알면 목록 안의 모델만 허용 (아무 문자열로 외부 API 를 부르지 못하게)
            if (c != null && !c.models().isEmpty() && !c.models().contains(model)) {
                throw new IllegalArgumentException(t.getName() + ": 사용할 수 없는 모델입니다: " + model);
            }
            lanes.add(new Lane(p.getId(), t.getId(), model, buildMessages(p.getHistory(), question)));
        }
        return new Plan(lanes);
    }

    /**
     * 브라우저가 보낸 이력을 믿지 않고 정리한다. (브라우저 메모리라 조작 가능)
     *  - role 은 user / assistant 만. system 을 끼워 넣어도 버린다 (프롬프트 인젝션 방지)
     *  - 메시지가 너무 길면 자르고, 최근 maxHistory 개만 남긴다 (토큰·비용)
     *  - 같은 role 이 연달아 오면 하나로 합친다. 앞 질문이 실패해 답이 없는 경우 등에서
     *    user 가 두 번 이어지는데, 이걸 거부하는 모델이 있어서다.
     *  - 첫 메시지는 user 여야 한다 (assistant 로 시작하는 대화를 거부하는 모델이 있음)
     */
    List<CompareMessageDto> buildMessages(List<CompareMessageDto> raw, String question) {
        List<CompareMessageDto> out = new ArrayList<>();
        int maxLen = props.getMaxQuestionLength() * 4;
        if (raw != null) {
            for (CompareMessageDto m : raw) {
                if (m == null || m.getRole() == null || m.getContent() == null) continue;
                String role = m.getRole().toLowerCase();
                String content = m.getContent().strip();
                if (!ALLOWED_ROLES.contains(role) || content.isEmpty()) continue;
                if (content.length() > maxLen) content = content.substring(0, maxLen);
                appendMerged(out, role, content);
            }
        }
        appendMerged(out, "user", question);
        if (out.size() > props.getMaxHistory()) {
            out = new ArrayList<>(out.subList(out.size() - props.getMaxHistory(), out.size()));
        }
        while (!"user".equals(out.get(0).getRole())) out.remove(0);
        return out;
    }

    private static void appendMerged(List<CompareMessageDto> out, String role, String content) {
        if (!out.isEmpty() && out.get(out.size() - 1).getRole().equals(role)) {
            CompareMessageDto last = out.get(out.size() - 1);
            out.set(out.size() - 1, new CompareMessageDto(role, last.getContent() + "\n\n" + content));
        } else {
            out.add(new CompareMessageDto(role, content));
        }
    }

    // ------------------------------------------------------------------
    // 실행
    // ------------------------------------------------------------------

    @Override
    public Flux<CompareEventDto> run(Plan plan) {
        return Flux.merge(plan.lanes().stream().map(this::runLane).toList());
    }

    /** 패널 하나의 호출. 실패해도 error 이벤트 하나로 끝나고 예외를 밖으로 던지지 않는다 */
    private Flux<CompareEventDto> runLane(Lane lane) {
        String panel = lane.panelId();
        // defer: 구독하는 순간(실제 호출 시작)부터 시간을 잰다
        return Flux.defer(() -> {
            long start = System.nanoTime();
            AtomicLong ttft = new AtomicLong(-1);
            AtomicInteger chars = new AtomicInteger();
            Flux<CompareEventDto> deltas = clients.get(lane.targetId())
                    .stream(lane.model(), props.getSystemPrompt(), lane.messages())
                    .timeout(Duration.ofSeconds(props.getResponseTimeoutSeconds()))
                    .filter(s -> !s.isEmpty())
                    .map(d -> {
                        ttft.compareAndSet(-1, elapsedMs(start));
                        chars.addAndGet(d.length());
                        return CompareEventDto.delta(panel, d);
                    });
            return Flux.concat(
                            Mono.just(CompareEventDto.start(panel)),
                            deltas,
                            Mono.fromSupplier(() -> CompareEventDto.done(panel, ttft.get(), elapsedMs(start), chars.get())))
                    .onErrorResume(e -> {
                        // e.toString() 은 예외 종류/메시지만. 사용자가 입력한 내용은 들어가지 않는다
                        log.warn("[CompareService] {}/{} 호출 실패: {}", lane.targetId(), lane.model(), e.toString());
                        return Mono.just(CompareEventDto.error(panel, describe(e), elapsedMs(start)));
                    });
        });
    }

    private static Integer statusOf(Throwable e) {
        if (e instanceof WebClientResponseException w) return w.getStatusCode().value();
        if (e instanceof AnthropicServiceException a) return a.statusCode();
        return null;
    }

    /** 예외를 화면에 보여 줄 짧은 문구로. 키·응답 본문 같은 민감한 값은 넣지 않는다 */
    static String describe(Throwable e) {
        Integer status = statusOf(e);
        if (status != null) {
            return switch (status) {
                case 400 -> "요청 형식 오류 (HTTP 400) — 모델·파라미터 확인";
                case 401, 403 -> "인증 실패 (HTTP " + status + ") — API 키 확인";
                case 404 -> "모델 또는 주소를 찾을 수 없음 (HTTP 404)";
                case 429 -> "호출 한도 초과 (HTTP 429)";
                default -> status >= 500 ? "서버 오류 (HTTP " + status + ")" : "호출 실패 (HTTP " + status + ")";
            };
        }
        if (e instanceof TimeoutException) return "응답 시간 초과";
        if (e instanceof WebClientRequestException || e instanceof AnthropicIoException) return "연결 실패 — 서버 주소·네트워크 확인";
        return "호출 실패";
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
