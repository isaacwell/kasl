import { type ReactNode, createContext, useContext, useId } from 'react';
import { useKaslAdminT } from './messages/index.ts';

/**
 * 검색 조건 영역의 상자. 바탕색만으로 아래의 표와 나누지 않는다: 테두리와 제목이 함께 있다 (KWCAG 5.3.3).
 */
const PANEL = 'border-line-strong bg-surface-raised rounded-card border p-4';

const InsidePanel = createContext(false);

/** 바깥의 `SearchPanel`이 이미 상자와 제목을 그렸는지. 그 안의 검색 폼은 자기 상자를 그리지 않는다 */
export function useInsideSearchPanel(): boolean {
  return useContext(InsidePanel);
}

/** `AdminForm role="search"`가 스스로 그리는 상자의 모양. 폼의 자식 사이 28px 가운데 제목 아래만 줄인다 */
// 끝이 필터 줄이면 아래 여백을 줄인다: 비어 있는 설명·오류 줄의 간격이 이미 그만큼 있다
export const SEARCH_FORM_CLASS = `${PANEL} has-[>.filter-bar-cols:last-child]:pb-1`;
export const SEARCH_FORM_TITLE_CLASS = 'text-text -mb-4 font-bold';

export interface SearchPanelProps {
  /** 보이는 제목. 기본 "검색 조건" */
  title?: string;
  children: ReactNode;
  /** 아래 여백 등(`mb-4`) */
  className?: string;
}

/**
 * 목록의 검색 조건을 모은 영역: 제목과 테두리가 있어 아래의 표와 표에서 고른 행의 처리(`DataTable bulkActions`)와 구별된다.
 *
 * 검색 폼이 하나면 쓰지 않는다: `AdminForm role="search"`가 같은 상자를 스스로 그린다. 검색 폼이 둘 이상이거나(필터와 검색어),
 * 폼 없이 적용된 조건만 보일 때 하나로 묶는 데 쓴다.
 *
 * 제목은 `h2`가 아니다: 제목 요소로 두면 바로 뒤의 목록이 "검색 조건" 아래의 내용으로 읽힌다. 영역의 이름으로 읽힌다.
 */
export function SearchPanel({ title, children, className = '' }: SearchPanelProps) {
  const t = useKaslAdminT();
  const titleId = useId();
  return (
    <div
      role="group"
      aria-labelledby={titleId}
      className={`${PANEL} has-[form:last-child>.filter-bar-cols:last-child]:pb-1 ${className}`.trim()}
    >
      <p id={titleId} className="text-text mb-3 font-bold">
        {title ?? t('kasl.filter.title')}
      </p>
      <InsidePanel value={true}>
        <div className="flex flex-col gap-3">{children}</div>
      </InsidePanel>
    </div>
  );
}
