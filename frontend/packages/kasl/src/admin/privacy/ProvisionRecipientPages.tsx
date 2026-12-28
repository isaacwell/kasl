import { ADMIN_MAIN_ID } from '../AdminLayout.tsx';
import { type UseQueryResult, useQuery, useQueryClient } from '@tanstack/react-query';
import { useShowFailure } from '../Failure.tsx';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { type ReactNode, type SyntheticEvent, useId, useRef, useState } from 'react';
import { Navigate, useNavigate, useParams } from 'react-router';
import { isApiError, isConflict } from '../../api/errors.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { ConflictNotice, useReloadLatest } from '../content/edit.tsx';
import { useHeldForms } from '../held-forms.ts';
import { focusByCode, useFocusAfterRender, useRemountFocus } from '../../headless/a11y/focus.tsx';
import { formatDateTime, formatNumber, isoDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { HelpParagraph } from '../../ui/form.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { AdminDialog, useCloseGuard } from '../AdminDialog.tsx';
import {
  AdminForm,
  CheckboxField,
  FieldRow,
  RadioGroupField,
  TextAreaField,
  TextField,
  useFormGuard,
} from '../AdminForm.tsx';
import { Button, LinkButton, TextLink } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { reloadedResultsShown } from '../manage/actions.ts';
import { REAUTH_QUERY } from '../manage/manage-api.ts';
import { type KaslAdminPlainKey, useKaslAdminT } from '../messages/index.ts';
import { Notice, useNotify } from '../Notice.tsx';
import { BackLink, LoadingState, PageHeader, type ParentPage, WhenSettled } from '../parts.tsx';
import { REVIEW_ALERTS_URL } from '../review/review-api.ts';
import { policyQuestionsPath } from '../site/site-api.ts';
import { useDataSubjectKinds } from './DataSubjectPicker.tsx';
import { LoadError, SummaryList, useDay, useProfile } from './PrivacyProvisionPages.tsx';
import {
  JUDGEMENT_FIELDS,
  ProvisionTabs,
  basisItemLabel,
  basisLabel,
  itemsOf,
  judgementLabel,
  unselectableReason,
} from './ProvisionParts.tsx';
import { type FieldValues, useFieldErrors } from './field-errors.ts';
import {
  PRIVACY_PROVISIONS_URL,
  PROVISION_RECIPIENTS_PATH,
  PROVISION_RECIPIENTS_URL,
  type ProvisionBasisView,
  type ProvisionProfile,
  type ProvisionRecipient,
  type RecipientConsentSource,
  type RecipientDelivery,
  type RecipientRequest,
  provisionRecipientUrl,
  useProvisionsApi,
} from './provisions-api.ts';

/*
 * 제공받는 자 목록 (`/privacy-provisions/recipients`, 최고관리자 전용 + 재인증).
 *
 * 정기적으로 또는 약정에 따라 다른 곳에 개인정보를 주는 것을 한 번 적어 두면, 처리방침의 "개인정보의 제3자 제공" 절, 회원의 동의 항목,
 * 본인 열람, 대장의 회차가 함께 읽는다. 제17조 제공(동의, 수집 목적 범위, 추가적인 제공)은 여기서만 적는다.
 * - 위탁이 아닌지 먼저 확인받는다(필수 체크). 근거·동의를 받는 곳·대상 종류·제공 방식·국외·열람 표시는 기본값 없이 고른다.
 * - 조문·동의를 받는 곳·대상 종류는 고칠 수 없다(끝내고 새로 적는다). 끝낸 항목은 고칠 수 없다. 지우지 않고 끝낸 날만 둔다.
 * - 법이 정하지 않은 것(제공 방식, 근거를 고른 사유)은 화면의 필수 선택과 사유로 받는다.
 */

/** 목록에서 적는 근거 조문(영장은 대장에서만) */
const ARTICLES = ['A17_1_1', 'A17_1_2', 'A17_4', 'A18_2'] as const;
type Article = (typeof ARTICLES)[number];
const CONSENT_SOURCES: readonly RecipientConsentSource[] = ['MEMBER_ITEM', 'OUTSIDE'];
const DELIVERIES: readonly RecipientDelivery[] = ['PER_ROUND', 'CONTINUOUS'];
const VISIBILITIES = ['SHOWN', 'HIDDEN'] as const;
/** 대상 종류 가운데 사이트 기록 밖의 사람(서버에는 null로 보낸다) */
const UNLISTED = 'UNLISTED';

interface Draft {
  thirdPartyConfirmed: boolean;
  name: string;
  contact: string;
  purpose: string;
  items: string;
  recipientRetention: string;
  basisArticle: string;
  basisItem: string;
  legalBasisNote: string;
  judgement: Readonly<Record<string, string>>;
  basisReason: string;
  consentSource: string;
  consentOutsideNote: string;
  /** 동의 거부에 따른 불이익: `NONE` 없음, `EXISTS` 있음(내용 필수) */
  refusal: string;
  refusalDisadvantage: string;
  subjectType: string;
  delivery: string;
  deliveryReason: string;
  /** 국외 제공: `YES`·`NO` */
  overseas: string;
  visibility: string;
  hiddenBasis: string;
  startedOn: string;
  reason: string;
}

type TextName = Exclude<keyof Draft, 'thirdPartyConfirmed' | 'judgement'>;

/** 오류를 붙이는 칸의 순서(화면의 순서). 판단 글은 `basisJudgement.<칸>` */
const ORDER = [
  'thirdPartyConfirmed',
  'name',
  'contact',
  'purpose',
  'items',
  'recipientRetention',
  'basisArticle',
  'consentSource',
  'consentOutsideNote',
  'refusalDisadvantageExists',
  'refusalDisadvantage',
  'basisItem',
  'legalBasisNote',
  ...Object.keys(JUDGEMENT_FIELDS).map((name) => `basisJudgement.${name}`),
  'basisReason',
  'subjectType',
  'delivery',
  'deliveryReason',
  'overseas',
  'visibility',
  'hiddenBasis',
  'startedOn',
  'reason',
];
type Errors = Partial<Record<string, string>>;

const EMPTY: Draft = {
  thirdPartyConfirmed: false,
  name: '',
  contact: '',
  purpose: '',
  items: '',
  recipientRetention: '',
  basisArticle: '',
  basisItem: '',
  legalBasisNote: '',
  judgement: {},
  basisReason: '',
  consentSource: '',
  consentOutsideNote: '',
  refusal: '',
  refusalDisadvantage: '',
  subjectType: '',
  delivery: '',
  deliveryReason: '',
  overseas: '',
  visibility: '',
  hiddenBasis: '',
  startedOn: '',
  reason: '',
};

function draftOf(recipient: ProvisionRecipient): Draft {
  return {
    thirdPartyConfirmed: true,
    name: recipient.name,
    contact: recipient.contact ?? '',
    purpose: recipient.purpose,
    items: recipient.items,
    recipientRetention: recipient.recipientRetention ?? '',
    basisArticle: recipient.basisArticle,
    basisItem: recipient.basisItem === null ? '' : String(recipient.basisItem),
    legalBasisNote: recipient.legalBasisNote ?? '',
    judgement: { ...recipient.basisJudgement },
    basisReason: recipient.basisReason,
    consentSource: recipient.consentSource ?? '',
    consentOutsideNote: recipient.consentOutsideNote ?? '',
    refusal:
      recipient.basisArticle !== 'A17_1_1'
        ? ''
        : recipient.refusalDisadvantage === null
          ? 'NONE'
          : 'EXISTS',
    refusalDisadvantage: recipient.refusalDisadvantage ?? '',
    subjectType: recipient.subjectType ?? UNLISTED,
    delivery: recipient.delivery,
    deliveryReason: recipient.deliveryReason,
    overseas: recipient.overseas ? 'YES' : 'NO',
    visibility: recipient.visibility,
    hiddenBasis: recipient.hiddenBasis ?? '',
    startedOn: recipient.startedOn,
    reason: '',
  };
}

const pick = <Value extends string>(values: readonly Value[], value: string): Value | undefined =>
  values.find((each) => each === value);
const text = (value: string): string | null => (value.trim() === '' ? null : value.trim());

/** 고른 조문과 호에 맞는 프로필의 줄(호가 없는 조문은 그 조문의 줄) */
function viewOf(
  bases: readonly ProvisionBasisView[],
  article: Article | undefined,
  item: string,
): ProvisionBasisView | undefined {
  if (article === undefined) return undefined;
  return bases.find(
    (view) =>
      view.article === article && (view.item === null ? item === '' : String(view.item) === item),
  );
}

function toRequest(draft: Draft, profile: ProvisionProfile, version: number): RecipientRequest {
  const article = pick(ARTICLES, draft.basisArticle);
  const view = viewOf(profile.bases, article, draft.basisItem);
  const consent = article === 'A17_1_1';
  const visibility = pick(VISIBILITIES, draft.visibility);
  const judgement = Object.fromEntries(
    (view?.judgementFields ?? []).map((name) => [name, (draft.judgement[name] ?? '').trim()]),
  );
  return {
    thirdPartyConfirmed: draft.thirdPartyConfirmed,
    name: text(draft.name),
    contact: text(draft.contact),
    purpose: text(draft.purpose),
    items: text(draft.items),
    recipientRetention: text(draft.recipientRetention),
    basisArticle: article ?? null,
    basisItem: draft.basisItem === '' ? null : Number(draft.basisItem),
    legalBasisNote: view?.noteRequired === true ? text(draft.legalBasisNote) : null,
    basisJudgement: judgement,
    basisReason: text(draft.basisReason),
    consentSource: consent ? (pick(CONSENT_SOURCES, draft.consentSource) ?? null) : null,
    consentOutsideNote:
      consent && draft.consentSource === 'OUTSIDE' ? text(draft.consentOutsideNote) : null,
    refusalDisadvantageExists: consent && draft.refusal !== '' ? draft.refusal === 'EXISTS' : null,
    refusalDisadvantage:
      consent && draft.refusal === 'EXISTS' ? text(draft.refusalDisadvantage) : null,
    subjectType:
      draft.subjectType === '' || draft.subjectType === UNLISTED ? null : draft.subjectType,
    delivery: pick(DELIVERIES, draft.delivery) ?? null,
    deliveryReason: text(draft.deliveryReason),
    overseas: draft.overseas === '' ? null : draft.overseas === 'YES',
    visibility: visibility ?? null,
    hiddenBasis: visibility === 'HIDDEN' ? text(draft.hiddenBasis) : null,
    startedOn: text(draft.startedOn),
    reason: text(draft.reason),
    version,
  };
}

function validate(
  draft: Draft,
  profile: ProvisionProfile,
  creating: boolean,
  t: ReturnType<typeof useKaslAdminT>,
): Errors {
  const found: Errors = {};
  const choose = t('kasl.privacyProvisions.choice.required');
  const required = (name: TextName, key: KaslAdminPlainKey) => {
    if (text(draft[name]) === null) found[name] = t(key);
  };
  if (creating && !draft.thirdPartyConfirmed) {
    found['thirdPartyConfirmed'] = t('kasl.provisionRecipients.field.thirdParty.required');
  }
  required('name', 'kasl.provisionRecipients.field.name.required');
  required('purpose', 'kasl.provisionRecipients.field.purpose.required');
  required('items', 'kasl.provisionRecipients.field.items.required');
  const article = pick(ARTICLES, draft.basisArticle);
  if (article === undefined) found['basisArticle'] = choose;
  if (article === 'A17_1_1') {
    required('contact', 'kasl.provisionRecipients.field.contact.required');
    required('recipientRetention', 'kasl.provisionRecipients.field.recipientRetention.required');
    if (pick(CONSENT_SOURCES, draft.consentSource) === undefined) found['consentSource'] = choose;
    if (draft.consentSource === 'OUTSIDE') {
      required('consentOutsideNote', 'kasl.provisionRecipients.field.consentOutsideNote.required');
    }
    if (draft.refusal === '') found['refusalDisadvantageExists'] = choose;
    if (draft.refusal === 'EXISTS') {
      required(
        'refusalDisadvantage',
        'kasl.provisionRecipients.field.refusalDisadvantage.required',
      );
    }
    if (
      draft.consentSource === 'MEMBER_ITEM' &&
      draft.subjectType !== '' &&
      !profile.consentKinds.includes(draft.subjectType)
    ) {
      found['subjectType'] = t('kasl.provisionRecipients.field.subjectType.consent');
    }
  }
  if (article === 'A17_1_2' || article === 'A18_2') {
    const view = viewOf(profile.bases, article, draft.basisItem);
    if (view === undefined || !view.selectable) {
      found['basisItem'] = t('kasl.provisionRecipients.field.basisItem.required');
    }
  }
  const view = viewOf(profile.bases, article, draft.basisItem);
  if (view?.noteRequired === true) {
    required('legalBasisNote', 'kasl.privacyProvisions.field.legalBasisNote.required');
  }
  for (const name of view?.judgementFields ?? []) {
    if ((draft.judgement[name] ?? '').trim() === '') {
      found[`basisJudgement.${name}`] = t('kasl.provisionRecipients.judgement.required', {
        field: judgementLabel(t, name),
      });
    }
  }
  required('basisReason', 'kasl.provisionRecipients.field.basisReason.required');
  if (draft.subjectType === '') found['subjectType'] = choose;
  if (pick(DELIVERIES, draft.delivery) === undefined) found['delivery'] = choose;
  required('deliveryReason', 'kasl.provisionRecipients.field.deliveryReason.required');
  if (draft.overseas === '') found['overseas'] = choose;
  if (pick(VISIBILITIES, draft.visibility) === undefined) found['visibility'] = choose;
  if (draft.visibility === 'HIDDEN') {
    required('hiddenBasis', 'kasl.privacyProvisions.field.hiddenBasis.required');
  }
  if (draft.startedOn === '') {
    found['startedOn'] = t('kasl.provisionRecipients.field.startedOn.required');
  }
  if (!creating) required('reason', 'kasl.privacyProvisions.field.reason.required');
  return found;
}

/** 오류가 붙은 뒤 바뀌었는지 볼 값. 근거나 다른 선택에 따라 필수인지가 달라지는 칸은 그 선택과 함께 본다 */
function watchedOf(draft: Draft): FieldValues<Errors> {
  const { judgement, refusal, ...rest } = draft;
  const article = draft.basisArticle;
  return {
    ...rest,
    contact: `${article} ${draft.contact}`,
    recipientRetention: `${article} ${draft.recipientRetention}`,
    consentSource: `${article} ${draft.consentSource}`,
    consentOutsideNote: `${article} ${draft.consentSource} ${draft.consentOutsideNote}`,
    refusalDisadvantageExists: `${article} ${refusal}`,
    refusalDisadvantage: `${article} ${refusal} ${draft.refusalDisadvantage}`,
    basisItem: `${article} ${draft.basisItem}`,
    legalBasisNote: `${article} ${draft.basisItem} ${draft.legalBasisNote}`,
    ...Object.fromEntries(
      Object.entries(judgement).map(([name, value]) => [`basisJudgement.${name}`, value]),
    ),
    subjectType: `${article} ${draft.consentSource} ${draft.subjectType}`,
    hiddenBasis: `${draft.visibility} ${draft.hiddenBasis}`,
  };
}

/** 첫 오류 칸으로 초점을 옮기는 도우미. 칸의 순서대로 본다 */
function useFieldFocus(values: FieldValues<Errors>) {
  const [refs] = useState(() => new Map<string, HTMLElement | null>());
  const [errors, setErrors] = useFieldErrors<Errors>(values);
  const bind = (field: string) => (element: HTMLElement | null) => {
    refs.set(field, element);
  };
  const show = (found: Errors) => {
    setErrors(found);
    const first = ORDER.find((field) => found[field] !== undefined);
    const target = first === undefined ? null : (refs.get(first) ?? null);
    if (target !== null) focusByCode(target);
  };
  return { errors, bind, show };
}

/** 대상 종류의 이름: 등록된 종류의 이름, 없으면 사이트 기록 밖의 사람 */
function subjectTypeLabel(
  t: ReturnType<typeof useKaslAdminT>,
  kindName: (type: string) => string,
  type: string | null,
): string {
  if (type === null) return t('kasl.provisionRecipients.subjectType.UNLISTED');
  return kindName(type);
}

/** 이 화면의 머리말 설명과 근거(목록이 처리방침의 제3자 제공 절의 원천이다) */
function useRecipientsBasis() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  return lawBasis(
    'pipa',
    t('kasl.provisionRecipients.description.basis.article'),
    t('kasl.provisionRecipients.description.basis.summary'),
  );
}

function useRecipients() {
  const api = useProvisionsApi();
  return useQuery({
    queryKey: apiKey(PROVISION_RECIPIENTS_URL),
    queryFn: ({ signal }) => api.recipients(signal),
    ...REAUTH_QUERY,
  });
}

// ---- 목록 ----

/** 제공받는 자 목록 */
export function ProvisionRecipientListPage() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const day = useDay();
  const basis = useRecipientsBasis();
  const { kindName, settled } = useDataSubjectKinds('provisions', undefined);
  const list = useRecipients();
  const title = t('kasl.provisionRecipients.title');
  if (list.isPending || !settled) return <LoadingState />;
  if (list.isError) {
    return <LoadError title={title} error={list.error} onRetry={() => void list.refetch()} />;
  }
  return (
    <>
      <PageHeader
        title={title}
        description={t('kasl.provisionRecipients.description')}
        descriptionMore={t('kasl.provisionRecipients.description.more')}
        descriptionBasis={basis}
        actions={
          <LinkButton to={`${PROVISION_RECIPIENTS_PATH}/new`} variant="primary">
            {t('kasl.provisionRecipients.new')}
          </LinkButton>
        }
      />
      <ProvisionTabs />
      <DataTable
        caption={t('kasl.provisionRecipients.list.caption')}
        summary={t('kasl.provisionRecipients.list.summary', { total: list.data.length })}
        empty={t('kasl.provisionRecipients.list.empty')}
        columns={[
          {
            id: 'name',
            header: t('kasl.provisionRecipients.field.name'),
            rowHeader: true,
            cell: (row) => (
              <TextLink to={`${PROVISION_RECIPIENTS_PATH}/${String(row.id)}`}>{row.name}</TextLink>
            ),
          },
          {
            id: 'basis',
            header: t('kasl.privacyProvisions.field.legalBasis'),
            cell: (row) => basisLabel(t, row.basisArticle, row.basisItem),
          },
          {
            id: 'delivery',
            header: t('kasl.provisionRecipients.field.delivery'),
            cell: (row) => t(`kasl.provisionRecipients.delivery.${row.delivery}`),
          },
          {
            id: 'subjects',
            header: t('kasl.provisionRecipients.field.subjectType'),
            cell: (row) => subjectTypeLabel(t, kindName, row.subjectType),
          },
          {
            id: 'period',
            header: t('kasl.provisionRecipients.column.period'),
            cell: (row) =>
              row.endedOn === null
                ? t('kasl.provisionRecipients.period.active', { from: day(row.startedOn) })
                : t('kasl.provisionRecipients.period.ended', {
                    from: day(row.startedOn),
                    to: day(row.endedOn),
                  }),
          },
          {
            id: 'rounds',
            nowrap: true,
            header: t('kasl.provisionRecipients.column.rounds'),
            cell: (row) =>
              t('kasl.provisionRecipients.rounds', { count: formatNumber(row.roundCount, locale) }),
          },
          {
            id: 'revision',
            nowrap: true,
            header: t('kasl.provisionRecipients.column.revision'),
            cell: (row) => t('kasl.provisionRecipients.revision', { revision: row.revision }),
          },
        ]}
        rows={list.data}
        getRowId={(row) => String(row.id)}
        getRowName={(row) => row.name}
      />
    </>
  );
}

// ---- 적기 ----

/** 제공받는 자 등록 */
export function ProvisionRecipientNewPage() {
  const t = useKaslAdminT();
  const api = useProvisionsApi();
  const notify = useNotify();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const basis = useRecipientsBasis();
  const profile = useProfile();
  const title = t('kasl.provisionRecipients.new');
  const back: ParentPage = {
    to: PROVISION_RECIPIENTS_PATH,
    label: t('kasl.provisionRecipients.title'),
  };
  // 정보주체 기록 종류가 늦게 오면 라디오 선택지가 늘어 아래의 제공 방식 라디오와 [저장]을 민다: 첫 응답이 모두 온 뒤 한 번에
  // 보인다
  const settled = useFirstLoadsSettled(!profile.isPending);
  if (profile.isPending) return <WhenSettled settled={false} />;
  if (isLoadFailed(profile)) {
    return <LoadError title={title} error={profile.error} onRetry={() => void profile.refetch()} />;
  }
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={title}
        description={t('kasl.provisionRecipients.description')}
        descriptionMore={t('kasl.provisionRecipients.description.more')}
        descriptionBasis={basis}
        parent={back}
      />
      <RecipientEditor
        profile={profile.data}
        initial={EMPTY}
        submitLabel={t('kasl.provisionRecipients.save.new')}
        onSubmit={async (request, saved) => {
          const created = await api.registerRecipient(request);
          saved();
          queryClient.setQueryData(apiKey(provisionRecipientUrl(created.id)), created);
          await Promise.all([
            queryClient.invalidateQueries({ queryKey: [PROVISION_RECIPIENTS_URL] }),
            queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
          ]);
          notify(t('kasl.provisionRecipients.saved.new', { name: created.name }), {
            keepOnNavigate: true,
          });
          await navigate(`${PROVISION_RECIPIENTS_PATH}/${String(created.id)}`);
        }}
      />
    </WhenSettled>
  );
}

interface EditorProps {
  profile: ProvisionProfile;
  initial: Draft;
  submitLabel: string;
  /** 보낸다. 실패하면 던진다. `saved`는 저장한 뒤 다른 화면으로 옮기기 전에 부른다(나가기 확인을 끈다) */
  onSubmit: (request: RecipientRequest, saved: () => void) => Promise<void>;
  /** 고치기: 고치는 항목. 조문·동의를 받는 곳·대상 종류는 잠기고 사유를 꼭 받는다 */
  existing?: ProvisionRecipient;
  /** 버전이 맞지 않을 때 다시 불러온다. `'kept'`면 고치던 칸을 그대로 두었다 */
  onConflict?: () => Promise<unknown>;
  /** 칸을 고쳤다 */
  onEdit?: () => void;
  /** 고치기: [취소]가 돌아갈 상세 화면 */
  cancelTo?: string;
}

/** 목록 항목의 칸. 등록과 고치기가 함께 쓴다 */
function RecipientEditor({
  profile,
  initial,
  submitLabel,
  onSubmit,
  existing,
  onConflict,
  onEdit,
  cancelTo,
}: EditorProps) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const name = useId();
  const { kinds, kindName } = useDataSubjectKinds('provisions', undefined);
  const guard = useFormGuard();
  const [draft, setDraft] = useState<Draft>(initial);
  const [busy, setBusy] = useState(false);
  const status = useActionStatus();
  const { errors, bind, show } = useFieldFocus(watchedOf(draft));
  const creating = existing === undefined;
  const set = (field: TextName) => (value: string) => {
    setDraft((current) => ({ ...current, [field]: value }));
    status.markDirty();
  };
  const article = pick(ARTICLES, draft.basisArticle);
  const view = viewOf(profile.bases, article, draft.basisItem);
  const consent = article === 'A17_1_1';
  const memberItem = consent && draft.consentSource === 'MEMBER_ITEM';
  const canMemberItem = profile.consentKinds.length > 0;
  // 동의를 회원 가입·내 정보에서 받으면 대상 종류는 동의 기록을 둘 수 있는 종류뿐이다
  const subjectKinds = memberItem
    ? kinds.filter((kind) => profile.consentKinds.includes(kind.type))
    : kinds;

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found = validate(draft, profile, creating, t);
    if (Object.keys(found).length > 0) {
      show(found);
      return;
    }
    show({});
    setBusy(true);
    status.start();
    onSubmit(toRequest(draft, profile, existing?.version ?? 0), guard.saved)
      .then(() => {
        // 저장하면 다른 화면으로 옮겨 간다: 결과는 부르는 쪽이 알림 영역으로 알린다
        status.reset();
      })
      .catch(async (error: unknown) => {
        const fields = fieldErrorsFromApi<Record<string, string>>(error) as
          Record<string, string> | undefined;
        if (fields !== undefined && Object.keys(fields).length > 0) {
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

  const fixed = (label: string, value: string, help: string) => (
    <div className="flex flex-col gap-1" data-kasl-recipient-fixed="">
      <p className="font-bold">{label}</p>
      <p>{value}</p>
      <p className="text-text-muted">{help}</p>
    </div>
  );

  const judgementFields = (fields: readonly string[]) =>
    fields.map((field) => {
      const known = JUDGEMENT_FIELDS[field];
      return (
        <TextAreaField
          key={field}
          label={judgementLabel(t, field)}
          {...(known === undefined ? {} : { help: t(known.help) })}
          required
          rows={3}
          maxLength={1000}
          value={draft.judgement[field] ?? ''}
          error={errors[`basisJudgement.${field}`]}
          inputRef={bind(`basisJudgement.${field}`)}
          onChange={(value) => {
            setDraft((current) => ({
              ...current,
              judgement: { ...current.judgement, [field]: value },
            }));
            status.markDirty();
          }}
        />
      );
    });

  const itemRadio = (which: 'A17_1_2' | 'A18_2') => (
    <RadioGroupField
      label={t(`kasl.provisionRecipients.field.basisItem.${which}`)}
      help={t(`kasl.provisionRecipients.field.basisItem.${which}.help`)}
      basis={lawBasis(
        'pipa',
        t(`kasl.provisionRecipients.field.basisItem.${which}.help.basis.article`),
        t(`kasl.provisionRecipients.field.basisItem.${which}.help.basis.summary`),
      )}
      required
      name={`${name}-item`}
      value={draft.basisItem}
      error={errors['basisItem']}
      inputRef={bind('basisItem')}
      onChange={set('basisItem')}
      options={itemsOf(profile.bases, which).map((each) => {
        const help = unselectableReason(t, each);
        return {
          value: String(each.item),
          label: basisItemLabel(t, which, each.item),
          disabled: !each.selectable,
          ...(help === undefined ? {} : { help }),
        };
      })}
    />
  );

  return (
    <AdminForm guardLeave={guard} {...(onEdit === undefined ? {} : { onEdit })} onSubmit={submit}>
      {creating && (
        <CheckboxField
          label={t('kasl.provisionRecipients.field.thirdParty')}
          subject={t('kasl.provisionRecipients.field.thirdParty.short')}
          help={t('kasl.provisionRecipients.field.thirdParty.help')}
          moreHelp={t('kasl.provisionRecipients.field.thirdParty.help.more')}
          basis={lawBasis(
            'privacyGuideline',
            t('kasl.provisionRecipients.field.thirdParty.help.basis.article'),
            t('kasl.provisionRecipients.field.thirdParty.help.basis.summary'),
          )}
          required
          value={draft.thirdPartyConfirmed}
          error={errors['thirdPartyConfirmed']}
          inputRef={bind('thirdPartyConfirmed')}
          onChange={(value) => {
            setDraft((current) => ({ ...current, thirdPartyConfirmed: value }));
            status.markDirty();
          }}
        />
      )}
      <TextField
        label={t('kasl.provisionRecipients.field.name')}
        help={t('kasl.provisionRecipients.field.name.help')}
        moreHelp={t('kasl.provisionRecipients.field.name.help.more')}
        required
        autoComplete="off"
        maxLength={200}
        value={draft.name}
        error={errors['name']}
        inputRef={bind('name')}
        onChange={set('name')}
      />
      <TextField
        label={t('kasl.provisionRecipients.field.contact')}
        help={t('kasl.provisionRecipients.field.contact.help')}
        required={consent}
        autoComplete="off"
        maxLength={200}
        value={draft.contact}
        error={errors['contact']}
        inputRef={bind('contact')}
        onChange={set('contact')}
      />
      <TextAreaField
        label={t('kasl.provisionRecipients.field.purpose')}
        help={t('kasl.provisionRecipients.field.purpose.help')}
        required
        rows={2}
        maxLength={500}
        value={draft.purpose}
        error={errors['purpose']}
        inputRef={bind('purpose')}
        onChange={set('purpose')}
      />
      <TextAreaField
        label={t('kasl.provisionRecipients.field.items')}
        help={t('kasl.provisionRecipients.field.items.help')}
        required
        rows={2}
        maxLength={500}
        value={draft.items}
        error={errors['items']}
        inputRef={bind('items')}
        onChange={set('items')}
      />
      <TextField
        label={t('kasl.provisionRecipients.field.recipientRetention')}
        help={t('kasl.provisionRecipients.field.recipientRetention.help')}
        required={consent}
        autoComplete="off"
        maxLength={200}
        value={draft.recipientRetention}
        error={errors['recipientRetention']}
        inputRef={bind('recipientRetention')}
        onChange={set('recipientRetention')}
      />
      {creating ? (
        <RadioGroupField
          label={t('kasl.provisionRecipients.field.basisArticle')}
          help={t('kasl.provisionRecipients.field.basisArticle.help')}
          moreHelp={t('kasl.provisionRecipients.field.basisArticle.help.more')}
          basis={lawBasis(
            'pipa',
            t('kasl.provisionRecipients.field.basisArticle.help.basis.article'),
            t('kasl.provisionRecipients.field.basisArticle.help.basis.summary'),
          )}
          required
          name={`${name}-article`}
          value={draft.basisArticle}
          error={errors['basisArticle']}
          inputRef={bind('basisArticle')}
          onChange={(value) => {
            setDraft((current) => ({ ...current, basisArticle: value, basisItem: '' }));
            status.markDirty();
          }}
          options={ARTICLES.map((each) => ({
            value: each,
            label: t(`kasl.provisionRecipients.article.${each}`),
            help: t(`kasl.provisionRecipients.article.${each}.help`),
          }))}
        />
      ) : (
        fixed(
          t('kasl.provisionRecipients.field.basisArticle'),
          t('kasl.law.pipa.article', {
            article: t(`kasl.provisionRecipients.article.${existing.basisArticle as Article}`),
          }),
          t('kasl.provisionRecipients.fixed.help'),
        )
      )}
      {consent && (
        <>
          {creating ? (
            <RadioGroupField
              label={t('kasl.provisionRecipients.field.consentSource')}
              help={t('kasl.provisionRecipients.field.consentSource.help')}
              required
              name={`${name}-consent`}
              value={draft.consentSource}
              error={errors['consentSource']}
              inputRef={bind('consentSource')}
              onChange={set('consentSource')}
              options={CONSENT_SOURCES.map((each) => {
                const disabled = each === 'MEMBER_ITEM' && !canMemberItem;
                return {
                  value: each,
                  label: t(`kasl.provisionRecipients.consentSource.${each}`),
                  help: disabled
                    ? t('kasl.provisionRecipients.consentSource.MEMBER_ITEM.unavailable')
                    : t(`kasl.provisionRecipients.consentSource.${each}.help`),
                  disabled,
                };
              })}
            />
          ) : (
            fixed(
              t('kasl.provisionRecipients.field.consentSource'),
              t(`kasl.provisionRecipients.consentSource.${existing.consentSource ?? 'OUTSIDE'}`),
              t('kasl.provisionRecipients.fixed.help'),
            )
          )}
          {draft.consentSource === 'OUTSIDE' && (
            <TextAreaField
              label={t('kasl.provisionRecipients.field.consentOutsideNote')}
              help={t('kasl.provisionRecipients.field.consentOutsideNote.help')}
              required
              rows={2}
              maxLength={500}
              value={draft.consentOutsideNote}
              error={errors['consentOutsideNote']}
              inputRef={bind('consentOutsideNote')}
              onChange={set('consentOutsideNote')}
            />
          )}
          <RadioGroupField
            label={t('kasl.provisionRecipients.field.refusal')}
            help={t('kasl.provisionRecipients.field.refusal.help')}
            basis={lawBasis(
              'pipa',
              t('kasl.provisionRecipients.field.refusal.help.basis.article'),
              t('kasl.provisionRecipients.field.refusal.help.basis.summary'),
            )}
            required
            name={`${name}-refusal`}
            value={draft.refusal}
            error={errors['refusalDisadvantageExists']}
            inputRef={bind('refusalDisadvantageExists')}
            onChange={set('refusal')}
            options={[
              { value: 'NONE', label: t('kasl.provisionRecipients.refusal.NONE') },
              { value: 'EXISTS', label: t('kasl.provisionRecipients.refusal.EXISTS') },
            ]}
          />
          {draft.refusal === 'EXISTS' && (
            <TextAreaField
              label={t('kasl.provisionRecipients.field.refusalDisadvantage')}
              help={t('kasl.provisionRecipients.field.refusalDisadvantage.help')}
              required
              rows={2}
              maxLength={500}
              value={draft.refusalDisadvantage}
              error={errors['refusalDisadvantage']}
              inputRef={bind('refusalDisadvantage')}
              onChange={set('refusalDisadvantage')}
            />
          )}
        </>
      )}
      {article === 'A17_1_2' && (
        <>
          <div data-kasl-recipient-contract="">
            <Notice tone="info">{t('kasl.provisionRecipients.contract')}</Notice>
          </div>
          {itemRadio('A17_1_2')}
        </>
      )}
      {article === 'A18_2' && (
        <>
          {itemRadio('A18_2')}
          {draft.basisItem === '1' && (
            <div data-kasl-recipient-separate-consent="">
              <Notice tone="info">
                <HelpParagraph
                  subject={t('kasl.provisionRecipients.separateConsent.subject')}
                  basis={lawBasis(
                    'pipa',
                    t('kasl.provisionRecipients.separateConsent.basis.article'),
                    t('kasl.provisionRecipients.separateConsent.basis.summary'),
                  )}
                >
                  {t('kasl.provisionRecipients.separateConsent')}
                </HelpParagraph>
              </Notice>
            </div>
          )}
        </>
      )}
      {view?.noteRequired === true && (
        <TextAreaField
          label={t('kasl.privacyProvisions.field.legalBasisNote')}
          help={t('kasl.provisionRecipients.field.legalBasisNote.help')}
          required
          rows={2}
          maxLength={500}
          value={draft.legalBasisNote}
          error={errors['legalBasisNote']}
          inputRef={bind('legalBasisNote')}
          onChange={set('legalBasisNote')}
        />
      )}
      {view !== undefined && view.judgementFields.length > 0 && (
        <div className="flex flex-col gap-7" data-kasl-recipient-judgement="">
          <HelpParagraph
            className="text-text-muted"
            subject={t('kasl.provisionRecipients.judgement.subject')}
            basis={
              article === 'A17_4'
                ? lawBasis(
                    'pipaDecree',
                    t('kasl.provisionRecipients.judgement.A17_4.basis.article'),
                    t('kasl.provisionRecipients.judgement.A17_4.basis.summary'),
                  )
                : lawBasis(
                    'pipa',
                    t('kasl.provisionRecipients.judgement.legitimate.basis.article'),
                    t('kasl.provisionRecipients.judgement.legitimate.basis.summary'),
                  )
            }
          >
            {t(
              article === 'A17_4'
                ? 'kasl.provisionRecipients.judgement.A17_4.help'
                : 'kasl.provisionRecipients.judgement.legitimate.help',
            )}
          </HelpParagraph>
          {judgementFields(view.judgementFields)}
        </div>
      )}
      {article === 'A17_4' && draft.delivery === 'CONTINUOUS' && (
        <div data-kasl-recipient-continuous-check="">
          <Notice tone="warning">
            <HelpParagraph
              subject={t('kasl.provisionRecipients.continuousCheck.subject')}
              basis={lawBasis(
                'pipaDecree',
                t('kasl.provisionRecipients.continuousCheck.basis.article'),
                t('kasl.provisionRecipients.continuousCheck.basis.summary'),
              )}
            >
              {t('kasl.provisionRecipients.continuousCheck')}
            </HelpParagraph>
          </Notice>
        </div>
      )}
      <TextAreaField
        label={t('kasl.provisionRecipients.field.basisReason')}
        help={t('kasl.provisionRecipients.field.basisReason.help')}
        moreHelp={t('kasl.provisionRecipients.field.basisReason.help.more')}
        required
        rows={2}
        maxLength={500}
        value={draft.basisReason}
        error={errors['basisReason']}
        inputRef={bind('basisReason')}
        onChange={set('basisReason')}
      />
      {creating ? (
        <RadioGroupField
          label={t('kasl.provisionRecipients.field.subjectType')}
          help={t('kasl.provisionRecipients.field.subjectType.help')}
          required
          name={`${name}-subject-type`}
          value={draft.subjectType}
          error={errors['subjectType']}
          inputRef={bind('subjectType')}
          onChange={set('subjectType')}
          options={[
            ...subjectKinds.map((kind) => ({ value: kind.type, label: kind.label })),
            ...(memberItem
              ? []
              : [
                  {
                    value: UNLISTED,
                    label: t('kasl.provisionRecipients.subjectType.UNLISTED'),
                    help: t('kasl.provisionRecipients.subjectType.UNLISTED.help'),
                  },
                ]),
          ]}
        />
      ) : (
        fixed(
          t('kasl.provisionRecipients.field.subjectType'),
          subjectTypeLabel(t, kindName, existing.subjectType),
          t('kasl.provisionRecipients.fixed.help'),
        )
      )}
      <RadioGroupField
        label={t('kasl.provisionRecipients.field.delivery')}
        help={t('kasl.provisionRecipients.field.delivery.help')}
        moreHelp={t('kasl.provisionRecipients.field.delivery.help.more')}
        required
        name={`${name}-delivery`}
        value={draft.delivery}
        error={errors['delivery']}
        inputRef={bind('delivery')}
        onChange={set('delivery')}
        options={DELIVERIES.map((each) => ({
          value: each,
          label: t(`kasl.provisionRecipients.delivery.${each}`),
          help: t(`kasl.provisionRecipients.delivery.${each}.help`),
        }))}
      />
      <TextAreaField
        label={t('kasl.provisionRecipients.field.deliveryReason')}
        help={t('kasl.provisionRecipients.field.deliveryReason.help')}
        required
        rows={2}
        maxLength={500}
        value={draft.deliveryReason}
        error={errors['deliveryReason']}
        inputRef={bind('deliveryReason')}
        onChange={set('deliveryReason')}
      />
      <RadioGroupField
        label={t('kasl.provisionRecipients.field.overseas')}
        help={t('kasl.provisionRecipients.field.overseas.help')}
        basis={lawBasis(
          'pipa',
          t('kasl.provisionRecipients.field.overseas.help.basis.article'),
          t('kasl.provisionRecipients.field.overseas.help.basis.summary'),
        )}
        required
        name={`${name}-overseas`}
        value={draft.overseas}
        error={errors['overseas']}
        inputRef={bind('overseas')}
        onChange={set('overseas')}
        options={[
          { value: 'NO', label: t('kasl.provisionRecipients.overseas.NO') },
          { value: 'YES', label: t('kasl.provisionRecipients.overseas.YES') },
        ]}
      />
      <RadioGroupField
        label={t('kasl.privacyProvisions.field.visibility')}
        help={t('kasl.provisionRecipients.field.visibility.help')}
        moreHelp={t('kasl.privacyProvisions.field.visibility.help.more')}
        required
        name={`${name}-visibility`}
        value={draft.visibility}
        error={errors['visibility']}
        inputRef={bind('visibility')}
        onChange={set('visibility')}
        options={VISIBILITIES.map((each) => ({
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
          error={errors['hiddenBasis']}
          inputRef={bind('hiddenBasis')}
          onChange={set('hiddenBasis')}
        />
      )}
      <TextField
        label={t('kasl.provisionRecipients.field.startedOn')}
        help={t('kasl.provisionRecipients.field.startedOn.help')}
        width="sm"
        required
        type="date"
        autoComplete="off"
        value={draft.startedOn}
        error={errors['startedOn']}
        inputRef={bind('startedOn')}
        onChange={set('startedOn')}
      />
      {!creating && (
        <TextAreaField
          label={t('kasl.privacyProvisions.field.reason')}
          help={t('kasl.provisionRecipients.field.reason.help')}
          required
          rows={2}
          maxLength={500}
          value={draft.reason}
          error={errors['reason']}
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

// ---- 상세 ----

/** 상세와 수정 화면에 그 항목과 설정이 오면 넘기는 것 */
interface LoadedRecipient {
  recipient: ProvisionRecipient;
  profile: ProvisionProfile;
  /** 그 항목의 조회 */
  query: UseQueryResult<ProvisionRecipient>;
}

/** 제공받는 자 목록 항목의 상세: 처리방침 반영 안내, 등록한 내용(읽기 전용), 끝내기. 고치기는 따로 화면을 둔다 */
export function ProvisionRecipientDetailPage() {
  return (
    <RecipientScreen>
      {(loaded) => (
        // 다른 항목이면 새로 시작한다
        <RecipientDetail key={loaded.recipient.id} {...loaded} />
      )}
    </RecipientScreen>
  );
}

/** 제공받는 자 목록 항목의 수정(사유 필수). 끝난 항목은 고칠 수 없으므로 상세로 보낸다 */
export function ProvisionRecipientEditPage() {
  return (
    <RecipientScreen>
      {(loaded) =>
        loaded.recipient.endedOn === null ? (
          // 다른 항목이면 새로 시작한다. 버전이 바뀌어도 고치던 칸은 남긴다(`useHeldForms`)
          <RecipientEdit key={loaded.recipient.id} {...loaded} />
        ) : (
          <Navigate to={`${PROVISION_RECIPIENTS_PATH}/${String(loaded.recipient.id)}`} replace />
        )
      }
    </RecipientScreen>
  );
}

function RecipientScreen({ children }: { children: (loaded: LoadedRecipient) => ReactNode }) {
  const t = useKaslAdminT();
  const api = useProvisionsApi();
  const id = Number(useParams()['id']);
  const valid = Number.isInteger(id) && id > 0;
  const profile = useProfile();
  const detail = useQuery({
    queryKey: apiKey(provisionRecipientUrl(id)),
    queryFn: ({ signal }) => api.recipient(id, signal),
    enabled: valid && profile.data !== undefined,
    ...REAUTH_QUERY,
  });
  const back: ParentPage = {
    to: PROVISION_RECIPIENTS_PATH,
    label: t('kasl.provisionRecipients.title'),
  };
  const { settled } = useDataSubjectKinds('provisions', undefined);
  const areaRef = useRemountFocus<HTMLDivElement>(detail.data?.version, ADMIN_MAIN_ID);
  if (!valid || isApiError(detail.error, 'not-found')) {
    return (
      <>
        <PageHeader
          title={t('kasl.provisionRecipients.notFound.title')}
          description={t('kasl.provisionRecipients.notFound.body')}
        />
        <BackLink {...back} />
      </>
    );
  }
  if (isLoadFailed(profile) || isLoadFailed(detail)) {
    return (
      <LoadError
        title={t('kasl.provisionRecipients.detail.title')}
        error={isLoadFailed(profile) ? profile.error : detail.error}
        onRetry={() => void (isLoadFailed(profile) ? profile.refetch() : detail.refetch())}
      />
    );
  }
  if (profile.isPending || detail.isPending || !settled) return <LoadingState />;
  return (
    <div ref={areaRef} className="contents">
      {children({ recipient: detail.data, profile: profile.data, query: detail })}
    </div>
  );
}

function useAcceptRecipient() {
  const queryClient = useQueryClient();
  return async (updated: ProvisionRecipient) => {
    queryClient.setQueryData(apiKey(provisionRecipientUrl(updated.id)), updated);
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: [PROVISION_RECIPIENTS_URL] }),
      queryClient.invalidateQueries({ queryKey: [PRIVACY_PROVISIONS_URL] }),
      queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
    ]);
  };
}

function RecipientDetail({ recipient, query }: LoadedRecipient) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const day = useDay();
  const basis = useRecipientsBasis();
  const accept = useAcceptRecipient();
  const [ending, setEnding] = useState(false);
  // 끝내면 끝내기 구역이 사라지고 끝난 기록이 대신 보인다
  const focusAfterRender = useFocusAfterRender();
  const ended = recipient.endedOn !== null;
  const memberItem =
    recipient.basisArticle === 'A17_1_1' && recipient.consentSource === 'MEMBER_ITEM';
  return (
    <>
      <PageHeader
        title={recipient.name}
        description={t('kasl.provisionRecipients.description')}
        descriptionMore={t('kasl.provisionRecipients.description.more')}
        descriptionBasis={basis}
        parent={{
          to: PROVISION_RECIPIENTS_PATH,
          label: t('kasl.provisionRecipients.title'),
        }}
      />
      <p className="text-text-muted mb-4" data-kasl-recipient-meta="">
        {t('kasl.provisionRecipients.detail.meta', {
          revision: recipient.revision,
          rounds: formatNumber(recipient.roundCount, locale),
          name: recipient.createdByName,
          at: formatDateTime(recipient.createdAt, locale),
        })}
        {recipient.updatedAt !== null &&
          ` ${t('kasl.privacyProvisions.detail.updated', {
            name: recipient.updatedByName ?? '',
            at: formatDateTime(recipient.updatedAt, locale),
          })}`}
      </p>
      <div className="mb-6 flex flex-col gap-3" data-kasl-recipient-policy="">
        <Notice tone="info" title={t('kasl.provisionRecipients.policy.title')}>
          <span className="block">{t('kasl.provisionRecipients.policy.body')}</span>
          {memberItem && !ended && (
            <span className="mt-2 block" data-kasl-recipient-member-consent="">
              {t('kasl.provisionRecipients.policy.memberConsent')}
            </span>
          )}
          <span className="mt-2 block">
            <TextLink to={policyQuestionsPath('PRIVACY_POLICY')}>
              {t('kasl.provisionRecipients.policy.link')}
            </TextLink>
          </span>
        </Notice>
      </div>
      {ended ? (
        <section aria-labelledby="kasl-recipient-ended" className="mb-8">
          <h2 id="kasl-recipient-ended" className="mb-3 text-xl font-bold">
            {t('kasl.provisionRecipients.ended.title')}
          </h2>
          <p className="mb-3" data-kasl-recipient-ended="">
            {t('kasl.provisionRecipients.ended.body', {
              on: day(recipient.endedOn ?? ''),
              reason: recipient.endReason ?? '',
            })}
          </p>
          <RecipientRecord recipient={recipient} />
        </section>
      ) : (
        <>
          <section aria-labelledby="kasl-recipient-record" className="mb-10">
            <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
              <h2 id="kasl-recipient-record" className="text-xl font-bold">
                {t('kasl.provisionRecipients.ended.summary')}
              </h2>
              <LinkButton to={`${PROVISION_RECIPIENTS_PATH}/${String(recipient.id)}/edit`}>
                {t('kasl.provisionRecipients.edit.title')}
              </LinkButton>
            </div>
            <RecipientRecord recipient={recipient} />
          </section>
          <section aria-labelledby="kasl-recipient-end" className="border-line border-t pt-6">
            <h2 id="kasl-recipient-end" className="mb-2 text-xl font-bold">
              {t('kasl.provisionRecipients.end.title')}
            </h2>
            <p className="text-text-muted mb-3 max-w-3xl">
              {t('kasl.provisionRecipients.end.help')}
            </p>
            <Button
              variant="danger"
              onClick={() => {
                setEnding(true);
              }}
            >
              {t('kasl.provisionRecipients.end.action')}
            </Button>
          </section>
          {ending && (
            <EndDialog
              recipient={recipient}
              onClose={() => {
                setEnding(false);
              }}
              onDone={async (updated) => {
                setEnding(false);
                await accept(updated);
                // 새 내용이 화면에 그려진 뒤에 옮긴다
                await reloadedResultsShown();
                focusAfterRender(() => document.getElementById('kasl-recipient-ended'));
              }}
              reload={() => query.refetch()}
            />
          )}
        </>
      )}
    </>
  );
}

/** 등록한 내용(읽기 전용). 고치기 화면의 칸과 같은 이름·순서로 보인다 */
function RecipientRecord({ recipient }: { recipient: ProvisionRecipient }) {
  const t = useKaslAdminT();
  const day = useDay();
  const { kindName } = useDataSubjectKinds('provisions', undefined);
  const none = t('kasl.privacyProvisions.none');
  const consent = recipient.basisArticle === 'A17_1_1';
  /** 그 근거에서만 받는 칸 */
  const when = (shown: boolean, ...rows: [string, string][]) => (shown ? rows : []);
  return (
    <SummaryList
      title={recipient.name}
      rows={[
        [t('kasl.provisionRecipients.field.name'), recipient.name],
        [t('kasl.provisionRecipients.field.contact'), recipient.contact ?? none],
        [t('kasl.provisionRecipients.field.purpose'), recipient.purpose],
        [t('kasl.provisionRecipients.field.items'), recipient.items],
        [
          t('kasl.provisionRecipients.field.recipientRetention'),
          recipient.recipientRetention ?? none,
        ],
        [
          t('kasl.privacyProvisions.field.legalBasis'),
          basisLabel(t, recipient.basisArticle, recipient.basisItem),
        ],
        ...when(consent, [
          t('kasl.provisionRecipients.field.consentSource'),
          t(`kasl.provisionRecipients.consentSource.${recipient.consentSource ?? 'OUTSIDE'}`),
        ]),
        ...when(recipient.consentOutsideNote !== null, [
          t('kasl.provisionRecipients.field.consentOutsideNote'),
          recipient.consentOutsideNote ?? none,
        ]),
        ...when(consent, [
          t('kasl.provisionRecipients.field.refusal'),
          recipient.refusalDisadvantage ?? t('kasl.provisionRecipients.refusal.NONE'),
        ]),
        ...when(recipient.legalBasisNote !== null, [
          t('kasl.privacyProvisions.field.legalBasisNote'),
          recipient.legalBasisNote ?? none,
        ]),
        ...Object.entries(recipient.basisJudgement).map(([name, value]): [string, string] => [
          judgementLabel(t, name),
          value,
        ]),
        [t('kasl.provisionRecipients.field.basisReason'), recipient.basisReason],
        [
          t('kasl.provisionRecipients.field.subjectType'),
          subjectTypeLabel(t, kindName, recipient.subjectType),
        ],
        [
          t('kasl.provisionRecipients.field.delivery'),
          t(`kasl.provisionRecipients.delivery.${recipient.delivery}`),
        ],
        [t('kasl.provisionRecipients.field.deliveryReason'), recipient.deliveryReason],
        [
          t('kasl.provisionRecipients.field.overseas'),
          t(`kasl.provisionRecipients.overseas.${recipient.overseas ? 'YES' : 'NO'}`),
        ],
        [
          t('kasl.privacyProvisions.field.visibility'),
          t(`kasl.retention.visibility.${recipient.visibility}`),
        ],
        ...when(recipient.hiddenBasis !== null, [
          t('kasl.privacyProvisions.field.hiddenBasis'),
          recipient.hiddenBasis ?? none,
        ]),
        recipient.endedOn === null
          ? [t('kasl.provisionRecipients.field.startedOn'), day(recipient.startedOn)]
          : [
              t('kasl.provisionRecipients.column.period'),
              t('kasl.provisionRecipients.period.ended', {
                from: day(recipient.startedOn),
                to: day(recipient.endedOn),
              }),
            ],
      ]}
    />
  );
}

function RecipientEdit({ recipient, profile, query }: LoadedRecipient) {
  const t = useKaslAdminT();
  const api = useProvisionsApi();
  const notify = useNotify();
  const navigate = useNavigate();
  const accept = useAcceptRecipient();
  const forms = useHeldForms(recipient, (each) => each.version);
  const reloadLatest = useReloadLatest();
  const editForm = forms.form('edit');
  const detailPath = `${PROVISION_RECIPIENTS_PATH}/${String(recipient.id)}`;
  return (
    <>
      <PageHeader
        title={t('kasl.provisionRecipients.edit.page', { name: recipient.name })}
        description={t('kasl.provisionRecipients.edit.help')}
        parent={{ to: detailPath, label: recipient.name }}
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
      <RecipientEditor
        key={editForm.key}
        profile={profile}
        initial={draftOf(editForm.data)}
        existing={editForm.data}
        onEdit={editForm.edit}
        submitLabel={t('kasl.provisionRecipients.save.edit')}
        cancelTo={detailPath}
        onConflict={() => forms.conflict(() => query.refetch())}
        onSubmit={async (request, saved) => {
          const updated = await api.updateRecipient(recipient.id, request);
          saved();
          forms.done(editForm.data, updated, 'edit');
          await accept(updated);
          notify(t('kasl.provisionRecipients.saved.edit', { name: updated.name }), {
            keepOnNavigate: true,
          });
          await navigate(detailPath);
        }}
      />
    </>
  );
}

/** 끝내기: 끝난 날(시작일~오늘)과 사유. 지우지 않는다. 가입·내 정보에서 더 동의를 받지 않고 처리방침에서 빠진다 */
function EndDialog({
  recipient,
  onClose,
  onDone,
  reload,
}: {
  recipient: ProvisionRecipient;
  onClose: () => void;
  onDone: (updated: ProvisionRecipient) => Promise<void>;
  reload: () => Promise<unknown>;
}) {
  const t = useKaslAdminT();
  const api = useProvisionsApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const formId = useId();
  const [today] = useState(() => isoDate(Date.now()));
  const [endedOn, setEndedOn] = useState(today);
  const [reason, setReason] = useState('');
  const [errors, setErrors] = useFieldErrors<{ endedOn?: string; reason?: string }>({
    endedOn,
    reason,
  });
  const [busy, setBusy] = useState(false);
  const dateRef = useRef<HTMLInputElement>(null);
  const reasonRef = useRef<HTMLTextAreaElement>(null);

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: typeof errors = {};
    if (endedOn === '' || endedOn > today || endedOn < recipient.startedOn) {
      found.endedOn = t('kasl.provisionRecipients.end.endedOn.invalid');
    }
    if (reason.trim() === '') found.reason = t('kasl.provisionRecipients.end.reason.required');
    setErrors(found);
    if (Object.keys(found).length > 0) {
      const target = found.endedOn !== undefined ? dateRef.current : reasonRef.current;
      if (target !== null) focusByCode(target);
      return;
    }
    setBusy(true);
    api
      .endRecipient(recipient.id, { endedOn, reason: reason.trim(), version: recipient.version })
      .then(
        async (updated) => {
          notify(t('kasl.provisionRecipients.end.done', { name: recipient.name }));
          await onDone(updated);
        },
        async (error: unknown) => {
          const fields = fieldErrorsFromApi<{ endedOn: string; reason: string }>(error);
          if (fields !== undefined && Object.keys(fields).length > 0) {
            setErrors(fields);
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
      title={t('kasl.provisionRecipients.end.title')}
      description={t('kasl.provisionRecipients.end.dialog', { name: recipient.name })}
      footer={
        <>
          <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button
            type="submit"
            form={formId}
            variant="danger"
            aria-disabled={busy ? true : undefined}
          >
            {t('kasl.provisionRecipients.end.action')}
          </Button>
        </>
      }
    >
      <form id={formId} noValidate onSubmit={submit} className="flex flex-col gap-4">
        <FieldRow>
          <TextField
            label={t('kasl.provisionRecipients.end.endedOn')}
            help={t('kasl.provisionRecipients.end.endedOn.help')}
            width="sm"
            required
            type="date"
            autoComplete="off"
            min={recipient.startedOn}
            max={today}
            value={endedOn}
            error={errors.endedOn}
            inputRef={dateRef}
            onChange={setEndedOn}
          />
        </FieldRow>
        <TextAreaField
          label={t('kasl.provisionRecipients.end.reason')}
          help={t('kasl.provisionRecipients.end.reason.help')}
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
