package com.project.springboot_thymeleaf.biz.compare.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * 비교 요청의 패널 1개 DTO
 * 패널 = 연결 대상(target) + 모델. 같은 대상의 서로 다른 모델끼리도 비교할 수 있다.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ComparePanelReqDto {

    /** 화면의 패널 id (p1~p4). 응답 이벤트가 이 값으로 돌아온다 */
    private String id;

    /** 연결 대상 id (compare.targets[].id) */
    private String target;

    /** 모델 id. /compare/targets 가 내려준 목록 중 하나 */
    private String model;

    /** 이 패널의 지금까지 대화 (이번 질문은 빼고). 없으면 새 대화 */
    private List<CompareMessageDto> history;
}
