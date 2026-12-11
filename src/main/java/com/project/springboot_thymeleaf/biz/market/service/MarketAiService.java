package com.project.springboot_thymeleaf.biz.market.service;

import com.project.springboot_thymeleaf.biz.market.dto.MktAiDraftResDto;
import com.project.springboot_thymeleaf.global.web.LoginUser;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 사진을 보고 판매글 초안을 만든다 (ai-core /v1/drafts/listing 호출).
 * 사진은 저장하지 않고 줄여서 보내기만 한다. 글 저장은 사용자가 확인하고 "작성 완료" 를 누를 때 평소대로 한다.
 */
public interface MarketAiService {

    /** 설정(MARKET_AI_ENABLED)으로 켜져 있는지. 화면 버튼 표시용 */
    boolean isEnabled();

    /** 한 번에 AI 로 보낼 사진 수 (화면이 그만큼만 모아 보낸다) */
    int maxImages();

    /**
     * @param hint 사용자가 제목 칸에 미리 적어 둔 말 (없어도 됨)
     * @throws MarketAiException 화면에 그대로 보여 줄 문구와 HTTP 상태
     */
    MktAiDraftResDto draft(List<MultipartFile> images, String hint, LoginUser user);

    class MarketAiException extends RuntimeException {
        private final HttpStatus status;

        public MarketAiException(HttpStatus status, String message) {
            super(message);
            this.status = status;
        }

        public HttpStatus getStatus() {
            return status;
        }
    }
}
