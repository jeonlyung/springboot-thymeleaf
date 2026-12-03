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
}
