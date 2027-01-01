import { useEffect } from 'react';
import { useLocation, useNavigate } from 'react-router';
import { isApiError } from '../api/errors.ts';
import { useLocalePath } from '../routing/RouterShell.tsx';
import { MEMBER_LOGIN_PATH } from './api.ts';
import { setMemberHint } from './MemberSession.tsx';

/**
 * 회원 영역(`/api/member/**`)의 응답이 401이면 로그인 화면으로 보낸다: `/member/login?next=<지금 경로>`.
 * 로그인하면 보던 화면으로 돌아온다. 주소의 조각(`#comment-12`)도 함께 넘겨 메일의 링크가 가리키던 댓글로 돌아온다. 회원만 보는 화면(회원 글 등)이 불러오기의 오류를 넘겨 쓴다.
 *
 * @returns 로그인 화면으로 보내는 중이면 true(그동안 화면은 불러오는 중으로 둔다)
 */
export function useMemberLoginRedirect(error: unknown): boolean {
  const navigate = useNavigate();
  const to = useLocalePath();
  const { pathname, search, hash } = useLocation();
  const unauthorized = isApiError(error, 'unauthorized');
  useEffect(() => {
    if (!unauthorized) return;
    setMemberHint(false);
    const next = encodeURIComponent(`${pathname}${search}${hash}`);
    void navigate(`${to(MEMBER_LOGIN_PATH)}?next=${next}`, { replace: true });
  }, [unauthorized, navigate, to, pathname, search, hash]);
  return unauthorized;
}
