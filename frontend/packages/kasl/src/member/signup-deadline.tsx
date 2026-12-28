import { useEffect, useRef, useState } from 'react';
import { hasProblemCode } from '../api/errors.ts';
import { announce } from '../headless/a11y/live-region.tsx';
import { Dialog, DialogDescription, DialogTitle } from '../headless/Dialog.tsx';
import { DEADLINE_NOTICE_BEFORE_MS, deadlineStage, useDeadlineNow } from '../headless/deadline.ts';
import { formatDateTime } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { ToneIcon } from '../ui/Alert.tsx';
import { useMemberT } from './messages/index.ts';
import { FailureAlert, type MemberClassNames } from './parts.tsx';
import type { MemberCodeExtension } from './types.ts';

/** 가입을 마쳐야 하는 기한과 남은 연장 수. 기한은 이 기기의 시각(ms)이다 */
export interface SignupClock {
  expiresAt: number;
  extensionsLeft: number;
}

/** 서버가 준 남은 초로 이 기기의 기한을 정한다: 기기의 시계가 틀려도 남은 시간은 같다 */
export function signupClockOf(result: {
  expiresInSeconds: number;
  extensionsLeft: number;
}): SignupClock {
  return {
    expiresAt: Date.now() + result.expiresInSeconds * 1000,
    extensionsLeft: result.extensionsLeft,
  };
}

/**
 * 가입 정보 입력 단계의 남은 시간과 [시간 연장] (KWCAG 6.2.1). 인증 코드 단계(`CodeStep`)와
 * 같은 방식이다.
 *
 * - 끝나는 시각과 남은 분, 늘리는 방법(남은 연장 수)을 처음부터 글로 보인다(제작기법 176쪽 "시작 전에 알림"). 30초마다 고치며
 *   알림 영역에 넣지 않는다.
 * - [시간 연장]은 언제든 누를 수 있고 서버에서 확인된 상태를 지금부터 30분으로 늘린다(10번까지, 인증한 때부터 300분까지).
 *   늘리면 새 기한을 알림 영역으로 알린다. 더 늘릴 수 없으면 버튼은 `aria-disabled`로 남긴다.
 * - 2분 전에 알림 영역으로 예고하고, 1분 전에 경고 대화상자(`alertdialog`)를 띄워 초점을 [시간 연장]으로 옮긴다.
 *   경고는 [닫기]·Esc로 닫을 수 있고 닫아도 연장되지 않는다.
 * - 시간이 지나면 한 번 알리고 이메일 인증으로 돌아가는 버튼을 보인다(보내도 서버가 거절해 같은 곳으로 돌아간다).
 *   돌아갈 때 쓴 닉네임과 선택 항목은 화면이 들고 있다가 다시 채운다(비밀번호는 버린다).
 */
export function SignupDeadline({
  clock,
  classNames,
  onExtend,
  onExtended,
  onRestart,
}: {
  clock: SignupClock;
  classNames: MemberClassNames;
  /** 서버에서 기한을 늘린다. 더 늘릴 수 없으면 409 `code-extension-limit`, 확인된 상태가 없으면 409 `verification-required` */
  onExtend: () => Promise<MemberCodeExtension>;
  /** 늘린(또는 더 늘릴 수 없게 된) 기한 */
  onExtended: (clock: SignupClock) => void;
  onRestart: () => void;
}) {
  const t = useMemberT();
  const locale = useLocale();
  const extendRef = useRef<HTMLButtonElement>(null);
  const { expiresAt, extensionsLeft } = clock;
  const [now, refreshNow] = useDeadlineNow(expiresAt);
  const [extending, setExtending] = useState(false);
  const [extendError, setExtendError] = useState<unknown>(null);
  /** [닫기]로 닫은 경고: 그때의 기한. 연장해 기한이 바뀌면 다음 경고는 다시 뜬다 */
  const [dismissedFor, setDismissedFor] = useState<number | null>(null);
  const stage = deadlineStage(now, expiresAt);
  const expired = stage === 'expired';
  const time = formatDateTime(expiresAt, locale);
  const minutes = Math.max(1, Math.round((expiresAt - now) / 60_000));
  const canExtend = !expired && extensionsLeft > 0;
  const warningOpen = stage === 'warning' && dismissedFor !== expiresAt;
  // 2분 전 예고는 화면을 바꾸지 않고 알림 영역으로만 읽는다. 기한마다 한 번이다
  const noticeText =
    extensionsLeft > 0
      ? t('kasl.member.signup.notice', { minutes: DEADLINE_NOTICE_BEFORE_MS / 60_000 })
      : t('kasl.member.signup.noticeNoExtend', {
          minutes: DEADLINE_NOTICE_BEFORE_MS / 60_000,
          time,
        });
  useEffect(() => {
    if (stage === 'notice') announce(noticeText);
  }, [stage, noticeText, expiresAt]);
  useEffect(() => {
    if (expired) announce(t('kasl.member.signup.deadlineExpired'), 'assertive');
  }, [expired, t]);

  const extend = () => {
    if (extending || !canExtend) return;
    setExtending(true);
    setExtendError(null);
    onExtend().then(
      (result) => {
        const next = signupClockOf(result);
        onExtended(next);
        refreshNow();
        setExtending(false);
        announce(
          t('kasl.member.signup.extended', { time: formatDateTime(next.expiresAt, locale) }),
        );
      },
      (error: unknown) => {
        // 더 늘릴 수 없으면 횟수를 다 쓴 것으로 본다: [시간 연장]을 쓸 수 없게 한다
        if (hasProblemCode(error, 'code-extension-limit'))
          onExtended({ expiresAt, extensionsLeft: 0 });
        setExtendError(error);
        setExtending(false);
      },
    );
  };

  if (expired) {
    return (
      <div data-kasl-signup-deadline="expired">
        <p className={classNames.alert}>
          <ToneIcon tone="danger" />
          {t('kasl.member.signup.deadlineExpired')}
        </p>
        <p className={classNames.actions}>
          <button type="button" className={classNames.button} onClick={onRestart}>
            {t('kasl.member.signup.restartEmail')}
          </button>
        </p>
      </div>
    );
  }

  const extendFailure = hasProblemCode(extendError, 'code-extension-limit') ? (
    <p role="alert" className={classNames.alert}>
      <ToneIcon tone="danger" />
      {t('kasl.member.signup.error.extensionLimit', { time })}
    </p>
  ) : hasProblemCode(extendError, 'verification-required') ? (
    <p role="alert" className={classNames.alert}>
      <ToneIcon tone="danger" />
      {t('kasl.member.signup.verificationExpired')}
    </p>
  ) : (
    <FailureAlert error={extendError} classNames={classNames} />
  );
  const extendButton = (ref?: typeof extendRef) => (
    <button
      ref={ref}
      type="button"
      className={classNames.secondaryButton}
      aria-disabled={extending || !canExtend ? true : undefined}
      onClick={extend}
    >
      {t('kasl.member.signup.extend')}
    </button>
  );
  return (
    <div data-kasl-signup-deadline={stage === 'active' ? 'active' : 'soon'}>
      <p className={classNames.help} data-kasl-signup-time="">
        {t('kasl.member.signup.timeLeft', { time, minutes })}{' '}
        {extensionsLeft > 0
          ? t('kasl.member.signup.extendHelp', { count: extensionsLeft })
          : t('kasl.member.signup.extendNone', { time })}
      </p>
      <p className={classNames.actions}>{extendButton()}</p>
      {!warningOpen && extendFailure}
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
          {t('kasl.member.signup.warningTitle')}
        </DialogTitle>
        <DialogDescription>
          {extensionsLeft > 0
            ? t('kasl.member.signup.warningBody', { time, count: extensionsLeft })
            : t('kasl.member.signup.warningBodyNoExtend', { time })}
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
    </div>
  );
}
