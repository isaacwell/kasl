import type { QueryClient } from '@tanstack/react-query';
import { VISITOR_AI_STATUS_URL } from './api.ts';

/** 서버가 첫 HTML에 방문자 AI의 상태를 실었는지(어느 언어든). 싣지 않았으면 방문자 AI를 켜지 않은 사이트다 */
export function hasVisitorAiStatus(queryClient: QueryClient): boolean {
  return queryClient
    .getQueryCache()
    .findAll({ queryKey: [VISITOR_AI_STATUS_URL] })
    .some((query) => query.state.data !== undefined);
}
