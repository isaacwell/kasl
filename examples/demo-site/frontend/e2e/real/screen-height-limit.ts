import type { Page } from '@playwright/test';

/*
 * 화면 높이 한도의 값. `screen-length.spec.ts`가 재고, 사이트 공개 준비가 있는 대시보드는 `launch-checklist.spec.ts`가
 * 본다(첫날 값은 setup이 재서 넘긴다). 여러 스펙이 같은 값을 쓰게 여기에 둔다.
 */

/**
 * 화면별 한도(px). 잰 값에 여유를 둔 값이다. 넘으면 한도를 올리기 전에 접거나 줄일 것을 먼저 찾는다.
 *
 * - 처리방침과 내부 관리계획의 목록은 화면이 따로지만 같은 한도를 본다. 처리방침 목록은 다른 테스트가 사이트 설정(제공받는 자 등)을 바꿔 두면 달라진 설정을 알리는 "갱신이 필요합니다" 안내가
 *   함께 보인다. 안내와 따라가기 막대가 모두 있는 가장 긴 상태가 한도 안이어야 한다.
 * - 단계로 나뉜 화면(처리방침 도우미)은 가장 긴 단계를 잰다. 내부 관리계획 도우미는 한 화면이고, 답에 따라 미리보기가 가장
 *   길어지는 상태도 따로 잰다. 열 단계를 넘기던 것을 한 화면으로 모은 것이라 한 단계짜리 한도보다 길다.
 * - 시행 화면은 도우미가 만든 그대로라 따로 묻는 것이 없는 내부 관리계획(본문이 가장 길고 승인 기록이 있다)을 잰다
 *   (`internal-plan-helper.spec.ts`).
 * - 이행 점검은 내부 관리계획을 시행한 뒤에만 물으므로 둘째 구성의 `alt/policy-wizard-enforce.spec.ts`가 잰다.
 *   앞선 테스트와 엔진이 만든 관리자 계정이 쌓여 있어도 같은 높이다: 계정 표는 높이를 정한 스크롤 칸에 있다.
 * - 사이트 공개 준비의 준비 목록에서 들어가면 따라가기 막대(66px)가 `<main>` 위에 붙는다. 대시보드가 아닌 화면은 막대를 더해도
 *   한도 안이어야 한다(`screen-length.spec.ts`).
 * - 대시보드는 공개 준비 단계가 하나도 끝나지 않은 첫날이 가장 길다. 그날은 setup(`first-admin.setup.ts`, 늘 Chromium)만 볼 수
 *   있어 setup이 재서 파일로 넘긴다. 엔진의 차이와 "할 일" 알림 한두 건이 더 붙는 것을 생각해 여유를 200px보다 줄이지 않는다.
 */
export const HEIGHT_LIMIT = {
  policyList: 1_900,
  internalPlanHelper: 6_000,
  privacyHelper: 3_000,
  policyEnforce: 2_600,
  planReview: 7_200,
  dashboard: 4_000,
} as const;

/** 스크롤해야 보이는 부분까지 더한 문서의 높이(px) */
export async function documentHeight(page: Page): Promise<number> {
  return page.evaluate(() => document.documentElement.scrollHeight);
}
