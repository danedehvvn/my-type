// 화면 공통 유틸

const csrfToken = () => decodeURIComponent(document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]+)/)?.[1] ?? '');

// 로그인 유지: 만료된 토큰을 다시 받는다. 여러 요청이 한꺼번에 401 이 돼도 재발급은 한 번만 한다
let reissuing = null;
const reissueToken = () => reissuing ??= fetch('/api/auth/reissue', { method: 'POST', headers: { 'X-XSRF-TOKEN': csrfToken() } })
    .then(r => r.ok, () => false).finally(() => reissuing = null);

// fetch 래퍼: CSRF 헤더, JSON 바디, 401 → 토큰 재발급 후 한 번 더 시도, 그래도 401 이면 로그인 이동, 실패 시 서버 message로 Error.
// ApiResponse{success,message,data}는 data만, DTO를 그대로 주는 API(참여)는 그대로 돌려준다.
async function api(url, { method = 'GET', body } = {}, retried = false) {
    const headers = { 'X-XSRF-TOKEN': csrfToken() };

    const isForm = body instanceof  FormData; // 파일 업로드는 브라우저가 Content-Type 을 직접 정한다
    if (body !== undefined && !isForm) headers['Content-Type'] = 'application/json';
    const res =
        await fetch(url, { method, headers, body: body === undefined || isForm ? body : JSON.stringify(body) });

    if (res.status === 401 && !url.startsWith('/api/auth/')) {
        if (!retried && await reissueToken()) return api(url, { method, body }, true);
        location.href = '/login?redirect=' + encodeURIComponent(location.pathname + location.search);
        throw new Error('로그인이 필요합니다.');
    }
    const json = await res.json().catch(() => null);
    if (!res.ok) throw Object.assign(new Error(json?.message ?? '요청에 실패했습니다.'), { status: res.status });
    return json && typeof json === 'object' && 'success' in json && 'data' in json ? json.data : json;
}

// textContent만 쓰므로 사용자 입력이 HTML로 해석되지 않는다.
function el(tag, cls, text) {
    const e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text != null) e.textContent = text;
    return e;
}

const ROLE_LABEL = { USER: '일반 회원', HOST: '주선자', ADMIN: '관리자' };
const MEMBER_STATUS_LABEL = { ACTIVE: '정상', SUSPENDED: '이용 정지', DELETED: '탈퇴' };

const REPORT_TARGET_LABEL = {
    POST: '게시글', COMMENT: '댓글', PROFILE: '프로필', MEETING: '미팅', TALK: '1:1 대화', CHAT_MESSAGE: '채팅 메시지'
};
const REPORT_STATUS_LABEL = { RECEIVED: '접수', RESOLVED: '처리 완료', REJECTED: '반려' };
const RESTRICTION_LABEL = { WARNING: '경고', CHAT_RESTRICTION: '채팅 제한', SUSPENSION: '이용 정지' };
function restrictionStatus(r) {
    if (r.restrictionType === 'WARNING') return '누적';
    return r.active ? '제재 중' : r.liftedAt ? '해제' : '종료';
}

function showMemberFilter(memberId, allUrl) {
    if (!memberId) return;
    const box = document.getElementById('filter');
    const member = el('a', 'link', `회원 #${memberId}`);
    member.href = `/admin/members/${memberId}`;
    const all = el('a', 'link', '전체 보기');
    all.href = allUrl;
    box.append(member, '의 내역만 보고 있어요. ', all);
    box.hidden = false;
}

const PASSWORD_HINT = '영문과 숫자를 포함해 8~64자로 입력해 주세요. 공백과 한글은 쓸 수 없어요.';
const passwordError = (password) => /^(?=.*[A-Za-z])(?=.*[0-9])[\x21-\x7E]{8,64}$/.test(password) ? '' : PASSWORD_HINT;

// 올릴 수 없는 이미지면 안내 문구, 괜찮으면 '' (형식은 서버 ImageProcessingService 와 같은 기준)
const IMAGE_ACCEPT = 'image/jpeg,image/png';
function imageError(file) {
    if (!IMAGE_ACCEPT.split(',').includes(file.type))
        return 'JPG, PNG 이미지만 올릴 수 있어요.';

    if (file.size > 10 * 1024 * 1024)
        return '이미지 한 장은 10MB 이하만 올릴 수 있어요.';

    return '';
}

// 상자를 이미지로 채운다. 주소가 없거나 불러오지 못하면 상자의 원래 안내 문구가 보인다
function fillImage(box, src, alt) {
    if (!src) return box;
    const img = el('img', 'img-fill');
    img.alt = alt;
    img.loading = 'lazy';
    img.onerror = () => img.remove();
    img.src = src;
    box.classList.add('has-img');
    box.prepend(img);
    return box;
}

// 프로필 사진 목록 (대표 사진이 맨 앞). 구독이 없으면 서버가 대표 사진만 준다
const fetchPhotos = async (who) => (await api(`/api/profiles/${who}/images`)).images
    .sort((a, b) => b.representative - a.representative);

// 회원 아바타: 대표 사진이 있으면 채운다 (로그인한 화면에서만 쓴다)
// ponytail: 회원마다 사진 목록을 한 번씩 조회한다. 목록이 커지면 목록 응답에 대표 사진 주소를 넣고 교체
const avatarPhotos = {};
function avatar(memberId, cls = 'avatar') {
    const box = el('div', cls);
    avatarPhotos[memberId] ??= fetchPhotos(memberId).catch(() => []);   // 탈퇴·차단 회원은 기본 모양 그대로
    avatarPhotos[memberId].then(photos => fillImage(box, photos[0]?.imageUrl, ''));
    return box;
}

// 확인을 받고 회원을 차단한다. 차단했으면 true (취소했거나 실패하면 false)
async function blockMember(memberId, nickname) {
    if (!confirm(`${nickname}님을 차단할까요? 서로의 프로필과 글을 볼 수 없고, 1:1 메시지도 보낼 수 없게 돼요.`)) return false;
    try {
        await api(`/api/blocks/${memberId}`, { method: 'POST' });
        return true;
    } catch (e) {
        alert(e.message);   // 이미 차단한 회원 등
        return false;
    }
}

const WEEK = ['일', '월', '화', '수', '목', '금', '토'];
function fmtDateTime(iso) {
    if (!iso) return '-';
    const d = new Date(iso);
    const h = d.getHours();
    return `${d.getMonth() + 1}월 ${d.getDate()}일(${WEEK[d.getDay()]}) ${h < 12 ? '오전' : '오후'} ${h % 12 || 12}:${String(d.getMinutes()).padStart(2, '0')}`;
}

// 2026.12.31 (index.html 에 fmtDate 가 따로 있어 이름을 다르게 둔다)
function fmtYmd(iso) {
    if (!iso) return '-';
    const d = new Date(iso);
    return `${d.getFullYear()}.${String(d.getMonth() + 1).padStart(2, '0')}.${String(d.getDate()).padStart(2, '0')}`;
}

function timeAgo(iso) {
    const sec = (Date.now() - new Date(iso)) / 1000;
    if (sec < 60) return '방금 전';
    if (sec < 3600) return `${Math.floor(sec / 60)}분 전`;
    if (sec < 86400) return `${Math.floor(sec / 3600)}시간 전`;
    return `${Math.floor(sec / 86400)}일 전`;
}

// 인증에 쓰는 개인정보 동의 안내 (서버 TermsType 과 같은 이름)
const CONSENTS = {
    LOCATION: ['위치 정보 이용 동의', '이용 항목: 현재 위치(위도·경도)', '이용 목적: 활동하는 동네 확인',
        '보관: 동네 이름만 저장하고 위도·경도는 저장하지 않아요. 동네 이름을 찾기 위해 카카오에 위도·경도를 보내요.'],
    PHONE: ['전화번호 이용 동의', '이용 항목: 가입할 때 등록한 전화번호', '이용 목적: 인증번호 발송과 본인 확인',
        '보관: 인증한 전화번호와 인증 시각을 저장해요.'],
    SELFIE: ['셀카 이용 동의', '이용 항목: 본인 셀카', '이용 목적: 관리자가 대표 사진과 같은 사람인지 확인',
        '보관: 확인이 끝나면 셀카를 바로 삭제해요.']
};

// 아직 동의하지 않았으면 동의 창을 띄운다. 동의하지 않으면 안내 문구를 담은 Error
async function ensureConsent(type) {
    if (await api(`/api/agreements/${type}`)) return;
    const [titleText, ...lines] = CONSENTS[type];
    const dialog = el('dialog', 'follow-dialog');
    const title = el('h2', null, titleText);
    title.id = 'consentTitle';
    dialog.setAttribute('aria-labelledby', title.id);
    const form = el('form', 'inline');
    form.method = 'dialog';   // 버튼을 누르면 창이 닫히고 버튼의 value 가 returnValue 가 된다
    const no = el('button', 'btn', '동의 안 함');
    const yes = el('button', 'btn dark', '동의');
    yes.value = 'agree';
    form.append(no, yes);
    dialog.append(title, ...lines.map(t => el('p', null, t)),
        el('p', 'muted', '동의하지 않아도 되지만, 이 인증은 할 수 없어요.'), form);
    document.body.append(dialog);
    dialog.showModal();
    await new Promise(resolve => dialog.onclose = resolve);
    dialog.remove();
    if (dialog.returnValue !== 'agree') throw new Error('동의해야 인증할 수 있어요.');
    await api(`/api/agreements/${type}`, { method: 'POST' });
}

// 동네 인증: 브라우저 위치로 동네를 확인한다(좌표는 서버에 저장하지 않는다). 실패하면 안내 문구를 담은 Error
async function verifyRegion() {
    if (!navigator.geolocation) throw new Error('이 브라우저는 위치 확인을 지원하지 않아요.');
    await ensureConsent('LOCATION');
    const pos = await new Promise((resolve, reject) => navigator.geolocation.getCurrentPosition(resolve,
        () => reject(new Error('위치를 가져오지 못했어요. 브라우저 위치 권한을 확인해 주세요.')),
        { enableHighAccuracy: true, timeout: 10000 }));
    return api('/api/verifications/region', { method: 'POST', body: {
        latitude: pos.coords.latitude,
        longitude: pos.coords.longitude
    }});
}

// 휴대폰 인증 버튼 동작: 인증번호 받기 → box 에 입력칸을 붙여 확인. 성공하면 onDone(인증 정보)
function phoneVerifier(box, b, msg, onDone) {
    const input = el('input', 'input');
    input.inputMode = 'numeric';
    input.maxLength = 6;
    input.autocomplete = 'one-time-code';
    input.placeholder = '인증번호 6자리';
    input.setAttribute('aria-label', '인증번호 6자리');
    const form = el('form', 'inline');
    form.append(input, el('button', 'btn dark', '확인'));
    form.onsubmit = async (e) => {
        e.preventDefault(); // 폼 제출로 페이지가 새로고침 되는 것을 막는다
        try {
            onDone(await api('/api/verifications/phone/confirm', { method: 'POST', body: { code: input.value } }));
        } catch (ex) {
            msg.textContent = ex.message; // ex) 인증번호가 일치하지 않습니다. (1/5)
        }
    };
    return async () => {
        b.disabled = true;
        try {
            await ensureConsent('PHONE');
            box.append(form); // 이미 받은 번호가 있을 수 있어 발송이 거절돼도 입력창은 보여 준다
            input.focus();
            await api('/api/verifications/phone/code', { method: 'POST' });
            msg.textContent = '인증번호를 보냈어요. 3분 안에 입력해 주세요.';
        } catch (e) {
            msg.textContent = e.message; // ex) 1분 후에 다시 요청해 주세요
        }
        b.disabled = false;
    };
}

// ── 토스 결제 (정기 결제·참가비 공용)
// 결제창을 띄운다. createOrder 는 주문을 만드는 API 호출, 결제가 끝나거나 실패하면 returnUrl 로 돌아온다
async function requestToss(clientKey, createOrder, returnUrl) {
    if (!clientKey) throw new Error('결제 키가 설정되지 않아 결제할 수 없어요.');
    if (!window.TossPayments) await new Promise((resolve, reject) => {
        const s = el('script');
        s.src = 'https://js.tosspayments.com/v2/standard';
        s.onload = resolve;
        s.onerror = () => reject(new Error('결제창을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'));
        document.head.append(s);
    });
    const payment = TossPayments(clientKey).payment({ customerKey: TossPayments.ANONYMOUS });
    const order = await createOrder();
    await payment.requestPayment({
        method: 'CARD',
        amount: { currency: 'KRW', value: order.amount },
        orderId: order.orderNo,
        orderName: order.orderName,
        successUrl: returnUrl,
        failUrl: returnUrl
    });
}

// 결제창에서 돌아온 결과. 새로고침으로 승인을 다시 요청하지 않게 주소의 결제 정보를 지운다.
// 돌아온 것이 아니면 null, 실패면 { error }, 성공이면 { confirm: 승인 요청 본문 }
function takeTossResult() {
    const q = new URLSearchParams(location.search);
    if (!q.has('paymentKey') && !q.has('code')) return null;
    const result = q.has('code') ? { error: q.get('message') || '결제가 완료되지 않았어요. 다시 시도해 주세요.' }
        : { confirm: { paymentKey: q.get('paymentKey'), orderId: q.get('orderId'), amount: Number(q.get('amount')) } };
    for (const k of ['paymentKey', 'orderId', 'amount', 'paymentType', 'code', 'message']) q.delete(k);
    history.replaceState(null, '', location.pathname + (q.size ? `?${q}` : ''));
    return result;
}

const MATCH_TYPE = { MEETING: '미팅', BLIND_DATE: '소개팅' };
const POST_STATUS = { RECRUITING: '모집 중', CLOSED: '모집 마감', CANCELLED: '모집 취소' };

// 주선자 평가 가능 여부 (서버 HostService.rateHost 와 같은 기준). 이미 평가했는지는 fetchRatedPostIds 로 따로 확인한다
const canRateHost = (post, participationStatus) => participationStatus === 'ACCEPTED'
    && post?.matchType === 'MEETING' && post.status !== 'CANCELLED' && new Date(post.meetAt) <= new Date();

// 신청을 바꿀 수 있는 글: 모집 중이거나 마감 후 1시간 이내 (서버 DECISION_HOURS · REOPEN_LIMIT_HOURS 와 같은 기준)
const isChangeable = (post) => post.status === 'RECRUITING'
    || (post.status === 'CLOSED' && Date.now() - new Date(post.closedAt) < 60 * 60 * 1000);
const CANCEL_CLOSED = '마감 후 1시간이 지나 취소할 수 없어요';

const isMatched = (post, status) => post.matchType === 'BLIND_DATE' && status === 'ACCEPTED';

// 내가 이미 평가한 게시글 ID. 조회에 실패해도 화면은 보여 준다(중복 평가는 서버가 409로 막는다)
const fetchRatedPostIds = () => api('/api/hosts/rate/me').then(ids => new Set(ids), () => new Set());

// 주선자 평가 버튼. 이미 평가했으면 누를 수 없는 '평가 완료'
function rateHostButton(postId, rated, cls) {
    const b = el('button', cls, rated ? '평가 완료' : '주선자 평가');
    b.type = 'button';
    b.disabled = rated;
    b.onclick = () => location.href = `/posts/${postId}/rating`;
    // 평가하고 뒤로 돌아오면 캐시에서 복원된 화면에 버튼이 그대로 남아 있어 새로 불러온다
    if (!rated) window.addEventListener('pageshow', (e) => { if (e.persisted) location.reload(); });
    return b;
}

// ponytail: 작성자 필터 API가 없어 전체 목록을 훑는다. 글이 많아지면 내 글 조회 API로 교체
async function fetchPosts() {
    const posts = [];
    for (let page = 0, total = 1; page < total; page++) {
        const data = await api(`/api/posts?page=${page}&size=100`);
        posts.push(...data.content);
        total = data.totalPages;
    }
    return posts;
}

// 신청 응답에는 글 정보가 없어 글 목록과 합친다. 삭제된 글은 목록에 없어 post 가 undefined
async function fetchMyParticipations() {
    const mine = await api('/api/participations/me');
    if (!mine.length) return [];
    const posts = new Map((await fetchPosts()).map(p => [p.postId, p]));
    return mine.map(m => ({ ...m, post: posts.get(m.postId) }));
}

// 태그 선택 칩 (관심사 INTEREST 최대 5, 매력 CHARM 최대 3). 선택된 tagId 배열을 돌려주는 함수를 반환.
async function tagPicker(container, type, max, selectedIds = []) {
    const tags = await api(`/api/tags?type=${type}`);
    const boxes = tags.map(t => {
        const label = el('label', 'tag-check');
        const cb = el('input');
        cb.type = 'checkbox';
        cb.value = t.tagId;
        cb.checked = selectedIds.includes(t.tagId);
        label.append(cb, el('span', null, t.name));
        return label;
    });
    container.replaceChildren(...boxes);
    container.onchange = (e) => {
        const checked = container.querySelectorAll('input:checked');
        if (checked.length > max) {
            e.target.checked = false;
            alert(`최대 ${max}개까지 선택할 수 있어요.`);
        }
    };
    return () => [...container.querySelectorAll('input:checked')].map(cb => Number(cb.value));
}

// 프로필 본문 (내 프로필·타 회원 프로필 공용). extra: 닉네임 아래에 붙일 노드(팔로우 버튼 등)
// extra: 팔로우 수 아래 버튼 영역, opts.menu: 닉네임 줄 오른쪽(⋯ 메뉴 등), opts.age: 닉네임 옆 나이, opts.photos: fetchPhotos 결과
function profileView(p, extra, opts = {}) {
    const tagList = (tags) => {
        const box = el('div', 'tags');
        if (!tags?.length) box.append(el('span', 'muted', '아직 선택하지 않았어요.'));
        else box.append(...tags.map(t => el('span', 'pf-tag', t.name)));
        return box;
    };
    const nameRow = el('div', 'pf-name-row');
    const name = el('span', 'pf-nickname', p.nickname);
    if (opts.age != null) name.append(el('span', 'pf-age', `${opts.age}세`));
    if (p.role === 'HOST') name.append(el('span', 'pf-host', '주선자'));
    nameRow.append(name);
    if (opts.menu) nameRow.append(opts.menu);
    const follow = el('p', 'pf-follow');
    for (const [label, count, path] of [['팔로워', p.followerCount, 'followers'], ['팔로잉', p.followingCount, 'followings']]) {
        const b = el('button', null, label + ' ');
        b.type = 'button';
        b.append(el('b', null, count));
        b.onclick = () => openFollowList(p.memberId, label, path);
        follow.append(b);
    }
    const info = el('div', 'pf-info');
    info.append(nameRow, follow);
    if (extra) info.append(extra);
    if (p.role === 'HOST' || p.hostRatingCnt > 0) {
        const rating = el('p', 'pf-rating', '주선자 평점 ');
        if (p.hostRatingCnt > 0) rating.append(el('b', null, `★ ${p.hostRatingAvg.toFixed(1)}`), ` 평가 ${p.hostRatingCnt}개`);
        else rating.append('· 아직 평가가 없어요');
        info.append(rating);
    }

    // 사진: 대표 1 + 작은 칸 (최소 4칸)
    const [mainPhoto, ...restPhotos] = opts.photos ?? [];
    const photos = el('div', 'pf-photos');
    const thumbs = el('div', 'pf-thumbs');
    for (let i = 0; i < Math.max(4, restPhotos.length); i++) {
        thumbs.append(fillImage(el('div', 'pf-thumb'), restPhotos[i]?.imageUrl, `프로필 사진 ${i + 2}`));
    }
    photos.append(fillImage(el('div', 'pf-photo', '대표 사진'), mainPhoto?.imageUrl, '대표 사진'), thumbs);

    const top = el('div', 'pf-top');
    top.append(photos, info);

    const interests = el('div');
    interests.append(el('h3', 'pf-h', '관심사'), tagList(p.interests));
    const charms = el('div');
    charms.append(el('h3', 'pf-h', '나의 매력'), tagList(p.charms));
    const tagsRow = el('div', 'grid2 pf-tags-row');
    tagsRow.append(interests, charms);

    const root = el('div');
    root.append(top, el('h3', 'pf-h', '자기소개'), ...introBlocks(p.introduction), tagsRow);
    if (p.hostRatingCnt > 0) root.append(hostReviews(p.memberId));
    return root;
}

// 주선자 후기 (최신순 10개씩). 후기 없이 점수만 준 평가는 목록에 없다
function hostReviews(memberId) {
    const box = el('section', 'pf-reviews');
    const title = el('h3', 'pf-h', '주선자 후기');
    const list = el('ul');
    const msg = el('p', 'muted');
    msg.setAttribute('role', 'status');
    const more = el('button', 'btn', '더 보기');
    more.type = 'button';
    more.hidden = true;
    let page = 0;
    more.onclick = async () => {
        more.disabled = true;
        msg.textContent = '';
        try {
            const data = await api(`/api/hosts/${memberId}/ratings?page=${page}&size=10`);
            page++;
            title.textContent = `주선자 후기 ${data.totalElements}개`;
            list.append(...data.content.map(r => {
                const li = el('li');
                const stars = el('span', 'pf-stars', '★'.repeat(r.score));
                stars.setAttribute('role', 'img');
                stars.setAttribute('aria-label', `${r.score}점`);
                li.append(stars, el('p', 'pf-a', r.comment));
                return li;
            }));
            if (!data.totalElements) msg.textContent = '아직 작성된 후기가 없어요.';
            more.textContent = '더 보기';
            more.hidden = page >= data.totalPages;
        } catch (e) {
            msg.textContent = '후기를 불러오지 못했어요.';
            more.textContent = '다시 시도';
            more.hidden = false;
        }
        more.disabled = false;
    };
    box.append(title, list, msg, more);
    more.onclick();
    return box;
}

// 팔로워·팔로잉 목록 창. path: followers | followings
async function openFollowList(memberId, label, path) {
    let members;
    try {
        members = await api(`/api/follows/${memberId}/${path}`);
    } catch (e) {
        alert(e.message);
        return;
    }
    const dialog = el('dialog', 'follow-dialog');
    const title = el('h2', null, `${label} ${members.length}`);
    title.id = 'followTitle';
    dialog.setAttribute('aria-labelledby', title.id);
    const list = el('ul');
    list.append(...members.map(m => {
        const li = el('li');
        const link = el('a', null, m.nickname);
        link.href = `/profiles/${m.memberId}`;   // 본인이면 서버가 /mypage 로 보낸다
        li.append(avatar(m.memberId), link);
        return li;
    }));
    if (!members.length) list.append(el('li', 'muted', label === '팔로워' ? '아직 팔로워가 없어요.' : '아직 팔로잉한 회원이 없어요.'));
    const close = el('button', 'btn', '닫기');
    close.type = 'button';
    close.onclick = () => dialog.close();
    dialog.append(title, list, close);
    dialog.onclick = (e) => { if (e.target === dialog) dialog.close(); };   // 바깥(backdrop)을 누르면 닫기
    dialog.onclose = () => dialog.remove();
    document.body.append(dialog);
    dialog.showModal();
}

// 자기소개는 "질문\n답\n\n질문\n답" 형태로 저장된다(회원가입 질문형 자기소개).
// 빈 줄로 나눈 덩어리마다 첫 줄이 ?로 끝나면 질문 라벨로, 아니면 본문만 보여 준다.
function introBlocks(text) {
    if (!text?.trim()) return [el('div', 'pf-intro', '아직 자기소개가 없어요.')];
    return text.trim().split(/\n\s*\n/).map(chunk => {
        const box = el('div', 'pf-intro');
        const [first, ...rest] = chunk.split('\n');
        if (rest.length && first.trim().endsWith('?')) {
            box.append(el('p', 'pf-q', first.trim()), el('p', 'pf-a', rest.join('\n')));
        } else {
            box.append(el('p', 'pf-a', chunk));
        }
        return box;
    });
}

// ── 질문형 자기소개 (회원가입·프로필 수정 공용)
const INTRO_QUESTIONS = ['주말엔 주로 무엇을 하며 보내세요?', '어떤 만남을 기대하고 있나요?'];

// 답 배열 → 저장 문자열 ("질문\n답\n\n질문\n답")
const joinIntro = (answers) => INTRO_QUESTIONS.map((q, i) => `${q}\n${answers[i].trim()}`).join('\n\n');

// 저장 문자열 → 답 배열. 질문 형식이 아닌 예전 자기소개는 첫 번째 답으로 넣는다.
function splitIntro(text) {
    const answers = INTRO_QUESTIONS.map(() => '');
    if (!text?.trim()) return answers;
    let matched = false;
    for (const chunk of text.trim().split(/\n\s*\n/)) {
        const [first, ...rest] = chunk.split('\n');
        const i = INTRO_QUESTIONS.indexOf(first.trim());
        if (i >= 0) { answers[i] = rest.join('\n'); matched = true; }
    }
    if (!matched) answers[0] = text.trim();
    return answers;
}

// ── 프로필 사진 편집 6칸 (첫 칸이 대표). 고르는 동안은 미리보기만 하고 save() 때 서버에 반영한다.
// onChange 는 사진 수가 바뀔 때마다 호출, saved 는 이미 등록된 사진(fetchPhotos 결과). 반환: { save() }
function photoEditor(grid, msgEl, onChange = () => {}, saved = []) {
    const MAX = 6;
    const photos = saved.map(s => ({ id: s.imageId, url: s.imageUrl }));   // { id: 등록된 사진, file: 새로 고른 사진, url }
    const removed = [];   // 저장할 때 지울 사진 ID
    let mainId = saved.find(s => s.representative)?.imageId;   // 서버에 등록된 대표 사진
    const discard = (ph) => { if (ph.id) removed.push(ph.id); else URL.revokeObjectURL(ph.url); };
    const input = el('input');
    input.type = 'file';
    input.accept = IMAGE_ACCEPT;
    input.hidden = true;
    let replaceAt = -1;   // 교체 중인 칸 번호, -1 이면 추가

    input.onchange = () => {
        msgEl.textContent = '';
        for (const file of input.files) {
            const err = imageError(file);
            if (err) { msgEl.textContent = err; continue; }
            const ph = { file, url: URL.createObjectURL(file) };
            if (replaceAt >= 0) { discard(photos[replaceAt]); photos[replaceAt] = ph; break; }
            if (photos.length >= MAX) { msgEl.textContent = '사진은 최대 6장까지 올릴 수 있어요.'; break; }
            photos.push(ph);
        }
        input.value = '';
        render();
    };
    const pick = (at) => { replaceAt = at; input.multiple = at < 0; input.click(); };

    function render() {
        grid.replaceChildren(input);
        for (let i = 0; i < Math.max(MAX, photos.length); i++) {
            const slot = el('div', 'photo' + (i === 0 ? ' main' : ''));
            const ph = photos[i];
            if (ph) {
                const img = el('img');
                img.src = ph.url;
                img.alt = i === 0 ? '대표 사진' : `프로필 사진 ${i + 1}`;
                const ops = el('div', 'photo-ops');
                const change = el('button', null, '교체');
                change.type = 'button';
                change.onclick = () => pick(i);
                const remove = el('button', null, '삭제');
                remove.type = 'button';
                remove.onclick = () => { discard(ph); photos.splice(i, 1); render(); };
                ops.append(change, remove);
                slot.append(img, ops);
                // 일반 사진을 대표 사진으로 지정
                if (i !== 0) {
                    const representative = el('button', 'badge', '대표 지정');

                    representative.type = 'button';

                    representative.onclick = () => {
                        photos.splice(i, 1);
                        photos.unshift(ph);
                        render();
                    };

                    slot.append(representative);
                }
            } else if (i === photos.length) {
                const add = el('button', 'photo-add', i === 0 ? '📷 대표 사진' : '+');
                add.type = 'button';
                add.setAttribute('aria-label', '사진 추가');
                add.onclick = () => pick(-1);
                slot.append(add);
            }
            if (i === 0) slot.append(el('span', 'badge', '대표'));
            grid.append(slot);
        }
        onChange(photos.length);
    }
    render();

    // 새 사진 등록 → 대표 지정 → 뺀 사진 삭제 (서버가 대표·마지막 사진 삭제를 막으므로 이 순서여야 한다).
    // 끝난 단계는 기록해 두어, 중간에 실패해도 다시 부르면 남은 것만 처리한다.
    async function save() {
        if (!photos.length && removed.length) throw new Error('사진은 최소 1장이 필요해요.');
        for (const ph of photos) {
            if (ph.id) continue;
            const body = new FormData();
            body.append('image', ph.file);
            const res = await api('/api/profiles/me/images', { method: 'POST', body });
            ph.id = res.imageId;
            if (res.representative) mainId = ph.id;
        }
        if (photos.length && photos[0].id !== mainId) {
            await api(`/api/profiles/me/images/${photos[0].id}/representative`, { method: 'PATCH' });
            mainId = photos[0].id;
        }
        while (removed.length) {
            await api(`/api/profiles/me/images/${removed[0]}`, { method: 'DELETE' });
            removed.shift();
        }
    }
    return {
        save,
        getFiles: () => photos
            .map(photo => photo.file)
            .filter(Boolean)
    };
}
