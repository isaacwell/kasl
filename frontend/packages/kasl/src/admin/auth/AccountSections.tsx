import { type KaslAdminMessageKey, useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import {
  type ReactNode,
  type SyntheticEvent,
  useEffect,
  useId,
  useLayoutEffect,
  useRef,
  useState,
  type RefObject,
} from 'react';
import { isReauthRequired } from '../../api/errors.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey } from '../../api/query.ts';
import type { DeviceLink, LoginRecord } from '../../api/types.ts';
import {
  focusByCode,
  useFocusAfterRender,
  useRemovedRowFocus,
} from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ActionStatus, type ActionStatusControl, useActionStatus } from '../ActionStatus.tsx';
import { AdminDialog, ConfirmDialog, useCloseGuard } from '../AdminDialog.tsx';
import { TextField } from '../AdminForm.tsx';
import { Button } from '../Button.tsx';
import { useUnsavedInput } from '../LeaveGuardScope.tsx';
import { DataTable } from '../DataTable.tsx';
import { Notice } from '../Notice.tsx';
import { ErrorState, LoadingState } from '../parts.tsx';
import { EMAIL_PATTERN } from '../email-format.ts';
import { StatusBadge } from '../StatusBadge.tsx';
import { useAuth, useMe } from './AuthProvider.tsx';
import { LOGIN_HISTORY_URL, RECOVERY_CODES_URL } from './auth-api.ts';
import { describeAuthError } from './errors.ts';
import { QrCode } from './QrCode.tsx';
import { paginationOf, usePagingState } from '../paging.ts';

const MINUTE = 60_000;
/** 기기 추가 링크의 유효 시간. 기기 시계가 크게 틀렸을 때만 이 값으로 잰다 */
const DEVICE_LINK_VALIDITY = 10 * MINUTE;
const EMAIL_MAX = 254;

/**
 * 작업을 실행하고 결과·실패를 알리는 함수. 내 계정 화면이 준다. 누른 버튼이 남는 구역은 버튼 아래 상태 줄(`status`)을 준다.
 * 주지 않으면 결과는 본문 위 알림으로 알린다
 */
export type RunAction = (
  action: () => Promise<string | null>,
  status?: ActionStatusControl,
) => void;

export function Section({
  title,
  headingRef,
  children,
}: {
  title: string;
  /** 제목 요소의 ref. 누른 버튼이 사라진 뒤 초점을 옮길 자리다 */
  headingRef?: RefObject<HTMLHeadingElement | null>;
  children: ReactNode;
}) {
  return (
    <section
      aria-label={title}
      className="border-line mb-8 flex flex-col gap-3 border-b pb-8 last:mb-0 last:border-b-0 last:pb-0"
    >
      <h2 ref={headingRef} className="text-xl font-bold">
        {title}
      </h2>
      {children}
    </section>
  );
}

/** 링크가 끝나기까지 남은 시간(ms). 기기 시계가 크게 틀려 말이 안 되는 값이면 정해진 유효 시간으로 잰다 */
function remainingOf(link: DeviceLink, now: number): number {
  const remaining = Date.parse(link.expiresAt) - now;
  return remaining > 0 && remaining <= DEVICE_LINK_VALIDITY + 5 * MINUTE
    ? remaining
    : DEVICE_LINK_VALIDITY;
}

export interface DeviceLinkSectionProps {
  /** 방금 만든 링크. 없으면 만들기 버튼만 보인다 */
  link: DeviceLink | null;
  onCreate: () => void;
  /** 닫는다(새 기기에서 등록을 마쳤거나 그만둘 때). 패스키 목록을 다시 불러온다 */
  onClose: () => void;
}

/**
 * 다른 기기 추가: 10분짜리 일회용 링크를 QR 코드와 글자 링크로 보인다.
 * QR 코드는 화면에서 만들고(주소에 토큰이 있어 밖으로 보내지 않는다), 같은 주소를 글자로도 함께 둔다 (KWCAG 5.1.1).
 * 남은 시간은 계속 세지 않고 1분 전과 끝났을 때만 알린다.
 */
export function DeviceLinkSection({ link, onCreate, onClose }: DeviceLinkSectionProps) {
  const t = useKaslAdminT();
  const actionRef = useRef<HTMLButtonElement>(null);
  const focusAfterRender = useFocusAfterRender();
  return (
    <Section title={t('kasl.account.device.title')}>
      <p>{t('kasl.account.device.body')}</p>
      {link === null && (
        <div>
          <Button ref={actionRef} onClick={onCreate}>
            {t('kasl.account.device.action')}
          </Button>
        </div>
      )}
      {link !== null && (
        <DeviceLinkPanel
          key={link.url}
          link={link}
          onCreate={onCreate}
          onClose={() => {
            onClose();
            // 링크를 닫으면 다시 나타나는 [다른 기기 추가]로 돌아간다
            focusAfterRender(actionRef);
          }}
        />
      )}
    </Section>
  );
}

/** 만든 링크 하나를 보이는 상자. 링크마다 새로 그려 시간을 처음부터 잰다 */
function DeviceLinkPanel({
  link,
  onCreate,
  onClose,
}: {
  link: DeviceLink;
  onCreate: () => void;
  onClose: () => void;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const [expired, setExpired] = useState(false);
  /** 끝나기 1분 전부터 참: 남은 시간 경고를 화면에도 보인다 */
  const [expiring, setExpiring] = useState(false);
  /** 링크가 끝나는 시각(이 기기의 시계) */
  const [until] = useState(() => Date.now() + remainingOf(link, Date.now()));
  const headingRef = useRef<HTMLHeadingElement>(null);

  useLayoutEffect(() => {
    if (headingRef.current !== null) focusByCode(headingRef.current);
  }, []);
  useEffect(() => {
    const remaining = until - Date.now();
    const warn = setTimeout(
      () => {
        setExpiring(true);
        announce(t('kasl.account.device.expiring'));
      },
      Math.max(0, remaining - MINUTE),
    );
    const end = setTimeout(
      () => {
        setExpired(true);
        announce(t('kasl.account.device.expired'));
      },
      Math.max(0, remaining),
    );
    return () => {
      clearTimeout(warn);
      clearTimeout(end);
    };
  }, [until, t]);

  return (
    <div className="border-line-strong rounded-card flex flex-col gap-3 border p-4">
      <h3 ref={headingRef} tabIndex={-1} className="text-lg font-bold">
        {t('kasl.account.device.linkTitle')}
      </h3>
      {expired ? (
        <Notice tone="warning">{t('kasl.account.device.expired')}</Notice>
      ) : (
        <>
          {expiring && <Notice tone="warning">{t('kasl.account.device.expiring')}</Notice>}
          <ol className="flex list-decimal flex-col gap-1 ps-5">
            <li>{t('kasl.account.device.step1')}</li>
            <li>{t('kasl.account.device.step2')}</li>
            <li>{t('kasl.account.device.step3')}</li>
          </ol>
          <div className="flex flex-wrap items-start gap-4">
            <QrCode value={link.url} label={t('kasl.account.device.qrLabel')} />
            <div className="flex min-w-0 flex-1 flex-col gap-2">
              <p className="font-medium">{t('kasl.account.device.linkLabel')}</p>
              <a href={link.url} className="text-link break-all underline">
                {link.url}
              </a>
              <p className="text-text-muted">
                {t('kasl.account.device.until', { time: formatDateTime(until, locale) })}
              </p>
            </div>
          </div>
          <p className="text-text-muted">{t('kasl.account.device.bluetooth')}</p>
        </>
      )}
      <div className="flex flex-wrap gap-2">
        <Button onClick={onClose}>{t('kasl.account.device.close')}</Button>
        <Button onClick={onCreate}>{t('kasl.account.device.again')}</Button>
      </div>
    </div>
  );
}

export interface RecoveryCodesSectionProps {
  /** 재발급을 확인했을 때 */
  onRegenerate: () => void;
  /** 구역 제목의 ref. 새 코드를 다 보고 돌아올 때 초점을 받는다 */
  headingRef: RefObject<HTMLHeadingElement | null>;
}

/** 복구 코드: 남은 개수와 재발급. 3개 이하이면 재발급을 권한다. */
export function RecoveryCodesSection({ onRegenerate, headingRef }: RecoveryCodesSectionProps) {
  const t = useKaslAdminT();
  const me = useMe();
  const { authApi } = useAuth();
  const [confirming, setConfirming] = useState(false);
  const status = useQuery({
    queryKey: apiKey(RECOVERY_CODES_URL),
    queryFn: ({ signal }) => authApi.recoveryCodeStatus(signal),
  });
  // 남은 개수는 현재 사용자 응답에도 있다. 따로 물은 값이 오면 그것을 쓴다
  const remaining = status.data?.remaining ?? me.recoveryCodesRemaining;
  const low = status.data?.low ?? remaining <= 3;

  return (
    <Section title={t('kasl.account.codes.title')} headingRef={headingRef}>
      <p>{t('kasl.account.codes.body')}</p>
      <p>{t('kasl.account.codes.remaining', { count: remaining })}</p>
      {low && <Notice tone="warning">{t('kasl.account.codes.low')}</Notice>}
      <div>
        <Button
          onClick={() => {
            setConfirming(true);
          }}
        >
          {t('kasl.account.codes.regenerate')}
        </Button>
      </div>
      <ConfirmDialog
        open={confirming}
        danger
        title={t('kasl.account.codes.regenerate')}
        description={t('kasl.account.codes.regenerateBody')}
        confirmLabel={t('kasl.account.codes.regenerate')}
        onConfirm={() => {
          setConfirming(false);
          onRegenerate();
        }}
        onCancel={() => {
          setConfirming(false);
        }}
      />
    </Section>
  );
}

export interface EmailSectionProps {
  run: RunAction;
  /** 이 화면의 작업이 도는 중인지. 보내기를 겹쳐 누르지 못하게 하고 대화상자를 닫지 않는다 */
  busy: boolean;
}

/**
 * 이메일 변경: 새 주소로 확인 메일을 보내고, 그 링크를 눌러야 주소가 바뀐다.
 * 확인을 기다리는 새 주소나 아직 확인하지 않은 지금 주소로 확인 메일을 다시 보낼 수 있다. 링크는 보통 다른 탭에서 열린다:
 * 그때 바뀐 상태를 다시 읽는 일은 `AuthProvider`가 모든 화면에서 한다.
 * 대화상자는 메일을 보낼 때까지 열어 둔다: 서버가 주소를 받아들이지 않으면 그 칸에 이유를 보이고 쓰던 주소를 고치게 한다.
 */
export function EmailSection({ run, busy }: EmailSectionProps) {
  const t = useKaslAdminT();
  const me = useMe();
  const { authApi, refresh } = useAuth();
  const [open, setOpen] = useState(false);
  const [email, setEmail] = useState('');
  const status = useActionStatus();
  const [error, setError] = useState<string | undefined>(undefined);
  const inputRef = useRef<HTMLInputElement>(null);
  const formId = useId();
  const current = me.email ?? null;
  const pendingEmail = me.pendingEmail ?? null;
  useUnsavedInput(open && email !== '');

  /** 확인 메일을 다시 보낼 주소: 기다리는 새 주소가 먼저이고, 없으면 아직 확인하지 않은 지금 주소 */
  const unverified = pendingEmail ?? (me.emailVerified ? null : current);

  const send = async (address: string) => {
    await authApi.changeEmail(address);
    await refresh();
    return t('kasl.account.emailChange.sent', { email: address });
  };

  const guard = useCloseGuard(busy, () => {
    setOpen(false);
  });

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const trimmed = email.trim();
    if (trimmed === '' || !EMAIL_PATTERN.test(trimmed)) {
      setError(
        trimmed === '' ? t('kasl.setup.email.required') : t('kasl.account.emailChange.format'),
      );
      if (inputRef.current !== null) focusByCode(inputRef.current);
      return;
    }
    run(async () => {
      try {
        const message = await send(trimmed);
        setOpen(false);
        return message;
      } catch (failure) {
        const reason = fieldErrorsFromApi<{ email: string }>(failure)?.email;
        if (reason === undefined) throw failure;
        setError(reason);
        if (inputRef.current !== null) focusByCode(inputRef.current);
        return null;
      }
    }, status);
  };

  return (
    <Section title={t('kasl.account.emailChange.title')}>
      <p>{t('kasl.account.emailChange.body')}</p>
      {pendingEmail !== null && (
        <Notice tone="info">
          {t('kasl.account.emailChange.pending', { email: pendingEmail })}{' '}
          {t('kasl.account.emailChange.resendHint')}
        </Notice>
      )}
      <div className="flex flex-wrap gap-2">
        <Button
          onClick={() => {
            setEmail('');
            setError(undefined);
            guard.reset();
            setOpen(true);
          }}
        >
          {t('kasl.account.emailChange.action')}
        </Button>
        {unverified !== null && (
          <Button
            aria-disabled={busy ? true : undefined}
            onClick={() => {
              run(() => send(unverified), status);
            }}
          >
            {t('kasl.account.emailChange.resend')}
          </Button>
        )}
      </div>
      <ActionStatus state={status.state} />
      <AdminDialog
        open={open}
        onClose={guard.close}
        closeGuard={guard}
        title={t('kasl.account.emailChange.action')}
        description={t('kasl.account.emailChange.dialogBody')}
        initialFocus={inputRef}
        footer={
          <>
            <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
              {t('kasl.confirm.cancel')}
            </Button>
            <Button
              type="submit"
              form={formId}
              variant="primary"
              aria-disabled={busy ? true : undefined}
            >
              {t('kasl.account.emailChange.submit')}
            </Button>
          </>
        }
      >
        <form id={formId} noValidate onSubmit={submit}>
          <TextField
            label={t('kasl.account.emailChange.newEmail')}
            required
            type="email"
            autoComplete="email"
            maxLength={EMAIL_MAX}
            value={email}
            error={error}
            inputRef={inputRef}
            onChange={(value) => {
              setEmail(value);
              setError(undefined);
            }}
          />
        </form>
      </AdminDialog>
    </Section>
  );
}

/** 서버가 주는 로그인 실패 사유(`LoginRecord.reason`의 enum 이름)별 문구 */
const FAILURE_REASON: Record<NonNullable<LoginRecord['reason']>, KaslAdminMessageKey> = {
  NO_CHALLENGE: 'kasl.account.history.reason.challenge',
  MALFORMED: 'kasl.account.history.reason.malformed',
  UNKNOWN_KEY: 'kasl.account.history.reason.unknownKey',
  OTHER_ACCOUNT: 'kasl.account.history.reason.otherAccount',
  ACCOUNT_DISABLED: 'kasl.account.history.reason.disabled',
  ACCOUNT_PENDING: 'kasl.account.history.reason.pending',
  ACCOUNT_EXPIRED: 'kasl.account.history.reason.expired',
  LOCKED: 'kasl.account.history.reason.locked',
  PASSKEY_SUSPENDED: 'kasl.account.history.reason.suspended',
  USER_HANDLE: 'kasl.account.history.reason.otherAccount',
  CHALLENGE: 'kasl.account.history.reason.challenge',
  ORIGIN: 'kasl.account.history.reason.origin',
  RP_ID: 'kasl.account.history.reason.origin',
  USER_VERIFICATION: 'kasl.account.history.reason.userVerification',
  SIGNATURE: 'kasl.account.history.reason.signature',
  SIGN_COUNT: 'kasl.account.history.reason.signCount',
  OTHER: 'kasl.account.history.reason.other',
};

/**
 * 내 로그인 기록. 모든 계정은 자기 로그인 기록을 볼 수 있다.
 * 조회에 재인증이 필요하므로 화면을 열 때 저절로 부르지 않고 [로그인 기록 보기]를 눌렀을 때 불러온다.
 */
export function LoginHistorySection() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const { authApi } = useAuth();
  const [open, setOpen] = useState(false);
  // [로그인 기록 보기]는 누르면 사라진다
  const [headingRef, focusHeading] = useRemovedRowFocus<HTMLHeadingElement>();
  const paging = usePagingState();
  const history = useQuery({
    queryKey: apiKey(`${LOGIN_HISTORY_URL}?page=${paging.page}&size=${paging.size}`),
    queryFn: ({ signal }) => authApi.loginHistory(paging.page, paging.size, signal),
    enabled: open,
    retry: false,
    // 창으로 돌아왔다고 다시 부르지 않는다(재인증 창이 저절로 뜨게 된다)
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
    placeholderData: (previous) => previous,
  });

  const reason = (record: LoginRecord): string => {
    const code = record.reason ?? null;
    if (record.success || code === null) return '';
    // 화면이 모르는 새 사유가 와도 빈칸으로 두지 않는다
    const key = (FAILURE_REASON as Partial<Record<string, KaslAdminMessageKey>>)[code];
    return t((key ?? 'kasl.account.history.reason.other') as 'kasl.account.history.reason.other');
  };

  return (
    <Section title={t('kasl.account.history.title')} headingRef={headingRef}>
      <p>{t('kasl.account.history.body')}</p>
      {!open && (
        <div>
          <Button
            onClick={() => {
              setOpen(true);
              focusHeading();
            }}
          >
            {t('kasl.account.history.action')}
          </Button>
        </div>
      )}
      {open && history.isPending && <LoadingState />}
      {open && history.isError && (
        <ErrorState
          description={
            isReauthRequired(history.error)
              ? t('kasl.account.history.reauth')
              : describeAuthError(history.error, t)
          }
          onRetry={() => {
            void history.refetch();
          }}
        />
      )}
      {open && history.data !== undefined && (
        <DataTable
          busy={history.isPlaceholderData}
          caption={t('kasl.account.history.caption')}
          summary={t('kasl.account.history.summary', { total: history.data.totalItems })}
          columns={[
            {
              id: 'at',
              nowrap: true,
              header: t('kasl.account.history.at'),
              rowHeader: true,
              cell: (record) => formatDateTime(record.at, locale),
            },
            {
              id: 'result',
              nowrap: true,
              align: 'center',
              header: t('kasl.account.history.result'),
              cell: (record) => (
                <StatusBadge tone={record.success ? 'success' : 'danger'}>
                  {t(
                    record.success
                      ? 'kasl.account.history.success'
                      : 'kasl.account.history.failure',
                  )}
                </StatusBadge>
              ),
            },
            {
              id: 'ip',
              nowrap: true,
              header: t('kasl.account.history.ip'),
              cell: (record) => record.ip ?? t('kasl.account.history.none'),
            },
            { id: 'reason', header: t('kasl.account.history.reason'), cell: reason },
          ]}
          rows={history.data.items}
          getRowId={(record) => String(history.data.items.indexOf(record))}
          getRowName={(record) => formatDateTime(record.at, locale)}
          empty={t('kasl.account.history.empty')}
          pagination={paginationOf(paging, history.data)}
        />
      )}
    </Section>
  );
}
