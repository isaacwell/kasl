import {
  actionStatus,
  codeIn,
  expect,
  h1,
  latestMail,
  loginAsAdmin,
  main,
  menuLink,
  reauthenticate,
  test,
} from './helpers.ts';
import { PASSWORD, memberLink, openMeTab, result, section, signUp } from './member-helpers.ts';
import { registerLogLeakMarker } from '@isaacwell/kasl/testing/e2e-real';
import { chooseOption } from '../select-helpers.ts';

/*
 * 회원 모듈(kasl-member)을 실제 서버로 본다:
 * 가입 → 메일의 인증 코드 → 로그인 → 내 정보 → 동호회 게시판 → 다른 회원의 신고 → 관리자의 신고 처리 → 탈퇴.
 * 메일은 밖으로 나가지 않고 개발용 메일 수신(mailpit)에서 꺼낸다.
 */

test('가입 → 이메일 확인 → 로그인 → 동호회 게시판 → 신고 → 관리자의 신고 처리 → 탈퇴', async ({
  page,
  browser,
  signedIn,
}) => {
  const stamp = `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
  const authorEmail = `author-${stamp}@example.org`;
  const reporterEmail = `reporter-${stamp}@example.org`;
  const authorName = `글쓴${stamp}`.slice(0, 20);
  const reporterName = `신고${stamp}`.slice(0, 20);
  const title = `동호회 게시글 ${stamp}`;

  // 글쓴 회원: 회원만 보는 글을 쓴다
  const author = await signUp(browser, authorEmail, authorName, { extend: true });
  await author.getByRole('navigation').getByRole('link', { name: '동호회 게시판' }).first().click();
  await expect(h1(author, '동호회 게시판')).toBeVisible();
  await main(author).getByRole('link', { name: '글 쓰기' }).click();
  await expect(h1(author, '글 쓰기')).toBeVisible();
  const write = main(author);
  await write.getByLabel(/^제목( \(필수\))?$/).fill(title);
  await write
    .getByRole('textbox', { name: '내용', exact: true })
    .fill('회원만 보는 글의 내용입니다.');
  await write.getByRole('button', { name: '글 등록' }).click();
  await expect(h1(author, title)).toBeVisible();
  await expect(author.locator('[data-site-member-post]')).toContainText(authorName);
  const postPath = new URL(author.url()).pathname;
  const postId = postPath.split('/').pop() ?? '';

  // 로그인하지 않으면 동호회 게시판은 API도 첫 HTML도 내용을 주지 않는다
  expect((await page.request.get(`/api/member/member-posts/${postId}`)).status()).toBe(401);
  const shell = await page.request.get(postPath);
  expect(shell.status()).toBe(200);
  expect(await shell.text()).not.toContain(title);
  // 소셜 제공자가 돌려보내는 주소는 회원 화면의 라우트에 늘 있지만, 데모에는 등록한 제공자가 없어 404다
  expect((await page.request.get('/member/social/callback/kakao')).status()).toBe(404);

  // 다른 회원: 그 글을 신고한다
  const reporter = await signUp(browser, reporterEmail, reporterName);
  await reporter.goto(postPath);
  await expect(h1(reporter, title)).toBeVisible();
  await main(reporter).getByRole('button', { name: '이 글 신고', exact: true }).click();
  const report = reporter.getByRole('dialog', { name: '이 글 신고하기' });
  await report.getByRole('button', { name: '신고하기' }).click();
  await chooseOption(report.getByRole('combobox'), 'SPAM');
  await report.getByRole('button', { name: '신고하기' }).click();
  await expect(result(reporter)).toContainText('신고를 접수했습니다');
  await report.getByRole('button', { name: '닫기', exact: true }).click();

  // 관리자: 신고 처리에서 임시조치한다
  await loginAsAdmin(page, signedIn);
  // 할 일은 앞의 몇 건만 보인다. 신고 알림이 뒤에 있을 수 있어 모두 편다
  const todo = page.getByRole('region', { name: '할 일', exact: true });
  await expect(todo).toBeVisible();
  const showAll = todo.getByRole('button', { name: /^모두 보기/ });
  if (await showAll.isVisible()) await showAll.click();
  await expect(todo).toContainText('신고');
  await (await menuLink(page, '신고 처리')).click();
  await expect(h1(page, '신고 처리')).toBeVisible();
  await main(page)
    .getByRole('link', { name: `동호회 게시글 ${postId}번` })
    .click();
  await expect(h1(page, `신고: 동호회 게시글 ${postId}번`)).toBeVisible();
  // 신고된 글의 본문을 글자로 미리 본다
  await expect(main(page).getByRole('region', { name: '신고된 글의 내용' })).toContainText(
    '회원만 보는 글의 내용입니다.',
  );
  await main(page).getByRole('button', { name: '조치 입력' }).click();
  const form = page.getByRole('dialog', { name: '조치' });
  await form.getByRole('radio', { name: /^임시조치/ }).check();
  await form.getByRole('textbox', { name: /임시조치 기간/ }).fill('14');
  await form.getByRole('textbox', { name: /처리 사유/ }).fill('E2E: 확인하는 동안 가립니다.');
  await form.getByRole('button', { name: '조치 저장' }).click();
  await expect(actionStatus(page, '임시조치했습니다. 글이 숨김 처리되었습니다.')).toBeInViewport();

  // 가려진 글: 다른 회원에게는 내용 대신 조치한 사실이 보인다
  await reporter.goto(postPath);
  await expect(h1(reporter, '숨김 처리된 게시물입니다')).toBeVisible();
  await expect(reporter.locator('[data-site-member-post-measure]')).toContainText(
    '사이트 운영자가 확인하는 동안 이 게시물이 숨김 처리되었습니다.',
  );
  await expect(main(reporter)).not.toContainText('회원만 보는 글의 내용입니다.');

  // 관리자의 회원 화면: 목록은 이메일을 가리고, 상세는 재인증을 거쳐 열린다
  await (await menuLink(page, '회원 관리')).click();
  await expect(h1(page, '회원 관리')).toBeVisible();
  await expect(main(page)).not.toContainText(authorEmail);
  await main(page).getByRole('link', { name: authorName }).click();
  await reauthenticate(page);
  await expect(main(page)).toContainText(authorEmail);

  await author.goto('/member/me');
  await expect(h1(author, '내 정보')).toBeVisible();

  // 지금과 같은 비밀번호로는 바꿀 수 없다: 까닭이 새 비밀번호 칸에 보인다
  await openMeTab(author, '로그인과 보안');
  const change = section(author, '비밀번호 변경');
  await change.getByRole('button', { name: '새 비밀번호로 변경' }).click();
  await change.getByLabel(/^현재 비밀번호/).fill(PASSWORD);
  await change.getByLabel(/^새 비밀번호 \(/).fill(PASSWORD);
  await change.getByLabel(/^새 비밀번호 확인/).fill(PASSWORD);
  await change.getByRole('button', { name: '비밀번호 변경' }).click();
  await expect(change.getByLabel(/^새 비밀번호 \(/)).toHaveAccessibleDescription(
    /지금 사용하는 비밀번호와 같습니다/,
  );

  // 탈퇴: 글을 모두 지우고 나간다. 탈퇴한 계정으로는 로그인할 수 없다
  await openMeTab(author, '회원 탈퇴');
  const withdraw = section(author, '회원 탈퇴');
  const deleteAll = withdraw.getByRole('radio', { name: '모두 삭제합니다' });
  await expect(deleteAll).toBeVisible();
  // 탈퇴 탭이 보일 때는 그 탭의 구역이 모두 그려져 있다: 불러오는 중이 남아 늦게 온 응답이 폼을 밀 일이 없다
  expect(await main(author).getByRole('status').filter({ hasText: '불러오는 중' }).count()).toBe(0);
  await deleteAll.check();
  // 비밀번호가 틀리면 확인 창이 닫히고 비밀번호 칸에 까닭이 보이며 초점이 간다
  const current = withdraw.getByLabel(/^현재 비밀번호/);
  await current.fill(`${PASSWORD}-wrong`);
  await withdraw.getByRole('button', { name: '탈퇴하기' }).click();
  await author.getByRole('alertdialog').getByRole('button', { name: '탈퇴하기' }).click();
  await expect(author.getByRole('alertdialog')).toHaveCount(0);
  await expect(current).toHaveAccessibleDescription(/현재 비밀번호가 맞지 않습니다/);
  await expect(current).toBeFocused();
  await current.fill(PASSWORD);
  await withdraw.getByRole('button', { name: '탈퇴하기' }).click();
  await author.getByRole('alertdialog').getByRole('button', { name: '탈퇴하기' }).click();
  await expect(author).toHaveURL(/\/$/);
  await expect(memberLink(author)).toHaveText('로그인');
  await memberLink(author).click();
  await main(author)
    .getByLabel(/^이메일/)
    .fill(authorEmail);
  await main(author)
    .getByLabel(/^비밀번호 \(/)
    .fill(PASSWORD);
  await main(author).getByRole('button', { name: '로그인', exact: true }).click();
  await expect(
    main(author).getByRole('alert').filter({ hasText: '로그인하지 못했습니다' }),
  ).toBeVisible();
  // 관리자 목록에서도 사라졌다
  await page.goto(page.url());
  await (await menuLink(page, '회원 관리')).click();
  await expect(h1(page, '회원 관리')).toBeVisible();
  await expect(main(page).getByRole('link', { name: authorName })).toHaveCount(0);

  await author.context().close();
  await reporter.context().close();
});

test('영어 회원 가입: 틀린 인증 코드의 안내와 선택 동의의 이름이 영어다', async ({ page }) => {
  const email = `english-${Date.now().toString(36)}@example.org`;
  await page.goto('/en/member/signup');
  await expect(h1(page, 'Sign up')).toBeVisible();
  await main(page).getByRole('radio', { name: 'I am 14 or older' }).check();
  await main(page).getByRole('button', { name: 'Next' }).click();
  await main(page)
    .getByLabel(/^Email/)
    .fill(email);
  await main(page).getByRole('button', { name: 'Get verification code' }).click();
  await expect(main(page).getByRole('heading', { name: 'Enter verification code' })).toBeFocused();

  // 서버가 만드는 문구: 요청에 화면의 언어가 실려야 영어로 온다
  const right = codeIn(await latestMail(email));
  const code = main(page).getByLabel(/^Verification code/);
  await code.fill(right === '000000' ? '111111' : '000000');
  await main(page).getByRole('button', { name: 'Confirm' }).click();
  await expect(code).toHaveAccessibleDescription(/The verification code is not correct/);

  await code.fill(right);
  await main(page).getByRole('button', { name: 'Confirm' }).click();
  await expect(main(page).getByRole('heading', { name: 'Enter your details' })).toBeFocused();
  await expect(
    main(page).getByRole('checkbox', { name: /Survey request emails to improve the service/ }),
  ).toBeVisible();
});

test('스크립트가 준비되기 전에 입력하고 Enter를 눌러도 비밀번호가 주소와 서버 로그에 남지 않고, 준비되면 그대로 로그인된다', async ({
  page,
  browser,
}) => {
  const stamp = `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
  const email = `early-${stamp}@example.org`;
  const member = await signUp(browser, email, `이른${stamp}`.slice(0, 20));
  await member.context().close();

  const submit = main(page).getByRole('button', { name: '로그인', exact: true });
  const password = main(page).getByLabel(/^비밀번호 \(/);
  let release = () => {};
  const gate = new Promise<void>((resolve) => {
    release = resolve;
  });
  await page.route('**/assets/*.js', async (route) => {
    await gate;
    await route.continue();
  });
  await page.goto('/member/login', { waitUntil: 'commit' });
  await expect(submit).toBeDisabled();
  await main(page)
    .getByLabel(/^이메일/)
    .fill(email);
  await password.fill(PASSWORD);
  await password.press('Enter');
  release();
  await expect(submit).toBeEnabled();
  expect(new URL(page.url()).search).toBe('');
  await password.press('Enter');
  await expect(h1(page, '내 정보')).toBeVisible();

  // 막은 것이 풀려 브라우저가 직접 보낸 경우: 서버가 받지 않고, 값은 본문에만 있다. 서버 로그는 표시 값 검사가 본다
  const stray = `Stray-${stamp}-Password`;
  registerLogLeakMarker(stray);
  const direct = await (await browser.newContext({ locale: 'ko-KR' })).newPage();
  await direct.route('**/assets/*.js', () => undefined);
  await direct.goto('/member/login', { waitUntil: 'commit' });
  await main(direct)
    .getByLabel(/^이메일/)
    .fill(email);
  await main(direct)
    .getByLabel(/^비밀번호 \(/)
    .fill(stray);
  await main(direct)
    .getByRole('button', { name: '로그인', exact: true })
    .evaluate((button) => {
      button.removeAttribute('disabled');
    });
  const answered = direct.waitForResponse((response) => response.request().method() === 'POST');
  await main(direct)
    .getByLabel(/^비밀번호 \(/)
    .press('Enter');
  const answer = await answered;
  // /api 밖은 읽기만 받으므로 본문을 읽기 전에 405로 거부한다
  expect(answer.status()).toBe(405);
  expect(new URL(answer.url()).search).toBe('');
  expect(await answer.headerValue('location')).toBeNull();
  await direct.context().close();
});
