import {
  type WindowSplitterProps as HeadlessWindowSplitterProps,
  WindowSplitter as HeadlessWindowSplitter,
} from '../headless/WindowSplitter.tsx';

/** 이름(`label`·`labelledBy`) 둘 중 하나를 고르는 합 타입을 그대로 두고 키를 뺀다 */
type OmitEach<T, K extends PropertyKey> = T extends unknown ? Omit<T, K> : never;

export type WindowSplitterProps = OmitEach<HeadlessWindowSplitterProps, 'classNames'> & {
  /** 바깥 상자에 더할 클래스 (높이, 여백) */
  className?: string;
};

/*
 * 모양 (토큰만 쓴다):
 * - 막대의 누르는 폭은 24px(2.5.8)이고 가운데에 옅은 구분선과 점 여섯 개의 손잡이(`line-strong`, 1.4.11)를 그린다
 *   (`kasl-splitter`, `controls.css`). 마우스를 올리거나 끄는 중에는 선이 대표 색 2px이다.
 *   끌 수 있다는 것을 커서 모양으로도 알린다. 초점 선은 막대 안쪽의 둥근 선이라 창에 가리지 않는다(2.4.11).
 * - 창은 넘친 내용을 창 안에서 스크롤한다(글이 잘리지 않게, 1.4.12).
 */
const ROOT = 'border-line-strong rounded-card min-h-40 border';
const PANE = 'text-text overflow-auto p-4';
const SEPARATOR_VERTICAL =
  'kasl-splitter kasl-splitter-col w-6 cursor-col-resize focus-visible:rounded-control focus-visible:-outline-offset-2';
const SEPARATOR_HORIZONTAL =
  'kasl-splitter kasl-splitter-row h-6 cursor-row-resize focus-visible:rounded-control focus-visible:-outline-offset-2';

/**
 * 분할 막대 (APG Window Splitter). 동작은 headless `WindowSplitter`, 모양은 토큰이다.
 * 바깥 상자의 높이는 쓰는 쪽이 `className`으로 준다(기본 최소 160px).
 */
export function WindowSplitter({ className = '', ...props }: WindowSplitterProps) {
  const vertical = props.orientation !== 'horizontal';
  return (
    <HeadlessWindowSplitter
      {...props}
      classNames={{
        root: `${ROOT} ${className}`.trim(),
        primary: PANE,
        separator: vertical ? SEPARATOR_VERTICAL : SEPARATOR_HORIZONTAL,
        secondary: PANE,
      }}
    />
  );
}
