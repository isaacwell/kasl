import { useKaslAdminT } from '../messages/index.ts';
import type { AdminAccount, LinkMailStatus } from '../../api/types.ts';
import { isoDate } from '../../i18n/format.ts';
import { ClockIcon, LockIcon } from '../icons.tsx';
import { StatusBadge, type Tone } from '../StatusBadge.tsx';

/** 화면에 보이는 계정 상태. 잠금과 지난 사용 기한은 서버의 상태 값이 아니라 시각 값에서 나온다 */
export type AccountState = 'pending' | 'active' | 'disabled' | 'locked' | 'expired';

/**
 * 계정의 표시 상태를 정한다. 사용 기한이 지났으면 어느 상태에서나 함께 보인다: 정지를 풀거나 초대를 다시 보내도
 * 로그인할 수 없는 까닭을 알 수 있게 한다. 사용 중인 계정은 잠겼거나 기한이 지났으면 그것을(둘 다면 둘 다) 보인다.
 *
 * @param now 지금 시각(ms). 사용 기간의 마지막 날은 한국 시간으로 그날까지 쓸 수 있다
 */
export function accountStates(account: AdminAccount, now: number): AccountState[] {
  const expiresOn = account.expiresOn ?? null;
  const states: AccountState[] = expiresOn !== null && expiresOn < isoDate(now) ? ['expired'] : [];
  if (account.status === 'DISABLED') return ['disabled', ...states];
  if (account.status === 'PENDING') return ['pending', ...states];
  const lockedUntil = account.lockedUntil ?? null;
  if (lockedUntil !== null && Date.parse(lockedUntil) > now) states.push('locked');
  return states.length === 0 ? ['active'] : states;
}

const STATE = {
  pending: { tone: 'info', label: 'kasl.accounts.state.pending' },
  active: { tone: 'success', label: 'kasl.accounts.state.active' },
  disabled: { tone: 'neutral', label: 'kasl.accounts.state.disabled' },
  locked: { tone: 'warning', label: 'kasl.accounts.state.locked' },
  expired: { tone: 'warning', label: 'kasl.accounts.state.expired' },
} as const satisfies Record<AccountState, { tone: Tone; label: string }>;

/** 계정 상태 표시(글자 + 아이콘). */
export function AccountStateBadges({ account, now }: { account: AdminAccount; now: number }) {
  const t = useKaslAdminT();
  return (
    <span className="inline-flex flex-wrap gap-1">
      {accountStates(account, now).map((state) => (
        <StatusBadge
          key={state}
          tone={STATE[state].tone}
          {...(state === 'locked' ? { icon: LockIcon } : {})}
          {...(state === 'pending' ? { icon: ClockIcon } : {})}
        >
          {t(STATE[state].label)}
        </StatusBadge>
      ))}
    </span>
  );
}

const MAIL = {
  SENDING: { tone: 'info', label: 'kasl.accounts.mail.sending' },
  SENT: { tone: 'success', label: 'kasl.accounts.mail.sent' },
  FAILED: { tone: 'danger', label: 'kasl.accounts.mail.failed' },
} as const satisfies Record<LinkMailStatus, { tone: Tone; label: string }>;

/** 초대·재설정 링크 메일의 발송 결과. 보낸 적이 없으면 아무것도 그리지 않는다. */
export function LinkMailBadge({ status }: { status: LinkMailStatus | null | undefined }) {
  const t = useKaslAdminT();
  if (status === null || status === undefined) return null;
  return <StatusBadge tone={MAIL[status].tone}>{t(MAIL[status].label)}</StatusBadge>;
}
