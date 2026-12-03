// 댕댕이 월드 - 커뮤니티 (목록·상세·글쓰기 공용)
// 좋아요 토글, 답글 입력창, 삭제 확인, 글자 수, 사진 선택·미리보기·빼기
// 다른 스크립트(nav.js, chatbot.js)와 이름이 겹치지 않게 앞에 cm 을 붙였다.

document.addEventListener('DOMContentLoaded', () => {
    initCmLike();
    initCmReply();
    initCmConfirm();
    initCmCounters();
    initCmPhotos();
    initCmCopyLink();
});

// 좋아요: 서버가 돌려준 값으로만 화면을 바꾼다 (두 번 눌러도 실제 상태와 어긋나지 않게)
function initCmLike() {
    const btn = document.querySelector('.cm-like');
    if (!btn) return;
    btn.addEventListener('click', async () => {
        btn.disabled = true;
        try {
            const res = await fetch(btn.dataset.url, { method: 'POST', headers: { 'Accept': 'application/json' } });
            if (!res.ok) throw new Error();
            const data = await res.json();
            btn.classList.toggle('on', data.liked);
            btn.setAttribute('aria-pressed', String(data.liked));
            btn.querySelector('i').className = data.liked ? 'fas fa-heart' : 'far fa-heart';
            btn.querySelector('.cm-like-count').textContent = data.likeCount;
        } catch (e) {
            alert('잠시 후 다시 시도해 주세요.');
        } finally {
            btn.disabled = false;
        }
    });
}

// 답글 버튼 → 해당 원댓글 아래 입력창 열기
function initCmReply() {
    document.querySelectorAll('[data-reply]').forEach(btn => {
        btn.addEventListener('click', () => {
            const form = document.getElementById('reply-' + btn.dataset.reply);
            if (!form) return;
            form.hidden = !form.hidden;
            if (!form.hidden) form.querySelector('textarea').focus();
        });
    });
}

// data-confirm 이 달린 폼은 제출 전에 한 번 묻는다 (삭제 등)
function initCmConfirm() {
    document.querySelectorAll('form[data-confirm]').forEach(form => {
        form.addEventListener('submit', (e) => {
            if (!window.confirm(form.dataset.confirm)) e.preventDefault();
        });
    });
}

function initCmCounters() {
    document.querySelectorAll('[data-count-for]').forEach(counter => {
        const field = document.getElementById(counter.dataset.countFor);
        if (!field) return;
        const max = field.getAttribute('maxlength');
        const update = () => { counter.textContent = field.value.length + '/' + max; };
        field.addEventListener('input', update);
        update();
    });
}

// 사진: 고를 때마다 한 장씩 별도 input 으로 쪼개 쌓는다.
// (input 하나로 두면 다시 고를 때 앞에 고른 사진이 사라지고, 한 장만 빼는 것도 안 된다)
function initCmPhotos() {
    const box = document.querySelector('.cm-photos');
    if (!box) return;
    const max = Number(box.dataset.max || 5);
    const addLabel = box.querySelector('.cm-photo-add');
    const picker = addLabel.querySelector('input[type=file]');
    const counter = document.querySelector('[data-photo-count]');
    picker.removeAttribute('name');   // 고르는 칸 자체는 전송하지 않는다

    const count = () => box.querySelectorAll('.cm-photo').length;
    const refresh = () => {
        if (counter) counter.textContent = count() + '/' + max;
        addLabel.classList.toggle('full', count() >= max);
    };

    box.addEventListener('click', (e) => {
        const remove = e.target.closest('.cm-photo-remove');
        if (!remove) return;
        const tile = remove.closest('.cm-photo');
        const img = tile.querySelector('img');
        if (img && img.src.startsWith('blob:')) URL.revokeObjectURL(img.src);
        tile.remove();
        refresh();
    });

    picker.addEventListener('change', () => {
        const files = [...picker.files];
        let skipped = 0;
        files.forEach(file => {
            if (!file.type.startsWith('image/')) { skipped++; return; }
            if (file.size > 10 * 1024 * 1024) { skipped++; return; }
            if (count() >= max) { skipped++; return; }
            const tile = document.createElement('div');
            tile.className = 'cm-photo';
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
            btn.className = 'cm-photo-remove';
            btn.setAttribute('aria-label', '사진 빼기');
            btn.textContent = '✕';
            tile.append(img, input, btn);
            box.insertBefore(tile, addLabel);
        });
        picker.value = '';
        refresh();
        if (skipped) alert('사진은 최대 ' + max + '장, 1장당 10MB 이하 이미지만 올릴 수 있어요.');
    });
    refresh();
}

function initCmCopyLink() {
    const btn = document.querySelector('[data-copy-link]');
    if (!btn || !navigator.clipboard) return;
    btn.addEventListener('click', () => {
        navigator.clipboard.writeText(location.href.split('#')[0]).then(() => {
            const old = btn.innerHTML;
            btn.textContent = '복사됨 ✓';
            setTimeout(() => { btn.innerHTML = old; }, 1200);
        });
    });
}
