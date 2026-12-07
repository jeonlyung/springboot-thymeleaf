package com.project.springboot_thymeleaf.biz.market.web;

import com.project.springboot_thymeleaf.biz.market.dto.MktAiDraftResDto;
import com.project.springboot_thymeleaf.biz.market.service.MarketAiService;
import com.project.springboot_thymeleaf.global.web.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * 중고장터 "AI 로 판매글 쓰기". 로그인 사용자만 (SecurityConfig 기본 규칙).
 *   POST /market/ai/draft   multipart: images(여러 장), hint(선택) → JSON 초안
 * MARKET_AI_ENABLED=false 면 404.
 */
@RestController
@RequestMapping("/market/ai")
@RequiredArgsConstructor
public class MarketAiController {

    private final MarketAiService marketAiService;

    @PostMapping("/draft")
    public ResponseEntity<?> draft(@RequestParam(name = "images", required = false) List<MultipartFile> images,
                                   @RequestParam(name = "hint", required = false) String hint) {
        try {
            MktAiDraftResDto d = marketAiService.draft(images, hint, LoginUser.require());
            return ResponseEntity.ok(d);
        } catch (MarketAiService.MarketAiException e) {
            return ResponseEntity.status(e.getStatus()).body(Map.of("message", e.getMessage()));
        }
    }
}
