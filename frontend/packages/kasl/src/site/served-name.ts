import { createContext, useContext, useMemo, useSyncExternalStore } from 'react';
import type { SiteConfig } from '../config/site-config.ts';
import { type LocalizedText, localize } from '../i18n/dictionary.ts';
import { localePrefix } from '../routing/routes.ts';

/** 서버가 첫 HTML에 적은 사이트 이름(언어 → 이름). 이름을 정하지 않은 언어는 서버가 기본 언어의 이름을 적는다 */
export type ServedSiteNames = Readonly<Record<string, string>>;

/** 공개 앱이 시작할 때 읽은 서버의 사이트 이름. 서버가 채우지 않은 HTML(개발 서버, 프리렌더)이면 null */
export const ServedSiteNamesContext = createContext<ServedSiteNames | null>(null);

/** 주소의 언어: 맨 앞 조각이 언어면 그 언어, 아니면 기본 언어 */
export function localeOfPath(pathname: string, config: SiteConfig): string {
  const { defaultLocale, locales } = config.i18n;
  return (
    locales.find((locale) => {
      const prefix = localePrefix(locale, config);
      return prefix !== '' && (pathname === prefix || pathname.startsWith(`${prefix}/`));
    }) ?? defaultLocale
  );
}

/** 서버의 이름을 먼저 쓰는 사이트 이름. 서버가 적지 않은 언어만 빌드에 든 이름을 쓴다 */
export function preferServedName(built: LocalizedText, served: ServedSiteNames): LocalizedText {
  return (locale) => served[locale] ?? localize(built, locale);
}

/** 서버가 첫 HTML에 이용약관 페이지가 없는 사이트라고 적었는지 */
export const NoTermsPageContext = createContext(false);

/** 서버가 첫 HTML에 방문자의 회원 가입을 받지 않는 사이트(가입을 닫았거나 초대로만 받는다)라고 적었는지 */
export const NoSignupContext = createContext(false);

const neverChanges = () => () => undefined;

/** 미리 만든 HTML 위에 잇는 첫 렌더에서만 거짓이다 */
export function useAttached(): boolean {
  return useSyncExternalStore(
    neverChanges,
    () => true,
    () => false,
  );
}

/**
 * 회원 가입 링크를 보일지. 가입 방식은 백엔드의 설정이라 미리 만든 HTML에는 링크가 있다. 그 위에 잇는 첫 렌더는 같게 그리고
 * 이은 뒤에 뺀다. 그동안 링크가 보이지 않게 `styles/public.css`가 `data-kasl-signup-entry`를 붙인 요소를 숨긴다: 이 훅을 쓰는
 * 링크에는 그 표시를 함께 붙인다(`@isaacwell/kasl/member`의 `SignupLink`에는 붙어 있다). 새로 그리는 화면은 처음부터 그리지 않는다.
 */
export function useSignupEntry(): boolean {
  const closed = useContext(NoSignupContext);
  const attached = useAttached();
  return !(attached && closed);
}

/**
 * 머리글과 바닥글에 보일 사이트 이름. 관리자가 사이트 설정에서 바꾼 이름(서버가 첫 HTML에 적은 이름)이 빌드에 든 이름보다 먼저다.
 *
 * 미리 만든 HTML에는 빌드에 든 이름이 있다. 그 위에 잇는 첫 렌더는 같은 이름으로 그리고, 이은 뒤에 서버의 이름으로 바꾼다
 * (hydration이 어긋나지 않는다). 새로 그리는 화면은 처음부터 서버의 이름이다. 서버의 이름이 비었으면 빌드에 든 이름을 쓴다:
 * 머리글의 이름은 첫 화면으로 가는 링크라 비울 수 없다.
 */
export function useShownSiteName(built: LocalizedText): LocalizedText {
  const served = useContext(ServedSiteNamesContext);
  const attached = useAttached();
  return useMemo(
    () =>
      attached && served !== null
        ? (locale: string) =>
            localize(preferServedName(built, served), locale) || localize(built, locale)
        : built,
    [attached, built, served],
  );
}
