// 댕댕이 월드 - 중고장터 1:1 채팅방
// 3초마다 새 메시지를 묻는다(폴링). 탭이 안 보일 때는 쉬었다가 돌아오면 바로 한 번 확인.
// 메시지는 textContent 로만 넣는다 (상대가 보낸 글에 태그가 있어도 실행되지 않게).

const MKT_POLL_MS = 3000;

const mktChat = document.getElementById('mktChat');
const mktLog = document.getElementById('mktChatLog');
const mktForm = document.getElementById('mktChatForm');
const mktInput = document.getElementById('mktChatInput');

let mktLastId = 0;
let mktTimer = null;
let mktLoading = false;

document.addEventListener('DOMContentLoaded', () => {
    if (!mktChat) return;
    const nav = document.querySelector('.navbar');
    if (nav) document.documentElement.style.setProperty('--nav-h', nav.getBoundingClientRect().height + 'px');

    mktForm.addEventListener('submit', sendMkt);
    mktInput.addEventListener('keydown', (e) => {
        // Enter 전송, Shift+Enter 줄바꿈. isComposing: 한글 조합 중 Enter 로 마지막 글자가 두 번 가는 것 방지
        if (e.key === 'Enter' && !e.shiftKey && !e.isComposing) {
            e.preventDefault();
            mktForm.requestSubmit();
        }
    });
    mktInput.addEventListener('input', () => {
        mktInput.style.height = 'auto';
        mktInput.style.height = mktInput.scrollHeight + 'px';
    });
    document.addEventListener('visibilitychange', () => {
        if (!document.hidden) pollMkt();
    });

    pollMkt();
    mktTimer = setInterval(() => { if (!document.hidden) pollMkt(); }, MKT_POLL_MS);
    mktInput.focus();
});

function mktUrl() {
    return '/market/chats/' + mktChat.dataset.room + '/messages';
}

async function pollMkt() {
    if (mktLoading) return;
    mktLoading = true;
    try {
        const res = await fetch(mktUrl() + '?after=' + mktLastId, { headers: { 'Accept': 'application/json' } });
        if (res.status === 401 || res.status === 403) { clearInterval(mktTimer); return; }
        if (!res.ok) return;
        appendMkt(await res.json());
    } catch (e) {
        // 네트워크가 잠깐 끊겨도 다음 주기에 다시 시도
    } finally {
        mktLoading = false;
    }
}

function appendMkt(list) {
    if (!list.length) return;
    const nearBottom = mktLog.scrollHeight - mktLog.scrollTop - mktLog.clientHeight < 80;
    list.forEach(m => {
        if (m.msgId <= mktLastId) return;    // 보내기 응답과 폴링이 겹쳐도 한 번만
        mktLastId = m.msgId;
        const row = document.createElement('div');
        row.className = 'mkt-msg' + (m.mine ? ' mine' : '');
        const bubble = document.createElement('div');
        bubble.className = 'mkt-bubble';
        bubble.textContent = m.text;
        const time = document.createElement('span');
        time.className = 'mkt-msg-time';
        time.textContent = m.time;
        row.append(bubble, time);
        mktLog.appendChild(row);
    });
    if (nearBottom || list.some(m => m.mine)) mktLog.scrollTop = mktLog.scrollHeight;
}

async function sendMkt(e) {
    e.preventDefault();
    const text = mktInput.value.trim();
    if (!text) return;
    const btn = mktForm.querySelector('button');
    btn.disabled = true;
    try {
        const res = await fetch(mktUrl(), {
            method: 'POST',
            headers: { 'Content-Type': 'application/json', 'Accept': 'application/json' },
            body: JSON.stringify({ text })
        });
        const data = await res.json();
        if (!res.ok) { alert(data.message || '메시지를 보내지 못했어요.'); return; }
        mktInput.value = '';
        mktInput.style.height = 'auto';
        await pollMkt();          // 그사이 상대가 보낸 것까지 순서대로
        appendMkt([data]);
    } catch (err) {
        alert('메시지를 보내지 못했어요. 잠시 후 다시 시도해 주세요.');
    } finally {
        btn.disabled = false;
        mktInput.focus();
    }
}
