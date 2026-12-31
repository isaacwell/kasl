import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useShowFailure } from '../Failure.tsx';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import {
  type ReactNode,
  type Ref,
  type RefObject,
  type SyntheticEvent,
  useId,
  useLayoutEffect,
  useRef,
  useState,
} from 'react';
import { Navigate, useNavigate, useParams } from 'react-router';
import { hasProblemCode, isApiError, isConflict, ProblemCode } from '../../api/errors.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import {
  focusByCode,
  useFocusAfterRender,
  useRemovedRowFocus,
} from '../../headless/a11y/focus.tsx';
import { formatDate, formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { FieldError, HelpParagraph, labelClass, RequiredMark } from '../../ui/form.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { AdminDialog, CloseGuardConfirm, ConfirmDialog, useCloseGuard } from '../AdminDialog.tsx';
import {
  AdminForm,
  CheckboxField,
  FieldRow,
  RadioGroupField,
  SelectField,
  TextAreaField,
  TextField,
  useFormGuard,
} from '../AdminForm.tsx';
import { useCan, useMe } from '../auth/AuthProvider.tsx';
import { describeAuthError } from '../auth/errors.ts';
import { Button, LinkButton, TextLink } from '../Button.tsx';
import { ConflictNotice, useReloadLatest } from '../content/edit.tsx';
import { DataTable } from '../DataTable.tsx';
import { FilterApplyButton, FilterBar, FilterBarControls } from '../FilterBar.tsx';
import { useHeldForms } from '../held-forms.ts';
import { REAUTH_QUERY } from '../manage/manage-api.ts';
import { DataSubjectNames, DataSubjectPicker } from './DataSubjectPicker.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useIdentityCheckHelp } from './identity-check-help.ts';
import { Notice, useNotify } from '../Notice.tsx';
import {
  BackLink,
  ErrorState,
  LoadingState,
  PageHeader,
  type ParentPage,
  WhenSettled,
} from '../parts.tsx';
import { PersonalDataNotice } from '../PersonalDataNotice.tsx';
import { retentionHoldPath } from '../retention/retention-api.ts';
import { REVIEW_ALERTS_URL } from '../review/review-api.ts';
import { StatusBadge, type Tone } from '../StatusBadge.tsx';
import {
  RepresentativeProofFields,
  proofErrors,
  proofPayload,
  proofText,
} from './RepresentativeProof.tsx';
import { ActionNoteField } from './ActionNoteField.tsx';
import { useFieldErrors } from './field-errors.ts';
import { scopeErrorTarget } from './ProvisionScopes.tsx';
import { basisLabel } from './ProvisionParts.tsx';
import { FEATURE_PRIVACY_PROVISIONS, PRIVACY_PROVISIONS_PATH } from './provisions-api.ts';
import { WithdrawnDecisionForm, WithdrawnDecisionRows } from './WithdrawnContentDecision.tsx';
import { UnverifiedCloseForm, UnverifiedCloseOffer, UnverifiedRows } from './UnverifiedClose.tsx';
import {
  PRIVACY_REQUESTS_MENU,
  PRIVACY_REQUESTS_PATH,
  PRIVACY_REQUESTS_PROFILE_URL,
  PRIVACY_REQUESTS_URL,
  PRIVACY_REQUEST_CHANNELS,
  PRIVACY_REQUEST_KINDS,
  PRIVACY_REQUEST_NEW_PATH,
  PRIVACY_REQUEST_OUTCOMES,
  PRIVACY_REQUEST_RELATIONS,
  type PrivacyRefusalBasis,
  type PrivacyRequestChannel,
  type PrivacyRequestDetail,
  type PrivacyRequestEntry,
  type PrivacyRequestFilter,
  type PrivacyRequestKind,
  type PrivacyRequestOutcome,
  type PrivacyRequestProfile,
  type PrivacyRequestRelation,
  type PrivacyRequestState,
  type RepresentativeProof,
  daysBetween,
  outcomeBlocked,
  notListedBasesFor,
  refusalBasesFor,
  type PrivacyRequestProvisionItem,
  type PrivacyRequestUnlistedItem,
  type PrivacyRequestContinuousItem,
  type PrivacyRequestOutsideContinuousItem,
  UNLISTED_CHECK_OUTCOMES,
  privacyRequestPath,
  privacyRequestProvisionsUrl,
  privacyRequestUrl,
  privacyRequestsUrl,
  usePrivacyRequestsApi,
} from './requests-api.ts';
import { paginationOf, usePagingState } from '../paging.ts';
import { useLawBasis } from '../legal-basis.ts';

/*
 * 정보주체 요구 기록 (`/privacy-requests`, 메뉴 `privacy-requests`, 개인정보 보호법 제35~38조).
 *
 * 회원이 아닌 사람의 요구나 전화·메일·서면·방문으로 온 열람·정정·삭제·처리정지·동의 철회 요구를 접수하고,
 * 본인 확인 → 결정 → 결과 통지를 차례로 적는다. 받은 날부터 10일이 기한이다(시행령 제41조 ④ 등).
 * - 메뉴의 CREATE 권한이 있어야 접수하고, UPDATE 권한이 있어야 고치기·연기·결정·통지를 한다(없으면 버튼을 그리지 않는다).
 * - 자동 삭제 보류에 이어진 요구(`superAdminRequired`)는 최고관리자만 결정·통지한다. 담당자에게는 보류를 드러내지 않고
 *   "최고관리자의 확인이 필요합니다"만 보인다. 최고관리자에게는 보류 번호와 보류 화면 링크를 보인다.
 * - 결과를 알리면 종결한다. 그때 요구한 사람의 이름·연락처 원문을 지운다.
 * - 라디오는 기본값 없이 시작하고, 필수 입력마다 왜 묻는지를 도움말로 보인다.
 */

type T = ReturnType<typeof useKaslAdminT>;

const STATE_TONE: Record<PrivacyRequestState, Tone> = {
  OPEN: 'info',
  DUE_SOON: 'warning',
  OVERDUE: 'danger',
  DEFERRED: 'warning',
  CLOSED: 'neutral',
};

const UPDATE_PERMISSION = `${PRIVACY_REQUESTS_MENU}:UPDATE` as const;
const CREATE_PERMISSION = `${PRIVACY_REQUESTS_MENU}:CREATE` as const;

/** 한국 날짜(`YYYY-MM-DD`)를 그 언어의 표기로 */
function useDay(): (value: string) => string {
  const locale = useLocale();
  return (value) => formatDate(`${value}T00:00:00+09:00`, locale);
}

/** 기한과 남은 날 ("기한 2026. 12. 16.(4일 남음)"). 연기 중이면 날짜 기한이 없다(제35조 ③ "지체 없이") */
function deadlineText(
  t: T,
  day: (value: string) => string,
  request: { dueOn: string; state: PrivacyRequestState },
  today: string,
): string {
  if (request.state === 'DEFERRED') return t('kasl.privacyRequests.deadline.deferred');
  const date = day(request.dueOn);
  if (request.state === 'CLOSED') return t('kasl.privacyRequests.deadline.closed', { date });
  const left = daysBetween(today, request.dueOn);
  if (left < 0) return t('kasl.privacyRequests.deadline.overdue', { date, days: -left });
  if (left === 0) return t('kasl.privacyRequests.deadline.today', { date });
  return t('kasl.privacyRequests.deadline.left', { date, days: left });
}

function StateBadge({ state }: { state: PrivacyRequestState }) {
  const t = useKaslAdminT();
  return (
    <StatusBadge tone={STATE_TONE[state]}>{t(`kasl.privacyRequests.state.${state}`)}</StatusBadge>
  );
}

/** 거절 근거의 표기. 조문이 붙은 근거는 혼자 읽어도 알 수 있게 법 이름을 붙인다(선택지에서는 칸의 도움말이 법 이름을 알린다) */
const refusalBasisText = (t: T, basis: PrivacyRefusalBasis) => {
  const text = t(`kasl.privacyRequests.basis.${basis}`);
  return /^A\d/.test(basis) ? t('kasl.law.pipa.article', { article: text }) : text;
};

const kindsText = (t: T, kinds: readonly PrivacyRequestKind[]) =>
  kinds.map((kind) => t(`kasl.privacyRequests.kind.${kind}`)).join(', ');

function useProfile() {
  const api = usePrivacyRequestsApi();
  return useQuery({
    queryKey: apiKey(PRIVACY_REQUESTS_PROFILE_URL),
    queryFn: ({ signal }) => api.profile(signal),
    ...REAUTH_QUERY,
  });
}

function Failed({ title, error, onRetry }: { title: string; error: unknown; onRetry: () => void }) {
  const t = useKaslAdminT();
  return (
    <>
      <PageHeader title={title} />
      <ErrorState description={describeAuthError(error, t)} onRetry={onRetry} />
    </>
  );
}

function Section({
  id,
  title,
  children,
  ref,
}: {
  id: string;
  title: string;
  children: ReactNode;
  ref?: Ref<HTMLElement>;
}) {
  return (
    <section
      ref={ref}
      aria-labelledby={id}
      className="border-line mb-8 flex flex-col gap-3 border-b pb-8"
    >
      <h2 id={id} className="text-xl font-bold">
        {title}
      </h2>
      {children}
    </section>
  );
}

function Row({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex flex-col gap-0.5 sm:flex-row sm:gap-4">
      <dt className="font-bold sm:w-48 sm:shrink-0">{label}</dt>
      <dd className="break-words whitespace-pre-wrap">{children}</dd>
    </div>
  );
}

/** 목록 (`/privacy-requests`): 받은 날, 종류, 경로, 기한과 남은 날, 상태 */
export function PrivacyRequestListPage() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const day = useDay();
  const api = usePrivacyRequestsApi();
  const canCreate = useCan(CREATE_PERMISSION);
  const me = useMe();
  // 고른 보기는 [적용]을 눌러야 목록에 적용된다
  const [filter, setFilter] = useState<PrivacyRequestFilter>('all');
  const [draftFilter, setDraftFilter] = useState<PrivacyRequestFilter>('all');
  const paging = usePagingState();
  const profile = useProfile();
  const list = useQuery({
    queryKey: apiKey(privacyRequestsUrl(filter, paging.page, paging.size)),
    queryFn: ({ signal }) => api.list(filter, paging.page, paging.size, signal),
    placeholderData: (previous) => previous,
    ...REAUTH_QUERY,
  });
  const title = t('kasl.privacyRequests.title');
  if (profile.isPending || list.isPending) return <LoadingState />;
  if (isLoadFailed(profile) || list.isError) {
    return (
      <Failed
        title={title}
        error={profile.error ?? list.error}
        onRetry={() => {
          void profile.refetch();
          void list.refetch();
        }}
      />
    );
  }
  const today = profile.data.today;
  const data = list.data;
  const rowName = (request: { id: number; receivedOn: string }) =>
    t('kasl.privacyRequests.rowName', { date: day(request.receivedOn), id: request.id });
  return (
    <>
      <PageHeader
        title={title}
        description={t('kasl.privacyRequests.description')}
        descriptionBasis={lawBasis(
          'pipaDecree',
          t('kasl.privacyRequests.description.basis.article'),
          t('kasl.privacyRequests.description.basis.summary'),
        )}
        {...(canCreate
          ? {
              actions: (
                <LinkButton to={PRIVACY_REQUEST_NEW_PATH} variant="primary">
                  {t('kasl.privacyRequests.new')}
                </LinkButton>
              ),
            }
          : {})}
      />
      <HelpParagraph
        className="text-text-muted mb-4 max-w-3xl"
        subject={t('kasl.privacyRequests.title')}
        moreHelp={t('kasl.privacyRequests.retention.more')}
      >
        {t('kasl.privacyRequests.retention', { years: profile.data.retentionYears })}
      </HelpParagraph>
      <PersonalDataNotice />
      <AdminForm
        role="search"
        aria-label={t('kasl.privacyRequests.filter.form')}
        className="mb-4"
        onSubmit={(event: SyntheticEvent) => {
          event.preventDefault();
          setFilter(draftFilter);
          paging.setPage(1);
        }}
      >
        <FilterBar className="max-w-xl">
          <SelectField
            label={t('kasl.privacyRequests.filter')}
            value={draftFilter}
            onChange={(value) => {
              setDraftFilter(value as PrivacyRequestFilter);
            }}
            options={(['all', 'open', 'closed'] as const).map((value) => ({
              value,
              label: t(`kasl.privacyRequests.filter.${value}`),
            }))}
          />
          <FilterBarControls>
            <FilterApplyButton />
          </FilterBarControls>
        </FilterBar>
      </AdminForm>
      <DataTable
        busy={list.isPlaceholderData}
        caption={t('kasl.privacyRequests.list.caption')}
        summary={t('kasl.privacyRequests.list.summary', { total: data.totalItems })}
        empty={t(
          filter === 'all' && canCreate
            ? 'kasl.privacyRequests.list.empty.first'
            : 'kasl.privacyRequests.list.empty',
        )}
        columns={[
          {
            id: 'receivedOn',
            nowrap: true,
            header: t('kasl.privacyRequests.field.receivedOn'),
            rowHeader: true,
            cell: (request) => (
              <TextLink to={privacyRequestPath(request.id)}>{rowName(request)}</TextLink>
            ),
          },
          {
            id: 'kinds',
            header: t('kasl.privacyRequests.field.kinds'),
            cell: (request) => kindsText(t, request.kinds),
          },
          {
            id: 'channel',
            nowrap: true,
            header: t('kasl.privacyRequests.field.channel'),
            cell: (request) => t(`kasl.privacyRequests.channel.${request.channel}`),
          },
          {
            id: 'dueOn',
            nowrap: true,
            header: t('kasl.privacyRequests.field.dueOn'),
            cell: (request) => deadlineText(t, day, request, today),
          },
          {
            id: 'state',
            nowrap: true,
            header: t('kasl.privacyRequests.field.state'),
            cell: (request) => (
              <span className="flex flex-wrap items-center gap-2">
                <StateBadge state={request.state} />
                {request.outcome !== null && (
                  <span>{t(`kasl.privacyRequests.outcome.${request.outcome}`)}</span>
                )}
                {request.onlineUnverified && (
                  <StatusBadge tone="info">
                    {t('kasl.privacyRequests.online.unverified')}
                  </StatusBadge>
                )}
                {request.superAdminRequired && request.state !== 'CLOSED' && (
                  <StatusBadge tone="neutral">
                    {me.superAdmin && request.holdId !== null
                      ? t('kasl.privacyRequests.holdLinked', { id: request.holdId })
                      : t('kasl.privacyRequests.superAdminRequired.badge')}
                  </StatusBadge>
                )}
              </span>
            ),
          },
        ]}
        rows={data.items}
        getRowId={(request) => String(request.id)}
        getRowName={rowName}
        pagination={paginationOf(paging, data)}
      />
    </>
  );
}

/** 요구 접수 (`/privacy-requests/new`, CREATE 권한) */
export function PrivacyRequestNewPage() {
  const t = useKaslAdminT();
  const api = usePrivacyRequestsApi();
  const navigate = useNavigate();
  const notify = useNotify();
  const queryClient = useQueryClient();
  const profile = useProfile();
  const title = t('kasl.privacyRequests.new');
  // 정보주체 기록의 종류가 늦게 오면 고르는 칸이 늘어 아래 칸과 [접수]가 밀린다: 모두 온 뒤 보인다
  const settled = useFirstLoadsSettled(!profile.isPending);
  if (profile.isPending) return <WhenSettled settled={false} />;
  if (isLoadFailed(profile)) {
    return <Failed title={title} error={profile.error} onRetry={() => void profile.refetch()} />;
  }
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={title}
        description={t('kasl.privacyRequests.new.description')}
        parent={{ to: PRIVACY_REQUESTS_PATH, label: t('kasl.privacyRequests.title') }}
      />
      <IntakeForm
        profile={profile.data}
        initial={EMPTY_INTAKE}
        version={0}
        submitLabel={t('kasl.privacyRequests.new.submit')}
        save={(body) => api.register(body)}
        onSaved={async (saved) => {
          queryClient.setQueryData(apiKey(privacyRequestUrl(saved.id)), saved);
          await Promise.all([
            queryClient.invalidateQueries({ queryKey: [PRIVACY_REQUESTS_URL] }),
            queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
          ]);
          notify(t('kasl.privacyRequests.new.done'), { keepOnNavigate: true });
          await navigate(privacyRequestPath(saved.id));
        }}
      />
    </WhenSettled>
  );
}

interface IntakeValues {
  receivedOn: string;
  channel: PrivacyRequestChannel | '';
  kinds: readonly PrivacyRequestKind[];
  relation: PrivacyRequestRelation | '';
  representativeProof: RepresentativeProof | '';
  representativeProofNote: string;
  requestDetail: string;
  identityCheck: string;
  /** 이 요구의 정보주체 기록(`member:42`, `form-submission:7` …) */
  subjectRefs: string[];
  requesterName: string;
  requesterContact: string;
  withdrawnContent: boolean;
}

type IntakeErrors = Partial<Record<keyof IntakeValues, string>>;

const EMPTY_INTAKE: IntakeValues = {
  receivedOn: '',
  channel: '',
  kinds: [],
  relation: '',
  representativeProof: '',
  representativeProofNote: '',
  requestDetail: '',
  identityCheck: '',
  subjectRefs: [],
  requesterName: '',
  requesterContact: '',
  withdrawnContent: false,
};

/** 고를 수 있는 기록 수(서버 `PrivacyFeature.REQUEST_MAX_SUBJECTS`)와 종류마다의 수: 회원은 한 명이다(그 회원이 요구의 회원이 된다) */
const REQUEST_MAX_SUBJECTS = 100;
const REQUEST_MAX_PER_TYPE = { member: 1 } as const;

/** 요구의 정보주체 기록. 자동 삭제 보류 화면에서 적은 열람 요구는 `subjectRefs` 없이 `subject`만 있어 함께 넣는다 */
function subjectRefsOf(data: PrivacyRequestDetail): string[] {
  const refs = [...data.subjectRefs];
  if (data.subject !== null && !refs.includes(data.subject)) refs.unshift(data.subject);
  return refs;
}

function intakeOf(data: PrivacyRequestDetail): IntakeValues {
  return {
    receivedOn: data.receivedOn,
    // 자동 삭제 보류 화면에서 경로 없이 적은 열람 요구다: 고칠 때 경로를 고른다
    channel: data.channel === 'UNRECORDED' ? '' : data.channel,
    kinds: data.kinds,
    relation: data.relation,
    representativeProof: data.representativeProof ?? '',
    representativeProofNote: data.representativeProofNote ?? '',
    requestDetail: data.requestDetail ?? '',
    identityCheck: data.identityCheck ?? '',
    subjectRefs: subjectRefsOf(data),
    requesterName: data.requesterName ?? '',
    requesterContact: data.requesterContact ?? '',
    withdrawnContent: data.withdrawnContent,
  };
}

const INTAKE_ORDER = [
  'receivedOn',
  'channel',
  'kinds',
  'relation',
  'representativeProof',
  'representativeProofNote',
  'requestDetail',
  'identityCheck',
  'subjectRefs',
  'requesterName',
  'requesterContact',
  'withdrawnContent',
] as const satisfies readonly (keyof IntakeValues)[];

/** 접수 칸 (접수와 고치기가 함께 쓴다) */
function IntakeForm({
  profile,
  initial,
  version,
  submitLabel,
  save,
  onSaved,
  onConflict,
  onEdit,
  cancelTo,
  outcome = null,
}: {
  profile: PrivacyRequestProfile;
  initial: IntakeValues;
  version: number;
  submitLabel: string;
  save: (body: PrivacyRequestEntry) => Promise<PrivacyRequestDetail>;
  onSaved: (saved: PrivacyRequestDetail) => Promise<unknown>;
  /** 버전이 맞지 않을 때 다시 불러온다. `'kept'`면 고치던 칸을 그대로 두었다 */
  onConflict?: () => Promise<unknown>;
  /** 칸을 고쳤다 */
  onEdit?: () => void;
  /** 고치기: [취소]가 돌아갈 상세 화면 */
  cancelTo?: string;
  /** 고치는 요구의 결과(접수 때는 없음) */
  outcome?: PrivacyRequestOutcome | null;
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const showFailure = useShowFailure();
  // 결과를 정한 요구는 결정의 근거(본인 확인 방법, 대리권을 확인한 서류)를 비울 수 없다(서버·DB도 같은 규칙).
  // "거둬들임"으로 정한 요구는 처음부터 비어 있을 수 있다(확인하기 전에 거둬들임)
  const confirmed = outcome !== null && outcome !== 'WITHDRAWN';
  const identityCheckHelp = useIdentityCheckHelp(confirmed ? 'decided' : 'intake');
  const [values, setValues] = useState(initial);
  const [errors, setErrors] = useFieldErrors<IntakeErrors>({
    ...values,
    // 대리인이 아니면 확인 서류가 필요 없고, 서류를 바꾸면 "그 밖의 방법"의 칸이 달라진다
    representativeProof: `${values.relation} ${values.representativeProof}`,
    representativeProofNote: `${values.representativeProof} ${values.representativeProofNote}`,
    // 탈퇴 회원의 글은 요구의 종류와 고른 기록에 함께 달렸다
    withdrawnContent: [
      values.withdrawnContent,
      values.kinds.join(),
      values.subjectRefs.join(),
    ].join(' '),
  });
  const guard = useFormGuard();
  const [busy, setBusy] = useState(false);
  const kindsId = useId();
  const receivedOnRef = useRef<HTMLInputElement>(null);
  const channelRef = useRef<HTMLInputElement>(null);
  const kindsRef = useRef<HTMLInputElement>(null);
  const relationRef = useRef<HTMLInputElement>(null);
  const proofRef = useRef<HTMLInputElement>(null);
  const proofNoteRef = useRef<HTMLInputElement>(null);
  const requestDetailRef = useRef<HTMLTextAreaElement>(null);
  const identityCheckRef = useRef<HTMLTextAreaElement>(null);
  const subjectRefsRef = useRef<HTMLButtonElement>(null);
  const requesterNameRef = useRef<HTMLInputElement>(null);
  const requesterContactRef = useRef<HTMLInputElement>(null);
  const withdrawnContentRef = useRef<HTMLInputElement>(null);
  const refs = {
    receivedOn: receivedOnRef,
    channel: channelRef,
    kinds: kindsRef,
    relation: relationRef,
    representativeProof: proofRef,
    representativeProofNote: proofNoteRef,
    requestDetail: requestDetailRef,
    identityCheck: identityCheckRef,
    subjectRefs: subjectRefsRef,
    requesterName: requesterNameRef,
    requesterContact: requesterContactRef,
    withdrawnContent: withdrawnContentRef,
  };
  const set =
    <K extends keyof IntakeValues>(name: K) =>
    (value: IntakeValues[K]) => {
      setValues((current) => ({ ...current, [name]: value }));
    };

  const show = (found: IntakeErrors) => {
    setErrors(found);
    const first = INTAKE_ORDER.find((name) => found[name] !== undefined);
    const target = first === undefined ? null : refs[first].current;
    if (target !== null) focusByCode(target);
  };

  const check = (): IntakeErrors => {
    const hasMember = values.subjectRefs.some((ref) => ref.startsWith('member:'));
    const found: IntakeErrors = {};
    if (values.receivedOn === '' || values.receivedOn > profile.today) {
      found.receivedOn = t('kasl.privacyRequests.error.receivedOn');
    }
    if (values.channel === '') found.channel = t('kasl.privacyRequests.error.channel');
    if (values.kinds.length === 0) found.kinds = t('kasl.privacyRequests.error.kinds');
    if (values.relation === '') found.relation = t('kasl.privacyRequests.error.relation');
    // 접수 때는 확인 서류를 비워도 된다(결정 전에 고른다). "그 밖의 방법"을 골랐으면 방법이 꼭 있다
    Object.assign(
      found,
      proofErrors(
        t,
        values.relation,
        values.representativeProof,
        values.representativeProofNote,
        confirmed,
        confirmed,
      ),
    );
    if (values.requestDetail.trim() === '') {
      found.requestDetail = t('kasl.privacyRequests.error.requestDetail');
    }
    if (confirmed && values.identityCheck.trim() === '') {
      found.identityCheck = t('kasl.privacyRequests.error.identityCheck.decided');
    }
    // 탈퇴한 회원이 남긴 글의 요구는 삭제 요구이고 회원을 지정하지 않는다(글과 회원의 연결이 지워졌다)
    if (values.withdrawnContent && (!values.kinds.includes('DELETION') || hasMember)) {
      found.withdrawnContent = t('kasl.privacyRequests.error.withdrawnContent');
    }
    return found;
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found = check();
    if (Object.keys(found).length > 0 || values.channel === '' || values.relation === '') {
      show(found);
      return;
    }
    setErrors({});
    const optional = (value: string) => (value.trim() === '' ? null : value.trim());
    const body: PrivacyRequestEntry = {
      receivedOn: values.receivedOn,
      channel: values.channel,
      kinds: [...values.kinds],
      relation: values.relation,
      ...proofPayload(values.relation, values.representativeProof, values.representativeProofNote),
      requestDetail: values.requestDetail.trim(),
      identityCheck: optional(values.identityCheck),
      // 회원은 고른 기록에서 서버가 꺼낸다(회원은 하나까지)
      memberId: null,
      subjectRefs: [...values.subjectRefs],
      requesterName: optional(values.requesterName),
      requesterContact: optional(values.requesterContact),
      version,
      withdrawnContent: values.withdrawnContent,
    };
    setBusy(true);
    save(body)
      .then(
        (saved) => {
          guard.saved();
          return onSaved(saved);
        },
        async (error: unknown) => {
          const fields = fieldErrorsFromApi<Required<IntakeValues> & { memberId: string }>(error);
          const known: IntakeErrors = {};
          for (const name of INTAKE_ORDER) {
            // 서버의 회원 번호(`memberId`) 오류는 기록 고르기 칸에 붙인다
            const message =
              fields?.[name] ?? (name === 'subjectRefs' ? fields?.memberId : undefined);
            if (message !== undefined) known[name] = message;
          }
          if (Object.keys(known).length > 0) {
            show(known);
            return;
          }
          const reloaded = isConflict(error) && onConflict !== undefined;
          const kept = reloaded && (await onConflict().catch(() => undefined)) === 'kept';
          showFailure(error, { reloaded, kept });
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const kindsHelpId = `${kindsId}-help`;
  const kindsErrorId = `${kindsId}-error`;
  return (
    <AdminForm guardLeave={guard} onSubmit={submit} {...(onEdit === undefined ? {} : { onEdit })}>
      <TextField
        label={t('kasl.privacyRequests.field.receivedOn')}
        help={t('kasl.privacyRequests.field.receivedOn.help', { days: profile.deadlineDays })}
        required
        type="date"
        autoComplete="off"
        max={profile.today}
        value={values.receivedOn}
        error={errors.receivedOn}
        inputRef={receivedOnRef}
        onChange={set('receivedOn')}
      />
      <RadioGroupField
        label={t('kasl.privacyRequests.field.channel')}
        help={t('kasl.privacyRequests.field.channel.help')}
        moreHelp={t('kasl.privacyRequests.field.channel.help.more')}
        basis={lawBasis(
          'pipaDecree',
          t('kasl.privacyRequests.field.channel.help.basis.article'),
          t('kasl.privacyRequests.field.channel.help.basis.summary'),
        )}
        required
        name="kasl-privacy-request-channel"
        value={values.channel}
        error={errors.channel}
        inputRef={channelRef}
        onChange={(value) => {
          set('channel')(value as PrivacyRequestChannel);
        }}
        options={PRIVACY_REQUEST_CHANNELS.map((value) => ({
          value,
          label: t(`kasl.privacyRequests.channel.${value}`),
        }))}
      />
      <fieldset className="flex flex-col gap-1.5" aria-describedby={kindsHelpId}>
        <legend className={labelClass}>
          {t('kasl.privacyRequests.field.kinds')}
          <RequiredMark />
        </legend>
        {PRIVACY_REQUEST_KINDS.map((kind, index) => (
          <CheckboxField
            key={kind}
            label={t(`kasl.privacyRequests.kind.${kind}.option`)}
            value={values.kinds.includes(kind)}
            {...(index === 0 ? { inputRef: kindsRef } : {})}
            error={errors.kinds}
            errorAt={kindsErrorId}
            announceError={index === 0}
            onChange={(checked) => {
              set('kinds')(
                checked
                  ? PRIVACY_REQUEST_KINDS.filter(
                      (each) => each === kind || values.kinds.includes(each),
                    )
                  : values.kinds.filter((each) => each !== kind),
              );
            }}
          />
        ))}
        {/* 칸의 설명(aria-describedby)에는 문장만 넣고 (?) 버튼의 이름은 넣지 않는다 */}
        <HelpParagraph
          className="text-text-muted"
          subject={t('kasl.privacyRequests.field.kinds')}
          moreHelp={t('kasl.privacyRequests.field.kinds.help.more')}
        >
          <span id={kindsHelpId}>{t('kasl.privacyRequests.field.kinds.help')}</span>
        </HelpParagraph>
        {errors.kinds !== undefined && <FieldError id={kindsErrorId}>{errors.kinds}</FieldError>}
      </fieldset>
      <RadioGroupField
        label={t('kasl.privacyRequests.field.relation')}
        help={t('kasl.privacyRequests.field.relation.help')}
        moreHelp={t('kasl.privacyRequests.field.relation.help.more')}
        basis={lawBasis(
          'pipaDecree',
          t('kasl.privacyRequests.field.relation.help.basis.article'),
          t('kasl.privacyRequests.field.relation.help.basis.summary'),
        )}
        required
        name="kasl-privacy-request-relation"
        value={values.relation}
        error={errors.relation}
        inputRef={relationRef}
        onChange={(value) => {
          set('relation')(value as PrivacyRequestRelation);
        }}
        options={PRIVACY_REQUEST_RELATIONS.map((value) => ({
          value,
          label: t(`kasl.privacyRequests.relation.${value}`),
        }))}
      />
      <RepresentativeProofFields
        relation={values.relation}
        proof={values.representativeProof}
        note={values.representativeProofNote}
        required={confirmed}
        context={confirmed ? 'decided' : undefined}
        errors={errors}
        proofRef={proofRef}
        noteRef={proofNoteRef}
        onProofChange={set('representativeProof')}
        onNoteChange={set('representativeProofNote')}
      />
      <TextAreaField
        label={t('kasl.privacyRequests.field.requestDetail')}
        help={t('kasl.privacyRequests.field.requestDetail.help')}
        moreHelp={t('kasl.privacyRequests.field.requestDetail.help.more')}
        required
        rows={4}
        maxLength={1000}
        autoComplete="off"
        value={values.requestDetail}
        error={errors.requestDetail}
        inputRef={requestDetailRef}
        onChange={set('requestDetail')}
      />
      <TextAreaField
        label={t('kasl.privacyRequests.field.identityCheck')}
        {...identityCheckHelp}
        required={confirmed}
        rows={2}
        maxLength={500}
        autoComplete="off"
        value={values.identityCheck}
        error={errors.identityCheck}
        inputRef={identityCheckRef}
        onChange={set('identityCheck')}
      />
      {(profile.withdrawnContentTypes.length > 0 || values.withdrawnContent) && (
        <CheckboxField
          label={t('kasl.privacyRequests.field.withdrawnContent')}
          help={t('kasl.privacyRequests.field.withdrawnContent.help')}
          moreHelp={t('kasl.privacyRequests.field.withdrawnContent.help.more')}
          value={values.withdrawnContent}
          error={errors.withdrawnContent}
          inputRef={withdrawnContentRef}
          onChange={set('withdrawnContent')}
        />
      )}
      {/* 요구의 정보주체 기록: 회원·폼 제출·비회원 댓글을 100개까지, 회원은 하나 */}
      <DataSubjectPicker
        context="privacy-requests"
        label={t('kasl.privacyRequests.field.subjectRefs')}
        help={t('kasl.privacyRequests.field.subjectRefs.help')}
        moreHelp={t('kasl.privacyRequests.field.subjectRefs.help.more')}
        max={REQUEST_MAX_SUBJECTS}
        maxPerType={REQUEST_MAX_PER_TYPE}
        value={values.subjectRefs}
        error={errors.subjectRefs}
        inputRef={subjectRefsRef}
        onChange={set('subjectRefs')}
      />
      <fieldset className="border-line rounded-card flex flex-col gap-4 border p-4">
        <legend className="px-1 font-bold">{t('kasl.privacyRequests.requester.legend')}</legend>
        <p className="text-text-muted">{t('kasl.privacyRequests.requester.help')}</p>
        <FieldRow>
          <TextField
            label={t('kasl.privacyRequests.field.requesterName')}
            width="md"
            maxLength={100}
            autoComplete="off"
            value={values.requesterName}
            error={errors.requesterName}
            inputRef={requesterNameRef}
            onChange={set('requesterName')}
          />
          <TextField
            label={t('kasl.privacyRequests.field.requesterContact')}
            help={t('kasl.privacyRequests.field.requesterContact.help')}
            maxLength={200}
            autoComplete="off"
            value={values.requesterContact}
            error={errors.requesterContact}
            inputRef={requesterContactRef}
            onChange={set('requesterContact')}
          />
        </FieldRow>
      </fieldset>
      <div className="flex flex-wrap gap-2">
        <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
          {submitLabel}
        </Button>
        {cancelTo !== undefined && (
          <LinkButton to={cancelTo}>{t('kasl.privacyRequests.cancel')}</LinkButton>
        )}
      </div>
      <p role="status">{busy ? t('kasl.content.working') : ''}</p>
    </AdminForm>
  );
}

/** 요구 하나 (`/privacy-requests/:id`): 접수 → 본인 확인 → 결정 → 결과 통지 */
export function PrivacyRequestDetailPage() {
  return (
    <RequestScreen>
      {({ data, profile, back }) => <RequestDetail data={data} profile={profile} back={back} />}
    </RequestScreen>
  );
}

/** 접수 내용 고치기 (`/privacy-requests/:id/edit`, UPDATE 권한). 칸이 많아 상세의 결정·통지와 섞지 않는다 */
export function PrivacyRequestEditPage() {
  return (
    <RequestScreen>
      {(loaded) => (
        // 다른 요구면 새로 시작한다. 버전이 바뀌어도 고치던 칸은 남긴다(`useHeldForms`)
        <RequestEdit key={loaded.data.id} {...loaded} />
      )}
    </RequestScreen>
  );
}

interface LoadedRequest {
  data: PrivacyRequestDetail;
  profile: PrivacyRequestProfile;
  back: ParentPage;
  query: { refetch: () => Promise<{ data?: PrivacyRequestDetail | undefined }> };
}

function RequestScreen({ children }: { children: (loaded: LoadedRequest) => ReactNode }) {
  const t = useKaslAdminT();
  const api = usePrivacyRequestsApi();
  const id = Number(useParams()['id']);
  const valid = Number.isSafeInteger(id) && id > 0;
  const request = useQuery({
    queryKey: apiKey(privacyRequestUrl(id)),
    queryFn: ({ signal }) => api.get(id, signal),
    enabled: valid,
    ...REAUTH_QUERY,
  });
  const profile = useProfile();
  const back: ParentPage = { to: PRIVACY_REQUESTS_PATH, label: t('kasl.privacyRequests.title') };
  // 제공 현황(열람 요구)·정보주체 이름은 따로 온다. 늦게 온 제공 현황이 아래의 결정 폼을 밀지 않게 모두 온 뒤 보인다
  const settled = useFirstLoadsSettled(!request.isPending && !profile.isPending, id);
  if (!valid || isApiError(request.error, 'not-found')) {
    return (
      <>
        <PageHeader
          title={t('kasl.privacyRequests.notFound.title')}
          description={t('kasl.privacyRequests.notFound.body')}
        />
        <BackLink {...back} />
      </>
    );
  }
  if (request.isPending || profile.isPending) return <WhenSettled settled={false} />;
  if (isLoadFailed(request) || isLoadFailed(profile)) {
    return (
      <Failed
        title={t('kasl.privacyRequests.detail.title')}
        error={request.error ?? profile.error}
        onRetry={() => {
          void request.refetch();
          void profile.refetch();
        }}
      />
    );
  }
  return (
    <WhenSettled settled={settled}>
      {children({ data: request.data, profile: profile.data, back, query: request })}
    </WhenSettled>
  );
}

/** 요구를 바꾼 뒤 목록·제공 현황·점검 알림을 다시 받게 한다 */
function useAcceptRequest() {
  const queryClient = useQueryClient();
  return async (next: PrivacyRequestDetail) => {
    queryClient.setQueryData(apiKey(privacyRequestUrl(next.id)), next);
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: [PRIVACY_REQUESTS_URL] }),
      // 결정에 적은 원본 명단 확인(확인한 사람·시각)이 제공 현황에 보이게 다시 받는다
      queryClient.invalidateQueries({ queryKey: apiKey(privacyRequestProvisionsUrl(next.id)) }),
      queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
    ]);
  };
}

function RequestEdit({ data, profile, query }: LoadedRequest) {
  const t = useKaslAdminT();
  const day = useDay();
  const api = usePrivacyRequestsApi();
  const notify = useNotify();
  const navigate = useNavigate();
  const accept = useAcceptRequest();
  const canUpdate = useCan(UPDATE_PERMISSION);
  const forms = useHeldForms(data, (each) => each.version);
  const reloadLatest = useReloadLatest();
  const form = forms.form('intake');
  const detailPath = privacyRequestPath(data.id);
  // 종결했거나 처리 권한이 없으면 고칠 수 없다(상세에도 버튼이 없다). 주소로 바로 오면 상세로 보낸다
  if (!canUpdate || data.state === 'CLOSED') return <Navigate to={detailPath} replace />;
  return (
    <>
      <PageHeader
        title={t('kasl.privacyRequests.edit.action')}
        parent={{
          to: detailPath,
          label: t('kasl.privacyRequests.detail.heading', {
            date: day(data.receivedOn),
            id: data.id,
          }),
        }}
      />
      <PersonalDataNotice />
      {forms.stale && (
        <div className="mb-6">
          <ConflictNotice
            onReload={() => {
              reloadLatest(query, forms.discard);
            }}
          />
        </div>
      )}
      <IntakeForm
        key={form.key}
        profile={profile}
        initial={intakeOf(form.data)}
        version={form.data.version}
        submitLabel={t('kasl.privacyRequests.edit.submit')}
        outcome={form.data.outcome}
        onEdit={form.edit}
        cancelTo={detailPath}
        save={(body) => api.update(data.id, body)}
        onConflict={() => forms.conflict(() => query.refetch())}
        onSaved={async (next) => {
          forms.done(form.data, next, 'intake');
          await accept(next);
          notify(t('kasl.privacyRequests.edit.done'), { keepOnNavigate: true });
          await navigate(detailPath);
        }}
      />
    </>
  );
}

type Step = 'received' | 'identity' | 'decision' | 'notice';

function RequestDetail({
  data,
  profile,
  back,
}: {
  data: PrivacyRequestDetail;
  profile: PrivacyRequestProfile;
  back: ParentPage;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const day = useDay();
  const api = usePrivacyRequestsApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const accept = useAcceptRequest();
  const me = useMe();
  const canUpdate = useCan(UPDATE_PERMISSION);
  const [redeciding, setRedeciding] = useState(false);
  const [deferring, setDeferring] = useState(false);
  const [dismissing, setDismissing] = useState(false);
  // [확인되지 않아 닫기]의 폼을 펼쳤는지
  const [closingUnverified, setClosingUnverified] = useState(false);
  /** 묻고 나서 이어질 일: 결정 단계의 폼을 닫거나 [확인되지 않아 닫기]의 폼으로 바꾼다 */
  const leaveDecisionRef = useRef<() => void>(() => undefined);
  const decisionGuard = useCloseGuard(false, () => {
    leaveDecisionRef.current();
  });
  /** 결정 단계에 펼친 폼을 거두는 일을 한다. 입력한 내용이 있으면 먼저 묻는다 */
  const leaveDecision = (next: () => void) => {
    leaveDecisionRef.current = next;
    decisionGuard.close();
  };
  const navigate = useNavigate();
  // 폼을 열면 첫 칸으로, 닫으면 연 버튼으로 초점을 옮긴다: 누른 버튼이 사라져 초점이 문서 처음으로 떨어지지 않게 한다(KWCAG 6.1.2)
  const focusAfterRender = useFocusAfterRender();
  const decisionRef = useRef<HTMLElement>(null);
  const redecideRef = useRef<HTMLButtonElement>(null);
  const closeUnverifiedRef = useRef<HTMLButtonElement>(null);
  const focusFirstField = (section: RefObject<HTMLElement | null>) => {
    focusAfterRender(
      () => section.current?.querySelector<HTMLElement>('form :is(input, textarea)') ?? null,
    );
  };
  /**
   * 결정을 저장해 폼이 사라진 뒤: [결정 수정], 다시 정할 수 없으면 구역 제목. 그 사이 다른 곳으로 옮긴 초점은 건드리지 않는다.
   * 저장한 데이터는 이 함수를 부른 렌더보다 늦게 그려질 수 있다(TanStack Query의 알림은 `setTimeout(0)`이다). 그때까지는 폼의
   * 버튼에 초점이 남아 있으므로, 폼이 사라진 렌더까지 기다린다
   */
  const decidedFocusPending = useRef(false);
  const [, setDecidedFocusRequests] = useState(0);
  const focusDecided = () => {
    decidedFocusPending.current = true;
    setDecidedFocusRequests((count) => count + 1);
  };
  const decisionFormShown = data.outcome === null || redeciding;
  useLayoutEffect(() => {
    if (!decidedFocusPending.current || decisionFormShown) return;
    decidedFocusPending.current = false;
    const active = document.activeElement;
    if (active !== null && active !== document.body) return;
    const title = decisionRef.current?.querySelector('h2') ?? null;
    if (title !== null) title.tabIndex = -1;
    const target = redecideRef.current ?? title;
    if (target !== null) focusByCode(target);
  });
  const closed = data.state === 'CLOSED';
  // 보류에 이어진 요구는 최고관리자만 결정·연기·통지한다(서버도 409로 막는다)
  const locked = data.superAdminRequired && !me.superAdmin;
  const actionable = canUpdate && !locked && !closed;

  // 통지를 기록하거나 결정을 연기하면 누른 버튼이 사라진다. 결과가 보이는 구역의 제목으로 옮긴다
  const [, focusNotice] = useRemovedRowFocus('kasl-privacy-request-notice');
  const [, focusReceived] = useRemovedRowFocus('kasl-privacy-request-received');

  // 결과는 누른 자리에 보이게 구역마다 끝에 상태 줄을 둔다. 새 결과가 나오면 다른 구역의 앞 결과는 지운다
  const receivedStatus = useActionStatus();
  const decisionStatus = useActionStatus();
  const noticeStatus = useActionStatus();
  const saved = async (
    next: PrivacyRequestDetail,
    status: typeof receivedStatus,
    message: string,
  ) => {
    await accept(next);
    for (const each of [receivedStatus, decisionStatus, noticeStatus]) each.reset();
    status.finish(message);
  };

  /**
   * 입력 오류가 아닌 실패. 409면 최신 내용을 다시 불러온다. 서버가 최고관리자를 요구하면(`super-admin-required`)
   * 까닭(보류) 없이 최고관리자의 확인이 필요하다고만 알린다
   */
  const failed = async (error: unknown) => {
    if (isConflict(error)) {
      const fresh = await api.get(data.id).catch(() => null);
      if (fresh !== null) queryClient.setQueryData(apiKey(privacyRequestUrl(data.id)), fresh);
      if (hasProblemCode(error, ProblemCode.superAdminRequired)) {
        showFailure(t('kasl.privacyRequests.superAdminRequired'));
        return;
      }
    }
    showFailure(error, { reloaded: isConflict(error) });
  };

  // 결과가 "거둬들임"이고 확인 방법이 없으면 확인하기 전에 거둬들인 것이다(확인 단계를 건너뜀)
  const withdrawnBeforeCheck = data.outcome === 'WITHDRAWN' && data.identityCheck === null;
  // 확인되지 않아 닫은 요구는 확인 단계가 "확인되지 않음"으로 끝났다
  const unverified = data.outcome === 'UNVERIFIED';
  const done: Record<Step, boolean> = {
    received: true,
    identity:
      unverified ||
      withdrawnBeforeCheck ||
      (data.identityCheck !== null &&
        (data.relation === 'SELF' || data.representativeProof !== null)),
    decision: data.outcome !== null,
    notice: data.notifiedOn !== null,
  };
  const steps: Step[] = ['received', 'identity', 'decision', 'notice'];
  const current = steps.find((step) => !done[step]);
  const accessKind = data.kinds.includes('ACCESS');
  const none = t('kasl.privacyRequests.none');
  const withdrawnText = t('kasl.privacyRequests.withdrawnBeforeCheck');

  return (
    <>
      <PageHeader
        title={t('kasl.privacyRequests.detail.heading', {
          date: day(data.receivedOn),
          id: data.id,
        })}
        parent={back}
      />
      <PersonalDataNotice />
      <div className="mb-6 flex flex-col gap-3">
        <p className="flex flex-wrap items-center gap-2">
          <StateBadge state={data.state} />
          <span data-kasl-privacy-request-deadline="">
            {deadlineText(t, day, data, profile.today)}
          </span>
        </p>
        <ol
          aria-label={t('kasl.privacyRequests.steps')}
          className="flex list-decimal flex-col gap-1 pl-6"
        >
          {steps.map((step) => (
            <li key={step}>
              {t(`kasl.privacyRequests.step.${step}`)}
              {': '}
              {step === 'identity' && withdrawnBeforeCheck
                ? t('kasl.privacyRequests.withdrawnBeforeCheck')
                : step === 'identity' && unverified
                  ? t('kasl.privacyRequests.unverified.step')
                  : done[step]
                    ? t('kasl.privacyRequests.step.done')
                    : step === current
                      ? t('kasl.privacyRequests.step.current')
                      : t('kasl.privacyRequests.step.later')}
            </li>
          ))}
        </ol>
        {locked && !closed && (
          <Notice tone="warning">{t('kasl.privacyRequests.superAdminRequired')}</Notice>
        )}
        {data.onlineUnverified && (
          <Notice tone="info" title={t('kasl.privacyRequests.online.unverified')}>
            {t('kasl.privacyRequests.online.body')}
          </Notice>
        )}
        {me.superAdmin && data.holdId !== null && (
          <Notice
            tone="info"
            title={t('kasl.privacyRequests.hold.title', { id: data.holdId })}
            actions={
              <TextLink to={retentionHoldPath(data.holdId)}>
                {t('kasl.privacyRequests.hold.link')}
              </TextLink>
            }
          >
            {t('kasl.privacyRequests.hold.body')}
          </Notice>
        )}
      </div>

      <Section id="kasl-privacy-request-received" title={t('kasl.privacyRequests.step.received')}>
        <dl className="flex flex-col gap-2">
          <Row label={t('kasl.privacyRequests.field.receivedOn')}>{day(data.receivedOn)}</Row>
          <Row label={t('kasl.privacyRequests.field.channel')}>
            {t(`kasl.privacyRequests.channel.${data.channel}`)}
          </Row>
          <Row label={t('kasl.privacyRequests.field.kinds')}>{kindsText(t, data.kinds)}</Row>
          <Row label={t('kasl.privacyRequests.field.relation')}>
            {t(`kasl.privacyRequests.relation.${data.relation}`)}
          </Row>
          <Row label={t('kasl.privacyRequests.field.requestDetail')}>
            {data.requestDetail ?? none}
          </Row>
          <Row label={t('kasl.privacyRequests.field.subjectRefs')}>
            <DataSubjectNames
              context="privacy-requests"
              refs={subjectRefsOf(data)}
              empty={none}
              privacyRequest={data.id}
            />
            {/* 홈페이지로 받은 요구는 대상이 비어 온다. 고르는 곳(접수 내용 수정의 대상 찾기)으로 바로 잇는다 */}
            {subjectRefsOf(data).length === 0 && canUpdate && !closed && (
              <span className="mt-1 flex flex-wrap items-center gap-2" data-kasl-subject-find="">
                <span className="text-text-muted">
                  {t('kasl.privacyRequests.subjectRefs.find.help')}
                </span>
                <LinkButton size="sm" to={`${privacyRequestPath(data.id)}/edit`}>
                  {t('kasl.privacyRequests.subjectRefs.find')}
                </LinkButton>
              </span>
            )}
          </Row>
          {data.withdrawnContent && (
            <Row label={t('kasl.privacyRequests.field.withdrawnContent')}>
              {t('kasl.privacyRequests.withdrawn.yes')}
            </Row>
          )}
          <Row label={t('kasl.privacyRequests.field.requesterName')}>
            {data.requesterName ?? (closed ? t('kasl.privacyRequests.contact.erased') : none)}
          </Row>
          <Row label={t('kasl.privacyRequests.field.requesterContact')}>
            {data.requesterContact ?? (closed ? t('kasl.privacyRequests.contact.erased') : none)}
          </Row>
          <Row label={t('kasl.privacyRequests.field.createdBy')}>
            {`${data.createdByName} (${formatDateTime(data.createdAt, locale)})`}
          </Row>
          {data.updatedAt !== null && (
            <Row label={t('kasl.privacyRequests.field.updatedBy')}>
              {`${data.updatedByName ?? none} (${formatDateTime(data.updatedAt, locale)})`}
            </Row>
          )}
        </dl>
        {data.deferredReason !== null && (
          <div data-kasl-privacy-request-deferral="">
            <h3 className="mb-2 text-lg font-bold">{t('kasl.privacyRequests.defer.title')}</h3>
            <dl className="flex flex-col gap-2">
              <Row label={t('kasl.privacyRequests.field.deferredReason')}>
                {data.deferredReason}
              </Row>
              <Row label={t('kasl.privacyRequests.field.deferredNotifiedOn')}>
                {data.deferredNotifiedOn === null ? none : day(data.deferredNotifiedOn)}
              </Row>
            </dl>
          </div>
        )}
        {canUpdate && !closed && (
          <div className="flex flex-wrap gap-2">
            <LinkButton to={`${privacyRequestPath(data.id)}/edit`}>
              {t('kasl.privacyRequests.edit.action')}
            </LinkButton>
            {actionable && accessKind && data.deferredReason === null && (
              <Button
                onClick={() => {
                  setDeferring(true);
                }}
              >
                {t('kasl.privacyRequests.defer.action')}
              </Button>
            )}
            {actionable && data.dismissible && (
              <Button
                onClick={() => {
                  setDismissing(true);
                }}
              >
                {t('kasl.privacyRequests.dismiss.action')}
              </Button>
            )}
          </div>
        )}
        <ActionStatus state={receivedStatus.state} />
      </Section>

      {accessKind && <ProvisionsSection data={data} />}

      <Section
        ref={decisionRef}
        id="kasl-privacy-request-decision"
        title={t('kasl.privacyRequests.decision.title')}
      >
        {data.outcome !== null && !redeciding ? (
          <>
            <dl className="flex flex-col gap-2">
              {(!unverified || data.identityCheck !== null) && (
                <Row label={t('kasl.privacyRequests.field.identityCheck')}>
                  {data.identityCheck ?? (withdrawnBeforeCheck ? withdrawnText : none)}
                </Row>
              )}
              {data.relation !== 'SELF' && !unverified && (
                <Row label={t('kasl.privacyRequests.field.representativeProof')}>
                  {/* 위임받은 대리인의 서류는 위임장으로 정해져 있어 확인하기 전에도 값이 있다 */}
                  {data.relation === 'DELEGATE' && withdrawnBeforeCheck
                    ? withdrawnText
                    : (proofText(t, data.representativeProof, data.representativeProofNote) ??
                      (data.outcome === 'WITHDRAWN' ? withdrawnText : none))}
                </Row>
              )}
              <Row label={t('kasl.privacyRequests.field.outcome')}>
                {t(`kasl.privacyRequests.outcome.${data.outcome}`)}
              </Row>
              {data.refusalBasis !== null && (
                <Row label={t('kasl.privacyRequests.field.refusalBasis')}>
                  {refusalBasisText(t, data.refusalBasis)}
                </Row>
              )}
              {data.refusalNote !== null && (
                <Row label={t('kasl.privacyRequests.field.refusalNote')}>{data.refusalNote}</Row>
              )}
              {data.objectionMethod !== null && (
                <Row label={t('kasl.privacyRequests.field.objectionMethod')}>
                  {data.objectionMethod}
                </Row>
              )}
              <UnverifiedRows data={data} Row={Row} />
              {data.actionNote !== null && (
                <Row
                  label={t(
                    data.outcome === 'WITHDRAWN'
                      ? 'kasl.privacyRequests.field.withdrawalNote'
                      : unverified
                        ? 'kasl.privacyRequests.unverified.field.closingNote'
                        : 'kasl.privacyRequests.field.actionNote',
                  )}
                >
                  {data.actionNote}
                </Row>
              )}
              <WithdrawnDecisionRows data={data} />
            </dl>
            {/* 탈퇴 회원 글의 처리는 지운 글을 되돌릴 수 없어 다시 정하지 않는다 */}
            {actionable && data.withdrawnChoice === null && (
              <div>
                <Button
                  ref={redecideRef}
                  onClick={() => {
                    decisionGuard.reset();
                    setRedeciding(true);
                    focusFirstField(decisionRef);
                  }}
                >
                  {t('kasl.privacyRequests.decision.again')}
                </Button>
              </div>
            )}
          </>
        ) : actionable && closingUnverified ? (
          <UnverifiedCloseForm
            data={data}
            profile={profile}
            canDefer={accessKind && data.deferredReason === null}
            onDefer={() => {
              setDeferring(true);
            }}
            onSaved={async (next) => {
              decisionGuard.reset();
              setClosingUnverified(false);
              await saved(next, decisionStatus, t('kasl.privacyRequests.unverified.done'));
              focusDecided();
            }}
            onFailed={failed}
            onEdit={decisionGuard.edited}
            onCancel={() => {
              leaveDecision(() => {
                setClosingUnverified(false);
                focusAfterRender(closeUnverifiedRef);
              });
            }}
          />
        ) : actionable && data.withdrawnContent ? (
          <WithdrawnDecisionForm
            data={data}
            profile={profile}
            onSaved={async (next) => {
              decisionGuard.reset();
              setRedeciding(false);
              await saved(next, decisionStatus, t('kasl.privacyRequests.decision.done'));
              focusDecided();
            }}
            onFailed={failed}
            onEdit={decisionGuard.edited}
            {...(redeciding
              ? {
                  onCancel: () => {
                    leaveDecision(() => {
                      setRedeciding(false);
                      focusAfterRender(redecideRef);
                    });
                  },
                }
              : {})}
          />
        ) : actionable ? (
          <DecisionForm
            data={data}
            profile={profile}
            onSaved={async (next) => {
              decisionGuard.reset();
              setRedeciding(false);
              await saved(next, decisionStatus, t('kasl.privacyRequests.decision.done'));
              focusDecided();
            }}
            onFailed={failed}
            onEdit={decisionGuard.edited}
            {...(redeciding
              ? {
                  onCancel: () => {
                    leaveDecision(() => {
                      setRedeciding(false);
                      focusAfterRender(redecideRef);
                    });
                  },
                }
              : {})}
          />
        ) : (
          <p>{t('kasl.privacyRequests.decision.pending')}</p>
        )}
        {actionable && !closingUnverified && !redeciding && (
          <UnverifiedCloseOffer
            data={data}
            buttonRef={closeUnverifiedRef}
            onStart={() => {
              leaveDecision(() => {
                setClosingUnverified(true);
                focusFirstField(decisionRef);
              });
            }}
          />
        )}
        <ActionStatus state={decisionStatus.state} />
        <CloseGuardConfirm guard={decisionGuard} />
      </Section>

      <Section id="kasl-privacy-request-notice" title={t('kasl.privacyRequests.notice.title')}>
        {data.notifiedOn !== null ? (
          <dl className="flex flex-col gap-2">
            <Row label={t('kasl.privacyRequests.field.notifiedOn')}>{day(data.notifiedOn)}</Row>
            <Row label={t('kasl.privacyRequests.field.noticeMethod')}>
              {data.noticeMethod ?? none}
            </Row>
            {data.closedAt !== null && (
              <Row label={t('kasl.privacyRequests.field.closedAt')}>
                {formatDateTime(data.closedAt, locale)}
              </Row>
            )}
          </dl>
        ) : (
          <>
            <p className="text-text-muted" data-kasl-privacy-request-contact="">
              {t('kasl.privacyRequests.contact.erase')}
            </p>
            {data.outcome === null ? (
              <p>{t('kasl.privacyRequests.notice.afterDecision')}</p>
            ) : actionable ? (
              <NoticeForm
                data={data}
                profile={profile}
                onSaved={async (next) => {
                  await saved(next, noticeStatus, t('kasl.privacyRequests.notice.done'));
                  focusNotice();
                }}
                onFailed={failed}
              />
            ) : (
              <p>{t('kasl.privacyRequests.notice.pending')}</p>
            )}
          </>
        )}
        <ActionStatus state={noticeStatus.state} />
      </Section>

      {dismissing && (
        <DismissDialog
          data={data}
          onClose={() => {
            setDismissing(false);
          }}
          onDismissed={async () => {
            setDismissing(false);
            queryClient.removeQueries({ queryKey: apiKey(privacyRequestUrl(data.id)) });
            await Promise.all([
              queryClient.invalidateQueries({ queryKey: [PRIVACY_REQUESTS_URL] }),
              queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
            ]);
            notify(t('kasl.privacyRequests.dismiss.done'), { keepOnNavigate: true });
            await navigate(PRIVACY_REQUESTS_PATH);
          }}
          onFailed={async (error) => {
            // 409면 요구의 상태가 바뀌었다. 그 밖의 실패는 대화상자 안에 보여 다시 누를 수 있게 한다
            if (isConflict(error)) setDismissing(false);
            await failed(error);
          }}
        />
      )}
      {deferring && (
        <DeferDialog
          data={data}
          profile={profile}
          onClose={() => {
            setDeferring(false);
          }}
          onSaved={async (next) => {
            setDeferring(false);
            await saved(next, receivedStatus, t('kasl.privacyRequests.defer.done'));
            focusReceived();
          }}
          onFailed={async (error) => {
            if (isConflict(error)) setDeferring(false);
            await failed(error);
          }}
        />
      )}
    </>
  );
}

interface DecisionValues {
  identityCheck: string;
  representativeProof: RepresentativeProof | '';
  representativeProofNote: string;
  outcome: PrivacyRequestOutcome | '';
  refusalBasis: PrivacyRefusalBasis | '';
  refusalNote: string;
  objectionMethod: string;
  actionNote: string;
  /** 원본 명단 확인: 대장 행 번호 → 포함됨(`IN`)·포함되지 않음(`OUT`) */
  unlistedChecks: Readonly<Record<number, 'IN' | 'OUT'>>;
  /** 계속 제공의 원본 확인: 제공받는 자 목록 항목 번호 → 포함됨·포함되지 않음 */
  recipientChecks: Readonly<Record<number, 'IN' | 'OUT'>>;
}

type DecisionErrors = Partial<Record<keyof DecisionValues, string>>;

const DECISION_ORDER = [
  'identityCheck',
  'representativeProof',
  'representativeProofNote',
  'outcome',
  'refusalBasis',
  'refusalNote',
  'objectionMethod',
  'unlistedChecks',
  'recipientChecks',
  'actionNote',
] as const satisfies readonly (keyof DecisionValues)[];

const refuses = (outcome: PrivacyRequestOutcome | '') =>
  outcome === 'PARTIAL' || outcome === 'REFUSED';

/** 본인 확인과 결정: 본인 확인 방법, 결과, 거절·일부 제한이면 근거와 이의제기 방법 */
function DecisionForm({
  data,
  profile,
  onSaved,
  onFailed,
  onEdit,
  onCancel,
}: {
  data: PrivacyRequestDetail;
  profile: PrivacyRequestProfile;
  onSaved: (next: PrivacyRequestDetail) => Promise<unknown>;
  onFailed: (error: unknown) => Promise<unknown>;
  /** 칸에 입력했다. 닫거나 다른 폼으로 바꾸기 전에 묻는 일은 화면이 맡는다 */
  onEdit: () => void;
  onCancel?: () => void;
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const api = usePrivacyRequestsApi();
  const [values, setValues] = useState<DecisionValues>({
    identityCheck: data.identityCheck ?? '',
    representativeProof: data.representativeProof ?? '',
    representativeProofNote: data.representativeProofNote ?? '',
    outcome: data.outcome ?? '',
    refusalBasis: data.refusalBasis ?? '',
    refusalNote: data.refusalNote ?? '',
    objectionMethod: data.objectionMethod ?? '',
    actionNote: data.actionNote ?? '',
    unlistedChecks: Object.fromEntries(
      data.unlistedChecks.map((check) => [check.provisionId, check.included ? 'IN' : 'OUT']),
    ),
    recipientChecks: Object.fromEntries(
      data.recipientChecks.map((check) => [check.recipientId, check.included ? 'IN' : 'OUT']),
    ),
  });
  const focusAfterRender = useFocusAfterRender();
  const guard = useFormGuard();
  const [busy, setBusy] = useState(false);
  const identityCheckRef = useRef<HTMLTextAreaElement>(null);
  const proofRef = useRef<HTMLInputElement>(null);
  const proofNoteRef = useRef<HTMLInputElement>(null);
  const outcomeRef = useRef<HTMLInputElement>(null);
  const refusalBasisRef = useRef<HTMLInputElement>(null);
  const refusalNoteRef = useRef<HTMLTextAreaElement>(null);
  const objectionMethodRef = useRef<HTMLTextAreaElement>(null);
  const actionNoteRef = useRef<HTMLTextAreaElement>(null);
  const unlistedRef = useRef<HTMLDivElement>(null);
  const recipientChecksRef = useRef<HTMLDivElement>(null);
  const refs = {
    unlistedChecks: unlistedRef,
    recipientChecks: recipientChecksRef,
    identityCheck: identityCheckRef,
    representativeProof: proofRef,
    representativeProofNote: proofNoteRef,
    outcome: outcomeRef,
    refusalBasis: refusalBasisRef,
    refusalNote: refusalNoteRef,
    objectionMethod: objectionMethodRef,
    actionNote: actionNoteRef,
  };
  const set =
    (name: Exclude<keyof DecisionValues, 'unlistedChecks' | 'recipientChecks'>) =>
    (value: string) => {
      setValues((current) => ({ ...current, [name]: value }));
    };
  const accessKind = data.kinds.includes('ACCESS');
  // 원본 명단 확인: 열람 요구를 거절·거둬들임이 아닌 결과로 정하면 "보임"인 기록 밖 행마다 꼭 받는다
  const provisions = useQuery({
    queryKey: apiKey(privacyRequestProvisionsUrl(data.id)),
    queryFn: ({ signal }) => api.provisions(data.id, signal),
    enabled: accessKind,
    ...REAUTH_QUERY,
  });
  const unlisted = provisions.data?.unlisted ?? [];
  const checking =
    accessKind &&
    unlisted.length > 0 &&
    UNLISTED_CHECK_OUTCOMES.some((outcome) => outcome === values.outcome);
  const [missingChecks, setMissingChecks] = useState<ReadonlySet<number>>(new Set());
  // 계속 제공의 원본 확인: 사이트 밖에서 동의를 받았거나 대상이 기록 밖의 사람인 "보임" 항목마다 꼭 받는다
  const outside = provisions.data?.outsideContinuous ?? [];
  const checkingRecipients =
    accessKind &&
    outside.length > 0 &&
    UNLISTED_CHECK_OUTCOMES.some((outcome) => outcome === values.outcome);
  const [missingRecipients, setMissingRecipients] = useState<ReadonlySet<number>>(new Set());
  // 보일 근거: 이 요구의 종류에 쓸 수 있는 것. 공공기관만 쓰는 호는 빼고, 번호가 건너뛰는 이유를 도움말에 보인다
  const bases = refusalBasesFor(profile, data.kinds);
  const refusalBasisHelp = [
    t('kasl.privacyRequests.field.refusalBasis.help'),
    ...notListedBasesFor(profile, data.kinds).map((basis) =>
      t(`kasl.privacyRequests.field.refusalBasis.help.notListed.${basis}`),
    ),
  ].join(' ');
  const refusing = refuses(values.outcome);
  // "거둬들임"이면 본인 확인 방법과 받은 서류는 선택이고(확인하기 전에 거둬들일 수 있다, 「표준 개인정보 보호지침」 제34조)
  // 거둬들인 경로와 사유가 꼭 있다(다른 사람이 본인인 척 거둬들였는지 볼 수 있게). 서버도 같은 규칙이다
  const withdrawing = values.outcome === 'WITHDRAWN';
  const identityCheckHelp = useIdentityCheckHelp(withdrawing ? 'withdrawn' : 'decide');
  // 결과에 따라 필수인 칸이 달라지므로, 결과를 바꾸면 앞 결과에 맞춘 오류도 지운다
  const byOutcome = (value: string) => `${values.outcome} ${value}`;
  const [errors, setErrors] = useFieldErrors<DecisionErrors>({
    identityCheck: byOutcome(values.identityCheck),
    representativeProof: byOutcome(values.representativeProof),
    representativeProofNote: byOutcome(
      `${values.representativeProof} ${values.representativeProofNote}`,
    ),
    outcome: values.outcome,
    refusalBasis: byOutcome(values.refusalBasis),
    refusalNote: byOutcome(`${values.refusalBasis} ${values.refusalNote}`),
    objectionMethod: byOutcome(values.objectionMethod),
    actionNote: byOutcome(values.actionNote),
    // 확인할 행이 여럿이면 모두 답해야 지운다
    unlistedChecks: unlisted.every((item) => values.unlistedChecks[item.provisionId] !== undefined),
    recipientChecks: outside.every(
      (item) => values.recipientChecks[item.recipientId] !== undefined,
    ),
  });
  const show = (found: DecisionErrors) => {
    setErrors(found);
    const first = DECISION_ORDER.find((name) => found[name] !== undefined);
    const element = first === undefined ? null : refs[first].current;
    // 원본 명단 확인은 영역 안의 첫 오류 라디오로 간다(오류 표시가 그려진 뒤에 찾는다)
    if (first === 'unlistedChecks' || first === 'recipientChecks') {
      focusAfterRender(() => scopeErrorTarget(element));
      return;
    }
    if (element !== null) focusByCode(element);
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: DecisionErrors = {};
    if (!withdrawing && values.identityCheck.trim() === '') {
      found.identityCheck = t('kasl.privacyRequests.error.identityCheck');
    }
    Object.assign(
      found,
      proofErrors(
        t,
        data.relation,
        values.representativeProof,
        values.representativeProofNote,
        !withdrawing,
      ),
    );
    if (withdrawing && values.actionNote.trim() === '') {
      found.actionNote = t('kasl.privacyRequests.error.withdrawalNote');
    }
    if (values.outcome === '') found.outcome = t('kasl.privacyRequests.error.outcome');
    const unanswered = checking
      ? unlisted.filter((item) => values.unlistedChecks[item.provisionId] === undefined)
      : [];
    setMissingChecks(new Set(unanswered.map((item) => item.provisionId)));
    if (unanswered.length > 0) found.unlistedChecks = t('kasl.privacyRequests.unlisted.required');
    const unansweredRecipients = checkingRecipients
      ? outside.filter((item) => values.recipientChecks[item.recipientId] === undefined)
      : [];
    setMissingRecipients(new Set(unansweredRecipients.map((item) => item.recipientId)));
    if (unansweredRecipients.length > 0) {
      found.recipientChecks = t('kasl.privacyRequests.outsideContinuous.required');
    }
    if (refusing) {
      if (values.refusalBasis === '') {
        found.refusalBasis = t('kasl.privacyRequests.error.refusalBasis');
      }
      if (values.refusalBasis === 'OTHER_LAW' && values.refusalNote.trim() === '') {
        found.refusalNote = t('kasl.privacyRequests.error.refusalNote');
      }
      if (values.objectionMethod.trim() === '') {
        found.objectionMethod = t('kasl.privacyRequests.error.objectionMethod');
      }
    }
    if (Object.keys(found).length > 0 || values.outcome === '') {
      show(found);
      return;
    }
    setErrors({});
    const optional = (value: string) => (value.trim() === '' ? null : value.trim());
    setBusy(true);
    api
      .decide(data.id, {
        identityCheck: optional(values.identityCheck),
        ...proofPayload(data.relation, values.representativeProof, values.representativeProofNote),
        outcome: values.outcome,
        refusalBasis: refusing && values.refusalBasis !== '' ? values.refusalBasis : null,
        refusalNote: refusing ? optional(values.refusalNote) : null,
        objectionMethod: refusing ? optional(values.objectionMethod) : null,
        actionNote: optional(values.actionNote),
        ...(checking
          ? {
              unlistedChecks: unlisted.map((item) => ({
                provisionId: item.provisionId,
                included: values.unlistedChecks[item.provisionId] === 'IN',
              })),
            }
          : {}),
        ...(checkingRecipients
          ? {
              recipientChecks: outside.map((item) => ({
                recipientId: item.recipientId,
                included: values.recipientChecks[item.recipientId] === 'IN',
              })),
            }
          : {}),
        version: data.version,
      })
      .then(
        (saved) => {
          guard.saved();
          return onSaved(saved);
        },
        async (error: unknown) => {
          const fields = fieldErrorsFromApi<Required<DecisionValues>>(error);
          const known: DecisionErrors = {};
          for (const name of DECISION_ORDER) {
            const message = fields?.[name];
            if (message !== undefined) known[name] = message;
          }
          if (Object.keys(known).length > 0) {
            show(known);
            return;
          }
          await onFailed(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <AdminForm guardLeave={guard} onEdit={onEdit} onSubmit={submit}>
      <TextAreaField
        label={t('kasl.privacyRequests.field.identityCheck')}
        {...identityCheckHelp}
        required={!withdrawing}
        rows={2}
        maxLength={500}
        autoComplete="off"
        value={values.identityCheck}
        error={errors.identityCheck}
        inputRef={identityCheckRef}
        onChange={set('identityCheck')}
      />
      <RepresentativeProofFields
        relation={data.relation}
        proof={values.representativeProof}
        note={values.representativeProofNote}
        required={!withdrawing}
        context={withdrawing ? 'withdrawn' : undefined}
        errors={errors}
        proofRef={proofRef}
        noteRef={proofNoteRef}
        onProofChange={set('representativeProof')}
        onNoteChange={set('representativeProofNote')}
      />
      <RadioGroupField
        label={t('kasl.privacyRequests.field.outcome')}
        help={t('kasl.privacyRequests.field.outcome.help')}
        moreHelp={t('kasl.privacyRequests.field.outcome.help.more')}
        required
        name="kasl-privacy-request-outcome"
        value={values.outcome}
        error={errors.outcome}
        inputRef={outcomeRef}
        onChange={set('outcome')}
        options={PRIVACY_REQUEST_OUTCOMES.map((value) => {
          const blocked = outcomeBlocked(value, data);
          return {
            value,
            label: t(`kasl.privacyRequests.outcome.${value}`),
            ...(blocked
              ? {
                  disabled: true,
                  help: t(
                    value === 'PARTIAL'
                      ? 'kasl.privacyRequests.outcome.PARTIAL.blocked'
                      : 'kasl.privacyRequests.outcome.NO_DATA.blocked',
                  ),
                }
              : {}),
          };
        })}
      />
      {values.outcome === 'NO_DATA' && (
        <Notice tone="warning">{t('kasl.privacyRequests.outcome.NO_DATA.check')}</Notice>
      )}
      {refusing && (
        <fieldset className="border-line rounded-card flex flex-col gap-4 border p-4">
          <legend className="px-1 font-bold">{t('kasl.privacyRequests.refusal.legend')}</legend>
          <RadioGroupField
            label={t('kasl.privacyRequests.field.refusalBasis')}
            help={refusalBasisHelp}
            moreHelp={t('kasl.privacyRequests.field.refusalBasis.help.more')}
            basis={lawBasis(
              'pipaDecree',
              t('kasl.privacyRequests.field.refusalBasis.help.basis.article'),
              t('kasl.privacyRequests.field.refusalBasis.help.basis.summary'),
            )}
            required
            name="kasl-privacy-request-basis"
            value={values.refusalBasis}
            error={errors.refusalBasis}
            inputRef={refusalBasisRef}
            onChange={set('refusalBasis')}
            options={bases.map((basis) => ({
              value: basis.basis,
              label: t(`kasl.privacyRequests.basis.${basis.basis}`),
            }))}
          />
          <TextAreaField
            label={t('kasl.privacyRequests.field.refusalNote')}
            help={t('kasl.privacyRequests.field.refusalNote.help')}
            required={values.refusalBasis === 'OTHER_LAW'}
            rows={2}
            maxLength={500}
            autoComplete="off"
            value={values.refusalNote}
            error={errors.refusalNote}
            inputRef={refusalNoteRef}
            onChange={set('refusalNote')}
          />
          <TextAreaField
            label={t('kasl.privacyRequests.field.objectionMethod')}
            help={t('kasl.privacyRequests.field.objectionMethod.help')}
            basis={lawBasis(
              'pipa',
              t('kasl.privacyRequests.field.objectionMethod.help.basis.article'),
              t('kasl.privacyRequests.field.objectionMethod.help.basis.summary'),
            )}
            required
            rows={2}
            maxLength={500}
            autoComplete="off"
            value={values.objectionMethod}
            error={errors.objectionMethod}
            inputRef={objectionMethodRef}
            onChange={set('objectionMethod')}
          />
        </fieldset>
      )}
      {checking && (
        <UnlistedChecks
          items={unlisted}
          values={values.unlistedChecks}
          missing={missingChecks}
          error={errors.unlistedChecks}
          containerRef={unlistedRef}
          onChange={(provisionId, answer) => {
            setValues((current) => ({
              ...current,
              unlistedChecks: { ...current.unlistedChecks, [provisionId]: answer },
            }));
            setMissingChecks((current) => {
              const next = new Set(current);
              next.delete(provisionId);
              return next;
            });
          }}
        />
      )}
      {checkingRecipients && (
        <RecipientChecks
          items={outside}
          values={values.recipientChecks}
          missing={missingRecipients}
          error={errors.recipientChecks}
          containerRef={recipientChecksRef}
          onChange={(recipientId, answer) => {
            setValues((current) => ({
              ...current,
              recipientChecks: { ...current.recipientChecks, [recipientId]: answer },
            }));
            setMissingRecipients((current) => {
              const next = new Set(current);
              next.delete(recipientId);
              return next;
            });
          }}
        />
      )}
      <ActionNoteField
        withdrawing={withdrawing}
        replacing={data.actionNote !== null}
        value={values.actionNote}
        error={errors.actionNote}
        inputRef={actionNoteRef}
        onChange={set('actionNote')}
      />
      <div className="flex flex-wrap gap-2">
        <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
          {t('kasl.privacyRequests.decision.submit')}
        </Button>
        {onCancel !== undefined && (
          <Button
            aria-disabled={busy ? true : undefined}
            onClick={() => {
              if (!busy) onCancel();
            }}
          >
            {t('kasl.privacyRequests.cancel')}
          </Button>
        )}
      </div>
      <p role="status">{busy ? t('kasl.content.working') : ''}</p>
    </AdminForm>
  );
}

/** 결과 통지: 알린 날과 방법. 적으면 종결하므로(민간 운영 주체은 연락처 원문도 지운다) 확인 대화상자를 거친다 */
function NoticeForm({
  data,
  profile,
  onSaved,
  onFailed,
}: {
  data: PrivacyRequestDetail;
  profile: PrivacyRequestProfile;
  onSaved: (next: PrivacyRequestDetail) => Promise<unknown>;
  onFailed: (error: unknown) => Promise<unknown>;
}) {
  const t = useKaslAdminT();
  const api = usePrivacyRequestsApi();
  // 알리고 바로 적는 일이 많아 오늘을 채워 둔다. 다른 날에 알렸으면 고친다
  const [notifiedOn, setNotifiedOn] = useState(profile.today);
  const [method, setMethod] = useState('');
  const [errors, setErrors] = useFieldErrors<{ notifiedOn?: string; noticeMethod?: string }>({
    notifiedOn,
    noticeMethod: method,
  });
  const [confirming, setConfirming] = useState(false);
  const focusAfterRender = useFocusAfterRender();
  const guard = useFormGuard();
  const [busy, setBusy] = useState(false);
  const dateRef = useRef<HTMLInputElement>(null);
  const methodRef = useRef<HTMLInputElement>(null);

  const show = (found: { notifiedOn?: string; noticeMethod?: string }) => {
    setErrors(found);
    const target = found.notifiedOn !== undefined ? dateRef.current : methodRef.current;
    // 서버의 오류는 확인 대화상자를 닫으면서 보인다: 대화상자가 초점을 연 버튼으로 되돌린 뒤에 옮긴다
    if (target !== null) focusAfterRender(() => target);
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: { notifiedOn?: string; noticeMethod?: string } = {};
    if (notifiedOn === '' || notifiedOn < data.receivedOn || notifiedOn > profile.today) {
      found.notifiedOn = t('kasl.privacyRequests.error.notifiedOn');
    }
    if (method.trim() === '') found.noticeMethod = t('kasl.privacyRequests.error.noticeMethod');
    if (Object.keys(found).length > 0) {
      show(found);
      return;
    }
    setErrors({});
    setConfirming(true);
  };

  const send = () => {
    if (busy) return;
    setBusy(true);
    api
      .notice(data.id, { notifiedOn, method: method.trim(), version: data.version })
      .then(
        async (next) => {
          guard.saved();
          setConfirming(false);
          await onSaved(next);
        },
        async (error: unknown) => {
          setConfirming(false);
          const fields = fieldErrorsFromApi<{ notifiedOn: string; noticeMethod: string }>(error);
          if (fields !== undefined && (fields.notifiedOn ?? fields.noticeMethod) !== undefined) {
            show({
              ...(fields.notifiedOn === undefined ? {} : { notifiedOn: fields.notifiedOn }),
              ...(fields.noticeMethod === undefined ? {} : { noticeMethod: fields.noticeMethod }),
            });
            return;
          }
          await onFailed(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <>
      <AdminForm guardLeave={guard} onSubmit={submit}>
        <TextField
          label={t('kasl.privacyRequests.field.notifiedOn')}
          width="sm"
          help={t('kasl.privacyRequests.field.notifiedOn.help')}
          required
          type="date"
          autoComplete="off"
          min={data.receivedOn}
          max={profile.today}
          value={notifiedOn}
          error={errors.notifiedOn}
          inputRef={dateRef}
          onChange={setNotifiedOn}
        />
        <TextField
          label={t('kasl.privacyRequests.field.noticeMethod')}
          help={t('kasl.privacyRequests.field.noticeMethod.help')}
          required
          maxLength={200}
          autoComplete="off"
          value={method}
          error={errors.noticeMethod}
          inputRef={methodRef}
          onChange={setMethod}
        />
        <div>
          <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
            {t('kasl.privacyRequests.notice.submit')}
          </Button>
        </div>
      </AdminForm>
      <ConfirmDialog
        open={confirming}
        title={t('kasl.privacyRequests.notice.confirm.title')}
        description={t('kasl.privacyRequests.notice.confirm.erase')}
        confirmLabel={t('kasl.privacyRequests.notice.confirm.action')}
        danger
        busy={busy}
        onConfirm={send}
        onCancel={() => {
          if (!busy) setConfirming(false);
        }}
      />
    </>
  );
}

/** 열람 연기와 연기 통지 (제35조 ③ 후단, 시행령 제42조 ②): 사유, 알린 날, 이의제기 방법 */
function DeferDialog({
  data,
  profile,
  onClose,
  onSaved,
  onFailed,
}: {
  data: PrivacyRequestDetail;
  profile: PrivacyRequestProfile;
  onClose: () => void;
  onSaved: (next: PrivacyRequestDetail) => Promise<unknown>;
  onFailed: (error: unknown) => Promise<unknown>;
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const api = usePrivacyRequestsApi();
  const [reason, setReason] = useState('');
  // 알리고 바로 적는 일이 많아 오늘을 채워 둔다. 다른 날에 알렸으면 고친다
  const [notifiedOn, setNotifiedOn] = useState(profile.today);
  const [objection, setObjection] = useState(data.objectionMethod ?? '');
  const [errors, setErrors] = useFieldErrors<{
    deferredReason?: string;
    deferredNotifiedOn?: string;
    objectionMethod?: string;
  }>({
    deferredReason: reason,
    deferredNotifiedOn: notifiedOn,
    objectionMethod: objection,
  });
  const [busy, setBusy] = useState(false);
  const guard = useCloseGuard(busy, onClose);
  const reasonRef = useRef<HTMLTextAreaElement>(null);
  const dateRef = useRef<HTMLInputElement>(null);
  const objectionRef = useRef<HTMLTextAreaElement>(null);

  const show = (found: typeof errors) => {
    setErrors(found);
    const target: RefObject<HTMLElement | null> =
      found.deferredReason !== undefined
        ? reasonRef
        : found.deferredNotifiedOn !== undefined
          ? dateRef
          : objectionRef;
    if (target.current !== null) focusByCode(target.current);
  };

  const submit = (event?: SyntheticEvent) => {
    event?.preventDefault();
    if (busy) return;
    const found: typeof errors = {};
    if (reason.trim() === '') found.deferredReason = t('kasl.privacyRequests.error.deferredReason');
    if (notifiedOn === '' || notifiedOn < data.receivedOn || notifiedOn > profile.today) {
      found.deferredNotifiedOn = t('kasl.privacyRequests.error.deferredNotifiedOn');
    }
    if (objection.trim() === '') {
      found.objectionMethod = t('kasl.privacyRequests.error.objectionMethod');
    }
    if (Object.keys(found).length > 0) {
      show(found);
      return;
    }
    setErrors({});
    setBusy(true);
    api
      .defer(data.id, {
        reason: reason.trim(),
        notifiedOn,
        objectionMethod: objection.trim(),
        version: data.version,
      })
      .then(onSaved, async (error: unknown) => {
        const fields = fieldErrorsFromApi<Required<typeof errors>>(error);
        const known = {
          ...(fields?.deferredReason === undefined
            ? {}
            : { deferredReason: fields.deferredReason }),
          ...(fields?.deferredNotifiedOn === undefined
            ? {}
            : { deferredNotifiedOn: fields.deferredNotifiedOn }),
          ...(fields?.objectionMethod === undefined
            ? {}
            : { objectionMethod: fields.objectionMethod }),
        };
        if (Object.keys(known).length > 0) {
          show(known);
          return;
        }
        await onFailed(error);
      })
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <AdminDialog
      open
      title={t('kasl.privacyRequests.defer.action')}
      description={
        <HelpParagraph
          subject={t('kasl.privacyRequests.defer.action')}
          basis={lawBasis(
            'pipa',
            t('kasl.privacyRequests.defer.description.basis.article'),
            t('kasl.privacyRequests.defer.description.basis.summary'),
          )}
        >
          {t('kasl.privacyRequests.defer.description')}
        </HelpParagraph>
      }
      initialFocus={reasonRef}
      onClose={guard.close}
      closeGuard={guard}
      footer={
        <>
          <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button
            variant="primary"
            aria-disabled={busy ? true : undefined}
            onClick={() => {
              submit();
            }}
          >
            {t('kasl.privacyRequests.defer.submit')}
          </Button>
        </>
      }
    >
      <AdminForm onSubmit={submit}>
        <TextAreaField
          label={t('kasl.privacyRequests.field.deferredReason')}
          help={t('kasl.privacyRequests.field.deferredReason.help')}
          basis={lawBasis(
            'pipa',
            t('kasl.privacyRequests.field.deferredReason.help.basis.article'),
            t('kasl.privacyRequests.field.deferredReason.help.basis.summary'),
          )}
          required
          rows={3}
          maxLength={500}
          autoComplete="off"
          value={reason}
          error={errors.deferredReason}
          inputRef={reasonRef}
          onChange={setReason}
        />
        <TextField
          label={t('kasl.privacyRequests.field.deferredNotifiedOn')}
          help={t('kasl.privacyRequests.field.deferredNotifiedOn.help')}
          basis={lawBasis(
            'pipaDecree',
            t('kasl.privacyRequests.field.deferredNotifiedOn.help.basis.article'),
            t('kasl.privacyRequests.field.deferredNotifiedOn.help.basis.summary'),
          )}
          required
          type="date"
          autoComplete="off"
          min={data.receivedOn}
          max={profile.today}
          value={notifiedOn}
          error={errors.deferredNotifiedOn}
          inputRef={dateRef}
          onChange={setNotifiedOn}
        />
        <TextAreaField
          label={t('kasl.privacyRequests.field.objectionMethod')}
          help={t('kasl.privacyRequests.field.objectionMethod.help')}
          basis={lawBasis(
            'pipa',
            t('kasl.privacyRequests.field.objectionMethod.help.basis.article'),
            t('kasl.privacyRequests.field.objectionMethod.help.basis.summary'),
          )}
          required
          rows={2}
          maxLength={500}
          autoComplete="off"
          value={objection}
          error={errors.objectionMethod}
          inputRef={objectionRef}
          onChange={setObjection}
        />
      </AdminForm>
    </AdminDialog>
  );
}

/**
 * "요구가 아님": 홈페이지로 받았지만 광고·장난·빈 내용처럼 요구가 아닌 제출을 지운다. 사유는 꼭 적고 감사 로그에 남는다.
 * 본인 확인이 안 되는 요구는 여기서 닫지 않는다(대화상자가 알린다)
 */
function DismissDialog({
  data,
  onClose,
  onDismissed,
  onFailed,
}: {
  data: PrivacyRequestDetail;
  onClose: () => void;
  onDismissed: () => Promise<unknown>;
  onFailed: (error: unknown) => Promise<unknown>;
}) {
  const t = useKaslAdminT();
  const api = usePrivacyRequestsApi();
  const [reason, setReason] = useState('');
  const [error, setError] = useState<string | undefined>(undefined);
  const [busy, setBusy] = useState(false);
  const guard = useCloseGuard(busy, onClose);
  const reasonRef = useRef<HTMLTextAreaElement>(null);

  const show = (message: string) => {
    setError(message);
    if (reasonRef.current !== null) focusByCode(reasonRef.current);
  };

  const submit = (event?: SyntheticEvent) => {
    event?.preventDefault();
    if (busy) return;
    if (reason.trim() === '') {
      show(t('kasl.privacyRequests.error.dismissReason'));
      return;
    }
    setError(undefined);
    setBusy(true);
    api
      .dismiss(data.id, { reason: reason.trim(), version: data.version })
      .then(onDismissed, async (caught: unknown) => {
        const fields = fieldErrorsFromApi<{ dismissReason: string }>(caught);
        if (fields?.dismissReason !== undefined) {
          show(fields.dismissReason);
          return;
        }
        await onFailed(caught);
      })
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <AdminDialog
      open
      title={t('kasl.privacyRequests.dismiss.action')}
      description={t('kasl.privacyRequests.dismiss.description')}
      initialFocus={reasonRef}
      onClose={guard.close}
      closeGuard={guard}
      footer={
        <>
          <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button
            variant="danger"
            aria-disabled={busy ? true : undefined}
            onClick={() => {
              submit();
            }}
          >
            {t('kasl.privacyRequests.dismiss.submit')}
          </Button>
        </>
      }
    >
      <AdminForm onSubmit={submit}>
        <TextAreaField
          label={t('kasl.privacyRequests.field.dismissReason')}
          help={t('kasl.privacyRequests.field.dismissReason.help')}
          required
          rows={3}
          maxLength={500}
          autoComplete="off"
          value={reason}
          error={error}
          inputRef={reasonRef}
          onChange={setReason}
        />
      </AdminForm>
    </AdminDialog>
  );
}

/** 제공 현황 한 줄: "2026년 11월 20일: 시험시 복지정책과에 이름, 주소 제공(목적: …, 근거)" */
function provisionText(
  t: ReturnType<typeof useKaslAdminT>,
  day: (value: string) => string,
  item: PrivacyRequestProvisionItem,
  key: 'kasl.privacyRequests.provisions.item' | 'kasl.privacyRequests.provisions.use',
): string {
  return t(key, {
    on: item.providedOn === null ? t('kasl.privacyRequests.none') : day(item.providedOn),
    recipient: item.recipient,
    items: item.items,
    purpose: item.purpose,
    basis: basisLabel(t, item.basisArticle, item.basisItem),
  });
}

/** 계속 제공 한 줄: "시험시 체육회에 이름, 생년월일 제공(목적: …, 근거), 2026년 1월 1일부터" */
function continuousText(
  t: ReturnType<typeof useKaslAdminT>,
  day: (value: string) => string,
  item: PrivacyRequestContinuousItem | PrivacyRequestOutsideContinuousItem,
): string {
  return t('kasl.privacyRequests.continuous.item', {
    recipient: item.recipient,
    items: item.items,
    purpose: item.purpose,
    basis: basisLabel(t, item.basisArticle, item.basisItem),
    period:
      item.endedOn === null
        ? t('kasl.privacyRequests.continuous.since', { from: day(item.startedOn) })
        : t('kasl.privacyRequests.continuous.between', {
            from: day(item.startedOn),
            to: day(item.endedOn),
          }),
  });
}

/** 기록 밖 제공 하나의 이름: 받은 곳과 날, 누구인지와 원본이 있는 곳 */
function unlistedName(
  t: ReturnType<typeof useKaslAdminT>,
  day: (value: string) => string,
  item: PrivacyRequestUnlistedItem,
): string {
  return t('kasl.privacyRequests.unlisted.name', {
    recipient: item.provision.recipient,
    on:
      item.provision.providedOn === null
        ? t('kasl.privacyRequests.none')
        : day(item.provision.providedOn),
  });
}

/**
 * 열람 요구의 "제3자 제공 현황"(시행령 제41조 ① 4호)과 "수집·이용의 목적"의 "추가로 이용한 목적"(2호).
 * 고른 정보주체 기록에 이어진 대장의 "보임" 행만 온다(숨김 행은 건수도 없다). 사이트 기록 밖의 사람에게 한 제공은
 * 원본 명단에서 이 사람이 있는지 확인하라는 안내와 함께 보이고, 결정 때 적은 확인 결과(확인한 사람·시각)를 보인다
 *
 * 여기서는 적지 않는다. 비어 있을 때 어디에 기록하면 보이는지, 이어진 정보주체 기록이 없어서 비었는지를 알린다
 */
function ProvisionsSection({ data }: { data: PrivacyRequestDetail }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const day = useDay();
  const lawBasis = useLawBasis();
  const api = usePrivacyRequestsApi();
  const me = useMe();
  const ledger = me.superAdminFeatures.some((each) => each.key === FEATURE_PRIVACY_PROVISIONS);
  const provisions = useQuery({
    queryKey: apiKey(privacyRequestProvisionsUrl(data.id)),
    queryFn: ({ signal }) => api.provisions(data.id, signal),
    ...REAUTH_QUERY,
  });
  const view = provisions.data;
  return (
    <Section
      id="kasl-privacy-request-provisions"
      title={t('kasl.privacyRequests.provisions.title')}
    >
      <HelpParagraph
        className="text-text-muted max-w-3xl"
        subject={t('kasl.privacyRequests.provisions.title')}
        basis={lawBasis(
          'pipaDecree',
          t('kasl.privacyProvisions.duty.basis.article'),
          t('kasl.privacyProvisions.duty.basis.summary'),
        )}
      >
        {t('kasl.privacyRequests.provisions.help')}
      </HelpParagraph>
      <p className="max-w-3xl" data-kasl-request-provisions-source="">
        {t('kasl.privacyRequests.provisions.source')}{' '}
        {ledger && (
          <TextLink to={PRIVACY_PROVISIONS_PATH}>
            {t('kasl.privacyRequests.provisions.source.link')}
          </TextLink>
        )}
      </p>
      {provisions.isError && (
        <ErrorState
          description={describeAuthError(provisions.error, t)}
          onRetry={() => void provisions.refetch()}
        />
      )}
      {provisions.isPending && <LoadingState />}
      {view !== undefined && (
        <div className="flex flex-col gap-4" data-kasl-privacy-request-provisions="">
          <div>
            <h3 className="mb-1 text-lg font-bold">
              {t('kasl.privacyRequests.provisions.thirdParty')}
            </h3>
            {view.thirdParty.length === 0 ? (
              <p className="max-w-3xl">
                {t(
                  subjectRefsOf(data).length === 0
                    ? 'kasl.privacyRequests.provisions.unlinked'
                    : 'kasl.privacyRequests.provisions.thirdParty.none',
                )}
              </p>
            ) : (
              <ul className="flex list-disc flex-col gap-1 ps-6" data-kasl-request-third-party="">
                {view.thirdParty.map((item, index) => (
                  <li key={`${item.recipient}-${String(index)}`}>
                    {provisionText(t, day, item, 'kasl.privacyRequests.provisions.item')}
                  </li>
                ))}
              </ul>
            )}
          </div>
          <div>
            <h3 className="mb-1 text-lg font-bold">
              {t('kasl.privacyRequests.provisions.additionalUses')}
            </h3>
            {view.additionalUses.length === 0 ? (
              <p>{t('kasl.privacyRequests.provisions.additionalUses.none')}</p>
            ) : (
              <ul
                className="flex list-disc flex-col gap-1 ps-6"
                data-kasl-request-additional-uses=""
              >
                {view.additionalUses.map((item, index) => (
                  <li key={`${item.recipient}-${String(index)}`}>
                    {provisionText(t, day, item, 'kasl.privacyRequests.provisions.use')}
                  </li>
                ))}
              </ul>
            )}
          </div>
          {view.continuous.length > 0 && (
            <div>
              <h3 className="mb-1 text-lg font-bold">
                {t('kasl.privacyRequests.continuous.title')}
              </h3>
              <p className="text-text-muted mb-2 max-w-3xl">
                {t('kasl.privacyRequests.continuous.help')}
              </p>
              <ul className="flex list-disc flex-col gap-2 ps-6" data-kasl-request-continuous="">
                {view.continuous.map((item) => (
                  <li key={item.recipientId}>
                    {continuousText(t, day, item)}
                    {item.consentPeriods.length > 0 && (
                      <ul className="mt-1 flex list-disc flex-col gap-1 ps-6">
                        {item.consentPeriods.map((period) => (
                          <li key={`${period.version}-${period.agreedAt}`}>
                            {period.withdrawnAt === null
                              ? t('kasl.privacyRequests.continuous.consent.now', {
                                  from: formatDate(period.agreedAt, locale),
                                })
                              : t('kasl.privacyRequests.continuous.consent.between', {
                                  from: formatDate(period.agreedAt, locale),
                                  to: formatDate(period.withdrawnAt, locale),
                                })}
                          </li>
                        ))}
                      </ul>
                    )}
                  </li>
                ))}
              </ul>
            </div>
          )}
          {view.outsideContinuous.length > 0 && (
            <div data-kasl-request-outside-continuous="">
              <h3 className="mb-1 text-lg font-bold">
                {t('kasl.privacyRequests.outsideContinuous.title')}
              </h3>
              <p className="text-text-muted mb-2 max-w-3xl">
                {t('kasl.privacyRequests.outsideContinuous.help')}
              </p>
              <ul className="flex flex-col gap-3">
                {view.outsideContinuous.map((item) => (
                  <li key={item.recipientId} className="border-line rounded-card border p-3">
                    <p className="font-medium">{item.recipient}</p>
                    <p>{continuousText(t, day, item)}</p>
                    <p className="mt-1">{outsideSource(t, item)}</p>
                    <p className="mt-1" data-kasl-request-outside-check="">
                      {item.check === null
                        ? t('kasl.privacyRequests.unlisted.unchecked')
                        : t(
                            item.check.included
                              ? 'kasl.privacyRequests.unlisted.checked.in'
                              : 'kasl.privacyRequests.unlisted.checked.out',
                            {
                              name: item.check.checkedByName,
                              at: formatDateTime(item.check.checkedAt, locale),
                            },
                          )}
                    </p>
                  </li>
                ))}
              </ul>
            </div>
          )}
          {view.unlisted.length > 0 && (
            <div data-kasl-request-unlisted="">
              <h3 className="mb-1 text-lg font-bold">{t('kasl.privacyRequests.unlisted.title')}</h3>
              <p className="text-text-muted mb-2 max-w-3xl">
                {t('kasl.privacyRequests.unlisted.help')}
              </p>
              <ul className="flex flex-col gap-3">
                {view.unlisted.map((item) => (
                  <li key={item.provisionId} className="border-line rounded-card border p-3">
                    <p className="font-medium">{unlistedName(t, day, item)}</p>
                    <p>
                      {provisionText(
                        t,
                        day,
                        item.provision,
                        item.useType === 'THIRD_PARTY'
                          ? 'kasl.privacyRequests.provisions.item'
                          : 'kasl.privacyRequests.provisions.use',
                      )}
                    </p>
                    <ul className="mt-1 flex list-disc flex-col gap-1 ps-6">
                      {item.sources.map((source, index) => (
                        <li key={String(index)}>
                          {t('kasl.privacyRequests.unlisted.source', {
                            description: source.description,
                            location: source.sourceLocation,
                          })}
                        </li>
                      ))}
                    </ul>
                    <p className="mt-1" data-kasl-request-unlisted-check="">
                      {item.check === null
                        ? t('kasl.privacyRequests.unlisted.unchecked')
                        : t(
                            item.check.included
                              ? 'kasl.privacyRequests.unlisted.checked.in'
                              : 'kasl.privacyRequests.unlisted.checked.out',
                            {
                              name: item.check.checkedByName,
                              at: formatDateTime(item.check.checkedAt, locale),
                            },
                          )}
                    </p>
                  </li>
                ))}
              </ul>
            </div>
          )}
        </div>
      )}
    </Section>
  );
}

/** 결정 때의 원본 명단 확인: 기록 밖 제공마다 포함됨·포함되지 않음 */
function UnlistedChecks({
  items,
  values,
  missing,
  error,
  containerRef,
  onChange,
}: {
  items: readonly PrivacyRequestUnlistedItem[];
  values: Readonly<Record<number, 'IN' | 'OUT'>>;
  missing: ReadonlySet<number>;
  error: string | undefined;
  containerRef: RefObject<HTMLDivElement | null>;
  onChange: (provisionId: number, answer: 'IN' | 'OUT') => void;
}) {
  const t = useKaslAdminT();
  const day = useDay();
  const name = useId();
  return (
    <div
      ref={containerRef}
      className="border-line rounded-card flex flex-col gap-4 border p-4"
      data-kasl-request-unlisted-checks=""
    >
      <div>
        <p className="font-bold">
          {t('kasl.privacyRequests.unlisted.legend')}
          <RequiredMark />
        </p>
        <p className="text-text-muted">{t('kasl.privacyRequests.unlisted.decide.help')}</p>
        {error !== undefined && <FieldError>{error}</FieldError>}
      </div>
      {items.map((item) => (
        <RadioGroupField
          key={item.provisionId}
          label={unlistedName(t, day, item)}
          help={item.sources
            .map((source) =>
              t('kasl.privacyRequests.unlisted.source', {
                description: source.description,
                location: source.sourceLocation,
              }),
            )
            .join(' ')}
          required
          name={`${name}-${String(item.provisionId)}`}
          value={values[item.provisionId] ?? ''}
          error={
            missing.has(item.provisionId) ? t('kasl.privacyRequests.unlisted.choose') : undefined
          }
          onChange={(value) => {
            if (value === 'IN' || value === 'OUT') onChange(item.provisionId, value);
          }}
          options={[
            { value: 'IN', label: t('kasl.privacyRequests.unlisted.in') },
            { value: 'OUT', label: t('kasl.privacyRequests.unlisted.out') },
          ]}
        />
      ))}
    </div>
  );
}

/** 원본을 확인할 곳: 사이트 밖 동의면 동의서가 있는 곳, 기록 밖 대상이면 제공받는 자 목록의 기록 */
function outsideSource(
  t: ReturnType<typeof useKaslAdminT>,
  item: PrivacyRequestOutsideContinuousItem,
): string {
  return item.consentOutsideNote === null
    ? t('kasl.privacyRequests.outsideContinuous.source.unlisted')
    : t('kasl.privacyRequests.outsideContinuous.source.consent', {
        location: item.consentOutsideNote,
      });
}

/** 결정 때의 계속 제공 원본 확인: 항목마다 포함됨·포함되지 않음 */
function RecipientChecks({
  items,
  values,
  missing,
  error,
  containerRef,
  onChange,
}: {
  items: readonly PrivacyRequestOutsideContinuousItem[];
  values: Readonly<Record<number, 'IN' | 'OUT'>>;
  missing: ReadonlySet<number>;
  error: string | undefined;
  containerRef: RefObject<HTMLDivElement | null>;
  onChange: (recipientId: number, answer: 'IN' | 'OUT') => void;
}) {
  const t = useKaslAdminT();
  const name = useId();
  return (
    <div
      ref={containerRef}
      className="border-line rounded-card flex flex-col gap-4 border p-4"
      data-kasl-request-recipient-checks=""
    >
      <div>
        <p className="font-bold">
          {t('kasl.privacyRequests.outsideContinuous.legend')}
          <RequiredMark />
        </p>
        <p className="text-text-muted">{t('kasl.privacyRequests.outsideContinuous.decide.help')}</p>
        {error !== undefined && <FieldError>{error}</FieldError>}
      </div>
      {items.map((item) => (
        <RadioGroupField
          key={item.recipientId}
          label={t('kasl.privacyRequests.outsideContinuous.name', { recipient: item.recipient })}
          help={outsideSource(t, item)}
          required
          name={`${name}-${String(item.recipientId)}`}
          value={values[item.recipientId] ?? ''}
          error={
            missing.has(item.recipientId) ? t('kasl.privacyRequests.unlisted.choose') : undefined
          }
          onChange={(value) => {
            if (value === 'IN' || value === 'OUT') onChange(item.recipientId, value);
          }}
          options={[
            { value: 'IN', label: t('kasl.privacyRequests.unlisted.in') },
            { value: 'OUT', label: t('kasl.privacyRequests.unlisted.out') },
          ]}
        />
      ))}
    </div>
  );
}
