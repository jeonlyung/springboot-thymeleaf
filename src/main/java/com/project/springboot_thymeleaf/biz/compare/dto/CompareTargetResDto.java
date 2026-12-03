package com.project.springboot_thymeleaf.biz.compare.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.util.List;

/**
 * 비교 대상 정보 응답 DTO
 * GET /compare/targets
 * 화면 사이드바·모델 드롭다운을 그리는 용도. API 키·주소는 절대 담지 않는다.
 */
@Getter
@AllArgsConstructor
@Builder
public class CompareTargetResDto {

    private String id;
    private String name;
    /** openai | claude */
    private String provider;
    /** 아이콘 색 */
    private String color;
    /** 키를 넣을 환경변수 이름 (사용 불가일 때 안내용) */
    private String keyEnv;
    /** 지금 호출할 수 있는지 */
    private boolean available;
    /** 호출 못 하는 이유 (available=false 일 때만) */
    private String reason;
    /** 고를 수 있는 모델 id 목록 */
    private List<String> models;
    /** 처음 선택될 모델 */
    private String defaultModel;
    /** 참고 문구 (예: 목록 조회 실패로 기본 목록 사용 중) */
    private String note;
}
