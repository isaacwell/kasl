import { type KeyboardEvent, type ReactNode, useMemo, useRef } from 'react';
import { gridCellAttributes, gridRowAttributes, useGridFocus } from './a11y/grid.ts';
import { treeStepOf, visibleTreeNodes } from './a11y/tree.ts';
import type { GridColumn, GridName } from './Grid.tsx';
import { useControllableState } from './state.ts';

export interface TreegridRow {
  id: string;
  /** 열 차례대로의 칸 내용. 첫 열이 트리 단계를 보이는 열이다 */
  cells: readonly ReactNode[];
  /** 자식 행. 있으면(빈 배열 포함) 펼치고 접는 부모 행이다 */
  children?: readonly TreegridRow[];
}

export interface TreegridCellState {
  /** 열 차례 (0부터) */
  column: number;
  level: number;
  parent: boolean;
  expanded: boolean;
}

export interface TreegridClassNames {
  /** 표를 감싸는 상자. 좁은 화면에서 표 안에서만 가로로 스크롤하게 한다 (WCAG 1.4.10) */
  scroller?: string;
  /** `role="treegrid"`. CSS grid로 그리면 열 틀(`grid-template-columns`)은 부품이 열 수로 정한다 */
  root?: string;
  headerRow?: string;
  columnHeader?: string;
  /** 행. 상태는 `aria-expanded`, `aria-level`, `data-active`(Tab이 멈추는 자리가 이 행) */
  row?: string;
  /**
   * 칸. 상태는 `data-active`(Tab이 멈추는 자리가 이 칸), `data-hover`(포인터를 올린 칸). 모양은 `data-hover` 칸에 초점 칸과
   * 같은 칸 표시를 그리고, 그 칸이 초점 칸이 아니면 초점 표시를 숨긴다
   */
  cell?: string;
}

export type TreegridProps = GridName & {
  columns: readonly GridColumn[];
  rows: readonly TreegridRow[];
  describedBy?: string;
  /** 펼친 행의 id들. 주면 밖에서 상태를 쥔다 */
  expanded?: readonly string[];
  defaultExpanded?: readonly string[];
  onExpandedChange?: (expandedIds: readonly string[]) => void;
  /** 행에서 Enter를 눌렀을 때(자식이 없는 행), 칸에서 Enter를 눌렀을 때(`columnId`가 함께 온다) */
  onActivate?: (rowId: string, columnId?: string) => void;
  /** PageUp·PageDown이 옮기는 행 수. 기본 5 */
  pageSize?: number;
  /** 칸의 내용을 감싼다(첫 열의 들여쓰기와 펼침 표시 등). 장식은 `aria-hidden`으로 그린다 */
  renderCell?: (content: ReactNode, state: TreegridCellState) => ReactNode;
  classNames?: TreegridClassNames;
};

const NO_IDS: readonly string[] = [];

/**
 * 트리 그리드 (APG Treegrid): 행마다 여러 열이 있고 행이 단계로 묶인 목록(답글이 달린 글 목록, 하위 조직이 있는 부서 표).
 * 열이 없는 단계 목록은 `TreeView`, 읽기만 하는 표는 `Table`을 쓴다.
 *
 * - 행에 초점을 주는 방식이다(APG "row focus"). 행과 칸이 모두 초점을 받는다. `Grid`의 2차원 이동 도우미(`useGridFocus`)와
 *   `TreeView`의 트리 도우미(`visibleTreeNodes`, `treeStepOf`)를 함께 쓴다.
 * - 행: 오른쪽 화살표는 닫힌 부모 행을 펼치고, 그 밖에는 첫 칸으로. 왼쪽 화살표는 열린 부모 행을 접고, 아니면 부모 행으로.
 *   위·아래·PageUp·PageDown은 행 사이, Home·End(Ctrl 함께도)는 첫 행·끝 행. Enter는 부모 행을 펼치고 접는다.
 * - 칸: 좌·우는 이웃 칸(첫 칸에서 왼쪽은 행으로), 위·아래는 같은 열의 위·아래 행, Home·End는 이 행의 처음·끝 칸,
 *   Ctrl+Home·Ctrl+End는 같은 열의 첫 행·끝 행. 가장자리에서 멈춘다.
 * - 포인터는 늘 칸 단위다: 포인터를 올린 칸에 칸 표시(`data-hover`)만 그리고 초점과 Tab 자리는 옮기지 않는다.
 *   칸을 누르면 그 칸이 초점을 받고(칸은 `tabIndex=-1`이라 브라우저가 준다) 마우스 칸 표시를 지운다.
 *   마우스가 초점 칸·행이 아닌 칸 위에 있는 동안만 모양이 초점 표시를 숨긴다.
 * - Tab은 트리 그리드에 한 번 멈추고 다음 Tab은 트리 그리드를 떠난다(행 안의 조작 요소 사이를 Tab으로 돌지 않는다).
 * - 행마다 `aria-level`, `aria-setsize`, `aria-posinset`, 부모 행에만 `aria-expanded`. 고르기는 지원하지 않는다.
 * - 칸이 표의 열에 맞게 줄을 서도록 행을 CSS grid로 그린다(행에 초점 테두리를 그리려면 행이 상자여야 한다. 표의 `<tr>`은
 *   브라우저에 따라 테두리를 그리지 않는다).
 *
 * 사람 확인(국내 화면 낭독기): 트리 그리드 이름과 "트리 그리드", 행으로 옮길 때 행 내용·단계·펼침/접힘이, 칸으로 옮길 때
 * 열 제목과 칸 내용이 읽히는지, 펼치고 접을 때 바뀐 상태가 읽히는지.
 */
export function Treegrid(props: TreegridProps) {
  const {
    columns,
    rows,
    describedBy,
    expanded: expandedValue,
    defaultExpanded = NO_IDS,
    onExpandedChange,
    onActivate,
    pageSize = 5,
    renderCell,
    classNames = {},
  } = props;
  const [expanded, setExpanded] = useControllableState(
    expandedValue,
    defaultExpanded,
    onExpandedChange,
  );
  const visible = useMemo(() => visibleTreeNodes(rows, expanded), [rows, expanded]);
  const rootRef = useRef<HTMLDivElement>(null);
  const grid = useGridFocus(rootRef, {
    rowCount: visible.length,
    colCount: columns.length,
    pageSize,
    keepColumn: true,
    rowFocus: true,
  });

  const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    if (event.nativeEvent.isComposing) return;
    const position = grid.positionOfEvent(event);
    if (position === null) return;
    const item = visible[position.row];
    const plain = !event.ctrlKey && !event.metaKey && !event.altKey && !event.shiftKey;
    const rtl = getComputedStyle(event.currentTarget).direction === 'rtl';
    const forward = rtl ? 'ArrowLeft' : 'ArrowRight';
    const backward = rtl ? 'ArrowRight' : 'ArrowLeft';

    if (position.col < 0 && item !== undefined && plain) {
      if (event.key === forward || event.key === backward) {
        event.preventDefault();
        const step = treeStepOf(visible, position.row, event.key === forward ? 'open' : 'close');
        if (step?.type === 'expand') setExpanded([...expanded, step.id]);
        else if (step?.type === 'collapse') setExpanded(expanded.filter((id) => id !== step.id));
        // 열린 부모 행에서 오른쪽은 첫 자식 행이 아니라 이 행의 첫 칸으로 간다 (APG Treegrid)
        else if (event.key === forward) grid.focusAt({ row: position.row, col: 0 });
        else if (step?.type === 'focus') grid.focusAt({ row: step.index, col: -1 });
        return;
      }
      if (event.key === 'Enter') {
        event.preventDefault();
        if (item.parent) {
          const id = item.node.id;
          setExpanded(item.expanded ? expanded.filter((one) => one !== id) : [...expanded, id]);
        } else {
          onActivate?.(item.node.id);
        }
        return;
      }
    }
    if (position.col === 0 && event.key === backward && plain) {
      event.preventDefault();
      grid.focusAt({ row: position.row, col: -1 });
      return;
    }
    if (grid.onKeyDown(event)) return;
    const onCell = event.target instanceof Element && event.target.hasAttribute('role');
    if (position.col >= 0 && event.key === 'Enter' && onCell && item !== undefined) {
      event.preventDefault();
      onActivate?.(item.node.id, columns[position.col]?.id);
    }
  };

  return (
    <div className={classNames.scroller}>
      {/* 초점은 행과 칸이 받는다(roving tabindex). 묶음 자체는 Tab이 멈추지 않는다 */}
      {/* eslint-disable-next-line jsx-a11y/interactive-supports-focus */}
      <div
        ref={rootRef}
        role="treegrid"
        aria-label={props.label}
        aria-labelledby={props.labelledBy}
        aria-describedby={describedBy}
        aria-rowcount={visible.length + 1}
        className={classNames.root}
        style={{ gridTemplateColumns: `repeat(${String(columns.length)}, auto)` }}
        {...grid.pointerProps}
        onKeyDown={onKeyDown}
        onFocus={grid.onFocus}
      >
        <div role="row" aria-rowindex={1} className={classNames.headerRow}>
          {columns.map((column) => (
            <div key={column.id} role="columnheader" className={classNames.columnHeader}>
              {column.header}
            </div>
          ))}
        </div>
        {visible.map((item, rowIndex) => (
          // 행의 tabIndex와 키보드는 2차원 이동 도우미(useGridFocus)가 맡는다
          // eslint-disable-next-line jsx-a11y/click-events-have-key-events, jsx-a11y/interactive-supports-focus
          <div
            key={item.node.id}
            role="row"
            aria-rowindex={rowIndex + 2}
            aria-level={item.level}
            aria-setsize={item.setSize}
            aria-posinset={item.posInSet}
            aria-expanded={item.parent ? item.expanded : undefined}
            data-active={grid.active.row === rowIndex && grid.active.col < 0 ? '' : undefined}
            className={classNames.row}
            {...gridRowAttributes(rowIndex)}
            onClick={(event) => {
              if (
                event.target instanceof Element &&
                event.target.closest('a[href], button') !== null
              ) {
                return;
              }
              // 부모 행의 첫 칸(펼침 표시가 있는 칸)을 누르면 펼치고 접는다
              const cell =
                event.target instanceof Element ? event.target.closest('[role="gridcell"]') : null;
              if (item.parent && cell === event.currentTarget.firstElementChild) {
                const id = item.node.id;
                setExpanded(
                  item.expanded ? expanded.filter((one) => one !== id) : [...expanded, id],
                );
              }
            }}
          >
            {columns.map((column, col) => {
              const content = item.node.cells[col];
              const state: TreegridCellState = {
                column: col,
                level: item.level,
                parent: item.parent,
                expanded: item.expanded,
              };
              return (
                <div
                  key={column.id}
                  role="gridcell"
                  data-active={
                    grid.active.row === rowIndex && grid.active.col === col ? '' : undefined
                  }
                  data-hover={
                    grid.hovered?.row === rowIndex && grid.hovered.col === col ? '' : undefined
                  }
                  className={classNames.cell}
                  {...gridCellAttributes(rowIndex, col)}
                >
                  {renderCell === undefined ? content : renderCell(content, state)}
                </div>
              );
            })}
          </div>
        ))}
      </div>
    </div>
  );
}
