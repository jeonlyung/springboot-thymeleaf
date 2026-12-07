package com.project.springboot_thymeleaf.biz.story.service.impl;

import com.project.springboot_thymeleaf.biz.community.dto.CmntCommentDbDto;
import com.project.springboot_thymeleaf.biz.community.service.impl.CommunityServiceImpl;
import com.project.springboot_thymeleaf.biz.file.dto.FileDbDto;
import com.project.springboot_thymeleaf.biz.file.service.FileStorageService;
import com.project.springboot_thymeleaf.biz.story.dto.StoryBlock;
import com.project.springboot_thymeleaf.biz.story.dto.StoryCategory;
import com.project.springboot_thymeleaf.biz.story.dto.StoryCountDbDto;
import com.project.springboot_thymeleaf.biz.story.dto.StoryDetailResDto;
import com.project.springboot_thymeleaf.biz.story.dto.StoryListReqDto;
import com.project.springboot_thymeleaf.biz.story.dto.StoryPostDbDto;
import com.project.springboot_thymeleaf.biz.story.dto.StorySaveReqDto;
import com.project.springboot_thymeleaf.biz.story.mapper.StoryMapper;
import com.project.springboot_thymeleaf.biz.story.service.StoryService;
import com.project.springboot_thymeleaf.global.web.LoginUser;
import com.project.springboot_thymeleaf.global.web.PageResult;
import com.project.springboot_thymeleaf.global.web.ViewCountGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StoryServiceImpl implements StoryService {

    static final int TITLE_MAX = 100;
    static final int CONTENT_MAX = 20_000;
    static final int DOG_NM_MAX = 20;
    static final int COMMENT_MAX = 1_000;
    static final int WRITER_OTHERS = 3;
    static final String REF_TYPE = "STRY_POST";

    private final StoryMapper mapper;
    private final FileStorageService fileStorageService;
    private final ViewCountGuard viewCountGuard;

    @Override
    public PageResult<StoryPostDbDto> list(StoryListReqDto req) {
        long total = mapper.selectStoryCount(req);
        List<StoryPostDbDto> items = total == 0 ? List.of() : mapper.selectStoryList(req);
        return new PageResult<>(items, req.getPageNo(), req.getSize(), total);
    }

    @Override
    public StoryPostDbDto featured() {
        return mapper.selectFeatured();
    }

    @Override
    public List<StoryPostDbDto> popular(int limit) {
        return mapper.selectPopular(limit);
    }

    @Override
    public Map<String, Long> categoryCounts() {
        Map<String, Long> out = new LinkedHashMap<>();
        for (StoryCategory c : StoryCategory.values()) {
            out.put(c.name(), 0L);
        }
        for (StoryCountDbDto row : mapper.selectCategoryCounts()) {
            out.computeIfPresent(row.getCtgyCd(), (k, v) -> row.getCnt());
        }
        return out;
    }

    @Override
    @Transactional
    public StoryDetailResDto detail(Long postId, LoginUser viewer) {
        StoryPostDbDto post = findOr404(postId);
        boolean mine = viewer != null && viewer.is(post.getWriterId());
        if (!mine && viewer != null && viewCountGuard.shouldCount("story:" + postId + ":" + viewer.usrId())) {
            mapper.increaseViewCount(postId);
            post.setViewCnt(post.getViewCnt() + 1);
        }
        boolean liked = viewer != null && mapper.existsLike(postId, viewer.usrId()) > 0;
        List<FileDbDto> images = mapper.selectStoryImages(postId);
        Body body = toBody(post.getCnts(), images);
        return new StoryDetailResDto(post, images, body.cover(), body.blocks(), liked, mine,
                CommunityServiceImpl.buildCommentTree(mapper.selectComments(postId)),
                mapper.selectWriterOthers(post.getWriterId(), postId, WRITER_OTHERS),
                mapper.selectPrev(postId), mapper.selectNext(postId));
    }

    @Override
    public StoryDetailResDto editForm(Long postId, LoginUser user) {
        StoryPostDbDto post = findOwnedOr403(postId, user);
        return new StoryDetailResDto(post, mapper.selectStoryImages(postId), null, List.of(), false, true,
                List.of(), List.of(), null, null);
    }

    @Override
    @Transactional
    public Long create(StorySaveReqDto form, LoginUser user) {
        StoryPostDbDto post = validate(form);
        post.setWriterId(user.usrId());
        post.setWriterNm(user.usrNm());
        List<FileDbDto> files = fileStorageService.storeImages(form.getImages(), REF_TYPE, user.usrId(), MAX_IMAGES);
        mapper.insertStory(post);
        saveImages(post.getPostId(), files.stream().map(FileDbDto::getFileId).toList(), user);
        return post.getPostId();
    }

    @Override
    @Transactional
    public void update(Long postId, StorySaveReqDto form, LoginUser user) {
        findOwnedOr403(postId, user);
        StoryPostDbDto post = validate(form);
        post.setPostId(postId);
        post.setWriterId(user.usrId());

        // 남길 기존 사진: 이 글에 실제로 붙어 있던 것만 (다른 글의 사진 ID 를 끼워 넣지 못하게), 화면 순서 유지
        Set<Long> attached = mapper.selectStoryImages(postId).stream().map(FileDbDto::getFileId).collect(Collectors.toSet());
        List<Long> keep = form.getKeepFileIds() == null ? List.of()
                : form.getKeepFileIds().stream().filter(attached::contains).distinct().toList();
        int room = MAX_IMAGES - keep.size();
        List<FileDbDto> added = fileStorageService.storeImages(form.getImages(), REF_TYPE, user.usrId(), Math.max(room, 0));

        mapper.updateStory(post);
        mapper.deleteStoryImages(postId);
        List<Long> all = new ArrayList<>(keep);
        added.forEach(f -> all.add(f.getFileId()));
        saveImages(postId, all, user);
    }

    @Override
    @Transactional
    public void delete(Long postId, LoginUser user) {
        findOwnedOr403(postId, user);
        mapper.deleteStory(postId, user.usrId());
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
            // 답글은 1단계까지만: 답글에 답글을 달면 원래 댓글 아래로 붙인다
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

    private StoryPostDbDto findOr404(Long postId) {
        StoryPostDbDto post = postId == null ? null : mapper.selectStory(postId);
        if (post == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return post;
    }

    private StoryPostDbDto findOwnedOr403(Long postId, LoginUser user) {
        StoryPostDbDto post = findOr404(postId);
        if (!user.is(post.getWriterId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return post;
    }

    static StoryPostDbDto validate(StorySaveReqDto form) {
        if (StoryCategory.of(form.getCtgyCd()) == null) {
            throw new IllegalArgumentException("카테고리를 선택해 주세요.");
        }
        String title = form.getTitle() == null ? "" : form.getTitle().strip();
        String cnts = form.getCnts() == null ? "" : form.getCnts().strip();
        String dogNm = form.getDogNm() == null ? "" : form.getDogNm().strip();
        if (title.length() < 2) throw new IllegalArgumentException("제목을 2자 이상 입력해 주세요.");
        if (title.length() > TITLE_MAX) throw new IllegalArgumentException("제목은 " + TITLE_MAX + "자까지 쓸 수 있어요.");
        if (cnts.isEmpty()) throw new IllegalArgumentException("이야기를 입력해 주세요.");
        if (cnts.length() > CONTENT_MAX) throw new IllegalArgumentException("본문은 " + CONTENT_MAX + "자까지 쓸 수 있어요.");
        if (dogNm.length() > DOG_NM_MAX) throw new IllegalArgumentException("댕댕이 이름은 " + DOG_NM_MAX + "자까지 쓸 수 있어요.");
        return StoryPostDbDto.builder().ctgyCd(form.getCtgyCd()).title(title).cnts(cnts)
                .dogNm(dogNm.isEmpty() ? null : dogNm).build();
    }

    private void saveImages(Long postId, List<Long> fileIds, LoginUser user) {
        for (int i = 0; i < fileIds.size(); i++) {
            mapper.insertStoryImage(postId, i, fileIds.get(i), user.usrId());
        }
        mapper.refreshImageCount(postId);
    }

    /** 상세 본문: 맨 위 대표 사진 + 글·사진 조각 */
    record Body(FileDbDto cover, List<StoryBlock> blocks) {}

    /**
     * 본문의 [사진N] 자리에 N번째 사진을 넣는다.
     *  - 첫 번째 사진은 대표 사진으로 맨 위에 나온다. 단, 본문에 [사진1] 을 직접 썼으면 그 자리에 나온다.
     *  - 같은 사진은 한 번만 나온다. 본문에 안 쓴 사진은 글 끝에 차례로 붙는다.
     *  - 없는 번호([사진9] 인데 사진이 3장)는 글자 그대로 둔다.
     */
    static Body toBody(String cnts, List<FileDbDto> images) {
        String text = cnts == null ? "" : cnts;
        Set<Integer> referenced = new HashSet<>();
        Matcher scan = StoryPostDbDto.PHOTO_MARK.matcher(text);
        while (scan.find()) {
            referenced.add(Integer.parseInt(scan.group(1)));
        }
        FileDbDto cover = !images.isEmpty() && !referenced.contains(1) ? images.get(0) : null;
        Set<Integer> used = new HashSet<>();
        if (cover != null) used.add(1);

        List<StoryBlock> blocks = new ArrayList<>();
        StringBuilder pending = new StringBuilder();
        Matcher m = StoryPostDbDto.PHOTO_MARK.matcher(text);
        int last = 0;
        while (m.find()) {
            int n = Integer.parseInt(m.group(1));
            pending.append(text, last, m.start());
            last = m.end();
            if (n < 1 || n > images.size()) {
                pending.append(m.group());          // 없는 번호는 글자 그대로
                continue;
            }
            if (!used.add(n)) continue;              // 이미 나온 사진은 건너뜀
            addText(blocks, pending);
            blocks.add(StoryBlock.image(images.get(n - 1)));
        }
        pending.append(text.substring(last));
        addText(blocks, pending);
        for (int n = 1; n <= images.size(); n++) {
            if (used.add(n)) blocks.add(StoryBlock.image(images.get(n - 1)));
        }
        return new Body(cover, blocks);
    }

    private static void addText(List<StoryBlock> blocks, StringBuilder pending) {
        // 사진 앞뒤의 빈 줄만 정리하고 글 안의 줄바꿈은 그대로 둔다
        String t = pending.toString().strip();
        if (!t.isEmpty()) blocks.add(StoryBlock.text(t));
        pending.setLength(0);
    }
}
