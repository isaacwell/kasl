import { type Query, useIsFetching, useQueryClient } from '@tanstack/react-query';
import { useCallback, useEffect, useState } from 'react';

/**
 * 화면이 첫 조회들의 응답을 기다리는 기한(밀리초). API 요청에는 시간 제한이 없어 연결이 멈추면 답이 오지 않으므로, 이 시간이
 * 지나면 온 것까지로 화면을 보인다. 화면 전체를 기다리게 하므로 짧게 두되, 느린 서버의 보통 응답보다는 길게 둔다
 */
export const FIRST_LOADS_DEADLINE_MS = 4_000;

/** 지금 쓰는 기한. 제품에서는 늘 `FIRST_LOADS_DEADLINE_MS`다 */
let deadlineMs = FIRST_LOADS_DEADLINE_MS;

/**
 * 저장소 안의 스타일 가이드(화면 E2E가 여는 앱)와 단위 테스트만 부른다: 늦은 응답을 붙잡는 E2E가 부하가 높을 때 이 기한에 걸려
 * 거짓으로 실패하지 않게 길게 둔다. 패키지의 공개 진입점은 `useFirstLoadsSettled`만 내보내고 이 함수는 내보내지 않아 사이트는
 * 가져올 수 없다(`test/first-loads.test.tsx`가 `src/`에서 이 함수를 부르는 곳이 없는지 본다). `undefined`면 기본값으로 돌린다
 */
export function setFirstLoadsDeadlineForTests(ms: number | undefined): void {
  deadlineMs = ms ?? FIRST_LOADS_DEADLINE_MS;
}

/** 아직 한 번도 답을 받지 못한 채 처음 불러오는 조회. 첫 시도가 실패해 다시 시도하는 것은 기다리지 않는다 */
function firstLoading(query: Query): boolean {
  const { state } = query;
  return (
    state.status === 'pending' && state.fetchStatus === 'fetching' && state.fetchFailureCount === 0
  );
}

/**
 * 화면의 조회들이 첫 응답을 모두 받았는지. 한 번 참이 되면 그 화면(같은 대상)에서는 다시 거짓이 되지 않는다.
 *
 * 화면의 구역들은 따로따로 불러온다. 먼저 그린 뒤에 늦게 온 응답이 위의 구역을 늘리면 그 아래의 칸이 포인터 밑에서 밀려,
 * 누르던 라디오·버튼에 클릭이 닿지 않는다(회원 탈퇴의 "모두 삭제합니다", 신고 조치의 라디오 등). 그래서 화면은 구역을 그려 두되
 * 감춰 두었다가 이것이 참이 되면 한 번에 보인다.
 * 구역이 어떤 API를 부르는지 몰라도 되게 이 훅을 부른 화면이 마운트된 뒤 처음 불러오기 시작한 조회를 모두 센다. 마운트 때
 * 이미 불러오던 조회(머리글 등 화면 밖의 것)는 세지 않는다. 응답이 오지 않으면 `FIRST_LOADS_DEADLINE_MS` 뒤 참이 된다.
 *
 * 같은 커밋에서 조회를 시작한 효과(자식 구역, 이 훅보다 뒤에 부른 `useQuery`)를 놓치지 않게 수는 그 커밋의 효과가 모두 돈 뒤
 * (마이크로태스크)에 센다. 그래서 훅을 부르는 차례는 상관없다.
 *
 * @param ready 화면의 틀이 그려졌는지(주 조회가 왔는지). 거짓인 동안은 판단하지 않는다
 * @param subject 화면이 보이는 대상(상세의 번호 등). 바뀌면 다시 기다린다: 주소의 번호만 바뀐 이동(회차 목록의 다른 회차)은
 *   화면을 새로 마운트하지 않는다
 */
export function useFirstLoadsSettled(ready: boolean, subject: string | number = ''): boolean {
  const queryClient = useQueryClient();
  // 마운트 때 이미 불러오던 조회. 이 화면의 조회는 마운트 뒤 효과에서 시작하므로 여기에 들지 않는다
  const [before] = useState(
    () =>
      new Set(
        queryClient
          .getQueryCache()
          .findAll({ predicate: firstLoading })
          .map((query) => query.queryHash),
      ),
  );
  const ours = useCallback(
    (query: Query) => firstLoading(query) && !before.has(query.queryHash),
    [before],
  );
  // 수가 바뀔 때 효과를 다시 돌리는 구독. 판단은 효과에서 지금의 수로 한다
  const fetching = useIsFetching({ predicate: ours });
  // 마지막으로 첫 응답을 모두 받은 대상. 지금의 대상과 같을 때만 참이다
  const [settledFor, setSettledFor] = useState<{ subject: string | number } | null>(null);
  const settled = settledFor !== null && Object.is(settledFor.subject, subject);
  useEffect(() => {
    if (settled || !ready) return;
    let cancelled = false;
    // 그릴 때의 수가 아니라 이 커밋의 효과가 모두 돈 뒤의 수를 본다: 같은 커밋에 마운트된 구역과 이 훅보다 뒤에 부른 조회는
    // 효과에서 조회를 막 시작했다. React는 한 커밋의 효과를 한 번에 돌리므로 마이크로태스크는 그 뒤에 돈다(효과 안에서 바로
    // 상태를 바꾸지 않는 것도 된다, react-hooks/set-state-in-effect). 수가 바뀌면 `fetching`이 바뀌어 다시 돈다
    queueMicrotask(() => {
      if (cancelled || queryClient.isFetching({ predicate: ours }) !== 0) return;
      setSettledFor({ subject });
    });
    return () => {
      cancelled = true;
    };
  }, [queryClient, ready, settled, fetching, ours, subject]);
  useEffect(() => {
    if (settled || !ready) return;
    const timer = setTimeout(() => {
      setSettledFor({ subject });
    }, deadlineMs);
    return () => {
      clearTimeout(timer);
    };
  }, [ready, settled, subject]);
  return settled;
}
