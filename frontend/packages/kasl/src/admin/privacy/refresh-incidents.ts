import type { QueryClient } from '@tanstack/react-query';
import { INTRUSION_INCIDENTS_URL } from '../intrusion/intrusion-api.ts';
import { REVIEW_ALERTS_URL } from '../review/review-api.ts';
import { PRIVACY_INCIDENTS_URL } from './incidents-api.ts';

const INCIDENT_URLS = [PRIVACY_INCIDENTS_URL, INTRUSION_INCIDENTS_URL];

/**
 * 유출 사고와 침해사고 기록의 목록과 상세, 대시보드 알림을 새로 고친다. 연결은 두 기록을 함께 변경하는데, 상세의 키는 목록의 키로
 * 시작하지 않아(`apiKey`) 주소의 앞부분으로 따로 찾는다. 제외하면 연결한 뒤에도 연결하기 전 내용이 남는다.
 *
 * @param details 지금 열린 상세를 바로 다시 받을지(`active`), 다음에 열 때 받을지(`none`). 등록 화면은 연결할 기록을 받아 폼을
 *   채우므로, 등록한 뒤 옮겨 가기 전에 다시 받으면 "이미 연결된 기록"이라는 안내가 잠깐 보인다
 */
export async function refreshLinkedIncidents(
  queryClient: QueryClient,
  details: 'active' | 'none',
): Promise<void> {
  await Promise.all([
    ...[...INCIDENT_URLS, REVIEW_ALERTS_URL].map((url) =>
      queryClient.invalidateQueries({ queryKey: [url] }),
    ),
    queryClient.invalidateQueries({
      predicate: ({ queryKey: [path] }) =>
        typeof path === 'string' && INCIDENT_URLS.some((url) => path.startsWith(`${url}/`)),
      refetchType: details,
    }),
  ]);
}
