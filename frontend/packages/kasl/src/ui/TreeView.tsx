import {
  type TreeViewProps as HeadlessTreeViewProps,
  TreeView as HeadlessTreeView,
} from '../headless/TreeView.tsx';
import { ACTIVE_BAR_CLASS } from './active.ts';
import { expandChevronClass } from './chevron.ts';
import { CheckIcon, ChevronRightIcon } from './icons.tsx';

/** 이름(`label`·`labelledBy`) 둘 중 하나를 고르는 합 타입을 그대로 두고 키를 뺀다 */
type OmitEach<T, K extends PropertyKey> = T extends unknown ? Omit<T, K> : never;

export type TreeViewProps = OmitEach<HeadlessTreeViewProps, 'classNames' | 'renderLabel'> & {
  /** 바깥 상자에 더할 클래스 (여백, 폭) */
  className?: string;
};

/*
 * 모양 (토큰만 쓴다):
 * - 트리 노드 한 줄은 40px 높이다(2.5.8). 자식 묶음은 들여 써서 단계를 보인다. 트리의 바탕은 흰 판(`surface`)이다.
 * - 펼침은 화살표 방향(닫힘 ›, 열림 ⌄)으로, 고름은 바탕(`selected`, 보조)에 더해 굵은 글자와 끝의 체크 표시로 보인다 (KWCAG 5.4.1).
 *   화살표는 글자색, 체크는 대표 색이라 배경과 3:1 이상이다(1.4.11). 자식 없는 노드의 화살표 자리에는 작은 점(지름 5px,
 *   보조 글자 색)을 두어 막대·아이콘·글자 간격이 노드마다 같아 보인다(장식).
 * - 초점은 트리(`tree`)가 쥐고 있으므로 트리에 초점 테두리가 그려지고, 활성 노드 줄에는 시작 쪽 세로 막대와 한 단 올린 바탕을
 *   그린다(가상 초점도 보여야 한다, KWCAG 6.1.2). 막대는 각 줄 바탕의 시작 쪽(아이콘 앞)이다.
 *   활성 표시는 트리에 초점이 있을 때(`data-active`, 마우스로 눌러 초점이 들어와도) 그린다.
 * - 마우스를 올린 노드 줄(`data-hover`)은 활성 노드와 같은 모양(세로 막대 + 한 단 올린 바탕)이다. 마우스가 활성 노드가 아닌
 *   노드 위에 있는 동안은 활성 표시가 숨어 표시는 늘 하나다. 쓸 수 없는 노드에는 그리지 않는다(마우스에 반응하지
 *   않고 활성 표시가 그대로 보인다).
 * - 한 단 올린 바탕은 반투명 겹침(`kasl-overlay-fill`, `kasl-hover-mark`)이라 회색 상자 위나 고른 바탕 위에서도 보이고,
 *   고른 노드는 고른 바탕이 한 단 진해진다.
 */
const ROOT = 'group/tree rounded-card border-line bg-surface flex flex-col border p-1';
const ROW = `${ACTIVE_BAR_CLASS} text-text rounded-control data-selected:bg-selected flex min-h-10 cursor-pointer items-center gap-2 data-disabled:cursor-not-allowed data-disabled:kasl-text-disabled data-selected:font-bold data-active:before:block data-active:kasl-overlay-fill data-hover:not-data-disabled:before:block data-hover:not-data-disabled:kasl-hover-mark`;
const GROUP = 'flex flex-col ps-6';
/** 자식 없는 노드의 화살표 자리에 두는 점. 바탕색으로 칠하므로 Windows 대비 테마에서는 강제 색을 끈다(보조 글자 색 = CanvasText) */
const LEAF_DOT = 'bg-text-muted size-1.25 rounded-full forced-colors:forced-color-adjust-none';

/**
 * 트리 보기 (APG Tree View). 동작은 headless `TreeView`, 모양은 토큰이다(관리자·공개 화면 공용).
 * 분류·폴더처럼 단계가 있는 목록을 펼치고 고를 때 쓴다. 사이트 주 메뉴에는 쓰지 않는다(`NavMenu`).
 */
export function TreeView({ className = '', ...props }: TreeViewProps) {
  return (
    <HeadlessTreeView
      {...props}
      renderLabel={(node, state) => (
        <>
          <span
            aria-hidden="true"
            className="inline-flex size-5 shrink-0 items-center justify-center"
          >
            {state.parent ? (
              <ChevronRightIcon className={`size-5 ${expandChevronClass(state.expanded)}`} />
            ) : (
              <span className={LEAF_DOT} />
            )}
          </span>
          <span className="min-w-0 flex-1 break-words">{node.label}</span>
          {state.selected && <CheckIcon className="text-primary ms-auto size-5 shrink-0" />}
        </>
      )}
      classNames={{ root: `${ROOT} ${className}`.trim(), row: ROW, group: GROUP }}
    />
  );
}
