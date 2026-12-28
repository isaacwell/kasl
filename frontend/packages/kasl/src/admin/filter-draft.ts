import { useState } from 'react';

/** `useFilterDraft`가 돌려주는 것 */
export interface FilterDraft<T> {
  /** 입력 중인 조건 */
  draft: T;
  setDraft: (next: T | ((current: T) => T)) => void;
  /**
   * 이 입력이 주소의 조건을 `nextKey`로 바꾸기 바로 전에 부른다([조회], [조건 초기화]). 그 주소가 그려질 때 입력을 덮어쓰지 않는다.
   * `next`를 주면 입력도 바로 그 값으로 바꾼다([조건 초기화]).
   */
  willApply: (nextKey: string, ...next: [T] | []) => void;
}

/**
 * 목록 필터의 입력 중인 조건. 조건은 주소 쿼리에 두고 [조회]를 눌러야 바뀐다 (KWCAG 7.2.1).
 *
 * 주소의 조건(`key`)이 밖에서 바뀌면(뒤로 가기, 다른 화면의 링크) 입력을 그 조건(`current`)으로 맞춘다. 이 입력이 바꾼 것이면(`willApply`)
 * 맞추지 않는다: 라우터는 주소가 바뀐 화면을 전환(`startTransition`)으로 그리므로, 주소가 바뀐 뒤 화면이 다 그려지기 전에 고른 값이
 * 있으면 그것을 주소의 값으로 덮어써 잃는다(조건을 지우고 바로 다른 조건을 골라 [조회]하면 고른 조건이 빠진다).
 *
 * @param current 주소의 조건(입력의 모양)
 * @param key 주소의 조건을 한 글자열로. 같은 조건이면 같아야 한다
 */
export function useFilterDraft<T>(current: T, key: string): FilterDraft<T> {
  const [draft, setDraft] = useState(current);
  const [shown, setShown] = useState(key);
  const [expected, setExpected] = useState<string | null>(null);
  if (shown !== key) {
    setShown(key);
    setExpected(null);
    if (key !== expected) setDraft(current);
  }
  const willApply: FilterDraft<T>['willApply'] = (nextKey, ...next) => {
    setExpected(nextKey);
    if (next.length === 1) setDraft(next[0]);
  };
  return { draft, setDraft, willApply };
}
