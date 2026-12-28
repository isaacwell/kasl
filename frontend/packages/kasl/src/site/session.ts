import { useCallback, useEffect, useRef, useState, useSyncExternalStore } from 'react';
import {
  clearCodeFocusMark,
  isCodeFocusTarget,
  isFocusMovedByCode,
} from '../headless/a11y/focus.tsx';

/**
 * 세션의 단계.
 * `active` → (예고 시각) `notice` → (경고 시각) `warning` → (만료 시각) `expired`
 */
export type SessionStage = 'active' | 'notice' | 'warning' | 'expired';

export interface SessionTimeoutOptions {
  /** 비활동 만료 시간(ms). 서버가 강제하는 값과 같아야 한다 (관리자 15분, 회원 60분) */
  idleTimeout: number;
  /** 만료 몇 ms 전에 `aria-live`로 예고할지. 기본 2분 */
  noticeBefore?: number;
  /** 만료 몇 ms 전에 경고창을 띄울지. 기본 1분 (심사 기준 20초 이상, KWCAG 6.2.1) */
  warningBefore?: number;
  /** 활동 신호를 보내는 최소 간격(ms). 기본 1분 */
  signalInterval?: number;
  /** 서버에 활동을 알린다(`/api/admin/auth/keepalive`). 실패하면 던진다. 코어가 주소를 정하지 않고 주입받는다 */
  keepAlive: () => Promise<unknown>;
  /** 만료됐을 때 한 번 불린다 */
  onExpire?: () => void;
  /** false면 아무것도 하지 않는다 (로그인 전 화면) */
  enabled?: boolean;
  /**
   * 서버가 아는 마지막 활동 시각을 이 기기의 시계(ms)로 옮긴 값. 주면(바뀔 때마다) 시계를 이 값에 맞춘다.
   * 서버의 세션 값(`me`, `keepalive` 응답)으로 계산해 넣는다. 없으면 화면을 연 시각부터 잰다.
   */
  syncedActivityAt?: number | undefined;
}

export interface SessionTimeout {
  stage: SessionStage;
  /**
   * 입력이 없으면 끝나는 시각(이 기기의 시계, ms). 서버에 활동을 알릴 때마다 뒤로 밀린다.
   * 로그인 뒤 머리글의 "자동 로그아웃까지 N분"이 쓴다. 꺼져 있으면 null
   */
  expiresAt: number | null;
  /** [계속 작업]: 간격 제한 없이 바로 서버에 알리고 세션을 잇는다. @returns 이어졌으면 true */
  extend: () => Promise<boolean>;
}

/** 탭끼리 활동을 나누는 채널 */
const CHANNEL = 'kasl-session-activity';
const MINUTE = 60_000;

/**
 * 세션 만료 시계와 활동 신호. 관리자와 회원 화면이 함께 쓴다.
 *
 * - 활동: 키보드, 누름, 스크롤, **사용자가 일으킨** 초점 이동과 선택 변경. 화면 낭독기로 읽기만 해도 활동으로 본다.
 *   코드가 옮긴 초점(`focusByCode`)과 초점이 없는 입력란의 선택 변경(화면이 값을 넣을 때)은 세지 않는다.
 *   마우스 이동만으로는 활동이 아니다.
 * - 활동이 있으면 최대 `signalInterval`에 한 번 `keepAlive`를 부른다. 간격 안에 또 활동이 있었으면 간격이 끝날 때 한 번 더 보낸다.
 * - 시계는 **서버에 마지막으로 알린 시각**부터 잰다. 서버가 모르는 활동으로 화면만 시간을 늘리면
 *   경고보다 서버의 만료가 먼저 온다.
 * - 경고 단계에서는 일반 활동으로 연장하지 않는다. [계속 작업](`extend`) 한 번으로만 잇는다.
 * - 다른 탭의 활동은 `BroadcastChannel`로 받아 시계를 함께 되돌린다.
 */
export function useSessionTimeout(options: SessionTimeoutOptions): SessionTimeout {
  const {
    idleTimeout,
    noticeBefore = 2 * MINUTE,
    warningBefore = MINUTE,
    signalInterval = MINUTE,
    enabled = true,
    syncedActivityAt,
  } = options;
  const [stage, setStage] = useState<SessionStage>('active');
  const [expiresAt, setExpiresAt] = useState<number | null>(null);
  // 로그아웃하면 단계를 처음으로 돌린다. 앞 세션의 만료가 남으면 화면을 새로 열지 않고 다시 로그인한 세션도 끝난 것으로 보인다
  if (!enabled && stage !== 'active') setStage('active');

  const callbacks = useRef(options);
  useEffect(() => {
    callbacks.current = options;
  });

  /** 서버가 아는 마지막 활동 시각 */
  const lastSignalAt = useRef(0);
  /** 마지막으로 신호를 보내려 한 시각 */
  const lastSendAt = useRef(0);
  const stageRef = useRef<SessionStage>('active');
  const stageTimer = useRef<ReturnType<typeof setTimeout>>(undefined);
  const trailingTimer = useRef<ReturnType<typeof setTimeout>>(undefined);
  const channel = useRef<BroadcastChannel | null>(null);
  const evaluate = useRef<() => void>(() => undefined);
  const send = useRef<() => Promise<boolean>>(() => Promise.resolve(false));

  useEffect(() => {
    if (!enabled) return undefined;

    const stageAt = (elapsed: number): SessionStage => {
      if (elapsed >= idleTimeout) return 'expired';
      if (elapsed >= idleTimeout - warningBefore) return 'warning';
      if (noticeBefore > warningBefore && elapsed >= idleTimeout - noticeBefore) return 'notice';
      return 'active';
    };

    const schedule = () => {
      clearTimeout(stageTimer.current);
      const elapsed = Date.now() - lastSignalAt.current;
      const boundaries = [idleTimeout - noticeBefore, idleTimeout - warningBefore, idleTimeout];
      const next = boundaries.find((boundary) => boundary > elapsed);
      if (next !== undefined) {
        stageTimer.current = setTimeout(() => {
          evaluate.current();
        }, next - elapsed);
      }
    };

    evaluate.current = () => {
      setExpiresAt(lastSignalAt.current + idleTimeout);
      const next = stageAt(Date.now() - lastSignalAt.current);
      if (next !== stageRef.current) {
        stageRef.current = next;
        setStage(next);
        if (next === 'expired') callbacks.current.onExpire?.();
      }
      schedule();
    };

    send.current = async () => {
      const sentAt = Date.now();
      lastSendAt.current = sentAt;
      clearTimeout(trailingTimer.current);
      trailingTimer.current = undefined;
      try {
        await callbacks.current.keepAlive();
      } catch {
        // 서버가 연장하지 않았다. 시계를 되돌리지 않는다
        return false;
      }
      if (stageRef.current === 'expired') return false;
      lastSignalAt.current = Math.max(lastSignalAt.current, sentAt);
      channel.current?.postMessage({ at: sentAt });
      evaluate.current();
      return true;
    };

    const onActivity = () => {
      // 경고가 뜬 뒤에는 [계속 작업]만 세션을 잇는다
      if (stageRef.current === 'warning' || stageRef.current === 'expired') return;
      const wait = lastSendAt.current + signalInterval - Date.now();
      if (wait <= 0) {
        void send.current();
      } else {
        trailingTimer.current ??= setTimeout(() => {
          void send.current();
        }, wait);
      }
    };
    const onInput = () => {
      clearCodeFocusMark();
      onActivity();
    };
    const onFocusIn = (event: FocusEvent) => {
      if (!isFocusMovedByCode(event)) onActivity();
    };
    const onSelection = (event: Event) => {
      // 입력란 안의 선택 변경은 그 입력란에서 온다. 초점이 없는 입력란의 것은 화면이 값을 넣어서 생긴 것이다(서버의 값으로
      // 칸을 채울 때). 사용자의 선택 변경은 초점이 있는 입력란이나 문서(화면 낭독기로 읽기)에서 온다
      if (event.target instanceof Element && event.target !== document.activeElement) return;
      // 코드가 초점을 옮기면 선택 위치도 따라 바뀐다. 그 요소에 초점이 그대로 있는 동안의 선택 변경은 세지 않는다
      if (!isCodeFocusTarget(document.activeElement)) onActivity();
    };
    const onVisible = () => {
      // 기기가 잠들었다 깨면 타이머가 밀려 있다. 시각으로 다시 판단한다
      if (document.visibilityState === 'visible') evaluate.current();
    };

    // 화면을 연 시점을 마지막 활동으로 본다(서버도 이 화면을 내려 주며 세션을 확인했다)
    const now = Date.now();
    lastSignalAt.current = now;
    lastSendAt.current = now;
    stageRef.current = 'active';
    evaluate.current();

    if (typeof BroadcastChannel === 'function') {
      channel.current = new BroadcastChannel(CHANNEL);
      channel.current.onmessage = (event: MessageEvent<{ at?: unknown }>) => {
        const at = event.data.at;
        if (typeof at !== 'number' || stageRef.current === 'expired') return;
        lastSignalAt.current = Math.max(lastSignalAt.current, at);
        lastSendAt.current = Math.max(lastSendAt.current, at);
        evaluate.current();
      };
    }

    const capture = { capture: true, passive: true } as const;
    document.addEventListener('keydown', onInput, capture);
    document.addEventListener('pointerdown', onInput, capture);
    // 화면 낭독기가 대신 누르는 동작은 pointerdown 없이 click만 온다
    document.addEventListener('click', onInput, capture);
    document.addEventListener('scroll', onActivity, capture);
    document.addEventListener('focusin', onFocusIn, capture);
    document.addEventListener('selectionchange', onSelection);
    document.addEventListener('visibilitychange', onVisible);

    return () => {
      clearTimeout(stageTimer.current);
      clearTimeout(trailingTimer.current);
      trailingTimer.current = undefined;
      channel.current?.close();
      channel.current = null;
      document.removeEventListener('keydown', onInput, capture);
      document.removeEventListener('pointerdown', onInput, capture);
      document.removeEventListener('click', onInput, capture);
      document.removeEventListener('scroll', onActivity, capture);
      document.removeEventListener('focusin', onFocusIn, capture);
      document.removeEventListener('selectionchange', onSelection);
      document.removeEventListener('visibilitychange', onVisible);
    };
  }, [enabled, idleTimeout, noticeBefore, warningBefore, signalInterval]);

  // 서버의 값이 오면 시계를 거기에 맞춘다. 이미 만료를 알린 뒤에는 되살리지 않는다
  useEffect(() => {
    if (!enabled || syncedActivityAt === undefined || stageRef.current === 'expired') return;
    lastSignalAt.current = syncedActivityAt;
    evaluate.current();
  }, [enabled, syncedActivityAt]);

  const extend = useCallback(() => send.current(), []);

  return {
    stage: enabled ? stage : 'active',
    expiresAt: enabled ? expiresAt : null,
    extend,
  };
}

/**
 * 로그인 뒤 머리글에 보이는 "자동 로그아웃까지 N분 [연장]"의 값.
 * 시계는 경고 부품(관리자 `SessionTimeoutWarning`, 회원 `MemberSession`)에 있고, 머리글은 이 저장소로 값을 받는다.
 */
export interface SessionCountdown {
  /** 입력이 없으면 끝나는 시각(이 기기의 시계, ms) */
  expiresAt: number;
  /** 이 값을 넣은 시각(이 기기의 시계, ms). 머리글이 마지막으로 시계를 본 때보다 나중이면 이 시각부터 센다 */
  updatedAt: number;
  /** [연장]: 경고 대화상자의 [계속 작업]과 같다. 더 늘릴 수 없으면(회원의 최대 유지 시간) 없다 */
  extend?: () => void;
}

export interface SessionCountdownStore {
  set: (value: SessionCountdown | null) => void;
  use: () => SessionCountdown | null;
}

/** 경고 부품과 머리글이 함께 보는 작은 저장소를 만든다. 관리자와 회원이 하나씩 둔다 */
export function createSessionCountdownStore(): SessionCountdownStore {
  let current: SessionCountdown | null = null;
  const listeners = new Set<() => void>();
  const subscribe = (listener: () => void) => {
    listeners.add(listener);
    return () => {
      listeners.delete(listener);
    };
  };
  return {
    set: (value) => {
      current = value;
      for (const listener of listeners) listener();
    },
    use: () =>
      useSyncExternalStore(
        subscribe,
        () => current,
        () => null,
      ),
  };
}

/** 남은 분을 보이는 간격. 1분 단위로 보이므로 그보다 잘게 다시 그린다 */
const COUNTDOWN_TICK = 15_000;

/**
 * 끝나는 시각까지 남은 분(올림). 15초마다 다시 센다. 화면 낭독기가 계속 읽지 않게 이 값을 알림 영역에 넣지 않는다
 * (읽어 주는 것은 1분 전 경고 대화상자다).
 */
export function useMinutesLeft(countdown: SessionCountdown | null): number | null {
  const [now, setNow] = useState(() => Date.now());
  const active = countdown !== null;
  useEffect(() => {
    if (!active) return undefined;
    const timer = setInterval(() => {
      setNow(Date.now());
    }, COUNTDOWN_TICK);
    return () => {
      clearInterval(timer);
    };
  }, [active]);
  if (countdown === null) return null;
  const from = Math.max(now, countdown.updatedAt);
  return Math.max(0, Math.ceil((countdown.expiresAt - from) / MINUTE));
}
