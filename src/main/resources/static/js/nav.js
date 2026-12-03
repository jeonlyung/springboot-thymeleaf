// 댕댕이 월드 - 상단 메뉴 / 사이드 메뉴(드로어)
// 좁은 화면에서 ☰ 버튼을 누르면 왼쪽에서 사이드 메뉴가 열린다.
// 닫기: ✕ 버튼, 어두운 배경 클릭, ESC 키, 메뉴 클릭, 화면이 넓어질 때
// 지금 보고 있는 페이지의 메뉴에는 aria-current 를 달아 강조한다.
// 다른 스크립트(chatbot.js, compare.js)와 이름이 겹치지 않게 앞에 nav 를 붙였다.

// Constants
const NAV_DESKTOP_MIN = 1025;   // 이 폭 이상이면 가로 메뉴 (layout.css 와 맞춤)

// DOM Elements
const navToggle = document.getElementById('navToggle');
const navDrawer = document.getElementById('navDrawer');
const navBackdrop = document.getElementById('navBackdrop');
const navClose = document.getElementById('navClose');

// State
let navLastFocus = null;

// Initialize
document.addEventListener('DOMContentLoaded', () => {
    markNavCurrent();
    if (!navToggle || !navDrawer) return;
    initNavEventListeners();
});

// Event Listeners
function initNavEventListeners() {
    navToggle.addEventListener('click', () => openNav(navDrawer.getAttribute('aria-hidden') === 'true'));
    navClose.addEventListener('click', () => openNav(false));
    navBackdrop.addEventListener('click', () => openNav(false));

    // 메뉴를 누르면 이동하면서 닫는다 (같은 페이지 링크여도 닫히게)
    navDrawer.querySelectorAll('a').forEach(a => a.addEventListener('click', () => openNav(false)));

    document.addEventListener('keydown', (e) => {
        if (e.key === 'Escape' && navDrawer.classList.contains('open')) {
            openNav(false);
        }
        // 열려 있는 동안 Tab 이 메뉴 밖으로 나가지 않게 (키보드 사용자)
        if (e.key === 'Tab' && navDrawer.classList.contains('open')) {
            keepNavFocus(e);
        }
    });

    // 회전·창 크기 변경으로 넓은 화면이 되면 닫는다
    window.addEventListener('resize', () => {
        if (window.innerWidth >= NAV_DESKTOP_MIN && navDrawer.classList.contains('open')) {
            openNav(false);
        }
    });
}

// Open / Close
function openNav(isOpen) {
    navDrawer.classList.toggle('open', isOpen);
    navDrawer.setAttribute('aria-hidden', String(!isOpen));
    navToggle.setAttribute('aria-expanded', String(isOpen));
    navToggle.setAttribute('aria-label', isOpen ? '전체 메뉴 닫기' : '전체 메뉴 열기');
    navBackdrop.hidden = !isOpen;
    document.body.classList.toggle('nav-locked', isOpen);   // 뒤 페이지 스크롤 막기

    if (isOpen) {
        navLastFocus = document.activeElement;
        navDrawer.focus();
    } else if (navLastFocus) {
        navLastFocus.focus();
        navLastFocus = null;
    }
}

function keepNavFocus(e) {
    const items = [...navDrawer.querySelectorAll('a, button')].filter(el => el.offsetParent !== null);
    if (items.length === 0) return;
    const first = items[0];
    const last = items[items.length - 1];
    if (e.shiftKey && (document.activeElement === first || document.activeElement === navDrawer)) {
        e.preventDefault();
        last.focus();
    } else if (!e.shiftKey && document.activeElement === last) {
        e.preventDefault();
        first.focus();
    }
}

// Current Page
// data-nav 에 적힌 경로(공백 구분) 중 하나가 지금 주소와 같으면 강조
function markNavCurrent() {
    const path = window.location.pathname.replace(/\/+$/, '') || '/';
    document.querySelectorAll('[data-nav]').forEach(el => {
        const hit = el.dataset.nav.split(' ').some(p => p === path);
        if (hit) el.setAttribute('aria-current', 'page');
    });
}
