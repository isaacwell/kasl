import { kaslAdminI18n, useKaslAdminT } from './messages/index.ts';
import {
  type ComponentType,
  type ReactNode,
  createContext,
  useContext,
  useEffect,
  useId,
  useRef,
  useState,
} from 'react';
import { Link, Outlet, useLocation } from 'react-router';
import { SkipLink } from '../headless/a11y/focus.tsx';
import { LiveRegion } from '../headless/a11y/live-region.tsx';
import { type LocalizedText, localize } from '../i18n/dictionary.ts';
import { useLocale } from '../i18n/react.tsx';
import { useAdminLogo, useAdminSiteName } from './admin-theme.ts';
import { prefetchEditor } from '../editor/load.ts';
import { buttonClass } from './Button.tsx';
import { ChevronDownIcon, ChevronRightIcon, type IconProps, MenuIcon } from './icons.tsx';
import {
  BlocksIcon,
  DashboardIcon,
  DocumentIcon,
  InboxIcon,
  PersonIcon,
  ShieldIcon,
  SlidersIcon,
} from './nav-icons.tsx';
import { FailureProvider } from './Failure.tsx';
import { NoticeArea, NoticeProvider } from './Notice.tsx';
import { SidePanelProvider, useAdminNarrow, useSidePanelCovers } from './SidePanel.tsx';
import { useMoreBelow, useViewportFitHeight } from './overflow.ts';
import { usePinnedHeader } from './pinned-header.ts';
import { usePrefersReducedMotion } from '../headless/a11y/motion.ts';

/** [메뉴 더 보기]로 올린 항목 위에 남기는 틈(px) */
const MORE_TOP_GAP_PX = 12;

import { ADMIN_NAV_GROUPS, ADMIN_NAV_GROUP_LABEL, type AdminNavGroup } from './menu-groups.ts';

export {
  ADMIN_NAV_GROUPS,
  ADMIN_NAV_GROUP_LABEL,
  type AdminNavGroup,
  NAV_GROUP_OF_MENU,
} from './menu-groups.ts';

/** 메뉴 항목의 공통 값 */
interface AdminNavItemBase {
  /** 관리자 주소 아래의 경로. 예: `/notices` */
  to: string;
  label: LocalizedText;
  /**
   * 무엇을 할 때 쓰는 메뉴인지 한 줄 설명. 전체 메뉴 화면(`AllMenusPage`)이 이름 아래에 보인다.
   * 일이 생겼을 때만 쓰는 메뉴는 그렇다고 함께 적는다(처음 쓰는 관리자가 모든 메뉴를 채워야 하는지 헷갈리지 않게)
   */
  description?: LocalizedText;
  /**
   * 이 메뉴에 속하지만 주소가 `to` 아래에 있지 않은 화면의 경로. 그 화면에 있을 때도 이 메뉴를 지금 위치로 표시한다
   * (최고관리자가 내부 관리계획의 읽기 화면을 연 때의 "내부 관리계획")
   */
  currentPaths?: readonly string[];
  /** 최고관리자 전용 기능의 키. 주면 그 기능을 쓸 수 있을 때만 보인다 */
  feature?: string;
  /**
   * 최고관리자에게만 보이고 이름을 화면이 정하는 것(개인정보 처리방침, 내부 관리계획, 사이트 설정, 버전 정보).
   * 서버의 전용 기능 목록(`superAdminFeatures`)과 관계없다. 그 목록에 없으면 역할 화면이 전용 기능에 더해 보인다.
   */
  superAdmin?: boolean;
}

/**
 * 서버에 등록한 메뉴(`AdminMenu`)의 화면. 그 메뉴의 조회 권한이 있을 때만 보이고, 이름·묶음·순서는 서버의 등록 값을 따른다
 * (역할 편집 화면의 권한 표와 같은 이름·묶음·순서). 묶음(`group`)은 적을 수 없다: 백엔드의 `AdminMenu.site(…)`에서 정한다.
 */
export interface AdminMenuNavItem extends AdminNavItemBase {
  /** 서버에 등록한 메뉴 키 */
  menu: string;
  /**
   * 이름은 항목의 `label`을 쓴다. 한 메뉴 권한 아래에 화면이 둘 이상인 기능의 두 번째 화면에 쓴다
   * (신고 처리 메뉴 권한으로 여는 "기관 요청"). 없으면 서버의 메뉴 이름이라 같은 이름의 항목이 둘 생긴다.
   */
  ownLabel?: boolean;
  menuPrefix?: never;
  group?: never;
}

/**
 * 메뉴가 데이터마다 하나씩 생기는 기능(공개 폼의 `form-<이름>`)의 화면. 이 글자로 시작하는 메뉴를 하나라도 볼 수 있으면 보인다.
 * 이름은 항목의 `label`을 쓰고 묶음은 그 메뉴들의 첫 번째(서버 순서)를 따른다. 묶음(`group`)은 적을 수 없다.
 */
export interface AdminMenuPrefixNavItem extends AdminNavItemBase {
  /** 메뉴 키의 앞부분 */
  menuPrefix: string;
  menu?: never;
  ownLabel?: never;
  group?: never;
}

/** 서버 메뉴가 없는 화면(최고관리자 전용 기능·화면, 누구에게나 보이는 화면) */
export interface AdminPlainNavItem extends AdminNavItemBase {
  menu?: never;
  menuPrefix?: never;
  /** `feature`가 있는 항목의 이름을 서버의 기능 이름이 아니라 항목의 `label`로 한다. 한 기능 아래에 화면이 둘 이상일 때 쓴다. */
  ownLabel?: boolean;
  /**
   * 들어갈 메뉴 묶음. 없으면 `site`("사이트 기능")다.
   * 사이트의 항목은 같은 묶음의 코어 항목 뒤에 온다(코어 항목끼리의 순서는 모든 사이트에서 같다).
   */
  group?: AdminNavGroup;
}

/**
 * 관리자 메뉴 항목 하나. 기능의 `admin/index.ts`가 내보낸다. 서버 메뉴의 화면(`menu`·`menuPrefix`)은 묶음을 서버가 정하므로
 * `group`을 함께 적으면 컴파일 오류다.
 */
export type AdminNavItem = AdminMenuNavItem | AdminMenuPrefixNavItem | AdminPlainNavItem;

/**
 * 보이는 메뉴 항목. `resolveNav`가 서버의 메뉴·권한으로 거르고 묶음(`group`)을 채운 것이다. 메뉴 밖에서 메뉴 목록을 쓰는 곳
 * (`useAdminNav`)도 이것을 받는다.
 */
export interface AdminNavEntry extends AdminNavItemBase {
  menu?: string | undefined;
  menuPrefix?: string | undefined;
  ownLabel?: boolean | undefined;
  /** 들어간 메뉴 묶음. 없으면 `site`다 */
  group?: AdminNavGroup | undefined;
}

export interface AdminLayoutProps {
  /**
   * 보이는 메뉴 항목. 대시보드 다음에 묶음(`group`, 없으면 `site`)별로 나눠 그리고 묶음 안에서는 이 순서다.
   * 로그인한 화면에서는 `resolveNav`가 서버의 메뉴·권한으로 거른 목록이다
   */
  nav: readonly AdminNavEntry[];
  /**
   * 메뉴 항목이 아직 확정되지 않았는지(모듈의 메뉴 필터 `NavFilter`가 서버에 묻는 중). 참이면 대시보드 링크까지만 그리고
   * 묶음 목록 자리는 비워 둔 채(`aria-busy`) 기다린다. 그린 뒤에 항목이 끼어들면 누르던 링크가 밀리므로 확정된 뒤에 한 번만 그린다.
   * 이 동안의 `nav`는 아직 모르는 항목을 뺀 목록이고, 메뉴 밖에서 쓰는 메뉴 목록(`useAdminNav`)으로는 그대로 넘긴다
   */
  navPending?: boolean;
  /** 상단 막대에 보이는 이름. 기본 "관리자" */
  siteName?: LocalizedText;
  /** 상단 막대 오른쪽(화면 모드, 표시 이름, 내 계정, 로그아웃) */
  headerActions?: ReactNode;
  /** 상단 막대 아래의 안내 자리(시스템 점검 예정 안내). 배치 안에 처음부터 있고 내용을 덮지 않는다 */
  notices?: ReactNode;
  /**
   * 본문 맨 위, 알림 영역 바로 아래의 자리(사이트 공개 준비의 따라가기 막대). 화면(`<Outlet>`)이 바뀌어도 남는다
   */
  mainNotices?: ReactNode;
  /**
   * 본문 오른쪽의 곁 패널 자리. 모듈의 부품이 쓸 수 있을 때 `SidePanel`을 그린다.
   * 본문(`<Outlet>`) 밖이라 메뉴를 옮겨도 그대로 남는다
   */
  sidePanel?: ReactNode;
}

const NavContext = createContext<readonly AdminNavEntry[]>([]);
const NavPendingContext = createContext(false);

/** 지금 관리자에게 보이는 메뉴 항목(서버의 메뉴·권한으로 거른 것). 배치 밖에서는 빈 목록이다 */
export function useAdminNav(): readonly AdminNavEntry[] {
  return useContext(NavContext);
}

/** 메뉴 항목이 아직 확정되지 않았는지(`AdminLayoutProps.navPending`). 메뉴 목록을 통째로 그리는 화면이 확정을 기다린다 */
export function useAdminNavPending(): boolean {
  return useContext(NavPendingContext);
}

/** 이 경로가 보이는 메뉴 항목의 화면(그 아래 주소 포함)인지. 대시보드(`/`)는 빼고 본다 */
export function isNavPath(nav: readonly AdminNavEntry[], path: string): boolean {
  return nav.some((item) => item.to !== '/' && isCurrent(item, path));
}

/** 본문 영역의 id. 건너뛰기 링크가 여기로 초점을 옮긴다 */
export const ADMIN_MAIN_ID = 'kasl-main';

/** 대시보드. 묶음 밖에서 메뉴의 맨 앞에 있다 */
export const ADMIN_DASHBOARD: AdminNavEntry = {
  to: '/',
  label: kaslAdminI18n.text('kasl.admin.dashboard.title'),
};

const GROUP_ICON: Record<AdminNavGroup, ComponentType<IconProps>> = {
  content: DocumentIcon,
  engagement: InboxIcon,
  privacy: PersonIcon,
  security: ShieldIcon,
  settings: SlidersIcon,
  site: BlocksIcon,
};

/**
 * 화면의 큰 상자(머리글·메뉴·본문·곁 패널): 옅은 레이아웃 바탕 위의 흰 둥근 상자. 경계는 장식 선, 그림자는 꾸밈이다
 * (Windows 대비 테마에서는 그림자가 사라지고 테두리가 남는다)
 */
export const ADMIN_PANEL = 'bg-surface border-line rounded-panel shadow-card border';

/** 항목이 지금 위치인지. 대시보드는 정확히 같을 때만, 나머지는 그 아래 주소와 `currentPaths`의 주소까지 본다 */
function isCurrent(item: AdminNavEntry, pathname: string): boolean {
  if (item.to === '/') return pathname === '/';
  return [item.to, ...(item.currentPaths ?? [])].some((path) => {
    const to = path.replace(/\/$/, '');
    return pathname === to || pathname.startsWith(`${to}/`);
  });
}

/** 지금 위치의 항목이 든 묶음 */
function currentGroup(nav: readonly AdminNavEntry[], pathname: string): AdminNavGroup | undefined {
  const item = nav.find((candidate) => isCurrent(candidate, pathname));
  return item === undefined ? undefined : (item.group ?? 'site');
}

/*
 * 메뉴 항목. 지금 위치는 대표 색(채움 토큰)으로 채운 둥근 사각형 하나와 굵은 글자로 보이고, aria-current="page"를
 * 붙인다(KWCAG 5.4.1). 채운 바탕은 레이아웃의 바탕(canvas)과 3:1 이상이다(`admin-tokens.css`의 primary-fill on canvas, 비텍스트 대비).
 * Windows 대비 테마(forced-colors)에서는 채우지 않고 글자를 Canvas 위의 CanvasText로 두며, 지금 위치는 Highlight 2px 테두리(대비 테마의
 * 관례 색)와 굵은 글자로 보인다. 글자를 Highlight 위의 HighlightText로 두면 대비가 팔레트에 달리고(Firefox 기본 2.94:1),
 * 투명한 테두리를 시스템 색으로 바꿔 그리지 않는 엔진(WebKit)도 있어 테두리 색을 직접 준다. 채움 겹침(마우스 바탕)은 그 테마에서
 * 지워지므로 마우스를 올린 항목은 밑줄로 보인다.
 */
const NAV_LINK =
  'text-text hover:not-aria-[current=page]:kasl-overlay-fill not-forced-colors:aria-[current=page]:bg-primary-fill not-forced-colors:aria-[current=page]:text-on-primary-fill not-forced-colors:aria-[current=page]:hover:bg-primary-fill rounded-control flex min-h-10 items-center gap-3 border-2 border-transparent px-3 no-underline aria-[current=page]:font-bold forced-colors:border-0 forced-colors:aria-[current=page]:border-primary forced-colors:aria-[current=page]:border-2 forced-colors:hover:underline';
// 묶음 이름은 하위 항목과 같은 16px에 굵게, 보조 글자 색이다: 크기가 아니라 굵기로 묶음임을 보인다. 대비 테마의 마우스는 밑줄
const GROUP_BUTTON =
  'text-text-muted hover:kasl-overlay-fill hover:text-text rounded-control flex min-h-10 w-full cursor-pointer items-center gap-3 px-3 text-start text-base font-bold forced-colors:hover:underline';

/**
 * 관리자 화면의 이름 자리: 사이트 설정에서 올린 로고(있으면)와 사이트 이름. 로고의 대체 텍스트는 올릴 때 꼭 적는다.
 * 어두운 테마에서는 로고 뒤에 밝은 배경판(`kasl-logo-plate`)을 깐다.
 * 로그인 전 화면의 머리글도 같은 것을 쓴다.
 */
export function AdminBrand({ name, className = '' }: { name: string; className?: string }) {
  const logo = useAdminLogo();
  return (
    <p className={`flex items-center gap-3 text-lg font-bold tracking-tight ${className}`}>
      {logo !== null && (
        <span className="kasl-logo-plate rounded-control -m-1 shrink-0 p-1">
          <img
            src={logo.url}
            alt={logo.alt}
            data-kasl-admin-logo=""
            className="h-8 w-auto max-w-40 object-contain"
          />
        </span>
      )}
      <span>{name}</span>
    </p>
  );
}

/**
 * 관리자 화면의 레이아웃 (`design-guide-kasl.md` 4절). 모든 사이트에서 같다.
 *
 * 코드(읽기) 순서: 본문 바로가기 → 상단 막대(`banner`) → 메뉴(`navigation`) → 본문(`main`) → 곁 패널(`complementary`, 모듈이 끼웠을 때).
 * - 건너뛰기 링크가 맨 앞에 있고 누르면 초점이 본문으로 간다 (KWCAG 6.4.1).
 * - 메뉴는 대시보드 다음에 업무별 묶음이 온다. 묶음 이름은 제목(`<h2>`) 안의 버튼이고 눌러 접고 편다
 *   (`aria-expanded`, `aria-controls`). 지금 화면이 든 묶음만 펼치고 나머지는 접는다. 사용자가 펴고 접은 것은 같은 묶음
 *   안에서 옮겨 다니는 동안 남고, 다른 묶음의 화면으로 옮기면 그 묶음만 펼친 상태로 돌아간다. 저장하지 않는다.
 * - 넓은 화면에서 메뉴가 창 높이를 넘으면 아래쪽을 흐리게 하고 [메뉴 더 보기]를 둔다.
 * - 좁은 화면에서는 메뉴가 본문 위로 올라오고 [메뉴] 버튼으로 펼친다(`aria-expanded`).
 * - 옅은 레이아웃 바탕(canvas) 위에 머리글·메뉴·본문(·곁 패널)을 각각 흰 둥근 상자(`ADMIN_PANEL`)로 둔다.
 *   넓은 화면에서 머리글은 창 위쪽에 고정되고(`pinned-header.ts`) 메뉴는 그 아래에 붙는다. 좁은 화면이나 확대해 낮아진 창에서는
 *   머리글을 고정하지 않는다.
 * - 모듈이 메뉴 항목을 아직 확인하는 중이면(`navPending`) 묶음 목록은 확정된 뒤에 한 번만 그린다. 그린 링크는 순서와 위치가
 *   바뀌지 않는다.
 * - 곁 패널(`SidePanel.tsx`)은 본문 오른쪽에 나란히 있고 메뉴를 옮겨도 남는다. 좁은 화면에서 패널이 화면을 덮는 동안
 *   나머지(건너뛰기 링크·머리글·안내·메뉴·본문)는 `inert`다. 알림 영역은 막지 않는다.
 * - 알림 영역(`aria-live`)과 본문 위 알림 자리를 갖는다.
 * - 그린 뒤 브라우저가 쉬는 틈에 본문 에디터 구현을 미리 받아 둔다(`prefetchEditor`).
 */
export function AdminLayout(props: AdminLayoutProps) {
  return (
    <SidePanelProvider>
      {/*
       * 메뉴를 기다리는 동안(navPending)에도 메뉴 목록은 넘긴다: 아직 모르는 항목(AI 화면)만 뺀 목록이다. 빈 목록을 넘기면 확정될
       * 때까지 검토 알림의 링크와 AI 도우미 답 속의 화면 링크가 모두 빠지고, 거르기 전 목록을 넘기면 감춰질 수 있는 화면으로 링크한다.
       * 뺀 항목은 확정되면 더해질 뿐이므로 링크가 잠시 늦게 생길 수는 있어도 갈 수 없는 화면으로 잇지는 않는다.
       */}
      <NavContext.Provider value={props.nav}>
        <NavPendingContext.Provider value={props.navPending ?? false}>
          <LayoutBody {...props} />
        </NavPendingContext.Provider>
      </NavContext.Provider>
    </SidePanelProvider>
  );
}

function LayoutBody({
  nav,
  navPending = false,
  siteName,
  headerActions,
  notices,
  mainNotices,
  sidePanel,
}: AdminLayoutProps) {
  const t = useKaslAdminT();
  // 좁은 화면에서 곁 패널이 화면을 덮는 동안 나머지는 조작할 수 없다(보이지 않는 곳으로 초점이 가지 않게)
  const covered = useSidePanelCovers();
  useEffect(prefetchEditor, []);
  const locale = useLocale();
  const brandName = useAdminSiteName(siteName ?? kaslAdminI18n.text('kasl.admin.name'));
  const [open, setOpen] = useState(false);
  const menuId = useId();
  const { pathname } = useLocation();
  // 펼친 묶음: 지금 화면이 든 묶음만 펼치고 나머지는 묶음 이름만 보인다. 사용자가 다른 묶음을 펴거나 지금 묶음을 접은 것은
  // 같은 묶음 안에서 옮겨 다니는 동안(목록 → 상세 → 편집) 그대로 두고, 다른 묶음의 화면으로 옮기면 그 묶음만 펼친 상태로 돌아간다.
  // 펼친 채로 두면 다시 창 높이를 넘어 아래 메뉴가 잘리고, 다른 묶음의 링크를 누르면 그 묶음이 지금 묶음이 되어 펼쳐진 채 남는다.
  // 메뉴가 확정될 때(navPending이 풀릴 때)도 묶음을 다시 본다: 기다리는 동안의 목록에 없던 화면(AI 화면)으로 바로 들어왔으면
  // 그때 처음 그 묶음을 알 수 있다. 대시보드처럼 묶음 밖의 화면에서는 모두 접어 묶음 이름만 보인다
  const here = currentGroup(nav, pathname);
  const [shown, setShown] = useState<{
    here: AdminNavGroup | undefined;
    expanded: readonly AdminNavGroup[];
  }>({ here, expanded: here === undefined ? [] : [here] });
  if (shown.here !== here) setShown({ here, expanded: here === undefined ? [] : [here] });
  // 좁은 화면에서는 옮길 때 메뉴를 접는다. 메뉴 버튼은 옮길 때만 접는다(기다리는 동안 연 메뉴를 닫지 않게)
  const [lastPath, setLastPath] = useState(pathname);
  if (lastPath !== pathname) {
    setLastPath(pathname);
    setOpen(false);
  }

  const toggle = (group: AdminNavGroup) => {
    setShown({
      here,
      expanded: shown.expanded.includes(group)
        ? shown.expanded.filter((candidate) => candidate !== group)
        : [...shown.expanded, group],
    });
  };

  // 넓은 화면에서 메뉴가 창 높이를 넘으면 아래쪽을 흐리게 하고 [메뉴 더 보기]를 둔다. 끝까지 내려가면 사라진다
  const scrollRef = useRef<HTMLDivElement>(null);
  const coverRef = useRef<HTMLDivElement>(null);
  const moreBelow = useMoreBelow(scrollRef);
  // 넓은 화면에서 메뉴의 아래 끝([메뉴 더 보기])이 페이지 맨 위에서도 창 안에 들게 높이를 맞춘다. 창 높이만큼 두면 머리글 높이만큼
  // 창 밖으로 나가, 본문이 조금만 길 때는 본문을 끝까지 내려야 버튼이 보인다
  const navRef = useRef<HTMLElement>(null);
  const wide = !useAdminNarrow();
  const headerRef = useRef<HTMLDivElement>(null);
  const pinned = usePinnedHeader(headerRef, wide);
  const navHeight = useViewportFitHeight(navRef, wide);
  const reducedMotion = usePrefersReducedMotion();
  const showMore = () => {
    const box = scrollRef.current;
    if (box === null) return;
    // 흐림이 시작하는 곳보다 아래에 걸친 항목을 가려진 것으로 본다
    const bottom =
      coverRef.current?.getBoundingClientRect().top ?? box.getBoundingClientRect().bottom;
    // 아래쪽이 가려진 첫 링크·묶음 버튼을 상자 위쪽으로 올리고 초점을 옮긴다. 키보드·화면 낭독기 사용자는 그 항목부터 이어 읽고,
    // 버튼이 끝에서 사라져도 초점이 갈 곳을 잃지 않는다
    const next = Array.from(box.querySelectorAll<HTMLElement>('a[href], button')).find(
      (candidate) =>
        candidate.getClientRects().length > 0 && candidate.getBoundingClientRect().bottom > bottom,
    );
    if (next === undefined) return;
    const top = box.scrollTop + next.getBoundingClientRect().top - box.getBoundingClientRect().top;
    box.scrollTo({ top: top - MORE_TOP_GAP_PX, behavior: reducedMotion ? 'auto' : 'smooth' });
    next.focus({ preventScroll: true });
  };

  const link = (item: AdminNavEntry, Icon?: ComponentType<IconProps>) => (
    <li key={item.to}>
      <Link
        to={item.to}
        aria-current={isCurrent(item, pathname) ? 'page' : undefined}
        className={NAV_LINK}
      >
        {Icon === undefined ? <span className="w-5 shrink-0" /> : <Icon />}
        {localize(item.label, locale)}
      </Link>
    </li>
  );

  const groups = ADMIN_NAV_GROUPS.map((group) => ({
    group,
    items: nav.filter((item) => (item.group ?? 'site') === group),
  })).filter((entry) => entry.items.length > 0);

  return (
    <NoticeProvider>
      <FailureProvider focusFallbackId={ADMIN_MAIN_ID}>
        <div className="bg-canvas text-text flex min-h-screen flex-col gap-3 p-2 md:p-3">
          <SkipLink
            inert={covered}
            targetId={ADMIN_MAIN_ID}
            className="bg-surface text-link rounded-control border-line-strong sr-only inline-flex min-h-10 items-center border px-4 underline focus:not-sr-only focus:absolute focus:start-2 focus:top-2 focus:z-40"
          >
            {t('kasl.a11y.skipToMain')}
          </SkipLink>
          {/*
           * 머리글을 창 위쪽에 고정하는 상자. 레이아웃의 여백까지 바탕색으로 덮어 머리글 위와 옆의 틈으로 지나가는 내용이 비치지 않게 한다.
           * 머리글의 메뉴가 본문의 붙는 상자(z-10) 위에 펴지고, 대화상자(z-50)와 건너뛰기 링크(z-40)는 이 위에 온다.
           */}
          <div
            ref={headerRef}
            data-kasl-admin-header={pinned ? 'pinned' : ''}
            className={`bg-canvas -mx-2 -mt-2 -mb-3 px-2 pt-2 pb-3 md:-mx-3 md:-mt-3 md:px-3 md:pt-3 ${pinned ? 'sticky top-0 z-20 print:static' : ''}`}
          >
            <header
              inert={covered}
              className={`${ADMIN_PANEL} flex min-h-14 flex-wrap items-center justify-between gap-3 px-4 py-2`}
            >
              <AdminBrand name={localize(brandName, locale)} />
              {headerActions !== undefined && (
                <div className="flex flex-wrap items-center gap-2">{headerActions}</div>
              )}
            </header>
          </div>
          <div inert={covered} className="empty:hidden">
            {notices}
          </div>
          <div className="admin-wide:flex-row admin-wide:items-start flex flex-1 flex-col gap-3">
            {/*
             * 메뉴는 스크롤 고정(scroll anchoring)의 기준에서 뺀다(`styles/admin.css`의 overflow-anchor-none).
             * 넓은 화면에서는 고정한 머리글 아래(고정하지 않으면 창 위쪽)에 붙고(sticky) 메뉴 안에서 따로 스크롤한다: 본문 위쪽이 늘어 스크롤 고정이 창을 내려도
             * 메뉴는 움직이지 않는다. 창과 함께 움직이면 누르던 링크가 포인터 밑에서 빠져 누른 것이 닿지 않는다.
             * 스크롤은 메뉴 상자 안의 상자가 하고, [메뉴 더 보기]는 메뉴 상자의 아래쪽에 겹쳐 놓는다.
             */}
            <nav
              ref={navRef}
              data-kasl-admin-nav=""
              inert={covered}
              {...(navHeight === null ? {} : { style: { maxHeight: navHeight } })}
              aria-label={t('kasl.admin.nav.label')}
              className={`${ADMIN_PANEL} overflow-anchor-none admin-wide:admin-panel-max-h admin-wide:sticky admin-wide:admin-panel-top admin-wide:w-64 admin-wide:flex admin-wide:flex-col relative shrink-0`}
            >
              {/*
               * 메뉴가 창 높이를 넘을 때: 아래쪽을 흐리게 하고 [메뉴 더 보기]를 둔다. 누르면 가려진 첫 항목을 위로 올리고 그
               * 항목으로 초점을 옮긴다. 끝까지 내려가면 사라진다. 코드 순서는 메뉴의 맨 앞이다: 키보드 사용자가 머리글 다음에 바로 만나
               * 가려진 아래쪽으로 건너뛸 수 있다(메뉴 끝에 두면 그곳까지 Tab으로 가는 동안 이미 끝까지 스크롤되어 쓸 일이 없다).
               * 흐림은 꾸밈이고(대비 테마에서는 사라진다) 버튼은 테두리와 글자로 보인다. 흐림 위로는 누름이 지나가 아래 링크를 누를 수 있다
               */}
              {moreBelow && (
                <div
                  ref={coverRef}
                  className="from-surface rounded-b-panel max-admin-wide:hidden pointer-events-none absolute inset-x-0 bottom-0 z-10 bg-linear-to-t from-70% to-transparent px-3 pt-8 pb-3"
                >
                  <button
                    type="button"
                    className={buttonClass('secondary', 'md', 'pointer-events-auto w-full')}
                    onClick={showMore}
                  >
                    <ChevronDownIcon className="size-5 shrink-0" />
                    {t('kasl.admin.nav.more')}
                  </button>
                </div>
              )}
              {/*
               * 스크롤 상자. [메뉴 더 보기]가 있는 동안은 아래쪽 여백(scroll-padding)을 두어 Tab으로 옮긴 초점이 그 버튼 밑에 가리지
               * 않게 한다(WCAG 2.4.11, 200% 확대처럼 창이 낮을 때도 같다)
               */}
              <div
                ref={scrollRef}
                className={`overflow-anchor-none admin-wide:min-h-0 admin-wide:overflow-y-auto p-3 ${moreBelow ? 'admin-wide:scroll-pb-28' : ''}`}
              >
                <div>
                  <button
                    type="button"
                    aria-expanded={open}
                    aria-controls={menuId}
                    className={buttonClass('secondary', 'md', 'admin-wide:hidden')}
                    onClick={() => {
                      setOpen(!open);
                    }}
                  >
                    <MenuIcon />
                    {t('kasl.admin.nav.toggle')}
                    {/* 접고 펴는 것: 닫힘 ›, 열림 ⌄ */}
                    {open ? (
                      <ChevronDownIcon className="size-5 shrink-0" />
                    ) : (
                      <ChevronRightIcon className="size-5 shrink-0 rtl:rotate-180" />
                    )}
                  </button>
                  <div
                    id={menuId}
                    className={open ? 'max-admin-wide:mt-3' : 'max-admin-wide:hidden'}
                  >
                    <ul className="flex flex-col gap-0.5">
                      {link(ADMIN_DASHBOARD, DashboardIcon)}
                    </ul>
                    {/*
                     * 묶음 목록은 메뉴 항목이 확정된 뒤에 한 번만 그린다(navPending). 대시보드는 늘 맨 앞이라 끼어들 곳이 없어 먼저 그린다.
                     * 그린 뒤에 항목이 끼어들면 아래 링크가 밀려, 누르던 링크가 포인터 밑에서 빠지고 누른 것이 엉뚱한 곳에 닿는다
                     */}
                    <div aria-busy={navPending ? true : undefined}>
                      {!navPending &&
                        groups.map(({ group, items }) => {
                          const expanded = shown.expanded.includes(group);
                          const listId = `${menuId}-${group}`;
                          const Icon = GROUP_ICON[group];
                          return (
                            <div key={group} className="mt-3">
                              <h2>
                                <button
                                  type="button"
                                  aria-expanded={expanded}
                                  aria-controls={listId}
                                  className={GROUP_BUTTON}
                                  onClick={() => {
                                    toggle(group);
                                  }}
                                >
                                  <Icon />
                                  <span className="flex-1">{t(ADMIN_NAV_GROUP_LABEL[group])}</span>
                                  {expanded ? (
                                    <ChevronDownIcon className="size-4 shrink-0" />
                                  ) : (
                                    <ChevronRightIcon className="size-4 shrink-0 rtl:rotate-180" />
                                  )}
                                </button>
                              </h2>
                              <ul
                                id={listId}
                                hidden={!expanded}
                                className="mt-0.5 flex flex-col gap-0.5"
                              >
                                {items.map((item) => link(item))}
                              </ul>
                            </div>
                          );
                        })}
                    </div>
                  </div>
                </div>
              </div>
            </nav>
            <main
              inert={covered}
              id={ADMIN_MAIN_ID}
              tabIndex={-1}
              className={`${ADMIN_PANEL} min-w-0 flex-1 p-4 md:p-8`}
            >
              {/* 본문 상자. 상자의 경계는 장식이고(line) 내용의 구역은 제목이 나눈다 */}
              <NoticeArea focusFallbackId={ADMIN_MAIN_ID} />
              {mainNotices}
              <Outlet />
            </main>
            {sidePanel}
          </div>
          <LiveRegion />
        </div>
      </FailureProvider>
    </NoticeProvider>
  );
}
