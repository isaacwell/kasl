import { type GridProps as HeadlessGridProps, Grid as HeadlessGrid } from '../headless/Grid.tsx';
import { CheckIcon } from './icons.tsx';

/** 이름(`label`·`labelledBy`) 둘 중 하나를 고르는 합 타입을 그대로 두고 키를 뺀다 */
type OmitEach<T, K extends PropertyKey> = T extends unknown ? Omit<T, K> : never;

export type GridProps = OmitEach<HeadlessGridProps, 'classNames' | 'renderCell'> & {
  /** 바깥 상자에 더할 클래스 (여백, 폭) */
  className?: string;
};

/*
 * 모양 (토큰만 쓴다):
 * - 틀은 다른 표와 같다: 둥근 카드 테두리(`line`)의 흰 판, 머리 행은 한 단 올린 바탕에 옅은 작은 굵은 글자(시작 쪽 정렬),
 *   행 사이는 옅은 선. 칸은 하나하나 누르는 자리라 칸 사이 세로 선(`line`)도 남긴다. 칸은 40px 이상이다(2.5.8).
 *   둥근 카드에 맞추려고 칸을 떨어진 테두리(`border-separate`)로 그리고 네 모서리 칸을 둥글린다.
 * - 칸 표시(초점, 포인터를 올린 칸)는 칸 안쪽 2px 둥근 선 하나다(`kasl-grid-marks`). 행 hover 바탕과 칸 hover 바탕은 없다.
 *   마우스는 초점을 옮기지 않는다. 칸을 누르면 그 칸이 초점 칸이 되고 마우스로 눌렀어도 칸 표시가 보인다. 마우스가 초점 칸이
 *   아닌 다른 칸 위에 있는 동안만 초점 표시를 숨긴다(표시는 늘 하나).
 * - 고른 칸은 칸 테두리에서 3px 안쪽의 둥근 채움(대표 색, 흰 판과 3:1)에 체크 표시와 굵은 글자를 더한다 (KWCAG 5.4.1).
 *   이어서 고른 칸끼리도 사이에 틈이 보인다. 초점·활성 선과 겹치면 채움을 4px 안으로 들여 선과 채움 사이에 틈을 둔다.
 *   Windows 대비 테마에서는 채우지 않고 같은 자리의 둥근 상자를 2px Highlight 테두리로 그린다(글자는 CanvasText, 체크 표시와
 *   굵은 글자는 그대로). Highlight 위의 HighlightText는 대비가 팔레트에 달리기 때문이다. 쓸 수 없는 칸은 흐리게 하지 않고 보조 글자 색이며,
 *   뜻은 `aria-disabled`와 칸의 글이 전한다.
 * - 칸 초점 선은 모두 칸 안쪽에 그린다(바깥에 그리면 가로 스크롤 상자에 잘린다).
 * - 좁은 화면에서는 그리드 안에서만 가로로 스크롤한다(1.4.10의 2차원 배치 예외).
 */
const SCROLLER = 'max-w-full overflow-x-auto';
const ROOT =
  'group/grid kasl-grid-marks border-line rounded-card bg-surface border-separate border-spacing-0 border text-start';
/** 네 모서리 칸은 카드의 둥근 모서리를 따른다(머리 행 바탕이 모서리 밖으로 삐져나오지 않게) */
const CORNERS =
  '[thead_tr>&]:first:rounded-ss-card [thead_tr>&]:last:rounded-se-card [tbody>tr:last-child>&]:first:rounded-es-card [tbody>tr:last-child>&]:last:rounded-ee-card';
const HEADER = `${CORNERS} bg-surface-raised text-text-muted border-line border-s first:border-s-0 px-3 py-2.5 text-start text-sm font-semibold whitespace-nowrap last:pe-4`;
const ROW_HEADER = `${CORNERS} bg-surface-raised text-text border-line border-t border-s first:border-s-0 px-3 py-2 text-start font-bold last:pe-4`;
const CELL = `${CORNERS} border-line text-text h-10 cursor-pointer border-t border-s first:border-s-0 px-3 py-2 last:pe-4 aria-disabled:cursor-not-allowed aria-disabled:kasl-text-disabled not-forced-colors:aria-selected:text-on-primary-fill aria-selected:font-bold aria-selected:relative aria-selected:isolate aria-selected:before:absolute aria-selected:before:inset-0.75 aria-selected:before:-z-10 aria-selected:before:rounded-control not-forced-colors:aria-selected:before:bg-primary-fill aria-selected:focus:before:inset-1 aria-selected:data-hover:before:inset-1 forced-colors:aria-selected:before:border-2 forced-colors:aria-selected:before:border-primary`;

/**
 * 그리드 (APG Grid). 동작은 headless `Grid`, 모양은 토큰이다. 칸을 고르거나 실행하는 위젯에 쓴다.
 * **읽기만 하는 데이터 표에는 쓰지 않는다**(표 `Table`을 쓴다).
 */
export function Grid({ className = '', ...props }: GridProps) {
  return (
    <HeadlessGrid
      {...props}
      renderCell={(content, state) => (
        <span className="inline-flex items-center gap-1">
          {state.selected && <CheckIcon className="size-4 shrink-0" />}
          {content}
        </span>
      )}
      classNames={{
        scroller: `${SCROLLER} ${className}`.trim(),
        root: ROOT,
        columnHeader: HEADER,
        rowHeader: ROW_HEADER,
        cell: CELL,
      }}
    />
  );
}
