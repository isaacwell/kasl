import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type ReactNode, type SyntheticEvent, useRef, useState } from 'react';
import { useSearchParams } from 'react-router';
import { useFieldErrors } from '../privacy/field-errors.ts';
import { hasProblemCode, isApiError } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type { AccessAnomalyKind, AccessReviewSummary, IpRuleScope } from '../../api/types.ts';
import { focusByCode, useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { formatDate, formatDateTime, formatMonth, isoDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ACCESS_RULES_URL, SELF_LOCKOUT, useAccessApi } from '../access/access-api.ts';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { AdminDialog, useCloseGuard } from '../AdminDialog.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { AdminForm, CheckboxField, SelectField, TextAreaField, TextField } from '../AdminForm.tsx';
import { OptionalDateField, type OptionalDateMode } from '../OptionalDateField.tsx';
import { Button, LinkButton } from '../Button.tsx';
import { LeaveGuardScope, useUnsavedInput } from '../LeaveGuardScope.tsx';
import { AUDIT_LOGS_PATH } from '../audit/audit-api.ts';
import { DataTable, type DataTableColumn } from '../DataTable.tsx';
import { describeManageError } from '../manage/actions.ts';
import { Notice, useNotify } from '../Notice.tsx';
import { AdminTabs, ErrorState, LoadingState, PageHeader, type ParentPage } from '../parts.tsx';
import {
  ACCESS_REVIEWS_URL,
  ACCESS_REVIEW_PATH,
  ACCESS_SUMMARY_URL,
  HOLIDAYS_PATH,
  WORK_HOURS_PATH,
  REVIEWS_PATH,
  REVIEW_ALERTS_URL,
  accessSummaryUrl,
  kstDayStart,
  useReviewApi,
} from './review-api.ts';
import { FilterApplyButton, FilterBar } from '../FilterBar.tsx';
import { usePagingState } from '../paging.ts';
import { TAB_PARAM, useTabParam } from '../tab-param.ts';
import { pageOf } from './paged-rows.ts';
import { useWorkHoursSummary } from './WorkHoursPage.tsx';
import { useTypeNames } from '../type-names.ts';
import { FieldError as ErrorText } from '../../ui/form.tsx';
import { useReasonHelp } from '../reason-help.ts';

export const ANOMALY_LABEL = {
  OFF_HOURS_LOGIN: 'kasl.review.anomaly.offHoursLogin',
  OFF_HOURS_PERSONAL_DATA: 'kasl.review.anomaly.offHoursPersonalData',
  REPEATED_FAILURE: 'kasl.review.anomaly.repeatedFailure',
  BULK_VIEW: 'kasl.review.anomaly.bulkView',
  NEW_IP: 'kasl.review.anomaly.newIp',
  FOREIGN_IP: 'kasl.review.anomaly.foreignIp',
  PERSONAL_DATA_EXPORT: 'kasl.review.anomaly.personalDataExport',
  PASSKEY_ANOMALY: 'kasl.review.anomaly.passkeyAnomaly',
} as const satisfies Record<AccessAnomalyKind, string>;

/** 화면의 탭 (`?tab=`) */
const TAB = {
  summary: 'summary',
  logins: 'logins',
  personalData: 'personal-data',
  ips: 'ips',
  records: 'records',
} as const;

/** "로그인 이상 징후" 탭의 종류 */
const LOGIN_ANOMALIES: ReadonlySet<AccessAnomalyKind> = new Set([
  'OFF_HOURS_LOGIN',
  'REPEATED_FAILURE',
  'NEW_IP',
  'FOREIGN_IP',
  'PASSKEY_ANOMALY',
]);
/** "개인정보 처리 이상 징후" 탭의 종류 */
const PERSONAL_DATA_ANOMALIES: ReadonlySet<AccessAnomalyKind> = new Set([
  'OFF_HOURS_PERSONAL_DATA',
  'BULK_VIEW',
  'PERSONAL_DATA_EXPORT',
]);

const DATE = /^\d{4}-\d{2}-\d{2}$/;
const RECENT = 5;

/** 기간에 든 마지막 순간. 기간의 끝은 그 시각을 빼고 세므로, 1일 0시에 끝나는 기간은 앞 달 말일까지로 보인다 */
function lastMoment(end: string): string {
  return new Date(Date.parse(end) - 1).toISOString();
}

/** 화면의 날짜 조건을 요약 API의 시각으로 바꾼다. 끝 날짜가 오늘보다 뒤면 오늘이다. 오늘의 끝을 보내면 서버가 지금까지로 센다 */
function periodOf(from: string, to: string, now: number): { from: string; to: string } {
  const end = to === '' ? '' : kstDayStart(to, 1);
  const endOfToday = kstDayStart(isoDate(new Date(now).toISOString()), 1);
  return {
    from: from === '' ? '' : kstDayStart(from),
    to: end !== '' && Date.parse(end) > Date.parse(endOfToday) ? endOfToday : end,
  };
}

/** 이번 달이 끝나고 이번 달의 접속기록을 점검할 수 있는 첫날(한국 날짜) */
function nextReviewDay(now: number): string {
  const [year = 0, month = 0] = isoDate(new Date(now).toISOString()).split('-').map(Number);
  return new Date(Date.UTC(year, month, 1)).toISOString().slice(0, 10);
}

/** 점검한 적이 있고 점검하지 않은 끝난 달이 없다: 다음 달이 될 때까지 할 점검이 없다 */
function allReviewed(summary: AccessReviewSummary): boolean {
  return summary.previousReviewedAt !== null && summary.unreviewedMonths.length === 0;
}

interface Section<Row> {
  id: string;
  title: string;
  /** 표 위의 설명 */
  help?: string;
  rows: readonly Row[];
  columns: readonly DataTableColumn<Row>[];
  name: (row: Row) => string;
  /** 줄마다의 [이 IP 차단]에 쓸 IP. 없으면 버튼을 그리지 않는다 */
  ip?: (row: Row) => string | null;
}

/**
 * 접속기록 점검 (`/reviews/access`, 최고관리자 전용).
 *
 * 기간은 탭 밖에 있고 내용은 탭으로 나눈다(`?tab=`): 요약(이상 징후 종류별 건수, 조치 건수)과 의견 저장, 로그인 이상 징후, 개인정보
 * 처리 이상 징후, IP별 로그인과 막힌 접속, 지난 점검. 이상 징후가 있는 탭은 이름에 건수가 붙는다. 쓰던 의견은 탭을 옮겨도 남는다.
 * - 기간을 주지 않으면 아직 점검하지 않은 끝난 달들이다(끝난 달의 접속기록을 다음 달에 점검한다). 날짜는 한국 시간이다.
 * - 끝난 달을 모두 점검했으면 내용과 저장 폼 대신 다음에 점검할 날과 지난 점검을 보인다. 그 전에 점검하려면 기간을 직접 고른다.
 * - 건수는 저장할 때 서버가 다시 계산하므로 화면은 보내지 않는다.
 * - [이 IP 차단]은 IP 접근 제어 API를 부른다(재인증이 필요하다). 지금 접속한 IP가 막히는 차단은 서버가 거부한다.
 * - 운영자의 서버 접속기록은 앱이 읽지 않는다. 운영 보고로 확인했다는 체크만 받고 내용은 의견에 적는다.
 * - 이 화면의 조회가 감사 로그에 남으므로 창으로 돌아왔다고 다시 부르지 않는다.
 * - 목록 표는 표마다 쪽을 나눈다(기본 20행, 20·50·100에서 고른다). 서버가 준 최근 목록 안에서 화면이 나눈다.
 * - 근무 시간 외는 근무 시간 밖, 주말, 공휴일과 사이트가 더한 휴무일이다. 휴일은 [휴일 관리]에서 본다.
 */
export function AccessReviewPage() {
  return (
    <LeaveGuardScope>
      <AccessReview />
    </LeaveGuardScope>
  );
}

function AccessReview() {
  const t = useKaslAdminT();
  // 메뉴는 키(`members`)가 아니라 이름("회원 관리")으로 보인다
  const { typeName, settled: named } = useTypeNames();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = useReviewApi();
  const workHoursSummary = useWorkHoursSummary();
  const accessApi = useAccessApi();
  const queryClient = useQueryClient();
  const [params, setParams] = useSearchParams();
  const tabParam = useTabParam();
  const fromDate = DATE.test(params.get('from') ?? '') ? (params.get('from') ?? '') : '';
  const toDate = DATE.test(params.get('to') ?? '') ? (params.get('to') ?? '') : '';
  const [now] = useState(() => Date.now());
  const period = periodOf(fromDate, toDate, now);
  /** 입력한 날짜. null이면 아직 고치지 않은 것이라 지금 기간의 날짜를 칸에 채워 보인다 */
  const [draft, setDraft] = useState<{ from: string | null; to: string | null }>({
    from: fromDate === '' ? null : fromDate,
    to: toDate === '' ? null : toDate,
  });
  const [periodErrors, setPeriodErrors] = useFieldErrors<{ to?: string }>({
    to: `${draft.from ?? ''} ${draft.to ?? ''}`,
  });
  const [opinion, setOpinion] = useState('');
  const [serverChecked, setServerChecked] = useState(false);
  useUnsavedInput(opinion !== '' || serverChecked);
  const [errors, setErrors] = useFieldErrors<{ opinion?: string }>({ opinion });
  const [saving, setSaving] = useState(false);
  const saveStatus = useActionStatus();
  const [blocking, setBlocking] = useState<string | null>(null);
  const opinionRef = useRef<HTMLTextAreaElement>(null);
  const toRef = useRef<HTMLInputElement>(null);
  const upToDateRef = useRef<HTMLHeadingElement>(null);
  const focusAfterRender = useFocusAfterRender();

  const summary = useQuery({
    queryKey: apiKey(accessSummaryUrl(period.from, period.to)),
    queryFn: ({ signal }) => api.accessSummary(period.from, period.to, signal),
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  });
  const records = useQuery({
    queryKey: apiKey(`${ACCESS_REVIEWS_URL}?page=1&size=${RECENT}`),
    queryFn: ({ signal }) => api.accessReviews(1, RECENT, signal),
  });

  const back: ParentPage = { to: REVIEWS_PATH, label: t('kasl.review.title') };
  if (summary.isPending || !named) return <LoadingState />;
  if (isLoadFailed(summary)) {
    return (
      <>
        <PageHeader title={t('kasl.review.access.title')} parent={back} />
        <ErrorState
          {...(isApiError(summary.error, 'validation')
            ? { description: summary.error.fieldErrors[0]?.message }
            : {})}
          onRetry={() => void summary.refetch()}
        />
        {(fromDate !== '' || toDate !== '') && (
          <p className="mt-4">
            <LinkButton to={ACCESS_REVIEW_PATH}>{t('kasl.review.access.period.reset')}</LinkButton>
          </p>
        )}
      </>
    );
  }
  const data: AccessReviewSummary = summary.data;
  const none = t('kasl.audit.none');
  /** 메뉴 칸: 키가 없으면 "없음", 있으면 메뉴 이름 */
  const menuName = (menu: string | null | undefined) =>
    menu === null || menu === undefined ? none : typeName(menu);
  const at = (value: string) => formatDateTime(value, locale);
  const day = (value: string) => formatDate(`${value}T00:00:00+09:00`, locale);
  const admin = (name: string | null, id: number | null) =>
    name ?? (id === null ? t('kasl.audit.actor.unknown') : t('kasl.trash.deletedBy.admin', { id }));
  const count = (value: number) => t('kasl.forms.count', { count: value });

  // 칸에는 지금 보이는 기간의 날짜를 채워 둔다. 고치지 않은 쪽은 보내지 않아 기본 기간(아직 점검하지 않은 끝난 달들)을 그대로 쓴다
  const shownFrom = draft.from ?? isoDate(data.from);
  const shownTo = draft.to ?? isoDate(lastMoment(data.to));
  // 기간을 직접 고르지 않았고 끝난 달을 모두 점검했다
  const upToDate = fromDate === '' && toDate === '' && allReviewed(data);
  const applyPeriod = (event: SyntheticEvent) => {
    event.preventDefault();
    if (shownFrom !== '' && shownTo !== '' && shownTo < shownFrom) {
      setPeriodErrors({ to: t('kasl.audit.filter.period.order') });
      if (toRef.current !== null) focusByCode(toRef.current);
      return;
    }
    setPeriodErrors({});
    // 보던 탭은 그대로 둔다
    const tab = params.get(TAB_PARAM);
    // 할 점검이 없는 화면에서는 고치지 않은 날짜도 고른 것이다: 보이는 기간을 그대로 점검한다
    const from = upToDate ? shownFrom : draft.from;
    const to = upToDate ? shownTo : draft.to;
    saveStatus.reset();
    setParams({
      ...(tab === null ? {} : { [TAB_PARAM]: tab }),
      ...(from === null || from === '' ? {} : { from }),
      ...(to === null || to === '' ? {} : { to }),
    });
  };

  const save = (event: SyntheticEvent) => {
    event.preventDefault();
    if (saving) return;
    if (opinion.trim() === '') {
      setErrors({ opinion: t('kasl.review.access.opinion.required') });
      if (opinionRef.current !== null) focusByCode(opinionRef.current);
      return;
    }
    setErrors({});
    setSaving(true);
    saveStatus.reset();
    api
      .saveAccessReview({
        ...(period.from === '' ? {} : { from: period.from }),
        ...(period.to === '' ? {} : { to: period.to }),
        opinion: opinion.trim(),
        serverAccessChecked: serverChecked,
      })
      .then(
        async () => {
          setOpinion('');
          setServerChecked(false);
          // 고른 기간의 점검은 끝났다: 다음에 점검할 기간(기본 기간)을 먼저 받은 뒤 그 화면으로 바꾼다
          const [next] = await Promise.all([
            queryClient
              .invalidateQueries({ queryKey: [ACCESS_SUMMARY_URL], refetchType: 'none' })
              .then(() =>
                queryClient.query({
                  queryKey: apiKey(accessSummaryUrl('', '')),
                  queryFn: ({ signal }) => api.accessSummary('', '', signal),
                }),
              )
              .catch(() => null),
            queryClient.invalidateQueries({ queryKey: [ACCESS_REVIEWS_URL] }),
            queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
          ]);
          if (next !== null) {
            setDraft({ from: null, to: null });
            setParams({});
          }
          saveStatus.finish(t('kasl.review.access.saved'));
          // 점검할 달이 남았으면 초점은 버튼에 두고, 모두 끝나 버튼이 사라지면 그 자리에 온 제목으로 옮긴다
          if (next !== null && allReviewed(next)) focusAfterRender(upToDateRef);
        },
        (error: unknown) => {
          const fields = fieldErrorsFromApi<{ opinion: string; from: string; to: string }>(error);
          if (fields?.opinion !== undefined) {
            setErrors({ opinion: fields.opinion });
            if (opinionRef.current !== null) focusByCode(opinionRef.current);
            saveStatus.failAtField();
            return;
          }
          saveStatus.fail(error);
        },
      )
      .finally(() => {
        setSaving(false);
      });
  };

  const ipColumn = <Row extends { ip: string | null }>(): DataTableColumn<Row> => ({
    id: 'ip',
    nowrap: true,
    header: t('kasl.audit.column.ip'),
    cell: (row) => row.ip ?? none,
  });

  /** 목록 하나. 기록이 없으면 이름만 돌려준다 */
  function section<Row>(config: Section<Row>): { title: string; list: ReactNode } {
    return {
      title: config.title,
      list:
        config.rows.length === 0 ? null : (
          <ReviewSection
            key={config.id}
            config={config}
            listLimit={data.listLimit}
            onBlock={(ip) => {
              setBlocking(ip);
            }}
          />
        ),
    };
  }
  /** 탭 하나의 목록들. 기록이 없는 목록은 "해당하는 기록이 없습니다"가 한 줄씩 늘어서지 않게 이름을 모아 한 줄로 보인다 */
  const lists = (sections: readonly ReturnType<typeof section>[]): ReactNode => {
    const empty = sections.filter((each) => each.list === null).map((each) => each.title);
    return (
      <>
        {sections.map((each) => each.list)}
        {empty.length > 0 && (
          <section aria-label={t('kasl.review.access.emptyLists')}>
            <p data-kasl-access-empty="">
              <strong>{t('kasl.review.access.emptyLists')}</strong>: {empty.join(', ')}
            </p>
          </section>
        )}
      </>
    );
  };
  /** 이상 징후가 있는 탭은 건수를 이름에 글자로 알린다 */
  const tabLabel = (
    key: 'kasl.review.access.tab.logins' | 'kasl.review.access.tab.personalData',
    kinds: ReadonlySet<AccessAnomalyKind>,
  ) => {
    const total = data.anomalies
      .filter((each) => kinds.has(each.kind))
      .reduce((sum, each) => sum + each.count, 0);
    return total === 0
      ? t(key)
      : t('kasl.review.access.tab.count', { tab: t(key), count: count(total) });
  };
  const selectedTab = tabParam.selected(Object.values(TAB));

  const thresholds = data.thresholds;
  const workHours = thresholds.workHours;
  /** 근무 시간 외 판정을 끈 기간·제외한 계정·기준이 바뀐 것의 안내 */
  const workHoursNotes = [
    workHours.enabled && workHours.disabledInPeriod
      ? t('kasl.review.access.workHours.disabledInPeriod')
      : null,
    workHours.exemptedAccounts > 0
      ? t('kasl.review.access.workHours.exempted', { count: workHours.exemptedAccounts })
      : null,
    workHours.changedInPeriod ? t('kasl.review.access.workHours.changed') : null,
    workHours.enabled
      ? null
      : t('kasl.review.access.workHours.disabled', { reason: workHours.reason ?? '' }),
  ].filter((note) => note !== null);
  const recordList = (
    <section aria-label={t('kasl.review.access.records')}>
      {records.isError ? (
        <ErrorState
          title={t('kasl.review.records.failed', {
            name: t('kasl.review.access.records'),
          })}
          error={records.error}
          onRetry={() => void records.refetch()}
        />
      ) : records.data === undefined ? (
        <LoadingState />
      ) : records.data.items.length === 0 ? (
        <p>
          <strong>{t('kasl.review.access.records')}</strong>: {t('kasl.review.records.none')}
        </p>
      ) : (
        <DataTable
          caption={t('kasl.review.access.records')}
          summary={t('kasl.review.records.recent', { count: RECENT })}
          columns={[
            {
              id: 'at',
              nowrap: true,
              header: t('kasl.review.column.reviewedAt'),
              rowHeader: true,
              cell: (row) => at(row.reviewedAt),
            },
            {
              id: 'reviewer',
              header: t('kasl.review.column.reviewer'),
              cell: (row) => `${row.reviewerName} (${row.reviewerRole})`,
            },
            {
              id: 'period',
              header: t('kasl.review.column.period'),
              cell: (row) => `${at(row.periodFrom)} ~ ${at(lastMoment(row.periodTo))}`,
            },
            {
              id: 'opinion',
              header: t('kasl.review.access.opinion'),
              cell: (row) => row.opinion,
            },
            {
              id: 'server',
              nowrap: true,
              header: t('kasl.review.column.serverChecked'),
              cell: (row) =>
                t(row.serverAccessChecked ? 'kasl.forms.value.yes' : 'kasl.forms.value.no'),
            },
          ]}
          rows={records.data.items}
          getRowId={(row) => String(row.id)}
          getRowName={(row) => at(row.reviewedAt)}
        />
      )}
    </section>
  );
  return (
    <>
      <PageHeader
        title={t('kasl.review.access.title')}
        description={t('kasl.review.access.description')}
        descriptionBasis={lawBasis(
          'safetyStandard',
          t('kasl.review.access.description.basis.article'),
          t('kasl.review.access.description.basis.summary'),
        )}
        parent={back}
      />
      {upToDate ? (
        <section aria-labelledby="kasl-access-up-to-date" className="mb-8">
          <h2 id="kasl-access-up-to-date" ref={upToDateRef} className="mb-2 text-xl font-bold">
            {t('kasl.review.access.upToDate.title')}
          </h2>
          <p>{t('kasl.review.access.upToDate.next', { date: day(nextReviewDay(now)) })}</p>
          <p className="text-text-muted">
            {t('kasl.review.access.previous', { at: at(data.previousReviewedAt ?? '') })}
          </p>
          <ActionStatus state={saveStatus.state} />
        </section>
      ) : (
        <>
          <p className="mb-2">
            {t('kasl.review.access.period', { from: at(data.from), to: at(lastMoment(data.to)) })}
          </p>
          <p className="text-text-muted mb-4">
            {data.previousReviewedAt === null
              ? t('kasl.review.access.previous.none')
              : t('kasl.review.access.previous', { at: at(data.previousReviewedAt) })}
          </p>
        </>
      )}
      {data.unreviewedMonths.length > 0 && (
        <div className="mb-4" data-kasl-access-unreviewed="">
          <Notice tone="info">
            {t('kasl.review.access.unreviewed', {
              months: data.unreviewedMonths.map((month) => formatMonth(month, locale)).join(', '),
            })}
            {(fromDate !== '' || toDate !== '') && (
              <span className="mt-2 block">
                <LinkButton
                  size="sm"
                  to={ACCESS_REVIEW_PATH}
                  onClick={() => {
                    setDraft({ from: null, to: null });
                  }}
                >
                  {t('kasl.review.access.unreviewed.show')}
                </LinkButton>
              </span>
            )}
          </Notice>
        </div>
      )}
      <AdminForm
        role="search"
        aria-label={t('kasl.review.access.period.title')}
        className="mb-8"
        onSubmit={applyPeriod}
      >
        <FilterBar>
          <TextField
            label={t('kasl.audit.filter.from')}
            type="date"
            autoComplete="off"
            value={shownFrom}
            onChange={(from) => {
              setDraft((current) => ({ ...current, from }));
            }}
          />
          <TextField
            label={t('kasl.audit.filter.to')}
            type="date"
            autoComplete="off"
            value={shownTo}
            error={periodErrors.to}
            inputRef={toRef}
            onChange={(to) => {
              setDraft((current) => ({ ...current, to }));
            }}
          />
        </FilterBar>
        <p className="text-text-muted">
          {t(upToDate ? 'kasl.review.access.upToDate.period' : 'kasl.review.access.period.help')}
        </p>
        <div>
          <FilterApplyButton />
        </div>
      </AdminForm>

      {upToDate ? (
        recordList
      ) : (
        <AdminTabs
          label={t('kasl.review.access.tabs')}
          {...(selectedTab === undefined ? {} : { value: selectedTab })}
          onChange={tabParam.select}
          items={[
            {
              id: TAB.summary,
              label: t('kasl.review.access.tab.summary'),
              panel: (
                <>
                  <section aria-label={t('kasl.review.access.anomalies')} className="mb-8">
                    <DataTable
                      caption={t('kasl.review.access.anomalies')}
                      summary={`${
                        workHours.enabled
                          ? t('kasl.review.access.workHours', {
                              summary: workHoursSummary(workHours),
                            })
                          : t('kasl.review.access.workHours.disabled', {
                              reason: workHours.reason ?? '',
                            })
                      } ${t('kasl.review.access.thresholds', {
                        failures: thresholds.repeatedFailureCount,
                        subjects: thresholds.bulkViewSubjects,
                      })}`}
                      columns={[
                        {
                          id: 'kind',
                          header: t('kasl.review.access.column.kind'),
                          rowHeader: true,
                          cell: (row) => t(ANOMALY_LABEL[row.kind]),
                        },
                        {
                          id: 'count',
                          nowrap: true,
                          align: 'end',
                          header: t('kasl.review.access.column.count'),
                          cell: (row) => count(row.count),
                        },
                      ]}
                      rows={data.anomalies}
                      getRowId={(row) => row.kind}
                      getRowName={(row) => t(ANOMALY_LABEL[row.kind])}
                    />
                    {!data.foreignIpChecked && (
                      <div className="mt-2">
                        <Notice tone="warning">{t('kasl.review.access.foreignUnchecked')}</Notice>
                      </div>
                    )}
                    {workHoursNotes.length > 0 && (
                      <div className="mt-2">
                        <Notice tone={workHours.enabled ? 'info' : 'warning'}>
                          {workHoursNotes.join(' ')} {t('kasl.workHours.otherChecks')}
                        </Notice>
                      </div>
                    )}
                    <p className="mt-2">
                      <LinkButton to={WORK_HOURS_PATH}>{t('kasl.workHours.link')}</LinkButton>{' '}
                      <span className="text-text-muted text-sm">
                        {t('kasl.workHours.link.help')}
                      </span>
                    </p>
                    <p className="mt-2">
                      <LinkButton to={HOLIDAYS_PATH}>{t('kasl.holidays.link')}</LinkButton>{' '}
                      <span className="text-text-muted text-sm">
                        {t('kasl.holidays.link.help')}
                      </span>
                    </p>
                  </section>

                  <p className="mb-8">
                    {t('kasl.review.access.actions', {
                      ipBlocks: data.actions.ipBlocks,
                      roleChanges: data.actions.roleChanges,
                      suspensions: data.actions.suspensions,
                    })}
                  </p>

                  <section
                    aria-labelledby="kasl-access-review-save"
                    className="border-line border-t pt-6"
                  >
                    <h2 id="kasl-access-review-save" className="mb-3 text-xl font-bold">
                      {t('kasl.review.access.save.title')}
                    </h2>
                    <AdminForm onSubmit={save}>
                      <TextAreaField
                        label={t('kasl.review.access.opinion')}
                        help={t('kasl.review.access.opinion.help')}
                        moreHelp={t('kasl.review.access.opinion.help.more')}
                        required
                        rows={5}
                        maxLength={2000}
                        value={opinion}
                        error={errors.opinion}
                        inputRef={opinionRef}
                        onChange={(value) => {
                          setOpinion(value);
                          setErrors({});
                          saveStatus.reset();
                        }}
                      />
                      <CheckboxField
                        label={t('kasl.review.access.serverChecked')}
                        help={t('kasl.review.access.serverChecked.help')}
                        value={serverChecked}
                        onChange={setServerChecked}
                      />
                      <div>
                        <Button
                          type="submit"
                          variant="primary"
                          aria-disabled={saving ? true : undefined}
                        >
                          {t('kasl.review.access.save.action')}
                        </Button>
                      </div>
                      <p role="status">{saving ? t('kasl.content.working') : ''}</p>
                      <ActionStatus state={saveStatus.state} />
                    </AdminForm>
                  </section>
                </>
              ),
            },
            {
              id: TAB.logins,
              label: tabLabel('kasl.review.access.tab.logins', LOGIN_ANOMALIES),
              panel: lists([
                section({
                  id: 'off-hours',
                  title: t(ANOMALY_LABEL.OFF_HOURS_LOGIN),
                  rows: data.offHoursLogins,
                  name: (row) => `${admin(row.adminName, row.adminId)} ${at(row.occurredAt)}`,
                  columns: [
                    {
                      id: 'at',
                      nowrap: true,
                      header: t('kasl.audit.column.at'),
                      cell: (row) => at(row.occurredAt),
                    },
                    {
                      id: 'admin',
                      header: t('kasl.review.column.admin'),
                      cell: (row) => admin(row.adminName, row.adminId),
                    },
                    ipColumn(),
                  ],
                }),
                section({
                  id: 'failures',
                  title: t(ANOMALY_LABEL.REPEATED_FAILURE),
                  rows: data.repeatedFailures,
                  name: (row) => `${row.ip} ${day(row.date)}`,
                  ip: (row) => row.ip,
                  columns: [
                    {
                      id: 'date',
                      nowrap: true,
                      header: t('kasl.review.column.date'),
                      cell: (row) => day(row.date),
                    },
                    ipColumn(),
                    {
                      id: 'failures',
                      nowrap: true,
                      align: 'end',
                      header: t('kasl.review.column.failures'),
                      cell: (row) => count(row.failures),
                    },
                  ],
                }),
                section({
                  id: 'new-ips',
                  title: t(ANOMALY_LABEL.NEW_IP),
                  rows: data.newIps,
                  name: (row) => `${row.adminName} ${row.ip}`,
                  ip: (row) => row.ip,
                  columns: [
                    {
                      id: 'at',
                      nowrap: true,
                      header: t('kasl.review.column.firstSeenAt'),
                      cell: (row) => at(row.firstSeenAt),
                    },
                    {
                      id: 'admin',
                      header: t('kasl.review.column.admin'),
                      cell: (row) => row.adminName,
                    },
                    ipColumn(),
                  ],
                }),
                section({
                  id: 'foreign-ips',
                  title: t(ANOMALY_LABEL.FOREIGN_IP),
                  rows: data.foreignIps,
                  name: (row) => row.ip,
                  ip: (row) => row.ip,
                  columns: [
                    ipColumn(),
                    {
                      id: 'logins',
                      nowrap: true,
                      align: 'end',
                      header: t('kasl.review.column.logins'),
                      cell: (row) => count(row.logins),
                    },
                    {
                      id: 'failures',
                      nowrap: true,
                      align: 'end',
                      header: t('kasl.review.column.failures'),
                      cell: (row) => count(row.failures),
                    },
                    {
                      id: 'last',
                      nowrap: true,
                      header: t('kasl.review.column.lastSeenAt'),
                      cell: (row) => at(row.lastSeenAt),
                    },
                  ],
                }),
                section({
                  id: 'passkey',
                  title: t(ANOMALY_LABEL.PASSKEY_ANOMALY),
                  rows: data.passkeyAnomalies,
                  name: (row) => `${admin(row.adminName, row.adminId)} ${at(row.occurredAt)}`,
                  columns: [
                    {
                      id: 'at',
                      nowrap: true,
                      header: t('kasl.audit.column.at'),
                      cell: (row) => at(row.occurredAt),
                    },
                    {
                      id: 'admin',
                      header: t('kasl.review.column.admin'),
                      cell: (row) => admin(row.adminName, row.adminId),
                    },
                  ],
                }),
              ]),
            },
            {
              id: TAB.personalData,
              label: tabLabel('kasl.review.access.tab.personalData', PERSONAL_DATA_ANOMALIES),
              panel: lists([
                section({
                  id: 'off-hours-personal-data',
                  title: t(ANOMALY_LABEL.OFF_HOURS_PERSONAL_DATA),
                  rows: data.offHoursPersonalData,
                  name: (row) => `${admin(row.adminName, row.adminId)} ${at(row.occurredAt)}`,
                  columns: [
                    {
                      id: 'at',
                      nowrap: true,
                      header: t('kasl.audit.column.at'),
                      cell: (row) => at(row.occurredAt),
                    },
                    {
                      id: 'admin',
                      header: t('kasl.review.column.admin'),
                      cell: (row) => admin(row.adminName, row.adminId),
                    },
                    {
                      id: 'action',
                      header: t('kasl.audit.column.action'),
                      cell: (row) =>
                        t(
                          PERSONAL_DATA_ACTION_LABEL[row.action] ?? 'kasl.review.personalData.view',
                        ),
                    },
                    {
                      id: 'menu',
                      header: t('kasl.review.column.menu'),
                      cell: (row) => menuName(row.menu),
                    },
                    {
                      id: 'subjects',
                      nowrap: true,
                      align: 'end',
                      header: t('kasl.review.column.subjects'),
                      cell: (row) => t('kasl.review.access.count.people', { count: row.subjects }),
                    },
                    ipColumn(),
                    {
                      id: 'check',
                      header: t('kasl.auditCheck.column'),
                      cell: (row) => (
                        <LinkButton
                          size="sm"
                          to={offHoursRecordPath(row)}
                          aria-label={t('kasl.review.access.offHoursPersonalData.open', {
                            id: row.auditLogId,
                          })}
                        >
                          {t('kasl.review.access.offHoursPersonalData.openShort')}
                        </LinkButton>
                      ),
                    },
                  ],
                }),
                section({
                  id: 'bulk',
                  title: t(ANOMALY_LABEL.BULK_VIEW),
                  rows: data.bulkViews,
                  name: (row) => `${admin(row.adminName, row.adminId)} ${day(row.date)}`,
                  columns: [
                    {
                      id: 'date',
                      nowrap: true,
                      header: t('kasl.review.column.date'),
                      cell: (row) => day(row.date),
                    },
                    {
                      id: 'admin',
                      header: t('kasl.review.column.admin'),
                      cell: (row) => admin(row.adminName, row.adminId),
                    },
                    {
                      id: 'subjects',
                      nowrap: true,
                      align: 'end',
                      header: t('kasl.review.access.bulkView.subjects'),
                      cell: (row) => count(row.subjects),
                    },
                    {
                      id: 'requests',
                      nowrap: true,
                      align: 'end',
                      header: t('kasl.review.column.requests'),
                      cell: (row) => count(row.requests),
                    },
                  ],
                }),
                section({
                  id: 'exports',
                  title: t(ANOMALY_LABEL.PERSONAL_DATA_EXPORT),
                  rows: data.exports,
                  name: (row) => `${admin(row.adminName, row.adminId)} ${at(row.occurredAt)}`,
                  columns: [
                    {
                      id: 'at',
                      nowrap: true,
                      header: t('kasl.audit.column.at'),
                      cell: (row) => at(row.occurredAt),
                    },
                    {
                      id: 'admin',
                      header: t('kasl.review.column.admin'),
                      cell: (row) => admin(row.adminName, row.adminId),
                    },
                    {
                      id: 'menu',
                      header: t('kasl.review.column.menu'),
                      cell: (row) => menuName(row.menu),
                    },
                    {
                      id: 'reason',
                      header: t('kasl.audit.column.reason'),
                      cell: (row) => row.reason ?? none,
                    },
                    {
                      id: 'subjects',
                      nowrap: true,
                      align: 'end',
                      header: t('kasl.review.column.subjects'),
                      cell: (row) => t('kasl.review.access.count.people', { count: row.subjects }),
                    },
                  ],
                }),
              ]),
            },
            {
              id: TAB.ips,
              label: t('kasl.review.access.tab.ips'),
              panel: lists([
                section({
                  id: 'by-ip',
                  title: t('kasl.review.access.loginsByIp'),
                  rows: data.loginsByIp,
                  name: (row) => row.ip,
                  ip: (row) => row.ip,
                  columns: [
                    ipColumn(),
                    {
                      id: 'domestic',
                      nowrap: true,
                      header: t('kasl.review.column.domestic'),
                      cell: (row) =>
                        row.domestic === null
                          ? t('kasl.review.domestic.unknown')
                          : row.domestic
                            ? t('kasl.review.domestic.yes')
                            : t('kasl.review.domestic.no'),
                    },
                    {
                      id: 'logins',
                      nowrap: true,
                      align: 'end',
                      header: t('kasl.review.column.logins'),
                      cell: (row) => count(row.logins),
                    },
                    {
                      id: 'failures',
                      nowrap: true,
                      align: 'end',
                      header: t('kasl.review.column.failures'),
                      cell: (row) => count(row.failures),
                    },
                    {
                      id: 'accounts',
                      nowrap: true,
                      align: 'end',
                      header: t('kasl.review.column.accounts'),
                      cell: (row) =>
                        t('kasl.review.access.count.accounts', { count: row.accounts }),
                    },
                    {
                      id: 'last',
                      nowrap: true,
                      header: t('kasl.review.column.lastSeenAt'),
                      cell: (row) => at(row.lastSeenAt),
                    },
                  ],
                }),
                section({
                  id: 'blocked',
                  title: t('kasl.review.access.blocked', { count: data.blockedAccessCount }),
                  help: t('kasl.review.access.blocked.help'),
                  rows: data.blockedAccesses,
                  name: (row) => `${row.ip ?? none} ${at(row.occurredAt)}`,
                  columns: [
                    {
                      id: 'at',
                      nowrap: true,
                      header: t('kasl.audit.column.at'),
                      cell: (row) => at(row.occurredAt),
                    },
                    ipColumn(),
                    {
                      id: 'area',
                      nowrap: true,
                      header: t('kasl.review.column.area'),
                      cell: (row) =>
                        t(row.adminArea ? 'kasl.access.scope.admin' : 'kasl.access.scope.site'),
                    },
                  ],
                }),
              ]),
            },
            {
              id: TAB.records,
              label: t('kasl.review.access.tab.records'),
              panel: recordList,
            },
          ]}
        />
      )}

      {blocking !== null && (
        <BlockIpDialog
          ip={blocking}
          onClose={() => {
            setBlocking(null);
          }}
          onBlock={async (request) => {
            await accessApi.addRule(request);
            await Promise.all([
              queryClient.invalidateQueries({ queryKey: [ACCESS_RULES_URL] }),
              queryClient.invalidateQueries({ queryKey: [ACCESS_SUMMARY_URL] }),
            ]);
          }}
        />
      )}
    </>
  );
}

/**
 * 근무 시간 외 개인정보 열람 한 건을 감사 로그에서 여는 주소: 그날, 그 관리자, 그 작업의 근무 시간 외 기록.
 * 감사 로그의 [자세히]에서 확인 결과를 적는다.
 */
function offHoursRecordPath(row: {
  occurredAt: string;
  adminId: number | null;
  action: string;
}): string {
  const day = isoDate(row.occurredAt);
  const params = new URLSearchParams({ from: day, to: day, action: row.action, offHours: 'true' });
  if (row.adminId !== null) {
    params.set('actorType', 'ADMIN');
    params.set('actorId', String(row.adminId));
  }
  return `${AUDIT_LOGS_PATH}?${params.toString()}`;
}

/** 개인정보 열람 기록의 작업 이름 */
const PERSONAL_DATA_ACTION_LABEL: Readonly<
  Record<
    string,
    | 'kasl.review.personalData.list'
    | 'kasl.review.personalData.view'
    | 'kasl.review.personalData.export'
  >
> = {
  'personal-data.list': 'kasl.review.personalData.list',
  'personal-data.view': 'kasl.review.personalData.view',
  'personal-data.export': 'kasl.review.personalData.export',
};

interface ReviewSectionProps<Row> {
  config: Section<Row>;
  /** 서버가 목록 하나에 담는 최대 건수 */
  listLimit: number;
  /** [이 IP 차단]을 누를 때 */
  onBlock: (ip: string) => void;
}

/** 이상 징후 목록 하나. 표마다 쪽을 따로 나눈다(기본 20행) */
function ReviewSection<Row>({ config, listLimit, onBlock }: ReviewSectionProps<Row>) {
  const t = useKaslAdminT();
  const paging = usePagingState();
  const { ip } = config;
  const none = t('kasl.audit.none');
  const paged = pageOf(paging, config.rows);
  const summary = [
    ...(config.help === undefined ? [] : [config.help]),
    ...(config.rows.length >= listLimit
      ? [t('kasl.review.access.limited', { limit: listLimit })]
      : []),
  ].join(' ');
  return (
    <section aria-label={config.title} className="mb-8">
      <DataTable
        caption={config.title}
        {...(summary === '' ? {} : { summary })}
        columns={
          ip === undefined
            ? config.columns
            : [
                ...config.columns,
                {
                  id: 'block',
                  header: t('kasl.review.access.block.column'),
                  cell: (row: Row) => {
                    const target = ip(row);
                    if (target === null) return none;
                    return (
                      <Button
                        size="sm"
                        aria-label={t('kasl.review.access.block.of', { ip: target })}
                        onClick={() => {
                          onBlock(target);
                        }}
                      >
                        {t('kasl.review.access.block.action')}
                      </Button>
                    );
                  },
                },
              ]
        }
        rows={paged.rows}
        pagination={paged.pagination}
        getRowId={(row) => `${config.id}:${config.rows.indexOf(row)}`}
        getRowName={config.name}
      />
    </section>
  );
}

interface BlockIpDialogProps {
  /** 차단할 IP */
  ip: string;
  onClose: () => void;
  onBlock: (request: {
    kind: 'BLOCK';
    range: string;
    scope: IpRuleScope;
    expiresAt?: string;
    reason: string;
  }) => Promise<void>;
}

/**
 * [이 IP 차단] 대화상자: 적용 범위, 만료일(선택), 사유(필수)를 받아 차단 규칙을 넣는다.
 * 차단할 IP를 선택한 동안만 그린다: 닫으면 입력한 값도 사라진다.
 * 실패하면(지금 접속한 IP가 막히는 차단 409 등) 대화상자와 입력을 그대로 두고 서버의 글을 보인다.
 */
function BlockIpDialog({ ip, onClose, onBlock }: BlockIpDialogProps) {
  const t = useKaslAdminT();
  const reasonHelp = useReasonHelp();
  const notify = useNotify();
  const [scope, setScope] = useState<string>('ADMIN');
  const [until, setUntil] = useState('');
  const [untilMode, setUntilMode] = useState<OptionalDateMode>('none');
  const [reason, setReason] = useState('');
  const [errors, setErrors] = useFieldErrors<{ reason?: string; expiresAt?: string }>({
    reason,
    expiresAt: `${untilMode} ${until}`,
  });
  const [failure, setFailure] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const reasonRef = useRef<HTMLTextAreaElement>(null);
  const untilRef = useRef<HTMLInputElement>(null);
  useUnsavedInput(reason !== '' || until !== '' || untilMode !== 'none' || scope !== 'ADMIN');

  const guard = useCloseGuard(busy, onClose);

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const effectiveUntil = untilMode === 'date' ? until : '';
    const found: { reason?: string; expiresAt?: string } = {};
    if (reason.trim() === '') found.reason = t('kasl.reason.required');
    if (untilMode === 'date' && until === '') {
      found.expiresAt = t('kasl.access.field.until.missing');
    }
    if (found.reason !== undefined || found.expiresAt !== undefined) {
      setErrors(found);
      const target = found.reason !== undefined ? reasonRef.current : untilRef.current;
      if (target !== null) focusByCode(target);
      return;
    }
    setErrors({});
    setFailure(null);
    setBusy(true);
    onBlock({
      kind: 'BLOCK',
      range: ip,
      scope: scope as IpRuleScope,
      // 만료일은 한국 시간으로 그날의 끝까지다
      ...(effectiveUntil === '' ? {} : { expiresAt: kstDayStart(effectiveUntil, 1) }),
      reason: reason.trim(),
    }).then(
      () => {
        onClose();
        notify(t('kasl.review.access.block.done', { ip }));
      },
      (error: unknown) => {
        setBusy(false);
        const fields = fieldErrorsFromApi<{ reason: string; expiresAt: string }>(error);
        if (fields?.expiresAt !== undefined || fields?.reason !== undefined) {
          setErrors(fields);
          const target = fields.expiresAt !== undefined ? untilRef.current : reasonRef.current;
          if (target !== null) focusByCode(target);
          return;
        }
        if (hasProblemCode(error, SELF_LOCKOUT) || isApiError(error, 'conflict')) {
          setFailure(error.detail ?? t('kasl.manage.conflict'));
          return;
        }
        const described = describeManageError(error, t);
        setFailure(described?.message ?? null);
      },
    );
  };

  return (
    <AdminDialog
      open
      title={t('kasl.review.access.block.title')}
      description={t('kasl.review.access.block.body', { ip })}
      initialFocus={reasonRef}
      onClose={guard.close}
      closeGuard={guard}
      footer={
        <>
          <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button
            type="submit"
            form="kasl-block-ip"
            variant="danger"
            aria-disabled={busy ? true : undefined}
          >
            {t('kasl.review.access.block.action')}
          </Button>
        </>
      }
    >
      <AdminForm id="kasl-block-ip" onSubmit={submit}>
        <TextAreaField
          label={t('kasl.reason.label')}
          help={reasonHelp(t('kasl.reason.example.ipBlock'))}
          required
          rows={3}
          maxLength={500}
          value={reason}
          error={errors.reason}
          inputRef={reasonRef}
          onChange={setReason}
        />
        <SelectField
          label={t('kasl.access.field.scope')}
          help={t('kasl.access.field.scope.help')}
          value={scope}
          onChange={setScope}
          options={[
            { value: 'ADMIN', label: t('kasl.access.scope.admin') },
            { value: 'SITE', label: t('kasl.access.scope.site') },
          ]}
        />
        <OptionalDateField
          name="kasl-block-ip-until"
          label={t('kasl.access.field.until.mode')}
          noneLabel={t('kasl.access.field.until.none')}
          dateLabel={t('kasl.access.field.until.date')}
          dateFieldLabel={t('kasl.access.field.until')}
          dateHelp={t('kasl.access.field.until.help')}
          mode={untilMode}
          onModeChange={setUntilMode}
          date={until}
          onDateChange={setUntil}
          error={errors.expiresAt}
          dateRef={untilRef}
        />
      </AdminForm>
      <p role="status">{busy ? t('kasl.content.working') : ''}</p>
      {failure !== null && <ErrorText role="alert">{failure}</ErrorText>}
    </AdminDialog>
  );
}
