import { useRenderLink } from '../headless/link.tsx';
import { useKaslT } from '../i18n/react.tsx';
import { ChevronRightIcon } from './icons.tsx';

export interface BreadcrumbItem {
  /** 보이는 이름 (메뉴 이름과 같게) */
  label: string;
  /**
   * 사이트 안의 경로. 라우터 링크로 그린다(`RenderLinkProvider`). 화면이 없는 상위 메뉴는 `to`와 `href`를 모두 주지 않는다: 링크가 아닌
   * 글자가 된다
   */
  to?: string;
  /** 주소. `to`와 둘 중 하나만 준다 */
  href?: string;
}

export interface BreadcrumbProps {
  /** 처음(홈)부터 지금 페이지까지. 마지막 항목이 지금 페이지다 */
  items: readonly BreadcrumbItem[];
  /** 내비게이션의 이름. 기본은 "현재 위치"(`kasl.breadcrumb.label`) */
  label?: string;
  className?: string;
}

// 짧은 이름("홈")도 24×24px 이상이 되게 최소 폭을 준다 (2.5.8)
const LINK = 'text-link inline-flex min-h-6 min-w-6 items-center justify-center underline';
// 주소 없는 중간 항목: 누를 수 없으므로 링크의 색과 밑줄이 없다. 굵은 글자는 지금 페이지의 표시라 쓰지 않는다
const PLAIN = 'text-text-muted inline-flex min-h-6 items-center';
const CURRENT = 'text-text inline-flex min-h-6 items-center font-bold';

/**
 * 브레드크럼 (APG Breadcrumb). 기본 요소로 만든다: `<nav aria-label>` 안의 `<ol>`이고, 지금 페이지는 `aria-current="page"`다.
 *
 * - 마지막 항목(지금 페이지)은 링크로 두면 `aria-current="page"`인 링크, 주소가 없으면 글자다. 색이 아니라 굵은 글자와
 *   밑줄 없음으로 다른 항목과 구별된다 (KWCAG 5.4.1).
 * - 주소가 없는 중간 항목은 링크가 아닌 글자다. 링크와는 색이 아니라 밑줄로도 구별된다.
 * - 사이의 화살표는 장식이다(`aria-hidden`). 목록이라 화면 낭독기가 "목록 3개 항목"으로 단계를 알린다.
 * - 좁은 화면에서는 줄을 바꿔 가로 스크롤을 만들지 않는다 (WCAG 1.4.10).
 *
 * 사람 확인(국내 화면 낭독기): 랜드마크 목록에 "현재 위치"로 나오는지, 마지막 항목이 "현재 페이지"로 읽히는지.
 */
export function Breadcrumb({ items, label, className = '' }: BreadcrumbProps) {
  const t = useKaslT();
  const renderLink = useRenderLink();
  return (
    <nav aria-label={label ?? t('kasl.breadcrumb.label')} className={className}>
      <ol className="m-0 flex list-none flex-wrap items-center gap-x-1 gap-y-1 p-0">
        {items.map((item, index) => {
          const current = index === items.length - 1;
          const linked = item.to !== undefined || item.href !== undefined;
          const classes = current ? CURRENT : linked ? LINK : PLAIN;
          const ariaCurrent = current ? ('page' as const) : undefined;
          return (
            <li key={`${String(index)}-${item.label}`} className="inline-flex items-center gap-1">
              {index > 0 && <ChevronRightIcon className="text-text-muted size-4 shrink-0" />}
              {item.to !== undefined ? (
                renderLink({
                  to: item.to,
                  'aria-current': ariaCurrent,
                  className: classes,
                  children: item.label,
                })
              ) : item.href !== undefined ? (
                <a href={item.href} aria-current={ariaCurrent} className={classes}>
                  {item.label}
                </a>
              ) : (
                <span aria-current={ariaCurrent} className={classes}>
                  {item.label}
                </span>
              )}
            </li>
          );
        })}
      </ol>
    </nav>
  );
}
