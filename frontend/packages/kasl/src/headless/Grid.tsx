import { type KeyboardEvent, type ReactNode, useRef } from 'react';
import { type GridPosition, gridCellAttributes, useGridFocus } from './a11y/grid.ts';
import { useControllableState } from './state.ts';

export interface GridColumn {
  id: string;
  /** 열 제목 (`columnheader`) */
  header: ReactNode;
}

export interface GridRow {
  id: string;
  /** 열 차례대로의 칸 내용 */
  cells: readonly ReactNode[];
}

export interface GridCellState {
  selected: boolean;
  disabled: boolean;
  /** Tab이 멈추는 활성 칸인지 */
  active: boolean;
}

export interface GridClassNames {
  root?: string;
  /** 표(`role="grid"`)를 감싸는 상자. 좁은 화면에서 표 안에서만 가로로 스크롤하게 한다 (WCAG 1.4.10) */
  scroller?: string;
  headerRow?: string;
  columnHeader?: string;
  row?: string;
  /** 행 제목 칸 (`rowHeader`가 켜졌을 때 첫 열) */
  rowHeader?: string;
  /**
   * 칸. 상태는 `aria-selected`, `aria-disabled`, `data-active`(Tab이 멈추는 활성 칸), `data-hover`(포인터를 올린 칸).
   * 모양은 `data-hover` 칸에 초점 칸과 같은 칸 표시를 그리고, 그 칸이 초점 칸이 아니면 초점 표시를 숨긴다
   */
  cell?: string;
}

/** 칸 하나를 가리키는 키: `<행 id>/<열 id>` */
export function gridCellKey(rowId: string, columnId: string): string {
  return `${rowId}/${columnId}`;
}

/** 표 이름: 보이는 제목이 있으면 그 `id`(`labelledBy`), 없으면 `label` */
export type GridName =
  { label: string; labelledBy?: never } | { labelledBy: string; label?: never };

export type GridProps = GridName & {
  columns: readonly GridColumn[];
  rows: readonly GridRow[];
  /** 표의 설명(캡션 등) 요소의 `id` */
  describedBy?: string;
  /** 첫 열을 행 제목(`rowheader`)으로 둘지. 기본 false */
  rowHeader?: boolean;
  /** 칸 고르기. `none`: 고르지 않음(기본), `single`: 한 칸, `multiple`: 여러 칸(`aria-multiselectable`) */
  selectionMode?: 'none' | 'single' | 'multiple';
  /** 고른 칸의 키들(`gridCellKey`). 주면 밖에서 상태를 쥔다 */
  value?: readonly string[];
  defaultValue?: readonly string[];
  onChange?: (selectedKeys: readonly string[]) => void;
  /** 쓸 수 없는 칸. 초점은 받고(`aria-disabled`로 읽힌다) 고르기·실행만 안 된다 */
  isCellDisabled?: (rowId: string, columnId: string) => boolean;
  /** 칸 안에 조작 요소가 없는 칸에서 Enter를 눌렀거나 칸을 눌렀을 때 */
  onActivate?: (rowId: string, columnId: string) => void;
  /** PageUp·PageDown이 옮기는 행 수. 기본 5 */
  pageSize?: number;
  /** 칸의 내용을 감싼다. 고름 표시 같은 장식은 `aria-hidden`으로 그린다 */
  renderCell?: (content: ReactNode, state: GridCellState) => ReactNode;
  classNames?: GridClassNames;
};

const NO_KEYS: readonly string[] = [];

/**
 * 그리드 (APG Grid): 칸 사이를 화살표로 2차원 이동하며 고르거나 실행하는 위젯이다. 좌석 고르기, 달력 날짜 고르기,
 * 링크·버튼을 바둑판으로 늘어놓은 목록처럼 **칸이 조작 대상**일 때 쓴다.
 * **읽기만 하는 데이터 표는 Grid가 아니라 표(`Table`, 기본 `<table>`)를 쓴다.** 그리드는 화면 낭독기의 표 읽기 키 대신
 * 위젯 키를 쓰게 하므로 읽기 전용 표에서는 오히려 불편하다.
 *
 * - `<table role="grid">`로 그린다. 열 제목(`columnheader`), 행 제목(`rowheader`, 선택), 칸(`gridcell`).
 * - 키보드(`useGridFocus`): 화살표로 한 칸(가장자리에서 멈춤), Home·End는 이 행의 처음·끝, Ctrl+Home·Ctrl+End는 첫 칸·끝 칸,
 *   PageUp·PageDown은 `pageSize` 행. Tab은 그리드에 한 번만 멈춘다(마지막으로 머문 칸).
 * - 칸 안에 링크·버튼이 하나 있으면 칸 대신 그것이 초점을 받고 Enter는 그 요소가 처리한다 (APG).
 * - 포인터는 칸 표시(`data-hover`)만 옮기고 초점과 Tab 자리는 옮기지 않는다(누름과 키보드로만 바뀐다). 칸을 누르면
 *   그 칸(칸 안의 위젯)이 초점을 받고 마우스 칸 표시를 지운다. 마우스가 초점 칸이 아닌 다른 칸 위에 있는 동안만 모양이 초점
 *   표시를 숨긴다. 칸 안의 입력란에서 편집 중이면 칸 표시를 하지 않는다.
 * - 고르기: Space(다중이면 바꾸기), Ctrl+A(다중이면 모두). 고를 수 있으면 모든 칸에 `aria-selected`를 둔다.
 *   Shift+화살표 범위 고르기와 행·열 고르기(Shift+Space, Ctrl+Space)는 지원하지 않는다.
 *
 * 사람 확인(국내 화면 낭독기): 표 이름과 "그리드", 칸으로 옮길 때 행·열 제목과 칸 내용·선택됨·사용 불가가 읽히는지,
 * 칸 안 링크의 이름이 읽히는지, 가상 커서로 모든 칸에 닿는지.
 */
export function Grid(props: GridProps) {
  const {
    columns,
    rows,
    describedBy,
    rowHeader = false,
    selectionMode = 'none',
    value,
    defaultValue = NO_KEYS,
    onChange,
    isCellDisabled,
    onActivate,
    pageSize = 5,
    renderCell,
    classNames = {},
  } = props;
  const [selected, setSelected] = useControllableState(value, defaultValue, onChange);
  const tableRef = useRef<HTMLTableElement>(null);
  const grid = useGridFocus(tableRef, {
    rowCount: rows.length,
    colCount: columns.length,
    pageSize,
  });
  const selectable = selectionMode !== 'none';
  const multiple = selectionMode === 'multiple';

  const keyAt = ({ row, col }: GridPosition): string | null => {
    const rowId = rows[row]?.id;
    const columnId = columns[col]?.id;
    return rowId === undefined || columnId === undefined ? null : gridCellKey(rowId, columnId);
  };
  const disabledAt = ({ row, col }: GridPosition): boolean => {
    const rowId = rows[row]?.id;
    const columnId = columns[col]?.id;
    return rowId === undefined || columnId === undefined
      ? true
      : (isCellDisabled?.(rowId, columnId) ?? false);
  };

  // 행 제목 칸은 고르지 않는다(이름표다)
  const headerAt = ({ col }: GridPosition) => rowHeader && col === 0;

  const select = (position: GridPosition) => {
    const key = keyAt(position);
    if (!selectable || key === null || disabledAt(position) || headerAt(position)) return;
    if (!multiple) setSelected([key]);
    else
      setSelected(
        selected.includes(key) ? selected.filter((one) => one !== key) : [...selected, key],
      );
  };

  const activate = (position: GridPosition) => {
    const rowId = rows[position.row]?.id;
    const columnId = columns[position.col]?.id;
    if (rowId === undefined || columnId === undefined || disabledAt(position)) return;
    if (selectionMode === 'single') select(position);
    onActivate?.(rowId, columnId);
  };

  const onKeyDown = (event: KeyboardEvent<HTMLTableElement>) => {
    if (event.nativeEvent.isComposing || grid.onKeyDown(event)) return;
    const position = grid.positionOfEvent(event);
    // 칸 안의 링크·버튼에서 누른 Enter·Space는 그 요소의 것이다
    const onCell = event.target instanceof Element && event.target.hasAttribute('role');
    if (position === null || !onCell) return;
    const ctrl = event.ctrlKey || event.metaKey;
    if (event.key === ' ' && !ctrl && !event.shiftKey) {
      event.preventDefault();
      select(position);
    } else if (event.key === 'Enter') {
      event.preventDefault();
      activate(position);
    } else if (multiple && ctrl && (event.key === 'a' || event.key === 'A')) {
      event.preventDefault();
      setSelected(
        rows.flatMap((row, rowIndex) =>
          columns.flatMap((column, col) =>
            disabledAt({ row: rowIndex, col }) || headerAt({ row: rowIndex, col })
              ? []
              : [gridCellKey(row.id, column.id)],
          ),
        ),
      );
    }
  };

  return (
    <div className={classNames.scroller}>
      {/* 그리드는 표를 위젯으로 쓴다(APG는 `<table role="grid">`를 쓴다). 키보드는 칸 사이 이동이다 */}
      <table
        ref={tableRef}
        // eslint-disable-next-line jsx-a11y/no-noninteractive-element-to-interactive-role
        role="grid"
        aria-label={props.label}
        aria-labelledby={props.labelledBy}
        aria-describedby={describedBy}
        aria-multiselectable={multiple ? true : undefined}
        className={classNames.root}
        {...grid.pointerProps}
        onKeyDown={onKeyDown}
        onFocus={grid.onFocus}
      >
        <thead>
          <tr role="row" className={classNames.headerRow}>
            {columns.map((column) => (
              <th
                key={column.id}
                role="columnheader"
                scope="col"
                className={classNames.columnHeader}
              >
                {column.header}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map((row, rowIndex) => (
            <tr key={row.id} role="row" className={classNames.row}>
              {columns.map((column, col) => {
                const position = { row: rowIndex, col };
                const key = gridCellKey(row.id, column.id);
                const state: GridCellState = {
                  selected: selectable && selected.includes(key),
                  disabled: disabledAt(position),
                  active: grid.active.row === rowIndex && grid.active.col === col,
                };
                const header = headerAt(position);
                const Cell = header ? 'th' : 'td';
                const content = row.cells[col];
                return (
                  <Cell
                    key={column.id}
                    role={header ? 'rowheader' : 'gridcell'}
                    scope={header ? 'row' : undefined}
                    aria-selected={selectable && !header ? state.selected : undefined}
                    aria-disabled={state.disabled ? true : undefined}
                    data-active={state.active ? '' : undefined}
                    data-hover={
                      grid.hovered?.row === rowIndex && grid.hovered.col === col ? '' : undefined
                    }
                    className={header ? classNames.rowHeader : classNames.cell}
                    {...gridCellAttributes(rowIndex, col)}
                    onClick={(event) => {
                      // 칸 안의 링크·버튼을 누른 것은 그 요소가 처리한다
                      if (event.target !== event.currentTarget && event.target instanceof Element) {
                        if (
                          event.target.closest('a[href], button, input, select, textarea') !== null
                        ) {
                          return;
                        }
                      }
                      if (multiple) select(position);
                      else activate(position);
                    }}
                  >
                    {renderCell === undefined ? content : renderCell(content, state)}
                  </Cell>
                );
              })}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
