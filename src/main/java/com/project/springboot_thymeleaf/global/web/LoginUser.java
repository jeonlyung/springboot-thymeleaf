package com.project.springboot_thymeleaf.global.web;

import com.project.springboot_thymeleaf.biz.login.dto.CustomOAuth2User;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

/**
 * 지금 로그인한 사용자 (글쓴이·판매자·채팅 상대 판별용).
 * usrId 는 TB_USR_F.USR_ID 와 같은 값(로그인 이메일)이다. 룰렛과 같은 규칙.
 */
public record LoginUser(String usrId, String usrNm) {

    /** 로그인 안 했으면 empty */
    public static Optional<LoginUser> current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CustomOAuth2User u
                && u.getEmail() != null && !u.getEmail().isBlank()) {
            String name = u.getUsername();
            if (name == null || name.isBlank()) {
                name = u.getEmail().split("@")[0];
            }
            return Optional.of(new LoginUser(u.getEmail(), name.length() > 50 ? name.substring(0, 50) : name));
        }
        return Optional.empty();
    }

    /** 로그인 필수 기능에서 사용. 없으면 401 */
    public static LoginUser require() {
        return current().orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."));
    }

    public boolean is(String usrId) {
        return this.usrId.equals(usrId);
    }
}
