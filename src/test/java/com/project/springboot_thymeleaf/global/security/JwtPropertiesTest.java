package com.project.springboot_thymeleaf.global.security;

import com.project.springboot_thymeleaf.global.security.jwt.JwtProperties;
import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

/** JWT 서명 키 기동 검사: 키가 없거나 약하면 앱이 뜨지 않아야 한다 */
class JwtPropertiesTest {

    private static IllegalStateException fail(String secret) {
        JwtProperties p = new JwtProperties();
        p.setSecret(secret);
        return assertThrows(IllegalStateException.class, p::afterPropertiesSet);
    }

    @Test
    void missingSecretStopsStartup() {
        assertTrue(fail(null).getMessage().contains("JWT_SECRET"));
        fail("");
        fail("   ");
    }

    @Test
    void unresolvedPlaceholderStopsStartup() {
        // 환경변수가 없을 때 Spring 이 글자 그대로 넣는 경우
        fail("${JWT_SECRET}");
    }

    @Test
    void shortSecretStopsStartup() {
        assertTrue(fail("a".repeat(63)).getMessage().contains("너무 짧"));
    }

    @Test
    void strongRandomSecretIsAccepted() {
        byte[] key = new byte[64];
        new SecureRandom().nextBytes(key);
        JwtProperties p = new JwtProperties();
        p.setSecret(HexFormat.of().formatHex(key));
        assertDoesNotThrow(p::afterPropertiesSet);
    }
}
