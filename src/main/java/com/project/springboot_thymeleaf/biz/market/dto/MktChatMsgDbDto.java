package com.project.springboot_thymeleaf.biz.market.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** 채팅 메시지 (TB_MKT_CHAT_MSG_F) */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MktChatMsgDbDto {
    private Long msgId;
    private Long roomId;
    /** 화면 JSON 에는 보내는 사람 ID(이메일) 대신 mine 여부만 보낸다 */
    @JsonIgnore
    private String senderId;
    private String msgCnts;
    @JsonIgnore
    private LocalDateTime fstRegDtm;
}
