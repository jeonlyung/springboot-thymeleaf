package com.project.springboot_thymeleaf.global.web;

import com.project.springboot_thymeleaf.biz.login.dto.CustomOAuth2User;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;

/**
 * 상단 메뉴·사이드 메뉴(드로어)·마이페이지에 보여 줄 로그인 사용자 정보.
 *
 * 템플릿에서 ${@navUserProvider.current()} 로 부른다. 컨트롤러 모델에 넣는 방식이 아니라서
 * 에러 페이지처럼 컨트롤러를 거치지 않는 화면에서도 똑같이 동작한다.
 * 로그인 안 했으면 null.
 */
@Component("navUserProvider")
public class NavUserProvider {

    /** 화면 표시용 사용자 정보 (민감정보 없음) */
    public record NavUser(String name, String email, String provider, String providerLabel,
                          String profileImg, String initial, boolean admin) {}

    public NavUser current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return null;
        }
        String name = null, email = null, provider = null, img = null;
        Object p = auth.getPrincipal();
        if (p instanceof CustomOAuth2User u) {
            name = u.getUsername();
            email = u.getEmail();
            provider = u.getProvider();
            img = u.getProfileImg();
        } else if (p instanceof OAuth2User u) {
            name = str(u.getAttribute("name"));
            email = str(u.getAttribute("email"));
        }
        if (isBlank(name)) name = isBlank(email) ? auth.getName() : email;
        String initial = isBlank(name) ? "?" : name.substring(0, 1).toUpperCase();
        boolean admin = auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        return new NavUser(name, email, provider, providerLabel(provider), isBlank(img) ? null : img, initial, admin);
    }

    static String providerLabel(String provider) {
        if (provider == null) return null;
        return switch (provider.toLowerCase()) {
            case "google" -> "구글";
            case "kakao" -> "카카오";
            case "naver" -> "네이버";
            default -> provider;
        };
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
