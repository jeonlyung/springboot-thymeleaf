package com.project.springboot_thymeleaf.biz.story;

import com.project.springboot_thymeleaf.biz.file.dto.FileDbDto;
import com.project.springboot_thymeleaf.biz.file.service.FileStorageService;
import com.project.springboot_thymeleaf.biz.story.dto.StoryBlock;
import com.project.springboot_thymeleaf.biz.story.dto.StoryCountDbDto;
import com.project.springboot_thymeleaf.biz.story.dto.StoryDetailResDto;
import com.project.springboot_thymeleaf.biz.story.dto.StoryPostDbDto;
import com.project.springboot_thymeleaf.biz.story.dto.StorySaveReqDto;
import com.project.springboot_thymeleaf.biz.story.mapper.StoryMapper;
import com.project.springboot_thymeleaf.biz.story.service.impl.StoryServiceImpl;
import com.project.springboot_thymeleaf.global.web.LoginUser;
import com.project.springboot_thymeleaf.global.web.ViewCountGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 댕스토리 규칙: 작성자만 수정·삭제, 입력 검증, 본문 [사진N] 배치, 요약·읽는 시간 (DB 는 목) */
class StoryServiceTest {

    private StoryMapper mapper;
    private FileStorageService files;
    private StoryServiceImpl svc;
    private final LoginUser writer = new LoginUser("writer@test.com", "작성자");
    private final LoginUser other = new LoginUser("other@test.com", "다른사람");

    private static FileDbDto img(long id) {
        return FileDbDto.builder().fileId(id).build();
    }

    @BeforeEach
    void setUp() {
        mapper = mock(StoryMapper.class);
        files = mock(FileStorageService.class);
        svc = new StoryServiceImpl(mapper, files, new ViewCountGuard());
        when(mapper.selectStory(1L)).thenReturn(StoryPostDbDto.builder().postId(1L).ctgyCd("DAILY")
                .title("제목").cnts("첫 문단\n\n[사진2]\n\n둘째 문단").writerId(writer.usrId()).writerNm("작성자").build());
        when(files.storeImages(any(), any(), any(), anyInt())).thenReturn(List.of());
    }

    private static StorySaveReqDto form(String ctgy, String title, String cnts, String dog) {
        StorySaveReqDto f = new StorySaveReqDto();
        f.setCtgyCd(ctgy);
        f.setTitle(title);
        f.setCnts(cnts);
        f.setDogNm(dog);
        return f;
    }

    @Test
    void onlyWriterCanEditOrDelete() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> svc.update(1L, form("DAILY", "바꾼 제목", "내용", null), other));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatusCode());
        assertThrows(ResponseStatusException.class, () -> svc.delete(1L, other));
        assertThrows(ResponseStatusException.class, () -> svc.editForm(1L, other));
        verify(mapper, never()).updateStory(any());
        verify(mapper, never()).deleteStory(any(), any());

        svc.delete(1L, writer);
        verify(mapper).deleteStory(1L, writer.usrId());
    }

    @Test
    void missingStoryIs404() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> svc.detail(99L, writer));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }

    @Test
    void validation() {
        assertThrows(IllegalArgumentException.class, () -> svc.create(form("FREE", "제목입니다", "내용", null), writer));
        assertThrows(IllegalArgumentException.class, () -> svc.create(form("DAILY", "a", "내용", null), writer));
        assertThrows(IllegalArgumentException.class, () -> svc.create(form("DAILY", "제목입니다", "  ", null), writer));
        assertThrows(IllegalArgumentException.class, () -> svc.create(form("DAILY", "제목입니다", "내용", "x".repeat(21)), writer));
        assertThrows(IllegalArgumentException.class, () -> svc.create(form("DAILY", "x".repeat(101), "내용", null), writer));
        verify(mapper, never()).insertStory(any());
    }

    @Test
    void createTakesWriterFromLoginAndTrimsDogName() {
        svc.create(form("WALK", "  첫 바다  ", "내용", "  콩이 "), writer);
        verify(mapper).insertStory(argThat(p -> p.getWriterId().equals(writer.usrId())
                && p.getTitle().equals("첫 바다") && "콩이".equals(p.getDogNm())));
        verify(files).storeImages(any(), eq("STRY_POST"), eq(writer.usrId()), eq(10));

        svc.create(form("WALK", "이름 없음", "내용", "   "), writer);
        verify(mapper).insertStory(argThat(p -> p.getTitle().equals("이름 없음") && p.getDogNm() == null));
    }

    @Test
    void updateKeepsOnlyImagesOfThisStoryInGivenOrder() {
        when(mapper.selectStoryImages(1L)).thenReturn(List.of(img(10), img(11), img(12)));
        StorySaveReqDto f = form("DAILY", "제목입니다", "내용", null);
        f.setKeepFileIds(List.of(12L, 999L, 10L));   // 999 는 남의 사진
        svc.update(1L, f, writer);
        verify(mapper).deleteStoryImages(1L);
        verify(mapper).insertStoryImage(1L, 0, 12L, writer.usrId());
        verify(mapper).insertStoryImage(1L, 1, 10L, writer.usrId());
        verify(mapper, never()).insertStoryImage(anyLong(), anyInt(), eq(999L), any());
        verify(files).storeImages(any(), any(), any(), eq(8));
    }

    @Test
    void detailPlacesPhotosWhereMarked() {
        when(mapper.selectStoryImages(1L)).thenReturn(List.of(img(10), img(11), img(12)));
        StoryDetailResDto d = svc.detail(1L, other);

        assertEquals(10L, d.cover().getFileId());          // 1번은 대표 사진으로 맨 위
        List<StoryBlock> b = d.blocks();
        assertEquals(4, b.size());
        assertEquals("첫 문단", b.get(0).text());
        assertEquals(11L, b.get(1).image().getFileId());   // [사진2] 자리
        assertEquals("둘째 문단", b.get(2).text());
        assertEquals(12L, b.get(3).image().getFileId());   // 안 쓴 3번은 끝에
        verify(mapper).increaseViewCount(1L);
    }

    @Test
    void writerViewDoesNotCount() {
        svc.detail(1L, writer);
        verify(mapper, never()).increaseViewCount(any());
    }

    @Test
    void markerForPhoto1MovesCoverIntoBodyAndUnknownMarkerStaysText() {
        when(mapper.selectStory(2L)).thenReturn(StoryPostDbDto.builder().postId(2L).ctgyCd("DAILY")
                .title("제목").cnts("[사진1]\n글 [사진9] 끝 [사진1]").writerId(writer.usrId()).writerNm("작성자").build());
        when(mapper.selectStoryImages(2L)).thenReturn(List.of(img(10)));
        StoryDetailResDto d = svc.detail(2L, writer);

        assertNull(d.cover());
        assertEquals(2, d.blocks().size());
        assertEquals(10L, d.blocks().get(0).image().getFileId());
        assertEquals("글 [사진9] 끝", d.blocks().get(1).text());   // 같은 사진 두 번은 안 나옴
    }

    @Test
    void excerptAndReadTime() {
        StoryPostDbDto p = StoryPostDbDto.builder().cnts("안녕\n\n[사진2]\n\n  반가워").cntsLen(1200).build();
        assertEquals("안녕 반가워", p.getExcerpt());
        assertEquals(2, p.getReadMinutes());
        assertEquals(1, StoryPostDbDto.builder().cnts("짧은 글").build().getReadMinutes());
        assertTrue(StoryPostDbDto.builder().cnts("가".repeat(300)).build().getExcerpt().endsWith("…"));
    }

    @Test
    void categoryCountsFillMissingWithZero() {
        StoryCountDbDto walk = new StoryCountDbDto();
        walk.setCtgyCd("WALK");
        walk.setCnt(3);
        StoryCountDbDto unknown = new StoryCountDbDto();
        unknown.setCtgyCd("OLD");
        unknown.setCnt(9);
        when(mapper.selectCategoryCounts()).thenReturn(List.of(walk, unknown));
        Map<String, Long> m = svc.categoryCounts();
        assertEquals(3L, m.get("WALK"));
        assertEquals(0L, m.get("DAILY"));
        assertFalse(m.containsKey("OLD"));
    }

    @Test
    void commentRules() {
        assertThrows(IllegalArgumentException.class, () -> svc.addComment(1L, null, "  ", writer));
        assertThrows(IllegalArgumentException.class, () -> svc.addComment(1L, null, "x".repeat(1001), writer));
        svc.addComment(1L, null, "응원해요", other);
        verify(mapper).insertComment(argThat(c -> c.getWriterId().equals(other.usrId()) && c.getParentCmntId() == null));
        verify(mapper).refreshCommentCount(1L);
    }
}
