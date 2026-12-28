import {
  type ToolbarProps as HeadlessToolbarProps,
  type ToolbarRadioGroupProps as HeadlessToolbarRadioGroupProps,
  Toolbar as HeadlessToolbar,
  ToolbarRadioGroup as HeadlessToolbarRadioGroup,
} from '../headless/Toolbar.tsx';

export type ToolbarProps = HeadlessToolbarProps;
export type ToolbarRadioGroupProps = Omit<
  HeadlessToolbarRadioGroupProps,
  'className' | 'radioClassName'
>;

/*
 * 모양 (토큰만 쓴다):
 * - 도구 모음은 장식 테두리(`line`) 안에 항목을 한 줄로 늘어놓고, 좁으면 다음 줄로 넘긴다(1.4.10).
 * - 안의 토글 버튼·라디오 버튼·메뉴 버튼은 안 눌린 모양이 하나다: 테두리 1px(`line-button`, 3:1), 15px, 굵기 600,
 *   높이 40px(2.5.8). 누름·고름은 테두리가 글자 색 2px(안쪽 그림자로 더함), 굵은 글자(700), 선택 바탕이라
 *   색 없이도 굵기로 구별한다(KWCAG 5.4.1).
 *   Windows 대비 테마에서는 누름·고름을 채우지 않고 글자는 CanvasText, 2px Highlight 테두리와 굵은 글자로 보인다
 *   (`kasl-toolbar`, `controls.css`, 관리자 메뉴의 지금 위치와 같은 규칙).
 */
const ROOT = 'kasl-toolbar border-line rounded-card flex flex-wrap items-center gap-2 border p-1';
const ROOT_VERTICAL =
  'kasl-toolbar border-line rounded-card inline-flex flex-col items-stretch gap-2 border p-1';
const RADIO_GROUP = 'flex flex-wrap gap-1';
const RADIO =
  'rounded-control border-line-button bg-surface text-text text-control hover:bg-surface-raised aria-checked:bg-selected aria-checked:border-text inline-flex min-h-10 min-w-10 cursor-pointer items-center justify-center gap-1 border px-3 font-semibold aria-checked:font-bold';

/**
 * 도구 모음 (APG Toolbar). 동작은 headless `Toolbar`(Tab 한 번, 화살표·Home·End로 항목 사이), 모양은 토큰이다.
 * 항목은 기본 UI의 `Button`(누름 상태는 `aria-pressed`), 메뉴 버튼, `ToolbarRadioGroup`을 자식으로 넣는다.
 */
export function Toolbar(props: ToolbarProps) {
  const root = props.orientation === 'vertical' ? ROOT_VERTICAL : ROOT;
  return <HeadlessToolbar {...props} className={`${root} ${props.className ?? ''}`.trim()} />;
}

/** 도구 모음 안의 라디오 묶음 (위·아래 화살표로 고른다) */
export function ToolbarRadioGroup(props: ToolbarRadioGroupProps) {
  return <HeadlessToolbarRadioGroup {...props} className={RADIO_GROUP} radioClassName={RADIO} />;
}
