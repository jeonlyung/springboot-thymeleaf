package com.project.springboot_thymeleaf.global.security.jwt;

import lombok.Getter;
import lombok.Setter;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;

/**
 * JWT 설정 프로퍼티 (최신 방식: @ConfigurationProperties 사용)
 *
 * 서명 키(secret)는 코드·yml 에 두지 않고 환경변수 JWT_SECRET 으로만 받는다.
 * 이 키를 알면 누구나 아무 사용자의 로그인 토큰을 만들 수 있기 때문이다.
 * 키가 없거나 약하면 앱이 뜨지 않게 기동 시 검사한다(조용히 약한 키로 뜨는 것보다 안전).
 *
 * 새 키 만들기: openssl rand -hex 64
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties implements InitializingBean {

    /** HS512 서명에 필요한 최소 키 길이(바이트) */
    static final int MIN_SECRET_BYTES = 64;

    /**
     * 예전에 저장소(공개)에 올라가 있던 키들의 SHA-256. 원문은 다시 적지 않고 해시로만 막는다.
     * 공개된 키는 이미 누구나 아는 값이라 다시 쓰면 안 된다.
     */
    private static final Set<String> LEAKED_SECRET_SHA256 = Set.of(
            "bfceb77e30fb79b4c224a5f1e0baeabab9e99512212ef72d1114f6ce3f1afd62",   // application.yml 에 있던 값
            "f9cd69ebce882dedfdf7f3c5605688940e3fa537a6d741ef630b4d2da9a85cff");  // 이 클래스 기본값이던 값

    private String secret;
    private long accessTokenExpiration = 3600000; // 1시간
    private long refreshTokenExpiration = 604800000; // 7일

    @Override
    public void afterPropertiesSet() {
        validateSecret(secret);
    }

    static void validateSecret(String secret) {
        String how = " 환경변수 JWT_SECRET 에 새 키를 넣으세요. (생성: openssl rand -hex 64)";
        // 환경변수가 없으면 Spring 이 "${JWT_SECRET}" 글자를 그대로 넣는 경우가 있어서 같이 막는다
        if (secret == null || secret.isBlank() || secret.contains("${")) {
            throw new IllegalStateException("JWT 서명 키(jwt.secret)가 설정되지 않았습니다." + how);
        }
        if (secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("JWT 서명 키가 너무 짧습니다(" + MIN_SECRET_BYTES + "바이트 이상 필요)." + how);
        }
        if (LEAKED_SECRET_SHA256.contains(sha256(secret))) {
            throw new IllegalStateException("공개 저장소에 노출됐던 JWT 서명 키입니다. 다시 쓰면 안 됩니다." + how);
        }
    }

    private static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
