package com.project.springboot_thymeleaf.global.web;

import com.project.springboot_thymeleaf.biz.login.dto.CustomOAuth2User;
import com.project.springboot_thymeleaf.biz.login.dto.MemberDto;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 상단 메뉴·사이드 메뉴에 쓰는 로그인 사용자 정보 */
class NavUserProviderTest {

    private final NavUserProvider provider = new NavUserProvider();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void anonymousIsNull() {
        assertNull(provider.current());
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                "k", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
        assertNull(provider.current());
    }

    @Test
    void loggedInUserFromJwtPrincipal() {
        MemberDto member = MemberDto.builder().usrId("dog@example.com").usrNm("댕댕집사")
                .provider("kakao").providerId("1").profileImg("").useYn("Y").build();
        CustomOAuth2User principal = new CustomOAuth2User(member,
                Map.of("email", "dog@example.com", "name", "댕댕집사"), "email");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                principal, null, AuthorityUtils.createAuthorityList("ROLE_USER")));

        NavUserProvider.NavUser u = provider.current();
        assertEquals("댕댕집사", u.name());
        assertEquals("dog@example.com", u.email());
        assertEquals("카카오", u.providerLabel());
        assertEquals("댕", u.initial());
        assertNull(u.profileImg(), "빈 프로필 이미지는 null 로 (화면에서 첫 글자 아바타 사용)");
    }
}
