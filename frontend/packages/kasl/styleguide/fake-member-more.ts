import {
  Problem,
  type Reply,
  conflict,
  fieldError,
  forbidden,
  notFound,
  paged,
} from './fake-http.ts';
import type { ImageDescription } from './fake-content.ts';
import type { FakeMember, MemberHost, MemberRequest, MemberState } from './fake-member.ts';
import type { components } from '../src/member/generated/schema.ts';

/** 응답의 모양은 백엔드 명세에서 만든 타입으로 검사한다: 가짜가 실제와 벌어지면 컴파일되지 않는다 */
type Api = components['schemas'];

/*
 * 회원 모듈의 가짜 백엔드 가운데 선택 패스키, 소셜 로그인, 본인인증, 회원 업로드와
 * 데모 사이트의 회원 글 견본(`/api/member/member-posts`). 패스키 서명은 검증하지 않는다(challenge와 종류, 등록된 키인지만 본다).
 * 소셜 제공자는 가짜 하나(`fake`)이고, 인가 화면(`/__fake/social/authorize`)은 곧바로 돌려보낸다.
 */

/** 가짜 소셜 제공자와 본인인증 업체의 이름 */
export const FAKE_SOCIAL = 'fake';
export const FAKE_IDENTITY = 'fake-identity';
const PASSKEY_MAX = 5;
const IDENTITY_REQUEST_MS = 10 * 60_000;
const MB = 1024 * 1024;

export interface FakeMemberPost {
  id: number;
  title: string;
  /** 정화한 저장본 HTML */
  body: string;
  /** 글쓴 회원. 탈퇴했으면 null */
  authorId: number | null;
  /** 신고에 따른 조치 */
  measure: 'BLOCKED' | 'REMOVED' | null;
  /** 본문에 든 이미지의 설명 */
  images: ImageDescription[];
  createdAt: number;
  /** 글쓴이가 마지막으로 고친 때. 고친 적이 없으면 없다 */
  editedAt?: number;
  /** 개인정보 노출로 가린 글. 글쓴이의 "내가 쓴 글"과 상세에만 보인다 */
  exposureHidden?: boolean;
  /** 고친 횟수. 화면이 읽은 값과 다르면 저장을 거부한다. 고친 적이 없으면 없다 */
  version?: number;
}

export interface MorePatch {
  /** 소셜 로그인을 쓰는 사이트로 둔다(제공자 `fake`) */
  memberSocial?: boolean;
  /** 견본 회원이 소셜 계정을 연결해 둔 상황 */
  memberSocialLinked?: boolean;
  /** 본인인증을 쓰는 사이트로 둔다(업체 `fake-identity`) */
  memberIdentity?: boolean;
  /** 회원 업로드를 켠다. `full`이면 총 용량을 거의 다 쓴 상황 */
  memberUpload?: boolean | 'full';
  /** 견본 회원이 등록해 둔 패스키(가상 인증기에 미리 넣은 키의 id) */
  memberPasskey?: string;
  /** 견본 회원의 1번 글을 관리자가 개인정보 노출로 가린 상황. 번호를 주면 그 글(다른 회원의 글도)을 가린다 */
  memberPostHidden?: boolean | number;
  /** 이 번호의 글을 신고로 임시조치한 상황 */
  memberPostBlocked?: number;
  /** 회원 글을 이만큼 더 만든다(쪽 나눔) */
  extraMemberPosts?: number;
  /** 견본 회원이 쓴 회원 글을 이만큼 더 만든다(정지된 회원의 화면의 쪽 나눔) */
  memberOwnPosts?: number;
}

export function createPosts(now: number): FakeMemberPost[] {
  const hour = 3_600_000;
  const post = (
    id: number,
    title: string,
    authorId: number | null,
    measure: FakeMemberPost['measure'] = null,
  ): FakeMemberPost => ({
    id,
    title,
    body: `<p>${title}의 내용입니다.</p><p>둘째 줄입니다.</p>`,
    authorId,
    measure,
    images: [],
    createdAt: now - (10 - id) * 26 * hour,
  });
  return [
    post(1, '첫 모임 후기', 1),
    post(2, '봄 나들이 사진', 5),
    post(3, '가려진 글', 5, 'BLOCKED'),
    post(4, '임시조치된 글', 3, 'BLOCKED'),
    post(5, '모임 장소 안내', 5),
    post(6, '지워진 글', 3, 'REMOVED'),
    post(7, '탈퇴한 회원이 남긴 글', null),
  ];
}

export function applyMorePatch(state: MemberState, patch: MorePatch): void {
  const [sample] = state.members;
  if (patch.memberSocial !== undefined)
    state.socialProviders = patch.memberSocial ? [FAKE_SOCIAL] : [];
  if (patch.memberIdentity !== undefined) {
    state.identityProviders = patch.memberIdentity ? [FAKE_IDENTITY] : [];
  }
  if (patch.memberSocialLinked === true && sample !== undefined) {
    sample.social = [{ provider: FAKE_SOCIAL, linkedAt: Date.now() - 86_400_000 }];
  }
  if (patch.memberUpload !== undefined) {
    state.upload =
      patch.memberUpload === false ? null : { quotaBytes: 500 * MB, maxFileBytes: 10 * MB };
    if (patch.memberUpload === 'full' && sample !== undefined) {
      sample.uploads.set('seed-full', {
        sizeBytes: 500 * MB - 100,
        url: '/sample-480.svg',
        width: 480,
        height: 320,
        alt: '',
      });
    }
  }
  if (patch.memberPasskey !== undefined && sample !== undefined) {
    sample.passkeys = [
      {
        id: state.nextPasskeyId,
        name: '내 노트북',
        credentialId: patch.memberPasskey,
        createdAt: Date.now() - 86_400_000,
        lastUsedAt: null,
      },
    ];
    state.nextPasskeyId += 1;
  }
  if (patch.memberPostHidden !== undefined) {
    const id = typeof patch.memberPostHidden === 'number' ? patch.memberPostHidden : 1;
    const hidden = state.posts.find((post) => post.id === id);
    if (hidden !== undefined) hidden.exposureHidden = patch.memberPostHidden !== false;
  }
  const blocked = state.posts.find((post) => post.id === patch.memberPostBlocked);
  if (blocked !== undefined) blocked.measure = 'BLOCKED';
  addPosts(state, 5, patch.extraMemberPosts ?? 0);
  addPosts(state, 1, patch.memberOwnPosts ?? 0);
}

function addPosts(state: MemberState, authorId: number, count: number): void {
  for (let index = 0; index < count; index += 1) {
    state.posts.push({
      id: state.nextPostId,
      title: `글 ${state.nextPostId} (테스트)`,
      body: '<p>글의 내용입니다 (테스트).</p>',
      authorId,
      measure: null,
      images: [],
      createdAt: Date.now() - (index + 1) * 60_000,
    });
    state.nextPostId += 1;
  }
}

function iso(at: number): string;
function iso(at: number | null): string | null;
function iso(at: number | null): string | null {
  return at === null ? null : new Date(at).toISOString();
}
const text = (value: unknown) => (typeof value === 'string' ? value : '');

/** 패스키 응답(JSON)의 clientDataJSON에서 종류와 challenge를 읽는다 */
function clientData(credential: unknown): { type: string; challenge: string; id: string } | null {
  if (typeof credential !== 'object' || credential === null) return null;
  const { id, response } = credential as { id?: unknown; response?: { clientDataJSON?: unknown } };
  if (typeof id !== 'string' || typeof response?.clientDataJSON !== 'string') return null;
  try {
    const data = JSON.parse(Buffer.from(response.clientDataJSON, 'base64url').toString('utf8')) as {
      type?: unknown;
      challenge?: unknown;
    };
    if (typeof data.type !== 'string' || typeof data.challenge !== 'string') return null;
    return { type: data.type, challenge: data.challenge, id };
  } catch {
    return null;
  }
}

/** challenge를 꺼내며 지운다. 종류와 값이 맞으면 credential id를 돌려준다 */
export function takeChallenge(
  state: MemberState,
  credential: unknown,
  type: string,
): string | null {
  const expected = state.passkeyChallenge;
  state.passkeyChallenge = null;
  const data = clientData(credential);
  if (data === null || expected === null || data.type !== type || data.challenge !== expected) {
    return null;
  }
  return data.id;
}

function socialStart(
  state: MemberState,
  host: MemberHost,
  provider: string,
  purpose: 'login' | 'link',
): Reply {
  if (!state.socialProviders.includes(provider)) throw notFound();
  const value = host.token();
  state.socialPending = { provider, state: value, purpose };
  const query = new URLSearchParams({ provider, state: value });
  return {
    status: 200,
    body: {
      authorizationUrl: `${host.origin}/__fake/social/authorize?${query.toString()}`,
    } satisfies Api['MemberSocialStart'],
  };
}

/** state를 대조하고(한 번만 쓴다) 제공자가 알려 준 식별자를 돌려준다 */
function socialExchange(
  state: MemberState,
  provider: string,
  purpose: 'login' | 'link',
  body: Record<string, unknown>,
): string {
  const pending = state.socialPending;
  state.socialPending = null;
  if (
    pending === null ||
    pending.provider !== provider ||
    pending.purpose !== purpose ||
    pending.state !== text(body['state'])
  ) {
    throw fieldError('state', '요청을 확인하지 못했습니다. 처음부터 다시 시도해 주세요.');
  }
  const code = text(body['code']);
  if (code === '' || code === 'denied') {
    throw fieldError('code', '소셜 계정을 확인하지 못했습니다. 다시 시도해 주세요.');
  }
  return code;
}

/** 가짜 제공자의 인가 화면: 곧바로 사이트의 돌아오는 주소로 보낸다 */
export function fakeSocialAuthorize(url: URL): Reply {
  const provider = url.searchParams.get('provider') ?? FAKE_SOCIAL;
  const query = new URLSearchParams({
    code: url.searchParams.get('deny') === '1' ? 'denied' : 'fake-social-user',
    state: url.searchParams.get('state') ?? '',
  });
  return {
    status: 302,
    headers: { Location: `/member/social/callback/${provider}?${query.toString()}` },
  };
}

interface AuthContext {
  me: FakeMember | null;
  signIn: (member: FakeMember) => Reply;
  loginFailed: () => Problem;
}

/** `/api/member/auth/**` 가운데 패스키 로그인과 소셜 로그인. 맡지 않는 주소면 null */
export function routeMemberAuthMore(
  state: MemberState,
  host: MemberHost,
  request: MemberRequest,
  context: AuthContext,
): Reply | null {
  const { method, path, body } = request;
  const key = `${method} ${path}`;
  if (key === 'POST /api/member/auth/passkey/options') {
    state.passkeyChallenge = host.token();
    return {
      status: 200,
      body: {
        publicKey: {
          challenge: state.passkeyChallenge,
          timeout: 300_000,
          rpId: host.rpId,
          // 이메일 없이 시작한다: 인증기가 이 사이트의 패스키를 고르게 한다
          allowCredentials: [],
          userVerification: 'required',
        },
      } satisfies Api['MemberPasskeyOptions'],
    };
  }
  if (key === 'POST /api/member/auth/passkey/verify') {
    const credentialId = takeChallenge(state, body['credential'], 'webauthn.get');
    const member = state.members.find((item) =>
      item.passkeys.some((passkey) => passkey.credentialId === credentialId),
    );
    if (credentialId === null) throw context.loginFailed();
    // 등록되지 않은 패스키에만 표시를 붙인다
    if (member === undefined) {
      const failed = context.loginFailed();
      throw new Problem(failed.status, failed.code, failed.detail, { unknownCredential: true });
    }
    if (member.status !== 'ACTIVE') {
      throw notActive(state, member);
    }
    for (const passkey of member.passkeys) {
      if (passkey.credentialId === credentialId) passkey.lastUsedAt = Date.now();
    }
    return context.signIn(member);
  }
  if (key === 'POST /api/member/auth/two-step/passkey/options') {
    const waiting = requireTwoStep(state);
    if (waiting.passkeys.length === 0) throw notFound();
    state.passkeyChallenge = host.token();
    return {
      status: 200,
      body: {
        publicKey: {
          challenge: state.passkeyChallenge,
          timeout: 300_000,
          rpId: host.rpId,
          // 이 회원의 패스키만 쓸 수 있다
          allowCredentials: waiting.passkeys.map(({ credentialId }) => ({
            type: 'public-key',
            id: credentialId,
          })),
          userVerification: 'required',
        },
      } satisfies Api['MemberPasskeyOptions'],
    };
  }
  if (key === 'POST /api/member/auth/two-step/passkey/verify') {
    const waiting = requireTwoStep(state);
    const credentialId = takeChallenge(state, body['credential'], 'webauthn.get');
    if (!waiting.passkeys.some((passkey) => passkey.credentialId === credentialId)) {
      throw context.loginFailed();
    }
    state.twoStep = null;
    if (waiting.status !== 'ACTIVE') throw notActive(state, waiting);
    return context.signIn(waiting);
  }
  if (key === 'GET /api/member/auth/social/providers') {
    return { status: 200, body: state.socialProviders };
  }
  const social = /^\/api\/member\/auth\/social\/([^/]+)\/(start|callback)$/.exec(path);
  if (social !== null && method === 'POST') {
    const provider = decodeURIComponent(social[1] ?? '');
    if (social[2] === 'start') return socialStart(state, host, provider, 'login');
    if (!state.socialProviders.includes(provider)) throw notFound();
    socialExchange(state, provider, 'login', body);
    const member = state.members.find((item) =>
      item.social.some((link) => link.provider === provider),
    );
    // 연결된 회원이 없으면 계정을 만들지 않는다
    if (member === undefined) {
      throw new Problem(404, 'social-not-linked', '이 소셜 계정에 연결된 회원이 없습니다.');
    }
    state.twoStep = null;
    if (needsTwoStep(member)) throw twoStepRequired(state, member, 'social');
    if (member.status !== 'ACTIVE') throw notActive(state, member);
    return context.signIn(member);
  }
  return null;
}

/** 이메일을 가린다(예: `me***@example.com`). 실제 서버와 같이 @ 앞이 세 글자 이하면 한 글자만 보인다 */
export function maskEmail(email: string): string {
  const [local = '', domain = ''] = email.split('@');
  return `${local.slice(0, local.length <= 3 ? 1 : 2)}***@${domain}`;
}

/** 비밀번호나 소셜 계정을 확인한 뒤 한 번 더 확인해야 하는 회원인지 */
export const needsTwoStep = (member: FakeMember): boolean =>
  (member.twoStepAt ?? null) !== null && member.identityCheck !== true;

export const twoStepMethods = (member: FakeMember): string[] =>
  member.passkeys.length > 0 ? ['passkey', 'email-code'] : ['email-code'];

/** 세션 대신 두 번째 확인을 기다리는 표를 두고 그렇다고 알린다 */
export function twoStepRequired(
  state: MemberState,
  member: FakeMember,
  firstStep: 'password' | 'social',
): Problem {
  state.twoStep = { memberId: member.id, firstStep };
  state.codes.delete('LOGIN');
  return new Problem(
    403,
    'two-step-required',
    '이 계정은 2단계 로그인을 사용 중입니다. 로그인 화면에서 한 번 더 확인하면 로그인됩니다.',
    { methods: twoStepMethods(member), expiresInSeconds: 6000 },
  );
}

/** 두 번째 확인을 기다리는 회원. 없으면 null */
export const twoStepMember = (state: MemberState): FakeMember | null =>
  state.members.find((member) => member.id === state.twoStep?.memberId) ?? null;

export function requireTwoStep(state: MemberState): FakeMember {
  const member = twoStepMember(state);
  if (member === null) {
    throw new Problem(
      401,
      'two-step-expired',
      '확인할 수 있는 시간이 지났거나 그사이 계정의 로그인 정보가 변경되었습니다. 처음부터 다시 로그인해 주세요.',
    );
  }
  return member;
}

/**
 * 로그인 수단은 맞았지만 활동 상태가 아닌 회원. 정지된 회원이면 자기 글 삭제와 탈퇴만 할 수 있는 표를 이 브라우저에 두고,
 * 복원 뒤 본인 확인이 필요한 정지면 두지 않고 그렇다고 알린다
 */
export function notActive(state: MemberState, member: FakeMember): Problem {
  const suspended = member.status === 'SUSPENDED';
  const identityCheck = suspended && member.identityCheck === true;
  state.suspendedFor = suspended && !identityCheck ? member.id : null;
  return new Problem(403, 'member-not-active', '지금은 로그인할 수 없는 계정입니다.', {
    memberStatus: member.status,
    ...(identityCheck ? { identityCheck: true } : {}),
    ...(suspended && !identityCheck ? { selfServiceAvailable: true } : {}),
  });
}

/** 회원을 지운다. 글은 남기면 글쓴이만 비우고, 지우면 바로 뺀다 */
export function removeMember(state: MemberState, id: number, choice: 'KEEP' | 'DELETE'): void {
  state.members = state.members.filter((item) => item.id !== id);
  state.posts =
    choice === 'DELETE'
      ? state.posts.filter((post) => post.authorId !== id)
      : state.posts.map((post) => (post.authorId === id ? { ...post, authorId: null } : post));
}

const SUSPENDED_PAGE = 20;

/** 정지된 회원의 세 주소: 자기 글 목록·삭제, 탈퇴. 표가 없으면 401 */
export function suspendedReply(
  state: MemberState,
  method: string,
  path: string,
  url: URL,
  body: Record<string, unknown>,
): Reply {
  const member = state.members.find((item) => item.id === state.suspendedFor);
  if (member?.status !== 'SUSPENDED') {
    state.suspendedFor = null;
    throw new Problem(401, 'suspended-login-again', '시간이 지났습니다. 다시 로그인해 주세요.');
  }
  const own = state.posts
    .filter((post) => post.authorId === member.id && post.measure !== 'REMOVED')
    .sort((a, b) => b.createdAt - a.createdAt || b.id - a.id);
  const rest = path.slice('/api/member/auth/suspended/'.length);
  if (method === 'GET' && rest === 'content') {
    const handler = url.searchParams.get('handler');
    if (handler !== null && handler !== 'member-post') throw notFound();
    const page = Math.max(1, Number(url.searchParams.get('page') ?? '1'));
    const items = own.slice((page - 1) * SUSPENDED_PAGE, page * SUSPENDED_PAGE);
    return {
      status: 200,
      body: {
        groups:
          items.length === 0 && handler === null
            ? []
            : [
                {
                  handler: 'member-post',
                  name: '동호회 게시글',
                  items: items.map((post) => ({
                    id: post.id,
                    summary: listTitle(post, member) ?? '',
                    writtenAt: iso(post.createdAt),
                  })),
                  page,
                  hasNext: own.length > page * SUSPENDED_PAGE,
                },
              ],
      } satisfies Api['MemberSuspendedContent'],
    };
  }
  // 선택과 관계없이 남는 것을 선언한 기능이 없는 사이트를 흉내 낸다
  if (method === 'GET' && rest === 'withdrawal-notices') return { status: 200, body: [] };
  const target = /^content\/member-post\/(\d+)$/.exec(rest);
  if (method === 'DELETE' && target !== null) {
    if (!own.some((post) => post.id === Number(target[1]))) throw notFound();
    state.posts = state.posts.filter((post) => post.id !== Number(target[1]));
    return { status: 204 };
  }
  if (method === 'POST' && rest === 'withdrawal') {
    const choice = body['contentChoice'];
    if (choice !== 'KEEP' && choice !== 'DELETE') {
      throw fieldError('contentChoice', '내가 쓴 글을 남길지 삭제할지 선택해 주세요.');
    }
    removeMember(state, member.id, choice);
    state.suspendedFor = null;
    return { status: 204 };
  }
  throw notFound();
}

/** 개인정보 노출로 가린 글을 글쓴이가 아닌 회원이 볼 때는 숨긴 사실만 준다 (`MemberPostService.placeOnly`) */
const placeOnly = (post: FakeMemberPost, me: FakeMember) =>
  post.exposureHidden === true && post.authorId !== me.id;

const listTitle = (post: FakeMemberPost, me: FakeMember) =>
  post.measure === null || (post.measure === 'BLOCKED' && post.authorId === me.id)
    ? post.title
    : null;

function postItem(state: MemberState, post: FakeMemberPost, me: FakeMember) {
  if (placeOnly(post, me)) {
    return {
      id: post.id,
      title: null,
      authorName: null,
      mine: false,
      measure: post.measure ?? 'HIDDEN',
      createdAt: iso(post.createdAt),
      editedAt: null,
      exposureHidden: false,
      exposureEdited: false,
    };
  }
  const author = state.members.find((member) => member.id === post.authorId);
  return {
    id: post.id,
    // 조치한 글은 자리만 남기고 내용을 내보내지 않는다. 가린 글의 제목은 글쓴이에게만 준다
    title: listTitle(post, me),
    authorName: author?.nickname ?? null,
    mine: post.authorId === me.id,
    measure: post.measure,
    createdAt: iso(post.createdAt),
    editedAt: post.editedAt === undefined ? null : iso(post.editedAt),
    exposureHidden: post.exposureHidden === true,
    exposureEdited: false,
  };
}

function postDetail(state: MemberState, host: MemberHost, post: FakeMemberPost, me: FakeMember) {
  return {
    ...postItem(state, post, me),
    // 버전은 고칠 글쓴이에게만 준다
    version: post.authorId === me.id ? (post.version ?? 0) : null,
    renderedHtml:
      post.measure === null && !placeOnly(post, me)
        ? host.renderBody(post.body, post.images)
        : null,
    blockBasis: null,
    // 수정 화면의 편집기에 넣을 본문: 글쓴이에게만 준다
    editBody:
      post.measure === null && post.authorId === me.id
        ? { html: post.body, images: post.images }
        : null,
    exposureHidden:
      post.exposureHidden === true && !placeOnly(post, me)
        ? {
            found: [
              { field: 'body', kind: 'RESIDENT_NUMBER', grade: 'CERTAIN', count: 1, list: false },
            ],
            authorEditedAt: null,
          }
        : null,
  };
}

/** 개인정보 노출 검사가 보는 글: 본문의 글자와 이미지 설명 (`MemberBodies.exposureText`) */
function exposureText(saved: { html: string; images: ImageDescription[] }): string {
  return [
    saved.html.replace(/<[^>]+>/g, ' '),
    ...saved.images.flatMap((image) => [image.alt, image.longDescription]),
  ].join(' ');
}

/** 회원 세션이 있어야 하는 것: 패스키·본인인증·소셜 연결(`/api/member/me/**`), 업로드, 회원 글 견본. 맡지 않는 주소면 null */
export function routeMemberMore(
  state: MemberState,
  host: MemberHost,
  request: MemberRequest,
  me: FakeMember,
  checkPassword: (field: string) => void,
  confirmIdentity: (action: 'PASSKEY_REGISTER') => void,
): Reply | null {
  const { method, path, body, url } = request;
  const key = `${method} ${path}`;
  const now = Date.now();

  const passkeys = (): Api['MemberPasskeyView'][] =>
    me.passkeys.map((passkey) => ({
      id: passkey.id,
      name: passkey.name,
      createdAt: iso(passkey.createdAt),
      lastUsedAt: iso(passkey.lastUsedAt),
      synced: false,
    }));
  if (key === 'GET /api/member/me/passkeys') return { status: 200, body: passkeys() };
  if (key === 'POST /api/member/me/two-step/passkey/options') {
    checkPassword('currentPassword');
    if (me.passkeys.length === 0 || body['action'] === 'TWO_STEP_ENABLE') throw notFound();
    state.passkeyChallenge = host.token();
    return {
      status: 200,
      body: {
        publicKey: {
          challenge: state.passkeyChallenge,
          timeout: 300_000,
          rpId: host.rpId,
          allowCredentials: me.passkeys.map(({ credentialId }) => ({
            type: 'public-key',
            id: credentialId,
          })),
          userVerification: 'required',
        },
      } satisfies Api['MemberPasskeyOptions'],
    };
  }
  if (key === 'POST /api/member/me/passkeys/options') {
    if (me.passkeys.length >= PASSKEY_MAX) {
      throw conflict(`패스키는 ${PASSKEY_MAX}개까지 등록할 수 있습니다.`);
    }
    confirmIdentity('PASSKEY_REGISTER');
    state.passkeyChallenge = host.token();
    return {
      status: 200,
      body: {
        publicKey: {
          rp: { id: host.rpId, name: host.rpId },
          user: {
            id: Buffer.from(`kasl-fake-member-${me.id}`).toString('base64url'),
            name: me.email,
            displayName: me.nickname,
          },
          challenge: state.passkeyChallenge,
          pubKeyCredParams: [
            { type: 'public-key', alg: -7 },
            { type: 'public-key', alg: -257 },
          ],
          timeout: 300_000,
          excludeCredentials: me.passkeys.map((passkey) => ({
            type: 'public-key',
            id: passkey.credentialId,
          })),
          authenticatorSelection: {
            residentKey: 'required',
            requireResidentKey: true,
            userVerification: 'required',
          },
          attestation: 'none',
        },
      } satisfies Api['MemberPasskeyOptions'],
    };
  }
  if (key === 'POST /api/member/me/passkeys') {
    const credentialId = takeChallenge(state, body['credential'], 'webauthn.create');
    if (credentialId === null) {
      throw fieldError('credential', '패스키를 확인하지 못했습니다. 처음부터 다시 시도해 주세요.');
    }
    const name = text(body['name']).trim();
    me.passkeys.push({
      id: state.nextPasskeyId,
      name: name === '' ? `패스키 ${me.passkeys.length + 1}` : name.slice(0, 50),
      credentialId,
      createdAt: now,
      lastUsedAt: null,
    });
    state.nextPasskeyId += 1;
    return { status: 201, body: passkeys() };
  }
  const passkey = /^\/api\/member\/me\/passkeys\/(\d+)$/.exec(path);
  if (passkey !== null && method === 'DELETE') {
    const before = me.passkeys.length;
    me.passkeys = me.passkeys.filter((item) => item.id !== Number(passkey[1]));
    if (me.passkeys.length === before) throw notFound();
    return { status: 204 };
  }

  const identity = (): Api['MemberIdentityState'] => ({
    providers: state.identityProviders,
    identity:
      me.identity === null
        ? null
        : {
            provider: me.identity.provider,
            verifiedAt: iso(me.identity.verifiedAt),
            adult: true,
            adultVerifiedOn: new Date(me.identity.verifiedAt).toISOString().slice(0, 10),
            name: me.identity.name,
          },
  });
  if (key === 'GET /api/member/me/identity') return { status: 200, body: identity() };
  if (key === 'POST /api/member/me/identity/start') {
    const provider = text(body['provider']);
    if (!state.identityProviders.includes(provider)) throw notFound();
    const expiresAt = now + IDENTITY_REQUEST_MS;
    state.identityRequest = { provider, memberId: me.id, requestId: host.token(), expiresAt };
    return {
      status: 200,
      body: {
        provider,
        requestId: state.identityRequest.requestId,
        expiresAt: iso(expiresAt),
        parameters: { requestId: state.identityRequest.requestId },
      } satisfies Api['MemberIdentityStart'],
    };
  }
  if (key === 'POST /api/member/me/identity') {
    if (!state.identityProviders.includes(text(body['provider']))) throw notFound();
    // 결과는 이 회원이 시작한 요청에 묶인다. 꺼내는 순간 지운다: 검증에 실패해도 다시 쓸 수 없다
    const started = state.identityRequest;
    state.identityRequest = null;
    if (
      started === null ||
      started.memberId !== me.id ||
      started.provider !== text(body['provider']) ||
      started.expiresAt < now
    ) {
      throw fieldError('request', '본인인증을 처음부터 다시 시작해 주세요.');
    }
    const response = body['response'];
    const result =
      typeof response === 'object' && response !== null
        ? text((response as Record<string, unknown>)['result'])
        : '';
    // 업체가 돌려준 값은 서버가 검증한다. 가짜 업체는 `result`가 `ok:<사람>`이면 통과다
    if (!result.startsWith('ok:')) {
      throw fieldError('response', '본인인증 결과를 확인하지 못했습니다. 다시 인증해 주세요.');
    }
    const di = result.slice(3);
    if (state.members.some((member) => member !== me && member.identity?.di === di)) {
      throw new Problem(
        409,
        'identity-duplicate',
        '같은 사람이 다른 계정으로 이미 본인인증했습니다.',
      );
    }
    me.identity = { provider: text(body['provider']), verifiedAt: now, name: null, di };
    return { status: 200, body: identity() };
  }

  const socialState = (): Api['MemberSocialState'] => ({
    providers: state.socialProviders,
    links: me.social.map((link) => ({ provider: link.provider, linkedAt: iso(link.linkedAt) })),
  });
  if (key === 'GET /api/member/me/social') return { status: 200, body: socialState() };
  const social = /^\/api\/member\/me\/social\/([^/]+)(\/start|\/callback)?$/.exec(path);
  if (social !== null) {
    const provider = decodeURIComponent(social[1] ?? '');
    if (method === 'POST' && social[2] === '/start') {
      // 연결의 시작은 지금 비밀번호를 다시 받는다
      checkPassword('currentPassword');
      return socialStart(state, host, provider, 'link');
    }
    if (method === 'POST' && social[2] === '/callback') {
      if (!state.socialProviders.includes(provider)) throw notFound();
      socialExchange(state, provider, 'link', body);
      if (
        state.members.some((member) => member.social.some((link) => link.provider === provider))
      ) {
        throw new Problem(409, 'social-already-linked', '이미 다른 회원에 연결된 소셜 계정입니다.');
      }
      me.social.push({ provider, linkedAt: now });
      return { status: 200, body: socialState() };
    }
    if (method === 'DELETE' && social[2] === undefined) {
      me.social = me.social.filter((link) => link.provider !== provider);
      return { status: 204 };
    }
  }

  const used = () => [...me.uploads.values()].reduce((sum, upload) => sum + upload.sizeBytes, 0);
  if (key === 'GET /api/member/uploads/usage') {
    return {
      status: 200,
      body: {
        enabled: state.upload !== null,
        usedBytes: used(),
        quotaBytes: state.upload?.quotaBytes ?? 0,
        maxFileBytes: state.upload?.maxFileBytes ?? 0,
        slots: state.upload === null ? [] : ['content'],
        imageSlots:
          state.upload === null
            ? []
            : [
                {
                  name: 'content',
                  displayWidth: 760,
                  storeWidth: 1520,
                  maxHeight: null,
                  aspect: null,
                },
              ],
        // 문서 업로드를 켜지 않은 사이트
        documents: null,
      } satisfies Api['MemberUploadUsage'],
    };
  }
  if (key === 'GET /api/member/editor') {
    return {
      status: 200,
      body: {
        imagesEnabled: state.upload !== null,
        maxImageBytes: state.upload?.maxFileBytes ?? 0,
        maxImages: 20,
        maxVideos: 10,
        videoProviders: host.videoProviders,
      } satisfies Api['MemberEditorSettings'],
    };
  }
  const source = /^\/api\/member\/uploads\/images\/([\w-]+)\/source$/.exec(path);
  if (source !== null && method === 'GET') {
    // 자기가 올린 이미지만 준다. 남의 이미지와 없는 이미지는 똑같이 404다
    const upload = me.uploads.get(source[1] ?? '');
    if (upload === undefined) throw notFound();
    return {
      status: 200,
      body: {
        url: upload.url,
        expiresAt: iso(now + 600_000),
        name: host.fileName(source[1] ?? ''),
        width: upload.width,
        height: upload.height,
        sizeBytes: upload.sizeBytes,
      } satisfies Api['MemberImageSource'],
    };
  }
  if (key === 'POST /api/member/uploads/images') {
    // 업로드를 켜지 않은 사이트에는 이 주소가 없다
    if (state.upload === null) throw notFound();
    if (request.form?.fields.get('slot') !== 'content') {
      throw fieldError('slot', '회원이 올릴 수 없는 자리입니다.');
    }
    const size = request.form.files.get('file')?.data.length ?? 0;
    if (used() + size > state.upload.quotaBytes) {
      throw new Problem(413, 'upload-quota-exceeded', '업로드할 수 있는 총 용량을 넘었습니다.', {
        usedBytes: used(),
        quotaBytes: state.upload.quotaBytes,
      });
    }
    const stored = host.uploadImage(request.form);
    const fileId = text(stored['fileId']);
    me.uploads.set(fileId, {
      sizeBytes: Number(stored['sizeBytes']),
      url: text(stored['previewUrl']),
      width: Number(stored['width']),
      height: Number(stored['height']),
      alt: (request.form.fields.get('defaultAlt') ?? '').trim(),
    });
    const { small: _small, ...image } = stored;
    return {
      status: 201,
      // 올린 이미지의 값은 코어 가짜(`uploadImage`)가 만든 것이라 모양을 여기서 검사하지 못한다
      body: { ...image, usedBytes: used(), quotaBytes: state.upload.quotaBytes },
    };
  }

  // 데모 사이트의 회원 글 견본 (`MemberPostController`)
  const base = '/api/member/member-posts';
  if (path === base && method === 'GET') {
    const items = state.posts
      .sort((a, b) => b.createdAt - a.createdAt)
      .map((post) => postItem(state, post, me));
    return { status: 200, body: paged(items, url) };
  }
  if (path === `${base}/mine` && method === 'GET') {
    const items = state.posts
      .filter((post) => post.authorId === me.id)
      .sort((a, b) => b.createdAt - a.createdAt)
      .map((post) => postItem(state, post, me));
    return { status: 200, body: paged(items, url) };
  }
  // 새 글 알림 설정 (`MemberPostNotices`)
  if (path === `${base}/notice` && (method === 'GET' || method === 'PUT')) {
    if (method === 'PUT') me.postNotice = body['notice'] === true;
    return { status: 200, body: { notice: me.postNotice ?? false } };
  }
  const own = /^\/api\/member\/member-posts\/mine\/(\d+)$/.exec(path);
  if (own !== null && method === 'GET') {
    const post = state.posts.find((item) => item.id === Number(own[1]) && item.authorId === me.id);
    if (post === undefined) throw notFound();
    return { status: 200, body: postDetail(state, host, post, me) };
  }
  if (path === base && method === 'POST') {
    const title = text(body['title']).trim();
    if (title === '') throw fieldError('title', '제목을 입력해 주세요.');
    if (title.length > 100) throw fieldError('title', '제목은 100자까지 입력할 수 있습니다.');
    // 새로 넣는 이미지는 이 회원이 올린 파일이어야 한다 (`MemberBodies.save`)
    const saved = host.saveBody(body, [], (id) => me.uploads.has(id));
    // 공개되는 글이라 저장할 때 개인정보 노출을 검사한다 (`MemberPostService.create`)
    const exposed = host.checkExposure('member-post', { title, body: exposureText(saved) });
    const post: FakeMemberPost = {
      id: state.nextPostId,
      title,
      body: saved.html,
      authorId: me.id,
      measure: null,
      images: saved.images,
      createdAt: now,
    };
    state.nextPostId += 1;
    state.posts.push(post);
    exposed?.(post.id, title);
    return { status: 201, body: postDetail(state, host, post, me) };
  }
  const match = /^\/api\/member\/member-posts\/(\d+)$/.exec(path);
  if (match !== null) {
    const post = state.posts.find((item) => item.id === Number(match[1]));
    if (post === undefined) throw notFound();
    if (method === 'GET') return { status: 200, body: postDetail(state, host, post, me) };
    if (method === 'PUT') {
      if (post.authorId !== me.id) throw forbidden('내가 쓴 글만 고칠 수 있습니다.');
      // 신고로 조치한 글은 까닭마다의 문구로 고치지 않는다 (`MemberPostService.update`)
      if (post.measure !== null) {
        throw new Problem(
          409,
          'member-post-locked',
          post.measure === 'REMOVED'
            ? '신고에 따라 삭제된 글이라 수정할 수 없습니다.'
            : '신고에 따라 임시조치된 글이라 지금은 수정할 수 없습니다.',
        );
      }
      if (body['version'] !== (post.version ?? 0)) {
        throw new Problem(409, 'conflict', '다른 곳에서 먼저 수정했습니다.');
      }
      const title = text(body['title']).trim();
      if (title === '') throw fieldError('title', '제목을 입력해 주세요.');
      if (title.length > 100) throw fieldError('title', '제목은 100자까지 입력할 수 있습니다.');
      const saved = host.saveBody(body, post.images, (id) => me.uploads.has(id));
      // 고친 글도 저장할 때 개인정보 노출을 검사한다
      const exposed = host.checkExposure('member-post', { title, body: exposureText(saved) });
      post.images = saved.images;
      post.title = title;
      post.body = saved.html;
      post.editedAt = now;
      post.version = (post.version ?? 0) + 1;
      exposed?.(post.id, title);
      return { status: 200, body: postDetail(state, host, post, me) };
    }
    if (method === 'DELETE') {
      if (post.authorId !== me.id) throw forbidden('내가 쓴 글만 지울 수 있습니다.');
      state.posts = state.posts.filter((item) => item !== post);
      return { status: 204 };
    }
  }
  return null;
}
