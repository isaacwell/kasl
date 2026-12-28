import { useQuery } from '@tanstack/react-query';
import { type RefCallback, type RefObject, useLayoutEffect, useRef, useState } from 'react';
import { apiKey } from '../api/query.ts';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { CodeStep } from '../site/code-step.tsx';
import { ToneIcon } from '../ui/Alert.tsx';
import { type MemberApi, MEMBER_PASSKEYS_URL, type MemberSecondCheckAction } from './api.ts';
import { passkeyFailure, usePasskeySupport } from './extras.tsx';
import { useMemberT } from './messages/index.ts';
import { type MemberClassNames, describeFailure } from './parts.tsx';

/*
 * 로그인한 회원이 로그인 수단을 바꾸기 전에 현재 비밀번호에 더해 한 번 더 하는 확인: 지금 이메일로 받은 인증 코드나 등록한 패스키.
 * 2단계 로그인을 켜고 끌 때와, 켠 회원이 패스키를 등록하거나 이메일을 변경할 때 쓴다.
 *
 * - 비밀번호는 코드나 패스키 옵션을 받을 때 한 번만 보낸다. 화면이 들고 기다리지 않는다: 코드를 다시 받으려면 다시 입력한다.
 * - 등록한 패스키가 있고 브라우저가 지원하면 두 방법 가운데 회원이 선택한다. 아니면 코드뿐이다.
 */

export type SecondCheckMethod = 'passkey' | 'email-code';

/** 코드를 보낸 시각과, 다시 받은 코드인지 */
export interface CodeSent {
  sentAt: number;
  resent: boolean;
}

/** 코드를 막 보냈다 */
export const codeSent = (resent: boolean): CodeSent => ({ sentAt: Date.now(), resent });

/** 등록한 패스키로 확인할 수 있는지. `enabled`가 거짓이면(확인이 필요 없으면) 묻지 않는다 */
export function useSecondCheckPasskey(api: MemberApi, enabled: boolean): boolean {
  const supported = usePasskeySupport();
  const passkeys = useQuery({
    queryKey: apiKey(MEMBER_PASSKEYS_URL),
    queryFn: () => api.passkeys(),
    enabled: enabled && supported,
  });
  return enabled && supported && (passkeys.data?.length ?? 0) > 0;
}

/**
 * 비밀번호 단계로 돌아온 코드 다시 받기. 비밀번호 칸으로 초점을 옮긴다: 그 칸의 `inputRef`를 `focusOnResend`로 감싼다.
 */
export function useResending() {
  const [resending, setResending] = useState(false);
  const inputRef = useRef<HTMLElement | null>(null);
  useLayoutEffect(() => {
    if (resending && inputRef.current !== null) focusByCode(inputRef.current);
  }, [resending]);
  const focusOnResend =
    (register: RefCallback<HTMLElement>): RefCallback<HTMLElement> =>
    (element) => {
      register(element);
      inputRef.current = element;
    };
  return { resending, setResending, focusOnResend };
}

/** 비밀번호 폼의 끝에 두는 버튼. 누른 방법을 `method`에 적고 폼을 보낸다 */
export function SecondCheckButtons({
  passkey,
  resending,
  method,
  classNames,
}: {
  passkey: boolean;
  resending: boolean;
  method: RefObject<SecondCheckMethod>;
  classNames: MemberClassNames;
}) {
  const t = useMemberT();
  const button = (value: SecondCheckMethod, label: string) => (
    <button
      type="submit"
      className={classNames.secondaryButton}
      onClick={() => {
        method.current = value;
      }}
    >
      {label}
    </button>
  );
  const byPasskey = passkey && button('passkey', t('kasl.member.twoStep.login.passkey'));
  const byCode = button(
    'email-code',
    resending
      ? t('kasl.code.resend')
      : passkey
        ? t('kasl.member.twoStep.login.emailCode')
        : t('kasl.member.twoStep.sendCode'),
  );
  // Enter는 첫 버튼을 누른 것과 같다: 코드를 다시 받으러 왔으면 그 버튼을 앞에 둔다
  return (
    <p className={classNames.actions}>
      {resending ? byCode : byPasskey} {resending ? byPasskey : byCode}
    </p>
  );
}

/** 이메일을 받을 수 없고 패스키도 없는 회원이 할 일. 확인을 요구하는 자리에 늘 보인다 */
export function SecondCheckHelp({ email, subject }: { email: string; subject: string }) {
  const t = useMemberT();
  return (
    <>
      <p>{t('kasl.member.secondCheck.why', { email, subject })}</p>
      <p>{t('kasl.member.secondCheck.lost')}</p>
    </>
  );
}

/** 폼 끝의 실패 글. 패스키 창에서 난 실패도 까닭을 알린다 */
export function SecondCheckFailure({
  error,
  classNames,
}: {
  error: unknown;
  classNames: MemberClassNames;
}) {
  const t = useMemberT();
  return (
    <p role="alert" className={error === null ? undefined : classNames.alert}>
      {error !== null ? <ToneIcon tone="danger" /> : null}
      {error === null ? '' : passkeyFailure(error, t)}
    </p>
  );
}

/** 지금 이메일로 받은 코드를 입력하는 단계 */
export function SecondCheckCode({
  api,
  action,
  email,
  sent,
  heading,
  submitLabel,
  classNames,
  onVerify,
  onRestart,
  onCancel,
}: {
  api: MemberApi;
  action: MemberSecondCheckAction;
  email: string;
  sent: CodeSent;
  heading: string;
  submitLabel: string;
  classNames: MemberClassNames;
  onVerify: (code: string) => Promise<void>;
  /** 코드를 다시 받으러 비밀번호 단계로 돌아간다 */
  onRestart: () => void;
  onCancel: () => void;
}) {
  const t = useMemberT();
  return (
    <CodeStep
      email={email}
      sentAt={sent.sentAt}
      resent={sent.resent}
      classNames={classNames}
      heading={heading}
      headingLevel={3}
      submitLabel={submitLabel}
      describeFailure={(error) => describeFailure(error, t)}
      onVerify={onVerify}
      onExtend={() => api.extendSecondCheck(action)}
      onRestart={onRestart}
      changeEmailLabel={t('kasl.member.twoStep.cancel')}
      onChangeEmail={onCancel}
    />
  );
}
