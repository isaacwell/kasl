import { type ReactNode, type RefObject, useEffect, useId, useRef, useState } from 'react';

export interface TableColumn<Row> {
  /** 열의 키 (React key) */
  key: string;
  /** 열 제목 (`<th scope="col">`) */
  header: ReactNode;
  /** 칸의 내용 */
  cell: (row: Row) => ReactNode;
  /** 이 열의 칸이 행 제목인지 (`<th scope="row">`). 이름·날짜처럼 행을 대표하는 열 하나에 준다 */
  rowHeader?: boolean;
  /** 이 열의 정렬(열 제목과 본문 칸 모두). 숫자 열은 `end`(끝 맞춤), 짧은 상태·체크 표시는 `center`. 기본 `start` */
  align?: 'start' | 'center' | 'end';
  /**
   * 이 열의 칸을 줄바꿈하지 않는다. 날짜·이름·금액처럼 짧은 값의 열에 지정하고, 긴 글의 열에는 지정하지 않는다. 좁은 화면에서도 표라서
   * 모든 폭에 적용한다: 넘치면 표 상자 안에서 가로로 스크롤한다
   */
  nowrap?: boolean;
}

export interface TableProps<Row> {
  /** 표 제목 (`<caption>`). 무엇을 담은 표인지 한 줄로. 빠뜨리지 않도록 필수다 (KWCAG 5.3.1) */
  caption: ReactNode;
  columns: readonly TableColumn<Row>[];
  rows: readonly Row[];
  getRowKey: (row: Row, index: number) => string | number;
  className?: string;
}

/*
 * 모양: 둥근 카드 안의 흰 판(`surface`) 표. 머리 행은 한 단 올린 바탕, 행 사이는 옅은 선이다.
 * 열 제목의 정렬은 그 열의 칸 정렬과 같다(글은 시작 쪽, 숫자는 끝 쪽): 제목과 값이 같은 세로 선에 선다.
 * 마지막 행의 아래 선은 카드 테두리와 겹쳐 굵어 보이지 않게 없앤다.
 * 행에 마우스를 올리면 바탕과 함께 그 행의 위아래 선이 대표 색 2px로 바뀐다(`kasl-table-hover`, base.css). 관리자 목록 표
 * (`DataTable`)도 같은 규칙을 쓴다.
 */
const BOX = 'border-line rounded-card bg-surface relative max-w-full overflow-x-auto border';
const TABLE =
  'kasl-table-hover text-control w-full border-collapse text-start [&>tbody>tr:last-child>*]:border-b-0';
const CAPTION = 'text-text px-4 pt-3 pb-2 text-start font-bold';
const HEAD_CELL =
  'bg-surface-raised text-text-muted border-line border-b px-4 py-2.5 text-sm font-semibold whitespace-nowrap';
const CELL = 'text-text border-line border-b px-4 py-2.5 align-middle';
/*
 * 공개 화면의 `overflow-wrap: anywhere`는 열의 최소 폭을 한 글자까지 줄인다. 어떤 열을 줄바꿈하지 않으면 그 폭을 나머지 열이 내어 주어
 * 한 글자씩 나뉘므로, 그 표의 나머지 열은 가장 긴 낱말보다 좁아지지 않게 한다(`break-word`는 최소 폭을 줄이지 않는다).
 */
const NOWRAP = 'whitespace-nowrap';
const KEEP_WORDS = 'wrap-break-word';
const ALIGN = { start: 'text-start', center: 'text-center', end: 'text-end' } as const;

/** 상자가 가로로 넘치는지. 넘칠 때만 키보드로 스크롤할 수 있게 초점을 받는다 */
function useOverflowing(ref: RefObject<HTMLElement | null>): boolean {
  const [overflowing, setOverflowing] = useState(false);
  useEffect(() => {
    const element = ref.current;
    if (element === null) return undefined;
    const measure = () => {
      setOverflowing(element.scrollWidth > element.clientWidth + 1);
    };
    measure();
    if (typeof ResizeObserver === 'undefined') return undefined;
    const observer = new ResizeObserver(measure);
    observer.observe(element);
    const table = element.firstElementChild;
    if (table !== null) observer.observe(table);
    return () => {
      observer.disconnect();
    };
  }, [ref]);
  return overflowing;
}

/**
 * 데이터 표 (APG Table, 공개 화면용). 기본 요소 `<table>`이다: 표 제목은 `<caption>`, 열 제목은 `<th scope="col">`,
 * 행 제목은 `<th scope="row">`. 화면 배치에 쓰지 않고, 표 안에 표를 넣지 않는다 (KWCAG 5.3.1).
 * 정렬·고르기·쪽 이동이 있는 관리자 목록은 관리자 화면의 `DataTable`을 쓴다.
 *
 * - 좁은 화면에서 표가 넘치면 **표 상자 안에서만** 가로로 스크롤한다. 페이지 전체는 가로로 스크롤되지 않는다 (WCAG 1.4.10).
 *   넘칠 때 상자는 표 제목을 이름으로 한 `region`이 되고 초점을 받아 화살표 키로 스크롤한다(넘치지 않으면 Tab이 멈추지 않는다).
 * - 줄무늬나 색만으로 행을 구별하지 않는다. 열 제목 행은 옅은 바탕과 굵은 글자, 아래 선으로 나눈다.
 *
 * 사람 확인(국내 화면 낭독기): 표 제목과 "몇 행 몇 열"이 읽히는지, 칸을 옮길 때 열 제목(과 행 제목)이 함께 읽히는지,
 * 좁은 화면에서 표 상자가 표 제목으로 읽히는지.
 */
export function Table<Row>({ caption, columns, rows, getRowKey, className = '' }: TableProps<Row>) {
  const captionId = useId();
  const boxRef = useRef<HTMLDivElement>(null);
  const overflowing = useOverflowing(boxRef);
  const align = (column: TableColumn<Row>) => ALIGN[column.align ?? 'start'];
  const someNowrap = columns.some((column) => column.nowrap === true);
  const cellClass = (column: TableColumn<Row>) => {
    const wrap = column.nowrap === true ? ` ${NOWRAP}` : someNowrap ? ` ${KEEP_WORDS}` : '';
    return `${CELL} ${align(column)}${wrap}`;
  };
  return (
    <div
      ref={boxRef}
      className={`${BOX} ${className}`.trim()}
      data-kasl-table-box=""
      role={overflowing ? 'region' : undefined}
      aria-labelledby={overflowing ? captionId : undefined}
      // eslint-disable-next-line jsx-a11y/no-noninteractive-tabindex -- 넘친 표를 키보드로 스크롤하는 자리다 (WCAG 2.1.1)
      tabIndex={overflowing ? 0 : undefined}
    >
      <table className={TABLE}>
        <caption id={captionId} className={CAPTION}>
          {caption}
        </caption>
        <thead>
          <tr>
            {columns.map((column) => (
              <th key={column.key} scope="col" className={`${HEAD_CELL} ${align(column)}`}>
                {column.header}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map((row, index) => (
            <tr key={getRowKey(row, index)}>
              {columns.map((column) =>
                column.rowHeader === true ? (
                  <th key={column.key} scope="row" className={`${cellClass(column)} font-bold`}>
                    {column.cell(row)}
                  </th>
                ) : (
                  <td key={column.key} className={cellClass(column)}>
                    {column.cell(row)}
                  </td>
                ),
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
