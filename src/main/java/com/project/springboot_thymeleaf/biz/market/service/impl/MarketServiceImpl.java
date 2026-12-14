package com.project.springboot_thymeleaf.biz.market.service.impl;

import com.project.springboot_thymeleaf.biz.file.dto.FileDbDto;
import com.project.springboot_thymeleaf.biz.file.service.FileStorageService;
import com.project.springboot_thymeleaf.biz.market.dto.MarketCategory;
import com.project.springboot_thymeleaf.biz.market.dto.MktChatRoomDbDto;
import com.project.springboot_thymeleaf.biz.market.dto.MktItemDbDto;
import com.project.springboot_thymeleaf.biz.market.dto.MktItemDetailResDto;
import com.project.springboot_thymeleaf.biz.market.dto.MktItemSaveReqDto;
import com.project.springboot_thymeleaf.biz.market.dto.MktListReqDto;
import com.project.springboot_thymeleaf.biz.market.dto.TradeStatus;
import com.project.springboot_thymeleaf.biz.market.mapper.MarketMapper;
import com.project.springboot_thymeleaf.biz.market.service.MarketAiFeedbackService;
import com.project.springboot_thymeleaf.biz.market.service.MarketService;
import com.project.springboot_thymeleaf.global.web.LoginUser;
import com.project.springboot_thymeleaf.global.web.ViewCountGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MarketServiceImpl implements MarketService {

    static final int TITLE_MAX = 60;
    static final int CONTENT_MAX = 5_000;
    static final int REGION_MAX = 50;
    static final String REF_TYPE = "MKT_ITEM";

    private final MarketMapper mapper;
    private final FileStorageService fileStorageService;
    private final ViewCountGuard viewCountGuard;
    private final MarketAiFeedbackService aiFeedback;

    @Override
    public Slice list(MktListReqDto req) {
        List<MktItemDbDto> rows = mapper.selectItemList(req);
        int size = req.getFetchSize() - 1;
        boolean hasNext = rows.size() > size;
        return new Slice(hasNext ? rows.subList(0, size) : rows, hasNext, req.getPageNo());
    }

    @Override
    @Transactional
    public MktItemDetailResDto detail(Long itemId, LoginUser viewer) {
        MktItemDbDto item = findOr404(itemId);
        boolean mine = viewer != null && viewer.is(item.getSellerId());
        // 판매자 본인은 세지 않고, 같은 사람이 30분 안에 다시 열어도 세지 않는다
        if (!mine && viewer != null && viewCountGuard.shouldCount("market:" + itemId + ":" + viewer.usrId())) {
            mapper.increaseViewCount(itemId);
            item.setViewCnt(item.getViewCnt() + 1);
        }
        boolean liked = viewer != null && mapper.existsLike(itemId, viewer.usrId()) > 0;

        MktListReqDto others = new MktListReqDto();
        others.setSellerId(item.getSellerId());
        others.setExcludeItemId(itemId);
        others.setLimit(4);
        List<MktItemDbDto> sellerItems = mapper.selectItemList(others);
        if (sellerItems.size() > 4) sellerItems = sellerItems.subList(0, 4);

        List<MktChatRoomDbDto> buyers = mine ? mapper.selectRoomsByItem(itemId) : List.of();
        Long myRoomId = null;
        if (viewer != null && !mine) {
            MktChatRoomDbDto r = mapper.selectRoomByItemAndBuyer(itemId, viewer.usrId());
            myRoomId = r == null ? null : r.getRoomId();
        }
        return new MktItemDetailResDto(item, mapper.selectItemImages(itemId), liked, mine,
                buyers, sellerItems, myRoomId, mine ? hoursUntilBump(item, LocalDateTime.now()) : 0);
    }

    @Override
    public MktItemDetailResDto editForm(Long itemId, LoginUser user) {
        MktItemDbDto item = findOwnedOr403(itemId, user);
        return new MktItemDetailResDto(item, mapper.selectItemImages(itemId), false, true,
                List.of(), List.of(), null, 0);
    }

    @Override
    public String lastRegion(LoginUser user) {
        return mapper.selectLastRegion(user.usrId());
    }

    @Override
    @Transactional
    public Long create(MktItemSaveReqDto form, LoginUser user) {
        MktItemDbDto item = validate(form);
        item.setSellerId(user.usrId());
        item.setSellerNm(user.usrNm());
        List<FileDbDto> files = fileStorageService.storeImages(form.getImages(), REF_TYPE, user.usrId(), MAX_IMAGES);
        if (files.isEmpty()) {
            throw new IllegalArgumentException("사진을 1장 이상 올려 주세요.");
        }
        mapper.insertItem(item);
        saveImages(item.getItemId(), files.stream().map(FileDbDto::getFileId).toList(), user);
        aiFeedback.posted(item, form.getAiDraftId());
        return item.getItemId();
    }

    @Override
    @Transactional
    public void update(Long itemId, MktItemSaveReqDto form, LoginUser user) {
        findOwnedOr403(itemId, user);
        MktItemDbDto item = validate(form);
        item.setItemId(itemId);
        item.setSellerId(user.usrId());

        // 남길 사진은 실제로 이 상품에 붙어 있던 것만 (다른 상품 사진 ID 를 끼워 넣지 못하게)
        Set<Long> attached = mapper.selectItemImages(itemId).stream().map(FileDbDto::getFileId).collect(Collectors.toSet());
        List<Long> keep = form.getKeepFileIds() == null ? List.of()
                : form.getKeepFileIds().stream().filter(attached::contains).distinct().toList();
        List<FileDbDto> added = fileStorageService.storeImages(form.getImages(), REF_TYPE, user.usrId(),
                Math.max(MAX_IMAGES - keep.size(), 0));
        if (keep.isEmpty() && added.isEmpty()) {
            throw new IllegalArgumentException("사진을 1장 이상 남겨 주세요.");
        }
        mapper.updateItem(item);
        mapper.deleteItemImages(itemId);
        List<Long> all = new ArrayList<>(keep);
        added.forEach(f -> all.add(f.getFileId()));
        saveImages(itemId, all, user);
        aiFeedback.updated(item);
    }

    @Override
    @Transactional
    public void delete(Long itemId, LoginUser user) {
        findOwnedOr403(itemId, user);
        mapper.deleteItem(itemId, user.usrId());
        aiFeedback.deleted(itemId);
    }

    @Override
    @Transactional
    public LikeResult toggleLike(Long itemId, LoginUser user) {
        MktItemDbDto item = findOr404(itemId);
        if (user.is(item.getSellerId())) {
            throw new IllegalArgumentException("내 상품에는 관심을 누를 수 없어요.");
        }
        boolean liked;
        if (mapper.existsLike(itemId, user.usrId()) > 0) {
            mapper.deleteLike(itemId, user.usrId());
            liked = false;
        } else {
            mapper.insertLike(itemId, user.usrId());
            liked = true;
        }
        mapper.refreshLikeCount(itemId);
        return new LikeResult(liked, findOr404(itemId).getLikeCnt());
    }

    @Override
    @Transactional
    public void changeStatus(Long itemId, String status, String buyerId, LoginUser user) {
        MktItemDbDto current = findOwnedOr403(itemId, user);
        TradeStatus s = TradeStatus.of(status);
        if (s == null) {
            throw new IllegalArgumentException("거래 상태가 올바르지 않아요.");
        }
        String buyer = null;
        if (s == TradeStatus.SOLD && buyerId != null && !buyerId.isBlank()) {
            // 이 상품으로 실제 채팅한 사람만 구매자로 지정 가능
            boolean chatted = mapper.selectRoomsByItem(itemId).stream().anyMatch(r -> r.getBuyerId().equals(buyerId));
            if (!chatted) {
                throw new IllegalArgumentException("이 상품으로 채팅한 사람만 구매자로 고를 수 있어요.");
            }
            buyer = buyerId;
        }
        mapper.updateTradeStatus(itemId, user.usrId(), s.name(), buyer);
        aiFeedback.statusChanged(current, TradeStatus.of(current.getTradeStatCd()), s);
    }

    @Override
    @Transactional
    public void bump(Long itemId, LoginUser user) {
        MktItemDbDto item = findOwnedOr403(itemId, user);
        if (item.isSold()) {
            throw new IllegalArgumentException("거래완료된 상품은 끌어올릴 수 없어요.");
        }
        long wait = hoursUntilBump(item, LocalDateTime.now());
        if (wait > 0) {
            throw new IllegalArgumentException(wait + "시간 뒤에 다시 끌어올릴 수 있어요.");
        }
        mapper.bumpItem(itemId, user.usrId());
    }

    // ------------------------------------------------------------------

    static long hoursUntilBump(MktItemDbDto item, LocalDateTime now) {
        LocalDateTime last = item.getBumpDtm() != null ? item.getBumpDtm() : item.getFstRegDtm();
        if (last == null) return 0;
        long remainMin = Duration.between(now, last.plusHours(BUMP_INTERVAL_HOURS)).toMinutes();
        return remainMin <= 0 ? 0 : (remainMin + 59) / 60;
    }

    private MktItemDbDto findOr404(Long itemId) {
        MktItemDbDto item = itemId == null ? null : mapper.selectItem(itemId);
        if (item == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return item;
    }

    private MktItemDbDto findOwnedOr403(Long itemId, LoginUser user) {
        MktItemDbDto item = findOr404(itemId);
        if (!user.is(item.getSellerId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return item;
    }

    static MktItemDbDto validate(MktItemSaveReqDto form) {
        if (MarketCategory.of(form.getCtgyCd()) == null) {
            throw new IllegalArgumentException("카테고리를 선택해 주세요.");
        }
        String title = form.getTitle() == null ? "" : form.getTitle().strip();
        String cnts = form.getCnts() == null ? "" : form.getCnts().strip();
        String region = form.getRegionNm() == null ? "" : form.getRegionNm().strip().replaceAll("\\s+", " ");
        if (title.length() < 2) throw new IllegalArgumentException("제목을 2자 이상 입력해 주세요.");
        if (title.length() > TITLE_MAX) throw new IllegalArgumentException("제목은 " + TITLE_MAX + "자까지 쓸 수 있어요.");
        if (cnts.isEmpty()) throw new IllegalArgumentException("자세한 설명을 입력해 주세요.");
        if (cnts.length() > CONTENT_MAX) throw new IllegalArgumentException("설명은 " + CONTENT_MAX + "자까지 쓸 수 있어요.");
        if (region.length() < 2) throw new IllegalArgumentException("거래 희망 동네를 입력해 주세요. (예: 서울 강남구 역삼동)");
        if (region.length() > REGION_MAX) throw new IllegalArgumentException("동네 이름이 너무 길어요.");

        int price = 0;
        if (!form.isShare()) {
            String raw = form.getPrice() == null ? "" : form.getPrice().replaceAll("[,\\s원]", "");
            if (raw.isEmpty()) throw new IllegalArgumentException("가격을 입력해 주세요. 무료라면 '나눔'을 선택하세요.");
            try {
                long p = Long.parseLong(raw);
                if (p < 0 || p > MAX_PRICE) throw new NumberFormatException();
                price = (int) p;
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("가격은 0원 ~ 1억 원 사이 숫자로 입력해 주세요.");
            }
        }
        return MktItemDbDto.builder()
                .ctgyCd(form.getCtgyCd()).title(title).cnts(cnts).regionNm(region)
                .price(price)
                .priceOfferYn(!form.isShare() && form.isPriceOffer() ? "Y" : "N")
                .build();
    }

    private void saveImages(Long itemId, List<Long> fileIds, LoginUser user) {
        for (int i = 0; i < fileIds.size(); i++) {
            mapper.insertItemImage(itemId, i, fileIds.get(i), user.usrId());
        }
    }
}
