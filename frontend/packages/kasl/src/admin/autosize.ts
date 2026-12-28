import { type RefObject, useLayoutEffect } from 'react';

/** 브라우저가 `field-sizing: content`(글에 맞춰 늘어나는 입력란)를 아는지 */
function supportsFieldSizing(): boolean {
  return typeof CSS !== 'undefined' && CSS.supports('field-sizing', 'content');
}

/**
 * 글에 맞춰 늘어나는 여러 줄 입력란. 클래스 `field-sizing-content`를 아는 브라우저는 CSS가 맡고,
 * 모르는 브라우저(일부 Firefox·Safari 버전)에서는 값이 바뀔 때마다 높이를 글 높이에 맞춘다. 최대 높이(`max-h-*`)를 넘으면 안에서 스크롤한다.
 */
export function useAutosize(ref: RefObject<HTMLTextAreaElement | null>, value: string): void {
  useLayoutEffect(() => {
    const element = ref.current;
    if (element === null || supportsFieldSizing()) return;
    element.style.height = 'auto';
    // 테두리까지 넣어 잰다(scrollHeight는 안쪽 높이다)
    const border = element.offsetHeight - element.clientHeight;
    element.style.height = `${String(element.scrollHeight + border)}px`;
  }, [ref, value]);
}
