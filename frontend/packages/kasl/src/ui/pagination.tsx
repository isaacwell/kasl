import type { PaginationClassNames } from '../headless/Pagination.tsx';
import { QUIET_DISABLED_CLASS } from './Button.tsx';
import { ChevronLeftIcon, ChevronRightIcon } from './icons.tsx';

/*
 * 쪽 이동의 모양. 관리자 목록 표(`DataTable`)와 공개 화면의 쪽 이동(`site-ui`의 `PageNav`, 게시판·댓글 모듈의
 * 기본 `classNames.pagination`)이 이 한 원천을 headless `Pagination`에 준다.
 *
 * - 쪽 번호와 이전·다음은 테두리 없는 32px 칸이다(누르는 크기 24×24px 이상, KWCAG 6.1.3). 마우스를 올리면 반투명 겹침.
 * - 지금 쪽은 대표 색으로 채우고(바탕과 3:1, 채움 자체가 표시) 굵게 쓴다. 상태는 `aria-current="page"`가 전한다.
 *   Windows 대비 테마에서는 채우지 않고(글자는 Canvas 위의 CanvasText) 2px Highlight 테두리와 굵은 글자로 보인다. Highlight 위의
 *   HighlightText는 대비가 팔레트에 달리기 때문이다(관리자 메뉴의 지금 위치와 같은 규칙).
 *   인쇄할 때도 배경이 찍히지 않으므로 글자색 2px 테두리로 보인다.
 * - 이전·다음은 화살표 아이콘이고 이름("이전 쪽")은 headless 부품의 `aria-label`이다. 갈 곳이 없으면 `aria-disabled`로 남고
 *   글자색만 바뀐다(테두리 없는 버튼의 쓸 수 없는 모양).
 */
export const PAGE_LINK_CLASS = `text-text hover:not-aria-[current=page]:not-aria-disabled:not-disabled:kasl-overlay-fill not-forced-colors:aria-[current=page]:bg-primary-fill not-forced-colors:aria-[current=page]:text-on-primary-fill not-forced-colors:aria-[current=page]:hover:bg-primary-fill rounded-control inline-flex min-h-8 min-w-8 cursor-pointer items-center justify-center border border-transparent px-1 text-sm font-medium tabular-nums aria-[current=page]:font-bold forced-colors:aria-[current=page]:border-2 forced-colors:aria-[current=page]:border-primary print:aria-[current=page]:border-2 print:aria-[current=page]:border-current ${QUIET_DISABLED_CLASS}`;

/** 쪽 이동의 목록·칸·생략 표시. 감싸는 `nav`의 자리(여백, 정렬)는 놓는 곳이 정한다 */
export const PAGINATION_CLASS_NAMES = {
  list: 'flex flex-wrap items-center gap-0.5',
  link: PAGE_LINK_CLASS,
  gap: 'text-text-muted inline-flex w-5 justify-center',
} as const satisfies PaginationClassNames;

/** 이전·다음 칸 안의 화살표(장식). 오른쪽에서 왼쪽으로 쓰는 언어에서는 뒤집는다 */
export const PAGINATION_ARROWS = {
  previous: <ChevronLeftIcon className="size-4 rtl:rotate-180" />,
  next: <ChevronRightIcon className="size-4 rtl:rotate-180" />,
};
