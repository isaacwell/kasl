import {
  type QueryClient,
  type UseQueryResult,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query';
import {
  Fragment,
  type ReactNode,
  type SyntheticEvent,
  useId,
  useLayoutEffect,
  useRef,
  useState,
} from 'react';
import { useNavigate, useParams, useSearchParams } from 'react-router';
import { ConfirmDialog, ReasonDialog } from '../../admin/AdminDialog.tsx';
import { ADMIN_MAIN_ID } from '../../admin/AdminLayout.tsx';
import { PersonalDataDownloadCare } from '../../admin/PersonalDataNotice.tsx';
import {
  AdminForm,
  CheckboxField,
  FieldRow,
  NumberField,
  RadioGroupField,
  SelectField,
  TextAreaField,
  TextField,
  useFormGuard,
} from '../../admin/AdminForm.tsx';
import {
  type ActionResultLink,
  type ActionState,
  useActionStatus,
} from '../../admin/ActionStatus.tsx';
import { useCan, useMe } from '../../admin/auth/AuthProvider.tsx';
import { Button, LinkButton, TextLink } from '../../admin/Button.tsx';
import { DataTable } from '../../admin/DataTable.tsx';
import { FilterApplyButton, FilterBar, FilterBarControls } from '../../admin/FilterBar.tsx';
import { useFilterDraft } from '../../admin/filter-draft.ts';
import { reloadedResultsShown, useManageAction } from '../../admin/manage/actions.ts';
import { useShowFailure } from '../../admin/Failure.tsx';
import { FormDialog } from '../../admin/FormDialog.tsx';
import { LeaveGuardScope } from '../../admin/LeaveGuardScope.tsx';
import { Notice } from '../../admin/Notice.tsx';
import { keepSize, paginationOf, usePagingParams } from '../../admin/paging.ts';
import { BackLink, ErrorState, LoadingState, PageHeader, WhenSettled } from '../../admin/parts.tsx';
import { PeriodDownload } from '../../admin/PeriodDownload.tsx';
import { PersonalDataNotice } from '../../admin/PersonalDataNotice.tsx';
import { saveBlob } from '../../admin/review/review-api.ts';
import { settingsTabPath } from '../../admin/site/site-api.ts';
import { StatusBadge, type Tone } from '../../admin/StatusBadge.tsx';
import { TargetPicker } from '../../admin/TargetPicker.tsx';
import { useTypeName, useTypeNames } from '../../admin/type-names.ts';
import { FilePicker } from '../../admin/upload/parts.tsx';
import { isApiError } from '../../api/errors.ts';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import {
  focusByCode,
  useFocusAfterRender,
  useHeadingFocus,
  useRemovedItemFocus,
} from '../../headless/a11y/focus.tsx';
import {
  formatBytes,
  formatDate,
  formatDateTime,
  formatNumber,
  isoDate,
} from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { REPORTS_MENU, REPORTS_URL, reportPath, thisMonth } from './api.ts';
import {
  COPYRIGHT_AGENT_URL,
  LEGAL_FILE_ACCEPT,
  LEGAL_FILE_KINDS,
  LEGAL_OPINIONS,
  LEGAL_REQUEST_BASES_URL,
  LEGAL_REQUEST_NEW_PATH,
  LEGAL_REQUEST_RETENTION_URL,
  LEGAL_REQUEST_STATUSES,
  LEGAL_REQUESTS_PATH,
  LEGAL_REQUESTS_URL,
  type LegalAction,
  type LegalAuthorInfo,
  type LegalBasis,
  type LegalContact,
  type LegalFileKind,
  type LegalMeasure,
  type LegalObjectionResult,
  type LegalOpinion,
  type LegalRequest,
  type LegalRequestCreate,
  type LegalRequestStatus,
  isTakedown,
  legalRequestPath,
  legalRequestUrl,
  legalRequestsUrl,
  useLegalRequestsApi,
} from './legal-api.ts';
import {
  hasResumeRequestFile,
  legalEventDetails,
  linkedRequestId,
  resumeCopyPending,
  splitRequestId,
  takedownNoticeProgress,
} from './legal-events.ts';
import { useReportsAdminT } from './messages/index.ts';
import { QueryFailed, Row, Section } from './parts.tsx';
import { type ReloadFocus, useReloadedHeading, useReloadFocus } from './reload-focus.ts';
import { type LawId, useLawBasis } from '../../admin/legal-basis.ts';
import { daysBetween } from '../../admin/privacy/requests-api.ts';
import { Alert } from '../../ui/Alert.tsx';
import {
  CheckboxGroupError,
  HelpParagraph,
  type LegalBasisInfo,
  RequiredMark,
  useMoreHelp,
} from '../../ui/form.tsx';

const ALL = '';

/** (?)로 접는 보조 설명의 키 */
type MoreKey =
  | `kasl.legalRequests.basis.${'ELECTION' | 'KCSC_CORRECTION' | 'COPYRIGHT_ORDER' | 'COPYRIGHT_RECOMMENDATION' | 'COPYRIGHT_EMERGENCY' | 'COPYRIGHT_INFO_ORDER' | 'COPYRIGHT_TAKEDOWN'}.help.more`
  | 'kasl.legalRequests.action.BOARD_NOTICE_POSTED.help.more';

/**
 * 근거(요청의 종류)마다 안내 상자의 [관련 법령]과 (?)로 접는 보조 설명. 조항·요약은 `<안내 키>.basis.article`·`.summary`.
 * 조항: 공직선거법 제82조의4 ④·⑤·⑦, 정보통신망법 제44조의7 ③·④, 방송미디어통신위원회의 설치 및 운영에 관한 법률 시행령 제7조 ③,
 * 개인정보 보호법 제34조의2 ②, 저작권법 제103조 ②·제103조의3 ③·제133조의2 ⑥·제133조의3 ②·제133조의4
 */
const BASIS_HELP: Record<LegalBasis, { law: LawId; more: MoreKey | null }> = {
  ELECTION: { law: 'electionAct', more: 'kasl.legalRequests.basis.ELECTION.help.more' },
  CANDIDATE: { law: 'electionAct', more: null },
  KCC_ORDER: { law: 'networkAct', more: null },
  KCSC_CORRECTION: {
    law: 'broadcastCommissionDecree',
    more: 'kasl.legalRequests.basis.KCSC_CORRECTION.help.more',
  },
  EXPOSED_DATA: { law: 'pipa', more: null },
  COPYRIGHT_ORDER: {
    law: 'copyrightAct',
    more: 'kasl.legalRequests.basis.COPYRIGHT_ORDER.help.more',
  },
  COPYRIGHT_RECOMMENDATION: {
    law: 'copyrightAct',
    more: 'kasl.legalRequests.basis.COPYRIGHT_RECOMMENDATION.help.more',
  },
  COPYRIGHT_EMERGENCY: {
    law: 'copyrightAct',
    more: 'kasl.legalRequests.basis.COPYRIGHT_EMERGENCY.help.more',
  },
  COPYRIGHT_INFO_ORDER: {
    law: 'copyrightAct',
    more: 'kasl.legalRequests.basis.COPYRIGHT_INFO_ORDER.help.more',
  },
  COPYRIGHT_TAKEDOWN: {
    law: 'copyrightAct',
    more: 'kasl.legalRequests.basis.COPYRIGHT_TAKEDOWN.help.more',
  },
};

/** 조문에 기대는 할 일의 안내. 나머지 할 일의 안내는 문장만 보인다 */
const ACTION_HELP = {
  BOARD_NOTICE_POSTED: {
    law: 'copyrightAct',
    more: 'kasl.legalRequests.action.BOARD_NOTICE_POSTED.help.more',
  },
  RELEASE_ORDER: { law: 'copyrightDecree', more: null },
  SUIT_FILED: { law: 'copyrightAct', more: null },
} as const satisfies Partial<Record<LegalAction, { law: LawId; more: MoreKey | null }>>;

type ActionWithBasis = keyof typeof ACTION_HELP;

function hasActionBasis(action: LegalAction): action is ActionWithBasis {
  return action in ACTION_HELP;
}

/** 근거·할 일을 고르면 보이는 안내 상자: 늘 보이는 문장, (?) 보조 설명, [관련 법령] 버튼 */
function LegalHelpNotice({
  basis,
  action,
  takedown = false,
}: {
  basis?: LegalBasis;
  action?: LegalAction;
  /** 저작권 게시중단의 할 일인지. 철회는 요청한 기관이 아니라 권리주장자가 하므로 안내가 다르다 */
  takedown?: boolean;
}) {
  const t = useReportsAdminT();
  const lawBasis = useLawBasis();
  if (basis !== undefined) {
    const { law, more } = BASIS_HELP[basis];
    return (
      <Notice>
        <HelpParagraph
          subject={t(`kasl.legalRequests.basis.${basis}`)}
          moreHelp={more === null ? undefined : t(more)}
          basis={lawBasis(
            law,
            t(`kasl.legalRequests.basis.${basis}.help.basis.article`),
            t(`kasl.legalRequests.basis.${basis}.help.basis.summary`),
          )}
        >
          {t(`kasl.legalRequests.basis.${basis}.help`)}
        </HelpParagraph>
      </Notice>
    );
  }
  if (action === undefined) return null;
  if (takedown && action === 'WITHDRAWN') {
    return <Notice>{t('kasl.legalRequests.action.WITHDRAWN.help.takedown')}</Notice>;
  }
  if (!hasActionBasis(action)) {
    return <Notice>{t(`kasl.legalRequests.action.${action}.help`)}</Notice>;
  }
  const { law, more } = ACTION_HELP[action];
  return (
    <Notice>
      <HelpParagraph
        subject={t(`kasl.legalRequests.action.${action}`)}
        moreHelp={more === null ? undefined : t(more)}
        basis={lawBasis(
          law,
          t(`kasl.legalRequests.action.${action}.help.basis.article`),
          t(`kasl.legalRequests.action.${action}.help.basis.summary`),
        )}
      >
        {t(`kasl.legalRequests.action.${action}.help`)}
      </HelpParagraph>
    </Notice>
  );
}

type Errors = Record<string, string | undefined>;

/** 오류가 생기면 폼에서 처음으로 틀린 칸에 초점을 옮긴다 */
function useFocusFirstError(errors: Errors) {
  const ref = useRef<HTMLDivElement>(null);
  useLayoutEffect(() => {
    if (Object.values(errors).every((value) => value === undefined)) return;
    const invalid = ref.current?.querySelector<HTMLElement>(
      '[aria-invalid="true"], [data-field-error]',
    );
    if (invalid === null || invalid === undefined) return;
    // 라디오 무리의 묶음은 초점을 받지 못한다: 고른(없으면 첫) 선택지로 간다
    const radio =
      invalid.getAttribute('role') === 'radiogroup'
        ? (invalid.querySelector<HTMLElement>('input[type="radio"]:checked') ??
          invalid.querySelector<HTMLElement>('input[type="radio"]:enabled'))
        : null;
    focusByCode(radio ?? invalid);
  }, [errors]);
  return ref;
}

/** 서버의 칸 오류를 그대로 보이고, 칸 오류가 아니면 다시 던진다 */
function serverErrors(error: unknown): Errors {
  const fields = fieldErrorsFromApi<Record<string, string>>(error);
  if (fields === undefined) throw error;
  return fields;
}

const trimmedOrNull = (value: string) => (value.trim() === '' ? null : value.trim());

/** 한 요청에 고를 수 있는 대상 글의 수(서버 `LegalRequests.MAX_TARGETS`) */
const LEGAL_REQUEST_MAX_TARGETS = 50;

/** 요청 하나에 보관하는 서류의 수 (서버의 `LegalRequestFiles.MAX_FILES`) */
const LEGAL_MAX_FILES = 10;

/** 파일 하나와 메일로 보내는 종류(요청서·재개 요청서)의 합계 한도: 코어 메일 첨부 한도 7MB (`MailOutbox.MAX_ATTACHMENT_BYTES`) */
const LEGAL_MAX_BYTES = 7 * 1024 * 1024;

/** 목록과 상세에 보이는 "요청한 곳". 권리주장자와 후보자의 이름은 암호화해 두므로 구분만 보인다 */
function requesterName(
  request: Pick<LegalRequest, 'basis' | 'requester'>,
  t: ReturnType<typeof useReportsAdminT>,
) {
  if (isTakedown(request.basis)) {
    return t('kasl.legalRequests.claimant');
  }
  return request.basis === 'CANDIDATE' ? t('kasl.legalRequests.candidate') : request.requester;
}

/**
 * 근거의 "요청한 곳" 기본값. 값은 메시지 `kasl.legalRequests.requester.<근거>` 한 곳에 둔다. 법이 요청 주체를 하나로
 * 정하지 않은 근거(선관위, 후보자, 노출된 개인정보)와 게시중단(권리주장자, 칸이 없다)은 빈 문자열이다
 */
function requesterDefault(basis: LegalBasis | '', t: ReturnType<typeof useReportsAdminT>): string {
  return basis === '' || isTakedown(basis) ? '' : t(`kasl.legalRequests.requester.${basis}`);
}

/** 기관이 보낸 요청·명령인지. 권리주장자(게시중단)와 후보자의 요청은 요청한 사람이 자기 정보를 적어 낸 것이다 */
const fromAgency = (basis: LegalBasis | ''): boolean =>
  basis !== '' && basis !== 'CANDIDATE' && !isTakedown(basis);

/**
 * 받은 서류 칸의 도움말. 개수와 크기의 한도는 검사가 쓰는 값이다. 기관이 보낸 서류에는 처리에 필요 없는 개인정보를 가려 달라고 함께
 * 적는다: 담당자의 정보는 보관할 까닭이 없다. 사본을 상대방에게 보내야 하는 게시중단의 서류에는 적지 않는다
 */
function filesHelp(
  t: ReturnType<typeof useReportsAdminT>,
  locale: string,
  basis: LegalBasis | '',
): string {
  const limits = t('kasl.legalRequests.files.help', {
    count: LEGAL_MAX_FILES,
    size: formatBytes(LEGAL_MAX_BYTES, locale),
  });
  return fromAgency(basis) ? `${t('kasl.legalRequests.files.help.agency')} ${limits}` : limits;
}

/** 등록하기 전에 서류의 개수와 크기를 확인한다(서버가 다시 확인한다) */
function checkFiles(
  requestDocuments: File[],
  attachments: File[],
  t: ReturnType<typeof useReportsAdminT>,
  locale: string,
): Errors {
  const found: Errors = {};
  const max = formatBytes(LEGAL_MAX_BYTES, locale);
  if (requestDocuments.length + attachments.length > LEGAL_MAX_FILES) {
    found['attachments'] = t('kasl.legalRequests.error.filesCount', { max: LEGAL_MAX_FILES });
  }
  const tooLarge = (files: File[]) => files.some((file) => file.size > LEGAL_MAX_BYTES);
  const total = requestDocuments.reduce((sum, file) => sum + file.size, 0);
  if (tooLarge(requestDocuments) || total > LEGAL_MAX_BYTES) {
    found['requestDocuments'] = t('kasl.legalRequests.error.filesSize', { max });
  }
  if (found['attachments'] === undefined && tooLarge(attachments)) {
    found['attachments'] = t('kasl.legalRequests.error.fileSize', { max });
  }
  return found;
}

type Stage = NonNullable<LegalRequest['stage']>;

/** 사이트가 지금 할 일 없이 기한이나 결과를 기다리는 단계. 글이 가려져 있어도 급한 색(빨강)으로 보이지 않는다 */
const WAITING_STAGES: readonly Stage[] = [
  'RESUME_WINDOW',
  'RESUME_SCHEDULED',
  'WAITING_OBJECTION',
  'OBJECTED',
  'KEPT',
];

/** 날짜가 있는 단계. 날짜의 뜻이 단계마다 달라 이름을 붙여 보인다 */
const DATED_STAGES = [
  'NOTICE_PENDING',
  'RESUME_WINDOW',
  'RESUME_DECISION',
  'RESUME_SCHEDULED',
  'WAITING_OBJECTION',
  'KEPT',
] as const satisfies readonly Stage[];

/** 상태 배지 옆의 그 단계의 날짜: "(재개예정일 2026년 7월 1일)". 끝난 요청과 날짜가 없는 단계는 그리지 않는다 */
function StageOn({ request }: { request: Pick<LegalRequest, 'status' | 'stage' | 'stageOn'> }) {
  const t = useReportsAdminT();
  const locale = useLocale();
  if (request.stageOn === null || request.status !== 'OPEN') return null;
  const stage = DATED_STAGES.find((each) => each === request.stage);
  const date = formatDate(request.stageOn, locale);
  return (
    <span>
      {t(
        stage === undefined ? 'kasl.legalRequests.stageOn' : `kasl.legalRequests.stageOn.${stage}`,
        { date },
      )}
    </span>
  );
}

function StageBadge({ request }: { request: Pick<LegalRequest, 'status' | 'stage' | 'blocked'> }) {
  const t = useReportsAdminT();
  if (request.status === 'CLOSED') {
    return <StatusBadge tone="neutral">{t('kasl.legalRequests.status.CLOSED')}</StatusBadge>;
  }
  const waiting = request.stage !== null && WAITING_STAGES.includes(request.stage);
  const tone: Tone = request.blocked && !waiting ? 'danger' : 'warning';
  return (
    <StatusBadge tone={tone}>
      {request.stage === null
        ? t('kasl.legalRequests.status.OPEN')
        : t(`kasl.legalRequests.stage.${request.stage}`)}
    </StatusBadge>
  );
}

/** 대상 글의 이름: 종류와 번호, 있으면 제목과 주소. 숨긴 제목은 {@link HiddenTitles}가 목록 아래에 까닭을 한 번만 적는다 */
function useTargetName() {
  const t = useReportsAdminT();
  const typeName = useTypeName();
  return (target: LegalRequest['targets'][number]) => {
    const name = t('kasl.reports.target', {
      typeName: typeName(target.targetType),
      id: target.targetId,
    });
    return [name, target.title, target.location].filter((text) => text !== null).join(' · ');
  };
}

type Target = LegalRequest['targets'][number];

const isBlocked = (target: Target) => target.reportStatus === 'BLOCKED';

/** 목록에 제목을 숨긴 글이 있으면 그 까닭을 한 번씩 적는다. 규칙은 신고 처리 화면과 같다 */
function HiddenTitles({ targets }: { targets: readonly Target[] }) {
  const t = useReportsAdminT();
  const reasons = new Set(
    targets.map((target) => target.titleHidden).filter((reason) => reason !== null),
  );
  return [...reasons].map((reason) => (
    <p key={reason} className="text-text-muted">
      {t(`kasl.reports.titleHidden.${reason}`)}
    </p>
  ));
}

/** 이름표를 붙인 대상 글 목록: 저장하면 어떻게 되는지, 어느 요청으로 가는지를 글마다 알린다 */
function TargetList({ label, targets }: { label: string; targets: readonly Target[] }) {
  const targetName = useTargetName();
  const labelId = useId();
  return (
    <div className="flex flex-col gap-1">
      <p id={labelId} className="font-bold">
        {label}
      </p>
      <ul aria-labelledby={labelId} className="list-disc ps-5">
        {targets.map((target) => (
          <li key={target.id} className="break-words">
            {targetName(target)}
          </li>
        ))}
      </ul>
    </div>
  );
}

/** 할 일을 저장하면 이 요청의 가린 글이 어떻게 되는지 */
type Outcome = 'restore' | 'remove' | 'keep';

/** 가린 글을 다시 공개하거나 지우거나 그대로 두고 끝내는 일. 일부 글에만 해당할 수 있어 글 나누기로 이어진다 */
const OUTCOME_ACTIONS: readonly LegalAction[] = [
  'WITHDRAWN',
  'OBJECTION_RESULT',
  'RELEASE_ORDER',
  'CONFIRMED',
  'REMOVE',
  'RESTORE',
];

function outcomeOf(
  request: LegalRequest,
  action: LegalAction | '',
  objectionResult: LegalObjectionResult | '',
): Outcome | null {
  switch (action) {
    case 'WITHDRAWN':
    case 'RELEASE_ORDER':
    case 'RESTORE':
      return 'restore';
    case 'REMOVE':
      return 'remove';
    case 'CONFIRMED':
      return 'keep';
    case 'OBJECTION_RESULT':
      if (objectionResult === '') return null;
      if (objectionResult === 'WITHDRAWN' || objectionResult === 'ACCEPTED') return 'restore';
      // 선거관리위원회의 삭제 요청은 이의신청이 각하·기각되면 글을 지운다
      return request.basis === 'ELECTION' && request.measure === 'DELETE' ? 'remove' : 'keep';
    default:
      return null;
  }
}

/**
 * 저장하기 전에 어느 글이 다시 공개되거나 지워지고 어느 글이 계속 가려지는지 글마다 알린다. 일부 글에만 해당하면 글 나누기로 바로
 * 간다
 */
function OutcomePreview({
  request,
  action,
  outcome,
  onSplit,
}: {
  request: LegalRequest;
  action: LegalAction | '';
  outcome: Outcome | null;
  onSplit: () => void;
}) {
  const t = useReportsAdminT();
  const blocked = request.targets.filter(isBlocked);
  if (action === '' || !OUTCOME_ACTIONS.includes(action)) return null;
  const others = request.siblings
    .map((sibling) => ({ id: sibling.id, targets: sibling.targets.filter(isBlocked) }))
    .filter((sibling) => sibling.targets.length > 0);
  const listed = outcome !== null && blocked.length > 0;
  if (!listed && !request.splittable) return null;
  return (
    <div className="flex flex-col gap-4" data-kasl-request-outcome={outcome ?? ''}>
      {listed && (
        <>
          <TargetList label={t(`kasl.legalRequests.outcome.${outcome}`)} targets={blocked} />
          {others.map((sibling) => (
            <TargetList
              key={sibling.id}
              label={t('kasl.legalRequests.outcome.keep.request', { id: sibling.id })}
              targets={sibling.targets}
            />
          ))}
          <HiddenTitles targets={[...blocked, ...others.flatMap((sibling) => sibling.targets)]} />
          {outcome === 'restore' && <p>{t('kasl.legalRequests.outcome.restore.other')}</p>}
        </>
      )}
      {request.splittable && (
        <>
          <p>{t('kasl.legalRequests.outcome.partial')}</p>
          <div>
            <Button onClick={onSplit}>{t('kasl.legalRequests.split.title')}</Button>
          </div>
        </>
      )}
    </div>
  );
}

type LegalDeadline = LegalRequest['deadlines'][number];

/** 기한의 날짜. 재개예정일은 기한이 아니라 고를 수 있는 날의 처음과 끝이고, 법이 정한 기간에 고를 날이 없으면 끝이 없다 */
function DeadlineDates({ deadline }: { deadline: LegalDeadline }) {
  const t = useReportsAdminT();
  const locale = useLocale();
  const first = formatDate(deadline.recommended, locale);
  const last = formatDate(deadline.statutory, locale);
  switch (deadline.kind) {
    case 'RESUME_DATE_RANGE':
    case 'RESUME_DATE_PASSED':
      return t('kasl.legalRequests.deadline.range', { from: first, to: last });
    case 'RESUME_DATE_FROM':
      return t('kasl.legalRequests.deadline.from', { from: first });
    default:
      return t('kasl.legalRequests.deadline.dates', { recommended: first, statutory: last });
  }
}

/** 법이 정한 재개예정일의 기간에 고를 수 있는 날이 남지 않았을 때의 그 기간과, 고를 수 있는 가장 이른 날. 남았으면 null */
function lateResumeOf(request: LegalRequest) {
  const statutory = request.deadlines.find((deadline) => deadline.kind === 'RESUME_DATE_PASSED');
  const earliest = request.deadlines.find((deadline) => deadline.kind === 'RESUME_DATE_FROM');
  if (statutory === undefined || earliest === undefined) return null;
  return {
    from: statutory.recommended,
    to: statutory.statutory,
    earliest: earliest.recommended,
  };
}

/**
 * 늦은 재개예정일의 경고. 날짜를 막지 않는 대신 저장하기 전에 보인다. 가장 이른 날보다 늦은 날을 고르면 며칠 늦는지 따로 알려,
 * 연도를 잘못 적은 먼 날도 드러난다. 고른 뒤에 나타나므로 `Alert`로 읽힌다
 *
 * @param laterDays 고른 날이 가장 이른 날보다 늦은 날수
 * @param laterId 고른 날의 경고 상자의 id. 날짜 칸의 설명으로 잇는다
 */
function LateResumeAlerts({
  late,
  today,
  resumeOn,
  laterDays,
  laterId,
}: {
  late: NonNullable<ReturnType<typeof lateResumeOf>>;
  today: string;
  resumeOn: string;
  laterDays: number;
  laterId: string;
}) {
  const t = useReportsAdminT();
  const locale = useLocale();
  return (
    <>
      <Alert
        tone="warning"
        title={t(
          late.to < today
            ? 'kasl.legalRequests.resume.late.title'
            : 'kasl.legalRequests.resume.late.title.today',
        )}
      >
        {t('kasl.legalRequests.resume.late', {
          from: formatDate(late.from, locale),
          to: formatDate(late.to, locale),
        })}
      </Alert>
      {laterDays > 0 && (
        <div id={laterId}>
          <Alert
            tone="warning"
            title={t('kasl.legalRequests.resume.later.title', {
              days: formatNumber(laterDays, locale),
            })}
          >
            {t('kasl.legalRequests.resume.later', { date: formatDate(resumeOn, locale) })}
          </Alert>
        </div>
      )}
    </>
  );
}

/** 공지한 저작권 수령인. 최고관리자가 아니어도 읽는 공개 API로 묻는다. 게시중단이 아니면 묻지 않는다 */
function useCopyrightAgentMissing(enabled: boolean): boolean {
  const api = useLegalRequestsApi();
  const agent = useQuery({
    queryKey: apiKey(COPYRIGHT_AGENT_URL),
    queryFn: ({ signal }) => api.announcedCopyrightAgent({ signal }),
    retry: false,
    enabled,
  });
  // 알 수 없으면(불러오는 중, 실패) 아무것도 알리지 않는다
  return enabled && agent.data?.configured === false;
}

/**
 * 저작권 수령인(저작권법 제103조 ④)을 공지하지 않았다는 경고. 중단은 요구를 받으면 즉시 해야 하므로 아무 일도 막지 않는다.
 * 수령인은 최고관리자만 지정할 수 있어, 그 밖의 관리자에게는 링크 대신 누구에게 부탁할지 적는다
 */
function AgentMissingNotice() {
  const t = useReportsAdminT();
  const me = useMe();
  return (
    <div data-kasl-copyright-agent-missing="">
      <Notice
        tone="warning"
        {...(me.superAdmin
          ? {
              actions: (
                <TextLink to={settingsTabPath('copyright')}>
                  {t('kasl.legalRequests.agentMissing.link')}
                </TextLink>
              ),
            }
          : {})}
      >
        {t('kasl.legalRequests.agentMissing')}
        {!me.superAdmin && ` ${t('kasl.legalRequests.agentMissing.superAdminOnly')}`}
      </Notice>
    </div>
  );
}

/** 목록의 대상 글: 첫 글의 주소(없으면 종류와 번호)와 나머지 수. 같은 접수의 요청을 여기서 가려 본다 */
function TargetsSummary({ request }: { request: LegalRequest }) {
  const t = useReportsAdminT();
  const targetName = useTargetName();
  const first = request.targets[0];
  if (first === undefined) return t('kasl.legalRequests.none');
  const name = first.location ?? targetName(first);
  return (
    <span className="break-all">
      {request.targets.length === 1
        ? name
        : t('kasl.legalRequests.targets.more', { first: name, count: request.targets.length - 1 })}
    </span>
  );
}

/** 요청 목록: 근거, 요청한 곳, 대상 글, 지금 단계, 접수 번호, 받은 날 */
export function LegalRequestListPage() {
  const t = useReportsAdminT();
  const locale = useLocale();
  const api = useLegalRequestsApi();
  const canUpdate = useCan(`${REPORTS_MENU}:UPDATE`);
  const canExport = useCan(`${REPORTS_MENU}:EXPORT`);
  const [params, setParams] = useSearchParams();
  const paging = usePagingParams();
  const requested = params.get('status') ?? 'OPEN';
  const status = (LEGAL_REQUEST_STATUSES as readonly string[]).includes(requested)
    ? (requested as LegalRequestStatus)
    : ALL;
  const { draft, setDraft, willApply } = useFilterDraft<{ status: string }>({ status }, status);
  const requests = useQuery({
    queryKey: apiKey(legalRequestsUrl(status, paging.page, paging.size)),
    queryFn: ({ signal }) => api.list(status, paging.page, paging.size, { signal }),
    placeholderData: (previous) => previous,
  });
  // 끝난 요청의 연락처·서류와 처리 경과가 언제 자동으로 파기되는지: 사이트가 설정 파일에서 고른 값이다
  const retention = useQuery({
    queryKey: apiKey(LEGAL_REQUEST_RETENTION_URL),
    queryFn: ({ signal }) => api.retention({ signal }),
    staleTime: Infinity,
  });
  // 보관 기간이 늦게 오면 설명이 늘어 아래의 필터 폼이 밀린다: 첫 응답이 모두 온 뒤 한 번에 보인다
  const settled = useFirstLoadsSettled(!requests.isPending);

  if (requests.isPending) return <WhenSettled settled={false} />;
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={t('kasl.legalRequests.title')}
        description={t('kasl.legalRequests.description')}
        {...(canUpdate || canExport
          ? {
              actions: (
                <>
                  {canExport && <LegalRequestExport />}
                  {canUpdate && (
                    <LinkButton to={LEGAL_REQUEST_NEW_PATH}>
                      {t('kasl.legalRequests.new.title')}
                    </LinkButton>
                  )}
                </>
              ),
            }
          : {})}
      />
      {retention.data !== undefined && (
        <HelpParagraph
          className="text-text-muted mb-4 max-w-3xl"
          subject={t('kasl.legalRequests.title')}
          moreHelp={
            <>
              <p>{t('kasl.legalRequests.retention.more')}</p>
              {retention.data.basis.split('\n').map((line) => (
                <p key={line} className="mt-1">
                  {line}
                </p>
              ))}
            </>
          }
        >
          {retention.data.documentsMonths === null
            ? t('kasl.legalRequests.retention.recordsOnly', { years: retention.data.recordsYears })
            : t('kasl.legalRequests.retention', {
                years: retention.data.recordsYears,
                months: retention.data.documentsMonths,
              })}
        </HelpParagraph>
      )}
      <PersonalDataNotice />
      <AdminForm
        role="search"
        aria-label={t('kasl.legalRequests.filter.form')}
        className="mb-4"
        onSubmit={(event) => {
          event.preventDefault();
          willApply(draft.status);
          setParams({ status: draft.status === ALL ? 'all' : draft.status, ...keepSize(params) });
        }}
      >
        <FilterBar>
          <SelectField
            label={t('kasl.legalRequests.field.status')}
            value={draft.status}
            onChange={(next) => {
              setDraft({ status: next });
            }}
            options={[
              { value: ALL, label: t('kasl.legalRequests.filter.all') },
              ...LEGAL_REQUEST_STATUSES.map((value) => ({
                value,
                label: t(`kasl.legalRequests.status.${value}`),
              })),
            ]}
          />
          <FilterBarControls>
            <FilterApplyButton />
          </FilterBarControls>
        </FilterBar>
      </AdminForm>
      {requests.isError ? (
        <ErrorState onRetry={() => void requests.refetch()} />
      ) : (
        <DataTable
          busy={requests.isPlaceholderData}
          caption={t('kasl.legalRequests.list.caption')}
          summary={t('kasl.legalRequests.list.summary', { total: requests.data.totalItems })}
          empty={t('kasl.legalRequests.empty')}
          columns={[
            {
              id: 'basis',
              header: t('kasl.legalRequests.field.basis'),
              rowHeader: true,
              cell: (request) => (
                <TextLink to={legalRequestPath(request.id)}>
                  {t(`kasl.legalRequests.basis.${request.basis}`)}
                </TextLink>
              ),
            },
            {
              id: 'requester',
              header: t('kasl.legalRequests.field.requester'),
              cell: (request) => requesterName(request, t),
            },
            {
              id: 'targets',
              header: t('kasl.legalRequests.field.targets'),
              cell: (request) => <TargetsSummary request={request} />,
            },
            {
              id: 'status',
              nowrap: true,
              header: t('kasl.legalRequests.field.status'),
              // 날짜는 배지 아래 줄에 둔다: 옆에 두면 줄을 바꾸지 않는 이 칸이 표를 넓힌다
              cell: (request) => (
                <span className="flex flex-col items-start gap-1">
                  <StageBadge request={request} />
                  <StageOn request={request} />
                </span>
              ),
            },
            {
              id: 'intakeNo',
              nowrap: true,
              align: 'end',
              header: t('kasl.legalRequests.field.intakeNo'),
              // 게시자마다 나뉜 요청은 접수 번호가 같다: 요청 번호를 함께 보여 가려 본다
              cell: (request) =>
                t('kasl.legalRequests.intakeNo.withId', {
                  intakeNo: request.intakeNo,
                  id: request.id,
                }),
            },
            {
              id: 'receivedOn',
              nowrap: true,
              header: t('kasl.legalRequests.field.receivedOn'),
              cell: (request) => formatDate(request.receivedOn, locale),
            },
          ]}
          rows={requests.data.items}
          getRowId={(request) => String(request.id)}
          getRowName={(request) =>
            t('kasl.legalRequests.rowName', {
              basis: t(`kasl.legalRequests.basis.${request.basis}`),
              intakeNo: request.intakeNo,
              id: request.id,
            })
          }
          pagination={paginationOf(paging, requests.data)}
        />
      )}
    </WhenSettled>
  );
}

function YesNoField({
  label,
  help,
  moreHelp,
  name,
  value,
  error,
  yes,
  no,
  onChange,
}: {
  label: string;
  help?: string;
  moreHelp?: string;
  name: string;
  value: boolean | null;
  error: string | undefined;
  yes: string;
  no: string;
  onChange: (value: boolean) => void;
}) {
  // 기본값 없이 고른다
  return (
    <RadioGroupField
      label={label}
      {...(help === undefined ? {} : { help })}
      {...(moreHelp === undefined ? {} : { moreHelp })}
      name={name}
      required
      value={value === null ? '' : String(value)}
      error={error}
      onChange={(next) => {
        onChange(next === 'true');
      }}
      options={[
        { value: 'true', label: yes },
        { value: 'false', label: no },
      ]}
    />
  );
}

/** 요청 등록: 근거를 고르면 그 근거의 요청 내용, 게시자 통지 규칙, 꼭 받는 칸이 바뀐다 */
export function LegalRequestCreatePage() {
  const t = useReportsAdminT();
  const locale = useLocale();
  const lawBasis = useLawBasis();
  const api = useLegalRequestsApi();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { typeName, settled: named } = useTypeNames();
  const bases = useQuery({
    queryKey: apiKey(LEGAL_REQUEST_BASES_URL),
    queryFn: ({ signal }) => api.bases({ signal }),
  });
  const [basis, setBasis] = useState<LegalBasis | ''>('');
  const [measure, setMeasure] = useState<LegalMeasure | ''>('');
  const [requester, setRequester] = useState('');
  const [receivedOn, setReceivedOn] = useState(() => isoDate(Date.now()));
  const [dueOn, setDueOn] = useState('');
  const [documentNo, setDocumentNo] = useState('');
  const [detail, setDetail] = useState('');
  const [work, setWork] = useState('');
  const [comply, setComply] = useState<boolean | null>(null);
  const [complyReason, setComplyReason] = useState('');
  const [notify, setNotify] = useState<boolean | null>(null);
  const [notifyReason, setNotifyReason] = useState('');
  const [opinion, setOpinion] = useState<LegalOpinion | ''>('');
  const [targetType, setTargetType] = useState('');
  const [targetIds, setTargetIds] = useState<string[]>([]);
  const [claimantName, setClaimantName] = useState('');
  const [claimantPhone, setClaimantPhone] = useState('');
  const [claimantEmail, setClaimantEmail] = useState('');
  const [claimantAddress, setClaimantAddress] = useState('');
  const [requestDocuments, setRequestDocuments] = useState<File[]>([]);
  const [attachments, setAttachments] = useState<File[]>([]);
  const [errors, setErrors] = useState<Errors>({});
  const formRef = useFocusFirstError(errors);
  const guard = useFormGuard();
  const { busy, run } = useManageAction();
  const reportTypes = useReportTargetTypes();
  // 근거를 고른 뒤에 불러오면 경고가 늦게 나타나 아래 칸이 밀린다: 화면을 열 때 불러 둔다
  const agentMissing = useCopyrightAgentMissing(true);

  if (bases.isPending || !named) return <LoadingState />;
  if (isLoadFailed(bases)) {
    return (
      <QueryFailed
        title={t('kasl.legalRequests.new.title')}
        error={bases.error}
        onRetry={() => void bases.refetch()}
      />
    );
  }
  const selected = bases.data.find((view) => view.basis === basis);
  const measureView = selected?.measures.find((view) => view.measure === measure);
  const takedown = basis !== '' && isTakedown(basis);
  const complying = selected?.optional !== true || comply === true;
  const notice = complying ? measureView?.authorNotice : 'NONE';

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: Errors = {};
    // 보이는 필수 칸은 모두 한 번에 표시한다. 하나씩 알리면 고칠 때마다 다시 눌러야 한다. 값이 맞는지는 서버가 다시 확인한다
    const need = (field: string, empty: boolean, message: string) => {
      if (empty) found[field] = message;
    };
    const blank = (value: string) => value.trim() === '';
    need('basis', basis === '', t('kasl.legalRequests.error.basis'));
    need(
      'measure',
      selected !== undefined && measure === '',
      t('kasl.legalRequests.error.measure'),
    );
    need('requester', !takedown && blank(requester), t('kasl.legalRequests.error.requester'));
    need('receivedOn', receivedOn === '', t('kasl.legalRequests.error.receivedOn'));
    need(
      'dueOn',
      selected?.dueRequired === true && dueOn === '',
      t('kasl.legalRequests.error.dueOn'),
    );
    if (takedown) {
      need('work', blank(work), t('kasl.legalRequests.error.work'));
      need('claimant.name', blank(claimantName), t('kasl.legalRequests.error.claimant'));
    }
    if (selected?.optional === true) {
      need('comply', comply === null, t('kasl.legalRequests.error.comply'));
      need('complyReason', blank(complyReason), t('kasl.legalRequests.error.complyReason'));
    }
    need(
      'opinion',
      selected?.opinion === true && opinion === '',
      t('kasl.legalRequests.error.opinion'),
    );
    if (notice === 'CHOOSE') {
      need('notifyAuthor', notify === null, t('kasl.legalRequests.error.notify'));
      need('notifyReason', blank(notifyReason), t('kasl.legalRequests.error.notifyReason'));
    }
    if (targetType === '') found['targetType'] = t('kasl.reports.agency.targetType.required');
    const ids = targetIds.map(Number);
    if (targetType !== '' && ids.length === 0) {
      found['targets'] = t('kasl.legalRequests.error.targets');
    }
    Object.assign(found, checkFiles(requestDocuments, attachments, t, locale));
    if (Object.keys(found).length > 0 || basis === '' || measure === '') {
      setErrors(found);
      return;
    }
    setErrors({});
    run(
      async () => {
        try {
          const body: LegalRequestCreate = {
            basis,
            measure,
            requester: takedown ? null : trimmedOrNull(requester),
            receivedOn,
            dueOn: dueOn === '' ? null : dueOn,
            documentNo: trimmedOrNull(documentNo),
            detail: trimmedOrNull(detail),
            work: trimmedOrNull(work),
            comply: selected?.optional === true ? comply : null,
            complyReason: selected?.optional === true ? trimmedOrNull(complyReason) : null,
            notifyAuthor: notice === 'CHOOSE' ? notify : null,
            notifyReason: notice === 'CHOOSE' ? trimmedOrNull(notifyReason) : null,
            opinion: selected?.opinion === true && opinion !== '' ? opinion : null,
            targets: ids.map((id) => ({ targetType, targetId: id })),
            claimant: takedown
              ? {
                  name: claimantName.trim(),
                  phone: trimmedOrNull(claimantPhone),
                  email: trimmedOrNull(claimantEmail),
                  address: trimmedOrNull(claimantAddress),
                }
              : null,
          };
          const created =
            requestDocuments.length + attachments.length > 0
              ? await api.createWithFiles(body, requestDocuments, attachments)
              : await api.create(body);
          guard.saved();
          await queryClient.invalidateQueries({ queryKey: [LEGAL_REQUESTS_URL] });
          await queryClient.invalidateQueries({ queryKey: [REPORTS_URL] });
          const [first] = created.requests;
          void navigate(first === undefined ? LEGAL_REQUESTS_PATH : legalRequestPath(first.id));
          return created.requests.length > 1
            ? t('kasl.legalRequests.new.doneSplit', { count: created.requests.length })
            : t('kasl.legalRequests.new.done');
        } catch (error) {
          setErrors(serverErrors(error));
          return null;
        }
      },
      { keepOnNavigate: true },
    );
  };

  return (
    <>
      <PageHeader
        title={t('kasl.legalRequests.new.title')}
        description={t('kasl.legalRequests.new.description')}
        parent={{ to: LEGAL_REQUESTS_PATH, label: t('kasl.legalRequests.title') }}
      />
      <div ref={formRef}>
        <AdminForm guardLeave={guard} onSubmit={submit}>
          <SelectField
            label={t('kasl.legalRequests.field.basis')}
            required
            value={basis}
            error={errors['basis']}
            onChange={(next) => {
              const nextBasis = next as LegalBasis | '';
              // 직접 고치지 않은 값(비었거나 앞 근거의 기본값)만 새 근거의 기본값으로 바꾼다
              if (requester.trim() === '' || requester === requesterDefault(basis, t)) {
                setRequester(requesterDefault(nextBasis, t));
              }
              setBasis(nextBasis);
              setMeasure('');
              setErrors({});
            }}
            options={[
              { value: '', label: t('kasl.legalRequests.basis.choose') },
              ...bases.data.map((view) => ({
                value: view.basis,
                label: t(`kasl.legalRequests.basis.${view.basis}`),
              })),
            ]}
          />
          {selected !== undefined && <LegalHelpNotice basis={selected.basis} />}
          {takedown && agentMissing && <AgentMissingNotice />}
          {selected !== undefined && (
            <RadioGroupField
              label={t('kasl.legalRequests.field.measure')}
              name="measure"
              required
              value={measure}
              error={errors['measure']}
              onChange={(next) => {
                setMeasure(next as LegalMeasure);
              }}
              options={selected.measures.map((view) => ({
                value: view.measure,
                label: t(`kasl.legalRequests.measure.${view.measure}`),
              }))}
            />
          )}
          {!takedown && (
            <TextField
              label={t('kasl.legalRequests.field.requester')}
              help={
                basis === '' || isTakedown(basis)
                  ? t('kasl.legalRequests.field.requester.help')
                  : t(`kasl.legalRequests.requester.${basis}.help`)
              }
              moreHelp={t('kasl.legalRequests.field.requester.more')}
              required
              maxLength={100}
              autoComplete="organization"
              value={requester}
              error={errors['requester']}
              onChange={setRequester}
            />
          )}
          <FieldRow>
            <TextField
              label={t('kasl.legalRequests.field.receivedOn')}
              width="sm"
              required
              type="date"
              autoComplete="off"
              value={receivedOn}
              error={errors['receivedOn']}
              onChange={setReceivedOn}
            />
            <TextField
              label={t('kasl.legalRequests.field.dueOn')}
              width="sm"
              help={t(
                selected?.dueRequired === true
                  ? 'kasl.legalRequests.field.dueOn.help.required'
                  : 'kasl.legalRequests.field.dueOn.help',
              )}
              required={selected?.dueRequired === true}
              type="date"
              autoComplete="off"
              value={dueOn}
              error={errors['dueOn']}
              onChange={setDueOn}
            />
          </FieldRow>
          <TextField
            label={t('kasl.legalRequests.field.documentNo')}
            width="md"
            maxLength={100}
            autoComplete="off"
            value={documentNo}
            error={errors['documentNo']}
            onChange={setDocumentNo}
          />
          <SelectField
            label={t('kasl.reports.agency.targetType')}
            width="md"
            required
            value={targetType}
            error={errors['targetType']}
            onChange={(next) => {
              setTargetType(next);
              // 종류가 바뀌면 고른 글을 비우고 찾기를 새로 연다
              setTargetIds([]);
            }}
            options={[
              { value: '', label: t('kasl.reports.agency.targetType.choose') },
              ...(reportTypes.data ?? []).map((value) => ({ value, label: typeName(value) })),
            ]}
          />
          {/* 대상 글은 번호를 적지 않고 고른 종류에서 찾아 고른다 */}
          {targetType !== '' && (
            <TargetPicker
              key={targetType}
              type={targetType}
              typeName={typeName(targetType)}
              written
              label={t('kasl.legalRequests.field.targets')}
              help={t('kasl.legalRequests.field.targets.help')}
              required
              max={LEGAL_REQUEST_MAX_TARGETS}
              value={targetIds}
              error={errors['targets']}
              onChange={setTargetIds}
              search={(...request) => api.searchTargets(targetType, ...request)}
            />
          )}
          {takedown && (
            <Notice>
              <HelpParagraph
                subject={t('kasl.legalRequests.field.targets')}
                basis={lawBasis(
                  'copyrightAct',
                  t('kasl.legalRequests.new.perAuthor.basis.article'),
                  t('kasl.legalRequests.new.perAuthor.basis.summary'),
                )}
              >
                {t('kasl.legalRequests.new.perAuthor')}
              </HelpParagraph>
            </Notice>
          )}
          {takedown && (
            <fieldset className="border-line rounded-card flex flex-col gap-3 border p-4">
              <legend className="px-1 font-bold">{t('kasl.legalRequests.claimant')}</legend>
              <p>{t('kasl.legalRequests.claimant.help')}</p>
              <Notice tone="warning">
                <HelpParagraph
                  subject={t('kasl.legalRequests.claimant')}
                  moreHelp={t('kasl.legalRequests.claimant.disclosure.more')}
                  basis={lawBasis(
                    'copyrightDecree',
                    t('kasl.legalRequests.claimant.disclosure.basis.article'),
                    t('kasl.legalRequests.claimant.disclosure.basis.summary'),
                  )}
                >
                  {t('kasl.legalRequests.claimant.disclosure')}
                </HelpParagraph>
              </Notice>
              <TextField
                label={t('kasl.legalRequests.field.work')}
                help={t('kasl.legalRequests.field.work.help')}
                required
                maxLength={500}
                autoComplete="off"
                value={work}
                error={errors['work']}
                onChange={setWork}
              />
              <PartyFields
                errors={errors}
                prefix="claimant"
                name={claimantName}
                phone={claimantPhone}
                email={claimantEmail}
                address={claimantAddress}
                onName={setClaimantName}
                onPhone={setClaimantPhone}
                onEmail={setClaimantEmail}
                onAddress={setClaimantAddress}
              />
            </fieldset>
          )}
          {selected?.optional === true && (
            <>
              <YesNoField
                label={t('kasl.legalRequests.field.comply')}
                help={t('kasl.legalRequests.field.comply.help')}
                name="comply"
                value={comply}
                error={errors['comply']}
                yes={t('kasl.legalRequests.comply.true')}
                no={t('kasl.legalRequests.comply.false')}
                onChange={setComply}
              />
              <TextAreaField
                label={t('kasl.legalRequests.field.complyReason')}
                help={t('kasl.legalRequests.field.complyReason.help')}
                required
                rows={2}
                maxLength={1000}
                autoComplete="off"
                value={complyReason}
                error={errors['complyReason']}
                onChange={setComplyReason}
              />
            </>
          )}
          {selected?.opinion === true && (
            <SelectField
              label={t('kasl.legalRequests.field.opinion')}
              help={t('kasl.legalRequests.field.opinion.help')}
              required
              value={opinion}
              error={errors['opinion']}
              onChange={(next) => {
                setOpinion(next as LegalOpinion | '');
              }}
              options={[
                { value: '', label: t('kasl.legalRequests.opinion.choose') },
                ...LEGAL_OPINIONS.map((value) => ({
                  value,
                  label: t(`kasl.legalRequests.opinion.${value}`),
                })),
              ]}
            />
          )}
          {notice === 'ALWAYS' && <Notice>{t('kasl.legalRequests.notice.ALWAYS')}</Notice>}
          {notice === 'CHOOSE' && (
            <>
              {measureView?.noticeRecommended === true && (
                <Notice tone="warning">
                  <HelpParagraph
                    subject={t('kasl.legalRequests.field.notifyAuthor')}
                    basis={lawBasis(
                      'copyrightAct',
                      t('kasl.legalRequests.notice.recommended.basis.article'),
                      t('kasl.legalRequests.notice.recommended.basis.summary'),
                    )}
                  >
                    {t('kasl.legalRequests.notice.recommended')}
                  </HelpParagraph>
                </Notice>
              )}
              <YesNoField
                label={t('kasl.legalRequests.field.notifyAuthor')}
                help={t('kasl.legalRequests.notice.CHOOSE')}
                moreHelp={t('kasl.legalRequests.notice.CHOOSE.more')}
                name="notifyAuthor"
                value={notify}
                error={errors['notifyAuthor']}
                yes={t('kasl.legalRequests.notify.true')}
                no={t('kasl.legalRequests.notify.false')}
                onChange={setNotify}
              />
              <TextAreaField
                label={t('kasl.legalRequests.field.notifyReason')}
                help={t('kasl.legalRequests.field.notifyReason.help')}
                required
                rows={2}
                maxLength={1000}
                autoComplete="off"
                value={notifyReason}
                error={errors['notifyReason']}
                onChange={setNotifyReason}
              />
            </>
          )}
          <TextAreaField
            // 계정 정지면 회원에게 보내는 통지 이메일에 그대로 들어가는 글이다: 내부용 메모로 보이지 않게 이름과 도움말을 달리한다
            label={t(
              measure === 'SUSPEND_ACCOUNT'
                ? 'kasl.legalRequests.field.detail.suspension'
                : 'kasl.legalRequests.field.detail',
            )}
            help={t(
              measure === 'SUSPEND_ACCOUNT'
                ? 'kasl.legalRequests.field.detail.suspension.help'
                : 'kasl.legalRequests.field.detail.help',
            )}
            rows={3}
            maxLength={2000}
            autoComplete="off"
            value={detail}
            error={errors['detail']}
            onChange={setDetail}
          />
          <ChosenFiles
            label={t('kasl.legalRequests.files.requestDocuments')}
            {...(takedown
              ? {
                  help: t('kasl.legalRequests.files.requestDocuments.takedown'),
                  moreHelp: t('kasl.legalRequests.files.requestDocuments.takedown.more'),
                  basis: lawBasis(
                    'copyrightDecree',
                    t('kasl.legalRequests.files.requestDocuments.takedown.basis.article'),
                    t('kasl.legalRequests.files.requestDocuments.takedown.basis.summary'),
                  ),
                }
              : {
                  help: filesHelp(t, locale, basis),
                  moreHelp: t('kasl.legalRequests.files.help.more'),
                })}
            files={requestDocuments}
            error={errors['requestDocuments'] ?? errors['files']}
            onFiles={setRequestDocuments}
          />
          <ChosenFiles
            label={t('kasl.legalRequests.files.attachments')}
            help={t('kasl.legalRequests.files.attachments.help')}
            files={attachments}
            error={errors['attachments']}
            onFiles={setAttachments}
          />
          {measureView?.blocks === true && complying && (
            <Notice tone="warning">{t('kasl.legalRequests.new.blockNotice')}</Notice>
          )}
          <div>
            <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
              {t('kasl.legalRequests.new.submit')}
            </Button>
          </div>
          <p role="status">{busy ? t('kasl.content.working') : ''}</p>
        </AdminForm>
      </div>
    </>
  );
}

/** 신고를 받는 콘텐츠의 종류(신고 처리 화면과 같은 질의) */
function useReportTargetTypes() {
  const api = useLegalRequestsApi();
  return useQuery({
    queryKey: apiKey(`${REPORTS_URL}/target-types`),
    queryFn: ({ signal }) => api.targetTypes({ signal }),
  });
}

/** 권리주장자·재개 요청자의 연락처 칸. 성명(상호)만 꼭 받는다 */
function PartyFields({
  errors,
  prefix,
  name,
  phone,
  email,
  address,
  onName,
  onPhone,
  onEmail,
  onAddress,
}: {
  errors: Errors;
  prefix: string;
  name: string;
  phone: string;
  email: string;
  address: string;
  onName: (value: string) => void;
  onPhone: (value: string) => void;
  onEmail: (value: string) => void;
  onAddress: (value: string) => void;
}) {
  const t = useReportsAdminT();
  return (
    <>
      <FieldRow>
        <TextField
          label={t('kasl.legalRequests.party.name')}
          width="md"
          required
          maxLength={100}
          autoComplete="off"
          value={name}
          error={errors[`${prefix}.name`] ?? errors[prefix]}
          onChange={onName}
        />
        <TextField
          label={t('kasl.legalRequests.party.phone')}
          width="md"
          type="tel"
          maxLength={30}
          autoComplete="off"
          value={phone}
          error={errors[`${prefix}.phone`]}
          onChange={onPhone}
        />
        <TextField
          label={t('kasl.legalRequests.party.email')}
          width="md"
          type="email"
          maxLength={254}
          autoComplete="off"
          value={email}
          error={errors[`${prefix}.email`]}
          onChange={onEmail}
        />
      </FieldRow>
      <TextField
        label={t('kasl.legalRequests.party.address')}
        maxLength={300}
        autoComplete="off"
        value={address}
        error={errors[`${prefix}.address`]}
        onChange={onAddress}
      />
    </>
  );
}

/** 요청 하나: 기한(법정 기한과 권장 처리일), 대상 글, 기록, 지금 할 수 있는 일 */
export function LegalRequestDetailPage() {
  const t = useReportsAdminT();
  const api = useLegalRequestsApi();
  const id = Number(useParams()['id']);
  const valid = Number.isSafeInteger(id) && id > 0;
  // 버전이 바뀌면 상세를 새로 그리므로, 처리한 구역이 새 화면에서 제목으로 초점을 받게 여기에 적어 둔다
  const reloadFocus = useReloadFocus<LegalPlace>();
  const request = useQuery({
    queryKey: apiKey(legalRequestUrl(id)),
    queryFn: ({ signal }) => api.get(id, { signal }),
    enabled: valid,
  });
  // 수령인의 경고는 화면 맨 위에 있어 늦게 오면 아래가 모두 밀린다: 함께 온 뒤 한 번에 보인다
  const agentMissing = useCopyrightAgentMissing(
    request.data !== undefined && isTakedown(request.data.basis) && request.data.status === 'OPEN',
  );
  const settled = useFirstLoadsSettled(!request.isPending, id);
  if (!valid || isApiError(request.error, 'not-found')) {
    return (
      <>
        <PageHeader title={t('kasl.legalRequests.notFound')} />
        <BackLink to={LEGAL_REQUESTS_PATH} label={t('kasl.legalRequests.title')} />
      </>
    );
  }
  if (request.isPending) return <WhenSettled settled={false} />;
  if (isLoadFailed(request)) {
    return (
      <QueryFailed
        title={t('kasl.legalRequests.detail.title')}
        error={request.error}
        onRetry={() => void request.refetch()}
      />
    );
  }
  return (
    <WhenSettled settled={settled}>
      <LeaveGuardScope key={request.data.id}>
        <LegalRequestDetail
          request={request.data}
          query={request}
          reloadFocus={reloadFocus}
          agentMissing={agentMissing}
        />
      </LeaveGuardScope>
    </WhenSettled>
  );
}

/** 처리한 뒤 초점을 받을 구역: 처리 기록, 받은 서류, 법적 보류 */
type LegalPlace = 'events' | 'files' | 'hold';

/** 구역과 처리 대화상자가 함께 받는 것 */
interface PartProps {
  /** 대화상자를 연 때의 요청(구역이면 지금 요청). 저장할 때 보낼 버전도 여기서 읽는다 */
  request: LegalRequest;
  reloadFocus: ReloadFocus<LegalPlace>;
  /** 409: 최신 내용을 불러온다. 대화상자의 칸은 그대로 둔다 */
  onConflict: () => Promise<unknown>;
  /** 처리한 결과의 글. 초점이 가는 구역(`place`)의 제목 아래에 보인다 */
  onResult: (place: LegalPlace, text: string, link?: ActionResultLink) => void;
}

/** 처리 대화상자가 받는 것 */
interface DialogPartProps extends PartProps {
  /** 연 뒤에 다른 곳에서 먼저 바뀌었으면 최신 내용으로 다시 연다 */
  onReload: (() => void) | undefined;
  onClose: () => void;
}

const IDLE: ActionState = { kind: 'idle' };

/** 열어 둔 처리 대화상자. 여는 동안 다른 관리자가 처리해도 칸이 사라지지 않게 연 때의 요청을 붙들어 둔다 */
interface OpenedPart {
  part: 'action' | 'suspension' | 'split' | 'hold' | 'files';
  request: LegalRequest;
  /** 처음부터 고른 할 일 */
  action?: LegalAction;
}

function LegalRequestDetail({
  request,
  query,
  reloadFocus,
  agentMissing,
}: {
  request: LegalRequest;
  query: UseQueryResult<LegalRequest>;
  reloadFocus: ReloadFocus<LegalPlace>;
  /** 저작권 수령인을 공지하지 않았는지. 게시중단이 아니면 거짓이다 */
  agentMissing: boolean;
}) {
  const t = useReportsAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const typeName = useTypeName();
  const canUpdate = useCan(`${REPORTS_MENU}:UPDATE`);
  const eventsRef = useReloadedHeading(reloadFocus, request, 'events');
  const showFailure = useShowFailure();
  const focusAfterRender = useFocusAfterRender();
  const [opened, setOpened] = useState<OpenedPart | null>(null);
  // 처리하면 버튼이 새로 그려지고 초점이 그 구역의 제목으로 간다. 결과도 그 제목 아래에 보인다: 대화상자 안에 두면 함께 사라진다
  const result = useActionStatus();
  const [resultPlace, setResultPlace] = useState<LegalPlace>('events');
  const statusOf = (place: LegalPlace) => (place === resultPlace ? result.state : IDLE);
  const open = (part: OpenedPart['part'], action?: LegalAction) => {
    // 앞의 결과를 지운다
    if (result.state.kind !== 'idle') result.reset();
    setOpened({ part, request, ...(action === undefined ? {} : { action }) });
  };
  const stale = opened !== null && opened.request.version !== request.version;
  const part = {
    request,
    reloadFocus,
    onResult: (place: LegalPlace, text: string, link?: ActionResultLink) => {
      setResultPlace(place);
      result.finish(text, link);
    },
  };
  /** 구역의 버튼으로 하는 일의 409: 새 내용에서 누른 버튼이 사라질 수 있으므로 그 구역의 제목으로 간다 */
  const conflictAt = (place: LegalPlace) => () => {
    reloadFocus.mark({ id: request.id, version: request.version, place });
    return query.refetch();
  };
  const dialog: DialogPartProps = {
    ...part,
    request: opened?.request ?? request,
    onConflict: async () => {
      const { data } = await query.refetch();
      return data !== undefined && data.version !== opened?.request.version ? 'kept' : 'reloaded';
    },
    onReload: stale
      ? () => {
          query.refetch({ throwOnError: true }).then(({ data }) => {
            setOpened((current) =>
              current === null || data === undefined ? current : { ...current, request: data },
            );
          }, showFailure);
        }
      : undefined,
    onClose: () => {
      setOpened(null);
      // 여는 동안 다른 관리자가 처리해 연 버튼이 사라졌으면 본문으로 간다
      focusAfterRender(() =>
        document.activeElement === document.body ? document.getElementById(ADMIN_MAIN_ID) : null,
      );
    },
  };
  // 최신 내용으로 다시 열면 칸을 새로 만든다
  const dialogKey = opened?.request.version;
  const yesNo = (value: boolean | null) =>
    value === null
      ? t('kasl.legalRequests.none')
      : t(value ? 'kasl.legalRequests.yes' : 'kasl.legalRequests.no');
  const suspending =
    request.measure === 'SUSPEND_ACCOUNT' &&
    request.status === 'OPEN' &&
    request.stage === 'SUSPENSION_PENDING';
  return (
    <>
      <PageHeader
        title={t(`kasl.legalRequests.basis.${request.basis}`)}
        parent={{ to: LEGAL_REQUESTS_PATH, label: t('kasl.legalRequests.title') }}
      />
      <PersonalDataNotice />
      {agentMissing && (
        <div className="mb-8">
          <AgentMissingNotice />
        </div>
      )}
      {request.status === 'OPEN' && resumeCopyPending(request) && (
        <div className="mb-8" data-kasl-resume-copy-pending="">
          <Notice tone="warning">{t('kasl.legalRequests.noticePending.resumeCopy')}</Notice>
        </div>
      )}
      {request.status === 'OPEN' && request.stage === 'NOTICE_PENDING' && (
        <NoticePending
          request={request}
          onRecord={
            canUpdate && request.actions.includes('NOTICE_DONE')
              ? () => {
                  open('action', 'NOTICE_DONE');
                }
              : undefined
          }
        />
      )}
      {request.status === 'OPEN' &&
        request.stage === 'RESUME_WINDOW' &&
        request.stageOn !== null &&
        request.events.some((event) => event.kind === 'RESUME_REJECTED') && (
          <div className="mb-8">
            <Notice>
              {t('kasl.legalRequests.rejectedWithinWindow', {
                date: formatDate(request.stageOn, locale),
              })}
            </Notice>
          </div>
        )}
      <Section title={t('kasl.legalRequests.detail.summary')}>
        <dl className="flex flex-col gap-2">
          <Row label={t('kasl.legalRequests.field.intakeNo')}>
            {t('kasl.legalRequests.intakeNo.withId', {
              intakeNo: request.intakeNo,
              id: request.id,
            })}
          </Row>
          <Row label={t('kasl.legalRequests.field.status')}>
            <StageBadge request={request} />
            <StageOn request={request} />
          </Row>
          <Row label={t('kasl.legalRequests.field.measure')}>
            {t(`kasl.legalRequests.measure.${request.measure}`)}
          </Row>
          <Row label={t('kasl.legalRequests.field.requester')}>{requesterName(request, t)}</Row>
          <Row label={t('kasl.legalRequests.field.receivedOn')}>
            {formatDate(request.receivedOn, locale)}
          </Row>
          {request.dueOn !== null && (
            <Row label={t('kasl.legalRequests.field.dueOn')}>
              {formatDate(request.dueOn, locale)}
            </Row>
          )}
          {request.documentNo !== null && (
            <Row label={t('kasl.legalRequests.field.documentNo')}>{request.documentNo}</Row>
          )}
          {request.work !== null && (
            <Row label={t('kasl.legalRequests.field.work')}>{request.work}</Row>
          )}
          {request.comply !== null && (
            <Row label={t('kasl.legalRequests.field.comply')}>
              {yesNo(request.comply)} {request.complyReason}
            </Row>
          )}
          {request.notifyAuthor !== null && (
            <Row label={t('kasl.legalRequests.field.notifyAuthor')}>
              {yesNo(request.notifyAuthor)} {request.notifyReason}
            </Row>
          )}
          {request.opinion !== null && (
            <Row label={t('kasl.legalRequests.field.opinion')}>
              {t(`kasl.legalRequests.opinion.${request.opinion}`)}
            </Row>
          )}
          {request.detail !== null && (
            <Row
              label={t(
                request.measure === 'SUSPEND_ACCOUNT'
                  ? 'kasl.legalRequests.field.detail.suspension'
                  : 'kasl.legalRequests.field.detail',
              )}
            >
              {request.detail}
            </Row>
          )}
          <Row label={t('kasl.legalRequests.field.createdBy')}>
            {request.createdByName} ({formatDateTime(request.createdAt, locale)})
          </Row>
        </dl>
      </Section>
      {request.siblings.length > 0 && <SiblingsSection request={request} />}
      {request.deadlines.length > 0 && (
        <Section title={t('kasl.legalRequests.detail.deadlines')}>
          <HelpParagraph
            subject={t('kasl.legalRequests.detail.deadlines')}
            basis={lawBasis(
              'civilAct',
              t('kasl.legalRequests.deadlines.help.basis.article'),
              t('kasl.legalRequests.deadlines.help.basis.summary'),
            )}
          >
            {t('kasl.legalRequests.deadlines.help')}
          </HelpParagraph>
          <ul className="flex flex-col gap-2">
            {request.deadlines.map((deadline) => (
              <li key={deadline.kind} className="flex flex-wrap items-center gap-2">
                <strong>{t(`kasl.legalRequests.deadline.${deadline.kind}`)}</strong>
                {deadline.immediate ? (
                  <span>{t('kasl.legalRequests.deadline.immediate')}</span>
                ) : (
                  <span>
                    <DeadlineDates deadline={deadline} />
                  </span>
                )}
                {deadline.done && (
                  <StatusBadge tone="success">{t('kasl.legalRequests.deadline.done')}</StatusBadge>
                )}
              </li>
            ))}
          </ul>
        </Section>
      )}
      <Section title={t('kasl.legalRequests.detail.targets')}>
        <ul className="flex flex-col gap-2">
          {request.targets.map((target) => (
            <li key={target.id} className="flex flex-wrap items-center gap-2">
              <span>
                {t('kasl.reports.target', {
                  typeName: typeName(target.targetType),
                  id: target.targetId,
                })}
              </span>
              {target.title !== null && <span className="break-words">{target.title}</span>}
              {target.location !== null && <span className="break-all">{target.location}</span>}
              {isBlocked(target) && (
                <StatusBadge tone="danger">{t('kasl.legalRequests.target.blocked')}</StatusBadge>
              )}
              {target.reportId !== null && (
                <TextLink to={reportPath(target.reportId)}>
                  {t('kasl.legalRequests.target.report')}
                </TextLink>
              )}
            </li>
          ))}
        </ul>
        <HiddenTitles targets={request.targets} />
      </Section>
      <Section
        title={t('kasl.legalRequests.detail.events')}
        headingRef={eventsRef}
        status={statusOf('events')}
      >
        {request.events.length === 0 ? (
          <p>{t('kasl.legalRequests.events.empty')}</p>
        ) : (
          <ol className="flex flex-col gap-2">
            {request.events.map((event) => {
              const linked = linkedRequestId(event);
              return (
                <li key={event.id}>
                  <strong>{t(`kasl.legalRequests.event.${event.kind}`)}</strong>{' '}
                  {formatDate(event.occurredOn, locale)}
                  {legalEventDetails(event, t, locale).map((text) => (
                    <Fragment key={text}>
                      {' · '}
                      {linked === null ? (
                        text
                      ) : (
                        <TextLink to={legalRequestPath(linked)}>{text}</TextLink>
                      )}
                    </Fragment>
                  ))}
                  {event.note !== null && ` · ${event.note}`}
                  {event.createdByName !== null && ` (${event.createdByName})`}
                </li>
              );
            })}
          </ol>
        )}
        {canUpdate && request.actions.length > 0 && (
          <div>
            <Button
              variant="primary"
              onClick={() => {
                open('action');
              }}
            >
              {t('kasl.legalRequests.action.title')}
            </Button>
          </div>
        )}
      </Section>
      <FilesSection
        {...part}
        onConflict={conflictAt('files')}
        status={statusOf('files')}
        onAdd={() => {
          open('files');
        }}
      />
      {(request.claimant || request.resumeRequester || request.candidate) && (
        <ContactsSection request={request} />
      )}
      {request.basis === 'COPYRIGHT_INFO_ORDER' && <AuthorInfoSection request={request} />}
      {canUpdate && suspending && (
        <SuspensionSection
          request={request}
          onOpen={() => {
            open('suspension');
          }}
        />
      )}
      {canUpdate && request.splittable && (
        <Section title={t('kasl.legalRequests.split.title')}>
          <p>
            {t(
              isTakedown(request.basis)
                ? 'kasl.legalRequests.split.help'
                : request.blocked
                  ? 'kasl.legalRequests.split.help.blocked'
                  : 'kasl.legalRequests.split.help.unblocked',
            )}
          </p>
          {request.measure === 'SUSPEND_ACCOUNT' && (
            <p>{t('kasl.legalRequests.split.help.suspension')}</p>
          )}
          <div>
            <Button
              onClick={() => {
                open('split');
              }}
            >
              {t('kasl.legalRequests.split.title')}
            </Button>
          </div>
        </Section>
      )}
      {canUpdate && (
        <HoldSection
          {...part}
          onConflict={conflictAt('hold')}
          status={statusOf('hold')}
          onOpen={() => {
            open('hold');
          }}
        />
      )}
      {/* 대화상자를 보일지는 연 때의 요청으로 정한다: 쓰는 동안 다른 관리자가 처리를 끝내도 쓰던 글이 사라지지 않는다 */}
      {opened?.part === 'files' && (
        // 서류를 더하는 일에는 버전이 없다: 다른 관리자가 먼저 처리해도 고른 파일 그대로 올릴 수 있다
        <AddFilesDialog
          {...dialog}
          request={request}
          onConflict={() => query.refetch()}
          onReload={undefined}
        />
      )}
      {opened?.part === 'suspension' && <SuspensionDialog key={dialogKey} {...dialog} />}
      {opened?.part === 'split' && <SplitDialog key={dialogKey} {...dialog} />}
      {opened?.part === 'hold' && <HoldDialog key={dialogKey} {...dialog} />}
      {opened?.part === 'action' && (
        <ActionDialog
          key={dialogKey}
          {...dialog}
          initialAction={opened.action}
          onSplit={() => {
            setOpened((current) =>
              current === null ? null : { part: 'split', request: current.request },
            );
          }}
          agentMissing={agentMissing}
        />
      )}
    </>
  );
}

/** 같은 접수의 다른 요청: 게시자마다(또는 글을 나눠) 따로 가는 절차의 지금 단계를 보이고 그 요청으로 간다 */
function SiblingsSection({ request }: { request: LegalRequest }) {
  const t = useReportsAdminT();
  const targetName = useTargetName();
  const title = t('kasl.legalRequests.siblings.title');
  // 결과를 통보할 의무가 있는 근거인지는 서버가 준 기한으로 안다. 통보를 마치거나 요청이 끝나도 목록에 남는다
  const reportsResult = request.deadlines.some((deadline) => deadline.kind === 'RESULT_REPORT');
  const name = (id: number) => t('kasl.legalRequests.siblings.request', { id });
  return (
    <Section title={title}>
      <p>
        {t(
          isTakedown(request.basis)
            ? 'kasl.legalRequests.siblings.help'
            : request.basis === 'COPYRIGHT_INFO_ORDER'
              ? 'kasl.legalRequests.siblings.help.infoOrder'
              : reportsResult
                ? 'kasl.legalRequests.siblings.help.reported'
                : 'kasl.legalRequests.siblings.help.agency',
        )}
      </p>
      <DataTable
        caption={title}
        captionHidden
        empty={t('kasl.legalRequests.none')}
        columns={[
          {
            id: 'id',
            header: t('kasl.legalRequests.siblings.id'),
            rowHeader: true,
            cell: (sibling) => (
              <TextLink to={legalRequestPath(sibling.id)}>{name(sibling.id)}</TextLink>
            ),
          },
          {
            id: 'targets',
            header: t('kasl.legalRequests.siblings.targets'),
            cell: (sibling) => (
              <ul className="flex flex-col gap-1">
                {sibling.targets.map((target) => (
                  <li key={target.id} className="break-words">
                    {targetName(target)}{' '}
                    {isBlocked(target) && (
                      <StatusBadge tone="danger">
                        {t('kasl.legalRequests.target.blocked')}
                      </StatusBadge>
                    )}
                  </li>
                ))}
              </ul>
            ),
          },
          {
            id: 'stage',
            header: t('kasl.legalRequests.field.status'),
            cell: (sibling) => (
              <span className="inline-flex flex-wrap items-center gap-2">
                <StageBadge
                  request={{ ...sibling, blocked: sibling.targets.some((each) => isBlocked(each)) }}
                />
                <StageOn request={sibling} />
              </span>
            ),
          },
        ]}
        rows={request.siblings}
        getRowId={(sibling) => String(sibling.id)}
        getRowName={(sibling) => name(sibling.id)}
      />
      <HiddenTitles targets={request.siblings.flatMap((sibling) => sibling.targets)} />
    </Section>
  );
}

/** 대상 글을 하나 이상 고르는 체크박스 묶음. 미리 고르지 않는다 */
function TargetChoices({
  label,
  help,
  targets,
  value,
  error,
  onChange,
}: {
  label: string;
  help: string;
  targets: LegalRequest['targets'];
  value: ReadonlySet<number>;
  error: string | undefined;
  onChange: (value: ReadonlySet<number>) => void;
}) {
  const targetName = useTargetName();
  const helpId = useId();
  const errorId = useId();
  return (
    <fieldset aria-describedby={helpId} className="flex flex-col gap-2">
      <legend className="mb-1 font-bold">
        {label}
        <RequiredMark />
      </legend>
      <p id={helpId} className="text-text-muted">
        {help}
      </p>
      {targets.map((target, index) => (
        <CheckboxField
          key={target.id}
          label={targetName(target)}
          value={value.has(target.id)}
          error={error}
          errorAt={errorId}
          announceError={index === 0}
          onChange={(checked) => {
            const next = new Set(value);
            if (checked) next.add(target.id);
            else next.delete(target.id);
            onChange(next);
          }}
        />
      ))}
      <HiddenTitles targets={targets} />
      <CheckboxGroupError id={errorId} error={error} />
    </fieldset>
  );
}

/** 글 나누기: 고른 글을 새 요청으로 옮긴다. 다시 합칠 수 없으므로 확인을 거친다 (WCAG 3.3.4) */
function SplitDialog({
  request,
  reloadFocus,
  onConflict,
  onReload,
  onClose,
  onResult,
}: DialogPartProps) {
  const t = useReportsAdminT();
  const api = useLegalRequestsApi();
  const queryClient = useQueryClient();
  const reload = useReloadRequest(request, reloadFocus);
  const [chosen, setChosen] = useState<ReadonlySet<number>>(new Set());
  const [confirming, setConfirming] = useState(false);
  const [errors, setErrors] = useState<Errors>({});
  const ref = useFocusFirstError(errors);
  const { busy, run } = useManageAction({
    onConflict: () => {
      setConfirming(false);
      return onConflict();
    },
  });
  const title = t('kasl.legalRequests.split.title');
  const check = () => {
    if (chosen.size === 0 || chosen.size === request.targets.length) {
      setErrors({ targetIds: t('kasl.legalRequests.error.splitTargets') });
      return;
    }
    setErrors({});
    setConfirming(true);
  };
  const split = () => {
    run(async () => {
      try {
        const updated = await api.split(request.id, {
          targetIds: [...chosen],
          version: request.version,
        });
        onClose();
        await queryClient.invalidateQueries({ queryKey: [REPORTS_URL] });
        // 나뉜 사실이 적힌 처리 기록으로 초점을 옮긴다. 철회나 결과를 이어서 기록할 새 요청을 그 자리에서 알리고 링크를 둔다
        await reload('events');
        const id = splitRequestId(updated);
        if (id === null) {
          onResult('events', t('kasl.legalRequests.action.done'));
          return null;
        }
        onResult(
          'events',
          t(
            request.blocked && !isTakedown(request.basis)
              ? 'kasl.legalRequests.split.done.blocked'
              : 'kasl.legalRequests.split.done',
            { id },
          ),
          { to: legalRequestPath(id), label: t('kasl.legalRequests.split.open', { id }) },
        );
        return null;
      } catch (error) {
        const found = serverErrors(error);
        setConfirming(false);
        setErrors(found);
        return null;
      }
    });
  };
  return (
    <>
      <FormDialog
        title={title}
        submitLabel={title}
        busy={busy}
        confirming={confirming}
        onReload={onReload}
        onSubmit={check}
        onClose={onClose}
      >
        <div ref={ref} className="contents">
          <TargetChoices
            label={t('kasl.legalRequests.split.targets')}
            help={t('kasl.legalRequests.split.targets.help')}
            targets={request.targets}
            value={chosen}
            error={errors['targetIds']}
            onChange={setChosen}
          />
        </div>
      </FormDialog>
      <ConfirmDialog
        open={confirming}
        title={title}
        description={t('kasl.legalRequests.split.confirm', {
          count: chosen.size,
          rest: request.targets.length - chosen.size,
        })}
        confirmLabel={title}
        danger
        busy={busy}
        onCancel={() => {
          setConfirming(false);
        }}
        onConfirm={split}
      >
        <TargetList
          label={t('kasl.legalRequests.split.moves')}
          targets={request.targets.filter((target) => chosen.has(target.id))}
        />
        <TargetList
          label={t('kasl.legalRequests.split.stays')}
          targets={request.targets.filter((target) => !chosen.has(target.id))}
        />
        <HiddenTitles targets={request.targets} />
        {request.blocked && !isTakedown(request.basis) && (
          <p>{t('kasl.legalRequests.split.unchanged')}</p>
        )}
      </ConfirmDialog>
    </>
  );
}

/**
 * 중단 통보를 마치기 전의 안내: 등록할 때 저절로 나간 통보와 남은 일을 처리 기록에서 읽어 보인다. 통보받은 날을 적어야 재개 요청
 * 기간을 셀 수 있으므로 [중단 통보 마침 기록]으로 폼을 바로 연다 (저작권법 시행령 제41조, 제42조)
 */
function NoticePending({
  request,
  onRecord,
}: {
  request: LegalRequest;
  /** 고칠 권한이 없으면 주지 않는다 */
  onRecord: (() => void) | undefined;
}) {
  const t = useReportsAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const progress = takedownNoticeProgress(request.events);
  const due = request.deadlines.find((deadline) => deadline.kind === 'TAKEDOWN_NOTICE');
  const title = t('kasl.legalRequests.noticePending.title');
  return (
    <section aria-label={title} className="mb-8">
      <Notice tone="warning">
        <div className="flex flex-col gap-3">
          <h2 className="font-bold">{title}</h2>
          <ul className="list-disc ps-6">
            <li>{t(`kasl.legalRequests.noticePending.claimant.${progress.claimant}`)}</li>
            {progress.mailedAuthors > 0 && (
              <li>
                {t(
                  progress.copySent
                    ? 'kasl.legalRequests.noticePending.author.mailCopy'
                    : 'kasl.legalRequests.noticePending.author.mail',
                  { count: progress.mailedAuthors },
                )}
              </li>
            )}
            {progress.authorOther && <li>{t('kasl.legalRequests.noticePending.author.other')}</li>}
            {progress.missingAuthors > 0 && (
              <li>
                {t('kasl.legalRequests.noticePending.author.missing', {
                  count: progress.missingAuthors,
                })}
              </li>
            )}
          </ul>
          {due !== undefined && (
            <HelpParagraph
              subject={title}
              basis={lawBasis(
                'copyrightDecree',
                t('kasl.legalRequests.noticePending.todo.basis.article'),
                t('kasl.legalRequests.noticePending.todo.basis.summary'),
              )}
            >
              {t('kasl.legalRequests.noticePending.todo', {
                date: formatDate(due.statutory, locale),
              })}
            </HelpParagraph>
          )}
          {onRecord !== undefined && (
            <div>
              <Button variant="primary" onClick={onRecord}>
                {t('kasl.legalRequests.noticePending.record')}
              </Button>
            </div>
          )}
        </div>
      </Notice>
    </section>
  );
}

/** 권리주장자·재개 요청자의 연락처, 요청한 후보자의 이름(재인증, 감사 로그) */
function ContactsSection({ request }: { request: LegalRequest }) {
  const t = useReportsAdminT();
  const api = useLegalRequestsApi();
  const [contacts, setContacts] = useState<LegalContact[] | null>(null);
  const { busy, run } = useManageAction();
  // 보이고 나면 누른 버튼이 사라진다: 나타난 내용의 제목으로 초점을 옮긴다 (KWCAG 6.1.2)
  const [headingRef, focusHeading] = useHeadingFocus();
  return (
    <Section
      title={t(
        request.candidate
          ? 'kasl.legalRequests.detail.candidate'
          : 'kasl.legalRequests.detail.contacts',
      )}
      headingRef={headingRef}
    >
      {contacts === null ? (
        <div>
          <Button
            aria-disabled={busy ? true : undefined}
            onClick={() => {
              run(async () => {
                setContacts(await api.contacts(request.id));
                focusHeading();
                return null;
              });
            }}
          >
            {t(
              request.candidate
                ? 'kasl.legalRequests.candidate.show'
                : 'kasl.legalRequests.contacts.show',
            )}
          </Button>
        </div>
      ) : (
        <dl className="flex flex-col gap-2">
          {contacts.map((contact) => (
            <Row key={contact.kind} label={t(`kasl.legalRequests.contact.${contact.kind}`)}>
              {[contact.name, contact.phone, contact.email, contact.address]
                .filter((value) => value !== null)
                .join(' · ')}
            </Row>
          ))}
        </dl>
      )}
    </Section>
  );
}

/** 정보 제공 명령의 게시자 정보(재인증, 사유, 감사 로그) */
function AuthorInfoSection({ request }: { request: LegalRequest }) {
  const t = useReportsAdminT();
  const api = useLegalRequestsApi();
  const [open, setOpen] = useState(false);
  const [info, setInfo] = useState<LegalAuthorInfo[] | null>(null);
  const { busy, run } = useManageAction();
  const typeName = useTypeName();
  const [headingRef, focusHeading] = useHeadingFocus();
  return (
    <Section title={t('kasl.legalRequests.detail.authorInfo')} headingRef={headingRef}>
      <p>{t('kasl.legalRequests.authorInfo.help')}</p>
      {info === null ? (
        <div>
          <Button
            onClick={() => {
              setOpen(true);
            }}
          >
            {t('kasl.legalRequests.authorInfo.show')}
          </Button>
        </div>
      ) : (
        <dl className="flex flex-col gap-2">
          {info.map((author) => (
            <Row
              key={`${author.targetType}:${author.targetId}`}
              label={t('kasl.reports.target', {
                typeName: typeName(author.targetType),
                id: author.targetId,
              })}
            >
              {[author.name, author.address, author.contact]
                .map((value) => value ?? t('kasl.legalRequests.none'))
                .join(' · ')}
            </Row>
          ))}
        </dl>
      )}
      <ReasonDialog
        open={open}
        busy={busy}
        title={t('kasl.legalRequests.authorInfo.show')}
        description={t('kasl.legalRequests.authorInfo.help')}
        reasonLabel={t('kasl.legalRequests.authorInfo.reason')}
        reasonExample={t('kasl.legalRequests.authorInfo.reason.example')}
        confirmLabel={t('kasl.legalRequests.authorInfo.show')}
        onCancel={() => {
          setOpen(false);
        }}
        onConfirm={(reason) => {
          run(async () => {
            setInfo(await api.authorInfo(request.id, reason));
            setOpen(false);
            focusHeading();
            return null;
          });
        }}
      />
    </Section>
  );
}

/** 요청을 바꾼 뒤 상세와 목록을 다시 불러온다(상세의 키는 그 주소라 목록 키로는 함께 무효가 되지 않는다) */
function refreshLegalRequest(queryClient: QueryClient, request: LegalRequest) {
  // 같은 접수의 다른 요청도 이 요청의 단계를 보이고, 한 번에 적은 통보로 함께 바뀔 수 있다
  const ids = [request.id, ...request.siblings.map((sibling) => sibling.id)];
  return Promise.all([
    ...ids.map((id) => queryClient.invalidateQueries({ queryKey: apiKey(legalRequestUrl(id)) })),
    queryClient.invalidateQueries({ queryKey: [LEGAL_REQUESTS_URL] }),
  ]);
}

/**
 * 요청을 바꾼 뒤 다시 불러온다. 상세를 새로 그리면 누른 버튼이 사라지므로 그 구역의 제목으로 초점을 옮기게 적어 둔다.
 * 새 내용이 그려진 뒤에 끝난다: 결과를 먼저 보이면 그 뒤에 화면의 길이가 바뀌어 결과가 창 밖으로 밀린다.
 * 다시 불러오기는 실패해도 던지지 않는다: 새 버전이 오지 않았으면 표시를 지워, 나중에 다른 처리로 새로 그릴 때 초점을 뺏지 않게 한다
 */
function useReloadRequest(request: LegalRequest, focus: ReloadFocus<LegalPlace>) {
  const queryClient = useQueryClient();
  return async (place: LegalPlace) => {
    // 새 내용이 먼저 그려질 수 있으므로 초점의 자리부터 적는다
    focus.mark({ id: request.id, version: request.version, place });
    await refreshLegalRequest(queryClient, request);
    await reloadedResultsShown();
    const now = queryClient.getQueryData<LegalRequest>(apiKey(legalRequestUrl(request.id)));
    if (now === undefined || now.version === request.version) focus.mark(null);
  };
}

/** 통지한 날(YYYY-MM-DD)에서 정지를 시작하는 날: 다음 날부터 7일을 센 다음 날 (서버의 `suspensionStart`와 같다) */
function suspensionStart(noticedOn: string): string {
  const day = new Date(`${noticedOn}T00:00:00Z`);
  day.setUTCDate(day.getUTCDate() + 8);
  return day.toISOString().slice(0, 10);
}

function plusDays(date: string, days: number): string {
  const day = new Date(`${date}T00:00:00Z`);
  day.setUTCDate(day.getUTCDate() + days);
  return day.toISOString().slice(0, 10);
}

/** 계정 정지의 안내와 [계정 정지 통지와 예약]. 정지할 계정이 없으면 처리 기록의 "정지할 수 없음"으로 안내한다 */
function SuspensionSection({ request, onOpen }: { request: LegalRequest; onOpen: () => void }) {
  const t = useReportsAdminT();
  const lawBasis = useLawBasis();
  const title = t('kasl.legalRequests.suspension.title');
  if (!request.targets.some((target) => target.memberAuthor)) {
    return (
      <Section title={title}>
        <Notice tone="warning">{t('kasl.legalRequests.suspension.noMember')}</Notice>
      </Section>
    );
  }
  return (
    <Section title={title}>
      <HelpParagraph
        subject={title}
        moreHelp={t('kasl.legalRequests.suspension.help.more')}
        basis={lawBasis(
          'copyrightAct',
          t('kasl.legalRequests.suspension.help.basis.article'),
          t('kasl.legalRequests.suspension.help.basis.summary'),
        )}
      >
        {t('kasl.legalRequests.suspension.help')}
      </HelpParagraph>
      <div>
        <Button variant="primary" onClick={onOpen}>
          {title}
        </Button>
      </div>
    </Section>
  );
}

/**
 * 계정 정지의 통지와 예약: 통지한 다음 날부터 7일을 센 다음 날 0시에 정지한다.
 * 보낸 통지는 되돌릴 수 없으므로 확인 대화상자에서 통지할 내용(시작·끝 날짜, 통지 문안)을 보고 [통지하고 정지 예약]을 누른다. 회원의 메일 주소가 없으면
 * 서버가 통지한 방법과 날을 요구하므로 그 칸을 보인다.
 */
function SuspensionDialog({
  request,
  reloadFocus,
  onConflict,
  onReload,
  onClose,
}: DialogPartProps) {
  const t = useReportsAdminT();
  const locale = useLocale();
  const api = useLegalRequestsApi();
  const reload = useReloadRequest(request, reloadFocus);
  const typeName = useTypeName();
  const [targetId, setTargetId] = useState('');
  const [days, setDays] = useState('');
  const [manual, setManual] = useState(false);
  const [channel, setChannel] = useState('');
  const [today] = useState(() => isoDate(Date.now()));
  const [noticedOn, setNoticedOn] = useState(today);
  const [preview, setPreview] = useState(false);
  const [errors, setErrors] = useState<Errors>({});
  const ref = useFocusFirstError(errors);
  const { busy, run } = useManageAction({
    onConflict: () => {
      setPreview(false);
      return onConflict();
    },
  });
  const members = request.targets.filter((target) => target.memberAuthor);
  const chosen = members.find((target) => String(target.id) === targetId);
  const count = Number(days);
  const validDays = /^[0-9]+$/.test(days.trim()) && count >= 1;
  const from = suspensionStart(manual && noticedOn !== '' ? noticedOn : today);
  const until = validDays ? plusDays(from, count) : from;
  const check = () => {
    const found: Errors = {};
    if (targetId === '') found['targetId'] = t('kasl.legalRequests.error.suspensionTarget');
    if (!validDays) found['days'] = t('kasl.legalRequests.error.days');
    if (manual && channel.trim() === '') found['channel'] = t('kasl.legalRequests.error.channel');
    if (manual && noticedOn === '') found['noticedOn'] = t('kasl.legalRequests.error.noticedOn');
    setErrors(found);
    if (Object.keys(found).length === 0) setPreview(true);
  };
  const submit = () => {
    if (busy) return;
    run(async () => {
      try {
        await api.suspend(request.id, {
          targetId: Number(targetId),
          days: count,
          channel: manual ? channel.trim() : null,
          noticedOn: manual ? noticedOn : null,
          version: request.version,
        });
        // 예약하면 이 구역이 사라질 수 있다: 결과가 남는 처리 기록으로 초점을 옮긴다
        onClose();
        await reload('events');
        return t('kasl.legalRequests.suspension.done');
      } catch (error) {
        // 칸 오류가 아니면 다시 던진다: 대화상자를 열어 둔 채 그 안에 이유를 보인다
        const found = serverErrors(error);
        // 회원의 메일 주소가 없으면 서버가 통지한 방법과 날을 요구한다: 그 칸을 보이고 오류를 그 칸에 단다
        if (found['channel'] !== undefined || found['noticedOn'] !== undefined) setManual(true);
        setPreview(false);
        setErrors(found);
        return null;
      }
    });
  };
  return (
    <>
      <FormDialog
        title={t('kasl.legalRequests.suspension.title')}
        submitLabel={t('kasl.legalRequests.suspension.preview')}
        busy={busy}
        confirming={preview}
        onReload={onReload}
        onSubmit={check}
        onClose={onClose}
      >
        <div ref={ref} className="contents">
          <RadioGroupField
            label={t('kasl.legalRequests.suspension.target')}
            name="suspensionTarget"
            required
            value={targetId}
            error={errors['targetId']}
            onChange={setTargetId}
            options={members.map((target) => ({
              value: String(target.id),
              label: t('kasl.reports.target', {
                typeName: typeName(target.targetType),
                id: target.targetId,
              }),
            }))}
          />
          <NumberField
            label={t('kasl.legalRequests.suspension.days')}
            unit={t('kasl.unit.days')}
            maxDigits={9}
            help={t('kasl.legalRequests.suspension.days.help')}
            required
            value={days}
            error={errors['days']}
            onChange={setDays}
          />
          {manual && (
            <fieldset className="border-line rounded-card flex flex-col gap-3 border p-4">
              <legend className="px-1 font-bold">
                {t('kasl.legalRequests.suspension.manual')}
              </legend>
              <p>{t('kasl.legalRequests.suspension.manual.help')}</p>
              <FieldRow>
                <TextField
                  label={t('kasl.legalRequests.field.channel')}
                  help={t('kasl.legalRequests.field.channel.help')}
                  width="md"
                  required
                  maxLength={50}
                  autoComplete="off"
                  value={channel}
                  error={errors['channel']}
                  onChange={setChannel}
                />
                <TextField
                  label={t('kasl.legalRequests.suspension.noticedOn')}
                  width="sm"
                  required
                  type="date"
                  autoComplete="off"
                  value={noticedOn}
                  error={errors['noticedOn']}
                  onChange={setNoticedOn}
                />
              </FieldRow>
            </fieldset>
          )}
        </div>
      </FormDialog>
      <ConfirmDialog
        open={preview}
        title={t('kasl.legalRequests.suspension.submit')}
        description={t(
          manual
            ? 'kasl.legalRequests.suspension.confirm.manual'
            : 'kasl.legalRequests.suspension.confirm.mail',
        )}
        confirmLabel={t('kasl.legalRequests.suspension.submit')}
        danger
        busy={busy}
        onCancel={() => {
          setPreview(false);
        }}
        onConfirm={submit}
      >
        <dl className="flex flex-col gap-2">
          {chosen !== undefined && (
            <Row label={t('kasl.legalRequests.suspension.target')}>
              {t('kasl.reports.target', {
                typeName: typeName(chosen.targetType),
                id: chosen.targetId,
              })}
            </Row>
          )}
          <Row label={t('kasl.legalRequests.suspension.preview.from')}>
            {formatDate(from, locale)}
          </Row>
          <Row label={t('kasl.legalRequests.suspension.preview.until')}>
            {formatDate(until, locale)}
          </Row>
          <Row label={t('kasl.legalRequests.suspension.preview.channel')}>
            {manual ? channel.trim() : t('kasl.legalRequests.suspension.preview.mail')}
          </Row>
          {manual && (
            <Row label={t('kasl.legalRequests.suspension.preview.noticedOn')}>
              {formatDate(noticedOn === '' ? today : noticedOn, locale)}
            </Row>
          )}
        </dl>
        <p>
          {t(
            request.basis === 'COPYRIGHT_RECOMMENDATION'
              ? 'kasl.legalRequests.suspension.text.COPYRIGHT_RECOMMENDATION'
              : 'kasl.legalRequests.suspension.text.COPYRIGHT_ORDER',
          )}
        </p>
        {request.detail !== null && request.detail.trim() !== '' && (
          <>
            <p>
              {t(
                request.basis === 'COPYRIGHT_RECOMMENDATION'
                  ? 'kasl.legalRequests.suspension.detail.COPYRIGHT_RECOMMENDATION'
                  : 'kasl.legalRequests.suspension.detail.COPYRIGHT_ORDER',
              )}
            </p>
            <p className="break-words whitespace-pre-wrap">{request.detail}</p>
          </>
        )}
        <p role="status">{busy ? t('kasl.content.working') : ''}</p>
      </ConfirmDialog>
    </>
  );
}

/** 메모가 처리 기록의 본문이거나 이유라 꼭 받는 일 */
const needsNote = (action: LegalAction) =>
  action === 'NOTE' || action === 'RESTORE' || action === 'NOT_SUSPENDED';

/** 지금 단계에서 할 수 있는 일을 적는다. 고른 일마다 받는 칸이 다르다 */
function ActionDialog({
  request,
  reloadFocus,
  onConflict,
  onResult,
  onReload,
  onClose,
  initialAction,
  onSplit,
  agentMissing,
}: DialogPartProps & {
  /** 처음부터 고른 할 일. 있으면 날짜 칸부터 시작한다 */
  initialAction: LegalAction | undefined;
  /** 이 대화상자를 닫고 글 나누기를 연다 */
  onSplit: () => void;
  agentMissing: boolean;
}) {
  const t = useReportsAdminT();
  const lawBasis = useLawBasis();
  const api = useLegalRequestsApi();
  const queryClient = useQueryClient();
  const [action, setAction] = useState<LegalAction | ''>(initialAction ?? '');
  const [today] = useState(() => isoDate(Date.now()));
  // 중단 통보 마침의 날짜는 게시자가 통보를 받은 날이라 오늘을 채우지 않는다: 알린 기록이 있으면 그날, 없으면 비운다
  const startOf = (next: LegalAction | '') =>
    next === 'NOTICE_DONE' ? takedownNoticeProgress(request.events).authorNotifiedOn : today;
  const [on, setOn] = useState(() => startOf(initialAction ?? ''));
  const [channel, setChannel] = useState('');
  const [result, setResult] = useState('');
  const [objectionResult, setObjectionResult] = useState<LegalObjectionResult | ''>('');
  const [note, setNote] = useState('');
  const [accept, setAccept] = useState<boolean | null>(null);
  const lateResume = lateResumeOf(request);
  // 법이 정한 기간이 지났으면 가장 이른 날부터 보인다. 기간 안에서는 채우지 않고 고르게 한다
  const [resumeOn, setResumeOn] = useState(lateResume?.earliest ?? '');
  const laterResumeDays =
    lateResume === null || resumeOn === '' ? 0 : daysBetween(lateResume.earliest, resumeOn);
  const laterResumeId = useId();
  const [notifyRejection, setNotifyRejection] = useState<boolean | null>(null);
  const [reason, setReason] = useState('');
  const [recheckOn, setRecheckOn] = useState('');
  /** 재개를 요구한 글. 글이 하나면 묻지 않는다 */
  const [resumeTargets, setResumeTargets] = useState<ReadonlySet<number>>(new Set());
  const [alsoSiblings, setAlsoSiblings] = useState(false);
  const [partyName, setPartyName] = useState('');
  const [partyPhone, setPartyPhone] = useState('');
  const [partyEmail, setPartyEmail] = useState('');
  const [partyAddress, setPartyAddress] = useState('');
  const [errors, setErrors] = useState<Errors>({});
  // 삭제는 되돌릴 수 없다: 확인 단계를 거친다 (WCAG 3.3.4)
  const [confirmRemove, setConfirmRemove] = useState(false);
  const ref = useFocusFirstError(errors);
  const onRef = useRef<HTMLInputElement>(null);
  const reload = useReloadRequest(request, reloadFocus);
  const { busy, run } = useManageAction({
    onConflict: () => {
      setConfirmRemove(false);
      return onConflict();
    },
  });
  const choose = (next: LegalAction | '') => {
    if (next === 'NOTICE_DONE' || action === 'NOTICE_DONE') setOn(startOf(next));
    setAction(next);
    setErrors({});
  };
  const withChannel: readonly LegalAction[] = [
    'AUTHOR_NOTIFIED',
    'AUTHOR_OBJECTION',
    'WARNING_DELIVERED',
    'CLAIMANT_NOTIFIED',
    'COPY_SENT',
    'SUIT_FILED',
  ];
  const choosesTargets = action === 'RESUME_REQUESTED' && request.targets.length > 1;
  // 권리주장자에게는 한 번에 알린다: 중단 통보를 기다리는 다른 요청이 있으면 거기에도 적을지 고르게 한다
  const waitingSiblings =
    action === 'CLAIMANT_NOTIFIED' && request.stage === 'NOTICE_PENDING'
      ? request.siblings.filter((sibling) => sibling.stage === 'NOTICE_PENDING').length
      : 0;
  // 정보 제공서는 글을 나눈 요청마다 따로 낼 수 있다: 한 번에 냈는지 고르게 한다. 다른 근거의 결과 통보는 서버가 함께 적는다
  const reportsTogether =
    action === 'RESULT_REPORTED' && request.siblings.some((sibling) => sibling.status === 'OPEN');
  const infoTogether = reportsTogether && request.basis === 'COPYRIGHT_INFO_ORDER';
  const outcome = outcomeOf(request, action, objectionResult);
  const submit = () => {
    if (action === '') {
      setErrors({ action: t('kasl.legalRequests.error.action') });
      return;
    }
    // 보이는 필수 칸은 모두 한 번에 표시한다
    const found: Errors = {};
    const need = (field: string, empty: boolean, message: string) => {
      if (empty) found[field] = message;
    };
    const blank = (value: string) => value.trim() === '';
    // 날짜를 비워 보내면 서버가 오늘로 적는다
    need('on', action !== 'KEEP' && on === '', t('kasl.legalRequests.error.on'));
    need(
      'channel',
      withChannel.includes(action) && blank(channel),
      t(
        action === 'SUIT_FILED'
          ? 'kasl.legalRequests.error.court'
          : 'kasl.legalRequests.error.method',
      ),
    );
    need('result', action === 'SUIT_FILED' && blank(result), t('kasl.legalRequests.error.caseNo'));
    need(
      'objectionResult',
      action === 'OBJECTION_RESULT' && objectionResult === '',
      t('kasl.legalRequests.error.objectionResult'),
    );
    need(
      'targetIds',
      choosesTargets && resumeTargets.size === 0,
      t('kasl.legalRequests.error.resumeTargets'),
    );
    need(
      'party.name',
      action === 'RESUME_REQUESTED' && blank(partyName),
      t('kasl.legalRequests.error.party'),
    );
    if (action === 'RESUME_DECISION') {
      need('accept', accept === null, t('kasl.legalRequests.error.accept'));
      need('resumeOn', accept === true && resumeOn === '', t('kasl.legalRequests.error.resumeOn'));
      need(
        'notifyRejection',
        accept === false && notifyRejection === null,
        t('kasl.legalRequests.error.notify'),
      );
      need('reason', accept === false && blank(reason), t('kasl.legalRequests.error.rejectReason'));
    }
    if (action === 'KEEP') {
      need('reason', blank(reason), t('kasl.legalRequests.error.keepReason'));
      need('recheckOn', recheckOn === '', t('kasl.legalRequests.error.reviewOn'));
    }
    need('note', needsNote(action) && blank(note), t('kasl.legalRequests.error.note'));
    setErrors(found);
    if (Object.keys(found).length > 0) return;
    if (action === 'REMOVE') setConfirmRemove(true);
    else save(action);
  };
  const save = (action: LegalAction) => {
    run(async () => {
      try {
        await api.act(request.id, {
          action,
          on: on === '' ? null : on,
          channel: trimmedOrNull(channel),
          result: trimmedOrNull(result),
          objectionResult: objectionResult === '' ? null : objectionResult,
          note: trimmedOrNull(note),
          party:
            action === 'RESUME_REQUESTED'
              ? {
                  name: partyName.trim(),
                  phone: trimmedOrNull(partyPhone),
                  email: trimmedOrNull(partyEmail),
                  address: trimmedOrNull(partyAddress),
                }
              : null,
          accept,
          resumeOn: accept === true && resumeOn !== '' ? resumeOn : null,
          notifyRejection,
          reason: trimmedOrNull(reason),
          recheckOn: recheckOn === '' ? null : recheckOn,
          targetIds: choosesTargets ? [...resumeTargets] : null,
          alsoSiblings: waitingSiblings > 0 || infoTogether ? alsoSiblings : null,
          version: request.version,
        });
        onClose();
        await queryClient.invalidateQueries({ queryKey: [REPORTS_URL] });
        // 방금 적은 처리 기록으로 초점을 옮긴다
        await reload('events');
        onResult('events', t('kasl.legalRequests.action.done'));
        return null;
      } catch (error) {
        const found = serverErrors(error);
        setConfirmRemove(false);
        setErrors(found);
        return null;
      }
    });
  };
  const rejecting = action === 'RESUME_DECISION' && accept === false;
  let fields: ReactNode = null;
  if (action === 'OBJECTION_RESULT') {
    fields = (
      <RadioGroupField
        label={t('kasl.legalRequests.field.objectionResult')}
        name="objectionResult"
        required
        value={objectionResult}
        error={errors['objectionResult']}
        onChange={(next) => {
          setObjectionResult(next as LegalObjectionResult);
        }}
        options={request.objectionResults.map((value) => ({
          value,
          label: t(`kasl.legalRequests.objectionResult.${value}`),
        }))}
      />
    );
  } else if (action === 'RESUME_REQUESTED') {
    fields = (
      <>
        {choosesTargets && (
          <TargetChoices
            label={t('kasl.legalRequests.field.resumeTargets')}
            help={t('kasl.legalRequests.field.resumeTargets.help')}
            targets={request.targets}
            value={resumeTargets}
            error={errors['targetIds']}
            onChange={setResumeTargets}
          />
        )}
        <PartyFields
          errors={errors}
          prefix="party"
          name={partyName}
          phone={partyPhone}
          email={partyEmail}
          address={partyAddress}
          onName={setPartyName}
          onPhone={setPartyPhone}
          onEmail={setPartyEmail}
          onAddress={setPartyAddress}
        />
      </>
    );
  } else if (waitingSiblings > 0) {
    fields = (
      <CheckboxField
        label={t('kasl.legalRequests.field.alsoSiblings', { count: waitingSiblings })}
        help={t('kasl.legalRequests.field.alsoSiblings.help')}
        value={alsoSiblings}
        onChange={setAlsoSiblings}
      />
    );
  } else if (infoTogether) {
    fields = (
      <CheckboxField
        label={t('kasl.legalRequests.field.submittedTogether')}
        help={t('kasl.legalRequests.field.submittedTogether.help')}
        value={alsoSiblings}
        onChange={setAlsoSiblings}
      />
    );
  } else if (reportsTogether) {
    fields = <p>{t('kasl.legalRequests.field.reportedTogether')}</p>;
  } else if (action === 'RESUME_DECISION') {
    fields = (
      <>
        <Notice tone="warning">
          <HelpParagraph
            subject={t('kasl.legalRequests.action.RESUME_DECISION')}
            moreHelp={t('kasl.legalRequests.resume.disclosure.more')}
            basis={lawBasis(
              'copyrightDecree',
              t('kasl.legalRequests.resume.disclosure.basis.article'),
              t('kasl.legalRequests.resume.disclosure.basis.summary'),
            )}
          >
            {t('kasl.legalRequests.resume.disclosure')}
          </HelpParagraph>
        </Notice>
        <YesNoField
          label={t('kasl.legalRequests.field.accept')}
          name="accept"
          value={accept}
          error={errors['accept']}
          yes={t('kasl.legalRequests.accept.true')}
          no={t('kasl.legalRequests.accept.false')}
          onChange={setAccept}
        />
        {accept === true && !hasResumeRequestFile(request) && (
          <div data-kasl-resume-request-missing="">
            <Notice tone="warning">
              <HelpParagraph
                subject={t('kasl.legalRequests.action.RESUME_DECISION')}
                basis={lawBasis(
                  'copyrightRule',
                  t('kasl.legalRequests.resume.noRequestFile.basis.article'),
                  t('kasl.legalRequests.resume.noRequestFile.basis.summary'),
                )}
              >
                {t('kasl.legalRequests.resume.noRequestFile')}
              </HelpParagraph>
            </Notice>
          </div>
        )}
        {accept === true && lateResume !== null && (
          <LateResumeAlerts
            late={lateResume}
            today={today}
            resumeOn={resumeOn}
            laterDays={laterResumeDays}
            laterId={laterResumeId}
          />
        )}
        {accept === true && (
          <TextField
            label={t('kasl.legalRequests.field.resumeOn')}
            help={t(
              lateResume === null
                ? 'kasl.legalRequests.field.resumeOn.help'
                : 'kasl.legalRequests.field.resumeOn.help.late',
            )}
            describedBy={laterResumeDays > 0 ? laterResumeId : undefined}
            basis={lawBasis(
              'copyrightDecree',
              t('kasl.legalRequests.field.resumeOn.help.basis.article'),
              t('kasl.legalRequests.field.resumeOn.help.basis.summary'),
            )}
            required
            type="date"
            autoComplete="off"
            value={resumeOn}
            error={errors['resumeOn']}
            onChange={setResumeOn}
          />
        )}
        {accept === false && (
          <>
            <YesNoField
              label={t('kasl.legalRequests.field.notifyRejection')}
              help={t('kasl.legalRequests.notice.CHOOSE')}
              moreHelp={t('kasl.legalRequests.notice.CHOOSE.more')}
              name="notifyRejection"
              value={notifyRejection}
              error={errors['notifyRejection']}
              yes={t('kasl.legalRequests.notify.true')}
              no={t('kasl.legalRequests.notify.false')}
              onChange={setNotifyRejection}
            />
            <TextAreaField
              label={t('kasl.legalRequests.field.rejectReason')}
              help={t('kasl.legalRequests.field.rejectReason.help')}
              required
              rows={2}
              maxLength={1000}
              autoComplete="off"
              value={reason}
              error={errors['reason']}
              onChange={setReason}
            />
          </>
        )}
      </>
    );
  } else if (action === 'KEEP') {
    fields = (
      <>
        <Notice>{t('kasl.legalRequests.keep.help')}</Notice>
        <TextAreaField
          label={t('kasl.legalRequests.field.keepReason')}
          help={t('kasl.legalRequests.field.keepReason.help')}
          required
          rows={2}
          maxLength={1000}
          autoComplete="off"
          value={reason}
          error={errors['reason']}
          onChange={setReason}
        />
        <TextField
          label={t('kasl.legalRequests.field.recheckOn')}
          width="sm"
          required
          type="date"
          autoComplete="off"
          value={recheckOn}
          error={errors['recheckOn']}
          onChange={setRecheckOn}
        />
      </>
    );
  }
  return (
    <>
      <FormDialog
        title={t('kasl.legalRequests.action.title')}
        submitLabel={t('kasl.legalRequests.action.submit')}
        busy={busy}
        confirming={confirmRemove}
        onReload={onReload}
        initialFocus={initialAction === undefined ? undefined : onRef}
        onSubmit={submit}
        onClose={onClose}
      >
        <div ref={ref} className="contents">
          <SelectField
            label={t('kasl.legalRequests.field.action')}
            required
            value={action}
            error={errors['action']}
            onChange={(next) => {
              choose(next as LegalAction | '');
            }}
            options={[
              { value: '', label: t('kasl.legalRequests.action.choose') },
              ...request.actions.map((value) => ({
                value,
                label: t(`kasl.legalRequests.action.${value}`),
              })),
            ]}
          />
          {action !== '' && (
            <LegalHelpNotice action={action} takedown={isTakedown(request.basis)} />
          )}
          {agentMissing && (action === 'RESUME_REQUESTED' || action === 'RESUME_DECISION') && (
            <AgentMissingNotice />
          )}
          <FieldRow>
            {action !== '' && action !== 'KEEP' && (
              <TextField
                label={t(
                  action === 'NOTICE_DONE'
                    ? 'kasl.legalRequests.field.on.NOTICE_DONE'
                    : 'kasl.legalRequests.field.on',
                )}
                inputRef={onRef}
                width="sm"
                required
                type="date"
                autoComplete="off"
                value={on}
                error={errors['on']}
                onChange={setOn}
              />
            )}
            {action !== '' && withChannel.includes(action) && (
              <TextField
                label={t(
                  action === 'SUIT_FILED'
                    ? 'kasl.legalRequests.field.court'
                    : 'kasl.legalRequests.field.channel',
                )}
                help={
                  action === 'SUIT_FILED' ? undefined : t('kasl.legalRequests.field.channel.help')
                }
                width="md"
                required
                maxLength={50}
                autoComplete="off"
                value={channel}
                error={errors['channel']}
                onChange={setChannel}
              />
            )}
            {action === 'SUIT_FILED' && (
              <TextField
                label={t('kasl.legalRequests.field.caseNo')}
                width="md"
                required
                maxLength={200}
                autoComplete="off"
                value={result}
                error={errors['result']}
                onChange={setResult}
              />
            )}
          </FieldRow>
          {fields}
          <OutcomePreview request={request} action={action} outcome={outcome} onSplit={onSplit} />
          {/* 재개를 인정하지 않을 때는 위의 이유가 처리 기록의 글이다. 서버가 메모를 따로 받지 않으므로 입력란을 두지 않는다 */}
          {action !== '' && action !== 'KEEP' && !rejecting && (
            <TextAreaField
              label={t('kasl.legalRequests.field.note')}
              help={t(
                action === 'RESTORE' || action === 'NOT_SUSPENDED'
                  ? `kasl.legalRequests.field.note.${action}.help`
                  : action === 'WITHDRAWN' && isTakedown(request.basis)
                    ? 'kasl.legalRequests.field.note.WITHDRAWN.help.takedown'
                    : 'kasl.legalRequests.field.note.help',
              )}
              required={needsNote(action)}
              rows={2}
              maxLength={1000}
              autoComplete="off"
              value={note}
              error={errors['note']}
              onChange={setNote}
            />
          )}
        </div>
      </FormDialog>
      <ConfirmDialog
        open={confirmRemove}
        title={t('kasl.legalRequests.action.REMOVE.confirm.title')}
        description={t('kasl.legalRequests.action.REMOVE.confirm.body')}
        confirmLabel={t('kasl.legalRequests.action.REMOVE.confirm.title')}
        danger
        busy={busy}
        onCancel={() => {
          setConfirmRemove(false);
        }}
        onConfirm={() => {
          save('REMOVE');
        }}
      >
        <TargetList
          label={t('kasl.legalRequests.outcome.remove')}
          targets={request.targets.filter(isBlocked)}
        />
        <HiddenTitles targets={request.targets} />
      </ConfirmDialog>
    </>
  );
}

/** 등록할 때 함께 올릴 서류: 고른 파일을 보이고 뺄 수 있다. 형식·크기·악성프로그램은 서버가 내용으로 확인한다 */
function ChosenFiles({
  label,
  help,
  moreHelp,
  basis,
  files,
  error,
  busy = false,
  onFiles,
}: {
  label: string;
  help: string;
  /** 접어 두는 보조 도움말((?) 버튼) */
  moreHelp?: string | undefined;
  /** 늘 보이는 도움말의 법 근거 */
  basis?: LegalBasisInfo | undefined;
  files: File[];
  error?: string | undefined;
  busy?: boolean;
  onFiles: (files: File[]) => void;
}) {
  const t = useReportsAdminT();
  const locale = useLocale();
  const helpId = useId();
  const errorId = useId();
  const more = useMoreHelp(label, moreHelp);
  const { listRef, fallbackRef, focusNext } = useRemovedItemFocus<HTMLUListElement>();
  return (
    <fieldset className="border-line rounded-card flex flex-col gap-3 border p-4">
      <legend className="flex items-center gap-x-1 px-1 font-bold">
        {label}
        {more.button}
      </legend>
      {more.panel}
      <HelpParagraph id={helpId} subject={label} basis={basis}>
        {help}
      </HelpParagraph>
      {error !== undefined && (
        <p id={errorId} data-field-error="" tabIndex={-1} className="text-danger font-bold">
          {error}
        </p>
      )}
      <FilePicker
        accept={LEGAL_FILE_ACCEPT}
        multiple
        busy={busy}
        buttonLabel={t('kasl.legalRequests.files.pick')}
        describedBy={error === undefined ? helpId : `${helpId} ${errorId}`}
        buttonRef={fallbackRef}
        onFiles={(next) => {
          onFiles([...files, ...next]);
        }}
      />
      {files.length > 0 && (
        <ul ref={listRef} className="flex flex-col gap-2">
          {files.map((file, index) => (
            <li key={`${String(index)}-${file.name}`} className="flex flex-wrap items-center gap-2">
              <span className="break-all">
                {file.name} ({formatBytes(file.size, locale)})
              </span>
              <Button
                onClick={() => {
                  onFiles(files.filter((_, other) => other !== index));
                  focusNext(index);
                }}
              >
                {t('kasl.legalRequests.files.remove', { name: file.name })}
              </Button>
            </li>
          ))}
        </ul>
      )}
    </fieldset>
  );
}

/** Base64로 받은 파일을 내려받을 Blob으로 */
function base64Blob(content: string, type: string): Blob {
  const binary = atob(content);
  const bytes = new Uint8Array(binary.length);
  for (let index = 0; index < binary.length; index++) bytes[index] = binary.charCodeAt(index);
  return new Blob([bytes], { type });
}

/**
 * 받은 서류: 암호화해 보관한 요청서·명령서와 붙임 서류. 열 때마다 재인증하고 감사 로그에 남는다.
 * 처리 중인 요청에는 서류를 더하고, 저작권 게시중단이면 요청서(작성자에게)·재개 요청서(권리주장자에게)의 사본을 메일로 보낸다
 */
function FilesSection({
  request,
  reloadFocus,
  onConflict,
  onResult,
  status,
  onAdd,
}: PartProps & {
  /** 이 구역 제목 아래의 상태 줄 */
  status: ActionState;
  /** [서류 추가]를 눌렀다 */
  onAdd: () => void;
}) {
  const t = useReportsAdminT();
  const locale = useLocale();
  const api = useLegalRequestsApi();
  const reload = useReloadRequest(request, reloadFocus);
  const headingRef = useReloadedHeading(reloadFocus, request, 'files');
  const canUpdate = useCan(`${REPORTS_MENU}:UPDATE`);
  const { busy, run } = useManageAction({
    onConflict: () => {
      setConfirmCopy(false);
      return onConflict();
    },
  });
  // 보낸 이메일은 되돌릴 수 없다: 누구에게 무엇이 가는지 확인하고 보낸다
  const [copyToSend, setCopyToSend] = useState<'REQUEST' | 'RESUME_REQUEST'>('REQUEST');
  const [confirmCopy, setConfirmCopy] = useState(false);
  const copyKinds = (['REQUEST', 'RESUME_REQUEST'] as const).filter(
    (copyKind) =>
      isTakedown(request.basis) &&
      request.actions.includes('COPY_SENT') &&
      request.files.some((file) => file.kind === copyKind),
  );
  return (
    <Section title={t('kasl.legalRequests.files.title')} headingRef={headingRef} status={status}>
      <p>
        {filesHelp(t, locale, request.basis)} {t('kasl.legalRequests.files.help.more')}
      </p>
      {request.files.length === 0 ? (
        <p>{t('kasl.legalRequests.files.empty')}</p>
      ) : (
        <ul className="flex flex-col gap-2">
          {request.files.map((file) => (
            <li key={file.id} className="flex flex-wrap items-center gap-2">
              <span className="wrap-anywhere">
                {t('kasl.legalRequests.files.meta', {
                  kind: t(`kasl.legalRequests.files.kind.${file.kind}`),
                  size: formatBytes(file.size, locale),
                  name: file.createdByName,
                  at: formatDateTime(file.createdAt, locale),
                })}
              </span>
              <Button
                aria-disabled={busy ? true : undefined}
                onClick={() => {
                  run(async () => {
                    const content = await api.file(request.id, file.id);
                    saveBlob(base64Blob(content.content, content.contentType), content.name);
                    return null;
                  });
                }}
              >
                {t('kasl.legalRequests.files.open', { name: file.name })}
              </Button>
            </li>
          ))}
        </ul>
      )}
      {canUpdate && copyKinds.length > 0 && (
        <div className="flex flex-col gap-2">
          <h3 className="font-bold">{t('kasl.legalRequests.copy.title')}</h3>
          <p>
            {t('kasl.legalRequests.copy.help')} {t('kasl.legalRequests.copy.help.more')}
          </p>
          <div className="flex flex-wrap gap-2">
            {copyKinds.map((copyKind) => (
              <Button
                key={copyKind}
                aria-disabled={busy ? true : undefined}
                onClick={() => {
                  if (busy) return;
                  setCopyToSend(copyKind);
                  setConfirmCopy(true);
                }}
              >
                {t(`kasl.legalRequests.copy.${copyKind}`)}
              </Button>
            ))}
          </div>
          <ConfirmDialog
            open={confirmCopy}
            title={t(`kasl.legalRequests.copy.confirm.${copyToSend}.title`)}
            description={t(`kasl.legalRequests.copy.confirm.${copyToSend}.body`)}
            confirmLabel={t('kasl.legalRequests.copy.confirm.submit')}
            busy={busy}
            onCancel={() => {
              setConfirmCopy(false);
            }}
            onConfirm={() => {
              run(async () => {
                await api.sendCopy(request.id, copyToSend, request.version);
                setConfirmCopy(false);
                await reload('files');
                onResult('files', t('kasl.legalRequests.copy.done'));
                return null;
              });
            }}
          />
        </div>
      )}
      {canUpdate && request.status === 'OPEN' && (
        <div>
          <Button onClick={onAdd}>{t('kasl.legalRequests.files.add')}</Button>
        </div>
      )}
    </Section>
  );
}

/** 처리 중인 요청에 받은 서류를 더한다. 저장하면 닫고 "받은 서류" 구역의 제목 아래에 알린다 */
function AddFilesDialog({
  request,
  reloadFocus,
  onConflict,
  onResult,
  onReload,
  onClose,
}: DialogPartProps) {
  const t = useReportsAdminT();
  const locale = useLocale();
  const api = useLegalRequestsApi();
  const reload = useReloadRequest(request, reloadFocus);
  const [kind, setKind] = useState<LegalFileKind>(
    isTakedown(request.basis) && request.resumeRequester ? 'RESUME_REQUEST' : 'REQUEST',
  );
  const [chosen, setChosen] = useState<File[]>([]);
  const [errors, setErrors] = useState<Errors>({});
  const fieldsRef = useFocusFirstError(errors);
  const { busy, run } = useManageAction({ onConflict });
  const upload = () => {
    if (chosen.length === 0) {
      setErrors({ files: t('kasl.legalRequests.files.noneChosen') });
      return;
    }
    setErrors({});
    run(async () => {
      await api.addFiles(request.id, kind, chosen);
      onClose();
      await reload('files');
      onResult('files', t('kasl.legalRequests.files.added'));
      return null;
    });
  };
  return (
    <FormDialog
      title={t('kasl.legalRequests.files.add')}
      submitLabel={t('kasl.legalRequests.files.upload')}
      busy={busy}
      onReload={onReload}
      onSubmit={upload}
      onClose={onClose}
    >
      <SelectField
        label={t('kasl.legalRequests.files.kind')}
        required
        value={kind}
        onChange={(next) => {
          setKind(next as LegalFileKind);
        }}
        options={LEGAL_FILE_KINDS.map((value) => ({
          value,
          label: t(`kasl.legalRequests.files.kind.${value}`),
        }))}
      />
      <div ref={fieldsRef}>
        <ChosenFiles
          label={t('kasl.legalRequests.files.pick')}
          {...(kind === 'ATTACHMENT'
            ? {
                help: fromAgency(request.basis)
                  ? `${t('kasl.legalRequests.files.help.agency')} ${t('kasl.legalRequests.files.attachments.help')}`
                  : t('kasl.legalRequests.files.attachments.help'),
              }
            : isTakedown(request.basis)
              ? { help: t(`kasl.legalRequests.files.add.help.${kind}`) }
              : {
                  help: filesHelp(t, locale, request.basis),
                  moreHelp: t('kasl.legalRequests.files.help.more'),
                })}
          files={chosen}
          error={errors['files']}
          busy={busy}
          onFiles={(next) => {
            setChosen(next);
            setErrors({});
          }}
        />
      </div>
    </FormDialog>
  );
}

/**
 * 법적 보류: 분쟁·소송이 진행 중이면 보관 기간이 지나도 기록·연락처·서류를 지우지 않는다.
 * 1년 안의 다시 확인할 날에 점검 알림이 뜬다
 */
function HoldSection({
  request,
  reloadFocus,
  onConflict,
  onResult,
  status,
  onOpen,
}: PartProps & {
  /** 이 구역 제목 아래의 상태 줄 */
  status: ActionState;
  /** 보류를 설정하거나 고치는 버튼을 눌렀다 */
  onOpen: () => void;
}) {
  const t = useReportsAdminT();
  const locale = useLocale();
  const api = useLegalRequestsApi();
  const reload = useReloadRequest(request, reloadFocus);
  const held = request.retentionHoldReason !== null && request.retentionHoldReviewOn !== null;
  // 해제하면 보관 기간이 지난 기록이 다음 자동 삭제 때 지워진다: 확인 단계를 거친다 (WCAG 3.3.4)
  const [confirmRelease, setConfirmRelease] = useState(false);
  // 해제하고 나면 [보류 해제] 버튼이 사라진다: 초점을 구역 제목으로 옮긴다 (KWCAG 6.1.2)
  const headingRef = useReloadedHeading(reloadFocus, request, 'hold');
  const { busy, run } = useManageAction({
    onConflict: () => {
      setConfirmRelease(false);
      return onConflict();
    },
  });
  return (
    <Section title={t('kasl.legalRequests.hold.title')} headingRef={headingRef} status={status}>
      <p>{t('kasl.legalRequests.hold.help')}</p>
      {held && (
        <div className="flex flex-wrap items-center gap-2">
          <span>
            {t('kasl.legalRequests.hold.current', {
              reason: request.retentionHoldReason ?? '',
              date: formatDate(request.retentionHoldReviewOn ?? '', locale),
            })}
          </span>
          <Button
            aria-disabled={busy ? true : undefined}
            onClick={() => {
              if (!busy) setConfirmRelease(true);
            }}
          >
            {t('kasl.legalRequests.hold.release')}
          </Button>
        </div>
      )}
      <ConfirmDialog
        open={confirmRelease}
        title={t('kasl.legalRequests.hold.releaseConfirm.title')}
        description={t('kasl.legalRequests.hold.releaseConfirm.body')}
        confirmLabel={t('kasl.legalRequests.hold.release')}
        danger
        busy={busy}
        onConfirm={() => {
          // 처리하는 동안 대화상자는 열린 채로 둔다(취소·Esc로 닫히지 않는다). 실패해도 열어 두고 그 안에 이유를 보인다
          run(async () => {
            await api.releaseRetention(request.id, request.version);
            setConfirmRelease(false);
            await reload('hold');
            onResult('hold', t('kasl.legalRequests.hold.released'));
            return null;
          });
        }}
        onCancel={() => {
          setConfirmRelease(false);
        }}
      />
      <div>
        <Button aria-disabled={busy ? true : undefined} onClick={onOpen}>
          {t(held ? 'kasl.legalRequests.hold.update' : 'kasl.legalRequests.hold.submit')}
        </Button>
      </div>
    </Section>
  );
}

/** 보류 설정과 다시 확인할 날 수정 */
function HoldDialog({
  request,
  reloadFocus,
  onConflict,
  onResult,
  onReload,
  onClose,
}: DialogPartProps) {
  const t = useReportsAdminT();
  const api = useLegalRequestsApi();
  const reload = useReloadRequest(request, reloadFocus);
  const held = request.retentionHoldReason !== null;
  const [reason, setReason] = useState(request.retentionHoldReason ?? '');
  const [reviewOn, setReviewOn] = useState(request.retentionHoldReviewOn ?? '');
  const [errors, setErrors] = useState<Errors>({});
  const ref = useFocusFirstError(errors);
  const { busy, run } = useManageAction({ onConflict });
  const submit = () => {
    const found: Errors = {};
    if (reason.trim() === '') found['reason'] = t('kasl.legalRequests.error.holdReason');
    if (reviewOn === '') found['reviewOn'] = t('kasl.legalRequests.error.reviewOn');
    setErrors(found);
    if (Object.keys(found).length > 0) return;
    run(async () => {
      try {
        await api.holdRetention(request.id, {
          reason: reason.trim(),
          reviewOn,
          version: request.version,
        });
        onClose();
        await reload('hold');
        onResult('hold', t('kasl.legalRequests.hold.done'));
        return null;
      } catch (error) {
        setErrors(serverErrors(error));
        return null;
      }
    });
  };
  const title = t(held ? 'kasl.legalRequests.hold.update' : 'kasl.legalRequests.hold.submit');
  return (
    <FormDialog
      title={title}
      submitLabel={title}
      busy={busy}
      onReload={onReload}
      onSubmit={submit}
      onClose={onClose}
    >
      <div ref={ref} className="contents">
        <TextAreaField
          label={t('kasl.legalRequests.hold.reason')}
          help={t('kasl.legalRequests.hold.reason.help')}
          required
          rows={2}
          maxLength={1000}
          autoComplete="off"
          value={reason}
          error={errors['reason']}
          onChange={setReason}
        />
        <TextField
          label={t('kasl.legalRequests.hold.reviewOn')}
          width="sm"
          required
          type="date"
          autoComplete="off"
          value={reviewOn}
          error={errors['reviewOn']}
          onChange={setReviewOn}
        />
      </div>
    </FormDialog>
  );
}

/** 처리 기록 내려받기 (CSV, 근거 열). 기간은 받은 날로 고르고 한 번에 1년까지다. 재인증과 사유가 필요하다 */
function LegalRequestExport() {
  const t = useReportsAdminT();
  const api = useLegalRequestsApi();
  return (
    <PeriodDownload
      label={t('kasl.legalRequests.export.download')}
      description={
        <>
          <p>{t('kasl.legalRequests.export.description')}</p>
          <p className="mt-2">{t('kasl.legalRequests.export.reason')}</p>
          <PersonalDataDownloadCare />
        </>
      }
      periodHelp={t('kasl.legalRequests.export.period.help')}
      initial={thisMonth}
      fallbackName="legal-requests.csv"
      download={(from, to, reason) => api.exportRecords(from, to, reason)}
    />
  );
}
