package com.project.springboot_thymeleaf.biz.page.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

/**
 * 메뉴·푸터에서 링크하는 페이지들.
 *  - /mypage            로그인 사용자 정보 (로그인 필요)
 *  - 아직 만들지 않은 메뉴  "준비 중" 공통 화면. (커뮤니티는 /board, 중고장터는 /market 으로 구현됨)
 *    링크를 눌렀을 때 에러 화면이 뜨지 않게 한다.
 *    실제 기능을 만들면 여기서 해당 경로를 빼고 그 기능의 컨트롤러로 옮기면 된다.
 *
 * 공지사항·FAQ·문의·약관류는 로그인 없이 볼 수 있어야 해서 SecurityConfig 에서 permitAll 로 열어 두었다.
 */
@Controller
public class PageController {

    /** 경로 → (제목, 이모지, 설명) */
    private record ComingSoon(String title, String emoji, String description) {}

    private static final Map<String, ComingSoon> COMING_SOON = Map.of(
            "/gallery", new ComingSoon("댕스토리", "📸", "우리 댕댕이 사진과 일상을 자랑하는 공간을 준비하고 있어요."),
            "/notice", new ComingSoon("공지사항", "📢", "서비스 소식과 공지를 곧 이곳에서 알려 드릴게요."),
            "/faq", new ComingSoon("자주 묻는 질문", "❓", "자주 묻는 질문을 정리하고 있어요."),
            "/contact", new ComingSoon("문의하기", "✉️", "문의 접수 기능을 준비하고 있어요."),
            "/terms", new ComingSoon("이용약관", "📄", "이용약관을 준비하고 있어요."),
            "/privacy", new ComingSoon("개인정보처리방침", "🔒", "개인정보처리방침을 준비하고 있어요."),
            "/agreement", new ComingSoon("이용동의", "✅", "이용동의 안내를 준비하고 있어요."));

    @GetMapping("/mypage")
    public String mypage() {
        // 사용자 정보는 템플릿에서 @navUserProvider 로 읽는다 (상단 메뉴와 같은 출처)
        return "page/mypage";
    }

    @GetMapping({"/gallery", "/notice", "/faq", "/contact", "/terms", "/privacy", "/agreement"})
    public String comingSoon(HttpServletRequest request, Model model) {
        // getServletPath() 는 서블릿 매핑 방식에 따라 비어 있을 수 있어 URI 에서 컨텍스트 경로를 떼고 쓴다
        String path = request.getRequestURI().substring(request.getContextPath().length()).replaceAll("/+$", "");
        ComingSoon page = COMING_SOON.get(path);
        if (page == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        model.addAttribute("pageTitle", page.title());
        model.addAttribute("pageEmoji", page.emoji());
        model.addAttribute("pageDescription", page.description());
        return "page/coming-soon";
    }
}
