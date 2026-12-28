import { type ApiClient, api } from '../../api/client.ts';
import type {
  AdminMe,
  AdminPasskey,
  AdminSession,
  DeviceLink,
  LoginRecord,
  PageResponse,
  PasskeyOptionsResponse,
  RecoveryCodeStatus,
  RecoveryCodesResponse,
  RecoveryExtension,
  RecoveryRegisterResponse,
  RecoverySession,
  SetupOptionsResponse,
  SetupRegisterResponse,
  TerminatedSessionsResponse,
} from '../../api/types.ts';
import { createPasskey, getPasskey } from './webauthn.ts';

export const ME_URL = '/api/admin/auth/me';
export const PASSKEYS_URL = '/api/admin/me/passkeys';
export const RECOVERY_CODES_URL = '/api/admin/me/recovery-codes';
export const LOGIN_HISTORY_URL = '/api/admin/me/login-history';
const RECOVERY_URL = '/api/admin/auth/recovery';

/** 로그인 전 화면의 요청: 401을 "세션이 끝났다"로 알리지 않고, 재인증 창도 띄우지 않는다 */
const ANONYMOUS = { notifyUnauthorized: false, reauth: false } as const;

/** 링크로 패스키를 등록하는 흐름의 주소. 초대·재설정 링크와 기기 추가 링크가 같은 화면을 쓴다 */
export interface LinkEndpoints {
  options: string;
  register: string;
}

export const SETUP_ENDPOINTS: LinkEndpoints = {
  options: '/api/admin/setup/options',
  register: '/api/admin/setup/register',
};

/** 기기 추가 링크(`<관리자 주소>/device#<토큰>`)로 새 기기의 패스키를 등록하는 주소 */
export const DEVICE_ENDPOINTS: LinkEndpoints = {
  options: '/api/admin/device/options',
  register: '/api/admin/device/register',
};

export interface LinkRegistration {
  token: string;
  /** 패스키에 붙일 이름 */
  name: string;
  /** 계정에 이메일이 없을 때만 보낸다 */
  email?: string;
}

/**
 * 관리자 인증 API. 패스키 호출(WebAuthn)까지 묶어 화면이 한 번에 부르게 한다.
 * 토큰, challenge, 패스키 응답은 변수로만 지나가고 어디에도 남기지 않는다.
 */
export function createAuthApi(client: ApiClient = api) {
  return {
    /** 현재 사용자. 로그인하지 않았으면 401로 던진다(세션 종료로 알리지 않는다) */
    me: (signal?: AbortSignal) =>
      client.get<AdminMe>(ME_URL, { ...ANONYMOUS, ...(signal === undefined ? {} : { signal }) }),

    /**
     * 패스키로 로그인한다. 실패는 사유와 관계없이 401 `login-failed`이고, 보낸 패스키가 관리자로 등록되어 있지 않을 때만
     * `unknownCredential: true`가 붙는다(`isUnknownCredential`)
     */
    async login(): Promise<AdminMe> {
      const { publicKey } = await client.post<PasskeyOptionsResponse>(
        '/api/admin/auth/login/options',
        undefined,
        ANONYMOUS,
      );
      const credential = await getPasskey(publicKey);
      return client.post<AdminMe>('/api/admin/auth/login/verify', { credential }, ANONYMOUS);
    },

    /** 패스키로 다시 인증한다. 5분 동안 재인증이 필요한 작업을 할 수 있다. 실패는 403 `reauth-failed` */
    async reauth(): Promise<AdminSession> {
      const { publicKey } = await client.post<PasskeyOptionsResponse>(
        '/api/admin/auth/reauth/options',
        undefined,
        { reauth: false },
      );
      const credential = await getPasskey(publicKey);
      return client.post<AdminSession>(
        '/api/admin/auth/reauth/verify',
        { credential },
        { reauth: false },
      );
    },

    logout: () => client.post<undefined>('/api/admin/auth/logout', undefined, ANONYMOUS),

    /** 활동 신호. 갱신된 세션 값을 돌려준다 */
    keepalive: () => client.post<AdminSession>('/api/admin/auth/keepalive'),

    /** 링크를 확인한다. 쓸 수 없는 링크는 404 */
    linkOptions: (endpoints: LinkEndpoints, token: string) =>
      client.post<SetupOptionsResponse>(endpoints.options, { token }, ANONYMOUS),

    /**
     * 링크로 패스키를 등록한다. challenge는 5분만 유효하므로, 이름을 적는 동안 낡지 않게 옵션을 새로 받아 바로 등록한다.
     * 응답에 복구 코드가 한 번만 실릴 수 있다.
     */
    async linkRegister(
      endpoints: LinkEndpoints,
      registration: LinkRegistration,
    ): Promise<SetupRegisterResponse> {
      const { publicKey } = await client.post<SetupOptionsResponse>(
        endpoints.options,
        { token: registration.token },
        ANONYMOUS,
      );
      const credential = await createPasskey(publicKey);
      const response = await client.post<SetupRegisterResponse | undefined>(
        endpoints.register,
        { ...registration, credential },
        ANONYMOUS,
      );
      // 복구 코드를 주지 않는 흐름(기기 추가 링크)은 본문이 없다
      return response ?? { recoveryCodes: [], emailVerificationSent: false };
    },

    passkeys: (signal?: AbortSignal) =>
      client.get<AdminPasskey[]>(PASSKEYS_URL, signal === undefined ? {} : { signal }),

    /** 지금 쓰는 기기에 패스키를 하나 더 만든다(재인증 필요) */
    async addPasskey(name: string): Promise<AdminPasskey> {
      const { publicKey } = await client.post<PasskeyOptionsResponse>(`${PASSKEYS_URL}/options`);
      const credential = await createPasskey(publicKey);
      return client.post<AdminPasskey>(`${PASSKEYS_URL}/register`, { name, credential });
    },

    renamePasskey: (id: number, name: string) =>
      client.patch<AdminPasskey>(`${PASSKEYS_URL}/${id}`, { name }),

    /** 패스키를 지운다. 마지막 패스키는 409 */
    deletePasskey: (id: number) => client.delete<undefined>(`${PASSKEYS_URL}/${id}`),

    suspendPasskey: (id: number) => client.post<AdminPasskey>(`${PASSKEYS_URL}/${id}/suspend`),

    resumePasskey: (id: number) => client.post<AdminPasskey>(`${PASSKEYS_URL}/${id}/resume`),

    /** 지금 세션만 남기고 내 다른 세션을 모두 끝낸다 */
    terminateOtherSessions: () =>
      client.post<TerminatedSessionsResponse>('/api/admin/me/sessions/terminate-others'),

    /** 다른 기기를 추가할 10분짜리 일회용 링크(재인증 필요). 다시 부르면 앞의 링크는 취소된다 */
    deviceLink: () => client.post<DeviceLink>('/api/admin/me/device-link'),

    recoveryCodeStatus: (signal?: AbortSignal) =>
      client.get<RecoveryCodeStatus>(RECOVERY_CODES_URL, signal === undefined ? {} : { signal }),

    /** 복구 코드를 다시 발급한다(재인증 필요). 이전 코드는 모두 무효가 되고 새 코드는 이 응답에만 실린다 */
    regenerateRecoveryCodes: () =>
      client.post<RecoveryCodesResponse>(`${RECOVERY_CODES_URL}/regenerate`),

    /** 이메일 변경을 요청한다(재인증 필요). 새 주소로 확인 메일이 가고, 링크를 눌러야 바뀐다 */
    changeEmail: (email: string) => client.post<undefined>('/api/admin/me/email', { email }),

    /** 내 로그인 기록(재인증 필요, 최신 순) */
    loginHistory: (page: number, size: number, signal?: AbortSignal) =>
      client.get<PageResponse<LoginRecord>>(
        `${LOGIN_HISTORY_URL}?page=${page}&size=${size}`,
        signal === undefined ? {} : { signal },
      ),

    /** 이메일 확인 링크의 토큰을 보낸다. 쓸 수 없는 링크는 404 */
    verifyEmail: (token: string) =>
      client.post<undefined>('/api/admin/auth/email/verify', { token }, ANONYMOUS),

    /**
     * 복구를 요청한다. 계정이 없거나 코드가 틀려도 같은 204다(메일을 보냈는지는 알 수 없다).
     * 메일 장애면 503 `recovery-mail-unavailable`, 너무 많이 틀렸으면 429
     */
    recoveryRequest: (username: string, code: string) =>
      client.post<undefined>(`${RECOVERY_URL}/request`, { username, code }, ANONYMOUS),

    /** 복구 확인 링크를 연다. 복구 코드가 사용 처리되고 이 브라우저에 15분짜리 제한 세션이 시작된다 */
    recoveryConfirm: (token: string) =>
      client.post<RecoverySession>(`${RECOVERY_URL}/confirm`, { token }, ANONYMOUS),

    /**
     * 제한 세션이 끝나는 시각을 지금부터 15분으로 늘린다(10번까지, 시작부터 165분까지).
     * 제한 세션이 없거나 끝났으면 401 `recovery-session-expired`, 더 늘릴 수 없으면 409 `recovery-extension-limit`
     */
    recoveryExtend: () =>
      client.post<RecoveryExtension>(`${RECOVERY_URL}/extend`, undefined, ANONYMOUS),

    /**
     * 제한 세션에서 새 패스키를 등록한다. 세션이 없거나 끝났으면 401 `recovery-session-expired`.
     * 등록하면 그 계정의 기존 패스키와 세션, 이전 복구 코드가 모두 무효가 되고 새 복구 코드가 이 응답에만 실린다.
     * 로그인은 되지 않는다(새 패스키로 로그인한다)
     */
    async recoveryRegister(name: string): Promise<RecoveryRegisterResponse> {
      const { publicKey } = await client.post<SetupOptionsResponse>(
        `${RECOVERY_URL}/options`,
        undefined,
        ANONYMOUS,
      );
      const credential = await createPasskey(publicKey);
      return client.post<RecoveryRegisterResponse>(
        `${RECOVERY_URL}/register`,
        { name, credential },
        ANONYMOUS,
      );
    },
  };
}

export type AuthApi = ReturnType<typeof createAuthApi>;
