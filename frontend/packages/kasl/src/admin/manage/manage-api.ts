import { useMemo } from 'react';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type {
  AccountCreateRequest,
  AccountRoleRequest,
  AccountUpdateRequest,
  AdminAccount,
  AdminRole,
  CountResponse,
  MenuCatalog,
  PageResponse,
  ReasonRequest,
  RoleSaveRequest,
  UnassignedMenu,
} from '../../api/types.ts';
import { useAuth } from '../auth/AuthProvider.tsx';

export const ACCOUNTS_URL = '/api/admin/accounts';
export const ACTIVE_SUPER_ADMIN_COUNT_URL = `${ACCOUNTS_URL}/super-admins/active-count`;
export const ROLES_URL = '/api/admin/roles';
export const ROLE_MENUS_URL = `${ROLES_URL}/menus`;
export const UNASSIGNED_MENUS_URL = '/api/admin/dashboard/unassigned-menus';

/**
 * 재인증이 필요한 조회의 쿼리 옵션. 실패해도 다시 부르지 않고, 창으로 돌아왔다고 다시 부르지도 않는다:
 * 재인증의 유효 시간(5분)이 지난 뒤 저절로 다시 부르면 사용자가 누르지 않은 재인증 창이 뜬다.
 */
export const REAUTH_QUERY = {
  retry: false,
  refetchOnWindowFocus: false,
  refetchOnReconnect: false,
} as const;

/** 계정 목록의 주소. 쿼리 키와 호출이 같은 주소를 쓴다 */
export function accountsUrl(q: string, page: number, size: number): string {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (q !== '') params.set('q', q);
  return `${ACCOUNTS_URL}?${params.toString()}`;
}

const withSignal = (signal?: AbortSignal): RequestOptions =>
  signal === undefined ? {} : { signal };

/**
 * 계정·역할 관리의 API (`/api/admin/accounts/**`, `/api/admin/roles/**`).
 * 계정·역할 API는 최고관리자 전용이고 조회까지 재인증이 필요하다. 변경은 모두 사유가 필수다.
 */
export function createManageApi(client: ApiClient) {
  const account = (id: number, action: string) => `${ACCOUNTS_URL}/${id}/${action}`;
  return {
    accounts: (q: string, page: number, size: number, signal?: AbortSignal) =>
      client.get<PageResponse<AdminAccount>>(accountsUrl(q, page, size), withSignal(signal)),
    account: (id: number, signal?: AbortSignal) =>
      client.get<AdminAccount>(`${ACCOUNTS_URL}/${id}`, withSignal(signal)),
    /** 사용 중인 최고관리자 계정의 수(1이면 한 명을 더 두라고 권한다) */
    activeSuperAdminCount: (signal?: AbortSignal) =>
      client.get<CountResponse>(ACTIVE_SUPER_ADMIN_COUNT_URL, withSignal(signal)),
    /** 계정을 만들고 초대 링크를 그 이메일로 보낸다 */
    createAccount: (body: AccountCreateRequest) => client.post<AdminAccount>(ACCOUNTS_URL, body),
    updateAccount: (id: number, body: AccountUpdateRequest) =>
      client.patch<AdminAccount>(`${ACCOUNTS_URL}/${id}`, body),
    /** 역할을 바꾼다. 그 계정의 세션이 모두 끝난다 */
    changeRole: (id: number, body: AccountRoleRequest) =>
      client.put<AdminAccount>(account(id, 'role'), body),
    suspend: (id: number, body: ReasonRequest) =>
      client.post<AdminAccount>(account(id, 'suspend'), body),
    resume: (id: number, body: ReasonRequest) =>
      client.post<AdminAccount>(account(id, 'resume'), body),
    resendInvite: (id: number, reason: string) =>
      client.post<AdminAccount>(account(id, 'invite/resend'), { reason }),
    /** 재설정 링크를 보낸다. 발급하는 즉시 그 계정의 패스키·복구 코드·세션이 무효가 된다 */
    issueResetLink: (id: number, reason: string) =>
      client.post<AdminAccount>(account(id, 'reset-link'), { reason }),
    revokeLinks: (id: number, reason: string) =>
      client.post<CountResponse>(account(id, 'links/revoke'), { reason }),
    terminateSessions: (id: number, reason: string) =>
      client.post<CountResponse>(account(id, 'sessions/terminate'), { reason }),

    roles: (signal?: AbortSignal) => client.get<AdminRole[]>(ROLES_URL, withSignal(signal)),
    role: (id: number, signal?: AbortSignal) =>
      client.get<AdminRole>(`${ROLES_URL}/${id}`, withSignal(signal)),
    /** 메뉴 × 동작 목록. `options`로 재인증 창을 띄우지 않고 물어볼 수 있다(대시보드 안내) */
    roleMenus: (options: RequestOptions = {}) => client.get<MenuCatalog>(ROLE_MENUS_URL, options),
    /** 역할에 배정되지 않은 메뉴(대시보드 안내). 최고관리자 전용이고 재인증이 필요 없다 */
    unassignedMenus: (signal?: AbortSignal) =>
      client.get<UnassignedMenu[]>(UNASSIGNED_MENUS_URL, withSignal(signal)),
    /** 메뉴를 "최고관리자만 씀"으로 표시하거나 푼다. 바뀐 메뉴 목록을 돌려준다 */
    markSuperAdminOnly: (key: string, superAdminOnly: boolean, reason: string) =>
      client.put<MenuCatalog>(`${ROLE_MENUS_URL}/${encodeURIComponent(key)}/super-admin-only`, {
        superAdminOnly,
        reason,
      }),
    createRole: (body: RoleSaveRequest) => client.post<AdminRole>(ROLES_URL, body),
    updateRole: (id: number, body: RoleSaveRequest) =>
      client.put<AdminRole>(`${ROLES_URL}/${id}`, body),
    /** 역할을 지운다. 사유는 본문으로 보낸다. 그 역할을 가진 계정이 있으면 409 */
    deleteRole: (id: number, reason: string) =>
      client.request<undefined>('DELETE', `${ROLES_URL}/${id}`, { reason }),
  };
}

export type ManageApi = ReturnType<typeof createManageApi>;

/** 이 화면의 API 클라이언트로 만든 관리 API. */
export function useManageApi(): ManageApi {
  const { client } = useAuth();
  return useMemo(() => createManageApi(client), [client]);
}
