package com.project.springboot_thymeleaf.biz.compare;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.project.springboot_thymeleaf.biz.compare.config.CompareProperties;
import com.project.springboot_thymeleaf.biz.compare.dto.CompareEventDto;
import com.project.springboot_thymeleaf.biz.compare.service.CompareService;
import com.project.springboot_thymeleaf.biz.compare.web.CompareController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import reactor.core.publisher.Flux;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 컨트롤러: SSE 형식, 오류 코드, 레이트리밋 키 (서비스는 목) */
class CompareControllerTest {

    private CompareService service;
    private CompareProperties props;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(CompareService.class);
        props = new CompareProperties();
        mvc = MockMvcBuilders.standaloneSetup(new CompareController(props, service, new ObjectMapper())).build();
        when(service.checkRateLimit(anyString())).thenReturn(true);
    }

    private String sse(MvcResult started) throws Exception {
        return mvc.perform(asyncDispatch(started)).andReturn().getResponse().getContentAsString();
    }

    @Test
    void streamsEventsThenDone() throws Exception {
        CompareService.Plan plan = new CompareService.Plan(List.of());
        when(service.prepare(any())).thenReturn(plan);
        when(service.run(plan)).thenReturn(Flux.just(
                CompareEventDto.start("p1"), CompareEventDto.delta("p1", "안녕"),
                CompareEventDto.done("p1", 12, 340, 2), CompareEventDto.error("p2", "서버 오류 (HTTP 503)", 5)));

        MvcResult r = mvc.perform(post("/compare/chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"hi\",\"panels\":[{\"id\":\"p1\",\"target\":\"a\",\"model\":\"m\"}]}"))
                .andExpect(request().asyncStarted()).andReturn();
        String body = sse(r);
        org.junit.jupiter.api.Assertions.assertTrue(body.contains("data:{\"type\":\"delta\",\"panel\":\"p1\",\"delta\":\"안녕\"}"), body);
        org.junit.jupiter.api.Assertions.assertTrue(body.contains("\"type\":\"done\",\"panel\":\"p1\",\"ttftMs\":12,\"totalMs\":340,\"chars\":2"), body);
        org.junit.jupiter.api.Assertions.assertTrue(body.contains("\"type\":\"error\",\"panel\":\"p2\""), body);
        org.junit.jupiter.api.Assertions.assertTrue(body.trim().endsWith("data:[DONE]"), body);
    }

    @Test
    void badRequestBecomes400ErrorEvent() throws Exception {
        when(service.prepare(any())).thenThrow(new IllegalArgumentException("질문을 입력해 주세요."));
        MvcResult r = mvc.perform(post("/compare/chat").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(request().asyncStarted()).andReturn();
        mvc.perform(asyncDispatch(r))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("event:error")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("질문을 입력해 주세요.")));
        verify(service, never()).run(any());
    }

    @Test
    void rateLimitedBecomes429AndUsesUserKey() throws Exception {
        when(service.checkRateLimit("u:tester")).thenReturn(false);
        MvcResult r = mvc.perform(post("/compare/chat").principal(() -> "tester")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"q\",\"panels\":[]}"))
                .andExpect(request().asyncStarted()).andReturn();
        mvc.perform(asyncDispatch(r)).andExpect(status().isTooManyRequests());
        verify(service, never()).prepare(any());
    }

    @Test
    void disabledBecomes503() throws Exception {
        props.setEnabled(false);
        MvcResult r = mvc.perform(post("/compare/chat").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(request().asyncStarted()).andReturn();
        mvc.perform(asyncDispatch(r)).andExpect(status().isServiceUnavailable());
    }

    @Test
    void targetsEndpoint() throws Exception {
        when(service.targets()).thenReturn(List.of());
        mvc.perform(get("/compare/targets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.maxPanels").value(4))
                .andExpect(jsonPath("$.targets").isArray());
    }
}
