import { useEffect, useState } from 'react';

/*
 * 끝나는 시각이 있는 단계의 시계 (KWCAG 6.2.1 응답시간 조절).
 * 회원·비회원 댓글의 인증 코드 입력(`CodeStep`)과 관리자 복구의 제한 세션(`RecoveryPage`)이 함께 쓴다.
 * 세션 만료 경고와 같은 단계로 나눈다: 끝나기 2분 전 예고(알림 영역), 1분 전 경고 대화상자, 끝.
 */

/** 끝나기 몇 ms 전에 알림 영역으로 예고할지 (세션 경고와 같다) */
export const DEADLINE_NOTICE_BEFORE_MS = 2 * 60_000;

/** 끝나기 몇 ms 전에 경고 대화상자를 띄울지 (세션 경고와 같다. 심사 기준은 20초 이상) */
export const DEADLINE_WARNING_BEFORE_MS = 60_000;

/** 끝나는 시각과 비교한 지금의 단계 */
export type DeadlineStage = 'active' | 'notice' | 'warning' | 'expired';

/** 지금 시각으로 단계를 고른다 */
export function deadlineStage(now: number, expiresAt: number): DeadlineStage {
  if (now >= expiresAt) return 'expired';
  if (expiresAt - now <= DEADLINE_WARNING_BEFORE_MS) return 'warning';
  if (expiresAt - now <= DEADLINE_NOTICE_BEFORE_MS) return 'notice';
  return 'active';
}

/**
 * 지금 시각(ms). 30초마다, 그리고 예고·경고·끝의 시각에 고친다.
 * 기기가 잠들었다 깨면 타이머가 밀려 있으므로 화면이 다시 보일 때도 고친다. 끝나는 시각을 바꾼 쪽은 `refresh`로 바로 고친다.
 */
export function useDeadlineNow(expiresAt: number): [now: number, refresh: () => void] {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const tick = () => {
      setNow(Date.now());
    };
    const timer = window.setInterval(tick, 30_000);
    const start = Date.now();
    // 그린 때와 이 효과 사이에 경계가 지났으면(기기가 바쁘거나 잠들었다 깸) 아래의 경계 타이머로는 잡히지 않는다.
    // 곧바로 다시 보고, 그린 시각의 단계와 지금 단계가 다를 때만 고친다(같으면 다시 그리지 않는다)
    const catchUp =
      deadlineStage(start, expiresAt) === 'active'
        ? undefined
        : window.setTimeout(() => {
            const at = Date.now();
            setNow((rendered) =>
              deadlineStage(rendered, expiresAt) === deadlineStage(at, expiresAt) ? rendered : at,
            );
          }, 0);
    const boundaries = [
      expiresAt - DEADLINE_NOTICE_BEFORE_MS,
      expiresAt - DEADLINE_WARNING_BEFORE_MS,
      expiresAt,
    ]
      .filter((at) => at > start)
      .map((at) =>
        window.setTimeout(() => {
          // 타이머가 조금 일찍 불려도 그 시각을 지난 것으로 본다
          setNow(Math.max(Date.now(), at));
        }, at - start),
      );
    const onVisible = () => {
      if (document.visibilityState === 'visible') tick();
    };
    document.addEventListener('visibilitychange', onVisible);
    return () => {
      window.clearInterval(timer);
      window.clearTimeout(catchUp);
      for (const boundary of boundaries) window.clearTimeout(boundary);
      document.removeEventListener('visibilitychange', onVisible);
    };
  }, [expiresAt]);
  const refresh = () => {
    setNow(Date.now());
  };
  return [now, refresh];
}
