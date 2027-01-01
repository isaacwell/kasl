import { skipToken, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  type ReactNode,
  createContext,
  useCallback,
  useContext,
  useEffect,
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import {
  Link,
  NavigationType,
  Outlet,
  matchPath,
  useLocation,
  useMatches,
  useNavigationType,
  useParams,
} from 'react-router';
import { api } from '../api/client.ts';
import { isApiError } from '../api/errors.ts';
import { apiKey, isLocaleBoundKey, localizedApiUrl } from '../api/query.ts';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { takeEarlyPresses } from '../headless/early-press.ts';
import { type RenderLink, RenderLinkProvider } from '../headless/link.tsx';
import { type LocalizedText, localize } from '../i18n/dictionary.ts';
import { kaslI18n } from '../i18n/messages/index.ts';
import { LocaleProvider } from '../i18n/react.tsx';
import { WAIT_CLASS } from '../theme/inline-scripts.ts';
import {
  type KaslHandle,
  formatTitle,
  isDataTitle,
  localizedPath,
  searchTitleQuery,
  UNAVAILABLE_LOCALE_PARAM,
} from './routes.ts';
import { useHydrated } from '../site/DataSection.tsx';
import { readPageNav } from './page-nav.ts';
import { createScrollMemory, restoresScroll, scrollKey } from './scroll.ts';
import { fragmentId } from '../site/section-links.ts';

/** 켜진 언어 하나와 그 주소 접두어. 언어 전환 링크를 만드는 데 쓴다 */
export interface ShellLocale {
  locale: string;
  /** 기본 언어는 빈 문자열 */
  prefix: string;
}

interface ShellContext {
  /** 본문 `<h1>`이 그려졌다고 알린다. 이동 뒤 한 번만 초점을 받는다. */
  headingReady: (element: HTMLElement) => void;
  /** 감춰 두었던 본문이 보였다고 알린다(`useBodyRevealed`). 이 이동에서 복원한 스크롤을 한 번 더 맞춘다 */
  bodyRevealed: () => void;
  /** 이 문서를 연 주소의 경로. 서버가 이미 답한 주소다 */
  documentPath: string;
  /** 서버가 이 문서를 404로 응답했는지 */
  documentNotFound: boolean;
  locale: string;
  prefix: string;
  locales: readonly ShellLocale[];
  /** 라우트마다 제공하는 언어 */
  routes: readonly RouteAvailability[];
  /** 지금 라우트를 제공하는 언어. 라우트가 알리지 않았으면 켠 언어 전부 */
  routeLocales: readonly string[];
  /** 화면이 자기 데이터로 문서 제목을 정한다(`usePageTitle`). `null`이면 라우트의 제목으로 돌아간다 */
  overrideTitle: (override: TitleOverride | null) => void;
  /** 화면이 검색 결과 목록임을 알린다(`useSearchTitle`). `null`이면 검색이 아니다 */
  searchTitle: (search: TitleOverride | null) => void;
  /** 자리 값이 있는 주소의 화면이 쪽을 나눈 목록임을 알린다(`usePagedTitle`). 값은 그 화면의 경로, `null`이면 목록이 아니다 */
  pagedTitle: (pathname: string | null) => void;
}

/** 화면이 정한 제목과 그 화면의 경로. 다른 경로로 옮기면 쓰지 않는다 */
interface TitleOverride {
  pathname: string;
  title: string;
}

/** 라우트 하나가 제공하는 언어 (메뉴가 그 언어에 없는 페이지를 숨기는 데 쓴다) */
export interface RouteAvailability {
  /** 언어 접두어를 뺀 주소 패턴 */
  path: string;
  locales: readonly string[];
}

const NO_LOCALES: readonly ShellLocale[] = [];
const NO_ROUTES: readonly RouteAvailability[] = [];

/** 서버(`PublicPageRequest.pageNumber`)가 받는 쪽 번호의 상한 */
const MAX_PAGE = 10_000;

/**
 * 주소의 쿼리 `page`에서 쪽 번호(1부터)를 읽는다. 없거나 틀린 값이면 1이다.
 * 서버의 첫 HTML(`PublicPageRequest.pageNumber`)과 같은 규칙이라, 같은 주소에서 서버와 화면이 같은 쪽을 본다:
 * 숫자만, 다섯 자리까지, 1~10000.
 */
export function pageNumberOf(search: string | URLSearchParams): number {
  const value = (typeof search === 'string' ? new URLSearchParams(search) : search).get('page');
  if (value === null || value === '' || value.length > 5 || !/^[0-9]+$/.test(value)) return 1;
  return Math.min(Math.max(Number(value), 1), MAX_PAGE);
}

const Context = createContext<ShellContext | null>(null);

/** 고정 제목 라우트에서 쓰는, 아무것도 부르지 않는 쿼리의 키 */
const NO_DATA_TITLE_KEY: readonly string[] = ['kasl', 'no-data-title'];

function useShell(): ShellContext {
  const shell = useContext(Context);
  if (shell === null) throw new Error('RouterShell 밖에서는 쓸 수 없습니다');
  return shell;
}

function isKaslHandle(handle: unknown): handle is KaslHandle {
  return typeof handle === 'object' && handle !== null && 'title' in handle && 'locale' in handle;
}

export interface RouterShellProps {
  /** 제목 뒤에 붙는 사이트 이름 */
  siteName: LocalizedText;
  /**
   * 자리 값이 없는 주소(목록, 고정 페이지)의 2쪽부터 제목에 쪽 번호를 붙인다: "공지사항 2쪽" (KWCAG 6.4.2).
   * 자리 값이 있는 주소(`/boards/:slug`)는 화면이 `usePagedTitle()`로 목록임을 알릴 때만 붙인다.
   * 서버의 첫 HTML과 같은 규칙이다(`kasl.web.title.page`, `PageMeta.withPaging`). 공개 화면이 켠다.
   */
  pageTitles?: boolean;
  /** 켜진 언어와 주소 접두어. 주면 `useLocaleLinks`가 언어 전환 링크를 만든다 */
  locales?: readonly ShellLocale[];
  /** 라우트마다 제공하는 언어. 주면 `useRouteAvailable`이 그 언어에 없는 페이지를 알려 준다 */
  routes?: readonly RouteAvailability[];
  /** 기본은 `<Outlet />` */
  children?: ReactNode;
}

/** 혼자 눌려서는 화면을 다루는 것이 아닌 수식키 */
const MODIFIER_KEYS = new Set(['Alt', 'Control', 'Shift', 'Meta', 'AltGraph']);

/** Tab 순서에 넣지 않고 코드로만 초점을 준다. 초점이 떠나면 `tabindex`를 지운다 (심사 11-3 대비) */
function focusOnce(element: HTMLElement): void {
  if (!element.hasAttribute('tabindex')) {
    element.tabIndex = -1;
    element.addEventListener(
      'blur',
      () => {
        element.removeAttribute('tabindex');
      },
      { once: true },
    );
  }
  // 코드가 옮긴 초점이라는 표시를 남긴다. 세션 활동 신호가 이것을 사용자의 활동으로 세지 않는다(세면 자동 접속차단이 무력해진다)
  focusByCode(element, { preventScroll: true });
}

/** 쪽 이동 뒤 목록의 처음으로 스크롤과 초점을 옮긴다. 옮길 곳이 아직 없으면 거짓 */
function moveToList(listId: string | null): boolean {
  const list = listId === null ? null : document.getElementById(listId);
  if (list !== null) {
    // jsdom에는 scrollIntoView가 없다. 고정한 머리글의 높이는 문서의 scroll-padding이 뺀다
    if (typeof list.scrollIntoView === 'function') {
      list.scrollIntoView({ block: 'start', behavior: 'instant' });
    }
    focusOnce(list);
    return true;
  }
  // 목록의 자리를 주지 않았거나, 화면에 목록이 없다(마지막 쪽을 넘은 주소)
  const heading = document.querySelector<HTMLElement>('[data-kasl-heading]');
  if (heading === null) return false;
  window.scrollTo(0, 0);
  focusOnce(heading);
  return true;
}

/** 기본 UI의 링크(`LinkButton`·`TextLink`·`Breadcrumb`의 `to`)를 React Router의 링크로 그린다 */
const routerLink: RenderLink = (props) => <Link {...props} />;

/**
 * 코어 라우터 감싸개. SPA 이동에서 브라우저가 해 주지 않는 일을 한곳에서 한다.
 *
 * - 제목: 라우트 선언으로 `document.title`을 직접 바꾼다. React 19의 `<title>`은 서버가 넣은 제목과 겹쳐
 *   두 개가 남으므로 쓰지 않는다. 데이터 제목은 로딩 중에 "불러오는 중"을 보인다.
 * - 초점: 주소(경로)가 바뀐 이동 뒤, 본문 `<h1>`(`PageHeading`)이 그려지면 한 번만 옮긴다.
 *   로딩 화면의 요소는 곧 사라지므로 거기에는 옮기지 않는다. 첫 진입에도 옮기지 않는다.
 * - 쪽 이동(`pageNavState`를 준 링크): 경로가 같아도 목록의 처음으로 스크롤과 초점을 옮긴다. 쪽 번호는 목록의 끝에 있어, 그대로 두면 새
 *   쪽의 끝부터 보인다. 검색 조건만 변경하는 이동은 옮기지 않는다.
 * - 스크롤: 새 이동은 맨 위로, 뒤로·앞으로 가기와 새로 고침은 본문이 그려진 뒤에 이전 위치로.
 * - 언어: `<html lang>`을 라우트의 언어로 맞춘다.
 */
export function RouterShell({
  siteName,
  pageTitles = false,
  locales = NO_LOCALES,
  routes = NO_ROUTES,
  children,
}: RouterShellProps) {
  const matches = useMatches();
  const location = useLocation();
  const params = useParams();
  const navigationType = useNavigationType();

  const [documentPath] = useState(location.pathname);
  const [documentNotFound] = useState(servedNotFound);

  const handle = matches.findLast((match) => isKaslHandle(match.handle))?.handle;
  if (!isKaslHandle(handle)) throw new Error(`제목 선언이 없는 라우트: ${location.pathname}`);
  const { locale, prefix, title } = handle;
  const routeLocales = handle.locales ?? locales.map((entry) => entry.locale);

  // 모든 요청에 화면의 언어를 싣는다: 서버의 오류 문구와 동의 항목의 이름이 화면과 같은 언어로 온다. 자식의 조회는 모든
  // layout effect 뒤에 시작하므로 첫 요청부터 붙는다
  useLayoutEffect(
    () => api.use({ requestLocale: () => (prefix === '' ? null : locale) }),
    [locale, prefix],
  );
  // 언어를 바꾸면 주소에 언어가 없는 조회(회원의 내 정보, 가입 설정 등)는 앞 언어의 문구를 들고 있다: 다시 받는다.
  // 앞 화면의 조회가 모두 풀린 뒤(passive effect)에 해야 앞 언어의 캐시에 새 언어의 응답이 들어가지 않는다
  const queryClient = useQueryClient();
  const queriedLocale = useRef(locale);
  useEffect(() => {
    if (queriedLocale.current === locale) return;
    queriedLocale.current = locale;
    void queryClient.invalidateQueries({ predicate: (query) => isLocaleBoundKey(query.queryKey) });
  }, [locale, queryClient]);

  // 제목
  // 화면의 `useApiUrl()`과 같은 규칙으로 언어를 붙인다. 그래야 기본 언어가 아닌 화면에서도 제목과 화면이 캐시를 함께 쓴다
  const titleApi = isDataTitle(title) ? title.api(params, locale) : null;
  const titleUrl =
    titleApi === null || prefix === '' ? titleApi : localizedApiUrl(titleApi, locale, '');
  const titleQuery = useQuery({
    queryKey: titleUrl === null ? NO_DATA_TITLE_KEY : apiKey(titleUrl),
    queryFn: titleUrl === null ? skipToken : ({ signal }) => api.get(titleUrl, { signal }),
  });
  // 화면이 정한 제목(`usePageTitle`)은 그 화면의 경로에서만 쓴다
  const [override, overrideTitle] = useState<TitleOverride | null>(null);
  let pageTitle: string;
  if (override !== null && override.pathname === location.pathname) pageTitle = override.title;
  else if (!isDataTitle(title)) pageTitle = localize(title, locale);
  else if (titleQuery.data !== undefined) pageTitle = title.from(titleQuery.data as never, locale);
  // 없는 글은 오류가 아니라 404 화면이다. 서버의 404 첫 HTML과 제목이 같다
  else if (isApiError(titleQuery.error, 'not-found')) {
    pageTitle = kaslI18n.t(locale, 'kasl.route.notFound');
  } else if (titleQuery.isError) pageTitle = kaslI18n.t(locale, 'kasl.route.error');
  else pageTitle = kaslI18n.t(locale, 'kasl.route.loading');
  // 검색 결과 목록은 검색어마다 제목이 다르다(`useSearchTitle`). 서버의 `PageMeta.withSearch`와 같은 규칙이다
  const [search, searchTitle] = useState<TitleOverride | null>(null);
  const searchQuery =
    search !== null && search.pathname === location.pathname
      ? searchTitleQuery(search.title)
      : null;
  // 쪽 번호가 다른 목록은 제목도 다르다. 서버와 같이 자리 값이 없는 주소와, 자리 값이 있어도 화면이 목록이라고
  // 알린 주소(`usePagedTitle`, 서버의 `PageMeta.withPaging`)에 붙인다(검색 결과는 늘 붙인다)
  const [paged, pagedTitle] = useState<string | null>(null);
  const pagedList = Object.keys(params).length === 0 || paged === location.pathname;
  const pageNumber = pageTitles ? pageNumberOf(location.search) : 1;
  if (searchQuery !== null) {
    pageTitle =
      pageNumber > 1
        ? kaslI18n.t(locale, 'kasl.route.titleSearchPage', {
            query: searchQuery,
            title: pageTitle,
            page: pageNumber,
          })
        : kaslI18n.t(locale, 'kasl.route.titleSearch', { query: searchQuery, title: pageTitle });
  } else if (pageNumber > 1 && pagedList) {
    pageTitle = kaslI18n.t(locale, 'kasl.route.titlePage', { title: pageTitle, page: pageNumber });
  }
  const documentTitle = formatTitle(pageTitle, localize(siteName, locale));

  useEffect(() => {
    document.title = documentTitle;
  }, [documentTitle]);

  useEffect(() => {
    document.documentElement.lang = locale;
  }, [locale]);

  // 서버 본문 숨김을 푼다: React가 첫 화면을 커밋했다
  useLayoutEffect(() => {
    document.documentElement.classList.remove(WAIT_CLASS);
  }, []);

  // 준비되기 전에 누른 펼침 버튼을 이제 누른다. 꺼내기는 커밋하는 동안 한다: 이 뒤의 누름은 React가 받으므로 두 번 처리하지 않는다
  useLayoutEffect(() => {
    queueMicrotask(takeEarlyPresses());
  }, []);

  // 화면이 누름을 받을 준비가 됐다는 표시. E2E가 기다린다(`testing/e2e-real`의 `waitUntilReady`)
  useEffect(() => {
    const { dataset } = document.documentElement;
    dataset['kaslReady'] = '';
    return () => {
      delete dataset['kaslReady'];
    };
  }, []);

  // 초점: 경로가 바뀐 이동만 대상이다. 쿼리 문자열만 바뀐 것은 같은 페이지 안의 변화다(쪽 이동은 아래 스크롤과 함께 목록으로 옮긴다).
  const pendingFocus = useRef(false);
  const lastPath = useRef(location.pathname);
  // 지금 주소의 조각. <h1>에 초점을 줄 때 본다(아래 headingReady)
  const currentHash = useRef(location.hash);
  useLayoutEffect(() => {
    currentHash.current = location.hash;
  }, [location.hash]);
  useLayoutEffect(() => {
    if (lastPath.current !== location.pathname) {
      lastPath.current = location.pathname;
      pendingFocus.current = true;
      // 서버가 첫 HTML에 넣은 표시(`PublicPage.withFlag`)는 그 주소의 것이다
      document.documentElement.removeAttribute('data-kasl-page-flags');
    }
  }, [location.pathname]);

  // 스크롤
  const scrollMemory = useMemo(() => createScrollMemory(), []);
  const pendingScroll = useRef<number | null>(null);
  // 이 이동에서 복원한 위치. 감춰 두었던 본문이 나중에 보이면(`bodyRevealed`) 한 번 더 맞춘다
  const restoredScroll = useRef<{ key: string; y: number } | null>(null);
  const currentKey = useRef(scrollKey(location));
  const scrollPath = useRef<string | null>(null);
  // 쪽을 옮겼는데 새 쪽을 불러오는 동안 목록이 화면에 없다: 그려지면 옮기려고 지켜본다
  const listWatch = useRef<MutationObserver | null>(null);
  useEffect(
    () => () => {
      listWatch.current?.disconnect();
    },
    [],
  );

  useLayoutEffect(() => {
    history.scrollRestoration = 'manual';
    const onScroll = () => {
      scrollMemory.save(currentKey.current, window.scrollY);
    };
    window.addEventListener('scroll', onScroll, { passive: true });
    window.addEventListener('pagehide', scrollMemory.persist);
    return () => {
      window.removeEventListener('scroll', onScroll);
      window.removeEventListener('pagehide', scrollMemory.persist);
    };
  }, [scrollMemory]);

  // 복원을 미뤄 둔 사이(본문을 감춰 둔 동안)에 사용자가 먼저 누르거나 키를 누르거나 세로로 스크롤하면 그 복원은 버린다.
  // 그 뒤에 복원하면 포인터 밑의 화면이 움직여, 누르던 메뉴 링크가 다른 항목 위에서 떼어져 이동이 일어나지 않는다.
  // 이벤트가 이동보다 먼저 오므로(뒤로 가기 키, 링크 누름) 그 이동이 새로 정하는 복원은 지우지 않는다. 가로 휠(트랙패드의
  // 뒤로 가기 스와이프가 남기는 관성)과 수식키만 누른 것(단축키를 누르는 중)은 사용자가 화면을 다루기 시작한 것이 아니다
  useEffect(() => {
    const forget = () => {
      pendingScroll.current = null;
      restoredScroll.current = null;
      listWatch.current?.disconnect();
    };
    const onWheel = (event: WheelEvent) => {
      if (event.deltaY !== 0) forget();
    };
    const onKeyDown = (event: KeyboardEvent) => {
      if (!MODIFIER_KEYS.has(event.key)) forget();
    };
    const options = { capture: true, passive: true } as const;
    window.addEventListener('pointerdown', forget, options);
    window.addEventListener('touchstart', forget, options);
    window.addEventListener('keydown', onKeyDown, options);
    window.addEventListener('wheel', onWheel, options);
    return () => {
      window.removeEventListener('pointerdown', forget, options);
      window.removeEventListener('touchstart', forget, options);
      window.removeEventListener('keydown', onKeyDown, options);
      window.removeEventListener('wheel', onWheel, options);
    };
  }, []);

  useLayoutEffect(() => {
    const first = scrollPath.current === null;
    const samePath = scrollPath.current === location.pathname;
    scrollPath.current = location.pathname;
    currentKey.current = scrollKey(location);
    // 앞 이동에서 미뤄 둔 복원은 이 이동에 맞지 않는다(코드가 한 이동·리다이렉트 포함)
    pendingScroll.current = null;
    restoredScroll.current = null;
    listWatch.current?.disconnect();
    if (first && !restoresScroll()) {
      // 주소를 직접 입력하거나 다른 문서의 링크로 새로 연 화면이다. 라우터의 key가 앞에서 보던 문서와 같으므로 옛 위치를 지운다
      scrollMemory.save(currentKey.current, 0);
      return;
    }
    if (navigationType === NavigationType.Pop) {
      const saved = scrollMemory.read(scrollKey(location));
      if (saved === undefined) return;
      // 같은 페이지 안의 뒤로 가기는 본문이 이미 있으므로 바로, 아니면 본문 <h1>이 그려진 뒤에 복원한다
      if (samePath && !first) window.scrollTo(0, saved);
      else pendingScroll.current = saved;
    } else if (!samePath && location.hash === '') {
      window.scrollTo(0, 0);
    } else if (samePath) {
      const paging = readPageNav(location.state);
      if (paging === null || moveToList(paging.listId)) return;
      const watch = new MutationObserver(() => {
        if (moveToList(paging.listId)) watch.disconnect();
      });
      watch.observe(document.body, { childList: true, subtree: true });
      listWatch.current = watch;
    }
    // 이동마다 한 번만 판단한다. key가 이동을 대표하므로 다른 값은 의존성에 넣지 않는다.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [location.key]);

  const headingReady = useCallback((element: HTMLElement) => {
    if (pendingScroll.current !== null) {
      window.scrollTo(0, pendingScroll.current);
      restoredScroll.current = { key: currentKey.current, y: pendingScroll.current };
      pendingScroll.current = null;
    }
    if (!pendingFocus.current) return;
    pendingFocus.current = false;
    // 페이지가 주소의 조각(#id)이 가리키는 곳(그 안의 제목 등 포함)으로 이미 초점을 옮겼으면 그대로 둔다 (처리방침의 목차).
    // 본문을 감춰 두었다가 보이는 화면은 그 구역이 보인 커밋에서 먼저 옮긴다
    const active = document.activeElement;
    const fragment = fragmentId(currentHash.current);
    const target = fragment === '' ? null : document.getElementById(fragment);
    if (active instanceof HTMLElement && target !== null && target.contains(active)) {
      return;
    }
    focusOnce(element);
  }, []);

  // 제목은 먼저 보이고 본문만 감춰 두었다가 보이는 화면(관리자 대시보드): 제목이 알릴 때는 문서가 짧아 복원한 위치가 잘린다(그 위치는 스크롤 기록에도 잘린 값으로
  // 남는다). 본문이 보이면 그 이동에서 복원하려던 위치로 한 번 더 옮긴다
  const bodyRevealed = useCallback(() => {
    const restored = restoredScroll.current;
    restoredScroll.current = null;
    if (restored !== null && restored.key === currentKey.current) window.scrollTo(0, restored.y);
  }, []);

  const shell = useMemo(
    () => ({
      headingReady,
      bodyRevealed,
      documentPath,
      documentNotFound,
      locale,
      prefix,
      locales,
      routes,
      routeLocales,
      overrideTitle,
      searchTitle,
      pagedTitle,
    }),
    [
      headingReady,
      bodyRevealed,
      documentPath,
      documentNotFound,
      locale,
      prefix,
      locales,
      routes,
      routeLocales,
      overrideTitle,
      searchTitle,
      pagedTitle,
    ],
  );

  return (
    <Context.Provider value={shell}>
      <LocaleProvider value={locale}>
        <RenderLinkProvider render={routerLink}>{children ?? <Outlet />}</RenderLinkProvider>
      </LocaleProvider>
    </Context.Provider>
  );
}

/**
 * 화면이 이미 읽은 데이터로 문서 제목(`<title>`)을 정한다: "개인정보 처리방침 버전 3"처럼 라우트의 고정 제목보다 자세한 제목.
 *
 * 라우트의 데이터 제목(`dataTitle`)은 감싸개가 그 API를 **따로 조회**한다. 화면이 같은 주소를 다른 조건으로 읽거나
 * (편집 중에는 다시 불러오지 않기, 재인증을 거치는 클라이언트) 화면의 조회와 캐시를 나눠 쓰면 안 될 때는 이 훅을 쓴다:
 * 조회를 더하지 않고 화면이 가진 값만 넘긴다. `null`인 동안(불러오는 중)과 화면을 떠난 뒤에는 라우트의 제목이다.
 */
export function usePageTitle(title: string | null): void {
  const { overrideTitle } = useShell();
  const { pathname } = useLocation();
  useEffect(() => {
    if (title === null) return undefined;
    overrideTitle({ pathname, title });
    return () => {
      overrideTitle(null);
    };
  }, [overrideTitle, pathname, title]);
}

/**
 * 검색 결과 목록의 문서 제목을 "'검색어' 검색 결과 - 목록 제목"으로 짓는다(2쪽부터 "'검색어' 검색 결과 2쪽 - 목록 제목").
 * 목록 화면이 주소의 검색어(쿼리 `q`)를 그대로 넘긴다. 비었거나 공백뿐이면 검색이 아니다.
 * 검색어는 서버(`SearchPattern.forTitle`)와 같이 다듬어 30자에서 자른다. 서버의 첫 HTML은 기능이
 * `PageMeta.withSearch(검색어)`를 불러 같은 제목을 넣는다: 둘 중 하나만 하면 첫 HTML과 화면의 제목이 어긋난다.
 */
export function useSearchTitle(query: string | null | undefined): void {
  const { searchTitle } = useShell();
  const { pathname } = useLocation();
  const value = query ?? '';
  useEffect(() => {
    if (searchTitleQuery(value) === null) return undefined;
    searchTitle({ pathname, title: value });
    return () => {
      searchTitle(null);
    };
  }, [searchTitle, pathname, value]);
}

/**
 * 자리 값이 있는 주소의 목록(`/boards/:slug`)이 2쪽부터 문서 제목에 쪽 번호를 붙이게 한다: "자유게시판 2쪽" (KWCAG 6.4.2).
 * 자리 값이 없는 주소(`/notices`)는 부르지 않아도 붙는다. 자리 값이 있는 주소는 상세(`/notices/:id`)와 가를 수 없어 목록이
 * 알려야 한다. 서버의 첫 HTML은 기능이 `PageMeta.withPaging()`을 불러 같은 제목을 넣는다: 둘 중 하나만 하면 첫 HTML과 화면의
 * 제목이 어긋난다. 검색 결과(`useSearchTitle`)는 이것 없이도 쪽 번호를 붙인다.
 */
export function usePagedTitle(): void {
  const { pagedTitle } = useShell();
  const { pathname } = useLocation();
  useEffect(() => {
    pagedTitle(pathname);
    return () => {
      pagedTitle(null);
    };
  }, [pagedTitle, pathname]);
}

export interface PageHeadingProps {
  children: ReactNode;
  className?: string;
  /**
   * 본문이 다 그려졌는지. 기본 참. 거짓인 동안은 감싸개에 알리지 않아 뒤로 가기의 스크롤 복원과 초점 이동을 미룬다.
   * 제목을 먼저 그리고 본문을 감춰 두었다가 한 번에 보이는 화면(회원 내 정보)이 쓴다
   */
  ready?: boolean;
}

/**
 * 페이지 본문의 `<h1>`. 페이지 이동 뒤 감싸개가 여기로 초점을 옮겨 화면 낭독기가 새 제목을 읽게 한다.
 * 본문(데이터 포함)이 그려질 때만 렌더링한다. 로딩 화면에는 쓰지 않는다.
 */
export function PageHeading({ children, className, ready = true }: PageHeadingProps) {
  const ref = useRef<HTMLHeadingElement>(null);
  const { headingReady } = useShell();
  const { pathname } = useLocation();
  useEffect(() => {
    if (ready && ref.current !== null) headingReady(ref.current);
  }, [pathname, headingReady, ready]);
  return (
    <h1 ref={ref} className={className} data-kasl-heading="">
      {children}
    </h1>
  );
}

/**
 * 감춰 두었던 본문이 보였다고 감싸개에 알리는 함수를 돌려준다. 제목(`PageHeading`)이 본문보다 먼저 알려 뒤로 가기의 스크롤
 * 복원이 짧은 문서에서 잘렸으면, 본문이 보인 뒤 그 위치로 한 번 더 옮긴다. 본문을 보인 커밋의 레이아웃 효과에서 부른다
 */
export function useBodyRevealed(): () => void {
  return useShell().bodyRevealed;
}

/** 이 문서를 연 주소의 경로. 화면 안에서 옮겨 다녀도 그대로다 */
export function useDocumentPath(): string {
  return useShell().documentPath;
}

/** 서버의 404 첫 HTML에만 메타가 있다(백엔드 `FirstHtml.NOT_FOUND_META`) */
const servedNotFound = () =>
  typeof document !== 'undefined' && document.querySelector('meta[name="kasl-not-found"]') !== null;

/**
 * 지금 주소를 서버가 404로 응답했는지. 라우트에는 있지만 이 사이트가 제공하지 않는 화면이 확인한다: 회원의 API가 로그인을 요구하기 전에 없는
 * 페이지로 표시한다. 그 문서에서 다른 주소로 이동하면 false이고, 뒤로 이동해 그 주소로 돌아오면 다시 true다.
 */
export function useServedNotFound(): boolean {
  const { documentPath, documentNotFound } = useShell();
  const { pathname } = useLocation();
  return documentNotFound && pathname === documentPath;
}

/**
 * 지금 언어의 주소를 만드는 함수를 돌려준다. `to('/about')` → 영어 화면에서 `/en/about`.
 * 링크마다 접두어를 직접 붙이지 않게 한다.
 */
export function useLocalePath(): (path: string) => string {
  const { prefix } = useShell();
  return useCallback((path: string) => localizedPath(path, prefix), [prefix]);
}

/**
 * 다른 언어의 글로 가는 경로를 만드는 함수를 돌려준다: `path('/notices/3', 'en')` → `/en/notices/3`.
 * 여러 언어의 글이 한 목록에 섞이는 화면(회원의 "내가 쓴 댓글")이 쓴다. 언어가 비었거나 켜지 않은 언어면 지금 화면의 언어로 만든다.
 */
export function useLocalePathFor(): (path: string, locale: string) => string {
  const { prefix, locales } = useShell();
  return useCallback(
    (path: string, locale: string) =>
      localizedPath(path, locales.find((entry) => entry.locale === locale)?.prefix ?? prefix),
    [locales, prefix],
  );
}

/**
 * 지금 화면의 언어로 공개 API 주소를 만드는 함수를 돌려준다.
 * 기본 언어가 아닌 화면에서만 `locale` 쿼리를 붙인다: `api('/api/public/notices')` → 영어 화면에서 `…?locale=en`.
 * 화면의 `useQuery(apiQuery(api(…)))`와 서버가 넣는 초기 데이터가 같은 주소(캐시 키)를 쓰게 한다.
 */
export function useApiUrl(): (url: string) => string {
  const { locale, prefix } = useShell();
  return useCallback(
    // 접두어가 없으면 기본 언어의 화면이다
    (url: string) => (prefix === '' ? url : localizedApiUrl(url, locale, '')),
    [locale, prefix],
  );
}

/** 한 언어로만 있는 글의 언어: 사이트의 기본 언어다. 지금 화면이 그 언어인지도 함께 돌려준다 */
export function useDefaultLocale(): { locale: string; current: boolean } {
  const { locale, prefix, locales } = useShell();
  const defaultLocale = locales.find((entry) => entry.prefix === '')?.locale ?? locale;
  return { locale: defaultLocale, current: prefix === '' };
}

/** 언어 전환 링크 하나 */
export interface LocaleLink {
  /** BCP 47 표기. 링크의 `lang`·`hrefLang`에 쓴다 */
  locale: string;
  /** 그 언어의 말로 적은 이름 ("한국어", "English") */
  label: string;
  href: string;
  /** 지금 화면의 언어인지 */
  current: boolean;
}

/**
 * 언어 전환 링크를 만든다. 켜진 언어가 하나뿐이면 빈 배열이다.
 *
 * - 자리 값이 없는 주소(목록, 고정 페이지)는 같은 주소의 그 언어판으로 간다. 쪽 번호와 검색어는 가져가지 않는다
 *   (언어마다 글이 다르다).
 * - 글 상세처럼 자리 값이 있는 주소와 없는 주소(404)는 그 언어의 첫 화면으로 간다. 같은 묶음의 번역으로 가려면
 *   기능이 응답에 번역의 주소를 실어 링크를 직접 만든다.
 * - 언어 이름은 각 언어의 말로 적는다. 브라우저 언어로 저절로 옮기지 않는다(언어는 사용자가 고른다).
 */
export function useLocaleLinks(): LocaleLink[] {
  const { locale, prefix, locales } = useShell();
  const { pathname } = useLocation();
  const params = useParams();
  return useMemo(() => {
    if (locales.length < 2) return [];
    const fixed = Object.keys(params).length === 0;
    const base = fixed ? pathname.slice(prefix.length) || '/' : '/';
    return locales.map((entry) => ({
      locale: entry.locale,
      label:
        new Intl.DisplayNames([entry.locale], { type: 'language' }).of(entry.locale) ??
        entry.locale,
      href: localizedPath(base, entry.prefix),
      current: entry.locale === locale,
    }));
  }, [locale, locales, params, pathname, prefix]);
}

/** 주소 패턴의 순위: 글자 구간이 많을수록, 자리 값이 적을수록 먼저(서버의 `RouteTable`과 같다) */
function patternRank(path: string): number {
  const segments = path.split('/').filter((segment) => segment !== '');
  const params = segments.filter((segment) => segment.startsWith(':')).length;
  const splat = segments.includes('*');
  const literals = segments.length - params - (splat ? 1 : 0);
  return literals * 100 - params * 10 - (splat ? 1000 : 0);
}

/**
 * 주소(언어 접두어 없이)의 페이지가 그 언어로 있는지 알려 주는 함수를 돌려준다.
 * 메뉴는 `available('/about')`이 거짓인 항목을 숨긴다: 라우트의 `locales`에 지금 언어가 없는 페이지다.
 * 라우트 목록에 없는 주소(바깥 링크 등)는 참이다. 언어를 주지 않으면 지금 화면의 언어로 본다.
 */
export function useRouteAvailable(): (path: string, locale?: string) => boolean {
  const { locale: current, routes } = useShell();
  return useCallback(
    (path: string, locale: string = current) => {
      const pathname = path.split(/[?#]/)[0] ?? path;
      let found: RouteAvailability | undefined;
      let best = Number.NEGATIVE_INFINITY;
      for (const route of routes) {
        if (matchPath({ path: route.path, end: true }, pathname) === null) continue;
        const rank = patternRank(route.path);
        if (rank > best) {
          best = rank;
          found = route;
        }
      }
      return found === undefined || found.locales.includes(locale);
    },
    [current, routes],
  );
}

/** 제공하지 않는 언어로 왔다가 옮겨 온 화면에 보일 안내 */
export interface UnavailableLocaleNotice {
  /** "This page is only available in Korean"처럼 요청한 언어로 적은 글 */
  text: string;
  /** 글의 언어(요청한 언어). 안내 요소의 `lang`에 넣는다 (WCAG 3.1.2) */
  lang: string;
}

/**
 * 제공하지 않는 언어의 주소로 왔다가 옮겨 온 화면이면 안내를 돌려준다(아니면 `null`).
 * 서버와 화면은 그런 요청을 제공하는 언어의 같은 주소로 보내며 쿼리 `unavailable=<요청한 언어>`를 붙인다.
 * 안내는 요청한 언어로 적는다: "이 페이지는 한국어로만 제공됩니다" / "This page is only available in Korean".
 * 배치의 언어 안내 자리(머리글 아래, 내용을 덮지 않음)에 `lang`을 붙여 그린다. 저절로 뜨는 레이어로 띄우지 않는다.
 * 프리렌더·hydration의 첫 렌더에서는 `null`이다(서버 HTML과 어긋나지 않게).
 */
export function useUnavailableLocaleNotice(): UnavailableLocaleNotice | null {
  const { locale, locales, routeLocales } = useShell();
  const { search } = useLocation();
  const hydrated = useHydrated();
  return useMemo(() => {
    if (!hydrated) return null;
    const requested = new URLSearchParams(search).get(UNAVAILABLE_LOCALE_PARAM);
    if (requested === null || requested === locale) return null;
    if (!locales.some((entry) => entry.locale === requested)) return null;
    if (routeLocales.includes(requested)) return null;
    const names = new Intl.DisplayNames([requested], { type: 'language' });
    const languages = new Intl.ListFormat(requested, { type: 'conjunction' }).format(
      routeLocales.map((entry) => names.of(entry) ?? entry),
    );
    return { text: kaslI18n.t(requested, 'kasl.locale.onlyIn', { languages }), lang: requested };
  }, [hydrated, locale, locales, routeLocales, search]);
}
