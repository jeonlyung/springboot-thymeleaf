package com.project.springboot_thymeleaf.biz.market.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

/** 상품 등록/수정 폼 (multipart) */
@Getter
@Setter
@NoArgsConstructor
public class MktItemSaveReqDto {
    private String ctgyCd;
    private String title;
    private String cnts;
    /** 문자열로 받는다 ("15,000" 처럼 쉼표가 와도 처리) */
    private String price;
    private boolean share;
    private boolean priceOffer;
    private String regionNm;
    private List<MultipartFile> images = new ArrayList<>();
    private List<Long> keepFileIds = new ArrayList<>();
    /** AI 초안을 받아 쓴 글이면 그 초안 ID (화면이 채워 보낸다). ai-core 가 초안과 실제 글을 맞춰 학습한다 */
    private String aiDraftId;
}
