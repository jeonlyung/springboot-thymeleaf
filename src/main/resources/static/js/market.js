// 댕댕이 월드 - 중고장터 (목록·상세·글쓰기 공용)
// 더 보기, 관심 토글, 사진 넘기기, 거래상태 선택, 삭제 확인, 판매/나눔 전환·가격 쉼표, 사진 선택
// 다른 스크립트와 이름이 겹치지 않게 앞에 mkt 를 붙였다.

document.addEventListener('DOMContentLoaded', () => {
    initMktMore();
    initMktLike();
    initMktSlides();
    initMktStatus();
    initMktConfirm();
    initMktPrice();
    initMktPhotos();
    initMktAi();
});

// AI 로 판매글 쓰기: 올린 사진(앞에서 data-max-images 장)을 서버로 보내 초안을 받아 빈칸을 채운다.
// 서버가 MARKET_AI_ENABLED=false 면 버튼 자체가 그려지지 않는다.
function initMktAi() {
    const wrap = document.querySelector('.mkt-ai');
    const btn = document.getElementById('mktAiBtn');
    const box = document.querySelector('.mkt-photos');
    if (!wrap || !btn || !box) return;
    const msg = document.getElementById('mktAiMsg');
    const form = box.closest('form');
    const field = (name) => form.querySelector('[name="' + name + '"]');
    const say = (text, kind) => {
        msg.textContent = text;
        msg.className = 'mkt-ai-msg' + (kind ? ' ' + kind : '');
    };

    // 화면 순서대로 사진 파일을 모은다. 수정 화면의 기존 사진은 /files/{id} 에서 받아 온다
    async function collectPhotos(limit) {
        const files = [];
        for (const tile of box.querySelectorAll('.mkt-photo')) {
            if (files.length >= limit) break;
            const input = tile.querySelector('input[type=file]');
            if (input && input.files.length) {
                files.push(input.files[0]);
                continue;
            }
            const img = tile.querySelector('img');
            if (img && img.src) {
                const r = await fetch(img.src);
                if (r.ok) files.push(new File([await r.blob()], 'photo.jpg', { type: r.headers.get('Content-Type') || 'image/jpeg' }));
            }
        }
        return files;
    }

    btn.addEventListener('click', async () => {
        const photos = await collectPhotos(Number(wrap.dataset.maxImages || 1));
        if (!photos.length) {
            say('사진을 먼저 1장 이상 올려 주세요.', 'warn');
            return;
        }
        const title = field('title');
        const cnts = field('cnts');
        if ((title.value.trim() && cnts.value.trim())
            && !window.confirm('지금 적은 제목·설명을 AI 초안으로 바꿀까요?')) {
            return;
        }
        const fd = new FormData();
        photos.forEach(f => fd.append('images', f));
        fd.append('hint', title.value.trim());

        btn.disabled = true;
        wrap.classList.add('loading');
        say('AI 가 사진을 보고 있어요… (1분 정도 걸릴 수 있어요)');
        try {
            const res = await fetch(wrap.dataset.url, { method: 'POST', body: fd, headers: { 'Accept': 'application/json' } });
            const data = await res.json().catch(() => ({}));
            if (!res.ok) throw new Error(data.message || 'AI 가 지금 응답하지 않아요.');
            applyDraft(data);
            const won = n => Number(n).toLocaleString('ko-KR') + '원';
            const range = data.priceSource === 'ml' && data.priceMin != null
                ? ' 추천 가격은 비슷한 상품 시세 기준 ' + won(data.priceMin) + '~' + won(data.priceMax) + '이에요.' : '';
            if (data.degraded) say('AI 가 사진을 충분히 읽지 못해 기본 틀만 채웠어요. 내용을 직접 다듬어 주세요.' + range, 'warn');
            else if (data.mock) say('테스트 모드 초안이에요 (AI 모델 연결 전). 내용을 확인하고 고쳐 주세요.' + range, 'ok');
            else say('AI 초안을 채웠어요. 사진과 다른 부분이 없는지 꼭 확인하고 고쳐 주세요.' + range, 'ok');
        } catch (e) {
            say(e.message, 'warn');
        } finally {
            btn.disabled = false;
            wrap.classList.remove('loading');
        }
    });

    function applyDraft(d) {
        const set = (el, v) => { if (el && v) { el.value = v; el.dispatchEvent(new Event('input')); } };
        const draftId = document.getElementById('mktAiDraftId');
        if (draftId) draftId.value = d.requestId || '';
        set(field('title'), d.title);
        set(field('cnts'), d.cnts);
        const ctgy = field('ctgyCd');
        if (ctgy && d.ctgyCd) ctgy.value = d.ctgyCd;
        if (d.price != null) {
            const share = d.price === 0;
            const radio = form.querySelector('input[name=share][value="' + share + '"]');
            if (radio) { radio.checked = true; radio.dispatchEvent(new Event('change')); }
            if (!share) set(field('price'), String(d.price));
        }
    }
}

// 더 보기: 서버가 같은 카드 조각(HTML)을 내려주면 목록 끝에 붙인다
function initMktMore() {
    const btn = document.getElementById('mktMore');
    const list = document.getElementById('mktList');
    if (!btn || !list) return;
    let page = 1;
    list.querySelectorAll('.mkt-page-flag').forEach(f => f.remove());

    btn.addEventListener('click', async () => {
        btn.disabled = true;
        try {
            const url = btn.dataset.url + (btn.dataset.url.includes('?') ? '&' : '?') + 'page=' + (page + 1);
            const res = await fetch(url, { headers: { 'Accept': 'text/html' } });
            if (!res.ok) throw new Error();
            const tpl = document.createElement('template');
            tpl.innerHTML = await res.text();     // 서버 템플릿이 이스케이프한 HTML
            const flag = tpl.content.querySelector('.mkt-page-flag');
            if (flag) flag.remove();
            list.append(...tpl.content.children);
            page += 1;
            if (!flag || flag.dataset.hasNext !== 'true') btn.remove();
        } catch (e) {
            alert('목록을 더 불러오지 못했어요. 잠시 후 다시 시도해 주세요.');
        } finally {
            btn.disabled = false;
        }
    });
}

// 관심: 서버 응답 값으로만 화면을 바꾼다
function initMktLike() {
    const btn = document.querySelector('.mkt-like');
    if (!btn) return;
    btn.addEventListener('click', async () => {
        btn.disabled = true;
        try {
            const res = await fetch(btn.dataset.url, { method: 'POST', headers: { 'Accept': 'application/json' } });
            const data = await res.json();
            if (!res.ok) { alert(data.message || '잠시 후 다시 시도해 주세요.'); return; }
            btn.classList.toggle('on', data.liked);
            btn.setAttribute('aria-pressed', String(data.liked));
            btn.querySelector('i').className = data.liked ? 'fas fa-heart' : 'far fa-heart';
            const cnt = document.querySelector('.mkt-like-count-text');
            if (cnt) cnt.textContent = data.likeCount;
        } catch (e) {
            alert('잠시 후 다시 시도해 주세요.');
        } finally {
            btn.disabled = false;
        }
    });
}

// 사진 넘기기: 손가락 밀기(scroll-snap) + 좌우 버튼 + 번호
function initMktSlides() {
    const slides = document.getElementById('mktSlides');
    if (!slides) return;
    const no = document.getElementById('mktSlideNo');
    const go = (dir) => slides.scrollBy({ left: dir * slides.clientWidth, behavior: 'smooth' });
    document.querySelector('.mkt-slide-btn.prev')?.addEventListener('click', () => go(-1));
    document.querySelector('.mkt-slide-btn.next')?.addEventListener('click', () => go(1));
    slides.addEventListener('scroll', () => {
        if (no) no.textContent = Math.round(slides.scrollLeft / slides.clientWidth) + 1;
    }, { passive: true });
}

// 거래완료를 고르면 구매자 선택칸을 보여 준다
function initMktStatus() {
    const sel = document.getElementById('mktStatus');
    const buyer = document.getElementById('mktBuyerWrap');
    if (!sel || !buyer) return;
    sel.addEventListener('change', () => { buyer.hidden = sel.value !== 'SOLD'; });
}

function initMktConfirm() {
    document.querySelectorAll('form[data-confirm]').forEach(form => {
        form.addEventListener('submit', (e) => {
            if (!window.confirm(form.dataset.confirm)) e.preventDefault();
        });
    });
}

// 판매하기/나눔하기 전환 + 가격 입력 시 쉼표
function initMktPrice() {
    const wrap = document.getElementById('mktPriceWrap');
    if (!wrap) return;
    const input = wrap.querySelector('input');
    const offer = document.getElementById('mktOfferWrap');
    const radios = document.querySelectorAll('input[name=share]');
    const apply = () => {
        const share = document.querySelector('input[name=share]:checked')?.value === 'true';
        wrap.hidden = share;
        offer.hidden = share;
        input.required = !share;
    };
    radios.forEach(r => r.addEventListener('change', apply));
    input.addEventListener('input', () => {
        const digits = input.value.replace(/[^0-9]/g, '').slice(0, 9);
        input.value = digits ? Number(digits).toLocaleString('ko-KR') : '';
    });
    if (input.value) input.dispatchEvent(new Event('input'));
    apply();
}

// 사진: 고를 때마다 한 장씩 별도 input 으로 쪼개 쌓는다 (다시 골라도 앞 사진이 사라지지 않고, 한 장씩 뺄 수 있게)
function initMktPhotos() {
    const box = document.querySelector('.mkt-photos');
    if (!box) return;
    const max = Number(box.dataset.max || 10);
    const addLabel = box.querySelector('.mkt-photo-add');
    const picker = addLabel.querySelector('input[type=file]');
    const counter = box.querySelector('[data-photo-count]');
    const count = () => box.querySelectorAll('.mkt-photo').length;
    const refresh = () => { counter.textContent = count() + '/' + max; };

    box.addEventListener('click', (e) => {
        const remove = e.target.closest('.mkt-photo-remove');
        if (!remove) return;
        const tile = remove.closest('.mkt-photo');
        const img = tile.querySelector('img');
        if (img && img.src.startsWith('blob:')) URL.revokeObjectURL(img.src);
        tile.remove();
        refresh();
    });

    picker.addEventListener('change', () => {
        let skipped = 0;
        [...picker.files].forEach(file => {
            if (!file.type.startsWith('image/') || file.size > 10 * 1024 * 1024 || count() >= max) { skipped++; return; }
            const tile = document.createElement('div');
            tile.className = 'mkt-photo';
            const img = document.createElement('img');
            img.src = URL.createObjectURL(file);
            img.alt = '';
            const input = document.createElement('input');
            input.type = 'file';
            input.name = 'images';
            input.hidden = true;
            const dt = new DataTransfer();
            dt.items.add(file);
            input.files = dt.files;
            const btn = document.createElement('button');
            btn.type = 'button';
            btn.className = 'mkt-photo-remove';
            btn.setAttribute('aria-label', '사진 빼기');
            btn.textContent = '✕';
            tile.append(img, input, btn);
            box.appendChild(tile);
        });
        picker.value = '';
        refresh();
        if (skipped) alert('사진은 최대 ' + max + '장, 1장당 10MB 이하 이미지만 올릴 수 있어요.');
    });

    // 사진 없이 제출하지 않게 (서버도 한 번 더 막는다)
    box.closest('form').addEventListener('submit', (e) => {
        if (count() === 0) {
            e.preventDefault();
            alert('사진을 1장 이상 올려 주세요.');
        }
    });
    refresh();
}
