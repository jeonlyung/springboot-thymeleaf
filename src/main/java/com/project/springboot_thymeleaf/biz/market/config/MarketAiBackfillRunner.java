package com.project.springboot_thymeleaf.biz.market.config;

import com.project.springboot_thymeleaf.biz.market.mapper.MarketMapper;
import com.project.springboot_thymeleaf.biz.market.service.MarketAiFeedbackService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * MARKET_AI_BACKFILL=true 로 기동하면 지금 있는 판매글을 ai-core 학습 데이터로 한 번 보낸다.
 * 처음 연동할 때만 켜고, 끝나면 다시 false 로 둔다 (다시 보내도 같은 글은 덮어써질 뿐 중복되지 않는다).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MarketAiBackfillRunner implements ApplicationRunner {

    private final MarketAiProperties props;
    private final MarketMapper mapper;
    private final MarketAiFeedbackService feedback;

    @Override
    public void run(ApplicationArguments args) {
        if (!props.isEnabled() || !props.isFeedbackEnabled() || !props.isBackfillOnStart()) {
            return;
        }
        Thread t = new Thread(() -> {
            try {
                var items = mapper.selectItemsForAi();
                int n = feedback.backfill(items);
                log.info("ai-core 학습 데이터 보냄: {}/{}건", n, items.size());
            } catch (RuntimeException e) {
                log.warn("ai-core 학습 데이터 보내기 실패: {}", e.toString());
            }
        }, "market-ai-backfill");
        t.setDaemon(true);
        t.start();   // 기동을 막지 않게 따로 돌린다
    }
}
