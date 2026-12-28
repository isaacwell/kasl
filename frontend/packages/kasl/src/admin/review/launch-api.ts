import { useMemo } from 'react';
import type { ApiClient } from '../../api/client.ts';
import type {
  InternalPlanOmissionRequest,
  InternalPlanOmissionView,
  LaunchChecklistView,
} from '../../api/types.ts';
import { useAuth } from '../auth/AuthProvider.tsx';

/** 사이트 공개 준비 목록 (최고관리자) */
export const LAUNCH_CHECKLIST_URL = '/api/admin/dashboard/launch-checklist';

/** 단계 하나의 미루기(`POST`)·되돌리기(`DELETE`) */
export const launchDeferralUrl = (code: string) =>
  `/api/admin/launch-checklist/steps/${encodeURIComponent(code)}/deferral`;

/** 내부 관리계획의 생략 기록 (안전성 확보조치 기준 제4조 ① 단서). 도우미의 단서 안내도 같은 값을 읽는다 */
export const INTERNAL_PLAN_OMISSION_URL = '/api/admin/policy-documents/internal-plan/omission';

/** 단계 `internal-plan`: 생략 기록을 고르는 단계 */
export const INTERNAL_PLAN_STEP = 'internal-plan';

/** 단계의 `link`: 연락처는 모두 적었고 열람 요구에 답변할 때 넣는 안내 문구를 누구에게 안내할지만 남았다 */
export const ACCESS_NOTICE_LINK = 'access-response-notice';

export function createLaunchApi(client: ApiClient) {
  return {
    checklist: (signal?: AbortSignal) =>
      client.get<LaunchChecklistView>(
        LAUNCH_CHECKLIST_URL,
        signal === undefined ? undefined : { signal },
      ),
    defer: (code: string) => client.post<LaunchChecklistView>(launchDeferralUrl(code)),
    resume: (code: string) => client.delete<LaunchChecklistView>(launchDeferralUrl(code)),
    omission: (signal?: AbortSignal) =>
      client.get<InternalPlanOmissionView>(
        INTERNAL_PLAN_OMISSION_URL,
        signal === undefined ? undefined : { signal },
      ),
    recordOmission: (body: InternalPlanOmissionRequest) =>
      client.put<InternalPlanOmissionView>(INTERNAL_PLAN_OMISSION_URL, body),
    cancelOmission: () => client.delete<InternalPlanOmissionView>(INTERNAL_PLAN_OMISSION_URL),
  };
}

export type LaunchApi = ReturnType<typeof createLaunchApi>;

export function useLaunchApi(): LaunchApi {
  const { client } = useAuth();
  return useMemo(() => createLaunchApi(client), [client]);
}
