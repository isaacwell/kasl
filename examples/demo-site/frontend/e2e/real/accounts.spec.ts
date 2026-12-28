import { postTitle, saveButton, writeExamplePost } from './admin-helpers.ts';
import {
  actionStatus,
  ADMIN,
  editorArea,
  expect,
  h1,
  latestMail,
  linkIn,
  loginAsAdmin,
  openTab,
  main,
  notices,
  publishPanel,
  reauthenticate,
  savePasskeys,
  test,
  menuLink,
  unique,
} from './helpers.ts';
import { csrf } from './member-helpers.ts';
import { chooseOption } from '../select-helpers.ts';

/*
 * 계정·역할·권한: 역할을 만들고, 그 역할로 관리자를 초대하고,
 * 초대받은 사람이 메일의 링크로 패스키를 등록해 로그인하면 권한이 없는 메뉴가 막혀 있다.
 */

test('역할 만들기 → 관리자 초대 → 메일의 링크로 설정 → 권한 없는 메뉴가 막힌다', async ({
  page,
  browser,
  signedIn,
}) => {
  const suffix = `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
  const roleName = `게시물 담당 ${suffix}`;
  const username = `e2e-${suffix}`;
  const email = `${username}@example.org`;
  await loginAsAdmin(page, signedIn);

  // 역할: 견본 게시물의 조회만
  await (await menuLink(page, '역할과 권한')).click();
  await reauthenticate(page);
  await expect(h1(page, '역할과 권한')).toBeVisible();
  await page.getByRole('link', { name: '역할 만들기' }).click();
  await expect(h1(page, '역할 만들기')).toBeVisible();
  await page.getByLabel('역할 이름').fill(roleName);
  await page.getByRole('checkbox', { name: '행사 안내, 조회', exact: true }).check();
  await expect(page.getByText('선택한 권한: 1개')).toBeVisible();
  await page.getByRole('button', { name: '역할 만들기' }).click();
  const reason = page.getByRole('dialog', { name: '역할 만들기' });
  await reason.getByLabel('사유').fill('E2E: 조회만 하는 역할');
  await reason.getByRole('button', { name: '역할 만들기' }).click();
  await expect(notices(page)).toContainText(`${roleName} 역할을 만들었습니다.`);

  // 초대
  await (await menuLink(page, '계정 관리')).click();
  await expect(h1(page, '계정 관리')).toBeVisible();
  await page.getByRole('link', { name: '계정 만들기' }).click();
  await expect(h1(page, '계정 만들기')).toBeVisible();
  await page.getByLabel('아이디').fill(username);
  await page.getByRole('textbox', { name: '이름 (필수)', exact: true }).fill('배수진');
  await page.getByLabel('이메일').fill(email);
  await chooseOption(page.getByRole('combobox', { name: '역할' }), { label: roleName });
  await page.getByLabel('부여 사유').fill('E2E: 행사 안내 조회 담당');
  await page.getByRole('button', { name: '계정 만들고 초대 이메일 보내기' }).click();
  await expect(notices(page)).toContainText(`${email} 주소로 초대 이메일을 보냈습니다.`);
  await expect(h1(page, '계정: 배수진')).toBeVisible();
  const accountUrl = page.url();

  // 초대 메일(밖으로 나가지 않는다)의 링크를 새 브라우저에서 연다
  const mail = await latestMail(email, /초대/);
  const invitedContext = await browser.newContext({ locale: 'ko-KR' });
  await invitedContext.credentials.install();
  const invited = await invitedContext.newPage();
  await invited.goto(linkIn(mail));
  await expect(h1(invited, '패스키 등록')).toBeVisible();
  await expect(invited.getByRole('main')).toContainText(username);
  await invited.getByLabel('패스키 이름').fill('배수진의 인증기');
  await invited.getByRole('button', { name: '패스키 등록' }).click();
  await expect(invited.getByRole('heading', { name: '패스키를 등록했습니다' })).toBeVisible();
  await savePasskeys(invitedContext, username);

  await invited.getByRole('checkbox', { name: '복구 코드를 보관했습니다' }).check();
  await invited.getByRole('button', { name: '로그인 화면으로' }).click();
  await invited.getByRole('button', { name: '패스키로 로그인' }).click();
  await expect(h1(invited, '대시보드')).toBeVisible();

  // 권한: 견본 게시물만 보이고, 새 글·최고관리자 메뉴가 없다
  const menu = invited.getByRole('navigation', { name: '관리자 메뉴' });
  await expect(await menuLink(invited, '행사 안내', { exact: true })).toBeVisible();
  for (const name of ['사업 분야', '계정 관리', '감사 로그']) {
    await expect(menu.getByRole('link', { name, includeHidden: true })).toHaveCount(0);
  }
  await (await menuLink(invited, '행사 안내', { exact: true })).click();
  await expect(h1(invited, '행사 안내')).toBeVisible();
  await expect(invited.getByRole('link', { name: '새 글' })).toHaveCount(0);

  // 조회만 하는 관리자가 글을 열면 읽을 수는 있지만 저장·공개·휴지통을 쓸 수 없고 이유가 보인다. API도 거부한다
  const postTitleText = unique('조회만 하는 글');
  const postBody = '조회만 하는 관리자가 읽는 본문입니다.';
  const postId = await writeExamplePost(page, postTitleText, postBody);
  await invited.goto(`${ADMIN}/example-posts`);
  await invited.getByRole('link', { name: postTitleText }).click();
  await expect(h1(invited, '행사 안내 편집')).toBeVisible();
  await expect(postTitle(invited)).toHaveValue(postTitleText);
  await expect(editorArea(invited)).toContainText(postBody);
  await expect(main(invited)).toContainText('수정 권한이 없어 저장할 수 없습니다.');
  await expect(saveButton(invited)).toHaveAttribute('aria-disabled', 'true');
  await expect(invited.getByRole('button', { name: '저장하고 공개' })).toHaveCount(0);
  await expect(publishPanel(invited)).toContainText('공개 상태를 변경할 권한이 없습니다.');
  await expect(
    publishPanel(invited).getByRole('button', { name: '공개', exact: true }),
  ).toHaveAttribute('aria-disabled', 'true');
  await expect(invited.getByRole('button', { name: '휴지통으로' })).toHaveCount(0);
  const denied = await invited.request.post(`/api/admin/example-posts/${postId}/status`, {
    data: { status: 'PUBLISHED', version: 0 },
    headers: { 'X-XSRF-TOKEN': await csrf(invited) },
  });
  expect(denied.status()).toBe(403);
  // 주소로 들어와도 화면이 막히고, API도 403이다
  await invited.goto(`${ADMIN}/accounts`);
  await expect(invited.getByRole('main')).toContainText('접근 권한');
  expect((await invited.request.get('/api/admin/example-ordered-items')).status()).toBe(403);
  expect((await invited.request.get('/api/admin/audit-logs')).status()).toBe(403);

  // 최고관리자가 그 계정을 중지하면 그 세션은 바로 끝난다
  await page.goto(accountUrl);
  await expect(h1(page, '계정: 배수진')).toBeVisible();
  await openTab(page, '역할과 정지');
  await page.getByRole('button', { name: '계정 정지' }).click();
  const suspend = page.getByRole('dialog', { name: '계정 정지' });
  await suspend.getByLabel('사유').fill('E2E: 시험 계정 정리');
  await suspend.getByRole('button', { name: '계정 정지' }).click();
  await expect(actionStatus(page, /정지/)).toBeInViewport();
  expect((await invited.request.get('/api/admin/auth/me')).status()).toBe(401);

  await invitedContext.close();
});
