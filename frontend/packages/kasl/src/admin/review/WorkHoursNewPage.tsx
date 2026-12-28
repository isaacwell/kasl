import { useQuery } from '@tanstack/react-query';
import { type SyntheticEvent, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type {
  WorkDayView,
  WorkHoursPage as WorkHoursData,
  WorkHoursVersion,
} from '../../api/types.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { formatDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import {
  AdminForm,
  CheckboxField,
  RadioGroupField,
  TextAreaField,
  TextField,
  useFormGuard,
} from '../AdminForm.tsx';
import { Button } from '../Button.tsx';
import { useShowFailure } from '../Failure.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useNotify } from '../Notice.tsx';
import { ErrorState, LoadingState, PageHeader } from '../parts.tsx';
import { useFieldErrors } from '../privacy/field-errors.ts';
import { WORK_HOURS_PATH, WORK_HOURS_URL, useReviewApi } from './review-api.ts';
import { WEEK_DAYS, type WeekDay, minuteOf, neighborsOf } from './work-hours.ts';
import { useWorkHoursRefresh, useWorkHoursSummary } from './WorkHoursPage.tsx';

const DATE = /^\d{4}-\d{2}-\d{2}$/;

/** 첫 오류 칸으로 초점을 옮길 때 쓰는 칸의 id */
const FIELD_ID = {
  effectiveOn: 'kasl-work-hours-effective-on',
  reason: 'kasl-work-hours-reason',
  day: (day: WeekDay, part: 'start' | 'end') => `kasl-work-hours-${day.toLowerCase()}-${part}`,
} as const;

interface DayDraft {
  works: boolean;
  start: string;
  end: string;
}

type Draft = Record<WeekDay, DayDraft>;

function draftOf(days: readonly WorkDayView[]): Draft {
  const entries = WEEK_DAYS.map((day): [WeekDay, DayDraft] => {
    const found = days.find((each) => each.day === day);
    return [
      day,
      found === undefined
        ? { works: false, start: '09:00', end: '18:00' }
        : { works: true, start: found.start, end: found.end },
    ];
  });
  return Object.fromEntries(entries) as Draft;
}

/**
 * 근무 시간 외 판정의 새 기준 추가 (`/reviews/access/work-hours/new`, 최고관리자 전용).
 * 지금 기준의 값으로 채운다. 이력의 행에서 오면(`?from=<기준의 번호>`) 그 기준의 값으로 채운다.
 * 저장할 때 재인증하고, 저장하면 근무 시간 화면으로 돌아가 알린다.
 */
export function WorkHoursNewPage() {
  const t = useKaslAdminT();
  const api = useReviewApi();
  const [params] = useSearchParams();
  const from = params.get('from');
  const workHours = useQuery({
    queryKey: apiKey(WORK_HOURS_URL),
    queryFn: ({ signal }) => api.workHours(signal),
  });
  if (workHours.isPending) return <LoadingState />;
  const header = (
    <PageHeader
      title={t('kasl.workHours.form.title')}
      description={t('kasl.workHours.form.help')}
      parent={{ to: WORK_HOURS_PATH, label: t('kasl.workHours.title') }}
    />
  );
  if (isLoadFailed(workHours)) {
    return (
      <>
        {header}
        <ErrorState onRetry={() => void workHours.refetch()} />
      </>
    );
  }
  const data = workHours.data;
  const seed = data.versions.find((row) => String(row.id) === from) ?? data.current;
  return (
    <>
      {header}
      {/* 폼은 처음 값으로만 채운다. 다시 읽은 자료가 입력한 값을 덮어쓰지 않는다 */}
      <NewVersionForm key={from ?? ''} data={data} seed={seed} />
    </>
  );
}

/**
 * 새 기준 입력. `seed`의 값으로 채우고 적용 시작일은 오늘이다.
 * 적용 시작일 아래에 그 날짜 직전의 기준과 뒤에 예정된 기준을 알리고, 직전 기준의 값으로 채울 수 있다.
 * 날짜를 바꿔도 입력값을 저절로 덮어쓰지 않는다.
 */
function NewVersionForm({ data, seed }: { data: WorkHoursData; seed: WorkHoursVersion }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useReviewApi();
  const showFailure = useShowFailure();
  const refresh = useWorkHoursRefresh();
  const navigate = useNavigate();
  const notify = useNotify();
  const guard = useFormGuard();
  const summary = useWorkHoursSummary();
  const [effectiveOn, setEffectiveOn] = useState(data.today);
  const [mode, setMode] = useState<'on' | 'off'>(seed.enabled ? 'on' : 'off');
  const [reason, setReason] = useState(seed.reason ?? '');
  const [holidaysOff, setHolidaysOff] = useState(seed.holidaysOff);
  const [days, setDays] = useState<Draft>(() => draftOf(seed.days));
  const [errors, setErrors] = useFieldErrors<Record<string, string>>({
    effectiveOn,
    reason: `${mode} ${reason}`,
    // 마치는 시각의 오류는 시작 시각에 따라 달라진다
    ...Object.fromEntries(
      WEEK_DAYS.flatMap((day) => {
        const { works, start, end } = days[day];
        return [
          [`${day}.start`, `${String(works)} ${start}`],
          [`${day}.end`, `${String(works)} ${start} ${end}`],
        ];
      }),
    ),
  });
  const [saving, setSaving] = useState(false);

  const neighbors =
    DATE.test(effectiveOn) && effectiveOn >= data.today ? neighborsOf(data, effectiveOn) : null;
  const previous = neighbors?.previous;
  const duplicateMessage = t('kasl.workHours.neighbors.duplicate');

  const fillFrom = (row: WorkHoursVersion) => {
    setMode(row.enabled ? 'on' : 'off');
    setReason(row.reason ?? '');
    setHolidaysOff(row.holidaysOff);
    setDays(draftOf(row.days));
    setErrors({});
  };

  const which = (row: WorkHoursVersion) =>
    row.current
      ? row.source === 'CONFIG'
        ? t('kasl.workHours.neighbors.currentDefault')
        : t('kasl.workHours.neighbors.current')
      : t('kasl.workHours.neighbors.scheduled', { date: formatDate(row.effectiveFrom, locale) });

  const focusFirst = (found: Record<string, string>) => {
    const ids = [
      ['effectiveOn', FIELD_ID.effectiveOn],
      ['reason', FIELD_ID.reason],
      ...WEEK_DAYS.flatMap((day) => [
        [`${day}.start`, FIELD_ID.day(day, 'start')],
        [`${day}.end`, FIELD_ID.day(day, 'end')],
      ]),
    ] as const;
    for (const [key, id] of ids) {
      if (found[key] !== undefined) {
        const target = document.getElementById(id);
        if (target !== null) focusByCode(target);
        return;
      }
    }
  };

  const save = (event: SyntheticEvent) => {
    event.preventDefault();
    if (saving) return;
    const found: Record<string, string> = {};
    if (!DATE.test(effectiveOn)) found['effectiveOn'] = t('kasl.workHours.effectiveOn.required');
    else if (neighbors?.duplicate === true) found['effectiveOn'] = duplicateMessage;
    if (mode === 'off' && reason.trim() === '')
      found['reason'] = t('kasl.workHours.reason.required');
    for (const day of WEEK_DAYS) {
      const draft = days[day];
      if (!draft.works) continue;
      const start = minuteOf(draft.start);
      const end = minuteOf(draft.end, true);
      if (start === null) found[`${day}.start`] = t('kasl.workHours.day.invalid');
      if (end === null) found[`${day}.end`] = t('kasl.workHours.day.invalid');
      if (start !== null && end !== null && start >= end) {
        found[`${day}.end`] = t('kasl.workHours.day.order');
      }
    }
    setErrors(found);
    if (Object.keys(found).length > 0) {
      focusFirst(found);
      return;
    }
    setSaving(true);
    api
      .changeWorkHours({
        effectiveOn,
        enabled: mode === 'on',
        reason: mode === 'off' ? reason.trim() : null,
        holidaysOff,
        days: WEEK_DAYS.filter((day) => days[day].works).map((day) => ({
          day,
          start: days[day].start.trim(),
          end: days[day].end.trim(),
        })),
      })
      .then(
        async () => {
          await refresh();
          guard.saved();
          notify(
            t('kasl.workHours.saved', {
              date: formatDate(`${effectiveOn}T00:00:00+09:00`, locale),
            }),
            { keepOnNavigate: true },
          );
          await navigate(WORK_HOURS_PATH);
        },
        (error: unknown) => {
          setSaving(false);
          const fields = fieldErrorsFromApi<Record<string, string>>(error);
          if (fields !== undefined && Object.keys(fields).length > 0) {
            const mapped: Record<string, string> = {};
            for (const [key, value] of Object.entries(fields)) {
              if (value === undefined) continue;
              const day = /^days\.(\w+)$/.exec(key)?.[1];
              mapped[day === undefined ? key : `${day}.start`] = value;
            }
            setErrors(mapped);
            focusFirst(mapped);
            return;
          }
          showFailure(error);
        },
      );
  };

  const setDay = (day: WeekDay, change: Partial<DayDraft>) => {
    setDays((before) => ({ ...before, [day]: { ...before[day], ...change } }));
  };

  return (
    <AdminForm guardLeave={guard} onSubmit={save}>
      <div className="flex flex-col gap-2">
        <TextField
          id={FIELD_ID.effectiveOn}
          label={t('kasl.workHours.effectiveOn')}
          help={
            <>
              <span className="block">{t('kasl.workHours.effectiveOn.help')}</span>
              {neighbors?.duplicate === true && !saving && (
                <span className="block font-bold">{duplicateMessage}</span>
              )}
              {previous !== undefined && (
                <span className="block">
                  {t('kasl.workHours.neighbors.previous', {
                    summary: summary(previous),
                    which: which(previous),
                  })}
                </span>
              )}
              {neighbors?.next !== undefined && (
                <span className="block">
                  {t('kasl.workHours.neighbors.next', {
                    date: formatDate(neighbors.next.effectiveFrom, locale),
                  })}
                </span>
              )}
            </>
          }
          type="date"
          required
          autoComplete="off"
          min={data.today}
          max={data.lastEffectiveOn}
          value={effectiveOn}
          error={errors['effectiveOn']}
          onChange={setEffectiveOn}
        />
        {previous !== undefined && (
          <div>
            <Button
              onClick={() => {
                fillFrom(previous);
              }}
            >
              {t('kasl.workHours.neighbors.fill')}
            </Button>
          </div>
        )}
      </div>
      <RadioGroupField
        name="kasl-work-hours-mode"
        label={t('kasl.workHours.mode')}
        value={mode}
        options={[
          { value: 'on', label: t('kasl.workHours.mode.on') },
          {
            value: 'off',
            label: t('kasl.workHours.mode.off'),
            help: t('kasl.workHours.mode.off.help'),
          },
        ]}
        onChange={(value) => {
          setMode(value === 'off' ? 'off' : 'on');
        }}
      />
      {mode === 'off' ? (
        <>
          <TextAreaField
            id={FIELD_ID.reason}
            label={t('kasl.workHours.reason')}
            help={t('kasl.workHours.reason.help')}
            required
            maxLength={500}
            rows={2}
            value={reason}
            error={errors['reason']}
            onChange={setReason}
          />
          <p className="text-text-muted">{t('kasl.workHours.otherChecks')}</p>
        </>
      ) : (
        <>
          <CheckboxField
            label={t('kasl.workHours.holidaysOff')}
            value={holidaysOff}
            onChange={setHolidaysOff}
          />
          <fieldset className="flex flex-col gap-3">
            <legend className="mb-1 font-bold">{t('kasl.workHours.days')}</legend>
            <p className="text-text-muted">{t('kasl.workHours.days.help')}</p>
            {WEEK_DAYS.map((day) => {
              const name = t(`kasl.workHours.dayLong.${day}`);
              const draft = days[day];
              return (
                <div key={day} className="flex flex-wrap items-start gap-4">
                  <div className="w-40 pt-7">
                    <CheckboxField
                      label={t('kasl.workHours.day.works', { day: name })}
                      value={draft.works}
                      onChange={(works) => {
                        setDay(day, { works });
                      }}
                    />
                  </div>
                  {draft.works && (
                    <>
                      <TextField
                        id={FIELD_ID.day(day, 'start')}
                        className="w-28"
                        label={t('kasl.workHours.day.start', { day: name })}
                        required
                        autoComplete="off"
                        // eslint-disable-next-line no-restricted-syntax -- 시각(09:00)이다
                        inputMode="numeric"
                        maxLength={5}
                        characterCount={false}
                        value={draft.start}
                        error={errors[`${day}.start`]}
                        onChange={(start) => {
                          setDay(day, { start });
                        }}
                      />
                      <TextField
                        id={FIELD_ID.day(day, 'end')}
                        className="w-28"
                        label={t('kasl.workHours.day.end', { day: name })}
                        required
                        autoComplete="off"
                        // eslint-disable-next-line no-restricted-syntax -- 시각(09:00)이다
                        inputMode="numeric"
                        maxLength={5}
                        characterCount={false}
                        value={draft.end}
                        error={errors[`${day}.end`]}
                        onChange={(end) => {
                          setDay(day, { end });
                        }}
                      />
                    </>
                  )}
                </div>
              );
            })}
          </fieldset>
        </>
      )}
      <div>
        <Button type="submit" variant="primary" aria-disabled={saving ? true : undefined}>
          {t('kasl.workHours.save')}
        </Button>
      </div>
      <p role="status">{saving ? t('kasl.content.working') : ''}</p>
    </AdminForm>
  );
}
