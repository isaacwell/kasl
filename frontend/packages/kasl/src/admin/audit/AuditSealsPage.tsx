import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { useEffect, useId, useRef } from 'react';
import { apiKey } from '../../api/query.ts';
import type {
  AuditSealCheckStatus,
  AuditSealItem,
  AuditSealVerification,
} from '../../api/types.ts';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { Button } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { useManageAction } from '../manage/actions.ts';
import { Notice, useNotify } from '../Notice.tsx';
import { EmptyState, ErrorState, PageHeader, type ParentPage, WhenSettled } from '../parts.tsx';
import { StatusBadge, type Tone } from '../StatusBadge.tsx';
import {
  AUDIT_LOGS_PATH,
  AUDIT_SEALS_URL,
  AUDIT_SEALS_VERIFY_ALL_URL,
  mismatchedSeals,
  useAuditApi,
} from './audit-api.ts';
import { HelpParagraph } from '../../ui/form.tsx';
import { useLawBasis } from '../legal-basis.ts';

/** 봉인 검증 결과의 배지: 봉인 화면과 감사 로그 목록이 같은 모양을 쓴다 */
export const SEAL_RESULT = {
  OK: { tone: 'success', label: 'kasl.audit.seals.result.ok' },
  MISMATCH: { tone: 'danger', label: 'kasl.audit.seals.result.mismatch' },
  PURGED: { tone: 'neutral', label: 'kasl.audit.seals.result.purged' },
  NOT_FOUND: { tone: 'warning', label: 'kasl.audit.seals.result.notFound' },
} as const satisfies Record<AuditSealVerification['result'], { tone: Tone; label: string }>;

/** 전체 검증이 도는 동안 진행을 다시 묻는 간격 */
const POLL_MS = 1000;

/** ISO 8601 기간(`P3Y`)에서 햇수를 읽는다. 다른 모양이면 null */
function years(retention: string): number | null {
  const match = /^P(\d+)Y$/.exec(retention);
  return match === null ? null : Number(match[1]);
}

/**
 * 감사 로그 봉인 (`/audit-logs/seals`). 매일 묶어 둔 봉인의 목록과, 봉인마다 감사 로그에 남은 마지막 검증의 결과와 날짜를 보인다.
 *
 * - [전체 봉인 검증]은 서버가 뒤에서 실행한다. 화면은 진행(검증한 수/전체)을 조회해 보이고, 화면을 떠나도 검증은 계속된다.
 *   이미 돌고 있으면(매일 검증 포함) 버튼을 쓸 수 없고 그 이유를 버튼 옆에 적는다.
 * - 행마다의 [검증]은 그 봉인 하나를 바로 검증한다. 결과는 서버 기록을 다시 읽어 보인다.
 * - 결과는 색만이 아니라 글자로 보이고 날짜를 함께 적는다. 결과가 다른 봉인이 있으면 위험 알림이 나온다.
 */
export function AuditSealsPage() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = useAuditApi();
  const queryClient = useQueryClient();
  const notify = useNotify();
  const seals = useQuery({
    queryKey: apiKey(AUDIT_SEALS_URL),
    queryFn: ({ signal }) => api.seals(signal),
  });
  const status = useQuery({
    queryKey: apiKey(AUDIT_SEALS_VERIFY_ALL_URL),
    queryFn: ({ signal }) => api.verifyAllStatus(signal),
    refetchInterval: (query) => (query.state.data?.running === true ? POLL_MS : false),
  });
  const running = status.data?.running === true;
  const refreshStatus = () =>
    queryClient.invalidateQueries({ queryKey: apiKey(AUDIT_SEALS_VERIFY_ALL_URL) });
  const { busy, run } = useManageAction({ onConflict: refreshStatus });
  const verifyAllHelpId = useId();
  const busyReasonId = useId();

  // 진행 중이던 검증이 끝나면 목록(마지막 검증)을 다시 읽고 알린다
  const wasRunning = useRef(false);
  useEffect(() => {
    if (wasRunning.current && !running) {
      void queryClient.invalidateQueries({ queryKey: apiKey(AUDIT_SEALS_URL) });
      notify(t('kasl.audit.seals.verifyAll.done'));
    }
    wasRunning.current = running;
  }, [running, queryClient, notify, t]);

  const verify = (seal: AuditSealItem) => {
    run(async () => {
      const { result } = await api.verifySeal(seal.seq);
      await queryClient.invalidateQueries({ queryKey: apiKey(AUDIT_SEALS_URL) });
      return t('kasl.audit.seals.verified', {
        seq: seal.seq,
        result: t(SEAL_RESULT[result].label),
      });
    });
  };

  const verifyAll = () => {
    run(async () => {
      const started = await api.startVerifyAll();
      queryClient.setQueryData<AuditSealCheckStatus>(apiKey(AUDIT_SEALS_VERIFY_ALL_URL), started);
      return t('kasl.audit.seals.verifyAll.started', { total: started.total ?? 0 });
    });
  };

  // 전체 검증의 진행 상태가 늦게 와 검증 중이면 진행 표시가 표 위에 붙어 행의 [검증]을 민다: 첫 응답이 모두 온 뒤 한 번에
  // 보인다
  const settled = useFirstLoadsSettled(!seals.isPending);

  if (seals.isPending) return <WhenSettled settled={false} />;
  const back: ParentPage = { to: AUDIT_LOGS_PATH, label: t('kasl.audit.title') };
  if (seals.isError) {
    return (
      <>
        <PageHeader title={t('kasl.audit.seals.title')} parent={back} />
        <ErrorState onRetry={() => void seals.refetch()} />
      </>
    );
  }
  const retention = years(seals.data.retention);
  const mismatched = mismatchedSeals(seals.data.items);
  const blocked = busy || running;
  const progress = status.data;
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={t('kasl.audit.seals.title')}
        description={
          retention === null
            ? t('kasl.audit.seals.description')
            : `${t('kasl.audit.seals.description')} ${t('kasl.audit.seals.retention', { years: retention })}`
        }
        parent={back}
      />
      {/* 마지막 검증 결과가 "기록이 바뀜"이면 할 일을 바로 알린다 (고시 제8조 ③).
          다른 관리자 화면의 실패 안내처럼 그때만 `role="alert"`를 그린다. 빈 알림 자리를 늘 두면
          이상이 없는 화면에도 알림이 있는 것으로 보인다 */}
      {mismatched.length > 0 && (
        <div role="alert" className="mb-6" data-kasl-audit-seal-mismatch="">
          <Notice tone="danger" title={t('kasl.audit.seals.mismatch.title')}>
            {/* 알림 상자는 글을 문단(<p>) 안에 그리므로 목록 대신 줄마다 블록 span을 쓴다 */}
            <HelpParagraph
              subject={t('kasl.audit.seals.mismatch.title.short')}
              basis={lawBasis(
                'safetyStandard',
                t('kasl.audit.seals.mismatch.body.basis.article'),
                t('kasl.audit.seals.mismatch.body.basis.summary'),
              )}
            >
              {t('kasl.audit.seals.mismatch.body', {
                seqs: mismatched.map((seal) => seal.seq).join(', '),
              })}
            </HelpParagraph>
            {mismatched.map((seal) => (
              <span key={seal.seq} className="mt-1 block">
                {t('kasl.audit.seals.mismatch.checkedAt', {
                  seq: seal.seq,
                  at: seal.lastCheckedAt ? formatDateTime(seal.lastCheckedAt, locale) : '',
                })}
              </span>
            ))}
          </Notice>
        </div>
      )}
      {seals.data.items.length > 0 && (
        <div className="bg-surface-raised rounded-card mb-6 flex flex-col gap-3 p-4">
          <div className="flex flex-wrap items-center gap-3">
            <p id={verifyAllHelpId} className="text-text-muted me-auto max-w-prose text-sm">
              {t('kasl.audit.seals.verifyAll.help')}
            </p>
            <Button
              variant="primary"
              aria-describedby={running ? `${verifyAllHelpId} ${busyReasonId}` : verifyAllHelpId}
              aria-disabled={blocked ? true : undefined}
              onClick={() => {
                if (!blocked) verifyAll();
              }}
            >
              {t('kasl.audit.seals.verifyAll')}
            </Button>
          </div>
          {running && (
            <div className="flex flex-col gap-2" data-kasl-seal-check-progress="">
              <p id={busyReasonId} className="text-sm">
                {t('kasl.audit.seals.verifyAll.busy')}
              </p>
              {progress !== undefined && progress.done !== null && progress.total !== null ? (
                <p className="flex flex-wrap items-center gap-3">
                  <progress
                    value={progress.done}
                    max={Math.max(progress.total, 1)}
                    className="kasl-progress"
                    aria-label={t('kasl.audit.seals.verifyAll.progressLabel')}
                  />
                  <span className="tabular-nums">
                    {t('kasl.audit.seals.verifyAll.progress', {
                      done: progress.done,
                      total: progress.total,
                    })}
                  </span>
                </p>
              ) : (
                <p>{t('kasl.audit.seals.verifyAll.running')}</p>
              )}
            </div>
          )}
        </div>
      )}
      {seals.data.items.length === 0 ? (
        <EmptyState
          title={t('kasl.audit.seals.empty')}
          description={t('kasl.audit.seals.empty.body')}
        />
      ) : (
        <DataTable
          caption={t('kasl.audit.seals.caption')}
          summary={t('kasl.audit.seals.summary')}
          columns={[
            {
              id: 'seq',
              header: t('kasl.audit.seals.column.seq'),
              rowHeader: true,
              align: 'center',
              nowrap: true,
              cell: (seal) => t('kasl.audit.seals.name', { seq: seal.seq }),
            },
            {
              id: 'range',
              header: t('kasl.audit.seals.column.range'),
              cell: (seal) =>
                t('kasl.audit.seals.range', {
                  from: seal.fromId,
                  to: seal.toId,
                  count: seal.rowCount,
                }),
            },
            {
              id: 'sealedAt',
              header: t('kasl.audit.seals.column.sealedAt'),
              align: 'center',
              nowrap: true,
              cell: (seal) => formatDateTime(seal.sealedAt, locale),
            },
            {
              id: 'purgedAt',
              header: t('kasl.audit.seals.column.purgedAt'),
              align: 'center',
              nowrap: true,
              cell: (seal) =>
                seal.purgedAt === null
                  ? t('kasl.audit.none')
                  : formatDateTime(seal.purgedAt, locale),
            },
            {
              id: 'result',
              header: t('kasl.audit.seals.column.result'),
              align: 'center',
              nowrap: true,
              cell: (seal) => <SealResultCell seal={seal} />,
            },
            {
              id: 'verify',
              header: t('kasl.audit.seals.column.verify'),
              align: 'center',
              cell: (seal) => (
                <Button
                  size="sm"
                  aria-label={t('kasl.audit.seals.verifyOf', { seq: seal.seq })}
                  aria-disabled={busy ? true : undefined}
                  onClick={() => {
                    if (!busy) verify(seal);
                  }}
                >
                  {t('kasl.audit.seals.verify')}
                </Button>
              ),
            },
          ]}
          rows={seals.data.items}
          getRowId={(seal) => String(seal.seq)}
          getRowName={(seal) => t('kasl.audit.seals.name', { seq: seal.seq })}
        />
      )}
      <p role="status" className="sr-only">
        {busy ? t('kasl.content.working') : ''}
      </p>
    </WhenSettled>
  );
}

/** 마지막 검증의 결과(글자 배지)와 날짜. 검증한 적이 없으면 "아직 검증하지 않음" */
function SealResultCell({ seal }: { seal: AuditSealItem }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const result = seal.lastResult;
  if (result === null) {
    return <span className="text-text-muted text-sm">{t('kasl.audit.seals.result.notYet')}</span>;
  }
  return (
    <span className="inline-flex flex-col items-center gap-1" data-kasl-seal-result={result}>
      <StatusBadge tone={SEAL_RESULT[result].tone}>{t(SEAL_RESULT[result].label)}</StatusBadge>
      {seal.lastCheckedAt !== null && (
        <span className="text-text-muted text-xs">
          {t('kasl.audit.seals.checkedAt', { at: formatDateTime(seal.lastCheckedAt, locale) })}
        </span>
      )}
    </span>
  );
}
