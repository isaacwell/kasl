import { type ReactNode, type RefObject, useEffect } from 'react';
import { describeAuthError } from '../../admin/auth/errors.ts';
import { type ActionState, ActionStatus } from '../../admin/ActionStatus.tsx';
import { ErrorState, PageHeader } from '../../admin/parts.tsx';
import { StatusBadge, type Tone } from '../../admin/StatusBadge.tsx';
import { isReauthRequired } from '../../api/errors.ts';
import type { ReportStatus } from './api.ts';
import { useReportsAdminT } from './messages/index.ts';

const REPORT_STATUS_TONE: Record<ReportStatus, Tone> = {
  OPEN: 'warning',
  BLOCKED: 'danger',
  REMOVED: 'neutral',
  DISMISSED: 'neutral',
  RESTORED: 'success',
};

/**
 * 신고의 상태. 색만이 아니라 글과 아이콘으로 알린다 (KWCAG 5.4.1). 가린 상태(`BLOCKED`)와 그 해제(`RESTORED`)는 신고 종류에 따라
 * 이름이 다르다: 일반 신고는 관리자가 고른 조치 이름 그대로 "임시조치", 불법촬영물등은 "접속차단"
 */
export function ReportStatusBadge({ status, illegal }: { status: ReportStatus; illegal: boolean }) {
  const t = useReportsAdminT();
  return (
    <StatusBadge tone={REPORT_STATUS_TONE[status]}>
      {status === 'BLOCKED' || status === 'RESTORED'
        ? t(`kasl.reports.status.${status}.${illegal ? 'illegal' : 'temporary'}`)
        : t(`kasl.reports.status.${status}`)}
    </StatusBadge>
  );
}

/** 불러오지 못한 화면. 재인증을 취소한 것이면 그렇게 알리고 [다시 시도]로 재인증 창을 다시 띄운다 */
export function QueryFailed({
  title,
  error,
  onRetry,
}: {
  title: string;
  error: unknown;
  onRetry: () => void;
}) {
  const t = useReportsAdminT();
  return (
    <>
      <PageHeader title={title} />
      <ErrorState
        description={
          isReauthRequired(error) ? t('kasl.manage.reauthNeeded') : describeAuthError(error, t)
        }
        onRetry={onRetry}
      />
    </>
  );
}

/**
 * 상세 화면의 구역. `headingRef`를 주면 처리 뒤 초점을 제목으로 옮길 수 있다(`useHeadingFocus`). 그렇게 옮기는 구역은 결과 글도
 * 초점이 간 제목 바로 아래의 상태 줄(`status`)에 보인다: 본문 맨 위의 알림 영역은 창 밖이라 보이지 않는다
 */
export function Section({
  title,
  headingRef,
  status,
  children,
}: {
  title: string;
  headingRef?: RefObject<HTMLHeadingElement | null>;
  status?: ActionState;
  children: ReactNode;
}) {
  // 처리하면 위에 있던 안내와 폼이 사라져 화면이 짧아진다. 스크롤을 스스로 맞추지 않는 브라우저(Safari)에서는 초점을 받은
  // 제목과 결과가 창 위로 벗어난다: 결과를 보일 때 제목부터 보이게 한다. 초점이 여기 없으면 하던 자리를 잃지 않게 그대로 둔다.
  // 초점은 바깥 화면의 layout effect가 옮기므로(안쪽보다 늦게 돈다) 그 뒤에 도는 effect에서 본다
  useEffect(() => {
    const heading = headingRef?.current ?? null;
    if (status?.kind !== 'done' || heading === null || document.activeElement !== heading) return;
    if (heading.getBoundingClientRect().top < 0) {
      heading.scrollIntoView({ block: 'nearest', inline: 'nearest', behavior: 'instant' });
    }
  }, [status, headingRef]);
  return (
    <section aria-label={title} className="border-line mb-8 flex flex-col gap-3 border-b pb-8">
      <h2 ref={headingRef} className="text-xl font-bold">
        {title}
      </h2>
      {status !== undefined && <ActionStatus state={status} />}
      {children}
    </section>
  );
}

export function Row({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex flex-wrap gap-x-4">
      <dt className="text-text-muted w-40 shrink-0">{label}</dt>
      <dd className="flex min-w-0 flex-wrap items-center gap-2 wrap-anywhere">{children}</dd>
    </div>
  );
}
