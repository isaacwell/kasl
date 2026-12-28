import type { DataTablePagination } from '../DataTable.tsx';
import type { Paging } from '../paging.ts';

/**
 * 이미 받은 목록을 화면에서 쪽으로 나눈다(접속기록 점검처럼 한 화면에 표가 여럿이고 목록이 서버의 상한 안인 것).
 * 쪽이 목록 밖으로 나가면(목록이 줄었으면) 마지막 쪽을 보인다. `DataTable`에 그대로 펼쳐 넣는다.
 */
export function pageOf<Row>(
  paging: Paging,
  rows: readonly Row[],
): { rows: readonly Row[]; pagination: DataTablePagination } {
  const pageCount = Math.max(1, Math.ceil(rows.length / paging.size));
  const page = Math.min(paging.page, pageCount);
  const start = (page - 1) * paging.size;
  return {
    rows: rows.slice(start, start + paging.size),
    pagination: {
      page,
      pageCount,
      onPageChange: paging.setPage,
      pageSize: paging.size,
      onPageSizeChange: paging.setSize,
      totalItems: rows.length,
    },
  };
}
