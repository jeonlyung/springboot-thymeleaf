package com.project.springboot_thymeleaf.biz.compare.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 비교 스트림 이벤트 1건 DTO (SSE data 로 나간다)
 * 여러 패널의 답이 한 스트림에 섞여 오므로 panel 로 구분한다.
 *   start : 해당 패널 호출 시작
 *   delta : 답변 글자 조각
 *   done  : 정상 종료 + 측정값(첫 글자까지 ms, 전체 ms, 글자 수)
 *   error : 해당 패널만 실패. 다른 패널은 계속 진행된다
 */
@Getter
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CompareEventDto {

    private String type;
    private String panel;
    private String delta;
    private Long ttftMs;
    private Long totalMs;
    private Integer chars;
    private String message;

    public static CompareEventDto start(String panel) {
        return new CompareEventDto("start", panel, null, null, null, null, null);
    }

    public static CompareEventDto delta(String panel, String delta) {
        return new CompareEventDto("delta", panel, delta, null, null, null, null);
    }

    public static CompareEventDto done(String panel, long ttftMs, long totalMs, int chars) {
        return new CompareEventDto("done", panel, null, ttftMs < 0 ? null : ttftMs, totalMs, chars, null);
    }

    public static CompareEventDto error(String panel, String message, long totalMs) {
        return new CompareEventDto("error", panel, null, null, totalMs, null, message);
    }
}
