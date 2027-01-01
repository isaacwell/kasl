import { use, useEffect, useState } from 'react';

/** 누르고 있는 동안만 있다. 뗀 뒤(그 클릭이 끝난 뒤)에 풀린다 */
let pressed: { released: Promise<void>; release: () => void } | null = null;

/**
 * 포인터(마우스·터치·펜)를 누르고 있는지 지켜본다. 에디터를 불러오는 동안의 자리와 에디터를 함께 감싸는 부품에서 부른다.
 * 누르면 그 부품을 곧바로 다시 그린다: 이미 시작한 에디터의 렌더(동시 렌더)가 있으면 버려지고, 다시 그릴 때
 * `useWaitForRelease`가 누름을 보고 기다린다
 *
 * @param waiting 에디터가 아직 붙지 않았는지. 붙은 뒤의 누름에는 다시 그리지 않는다
 */
export function usePressWatch(waiting: () => boolean): void {
  const [, redraw] = useState(0);
  useEffect(() => {
    let timer: number | undefined;
    const settle = () => {
      window.clearTimeout(timer);
      pressed?.release();
      pressed = null;
    };
    const press = (event: PointerEvent) => {
      // 클릭이 되는 누름만 본다. 오른쪽 버튼은 메뉴가 떠 떼는 이벤트가 오지 않을 수 있다
      if (!event.isPrimary || event.button !== 0 || !waiting()) return;
      window.clearTimeout(timer);
      if (pressed === null) {
        let release = () => {};
        const released = new Promise<void>((resolve) => {
          release = resolve;
        });
        pressed = { released, release };
      }
      redraw((count) => count + 1);
    };
    const lift = () => {
      // 떼는 이벤트 뒤에 같은 작업에서 click이 온다: 그 뒤에 푼다
      window.clearTimeout(timer);
      timer = window.setTimeout(settle, 0);
    };
    window.addEventListener('pointerdown', press, true);
    window.addEventListener('pointerup', lift, true);
    window.addEventListener('pointercancel', lift, true);
    window.addEventListener('blur', lift);
    return () => {
      settle();
      window.removeEventListener('pointerdown', press, true);
      window.removeEventListener('pointerup', lift, true);
      window.removeEventListener('pointercancel', lift, true);
      window.removeEventListener('blur', lift);
    };
  }, [waiting]);
}

/**
 * 누르고 있으면 뗄 때까지 Suspense로 기다린다. 처음 붙을 때만 본다: 멈춘 첫 렌더의 상태는 버려지므로 다시 그릴 때마다
 * 새로 보고, 한 번 붙은 뒤에는 눌러도 기다리지 않는다(붙은 에디터가 자리로 되돌아가지 않는다)
 */
export function useWaitForRelease(): void {
  const [wait] = useState(() => pressed?.released ?? null);
  if (wait !== null) use(wait);
}
