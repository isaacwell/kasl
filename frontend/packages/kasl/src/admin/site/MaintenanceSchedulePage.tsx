import { useShowFailure } from '../Failure.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { type UseQueryResult, useQuery, useQueryClient } from '@tanstack/react-query';
import { type RefObject, type SyntheticEvent, useLayoutEffect, useRef, useState } from 'react';
import { isApiError } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type { MaintenanceSchedule, MaintenanceScheduleState } from '../../api/types.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { MAINTENANCE_NOTICE_URL, MaintenanceNoticeBanner } from '../../site/MaintenanceNotice.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { ConfirmDialog } from '../AdminDialog.tsx';
import { AdminForm, TextField, useFormGuard } from '../AdminForm.tsx';
import { ADMIN_MAIN_ID } from '../AdminLayout.tsx';
import { Button } from '../Button.tsx';
import { ConflictNotice, useReloadLatest } from '../content/edit.tsx';
import { instantToKst, kstToEpochMs } from '../content/kst.ts';
import { DateTimePair } from '../DateTimeField.tsx';
import { useHeldDraft, useHeldForms } from '../held-forms.ts';
import { useNotify } from '../Notice.tsx';
import { ErrorState, LoadingState, PageHeader } from '../parts.tsx';
import { StatusBadge } from '../StatusBadge.tsx';
import { languageName } from '../translation/TranslationPanel.tsx';
import { MAINTENANCE_SCHEDULE_URL, useSiteApi } from './site-api.ts';

type PeriodField = 'startsAt' | 'startsAtTime' | 'endsAt' | 'endsAtTime';
/** 폼의 칸. 언어별 내용은 서버의 칸 이름(`reasons.en`)과 같게 둔다: 서버가 돌려준 오류가 그 칸에 붙는다 */
type Field = PeriodField | `reasons.${string}`;
type Errors = Partial<Record<Field, string | undefined>>;
const PERIOD_FIELDS: readonly PeriodField[] = ['startsAt', 'startsAtTime', 'endsAt', 'endsAtTime'];
const REASON_MAX = 100;
const REASON_HELP_ID = 'kasl-maintenance-reason-help';
const SAVE_NOTICE_ID = 'kasl-maintenance-save-notice';

interface Values {
  startsAt: string;
  startsAtTime: string;
  endsAt: string;
  endsAtTime: string;
  /** 언어 → 방문자에게 보이는 짧은 내용 */
  reasons: Record<string, string>;
}

function valuesOf(schedule: MaintenanceSchedule | null): Values {
  if (schedule === null) {
    return { startsAt: '', startsAtTime: '', endsAt: '', endsAtTime: '', reasons: {} };
  }
  const starts = instantToKst(schedule.startsAt);
  const ends = instantToKst(schedule.endsAt);
  return {
    startsAt: starts.date,
    startsAtTime: starts.time,
    endsAt: ends.date,
    endsAtTime: ends.time,
    reasons: { ...schedule.reasons },
  };
}

export interface MaintenanceSchedulePageProps {
  /** 사이트의 언어(BCP 47, 첫 번째가 기본 언어). 언어마다 내용 칸이 하나씩 보인다 */
  locales: readonly string[];
}

/**
 * 시스템 점검 예정 안내 (`/maintenance-notice`, 최고관리자 전용).
 *
 * 다가오는 점검 하나의 시작·끝 예정 시각(한국 시간)과 짧은 내용을 적으면, 공개 화면과 관리자 화면의 머리글 아래에
 * 시작 전 일정 시간(서버 설정)부터 끝 예정 시각까지 안내가 보인다. 서버의 점검 모드는 바꾸지 않는다.
 *
 * - 저장 단추 바로 위에 "저장해도 점검 모드로 바뀌지 않는다"는 안내를 늘 보이고(알림 영역이 아니다), 저장했다는 알림에도 운영 담당자에게
 *   일정을 알리라고 적는다.
 * - 내용은 사이트 언어마다 따로 받는다. 적지 않은 언어의 화면에는 일시만 보인다(다른 언어의 글을 대신 보이지 않는다).
 * - 일정은 하나다. 있으면 같은 폼으로 고치고(버전을 함께 보낸다), 지우기는 확인 대화상자를 거친다.
 * - 다른 관리자가 먼저 고쳤거나(409) 일정을 다시 받아도 쓰던 내용은 그대로 둔다(`useHeldForms`). 안내의 [최신 내용 다시 불러오기]를
 *   누를 때만 지금 일정으로 다시 채운다. 손대지 않은 폼은 새 일정을 바로 보인다.
 * - 검사에 걸리면 첫 칸으로 초점을 옮기고 알림 영역으로 읽는다. 지운 뒤에는 누른 단추가 사라지므로 본문으로 초점을 옮긴다.
 */
export function MaintenanceSchedulePage({ locales }: MaintenanceSchedulePageProps) {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const state = useQuery({
    queryKey: apiKey(MAINTENANCE_SCHEDULE_URL),
    queryFn: ({ signal }) => api.maintenanceSchedule(signal),
  });
  const header = (
    <PageHeader
      title={t('kasl.maintenanceSchedule.title')}
      description={t('kasl.maintenanceSchedule.description')}
    />
  );
  if (state.isPending) return <LoadingState />;
  if (isLoadFailed(state)) {
    return (
      <>
        {header}
        <ErrorState onRetry={() => void state.refetch()} />
      </>
    );
  }
  return (
    <>
      {header}
      <ScheduleEditor state={state.data} query={state} locales={locales} />
    </>
  );
}

function ScheduleEditor({
  state,
  query,
  locales,
}: MaintenanceSchedulePageProps & {
  state: MaintenanceScheduleState;
  query: UseQueryResult<MaintenanceScheduleState>;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useSiteApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const reloadLatest = useReloadLatest();
  const { schedule } = state;
  const forms = useHeldForms(state, (each) => each.schedule?.version);
  const form = forms.form('edit');
  const { values, change } = useHeldDraft(form, valuesOf(form.data.schedule));
  // 오류는 그때의 폼에 붙는다: 폼을 새 내용으로 다시 채우면 앞의 오류는 버린다
  const [failed, setFailed] = useState<{ key: string; errors: Errors }>({
    key: form.key,
    errors: {},
  });
  const errors = failed.key === form.key ? failed.errors : {};
  const setErrors = (next: Errors) => {
    setFailed({ key: form.key, errors: next });
  };
  const [busy, setBusy] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const [deleted, setDeleted] = useState(0);
  const saveStatus = useActionStatus();
  const startsAtRef = useRef<HTMLInputElement>(null);
  const startsAtTimeRef = useRef<HTMLInputElement>(null);
  const endsAtRef = useRef<HTMLInputElement>(null);
  const endsAtTimeRef = useRef<HTMLInputElement>(null);
  const reasonRefs = useRef(new Map<string, HTMLInputElement>());
  const fields: readonly Field[] = [
    ...PERIOD_FIELDS,
    ...locales.map((tag) => `reasons.${tag}` as const),
  ];

  useLayoutEffect(() => {
    if (deleted === 0) return;
    const main = document.getElementById(ADMIN_MAIN_ID);
    if (main !== null) focusByCode(main);
  }, [deleted]);

  const set = (field: PeriodField) => (value: string) => {
    change({ [field]: value });
    setErrors({ ...errors, [field]: undefined });
    saveStatus.markDirty();
  };

  const setReason = (tag: string) => (value: string) => {
    change({ reasons: { ...values.reasons, [tag]: value } });
    setErrors({ ...errors, [`reasons.${tag}`]: undefined });
    saveStatus.markDirty();
  };

  const fail = (found: Errors) => {
    setErrors(found);
    const first = fields.find((field) => found[field] !== undefined);
    if (first === undefined) return;
    announce(found[first] ?? '', 'assertive');
    const periodRefs: Partial<Record<Field, RefObject<HTMLInputElement | null>>> = {
      startsAt: startsAtRef,
      startsAtTime: startsAtTimeRef,
      endsAt: endsAtRef,
      endsAtTime: endsAtTimeRef,
    };
    const target =
      periodRefs[first]?.current ?? reasonRefs.current.get(first.slice('reasons.'.length));
    if (target !== undefined) focusByCode(target);
  };

  const refresh = async () => {
    await queryClient.invalidateQueries({ queryKey: [MAINTENANCE_SCHEDULE_URL] });
    await queryClient.invalidateQueries({ queryKey: [MAINTENANCE_NOTICE_URL] });
  };

  const guard = useFormGuard();
  const save = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: Errors = {};
    const point = (date: 'startsAt' | 'endsAt', time: 'startsAtTime' | 'endsAtTime') => {
      if (values[date] === '') found[date] = t('kasl.maintenanceSchedule.error.dateRequired');
      else if (values[time] === '') found[time] = t('kasl.maintenanceSchedule.error.timeRequired');
      else {
        const at = kstToEpochMs(values[date], values[time]);
        if (at === null) found[date] = t('kasl.maintenanceSchedule.error.invalid');
        return at;
      }
      return null;
    };
    const from = point('startsAt', 'startsAtTime');
    const to = point('endsAt', 'endsAtTime');
    if (from !== null && to !== null && to <= from) {
      found.endsAt = t('kasl.maintenanceSchedule.error.order');
    }
    const reasons: Record<string, string> = {};
    for (const tag of locales) {
      const reason = values.reasons[tag]?.trim() ?? '';
      if ((reason.match(/./gsu) ?? []).length > REASON_MAX) {
        found[`reasons.${tag}`] = t('kasl.maintenanceSchedule.error.reasonLength');
      }
      if (reason !== '') reasons[tag] = reason;
    }
    if (Object.keys(found).length > 0 || from === null || to === null) {
      fail(found);
      return;
    }
    setErrors({});
    setBusy(true);
    saveStatus.start();
    api
      .saveMaintenanceSchedule({
        startsAt: new Date(from).toISOString(),
        endsAt: new Date(to).toISOString(),
        reasons,
        version: form.data.schedule?.version ?? null,
      })
      .then(
        async () => {
          form.edit(false);
          guard.saved();
          await refresh();
          // 같은 화면에 머물므로 결과는 저장 버튼 아래 상태 줄만 알린다
          saveStatus.succeed((time) => t('kasl.maintenanceSchedule.saved', { time }));
        },
        async (error: unknown) => {
          if (isApiError(error, 'validation')) {
            const fromServer: Errors = {};
            for (const item of error.fieldErrors) {
              if ((fields as readonly string[]).includes(item.field)) {
                fromServer[item.field as Field] ??= item.message;
              }
            }
            if (Object.keys(fromServer).length > 0) {
              fail(fromServer);
              saveStatus.failAtField();
              return;
            }
          }
          if (isApiError(error, 'conflict')) {
            // 다른 관리자가 먼저 바꿨다: 지금 일정을 다시 불러온 뒤 서버의 이유와 함께 알린다. 쓰던 칸은 그대로 둔다
            const kept =
              (await forms.conflict(() => query.refetch()).catch(() => undefined)) === 'kept';
            saveStatus.fail(error, { reloaded: true, kept });
            void queryClient.invalidateQueries({ queryKey: [MAINTENANCE_NOTICE_URL] });
            return;
          }
          saveStatus.fail(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const remove = () => {
    if (busy) return;
    setBusy(true);
    let gone = false;
    api
      .deleteMaintenanceSchedule()
      .then(
        async () => {
          forms.discard();
          guard.saved();
          await refresh();
          // 지우면 누른 단추가 사라지고 초점이 본문으로 간다(화면 구성이 바뀐다): 알림 영역이 알린다
          saveStatus.reset();
          setConfirming(false);
          notify(t('kasl.maintenanceSchedule.deleted'));
          gone = true;
        },
        async (error: unknown) => {
          if (isApiError(error, 'not-found')) {
            forms.discard();
            await refresh();
            setConfirming(false);
            gone = true;
            return;
          }
          showFailure(error);
        },
      )
      .finally(() => {
        setBusy(false);
        if (gone) setDeleted((count) => count + 1);
      });
  };

  const reasonField = (tag: string, label: string, help: string) => (
    <TextField
      key={tag}
      label={label}
      help={help}
      autoComplete="off"
      maxLength={REASON_MAX}
      value={values.reasons[tag] ?? ''}
      error={errors[`reasons.${tag}`]}
      inputRef={(element: HTMLInputElement | null) => {
        if (element === null) reasonRefs.current.delete(tag);
        else reasonRefs.current.set(tag, element);
      }}
      onChange={setReason(tag)}
    />
  );
  const leadHours = Math.round(state.leadTimeMinutes / 60);
  // 상태는 일정을 불러온 시각으로 가른다(화면을 그리는 동안 시계를 읽지 않는다)
  const now = query.dataUpdatedAt;
  const status =
    schedule === null
      ? null
      : schedule.ended
        ? ('ended' as const)
        : now >= Date.parse(schedule.startsAt) - state.leadTimeMinutes * 60_000
          ? ('shown' as const)
          : ('waiting' as const);

  return (
    <>
      {forms.stale && (
        <div className="mb-6">
          <ConflictNotice
            onReload={() => {
              reloadLatest(query, () => {
                forms.discard();
                saveStatus.reset();
              });
            }}
          />
        </div>
      )}
      <p className="mb-6">{t('kasl.maintenanceSchedule.lead', { hours: leadHours })}</p>
      <section
        aria-labelledby="kasl-maintenance-current"
        className="border-line rounded-card mb-6 border p-4"
      >
        <h2 id="kasl-maintenance-current" className="mb-3 text-lg font-bold">
          {t('kasl.maintenanceSchedule.current.title')}
        </h2>
        {schedule === null || status === null ? (
          <p>{t('kasl.maintenanceSchedule.current.none')}</p>
        ) : (
          <>
            <dl className="mb-4 grid gap-y-1">
              <dt className="mt-2 font-bold first:mt-0">
                {t('kasl.maintenanceSchedule.status.label')}
              </dt>
              <dd>
                <StatusBadge
                  tone={status === 'shown' ? 'warning' : status === 'ended' ? 'neutral' : 'info'}
                >
                  {t(`kasl.maintenanceSchedule.status.${status}`)}
                </StatusBadge>
              </dd>
              <dt className="mt-2 font-bold first:mt-0">
                {t('kasl.maintenanceSchedule.column.period')}
              </dt>
              <dd>
                {t('kasl.maintenanceSchedule.current.period', {
                  from: formatDateTime(schedule.startsAt, locale),
                  to: formatDateTime(schedule.endsAt, locale),
                })}
              </dd>
              <dt className="mt-2 font-bold first:mt-0">
                {t('kasl.maintenanceSchedule.column.reason')}
              </dt>
              {locales.map((tag) => {
                const reason = schedule.reasons[tag];
                return (
                  <dd key={tag} className="break-words">
                    {locales.length > 1 && `${languageName(tag, locale)}: `}
                    {reason === undefined ? (
                      t('kasl.maintenanceSchedule.current.reasonNone')
                    ) : (
                      <span lang={tag}>{reason}</span>
                    )}
                  </dd>
                );
              })}
              <dt className="mt-2 font-bold first:mt-0">
                {t('kasl.maintenanceSchedule.column.updated')}
              </dt>
              <dd>
                {t('kasl.maintenanceSchedule.current.updated', {
                  name: schedule.updatedByName,
                  at: formatDateTime(schedule.updatedAt, locale),
                })}
              </dd>
            </dl>
            {!schedule.ended && (
              <div className="mb-4">
                <h3 className="mb-2 font-bold">{t('kasl.maintenanceSchedule.preview')}</h3>
                <MaintenanceNoticeBanner
                  notice={{
                    startsAt: schedule.startsAt,
                    endsAt: schedule.endsAt,
                    reason: schedule.reasons[locales[0] ?? locale] ?? null,
                  }}
                  className="border-warning bg-warning-surface text-text rounded-card border"
                  landmark={false}
                />
              </div>
            )}
            <Button
              variant="danger"
              onClick={() => {
                setConfirming(true);
              }}
            >
              {t('kasl.maintenanceSchedule.delete')}
            </Button>
          </>
        )}
      </section>
      <section
        aria-labelledby="kasl-maintenance-form"
        className="border-line rounded-card mb-6 border p-4"
      >
        <h2 id="kasl-maintenance-form" className="mb-3 text-lg font-bold">
          {t(
            schedule === null
              ? 'kasl.maintenanceSchedule.form.create'
              : 'kasl.maintenanceSchedule.form.edit',
          )}
        </h2>
        <AdminForm guardLeave={guard} onSubmit={save}>
          {/* 날짜와 시각은 브라우저의 시간대와 관계없이 한국 시간으로 읽는다 */}
          <fieldset className="flex flex-col gap-3">
            <legend className="text-text mb-2 font-bold">
              {t('kasl.maintenanceSchedule.field.period')}
            </legend>
            <DateTimePair
              required
              date={{
                label: t('kasl.maintenanceSchedule.field.startsAt'),
                value: values.startsAt,
                error: errors.startsAt,
                inputRef: startsAtRef,
                onChange: set('startsAt'),
              }}
              time={{
                label: t('kasl.maintenanceSchedule.field.startsAtTime'),
                value: values.startsAtTime,
                error: errors.startsAtTime,
                inputRef: startsAtTimeRef,
                onChange: set('startsAtTime'),
              }}
            />
            <DateTimePair
              required
              date={{
                label: t('kasl.maintenanceSchedule.field.endsAt'),
                value: values.endsAt,
                error: errors.endsAt,
                inputRef: endsAtRef,
                onChange: set('endsAt'),
              }}
              time={{
                label: t('kasl.maintenanceSchedule.field.endsAtTime'),
                value: values.endsAtTime,
                error: errors.endsAtTime,
                inputRef: endsAtTimeRef,
                onChange: set('endsAtTime'),
              }}
            />
          </fieldset>
          {locales.length > 1 ? (
            <fieldset aria-describedby={REASON_HELP_ID} className="flex flex-col gap-3">
              <legend className="text-text mb-2 font-bold">
                {t('kasl.maintenanceSchedule.field.reason')}
              </legend>
              <p id={REASON_HELP_ID} className="text-text-muted">
                {t('kasl.maintenanceSchedule.field.reason.help')}
              </p>
              {locales.map((tag) =>
                reasonField(
                  tag,
                  t('kasl.maintenanceSchedule.field.reasonOf', {
                    language: languageName(tag, locale),
                  }),
                  t('kasl.maintenanceSchedule.field.reason.empty'),
                ),
              )}
            </fieldset>
          ) : (
            locales.map((tag) =>
              reasonField(
                tag,
                t('kasl.maintenanceSchedule.field.reason'),
                t('kasl.maintenanceSchedule.field.reason.help'),
              ),
            )
          )}
          {/* 저장이 점검 모드를 켜는 것으로 오해하지 않게 저장 단추 바로 위에 늘 보인다. 알림 영역이 아니라 읽는 순서대로 읽히고, 저장 단추의 설명으로도 잇는다 */}
          <div
            id={SAVE_NOTICE_ID}
            className="border-info bg-info-surface text-text rounded-card border p-3 break-words"
            data-kasl-maintenance-save-notice=""
          >
            <p>
              <strong>{t('kasl.maintenanceSchedule.saveNotice.strong')}</strong>{' '}
              {t('kasl.maintenanceSchedule.saveNotice.body')}
            </p>
          </div>
          <div>
            <Button
              type="submit"
              variant="primary"
              aria-disabled={busy ? true : undefined}
              aria-describedby={SAVE_NOTICE_ID}
            >
              {t('kasl.maintenanceSchedule.save')}
            </Button>
          </div>
          <ActionStatus state={saveStatus.state} />
        </AdminForm>
      </section>
      <p role="status">{busy && confirming ? t('kasl.content.working') : ''}</p>
      <ConfirmDialog
        open={confirming}
        title={t('kasl.maintenanceSchedule.delete')}
        description={t('kasl.maintenanceSchedule.delete.body')}
        confirmLabel={t('kasl.maintenanceSchedule.delete')}
        danger
        busy={busy}
        onConfirm={remove}
        onCancel={() => {
          if (!busy) setConfirming(false);
        }}
      />
    </>
  );
}
