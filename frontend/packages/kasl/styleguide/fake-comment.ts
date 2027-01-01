import { Problem, type Reply, fieldError, notFound, paged } from './fake-http.ts';
import type { components } from '../src/comment/generated/schema.ts';

/** 응답의 모양은 백엔드 명세에서 만든 타입으로 검사한다: 가짜가 실제와 벌어지면 컴파일되지 않는다 */
type Api = components['schemas'];

/**
 * 가짜 API 가운데 댓글(선택 모듈 `kasl-comment`): 공개·회원 API와 관리자 API.
 *
 * 응답의 모양(경로, 상태 코드, `code`, `errors[].field`)은 백엔드에 맞췄다: `CommentPublicController`·`CommentMemberController`·
 * `CommentAdminController`. 흉내만 내는 것: 작성 표(발급만 확인하고 시각은 보지 않는다), IP 해시(이 브라우저 하나를 한 방문자로 본다),
 * 개인정보 패턴(전화번호 모양 하나만), 횟수 제한, 알림 메일의 묶음(답글·댓글마다 바로 보낸다).
 */

const DAY = 24 * 60 * 60 * 1000;
const PAGE_SIZE = 20;
const MAX_LENGTH = 1000;
/** 비회원 비밀번호의 길이(백엔드 `SecurityBaseline`, 회원과 같은 값) */
const GUEST_PASSWORD_MIN = 15;
const GUEST_PASSWORD_MAX = 128;
const LINK_LIMIT = 2;
/** 이 브라우저(한 방문자)의 IP 해시 대신 */
const VISITOR = 'this-browser';
const PHONE = /01[016789]-?\d{3,4}-?\d{4}/;
const LINK = /https?:\/\/[^\s<>"']+/giu;
const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export const COMMENTS_MENU = 'comments';
export const COMMENT_SETTINGS_MENU = 'comment-settings';
/** 신고 대상의 종류 (`CommentFeature.REPORT_TARGET`) */
export const COMMENT_REPORT_TARGET = 'comment';

type Audience = Api['SettingView']['audience'];
type Review = Api['SettingView']['memberReview'];
type Status = 'PENDING' | 'PUBLISHED' | 'HIDDEN' | 'DELETED';

interface FakeComment {
  id: number;
  type: string;
  ownerId: number;
  parentId: number | null;
  authorKind: 'GUEST' | 'MEMBER' | 'ADMIN';
  nickname: string | null;
  memberId: number | null;
  password: string | null;
  email: string | null;
  body: string | null;
  status: Status;
  createdAt: number;
  editedAt: number | null;
  flagReasons: string[];
  flagWord: string | null;
  visitor: string | null;
  /** 관리자 쪽의 버전. 상태를 바꿀 때도 오른다 */
  version: number;
  /** 본문을 고친 횟수. 작성자와 방문자의 화면에 주는 버전이다 */
  bodyVersion?: number;
  /** 답글 알림을 받는지. 없으면 회원의 원 댓글만 받는다 */
  replyNotice?: boolean;
}

interface FakeEmailCode {
  email: string;
  code: string;
  createdAt: number;
  expiresAt: number;
  attempts: number;
  extensions: number;
  verifiedUntil: number | null;
}

interface FakeSetting {
  audience: Audience;
  memberReview: Review;
  guestReview: Review;
  version: number;
}

export interface CommentState {
  /** 시행 중인 처리방침이 없어 가입·개인정보를 받는 양식·비회원 댓글을 받지 않는지. 요청마다 가짜 서버가 처리방침 상태로 맞춘다 */
  privacyPolicyPending: boolean;
  /** 시행 중인 이용약관이 없어 비회원 댓글을 받지 않는지. 사이트의 가짜 상태에서 온다 */
  termsPending: boolean;
  comments: FakeComment[];
  nextId: number;
  /** `종류|묶음` → 설정. 없으면 기본값 */
  settings: Map<string, FakeSetting>;
  bannedWords: Api['BannedWordView'][];
  nextWordId: number;
  blocks: Api['BlockView'][];
  nextBlockId: number;
  /** 닫힌 글 (`종류|id` → 닫은 방식·이유·시각) */
  closed: Map<string, { mode: 'NEW_ONLY' | 'HIDE_ALL'; reason: string; at: string }>;
  formTokens: Set<string>;
  deleteTokens: Map<string, number>;
  /** 알림 끄기 링크 → 끄는 것(댓글 하나 또는 글 하나) */
  noticeOffTokens: Map<string, { comment: number } | { post: string }>;
  /** 비회원 이메일의 지우기 링크 → 댓글 */
  emailTokens: Map<string, number>;
  /** 이 브라우저가 받은 댓글 이메일의 인증 코드(하나만 둔다). 인증했으면 `verifiedUntil`까지 다시 묻지 않는다 */
  emailCode: FakeEmailCode | null;
  /** 댓글 알림을 모두 끈 회원 */
  noticeOff: Set<number>;
  /** 글쓴이가 댓글 알림을 끈 글(`종류|id`) */
  postNoticeOff: Set<string>;
}

/** `FakeWorldPatch` 가운데 댓글 쪽 항목 */
export interface FakeCommentPatch {
  /** 댓글을 모두 비운다 */
  comments?: 'empty';
  /** 그 글의 댓글을 이만큼 더 만든다(쪽 나눔을 보려고): `{ type, id, count }` */
  extraComments?: { type: string; id: number; count: number };
  /** 견본 게시물의 비회원 댓글 검토 방식(처음은 승인 뒤 공개) */
  commentGuestReview?: 'IMMEDIATE' | 'APPROVAL';
  /** 그 글의 댓글을 닫는다: `{ type, id, mode }`. 이유는 "(테스트)" */
  commentClosed?: { type: string; id: number; mode: 'NEW_ONLY' | 'HIDE_ALL' };
  /** 관리자가 그 번호의 댓글을 처리한다: 승인, 숨김, 삭제 */
  commentHandled?: { id: number; status: 'PUBLISHED' | 'HIDDEN' | 'DELETED' };
}

/** 댓글 대상의 글 */
export interface CommentableView {
  title: string;
  path: string;
  /** 설정의 묶음(게시판 id). 기능 전체면 `*` */
  scope: string;
  menu: string;
  /** 회원만 보는 콘텐츠(`CommentTarget.membersOnly`): 회원 영역으로만 나가고 비회원 댓글을 받지 않는다 */
  membersOnly?: boolean;
}

/** 다른 영역과 잇는 것 */
export interface CommentHost {
  /** 공개된 글이면 그 정보, 아니면 null */
  lookup: (type: string, id: number) => CommentableView | null;
  /** 글의 묶음. 초안·숨긴 글도 찾는다(관리자의 댓글 받기 상태). 없는 글이면 null */
  scopeOf: (type: string, id: number) => string | null;
  /** 댓글을 받는 기능과 그 묶음(설정 화면) */
  targets: () => {
    type: string;
    menu: string;
    scope: string;
    scopeLabel: string | null;
    membersOnly?: boolean;
  }[];
  /** 글을 쓴 회원. 관리자가 쓰는 글이거나 탈퇴했으면 null */
  author: (type: string, id: number) => { id: number; email: string } | null;
  /** 로그인한 회원(없으면 null) */
  member: () => { id: number; nickname: string; email: string } | null;
  /** 회원 모듈이 있는지 */
  membersAvailable: boolean;
  origin: string;
  token: () => string;
  sendMail: (to: string, subject: string, lines: string[]) => void;
  /** 관리자 권한(`메뉴:동작`) */
  can: (menu: string, action: string) => boolean;
  /** 처리 중인 신고가 걸린 댓글인지 */
  underReport: (id: number) => boolean;
  /** 신고 조치(임시조치·삭제)가 걸린 댓글의 상태. 없으면 null */
  reportState: (id: number) => 'BLOCKED' | 'REMOVED' | null;
  /** 처리 중인 신고(접수·차단) 가운데 가장 최근 것의 id. 없으면 null */
  pendingReportId: (id: number) => number | null;
}

export interface CommentRequest {
  method: string;
  path: string;
  url: URL;
  body: Record<string, unknown>;
}

const DEFAULTS: Record<string, FakeSetting> = {
  'example-post': {
    audience: 'BOTH',
    memberReview: 'IMMEDIATE',
    guestReview: 'APPROVAL',
    version: 0,
  },
  'board-post': { audience: 'OFF', memberReview: 'IMMEDIATE', guestReview: 'APPROVAL', version: 0 },
  // 데모의 회원 글: 회원만 보는 콘텐츠의 댓글
  'member-post': {
    audience: 'MEMBERS',
    memberReview: 'IMMEDIATE',
    guestReview: 'APPROVAL',
    version: 0,
  },
};

const text = (value: unknown) => (typeof value === 'string' ? value : '');
const iso = (at: number) => new Date(at).toISOString();
const lengthOf = (value: string) => Array.from(value).length;

/**
 * 처음 상태. 견본 게시물(`examplePostId`)에 공개 댓글 둘(하나에는 운영자 답글), 회원 댓글 하나, 승인을 기다리는 댓글 하나(금지어).
 * 첫 게시판(`boardId`)은 댓글을 받도록 켜 둔다(게시판의 기본값은 아무도 쓸 수 없음).
 */
export function createComments(
  examplePostId: number,
  boardId: number | null,
  now: number = Date.now(),
): CommentState {
  const base = {
    type: 'example-post',
    ownerId: examplePostId,
    parentId: null,
    memberId: null,
    password: null,
    email: null,
    editedAt: null,
    flagReasons: [],
    flagWord: null,
    visitor: 'other-visitor',
    version: 0,
  } satisfies Partial<FakeComment>;
  const comments: FakeComment[] = [
    {
      ...base,
      id: 1,
      authorKind: 'GUEST',
      nickname: '지나가던 방문자',
      password: 'guest-pass',
      body: '좋은 안내 감사합니다. 자세한 일정은 https://example.org/schedule 에서 볼 수 있나요?',
      status: 'PUBLISHED',
      createdAt: now - 3 * DAY,
    },
    {
      ...base,
      id: 2,
      parentId: 1,
      authorKind: 'ADMIN',
      nickname: null,
      visitor: null,
      body: '네, 그 주소에서 볼 수 있습니다.',
      status: 'PUBLISHED',
      createdAt: now - 2 * DAY,
    },
    {
      ...base,
      id: 3,
      authorKind: 'MEMBER',
      nickname: null,
      memberId: 1,
      visitor: null,
      body: '회원으로 남기는 댓글입니다.',
      status: 'PUBLISHED',
      createdAt: now - DAY,
    },
    {
      ...base,
      id: 4,
      authorKind: 'GUEST',
      nickname: '광고봇',
      password: 'spam-pass',
      body: '광고 https://spam.example 최저가',
      status: 'PENDING',
      createdAt: now - 60 * 60 * 1000,
      flagReasons: ['banned-word'],
      flagWord: '광고',
    },
  ];
  const settings = new Map<string, FakeSetting>();
  if (boardId !== null) {
    settings.set(`board-post|${boardId}`, {
      audience: 'BOTH',
      memberReview: 'IMMEDIATE',
      guestReview: 'APPROVAL',
      version: 0,
    });
  }
  return {
    privacyPolicyPending: false,
    termsPending: false,
    comments,
    nextId: 5,
    settings,
    bannedWords: [{ id: 1, word: '광고', createdAt: iso(now - 10 * DAY) }],
    nextWordId: 2,
    blocks: [],
    nextBlockId: 1,
    closed: new Map(),
    formTokens: new Set(),
    deleteTokens: new Map(),
    noticeOffTokens: new Map(),
    emailTokens: new Map(),
    emailCode: null,
    noticeOff: new Set(),
    postNoticeOff: new Set(),
  };
}

export function applyCommentPatch(state: CommentState, patch: FakeCommentPatch): void {
  if (patch.comments === 'empty') state.comments = [];
  if (patch.commentClosed !== undefined) {
    const { type, id, mode } = patch.commentClosed;
    state.closed.set(`${type}|${id}`, { mode, reason: '(테스트)', at: new Date().toISOString() });
  }
  const handled = state.comments.find((comment) => comment.id === patch.commentHandled?.id);
  if (handled !== undefined && patch.commentHandled !== undefined) {
    if (patch.commentHandled.status === 'DELETED') remove(state, handled);
    else {
      handled.status = patch.commentHandled.status;
      handled.version += 1;
    }
  }
  if (patch.commentGuestReview !== undefined) {
    const current = state.settings.get('example-post|*');
    state.settings.set('example-post|*', {
      audience: 'BOTH',
      memberReview: 'IMMEDIATE',
      guestReview: patch.commentGuestReview,
      version: (current?.version ?? 0) + 1,
    });
  }
  if (patch.extraComments !== undefined) {
    const { type, id, count } = patch.extraComments;
    for (let index = 0; index < count; index += 1) {
      state.comments.push({
        id: state.nextId,
        type,
        ownerId: id,
        parentId: null,
        authorKind: 'GUEST',
        nickname: `방문자${index + 1}`,
        memberId: null,
        password: 'pass',
        email: null,
        body: `더 넣은 댓글 ${index + 1}`,
        status: 'PUBLISHED',
        createdAt: Date.now() - (count - index) * 60_000,
        editedAt: null,
        flagReasons: [],
        flagWord: null,
        visitor: 'other-visitor',
        version: 0,
      });
      state.nextId += 1;
    }
  }
}

function settingOf(state: CommentState, type: string, scope: string): FakeSetting {
  return (
    state.settings.get(`${type}|${scope}`) ??
    state.settings.get(`${type}|*`) ??
    DEFAULTS[type] ?? {
      audience: 'OFF',
      memberReview: 'IMMEDIATE',
      guestReview: 'APPROVAL',
      version: 0,
    }
  );
}

/** 설정이 정한, 댓글을 작성할 수 있는 사람(회원만 보는 글과 회원 모듈이 없는 사이트의 제한까지) */
function audienceOf(
  state: CommentState,
  host: CommentHost,
  type: string,
  scope: string,
  membersOnly: boolean,
): Audience {
  let audience = settingOf(state, type, scope).audience;
  if (membersOnly) {
    audience = audience === 'GUESTS' ? 'OFF' : audience === 'BOTH' ? 'MEMBERS' : audience;
  }
  if (!host.membersAvailable) {
    audience = audience === 'MEMBERS' ? 'OFF' : audience === 'BOTH' ? 'GUESTS' : audience;
  }
  return audience;
}

/**
 * @param viewer 회원 영역으로 부른 회원. 공개 API(비회원 쪽)는 null: 회원만 보는 글은 없는 글과 같은 404다
 */
function policyOf(
  state: CommentState,
  host: CommentHost,
  type: string,
  id: number,
  viewer: number | null,
) {
  const view = host.lookup(type, id);
  if (view === null) throw notFound();
  if (view.membersOnly === true && viewer === null) throw notFound();
  const setting = settingOf(state, type, view.scope);
  const audience = audienceOf(state, host, type, view.scope, view.membersOnly === true);
  if (audience === 'OFF') throw notFound();
  const policy: Api['CommentPolicyView'] = {
    audience,
    memberReview: setting.memberReview,
    guestReview: setting.guestReview,
    closed: state.closed.has(`${type}|${id}`),
    closedMode: state.closed.get(`${type}|${id}`)?.mode ?? 'OPEN',
    maxLength: MAX_LENGTH,
    ipHashDays: 7,
    illegalFilmingNotice: true,
    membersAvailable: host.membersAvailable,
    guestPasswordMinLength: GUEST_PASSWORD_MIN,
    guestPasswordMaxLength: GUEST_PASSWORD_MAX,
    guestPrivacyPolicyPending: state.privacyPolicyPending,
    guestTermsPending: state.termsPending,
  };
  return { view, policy };
}

function stateOf(comment: FakeComment, host: CommentHost): string {
  const report = host.reportState(comment.id);
  if (report !== null) return report;
  return comment.status;
}

function authorName(comment: FakeComment, members: Map<number, string>) {
  if (comment.authorKind === 'GUEST') return comment.nickname;
  if (comment.authorKind === 'MEMBER') return members.get(comment.memberId ?? 0) ?? null;
  return '운영자';
}

function view(
  comment: FakeComment,
  host: CommentHost,
  members: Map<number, string>,
  viewer: number | null,
  replies: Api['CommentView'][],
): Api['CommentView'] {
  const state = stateOf(comment, host);
  const placeholder = state !== 'PUBLISHED' && state !== 'PENDING';
  return {
    id: comment.id,
    parentId: comment.parentId,
    author: {
      kind: comment.authorKind,
      name: placeholder ? null : authorName(comment, members),
    },
    body: placeholder ? null : comment.body,
    createdAt: iso(comment.createdAt),
    edited: comment.editedAt !== null,
    // 고칠 수 있는 사람이 볼 댓글에만 버전을 준다: 자기 댓글과 비회원 댓글
    version:
      !placeholder &&
      (comment.authorKind === 'GUEST' || (viewer !== null && comment.memberId === viewer))
        ? (comment.bodyVersion ?? 0)
        : null,
    mine: viewer === null ? null : comment.memberId === viewer,
    replies,
    state,
    blockBasis: null,
    // 개인정보 노출로 가린 댓글은 가짜 서버에서 만들지 않는다
    exposureHidden: null,
    // 회원 영역의 내 원 댓글에만 답글 알림의 상태를 준다
    replyNotice:
      !placeholder && viewer !== null && comment.memberId === viewer && comment.parentId === null
        ? comment.replyNotice !== false
        : null,
  };
}

function memberNames(host: CommentHost): Map<number, string> {
  const me = host.member();
  // 견본 회원 1번은 데모의 회원 견본(`fake-member.ts`)의 첫 회원이다
  const names = new Map<number, string>([[1, '김회원']]);
  if (me !== null) names.set(me.id, me.nickname);
  return names;
}

function listPage(
  state: CommentState,
  host: CommentHost,
  type: string,
  id: number,
  url: URL,
  viewer: number | null,
): Api['CommentPage'] {
  const { policy } = policyOf(state, host, type, id, viewer);
  // 기존 댓글도 숨긴 글은 목록이 빈다(지우지 않는다)
  if (policy.closedMode === 'HIDE_ALL')
    return {
      policy,
      viewerId: viewer,
      total: 0,
      page: 1,
      pageCount: 1,
      items: [],
      notice: null,
    };
  const mine = state.comments.filter((comment) => comment.type === type && comment.ownerId === id);
  const listed = (comment: FakeComment) =>
    // 승인 대기·숨김·삭제한 원 댓글은 보이는 답글이 있을 때만 자리가 남는다(서버의 `CommentRepository.VISIBLE`)
    comment.status !== 'PENDING' &&
    (comment.status === 'PUBLISHED' ||
      stateOf(comment, host) !== comment.status ||
      mine.some((reply) => reply.parentId === comment.id && reply.status === 'PUBLISHED'));
  const visibleReply = (comment: FakeComment) =>
    comment.status === 'PUBLISHED' || stateOf(comment, host) !== comment.status;
  const roots = mine.filter((comment) => comment.parentId === null && listed(comment));
  const pageCount = Math.max(1, Math.ceil(roots.length / PAGE_SIZE));
  // 링크가 가리키는 댓글(`comment`)이 이 글의 것이면 그 댓글이 있던 자리의 쪽을 준다
  const linked = mine.find((comment) => comment.id === Number(url.searchParams.get('comment')));
  const page =
    linked === undefined
      ? Number(url.searchParams.get('page') ?? '1') || 1
      : Math.floor(
          roots.filter((root) => root.id < (linked.parentId ?? linked.id)).length / PAGE_SIZE,
        ) + 1;
  const current = Math.min(pageCount, Math.max(1, page));
  const members = memberNames(host);
  const items = roots.slice((current - 1) * PAGE_SIZE, current * PAGE_SIZE).map((root) =>
    view(
      root,
      host,
      members,
      viewer,
      mine
        .filter((reply) => reply.parentId === root.id && visibleReply(reply))
        .map((reply) => view(reply, host, members, viewer, [])),
    ),
  );
  return {
    policy,
    viewerId: viewer,
    total: mine.filter((comment) => comment.status === 'PUBLISHED').length,
    page: current,
    pageCount,
    items,
    notice:
      viewer === null
        ? null
        : {
            all: !state.noticeOff.has(viewer),
            post:
              host.author(type, id)?.id === viewer
                ? !state.postNoticeOff.has(`${type}|${id}`)
                : null,
          },
  };
}

function targetOf(url: URL): { type: string; id: number } {
  const type = url.searchParams.get('type') ?? '';
  const id = Number(url.searchParams.get('id') ?? '');
  if (type === '' || !Number.isInteger(id)) throw notFound();
  return { type, id };
}

/** 금지어·링크·막은 방문자·개인정보 검사. 걸리면 승인 대기로 보낸 까닭 */
function verdict(state: CommentState, body: string, visitor: string | null) {
  const reasons: string[] = [];
  const squashed = body.replace(/\s+/g, '').toLowerCase();
  const word = state.bannedWords.find((item) =>
    squashed.includes(item.word.replace(/\s+/g, '').toLowerCase()),
  );
  if (word !== undefined) reasons.push('banned-word');
  if ((body.match(LINK) ?? []).length > LINK_LIMIT) reasons.push('links');
  if (PHONE.test(body)) reasons.push('personal-data');
  if (visitor !== null && state.blocks.some((block) => Date.parse(block.until) > Date.now())) {
    reasons.push('blocked-visitor');
  }
  return { reasons, word: word?.word ?? null };
}

function checkBody(body: string): string {
  const trimmed = body.trim();
  if (lengthOf(trimmed) < 1 || lengthOf(trimmed) > MAX_LENGTH) {
    throw fieldError('body', `댓글은 1~${MAX_LENGTH}자로 써 주세요.`);
  }
  return trimmed;
}

function receipt(
  comment: FakeComment,
  host: CommentHost,
  viewer: number | null,
): Api['CommentReceipt'] {
  return comment.status === 'PUBLISHED'
    ? {
        id: comment.id,
        status: 'PUBLISHED',
        comment: view(comment, host, memberNames(host), viewer, []),
        version: comment.bodyVersion ?? 0,
        stateToken: null,
      }
    : {
        // 서버와 같다: 승인 대기여도 번호를 준다(쓴 탭의 "확인 중인 내 댓글"). 봇 함정(저장하지 않은 자리, 번호 0)만 없다
        id: comment.id === 0 ? null : comment.id,
        status: 'PENDING',
        comment: null,
        version: comment.bodyVersion ?? 0,
        stateToken:
          comment.id === 0 || comment.authorKind !== 'GUEST' ? null : stateToken(comment.id),
      };
}

/** 비회원이 자기 댓글의 상태를 확인하는 값(서버는 서명한 값을 준다) */
const stateToken = (id: number) => `state-${id}`;

function guestState(
  state: CommentState,
  host: CommentHost,
  id: number,
  token: string,
): Api['GuestStateView']['state'] {
  if (token !== stateToken(id)) return 'UNKNOWN';
  const comment = state.comments.find((item) => item.id === id);
  if (comment === undefined || comment.status === 'DELETED') return 'DELETED';
  if (host.reportState(id) !== null) return 'LISTED';
  if (comment.status !== 'HIDDEN') return comment.status;
  return state.comments.some((reply) => reply.parentId === id && reply.status === 'PUBLISHED')
    ? 'LISTED'
    : 'HIDDEN';
}

function parentFor(state: CommentState, type: string, id: number, raw: unknown): number | null {
  if (raw === undefined || raw === null) return null;
  const parent = state.comments.find(
    (comment) => comment.id === Number(raw) && comment.type === type && comment.ownerId === id,
  );
  if (parent?.parentId !== null || parent.status !== 'PUBLISHED') {
    throw fieldError('parentId', '답글을 달 수 없는 댓글입니다.');
  }
  return parent.id;
}

/** 공개된 댓글을 알린다: 답글은 원 댓글을 쓴 사람에게, 원 댓글은 글을 쓴 회원에게. 자기 글은 빼고, 묶지 않고 바로 보낸다 */
function notifyPublished(state: CommentState, host: CommentHost, comment: FakeComment): void {
  if (comment.status !== 'PUBLISHED') return;
  const path = host.lookup(comment.type, comment.ownerId)?.path ?? '/';
  const off = (what: { comment: number } | { post: string }) => {
    const token = host.token();
    state.noticeOffTokens.set(token, what);
    return token;
  };
  if (comment.parentId === null) {
    const post = `${comment.type}|${comment.ownerId}`;
    const author = host.author(comment.type, comment.ownerId);
    if (author === null || author.id === comment.memberId) return;
    if (state.noticeOff.has(author.id) || state.postNoticeOff.has(post)) return;
    host.sendMail(author.email, '[KASL 데모] 쓰신 글에 댓글이 달렸습니다', [
      'KASL 데모에 쓰신 글에 댓글 1개가 새로 달렸습니다.',
      `${host.origin}${path}`,
      '이 글의 댓글 알림 끄기:',
      `${host.origin}/comment-post-notice-off#${off({ post })}`,
    ]);
    return;
  }
  const parent = state.comments.find((item) => item.id === comment.parentId);
  if (parent === undefined || parent.replyNotice === false) return;
  let to = parent.replyNotice === true ? parent.email : null;
  if (parent.memberId !== null) {
    if (state.noticeOff.has(parent.memberId) || parent.memberId === comment.memberId) return;
    const me = host.member();
    to = me !== null && me.id === parent.memberId ? me.email : 'member@example.com';
  }
  if (to === null) return;
  host.sendMail(to, '[KASL 데모] 댓글에 답글이 달렸습니다', [
    'KASL 데모에 남기신 댓글에 답글 1개가 새로 달렸습니다.',
    `${host.origin}${path}#comment-${parent.id}`,
    '이 댓글의 답글 알림 끄기:',
    `${host.origin}/comment-notice-off#${off({ comment: parent.id })}`,
  ]);
}

/** 비회원이 인증한 이메일을 남기면 보내는 등록 안내 메일: 주소를 지우는 링크와, 켰으면 답글 알림을 끄는 링크 */
function sendEmailSaved(state: CommentState, host: CommentHost, comment: FakeComment): void {
  if (comment.email === null) return;
  const remove = host.token();
  state.emailTokens.set(remove, comment.id);
  const lines = [
    'KASL 데모의 댓글에 이 이메일 주소를 남기셨습니다. 댓글에 대한 조치 사실과 개인정보 유출 통지, 비밀번호를 잊었을 때의 삭제 확인 링크를 이 주소로 보냅니다.',
  ];
  if (comment.replyNotice === true) {
    const off = host.token();
    state.noticeOffTokens.set(off, { comment: comment.id });
    lines.push('이 댓글의 답글 알림 끄기:', `${host.origin}/comment-notice-off#${off}`);
  }
  lines.push('이 주소 삭제:', `${host.origin}/comment-email-remove#${remove}`);
  host.sendMail(comment.email, '[KASL 데모] 댓글에 이메일 주소를 남겼습니다', lines);
}

const CODE_VALIDITY = 10 * 60_000;
const CODE_ATTEMPTS = 5;
const CODE_EXTENSIONS = 10;
const VERIFIED_VALIDITY = 30 * 60_000;

/** 이 브라우저가 지금 그 주소로 쓸 수 있는지 */
const emailVerified = (state: CommentState, email: string) =>
  state.emailCode !== null &&
  state.emailCode.email === email.toLowerCase() &&
  (state.emailCode.verifiedUntil ?? 0) > Date.now();

/** 아직 넣을 수 있는 코드. 없으면 400 `code-expired` */
function liveCode(state: CommentState): FakeEmailCode {
  const found = state.emailCode;
  if (
    found === null ||
    found.verifiedUntil !== null ||
    found.expiresAt <= Date.now() ||
    found.attempts >= CODE_ATTEMPTS
  ) {
    throw new Problem(
      400,
      'code-expired',
      '사용할 수 있는 인증 코드가 없습니다. 기한이 지났거나, 여러 번 틀렸거나, 다른 브라우저에서 요청한 코드입니다. 새 코드를 받아 주세요.',
    );
  }
  return found;
}

const codeClock = (code: FakeEmailCode) => ({
  expiresInSeconds: Math.floor((code.expiresAt - Date.now()) / 1000),
  extensionsLeft: CODE_EXTENSIONS - code.extensions,
});

/** 인증 코드 요청: 댓글을 먼저 검사하고, 쓸 수 있는 코드가 남아 있으면 다시 보내지 않는다 */
function requestEmailCode(
  state: CommentState,
  host: CommentHost,
  body: Record<string, unknown>,
): Api['EmailCodeState'] {
  const comment = (body['comment'] ?? {}) as Record<string, unknown>;
  const first = {
    verified: false,
    sent: true,
    expiresInSeconds: CODE_VALIDITY / 1000,
    extensionsLeft: CODE_EXTENSIONS,
  };
  const checked = checkComment(state, host, comment, null);
  if (checked === null) return first;
  const email = checked.email;
  if (email === null) throw fieldError('email', '이메일 주소를 입력해 주세요.');
  if (emailVerified(state, email)) {
    return { verified: true, sent: false, expiresInSeconds: null, extensionsLeft: null };
  }
  const now = Date.now();
  const kept = state.emailCode;
  if (
    body['resend'] !== true &&
    kept !== null &&
    kept.email === email.toLowerCase() &&
    kept.verifiedUntil === null &&
    kept.expiresAt > now &&
    kept.attempts < CODE_ATTEMPTS
  ) {
    return { verified: false, sent: false, ...codeClock(kept) };
  }
  const code = String(Math.floor(Math.random() * 1_000_000)).padStart(6, '0');
  state.emailCode = {
    email: email.toLowerCase(),
    code,
    createdAt: now,
    expiresAt: now + CODE_VALIDITY,
    attempts: 0,
    extensions: 0,
    verifiedUntil: null,
  };
  host.sendMail(email, '[KASL 데모] 댓글 이메일 인증 코드', [
    'KASL 데모에 댓글을 등록하면서 이 이메일 주소를 입력하셨습니다. 댓글 작성 화면에 아래 인증 코드를 입력하면 댓글이 등록됩니다.',
    `인증 코드: ${code}`,
  ]);
  return first;
}

function verifyEmailCode(state: CommentState, code: string): void {
  const found = liveCode(state);
  if (code.trim() !== found.code) {
    found.attempts += 1;
    const left = CODE_ATTEMPTS - found.attempts;
    if (left <= 0) liveCode(state);
    throw new Problem(
      400,
      'code-invalid',
      `인증 코드가 맞지 않습니다. ${left}번 더 입력할 수 있습니다.`,
      { attemptsLeft: left },
    );
  }
  found.verifiedUntil = Date.now() + VERIFIED_VALIDITY;
}

function extendEmailCode(state: CommentState): Api['EmailCodeExtension'] {
  const found = liveCode(state);
  const cap = found.createdAt + CODE_EXTENSIONS * CODE_VALIDITY;
  if (found.extensions >= CODE_EXTENSIONS || found.expiresAt >= cap) {
    throw new Problem(
      409,
      'code-extension-limit',
      '이 인증 코드는 더 연장할 수 없습니다(코드 하나에 10번까지). [코드 다시 받기]를 눌러 새 코드를 받아 주세요.',
    );
  }
  const next = Math.min(Date.now() + CODE_VALIDITY, cap);
  if (next > found.expiresAt) {
    found.expiresAt = next;
    found.extensions += 1;
  }
  return { expiresAt: iso(found.expiresAt), ...codeClock(found) };
}

/** 쓰기의 검사. 등록과 인증 코드 요청이 함께 쓴다. 봇 함정에 걸렸으면 null */
function checkComment(
  state: CommentState,
  host: CommentHost,
  body: Record<string, unknown>,
  member: { id: number } | null,
) {
  const type = text(body['type']);
  const id = Number(body['id']);
  const { policy } = policyOf(state, host, type, id, member?.id ?? null);
  if (policy.closed) throw new Problem(409, 'comments-closed', '댓글을 닫은 글입니다.');
  const allowed =
    member === null
      ? policy.audience === 'GUESTS' || policy.audience === 'BOTH'
      : policy.audience !== 'GUESTS';
  if (!allowed) throw new Problem(403, 'comment-audience', '이 글에는 댓글을 쓸 수 없습니다.');
  // 처리방침을 시행하기 전에는 비회원 댓글을 받지 않는다 (`Comments.createGuest`)
  if (member === null && state.privacyPolicyPending) {
    throw new Problem(
      409,
      'privacy-policy-required',
      '이 기능에 적용할 개인정보 처리방침을 준비하고 있어, 지금은 이 기능으로 개인정보를 받지 않습니다. 나중에 다시 이용해 주세요.',
    );
  }
  if (member === null && state.termsPending) {
    throw new Problem(
      409,
      'terms-required',
      '비회원 댓글에 적용할 이용약관이 아직 없어 지금은 비회원 댓글을 받지 않습니다.',
    );
  }
  const parentId = parentFor(state, type, id, body['parentId']);
  const content = checkBody(text(body['body']));
  const visitor = member === null ? VISITOR : null;
  const found = verdict(state, content, visitor);
  if (found.reasons.includes('personal-data') && body['personalDataConfirmed'] !== true) {
    throw new Problem(422, 'comment-personal-data', '개인정보로 보이는 내용이 있습니다.', {
      kinds: ['PHONE'],
    });
  }
  let nickname: string | null = null;
  let password: string | null = null;
  let email: string | null = null;
  if (member === null) {
    // 봇 함정: 저장하지 않고 받은 것처럼 답한다
    if (text(body['website']) !== '') return null;
    if (!state.formTokens.has(text(body['token']))) {
      throw fieldError('token', '쓰기 화면을 다시 열어 주세요.');
    }
    nickname = text(body['nickname']).trim();
    if (lengthOf(nickname) < 2 || lengthOf(nickname) > 20) {
      throw fieldError('nickname', '닉네임은 2~20자로 써 주세요.');
    }
    if (nickname === '운영자' || nickname === '관리자') {
      throw fieldError(
        'nickname',
        `닉네임에 사용할 수 없는 말이 들어 있습니다: ${nickname}. 관리자나 사이트가 작성한 글로 오인될 수 있는 닉네임은 받지 않습니다. 다른 닉네임을 입력해 주세요.`,
      );
    }
    password = text(body['password']);
    if (lengthOf(password) < GUEST_PASSWORD_MIN || lengthOf(password) > GUEST_PASSWORD_MAX) {
      throw fieldError('password', '비밀번호는 15자부터 128자까지 입력해 주세요.');
    }
    const address = text(body['email']).trim();
    if (address !== '') {
      if (!EMAIL.test(address)) throw fieldError('email', '이메일 주소의 형식이 맞지 않습니다.');
      if (body['emailConsent'] !== true) {
        throw fieldError('emailConsent', '이메일을 남기려면 수집·이용에 동의해 주세요.');
      }
      email = address;
    } else if (parentId === null && body['replyNotice'] === true) {
      throw fieldError(
        'email',
        '답글 알림을 받으려면 이메일을 입력하고 이메일 수집·이용에 동의해 주세요.',
      );
    }
  }
  return { type, id, policy, parentId, content, visitor, found, nickname, password, email };
}

function writeComment(
  state: CommentState,
  host: CommentHost,
  body: Record<string, unknown>,
  member: { id: number } | null,
): FakeComment {
  const checked = checkComment(state, host, body, member);
  if (checked === null) {
    return { ...placeholderComment(text(body['type']), Number(body['id'])), status: 'PENDING' };
  }
  const { type, id, policy, parentId, content, visitor, found, nickname, password, email } =
    checked;
  if (email !== null && !emailVerified(state, email)) {
    throw new Problem(
      409,
      'comment-email-unverified',
      '이메일 인증이 필요합니다. [등록]을 다시 눌러 인증 코드를 받아 주세요. 이메일 없이 등록하려면 이메일 입력란을 비워 주세요.',
    );
  }
  const review = member === null ? policy.guestReview : policy.memberReview;
  const comment: FakeComment = {
    id: state.nextId,
    type,
    ownerId: id,
    parentId,
    authorKind: member === null ? 'GUEST' : 'MEMBER',
    nickname,
    memberId: member?.id ?? null,
    password,
    email,
    body: content,
    status: review === 'APPROVAL' || found.reasons.length > 0 ? 'PENDING' : 'PUBLISHED',
    createdAt: Date.now(),
    editedAt: null,
    flagReasons: found.reasons,
    flagWord: found.word,
    visitor,
    version: 0,
    replyNotice: parentId === null && (member !== null || body['replyNotice'] === true),
  };
  state.nextId += 1;
  state.comments.push(comment);
  sendEmailSaved(state, host, comment);
  notifyPublished(state, host, comment);
  return comment;
}

function placeholderComment(type: string, id: number): FakeComment {
  return {
    id: 0,
    type,
    ownerId: id,
    parentId: null,
    authorKind: 'GUEST',
    nickname: null,
    memberId: null,
    password: null,
    email: null,
    body: null,
    status: 'PENDING',
    createdAt: Date.now(),
    editedAt: null,
    flagReasons: [],
    flagWord: null,
    visitor: null,
    version: 0,
  };
}

function editable(
  state: CommentState,
  host: CommentHost,
  id: number,
  viewer: number | null,
): FakeComment {
  const comment = state.comments.find((item) => item.id === id);
  if (comment === undefined || comment.status === 'DELETED') throw notFound();
  policyOf(state, host, comment.type, comment.ownerId, viewer);
  if (host.pendingReportId(id) !== null) {
    throw new Problem(409, 'under-report', '신고를 처리하는 중인 댓글이라 수정할 수 없습니다.');
  }
  if (host.reportState(id) !== null) {
    throw new Problem(409, 'conflict', '관리자가 숨긴 댓글이라 수정할 수 없습니다.');
  }
  return comment;
}

function checkPassword(comment: FakeComment, password: string): void {
  if (comment.authorKind !== 'GUEST' || comment.password !== password) {
    throw new Problem(403, 'comment-password', '비밀번호가 맞지 않습니다.', { remaining: 4 });
  }
}

function edit(state: CommentState, comment: FakeComment, body: Record<string, unknown>) {
  // 숨긴 댓글은 지울 수는 있고 고칠 수는 없다
  if (comment.status === 'HIDDEN') {
    throw new Problem(409, 'conflict', '관리자가 숨긴 댓글이라 수정할 수 없습니다.');
  }
  const content = checkBody(text(body['body']));
  // 화면이 읽은 본문의 버전이 다르거나 없으면 거부한다
  if (body['version'] !== (comment.bodyVersion ?? 0)) {
    throw new Problem(409, 'conflict', '다른 곳에서 먼저 수정했습니다.');
  }
  const found = verdict(state, content, comment.visitor);
  // 고칠 때도 첫 작성과 같이 개인정보 경고를 먼저 낸다
  if (found.reasons.includes('personal-data') && body['personalDataConfirmed'] !== true) {
    throw new Problem(422, 'comment-personal-data', '개인정보로 보이는 내용이 있습니다.', {
      kinds: ['PHONE'],
    });
  }
  comment.body = content;
  comment.editedAt = Date.now();
  comment.version += 1;
  comment.bodyVersion = (comment.bodyVersion ?? 0) + 1;
  if (found.reasons.length > 0) {
    comment.status = 'PENDING';
    comment.flagReasons = found.reasons;
    comment.flagWord = found.word;
  }
}

function remove(state: CommentState, comment: FakeComment): void {
  comment.body = null;
  comment.status = 'DELETED';
  comment.version += 1;
  // 답글이 없으면 자리도 남기지 않는다
  if (
    !state.comments.some((reply) => reply.parentId === comment.id && reply.status === 'PUBLISHED')
  ) {
    state.comments = state.comments.filter((item) => item.id !== comment.id);
  }
}

/**
 * 공개·회원 댓글 API. 맡지 않는 주소면 null. CSRF 검사는 부르는 쪽(`fake-api.ts`)이 먼저 한다.
 */
export function routeComment(
  state: CommentState,
  host: CommentHost,
  request: CommentRequest,
): Reply | null {
  const { method, path, url, body } = request;
  const key = `${method} ${path}`;
  const me = host.member();

  if (key === 'GET /api/public/comments/targets') {
    // 댓글 대상의 공개 범위: 화면이 이 값으로 회원 영역을 고른다
    const membersOnlyTypes = [
      ...new Set(
        host
          .targets()
          .filter((target) => target.membersOnly === true)
          .map((target) => target.type),
      ),
    ].sort();
    return { status: 200, body: { membersOnlyTypes } satisfies Api['CommentTargets'] };
  }
  if (key === 'GET /api/public/comments') {
    const target = targetOf(url);
    return { status: 200, body: listPage(state, host, target.type, target.id, url, null) };
  }
  if (key === 'GET /api/public/comments/form-token') {
    const target = targetOf(url);
    policyOf(state, host, target.type, target.id, null);
    const issued = host.token();
    state.formTokens.add(issued);
    return { status: 200, body: { token: issued } satisfies Api['FormToken'] };
  }
  if (key === 'POST /api/public/comments') {
    const comment = writeComment(state, host, body, null);
    return { status: 201, body: receipt(comment, host, null) };
  }
  if (key === 'POST /api/public/comments/guest-states') {
    const asked = Array.isArray(body['comments']) ? (body['comments'] as unknown[]) : [];
    const items = asked.map((raw) => {
      const one = raw as Record<string, unknown>;
      const id = Number(one['id']);
      return { id, state: guestState(state, host, id, text(one['token'])) };
    });
    return { status: 200, body: { items } satisfies Api['GuestStates'] };
  }
  if (key === 'POST /api/public/comments/delete-by-link') {
    const id = state.deleteTokens.get(text(body['token']));
    const comment = state.comments.find((item) => item.id === id);
    if (comment === undefined) throw notFound();
    state.deleteTokens.delete(text(body['token']));
    remove(state, comment);
    return { status: 204 };
  }
  if (key === 'POST /api/public/comments/notice-off') {
    const what = state.noticeOffTokens.get(text(body['token']));
    if (what === undefined) throw fieldError('token', '알림 끄기 링크가 맞지 않습니다.');
    if ('post' in what) state.postNoticeOff.add(what.post);
    else {
      const comment = state.comments.find((item) => item.id === what.comment);
      if (comment !== undefined) comment.replyNotice = false;
    }
    return { status: 204 };
  }
  if (key === 'POST /api/public/comments/email-code') {
    return { status: 200, body: requestEmailCode(state, host, body) };
  }
  if (key === 'POST /api/public/comments/email-code/verify') {
    verifyEmailCode(state, text(body['code']));
    return { status: 204 };
  }
  if (key === 'POST /api/public/comments/email-code/extend') {
    return { status: 200, body: extendEmailCode(state) };
  }
  if (key === 'POST /api/public/comments/email-remove') {
    const found = state.emailTokens.get(text(body['token']));
    if (found === undefined) {
      throw fieldError('token', '링크가 맞지 않습니다. 이메일의 링크를 다시 열어 주세요.');
    }
    const comment = state.comments.find((item) => item.id === found);
    if (comment !== undefined) {
      comment.email = null;
      comment.replyNotice = false;
    }
    return { status: 204 };
  }
  const guest = /^\/api\/public\/comments\/(\d+)\/(edit|delete|delete-link)$/.exec(path);
  if (guest !== null && method === 'POST') {
    const comment = editable(state, host, Number(guest[1]), null);
    if (guest[2] === 'delete-link') {
      // 주소가 맞는지 드러내지 않는다: 늘 204
      const address = text(body['email']).trim().toLowerCase();
      if (comment.email !== null && comment.email.toLowerCase() === address) {
        const issued = host.token();
        state.deleteTokens.set(issued, comment.id);
        host.sendMail(comment.email, '[KASL 데모] 댓글 삭제 확인', [
          '남기신 댓글을 지우려면 아래 링크를 여세요. 링크는 24시간 동안 사용할 수 있습니다.',
          `${host.origin}/comment-delete#${issued}`,
        ]);
      }
      return { status: 204 };
    }
    checkPassword(comment, text(body['password']));
    if (guest[2] === 'delete') {
      remove(state, comment);
      return { status: 204 };
    }
    edit(state, comment, body);
    return { status: 200, body: receipt(comment, host, null) };
  }

  if (!path.startsWith('/api/member/comments')) return null;
  if (me === null) throw new Problem(401, 'unauthenticated', '로그인이 필요합니다.');
  if (key === 'GET /api/member/comments') {
    const target = targetOf(url);
    return { status: 200, body: listPage(state, host, target.type, target.id, url, me.id) };
  }
  if (key === 'GET /api/member/comments/pending') {
    const target = targetOf(url);
    policyOf(state, host, target.type, target.id, me.id);
    const members = memberNames(host);
    return {
      status: 200,
      body: state.comments
        .filter(
          (comment) =>
            comment.type === target.type &&
            comment.ownerId === target.id &&
            comment.memberId === me.id &&
            comment.status === 'PENDING',
        )
        .map((comment) => view(comment, host, members, me.id, [])),
    };
  }
  if (key === 'POST /api/member/comments') {
    if (Number(body['writerId']) !== me.id) {
      throw new Problem(
        409,
        'writer-changed',
        '댓글을 작성한 회원과 지금 로그인한 회원이 달라 등록하지 않았습니다.',
      );
    }
    const comment = writeComment(state, host, body, me);
    return { status: 201, body: receipt(comment, host, me.id) };
  }
  if (key === 'GET /api/member/comments/settings') {
    return {
      status: 200,
      body: { notice: !state.noticeOff.has(me.id) } satisfies Api['NoticeSettings'],
    };
  }
  if (key === 'PUT /api/member/comments/settings') {
    if (body['notice'] === false) state.noticeOff.add(me.id);
    else state.noticeOff.delete(me.id);
    return {
      status: 200,
      body: { notice: !state.noticeOff.has(me.id) } satisfies Api['NoticeSettings'],
    };
  }
  // 내가 쓴 글 하나의 댓글 알림. 내 글이 아니면 없는 글과 같은 404다
  if (key === 'PUT /api/member/comments/post-notice') {
    const type = text(body['type']);
    const id = Number(body['id']);
    if (host.author(type, id)?.id !== me.id) throw notFound();
    const enabled = body['enabled'] === true;
    if (enabled) state.postNoticeOff.delete(`${type}|${id}`);
    else state.postNoticeOff.add(`${type}|${id}`);
    return { status: 200, body: { enabled } satisfies Api['NoticeToggle'] };
  }
  const toggle = /^\/api\/member\/comments\/(\d+)\/notice$/.exec(path);
  if (toggle !== null && method === 'PUT') {
    const comment = state.comments.find((item) => item.id === Number(toggle[1]));
    if (comment?.memberId !== me.id || comment.parentId !== null) throw notFound();
    comment.replyNotice = body['enabled'] === true;
    return { status: 200, body: { enabled: comment.replyNotice } satisfies Api['NoticeToggle'] };
  }
  // 내가 작성한 댓글: 최근 것부터. 지금 볼 수 없는 글이면 제목과 경로를 내지 않는다
  if (key === 'GET /api/member/comments/mine') {
    const own = state.comments
      .filter((comment) => comment.memberId === me.id && comment.status !== 'DELETED')
      .sort((a, b) => b.id - a.id);
    const pageCount = Math.max(1, Math.ceil(own.length / PAGE_SIZE));
    const page = Math.min(Math.max(1, Number(url.searchParams.get('page') ?? '1')), pageCount);
    const body: Api['MyCommentPage'] = {
      total: own.length,
      page,
      pageCount,
      maxLength: MAX_LENGTH,
      items: own.slice((page - 1) * PAGE_SIZE, page * PAGE_SIZE).map((comment) => {
        const target = host.lookup(comment.type, comment.ownerId);
        return {
          id: comment.id,
          reply: comment.parentId !== null,
          body: comment.body ?? '',
          state: host.reportState(comment.id) === 'BLOCKED' ? 'BLOCKED' : comment.status,
          createdAt: iso(comment.createdAt),
          edited: comment.editedAt !== null,
          blockBasis: null,
          exposureHidden: null,
          version: comment.bodyVersion ?? 0,
          target:
            target === null
              ? null
              : { title: target.title, path: `${target.path}#comment-${comment.id}`, locale: '' },
        };
      }),
    };
    return { status: 200, body };
  }
  const own = /^\/api\/member\/comments\/(\d+)$/.exec(path);
  if (own !== null && method === 'DELETE') {
    // 자기 댓글은 그 글을 지금 볼 수 없어도 지운다
    const comment = state.comments.find((item) => item.id === Number(own[1]));
    if (comment === undefined || comment.status === 'DELETED' || comment.memberId !== me.id) {
      throw notFound();
    }
    remove(state, comment);
    return { status: 204 };
  }
  if (own !== null && method === 'PUT') {
    const comment = editable(state, host, Number(own[1]), me.id);
    if (comment.memberId !== me.id) throw notFound();
    edit(state, comment, body);
    return { status: 200, body: receipt(comment, host, me.id) };
  }
  return null;
}

function adminView(
  state: CommentState,
  host: CommentHost,
  comment: FakeComment,
): Api['CommentAdminView'] {
  const target = host.lookup(comment.type, comment.ownerId);
  const report = host.reportState(comment.id);
  const sameVisitor =
    comment.visitor === null
      ? 0
      : state.comments.filter((item) => item.visitor === comment.visitor).length;
  return {
    id: comment.id,
    ownerType: comment.type,
    ownerId: comment.ownerId,
    title: target?.title ?? null,
    publicPath: target?.path ?? null,
    parentId: comment.parentId,
    authorKind: comment.authorKind,
    authorName: comment.authorKind === 'ADMIN' ? null : authorName(comment, memberNames(host)),
    body: comment.body,
    status: comment.status,
    publicState: report ?? comment.status,
    reportBlocked: report === 'BLOCKED',
    reportRemoved: report === 'REMOVED',
    underReport: host.underReport(comment.id),
    flagReasons: comment.flagReasons,
    flagWord: comment.flagWord,
    sameVisitorCount: sameVisitor,
    visitorKnown: comment.visitor !== null,
    createdAt: iso(comment.createdAt),
    editedAt: comment.editedAt === null ? null : iso(comment.editedAt),
    threadClosed: state.closed.has(`${comment.type}|${comment.ownerId}`),
    version: comment.version,
    purgeCheck: 'FREE',
    editBlockedByReport: host.pendingReportId(comment.id) !== null,
    pendingReportId: host.pendingReportId(comment.id),
  };
}

const REASON_NAMES: Record<string, string> = {
  SPAM: '광고·도배',
  ABUSE: '욕설·비방',
  PERSONAL_DATA: '개인정보 노출',
  RIGHTS: '권리 침해(명예훼손·사생활·저작권 등)',
  OFF_TOPIC: '주제와 무관',
  OTHER: '그 밖의 금지 행위(도용·사칭, 불법 정보, 운영 방해 등)',
};

/** 숨김과 삭제는 사유가 필수다(글쓴이에게 메일로 간다) */
function checkReason(action: string, reason: unknown): string {
  const name = REASON_NAMES[text(reason)];
  if ((action === 'HIDE' || action === 'DELETE') && name === undefined) {
    throw fieldError('reason', '사유를 선택해 주세요.');
  }
  return name ?? '';
}

function act(
  state: CommentState,
  host: CommentHost,
  comment: FakeComment,
  action: string,
  reason: string,
): void {
  if (host.reportState(comment.id) !== null) {
    throw new Problem(409, 'conflict', '신고로 조치한 댓글은 신고 메뉴에서 처리합니다.');
  }
  const status = comment.status;
  const to =
    comment.memberId === null
      ? comment.email
      : comment.memberId === host.member()?.id
        ? (host.member()?.email ?? null)
        : 'member@example.com';
  if (action === 'APPROVE' && status === 'PENDING') {
    comment.status = 'PUBLISHED';
    comment.flagReasons = [];
    comment.flagWord = null;
    notifyPublished(state, host, comment);
  } else if (action === 'HIDE' && (status === 'PUBLISHED' || status === 'PENDING')) {
    comment.status = 'HIDDEN';
  } else if (action === 'UNHIDE' && status === 'HIDDEN') {
    comment.status = 'PUBLISHED';
  } else if (action === 'DELETE' && status !== 'DELETED') {
    comment.body = null;
    comment.status = 'DELETED';
  } else {
    throw new Problem(409, 'conflict', '지금 상태에서는 할 수 없습니다.');
  }
  comment.version += 1;
  if ((action === 'HIDE' || action === 'DELETE') && to !== null) {
    host.sendMail(
      to,
      `[KASL 데모] 댓글이 ${action === 'HIDE' ? '숨겨졌습니다' : '삭제되었습니다'}`,
      [
        `운영자가 쓰신 댓글을 ${action === 'HIDE' ? '숨겼습니다' : '삭제했습니다'}.`,
        `사유: ${reason}`,
        action === 'HIDE'
          ? '숨긴 댓글은 운영자가 다시 표시되게 할 수 있습니다. 숨긴 것에 이의가 있으면 사이트의 문의처로 알려 주세요.'
          : '삭제한 댓글은 복구할 수 없습니다. 삭제한 이유를 문의하시려면 사이트의 문의처로 연락해 주세요.',
      ],
    );
  }
}

/**
 * 댓글의 관리자 API. 맡지 않는 주소면 null. 로그인·CSRF 검사는 부르는 쪽이 먼저 한다.
 */
export function routeCommentAdmin(
  state: CommentState,
  host: CommentHost,
  request: CommentRequest,
): Reply | null {
  const { method, path, url, body } = request;
  const key = `${method} ${path}`;
  if (!path.startsWith('/api/admin/comment')) return null;
  const need = (menu: string, action: string) => {
    if (!host.can(menu, action)) throw new Problem(403, 'forbidden', '권한이 없습니다.');
  };
  const find = (id: number) => {
    const comment = state.comments.find((item) => item.id === id);
    if (comment === undefined) throw notFound();
    return comment;
  };

  // 비회원 댓글을 켠 곳이 있는데 이용약관 때문에 받지 않는지 (`CommentAdminController.guestStatus`)
  if (
    key === 'GET /api/admin/comments/guest-status' ||
    key === 'GET /api/admin/comment-settings/guest-status'
  ) {
    need(path.includes('comment-settings') ? COMMENT_SETTINGS_MENU : COMMENTS_MENU, 'VIEW');
    const enabled = host.targets().some((target) => {
      const { audience } = settingOf(state, target.type, target.scope);
      return audience === 'GUESTS' || audience === 'BOTH';
    });
    const view: Api['GuestStatusView'] = {
      blockedByTerms: enabled && state.termsPending,
      blockedByPrivacy: enabled && state.privacyPolicyPending,
      guestsOnly: !host.membersAvailable,
    };
    return { status: 200, body: view };
  }
  if (key === 'GET /api/admin/comments') {
    need(COMMENTS_MENU, 'VIEW');
    const status = url.searchParams.get('status');
    const type = url.searchParams.get('type');
    const id = url.searchParams.get('id');
    const same = url.searchParams.get('sameVisitorOf');
    let items = state.comments.filter(
      (comment) =>
        (status === null || comment.status === status) &&
        (type === null || comment.type === type) &&
        (id === null || comment.ownerId === Number(id)),
    );
    if (same !== null) {
      const origin = find(Number(same));
      items =
        origin.visitor === null ? [] : items.filter((item) => item.visitor === origin.visitor);
    }
    items = [...items].sort((a, b) =>
      status === 'PENDING' ? a.createdAt - b.createdAt : b.createdAt - a.createdAt,
    );
    return {
      status: 200,
      body: paged(
        items.map((item) => adminView(state, host, item)),
        url,
      ),
    };
  }
  if (key === 'POST /api/admin/comments/bulk') {
    const action = text(body['action']);
    need(COMMENTS_MENU, action === 'DELETE' ? 'DELETE' : 'UPDATE');
    const ids = Array.isArray(body['ids']) ? body['ids'].map(Number) : [];
    if (ids.length === 0 || ids.length > 100) throw fieldError('ids', '1~100건을 골라 주세요.');
    const reason = checkReason(action, body['reason']);
    const results: Api['BulkResult'][] = ids.map((id) => {
      const comment = state.comments.find((item) => item.id === id);
      if (comment === undefined) return { id, ok: false, error: 'not-found' };
      try {
        act(state, host, comment, action, reason);
        return { id, ok: true, error: null };
      } catch {
        return { id, ok: false, error: 'conflict' };
      }
    });
    return { status: 200, body: results };
  }
  const thread = /^\/api\/admin\/comments\/threads\/([^/]+)\/(\d+)(\/closed)?$/.exec(path);
  if (thread !== null) {
    const type = decodeURIComponent(thread[1] ?? '');
    const id = Number(thread[2]);
    if (
      host.lookup(type, id) === null &&
      !state.comments.some((item) => item.type === type && item.ownerId === id)
    ) {
      throw notFound();
    }
    const threadKey = `${type}|${id}`;
    if (thread[3] !== undefined && method === 'PUT') {
      need(COMMENTS_MENU, 'UPDATE');
      const mode = body['mode'];
      const reason = typeof body['reason'] === 'string' ? body['reason'].trim() : '';
      if (mode === 'NEW_ONLY' || mode === 'HIDE_ALL') {
        if (reason === '') throw fieldError('reason', '차단하는 이유를 입력해 주세요.');
        state.closed.set(threadKey, { mode, reason, at: new Date().toISOString() });
      } else {
        state.closed.delete(threadKey);
      }
    } else {
      need(COMMENTS_MENU, 'VIEW');
    }
    const scope = host.scopeOf(type, id);
    const membersOnly = host.targets().find((target) => target.type === type)?.membersOnly === true;
    const view: Api['ThreadView'] = {
      ownerType: type,
      ownerId: id,
      closed: state.closed.has(threadKey),
      mode: state.closed.get(threadKey)?.mode ?? 'OPEN',
      reason: state.closed.get(threadKey)?.reason ?? null,
      closedAt: state.closed.get(threadKey)?.at ?? null,
      publicCount: state.comments.filter(
        (item) => item.type === type && item.ownerId === id && item.status === 'PUBLISHED',
      ).length,
      accepting: scope !== null && audienceOf(state, host, type, scope, membersOnly) !== 'OFF',
    };
    return { status: 200, body: view };
  }
  const one = /^\/api\/admin\/comments\/(\d+)(\/actions|\/reply|\/block-visitor)?$/.exec(path);
  if (one !== null) {
    const comment = find(Number(one[1]));
    const sub = one[2];
    if (sub === undefined && method === 'GET') {
      need(COMMENTS_MENU, 'VIEW');
      return { status: 200, body: adminView(state, host, comment) };
    }
    if (sub === undefined && method === 'PUT') {
      // 운영자 답글 고치기: 처리 중인 신고가 있으면 409와 신고 번호
      need(COMMENTS_MENU, 'UPDATE');
      if (comment.authorKind !== 'ADMIN' || comment.status === 'DELETED') throw notFound();
      const content = checkBody(text(body['body']));
      if (body['version'] !== comment.version) {
        throw new Problem(409, 'conflict', '다른 사람이 먼저 바꿨습니다.');
      }
      const reportId = host.pendingReportId(comment.id);
      if (reportId !== null) {
        throw new Problem(409, 'under-report', '처리 중인 신고가 있어 수정할 수 없습니다.', {
          reportId,
        });
      }
      comment.body = content;
      comment.editedAt = Date.now();
      comment.version += 1;
      comment.bodyVersion = (comment.bodyVersion ?? 0) + 1;
      return { status: 200, body: adminView(state, host, comment) };
    }
    if (sub === '/actions' && method === 'POST') {
      const action = text(body['action']);
      need(COMMENTS_MENU, action === 'DELETE' ? 'DELETE' : 'UPDATE');
      const version = body['version'];
      if (typeof version === 'number' && version !== comment.version) {
        throw new Problem(409, 'conflict', '다른 사람이 먼저 바꿨습니다.');
      }
      act(state, host, comment, action, checkReason(action, body['reason']));
      return { status: 200, body: adminView(state, host, comment) };
    }
    if (sub === '/reply' && method === 'POST') {
      need(COMMENTS_MENU, 'UPDATE');
      if (comment.parentId !== null || comment.status !== 'PUBLISHED') {
        throw new Problem(409, 'conflict', '답글을 달 수 없는 댓글입니다.');
      }
      const reply: FakeComment = {
        ...placeholderComment(comment.type, comment.ownerId),
        id: state.nextId,
        parentId: comment.id,
        authorKind: 'ADMIN',
        body: checkBody(text(body['body'])),
        status: 'PUBLISHED',
      };
      state.nextId += 1;
      state.comments.push(reply);
      notifyPublished(state, host, reply);
      return { status: 201, body: receipt(reply, host, null) };
    }
    if (sub === '/block-visitor' && method === 'POST') {
      need(COMMENTS_MENU, 'UPDATE');
      if (comment.visitor === null) {
        throw new Problem(409, 'conflict', '이 방문자를 알아볼 정보가 없습니다.');
      }
      const days = Number(body['days']);
      if (!Number.isInteger(days) || days < 1 || days > 30) {
        throw fieldError('days', '기한은 1~30일입니다.');
      }
      const reason = text(body['reason']).trim();
      const block: Api['BlockView'] = {
        id: state.nextBlockId,
        until: iso(Date.now() + days * DAY),
        reason: reason === '' ? null : reason,
        createdAt: iso(Date.now()),
      };
      state.nextBlockId += 1;
      state.blocks.push(block);
      return { status: 201, body: block };
    }
    return null;
  }

  // 게시판 편집 화면의 "이 게시판의 댓글" 요약: 게시판 설정의 보기 권한으로 읽는다 (`BoardCommentSummaryController`)
  const boardSummary = /^\/api\/admin\/comment-settings\/boards\/(\d+)$/.exec(path);
  if (boardSummary !== null && method === 'GET') {
    need('board-settings', 'VIEW');
    const setting = settingOf(state, 'board-post', boardSummary[1] ?? '');
    const summary: Api['BoardCommentSummary'] = {
      audience: setting.audience,
      memberReview: setting.memberReview,
      guestReview: setting.guestReview,
    };
    return { status: 200, body: summary };
  }
  if (key === 'GET /api/admin/comment-settings') {
    need(COMMENT_SETTINGS_MENU, 'VIEW');
    const views: Api['SettingView'][] = host.targets().map((target) => {
      const own = state.settings.get(`${target.type}|${target.scope}`);
      const fallback = settingOf(state, target.type, target.scope);
      const defaults = DEFAULTS[target.type] ?? fallback;
      return {
        type: target.type,
        menu: target.menu,
        scope: target.scope,
        scopeLabel: target.scopeLabel,
        audience: fallback.audience,
        memberReview: fallback.memberReview,
        guestReview: fallback.guestReview,
        customized: own !== undefined,
        defaultAudience: defaults.audience,
        version: own?.version ?? 0,
        membersOnly: target.membersOnly ?? false,
      };
    });
    return { status: 200, body: views };
  }
  if (key === 'PUT /api/admin/comment-settings') {
    need(COMMENT_SETTINGS_MENU, 'UPDATE');
    const settingKey = `${text(body['type'])}|${text(body['scope'])}`;
    const own = state.settings.get(settingKey);
    if (typeof body['version'] === 'number' && body['version'] !== (own?.version ?? 0)) {
      throw new Problem(409, 'conflict', '다른 사람이 먼저 바꿨습니다.');
    }
    const next: FakeSetting = {
      audience: text(body['audience']) as Audience,
      memberReview: text(body['memberReview']) as Review,
      guestReview: text(body['guestReview']) as Review,
      version: (own?.version ?? 0) + 1,
    };
    state.settings.set(settingKey, next);
    const target = host.targets().find((item) => `${item.type}|${item.scope}` === settingKey);
    const view: Api['SettingView'] = {
      type: text(body['type']),
      menu: target?.menu ?? '',
      scope: text(body['scope']),
      scopeLabel: target?.scopeLabel ?? null,
      ...next,
      customized: true,
      defaultAudience: (DEFAULTS[text(body['type'])] ?? next).audience,
      membersOnly: target?.membersOnly ?? false,
    };
    return { status: 200, body: view };
  }
  if (key === 'GET /api/admin/comment-settings/banned-words') {
    need(COMMENT_SETTINGS_MENU, 'VIEW');
    return { status: 200, body: state.bannedWords };
  }
  if (key === 'POST /api/admin/comment-settings/banned-words') {
    need(COMMENT_SETTINGS_MENU, 'UPDATE');
    const word = text(body['word']).trim();
    if (word === '' || lengthOf(word) > 50) throw fieldError('word', '금지어는 1~50자입니다.');
    if (state.bannedWords.some((item) => item.word === word)) {
      throw fieldError('word', '이미 있는 금지어입니다.');
    }
    const added = { id: state.nextWordId, word, createdAt: iso(Date.now()) };
    state.nextWordId += 1;
    state.bannedWords.push(added);
    return { status: 201, body: added };
  }
  const word = /^\/api\/admin\/comment-settings\/banned-words\/(\d+)$/.exec(path);
  if (word !== null && method === 'DELETE') {
    need(COMMENT_SETTINGS_MENU, 'UPDATE');
    state.bannedWords = state.bannedWords.filter((item) => item.id !== Number(word[1]));
    return { status: 204 };
  }
  if (key === 'GET /api/admin/comment-settings/blocks') {
    need(COMMENT_SETTINGS_MENU, 'VIEW');
    return {
      status: 200,
      body: state.blocks.filter((block) => Date.parse(block.until) > Date.now()),
    };
  }
  const block = /^\/api\/admin\/comment-settings\/blocks\/(\d+)$/.exec(path);
  if (block !== null && method === 'DELETE') {
    need(COMMENT_SETTINGS_MENU, 'UPDATE');
    state.blocks = state.blocks.filter((item) => item.id !== Number(block[1]));
    return { status: 204 };
  }
  return null;
}

/** 점검 알림: 승인을 기다리는 댓글 (`CommentReviewAlertType.PENDING`) */
export function commentPendingCount(state: CommentState): number {
  return state.comments.filter((comment) => comment.status === 'PENDING').length;
}
