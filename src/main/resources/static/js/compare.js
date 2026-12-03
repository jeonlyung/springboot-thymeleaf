// 댕댕이 월드 - AI 답변 비교 (ChatHub 방식)
// 패널 = (연결 대상 + 모델). 질문 하나를 /compare/chat 으로 보내면 서버가 패널별로 동시에 호출하고,
// 답변 조각을 한 SSE 스트림에 섞어서 보내 준다. 조각마다 panel(p1~p4) 이 붙어 있어 해당 패널에 이어 붙인다.
// layout.html 의 chatbot.js 와 같은 페이지에 올라가므로 전역 이름 앞에 compare 를 붙였다.

// Constants
const COMPARE_STATE_KEY = 'dd-compare-state';
const COMPARE_SEND_LIMIT = 10;                 // 패널별로 서버에 보내는 최근 메시지 수 (서버 compare.max-history 와 맞춤)
const COMPARE_PANEL_IDS = ['p1', 'p2', 'p3', 'p4'];

// State
let compareConfig = { enabled: false, maxPanels: 4, maxQuestionLength: 2000, targets: [] };
let compareLayout = 4;                         // 보이는 패널 수
let compareGridLayout = 4;                     // All-In-One 으로 돌아갈 때의 분할
let compareFocus = false;                      // 사이드바에서 모델 하나를 고른 단독 모드
let compareBusy = false;
let compareAbort = null;
const comparePanels = {};                      // 패널 id → { target, model, history, dom... }

// DOM Elements
const compareApp = document.getElementById('chApp');
const compareGrid = document.getElementById('chGrid');
const compareModelNav = document.getElementById('chModelNav');
const compareAllInOne = document.getElementById('chAllInOne');
const compareNotice = document.getElementById('chNotice');
const compareForm = document.getElementById('chForm');
const compareInput = document.getElementById('chInput');
const compareSend = document.getElementById('chSend');
const compareStop = document.getElementById('chStop');
const compareLayoutButtons = document.querySelectorAll('.ch-layout-btn');

// Initialize
document.addEventListener('DOMContentLoaded', () => {
    if (!compareApp) return;
    fitCompareHeight();
    window.addEventListener('resize', fitCompareHeight);
    initCompareEventListeners();
    loadCompareTargets();
});

// 상단 메뉴 높이만큼 빼서 화면을 꽉 채운다
function fitCompareHeight() {
    const nav = document.querySelector('.navbar');
    const top = nav ? nav.getBoundingClientRect().height : 76;
    document.documentElement.style.setProperty('--ch-top', top + 'px');
}

// Event Listeners
function initCompareEventListeners() {
    compareForm.addEventListener('submit', handleCompareSubmit);

    // Enter 는 전송, Shift+Enter 는 줄바꿈. isComposing 을 안 보면 한글 마지막 글자가 두 번 전송된다
    compareInput.addEventListener('keydown', (e) => {
        if (e.key === 'Enter' && !e.shiftKey && !e.isComposing) {
            e.preventDefault();
            compareForm.requestSubmit();
        }
    });

    compareInput.addEventListener('input', () => {
        compareInput.style.height = 'auto';
        compareInput.style.height = compareInput.scrollHeight + 'px';
        compareInput.style.overflowY = compareInput.scrollHeight > compareInput.clientHeight ? 'auto' : 'hidden';
    });

    compareStop.addEventListener('click', () => {
        if (compareAbort) compareAbort.abort();
    });

    compareLayoutButtons.forEach(btn => {
        btn.addEventListener('click', () => {
            compareFocus = false;
            compareGridLayout = Number(btn.dataset.layout);
            setCompareLayout(compareGridLayout);
        });
    });

    compareAllInOne.addEventListener('click', () => {
        compareFocus = false;
        setCompareLayout(compareGridLayout);
        closeCompareSide();
    });

    document.getElementById('chSideOpen').addEventListener('click', () => compareApp.classList.add('side-open'));
    document.getElementById('chSideClose').addEventListener('click', closeCompareSide);
}

function closeCompareSide() {
    compareApp.classList.remove('side-open');
}

// Load Targets
function loadCompareTargets() {
    fetch('/compare/targets', { headers: { 'Accept': 'application/json' } })
        .then(res => {
            // 로그인이 풀렸으면 로그인 화면 HTML 이 온다
            if (!res.ok || !(res.headers.get('content-type') || '').includes('json')) throw new Error('auth');
            return res.json();
        })
        .then(config => {
            compareConfig = config;
            compareInput.maxLength = config.maxQuestionLength;
            if (!config.enabled) {
                showCompareNotice('AI 비교 기능이 꺼져 있습니다. (compare.enabled)');
                compareSend.disabled = true;
                return;
            }
            restoreCompareState();
            renderCompareSide();
            setCompareLayout(compareLayout);
            if (!config.targets.some(t => t.available)) {
                showCompareNotice('사용할 수 있는 AI 가 없습니다. 서버 환경변수에 API 키를 넣고 재시작하세요.');
            }
        })
        .catch(() => {
            showCompareNotice('AI 목록을 불러오지 못했습니다. 다시 로그인한 뒤 새로고침해 주세요.');
            compareSend.disabled = true;
        });
}

function findCompareTarget(id) {
    return compareConfig.targets.find(t => t.id === id);
}

// 패널 배치·모델 선택 복원. 없거나 지금 설정과 안 맞으면 대상 순서대로 기본 모델을 배치
function restoreCompareState() {
    let saved = {};
    try {
        saved = JSON.parse(sessionStorage.getItem(COMPARE_STATE_KEY) || '{}');
    } catch (e) {
        saved = {};
    }
    const max = Math.min(compareConfig.maxPanels, COMPARE_PANEL_IDS.length);
    compareGridLayout = [1, 2, 3, 4].includes(saved.layout) && saved.layout <= max ? saved.layout : Math.min(4, max);
    compareLayout = compareGridLayout;

    COMPARE_PANEL_IDS.forEach((id, i) => {
        const fallback = compareConfig.targets[i % compareConfig.targets.length];
        const s = (saved.panels || {})[id] || {};
        const target = findCompareTarget(s.target) || fallback;
        const model = target.models.includes(s.model) ? s.model : target.defaultModel;
        comparePanels[id] = { id, target: target.id, model: model || '', history: [], state: 'idle' };
    });
}

function saveCompareState() {
    const panels = {};
    COMPARE_PANEL_IDS.forEach(id => {
        panels[id] = { target: comparePanels[id].target, model: comparePanels[id].model };
    });
    sessionStorage.setItem(COMPARE_STATE_KEY, JSON.stringify({ layout: compareGridLayout, panels }));
}

function showCompareNotice(text) {
    compareNotice.textContent = text || '';
    compareNotice.hidden = !text;
}

// Avatar: 회사 로고 대신 대상 색 원 + 첫 글자
function compareAvatar(target, large) {
    const av = document.createElement('span');
    av.className = 'ch-av' + (large ? ' lg' : '') + (target.available ? '' : ' off');
    av.style.setProperty('--c', target.color);
    av.textContent = target.name.charAt(0).toUpperCase();
    return av;
}

// Render Sidebar
// 대상별 그룹: 키가 있으면 모델 목록, 없으면 "키 설정 필요" 한 줄
function renderCompareSide() {
    compareModelNav.textContent = '';
    const focused = compareFocus ? comparePanels.p1 : null;

    compareConfig.targets.forEach(t => {
        const title = document.createElement('div');
        title.className = 'ch-group-title';
        title.append(compareAvatar(t), document.createTextNode(t.name));
        if (!t.available) {
            const key = document.createElement('span');
            key.className = 'ch-key';
            key.textContent = '🔑 키 필요';
            title.appendChild(key);
        }
        compareModelNav.appendChild(title);

        if (!t.available) {
            const item = document.createElement('div');
            item.className = 'ch-model-item locked';
            item.title = t.reason;
            item.textContent = t.keyEnv ? t.keyEnv + ' 설정 필요' : t.reason;
            compareModelNav.appendChild(item);
            return;
        }
        t.models.forEach(m => {
            const item = document.createElement('button');
            item.type = 'button';
            item.className = 'ch-model-item' + (focused && focused.target === t.id && focused.model === m ? ' active' : '');
            item.title = t.name + ' · ' + m;
            const label = document.createElement('span');
            label.textContent = m;
            item.appendChild(label);
            item.addEventListener('click', () => focusCompareModel(t.id, m));
            compareModelNav.appendChild(item);
        });
    });
    compareAllInOne.classList.toggle('active', !compareFocus);
}

// 사이드바에서 모델 하나를 고르면 그 모델 단독 화면(1분할)으로
function focusCompareModel(targetId, model) {
    if (compareBusy) return;
    const p = comparePanels.p1;
    if (p.target !== targetId || p.model !== model) {
        p.target = targetId;
        p.model = model;
        renderComparePanelHead(p);
    }
    compareFocus = true;
    setCompareLayout(1);
    closeCompareSide();
}

// Layout
function setCompareLayout(n) {
    compareLayout = n;
    compareGrid.dataset.layout = String(n);
    compareLayoutButtons.forEach(b => b.classList.toggle('active', !compareFocus && Number(b.dataset.layout) === n));
    compareGrid.textContent = '';
    COMPARE_PANEL_IDS.slice(0, n).forEach(id => compareGrid.appendChild(getComparePanelDom(comparePanels[id]).root));
    renderCompareSide();
    saveCompareState();
}

// Panel DOM: 한 번 만들고 재사용 (분할을 바꿔도 대화가 남게)
function getComparePanelDom(p) {
    if (p.root) return p;

    p.root = document.createElement('article');
    p.root.className = 'ch-panel';

    const head = document.createElement('header');
    head.className = 'ch-panel-head';
    p.avSlot = document.createElement('span');
    p.nameEl = document.createElement('span');
    p.nameEl.className = 'ch-panel-name';

    // 모델 드롭다운: 대상별 optgroup. 키 없는 대상도 고를 수 있게 두고, 패널에 키 안내를 띄운다
    p.select = document.createElement('select');
    p.select.className = 'ch-model-select';
    p.select.setAttribute('aria-label', '모델 선택');
    p.select.addEventListener('change', () => {
        const [target, ...rest] = p.select.value.split('|');
        p.target = target;
        p.model = rest.join('|');
        renderComparePanelHead(p);
        renderCompareLog(p);
        saveCompareState();
        if (compareFocus) renderCompareSide();
    });

    p.statusEl = document.createElement('span');
    p.statusEl.className = 'ch-status';
    p.statusEl.hidden = true;
    const spacer = document.createElement('span');
    spacer.className = 'ch-spacer';

    p.copyBtn = compareIconButton('fa-regular fa-copy', '마지막 답변 복사', () => copyCompareAnswer(p));
    p.clearBtn = compareIconButton('fa-solid fa-broom', '이 패널 대화 지우기', () => {
        if (compareBusy) return;
        p.history = [];
        renderCompareLog(p);
    });

    head.append(p.avSlot, p.nameEl, p.select, p.statusEl, spacer, p.copyBtn, p.clearBtn);

    p.log = document.createElement('div');
    p.log.className = 'ch-log';

    p.root.append(head, p.log);
    renderComparePanelHead(p);
    renderCompareLog(p);
    return p;
}

function compareIconButton(icon, title, onClick) {
    const b = document.createElement('button');
    b.type = 'button';
    b.className = 'ch-icon-btn';
    b.title = title;
    const i = document.createElement('i');
    i.className = icon;
    b.appendChild(i);
    b.addEventListener('click', onClick);
    return b;
}

function renderComparePanelHead(p) {
    if (!p.root) return;
    const t = findCompareTarget(p.target);
    p.avSlot.replaceChildren(compareAvatar(t));
    p.nameEl.textContent = t.name;

    p.select.textContent = '';
    compareConfig.targets.forEach(target => {
        const group = document.createElement('optgroup');
        group.label = target.name + (target.available ? '' : ' (🔑 키 필요)');
        const models = target.available && target.models.length ? target.models : [''];
        models.forEach(m => {
            const opt = document.createElement('option');
            opt.value = target.id + '|' + m;
            opt.textContent = m || '키를 설정하면 사용 가능';
            group.appendChild(opt);
        });
        p.select.appendChild(group);
    });
    p.select.value = p.target + '|' + (t.available ? p.model : '');
}

// 패널 대화 다시 그리기 (빈 패널이면 안내 문구)
function renderCompareLog(p) {
    p.log.textContent = '';
    const t = findCompareTarget(p.target);
    if (!t.available) {
        p.log.appendChild(compareKeyNotice(t));
        return;
    }
    if (p.history.length === 0) {
        const empty = document.createElement('div');
        empty.className = 'ch-empty';
        const name = document.createElement('b');
        name.textContent = t.name;
        const model = document.createElement('span');
        model.textContent = p.model;
        const hint = document.createElement('span');
        hint.textContent = '아래에 질문을 입력하면 여기에 답변이 나타납니다.';
        empty.append(compareAvatar(t, true), name, model, hint);
        if (t.note) {
            const note = document.createElement('small');
            note.textContent = t.note;
            empty.appendChild(note);
        }
        p.log.appendChild(empty);
        return;
    }
    p.history.forEach(m => {
        addCompareMessage(p, m.role, m.content);
        if (m.metrics) p.log.appendChild(compareMetricsLine(m.metrics, m.best));
    });
}

// 키가 없는 대상: 어떤 환경변수에 키를 넣으면 되는지 안내
function compareKeyNotice(t) {
    const box = document.createElement('div');
    box.className = 'ch-empty';
    const title = document.createElement('b');
    title.textContent = '🔑 API 키를 설정하면 바로 사용할 수 있어요';
    const reason = document.createElement('span');
    reason.textContent = t.name + ': ' + t.reason;
    box.append(compareAvatar(t, true), title, reason);
    if (t.keyEnv) {
        const code = document.createElement('code');
        code.textContent = t.keyEnv + '=...';
        const how = document.createElement('small');
        how.textContent = '서버 환경변수에 넣고 재시작하면 모델 목록이 자동으로 채워집니다.';
        box.append(code, how);
    }
    return box;
}

function addCompareMessage(p, role, text) {
    const el = document.createElement('div');
    el.className = 'ch-msg ' + role;
    el.textContent = text;   // textContent: 답변에 태그가 섞여 와도 글자로만 보인다 (XSS 방지)
    p.log.appendChild(el);
    p.log.scrollTop = p.log.scrollHeight;
    return el;
}

function setCompareStatus(p, text, cls) {
    p.statusEl.hidden = !text;
    p.statusEl.textContent = text || '';
    p.statusEl.className = 'ch-status' + (cls ? ' ' + cls : '');
}

function copyCompareAnswer(p) {
    const last = [...p.history].reverse().find(m => m.role === 'assistant');
    const text = p.state === 'running' ? p.text : (last ? last.content : '');
    if (!text || !navigator.clipboard) return;
    navigator.clipboard.writeText(text).then(() => {
        const icon = p.copyBtn.querySelector('i');
        icon.className = 'fa-solid fa-check';
        setTimeout(() => { icon.className = 'fa-regular fa-copy'; }, 1200);
    });
}

// Handle Submit
function handleCompareSubmit(e) {
    e.preventDefault();
    const question = compareInput.value.trim();
    if (!question || compareBusy) return;

    const visible = COMPARE_PANEL_IDS.slice(0, compareLayout).map(id => comparePanels[id]);
    const ready = visible.filter(p => findCompareTarget(p.target).available && p.model);
    if (ready.length === 0) {
        showCompareNotice('질문을 보낼 수 있는 AI 가 없습니다. 패널에서 사용 가능한 모델을 고르거나 API 키를 설정하세요.');
        return;
    }
    showCompareNotice(ready.length < visible.length ? '키가 없는 패널은 건너뛰고 보냅니다.' : '');
    compareInput.value = '';
    compareInput.style.height = 'auto';
    sendCompareQuestion(question, ready);
}

// Send Question
async function sendCompareQuestion(question, panels) {
    setCompareBusy(true);
    compareAbort = new AbortController();

    const payload = panels.map(p => ({
        id: p.id,
        target: p.target,
        model: p.model,
        history: p.history.slice(-(COMPARE_SEND_LIMIT - 1)).map(m => ({ role: m.role, content: m.content }))
    }));

    panels.forEach(p => {
        if (p.history.length === 0) p.log.textContent = '';   // 빈 패널 안내 지우기
        addCompareMessage(p, 'user', question);
        p.answerEl = addCompareMessage(p, 'assistant', '');
        p.answerEl.classList.add('typing');
        p.text = '';
        p.state = 'running';
        p.metrics = null;
        setCompareStatus(p, '연결 중', 'running');
    });

    try {
        const res = await fetch('/compare/chat', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json', 'Accept': 'text/event-stream' },
            body: JSON.stringify({ question, panels: payload }),
            signal: compareAbort.signal
        });
        const type = res.headers.get('content-type') || '';
        if (!type.includes('text/event-stream') || !res.body) {
            // 세션이 만료되면 로그인 화면(HTML)으로 리다이렉트된 응답이 온다
            failCompare(panels, res.redirected ? '로그인이 필요합니다. 다시 로그인해 주세요.' : '요청에 실패했습니다.');
            return;
        }
        await readCompareStream(res.body, panels);
        failCompare(panels, '연결이 끊겼습니다.');   // [DONE] 전에 끊긴 패널만 해당
    } catch (err) {
        if (err.name === 'AbortError') {
            panels.forEach(p => {
                if (p.state !== 'running') return;
                p.state = 'stopped';
                p.answerEl.classList.remove('typing');
                if (!p.text) p.answerEl.textContent = '(중지됨)';
                setCompareStatus(p, '중지됨', 'stopped');
            });
        } else {
            failCompare(panels, '서버와 연결할 수 없습니다.');
        }
    } finally {
        finishCompare(question, panels);
        compareAbort = null;
        setCompareBusy(false);
        compareInput.focus();
    }
}

// SSE 는 빈 줄('\n\n')로 이벤트가 나뉜다. 청크가 이벤트 중간에서 끊겨 올 수 있어 버퍼에 쌓아 두고 완성된 블록만 처리
async function readCompareStream(body, panels) {
    const reader = body.getReader();
    const decoder = new TextDecoder('utf-8');
    let buffer = '';

    for (;;) {
        const { value, done } = await reader.read();
        if (done) return;
        buffer += decoder.decode(value, { stream: true });

        let end;
        while ((end = buffer.indexOf('\n\n')) >= 0) {
            const block = buffer.slice(0, end);
            buffer = buffer.slice(end + 2);
            const parsed = parseCompareEvent(block);
            if (!parsed) continue;
            if (parsed.done) return;
            if (parsed.event === 'error') {
                // 요청 자체 오류 (검증 실패, 호출 한도 등) → 모든 패널에 같은 메시지
                failCompare(panels, parsed.payload.message || '오류가 발생했습니다.');
                return;
            }
            applyCompareEvent(parsed.payload);
        }
    }
}

function parseCompareEvent(block) {
    let event = 'message';
    const data = [];
    block.split('\n').forEach(line => {
        if (line.startsWith('event:')) event = line.slice(6).trim();
        else if (line.startsWith('data:')) data.push(line.slice(5).replace(/^ /, ''));
    });
    if (data.length === 0) return null;
    const raw = data.join('\n');
    if (raw === '[DONE]') return { done: true };
    try {
        return { event, payload: JSON.parse(raw) };
    } catch (e) {
        return null;
    }
}

function applyCompareEvent(ev) {
    const p = comparePanels[ev.panel];
    if (!p || p.state !== 'running') return;

    if (ev.type === 'start') {
        setCompareStatus(p, '생성 중', 'running');
    } else if (ev.type === 'delta') {
        p.text += ev.delta;
        p.answerEl.textContent = p.text;
        p.log.scrollTop = p.log.scrollHeight;
    } else if (ev.type === 'done') {
        p.state = 'done';
        p.metrics = { ttft: ev.ttftMs, total: ev.totalMs, chars: ev.chars };
        p.answerEl.classList.remove('typing');
        if (!p.text) p.answerEl.textContent = '(빈 응답)';
        setCompareStatus(p, '완료', 'done');
    } else if (ev.type === 'error') {
        markCompareError(p, ev.message);
    }
}

function markCompareError(p, message) {
    p.state = 'error';
    p.answerEl.classList.remove('typing');
    p.answerEl.className = 'ch-msg error';
    p.answerEl.textContent = message || '호출 실패';
    setCompareStatus(p, '오류', 'error');
}

function failCompare(panels, message) {
    panels.forEach(p => {
        if (p.state === 'running') markCompareError(p, message);
    });
}

// Finish
// 정상 완료된 패널만 이력에 넣는다. 실패/중지된 질문은 이력에서 빠져 다음 질문에 영향을 주지 않는다.
// (화면에는 그대로 남아 있다가, 패널을 다시 그리면 사라진다)
function finishCompare(question, panels) {
    const done = panels.filter(p => p.state === 'done' && p.metrics);
    const fastest = (key) => done.length < 2 ? null
        : done.filter(p => p.metrics[key] != null).reduce((a, b) => (a && a.metrics[key] <= b.metrics[key] ? a : b), null);
    const firstWinner = fastest('ttft');
    const totalWinner = fastest('total');

    panels.forEach(p => {
        if (p.state !== 'done' || !p.text) return;
        const best = [];
        if (p === firstWinner) best.push('⚡ 첫 글자 가장 빠름');
        if (p === totalWinner) best.push('🏁 완료 가장 빠름');
        p.history.push({ role: 'user', content: question },
                       { role: 'assistant', content: p.text, metrics: p.metrics, best });
        p.log.appendChild(compareMetricsLine(p.metrics, best));
        p.log.scrollTop = p.log.scrollHeight;
    });
}

function compareMetricsLine(m, best) {
    const line = document.createElement('div');
    line.className = 'ch-metrics';
    const item = (label, value) => {
        const span = document.createElement('span');
        const b = document.createElement('b');
        b.textContent = value;
        span.append(label + ' ', b);
        return span;
    };
    line.append(
        item('첫 글자', m.ttft != null ? m.ttft + 'ms' : '-'),
        item('전체', (m.total / 1000).toFixed(1) + 's'),
        item('글자', m.chars.toLocaleString())
    );
    (best || []).forEach(text => {
        const span = document.createElement('span');
        span.className = 'ch-best';
        span.textContent = text;
        line.appendChild(span);
    });
    return line;
}

function setCompareBusy(busy) {
    compareBusy = busy;
    compareSend.disabled = busy;
    compareStop.hidden = !busy;
    compareLayoutButtons.forEach(b => { b.disabled = busy; });
    COMPARE_PANEL_IDS.forEach(id => {
        const p = comparePanels[id];
        if (!p.root) return;
        p.select.disabled = busy;
        p.clearBtn.disabled = busy;
    });
}
