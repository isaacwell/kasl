import { type ApiClient, api } from '../api/client.ts';
import { type ApiError, hasProblemCode } from '../api/errors.ts';
import type { InquiryView, PublicKeyCredentialJson, PublicKeyOptionsJson } from '../api/types.ts';
import { createPasskey, getPasskey } from '../site/webauthn.ts';
import { clearDraftsOfOtherMembers, clearMemberDrafts } from './drafts.ts';
import type {
  GuardianPurpose,
  MemberGuardianResult,
  MemberEditorSettings,
  MemberIdentityStart,
  MemberImageSource,
  MemberIdentityState,
  MemberKeepLoginDevice,
  MemberAccessInfo,
  MemberUsageNoticeLinkState,
  MemberUsageNoticeState,
  MemberWithdrawalNotice,
  MemberPasskey,
  MemberSocialState,
  MemberUploadUsage,
  MemberInquirySummary,
  MemberUploadedDocument,
  MemberUploadedImage,
  MemberContentChoice,
  MemberExtensionValue,
  MemberInviteAcceptRequest,
  MemberInviteView,
  MemberMe,
  MemberPasskeyRegisterRequest,
  MemberProfileRequest,
  MemberSessionClock,
  MemberSignupOptions,
  MemberSignupRequest,
  MemberSocialStart,
  MemberStatus,
  MemberSignupCodeVerified,
  MemberSignupResult,
  MemberCodeExtension,
  MemberResetCheck,
  MemberSuspendedContent,
  MemberTwoStepCode,
  MemberTwoStepStatus,
} from './types.ts';

/*
 * 회원 모듈의 공개 화면 주소와 API (회원 인증, 내 정보).
 * 메일의 링크는 `/member/reset-password#토큰`처럼 온다. 토큰은 주소의 `#` 뒤에서 읽어 요청 본문으로만 보낸다.
 * 가입과 이메일 변경은 링크가 아니라 6자리 인증 코드를 같은 화면에 넣는다(코드는 요청한 브라우저에 묶인다).
 */

/** 공개 화면의 주소 (언어 접두어 제외). 메일의 링크가 가리키는 주소와 같은 글자여야 한다 */
export const MEMBER_SIGNUP_PATH = '/member/signup';
export const MEMBER_LOGIN_PATH = '/member/login';
export const MEMBER_RESET_PASSWORD_PATH = '/member/reset-password';
export const MEMBER_INVITE_PATH = '/member/invite';
/** 개인정보 이용·제공 내역 통지 메일의 "받지 않기" 링크 (`MemberFeature.USAGE_NOTICE_PAGE`) */
export const MEMBER_USAGE_NOTICE_PATH = '/member/usage-notice';
export const MEMBER_ME_PATH = '/member/me';
/** 내 정보에서 열 탭을 싣는 쿼리 이름. 이용·제공 내역 통지 메일의 링크도 쓴다 (`MemberFeature.ME_RECORDS_PAGE`) */
export const MEMBER_ME_TAB_PARAM = 'tab';
/**
 * 내 정보의 탭(화면에 보이는 순서). 없거나 모르는 이름이면 첫 탭이 열린다.
 *
 * 회원 탈퇴는 다른 탭에 합치지 않는다: 소비자보호 지침 Ⅱ.14.가가 탈퇴를 개인정보 수정이나 보안 설정처럼 예상하기 어려운 위치에 두는 것을
 * 탈퇴를 방해하는 예로 든다.
 */
export const MEMBER_ME_TABS = ['profile', 'records', 'security', 'withdraw'] as const;
export type MemberMeTab = (typeof MEMBER_ME_TABS)[number];
/** 내 정보의 탭 하나를 여는 경로(언어 접두어 제외). 내 정보의 어느 구역으로 보내는 링크는 이것으로 만든다 */
export const memberMeTabPath = (tab: MemberMeTab): string =>
  `${MEMBER_ME_PATH}?${MEMBER_ME_TAB_PARAM}=${tab}`;
/** 소셜 제공자가 돌려보내는 주소. 뒤에 제공자의 이름이 붙는다 (`MemberFeature.SOCIAL_CALLBACK_PAGE`) */
export const MEMBER_SOCIAL_CALLBACK_PATH = '/member/social/callback';

export const MEMBER_AUTH_URL = '/api/member/auth';
/** 이용이 정지된 회원이 본인 확인 뒤 쓰는 주소(자기 글 목록·삭제, 탈퇴) */
export const MEMBER_SUSPENDED_URL = `${MEMBER_AUTH_URL}/suspended`;
export const MEMBER_ME_URL = '/api/member/me';
export const MEMBER_SIGNUP_OPTIONS_URL = `${MEMBER_AUTH_URL}/signup-options`;
export const MEMBER_SOCIAL_PROVIDERS_URL = `${MEMBER_AUTH_URL}/social/providers`;
export const MEMBER_PASSKEYS_URL = `${MEMBER_ME_URL}/passkeys`;
export const MEMBER_IDENTITY_URL = `${MEMBER_ME_URL}/identity`;
export const MEMBER_SOCIAL_URL = `${MEMBER_ME_URL}/social`;
export const MEMBER_DEVICES_URL = `${MEMBER_ME_URL}/devices`;
export const MEMBER_ACCESS_INFO_URL = `${MEMBER_ME_URL}/access-info`;
/** 개인정보 이용·제공 내역 통지의 거부 */
export const MEMBER_USAGE_NOTICE_URL = `${MEMBER_ME_URL}/usage-notice`;
/** 내 문의: 로그인해서 낸 1:1 문의 */
export const MEMBER_INQUIRIES_URL = `${MEMBER_ME_URL}/inquiries`;
export const MEMBER_UPLOAD_USAGE_URL = '/api/member/uploads/usage';
export const MEMBER_UPLOAD_IMAGES_URL = '/api/member/uploads/images';
export const MEMBER_UPLOAD_DOCUMENTS_URL = '/api/member/uploads/documents';

/** 사용량의 주소. 캐시의 키로도 사용한다 */
export function memberUploadUsageUrl(scope?: string): string {
  return scope === undefined
    ? MEMBER_UPLOAD_USAGE_URL
    : `${MEMBER_UPLOAD_USAGE_URL}?scope=${encodeURIComponent(scope)}`;
}
/** 회원 글 편집기의 설정: 이미지를 넣을 수 있는지, 한도, 동영상 출처 */
export const MEMBER_EDITOR_URL = '/api/member/editor';

/** 비활동 만료 시간(ms). 서버가 강제하는 값과 같다 */
export const MEMBER_IDLE_TIMEOUT = 60 * 60_000;

/** 로그인이 막힌 까닭: 비밀번호는 맞지만 활성 상태가 아니다 (403 `member-not-active`) */
export function inactiveStatusOf(error: unknown): Exclude<MemberStatus, 'ACTIVE'> | null {
  if (!hasProblemCode(error, 'member-not-active')) return null;
  const status = (error.problem as { memberStatus?: unknown }).memberStatus;
  return status === 'APPROVAL_PENDING' || status === 'SUSPENDED' || status === 'GUARDIAN_REQUIRED'
    ? status
    : null;
}

/**
 * "만 14세 미만 확인됨" 계정의 로그인(403 `member-not-active`, `memberStatus: GUARDIAN_REQUIRED`)이 함께 싣는 값:
 * 보호자 동의의 기한과 이 사이트가 보호자 동의를 받을 수 있는지. 그런 응답이 아니면 null
 */
export function guardianRequiredOf(
  error: unknown,
): { deadline: string | null; available: boolean } | null {
  if (
    inactiveStatusOf(error) !== 'GUARDIAN_REQUIRED' ||
    !hasProblemCode(error, 'member-not-active')
  ) {
    return null;
  }
  const problem = error.problem as {
    guardianDeadline?: unknown;
    guardianConsentAvailable?: unknown;
  };
  return {
    deadline: typeof problem.guardianDeadline === 'string' ? problem.guardianDeadline : null,
    available: problem.guardianConsentAvailable === true,
  };
}

/** 정지된 회원의 로그인이 함께 싣는 값: 탈퇴·자기 글 삭제를 열었는지, 복원 뒤 본인 확인이 필요한 정지인지 */
export interface SuspendedLogin {
  selfService: boolean;
  identityCheck: boolean;
}

/** 정지된 회원의 로그인(403 `member-not-active`, `memberStatus: SUSPENDED`)이 함께 싣는 값. 그런 응답이 아니면 null */
export function suspendedLoginOf(error: unknown): SuspendedLogin | null {
  if (inactiveStatusOf(error) !== 'SUSPENDED' || !hasProblemCode(error, 'member-not-active')) {
    return null;
  }
  const problem = error.problem as { selfServiceAvailable?: unknown; identityCheck?: unknown };
  return {
    selfService: problem.selfServiceAvailable === true,
    identityCheck: problem.identityCheck === true,
  };
}

/** 한 번 더 확인하고 하려는 일 */
export type MemberSecondCheckAction =
  'TWO_STEP_ENABLE' | 'TWO_STEP_DISABLE' | 'PASSKEY_REGISTER' | 'EMAIL_CHANGE' | 'WITHDRAW';

/**
 * 본인임을 확인한 것: 지금 비밀번호, 또는 비밀번호를 확인한 뒤에 받은 코드나 패스키의 서명(그때는 비밀번호를 다시 보내지 않는다).
 */
export type MemberIdentityProof =
  { currentPassword: string } | { code: string } | { credential: PublicKeyCredentialJson };

/**
 * 2단계 로그인을 사용하는 회원의 로그인: 비밀번호나 소셜 계정은 맞고 한 번 더 확인해야 한다 (403 `two-step-required`).
 * 두 번째 확인에 쓸 수 있는 방법(`passkey`, `email-code`)을 준다. 그런 응답이 아니면 null
 */
export function twoStepMethodsOf(error: unknown): string[] | null {
  if (!hasProblemCode(error, 'two-step-required')) return null;
  const { methods } = error.problem as { methods?: unknown };
  return Array.isArray(methods) ? methods.filter((method) => typeof method === 'string') : [];
}

/** 정지된 회원의 화면을 쓸 수 있는 시간이 지났거나 그 사이 정지가 풀렸다 (401 `suspended-login-again`) */
export function isSuspendedLoginAgain(error: unknown): error is ApiError {
  return hasProblemCode(error, 'suspended-login-again');
}

/**
 * 로그인한 세션에서 지금 비밀번호를 한도(5번)만큼 틀려 서버가 그 세션을 끝냈다 (401 `self-check-limit`).
 * 로그인 잠금과 따로 센다: 로그인은 잠기지 않고 다시 로그인하면 된다. 그 전의 틀린 확인은 400 `currentPassword`다
 */
export function isSelfCheckLimit(error: unknown): error is ApiError {
  return hasProblemCode(error, 'self-check-limit');
}

/** 서버의 세션 값으로 "서버가 아는 마지막 활동 시각"을 이 기기의 시계(ms)로 옮긴다 (`useSessionTimeout`의 `syncedActivityAt`) */
export function memberActivityAt(clock: MemberSessionClock, receivedAt: number): number {
  const remaining = Date.parse(clock.idleExpiresAt) - Date.parse(clock.now);
  return receivedAt + remaining - MEMBER_IDLE_TIMEOUT;
}

/**
 * 회원 API. 모두 CSRF 헤더가 필요하다(클라이언트가 붙인다). 화면은 계정이 있는지 알려 주지 않는 응답
 * (가입 코드·재설정·이메일 변경의 204)을 그대로 "메일을 확인하세요"로 안내한다.
 */
export function createMemberApi(client: ApiClient = api) {
  const auth = (path: string) => `${MEMBER_AUTH_URL}${path}`;
  const me = (path = '') => `${MEMBER_ME_URL}${path}`;
  /** 로그인하는 호출은 모두 이것을 거친다: 앞서 이 탭을 쓰던 다른 회원의 작성분을 지운다 */
  const loggedIn = async (response: Promise<MemberMe>): Promise<MemberMe> => {
    const member = await response;
    clearDraftsOfOtherMembers(member.id);
    return member;
  };
  return {
    signupOptions: () => client.get<MemberSignupOptions>(MEMBER_SIGNUP_OPTIONS_URL),
    /**
     * 가입의 첫 단계: 그 주소로 6자리 코드를 보낸다(10분, 이 브라우저에서만 쓴다). 이미 가입된 주소여도 204다(그 주소로 안내만 간다).
     * 다시 부르면 앞 코드는 쓸 수 없다. 가입을 받지 않으면 403 `signup-closed`, 한 주소에 잦으면 429
     */
    requestSignupCode: (email: string, locale?: string) =>
      client.post<undefined>(auth('/signup/code'), {
        email,
        ...(locale === undefined ? {} : { locale }),
      }),
    /**
     * 가입의 둘째 단계. 맞으면 확인한 주소와 가입을 마쳐야 하는 기한(30분, `expiresInSeconds`)·남은 연장 수가 온다.
     * 틀리면 400 `code-invalid`(`attemptsLeft`), 쓸 수 있는 코드가 없으면 400 `code-expired`
     */
    verifySignupCode: (code: string) =>
      client.post<MemberSignupCodeVerified>(auth('/signup/code/verify'), { code }),
    /**
     * 가입 코드의 기한을 지금부터 10분으로 늘린다(같은 코드, 코드 하나에 10번, 처음부터 100분까지).
     * 더 늘릴 수 없으면 409 `code-extension-limit`, 쓸 수 있는 코드가 없으면 400 `code-expired`
     */
    extendSignupCode: () => client.post<MemberCodeExtension>(auth('/signup/code/extend')),
    /**
     * 코드를 맞힌 뒤 가입을 마쳐야 하는 기한을 지금부터 30분으로 늘린다(10번까지, 맞힌 때부터 300분까지).
     * 더 늘릴 수 없으면 409 `code-extension-limit`, 확인된 상태가 없거나 지났으면 409 `verification-required`
     */
    extendSignup: () => client.post<MemberCodeExtension>(auth('/signup/extend')),
    /**
     * 가입의 마지막 단계(이메일은 코드로 확인한 것). 확인하지 않았거나 기한이 지났으면 409 `verification-required`,
     * 그사이 그 주소의 계정이 생겼으면 409 `email-taken`, 만 14세 미만 403 `under-14-not-allowed`. 자동으로 로그인되지 않는다
     */
    signup: (request: MemberSignupRequest) =>
      client.post<MemberSignupResult>(auth('/signup'), request),
    /**
     * 실패는 사유와 관계없이 401 `login-failed`, 활성 상태가 아니면 403 `member-not-active`, 2단계 로그인을 사용하는
     * 회원이면 403 `two-step-required`(`twoStepMethodsOf`). `keepLogin`이면 "로그인 유지" 쿠키도 온다(기본 꺼짐)
     */
    login: (email: string, password: string, keepLogin = false) =>
      loggedIn(client.post<MemberMe>(auth('/login'), { email, password, keepLogin })),
    logout: async () => {
      await client.post<undefined>(auth('/logout'));
      clearMemberDrafts();
    },
    /**
     * 이 브라우저가 로그인의 두 번째 확인을 기다리는 중이면 그 상태, 아니면 undefined(204).
     * 새로 고친 로그인 화면이 코드를 다시 보내지 않고 이어 간다
     */
    twoStepStatus: () => client.get<MemberTwoStepStatus | undefined>(auth('/two-step')),
    /**
     * 두 번째 확인에 쓸 6자리 코드를 가입한 이메일로 보낸다. 앞 코드는 쓸 수 없다. 처음부터 다시 로그인해야 하면
     * 401 `two-step-expired`·`two-step-locked`(아래도 같다), 그 주소로 메일이 잦으면 429
     */
    sendTwoStepCode: () => client.post<MemberTwoStepCode>(auth('/two-step/email-code')),
    /** 코드로 두 번째 확인을 하고 로그인한다. 틀린 코드의 실패는 `verifySignupCode`와 같다. 한도만큼 틀리면 401 `two-step-locked` */
    verifyTwoStepCode: (code: string) =>
      client.post<MemberMe>(auth('/two-step/email-code/verify'), { code }),
    /** 그 코드의 기한을 늘린다. 응답과 실패는 `extendSignupCode`와 같다 */
    extendTwoStepCode: () => client.post<MemberCodeExtension>(auth('/two-step/email-code/extend')),
    /** 그 회원의 패스키로 두 번째 확인을 하고 로그인한다. 확인하지 못하면 401 `login-failed`, 창을 닫으면 `WebAuthnError` */
    verifyTwoStepPasskey: async () => {
      const { publicKey } = await client.post<{ publicKey: PublicKeyOptionsJson }>(
        auth('/two-step/passkey/options'),
      );
      const credential = await getPasskey(publicKey);
      return client.post<MemberMe>(auth('/two-step/passkey/verify'), { credential });
    },
    /**
     * 이용이 정지된 회원이 쓴 글(기능별 한 쪽). 기능을 주면 그 기능의 그 쪽만 온다. 로그인이 `selfServiceAvailable`로 실패한
     * 브라우저만 15분 동안 쓸 수 있고, 아니면 401 `suspended-login-again`이다(아래 둘도 같다)
     */
    suspendedContent: (handler?: string, page = 1) =>
      client.get<MemberSuspendedContent>(
        handler === undefined
          ? `${MEMBER_SUSPENDED_URL}/content`
          : `${MEMBER_SUSPENDED_URL}/content?handler=${encodeURIComponent(handler)}&page=${String(page)}`,
        { notifyUnauthorized: false },
      ),
    /** 자기 글 하나를 지운다. 이미 없는 글이면 404 */
    deleteSuspendedContent: (handler: string, id: number) =>
      client.delete<undefined>(
        `${MEMBER_SUSPENDED_URL}/content/${encodeURIComponent(handler)}/${String(id)}`,
        { notifyUnauthorized: false },
      ),
    /** 이용이 정지된 회원의 탈퇴 화면에 표시할 기능의 안내 */
    suspendedWithdrawalNotices: () =>
      client.get<MemberWithdrawalNotice[]>(`${MEMBER_SUSPENDED_URL}/withdrawal-notices`, {
        notifyUnauthorized: false,
      }),
    /** `contentChoice`에는 기본값이 없다: 화면이 고르게 한다 */
    withdrawSuspended: (contentChoice: MemberContentChoice) =>
      client.post<undefined>(
        `${MEMBER_SUSPENDED_URL}/withdrawal`,
        { contentChoice },
        { notifyUnauthorized: false },
      ),
    requestPasswordReset: (email: string) =>
      client.post<undefined>(auth('/password-reset/request'), { email }),
    /**
     * 재설정 링크를 쓸 수 있는지 본다(토큰을 쓰지 않는다). 쓸 수 있으면 기한, 쓸 수 없으면 까닭과 관계없이 404.
     * 화면은 새 비밀번호를 받기 전에 부른다
     */
    checkPasswordReset: (token: string) =>
      client.post<MemberResetCheck>(auth('/password-reset/check'), { token }),
    /** 쓸 수 없는 링크 404, 규칙을 어긴 비밀번호 400 `password`(같은 링크로 다시 보낼 수 있다) */
    confirmPasswordReset: (token: string, password: string) =>
      client.post<undefined>(auth('/password-reset/confirm'), { token, password }),
    checkInvite: (token: string) => client.post<MemberInviteView>(auth('/invite/check'), { token }),
    acceptInvite: (request: MemberInviteAcceptRequest) =>
      client.post<undefined>(auth('/invite/accept'), request),
    /**
     * 통지 메일의 "받지 않기" 링크가 지금 거부한 상태인지. 읽기만 한다.
     * 쓸 수 없는 링크(기한 지남, 고친 링크, 탈퇴한 회원)는 모두 404, 사이트가 통지 대상이 아니면 409
     */
    checkUsageNoticeLink: (token: string) =>
      client.post<MemberUsageNoticeLinkState>(auth('/usage-notice/check'), { token }),
    /** 링크로 받지 않기(`refuse: true`)나 다시 받기를 고른다. 같은 선택을 다시 해도 결과가 같다 */
    chooseUsageNoticeLink: (token: string, refuse: boolean) =>
      client.post<MemberUsageNoticeLinkState>(auth('/usage-notice/choose'), { token, refuse }),
    /**
     * 보호자(법정대리인)의 휴대폰 본인인증을 시작한다. 보호자가 확인 문구를 체크했을 때만 부른다.
     * 가입(`SIGNUP`)은 아동의 정보를 받기 전에, 되살리기(`RESTORE`)는 "만 14세 미만 확인됨" 계정이 이 브라우저에서 로그인을 시도한 뒤에 한다.
     * 결과는 이 브라우저에 묶여 10분 안에 한 번만 보낼 수 있다
     */
    startGuardian: (purpose: GuardianPurpose, provider: string, statementVersion: string) =>
      client.post<MemberIdentityStart>(auth('/guardian/start'), {
        purpose,
        provider,
        statementVersion,
      }),
    /**
     * 보호자의 본인인증 결과를 보낸다. 성인이 아니면 400(`response`), 시작한 요청이 없으면 400(`request`).
     * 가입이면 동의가 이 브라우저에 30분 묶이고(`validUntil`), 되살리기면 계정이 활성이 된다(`status`)
     */
    verifyGuardian: (
      purpose: GuardianPurpose,
      provider: string,
      response: Record<string, string>,
    ) =>
      client.post<MemberGuardianResult>(auth('/guardian/verify'), { purpose, provider, response }),

    me: () => client.get<MemberMe>(me()),
    updateMe: (request: MemberProfileRequest) => client.put<MemberMe>(me(), request),
    /** 활동 신호. 사용자의 입력이 있었을 때와 만료 경고의 [계속 이용]에서만 부른다 */
    keepAlive: () => client.post<MemberSessionClock>(me('/keepalive')),
    /** 다른 기기의 세션은 끝난다 */
    changePassword: (currentPassword: string, newPassword: string) =>
      client.post<undefined>(me('/password'), { currentPassword, newPassword }),
    /**
     * 새 주소로 6자리 코드가 간다(이미 가입된 주소여도 204). 코드를 넣기 전에는 이메일이 바뀌지 않는다.
     * 2단계 로그인을 켠 회원이 비밀번호만 보내면 403 `second-check-required`
     */
    requestEmailChange: (identity: MemberIdentityProof, newEmail: string) =>
      client.post<undefined>(me('/email'), { ...identity, newEmail }),
    /**
     * 새 주소로 받은 코드를 보내 이메일을 바꾼다. 바뀌면 그 회원의 세션이 모두 끝난다: 새 이메일로 다시 로그인한다.
     * 틀리면 400 `code-invalid`, 쓸 수 있는 코드가 없으면 400 `code-expired`, 그사이 그 주소의 계정이 생겼으면 409 `email-taken`
     */
    confirmEmailChange: (code: string) => client.post<undefined>(me('/email/confirm'), { code }),
    /** 이메일 변경 코드의 기한을 늘린다. 응답과 실패는 `extendSignupCode`와 같다 */
    extendEmailChangeCode: () => client.post<MemberCodeExtension>(me('/email/extend')),
    /**
     * 로그인 수단을 바꾸기 전에 지금 비밀번호를 확인하고 지금 이메일로 6자리 코드를 받는다: 2단계 로그인을 켜거나 끌 때, 2단계
     * 로그인을 켠 회원이 패스키를 등록하거나 이메일을 변경할 때. 코드는 그 일(`action`)에만 쓸 수 있다
     */
    requestSecondCheck: (currentPassword: string, action: MemberSecondCheckAction) =>
      client.post<undefined>(me('/two-step/code'), { currentPassword, action }),
    /** 받은 코드의 기한을 늘린다. 응답과 실패는 `extendSignupCode`와 같다 */
    extendSecondCheck: (action: MemberSecondCheckAction) =>
      client.post<MemberCodeExtension>(me('/two-step/extend'), { action }),
    /**
     * 코드 대신 등록한 패스키로 확인한다. 지금 비밀번호를 확인하고 브라우저의 패스키 창을 띄운다. 돌려준 값을 그 일의 요청에
     * 넣는다. 2단계 로그인을 켤 때는 쓸 수 없다. 창을 닫으면 `WebAuthnError`다
     */
    signSecondCheck: async (
      currentPassword: string,
      action: MemberSecondCheckAction,
    ): Promise<MemberIdentityProof> => {
      const { publicKey } = await client.post<{ publicKey: PublicKeyOptionsJson }>(
        me('/two-step/passkey/options'),
        { currentPassword, action },
      );
      return { credential: await getPasskey(publicKey) };
    },
    /**
     * 한 번 더 확인한 것으로 2단계 로그인을 켜거나 끈다. 켤 때는 코드만 된다. 켜면 다른 기기의 세션과 모든 기기의 로그인 유지가
     * 끝난다. 코드의 실패는 `verifySignupCode`와 같다
     */
    confirmTwoStepSetting: (identity: MemberIdentityProof, enabled: boolean) =>
      client.post<MemberMe>(me('/two-step/confirm'), { ...identity, enabled }),
    /** 만 14세가 되기 전의 아동 회원은 403 `guardian-consent-required`: 보호자와 함께 `startGuardianConsent`로 동의한다 */
    agree: (item: string) => client.put<MemberMe>(me(`/consents/${encodeURIComponent(item)}`)),
    /** 만 14세가 되기 전의 아동 회원이 선택 항목에 동의하려고 보호자의 본인인증을 시작한다 */
    startGuardianConsent: (item: string, provider: string, statementVersion: string) =>
      client.post<MemberIdentityStart>(me('/guardian/start'), { item, provider, statementVersion }),
    /** 보호자의 본인인증 결과로 시작할 때 고른 항목에 동의한다. 성인이 아니면 400 */
    finishGuardianConsent: (provider: string, response: Record<string, string>) =>
      client.post<MemberMe>(me('/guardian/consent'), { provider, response }),
    /** 아동 가입 회원이 "만 14세가 되었습니다"로 바꾼다(그 뒤의 동의는 본인이 한다). 아동 가입이 아니거나 이미 바꿨으면 409 */
    turned14: () => client.post<MemberMe>(me('/turned-14')),
    /** 민감정보 동의를 철회하면 그 칸이 바로 비워진다 */
    withdrawConsent: (item: string) =>
      client.delete<MemberMe>(me(`/consents/${encodeURIComponent(item)}`)),
    /**
     * 바뀐 이용약관에 다시 동의한다. `version`은 화면이 보여 준 버전이다. 그사이 새 버전이 시행됐으면 409 `terms-changed`:
     * 내 정보를 다시 읽어 새 버전으로 다시 묻는다
     */
    agreeTerms: (version: number) => client.post<MemberMe>(me('/terms-agreement'), { version }),
    acknowledgePolicy: () => client.post<MemberMe>(me('/policy-acknowledgement')),
    /** `version`은 화면이 읽은 내 정보의 버전. 다른 곳에서 먼저 바꿨으면 409 `conflict` */
    updateExtension: (key: string, value: MemberExtensionValue, version: number) =>
      client.put<MemberMe>(
        me(`/extensions/${encodeURIComponent(key)}?version=${String(version)}`),
        value,
      ),
    /** 탈퇴 화면에 표시할 기능의 안내: 선택과 관계없이 남는 것과 그 이유 등 */
    withdrawalNotices: () => client.get<MemberWithdrawalNotice[]>(me('/withdrawal-notices')),
    /**
     * `contentChoice`에는 기본값이 없다: 화면이 고르게 한다. 2단계 로그인을 켠 회원이 비밀번호만 보내면 403
     * `second-check-required`
     */
    withdraw: async (identity: MemberIdentityProof, contentChoice: MemberContentChoice) => {
      await client.post<undefined>(me('/withdrawal'), { ...identity, contentChoice });
      clearMemberDrafts();
    },

    /**
     * 패스키로 로그인한다(이메일 없이 시작한다). 브라우저의 패스키 창을 띄운다.
     * 실패는 401 `login-failed`, 창을 닫으면 `WebAuthnError`다.
     */
    loginWithPasskey: async (keepLogin = false) => {
      const { publicKey } = await client.post<{ publicKey: PublicKeyOptionsJson }>(
        auth('/passkey/options'),
      );
      const credential = await getPasskey(publicKey);
      return loggedIn(client.post<MemberMe>(auth('/passkey/verify'), { credential, keepLogin }));
    },
    passkeys: () => client.get<MemberPasskey[]>(MEMBER_PASSKEYS_URL),
    /**
     * 패스키 등록의 옵션을 받는다. 지금 비밀번호가 틀리면 400 `currentPassword`, 회원마다 5개까지(넘으면 409),
     * 2단계 로그인을 켠 회원이 비밀번호만 보내면 403 `second-check-required`. 옵션은 5분 동안 한 번 쓸 수 있다
     */
    passkeyRegistration: async (identity: MemberIdentityProof): Promise<PublicKeyOptionsJson> =>
      (
        await client.post<{ publicKey: PublicKeyOptionsJson }>(
          `${MEMBER_PASSKEYS_URL}/options`,
          identity,
        )
      ).publicKey,
    /**
     * 받은 옵션으로 브라우저의 패스키 창을 띄우고 등록한다. 창을 닫으면(`WebAuthnError`) 같은 옵션으로 다시 할 수 있다. 서버의
     * 검증 실패는 400 `credential`: 옵션부터 다시 받는다
     */
    createPasskey: async (publicKey: PublicKeyOptionsJson, name?: string) => {
      const credential: PublicKeyCredentialJson = await createPasskey(publicKey);
      const request: MemberPasskeyRegisterRequest = {
        credential,
        ...(name === undefined || name === '' ? {} : { name }),
      };
      return client.post<MemberPasskey[]>(MEMBER_PASSKEYS_URL, request);
    },
    deletePasskey: (id: number) => client.delete<undefined>(`${MEMBER_PASSKEYS_URL}/${id}`),

    /** "로그인 유지"를 켠 기기(최근에 쓴 순서). 이 브라우저의 것은 `current`가 참이다 */
    devices: () => client.get<MemberKeepLoginDevice[]>(MEMBER_DEVICES_URL),
    /** 내 개인정보의 제3자 제공 현황과 열람 요구에 답변할 때 넣는 안내 문구 */
    accessInfo: () => client.get<MemberAccessInfo>(MEMBER_ACCESS_INFO_URL),
    /** 사이트가 개인정보 이용·제공 내역 통지 대상인지와 내가 거부했는지 */
    usageNotice: () => client.get<MemberUsageNoticeState>(MEMBER_USAGE_NOTICE_URL),
    /** 통지를 받지 않겠다고(`refuse: true`) 또는 다시 받겠다고 밝힌다 */
    chooseUsageNotice: (refuse: boolean) =>
      client.put<MemberUsageNoticeState>(MEMBER_USAGE_NOTICE_URL, { refuse }),
    /** 기기 하나의 로그인 유지를 끊는다. 그 기기의 로그인도 끝난다(이 브라우저의 것이면 지금 로그인은 남는다) */
    endDevice: (id: number) => client.delete<undefined>(`${MEMBER_DEVICES_URL}/${id}`),
    /** 모든 기기의 로그인 유지를 끊는다. 다른 기기의 로그인도 끝나고 지금 로그인은 남는다 */
    endAllDevices: () => client.delete<undefined>(MEMBER_DEVICES_URL),

    /** 이 사이트가 쓰는 소셜 제공자. 비었으면 버튼을 그리지 않는다 */
    socialProviders: () => client.get<string[]>(MEMBER_SOCIAL_PROVIDERS_URL),
    /** 소셜 로그인을 시작한다: 제공자의 인가 주소를 받는다. 화면이 그 주소로 이동한다 */
    startSocialLogin: (provider: string, keepLogin = false) =>
      client.post<MemberSocialStart>(auth(`/social/${encodeURIComponent(provider)}/start`), {
        keepLogin,
      }),
    /**
     * 로그인한 회원의 계정 연결을 시작한다. **지금 비밀번호를 다시 받는다**(틀리면 400 `currentPassword`이고
     * 이 세션의 본인 확인 시도로 센다): 켜 둔 세션만으로 남의 소셜 계정을 붙이지 못하게 한다
     */
    startSocialLink: (provider: string, currentPassword: string) =>
      client.post<MemberSocialStart>(`${MEMBER_SOCIAL_URL}/${encodeURIComponent(provider)}/start`, {
        currentPassword,
      }),
    /** 연결된 회원이 없으면 404 `social-not-linked`(계정을 만들지 않는다) */
    socialLogin: (provider: string, code: string, state: string) =>
      loggedIn(
        client.post<MemberMe>(auth(`/social/${encodeURIComponent(provider)}/callback`), {
          code,
          state,
        }),
      ),
    social: () => client.get<MemberSocialState>(MEMBER_SOCIAL_URL),
    /** 이미 다른 회원에 연결된 계정이면 409 `social-already-linked` */
    linkSocial: (provider: string, code: string, state: string) =>
      client.post<MemberSocialState>(
        `${MEMBER_SOCIAL_URL}/${encodeURIComponent(provider)}/callback`,
        { code, state },
      ),
    unlinkSocial: (provider: string) =>
      client.delete<undefined>(`${MEMBER_SOCIAL_URL}/${encodeURIComponent(provider)}`),

    identity: () => client.get<MemberIdentityState>(MEMBER_IDENTITY_URL),
    /** 본인인증을 시작한다. 결과는 이 요청에 묶인다(10분, 한 번). 없는 업체 404 */
    startIdentity: (provider: string) =>
      client.post<MemberIdentityStart>(`${MEMBER_IDENTITY_URL}/start`, { provider }),
    /**
     * 업체가 돌려준 값을 풀지 않고 그대로 보낸다. 시작하지 않았거나 기한이 지났거나 이미 쓴 요청이면 400 `request`,
     * 검증 실패 400 `response`(둘 다 시작부터 다시 한다), 같은 사람이 다른 계정으로 인증했으면 409 `identity-duplicate`
     */
    verifyIdentity: (provider: string, response: Record<string, string>) =>
      client.post<MemberIdentityState>(MEMBER_IDENTITY_URL, { provider, response }),

    /** 내 문의 목록(최근 것부터) */
    inquiries: () => client.get<MemberInquirySummary[]>(MEMBER_INQUIRIES_URL),
    /** 내 문의 하나: 질문과 답변. 다른 사람의 문의면 404 */
    inquiry: (id: number) => client.get<InquiryView>(`${MEMBER_INQUIRIES_URL}/${id}`),

    /** 사용량과 한도. `scope`(예: `club:12`)를 주면 그 단체의 용량이고, 올릴 수 없는 단체면 403 */
    uploadUsage: (scope?: string) => client.get<MemberUploadUsage>(memberUploadUsageUrl(scope)),
    /**
     * 문서를 올린다. 거부의 `code`는 관리자의 첨부와 같고, 총 용량을 넘으면 413 `upload-quota-exceeded`, 회원의 문서 업로드를 켜지 않은
     * 사이트는 404다.
     */
    uploadDocument: (file: File, scope?: string, signal?: AbortSignal) => {
      const form = new FormData();
      form.set('file', file);
      if (scope !== undefined) form.set('scope', scope);
      return client.post<MemberUploadedDocument>(
        MEMBER_UPLOAD_DOCUMENTS_URL,
        form,
        signal === undefined ? {} : { signal },
      );
    },
    /**
     * 이미지를 올린다. 거부의 `code`는 관리자의 이미지 올리기와 같고, 회원당 총 용량을 넘으면 413 `upload-quota-exceeded`,
     * 업로드를 켜지 않은 사이트는 404다.
     */
    uploadImage: (
      file: File,
      slot: string,
      defaultAlt?: string,
      signal?: AbortSignal,
      scope?: string,
    ) => {
      const form = new FormData();
      form.set('file', file);
      form.set('slot', slot);
      if (defaultAlt !== undefined && defaultAlt !== '') form.set('defaultAlt', defaultAlt);
      if (scope !== undefined) form.set('scope', scope);
      return client.post<MemberUploadedImage>(
        MEMBER_UPLOAD_IMAGES_URL,
        form,
        signal === undefined ? {} : { signal },
      );
    },
    editorSettings: () => client.get<MemberEditorSettings>(MEMBER_EDITOR_URL),
    /** 자기가 올린 이미지를 편집기에 보일 임시 주소. 남의 이미지는 404 */
    imageSource: (fileId: string, signal: AbortSignal) =>
      client.get<MemberImageSource>(
        `${MEMBER_UPLOAD_IMAGES_URL}/${encodeURIComponent(fileId)}/source`,
        { signal },
      ),
  };
}

export type MemberApi = ReturnType<typeof createMemberApi>;

/**
 * 지금 비밀번호를 다시 받는 호출(비밀번호·이메일 변경, 탈퇴, 패스키 등록, 소셜 연결, 그 앞의 한 번 더 확인)을 지켜본다.
 * 서버가 세션을 끝냈으면(`isSelfCheckLimit`) `ended`를 부르고 오류는 그대로 던진다. 다른 호출은 그대로다.
 */
export function watchSelfCheck(memberApi: MemberApi, ended: (error: ApiError) => void): MemberApi {
  const watch =
    <Args extends unknown[], Result>(call: (...args: Args) => Promise<Result>) =>
    async (...args: Args): Promise<Result> => {
      try {
        return await call(...args);
      } catch (error) {
        if (isSelfCheckLimit(error)) ended(error);
        throw error;
      }
    };
  return {
    ...memberApi,
    changePassword: watch(memberApi.changePassword),
    requestEmailChange: watch(memberApi.requestEmailChange),
    withdraw: watch(memberApi.withdraw),
    passkeyRegistration: watch(memberApi.passkeyRegistration),
    startSocialLink: watch(memberApi.startSocialLink),
    requestSecondCheck: watch(memberApi.requestSecondCheck),
    signSecondCheck: watch(memberApi.signSecondCheck),
  };
}
