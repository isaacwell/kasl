/* eslint-disable jsx-a11y/no-redundant-roles, jsx-a11y/no-interactive-element-to-noninteractive-role --
   좁은 화면에서 표를 카드형으로 바꾸려고 display를 바꾼다. 일부 브라우저는 그때 표의 의미를 잃으므로 역할을 직접 적는다. */
import { useKaslAdminT } from './messages/index.ts';
import {
  type KeyboardEvent,
  type ReactNode,
  type RefObject,
  type SyntheticEvent,
  useEffect,
  useId,
  useRef,
} from 'react';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { announce } from '../headless/a11y/live-region.tsx';
import { type MenuAction, MenuButton } from '../headless/MenuButton.tsx';
import { Pagination } from '../headless/Pagination.tsx';
import { checkClass } from '../ui/form.tsx';
import { MENU_ITEM_CLASS } from '../ui/MenuButton.tsx';
import { PAGINATION_ARROWS, PAGINATION_CLASS_NAMES } from '../ui/pagination.tsx';
import { ChevronDownIcon, ChevronUpIcon, MoreIcon, SortIcon } from './icons.tsx';
import { useHorizontalOverflow } from './overflow.ts';
import { PAGE_SIZE_OPTIONS } from './paging.ts';

/** 새 결과를 기다리는 동안 일괄 동작의 누름을 버튼에 닿기 전에 거둔다(capture) */
function cancelEvent(event: SyntheticEvent) {
  event.preventDefault();
  event.stopPropagation();
}

/**
 * 행이 사라진 뒤 초점을 받은 표 제목에서 Tab을 누르면 표의 첫 행으로, Shift+Tab을 누르면 표 앞으로 가게 한다. Firefox는 `<caption>`을
 * 표의 행 뒤에 있는 것으로 세어, 제목에서 Tab을 누르면 남은 행을 모두 건너뛴다 (KWCAG 6.1.2). 키의 기본 동작이 시작하는 자리를
 * 표로 바꾸기만 하고, 어디로 갈지는 브라우저가 정한다.
 */
function tabFromTable(event: KeyboardEvent<HTMLTableCaptionElement>) {
  if (event.key !== 'Tab' || event.target !== event.currentTarget) return;
  const table = event.currentTarget.closest('table');
  if (table === null) return;
  table.tabIndex = -1;
  table.addEventListener(
    'blur',
    () => {
      table.removeAttribute('tabindex');
    },
    { once: true },
  );
  focusByCode(table, { preventScroll: true });
}

export interface DataTableColumn<Row> {
  id: string;
  /** 열 제목 */
  header: string;
  cell: (row: Row) => ReactNode;
  /** 열 제목을 정렬 버튼으로 만들지 */
  sortable?: boolean;
  /** 행의 이름이 되는 열(제목 등). 행 머리글(`<th scope="row">`)로 그린다 */
  rowHeader?: boolean;
  /**
   * 넓은 화면에서 칸의 글을 한 줄로 둔다. 짧은 이름·날짜·버튼처럼 두 줄로 갈라지면 읽기 어려운 열에 쓰고,
   * 긴 글이 들어가는 열에는 쓰지 않는다(그 열이 남은 폭을 나눠 갖는다). 좁은 화면의 카드형에서는 줄을 바꾼다
   */
  nowrap?: boolean;
  /**
   * 본문 칸의 정렬. 기본 `start`. 숫자·건수는 `end`, 짧은 상태·체크 표시는 `center`.
   * 열 제목은 늘 가운데다
   */
  align?: 'start' | 'center' | 'end';
}

export type SortDirection = 'ascending' | 'descending';

export interface DataTableSort {
  column: string;
  direction: SortDirection;
}

export interface DataTableSelection {
  /** 고른 행의 id */
  selected: ReadonlySet<string>;
  onChange: (selected: ReadonlySet<string>) => void;
  /**
   * 기본 `multiple`(체크박스). `single`은 하나만 고르는 표다: 행마다 라디오 버튼이고 전체 선택과 고른 수가 없다. 화살표 키로 행을
   * 옮기며 고른다. 처리 줄(`bulkActions`)과 함께 쓰지 않는다
   */
  mode?: 'multiple' | 'single';
  /** 고른 수를 화면의 다른 자리(찾기 대화상자의 아래쪽)에 보여 표 제목에는 두지 않을 때 `false` */
  showCount?: boolean;
}

/** 고른 행을 처리하는 줄의 글. 무엇을 고르는 표인지 적는다("댓글 3개 선택함") */
export interface DataTableBulkText {
  /** 처리 줄의 이름(화면 낭독기): "선택한 댓글 처리" */
  label: string;
  /** 고른 행이 없을 때 버튼 대신 보이는 안내: "처리할 댓글을 표에서 선택해 주세요." */
  hint: string;
  /** 고른 수: "댓글 3개 선택함" */
  selected: (count: number) => string;
}

export interface DataTablePagination {
  /** 지금 쪽 (1부터) */
  page: number;
  pageCount: number;
  onPageChange: (page: number) => void;
  /** 한 쪽의 행 수. `onPageSizeChange`와 함께 주면 표 아래에 행 수 선택(20/50/100)을 그린다 */
  pageSize?: number;
  /** 행 수를 고를 때. 1쪽으로 돌아가는 것은 부르는 쪽이 한다(`usePagingParams`) */
  onPageSizeChange?: (size: number) => void;
  /** 전체 행 수. 가장 작은 선택지보다 많을 때만 행 수 선택을 그린다(고를 뜻이 없으면 그리지 않는다) */
  totalItems?: number;
}

export interface DataTableProps<Row> {
  /** 표 제목. 보이는 `<caption>`으로 그린다 (KWCAG 5.3.1) */
  caption: string;
  /**
   * 표 제목을 화면에서 숨기고 화면낭독기에만 읽힌다. 바로 위의 보이는 제목(`h2`)과 글이 같아 두 번 보일 때만 쓴다.
   * 요약(`summary`)과 선택 개수도 함께 숨으므로 그것을 쓰는 표에는 쓰지 않는다
   */
  captionHidden?: boolean;
  /** 표 제목 요소의 ref. 행이 사라진 뒤 초점을 옮길 자리다(`useRemovedRowFocus`) */
  captionRef?: RefObject<HTMLTableCaptionElement | null>;
  /** 표 요약(구조, 읽는 방법). 제목과 같은 글을 쓰지 않는다. `<caption>` 안에 함께 넣는다 */
  summary?: string;
  columns: readonly DataTableColumn<Row>[];
  rows: readonly Row[];
  getRowId: (row: Row) => string;
  /** 행의 이름(글 제목 등). 선택 체크박스와 관리 메뉴의 이름에 쓴다: "<이름> 선택", "<이름> 관리" */
  getRowName: (row: Row) => string;
  sort?: DataTableSort;
  onSortChange?: (sort: DataTableSort) => void;
  selection?: DataTableSelection;
  /** 행마다의 동작 메뉴. 빈 배열이면 그 행에는 그리지 않는다 */
  rowActions?: (row: Row) => readonly MenuAction[];
  pagination?: DataTablePagination;
  /** 행이 없을 때 보일 것. 다음 할 일을 함께 준다("아직 공지가 없습니다 [새 공지]") */
  empty?: ReactNode;
  /**
   * 지금 연 항목의 행 id. 그 행은 `aria-current="true"`이고 굵은 글자 + 옅은 바탕으로 보인다
   * (목록 옆에 상세를 여는 화면). 체크박스 선택과는 다르다
   */
  currentRowId?: string | undefined;
  /**
   * 고른 행에 할 일괄 동작(버튼들). `selection`과 함께 주면 표 바로 위에 붙은 처리 줄에, 하나 이상 골랐을 때 고른 수와 함께
   * 보인다. 고른 행이 없으면 버튼 대신 안내 글이 보인다. "처리 선택 → 실행"으로 만들지 않고 처리마다 버튼을 준다
   */
  bulkActions?: ReactNode;
  /** 처리 줄의 글. 주지 않으면 "항목"으로 적는다. `bulkActions`와 함께 준다 */
  bulkText?: DataTableBulkText;
  /**
   * 쪽·필터를 바꾼 뒤 새 결과를 기다리는 중(이전 결과를 그대로 보이는 동안, 목록 질의의 `isPlaceholderData`).
   * 표에 `aria-busy`와 "불러오는 중"을 보이고 행을 흐리게 하며, 이전 결과의 행을 골라 일괄 동작하지 않게 선택과 일괄 동작을 잠시 막는다.
   * 쪽 이동 알림("N쪽으로 이동했습니다")은 새 결과가 온 뒤에 한다
   */
  busy?: boolean;
}

/*
 * 모양: 표는 둥근 카드 안의 흰 판(`surface`)이고, 머리 행은 한 단 올린 바탕, 행 사이는 옅은 선이다. 마지막 행의
 * 아래 선은 없앤다(카드 테두리와 겹쳐 굵은 선으로 보이지 않게). 열 제목과 본문 칸은 열마다 같은 정렬(`align`)이다.
 * 행 hover(바탕 + 위아래 대표 색 2px 선)는 기본 UI 표(`Table`)와 같은 규칙(`kasl-table-hover`, base.css)을 넓은 화면에서 쓴다.
 * 좁은 화면의 행은 카드라 선을 바꾸지 않고 바탕만 바꾼다.
 */
// 한국어 낱말 가운데에서 줄을 나누지 않는다(띄어쓰기에서만 나눈다). 띄어쓰기 없이 긴 값(주소 등)은 칸 끝에서 나눈다.
// 칸 사이 여백은 12px씩, 표의 양 끝만 표 제목과 맞춰 16px이다(열이 많은 표에서 글이 쓸 폭을 남긴다)
const CELL =
  'px-3 py-3 align-middle break-keep md:first:ps-4 md:last:pe-4 wrap-break-word max-md:wrap-anywhere max-md:flex max-md:items-center max-md:gap-2 max-md:px-0';
const ALIGN = { start: 'text-start', center: 'md:text-center', end: 'md:text-end' } as const;
const HEAD =
  'border-line text-text-muted md:bg-surface-raised border-b px-3 py-2.5 md:first:ps-4 md:last:pe-4 text-start text-sm font-semibold whitespace-nowrap';
/** 행 동작 메뉴: 다른 메뉴(`MenuButton`)와 같은 활성 표시(세로 막대 + 바탕). 항목 글은 줄을 바꾸지 않는다 */
const ROW_ACTIONS_MENU =
  'group/menu rounded-card border-line bg-surface shadow-raised z-10 min-w-40 overflow-auto border p-1';
const ROW_ACTIONS_ITEM = `${MENU_ITEM_CLASS} whitespace-nowrap`;
// 고른 행 수는 지금 쪽과 같은 모양(대표 색으로 채움, 굵은 글자)이다. 색만으로 알리지 않고 aria-pressed가 상태를 전한다.
// Windows 대비 테마에서는 지금 쪽처럼 채우지 않고 2px Highlight 테두리와 굵은 글자다(평소에는 테두리가 없어 크기는 그대로)
const SIZE_BUTTON =
  'text-text hover:not-aria-pressed:kasl-overlay-fill not-forced-colors:aria-pressed:bg-primary-fill not-forced-colors:aria-pressed:text-on-primary-fill not-forced-colors:aria-pressed:hover:bg-primary-fill rounded-control min-h-8 min-w-10 cursor-pointer px-2 text-sm font-medium tabular-nums aria-pressed:font-bold forced-colors:aria-pressed:border-2 forced-colors:aria-pressed:border-primary';

/** 고른 행의 체크박스 옆에서 초점을 받을 때만 보이는 [처리 버튼으로 이동]. 표의 칸을 밀지 않게 띄운다.
 * `not-sr-only`가 여백과 줄바꿈을 되돌리므로 둘은 `focus:`로 준다 */
const BULK_JUMP =
  'bg-surface text-link rounded-control border-line-strong sr-only min-h-10 items-center border font-medium underline focus:not-sr-only focus:px-3 focus:whitespace-nowrap focus:absolute focus:start-10 focus:top-1/2 focus:z-10 focus:inline-flex focus:-translate-y-1/2';

/**
 * 관리자 목록 표 (`design-guide-kasl.md` 4절).
 *
 * - 표 제목(`caption`)과 열 제목(`th scope="col"`), 행 머리글(`th scope="row"`)을 갖춘 실제 표다.
 * - 정렬: 열 제목이 버튼이다. 누르면 오름차순 → 내림차순으로 바뀌고 `aria-sort`와 `aria-live` 알림으로 알린다.
 *   방향은 색이 아니라 화살표 모양으로 보인다. 초점은 버튼에 남는다. 넓은 화면의 정렬 버튼은 40px 높이(위아래 바깥 여백
 *   -4px라 머리 줄 높이는 그대로), 왼쪽 12px·오른쪽 6px 안쪽 여백(화살표 아이콘 안의 빈 자리를 덜어 좌우가 같아 보인다),
 *   같은 만큼의 음수 바깥 여백으로 머리 글자가 아래 칸 글자와 줄이 맞는다. 마우스 바탕은 반투명 겹침(`kasl-overlay-fill`)이라
 *   회색 머리 줄 위에서 한 단 진하다.
 * - 선택: 행마다 "<이름> 선택" 체크박스. 고른 행은 체크가 주 표시이고 바탕은 보조다. 고른 수를 글자로 보이고,
 *   행 전체를 눌러 고르게 하지 않는다. 하나만 고르는 표(`selection.mode: 'single'`)는 체크박스 대신 라디오 버튼이다.
 * - 처리 줄: 일괄 동작(`bulkActions`)이 있으면 표 바로 위에 붙은 줄에 고른 수와 버튼을, 고른 행이 없으면 안내를 보인다. 고른 수는
 *   이 줄에만 보이고(표 제목에는 적지 않는다), 고를 때마다 알림으로 한 번 읽힌다. 고른 행의 체크박스 다음 Tab 자리에
 *   처리 버튼으로 가는 버튼이 초점을 받을 때만 보인다: 표의 나머지 행을 거슬러 올라가지 않아도 된다. 줄을 화면에 고정하지
 *   않는다(확대한 화면에서 내용을 가린다).
 * - 지금 연 항목(`currentRowId`): `aria-current="true"`, 굵은 글자 + 옅은 바탕.
 * - 행 동작: "<이름> 관리" 메뉴 버튼 (APG Menu Button).
 * - 표 아래 쪽 영역: 넓으면 한 줄 세 칸(건수 · 쪽 번호 · 표시 개수), 표 폭이 좁으면(컨테이너 쿼리) 같은 차례로 쌓는다.
 *   보이는 차례와 초점 차례가 같다. 쪽 번호는 7칸까지(1 … 4 5 6 … 14)라 휴대폰 폭에서도 넘치지 않는다.
 * - 쪽 이동: 쪽을 바꿔도 초점을 옮기지 않고 알림만 한다.
 * - 표시 개수: 버튼 묶음(20/50/100, `aria-pressed`). 누를 때만 바뀌고(고르기만으로 목록이 바뀌지 않는다, KWCAG 7.2.1)
 *   알림으로 알린다. 초점은 누른 버튼에 남는다.
 * - 넓은 화면에서 표가 카드보다 넓으면 카드 안에서 가로로 스크롤한다. 스크롤 상자는 키보드로 닿도록 초점을 받고 표 제목을 이름으로 갖는다.
 * - 좁은 화면(768px 미만)에서는 행이 카드로 바뀌고 칸마다 열 제목이 앞에 붙는다. 가로 스크롤이 생기지 않는다.
 *
 * 정렬·쪽 나눔·선택의 상태는 화면이 쥔다(서버에서 정렬하고 나누기 때문이다).
 */
export function DataTable<Row>({
  caption,
  captionHidden = false,
  captionRef,
  summary,
  columns,
  rows,
  getRowId,
  getRowName,
  sort,
  onSortChange,
  selection,
  rowActions,
  pagination,
  empty,
  currentRowId,
  bulkActions,
  bulkText,
  busy = false,
}: DataTableProps<Row>) {
  const t = useKaslAdminT();
  // 쪽을 바꾼 뒤 새 결과가 오면 알릴 쪽 번호. 기다리는 중(`busy`)에는 미룬다
  const pendingPage = useRef<number | null>(null);
  useEffect(() => {
    if (busy || pendingPage.current === null) return;
    announce(t('kasl.table.pageChanged', { page: pendingPage.current }));
    pendingPage.current = null;
  });
  const sizeLabelId = useId();
  const captionId = useId();
  const scrollLabelId = useId();
  const scrollRef = useRef<HTMLDivElement>(null);
  const scrollable = useHorizontalOverflow(scrollRef);
  const single = selection?.mode === 'single';
  const radioName = useId();
  const selectAllRef = useRef<HTMLInputElement>(null);
  const bulkBarRef = useRef<HTMLFieldSetElement>(null);
  const rowIds = rows.map(getRowId);
  const selectedHere =
    selection === undefined ? [] : rowIds.filter((id) => selection.selected.has(id));
  const allSelected = rowIds.length > 0 && selectedHere.length === rowIds.length;
  const someSelected = selectedHere.length > 0 && !allSelected;
  const showSizes =
    pagination?.pageSize !== undefined &&
    pagination.onPageSizeChange !== undefined &&
    (pagination.totalItems === undefined || pagination.totalItems > PAGE_SIZE_OPTIONS[0]);
  const columnCount = columns.length + (selection ? 1 : 0) + (rowActions ? 1 : 0);

  useEffect(() => {
    if (selectAllRef.current !== null) selectAllRef.current.indeterminate = someSelected;
  }, [someSelected]);

  const changeSort = (column: DataTableColumn<Row>) => {
    const direction: SortDirection =
      sort?.column === column.id && sort.direction === 'ascending' ? 'descending' : 'ascending';
    onSortChange?.({ column: column.id, direction });
    announce(
      t(direction === 'ascending' ? 'kasl.table.sortedAscending' : 'kasl.table.sortedDescending', {
        column: column.header,
      }),
    );
  };

  // 고를 행이 없으면 처리 줄도 없다
  const bulkBar = selection !== undefined && bulkActions !== undefined && rows.length > 0;
  const bulk: DataTableBulkText = bulkText ?? {
    label: t('kasl.table.bulk.label'),
    hint: t('kasl.table.bulk.hint'),
    selected: (count) => t('kasl.table.bulk.selected', { count }),
  };

  /** 고른 행을 바꾸고, 처리 줄이 있으면 바뀐 수를 알린다. 처리한 뒤 화면이 선택을 비울 때는 알리지 않는다(결과 알림이 있다) */
  const changeSelection = (next: ReadonlySet<string>) => {
    selection?.onChange(next);
    if (bulkBar) announce(next.size === 0 ? bulk.hint : bulk.selected(next.size));
  };

  /** 처리 줄의 첫 버튼으로 간다. 할 수 있는 처리가 없어 버튼이 없으면 줄로 간다 */
  const jumpToBulkBar = () => {
    const bar = bulkBarRef.current;
    if (bar === null) return;
    focusByCode(bar.querySelector<HTMLElement>('button, a[href]') ?? bar);
  };

  const toggleAll = () => {
    if (selection === undefined) return;
    const next = new Set(selection.selected);
    for (const id of rowIds) {
      if (allSelected) next.delete(id);
      else next.add(id);
    }
    changeSelection(next);
  };

  const toggleRow = (id: string) => {
    if (selection === undefined) return;
    const next = new Set(selection.selected);
    if (next.has(id)) next.delete(id);
    else next.add(id);
    changeSelection(next);
  };

  const selectedCount = selection?.selected.size ?? 0;
  const range =
    pagination?.totalItems !== undefined && pagination.pageSize !== undefined
      ? {
          total: pagination.totalItems,
          from: Math.min((pagination.page - 1) * pagination.pageSize + 1, pagination.totalItems),
          to: Math.min(pagination.page * pagination.pageSize, pagination.totalItems),
        }
      : undefined;

  return (
    <div className="flex flex-col gap-3">
      {/* 처리 줄은 표에 붙인다(좁은 화면에서는 행이 카드라 줄도 따로 선 상자다) */}
      <div className="flex flex-col gap-3 md:gap-0">
        {bulkBar && (
          // 새 결과를 기다리는 동안은 이전 결과의 행에 일괄 동작하지 않게 막는다. `disabled`로 막으면 방금 누른 버튼이 초점을
          // 잃으므로, 묶음에 `aria-disabled`를 두고 안의 버튼에 닿기 전에 누름을 거둔다
          <fieldset
            ref={bulkBarRef}
            aria-label={bulk.label}
            aria-disabled={busy ? true : undefined}
            tabIndex={-1}
            className={`border-line-strong md:border-line rounded-card border md:rounded-b-none md:border-b-0 ${selectedCount > 0 ? 'bg-selected' : 'bg-surface'}`}
            data-kasl-bulk-bar=""
            onClickCapture={busy ? cancelEvent : undefined}
            onSubmitCapture={busy ? cancelEvent : undefined}
          >
            {/* fieldset은 최소 높이 안에서 내용을 가운데 두지 못해 안쪽 상자가 배치한다 */}
            <div className="flex min-h-14 flex-wrap items-center gap-x-4 gap-y-2 px-4 py-2">
              {selectedCount === 0 ? (
                <p className="text-text-muted">{bulk.hint}</p>
              ) : (
                <>
                  <p className="font-semibold">{bulk.selected(selectedCount)}</p>
                  <div className={`flex flex-wrap items-center gap-2 ${busy ? 'opacity-60' : ''}`}>
                    {bulkActions}
                  </div>
                </>
              )}
            </div>
          </fieldset>
        )}
        {/* 넓은 화면의 가로 스크롤 상자. relative: 안의 화면 낭독기 전용 글(sr-only)이 상자 밖으로 나가 페이지를 넓히지 않게 */}
        {/* 넘칠 때만 초점을 받는다(넘치지 않으면 쓸모없는 Tab 자리가 된다). 스크롤 상자는 키보드로 닿아야 한다 (WCAG 2.1.1) */}
        <div
          ref={scrollRef}
          // eslint-disable-next-line jsx-a11y/no-noninteractive-tabindex
          tabIndex={scrollable ? 0 : undefined}
          role={scrollable ? 'region' : undefined}
          aria-labelledby={scrollable ? `${captionId} ${scrollLabelId}` : undefined}
          className={`md:border-line md:rounded-card md:shadow-card bg-surface relative md:overflow-x-auto md:border ${bulkBar ? 'md:rounded-t-none' : ''}`.trim()}
        >
          {/* 표를 감싼 구역의 제목이 표 제목과 같아도 화면 낭독기에서 두 구역의 이름이 겹치지 않게 한다 */}
          {scrollable && (
            <span id={scrollLabelId} hidden>
              {t('kasl.table.scrollArea')}
            </span>
          )}
          <table
            role="table"
            aria-busy={busy ? true : undefined}
            className="md:kasl-table-hover text-control w-full border-collapse max-md:block md:min-w-xl"
          >
            {/* eslint-disable-next-line jsx-a11y/no-noninteractive-element-interactions -- 코드로 초점을 받은 제목의 Tab 순서를 맞춘다 */}
            <caption
              ref={captionRef}
              onKeyDown={captionRef === undefined ? undefined : tabFromTable}
              id={captionId}
              className={
                captionHidden
                  ? 'sr-only'
                  : 'text-text pb-2 text-start text-lg font-bold max-md:block md:px-4 md:pt-3'
              }
            >
              {caption}
              {busy && (
                <span
                  className="text-text-muted ms-3 text-base font-normal"
                  data-kasl-table-busy=""
                >
                  {t('kasl.state.loading')}
                </span>
              )}
              {summary !== undefined && (
                <span className="text-text-muted block text-base font-normal">{summary}</span>
              )}
              {/* 처리 줄이 있으면 고른 수는 그 줄에만 보인다 */}
              {selection !== undefined && selection.showCount !== false && !single && !bulkBar && (
                <span className="text-text-muted block text-base font-normal">
                  {t('kasl.table.selectedCount', { count: selectedCount })}
                </span>
              )}
            </caption>
            <thead role="rowgroup" className="max-md:block">
              <tr
                role="row"
                className="max-md:flex max-md:flex-wrap max-md:items-center max-md:gap-2"
              >
                {single && (
                  <th role="columnheader" scope="col" className={`${HEAD} w-12 max-md:sr-only`}>
                    {t('kasl.table.selectColumn')}
                  </th>
                )}
                {selection !== undefined && !single && (
                  <th
                    role="columnheader"
                    scope="col"
                    className={`${HEAD} w-12 max-md:border-0 max-md:px-0`}
                  >
                    <label className="flex min-h-6 items-center gap-2">
                      <input
                        ref={selectAllRef}
                        type="checkbox"
                        className={checkClass}
                        checked={allSelected}
                        disabled={rowIds.length === 0}
                        aria-disabled={busy ? true : undefined}
                        aria-label={t('kasl.table.selectAll')}
                        onChange={() => {
                          if (!busy) toggleAll();
                        }}
                      />
                      <span aria-hidden="true" className="font-normal md:hidden">
                        {t('kasl.table.selectAll')}
                      </span>
                    </label>
                  </th>
                )}
                {columns.map((column) => {
                  const direction = sort?.column === column.id ? sort.direction : undefined;
                  if (column.sortable !== true) {
                    return (
                      <th
                        key={column.id}
                        role="columnheader"
                        scope="col"
                        className={`${HEAD} ${ALIGN[column.align ?? 'start']} max-md:sr-only`}
                      >
                        {column.header}
                      </th>
                    );
                  }
                  return (
                    <th
                      key={column.id}
                      role="columnheader"
                      scope="col"
                      aria-sort={direction ?? 'none'}
                      className={`${HEAD} ${ALIGN[column.align ?? 'start']} max-md:border-0 max-md:px-0`}
                    >
                      <button
                        type="button"
                        className="rounded-control hover:kasl-overlay-fill hover:text-text max-md:border-line-input -my-1 -ms-3 -me-1.5 inline-flex min-h-10 cursor-pointer items-center gap-1 ps-3 pe-1.5 font-semibold max-md:my-0 max-md:ms-0 max-md:me-0 max-md:min-h-8 max-md:border max-md:ps-2 max-md:pe-2"
                        onClick={() => {
                          changeSort(column);
                        }}
                      >
                        {column.header}
                        {direction === 'ascending' && <ChevronUpIcon />}
                        {direction === 'descending' && <ChevronDownIcon />}
                        {direction === undefined && (
                          <SortIcon className="text-text-muted size-5 shrink-0" />
                        )}
                      </button>
                    </th>
                  );
                })}
                {rowActions !== undefined && (
                  <th role="columnheader" scope="col" className={`${HEAD} w-16 max-md:sr-only`}>
                    {t('kasl.table.actionsColumn')}
                  </th>
                )}
              </tr>
            </thead>
            <tbody role="rowgroup" className={`max-md:block ${busy ? 'opacity-60' : ''}`}>
              {rows.length === 0 && (
                <tr role="row" className="max-md:block">
                  <td
                    role="cell"
                    colSpan={columnCount}
                    className="text-text-muted px-3 py-8 text-center max-md:block"
                  >
                    {empty ?? t('kasl.table.empty')}
                  </td>
                </tr>
              )}
              {rows.map((row) => {
                const id = getRowId(row);
                const name = getRowName(row);
                const selected = selection?.selected.has(id) === true;
                const current = currentRowId === id;
                const actions = rowActions?.(row) ?? [];
                return (
                  <tr
                    key={id}
                    role="row"
                    data-selected={selected ? '' : undefined}
                    aria-current={current ? 'true' : undefined}
                    className="border-line max-md:hover:not-data-selected:not-aria-[current=true]:bg-surface-raised data-selected:bg-selected aria-[current=true]:bg-selected max-md:rounded-card border-b aria-[current=true]:font-bold max-md:mb-3 max-md:block max-md:border max-md:p-3 md:last:border-b-0"
                  >
                    {selection !== undefined && (
                      <td role="cell" className={`${CELL} relative`}>
                        <input
                          type={single ? 'radio' : 'checkbox'}
                          name={single ? radioName : undefined}
                          className={checkClass}
                          checked={selected}
                          aria-disabled={busy ? true : undefined}
                          aria-label={t('kasl.table.selectRow', { name })}
                          onChange={() => {
                            if (busy) return;
                            if (single) changeSelection(new Set([id]));
                            else toggleRow(id);
                          }}
                        />
                        {bulkBar && selected && (
                          <button type="button" className={BULK_JUMP} onClick={jumpToBulkBar}>
                            {t('kasl.table.bulk.jump')}
                          </button>
                        )}
                        <span aria-hidden="true" className="text-text-muted md:hidden">
                          {t('kasl.table.selectColumn')}
                        </span>
                      </td>
                    )}
                    {columns.map((column) => {
                      const content = (
                        <>
                          <span
                            aria-hidden="true"
                            className="text-text-muted shrink-0 font-normal md:hidden"
                          >
                            {column.header}
                          </span>
                          {column.cell(row)}
                        </>
                      );
                      return column.rowHeader === true ? (
                        <th
                          key={column.id}
                          role="rowheader"
                          scope="row"
                          className={`${CELL} ${ALIGN[column.align ?? 'start']} ${column.nowrap === true ? 'md:whitespace-nowrap' : ''} font-medium`}
                        >
                          {content}
                        </th>
                      ) : (
                        <td
                          key={column.id}
                          role="cell"
                          className={`${CELL} ${ALIGN[column.align ?? 'start']} ${column.nowrap === true ? 'md:whitespace-nowrap' : ''}`}
                        >
                          {content}
                        </td>
                      );
                    })}
                    {rowActions !== undefined && (
                      <td role="cell" className={CELL}>
                        {actions.length > 0 && (
                          <MenuButton
                            aria-label={t('kasl.table.rowActions', { name })}
                            items={actions}
                            align="end"
                            className="inline-block"
                            buttonClassName="rounded-control text-text-muted hover:text-text aria-expanded:text-text hover:kasl-overlay-fill aria-expanded:kasl-overlay-fill inline-flex size-9 cursor-pointer items-center justify-center border border-transparent"
                            menuClassName={ROW_ACTIONS_MENU}
                            itemClassName={ROW_ACTIONS_ITEM}
                          >
                            <MoreIcon />
                          </MenuButton>
                        )}
                      </td>
                    )}
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </div>
      {pagination !== undefined && (pagination.pageCount > 1 || showSizes) && (
        <div className="@container">
          <div className="flex flex-wrap items-center gap-x-4 gap-y-3">
            <p className="text-text-muted me-auto text-sm whitespace-nowrap @2xl:me-0 @2xl:flex-1">
              {range !== undefined && range.total > 0 ? t('kasl.table.range', range) : null}
            </p>
            <Pagination
              page={pagination.page}
              pageCount={pagination.pageCount}
              onPageChange={(page) => {
                pagination.onPageChange(page);
                pendingPage.current = page;
              }}
              {...PAGINATION_ARROWS}
              // 쪽 번호의 모양은 공개 화면의 쪽 이동과 한 원천이다
              classNames={{
                ...PAGINATION_CLASS_NAMES,
                nav: 'flex w-full justify-center @2xl:w-auto',
              }}
            />
            {showSizes && (
              <div
                role="group"
                aria-labelledby={sizeLabelId}
                className="ms-auto flex items-center justify-end gap-2 @2xl:ms-0 @2xl:flex-1"
              >
                <span id={sizeLabelId} className="text-text-muted text-sm whitespace-nowrap">
                  {t('kasl.table.pageSize')}
                </span>
                <span className="border-line rounded-control flex border p-0.5">
                  {PAGE_SIZE_OPTIONS.map((size) => (
                    <button
                      key={size}
                      type="button"
                      aria-pressed={size === pagination.pageSize}
                      className={SIZE_BUTTON}
                      onClick={() => {
                        if (size === pagination.pageSize) return;
                        pagination.onPageSizeChange?.(size);
                        announce(t('kasl.table.pageSizeChanged', { size }));
                      }}
                    >
                      {t('kasl.table.pageSizeOption', { size })}
                    </button>
                  ))}
                </span>
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
