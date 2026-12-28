import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useState } from 'react';
import { useNavigate, useParams } from 'react-router';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type {
  ProvisionProfileView,
  RetentionHoldView,
  RetentionProvisionType,
  RetentionProvisionVisibility,
} from '../../api/types.ts';
import { isoDate } from '../../i18n/format.ts';
import { HelpParagraph } from '../../ui/form.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import {
  AdminForm,
  RadioGroupField,
  TextAreaField,
  TextField,
  useFormGuard,
} from '../AdminForm.tsx';
import { Button } from '../Button.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { REAUTH_QUERY } from '../manage/manage-api.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { useNotify } from '../Notice.tsx';
import { EmptyState, ErrorState, PageHeader, WhenSettled } from '../parts.tsx';
import { useDataSubjectKinds } from '../privacy/DataSubjectPicker.tsx';
import { basisItemLabel } from '../privacy/ProvisionParts.tsx';
import {
  NO_SCOPE_ERRORS,
  ProvisionScopesEditor,
  type ScopeDraft,
  type ScopeListErrors,
  hasScopeErrors,
  scopeErrorsAfter,
  scopeRequestOf,
  splitScopeErrors,
  validateScopes,
} from '../privacy/ProvisionScopes.tsx';
import {
  type HoldErrors,
  HoldLoadError,
  PROVISION_FIELDS,
  failOn,
  refreshHold,
  useFieldFocus,
  useHoldTexts,
  useRetentionHold,
} from './RetentionHoldDetail.tsx';
import {
  PROVISION_PROFILE_URL,
  retentionHoldPath,
  retentionHoldUrl,
  useRetentionApi,
} from './retention-api.ts';

const PROVISION_TYPES: readonly RetentionProvisionType[] = ['WARRANT', 'VOLUNTARY'];
const VISIBILITIES: readonly RetentionProvisionVisibility[] = ['SHOWN', 'HIDDEN'];
/** 넘긴 자료에 더할 수 있는 대상 구역 수(서버 `RetentionProvisionRequest.scopes`, 대장의 10개에서 보류 대상 하나를 뺀 것) */
const PROVISION_MAX_EXTRA_SCOPES = 9;

/**
 * 수사기관에 제공한 자료 추가 (`/retention-holds/:id/provisions/new`, 최고관리자 전용 + 재인증). 보류 상세에서 온다.
 * 저장은 제공 기록·대장 하나이고 이 보류와 이어진다. 저장하면 보류 상세로 돌아가 알린다.
 */
export function RetentionProvisionNewPage() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const api = useRetentionApi();
  const id = Number(useParams()['id']);
  const query = useRetentionHold(id);
  const [today] = useState(() => isoDate(Date.now()));
  const { nameOf } = useHoldTexts();
  // 임의제출의 근거 선택지와 대상 구역의 종류는 따로 온다. 폼이 늦게 늘지 않게 모두 온 뒤 보인다
  const settled = useFirstLoadsSettled(!query.isPending, id);
  const profile = useQuery({
    queryKey: apiKey(PROVISION_PROFILE_URL),
    queryFn: ({ signal }) => api.provisionProfile(signal),
    ...REAUTH_QUERY,
  });

  if (!Number.isSafeInteger(id) || id <= 0 || isLoadFailed(query)) {
    return <HoldLoadError error={query.error} onRetry={() => void query.refetch()} />;
  }
  if (query.isPending) return <WhenSettled settled={false} />;
  const hold = query.data;
  const parent = {
    label: t('kasl.retention.detail.title', { target: nameOf(hold) }),
    to: retentionHoldPath(hold.id),
  };
  // 근거가 "기타"인 보류는 수사기관의 요청이 아니라 제공한 자료를 두지 않는다. 주소로 바로 와도 상세와 같게 한다
  if (hold.basis === 'OTHER') {
    return (
      <WhenSettled settled={settled}>
        <PageHeader title={t('kasl.retention.provision.new')} parent={parent} />
        <EmptyState title={t('kasl.retention.provision.notForOther')} />
      </WhenSettled>
    );
  }
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={t('kasl.retention.provision.new')}
        description={t('kasl.retention.provision.new.help')}
        parent={parent}
      />
      <HelpParagraph
        className="mb-4"
        subject={t('kasl.retention.provision.new')}
        basis={lawBasis(
          'criminalProcedureAct',
          t('kasl.retention.provision.warrantNote.basis.article'),
          t('kasl.retention.provision.warrantNote.basis.summary'),
        )}
      >
        {t('kasl.retention.provision.warrantNote')}
      </HelpParagraph>
      {isLoadFailed(profile) ? (
        <ErrorState onRetry={() => void profile.refetch()} />
      ) : (
        <ProvisionForm key={hold.id} hold={hold} today={today} bases={profile.data?.bases ?? []} />
      )}
    </WhenSettled>
  );
}

/**
 * 요청의 종류, 근거, 본인의 열람에서 보일지는 기본값이 없다. 영장이 아니면 근거의 호(제18조 ②)와 근거 조문, 받는 곳에 요청한
 * 제한(제18조 ⑤)을 꼭 받는다.
 */
function ProvisionForm({
  hold,
  today,
  bases: allBases,
}: {
  hold: RetentionHoldView;
  today: string;
  bases: ProvisionProfileView['bases'];
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const api = useRetentionApi();
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const notify = useNotify();
  const guard = useFormGuard();
  const [providedOn, setProvidedOn] = useState('');
  const [recipient, setRecipient] = useState('');
  const [recipientContact, setRecipientContact] = useState('');
  const [purpose, setPurpose] = useState('');
  const [items, setItems] = useState('');
  const [requestType, setRequestType] = useState('');
  const [legalBasis, setLegalBasis] = useState('');
  const [legalBasisNote, setLegalBasisNote] = useState('');
  const [limitationRequest, setLimitationRequest] = useState('');
  const [visibility, setVisibility] = useState('');
  const [hiddenBasis, setHiddenBasis] = useState('');
  const [choiceReason, setChoiceReason] = useState('');
  const [scopes, setScopes] = useState<ScopeDraft[]>([]);
  const [scopeErrors, setScopeErrors] = useState<ScopeListErrors>(NO_SCOPE_ERRORS);
  const [busy, setBusy] = useState(false);
  const status = useActionStatus();
  const { errors, bind, show } = useFieldFocus(PROVISION_FIELDS, {
    providedOn,
    recipient,
    recipientContact,
    purpose,
    items,
    requestType,
    legalBasis: `${requestType} ${legalBasis}`,
    legalBasisNote: `${requestType} ${legalBasis} ${legalBasisNote}`,
    limitationRequest: `${requestType} ${limitationRequest}`,
    visibility,
    hiddenBasis: `${visibility} ${hiddenBasis}`,
    choiceReason,
  });
  // 보류 대상이 정보주체 종류의 기록이면 서버가 "고른 사람"으로 저절로 넣는다. 글 같은 콘텐츠면 대상 구역이 꼭 있다
  const { kinds, pending: kindsPending } = useDataSubjectKinds('provisions', undefined);
  const autoSubject = kinds.some((kind) => kind.type === hold.targetType);
  const chosenType = PROVISION_TYPES.find((each) => each === requestType);
  const chosenVisibility = VISIBILITIES.find((each) => each === visibility);
  // 임의제출의 근거는 제18조 제2항의 호다(영장이면 호가 없다). 공공기관만 쓰는 호(5~9호)는 선택지에 두지 않고 도움말이 이유를 알린다
  const bases = allBases.filter(
    (each) => each.article === 'A18_2' && each.item !== null && each.selectable,
  );
  const chosenBasis = bases.find((each) => String(each.item) === legalBasis)?.item;
  const voluntary = chosenType === 'VOLUNTARY';
  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const required = t('kasl.retention.field.text.required');
    const choose = t('kasl.retention.field.choice.required');
    const found: HoldErrors = {};
    if (providedOn === '' || providedOn > today) {
      found.providedOn = t('kasl.retention.field.requestedOn.required');
    }
    if (recipient.trim() === '') found.recipient = required;
    if (purpose.trim() === '') found.purpose = required;
    if (items.trim() === '') found.items = required;
    if (chosenType === undefined) found.requestType = choose;
    if (voluntary && (chosenBasis === undefined || chosenBasis === null)) {
      found.legalBasis = choose;
    }
    if (voluntary && legalBasisNote.trim() === '') found.legalBasisNote = required;
    if (voluntary && limitationRequest.trim() === '') found.limitationRequest = required;
    if (chosenVisibility === undefined) found.visibility = choose;
    if (chosenVisibility === 'HIDDEN' && hiddenBasis.trim() === '') found.hiddenBasis = required;
    if (choiceReason.trim() === '') found.choiceReason = required;
    // 보류 대상이 저절로 들어가면 구역은 더하는 것이라 비워도 되고, 9개까지다(대장의 10개에서 보류 대상 하나)
    const foundScopes = validateScopes(scopes, PROVISION_MAX_EXTRA_SCOPES, t);
    if (autoSubject && scopes.length === 0) delete foundScopes.list;
    setScopeErrors(foundScopes);
    if (hasScopeErrors(foundScopes)) found.scopes = foundScopes.list ?? '';
    if (
      Object.keys(found).length > 0 ||
      chosenType === undefined ||
      chosenVisibility === undefined
    ) {
      show(found);
      return;
    }
    show({});
    setBusy(true);
    status.start();
    api
      .provision(hold.id, {
        providedOn,
        recipient: recipient.trim(),
        ...(recipientContact.trim() === '' ? {} : { recipientContact: recipientContact.trim() }),
        purpose: purpose.trim(),
        items: items.trim(),
        requestType: chosenType,
        ...(voluntary && chosenBasis !== undefined
          ? {
              basisItem: chosenBasis,
              legalBasisNote: legalBasisNote.trim(),
              limitationRequest: limitationRequest.trim(),
            }
          : { basisItem: null }),
        visibility: chosenVisibility,
        ...(chosenVisibility === 'HIDDEN' ? { hiddenBasis: hiddenBasis.trim() } : {}),
        choiceReason: choiceReason.trim(),
        scopes: scopes.map((scope) => {
          const request = scopeRequestOf(scope);
          return {
            id: null,
            method: request.method ?? null,
            subjectType: request.subjectType ?? null,
            subjectRefs: request.subjectRefs ?? null,
            condition: request.condition ?? null,
            asOf: request.asOf ?? null,
            confirmedCount: request.confirmedCount ?? null,
            description: request.description ?? null,
            sourceLocation: request.sourceLocation ?? null,
            approxCount: request.approxCount ?? null,
          };
        }),
      })
      .then(
        async (next) => {
          queryClient.setQueryData(apiKey(retentionHoldUrl(hold.id)), next);
          await refreshHold(queryClient, hold.id);
          guard.saved();
          notify(t('kasl.retention.provision.saved'), { keepOnNavigate: true });
          await navigate(retentionHoldPath(hold.id));
        },
        (error: unknown) => {
          // 대장의 칸 이름(받는 곳 `recipientOrg`)을 이 화면의 칸으로 옮긴다
          failOn(status, error, (found) => {
            const split = splitScopeErrors(found, scopes.length);
            setScopeErrors(split.scopes);
            const { recipientOrg, ...rest } = split.rest as HoldErrors & { recipientOrg?: string };
            const shown: HoldErrors =
              recipientOrg === undefined ? rest : { ...rest, recipient: recipientOrg };
            if (hasScopeErrors(split.scopes)) shown.scopes = split.scopes.list ?? '';
            show(shown);
          });
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <AdminForm guardLeave={guard} onSubmit={submit}>
      <TextField
        label={t('kasl.retention.field.providedOn')}
        required
        type="date"
        autoComplete="off"
        max={today}
        value={providedOn}
        error={errors.providedOn}
        inputRef={bind('providedOn')}
        onChange={setProvidedOn}
      />
      <TextField
        label={t('kasl.retention.field.recipient')}
        help={t('kasl.retention.field.recipient.help')}
        required
        autoComplete="off"
        maxLength={200}
        value={recipient}
        error={errors.recipient}
        inputRef={bind('recipient')}
        onChange={setRecipient}
      />
      <TextField
        label={t('kasl.retention.field.recipientContact')}
        help={t('kasl.retention.field.recipientContact.help')}
        autoComplete="off"
        maxLength={200}
        value={recipientContact}
        error={errors.recipientContact}
        inputRef={bind('recipientContact')}
        onChange={setRecipientContact}
      />
      <TextAreaField
        label={t('kasl.retention.field.purpose')}
        help={t('kasl.retention.field.purpose.help')}
        basis={lawBasis(
          'pipaDecree',
          t('kasl.privacyProvisions.ledgerBasis.article'),
          t('kasl.privacyProvisions.ledgerBasis.summary'),
        )}
        required
        rows={2}
        maxLength={500}
        value={purpose}
        error={errors.purpose}
        inputRef={bind('purpose')}
        onChange={setPurpose}
      />
      <TextAreaField
        label={t('kasl.retention.field.items')}
        help={t('kasl.retention.field.items.help')}
        basis={lawBasis(
          'pipaDecree',
          t('kasl.privacyProvisions.ledgerBasis.article'),
          t('kasl.privacyProvisions.ledgerBasis.summary'),
        )}
        required
        rows={2}
        maxLength={500}
        value={items}
        error={errors.items}
        inputRef={bind('items')}
        onChange={setItems}
      />
      <RadioGroupField
        label={t('kasl.retention.field.requestType')}
        moreHelp={t('kasl.retention.field.requestType.more')}
        required
        name={`kasl-retention-provision-type-${hold.id}`}
        value={requestType}
        error={errors.requestType}
        inputRef={bind('requestType')}
        onChange={setRequestType}
        options={PROVISION_TYPES.map((each) => ({
          value: each,
          label: t(`kasl.retention.provisionType.${each}`),
          help: t(`kasl.retention.provisionType.${each}.help`),
        }))}
      />
      {voluntary && (
        <>
          <RadioGroupField
            label={t('kasl.retention.field.provisionBasis')}
            help={t('kasl.retention.field.provisionBasis.help')}
            basis={lawBasis(
              'pipa',
              t('kasl.retention.field.provisionBasis.help.basis.article'),
              t('kasl.retention.field.provisionBasis.help.basis.summary'),
            )}
            required
            name={`kasl-retention-provision-basis-${hold.id}`}
            value={legalBasis}
            error={errors.legalBasis}
            inputRef={bind('legalBasis')}
            onChange={setLegalBasis}
            options={bases.map((each) => ({
              value: String(each.item),
              label: basisItemLabel(t, 'A18_2', each.item),
            }))}
          />
          <TextAreaField
            label={t('kasl.retention.field.voluntaryBasis')}
            help={t('kasl.retention.field.voluntaryBasis.help')}
            required
            rows={2}
            maxLength={500}
            value={legalBasisNote}
            error={errors.legalBasisNote}
            inputRef={bind('legalBasisNote')}
            onChange={setLegalBasisNote}
          />
          <TextAreaField
            label={t('kasl.retention.field.limitationRequest')}
            help={t('kasl.retention.field.limitationRequest.help')}
            basis={lawBasis(
              'pipa',
              t('kasl.retention.field.limitationRequest.help.basis.article'),
              t('kasl.retention.field.limitationRequest.help.basis.summary'),
            )}
            required
            rows={2}
            maxLength={500}
            value={limitationRequest}
            error={errors.limitationRequest}
            inputRef={bind('limitationRequest')}
            onChange={setLimitationRequest}
          />
        </>
      )}
      <ProvisionScopesEditor
        value={scopes}
        onChange={(next) => {
          // 고친 구역의 오류만 지운다
          setScopeErrors((current) => scopeErrorsAfter(current, scopes, next));
          setScopes(next);
        }}
        errors={scopeErrors}
        today={today}
        max={PROVISION_MAX_EXTRA_SCOPES}
        containerRef={bind('scopes')}
        note={
          !kindsPending && (
            <p className="text-text-muted" data-kasl-retention-provision-scopes-note="">
              {autoSubject
                ? t('kasl.retention.provision.scopes.auto', {
                    target: t('kasl.retention.provision.scopes.target', {
                      typeName: hold.targetTypeLabel,
                      id: hold.targetId,
                    }),
                  })
                : t('kasl.retention.provision.scopes.content')}
            </p>
          )
        }
      />
      <RadioGroupField
        label={t('kasl.retention.field.visibility')}
        help={t('kasl.retention.visibility.law')}
        moreHelp={t('kasl.retention.visibility.law.more')}
        required
        name={`kasl-retention-provision-visibility-${hold.id}`}
        value={visibility}
        error={errors.visibility}
        inputRef={bind('visibility')}
        onChange={setVisibility}
        options={VISIBILITIES.map((each) => ({
          value: each,
          label: t(`kasl.retention.visibility.${each}`),
          help: t(`kasl.retention.visibility.${each}.help`),
        }))}
      />
      {chosenVisibility === 'HIDDEN' && (
        <TextAreaField
          label={t('kasl.retention.field.hiddenBasis')}
          help={t('kasl.privacyProvisions.field.hiddenBasis.help')}
          required
          rows={2}
          maxLength={500}
          value={hiddenBasis}
          error={errors.hiddenBasis}
          inputRef={bind('hiddenBasis')}
          onChange={setHiddenBasis}
        />
      )}
      <TextAreaField
        label={t('kasl.retention.field.choiceReason')}
        help={t('kasl.retention.field.choiceReason.help')}
        required
        rows={2}
        maxLength={500}
        value={choiceReason}
        error={errors.choiceReason}
        inputRef={bind('choiceReason')}
        onChange={setChoiceReason}
      />
      <div>
        <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
          {t('kasl.retention.provision.save')}
        </Button>
      </div>
      <ActionStatus state={status.state} />
    </AdminForm>
  );
}
