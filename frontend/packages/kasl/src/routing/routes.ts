import type { ComponentType } from 'react';
import type { SiteConfig } from '../config/site-config.ts';
import { type LocalizedText, localize } from '../i18n/dictionary.ts';

/** 주소의 `:id` 같은 자리 값 */
export type RouteParams = Readonly<Record<string, string | undefined>>;

/**
 * 데이터에서 제목을 만드는 선언 (글 제목 등).
 * `api`는 화면의 `useQuery`·서버의 초기 데이터와 같은 API 주소를 돌려줘야 한다. 그래야 캐시를 함께 쓴다.
 * 언어(`locale` 쿼리)는 적지 않는다: 감싸개가 화면의 `useApiUrl()`과 같은 규칙으로 붙인다.
 */
export interface DataTitle<Data> {
  api: (params: RouteParams, locale: string) => string;
  from: (data: Data, locale: string) => string;
}

/** 라우트 제목: 고정 문구(사전에서 읽음) 또는 데이터에서 만드는 함수 */
export type RouteTitle = LocalizedText | DataTitle<never>;

/** 데이터 제목을 선언한다. 응답 타입을 적으면 `from`의 인자에 붙는다. */
export function dataTitle<Data>(title: DataTitle<Data>): DataTitle<Data> {
  return title;
}

interface RouteBase {
  /** 언어 접두어를 뺀 주소 패턴. 예: `/about`, `/notices/:id` */
  path: string;
  page: ComponentType;
  /**
   * 필수. 감싸개가 이동할 때 이 값으로 `document.title`을 바꾼다.
   * 빠뜨리면 타입 검사가 실패하고, 빌드의 라우트 목록 검사도 실패한다.
   */
  title: RouteTitle;
}

/** 공개 라우트의 공통 선언 */
interface PublicRouteBase extends RouteBase {
  /**
   * 이 페이지를 제공하는 언어(BCP 47, 사이트 설정의 켠 언어 가운데). 없으면 켠 언어 전부다.
   * 빠진 언어로는 라우트 목록·프리렌더·sitemap·`hreflang`에 주소가 생기지 않고, 메뉴(`useRouteAvailable`)에서 숨는다.
   * 빠진 언어의 주소로 오면 서버와 화면이 이 목록의 첫 언어(기본 언어가 있으면 기본 언어)의 같은 주소로 보내고,
   * 그 화면에 "이 페이지는 한국어로만 제공됩니다"를 요청한 언어로 보인다(`useUnavailableLocaleNotice`).
   */
  locales?: readonly string[];
  /**
   * 주 메뉴의 이름. 주면 KASL의 기본 배치(`@isaacwell/kasl/site-ui`)가 라우트 선언 순서대로 주 메뉴에 넣는다(`useSiteMenu`).
   * `defineSite({ menu })`로 메뉴를 직접 적으면 쓰지 않는다. 자리 값이 있는 주소(`/notices/:id`)에는 적지 않는다.
   */
  menu?: LocalizedText;
}

/** 데이터 페이지: 요청할 때 서버가 DB 데이터로 첫 HTML을 채운다. */
export interface ServerRoute extends PublicRouteBase {
  render: 'server';
}

/** 고정 페이지: 빌드할 때 React로 HTML을 미리 만든다. */
export interface PrerenderRoute extends PublicRouteBase {
  render: 'prerender';
  /** 서버가 라우트 목록의 값으로 `<title>`을 넣으므로 고정 문구여야 한다. */
  title: LocalizedText;
  description: LocalizedText;
  /**
   * 검색에 걸릴 내용이 아닌 화면(로그인, 메일의 링크로만 여는 화면 등). 첫 HTML에 `noindex`가 붙고 `sitemap.xml`에서 빠진다.
   * 데이터 페이지는 서버가 정한다(`PageMeta.withNoindex()`, `sitemapEntries`).
   */
  noindex?: boolean;
}

/** 공개 라우트. 첫 HTML 유형(`render`)을 반드시 적는다 (`docs/recipes/public-screen.md` "라우트 선언"). */
export type PublicRoute = ServerRoute | PrerenderRoute;

/** 관리자 라우트. 첫 HTML 유형이 없다(관리자 화면은 진입 HTML 하나). */
export interface AdminRoute extends RouteBase {
  /**
   * 서버에 등록한 메뉴 키(`AdminMenu`). 주면 그 메뉴의 조회 권한이 없는 사람에게는 화면 대신
   * "접근 권한 없음"을 그린다. 화면은 편의일 뿐이고 API의 권한 검사는 서버가 한다.
   */
  menu?: string;
  /** 최고관리자 전용 기능의 키. 주면 그 기능을 쓸 수 있을 때만 그린다 */
  feature?: string;
  /** 최고관리자만 쓰는 화면인데 서버의 전용 기능 목록에 키가 없는 것(선택 모듈의 유출 통지 등). 최고관리자에게만 그린다 */
  superAdmin?: boolean;
}

/** React Router 라우트의 `handle`에 싣는 값. 감싸개가 읽는다. */
export interface KaslHandle {
  locale: string;
  title: RouteTitle;
  /** 이 언어의 주소 접두어. 기본 언어는 빈 문자열 */
  prefix: string;
  /** 이 라우트를 제공하는 언어. 없으면 켠 언어 전부 */
  locales?: readonly string[];
  /** 화면의 코드를 나중에 받는 라우트(`lazyPage`)의 받기. 첫 화면과 미리 만드는 HTML은 이것이 끝난 뒤에 그린다 */
  preload?: () => Promise<void>;
}

/** 맞은 라우트 가운데 화면의 코드를 나중에 받는 것의 받기. 없으면 undefined */
export function routePreload(
  matches: readonly { route: { handle?: unknown } }[],
): KaslHandle['preload'] {
  return matches
    .map((match) => (match.route.handle as Partial<KaslHandle> | undefined)?.preload)
    .findLast((preload) => preload !== undefined);
}

export function isDataTitle(title: RouteTitle): title is DataTitle<never> {
  return typeof title === 'object';
}

/**
 * 언어의 주소 접두어. 기본 언어는 접두어가 없고 다른 언어는 소문자로 쓴다 (`/zh-hans`).
 * 주소는 대소문자를 구분하므로 표기를 하나로 고정한다.
 */
export function localePrefix(locale: string, config: SiteConfig): string {
  return locale === config.i18n.defaultLocale ? '' : `/${locale.toLowerCase()}`;
}

/**
 * 라우트를 제공하는 언어(사이트 설정의 순서대로). `locales`가 없으면 켠 언어 전부다.
 */
export function routeLocales(route: Pick<PublicRoute, 'locales'>, config: SiteConfig): string[] {
  const declared = route.locales;
  if (declared === undefined) return [...config.i18n.locales];
  return config.i18n.locales.filter((locale) => declared.includes(locale));
}

/**
 * 제공하지 않는 언어로 온 요청을 보낼 언어: 기본 언어를 제공하면 기본 언어, 아니면 제공하는 첫 언어.
 * 서버(`RouteTable.unavailable`)와 같은 규칙이다.
 */
export function fallbackLocale(route: Pick<PublicRoute, 'locales'>, config: SiteConfig): string {
  const supported = routeLocales(route, config);
  return supported.includes(config.i18n.defaultLocale)
    ? config.i18n.defaultLocale
    : (supported[0] ?? config.i18n.defaultLocale);
}

/** 제공하지 않는 언어로 왔다가 옮겨 온 주소에 붙는 쿼리: 요청한 언어(BCP 47). 서버의 `PublicPageHandler`와 같다 */
export const UNAVAILABLE_LOCALE_PARAM = 'unavailable';

/** 언어 접두어를 붙인 주소. `('/about', 'en')` → `/en/about`, `('/', 'en')` → `/en` */
export function localizedPath(path: string, prefix: string): string {
  return `${prefix}${path === '/' ? '' : path}` || '/';
}

/** 제목 형식: "페이지 제목 - 사이트명". 서버의 첫 HTML과 같아야 한다. */
export function formatTitle(pageTitle: string, siteName: string): string {
  return siteName === '' ? pageTitle : `${pageTitle} - ${siteName}`;
}

/** 서버의 검색어 길이 상한(`SearchPattern.MAX_LENGTH`) */
const SEARCH_MAX_LENGTH = 100;
/** 제목에 넣는 검색어의 길이 상한(`SearchPattern.TITLE_LENGTH`) */
export const SEARCH_TITLE_LENGTH = 30;
/** Java `String.strip`이 떼는 공백(`Character.isWhitespace`) */
const JAVA_SPACE =
  '\\t\\n\\v\\f\\r\\u001C-\\u001F \\u1680\\u2000-\\u2006\\u2008-\\u200A\\u2028\\u2029\\u205F\\u3000';
const LEADING_SPACE = new RegExp(`^[${JAVA_SPACE}]+`);
const TRAILING_SPACE = new RegExp(`[${JAVA_SPACE}]+$`);
const strip = (text: string) => text.replace(LEADING_SPACE, '').replace(TRAILING_SPACE, '');
/** 글자 수를 코드 포인트로 센다(서버의 `codePointCount`) */
const codePoints = (text: string) => Array.from(text);

/**
 * 검색 결과 목록의 제목에 넣을 검색어. 서버의 `SearchPattern.forTitle`과 같은 규칙이다:
 * 앞뒤 공백을 떼고 이어진 공백을 하나로 줄여 100자로 자르고(검색과 같은 다듬기), 제어 문자를 지운 뒤
 * {@link SEARCH_TITLE_LENGTH}자에서 잘라 "…"을 붙인다. 남는 글자가 없으면 `null`(검색이 아니다).
 */
export function searchTitleQuery(query: string | null | undefined): string | null {
  if (query === null || query === undefined) return null;
  // Java의 `\s`는 ASCII 공백만이다
  let text = strip(query).replace(/[ \t\n\v\f\r]+/g, ' ');
  if (text === '') return null;
  const all = codePoints(text);
  if (all.length > SEARCH_MAX_LENGTH) text = strip(all.slice(0, SEARCH_MAX_LENGTH).join(''));
  text = strip(text.replace(/\p{Cc}/gu, ''));
  if (text === '') return null;
  const chars = codePoints(text);
  if (chars.length <= SEARCH_TITLE_LENGTH) return text;
  return `${strip(chars.slice(0, SEARCH_TITLE_LENGTH).join(''))}…`;
}

/** 서버가 읽는 라우트 목록의 한 줄 (언어마다 한 줄) */
export interface ManifestRoute {
  /** 언어 접두어를 붙인 주소 패턴. 예: `/en/notices/:id` */
  pattern: string;
  /** BCP 47 표기. `<html lang>`에 그대로 쓴다 */
  locale: string;
  render: 'server' | 'prerender';
  /** 페이지 제목(사이트 이름 제외). 데이터에서 만드는 제목이면 null */
  title: string | null;
  titleFromData: boolean;
  /** 고정 페이지의 설명. 데이터 페이지는 null */
  description: string | null;
  /** 검색에서 빼는 고정 페이지인지: 첫 HTML의 `noindex`, sitemap 제외 */
  noindex: boolean;
  /** 고정 페이지의 프리렌더 파일 (프리렌더 폴더 기준). 데이터 페이지는 null */
  file: string | null;
}

/**
 * 라우트 선언의 문제를 찾는다.
 * 타입 검사를 비켜 간 선언(`as`, JS 파일)도 빌드에서 걸리도록 실행할 때 한 번 더 본다.
 *
 * @returns 문제 목록. 없으면 빈 배열
 */
export function validateRoutes(routes: readonly PublicRoute[], config: SiteConfig): string[] {
  const problems: string[] = [];
  const seen = new Set<string>();
  const prefixes = new Set(
    config.i18n.locales.map((locale) => localePrefix(locale, config)).filter(Boolean),
  );

  for (const route of routes as readonly Partial<PrerenderRoute>[]) {
    const path = route.path ?? '';
    if (!path.startsWith('/') || (path.length > 1 && path.endsWith('/'))) {
      problems.push(`"${path}": 주소는 /로 시작하고 /로 끝나지 않아야 합니다`);
      continue;
    }
    if (seen.has(path)) problems.push(`${path}: 같은 주소가 두 번 선언됐습니다`);
    seen.add(path);
    const firstSegment = `/${path.split('/')[1] ?? ''}`;
    if (prefixes.has(firstSegment.toLowerCase())) {
      problems.push(`${path}: 언어 접두어(${firstSegment})와 겹치는 주소입니다`);
    }

    const render: unknown = route.render;
    if (render !== 'server' && render !== 'prerender') {
      problems.push(`${path}: render 값이 없습니다 ("server" 또는 "prerender")`);
    }
    if (route.title === undefined || route.title === '') {
      problems.push(`${path}: 제목 선언이 없습니다`);
    }
    if (typeof route.page !== 'function' && typeof route.page !== 'object') {
      problems.push(`${path}: page가 없습니다`);
    }
    const declared: unknown = route.locales;
    if (declared !== undefined) {
      if (!Array.isArray(declared) || declared.length === 0) {
        problems.push(
          `${path}: locales는 언어가 하나 이상 든 목록이어야 합니다 (없으면 모든 언어)`,
        );
      } else {
        for (const locale of declared as unknown[]) {
          if (typeof locale !== 'string' || !config.i18n.locales.includes(locale)) {
            problems.push(
              `${path}: locales의 ${String(locale)}는 켠 언어(${config.i18n.locales.join(', ')})가 아닙니다`,
            );
          }
        }
        if (new Set(declared).size !== declared.length) {
          problems.push(`${path}: locales에 같은 언어가 두 번 있습니다`);
        }
      }
    }
    if (render === 'prerender') {
      if (route.title !== undefined && isDataTitle(route.title)) {
        problems.push(`${path}: 고정 페이지의 제목은 고정 문구여야 합니다`);
      }
      if (route.description === undefined || route.description === '') {
        problems.push(`${path}: 고정 페이지의 description이 없습니다`);
      }
      if (/[:*]/.test(path)) {
        problems.push(`${path}: 고정 페이지의 주소에는 자리 값(:id, *)을 쓸 수 없습니다`);
      }
    }
  }
  return problems;
}

/**
 * 서버가 읽는 라우트 목록을 만든다. 켜진 언어마다 라우트를 펼친다(라우트가 제공하는 언어만).
 * 서버는 이 목록으로 없는 주소의 404 판정, 고정 페이지의 메타 주입, `PublicPageProvider`와의 대조를 한다.
 *
 * @throws 선언에 문제가 있으면 모두 모아서 던진다(빌드 실패)
 */
export function buildRouteManifest(
  routes: readonly PublicRoute[],
  config: SiteConfig,
): ManifestRoute[] {
  const problems = validateRoutes(routes, config);
  if (problems.length > 0) {
    throw new Error(`라우트 선언 오류:\n  ${problems.join('\n  ')}`);
  }

  return config.i18n.locales.flatMap((locale) => {
    const prefix = localePrefix(locale, config);
    // 제공하지 않는 언어에는 줄을 만들지 않는다: 서버가 그 주소를 제공하는 언어로 보낸다
    const provided = routes.filter((route) => routeLocales(route, config).includes(locale));
    return provided.map((route): ManifestRoute => {
      const fromData = isDataTitle(route.title);
      const prerender = route.render === 'prerender';
      return {
        pattern: localizedPath(route.path, prefix),
        locale,
        render: route.render,
        title: fromData ? null : localize(route.title as LocalizedText, locale),
        titleFromData: fromData,
        description: prerender ? localize(route.description, locale) : null,
        noindex: prerender && route.noindex === true,
        file: prerender
          ? `${locale.toLowerCase()}${route.path === '/' ? '/index' : route.path}.html`
          : null,
      };
    });
  });
}
