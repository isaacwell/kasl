import {
  type TabsClassNames,
  type TabsProps as HeadlessTabsProps,
  Tabs as HeadlessTabs,
} from '../headless/Tabs.tsx';

export type TabsProps = Omit<HeadlessTabsProps, 'classNames'>;

/** 탭의 모양. 공개 화면(회원의 내 정보)도 이 값을 쓴다 */
export const TABS_CLASS_NAMES = {
  list: 'border-line flex flex-wrap gap-1 border-b',
  tab: 'text-text-muted hover:text-text hover:not-aria-disabled:kasl-overlay-fill data-selected:border-primary data-selected:text-text rounded-t-control -mb-px inline-flex min-h-11 cursor-pointer items-center gap-2 border-b-3 border-transparent px-3 font-medium aria-disabled:cursor-not-allowed data-selected:font-bold',
  // 탭은 위만 둥근 모양 그대로, 내용 칸의 초점 선은 둥근 모서리다
  panel: 'focus-visible:rounded-control pt-5 pb-4 focus-visible:outline-offset-4',
} satisfies TabsClassNames;

/**
 * 탭 (APG Tabs). 동작은 headless `Tabs`(화살표·Home·End, 기본은 고르면 바로 열림), 모양은 토큰이다.
 * 관리자 화면에서는 `AdminTabs`라는 이름으로도 가져온다.
 *
 * 고른 탭은 색만이 아니라 굵은 글자와 대표 색 밑줄(3px, 바탕과 3:1)로 보인다 (KWCAG 5.4.1). 탭 높이는 44px이다 (2.5.8).
 * 쓸 수 없는 탭은 흐리게 하지 않고 보조 글자 색이다.
 * 가로 여백은 12px이다: 사이트 설정의 코어 탭 아홉 개가 1280px 화면에서 한 줄에 드는 값이다.
 */
export function Tabs(props: TabsProps) {
  return <HeadlessTabs {...props} classNames={TABS_CLASS_NAMES} />;
}
