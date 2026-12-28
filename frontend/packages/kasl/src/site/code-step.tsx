import { ToneIcon } from '../ui/Alert.tsx';
import { FieldErrorIcon } from '../ui/form.tsx';
import { type ReactNode, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { hasProblemCode } from '../api/errors.ts';
import {
  DEADLINE_NOTICE_BEFORE_MS,
  DEADLINE_WARNING_BEFORE_MS,
  deadlineStage,
  useDeadlineNow,
} from '../headless/deadline.ts';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { type FormFieldBinding, useField, useForm } from '../headless/form.ts';
import { announce } from '../headless/a11y/live-region.tsx';
import { Dialog, DialogDescription, DialogTitle } from '../headless/Dialog.tsx';
import { formatDateTime } from '../i18n/format.ts';
import { useKaslT, useLocale } from '../i18n/react.tsx';

/*
 * 이메일로 받은 6자리 인증 코드를 넣는 단계: 회원 가입·이메일 변경과 비회원 댓글이 함께 쓴다. 부르는 API와 실패 문구는
 * 쓰는 모듈이 넘긴다.
 *
 * - 칸은 하나다(여섯 칸으로 나누지 않는다): 화면 낭독기와 붙여넣기, 키보드가 보통 글자 칸과 같다.
 *   `autocomplete="one-time-code"`라 휴대폰이 받은 메일의 코드를 제안할 수 있고, `inputmode="numeric"`이라 숫자 자판이 뜬다.
 * - 붙여넣기를 막지 않는다. 붙여 넣은 값의 공백·붙임표는 지우고 숫자만 여섯 자리까지 남긴다("123 456"도 받는다).
 * - 틀린 코드는 칸 옆의 오류로(남은 입력 수 포함), 쓸 수 없는 코드는 다시 받기를 권하는 알림으로 알린다.
 * - 남은 시간은 글로 보이고 30초마다 고친다. 화면 낭독기에는 고칠 때마다 읽히지 않게 알림 영역에 넣지 않는다.
 *   기한이 지나면 한 번만 알린다.
 * - 시간 제한과 연장 방법은 처음부터 글로 알린다(제작기법 176쪽). [시간 연장]은 언제든 누를 수 있고, 같은 코드의 기한을
 *   서버에서 지금부터 10분으로 늘린다(코드 하나에 10번, 처음부터 100분까지, KWCAG 6.2.1).
 * - 세션 만료 경고(`MemberSession`)와 같은 단계로 알린다: 2분 전에 알림 영역으로 예고하고, 1분 전(심사 기준 20초 이상)에
 *   경고 대화상자(`alertdialog`)를 띄워 초점을 [시간 연장]으로 옮긴다. 경고는 [닫기]·Esc로 닫을 수 있고 닫아도 연장되지 않는다.
 *   더 연장할 수 없는 코드는 [코드 다시 받기]를 권한다. 더 누를 수 없는 [시간 연장]은 없애지 않고 `aria-disabled`로 둔다.
 * - [코드 다시 받기]를 누르면 앞 코드는 쓸 수 없고, 보냈다는 사실을 상태 영역으로 알린다.
 *   다시 받는 데 비밀번호가 드는 단계(이메일 변경)는 비밀번호를 화면에 들고 있지 않고 앞 단계로 돌아가 다시 받는다(`onRestart`).
 */

/** 코드 단계의 모양. 회원·댓글의 클래스 묶음이 그대로 들어맞게 이 부품이 쓰는 이름만 둔다 */
export interface CodeStepClassNames {
  form?: string | undefined;
  sectionTitle?: string | undefined;
  /** 제목이 `<h3>`일 때의 모양(`headingLevel` 3) */
  subsectionTitle?: string | undefined;
  lead?: string | undefined;
  help?: string | undefined;
  field?: string | undefined;
  label?: string | undefined;
  required?: string | undefined;
  input?: string | undefined;
  error?: string | undefined;
  actions?: string | undefined;
  button?: string | undefined;
  secondaryButton?: string | undefined;
  alert?: string | undefined;
  notice?: string | undefined;
  dialog?: string | undefined;
  dialogBackdrop?: string | undefined;
  dialogTitle?: string | undefined;
}

/** 코드의 남은 시간과 연장 수(서버의 답). 이 기기의 시계가 틀려도 되게 시각이 아니라 남은 초로 받는다 */
export interface CodeClock {
  expiresInSeconds: number;
  extensionsLeft: number;
}

/** 코드의 유효 시간(서버와 같다). 연장하면 그때부터 이만큼이다 */
export const CODE_VALIDITY_MS = 10 * 60_000;

/** 코드 하나를 연장할 수 있는 횟수(서버와 같다) */
export const CODE_MAX_EXTENSIONS = 10;

/** 만료 몇 ms 전에 알림 영역으로 예고할지 (세션 경고와 같다, 공용 `headless/deadline.ts`) */
const CODE_NOTICE_BEFORE_MS = DEADLINE_NOTICE_BEFORE_MS;

/** 만료 몇 ms 전에 경고 대화상자를 띄울지 (세션 경고와 같다. 심사 기준은 20초 이상) */
export const CODE_WARNING_BEFORE_MS = DEADLINE_WARNING_BEFORE_MS;

const CODE_DIGITS = 6;

/** 붙여 넣거나 입력한 값에서 숫자만 여섯 자리까지 남긴다 */
export function normalizeCode(value: string): string {
  return value.replace(/\D/g, '').slice(0, CODE_DIGITS);
}

interface CodeRowProps extends FormFieldBinding<string> {
  label: string;
  help: string;
  classNames: CodeStepClassNames;
}

/** 인증 코드 칸: 보이는 레이블 + 숫자 칸 + 도움말 + 칸 옆의 오류 */
export function CodeRow({
  label,
  help,
  name,
  value,
  onChange,
  error,
  inputRef,
  classNames,
}: CodeRowProps) {
  const t = useKaslT();
  const { labelProps, controlProps, helpProps, errorProps } = useField({
    error,
    hasHelp: true,
    required: true,
  });
  return (
    <div className={classNames.field}>
      <label {...labelProps} className={classNames.label}>
        {label}
        <span className={classNames.required}>{` (${t('kasl.a11y.required')})`}</span>
      </label>
      <input
        {...controlProps}
        ref={inputRef}
        type="text"
        name={name}
        value={value}
        // eslint-disable-next-line no-restricted-syntax -- 인증 코드는 셈하지 않는 숫자다
        inputMode="numeric"
        autoComplete="one-time-code"
        pattern="[0-9]*"
        spellCheck={false}
        autoCapitalize="off"
        className={classNames.input}
        onChange={(event) => {
          onChange(normalizeCode(event.target.value));
        }}
      />
      <p {...helpProps} className={classNames.help}>
        {help}
      </p>
      {error !== undefined && (
        <p {...errorProps} className={classNames.error}>
          <FieldErrorIcon />
          {error}
        </p>
      )}
    </div>
  );
}

/** 실패 안내(`role="alert"`). 내용이 없어도 자리를 둔다: 나중에 채운 글이 읽힌다 */
function FailureAlert({
  text,
  classNames,
}: {
  text: string | null;
  classNames: CodeStepClassNames;
}) {
  return (
    <p role="alert" className={text === null ? undefined : classNames.alert}>
      {text !== null ? <ToneIcon tone="danger" /> : null}
      {text ?? ''}
    </p>
  );
}

/** 연장했거나 이어 쓰는 코드의 기한. 어느 코드(`sentAt`)의 것인지 함께 둔다: 새 코드를 받으면 버린다 */
interface ExtendedClock {
  sentAt: number;
  expiresAt: number;
  left: number;
}

export interface CodeStepProps {
  /** 코드를 보낸 주소 */
  email: string;
  /** 코드를 보낸 시각(ms). 다시 받으면 바뀐다 */
  sentAt: number;
  classNames: CodeStepClassNames;
  /** 단계의 제목. 단계가 바뀌면 이 제목으로 초점을 옮긴다 */
  heading: string;
  /** 제목의 단계. 구역의 제목(`<h2>`) 아래에 두는 화면은 3을 준다. 기본 2 */
  headingLevel?: 2 | 3;
  submitLabel: string;
  /**
   * 보낸 주소 안내 아래에 늘 보일 글. 이미 가입된 주소면 코드 대신 안내 메일이 간다는 것처럼, 화면이 가입 여부를 모른 채
   * 알릴 것을 둔다
   */
  note?: string;
  /**
   * 이미 보낸 코드를 이어 쓸 때의 남은 시간과 연장 수(`sentAt`부터 잰다). 새 코드를 받아 `sentAt`이 바뀌면 버리고 처음 값을 쓴다.
   * 없으면 방금 보낸 코드다
   */
  initialClock?: CodeClock | undefined;
  /** 틀린 코드·쓸 수 없는 코드가 아닌 실패의 문구. 문구는 쓰는 모듈의 것이다 */
  describeFailure: (error: unknown) => string;
  /** 코드를 보낸다. 칸 오류(틀린 코드)는 이 단계가 다룬다 */
  onVerify: (code: string) => Promise<void>;
  /**
   * 같은 코드의 기한을 서버에서 늘린다. 더 늘릴 수 없으면 409 `code-extension-limit`, 쓸 수 있는 코드가 없으면
   * 400 `code-expired`로 실패한다
   */
  onExtend: () => Promise<CodeClock>;
  /** 새 코드를 받는다. 끝나면 `sentAt`을 바꿔 다시 그린다. `onRestart`와 둘 중 하나만 준다 */
  onResend?: () => Promise<void>;
  /**
   * [코드 다시 받기]를 누르면 앞 단계로 돌아간다: 다시 받는 요청에 비밀번호처럼 화면이 들고 있지 않는 값이 들 때 쓴다.
   * 돌아간 단계가 그 값을 다시 받아 코드를 보낸다
   */
  onRestart?: () => void;
  /** 주소를 바꾸러 앞 단계로 돌아간다. 없으면 버튼을 그리지 않는다 */
  onChangeEmail?: () => void;
  /** 그 버튼의 글. 기본은 "이메일 주소 변경" */
  changeEmailLabel?: string;
  /**
   * 앞 단계를 거쳐 새 코드를 다시 받아 왔는지(`onRestart`). 참이면 [코드 다시 받기]로 받았을 때와 같이 "새 코드를 보냈다"를
   * 화면에 보이고 읽어 준다
   */
  resent?: boolean;
  /** 단계 아래에 더 그릴 것 */
  children?: ReactNode;
}

/** 코드를 받은 뒤의 단계: 안내, 코드 칸, 남은 시간, [확인], [코드 다시 받기] */
export function CodeStep({
  email,
  sentAt,
  classNames,
  heading,
  headingLevel = 2,
  submitLabel,
  note,
  initialClock,
  describeFailure,
  onVerify,
  onExtend,
  onResend,
  onRestart,
  onChangeEmail,
  changeEmailLabel,
  resent = false,
  children,
}: CodeStepProps) {
  const t = useKaslT();
  const failureText = (error: unknown) => (error === null ? null : describeFailure(error));
  const locale = useLocale();
  const Heading = headingLevel === 2 ? 'h2' : 'h3';
  const headingRef = useRef<HTMLHeadingElement>(null);
  const extendRef = useRef<HTMLButtonElement>(null);
  const [resendState, setResendState] = useState<'idle' | 'sending' | 'sent'>(
    resent ? 'sent' : 'idle',
  );
  const [resendError, setResendError] = useState<unknown>(null);
  const [extended, setExtended] = useState<ExtendedClock | null>(() =>
    initialClock === undefined
      ? null
      : {
          sentAt,
          expiresAt: sentAt + initialClock.expiresInSeconds * 1000,
          left: initialClock.extensionsLeft,
        },
  );
  const [extending, setExtending] = useState(false);
  const [extendError, setExtendError] = useState<unknown>(null);
  /** [닫기]로 닫은 경고: 그때의 기한. 연장해 기한이 바뀌면 다음 경고는 다시 뜬다 */
  const [dismissedFor, setDismissedFor] = useState<number | null>(null);
  // 새 코드를 받으면(`sentAt`이 바뀌면) 앞 코드의 연장은 버리고 처음 기한과 횟수로 돌아간다
  const clock = extended !== null && extended.sentAt === sentAt ? extended : null;
  const expiresAt = clock?.expiresAt ?? sentAt + CODE_VALIDITY_MS;
  const extensionsLeft = clock?.left ?? CODE_MAX_EXTENSIONS;
  const [now, refreshNow] = useDeadlineNow(expiresAt);
  const stage = deadlineStage(now, expiresAt);
  const expired = stage === 'expired';
  const minutesLeft = Math.max(1, Math.round((expiresAt - now) / 60_000));
  const canExtend = !expired && extensionsLeft > 0;
  const warningOpen = stage === 'warning' && dismissedFor !== expiresAt;
  useLayoutEffect(() => {
    if (headingRef.current !== null) focusByCode(headingRef.current);
  }, []);
  // 이 단계를 열자마자 경고가 뜨면(앞서 보낸 코드를 이어 쓰는데 1분도 남지 않았을 때) 경고를 닫아도 초점이 돌아갈 자리가 없다:
  // 누른 버튼은 앞 단계와 함께 사라졌다. 그때는 이 단계의 제목으로 옮긴다
  useLayoutEffect(() => {
    if (!warningOpen && document.activeElement === document.body && headingRef.current !== null) {
      focusByCode(headingRef.current);
    }
  }, [warningOpen]);
  // 앞 단계에서 다시 받아 왔으면 한 번 읽어 준다(상태 줄은 처음부터 글이 있어 읽히지 않는다)
  useEffect(() => {
    if (resent) announce(t('kasl.code.resent', { email }));
    // 이 단계를 연 때 한 번만
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
  // 기한이 지난 것은 한 번만 알린다(남은 시간의 글은 고칠 때마다 읽히지 않는다)
  useEffect(() => {
    if (expired) announce(t('kasl.code.expiredTime'));
  }, [expired, t]);
  // 2분 전 예고는 화면을 바꾸지 않고 알림 영역으로만 읽는다(세션 경고와 같다). 기한마다 한 번이다
  const noticeText =
    extensionsLeft > 0
      ? t('kasl.code.notice', { minutes: CODE_NOTICE_BEFORE_MS / 60_000 })
      : t('kasl.code.noticeNoExtend', { minutes: CODE_NOTICE_BEFORE_MS / 60_000 });
  useEffect(() => {
    if (stage === 'notice') announce(noticeText);
  }, [stage, noticeText, expiresAt]);

  const extend = () => {
    if (extending || !canExtend) return;
    setExtending(true);
    setExtendError(null);
    onExtend().then(
      (result) => {
        // 서버의 기한이 아니라 남은 초로 잰다: 이 기기의 시계가 틀려도 남은 시간은 같다
        const at = Date.now() + result.expiresInSeconds * 1000;
        setExtended({ sentAt, expiresAt: at, left: result.extensionsLeft });
        refreshNow();
        setExtending(false);
        announce(t('kasl.code.extended', { time: formatDateTime(at, locale) }));
      },
      (error: unknown) => {
        // 더 늘릴 수 없는 코드는 횟수를 다 쓴 것으로 본다: [시간 연장]을 쓸 수 없게 하고 [코드 다시 받기]를 권한다
        if (hasProblemCode(error, 'code-extension-limit')) {
          setExtended({ sentAt, expiresAt, left: 0 });
        }
        setExtendError(error);
        setExtending(false);
      },
    );
  };
  const extendFailure = hasProblemCode(extendError, 'code-extension-limit') ? (
    <p role="alert" className={classNames.alert}>
      <ToneIcon tone="danger" />
      {extendError.detail ?? t('kasl.code.error.extensionLimit')}
    </p>
  ) : hasProblemCode(extendError, 'code-expired') ? (
    <p role="alert" className={classNames.alert}>
      <ToneIcon tone="danger" />
      {extendError.detail ?? t('kasl.code.error.expired')}
    </p>
  ) : (
    <FailureAlert text={failureText(extendError)} classNames={classNames} />
  );
  const extendButton = (ref?: typeof extendRef) => (
    <button
      ref={ref}
      type="button"
      className={classNames.secondaryButton}
      aria-disabled={extending || !canExtend ? true : undefined}
      onClick={extend}
    >
      {t('kasl.code.extend')}
    </button>
  );
  const form = useForm({
    initialValues: { code: '' },
    validate: (values) =>
      values.code.length === CODE_DIGITS ? {} : { code: t('kasl.code.error.digits') },
    onSubmit: async (values) => {
      try {
        await onVerify(values.code);
      } catch (error) {
        // 틀린 코드는 칸 옆에서 알린다(서버의 글에 남은 입력 수가 있다). 그 밖은 아래의 알림으로
        if (hasProblemCode(error, 'code-invalid')) {
          return { code: error.detail ?? t('kasl.code.error.wrong') };
        }
        throw error;
      }
      return undefined;
    },
  });
  const { submitError } = form;
  return (
    <form noValidate className={classNames.form} onSubmit={form.handleSubmit}>
      <Heading
        ref={headingRef}
        tabIndex={-1}
        className={headingLevel === 2 ? classNames.sectionTitle : classNames.subsectionTitle}
      >
        {heading}
      </Heading>
      <p className={classNames.lead}>{t('kasl.code.sent', { email })}</p>
      {note !== undefined && <p className={classNames.help}>{note}</p>}
      <CodeRow
        label={t('kasl.code.label')}
        help={t('kasl.code.help')}
        {...form.field('code')}
        classNames={classNames}
      />
      <p className={classNames.help} data-kasl-member-code-time="">
        {expired
          ? t('kasl.code.expiredTime')
          : t('kasl.code.timeLeft', {
              time: formatDateTime(expiresAt, locale),
              minutes: minutesLeft,
            })}{' '}
        {extensionsLeft > 0
          ? t('kasl.code.extendHelp', { count: extensionsLeft })
          : t('kasl.code.extendNone')}
      </p>
      <p className={classNames.actions}>{extendButton()}</p>
      {!warningOpen && extendFailure}
      {hasProblemCode(submitError, 'code-expired') ? (
        <p role="alert" className={classNames.alert}>
          <ToneIcon tone="danger" />
          {submitError.detail ?? t('kasl.code.error.expired')}
        </p>
      ) : (
        <FailureAlert text={failureText(submitError)} classNames={classNames} />
      )}
      <p className={classNames.actions}>
        <button
          type="submit"
          className={classNames.button}
          aria-disabled={form.submitting ? true : undefined}
          onClick={(event) => {
            if (form.submitting) event.preventDefault();
          }}
        >
          {submitLabel}
        </button>{' '}
        <button
          type="button"
          className={classNames.secondaryButton}
          aria-disabled={resendState === 'sending' ? true : undefined}
          onClick={() => {
            if (resendState === 'sending') return;
            if (onRestart !== undefined) {
              onRestart();
              return;
            }
            if (onResend === undefined) return;
            setResendState('sending');
            setResendError(null);
            onResend().then(
              () => {
                form.reset();
                // 앞 코드의 연장 실패는 새 코드와 상관없다
                setExtendError(null);
                setResendState('sent');
              },
              (error: unknown) => {
                setResendError(error);
                setResendState('idle');
              },
            );
          }}
        >
          {t('kasl.code.resend')}
        </button>
        {onChangeEmail !== undefined && (
          <>
            {' '}
            <button type="button" className={classNames.secondaryButton} onClick={onChangeEmail}>
              {changeEmailLabel ?? t('kasl.code.changeEmail')}
            </button>
          </>
        )}
      </p>
      <p role="status" className={resendState === 'sent' ? classNames.notice : undefined}>
        {resendState === 'sent' ? <ToneIcon tone="info" /> : null}
        {resendState === 'sent' ? t('kasl.code.resent', { email }) : ''}
      </p>
      <FailureAlert text={failureText(resendError)} classNames={classNames} />
      {children}
      <Dialog
        open={warningOpen}
        role="alertdialog"
        onClose={() => {
          setDismissedFor(expiresAt);
        }}
        {...(canExtend ? { initialFocus: extendRef } : {})}
        {...(classNames.dialog === undefined ? {} : { className: classNames.dialog })}
        {...(classNames.dialogBackdrop === undefined
          ? {}
          : { backdropClassName: classNames.dialogBackdrop })}
      >
        <DialogTitle
          {...(classNames.dialogTitle === undefined ? {} : { className: classNames.dialogTitle })}
        >
          {t('kasl.code.warningTitle')}
        </DialogTitle>
        <DialogDescription>
          {extensionsLeft > 0
            ? t('kasl.code.warningBody', {
                time: formatDateTime(expiresAt, locale),
                count: extensionsLeft,
              })
            : t('kasl.code.warningBodyNoExtend', {
                time: formatDateTime(expiresAt, locale),
              })}
        </DialogDescription>
        {extendFailure}
        <p className={classNames.actions}>
          {canExtend && <>{extendButton(extendRef)} </>}
          <button
            type="button"
            className={canExtend ? classNames.secondaryButton : classNames.button}
            onClick={() => {
              setDismissedFor(expiresAt);
            }}
          >
            {t('kasl.code.close')}
          </button>
        </p>
      </Dialog>
    </form>
  );
}
