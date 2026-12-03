package com.project.springboot_thymeleaf.biz.compare.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.project.springboot_thymeleaf.biz.compare.config.CompareProperties;
import com.project.springboot_thymeleaf.biz.compare.dto.CompareChatReqDto;
import com.project.springboot_thymeleaf.biz.compare.service.CompareService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Map;

/**
 * AI 답변 비교 엔드포인트. 패키지에 ".api" 를 넣지 않는다(CustomInterceptor 가 Authorization 헤더를 요구하므로).
 * 외부 유료 API 를 부르므로 permitAll 에 넣지 않는다 → 로그인 사용자만 호출 가능.
 *
 *   GET  /compare/targets  연결 대상 + 대상별 모델 목록 · 제한값
 *   POST /compare/chat     SSE: data:{"type":"start|delta|done|error","panel":"p1",...} ... data:[DONE]
 *                          요청 자체가 잘못되면 event:error 한 건 (target 없음)
 */
@RestController
@RequestMapping("/compare")
@RequiredArgsConstructor
public class CompareController {

    private final CompareProperties props;
    private final CompareService service;
    private final ObjectMapper mapper;

    @GetMapping("/targets")
    public Map<String, Object> targets() {
        return Map.of(
                "enabled", props.isEnabled(),
                "maxPanels", props.getMaxPanels(),
                "maxQuestionLength", props.getMaxQuestionLength(),
                "targets", service.targets());
    }

    @PostMapping("/chat")
    public ResponseEntity<Flux<ServerSentEvent<String>>> chat(@RequestBody(required = false) CompareChatReqDto reqDto,
                                                              Principal principal, HttpServletRequest http) {
        if (!props.isEnabled()) {
            return error(HttpStatus.SERVICE_UNAVAILABLE, "AI 비교 기능이 꺼져 있습니다.");
        }
        String who = principal != null ? "u:" + principal.getName() : "ip:" + http.getRemoteAddr();
        if (!service.checkRateLimit(who)) {
            return error(HttpStatus.TOO_MANY_REQUESTS, "요청이 너무 많아요. 잠시 후 다시 시도해 주세요.");
        }
        CompareService.Plan plan;
        try {
            plan = service.prepare(reqDto);
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        Flux<ServerSentEvent<String>> body = service.run(plan)
                .map(ev -> ServerSentEvent.<String>builder().data(json(ev)).build())
                .concatWith(Flux.just(ServerSentEvent.<String>builder().data("[DONE]").build()));
        return sse(HttpStatus.OK, body);
    }

    /** 오류도 같은 SSE 형식(event:error)으로 보내 화면이 한 가지 파서만 쓰게 한다 */
    private ResponseEntity<Flux<ServerSentEvent<String>>> error(HttpStatus status, String msg) {
        return sse(status, Flux.just(ServerSentEvent.<String>builder()
                .event("error").data(json(Map.of("message", msg))).build()));
    }

    private ResponseEntity<Flux<ServerSentEvent<String>>> sse(HttpStatus status, Flux<ServerSentEvent<String>> body) {
        return ResponseEntity.status(status)
                // charset 명시: server.servlet.encoding.force 설정이 없는 환경에서도 한글이 깨지지 않게
                .contentType(new MediaType(MediaType.TEXT_EVENT_STREAM, StandardCharsets.UTF_8))
                .header("Cache-Control", "no-cache")
                .header("X-Accel-Buffering", "no")   // nginx 버퍼링 방지
                .body(body);
    }

    private String json(Object o) {
        try {
            return mapper.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
