import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { useBlocker } from 'react-router';
import { type LeaveBlockerProps, leaveMessageOf, useAddLeaveGuard } from './LeaveDialog.tsx';
import { hasMemberHint, isSessionEndWindowOpen } from './member-hint.ts';

export interface LeaveConfirmOptions {
  /**
   * 회원 세션이 끝난 뒤에 쓰던 내용이 남는 화면인지(회원의 본문 칸은 이 탭에 자동 보관한다). 참이면 세션이 끝나 로그인 화면으로 갈 때 묻지 않는다:
   * 남아 있어도 저장할 수 없고, 다시 로그인하면 이어서 쓸 수 있다. 짧은 칸만 있어 다시 입력하면 되는 화면(내 정보)도 참으로 둔다.
   * 누구나 보는 화면의 폼(문의, 댓글)에는 주지 않는다: 로그인이 끝난 뒤에도 비회원으로 보내거나 새 창에서 로그인해 보낼 수 있으므로,
   * 같은 창에서 로그인하러 가면 잃는다고 묻는다. 세션이 끝났다는 창에서 갈 때는 어느 화면이든 묻지 않는다(그 창에는 로그인하러 가는
   * 길뿐이라 [계속 작성]을 고를 수 없다)
   */
  keptAfterSession?: boolean;
}

/**
 * 마치지 않은 일이 있는 공개 화면을 떠나기 전에 묻는다. 적은 값을 이 기기에 저장하지 않는 화면(가입, 글 쓰기, 내 정보)과 폼(문의,
 * 댓글)이 쓴다. 한 화면의 폼 여럿이 저마다 불러도 대화상자는 한 번만 뜨고, 막은 폼들의 문구를 이어 보인다.
 *
 * - 새로 고침, 창 닫기, 다른 사이트로 이동: 브라우저의 `beforeunload` 확인(문구는 브라우저가 정한다).
 * - 화면 안의 이동(뒤로 가기, 메뉴, 링크): 이동을 멈추고 나가기 확인 대화상자(`LeaveDialogProvider`)가 `message`로 묻는다.
 *   [계속 작성]이나 Esc면 이 화면에 그대로 있다.
 *
 * 쿼리만 바뀌는 이동은 막지 않는다. 공개 앱의 라우터(`createBrowserRouter`) 안에서만 쓸 수 있다.
 *
 * @returns `allowNext`: 저장에 성공해 다른 화면으로 옮기기 직전에 부른다. 그 순간의 화면은 아직 "마치지 않음"으로 그려져 있어
 * 부르지 않으면 저장한 뒤에도 묻는다
 */
export function useLeaveConfirm(
  active: boolean,
  message: string,
  { keptAfterSession = false }: LeaveConfirmOptions = {},
): { allowNext: () => void } {
  // 이 화면에서 로그인해 있었는지. 회원 세션이 없는 화면(가입)은 표시가 처음부터 없다
  const [signedIn] = useState(hasMemberHint);
  const allowed = useRef(false);
  const add = useAddLeaveGuard();
  const allowNext = useCallback(() => {
    allowed.current = true;
  }, []);
  useEffect(() => {
    if (!active) {
      allowed.current = false;
      return undefined;
    }
    const warn = (event: BeforeUnloadEvent) => {
      if (!allowed.current) event.preventDefault();
    };
    window.addEventListener('beforeunload', warn);
    return () => {
      window.removeEventListener('beforeunload', warn);
    };
  }, [active]);

  // 잃을 내용이 없을 때도 더해 둔다. 라우터는 `LeaveBlocker`가 그려지고 한 번 더 그려진 뒤에야 이동을 막으므로, 내용이 생긴 뒤에 더하면
  // 그 사이의 뒤로 가기는 묻지 않고 떠난다
  useLayoutEffect(() => {
    return add({
      message,
      blocks: () =>
        active &&
        !allowed.current &&
        !isSessionEndWindowOpen() &&
        !(keptAfterSession && signedIn && !hasMemberHint()),
      allowNext,
      Blocker: LeaveBlocker,
    });
  }, [add, active, message, keptAfterSession, signedIn, allowNext]);

  return { allowNext };
}

/** 떠나기 전에 묻는 폼이 있는 동안 화면에 하나만 그려진다(`LeaveDialogProvider`). 이동을 막고, 막은 폼들의 문구로 한 번 묻는다 */
function LeaveBlocker({ guards, ask }: LeaveBlockerProps) {
  const blocker = useBlocker(
    ({ currentLocation, nextLocation }) =>
      currentLocation.pathname !== nextLocation.pathname && guards.some((guard) => guard.blocks()),
  );
  useEffect(() => {
    if (blocker.state !== 'blocked') return undefined;
    const blocking = guards.filter((guard) => guard.blocks());
    // 묻는 사이에 잃을 내용이 없어졌다(저장이 끝났다): 물음을 거두고 이 화면에 그대로 있는다
    if (blocking.length === 0) {
      blocker.reset();
      return undefined;
    }
    // 대화상자가 떠 있는 동안 이 화면이 사라지면 물음도 거둔다
    return ask({
      message: leaveMessageOf(blocking),
      onLeave: () => {
        blocker.proceed();
      },
      onStay: () => {
        blocker.reset();
      },
    });
  }, [ask, blocker, guards]);
  return null;
}
