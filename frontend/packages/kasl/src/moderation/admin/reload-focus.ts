import { type RefObject, useLayoutEffect, useRef } from 'react';
import { focusByCode } from '../../headless/a11y/focus.tsx';

interface Version {
  id: number;
  version: number;
}

/** 처리한 뒤 새로 그린 상세에서 초점을 받을 구역의 표시. 상세 바깥(버전이 바뀌어도 남는 자리)이 갖는다 */
export interface ReloadFocus<Place extends string> {
  /** 이 기록(id, 처리 전 버전)을 처리했다고 적는다. null이면 지운다 */
  mark: (from: (Version & { place: Place }) | null) => void;
  /** 새로 그린 구역이 부른다: 표시한 기록이 새 버전으로 그려졌고 이 구역 차례인지 돌려주고 표시를 지운다 */
  take: (current: Version, place: Place) => boolean;
}

/**
 * 신고와 기관 요청의 상세는 처리해 버전이 바뀌면 그 구역을 새로 그린다(폼을 비우려고). 누른 버튼과 대화상자가 함께 사라지므로, 그대로
 * 두면 초점이 문서 처음으로 떨어진다 (KWCAG 6.1.2). 처리한 구역을 적어 두었다가 새 화면의 그 구역 제목으로 옮긴다.
 */
export function useReloadFocus<Place extends string>(): ReloadFocus<Place> {
  const marked = useRef<(Version & { place: Place }) | null>(null);
  return {
    mark: (from) => {
      marked.current = from;
    },
    take: (current, place) => {
      const from = marked.current;
      if (from === null) return false;
      // 표시한 기록이 새 버전으로 다시 그려졌을 때만 옮긴다. 다른 기록으로 갔거나 같은 버전이면 버린다
      if (from.id !== current.id || from.version === current.version) {
        marked.current = null;
        return false;
      }
      if (from.place !== place) return false;
      marked.current = null;
      return true;
    },
  };
}

/** 구역 제목의 ref. 새 버전으로 그린 상세에서 이 구역이 표시돼 있으면 제목으로 초점을 옮긴다 */
export function useReloadedHeading<Place extends string>(
  focus: ReloadFocus<Place>,
  current: Version,
  place: Place,
): RefObject<HTMLHeadingElement | null> {
  const headingRef = useRef<HTMLHeadingElement>(null);
  useLayoutEffect(() => {
    const heading = headingRef.current;
    if (heading === null || !focus.take(current, place)) return;
    heading.tabIndex = -1;
    focusByCode(heading);
    // 새 버전으로 그려질 때만 본다(표시는 바깥이 갖는다)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [current.version]);
  return headingRef;
}
