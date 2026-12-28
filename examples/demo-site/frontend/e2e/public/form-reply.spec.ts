import { type Page, expect, test } from '@playwright/test';
import { type Theme, expectNoViolations, main, open, openForAxe, tabTo } from './helpers.ts';

/*
 * 1:1 문의의 답변 보기 (`/form-reply`). 가짜 서버는 메일을 보내지 않으므로 견본 토큰(`SAMPLE_REPLY_TOKEN`)만 알아듣는다.
 * - 링크의 토큰은 화면이 읽자마자 주소에서 지운다(주소 표시줄·방문 기록에 남지 않는다).
 * - 쓸 수 없는 링크와 토큰 없는 주소는 "링크 다시 받기"를 보인다. 결과 안내는 문의가 있든 없든 같다.
 */

const REPLY_TOKEN = 'sample-reply-token';
const WAITING_TOKEN = 'sample-waiting-token';
const email = (page: Page) => main(page).getByLabel(/^이메일 주소/);
const resend = (page: Page) => main(page).getByRole('button', { name: '링크 다시 받기' });

test('링크로 열면 토큰을 주소에서 지우고 질문과 답변을 보인다', async ({ page }) => {
  await open(page, `/form-reply#${REPLY_TOKEN}`);

  await expect(
    main(page).getByRole('heading', { level: 1, name: '문의 답변 보기', exact: true }),
  ).toBeVisible();
  await expect(
    main(page).getByText('평일과 토요일에 빌릴 수 있습니다.', { exact: false }),
  ).toBeVisible();
  expect(new URL(page.url()).hash).toBe('');
  await expect(main(page)).toMatchAriaSnapshot(`
    - heading "문의 답변 보기" [level=1]
    - region "문의 내용":
      - heading "문의 내용" [level=2]
      - term: 문의 양식
      - definition: 문의하기
      - term: 문의한 시각
      - definition
      - term: 이름
      - definition: 김민지
      - term: 이메일
      - definition: visitor@example.org
      - term: 문의 내용
      - definition: /강의실을 빌릴 수 있는지 궁금합니다/
    - region "답변":
      - heading "답변" [level=2]
      - paragraph: /에 답변했습니다\\./
      - paragraph: /평일과 토요일에 빌릴 수 있습니다/
    - paragraph: /문의와 답변은 .*에 파기됩니다\\./
    - paragraph: /이 링크는 .*까지 열 수 있습니다/
    - paragraph:
      - text: 더 궁금한 것이 있으신가요?
      - link "다시 문의하기"
  `);
  await expect(page).toHaveTitle(/^문의 답변 보기 - /);
  // 사이트가 폼을 등록할 때 알려 준 문의 화면으로 돌아가는 길이다
  await main(page).getByRole('link', { name: '다시 문의하기' }).click();
  await expect(page).toHaveURL(/\/contact$/);
});

test('답변이 아직 없으면 기다린다는 안내를 보인다', async ({ page }) => {
  await open(page, `/form-reply#${WAITING_TOKEN}`);

  await expect(main(page).getByText(/아직 답변이 없습니다/)).toBeVisible();
});

test('쓸 수 없는 링크는 알리고 링크 다시 받기를 보인다', async ({ page }) => {
  await open(page, '/form-reply#expired-token');

  await expect(main(page).getByRole('alert')).toContainText('사용할 수 없는 링크입니다');
  await expect(resend(page)).toBeVisible();
  expect(new URL(page.url()).hash).toBe('');
});

test.describe('링크 다시 받기 (키보드만으로)', () => {
  test('잘못된 주소는 칸 옆에 고칠 방법을 보이고 초점을 칸으로 옮긴다', async ({ page }) => {
    await open(page, '/form-reply');

    await tabTo(page, email(page));
    await page.keyboard.type('visitor');
    await tabTo(page, resend(page));
    await page.keyboard.press('Enter');

    await expect(email(page)).toBeFocused();
    await expect(email(page)).toHaveAttribute('aria-invalid', 'true');
    await expect(email(page)).toHaveAccessibleDescription(
      /이메일 주소를 확인해 주세요\. 예: name@example\.org/,
    );
  });

  test('보내면 문의 존재와 관계없는 같은 안내로 초점이 간다', async ({ page }) => {
    await open(page, '/form-reply');

    await tabTo(page, email(page));
    await page.keyboard.type('stranger@example.org');
    await tabTo(page, resend(page));
    await page.keyboard.press('Enter');

    await expect(main(page).getByText(/요청을 받았습니다/)).toBeFocused();
  });

  test('같은 주소로 너무 자주 요청하면 기다리라고 알린다', async ({ page }) => {
    await open(page, '/form-reply');
    for (let count = 0; count < 3; count += 1) {
      const response = await page.request.post('/api/public/form-replies/links', {
        data: { email: 'visitor@example.org' },
        headers: { 'X-XSRF-TOKEN': await csrf(page) },
      });
      expect(response.status()).toBe(204);
    }

    await email(page).fill('visitor@example.org');
    await resend(page).click();

    await expect(main(page).getByRole('alert')).toHaveText(
      '요청이 많습니다. 한 시간쯤 뒤에 다시 시도해 주세요.',
    );
  });
});

/** 가짜 서버의 CSRF 토큰(화면이 받는 것과 같은 길) */
async function csrf(page: Page): Promise<string> {
  const response = await page.request.get('/api/public/csrf-token');
  return response.headers()['x-xsrf-token'] ?? '';
}

test.describe('접근성 검사 (axe)', () => {
  for (const theme of ['light', 'dark'] satisfies Theme[]) {
    test(`질문과 답변 (${theme})`, async ({ page }) => {
      await openForAxe(page, `/form-reply#${REPLY_TOKEN}`, theme, {}, 'main [data-kasl-inquiry]');
      await expectNoViolations(page);
    });

    test(`링크 다시 받기 (${theme})`, async ({ page }) => {
      await openForAxe(page, '/form-reply', theme, {}, 'main form button[type="submit"]');
      await expectNoViolations(page);
    });
  }
});
