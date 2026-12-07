package com.project.springboot_thymeleaf.biz.community.service.impl;

import com.project.springboot_thymeleaf.biz.community.dto.CmntCommentDbDto;
import com.project.springboot_thymeleaf.biz.community.dto.CmntListReqDto;
import com.project.springboot_thymeleaf.biz.community.dto.CmntPostDbDto;
import com.project.springboot_thymeleaf.biz.community.dto.CmntPostDetailResDto;
import com.project.springboot_thymeleaf.biz.community.dto.CmntPostSaveReqDto;
import com.project.springboot_thymeleaf.biz.community.dto.CommunityCategory;
import com.project.springboot_thymeleaf.biz.community.mapper.CommunityMapper;
import com.project.springboot_thymeleaf.biz.community.service.CommunityService;
import com.project.springboot_thymeleaf.biz.file.dto.FileDbDto;
import com.project.springboot_thymeleaf.biz.file.service.FileStorageService;
import com.project.springboot_thymeleaf.global.web.LoginUser;
import com.project.springboot_thymeleaf.global.web.PageResult;
import com.project.springboot_thymeleaf.global.web.ViewCountGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CommunityServiceImpl implements CommunityService {

    static final int TITLE_MAX = 100;
    static final int CONTENT_MAX = 10_000;
    static final int COMMENT_MAX = 1_000;
    static final String REF_TYPE = "CMNT_POST";

    private final CommunityMapper mapper;
    private final FileStorageService fileStorageService;
    private final ViewCountGuard viewCountGuard;

    @Override
    public PageResult<CmntPostDbDto> list(CmntListReqDto req) {
        long total = mapper.selectPostCount(req);
        List<CmntPostDbDto> items = total == 0 ? List.of() : mapper.selectPostList(req);
        return new PageResult<>(items, req.getPageNo(), req.getSize(), total);
    }

    @Override
    public List<CmntPostDbDto> notices() {
        return mapper.selectNoticeList();
    }

    @Override
    @Transactional
    public CmntPostDetailResDto detail(Long postId, LoginUser viewer) {
        CmntPostDbDto post = findOr404(postId);
        boolean mine = viewer != null && viewer.is(post.getWriterId());
        // 작성자 본인은 세지 않고, 같은 사람이 30분 안에 다시 열어도 세지 않는다
        if (!mine && viewer != null && viewCountGuard.shouldCount("board:" + postId + ":" + viewer.usrId())) {
            mapper.increaseViewCount(postId);
            post.setViewCnt(post.getViewCnt() + 1);
        }
        boolean liked = viewer != null && mapper.existsLike(postId, viewer.usrId()) > 0;
        return new CmntPostDetailResDto(post, mapper.selectPostImages(postId), liked, mine,
                buildCommentTree(mapper.selectComments(postId)));
    }

    @Override
    public CmntPostDetailResDto editForm(Long postId, LoginUser user) {
        CmntPostDbDto post = findOwnedOr403(postId, user);
        return new CmntPostDetailResDto(post, mapper.selectPostImages(postId), false, true, List.of());
    }

    @Override
    @Transactional
    public Long create(CmntPostSaveReqDto form, LoginUser user) {
        CmntPostDbDto post = validate(form);
        post.setWriterId(user.usrId());
        post.setWriterNm(user.usrNm());
        List<FileDbDto> files = fileStorageService.storeImages(form.getImages(), REF_TYPE, user.usrId(), MAX_IMAGES);
        mapper.insertPost(post);
        saveImages(post.getPostId(), files.stream().map(FileDbDto::getFileId).toList(), user);
        return post.getPostId();
    }

    @Override
    @Transactional
    public void update(Long postId, CmntPostSaveReqDto form, LoginUser user) {
        findOwnedOr403(postId, user);
        CmntPostDbDto post = validate(form);
        post.setPostId(postId);
        post.setWriterId(user.usrId());

        // 남길 기존 사진: 화면이 보낸 ID 중 실제로 이 글에 붙어 있던 것만 (다른 글의 사진 ID 를 끼워 넣지 못하게)
        Set<Long> attached = mapper.selectPostImages(postId).stream().map(FileDbDto::getFileId).collect(Collectors.toSet());
        List<Long> keep = form.getKeepFileIds() == null ? List.of()
                : form.getKeepFileIds().stream().filter(attached::contains).distinct().toList();
        int room = MAX_IMAGES - keep.size();
        List<FileDbDto> added = fileStorageService.storeImages(form.getImages(), REF_TYPE, user.usrId(), Math.max(room, 0));

        mapper.updatePost(post);
        mapper.deletePostImages(postId);
        List<Long> all = new ArrayList<>(keep);
        added.forEach(f -> all.add(f.getFileId()));
        saveImages(postId, all, user);
    }

    @Override
    @Transactional
    public void delete(Long postId, LoginUser user) {
        findOwnedOr403(postId, user);
        mapper.deletePost(postId, user.usrId());
    }

    @Override
    @Transactional
    public LikeResult toggleLike(Long postId, LoginUser user) {
        findOr404(postId);
        boolean liked;
        if (mapper.existsLike(postId, user.usrId()) > 0) {
            mapper.deleteLike(postId, user.usrId());
            liked = false;
        } else {
            mapper.insertLike(postId, user.usrId());
            liked = true;
        }
        mapper.refreshLikeCount(postId);
        return new LikeResult(liked, findOr404(postId).getLikeCnt());
    }

    @Override
    @Transactional
    public void addComment(Long postId, Long parentCmntId, String cnts, LoginUser user) {
        findOr404(postId);
        String text = cnts == null ? "" : cnts.strip();
        if (text.isEmpty()) {
            throw new IllegalArgumentException("댓글 내용을 입력해 주세요.");
        }
        if (text.length() > COMMENT_MAX) {
            throw new IllegalArgumentException("댓글은 " + COMMENT_MAX + "자까지 쓸 수 있어요.");
        }
        Long parent = null;
        if (parentCmntId != null) {
            CmntCommentDbDto p = mapper.selectComment(parentCmntId);
            if (p == null || !postId.equals(p.getPostId())) {
                throw new IllegalArgumentException("답글을 달 댓글을 찾을 수 없어요.");
            }
            // 대댓글은 1단계까지만: 답글에 답글을 달면 원래 댓글 아래로 붙인다
            parent = p.getParentCmntId() != null ? p.getParentCmntId() : p.getCmntId();
        }
        mapper.insertComment(CmntCommentDbDto.builder()
                .postId(postId).parentCmntId(parent).cnts(text)
                .writerId(user.usrId()).writerNm(user.usrNm()).build());
        mapper.refreshCommentCount(postId);
    }

    @Override
    @Transactional
    public Long deleteComment(Long cmntId, LoginUser user) {
        CmntCommentDbDto c = mapper.selectComment(cmntId);
        if (c == null || c.isDeleted()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (!user.is(c.getWriterId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        mapper.deleteComment(cmntId, user.usrId());
        mapper.refreshCommentCount(c.getPostId());
        return c.getPostId();
    }

    // ------------------------------------------------------------------

    private CmntPostDbDto findOr404(Long postId) {
        CmntPostDbDto post = postId == null ? null : mapper.selectPost(postId);
        if (post == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return post;
    }

    private CmntPostDbDto findOwnedOr403(Long postId, LoginUser user) {
        CmntPostDbDto post = findOr404(postId);
        if (!user.is(post.getWriterId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return post;
    }

    static CmntPostDbDto validate(CmntPostSaveReqDto form) {
        if (CommunityCategory.of(form.getCtgyCd()) == null) {
            throw new IllegalArgumentException("카테고리를 선택해 주세요.");
        }
        String title = form.getTitle() == null ? "" : form.getTitle().strip();
        String cnts = form.getCnts() == null ? "" : form.getCnts().strip();
        if (title.length() < 2) throw new IllegalArgumentException("제목을 2자 이상 입력해 주세요.");
        if (title.length() > TITLE_MAX) throw new IllegalArgumentException("제목은 " + TITLE_MAX + "자까지 쓸 수 있어요.");
        if (cnts.isEmpty()) throw new IllegalArgumentException("내용을 입력해 주세요.");
        if (cnts.length() > CONTENT_MAX) throw new IllegalArgumentException("내용은 " + CONTENT_MAX + "자까지 쓸 수 있어요.");
        return CmntPostDbDto.builder().ctgyCd(form.getCtgyCd()).title(title).cnts(cnts).build();
    }

    private void saveImages(Long postId, List<Long> fileIds, LoginUser user) {
        for (int i = 0; i < fileIds.size(); i++) {
            mapper.insertPostImage(postId, i, fileIds.get(i), user.usrId());
        }
        mapper.refreshImageCount(postId);
    }

    /** 평평한 댓글 목록 → 원댓글 + 답글(1단계). 지워진 원댓글은 답글이 있을 때만 남긴다 (댕스토리도 같이 씀) */
    public static List<CmntCommentDbDto> buildCommentTree(List<CmntCommentDbDto> flat) {
        Map<Long, CmntCommentDbDto> roots = new LinkedHashMap<>();
        for (CmntCommentDbDto c : flat) {
            if (c.getParentCmntId() == null) {
                roots.put(c.getCmntId(), c);
            }
        }
        for (CmntCommentDbDto c : flat) {
            if (c.getParentCmntId() != null && !c.isDeleted()) {
                CmntCommentDbDto root = roots.get(c.getParentCmntId());
                if (root != null) root.getReplies().add(c);
            }
        }
        return roots.values().stream().filter(r -> !r.isDeleted() || !r.getReplies().isEmpty()).toList();
    }
}
