package com.project.springboot_thymeleaf.biz.market.service;

import com.project.springboot_thymeleaf.biz.market.dto.MktItemDbDto;
import com.project.springboot_thymeleaf.biz.market.dto.TradeStatus;

import java.util.List;

/**
 * 판매글의 실제 결과(등록·수정·판매완료·삭제)를 ai-core 에 알려 준다.
 * ai-core 는 이걸로 추천 가격·카테고리 모델을 학습하고, AI 초안이 얼마나 맞았는지 잰다.
 *
 * · MARKET_AI_ENABLED 와 MARKET_AI_FEEDBACK_ENABLED 가 모두 켜져 있을 때만 보낸다
 * · DB 저장이 끝난 뒤(커밋 후) 비동기로 보내고, 실패해도 글 등록에는 영향이 없다 (로그만 남김)
 */
public interface MarketAiFeedbackService {

    /** @param aiDraftId AI 초안을 받아 쓴 글이면 그 초안 ID (아니면 null) */
    void posted(MktItemDbDto item, String aiDraftId);

    void updated(MktItemDbDto item);

    /** 거래 상태 변경. 거래완료면 판매 가격(=글 가격), 거래완료를 되돌리면 unsold */
    void statusChanged(MktItemDbDto item, TradeStatus before, TradeStatus after);

    void deleted(Long itemId);

    /** 이미 있는 글을 한꺼번에 보낸다 (처음 연동할 때 학습 데이터 채우기). 보낸 건수 */
    int backfill(List<MktItemDbDto> items);
}
