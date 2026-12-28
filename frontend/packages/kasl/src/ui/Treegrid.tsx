import {
  type TreegridProps as HeadlessTreegridProps,
  Treegrid as HeadlessTreegrid,
} from '../headless/Treegrid.tsx';
import { expandChevronClass } from './chevron.ts';
import { ChevronRightIcon } from './icons.tsx';

/** 이름(`label`·`labelledBy`) 둘 중 하나를 고르는 합 타입을 그대로 두고 키를 뺀다 */
type OmitEach<T, K extends PropertyKey> = T extends unknown ? Omit<T, K> : never;

export type TreegridProps = OmitEach<HeadlessTreegridProps, 'classNames' | 'renderCell'> & {
  /** 바깥 상자에 더할 클래스 (여백, 폭) */
  className?: string;
};

/*
 * 모양 (토큰만 쓴다):
 * - 틀은 다른 표와 같다: 둥근 카드 테두리(`line`)의 흰 판(넘침을 잘라 머리 행 바탕이 모서리 밖으로 나오지 않는다),
 *   머리 행은 한 단 올린 바탕에 옅은 작은 굵은 글자(시작 쪽 정렬), 행 사이는 옅은 선(`line`).
 * - 행은 CSS grid의 subgrid로 그려 칸이 열 제목에 맞게 줄을 선다. 칸과 행은 40px 이상이다(2.5.8).
 * - 행 초점(Tab으로 들어옴, 위·아래 화살표): 행 바탕 + 위아래 2px 초점 색(좌우 선 없음).
 *   Windows 대비 테마에서는 행 둘레 2px 선이다.
 * - 칸 초점·포인터를 올린 칸: 칸 안쪽 2px 둥근 선 하나(행 표시 없음). 행·칸 표시는 `kasl-grid-marks`가 그린다.
 *   마우스는 초점을 옮기지 않는다. 누른 칸은 초점 칸이 되고 마우스로 눌렀어도 칸 표시가 보인다. 마우스가 초점 칸·행이 아닌
 *   다른 칸 위에 있는 동안만 초점 표시(칸·행)를 숨긴다. 행 hover 바탕은 없다(표시는 늘 하나).
 * - 첫 열은 단계만큼 들여 쓰고, 부모 행에는 펼침 화살표(오른쪽 → 아래)를 둔다(색이 아니라 방향으로 보인다, KWCAG 5.4.1).
 * - 좁은 화면에서는 트리 그리드 안에서만 가로로 스크롤한다(1.4.10의 2차원 배치 예외).
 */
const SCROLLER = 'max-w-full overflow-x-auto p-1';
const ROOT =
  'group/treegrid kasl-grid-marks border-line rounded-card bg-surface grid min-w-max overflow-hidden border';
const HEADER_ROW = 'bg-surface-raised col-span-full grid grid-cols-subgrid';
const HEADER =
  'text-text-muted px-3 py-2.5 text-start text-sm font-semibold whitespace-nowrap last:pe-4';
const ROW =
  'border-line text-text col-span-full grid min-h-10 cursor-default grid-cols-subgrid border-t';
const CELL = 'flex min-h-10 items-center gap-1 px-3 py-2 last:pe-4';

/**
 * 트리 그리드 (APG Treegrid). 동작은 headless `Treegrid`, 모양은 토큰이다.
 * 답글이 달린 글 목록이나 하위 조직이 있는 부서 표처럼 행이 단계로 묶인 표에 쓴다.
 */
export function Treegrid({ className = '', ...props }: TreegridProps) {
  return (
    <HeadlessTreegrid
      {...props}
      renderCell={(content, state) =>
        state.column === 0 ? (
          <span
            className="inline-flex items-center gap-1"
            style={{ paddingInlineStart: `${String((state.level - 1) * 1.5)}rem` }}
          >
            <span aria-hidden="true" className="inline-flex size-5 shrink-0">
              {state.parent && (
                <ChevronRightIcon className={`size-5 ${expandChevronClass(state.expanded)}`} />
              )}
            </span>
            {content}
          </span>
        ) : (
          content
        )
      }
      classNames={{
        scroller: `${SCROLLER} ${className}`.trim(),
        root: ROOT,
        headerRow: HEADER_ROW,
        columnHeader: HEADER,
        row: ROW,
        cell: CELL,
      }}
    />
  );
}
