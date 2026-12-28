import { useEffect, useLayoutEffect, useRef, useState } from 'react';

/**
 * 누르고 있는 동안 그대로 둔다: 포인터(마우스·터치·펜)를 누르는 동안에는 누르기 직전에 그린 값을 보이고, 뗀 뒤(그 클릭이 끝난
 * 뒤)에 새 값을 보인다. 미리보기는 서버에서 받아 그리므로 누르는 사이에 그려지면 그 아래의 칸과 버튼이 밀려, 떼는 곳이 다른 요소가
 * 되어 클릭이 사라진다(예: 답을 고르거나 지운 바로 뒤에 [다음 단계]를 누르면 아무 일도 없다). 받은 때와 React가 그리는 때 사이에
 * 누르는 경우도 막도록 받을 때가 아니라 그릴 때 고른다: 누르면(입력 이벤트라 곧바로 그린다) 그때 보이던 값을 붙잡는다
 */
export function useHeldWhilePressed<T>(value: T): T {
  const [held, setHeld] = useState<{ value: T } | null>(null);
  const shown = held === null ? value : held.value;
  const shownRef = useRef(shown);
  useLayoutEffect(() => {
    shownRef.current = shown;
  });
  useEffect(() => {
    let timer: number | undefined;
    const press = (event: PointerEvent) => {
      if (!event.isPrimary) return;
      window.clearTimeout(timer);
      setHeld({ value: shownRef.current });
    };
    const release = () => {
      // 떼는 이벤트 뒤에 같은 작업에서 click이 온다: 그 뒤에 놓는다
      window.clearTimeout(timer);
      timer = window.setTimeout(() => {
        setHeld(null);
      }, 0);
    };
    window.addEventListener('pointerdown', press, true);
    window.addEventListener('pointerup', release, true);
    window.addEventListener('pointercancel', release, true);
    window.addEventListener('blur', release);
    return () => {
      window.clearTimeout(timer);
      window.removeEventListener('pointerdown', press, true);
      window.removeEventListener('pointerup', release, true);
      window.removeEventListener('pointercancel', release, true);
      window.removeEventListener('blur', release);
    };
  }, []);
  return shown;
}
