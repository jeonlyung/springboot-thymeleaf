package com.project.springboot_thymeleaf.biz.file.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 업로드 파일 저장 설정. prefix = app.upload */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.upload")
public class FileStorageProperties {
    /** 저장 루트 폴더. 서버에서는 앱 폴더 밖(예: /data/dangdang/uploads)으로 두고 백업 대상에 넣을 것 */
    private String dir = "./uploads";
    /** 이미지 1장 최대 크기(MB). spring.servlet.multipart.max-file-size 보다 작거나 같게 */
    private int maxImageMb = 10;
    /** 가로·세로 중 긴 쪽이 이보다 크면 줄여서 저장(px). 휴대폰 원본 사진(4000px+)을 그대로 두면 목록이 느려진다 */
    private int maxImageSide = 1600;
}
