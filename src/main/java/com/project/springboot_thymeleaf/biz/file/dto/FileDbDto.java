package com.project.springboot_thymeleaf.biz.file.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 첨부파일 (TB_CMM_FILE_F) */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FileDbDto {
    private Long fileId;
    private String orgFileNm;
    private String saveFileNm;
    private String savePath;
    private String mimeType;
    private Long fileSize;
    private Integer imgWidth;
    private Integer imgHeight;
    /** 사용처: CMNT_POST, MKT_ITEM */
    private String refTypeCd;
    private String regUsrId;
}
