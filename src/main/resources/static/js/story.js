// 댕댕이 월드 - 댕스토리 글쓰기
// 사진 고르기·빼기·좋아요·댓글은 community.js 를 같이 쓰고, 여기서는 "사진을 누르면 본문에 [사진N] 넣기" 만 한다.

document.addEventListener('DOMContentLoaded', () => {
    const box = document.querySelector('.st-photos');
    const body = document.getElementById('cnts');
    if (!box || !body) return;

    box.addEventListener('click', (e) => {
        if (e.target.closest('.cm-photo-remove')) return;
        const tile = e.target.closest('.cm-photo');
        if (!tile) return;
        const n = [...box.querySelectorAll('.cm-photo')].indexOf(tile) + 1;
        insertAtCursor(body, '\n[사진' + n + ']\n');
        tile.classList.add('st-inserted');
        setTimeout(() => tile.classList.remove('st-inserted'), 600);
    });

    function insertAtCursor(ta, text) {
        const start = ta.selectionStart ?? ta.value.length;
        const end = ta.selectionEnd ?? ta.value.length;
        ta.setRangeText(text, start, end, 'end');
        ta.focus();
        ta.dispatchEvent(new Event('input'));   // 글자 수 표시 갱신
    }
});
