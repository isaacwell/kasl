import { useQueryClient } from '@tanstack/react-query';
import { useCallback, useRef, useState } from 'react';
import { apiKey } from '../api/query.ts';
import { useLocalePath } from '../routing/RouterShell.tsx';
import { leaveMessageOf, useAskToLeave, useBlockingLeaveGuards } from '../site/LeaveDialog.tsx';
import { setMemberHint } from '../site/member-hint.ts';
import { useNavigateWithNotice } from '../site/navigation-notice.tsx';
import { MEMBER_ME_URL, type MemberApi, createMemberApi } from './api.ts';
import { useMemberShellT } from './messages/shell.ts';

/**
 * 서버에서 회원 세션이 끝난 뒤(로그아웃, 탈퇴)의 공통 처리: 이 브라우저의 로그인 표시와 받아 둔 내 정보를 지우고, 결과를 알리면서
 * 옮긴다. 결과는 옮겨 간 화면의 안내 자리에 보이고 화면 낭독기로도 읽힌다.
 *
 * @returns 알릴 글과 옮길 주소(언어 접두어 없이)를 받는 함수
 */
export function useLeaveSignedOut(): (message: string, path: string) => void {
  const to = useLocalePath();
  const queryClient = useQueryClient();
  const navigateWithNotice = useNavigateWithNotice();
  const blocking = useBlockingLeaveGuards();
  return useCallback(
    (message, path) => {
      // 세션이 이미 끝났다: 남은 입력은 저장할 수 없으므로 묻지 않는다
      for (const guard of blocking()) guard.allowNext();
      setMemberHint(false);
      queryClient.setQueryData(apiKey(MEMBER_ME_URL), { me: null, receivedAt: Date.now() });
      void navigateWithNotice(to(path), message);
    },
    [blocking, queryClient, navigateWithNotice, to],
  );
}

export interface MemberLogoutOptions {
  /** 로그아웃한 뒤 갈 주소(언어 접두어 없이). 기본 첫 화면(`/`) */
  afterLogout?: string;
  /** 회원 API. 기본 `createMemberApi()` */
  api?: Pick<MemberApi, 'logout'>;
}

export interface MemberLogout {
  /** 로그아웃한다. 버튼의 `onClick`에 준다. 처리 중에 다시 부르면 아무 일도 하지 않는다 */
  logout: () => void;
  /** 처리 중인지 */
  busy: boolean;
  /** 로그아웃하지 못했을 때 던져진 오류. 없으면 null. 화면이 버튼 가까이에 `role="alert"`로 알린다 */
  error: unknown;
}

/**
 * 회원 로그아웃의 전체 과정. 내 정보의 [로그아웃]과 같고, 사이트가 머리글 등 다른 자리에 로그아웃 버튼을 둘 때 쓴다.
 *
 * - 지금 화면에 저장하지 않은 입력이 있으면(`useLeaveConfirm`을 쓰는 폼) 로그아웃하기 전에 묻는다. 로그아웃한 뒤에는 되돌릴 수 없다.
 * - 로그아웃하면 이 탭에 자동 보관한 작성 내용, 이 브라우저의 로그인 표시, 받아 둔 내 정보를 지우고 `afterLogout`으로 옮기며 결과를
 *   알린다.
 * - 실패하면 로그인한 상태와 화면을 그대로 두고 `error`로 돌려준다.
 *
 * 공개 화면(라우트와 배치) 안에서만 쓸 수 있다. 로그인한 회원에게만 버튼을 보이려면 `useMemberHint()`로 구분한다.
 *
 * ```tsx
 * const { logout, busy, error } = useMemberLogout();
 * <button type="button" aria-disabled={busy ? true : undefined} onClick={logout}>{t('site.header.logout')}</button>
 * ```
 */
export function useMemberLogout({
  afterLogout = '/',
  api,
}: MemberLogoutOptions = {}): MemberLogout {
  const t = useMemberShellT();
  const [ownApi] = useState(() => createMemberApi());
  const client = api ?? ownApi;
  const askToLeave = useAskToLeave();
  const blocking = useBlockingLeaveGuards();
  const leaveSignedOut = useLeaveSignedOut();
  const running = useRef(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const send = () => {
    if (running.current) return;
    running.current = true;
    setBusy(true);
    setError(null);
    void client
      .logout()
      .then(() => {
        leaveSignedOut(t('kasl.member.me.logout.done'), afterLogout);
      }, setError)
      .finally(() => {
        running.current = false;
        setBusy(false);
      });
  };
  const logout = () => {
    if (running.current) return;
    const guards = blocking();
    if (guards.length === 0) send();
    else askToLeave({ message: leaveMessageOf(guards), onLeave: send });
  };
  return { logout, busy, error };
}
