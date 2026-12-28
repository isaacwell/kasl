import { ADMIN_MAIN_ID } from '../AdminLayout.tsx';
import { useShowFailure } from '../Failure.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { type UseQueryResult, useQuery, useQueryClient } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { type ReactNode, type SyntheticEvent, useId, useRef, useState } from 'react';
import { useNavigate, useParams, useSearchParams } from 'react-router';
import {
  ProblemCode,
  hasProblemCode,
  isApiError,
  isConflict,
  isReauthRequired,
} from '../../api/errors.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { ConflictNotice, useReloadLatest } from '../content/edit.tsx';
import { useHeldForms } from '../held-forms.ts';
import { focusByCode, useFocusAfterRender, useRemountFocus } from '../../headless/a11y/focus.tsx';
import {
  exportPeriodStart,
  formatDate,
  formatDateTime,
  formatNumber,
  isoDate,
} from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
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
import { AdminDialog, useCloseGuard } from '../AdminDialog.tsx';
import { describeAuthError } from '../auth/errors.ts';
import { Button, LinkButton, TextLink } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { reloadedResultsShown } from '../manage/actions.ts';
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
import { PeriodDownload } from '../PeriodDownload.tsx';
import { retentionHoldPath } from '../retention/retention-api.ts';
import { REVIEW_ALERTS_URL } from '../review/review-api.ts';
import { DataSubjectGroupFields, type DataSubjectGroupValue } from './DataSubjectGroupFields.tsx';
import { useDataSubjectKinds } from './DataSubjectPicker.tsx';
import type { DataSubjectGroupPreview } from './data-subjects-api.ts';
import {
  NO_SCOPE_ERRORS,
  ProvisionScopeView,
  ProvisionScopesEditor,
  type ScopeDraft,
  type ScopeListErrors,
  type ScopeRecipientRule,
  scopeErrorTarget,
  scopeErrorsAfter,
  hasScopeErrors,
  scopeDraftOf,
  scopeDraftOfRequest,
  scopeLine,
  scopeRequestOf,
  splitScopeErrors,
  validateScopes,
} from './ProvisionScopes.tsx';
import { type FieldValues, useFieldErrors } from './field-errors.ts';
import {
  PROVISION_MAX_SCOPES,
  PROVISION_REQUEST_KINDS,
  PROVISION_STATUSES,
  provisionStatusesFor,
  PROVISION_USE_TYPES,
  PROVISION_VISIBILITIES,
  PRIVACY_PROVISIONS_PATH,
  PRIVACY_PROVISIONS_URL,
  PRIVACY_PROVISION_PROFILE_URL,
  PROVISION_RECIPIENTS_PATH,
  PROVISION_RECIPIENTS_URL,
  type PrivacyProvision,
  type ProvisionProfile,
  type ProvisionRecipient,
  type ProvisionRequest,
  type ProvisionScope,
  privacyProvisionUrl,
  privacyProvisionsUrl,
  useProvisionsApi,
} from './provisions-api.ts';
import { paginationOf, usePagingState } from '../paging.ts';
import { FieldError as ErrorText } from '../../ui/form.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { HelpParagraph } from '../../ui/form.tsx';
import { ProvisionTabs, basisItemLabel, basisLabel, itemsOf } from './ProvisionParts.tsx';

/*
 * 제공 기록·대장 (`/privacy-provisions`, 최고관리자 전용 + 재인증).
 *
 * 수사기관 요청(영장·임의제출, 제공·영장 요구·거절), 제공받는 자 목록의 제공(회차), 개인정보 보호법 제18조 제2항의 목적 외 이용·제3자 제공을
 * 한 대장에 적는다. 무엇을 적는지는 기본값 없이 먼저 고른다. 자동 삭제 보류 화면에서 적은 "넘긴 자료"도 같은 대장의 행이다(`holdId`).
 * - 칸은 시행령 제15조의 대장 항목이다. 필수 칸마다 왜 묻는지를 도움말로 보인다. 라디오는 기본값 없이 시작한다.
 * - 근거는 조문(`basisArticle`)과 호(`basisItem`) 두 칸이다. 대장에 바로 적는 근거는 영장과 제18조 제2항의 호뿐이고, 제17조 제공은
 *   제공받는 자 목록의 항목을 골라 회차로 적는다(받는 자·목적·항목·근거·열람 표시는 서버가 목록에서 복사한다).
 * - 호와 고를 수 있는지는 서버의 프로필이 준다(원본은 `ComplianceDefaults`). 공공기관만 쓰는 호(제5~9호)는 선택지에 두지 않고
 *   그 이유를 칸의 도움말에 보인다.
 */

/** 무엇을 적는지: 수사기관 요청, 제공받는 자 목록의 제공(회차), 그 밖의 목적 외 이용·제공(제18조 제2항) */
const ENTRIES = ['REQUEST', 'RECIPIENT', 'OTHER'] as const;
type Entry = (typeof ENTRIES)[number];
/** 글로 받는 칸 (화면의 순서) */
const TEXT_FIELDS = [
  'entry',
  'recipientId',
  'useType',
  'requestType',
  'requestedOn',
  'requester',
  'status',
  'recipientOrg',
  'recipientContact',
  'purpose',
  'basisItem',
  'legalBasisNote',
  'items',
  'providedOn',
  'periodNote',
  'form',
  'limitationRequest',
  'visibility',
  'hiddenBasis',
  'choiceReason',
  'reason',
] as const;
type TextFieldName = (typeof TEXT_FIELDS)[number];
/** 오류를 붙이는 칸의 순서: 대상 구역은 제한 조치 다음, 본인 열람의 선택 앞이다 */
const FIELDS = [
  ...TEXT_FIELDS.slice(0, TEXT_FIELDS.indexOf('visibility')),
  'scopes',
  ...TEXT_FIELDS.slice(TEXT_FIELDS.indexOf('visibility')),
] as const;
type Field = TextFieldName | 'scopes';
type Errors = Partial<Record<Field, string>>;
type Draft = Record<TextFieldName, string> & {
  scopes: ScopeDraft[];
  /** "다음 회차 기록"면 첫 회차의 번호 */
  seriesOf: number | null;
};

const EMPTY: Draft = {
  entry: '',
  recipientId: '',
  useType: '',
  requestType: '',
  requestedOn: '',
  requester: '',
  status: '',
  recipientOrg: '',
  recipientContact: '',
  purpose: '',
  basisItem: '',
  legalBasisNote: '',
  items: '',
  providedOn: '',
  periodNote: '',
  form: '',
  limitationRequest: '',
  visibility: '',
  hiddenBasis: '',
  choiceReason: '',
  reason: '',
  scopes: [],
  seriesOf: null,
};

/** 행이 무엇을 적은 것인지: 목록 항목에서 온 회차, 수사기관 요청, 그 밖의 목적 외 이용·제공 */
function entryOf(row: { recipientId?: number | null; requestType?: string | null }): Entry {
  if (row.recipientId !== null && row.recipientId !== undefined) return 'RECIPIENT';
  return row.requestType === null || row.requestType === undefined ? 'OTHER' : 'REQUEST';
}

function draftOf(row: PrivacyProvision): Draft {
  return {
    // 목록 항목이 파기돼 번호가 지워진 회차도 회차다(버전이 남는다)
    entry: row.recipientRevision !== null ? 'RECIPIENT' : entryOf(row),
    recipientId: row.recipientId === null ? '' : String(row.recipientId),
    useType: row.useType,
    requestType: row.requestType ?? '',
    requestedOn: row.requestedOn ?? '',
    requester: row.requester ?? '',
    status: row.status,
    recipientOrg: row.recipientOrg,
    recipientContact: row.recipientContact ?? '',
    purpose: row.purpose,
    // 고르는 호는 제18조 ②의 것뿐이다. 영장과 목록 항목에서 온 근거는 이 칸에서 고르지 않는다
    basisItem: row.basisArticle === 'A18_2' && row.basisItem !== null ? String(row.basisItem) : '',
    legalBasisNote: row.legalBasisNote ?? '',
    items: row.items,
    providedOn: row.providedOn ?? '',
    periodNote: row.periodNote ?? '',
    form: row.form ?? '',
    limitationRequest: row.limitationRequest ?? '',
    visibility: row.visibility ?? '',
    hiddenBasis: row.hiddenBasis ?? '',
    choiceReason: row.choiceReason ?? '',
    reason: '',
    scopes: row.scopes.map(scopeDraftOf),
    seriesOf: row.seriesOf,
  };
}

/** "이 기록으로 다음 회차 기록"의 입력(서버가 복사해 준 것). 제공한 날과 묶음의 기준일·확인한 인원은 비어 온다 */
function draftOfNext(next: ProvisionRequest): Draft {
  const value = (field: string | null | undefined) => field ?? '';
  return {
    ...EMPTY,
    entry: entryOf(next),
    recipientId:
      next.recipientId === null || next.recipientId === undefined ? '' : String(next.recipientId),
    useType: value(next.useType),
    requestType: value(next.requestType),
    requestedOn: value(next.requestedOn),
    requester: value(next.requester),
    status: value(next.status),
    recipientOrg: value(next.recipientOrg),
    recipientContact: value(next.recipientContact),
    purpose: value(next.purpose),
    basisItem:
      next.basisArticle === 'A18_2' && next.basisItem !== null && next.basisItem !== undefined
        ? String(next.basisItem)
        : '',
    legalBasisNote: value(next.legalBasisNote),
    items: value(next.items),
    providedOn: value(next.providedOn),
    periodNote: value(next.periodNote),
    form: value(next.form),
    limitationRequest: value(next.limitationRequest),
    visibility: value(next.visibility),
    hiddenBasis: value(next.hiddenBasis),
    choiceReason: value(next.choiceReason),
    scopes: (next.scopes ?? []).map(scopeDraftOfRequest),
    seriesOf: next.seriesOf ?? null,
  };
}

const pick = <Value extends string>(values: readonly Value[], value: string): Value | undefined =>
  values.find((each) => each === value);
const text = (value: string): string | null => (value.trim() === '' ? null : value.trim());
const itemNumber = (value: string): number | null => {
  const parsed = Number(value);
  return value !== '' && Number.isInteger(parsed) ? parsed : null;
};

/** 고를 수 있는 처리. 요청의 종류를 아직 고르지 않은 수사기관의 요청은 임의제출일 수 있으므로 모두 보인다 */
const statusesOf = (draft: Draft) =>
  provisionStatusesFor(draft.entry === 'REQUEST' ? (text(draft.requestType) ?? 'VOLUNTARY') : null);

/** 영장이면 근거도 영장이다(서버가 짝을 검사한다). 그 밖에 대장에 바로 적는 근거는 제18조 제2항뿐이다 */
function isWarrant(draft: Draft): boolean {
  return draft.entry === 'REQUEST' && draft.requestType === 'WARRANT';
}

/** 제공하지 않은 기록인지(영장을 요구했거나 거절했다). 근거는 제공할 때만 있으므로 근거 칸을 숨기고 보내지 않는다 */
const refusedToProvide = (draft: Draft) => draft.status !== '' && draft.status !== 'PROVIDED';

function toRequest(draft: Draft, version: number): ProvisionRequest {
  if (draft.entry === 'RECIPIENT') {
    // 목록의 회차: 받는 자·목적·항목·근거·열람 표시는 서버가 목록 항목에서 복사한다
    return {
      recipientId: itemNumber(draft.recipientId),
      providedOn: text(draft.providedOn),
      periodNote: text(draft.periodNote),
      form: text(draft.form),
      limitationRequest: text(draft.limitationRequest),
      scopes: draft.scopes.map(scopeRequestOf),
      seriesOf: draft.seriesOf,
      reason: text(draft.reason),
      version,
    };
  }
  const provided = draft.status === 'PROVIDED';
  const requestType =
    draft.entry === 'REQUEST' ? pick(PROVISION_REQUEST_KINDS, draft.requestType) : undefined;
  const visibility = provided ? pick(PROVISION_VISIBILITIES, draft.visibility) : undefined;
  const warrant = isWarrant(draft);
  return {
    useType: pick(PROVISION_USE_TYPES, draft.useType) ?? null,
    status: pick(PROVISION_STATUSES, draft.status) ?? null,
    requestType: requestType ?? null,
    requestedOn: requestType === undefined ? null : text(draft.requestedOn),
    requester: requestType === undefined ? null : text(draft.requester),
    recipientOrg: text(draft.recipientOrg),
    recipientContact: text(draft.recipientContact),
    purpose: text(draft.purpose),
    // 제공하지 않았으면 근거를 보내지 않는다(화면에서도 칸을 보이지 않는다)
    basisArticle: provided ? (warrant ? 'WARRANT' : 'A18_2') : null,
    basisItem: provided && !warrant ? itemNumber(draft.basisItem) : null,
    legalBasisNote: provided ? text(draft.legalBasisNote) : null,
    items: text(draft.items),
    providedOn: provided ? text(draft.providedOn) : null,
    periodNote: text(draft.periodNote),
    form: text(draft.form),
    limitationRequest: provided ? text(draft.limitationRequest) : null,
    scopes: draft.scopes.map(scopeRequestOf),
    seriesOf: draft.seriesOf,
    visibility: visibility ?? null,
    hiddenBasis: visibility === 'HIDDEN' ? text(draft.hiddenBasis) : null,
    choiceReason: provided ? text(draft.choiceReason) : null,
    reason: text(draft.reason),
    version,
  };
}

/** 한국 날짜(`2026-11-27`)를 화면의 날짜로 */
export function useDay() {
  const locale = useLocale();
  return (value: string) => formatDate(`${value}T00:00:00+09:00`, locale);
}

/** 조회 오류: 재인증이 필요하면 그 안내를, 아니면 일반 안내를 보인다 */
export function LoadError({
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

export function useProfile() {
  const api = useProvisionsApi();
  return useQuery({
    queryKey: apiKey(PRIVACY_PROVISION_PROFILE_URL),
    queryFn: ({ signal }) => api.profile(signal),
    ...REAUTH_QUERY,
  });
}

// ---- 목록 ----

/** 대장 화면의 머리말·안내 문단의 법 근거: 열람 응답(시행령 제41조 ① 제4호)과 대장 항목의 출처(시행령 제15조) */
function useProvisionBases() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  return {
    dutyBasis: lawBasis(
      'pipaDecree',
      t('kasl.privacyProvisions.duty.basis.article'),
      t('kasl.privacyProvisions.duty.basis.summary'),
    ),
    ledgerBasis: lawBasis(
      'pipaDecree',
      t('kasl.privacyProvisions.ledgerBasis.article'),
      t('kasl.privacyProvisions.ledgerBasis.summary'),
    ),
  };
}

export function PrivacyProvisionListPage() {
  const t = useKaslAdminT();
  const { dutyBasis, ledgerBasis } = useProvisionBases();
  const api = useProvisionsApi();
  const day = useDay();
  const paging = usePagingState();
  const [today] = useState(() => isoDate(Date.now()));
  const locale = useLocale();
  const { kindName } = useDataSubjectKinds('provisions', undefined);
  const profile = useProfile();
  const list = useQuery({
    queryKey: apiKey(privacyProvisionsUrl(paging.page, paging.size)),
    queryFn: ({ signal }) => api.list(paging.page, paging.size, signal),
    enabled: profile.data !== undefined,
    placeholderData: (previous) => previous,
    ...REAUTH_QUERY,
  });
  // 목록은 설정이 온 뒤에 묻는다. 모두 온 뒤 한 번에 보인다
  const settled = useFirstLoadsSettled(!profile.isPending);

  if (profile.isPending) return <WhenSettled settled={false} />;
  if (isLoadFailed(profile)) {
    return (
      <LoadError
        title={t('kasl.privacyProvisions.title')}
        error={profile.error}
        onRetry={() => void profile.refetch()}
      />
    );
  }
  const data = list.data;
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={t('kasl.privacyProvisions.title')}
        description={t('kasl.privacyProvisions.duty')}
        descriptionBasis={dutyBasis}
        actions={
          <>
            <LedgerDownload today={today} />
            <LinkButton to={`${PRIVACY_PROVISIONS_PATH}/new`} variant="primary">
              {t('kasl.privacyProvisions.new')}
            </LinkButton>
          </>
        }
      />
      <ProvisionTabs />
      <HelpParagraph
        className="text-text-muted mb-4 max-w-3xl"
        subject={t('kasl.privacyProvisions.ledgerSubject')}
        basis={ledgerBasis}
      >
        {t('kasl.privacyProvisions.list.help')}
      </HelpParagraph>
      <HelpParagraph
        className="text-text-muted mb-4 max-w-3xl"
        subject={t('kasl.privacyProvisions.title')}
        moreHelp={t('kasl.privacyProvisions.retention.more')}
      >
        {t('kasl.privacyProvisions.retention', { years: profile.data.retentionYears })}
      </HelpParagraph>
      {list.isError && (
        <ErrorState
          {...(isReauthRequired(list.error) ? { description: t('kasl.manage.reauthNeeded') } : {})}
          onRetry={() => void list.refetch()}
        />
      )}
      {data !== undefined && (
        <DataTable
          busy={list.isPlaceholderData}
          caption={t('kasl.privacyProvisions.list.caption')}
          summary={t('kasl.privacyProvisions.list.summary', { total: data.totalItems })}
          empty={t('kasl.privacyProvisions.list.empty')}
          columns={[
            {
              id: 'name',
              header: t('kasl.privacyProvisions.column.name'),
              rowHeader: true,
              cell: (row) => (
                <TextLink to={`${PRIVACY_PROVISIONS_PATH}/${row.id}`}>
                  {t('kasl.privacyProvisions.name', { id: row.id })}
                </TextLink>
              ),
            },
            {
              id: 'kind',
              header: t('kasl.privacyProvisions.column.kind'),
              cell: (row) => (
                <span className="flex flex-col gap-1">
                  {t(`kasl.privacyProvisions.useType.${row.useType}`)}
                  <span className="text-text-muted text-sm">
                    {t(`kasl.privacyProvisions.status.${row.status}`)}
                    {row.requestType !== null &&
                      ` · ${t(`kasl.privacyProvisions.requestType.${row.requestType}`)}`}
                  </span>
                </span>
              ),
            },
            {
              id: 'recipient',
              header: t('kasl.privacyProvisions.field.recipientOrg'),
              cell: (row) => row.recipientOrg,
            },
            {
              id: 'subjects',
              header: t('kasl.privacyProvisions.column.subjects'),
              cell: (row) => (
                <span className="flex flex-col gap-1" data-kasl-provision-subjects="">
                  {row.scopes.length === 0
                    ? t('kasl.privacyProvisions.none')
                    : row.scopes.map((scope) => (
                        <span key={scope.id}>{scopeLine(t, scope, kindName, locale)}</span>
                      ))}
                </span>
              ),
            },
            {
              id: 'basis',
              header: t('kasl.privacyProvisions.field.legalBasis'),
              cell: (row) => basisLabel(t, row.basisArticle, row.basisItem),
            },
            {
              id: 'providedOn',
              nowrap: true,
              header: t('kasl.privacyProvisions.field.providedOn'),
              cell: (row) =>
                row.providedOn === null ? t('kasl.privacyProvisions.none') : day(row.providedOn),
            },
            {
              id: 'hold',
              nowrap: true,
              header: t('kasl.privacyProvisions.column.hold'),
              cell: (row) =>
                row.holdId === null
                  ? t('kasl.privacyProvisions.none')
                  : t('kasl.privacyProvisions.hold.name', { id: row.holdId }),
            },
          ]}
          rows={data.items}
          getRowId={(row) => String(row.id)}
          getRowName={(row) => t('kasl.privacyProvisions.name', { id: row.id })}
          pagination={paginationOf(paging, data)}
        />
      )}
    </WhenSettled>
  );
}

/** 대장 내려받기: 기간과 사유를 적으면 CSV를 받는다. 내려받은 사실은 사유와 함께 감사 로그에 남는다 */
function LedgerDownload({ today }: { today: string }) {
  const t = useKaslAdminT();
  const api = useProvisionsApi();
  return (
    <PeriodDownload
      label={t('kasl.privacyProvisions.export.action')}
      description={t('kasl.privacyProvisions.export.help')}
      // 가장 긴 기간(1년)을 채워 둔다
      initial={() => ({ from: exportPeriodStart(today), to: today })}
      fallbackName="privacy-provisions.csv"
      download={(from, to, reason) => api.exportLedger(from, to, reason)}
    />
  );
}

// ---- 적기·고치기 ----

/**
 * 오류가 붙은 뒤 바뀌었는지 볼 값. 다른 칸의 선택에 따라 필수인지가 달라지는 칸은 그 선택과 함께 본다. 대상 구역의 오류는
 * 구역마다 따로 지운다
 */
function watchedOf(draft: Draft): FieldValues<Errors> {
  const { scopes: _scopes, seriesOf: _seriesOf, ...texts } = draft;
  const basis = `${draft.requestType} ${draft.status}`;
  return {
    ...texts,
    basisItem: `${basis} ${draft.basisItem}`,
    legalBasisNote: `${basis} ${draft.basisItem} ${draft.legalBasisNote}`,
    providedOn: `${draft.status} ${draft.recipientId} ${draft.providedOn}`,
    limitationRequest: `${basis} ${draft.useType} ${draft.recipientId} ${draft.limitationRequest}`,
    hiddenBasis: `${draft.visibility} ${draft.hiddenBasis}`,
  };
}

/** 첫 오류 칸으로 초점을 옮기는 도우미. 칸의 순서대로 본다 */
function useFieldFocus(values: FieldValues<Errors>) {
  // 칸의 요소는 렌더링에 쓰지 않으므로 처음 한 번 만든 Map에 모은다
  const [refs] = useState(() => new Map<Field, HTMLElement | null>());
  const [errors, setErrors] = useFieldErrors<Errors>(values);
  const focusAfterRender = useFocusAfterRender();
  const bind = (field: Field) => (element: HTMLElement | null) => {
    refs.set(field, element);
  };
  const show = (found: Errors) => {
    setErrors(found);
    const first = FIELDS.find((field) => found[field] !== undefined);
    const target = first === undefined ? null : (refs.get(first) ?? null);
    // 대상 구역은 영역 안의 첫 오류 칸으로 간다. 오류 표시가 그려진 뒤에 찾는다
    if (first === 'scopes') focusAfterRender(() => scopeErrorTarget(target));
    else if (target !== null) focusByCode(target);
  };
  return { errors, bind, show };
}

function validate(
  draft: Draft,
  today: string,
  allowed: ReadonlySet<number>,
  recipient: ProvisionRecipient | undefined,
  askReason: boolean,
  t: ReturnType<typeof useKaslAdminT>,
): Errors {
  const found: Errors = {};
  const choose = t('kasl.privacyProvisions.choice.required');
  const entry = pick(ENTRIES, draft.entry);
  if (entry === undefined) {
    found.entry = choose;
    return found;
  }
  if (askReason && text(draft.reason) === null) {
    found.reason = t('kasl.privacyProvisions.field.reason.required');
  }
  if (entry === 'RECIPIENT') {
    if (draft.recipientId === '') {
      found.recipientId = t('kasl.privacyProvisions.field.recipientId.required');
    }
    if (draft.providedOn === '' || draft.providedOn > today) {
      found.providedOn = t('kasl.privacyProvisions.field.providedOn.required');
    } else if (
      recipient !== undefined &&
      (draft.providedOn < recipient.startedOn ||
        (recipient.endedOn !== null && draft.providedOn > recipient.endedOn))
    ) {
      found.providedOn = t('kasl.privacyProvisions.field.providedOn.period');
    }
    if (recipient?.basisArticle === 'A18_2' && text(draft.limitationRequest) === null) {
      found.limitationRequest = t('kasl.privacyProvisions.field.limitationRequest.required');
    }
    return found;
  }
  const provided = draft.status === 'PROVIDED';
  const warrant = isWarrant(draft);
  const item = itemNumber(draft.basisItem);
  if (pick(PROVISION_USE_TYPES, draft.useType) === undefined) found.useType = choose;
  if (entry === 'REQUEST' && pick(PROVISION_REQUEST_KINDS, draft.requestType) === undefined) {
    found.requestType = choose;
  }
  if (entry === 'REQUEST' && draft.requestedOn !== '' && draft.requestedOn > today) {
    found.requestedOn = t('kasl.privacyProvisions.field.requestedOn.invalid');
  }
  if (pick(PROVISION_STATUSES, draft.status) === undefined) found.status = choose;
  if (text(draft.recipientOrg) === null) {
    found.recipientOrg = t('kasl.privacyProvisions.field.recipientOrg.required');
  }
  if (text(draft.purpose) === null) {
    found.purpose = t('kasl.privacyProvisions.field.purpose.required');
  }
  // 근거는 제공했을 때만 있다(제18조 ②). 거절하거나 영장을 요구한 요청에는 고를 근거가 없다
  const asksBasis = !refusedToProvide(draft);
  if (asksBasis && !warrant && (item === null || !allowed.has(item))) {
    found.basisItem = t('kasl.privacyProvisions.field.legalBasis.required');
  }
  const voluntary = entry === 'REQUEST' && draft.requestType === 'VOLUNTARY';
  if (asksBasis && text(draft.legalBasisNote) === null && (voluntary || (!warrant && item === 2))) {
    found.legalBasisNote = t('kasl.privacyProvisions.field.legalBasisNote.required');
  }
  if (text(draft.items) === null) found.items = t('kasl.privacyProvisions.field.items.required');
  if (provided && (draft.providedOn === '' || draft.providedOn > today)) {
    found.providedOn = t('kasl.privacyProvisions.field.providedOn.required');
  }
  // 제18조 ⑤: 목적 외로 제3자에게 제공할 때만 꼭 받는다(목적 외 이용과 영장은 선택)
  if (
    provided &&
    !warrant &&
    draft.useType === 'THIRD_PARTY' &&
    text(draft.limitationRequest) === null
  ) {
    found.limitationRequest = t('kasl.privacyProvisions.field.limitationRequest.required');
  }
  if (provided) {
    const visibility = pick(PROVISION_VISIBILITIES, draft.visibility);
    if (visibility === undefined) found.visibility = choose;
    if (visibility === 'HIDDEN' && text(draft.hiddenBasis) === null) {
      found.hiddenBasis = t('kasl.privacyProvisions.field.hiddenBasis.required');
    }
    if (text(draft.choiceReason) === null) {
      found.choiceReason = t('kasl.privacyProvisions.field.choiceReason.required');
    }
  }
  return found;
}

interface ProvisionEditorProps {
  profile: ProvisionProfile;
  initial: Draft;
  today: string;
  submitLabel: string;
  /**
   * 보낸다. 실패하면 던진다(입력 오류는 칸에, 그 밖은 알림으로 보인다).
   * `saved`는 저장한 뒤 다른 화면으로 옮기거나 다시 불러오기 전에 부른다(나가기 확인을 끈다)
   */
  onSubmit: (draft: Draft, saved: () => void) => Promise<void>;
  /** 버전이 맞지 않을 때 다시 불러온다. `'kept'`면 고치던 칸을 그대로 두었다 */
  onConflict?: () => Promise<unknown>;
  /** 칸을 고쳤다 */
  onEdit?: () => void;
  /** 고치기: 사유를 꼭 받는다 */
  askReason?: boolean;
  /** 고치는 행. 무엇을 적었는지는 바꾸지 못하고, 목록의 회차는 복사해 둔 값을 읽기 전용으로 보인다 */
  existing?: PrivacyProvision;
  /** 고치기: [취소]가 돌아갈 상세 화면 */
  cancelTo?: string;
}

/** 대장의 칸 (시행령 제15조). 적기와 고치기가 함께 쓴다 */
function ProvisionEditor({
  profile,
  initial,
  today,
  submitLabel,
  onSubmit,
  onConflict,
  onEdit,
  askReason = false,
  existing,
  cancelTo,
}: ProvisionEditorProps) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const name = useId();
  const api = useProvisionsApi();
  const [draft, setDraft] = useState<Draft>(initial);
  const guard = useFormGuard();
  const [busy, setBusy] = useState(false);
  const status = useActionStatus();
  const { errors, bind, show } = useFieldFocus(watchedOf(draft));
  const [scopeErrors, setScopeErrors] = useState<ScopeListErrors>(NO_SCOPE_ERRORS);
  const recipients = useQuery({
    queryKey: apiKey(PROVISION_RECIPIENTS_URL),
    queryFn: ({ signal }) => api.recipients(signal),
    ...REAUTH_QUERY,
  });
  const itemBases = itemsOf(profile.bases, 'A18_2');
  const allowed = new Set(itemBases.map((view) => view.item ?? 0));
  const set = (field: TextFieldName) => (value: string) => {
    setDraft((current) => {
      const next = { ...current, [field]: value };
      // 바꾼 종류에 맞지 않는 처리는 고르지 않은 것으로 돌린다
      return pick(statusesOf(next), next.status) === undefined ? { ...next, status: '' } : next;
    });
    status.markDirty();
  };
  const setScopes = (scopes: ScopeDraft[]) => {
    setScopeErrors((current) => scopeErrorsAfter(current, draft.scopes, scopes));
    setDraft((current) => ({ ...current, scopes }));
    onEdit?.();
    status.markDirty();
  };
  const entry = pick(ENTRIES, draft.entry);
  const roundOfList = existing !== undefined && existing.recipientRevision !== null;
  const recipient = recipients.data?.find((each) => String(each.id) === draft.recipientId);
  const provided = draft.status === 'PROVIDED';
  const warrant = isWarrant(draft);
  const voluntary = entry === 'REQUEST' && draft.requestType === 'VOLUNTARY';
  const item = itemNumber(draft.basisItem);
  const ledgerBasis = lawBasis(
    'pipaDecree',
    t('kasl.privacyProvisions.ledgerBasis.article'),
    t('kasl.privacyProvisions.ledgerBasis.summary'),
  );

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found = validate(draft, today, allowed, recipient, askReason, t);
    const foundScopes =
      entry === undefined ? NO_SCOPE_ERRORS : validateScopes(draft.scopes, PROVISION_MAX_SCOPES, t);
    setScopeErrors(foundScopes);
    if (hasScopeErrors(foundScopes)) found.scopes = foundScopes.list ?? '';
    if (Object.keys(found).length > 0) {
      show(found);
      return;
    }
    show({});
    setBusy(true);
    status.start();
    onSubmit(draft, guard.saved)
      .then(() => {
        // 저장하면 다른 화면으로 옮겨 간다: 결과는 부르는 쪽이 알림 영역으로 알린다
        status.reset();
      })
      .catch(async (error: unknown) => {
        // 묶음의 확인한 인원이 지금 명단과 다르다: 새 묶음의 인원을 다시 미리 보고 확인하게 한다
        if (hasProblemCode(error, ProblemCode.groupCountChanged)) {
          const message = t('kasl.privacyProvisions.scope.countChanged');
          setDraft((current) => ({
            ...current,
            scopes: current.scopes.map((scope) =>
              scope.method === 'GROUP' && scope.saved === null
                ? { ...scope, preview: null, confirmed: false }
                : scope,
            ),
          }));
          setScopeErrors({
            items: draft.scopes.map((scope) =>
              scope.method === 'GROUP' && scope.saved === null ? { confirmedCount: message } : {},
            ),
          });
          show({ scopes: '' });
          status.failAtField();
          return;
        }
        const raw = fieldErrorsFromApi<Record<string, string>>(error) as
          Record<string, string> | undefined;
        if (raw !== undefined && Object.keys(raw).length > 0) {
          const { scopes, rest } = splitScopeErrors(raw, draft.scopes.length);
          setScopeErrors(scopes);
          const { basisArticle, ...others } = rest;
          const fields: Errors = { ...(others as Errors) };
          // 조문의 오류(목록을 거치지 않은 제17조 등)는 근거 칸에 보인다
          if (basisArticle !== undefined) fields.basisItem ??= basisArticle;
          if (hasScopeErrors(scopes)) fields.scopes = scopes.list ?? '';
          show(fields);
          status.failAtField();
          return;
        }
        const reloaded = isConflict(error) && onConflict !== undefined;
        let kept = false;
        if (reloaded) {
          kept = (await onConflict().catch(() => undefined)) === 'kept';
          await reloadedResultsShown();
        }
        status.fail(error, { reloaded, kept });
      })
      .finally(() => {
        setBusy(false);
      });
  };

  // 고칠 때는 무엇을 적었는지 바꾸지 못한다: 목록의 회차는 회차로, 대장에 바로 적은 행은 요청인지 아닌지만 고른다
  const entryOptions = ENTRIES.filter((each) =>
    existing === undefined ? true : roundOfList ? each === 'RECIPIENT' : each !== 'RECIPIENT',
  );

  return (
    <AdminForm guardLeave={guard} {...(onEdit === undefined ? {} : { onEdit })} onSubmit={submit}>
      {roundOfList ? (
        <p className="font-bold" data-kasl-provision-entry="">
          {t('kasl.privacyProvisions.entry.RECIPIENT')}
        </p>
      ) : (
        <RadioGroupField
          label={t('kasl.privacyProvisions.field.entry')}
          help={t('kasl.privacyProvisions.field.entry.help')}
          moreHelp={t('kasl.privacyProvisions.field.entry.help.more')}
          required
          name={`${name}-entry`}
          value={draft.entry}
          error={errors.entry}
          inputRef={bind('entry')}
          onChange={set('entry')}
          options={entryOptions.map((each) => ({
            value: each,
            label: t(`kasl.privacyProvisions.entry.${each}`),
            help: t(`kasl.privacyProvisions.entry.${each}.help`),
          }))}
        />
      )}
      {entry === 'RECIPIENT' && (
        <RoundFields
          draft={draft}
          today={today}
          errors={errors}
          bind={bind}
          set={set}
          existing={existing}
          recipients={recipients.data}
          recipientsFailed={recipients.isError}
          recipient={recipient}
          scopes={
            <ProvisionScopesEditor
              value={draft.scopes}
              onChange={setScopes}
              errors={scopeErrors}
              today={today}
              max={PROVISION_MAX_SCOPES}
              containerRef={bind('scopes')}
              {...(recipient === undefined ? {} : { recipient: scopeRuleOf(recipient) })}
            />
          }
        />
      )}
      {(entry === 'REQUEST' || entry === 'OTHER') && (
        <>
          <RadioGroupField
            label={t('kasl.privacyProvisions.field.useType')}
            help={t('kasl.privacyProvisions.field.useType.help')}
            basis={ledgerBasis}
            required
            name={`${name}-use-type`}
            value={draft.useType}
            error={errors.useType}
            inputRef={bind('useType')}
            onChange={set('useType')}
            options={PROVISION_USE_TYPES.map((each) => ({
              value: each,
              label: t(`kasl.privacyProvisions.useType.${each}`),
              help: t(`kasl.privacyProvisions.useType.${each}.help`),
            }))}
          />
          {entry === 'REQUEST' && (
            <RadioGroupField
              label={t('kasl.privacyProvisions.field.requestType')}
              help={t('kasl.privacyProvisions.field.requestType.help')}
              required
              name={`${name}-request-type`}
              value={draft.requestType}
              error={errors.requestType}
              inputRef={bind('requestType')}
              onChange={set('requestType')}
              options={PROVISION_REQUEST_KINDS.map((each) => ({
                value: each,
                label: t(`kasl.privacyProvisions.requestType.${each}`),
                help: t(`kasl.privacyProvisions.requestType.${each}.help`),
              }))}
            />
          )}
          {warrant && (
            <div data-kasl-provision-warrant="">
              <Notice tone="info">
                <HelpParagraph
                  subject={t('kasl.privacyProvisions.requestType.WARRANT')}
                  basis={lawBasis(
                    'criminalProcedureAct',
                    t('kasl.retention.provision.warrantNote.basis.article'),
                    t('kasl.retention.provision.warrantNote.basis.summary'),
                  )}
                >
                  {t('kasl.retention.provision.warrantNote')}
                </HelpParagraph>
              </Notice>
            </div>
          )}
          {voluntary && (
            <div data-kasl-provision-voluntary="">
              <Notice tone="warning" title={t('kasl.privacyProvisions.voluntary.title')}>
                {!refusedToProvide(draft) && (
                  <span className="mb-2 block">
                    {t('kasl.retention.provisionType.VOLUNTARY.help')}
                  </span>
                )}
                <span className="block">{t('kasl.privacyProvisions.voluntary.privateNoI7')}</span>
              </Notice>
            </div>
          )}
          {entry === 'REQUEST' && (
            <FieldRow>
              <TextField
                label={t('kasl.privacyProvisions.field.requestedOn')}
                width="sm"
                type="date"
                autoComplete="off"
                max={today}
                value={draft.requestedOn}
                error={errors.requestedOn}
                inputRef={bind('requestedOn')}
                onChange={set('requestedOn')}
              />
              <TextField
                label={t('kasl.privacyProvisions.field.requester')}
                help={t('kasl.privacyProvisions.field.requester.help')}
                autoComplete="off"
                maxLength={200}
                value={draft.requester}
                error={errors.requester}
                inputRef={bind('requester')}
                onChange={set('requester')}
              />
            </FieldRow>
          )}
          <RadioGroupField
            label={t('kasl.privacyProvisions.field.status')}
            help={t('kasl.privacyProvisions.field.status.help')}
            moreHelp={t(
              entry === 'REQUEST'
                ? 'kasl.privacyProvisions.field.status.help.more'
                : 'kasl.privacyProvisions.field.status.help.more.other',
            )}
            required
            name={`${name}-status`}
            value={draft.status}
            error={errors.status}
            inputRef={bind('status')}
            onChange={set('status')}
            options={statusesOf(draft).map((each) => ({
              value: each,
              label: t(`kasl.privacyProvisions.status.${each}`),
            }))}
          />
          <TextField
            label={t('kasl.privacyProvisions.field.recipientOrg')}
            help={t('kasl.privacyProvisions.field.recipientOrg.help')}
            basis={ledgerBasis}
            required
            autoComplete="off"
            maxLength={200}
            value={draft.recipientOrg}
            error={errors.recipientOrg}
            inputRef={bind('recipientOrg')}
            onChange={set('recipientOrg')}
          />
          <TextField
            label={t('kasl.privacyProvisions.field.recipientContact')}
            help={t('kasl.privacyProvisions.field.recipientContact.help')}
            autoComplete="off"
            maxLength={200}
            value={draft.recipientContact}
            error={errors.recipientContact}
            inputRef={bind('recipientContact')}
            onChange={set('recipientContact')}
          />
          <TextAreaField
            label={t('kasl.privacyProvisions.field.purpose')}
            help={t('kasl.privacyProvisions.field.purpose.help')}
            basis={ledgerBasis}
            required
            rows={2}
            maxLength={500}
            value={draft.purpose}
            error={errors.purpose}
            inputRef={bind('purpose')}
            onChange={set('purpose')}
          />
          {refusedToProvide(draft) ? (
            <p data-kasl-provision-no-basis="">{t('kasl.privacyProvisions.basis.notProvided')}</p>
          ) : (
            <>
              {warrant ? (
                <div className="flex flex-col gap-1">
                  <p className="font-bold">{t('kasl.privacyProvisions.field.legalBasis')}</p>
                  <p>{t('kasl.privacyProvisions.basis.WARRANT')}</p>
                  <p className="text-text-muted">
                    {t('kasl.privacyProvisions.field.legalBasis.warrant')}
                  </p>
                  {errors.basisItem !== undefined && <ErrorText>{errors.basisItem}</ErrorText>}
                </div>
              ) : (
                <RadioGroupField
                  label={t('kasl.privacyProvisions.field.legalBasis')}
                  help={t('kasl.privacyProvisions.field.legalBasis.help')}
                  moreHelp={t('kasl.privacyProvisions.field.legalBasis.help.more')}
                  basis={lawBasis(
                    'pipa',
                    t('kasl.privacyProvisions.field.legalBasis.help.basis.article'),
                    t('kasl.privacyProvisions.field.legalBasis.help.basis.summary'),
                  )}
                  required
                  name={`${name}-legal-basis`}
                  value={draft.basisItem}
                  error={errors.basisItem}
                  inputRef={bind('basisItem')}
                  onChange={set('basisItem')}
                  options={itemBases.map((view) => ({
                    value: String(view.item),
                    label: basisItemLabel(t, 'A18_2', view.item),
                  }))}
                />
              )}
              <TextAreaField
                label={t('kasl.privacyProvisions.field.legalBasisNote')}
                help={t('kasl.privacyProvisions.field.legalBasisNote.help')}
                basis={ledgerBasis}
                required={voluntary || (!warrant && item === 2)}
                rows={2}
                maxLength={500}
                value={draft.legalBasisNote}
                error={errors.legalBasisNote}
                inputRef={bind('legalBasisNote')}
                onChange={set('legalBasisNote')}
              />
            </>
          )}
          <TextAreaField
            label={t('kasl.privacyProvisions.field.items')}
            help={t('kasl.privacyProvisions.field.items.help')}
            basis={ledgerBasis}
            required
            rows={2}
            maxLength={500}
            value={draft.items}
            error={errors.items}
            inputRef={bind('items')}
            onChange={set('items')}
          />
          {provided && (
            <TextField
              label={t('kasl.privacyProvisions.field.providedOn')}
              width="sm"
              help={t('kasl.privacyProvisions.field.providedOn.help')}
              required
              type="date"
              autoComplete="off"
              max={today}
              value={draft.providedOn}
              error={errors.providedOn}
              inputRef={bind('providedOn')}
              onChange={set('providedOn')}
            />
          )}
          <FieldRow>
            <TextField
              label={t('kasl.privacyProvisions.field.periodNote')}
              help={t('kasl.privacyProvisions.field.periodNote.help')}
              autoComplete="off"
              maxLength={200}
              value={draft.periodNote}
              error={errors.periodNote}
              inputRef={bind('periodNote')}
              onChange={set('periodNote')}
            />
            <TextField
              label={t('kasl.privacyProvisions.field.form')}
              help={t('kasl.privacyProvisions.field.form.help')}
              autoComplete="off"
              maxLength={200}
              value={draft.form}
              error={errors.form}
              inputRef={bind('form')}
              onChange={set('form')}
            />
          </FieldRow>
          {provided && (
            <TextAreaField
              label={t('kasl.privacyProvisions.field.limitationRequest')}
              {...(warrant
                ? { help: t('kasl.privacyProvisions.field.limitationRequest.warrant') }
                : {
                    help: t('kasl.privacyProvisions.field.limitationRequest.help'),
                    basis: lawBasis(
                      'pipa',
                      t('kasl.privacyProvisions.field.limitationRequest.help.basis.article'),
                      t('kasl.privacyProvisions.field.limitationRequest.help.basis.summary'),
                    ),
                  })}
              required={!warrant && draft.useType === 'THIRD_PARTY'}
              rows={2}
              maxLength={500}
              value={draft.limitationRequest}
              error={errors.limitationRequest}
              inputRef={bind('limitationRequest')}
              onChange={set('limitationRequest')}
            />
          )}
          <ProvisionScopesEditor
            value={draft.scopes}
            onChange={setScopes}
            errors={scopeErrors}
            today={today}
            max={PROVISION_MAX_SCOPES}
            containerRef={bind('scopes')}
          />
          {provided && (
            <>
              <RadioGroupField
                label={t('kasl.privacyProvisions.field.visibility')}
                help={t('kasl.privacyProvisions.field.visibility.help')}
                moreHelp={t('kasl.privacyProvisions.field.visibility.help.more')}
                required
                name={`${name}-visibility`}
                value={draft.visibility}
                error={errors.visibility}
                inputRef={bind('visibility')}
                onChange={set('visibility')}
                options={PROVISION_VISIBILITIES.map((each) => ({
                  value: each,
                  label: t(`kasl.retention.visibility.${each}`),
                  help: t(`kasl.retention.visibility.${each}.help`),
                }))}
              />
              {draft.visibility === 'HIDDEN' && (
                <TextAreaField
                  label={t('kasl.privacyProvisions.field.hiddenBasis')}
                  help={t('kasl.privacyProvisions.field.hiddenBasis.help')}
                  required
                  rows={2}
                  maxLength={500}
                  value={draft.hiddenBasis}
                  error={errors.hiddenBasis}
                  inputRef={bind('hiddenBasis')}
                  onChange={set('hiddenBasis')}
                />
              )}
              <TextAreaField
                label={t('kasl.privacyProvisions.field.choiceReason')}
                help={t('kasl.retention.field.choiceReason.help')}
                required
                rows={2}
                maxLength={500}
                value={draft.choiceReason}
                error={errors.choiceReason}
                inputRef={bind('choiceReason')}
                onChange={set('choiceReason')}
              />
            </>
          )}
        </>
      )}
      {askReason && (
        <TextAreaField
          label={t('kasl.privacyProvisions.field.reason')}
          help={t('kasl.privacyProvisions.field.reason.help')}
          required
          rows={2}
          maxLength={500}
          value={draft.reason}
          error={errors.reason}
          inputRef={bind('reason')}
          onChange={set('reason')}
        />
      )}
      <div className="flex flex-wrap gap-2">
        <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
          {submitLabel}
        </Button>
        {cancelTo !== undefined && (
          <LinkButton to={cancelTo}>{t('kasl.confirm.cancel')}</LinkButton>
        )}
      </div>
      <ActionStatus state={status.state} />
    </AdminForm>
  );
}

/** 목록 항목의 회차가 대상 구역에 거는 규칙: 대상 종류, 동의 근거면 동의한 사람만, 기록 밖 사람 구역을 고를 수 있는지 */
function scopeRuleOf(recipient: ProvisionRecipient): ScopeRecipientRule {
  const consent = recipient.basisArticle === 'A17_1_1' && recipient.consentSource === 'MEMBER_ITEM';
  return { id: recipient.id, subjectType: recipient.subjectType, consent };
}

/**
 * 제공받는 자 목록의 회차: 쓰는 중인 목록 항목을 고르면 받는 자·목적·항목·근거가 읽기 전용으로 보이고,
 * 회차에서 받는 것은 제공한 날, 대상 구역, 주기·기간, 제공 형태, 약정한 보호 조치뿐이다.
 * 고칠 때는 그날 복사해 둔 값(행의 값)을 보인다: 목록을 뒤에 고쳐도 그날 준 것이 남는다.
 */
function RoundFields({
  draft,
  today,
  errors,
  bind,
  set,
  existing,
  recipients,
  recipientsFailed,
  recipient,
  scopes,
}: {
  draft: Draft;
  today: string;
  errors: Errors;
  bind: (field: Field) => (element: HTMLElement | null) => void;
  set: (field: TextFieldName) => (value: string) => void;
  existing: PrivacyProvision | undefined;
  recipients: readonly ProvisionRecipient[] | undefined;
  recipientsFailed: boolean;
  recipient: ProvisionRecipient | undefined;
  scopes: ReactNode;
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const day = useDay();
  // 쓰는 중인(끝나지 않은) 항목만 고른다. 고칠 때는 그 행의 항목이 끝났어도 그대로 둔다
  const active = (recipients ?? []).filter((each) => each.endedOn === null);
  const a18 =
    existing === undefined
      ? recipient?.basisArticle === 'A18_2'
      : existing.basisArticle === 'A18_2';
  return (
    <>
      {existing === undefined ? (
        <>
          {recipientsFailed && (
            <ErrorText>{t('kasl.privacyProvisions.round.recipientsFailed')}</ErrorText>
          )}
          {recipients !== undefined && active.length === 0 ? (
            <div data-kasl-provision-no-recipient="">
              <Notice tone="info" title={t('kasl.privacyProvisions.round.empty.title')}>
                <span className="block">{t('kasl.privacyProvisions.round.empty.body')}</span>
                <span className="mt-2 block">
                  <TextLink to={`${PROVISION_RECIPIENTS_PATH}/new`}>
                    {t('kasl.provisionRecipients.new')}
                  </TextLink>
                </span>
              </Notice>
              {errors.recipientId !== undefined && <ErrorText>{errors.recipientId}</ErrorText>}
            </div>
          ) : (
            <SelectField
              label={t('kasl.privacyProvisions.field.recipientId')}
              help={t('kasl.privacyProvisions.field.recipientId.help')}
              required
              width="lg"
              value={draft.recipientId}
              error={errors.recipientId}
              inputRef={bind('recipientId')}
              onChange={set('recipientId')}
              options={[
                { value: '', label: t('kasl.privacyProvisions.field.recipientId.choose') },
                ...active.map((each) => ({
                  value: String(each.id),
                  label: t('kasl.privacyProvisions.field.recipientId.option', {
                    name: each.name,
                    purpose: each.purpose,
                  }),
                })),
              ]}
            />
          )}
          {recipient !== undefined && <RecipientSummary recipient={recipient} />}
        </>
      ) : (
        <RoundSummary row={existing} />
      )}
      {(existing !== undefined || recipient !== undefined) && (
        <>
          <TextField
            label={t('kasl.privacyProvisions.field.providedOn')}
            width="sm"
            help={t('kasl.privacyProvisions.field.providedOn.round.help')}
            required
            type="date"
            autoComplete="off"
            max={today}
            {...(recipient === undefined ? {} : { min: recipient.startedOn })}
            value={draft.providedOn}
            error={errors.providedOn}
            inputRef={bind('providedOn')}
            onChange={set('providedOn')}
          />
          {recipient !== undefined && recipient.endedOn !== null && (
            <p className="text-text-muted">
              {t('kasl.privacyProvisions.round.period', {
                from: day(recipient.startedOn),
                to: day(recipient.endedOn),
              })}
            </p>
          )}
          <FieldRow>
            <TextField
              label={t('kasl.privacyProvisions.field.periodNote')}
              help={t('kasl.privacyProvisions.field.periodNote.help')}
              autoComplete="off"
              maxLength={200}
              value={draft.periodNote}
              error={errors.periodNote}
              inputRef={bind('periodNote')}
              onChange={set('periodNote')}
            />
            <TextField
              label={t('kasl.privacyProvisions.field.form')}
              help={t('kasl.privacyProvisions.field.form.help')}
              autoComplete="off"
              maxLength={200}
              value={draft.form}
              error={errors.form}
              inputRef={bind('form')}
              onChange={set('form')}
            />
          </FieldRow>
          {a18 ? (
            <TextAreaField
              label={t('kasl.privacyProvisions.field.limitationRequest')}
              help={t('kasl.privacyProvisions.field.limitationRequest.help')}
              basis={lawBasis(
                'pipa',
                t('kasl.privacyProvisions.field.limitationRequest.help.basis.article'),
                t('kasl.privacyProvisions.field.limitationRequest.help.basis.summary'),
              )}
              required
              rows={2}
              maxLength={500}
              value={draft.limitationRequest}
              error={errors.limitationRequest}
              inputRef={bind('limitationRequest')}
              onChange={set('limitationRequest')}
            />
          ) : (
            <TextAreaField
              label={t('kasl.privacyProvisions.field.safeguards')}
              help={t('kasl.privacyProvisions.field.safeguards.help')}
              rows={2}
              maxLength={500}
              value={draft.limitationRequest}
              error={errors.limitationRequest}
              inputRef={bind('limitationRequest')}
              onChange={set('limitationRequest')}
            />
          )}
          {scopes}
        </>
      )}
    </>
  );
}

/** 고른 목록 항목의 요약(읽기 전용): 받는 자, 목적, 항목, 근거, 제공 방식, 열람 표시 */
function RecipientSummary({ recipient }: { recipient: ProvisionRecipient }) {
  const t = useKaslAdminT();
  const continuous = recipient.delivery === 'CONTINUOUS';
  return (
    <div className="flex flex-col gap-3" data-kasl-provision-recipient-summary="">
      <SummaryList
        title={t('kasl.privacyProvisions.round.summary', { revision: recipient.revision })}
        rows={[
          [t('kasl.provisionRecipients.field.name'), recipient.name],
          [t('kasl.provisionRecipients.field.purpose'), recipient.purpose],
          [t('kasl.provisionRecipients.field.items'), recipient.items],
          [
            t('kasl.privacyProvisions.field.legalBasis'),
            basisLabel(t, recipient.basisArticle, recipient.basisItem),
          ],
          [
            t('kasl.provisionRecipients.field.delivery'),
            t(`kasl.provisionRecipients.delivery.${recipient.delivery}`),
          ],
          [
            t('kasl.privacyProvisions.field.visibility'),
            t(`kasl.retention.visibility.${recipient.visibility}`),
          ],
        ]}
      />
      {continuous && <Notice tone="info">{t('kasl.privacyProvisions.round.continuous')}</Notice>}
    </div>
  );
}

/** 고치는 회차의 요약: 그날 복사해 둔 값과 목록 항목의 버전, 그 항목으로 가는 링크 */
function RoundSummary({ row }: { row: PrivacyProvision }) {
  const t = useKaslAdminT();
  return (
    <div className="flex flex-col gap-2" data-kasl-provision-round-summary="">
      <SummaryList
        title={t('kasl.privacyProvisions.round.copied', { revision: row.recipientRevision ?? 0 })}
        rows={[
          [t('kasl.provisionRecipients.field.name'), row.recipientOrg],
          [t('kasl.provisionRecipients.field.purpose'), row.purpose],
          [t('kasl.provisionRecipients.field.items'), row.items],
          [
            t('kasl.privacyProvisions.field.legalBasis'),
            basisLabel(t, row.basisArticle, row.basisItem),
          ],
          [
            t('kasl.privacyProvisions.field.visibility'),
            row.visibility === null
              ? t('kasl.privacyProvisions.none')
              : t(`kasl.retention.visibility.${row.visibility}`),
          ],
        ]}
      />
      <p>
        {row.recipientId === null ? (
          t('kasl.privacyProvisions.round.recipientGone')
        ) : (
          <TextLink to={`${PROVISION_RECIPIENTS_PATH}/${String(row.recipientId)}`}>
            {t('kasl.privacyProvisions.round.recipientLink')}
          </TextLink>
        )}
      </p>
    </div>
  );
}

/** 읽기 전용 값 목록(제목과 `<dl>`) */
export function SummaryList({ title, rows }: { title: string; rows: readonly [string, string][] }) {
  return (
    <div className="border-line rounded-card border p-4">
      <p className="mb-2 font-bold">{title}</p>
      <dl className="flex flex-col gap-2">
        {rows.map(([label, value]) => (
          <div key={label} className="flex flex-col gap-0.5 sm:flex-row sm:gap-3">
            <dt className="text-text-muted shrink-0 sm:w-40">{label}</dt>
            <dd className="min-w-0 break-words whitespace-pre-line">{value}</dd>
          </div>
        ))}
      </dl>
    </div>
  );
}

/** 제공 기록 적기 */
export function PrivacyProvisionNewPage() {
  const t = useKaslAdminT();
  const { dutyBasis, ledgerBasis } = useProvisionBases();
  const api = useProvisionsApi();
  const notify = useNotify();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [today] = useState(() => isoDate(Date.now()));
  const profile = useProfile();
  // "이 기록으로 다음 회차 기록": 앞 회차의 칸을 복사해 채운다
  const [search] = useSearchParams();
  const nextOf = Number(search.get('next') ?? '');
  const fromSeries = Number.isSafeInteger(nextOf) && nextOf > 0;
  const next = useQuery({
    queryKey: apiKey(`${privacyProvisionUrl(nextOf)}/next`),
    queryFn: ({ signal }) => api.next(nextOf, signal),
    enabled: fromSeries && profile.data !== undefined,
    ...REAUTH_QUERY,
  });
  const back: ParentPage = {
    to: PRIVACY_PROVISIONS_PATH,
    label: t('kasl.privacyProvisions.title'),
  };

  if (profile.isPending || (fromSeries && next.isPending)) return <LoadingState />;
  if (isLoadFailed(profile) || (fromSeries && isLoadFailed(next))) {
    return (
      <LoadError
        title={t('kasl.privacyProvisions.new')}
        error={isLoadFailed(profile) ? profile.error : next.error}
        onRetry={() => void (isLoadFailed(profile) ? profile.refetch() : next.refetch())}
      />
    );
  }
  return (
    <>
      <PageHeader
        title={t('kasl.privacyProvisions.new')}
        description={t('kasl.privacyProvisions.duty')}
        descriptionBasis={dutyBasis}
        parent={back}
      />
      <HelpParagraph
        className="text-text-muted mb-4 max-w-3xl"
        subject={t('kasl.privacyProvisions.ledgerSubject')}
        basis={ledgerBasis}
      >
        {t('kasl.privacyProvisions.new.help')}
      </HelpParagraph>
      {fromSeries && (
        <div className="mb-6" data-kasl-provision-next="">
          <Notice tone="info" title={t('kasl.privacyProvisions.next.title', { id: nextOf })}>
            {t('kasl.privacyProvisions.next.body')}
          </Notice>
        </div>
      )}
      <ProvisionEditor
        // 다음 회차의 입력이 오면 칸을 새로 채운다
        key={fromSeries ? `next-${String(nextOf)}` : 'new'}
        profile={profile.data}
        initial={fromSeries && next.data !== undefined ? draftOfNext(next.data) : EMPTY}
        today={today}
        submitLabel={t('kasl.privacyProvisions.save.new')}
        onSubmit={async (draft, saved) => {
          const created = await api.create(toRequest(draft, 0));
          saved();
          queryClient.setQueryData(apiKey(privacyProvisionUrl(created.id)), created);
          await Promise.all([
            queryClient.invalidateQueries({ queryKey: [PRIVACY_PROVISIONS_URL] }),
            queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
            // 회차 목록은 회차마다 주소가 다르다: 모두 다시 읽는다
            queryClient.invalidateQueries({
              predicate: (query) => String(query.queryKey[0]).endsWith('/series'),
            }),
          ]);
          notify(t('kasl.privacyProvisions.saved.new', { id: created.id }), {
            keepOnNavigate: true,
          });
          await navigate(`${PRIVACY_PROVISIONS_PATH}/${created.id}`);
        }}
      />
    </>
  );
}

// ---- 상세 ----

/** 상세와 수정 화면에 그 기록과 설정이 오면 넘기는 것 */
interface LoadedProvision {
  row: PrivacyProvision;
  profile: ProvisionProfile;
  /** 그 기록의 조회 */
  query: UseQueryResult<PrivacyProvision>;
}

/** 제공 기록 상세: 적은 내용을 읽기 전용으로 보이고, 고치기는 따로 화면을 둔다 */
export function PrivacyProvisionDetailPage() {
  return (
    <ProvisionScreen>
      {(loaded) => (
        // 다른 기록이면 새로 시작한다
        <ProvisionDetail key={loaded.row.id} {...loaded} />
      )}
    </ProvisionScreen>
  );
}

/** 제공 기록 수정 */
export function PrivacyProvisionEditPage() {
  return (
    <ProvisionScreen>
      {(loaded) => (
        // 다른 기록이면 새로 시작한다. 버전이 바뀌어도 고치던 칸은 남긴다(`useHeldForms`)
        <ProvisionEdit key={loaded.row.id} {...loaded} />
      )}
    </ProvisionScreen>
  );
}

function ProvisionScreen({ children }: { children: (loaded: LoadedProvision) => ReactNode }) {
  const t = useKaslAdminT();
  const api = useProvisionsApi();
  const id = Number(useParams()['id']);
  const valid = Number.isInteger(id) && id > 0;
  const profile = useProfile();
  const detail = useQuery({
    queryKey: apiKey(privacyProvisionUrl(id)),
    queryFn: ({ signal }) => api.get(id, signal),
    enabled: valid && profile.data !== undefined,
    ...REAUTH_QUERY,
  });
  const back: ParentPage = {
    to: PRIVACY_PROVISIONS_PATH,
    label: t('kasl.privacyProvisions.title'),
  };
  // 회차 목록·받는 자 목록은 따로 온다. 늦게 온 것이 아래의 내용을 밀지 않게 모두 온 뒤 보인다.
  // 저장해 버전이 바뀌어 상세를 새로 만들어도 다시 감추지 않게 여기(상세 밖)에서 센다
  const settled = useFirstLoadsSettled(!profile.isPending && !detail.isPending, id);
  const areaRef = useRemountFocus<HTMLDivElement>(detail.data?.version, ADMIN_MAIN_ID);

  if (!valid || isApiError(detail.error, 'not-found')) {
    return (
      <>
        <PageHeader
          title={t('kasl.privacyProvisions.notFound.title')}
          description={t('kasl.privacyProvisions.notFound.body')}
        />
        <BackLink {...back} />
      </>
    );
  }
  if (isLoadFailed(profile) || isLoadFailed(detail)) {
    const error = isLoadFailed(profile) ? profile.error : detail.error;
    return (
      <LoadError
        title={t('kasl.privacyProvisions.detail.title')}
        error={error}
        onRetry={() => void (isLoadFailed(profile) ? profile.refetch() : detail.refetch())}
      />
    );
  }
  if (profile.isPending || detail.isPending) return <WhenSettled settled={false} />;
  return (
    <WhenSettled settled={settled}>
      <div ref={areaRef} className="contents">
        {children({ row: detail.data, profile: profile.data, query: detail })}
      </div>
    </WhenSettled>
  );
}

function useAcceptProvision() {
  const queryClient = useQueryClient();
  return async (updated: PrivacyProvision) => {
    queryClient.setQueryData(apiKey(privacyProvisionUrl(updated.id)), updated);
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: [PRIVACY_PROVISIONS_URL] }),
      queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
    ]);
  };
}

function ProvisionDetail({ row, query }: LoadedProvision) {
  const t = useKaslAdminT();
  const { dutyBasis } = useProvisionBases();
  const locale = useLocale();
  const accept = useAcceptProvision();
  const [today] = useState(() => isoDate(Date.now()));
  return (
    <>
      <PageHeader
        title={t('kasl.privacyProvisions.name', { id: row.id })}
        description={t('kasl.privacyProvisions.duty')}
        descriptionBasis={dutyBasis}
        parent={{ to: PRIVACY_PROVISIONS_PATH, label: t('kasl.privacyProvisions.title') }}
      />
      <p className="text-text-muted mb-4">
        {t('kasl.privacyProvisions.detail.created', {
          name: row.createdByName,
          at: formatDateTime(row.createdAt, locale),
        })}
        {row.updatedAt !== null &&
          ` ${t('kasl.privacyProvisions.detail.updated', {
            name: row.updatedByName ?? '',
            at: formatDateTime(row.updatedAt, locale),
          })}`}
      </p>
      {row.holdId !== null && (
        <div className="mb-6" data-kasl-provision-hold="">
          <Notice tone="info" title={t('kasl.privacyProvisions.hold.title')}>
            <span className="block">
              {t('kasl.privacyProvisions.hold.body', { id: row.holdId })}
            </span>
            <span className="mt-2 block">
              <TextLink to={retentionHoldPath(row.holdId)}>
                {t('kasl.privacyProvisions.hold.link')}
              </TextLink>
            </span>
          </Notice>
        </div>
      )}
      <RecordSection row={row} />
      <ScopesSection row={row} today={today} onRebuilt={accept} reload={() => query.refetch()} />
      <SeriesSection row={row} />
    </>
  );
}

/** 대장의 내용(읽기 전용)과 [수정]. 고치기 화면의 칸과 같은 이름·순서로 보인다 */
function RecordSection({ row }: { row: PrivacyProvision }) {
  const t = useKaslAdminT();
  const day = useDay();
  const none = t('kasl.privacyProvisions.none');
  const provided = row.status === 'PROVIDED';
  const round = row.recipientRevision !== null;
  const dayOf = (value: string | null) => (value === null ? none : day(value));
  const common: [string, string][] = [
    [t('kasl.privacyProvisions.field.periodNote'), row.periodNote ?? none],
    [t('kasl.privacyProvisions.field.form'), row.form ?? none],
  ];
  const hiddenBasis: [string, string][] =
    row.visibility === 'HIDDEN'
      ? [[t('kasl.privacyProvisions.field.hiddenBasis'), row.hiddenBasis ?? none]]
      : [];
  const rows: [string, string][] = round
    ? [
        [t('kasl.privacyProvisions.field.providedOn'), dayOf(row.providedOn)],
        ...common,
        [
          t(
            row.basisArticle === 'A18_2'
              ? 'kasl.privacyProvisions.field.limitationRequest'
              : 'kasl.privacyProvisions.field.safeguards',
          ),
          row.limitationRequest ?? none,
        ],
        ...hiddenBasis,
      ]
    : [
        [
          t('kasl.privacyProvisions.field.useType'),
          t(`kasl.privacyProvisions.useType.${row.useType}`),
        ],
        ...(row.requestType === null
          ? []
          : ([
              [
                t('kasl.privacyProvisions.field.requestType'),
                t(`kasl.privacyProvisions.requestType.${row.requestType}`),
              ],
              [t('kasl.privacyProvisions.field.requestedOn'), dayOf(row.requestedOn)],
              [t('kasl.privacyProvisions.field.requester'), row.requester ?? none],
            ] satisfies [string, string][])),
        [
          t('kasl.privacyProvisions.field.status'),
          t(`kasl.privacyProvisions.status.${row.status}`),
        ],
        [t('kasl.privacyProvisions.field.recipientOrg'), row.recipientOrg],
        [t('kasl.privacyProvisions.field.recipientContact'), row.recipientContact ?? none],
        [t('kasl.privacyProvisions.field.purpose'), row.purpose],
        [
          t('kasl.privacyProvisions.field.legalBasis'),
          basisLabel(t, row.basisArticle, row.basisItem),
        ],
        ...(provided
          ? ([
              [t('kasl.privacyProvisions.field.legalBasisNote'), row.legalBasisNote ?? none],
            ] satisfies [string, string][])
          : []),
        [t('kasl.privacyProvisions.field.items'), row.items],
        ...(provided
          ? ([[t('kasl.privacyProvisions.field.providedOn'), dayOf(row.providedOn)]] satisfies [
              string,
              string,
            ][])
          : []),
        ...common,
        ...(provided
          ? ([
              [t('kasl.privacyProvisions.field.limitationRequest'), row.limitationRequest ?? none],
              [
                t('kasl.privacyProvisions.field.visibility'),
                row.visibility === null ? none : t(`kasl.retention.visibility.${row.visibility}`),
              ],
              ...hiddenBasis,
              [t('kasl.privacyProvisions.field.choiceReason'), row.choiceReason ?? none],
            ] satisfies [string, string][])
          : []),
      ];
  return (
    <section aria-labelledby="kasl-provision-record" className="mb-8">
      <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
        <h2 id="kasl-provision-record" className="text-xl font-bold">
          {t('kasl.privacyProvisions.record.title')}
        </h2>
        <LinkButton to={`${PRIVACY_PROVISIONS_PATH}/${String(row.id)}/edit`}>
          {t('kasl.privacyProvisions.edit.action')}
        </LinkButton>
      </div>
      <div className="flex flex-col gap-4">
        {round && <RoundSummary row={row} />}
        <SummaryList
          title={t(
            round
              ? 'kasl.privacyProvisions.entry.RECIPIENT'
              : row.requestType === null
                ? 'kasl.privacyProvisions.entry.OTHER'
                : 'kasl.privacyProvisions.entry.REQUEST',
          )}
          rows={rows}
        />
      </div>
    </section>
  );
}

function ProvisionEdit({ row, profile, query }: LoadedProvision) {
  const t = useKaslAdminT();
  const { dutyBasis } = useProvisionBases();
  const api = useProvisionsApi();
  const notify = useNotify();
  const navigate = useNavigate();
  const accept = useAcceptProvision();
  const [today] = useState(() => isoDate(Date.now()));
  const forms = useHeldForms(row, (each) => each.version);
  const reloadLatest = useReloadLatest();
  const editForm = forms.form('edit');
  const detailPath = `${PRIVACY_PROVISIONS_PATH}/${String(row.id)}`;
  return (
    <>
      <PageHeader
        title={t('kasl.privacyProvisions.edit.page', { id: row.id })}
        description={t('kasl.privacyProvisions.duty')}
        descriptionBasis={dutyBasis}
        parent={{ to: detailPath, label: t('kasl.privacyProvisions.name', { id: row.id }) }}
      />
      {forms.stale && (
        <div className="mb-6">
          <ConflictNotice
            onReload={() => {
              reloadLatest(query, forms.discard);
            }}
          />
        </div>
      )}
      <ProvisionEditor
        key={editForm.key}
        profile={profile}
        initial={draftOf(editForm.data)}
        existing={editForm.data}
        onEdit={editForm.edit}
        today={today}
        askReason
        submitLabel={t('kasl.privacyProvisions.save.edit')}
        cancelTo={detailPath}
        onConflict={() => forms.conflict(() => query.refetch())}
        onSubmit={async (draft, saved) => {
          const updated = await api.update(row.id, toRequest(draft, editForm.data.version));
          saved();
          forms.done(editForm.data, updated, 'edit');
          await accept(updated);
          notify(t('kasl.privacyProvisions.saved.edit', { id: row.id }), { keepOnNavigate: true });
          await navigate(detailPath);
        }}
      />
    </>
  );
}

/** 상세의 대상 정보주체: 구역마다 방법, 종류, 인원("등록 때 N명 · 지금 M명"). 묶음은 [명단 다시 만들기] */
function ScopesSection({
  row,
  today,
  onRebuilt,
  reload,
}: {
  row: PrivacyProvision;
  today: string;
  onRebuilt: (updated: PrivacyProvision) => Promise<void>;
  reload: () => Promise<unknown>;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const status = useActionStatus();
  const [rebuilding, setRebuilding] = useState<ProvisionScope | null>(null);
  return (
    <section aria-labelledby="kasl-provision-scopes" className="mb-8">
      <h2 id="kasl-provision-scopes" className="mb-2 text-xl font-bold">
        {t('kasl.privacyProvisions.scope.title')}
      </h2>
      <p className="text-text-muted mb-3 max-w-3xl">
        {t('kasl.privacyProvisions.scope.detail.help')}
      </p>
      {row.scopes.length === 0 ? (
        <p>{t('kasl.privacyProvisions.scope.none')}</p>
      ) : (
        <div className="flex flex-col gap-3">
          {row.scopes.map((scope, index) => (
            <ProvisionScopeView
              key={scope.id}
              scope={scope}
              index={index}
              actions={
                scope.method === 'GROUP' ? (
                  <div>
                    <Button
                      onClick={() => {
                        status.reset();
                        setRebuilding(scope);
                      }}
                    >
                      {t('kasl.privacyProvisions.rebuild.action', { n: index + 1 })}
                    </Button>
                  </div>
                ) : undefined
              }
            />
          ))}
        </div>
      )}
      <ActionStatus className="mt-3" state={status.state} />
      {rebuilding !== null && (
        <RebuildDialog
          row={row}
          scope={rebuilding}
          today={today}
          onClose={() => {
            setRebuilding(null);
          }}
          onDone={async (updated, count) => {
            setRebuilding(null);
            await onRebuilt(updated);
            status.finish(
              t('kasl.privacyProvisions.rebuild.done', { count: formatNumber(count, locale) }),
            );
          }}
          reload={reload}
        />
      )}
    </section>
  );
}

/**
 * 묶음 구역의 명단 다시 만들기: 같은 조건이나 새 조건과 새 기준일로 인원을 미리 보고 확인한 뒤 사유와 함께 보낸다.
 * 다시 만들기 전과 뒤의 인원이 감사 로그에 남는다
 */
function RebuildDialog({
  row,
  scope,
  today,
  onClose,
  onDone,
  reload,
}: {
  row: PrivacyProvision;
  scope: ProvisionScope;
  today: string;
  onClose: () => void;
  /** 다시 만들었다. `count`는 지금 명단의 인원 */
  onDone: (updated: PrivacyProvision, count: number) => Promise<void>;
  reload: () => Promise<unknown>;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useProvisionsApi();
  const showFailure = useShowFailure();
  const formId = useId();
  const { kinds } = useDataSubjectKinds('provisions', undefined);
  const kind = kinds.find((each) => each.type === scope.subjectType && each.canGroup);
  const [group, setGroup] = useState<DataSubjectGroupValue>({
    condition: { ...scope.condition },
    asOf: '',
  });
  const [preview, setPreview] = useState<DataSubjectGroupPreview | null>(null);
  const [confirmed, setConfirmed] = useState(false);
  const [reason, setReason] = useState('');
  const watched = { asOf: group, confirm: confirmed, reason };
  const [errors, setErrors] = useFieldErrors<{ asOf?: string; confirm?: string; reason?: string }>(
    watched,
  );
  const [busy, setBusy] = useState(false);
  const confirmRef = useRef<HTMLInputElement>(null);
  const previewRef = useRef<HTMLButtonElement>(null);
  const reasonRef = useRef<HTMLTextAreaElement>(null);
  const previewNeededId = `${formId}-preview-needed`;
  const focusAfterRender = useFocusAfterRender();

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: typeof errors = {};
    if (group.asOf === '') found.asOf = t('kasl.dataSubjects.group.asOf.required');
    else if (preview === null || !confirmed) {
      found.confirm = t('kasl.privacyProvisions.scope.confirm.required');
    }
    if (reason.trim() === '') found.reason = t('kasl.privacyProvisions.field.reason.required');
    setErrors(found);
    if (Object.keys(found).length > 0 || preview === null) {
      // 아직 미리 보지 않았으면 [인원 미리 보기]로 간다(Enter로 바로 미리 본다), 미리 봤으면 확인 체크박스로
      const target =
        found.confirm === undefined
          ? reasonRef.current
          : preview === null
            ? previewRef.current
            : confirmRef.current;
      if (found.asOf === undefined && target !== null) focusByCode(target);
      return;
    }
    setBusy(true);
    api
      .rebuild(row.id, scope.id, {
        condition: group.condition,
        asOf: group.asOf,
        confirmedCount: preview.count,
        reason: reason.trim(),
        version: row.version,
      })
      .then(
        async (updated) => {
          await onDone(
            updated,
            updated.scopes.find((each) => each.id === scope.id)?.countNow ?? preview.count,
          );
        },
        async (error: unknown) => {
          if (hasProblemCode(error, ProblemCode.groupCountChanged)) {
            setPreview(null);
            setConfirmed(false);
            setErrors(
              { confirm: t('kasl.privacyProvisions.scope.countChanged') },
              { ...watched, confirm: false },
            );
            if (previewRef.current !== null) focusByCode(previewRef.current);
            return;
          }
          const fields = fieldErrorsFromApi<{
            asOf: string;
            condition: string;
            confirmedCount: string;
            reason: string;
          }>(error);
          const fromServer: typeof errors = {};
          // 조건의 오류는 기준일 칸 아래에 보인다(조건 칸은 종류가 그린다)
          const asOf = fields?.asOf ?? fields?.condition;
          if (asOf !== undefined) fromServer.asOf = asOf;
          if (fields?.confirmedCount !== undefined) fromServer.confirm = fields.confirmedCount;
          if (fields?.reason !== undefined) fromServer.reason = fields.reason;
          // 칸이 없는 오류는 아래에서 알린다: 삼키면 눌러도 아무 일이 없는 것처럼 보인다
          if (Object.keys(fromServer).length > 0) {
            setErrors(fromServer);
            const form = document.getElementById(formId);
            focusAfterRender(
              () => form?.querySelector<HTMLElement>('[aria-invalid="true"]') ?? null,
            );
            return;
          }
          const reloaded = isConflict(error);
          let kept = false;
          if (reloaded) {
            onClose();
            kept = (await reload().catch(() => undefined)) === 'kept';
            await reloadedResultsShown();
          }
          showFailure(error, { reloaded, kept });
        },
      )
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
      title={t('kasl.privacyProvisions.rebuild.title')}
      description={t('kasl.privacyProvisions.rebuild.help', {
        summary: scope.conditionSummary ?? '',
      })}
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
            {t('kasl.privacyProvisions.rebuild.submit')}
          </Button>
        </>
      }
    >
      <form id={formId} noValidate onSubmit={submit} className="flex flex-col gap-4">
        {kind === undefined ? (
          <p>{t('kasl.privacyProvisions.rebuild.noKind')}</p>
        ) : (
          <DataSubjectGroupFields
            context="provisions"
            kind={kind}
            value={group}
            today={today}
            asOfError={errors.asOf}
            previewNeededBy={
              preview === null && errors.confirm !== undefined ? previewNeededId : undefined
            }
            previewRef={previewRef}
            onChange={setGroup}
            onPreviewed={(next) => {
              setPreview(next);
              setConfirmed(false);
            }}
          />
        )}
        {preview === null ? (
          errors.confirm !== undefined && (
            <ErrorText id={previewNeededId}>{errors.confirm}</ErrorText>
          )
        ) : (
          <CheckboxField
            label={t('kasl.privacyProvisions.scope.confirm', {
              count: formatNumber(preview.count, locale),
            })}
            help={t('kasl.privacyProvisions.scope.confirm.help', { summary: preview.summary })}
            required
            value={confirmed}
            error={errors.confirm}
            inputRef={confirmRef}
            onChange={setConfirmed}
          />
        )}
        <TextAreaField
          label={t('kasl.privacyProvisions.field.reason')}
          help={t('kasl.privacyProvisions.rebuild.reason.help')}
          required
          rows={2}
          maxLength={500}
          autoComplete="off"
          value={reason}
          error={errors.reason}
          inputRef={reasonRef}
          onChange={setReason}
        />
      </form>
    </AdminDialog>
  );
}

/** 정기 제공의 회차: 같은 제공의 회차 목록과 [이 기록으로 다음 회차 기록] */
function SeriesSection({ row }: { row: PrivacyProvision }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useProvisionsApi();
  const series = useQuery({
    queryKey: apiKey(`${privacyProvisionUrl(row.id)}/series`),
    queryFn: ({ signal }) => api.series(row.id, signal),
    ...REAUTH_QUERY,
  });
  const items = series.data?.items ?? [];
  return (
    <section aria-labelledby="kasl-provision-series" className="mb-8">
      <h2 id="kasl-provision-series" className="mb-2 text-xl font-bold">
        {t('kasl.privacyProvisions.series.title')}
      </h2>
      <p className="text-text-muted mb-3 max-w-3xl">{t('kasl.privacyProvisions.series.help')}</p>
      {items.length > 1 && (
        <ol
          aria-label={t('kasl.privacyProvisions.series.list')}
          className="mb-3 flex list-decimal flex-col gap-1 ps-6"
          data-kasl-provision-series=""
        >
          {items.map((item) => {
            const name = t('kasl.privacyProvisions.series.item', {
              id: item.id,
              on:
                item.providedOn === null
                  ? t('kasl.privacyProvisions.none')
                  : formatDate(`${item.providedOn}T00:00:00+09:00`, locale),
            });
            return (
              <li key={item.id}>
                {item.id === row.id ? (
                  <span aria-current="page" className="font-bold">
                    {`${name} ${t('kasl.privacyProvisions.series.current')}`}
                  </span>
                ) : (
                  <TextLink to={`${PRIVACY_PROVISIONS_PATH}/${String(item.id)}`}>{name}</TextLink>
                )}
              </li>
            );
          })}
        </ol>
      )}
      <LinkButton to={`${PRIVACY_PROVISIONS_PATH}/new?next=${String(row.id)}`}>
        {t('kasl.privacyProvisions.next.action')}
      </LinkButton>
    </section>
  );
}
