import { ADMIN_MAIN_ID } from '../../admin/AdminLayout.tsx';
import { useShowFailure } from '../../admin/Failure.tsx';
import { useReportsAdminT } from './messages/index.ts';
import { type UseQueryResult, useQuery, useQueryClient } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { type RefObject, type SyntheticEvent, useId, useRef, useState } from 'react';
import { useNavigate, useParams, useSearchParams } from 'react-router';
import { ConfirmDialog } from '../../admin/AdminDialog.tsx';
import { PersonalDataDownloadCare } from '../../admin/PersonalDataNotice.tsx';
import {
  AdminForm,
  CheckboxField,
  NumberField,
  RadioGroupField,
  SelectField,
  TextAreaField,
  TextField,
  useFormGuard,
} from '../../admin/AdminForm.tsx';
import { useLawBasis } from '../../admin/legal-basis.ts';
import { CheckboxGroupError, HelpParagraph } from '../../ui/form.tsx';
import { type ActionState, useActionStatus } from '../../admin/ActionStatus.tsx';
import { useCan } from '../../admin/auth/AuthProvider.tsx';
import { Button, LinkButton, TextLink } from '../../admin/Button.tsx';
import { DataTable } from '../../admin/DataTable.tsx';
import { FilterApplyButton, FilterBar, FilterBarControls } from '../../admin/FilterBar.tsx';
import { reloadedResultsShown, useManageAction } from '../../admin/manage/actions.ts';
import { FormDialog } from '../../admin/FormDialog.tsx';
import { LeaveGuardScope } from '../../admin/LeaveGuardScope.tsx';
import { Notice } from '../../admin/Notice.tsx';
import { keepSize, paginationOf, usePagingParams } from '../../admin/paging.ts';
import { useFilterDraft } from '../../admin/filter-draft.ts';
import {
  BackLink,
  ErrorState,
  LoadingState,
  WhenSettled,
  PageHeader,
  type ParentPage,
} from '../../admin/parts.tsx';
import { PeriodDownload } from '../../admin/PeriodDownload.tsx';
import { PersonalDataNotice } from '../../admin/PersonalDataNotice.tsx';
import { useTypeNames } from '../../admin/type-names.ts';
import { LEGAL_NOTICES_URL, useSiteApi } from '../../admin/site/site-api.ts';
import { StatusBadge } from '../../admin/StatusBadge.tsx';
import { TargetPicker } from '../../admin/TargetPicker.tsx';
import { isApiError, isConflict } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { focusByCode, useFocusAfterRender, useHeadingFocus } from '../../headless/a11y/focus.tsx';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { formatDate, formatDateTime, formatLocalDateTime, isoDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import {
  AGENCY_CHANNELS,
  type AgencyChannel,
  PERSONAL_CHANNELS,
  REQUEST_KINDS,
  type RequestKind,
  ILLEGAL_FILMING_KINDS,
  type IllegalFilmingKind,
  type AdminReport,
  COPYRIGHT_CLAIMANT,
  ELECTION_CANDIDATE,
  REPORT_AGENCY_PATH,
  REPORTS_MENU,
  REPORTS_PATH,
  REPORTS_URL,
  REPORT_RETENTION_URL,
  REPORT_STATUSES,
  type ReportAction,
  type ReportFormal,
  type ReportStatus,
  type ReviewResult,
  comparesWithMeasure,
  handledMessage,
  holdsContent,
  isIllegalFilming,
  reportActions,
  reportHeldContentUrl,
  reportSameImagesUrl,
  reportPreviewUrl,
  reportPath,
  reportUrl,
  reportsUrl,
  reviewPending,
  useReportsAdminApi,
  thisMonth,
} from './api.ts';
import { legalRequestPath } from './legal-api.ts';
import { QueryFailed, ReportStatusBadge, Row, Section } from './parts.tsx';
import { type ReloadFocus, useReloadedHeading, useReloadFocus } from './reload-focus.ts';

const ALL = '';

type Translate = ReturnType<typeof useReportsAdminT>;

/** 신고 대상의 이름: 기능이 정한 종류의 이름과 글의 번호 */
const targetName = (report: AdminReport, t: Translate) =>
  t('kasl.reports.target', { typeName: report.targetTypeName, id: report.targetId });

/**
 * 신고한 사람의 구분. 저작권 게시중단은 권리주장자의, 선거 관련 삭제 요청은 후보자의 요청일 수 있는데 서버는 기관 요청과 같은
 * 칸에 적으므로 그 값으로 가려낸다
 */
const reporterName = (report: AdminReport, t: Translate) => {
  switch (report.agencyName) {
    case COPYRIGHT_CLAIMANT:
      return t('kasl.reports.reporter.copyrightClaimant');
    case ELECTION_CANDIDATE:
      return t('kasl.reports.reporter.electionCandidate');
    default:
      return t(`kasl.reports.reporter.${report.reporter}`);
  }
};

/** 처리해서 공개 화면에 없는 글: 삭제했거나 가렸거나, 작성자가 지워 내용만 보존 중이거나, 다른 신고·요청이나 다른 사유로 가려져 있다 */
const hiddenFromPublic = (report: AdminReport) =>
  report.status === 'REMOVED' ||
  report.status === 'BLOCKED' ||
  report.deletion !== null ||
  report.blockedByOther ||
  report.targetVisible === false;

/** 목록에 보일 제목의 글자 수. 넘으면 줄임표를 붙인다 */
const TITLE_LENGTH = 30;

const shortTitle = (title: string) =>
  title.length > TITLE_LENGTH ? `${title.slice(0, TITLE_LENGTH).trimEnd()}…` : title;

/**
 * 신고된 글의 제목(짧게) 또는 숨긴 까닭. 불법촬영물 등으로 신고된 글은 언제나, 막은 글은 사이트 설정이 꺼져 있으면
 * 서버가 제목을 보내지 않는다.
 */
function TargetTitle({ report, full = false }: { report: AdminReport; full?: boolean }) {
  const t = useReportsAdminT();
  if (report.targetTitleHidden !== null) {
    return (
      <span className="text-text-muted">
        {t(`kasl.reports.titleHidden.${report.targetTitleHidden}`)}
      </span>
    );
  }
  if (report.targetTitle === null) return null;
  return <span>{full ? report.targetTitle : shortTitle(report.targetTitle)}</span>;
}

function MeasureNote({ report, now }: { report: AdminReport; now: number }) {
  const t = useReportsAdminT();
  const locale = useLocale();
  if (report.status !== 'BLOCKED') return null;
  if (reviewPending(report)) return <span>{t('kasl.reports.review.pending')}</span>;
  if (report.measureUntil === null) {
    return report.autoBlocked ? <span>{t('kasl.reports.measure.auto')}</span> : null;
  }
  const until = formatDateTime(report.measureUntil, locale);
  // 기간이 끝나도 저절로 풀리지 않는다: 삭제하거나 풀어야 한다는 것을 글로 알린다
  return Date.parse(report.measureUntil) <= now ? (
    // 긴 글이라 배지가 아니라 줄이 바뀌는 글로 둔다(좁은 화면에서 넘치지 않게). 색만이 아니라 굵기와 글로 알린다
    <strong className="text-danger">{t('kasl.reports.measure.expired', { until })}</strong>
  ) : (
    <span>{t('kasl.reports.measure.until', { until })}</span>
  );
}

/**
 * 정식 신고의 결과 통지 기한을 넘겼다는 표시. 넘겼는지와 날수는 서버가 사이트 날짜로 정해 보낸다(브라우저 시계로 셈하지 않는다).
 * 사전조치의무사업자(질문 7이 "예", `extensionLimited`)면 법정 기한(유통방지 고시 제5조 ③)이라 "법정 기한"으로 적는다.
 * 결과를 알린 뒤에는 서버가 `overdue`를 거짓으로 보내 보이지 않는다. 색만이 아니라 굵기와 글로 알린다(목록 칸에서도 글로 읽힌다)
 */
function NoticeOverdue({ report }: { report: AdminReport }) {
  const t = useReportsAdminT();
  const locale = useLocale();
  const notice = report.notice;
  if (notice === null || !notice.overdue) return null;
  return (
    <strong className="text-danger">
      {t(
        notice.extensionLimited
          ? 'kasl.reports.notice.overdue.legal'
          : 'kasl.reports.notice.overdue',
        {
          count: notice.overdueDays,
          due: formatDate(notice.extendedUntil ?? notice.dueOn, locale),
        },
      )}
    </strong>
  );
}

/**
 * 신고 목록 (`/reports`, 메뉴 `reports`). 최근 신고부터, 상태로 거른다. 신고한 사람은 회원·비회원·기관의 구분만 보인다.
 * 불법촬영물 등의 신고는 접수하면서 글이 바로 가려져 "막음" 상태로 온다(바로 차단 표시). 정식 신고는 "정식 신고"로 표시한다.
 * 위쪽에 기관 요청 등록(`UPDATE`)과 신고 기록 내려받기(`EXPORT`, 재인증·사유)가 있다.
 */
export function ReportListPage() {
  const t = useReportsAdminT();
  const locale = useLocale();
  const api = useReportsAdminApi();
  const canUpdate = useCan(`${REPORTS_MENU}:UPDATE`);
  const canExport = useCan(`${REPORTS_MENU}:EXPORT`);
  const [params, setParams] = useSearchParams();
  const paging = usePagingParams();
  const [now] = useState(() => Date.now());
  const requested = params.get('status') ?? ALL;
  const status = (REPORT_STATUSES as readonly string[]).includes(requested)
    ? (requested as ReportStatus)
    : ALL;
  // 삭제 요청으로 내용을 잠가 둔 신고만: 오래 남은 것을 알리는 점검 알림에서 찾아 들어온다
  const held = params.get('held') === 'true';
  // 결과 통지 기한을 넘겼는데 아직 알리지 않은 정식 신고만. 넘겼는지는 서버가 정한다
  const overdue = params.get('overdue') === 'true';
  const { draft, setDraft, willApply } = useFilterDraft<{
    status: string;
    held: boolean;
    overdue: boolean;
  }>({ status, held, overdue }, `${status}:${held}:${overdue}`);
  const reports = useQuery({
    queryKey: apiKey(reportsUrl(status, paging.page, { held, overdue }, paging.size)),
    queryFn: ({ signal }) =>
      api.reports(status, paging.page, { held, overdue }, paging.size, { signal }),
    placeholderData: (previous) => previous,
  });
  // 처리를 마친 기록이 언제 자동으로 파기되는지: 사이트가 시스템 설정에서 고른 햇수다. 사전조치의무사업자면 불법촬영물등 신고는 3년
  const retention = useQuery({
    queryKey: apiKey(REPORT_RETENTION_URL),
    queryFn: ({ signal }) => api.reportRetention({ signal }),
    staleTime: Infinity,
  });
  // 보관 햇수가 늦게 오면 설명이 늘어 아래의 필터 폼이 밀린다: 첫 응답이 모두 온 뒤 한 번에 보인다
  const settled = useFirstLoadsSettled(!reports.isPending);

  if (reports.isPending) return <WhenSettled settled={false} />;
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={t('kasl.reports.title')}
        description={
          retention.data === undefined
            ? t('kasl.reports.description')
            : `${t('kasl.reports.description')} ${
                retention.data.illegalFilmingYears > retention.data.years
                  ? t('kasl.reports.retention.illegalFilming', {
                      years: retention.data.years,
                      illegalYears: retention.data.illegalFilmingYears,
                    })
                  : t('kasl.reports.retention', { years: retention.data.years })
              }`
        }
        {...(retention.data === undefined
          ? {}
          : { descriptionMore: t('kasl.reports.retention.more') })}
        {...(canUpdate || canExport
          ? {
              actions: (
                <>
                  {canExport && <ReportExport />}
                  {canUpdate && (
                    <LinkButton to={REPORT_AGENCY_PATH}>
                      {t('kasl.reports.agency.title')}
                    </LinkButton>
                  )}
                </>
              ),
            }
          : {})}
      />
      <PersonalDataNotice />
      <AdminForm
        role="search"
        aria-label={t('kasl.reports.filter.form')}
        className="mb-4"
        onSubmit={(event) => {
          event.preventDefault();
          willApply(`${draft.status}:${draft.held}:${draft.overdue}`);
          setParams({
            ...(draft.status === ALL ? {} : { status: draft.status }),
            ...(draft.held ? { held: 'true' } : {}),
            ...(draft.overdue ? { overdue: 'true' } : {}),
            ...keepSize(params),
          });
        }}
      >
        <FilterBar>
          <SelectField
            label={t('kasl.reports.field.status')}
            value={draft.status}
            onChange={(next) => {
              setDraft((current) => ({ ...current, status: next }));
            }}
            options={[
              { value: ALL, label: t('kasl.reports.filter.all') },
              ...REPORT_STATUSES.map((value) => ({
                value,
                label: t(`kasl.reports.status.${value}`),
              })),
            ]}
          />
          <FilterBarControls checkbox>
            {/* 체크박스 둘은 한 칸에 위아래로 둔다(칸을 늘리면 [적용]이 다음 줄로 밀린다) */}
            <div className="flex flex-col gap-2">
              <CheckboxField
                label={t('kasl.reports.filter.held')}
                value={draft.held}
                onChange={(next) => {
                  setDraft((current) => ({ ...current, held: next }));
                }}
              />
              <CheckboxField
                label={t('kasl.reports.filter.overdue')}
                value={draft.overdue}
                onChange={(next) => {
                  setDraft((current) => ({ ...current, overdue: next }));
                }}
              />
            </div>
          </FilterBarControls>
          <FilterBarControls>
            <FilterApplyButton />
          </FilterBarControls>
        </FilterBar>
      </AdminForm>
      {reports.isError ? (
        <ErrorState onRetry={() => void reports.refetch()} />
      ) : (
        <DataTable
          busy={reports.isPlaceholderData}
          caption={t('kasl.reports.list.caption')}
          summary={t('kasl.reports.list.summary', { total: reports.data.totalItems })}
          empty={t(
            held
              ? 'kasl.reports.emptyHeld'
              : overdue
                ? 'kasl.reports.emptyOverdue'
                : status === ALL
                  ? 'kasl.reports.empty'
                  : 'kasl.reports.emptyFiltered',
          )}
          columns={[
            {
              id: 'target',
              header: t('kasl.reports.field.target'),
              rowHeader: true,
              cell: (report) => (
                <span className="flex flex-col">
                  <TextLink to={reportPath(report.id)}>{targetName(report, t)}</TextLink>
                  <TargetTitle report={report} />
                </span>
              ),
            },
            {
              // 사유 이름에는 긴 것("권리 침해(명예훼손, 사생활 침해, 저작권 등)")이 있어 띄어쓰기에서 줄을 바꾼다
              id: 'reason',
              header: t('kasl.reports.field.reason'),
              // 처리 중 불법촬영물등으로 표시한 신고는 접수 사유 아래에 글자로 알린다(색만으로 가르지 않는다)
              cell: (report) =>
                report.illegalMarkedAt === null ? (
                  t(`kasl.report.reason.${report.reason}`)
                ) : (
                  <span className="flex flex-col">
                    <span>{t(`kasl.report.reason.${report.reason}`)}</span>
                    <span>{t('kasl.reports.mark.marked')}</span>
                  </span>
                ),
            },
            {
              // 배지 여럿과 조치 설명이 함께 들어가 배지 사이에서 줄을 바꾼다(배지 하나는 줄을 바꾸지 않는다)
              id: 'status',
              header: t('kasl.reports.field.status'),
              cell: (report) => (
                <span className="flex flex-wrap items-center gap-2">
                  <ReportStatusBadge status={report.status} illegal={isIllegalFilming(report)} />
                  {report.autoBlocked && (
                    <StatusBadge tone="danger">{t('kasl.reports.autoBlocked')}</StatusBadge>
                  )}
                  {report.formal && (
                    <StatusBadge tone="info">{t('kasl.reports.formal.badge')}</StatusBadge>
                  )}
                  {holdsContent(report) && (
                    <StatusBadge tone="warning">{t('kasl.reports.held.badge')}</StatusBadge>
                  )}
                  <MeasureNote report={report} now={now} />
                  <NoticeOverdue report={report} />
                </span>
              ),
            },
            {
              id: 'reporter',
              nowrap: true,
              header: t('kasl.reports.field.reporter'),
              cell: (report) => reporterName(report, t),
            },
            {
              id: 'createdAt',
              nowrap: true,
              // 칸에서 KST를 뺀다. 한국 시간은 영어 등의 열 머리에만 밝힌다
              header: t('kasl.reports.field.createdAtKst'),
              cell: (report) => formatLocalDateTime(report.createdAt, locale),
            },
          ]}
          rows={reports.data.items}
          getRowId={(report) => String(report.id)}
          getRowName={(report) => targetName(report, t)}
          pagination={paginationOf(paging, reports.data)}
        />
      )}
    </WhenSettled>
  );
}

/**
 * 신고 기록 내려받기 (유통방지 고시 제5조 ④): 불법촬영물 등 신고의 신고서와 처리 결과를 CSV로 받는다.
 * 목록 위의 버튼이 기간과 사유를 받는 대화상자를 연다. 정식 신고는 서식의 칸(성명·연락처)이 담기므로 개인정보 내려받기 규칙을 따른다: 사유를 묻고, 서버가 재인증을 요구하면 재인증 창이 뜬다.
 */
function ReportExport() {
  const t = useReportsAdminT();
  const api = useReportsAdminApi();
  return (
    <PeriodDownload
      label={t('kasl.reports.export.download')}
      description={
        <>
          <p>{t('kasl.reports.export.description')}</p>
          <p className="mt-2">{t('kasl.reports.export.reason')}</p>
          <PersonalDataDownloadCare />
        </>
      }
      periodHelp={t('kasl.reports.export.period.help')}
      initial={thisMonth}
      fallbackName="illegal-filming-reports.csv"
      download={(from, to, reason) => api.exportReports(from, to, reason)}
    />
  );
}

/**
 * 관리자가 대신 등록하는 삭제 요청 (`/reports/agency`, 메뉴 `reports`의 `UPDATE`). 등록하면 그 글이 바로 가려진다.
 * 기관·단체 요청(시행령 제30조의5 ①): 성폭력피해상담소, 한국여성인권진흥원 등에서 이메일·공문으로 온 요청.
 * 개인 요청: 신고 버튼을 누를 수 없는 사람(회원만 보는 글과 그 댓글을 볼 수 없는 피해자 등)이 1:1 문의·이메일·전화로 알려 온 요청.
 * 요청한 사람의 이름·연락처는 받지 않는다(기관 이름 칸이 없고 안내 문구를 보인다).
 */
export function ReportAgencyPage() {
  const t = useReportsAdminT();
  const api = useReportsAdminApi();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const types = useQuery({
    queryKey: apiKey(`${REPORTS_URL}/target-types`),
    queryFn: ({ signal }) => api.reportTargetTypes({ signal }),
  });
  const { typeName, settled: named } = useTypeNames();
  const [kind, setKind] = useState<RequestKind>('AGENCY');
  const personal = kind === 'PERSONAL';
  const channels: readonly AgencyChannel[] = personal ? PERSONAL_CHANNELS : AGENCY_CHANNELS;
  const [targetType, setTargetType] = useState('');
  const [targetId, setTargetId] = useState('');
  const [agencyName, setAgencyName] = useState('');
  const [channel, setChannel] = useState<AgencyChannel | ''>('');
  const [kinds, setKinds] = useState<ReadonlySet<IllegalFilmingKind>>(new Set());
  const [detail, setDetail] = useState('');
  const [errors, setErrors] = useState<Partial<Record<AgencyField, string>>>({});
  const targetTypeRef = useRef<HTMLElement>(null);
  const targetIdRef = useRef<HTMLButtonElement>(null);
  const agencyNameRef = useRef<HTMLInputElement>(null);
  const channelRef = useRef<HTMLInputElement>(null);
  const kindsRef = useRef<HTMLInputElement>(null);
  const guard = useFormGuard();
  const { busy, run } = useManageAction();

  const show = (found: Partial<Record<AgencyField, string>>) => {
    setErrors(found);
    const first = AGENCY_FIELDS.find((field) => found[field] !== undefined);
    const refOf = {
      targetType: targetTypeRef,
      targetId: targetIdRef,
      agencyName: agencyNameRef,
      channel: channelRef,
      illegalKinds: kindsRef,
    };
    const target = first === undefined ? null : refOf[first].current;
    if (target !== null) focusByCode(target);
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: Partial<Record<AgencyField, string>> = {};
    const id = Number(targetId);
    if (targetType === '') found.targetType = t('kasl.reports.agency.targetType.required');
    else if (targetId === '') found.targetId = t('kasl.reports.agency.targetId.required');
    if (!personal && agencyName.trim() === '') {
      found.agencyName = t('kasl.reports.agency.name.required');
    }
    if (channel === '') found.channel = t('kasl.reports.agency.channel.required');
    if (kinds.size === 0) found.illegalKinds = t('kasl.reports.agency.kinds.required');
    if (Object.keys(found).length > 0 || channel === '') {
      show(found);
      return;
    }
    setErrors({});
    run(
      async () => {
        try {
          const created = await api.registerAgencyReport({
            requestKind: kind,
            targetType,
            targetId: id,
            ...(personal ? {} : { agencyName: agencyName.trim() }),
            channel,
            illegalKinds: ILLEGAL_FILMING_KINDS.filter((kind) => kinds.has(kind)),
            ...(detail.trim() === '' ? {} : { detail: detail.trim() }),
          });
          guard.saved();
          await queryClient.invalidateQueries({ queryKey: [REPORTS_URL] });
          void navigate(reportPath(created.id));
          return t(personal ? 'kasl.reports.agency.done.PERSONAL' : 'kasl.reports.agency.done');
        } catch (error) {
          const fields = fieldErrorsFromApi<Record<AgencyField, string>>(error);
          if (fields !== undefined) {
            show(fields);
            return null;
          }
          throw error;
        }
      },
      { keepOnNavigate: true },
    );
  };

  if (!named) return <LoadingState />;
  return (
    <>
      <PageHeader
        title={t('kasl.reports.agency.title')}
        description={t('kasl.reports.agency.description')}
        parent={{ to: REPORTS_PATH, label: t('kasl.reports.title') }}
      />
      <AdminForm guardLeave={guard} onSubmit={submit}>
        <RadioGroupField
          label={t('kasl.reports.agency.kind')}
          name="requestKind"
          required
          value={kind}
          onChange={(value) => {
            const next = value as RequestKind;
            setKind(next);
            // 구분마다 고를 수 있는 경로가 다르다: 새 구분에 없는 경로는 비운다
            const allowed: readonly AgencyChannel[] =
              next === 'PERSONAL' ? PERSONAL_CHANNELS : AGENCY_CHANNELS;
            if (channel !== '' && !allowed.includes(channel)) setChannel('');
            setErrors({});
          }}
          options={REQUEST_KINDS.map((value) => ({
            value,
            label: t(`kasl.reports.agency.kind.${value}`),
          }))}
        />
        {personal && <Notice>{t('kasl.reports.agency.personalNotice')}</Notice>}
        <SelectField
          label={t('kasl.reports.agency.targetType')}
          required
          value={targetType}
          error={errors.targetType}
          inputRef={targetTypeRef}
          onChange={(next) => {
            setTargetType(next);
            // 종류가 바뀌면 고른 글을 비우고 찾기를 새로 연다
            setTargetId('');
          }}
          options={[
            { value: '', label: t('kasl.reports.agency.targetType.choose') },
            ...(types.data ?? []).map((value) => ({ value, label: typeName(value) })),
          ]}
        />
        {/* 게시물은 번호를 적지 않고 고른 종류에서 찾아 고른다 */}
        {targetType !== '' && (
          <TargetPicker
            key={targetType}
            type={targetType}
            typeName={typeName(targetType)}
            written
            label={t('kasl.reports.agency.targetId')}
            help={t('kasl.reports.agency.targetId.help')}
            moreHelp={t('kasl.reports.agency.targetId.help.more')}
            required
            value={targetId === '' ? [] : [targetId]}
            error={errors.targetId}
            inputRef={targetIdRef}
            onChange={(ids) => {
              setTargetId(ids[0] ?? '');
            }}
            search={(...request) => api.searchReportTargets(targetType, ...request)}
          />
        )}
        {!personal && (
          <TextField
            label={t('kasl.reports.agency.name')}
            help={t('kasl.reports.agency.name.help')}
            required
            maxLength={100}
            autoComplete="organization"
            value={agencyName}
            error={errors.agencyName}
            inputRef={agencyNameRef}
            onChange={setAgencyName}
          />
        )}
        <RadioGroupField
          label={t('kasl.reports.agency.channel')}
          name="channel"
          required
          value={channel}
          error={errors.channel}
          inputRef={channelRef}
          onChange={(value) => {
            setChannel(value as AgencyChannel);
          }}
          options={channels.map((value) => ({
            value,
            label: t(`kasl.reports.agency.channel.${value}`),
          }))}
        />
        <KindsField
          value={kinds}
          error={errors.illegalKinds}
          inputRef={kindsRef}
          onChange={setKinds}
        />
        <TextAreaField
          label={t('kasl.reports.agency.detail')}
          optional
          help={t(
            personal
              ? 'kasl.reports.agency.detail.help.PERSONAL'
              : 'kasl.reports.agency.detail.help',
          )}
          rows={3}
          maxLength={1000}
          autoComplete="off"
          value={detail}
          onChange={setDetail}
        />
        <Notice tone="warning">{t('kasl.reports.agency.blockNotice')}</Notice>
        <div>
          <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
            {t('kasl.reports.agency.submit')}
          </Button>
        </div>
        <p role="status">{busy ? t('kasl.content.working') : ''}</p>
      </AdminForm>
    </>
  );
}

const AGENCY_FIELDS = ['targetType', 'targetId', 'agencyName', 'channel', 'illegalKinds'] as const;
type AgencyField = (typeof AGENCY_FIELDS)[number];

function KindsField({
  value,
  error,
  inputRef,
  onChange,
  legend,
}: {
  value: ReadonlySet<IllegalFilmingKind>;
  error: string | undefined;
  inputRef: RefObject<HTMLInputElement | null>;
  onChange: (value: ReadonlySet<IllegalFilmingKind>) => void;
  /** 묶음의 이름. 없으면 "신고·삭제 요청 사유" */
  legend?: string;
}) {
  const t = useReportsAdminT();
  const errorId = useId();
  return (
    <fieldset className="flex flex-col gap-2">
      <legend className="mb-1 font-bold">
        {legend ?? t('kasl.reports.field.illegalKinds')}
        {` (${t('kasl.a11y.required')})`}
      </legend>
      {ILLEGAL_FILMING_KINDS.map((kind, index) => (
        <CheckboxField
          key={kind}
          label={t(`kasl.report.illegalKind.${kind}`)}
          value={value.has(kind)}
          {...(index === 0 ? { inputRef } : {})}
          error={error}
          errorAt={errorId}
          announceError={index === 0}
          onChange={(checked) => {
            const next = new Set(value);
            if (checked) next.add(kind);
            else next.delete(kind);
            onChange(next);
          }}
        />
      ))}
      <CheckboxGroupError id={errorId} error={error} />
    </fieldset>
  );
}

/**
 * 신고 상세와 처리 (`/reports/:id`). 조치는 지금 상태와 사유에서 할 수 있는 것만 고르게 한다(`reportActions`).
 * 불법촬영물 사유로 막은 글을 풀거나 조치하지 않을 때는 "직접 확인했고 불법촬영물이 아님"을 체크해야 하고, 판단이 어려우면 심의를 요청한다.
 * 처리 내용(메모)은 꼭 적는다. 다른 사람이 먼저 처리했으면(409) 그 글을 알리고, 쓰던 내용은 [최신 내용 다시 불러오기]를 누를 때까지 남긴다.
 */
export function ReportDetailPage() {
  const t = useReportsAdminT();
  const api = useReportsAdminApi();
  const id = Number(useParams()['id']);
  const valid = Number.isSafeInteger(id) && id > 0;
  // 버전이 바뀌면 상세를 새로 그리므로, 처리한 구역이 새 화면에서 제목으로 초점을 받게 여기에 적어 둔다
  const reloadFocus = useReloadFocus<ReportPlace>();
  const report = useQuery({
    queryKey: apiKey(reportUrl(id)),
    queryFn: ({ signal }) => api.report(id, { signal }),
    enabled: valid,
  });
  // 법적 안내·잠가 둔 내용·같은 이미지를 쓰는 글은 따로 온다. 늦게 온 것이 위를 늘려 조치 라디오를 밀지 않게 모두 온 뒤 보인다.
  // 처리해 버전이 바뀌어 상세를 새로 만들어도 다시 감추지 않게 여기(상세 밖)에서 센다
  const settled = useFirstLoadsSettled(!report.isPending, id);
  const back: ParentPage = { to: REPORTS_PATH, label: t('kasl.reports.title') };
  if (!valid || isApiError(report.error, 'not-found')) {
    return (
      <>
        <PageHeader
          title={t('kasl.reports.notFound.title')}
          description={t('kasl.reports.notFound.body')}
        />
        <BackLink {...back} />
      </>
    );
  }
  if (report.isPending) return <WhenSettled settled={false} />;
  if (isLoadFailed(report)) {
    return (
      <QueryFailed
        title={t('kasl.reports.detail.title')}
        error={report.error}
        onRetry={() => void report.refetch()}
      />
    );
  }
  // 다른 신고면 새로 시작한다
  return (
    <WhenSettled settled={settled}>
      <LeaveGuardScope key={report.data.id}>
        <ReportDetail report={report.data} query={report} reloadFocus={reloadFocus} />
      </LeaveGuardScope>
    </WhenSettled>
  );
}

/**
 * 운영 주체의 법적 성격에 따른 안내: 아청법 제34조 ②의 신고의무 기관이면 성착취물 신고에 수사기관 신고 의무를,
 * 권리침해 삭제요청이면 임시조치(정보통신망법 제44조의2)가 의무인지를 알린다. 판단을 못 불러오면 그리지 않는다.
 */
function LegalDuties({ report }: { report: AdminReport }) {
  const t = useReportsAdminT();
  const lawBasis = useLawBasis();
  const api = useSiteApi();
  const notices = useQuery({
    queryKey: apiKey(LEGAL_NOTICES_URL),
    queryFn: ({ signal }) => api.legalNotices(signal),
    retry: false,
  });
  if (notices.data === undefined) return null;
  const child =
    notices.data.childProtectionReporter &&
    report.illegalKinds.includes('CHILD_SEXUAL_EXPLOITATION');
  return (
    <>
      {child && (
        <div data-kasl-legal-child-protection="">
          <Notice tone="danger">
            <HelpParagraph
              subject={t('kasl.reports.legal.childProtection.subject')}
              basis={lawBasis(
                'youthSexProtectionAct',
                t('kasl.reports.legal.childProtection.basis.article'),
                t('kasl.reports.legal.childProtection.basis.summary'),
              )}
            >
              {t('kasl.reports.legal.childProtection')}
            </HelpParagraph>
          </Notice>
        </div>
      )}
      {report.formal && (
        <Notice tone="info">
          <HelpParagraph
            subject={t('kasl.reports.legal.temporaryMeasure')}
            basis={lawBasis(
              'networkAct',
              t('kasl.reports.legal.temporaryMeasure.duty.basis.article'),
              t('kasl.reports.legal.temporaryMeasure.duty.basis.summary'),
            )}
          >
            {t(
              notices.data.provider
                ? 'kasl.reports.legal.temporaryMeasure.duty'
                : 'kasl.reports.legal.temporaryMeasure.voluntary',
            )}
          </HelpParagraph>
        </Notice>
      )}
    </>
  );
}

/**
 * 방송미디어통신심의위원회에 심의를 요청할 수 있는 사이트인지(부가통신사업자, `LegalNotices.illegalFilmingReview`).
 * 판단을 못 불러오면 고를 수 없게 둔다: 서버도 같은 조건으로 막는다
 */
function useReviewAllowed(): boolean {
  const api = useSiteApi();
  const notices = useQuery({
    queryKey: apiKey(LEGAL_NOTICES_URL),
    queryFn: ({ signal }) => api.legalNotices(signal),
    retry: false,
  });
  return notices.data?.illegalFilmingReview === true;
}

/** 위원회의 조치의무사업자 전용 심의요청 화면 */
const REVIEW_REQUEST_URL = 'https://report.kocsc.or.kr/report/digitalSexualAssaultCp';

/** 처리한 뒤 초점을 받을 구역: 처리 기록, 결과 통지 */
type ReportPlace = 'handled' | 'notice';

const IDLE: ActionState = { kind: 'idle' };

/** 처리 대화상자가 받는 것 */
interface DialogPartProps {
  /** 대화상자를 연 때의 신고. 저장할 때 보낼 버전도 여기서 읽는다 */
  report: AdminReport;
  reloadFocus: ReloadFocus<ReportPlace>;
  /** 409: 최신 내용을 불러온다. 쓰던 칸은 그대로 둔다 */
  onConflict: () => Promise<unknown>;
  /** 처리한 결과의 글. 초점이 가는 구역(`place`)의 제목 아래에 보인다 */
  onResult: (place: ReportPlace, text: string) => void;
  /** 연 뒤에 다른 곳에서 먼저 바뀌었으면 최신 내용으로 다시 연다 */
  onReload: (() => void) | undefined;
  onClose: () => void;
}

/** 열어 둔 처리 대화상자. 여는 동안 다른 관리자가 처리해도 칸이 사라지지 않게 연 때의 신고를 붙들어 둔다 */
interface OpenedPart {
  part: 'handle' | 'extend';
  report: AdminReport;
}

function ReportDetail({
  report,
  query,
  reloadFocus,
}: {
  report: AdminReport;
  query: UseQueryResult<AdminReport>;
  reloadFocus: ReloadFocus<ReportPlace>;
}) {
  const t = useReportsAdminT();
  const locale = useLocale();
  const canUpdate = useCan(`${REPORTS_MENU}:UPDATE`);
  const [now] = useState(() => Date.now());
  const reviewAllowed = useReviewAllowed();
  const actions = reportActions(report, reviewAllowed);
  const handledRef = useReloadedHeading(reloadFocus, report, 'handled');
  const noticeRef = useReloadedHeading(reloadFocus, report, 'notice');
  const showFailure = useShowFailure();
  const focusAfterRender = useFocusAfterRender();
  const [opened, setOpened] = useState<OpenedPart | null>(null);
  // 처리하면 버튼이 새로 그려지고 초점이 그 구역의 제목으로 간다. 결과도 그 제목 아래에 보인다: 대화상자 안에 두면 함께 사라진다
  const result = useActionStatus();
  const [resultPlace, setResultPlace] = useState<ReportPlace>('handled');
  const statusOf = (place: ReportPlace) => (place === resultPlace ? result.state : IDLE);
  const open = (part: OpenedPart['part']) => {
    // 앞의 결과를 지운다
    if (result.state.kind !== 'idle') result.reset();
    setOpened({ part, report });
  };
  const stale = opened !== null && opened.report.version !== report.version;
  /** 그 신고에서 할 수 있는 일이 남아 있는지 */
  const possible = (part: OpenedPart['part'], each: AdminReport) =>
    part === 'handle' ? reportActions(each, reviewAllowed).length > 0 : noticeExtendable(each);
  const close = () => {
    setOpened(null);
    // 여는 동안 다른 관리자가 처리해 연 버튼이 사라졌으면 본문으로 간다
    focusAfterRender(() =>
      document.activeElement === document.body ? document.getElementById(ADMIN_MAIN_ID) : null,
    );
  };
  const dialog: DialogPartProps = {
    report: opened?.report ?? report,
    reloadFocus,
    onConflict: async () => {
      const { data } = await query.refetch();
      return data !== undefined && data.version !== opened?.report.version ? 'kept' : 'reloaded';
    },
    onResult: (at, text) => {
      setResultPlace(at);
      result.finish(text);
    },
    onReload: stale
      ? () => {
          query.refetch({ throwOnError: true }).then(({ data }) => {
            if (data === undefined) return;
            if (possible(opened.part, data)) setOpened({ ...opened, report: data });
            else close();
          }, showFailure);
        }
      : undefined,
    onClose: close,
  };
  // 최신 내용으로 다시 열면 칸을 새로 만든다
  const dialogKey = opened?.report.version;
  const measureExpired =
    report.status === 'BLOCKED' &&
    report.measureUntil !== null &&
    Date.parse(report.measureUntil) <= now;

  return (
    <>
      <PageHeader
        title={t('kasl.reports.detail.heading', { target: targetName(report, t) })}
        parent={{ to: REPORTS_PATH, label: t('kasl.reports.title') }}
      />
      <PersonalDataNotice />
      <Section title={t('kasl.reports.section.report')}>
        <dl className="flex flex-col gap-2">
          <Row label={t('kasl.reports.field.status')}>
            <ReportStatusBadge status={report.status} illegal={isIllegalFilming(report)} />
            {report.autoBlocked && (
              <StatusBadge tone="danger">{t('kasl.reports.autoBlocked')}</StatusBadge>
            )}
            <MeasureNote report={report} now={now} />
            <NoticeOverdue report={report} />
          </Row>
          <Row label={t('kasl.reports.field.target')}>
            <span className="flex flex-col">
              <span>{targetName(report, t)}</span>
              <TargetTitle report={report} full />
            </span>
          </Row>
          {report.location !== null && (
            <Row label={t('kasl.reports.field.location')}>
              {/* 본문은 기능이 미리보기를 주면 아래 "신고된 글의 내용"에 글자로만 보인다. 그 밖의 것(화면에서의 모양)은 공개 화면에서 연다 */}
              <span className="flex flex-col">
                <span className="break-all">{report.location}</span>
                {/^https?:\/\//u.test(report.location) &&
                  (hiddenFromPublic(report) ? (
                    <span className="text-text-muted">{t('kasl.reports.location.hidden')}</span>
                  ) : (
                    <span>
                      <TextLink href={report.location} newWindow data-kasl-report-location="">
                        {t('kasl.reports.location.open')}
                      </TextLink>
                    </span>
                  ))}
              </span>
            </Row>
          )}
          <Row
            label={t(
              report.illegalMarkedAt === null
                ? 'kasl.reports.field.reason'
                : 'kasl.reports.field.receivedReason',
            )}
          >
            {t(`kasl.report.reason.${report.reason}`)}
          </Row>
          {report.illegalMarkedAt !== null && (
            <Row label={t('kasl.reports.field.illegalMark')}>
              {t('kasl.reports.mark.markedAt', {
                at: formatDateTime(report.illegalMarkedAt, locale),
              })}
            </Row>
          )}
          {report.illegalKinds.length > 0 && (
            <Row label={t('kasl.reports.field.illegalKinds')}>
              <ul className="list-disc pl-5">
                {report.illegalKinds.map((kind) => (
                  <li key={kind}>{t(`kasl.report.illegalKind.${kind}`)}</li>
                ))}
              </ul>
            </Row>
          )}
          <Row label={t('kasl.reports.field.detail')}>
            {report.detail ?? t('kasl.reports.detail.none')}
          </Row>
          <Row label={t('kasl.reports.field.reporter')}>
            {reporterName(report, t)}
            {report.agencyName !== null &&
              report.agencyName !== COPYRIGHT_CLAIMANT &&
              report.agencyName !== ELECTION_CANDIDATE &&
              ` · ${report.agencyName}`}
            {report.agencyChannel !== null &&
              ` (${t(`kasl.reports.agency.channel.${report.agencyChannel}`)})`}
          </Row>
          <Row label={t('kasl.reports.field.contact')}>
            {t(
              report.formal
                ? 'kasl.reports.contact.formal'
                : report.reporterContact
                  ? 'kasl.reports.contact.email'
                  : 'kasl.reports.contact.none',
            )}
          </Row>
          <Row label={t('kasl.reports.field.createdAt')}>
            {formatDateTime(report.createdAt, locale)}
          </Row>
          {report.authorHideNotice !== null && (
            <Row label={t('kasl.reports.field.authorNotice')}>
              <span className="flex flex-col">
                <span>{t(`kasl.reports.authorNotice.hide.${report.authorHideNotice}`)}</span>
                {report.authorReleaseNotice !== null && (
                  <span>
                    {t(`kasl.reports.authorNotice.release.${report.authorReleaseNotice}`)}
                  </span>
                )}
              </span>
            </Row>
          )}
        </dl>
        {report.autoBlocked && report.status === 'BLOCKED' && !reviewPending(report) && (
          <Notice tone="warning">{t('kasl.reports.autoBlocked.body')}</Notice>
        )}
        {report.autoBlockSkipped !== null && report.status === 'OPEN' && (
          <Notice tone="warning">
            {t(`kasl.reports.autoBlockSkipped.${report.autoBlockSkipped}`)}
            {report.targetVisible === true && ` ${t('kasl.reports.autoBlockSkipped.visible')}`}
          </Notice>
        )}
        {measureExpired && <Notice tone="warning">{t('kasl.reports.measure.noExtension')}</Notice>}
        <LegalDuties report={report} />
      </Section>

      {report.targetPreview !== null && (
        <PreviewSection key={report.targetPreview} report={report} mode={report.targetPreview} />
      )}
      {report.deletion !== null && <DeletionSection report={report} />}
      {report.formal && <FormalSection report={report} />}
      <SameImagesSection report={report} />
      {report.review !== null && (
        <Section title={t('kasl.reports.section.review')}>
          <dl className="flex flex-col gap-2">
            <Row label={t('kasl.reports.review.requestedOn')}>
              {formatDate(report.review.requestedOn, locale)}
            </Row>
            <Row label={t('kasl.reports.review.repliedOn')}>
              {report.review.repliedOn === null
                ? t('kasl.reports.review.waiting')
                : formatDate(report.review.repliedOn, locale)}
            </Row>
            <Row label={t('kasl.reports.review.result')}>
              {report.review.result === null
                ? t('kasl.reports.review.pending')
                : t(`kasl.reports.review.result.${report.review.result}`)}
            </Row>
            {report.review.reason !== null && (
              <Row label={t('kasl.reports.review.reason')}>{report.review.reason}</Row>
            )}
          </dl>
        </Section>
      )}
      {report.notice !== null && (
        <NoticeSection
          report={report}
          canUpdate={canUpdate}
          headingRef={noticeRef}
          status={statusOf('notice')}
          onExtend={() => {
            open('extend');
          }}
        />
      )}

      {report.handledAt !== null && (
        <Section
          title={t('kasl.reports.section.handled')}
          headingRef={handledRef}
          status={statusOf('handled')}
        >
          <dl className="flex flex-col gap-2">
            <Row label={t('kasl.reports.field.handledAt')}>
              {formatDateTime(report.handledAt, locale)}
            </Row>
            <Row label={t('kasl.reports.field.handledBy')}>
              {report.handledByName ?? t('kasl.reports.handledBy.unknown')}
            </Row>
            {/* 기관 요청을 끝내며 한 처리는 사유가 그 요청의 처리 기록에 있다 */}
            {report.handleNote !== null && (
              <Row label={t('kasl.reports.field.handleNote')}>{report.handleNote}</Row>
            )}
            {report.investigatorReport !== null && (
              <Row label={t('kasl.reports.investigator.legend')}>
                {t(
                  report.investigatorReport.receipt === null
                    ? 'kasl.reports.investigator.recorded'
                    : 'kasl.reports.investigator.recorded.receipt',
                  {
                    on: formatDate(
                      `${report.investigatorReport.reportedOn}T00:00:00+09:00`,
                      locale,
                    ),
                    agency: report.investigatorReport.agency,
                    receipt: report.investigatorReport.receipt ?? '',
                  },
                )}
              </Row>
            )}
          </dl>
          {report.history.length > 1 && <HandlingHistory report={report} />}
        </Section>
      )}

      {report.legalRequestId !== null && (
        <Notice>
          {t('kasl.reports.legalRequest.body')}{' '}
          <TextLink to={legalRequestPath(report.legalRequestId)}>
            {t('kasl.reports.legalRequest.link', { id: report.legalRequestId })}
          </TextLink>
        </Notice>
      )}
      {report.legalRequestId === null && report.blockedByOther && report.status === 'BLOCKED' && (
        <Notice>{t('kasl.reports.blockedByOther.blocked')}</Notice>
      )}
      {report.legalRequestId === null && report.blockedByOther && report.status === 'RESTORED' && (
        <Notice tone="warning">{t('kasl.reports.blockedByOther.restored')}</Notice>
      )}
      {canUpdate && actions.length === 0 && report.legalRequestId === null && (
        <p>{t('kasl.reports.handle.closed')}</p>
      )}
      {canUpdate && actions.length > 0 && (
        <HandleSection
          report={report}
          onOpen={() => {
            open('handle');
          }}
        />
      )}
      {/* 쓰는 동안 다른 관리자가 처리를 끝내도 쓰던 글과 함께 대화상자가 사라지지 않게, 연 때의 신고에서 할 수 있는 조치로 정한다 */}
      {opened?.part === 'handle' && (
        <HandleDialog
          key={dialogKey}
          {...dialog}
          actions={reportActions(opened.report, reviewAllowed)}
          closedMeanwhile={stale && actions.length === 0}
        />
      )}
      {opened?.part === 'extend' && <ExtendNoticeDialog key={dialogKey} {...dialog} />}
    </>
  );
}

/** 처리 이력: 위의 처리 기록은 마지막 처리만 보이므로, 임시조치를 해제한 뒤에도 앞의 사유와 처리한 사람을 볼 수 있게 한다 */
function HandlingHistory({ report }: { report: AdminReport }) {
  const t = useReportsAdminT();
  const locale = useLocale();
  const actionName = (action: ReportAction) =>
    action === 'RESTORE' && !isIllegalFilming(report)
      ? t('kasl.reports.action.RESTORE.temporary')
      : t(`kasl.reports.action.${action}`);
  const rows = report.history.map((handling, index) => ({ ...handling, id: String(index) }));
  return (
    <DataTable
      caption={t('kasl.reports.history.title')}
      summary={t('kasl.reports.history.summary')}
      columns={[
        {
          id: 'handledAt',
          header: t('kasl.reports.field.handledAt'),
          rowHeader: true,
          nowrap: true,
          cell: (row) => formatDateTime(row.handledAt, locale),
        },
        {
          id: 'action',
          header: t('kasl.reports.history.action'),
          nowrap: true,
          cell: (row) => actionName(row.action),
        },
        {
          id: 'handledBy',
          header: t('kasl.reports.field.handledBy'),
          nowrap: true,
          cell: (row) => row.handledByName ?? t('kasl.reports.history.automatic'),
        },
        {
          id: 'note',
          header: t('kasl.reports.field.handleNote'),
          cell: (row) => row.note ?? '',
        },
      ]}
      rows={rows}
      getRowId={(row) => row.id}
      getRowName={(row) => `${formatDateTime(row.handledAt, locale)} ${actionName(row.action)}`}
    />
  );
}

/**
 * 신고된 글의 내용 미리보기. 기능이 신고 대상 확장점으로 준 본문을 글자로만 그린다(HTML로 그리지 않는다).
 * 이미지와 첨부는 열지 않고 이름과 종류만 링크로 둔다. 불법촬영물 등 신고와 사이트 설정으로 제목을 숨긴 막은 글은 접어 두고
 * [내용 보기](`aria-expanded`)를 눌러야 서버에 묻는다: 서버가 연 사실을 감사 로그에 남긴다(본문은 남기지 않는다)
 */
function PreviewSection({
  report,
  mode,
}: {
  report: AdminReport;
  mode: NonNullable<AdminReport['targetPreview']>;
}) {
  const t = useReportsAdminT();
  const api = useReportsAdminApi();
  const contentId = useId();
  const folded = mode === 'FOLDED';
  const [opened, setOpened] = useState(false);
  const open = !folded || opened;
  const preview = useQuery({
    queryKey: apiKey(reportPreviewUrl(report.id)),
    queryFn: ({ signal }) => api.reportPreview(report.id, { signal }),
    enabled: open,
    // 접어 둔 내용은 열 때마다 기록되도록 화면을 떠나면 남기지 않는다
    gcTime: 0,
    retry: false,
  });
  const why = report.targetTitleHidden ?? 'ILLEGAL_FILMING';
  return (
    <Section title={t('kasl.reports.section.preview')}>
      {folded ? (
        <>
          <Notice tone="warning">{t(`kasl.reports.preview.folded.${why}`)}</Notice>
          <p>
            <Button
              aria-expanded={opened}
              aria-controls={contentId}
              onClick={() => {
                setOpened((current) => !current);
              }}
            >
              {t('kasl.reports.preview.open')}
            </Button>
          </p>
        </>
      ) : (
        <p>{t('kasl.reports.preview.about')}</p>
      )}
      <div id={contentId} hidden={!open} data-kasl-report-preview="">
        {open && preview.isPending && <LoadingState />}
        {open && preview.isError && <p>{t('kasl.reports.preview.unavailable')}</p>}
        {folded && open && preview.isSuccess && (
          <p className="mb-3">{t('kasl.reports.preview.about')}</p>
        )}
        {open && preview.isSuccess && (
          <dl className="flex flex-col gap-2">
            <Row label={t('kasl.reports.preview.body')}>
              <span className="border-line rounded-control block max-h-96 w-full overflow-auto border p-3 break-words whitespace-pre-wrap">
                {preview.data.body === ''
                  ? t('kasl.reports.preview.body.empty')
                  : preview.data.body}
              </span>
            </Row>
            {preview.data.links.length > 0 && (
              <Row label={t('kasl.reports.preview.links')}>
                <ul className="list-disc pl-5">
                  {preview.data.links.map((link, index) => {
                    const label = t(`kasl.reports.preview.link.${link.kind}`, {
                      name: link.name === '' ? t('kasl.reports.preview.link.unnamed') : link.name,
                    });
                    return (
                      // 같은 이름이 거듭될 수 있어 차례를 함께 쓴다
                      <li key={`${String(index)}-${link.name}`}>
                        {link.url === null ? (
                          label
                        ) : (
                          <TextLink href={link.url} newWindow>
                            {label}
                          </TextLink>
                        )}
                      </li>
                    );
                  })}
                </ul>
              </Row>
            )}
          </dl>
        )}
      </div>
    </Section>
  );
}

/**
 * 신고 처리 중에 받은 삭제 요청: 작성자가 지웠거나, 휴지통에서 영구 삭제하려 했거나, 댓글이 달린 글이 영구 삭제됐지만, 판단에 쓸 수 있게 내용을 잠가 뒀다.
 * 내용은 이 화면에서만 보이고(공개 화면과 작성자에게는 지운 글이다) 신고 처리가 끝나면 지워진다. 그 전에는 저절로 지워지지 않는다.
 * 댓글의 신고면 그 댓글이 달린 원본 글도 함께 보인다(글도 잠가 둔 동안). 본문은 글 그대로 그린다(HTML로 그리지 않는다).
 */
function DeletionSection({ report }: { report: AdminReport }) {
  const t = useReportsAdminT();
  const locale = useLocale();
  const api = useReportsAdminApi();
  const deletion = report.deletion;
  const holding = holdsContent(report);
  const content = useQuery({
    queryKey: apiKey(reportHeldContentUrl(report.id)),
    queryFn: ({ signal }) => api.reportHeldContent(report.id, { signal }),
    enabled: holding,
  });
  if (deletion === null) return null;
  return (
    <Section title={t('kasl.reports.section.deletion')}>
      <Notice tone="warning">
        {t(
          holding
            ? `kasl.reports.deletion.notice.${deletion.cause}`
            : 'kasl.reports.deletion.finished',
        )}
      </Notice>
      <dl className="mt-3 flex flex-col gap-2">
        <Row label={t('kasl.reports.deletion.requestedAt')}>
          {formatDateTime(deletion.requestedAt, locale)}
        </Row>
        {holding && content.isPending && <LoadingState />}
        {holding && content.isError && (
          <Row label={t('kasl.reports.deletion.body')}>
            {t('kasl.reports.deletion.unavailable')}
          </Row>
        )}
        {holding && content.isSuccess && (
          <>
            <Row label={t('kasl.reports.deletion.author')}>
              {content.data.author ?? t('kasl.reports.deletion.author.none')}
            </Row>
            {content.data.title !== null && (
              <Row label={t('kasl.reports.deletion.title')}>{content.data.title}</Row>
            )}
            <Row label={t('kasl.reports.deletion.body')}>
              <span className="break-words whitespace-pre-wrap">{content.data.body ?? ''}</span>
            </Row>
            {content.data.files.length > 0 && (
              <Row label={t('kasl.reports.deletion.files')}>
                <ul className="list-disc pl-5">
                  {content.data.files.map((file, index) => (
                    <li key={file.url}>
                      <a href={file.url} target="_blank" rel="noreferrer">
                        {file.name === ''
                          ? t('kasl.reports.deletion.file', { number: index + 1 })
                          : file.name}
                      </a>
                    </li>
                  ))}
                </ul>
              </Row>
            )}
            {content.data.context !== null && (
              <>
                {content.data.context.title !== null && (
                  <Row label={t('kasl.reports.deletion.context.title')}>
                    {content.data.context.title}
                  </Row>
                )}
                <Row label={t('kasl.reports.deletion.context.body')}>
                  <span className="break-words whitespace-pre-wrap">
                    {content.data.context.body ?? ''}
                  </span>
                </Row>
              </>
            )}
          </>
        )}
      </dl>
    </Section>
  );
}

/** 정식 신고서: 누르면 재인증한 뒤 서식의 칸을 보인다(열람이 감사 로그에 남는다) */
function FormalSection({ report }: { report: AdminReport }) {
  const t = useReportsAdminT();
  const locale = useLocale();
  const api = useReportsAdminApi();
  const [formal, setFormal] = useState<ReportFormal | 'purged' | null>(null);
  const { busy, run } = useManageAction();
  // 보이고 나면 누른 버튼이 사라진다: 나타난 내용의 제목으로 초점을 옮긴다 (KWCAG 6.1.2)
  const [headingRef, focusHeading] = useHeadingFocus();
  return (
    <Section title={t('kasl.reports.section.formal')} headingRef={headingRef}>
      <p className="mb-3">{t('kasl.reports.formal.description')}</p>
      {formal === null && (
        <Button
          aria-disabled={busy ? true : undefined}
          onClick={() => {
            run(async () => {
              try {
                setFormal(await api.reportFormal(report.id));
                focusHeading();
              } catch (error) {
                if (isApiError(error, 'not-found')) {
                  setFormal('purged');
                  focusHeading();
                  return null;
                }
                throw error;
              }
              return null;
            });
          }}
        >
          {t('kasl.reports.formal.show')}
        </Button>
      )}
      {formal === 'purged' && <p>{t('kasl.reports.formal.purged')}</p>}
      {formal !== null && formal !== 'purged' && (
        <dl className="flex flex-col gap-2">
          <Row label={t('kasl.reports.formal.name')}>{formal.name}</Row>
          <Row label={t('kasl.reports.formal.birthDate')}>
            {formal.birthDate === null ? t('kasl.reports.detail.none') : formal.birthDate}
          </Row>
          <Row label={t('kasl.reports.formal.phone')}>{formal.phone}</Row>
          <Row label={t('kasl.reports.formal.email')}>{formal.email}</Row>
          <Row label={t('kasl.reports.field.location')}>
            {formal.location ?? targetName(report, t)}
          </Row>
          <Row label={t('kasl.reports.field.illegalKinds')}>
            {formal.illegalKinds.map((kind) => t(`kasl.report.illegalKind.${kind}`)).join(' / ')}
          </Row>
          <Row label={t('kasl.reports.formal.consent')}>
            {t('kasl.reports.formal.consent.value', {
              at: formatDateTime(formal.consentedAt, locale),
              version: formal.consentVersion,
            })}
          </Row>
        </dl>
      )}
      <p role="status">{busy ? t('kasl.content.working') : ''}</p>
    </Section>
  );
}

/**
 * 같은 이미지를 쓰는 다른 글. 다른 글에서 복사한 이미지는 원본과 따로인 사본이라, 신고 삭제가 함께 지우지 않고 목록만 보인다(관리자가 글마다 고른다).
 * 불법촬영물등 신고를 삭제로 처리하면 서버가 같은 이미지를 함께 격리하므로 그렇게 알린다. 같은 이미지가 없으면 구역을 그리지 않는다
 */
function SameImagesSection({ report }: { report: AdminReport }) {
  const t = useReportsAdminT();
  const api = useReportsAdminApi();
  const same = useQuery({
    queryKey: apiKey(reportSameImagesUrl(report.id)),
    queryFn: ({ signal }) => api.reportSameImages(report.id, { signal }),
  });
  if (same.isPending) return null;
  if (isLoadFailed(same)) {
    return (
      <Section title={t('kasl.reports.section.sameImages')}>
        <ErrorState
          description={t('kasl.reports.sameImages.loadFailed')}
          onRetry={() => void same.refetch()}
        />
      </Section>
    );
  }
  const { illegalFilming, places } = same.data;
  if (places.length === 0) return null;
  return (
    <Section title={t('kasl.reports.section.sameImages')}>
      <p>{t('kasl.reports.sameImages.count', { count: places.length })}</p>
      <ul className="list-disc ps-6">
        {places.map((place) => (
          <li key={`${place.ownerType}:${place.ownerId}`}>
            {t('kasl.reports.target', { typeName: place.typeName, id: place.ownerId })}
          </li>
        ))}
      </ul>
      <Notice tone={illegalFilming ? 'warning' : 'info'}>
        {t(
          illegalFilming
            ? 'kasl.reports.sameImages.quarantinedTogether'
            : 'kasl.reports.sameImages.separateCopies',
        )}
      </Notice>
    </Section>
  );
}

/**
 * 정식 신고의 처리 결과 통지(신고일부터 14일, 유통방지 고시 제5조 ③). 고시가 허용하는 연장은 한 번이다.
 * 사전조치의무사업자(질문 7이 "예", `extensionLimited`)의 사이트는 한 번 연장했으면 입력 대신 그 까닭을 보인다
 * (서버도 거부한다). 그 밖의 사이트는 두 번째 연장도 받고 경고를 보인다(서버는 감사 기록에 남긴다)
 */
function NoticeSection({
  report,
  canUpdate,
  headingRef,
  status,
  onExtend,
}: {
  report: AdminReport;
  canUpdate: boolean;
  headingRef: RefObject<HTMLHeadingElement | null>;
  status: ActionState;
  /** 연장 버튼을 눌렀다 */
  onExtend: () => void;
}) {
  const t = useReportsAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const notice = report.notice;
  if (notice === null) return null;
  return (
    <Section title={t('kasl.reports.section.notice')} headingRef={headingRef} status={status}>
      <dl className="flex flex-col gap-2">
        <Row label={t('kasl.reports.notice.dueOn')}>{formatDate(notice.dueOn, locale)}</Row>
        {notice.extendedUntil !== null && (
          <Row label={t('kasl.reports.notice.extendedUntil')}>
            {formatDate(notice.extendedUntil, locale)} ({notice.extensionReason ?? ''})
          </Row>
        )}
        <Row label={t('kasl.reports.notice.notifiedAt')}>
          {notice.notifiedAt === null ? (
            <span className="flex flex-wrap items-center gap-2">
              <span>{t('kasl.reports.notice.notYet')}</span>
              <NoticeOverdue report={report} />
            </span>
          ) : (
            formatDateTime(notice.notifiedAt, locale)
          )}
        </Row>
      </dl>
      {canUpdate &&
        notice.notifiedAt === null &&
        (noticeExtendable(report) ? (
          <div className="mt-4 flex max-w-2xl flex-col items-start gap-3">
            <p>{t('kasl.reports.notice.extend.help')}</p>
            <Button onClick={onExtend}>{t('kasl.reports.notice.extend')}</Button>
          </div>
        ) : (
          <div className="mt-4 flex max-w-2xl flex-col gap-2">
            <Notice tone="info">
              <HelpParagraph
                subject={t('kasl.reports.section.notice')}
                basis={lawBasis(
                  'illegalFilmStandard',
                  t('kasl.reports.notice.extend.limited.basis.article'),
                  t('kasl.reports.notice.extend.limited.basis.summary'),
                )}
              >
                {t('kasl.reports.notice.extend.limited')}
              </HelpParagraph>
            </Notice>
          </div>
        ))}
    </Section>
  );
}

/** 결과 통지의 기한을 연장할 수 있는지: 아직 알리지 않았고, 사전조치의무사업자는 고시가 허용하는 한 번을 쓰지 않았을 때 */
function noticeExtendable({ notice }: AdminReport): boolean {
  return (
    notice !== null &&
    notice.notifiedAt === null &&
    !(notice.extendedUntil !== null && notice.extensionLimited)
  );
}

/** 결과 통지의 기한 연장: 새 예정일과 사유를 신고인에게 알린다 */
function ExtendNoticeDialog({
  report,
  reloadFocus,
  onConflict,
  onResult,
  onReload,
  onClose,
}: DialogPartProps) {
  const t = useReportsAdminT();
  const api = useReportsAdminApi();
  const queryClient = useQueryClient();
  const [until, setUntil] = useState('');
  const [reason, setReason] = useState('');
  const [errors, setErrors] = useState<{ until?: string | undefined; reason?: string | undefined }>(
    {},
  );
  const untilRef = useRef<HTMLInputElement>(null);
  const reasonRef = useRef<HTMLTextAreaElement>(null);
  const { busy, run } = useManageAction({ onConflict });
  const repeated = (report.notice?.extendedUntil ?? null) !== null;
  // 늘렸으면 늘린 예정일이 지금 기한이다
  const currentDue = report.notice?.extendedUntil ?? report.notice?.dueOn ?? '';

  const show = (found: typeof errors) => {
    setErrors(found);
    const target = found.until !== undefined ? untilRef.current : reasonRef.current;
    if (target !== null) focusByCode(target);
  };

  const submit = () => {
    const found: typeof errors = {};
    if (until === '' || until <= currentDue) {
      found.until = t('kasl.reports.notice.until.invalid');
    }
    if (reason.trim() === '') found.reason = t('kasl.reports.notice.reason.required');
    if (Object.keys(found).length > 0) {
      show(found);
      return;
    }
    setErrors({});
    run(async () => {
      try {
        const updated = await api.extendReportNotice(report.id, {
          until,
          reason: reason.trim(),
          version: report.version,
        });
        // 결과는 이 구역의 제목 아래에 보인다: 초점도 연 버튼이 아니라 그 제목으로 옮긴다
        reloadFocus.mark({ id: report.id, version: report.version, place: 'notice' });
        onClose();
        queryClient.setQueryData(apiKey(reportUrl(report.id)), updated);
        await reloadedResultsShown();
        onResult('notice', t('kasl.reports.notice.extended'));
        return null;
      } catch (error) {
        const fields = fieldErrorsFromApi<{ until: string; reason: string }>(error);
        if (fields !== undefined) {
          show(fields);
          return null;
        }
        throw error;
      }
    });
  };

  return (
    <FormDialog
      title={t('kasl.reports.notice.extend.title')}
      description={t('kasl.reports.notice.extend.help')}
      submitLabel={t('kasl.reports.notice.extend')}
      busy={busy}
      onReload={onReload}
      onSubmit={submit}
      onClose={onClose}
    >
      {repeated && <Notice tone="warning">{t('kasl.reports.notice.extend.repeated')}</Notice>}
      <TextField
        label={t('kasl.reports.notice.until')}
        width="sm"
        required
        type="date"
        autoComplete="off"
        min={currentDue}
        value={until}
        error={errors.until}
        inputRef={untilRef}
        onChange={setUntil}
      />
      <TextAreaField
        label={t('kasl.reports.notice.reason')}
        help={t('kasl.reports.notice.reason.help')}
        required
        rows={2}
        maxLength={500}
        autoComplete="off"
        value={reason}
        error={errors.reason}
        inputRef={reasonRef}
        onChange={setReason}
      />
    </FormDialog>
  );
}

interface HandleErrors {
  action?: string | undefined;
  illegalKinds?: string | undefined;
  days?: string | undefined;
  confirmedNotIllegal?: string | undefined;
  reviewResult?: string | undefined;
  reviewReason?: string | undefined;
  reviewDate?: string | undefined;
  investigatorReportedOn?: string | undefined;
  investigatorAgency?: string | undefined;
  note?: string | undefined;
}

/** 조치 구역: 이 신고에서 살펴볼 것과 조치 대화상자를 여는 버튼 */
function HandleSection({ report, onOpen }: { report: AdminReport; onOpen: () => void }) {
  const t = useReportsAdminT();
  const lawBasis = useLawBasis();
  const siteApi = useSiteApi();
  const notices = useQuery({
    queryKey: apiKey(LEGAL_NOTICES_URL),
    queryFn: ({ signal }) => siteApi.legalNotices(signal),
    retry: false,
  });
  const illegal = isIllegalFilming(report);
  const reviewAllowed = notices.data?.illegalFilmingReview === true;
  // 심의를 요청하라는 안내는 요청할 수 있거나 심의 중일 때만 보인다. 결과를 받은 뒤에는 관리자가 직접 정한다
  const reviewGuide = reviewAllowed && (report.review === null || reviewPending(report));
  return (
    <section aria-labelledby="kasl-report-handle" className="mb-8">
      <h2 id="kasl-report-handle" className="mb-3 text-xl font-bold">
        {t('kasl.reports.handle.title')}
      </h2>
      {illegal && (
        <div className="text-text-muted mb-4" data-kasl-report-illegal-basis="">
          <HelpParagraph
            subject={t('kasl.reports.handle.title')}
            {...(reviewAllowed
              ? {
                  basis: lawBasis(
                    'telecomBusinessAct',
                    t('kasl.reports.handle.illegalBasis.basis.article'),
                    t('kasl.reports.handle.illegalBasis.basis.summary'),
                  ),
                }
              : {})}
          >
            {t(
              reviewGuide
                ? 'kasl.reports.handle.illegalBasis'
                : 'kasl.reports.handle.illegalBasis.noReview',
            )}
          </HelpParagraph>
        </div>
      )}
      {illegal && report.status === 'BLOCKED' && (
        <div className="mb-4">
          <Notice tone="info">
            {t(
              reviewPending(report) && notices.data?.illegalFilmingReview === false
                ? 'kasl.reports.handle.illegalGuide.pendingNoReview'
                : reviewGuide
                  ? 'kasl.reports.handle.illegalGuide'
                  : 'kasl.reports.handle.illegalGuide.noReview',
            )}
          </Notice>
        </div>
      )}
      <Button variant="primary" onClick={onOpen}>
        {t('kasl.reports.handle.open')}
      </Button>
    </section>
  );
}

/** 조치한 사실을 신고한 사람에게도 이메일로 알리는지. 관리자가 대신 등록한 요청과 연락처가 없는 비회원 신고는 알릴 곳이 없다 */
const tellsReporter = (report: AdminReport) =>
  report.reporter === 'MEMBER' || report.formal || report.reporterContact;

/** 조치 입력: 고른 조치에 따라 필요한 칸만 나온다 */
function HandleDialog({
  report,
  actions,
  closedMeanwhile,
  reloadFocus,
  onConflict,
  onResult,
  onReload,
  onClose,
}: DialogPartProps & {
  actions: ReportAction[];
  /** 여는 동안 다른 관리자가 처리를 끝냈는지: 쓰던 글을 남긴 채 저장할 수 없다고 알린다 */
  closedMeanwhile: boolean;
}) {
  const t = useReportsAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = useReportsAdminApi();
  const showFailure = useShowFailure();
  const focusAfterRender = useFocusAfterRender();
  const queryClient = useQueryClient();
  const [today] = useState(() => isoDate(Date.now()));
  const [openedAt] = useState(() => Date.now());
  const [action, setAction] = useState<ReportAction | ''>('');
  const [days, setDays] = useState('');
  const [confirmed, setConfirmed] = useState(false);
  const [reviewResult, setReviewResult] = useState<ReviewResult | ''>('');
  // 위원회가 심의하지 않은 사유(결과가 "심의하지 않음"일 때만)
  const [reviewReason, setReviewReason] = useState('');
  // 심의 요청·회신 날과 수사기관에 신고한 날은 오늘을 채워 둔다. 다른 날이면 고친다
  const [reviewDate, setReviewDate] = useState(() => isoDate(Date.now()));
  const [note, setNote] = useState('');
  const [investigatorOn, setInvestigatorOn] = useState(today);
  const [investigatorAgency, setInvestigatorAgency] = useState('');
  const [investigatorReceipt, setInvestigatorReceipt] = useState('');
  // 다른 사유로 접수된 신고를 불법촬영물등으로 표시하기: 삭제에서는 고르고, 심의 요청에서는 꼭 한다
  const [markChecked, setMarkChecked] = useState(false);
  const [markKinds, setMarkKinds] = useState<ReadonlySet<IllegalFilmingKind>>(new Set());
  const [errors, setErrors] = useState<HandleErrors>({});
  const siteApi = useSiteApi();
  const notices = useQuery({
    queryKey: apiKey(LEGAL_NOTICES_URL),
    queryFn: ({ signal }) => siteApi.legalNotices(signal),
    retry: false,
  });
  const [busy, setBusy] = useState(false);
  // 글이 지워지는 조치(삭제, 심의 결과 "해당")는 되돌릴 수 없다: 확인 단계를 거친다 (WCAG 3.3.4)
  const [confirmRemove, setConfirmRemove] = useState(false);
  const removes =
    action === 'REMOVE' || (action === 'REVIEW_RESULT' && reviewResult === 'APPLICABLE');
  const actionRef = useRef<HTMLInputElement>(null);
  const daysRef = useRef<HTMLInputElement>(null);
  const confirmRef = useRef<HTMLInputElement>(null);
  const resultRef = useRef<HTMLInputElement>(null);
  const reasonRef = useRef<HTMLTextAreaElement>(null);
  const dateRef = useRef<HTMLInputElement>(null);
  const noteRef = useRef<HTMLTextAreaElement>(null);
  const investigatorOnRef = useRef<HTMLInputElement>(null);
  const investigatorAgencyRef = useRef<HTMLInputElement>(null);
  const markCheckRef = useRef<HTMLInputElement>(null);
  const markKindsRef = useRef<HTMLInputElement>(null);
  const max = report.maxMeasureDays;
  const illegal = isIllegalFilming(report);
  const needsConfirm = illegal && (action === 'RESTORE' || action === 'DISMISS');
  // 다른 사유의 신고: 삭제는 체크하면 표시하고, 심의 요청은 언제나 표시한다(서버도 같은 조건)
  const notReviewed = action === 'REVIEW_RESULT' && reviewResult === 'NOT_REVIEWED';
  const canMark = !illegal && action === 'REMOVE';
  const marking = !illegal && ((action === 'REMOVE' && markChecked) || action === 'REVIEW_REQUEST');
  // 이번에 표시하며 고른 종류도 본다: 표시하는 처리에서 함께 판단한다
  const kinds = marking
    ? ILLEGAL_FILMING_KINDS.filter((kind) => markKinds.has(kind))
    : report.illegalKinds;
  // 아청법 제34조 ②의 신고의무 기관(판단을 못 불러오면 그렇게 다룬다)이 성착취물 신고를 삭제로 처리하면
  // 수사기관에 신고한 날과 기관을 꼭 받는다. 서버가 같은 조건으로 막는다
  const needsInvestigator =
    (notices.data?.childProtectionReporter ?? true) &&
    kinds.includes('CHILD_SEXUAL_EXPLOITATION') &&
    (action === 'REMOVE' || (action === 'REVIEW_RESULT' && reviewResult === 'APPLICABLE'));

  const invalidField = (found: HandleErrors) =>
    found.action !== undefined
      ? actionRef.current
      : found.illegalKinds !== undefined
        ? markKindsRef.current
        : found.days !== undefined
          ? daysRef.current
          : found.reviewResult !== undefined
            ? resultRef.current
            : found.reviewReason !== undefined
              ? reasonRef.current
              : found.reviewDate !== undefined
                ? dateRef.current
                : found.investigatorReportedOn !== undefined
                  ? investigatorOnRef.current
                  : found.investigatorAgency !== undefined
                    ? investigatorAgencyRef.current
                    : found.confirmedNotIllegal !== undefined
                      ? confirmRef.current
                      : noteRef.current;
  const show = (found: HandleErrors) => {
    setErrors(found);
    const target = invalidField(found);
    if (target !== null) focusByCode(target);
  };

  const submit = () => {
    if (busy) return;
    // 보이는 필수 칸은 모두 한 번에 표시하고 초점은 처음 틀린 칸으로 간다
    const found: HandleErrors = {};
    if (action === '') found.action = t('kasl.reports.handle.action.required');
    const dayCount = Number(days);
    if (
      action === 'TEMPORARY_BLOCK' &&
      !(/^[0-9]+$/.test(days.trim()) && dayCount >= 1 && dayCount <= max)
    ) {
      found.days = t('kasl.reports.handle.days.invalid', { max });
    }
    if (marking && markKinds.size === 0) {
      found.illegalKinds = t('kasl.reports.mark.kinds.required');
    }
    if (action === 'REVIEW_RESULT' && reviewResult === '') {
      found.reviewResult = t('kasl.reports.handle.reviewResult.required');
    }
    if (notReviewed && reviewReason.trim() === '') {
      found.reviewReason = t('kasl.reports.handle.reviewReason.required');
    }
    if (
      (action === 'REVIEW_REQUEST' || action === 'REVIEW_RESULT') &&
      (reviewDate === '' || reviewDate > today)
    ) {
      found.reviewDate = t('kasl.reports.handle.reviewDate.required');
    }
    if (needsConfirm && !confirmed) {
      found.confirmedNotIllegal = t('kasl.reports.handle.confirm.required');
    }
    if (needsInvestigator && (investigatorOn === '' || investigatorOn > today)) {
      found.investigatorReportedOn = t('kasl.reports.investigator.date.required');
    }
    if (needsInvestigator && investigatorAgency.trim() === '') {
      found.investigatorAgency = t('kasl.reports.investigator.agency.required');
    }
    if (note.trim() === '') found.note = t('kasl.reports.handle.note.required');
    if (action === '' || Object.keys(found).length > 0) {
      show(found);
      return;
    }
    setErrors({});
    if (removes) setConfirmRemove(true);
    else save(action);
  };

  const save = (action: ReportAction) => {
    if (busy) return;
    setBusy(true);
    const reviewing = action === 'REVIEW_REQUEST' || action === 'REVIEW_RESULT';
    api
      .handleReport(report.id, {
        action,
        ...(action === 'TEMPORARY_BLOCK' ? { days: Number(days) } : {}),
        ...(needsConfirm ? { confirmedNotIllegal: true } : {}),
        ...(marking ? { illegalKinds: kinds } : {}),
        ...(action === 'REVIEW_RESULT' && reviewResult !== '' ? { reviewResult } : {}),
        ...(notReviewed ? { reviewReason: reviewReason.trim() } : {}),
        ...(reviewing ? { reviewDate } : {}),
        ...(needsInvestigator
          ? {
              investigatorReportedOn: investigatorOn,
              investigatorAgency: investigatorAgency.trim(),
              ...(investigatorReceipt.trim() === ''
                ? {}
                : { investigatorReceipt: investigatorReceipt.trim() }),
            }
          : {}),
        note: note.trim(),
        version: report.version,
      })
      .then(
        async (updated) => {
          // 결과는 처리 기록 구역에 보인다: 초점도 연 버튼이 아니라 그 구역의 제목으로 옮긴다
          reloadFocus.mark({ id: report.id, version: report.version, place: 'handled' });
          onClose();
          queryClient.setQueryData(apiKey(reportUrl(report.id)), updated);
          await queryClient.invalidateQueries({ queryKey: [REPORTS_URL] });
          await reloadedResultsShown();
          onResult(
            'handled',
            t(
              handledMessage(action, reviewResult, {
                deletion: report.deletion,
                blockedByOther: updated.blockedByOther,
                targetVisible: updated.targetVisible,
              }),
            ),
          );
        },
        async (error: unknown) => {
          const fields = fieldErrorsFromApi<Required<HandleErrors>>(error);
          if (fields !== undefined && Object.keys(fields).length > 0) {
            // 대화상자를 닫고(배경이 다시 열린 뒤) 틀린 칸으로 간다
            setConfirmRemove(false);
            setErrors(fields);
            focusAfterRender(() => invalidField(fields));
            return;
          }
          const reloaded = isConflict(error);
          let kept = false;
          if (reloaded) {
            kept = (await onConflict().catch(() => undefined)) === 'kept';
            setConfirmRemove(false);
            await reloadedResultsShown();
          }
          showFailure(error, { reloaded, kept });
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <>
      <FormDialog
        title={t('kasl.reports.handle.title')}
        submitLabel={t('kasl.reports.handle.submit')}
        danger={action === 'REMOVE'}
        busy={busy}
        confirming={confirmRemove}
        onReload={onReload}
        onSubmit={submit}
        onClose={onClose}
      >
        {closedMeanwhile && (
          <Notice tone="warning">{t('kasl.reports.handle.closedWhileEditing')}</Notice>
        )}
        <RadioGroupField
          label={t('kasl.reports.handle.action')}
          help={t(
            tellsReporter(report)
              ? 'kasl.reports.handle.action.help'
              : 'kasl.reports.handle.action.help.authorOnly',
          )}
          moreHelp={t('kasl.reports.handle.action.more')}
          name="action"
          required
          value={action}
          error={errors.action}
          inputRef={actionRef}
          onChange={(value) => {
            setAction(value as ReportAction);
            setErrors({});
          }}
          options={actions.map((value) => {
            // 다른 사유의 신고에서 심의 요청은 불법촬영물등으로 의심되어 표시와 함께 하는 것이다
            const mark = value === 'REVIEW_REQUEST' && !illegal;
            return {
              value,
              label: mark
                ? t('kasl.reports.action.REVIEW_REQUEST.mark')
                : value === 'RESTORE' && !illegal
                  ? t('kasl.reports.action.RESTORE.temporary')
                  : t(`kasl.reports.action.${value}`),
              help: `${
                mark
                  ? t('kasl.reports.action.REVIEW_REQUEST.mark.help')
                  : value === 'REMOVE' && comparesWithMeasure(report, openedAt)
                    ? t('kasl.reports.action.REMOVE.help.clear')
                    : t(`kasl.reports.action.${value}.help`)
              } ${t(
                tellsReporter(report)
                  ? `kasl.reports.action.${value}.notice`
                  : `kasl.reports.action.${value}.notice.authorOnly`,
              )}`,
            };
          })}
        />
        {canMark && (
          <CheckboxField
            label={t('kasl.reports.mark.check')}
            help={t('kasl.reports.mark.check.help')}
            value={markChecked}
            inputRef={markCheckRef}
            onChange={setMarkChecked}
          />
        )}
        {marking && (
          <fieldset
            className="border-line rounded-card flex flex-col gap-4 border p-4"
            data-kasl-report-mark=""
          >
            <legend className="px-1 font-bold">{t('kasl.reports.mark.legend')}</legend>
            <p>{t('kasl.reports.mark.meaning')}</p>
            <KindsField
              legend={t('kasl.reports.mark.kinds')}
              value={markKinds}
              error={errors.illegalKinds}
              inputRef={markKindsRef}
              onChange={setMarkKinds}
            />
            <p>{t('kasl.reports.mark.changes')}</p>
            {notices.data?.preventiveMeasureDuty === true && (
              <p>{t('kasl.reports.mark.retention')}</p>
            )}
            <Notice tone="warning">{t('kasl.reports.mark.irreversible')}</Notice>
          </fieldset>
        )}
        {action === 'TEMPORARY_BLOCK' && (
          <NumberField
            label={t('kasl.reports.handle.days')}
            unit={t('kasl.unit.days')}
            maxDigits={9}
            help={
              report.measureLimit === null
                ? t('kasl.reports.handle.days.help', { max })
                : t('kasl.reports.handle.days.limit', {
                    max,
                    limit: formatDateTime(report.measureLimit, locale),
                  })
            }
            moreHelp={t('kasl.reports.handle.days.help.more')}
            required
            value={days}
            error={errors.days}
            inputRef={daysRef}
            onChange={setDays}
          />
        )}
        {action === 'REVIEW_REQUEST' && (
          <div data-kasl-report-review-prepare="">
            <Notice tone="info">
              <HelpParagraph
                subject={t('kasl.reports.action.REVIEW_REQUEST')}
                basis={lawBasis(
                  'telecomBusinessDecree',
                  t('kasl.reports.handle.reviewPrepare.basis.article'),
                  t('kasl.reports.handle.reviewPrepare.basis.summary'),
                )}
              >
                {t('kasl.reports.handle.reviewPrepare')}
              </HelpParagraph>
              {report.formalWithoutReview && (
                <p className="mt-2 font-bold" data-kasl-report-review-without-reporter="">
                  {t('kasl.reports.handle.reviewPrepare.withoutReporter')}
                </p>
              )}
              <p className="mt-2">
                <TextLink href={REVIEW_REQUEST_URL} newWindow>
                  {t('kasl.reports.handle.reviewPrepare.link')}
                </TextLink>
              </p>
            </Notice>
          </div>
        )}
        {action === 'REVIEW_RESULT' && (
          <RadioGroupField
            label={t('kasl.reports.review.result')}
            name="reviewResult"
            required
            value={reviewResult}
            error={errors.reviewResult}
            inputRef={resultRef}
            onChange={(value) => {
              setReviewResult(value as ReviewResult);
            }}
            options={(['APPLICABLE', 'NOT_APPLICABLE', 'NOT_REVIEWED'] as const).map((value) => ({
              value,
              label: t(`kasl.reports.review.result.${value}`),
              help: t(`kasl.reports.review.result.${value}.help`),
            }))}
          />
        )}
        {notReviewed && (
          <TextAreaField
            label={t('kasl.reports.review.reason')}
            help={t('kasl.reports.handle.reviewReason.help')}
            basis={lawBasis(
              'communicationsReviewRule',
              t('kasl.reports.handle.reviewReason.basis.article'),
              t('kasl.reports.handle.reviewReason.basis.summary'),
            )}
            required
            rows={3}
            maxLength={500}
            autoComplete="off"
            value={reviewReason}
            error={errors.reviewReason}
            inputRef={reasonRef}
            onChange={setReviewReason}
          />
        )}
        {(action === 'REVIEW_REQUEST' || action === 'REVIEW_RESULT') && (
          <TextField
            label={t(
              action === 'REVIEW_REQUEST'
                ? 'kasl.reports.review.requestedOn'
                : 'kasl.reports.review.repliedOn',
            )}
            help={t('kasl.reports.handle.reviewDate.help')}
            type="date"
            autoComplete="off"
            max={today}
            value={reviewDate}
            error={errors.reviewDate}
            inputRef={dateRef}
            onChange={setReviewDate}
          />
        )}
        {needsInvestigator && (
          <fieldset
            className="border-line rounded-card flex flex-col gap-4 border p-4"
            data-kasl-report-investigator=""
          >
            <legend className="px-1 font-bold">{t('kasl.reports.investigator.legend')}</legend>
            <HelpParagraph
              subject={t('kasl.reports.investigator.legend')}
              moreHelp={t('kasl.reports.investigator.help.more')}
              basis={lawBasis(
                'youthSexProtectionAct',
                t('kasl.reports.investigator.help.basis.article'),
                t('kasl.reports.investigator.help.basis.summary'),
              )}
            >
              {t('kasl.reports.investigator.help')}
            </HelpParagraph>
            <TextField
              label={t('kasl.reports.investigator.date')}
              width="sm"
              required
              type="date"
              autoComplete="off"
              max={today}
              value={investigatorOn}
              error={errors.investigatorReportedOn}
              inputRef={investigatorOnRef}
              onChange={setInvestigatorOn}
            />
            <TextField
              label={t('kasl.reports.investigator.agency')}
              help={t('kasl.reports.investigator.agency.help')}
              required
              maxLength={200}
              autoComplete="off"
              value={investigatorAgency}
              error={errors.investigatorAgency}
              inputRef={investigatorAgencyRef}
              onChange={setInvestigatorAgency}
            />
            <TextField
              label={t('kasl.reports.investigator.receipt')}
              help={t('kasl.reports.investigator.receipt.help')}
              maxLength={100}
              autoComplete="off"
              value={investigatorReceipt}
              onChange={setInvestigatorReceipt}
            />
          </fieldset>
        )}
        {needsConfirm && (
          <>
            <Notice tone="warning">{t('kasl.reports.handle.confirm.notice')}</Notice>
            <CheckboxField
              label={t('kasl.reports.handle.confirm')}
              required
              value={confirmed}
              error={errors.confirmedNotIllegal}
              inputRef={confirmRef}
              onChange={setConfirmed}
            />
          </>
        )}
        <TextAreaField
          label={t('kasl.reports.handle.note')}
          help={t('kasl.reports.handle.note.help')}
          required
          rows={4}
          maxLength={1000}
          autoComplete="off"
          value={note}
          error={errors.note}
          inputRef={noteRef}
          onChange={setNote}
        />
      </FormDialog>
      <ConfirmDialog
        open={confirmRemove}
        title={t('kasl.reports.handle.remove.title')}
        description={t('kasl.reports.handle.remove.body')}
        confirmLabel={t('kasl.reports.handle.remove.title')}
        danger
        busy={busy}
        onCancel={() => {
          setConfirmRemove(false);
        }}
        onConfirm={() => {
          if (action !== '') save(action);
        }}
      />
    </>
  );
}
