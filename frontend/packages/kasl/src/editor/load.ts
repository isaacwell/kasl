import type EditorImpl from './EditorImpl.tsx';

type EditorModule = { default: typeof EditorImpl };

let loading: Promise<EditorModule> | null = null;

/**
 * 에디터 구현을 불러온다. `RichTextEditor`의 `lazy`와 미리 받기(`prefetchEditor`)가 이 함수 하나를 함께 써서 한 번만
 * 받는다. 받지 못하면 기억을 지워 다음 부름(에디터가 놓일 때)이 다시 받게 한다.
 */
export function loadEditor(): Promise<EditorModule> {
  if (loading === null) {
    loading = import('./EditorImpl.tsx').catch((error: unknown) => {
      loading = null;
      throw error;
    });
  }
  return loading;
}

interface IdleWindow {
  requestIdleCallback?: (callback: () => void, options?: { timeout: number }) => number;
  cancelIdleCallback?: (handle: number) => void;
}

interface SaveDataNavigator {
  connection?: { saveData?: boolean };
}

/** `requestIdleCallback`이 없는 브라우저(Safari)에서 기다리는 시간. 화면을 처음 그리는 일과 겹치지 않게 한다 */
const FALLBACK_DELAY_MS = 2000;

/**
 * 관리자 화면에 들어오면 브라우저가 쉬는 틈에 에디터 구현을 미리 받아 둔다. 글 편집 화면을 열 때 "불러오는 중"
 * 자리가 보이는 시간을 줄인다. 저장 데이터 절약 모드(`navigator.connection.saveData`)면 받지 않는다.
 * 돌려주는 함수를 부르면 아직 시작하지 않은 미리 받기를 그만둔다(효과의 정리).
 */
export function prefetchEditor(): () => void {
  if (typeof window === 'undefined') return () => undefined;
  if ((navigator as SaveDataNavigator).connection?.saveData === true) return () => undefined;
  const run = () => {
    // 미리 받기에 실패해도 알리지 않는다. 에디터가 놓일 때 다시 받고, 그때 실패하면 화면이 알린다
    loadEditor().catch(() => undefined);
  };
  const idle = window as IdleWindow;
  if (idle.requestIdleCallback !== undefined && idle.cancelIdleCallback !== undefined) {
    const handle = idle.requestIdleCallback(run, { timeout: 10_000 });
    return () => {
      idle.cancelIdleCallback?.(handle);
    };
  }
  const timer = window.setTimeout(run, FALLBACK_DELAY_MS);
  return () => {
    window.clearTimeout(timer);
  };
}
