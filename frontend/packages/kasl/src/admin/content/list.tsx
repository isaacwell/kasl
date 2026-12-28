import { useInsideSearchPanel } from '../SearchPanel.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { type SyntheticEvent, useCallback } from 'react';
import { useSearchParams } from 'react-router';
import type { InstantString } from '../../api/types.ts';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { AdminForm, TextField } from '../AdminForm.tsx';
import { Button } from '../Button.tsx';
import { FilterBar, FilterBarControls } from '../FilterBar.tsx';
import { usePagingParams } from '../paging.ts';
import { useFilterDraft } from '../filter-draft.ts';
import { type KnownStatus, Status } from '../StatusBadge.tsx';
import type { PublishStatus } from './types.ts';

const KNOWN_STATUS = {
  DRAFT: 'draft',
  SCHEDULED: 'scheduled',
  PUBLISHED: 'published',
  HIDDEN: 'hidden',
} as const satisfies Record<PublishStatus, KnownStatus>;

/** 서버의 공개 상태를 상태 표시(`Status`)의 이름으로 바꾼다 */
export function toKnownStatus(status: PublishStatus): KnownStatus {
  return KNOWN_STATUS[status];
}

export interface ListQuery {
  /** 쪽 (1부터) */
  page: number;
  size?: number;
  /** 검색어. 빈 글이면 붙이지 않는다 */
  q?: string;
}

/**
 * 목록 API의 주소를 만든다 (`page`, `size`, `q`). 쿼리 키와 호출이 같은 주소를 쓰게 한곳에서 만든다:
 * `useQuery({ queryKey: apiKey(url), queryFn: () => client.get(url) })`.
 *
 * @param extra 그 밖의 쿼리(종류 필터 등). 빈 값은 붙이지 않는다
 */
export function listUrl(
  base: string,
  { page, size = 20, q = '' }: ListQuery,
  extra: Readonly<Record<string, string | undefined>> = {},
): string {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (q !== '') params.set('q', q);
  for (const [name, value] of Object.entries(extra)) {
    if (value !== undefined && value !== '') params.set(name, value);
  }
  return `${base}?${params.toString()}`;
}

export interface ListParams {
  /** 주소의 검색어 (`?q=`) */
  q: string;
  /** 주소의 쪽 (`?page=`, 1부터) */
  page: number;
  /** 주소의 한 쪽 행 수 (`?size=`, 20/50/100, 기본 20). `listUrl`의 `size`와 `paginationOf`에 넘긴다 */
  size: number;
  /** 검색어를 바꾼다. 앞뒤 공백을 떼고 1쪽으로 돌아간다 */
  setQuery: (q: string) => void;
  /** 쪽을 바꾼다. 검색어는 그대로 둔다 */
  setPage: (page: number) => void;
  /** 행 수를 바꾸고 1쪽으로 돌아간다 */
  setSize: (size: number) => void;
}

/**
 * 목록 화면의 검색어와 쪽, 행 수를 주소 쿼리(`?q=…&page=…&size=…`)에 둔다.
 * 주소에 있으므로 뒤로 가기와 새로 고침, 편집 화면에서 돌아오기에 같은 목록이 보인다.
 * `q`·`page`·`size` 밖의 쿼리(필터)는 건드리지 않는다.
 */
export function useListParams(): ListParams {
  const [params, setParams] = useSearchParams();
  const q = params.get('q') ?? '';
  const { page, size, setPage, setSize } = usePagingParams();

  const setQuery = useCallback(
    (next: string) => {
      setParams((current) => {
        const updated = new URLSearchParams(current);
        const trimmed = next.trim();
        if (trimmed === '') updated.delete('q');
        else updated.set('q', trimmed);
        updated.delete('page');
        return updated;
      });
    },
    [setParams],
  );
  return { q, page, size, setQuery, setPage, setSize };
}

export interface ListSearchFormProps {
  /** 검색 칸의 레이블 (예: "제목 검색") */
  label: string;
  /** 지금 적용된 검색어(주소의 값) */
  q: string;
  /** [검색]을 눌렀을 때. `useListParams().setQuery`를 넘긴다 */
  onSearch: (q: string) => void;
  /** 검색 버튼의 글. 기본 "검색" */
  actionLabel?: string;
}

/**
 * 목록의 검색 폼 (`role="search"`). 입력하는 동안에는 목록을 바꾸지 않고 [검색]을 눌러야 적용한다 (KWCAG 7.2.1).
 * 제목과 테두리가 있는 검색 조건 영역으로 그린다. 다른 필터가 함께 있으면 둘을 `SearchPanel`로 묶는다.
 * 뒤로 가기 등으로 주소의 검색어가 바뀌면 칸의 글도 따라간다.
 */
export function ListSearchForm({ label, q, onSearch, actionLabel }: ListSearchFormProps) {
  const t = useKaslAdminT();
  const { draft: text, setDraft: setText, willApply } = useFilterDraft(q, q);
  // 다른 필터와 함께 `SearchPanel`에 묶이면 아래 여백은 그 상자가 둔다
  const insidePanel = useInsideSearchPanel();
  return (
    <AdminForm
      role="search"
      className={insidePanel ? '' : 'mb-4'}
      onSubmit={(event: SyntheticEvent) => {
        event.preventDefault();
        willApply(text.trim());
        onSearch(text);
      }}
    >
      <FilterBar>
        <TextField label={label} type="search" autoComplete="off" value={text} onChange={setText} />
        <FilterBarControls>
          <Button type="submit">{actionLabel ?? t('kasl.content.list.search')}</Button>
        </FilterBarControls>
      </FilterBar>
    </AdminForm>
  );
}

export interface PublishStatusCellProps {
  status: PublishStatus;
  /** 예약 시각. 예약 상태일 때 글자로 함께 보인다 */
  scheduledAt?: InstantString | null | undefined;
}

/** 목록 표의 공개 상태 칸: 상태 표시 + (예약이면) 예약 시각. */
export function PublishStatusCell({ status, scheduledAt }: PublishStatusCellProps) {
  const t = useKaslAdminT();
  const locale = useLocale();
  return (
    <span className="flex flex-wrap items-center gap-2">
      <Status status={toKnownStatus(status)} />
      {status === 'SCHEDULED' && scheduledAt !== null && scheduledAt !== undefined && (
        <span className="text-text-muted">
          {t('kasl.content.publish.scheduledAt', { at: formatDateTime(scheduledAt, locale) })}
        </span>
      )}
    </span>
  );
}
