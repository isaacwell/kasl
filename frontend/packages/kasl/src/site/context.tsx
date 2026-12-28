import { createContext, useContext, useMemo } from 'react';
import { useLocation } from 'react-router';
import type { SiteConfig } from '../config/site-config.ts';
import { type LocalizedText, localize } from '../i18n/dictionary.ts';
import { useLocale } from '../i18n/react.tsx';
import { useLocalePath, useRouteAvailable } from '../routing/RouterShell.tsx';
import {
  type ContentEndProps,
  type SiteLayoutParts,
  type SiteMenuEntry,
  type SiteMenuNode,
  isMenuGroup,
  menuPagePaths,
} from './define.ts';

/** 공개 화면의 배치·부품이 읽는 사이트 값. `createSitePublicApp`이 배치를 이것으로 감싼다 */
export interface SiteContextValue {
  config: SiteConfig;
  /** 사이트 이름. 서버가 준 이름(관리자가 사이트 설정에서 바꾼 이름)이 있으면 그 이름이고, 없으면 `defineSite`의 이름이다 */
  name: LocalizedText;
  menu: readonly SiteMenuNode[];
  footer: {
    lines: readonly LocalizedText[];
    links: readonly SiteMenuEntry[];
  };
  /** 선택 모듈이 배치에 더하는 부품 (모듈 순서) */
  moduleParts: readonly SiteLayoutParts[];
}

const SiteContext = createContext<SiteContextValue | null>(null);

export const SiteProvider = SiteContext.Provider;

/** 사이트 값(설정, 이름, 메뉴, 푸터). `defineSite`로 만든 공개 앱 안에서만 쓴다 */
export function useSite(): SiteContextValue {
  const site = useContext(SiteContext);
  if (site === null) {
    throw new Error(
      'useSite는 defineSite로 만든 공개 앱(createSitePublicApp) 안에서만 쓸 수 있습니다',
    );
  }
  return site;
}

/** 주 메뉴의 항목 하나 (`NavMenu`의 `items`에 그대로 넣는다) */
export interface SiteMenuItem {
  id: string;
  label: string;
  /** 주소. 묶음(`children`이 있는 항목)에는 없다 */
  href?: string;
  /** 지금 위치. 목록 아래의 글 상세도 같은 메뉴의 자리로 본다. 묶음은 하위 항목이 지금 위치이면 참이다 */
  current: boolean;
  /** 묶음의 하위 항목 */
  children?: SiteMenuItem[];
}

/** 주소에서 항목의 이름표를 만든다: `/boards/notice` → `boards-notice` */
export function menuId(entry: SiteMenuEntry): string {
  return entry.id ?? (entry.path.replace(/^\/|\/$/g, '').replaceAll('/', '-') || 'home');
}

/**
 * 주 메뉴를 지금 언어로 만든다. 라우트의 `locales`에 지금 언어가 없는 페이지는 빠지고, 하위 항목이 모두 빠진 묶음도 빠진다.
 * 기본 배치와 사이트맵 페이지(`SiteMapPage`)가 쓰고, 사이트가 통째로 복사한(--copy) 배치도 그대로 쓸 수 있다.
 * 두 곳이 같은 함수를 써서 메뉴에서 숨는 페이지는 사이트맵에서도 숨는다(2.4.5).
 */
export function useSiteMenu(): SiteMenuItem[] {
  const { menu } = useSite();
  const available = useRouteAvailable();
  const to = useLocalePath();
  const locale = useLocale();
  const { pathname } = useLocation();
  return useMemo(() => {
    const entry = (item: SiteMenuEntry): SiteMenuItem[] => {
      if (!available(item.path)) return [];
      const href = to(item.path);
      return [
        {
          id: menuId(item),
          label: localize(item.label, locale),
          href,
          current: pathname === href || pathname.startsWith(`${href}/`),
        },
      ];
    };
    return menu.flatMap((node: SiteMenuNode): SiteMenuItem[] => {
      if (!isMenuGroup(node)) return entry(node);
      const children = node.children.flatMap(entry);
      if (children.length === 0) return [];
      return [
        {
          id: node.id,
          label: localize(node.label, locale),
          current: children.some((child) => child.current),
          children,
        },
      ];
    });
  }, [available, locale, menu, pathname, to]);
}

/**
 * 지금 주소가 사이트의 메뉴(주 메뉴와 푸터 링크)에 있는 페이지인지. 없는 페이지 화면이 "아직 준비 중"을 메뉴에 있는데 아직 만들지 않은
 * 페이지에만 쓰려고 본다. `defineSite`로 만든 공개 앱 밖에서는 false다.
 */
export function useInSiteMenu(): boolean {
  const site = useContext(SiteContext);
  const to = useLocalePath();
  const { pathname } = useLocation();
  if (site === null) return false;
  const trimmed = pathname.length > 1 ? pathname.replace(/\/$/, '') : pathname;
  return menuPagePaths(site.menu, site.footer.links).some((path) => to(path) === trimmed);
}

/**
 * 글 상세의 본문 뒤 자리 (`SiteLayoutParts.contentEnd`). 선택 모듈(댓글 등)이 채운다. 글 상세 화면이 본문 뒤에 둔다:
 * `<ContentEnd type="notice" id={id} />`. `defineSite`로 만든 공개 앱 밖에서는 아무것도 그리지 않는다.
 */
export function ContentEnd({ type, id }: ContentEndProps) {
  const site = useContext(SiteContext);
  if (site === null) return null;
  return (
    <>
      {site.moduleParts.map((part, index) => {
        const Part = part.contentEnd;
        return Part === undefined ? null : <Part key={index} type={type} id={id} />;
      })}
    </>
  );
}

/** 머리글 아래의 모듈 알림 (`SiteLayoutParts.notices`). `KaslNotices`가 둔다 */
export function ModuleNotices() {
  const site = useContext(SiteContext);
  if (site === null) return null;
  return (
    <>
      {site.moduleParts.map((part, index) => {
        const Part = part.notices;
        return Part === undefined ? null : <Part key={index} />;
      })}
    </>
  );
}

/** 회원 내 정보의 "문의와 기록" 탭 끝에 두는 모듈 구역 (`SiteLayoutParts.memberSections`). 회원 모듈의 내 정보 화면이 둔다 */
export function MemberSections() {
  const site = useContext(SiteContext);
  if (site === null) return null;
  return (
    <>
      {site.moduleParts.map((part, index) => {
        const Part = part.memberSections;
        return Part === undefined ? null : <Part key={index} />;
      })}
    </>
  );
}
