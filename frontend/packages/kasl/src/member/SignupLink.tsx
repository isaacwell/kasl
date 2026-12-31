import type { ReactNode } from 'react';
import { Link, type LinkProps } from 'react-router';
import { useLocalePath } from '../routing/RouterShell.tsx';
import { useSignupEntry } from '../site/served-name.ts';
import { MEMBER_SIGNUP_PATH } from './api.ts';
import { useMemberShellT } from './messages/shell.ts';

export interface SignupLinkProps extends Omit<LinkProps, 'to' | 'children'> {
  /** 링크의 글. 기본 "회원 가입" */
  children?: ReactNode;
}

/**
 * 회원 가입 화면으로 가는 링크. 방문자의 가입을 받지 않는 사이트(가입 방식 닫힘·초대만)에서는 표시하지 않는다.
 *
 * 가입 방식은 백엔드의 설정이라 미리 만든 HTML에는 링크가 있다. `data-kasl-signup-entry` 표시가 있어 `styles/public.css`가 화면이
 * 준비되기 전에도 숨긴다. 가입 방식을 API로 묻지 않는다: 서버가 첫 HTML에 적은 것을 읽는다. 링크 대신 다른 것(문의 링크 등)을
 * 표시하려면 `useSignupEntry()`로 구분한다.
 */
export function SignupLink({ children, ...props }: SignupLinkProps) {
  const t = useMemberShellT();
  const to = useLocalePath();
  if (!useSignupEntry()) return null;
  return (
    <Link {...props} to={to(MEMBER_SIGNUP_PATH)} data-kasl-signup-entry="">
      {children ?? t('kasl.member.signup.title')}
    </Link>
  );
}
