package com.project.springboot_thymeleaf.biz.file.service.impl;

import com.project.springboot_thymeleaf.biz.file.config.FileStorageProperties;
import com.project.springboot_thymeleaf.biz.file.dto.FileDbDto;
import com.project.springboot_thymeleaf.biz.file.mapper.FileMapper;
import com.project.springboot_thymeleaf.biz.file.service.FileStorageService;
import lombok.extern.slf4j.Slf4j;
import net.coobird.thumbnailator.Thumbnails;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 업로드 이미지를 서버 디스크에 저장한다.
 *
 * 보안상 지키는 것
 *  - 형식 판별은 확장자·Content-Type(조작 가능)이 아니라 파일 앞부분 바이트(매직 넘버)로 한다.
 *  - 저장 이름은 UUID. 원본 파일명은 DB 에 표시용으로만 남기고 경로에 쓰지 않는다(경로 조작 방지).
 *  - 읽을 때도 업로드 루트 밖으로 나가는 경로는 거부한다.
 */
@Slf4j
@Service
public class FileStorageServiceImpl implements FileStorageService {

    /** 판별한 이미지 형식 */
    enum ImageType {
        JPEG("image/jpeg", "jpg", "jpg"),
        PNG("image/png", "png", "png"),
        GIF("image/gif", "gif", null),    // 움직이는 GIF 가 깨지지 않게 줄이지 않는다
        WEBP("image/webp", "webp", null); // 기본 ImageIO 가 못 읽어서 줄이지 않는다

        final String mime;
        final String ext;
        final String resizeFormat;

        ImageType(String mime, String ext, String resizeFormat) {
            this.mime = mime;
            this.ext = ext;
            this.resizeFormat = resizeFormat;
        }
    }

    private final FileStorageProperties props;
    private final FileMapper fileMapper;
    private final Path root;

    public FileStorageServiceImpl(FileStorageProperties props, FileMapper fileMapper) {
        this.props = props;
        this.fileMapper = fileMapper;
        this.root = Path.of(props.getDir()).toAbsolutePath().normalize();
    }

    @Override
    public List<FileDbDto> storeImages(List<MultipartFile> files, String refTypeCd, String usrId, int maxCount) {
        List<MultipartFile> real = files == null ? List.of()
                : files.stream().filter(f -> f != null && !f.isEmpty()).toList();
        if (real.size() > maxCount) {
            throw new IllegalArgumentException("사진은 최대 " + maxCount + "장까지 올릴 수 있어요.");
        }
        List<FileDbDto> out = new ArrayList<>();
        for (MultipartFile f : real) {
            out.add(storeImage(f, refTypeCd, usrId));
        }
        return out;
    }

    @Override
    public FileDbDto storeImage(MultipartFile file, String refTypeCd, String usrId) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("빈 파일입니다.");
        }
        long maxBytes = props.getMaxImageMb() * 1024L * 1024L;
        if (file.getSize() > maxBytes) {
            throw new IllegalArgumentException("사진 1장은 " + props.getMaxImageMb() + "MB 까지 올릴 수 있어요.");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        ImageType type = detect(bytes);
        if (type == null) {
            throw new IllegalArgumentException("사진 파일(JPG, PNG, GIF, WEBP)만 올릴 수 있어요.");
        }

        LocalDate today = LocalDate.now();
        String saveName = UUID.randomUUID().toString().replace("-", "") + "." + type.ext;
        String relative = String.format("%d/%02d/%s", today.getYear(), today.getMonthValue(), saveName);
        Path target = resolve(relative);

        Integer width = null, height = null;
        try {
            Files.createDirectories(target.getParent());
            BufferedImage img = type.resizeFormat == null ? null : ImageIO.read(new ByteArrayInputStream(bytes));
            if (img != null) {
                width = img.getWidth();
                height = img.getHeight();
            }
            int max = props.getMaxImageSide();
            if (img != null && (width > max || height > max)) {
                // 큰 사진은 줄여서 저장. 휴대폰 사진의 회전 정보(EXIF)도 반영된다
                try (InputStream in = new ByteArrayInputStream(bytes)) {
                    Thumbnails.of(in).size(max, max).keepAspectRatio(true)
                            .outputFormat(type.resizeFormat).outputQuality(0.85).toFile(target.toFile());
                }
                BufferedImage saved = ImageIO.read(target.toFile());
                if (saved != null) {
                    width = saved.getWidth();
                    height = saved.getHeight();
                }
            } else {
                Files.write(target, bytes);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("이미지 저장 실패", e);
        }

        FileDbDto dto = FileDbDto.builder()
                .orgFileNm(safeOriginalName(file.getOriginalFilename()))
                .saveFileNm(saveName)
                .savePath(relative)
                .mimeType(type.mime)
                .fileSize(fileSizeOf(target))
                .imgWidth(width)
                .imgHeight(height)
                .refTypeCd(refTypeCd)
                .regUsrId(usrId)
                .build();
        try {
            fileMapper.insertFile(dto);
        } catch (RuntimeException e) {
            deleteQuietly(target);   // DB 저장이 실패하면 디스크에 고아 파일을 남기지 않는다
            throw e;
        }
        return dto;
    }

    @Override
    public FileDbDto get(Long fileId) {
        return fileId == null ? null : fileMapper.selectFile(fileId);
    }

    @Override
    public Resource load(FileDbDto file) {
        return new FileSystemResource(resolve(file.getSavePath()));
    }

    /** 업로드 루트 안의 경로로만 풀어 준다 (../ 등으로 밖에 나가면 거부) */
    Path resolve(String relative) {
        Path p = root.resolve(relative).normalize();
        if (!p.startsWith(root)) {
            throw new IllegalArgumentException("잘못된 파일 경로");
        }
        return p;
    }

    /** 파일 앞부분 바이트로 이미지 형식 판별. 이미지가 아니면 null */
    static ImageType detect(byte[] b) {
        if (b == null || b.length < 12) return null;
        if ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return ImageType.JPEG;
        if ((b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return ImageType.PNG;
        if (b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8') return ImageType.GIF;
        if (b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return ImageType.WEBP;
        return null;
    }

    /** 원본 파일명은 표시용으로만. 경로 구분자·제어문자 제거, 길이 제한 */
    static String safeOriginalName(String name) {
        if (name == null || name.isBlank()) return "image";
        String n = name.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}]", "").strip();
        if (n.isEmpty()) n = "image";
        return n.length() > 200 ? n.substring(n.length() - 200) : n;
    }

    private static long fileSizeOf(Path p) {
        try {
            return Files.size(p);
        } catch (IOException e) {
            return 0L;
        }
    }

    private static void deleteQuietly(Path p) {
        try {
            Files.deleteIfExists(p);
        } catch (IOException e) {
            log.warn("[FileStorage] 파일 정리 실패: {}", p.getFileName());
        }
    }
}
