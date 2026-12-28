import { useMemo } from 'react';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type {
  IpAccessCheckRequest,
  IpAccessCheckView,
  IpAccessStatusView,
  IpRuleRequest,
  IpRuleView,
  PageResponse,
} from '../../api/types.ts';
import { useAuth } from '../auth/AuthProvider.tsx';
import { listUrl } from '../content/list.tsx';

/** 최고관리자 전용 기능의 키 (`SuperAdminFeature.SECURITY_SETTINGS`) */
export const FEATURE_SECURITY = 'security-settings';
export const ACCESS_RULES_URL = '/api/admin/access-rules';
export const ACCESS_STATUS_URL = `${ACCESS_RULES_URL}/status`;
export const ACCESS_RULES_PATH = '/access-rules';
/** 지금 접속한 IP가 막히는 변경이라 저장하지 않았다는 오류의 `code` (409) */
export const SELF_LOCKOUT = 'ip-self-lockout';

export function accessRulesUrl(
  kind: string,
  includeExpired: boolean,
  page: number,
  size: number,
): string {
  return listUrl(
    ACCESS_RULES_URL,
    { page, size },
    { kind, includeExpired: includeExpired ? 'true' : undefined },
  );
}

const withSignal = (signal?: AbortSignal): RequestOptions =>
  signal === undefined ? {} : { signal };

/**
 * IP 접근 제어 API (`AccessRuleController`). 최고관리자 전용이고 조회까지 재인증이 필요하다.
 * 지금 접속한 IP가 막히는 변경은 서버가 409 `ip-self-lockout`으로 거부하고 저장하지 않는다.
 */
export function createAccessApi(client: ApiClient) {
  return {
    rules: (
      kind: string,
      includeExpired: boolean,
      page: number,
      size: number,
      signal?: AbortSignal,
    ) =>
      client.get<PageResponse<IpRuleView>>(
        accessRulesUrl(kind, includeExpired, page, size),
        withSignal(signal),
      ),
    status: (signal?: AbortSignal) =>
      client.get<IpAccessStatusView>(ACCESS_STATUS_URL, withSignal(signal)),
    addRule: (body: IpRuleRequest) => client.post<IpRuleView>(ACCESS_RULES_URL, body),
    /** 규칙을 지운다. 사유는 본문으로 보낸다 */
    removeRule: (id: number, reason: string) =>
      client.request<undefined>('DELETE', `${ACCESS_RULES_URL}/${id}`, { reason }),
    setDomesticOnly: (enabled: boolean, reason: string) =>
      client.put<IpAccessStatusView>(`${ACCESS_RULES_URL}/domestic-only`, { enabled, reason }),
    /** 저장하기 전에, 그 변경을 적용하면 지금 접속한 IP가 막히는지 본다 */
    check: (body: IpAccessCheckRequest) =>
      client.post<IpAccessCheckView>(`${ACCESS_RULES_URL}/check`, body),
  };
}

export type AccessApi = ReturnType<typeof createAccessApi>;

export function useAccessApi(): AccessApi {
  const { client } = useAuth();
  return useMemo(() => createAccessApi(client), [client]);
}
