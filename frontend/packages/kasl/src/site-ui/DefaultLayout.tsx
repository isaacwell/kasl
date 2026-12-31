import { type ComponentType, Fragment } from 'react';
import { Link, Outlet } from 'react-router';
import { LiveRegion, SkipLink, localize, useKaslT, useLocale } from '../headless/index.ts';
import { useSite } from '../site/context.tsx';
import type { SiteLayoutParts } from '../site/define.ts';
import { KaslNotices } from './KaslNotices.tsx';
import { LanguageSwitch } from './LanguageSwitch.tsx';
import { CollapsibleMenu } from './CollapsibleMenu.tsx';
import { MainMenu } from './MainMenu.tsx';
import { useSiteUiT } from './messages/index.ts';
import { linkClass } from './parts.tsx';
import { StickyHeader } from './StickyHeader.tsx';
import { ContrastToggle, ThemeToggle } from './ThemeToggle.tsx';
import { AccessibilityMark } from '../site/AccessibilityMark.tsx';
import { BusinessInfo } from '../site/BusinessInfo.tsx';
import { PRIVACY_POLICY_PATH } from '../site/PrivacyPolicy.tsx';
import { SITE_MAP_PATH } from './SiteMapPage.tsx';
import { useLocalePath } from '../routing/RouterShell.tsx';

/** 본문 영역의 id. 건너뛰기 링크가 초점을 옮기는 자리다 */
export const MAIN_ID = 'main';

export interface DefaultLayoutProps {
  /**
   * 자리를 채운다. 사이트가 배치를 감쌀 때(`src/ui/SiteLayout.tsx`, `./kasl site customize layout --wrap`) 쓴다.
   * 선택 모듈이 더한 부품(회원 링크, 방문자 AI 등)은 그 뒤에 그대로 그려진다.
   */
  parts?: SiteLayoutParts;
  /** 머리글을 창 위에 고정할지. 기본 참(좁거나 낮은 창에서는 고정하지 않는다, `StickyHeader`) */
  stickyHeader?: boolean;
  /** 좁은 화면(48rem 미만)에서 주 메뉴와 머리글 오른쪽의 것을 "메뉴" 버튼으로 접을지. 기본 참(`CollapsibleMenu`) */
  collapseMenu?: boolean;
}

/** 한 자리에 모인 부품을 차례로 그린다: 사이트가 채운 것 → 모듈이 더한 것 */
function Slot({ parts }: { parts: readonly (ComponentType | undefined)[] }) {
  return parts.map((Part, index) =>
    Part === undefined ? null : (
      // 자리의 부품 목록은 앱이 떠 있는 동안 바뀌지 않는다
      <Fragment key={index}>
        <Part />
      </Fragment>
    ),
  );
}

/**
 * KASL의 기본 공개 배치: 건너뛰기 링크 → 머리글(사이트 이름, 주 메뉴, 언어 전환, 테마 전환) → 알림 자리 → 본문
 * → 푸터(사이트 이름, 연락처, 파는 사이트의 사업자 정보, 웹 접근성 인증마크, 링크, 사이트맵과 처리방침). 화면 순서와 코드 순서가 같다 (KWCAG 5.3.2). 랜드마크는 `header`·`nav`·`main`·`footer` 하나씩이고,
 * 페이지 제목(`<h1>`)은 각 페이지가 `PageTitle`로 그린다.
 *
 * - 주 메뉴는 `defineSite({ menu })` 또는 라우트의 `menu`에서 오고(`useSiteMenu`), 지금 언어로 없는 페이지는 빠진다.
 *   같은 메뉴가 사이트맵(`/site-map`, `SiteMapPage`)에도 그려진다. 푸터가 모든 페이지에서 사이트맵으로 잇는다 (WCAG 2.4.5).
 * - 테마 전환 메뉴(밝게·어둡게·기기 설정 + "선명하게")는 공개 다크 모드를 `system-with-toggle`로 켠 사이트만 보인다.
 *   그 밖의 사이트에는 "선명하게"(대비 높이기) 토글 버튼만 있다.
 * - 모양: 흰 머리글에 사이트 이름과 메뉴, 지금 위치는 링크 색·굵기·밑줄로. 본문은 넉넉한 위아래 여백, 푸터는 한 단 올린 바탕.
 * - 사이트 이름 앞의 대표 색 띠는 `parts.brandMark`로 로고로 바꾼다. 이름은 늘 글자다.
 * - 머리글은 넓고 높은 창에서 스크롤해도 위에 남는다(`StickyHeader`, 끄려면 `stickyHeader={false}`).
 * - 좁은 화면에서는 주 메뉴와 `headerEnd`·언어·화면 모드를 "메뉴" 버튼으로 접어 머리글이 한 줄이다(`CollapsibleMenu`). 접지 않으려면
 *   `collapseMenu={false}`를 준다: 여러 줄로 내려온다.
 *
 * 바꾸는 법: 자리 채우기는 `./kasl site customize layout --wrap`, 통째로 바꾸기는 `--copy`
 * (둘 다 `src/ui/SiteLayout.tsx`를 만든다).
 */
export function DefaultLayout({
  parts = {},
  stickyHeader = true,
  collapseMenu = true,
}: DefaultLayoutProps) {
  const { config, name, footer, moduleParts } = useSite();
  const t = useSiteUiT();
  const kaslT = useKaslT();
  const locale = useLocale();
  const to = useLocalePath();
  const slot = (key: 'headerEnd' | 'afterMain' | 'footerLinks' | 'end') => [
    parts[key],
    ...moduleParts.map((part) => part[key]),
  ];
  const siteName = localize(name, locale);
  const BrandMark = parts.brandMark;

  return (
    <div className="flex min-h-screen flex-col">
      {/* 맨 앞: 반복 영역(머리글, 메뉴)을 건너뛰어 본문으로 간다 (KWCAG 6.4.1) */}
      <SkipLink targetId={MAIN_ID} className="site-skip-link">
        {kaslT('kasl.a11y.skipToMain')}
      </SkipLink>
      <StickyHeader sticky={stickyHeader} className="border-line bg-surface border-b">
        <div className="max-w-page mx-auto flex flex-wrap items-center gap-x-8 gap-y-3 px-4 py-4 md:px-6">
          <div className="flex">
            <Link
              to={to('/')}
              className="rounded-control inline-flex min-h-11 items-center gap-2.5 text-xl font-extrabold tracking-tight"
            >
              {/* 장식: 사이트가 채운 로고, 없으면 대표 색 띠. 이름은 바로 뒤의 글자가 알린다 */}
              {BrandMark === undefined ? (
                <span aria-hidden="true" className="bg-primary h-6 w-1.5 shrink-0 rounded-full" />
              ) : (
                <span aria-hidden="true" className="flex shrink-0 items-center">
                  <BrandMark />
                </span>
              )}
              {siteName}
            </Link>
          </div>
          {/* 좁은 화면에서는 여기부터 "메뉴" 버튼으로 접는다. 넓은 화면에서는 감싼 요소가 없는 것과 같다 */}
          <CollapsibleMenu collapse={collapseMenu}>
            <MainMenu />
            <div className="ms-auto flex flex-wrap items-center gap-x-3 gap-y-2 in-[.site-menu-panel]:max-md:ms-0 print:hidden">
              <Slot parts={slot('headerEnd')} />
              <LanguageSwitch />
              {config.theme.dark === 'system-with-toggle' ? <ThemeToggle /> : <ContrastToggle />}
            </div>
          </CollapsibleMenu>
        </div>
      </StickyHeader>
      <KaslNotices />
      <main
        id={MAIN_ID}
        tabIndex={-1}
        className="max-w-page mx-auto w-full flex-1 px-4 py-10 md:px-6 md:py-14"
      >
        <Outlet />
      </main>
      <Slot parts={slot('afterMain')} />
      <footer className="border-line bg-surface-raised border-t">
        <div className="max-w-page text-text-muted mx-auto flex flex-col gap-3 px-4 py-10 md:px-6">
          <p className="text-text text-lg font-extrabold tracking-tight">{siteName}</p>
          {/* 연락처의 위치와 순서는 모든 페이지에서 같다 (KWCAG 7.2.2) */}
          {footer.lines.length > 0 && (
            <address className="flex flex-col gap-0.5 not-italic">
              {footer.lines.map((line, index) => (
                // 줄의 순서는 사이트 선언 그대로다(바뀌지 않는다)
                <p key={index}>{localize(line, locale)}</p>
              ))}
            </address>
          )}
          {/* 물건이나 유료 서비스를 파는 사이트의 판매자 정보와 구매안전서비스. 파는 사이트가 아니면 아무것도 그리지 않는다 */}
          <BusinessInfo linkClassName={linkClass} />
          {/* 웹 접근성 품질인증 마크: 인증받은 사이트가 마크를 올렸고 유효기간 안이면 모든 페이지의 같은 자리에 보인다 */}
          <AccessibilityMark className="my-2 flex flex-wrap items-center gap-x-4 gap-y-2" />
          <p className="border-line mt-2 flex flex-wrap gap-x-6 gap-y-2 border-t pt-5">
            {footer.links.map((link) => (
              <Link key={link.path} to={to(link.path)} className={linkClass}>
                {localize(link.label, locale)}
              </Link>
            ))}
            <Slot parts={slot('footerLinks')} />
            {/* 사이트맵: 메뉴 말고 페이지를 찾는 둘째 길(WCAG 2.4.5). 모든 페이지의 같은 자리에 있고 끌 수 없다 */}
            <Link to={to(SITE_MAP_PATH)} className={linkClass}>
              {t('kasl.shell.siteMap.title')}
            </Link>
            {/* 처리방침 링크는 모든 페이지의 같은 자리에 둔다. 다른 링크보다 눈에 띄게 굵게 적는다 */}
            <Link to={to(PRIVACY_POLICY_PATH)} className={`${linkClass} font-bold`}>
              {t('kasl.shell.footer.privacy')}
            </Link>
          </p>
        </div>
      </footer>
      <Slot parts={slot('end')} />
      <LiveRegion />
    </div>
  );
}
