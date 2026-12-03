package com.project.springboot_thymeleaf.biz.file.mapper;

import com.project.springboot_thymeleaf.biz.file.dto.FileDbDto;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface FileMapper {

    int insertFile(FileDbDto file);

    FileDbDto selectFile(@Param("fileId") Long fileId);

    FileDbDto selectFileOwnedBy(@Param("fileId") Long fileId, @Param("usrId") String usrId);
}
