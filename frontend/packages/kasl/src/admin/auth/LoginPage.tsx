import { useKaslAdminT } from '../messages/index.ts';
import { useState } from 'react';
import { Navigate, useLocation } from 'react-router';
import { PageHeading } from '../../routing/RouterShell.tsx';
import { Button, TextLink } from '../Button.tsx';
import { ErrorIcon } from '../icons.tsx';
import { Notice } from '../Notice.tsx';
import { LoadingState } from '../parts.tsx';
import { LOGIN_PATH, type LoginLocationState, RECOVERY_PATH, useAuth } from './AuthProvider.tsx';
import { isUnknownCredential } from '../../api/errors.ts';
import { describeAuthError } from './errors.ts';
import { isWebAuthnSupported } from './webauthn.ts';
import { StalePasskeyHelp } from '../../site/StalePasskeyHelp.tsx';

/** 관리자 화면의 "이 화면에 등록되지 않은 패스키" 안내 모양 */
const STALE_CLASS_NAMES = {
  root: 'border-line rounded-control flex flex-col gap-2 border p-4',
  title: 'font-bold',
  details: 'flex flex-col gap-2',
  summary: 'cursor-pointer font-medium',
  list: 'flex list-disc flex-col gap-1 ps-5',
};

/**
 * 회원 모듈의 관리자 메뉴 키(서버 `MemberFeature.MENU`). 관리자 앱은 이 메뉴의 화면이 등록되었으면 회원 모듈이 있는 사이트로 본다.
 * 회원 모듈의 관리자 화면(`member/admin`)도 이 값을 쓴다
 */
export const MEMBER_ADMIN_MENU = 'members';

export interface LoginPageProps {
  /**
   * 이 사이트에 회원 모듈이 있는지(관리자 화면에 회원 화면이 등록되었는지). 있으면 "이 화면에 등록되지 않은 패스키" 안내에
   * "회원용 패스키를 고르셨다면" 문장을 더한다(관리자와 회원이 같은 RP ID라 선택 창에 함께 보인다)
   */
  memberPasskeys?: boolean;
}

/** 로그인한 뒤 돌아갈 경로. 관리자 화면 안의 경로만 받는다(바깥 주소로 넘기지 않는다) */
function returnPath(state: LoginLocationState): string {
  const from = state.from;
  if (from === undefined || !from.startsWith('/') || from.startsWith('//')) return '/';
  return from === LOGIN_PATH ? '/' : from;
}

/**
 * 로그인 화면.
 *
 * 패스키 버튼 하나뿐이다. 사용자 이름을 묻지 않는다(서버가 등록된 키 목록을 내주지 않아 계정이 있는지 드러나지 않는다).
 * 실패 문구는 사유를 구분하지 않는다. 단, 고른 패스키가 관리자로 등록되어 있지 않으면(회원용 패스키, 기기에 남은 예전 패스키)
 * 그 안내와 지우는 법을 함께 보인다(계정의 상태는 드러나지 않는다). 기억하거나 계산할 것이 없어 접근 가능한 인증(KWCAG 7.3.3)을 만족한다.
 * 자동 로그아웃 시간은 이 화면이 아니라 로그인 뒤 머리글에 늘 보인다.
 */
export function LoginPage({ memberPasskeys = false }: LoginPageProps) {
  const t = useKaslAdminT();
  const auth = useAuth();
  const location = useLocation();
  const state = (location.state ?? {}) as LoginLocationState;
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  // 보낸 패스키가 관리자로 등록되어 있지 않았다(회원용 패스키, 기기에 남은 예전 패스키): 안내를 함께 보인다
  const [stale, setStale] = useState(false);
  const [supported] = useState(isWebAuthnSupported);

  if (auth.status === 'loading') return <LoadingState />;
  if (auth.status === 'authenticated') return <Navigate to={returnPath(state)} replace />;

  const login = () => {
    if (pending) return;
    setPending(true);
    setError(null);
    auth.login().then(
      () => {
        // 상태가 바뀌면 위의 Navigate가 원래 가려던 화면으로 보낸다
        setPending(false);
      },
      (cause: unknown) => {
        setPending(false);
        setError(describeAuthError(cause, t));
        setStale(isUnknownCredential(cause));
      },
    );
  };

  return (
    <>
      <div className="flex flex-col gap-2">
        <PageHeading className="text-2xl font-bold">{t('kasl.login.title')}</PageHeading>
        <p className="text-text-muted">{t('kasl.login.guide')}</p>
      </div>
      {state.loggedOut === true && <Notice tone="success">{t('kasl.login.loggedOut')}</Notice>}
      {!supported && <Notice tone="warning">{t('kasl.passkey.error.unsupported')}</Notice>}
      <div className="flex flex-col gap-3">
        <Button
          variant="primary"
          className="w-full"
          aria-disabled={pending ? true : undefined}
          onClick={login}
        >
          {t('kasl.login.action')}
        </Button>
        <p role="status">{pending ? t('kasl.reauth.pending') : ''}</p>
        {error !== null && (
          <p role="alert" className="text-danger flex items-start gap-1 font-medium">
            <ErrorIcon className="mt-0.5 size-5 shrink-0" />
            {error}
          </p>
        )}
        {error !== null && stale && (
          <StalePasskeyHelp
            screen="admin"
            otherScreen={memberPasskeys}
            classNames={STALE_CLASS_NAMES}
          />
        )}
      </div>
      {/* 덜 급한 안내는 한 단 올린 바탕에 모아 버튼과 떨어뜨린다 */}
      <div className="bg-surface-raised rounded-control flex flex-col gap-4 p-4">
        <section className="flex flex-col gap-2">
          <h2 className="font-bold">{t('kasl.login.phone.title')}</h2>
          <p>{t('kasl.login.phone.body')}</p>
          <p>{t('kasl.passkey.bluetooth')}</p>
        </section>
        <section className="border-line flex flex-col gap-2 border-t pt-4">
          <h2 className="font-bold">{t('kasl.login.sharedPc.title')}</h2>
          <ul className="flex list-disc flex-col gap-1 ps-5">
            <li>{t('kasl.login.sharedPc.windowsHello')}</li>
            <li>{t('kasl.login.sharedPc.public')}</li>
          </ul>
        </section>
        <section className="border-line flex flex-col items-start gap-2 border-t pt-4">
          <h2 className="font-bold">{t('kasl.login.lost.title')}</h2>
          <p>{t('kasl.login.lost.body')}</p>
          <TextLink to={RECOVERY_PATH}>{t('kasl.recovery.title')}</TextLink>
        </section>
      </div>
    </>
  );
}
