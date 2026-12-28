import { test } from '@playwright/test';

const DAY = 24 * 60 * 60 * 1000;
/** 한국 시각의 자정과 UTC의 자정(가짜 서버의 일부 날짜). UTC에서 앞선 만큼 */
const OFFSETS = [9 * 60 * 60 * 1000, 0];
/** 테스트 하나의 시간 한도(`playwright.config.ts`의 `timeout`). 이보다 자정이 가까우면 테스트가 도는 사이에 날짜가 바뀔 수 있다 */
const MARGIN = 30_000;

/** 날짜가 곧 바뀌면 바뀐 직후까지 남은 시간(ms), 아니면 0 */
export function untilDateChanged(now: number): number {
  for (const offset of OFFSETS) {
    const left = DAY - ((now + offset) % DAY);
    if (left <= MARGIN) return left + 1000;
  }
  return 0;
}

/**
 * 날짜가 바뀌기 직전이면 바뀐 뒤까지 기다린다. 가짜 서버는 테스트가 시작할 때의 오늘로 데이터를 만들므로, 테스트가 자정에 걸치면
 * "3일 남음" 같은 글이 도중에 달라진다. 기다린 만큼 그 테스트의 시간 한도를 늘린다.
 */
export async function awaitStableDate(): Promise<void> {
  const wait = untilDateChanged(Date.now());
  if (wait === 0) return;
  test.setTimeout(test.info().timeout + wait);
  await new Promise((resolve) => {
    setTimeout(resolve, wait);
  });
}
