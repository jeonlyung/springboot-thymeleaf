package com.project.springboot_thymeleaf.biz.file.service;

import com.project.springboot_thymeleaf.biz.file.dto.FileDbDto;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 이미지 업로드 저장/조회 서비스.
 * 게시글·상품 이미지가 같이 쓴다. 이미지 형식만 받는다(SVG 는 스크립트를 품을 수 있어 제외).
 */
public interface FileStorageService {

    /**
     * 이미지 1장 저장 (디스크 + TB_CMM_FILE_F)
     *
     * @param refTypeCd 사용처 (CMNT_POST, MKT_ITEM)
     * @throws IllegalArgumentException 이미지가 아니거나 너무 클 때 (화면에 그대로 보여 줄 문구)
     */
    FileDbDto storeImage(MultipartFile file, String refTypeCd, String usrId);

    /** 비어 있는 파일 칸은 건너뛰고 여러 장 저장 */
    List<FileDbDto> storeImages(List<MultipartFile> files, String refTypeCd, String usrId, int maxCount);

    /** 파일 정보 (없거나 삭제됐으면 null) */
    FileDbDto get(Long fileId);

    /** 실제 파일. 업로드 폴더 밖 경로면 예외 */
    Resource load(FileDbDto file);
}
