package com.project.springboot_thymeleaf.global.security;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 보안 운영 설정. prefix = app.security
 *  - adminEmails : 관리자(ROLE_ADMIN) 이메일 목록. env ADMIN_EMAILS (쉼표 구분)
 *                  토큰에 넣지 않고 요청마다 이 목록으로 판단하므로, 목록에서 빼면 바로 권한이 사라진다.
 *  - cookieSecure: 로그인 쿠키를 HTTPS 에서만 보낼지. 운영(HTTPS)에서는 반드시 true (env COOKIE_SECURE)
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.security")
public class SecurityProperties {
    private List<String> adminEmails = new ArrayList<>();
    private boolean cookieSecure = false;

    public boolean isAdmin(String email) {
        if (email == null || email.isBlank()) return false;
        return adminEmails.stream().anyMatch(a -> a != null && a.strip().equalsIgnoreCase(email.strip()));
    }
}
