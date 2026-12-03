package com.project.springboot_thymeleaf.biz.market.service;

import com.project.springboot_thymeleaf.biz.market.dto.MktChatRoomDbDto;
import com.project.springboot_thymeleaf.global.web.LoginUser;

import java.util.List;
import java.util.Map;

/**
 * 중고장터 1:1 채팅.
 * 방은 (상품, 구매희망자) 당 하나. 방의 판매자·구매희망자만 읽고 쓸 수 있다(다르면 403).
 * 실시간 전송은 화면이 몇 초마다 새 메시지를 묻는 방식(폴링)이다.
 */
public interface MarketChatService {

    int MSG_MAX = 1000;

    /** 구매희망자가 "채팅하기" → 방 ID (이미 있으면 그 방) */
    Long openRoom(Long itemId, LoginUser buyer);

    /** 방 정보 (참여자만) */
    MktChatRoomDbDto room(Long roomId, LoginUser user);

    List<MktChatRoomDbDto> myRooms(LoginUser user);

    int unreadTotal(LoginUser user);

    /**
     * afterMsgId 이후 메시지 (0 이면 최근 것부터). 읽음 표시도 같이 갱신.
     * 응답 항목: msgId, text, mine, time
     */
    List<Map<String, Object>> messages(Long roomId, long afterMsgId, LoginUser user);

    /** 메시지 보내기 → 보낸 메시지 (messages 와 같은 형식) */
    Map<String, Object> send(Long roomId, String text, LoginUser user);
}
