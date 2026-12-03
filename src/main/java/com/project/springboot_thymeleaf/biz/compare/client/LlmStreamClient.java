package com.project.springboot_thymeleaf.biz.compare.client;

import com.project.springboot_thymeleaf.biz.compare.dto.CompareMessageDto;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * LLM 한 곳(연결 대상)과 통신하는 클라이언트.
 * 연결 방식(openai 호환 / claude)마다 구현체가 하나씩 있고, 비교 서비스는 이 인터페이스만 안다.
 */
public interface LlmStreamClient {

    /**
     * 질문을 보내고 답변 텍스트 조각을 순서대로 흘려준다.
     *
     * @param model        모델 id (패널마다 다를 수 있다)
     * @param systemPrompt 모든 패널에 같게 붙는 system 프롬프트
     * @param messages     user/assistant 가 번갈아 오는 대화. 마지막은 항상 user (서비스에서 정리해서 넘김)
     * @return 업스트림 오류는 원래 예외 그대로 흐른다(서비스가 화면용 문구로 바꿈)
     */
    Flux<String> stream(String model, String systemPrompt, List<CompareMessageDto> messages);

    /**
     * 이 키로 쓸 수 있는 모델 id 목록 (가공 전 원본). 걸러내기·정렬은 서비스가 한다.
     * 키만 넣으면 모델명을 몰라도 동작하게 하려는 것.
     */
    Mono<List<String>> listModels();
}
