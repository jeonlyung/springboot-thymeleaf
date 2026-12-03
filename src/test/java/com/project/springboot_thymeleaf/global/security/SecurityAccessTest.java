package com.project.springboot_thymeleaf.global.security;

import com.project.springboot_thymeleaf.biz.login.dto.CustomOAuth2User;
import com.project.springboot_thymeleaf.biz.login.dto.MemberDto;
import com.project.springboot_thymeleaf.global.security.jwt.JwtTokenProvider;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 전체 보안 설정 확인 (실제 필터 체인 + JWT 쿠키).
 * Redis 대시보드·actuator 는 관리자만, health 는 공개, 커뮤니티·장터는 로그인 필요, 약관류는 공개.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityAccessTest {

    static final String ADMIN = "admin@test.com";

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        byte[] key = new byte[64];
        new SecureRandom().nextBytes(key);
        r.add("jwt.secret", () -> HexFormat.of().formatHex(key));
        r.add("app.security.admin-emails", () -> ADMIN);
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    JwtTokenProvider jwt;

    private Cookie login(String email) {
        MemberDto m = MemberDto.builder().usrId(email).usrNm("사용자").provider("kakao").providerId("1").profileImg("").useYn("Y").build();
        CustomOAuth2User u = new CustomOAuth2User(m, Map.of("email", email), "email");
        String token = jwt.generateAccessToken(new UsernamePasswordAuthenticationToken(u, null, u.getAuthorities()), email, "kakao");
        return new Cookie("access_token", token);
    }

    @Test
    void redisDashboardIsAdminOnly() throws Exception {
        mvc.perform(get("/redis/dashboard")).andExpect(status().is3xxRedirection());              // 비로그인 → 로그인 화면
        mvc.perform(get("/redis/dashboard").cookie(login("user@test.com"))).andExpect(status().isForbidden());
        mvc.perform(get("/redis/api/keys").cookie(login("user@test.com"))).andExpect(status().isForbidden());
        mvc.perform(get("/redis/dashboard").cookie(login(ADMIN))).andExpect(status().isOk());
    }

    @Test
    void actuatorHealthPublicButDetailsAdminOnly() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(jsonPath("$.status").exists())
                .andExpect(jsonPath("$.components").doesNotExist());
        mvc.perform(get("/actuator/metrics").cookie(login("user@test.com"))).andExpect(status().isForbidden());
        mvc.perform(get("/actuator/health").cookie(login(ADMIN))).andExpect(jsonPath("$.components").exists());
    }

    @Test
    void communityAndMarketNeedLoginButPolicyPagesArePublic() throws Exception {
        mvc.perform(get("/board")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/market")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/files/1")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/terms").accept(MediaType.TEXT_HTML)).andExpect(status().isOk());
        mvc.perform(get("/app-download")).andExpect(status().isOk());
    }

    @Test
    void adminSeesManagementMenuOthersDoNot() throws Exception {
        mvc.perform(get("/terms").cookie(login(ADMIN)))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/redis/dashboard")));
        mvc.perform(get("/terms").cookie(login("user@test.com")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("/redis/dashboard"))));
    }
}
