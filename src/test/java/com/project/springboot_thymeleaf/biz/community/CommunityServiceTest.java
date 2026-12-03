package com.project.springboot_thymeleaf.biz.community;

import com.project.springboot_thymeleaf.biz.community.dto.CmntCommentDbDto;
import com.project.springboot_thymeleaf.biz.community.dto.CmntPostDbDto;
import com.project.springboot_thymeleaf.biz.community.dto.CmntPostSaveReqDto;
import com.project.springboot_thymeleaf.biz.community.mapper.CommunityMapper;
import com.project.springboot_thymeleaf.biz.community.service.impl.CommunityServiceImpl;
import com.project.springboot_thymeleaf.biz.file.dto.FileDbDto;
import com.project.springboot_thymeleaf.biz.file.service.FileStorageService;
import com.project.springboot_thymeleaf.global.web.LoginUser;
import com.project.springboot_thymeleaf.global.web.ViewCountGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 커뮤니티 규칙: 작성자만 수정·삭제, 입력 검증, 댓글 트리, 좋아요 토글 (DB 는 목) */
class CommunityServiceTest {

    private CommunityMapper mapper;
    private FileStorageService files;
    private CommunityServiceImpl svc;
    private final LoginUser writer = new LoginUser("writer@test.com", "작성자");
    private final LoginUser other = new LoginUser("other@test.com", "다른사람");

    @BeforeEach
    void setUp() {
        mapper = mock(CommunityMapper.class);
        files = mock(FileStorageService.class);
        svc = new CommunityServiceImpl(mapper, files, new ViewCountGuard());
        when(mapper.selectPost(1L)).thenReturn(CmntPostDbDto.builder().postId(1L).ctgyCd("FREE")
                .title("제목").cnts("내용").writerId(writer.usrId()).writerNm("작성자").build());
        when(files.storeImages(any(), any(), any(), anyInt())).thenReturn(List.of());
    }

    private static CmntPostSaveReqDto form(String ctgy, String title, String cnts) {
        CmntPostSaveReqDto f = new CmntPostSaveReqDto();
        f.setCtgyCd(ctgy);
        f.setTitle(title);
        f.setCnts(cnts);
        return f;
    }

    @Test
    void onlyWriterCanEditOrDelete() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> svc.update(1L, form("FREE", "바꾼 제목", "내용"), other));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatusCode());
        assertThrows(ResponseStatusException.class, () -> svc.delete(1L, other));
        verify(mapper, never()).updatePost(any());
        verify(mapper, never()).deletePost(any(), any());

        svc.delete(1L, writer);
        verify(mapper).deletePost(1L, writer.usrId());
    }

    @Test
    void missingPostIs404() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> svc.detail(99L, writer));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }

    @Test
    void validation() {
        assertThrows(IllegalArgumentException.class, () -> svc.create(form("NOPE", "제목입니다", "내용"), writer));
        assertThrows(IllegalArgumentException.class, () -> svc.create(form("FREE", "a", "내용"), writer));
        assertThrows(IllegalArgumentException.class, () -> svc.create(form("FREE", "제목입니다", "   "), writer));
        assertThrows(IllegalArgumentException.class, () -> svc.create(form("FREE", "x".repeat(101), "내용"), writer));
        verify(mapper, never()).insertPost(any());
    }

    @Test
    void createStoresWriterFromLoginNotFromForm() {
        svc.create(form("QNA", "  질문 있어요  ", "내용"), writer);
        verify(mapper).insertPost(argThat(p -> p.getWriterId().equals(writer.usrId())
                && p.getTitle().equals("질문 있어요") && p.getCtgyCd().equals("QNA")));
    }

    @Test
    void updateKeepsOnlyImagesThatBelongToThePost() {
        when(mapper.selectPostImages(1L)).thenReturn(List.of(FileDbDto.builder().fileId(10L).build()));
        CmntPostSaveReqDto f = form("FREE", "제목입니다", "내용");
        f.setKeepFileIds(List.of(10L, 777L));   // 777 = 다른 글 사진을 끼워 넣으려는 시도
        svc.update(1L, f, writer);
        verify(mapper).insertPostImage(1L, 0, 10L, writer.usrId());
        verify(mapper, never()).insertPostImage(eq(1L), anyInt(), eq(777L), any());
    }

    @Test
    void viewCountNotIncreasedForWriter() {
        svc.detail(1L, writer);
        verify(mapper, never()).increaseViewCount(1L);
        svc.detail(1L, other);
        svc.detail(1L, other);   // 새로고침·댓글 후 돌아오기 → 다시 세지 않음
        verify(mapper, times(1)).increaseViewCount(1L);
    }

    @Test
    void likeToggles() {
        when(mapper.existsLike(1L, other.usrId())).thenReturn(0, 1);
        assertTrue(svc.toggleLike(1L, other).liked());
        verify(mapper).insertLike(1L, other.usrId());
        assertFalse(svc.toggleLike(1L, other).liked());
        verify(mapper).deleteLike(1L, other.usrId());
    }

    @Test
    void replyToReplyAttachesToRootComment() {
        when(mapper.selectComment(5L)).thenReturn(CmntCommentDbDto.builder().cmntId(5L).postId(1L).parentCmntId(3L).build());
        svc.addComment(1L, 5L, "답글의 답글", other);
        verify(mapper).insertComment(argThat(c -> Long.valueOf(3L).equals(c.getParentCmntId())));
    }

    @Test
    void replyToCommentOfAnotherPostRejected() {
        when(mapper.selectComment(5L)).thenReturn(CmntCommentDbDto.builder().cmntId(5L).postId(2L).build());
        assertThrows(IllegalArgumentException.class, () -> svc.addComment(1L, 5L, "답글", other));
    }

    @Test
    void onlyCommentWriterCanDelete() {
        when(mapper.selectComment(7L)).thenReturn(CmntCommentDbDto.builder().cmntId(7L).postId(1L)
                .writerId(writer.usrId()).useYn("Y").build());
        assertThrows(ResponseStatusException.class, () -> svc.deleteComment(7L, other));
        assertEquals(1L, svc.deleteComment(7L, writer));
    }

    @Test
    void commentTreeKeepsDeletedParentOnlyWhenItHasReplies() throws Exception {
        var build = CommunityServiceImpl.class.getDeclaredMethod("buildCommentTree", List.class);
        build.setAccessible(true);
        List<CmntCommentDbDto> flat = List.of(
                CmntCommentDbDto.builder().cmntId(1L).useYn("N").build(),                       // 지워짐 + 답글 있음 → 남김
                CmntCommentDbDto.builder().cmntId(2L).parentCmntId(1L).useYn("Y").build(),
                CmntCommentDbDto.builder().cmntId(3L).useYn("N").build(),                       // 지워짐 + 답글 없음 → 숨김
                CmntCommentDbDto.builder().cmntId(4L).useYn("Y").build());
        @SuppressWarnings("unchecked")
        List<CmntCommentDbDto> tree = (List<CmntCommentDbDto>) build.invoke(null, flat);
        assertEquals(List.of(1L, 4L), tree.stream().map(CmntCommentDbDto::getCmntId).toList());
        assertEquals(1, tree.get(0).getReplies().size());
    }
}
