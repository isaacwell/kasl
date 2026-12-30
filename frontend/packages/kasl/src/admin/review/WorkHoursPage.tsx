import { useShowFailure } from '../Failure.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import { useFieldErrors } from '../privacy/field-errors.ts';
import { AdminDialog, ConfirmDialog, useCloseGuard } from '../AdminDialog.tsx';
import { isConflict } from '../../api/errors.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type {
  WorkDayView,
  WorkHoursExemption,
  WorkHoursPage as WorkHoursData,
  WorkHoursVersion,
} from '../../api/types.ts';
import { focusByCode, useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { AdminForm, SelectField, TextAreaField } from '../AdminForm.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { Button, LinkButton } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { Notice } from '../Notice.tsx';
import { ErrorState, LoadingState, PageHeader, type ParentPage } from '../parts.tsx';
import {
  ACCESS_REVIEW_PATH,
  ACCESS_SUMMARY_URL,
  HOLIDAYS_PATH,
  HOLIDAYS_URL,
  WORK_HOURS_NEW_PATH,
  WORK_HOURS_URL,
  useReviewApi,
  workHoursNewPath,
} from './review-api.ts';
import { WEEK_DAYS, type WeekDay, describeWorkDays } from './work-hours.ts';
import { HelpParagraph } from '../../ui/form.tsx';
import { useLawBasis } from '../legal-basis.ts';

/** 기준 하나를 한 줄로 요약한다: "월~금 09:00~18:00, 토·일 쉼, 휴일 쉼" 또는 "판정하지 않음(사유: …)" */
export function useWorkHoursSummary(): (rule: {
  enabled: boolean;
  reason: string | null;
  holidaysOff: boolean;
  days: readonly WorkDayView[];
}) => string {
  const t = useKaslAdminT();
  return (rule) => {
    if (!rule.enabled) return t('kasl.workHours.history.disabled', { reason: rule.reason ?? '' });
    const separator = t('kasl.workHours.summary.separator');
    const days = describeWorkDays(
      rule.days,
      (day) => t(`kasl.workHours.dayShort.${day}`),
      (names, time) =>
        time === null
          ? t('kasl.workHours.summary.off', { days: names })
          : t('kasl.workHours.summary.time', { days: names, start: time.start, end: time.end }),
      separator,
    );
    return rule.holidaysOff ? `${days}${separator}${t('kasl.workHours.summary.holidays')}` : days;
  };
}

/**
 * 근무 시간 외 판정의 기준 (`/reviews/access/work-hours`, 최고관리자 전용).
 *
 * - 근무 시간은 요일마다 시작·끝(하루에 시간대 하나)과 쉬는 요일, 휴일을 근무 시간 외로 볼지다.
 * - 바꾸면 지금 기준을 고치지 않고 적용 시작일과 함께 새 기준을 더한다. 지난 기록은 그때의 기준으로 판정한다.
 *   이미 적용된 기준은 삭제할 수 없고(409), 앞으로 적용될 기준만 삭제한다.
 * - 새 기준은 다른 화면(`WorkHoursNewPage`)에서 더한다. 이력의 행에서 열면 그 행의 값으로 채운다.
 * - 모든 계정의 판정 끄기(24시간 운영하는 곳 등)도 새 기준이고 사유가 꼭 있다. 계정별 제외(교대 근무자 등)도 사유가 꼭 있다.
 * - 바꾸는 것은 모두 재인증이 필요하고 감사 로그에 남는다.
 * - 근무 시간 외 판정이 법이 정한 위반 기준이 아니라 점검 후보를 고르는 방법이라는 것과 그 근거를 화면에서 안내한다.
 */
export function WorkHoursPage() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const query = useReviewApi();
  const workHours = useQuery({
    queryKey: apiKey(WORK_HOURS_URL),
    queryFn: ({ signal }) => query.workHours(signal),
  });

  const back: ParentPage = { to: ACCESS_REVIEW_PATH, label: t('kasl.review.access.title') };
  const header = (
    <PageHeader
      title={t('kasl.workHours.title')}
      description={t('kasl.workHours.description')}
      parent={back}
    />
  );
  if (workHours.isPending) return <LoadingState />;
  if (isLoadFailed(workHours)) {
    return (
      <>
        {header}
        <ErrorState onRetry={() => void workHours.refetch()} />
      </>
    );
  }
  return (
    <>
      {header}
      <section aria-labelledby="kasl-work-hours-basis" className="mb-8 flex flex-col gap-2">
        <h2 id="kasl-work-hours-basis" className="text-xl font-bold">
          {t('kasl.workHours.basis.title')}
        </h2>
        <p>{t('kasl.workHours.basis.body')}</p>
        <HelpParagraph
          className="text-text-muted"
          subject={t('kasl.workHours.basis.title')}
          moreHelp={t('kasl.workHours.basis.law.more')}
          basis={lawBasis(
            'safetyStandard',
            t('kasl.workHours.basis.law.basis.article'),
            t('kasl.workHours.basis.law.basis.summary'),
          )}
        >
          {t('kasl.workHours.basis.law')}
        </HelpParagraph>
        <p className="text-text-muted">{t('kasl.workHours.basis.noRoster')}</p>
      </section>
      <CurrentSection data={workHours.data} />
      <HistorySection data={workHours.data} />
      <ExemptionsSection data={workHours.data} />
    </>
  );
}

/** 근무 시간을 바꾼 뒤 이 화면, 휴일 관리, 접속기록 점검의 요약을 다시 받는다 */
export function useWorkHoursRefresh() {
  const queryClient = useQueryClient();
  return () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: [WORK_HOURS_URL] }),
      queryClient.invalidateQueries({ queryKey: [HOLIDAYS_URL] }),
      queryClient.invalidateQueries({ queryKey: [ACCESS_SUMMARY_URL] }),
    ]);
}

function CurrentSection({ data }: { data: WorkHoursData }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const current = data.current;
  return (
    <section aria-labelledby="kasl-work-hours-current" className="mb-8 flex flex-col gap-3">
      <h2 id="kasl-work-hours-current" className="text-xl font-bold">
        {t('kasl.workHours.current.title')}
      </h2>
      <p>
        {current.source === 'CONFIG'
          ? t('kasl.workHours.current.initial')
          : t('kasl.workHours.current.since', {
              at: formatDateTime(current.effectiveFrom, locale),
            })}
      </p>
      {!current.enabled && (
        <Notice tone="warning">
          {t('kasl.workHours.current.disabled', { reason: current.reason ?? '' })}{' '}
          {t('kasl.workHours.otherChecks')}
        </Notice>
      )}
      {current.enabled && (
        <>
          <DataTable<WeekDay>
            caption={t('kasl.workHours.current.caption')}
            columns={[
              {
                id: 'day',
                header: t('kasl.workHours.column.day'),
                rowHeader: true,
                nowrap: true,
                cell: (day) => t(`kasl.workHours.dayLong.${day}`),
              },
              {
                id: 'time',
                header: t('kasl.workHours.column.time'),
                cell: (day) => {
                  const found = current.days.find((each) => each.day === day);
                  return found === undefined
                    ? t('kasl.workHours.dayOff')
                    : t('kasl.workHours.time', { start: found.start, end: found.end });
                },
              },
            ]}
            rows={WEEK_DAYS}
            getRowId={(day) => day}
            getRowName={(day) => t(`kasl.workHours.dayLong.${day}`)}
          />
          <p>
            {t(current.holidaysOff ? 'kasl.workHours.holidays.on' : 'kasl.workHours.holidays.off')}{' '}
            <LinkButton to={HOLIDAYS_PATH}>{t('kasl.holidays.link')}</LinkButton>
          </p>
        </>
      )}
    </section>
  );
}

function HistorySection({ data }: { data: WorkHoursData }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useReviewApi();
  const showFailure = useShowFailure();
  const refresh = useWorkHoursRefresh();
  const summary = useWorkHoursSummary();
  const navigate = useNavigate();
  const historyStatus = useActionStatus();
  /** 삭제를 확인하는 기준 */
  const [removing, setRemoving] = useState<WorkHoursVersion | null>(null);
  const [deleting, setDeleting] = useState(false);
  const focusAfterRender = useFocusAfterRender();
  const headingRef = useRef<HTMLHeadingElement>(null);
  const from = (row: WorkHoursVersion) =>
    row.source === 'CONFIG'
      ? t('kasl.workHours.history.from.initial')
      : formatDateTime(row.effectiveFrom, locale);
  const status = (row: WorkHoursVersion) =>
    row.current
      ? t('kasl.workHours.history.status.current')
      : row.removable
        ? t('kasl.workHours.history.status.scheduled')
        : t('kasl.workHours.history.status.past');

  const remove = () => {
    if (removing === null || deleting) return;
    const row = removing;
    setDeleting(true);
    historyStatus.reset();
    api
      .removeWorkHours(row.id)
      .then(
        async () => {
          await refresh();
          setRemoving(null);
          // 목록 안 동작의 결과는 표 위 상태 줄이 알린다. 누른 행이 사라져 초점은 구역 제목으로 옮긴다
          historyStatus.succeed((time) =>
            t('kasl.workHours.history.removed', { at: from(row), time }),
          );
          focusAfterRender(headingRef);
        },
        async (error: unknown) => {
          // 그 사이 적용돼 삭제할 수 없다(409). 서버가 알려 준 이유를 대화상자 안에 보인다
          if (isConflict(error) && error.detail !== undefined) {
            await refresh();
            showFailure(error.detail);
            return;
          }
          showFailure(error);
        },
      )
      .finally(() => {
        setDeleting(false);
      });
  };

  return (
    <section aria-labelledby="kasl-work-hours-history" className="mb-8">
      <div className="mb-2 flex flex-wrap items-center justify-between gap-3">
        <h2
          id="kasl-work-hours-history"
          ref={headingRef}
          tabIndex={-1}
          className="text-xl font-bold"
        >
          {t('kasl.workHours.history.title')}
        </h2>
        <LinkButton to={WORK_HOURS_NEW_PATH}>{t('kasl.workHours.form.open')}</LinkButton>
      </div>
      <p className="text-text-muted mb-3">{t('kasl.workHours.history.help')}</p>
      <ActionStatus state={historyStatus.state} className="mb-3" />
      <DataTable<WorkHoursVersion>
        caption={t('kasl.workHours.history.caption')}
        columns={[
          {
            id: 'from',
            header: t('kasl.workHours.history.from'),
            rowHeader: true,
            nowrap: true,
            cell: from,
          },
          { id: 'rule', header: t('kasl.workHours.history.rule'), cell: summary },
          {
            id: 'status',
            header: t('kasl.workHours.history.status'),
            nowrap: true,
            cell: status,
          },
          {
            id: 'source',
            header: t('kasl.workHours.history.source'),
            cell: (row) =>
              row.source === 'CONFIG'
                ? t('kasl.workHours.history.source.CONFIG')
                : t('kasl.workHours.history.source.ADMIN', {
                    name: row.createdByName ?? '',
                    at: formatDateTime(row.createdAt, locale),
                  }),
          },
        ]}
        rows={data.versions}
        getRowId={(row) => String(row.id)}
        getRowName={from}
        rowActions={(row) => [
          {
            id: 'copy',
            label: t('kasl.workHours.history.copy'),
            onSelect: () => {
              void navigate(workHoursNewPath(row.id));
            },
          },
          ...(row.removable
            ? [
                {
                  id: 'remove',
                  label: t('kasl.workHours.history.remove'),
                  onSelect: () => {
                    setRemoving(row);
                  },
                },
              ]
            : []),
        ]}
      />
      <ConfirmDialog
        open={removing !== null}
        title={t('kasl.workHours.history.remove.title')}
        description={t('kasl.workHours.history.remove.body', {
          at: removing === null ? '' : from(removing),
        })}
        confirmLabel={t('kasl.workHours.history.remove.title')}
        danger
        busy={deleting}
        onConfirm={remove}
        onCancel={() => {
          setRemoving(null);
        }}
      >
        <p role="status">{deleting ? t('kasl.content.working') : ''}</p>
      </ConfirmDialog>
    </section>
  );
}

function ExemptionsSection({ data }: { data: WorkHoursData }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useReviewApi();
  const showFailure = useShowFailure();
  const refresh = useWorkHoursRefresh();
  const [adding, setAdding] = useState(false);
  const exemptionStatus = useActionStatus();

  const end = (row: WorkHoursExemption) => {
    exemptionStatus.start(t('kasl.content.working'));
    api.endWorkHoursExemption(row.id).then(
      async () => {
        await refresh();
        exemptionStatus.succeed((time) =>
          t('kasl.workHours.exemptions.ended', { name: row.adminName, time }),
        );
      },
      async (error: unknown) => {
        exemptionStatus.reset();
        if (isConflict(error) && error.detail !== undefined) {
          await refresh();
          showFailure(error.detail);
          return;
        }
        showFailure(error);
      },
    );
  };

  return (
    <section aria-labelledby="kasl-work-hours-exemptions">
      <div className="mb-2 flex flex-wrap items-center justify-between gap-3">
        <h2 id="kasl-work-hours-exemptions" className="text-xl font-bold">
          {t('kasl.workHours.exemptions.title')}
        </h2>
        {data.candidates.length > 0 && (
          <Button
            onClick={() => {
              exemptionStatus.reset();
              setAdding(true);
            }}
          >
            {t('kasl.workHours.exemptions.open')}
          </Button>
        )}
      </div>
      <p className="text-text-muted mb-3">{t('kasl.workHours.exemptions.help')}</p>
      {data.candidates.length === 0 && (
        <p className="mb-4">{t('kasl.workHours.exemptions.account.none')}</p>
      )}
      {adding && (
        <ExemptDialog
          candidates={data.candidates}
          onAdded={async (added) => {
            setAdding(false);
            await refresh();
            exemptionStatus.succeed((time) =>
              t('kasl.workHours.exemptions.added', { name: added.adminName, time }),
            );
          }}
          onClose={() => {
            setAdding(false);
          }}
        />
      )}
      <ActionStatus state={exemptionStatus.state} className="mb-4" />
      {data.exemptions.length === 0 ? (
        <p>{t('kasl.workHours.exemptions.empty')}</p>
      ) : (
        <DataTable<WorkHoursExemption>
          caption={t('kasl.workHours.exemptions.caption')}
          columns={[
            {
              id: 'account',
              header: t('kasl.workHours.exemptions.account'),
              rowHeader: true,
              cell: (row) => row.adminName,
            },
            {
              id: 'reason',
              header: t('kasl.workHours.exemptions.reason'),
              cell: (row) => row.reason,
            },
            {
              id: 'started',
              header: t('kasl.workHours.exemptions.startedAt'),
              cell: (row) =>
                t('kasl.workHours.exemptions.by', {
                  at: formatDateTime(row.startedAt, locale),
                  name: row.startedByName,
                }),
            },
            {
              id: 'ended',
              header: t('kasl.workHours.exemptions.endedAt'),
              cell: (row) =>
                row.endedAt === null
                  ? t('kasl.workHours.exemptions.ongoing')
                  : t('kasl.workHours.exemptions.by', {
                      at: formatDateTime(row.endedAt, locale),
                      name: row.endedByName ?? '',
                    }),
            },
          ]}
          rows={data.exemptions}
          getRowId={(row) => String(row.id)}
          getRowName={(row) => row.adminName}
          rowActions={(row) =>
            row.endedAt === null
              ? [
                  {
                    id: 'end',
                    label: t('kasl.workHours.exemptions.end'),
                    onSelect: () => {
                      end(row);
                    },
                  },
                ]
              : []
          }
        />
      )}
    </section>
  );
}

/** 근무 시간 외 판정에서 제외할 계정 추가. 사유가 꼭 있고 저장할 때 재인증한다 */
function ExemptDialog({
  candidates,
  onAdded,
  onClose,
}: {
  candidates: WorkHoursData['candidates'];
  /** 제외했다. 화면이 대화상자를 닫고 목록을 새로 읽은 뒤 알린다 */
  onAdded: (exemption: WorkHoursExemption) => Promise<unknown>;
  onClose: () => void;
}) {
  const t = useKaslAdminT();
  const api = useReviewApi();
  const showFailure = useShowFailure();
  const formId = useId();
  const [adminId, setAdminId] = useState('');
  const [reason, setReason] = useState('');
  const [errors, setErrors] = useFieldErrors<{ adminId?: string; reason?: string }>({
    adminId,
    reason,
  });
  const [busy, setBusy] = useState(false);
  const accountRef = useRef<HTMLElement>(null);
  const reasonRef = useRef<HTMLTextAreaElement>(null);

  const show = (found: { adminId?: string; reason?: string }) => {
    setErrors(found);
    const target = found.adminId !== undefined ? accountRef.current : reasonRef.current;
    if (target !== null) focusByCode(target);
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: { adminId?: string; reason?: string } = {};
    if (adminId === '') found.adminId = t('kasl.workHours.exemptions.account.required');
    if (reason.trim() === '') found.reason = t('kasl.workHours.exemptions.reason.required');
    if (Object.keys(found).length > 0) {
      show(found);
      return;
    }
    setErrors({});
    setBusy(true);
    api
      .exemptFromWorkHours({ adminId: Number(adminId), reason: reason.trim() })
      .then(onAdded, (error: unknown) => {
        const fields = fieldErrorsFromApi<{ adminId: string; reason: string }>(error);
        if (fields?.adminId !== undefined || fields?.reason !== undefined) {
          show(fields);
          return;
        }
        showFailure(error);
      })
      .finally(() => {
        setBusy(false);
      });
  };

  const guard = useCloseGuard(busy, onClose);

  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={t('kasl.workHours.exemptions.open')}
      initialFocus={accountRef}
      footer={
        <>
          <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button
            type="submit"
            form={formId}
            variant="primary"
            aria-disabled={busy ? true : undefined}
          >
            {t('kasl.workHours.exemptions.add')}
          </Button>
        </>
      }
    >
      <AdminForm id={formId} onSubmit={submit}>
        <SelectField
          label={t('kasl.workHours.exemptions.account')}
          required
          value={adminId}
          error={errors.adminId}
          inputRef={accountRef}
          options={[
            { value: '', label: t('kasl.workHours.exemptions.account.choose') },
            ...candidates.map((candidate) => ({
              value: String(candidate.id),
              label: t('kasl.workHours.exemptions.account.option', {
                name: candidate.displayName,
                role: candidate.roleName,
              }),
            })),
          ]}
          onChange={setAdminId}
        />
        <TextAreaField
          label={t('kasl.workHours.exemptions.reason')}
          help={t('kasl.workHours.exemptions.reason.help')}
          required
          maxLength={500}
          rows={2}
          value={reason}
          error={errors.reason}
          inputRef={reasonRef}
          onChange={setReason}
        />
      </AdminForm>
      <p role="status">{busy ? t('kasl.content.working') : ''}</p>
    </AdminDialog>
  );
}
