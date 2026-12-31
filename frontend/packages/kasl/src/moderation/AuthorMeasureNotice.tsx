import type { ReactNode } from 'react';
import { formatDate, formatDateTime } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { ToneIcon } from '../ui/Alert.tsx';
import { useLegalBlockText } from './legal-block.ts';
import { useReportT } from './messages/index.ts';
import type { ReportClassNames } from './parts.tsx';

/** 조치의 상태 (백엔드 `MeasureState`) */
export type MeasureState = 'TEMPORARY_BLOCK' | 'BLOCK' | 'REMOVED' | 'RELEASED';

/** 조치에 대한 의견 제출의 상태 (백엔드 `ObjectionStatus`) */
export type ObjectionStatus = 'AVAILABLE' | 'RECEIVED' | 'ANSWERED';

/**
 * 게시자 본인에게 표시할 조치 하나. 백엔드 `ReportLookup.authorMeasures`가 돌려주는 `AuthorMeasure`를 기능의 응답에 그대로 싣는다.
 * 신고한 사람, 사유, 신고 내용은 항목이 없다
 */
export interface AuthorMeasure {
  state: MeasureState;
  startedAt?: string | null | undefined;
  /** 임시조치가 끝나는 시각. 임시조치 중일 때만 있다 */
  until?: string | null | undefined;
  endedAt?: string | null | undefined;
  /** 참이면 숨김 처리되었거나 삭제되었다는 사실만 표시한다 */
  factOnly: boolean;
  objection?: ObjectionStatus | null | undefined;
  /** 법적 요청의 근거 이름 */
  legalBasis?: string | null | undefined;
}

export interface AuthorMeasureNoticeProps {
  measure: AuthorMeasure;
  classNames?: ReportClassNames;
  /** 안내 아래에 둘 것(문의처 링크 등) */
  children?: ReactNode;
}

/**
 * 게시자 본인에게 표시하는 조치 안내: 무엇을 했고 언제까지인지를 글자로 적는다. "내 글"의 상세나 조치 내역에 둔다.
 * 사실만 알리는 조치(`factOnly`)이면 기한과 근거가 응답에 있어도 적지 않는다.
 */
export function AuthorMeasureNotice({
  measure,
  classNames = {},
  children,
}: AuthorMeasureNoticeProps) {
  const text = useMeasureText(measure);
  return (
    <div className={classNames.notice} data-kasl-author-measure={measure.state}>
      <ToneIcon tone="info" />
      <div>
        <p>{text}</p>
        {children}
      </div>
    </div>
  );
}

function useMeasureText(measure: AuthorMeasure): string {
  const t = useReportT();
  const locale = useLocale();
  const legal = useLegalBlockText(measure.factOnly ? null : measure.legalBasis);
  const { state, startedAt, until, endedAt } = measure;
  if (state === 'REMOVED') {
    return endedAt == null
      ? t('kasl.report.measure.removed')
      : t('kasl.report.measure.removedOn', { on: formatDate(endedAt, locale) });
  }
  if (state === 'RELEASED') {
    return endedAt == null
      ? t('kasl.report.measure.released')
      : t('kasl.report.measure.releasedOn', { on: formatDate(endedAt, locale) });
  }
  if (legal !== null) return legal;
  if (state === 'TEMPORARY_BLOCK' && until != null && !measure.factOnly) {
    return t('kasl.report.measure.temporary', { until: formatDateTime(until, locale) });
  }
  return startedAt == null
    ? t('kasl.report.measure.hidden')
    : t('kasl.report.measure.hiddenOn', { on: formatDate(startedAt, locale) });
}
