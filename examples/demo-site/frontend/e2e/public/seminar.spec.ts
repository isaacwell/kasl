import { type Page, expect, test } from '@playwright/test';
import {
  type Theme,
  expectNoViolations,
  h1,
  liveRegion,
  main,
  open,
  openForAxe,
} from './helpers.ts';

/*
 * 세미나 참가 신청: 날짜와 수를 받는 공개 폼과, 접수 처리기가 거절했을 때의 화면.
 */

const field = (page: Page, name: string | RegExp) => main(page).getByLabel(name);
const submit = (page: Page) => main(page).getByRole('button', { name: '보내기' });

/** 한국 날짜로 오늘부터 며칠 뒤 */
const dayAfter = (days: number) =>
  new Date(Date.now() + 9 * 3_600_000 + days * 86_400_000).toISOString().slice(0, 10);

async function fill(page: Page, attendOn: string, people: string): Promise<void> {
  await field(page, /^이름/).fill('김민지');
  await field(page, /^이메일/).fill('visitor@example.org');
  await field(page, /^참가할 날짜/).fill(attendOn);
  await field(page, /^참가 인원/).fill(people);
  await field(page, /^만 14세 이상입니다/).check();
  await field(page, /개인정보 수집·이용에 동의합니다/).check();
}

test('사이트 소개에서 들어가고, 날짜와 인원의 안내가 입력란의 설명으로 연결된다', async ({
  page,
}) => {
  await open(page, '/about');
  await main(page).getByRole('link', { name: '세미나 참가 신청' }).click();
  await expect(h1(page, '세미나 참가 신청')).toBeFocused();

  await expect(field(page, '참가할 날짜 (필수)')).toHaveAccessibleDescription(
    '같은 내용의 세미나를 날마다 엽니다. 내일부터 60일 뒤까지 신청할 수 있습니다.',
  );
  await expect(field(page, '참가 인원 (필수)')).toHaveAccessibleDescription(
    '1부터 10까지 입력할 수 있습니다.',
  );
});

test('범위 밖의 인원은 보내지 않고, 받지 않는 날짜는 서버의 이유를 그 입력란 옆에 보인다. 고치면 접수된다', async ({
  page,
}) => {
  await open(page, '/seminar');
  await fill(page, dayAfter(0), '11');
  await submit(page).click();
  const people = field(page, /^참가 인원/);
  await expect(people).toBeFocused();
  await expect(people).toHaveAttribute('aria-invalid', 'true');
  await expect(people).toHaveAccessibleDescription(/1부터 10까지의 수를 입력해 주세요\./);

  await people.fill('3');
  await submit(page).click();
  const date = field(page, /^참가할 날짜/);
  await expect(date).toBeFocused();
  await expect(date).toHaveAccessibleDescription(/내일부터 60일 뒤까지의 날짜를 입력해 주세요\./);
  await expect(field(page, /^이름/)).toHaveValue('김민지');

  await date.fill(dayAfter(3));
  await submit(page).click();
  await expect(main(page)).toContainText('접수');
  await expect(liveRegion(page)).not.toBeEmpty();

  // 관리자의 접수 목록은 날짜와 수를 저장한 모양으로 받는다
  const response = await page.request.get('/api/admin/forms/seminar/submissions?size=10');
  const { items } = (await response.json()) as { items: { listValues: { value: string }[] }[] };
  expect(items[0]?.listValues.map((each) => each.value)).toEqual([dayAfter(3), '3']);
});

test('320px에서 가로 스크롤이 없다', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 640 });
  await open(page, '/seminar');
  await expect(field(page, /^참가할 날짜/)).toBeVisible();
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    ),
  ).toBeLessThanOrEqual(0);
});

for (const theme of ['light', 'dark'] satisfies Theme[]) {
  test(`접근성 검사 (${theme})`, async ({ page }) => {
    await openForAxe(page, '/seminar', theme, {}, 'form input[type="date"]');
    await submit(page).click();
    await expect(field(page, /^이름/)).toBeFocused();
    await expectNoViolations(page);
  });
}
