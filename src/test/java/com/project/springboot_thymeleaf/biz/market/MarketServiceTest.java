package com.project.springboot_thymeleaf.biz.market;

import com.project.springboot_thymeleaf.biz.file.dto.FileDbDto;
import com.project.springboot_thymeleaf.biz.file.service.FileStorageService;
import com.project.springboot_thymeleaf.biz.market.dto.MktChatMsgDbDto;
import com.project.springboot_thymeleaf.biz.market.dto.MktChatRoomDbDto;
import com.project.springboot_thymeleaf.biz.market.dto.MktItemDbDto;
import com.project.springboot_thymeleaf.biz.market.dto.MktItemSaveReqDto;
import com.project.springboot_thymeleaf.biz.market.dto.TradeStatus;
import com.project.springboot_thymeleaf.biz.market.mapper.MarketMapper;
import com.project.springboot_thymeleaf.biz.market.service.MarketAiFeedbackService;
import com.project.springboot_thymeleaf.biz.market.service.impl.MarketChatServiceImpl;
import com.project.springboot_thymeleaf.biz.market.service.impl.MarketServiceImpl;
import com.project.springboot_thymeleaf.global.web.LoginUser;
import com.project.springboot_thymeleaf.global.web.ViewCountGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 중고장터·채팅 규칙: 판매자 권한, 가격 입력, 끌어올리기, 구매자 지정, 채팅 참여자 (DB 는 목) */
class MarketServiceTest {

    private MarketMapper mapper;
    private FileStorageService files;
    private MarketServiceImpl svc;
    private MarketAiFeedbackService aiFeedback;
    private MarketChatServiceImpl chat;
    private final LoginUser seller = new LoginUser("seller@test.com", "판매자");
    private final LoginUser buyer = new LoginUser("buyer@test.com", "구매자");
    private final LoginUser stranger = new LoginUser("x@test.com", "제3자");

    @BeforeEach
    void setUp() {
        mapper = mock(MarketMapper.class);
        files = mock(FileStorageService.class);
        aiFeedback = mock(MarketAiFeedbackService.class);
        svc = new MarketServiceImpl(mapper, files, new ViewCountGuard(), aiFeedback);
        chat = new MarketChatServiceImpl(mapper);
        when(mapper.selectItem(1L)).thenReturn(MktItemDbDto.builder().itemId(1L).sellerId(seller.usrId())
                .sellerNm("판매자").title("하네스").price(10000).tradeStatCd("SALE")
                .fstRegDtm(LocalDateTime.now().minusDays(2)).bumpDtm(LocalDateTime.now().minusDays(2)).build());
        when(files.storeImages(any(), any(), any(), anyInt())).thenReturn(List.of(FileDbDto.builder().fileId(5L).build()));
    }

    private static MktItemSaveReqDto form(String price, boolean share) {
        MktItemSaveReqDto f = new MktItemSaveReqDto();
        f.setCtgyCd("WALK");
        f.setTitle("산책 리드줄");
        f.setCnts("한 번 썼어요");
        f.setRegionNm("서울 강남구   역삼동");
        f.setPrice(price);
        f.setShare(share);
        f.setPriceOffer(true);
        return f;
    }

    @Test
    void priceParsing() {
        svc.create(form("15,000원", false), seller);
        verify(mapper).insertItem(argThat(i -> i.getPrice() == 15000 && "Y".equals(i.getPriceOfferYn())
                && i.getRegionNm().equals("서울 강남구 역삼동") && i.getSellerId().equals(seller.usrId())));
    }

    @Test
    void shareIsFreeAndNoPriceOffer() {
        svc.create(form("99999", true), seller);
        verify(mapper).insertItem(argThat(i -> i.getPrice() == 0 && "N".equals(i.getPriceOfferYn())));
    }

    @Test
    void invalidPriceRejected() {
        assertThrows(IllegalArgumentException.class, () -> svc.create(form("", false), seller));
        assertThrows(IllegalArgumentException.class, () -> svc.create(form("abc", false), seller));
        assertThrows(IllegalArgumentException.class, () -> svc.create(form("100000001", false), seller));
        assertThrows(IllegalArgumentException.class, () -> svc.create(form("-5", false), seller));
    }

    @Test
    void photoRequired() {
        when(files.storeImages(any(), any(), any(), anyInt())).thenReturn(List.of());
        assertThrows(IllegalArgumentException.class, () -> svc.create(form("1000", false), seller));
    }

    @Test
    void onlySellerManagesItem() {
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> svc.delete(1L, buyer)).getStatusCode());
        assertThrows(ResponseStatusException.class, () -> svc.changeStatus(1L, "SOLD", null, buyer));
        assertThrows(ResponseStatusException.class, () -> svc.bump(1L, buyer));
        assertThrows(ResponseStatusException.class, () -> svc.update(1L, form("1", false), buyer));
    }

    @Test
    void cannotLikeOwnItem() {
        assertThrows(IllegalArgumentException.class, () -> svc.toggleLike(1L, seller));
    }

    @Test
    void buyerMustHaveChatted() {
        when(mapper.selectRoomsByItem(1L)).thenReturn(List.of(MktChatRoomDbDto.builder().buyerId(buyer.usrId()).build()));
        assertThrows(IllegalArgumentException.class, () -> svc.changeStatus(1L, "SOLD", stranger.usrId(), seller));
        svc.changeStatus(1L, "SOLD", buyer.usrId(), seller);
        verify(mapper).updateTradeStatus(1L, seller.usrId(), "SOLD", buyer.usrId());
        // 거래완료는 ai-core 학습 데이터로 알린다 (판매중 → 거래완료)
        verify(aiFeedback).statusChanged(argThat(i -> i.getItemId() == 1L), eq(TradeStatus.SALE), eq(TradeStatus.SOLD));
        assertThrows(IllegalArgumentException.class, () -> svc.changeStatus(1L, "WHATEVER", null, seller));
    }

    @Test
    void bumpOncePerDay() {
        svc.bump(1L, seller);   // 2일 전 등록 → 가능
        verify(mapper).bumpItem(1L, seller.usrId());
        when(mapper.selectItem(2L)).thenReturn(MktItemDbDto.builder().itemId(2L).sellerId(seller.usrId())
                .tradeStatCd("SALE").bumpDtm(LocalDateTime.now().minusHours(3)).build());
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> svc.bump(2L, seller));
        assertTrue(e.getMessage().contains("21시간"), e.getMessage());
    }

    // ---------------- 채팅

    @Test
    void sellerCannotChatOwnItemAndRoomIsReused() {
        assertThrows(IllegalArgumentException.class, () -> chat.openRoom(1L, seller));
        when(mapper.selectRoomByItemAndBuyer(1L, buyer.usrId())).thenReturn(MktChatRoomDbDto.builder().roomId(9L).build());
        assertEquals(9L, chat.openRoom(1L, buyer));
        verify(mapper, never()).insertRoom(any());
    }

    @Test
    void onlyRoomMembersCanReadOrSend() {
        when(mapper.selectRoom(9L)).thenReturn(MktChatRoomDbDto.builder().roomId(9L)
                .sellerId(seller.usrId()).buyerId(buyer.usrId()).build());
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
                () -> chat.messages(9L, 0, stranger)).getStatusCode());
        assertThrows(ResponseStatusException.class, () -> chat.send(9L, "안녕", stranger));

        when(mapper.selectMessages(9L, 0, 200)).thenReturn(List.of(
                MktChatMsgDbDto.builder().msgId(1L).senderId(seller.usrId()).msgCnts("판매중이에요").fstRegDtm(LocalDateTime.now()).build()));
        List<Map<String, Object>> msgs = chat.messages(9L, 0, buyer);
        assertEquals(false, msgs.get(0).get("mine"));
        assertFalse(msgs.get(0).containsValue(seller.usrId()), "상대 이메일(ID)을 화면에 내보내지 않는다");
        verify(mapper).markRead(9L, false, 1L);
    }

    @Test
    void sendValidation() {
        when(mapper.selectRoom(9L)).thenReturn(MktChatRoomDbDto.builder().roomId(9L)
                .sellerId(seller.usrId()).buyerId(buyer.usrId()).build());
        // 실제 DB 처럼 저장하면 메시지 ID 가 채워지게 (useGeneratedKeys)
        doAnswer(inv -> { inv.<MktChatMsgDbDto>getArgument(0).setMsgId(42L); return 1; })
                .when(mapper).insertMessage(any());
        assertThrows(IllegalArgumentException.class, () -> chat.send(9L, "   ", buyer));
        assertThrows(IllegalArgumentException.class, () -> chat.send(9L, "x".repeat(1001), buyer));
        Map<String, Object> sent = chat.send(9L, " 안녕하세요 ", buyer);
        assertEquals("안녕하세요", sent.get("text"));
        assertEquals(true, sent.get("mine"));
        assertEquals(42L, sent.get("msgId"));
        verify(mapper).markRead(9L, false, 42L);
    }
}
