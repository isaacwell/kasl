import type { ComponentType } from 'react';
import type { BoardConfig } from '../config/site-config.ts';
import type { LocalizedText } from '../i18n/dictionary.ts';
import type { PublicRoute } from '../routing/routes.ts';

/**
 * 주 메뉴의 항목 하나. 순서와 이름은 방문자가 외워 쓰는 "화면 구조"다: 유지보수 중에는 바꾸지 않는다.
 * 주소의 라우트가 지금 언어로 제공되지 않으면(`locales`) 그 언어의 메뉴에서 숨는다.
 */
export interface SiteMenuEntry {
  /** 언어 접두어를 뺀 주소. 예: `/about`, `/boards/notice` */
  path: string;
  label: LocalizedText;
  /** 항목의 이름표(`data-kasl-nav-item`의 값이 아니라 React key와 테스트용 id). 없으면 주소에서 만든다 */
  id?: string;
}

/**
 * 주 메뉴의 묶음: 하위 메뉴를 가진 1단계 항목이다. 기본 배치는 펼침 버튼으로 그리고(`NavMenu`), 사이트맵(`/site-map`)은
 * 중첩 목록으로 그린다. 묶음 자체에는 주소가 없다(펼침 버튼이 되므로 눌러 갈 곳이 없다). 한 단계만 묶는다.
 * 하위 항목이 지금 언어로 모두 빠지면 묶음도 숨는다.
 */
export interface SiteMenuGroup {
  label: LocalizedText;
  /** 묶음의 이름표(React key와 테스트용 id). 주소가 없으므로 적는다 */
  id: string;
  children: readonly SiteMenuEntry[];
}

/** 주 메뉴의 1단계 항목: 페이지 하나 또는 묶음 */
export type SiteMenuNode = SiteMenuEntry | SiteMenuGroup;

/** 묶음인지 */
export function isMenuGroup(node: SiteMenuNode): node is SiteMenuGroup {
  return 'children' in node;
}

/**
 * 메뉴와 푸터에서 게시판을 가리키는 항목. 주소와 이름은 `application.yaml`의 `kasl.board.boards`에서 가져온다:
 * 같은 이름을 두 곳에 적지 않고, 없는 게시판을 가리키면 앱을 만들 때(개발 서버, 빌드, 테스트) 멈춘다.
 */
export interface SiteMenuBoard {
  /** 게시판의 주소 이름(`kasl.board.boards[].slug`) */
  board: string;
  /** 항목의 이름표. 없으면 주소에서 만든다 */
  id?: string;
}

/** 사이트 선언에 적는 링크 하나: 페이지 또는 게시판 */
export type SiteMenuLink = SiteMenuEntry | SiteMenuBoard;

/** 사이트 선언에 적는 묶음. 하위 항목으로 게시판도 둔다 */
export interface SiteMenuGroupDeclaration extends Omit<SiteMenuGroup, 'children'> {
  children: readonly SiteMenuLink[];
}

/** 사이트 선언에 적는 주 메뉴의 1단계 항목 */
export type SiteMenuDeclaration = SiteMenuLink | SiteMenuGroupDeclaration;

/** 게시판 화면의 주소 앞부분 (`BoardPublicPages.BASE_PATH`) */
const BOARD_BASE = '/boards/';

function resolveLink(
  link: SiteMenuLink,
  boards: readonly BoardConfig[] | undefined,
): SiteMenuEntry {
  if ('board' in link) {
    const board = boards?.find((candidate) => candidate.slug === link.board);
    if (board === undefined) {
      throw new Error(
        boards === undefined
          ? `메뉴가 게시판 "${link.board}"를 가리키는데 기본 게시판 모듈의 설정이 없습니다. 백엔드에 kasl-board를 넣고 application.yaml의 kasl.board.boards에 게시판을 적은 뒤 다시 빌드하세요`
          : `메뉴가 가리키는 게시판 "${link.board}"가 application.yaml의 kasl.board.boards에 없습니다. 게시판을 적거나 메뉴에서 지우세요. 지금 있는 게시판: ${boards.map((each) => each.slug).join(', ') || '없음'}`,
      );
    }
    const { slug, name } = board;
    return {
      path: `${BOARD_BASE}${slug}`,
      label: (locale) => name[locale] ?? Object.values(name)[0] ?? slug,
      ...(link.id === undefined ? {} : { id: link.id }),
    };
  }
  // 게시판의 주소를 직접 적으면 이름이 두 곳에 생기고, 없는 게시판을 가리켜도 드러나지 않는다
  if (boards !== undefined && link.path.startsWith(BOARD_BASE)) {
    const [slug = '', ...rest] = link.path.slice(BOARD_BASE.length).split(/[/?#]/);
    if (rest.length === 0) {
      throw new Error(
        `메뉴에 게시판의 주소 "${link.path}"를 직접 적었습니다. { board: '${slug}' }로 적으세요. 주소와 이름을 kasl.board.boards에서 가져옵니다`,
      );
    }
    if (!boards.some((board) => board.slug === slug)) {
      throw new Error(
        `메뉴의 주소 "${link.path}"가 가리키는 게시판 "${slug}"가 application.yaml의 kasl.board.boards에 없습니다`,
      );
    }
  }
  return link;
}

/**
 * 사이트 선언의 메뉴에서 게시판 항목을 주소와 이름이 있는 항목으로 바꾼다.
 *
 * @throws Error 가리키는 게시판이 설정에 없거나, 게시판의 주소를 직접 적었을 때
 */
export function resolveMenu(
  menu: readonly SiteMenuDeclaration[],
  boards: readonly BoardConfig[] | undefined,
): SiteMenuNode[] {
  return menu.map((node) =>
    'children' in node
      ? { ...node, children: node.children.map((child) => resolveLink(child, boards)) }
      : resolveLink(node, boards),
  );
}

/** 푸터 링크의 게시판 항목을 바꾼다. 규칙은 {@link resolveMenu}와 같다 */
export function resolveLinks(
  links: readonly SiteMenuLink[],
  boards: readonly BoardConfig[] | undefined,
): SiteMenuEntry[] {
  return links.map((link) => resolveLink(link, boards));
}

/** 설정에 있지만 메뉴와 푸터 어디에도 없는 게시판의 주소 이름. 방문자가 찾아갈 길이 없으므로 빌드가 알린다 */
export function boardsWithoutLink(
  menuPaths: readonly string[],
  boards: readonly BoardConfig[] | undefined,
): string[] {
  return (boards ?? [])
    .map((board) => board.slug)
    .filter(
      (slug) =>
        !menuPaths.some(
          (path) => path === `${BOARD_BASE}${slug}` || path.startsWith(`${BOARD_BASE}${slug}/`),
        ),
    );
}

/**
 * 메뉴(주 메뉴와 푸터 링크)에 있는 페이지의 주소(언어 접두어 제외, 겹침 없음). 없는 주소가 이 가운데 하나이면 "준비 중"이라고 알린다.
 * 화면(`useInSiteMenu`)과 서버의 첫 HTML(빌드가 `kasl-manifest.json`의 `menuPaths`로 넘긴다)이 같은 목록을 쓴다.
 */
export function menuPagePaths(
  menu: readonly SiteMenuNode[],
  footerLinks: readonly SiteMenuEntry[],
): string[] {
  const entries = [
    ...menu.flatMap((node) => (isMenuGroup(node) ? [...node.children] : [node])),
    ...footerLinks,
  ];
  return [...new Set(entries.map((entry) => entry.path))];
}

/**
 * 기본 배치의 자리. 사이트가 배치를 감쌀 때(`./kasl site customize layout --wrap`) 채우고,
 * 선택 모듈의 사이트 묶음(`member()`, `ai()`)도 자기 부품을 여기에 더한다. 자리의 순서는 화면 순서와 같다 (KWCAG 5.3.2).
 */
export interface SiteLayoutParts {
  /**
   * 머리글의 사이트 이름 앞 (로고). 주면 기본의 대표 색 띠를 대신한다. 사이트 이름은 늘 글자로 남고 이 자리는 장식이라 화면 낭독기가 읽지
   * 않는다(배치가 `aria-hidden`으로 감싼다). 첫 화면으로 가는 링크 안이므로 링크나 버튼을 넣지 않는다. 로고는 사이트에 하나라 사이트의
   * 배치만 채우고, 모듈의 묶음에 있는 것은 그리지 않는다
   */
  brandMark?: ComponentType;
  /** 머리글의 오른쪽, 언어 전환 앞 (회원 링크 등) */
  headerEnd?: ComponentType;
  /**
   * 머리글 아래의 알림 자리 (바뀐 이용약관의 동의 안내 등). `KaslNotices`가 그리므로 사이트가 배치를 통째로 복사해도 그대로 보인다
   */
  notices?: ComponentType;
  /** 본문(`<main>`) 뒤, 푸터 앞 (방문자 AI 등) */
  afterMain?: ComponentType;
  /**
   * 푸터의 링크 줄, 링크 목록(`footer.links`와 모듈의 `footerLinks`) 뒤·사이트맵 링크 앞. 부품이라 사이트맵 페이지에는 들어가지 않는다:
   * 사이트맵에도 보여야 할 페이지는 `defineSite({ footer: { links } })`에 적는다
   */
  footerLinks?: ComponentType;
  /** 배치의 맨 끝, 알림 영역 앞 (세션 만료 예고 등) */
  end?: ComponentType;
  /**
   * 글 상세의 본문 뒤 (댓글 등). 글 상세 화면이 `<ContentEnd type id />`를 두면 그 자리에 그려진다.
   * 배치가 아니라 글 상세 화면 안의 자리라 사이트의 배치를 감싸도 그대로 돈다.
   */
  contentEnd?: ComponentType<ContentEndProps>;
  /** 회원 내 정보의 "문의와 기록" 탭 끝 (댓글 알림 설정 등). 그 탭을 처음 열 때 마운트된다. 회원 모듈의 내 정보 화면이 그린다 */
  memberSections?: ComponentType;
}

/** 글 상세의 본문 뒤 자리가 받는 값: 글의 종류(`ContentType`의 이름)와 id */
export interface ContentEndProps {
  type: string;
  id: number;
}

/**
 * 선택 모듈의 사이트 묶음(`board()`, `member()`, `comment()`, `ai()`, `commerce()`). 공개 라우트와 배치에 더할 부품을 함께 낸다.
 * 관리자 화면은 여기에 없다: 관리자 진입 파일이 모듈 이름(`id`)으로 그 모듈의 관리자 번들을 따로 불러온다.
 */
export interface SiteModule {
  /** 모듈 이름. 백엔드의 `kasl-<id>` 의존성과 같다(`checkKaslModules`) */
  readonly id: 'board' | 'moderation' | 'member' | 'comment' | 'ai' | 'commerce';
  readonly routes: readonly PublicRoute[];
  readonly layout?: SiteLayoutParts;
  /**
   * 푸터의 링크 줄에 더할 링크(예: 신고 모듈의 "저작권 보호 안내"). 사이트의 `footer.links` 뒤에 붙고,
   * 부품이 아니라 데이터라서 푸터와 사이트맵(`/site-map`)이 같은 목록을 그린다 (2.4.5)
   */
  readonly footerLinks?: readonly SiteMenuEntry[];
}

/** 내 정보의 사이트 구역이 받는 값 */
export interface MemberSectionProps {
  /**
   * 저장한 결과를 알린다: 구역의 끝에 글로 남고 화면 낭독기가 읽는다. 누른 버튼이 저장한 뒤 사라지면 초점은 구역의 제목으로 옮겨 간다.
   * 실패는 여기로 알리지 않는다: 누른 자리 가까이에 `role="alert"`로 남긴다
   */
  notify: (message: string) => void;
}

/**
 * 회원의 내 정보(`/member/me`)에 사이트의 기능이 더하는 구역. 구역의 틀(제목, 결과를 알리는 자리, 초점)은 회원 모듈의 내 정보 화면이
 * 그리고 `component`는 그 안쪽만 그린다: 제목을 다시 적지 않고, 안에 제목이 필요하면 `<h3>`부터 쓴다.
 */
export interface MemberSection {
  /** 구역의 이름. 사이트 전체에서 하나뿐이다. 기능 이름으로 시작하면 겹치지 않는다(예: `question-notice`) */
  readonly id: string;
  /**
   * 구역을 둘 탭: `profile`은 "기본 정보와 동의", `records`는 "문의와 기록"이고 KASL의 구역 뒤에 선언한 순서로 놓인다. 로그인 수단과 본인 확인이
   * 있는 "로그인과 보안"과 "회원 탈퇴"에는 둘 수 없다
   */
  readonly tab: 'profile' | 'records';
  readonly title: LocalizedText;
  /** 구역의 안쪽. `lazyPage<MemberSectionProps>(…)`로 만들면 내 정보를 열 때 코드를 받는다 */
  readonly component: ComponentType<MemberSectionProps>;
}

/**
 * 사이트 기능의 공개 쪽 (`src/features/<id>/index.ts`가 `defineFeature`로 내보낸다).
 * 관리자 쪽은 같은 기능의 `admin/index.ts`가 `defineFeatureAdmin`(`@isaacwell/kasl/site/admin`)으로 따로 내보낸다:
 * 공개 번들이 관리자 코드에 닿지 않게(동적 import도 안 된다) 두 파일로 나눈다.
 */
export interface FeatureDefinition {
  /** 기능 폴더의 이름(`src/features/<id>`). 관리자 진입 파일이 이 이름으로 `admin/index.ts`를 찾는다 */
  readonly id: string;
  readonly routes: readonly PublicRoute[];
  /** 회원의 내 정보에 더하는 구역. 회원 모듈(`member()`)이 있어야 한다 */
  readonly memberSections?: readonly MemberSection[];
}

/** 푸터 */
export interface SiteFooter {
  /** 연락처 줄(주소, 전화). 위치와 순서는 모든 페이지에서 같다 (KWCAG 7.2.2) */
  lines?: readonly LocalizedText[];
  /** 사이트맵·처리방침 링크 앞에 둘 링크. 사이트맵 페이지의 "그 밖의 페이지"에도 같은 목록이 들어간다 */
  links?: readonly SiteMenuLink[];
}

/** 사이트의 사전. 켠 언어마다 사전이 있는지 빌드가 본다 */
export interface SiteDictionary {
  readonly locales: readonly string[];
}

/** `defineSite`에 주는 값 */
export interface SiteOptions {
  /** 사이트 이름(머리글, 탭 제목). 서버가 첫 HTML에 적은 이름(관리자가 설정에서 정한 값)이 있으면 그것이 쓰인다 */
  name: LocalizedText;
  /** 쓰는 선택 모듈. 백엔드 `build.gradle.kts`의 모듈 의존성과 같아야 한다(`checkKaslModules`) */
  modules?: readonly SiteModule[];
  /** 사이트 기능(`src/features/<id>/index.ts`) */
  features?: readonly FeatureDefinition[];
  /** 사이트 사전(`src/i18n.ts`의 `i18n`) */
  i18n?: SiteDictionary;
  /** 기능 밖의 고정 페이지(소개 등). `/`를 두지 않으면 KASL의 기본 첫 화면이 쓰인다 */
  routes?: readonly PublicRoute[];
  /**
   * 주 메뉴. 없으면 라우트 선언의 `menu`를 선언 순서대로 쓴다. 게시판은 `{ board: 'notice' }`로 적는다. 묶음(`{ label, id, children }`)으로 한 단계 아래 메뉴를 둘 수 있다.
   * 같은 구조가 사이트맵 페이지(`/site-map`, 2.4.5)에도 그대로 쓰인다
   */
  menu?: readonly SiteMenuDeclaration[];
  footer?: SiteFooter;
  /**
   * 배치. 없으면 KASL의 기본 배치(`DefaultLayout`). 파일 `src/ui/SiteLayout.tsx`가 있으면 그것이 이긴다
   * (`./kasl site customize layout --wrap|--copy`가 만든다)
   */
  layout?: ComponentType;
  /** 없는 주소의 화면. `<PageHeading>`을 갖춰야 한다. 없으면 KASL의 기본 404 */
  notFound?: ComponentType;
}

/** `defineSite`의 결과. 사이트의 `src/site.ts`가 `default`로 내보낸다 */
export interface SiteDefinition extends SiteOptions {
  readonly kind: 'kasl-site';
}

/**
 * 사이트를 선언한다 (`src/site.ts`). KASL의 Vite 플러그인(`kasl()`)이 이 파일로 공개 화면과 관리자 화면의 진입 파일을 만든다.
 *
 * ```ts
 * export default defineSite({
 *   name: i18n.text('site.name'),
 *   i18n,
 *   modules: [board()],
 *   features: [notice],
 *   routes: [{ path: '/about', page: AboutPage, render: 'prerender', title: …, description: …, menu: … }],
 * });
 * ```
 */
export function defineSite(options: SiteOptions): SiteDefinition {
  return { ...options, kind: 'kasl-site' };
}

/** 사이트 기능의 공개 쪽을 선언한다 (`src/features/<id>/index.ts`) */
export function defineFeature(feature: FeatureDefinition): FeatureDefinition {
  if (!/^[a-z0-9][a-z0-9-]*$/.test(feature.id)) {
    throw new Error(
      `기능 이름 "${feature.id}"을 쓸 수 없습니다. 기능 폴더의 이름과 같게, 소문자와 숫자, -만 쓰세요(첫 글자는 소문자나 숫자)`,
    );
  }
  for (const section of feature.memberSections ?? []) {
    if (!/^[a-z0-9][a-z0-9-]*$/.test(section.id)) {
      throw new Error(
        `기능 ${feature.id}의 내 정보 구역 이름 "${section.id}"을 쓸 수 없습니다. 소문자와 숫자, -만 쓰세요(첫 글자는 소문자나 숫자)`,
      );
    }
  }
  return feature;
}
