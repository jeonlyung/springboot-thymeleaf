package com.project.springboot_thymeleaf.biz.market.web;

import com.project.springboot_thymeleaf.biz.market.dto.MarketCategory;
import com.project.springboot_thymeleaf.biz.market.dto.MktItemDetailResDto;
import com.project.springboot_thymeleaf.biz.market.dto.MktItemSaveReqDto;
import com.project.springboot_thymeleaf.biz.market.dto.MktListReqDto;
import com.project.springboot_thymeleaf.biz.market.dto.TradeStatus;
import com.project.springboot_thymeleaf.biz.market.service.MarketAiService;
import com.project.springboot_thymeleaf.biz.market.service.MarketChatService;
import com.project.springboot_thymeleaf.biz.market.service.MarketService;
import com.project.springboot_thymeleaf.global.web.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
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
 * 중고장터 상품 (메뉴 "중고장터", 당근 방식). 로그인 사용자만 (SecurityConfig 기본 규칙).
 *   GET  /market                       목록 (?ctgy=&region=&q=&onSale=)
 *   GET  /market/more                  "더 보기" 카드 조각(HTML)
 *   GET  /market/my?tab=sell|like      나의 판매내역 / 관심목록
 *   GET  /market/items/{id}            상세
 *   GET  /market/write                 판매글 쓰기      POST /market/write
 *   GET  /market/items/{id}/edit       수정             POST /market/items/{id}/edit
 *   POST /market/items/{id}/delete     삭제
 *   POST /market/items/{id}/like       관심 토글 (JSON)
 *   POST /market/items/{id}/status     거래 상태 변경 (판매중/예약중/거래완료)
 *   POST /market/items/{id}/bump       끌어올리기 (24시간에 한 번)
 * 채팅은 MarketChatController.
 */
@Controller
@RequestMapping("/market")
@RequiredArgsConstructor
public class MarketController {

    private final MarketService marketService;
    private final MarketChatService chatService;
    private final MarketAiService marketAiService;

    /** 글쓰기 화면의 "AI 로 판매글 쓰기" 버튼 표시 여부 (MARKET_AI_ENABLED) */
    @ModelAttribute("aiEnabled")
    public boolean aiEnabled() {
        return marketAiService.isEnabled();
    }

    @ModelAttribute("aiMaxImages")
    public int aiMaxImages() {
        return marketAiService.maxImages();
    }

    /** 화면에서 "내 글/내 댓글" 판별용 (수정·삭제 버튼 표시) */
    @ModelAttribute("meId")
    public String meId() {
        return LoginUser.current().map(LoginUser::usrId).orElse(null);
    }

    @ModelAttribute("categories")
    public MarketCategory[] categories() {
        return MarketCategory.values();
    }

    @ModelAttribute("statuses")
    public TradeStatus[] statuses() {
        return TradeStatus.values();
    }

    @GetMapping
    public String list(@ModelAttribute("search") MktListReqDto search, Model model) {
        LoginUser me = LoginUser.require();
        model.addAttribute("slice", marketService.list(search));
        model.addAttribute("myRegion", marketService.lastRegion(me));
        model.addAttribute("unread", chatService.unreadTotal(me));
        model.addAttribute("tab", "home");
        return "market/list";
    }

    @GetMapping("/more")
    public String more(@ModelAttribute("search") MktListReqDto search, Model model) {
        model.addAttribute("slice", marketService.list(search));
        return "market/list :: itemCards";
    }

    @GetMapping("/my")
    public String my(@RequestParam(defaultValue = "sell") String tab, Model model) {
        LoginUser me = LoginUser.require();
        MktListReqDto req = new MktListReqDto();
        req.setLimit(100);
        if ("like".equals(tab)) {
            req.setLikedBy(me.usrId());
        } else {
            tab = "sell";
            req.setSellerId(me.usrId());
        }
        model.addAttribute("slice", marketService.list(req));
        model.addAttribute("myTab", tab);
        model.addAttribute("unread", chatService.unreadTotal(me));
        model.addAttribute("tab", "like".equals(tab) ? "like" : "sell");
        return "market/my";
    }

    @GetMapping("/items/{itemId}")
    public String detail(@PathVariable Long itemId, Model model) {
        model.addAttribute("d", marketService.detail(itemId, LoginUser.current().orElse(null)));
        return "market/detail";
    }

    @GetMapping("/write")
    public String writeForm(Model model) {
        MktItemSaveReqDto form = new MktItemSaveReqDto();
        form.setCtgyCd(MarketCategory.ETC.name());
        form.setRegionNm(marketService.lastRegion(LoginUser.require()));
        model.addAttribute("form", form);
        return "market/form";
    }

    @PostMapping("/write")
    public String write(@ModelAttribute("form") MktItemSaveReqDto form, Model model) {
        try {
            Long id = marketService.create(form, LoginUser.require());
            return "redirect:/market/items/" + id;
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            return "market/form";
        }
    }

    @GetMapping("/items/{itemId}/edit")
    public String editForm(@PathVariable Long itemId, Model model) {
        MktItemDetailResDto d = marketService.editForm(itemId, LoginUser.require());
        MktItemSaveReqDto form = new MktItemSaveReqDto();
        form.setCtgyCd(d.item().getCtgyCd());
        form.setTitle(d.item().getTitle());
        form.setCnts(d.item().getCnts());
        form.setShare(d.item().getPrice() <= 0);
        form.setPrice(d.item().getPrice() > 0 ? String.valueOf(d.item().getPrice()) : "");
        form.setPriceOffer(d.item().isPriceOffer());
        form.setRegionNm(d.item().getRegionNm());
        model.addAttribute("form", form);
        model.addAttribute("itemId", itemId);
        model.addAttribute("images", d.images());
        return "market/form";
    }

    @PostMapping("/items/{itemId}/edit")
    public String edit(@PathVariable Long itemId, @ModelAttribute("form") MktItemSaveReqDto form, Model model) {
        LoginUser me = LoginUser.require();
        try {
            marketService.update(itemId, form, me);
            return "redirect:/market/items/" + itemId;
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("itemId", itemId);
            model.addAttribute("images", marketService.editForm(itemId, me).images());
            return "market/form";
        }
    }

    @PostMapping("/items/{itemId}/delete")
    public String delete(@PathVariable Long itemId, RedirectAttributes ra) {
        marketService.delete(itemId, LoginUser.require());
        ra.addFlashAttribute("toast", "판매글을 삭제했어요.");
        return "redirect:/market/my";
    }

    @PostMapping("/items/{itemId}/like")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> like(@PathVariable Long itemId) {
        try {
            MarketService.LikeResult r = marketService.toggleLike(itemId, LoginUser.require());
            return ResponseEntity.ok(Map.of("liked", r.liked(), "likeCount", r.likeCount()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/items/{itemId}/status")
    public String status(@PathVariable Long itemId, @RequestParam String status,
                         @RequestParam(required = false) String buyerId, RedirectAttributes ra) {
        try {
            marketService.changeStatus(itemId, status, buyerId, LoginUser.require());
            TradeStatus s = TradeStatus.of(status);
            ra.addFlashAttribute("toast", "'" + (s == null ? status : s.getLabel()) + "'(으)로 바꿨어요.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("toast", e.getMessage());
        }
        return "redirect:/market/items/" + itemId;
    }

    @PostMapping("/items/{itemId}/bump")
    public String bump(@PathVariable Long itemId, RedirectAttributes ra) {
        try {
            marketService.bump(itemId, LoginUser.require());
            ra.addFlashAttribute("toast", "끌어올렸어요! 목록 맨 위에 보여요 🔝");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("toast", e.getMessage());
        }
        return "redirect:/market/items/" + itemId;
    }
}
