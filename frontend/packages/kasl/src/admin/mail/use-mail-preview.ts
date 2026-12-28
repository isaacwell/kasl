import { useEffect, useRef, useState } from 'react';
import { useHeldWhilePressed } from '../held-while-pressed.ts';

/** 입력을 멈춘 뒤 미리보기를 새로 받기까지의 시간 */
const PREVIEW_DELAY = 600;

/**
 * 입력한 내용으로 서버가 만든 미리보기를 받는다. `request`(보낼 내용을 글로 적은 것)가 바뀌면 앞의 결과를 바로 버리고,
 * 늦게 온 옛 응답은 무시한다: 화면에 보이는 글은 늘 지금 입력한 내용으로 만든 것이다. null이면 받지 않는다.
 *
 * 누르고 있는 동안에는 결과를 바꾸지 않는다: 미리보기의 높이가 바뀌어 누르던 버튼이 자리를 옮기지 않게 한다.
 */
export function useMailPreview<T>(
  request: string | null,
  load: (request: string, signal: AbortSignal) => Promise<T>,
  { immediate = false }: { immediate?: boolean } = {},
): { result: T | null; failed: boolean; retry: () => void } {
  const [attempt, setAttempt] = useState(0);
  const [received, setReceived] = useState<{ key: string; result: T | null } | null>(null);
  const loadRef = useRef(load);
  useEffect(() => {
    loadRef.current = load;
  });
  const key = `${String(attempt)} ${request ?? ''}`;
  useEffect(() => {
    if (request === null) return undefined;
    const abort = new AbortController();
    const timer = window.setTimeout(
      () => {
        loadRef.current(request, abort.signal).then(
          (result) => {
            if (!abort.signal.aborted) setReceived({ key, result });
          },
          () => {
            if (!abort.signal.aborted) setReceived({ key, result: null });
          },
        );
      },
      immediate ? 0 : PREVIEW_DELAY,
    );
    return () => {
      window.clearTimeout(timer);
      abort.abort();
    };
  }, [key, request, immediate]);
  const current = useHeldWhilePressed(
    request !== null && received !== null && received.key === key ? received : null,
  );
  return {
    result: current?.result ?? null,
    failed: current !== null && current.result === null,
    retry: () => {
      setAttempt((count) => count + 1);
    },
  };
}
