import { type KaslAdminPlainKey, useKaslAdminT } from '../messages/index.ts';
import { type UseQueryResult, useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useId, useLayoutEffect, useRef, useState } from 'react';
import { useLocation } from 'react-router';
import { isApiError, isConflict } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import type { PolicyContactsView } from '../../api/types.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { FieldErrorIcon, HelpParagraph, errorClass, labelClass } from '../../ui/form.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { AdminForm, CheckboxField, RadioGroupField, TextField } from '../AdminForm.tsx';
import { Button } from '../Button.tsx';
import { useUnsavedInput } from '../LeaveGuardScope.tsx';
import { sameValues } from '../../headless/unsaved.tsx';
import { ConflictNotice, useReloadLatest } from '../content/edit.tsx';
import { useHeldDraft, useHeldForms } from '../held-forms.ts';
import { useLawBasis } from '../legal-basis.ts';
import { Notice } from '../Notice.tsx';
import { ErrorState, useBodyShown } from '../parts.tsx';
import { POLICY_CONTACTS_SECTION_ID, POLICY_CONTACTS_URL, useSiteApi } from './site-api.ts';

/** 이 구역이 다루는 설정 키. 설정 카드 목록에서는 뺀다(여러 칸을 함께 검사하고 저장한다) */
export const POLICY_CONTACT_SETTING_KEYS: ReadonlySet<string> = new Set([
  'kasl.legal.processor-name',
  'kasl.legal.privacy-officer.name',
  'kasl.legal.privacy-officer.title',
  'kasl.legal.privacy-officer.phone',
  'kasl.legal.privacy-officer.email',
  'kasl.legal.privacy-officer.department',
  'kasl.legal.access-request.department',
  'kasl.legal.access-request.contact',
  'kasl.legal.no-department',
]);

const FIELDS = [
  'processorName',
  'officerName',
  'officerTitle',
  'officerPhone',
  'officerEmail',
  'officerDepartment',
  'accessDepartment',
  'accessContact',
] as const;
type Field = (typeof FIELDS)[number];
type Values = Record<Field, string>;

/** 서버가 알려 준 빈 값(`missingRequired`·`missingRecommended`)의 이름. 상태 줄에 글로 보인다 */
const MISSING_LABEL: Partial<Record<string, KaslAdminPlainKey>> = {
  processorName: 'kasl.policyContacts.missing.processorName',
  officerIdentity: 'kasl.policyContacts.missing.officerIdentity',
  officerContact: 'kasl.policyContacts.missing.officerContact',
  officerName: 'kasl.policyContacts.missing.officerName',
  officerDepartment: 'kasl.policyContacts.missing.officerDepartment',
  officerPhone: 'kasl.policyContacts.missing.officerPhone',
  officerEmail: 'kasl.policyContacts.missing.officerEmail',
};

/** 서버가 받는 길이(`PolicyContacts`). 글자 수를 칸 아래에 보인다 */
const MAX_LENGTH: Record<Field, number> = {
  processorName: 100,
  officerName: 50,
  officerTitle: 50,
  officerPhone: 50,
  officerEmail: 254,
  officerDepartment: 200,
  accessDepartment: 200,
  accessContact: 200,
};

/** 처리자 이름 칸의 이름은 운영 주체의 종류에 따라 다르다. 공공기관은 지원하지 않아 비영리와 같다 */
const NAME_LABEL = {
  commercial: 'kasl.policyContacts.processorName.commercial',
  nonprofit: 'kasl.policyContacts.processorName.nonprofit',
} as const;

function valuesOf(view: PolicyContactsView): Values {
  return {
    processorName: view.processorNameStored ? (view.processorName ?? '') : '',
    officerName: view.officerName,
    officerTitle: view.officerTitle,
    officerPhone: view.officerPhone,
    officerEmail: view.officerEmail,
    officerDepartment: view.officerDepartment,
    accessDepartment: view.accessDepartment,
    accessContact: view.accessContact,
  };
}

/**
 * 사이트 설정 "개인정보 처리방침" 탭의 "개인정보 처리방침에 적는 정보" 구역 (최고관리자).
 *
 * - 개인정보처리자 이름, 개인정보 보호책임자(성명·직위·전화번호·이메일·담당부서), 열람 청구 접수 부서(부서·연락처)를 한 곳에서 적는다.
 *   처리방침·아동용 안내·내부 관리계획의 초안이 같은 값을 쓰고, 바뀌면 시행 중인 문서에 "갱신 필요"가 뜬다.
 * - 처리자 이름의 처음 값은 설정 파일(`kasl.legal.processor-name`, 새 사이트 생성기의 질문)이다. 여기 적으면 그 값이 우선하고,
 *   비우면 설정 파일의 값으로 돌아간다. 설정 파일에도 없으면 비울 수 없다.
 * - 보호책임자와 접수 부서는 여기에서만 받는다: 개인정보라 저장소의 설정 파일에 두지 않고, 담당자가 바뀌면 바로 고칠 수 있어야 한다.
 * - 화면이 읽은 뒤 다른 관리자가 먼저 바꿨으면(409) 쓰던 칸을 그대로 두고 알린다. [최신 내용 다시 불러오기]를 누를 때만 지금 값으로
 *   다시 채운다(`useHeldForms`). 결과는 버튼 아래 상태 줄이 알린다.
 * - 처리방침 화면의 "사이트 설정에서 입력" 링크는 이 구역(`#kasl-policy-contacts`)으로 와서 제목에 초점을 둔다.
 * - 맨 위의 상태 줄이 필수 항목(법 제30조 ① 6호: 처리자 이름, 성명이나 부서 이름, 전화번호나 이메일)의 남은 것을 경고 상자로 알리고, 모두 채운 뒤에는 권장 항목(작성지침 72쪽: 성명과 부서, 전화번호와 이메일 모두)의 남은 것을 선택이라고 알린다.
 *   판정은 서버의 것이다(저장한 값 기준).
 *   "둘 가운데 하나"인 칸에는 필수 별표를 붙이지 않고, 둘 다 비운 채 저장을 누르면 묶음 설명 아래에 오류로 알려 두 칸의 설명에 잇는다.
 *   저장을 누르기 전에는 묶음의 설명만 안내한다.
 * - 담당부서가 따로 없으면 담당부서 칸 위의 "담당부서가 따로 없습니다"를 고른다. 고르면 그 칸을 비우고 쓸 수 없게 하며(감추지
 *   않는다), 저장하기 전에 풀면 적혀 있던 값이 다시 보인다. 처리방침의 보호책임자 항목에는 보호책임자만 적힌다. 고른 것은 설정
 *   변경 기록에 남는다. 법은 "보호책임자의 성명 또는 부서"를 요구하고 부서가 없을 때를 정하지 않았다.
 * - 열람 청구 접수 부서는 그 선택과 상관없이 적는다: 담당부서(법 제30조 ① 6호)와 열람청구를 접수·처리하는 부서(표준 개인정보
 *   보호지침 제19조 16호)는 다른 기재 사항이고, 담당부서가 없어도 고객지원 부서가 열람 청구를 받을 수 있다.
 * - 열람 청구를 보호책임자(담당부서)의 연락처로 함께 받으면 그 묶음의 체크박스를 고른다(부서가 비어 있으면 처음부터 골라져 있다). 두 칸은
 *   감추지 않고 비워 쓸 수 없게 하며, 저장하기 전에 풀면 적혀 있던 값이 다시 보인다. 풀면 부서 이름이 필수다. 따로 저장하는 값은 없다:
 *   저장한 부서 이름이 비어 있으면 함께 받는 것이다. 부서의 연락처는 선택이다(지침이 요구하는 것은 부서이고 초안은 이름만으로 쓴다).
 * - 처리자 이름을 바꾸면 "상호만 바뀜"과 "영업양도·합병 등" 가운데 사유를 고른다(감사 기록에 남는다). 영업양도·합병이면
 *   정보주체에게 미리 알려야 하는 사항과 방법(법 제27조, 시행령 제29조)을 이 자리에서 안내한다.
 */
export function PolicyContactsSection() {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const contacts = useQuery({
    queryKey: apiKey(POLICY_CONTACTS_URL),
    queryFn: ({ signal }) => api.policyContacts(signal),
  });
  if (contacts.data === undefined) {
    if (!contacts.isError) return null;
    // 실패하면 구역을 숨기지 않고 알린다(처리방침에 적는 정보가 없는 것처럼 보이지 않게)
    return (
      <section
        aria-labelledby={`${POLICY_CONTACTS_SECTION_ID}-title`}
        id={POLICY_CONTACTS_SECTION_ID}
        className="border-line rounded-card flex flex-col gap-4 border p-4"
        data-kasl-policy-contacts=""
      >
        <h2 id={`${POLICY_CONTACTS_SECTION_ID}-title`} className="text-lg font-bold">
          {t('kasl.policyContacts.title')}
        </h2>
        <ErrorState error={contacts.error} onRetry={() => void contacts.refetch()} />
      </section>
    );
  }
  return (
    <section
      aria-labelledby={`${POLICY_CONTACTS_SECTION_ID}-title`}
      id={POLICY_CONTACTS_SECTION_ID}
      className="border-line rounded-card flex flex-col gap-4 border p-4"
      data-kasl-policy-contacts=""
    >
      {/* 저장해도 다시 만들지 않는다: 상태 줄이 남아야 한다 */}
      <ContactsForm view={contacts.data} query={contacts} />
    </section>
  );
}

/**
 * 처리자 이름을 바꾼 사유를 물어야 하는지. 저장하면 쓰일 이름(비우면 설정 파일의 값)이 지금 이름과 다르고, 시행하거나 예약한 문서가 하나라도
 * 있을 때(문서로 운영을 시작한 사이트)만 묻는다. 그 전에는 처음 정하는 것이다(설정 파일의 값을 처음 고칠 때도)
 */
export function nameChangeAsked(
  view: Pick<
    PolicyContactsView,
    'processorName' | 'configuredProcessorName' | 'processorNameInEffect'
  >,
  input: string,
): boolean {
  if (!view.processorNameInEffect || view.processorName === null) return false;
  const next = input.trim() === '' ? view.configuredProcessorName : input.trim();
  return next !== null && next !== view.processorName;
}

function ContactsForm({
  view,
  query,
}: {
  view: PolicyContactsView;
  query: UseQueryResult<PolicyContactsView>;
}) {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const queryClient = useQueryClient();
  const location = useLocation();
  const status = useActionStatus();
  const reloadLatest = useReloadLatest();
  const forms = useHeldForms(view, (each) => each.version);
  const form = forms.form('edit');
  const saved = {
    fields: valuesOf(form.data),
    noDepartment: form.data.noDepartment,
    // 접수 부서를 적지 않은 것이 보호책임자(담당부서)의 연락처로 함께 받는다는 뜻이다(서버의 `accessByOfficer`와 같다)
    accessByOfficer: form.data.accessDepartment === '',
    // 처리자 이름이 바뀐 사유
    nameChange: '',
  };
  const { values: draft, change: edit } = useHeldDraft(form, saved);
  useUnsavedInput(!sameValues(draft, saved));
  const { fields: values, noDepartment, accessByOfficer, nameChange } = draft;
  // 담당부서가 따로 없거나 열람 청구를 보호책임자가 함께 받으면 그 칸은 빈 값으로 보이고 저장된다. 적혀 있던 값은 `values`에 남겨 저장하기 전에 풀면 되살린다
  // (저장하면 서버의 빈 값으로 바뀐다)
  const cleared = (name: Field) =>
    name === 'officerDepartment'
      ? noDepartment
      : (name === 'accessDepartment' || name === 'accessContact') && accessByOfficer;
  const valueOf = (name: Field) => (cleared(name) ? '' : values[name]);
  // 상태 줄과 남은 일 안내는 저장한 값의 판정(서버)을 보인다. 저장하거나 다시 읽으면 바뀐다
  const missing = { required: view.missingRequired, recommended: view.missingRecommended };
  const groupId = useId();
  const [errors, setErrors] = useState<Partial<Record<Field, string>>>({});
  const [busy, setBusy] = useState(false);
  /** 저장을 눌렀는지. 누르기 전에는 빠진 것을 오류로 보이지 않는다(묶음의 설명이 안내한다) */
  const [attempted, setAttempted] = useState(false);
  const [nameChangeError, setNameChangeError] = useState<string>();
  const nameChangeRef = useRef<HTMLInputElement>(null);
  // 사유 칸이 다시 읽은 조회 값으로 새로 그려진 뒤 초점을 옮겨야 하는지(화면을 연 뒤 다른 관리자가 문서를 시행한 경우)
  const focusNameChangePending = useRef(false);
  const lawBasis = useLawBasis();
  const headingRef = useRef<HTMLHeadingElement>(null);
  const refs = useRef<Partial<Record<Field, HTMLInputElement | null>>>({});

  const shown = useBodyShown();
  // 처리방침 화면의 링크로 왔으면 이 구역의 제목으로 초점을 옮긴다(화면 낭독기가 어디로 왔는지 읽는다). 화면이 구역의 첫 응답을
  // 기다리며 감춰 둔 동안에는 옮길 수 없으므로 보인 뒤에 한다
  useLayoutEffect(() => {
    if (
      !shown ||
      location.hash !== `#${POLICY_CONTACTS_SECTION_ID}` ||
      headingRef.current === null
    ) {
      return;
    }
    headingRef.current.scrollIntoView({ block: 'start' });
    focusByCode(headingRef.current);
  }, [shown, location.hash]);

  // 서버는 소문자 이름을 준다. 영리가 아니면(공공기관과 모르는 값도) 비영리의 칸 이름을 쓴다
  const nameLabel = t(
    view.organizationType === 'commercial' ? NAME_LABEL.commercial : NAME_LABEL.nonprofit,
  );

  // 저장하면 쓰일 이름(비우면 설정 파일의 값)이 지금 이름과 다르면 바꾼 사유를 묻는다. 시행하거나 예약한 문서가 없으면 아직 운영
  // 전이라 처음 정하는 것이므로 묻지 않는다(서버와 같은 규칙). 다른 관리자가 먼저 바꿨으면 저장이 막히므로 다시 불러올 때까지 묻지 않는다
  const renamed = !forms.stale && nameChangeAsked(view, values.processorName);

  useLayoutEffect(() => {
    if (!focusNameChangePending.current || nameChangeRef.current === null) return;
    focusNameChangePending.current = false;
    focusByCode(nameChangeRef.current);
  });

  const change = (field: Field) => (value: string) => {
    edit({ fields: { ...values, [field]: value } });
    setErrors((current) => ({ ...current, [field]: undefined }));
    status.markDirty();
  };

  const save = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    setAttempted(true);
    setErrors({});
    setNameChangeError(undefined);
    if (renamed && nameChange === '') {
      const message = t('kasl.policyContacts.nameChange.required');
      setNameChangeError(message);
      announce(message, 'assertive');
      if (nameChangeRef.current !== null) focusByCode(nameChangeRef.current);
      return;
    }
    setBusy(true);
    status.start();
    api
      .updatePolicyContacts({
        ...Object.fromEntries(FIELDS.map((field) => [field, valueOf(field).trim()])),
        // 고치기 시작한 때의 버전: 그 사이 다른 관리자가 바꿨으면 서버가 409로 막는다
        version: form.data.version,
        noDepartment,
        accessByOfficer,
        ...(renamed ? { nameChange } : {}),
      })
      .then(
        (next) => {
          // 같은 화면에 머물므로 결과는 상태 줄만 알린다. 칸은 새 버전이 오면 저장한 값으로 다시 채워진다
          form.edit(false);
          status.succeed();
          queryClient.setQueryData(apiKey(POLICY_CONTACTS_URL), next);
        },
        async (error: unknown) => {
          if (isApiError(error, 'validation')) {
            const found: Partial<Record<Field, string>> = {};
            for (const item of error.fieldErrors) {
              if ((FIELDS as readonly string[]).includes(item.field)) {
                found[item.field as Field] ??= item.message;
              }
            }
            const changeError = error.fieldErrors.find((item) => item.field === 'nameChange');
            if (changeError !== undefined) {
              if (!renamed) {
                // 화면을 연 뒤 다른 관리자가 문서를 시행·예약해 서버가 사유를 묻는다: 조회 값을 다시 읽어 사유 칸을 그린다
                await queryClient.invalidateQueries({ queryKey: apiKey(POLICY_CONTACTS_URL) });
                const fresh = queryClient.getQueryData<PolicyContactsView>(
                  apiKey(POLICY_CONTACTS_URL),
                );
                if (fresh !== undefined && fresh.version !== form.data.version) {
                  // 연락처도 다른 관리자가 바꿨다: 409와 같이 쓰던 칸을 두고 알린다(보낸 값으로 덮어쓰지 않게)
                  status.fail(
                    `${t('kasl.policyContacts.changedMeanwhile')} ${t('kasl.content.conflict.status')}`,
                  );
                  return;
                }
                if (fresh === undefined || !nameChangeAsked(fresh, values.processorName)) {
                  // 다시 읽어도 사유 칸이 생기지 않으면 칸에 보일 수 없으므로 상태 줄로 알린다
                  status.fail(changeError.message);
                  return;
                }
              }
              setNameChangeError(changeError.message);
              announce(changeError.message, 'assertive');
              focusNameChangePending.current = true;
              if (nameChangeRef.current !== null) {
                focusNameChangePending.current = false;
                focusByCode(nameChangeRef.current);
              }
              status.failAtField();
              return;
            }
            const first = FIELDS.find((field) => found[field] !== undefined);
            if (first !== undefined) {
              setErrors(found);
              announce(found[first] ?? '', 'assertive');
              const input = refs.current[first];
              if (input !== null && input !== undefined) focusByCode(input);
              status.failAtField();
              return;
            }
          }
          if (isConflict(error)) {
            // 다른 관리자가 먼저 바꿨다: 지금 값을 다시 읽고 서버의 이유와 함께 알린다. 쓰던 칸은 그대로 둔다
            const kept =
              (await forms.conflict(() => query.refetch()).catch(() => undefined)) === 'kept';
            status.fail(error, { reloaded: true, kept });
            return;
          }
          status.fail(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const field = (
    name: Field,
    label: string,
    options: {
      help?: string;
      autoComplete: string;
      type?: string;
      required?: boolean;
      describedBy?: string;
      disabled?: boolean;
    },
  ) => (
    <TextField
      label={label}
      {...(options.help === undefined ? {} : { help: options.help })}
      {...(options.type === undefined ? {} : { type: options.type })}
      {...(options.required === true ? { required: true } : {})}
      {...(options.describedBy === undefined ? {} : { describedBy: options.describedBy })}
      {...(options.disabled === true ? { disabled: true } : {})}
      autoComplete={options.autoComplete}
      maxLength={MAX_LENGTH[name]}
      value={valueOf(name)}
      error={errors[name]}
      inputRef={(element) => {
        refs.current[name] = element;
      }}
      onChange={change(name)}
    />
  );

  const itemsText = (items: readonly string[]) =>
    items
      .flatMap((item) => {
        const label = MISSING_LABEL[item];
        return label === undefined ? [] : [t(label)];
      })
      .join(', ');
  // 필수가 남았으면 그것만 알린다: 권장은 필수를 채운 뒤에 고를 일이다
  const statusText =
    missing.required.length > 0
      ? t('kasl.policyContacts.status.required', { items: itemsText(missing.required) })
      : missing.recommended.length > 0
        ? t('kasl.policyContacts.status.recommended', { items: itemsText(missing.recommended) })
        : t('kasl.policyContacts.status.done');
  // "둘 가운데 하나"를 채우지 않은 채 저장을 눌렀으면 오류로 알리고, 하나를 채우면 바로 거둔다
  const bothBlank = (one: Field, other: Field) =>
    attempted && valueOf(one).trim() === '' && valueOf(other).trim() === '';
  const identityHint = bothBlank('officerName', 'officerDepartment');
  const contactHint = bothBlank('officerPhone', 'officerEmail');
  const identityDescribedBy = [`${groupId}-desc`, identityHint ? `${groupId}-identity` : null]
    .filter((id) => id !== null)
    .join(' ');
  const contactDescribedBy = [`${groupId}-desc`, contactHint ? `${groupId}-contact` : null]
    .filter((id) => id !== null)
    .join(' ');

  return (
    <>
      <h2
        id={`${POLICY_CONTACTS_SECTION_ID}-title`}
        ref={headingRef}
        tabIndex={-1}
        className="text-lg font-bold"
      >
        {t('kasl.policyContacts.title')}
      </h2>
      <HelpParagraph
        className="text-text-muted"
        subject={t('kasl.policyContacts.title')}
        moreHelp={t('kasl.policyContacts.description.more')}
        basis={lawBasis(
          'pipa',
          t('kasl.policyContacts.description.basis.article'),
          t('kasl.policyContacts.description.basis.summary'),
        )}
      >
        {t('kasl.policyContacts.description')}
      </HelpParagraph>
      <div data-kasl-policy-contacts-status="">
        {missing.required.length > 0 ? (
          <Notice tone="warning">
            <p>{statusText}</p>
          </Notice>
        ) : (
          <p>{statusText}</p>
        )}
      </div>
      {forms.stale && (
        <ConflictNotice
          onReload={() => {
            reloadLatest(query, () => {
              forms.discard();
              setErrors({});
              setNameChangeError(undefined);
              setAttempted(false);
              status.reset();
            });
          }}
        />
      )}
      <AdminForm onSubmit={save}>
        {field('processorName', nameLabel, {
          help:
            view.configuredProcessorName === null
              ? t('kasl.policyContacts.processorName.help')
              : t('kasl.policyContacts.processorName.helpConfigured', {
                  name: view.configuredProcessorName,
                }),
          autoComplete: 'organization',
          required: view.configuredProcessorName === null,
        })}
        {renamed && (
          <>
            <RadioGroupField
              label={t('kasl.policyContacts.nameChange.legend')}
              help={t('kasl.policyContacts.nameChange.help', { from: view.processorName ?? '' })}
              basis={lawBasis(
                'pipa',
                t('kasl.policyContacts.transfer.article'),
                t('kasl.policyContacts.transfer.summary'),
              )}
              name="kasl-policy-name-change"
              required
              value={nameChange}
              error={nameChangeError}
              inputRef={nameChangeRef}
              options={[
                { value: 'rename', label: t('kasl.policyContacts.nameChange.rename') },
                { value: 'transfer', label: t('kasl.policyContacts.nameChange.transfer') },
              ]}
              onChange={(value) => {
                edit({ nameChange: value });
                setNameChangeError(undefined);
                status.markDirty();
              }}
            />
            {nameChange === 'transfer' && (
              <Notice tone="warning" title={t('kasl.policyContacts.transfer.title')}>
                <p>{t('kasl.policyContacts.transfer.body')}</p>
                <p className="mt-1">{t('kasl.policyContacts.transfer.how')}</p>
              </Notice>
            )}
          </>
        )}
        <fieldset className="flex flex-col gap-4" aria-describedby={`${groupId}-desc`}>
          <legend className={`mb-2 ${labelClass}`}>
            {t('kasl.policyContacts.officer.legend')}
          </legend>
          <p id={`${groupId}-desc`}>{t('kasl.policyContacts.officer.group')}</p>
          {(identityHint || contactHint) && (
            <div className="flex flex-col gap-1" data-kasl-policy-contacts-hints="">
              {identityHint && (
                <p id={`${groupId}-identity`} className={errorClass}>
                  <FieldErrorIcon />
                  {t('kasl.policyContacts.officer.hint.identity')}
                </p>
              )}
              {contactHint && (
                <p id={`${groupId}-contact`} className={errorClass}>
                  <FieldErrorIcon />
                  {t('kasl.policyContacts.officer.hint.contact')}
                </p>
              )}
            </div>
          )}
          <HelpParagraph
            className="text-text-muted"
            subject={t('kasl.policyContacts.officer.legend')}
            moreHelp={t('kasl.policyContacts.officer.help.more')}
            basis={lawBasis(
              'pipa',
              t('kasl.policyContacts.officer.help.basis.article'),
              t('kasl.policyContacts.officer.help.basis.summary'),
            )}
          >
            {t('kasl.policyContacts.officer.help')}
          </HelpParagraph>
          {field('officerName', t('kasl.policyContacts.officer.name'), {
            autoComplete: 'off',
            describedBy: identityDescribedBy,
          })}
          {field('officerTitle', t('kasl.policyContacts.officer.title'), { autoComplete: 'off' })}
          <CheckboxField
            label={t('kasl.policyContacts.noDepartment')}
            help={t('kasl.policyContacts.noDepartment.help')}
            moreHelp={t('kasl.policyContacts.noDepartment.more')}
            value={noDepartment}
            onChange={(value) => {
              edit({ noDepartment: value });
              setErrors(({ officerDepartment: _department, ...rest }) => rest);
              status.markDirty();
            }}
          />
          {field('officerDepartment', t('kasl.policyContacts.officer.department'), {
            help: t('kasl.policyContacts.officer.department.help'),
            autoComplete: 'off',
            // 쓸 수 없는 칸에는 "둘 가운데 하나를 입력" 안내를 잇지 않는다(성명 칸에만 남는다)
            ...(noDepartment ? { disabled: true } : { describedBy: identityDescribedBy }),
          })}
          {field('officerPhone', t('kasl.policyContacts.officer.phone'), {
            autoComplete: 'off',
            type: 'tel',
            describedBy: contactDescribedBy,
          })}
          {field('officerEmail', t('kasl.policyContacts.officer.email'), {
            autoComplete: 'off',
            type: 'email',
            describedBy: contactDescribedBy,
          })}
        </fieldset>
        <fieldset className="flex flex-col gap-4">
          <legend className={`mb-2 ${labelClass}`}>{t('kasl.policyContacts.access.legend')}</legend>
          <HelpParagraph
            className="text-text-muted"
            subject={t('kasl.policyContacts.access.legend')}
            basis={lawBasis(
              'privacyGuideline',
              t('kasl.policyContacts.access.help.basis.article'),
              t('kasl.policyContacts.access.help.basis.summary'),
            )}
          >
            {t('kasl.policyContacts.access.help')}
          </HelpParagraph>
          <CheckboxField
            label={t('kasl.policyContacts.access.byOfficer')}
            help={t('kasl.policyContacts.access.byOfficer.help')}
            value={accessByOfficer}
            onChange={(value) => {
              edit({ accessByOfficer: value });
              setErrors(
                ({ accessDepartment: _department, accessContact: _contact, ...rest }) => rest,
              );
              status.markDirty();
            }}
          />
          {field('accessDepartment', t('kasl.policyContacts.access.department'), {
            autoComplete: 'off',
            ...(accessByOfficer ? { disabled: true } : { required: true }),
          })}
          {field('accessContact', t('kasl.policyContacts.access.contact'), {
            help: t('kasl.policyContacts.access.contact.help'),
            autoComplete: 'off',
            disabled: accessByOfficer,
          })}
        </fieldset>
        <div className="flex flex-col gap-2">
          <div>
            <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
              {t('kasl.policyContacts.save')}
            </Button>
          </div>
          <ActionStatus state={status.state} />
        </div>
      </AdminForm>
    </>
  );
}
