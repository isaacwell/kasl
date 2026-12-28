import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { type ReactNode, type Ref, type SyntheticEvent, useRef, useState } from 'react';
import { useNavigate, useParams } from 'react-router';
import { isApiError, isReauthRequired } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { useFocusAfterRender, useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import { sameValues } from '../../headless/unsaved.tsx';
import { formatDate, formatDateTime, formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { MailPreviewText } from '../mail/MailPreviewPanel.tsx';
import { languageName } from '../translation/TranslationPanel.tsx';
import { CloseGuardConfirm, useCloseGuard } from '../AdminDialog.tsx';
import { AdminForm } from '../AdminForm.tsx';
import { describeAuthError } from '../auth/errors.ts';
import { Button, LinkButton, TextLink } from '../Button.tsx';
import { useLeaveGuard } from '../content/edit.tsx';
import { DataTable } from '../DataTable.tsx';
import { describeManageError } from '../manage/actions.ts';
import { REAUTH_QUERY } from '../manage/manage-api.ts';
import { Notice, useNotify } from '../Notice.tsx';
import {
  BackLink,
  ErrorState,
  LoadingState,
  PageHeader,
  type ParentPage,
  WhenSettled,
} from '../parts.tsx';
import { REVIEW_ALERTS_URL } from '../review/review-api.ts';
import { StatusBadge, type Tone } from '../StatusBadge.tsx';
import {
  CloseIncidentDialog,
  ManualNoticeDialog,
  ReopenIncidentDialog,
} from './IncidentDialogs.tsx';
import {
  BlockedNotice,
  DraftStatusLine,
  useMissingNames,
  useProblemTexts,
} from './IncidentNoticeDraftStatus.tsx';
import { kindCode } from './IncidentNoticeQuestions.tsx';
import { MailPendingNotice } from './MailPendingNotice.tsx';
import {
  IncidentFields,
  type IncidentValues,
  emptyIncidentValues,
  incidentErrorsFrom,
  incidentValues,
  readIncident,
  startedValues,
  useIncidentErrors,
  useIncidentFieldRefs,
  type LegalFacts,
  useLegalFacts,
} from './IncidentForm.tsx';
import {
  type IncidentChannel,
  type IncidentGroup,
  type IncidentNotice,
  MANUAL_CHANNEL,
  type NoticeDraftView,
  POSTING_CHANNEL,
  PRIVACY_INCIDENTS_PATH,
  PRIVACY_INCIDENTS_URL,
  PRIVACY_INCIDENT_CHANNELS_URL,
  PRIVACY_INCIDENT_NEW_PATH,
  PRIVACY_INCIDENT_PROFILE_URL,
  type PrivacyIncident,
  VARIANT_ALL,
  VARIANT_POSTING,
  breachNoticeMissing,
  channelNoticePath,
  firstBreachNoticeAt,
  firstNoticeAt,
  groupsWithUndeliveredMail,
  groupsWithoutMailNotice,
  intrusionReportDeadline,
  mailCountOf,
  noticeDeadline,
  noticeDraftPath,
  noticeDraftUrl,
  noticedOutsideMail,
  awaitingResult,
  reportMissing,
  reportNowRequired,
  privacyIncidentPath,
  privacyIncidentUrl,
  privacyIncidentsUrl,
  unknownContactCount,
  reportDeadline,
  reportStatusKey,
  usePrivacyIncidentsApi,
} from './incidents-api.ts';
import { paginationOf, usePagingState } from '../paging.ts';
import { useLawBasis } from '../legal-basis.ts';
import { FailedRecipientsDialog } from './FailedRecipientsDialog.tsx';
import { ReportSiteLink } from './ReportPlace.tsx';
import { HelpParagraph, type LegalBasisInfo } from '../../ui/form.tsx';

export { FormIncidentNoticePage } from './FormIncidentNoticePage.tsx';

/*
 * 개인정보 유출 사고 대응 (`/privacy-incidents`, 최고관리자 전용 + 재인증, 개인정보 보호법 제34조, 시행령 제39~40조).
 * 사고마다 신고와 기한을 함께 적고, 통지(메일 경로·직접 알림·홈페이지 게시)는 그 아래에 여러 번 적는다.
 * 목록 → 사고 열기 → 상세(기한 시계, 사고 정보·신고 기록 고치기, 통지 기록, 메일로 통지, 종결)의 순서다.
 */

type Translate = ReturnType<typeof useKaslAdminT>;

function Section({
  title,
  children,
  ref,
  headingRef,
}: {
  title: string;
  children: ReactNode;
  ref?: Ref<HTMLElement>;
  /** 구역 안의 버튼이 사라졌을 때 초점을 받는다 */
  headingRef?: Ref<HTMLHeadingElement>;
}) {
  return (
    <section
      ref={ref}
      aria-label={title}
      className="border-line mb-8 flex flex-col gap-3 border-b pb-8"
    >
      <h2 ref={headingRef} className="text-xl font-bold">
        {title}
      </h2>
      {children}
    </section>
  );
}

function Row({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex flex-wrap gap-x-4">
      <dt className="text-text-muted w-48 shrink-0">{label}</dt>
      <dd className="flex min-w-0 flex-wrap items-center gap-2 wrap-anywhere whitespace-pre-wrap">
        {children}
      </dd>
    </div>
  );
}

function QueryFailed({
  title,
  error,
  onRetry,
}: {
  title: string;
  error: unknown;
  onRetry: () => void;
}) {
  const t = useKaslAdminT();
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

function IncidentStatusBadge({ incident }: { incident: PrivacyIncident }) {
  const t = useKaslAdminT();
  return (
    <StatusBadge tone={incident.status === 'OPEN' ? 'warning' : 'neutral'}>
      {t(`kasl.privacyIncidents.status.${incident.status}`)}
    </StatusBadge>
  );
}

/** 사고 목록 (`/privacy-incidents`). 목록이 짧아 쪽 번호를 주소에 두지 않고 화면 상태로 둔다 */
export function PrivacyIncidentListPage() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = usePrivacyIncidentsApi();
  const paging = usePagingState();
  const incidents = useQuery({
    queryKey: apiKey(privacyIncidentsUrl(paging.page, paging.size)),
    queryFn: ({ signal }) => api.list(paging.page, paging.size, signal),
    placeholderData: (previous) => previous,
    ...REAUTH_QUERY,
  });
  // 보관 해 수는 목록을 막지 않는다: 받으면 설명 아래에 한 줄로 보인다
  const profile = useQuery({
    queryKey: apiKey(PRIVACY_INCIDENT_PROFILE_URL),
    queryFn: ({ signal }) => api.profile(signal),
  });
  // 보관 햇수가 늦게 오면 설명 아래 한 줄이 늘어 목록을 민다: 첫 응답이 모두 온 뒤 한 번에 보인다
  const settled = useFirstLoadsSettled(!incidents.isPending);
  if (incidents.isPending) return <WhenSettled settled={false} />;
  if (incidents.isError) {
    return (
      <QueryFailed
        title={t('kasl.privacyIncidents.title')}
        error={incidents.error}
        onRetry={() => void incidents.refetch()}
      />
    );
  }
  const data = incidents.data;
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={t('kasl.privacyIncidents.title')}
        description={t('kasl.privacyIncidents.description')}
        actions={
          <LinkButton to={PRIVACY_INCIDENT_NEW_PATH} variant="primary">
            {t('kasl.privacyIncidents.new')}
          </LinkButton>
        }
      />
      {profile.data !== undefined && (
        <HelpParagraph
          className="text-text-muted mb-4"
          subject={t('kasl.privacyIncidents.title')}
          moreHelp={t('kasl.privacyIncidents.retention.more')}
        >
          {t('kasl.privacyIncidents.retention', { years: profile.data.retentionYears })}
        </HelpParagraph>
      )}
      <DataTable
        busy={incidents.isPlaceholderData}
        caption={t('kasl.privacyIncidents.list.caption')}
        summary={t('kasl.privacyIncidents.list.summary', { total: data.totalItems })}
        empty={t('kasl.privacyIncidents.list.empty')}
        columns={[
          {
            id: 'title',
            header: t('kasl.privacyIncidents.field.title'),
            rowHeader: true,
            cell: (incident) => (
              <TextLink to={privacyIncidentPath(incident.id)}>{incident.title}</TextLink>
            ),
          },
          {
            id: 'kind',
            nowrap: true,
            header: t('kasl.privacyIncidents.field.kind'),
            cell: (incident) => t(`kasl.privacyIncidents.kind.${incident.kind}`),
          },
          {
            id: 'knownAt',
            nowrap: true,
            header: t('kasl.privacyIncidents.field.knownAt'),
            cell: (incident) => formatDateTime(incident.knownAt, locale),
          },
          {
            id: 'status',
            nowrap: true,
            header: t('kasl.privacyIncidents.field.status'),
            cell: (incident) => <IncidentStatusBadge incident={incident} />,
          },
          {
            id: 'report',
            nowrap: true,
            header: t('kasl.privacyIncidents.field.reportStatus'),
            // 저장한 뒤에 신고 대상이 된 사고를 "신고 대상 아님"으로 보이면 대시보드가 알린 사고를 찾지 못한다
            cell: (incident) =>
              incident.status === 'OPEN' && reportNowRequired(incident) ? (
                <StatusBadge tone="warning">
                  {t('kasl.privacyIncidents.report.nowRequired.badge')}
                </StatusBadge>
              ) : (
                t(reportStatusKey(incident))
              ),
          },
          {
            id: 'notices',
            nowrap: true,
            align: 'end',
            header: t('kasl.privacyIncidents.field.notices'),
            // 대시보드의 할 일이 이 목록으로 보내므로 어느 사고의 이메일이 문제인지 글자로 보인다
            cell: (incident) => {
              const pending = mailCountOf(incident, 'pending');
              return (
                <span className="inline-flex flex-col items-end gap-1">
                  <span>
                    {t('kasl.privacyIncidents.count', {
                      count: formatNumber(incident.notices.length, locale),
                    })}
                  </span>
                  {incident.untoldFailedMails > 0 && (
                    <StatusBadge tone="danger">
                      {t('kasl.privacyIncidents.list.mailFailed', {
                        count: formatNumber(incident.untoldFailedMails, locale),
                      })}
                    </StatusBadge>
                  )}
                  {pending > 0 && (
                    <StatusBadge tone="info">
                      {t('kasl.privacyIncidents.list.mailPending', {
                        count: formatNumber(pending, locale),
                      })}
                    </StatusBadge>
                  )}
                </span>
              );
            },
          },
        ]}
        rows={data.items}
        getRowId={(incident) => String(incident.id)}
        getRowName={(incident) => incident.title}
        pagination={paginationOf(paging, data)}
      />
    </WhenSettled>
  );
}

/**
 * 사고 기록 시작 (`/privacy-incidents/new`). 안 때와 알게 된 경위, 유출된 대상, 신고 판단에 드는 값(민감·고유식별정보, 외부 불법 접근)의
 * 일곱 칸만 받는다. 예·아니요·모름은 기본값이 없고 모름은 예로 다룬다. 신고 기록은 "아직 안 함"으로 시작한다
 */
export function PrivacyIncidentNewPage() {
  const t = useKaslAdminT();
  const api = usePrivacyIncidentsApi();
  const notify = useNotify();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const facts = useLegalFacts();
  const refs = useIncidentFieldRefs();
  const [values, setValues] = useState<IncidentValues>(emptyIncidentValues);
  const leave = useLeaveGuard(!sameValues(values, emptyIncidentValues()));
  const [errors, setErrors] = useIncidentErrors(values);
  const [failure, setFailure] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  if (facts === null) return <LoadingState />;

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    setFailure(null);
    const read = readIncident(startedValues(values), t, {
      sensitiveOrganization: facts.sensitive,
      rules: facts.rules,
      now: Date.now(),
      original: null,
    });
    if ('errors' in read) {
      setErrors(read.errors);
      refs.focusFirst(read.errors);
      return;
    }
    setErrors({});
    setBusy(true);
    api
      .open({ ...read.request, version: 0 })
      .then(
        async (created) => {
          queryClient.setQueryData(apiKey(privacyIncidentUrl(created.id)), created);
          await Promise.all([
            queryClient.invalidateQueries({ queryKey: [PRIVACY_INCIDENTS_URL] }),
            queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
          ]);
          notify(t('kasl.privacyIncidents.opened'), { keepOnNavigate: true });
          leave.allowNext();
          await navigate(privacyIncidentPath(created.id));
        },
        (error: unknown) => {
          if (isApiError(error, 'validation')) {
            const { errors: found, rest } = incidentErrorsFrom(error.fieldErrors);
            if (Object.keys(found).length > 0) {
              setErrors(found);
              refs.focusFirst(found);
              return;
            }
            setFailure(rest[0]?.message ?? null);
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
      <PageHeader
        title={t('kasl.privacyIncidents.new')}
        description={t('kasl.privacyIncidents.new.description')}
        parent={{ to: PRIVACY_INCIDENTS_PATH, label: t('kasl.privacyIncidents.title') }}
      />
      <div className="mb-6">
        <Notice tone="info" title={t('kasl.privacyIncidents.new.guide.title')}>
          {t('kasl.privacyIncidents.new.guide.body')}
        </Notice>
      </div>
      <AdminForm onSubmit={submit}>
        <IncidentFields
          values={values}
          errors={errors}
          refs={refs}
          parts={{ info: true, report: false, starting: true }}
          facts={facts}
          onChange={setValues}
        />
        {failure !== null && (
          <div role="alert">
            <Notice tone="danger">{failure}</Notice>
          </div>
        )}
        <div>
          <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
            {t('kasl.privacyIncidents.open.action')}
          </Button>
        </div>
        <p role="status">{busy ? t('kasl.content.working') : ''}</p>
      </AdminForm>
      {leave.dialog}
    </>
  );
}

type ClockState = 'done' | 'late' | 'pending' | 'overdue' | 'recorded';

const CLOCK_TONE: Record<ClockState, Tone> = {
  done: 'success',
  late: 'warning',
  pending: 'warning',
  overdue: 'danger',
  recorded: 'neutral',
};

function Clock({
  id,
  title,
  basis,
  deadline,
  state,
  status,
  extra,
  place,
}: {
  id: string;
  title: string;
  /** 기한의 법 근거: 늘 보이는 문장, 관련 법령 버튼, (?) 보조 설명 */
  basis: { text: string; info: LegalBasisInfo; more?: string };
  /** 없으면 아직 세지 않는 기한이다 */
  deadline: number | null;
  state: ClockState;
  status: string;
  extra?: string;
  /** 아직 신고하지 않았을 때 신고할 사이트의 링크 */
  place?: ReactNode;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const tone = CLOCK_TONE[state];
  return (
    <li
      className="border-line rounded-card flex min-w-0 flex-col gap-2 border p-4"
      data-kasl-incident-clock={id}
      data-state={state}
    >
      <h3 className="text-lg font-bold">{title}</h3>
      <HelpParagraph
        className="text-text-muted"
        subject={title}
        basis={basis.info}
        moreHelp={basis.more}
      >
        {basis.text}
      </HelpParagraph>
      {deadline !== null && (
        <p>
          {t('kasl.privacyIncidents.clock.deadline', {
            deadline: formatDateTime(deadline, locale),
          })}
        </p>
      )}
      {/* 상태는 문장이라 줄이 바뀌어야 한다(배지는 줄을 바꾸지 않아 좁은 화면에서 넘친다) */}
      {tone === 'neutral' ? (
        <p className="font-bold">{status}</p>
      ) : (
        <Notice tone={tone}>{status}</Notice>
      )}
      {place !== undefined && <p>{place}</p>}
      {extra !== undefined && <p>{extra}</p>}
    </li>
  );
}

/**
 * 맨 위의 시계: 정보주체 통지 72시간(시행령 제39조 ①), 유출 가능성을 알린 뒤 유출을 확인했으면 확인한 때부터 72시간, 보호위원회 신고 72시간(유출된 것을 안 때부터, 필요할 때, 시행령 제40조 ①. 유출 가능성만 있으면 기한 없이 안내만 한다),
 * 침해사고 신고 24시간(외부 접근이 예·모름일 때, 정보통신망법 제48조의3 ①). 영리가 아니면 침해사고 신고는 법적 의무가 아닐 수 있지만 같은 절차를 따른다
 */
function IncidentClocks({
  incident,
  facts,
  now,
  unnotified,
  undelivered,
}: {
  incident: PrivacyIncident;
  facts: LegalFacts;
  now: number;
  /** 통지 기록이 없는 유출 대상의 이름. 없으면 빈 글 */
  unnotified: string;
  /** 이메일을 보냈지만 한 통도 전송되지 않은 유출 대상의 이름. 없으면 빈 글 */
  undelivered: string;
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const at = (value: string | number) => formatDateTime(value, locale);
  const waiting = (deadline: number): ClockState => (now > deadline ? 'overdue' : 'pending');

  const first = firstNoticeAt(incident);
  const missing = [
    ...(unnotified === ''
      ? []
      : [t('kasl.privacyIncidents.clock.notice.partial', { groups: unnotified })]),
    ...(undelivered === ''
      ? []
      : [t('kasl.privacyIncidents.clock.notice.undelivered', { groups: undelivered })]),
  ];
  const noticeDue = noticeDeadline(incident);
  const noticeState: ClockState =
    first === null ? waiting(noticeDue) : first > noticeDue ? 'late' : 'done';
  const noticeStatus =
    first === null
      ? t(
          noticeState === 'overdue'
            ? 'kasl.privacyIncidents.clock.notice.overdue'
            : 'kasl.privacyIncidents.clock.notice.pending',
        )
      : t('kasl.privacyIncidents.clock.notice.done', { at: at(first) });

  const breachDue =
    incident.breachNoticeDeadline === null ? null : Date.parse(incident.breachNoticeDeadline);
  const breachAt = firstBreachNoticeAt(incident);
  // 한 사람에게만 유출 통지를 해도 마친 것이 아니다: 유출 가능성을 알린 사람 모두가 결과를 받아야 한다
  const awaiting = awaitingResult(incident);
  const breachState: ClockState =
    breachDue === null || breachAt === null
      ? waiting(breachDue ?? noticeDue)
      : awaiting > 0
        ? incident.tally.resultOutsideMail
          ? 'recorded'
          : waiting(breachDue)
        : breachAt > breachDue
          ? 'late'
          : 'done';

  const reportDue = reportDeadline(incident);
  const showReport = incident.reportRequired || incident.reportStatus !== 'NOT_REQUIRED';
  const unreported = incident.reportStatus === 'PENDING' || reportNowRequired(incident);
  const reportState: ClockState = unreported
    ? reportDue === null
      ? 'recorded'
      : waiting(reportDue)
    : incident.reportStatus === 'REPORTED'
      ? reportDue !== null &&
        incident.reportedAt !== null &&
        Date.parse(incident.reportedAt) > reportDue
        ? 'late'
        : 'done'
      : 'recorded';
  const reportStatusText =
    incident.reportStatus === 'REPORTED' && incident.reportedAt !== null
      ? t('kasl.privacyIncidents.clock.report.done', { at: at(incident.reportedAt) })
      : unreported
        ? t(
            reportDue === null
              ? 'kasl.privacyIncidents.clock.report.notYetDue'
              : reportState === 'overdue'
                ? 'kasl.privacyIncidents.clock.report.overdue'
                : 'kasl.privacyIncidents.clock.report.pending',
          )
        : t(`kasl.privacyIncidents.reportStatus.${incident.reportStatus}`);

  const intrusionDue = intrusionReportDeadline(incident);
  const intrusion = incident.intrusionReportStatus;
  const intrusionState: ClockState =
    intrusion === null || intrusion === 'PENDING'
      ? waiting(intrusionDue)
      : intrusion === 'REPORTED'
        ? incident.intrusionReportedAt !== null &&
          Date.parse(incident.intrusionReportedAt) > intrusionDue
          ? 'late'
          : 'done'
        : 'recorded';
  const intrusionStatusText =
    intrusion === 'REPORTED' && incident.intrusionReportedAt !== null
      ? t('kasl.privacyIncidents.clock.report.done', { at: at(incident.intrusionReportedAt) })
      : intrusion === null || intrusion === 'PENDING'
        ? t(
            intrusionState === 'overdue'
              ? 'kasl.privacyIncidents.clock.intrusion.overdue'
              : 'kasl.privacyIncidents.clock.intrusion.pending',
          )
        : t(`kasl.privacyIncidents.intrusionStatus.${intrusion}`);

  return (
    <section aria-labelledby="kasl-incident-clocks" className="mb-8">
      <h2 id="kasl-incident-clocks" className="mb-3 text-xl font-bold">
        {t('kasl.privacyIncidents.clock.title')}
      </h2>
      <ul
        className={`grid grid-cols-1 gap-4 ${breachDue === null ? 'md:grid-cols-3' : 'md:grid-cols-2'}`}
      >
        <Clock
          id="notice"
          title={t('kasl.privacyIncidents.clock.notice')}
          basis={{
            text: t('kasl.privacyIncidents.clock.notice.basis'),
            info: lawBasis(
              'pipaDecree',
              t('kasl.privacyIncidents.clock.notice.basis.basis.article'),
              t('kasl.privacyIncidents.clock.notice.basis.basis.summary'),
            ),
            more: t('kasl.privacyIncidents.clock.notice.basis.more'),
          }}
          deadline={noticeDue}
          state={noticeState}
          status={noticeStatus}
          {...(first === null || missing.length === 0 ? {} : { extra: missing.join(' · ') })}
        />
        {breachDue !== null && (
          <Clock
            id="breach"
            title={t('kasl.privacyIncidents.clock.breach')}
            basis={{
              text: t('kasl.privacyIncidents.clock.breach.basis'),
              info: lawBasis(
                'pipaDecree',
                t('kasl.privacyIncidents.clock.breach.basis.basis.article'),
                t('kasl.privacyIncidents.clock.breach.basis.basis.summary'),
              ),
              more: t('kasl.privacyIncidents.clock.breach.basis.more'),
            }}
            deadline={breachDue}
            state={breachState}
            status={
              breachAt === null
                ? t(
                    breachState === 'overdue'
                      ? 'kasl.privacyIncidents.clock.notice.overdue'
                      : 'kasl.privacyIncidents.clock.breach.pending',
                  )
                : t(
                    awaiting > 0
                      ? incident.tally.resultOutsideMail
                        ? 'kasl.privacyIncidents.clock.breach.partial.outside'
                        : 'kasl.privacyIncidents.clock.breach.partial'
                      : 'kasl.privacyIncidents.clock.breach.done',
                    { at: at(breachAt), count: formatNumber(awaiting, locale) },
                  )
            }
          />
        )}
        {showReport && (
          <Clock
            id="report"
            title={t('kasl.privacyIncidents.clock.report')}
            basis={{
              text: t(
                reportDue === null
                  ? 'kasl.privacyIncidents.clock.report.basis.possibility'
                  : 'kasl.privacyIncidents.clock.report.basis',
              ),
              info: lawBasis(
                'pipaDecree',
                t('kasl.privacyIncidents.clock.report.basis.basis.article'),
                t('kasl.privacyIncidents.clock.report.basis.basis.summary'),
              ),
              more: t('kasl.privacyIncidents.clock.report.basis.more'),
            }}
            deadline={reportDue}
            state={reportState}
            status={reportStatusText}
            {...(unreported && reportDue !== null
              ? { place: <ReportSiteLink kind="report" /> }
              : {})}
            {...(reportNowRequired(incident)
              ? { extra: t('kasl.privacyIncidents.report.nowRequired') }
              : {})}
          />
        )}
        {incident.externalIntrusion !== 'NO' && (
          <Clock
            id="intrusion"
            title={t('kasl.privacyIncidents.clock.intrusion')}
            basis={{
              text: t('kasl.privacyIncidents.clock.intrusion.basis'),
              info: lawBasis(
                'networkAct',
                t('kasl.privacyIncidents.clock.intrusion.basis.basis.article'),
                t('kasl.privacyIncidents.clock.intrusion.basis.basis.summary'),
              ),
            }}
            deadline={intrusionDue}
            state={intrusionState}
            status={intrusionStatusText}
            {...(intrusion === null || intrusion === 'PENDING'
              ? { place: <ReportSiteLink kind="intrusion" /> }
              : {})}
            {...(facts.commercial
              ? {}
              : { extra: t('kasl.privacyIncidents.intrusion.voluntary.short') })}
          />
        )}
      </ul>
    </section>
  );
}

/** 사고 정보나 신고 기록을 고치는 칸. 고친 것은 감사 로그에 남는다 */
function IncidentEditor({
  incident,
  part,
  facts,
  onDone,
}: {
  incident: PrivacyIncident;
  part: 'info' | 'report';
  facts: LegalFacts;
  onDone: () => void;
}) {
  const t = useKaslAdminT();
  const api = usePrivacyIncidentsApi();
  const notify = useNotify();
  const queryClient = useQueryClient();
  const refs = useIncidentFieldRefs();
  // 사고 정보만 고칠 때 신고 기록의 칸은 오류가 생겨야 나타난다: 그린 뒤에 옮긴다
  const focusAfterRender = useFocusAfterRender();
  const [initial] = useState<IncidentValues>(() => incidentValues(incident));
  const [values, setValues] = useState(initial);
  const [errors, setErrors] = useIncidentErrors(values);
  const [failure, setFailure] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const guard = useCloseGuard(busy, onDone);
  const leave = useLeaveGuard(!sameValues(values, initial));

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    setFailure(null);
    const read = readIncident(values, t, {
      sensitiveOrganization: facts.sensitive,
      rules: facts.rules,
      now: Date.now(),
      original: incident,
    });
    if ('errors' in read) {
      setErrors(read.errors);
      focusAfterRender(() => refs.firstError(read.errors));
      return;
    }
    setErrors({});
    setBusy(true);
    api
      .update(incident.id, { ...read.request, version: incident.version })
      .then(
        async (updated) => {
          // 저장했다. 폼은 아래에서 닫힌다
          leave.allowNext();
          queryClient.setQueryData(apiKey(privacyIncidentUrl(incident.id)), updated);
          await Promise.all([
            // 사고의 종류나 유출 대상이 바뀌면 통지문을 보낼 수 있는지도 바뀐다
            queryClient.invalidateQueries({ queryKey: apiKey(noticeDraftUrl(incident.id)) }),
            queryClient.invalidateQueries({ queryKey: [PRIVACY_INCIDENTS_URL] }),
            queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
          ]);
          onDone();
          notify(
            t(
              part === 'info'
                ? 'kasl.privacyIncidents.info.saved'
                : 'kasl.privacyIncidents.report.saved',
            ),
          );
        },
        (error: unknown) => {
          if (isApiError(error, 'validation')) {
            const { errors: found, rest } = incidentErrorsFrom(error.fieldErrors);
            if (Object.keys(found).length > 0) {
              setErrors(found);
              focusAfterRender(() => refs.firstError(found));
              return;
            }
            setFailure(rest[0]?.message ?? null);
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
        <IncidentFields
          values={values}
          errors={errors}
          refs={refs}
          parts={{ info: part === 'info', report: part === 'report' }}
          facts={facts}
          original={incident}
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
            {t(
              part === 'info'
                ? 'kasl.privacyIncidents.info.save'
                : 'kasl.privacyIncidents.report.save',
            )}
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

function channelLabel(channel: string, channels: readonly IncidentChannel[], t: Translate): string {
  if (channel === MANUAL_CHANNEL) return t('kasl.privacyIncidents.channel.MANUAL');
  if (channel === POSTING_CHANNEL) return t('kasl.privacyIncidents.channel.POSTING');
  return channels.find((item) => item.key === channel)?.label ?? channel;
}

/**
 * 줄마다 있는 같은 이름의 버튼을 화면 낭독기에서 구분하는 글: 일시, 통지 방법, 대상. 같은 때 여러 대상에게 알렸으면 일시가 같으므로
 * 대상까지 적는다
 */
function NoticeRef({ notice, channel }: { notice: IncidentNotice; channel: string }) {
  const locale = useLocale();
  const parts = [
    formatDateTime(notice.sentAt, locale),
    channel,
    notice.manualMethod,
    notice.postingLocation,
    notice.audience,
  ];
  return <span className="sr-only"> ({parts.filter((part) => part !== null).join(', ')})</span>;
}

/** 통지 하나로 실제로 알린 글(언어마다 제목과 본문). 펼쳐서 본다 */
function NoticeContents({ notice, channel }: { notice: IncidentNotice; channel: string }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const contents = Object.entries(notice.contents);
  return (
    <details>
      <summary className="cursor-pointer underline md:whitespace-nowrap">
        {t('kasl.privacyIncidents.notices.items')}
        <NoticeRef notice={notice} channel={channel} />
      </summary>
      <div className="mt-2 flex max-w-prose flex-col gap-4" data-kasl-incident-sent="">
        {contents.map(([tag, content]) => (
          <div key={tag} className="flex flex-col gap-2">
            {contents.length > 1 && <p className="font-bold">{languageName(tag, locale)}</p>}
            {content.subject === null ? (
              <p className="wrap-anywhere whitespace-pre-wrap">{content.text}</p>
            ) : (
              <MailPreviewText
                preview={{ from: null, subject: content.subject, text: content.text, hash: '' }}
                lang={tag}
              />
            )}
          </div>
        ))}
      </div>
    </details>
  );
}

function NoticeDetail({
  notice,
  channel,
  onShowFailed,
}: {
  notice: IncidentNotice;
  /** 통지 방법의 이름. 이메일은 받는 대상을 담는다("폼 제출자에게 이메일") */
  channel: string;
  /** 이메일을 전송하지 못한 사람을 보인다 */
  onShowFailed: () => void;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const parts: string[] = [];
  if (notice.manualMethod !== null) parts.push(notice.manualMethod);
  if (notice.postingLocation !== null) {
    parts.push(
      t('kasl.privacyIncidents.notices.posting', {
        location: notice.postingLocation,
        from: notice.postingFrom === null ? '' : formatDate(notice.postingFrom, locale),
        until: notice.postingUntil === null ? '' : formatDate(notice.postingUntil, locale),
      }),
    );
  }
  if (notice.audience !== null) parts.push(notice.audience);
  if (notice.unknownContactCount !== null && notice.unknownContactCount > 0) {
    parts.push(
      t('kasl.privacyIncidents.notices.unknown', {
        count: formatNumber(notice.unknownContactCount, locale),
      }),
    );
  }
  for (const state of ['pending', 'sent', 'failed'] as const) {
    const count = notice.mail?.[state] ?? 0;
    if (count > 0) {
      parts.push(
        t(`kasl.privacyIncidents.notices.mail.${state}`, { count: formatNumber(count, locale) }),
      );
    }
  }
  return (
    <div className="flex flex-col items-start gap-2">
      <span>{parts.join(' · ')}</span>
      {(notice.mail?.failed ?? 0) > 0 && (
        <Button size="sm" onClick={onShowFailed}>
          {t('kasl.privacyIncidents.failedPeople.open')}
          <NoticeRef notice={notice} channel={channel} />
        </Button>
      )}
    </div>
  );
}

/** 통지문의 상태와 작성·수정 버튼. 이미 알린 통지문이면 다음 통지문(추가 통지, 정정, 유출되지 않음)을 새로 시작할 수 있다 */
function DraftSummary({
  incident,
  view,
}: {
  incident: PrivacyIncident;
  view: NoticeDraftView | null;
}) {
  const t = useKaslAdminT();
  const missingNames = useMissingNames();
  const draft = view?.draft ?? null;
  if (view === null || draft === null) {
    return (
      <>
        <p>{t('kasl.privacyIncidents.draft.section.none')}</p>
        <div>
          <LinkButton to={noticeDraftPath(incident.id)} variant="primary">
            {t('kasl.privacyIncidents.draft.start')}
          </LinkButton>
        </div>
      </>
    );
  }
  const missing = missingNames(view);
  // 사고의 종류와 어긋난 통지문이면 위의 버튼이 같은 일을 한다: 버튼을 둘 두지 않는다
  const next = view.sentWithThisDraft > 0 && !view.problems.includes('kind');
  return (
    <div className="flex flex-col gap-3" data-kasl-incident-draft="">
      <p>
        <DraftStatusLine draft={draft} />
      </p>
      <p>
        {missing.length === 0
          ? t('kasl.privacyIncidents.draft.status.complete')
          : t('kasl.privacyIncidents.draft.status.missing', {
              count: missing.length,
              items: missing.join(', '),
            })}
      </p>
      {view.problems.includes('kind') && (
        <Notice
          tone="warning"
          actions={
            <LinkButton to={noticeDraftPath(incident.id, { next: true })}>
              {t('kasl.privacyIncidents.draft.problem.kind.action')}
            </LinkButton>
          }
        >
          {t('kasl.privacyIncidents.draft.problem.kind')}
        </Notice>
      )}
      <div className="flex flex-wrap gap-2">
        <LinkButton
          to={noticeDraftPath(incident.id, {
            tab: Object.keys(draft.texts).find((name) => name !== VARIANT_POSTING) ?? VARIANT_ALL,
          })}
        >
          {t('kasl.privacyIncidents.draft.edit')}
        </LinkButton>
        {next && (
          <LinkButton
            to={noticeDraftPath(incident.id, { next: true })}
            aria-describedby="kasl-draft-next-help"
          >
            {t('kasl.privacyIncidents.draft.next')}
          </LinkButton>
        )}
      </div>
      {next && <p id="kasl-draft-next-help">{t('kasl.privacyIncidents.draft.next.help')}</p>}
    </div>
  );
}

/**
 * 사고 하나 (`/privacy-incidents/:id`). 맨 위에 기한 시계 셋, 그 아래 사고 정보, 신고 기록, 통지(기록과 경로별 메일 통지), 종결이 있다.
 * 열린 사고만 고치고 통지를 더할 수 있다
 */
export function PrivacyIncidentDetailPage() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = usePrivacyIncidentsApi();
  const facts = useLegalFacts();
  const id = Number(useParams()['id']);
  const valid = Number.isSafeInteger(id) && id > 0;
  const [now] = useState(() => Date.now());
  const [editing, setEditing] = useState<'info' | 'report' | null>(null);
  // 폼을 열면 첫 칸으로, 닫으면 연 버튼으로 초점을 옮긴다(누른 버튼이 사라진다, KWCAG 6.1.2)
  const focusAfterRender = useFocusAfterRender();
  const infoRef = useRef<HTMLElement>(null);
  const reportRef = useRef<HTMLElement>(null);
  const editInfoRef = useRef<HTMLButtonElement>(null);
  const editReportRef = useRef<HTMLButtonElement>(null);
  const edit = (part: 'info' | 'report') => {
    const section = part === 'info' ? infoRef : reportRef;
    setEditing(part);
    focusAfterRender(
      () => section.current?.querySelector<HTMLElement>('form :is(input, textarea)') ?? null,
    );
  };
  /** 이메일을 전송하지 못한 사람을 보고 있는 통지 */
  const [failedNotice, setFailedNotice] = useState<IncidentNotice | null>(null);
  const [dialog, setDialog] = useState<
    typeof MANUAL_CHANNEL | typeof POSTING_CHANNEL | 'close' | 'reopen' | null
  >(null);
  // 종결하면 [종결]이 사라지고 종결 기록이 보인다
  const [closeRef, focusClose] = useRemovedRowFocus<HTMLHeadingElement>();
  const incident = useQuery({
    queryKey: apiKey(privacyIncidentUrl(id)),
    queryFn: ({ signal }) => api.get(id, signal),
    enabled: valid,
    ...REAUTH_QUERY,
  });
  const channels = useQuery({
    queryKey: apiKey(PRIVACY_INCIDENT_CHANNELS_URL),
    queryFn: ({ signal }) => api.channels(signal),
    enabled: incident.data !== undefined,
    ...REAUTH_QUERY,
  });
  const draftView = useQuery({
    queryKey: apiKey(noticeDraftUrl(id)),
    queryFn: ({ signal }) => api.noticeDraft(id, signal),
    enabled: incident.data !== undefined,
    ...REAUTH_QUERY,
  });
  const problemTexts = useProblemTexts();
  // 통지 채널은 사고가 온 뒤 묻는다. 늦게 오면 "통지 대상 없음" 한 줄이 채널 버튼 목록으로 늘어 아래의 통지 기록·종결 버튼을
  // 민다: 첫 응답이 모두 온 뒤 한 번에 보인다
  const settled = useFirstLoadsSettled(!incident.isPending && facts !== null, id);
  const back: ParentPage = { to: PRIVACY_INCIDENTS_PATH, label: t('kasl.privacyIncidents.title') };
  if (!valid || isApiError(incident.error, 'not-found')) {
    return (
      <>
        <PageHeader
          title={t('kasl.privacyIncidents.notFound.title')}
          description={t('kasl.privacyIncidents.notFound.body')}
        />
        <BackLink {...back} />
      </>
    );
  }
  if (incident.isPending || facts === null) return <WhenSettled settled={false} />;
  if (isLoadFailed(incident)) {
    return (
      <QueryFailed
        title={t('kasl.privacyIncidents.detail.title')}
        error={incident.error}
        onRetry={() => void incident.refetch()}
      />
    );
  }
  const data = incident.data;
  const open = data.status === 'OPEN';
  const view = draftView.data ?? null;
  const draft = view?.draft ?? null;
  // 통지문을 아직 불러오지 못했으면 막지 않는다: 경로 화면과 서버가 다시 검사한다
  const mailBlocked = view === null ? [] : problemTexts(view);
  const answer = (value: PrivacyIncident['sensitiveOrUnique']) =>
    t(`kasl.privacyIncidents.answer.${value}`);
  const channelList = channels.data ?? [];
  // 통지 경로를 아직 모르면(불러오는 중이거나 실패) 세지 않는다: 종결할 때 서버가 다시 검사한다
  const uncovered = channels.data === undefined ? [] : groupsWithoutMailNotice(data, channels.data);
  const groupNames = (groups: readonly IncidentGroup[]) =>
    groups.map((group) => t(`kasl.privacyIncidents.group.${group}`)).join(', ');
  const uncoveredNames = groupNames(uncovered);
  // 이메일을 보냈지만 모두 실패한 대상은 통지 표에 기록이 있다: 기록이 없는 대상과 나누어 적는다
  const undelivered = groupsWithUndeliveredMail(data, channelList);
  const undeliveredNames = groupNames(undelivered);
  const unrecordedNames = groupNames(uncovered.filter((group) => !undelivered.includes(group)));
  const outsideMail = noticedOutsideMail(data);
  const unknownContacts = unknownContactCount(data);
  const awaiting = awaitingResult(data);
  const { leastPeople, mostPeople } = data.tally;
  const noticedPeople = t(
    leastPeople === mostPeople
      ? 'kasl.privacyIncidents.people'
      : 'kasl.privacyIncidents.people.range',
    { count: formatNumber(leastPeople, locale), most: formatNumber(mostPeople, locale) },
  );
  const { leastSubjects, mostSubjects } = data.tally;
  const failedMails = mailCountOf(data, 'failed');
  /** 전송하지 못한 이메일이 있는 통지의 종류. 다시 보낼 때 이미 전송된 사람을 제외하는지가 종류마다 다르다 */
  const failedKinds = data.notices
    .filter((notice) => (notice.mail?.failed ?? 0) > 0)
    .map((notice) => notice.kind);
  const pendingMails = mailCountOf(data, 'pending');
  const noticed = firstNoticeAt(data) !== null;
  const blockers = [
    ...(data.notices.length === 0 ? [t('kasl.privacyIncidents.close.blocked.notice')] : []),
    ...(data.notices.length > 0 && !noticed
      ? [t('kasl.privacyIncidents.close.blocked.undelivered')]
      : []),
    ...(breachNoticeMissing(data) ? [t('kasl.privacyIncidents.close.blocked.breach')] : []),
    ...(noticed && !outsideMail && uncovered.length > 0
      ? [t('kasl.privacyIncidents.close.blocked.groups', { groups: uncoveredNames })]
      : []),
    ...(!outsideMail && unknownContacts > 0
      ? [t('kasl.privacyIncidents.close.blocked.unknown')]
      : []),
    ...(reportMissing(data)
      ? [
          t(
            data.reportStatus === 'PENDING'
              ? 'kasl.privacyIncidents.close.blocked.report'
              : 'kasl.privacyIncidents.close.blocked.report.nowRequired',
          ),
        ]
      : []),
    ...(data.externalIntrusion !== 'NO' &&
    (data.intrusionReportStatus === null || data.intrusionReportStatus === 'PENDING')
      ? [t('kasl.privacyIncidents.close.blocked.intrusion')]
      : []),
  ];

  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={data.title}
        description={t(`kasl.privacyIncidents.status.${data.status}.description`)}
        parent={back}
      />
      <IncidentClocks
        key={data.version}
        incident={data}
        facts={facts}
        now={now}
        unnotified={outsideMail ? '' : unrecordedNames}
        undelivered={outsideMail ? '' : undeliveredNames}
      />
      {open && data.kind === 'POSSIBILITY' && (
        <div className="mb-8" data-kasl-incident-possibility="">
          <Notice tone="info" title={t('kasl.privacyIncidents.possibility.next.title')}>
            <HelpParagraph
              subject={t('kasl.privacyIncidents.possibility.next.title')}
              basis={lawBasis(
                'pipaDecree',
                t('kasl.privacyIncidents.possibility.next.basis.article'),
                t('kasl.privacyIncidents.possibility.next.basis.summary'),
              )}
            >
              {t('kasl.privacyIncidents.possibility.next.body')}
            </HelpParagraph>
            <p>{t('kasl.privacyIncidents.possibility.next.notLeaked')}</p>
          </Notice>
        </div>
      )}

      <Section ref={infoRef} title={t('kasl.privacyIncidents.section.info')}>
        {editing === 'info' ? (
          <IncidentEditor
            incident={data}
            part="info"
            facts={facts}
            onDone={() => {
              setEditing(null);
              focusAfterRender(editInfoRef);
            }}
          />
        ) : (
          <>
            <dl className="flex flex-col gap-2">
              <Row label={t('kasl.privacyIncidents.field.status')}>
                <IncidentStatusBadge incident={data} />
              </Row>
              <Row label={t('kasl.privacyIncidents.field.kind')}>
                {t(`kasl.privacyIncidents.kind.${data.kind}`)}
              </Row>
              <Row label={t('kasl.privacyIncidents.field.knownAt')}>
                {formatDateTime(data.knownAt, locale)}
              </Row>
              {data.breachConfirmedAt !== null && (
                <Row label={t('kasl.privacyIncidents.field.breachConfirmedAt')}>
                  {formatDateTime(data.breachConfirmedAt, locale)}
                </Row>
              )}
              <Row label={t('kasl.privacyIncidents.field.knownHow')}>{data.knownHow}</Row>
              {data.occurredNote !== null && (
                <Row label={t('kasl.privacyIncidents.field.occurredNote')}>{data.occurredNote}</Row>
              )}
              <Row label={t('kasl.privacyIncidents.field.affectedGroups')}>
                {data.affectedGroups
                  .map((group) => t(`kasl.privacyIncidents.group.${group}`))
                  .join(', ')}
              </Row>
              <Row label={t('kasl.privacyIncidents.field.subjectEstimate')}>
                {data.subjectEstimate === null
                  ? t('kasl.privacyIncidents.unknown')
                  : t('kasl.privacyIncidents.people', {
                      count: formatNumber(data.subjectEstimate, locale),
                    })}
                {data.subjectEstimate !== null && data.subjectEstimate < leastSubjects && (
                  <span className="block" data-kasl-incident-estimate-low="">
                    {t('kasl.privacyIncidents.subjectEstimate.low', {
                      people: t(
                        leastSubjects === mostSubjects
                          ? 'kasl.privacyIncidents.people'
                          : 'kasl.privacyIncidents.people.range',
                        {
                          count: formatNumber(leastSubjects, locale),
                          most: formatNumber(mostSubjects, locale),
                        },
                      ),
                    })}
                  </span>
                )}
              </Row>
              <Row label={t('kasl.privacyIncidents.field.sensitiveOrUnique')}>
                {answer(data.sensitiveOrUnique)}
              </Row>
              <Row label={t('kasl.privacyIncidents.field.externalIntrusion')}>
                {answer(data.externalIntrusion)}
              </Row>
              <Row label={t('kasl.privacyIncidents.field.createdBy')}>
                {t('kasl.privacyIncidents.by', {
                  name: data.createdByName,
                  at: formatDateTime(data.createdAt, locale),
                })}
              </Row>
              {data.updatedAt !== null && (
                <Row label={t('kasl.privacyIncidents.field.updatedBy')}>
                  {t('kasl.privacyIncidents.by', {
                    name: data.updatedByName ?? '',
                    at: formatDateTime(data.updatedAt, locale),
                  })}
                </Row>
              )}
            </dl>
            {open && editing === null && (
              <div>
                <Button
                  ref={editInfoRef}
                  onClick={() => {
                    edit('info');
                  }}
                >
                  {t('kasl.privacyIncidents.info.edit')}
                </Button>
              </div>
            )}
          </>
        )}
      </Section>

      <Section ref={reportRef} title={t('kasl.privacyIncidents.section.report')}>
        {editing === 'report' ? (
          <IncidentEditor
            incident={data}
            part="report"
            facts={facts}
            onDone={() => {
              setEditing(null);
              focusAfterRender(editReportRef);
            }}
          />
        ) : (
          <>
            <dl className="flex flex-col gap-2">
              <Row label={t('kasl.privacyIncidents.field.reportStatus')}>
                {t(reportStatusKey(data))}
              </Row>
              {data.reportedAt !== null && (
                <Row label={t('kasl.privacyIncidents.field.reportedAt')}>
                  {formatDateTime(data.reportedAt, locale)}
                </Row>
              )}
              {data.reportNote !== null && (
                <Row label={t(`kasl.privacyIncidents.field.reportNote.${data.reportStatus}`)}>
                  {data.reportNote}
                </Row>
              )}
              {data.externalIntrusion !== 'NO' && (
                <Row label={t('kasl.privacyIncidents.field.intrusionReportStatus')}>
                  {data.intrusionReportStatus === null
                    ? t('kasl.privacyIncidents.intrusion.none')
                    : t(`kasl.privacyIncidents.intrusionStatus.${data.intrusionReportStatus}`)}
                </Row>
              )}
              {data.intrusionReportedAt !== null && (
                <Row label={t('kasl.privacyIncidents.field.intrusionReportedAt')}>
                  {formatDateTime(data.intrusionReportedAt, locale)}
                </Row>
              )}
              {data.intrusionReportNote !== null && data.intrusionReportStatus !== null && (
                <Row
                  label={t(
                    `kasl.privacyIncidents.field.intrusionReportNote.${data.intrusionReportStatus}`,
                  )}
                >
                  {data.intrusionReportNote}
                </Row>
              )}
              {data.lateReason !== null && (
                <Row label={t('kasl.privacyIncidents.field.lateReason')}>{data.lateReason}</Row>
              )}
            </dl>
            {open && reportNowRequired(data) && (
              <div data-kasl-incident-report-required="">
                <Notice tone="warning" title={t('kasl.privacyIncidents.report.nowRequired.title')}>
                  {t('kasl.privacyIncidents.report.nowRequired')}
                </Notice>
              </div>
            )}
            {open && data.kind === 'BREACH' && data.subjectEstimate === null && (
              <p data-kasl-incident-missing-subjects="">
                {t('kasl.privacyIncidents.draft.record.missingSubjects')}
              </p>
            )}
            {open && editing === null && (
              <div>
                <Button
                  ref={editReportRef}
                  onClick={() => {
                    edit('report');
                  }}
                >
                  {t('kasl.privacyIncidents.report.edit')}
                </Button>
              </div>
            )}
          </>
        )}
      </Section>

      <Section title={t('kasl.privacyIncidents.section.notices')}>
        <DataTable
          caption={t('kasl.privacyIncidents.notices.caption')}
          summary={t(
            data.notices.length > 0 && !noticed
              ? 'kasl.privacyIncidents.notices.summary.undelivered'
              : failedMails > 0
                ? 'kasl.privacyIncidents.notices.summary.failed'
                : 'kasl.privacyIncidents.notices.summary',
            {
              total: data.notices.length,
              people: noticedPeople,
              failed: formatNumber(failedMails, locale),
            },
          )}
          empty={t('kasl.privacyIncidents.notices.empty')}
          columns={[
            {
              id: 'sentAt',
              nowrap: true,
              header: t('kasl.privacyIncidents.notices.sentAt'),
              rowHeader: true,
              cell: (notice) => formatDateTime(notice.sentAt, locale),
            },
            {
              id: 'kind',
              header: t('kasl.privacyIncidents.noticeKind'),
              nowrap: true,
              cell: (notice) =>
                t(`kasl.privacyIncidents.draft.kind.${kindCode(notice.kind, notice.purpose)}`),
            },
            {
              id: 'channel',
              header: t('kasl.privacyIncidents.notices.channel'),
              cell: (notice) => channelLabel(notice.channel, channelList, t),
            },
            {
              id: 'recipients',
              nowrap: true,
              align: 'end',
              header: t('kasl.privacyIncidents.notices.recipients'),
              cell: (notice) =>
                notice.recipientCount === null
                  ? t('kasl.privacyIncidents.notices.recipients.none')
                  : t('kasl.privacyIncidents.people', {
                      count: formatNumber(notice.recipientCount, locale),
                    }),
            },
            {
              id: 'detail',
              header: t('kasl.privacyIncidents.notices.detail'),
              cell: (notice) => (
                <NoticeDetail
                  notice={notice}
                  channel={channelLabel(notice.channel, channelList, t)}
                  onShowFailed={() => {
                    setFailedNotice(notice);
                  }}
                />
              ),
            },
            {
              id: 'createdBy',
              header: t('kasl.privacyIncidents.notices.createdBy'),
              cell: (notice) => notice.createdByName,
            },
            {
              id: 'items',
              header: t('kasl.privacyIncidents.notices.items.header'),
              cell: (notice) => (
                <NoticeContents
                  notice={notice}
                  channel={channelLabel(notice.channel, channelList, t)}
                />
              ),
            },
          ]}
          rows={data.notices}
          getRowId={(notice) => String(notice.id)}
          getRowName={(notice) => formatDateTime(notice.sentAt, locale)}
        />
        {data.notices.length > 0 && (
          <HelpParagraph
            subject={t('kasl.privacyIncidents.notices.counting.title')}
            moreHelp={t('kasl.privacyIncidents.notices.counting.more')}
          >
            {t('kasl.privacyIncidents.notices.counting')}
          </HelpParagraph>
        )}
        <MailPendingNotice
          pending={pendingMails}
          refresh={async () => {
            const { data: latest = data } = await incident.refetch({ throwOnError: true });
            return {
              pending: mailCountOf(latest, 'pending'),
              failed: mailCountOf(latest, 'failed'),
            };
          }}
        >
          {/* 종결한 사고에는 기록할 수 없다 */}
          {t(
            open
              ? 'kasl.privacyIncidents.mailPending.body'
              : 'kasl.privacyIncidents.mailPending.body.closed',
            { count: formatNumber(pendingMails, locale) },
          )}
        </MailPendingNotice>
        {/* 전송 중인 채 종결한 이메일이 나중에 실패했다. 대시보드의 할 일이 이 화면으로 보낸다 */}
        {!open && data.untoldFailedMails > 0 && (
          <div data-kasl-incident-mail-failed-closed={data.untoldFailedMails}>
            <Notice tone="danger" title={t('kasl.privacyIncidents.mailFailed.title')}>
              {t('kasl.privacyIncidents.mailFailed.closed', {
                count: formatNumber(data.untoldFailedMails, locale),
              })}
            </Notice>
          </div>
        )}
        {open && (
          <>
            {/* 할 일이므로 다른 방법으로 알린 기록이 모자란 이메일만 센다(목록·대시보드와 같은 수). 실패한 수는 통지 표에 남는다 */}
            {data.untoldFailedMails > 0 && (
              <div data-kasl-incident-mail-failed={data.untoldFailedMails}>
                <Notice tone="danger" title={t('kasl.privacyIncidents.mailFailed.title')}>
                  {t('kasl.privacyIncidents.mailFailed.body', {
                    count: formatNumber(data.untoldFailedMails, locale),
                  })}
                  {failedKinds.some((kind) => kind !== 'NOT_LEAKED') &&
                    ` ${t('kasl.privacyIncidents.mailFailed.resend')}`}
                  {failedKinds.includes('NOT_LEAKED') &&
                    ` ${t('kasl.privacyIncidents.mailFailed.resend.notLeaked')}`}
                </Notice>
              </div>
            )}
            {/* 직접 알림이나 게시가 있으면 이 대상에게도 닿았을 수 있다: 빠졌다고 하지 않고 확인을 부탁한다 */}
            {unrecordedNames !== '' && outsideMail && (
              <Notice tone="info">
                {t('kasl.privacyIncidents.close.coverage.notice', { groups: unrecordedNames })}
              </Notice>
            )}
            {/* 실패한 이메일을 받을 사람에게 모두 알린 기록이 있으면 다시 묻지 않는다 */}
            {undelivered.length > 0 && outsideMail && data.untoldFailedMails > 0 && (
              <Notice tone="info">
                {t('kasl.privacyIncidents.undelivered.outside', { groups: undeliveredNames })}
              </Notice>
            )}
            {undelivered.length > 0 && !outsideMail && (
              <Notice tone="warning" title={t('kasl.privacyIncidents.undelivered.title')}>
                <div className="flex flex-col gap-1" data-kasl-incident-undelivered="">
                  <HelpParagraph
                    subject={t('kasl.privacyIncidents.undelivered.title.short')}
                    basis={lawBasis(
                      'pipa',
                      t('kasl.privacyIncidents.unnotified.body.basis.article'),
                      t('kasl.privacyIncidents.unnotified.body.basis.summary'),
                    )}
                  >
                    {t('kasl.privacyIncidents.undelivered.body', { groups: undeliveredNames })}
                  </HelpParagraph>
                </div>
              </Notice>
            )}
            {unrecordedNames !== '' && !outsideMail && (
              <Notice tone="warning" title={t('kasl.privacyIncidents.unnotified.title')}>
                <div className="flex flex-col gap-1" data-kasl-incident-unnotified="">
                  <HelpParagraph
                    subject={t('kasl.privacyIncidents.unnotified.title.short')}
                    basis={lawBasis(
                      'pipa',
                      t('kasl.privacyIncidents.unnotified.body.basis.article'),
                      t('kasl.privacyIncidents.unnotified.body.basis.summary'),
                    )}
                  >
                    {t('kasl.privacyIncidents.unnotified.body', { groups: unrecordedNames })}
                  </HelpParagraph>
                </div>
              </Notice>
            )}
            {awaiting > 0 && (
              <div data-kasl-incident-awaiting={awaiting}>
                <Notice tone="warning" title={t('kasl.privacyIncidents.awaiting.title')}>
                  {t(
                    data.tally.resultOutsideMail
                      ? 'kasl.privacyIncidents.awaiting.body.outside'
                      : data.kind === 'BREACH'
                        ? 'kasl.privacyIncidents.awaiting.body'
                        : 'kasl.privacyIncidents.awaiting.body.possibility',
                    { count: formatNumber(awaiting, locale) },
                  )}
                </Notice>
              </div>
            )}
            {unknownContacts > 0 && !outsideMail && (
              <Notice tone="warning" title={t('kasl.privacyIncidents.unknownContacts.title')}>
                {t('kasl.privacyIncidents.unknownContacts.body', {
                  count: formatNumber(unknownContacts, locale),
                })}
              </Notice>
            )}
            <h3 className="mt-4 text-lg font-bold">
              {t('kasl.privacyIncidents.draft.section.title')}
            </h3>
            <DraftSummary incident={data} view={view} />
            <h3 className="mt-4 text-lg font-bold">
              {t('kasl.privacyIncidents.draft.send.title')}
            </h3>
            {channelList.length === 0 ? (
              <p>{t('kasl.privacyIncidents.mail.none')}</p>
            ) : (
              <>
                <p>{t('kasl.privacyIncidents.mail.help')}</p>
                <BlockedNotice id="kasl-incident-mail-blocked" reasons={mailBlocked} />
                <ul className="flex flex-col gap-2" data-kasl-incident-channels="">
                  {channelList.map((channel) => (
                    <li key={channel.key} className="flex flex-wrap items-center gap-2">
                      {mailBlocked.length > 0 ? (
                        // 링크는 막을 수 없어 버튼으로 둔다. 초점은 가고 이유가 함께 읽힌다
                        <Button aria-disabled aria-describedby="kasl-incident-mail-blocked">
                          {channel.label}
                        </Button>
                      ) : (
                        <LinkButton to={channelNoticePath(data.id, channel)}>
                          {channel.label}
                        </LinkButton>
                      )}
                      {data.affectedGroups.includes(channel.group) && (
                        <StatusBadge tone="info">
                          {t('kasl.privacyIncidents.mail.affected')}
                        </StatusBadge>
                      )}
                    </li>
                  ))}
                </ul>
              </>
            )}
            <h3 className="mt-4 text-lg font-bold">
              {t('kasl.privacyIncidents.draft.outside.title')}
            </h3>
            <HelpParagraph
              subject={t('kasl.privacyIncidents.draft.outside.title')}
              basis={lawBasis(
                'pipaDecree',
                t('kasl.privacyIncidents.draft.outside.help.basis.article'),
                t('kasl.privacyIncidents.draft.outside.help.basis.summary'),
              )}
            >
              {t('kasl.privacyIncidents.draft.outside.help', {
                days: facts.rules.postingMinDays,
              })}
            </HelpParagraph>
            <div className="flex flex-wrap gap-2">
              {draft !== null && (
                <LinkButton to={noticeDraftPath(data.id, { tab: VARIANT_POSTING })}>
                  {t('kasl.privacyIncidents.draft.posting.open')}
                </LinkButton>
              )}
              <Button
                onClick={() => {
                  setDialog(MANUAL_CHANNEL);
                }}
              >
                {t('kasl.privacyIncidents.manual.title')}
              </Button>
              <Button
                onClick={() => {
                  setDialog(POSTING_CHANNEL);
                }}
              >
                {t('kasl.privacyIncidents.posting.title')}
              </Button>
            </div>
          </>
        )}
      </Section>

      <Section headingRef={closeRef} title={t('kasl.privacyIncidents.section.close')}>
        {open ? (
          <>
            <HelpParagraph
              subject={t('kasl.privacyIncidents.section.close')}
              basis={lawBasis(
                'pipa',
                t('kasl.privacyIncidents.close.help.basis.article'),
                t('kasl.privacyIncidents.close.help.basis.summary'),
              )}
            >
              {t('kasl.privacyIncidents.close.help')}
            </HelpParagraph>
            {blockers.length > 0 ? (
              // 목록은 알림 글(<p>) 안에 둘 수 없어 아래 칸(actions)에 둔다
              <Notice
                tone="info"
                title={t('kasl.privacyIncidents.close.blocked.title')}
                actions={
                  <ul className="list-disc ps-5" data-kasl-incident-close-blockers="">
                    {blockers.map((blocker) => (
                      <li key={blocker}>{blocker}</li>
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
                  {t('kasl.privacyIncidents.close.title')}
                </Button>
              </div>
            )}
          </>
        ) : (
          <>
            <dl className="flex flex-col gap-2">
              {data.closedAt !== null && (
                <Row label={t('kasl.privacyIncidents.field.closedAt')}>
                  {formatDateTime(data.closedAt, locale)}
                </Row>
              )}
              {data.mitigation !== null && (
                <Row label={t('kasl.privacyIncidents.field.mitigation')}>{data.mitigation}</Row>
              )}
            </dl>
            <HelpParagraph
              subject={t('kasl.privacyIncidents.reopen.title')}
              basis={lawBasis(
                'pipaDecree',
                t('kasl.privacyIncidents.reopen.description.basis.article'),
                t('kasl.privacyIncidents.reopen.description.basis.summary'),
              )}
            >
              {t('kasl.privacyIncidents.reopen.description')}
            </HelpParagraph>
            <div>
              <Button
                onClick={() => {
                  setDialog('reopen');
                }}
              >
                {t('kasl.privacyIncidents.reopen.title')}
              </Button>
            </div>
          </>
        )}
      </Section>

      {(dialog === MANUAL_CHANNEL || dialog === POSTING_CHANNEL) && (
        <ManualNoticeDialog
          incident={data}
          draftView={view}
          postingMinDays={facts.rules.postingMinDays}
          channel={dialog}
          onClose={() => {
            setDialog(null);
          }}
        />
      )}
      {failedNotice !== null && (
        <FailedRecipientsDialog
          incident={data}
          notice={failedNotice}
          postingMinDays={facts.rules.postingMinDays}
          onClose={() => {
            setFailedNotice(null);
          }}
        />
      )}
      {dialog === 'close' && (
        <CloseIncidentDialog
          incident={data}
          uncovered={uncovered}
          undelivered={undelivered}
          onClose={() => {
            setDialog(null);
            focusClose();
          }}
        />
      )}
      {dialog === 'reopen' && (
        <ReopenIncidentDialog
          incident={data}
          onClose={() => {
            setDialog(null);
            focusClose();
          }}
        />
      )}
    </WhenSettled>
  );
}
