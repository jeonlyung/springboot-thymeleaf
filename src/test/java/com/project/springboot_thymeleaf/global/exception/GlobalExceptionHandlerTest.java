package com.project.springboot_thymeleaf.global.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 공통 예외 처리: 상태 코드가 맞고, 내부 예외 메시지가 사용자에게 나가지 않아야 한다 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    private static MockHttpServletRequest req(String accept) {
        MockHttpServletRequest r = new MockHttpServletRequest("GET", "/board");
        if (accept != null) r.addHeader("Accept", accept);
        return r;
    }

    @Test
    void missingPageIs404ErrorPageForBrowser() {
        Object out = handler.handleException(new NoResourceFoundException(HttpMethod.GET, "board"),
                req("text/html,application/xhtml+xml"), new MockHttpServletResponse());
        ModelAndView mav = assertInstanceOf(ModelAndView.class, out);
        assertEquals("error", mav.getViewName());
        assertEquals(HttpStatus.NOT_FOUND, mav.getStatus());
        assertEquals(404, mav.getModel().get("status"));
    }

    @Test
    void apiGetsJsonWithoutInternalMessage() {
        Object out = handler.handleException(new IllegalStateException("DB password=secret at com.foo.Bar"),
                req("application/json"), new MockHttpServletResponse());
        ResponseEntity<?> res = assertInstanceOf(ResponseEntity.class, out);
        assertEquals(500, res.getStatusCode().value());
        String body = String.valueOf(res.getBody());
        assertFalse(body.contains("secret"), "내부 예외 메시지가 응답에 들어가면 안 된다");
        assertEquals("일시적인 오류가 발생했습니다.", ((Map<?, ?>) res.getBody()).get("message"));
    }

    @Test
    void springErrorsKeepTheirStatus() {
        assertEquals(HttpStatus.NOT_FOUND, GlobalExceptionHandler.statusOf(new NoResourceFoundException(HttpMethod.GET, "x")));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, GlobalExceptionHandler.statusOf(new RuntimeException()));
    }

    @Test
    void committedResponseIsLeftAlone() throws Exception {
        MockHttpServletResponse res = new MockHttpServletResponse();
        res.flushBuffer();   // 스트리밍 중 이미 응답이 나간 상태
        assertNull(handler.handleException(new RuntimeException(), req("text/html"), res));
    }
}
