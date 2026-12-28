import { useShowFailure } from '../Failure.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { isConflict } from '../../api/errors.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type { HolidayKind, HolidayView, HolidayYearCheck } from '../../api/types.ts';
import { focusByCode, useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { formatDate, formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { AdminDialog, ConfirmDialog, useCloseGuard } from '../AdminDialog.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { AdminForm, SelectField, TextField } from '../AdminForm.tsx';
import { Button } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { Notice } from '../Notice.tsx';
import { ErrorState, LoadingState, PageHeader, type ParentPage } from '../parts.tsx';
import { FilterApplyButton, FilterBar, FilterBarControls } from '../FilterBar.tsx';
import { useFieldErrors } from '../privacy/field-errors.ts';
import { usePagingState } from '../paging.ts';
import { pageOf } from './paged-rows.ts';
import {
  ACCESS_REVIEW_PATH,
  ACCESS_SUMMARY_URL,
  HOLIDAYS_URL,
  REVIEW_ALERTS_URL,
  useReviewApi,
} from './review-api.ts';
import { HelpParagraph } from '../../ui/form.tsx';
import { useLawBasis } from '../legal-basis.ts';

const DATE = /^\d{4}-\d{2}-\d{2}$/;

/** 최고관리자가 화면에서 추가할 수 있는 종류. 법정 공휴일과 대체공휴일은 KASL이 규칙으로 넣는다 */
const ADDABLE_KINDS = [
  'ORGANIZATION',
  'TEMPORARY',
  'ELECTION',
] as const satisfies readonly HolidayKind[];

type AddableKind = (typeof ADDABLE_KINDS)[number];

/**
 * 근무 시간 외 판정의 휴일 (`/reviews/access/holidays`, 최고관리자 전용).
 *
 * - 휴일 목록은 서버의 휴일 표다. 법정 공휴일·대체공휴일은 KASL이 「관공서의 공휴일에 관한 규정」의 규칙으로 계산해 매일 자동으로 넣고, 화면에서 삭제할 수 없다.
 * - 기관 휴무일, 정부가 정한 임시공휴일, 선거일은 목록 위의 [휴일 추가]로 여는 대화상자에서 추가한다. 추가·삭제는 재인증이 필요하고 감사 로그에 남는다.
 * - 오늘 이전의 휴일은 추가한 날에만 삭제할 수 있다: 잘못 추가한 것은 바로잡되, 지난 기록의 근무 시간 외 판정을 뒤에 바꿔 이상
 *   징후를 숨길 수 없게 한다. 지난 날짜를 선택하면 저장하기 전에 이를 알린다.
 * - 삭제는 확인 대화상자를 거친다.
 * - 12월부터 다음 해 1월까지는 그 해의 공휴일(선거일·임시공휴일)을 확인하라는 안내와 [확인함]이 보인다.
 */
export function HolidaysPage() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = useReviewApi();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const paging = usePagingState();
  const [adding, setAdding] = useState(false);
  // 고른 연도는 [적용]을 눌러야 목록에 적용된다
  const [year, setYear] = useState<string | null>(null);
  const [draftYear, setDraftYear] = useState<string | null>(null);
  const listStatus = useActionStatus();
  const yearStatus = useActionStatus();
  /** 삭제를 확인하는 휴일 */
  const [removing, setRemoving] = useState<HolidayView | null>(null);
  const [deleting, setDeleting] = useState(false);
  const focusAfterRender = useFocusAfterRender();
  const listHeadingRef = useRef<HTMLHeadingElement>(null);
  const holidays = useQuery({
    queryKey: apiKey(HOLIDAYS_URL),
    queryFn: ({ signal }) => api.holidays(signal),
  });

  const back: ParentPage = { to: ACCESS_REVIEW_PATH, label: t('kasl.review.access.title') };
  const header = (
    <PageHeader
      title={t('kasl.holidays.title')}
      description={t('kasl.holidays.description')}
      parent={back}
    />
  );
  if (holidays.isPending) return <LoadingState />;
  if (isLoadFailed(holidays)) {
    return (
      <>
        {header}
        <ErrorState onRetry={() => void holidays.refetch()} />
      </>
    );
  }
  const data = holidays.data;
  const day = (value: string) => formatDate(`${value}T00:00:00+09:00`, locale);
  const thisYear = data.today.slice(0, 4);
  const years = [
    ...new Set([thisYear, ...data.holidays.map((holiday) => holiday.date.slice(0, 4))]),
  ].sort();
  // 사이트를 연말에 시작하면 올해 남은 휴일이 없다: 처음에는 휴일이 있는 가장 가까운 해를 보인다
  const firstYear = data.holidays.map((holiday) => holiday.date.slice(0, 4)).sort()[0];
  const shownYear =
    year ?? (firstYear !== undefined && firstYear > thisYear ? firstYear : thisYear);
  const shown = data.holidays.filter((holiday) => holiday.date.startsWith(`${shownYear}-`));

  const refresh = () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: [HOLIDAYS_URL] }),
      queryClient.invalidateQueries({ queryKey: [ACCESS_SUMMARY_URL] }),
      queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
    ]);

  const remove = () => {
    if (removing === null || deleting) return;
    const holiday = removing;
    setDeleting(true);
    listStatus.reset();
    api
      .removeHoliday(holiday.id)
      .then(
        async () => {
          await refresh();
          setRemoving(null);
          // 목록 안 동작의 결과는 표 위 상태 줄이 알린다. 누른 행이 사라져 초점은 목록 제목으로 옮긴다
          listStatus.succeed((time) =>
            t('kasl.holidays.removed', { date: day(holiday.date), name: holiday.name, time }),
          );
          focusAfterRender(listHeadingRef);
        },
        async (error: unknown) => {
          // 삭제할 수 있는 날이 지났거나 법정 공휴일이다(409). 서버가 알려 준 이유를 대화상자 안에 보인다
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

  const confirmYear = (check: HolidayYearCheck) => {
    yearStatus.reset();
    api.confirmHolidayYear(check.year).then(
      async () => {
        await refresh();
        yearStatus.finish(t('kasl.holidays.check.saved', { year: check.year }));
      },
      (error: unknown) => {
        yearStatus.fail(error, { as: 'action' });
      },
    );
  };

  const check = data.yearCheck;
  return (
    <>
      {header}
      {!data.holidayOffHours && (
        <div className="mb-4">
          <Notice tone="warning">{t('kasl.holidays.disabled')}</Notice>
        </div>
      )}
      {check !== null && (
        <div className="mb-6">
          {check.checkedAt === null ? (
            <Notice
              tone="warning"
              actions={
                <Button
                  onClick={() => {
                    confirmYear(check);
                  }}
                >
                  {t('kasl.holidays.check.action')}
                </Button>
              }
            >
              {t('kasl.holidays.check.due', { year: check.year })}
            </Notice>
          ) : (
            <Notice tone="info">
              {t('kasl.holidays.check.done', {
                year: check.year,
                name: check.checkedByName ?? '',
                at: formatDateTime(check.checkedAt, locale),
              })}
            </Notice>
          )}
          <ActionStatus state={yearStatus.state} className="mt-2" />
        </div>
      )}
      <section aria-labelledby="kasl-holidays-list">
        <div className="mb-2 flex flex-wrap items-center justify-between gap-3">
          <h2
            id="kasl-holidays-list"
            ref={listHeadingRef}
            tabIndex={-1}
            className="text-xl font-bold"
          >
            {t('kasl.holidays.list.title')}
          </h2>
          <Button
            variant="primary"
            onClick={() => {
              listStatus.reset();
              setAdding(true);
            }}
          >
            {t('kasl.holidays.add')}
          </Button>
        </div>
        <HelpParagraph
          className="text-text-muted mb-3"
          subject={t('kasl.holidays.list.title')}
          moreHelp={t('kasl.holidays.list.help.more')}
          basis={lawBasis(
            'publicHolidays',
            t('kasl.holidays.list.help.basis.article'),
            t('kasl.holidays.list.help.basis.summary'),
          )}
        >
          {t('kasl.holidays.list.help', { last: data.rulesLastYear })}
        </HelpParagraph>
        <AdminForm
          role="search"
          aria-label={t('kasl.holidays.filter.form')}
          onSubmit={(event: SyntheticEvent) => {
            event.preventDefault();
            setYear(draftYear ?? shownYear);
            paging.setPage(1);
          }}
        >
          <FilterBar>
            <SelectField
              label={t('kasl.holidays.year')}
              value={draftYear ?? shownYear}
              options={years.map((value) => ({
                value,
                label: t('kasl.holidays.year.value', { year: value }),
              }))}
              onChange={setDraftYear}
            />
            <FilterBarControls>
              <FilterApplyButton />
            </FilterBarControls>
          </FilterBar>
        </AdminForm>
        <ActionStatus state={listStatus.state} className="mt-3" />
        {shown.length === 0 ? (
          <p className="mt-3">
            {t(
              shownYear === thisYear
                ? 'kasl.holidays.list.none.thisYear'
                : 'kasl.holidays.list.none',
              { year: shownYear },
            )}
          </p>
        ) : (
          <DataTable<HolidayView>
            caption={t('kasl.holidays.list.caption', { year: shownYear })}
            columns={[
              {
                id: 'date',
                header: t('kasl.holidays.date'),
                rowHeader: true,
                align: 'center',
                nowrap: true,
                cell: (row) => day(row.date),
              },
              { id: 'name', header: t('kasl.holidays.name'), cell: (row) => row.name },
              {
                id: 'kind',
                header: t('kasl.holidays.kind'),
                nowrap: true,
                cell: (row) => t(`kasl.holidays.kind.${row.kind}`),
              },
              {
                id: 'source',
                header: t('kasl.holidays.source'),
                cell: (row) =>
                  row.source === 'KASL'
                    ? t('kasl.holidays.source.KASL')
                    : t('kasl.holidays.source.ADMIN', {
                        name: row.createdByName ?? '',
                        at: formatDateTime(row.createdAt, locale),
                      }),
              },
            ]}
            {...pageOf(paging, shown)}
            getRowId={(row) => String(row.id)}
            getRowName={(row) => `${day(row.date)} ${row.name}`}
            rowActions={(row) =>
              row.removable
                ? [
                    {
                      id: 'remove',
                      label: t('kasl.holidays.remove'),
                      onSelect: () => {
                        setRemoving(row);
                      },
                    },
                  ]
                : []
            }
          />
        )}
      </section>
      {adding && (
        <AddHolidayDialog
          today={data.today}
          onAdded={async (added) => {
            setAdding(false);
            // 추가한 날이 보이도록 그 해의 목록으로 바꾼다
            setYear(added.date.slice(0, 4));
            setDraftYear(added.date.slice(0, 4));
            await refresh();
            listStatus.succeed((time) =>
              t('kasl.holidays.added', { date: day(added.date), name: added.name, time }),
            );
          }}
          onClose={() => {
            setAdding(false);
          }}
        />
      )}
      <ConfirmDialog
        open={removing !== null}
        title={t('kasl.holidays.remove.title')}
        description={t('kasl.holidays.remove.body', {
          date: removing === null ? '' : day(removing.date),
          name: removing?.name ?? '',
        })}
        confirmLabel={t('kasl.holidays.remove.title')}
        danger
        busy={deleting}
        onConfirm={remove}
        onCancel={() => {
          setRemoving(null);
          // 거절된 뒤 목록을 다시 불러오면 연 버튼이 없을 수 있다
          focusAfterRender(() =>
            document.activeElement === document.body ? listHeadingRef.current : null,
          );
        }}
      >
        <p role="status">{deleting ? t('kasl.content.working') : ''}</p>
      </ConfirmDialog>
    </>
  );
}

/** 휴일 추가 대화상자. 실패하면 입력을 그대로 두고 이유를 대화상자 안에 보인다. */
function AddHolidayDialog({
  today,
  onAdded,
  onClose,
}: {
  today: string;
  /** 추가했다. 화면이 대화상자를 닫고 목록을 새로 읽은 뒤 알린다 */
  onAdded: (added: HolidayView) => Promise<unknown>;
  onClose: () => void;
}) {
  const t = useKaslAdminT();
  const api = useReviewApi();
  const showFailure = useShowFailure();
  const formId = useId();
  const [date, setDate] = useState('');
  const [kind, setKind] = useState<AddableKind>('ORGANIZATION');
  const [name, setName] = useState('');
  const [errors, setErrors] = useFieldErrors<{ date?: string; name?: string }>({ date, name });
  const [saving, setSaving] = useState(false);
  const dateRef = useRef<HTMLInputElement>(null);
  const nameRef = useRef<HTMLInputElement>(null);

  const add = (event: SyntheticEvent) => {
    event.preventDefault();
    if (saving) return;
    const found: { date?: string; name?: string } = {};
    if (!DATE.test(date)) found.date = t('kasl.holidays.date.required');
    if (name.trim() === '') found.name = t('kasl.holidays.name.required');
    if (found.date !== undefined || found.name !== undefined) {
      setErrors(found);
      const target = found.date !== undefined ? dateRef.current : nameRef.current;
      if (target !== null) focusByCode(target);
      return;
    }
    setErrors({});
    setSaving(true);
    api
      .addHoliday({ date, kind, name: name.trim() })
      .then(onAdded, (error: unknown) => {
        const fields = fieldErrorsFromApi<{ date: string; name: string }>(error);
        if (fields?.date !== undefined || fields?.name !== undefined) {
          setErrors(fields);
          const target = fields.date !== undefined ? dateRef.current : nameRef.current;
          if (target !== null) focusByCode(target);
          return;
        }
        showFailure(error);
      })
      .finally(() => {
        setSaving(false);
      });
  };

  const guard = useCloseGuard(saving, onClose);

  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={t('kasl.holidays.add.title')}
      description={t('kasl.holidays.add.help')}
      initialFocus={dateRef}
      footer={
        <>
          <Button aria-disabled={saving ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button
            type="submit"
            form={formId}
            variant="primary"
            aria-disabled={saving ? true : undefined}
          >
            {t('kasl.holidays.add')}
          </Button>
        </>
      }
    >
      <AdminForm id={formId} onSubmit={add}>
        <TextField
          label={t('kasl.holidays.date')}
          type="date"
          required
          autoComplete="off"
          value={date}
          error={errors.date}
          inputRef={dateRef}
          onChange={setDate}
        />
        <SelectField
          label={t('kasl.holidays.kind')}
          moreHelp={t('kasl.holidays.kind.help')}
          required
          value={kind}
          options={ADDABLE_KINDS.map((value) => ({
            value,
            label: t(`kasl.holidays.kind.${value}`),
          }))}
          onChange={(value) => {
            const picked = ADDABLE_KINDS.find((candidate) => candidate === value);
            if (picked !== undefined) setKind(picked);
          }}
        />
        <TextField
          label={t('kasl.holidays.name')}
          help={t('kasl.holidays.name.help')}
          required
          autoComplete="off"
          maxLength={100}
          value={name}
          error={errors.name}
          inputRef={nameRef}
          onChange={setName}
        />
        {/* 지난 날짜를 선택한 때 읽히도록 늘 두는 상태 줄 */}
        <p role="status">{DATE.test(date) && date < today ? t('kasl.holidays.date.past') : ''}</p>
      </AdminForm>
      <p role="status">{saving ? t('kasl.content.working') : ''}</p>
    </AdminDialog>
  );
}
