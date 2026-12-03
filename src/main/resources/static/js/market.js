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
});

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
