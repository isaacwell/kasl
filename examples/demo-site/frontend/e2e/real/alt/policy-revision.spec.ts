import type { Page } from '@playwright/test';
import { inviteAdmin } from '../admin-helpers.ts';
import {
  ADMIN,
  SAVED_AT,
  actionStatus,
  editorArea,
  expect,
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
 * 처리방침 개정, 내부 관리계획 시행, 아동용 안내 시행을 실제 서버로 끝까지 본다.
 * 예약한 버전은 시행일 0시에 서버가 시행한다. 서버의 시계는 옮기지 않으므로 여기서는 예약과 예고까지 보고, 예약을 거둔 뒤 사유를 적어
 * 오늘 시행한다. 시행일이 되어 저절로 시행되는 것은 시계를 옮길 수 있는 백엔드 테스트(`PolicyPublicTest`)가 본다.
 * 시행한 버전은 지울 수 없다. 그래서 첫 처리방침만 시행한 상태를 보는 첫 구성의 테스트(화면 높이 한도, 내부 관리계획의 첫 초안)에 영향을
 * 주지 않게 같은 DB로 나중에 도는 둘째 구성에 둔다. 버전 번호를 정해 두지 않고, 바꾼 본문은 지금 본문의 뒤에 이어 적는다.
 */

/** 지금 본문의 끝에 문단을 더하고 초안을 저장한다 */
async function appendAndSave(page: Page, text: string): Promise<void> {
  await editorArea(page).click();
  await page.keyboard.press('ControlOrMeta+End');
  await page.keyboard.press('Enter');
  await page.keyboard.type(text);
  await page.getByRole('button', { name: '저장', exact: true }).click();
  await expect(actionStatus(page, SAVED_AT)).toBeVisible();
}

/** 문서 목록에서 그 버전의 화면을 연다 */
async function openVersion(page: Page, title: string, version: number): Promise<void> {
  const name = `${title} 버전 ${String(version)}`;
  await main(page).getByRole('link', { name, exact: true }).click();
  await expect(h1(page, name)).toBeVisible();
}

const versionIn = async (page: Page): Promise<number> =>
  Number(/버전 (\d+)$/.exec(await page.getByRole('heading', { level: 1 }).innerText())?.[1]);

test('처리방침 개정: 시행을 예약하면 방문자에게 예고하고, 시행하면 방문자가 새 버전과 이전 버전을 본다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const marker = unique('개정한 처리방침 문단');
  const visitorContext = await browser.newContext({ locale: 'ko-KR' });
  const visitor = await visitorContext.newPage();
  await loginAsAdmin(page, signedIn);

  await discardLeftovers(page, '/policy-documents', '개인정보 처리방침');
  const list = main(page).locator('[data-kasl-policy-kind="PRIVACY_POLICY"]');
  const current = await list
    .getByRole('row')
    .filter({ hasText: '시행 중' })
    .getByRole('link', { name: /^개인정보 처리방침 버전 \d+$/ })
    .innerText();
  const previous = Number(/(\d+)/.exec(current)?.[1]);
  await page
    .getByRole('button', { name: '개인정보 처리방침: 새 버전 만들기(지금 버전을 바탕으로)' })
    .click();
  await expect(h1(page, /^개인정보 처리방침 버전 \d+$/)).toBeVisible();
  const version = await versionIn(page);
  await appendAndSave(page, marker);
  // 초안은 방문자가 볼 수 없다
  expect((await visitor.request.get(`/privacy/${String(version)}`)).status()).toBe(404);
  expect((await visitor.request.get(`/privacy/${String(version)}/comparison`)).status()).toBe(404);

  // 예약: 시행일의 처음 값은 권장 예고 기간(7일)을 채운 날이다
  await openEnforce(page, '개인정보 처리방침');
  await confirmPolicy(page);
  const date = page.getByRole('textbox', { name: '시행일' });
  await expect(date).toHaveValue(koreanDate(7));
  await enforce(page, '개인정보 처리방침', true);
  await openVersion(page, '개인정보 처리방침', version);
  await expect(main(page).getByText('시행 예정', { exact: true }).first()).toBeVisible();

  // 방문자: 시행 중인 본문은 그대로이고, 예고 줄의 링크로 바뀔 내용을 미리 본다
  await visitor.goto('/privacy');
  await expect(h1(visitor, /개인정보 처리방침/)).toBeVisible();
  await expect(main(visitor)).not.toContainText(marker);
  await expect(main(visitor)).toContainText('이 처리방침은 곧 변경됩니다.');
  const [year, month, day] = koreanDate(7).split('-').map(Number);
  await main(visitor)
    .getByRole('link', {
      name: `시행 예정인 제${String(version)}판 (${String(year)}. ${String(month)}. ${String(day)}. 시행)`,
    })
    .click();
  await expect(visitor).toHaveURL(new RegExp(`/privacy/${String(version)}$`));
  await expect(main(visitor)).toContainText(marker);
  const upcomingHtml = await (await visitor.request.get('/privacy')).text();
  expect(upcomingHtml).toContain(`href="/privacy/${String(version)}"`);

  // 예약을 거두면 예고도 사라지고 초안으로 돌아간다
  await page.getByRole('button', { name: '시행 예약 취소' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: '시행 예약 취소' }).click();
  await expect(notices(page)).toContainText('시행 예약을 취소했습니다.');
  await visitor.goto('/privacy');
  await expect(h1(visitor, /개인정보 처리방침/)).toBeVisible();
  await expect(main(visitor)).not.toContainText('이 처리방침은 곧 변경됩니다.');
  expect((await visitor.request.get(`/privacy/${String(version)}`)).status()).toBe(404);

  // 사유를 적고 오늘 시행한다
  await page.reload();
  await expect(editorArea(page)).toContainText(marker);
  await openEnforce(page, '개인정보 처리방침');
  await date.fill(koreanDate());
  await confirmPolicy(page, 'E2E: 잘못 적은 문장 바로잡기');
  await enforce(page, '개인정보 처리방침');
  const row = (value: number) =>
    list
      .getByRole('row')
      .filter({ has: page.getByRole('link', { name: `개인정보 처리방침 버전 ${String(value)}` }) });
  await expect(row(version)).toContainText('시행 중');
  await expect(row(previous)).toContainText('이전 버전');

  // 방문자: 새 버전이 시행 중이고(첫 HTML도), 이전 버전은 목록의 링크로 본다
  expect(await (await visitor.request.get('/privacy')).text()).toContain(marker);
  await visitor.goto('/privacy');
  await expect(main(visitor)).toContainText(marker);
  await expect(main(visitor)).toContainText(`제${String(version)}판`);
  await main(visitor)
    .getByRole('navigation', { name: '이전 개인정보 처리방침' })
    .getByRole('link', { name: new RegExp(`이전 제${String(previous)}판 `) })
    .click();
  await expect(visitor).toHaveURL(new RegExp(`/privacy/${String(previous)}$`));
  await expect(main(visitor)).toContainText('현재는 적용하지 않는 이전');
  await expect(main(visitor)).not.toContainText(marker);

  // 변경 전후의 비교: 시행 중인 버전의 링크로 열고, 새로 적은 문단이 변경 후에 나온다
  await visitor.goto('/privacy');
  await main(visitor)
    .getByRole('link', { name: `이전 버전과 비교 (제${String(previous)}판)` })
    .click();
  await expect(visitor).toHaveURL(new RegExp(`/privacy/${String(version)}/comparison$`));
  await expect(
    h1(visitor, `개인정보 처리방침 제${String(version)}판과 제${String(previous)}판의 비교`),
  ).toBeVisible();
  await expect(main(visitor).getByRole('row').filter({ hasText: marker })).toContainText('추가됨');
  const comparison = await (
    await visitor.request.get(`/privacy/${String(version)}/comparison`)
  ).text();
  expect(comparison).toMatch(/<meta name="robots" content="noindex/);

  await visitorContext.close();
});

/** 대시보드의 할 일에 뜬 처리방침 갱신 알림의 글. 없으면 빈 글자. 서버가 준 할 일로 본다(화면이 늦게 그려져 없는 것과 구분한다) */
async function updateAlert(page: Page): Promise<string> {
  const alerts = (await (await page.request.get('/api/admin/dashboard/review-alerts')).json()) as {
    kind: string;
    message: string;
  }[];
  return alerts.find((alert) => alert.kind === 'privacy-policy-outdated')?.message ?? '';
}

test('처리방침 갱신 알림: 달라진 설정을 넣은 버전을 예약하면 그치고, 예약한 뒤 설정이 또 바뀌거나 예약을 취소하면 할 일을 알린다', async ({
  page,
  signedIn,
}) => {
  test.setTimeout(180_000);
  await loginAsAdmin(page, signedIn);
  const todo = page.getByRole('region', { name: '할 일', exact: true });
  const list = main(page).locator('[data-kasl-policy-kind="PRIVACY_POLICY"]');
  const openCurrent = async () => {
    await page.goto(`${ADMIN}/policy-documents`);
    await list
      .getByRole('row')
      .filter({ hasText: '시행 중' })
      .getByRole('link', { name: /^개인정보 처리방침 버전 \d+$/ })
      .click();
    await expect(h1(page, /^개인정보 처리방침 버전 \d+$/)).toBeVisible();
  };

  // 앞선 테스트가 중간에 멈췄어도 초안이 없고 비회원 댓글을 받는 상태에서 시작한다
  await discardLeftovers(page, '/policy-documents', '개인정보 처리방침');
  await changeAudience(page, '회원만', '회원과 비회원', [EVENTS]);

  // 시행한 뒤에 댓글 설정이 달라졌다
  const targets = await changeAudience(page, '회원과 비회원', '회원만');
  expect(targets.length).toBeGreaterThan(0);
  await page.goto(`${ADMIN}/`);
  // 댓글 설정은 이용약관의 할 일도 만들 수 있으므로(앞선 테스트가 비회원 댓글의 조가 든 약관을 시행했으면) 문서의 이름까지 본다
  const outdated = '시행 중인 처리방침을 만든 뒤 사이트 설정이';
  await expect(todo).toContainText(outdated);

  // 그 설정을 넣은 버전을 예약하면 할 일이 끝난다
  await page.goto(`${ADMIN}/policy-documents`);
  await page
    .getByRole('button', { name: '개인정보 처리방침: 새 버전 만들기(지금 버전을 바탕으로)' })
    .click();
  await expect(h1(page, /^개인정보 처리방침 버전 \d+$/)).toBeVisible();
  const version = await versionIn(page);
  expect(await updateAlert(page)).toContain(`작성 중인 초안(버전 ${String(version)})`);
  await appendAndSave(page, unique('댓글 설정을 반영한 문단'));
  // 복사한 초안은 시행 중인 버전의 설정 요약을 이어받는다. 그 뒤에 달라진 설정은 시행하기 전에 확인을 받는다
  await openEnforce(page, '개인정보 처리방침');
  await expect(
    page.getByRole('checkbox', { name: /^달라진 사이트 설정 \d+건을 본문에 반영했습니다/ }),
  ).toBeVisible();
  expect(await confirmPolicy(page)).toContain('facts');
  await enforce(page, '개인정보 처리방침', true);
  expect(await updateAlert(page)).toBe('');
  await page.goto(`${ADMIN}/`);
  await expect(h1(page, '대시보드')).toBeVisible();
  await expect(main(page)).not.toContainText(outdated);
  await openCurrent();
  await expect(main(page)).toContainText('달라진 설정은 그 버전에 반영되어 있습니다.');
  await expect(main(page).getByText('갱신이 필요합니다')).toHaveCount(0);

  // 예약한 뒤에 설정이 또 바뀌면 예약한 버전을 고치라고 한다
  await changeAudience(page, '회원만', '회원과 비회원', targets);
  expect(await updateAlert(page)).toContain(`시행 예정인 처리방침(버전 ${String(version)}, `);
  await page.goto(`${ADMIN}/policy-documents`);
  await openVersion(page, '개인정보 처리방침', version);
  await expect(main(page)).toContainText('시행을 예약한 뒤 사이트 설정이');

  // 예약을 취소하면 초안으로 돌아가고, 설정이 시행 중인 버전과 같아졌으므로 알릴 것이 없다. 다시 달라지면 그 초안에 반영하라고 한다
  await page.getByRole('button', { name: '시행 예약 취소' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: '시행 예약 취소' }).click();
  await expect(notices(page)).toContainText('시행 예약을 취소했습니다.');
  expect(await updateAlert(page)).toBe('');
  await changeAudience(page, '회원과 비회원', '회원만');
  expect(await updateAlert(page)).toContain(`작성 중인 초안(버전 ${String(version)})`);

  // 댓글 설정과 문서를 처음대로 돌려 둔다
  await changeAudience(page, '회원만', '회원과 비회원', targets);
  await page.goto(`${ADMIN}/policy-documents`);
  await openVersion(page, '개인정보 처리방침', version);
  await page.getByRole('button', { name: '초안 삭제' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: '초안 삭제' }).click();
  await expect(h1(page, /^개인정보 처리방침$/)).toBeVisible();
});

test('내부 관리계획: 시행하면 다른 관리자의 할 일에 뜨고, 그 관리자가 읽으면 사라진다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const marker = unique('내부 관리계획 본문');
  await loginAsAdmin(page, signedIn);
  const staff = await inviteAdmin(page, browser, 'reader');

  await discardLeftovers(page, '/internal-plan-documents', '내부 관리계획');
  await page.getByRole('button', { name: '내부 관리계획: 빈 화면으로 시작' }).click();
  await expect(h1(page, /^내부 관리계획 버전 \d+$/)).toBeVisible();
  const version = await versionIn(page);
  await appendAndSave(page, `${marker}. 개인정보 보호책임자는 대표가 맡는다.`);
  await openEnforce(page, '내부 관리계획');
  await confirmPolicy(page);

  // 승인 기록이 없으면 시행하지 않고 승인자 칸으로 간다
  await page.getByRole('button', { name: '시행', exact: true }).click();
  await expect(page.getByRole('textbox', { name: '승인자 이름' })).toBeFocused();
  await page.getByRole('textbox', { name: '승인자 이름' }).fill('김하늘');
  await page.getByRole('textbox', { name: '승인자 직위' }).fill('대표');
  await page.getByRole('textbox', { name: '승인일' }).fill(koreanDate());
  await enforce(page, '내부 관리계획');
  await openVersion(page, '내부 관리계획', version);
  await expect(main(page).getByText('시행 중', { exact: true }).first()).toBeVisible();
  await expect(main(page)).toContainText('김하늘 (대표)');

  // 다른 관리자: 최고관리자의 작성 화면은 볼 수 없고, 할 일의 알림으로 읽기 화면을 연다
  const reader = staff.page;
  const todo = reader.getByRole('region', { name: '할 일', exact: true });
  const news = `내부 관리계획의 새 버전(버전 ${String(version)})`;
  await reader.goto(`${ADMIN}/`);
  await expect(todo).toContainText(news);
  await reader.reload();
  await expect(todo).toContainText(news);
  await todo.getByRole('link', { name: '내부 관리계획 새 버전 지금 처리' }).click();
  await expect(h1(reader, /^내부 관리계획$/)).toBeVisible();
  await expect(main(reader)).toContainText(marker);
  await expect(main(reader)).toContainText(`버전 ${String(version)}, `);

  // 읽었으므로 새로 연 대시보드에 다시 뜨지 않는다. 서버가 준 할 일로 확인한다(화면이 늦게 그려져 없는 것과 구분한다)
  const alerts = reader.waitForResponse(
    (response) => new URL(response.url()).pathname === '/api/admin/dashboard/menu-alerts',
  );
  await reader.goto(`${ADMIN}/`);
  expect(await (await alerts).text()).not.toContain(news);
  await expect(h1(reader, '대시보드')).toBeVisible();
  await expect(main(reader)).not.toContainText(news);

  // 방문자에게는 공개하지 않는다
  expect((await reader.request.get('/api/public/internal-plan')).status()).toBe(404);
  await staff.context.close();
});

test('아동용 개인정보 안내: 시행하면 어린이가 보는 주소에 쉬운 말의 안내가 열리고 공개 준비 단계가 끝난다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const marker = unique('어린이에게 알려 줘요');
  const visitorContext = await browser.newContext({ locale: 'ko-KR' });
  const visitor = await visitorContext.newPage();
  const html = async () => (await visitor.request.get('/privacy/children')).text();
  await loginAsAdmin(page, signedIn);

  await discardLeftovers(page, '/policy-documents', '아동용 개인정보 안내');
  await page.getByRole('button', { name: '아동용 개인정보 안내: 빈 화면으로 시작' }).click();
  await expect(h1(page, /^아동용 개인정보 안내 버전 \d+$/)).toBeVisible();
  await appendAndSave(page, `${marker}. 글을 쓰면 별명을 함께 보관해요.`);
  // 초안은 방문자가 볼 수 없다
  expect(await html()).not.toContain(marker);

  // 법이 정한 필수 항목이 없는 문서다. 본문에 처리자 이름을 적지 않았으므로 그것만 묻는다
  await openEnforce(page, '아동용 개인정보 안내');
  await expect(main(page)).toContainText('아동용 개인정보 안내에는 법령이 정한 필수 항목이 없어');
  expect(await confirmPolicy(page)).toEqual(['processor-name']);
  await enforce(page, '아동용 개인정보 안내');

  const published = await html();
  expect(published).toContain(marker);
  await visitor.goto('/privacy/children');
  await expect(main(visitor)).toContainText(marker);
  await expect(main(visitor).getByRole('link', { name: /개인정보 처리방침/ })).toBeVisible();
  const state = (await (
    await page.request.get('/api/admin/dashboard/launch-checklist')
  ).json()) as { steps: { code: string; state: string }[] };
  expect(state.steps.find((step) => step.code === 'child-privacy')?.state).toBe('DONE');
  await visitorContext.close();
});
