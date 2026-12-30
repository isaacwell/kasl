import { type Locator, type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  expectNoViolations,
  failedStatus,
  failureDialog,
  h1,
  openLoggedIn,
  openAdd,
} from './auth-helpers.ts';
import { chooseOption } from './select-helpers.ts';

/**
 * 처리하지 못한 이유가 보이는 자리: 누른 버튼 아래 상태 줄, 오류 대화상자, 열려 있는 대화상자 안.
 * 창이 그대로인지(줄이 창 밖일 때만 보일 만큼 움직이는지)와 초점은 실제 브라우저에서만 확인된다. 실패는 page.route로 만든다.
 */
test.use({ baseURL: LOCALHOST });

const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const scrollY = (page: Page) => page.evaluate(() => window.scrollY);

/** 그 주소의 요청을 이 이유로 거부한다 */
async function refuse(page: Page, method: string, url: RegExp, status: number, detail: string) {
  await page.route(url, async (route) => {
    if (route.request().method() !== method) {
      await route.fallback();
      return;
    }
    await route.fulfill({
      status,
      contentType: 'application/problem+json',
      json: { status, code: status === 409 ? 'conflict' : 'internal', detail },
    });
  });
}

/** 바로 읽는 영역에 들어간 글을 모은다. 두 번 읽히면 두 번 남는다 */
async function recordAlerts(page: Page): Promise<() => Promise<string[]>> {
  await page.evaluate(() => {
    const store = window as unknown as { __kaslRead: string[] };
    store.__kaslRead = [];
    const region = document.querySelector('[data-kasl-live] [role="alert"]');
    if (region === null) throw new Error('알림 영역이 없습니다');
    new MutationObserver((records) => {
      for (const record of records) {
        for (const node of record.addedNodes) {
          if (node.textContent !== '') store.__kaslRead.push(node.textContent ?? '');
        }
      }
    }).observe(region, { childList: true });
  });
  return () => page.evaluate(() => (window as unknown as { __kaslRead: string[] }).__kaslRead);
}

/** 개인정보 보호책임자를 입력하고 저장 버튼을 돌려준다(사이트 설정의 긴 폼, 버튼 아래에 상태 줄이 있다) */
async function openPrivacyForm(page: Page): Promise<Locator> {
  await openLoggedIn(page, '/site-settings?tab=privacy');
  await expect(h1(page, '사이트 설정')).toBeVisible();
  const officer = page.getByRole('group', { name: /개인정보 보호책임자/ }).first();
  await officer.getByRole('textbox', { name: '성명' }).fill('김하늘');
  await officer.getByRole('textbox', { name: '전화번호' }).fill('02-0000-0000');
  return page.getByRole('button', { name: '처리방침에 기재하는 정보 저장' });
}

/** 상태 줄이 창 맨 아래에 꼭 맞게 보이는지(그보다 더 움직이지 않았는지) 본다 */
async function expectAtWindowBottom(line: Locator) {
  // 스크롤 위치는 정수 px로 맞춰지므로 줄의 끝이 소수 px만큼 창 밖일 수 있다. 1px까지는 다 보이는 것으로 본다
  const gap = () =>
    line.evaluate((element) =>
      Math.abs(window.innerHeight - element.getBoundingClientRect().bottom),
    );
  await expect.poll(gap).toBeLessThanOrEqual(1);
}

/** 버튼을 창 아래쪽에 두고 키보드로 누른다(마우스로 누르며 스크롤되지 않게). 누르기 전의 스크롤 위치를 돌려준다 */
async function pressAtBottom(page: Page, button: Locator): Promise<number> {
  await button.evaluate((element) => {
    element.scrollIntoView({ block: 'end' });
    (element as HTMLElement).focus({ preventScroll: true });
  });
  await expect(button).toBeFocused();
  const before = await scrollY(page);
  expect(before).toBeGreaterThan(0);
  await page.keyboard.press('Enter');
  return before;
}

for (const width of [1280, 320]) {
  test.describe(`너비 ${width}px`, () => {
    test.use({ viewport: { width, height: 700 } });

    test('상태 줄이 창 안에 있으면 버튼 아래에 이유가 보이고, 창은 그대로이며 초점은 버튼에 남고 한 번만 읽힌다', async ({
      page,
    }) => {
      const save = await openPrivacyForm(page);
      await refuse(
        page,
        'PUT',
        /\/api\/admin\/policy-contacts$/,
        409,
        '지금은 저장할 수 없습니다.',
      );
      const read = await recordAlerts(page);
      await save.evaluate((element) => {
        element.scrollIntoView({ block: 'center' });
        (element as HTMLElement).focus({ preventScroll: true });
      });
      const before = await scrollY(page);
      expect(before).toBeGreaterThan(0);
      await page.keyboard.press('Enter');

      const line = failedStatus(page, '저장하지 못했습니다: 지금은 저장할 수 없습니다.');
      await expect(line).toBeInViewport({ ratio: 1 });
      await expect(save).toBeFocused();
      expect(await scrollY(page)).toBe(before);
      await expect(notices(page)).toHaveCount(0);
      expect(await read()).toEqual([await line.textContent()]);
      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
      expect(overflow).toBeLessThanOrEqual(0);
      await expectNoViolations(page);
    });

    test('버튼이 창 맨 아래에 걸려 상태 줄이 창 밖이면 줄이 보일 만큼만 창이 내려가고, 초점은 버튼에 남는다', async ({
      page,
    }) => {
      const save = await openPrivacyForm(page);
      await refuse(
        page,
        'PUT',
        /\/api\/admin\/policy-contacts$/,
        409,
        '지금은 저장할 수 없습니다.',
      );
      const read = await recordAlerts(page);
      const before = await pressAtBottom(page, save);

      const line = failedStatus(page, '저장하지 못했습니다: 지금은 저장할 수 없습니다.');
      await expectAtWindowBottom(line);
      expect(await scrollY(page)).toBeGreaterThan(before);
      await expect(save).toBeFocused();
      await expect(save).toBeInViewport({ ratio: 1 });
      expect(await read()).toEqual([await line.textContent()]);

      // 이미 보이는 자리에서 다시 실패하면 움직이지 않는다
      const shown = await scrollY(page);
      await page.keyboard.press('Enter');
      await expect.poll(async () => (await read()).length).toBe(2);
      await expect(line).toBeVisible();
      expect(await scrollY(page)).toBe(shown);
    });

    test('저장했을 때도 상태 줄이 창 밖이면 보일 만큼만 창이 내려간다', async ({ page }) => {
      const save = await openPrivacyForm(page);
      await pressAtBottom(page, save);
      const line = page.locator('[data-kasl-action-status="done"]');
      await expectAtWindowBottom(line);
      await expect(save).toBeInViewport({ ratio: 1 });
    });

    test('확인 대화상자에서 실패하면 겹치지 않고 그 안에 보이고, 취소하면 초점이 돌아온다', async ({
      page,
    }) => {
      const title = '판촉물 제작 (종료한 사업)';
      await openLoggedIn(page, '/trash');
      await expect(h1(page, '휴지통')).toBeVisible();
      await refuse(
        page,
        'POST',
        /\/api\/admin\/trash\/.*restore$/,
        409,
        '같은 주소의 글이 있습니다.',
      );
      const opener = page.getByRole('button', { name: `${title} 관리` });
      await opener.click();
      await page.getByRole('menuitem', { name: '복구', exact: true }).click();
      const dialog = page.getByRole('alertdialog', { name: '복구', exact: true });
      const confirm = dialog.getByRole('button', { name: '복구', exact: true });
      await confirm.click();

      await expect(dialog).toContainText('오류: 같은 주소의 글이 있습니다.');
      await expect(page.getByRole('alertdialog')).toHaveCount(1);
      await expect(confirm).toBeFocused();
      await expect(notices(page)).toHaveCount(0);
      await expectNoViolations(page);

      await dialog.getByRole('button', { name: '취소' }).click();
      await expect(page.getByRole('alertdialog')).toHaveCount(0);
      await expect(opener).toBeFocused();
    });
  });
}

test('상태 줄이 없는 행 동작은 대화상자로 이유를 보이고, 닫으면 창은 그대로이며 초점이 누른 버튼으로 돌아온다', async ({
  page,
}) => {
  await page.setViewportSize({ width: 1280, height: 500 });
  await openLoggedIn(page, '/reviews/access/work-hours');
  const add = await openAdd(page, '판정에서 제외할 계정 추가');
  await chooseOption(add.getByRole('combobox', { name: /^계정/ }), '2');
  await add.getByLabel(/^제외 사유/).fill('야간 상담');
  await add.getByRole('button', { name: '판정에서 제외' }).click();
  await page.getByRole('button', { name: '패스키로 인증' }).click();
  const opener = page
    .getByRole('table', { name: '판정에서 제외한 계정' })
    .getByRole('button', { name: /관리$/ });
  await expect(opener).toBeVisible();
  await refuse(page, 'POST', /\/exemptions\/\d+\/end$/, 409, '이미 다시 판정하고 있는 계정입니다.');
  const read = await recordAlerts(page);

  const before = await pressAtBottom(page, opener);
  await page.getByRole('menuitem', { name: '다시 판정' }).press('Enter');

  const dialog = failureDialog(page);
  await expect(dialog).toHaveAccessibleDescription('이미 다시 판정하고 있는 계정입니다.');
  await expect(dialog.getByRole('button', { name: '닫기' })).toBeFocused();
  await expect(notices(page)).toHaveCount(0);
  // 열리며 제목과 설명으로 읽힌다. 알림 영역으로 또 읽지 않는다
  expect(await read()).toEqual([]);
  await expectNoViolations(page);

  await page.keyboard.press('Escape');
  await expect(dialog).toHaveCount(0);
  await expect(opener).toBeFocused();
  expect(await scrollY(page)).toBe(before);
});
