package com.project.springboot_thymeleaf.biz.community.web;

import com.project.springboot_thymeleaf.biz.community.dto.CmntListReqDto;
import com.project.springboot_thymeleaf.biz.community.dto.CmntPostDetailResDto;
import com.project.springboot_thymeleaf.biz.community.dto.CmntPostSaveReqDto;
import com.project.springboot_thymeleaf.biz.community.dto.CommunityCategory;
import com.project.springboot_thymeleaf.biz.community.service.CommunityService;
import com.project.springboot_thymeleaf.global.web.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Map;

/**
 * 커뮤니티 (메뉴 "커뮤니티"). 로그인 사용자만 (SecurityConfig 기본 규칙).
 *   GET  /board                    목록 (?ctgy=&field=&q=&page=)
 *   GET  /board/{id}               상세
 *   GET  /board/write              글쓰기 화면      POST /board/write
 *   GET  /board/{id}/edit          수정 화면        POST /board/{id}/edit
 *   POST /board/{id}/delete        삭제
 *   POST /board/{id}/like          좋아요 토글 (JSON)
 *   POST /board/{id}/comments      댓글·답글 등록 (parentCmntId 있으면 답글)
 *   POST /board/comments/{cid}/delete  댓글 삭제
 * 패키지에 ".api" 를 넣지 않는다(CustomInterceptor 가 Authorization 헤더를 요구).
 */
@Controller
@RequestMapping("/board")
@RequiredArgsConstructor
public class CommunityController {

    private final CommunityService communityService;

    /** 화면에서 "내 글/내 댓글" 판별용 (수정·삭제 버튼 표시) */
    @ModelAttribute("meId")
    public String meId() {
        return LoginUser.current().map(LoginUser::usrId).orElse(null);
    }

    @ModelAttribute("categories")
    public CommunityCategory[] categories() {
        return CommunityCategory.values();
    }

    @GetMapping
    public String list(@ModelAttribute("search") CmntListReqDto search, Model model) {
        model.addAttribute("result", communityService.list(search));
        if (search.getPageNo() == 1 && !search.isFiltered()) {
            model.addAttribute("notices", communityService.notices());
        }
        return "community/list";
    }

    @GetMapping("/{postId}")
    public String detail(@PathVariable Long postId, Model model) {
        model.addAttribute("d", communityService.detail(postId, LoginUser.current().orElse(null)));
        return "community/detail";
    }

    @GetMapping("/write")
    public String writeForm(@RequestParam(required = false) String ctgy, Model model) {
        CmntPostSaveReqDto form = new CmntPostSaveReqDto();
        form.setCtgyCd(CommunityCategory.of(ctgy) == null ? CommunityCategory.FREE.name() : ctgy);
        model.addAttribute("form", form);
        return "community/form";
    }

    @PostMapping("/write")
    public String write(@ModelAttribute("form") CmntPostSaveReqDto form, Model model) {
        try {
            Long id = communityService.create(form, LoginUser.require());
            return "redirect:/board/" + id;
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            return "community/form";
        }
    }

    @GetMapping("/{postId}/edit")
    public String editForm(@PathVariable Long postId, Model model) {
        CmntPostDetailResDto d = communityService.editForm(postId, LoginUser.require());
        CmntPostSaveReqDto form = new CmntPostSaveReqDto();
        form.setCtgyCd(d.post().getCtgyCd());
        form.setTitle(d.post().getTitle());
        form.setCnts(d.post().getCnts());
        model.addAttribute("form", form);
        model.addAttribute("postId", postId);
        model.addAttribute("images", d.images());
        return "community/form";
    }

    @PostMapping("/{postId}/edit")
    public String edit(@PathVariable Long postId, @ModelAttribute("form") CmntPostSaveReqDto form, Model model) {
        LoginUser user = LoginUser.require();
        try {
            communityService.update(postId, form, user);
            return "redirect:/board/" + postId;
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("postId", postId);
            model.addAttribute("images", communityService.editForm(postId, user).images());
            return "community/form";
        }
    }

    @PostMapping("/{postId}/delete")
    public String delete(@PathVariable Long postId, RedirectAttributes ra) {
        communityService.delete(postId, LoginUser.require());
        ra.addFlashAttribute("toast", "게시글을 삭제했어요.");
        return "redirect:/board";
    }

    @PostMapping("/{postId}/like")
    @ResponseBody
    public Map<String, Object> like(@PathVariable Long postId) {
        CommunityService.LikeResult r = communityService.toggleLike(postId, LoginUser.require());
        return Map.of("liked", r.liked(), "likeCount", r.likeCount());
    }

    @PostMapping("/{postId}/comments")
    public String comment(@PathVariable Long postId, @RequestParam(required = false) Long parentCmntId,
                          @RequestParam String cnts, RedirectAttributes ra) {
        try {
            communityService.addComment(postId, parentCmntId, cnts, LoginUser.require());
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("toast", e.getMessage());
        }
        return "redirect:/board/" + postId + "#comments";
    }

    @PostMapping("/comments/{cmntId}/delete")
    public String deleteComment(@PathVariable Long cmntId) {
        Long postId = communityService.deleteComment(cmntId, LoginUser.require());
        return "redirect:/board/" + postId + "#comments";
    }
}
