import type { Page } from '@playwright/test';
import {
  ADMIN,
  actionStatus,
  expect,
  h1,
  loginAsAdmin,
  main,
  menuLink,
  notices,
  reauthenticate,
  test,
  unique,
} from './helpers.ts';
import { chooseOption } from '../select-helpers.ts';

/*
 * 날짜로 정하는 운영 화면: 시스템 점검 예정 안내(방문자의 첫 HTML까지)와 근무 시간 외 판정의 휴일.
 * 날짜는 모두 한국 시간이다.
 */

const DAY = 86_400_000;
/** 한국 시간으로 며칠 뒤의 날짜(YYYY-MM-DD) */
const koreanDate = (days: number): string =>
  new Date(Date.now() + 9 * 3_600_000 + days * DAY).toISOString().slice(0, 10);

/** 한국 시간의 자정이 가까우면 지난 뒤에 시작한다: "오늘 안에만" 되는 일이 테스트 도중에 막히지 않게 */
async function clearOfMidnight(): Promise<void> {
  await expect
    .poll(() => DAY - ((Date.now() + 9 * 3_600_000) % DAY), { timeout: 70_000 })
    .toBeGreaterThan(60_000);
}

test('시스템 점검 예정 안내: 언어마다 적은 내용이 방문자의 첫 HTML에 나오고, 삭제하면 바로 사라진다', async ({
  page,
  browser,
  signedIn,
}) => {
  const ko = unique('서버 이전 작업');
  const en = unique('Moving to a new server');
  const context = await browser.newContext({ locale: 'ko-KR' });
  const visitor = await context.newPage();
  const html = async (path: string) => (await visitor.request.get(path)).text();
  expect(await html('/about')).not.toContain(ko);

  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '시스템 점검 예정 안내')).click();
  await expect(h1(page, '시스템 점검 예정 안내')).toBeVisible();
  await page.getByLabel('시작 날짜').fill(koreanDate(1));
  await page.getByLabel('시작 시각').fill('02:00');
  await page.getByLabel('끝 예정 날짜').fill(koreanDate(1));
  await page.getByLabel('끝 예정 시각').fill('04:30');
  await page.getByRole('textbox', { name: '내용(한국어)' }).fill(ko);
  await page.getByRole('textbox', { name: '내용(영어)' }).fill(en);
  await main(page).getByRole('button', { name: '저장', exact: true }).click();
  await expect(actionStatus(page, '시스템 점검 일정을 저장했습니다.')).toBeVisible();
  await expect(main(page).getByText('안내 중', { exact: true })).toBeVisible();

  // 방문자: 스크립트가 돌기 전의 HTML에 그 언어의 내용만 있다
  for (const path of ['/about', '/example-posts', '/no-such-page']) {
    const text = await html(path);
    expect(text, path).toContain(ko);
    expect(text, path).not.toContain(en);
  }
  const english = await html('/en/about');
  expect(english).toContain(en);
  expect(english).not.toContain(ko);
  await visitor.goto('/about');
  const banner = visitor.getByRole('region', { name: '시스템 점검 안내' });
  await expect(banner).toContainText('시스템 점검 예정:');
  await expect(banner).toContainText(`점검 내용: ${ko}`);
  await expect(banner).toContainText('2:00');
  await expect(banner).toContainText('4:30');
  await visitor.goto('/en/about');
  await expect(visitor.getByRole('region', { name: 'System maintenance notice' })).toContainText(
    `Details: ${en}`,
  );

  // 한 언어의 내용을 비우면 그 언어에는 일시만 보인다(다른 언어의 글을 대신 보이지 않는다)
  await page.getByRole('textbox', { name: '내용(영어)' }).fill('');
  await main(page).getByRole('button', { name: '저장', exact: true }).click();
  await expect(actionStatus(page, '시스템 점검 일정을 저장했습니다.')).toBeVisible();
  await visitor.reload();
  const englishBanner = visitor.getByRole('region', { name: 'System maintenance notice' });
  await expect(englishBanner).toContainText('Scheduled system maintenance:');
  await expect(englishBanner).not.toContainText('Details:');

  await main(page).getByRole('button', { name: '일정 삭제' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: '일정 삭제' }).click();
  await expect(notices(page)).toContainText('시스템 점검 일정을 삭제했습니다.');
  expect(await html('/about')).not.toContain(ko);
  await visitor.goto('/about');
  await expect(h1(visitor, '사이트 소개')).toBeVisible();
  await expect(banner).toHaveCount(0);
  await context.close();
});

/** 감사 로그에서 그 작업의 가장 최근 기록을 [자세히]로 열어 무엇이 바뀌었는지 본다 */
async function expectAudited(page: Page, action: string, details: string[]): Promise<void> {
  await page.goto(`${ADMIN}/audit-logs?action=${action}`);
  await expect(h1(page, '감사 로그')).toBeVisible();
  await page
    .getByRole('table', { name: /감사 로그 기록/ })
    .getByRole('button', { name: /#\d+ 관리$/ })
    .first()
    .click();
  await page.getByRole('menuitem', { name: '자세히' }).click();
  const dialog = page.getByRole('dialog', { name: '기록 자세히 보기' });
  for (const detail of details) await expect(dialog).toContainText(detail);
}

test('휴일: 지난 날을 잘못 더했으면 그날 지울 수 있고, 더하고 지운 일이 감사 로그에 남는다', async ({
  page,
  signedIn,
}) => {
  test.setTimeout(150_000);
  await clearOfMidnight();
  const name = unique('잘못 더한 휴일');
  await loginAsAdmin(page, signedIn);
  await page.goto(`${ADMIN}/reviews/access/holidays`);
  await expect(h1(page, '근무 시간 외 판정의 휴일')).toBeVisible();
  const holidays = async () =>
    (
      (await (await page.request.get('/api/admin/reviews/holidays')).json()) as {
        holidays: { date: string; name: string }[];
      }
    ).holidays;

  // 어제부터 거슬러 올라가 이미 휴일인 날은 건너뛴다
  const taken = (await holidays()).map((holiday) => holiday.date);
  let back = 1;
  while (taken.includes(koreanDate(-back))) back += 1;
  const past = koreanDate(-back);

  await main(page).getByRole('button', { name: '휴일 추가' }).click();
  const add = page.getByRole('dialog', { name: '휴일 추가' });
  await add.getByLabel('날짜').fill(past);
  await expect(add).toContainText('오늘 안에만 삭제할 수 있습니다.');
  await chooseOption(add.getByRole('combobox', { name: /^종류/ }), 'ORGANIZATION');
  await add.getByRole('textbox', { name: /^이름/ }).fill(name);
  await add.getByRole('button', { name: '휴일 추가' }).click();
  await reauthenticate(page);
  await expect(actionStatus(page, '휴일로 추가했습니다.')).toBeVisible();
  // 다시 열어도 목록에 있다. 지난해의 날이면 그 연도의 목록이다
  const table = page.getByRole('table', { name: `${past.slice(0, 4)}년 휴일` });
  await expect(table.getByRole('row').filter({ hasText: name })).toContainText('자체 휴무일');
  expect(await holidays()).toContainEqual(expect.objectContaining({ date: past, name }));
  // 법이 정한 휴일은 지울 수 없다
  await expect(
    table.getByRole('row').filter({ hasText: '법정 공휴일' }).getByRole('button'),
  ).toHaveCount(0);

  await table.getByRole('button', { name: new RegExp(`${name} 관리`) }).click();
  await page.getByRole('menuitem', { name: '삭제' }).click();
  await page
    .getByRole('alertdialog', { name: '휴일 삭제' })
    .getByRole('button', { name: '휴일 삭제' })
    .click();
  await expect(actionStatus(page, '휴일에서 삭제했습니다.')).toBeVisible();
  await expect(table.getByRole('row').filter({ hasText: name })).toHaveCount(0);
  expect((await holidays()).map((holiday) => holiday.name)).not.toContain(name);

  await expectAudited(page, 'review.holiday.add', [past, name]);
  await expectAudited(page, 'review.holiday.remove', [past, name]);
});
