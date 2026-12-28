import { useId } from 'react';
import type { KaslMessageKey } from '../i18n/messages/index.ts';
import { useKaslT } from '../i18n/react.tsx';

/**
 * 패스키가 저장된 곳별 지우는 법. 순서대로 보인다. 메뉴 경로는 각 회사의 공식 도움말과 대조했다.
 */
export const STALE_PASSKEY_PLACES = [
  'kasl.passkey.stale.place.apple',
  'kasl.passkey.stale.place.google',
  'kasl.passkey.stale.place.windows',
  'kasl.passkey.stale.place.manager',
  'kasl.passkey.stale.place.securityKey',
] as const satisfies readonly KaslMessageKey[];

/** 이 로그인 화면이 누구의 것인지. 같은 RP ID라 선택 창에 관리자·회원 패스키가 함께 보인다 */
export type PasskeyScreen = 'admin' | 'member';

export interface StalePasskeyHelpProps {
  screen: PasskeyScreen;
  /**
   * 다른 쪽 패스키를 골랐을 수 있다는 문장을 보일지. 관리자 화면은 회원 모듈이 있는 사이트에서만 참이다
   * (회원이 없는 사이트의 관리자에게 "회원용 패스키"를 말하지 않는다). 회원 화면은 늘 참이다(관리자는 늘 있다).
   */
  otherScreen: boolean;
  /** 사이트 주소(호스트). 기본은 지금 주소의 호스트다. 패스키 관리자는 이 이름으로 패스키를 보여 준다 */
  host?: string;
  classNames?: {
    root?: string | undefined;
    title?: string | undefined;
    text?: string | undefined;
    list?: string | undefined;
    details?: string | undefined;
    summary?: string | undefined;
  };
}

function currentHost(): string {
  return typeof window === 'undefined' ? '' : window.location.hostname;
}

/**
 * 로그인 실패가 "이 화면에 등록되지 않은 패스키"일 때의 안내. 관리자·회원 로그인 화면이 함께 쓴다.
 *
 * 관리자와 회원은 같은 RP ID를 쓰고 로그인은 계정 이름 없이 하므로, 선택 창에 관리자·회원 패스키가 함께 보인다. 그래서 먼저
 * 다른 쪽 패스키를 고른 것인지 묻고, 지운 패스키라면 기기에서 지우는 법을 같은 화면의 펼침(`details`)으로 보인다(외부 링크 없음).
 * 기기에 직접 알리지 않는다(WebAuthn Signal API는 같은 RP ID의 다른 쪽 패스키까지 지울 수 있어 쓰지 않는다).
 */
export function StalePasskeyHelp({
  screen,
  otherScreen,
  host = currentHost(),
  classNames = {},
}: StalePasskeyHelpProps) {
  const t = useKaslT();
  const titleId = useId();
  return (
    <section aria-labelledby={titleId} className={classNames.root} data-kasl-stale-passkey="">
      <h2 id={titleId} className={classNames.title}>
        {t('kasl.passkey.stale.title')}
      </h2>
      {otherScreen && (
        <p className={classNames.text}>
          {t(
            screen === 'admin'
              ? 'kasl.passkey.stale.otherOnAdmin'
              : 'kasl.passkey.stale.otherOnMember',
          )}
        </p>
      )}
      <p className={classNames.text}>{t('kasl.passkey.stale.removed')}</p>
      <details className={classNames.details}>
        <summary className={classNames.summary}>{t('kasl.passkey.stale.howTo')}</summary>
        <p className={classNames.text}>{t('kasl.passkey.stale.where')}</p>
        <ul className={classNames.list}>
          {STALE_PASSKEY_PLACES.map((key) => (
            <li key={key}>{t(key, { host })}</li>
          ))}
        </ul>
        <p className={classNames.text}>{t('kasl.passkey.stale.firefox')}</p>
        <p className={classNames.text}>{t('kasl.passkey.stale.versions')}</p>
      </details>
    </section>
  );
}
