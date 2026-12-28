import { useCallback, useState } from 'react';
import { useSearchParams } from 'react-router';
import type { PageResponse } from '../api/types.ts';
import type { DataTablePagination } from './DataTable.tsx';

/** 관리자 목록의 한 쪽 행 수 선택지. 서버 `PageRequestParams`의 상한(100) 안이다 */
export const PAGE_SIZE_OPTIONS = [20, 50, 100] as const;

/** 행 수를 고르지 않았을 때. 서버 `PageRequestParams.DEFAULT_SIZE`와 같다 */
export const DEFAULT_PAGE_SIZE = 20;

/** 주소의 쪽 번호를 읽는다. 없거나 틀리면 1쪽 */
export function parsePage(value: string | null): number {
  return Math.max(1, Math.floor(Number(value ?? '1')) || 1);
}

/** 주소의 행 수를 읽는다. 선택지(20/50/100)에 없는 값이면 `fallback` */
export function parsePageSize(value: string | null, fallback = DEFAULT_PAGE_SIZE): number {
  const size = Number(value);
  return (PAGE_SIZE_OPTIONS as readonly number[]).includes(size) ? size : fallback;
}

/**
 * 필터를 적용하며 주소 쿼리를 새로 쓸 때 고른 행 수(`?size=`)를 남긴다. 쪽은 1쪽으로 돌아간다.
 * 예: `setParams({ ...(status === '' ? {} : { status }), ...keepSize(params) })`
 */
export function keepSize(params: URLSearchParams): Record<string, string> {
  const size = params.get('size');
  return size === null ? {} : { size };
}

/** 찾기 API의 주소 쿼리: 검색어와 쪽, 행 수 */
export function targetSearchParams(query: string, page: number, size: number): string {
  return new URLSearchParams({ q: query, page: String(page), size: String(size) }).toString();
}

/** 목록의 쪽과 한 쪽의 행 수 */
export interface Paging {
  /** 지금 쪽 (1부터) */
  page: number;
  /** 한 쪽의 행 수 */
  size: number;
  setPage: (page: number) => void;
  /** 행 수를 바꾸고 1쪽으로 돌아간다 */
  setSize: (size: number) => void;
}

/**
 * 쪽(`?page=`)과 행 수(`?size=`)를 주소 쿼리에 둔다(뒤로 가기·새로 고침·상세에서 돌아오기에 같은 목록이 보인다).
 * 기본값은 주소에 적지 않는다. 그 밖의 쿼리(필터)는 건드리지 않는다. 화면에 목록이 하나일 때 쓴다.
 *
 * @param defaultSize 이 목록의 기본 행 수(감사 로그는 50)
 */
export function usePagingParams(defaultSize = DEFAULT_PAGE_SIZE): Paging {
  const [params, setParams] = useSearchParams();
  const page = parsePage(params.get('page'));
  const size = parsePageSize(params.get('size'), defaultSize);
  const setPage = useCallback(
    (next: number) => {
      setParams((current) => {
        const updated = new URLSearchParams(current);
        if (next <= 1) updated.delete('page');
        else updated.set('page', String(next));
        return updated;
      });
    },
    [setParams],
  );
  const setSize = useCallback(
    (next: number) => {
      setParams((current) => {
        const updated = new URLSearchParams(current);
        if (next === defaultSize) updated.delete('size');
        else updated.set('size', String(next));
        updated.delete('page');
        return updated;
      });
    },
    [setParams, defaultSize],
  );
  return { page, size, setPage, setSize };
}

/**
 * 쪽과 행 수를 화면의 상태로 쥔다. 쪽 번호를 주소에 두지 않는 목록(한 화면에 표가 여럿인 구역 등)이 쓴다.
 * 행 수는 쪽 번호와 같은 곳에 둔다.
 */
export function usePagingState(defaultSize = DEFAULT_PAGE_SIZE): Paging {
  const [state, setState] = useState({ page: 1, size: defaultSize });
  const setPage = useCallback((page: number) => {
    setState((current) => ({ ...current, page }));
  }, []);
  const setSize = useCallback((size: number) => {
    setState({ page: 1, size });
  }, []);
  return { ...state, setPage, setSize };
}

/**
 * 목록 응답으로 `DataTable`의 쪽 이동과 행 수 선택을 만든다. 쪽 이동은 쪽이 둘 이상일 때,
 * 행 수 선택은 고를 뜻이 있을 때(전체 행이 가장 작은 선택지보다 많을 때) 그려진다.
 *
 * @param onPageChange 쪽을 바꿀 때 더 할 일이 있으면 준다(고른 행 비우기 등). 기본은 `paging.setPage`
 */
export function paginationOf(
  paging: Paging,
  data: Pick<PageResponse<unknown>, 'page' | 'totalPages' | 'totalItems'>,
  onPageChange: (page: number) => void = paging.setPage,
): DataTablePagination {
  return {
    page: data.page,
    pageCount: data.totalPages,
    onPageChange,
    pageSize: paging.size,
    onPageSizeChange: paging.setSize,
    totalItems: data.totalItems,
  };
}
