// 헤더 알림 창. type="module" 이라 common.js 다음에 실행되고 변수도 페이지와 섞이지 않는다.
const PAGE_SIZE = 10;
const $ = (id) => document.getElementById(id);
const bell = $('noti-bell'), badge = $('noti-badge'), panel = $('noti-panel'), list = $('noti-list'), more = $('noti-more');
let size = PAGE_SIZE;
let shownIds = [];   // 지금 창에 보이는 알림

const urlOf = (n) => {
    if (!n.targetType) return null;
    // 주선자 신청: 관리자는 검증 화면으로, 신청자(승인·반려 결과)는 신청 화면으로
    if (n.type === 'SUBSCRIPTION') return n.targetType === 'HOST_APPLICATION' ? '/admin/hosts' : '/mypage/host';
    if (n.targetType === 'POST_CANCELLATION') return '/admin/post-cancellations';   // 관리자에게 온 모임 취소 신청
    if (n.type === 'MATCH_REQUEST') return `/chats?match=${n.targetId}`;   // 매칭 창을 바로 연다
    if (n.type === 'RATING_REQUEST') return `/posts/${n.targetId}/rating`;
    if (n.targetType === 'CHAT_ROOM') return `/chats?room=${n.targetId}`;
    if (n.targetType === 'MEMBER') return `/profiles/${n.targetId}`;
    return n.type === 'APPLY' ? `/posts/${n.targetId}/applicants` : `/posts/${n.targetId}`;
};

function item(n) {
    const a = el('a', 'noti-item', n.content);
    const url = urlOf(n);
    a.href = url ?? '#';
    a.append(el('time', null, timeAgo(n.createdAt)));
    a.onclick = async (e) => {
        e.preventDefault();
        if (!url) {
            try {
                await api(`/api/notifications/read/${n.id}`, { method: 'PATCH' });
                await load();
            } catch (ex) { alert(ex.message); }
            return;
        }
        toggle(false);   // 열린 채 떠나면 뒤로가기 때 브라우저 캐시(bfcache)가 열린 창을 그대로 복원한다
        // 읽음 처리에 실패해도 이동은 한다
        await api(`/api/notifications/read/${n.id}`, { method: 'PATCH' }).catch(() => {});
        location.href = a.href;
    };
    return a;
}

// 안 읽은 알림 목록과 배지를 함께 갱신한다.
// 새 알림·읽음 처리로 페이지 경계가 밀리므로 page 대신 size 를 늘려 항상 처음부터 조회한다.
async function load() {
    const { content, totalElements } = await api(`/api/notifications?size=${size}`);
    list.replaceChildren(...content.map(item));
    shownIds = content.map(n => n.id);
    more.hidden = content.length >= totalElements;
    badge.textContent = totalElements > 99 ? '99+' : totalElements;
    badge.hidden = totalElements === 0;
}

function toggle(open) {
    panel.hidden = !open;
    bell.setAttribute('aria-expanded', open);
    if (!open) return;
    size = PAGE_SIZE;
    load().catch(e => alert(e.message));
}

bell.onclick = () => toggle(panel.hidden);
more.onclick = () => { size += PAGE_SIZE; load().catch(e => alert(e.message)); };
// 보이는 알림만 읽음 처리한다. 읽은 알림이 사라지는 효과를 준 뒤 남은 알림을 보여 준다
$('noti-read-all').onclick = async () => {
    const count = shownIds.length;
    if (!count) return;
    let fade;
    try {
        await api('/api/notifications/read', { method: 'PATCH', body: shownIds });
        fade = list.animate({ opacity: [1, 0], transform: ['none', 'translateX(-24px)'] }, { duration: 300, fill: 'forwards' });
        await fade.finished;
        size = PAGE_SIZE;
        await load();
        showMessage(`${count}개를 읽었어요`);
    } catch (e) { alert(e.message); }
    fade?.cancel();   // 새 목록이 보이도록 효과를 푼다
};

let messageTimer;
function showMessage(text) {
    $('noti-msg').textContent = text;
    clearTimeout(messageTimer);
    messageTimer = setTimeout(() => $('noti-msg').textContent = '', 3000);
}
document.addEventListener('click', (e) => { if (!panel.hidden && !e.target.closest('.noti')) toggle(false); });
document.addEventListener('keydown', (e) => { if (e.key === 'Escape' && !panel.hidden) { toggle(false); bell.focus(); } });

// 끊기면 브라우저가 자동 재연결한다. 연결될 때마다 다시 조회해 놓친 알림을 반영한다.
const source = new EventSource('/api/notifications/subscribe');
source.onopen = () => load().catch(() => {});
source.addEventListener('notification', () => load().catch(() => {}));
// 뒤로가기로 캐시에서 복원된 화면은 목록·배지가 떠날 때 상태라 다시 조회한다
window.addEventListener('pageshow', (e) => { if (e.persisted) load().catch(() => {}); });
