package com.project.springboot_thymeleaf.biz.compare.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 비교 대화 메시지 1건 DTO
 * 대상(패널)마다 대화 이력이 따로 있다. 같은 질문이라도 모델마다 답이 달라서다.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CompareMessageDto {

    /** 발화자 (user | assistant). system 은 서버가 붙이므로 클라이언트가 보내도 버린다 */
    private String role;

    /** 메시지 내용 */
    private String content;
}
