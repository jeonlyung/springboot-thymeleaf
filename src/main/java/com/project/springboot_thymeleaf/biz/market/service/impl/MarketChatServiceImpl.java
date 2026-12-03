package com.project.springboot_thymeleaf.biz.market.service.impl;

import com.project.springboot_thymeleaf.biz.market.dto.MktChatMsgDbDto;
import com.project.springboot_thymeleaf.biz.market.dto.MktChatRoomDbDto;
import com.project.springboot_thymeleaf.biz.market.dto.MktItemDbDto;
import com.project.springboot_thymeleaf.biz.market.mapper.MarketMapper;
import com.project.springboot_thymeleaf.biz.market.service.MarketChatService;
import com.project.springboot_thymeleaf.global.util.TimeAgo;
import com.project.springboot_thymeleaf.global.web.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class MarketChatServiceImpl implements MarketChatService {

    /** 한 번에 내려주는 최대 메시지 수 */
    static final int FETCH_LIMIT = 200;
    static final int PREVIEW_MAX = 100;

    private final MarketMapper mapper;

    @Override
    @Transactional
    public Long openRoom(Long itemId, LoginUser buyer) {
        MktItemDbDto item = itemId == null ? null : mapper.selectItem(itemId);
        if (item == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (buyer.is(item.getSellerId())) {
            throw new IllegalArgumentException("내 상품에는 채팅을 걸 수 없어요.");
        }
        MktChatRoomDbDto existing = mapper.selectRoomByItemAndBuyer(itemId, buyer.usrId());
        if (existing != null) {
            return existing.getRoomId();
        }
        MktChatRoomDbDto room = MktChatRoomDbDto.builder()
                .itemId(itemId).sellerId(item.getSellerId()).sellerNm(item.getSellerNm())
                .buyerId(buyer.usrId()).buyerNm(buyer.usrNm()).build();
        try {
            mapper.insertRoom(room);
        } catch (DuplicateKeyException e) {
            // 버튼을 두 번 눌러 동시에 만들어진 경우: 먼저 만들어진 방을 쓴다
            return mapper.selectRoomByItemAndBuyer(itemId, buyer.usrId()).getRoomId();
        }
        mapper.refreshChatCount(itemId);
        return room.getRoomId();
    }

    @Override
    public MktChatRoomDbDto room(Long roomId, LoginUser user) {
        return findMemberRoom(roomId, user);
    }

    @Override
    public List<MktChatRoomDbDto> myRooms(LoginUser user) {
        return mapper.selectMyRooms(user.usrId());
    }

    @Override
    public int unreadTotal(LoginUser user) {
        return mapper.selectUnreadTotal(user.usrId());
    }

    @Override
    @Transactional
    public List<Map<String, Object>> messages(Long roomId, long afterMsgId, LoginUser user) {
        MktChatRoomDbDto room = findMemberRoom(roomId, user);
        List<MktChatMsgDbDto> msgs = mapper.selectMessages(roomId, Math.max(afterMsgId, 0), FETCH_LIMIT);
        if (!msgs.isEmpty()) {
            mapper.markRead(roomId, room.isSeller(user.usrId()), msgs.get(msgs.size() - 1).getMsgId());
        }
        LocalDateTime now = LocalDateTime.now();
        return msgs.stream().map(m -> view(m, user, now)).toList();
    }

    @Override
    @Transactional
    public Map<String, Object> send(Long roomId, String text, LoginUser user) {
        MktChatRoomDbDto room = findMemberRoom(roomId, user);
        String t = text == null ? "" : text.strip();
        if (t.isEmpty()) {
            throw new IllegalArgumentException("메시지를 입력해 주세요.");
        }
        if (t.length() > MSG_MAX) {
            throw new IllegalArgumentException("메시지는 " + MSG_MAX + "자까지 보낼 수 있어요.");
        }
        MktChatMsgDbDto msg = MktChatMsgDbDto.builder().roomId(roomId).senderId(user.usrId()).msgCnts(t).build();
        mapper.insertMessage(msg);
        mapper.updateRoomLastMessage(roomId, t.length() > PREVIEW_MAX ? t.substring(0, PREVIEW_MAX) + "…" : t);
        mapper.markRead(roomId, room.isSeller(user.usrId()), msg.getMsgId());
        msg.setFstRegDtm(LocalDateTime.now());
        return view(msg, user, LocalDateTime.now());
    }

    private MktChatRoomDbDto findMemberRoom(Long roomId, LoginUser user) {
        MktChatRoomDbDto room = roomId == null ? null : mapper.selectRoom(roomId);
        if (room == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (!user.is(room.getSellerId()) && !user.is(room.getBuyerId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return room;
    }

    /** 화면용: 보낸 사람 ID(이메일)는 내보내지 않고 내가 보낸 것인지만 */
    private static Map<String, Object> view(MktChatMsgDbDto m, LoginUser user, LocalDateTime now) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("msgId", m.getMsgId());
        v.put("text", m.getMsgCnts());
        v.put("mine", user.is(m.getSenderId()));
        v.put("time", TimeAgo.chatTime(m.getFstRegDtm(), now));
        return v;
    }
}
