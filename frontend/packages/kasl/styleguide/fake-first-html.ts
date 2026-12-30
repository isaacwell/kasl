import { createHash } from 'node:crypto';
import { existsSync, readFileSync, statSync } from 'node:fs';
import type { IncomingMessage, ServerResponse } from 'node:http';
import path from 'node:path';
import type { Plugin } from 'vite';
import { searchTitleQuery } from '../src/routing/routes.ts';

/**
 * 빌드 결과(`dist/`)를 **백엔드의 첫 HTML과 같은 방식으로** 채워 내주는 가짜 서버. `vite preview`에 끼워 E2E가 쓴다.
 *
 * 백엔드(`web.internal.PublicPageHandler`, `FirstHtml`, `RouteTable`, `FrontendBundle`)가 하는 일을 같은 규칙으로 따라 한다:
 * - `kasl-manifest.json`을 읽어 HTML 템플릿(`client/index.html`, `client/admin.html`)과 라우트 목록, 프리렌더 파일을 찾는다.
 * - 판정 순서: `/api/**`(가짜 API로 넘김) → GET·HEAD가 아니면 405 → 관리자 주소(관리자 HTML 템플릿에 주소 메타) →
 *   `robots.txt` → 끝의 빗금 301 → 번들 폴더의 정적 파일(HTML 템플릿 제외) → 라우트 목록의 주소 → 404 상태 코드의 첫 HTML.
 * - 채우는 자리: `<html lang>`, `<!--kasl:head-->`(제목 "페이지 제목 - 사이트명", 사이트 이름 메타 `kasl-site-name`(404·관리자 HTML 템플릿 포함),
 *   2페이지부터 "N페이지", canonical, og),
 *   `<!--kasl:body-->`(`<div data-kasl-ssr>` 안에 `<h1>`, 날짜, 본문 HTML, 글자 문단, 링크 목록. 고정 페이지는 프리렌더 파일을 그대로 쓴다),
 *   `<!--kasl:data-->`(`<script type="application/json" id="kasl-data">{"queries":[…]}</script>`).
 * - 값의 이스케이프(`HtmlEscape`)와 초기 데이터의 유니코드 이스케이프도 같다.
 * - 응답 헤더: 첫 HTML은 `Cache-Control: no-cache`, 404는 `no-store`, `assets/` 아래는 `immutable`,
 *   그리고 **운영과 같은 CSP**(인라인 스크립트는 매니페스트의 해시 하나만). E2E가 CSP 위반이 없는지 본다.
 *
 * 데이터 페이지의 데이터는 사이트의 `PublicPageProvider`를 흉내 낸 `providers`가 만든다(가짜 공개 API를 불러 채운다).
 * 따라 하지 않는 것: ETag·304, sitemap, hreflang, JSON-LD, 소유 확인 메타(화면의 동작과 관계없다).
 */

const HEAD_MARK = '<!--kasl:head-->';
const BODY_MARK = '<!--kasl:body-->';
const DATA_MARK = '<!--kasl:data-->';
const HTML_LANG = /<html\s+lang="[^"]*"/;
const MAX_PAGE = 10_000;
const HTML = 'text/html;charset=UTF-8';

const CONTENT_TYPES: Record<string, string> = {
  '.js': 'text/javascript',
  '.mjs': 'text/javascript',
  '.css': 'text/css',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.ico': 'image/x-icon',
  '.woff2': 'font/woff2',
  '.json': 'application/json',
  '.map': 'application/json',
  '.txt': 'text/plain;charset=UTF-8',
};

/** 문구(`messages/kasl/content.properties`의 `kasl.web.*`) */
const MESSAGES = {
  ko: {
    notFoundTitle: '페이지를 찾을 수 없습니다',
    notFoundBody: '주소가 변경되었거나 삭제된 페이지입니다.',
    notFoundHome: '첫 화면으로 가기',
    pendingTitle: '준비 중인 페이지입니다',
    pendingBody: '메뉴에는 있지만 아직 내용이 등록되지 않았습니다.',
    admin: '관리자',
    page: (title: string, page: number) => `${title} ${page}페이지`,
    search: (query: string, title: string) => `'${query}' 검색 결과 - ${title}`,
    searchPage: (query: string, title: string, page: number) =>
      `'${query}' 검색 결과 ${page}페이지 - ${title}`,
  },
  en: {
    notFoundTitle: 'Page not found',
    notFoundBody: 'The page has moved or no longer exists.',
    notFoundHome: 'Go to the home page',
    pendingTitle: 'This page is not ready yet',
    pendingBody: 'It is in the menu, but nothing has been published here yet.',
    admin: '관리자',
    page: (title: string, page: number) => `${title} - Page ${page}`,
    search: (query: string, title: string) => `Search results for "${query}" - ${title}`,
    searchPage: (query: string, title: string, page: number) =>
      `Search results for "${query}" - Page ${page} - ${title}`,
  },
} as const;

interface ManifestRoute {
  pattern: string;
  locale: string;
  render: 'server' | 'prerender';
  title: string | null;
  description: string | null;
  noindex: boolean;
  file: string | null;
}

interface Manifest {
  site: { defaultLocale: string; locales: string[] };
  templates: { public: string; admin: string | null };
  inlineScriptHashes: { public: string; admin: string | null };
  clientDir: string;
  prerenderDir: string;
  routes: ManifestRoute[];
  menuPaths: string[];
}

interface Entry {
  route: ManifestRoute;
  /** 언어 접두어를 뺀 패턴. 제공자의 패턴과 비교한다 */
  basePattern: string;
  regex: RegExp;
  names: string[];
  rank: number;
}

/** 첫 HTML을 만들 주소 하나 (`PublicPageRequest`) */
export interface FakePageRequest {
  /** 맞은 패턴(언어 접두어 제외) */
  pattern: string;
  params: Readonly<Record<string, string>>;
  /** 주소의 언어(BCP 47) */
  locale: string;
  query: URLSearchParams;
  /** 쿼리 `page`의 쪽 번호(1부터). 없거나 틀린 값이면 1 */
  pageNumber: number;
  /** 초기 데이터에 적을 공개 API 주소: 쿼리를 이름순으로 정렬하고, 기본 언어가 아니면 `locale`을 붙인다 */
  apiUrl: (path: string, query?: Readonly<Record<string, string>>) => string;
  /** 가짜 공개 API를 부른다(이 브라우저의 상태로). 404면 `null` */
  fetchApi: (url: string) => Promise<unknown>;
}

/** 제공자가 돌려주는 값 (`PublicPage`: 메타, 본문, 초기 데이터) */
export interface FakePage {
  /** 페이지 제목. null이면 라우트 목록의 제목을 쓴다 */
  title?: string | null;
  /** 검색 결과 목록이면 검색어 (`PageMeta.withSearch`): 제목에 넣고 색인에서 뺀다 */
  search?: string | null;
  /** 자리 값이 있는 주소의 목록이면 참 (`PageMeta.withPaging`): 2쪽부터 제목에 쪽 번호를 붙인다 */
  paged?: boolean;
  body?: {
    title: string;
    /** 제목 글의 언어 (`PageBody.titleLang`): 페이지의 언어와 다르면 `<h1 lang>`을 붙인다 */
    titleLang?: string | null;
    /** ISO 8601 시각 */
    date?: string | null;
    /** 본문의 출력본 */
    html?: string | null;
    texts?: readonly string[];
    links?: readonly { href: string; text: string }[];
  } | null;
  initialData?: readonly { url: string; data: unknown }[];
}

/** 사이트의 `PublicPageProvider` 하나를 흉내 낸 것 */
export interface FakePageProvider {
  /** 담당 주소 패턴(프론트 라우트의 `path`와 같은 글자) */
  patterns: readonly string[];
  /** 없는 글이면 null (404가 된다) */
  page: (request: FakePageRequest) => Promise<FakePage | null>;
}

export interface FakeFirstHtmlOptions {
  /** 관리자 화면의 주소 (`kasl.admin.path`) */
  adminPath: string;
  /** 설정 저장소의 사이트 이름(언어별). 비우면 제목에 사이트 이름이 붙지 않는다 */
  siteName: Readonly<Record<string, string>>;
  providers: readonly FakePageProvider[];
  /**
   * 모든 공개 페이지(404 HTML 템플릿 포함)의 첫 HTML에 함께 싣는 초기 데이터 (`LayoutDataProvider`).
   * 레이아웃이 쓰는 공개 API의 응답을 싣는다. 404 HTML 템플릿에서는 `pattern`이 빈 글자다.
   */
  layoutData?: (request: FakePageRequest) => Promise<readonly { url: string; data: unknown }[]>;
  /** 가짜 API가 견본 이미지의 주소로 내주는 그림의 폴더 */
  sampleDir?: string;
  /** 빌드 결과 폴더(`kasl-manifest.json`이 있는 곳). 기본은 `<root>/dist` */
  distDir?: string;
}

/** 시스템 점검 예정 안내의 공개 API. 코어가 모든 공개 페이지의 첫 HTML에 싣는다 (`MaintenanceNoticeLayoutData`) */
const MAINTENANCE_NOTICE_URL = '/api/public/maintenance-notice';

/** 웹 접근성 인증마크의 공개 API. 보일 마크가 있으면 코어가 모든 공개 페이지의 첫 HTML에 싣는다 (`AccessibilityMarkLayoutData`) */
const ACCESSIBILITY_MARK_URL = '/api/public/accessibility-mark';

/** 파는 사이트의 사업자 정보. 적은 정보가 있으면 코어가 모든 공개 페이지의 첫 HTML에 싣는다 (`BusinessInfoLayoutData`) */
const BUSINESS_INFO_URL = '/api/public/business-info';

/** 회원 모듈의 가입 조건. 가입 방식을 여기서 읽는다. 회원 모듈이 없는 사이트에는 없다 */
const SIGNUP_OPTIONS_URL = '/api/member/auth/signup-options';

/** 코어가 사이트와 관계없이 싣는 레이아웃 초기 데이터. 사이트의 `layoutData` 앞에 둔다 */
async function coreLayoutData(
  request: FakePageRequest,
): Promise<readonly { url: string; data: unknown }[]> {
  const noticeUrl = request.apiUrl(MAINTENANCE_NOTICE_URL);
  const markUrl = request.apiUrl(ACCESSIBILITY_MARK_URL);
  const businessUrl = request.apiUrl(BUSINESS_INFO_URL);
  // 서버처럼 안내 기간일 때만, 보일 마크가 있을 때만 싣는다
  const notice = (await request.fetchApi(noticeUrl)) as { notice: unknown } | null;
  const mark = (await request.fetchApi(markUrl)) as { mark: unknown } | null;
  const business = (await request.fetchApi(businessUrl)) as { info: unknown } | null;
  return [
    ...(notice === null || notice.notice === null ? [] : [{ url: noticeUrl, data: notice }]),
    ...(mark === null || mark.mark === null ? [] : [{ url: markUrl, data: mark }]),
    // 팔지 않는 사이트에는 이 API가 없다
    ...((business?.info ?? null) === null ? [] : [{ url: businessUrl, data: business }]),
  ];
}

/** 요소 안의 글자와 속성 값의 이스케이프 (`HtmlEscape.html`) */
export function escapeHtml(value: string): string {
  let escaped = '';
  for (const character of value) {
    if (character === '&') escaped += '&amp;';
    else if (character === '<') escaped += '&lt;';
    else if (character === '>') escaped += '&gt;';
    else if (character === '"') escaped += '&quot;';
    else if (character === "'") escaped += '&#39;';
    else if (character === '`') escaped += '&#96;';
    else if (character >= ' ' || character === '\t' || character === '\n' || character === '\r') {
      escaped += character;
    }
  }
  return escaped;
}

/** `<script type="application/json">` 안에 넣을 JSON의 이스케이프 (`HtmlEscape.jsonForScript`) */
export function jsonForScript(json: string): string {
  return json
    .replaceAll('<', '\\u003c')
    .replaceAll('>', '\\u003e')
    .replaceAll('&', '\\u0026')
    .replaceAll('\u2028', '\\u2028')
    .replaceAll('\u2029', '\\u2029');
}

/** 쿼리 `page`의 쪽 번호 (`PublicPageRequest.pageNumber`) */
export function pageNumber(query: URLSearchParams): number {
  const value = query.get('page') ?? '';
  if (value === '' || value.length > 5 || !/^[0-9]+$/.test(value)) return 1;
  return Math.min(Math.max(Number(value), 1), MAX_PAGE);
}

/** 넣는 값에 `$`가 있어도 그대로 들어가는 한 번 바꾸기 */
function replaceOnce(text: string, mark: string, value: string): string {
  const index = text.indexOf(mark);
  return index < 0 ? text : text.slice(0, index) + value + text.slice(index + mark.length);
}

const prefixOf = (locale: string, manifest: Manifest) =>
  locale === manifest.site.defaultLocale ? '' : `/${locale.toLowerCase()}`;

const localized = (target: string, prefix: string) =>
  `${prefix}${target === '/' ? '' : target}` || '/';

/** 라우트 한 줄을 주소 판정식으로 푼다 (`RouteTable.compile`) */
function compile(route: ManifestRoute, manifest: Manifest): Entry {
  const prefix = prefixOf(route.locale, manifest);
  const basePattern =
    prefix === ''
      ? route.pattern
      : route.pattern === prefix
        ? '/'
        : route.pattern.slice(prefix.length);
  const names: string[] = [];
  let literals = 0;
  let splat = false;
  let regex = route.pattern === '/' ? '/' : '';
  for (const segment of route.pattern.split('/')) {
    if (segment === '') continue;
    regex += '/';
    if (segment === '*') {
      regex += '(.*)';
      names.push('*');
      splat = true;
    } else if (segment.startsWith(':')) {
      regex += '([^/]+)';
      names.push(segment.slice(1));
    } else {
      regex += segment.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
      literals += 1;
    }
  }
  return {
    route,
    basePattern,
    regex: new RegExp(`^${regex}$`),
    names,
    // 글자 구간이 많을수록, 자리 값이 적을수록 먼저 본다
    rank: literals * 100 - names.length * 10 - (splat ? 1000 : 0),
  };
}

/** 확장자가 있는 파일 이름으로 끝나고 위로 올라가는 구간이나 숨김 파일이 없는 경로 (`FrontendBundle.isSafeStaticPath`) */
export function isSafeStaticPath(target: string): boolean {
  if (!target.startsWith('/') || target.endsWith('/') || /[\\%:]|\/\//.test(target)) return false;
  const segments = target.slice(1).split('/');
  if (segments.some((segment) => segment === '' || segment.startsWith('.'))) return false;
  const last = segments.at(-1) ?? '';
  const dot = last.lastIndexOf('.');
  return dot > 0 && dot < last.length - 1;
}

/** 운영의 기본 CSP (`ContentSecurityPolicy`). 가짜 서버의 동영상 자리(`/__fake/embed`)만 `frame-src`에 더했다 */
function contentSecurityPolicy(scriptHash: string | null): string {
  return [
    "default-src 'self'",
    `script-src 'self'${scriptHash === null || scriptHash === '' ? '' : ` '${scriptHash}'`}`,
    "style-src 'self'",
    "style-src-attr 'unsafe-inline'",
    "img-src 'self'",
    "font-src 'self'",
    "connect-src 'self'",
    "frame-src 'self' https://www.youtube-nocookie.com",
    "frame-ancestors 'none'",
    "base-uri 'none'",
    "object-src 'none'",
    "form-action 'self'",
  ].join('; ');
}

function createHandler(root: string, options: FakeFirstHtmlOptions) {
  const distDir = options.distDir ?? path.join(root, 'dist');
  let loaded: { manifest: Manifest; entries: Entry[] } | undefined;

  function load() {
    if (loaded === undefined) {
      const manifest = JSON.parse(
        readFileSync(path.join(distDir, 'kasl-manifest.json'), 'utf8'),
      ) as Manifest;
      const entries = manifest.routes
        .map((route) => compile(route, manifest))
        .sort((a, b) => b.rank - a.rank);
      // 앱이 시작할 때의 대조: 데이터 페이지에 제공자가 없거나 라우트에 없는 패턴이 있으면 시작하지 않는다
      const provided = new Set(options.providers.flatMap((provider) => provider.patterns));
      const problems = [
        ...new Set(
          entries
            .filter((entry) => entry.route.render === 'server' && !provided.has(entry.basePattern))
            .map((entry) => `데이터 페이지 ${entry.basePattern}에 제공자가 없습니다`),
        ),
        ...[...provided]
          .filter((pattern) => !entries.some((entry) => entry.basePattern === pattern))
          .map((pattern) => `제공자의 주소 ${pattern}가 라우트 목록에 없습니다`),
      ];
      if (problems.length > 0) {
        throw new Error(
          `라우트 목록과 제공자의 주소가 서로 맞지 않습니다:\n  ${problems.join('\n  ')}`,
        );
      }
      loaded = { manifest, entries };
    }
    return loaded;
  }

  const read = (...segments: string[]) => readFileSync(path.join(distDir, ...segments), 'utf8');
  const messagesOf = (locale: string) => (locale === 'en' ? MESSAGES.en : MESSAGES.ko);
  const siteNameOf = (locale: string) => (options.siteName[locale] ?? '').trim();
  /** 켠 다른 언어의 사이트 이름 메타와, 방문자의 가입을 받지 않는 사이트의 메타 (`FirstHtml.publicMeta`) */
  const publicMetas = async (
    locale: string,
    locales: readonly string[],
    request: FakePageRequest,
  ): Promise<string> => {
    const names = locales
      .filter((other) => other !== locale)
      .map(
        (other) =>
          `\n    <meta name="kasl-site-name-${other}" content="${escapeHtml(siteNameOf(other))}" />`,
      );
    const signup = (await request.fetchApi(SIGNUP_OPTIONS_URL)) as { signupMode: string } | null;
    const closed = signup?.signupMode === 'CLOSED' || signup?.signupMode === 'INVITE';
    return names.join('') + (closed ? '\n    <meta name="kasl-no-signup" content="true" />' : '');
  };
  const fullTitle = (pageTitle: string | null, siteName: string) => {
    if (pageTitle === null || pageTitle.trim() === '') return siteName;
    return siteName === '' ? pageTitle : `${pageTitle} - ${siteName}`;
  };

  function fill(template: string, locale: string, head: string, data: string): string {
    const withLang = template.replace(HTML_LANG, () => `<html lang="${escapeHtml(locale)}"`);
    return replaceOnce(replaceOnce(withLang, HEAD_MARK, head), DATA_MARK, data);
  }

  function bodyOf(body: NonNullable<FakePage['body']>, prefix: string, locale: string): string {
    const titleLang = body.titleLang ?? null;
    const lang =
      titleLang === null || titleLang === '' || titleLang.toLowerCase() === locale.toLowerCase()
        ? ''
        : ` lang="${escapeHtml(titleLang)}"`;
    let html = `<div data-kasl-ssr><h1${lang}>${escapeHtml(body.title)}</h1>`;
    if (body.date !== undefined && body.date !== null) {
      // 한국 시간의 날짜 (`KstTime.toDate`)
      const date = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(
        new Date(body.date),
      );
      html += `<time datetime="${escapeHtml(new Date(body.date).toISOString())}">${escapeHtml(date)}</time>`;
    }
    // 본문 HTML은 서버의 출력본이라 이스케이프하지 않는다
    html += body.html ?? '';
    for (const text of body.texts ?? []) html += `<p>${escapeHtml(text)}</p>`;
    const links = body.links ?? [];
    if (links.length > 0) {
      html += '<ul>';
      for (const link of links) {
        html += `<li><a href="${escapeHtml(localized(link.href, prefix))}">${escapeHtml(link.text)}</a></li>`;
      }
      html += '</ul>';
    }
    return `${html}</div>`;
  }

  function send(
    request: IncomingMessage,
    response: ServerResponse,
    status: number,
    contentType: string,
    body: string | Buffer,
    headers: Record<string, string | string[]> = {},
  ): void {
    response.statusCode = status;
    response.setHeader('Content-Type', contentType);
    for (const [name, value] of Object.entries(headers)) response.setHeader(name, value);
    response.end(request.method === 'HEAD' ? undefined : body);
  }

  /** 첫 HTML을 만들 주소 하나. 가짜 공개 API는 이 브라우저의 쿠키(상태)로 부른다 */
  function requestOf(
    request: IncomingMessage,
    cookies: string[],
    target: Pick<FakePageRequest, 'pattern' | 'params' | 'locale' | 'query'>,
  ): FakePageRequest {
    const { manifest } = load();
    const origin = `http://${request.headers.host ?? '127.0.0.1'}`;
    const defaultLocale = target.locale === manifest.site.defaultLocale;
    return {
      ...target,
      pageNumber: pageNumber(target.query),
      apiUrl(apiPath, query = {}) {
        const sorted = new Map(Object.entries(query).sort(([a], [b]) => (a < b ? -1 : 1)));
        if (!defaultLocale) sorted.set('locale', target.locale);
        const pairs = [...sorted].sort(([a], [b]) => (a < b ? -1 : 1));
        // 자바의 `URLEncoder`와 같은 모양(빈칸은 `+`)
        const search = new URLSearchParams(pairs).toString();
        return search === '' ? apiPath : `${apiPath}?${search}`;
      },
      async fetchApi(apiUrl) {
        const cookie = [request.headers.cookie, ...cookies.map((value) => value.split(';')[0])]
          .filter((value) => value !== undefined && value !== '')
          .join('; ');
        const reply = await fetch(
          `${origin}${apiUrl}`,
          cookie === '' ? {} : { headers: { cookie } },
        );
        cookies.push(...reply.headers.getSetCookie());
        if (reply.status === 404) return null;
        if (!reply.ok) throw new Error(`${apiUrl}: ${reply.status}`);
        return (await reply.json()) as unknown;
      },
    };
  }

  /** 초기 데이터의 `<script>`. 없으면 빈 글자 */
  function dataScript(entries: readonly { url: string; data: unknown }[]): string {
    return entries.length === 0
      ? ''
      : `<script type="application/json" id="kasl-data">${jsonForScript(
          JSON.stringify({ queries: entries }),
        )}</script>`;
  }

  async function notFound(
    request: IncomingMessage,
    response: ServerResponse,
    pathname: string,
    cookies: string[],
  ): Promise<void> {
    const { manifest } = load();
    const locale =
      manifest.site.locales.find((candidate) => {
        const prefix = prefixOf(candidate, manifest);
        return prefix !== '' && (pathname === prefix || pathname.startsWith(`${prefix}/`));
      }) ?? manifest.site.defaultLocale;
    const messages = messagesOf(locale);
    // 메뉴에 있는데 내용이 없는 페이지는 화면과 같은 "준비 중" 문구다
    const pending = manifest.menuPaths.some(
      (path) => localized(path, prefixOf(locale, manifest)) === pathname,
    );
    const title = pending ? messages.pendingTitle : messages.notFoundTitle;
    const lead = pending ? messages.pendingBody : messages.notFoundBody;
    // 404 HTML 템플릿에도 레이아웃이 그려진다: 레이아웃의 초기 데이터를 같이 싣는다
    const layoutRequest = requestOf(request, cookies, {
      pattern: '',
      params: {},
      locale,
      query: new URLSearchParams(),
    });
    const head =
      `<title>${escapeHtml(fullTitle(title, siteNameOf(locale)))}</title>` +
      `\n    <meta name="kasl-site-name" content="${escapeHtml(siteNameOf(locale))}" />` +
      (await publicMetas(locale, manifest.site.locales, layoutRequest)) +
      '\n    <meta name="robots" content="noindex" />';
    const body =
      `<div data-kasl-ssr><h1>${escapeHtml(title)}</h1>` +
      `<p>${escapeHtml(lead)}</p>` +
      `<p><a href="${escapeHtml(localized('/', prefixOf(locale, manifest)))}">${escapeHtml(messages.notFoundHome)}</a></p></div>`;
    const template = replaceOnce(
      read(manifest.clientDir, manifest.templates.public),
      BODY_MARK,
      body,
    );
    const layout = [
      ...(await coreLayoutData(layoutRequest)),
      ...((await options.layoutData?.(layoutRequest)) ?? []),
    ];
    send(request, response, 404, HTML, fill(template, locale, head, dataScript(layout)), {
      'Cache-Control': 'no-store',
      'X-Robots-Tag': 'noindex',
      'Content-Security-Policy': contentSecurityPolicy(manifest.inlineScriptHashes.public),
      ...(cookies.length > 0 ? { 'Set-Cookie': cookies } : {}),
    });
  }

  return async function handle(
    request: IncomingMessage,
    response: ServerResponse,
    next: () => void,
  ): Promise<void> {
    const url = new URL(request.url ?? '/', 'http://fake.invalid');
    const pathname = url.pathname;
    if (pathname === '/api' || pathname.startsWith('/api/') || pathname.startsWith('/__fake/')) {
      next();
      return;
    }
    if (request.method !== 'GET' && request.method !== 'HEAD') {
      send(request, response, 405, 'text/plain;charset=UTF-8', '', { Allow: 'GET, HEAD' });
      return;
    }
    const { manifest, entries } = load();
    const { adminPath } = options;
    const origin = `http://${request.headers.host ?? '127.0.0.1'}`;
    /** 가짜 API가 처음 온 브라우저에 내린 쿠키. 첫 HTML의 응답에 실어 같은 상태를 이어 쓰게 한다 */
    const cookies: string[] = [];

    if (pathname === adminPath || pathname.startsWith(`${adminPath}/`)) {
      if (manifest.templates.admin === null) {
        await notFound(request, response, pathname, cookies);
        return;
      }
      const head =
        `<title>${escapeHtml(fullTitle(MESSAGES.ko.admin, siteNameOf('ko')))}</title>` +
        `\n    <meta name="kasl-site-name" content="${escapeHtml(siteNameOf('ko'))}" />` +
        '\n    <meta name="robots" content="noindex" />' +
        `\n    <meta name="kasl-admin-base" content="${escapeHtml(adminPath)}" />`;
      send(
        request,
        response,
        200,
        HTML,
        replaceOnce(read(manifest.clientDir, manifest.templates.admin), HEAD_MARK, head),
        {
          'Cache-Control': 'no-store',
          'X-Robots-Tag': 'noindex',
          'Content-Security-Policy': contentSecurityPolicy(manifest.inlineScriptHashes.admin),
        },
      );
      return;
    }
    if (pathname === '/robots.txt') {
      send(request, response, 200, 'text/plain;charset=UTF-8', 'User-agent: *\nDisallow: /api\n', {
        'Cache-Control': 'no-cache',
      });
      return;
    }
    if (pathname.length > 1 && pathname.endsWith('/')) {
      const target = pathname.replace(/\/+$/, '') || '/';
      response.statusCode = 301;
      response.setHeader('Location', `${target.startsWith('//') ? '/' : target}${url.search}`);
      response.end();
      return;
    }
    // 정적 파일: HTML 템플릿(index.html, admin.html)은 내주지 않는다
    if (isSafeStaticPath(pathname)) {
      const name = pathname.slice(1);
      const templates = [manifest.templates.public, manifest.templates.admin];
      const candidates = [
        templates.includes(name) ? null : path.join(distDir, manifest.clientDir, name),
        options.sampleDir !== undefined && /^sample-[a-z0-9-]+\.svg$/.test(name)
          ? path.join(options.sampleDir, name)
          : null,
      ];
      const file = candidates.find(
        (candidate) => candidate !== null && existsSync(candidate) && statSync(candidate).isFile(),
      );
      if (typeof file === 'string') {
        send(
          request,
          response,
          200,
          CONTENT_TYPES[path.extname(file)] ?? 'application/octet-stream',
          readFileSync(file),
          {
            'Cache-Control': pathname.startsWith('/assets/')
              ? 'public, max-age=31536000, immutable'
              : 'no-cache',
          },
        );
        return;
      }
    }

    let match: { entry: Entry; params: Record<string, string> } | undefined;
    for (const entry of entries) {
      const found = entry.regex.exec(pathname);
      if (found === null) continue;
      try {
        match = {
          entry,
          params: Object.fromEntries(
            entry.names.map((name, index) => [name, decodeURIComponent(found[index + 1] ?? '')]),
          ),
        };
      } catch {
        // 깨진 퍼센트 인코딩: 없는 주소로 본다
      }
      break;
    }
    if (match === undefined) {
      // 그 언어로 제공하지 않는 페이지(라우트의 locales): 제공하는 언어의 같은 주소로 302 (`RouteTable.unavailable`)
      const requested =
        manifest.site.locales.find((locale) => {
          const prefix = prefixOf(locale, manifest);
          return prefix !== '' && (pathname === prefix || pathname.startsWith(`${prefix}/`));
        }) ?? manifest.site.defaultLocale;
      const rest = pathname.slice(prefixOf(requested, manifest).length) || '/';
      const order = [
        manifest.site.defaultLocale,
        ...manifest.site.locales.filter((locale) => locale !== manifest.site.defaultLocale),
      ];
      for (const locale of order) {
        if (locale === requested) continue;
        const candidate = localized(rest, prefixOf(locale, manifest));
        const provided = entries.find((entry) => entry.regex.test(candidate));
        if (provided?.route.locale === locale) {
          response.statusCode = 302;
          response.setHeader('Cache-Control', 'no-cache');
          response.setHeader('X-Robots-Tag', 'noindex');
          response.setHeader(
            'Location',
            `${candidate}?${new URLSearchParams({ unavailable: requested }).toString()}`,
          );
          response.end();
          return;
        }
      }
      await notFound(request, response, pathname, cookies);
      return;
    }

    const { entry, params } = match;
    const { route } = entry;
    const locale = route.locale;
    const prefix = prefixOf(locale, manifest);
    const provider = options.providers.find((candidate) =>
      candidate.patterns.includes(entry.basePattern),
    );
    const pageRequest = requestOf(request, cookies, {
      pattern: entry.basePattern,
      params,
      locale,
      query: url.searchParams,
    });
    const page = provider === undefined ? null : await provider.page(pageRequest);
    if (page === null && route.render !== 'prerender') {
      await notFound(request, response, pathname, cookies);
      return;
    }

    const siteName = siteNameOf(locale);
    let pageTitle = page?.title ?? route.title;
    const search = searchTitleQuery(page?.search);
    if (pageTitle !== null && search !== null) {
      pageTitle =
        pageRequest.pageNumber > 1
          ? messagesOf(locale).searchPage(search, pageTitle, pageRequest.pageNumber)
          : messagesOf(locale).search(search, pageTitle);
    } else if (
      pageTitle !== null &&
      (page?.paged === true || Object.keys(params).length === 0) &&
      pageRequest.pageNumber > 1
    ) {
      pageTitle = messagesOf(locale).page(pageTitle, pageRequest.pageNumber);
    }
    const concrete =
      route.pattern
        .split('/')
        .filter((segment) => segment !== '')
        .map((segment) =>
          segment === '*'
            ? (params['*'] ?? '')
            : segment.startsWith(':')
              ? encodeURIComponent(params[segment.slice(1)] ?? '')
              : segment,
        )
        .map((segment) => `/${segment}`)
        .join('') || '/';
    const canonical = `${origin}${concrete}${pageRequest.pageNumber > 1 ? `?page=${pageRequest.pageNumber}` : ''}`;
    const indent = '\n    ';
    let head = `<title>${escapeHtml(fullTitle(pageTitle, siteName))}</title>`;
    head += `${indent}<meta name="kasl-site-name" content="${escapeHtml(siteName)}" />`;
    head += await publicMetas(locale, manifest.site.locales, pageRequest);
    if (route.description !== null) {
      head += `${indent}<meta name="description" content="${escapeHtml(route.description)}" />`;
    }
    const searched =
      page?.search !== undefined && page.search !== null && page.search.trim() !== '';
    if (route.noindex || searched) {
      // 라우트가 검색에서 뺀 화면과 검색 결과(`PageMeta.withSearch`)는 색인하지 않는다
      head += `${indent}<meta name="robots" content="noindex, follow" />`;
    }
    head += `${indent}<link rel="canonical" href="${escapeHtml(canonical)}" />`;
    head += `${indent}<meta property="og:title" content="${escapeHtml(pageTitle ?? siteName)}" />`;
    head += `${indent}<meta property="og:url" content="${escapeHtml(canonical)}" />`;
    if (siteName !== '') {
      head += `${indent}<meta property="og:site_name" content="${escapeHtml(siteName)}" />`;
    }

    const body = page?.body ?? null;
    const template =
      route.render === 'prerender' && route.file !== null
        ? read(manifest.prerenderDir, route.file)
        : replaceOnce(
            read(manifest.clientDir, manifest.templates.public),
            BODY_MARK,
            body === null ? '' : bodyOf(body, prefix, locale),
          );
    const data = dataScript([
      ...(page?.initialData ?? []),
      ...(await coreLayoutData(pageRequest)),
      ...((await options.layoutData?.(pageRequest)) ?? []),
    ]);
    const html = fill(template, locale, head, data);
    send(request, response, 200, HTML, html, {
      'Cache-Control': 'no-cache',
      ETag: `"${createHash('sha256').update(html).digest('base64url').slice(0, 22)}"`,
      'Content-Security-Policy': contentSecurityPolicy(manifest.inlineScriptHashes.public),
      ...(cookies.length > 0 ? { 'Set-Cookie': cookies } : {}),
    });
  };
}

/**
 * 빌드 결과를 백엔드처럼 내주는 미리보기 서버 플러그인 (`vite preview`). 개발 서버와 빌드에는 아무 일도 하지 않는다.
 * 가짜 API(`fakeAdminApi`) 뒤에 놓는다: `/api/**`는 그쪽이 먼저 답한다.
 */
export function fakeFirstHtml(options: FakeFirstHtmlOptions): Plugin {
  return {
    name: 'kasl-fake-first-html',
    configurePreviewServer(server) {
      const handle = createHandler(server.config.root, options);
      server.middlewares.use((request, response, next) => {
        handle(request, response, next).catch((error: unknown) => {
          response.statusCode = 500;
          response.setHeader('Content-Type', 'text/plain;charset=UTF-8');
          response.end(error instanceof Error ? (error.stack ?? error.message) : String(error));
        });
      });
    },
  };
}
