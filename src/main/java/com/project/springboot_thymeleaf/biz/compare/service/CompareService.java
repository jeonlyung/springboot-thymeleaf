package com.project.springboot_thymeleaf.biz.compare.service;

import com.project.springboot_thymeleaf.biz.compare.dto.CompareChatReqDto;
import com.project.springboot_thymeleaf.biz.compare.dto.CompareEventDto;
import com.project.springboot_thymeleaf.biz.compare.dto.CompareMessageDto;
import com.project.springboot_thymeleaf.biz.compare.dto.CompareTargetResDto;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * AI 답변 비교 서비스 인터페이스
 * 같은 질문을 여러 패널(대상+모델)에 동시에 보내고, 각 답변을 하나의 이벤트 스트림으로 섞어서 돌려준다.
 */
public interface CompareService {

    /**
     * 설정된 연결 대상 목록 + 대상별로 고를 수 있는 모델 (키·주소 제외)
     * 키가 있는 대상은 모델 목록 API 를 조회한다(캐시). 키만 넣으면 모델명을 몰라도 쓸 수 있게 하려는 것.
     */
    List<CompareTargetResDto> targets();

    /**
     * 호출 횟수 제한 확인 (확인하는 순간 1 증가)
     *
     * @param key 제한 단위 (로그인 사용자 이름, 없으면 IP)
     * @return false 면 분당 한도(compare.rate-limit-per-minute) 초과
     */
    boolean checkRateLimit(String key);

    /**
     * 요청 검증/정리. 패널별로 모델에 보낼 대화를 만든다.
     *
     * @throws IllegalArgumentException 질문이 비었거나, 패널이 없거나, 모르는/못 쓰는 대상·모델이 있을 때 (컨트롤러가 400)
     */
    Plan prepare(CompareChatReqDto req);

    /**
     * 패널별 호출을 동시에 시작하고 이벤트(start/delta/done/error)를 도착 순서대로 흘려준다.
     * 한 패널이 실패해도 그 패널의 error 이벤트만 나가고 나머지는 계속된다. 스트림 자체는 에러로 끝나지 않는다.
     */
    Flux<CompareEventDto> run(Plan plan);

    /** 패널 하나에 보낼 호출 (messages 의 마지막은 이번 질문) */
    record Lane(String panelId, String targetId, String model, List<CompareMessageDto> messages) {}

    /** 검증을 통과한 비교 요청 */
    record Plan(List<Lane> lanes) {}
}
