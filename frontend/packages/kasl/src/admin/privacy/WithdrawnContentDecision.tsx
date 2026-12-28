import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { isApiError } from '../../api/errors.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { useFocusAfterRender, useRemovedItemFocus } from '../../headless/a11y/focus.tsx';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { FieldError, RequiredMark } from '../../ui/form.tsx';
import { ConfirmDialog } from '../AdminDialog.tsx';
import {
  AdminForm,
  RadioGroupField,
  TextAreaField,
  TextField,
  useFormGuard,
} from '../AdminForm.tsx';
import { Button } from '../Button.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useIdentityCheckHelp } from './identity-check-help.ts';
import { Notice } from '../Notice.tsx';
import { useTypeNames } from '../type-names.ts';
import { ActionNoteField } from './ActionNoteField.tsx';
import { useFieldErrors } from './field-errors.ts';
import { RepresentativeProofFields, proofErrors, proofPayload } from './RepresentativeProof.tsx';
import {
  type PrivacyRequestDetail,
  type PrivacyRequestProfile,
  type RepresentativeProof,
  WITHDRAWN_CHOICES,
  type WithdrawnChoice,
  type WithdrawnContentView,
  usePrivacyRequestsApi,
} from './requests-api.ts';
import { useLawBasis } from '../legal-basis.ts';

/*
 * 탈퇴한 회원이 남긴 글의 삭제 요구의 결정.
 *
 * 탈퇴하며 "글 남기기"를 고르면(또는 관리자가 글을 남기고 탈퇴시키면) 작성자 연결이 지워져 본인이 쓴 글인지 확인할
 * 기록이 없다. 법에도 정해진 답이 없어 관리자가 기본값 없이 처리를 고른다: 요청자를 알아볼 수 있는
 * 글이라 지움(제36조의 삭제 요구) / 확인할 수 없지만 지움 / 지우지 않음(까닭과 이의제기 방법, 시행령 제43조 ③).
 * 지울 글은 공개 주소로 찾아 지정하고, 서버가 결정과 같은 트랜잭션에서 지운다. 자동 삭제 보류가 덮는 글은 화면이
 * 미리 알리고, 처리 중인 신고가 있는 글은 내용을 잠가 둔다. 지우는 결정은 확인 대화상자를 거친다.
 */

type Choice = WithdrawnChoice | 'REQUEST_WITHDRAWN';

const CHOICES: readonly Choice[] = [...WITHDRAWN_CHOICES, 'REQUEST_WITHDRAWN'];

interface Values {
  identityCheck: string;
  representativeProof: RepresentativeProof | '';
  representativeProofNote: string;
  withdrawnChoice: Choice | '';
  withdrawnReason: string;
  contents: readonly WithdrawnContentView[];
  objectionMethod: string;
  holdReason: string;
  actionNote: string;
}

type Errors = Partial<Record<keyof Values | 'address', string>>;

const ORDER = [
  'identityCheck',
  'representativeProof',
  'representativeProofNote',
  'withdrawnChoice',
  'withdrawnReason',
  'address',
  'contents',
  'holdReason',
  'objectionMethod',
  'actionNote',
] as const satisfies readonly (keyof Errors)[];

const erases = (choice: Choice | '') => choice === 'IDENTIFIABLE' || choice === 'UNVERIFIED';

/** 지정한 글이 이 관리자가 지금 지울 수 없는 글인지(권한이 없다). 자동 삭제 보류는 막지 않는다(법적 근거의 보류는 사본이 있고, "기타"는 까닭을 받는다) */
const unerasable = (item: WithdrawnContentView) => !item.erased && !item.erasable;

/*
 * 종류 이름: 공용 종류 이름을 먼저 쓰고, 거기에 없으면 서버가 기능의 이름 키로 푼 이름을 쓴다.
 * 종류 키(`member-post`)를 그대로 보이지 않는다.
 */
function useKindName(): (type: string, label: string) => string {
  const { names } = useTypeNames();
  return (type, label) => names?.[type] ?? label;
}

export function WithdrawnDecisionForm({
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
  const kindName = useKindName();
  const locale = useLocale();
  const api = usePrivacyRequestsApi();
  const [values, setValues] = useState<Values>({
    identityCheck: data.identityCheck ?? '',
    representativeProof: data.representativeProof ?? '',
    representativeProofNote: data.representativeProofNote ?? '',
    withdrawnChoice: '',
    withdrawnReason: '',
    contents: [],
    objectionMethod: data.objectionMethod ?? '',
    holdReason: '',
    actionNote: data.actionNote ?? '',
  });
  const [address, setAddress] = useState('');
  // 선택에 따라 필수인 칸이 달라지므로, 선택을 바꾸면 앞 선택에 맞춘 오류도 지운다
  const byChoice = (value: string) => `${values.withdrawnChoice} ${value}`;
  const [errors, setErrors] = useFieldErrors<Errors>({
    identityCheck: byChoice(values.identityCheck),
    representativeProof: byChoice(values.representativeProof),
    representativeProofNote: byChoice(
      `${values.representativeProof} ${values.representativeProofNote}`,
    ),
    withdrawnChoice: values.withdrawnChoice,
    withdrawnReason: byChoice(values.withdrawnReason),
    address,
    contents: values.contents,
    holdReason: byChoice(values.holdReason),
    objectionMethod: byChoice(values.objectionMethod),
    actionNote: byChoice(values.actionNote),
  });
  const [busy, setBusy] = useState(false);
  const [finding, setFinding] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const guard = useFormGuard();
  const focusAfterRender = useFocusAfterRender();
  const contentsId = useId();
  const identityCheckRef = useRef<HTMLTextAreaElement>(null);
  const proofRef = useRef<HTMLInputElement>(null);
  const proofNoteRef = useRef<HTMLInputElement>(null);
  const choiceRef = useRef<HTMLInputElement>(null);
  const reasonRef = useRef<HTMLTextAreaElement>(null);
  const {
    listRef: contentsRef,
    fallbackRef: addressRef,
    focusNext,
  } = useRemovedItemFocus<HTMLUListElement, HTMLInputElement>();
  const objectionRef = useRef<HTMLTextAreaElement>(null);
  const holdReasonRef = useRef<HTMLTextAreaElement>(null);
  const actionNoteRef = useRef<HTMLTextAreaElement>(null);
  const refs = {
    identityCheck: identityCheckRef,
    representativeProof: proofRef,
    representativeProofNote: proofNoteRef,
    withdrawnChoice: choiceRef,
    withdrawnReason: reasonRef,
    address: addressRef,
    contents: addressRef,
    holdReason: holdReasonRef,
    objectionMethod: objectionRef,
    actionNote: actionNoteRef,
  };
  const set =
    <K extends keyof Values>(name: K) =>
    (value: Values[K]) => {
      setValues((current) => ({ ...current, [name]: value }));
    };
  const show = (found: Errors) => {
    setErrors(found);
    const first = ORDER.find((name) => found[name] !== undefined);
    const target = first === undefined ? null : refs[first].current;
    // 서버의 오류는 확인 대화상자를 닫으면서 보인다: 대화상자가 초점을 연 버튼으로 되돌린 뒤에 옮긴다
    if (target !== null) focusAfterRender(() => target);
  };

  const choice = values.withdrawnChoice;
  // 요구한 사람이 거둬들였으면 본인 확인 방법과 서류는 선택이고 거둬들인 경로와 사유가 꼭 있다
  const withdrawing = choice === 'REQUEST_WITHDRAWN';
  const identityCheckHelp = useIdentityCheckHelp(withdrawing ? 'withdrawn' : 'decide');
  const deleting = erases(choice);
  const needsHoldReason =
    deleting &&
    values.contents.some((item) => !item.erased && item.retention === 'REASON_REQUIRED');

  const find = () => {
    if (finding) return;
    const trimmed = address.trim();
    if (trimmed === '') {
      show({ address: t('kasl.privacyRequests.contents.address.help') });
      return;
    }
    if (values.contents.length >= profile.contentLimit) {
      show({ address: t('kasl.privacyRequests.contents.limit', { limit: profile.contentLimit }) });
      return;
    }
    setFinding(true);
    api
      .withdrawnContent(trimmed)
      .then(
        (found) => {
          if (values.contents.some((item) => item.type === found.type && item.id === found.id)) {
            show({ address: t('kasl.privacyRequests.contents.duplicate') });
            return;
          }
          set('contents')([...values.contents, found]);
          setAddress('');
        },
        async (error: unknown) => {
          if (isApiError(error, 'not-found')) {
            show({ address: t('kasl.privacyRequests.contents.notFound') });
            return;
          }
          const fields = fieldErrorsFromApi<{ address: string; contents: string }>(error);
          const message = fields?.address ?? fields?.contents;
          if (message !== undefined) {
            show({ address: message });
            return;
          }
          await onFailed(error);
        },
      )
      .finally(() => {
        setFinding(false);
      });
  };

  const check = (): Errors => {
    const found: Errors = {};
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
    if (choice === '') found.withdrawnChoice = t('kasl.privacyRequests.error.withdrawnChoice');
    if (choice !== '' && choice !== 'REQUEST_WITHDRAWN') {
      if (values.withdrawnReason.trim() === '') {
        found.withdrawnReason = t('kasl.privacyRequests.error.withdrawnReason');
      }
      if (deleting && values.contents.length === 0) {
        found.contents = t('kasl.privacyRequests.error.contents');
      } else if (deleting && values.contents.some(unerasable)) {
        found.contents = t('kasl.privacyRequests.error.contentsBlocked');
      }
      if (needsHoldReason && values.holdReason.trim() === '') {
        found.holdReason = t('kasl.privacyRequests.error.holdReason');
      }
      if (choice === 'KEEP' && values.objectionMethod.trim() === '') {
        found.objectionMethod = t('kasl.privacyRequests.error.objectionMethod');
      }
    }
    return found;
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found = check();
    if (Object.keys(found).length > 0) {
      show(found);
      return;
    }
    setErrors({});
    if (deleting) {
      setConfirming(true);
      return;
    }
    send();
  };

  const send = () => {
    if (busy || choice === '') return;
    const optional = (value: string) => (value.trim() === '' ? null : value.trim());
    const withdrawn = choice !== 'REQUEST_WITHDRAWN';
    setBusy(true);
    api
      .decide(data.id, {
        identityCheck: optional(values.identityCheck),
        ...proofPayload(data.relation, values.representativeProof, values.representativeProofNote),
        // 요구한 사람이 거둬들인 것은 보통의 결과로 적는다(글을 지정하지 않는다)
        outcome: withdrawn ? null : 'WITHDRAWN',
        refusalBasis: null,
        refusalNote: null,
        objectionMethod: choice === 'KEEP' ? optional(values.objectionMethod) : null,
        actionNote: optional(values.actionNote),
        withdrawnChoice: withdrawn ? choice : null,
        withdrawnReason: withdrawn ? values.withdrawnReason.trim() : null,
        contents: withdrawn
          ? values.contents.map((item) => ({ type: item.type, id: item.id }))
          : null,
        holdReason: needsHoldReason ? optional(values.holdReason) : null,
        version: data.version,
      })
      .then(
        async (next) => {
          setConfirming(false);
          guard.saved();
          await onSaved(next);
        },
        async (error: unknown) => {
          setConfirming(false);
          const fields = fieldErrorsFromApi<Required<Values>>(error);
          const known: Errors = {};
          for (const name of ORDER) {
            const message = name === 'address' ? undefined : fields?.[name];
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

  const contentsHelpId = `${contentsId}-help`;
  const contentsErrorId = `${contentsId}-error`;
  return (
    <>
      <AdminForm guardLeave={guard} onEdit={onEdit} onSubmit={submit}>
        <Notice tone="info">{t('kasl.privacyRequests.withdrawn.intro')}</Notice>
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
          label={t('kasl.privacyRequests.field.withdrawnChoice')}
          help={t('kasl.privacyRequests.field.withdrawnChoice.help')}
          moreHelp={t('kasl.privacyRequests.field.withdrawnChoice.help.more')}
          required
          name="kasl-privacy-request-withdrawn-choice"
          value={choice}
          error={errors.withdrawnChoice}
          inputRef={choiceRef}
          onChange={(value) => {
            set('withdrawnChoice')(value as Choice);
          }}
          options={CHOICES.map((value) => ({
            value,
            label: t(`kasl.privacyRequests.withdrawnChoice.${value}`),
            ...(value === 'REQUEST_WITHDRAWN'
              ? {}
              : { help: t(`kasl.privacyRequests.withdrawnChoice.${value}.help`) }),
          }))}
        />
        {choice !== '' && choice !== 'REQUEST_WITHDRAWN' && (
          <>
            <TextAreaField
              label={t('kasl.privacyRequests.field.withdrawnReason')}
              help={t('kasl.privacyRequests.field.withdrawnReason.help')}
              moreHelp={t('kasl.privacyRequests.field.withdrawnReason.help.more')}
              required
              rows={3}
              maxLength={500}
              autoComplete="off"
              value={values.withdrawnReason}
              error={errors.withdrawnReason}
              inputRef={reasonRef}
              onChange={set('withdrawnReason')}
            />
            <fieldset
              className="border-line rounded-card flex flex-col gap-3 border p-4"
              aria-describedby={
                errors.contents === undefined
                  ? contentsHelpId
                  : `${contentsErrorId} ${contentsHelpId}`
              }
              data-kasl-privacy-request-contents=""
            >
              <legend className="px-1 font-bold">
                {t('kasl.privacyRequests.contents.legend')}
                {deleting && <RequiredMark />}
              </legend>
              <p id={contentsHelpId} className="text-text-muted">
                {t(
                  deleting
                    ? 'kasl.privacyRequests.contents.help'
                    : 'kasl.privacyRequests.contents.keepHelp',
                  { limit: profile.contentLimit },
                )}
              </p>
              <div className="flex flex-wrap items-end gap-2">
                <div className="min-w-64 grow">
                  <TextField
                    label={t('kasl.privacyRequests.contents.address')}
                    help={t('kasl.privacyRequests.contents.address.help')}
                    type="url"
                    autoComplete="off"
                    maxLength={2000}
                    value={address}
                    error={errors.address}
                    inputRef={addressRef}
                    onChange={setAddress}
                    onKeyDown={(event) => {
                      if (event.key === 'Enter') {
                        event.preventDefault();
                        find();
                      }
                    }}
                  />
                </div>
                <Button onClick={find} aria-disabled={finding ? true : undefined}>
                  {t('kasl.privacyRequests.contents.find')}
                </Button>
              </div>
              {values.contents.length === 0 ? (
                <p>{t('kasl.privacyRequests.contents.empty')}</p>
              ) : (
                <ul
                  ref={contentsRef}
                  aria-label={t('kasl.privacyRequests.contents.caption')}
                  className="flex flex-col gap-2"
                >
                  {values.contents.map((item, index) => {
                    const title =
                      item.title === ''
                        ? `${kindName(item.type, item.label)} #${item.id}`
                        : item.title;
                    const state = item.erased
                      ? t('kasl.privacyRequests.contents.erased')
                      : !item.erasable && deleting
                        ? t('kasl.privacyRequests.contents.noPermission')
                        : t(`kasl.privacyRequests.contents.${item.retention}`);
                    return (
                      <li
                        key={`${item.type}:${item.id}`}
                        className="border-line rounded-card flex flex-wrap items-start justify-between gap-2 border p-3"
                      >
                        <div className="flex flex-col gap-0.5">
                          <span className="font-bold">
                            {`${kindName(item.type, item.label)} #${item.id}`}
                            {item.publicPath === null ? '' : ` · ${item.publicPath}`}
                          </span>
                          <span className="break-words">{title}</span>
                          <span className="text-text-muted">
                            {`${t('kasl.privacyRequests.contents.col.writtenAt')}: ${formatDateTime(item.writtenAt, locale)}`}
                          </span>
                          <span
                            className={
                              deleting && unerasable(item) ? 'text-danger' : 'text-text-muted'
                            }
                          >
                            {state}
                          </span>
                        </div>
                        <Button
                          onClick={() => {
                            set('contents')(values.contents.filter((each) => each !== item));
                            focusNext(index);
                          }}
                        >
                          {t('kasl.privacyRequests.contents.remove', { title })}
                        </Button>
                      </li>
                    );
                  })}
                </ul>
              )}
              {deleting && (
                <p className="text-text-muted">{t('kasl.privacyRequests.withdrawn.reportNote')}</p>
              )}
              {errors.contents !== undefined && (
                <FieldError id={contentsErrorId}>{errors.contents}</FieldError>
              )}
            </fieldset>
            {needsHoldReason && (
              <TextAreaField
                label={t('kasl.privacyRequests.field.holdReason')}
                help={t('kasl.privacyRequests.field.holdReason.help')}
                moreHelp={t('kasl.privacyRequests.field.holdReason.help.more')}
                required
                rows={2}
                maxLength={500}
                autoComplete="off"
                value={values.holdReason}
                error={errors.holdReason}
                inputRef={holdReasonRef}
                onChange={set('holdReason')}
              />
            )}
            {choice === 'KEEP' && (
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
                inputRef={objectionRef}
                onChange={set('objectionMethod')}
              />
            )}
          </>
        )}
        <ActionNoteField
          replacing={data.actionNote !== null}
          withdrawing={withdrawing}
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
        <p role="status">{busy || finding ? t('kasl.content.working') : ''}</p>
      </AdminForm>
      <ConfirmDialog
        open={confirming}
        title={t('kasl.privacyRequests.withdrawn.confirm.title')}
        description={t('kasl.privacyRequests.withdrawn.confirm.body', {
          count: values.contents.length,
        })}
        confirmLabel={t('kasl.privacyRequests.withdrawn.confirm.action')}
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

/** 결정한 뒤의 처리와 지정한 글 (상세의 결정 단계에 보인다) */
export function WithdrawnDecisionRows({ data }: { data: PrivacyRequestDetail }) {
  const t = useKaslAdminT();
  const kindName = useKindName();
  if (data.withdrawnChoice === null) return null;
  return (
    <>
      <div className="flex flex-col gap-0.5 sm:flex-row sm:gap-4">
        <dt className="font-bold sm:w-48 sm:shrink-0">
          {t('kasl.privacyRequests.field.withdrawnChoice')}
        </dt>
        <dd>{t(`kasl.privacyRequests.withdrawnChoice.${data.withdrawnChoice}`)}</dd>
      </div>
      <div className="flex flex-col gap-0.5 sm:flex-row sm:gap-4">
        <dt className="font-bold sm:w-48 sm:shrink-0">
          {t('kasl.privacyRequests.field.withdrawnReason')}
        </dt>
        <dd className="break-words whitespace-pre-wrap">{data.withdrawnReason}</dd>
      </div>
      <div className="flex flex-col gap-0.5 sm:flex-row sm:gap-4">
        <dt className="font-bold sm:w-48 sm:shrink-0">
          {t('kasl.privacyRequests.contents.caption')}
        </dt>
        <dd>
          {data.contents.length === 0 ? (
            t('kasl.privacyRequests.none')
          ) : (
            <ul className="flex flex-col gap-1" data-kasl-privacy-request-content-results="">
              {data.contents.map((entry) => (
                <li key={`${entry.type}:${entry.contentId}`}>
                  {`${kindName(entry.type, entry.label)} #${entry.contentId}: ${t(`kasl.privacyRequests.contents.result.${entry.result}`)}`}
                </li>
              ))}
            </ul>
          )}
        </dd>
      </div>
    </>
  );
}
