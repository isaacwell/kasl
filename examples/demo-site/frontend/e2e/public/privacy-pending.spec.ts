import { expect, test } from '@playwright/test';
import { expectNoViolations, h1, main, open, present, watch } from './helpers.ts';

/*
 * 처리방침을 시행하기 전: 회원 가입, 개인정보를 받는 공개 폼, 비회원 댓글은 양식 대신, 방문자 AI는 질문을 입력하는 칸 대신 "준비 중" 안내를 보인다.
 * 회원 가입과 비회원 댓글은 이용약관도 시행해야 받는다.
 * 서버도 같은 요청을 409 `privacy-policy-required`(약관은 `terms-required`)로 거부한다(가짜 서버가 흉내 낸다). 가짜 서버의 처음 상태에는 시행 중인
 * 처리방침이 있어, 여기서는 `policies: 'empty'`로 모두 지운다.
 */

const EMPTY = { policies: 'empty' } as const;

test('문의하기: 양식 대신 "준비 중" 안내를 보이고 입력 칸과 보내기 버튼이 없다', async ({
  page,
}) => {
  await open(page, '/contact', EMPTY);

  await expect(h1(page, '문의하기')).toBeVisible();
  await expect(main(page).locator('[data-kasl-privacy-pending]')).toHaveText(
    '개인정보 처리방침을 준비하고 있어 지금은 이 양식을 받지 않습니다. 처리방침을 공개한 뒤에 다시 이용해 주세요.',
  );
  await expect(main(page).getByRole('textbox')).toHaveCount(0);
  await expect(main(page).getByRole('button', { name: '보내기' })).toHaveCount(0);
  await expectNoViolations(page);
});

test('회원 가입: 양식 대신 "준비 중" 안내와 로그인 링크를 보이고 가입 요청을 보내지 않는다', async ({
  page,
}) => {
  const problems = watch(page);
  await open(page, '/member/signup', EMPTY);

  await expect(h1(page, '회원 가입')).toBeVisible();
  await expect(main(page).locator('[data-kasl-signup-pending]')).toHaveText(
    '가입을 준비하고 있습니다. 이용약관과 개인정보 처리방침을 공개한 뒤에 가입해 주세요.',
  );
  await expect(main(page).getByRole('radiogroup', { name: /나이 확인/ })).toHaveCount(0);
  await main(page).getByRole('link', { name: '로그인' }).click();
  await expect(h1(page, '로그인')).toBeVisible();
  expect(
    problems.apiCalls.filter(
      (url) => url.includes('/api/member/auth/signup') && !url.endsWith('/signup-options'),
    ),
  ).toEqual([]);
});

test('회원 가입: 처리방침이 있어도 이용약관을 시행하기 전이면 "준비 중"이고, 시행하면 가입 단계가 열린다', async ({
  page,
}) => {
  await open(page, '/member/signup', { terms: 'needed' });
  await expect(main(page).locator('[data-kasl-signup-pending]')).toContainText('이용약관');
  await expect(main(page).getByRole('radiogroup', { name: /나이 확인/ })).toHaveCount(0);
  await expectNoViolations(page);

  await open(page, '/member/signup', { terms: 'current' });
  await expect(main(page).getByRole('radiogroup', { name: /나이 확인/ })).toBeVisible();
  await expect(main(page).locator('[data-kasl-signup-pending]')).toHaveCount(0);
});

test('댓글: 비회원에게는 목록을 그대로 보이고 쓰기 양식 자리에 "준비 중" 안내를 보인다', async ({
  page,
}) => {
  await open(page, '/example-posts/1', EMPTY);
  await present(page, '[data-kasl-comments] article');

  const comments = page.locator('[data-kasl-comments]');
  await expect(comments.locator('[data-kasl-privacy-pending]')).toHaveText(
    '비회원 댓글에 적용할 개인정보 처리방침을 준비하고 있어 지금은 비회원 댓글을 받지 않습니다.',
  );
  await expect(comments.locator('form[data-kasl-comment-form="new"]')).toHaveCount(0);
  // 비회원은 답글도 쓸 수 없다
  await expect(comments.getByRole('button', { name: /답글/ })).toHaveCount(0);
  await expectNoViolations(page);
});

test('댓글: 처리방침이 있어도 이용약관을 시행하기 전이면 까닭을 보이고, 시행하면 비회원의 대화상자에 약관의 안내와 새 창 링크가 있다', async ({
  page,
}) => {
  await open(page, '/example-posts/1', { terms: 'needed' });
  await present(page, '[data-kasl-comments] article');
  const comments = page.locator('[data-kasl-comments]');
  const form = comments.locator('form[data-kasl-comment-form="new"]');
  await expect(comments.locator('[data-kasl-terms-pending]')).toHaveText(
    '비회원 댓글에 적용할 이용약관이 아직 없어 지금은 비회원 댓글을 받지 않습니다.',
  );
  await expect(comments.locator('[data-kasl-privacy-pending]')).toHaveCount(0);
  await expect(form).toHaveCount(0);
  await expect(comments.getByRole('button', { name: /답글/ })).toHaveCount(0);
  await expectNoViolations(page);

  await open(page, '/example-posts/1', { terms: 'current' });
  await form.getByRole('textbox', { name: /^댓글 \(/ }).fill('적던 글');
  await form.getByRole('button', { name: '댓글 등록' }).click();
  const dialog = page.getByRole('dialog', { name: '비회원으로 댓글 등록' });
  const notice = dialog.locator('[data-kasl-comment-guest-terms]');
  await expect(notice).toContainText(
    '비회원이 작성한 댓글에도 이용약관의 신고·조치 절차가 적용됩니다.',
  );
  // 적던 값이 사라지지 않게 새 창으로 연다
  await dialog.getByLabel(/^닉네임/).fill('적던 이름');
  const opened = page.waitForEvent('popup');
  await notice.getByRole('link', { name: '이용약관 보기 (새 창)' }).click();
  await expect(h1(await opened, /이용약관$/)).toBeVisible();
  await expect(dialog.getByLabel(/^닉네임/)).toHaveValue('적던 이름');
  await expectNoViolations(page);
});

test('방문자 AI: 질문을 입력하는 칸 대신 질문을 받지 않는 까닭을 보이고, 처리방침이 있으면 질문을 받는다', async ({
  page,
}) => {
  const problems = watch(page);
  const assistant = page.locator('[data-kasl-visitor-ai]');
  await open(page, '/assistant', { ...EMPTY, ai: 'on' });
  await page.getByRole('button', { name: '챗봇에게 물어보기' }).click();

  await expect(assistant.locator('[data-kasl-privacy-pending]')).toHaveText(
    '방문자의 질문에 적용할 개인정보 처리방침을 준비하고 있어 지금은 이 사이트가 방문자의 질문을 받지 않습니다.',
  );
  await expect(assistant.getByRole('textbox')).toHaveCount(0);
  await expect(assistant.getByRole('button', { name: '보내기' })).toHaveCount(0);
  expect(problems.apiCalls.filter((url) => url.includes('/api/public/ai/'))).toEqual([]);
  await expectNoViolations(page);

  await open(page, '/assistant', { ai: 'on' });
  await page.getByRole('button', { name: '챗봇에게 물어보기' }).click();
  await expect(assistant.getByRole('textbox', { name: '질문' })).toBeVisible();
  await expect(assistant).toContainText(
    '사이트 담당자에게 직접 물어보려면 문의하기를 이용해 주세요.',
  );
});

test('처리방침이 있으면(처음 상태) 문의하기 양식을 그대로 보인다', async ({ page }) => {
  await open(page, '/contact');

  await expect(main(page).getByRole('textbox', { name: '이름 (필수)' })).toBeVisible();
  await expect(main(page).locator('[data-kasl-privacy-pending]')).toHaveCount(0);
});
