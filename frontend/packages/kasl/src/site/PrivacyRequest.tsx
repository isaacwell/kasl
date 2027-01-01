import { NOTICE_BODY_CLASS, ToneIcon } from '../ui/Alert.tsx';
import { NewWindowLink } from '../headless/NewWindowLink.tsx';
import { FieldErrorIcon } from '../ui/form.tsx';
import { usePublicCount } from '../ui/public-count.tsx';
import { useQuery } from '@tanstack/react-query';
import {
  Fragment,
  type ComponentType,
  type ReactNode,
  type RefCallback,
  useId,
  useLayoutEffect,
  useRef,
  useState,
} from 'react';
import { type ApiClient, api } from '../api/client.ts';
import { isApiError, isRateLimited } from '../api/errors.ts';
import { apiQuery, isLoadFailed } from '../api/query.ts';
import type {
  PrivacyRequestReceipt,
  PrivacyRequestSubmitRequest,
  PublicPrivacyRequestProfile,
} from '../api/types.ts';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { announce } from '../headless/a11y/live-region.tsx';
import { type FormErrors, groupedErrorProps, useField, useForm } from '../headless/form.ts';
import { useHydrated, useSubmitWhenReady } from '../headless/hydrated.ts';
import { formatDate } from '../i18n/format.ts';
import { useKaslT, useLocale } from '../i18n/react.tsx';
import { PageHeading, useApiUrl, useLocalePath } from '../routing/RouterShell.tsx';
import { useLeaveConfirm } from './leave-confirm.ts';
import { PRIVACY_POLICY_PATH } from './PrivacyPolicy.tsx';

/*
 * 방문자의 개인정보 열람·정정·삭제·처리정지 요구 화면 (개인정보 보호법 제38조 ④, 시행령 제41조 ② 2호·3호, 제43조 ①, 제44조 ①).
 *
 * 홈페이지로 개인정보를 받는 사이트는 홈페이지로도 요구를 받아야 한다. 코어가 모든 사이트에 이 주소를 더한다(끌 수 없다).
 * 제출은 바로 정보주체 요구 기록이 되고(받은 날 오늘, 경로 홈페이지), 담당자가 연락해 본인을 확인한 뒤 처리한다.
 * 동의 체크박스는 두지 않는다: 요구의 처리는 법령상 의무라(제15조 ① 2호) 동의가 근거가 아니다. 대신 칸 아래에 받는 항목·목적·보관을 적는다.
 * 신분증 사본이나 주민등록번호는 받지 않는다(칸도 없고, 적지 말라고 안내한다).
 */

/** 제출의 공개 API (`POST`, CSRF 필요) */
export const PRIVACY_REQUEST_SUBMIT_URL = '/api/public/privacy-requests';

/** 화면이 기대는 값의 공개 API (`GET`): 답할 기한 일수, 처리 기록의 보관 해 수 */
export const PRIVACY_REQUEST_PROFILE_URL = `${PRIVACY_REQUEST_SUBMIT_URL}/profile`;

/** 고를 수 있는 요구 종류 (서버 `PrivacyRequest.Kind`) */
export const PRIVACY_REQUEST_ONLINE_KINDS = [
  'ACCESS',
  'CORRECTION',
  'DELETION',
  'SUSPENSION',
  'CONSENT_WITHDRAWAL',
  'OTHER',
] as const satisfies readonly NonNullable<PrivacyRequestSubmitRequest['kinds']>[number][];

/** 요구한 사람 (서버 `PrivacyRequest.Relation`) */
export const PRIVACY_REQUEST_ONLINE_RELATIONS = [
  'SELF',
  'LEGAL_REPRESENTATIVE',
  'OTHER_LEGAL_REPRESENTATIVE',
  'DELEGATE',
] as const satisfies readonly NonNullable<PrivacyRequestSubmitRequest['relation']>[];

type Kind = (typeof PRIVACY_REQUEST_ONLINE_KINDS)[number];
type Relation = (typeof PRIVACY_REQUEST_ONLINE_RELATIONS)[number];

/** 길이의 상한 (서버 `PrivacyRequests.ONLINE_*_MAX`) */
const DETAIL_MAX = 1000;
const NAME_MAX = 100;
const CONTACT_MAX = 200;

const EMAIL = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;
const PHONE = /^[0-9+()\- ]+$/;

/** 이메일 주소나 전화번호(숫자 8~15자)처럼 보이는지. 서버 `PrivacyRequests.contactLooksValid`와 같다 */
export function contactLooksValid(contact: string): boolean {
  if (EMAIL.test(contact)) return true;
  if (!PHONE.test(contact)) return false;
  const digits = contact.replace(/[^0-9]/g, '').length;
  return digits >= 8 && digits <= 15;
}

interface Values {
  kinds: Kind[];
  relation: Relation | '';
  requestDetail: string;
  requesterName: string;
  requesterContact: string;
}

const EMPTY: Values = {
  kinds: [],
  relation: '',
  requestDetail: '',
  requesterName: '',
  requesterContact: '',
};

type Translate = ReturnType<typeof useKaslT>;

function validate(values: Values, t: Translate): FormErrors<Values> {
  const errors: Partial<Record<keyof Values, string>> = {};
  if (values.kinds.length === 0) errors.kinds = t('kasl.privacyRequest.error.kinds');
  if (values.relation === '') errors.relation = t('kasl.privacyRequest.error.relation');
  const text = (
    name: 'requestDetail' | 'requesterName' | 'requesterContact',
    max: number,
    empty: string,
  ) => {
    const value = values[name].trim();
    if (value === '') errors[name] = empty;
    else if (value.length > max)
      errors[name] = t('kasl.privacyRequest.error.tooLong', { max, length: value.length });
  };
  text('requestDetail', DETAIL_MAX, t('kasl.privacyRequest.error.requestDetail'));
  text('requesterName', NAME_MAX, t('kasl.privacyRequest.error.requesterName'));
  text('requesterContact', CONTACT_MAX, t('kasl.privacyRequest.error.requesterContact'));
  if (errors.requesterContact === undefined && !contactLooksValid(values.requesterContact.trim())) {
    errors.requesterContact = t('kasl.privacyRequest.error.requesterContact');
  }
  return errors;
}

/** 모양을 주지 않은 화면 */
const NO_CLASS_NAMES: PrivacyRequestClassNames = { link: undefined };

export interface PrivacyRequestClassNames {
  root?: string | undefined;
  title?: string | undefined;
  /** 위 안내(할 수 있는 요구, 기한, 본인 확인) */
  intro?: string | undefined;
  introList?: string | undefined;
  /** 신분증 사본·주민등록번호를 보내지 말라는 주의 */
  warning?: string | undefined;
  form?: string | undefined;
  field?: string | undefined;
  /** 체크박스·라디오 묶음 */
  fieldset?: string | undefined;
  legend?: string | undefined;
  label?: string | undefined;
  required?: string | undefined;
  help?: string | undefined;
  input?: string | undefined;
  textarea?: string | undefined;
  checkRow?: string | undefined;
  check?: string | undefined;
  checkLabel?: string | undefined;
  error?: string | undefined;
  /** 받는 항목·목적·근거·보관 */
  privacy?: string | undefined;
  privacyTitle?: string | undefined;
  privacyList?: string | undefined;
  privacyTerm?: string | undefined;
  privacyValue?: string | undefined;
  /** 빠뜨리면 링크가 본문과 구분되지 않으므로 반드시 적는다 */
  link: string | undefined;
  submit?: string | undefined;
  submitError?: string | undefined;
  done?: string | undefined;
  doneTitle?: string | undefined;
  doneList?: string | undefined;
}

export interface PrivacyRequestPageProps {
  /** 불러오는 동안 그릴 사이트의 화면 */
  loading: ComponentType;
  /** 불러오지 못했을 때 그릴 사이트의 화면 */
  failed: ComponentType<{ onRetry: () => void }>;
  classNames?: PrivacyRequestClassNames;
  /** 기본은 코어의 API 클라이언트(CSRF를 처리한다) */
  client?: ApiClient;
}

interface Done {
  receipt: PrivacyRequestReceipt;
  contact: string;
}

/** 접수 완료: 접수 번호, 받은 날, 결과를 받을 기한, 입력한 연락처와 본인 확인 연락 안내. 글자로 보인다(낭독기 알림만 두지 않는다) */
function Receipt({ done, classNames }: { done: Done; classNames: PrivacyRequestClassNames }) {
  const t = useKaslT();
  const locale = useLocale();
  const titleRef = useRef<HTMLHeadingElement>(null);
  useLayoutEffect(() => {
    if (titleRef.current === null) return;
    focusByCode(titleRef.current);
    announce(t('kasl.privacyRequest.done.title'));
  }, [t]);
  const { receipt, contact } = done;
  return (
    <div className={classNames.done} data-kasl-privacy-request-done="">
      <ToneIcon tone="success" />
      <div className={NOTICE_BODY_CLASS}>
        <h2 ref={titleRef} tabIndex={-1} className={classNames.doneTitle}>
          {t('kasl.privacyRequest.done.title')}
        </h2>
        <dl className={classNames.doneList}>
          {receipt.id !== null && (
            <>
              <dt className={classNames.privacyTerm}>{t('kasl.privacyRequest.done.number')}</dt>
              <dd className={classNames.privacyValue}>{receipt.id}</dd>
            </>
          )}
          <dt className={classNames.privacyTerm}>{t('kasl.privacyRequest.done.receivedOn')}</dt>
          <dd className={classNames.privacyValue}>{formatDate(receipt.receivedOn, locale)}</dd>
          <dt className={classNames.privacyTerm}>{t('kasl.privacyRequest.done.dueOn')}</dt>
          <dd className={classNames.privacyValue}>
            {t('kasl.privacyRequest.done.dueOnValue', {
              date: formatDate(receipt.dueOn, locale),
            })}
          </dd>
          <dt className={classNames.privacyTerm}>{t('kasl.privacyRequest.done.contact')}</dt>
          <dd className={classNames.privacyValue}>{contact}</dd>
        </dl>
        <p>{t('kasl.privacyRequest.done.next')}</p>
      </div>
    </div>
  );
}

interface GroupProps<Value extends string> {
  legend: string;
  help?: string | undefined;
  type: 'checkbox' | 'radio';
  name: string;
  options: readonly Value[];
  label: (value: Value) => string;
  checked: (value: Value) => boolean;
  onToggle: (value: Value, checked: boolean) => void;
  error: string | undefined;
  inputRef: RefCallback<HTMLElement>;
  after?: ReactNode;
  classNames: PrivacyRequestClassNames;
}

/** 체크박스·라디오 묶음: 묶음 이름(`legend`), 필수 글자, 도움말, 묶음의 오류. 오류가 나면 첫 선택지로 초점이 간다 */
function Group<Value extends string>({
  legend,
  help,
  type,
  name,
  options,
  label,
  checked,
  onToggle,
  error,
  inputRef,
  after,
  classNames,
}: GroupProps<Value>) {
  const t = useKaslT();
  const id = useId();
  const helpId = `${id}-help`;
  const errorId = `${id}-error`;
  const invalid = error === undefined ? undefined : true;
  const describedBy =
    // 체크박스 묶음의 오류는 첫 항목이 알린다(`groupedErrorProps`)
    [type === 'radio' && invalid ? errorId : null, help === undefined ? null : helpId]
      .filter((value) => value !== null)
      .join(' ') || undefined;
  return (
    <fieldset
      className={classNames.fieldset}
      aria-describedby={describedBy}
      // fieldset의 group 역할은 필수·오류 상태를 받지 않는다: 라디오는 radiogroup으로, 체크박스는 첫 항목이 알린다
      {...(type === 'radio'
        ? { role: 'radiogroup', 'aria-required': true, 'aria-invalid': invalid }
        : {})}
    >
      <legend className={classNames.legend}>
        {legend}
        <span className={classNames.required}>{` (${t('kasl.a11y.required')})`}</span>
      </legend>
      {help !== undefined && (
        <p id={helpId} className={classNames.help}>
          {help}
        </p>
      )}
      {options.map((value, index) => {
        const optionId = `${id}-${value}`;
        return (
          <div key={value} className={classNames.checkRow}>
            <input
              ref={index === 0 ? inputRef : undefined}
              id={optionId}
              type={type}
              name={name}
              value={value}
              checked={checked(value)}
              {...groupedErrorProps(
                type === 'checkbox' && invalid ? errorId : undefined,
                index === 0,
              )}
              className={classNames.check}
              onChange={(event) => {
                onToggle(value, event.target.checked);
              }}
            />
            <label htmlFor={optionId} className={classNames.checkLabel}>
              {label(value)}
            </label>
          </div>
        );
      })}
      {after}
      {error !== undefined && (
        <p id={errorId} className={classNames.error}>
          <FieldErrorIcon />
          {error}
        </p>
      )}
    </fieldset>
  );
}

interface TextRowProps {
  name: keyof Values;
  label: string;
  help: string;
  max: number;
  multiline?: boolean;
  type?: 'text' | 'email';
  autoComplete?: string;
  value: string;
  error: string | undefined;
  onChange: (value: string) => void;
  inputRef: RefCallback<HTMLElement>;
  classNames: PrivacyRequestClassNames;
}

/** 글 칸 하나: 레이블과 필수 글자 → 도움말(입력 전에 읽게 칸 위) → 칸 → 오류 */
function TextRow({
  name,
  label,
  help,
  max,
  multiline = false,
  autoComplete,
  value,
  error,
  onChange,
  inputRef,
  classNames,
}: TextRowProps) {
  const t = useKaslT();
  const { labelProps, controlProps, helpProps, errorProps } = useField({
    error,
    hasHelp: true,
    required: true,
  });
  const count = usePublicCount({
    value,
    max,
    controlProps,
    inputRef,
    multiline,
    errorClassName: classNames.error,
  });
  const common = {
    ...count.inputProps,
    name,
    value,
    autoComplete,
  };
  return (
    <div className={classNames.field}>
      <label {...labelProps} className={classNames.label}>
        {label}
        <span className={classNames.required}>{` (${t('kasl.a11y.required')})`}</span>
      </label>
      <p {...helpProps} className={classNames.help}>
        {help}
      </p>
      {multiline ? (
        <textarea
          {...common}
          rows={6}
          className={classNames.textarea ?? classNames.input}
          onChange={(event) => {
            onChange(event.target.value);
          }}
        />
      ) : (
        <input
          {...common}
          type="text"
          className={classNames.input}
          onChange={(event) => {
            onChange(event.target.value);
          }}
        />
      )}
      {count.notes}
      {error !== undefined && (
        <p {...errorProps} className={classNames.error}>
          <FieldErrorIcon />
          {error}
        </p>
      )}
    </div>
  );
}

/** 서버의 값이 든 문장. 값을 알기 전에는 보이지 않고 읽히지 않지만 자리는 차지해, 값이 들어와도 아래 내용이 밀리지 않는다 */
function ServerText({ known, children }: { known: boolean; children: ReactNode }) {
  return <span style={known ? undefined : { visibility: 'hidden' }}>{children}</span>;
}

/** 요구 폼. 위 안내 → 요구 종류 → 요구하는 사람 → 요구 내용 → 이름 → 연락처 → 받는 개인정보의 처리 → 보내기 */
function RequestForm({
  profile,
  client,
  classNames,
  onDone,
}: {
  /** 서버의 값. 미리 만든 HTML과 이어 붙는 첫 그리기에서는 아직 모른다(`undefined`) */
  profile: PublicPrivacyRequestProfile | undefined;
  client: ApiClient;
  classNames: PrivacyRequestClassNames;
  onDone: (done: Done) => void;
}) {
  const t = useKaslT();
  const apiUrl = useApiUrl();
  const to = useLocalePath();
  const honeypotId = useId();
  const whenReady = useSubmitWhenReady();
  const [website, setWebsite] = useState('');

  const state = useForm<Values>({
    initialValues: EMPTY,
    validate: (values) => validate(values, t),
    onSubmit: async (values) => {
      const body: PrivacyRequestSubmitRequest = {
        kinds: values.kinds,
        relation: values.relation === '' ? null : values.relation,
        requestDetail: values.requestDetail.trim(),
        requesterName: values.requesterName.trim(),
        requesterContact: values.requesterContact.trim(),
        website,
      };
      try {
        const receipt = await client.post<PrivacyRequestReceipt>(
          apiUrl(PRIVACY_REQUEST_SUBMIT_URL),
          body,
        );
        onDone({ receipt, contact: values.requesterContact.trim() });
        return undefined;
      } catch (error) {
        if (!isApiError(error, 'validation')) throw error;
        const errors: Record<string, string> = {};
        for (const fieldError of error.fieldErrors) errors[fieldError.field] ??= fieldError.message;
        return errors;
      }
    },
  });

  // 적던 요구를 메뉴, 뒤로 가기, 새로 고침, 창 닫기로 잃지 않게 묻는다. 접수하면 이 폼이 완료 안내로 바뀌어 묻지 않는다
  useLeaveConfirm(state.changed, t('kasl.privacyRequest.leave'));

  const kinds = state.field('kinds');
  const relation = state.field('relation');
  const text = (name: 'requestDetail' | 'requesterName' | 'requesterContact') => {
    const binding = state.field(name);
    return {
      name,
      value: binding.value,
      error: binding.error,
      onChange: binding.onChange,
      inputRef: binding.inputRef,
    };
  };

  const submitError = state.submitError;
  let failure: string | null = null;
  if (submitError !== null) {
    if (isRateLimited(submitError)) {
      failure =
        submitError.retryAfter === undefined
          ? t('kasl.privacyRequest.failed.rateLimited')
          : t('kasl.privacyRequest.failed.rateLimitedFor', {
              minutes: Math.max(1, Math.ceil(submitError.retryAfter / 60)),
            });
    } else {
      failure = t('kasl.privacyRequest.failed.generic');
    }
  }
  const representative = relation.value !== '' && relation.value !== 'SELF';

  return (
    // 미리 만든 HTML에도 보이는 폼이다: 준비되기 전에 보내도 입력한 값이 주소에 실리지 않게 post로 둔다
    <form method="post" noValidate className={classNames.form} onSubmit={state.handleSubmit}>
      <Group
        legend={t('kasl.privacyRequest.field.kinds')}
        help={t('kasl.privacyRequest.field.kinds.help')}
        type="checkbox"
        name="kinds"
        options={PRIVACY_REQUEST_ONLINE_KINDS}
        label={(value) => t(`kasl.privacyRequest.kind.${value}`)}
        checked={(value) => kinds.value.includes(value)}
        onToggle={(value, checked) => {
          kinds.onChange(
            checked
              ? PRIVACY_REQUEST_ONLINE_KINDS.filter(
                  (kind) => kind === value || kinds.value.includes(kind),
                )
              : kinds.value.filter((kind) => kind !== value),
          );
        }}
        error={kinds.error}
        inputRef={kinds.inputRef}
        classNames={classNames}
      />
      <Group
        legend={t('kasl.privacyRequest.field.relation')}
        type="radio"
        name="relation"
        options={PRIVACY_REQUEST_ONLINE_RELATIONS}
        label={(value) => t(`kasl.privacyRequest.relation.${value}`)}
        checked={(value) => relation.value === value}
        onToggle={(value, checked) => {
          if (checked) relation.onChange(value);
        }}
        error={relation.error}
        inputRef={relation.inputRef}
        after={
          representative && (
            <p className={classNames.help} data-kasl-privacy-request-representative="">
              {t('kasl.privacyRequest.field.relation.representative')}
            </p>
          )
        }
        classNames={classNames}
      />
      <TextRow
        {...text('requestDetail')}
        label={t('kasl.privacyRequest.field.requestDetail')}
        help={t('kasl.privacyRequest.field.requestDetail.help')}
        max={DETAIL_MAX}
        multiline
        classNames={classNames}
      />
      <TextRow
        {...text('requesterName')}
        label={t('kasl.privacyRequest.field.requesterName')}
        help={t('kasl.privacyRequest.field.requesterName.help')}
        max={NAME_MAX}
        autoComplete="name"
        classNames={classNames}
      />
      <TextRow
        {...text('requesterContact')}
        label={t('kasl.privacyRequest.field.requesterContact')}
        help={t('kasl.privacyRequest.field.requesterContact.help')}
        max={CONTACT_MAX}
        autoComplete="email"
        classNames={classNames}
      />

      <section className={classNames.privacy} aria-labelledby={`${honeypotId}-privacy`}>
        <h2 id={`${honeypotId}-privacy`} className={classNames.privacyTitle}>
          {t('kasl.privacyRequest.privacy.title')}
        </h2>
        <dl className={classNames.privacyList}>
          <dt className={classNames.privacyTerm}>{t('kasl.privacyRequest.privacy.items')}</dt>
          <dd className={classNames.privacyValue}>{t('kasl.privacyRequest.privacy.itemsValue')}</dd>
          <dt className={classNames.privacyTerm}>{t('kasl.privacyRequest.privacy.purpose')}</dt>
          <dd className={classNames.privacyValue}>
            {t('kasl.privacyRequest.privacy.purposeValue')}
          </dd>
          <dt className={classNames.privacyTerm}>{t('kasl.privacyRequest.privacy.basis')}</dt>
          <dd className={classNames.privacyValue}>{t('kasl.privacyRequest.privacy.basisValue')}</dd>
          <dt className={classNames.privacyTerm}>{t('kasl.privacyRequest.privacy.retention')}</dt>
          <dd className={classNames.privacyValue}>
            <ServerText known={profile !== undefined}>
              {t('kasl.privacyRequest.privacy.retentionValue', {
                years: profile?.retentionYears ?? '',
              })}
            </ServerText>
          </dd>
        </dl>
        <p>
          <NewWindowLink href={to(PRIVACY_POLICY_PATH)} className={classNames.link}>
            {t('kasl.privacyRequest.policyLink')}
          </NewWindowLink>
        </p>
      </section>

      {/* 사람에게 보이지 않는 칸(공개 폼과 같다). 값이 있으면 서버는 받은 것처럼 답하고 저장하지 않는다 */}
      <div
        aria-hidden="true"
        style={{ position: 'absolute', left: -9999, width: 1, height: 1, overflow: 'hidden' }}
      >
        <label htmlFor={honeypotId}>{t('kasl.publicForm.honeypot')}</label>
        <input
          id={honeypotId}
          type="text"
          name="website"
          tabIndex={-1}
          autoComplete="off"
          value={website}
          onChange={(event) => {
            setWebsite(event.target.value);
          }}
        />
      </div>

      {failure !== null && (
        <p role="alert" className={classNames.submitError}>
          <ToneIcon tone="danger" />
          {failure}
        </p>
      )}
      <button
        type="submit"
        {...whenReady}
        className={classNames.submit}
        aria-disabled={state.submitting ? true : undefined}
        onClick={(event) => {
          if (state.submitting) event.preventDefault();
        }}
      >
        {state.submitting ? t('kasl.privacyRequest.submitting') : t('kasl.privacyRequest.submit')}
      </button>
    </form>
  );
}

/**
 * 요구 화면 (`/privacy-request`). 미리 만든 HTML에 안내와 폼이 모두 있고, 기한 일수 등 서버의 값은 서버가 첫 HTML에 실은 초기 데이터로 채운다.
 * 값이 든 문장은 처음부터 자리를 차지하므로 화면이 밀리지 않는다. 화면 안에서 옮겨 왔을 때만 값을 받는 동안 "불러오는 중"을 보인다.
 */
export function PrivacyRequestPage({
  loading: Loading,
  failed: Failed,
  classNames = NO_CLASS_NAMES,
  client = api,
}: PrivacyRequestPageProps) {
  const t = useKaslT();
  const apiUrl = useApiUrl();
  const to = useLocalePath();
  const profile = useQuery(
    apiQuery<PublicPrivacyRequestProfile>(apiUrl(PRIVACY_REQUEST_PROFILE_URL)),
  );
  const hydrated = useHydrated();
  const values = hydrated ? profile.data : undefined;
  const [done, setDone] = useState<Done | null>(null);

  let content: ReactNode;
  if (done !== null) content = <Receipt done={done} classNames={classNames} />;
  else if (hydrated && profile.isPending) content = <Loading />;
  else if (hydrated && isLoadFailed(profile))
    content = <Failed onRetry={() => void profile.refetch()} />;
  else
    content = (
      <>
        <div className={classNames.intro}>
          <ul className={classNames.introList}>
            <li>{t('kasl.privacyRequest.intro.what')}</li>
            <li>
              <ServerText known={values !== undefined}>
                {t('kasl.privacyRequest.intro.deadline', { days: values?.deadlineDays ?? '' })}
              </ServerText>
            </li>
            <li>{t('kasl.privacyRequest.intro.identity')}</li>
            <li>
              {t('kasl.privacyRequest.intro.other')}{' '}
              <NewWindowLink href={to(PRIVACY_POLICY_PATH)} className={classNames.link}>
                {t('kasl.privacyRequest.policyLink')}
              </NewWindowLink>
            </li>
          </ul>
          <p className={classNames.warning}>
            <ToneIcon tone="warning" />
            {t('kasl.privacyRequest.intro.noId')}
          </p>
        </div>
        <RequestForm profile={values} client={client} classNames={classNames} onDone={setDone} />
      </>
    );

  return (
    <section className={classNames.root} data-kasl-privacy-request="">
      <PageHeading {...(classNames.title === undefined ? {} : { className: classNames.title })}>
        {/* 좁은 화면에서 가운뎃점이 줄 머리에 오지 않게, 줄은 가운뎃점 뒤에서 바꾼다 */}
        {t('kasl.privacyRequest.title')
          .split(/(?<=·)/)
          .map((part, index) => (
            <Fragment key={index}>
              {index > 0 && <wbr />}
              {part}
            </Fragment>
          ))}
      </PageHeading>
      {content}
    </section>
  );
}
