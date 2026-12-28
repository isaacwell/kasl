import { type ReactNode, useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { hasProblemCode, isApiError, isRateLimited } from '../api/errors.ts';
import { useFocusAfterRender } from '../headless/a11y/focus.tsx';
import { type CodeClock, CodeStep } from '../site/code-step.tsx';
import { WebAuthnError } from '../site/webauthn.ts';
import { ToneIcon } from '../ui/Alert.tsx';
import { inactiveStatusOf } from './api.ts';
import { Frame, type PageContext } from './auth-pages.tsx';
import { passkeyFailure, usePasskeySupport } from './extras.tsx';
import { useMemberT } from './messages/index.ts';
import { describeFailure } from './parts.tsx';
import type { MemberMe, MemberStatus, MemberTwoStepCode, MemberTwoStepStatus } from './types.ts';

/*
 * 2단계 로그인을 사용하는 회원의 두 번째 확인: 비밀번호나 소셜 계정을 확인한 뒤 로그인 양식(소셜이면 돌아온 화면) 자리에 그린다.
 *
 * - 아직 로그인한 것이 아니다. 서버는 이 브라우저의 표로 두 번째 확인만 받는다. 새로 고친 로그인 화면은 표가 있으면 여기로 이어 온다.
 * - 등록한 패스키가 있고 브라우저가 패스키를 지원하면 회원이 방법을 선택한다. 아니면 방법이 하나뿐이므로 인증 코드를 바로 요청한다.
 * - 인증 코드의 입력, 남은 시간, 연장은 가입과 같은 `CodeStep`이다(KWCAG 6.2.1, WCAG 3.3.8).
 */

/** 두 번째 확인을 시작할 때 아는 것: 로그인의 403 응답이나 새로 고친 뒤의 상태에서 온다 */
export type TwoStepWaiting = Pick<MemberTwoStepStatus, 'firstStep' | 'methods' | 'emailCode'>;

/** 코드 메일을 보낼 수 있는 수를 넘었다. 코드 확인이나 연장이 잦은 것과 문구를 구분한다 */
class MailLimitError extends Error {}

/** 보낸 코드와 그 화면이 받은 시각 */
interface SentCode {
  emailHint: string;
  sentAt: number;
  clock: CodeClock;
}

const sentCode = (code: MemberTwoStepCode): SentCode => ({
  emailHint: code.emailHint,
  sentAt: Date.now(),
  clock: code,
});

interface TwoStepLoginProps {
  context: PageContext;
  waiting: TwoStepWaiting;
  onLoggedIn: (me: MemberMe) => Promise<void>;
  /** 두 번째 확인은 맞았지만 로그인할 수 없는 계정이다(정지, 보호자 동의 필요 등) */
  onInactive: (status: Exclude<MemberStatus, 'ACTIVE'>, error: unknown) => void;
  /** 처음부터 다시 로그인해야 한다. 까닭이 있으면(시간이 지남, 잠김) 그 글을 준다 */
  onEnded: (reason: string | null) => void;
}

export function TwoStepLogin({
  context,
  waiting,
  onLoggedIn,
  onInactive,
  onEnded,
}: TwoStepLoginProps) {
  const { api, classNames } = context;
  const t = useMemberT();
  const supported = usePasskeySupport();
  const passkey = supported && waiting.methods.includes('passkey');
  const [code, setCode] = useState<SentCode | null>(() =>
    waiting.emailCode === null ? null : sentCode(waiting.emailCode),
  );
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  const rootRef = useRef<HTMLDivElement>(null);
  const focusAfterRender = useFocusAfterRender();
  // 누른 버튼이 양식과 함께 사라지므로 이 화면의 제목으로 초점을 옮긴다 (KWCAG 6.1.2). 코드 단계는 자기 제목으로 옮긴다.
  // `useEffect`에서 요청하면 코드 응답이 다음 렌더보다 먼저 왔을 때 코드 단계가 옮긴 초점을 이 제목이 도로 가져온다
  const startsWithCode = useRef(code !== null);
  useLayoutEffect(() => {
    if (!startsWithCode.current) {
      focusAfterRender(() => rootRef.current?.querySelector('h1') ?? null);
    }
  }, [focusAfterRender]);

  const describe = useCallback(
    (error: unknown) =>
      error instanceof MailLimitError
        ? t('kasl.member.twoStep.login.mailLimit')
        : describeFailure(error, t),
    [t],
  );
  /** 이 화면을 떠나는 실패면 떠나고 true */
  const leaves = (error: unknown): boolean => {
    if (hasProblemCode(error, 'two-step-expired') || hasProblemCode(error, 'two-step-locked')) {
      onEnded(describeFailure(error, t));
      return true;
    }
    const status = inactiveStatusOf(error);
    if (status === null) return false;
    onInactive(status, error);
    return true;
  };
  const requestCode = async () => {
    try {
      setCode(sentCode(await api.sendTwoStepCode()));
    } catch (error) {
      if (isRateLimited(error)) throw new MailLimitError();
      throw error;
    }
  };
  const run = (work: () => Promise<void>, describeError: (error: unknown) => string) => {
    if (busy) return;
    setBusy(true);
    setFailure(null);
    work().then(
      () => {
        setBusy(false);
      },
      (error: unknown) => {
        setBusy(false);
        if (!leaves(error)) setFailure(describeError(error));
      },
    );
  };
  const sendCode = () => {
    run(requestCode, describe);
  };
  // 방법이 이메일뿐이면 바로 한 번 보낸다. 화면이 다시 그려져도 메일이 또 나가지 않게 보냈는지 적어 둔다
  const requested = useRef(false);
  useEffect(() => {
    if (requested.current || passkey || code !== null) return;
    requested.current = true;
    sendCode();
    // 이 화면을 연 때 한 번만
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const passkeyButton = (main: boolean) => (
    <button
      type="button"
      className={main ? classNames.button : classNames.secondaryButton}
      aria-disabled={busy ? true : undefined}
      onClick={() => {
        run(
          async () => {
            await onLoggedIn(await api.verifyTwoStepPasskey());
          },
          (error) =>
            error instanceof WebAuthnError
              ? passkeyFailure(error, t)
              : isApiError(error, 'unauthorized')
                ? t('kasl.member.twoStep.login.passkeyFailed')
                : describe(error),
        );
      }}
    >
      {t('kasl.member.twoStep.login.passkey')}
    </button>
  );
  let step: ReactNode;
  if (code !== null) {
    step = (
      <>
        <CodeStep
          email={code.emailHint}
          sentAt={code.sentAt}
          initialClock={code.clock}
          classNames={classNames}
          heading={t('kasl.member.twoStep.login.codeHeading')}
          submitLabel={t('kasl.member.twoStep.login.submit')}
          note={t('kasl.member.twoStep.login.codeNote')}
          describeFailure={describe}
          onVerify={async (value) => {
            let me: MemberMe;
            try {
              me = await api.verifyTwoStepCode(value);
            } catch (error) {
              if (leaves(error)) return;
              throw error;
            }
            await onLoggedIn(me);
          }}
          onExtend={async () => {
            try {
              return await api.extendTwoStepCode();
            } catch (error) {
              leaves(error);
              throw error;
            }
          }}
          onResend={async () => {
            try {
              await requestCode();
            } catch (error) {
              leaves(error);
              throw error;
            }
          }}
        />
        {passkey && <p className={classNames.actions}>{passkeyButton(false)}</p>}
      </>
    );
  } else if (passkey) {
    step = (
      <>
        <p className={classNames.actions}>
          {passkeyButton(true)}{' '}
          <button
            type="button"
            className={classNames.secondaryButton}
            aria-disabled={busy ? true : undefined}
            onClick={sendCode}
          >
            {t('kasl.member.twoStep.login.emailCode')}
          </button>
        </p>
        <p className={classNames.help}>{t('kasl.member.twoStep.login.emailCodeHelp')}</p>
      </>
    );
  } else {
    // 보내는 중이거나 보내지 못했다. 보내지 못했으면 다시 요청할 수 있게 한다
    step = (
      <>
        <p role="status">{busy ? t('kasl.member.twoStep.login.sending') : ''}</p>
        {failure !== null && (
          <p className={classNames.actions}>
            <button type="button" className={classNames.button} onClick={sendCode}>
              {t('kasl.member.twoStep.login.emailCode')}
            </button>
          </p>
        )}
      </>
    );
  }
  return (
    <div ref={rootRef} data-kasl-member-two-step="">
      <Frame
        name="two-step"
        title={t('kasl.member.twoStep.login.title')}
        lead={t(
          waiting.firstStep === 'social'
            ? 'kasl.member.twoStep.login.lead.social'
            : 'kasl.member.twoStep.login.lead.password',
        )}
        classNames={classNames}
      >
        {step}
        <p role="alert" className={failure === null ? undefined : classNames.alert}>
          {failure !== null ? <ToneIcon tone="danger" /> : null}
          {failure ?? ''}
        </p>
        <p className={classNames.actions}>
          <button
            type="button"
            className={classNames.secondaryButton}
            onClick={() => {
              run(async () => {
                await api.logout();
                onEnded(null);
              }, describe);
            }}
          >
            {t('kasl.member.twoStep.login.restart')}
          </button>
        </p>
      </Frame>
    </div>
  );
}
