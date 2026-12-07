package com.project.springboot_thymeleaf.biz.story.web;

import com.project.springboot_thymeleaf.biz.story.dto.StoryCategory;
import com.project.springboot_thymeleaf.biz.story.dto.StoryDetailResDto;
import com.project.springboot_thymeleaf.biz.story.dto.StoryListReqDto;
import com.project.springboot_thymeleaf.biz.story.dto.StorySaveReqDto;
import com.project.springboot_thymeleaf.biz.story.service.StoryService;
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
 * 댕스토리 (메뉴 "댕스토리", 블로그형). 로그인 사용자만 (SecurityConfig 기본 규칙).
 *   GET  /gallery                    목록 (?ctgy=&sort=latest|popular&q=&page=)
 *   GET  /gallery/{id}               글 보기
 *   GET  /gallery/write              글쓰기 화면      POST /gallery/write
 *   GET  /gallery/{id}/edit          수정 화면        POST /gallery/{id}/edit
 *   POST /gallery/{id}/delete        삭제
 *   POST /gallery/{id}/like          공감 토글 (JSON)
 *   POST /gallery/{id}/comments      댓글·답글 등록
 *   POST /gallery/comments/{cid}/delete  댓글 삭제
 * 메뉴·푸터 링크가 이미 /gallery 라서 경로는 그대로 쓴다.
 */
@Controller
@RequestMapping("/gallery")
@RequiredArgsConstructor
public class StoryController {

    private static final int POPULAR_SIZE = 5;

    private final StoryService storyService;

    @ModelAttribute("meId")
    public String meId() {
        return LoginUser.current().map(LoginUser::usrId).orElse(null);
    }

    @ModelAttribute("categories")
    public StoryCategory[] categories() {
        return StoryCategory.values();
    }

    @GetMapping
    public String list(@ModelAttribute("search") StoryListReqDto search, Model model) {
        model.addAttribute("result", storyService.list(search));
        model.addAttribute("popular", storyService.popular(POPULAR_SIZE));
        model.addAttribute("counts", storyService.categoryCounts());
        if (search.isShowFeatured()) {
            model.addAttribute("featured", storyService.featured());
        }
        return "story/list";
    }

    @GetMapping("/{postId}")
    public String detail(@PathVariable Long postId, Model model) {
        model.addAttribute("d", storyService.detail(postId, LoginUser.current().orElse(null)));
        return "story/detail";
    }

    @GetMapping("/write")
    public String writeForm(@RequestParam(required = false) String ctgy, Model model) {
        StorySaveReqDto form = new StorySaveReqDto();
        form.setCtgyCd(StoryCategory.of(ctgy) == null ? StoryCategory.DAILY.name() : ctgy);
        model.addAttribute("form", form);
        return "story/form";
    }

    @PostMapping("/write")
    public String write(@ModelAttribute("form") StorySaveReqDto form, Model model) {
        try {
            Long id = storyService.create(form, LoginUser.require());
            return "redirect:/gallery/" + id;
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            return "story/form";
        }
    }

    @GetMapping("/{postId}/edit")
    public String editForm(@PathVariable Long postId, Model model) {
        StoryDetailResDto d = storyService.editForm(postId, LoginUser.require());
        StorySaveReqDto form = new StorySaveReqDto();
        form.setCtgyCd(d.post().getCtgyCd());
        form.setTitle(d.post().getTitle());
        form.setDogNm(d.post().getDogNm());
        form.setCnts(d.post().getCnts());
        model.addAttribute("form", form);
        model.addAttribute("postId", postId);
        model.addAttribute("images", d.images());
        return "story/form";
    }

    @PostMapping("/{postId}/edit")
    public String edit(@PathVariable Long postId, @ModelAttribute("form") StorySaveReqDto form, Model model) {
        LoginUser user = LoginUser.require();
        try {
            storyService.update(postId, form, user);
            return "redirect:/gallery/" + postId;
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("postId", postId);
            model.addAttribute("images", storyService.editForm(postId, user).images());
            return "story/form";
        }
    }

    @PostMapping("/{postId}/delete")
    public String delete(@PathVariable Long postId, RedirectAttributes ra) {
        storyService.delete(postId, LoginUser.require());
        ra.addFlashAttribute("toast", "스토리를 삭제했어요.");
        return "redirect:/gallery";
    }

    @PostMapping("/{postId}/like")
    @ResponseBody
    public Map<String, Object> like(@PathVariable Long postId) {
        StoryService.LikeResult r = storyService.toggleLike(postId, LoginUser.require());
        return Map.of("liked", r.liked(), "likeCount", r.likeCount());
    }

    @PostMapping("/{postId}/comments")
    public String comment(@PathVariable Long postId, @RequestParam(required = false) Long parentCmntId,
                          @RequestParam String cnts, RedirectAttributes ra) {
        try {
            storyService.addComment(postId, parentCmntId, cnts, LoginUser.require());
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("toast", e.getMessage());
        }
        return "redirect:/gallery/" + postId + "#comments";
    }

    @PostMapping("/comments/{cmntId}/delete")
    public String deleteComment(@PathVariable Long cmntId) {
        Long postId = storyService.deleteComment(cmntId, LoginUser.require());
        return "redirect:/gallery/" + postId + "#comments";
    }
}
