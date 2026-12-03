package com.project.springboot_thymeleaf.biz.compare.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** AI 답변 비교 화면. 로그인 사용자만 (SecurityConfig: anyRequest().authenticated()) */
@Controller
public class ComparePageController {

    @GetMapping("/compare")
    public String compare() {
        return "compare/compare";
    }
}
