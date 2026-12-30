import { type CSSProperties, type RefObject, useLayoutEffect, useState } from 'react';

/**
 * 댓글 자리의 최소 높이. 댓글은 첫 HTML에 없고 화면이 뜬 뒤에 오므로, 처음 그릴 때 댓글 자리의 위에서 첫 화면의 아래 끝까지를 잡아 둔다.
 * 그러면 아래 푸터가 처음부터 첫 화면 밖에 있어, 댓글이 와서 자리가 늘거나(댓글이 많을 때) 그대로여도(없을 때) 보이는 곳이 움직이지 않는다.
 * 잡은 높이는 그 글을 보는 동안 두어 응답이 짧아도(댓글을 닫은 글, 로그인 안내) 푸터가 다시 올라오지 않는다.
 * 댓글 자리가 이미 첫 화면 밖에서 시작하면(긴 글) 잡지 않는다.
 */
export function useReservedHeight(ref: RefObject<HTMLElement | null>): CSSProperties | undefined {
  const [height, setHeight] = useState<number | null>(null);
  // 자리를 처음 그린 커밋에서 한 번 잰다(그리기 전이라 잡기 전의 모양은 보이지 않는다). 첫 그리기는 늘 불러오는 중 자리다
  useLayoutEffect(() => {
    if (height !== null || ref.current === null) return;
    const top = ref.current.getBoundingClientRect().top;
    setHeight(Math.max(0, Math.ceil(window.innerHeight - top)));
  }, [height, ref]);
  return height === null || height === 0 ? undefined : { minHeight: `${height}px` };
}
