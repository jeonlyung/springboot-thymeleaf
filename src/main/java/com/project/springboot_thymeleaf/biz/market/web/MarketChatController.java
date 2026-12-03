package com.project.springboot_thymeleaf.biz.market.web;

import com.project.springboot_thymeleaf.biz.market.dto.MktChatRoomDbDto;
import com.project.springboot_thymeleaf.biz.market.service.MarketChatService;
import com.project.springboot_thymeleaf.global.web.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Map;

/**
 * 중고장터 1:1 채팅.
 *   POST /market/items/{id}/chat          "채팅하기" → 방으로 이동 (없으면 만든다)
 *   GET  /market/chats                    내 채팅 목록
 *   GET  /market/chats/{roomId}           채팅방
 *   GET  /market/chats/{roomId}/messages  새 메시지 (JSON, ?after=마지막 msgId) — 화면이 3초마다 부른다
 *   POST /market/chats/{roomId}/messages  보내기 (JSON {"text":"..."})
 */
@Controller
@RequestMapping("/market")
@RequiredArgsConstructor
public class MarketChatController {

    private final MarketChatService chatService;

    @PostMapping("/items/{itemId}/chat")
    public String open(@PathVariable Long itemId, RedirectAttributes ra) {
        try {
            return "redirect:/market/chats/" + chatService.openRoom(itemId, LoginUser.require());
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("toast", e.getMessage());
            return "redirect:/market/items/" + itemId;
        }
    }

    @GetMapping("/chats")
    public String rooms(Model model) {
        LoginUser me = LoginUser.require();
        model.addAttribute("rooms", chatService.myRooms(me));
        model.addAttribute("me", me.usrId());
        model.addAttribute("unread", chatService.unreadTotal(me));
        model.addAttribute("tab", "chat");
        return "market/chats";
    }

    @GetMapping("/chats/{roomId}")
    public String room(@PathVariable Long roomId, Model model) {
        LoginUser me = LoginUser.require();
        MktChatRoomDbDto room = chatService.room(roomId, me);
        model.addAttribute("room", room);
        model.addAttribute("otherName", room.otherName(me.usrId()));
        model.addAttribute("iAmSeller", room.isSeller(me.usrId()));
        return "market/chat-room";
    }

    @GetMapping("/chats/{roomId}/messages")
    @ResponseBody
    public List<Map<String, Object>> messages(@PathVariable Long roomId, @RequestParam(defaultValue = "0") long after) {
        return chatService.messages(roomId, after, LoginUser.require());
    }

    @PostMapping("/chats/{roomId}/messages")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> send(@PathVariable Long roomId, @RequestBody Map<String, String> body) {
        try {
            return ResponseEntity.ok(chatService.send(roomId, body.get("text"), LoginUser.require()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
