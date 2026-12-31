import { maskEmail } from './fake-member-more.ts';
import {
  Problem,
  type Reply,
  STALE_VERSION,
  conflict,
  fieldError,
  forbidden,
  notFound,
  paged,
} from './fake-http.ts';
import { refuseIdNumber } from './fake-id-number.ts';
import {
  type FakeMember,
  type FakeReport,
  type MemberState,
  FAKE_ILLEGAL_KINDS,
  illegalReport,
  iso,
  memberConsents,
  memberExtensions,
} from './fake-member.ts';
import type { components as ModerationComponents } from '../src/moderation/generated/schema.ts';
import type { components } from '../src/member/generated/schema.ts';

/** 응답의 모양은 백엔드 명세에서 만든 타입으로 검사한다: 가짜가 실제와 벌어지면 컴파일되지 않는다 */
type Api = components['schemas'];
/** 신고의 모양은 신고 모듈(kasl-moderation)의 명세에 있다 */
type CoreApi = ModerationComponents['schemas'];

/*
 * 회원 모듈의 가짜 관리자 API: 회원 관리(`/api/admin/members`), 신고 처리(`/api/admin/reports`).
 * 응답의 모양(경로, 상태 코드, `code`, `errors[].field`)은 백엔드의 `MemberAdminController`와 신고 모듈의
 * `ReportController`에 맞췄다. 유출 사고의 회원 메일 경로(`/api/admin/privacy-incidents/{id}/member-notices`)는 사고에 통지를 함께
 * 적어야 해서 `fake-privacy-incidents.ts`가 흉내 낸다.
 * 흉내만 내는 것: 메일 발송(초대만 가짜 서버의 메일에 쌓는다), 감사 기록.
 */

export const MEMBERS_MENU = 'members';
export const REPORTS_MENU = 'reports';
const MEMBER_STATUSES = ['APPROVAL_PENDING', 'ACTIVE', 'SUSPENDED'];
const REPORT_STATUSES = ['OPEN', 'BLOCKED', 'REMOVED', 'DISMISSED', 'RESTORED'];
const MAX_MEASURE_DAYS = 30;
const DAY = 86_400_000;
const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export interface MemberAdminHost {
  superAdmin: boolean;
  can: (menu: string, action: string) => boolean;
  requireReauth: () => void;
  me: { id: number; displayName: string };
  origin: string;
  token: () => string;
  sendMail: (to: string, subject: string, lines: string[]) => void;
  /** 위원회에 심의를 요청할 수 있는 사이트인지(부가통신사업자) */
  reviewAllowed: boolean;
}

export interface MemberAdminRequest {
  method: string;
  path: string;
  url: URL;
  body: Record<string, unknown>;
}

const text = (value: unknown) => (typeof value === 'string' ? value.trim() : '');

function summary(member: FakeMember, now: number): Api['MemberSummary'] {
  return {
    id: member.id,
    maskedEmail: maskEmail(member.email),
    nickname: member.nickname,
    status: member.status,
    locked: member.lockedUntil !== null && member.lockedUntil > now,
    createdAt: iso(member.createdAt),
    lastLoginAt: iso(member.lastLoginAt),
    version: member.version,
  };
}

/** 정지하고 사유를 알린 뒤 의견을 받는 날수(서버의 `MemberTerminations`) */
const OPINION_DAYS = 30;

function opinionPassed(member: FakeMember, now: number): boolean {
  return member.suspendedAt !== null && now >= member.suspendedAt + OPINION_DAYS * 86_400_000;
}

function detail(state: MemberState, member: FakeMember, now: number): Api['MemberDetail'] {
  return {
    id: member.id,
    email: member.email,
    nickname: member.nickname,
    locale: member.locale,
    status: member.status,
    statusChangedAt: iso(member.statusChangedAt),
    lockedUntil:
      member.lockedUntil !== null && member.lockedUntil > now ? iso(member.lockedUntil) : null,
    emailVerifiedAt: iso(member.emailVerifiedAt),
    createdAt: iso(member.createdAt),
    lastLoginAt: iso(member.lastLoginAt),
    policyVersion: String(member.policyVersion),
    terms: {
      agreedVersion: member.termsVersion,
      agreedAt: iso(member.termsAgreedAt),
      agreementRequired: member.termsVersion < state.termsReconsentVersion,
      currentVersion: state.signupTerms?.version ?? null,
      previousAgreements: member.termsPrevious.map(({ version, agreedAt }) => ({
        version,
        agreedAt: iso(agreedAt),
      })),
    },
    dormantNoticeAt: null,
    twoStepEnabledAt: iso(member.twoStepAt ?? null),
    suspendedAt: iso(member.suspendedAt),
    identityCheck: member.identityCheck === true,
    termination: {
      periodDays: OPINION_DAYS,
      suspendedDays:
        member.suspendedAt === null ? null : Math.floor((now - member.suspendedAt) / 86_400_000),
      passed: opinionPassed(member, now),
    },
    purgeCheck: 'FREE',
    // 승인 대기 신청은 30일 뒤 자동 삭제, 보호자 동의 기한은 5일(서버 기본값)
    approvalExpiresAt:
      member.status === 'APPROVAL_PENDING' ? iso(member.statusChangedAt + 30 * 86_400_000) : null,
    guardianConsentAvailable: true,
    guardianDeadlineMinutes: 5 * 24 * 60,
    guardian:
      member.child !== null
        ? {
            stage: 'CONSENTED',
            requestedAt: iso(member.child.consentedAt),
            expiresAt: null,
            consentedAt: iso(member.child.consentedAt),
            provider: 'fake-identity',
            basis: member.child.basis,
            statementVersion: '1',
            turned14At: iso(member.child.turned14At),
          }
        : member.guardianDeadline !== null
          ? {
              stage: 'REQUIRED',
              requestedAt: iso(member.statusChangedAt),
              expiresAt: iso(member.guardianDeadline),
              consentedAt: null,
              provider: null,
              basis: null,
              statementVersion: null,
              turned14At: null,
            }
          : null,
    consents: memberConsents().map((consent) => {
      const agreedAt = member.consents.get(consent.item) ?? null;
      return {
        ...consent,
        agreed: agreedAt !== null,
        agreedAt: iso(agreedAt),
        agreedVersion: agreedAt === null ? null : consent.version,
        reconsentRequired: false,
      };
    }),
    extensions: Object.fromEntries(
      memberExtensions().map((extension) => [
        extension.key,
        member.extensions[extension.key] ?? null,
      ]),
    ),
    unreadableExtensions: [],
    version: member.version,
  };
}

/** 미리 볼 수 있는 신고된 글: 지우지 않은 회원 글 */
function previewPost(state: MemberState, report: FakeReport) {
  return state.posts.find((post) => post.id === report.targetId && post.measure !== 'REMOVED');
}

function reportView(state: MemberState, report: FakeReport, list = false): CoreApi['ReportView'] {
  // 불법촬영물 신고는 제목을 언제나, 막은 글은 기본 설정에서 숨긴다
  const hidden = illegalReport(report)
    ? ('ILLEGAL_FILMING' as const)
    : report.status === 'BLOCKED'
      ? ('BLOCKED' as const)
      : null;
  // 상세의 본문 미리보기: 제목을 숨긴 글은 접어 둔다. 목록에는 싣지 않는다(글마다 본문을 읽지 않게)
  const preview =
    list || previewPost(state, report) === undefined
      ? null
      : hidden === null
        ? ('SHOWN' as const)
        : ('FOLDED' as const);
  return {
    targetPreview: preview,
    ...report,
    autoBlockSkipped: report.autoBlockSkipped ?? null,
    targetTypeName: report.targetType === 'comment' ? '댓글' : '회원 글',
    targetTitle: hidden === null ? `견본 글 ${report.targetId}의 제목` : null,
    targetTitleHidden: hidden,
    measureUntil: iso(report.measureUntil),
    measureStartedAt: null,
    measureLimit: null,
    handledAt: iso(report.handledAt),
    createdAt: iso(report.createdAt),
    maxMeasureDays: MAX_MEASURE_DAYS,
    agencyName: null,
    agencyChannel: null,
    legalRequestId: null,
    blockedByOther: false,
    targetVisible: null,
    location: null,
    formalWithoutReview: false,
    reporterContact: report.formal,
    review: report.review ?? null,
    notice: null,
    // 견본의 글쓴이는 모두 이메일 주소가 있다: 가리면 알리고, 풀면 다시 알린다
    authorHideNotice: report.status === 'BLOCKED' || report.status === 'RESTORED' ? 'SENT' : null,
    authorReleaseNotice: report.status === 'RESTORED' ? 'SENT' : null,
    applicantNoticeRequired: false,
    applicantNotice: null,
    alertOnReceiptReason: null,
    objectionStatus: null,
    objection: null,
    confirmNotIllegal: null,
    deletion: null,
    investigatorReport: report.investigatorReport ?? null,
    history: report.history ?? [],
    illegalFilming: illegalReport(report),
    illegalMarkedAt: iso(report.illegalMarkedAt ?? null),
  };
}

/** 읽었던 버전이 지금과 같아야 한다 */
function requireVersion(body: Record<string, unknown>, current: number): void {
  if (typeof body['version'] !== 'number') throw fieldError('version', '필수 항목입니다.');
  if (body['version'] !== current) throw conflict(STALE_VERSION);
}

function removeMember(state: MemberState, member: FakeMember, deletePosts: boolean): void {
  state.members = state.members.filter((item) => item !== member);
  if (state.session?.memberId === member.id) state.session = null;
  state.posts = deletePosts
    ? state.posts.filter((post) => post.authorId !== member.id)
    : state.posts.map((post) => (post.authorId === member.id ? { ...post, authorId: null } : post));
}

function routeMembers(
  state: MemberState,
  host: MemberAdminHost,
  request: MemberAdminRequest,
): Reply | null {
  const { method, path, url, body } = request;
  const base = '/api/admin/members';
  const now = Date.now();
  const need = (action: string) => {
    if (!host.can(MEMBERS_MENU, action)) throw forbidden('이 작업을 할 권한이 없습니다.');
  };

  if (path === base && method === 'GET') {
    need('VIEW');
    const status = url.searchParams.get('status');
    const q = (url.searchParams.get('q') ?? '').trim().toLowerCase();
    const items = state.members
      .filter((member) => status === null || status === '' || member.status === status)
      // 검색어는 닉네임의 일부이거나 이메일 전체다
      .filter(
        (member) =>
          q === '' || member.nickname.toLowerCase().includes(q) || member.email.toLowerCase() === q,
      )
      .sort((a, b) => b.createdAt - a.createdAt)
      .map((member) => summary(member, now));
    return { status: 200, body: paged(items, url) };
  }
  if (path === `${base}/stats` && method === 'GET') {
    need('VIEW');
    return {
      status: 200,
      body: {
        total: state.members.length,
        byStatus: Object.fromEntries(
          MEMBER_STATUSES.map((status) => [
            status,
            state.members.filter((member) => member.status === status).length,
          ]),
        ),
        signupsLast30Days: state.members.filter((member) => member.createdAt > now - 30 * DAY)
          .length,
        pendingInvites: state.invites.filter((invite) => invite.expiresAt > now).length,
      } satisfies Api['MemberStats'],
    };
  }
  if (path === `${base}/invites` && method === 'GET') {
    need('VIEW');
    return {
      status: 200,
      body: state.invites
        .filter((invite) => invite.expiresAt > now)
        .map((invite) => ({
          id: invite.id,
          maskedEmail: maskEmail(invite.email),
          locale: invite.locale,
          createdAt: iso(invite.createdAt),
          expiresAt: iso(invite.expiresAt),
        })) satisfies Api['MemberInviteView'][],
    };
  }
  if (path === `${base}/mail-limits/reset` && method === 'POST') {
    need('UPDATE');
    host.requireReauth();
    const email = text(body['email']).trim();
    if (!EMAIL.test(email)) throw fieldError('email', '이메일 주소를 확인해 주세요.');
    if (text(body['reason']).trim() === '') throw fieldError('reason', '사유를 입력해 주세요.');
    // 가짜는 주소마다의 메일 한도를 세지 않는다: 받은 것만 확인한다
    return { status: 204 };
  }
  if (path === `${base}/invites` && method === 'POST') {
    need('UPDATE');
    host.requireReauth();
    const email = text(body['email']);
    if (!EMAIL.test(email)) throw fieldError('email', '이메일 주소를 확인해 주세요.');
    if (state.signupMode !== 'INVITE') {
      throw conflict('이 사이트의 가입 방식이 "초대"가 아니라서 초대를 보낼 수 없습니다.');
    }
    const token = host.token();
    const expiresAt = now + 7 * DAY;
    state.tokens.set(token, { kind: 'invite', memberId: null, email, expiresAt });
    state.invites.push({
      id: state.nextInviteId,
      email,
      locale: text(body['locale']) || 'ko',
      createdAt: now,
      expiresAt,
      token,
    });
    state.nextInviteId += 1;
    host.sendMail(email, '[데모문화재단] 회원 초대', [
      '아래 링크에서 가입해 주세요.',
      `${host.origin}/member/invite#${token}`,
    ]);
    return { status: 204 };
  }
  const invite = /^\/api\/admin\/members\/invites\/(\d+)$/.exec(path);
  if (invite !== null && method === 'DELETE') {
    need('UPDATE');
    host.requireReauth();
    const found = state.invites.find((item) => item.id === Number(invite[1]));
    if (found === undefined) throw notFound();
    state.tokens.delete(found.token);
    state.invites = state.invites.filter((item) => item !== found);
    return { status: 204 };
  }

  // 회원에게 보내는 이용·제공 내역 통지. 서버처럼 입력한 내용으로 이메일을 만들고, 확인한 것과 다르면 막는다
  const usageMail = /^\/api\/admin\/usage-notices\/member-mail(\/preview-mail|\/test-send)?$/.exec(
    path,
  );
  if (usageMail !== null) {
    if (!host.superAdmin) throw forbidden('이 기능은 최고관리자만 사용할 수 있습니다.');
    host.requireReauth();
    const recipientCount = state.members.length - state.usageNoticeRefusals.size;
    const record = (sent: MemberState['usageNoticesSent'][number]) =>
      ({
        ...sent,
        channel: 'member-mail',
        mail: { pending: 0, sent: sent.recipientCount, failed: 0 },
        method: 'EMAIL',
        noticedOn: sent.recordedAt.slice(0, 10),
        recordedById: 1,
        recordedByName: '김관리',
        recordedByRole: '최고관리자',
        summary: `회원 이메일로 ${String(sent.recipientCount)}명에게 보냄`,
      }) satisfies Api['UsageNoticeRecord'];
    const last = state.usageNoticesSent.at(-1);
    if (method === 'GET') {
      return {
        status: 200,
        body: {
          items: { more: null, provisions: null, purposes: '회원 관리: 이메일, 닉네임' },
          lastNotice: last === undefined ? null : record(last),
          policyVersion: 1,
          provisionReview: null,
          recipientCount,
          refusedCount: state.usageNoticeRefusals.size,
          target: true,
        } satisfies Api['MemberUsageNoticePreview'],
      };
    }
    const items = (body['items'] ?? {}) as Record<string, unknown>;
    const lines = [text(items['purposes']), text(items['provisions']), text(items['more'])];
    const content = [
      '데모문화재단이 회원님의 개인정보를 이용하고 제공한 내역을 알려 드립니다.',
      ...lines.filter((line) => line !== ''),
      ...(body['myPageLink'] === true ? ['내 정보 보기\nhttps://example.org/member/me'] : []),
      '이 통지를 받지 않기\nhttps://example.org/member/usage-notice#(회원마다 다른 값)',
    ].join('\n\n');
    const previewHash = `hash:${String(content.length)}:${content}`;
    if (usageMail[1] === '/test-send') return { status: 204 };
    if (usageMail[1] === '/preview-mail') {
      return {
        status: 200,
        body: {
          mail: [
            {
              locale: 'ko',
              preview: {
                from: '데모문화재단 <noreply@example.org>',
                hash: previewHash,
                subject: '[데모문화재단] 개인정보 이용·제공 내역을 알려 드립니다',
                text: content,
              },
            },
          ],
          previewHash,
        } satisfies Api['MemberUsageNoticeMails'],
      };
    }
    if (body['previewHash'] !== previewHash) {
      throw new Problem(409, 'preview-stale', '이메일의 내용이 확인한 미리보기와 다릅니다.');
    }
    if (last !== undefined && body['lastNoticeId'] !== last.id) {
      throw new Problem(
        409,
        'usage-notice-already-sent',
        `개인정보 이용·제공 내역 통지를 받는 사람 ${String(last.recipientCount)}명에게 이미 발송했습니다. 이번에는 아무에게도 발송하지 않았습니다.`,
      );
    }
    if (body['expectedRecipientCount'] !== recipientCount) {
      throw new Problem(
        409,
        'recipients-changed',
        '확인하는 동안 받는 사람의 수가 변경되었습니다. 아무것도 발송하지 않았습니다.',
      );
    }
    const sent = { id: (last?.id ?? 0) + 1, recipientCount, recordedAt: iso(Date.now()) };
    state.usageNoticesSent.push(sent);
    return { status: 201, body: record(sent) };
  }

  // 회원 상세의 이용·제공 내역 통지: 받은 방법과 받은 날을 꼭 받는다
  const usage = /^\/api\/admin\/members\/(\d+)\/usage-notice$/.exec(path);
  if (usage !== null) {
    need(method === 'GET' ? 'VIEW' : 'UPDATE');
    host.requireReauth();
    const id = Number(usage[1]);
    if (!state.members.some((item) => item.id === id)) throw notFound();
    const view = () => {
      const refusal = state.usageNoticeRefusals.get(id);
      return {
        status: 200,
        body: {
          memberId: id,
          applies: state.usageNoticeApplies,
          refusedAt: refusal === undefined ? null : iso(refusal.refusedAt),
          method: (refusal?.method ?? null) as Api['MemberUsageNoticeAdminState']['method'],
          receivedOn: refusal?.receivedOn ?? null,
        } satisfies Api['MemberUsageNoticeAdminState'],
      };
    };
    if (method === 'GET') return view();
    if (!state.usageNoticeApplies) {
      throw conflict('이 사이트는 개인정보 이용·제공 내역 통지 대상이 아닙니다.');
    }
    const how = text(body['method']);
    if (!['PHONE', 'PAPER', 'EMAIL_REPLY', 'VISIT', 'OTHER'].includes(how)) {
      throw fieldError(
        'method',
        '회원이 통지를 받지 않겠다거나 다시 받겠다고 알려 온 방법을 선택해 주세요.',
      );
    }
    if (how === 'OTHER' && text(body['methodNote']) === '') {
      throw fieldError('methodNote', '방법이 기타이면 어떤 방법인지 200자 안으로 입력해 주세요.');
    }
    refuseIdNumber('methodNote', text(body['methodNote']));
    const receivedOn = text(body['receivedOn']);
    if (!/^\d{4}-\d{2}-\d{2}$/.test(receivedOn)) {
      throw fieldError(
        'receivedOn',
        '회원의 뜻을 받은 날은 회원이 가입한 날부터 오늘까지 사이로 입력해 주세요.',
      );
    }
    if (body['refuse'] === true) {
      if (!state.usageNoticeRefusals.has(id)) {
        state.usageNoticeRefusals.set(id, { refusedAt: now, method: how, receivedOn });
      }
    } else {
      state.usageNoticeRefusals.delete(id);
    }
    return view();
  }

  const match =
    /^\/api\/admin\/members\/(\d+)(?:\/(approve|reject|suspend|resume|under-14|under-14\/revert|terms-agreement\/cancel|two-step\/disable))?$/.exec(
      path,
    );
  if (match === null) return null;
  const action = match[2];
  need(action === undefined ? (method === 'DELETE' ? 'DELETE' : 'VIEW') : 'UPDATE');
  // 가린 목록·집계·초대 목록 말고는 모두 재인증이 필요하다
  host.requireReauth();
  const member = state.members.find((item) => item.id === Number(match[1]));
  if (member === undefined) throw notFound();
  const changed = (status: FakeMember['status']): Reply => {
    member.status = status;
    member.statusChangedAt = now;
    member.suspendedAt = status === 'SUSPENDED' ? now : null;
    member.identityCheck = false;
    member.version += 1;
    return { status: 200, body: detail(state, member, now) };
  };
  /** 회원의 이메일로 알리는 사유(정지, 강제 탈퇴)는 필수다 */
  const needNotice = (): string => {
    const notice = text(body['memberNotice']).trim();
    if (notice === '') throw fieldError('memberNotice', '회원에게 알릴 사유를 입력해야 합니다.');
    return notice;
  };
  const wrongState = () => conflict('현재 상태에서는 할 수 없는 작업입니다.');

  if (action === undefined && method === 'GET')
    return { status: 200, body: detail(state, member, now) };
  if (action === undefined && method === 'DELETE') {
    if (text(body['reason']) === '') throw fieldError('reason', '사유를 입력해야 합니다.');
    if (body['contentChoice'] !== 'KEEP' && body['contentChoice'] !== 'DELETE') {
      throw fieldError('contentChoice', '게시물을 남길지 지울지 골라 주세요.');
    }
    const notice = needNotice();
    const early = text(body['earlyReason']) !== '';
    if (early === opinionPassed(member, now)) {
      throw fieldError(
        'earlyReason',
        early
          ? '정지한 날부터 30일이 지나 기간이 지나기 전에 처리하는 사유가 필요하지 않습니다. 다시 시도해 주세요.'
          : '기간이 지나기 전에 처리하는 사유를 입력해 주세요.',
      );
    }
    host.sendMail(member.email, '[데모문화재단] 회원 이용계약이 해지되었습니다', [
      '회원님의 이용계약을 해지하고 계정을 삭제했습니다.',
      `사유: ${notice}`,
      '삭제한 계정은 복구할 수 없습니다. 해지한 이유를 문의하시려면 이용약관에 기재된 문의처로 연락해 주세요.',
      `${host.origin}/terms`,
    ]);
    removeMember(state, member, body['contentChoice'] === 'DELETE');
    return { status: 204 };
  }
  if (method !== 'POST') return null;
  requireVersion(body, member.version);
  if (action === 'approve') {
    if (member.status !== 'APPROVAL_PENDING') throw wrongState();
    return changed('ACTIVE');
  }
  if (action === 'reject') {
    if (member.status !== 'APPROVAL_PENDING') throw wrongState();
    // 거절하면 신청 정보를 바로 파기한다. 본인이 고르지 않은 파기는 글을 남긴다
    removeMember(state, member, false);
    return { status: 204 };
  }
  if (action === 'suspend') {
    if (text(body['reason']) === '') throw fieldError('reason', '사유를 입력해야 합니다.');
    const notice = needNotice();
    if (member.status !== 'ACTIVE') throw wrongState();
    if (state.session?.memberId === member.id) state.session = null;
    host.sendMail(member.email, '[데모문화재단] 회원 이용이 정지되었습니다', [
      '회원님의 계정 이용이 정지되었습니다.',
      `사유: ${notice}`,
      '이의가 있으면 이용약관에 기재된 문의처로 알려 주세요. 확인한 뒤 결과를 알려 드립니다.',
      `${host.origin}/terms`,
    ]);
    return changed('SUSPENDED');
  }
  if (action === 'terms-agreement/cancel') {
    if (body['requestedBy'] !== 'MEMBER' && body['requestedBy'] !== 'GUARDIAN') {
      throw fieldError('requestedBy', '필수 항목입니다.');
    }
    if (text(body['verification']) === '') throw fieldError('verification', '필수 항목입니다.');
    refuseIdNumber('verification', text(body['verification']));
    if (member.termsPrevious.length === 0) {
      throw conflict(
        '취소할 재동의가 없습니다. 이 회원은 변경된 이용약관에 다시 동의한 적이 없거나 그 동의가 이미 취소되었습니다.',
      );
    }
    if (body['agreedVersion'] !== member.termsVersion) throw conflict(STALE_VERSION);
    const from = Number(body['termsVersion']);
    const kept = member.termsPrevious.filter(({ version }) => version < from);
    const restored = kept.shift();
    if (restored === undefined) {
      throw conflict(
        '가입할 때 한 동의는 여기서 취소할 수 없습니다. 가입 자체의 취소는 강제 탈퇴로 처리해 주세요.',
      );
    }
    const cancelled = [member.termsVersion, ...member.termsPrevious.map(({ version }) => version)]
      .filter((version) => version >= from)
      .reverse()
      .join(', ');
    if (member.identityCheck !== true) {
      host.sendMail(member.email, '[데모문화재단] 바뀐 이용약관에 한 동의를 취소했습니다', [
        `회원님이나 보호자의 요청에 따라, 데모문화재단 이용약관 버전 ${cancelled}에 한 동의를 취소했습니다.`,
        `${host.origin}/terms`,
      ]);
    }
    member.termsVersion = restored.version;
    member.termsAgreedAt = restored.agreedAt;
    member.termsPrevious = kept;
    member.version += 1;
    return { status: 200, body: detail(state, member, now) };
  }
  if (action === 'two-step/disable') {
    for (const field of ['reason', 'verification']) {
      if (text(body[field]) === '') throw fieldError(field, '필수 항목입니다.');
      refuseIdNumber(field, text(body[field]));
    }
    if ((member.twoStepAt ?? null) === null) throw wrongState();
    member.twoStepAt = null;
    member.version += 1;
    if (member.identityCheck !== true) {
      host.sendMail(member.email, '[데모문화재단] 사이트 관리자가 2단계 로그인을 껐습니다', [
        '데모문화재단의 관리자가 회원님 본인의 요청으로 확인하고 계정의 2단계 로그인을 비활성화했습니다.',
      ]);
    }
    return { status: 200, body: detail(state, member, now) };
  }
  if (action === 'under-14') {
    // "만 14세 미만 확인됨": 계정을 멈추고 5일 안에 보호자 동의를 기다린다. 회원에게 기한과 방법을 알린다
    if (text(body['reason']) === '') throw fieldError('reason', '사유를 입력해야 합니다.');
    if (member.status !== 'ACTIVE' || member.child !== null) throw wrongState();
    if (state.session?.memberId === member.id) state.session = null;
    member.guardianDeadline = now + 5 * 86_400_000;
    return changed('GUARDIAN_REQUIRED');
  }
  if (action === 'under-14/revert') {
    if (text(body['reason']) === '') throw fieldError('reason', '사유를 입력해야 합니다.');
    if (
      member.status !== 'GUARDIAN_REQUIRED' ||
      member.guardianDeadline === null ||
      member.guardianDeadline <= now
    ) {
      throw wrongState();
    }
    member.guardianDeadline = null;
    return changed('ACTIVE');
  }
  if (member.status !== 'SUSPENDED') throw wrongState();
  return changed('ACTIVE');
}

function routeReports(
  state: MemberState,
  host: MemberAdminHost,
  request: MemberAdminRequest,
): Reply | null {
  const { method, path, url, body } = request;
  const base = '/api/admin/reports';
  const now = Date.now();
  const need = (action: string) => {
    if (!host.can(REPORTS_MENU, action)) throw forbidden('이 작업을 할 권한이 없습니다.');
  };
  if (path === base && method === 'GET') {
    need('VIEW');
    const status = url.searchParams.get('status');
    if (status !== null && status !== '' && !REPORT_STATUSES.includes(status)) {
      throw fieldError('status', '모르는 상태입니다.');
    }
    const items = state.reports
      .filter((report) => status === null || status === '' || report.status === status)
      .sort((a, b) => b.createdAt - a.createdAt)
      .map((report) => reportView(state, report, true));
    return { status: 200, body: paged(items, url) };
  }
  const sameMatch = /^\/api\/admin\/reports\/(\d+)\/same-images$/.exec(path);
  if (sameMatch !== null && method === 'GET') {
    need('VIEW');
    const found = state.reports.find((item) => item.id === Number(sameMatch[1]));
    if (found === undefined) throw notFound();
    // 같은 이미지를 쓰는 다른 글. 견본은 회원 글 신고에만 다른 글 하나를 보인다
    const same: CoreApi['ReportSameImagesView'] = {
      illegalFilming: illegalReport(found),
      places:
        found.targetType === 'comment'
          ? []
          : [{ ownerType: 'demo-notice', typeName: '공지', ownerId: 7 }],
    };
    return { status: 200, body: same };
  }
  const previewMatch = /^\/api\/admin\/reports\/(\d+)\/preview$/.exec(path);
  if (previewMatch !== null && method === 'GET') {
    need('VIEW');
    const found = state.reports.find((item) => item.id === Number(previewMatch[1]));
    const post = found === undefined ? undefined : previewPost(state, found);
    if (found === undefined || post === undefined) throw notFound();
    // 본문은 글자만, 이미지는 이름과 종류만(열지 않는다). 접어 둔 것을 열면 서버가 감사 로그에 남긴다
    const preview: CoreApi['ReportPreviewView'] = {
      reportId: found.id,
      // 실제 서버는 구조를 글자로 옮긴다(`MemberBodies.reviewText`)
      body: post.body
        .replace(/<\/p>/g, '\n')
        .replace(/<[^>]+>/g, '')
        .trim(),
      links: [{ name: `${post.title} 사진`, kind: 'IMAGE', url: '/media/fake-preview.png' }],
    };
    return { status: 200, body: preview };
  }
  const match = /^\/api\/admin\/reports\/(\d+)(\/handle)?$/.exec(path);
  if (match === null) return null;
  const report = state.reports.find((item) => item.id === Number(match[1]));
  if (match[2] === undefined && method === 'GET') {
    need('VIEW');
    if (report === undefined) throw notFound();
    return { status: 200, body: reportView(state, report) };
  }
  if (match[2] !== '/handle' || method !== 'POST') return null;
  need('UPDATE');
  if (report === undefined) throw notFound();
  const action = text(body['action']);
  const note = text(body['note']);
  if (note === '') throw fieldError('note', '처리 내용을 적어야 합니다.');
  requireVersion(body, report.version);
  const open = report.status === 'OPEN';
  const blocked = report.status === 'BLOCKED';
  const post = state.posts.find((item) => item.id === report.targetId);
  let until: number | null = null;
  // 심의 요청은 부가통신사업자만 한다
  if (action === 'REVIEW_REQUEST' && !host.reviewAllowed) {
    throw conflict('이 사이트에서는 심의를 요청할 수 없습니다.');
  }
  // 다른 사유로 접수된 신고를 삭제·심의 요청하면서 불법촬영물등으로 표시한다
  const rawKinds = Array.isArray(body['illegalKinds']) ? (body['illegalKinds'] as unknown[]) : [];
  const markKinds = FAKE_ILLEGAL_KINDS.filter((kind) => rawKinds.includes(kind));
  const markable = !illegalReport(report) && (action === 'REMOVE' || action === 'REVIEW_REQUEST');
  if (markKinds.length > 0 && !markable) {
    throw fieldError('illegalKinds', '세부 사유는 불법촬영물등 신고에만 선택할 수 있습니다.');
  }
  if (markable && action === 'REVIEW_REQUEST' && markKinds.length === 0) {
    throw fieldError('illegalKinds', '신고 사유를 하나 이상 선택해 주세요.');
  }
  if (markKinds.length > 0 && (open || blocked)) {
    report.illegalMarkedAt = now;
    report.illegalKinds = [...markKinds];
  }
  const reviewing = blocked && report.review !== null && report.review?.result === null;
  if (action === 'REVIEW_REQUEST' && (open || blocked) && illegalReport(report)) {
    report.status = 'BLOCKED';
    report.review = {
      requestedOn: text(body['reviewDate']),
      repliedOn: null,
      result: null,
      reason: null,
    };
    if (post !== undefined) post.measure = 'BLOCKED';
  } else if (action === 'BLOCK' && open && illegalReport(report)) {
    report.status = 'BLOCKED';
    if (post !== undefined) post.measure = 'BLOCKED';
  } else if (action === 'REVIEW_RESULT' && reviewing) {
    const result = text(body['reviewResult']) as 'APPLICABLE' | 'NOT_APPLICABLE' | 'NOT_REVIEWED';
    const reason = text(body['reviewReason']).trim();
    if (result === 'NOT_REVIEWED' && reason === '') {
      throw fieldError('reviewReason', '위원회가 알려 온 사유를 입력해 주세요.');
    }
    report.review = {
      requestedOn: report.review?.requestedOn ?? '',
      repliedOn: text(body['reviewDate']),
      result,
      reason: result === 'NOT_REVIEWED' ? reason : null,
    };
    if (result === 'APPLICABLE') {
      report.status = 'REMOVED';
      if (post !== undefined) post.measure = 'REMOVED';
    }
  } else if (action === 'DISMISS' && open) {
    report.status = 'DISMISSED';
  } else if (action === 'RESTORE' && blocked) {
    report.status = 'RESTORED';
    if (post !== undefined) post.measure = null;
  } else if (action === 'TEMPORARY_BLOCK' && (open || blocked)) {
    const days = body['days'];
    if (
      typeof days !== 'number' ||
      !Number.isInteger(days) ||
      days < 1 ||
      days > MAX_MEASURE_DAYS
    ) {
      throw fieldError('days', `임시조치 기간은 1일부터 ${MAX_MEASURE_DAYS}일까지입니다.`);
    }
    until = now + days * DAY;
    report.status = 'BLOCKED';
    if (post !== undefined) post.measure = 'BLOCKED';
  } else if (action === 'REMOVE' && (open || blocked)) {
    // 신고의무 기관의 성착취물 신고: 수사기관에 신고한 날과 기관을 꼭 받는다
    if (report.investigatorRequired === true) {
      const reportedOn = text(body['investigatorReportedOn']);
      const agency = text(body['investigatorAgency']).trim();
      if (!/^\d{4}-\d{2}-\d{2}$/.test(reportedOn) || reportedOn > iso(now).slice(0, 10)) {
        throw fieldError('investigatorReportedOn', '수사기관에 신고한 날을 입력해 주세요.');
      }
      if (agency === '') throw fieldError('investigatorAgency', '신고한 수사기관을 입력해 주세요.');
      const receipt = text(body['investigatorReceipt']).trim();
      report.investigatorReport = {
        reportedOn,
        agency,
        receipt: receipt === '' ? null : receipt,
      };
    }
    report.status = 'REMOVED';
    if (post !== undefined) post.measure = 'REMOVED';
  } else {
    throw conflict('지금 상태에서는 할 수 없는 조치입니다.');
  }
  report.measureUntil = until;
  report.history = [
    ...(report.history ?? []),
    {
      action,
      result: report.status,
      note,
      handledByName: host.me.displayName,
      handledAt: new Date(now).toISOString(),
    },
  ];
  report.handledByName = host.me.displayName;
  report.handledAt = now;
  report.handleNote = note;
  report.version += 1;
  return { status: 200, body: reportView(state, report) };
}

/** 회원 모듈의 관리자 API를 처리한다. 맡지 않는 주소면 null. 로그인과 CSRF 검사는 부르는 쪽이 먼저 한다 */
export function routeMemberAdmin(
  state: MemberState,
  host: MemberAdminHost,
  request: MemberAdminRequest,
): Reply | null {
  const { path } = request;
  if (
    path === '/api/admin/members' ||
    path.startsWith('/api/admin/members/') ||
    path.startsWith('/api/admin/usage-notices/member-mail')
  ) {
    return routeMembers(state, host, request);
  }
  if (path === '/api/admin/reports' || path.startsWith('/api/admin/reports/')) {
    return routeReports(state, host, request);
  }
  return null;
}

/** 점검 알림에 더할 회원 모듈의 알림 (`MemberReviewAlertType`). `memberAlerts`로 켠 상황에서만 낸다 */
export function memberAlerts(state: MemberState): Record<string, unknown>[] {
  if (!state.alerts) return [];
  const now = Date.now();
  const alert = (
    kind: string,
    label: string,
    reason: string,
    message: string,
    count: number,
    link: string,
  ) => (count === 0 ? [] : [{ kind, label, reason, message, count, dueOn: null, link }]);
  return [
    ...alert(
      'member-approval-pending',
      '가입 승인 대기',
      'waiting',
      '승인을 기다리는 가입 신청이 있습니다. 정한 기간(기본 30일) 안에 처리하지 않은 신청은 자동으로 삭제됩니다.',
      state.members.filter((member) => member.status === 'APPROVAL_PENDING').length,
      MEMBERS_MENU,
    ),
    ...alert(
      'report-open',
      '신고 처리',
      'waiting',
      '처리를 기다리는 신고가 있습니다. 권리침해 삭제 요청은 지체 없이 조치해야 합니다.',
      state.reports.filter((report) => report.status === 'OPEN').length,
      REPORTS_MENU,
    ),
    ...alert(
      'report-urgent',
      '숨김 처리된 뒤 판단을 기다리는 신고',
      'blocked',
      '불법촬영물 등의 신고로 숨김 처리해 둔 게시물이 있습니다. 삭제할지 숨김 처리를 해제할지 정해 주세요.',
      state.reports.filter((report) => report.status === 'BLOCKED' && report.autoBlocked).length,
      REPORTS_MENU,
    ),
    ...alert(
      'report-measure-expired',
      '임시조치 기간 만료',
      'decide',
      '임시조치 기간이 끝난 게시물이 있습니다. 삭제하거나 임시조치를 해제해 주세요.',
      state.reports.filter(
        (report) =>
          report.status === 'BLOCKED' && report.measureUntil !== null && report.measureUntil <= now,
      ).length,
      REPORTS_MENU,
    ),
  ];
}
