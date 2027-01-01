import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type ReactNode, type SyntheticEvent, useRef, useState } from 'react';
import { useNavigate, useParams, useSearchParams } from 'react-router';
import { isApiError, isConflict } from '../../api/errors.ts';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { useFocusAfterRender, useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import { sameValues } from '../../headless/unsaved.tsx';
import { formatDate, formatDateTime, formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { HelpParagraph } from '../../ui/form.tsx';
import { CloseGuardConfirm, ConfirmDialog, useCloseGuard } from '../AdminDialog.tsx';
import { AdminForm } from '../AdminForm.tsx';
import { Button, LinkButton, TextLink } from '../Button.tsx';
import { useLeaveGuard } from '../content/edit.tsx';
import { DataTable } from '../DataTable.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { describeManageError, reloadedResultsShown, useManageAction } from '../manage/actions.ts';
import { REAUTH_QUERY } from '../manage/manage-api.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice, useNotify } from '../Notice.tsx';
import { paginationOf, usePagingState } from '../paging.ts';
import { BackLink, PageHeader, type ParentPage, WhenSettled } from '../parts.tsx';
import { Clock, type ClockState, QueryFailed, Row, Section } from '../privacy/incident-parts.tsx';
import {
  PRIVACY_INCIDENTS_PATH,
  type PrivacyIncident,
  intrusionLinkable,
  privacyIncidentFromIntrusionPath,
  privacyIncidentPath,
  privacyIncidentUrl,
  usePrivacyIncidentsApi,
} from '../privacy/incidents-api.ts';
import { type ProviderFacts, useSiteLegalFacts } from '../privacy/provider-facts.ts';
import { ProviderConflictNotice } from '../privacy/ProviderConflictNotice.tsx';
import { ReportPlace, ReportSiteLink } from '../privacy/ReportPlace.tsx';
import { refreshLinkedIncidents } from '../privacy/refresh-incidents.ts';
import { StatusBadge } from '../StatusBadge.tsx';
import {
  INTRUSION_INCIDENT_NEW_PATH,
  INTRUSION_INCIDENT_PROFILE_URL,
  INTRUSION_INCIDENTS_PATH,
  type IntrusionIncident,
  type IntrusionRules,
  intrusionIncidentPath,
  intrusionIncidentUrl,
  intrusionIncidentsUrl,
  reliefOverdue,
  useIntrusionIncidentsApi,
} from './intrusion-api.ts';
import {
  IntrusionFields,
  type IntrusionFormValues,
  NoticeGuide,
  emptyIntrusionValues,
  intrusionErrorsFrom,
  intrusionFormValues,
  readIntrusion,
  useIntrusionErrors,
  useIntrusionFieldRefs,
  valuesFromPrivacyIncident,
} from './IntrusionForm.tsx';

/*
 * 침해사고 기록 (`/intrusion-incidents`, 최고관리자 전용 + 재인증, 정보통신망법 제48조의3·제48조의4·제48조의10).
 * 신고(24시간), 이용자 통지(지체 없이), 피해구제 사항 제출(신고한 날부터 14일)을 사고 하나에 기록한다.
 * 목록 → 등록 → 상세(기한, 기록 수정, 유출 사고와 연결, 종결)의 순서다.
 */

const HOUR = 3_600_000;

/** 신고 기한까지 남은 시간(시간 단위로 내린다) */
const hoursLeft = (deadline: string, now: number) =>
  Math.floor((Date.parse(deadline) - now) / HOUR);

function useIntrusionRules() {
  const api = useIntrusionIncidentsApi();
  return useQuery({
    queryKey: apiKey(INTRUSION_INCIDENT_PROFILE_URL),
    queryFn: ({ signal }) => api.profile(signal),
    ...REAUTH_QUERY,
  });
}

/** 변경된 사고를 넣고 목록, 이어진 유출 사고, 대시보드 알림을 새로 고친다 */
function useIntrusionSaved() {
  const queryClient = useQueryClient();
  return async (updated: IntrusionIncident) => {
    queryClient.setQueryData(apiKey(intrusionIncidentUrl(updated.id)), updated);
    await refreshLinkedIncidents(queryClient, 'none');
  };
}

function IntrusionStatusBadge({ status }: { status: IntrusionIncident['status'] }) {
  const t = useKaslAdminT();
  return (
    <StatusBadge tone={status === 'OPEN' ? 'warning' : 'neutral'}>
      {t(`kasl.privacyIncidents.status.${status}`)}
    </StatusBadge>
  );
}

/** 침해사고의 뜻, 유출 사고와의 관계, 신고할 곳, 개인정보를 입력하지 않는 것, 자동 파기. 늘 보인다 */
function Guidance({ facts, rules }: { facts: ProviderFacts; rules: IntrusionRules }) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  return (
    <div className="mb-6 flex flex-col gap-3" data-kasl-intrusion-guidance="">
      <ProviderConflictNotice conflict={facts.providerConflict} />
      <HelpParagraph
        subject={t('kasl.intrusionIncidents.scope.subject')}
        basis={lawBasis(
          'networkAct',
          t('kasl.intrusionIncidents.scope.basis.article'),
          t('kasl.intrusionIncidents.scope.basis.summary'),
        )}
      >
        {t('kasl.intrusionIncidents.scope')}
      </HelpParagraph>
      <p>
        {t('kasl.intrusionIncidents.scope.privacy')}{' '}
        <TextLink to={PRIVACY_INCIDENTS_PATH}>
          {t('kasl.intrusionIncidents.scope.privacy.link')}
        </TextLink>
      </p>
      <ReportPlace kind="intrusion" />
      <p>{t('kasl.intrusionIncidents.noPersonalData')}</p>
      <HelpParagraph
        subject={t('kasl.intrusionIncidents.title')}
        moreHelp={t('kasl.intrusionIncidents.retention.more')}
      >
        {t('kasl.intrusionIncidents.retention', { years: rules.retentionYears })}
      </HelpParagraph>
    </div>
  );
}

/** 목록의 신고 열: 아직 안 했으면 남은 시간을 글자로 보인다 */
function ReportCell({ incident, now }: { incident: IntrusionIncident; now: number }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  if (incident.values.reportStatus !== 'PENDING') {
    return t(`kasl.privacyIncidents.intrusionStatus.${incident.values.reportStatus}`);
  }
  const hours = hoursLeft(incident.reportDeadline, now);
  return hours < 0 ? (
    <StatusBadge tone="danger">{t('kasl.intrusionIncidents.list.report.overdue')}</StatusBadge>
  ) : (
    <StatusBadge tone="warning">
      {hours === 0
        ? t('kasl.intrusionIncidents.list.report.soon')
        : t('kasl.intrusionIncidents.list.report.pending', { hours: formatNumber(hours, locale) })}
    </StatusBadge>
  );
}

function NoticeCell({ incident }: { incident: IntrusionIncident }) {
  const t = useKaslAdminT();
  const { userNoticeStatus: status } = incident.values;
  return status === 'PENDING' && incident.noticeTargets.length > 0 ? (
    <StatusBadge tone="warning">{t('kasl.intrusionIncidents.list.notice.pending')}</StatusBadge>
  ) : (
    t(`kasl.intrusionIncidents.noticeStatus.${status}`)
  );
}

function ReliefCell({ incident, now }: { incident: IntrusionIncident; now: number }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const { reliefDeadline: deadline } = incident;
  const { reliefStatus: status, reportStatus } = incident.values;
  if (status === null) {
    return t(
      reportStatus === 'PENDING'
        ? 'kasl.intrusionIncidents.reliefStatus.PENDING'
        : 'kasl.intrusionIncidents.list.relief.none',
    );
  }
  if (status !== 'PENDING' || deadline === null) {
    return t(`kasl.intrusionIncidents.reliefStatus.${status}`);
  }
  return reliefOverdue(deadline, now) ? (
    <StatusBadge tone="danger">{t('kasl.intrusionIncidents.list.relief.overdue')}</StatusBadge>
  ) : (
    <StatusBadge tone="warning">
      {t('kasl.intrusionIncidents.list.relief.pending', { date: formatDate(deadline, locale) })}
    </StatusBadge>
  );
}

/** 침해사고 목록 (`/intrusion-incidents`) */
export function IntrusionIncidentListPage() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useIntrusionIncidentsApi();
  const paging = usePagingState();
  const facts = useSiteLegalFacts();
  const rules = useIntrusionRules();
  const [now] = useState(() => Date.now());
  const incidents = useQuery({
    queryKey: apiKey(intrusionIncidentsUrl(paging.page, paging.size)),
    queryFn: ({ signal }) => api.list(paging.page, paging.size, signal),
    placeholderData: (previous) => previous,
    ...REAUTH_QUERY,
  });
  const loading = incidents.isPending || rules.isPending || facts === null;
  const settled = useFirstLoadsSettled(!loading);
  if (loading) return <WhenSettled settled={false} />;
  if (isLoadFailed(incidents) || isLoadFailed(rules)) {
    return (
      <QueryFailed
        title={t('kasl.intrusionIncidents.title')}
        error={incidents.error ?? rules.error}
        onRetry={() => {
          void incidents.refetch();
          void rules.refetch();
        }}
      />
    );
  }
  const data = incidents.data;
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={t('kasl.intrusionIncidents.title')}
        description={t('kasl.intrusionIncidents.description')}
        actions={
          <LinkButton to={INTRUSION_INCIDENT_NEW_PATH} variant="primary">
            {t('kasl.intrusionIncidents.new')}
          </LinkButton>
        }
      />
      <Guidance facts={facts} rules={rules.data} />
      <DataTable
        busy={incidents.isPlaceholderData}
        caption={t('kasl.intrusionIncidents.list.caption')}
        summary={t('kasl.intrusionIncidents.list.summary', { total: data.totalItems })}
        empty={t('kasl.intrusionIncidents.list.empty')}
        columns={[
          {
            id: 'title',
            header: t('kasl.intrusionIncidents.field.title'),
            rowHeader: true,
            cell: (incident) => (
              <TextLink to={intrusionIncidentPath(incident.id)}>{incident.values.title}</TextLink>
            ),
          },
          {
            id: 'knownAt',
            nowrap: true,
            header: t('kasl.intrusionIncidents.field.knownAt'),
            cell: (incident) => formatDateTime(incident.values.knownAt, locale),
          },
          {
            id: 'status',
            nowrap: true,
            header: t('kasl.privacyIncidents.field.status'),
            cell: (incident) => <IntrusionStatusBadge status={incident.status} />,
          },
          {
            id: 'report',
            nowrap: true,
            header: t('kasl.intrusionIncidents.field.reportStatus'),
            cell: (incident) => <ReportCell incident={incident} now={now} />,
          },
          {
            id: 'notice',
            nowrap: true,
            header: t('kasl.intrusionIncidents.field.userNoticeStatus'),
            cell: (incident) => <NoticeCell incident={incident} />,
          },
          {
            id: 'relief',
            header: t('kasl.intrusionIncidents.field.reliefStatus'),
            cell: (incident) => <ReliefCell incident={incident} now={now} />,
          },
        ]}
        rows={data.items}
        getRowId={(incident) => String(incident.id)}
        getRowName={(incident) => incident.values.title}
        pagination={paginationOf(paging, data)}
      />
    </WhenSettled>
  );
}

const useBack = (): ParentPage => {
  const t = useKaslAdminT();
  return { to: INTRUSION_INCIDENTS_PATH, label: t('kasl.intrusionIncidents.title') };
};

/** 침해사고 등록 (`/intrusion-incidents/new`). `?privacy=<유출 사고>`면 그 사고의 값을 채우고, 등록하면 둘을 연결한다 */
export function IntrusionIncidentNewPage() {
  const t = useKaslAdminT();
  const privacyApi = usePrivacyIncidentsApi();
  const facts = useSiteLegalFacts();
  const rules = useIntrusionRules();
  const back = useBack();
  const [params] = useSearchParams();
  const from = Number(params.get('privacy') ?? '0');
  const privacyId = Number.isSafeInteger(from) && from > 0 ? from : null;
  const source = useQuery({
    queryKey: apiKey(privacyIncidentUrl(privacyId ?? 0)),
    queryFn: ({ signal }) => privacyApi.get(privacyId ?? 0, signal),
    enabled: privacyId !== null,
    ...REAUTH_QUERY,
  });
  const loading = facts === null || rules.isPending || (privacyId !== null && source.isPending);
  if (loading) return <WhenSettled settled={false} />;
  if (isLoadFailed(rules) || (privacyId !== null && isLoadFailed(source))) {
    return (
      <QueryFailed
        title={t('kasl.intrusionIncidents.new')}
        error={rules.error ?? source.error}
        onRetry={() => {
          void rules.refetch();
          if (privacyId !== null) void source.refetch();
        }}
      />
    );
  }
  const incident = source.data ?? null;
  return (
    <>
      <PageHeader
        title={t('kasl.intrusionIncidents.new')}
        description={t('kasl.intrusionIncidents.new.description')}
        parent={back}
      />
      {incident !== null && !intrusionLinkable(incident) ? (
        <Notice
          tone="warning"
          title={t('kasl.intrusionIncidents.new.fromPrivacy.unavailable.title')}
          actions={
            <LinkButton to={privacyIncidentPath(incident.id)}>
              {t('kasl.intrusionIncidents.new.fromPrivacy.back')}
            </LinkButton>
          }
        >
          {t('kasl.intrusionIncidents.new.fromPrivacy.unavailable.body')}
        </Notice>
      ) : (
        <IntrusionOpenForm
          facts={facts}
          rules={rules.data}
          source={incident}
          reloadSource={() => source.refetch()}
        />
      )}
    </>
  );
}

function IntrusionOpenForm({
  facts,
  rules,
  source,
  reloadSource,
}: {
  facts: ProviderFacts;
  rules: IntrusionRules;
  /** 값을 가져온 유출 사고 */
  source: PrivacyIncident | null;
  reloadSource: () => Promise<unknown>;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useIntrusionIncidentsApi();
  const notify = useNotify();
  const navigate = useNavigate();
  const saved = useIntrusionSaved();
  const refs = useIntrusionFieldRefs();
  const [initial] = useState<IntrusionFormValues>(() =>
    source === null ? emptyIntrusionValues() : valuesFromPrivacyIncident(source),
  );
  const [values, setValues] = useState(initial);
  const leave = useLeaveGuard(!sameValues(values, initial));
  const [errors, setErrors] = useIntrusionErrors(values);
  const [failure, setFailure] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    setFailure(null);
    const read = readIntrusion(values, t, {
      rules,
      now: Date.now(),
      date: (day) => formatDate(day, locale),
    });
    if ('errors' in read) {
      setErrors(read.errors);
      refs.focusFirst(read.errors);
      return;
    }
    setErrors({});
    setBusy(true);
    api
      .open(read.request, source === null ? null : { id: source.id, version: source.version })
      .then(
        async (created) => {
          await saved(created);
          notify(t('kasl.intrusionIncidents.opened'), { keepOnNavigate: true });
          leave.allowNext();
          await navigate(intrusionIncidentPath(created.id));
        },
        async (error: unknown) => {
          if (isApiError(error, 'validation')) {
            const { errors: found, rest } = intrusionErrorsFrom(error.fieldErrors);
            setErrors(found);
            if (Object.keys(found).length > 0) refs.focusFirst(found);
            else setFailure(rest[0]?.message ?? null);
            return;
          }
          const reloaded = isConflict(error) && source !== null;
          if (reloaded) {
            await reloadSource();
            await reloadedResultsShown();
          }
          setFailure(describeManageError(error, t, { reloaded })?.message ?? null);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <>
      <Guidance facts={{ ...facts, providerConflict: null }} rules={rules} />
      <div className="mb-6 flex flex-col gap-4">
        <Notice tone="info" title={t('kasl.intrusionIncidents.new.guide.title')}>
          {t('kasl.intrusionIncidents.new.guide.body')}
        </Notice>
        {source !== null && (
          <div data-kasl-intrusion-from-privacy={source.id}>
            <Notice tone="info" title={t('kasl.intrusionIncidents.new.fromPrivacy.title')}>
              {t('kasl.intrusionIncidents.new.fromPrivacy.body', { title: source.title })}
            </Notice>
          </div>
        )}
      </div>
      <AdminForm onSubmit={submit}>
        <IntrusionFields
          values={values}
          errors={errors}
          refs={refs}
          facts={facts}
          rules={rules}
          starting
          onChange={setValues}
        />
        {failure !== null && (
          <div role="alert">
            <Notice tone="danger">{failure}</Notice>
          </div>
        )}
        <div>
          <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
            {t('kasl.intrusionIncidents.open.action')}
          </Button>
        </div>
        <p role="status">{busy ? t('kasl.content.working') : ''}</p>
      </AdminForm>
      {leave.dialog}
    </>
  );
}

/** 해야 할 일 셋: 신고(24시간), 이용자 통지(기한 수치 없음, 경과 시간만), 피해구제 사항 제출(신고한 날부터 14일이나 연장받은 날) */
function IntrusionClocks({
  incident,
  facts,
  rules,
  now,
}: {
  incident: IntrusionIncident;
  facts: ProviderFacts;
  rules: IntrusionRules;
  now: number;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const lawBasis = useLawBasis();
  const { values } = incident;
  const open = incident.status === 'OPEN';
  const voluntary = t('kasl.privacyIncidents.intrusion.voluntary.short');
  const at = (instant: string) => formatDateTime(instant, locale);

  const reportHours = hoursLeft(incident.reportDeadline, now);
  const reportPending = values.reportStatus === 'PENDING';
  const reportedLate =
    values.reportedAt !== null &&
    Date.parse(values.reportedAt) > Date.parse(incident.reportDeadline);
  const reportState: ClockState = reportPending
    ? reportHours < 0
      ? 'overdue'
      : 'pending'
    : values.reportStatus === 'REPORTED'
      ? reportedLate
        ? 'late'
        : 'done'
      : 'recorded';
  const reportText = reportPending
    ? t(
        reportHours < 0
          ? 'kasl.intrusionIncidents.clock.report.overdue'
          : 'kasl.intrusionIncidents.clock.report.pending',
      )
    : values.reportedAt === null
      ? t(`kasl.privacyIncidents.intrusionStatus.${values.reportStatus}`)
      : t(
          reportedLate
            ? 'kasl.intrusionIncidents.clock.report.late'
            : 'kasl.intrusionIncidents.clock.report.done',
          { at: at(values.reportedAt) },
        );
  const reportExtra = [
    ...(reportPending && reportHours >= 0
      ? [
          reportHours === 0
            ? t('kasl.intrusionIncidents.clock.report.soon')
            : t('kasl.intrusionIncidents.clock.report.remaining', {
                hours: formatNumber(reportHours, locale),
              }),
        ]
      : []),
    ...(facts.provider ? [] : [voluntary]),
  ];

  const noticePending = values.userNoticeStatus === 'PENDING';
  const target = incident.noticeTargets.length > 0;
  const noticeText = noticePending
    ? t(
        target
          ? 'kasl.intrusionIncidents.clock.notice.pending'
          : 'kasl.intrusionIncidents.clock.notice.none',
      )
    : values.userNoticedAt === null
      ? t(`kasl.intrusionIncidents.noticeStatus.${values.userNoticeStatus}`)
      : t('kasl.intrusionIncidents.clock.notice.done', { at: at(values.userNoticedAt) });
  const noticeExtra = [
    ...(target
      ? incident.noticeTargets.map((reason) =>
          t(`kasl.intrusionIncidents.notice.target.${reason}`, {
            hours: rules.noticeMinOutageHours,
          }),
        )
      : []),
    ...(noticePending && target && open
      ? [
          t('kasl.intrusionIncidents.clock.notice.elapsed', {
            hours: formatNumber(
              Math.max(0, Math.floor((now - Date.parse(values.knownAt)) / HOUR)),
              locale,
            ),
          }),
        ]
      : []),
  ];

  const relief = values.reliefStatus;
  const due = incident.reliefDeadline;
  const submittedLate =
    values.reliefSubmittedOn !== null && due !== null && values.reliefSubmittedOn > due;
  const reliefState: ClockState =
    relief === 'PENDING'
      ? due !== null && reliefOverdue(due, now)
        ? 'overdue'
        : 'pending'
      : relief === 'SUBMITTED'
        ? submittedLate
          ? 'late'
          : 'done'
        : 'recorded';
  const reliefText =
    relief === null
      ? values.reportStatus === 'PENDING'
        ? t('kasl.intrusionIncidents.clock.relief.before', { days: rules.reliefDeadlineDays })
        : t('kasl.intrusionIncidents.clock.relief.notApplicable')
      : relief === 'PENDING'
        ? t(
            reliefState === 'overdue'
              ? 'kasl.intrusionIncidents.clock.relief.overdue'
              : 'kasl.intrusionIncidents.clock.relief.pending',
          )
        : values.reliefSubmittedOn === null
          ? t(`kasl.intrusionIncidents.reliefStatus.${relief}`)
          : t(
              submittedLate
                ? 'kasl.intrusionIncidents.clock.relief.late'
                : 'kasl.intrusionIncidents.clock.relief.done',
              { date: formatDate(values.reliefSubmittedOn, locale) },
            );
  const reliefExtra = [
    ...(due === null
      ? []
      : [
          t(
            values.reliefExtendedUntil === null
              ? 'kasl.intrusionIncidents.clock.relief.deadline'
              : 'kasl.intrusionIncidents.clock.relief.extended',
            { date: formatDate(due, locale) },
          ),
        ]),
    ...(relief === 'PENDING' && due === null ? [t('kasl.intrusionIncidents.relief.covered')] : []),
  ];

  return (
    <section aria-labelledby="kasl-intrusion-clocks" className="mb-8">
      <h2 id="kasl-intrusion-clocks" className="mb-3 text-xl font-bold">
        {t('kasl.intrusionIncidents.clock.title')}
      </h2>
      <ul className="grid grid-cols-1 gap-4 md:grid-cols-3">
        <Clock
          id="intrusion-report"
          title={t('kasl.intrusionIncidents.report.legend')}
          basis={{
            text: t('kasl.privacyIncidents.clock.intrusion.basis'),
            info: lawBasis(
              'networkAct',
              t('kasl.privacyIncidents.clock.intrusion.basis.basis.article'),
              t('kasl.privacyIncidents.clock.intrusion.basis.basis.summary'),
            ),
          }}
          deadline={Date.parse(incident.reportDeadline)}
          state={reportState}
          status={reportText}
          {...(reportPending ? { place: <ReportSiteLink kind="intrusion" /> } : {})}
          {...(reportExtra.length === 0 ? {} : { extra: reportExtra.join(' ') })}
        />
        <Clock
          id="intrusion-notice"
          title={t('kasl.intrusionIncidents.notice.legend')}
          basis={{
            text: t(
              facts.provider
                ? 'kasl.intrusionIncidents.notice.duty'
                : 'kasl.intrusionIncidents.notice.voluntary',
            ),
            info: lawBasis(
              'networkAct',
              t('kasl.privacyIncidents.intrusion.userNotice.basis.article'),
              t('kasl.privacyIncidents.intrusion.userNotice.basis.summary'),
            ),
          }}
          deadline={null}
          state={
            noticePending
              ? target
                ? 'pending'
                : 'recorded'
              : values.userNoticeStatus === 'NOTIFIED'
                ? 'done'
                : 'recorded'
          }
          status={noticeText}
          {...(noticeExtra.length === 0 ? {} : { extra: noticeExtra.join(' ') })}
        />
        <Clock
          id="intrusion-relief"
          title={t('kasl.intrusionIncidents.relief.legend')}
          basis={{
            text: t(
              facts.provider
                ? 'kasl.privacyIncidents.intrusion.relief'
                : 'kasl.privacyIncidents.intrusion.relief.voluntary',
            ),
            info: lawBasis(
              'networkActDecree',
              t('kasl.privacyIncidents.intrusion.relief.basis.article'),
              t('kasl.privacyIncidents.intrusion.relief.basis.summary'),
            ),
          }}
          deadline={null}
          state={reliefState}
          status={reliefText}
          {...(reliefExtra.length === 0 ? {} : { extra: reliefExtra.join(' ') })}
        />
      </ul>
    </section>
  );
}

function IntrusionEditor({
  incident,
  facts,
  rules,
  onDone,
}: {
  incident: IntrusionIncident;
  facts: ProviderFacts;
  rules: IntrusionRules;
  onDone: () => void;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useIntrusionIncidentsApi();
  const notify = useNotify();
  const saved = useIntrusionSaved();
  const refs = useIntrusionFieldRefs();
  const [initial] = useState(() => intrusionFormValues(incident));
  const [values, setValues] = useState(initial);
  const [errors, setErrors] = useIntrusionErrors(values);
  const [failure, setFailure] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const guard = useCloseGuard(busy, onDone);
  const leave = useLeaveGuard(!sameValues(values, initial));

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    setFailure(null);
    const read = readIntrusion(values, t, {
      rules,
      now: Date.now(),
      date: (day) => formatDate(day, locale),
    });
    if ('errors' in read) {
      setErrors(read.errors);
      refs.focusFirst(read.errors);
      return;
    }
    setErrors({});
    setBusy(true);
    api
      .update(incident.id, read.request, incident.version)
      .then(
        async (updated) => {
          leave.allowNext();
          await saved(updated);
          onDone();
          notify(t('kasl.intrusionIncidents.saved'));
        },
        (error: unknown) => {
          if (isApiError(error, 'validation')) {
            const { errors: found, rest } = intrusionErrorsFrom(error.fieldErrors);
            setErrors(found);
            if (Object.keys(found).length > 0) refs.focusFirst(found);
            else setFailure(rest[0]?.message ?? null);
            return;
          }
          setFailure(describeManageError(error, t)?.message ?? null);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <>
      <AdminForm onSubmit={submit}>
        <IntrusionFields
          values={values}
          errors={errors}
          refs={refs}
          facts={facts}
          rules={rules}
          onChange={(next) => {
            // [지금]으로 일시를 채우는 버튼은 입력 이벤트를 내지 않는다
            guard.edited();
            setValues(next);
          }}
        />
        {failure !== null && (
          <div role="alert">
            <Notice tone="danger">{failure}</Notice>
          </div>
        )}
        <div className="flex flex-wrap gap-2">
          <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
            {t('kasl.intrusionIncidents.edit.save')}
          </Button>
          <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
        </div>
      </AdminForm>
      <CloseGuardConfirm guard={guard} />
      {leave.dialog}
    </>
  );
}

/** 사고 하나 (`/intrusion-incidents/:id`) */
export function IntrusionIncidentDetailPage() {
  const t = useKaslAdminT();
  const api = useIntrusionIncidentsApi();
  const facts = useSiteLegalFacts();
  const rules = useIntrusionRules();
  const back = useBack();
  const id = Number(useParams()['id']);
  const valid = Number.isSafeInteger(id) && id > 0;
  const incident = useQuery({
    queryKey: apiKey(intrusionIncidentUrl(id)),
    queryFn: ({ signal }) => api.get(id, signal),
    enabled: valid,
    ...REAUTH_QUERY,
  });
  if (!valid || isApiError(incident.error, 'not-found')) {
    return (
      <>
        <PageHeader
          title={t('kasl.intrusionIncidents.notFound.title')}
          description={t('kasl.intrusionIncidents.notFound.body')}
        />
        <BackLink {...back} />
      </>
    );
  }
  if (incident.isPending || rules.isPending || facts === null) {
    return <WhenSettled settled={false} />;
  }
  if (isLoadFailed(incident) || isLoadFailed(rules)) {
    return (
      <QueryFailed
        title={t('kasl.intrusionIncidents.detail.title')}
        error={incident.error ?? rules.error}
        onRetry={() => {
          void incident.refetch();
          void rules.refetch();
        }}
      />
    );
  }
  return (
    <IntrusionDetail
      key={id}
      incident={incident.data}
      facts={facts}
      rules={rules.data}
      reload={() => incident.refetch()}
    />
  );
}

function IntrusionDetail({
  incident,
  facts,
  rules,
  reload,
}: {
  incident: IntrusionIncident;
  facts: ProviderFacts;
  rules: IntrusionRules;
  reload: () => Promise<unknown>;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useIntrusionIncidentsApi();
  const saved = useIntrusionSaved();
  const back = useBack();
  const [now] = useState(() => Date.now());
  const [editing, setEditing] = useState(false);
  const [dialog, setDialog] = useState<'close' | 'reopen' | null>(null);
  // 폼을 열면 첫 입력란으로, 닫으면 연 버튼으로 초점을 옮긴다(누른 버튼이 사라진다, KWCAG 6.1.2)
  const focusAfterRender = useFocusAfterRender();
  const formRef = useRef<HTMLElement>(null);
  const editRef = useRef<HTMLButtonElement>(null);
  const [closeRef, focusClose] = useRemovedRowFocus<HTMLHeadingElement>();
  const { busy, run } = useManageAction({ onConflict: reload });
  const { values } = incident;
  const open = incident.status === 'OPEN';
  const missing = t('kasl.intrusionIncidents.missing');
  const at = (instant: string) => formatDateTime(instant, locale);
  const closeDialog = () => {
    setDialog(null);
  };

  const optionalRow = (label: string, value: ReactNode | null) =>
    value === null ? null : <Row label={label}>{value}</Row>;

  if (editing) {
    return (
      <>
        <PageHeader title={values.title} parent={back} />
        <Section ref={formRef} title={t('kasl.intrusionIncidents.edit.title')}>
          <IntrusionEditor
            incident={incident}
            facts={facts}
            rules={rules}
            onDone={() => {
              setEditing(false);
              focusAfterRender(editRef);
            }}
          />
        </Section>
      </>
    );
  }
  return (
    <>
      <PageHeader
        title={values.title}
        description={t(`kasl.intrusionIncidents.status.${incident.status}.description`)}
        parent={back}
        {...(open
          ? {
              actions: (
                <Button
                  ref={editRef}
                  variant="primary"
                  onClick={() => {
                    setEditing(true);
                    focusAfterRender(
                      () => formRef.current?.querySelector<HTMLElement>('form input') ?? null,
                    );
                  }}
                >
                  {t('kasl.intrusionIncidents.edit')}
                </Button>
              ),
            }
          : {})}
      />
      {open && <ProviderConflictNotice conflict={facts.providerConflict} />}
      <IntrusionClocks incident={incident} facts={facts} rules={rules} now={now} />

      <Section title={t('kasl.intrusionIncidents.section.info')}>
        <dl className="flex flex-col gap-2">
          <Row label={t('kasl.privacyIncidents.field.status')}>
            <IntrusionStatusBadge status={incident.status} />
          </Row>
          <Row label={t('kasl.intrusionIncidents.field.knownAt')}>{at(values.knownAt)}</Row>
          <Row label={t('kasl.intrusionIncidents.field.knownHow')}>{values.knownHow}</Row>
          {(['occurredNote', 'cause', 'damage', 'response', 'prevention'] as const).map((field) => (
            <Row key={field} label={t(`kasl.intrusionIncidents.field.${field}`)}>
              {values[field] ?? missing}
            </Row>
          ))}
          <Row label={t('kasl.intrusionIncidents.field.outage.short')}>
            {t(`kasl.intrusionIncidents.outage.${values.outage}`)}
          </Row>
          {optionalRow(
            t('kasl.intrusionIncidents.field.outageFrom'),
            values.outageFrom === null ? null : at(values.outageFrom),
          )}
          {values.outage === 'YES' && (
            <Row label={t('kasl.intrusionIncidents.field.outageUntil')}>
              {values.outageUntil === null ? missing : at(values.outageUntil)}
            </Row>
          )}
          <Row label={t('kasl.intrusionIncidents.field.userInfoImpact.short')}>
            {t(`kasl.intrusionIncidents.impact.${values.userInfoImpact}`)}
          </Row>
          {optionalRow(t('kasl.intrusionIncidents.field.userInfoNote'), values.userInfoNote)}
          <Row label={t('kasl.privacyIncidents.field.createdBy')}>
            {t('kasl.privacyIncidents.by', {
              name: incident.createdByName,
              at: at(incident.createdAt),
            })}
          </Row>
          {incident.updatedAt !== null && (
            <Row label={t('kasl.privacyIncidents.field.updatedBy')}>
              {t('kasl.privacyIncidents.by', {
                name: incident.updatedByName ?? '',
                at: at(incident.updatedAt),
              })}
            </Row>
          )}
        </dl>
      </Section>

      <Section title={t('kasl.intrusionIncidents.section.records')}>
        <dl className="flex flex-col gap-2">
          <Row label={t('kasl.intrusionIncidents.field.reportStatus')}>
            {t(`kasl.privacyIncidents.intrusionStatus.${values.reportStatus}`)}
          </Row>
          {optionalRow(
            t('kasl.intrusionIncidents.field.reportedAt'),
            values.reportedAt === null ? null : at(values.reportedAt),
          )}
          {optionalRow(
            t(`kasl.intrusionIncidents.field.reportNote.${values.reportStatus}`),
            values.reportNote,
          )}
          {optionalRow(t('kasl.intrusionIncidents.field.lateReason'), values.lateReason)}
          {optionalRow(
            t('kasl.intrusionIncidents.field.followUpReportNote'),
            values.followUpReportNote,
          )}
          <Row label={t('kasl.intrusionIncidents.field.userNoticeStatus')}>
            {t(`kasl.intrusionIncidents.noticeStatus.${values.userNoticeStatus}`)}
          </Row>
          {optionalRow(
            t('kasl.intrusionIncidents.field.userNoticedAt'),
            values.userNoticedAt === null ? null : at(values.userNoticedAt),
          )}
          {optionalRow(
            t(`kasl.intrusionIncidents.field.userNoticeNote.${values.userNoticeStatus}`),
            values.userNoticeNote,
          )}
          {values.reliefStatus !== null && (
            <>
              <Row label={t('kasl.intrusionIncidents.field.reliefStatus')}>
                {t(`kasl.intrusionIncidents.reliefStatus.${values.reliefStatus}`)}
              </Row>
              {optionalRow(
                t('kasl.intrusionIncidents.field.reliefSubmittedOn'),
                values.reliefSubmittedOn === null
                  ? null
                  : formatDate(values.reliefSubmittedOn, locale),
              )}
              {optionalRow(
                t('kasl.intrusionIncidents.field.reliefExtendedUntil'),
                values.reliefExtendedUntil === null
                  ? null
                  : formatDate(values.reliefExtendedUntil, locale),
              )}
              {optionalRow(
                t(
                  values.reliefStatus === 'NOT_SUBMITTED'
                    ? 'kasl.intrusionIncidents.field.reliefNote.NOT_SUBMITTED'
                    : 'kasl.intrusionIncidents.field.reliefNote',
                ),
                values.reliefNote,
              )}
            </>
          )}
        </dl>
        {open && values.userNoticeStatus === 'PENDING' && <NoticeGuide />}
      </Section>

      <Section title={t('kasl.intrusionIncidents.section.privacy')}>
        {incident.privacyIncidents.length === 0 ? (
          <p>{t('kasl.intrusionIncidents.privacy.none')}</p>
        ) : (
          <ul className="flex flex-col gap-2" data-kasl-intrusion-privacy="">
            {incident.privacyIncidents.map((linked) => (
              <li key={linked.id} className="flex flex-wrap items-center gap-2">
                <TextLink to={privacyIncidentPath(linked.id)}>{linked.title}</TextLink>
                <IntrusionStatusBadge status={linked.status} />
              </li>
            ))}
          </ul>
        )}
        {open && (
          <>
            {values.userInfoImpact === 'PERSONAL' &&
            incident.privacyIncidents.length === 0 &&
            values.userInfoNote === null ? (
              <Notice tone="warning" title={t('kasl.intrusionIncidents.privacy.needed.title')}>
                {t('kasl.intrusionIncidents.privacy.needed.body')}
              </Notice>
            ) : (
              <p>{t('kasl.intrusionIncidents.privacy.help')}</p>
            )}
            <div>
              <LinkButton to={privacyIncidentFromIntrusionPath(incident.id)}>
                {t('kasl.intrusionIncidents.privacy.start')}
              </LinkButton>
            </div>
          </>
        )}
      </Section>

      <Section headingRef={closeRef} title={t('kasl.privacyIncidents.section.close')}>
        {open ? (
          <>
            <p>{t('kasl.intrusionIncidents.close.help')}</p>
            {incident.closeBlockers.length > 0 ? (
              // 목록은 알림 글(<p>) 안에 둘 수 없어 아래 영역(actions)에 둔다
              <Notice
                tone="info"
                title={t('kasl.intrusionIncidents.close.blocked.title')}
                actions={
                  <ul className="list-disc ps-5" data-kasl-intrusion-close-blockers="">
                    {incident.closeBlockers.map((blocker) => (
                      <li key={blocker}>{t(`kasl.intrusionIncidents.blocker.${blocker}`)}</li>
                    ))}
                  </ul>
                }
              >
                {null}
              </Notice>
            ) : (
              <div>
                <Button
                  variant="danger"
                  onClick={() => {
                    setDialog('close');
                  }}
                >
                  {t('kasl.intrusionIncidents.close.title')}
                </Button>
              </div>
            )}
          </>
        ) : (
          <>
            {incident.closedAt !== null && (
              <dl>
                <Row label={t('kasl.privacyIncidents.field.closedAt')}>{at(incident.closedAt)}</Row>
              </dl>
            )}
            <p>{t('kasl.intrusionIncidents.reopen.help')}</p>
            <div>
              <Button
                onClick={() => {
                  setDialog('reopen');
                }}
              >
                {t('kasl.intrusionIncidents.reopen.title')}
              </Button>
            </div>
          </>
        )}
      </Section>

      <ConfirmDialog
        open={dialog === 'close'}
        title={t('kasl.intrusionIncidents.close.title')}
        description={t('kasl.intrusionIncidents.close.description', {
          years: rules.retentionYears,
        })}
        confirmLabel={t('kasl.intrusionIncidents.close.action')}
        busy={busy}
        onConfirm={() => {
          run(async () => {
            await saved(await api.close(incident.id, incident.version));
            closeDialog();
            focusClose();
            return t('kasl.intrusionIncidents.close.done');
          });
        }}
        onCancel={closeDialog}
      />
      <ConfirmDialog
        open={dialog === 'reopen'}
        title={t('kasl.intrusionIncidents.reopen.title')}
        description={t('kasl.intrusionIncidents.reopen.help')}
        confirmLabel={t('kasl.intrusionIncidents.reopen.title')}
        busy={busy}
        onConfirm={() => {
          run(async () => {
            await saved(await api.reopen(incident.id, incident.version));
            closeDialog();
            focusClose();
            return t('kasl.intrusionIncidents.reopen.done');
          });
        }}
        onCancel={closeDialog}
      />
    </>
  );
}
