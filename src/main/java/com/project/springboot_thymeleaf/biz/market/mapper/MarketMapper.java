package com.project.springboot_thymeleaf.biz.market.mapper;

import com.project.springboot_thymeleaf.biz.file.dto.FileDbDto;
import com.project.springboot_thymeleaf.biz.market.dto.MktChatMsgDbDto;
import com.project.springboot_thymeleaf.biz.market.dto.MktChatRoomDbDto;
import com.project.springboot_thymeleaf.biz.market.dto.MktItemDbDto;
import com.project.springboot_thymeleaf.biz.market.dto.MktListReqDto;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface MarketMapper {

    // 상품 ---------------------------------------------------------------
    List<MktItemDbDto> selectItemList(MktListReqDto req);

    /** ai-core 학습 데이터용: 삭제되지 않은 모든 글 (ID·카테고리·제목·가격·거래상태만) */
    List<MktItemDbDto> selectItemsForAi();

    MktItemDbDto selectItem(@Param("itemId") Long itemId);

    int insertItem(MktItemDbDto item);

    int updateItem(MktItemDbDto item);

    int deleteItem(@Param("itemId") Long itemId, @Param("sellerId") String sellerId);

    int increaseViewCount(@Param("itemId") Long itemId);

    int updateTradeStatus(@Param("itemId") Long itemId, @Param("sellerId") String sellerId,
                          @Param("tradeStatCd") String tradeStatCd, @Param("buyerId") String buyerId);

    int bumpItem(@Param("itemId") Long itemId, @Param("sellerId") String sellerId);

    /** 판매자가 마지막으로 쓴 동네 (글쓰기 기본값) */
    String selectLastRegion(@Param("sellerId") String sellerId);

    // 이미지 -------------------------------------------------------------
    List<FileDbDto> selectItemImages(@Param("itemId") Long itemId);

    int insertItemImage(@Param("itemId") Long itemId, @Param("sortOrd") int sortOrd,
                        @Param("fileId") Long fileId, @Param("regId") String regId);

    int deleteItemImages(@Param("itemId") Long itemId);

    // 관심 ---------------------------------------------------------------
    int insertLike(@Param("itemId") Long itemId, @Param("usrId") String usrId);

    int deleteLike(@Param("itemId") Long itemId, @Param("usrId") String usrId);

    int existsLike(@Param("itemId") Long itemId, @Param("usrId") String usrId);

    int refreshLikeCount(@Param("itemId") Long itemId);

    // 채팅 ---------------------------------------------------------------
    MktChatRoomDbDto selectRoom(@Param("roomId") Long roomId);

    MktChatRoomDbDto selectRoomByItemAndBuyer(@Param("itemId") Long itemId, @Param("buyerId") String buyerId);

    int insertRoom(MktChatRoomDbDto room);

    int refreshChatCount(@Param("itemId") Long itemId);

    List<MktChatRoomDbDto> selectMyRooms(@Param("usrId") String usrId);

    List<MktChatRoomDbDto> selectRoomsByItem(@Param("itemId") Long itemId);

    int selectUnreadTotal(@Param("usrId") String usrId);

    List<MktChatMsgDbDto> selectMessages(@Param("roomId") Long roomId, @Param("afterMsgId") long afterMsgId,
                                         @Param("limit") int limit);

    int insertMessage(MktChatMsgDbDto msg);

    int updateRoomLastMessage(@Param("roomId") Long roomId, @Param("lastMsg") String lastMsg);

    int markRead(@Param("roomId") Long roomId, @Param("seller") boolean seller, @Param("msgId") long msgId);
}
