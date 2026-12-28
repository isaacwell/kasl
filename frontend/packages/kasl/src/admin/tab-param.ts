import { useCallback } from 'react';
import { useSearchParams } from 'react-router';

/** 고른 탭을 적는 주소 쿼리의 이름 (`?tab=`) */
export const TAB_PARAM = 'tab';

/** 화면의 한 탭으로 바로 가는 주소. 예: `tabPath('/members/3', 'consents')` → `/members/3?tab=consents` */
export function tabPath(path: string, tab: string): string {
  return `${path}?${TAB_PARAM}=${encodeURIComponent(tab)}`;
}

export interface TabParam {
  /**
   * 지금 화면에 있는 탭(보이는 순서) 가운데 고른 탭. 주소에 없거나 화면에 없는 탭이면 첫 탭, 탭이 하나도 없으면 `undefined`.
   * 데이터를 받아야 탭이 정해지는 화면이 많아 훅이 아니라 함수로 준다
   */
  selected: <Id extends string>(ids: readonly Id[]) => Id | undefined;
  /** 탭을 바꾼다(`AdminTabs`의 `onChange`). 방문 기록을 쌓지 않는다: 뒤로 가기는 앞의 탭이 아니라 앞의 화면으로 간다 */
  select: (id: string) => void;
}

/**
 * 고른 탭을 주소(`?tab=`)에 둔다. 새로 고침과 다른 화면의 링크(`tabPath`)로 그 탭이 열린다. 그 밖의 쿼리는 건드리지 않는다.
 *
 * 라우터는 주소 변경을 기본으로 transition으로 늦게 그린다. 그 사이에는 초점이 간 탭이 `tabindex=-1`이고 이전 탭이 0으로 남아,
 * 그때 Tab을 누르면 패널이 아니라 이전 탭으로 간다. 그래서 바로 그리게 한다(`flushSync`).
 */
export function useTabParam(): TabParam {
  const [params, setParams] = useSearchParams();
  const requested = params.get(TAB_PARAM);
  const select = useCallback(
    (id: string) => {
      setParams(
        (current) => {
          const next = new URLSearchParams(current);
          next.set(TAB_PARAM, id);
          return next;
        },
        { replace: true, flushSync: true },
      );
    },
    [setParams],
  );
  return { selected: (ids) => ids.find((id) => id === requested) ?? ids[0], select };
}
