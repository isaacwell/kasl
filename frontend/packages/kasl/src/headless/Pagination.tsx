import type { ReactNode } from 'react';
import { useKaslT } from '../i18n/react.tsx';
import { VisuallyHidden } from './a11y/VisuallyHidden.tsx';

/** 쪽 번호 사이의 생략 표시 */
export const PAGE_GAP = 'gap';

/**
 * 보여 줄 쪽 번호를 고른다: 처음, 끝, 지금 쪽과 그 앞뒤 `siblings`개. 건너뛴 자리는 `PAGE_GAP`.
 * 예: `pageRange(6, 20)` → `[1, 'gap', 5, 6, 7, 'gap', 20]`
 */
export function pageRange(current: number, total: number, siblings = 1): (number | 'gap')[] {
  if (total <= 0) return [];
  const pages = new Set<number>([1, total]);
  for (let page = current - siblings; page <= current + siblings; page += 1) {
    if (page >= 1 && page <= total) pages.add(page);
  }
  const sorted = [...pages].sort((a, b) => a - b);
  const range: (number | 'gap')[] = [];
  let previous = 0;
  for (const page of sorted) {
    // 한 쪽만 빠졌으면 생략 표시 대신 그 쪽을 보여 준다
    if (page - previous === 2) range.push(page - 1);
    else if (page - previous > 2) range.push(PAGE_GAP);
    range.push(page);
    previous = page;
  }
  return range;
}

/** 쪽 링크를 그리는 함수에 넘기는 값 */
export interface PageLinkProps {
  href: string;
  /** 이전·다음에만 있다. 쪽 번호는 이름이 `children` 안의 글자로 들어 있다 */
  'aria-label': string | undefined;
  'aria-current': 'page' | undefined;
  className: string | undefined;
  children: ReactNode;
}

export interface PaginationClassNames {
  nav?: string;
  list?: string;
  item?: string;
  /** 쪽 번호와 이전·다음 */
  link?: string;
  gap?: string;
}

export interface PaginationProps {
  /** 지금 쪽 (1부터) */
  page: number;
  /** 전체 쪽 수 */
  pageCount: number;
  /**
   * 쪽의 주소. 주면 링크(`<a>`)로 그린다. 공개 목록은 주소가 바뀌어야 제목도 쪽마다 달라진다 (KWCAG 6.4.2).
   */
  getHref?: (page: number) => string;
  /** 주소 없이 상태만 바꾸는 목록(관리자 표)은 이것만 준다. 버튼으로 그린다 */
  onPageChange?: (page: number) => void;
  /** 라우터 링크를 쓰려면 넘긴다 */
  renderLink?: (props: PageLinkProps, page: number) => ReactNode;
  /** 내비게이션의 이름. 기본 "쪽 이동" */
  label?: string;
  siblings?: number;
  /** 이전·다음 안에 보일 것. 기본은 글자 */
  previous?: ReactNode;
  next?: ReactNode;
  classNames?: PaginationClassNames;
}

/**
 * 쪽 이동.
 *
 * - `nav`(이름 있음) 안의 목록이고, 지금 쪽은 `aria-current="page"`와 "현재 쪽, 3쪽"이라는 이름을 갖는다.
 *   지금 쪽을 색만으로 보이지 않게 모양을 입힌다 (5.4.1).
 * - 숫자만 읽히지 않게 쪽마다 "3쪽" 이름을 준다(보이는 숫자 대신 읽히는 숨김 글자).
 * - 첫 쪽의 "이전 쪽"과 끝 쪽의 "다음 쪽"은 없애지 않고 `aria-disabled`로 둔다.
 *   누른 버튼이 사라지면 초점이 `body`로 떨어져 위치를 잃기 때문이다.
 * - 쪽이 하나뿐이면 아무것도 그리지 않는다.
 */
export function Pagination({
  page,
  pageCount,
  getHref,
  onPageChange,
  renderLink,
  label,
  siblings = 1,
  previous,
  next,
  classNames = {},
}: PaginationProps) {
  const t = useKaslT();
  if (pageCount <= 1) return null;

  /** 갈 곳이 없는 이전·다음: 자리와 초점은 남기고 동작만 막는다 */
  const disabledControl = (name: string, content: ReactNode) =>
    getHref !== undefined ? (
      // href가 없는 <a>는 링크로 읽히지 않으므로 역할과 초점을 직접 준다 (APG의 쓸 수 없는 링크)
      // eslint-disable-next-line jsx-a11y/anchor-is-valid
      <a
        role="link"
        aria-disabled="true"
        aria-label={name}
        tabIndex={0}
        className={classNames.link}
      >
        {content}
      </a>
    ) : (
      <button type="button" aria-disabled="true" aria-label={name} className={classNames.link}>
        {content}
      </button>
    );

  const control = (
    target: number,
    name: string | undefined,
    content: ReactNode,
    current = false,
  ) => {
    if (target < 1 || target > pageCount) return disabledControl(name ?? '', content);
    if (getHref !== undefined) {
      const props: PageLinkProps = {
        href: getHref(target),
        'aria-label': name,
        'aria-current': current ? 'page' : undefined,
        className: classNames.link,
        children: content,
      };
      if (renderLink !== undefined) return renderLink(props, target);
      return (
        <a
          href={props.href}
          aria-label={name}
          aria-current={props['aria-current']}
          className={classNames.link}
          onClick={
            onPageChange === undefined
              ? undefined
              : (event) => {
                  event.preventDefault();
                  onPageChange(target);
                }
          }
        >
          {content}
        </a>
      );
    }
    return (
      <button
        type="button"
        aria-label={name}
        aria-current={current ? 'page' : undefined}
        className={classNames.link}
        onClick={() => onPageChange?.(target)}
      >
        {content}
      </button>
    );
  };

  return (
    <nav aria-label={label ?? t('kasl.pagination.label')} className={classNames.nav}>
      <ul className={classNames.list}>
        <li className={classNames.item}>
          {control(
            page - 1,
            t('kasl.pagination.previous'),
            previous ?? t('kasl.pagination.previous'),
          )}
        </li>
        {pageRange(page, pageCount, siblings).map((entry, index) =>
          entry === PAGE_GAP ? (
            <li key={`gap-${index}`} aria-hidden="true" className={classNames.gap}>
              …
            </li>
          ) : (
            <li key={entry} className={classNames.item}>
              {control(
                entry,
                // 이름은 aria-label이 아니라 안의 글자로 준다: 보이는 숫자가 이름에 그대로 들어간다 (KWCAG 6.5.3)
                undefined,
                <>
                  <span aria-hidden="true">{entry}</span>
                  <VisuallyHidden>
                    {entry === page
                      ? t('kasl.pagination.current', { page: entry })
                      : t('kasl.pagination.page', { page: entry })}
                  </VisuallyHidden>
                </>,
                entry === page,
              )}
            </li>
          ),
        )}
        <li className={classNames.item}>
          {control(page + 1, t('kasl.pagination.next'), next ?? t('kasl.pagination.next'))}
        </li>
      </ul>
    </nav>
  );
}
