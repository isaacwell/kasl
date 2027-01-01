import { type ReactNode, useRef, useState } from 'react';
import type { ApiClient } from '../api/client.ts';
import { useFocusAfterRender } from '../headless/a11y/focus.tsx';
import { formatDate, formatDateTime } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { ToneIcon } from '../ui/Alert.tsx';
import { useLegalBlockText } from './legal-block.ts';
import { useReportT } from './messages/index.ts';
import { ObjectionDialog } from './ObjectionDialog.tsx';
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
  /**
   * 조치가 적용된 글(`ReportTarget`의 종류와 번호). 주면 의견을 제출할 수 있는 조치(`objection`이 `AVAILABLE`)에 의견 제출 버튼을 둔다.
   * 그 글을 등록한 회원으로 로그인한 화면에만 준다
   */
  target?: { type: string; id: number };
  /** 의견을 제출했다. 화면이 조치를 다시 읽는다 */
  onObjectionSubmitted?: () => void;
  client?: ApiClient;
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
  target,
  onObjectionSubmitted,
  client,
  classNames = {},
  children,
}: AuthorMeasureNoticeProps) {
  const t = useReportT();
  const text = useMeasureText(measure);
  const focusAfterRender = useFocusAfterRender();
  const [open, setOpen] = useState(false);
  // 화면이 조치를 다시 읽기 전에도 제출한 것으로 표시한다
  const [submitted, setSubmitted] = useState(false);
  const statusRef = useRef<HTMLParagraphElement>(null);
  const objection =
    submitted && measure.objection === 'AVAILABLE' ? 'RECEIVED' : (measure.objection ?? null);
  return (
    <div className={classNames.notice} data-kasl-author-measure={measure.state}>
      <ToneIcon tone="info" />
      <div>
        <p>{text}</p>
        {(objection === 'RECEIVED' || objection === 'ANSWERED') && (
          <p ref={statusRef} tabIndex={-1} data-kasl-author-objection={objection}>
            {t(
              objection === 'RECEIVED'
                ? 'kasl.report.objection.received'
                : 'kasl.report.objection.answered',
            )}
          </p>
        )}
        {objection === 'AVAILABLE' && target !== undefined && (
          <p className={classNames.actions}>
            <button
              type="button"
              aria-haspopup="dialog"
              className={classNames.secondaryButton}
              onClick={() => {
                setOpen(true);
              }}
            >
              {t('kasl.report.objection.title')}
            </button>
          </p>
        )}
        {children}
      </div>
      {open && target !== undefined && (
        <ObjectionDialog
          targetType={target.type}
          targetId={target.id}
          classNames={classNames}
          client={client}
          onSubmitted={() => {
            setSubmitted(true);
            onObjectionSubmitted?.();
          }}
          onClose={() => {
            setOpen(false);
            // 제출하면 대화상자를 연 버튼이 없어지므로 제출했다는 글로 초점을 옮긴다
            if (submitted) focusAfterRender(() => statusRef.current);
          }}
        />
      )}
    </div>
  );
}

function useMeasureText(measure: AuthorMeasure): string {
  const t = useReportT();
  const locale = useLocale();
  const legal = useLegalBlockText(measure.factOnly ? null : measure.legalBasis);
  const { state } = measure;
  const startedAt = measure.startedAt ?? null;
  const until = measure.until ?? null;
  const endedAt = measure.endedAt ?? null;
  if (state === 'REMOVED') {
    return endedAt === null
      ? t('kasl.report.measure.removed')
      : t('kasl.report.measure.removedOn', { on: formatDate(endedAt, locale) });
  }
  if (state === 'RELEASED') {
    return endedAt === null
      ? t('kasl.report.measure.released')
      : t('kasl.report.measure.releasedOn', { on: formatDate(endedAt, locale) });
  }
  if (legal !== null) return legal;
  if (state === 'TEMPORARY_BLOCK' && until !== null && !measure.factOnly) {
    return t('kasl.report.measure.temporary', { until: formatDateTime(until, locale) });
  }
  return startedAt === null
    ? t('kasl.report.measure.hidden')
    : t('kasl.report.measure.hiddenOn', { on: formatDate(startedAt, locale) });
}
