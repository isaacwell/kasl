import type { Page } from '@playwright/test';
import {
  ADMIN,
  SAVED_AT,
  actionStatus,
  editorArea,
  expect,
  fillVisibleFields,
  h1,
  loginAsAdmin,
  main,
  notices,
  test,
  unique,
} from '../helpers.ts';
import { changeAudience, EVENTS } from '../comment-settings.ts';
import {
  confirmPolicy,
  discardLeftovers,
  enforce,
  koreanDate,
  openEnforce,
} from '../policy-enforce.ts';

/*
 * 회원에게 불리한 이용약관 변경: 30일 뒤보다 이르게는 시행할 수 없고, 예약하면 방문자에게 예고한다.
 * 시행된 뒤의 재동의는 여기서 볼 수 없다: 30일 뒤에야 시행되는데 서버의 시계를 옮기지 않는다. 시계를 옮길 수 있는 백엔드 테스트
 * (`TermsTest`, `MemberTermsReagreeTest`, `MemberTermsUnagreedAccessTest`)와 가짜 서버 E2E(`e2e/public/terms-reagree.spec.ts`)가
 * 본다. 끝나면 예약을 취소하고 초안을 지워, 시행 중인 약관이 하나인 상태를 다른 테스트에 남긴다.
 *
 * 비회원 댓글을 켠 뒤의 개정: 회원 댓글만 받을 때 시행한 약관에는 비회원이 쓴 댓글의 조가 없다. 새 버전에 그 조를 넣어 시행해야 비회원
 * 댓글을 받는다. 댓글 설정을 처음대로 돌려 두고 끝난다.
 */

test('불리한 약관 변경은 30일 뒤부터만 시행할 수 있고, 예약하면 방문자에게 예고하고 취소하면 예고가 사라진다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const marker = unique('불리하게 바꾼 약관 문단');
  const visitorContext = await browser.newContext({ locale: 'ko-KR' });
  const visitor = await visitorContext.newPage();
  await loginAsAdmin(page, signedIn);
  // 앞선 테스트가 중간에 멈췄어도 비회원 댓글을 받고(질문의 이름에 비회원이 들어간다) 초안이 없는 상태에서 시작한다
  await changeAudience(page, '회원만', '회원과 비회원', [EVENTS]);
  await discardLeftovers(page, '/terms-documents', '이용약관');
  await main(page)
    .getByRole('button', { name: /새 버전 만들기/ })
    .click();
  const title = h1(page, /^이용약관 버전 \d+$/);
  await expect(title).toBeVisible();
  const version = Number(/(\d+)$/.exec(await title.innerText())?.[1]);
  await editorArea(page).click();
  await page.keyboard.press('ControlOrMeta+End');
  await page.keyboard.press('Enter');
  await page.keyboard.type(marker);
  await page.getByRole('button', { name: '저장', exact: true }).click();
  await expect(actionStatus(page, SAVED_AT)).toBeVisible();

  // 시행 화면의 확인. 약관을 시행한 첫 구성과 설정이 달라 달라진 설정의 확인도 나온다
  await openEnforce(page, '이용약관');
  const question = main(page).getByRole('radiogroup', {
    name: /^회원이나 비회원에게 불리한 변경이 있습니까/,
  });
  await question.getByRole('radio', { name: /^예/ }).check();
  await confirmPolicy(page);

  // 29일 뒤는 막고 가장 이른 날을 알린다. 사유로 넘길 길이 없다
  const date = page.getByRole('textbox', { name: '시행일' });
  await expect(date).toHaveValue(koreanDate(30));
  await date.fill(koreanDate(29));
  await expect(page.getByRole('textbox', { name: '권장보다 이르게 시행하는 사유' })).toHaveCount(0);
  await page.getByRole('button', { name: '시행 예약', exact: true }).click();
  await expect(date).toBeFocused();
  await expect(date).toHaveAttribute('aria-invalid', 'true');

  // 30일 뒤로 예약한다
  await date.fill(koreanDate(30));
  await enforce(page, '이용약관', true);

  // 방문자: 시행 중인 본문은 그대로이고, 예고한 버전을 미리 볼 수 있다
  const current = await (await visitor.request.get('/terms')).text();
  expect(current).not.toContain(marker);
  expect(current).toContain(`href="/terms/${String(version)}"`);
  await visitor.goto(`/terms/${String(version)}`);
  await expect(main(visitor)).toContainText(marker);

  await main(page)
    .getByRole('link', { name: `이용약관 버전 ${String(version)}`, exact: true })
    .click();
  // 예약을 취소하면 예고도 사라진다. 초안까지 지워 다음 엔진이 같은 상태에서 시작하게 한다
  await page.getByRole('button', { name: '시행 예약 취소' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: '시행 예약 취소' }).click();
  await expect(notices(page)).toContainText('시행 예약을 취소했습니다.');
  expect((await visitor.request.get(`/terms/${String(version)}`)).status()).toBe(404);
  await page.getByRole('button', { name: '초안 삭제' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: '초안 삭제' }).click();
  await expect(h1(page, '이용약관')).toBeVisible();
  await visitorContext.close();
});

const GUEST_ARTICLE = '제18조(비회원이 쓴 댓글)';
const BLOCKED = /비회원 댓글을 활성화했지만, .* 지금은 비회원 댓글을 받지 않습니다/;

/** 약관 초안에 꼭 들어가는 사이트 이름이 비어 있으면 적는다. 다른 테스트가 먼저 정했으면 그대로 둔다 */
async function ensureSiteName(page: Page): Promise<void> {
  await page.goto(`${ADMIN}/site-settings`);
  const card = main(page).getByRole('region', { name: '사이트 이름' });
  const name = card.getByRole('textbox', { name: '사이트 이름 (한국어)' });
  await expect(name).toBeVisible();
  if ((await name.inputValue()) !== '') return;
  await name.fill('KASL 데모');
  await card.getByRole('button', { name: '사이트 이름 (한국어) 저장' }).click();
  await expect(card.locator('[role="status"][data-kasl-action-status="done"]')).toContainText(
    /저장했습니다/,
  );
}

/** 새 버전을 만들어 도우미에서 빈 칸을 채우고, 답을 초안에 반영하는 방법까지 고른다 */
async function reviseByHelper(page: Page, mode: RegExp): Promise<void> {
  await page.goto(`${ADMIN}/terms-documents`);
  await main(page)
    .getByRole('button', { name: /새 버전 만들기/ })
    .click();
  await expect(h1(page, /^이용약관 버전 \d+$/)).toBeVisible();
  await main(page).getByRole('link', { name: '초안 작성 도우미', exact: true }).click();
  await expect(h1(page, '이용약관 초안 작성 도우미')).toBeVisible();
  await expect(main(page).locator('[data-kasl-policy-question]').first()).toBeVisible();
  await fillVisibleFields(page);
  await page.getByRole('button', { name: '저장하고 초안에 반영' }).click();
  await page.getByRole('radio', { name: mode }).check();
  await page.getByRole('dialog').getByRole('button', { name: '다음', exact: true }).click();
}

/** 초안을 오늘 시행한다. 비회원이 쓴 댓글의 조가 빠졌는지 묻는 것은 여기서 넘기지 않는다 */
async function enforceToday(page: Page): Promise<void> {
  await openEnforce(page, '이용약관');
  await main(page)
    .getByRole('radiogroup', { name: /불리한 변경이 있습니까/ })
    .getByRole('radio', { name: /^아니요/ })
    .check();
  await page.getByRole('textbox', { name: '시행일' }).fill(koreanDate());
  expect(await confirmPolicy(page, 'E2E: 비회원 댓글의 조항')).not.toContain('guest-section');
  await enforce(page, '이용약관');
}

test('회원 댓글만 받을 때 시행한 약관은 비회원 댓글을 켜면 새 조가 빠졌다고 알리고, 그 조를 넣어 시행해야 비회원 댓글을 받는다', async ({
  page,
  signedIn,
}) => {
  test.setTimeout(180_000);
  await loginAsAdmin(page, signedIn);
  await ensureSiteName(page);
  await discardLeftovers(page, '/terms-documents', '이용약관');
  // 회원 댓글만 받는 채로 도우미의 약관을 시행한다
  // 앞선 실행이 중간에 멈춰 회원만으로 남았으면 처음 상태로 돌리고 시작한다
  await changeAudience(page, '회원만', '회원과 비회원', [EVENTS]);
  const targets = await changeAudience(page, '회원과 비회원', '회원만');
  expect(targets.length).toBeGreaterThan(0);
  await reviseByHelper(page, /^전체 변경/);
  await page.getByRole('button', { name: '전체 변경', exact: true }).click();
  await expect(h1(page, /^이용약관 버전 \d+$/)).toBeVisible();
  await expect(editorArea(page)).not.toContainText(GUEST_ARTICLE);
  await enforceToday(page);

  // 비회원 댓글을 켜면 막혔다고 관리자 화면마다 알린다
  await changeAudience(page, '회원만', '회원과 비회원', targets);
  await expect(main(page).getByText(BLOCKED)).toBeVisible();
  for (const path of ['/comments', '/terms-documents']) {
    await page.goto(`${ADMIN}${path}`);
    await expect(main(page).getByText(BLOCKED)).toBeVisible();
  }

  // 새 버전: 변경되는 항목만 선택해 반영에 새 조가 있고, 고친 적 없는 조는 직접 수정한 항목이 아니다
  await reviseByHelper(page, /^변경되는 항목만/);
  await expect(h1(page, '변경되는 항목만 선택해 반영')).toBeVisible();
  await expect(main(page)).toContainText(`초안에 없는 항목이 1개 있습니다: ${GUEST_ARTICLE}.`);
  await expect(main(page).getByText('직접 수정한 항목', { exact: true })).toHaveCount(0);
  const headings = main(page).locator('[data-kasl-policy-section]');
  await expect(headings).toHaveCount(18);
  await expect(headings.last()).toHaveAttribute('data-kasl-policy-section', GUEST_ARTICLE);

  // 넣지 않고 돌아가면 시행 화면이 빠진 조의 제목을 알리고, 확인하지 않으면 시행하지 않는다
  const back = main(page)
    .getByRole('link', { name: /편집기로 돌아가기/ })
    .last();
  await back.click();
  await openEnforce(page, '이용약관');
  const missing = main(page).locator('[data-kasl-policy-question="guest-section"]');
  await expect(missing.getByRole('heading')).toHaveText(GUEST_ARTICLE);
  await page.getByRole('button', { name: '시행', exact: true }).click();
  await expect(missing.getByRole('checkbox')).toHaveAttribute('aria-invalid', 'true');

  // 넣으면 묻지 않고, 시행하면 비회원 댓글을 받는다
  await missing.getByRole('link', { name: /변경되는 항목만 선택해 반영$/ }).click();
  await page.getByRole('button', { name: `${GUEST_ARTICLE}: 이 항목 추가` }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: '추가', exact: true }).click();
  await expect(main(page).getByText(/항목을 추가했습니다/)).toBeVisible();
  await back.click();
  await expect(editorArea(page)).toContainText(GUEST_ARTICLE);
  await enforceToday(page);
  await page.goto(`${ADMIN}/comment-settings`);
  await expect(h1(page, '댓글 설정')).toBeVisible();
  await expect(main(page).getByText(BLOCKED)).toHaveCount(0);
});
