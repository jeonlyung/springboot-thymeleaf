package com.project.springboot_thymeleaf.biz.compare.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * 비교 질문 요청 DTO
 * POST /compare/chat
 * 대화 이력은 브라우저가 패널별로 들고 있다가 매번 같이 보낸다. 서버는 저장하지 않는다.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CompareChatReqDto {

    /** 이번 질문 (모든 패널에 같은 질문) */
    private String question;

    /** 질문을 보낼 패널 목록 */
    private List<ComparePanelReqDto> panels;
}
