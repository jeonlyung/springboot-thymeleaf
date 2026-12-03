package com.project.springboot_thymeleaf.biz.market.dto;

import com.project.springboot_thymeleaf.biz.file.dto.FileDbDto;

import java.util.List;

/**
 * 상품 상세 화면 데이터
 *
 * @param buyers      판매자에게만: 이 상품으로 채팅한 사람들 (거래완료 시 구매자 고르기)
 * @param sellerItems 판매자의 다른 상품
 * @param myRoomId    구매희망자가 이미 연 채팅방 (없으면 null)
 * @param bumpAvailableInHours 끌어올리기까지 남은 시간 (0 이면 지금 가능)
 */
public record MktItemDetailResDto(MktItemDbDto item, List<FileDbDto> images, boolean liked, boolean mine,
                                  List<MktChatRoomDbDto> buyers, List<MktItemDbDto> sellerItems,
                                  Long myRoomId, long bumpAvailableInHours) {
}
