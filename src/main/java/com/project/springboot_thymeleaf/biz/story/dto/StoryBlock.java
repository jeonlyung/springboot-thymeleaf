package com.project.springboot_thymeleaf.biz.story.dto;

import com.project.springboot_thymeleaf.biz.file.dto.FileDbDto;

/**
 * 상세 화면 본문 조각. 글(text) 또는 사진(image) 중 하나만 채운다.
 * 글은 화면에서 th:text 로 이스케이프해서 보여 준다(HTML 을 그대로 넣지 않는다).
 */
public record StoryBlock(String text, FileDbDto image) {

    public static StoryBlock text(String text) {
        return new StoryBlock(text, null);
    }

    public static StoryBlock image(FileDbDto image) {
        return new StoryBlock(null, image);
    }

    /** 이름을 isImage 로 하면 템플릿의 b.image 가 사진이 아니라 true/false 로 읽힌다 */
    public boolean isPhoto() {
        return image != null;
    }
}
