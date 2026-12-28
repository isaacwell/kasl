import { useKaslAdminT } from './messages/index.ts';
import { useEffect, useRef, useState } from 'react';
import { announce } from '../headless/a11y/live-region.tsx';
import {
  type SessionTimeoutOptions,
  createSessionCountdownStore,
  useMinutesLeft,
  useSessionTimeout,
} from '../site/session.ts';
import { AdminDialog } from './AdminDialog.tsx';
import { Button } from './Button.tsx';
import { ClockIcon, ErrorIcon } from './icons.tsx';

const MINUTE = 60_000;
/** 관리자 세션의 비활동 만료: 15분. 서버가 실제로 강제하는 값과 같다 */
export const ADMIN_IDLE_TIMEOUT = 15 * MINUTE;

export interface SessionTimeoutWarningProps {
  /** 서버에 활동을 알린다 (`POST /api/admin/auth/keepalive`). `AuthProvider`가 넣는다 */
  keepAlive: SessionTimeoutOptions['keepAlive'];
  /** 만료된 뒤 [로그인 화면으로]를 눌렀을 때 */
  onLogin: () => void;
  /** 만료된 순간 한 번 (캐시 비우기 등) */
  onExpire?: () => void;
  /** 기본 15분 */
  idleTimeout?: number;
  /** 기본 2분 전 예고 */
  noticeBefore?: number;
  /** 기본 1분 전 경고 */
  warningBefore?: number;
  enabled?: boolean;
  /** 서버가 아는 마지막 활동 시각(이 기기의 시계, ms). 서버의 세션 값으로 시계를 맞춘다 */
  lastActivityAt?: number | undefined;
}

const minutes = (ms: number) => Math.max(1, Math.round(ms / MINUTE));

/** 경고 부품이 머리글의 "자동 로그아웃까지 N분 [연장]"에 넘기는 값 */
const countdownStore = createSessionCountdownStore();

/**
 * 세션 만료 경고 (KWCAG 6.2.1 응답시간 조절).
 *
 * 1. 입력 없이 13분: `aria-live`로 "2분 뒤 자동으로 로그아웃됩니다"를 예고한다. 화면은 바뀌지 않고 초점도 그대로다.
 * 2. 14분: 경고 대화상자(`alertdialog`)를 띄우고 초점을 [계속 작업]으로 옮긴다. 한 번 누르면 연장된다.
 *    이 초점 이동은 코드가 한 것이라 활동으로 세지 않는다(경고창이 스스로 세션을 늘리지 않는다).
 * 3. 15분: "로그아웃되었습니다"로 바뀐다. 저절로 다른 화면으로 넘기지 않고 버튼을 눌렀을 때 옮긴다.
 *
 * 남은 시간은 매초가 아니라 이 단계에서만 알린다. 경고는 Esc로 닫히지 않는다(닫는 것이 연장인지 모호하다).
 * 로그인 뒤 머리글은 남은 분과 [연장]을 늘 보인다(`SessionCountdown`). 그 값은 이 부품이 넘긴다.
 */
export function SessionTimeoutWarning({
  keepAlive,
  onLogin,
  onExpire,
  idleTimeout = ADMIN_IDLE_TIMEOUT,
  noticeBefore = 2 * MINUTE,
  warningBefore = MINUTE,
  enabled = true,
  lastActivityAt,
}: SessionTimeoutWarningProps) {
  const t = useKaslAdminT();
  const [failed, setFailed] = useState(false);
  const [extending, setExtending] = useState(false);
  const continueRef = useRef<HTMLButtonElement>(null);
  const { stage, expiresAt, extend } = useSessionTimeout({
    idleTimeout,
    noticeBefore,
    warningBefore,
    keepAlive,
    enabled,
    syncedActivityAt: lastActivityAt,
    ...(onExpire === undefined ? {} : { onExpire }),
  });

  const noticeText = t('kasl.session.notice', { minutes: minutes(noticeBefore) });
  useEffect(() => {
    if (stage === 'notice') announce(noticeText);
  }, [stage, noticeText]);

  const keepWorking = () => {
    if (extending) return;
    setExtending(true);
    setFailed(false);
    void extend().then((extended) => {
      setExtending(false);
      setFailed(!extended);
      if (extended) announce(t('kasl.session.extended'));
      else if (stage !== 'warning') announce(t('kasl.session.extendFailed'), 'assertive');
    });
  };

  // 머리글의 [연장]은 [계속 작업]과 같다. 실패는 머리글에 칸이 없으므로 알림 영역으로 알린다
  const extendRef = useRef(keepWorking);
  useEffect(() => {
    extendRef.current = keepWorking;
  });
  useEffect(() => {
    if (expiresAt === null || stage === 'expired') {
      countdownStore.set(null);
      return undefined;
    }
    countdownStore.set({
      expiresAt,
      updatedAt: Date.now(),
      extend: () => {
        extendRef.current();
      },
    });
    return () => {
      countdownStore.set(null);
    };
  }, [expiresAt, stage]);

  if (stage === 'expired') {
    return (
      <AdminDialog
        open
        role="alertdialog"
        hidesPage
        closeOnEscape={false}
        onClose={onLogin}
        title={t('kasl.session.expiredTitle')}
        description={t('kasl.session.expiredBody')}
        footer={
          <Button variant="primary" onClick={onLogin}>
            {t('kasl.session.login')}
          </Button>
        }
      />
    );
  }

  return (
    <AdminDialog
      open={stage === 'warning'}
      role="alertdialog"
      closeOnEscape={false}
      onClose={keepWorking}
      title={t('kasl.session.warningTitle')}
      description={t('kasl.session.warningBody', { minutes: minutes(warningBefore) })}
      initialFocus={continueRef}
      footer={
        <Button
          ref={continueRef}
          variant="primary"
          aria-disabled={extending ? true : undefined}
          onClick={keepWorking}
        >
          {t('kasl.session.continue')}
        </Button>
      }
    >
      {failed && (
        <p role="alert" className="text-danger flex items-start gap-1 font-medium">
          <ErrorIcon className="mt-0.5 size-5 shrink-0" />
          {t('kasl.session.extendFailed')}
        </p>
      )}
    </AdminDialog>
  );
}

/**
 * 머리글의 "자동 로그아웃까지 N분 [연장]". 입력·활동이 있으면 다시 센다(서버에 활동을 알릴 때마다).
 * 남은 분은 알림 영역이 아니라 보통 글이라 화면 낭독기가 계속 읽지 않는다. 읽어 주는 것은 2분 전 예고와 1분 전 경고다.
 * 로그인 전이나 경고 부품이 없으면 아무것도 그리지 않는다.
 */
export function SessionCountdown() {
  const t = useKaslAdminT();
  const countdown = countdownStore.use();
  const left = useMinutesLeft(countdown);
  if (countdown === null || left === null) return null;
  const extend = countdown.extend;
  return (
    <span
      className="bg-surface-raised rounded-control text-text-muted flex min-h-10 items-center gap-2 py-1 ps-3 pe-1 text-sm"
      data-kasl-session-countdown=""
    >
      <ClockIcon className="size-4 shrink-0" />
      <span>{t('kasl.session.countdown', { minutes: left })}</span>
      {extend !== undefined && (
        <Button size="sm" onClick={extend}>
          {t('kasl.session.countdownExtend')}
        </Button>
      )}
    </span>
  );
}
