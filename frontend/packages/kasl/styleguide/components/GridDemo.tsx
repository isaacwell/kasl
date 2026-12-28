import { Grid } from '../../src/ui/index.ts';

const SEAT_COLUMNS = ['1', '2', '3', '4'];
const TAKEN = new Set(['B/2', 'C/3']);

/**
 * 그리드: 여러 칸을 고르는 좌석표(행 제목, 이미 찬 자리는 쓸 수 없음)와 칸마다 링크가 있는 그리드.
 * 읽기만 하는 데이터 표는 그리드가 아니라 표(`Table`)로 그린다.
 */
export function GridDemo() {
  return (
    <div className="flex flex-col gap-4">
      <p id="seat-help">찬 자리는 고를 수 없습니다.</p>
      <Grid
        label="좌석 고르기"
        describedBy="seat-help"
        rowHeader
        selectionMode="multiple"
        defaultValue={['A/2']}
        isCellDisabled={(rowId, columnId) => TAKEN.has(`${rowId}/${columnId}`)}
        columns={[
          { id: 'row', header: '줄' },
          ...SEAT_COLUMNS.map((id) => ({ id, header: `${id}번` })),
        ]}
        rows={['A', 'B', 'C'].map((row) => ({
          id: row,
          cells: [
            `${row}줄`,
            ...SEAT_COLUMNS.map((column) =>
              TAKEN.has(`${row}/${column}`) ? `${row}${column} 찬 자리` : `${row}${column}`,
            ),
          ],
        }))}
      />
      <Grid
        label="회의 자료 다운로드"
        columns={[
          { id: 'month', header: '달' },
          { id: 'agenda', header: '안건' },
          { id: 'minutes', header: '회의록' },
        ]}
        rows={['10월', '11월'].map((month) => ({
          id: month,
          cells: [
            month,
            <a
              key="agenda"
              href={`#${month}-agenda`}
              className="text-link inline-flex min-h-6 items-center underline"
            >
              {month} 안건
            </a>,
            <a
              key="minutes"
              href={`#${month}-minutes`}
              className="text-link inline-flex min-h-6 items-center underline"
            >
              {month} 회의록
            </a>,
          ],
        }))}
      />
    </div>
  );
}
