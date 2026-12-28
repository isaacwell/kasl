import { useCallback, useEffect } from 'react';
import { useLocation, useNavigate } from 'react-router';
import { announce } from '../headless/a11y/live-region.tsx';
import { useHydrated } from './DataSection.tsx';

/** 이동 기록(`history.state`)에 실어 보내는 안내의 이름 */
const NOTICE_STATE = 'kaslNotice';

/**
 * 결과를 알리고 다른 화면으로 옮긴다: 탈퇴·로그아웃·글 등록처럼 일을 마치면 화면이 바뀌는 동작에 쓴다.
 *
 * 안내는 두 곳에 간다. 화면 낭독기에는 알림 영역(`announce`)으로 읽히고, 눈으로 보는 사람에게는 옮겨 간 화면의
 * 안내 자리(`KaslNotices`, 머리글 아래)에 보인다. 낭독기에만 알리고 옮기면 눈으로 보는 사람은 아무 설명 없이 다른 화면을 본다.
 * 그래서 `announce` 다음에 `navigate`를 부르지 않고 이것을 쓴다: 기본 테스트(`kaslSuites`)가
 * 사이트 코드의 같은 블록에 둘이 함께 있으면 실패로 잡는다.
 *
 * 안내는 이동 기록에 실려 그 화면에 있는 동안 한 번만 보인다. 새로 고치거나, 다른 화면에 갔다가 뒤로 가기로 돌아오면 보이지
 * 않는다: 그사이 상태가 바뀌면(등록한 글이 가려짐) 앞의 결과가 사실과 다른 안내가 된다.
 */
export function useNavigateWithNotice(): (
  path: string,
  notice: string,
  options?: { replace?: boolean },
) => Promise<void> {
  const navigate = useNavigate();
  return useCallback(
    async (path, notice, options) => {
      announce(notice);
      await navigate(path, {
        replace: options?.replace ?? false,
        state: { [NOTICE_STATE]: notice },
      });
    },
    [navigate],
  );
}

/**
 * 지금 이동 기록에서 안내만 지운다. 라우터가 적은 나머지 값(`key`·`idx`, `usr`의 다른 값)은 그대로 둔다.
 * 라우터가 들고 있는 `location.state`는 바뀌지 않으므로 이 화면에 있는 동안은 계속 보인다.
 */
function forgetNotice(): void {
  const state: unknown = window.history.state;
  if (state === null || typeof state !== 'object' || !('usr' in state)) return;
  const { usr } = state;
  if (usr === null || typeof usr !== 'object' || !(NOTICE_STATE in usr)) return;
  const { [NOTICE_STATE]: _shown, ...rest } = usr as Record<string, unknown>;
  window.history.replaceState({ ...state, usr: Object.keys(rest).length === 0 ? null : rest }, '');
}

/** 지금 화면으로 옮겨 오면서 받은 안내(`useNavigateWithNotice`). 없거나 첫 HTML과 이어 붙이는 중이면 `null` */
export function useNavigationNotice(): string | null {
  const state: unknown = useLocation().state;
  const hydrated = useHydrated();
  const value =
    state === null || typeof state !== 'object'
      ? undefined
      : (state as Record<string, unknown>)[NOTICE_STATE];
  const notice = hydrated && typeof value === 'string' && value !== '' ? value : null;
  useEffect(() => {
    if (notice !== null) forgetNotice();
  }, [notice, state]);
  return notice;
}
