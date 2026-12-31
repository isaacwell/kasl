import { ToneIcon } from '../ui/Alert.tsx';
import { FieldErrorIcon } from '../ui/form.tsx';
import { usePublicCount } from '../ui/public-count.tsx';
import { type ReactNode, useEffect, useId, useLayoutEffect, useState } from 'react';
import type { ApiClient } from '../api/client.ts';
import { groupedErrorProps, useField, useForm } from '../headless/form.ts';
import { SelectCombobox } from '../headless/SelectCombobox.tsx';
import { fieldErrorsFromApi } from '../api/form-errors.ts';
import { formatDate } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { NewWindowLink } from '../headless/NewWindowLink.tsx';
import { TransferNotice } from '../site/TransferNotice.tsx';
import { useReportT } from './messages/index.ts';
import {
  createReportApi,
  ILLEGAL_FILMING_KINDS,
  type IllegalFilmingKind,
  REPORT_REASONS,
  type ReportApi,
  type ReportReason,
  type ReportTransfers,
} from './api.ts';
import {
  CheckRow,
  OptionalMark,
  emailProblem,
  FailureAlert,
  type ReportClassNames,
  Result,
  TextRow,
} from './parts.tsx';

/** 대화상자가 닫기 전에 알아야 하는 신고의 상태 */
export interface ReportProgress {
  /** 보내는 중인지 */
  busy: boolean;
  /** 지금 닫으면 잃는 것: 적던 신고(`report`), 아직 내지 않은 정식 신고서(`formal`, 적은 것이 없어도 다시 낼 수 없다) */
  unfinished: 'report' | 'formal' | null;
}

interface StepProps {
  classNames: ReportClassNames;
  /** 신고나 정식 신고서가 접수됐다: 글이 가려졌을 수 있다 */
  onReported: (() => void) | undefined;
  onProgress: (progress: ReportProgress) => void;
  /** 다음 단계나 결과로 바뀌었다 */
  onStep: () => void;
  /** [취소]: 적던 내용이 있으면 대화상자가 묻는다 */
  onCancel: () => void;
  /** 묻지 않고 닫는다 */
  onClose: () => void;
}

interface ReportFormProps extends StepProps {
  targetType: string;
  targetId: number;
  signedIn: boolean;
  otherReasonGuide?: ReactNode;
  client: ApiClient | undefined;
}

const DETAIL_MAX = 1000;

interface ReportValues {
  reason: ReportReason | '';
  illegalKinds: IllegalFilmingKind[];
  detail: string;
  email: string;
  emailConsent: boolean;
}

/** 정식 신고를 이어 낼 수 있는 상태(신고 직후의 일회용 값) */
interface FormalChance {
  token: string;
  /** 신고서의 정보가 심의 요청 때 위원회에 전달될 수 있는 사이트인지(부가통신사업자). 동의 문구가 달라진다 */
  reviewProvision: boolean;
}

/**
 * 신고 접수 (`POST /api/public/reports`). 신고 대화상자(`ReportDialog`)의 내용이다. 로그인하지 않아도 신고할 수 있다.
 * 신고 기능은 신고 모듈(kasl-moderation)에 있다: 회원 모듈이 없는 사이트에서도 쓴다.
 *
 * - 불법촬영물 신고는 세부 사유(별지 서식의 다섯 칸, 여럿 고름)를 받고, 접수하면서 그 글이 바로 가려진다(관리자가 이미 판단한 글이거나 상한을
 *   넘은 신고면 가리지 않는다). 서버는 가렸는지를 알리지 않으므로 접수 안내도 가려 둘 수 있다고만 적는다.
 *   접수한 뒤에는 같은 대화상자의 다음 단계에서 **정식 신고·삭제요청서**(성명·휴대폰 번호·이메일·동의, 선택)를 이어서 받는다.
 *   신고인의 연락처는 신고 직후에만 받는다: 익명 신고는 나중에 그 신고로 돌아올 수 없다.
 * - 권리침해 신고는 비회원에게 처리 결과를 받을 이메일(선택)과 동의를 받는다.
 * - 시행 중인 처리방침에 신고한 사람의 정보에 닿는 국외 이전이 있으면 연락처를 받는 두 단계에서 안내한다. 동의는 받지 않는다.
 */
export function ReportForm({
  targetType,
  targetId,
  signedIn,
  otherReasonGuide,
  client,
  ...step
}: ReportFormProps) {
  const { classNames, onReported, onProgress, onStep, onCancel, onClose } = step;
  const t = useReportT();
  const [api] = useState(() => createReportApi(client));
  const transfers = useReportTransfers(api);
  const reasons = useReportReasons(api, targetType);
  const [received, setReceived] = useState<FormalChance | 'done' | null>(null);
  /** 처리 결과를 받을 곳: 회원은 회원 이메일, 비회원은 권리침해 신고에 적은 이메일. 없으면 알리지 않는다 */
  const [resultTo, setResultTo] = useState<'member' | 'email' | 'none'>('none');
  const form = useForm<ReportValues>({
    initialValues: { reason: '', illegalKinds: [], detail: '', email: '', emailConsent: false },
    validate: (values) => {
      const errors: { -readonly [Name in keyof ReportValues]?: string } = {};
      if (values.reason === '') errors.reason = t('kasl.report.error.reason');
      if (values.reason === 'ILLEGAL_FILMING' && values.illegalKinds.length === 0) {
        errors.illegalKinds = t('kasl.report.error.illegalKinds');
      }
      if (askEmail(values.reason, signedIn) && values.email.trim() !== '') {
        const problem = emailProblem(values.email, t);
        if (problem !== undefined) errors.email = problem;
        else if (!values.emailConsent) errors.emailConsent = t('kasl.report.email.consentRequired');
      }
      return errors;
    },
    onSubmit: async (values) => {
      if (values.reason === '') return undefined;
      const detail = values.detail.trim();
      const email = askEmail(values.reason, signedIn) ? values.email.trim() : '';
      try {
        const receipt = await api.report({
          targetType,
          targetId,
          reason: values.reason,
          ...(detail === '' ? {} : { detail }),
          ...(values.reason === 'ILLEGAL_FILMING' ? { illegalKinds: values.illegalKinds } : {}),
          ...(email === '' ? {} : { email, emailConsent: values.emailConsent }),
        });
        onReported?.();
        setResultTo(signedIn ? 'member' : email === '' ? 'none' : 'email');
        setReceived(
          receipt.formalToken === null
            ? 'done'
            : { token: receipt.formalToken, reviewProvision: receipt.reviewProvision },
        );
      } catch (error) {
        const fields = fieldErrorsFromApi<ReportValues>(error);
        if (fields !== undefined) return fields;
        throw error;
      }
      return undefined;
    },
  });
  const { submitting, changed } = form;
  // 화면에 보이는 순간부터 대화상자가 이 단계의 상태로 닫기를 판단하게 그리기 전에 알린다
  useLayoutEffect(() => {
    // 정식 신고서의 상태는 그 단계가 알린다
    if (received === null) onProgress({ busy: submitting, unfinished: changed ? 'report' : null });
    else if (received === 'done') onProgress({ busy: false, unfinished: null });
  }, [onProgress, received, submitting, changed]);
  useLayoutEffect(() => {
    if (received !== null) onStep();
  }, [received, onStep]);
  const { inputRef: reasonRef, error: reasonError } = form.field('reason');
  const { inputRef: detailRef } = form.field('detail');
  const reasonField = useField({ error: reasonError, hasHelp: true, required: true });
  const detailField = useField({ hasHelp: true });
  const detailCount = usePublicCount({
    value: form.values.detail,
    max: DETAIL_MAX,
    controlProps: detailField.controlProps,
    inputRef: detailRef,
    multiline: true,
    errorClassName: classNames.error,
  });

  if (received === 'done') {
    return (
      <Done classNames={classNames} onClose={onClose}>
        {t(RECEIVED_KEY[resultTo])}
      </Done>
    );
  }
  if (received !== null) {
    return <FormalReportStep api={api} chance={received} transfers={transfers} {...step} />;
  }
  const reason = form.values.reason;
  return (
    <form noValidate className={classNames.form} onSubmit={form.handleSubmit} data-kasl-report="">
      {/* 고르기만 하는 콤보 상자. "사유를 선택해 주세요"는 값이 없을 때의 안내 글자이고 레이블은 따로 보인다 (7.3.2) */}
      <SelectCombobox
        label={
          <>
            {t('kasl.report.reason')}
            <span className={classNames.required}>{` (${t('kasl.a11y.required')})`}</span>
          </>
        }
        options={reasons.map((value) => ({
          value,
          label: t(`kasl.report.reason.${value}`),
        }))}
        value={reason === '' ? null : reason}
        onChange={(next) => {
          form.setValue('reason', next as ReportReason);
        }}
        emptyText={t('kasl.report.choose')}
        id={reasonField.controlProps.id}
        name="reason"
        fieldProps={{
          'aria-required': reasonField.controlProps.required,
          'aria-invalid': reasonField.controlProps['aria-invalid'],
          'aria-describedby': reasonField.controlProps['aria-describedby'],
        }}
        comboboxRef={reasonRef}
        classNames={{
          root: classNames.field,
          label: classNames.label,
          combobox: classNames.select ?? classNames.input,
          chevron: classNames.selectChevron,
          listbox: classNames.selectListbox,
          option: classNames.selectOption,
          indicator: classNames.selectIndicator,
        }}
      >
        <p {...reasonField.helpProps} className={classNames.help}>
          {t('kasl.report.reasonHelp')}
        </p>
        {/* 여기에서 받지 않는 사유가 있을 때만: 그 문제를 알릴 곳 */}
        {reasons.length < REPORT_REASONS.length && otherReasonGuide !== undefined && (
          <div className={classNames.help} data-kasl-report-other-reason="">
            {otherReasonGuide}
          </div>
        )}
        {reasonError !== undefined && (
          <p {...reasonField.errorProps} className={classNames.error}>
            <FieldErrorIcon />
            {reasonError}
          </p>
        )}
      </SelectCombobox>
      {reason === 'ILLEGAL_FILMING' && (
        <KindsRow
          {...form.field('illegalKinds')}
          classNames={classNames}
          legend={t('kasl.report.illegalKinds')}
          help={t('kasl.report.illegalKinds.help')}
        />
      )}
      <div className={classNames.field}>
        <label {...detailField.labelProps} className={classNames.label}>
          {t('kasl.report.detail')}
          <OptionalMark classNames={classNames} />
        </label>
        <textarea
          {...detailCount.inputProps}
          name="detail"
          rows={4}
          value={form.values.detail}
          className={classNames.input}
          onChange={(event) => {
            form.setValue('detail', event.target.value);
          }}
        />
        <p {...detailField.helpProps} className={classNames.help}>
          {t('kasl.report.detailHelp')}
        </p>
        {detailCount.notes}
      </div>
      {askEmail(reason, signedIn) && (
        <>
          <TextRow
            {...form.field('email')}
            classNames={classNames}
            type="email"
            autoComplete="email"
            required={false}
            maxLength={254}
            label={t('kasl.report.email')}
            help={t('kasl.report.email.help')}
          />
          <CheckRow
            {...form.field('emailConsent')}
            classNames={classNames}
            label={t('kasl.report.email.consent')}
            help={t('kasl.report.email.consentHelp')}
          />
          <OverseasNotice transfers={transfers} step="rights" classNames={classNames} />
        </>
      )}
      <FailureAlert error={form.submitError} classNames={classNames} />
      <Actions
        classNames={classNames}
        submitting={submitting}
        cancelLabel={t('kasl.report.cancel')}
        onCancel={onCancel}
        submitLabel={t('kasl.report.submit')}
      />
    </form>
  );
}

/**
 * 이 종류가 받는 신고 사유(화면에 표시하는 순서). 읽는 중이거나 읽지 못했으면 모든 사유다: 신고를 막지 않고, 받지 않는 사유는 서버가 거절한다.
 * 이 화면이 모르는 사유(더 새 버전의 서버)는 이름이 없으므로 표시하지 않는다
 */
function useReportReasons(api: ReportApi, targetType: string): readonly ReportReason[] {
  const [accepted, setAccepted] = useState<readonly ReportReason[]>(REPORT_REASONS);
  useEffect(() => {
    let live = true;
    api
      .options(targetType)
      .then((loaded) => {
        if (live) setAccepted(REPORT_REASONS.filter((reason) => loaded.reasons.includes(reason)));
      })
      .catch(() => {
        // 모든 사유를 그대로 둔다
      });
    return () => {
      live = false;
    };
  }, [api, targetType]);
  return accepted;
}

/** 처리방침의 주소. 처리방침은 한국어로만 공개하므로 언어를 붙이지 않는다 */
const PRIVACY_PATH = '/privacy';

/** 국외 이전 안내: 읽는 중이면 `null` */
type TransfersState = ReportTransfers | 'failed' | null;

/** 신고 대화상자를 열 때 국외 이전 안내를 미리 읽는다: 연락처 칸이 나타난 뒤에 안내가 끼어들어 버튼이 밀리지 않게 한다 */
function useReportTransfers(api: ReportApi): TransfersState {
  const locale = useLocale();
  const [transfers, setTransfers] = useState<TransfersState>(null);
  useEffect(() => {
    let live = true;
    api
      .transfers(locale)
      .then((loaded) => {
        if (live) setTransfers(loaded);
      })
      .catch(() => {
        if (live) setTransfers('failed');
      });
    return () => {
      live = false;
    };
  }, [api, locale]);
  return transfers;
}

/**
 * 신고한 사람이 입력한 정보의 국외 이전 안내. 닿는 이전이 없으면 아무것도 그리지 않는다. 읽지 못했으면 처리방침으로 안내한다: 근거는
 * 처리방침의 공개이므로 신고를 막지 않는다
 */
function OverseasNotice({
  transfers,
  step,
  classNames,
}: {
  transfers: TransfersState;
  step: keyof ReportTransfers;
  classNames: ReportClassNames;
}) {
  const t = useReportT();
  if (transfers === null) return null;
  if (transfers === 'failed') {
    return (
      <p className={classNames.help} data-kasl-report-transfer-failed="">
        {t('kasl.report.overseas.failed')}{' '}
        <NewWindowLink href={PRIVACY_PATH} className={classNames.link}>
          {t('kasl.report.overseas.policy')}
        </NewWindowLink>
      </p>
    );
  }
  const transfer = transfers[step];
  if (transfer === null) return null;
  return (
    <TransferNotice
      transfer={transfer}
      lead={t('kasl.report.overseas.lead')}
      headingLevel={step === 'formal' ? 4 : 3}
      classNames={{
        privacy: classNames.section,
        privacyTitle: classNames.sectionTitle,
        privacyTerm: classNames.label,
        notice: classNames.notice,
      }}
    />
  );
}

/**
 * 단계의 버튼 줄. 닫는 버튼이 먼저, 보내기가 끝이다. 보내는 동안에는 `disabled` 대신 `aria-disabled`를 쓴다: `disabled`가 붙는 순간
 * 브라우저가 초점을 문서로 옮긴다 (KWCAG 6.1.2)
 */
function Actions({
  classNames,
  submitting,
  cancelLabel,
  onCancel,
  submitLabel,
}: {
  classNames: ReportClassNames;
  submitting: boolean;
  cancelLabel: string;
  onCancel: () => void;
  submitLabel: string;
}) {
  return (
    <p className={classNames.dialogActions ?? classNames.actions}>
      <button
        type="button"
        className={classNames.secondaryButton}
        aria-disabled={submitting ? true : undefined}
        onClick={onCancel}
      >
        {cancelLabel}
      </button>{' '}
      <button
        type="submit"
        className={classNames.button}
        aria-disabled={submitting ? true : undefined}
        onClick={(event) => {
          if (submitting) event.preventDefault();
        }}
      >
        {submitLabel}
      </button>
    </p>
  );
}

/** 접수를 마친 화면: 결과 안내와 [닫기] */
function Done({
  classNames,
  onClose,
  children,
}: {
  classNames: ReportClassNames;
  onClose: () => void;
  children: ReactNode;
}) {
  const t = useReportT();
  return (
    // 안내 상자와 [닫기] 사이의 간격은 신고 폼과 같다
    <div className={classNames.form}>
      <Result classNames={classNames}>{children}</Result>
      <p className={classNames.actions}>
        <button type="button" className={classNames.button} onClick={onClose}>
          {t('kasl.report.close')}
        </button>
      </p>
    </div>
  );
}

/** 접수 완료 안내: 처리 결과를 어디로 알리는지(서버는 조치마다 신고한 회원과 이메일을 남긴 신고인에게 메일을 보낸다) */
const RECEIVED_KEY = {
  member: 'kasl.report.received.member',
  email: 'kasl.report.received.email',
  none: 'kasl.report.received',
} as const;

/** 처리 결과를 받을 이메일 칸을 둘지: 권리침해 신고를 하는 비회원만 */
function askEmail(reason: ReportReason | '', signedIn: boolean): boolean {
  return reason === 'RIGHTS_INFRINGEMENT' && !signedIn;
}

interface KindsRowProps {
  name: string;
  value: IllegalFilmingKind[];
  onChange: (value: IllegalFilmingKind[]) => void;
  error: string | undefined;
  inputRef: (element: HTMLElement | null) => void;
  legend: string;
  help: string;
  classNames: ReportClassNames;
}

/** 불법촬영물의 세부 사유(여럿 고름). 오류가 나면 첫 칸으로 초점이 간다 */
function KindsRow({
  name,
  value,
  onChange,
  error,
  inputRef,
  legend,
  help,
  classNames,
}: KindsRowProps) {
  const t = useReportT();
  const id = useId();
  const helpId = `${id}-help`;
  const errorId = `${id}-error`;
  return (
    <fieldset className={classNames.fieldset} aria-describedby={helpId}>
      <legend className={classNames.legend}>
        {legend}
        <span className={classNames.required}>{` (${t('kasl.a11y.required')})`}</span>
      </legend>
      {ILLEGAL_FILMING_KINDS.map((kind, index) => (
        <div key={kind} className={classNames.checkRow}>
          <input
            ref={index === 0 ? inputRef : undefined}
            id={`${id}-${kind}`}
            type="checkbox"
            name={name}
            value={kind}
            checked={value.includes(kind)}
            {...groupedErrorProps(error === undefined ? undefined : errorId, index === 0)}
            className={classNames.checkbox}
            onChange={(event) => {
              onChange(
                event.target.checked ? [...value, kind] : value.filter((chosen) => chosen !== kind),
              );
            }}
          />
          <label htmlFor={`${id}-${kind}`} className={classNames.checkLabel}>
            {t(`kasl.report.illegalKind.${kind}`)}
          </label>
        </div>
      ))}
      <p id={helpId} className={classNames.help}>
        {help}
      </p>
      {error !== undefined && (
        <p id={errorId} className={classNames.error}>
          <FieldErrorIcon />
          {error}
        </p>
      )}
    </fieldset>
  );
}

interface FormalValues {
  name: string;
  phone: string;
  email: string;
  birthDate: string;
  consent: boolean;
}

/** 피해자가 위원회에 직접 심의를 신청하는 방법의 공식 안내 */
const DIRECT_REQUEST_URL = 'https://report.kocsc.or.kr/guide/digitalSexualAssault';

const PHONE = /^01[016789][- ]?[0-9]{3,4}[- ]?[0-9]{4}$/;

/**
 * 불법촬영물 신고를 받은 뒤의 정식 신고·삭제요청서. 선택이다: 남기지 않고 닫아도 차단은 그대로다.
 * 성명·휴대폰 번호·이메일·동의는 꼭 있어야 하고 생년월일은 선택이다. 유통 위치는 신고한 글의 주소가 들어간다.
 * 동의 문구는 항목·목적·보유 기간·거부권을 적고, 심의 요청 때 방송미디어통신심의위원회에 전달될 수 있는지(부가통신사업자만) 알린다.
 * 어느 사이트든 피해자가 위원회에 직접 심의를 신청할 수 있다는 것과 그 안내 화면을 함께 보인다.
 */
function FormalReportStep({
  api,
  chance,
  transfers,
  classNames,
  onReported,
  onProgress,
  onStep,
  onCancel,
  onClose,
}: StepProps & {
  api: ReportApi;
  chance: FormalChance;
  transfers: TransfersState;
}) {
  const t = useReportT();
  const locale = useLocale();
  /** 접수했으면 처리 결과를 알릴 기한 */
  const [dueOn, setDueOn] = useState<string | null>(null);
  const form = useForm<FormalValues>({
    initialValues: { name: '', phone: '', email: '', birthDate: '', consent: false },
    validate: (values) => {
      const errors: { -readonly [Name in keyof FormalValues]?: string } = {};
      if (values.name.trim() === '') errors.name = t('kasl.report.formal.error.name');
      if (!PHONE.test(values.phone.trim())) errors.phone = t('kasl.report.formal.error.phone');
      const emailError = emailProblem(values.email, t);
      if (emailError !== undefined) errors.email = emailError;
      if (!values.consent) errors.consent = t('kasl.report.formal.error.consent');
      return errors;
    },
    onSubmit: async (values) => {
      try {
        const receipt = await api.reportFormal({
          token: chance.token,
          name: values.name.trim(),
          phone: values.phone.trim(),
          email: values.email.trim(),
          ...(values.birthDate === '' ? {} : { birthDate: values.birthDate }),
          consent: true,
        });
        onReported?.();
        setDueOn(receipt.noticeDueOn);
      } catch (error) {
        const fields = fieldErrorsFromApi<FormalValues>(error);
        if (fields !== undefined) return fields;
        throw error;
      }
      return undefined;
    },
  });
  const { submitting, changed } = form;
  useLayoutEffect(() => {
    onProgress({ busy: submitting, unfinished: dueOn === null ? 'formal' : null });
  }, [onProgress, submitting, dueOn]);
  useLayoutEffect(() => {
    if (dueOn !== null) onStep();
  }, [dueOn, onStep]);
  const { inputRef: birthRef, error: birthError } = form.field('birthDate');
  const birth = useField({ error: birthError, hasHelp: true });

  if (dueOn !== null) {
    return (
      <Done classNames={classNames} onClose={onClose}>
        {t('kasl.report.formal.received', { dueOn: formatDate(dueOn, locale) })}
      </Done>
    );
  }
  return (
    // 접수 안내와 정식 신고서 사이를 폼의 칸 사이만큼 띄운다
    <div className={classNames.form} data-kasl-report-formal="">
      <Result classNames={classNames}>{t('kasl.report.received.illegalFilming')}</Result>
      <form noValidate className={classNames.form} onSubmit={form.handleSubmit}>
        <h3 className={classNames.sectionTitle}>
          {t('kasl.report.formal.title')}
          <OptionalMark classNames={classNames} />
        </h3>
        <p className={classNames.lead}>{t('kasl.report.formal.lead')}</p>
        <p className={classNames.help} data-kasl-report-direct="">
          {t('kasl.report.formal.direct')}{' '}
          <a
            href={DIRECT_REQUEST_URL}
            target="_blank"
            rel="noopener noreferrer"
            className={classNames.link}
          >
            {t('kasl.report.formal.direct.link')}
          </a>
        </p>
        <TextRow
          {...form.field('name')}
          classNames={classNames}
          autoComplete="name"
          maxLength={100}
          label={t('kasl.report.formal.name')}
        />
        <TextRow
          {...form.field('phone')}
          classNames={classNames}
          autoComplete="tel"
          maxLength={13}
          label={t('kasl.report.formal.phone')}
          help={t('kasl.report.formal.phone.help')}
        />
        <TextRow
          {...form.field('email')}
          classNames={classNames}
          type="email"
          autoComplete="email"
          maxLength={254}
          label={t('kasl.report.formal.email')}
          help={t('kasl.report.formal.email.help')}
        />
        <div className={classNames.field}>
          <label {...birth.labelProps} className={classNames.label}>
            {t('kasl.report.formal.birthDate')}
            <OptionalMark classNames={classNames} />
          </label>
          <input
            {...birth.controlProps}
            ref={birthRef}
            type="date"
            name="birthDate"
            value={form.values.birthDate}
            autoComplete="bday"
            className={classNames.input}
            onChange={(event) => {
              form.setValue('birthDate', event.target.value);
            }}
          />
          <p {...birth.helpProps} className={classNames.help}>
            {t('kasl.report.formal.birthDate.help')}
          </p>
          {birthError !== undefined && (
            <p {...birth.errorProps} className={classNames.error}>
              <FieldErrorIcon />
              {birthError}
            </p>
          )}
        </div>
        <p className={classNames.help}>{t('kasl.report.formal.location')}</p>
        <div className={classNames.section} data-kasl-report-consent="">
          <h4 className={classNames.sectionTitle}>{t('kasl.report.formal.consent.title')}</h4>
          <dl>
            <dt className={classNames.label}>{t('kasl.report.formal.consent.itemsLabel')}</dt>
            <dd>{t('kasl.report.formal.consent.items')}</dd>
            <dt className={classNames.label}>{t('kasl.report.formal.consent.purposeLabel')}</dt>
            <dd>{t('kasl.report.formal.consent.purpose')}</dd>
            <dt className={classNames.label}>{t('kasl.report.formal.consent.retentionLabel')}</dt>
            <dd>{t('kasl.report.formal.consent.retention')}</dd>
          </dl>
          <p className={classNames.help}>
            {t(
              chance.reviewProvision
                ? 'kasl.report.formal.consent.review'
                : 'kasl.report.formal.consent.noReview',
            )}
          </p>
          <p className={classNames.help}>{t('kasl.report.formal.consent.refuse')}</p>
          <CheckRow
            {...form.field('consent')}
            classNames={classNames}
            label={t('kasl.report.formal.consent.agree')}
            required
          />
        </div>
        <OverseasNotice transfers={transfers} step="formal" classNames={classNames} />
        <FailureAlert error={form.submitError} classNames={classNames} />
        {/* 적은 것이 없으면 묻지 않고 닫는다: 버튼의 이름이 이미 남기지 않는다고 말한다 */}
        <Actions
          classNames={classNames}
          submitting={submitting}
          cancelLabel={t('kasl.report.formal.skip')}
          onCancel={changed || submitting ? onCancel : onClose}
          submitLabel={t('kasl.report.formal.submit')}
        />
      </form>
    </div>
  );
}

/**
 * 글쓰기 화면의 사전 안내 (유통방지 고시 제8조): 불법촬영물 등을 올리면 삭제·접속차단되고 처벌받을 수 있다는 것을
 * 글을 쓰기 전에 알린다. 사이트 기능의 회원 글쓰기 화면과 댓글 폼이 폼 위에 둔다.
 */
export function IllegalFilmingNotice({ classNames = {} }: { classNames?: ReportClassNames }) {
  const t = useReportT();
  return (
    <p className={classNames.notice} data-kasl-illegal-filming-notice="">
      <ToneIcon tone="info" />
      {t('kasl.report.illegalFilmingNotice')}
    </p>
  );
}
