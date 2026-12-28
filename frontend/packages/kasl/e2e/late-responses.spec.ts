import { type Locator, type Page, expect, test } from '@playwright/test';
import type { FakeWorldPatch } from '../styleguide/fake-api.ts';
import { LOCALHOST, loggedInWorld } from './auth-helpers.ts';

/**
 * 늦게 온 응답이 이미 보이는 칸을 밀지 않는다. 화면의 구역들은 따로 불러온다. 먼저 그린 뒤에 늦은 응답이 위의 구역을
 * 늘리면 누르려던 라디오·버튼이 포인터 밑에서 밀려 클릭이 빠진다. 그래서 첫 조회가 모두 올 때까지 본문을 감추고 한 번에 보인다.
 *
 * 화면마다 위쪽 구역을 늘리는 조회 하나를 붙잡아 두고: 붙잡은 동안에는 누를 칸이 보이지 않고, 풀면 늦은 구역과 함께 보이며,
 * 보인 뒤에는 그 칸의 위치가 바뀌지 않는지 본다.
 */
test.use({ baseURL: LOCALHOST });

/**
 * 화면은 응답이 4초 안에 오지 않으면 온 것까지로 보인다. 부하가 높을 때 붙잡은 동안의 확인이 그 기한에 걸려 거짓으로 실패하지 않게
 * 견본 앱의 기한을 테스트 제한 시간보다 길게 둔다(`styleguide/main.tsx`만 읽는 값). 시계를 멈추지 않는다(`page.clock`은
 * 조회 라이브러리의 알림 예약까지 멈춘다)
 */
test.beforeEach(async ({ page }) => {
  await page.addInitScript(() => {
    localStorage.setItem('kasl-e2e-first-loads-deadline-ms', '600000');
  });
});

const main = (page: Page) => page.getByRole('main');

/** 그 주소의 요청을 풀 때까지 붙잡는다. 요청이 들어온 것을 기다리는 약속과 푸는 함수를 돌려준다 */
async function hold(
  page: Page,
  pattern: RegExp,
): Promise<{ asked: Promise<void>; release: () => void }> {
  let release = () => {};
  const held = new Promise<void>((resolve) => {
    release = resolve;
  });
  let asked = () => {};
  const seen = new Promise<void>((resolve) => {
    asked = resolve;
  });
  await page.route(pattern, async (route) => {
    asked();
    await held;
    await route.continue();
  });
  return { asked: seen, release };
}

/** 두 번 그린 뒤의 문서 기준 위쪽 위치 */
const top = (locator: Locator) =>
  locator.evaluate(
    (element) =>
      new Promise<number>((resolve) => {
        requestAnimationFrame(() => {
          requestAnimationFrame(() => {
            resolve(element.getBoundingClientRect().top + window.scrollY);
          });
        });
      }),
  );

interface Case {
  name: string;
  path: string;
  patch?: FakeWorldPatch;
  /** 붙잡을 조회. 오면 누를 칸 위의 구역이 늘어난다 */
  late: RegExp;
  /** 누를 칸 */
  target: (page: Page) => Locator;
  /** 늦은 조회로 생기는 위쪽 구역 */
  added: (page: Page) => Locator;
}

const decisionRadio = (page: Page) =>
  page
    .getByRole('group', { name: /계정의 결정$/ })
    .first()
    .getByRole('radio')
    .first();

const cases: Case[] = [
  {
    name: '신고 상세: 법적 안내가 늦어도 조치 버튼이 밀리지 않는다',
    path: '/reports/2',
    patch: { legal: 'child-protection', memberCseReport: true },
    late: /\/api\/admin\/legal-profile\/notices$/,
    target: (page) => main(page).getByRole('button', { name: '조치 입력' }),
    added: (page) => page.locator('[data-kasl-legal-child-protection]'),
  },
  {
    name: '신고 목록: 보관 햇수가 늦어도 거르기 폼이 밀리지 않는다',
    path: '/reports',
    late: /\/api\/admin\/reports\/retention$/,
    target: (page) => main(page).getByRole('button', { name: '적용' }),
    added: (page) => main(page).getByText(/년이 지나면 자동으로 파기됩니다/),
  },
  {
    name: '기관 요청 목록: 보관 기간이 늦어도 거르기 폼이 밀리지 않는다',
    path: '/legal-requests',
    late: /\/api\/admin\/legal-requests\/retention$/,
    target: (page) => main(page).getByRole('button', { name: '적용' }),
    added: (page) => main(page).getByText(/처리 경과는 3년이 지나면 자동으로 파기됩니다/),
  },
  {
    name: '정기 점검: 보관 기간이 늦어도 점검 목록이 밀리지 않는다',
    path: '/reviews',
    late: /\/api\/admin\/reviews\/retention$/,
    target: (page) => main(page).getByRole('link', { name: '접속기록 점검' }),
    added: (page) => main(page).getByText(/보관한 뒤 자동으로 삭제합니다/),
  },
  {
    name: '정기 권한 점검: 역할이 늦어도 결정 라디오가 밀리지 않는다',
    path: '/reviews/accounts',
    patch: { reauthenticated: true },
    late: /\/api\/admin\/roles$/,
    target: decisionRadio,
    added: (page) => main(page).getByRole('heading', { name: '역할별 권한' }),
  },
  {
    name: '정기 권한 점검: 점검 날짜가 늦어도 결정 라디오가 밀리지 않는다',
    path: '/reviews/accounts',
    patch: { reauthenticated: true },
    late: /\/api\/admin\/reviews\/accounts\/schedule$/,
    target: decisionRadio,
    added: (page) => main(page).getByRole('button', { name: '점검 날짜 변경' }),
  },
  {
    name: '제공 기록 상세: 회차 목록이 늦어도 적은 내용이 밀리지 않는다',
    path: '/privacy-provisions/4',
    patch: { reauthenticated: true },
    late: /\/api\/admin\/privacy-provisions\/4\/series$/,
    target: (page) => main(page).getByRole('link', { name: '수정', exact: true }),
    added: (page) => main(page).getByRole('list', { name: '이 제공의 회차' }),
  },
  {
    name: '제공 대장: 목록이 늦어도 위의 버튼이 밀리지 않는다',
    path: '/privacy-provisions',
    patch: { reauthenticated: true },
    late: /\/api\/admin\/privacy-provisions\?/,
    target: (page) => main(page).getByRole('button', { name: '대장 다운로드' }),
    added: (page) => main(page).getByRole('table', { name: /제공 대장/ }),
  },
  {
    name: '정보주체 요구 상세: 제공 현황이 늦어도 결정 라디오가 밀리지 않는다',
    path: '/privacy-requests/1',
    late: /\/api\/admin\/privacy-requests\/1\/provisions$/,
    target: (page) => main(page).getByRole('radio', { name: '거절함' }),
    added: (page) => page.locator('[data-kasl-privacy-request-provisions]'),
  },
  {
    name: '요구 접수: 정보주체 기록의 종류가 늦어도 [접수]가 밀리지 않는다',
    path: '/privacy-requests/new',
    late: /\/api\/admin\/data-subjects\/kinds\?/,
    target: (page) => main(page).getByRole('button', { name: '접수' }),
    added: (page) => main(page).getByRole('button', { name: '정보주체 찾기', disabled: false }),
  },
];

for (const { name, path, patch, late, target, added } of cases) {
  test(name, async ({ page }) => {
    await page.setViewportSize({ width: 1280, height: 720 });
    const held = await hold(page, late);
    await loggedInWorld(page, patch);
    await page.goto(path);
    await held.asked;
    // 붙잡은 동안은 불러오는 중만 보이고 누를 칸은 보이지 않는다
    await expect(main(page).getByRole('status').filter({ hasText: '불러오는 중' })).toBeVisible();
    expect(await target(page).isVisible()).toBe(false);

    held.release();
    await expect(target(page)).toBeVisible();
    // 누를 칸이 보일 때 늦은 구역은 이미 그려져 있다
    expect(await added(page).isVisible()).toBe(true);
    const before = await top(target(page));
    await page.waitForLoadState('networkidle');
    expect(await top(target(page))).toBe(before);
  });
}

test('대시보드: 아래의 링크로 갔다가 뒤로 오면 구역이 보인 뒤 스크롤 위치를 되찾는다', async ({
  page,
}) => {
  // 첫 화면보다 길게: 아래의 링크까지 내려야 한다
  await page.setViewportSize({ width: 1280, height: 480 });
  await loggedInWorld(page, { memberAlerts: true });
  await page.goto('/');
  const manage = main(page).getByRole('link', { name: '내 계정에서 관리' });
  await manage.scrollIntoViewIfNeeded();
  await expect.poll(() => page.evaluate(() => window.scrollY)).toBeGreaterThan(100);
  const saved = await page.evaluate(() => window.scrollY);

  await manage.click();
  await expect(page.getByRole('heading', { level: 1, name: '내 계정', exact: true })).toBeFocused();
  await page.goBack();
  // 머리말은 구역보다 먼저 보이고 그때 복원한 위치는 감춘 짧은 문서에서 잘린다. 구역이 보이면 그 위치로 다시 옮긴다
  // 견본 앱의 대시보드는 스타일 가이드 머리말 아래에 `DashboardOverview`를 둔다(사이트 대시보드와 같은 모양)
  await expect(
    page.getByRole('heading', { level: 1, name: '스타일 가이드', exact: true }),
  ).toBeFocused();
  await expect(manage).toBeVisible();
  await expect.poll(() => page.evaluate(() => window.scrollY)).toBe(saved);
});
