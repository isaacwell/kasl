import type { Browser, Page } from '@playwright/test';
import { chooseOption } from '../select-helpers.ts';
import {
  expect,
  h1,
  hydrated,
  loginAsAdmin,
  main,
  menuLink,
  notices,
  test,
  unique,
  actionStatus,
} from './helpers.ts';

/*
 * 방문자의 홈페이지 개인정보 요구 (`/privacy-request`)를 실제 서버로 본다: 제출이 바로 정보주체 요구 기록이 되고
 * (받은 날 오늘, 경로 홈페이지), 관리자는 본인 확인·결정·통지로 종결하거나 요구가 아닌 제출을 "요구가 아님"으로 지운다.
 * 제출은 IP마다 10분에 세 번까지라 이 파일은 두 번만 낸다. 확인되지 않아 닫기는 관리자가 접수한 요구로 본다.
 */

/** 방문자(로그인 없음)가 요구를 낸다. 완료 화면의 접수 번호를 돌려준다 */
async function submitRequest(browser: Browser, detail: string): Promise<string> {
  const context = await browser.newContext({ locale: 'ko-KR' });
  const visitor = await context.newPage();
  await visitor.goto('/privacy-request');
  await hydrated(visitor, 'main form button[type="submit"]');
  const form = visitor.getByRole('main');
  await expect(form.getByText('요구를 받은 날부터 10일 안에 결과를 알려 드립니다.')).toBeVisible();
  await form.getByRole('checkbox', { name: '틀린 개인정보 고치기(정정)' }).check();
  await form.getByRole('radio', { name: '본인' }).check();
  await form.getByRole('textbox', { name: /^요구 내용/ }).fill(detail);
  await form.getByRole('textbox', { name: /^이름/ }).fill('김방문');
  await form.getByRole('textbox', { name: /^결과를 받으실 연락처/ }).fill('visitor@example.org');
  await form.getByRole('button', { name: '요구 보내기' }).click();
  const done = form.locator('[data-kasl-privacy-request-done]');
  await expect(done.getByRole('heading', { name: '요구를 접수했습니다' })).toBeVisible();
  const number = (await done.locator('dd').first().textContent()) ?? '';
  expect(number).toMatch(/^\d+$/);
  await context.close();
  return number;
}

async function openRequest(page: Page, number: string): Promise<void> {
  await (await menuLink(page, '정보주체 요구')).click();
  await expect(h1(page, '정보주체 요구')).toBeVisible();
  const row = main(page)
    .getByRole('row')
    .filter({ hasText: `(${number}번)` });
  await expect(row.getByText('홈페이지 접수, 본인 확인 전')).toBeVisible();
  await row.getByRole('link').first().click();
  await expect(
    page.getByRole('heading', { level: 1, name: new RegExp(`\\(${number}번\\)$`) }),
  ).toBeVisible();
}

test('방문자가 낸 요구가 관리자 목록에 "홈페이지 접수, 본인 확인 전"으로 보이고, 본인 확인·결정·통지로 종결한다', async ({
  page,
  browser,
  signedIn,
}) => {
  const detail = unique('주소를 새 주소로 고쳐 주세요');
  const number = await submitRequest(browser, detail);

  await loginAsAdmin(page, signedIn);
  await openRequest(page, number);
  await expect(main(page).getByText(detail)).toBeVisible();
  await expect(main(page).getByText('홈페이지 접수 (', { exact: false })).toBeVisible();

  await main(page)
    .getByRole('textbox', { name: /본인 확인 방법/ })
    .fill('적힌 메일로 회신받아 대조');
  await main(page).getByRole('radio', { name: '요구대로 처리함' }).check();
  await main(page).getByRole('button', { name: '결정 기록' }).click();
  await expect(actionStatus(page, '결정을 기록했습니다.')).toBeInViewport();
  await expect(main(page).getByText('홈페이지 접수, 본인 확인 전')).toHaveCount(0);
  await expect(main(page).getByRole('button', { name: '요구가 아님' })).toHaveCount(0);

  const noticeDate = main(page).getByLabel(/^결과를 알린 날/);
  await noticeDate.fill((await noticeDate.getAttribute('max')) ?? '');
  await main(page)
    .getByRole('textbox', { name: /^알린 방법/ })
    .fill('전자우편');
  await main(page).getByRole('button', { name: '통지 기록' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: '기록하고 종결' }).click();
  await expect(actionStatus(page, '결과 통지를 기록하고 요구를 종결했습니다.')).toBeInViewport();
});

test('요구가 아닌 제출은 사유를 적어 "요구가 아님"으로 지우고, 목록에서 사라진다', async ({
  page,
  browser,
  signedIn,
}) => {
  const number = await submitRequest(browser, unique('광고 글입니다'));

  await loginAsAdmin(page, signedIn);
  await openRequest(page, number);
  await main(page).getByRole('button', { name: '요구가 아님' }).click();
  const dialog = page.getByRole('dialog', { name: '요구가 아님' });
  await dialog.getByRole('textbox', { name: /요구가 아니라고 판단한 사유/ }).fill('상품 광고 글');
  await dialog.getByRole('button', { name: '삭제', exact: true }).click();

  await expect(notices(page)).toContainText('요구가 아닌 제출을 삭제했습니다.');
  await expect(h1(page, '정보주체 요구')).toBeVisible();
  await expect(
    main(page)
      .getByRole('row')
      .filter({ hasText: `(${number}번)` }),
  ).toHaveCount(0);
});

/** 날짜 칸에 화면이 허용하는 마지막 날(오늘)을 넣는다 */
async function fillToday(page: Page, label: RegExp): Promise<void> {
  const input = main(page).getByLabel(label);
  await input.fill((await input.getAttribute('max')) ?? '');
}

test('본인 확인이 끝내 되지 않은 요구는 확인 요청 기록과 통지문을 남겨 "확인되지 않음"으로 닫고 감사 로그에 남는다', async ({
  page,
  signedIn,
}) => {
  const detail = unique('가입 정보 열람');
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '정보주체 요구')).click();
  await main(page).getByRole('link', { name: '요구 접수' }).click();
  await expect(h1(page, '요구 접수')).toBeVisible();
  await fillToday(page, /^받은 날/);
  await main(page).getByRole('radio', { name: '전화' }).check();
  await main(page).getByRole('checkbox', { name: '열람(제35조)' }).check();
  await main(page).getByRole('radio', { name: '본인' }).check();
  await main(page)
    .getByRole('textbox', { name: /무엇을 요구했는지/ })
    .fill(detail);
  await main(page).getByRole('textbox', { name: /^이름/ }).fill('김확인');
  await main(page)
    .getByRole('textbox', { name: /^연락처/ })
    .fill('unverified@example.org');
  await main(page).getByRole('button', { name: '접수' }).click();
  await expect(notices(page)).toContainText('요구를 접수했습니다.');
  await expect(main(page).getByText(detail)).toBeVisible();

  await main(page).getByRole('button', { name: '확인되지 않아 종결', exact: true }).click();
  const form = main(page).locator('[data-kasl-unverified-form]');
  await expect(
    form.getByText('개인정보 보호법 시행령 제46조 제1항', { exact: true }),
  ).toBeVisible();
  await form.getByRole('checkbox', { name: /위 안내를 읽었습니다/ }).check();
  await fillToday(page, /확인 요청 1의 요청한 날/);
  await chooseOption(form.getByRole('combobox', { name: /확인 요청 1의 연락 경로/ }), 'PHONE');
  await form
    .getByRole('textbox', { name: /확인 요청 1의 요청한 확인 방법/ })
    .fill('가입 때 등록한 생년월일 확인 요청');
  await form.getByRole('radio', { name: /응답 없음/ }).check();
  await form
    .getByRole('textbox', { name: /이의제기 방법/ })
    .fill('개인정보 보호책임자에게 전자우편');
  await form.getByRole('textbox', { name: /지금 종결하는 사유/ }).fill('기한까지 응답 없음');
  const text = form.getByRole('textbox', { name: /^통지문/ });
  await expect(text).toHaveValue(/처리 결과: 본인\(대리인\) 확인이 되지 않아 처리하지 못함/);
  await expect(text).not.toHaveValue(/김확인|unverified@example\.org/);
  await fillToday(page, /^결과를 알린 날/);
  await form.getByRole('textbox', { name: /^알린 방법/ }).fill('전자우편');
  await form.getByRole('button', { name: '확인되지 않아 종결', exact: true }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: '기록하고 종결' }).click();

  await expect(
    actionStatus(page, '확인되지 않아 처리하지 못한 것으로 기록하고 요구를 종결했습니다.'),
  ).toBeInViewport();
  await expect(
    main(page).getByText('본인(대리인) 확인이 되지 않아 처리하지 못함', { exact: true }),
  ).toBeVisible();
  await expect(main(page).getByText(/전화: 가입 때 등록한 생년월일 확인 요청/)).toBeVisible();
  await expect(main(page).getByText('결과를 알려 삭제했습니다')).toHaveCount(2);

  // 감사 로그: 작업 종류로 거르면 이 닫기가 이름으로 남아 있다
  await (await menuLink(page, '감사 로그')).click();
  await expect(h1(page, '감사 로그')).toBeVisible();
  const filters = page.getByRole('search', { name: '조회 조건' });
  await chooseOption(
    filters.getByRole('combobox', { name: '작업 종류' }),
    'privacy.request.close-unverified',
  );
  await filters.getByRole('button', { name: '적용' }).click();
  await expect(page).toHaveURL(/action=privacy\.request\.close-unverified/);
  const table = page.getByRole('table', { name: /감사 로그 기록/ });
  await expect(table.getByRole('row').nth(1)).toContainText('정보주체 요구 확인되지 않아 종결');
  await expect(table).not.toContainText('김확인');
});
