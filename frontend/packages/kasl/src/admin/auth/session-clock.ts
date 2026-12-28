import type { AdminSession } from '../../api/types.ts';

/**
 * 세션의 시각 값을 이 기기의 시계(ms)로 옮긴 것.
 * 서버 시각(`now`)과 응답을 받은 순간의 차이만큼 밀어서, 기기 시계가 틀려 있어도 남은 시간이 맞게 한다.
 */
export interface SessionClock {
  /** 서버가 아는 마지막 활동 시각 */
  lastActivityAt: number;
  /** 입력이 없으면 끝나는 시각 */
  idleExpiresAt: number;
  /** 최대 유지 시간이 끝나는 시각 */
  maxExpiresAt: number;
  /** 비활동 만료 시간(ms) */
  idleTimeout: number;
  /** 재인증이 유효한 마지막 시각. 없으면 null */
  reauthValidUntil: number | null;
}

/** 최대 유지 시간이 끝나기 몇 ms 전에 알릴지: 10분 */
export const MAX_LIFETIME_WARNING_BEFORE = 10 * 60_000;

/**
 * 서버의 세션 값을 기기 시계로 옮긴다.
 *
 * @param receivedAt 응답을 받은 기기 시각(ms)
 */
export function toSessionClock(
  session: AdminSession,
  receivedAt: number = Date.now(),
): SessionClock {
  const offset = receivedAt - Date.parse(session.now);
  const shift = (instant: string) => Date.parse(instant) + offset;
  const until = session.reauthValidUntil ?? null;
  return {
    lastActivityAt: shift(session.lastActivityAt),
    idleExpiresAt: shift(session.idleExpiresAt),
    maxExpiresAt: shift(session.maxExpiresAt),
    idleTimeout: session.idleTimeoutSeconds * 1000,
    reauthValidUntil: until === null ? null : shift(until),
  };
}
