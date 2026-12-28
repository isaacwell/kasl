import { useMemo } from 'react';
import { useAuth } from '../../admin/auth/AuthProvider.tsx';
import { MEMBER_ADMIN_MENU } from '../../admin/auth/LoginPage.tsx';
import { type PrivacyIncident, privacyIncidentUrl } from '../../admin/privacy/incidents-api.ts';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type { PageResponse, UsageNoticeRecord } from '../../api/types.ts';
import { MEMBER_SIGNUP_OPTIONS_URL } from '../api.ts';
import type { components } from '../generated/schema.ts';
import type {
  MemberContentChoice,
  MemberExtensionValue,
  MemberSignupOptions,
  MemberStatus,
} from '../types.ts';

/*
 * 회원 모듈(`kasl-member`)의 관리자 API (회원 관리, 유출 통지).
 * 유출 통지는 코어의 유출 사고에 딸린 회원 메일 경로(`/api/admin/privacy-incidents/{id}/member-notices`)다.
 * 타입은 백엔드의 OpenAPI 명세에서 만든 것(`../generated/schema.ts`, `./kasl-repo build`)에 이름을 붙인 것이다.
 */
type Schemas = components['schemas'];

/** 서버의 메뉴 키 (`MemberFeature.MENU`). 관리자 로그인 화면이 회원 모듈이 있는지 아는 데도 쓴다 */
export const MEMBERS_MENU = MEMBER_ADMIN_MENU;

/** 관리자 화면의 주소(관리자 주소 아래) */
export const MEMBERS_PATH = '/members';
export const MEMBER_INVITES_PATH = `${MEMBERS_PATH}/invites`;
export const memberPath = (id: number) => `${MEMBERS_PATH}/${id}`;
/** 사고의 회원 메일 통지 화면 (코어 사고 상세의 "회원에게 메일" 링크가 온다) */
export const MEMBER_INCIDENT_NOTICE_PATH = '/privacy-incidents/:id/member-notices';

export const MEMBERS_URL = '/api/admin/members';
export const MEMBER_STATS_URL = `${MEMBERS_URL}/stats`;
export const MEMBER_INVITES_URL = `${MEMBERS_URL}/invites`;
export const MEMBER_MAIL_LIMIT_RESET_URL = `${MEMBERS_URL}/mail-limits/reset`;
export const memberUrl = (id: number) => `${MEMBERS_URL}/${id}`;
export const memberUsageNoticeUrl = (id: number) => `${memberUrl(id)}/usage-notice`;
/** 개인정보 이용·제공 내역 통지의 회원 메일: 미리 보기(GET)와 보내기(POST) */
export const MEMBER_USAGE_NOTICE_URL = '/api/admin/usage-notices/member-mail';
/** 회원 메일 통지 화면. 코어 통지 화면의 경로 링크(`/privacy/usage-notices/<경로>`)가 온다 */
export const MEMBER_USAGE_NOTICE_ADMIN_PATH = '/privacy/usage-notices/member-mail';
export const memberIncidentNoticeUrl = (incidentId: number) =>
  `${privacyIncidentUrl(incidentId)}/member-notices`;

export const MEMBER_STATUSES = [
  'APPROVAL_PENDING',
  'ACTIVE',
  'SUSPENDED',
  'GUARDIAN_REQUIRED',
] as const satisfies readonly MemberStatus[];

function pagedUrl(
  base: string,
  page: number,
  size: number,
  extra: Record<string, string> = {},
): string {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  for (const [name, value] of Object.entries(extra)) if (value !== '') params.set(name, value);
  return `${base}?${params.toString()}`;
}

export interface MemberListQuery {
  status: MemberStatus | '';
  /** 닉네임의 일부이거나 이메일 전체 */
  q: string;
  page: number;
  /** 한 쪽의 행 수 */
  size: number;
}

export const membersUrl = (query: MemberListQuery) =>
  pagedUrl(MEMBERS_URL, query.page, query.size, { status: query.status, q: query.q });

/** 이용·제공 내역 통지의 미리 보기와 보내기 요청 */
export type MemberUsageNoticePreview = Schemas['MemberUsageNoticePreview'];
export type MemberUsageNoticeMailRequest = Schemas['MemberUsageNoticeMailRequest'];
export type MemberUsageNoticeMails = Schemas['MemberUsageNoticeMails'];
export type MemberUsageNoticeRequest = Schemas['MemberUsageNoticeRequest'];
/** 회원 상세의 통지 거부 상태와 관리자의 대리 입력 요청 */
export type MemberUsageNoticeAdminState = Schemas['MemberUsageNoticeAdminState'];
export type MemberUsageNoticeProxyRequest = Schemas['MemberUsageNoticeProxyRequest'];
/** 관리자가 고를 수 있는 받은 방법(본인이 고른 `SELF`·`MAIL_LINK`는 뺀다) */
export const USAGE_NOTICE_PROXY_METHODS = [
  'PHONE',
  'PAPER',
  'EMAIL_REPLY',
  'VISIT',
  'OTHER',
] as const satisfies readonly NonNullable<MemberUsageNoticeProxyRequest['method']>[];
export type UsageNoticeProxyMethod = (typeof USAGE_NOTICE_PROXY_METHODS)[number];

/** 회원 목록의 한 줄. 이메일은 가려서 온다 (`MemberSummary`). `locked`는 로그인 실패로 잠겨 있는지 */
export type MemberSummary = Schemas['MemberSummary'];

/** 회원 상세. 이메일 원문이 들어 있어 열람이 감사 로그에 남는다 (`MemberDetail`). 부가 정보의 모양은 사이트가 정한다 */
export type MemberDetail = Omit<Schemas['MemberDetail'], 'extensions'> & {
  extensions: Record<string, MemberExtensionValue | null>;
};

/** 바뀐 이용약관에 다시 동의한 것의 취소 요청과 요청한 사람(회원 본인, 보호자) */
export type MemberTermsCancelRequest = Schemas['MemberTermsCancelRequest'];
export type MemberTermsCancelRequester = MemberTermsCancelRequest['requestedBy'];
export const TERMS_CANCEL_REQUESTERS = [
  'MEMBER',
  'GUARDIAN',
] as const satisfies readonly MemberTermsCancelRequester[];

/** 2단계 로그인 끄기의 요청: 회원 본인을 확인한 방법과 사유 */
export type MemberTwoStepDisableRequest = Schemas['MemberTwoStepDisableRequest'];

/** 집계. `byStatus`는 상태 이름 → 수이고 서버가 세 상태를 모두 싣는다 */
export type MemberStats = Omit<Schemas['MemberStats'], 'byStatus'> & {
  byStatus: Record<MemberStatus, number>;
};

export type MemberInvite = Schemas['MemberInviteView'];

/** 회원 메일 통지의 대상: 모든 회원, 조건(상태·가입 신청 날짜), 회원 번호 */
export type MemberNoticeTarget = Schemas['MemberNoticeTargetRequest'];
export type MemberNoticeScope = NonNullable<MemberNoticeTarget['scope']>;
export const MEMBER_NOTICE_SCOPES = [
  'ALL',
  'FILTER',
  'MEMBERS',
] as const satisfies readonly MemberNoticeScope[];

/** 미리 보기의 결과. `postingMinimum`은 홈페이지 게시의 최소 기간(ISO 8601 기간, `P30D`)이다 */
export type MemberNoticePreview = Schemas['MemberNoticePreview'];

export type MemberNoticeRequest = Schemas['MemberNoticeRequest'];

/** ISO 8601 기간(`PT72H`, `P30D`)을 시간·일의 수로 읽는다. 다른 모양이면 null */
export function periodAmount(value: string): { unit: 'hours' | 'days'; amount: number } | null {
  const hours = /^PT(\d+)H$/.exec(value);
  if (hours !== null) return { unit: 'hours', amount: Number(hours[1]) };
  const days = /^P(\d+)D$/.exec(value);
  return days === null ? null : { unit: 'days', amount: Number(days[1]) };
}

/**
 * 회원 관리와 사고의 회원 메일 통지의 API. 이메일을 가린 목록·집계·초대 목록 말고는 재인증이 필요하다(403 `reauth-required`:
 * 클라이언트가 재인증 창을 띄우고 다시 보낸다).
 */
export function createMemberAdminApi(client: ApiClient) {
  const act = (id: number, action: string) => `${memberUrl(id)}/${action}`;
  return {
    members: (query: MemberListQuery, options?: RequestOptions) =>
      client.get<PageResponse<MemberSummary>>(membersUrl(query), options),
    stats: (options?: RequestOptions) => client.get<MemberStats>(MEMBER_STATS_URL, options),
    /** 이메일 원문이 든 상세. 열 때마다 열람이 감사 로그에 남는다 */
    member: (id: number, options?: RequestOptions) =>
      client.get<MemberDetail>(memberUrl(id), options),
    /** 부가 정보의 칸 이름과 민감정보 여부(가입 화면이 쓰는 것과 같은 API) */
    signupOptions: (options?: RequestOptions) =>
      client.get<MemberSignupOptions>(MEMBER_SIGNUP_OPTIONS_URL, options),
    approve: (id: number, version: number) =>
      client.post<MemberDetail>(act(id, 'approve'), { version }),
    /** 신청 정보를 바로 파기한다 */
    reject: (id: number, version: number, reason?: string) =>
      client.post<undefined>(act(id, 'reject'), {
        version,
        ...(reason === undefined ? {} : { reason }),
      }),
    /** 정지. `memberNotice`는 회원의 이메일로 알리는 사유, `reason`은 감사 로그에 남기는 사유 */
    suspend: (id: number, version: number, reason: string, memberNotice: string) =>
      client.post<MemberDetail>(act(id, 'suspend'), { version, reason, memberNotice }),
    /** "만 14세 미만 확인됨"으로 표시한다: 계정을 멈추고 회원에게 보호자 동의의 기한과 방법을 알린다 */
    markUnder14: (id: number, version: number, reason: string) =>
      client.post<MemberDetail>(act(id, 'under-14'), { version, reason }),
    /** "만 14세 미만 확인됨" 표시를 기한 안에 되돌린다. 기한이 지났으면 409 */
    revertUnder14: (id: number, version: number, reason: string) =>
      client.post<MemberDetail>(act(id, 'under-14/revert'), { version, reason }),
    resume: (id: number, version: number, reason?: string) =>
      client.post<MemberDetail>(act(id, 'resume'), {
        version,
        ...(reason === undefined ? {} : { reason }),
      }),
    /**
     * 바뀐 이용약관에 다시 동의한 것(`termsVersion`과 그 뒤의 것)을 취소하고 그 전에 동의한 버전으로 되돌린다. 취소할 재동의가
     * 없거나 그사이 바뀌었으면 409.
     * `verification`(확인한 방법)은 감사 로그에만 남는다
     */
    cancelTermsAgreement: (id: number, request: MemberTermsCancelRequest) =>
      client.post<MemberDetail>(act(id, 'terms-agreement/cancel'), request),
    /**
     * 강제 탈퇴. 알릴 사유(`memberNotice`)를 이메일로 보내고 계정과 딸린 정보를 바로 파기한다. 정지하고 의견을 받는 기간이
     * 지나기 전이면(`termination.passed`가 거짓) `earlyReason`이 꼭 있어야 하고, 지났으면 보내지 않는다(400)
     */
    forceWithdraw: (
      id: number,
      reason: string,
      contentChoice: MemberContentChoice,
      memberNotice: string,
      earlyReason?: string,
    ) =>
      client.request<undefined>('DELETE', memberUrl(id), {
        reason,
        contentChoice,
        memberNotice,
        ...(earlyReason === undefined ? {} : { earlyReason }),
      }),

    invites: (options?: RequestOptions) => client.get<MemberInvite[]>(MEMBER_INVITES_URL, options),
    /** 가입 방식이 `invite`가 아니면 409 */
    invite: (email: string, locale?: string) =>
      client.post<undefined>(MEMBER_INVITES_URL, {
        email,
        ...(locale === undefined ? {} : { locale }),
      }),
    cancelInvite: (id: number) => client.delete<undefined>(`${MEMBER_INVITES_URL}/${id}`),
    /** 회원의 2단계 로그인을 끈다. 사용하지 않는 회원이거나 그사이 바뀌었으면 409, 칸에 신분증의 번호가 있으면 400 */
    disableTwoStep: (id: number, request: MemberTwoStepDisableRequest) =>
      client.post<MemberDetail>(act(id, 'two-step/disable'), request),
    /**
     * 한 주소로 가는 메일의 한도를 초기화한다: 가입·이메일 변경의 인증 코드와 재설정 링크(한 시간 5통·하루 30통), 2단계 로그인의 인증 코드(한 시간 10통·하루 50통).
     * 회원이 아닌 가입 시도의 주소도 된다. 메뉴의 `UPDATE`와 재인증이 필요하고 사유가 필수다
     */
    resetMailLimit: (email: string, reason: string) =>
      client.post<undefined>(MEMBER_MAIL_LIMIT_RESET_URL, { email, reason }),

    /** 사고의 회원 메일 통지: 보내지 않고 대상 수만 센다 */
    previewMemberNotice: (incidentId: number, target: MemberNoticeTarget) =>
      client.post<MemberNoticePreview>(`${memberIncidentNoticeUrl(incidentId)}/preview`, target),
    /** 사고의 회원 메일 통지. **되돌릴 수 없다**: 대상 회원에게 메일이 나가고 통지 하나가 사고에 더해진다 */
    sendMemberNotice: (incidentId: number, request: MemberNoticeRequest) =>
      client.post<PrivacyIncident>(memberIncidentNoticeUrl(incidentId), request),

    /** 회원 상세의 이용·제공 내역 통지 구역: 사이트가 대상인지와 그 회원의 거부 상태. 재인증이 필요하다 */
    memberUsageNotice: (id: number, options?: RequestOptions) =>
      client.get<MemberUsageNoticeAdminState>(memberUsageNoticeUrl(id), options),
    /** 전화·서면 등으로 받은 거부(또는 다시 받기)를 받은 방법·날과 함께 대신 적는다. 감사 로그에 남는다 */
    chooseMemberUsageNotice: (id: number, request: MemberUsageNoticeProxyRequest) =>
      client.post<MemberUsageNoticeAdminState>(memberUsageNoticeUrl(id), request),

    /** 이용·제공 내역 통지: 보낼 회원 수와 처리방침에서 미리 채운 문안 */
    previewUsageNotice: (signal?: AbortSignal) =>
      client.get<MemberUsageNoticePreview>(
        MEMBER_USAGE_NOTICE_URL,
        signal === undefined ? undefined : { signal },
      ),
    /** 입력한 내용으로 회원이 받을 이메일을 언어마다 만든다. 실제로 보내는 코드와 같은 코드가 만든다 */
    previewUsageNoticeMail: (request: MemberUsageNoticeMailRequest, signal?: AbortSignal) =>
      client.post<MemberUsageNoticeMails>(
        `${MEMBER_USAGE_NOTICE_URL}/preview-mail`,
        request,
        signal === undefined ? undefined : { signal },
      ),
    /** 입력한 내용의 이메일을 로그인한 관리자 자신에게만 보낸다 */
    testSendUsageNotice: (request: MemberUsageNoticeMailRequest) =>
      client.post<null>(`${MEMBER_USAGE_NOTICE_URL}/test-send`, request),
    /** 이용·제공 내역 통지를 보낸다. **되돌릴 수 없다**: 거부하지 않은 모든 회원에게 메일이 나가고 통지 기록이 남는다 */
    sendUsageNotice: (request: MemberUsageNoticeRequest) =>
      client.post<UsageNoticeRecord>(MEMBER_USAGE_NOTICE_URL, request),
  };
}

export type MemberAdminApi = ReturnType<typeof createMemberAdminApi>;

export function useMemberAdminApi(): MemberAdminApi {
  const { client } = useAuth();
  return useMemo(() => createMemberAdminApi(client), [client]);
}
