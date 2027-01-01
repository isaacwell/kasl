import { type Page, expect, test } from '@playwright/test';
import {
  SITE,
  type Theme,
  expectNoHorizontalScroll,
  expectNoViolations,
  h1,
  main,
  open,
  openForAxe,
  tabTo,
} from './helpers.ts';

/*
 * 개인정보 열람·정정·삭제·처리정지 요구 (`/privacy-request`). 코어가 모든 사이트에 더하는 방문자 창구다.
 * 가짜 서버는 제출을 바로 요구 기록으로 받고(경로 홈페이지), 넷째 제출부터 429로 답한다.
 */

const TITLE = '개인정보 열람·정정·삭제·처리정지 요구';
const submit = (page: Page) => main(page).getByRole('button', { name: '요구 보내기' });

async function fillValid(page: Page): Promise<void> {
  const form = main(page);
  await form.getByRole('checkbox', { name: '내 개인정보 보기(열람)' }).check();
  await form.getByRole('checkbox', { name: '내 개인정보 지우기(삭제)' }).check();
  await form.getByRole('radio', { name: '본인' }).check();
  await form
    .getByRole('textbox', { name: /^요구 내용/ })
    .fill('문의할 때 적은 연락처를 보여 주시고 지워 주세요.');
  await form.getByRole('textbox', { name: /^이름/ }).fill('김방문');
  await form.getByRole('textbox', { name: /^결과를 받으실 연락처/ }).fill('visitor@example.org');
}

test('처리방침에서 요구 화면으로 오고, 묻는 까닭과 기한·본인 확인 안내를 먼저 보인다', async ({
  page,
}) => {
  await open(page, '/privacy');
  await main(page).getByRole('link', { name: '개인정보 열람·정정·삭제·처리정지 요구하기' }).click();

  await expect(page).toHaveURL(/\/privacy-request$/);
  await expect(h1(page, TITLE)).toBeFocused();
  await expect(page).toHaveTitle(`${TITLE} - ${SITE}`);
  await expect(
    main(page).getByText('요구를 받은 날부터 10일 안에 결과를 알려 드립니다.'),
  ).toBeVisible();
  await expect(
    main(page).getByText(/신분증 사본이나 주민등록번호는 입력하거나 보내지 마세요/),
  ).toBeVisible();
  // 동의 체크박스 없이 받는 항목·쓰는 곳·근거·보관을 적는다
  await expect(main(page).getByText(/제15조제1항제2호/)).toBeVisible();
  await expect(main(page).getByText(/3년 동안 보관한 뒤 파기합니다/)).toBeVisible();
});

test('빈 채로 보내면 칸마다 고칠 방법을 보이고 첫 칸(요구하실 내용)으로 초점을 옮긴다', async ({
  page,
}) => {
  await open(page, '/privacy-request');

  await submit(page).click();

  await expect(main(page).getByRole('checkbox', { name: '내 개인정보 보기(열람)' })).toBeFocused();
  await expect(main(page).getByText('요구하실 내용을 한 가지 이상 선택해 주세요.')).toBeVisible();
  await expect(main(page).getByText(/본인인지 대리인인지 선택해 주세요/)).toBeVisible();
  await expect(main(page).getByRole('textbox', { name: /^결과를 받으실 연락처/ })).toHaveAttribute(
    'aria-invalid',
    'true',
  );
});

test('적은 내용이 있으면 뒤로 가기에서 묻는다. 계속 작성하면 내용이 남고, 나가면 떠난다', async ({
  page,
}) => {
  await open(page, '/privacy');
  await main(page).getByRole('link', { name: '개인정보 열람·정정·삭제·처리정지 요구하기' }).click();
  await expect(h1(page, TITLE)).toBeFocused();
  const detail = main(page).getByRole('textbox', { name: /^요구 내용/ });
  const asked = page.getByRole('alertdialog');
  await detail.fill('적은 연락처를 지워 주세요.');

  await page.evaluate(() => {
    window.history.back();
  });
  await expect(asked).toContainText(
    '아직 요구를 보내지 않았습니다. 이 화면에서 나가면 이 양식에 입력한 내용이 삭제됩니다.',
  );
  await expectNoViolations(page);
  await page.keyboard.press('Escape');
  await expect(detail).toBeFocused();
  await expect(detail).toHaveValue('적은 연락처를 지워 주세요.');

  await page.evaluate(() => {
    window.history.back();
  });
  await asked.getByRole('button', { name: '나가기' }).click();
  await expect(page).toHaveURL(/\/privacy$/);
});

test('입력하자마자 뒤로 가도 묻는다', async ({ page }) => {
  await open(page, '/privacy');
  await main(page).getByRole('link', { name: '개인정보 열람·정정·삭제·처리정지 요구하기' }).click();
  await expect(h1(page, TITLE)).toBeFocused();
  const detail = main(page).getByRole('textbox', { name: /^요구 내용/ });

  // 입력과 뒤로 가기 사이에 화면이 다시 그려질 틈을 주지 않는다
  await detail.evaluate((element: HTMLTextAreaElement) => {
    element.setRangeText('적은 연락처를 지워 주세요.');
    element.dispatchEvent(new InputEvent('input', { bubbles: true }));
    window.history.back();
  });

  await expect(page.getByRole('alertdialog')).toBeVisible();
  await page.keyboard.press('Escape');
  await expect(detail).toHaveValue('적은 연락처를 지워 주세요.');
});

test('대리인을 고르면 서류는 담당자가 연락해 받는다고 알린다', async ({ page }) => {
  await open(page, '/privacy-request');

  await main(page).getByRole('radio', { name: '위임을 받은 대리인' }).check();

  await expect(
    main(page).getByText(/대리 자격을 확인할 서류는 담당자가 연락드려 받습니다/),
  ).toBeVisible();
});

test('키보드만으로 보내면 접수 번호·받은 날·기한·연락처를 글자로 보이고 그 제목으로 초점을 옮긴다', async ({
  page,
}) => {
  await open(page, '/privacy-request');
  await fillValid(page);

  await tabTo(page, submit(page));
  await page.keyboard.press('Enter');

  const done = main(page).locator('[data-kasl-privacy-request-done]');
  await expect(done.getByRole('heading', { level: 2, name: '요구를 접수했습니다' })).toBeFocused();
  await expect(done).toContainText('접수 번호');
  await expect(done).toContainText('결과를 알려 드리는 기한');
  await expect(done).toContainText('visitor@example.org');
  await expect(done).toContainText('본인 확인을 위해 담당자가 이 연락처로 연락드립니다.');
});

test('연락처가 이메일 주소나 전화번호가 아니면 칸 옆에 예를 보인다', async ({ page }) => {
  await open(page, '/privacy-request');
  await fillValid(page);
  const contact = main(page).getByRole('textbox', { name: /^결과를 받으실 연락처/ });
  await contact.fill('카톡으로 연락 주세요');

  await submit(page).click();

  await expect(contact).toBeFocused();
  await expect(contact).toHaveAccessibleDescription(/예: name@example\.com, 010-1234-5678/);
});

test('사이트맵에서도 요구 화면으로 갈 수 있다', async ({ page }) => {
  await open(page, '/site-map');

  await main(page).getByRole('link', { name: TITLE }).click();

  await expect(h1(page, TITLE)).toBeVisible();
});

test('좁은 화면(320px)에서 가로로 밀리지 않는다', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 800 });
  await open(page, '/privacy-request');

  await expectNoHorizontalScroll(page);
});

test.describe('접근성 검사 (axe)', () => {
  for (const theme of ['light', 'dark'] satisfies Theme[]) {
    test(`요구 폼 (${theme})`, async ({ page }) => {
      await openForAxe(page, '/privacy-request', theme, {}, 'main form button[type="submit"]');
      await expectNoViolations(page);
    });

    test(`오류를 보인 요구 폼 (${theme})`, async ({ page }) => {
      await openForAxe(page, '/privacy-request', theme, {}, 'main form button[type="submit"]');
      await submit(page).click();
      await expect(
        main(page).getByText('요구하실 내용을 한 가지 이상 선택해 주세요.'),
      ).toBeVisible();
      await expectNoViolations(page);
    });
  }
});
