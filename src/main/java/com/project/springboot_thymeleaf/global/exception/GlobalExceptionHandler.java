package com.project.springboot_thymeleaf.global.exception;

import jakarta.security.auth.message.AuthException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.ModelAndView;

import java.util.Map;

/**
 * 공통 예외 처리.
 *
 *  - 상태 코드를 제대로 돌려준다. 없는 페이지는 404, 잘못된 요청은 400 등
 *    (Spring 예외는 ErrorResponse 로 자기 상태 코드를 알고 있다. 예전엔 전부 500 이었다)
 *  - 화면 요청(Accept: text/html)이면 에러 페이지(templates/error.html), 그 외(API)는 JSON
 *  - 내부 예외 메시지는 사용자에게 보내지 않는다. 클래스명·경로 같은 서버 내부 정보가 새기 때문.
 *    원인은 서버 로그에서만 확인한다.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(AuthException.class)
    public Object handleAuthException(AuthException e, HttpServletRequest request, HttpServletResponse response) {
        log.warn("인증 오류: {} {}", request.getMethod(), request.getRequestURI());
        return respond(HttpStatus.UNAUTHORIZED, "인증이 필요합니다.", request, response);
    }

    @ExceptionHandler(Exception.class)
    public Object handleException(Exception e, HttpServletRequest request, HttpServletResponse response) {
        HttpStatus status = statusOf(e);
        if (status.is5xxServerError()) {
            log.error("처리 중 오류: {} {}", request.getMethod(), request.getRequestURI(), e);
        } else {
            log.debug("요청 오류 {}: {} {} ({})", status.value(), request.getMethod(), request.getRequestURI(), e.getClass().getSimpleName());
        }
        String message = switch (status) {
            case NOT_FOUND -> "요청한 페이지를 찾을 수 없습니다.";
            case BAD_REQUEST -> "요청 형식이 올바르지 않습니다.";
            case METHOD_NOT_ALLOWED -> "지원하지 않는 요청 방식입니다.";
            default -> status.is4xxClientError() ? "요청을 처리할 수 없습니다." : "일시적인 오류가 발생했습니다.";
        };
        return respond(status, message, request, response);
    }

    static HttpStatus statusOf(Exception e) {
        if (e instanceof ErrorResponse er) {
            HttpStatus s = HttpStatus.resolve(er.getStatusCode().value());
            if (s != null) return s;
        }
        return HttpStatus.INTERNAL_SERVER_ERROR;
    }

    private Object respond(HttpStatus status, String message, HttpServletRequest request, HttpServletResponse response) {
        // 스트리밍(SSE) 도중 연결이 끊긴 경우 등 이미 응답이 나간 뒤면 더 쓸 수 없다
        if (response.isCommitted()) {
            return null;
        }
        String accept = request.getHeader("Accept");
        if (accept != null && accept.contains(MediaType.TEXT_HTML_VALUE)) {
            ModelAndView mav = new ModelAndView("error");
            mav.setStatus(status);
            mav.addObject("status", status.value());
            return mav;
        }
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("status", status.value(), "message", message));
    }
}
