package com.project.springboot_thymeleaf.global.security;

import com.project.springboot_thymeleaf.global.security.handler.OAuth2AuthenticationSuccessHandler;
import com.project.springboot_thymeleaf.global.security.jwt.JwtTokenProvider;
import com.project.springboot_thymeleaf.global.security.jwt.RefreshTokenService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/** 로그인 쿠키: HttpOnly + SameSite=Lax 명시, Secure 는 설정(COOKIE_SECURE)대로 */
class LoginCookieTest {

    private Cookie issue(boolean secure) throws Exception {
        SecurityProperties props = new SecurityProperties();
        props.setCookieSecure(secure);
        OAuth2AuthenticationSuccessHandler h = new OAuth2AuthenticationSuccessHandler(
                mock(JwtTokenProvider.class), mock(RefreshTokenService.class), props);
        Method m = OAuth2AuthenticationSuccessHandler.class.getDeclaredMethod("addTokenCookie",
                jakarta.servlet.http.HttpServletResponse.class, String.class, String.class, int.class);
        m.setAccessible(true);
        MockHttpServletResponse res = new MockHttpServletResponse();
        m.invoke(h, res, "access_token", "v", 3600);
        return res.getCookie("access_token");
    }

    @Test
    void cookieIsHttpOnlyAndSameSiteLax() throws Exception {
        Cookie c = issue(false);
        assertTrue(c.isHttpOnly());
        assertEquals("Lax", c.getAttribute("SameSite"));
        assertFalse(c.getSecure());
        assertTrue(issue(true).getSecure(), "운영에서는 COOKIE_SECURE=true 로 HTTPS 전용");
    }

    @Test
    void adminListIsCaseInsensitiveAndIgnoresBlanks() {
        SecurityProperties p = new SecurityProperties();
        p.setAdminEmails(java.util.List.of(" Admin@Test.com ", ""));
        assertTrue(p.isAdmin("admin@test.com"));
        assertFalse(p.isAdmin("user@test.com"));
        assertFalse(p.isAdmin(""));
        assertFalse(new SecurityProperties().isAdmin("admin@test.com"), "목록이 비면 관리자 없음");
    }
}
