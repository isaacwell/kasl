import { readFileSync } from 'node:fs';
import type { Page } from '@playwright/test';
import {
  actionStatus,
  OUTBOX_WAIT,
  expect,
  h1,
  hydrated,
  codeIn,
  latestMail,
  mailCount,
  linkIn,
  loginAsAdmin,
  openTab,
  main,
  notices,
  reauthenticate,
  test,
  menuLink,
  reauthDialog,
  checkRow,
  openPicker,
  pickFrom,
} from './helpers.ts';
import {
  PASSWORD,
  csrf,
  memberLink,
  memberLogin,
  memberName,
  openMeTab,
  result,
  section,
  sendSignUp,
  signUp,
} from './member-helpers.ts';
import { chooseOption } from '../select-helpers.ts';
import {
  answerQuestions,
  chooseMembers,
  expectSameMail,
  openIncidents,
  previewed,
  recordReport,
  sendNotice,
  startIncident,
  toText,
} from './incident-helpers.ts';

/*
 * 회원 모듈(kasl-member)의 나머지 흐름을 실제 서버로 끝까지 본다:
 * 선택 패스키의 등록·로그인, 메일 링크로 비밀번호를 재설정하면 옛 세션과 패스키가 풀림, 이메일 변경,
 * 신고 조치의 각 종류, 유출 사고의 회원 메일 통지, 제공 대장의 대상 정보주체와 열람. 메일은 개발용 메일 수신(mailpit)에서 꺼낸다.
 * 초대 가입은 가입 방식이 초대인 둘째 구성에서 본다(`alt/member-invite.spec.ts`).
 * 불법촬영물 신고의 심의 요청은 부가통신사업자로 답한 셋째 구성에서 본다(`guarded/report-review.spec.ts`).
 * 소셜 계정의 해제는 데모에 소셜 제공자가 없어 여기서 보지 못한다(백엔드 통합 테스트가 본다).
 */

const NEW_PASSWORD = 'Changed-Good-Password-3';
const liveRegion = (page: Page) => page.locator('[data-kasl-live] [role="status"]');
const stampOf = () => `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
const meStatus = async (page: Page) => (await page.request.get('/api/member/me')).status();

test('패스키 등록·로그인 → 메일 링크로 비밀번호 재설정 → 옛 세션이 끝나고 패스키가 풀린다', async ({
  browser,
}) => {
  test.setTimeout(120_000);
  const { email, nickname } = memberName('reset', stampOf());
  const first = await signUp(browser, email, nickname);
  // 가상 인증기는 켠 뒤에 여는 문서부터 통한다: WebKit(Linux 빌드)에는 가상 인증기를 켜기 전의 문서에 `PublicKeyCredential`이
  // 없어, 이미 열린 화면은 "이 브라우저에서는 패스키를 등록할 수 없습니다"로 그려져 있다. 켠 뒤에 화면을 다시 연다
  await first.context().credentials.install();
  await first.reload();

  // 선택 패스키: 지금 비밀번호를 다시 넣어 등록한다
  await openMeTab(first, '로그인과 보안');
  const passkeys = section(first, '패스키');
  await expect(passkeys).toContainText('등록한 패스키가 없습니다.');
  await passkeys.getByRole('button', { name: '패스키 추가' }).click();
  await passkeys.getByRole('button', { name: '패스키 등록' }).click();
  await passkeys.getByLabel(/^패스키 이름/).fill('집 노트북');
  await passkeys.getByLabel(/^현재 비밀번호/).fill(PASSWORD);
  await passkeys.getByRole('button', { name: '패스키 등록' }).click();
  await expect(liveRegion(first)).toContainText('패스키를 등록했습니다.');
  await expect(passkeys.getByRole('listitem')).toContainText('집 노트북');
  // 본인에게 알림 메일이 간다
  await latestMail(email, /패스키가 등록/, OUTBOX_WAIT);

  // 로그아웃한 뒤 이메일 없이 패스키로 로그인한다
  await main(first).getByRole('button', { name: '로그아웃', exact: true }).click();
  await expect(first).toHaveURL(/\/$/);
  expect(await meStatus(first)).toBe(401);
  await first.goto('/member/login');
  await main(first).getByRole('button', { name: '패스키로 로그인' }).click();
  await expect(h1(first, '내 정보')).toBeVisible();
  await expect(main(first)).toContainText(`${nickname} 님의 회원 정보입니다.`);

  // 다른 기기에서도 비밀번호로 로그인해 둔다(세션이 둘)
  const otherContext = await browser.newContext({ locale: 'ko-KR' });
  const other = await otherContext.newPage();
  await memberLogin(other, email);
  await expect(h1(other, '내 정보')).toBeVisible();

  // 로그인하지 않은 브라우저에서 재설정을 요청하고 메일의 링크로 새 비밀번호를 정한다
  const resetContext = await browser.newContext({ locale: 'ko-KR' });
  const reset = await resetContext.newPage();
  await reset.goto('/member/reset-password');
  await expect(main(reset)).toContainText('이 계정에 등록한 패스키가 모두 해제됩니다');
  // 이 페이지는 프리렌더한 고정 페이지다: 동작이 붙은 뒤에 누른다. 같은 이메일을 다른 컨텍스트에서 입력해 둔 탓에 Firefox의
  // 자동 완성 목록이 버튼 클릭을 가로챌 수 있어 설정(`@isaacwell/kasl-config/playwright`의 `FIREFOX_PREFS`)으로 끈다
  await hydrated(reset);
  await main(reset)
    .getByLabel(/^이메일/)
    .fill(email);
  await main(reset).getByRole('button', { name: '재설정 이메일 받기' }).click();
  await expect(result(reset)).toContainText('가입된 주소라면 재설정 링크를 이메일로 보냈습니다');
  const link = linkIn(await latestMail(email, /재설정/));
  expect(link).toMatch(/^\/member\/reset-password#/);
  await reset.goto(link);
  await expect(h1(reset, '비밀번호 재설정')).toBeVisible();
  await expect.poll(() => new URL(reset.url()).hash).toBe('');
  // 열 때 링크를 확인해 언제까지 사용할 수 있는지 보인다(토큰은 쓰지 않는다)
  await expect(main(reset).locator('[data-kasl-member-reset-until]')).toContainText(
    '까지 사용할 수 있습니다',
  );
  // 규칙을 어긴 비밀번호는 거부하고, 같은 링크로 다시 보낼 수 있다
  const password = main(reset).getByLabel(/^새 비밀번호 \(/);
  await password.fill('short');
  await main(reset).getByRole('button', { name: '비밀번호 변경' }).click();
  await expect(password).toHaveAccessibleDescription(/15/);
  await password.fill(NEW_PASSWORD);
  await main(reset)
    .getByLabel(/^새 비밀번호 확인/)
    .fill(NEW_PASSWORD);
  await main(reset).getByRole('button', { name: '비밀번호 변경' }).click();
  await expect(result(reset)).toContainText('비밀번호를 변경했습니다');

  // 옛 세션이 모두 끝났다
  expect(await meStatus(first)).toBe(401);
  expect(await meStatus(other)).toBe(401);
  // 옛 비밀번호로는 로그인할 수 없고, 패스키도 풀렸다
  await memberLogin(other, email, PASSWORD);
  await expect(
    main(other).getByRole('alert').filter({ hasText: '로그인하지 못했습니다' }),
  ).toBeVisible();
  await first.goto('/member/login');
  await main(first).getByRole('button', { name: '패스키로 로그인' }).click();
  await expect(
    main(first).getByRole('alert').filter({ hasText: '등록하거나 연결해 둔 수단인지 확인하고' }),
  ).toBeVisible();
  // 새 비밀번호로 로그인하면 패스키 목록이 비어 있다
  await memberLogin(reset, email, NEW_PASSWORD);
  await expect(h1(reset, '내 정보')).toBeVisible();
  await openMeTab(reset, '로그인과 보안');
  await expect(section(reset, '패스키')).toContainText('등록한 패스키가 없습니다.');
  // 같은 링크는 다시 쓸 수 없다
  const reused = await reset.request.post('/api/member/auth/password-reset/confirm', {
    data: { token: link.slice(link.indexOf('#') + 1), password: NEW_PASSWORD },
    headers: { 'X-XSRF-TOKEN': await csrf(reset) },
  });
  expect(reused.status()).toBe(404);
  // 이미 쓴 링크를 다시 열면 비밀번호를 적기 전에 알리고 재설정 이메일을 다시 받게 한다
  await reset.goto('/');
  await reset.goto(link);
  await expect(main(reset).getByRole('alert')).toContainText(
    '기한이 지났거나 이미 사용한 링크입니다',
  );
  await expect(main(reset).getByLabel(/^새 비밀번호/)).toHaveCount(0);
  await expect(main(reset).getByRole('link', { name: '재설정 이메일 다시 받기' })).toBeVisible();

  await first.context().close();
  await otherContext.close();
  await resetContext.close();
});

test('이메일 변경: 새 주소로 간 인증 코드를 같은 화면에 넣어야 바뀌고, 세션이 끝나 새 이메일로 다시 로그인한다', async ({
  browser,
}) => {
  const { email, nickname } = memberName('mail', stampOf());
  const newEmail = `new-${email}`;
  const page = await signUp(browser, email, nickname);

  await openMeTab(page, '로그인과 보안');
  const change = section(page, '이메일 변경');
  await change.getByRole('button', { name: '새 이메일 주소로 변경' }).click();
  await change.getByLabel(/^새 이메일/).fill(newEmail);
  await change.getByLabel(/^현재 비밀번호/).fill('Wrong-Password-000');
  await change.getByRole('button', { name: '인증 코드 받기' }).click();
  await expect(change.getByLabel(/^현재 비밀번호/)).toHaveAccessibleDescription(
    /현재 비밀번호가 맞지 않습니다\./,
  );
  await change.getByLabel(/^현재 비밀번호/).fill(PASSWORD);
  await change.getByRole('button', { name: '인증 코드 받기' }).click();
  await expect(change.getByRole('heading', { name: '새 이메일의 인증 코드 입력' })).toBeFocused();
  // 코드를 넣기 전에는 바뀌지 않는다
  expect(
    ((await (await page.request.get('/api/member/me')).json()) as { email: string }).email,
  ).toBe(email);
  // [시간 연장]은 같은 코드의 기한을 서버에서 늘린다(메일을 다시 보내지 않는다)
  await change.getByRole('button', { name: '시간 연장' }).click();
  await expect(page.locator('[data-kasl-live]')).toContainText('시간을 연장했습니다.');

  await change.getByLabel(/^인증 코드/).fill(codeIn(await latestMail(newEmail)));
  await change.getByRole('button', { name: '이메일 변경' }).click();
  // 로그인 화면으로 옮기고, 새 이메일로 다시 로그인하라는 안내를 낭독기만이 아니라 화면에도 보인다
  await expect(h1(page, '로그인')).toBeVisible();
  await expect(page.locator('[data-kasl-navigation-notice]')).toContainText(
    '새 이메일로 다시 로그인해 주세요',
  );
  await expect(memberLink(page)).toHaveText('로그인');
  // 그 회원의 세션이 모두 끝난다
  expect(await meStatus(page)).toBe(401);

  // 옛 주소로는 로그인할 수 없고 새 주소로 로그인한다
  await memberLogin(page, email);
  await expect(
    main(page).getByRole('alert').filter({ hasText: '로그인하지 못했습니다' }),
  ).toBeVisible();
  await memberLogin(page, newEmail);
  await expect(h1(page, '내 정보')).toBeVisible();
  await expect(section(page, '기본 정보')).toContainText(newEmail);
  await expect(memberLink(page)).toHaveText('내 정보');

  await page.context().close();
});

/** 동호회 게시판에 글을 하나 쓰고 그 글의 주소와 번호를 돌려준다 */
async function writePost(author: Page, title: string, body: string) {
  await author.goto('/member-posts/new');
  await expect(h1(author, '글 쓰기')).toBeVisible();
  const write = main(author);
  await write.getByLabel(/^제목( \(필수\))?$/).fill(title);
  await write.getByRole('textbox', { name: '내용', exact: true }).fill(body);
  await write.getByRole('button', { name: '글 등록' }).click();
  await expect(h1(author, title)).toBeVisible();
  const path = new URL(author.url()).pathname;
  return { path, id: path.split('/').pop() ?? '' };
}

/** 그 글을 신고한다 */
async function report(reporter: Page, path: string, title: string, reason: string): Promise<void> {
  await reporter.goto(path);
  await expect(h1(reporter, title)).toBeVisible();
  await main(reporter).getByRole('button', { name: '이 글 신고', exact: true }).click();
  const form = reporter.getByRole('dialog', { name: '이 글 신고하기' });
  await form.getByRole('button', { name: '신고하기' }).click();
  await chooseOption(form.getByRole('combobox'), reason);
  if (reason === 'ILLEGAL_FILMING') {
    // 세부 사유를 하나 이상 고른다. 접수하면 정식 신고서를 이어서 받는데, 남기지 않고 닫는다
    await form.getByRole('checkbox', { name: /^허위영상물: 얼굴/ }).check();
  }
  await form.getByRole('button', { name: '신고하기' }).click();
  await expect(result(reporter)).toContainText('신고를 접수했습니다');
  if (reason === 'ILLEGAL_FILMING') {
    await form.getByRole('button', { name: '남기지 않고 닫기' }).click();
  } else {
    await form.getByRole('button', { name: '닫기', exact: true }).click();
  }
  await expect(form).toHaveCount(0);
}

/** 관리자가 그 글의 신고(여럿이면 가장 최근 것)를 열어 조치한다 */
async function handle(admin: Page, postId: string, action: RegExp, note: string): Promise<void> {
  await (await menuLink(admin, '신고 처리')).click();
  await expect(h1(admin, '신고 처리')).toBeVisible();
  await main(admin)
    .getByRole('link', { name: `동호회 게시글 ${postId}번` })
    .first()
    .click();
  await expect(h1(admin, `신고: 동호회 게시글 ${postId}번`)).toBeVisible();
  await main(admin).getByRole('button', { name: '조치 입력' }).click();
  const form = admin.getByRole('dialog', { name: '조치' });
  await form.getByRole('radio', { name: action }).check();
  // 불법촬영물 사유의 글을 풀 때는 직접 확인했다는 체크가 필요하다
  const confirm = form.getByRole('checkbox', { name: /불법촬영물이 아니라고 판단했습니다/ });
  if ((await confirm.count()) > 0) await confirm.check();
  await form.getByRole('textbox', { name: /처리 사유/ }).fill(note);
  await form.getByRole('button', { name: '조치 저장' }).click();
}

/** 글이 지워지는 조치는 되돌릴 수 없어 확인을 거친다 */
async function confirmRemoval(admin: Page): Promise<void> {
  const confirm = admin.getByRole('alertdialog', { name: '게시물 삭제' });
  await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
  await confirm.getByRole('button', { name: '게시물 삭제' }).click();
}

test('다른 회원의 닉네임으로 가입하면 닉네임 칸에 오류가 보이고, 닉네임만 고쳐 다시 내면 가입된다', async ({
  browser,
}) => {
  test.setTimeout(120_000);
  const stamp = stampOf();
  const first = memberName('twin', stamp);
  const second = memberName('late', stamp);
  const owner = await signUp(browser, first.email, first.nickname);

  const page = await sendSignUp(browser, second.email, first.nickname.toUpperCase());
  const nickname = main(page).getByLabel(/^닉네임/);
  await expect(nickname).toBeFocused();
  await expect(nickname).toHaveAttribute('aria-invalid', 'true');
  await expect(main(page)).toContainText('다른 회원이 이미 사용하고 있는 닉네임입니다.');
  await nickname.fill(second.nickname);
  await main(page).getByRole('button', { name: '가입하기' }).click();
  await expect(result(page)).toContainText('가입했습니다. 이제 로그인할 수 있습니다.');

  await owner.context().close();
  await page.context().close();
});

test('불법촬영물로 신고하면 새로 고치지 않아도 대화상자 뒤의 댓글과 글이 가려지고, 닫으면 초점이 화면 안에 남는다', async ({
  browser,
}) => {
  test.setTimeout(120_000);
  const stamp = stampOf();
  const authorName = memberName('hidew', stamp);
  const reporterName = memberName('hider', stamp);
  const author = await signUp(browser, authorName.email, authorName.nickname);
  const reporter = await signUp(browser, reporterName.email, reporterName.nickname);
  const title = `바로 가려질 글 ${stamp}`;
  const post = await writePost(author, title, '회원만 보는 글의 내용입니다.');
  const comment = `바로 가려질 댓글 ${stamp}`;
  const write = author.locator('form[data-kasl-comment-form="new"]');
  await write.getByRole('textbox', { name: /^댓글 \(/ }).fill(comment);
  await write.getByRole('button', { name: '등록' }).click();
  await expect(author.locator('article').filter({ hasText: comment })).toBeFocused();

  await reporter.goto(post.path);
  await expect(h1(reporter, title)).toBeVisible();
  const reportIllegal = async (dialogName: string) => {
    const form = reporter.getByRole('dialog', { name: dialogName });
    await chooseOption(form.getByRole('combobox'), 'ILLEGAL_FILMING');
    await form.getByRole('checkbox', { name: /^허위영상물: 얼굴/ }).check();
    await form.getByRole('button', { name: '신고하기' }).click();
    await expect(result(reporter)).toContainText('신고를 접수했습니다');
    return form;
  };

  // 댓글: 대화상자가 열린 채로 뒤의 댓글이 자리 문구로 바뀐다
  await reporter.getByRole('button', { name: `${authorName.nickname}의 댓글 신고` }).click();
  const commentForm = await reportIllegal(`${authorName.nickname}의 댓글 신고`);
  const placeholder = reporter.getByText('사이트 운영자가 확인하는 동안 숨김 처리된 댓글입니다.', {
    exact: true,
  });
  await expect(placeholder).toBeVisible();
  await expect(reporter.getByText(comment)).toHaveCount(0);
  await commentForm.getByRole('button', { name: '남기지 않고 닫기' }).click();
  await expect(placeholder).toBeFocused();

  // 글: 신고 버튼도 사라지므로 닫으면 새 제목으로 초점이 간다
  await main(reporter).getByRole('button', { name: '이 글 신고', exact: true }).click();
  const postForm = await reportIllegal('이 글 신고하기');
  await expect(reporter.locator('[data-site-member-post-measure]')).toBeVisible();
  await expect(postForm).toBeVisible();
  await postForm.getByRole('button', { name: '남기지 않고 닫기' }).click();
  await expect(h1(reporter, '숨김 처리된 게시물입니다')).toBeFocused();

  // 문장은 보는 사람에게 맞추고, 둘 다 누가, 왜 가렸는지를 적지 않는다
  await author.goto(post.path);
  await expect(h1(author, '숨김 처리된 게시물입니다')).toBeVisible();
  await expect(main(reporter)).toContainText(
    '사이트 운영자가 확인하는 동안 이 게시물이 숨김 처리되었습니다.',
  );
  await expect(main(author)).toContainText(
    '사이트 운영자가 확인하는 동안 다른 사람이 이 게시물을 볼 수 없게 숨김 처리되었습니다.',
  );
  for (const page of [reporter, author]) {
    await expect(main(page)).not.toContainText('관리자가');
    await expect(main(page)).not.toContainText('권리침해');
    await expect(page.locator('[data-site-member-post-measure]')).not.toContainText('신고');
  }

  await author.context().close();
  await reporter.context().close();
});

test('신고 조치의 종류: 조치하지 않음 · 삭제 · 바로 차단된 글의 차단 해제', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const stamp = stampOf();
  const authorName = memberName('writer', stamp);
  const reporterName = memberName('watch', stamp);
  const author = await signUp(browser, authorName.email, authorName.nickname);
  const reporter = await signUp(browser, reporterName.email, reporterName.nickname);
  const body = '회원만 보는 글의 내용입니다.';
  const kept = await writePost(author, `그대로 둘 글 ${stamp}`, body);
  const removed = await writePost(author, `지울 글 ${stamp}`, body);
  const restored = await writePost(author, `풀어 줄 글 ${stamp}`, body);

  await report(reporter, kept.path, `그대로 둘 글 ${stamp}`, 'ABUSE');
  await report(reporter, removed.path, `지울 글 ${stamp}`, 'SPAM');
  // 불법촬영물 신고는 접수하면서 그 글이 바로 가려진다
  await report(reporter, restored.path, `풀어 줄 글 ${stamp}`, 'ILLEGAL_FILMING');
  await author.goto(restored.path);
  await expect(author.locator('[data-site-member-post-measure]')).toBeVisible();
  await expect(main(author)).not.toContainText(body);

  await loginAsAdmin(page, signedIn);

  // 조치하지 않음: 글이 그대로 보인다
  await handle(page, kept.id, /^조치하지 않음/, 'E2E: 문제없는 글입니다.');
  await expect(actionStatus(page, '조치하지 않는 것으로 처리했습니다.')).toBeInViewport();
  await expect(main(page)).toContainText('처리가 끝난 신고입니다.');
  await reporter.goto(kept.path);
  await expect(main(reporter)).toContainText(body);

  // 삭제: 글의 내용이 사라지고 조치한 사실이 보인다
  await handle(page, removed.id, /^삭제/, 'E2E: 광고 글이라 지웁니다.');
  await confirmRemoval(page);
  await expect(actionStatus(page, '게시물을 삭제했습니다.')).toBeInViewport();
  await reporter.goto(removed.path);
  await expect(reporter.locator('[data-site-member-post-measure]')).toBeVisible();
  await expect(main(reporter)).not.toContainText(body);

  // 불법촬영물 등 신고의 글은 본문을 접어 두고 [내용 보기]를 눌러야 연다
  await (await menuLink(page, '신고 처리')).click();
  await main(page)
    .getByRole('link', { name: `동호회 게시글 ${restored.id}번` })
    .click();
  const preview = main(page).getByRole('region', { name: '신고된 글의 내용' });
  const show = preview.getByRole('button', { name: '내용 보기' });
  await expect(show).toHaveAttribute('aria-expanded', 'false');
  await expect(preview).not.toContainText(body);
  await show.click();
  await expect(show).toHaveAttribute('aria-expanded', 'true');
  await expect(preview).toContainText(body);

  // 차단 해제: 바로 차단됐던 글이 다시 보인다
  await handle(page, restored.id, /^숨김 처리 해제/, 'E2E: 확인해 보니 해당하지 않습니다.');
  await expect(actionStatus(page, '해제했습니다. 글이 다시 표시됩니다.')).toBeInViewport();
  await reporter.goto(restored.path);
  await expect(main(reporter)).toContainText(body);
  await expect(reporter.locator('[data-site-member-post-measure]')).toHaveCount(0);

  // 목록에서 상태로 거른다
  await (await menuLink(page, '신고 처리')).click();
  const list = page.getByRole('table', { name: /신고 목록/ });
  await expect(
    list.getByRole('row').filter({ hasText: `동호회 게시글 ${removed.id}번` }),
  ).toContainText('삭제함');
  await expect(
    list.getByRole('row').filter({ hasText: `동호회 게시글 ${restored.id}번` }),
  ).toContainText('숨김 처리 해제함');

  await author.context().close();
  await reporter.context().close();
});

test('스팸으로 신고된 글을 불법촬영물등으로 표시해 지우면 신고 기록 다운로드에 "처리 중 확인"으로 들어간다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(150_000);
  const stamp = stampOf();
  const authorName = memberName('markw', stamp);
  const reporterName = memberName('markr', stamp);
  const author = await signUp(browser, authorName.email, authorName.nickname);
  const reporter = await signUp(browser, reporterName.email, reporterName.nickname);
  const body = '회원만 보는 글의 내용입니다.';
  const post = await writePost(author, `표시할 글 ${stamp}`, body);
  await report(reporter, post.path, `표시할 글 ${stamp}`, 'SPAM');

  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '신고 처리')).click();
  await main(page)
    .getByRole('link', { name: `동호회 게시글 ${post.id}번` })
    .click();
  await expect(h1(page, `신고: 동호회 게시글 ${post.id}번`)).toBeVisible();
  await main(page).getByRole('button', { name: '조치 입력' }).click();
  const form = page.getByRole('dialog', { name: '조치' });
  await form.getByRole('radio', { name: /^삭제/ }).check();
  await form.getByRole('checkbox', { name: /이 글은 불법촬영물등입니다/ }).check();
  const mark = form.getByRole('group', { name: '불법촬영물등으로 표시' });
  await expect(mark).toContainText('표시는 되돌릴 수 없습니다.');
  await mark.getByRole('checkbox', { name: /^허위영상물: 얼굴/ }).check();
  await form
    .getByRole('textbox', { name: /처리 사유/ })
    .fill('E2E: 직접 확인해 보니 불법촬영물등입니다.');
  await form.getByRole('button', { name: '조치 저장' }).click();
  await confirmRemoval(page);
  await expect(actionStatus(page, '게시물을 삭제했습니다.')).toBeInViewport();
  // 접수 사유는 그대로이고, 처리 중 확인한 사실을 글자로 보인다
  await expect(main(page)).toContainText('접수 사유');
  await expect(main(page)).toContainText('처리 중 불법촬영물등으로 확인함');
  await reporter.goto(post.path);
  await expect(main(reporter)).not.toContainText(body);

  // 신고 기록 다운로드: 오늘 접수한 신고가 기본 기간에 든다
  await (await menuLink(page, '신고 처리')).click();
  await expect(h1(page, '신고 처리')).toBeVisible();
  const download = page.waitForEvent('download');
  await main(page).getByRole('button', { name: '신고 기록 다운로드' }).click();
  const dialog = page.getByRole('dialog', { name: '신고 기록 다운로드' });
  await dialog.getByLabel('사유').fill('E2E: 처리 중 확인한 신고의 기록 확인');
  await dialog.getByRole('button', { name: '신고 기록 다운로드' }).click();
  // 재인증한 지 오래됐으면 다운로드 전에 묻는다
  const first = await Promise.race([
    download.then(() => 'download' as const),
    reauthDialog(page)
      .waitFor()
      .then(() => 'reauth' as const),
  ]);
  if (first === 'reauth') await reauthenticate(page);
  const file = await download;
  const saved = test.info().outputPath(file.suggestedFilename());
  await file.saveAs(saved);
  const line = readFileSync(saved, 'utf8')
    .split('\r\n')
    .find((row) => row.includes(`"광고·도배"`) && row.includes('E2E: 직접 확인해 보니'));
  expect(line ?? '').toMatch(/^"처리 중 확인",/);

  await author.context().close();
  await reporter.context().close();
});

test('불법촬영물 정식 신고 → 정식 신고서 보기(재인증) → 직접 확인해 삭제, 신고인에게 결과 메일 (심의를 요청하지 않는 사이트)', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(150_000);
  const stamp = stampOf();
  const authorName = memberName('filmw', stamp);
  const reporterName = memberName('filmr', stamp);
  const author = await signUp(browser, authorName.email, authorName.nickname);
  const reporter = await signUp(browser, reporterName.email, reporterName.nickname);
  const body = '회원만 보는 글의 내용입니다.';
  const post = await writePost(author, `직접 확인할 글 ${stamp}`, body);
  // 정식 신고서에 적는 테스트용 값(실제 사람의 것이 아니다)
  const formalName = `시험신고인${stamp}`;
  const formalEmail = `formal-${stamp}@example.org`;

  // 1단계: 세부 사유를 골라 신고하면 바로 가려진다. 2단계: 같은 대화상자에서 정식 신고서를 낸다
  await reporter.goto(post.path);
  await main(reporter).getByRole('button', { name: '이 글 신고', exact: true }).click();
  const form = reporter.getByRole('dialog', { name: '이 글 신고하기' });
  await form.getByRole('button', { name: '신고하기' }).click();
  await chooseOption(form.getByRole('combobox'), 'ILLEGAL_FILMING');
  await form
    .getByRole('checkbox', {
      name: /^불법촬영물: 성적 욕망이나 수치심을 일으킬 수 있는 몸을 찍히는/,
    })
    .check();
  await form.getByRole('button', { name: '신고하기' }).click();
  await expect(result(reporter)).toContainText('신고하신 글을 숨김 처리해 둘 수 있습니다');
  // 이 사이트는 부가통신사업자가 아니라 신고서의 정보를 위원회에 보내지 않는다. 피해자는 위원회에 직접 신청할 수 있다
  await expect(form).toContainText(
    '이 신고서의 정보는 방송미디어통신심의위원회에 보내지 않습니다.',
  );
  await expect(form).not.toContainText('위원회에 전달될 수 있습니다');
  await expect(form.getByRole('link', { name: /^디지털성범죄정보 심의신청 안내/ })).toHaveAttribute(
    'href',
    'https://report.kocsc.or.kr/guide/digitalSexualAssault',
  );
  await form.getByLabel(/^성명/).fill(formalName);
  await form.getByLabel(/^휴대폰 번호/).fill('010-0000-0000');
  await form.getByLabel(/^이메일/).fill(formalEmail);
  await form.getByRole('checkbox', { name: /수집·이용에 동의합니다/ }).check();
  await form.getByRole('button', { name: '정식 신고서 제출' }).click();
  await expect(result(reporter)).toContainText('정식 신고서를 받았습니다');
  await form.getByRole('button', { name: '닫기', exact: true }).click();
  await latestMail(formalEmail, /신고·삭제요청을 받았습니다/, OUTBOX_WAIT);

  // 관리자: 정식 신고서는 재인증한 뒤에 보인다
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '신고 처리')).click();
  await main(page)
    .getByRole('link', { name: `동호회 게시글 ${post.id}번` })
    .click();
  await expect(h1(page, `신고: 동호회 게시글 ${post.id}번`)).toBeVisible();
  await expect(main(page)).toContainText('신고인 정보가 없다는 것은 해제 사유가 아닙니다');
  await main(page).getByRole('button', { name: '정식 신고서 보기' }).click();
  await reauthenticate(page);
  await expect(main(page)).toContainText(formalName);

  // 심의 요청은 없다: 직접 확인해 삭제하거나 해제한다
  await expect(main(page).getByRole('region', { name: '조치' })).toContainText(
    '글을 직접 확인해 불법촬영물등이면 바로 삭제합니다.',
  );
  await expect(main(page).getByRole('region', { name: '조치' })).not.toContainText('심의');
  await main(page).getByRole('button', { name: '조치 입력' }).click();
  const actions = page.getByRole('dialog', { name: '조치' });
  await expect(actions.getByRole('radio')).toHaveCount(2);
  await expect(actions).not.toContainText('심의');
  await actions.getByRole('radio', { name: /^삭제/ }).check();
  await actions.getByRole('textbox', { name: /처리 사유/ }).fill('E2E: 직접 확인해 삭제함');
  await actions.getByRole('button', { name: '조치 저장' }).click();
  await confirmRemoval(page);
  await expect(actionStatus(page, '게시물을 삭제했습니다.')).toBeInViewport();
  await reporter.goto(post.path);
  await expect(reporter.locator('[data-site-member-post-measure]')).toBeVisible();
  await expect(main(reporter)).not.toContainText(body);
  await latestMail(formalEmail, /신고하신 .*삭제되었습니다/, OUTBOX_WAIT);
  await expect(main(page).getByRole('region', { name: '처리 기록' })).toContainText(
    'E2E: 직접 확인해 삭제함',
  );

  await author.context().close();
  await reporter.context().close();
});

test('다시 공개한 글이 또 불법촬영물로 신고되면 바로 가리지 않고, 관리자가 판단할 때까지 가려 둔 뒤 정한다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(150_000);
  const stamp = stampOf();
  const authorName = memberName('holdw', stamp);
  const firstName = memberName('holda', stamp);
  const secondName = memberName('holdb', stamp);
  const author = await signUp(browser, authorName.email, authorName.nickname);
  const first = await signUp(browser, firstName.email, firstName.nickname);
  const second = await signUp(browser, secondName.email, secondName.nickname);
  const title = `다시 신고될 글 ${stamp}`;
  const body = '다시 신고된 글의 내용입니다.';
  const post = await writePost(author, title, body);

  await report(first, post.path, title, 'ILLEGAL_FILMING');
  await loginAsAdmin(page, signedIn);
  await handle(page, post.id, /^숨김 처리 해제/, 'E2E: 확인해 다시 공개함');
  await expect(actionStatus(page, '해제했습니다. 글이 다시 표시됩니다.')).toBeInViewport();

  // 사람이 판단한 글은 다시 신고돼도 바로 가리지 않는다: 관리자가 먼저 가려 두고 확인할 수 있다
  await report(second, post.path, title, 'ILLEGAL_FILMING');
  await author.goto(post.path);
  await expect(main(author)).toContainText(body);
  // 앞에서 본 목록이 잠깐 남아 있다: 새 신고까지 두 건이 보인 뒤에 연다
  await (await menuLink(page, '신고 처리')).click();
  await expect(main(page).getByRole('link', { name: `동호회 게시글 ${post.id}번` })).toHaveCount(2);
  await handle(page, post.id, /^판단할 때까지 숨김 처리/, 'E2E: 확인하는 동안 가려 둠');
  await expect(actionStatus(page, '글을 숨김 처리했습니다.')).toBeInViewport();
  await author.goto(post.path);
  await expect(author.locator('[data-site-member-post-measure]')).toBeVisible();
  await expect(main(author)).not.toContainText(body);

  // 가려 둔 신고는 처리 중이다: 확인한 뒤 삭제하거나 해제한다
  await main(page).getByRole('button', { name: '조치 입력' }).click();
  const actions = page.getByRole('dialog', { name: '조치' });
  await expect(actions.getByRole('radio', { name: /^판단할 때까지 숨김 처리/ })).toHaveCount(0);
  await expect(actions.getByRole('radio', { name: /^숨김 처리 해제/ })).toHaveCount(1);
  await actions.getByRole('button', { name: '취소' }).click();
  await expect(actions).toHaveCount(0);
  await handle(page, post.id, /^삭제/, 'E2E: 확인해 삭제함');
  await confirmRemoval(page);
  await expect(actionStatus(page, '게시물을 삭제했습니다.')).toBeInViewport();
  await expect(main(page).getByRole('table', { name: /처리 이력/ })).toContainText(
    'E2E: 확인하는 동안 가려 둠',
  );

  for (const visitor of [author, first, second]) await visitor.context().close();
});

test('유출 사고: 사고를 열고 통지문을 작성해 회원 메일 경로로 고른 회원에게 알리면 그 회원의 메일함에 통지가 오고 사고의 통지 목록에 남으며, 조치를 적고 종결한다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const stamp = stampOf();
  const target = memberName('notice', stamp);
  const bystander = memberName('other', stamp);
  const member = await signUp(browser, target.email, target.nickname);
  const another = await signUp(browser, bystander.email, bystander.nickname);
  const title = `E2E 회원 메일 오발송 ${stamp}`;
  const receipt = `접수번호 E2E-${stamp}`;

  // 사고 열기: 최고관리자 전용 기능이고 재인증을 거친다. 두 시간 전에 알고 한 시간 전에 신고했다.
  // 신고를 "아직 안 함"으로 두면 대시보드에 신고 기한 알림이 남아 같은 서버의 다른 테스트가 보는 대시보드를 바꾸므로 바로 적는다.
  // 통지 기한(72시간)도 멀어 통지 기한 알림은 뜨지 않는다
  await loginAsAdmin(page, signedIn);
  await openIncidents(page);
  await reauthenticate(page);
  await expect(h1(page, '유출 사고 대응')).toBeVisible();
  await startIncident(page, { title, kind: '유출 가능성' });
  await recordReport(page, receipt);

  // 통지문을 먼저 작성한다. 아는 것만 답하면 나머지는 확인하지 못했다고 적힌다
  await main(page).getByRole('link', { name: '통지문 작성' }).click();
  await answerQuestions(page, { items: ['이메일 주소'] });
  await toText(page);
  await main(page).getByRole('button', { name: '저장하고 사고로 돌아가기' }).click();
  await expect(h1(page, title)).toBeVisible();

  // 회원 메일 경로 (회원 모듈의 `member-mail`): 회원을 찾아 고른다(정보주체 찾기 부품)
  await chooseMembers(page, [target]);
  const seen = await previewed(page);
  expect(seen.subject).toContain('유출 가능성');
  expect(seen.text).toContain('이메일 주소');

  // 확인 칸을 체크해야 나간다. 확인 창의 글은 화면에서 본 글과 같다
  await main(page).getByRole('button', { name: '통지 보내기' }).click();
  const confirm = page.getByRole('alertdialog', { name: '유출 가능성 통지 보내기' });
  await expect(confirm).toContainText('회원 1명에게 유출 가능성 통지의 이메일을 전송합니다.');
  await expect(confirm.locator('[data-kasl-mail-body]')).toHaveText(seen.text);
  await confirm.getByRole('button', { name: '취소' }).click();
  await sendNotice(page, title, 1);

  // 그 회원에게 본 그대로 왔다
  await expectSameMail(target.email, seen);

  // 발송 기록: 사고의 통지 목록에 경로와 받은 사람 수, 보낸 글이 남는다
  const sent = main(page).getByRole('region', { name: '통지', exact: true });
  const rows = sent.locator('tbody tr');
  await expect(rows).toHaveCount(1);
  await expect(rows.first()).toContainText('회원에게 이메일');
  await expect(rows.first()).toContainText('1명');
  // 전송이 모두 끝난 뒤에도 고르지 않은 회원에게는 가지 않았다
  await expect(async () => {
    await page.reload();
    await expect(rows.first()).toContainText('전송됨 1통', { timeout: 2_000 });
  }).toPass({ timeout: 20_000 });
  expect(await mailCount(bystander.email, /유출/)).toBe(0);
  await rows.first().getByText('알린 글 보기').click();
  await expect(rows.first()).toContainText(seen.subject);
  await expect(rows.first()).toContainText('이메일 주소');

  // 통지와 신고를 마쳤으니 한 조치를 적고 종결한다. 종결한 사고에는 통지를 더하거나 고칠 수 없고 기록만 남는다
  const close = main(page).getByRole('region', { name: '종결', exact: true });
  await close.getByRole('button', { name: '사고 종결' }).click();
  const closing = page.getByRole('alertdialog', { name: '사고 종결' });
  const mitigation = `잘못 보낸 메일의 삭제를 요청함 (${stamp})`;
  await closing.getByRole('textbox', { name: /^피해 최소화 조치 내역/ }).fill(mitigation);
  // 유출 가능성만 알리고 결과를 알리지 않았으므로 확인해야 종결된다
  const told = closing.getByRole('checkbox', { name: /모두에게 결과를 알렸거나/ });
  await closing.getByRole('button', { name: '종결', exact: true }).click();
  await expect(told).toBeFocused();
  await told.check();
  await closing.getByRole('button', { name: '종결', exact: true }).click();
  await expect(notices(page)).toContainText('사고를 종결했습니다.');
  await page.reload();
  await expect(h1(page, title)).toBeVisible();
  await expect(close).toContainText(mitigation);
  await expect(close).toContainText('종결 일시');
  await expect(rows).toHaveCount(1);
  await expect(main(page).getByRole('link', { name: '회원에게 이메일' })).toHaveCount(0);

  await member.context().close();
  await another.context().close();
});

test('제공 대장: 회원을 찾아 고른 목적 외 이용과 기록 밖의 사람을 적으면 그 회원의 열람 요구와 내 정보에 "추가로 이용한 목적"으로 보이고, 결정 때 원본 명단을 확인한다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const stamp = stampOf();
  const target = memberName('ledger', stamp);
  const member = await signUp(browser, target.email, target.nickname);
  const recipient = `시험시 보건소 ${stamp}`;
  const today = new Date(Date.now() + 9 * 60 * 60 * 1000).toISOString().slice(0, 10);

  // 대장에 목적 외 이용을 적는다: 대상 정보주체 둘(찾아 고른 회원, 사이트 기록 밖의 사람)
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '제공 기록·대장')).click();
  await reauthenticate(page);
  await expect(h1(page, '제공 기록·대장')).toBeVisible();
  await main(page).getByRole('link', { name: '제공 기록 등록' }).click();
  await expect(h1(page, '제공 기록 등록')).toBeVisible();
  const form = main(page);
  await form.getByRole('radio', { name: '그 밖의 목적 외 이용·제공' }).check();
  await form.getByRole('radio', { name: '목적 외 이용', exact: true }).check();
  await form.getByRole('radio', { name: '제공(이용)함' }).check();
  await form.getByRole('textbox', { name: /이용 부서·제공받는 기관/ }).fill(recipient);
  await form.getByRole('textbox', { name: /^목적/ }).fill('감염병 역학조사');
  await form.getByRole('radio', { name: /제10호/ }).check();
  await form.getByRole('textbox', { name: /항목과 범위/ }).fill('연락처');
  await form.getByLabel(/제공\(이용\)한 날/).fill(today);
  await form.getByRole('textbox', { name: /제한·안전 조치/ }).fill('역학조사 목적 외 이용 금지');
  await form.getByRole('button', { name: '대상 정보주체 추가' }).click();
  const picked = form.getByRole('group', { name: '대상 정보주체 1', exact: true });
  await picked.getByRole('radio', { name: /^선택한 사람/ }).check();
  // 데모는 회원·폼 제출·비회원 댓글 종류가 있어 종류를 고른다
  await picked.getByRole('combobox', { name: /^정보주체 종류/ }).click();
  await page.getByRole('option', { name: '회원', exact: true }).click();
  await pickFrom(page, picked, '회원 찾기', target.email, `${target.nickname} 선택`);
  await form.getByRole('button', { name: '대상 정보주체 추가' }).click();
  const unlisted = form.getByRole('group', { name: '대상 정보주체 2', exact: true });
  await unlisted.getByRole('radio', { name: /^사이트 기록 밖의 사람/ }).check();
  await unlisted.getByRole('textbox', { name: /^누구인지/ }).fill(`행사 현장 참가자 ${stamp}`);
  await unlisted.getByRole('textbox', { name: /^원본 명단이 있는 곳/ }).fill('총무팀 문서함');
  await form.getByRole('radio', { name: '표시' }).check();
  await form.getByRole('textbox', { name: /선택한 사유/ }).fill('공중위생을 위한 이용');
  await form.getByRole('button', { name: '대장에 기록' }).click();
  await expect(notices(page)).toContainText('을 대장에 기록했습니다.');
  await expect(
    main(page)
      .getByRole('region', { name: '대상 정보주체 1: 선택한 사람' })
      .locator('[data-kasl-data-subject-name]'),
  ).toHaveText(new RegExp(`^${target.nickname} \\(회원 \\d+번\\)$`));

  // 그 회원의 열람 요구: 회원 기록을 찾아 고르면 "추가로 이용한 목적"에 보이고, 기록 밖 제공은 원본 확인을 받는다
  await (await menuLink(page, '정보주체 요구')).click();
  await expect(h1(page, '정보주체 요구')).toBeVisible();
  await main(page).getByRole('link', { name: '요구 접수' }).click();
  await expect(h1(page, '요구 접수')).toBeVisible();
  const intake = main(page);
  await intake.getByLabel(/^받은 날/).fill(today);
  await intake.getByRole('radio', { name: '이메일' }).check();
  await intake.getByRole('checkbox', { name: '열람(제35조)' }).check();
  await intake.getByRole('radio', { name: '본인' }).check();
  await intake.getByRole('textbox', { name: /무엇을 요구했는지/ }).fill('제공 현황의 열람');
  const subjects = intake.getByRole('group', { name: '이 요구의 정보주체 기록', exact: true });
  // 종류는 회원이 먼저다: 바꾸지 않고 찾는다
  const finder = await openPicker(page, subjects, '정보주체 찾기');
  await expect(finder.getByRole('combobox', { name: '찾을 종류' })).toContainText('회원');
  await checkRow(finder, target.email, `${target.nickname} 선택`);
  await finder.getByRole('button', { name: '선택', exact: true }).click();
  await intake.getByRole('textbox', { name: /^이름/ }).fill('시험 요청인');
  await intake.getByRole('textbox', { name: /^연락처/ }).fill(target.email);
  await intake.getByRole('button', { name: '접수' }).click();
  await expect(notices(page)).toContainText('요구를 접수했습니다.');
  const current = main(page).getByRole('region', { name: '제3자 제공 현황', exact: true });
  await expect(current.locator('[data-kasl-privacy-request-provisions]')).toContainText(recipient);

  await main(page)
    .getByRole('textbox', { name: /본인 확인 방법/ })
    .fill('가입 이메일로 회신 확인');
  await main(page).getByRole('radio', { name: '요구대로 처리함' }).check();
  await main(page)
    .getByRole('textbox', { name: /^조치 내역/ })
    .fill('제공 현황을 이메일로 안내');
  await main(page).getByRole('button', { name: '결정 기록' }).click();
  const checks = main(page).locator('[data-kasl-request-unlisted-checks]');
  await expect(
    checks.getByText('원본 명단에서 확인한 결과를 선택해 주세요.').first(),
  ).toBeVisible();
  const groups = checks.getByRole('radiogroup');
  for (let at = 0; at < (await groups.count()); at += 1) {
    const group = groups.nth(at);
    const ours = ((await group.textContent()) ?? '').includes(stamp);
    await group
      .getByRole('radio', { name: ours ? '원본 명단에 있음' : '원본 명단에 없음' })
      .check();
  }
  await main(page).getByRole('button', { name: '결정 기록' }).click();
  await expect(actionStatus(page, '결정을 기록했습니다.')).toBeInViewport();
  await expect(
    main(page)
      .getByText(/^원본 명단에 있음\(/)
      .first(),
  ).toBeVisible();

  // 회원 본인의 내 정보: 제3자 제공과 나뉜 "처음 알린 목적 외로 추가 이용한 내역"
  await member.goto('/member/me');
  await openMeTab(member, '문의와 기록');
  const info = section(member, '내 개인정보를 다른 곳에 제공하거나 추가로 이용한 기록');
  await expect(info.locator('[data-kasl-member-additional-uses]')).toContainText(recipient);
  await expect(info).toContainText('알려 드릴 제공 기록이 없습니다.');

  await member.context().close();
});

test('제공받는 자 목록: 회원 동의 근거로 등록하면 회원이 내 정보에서 동의하고, 그 회원을 고른 회차를 적으면 내 정보의 제공 기록에 보인다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(150_000);
  const stamp = stampOf();
  const target = memberName('consent', stamp);
  const member = await signUp(browser, target.email, target.nickname);
  const recipient = `시험 협력기관 ${stamp}`;
  const today = new Date(Date.now() + 9 * 60 * 60 * 1000).toISOString().slice(0, 10);

  // 제공받는 자 목록에 등록한다: 제17조 제1항 제1호, 동의는 회원 가입과 내 정보의 동의 항목으로
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '제공 기록·대장')).click();
  await reauthenticate(page);
  await expect(h1(page, '제공 기록·대장')).toBeVisible();
  await main(page).getByRole('link', { name: '제공받는 자 목록', exact: true }).click();
  await main(page).getByRole('link', { name: '제공받는 자 등록' }).click();
  await expect(h1(page, '제공받는 자 등록')).toBeVisible();
  const form = main(page);
  await form
    .getByRole('checkbox', { name: /받는 곳이 수탁자가 아니라 제3자임을 확인했습니다/ })
    .check();
  await form.getByRole('textbox', { name: /^제공받는 자(?!의)/ }).fill(recipient);
  await form.getByRole('textbox', { name: /^제공받는 자의 연락처/ }).fill('02-000-0000');
  await form.getByRole('textbox', { name: /^제공받는 자의 이용 목적/ }).fill('공동 행사 운영');
  await form.getByRole('textbox', { name: /^제공하는 항목/ }).fill('닉네임, 이메일');
  await form.getByRole('textbox', { name: /^제공받는 자의 보유·이용 기간/ }).fill('행사 뒤 1년');
  await form.getByRole('radio', { name: /^제17조 제1항 제1호/ }).check();
  await form.getByRole('radio', { name: /^회원 가입과 내 정보의 동의 항목/ }).check();
  await form.getByRole('radio', { name: /^거부해도 불이익이 없음/ }).check();
  await form
    .getByRole('textbox', { name: /^이 근거를 선택한 사유/ })
    .fill('회원에게 동의를 받아 제공');
  await form
    .getByRole('radiogroup', { name: /^개인정보가 제공되는 사람의 종류/ })
    .getByRole('radio', { name: '회원', exact: true })
    .check();
  await form.getByRole('radio', { name: /^회차마다 제공/ }).check();
  await form
    .getByRole('textbox', { name: /^제공 방식을 선택한 사유/ })
    .fill('행사마다 명단을 준다');
  await form.getByRole('radio', { name: /^국외로 제공하지 않음/ }).check();
  await form.getByRole('radio', { name: /^표시/ }).check();
  await form.getByLabel(/^제공 시작일/).fill(today);
  await form.getByRole('button', { name: '등록', exact: true }).click();
  await expect(notices(page)).toContainText('제공받는 자 목록에 등록했습니다.');
  await expect(main(page)).toContainText('개인정보 처리방침에 반영해야 합니다');

  // 회원이 내 정보의 동의 관리에서 동의한다(다섯 사항이 함께 보인다)
  await member.goto('/member/me');
  await expect(h1(member, '내 정보')).toBeVisible();
  const consents = section(member, '동의 관리');
  await expect(consents).toContainText('행사 뒤 1년');
  await consents.getByRole('button', { name: new RegExp(`${recipient}.* 동의$`) }).click();
  await expect(
    consents.getByRole('button', { name: new RegExp(`${recipient}.* 동의 철회$`) }),
  ).toBeVisible();

  // 그 회원을 고른 회차를 대장에 적는다: 받는 자·목적·항목·근거는 목록에서 온다
  await (await menuLink(page, '제공 기록·대장')).click();
  await main(page).getByRole('link', { name: '제공 기록 등록' }).click();
  await expect(h1(page, '제공 기록 등록')).toBeVisible();
  const round = main(page);
  await round.getByRole('radio', { name: '제공받는 자 목록의 제공' }).check();
  await chooseOption(round.getByRole('combobox', { name: /^제공받는 자 목록의 항목/ }), {
    label: `${recipient}: 공동 행사 운영`,
  });
  await round.getByLabel(/^제공한 날|^제공\(이용\)한 날/).fill(today);
  await round.getByRole('button', { name: '대상 정보주체 추가' }).click();
  const picked = round.getByRole('group', { name: '대상 정보주체 1', exact: true });
  await picked.getByRole('radio', { name: /^선택한 사람/ }).check();
  await pickFrom(page, picked, '회원 찾기', target.email, `${target.nickname} 선택`);
  await round.getByRole('button', { name: '대장에 기록' }).click();
  await expect(notices(page)).toContainText('을 대장에 기록했습니다.');

  // 회원의 내 정보: 제3자 제공 현황에 그 회차가 보인다
  await member.goto('/member/me');
  await openMeTab(member, '문의와 기록');
  const info = section(member, '내 개인정보를 다른 곳에 제공하거나 추가로 이용한 기록');
  await expect(info).toContainText(recipient);

  await member.context().close();
});

test('회원 관리: 이용 정지하면 세션이 끝나고 로그인이 막힌다. 정지를 풀면 다시 로그인하고, 강제 탈퇴하면 계정이 없어진다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const { email, nickname } = memberName('manage', stampOf());
  const member = await signUp(browser, email, nickname);

  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '회원 관리')).click();
  await expect(h1(page, '회원 관리')).toBeVisible();
  // 목록은 닉네임의 일부로 찾는다(이메일은 가려져 있다)
  await main(page).getByRole('link', { name: nickname }).click();
  await reauthenticate(page);
  await expect(h1(page, `회원: ${nickname}`)).toBeVisible();
  await expect(main(page)).toContainText(email);

  // 이용 정지: 사유가 꼭 있어야 한다
  await openTab(page, '회원 조치');
  await main(page).getByRole('button', { name: '이용 정지' }).click();
  const suspend = page.getByRole('dialog', { name: '이용 정지' });
  await suspend.getByRole('textbox', { name: /^사유/ }).fill('E2E: 이용 수칙 위반');
  // 회원에게 알릴 사유는 감사 로그의 사유와 따로 적는다: 이의를 내는 방법, 이용약관의 주소와 함께 이메일로 간다
  await suspend
    .getByRole('textbox', { name: /^회원에게 알릴 사유/ })
    .fill('E2E: 이용약관 제10조를 어겼습니다.');
  await suspend.getByRole('button', { name: '이용 정지' }).click();
  await expect(actionStatus(page, `${nickname} 님의 이용을 정지했습니다.`)).toBeInViewport();
  // 그 회원의 세션이 끝나고, 로그인하면 정지된 계정이라고 알린다
  expect(await meStatus(member)).toBe(401);
  await memberLogin(member, email);
  await expect(main(member).getByRole('alert').filter({ hasText: '정지' })).toBeVisible();
  expect(await meStatus(member)).toBe(401);

  const suspended = await latestMail(email, /회원 이용이 정지되었습니다/, OUTBOX_WAIT);
  expect(suspended.text).toContain('E2E: 이용약관 제10조를 어겼습니다.');
  expect(suspended.text).toMatch(/\/terms\b/);
  expect(suspended.text).not.toContain('E2E: 이용 수칙 위반');

  // 정지 해제: 다시 로그인할 수 있다
  await main(page).getByRole('button', { name: '정지 해제' }).click();
  await page
    .getByRole('dialog', { name: '정지 해제' })
    .getByRole('button', { name: '정지 해제' })
    .click();
  await expect(actionStatus(page, /정지를 (풀었|해제했)습니다/)).toBeInViewport();
  // 회원에게 알리는 메일이 간다. 감사 로그에만 남기는 사유는 싣지 않는다
  const resumed = await latestMail(email, /이용 정지를 해제했습니다/, OUTBOX_WAIT);
  expect(resumed.text).toContain('이제 다시 로그인할 수 있습니다.');
  expect(resumed.text).not.toContain('E2E: 이용 수칙 위반');
  await memberLogin(member, email);
  await expect(h1(member, '내 정보')).toBeVisible();

  // 강제 탈퇴: 글의 처리에는 기본 선택이 없다. 계정과 딸린 정보가 바로 없어진다
  await main(page).getByRole('button', { name: '강제 탈퇴' }).click();
  const withdraw = page.getByRole('dialog', { name: '강제 탈퇴' });
  await expect(withdraw.getByRole('radio', { checked: true })).toHaveCount(0);
  // 정지를 풀었으므로 약관의 해지 절차를 거치지 않은 까닭을 묻는다
  await expect(withdraw).toContainText('이 회원은 정지된 상태가 아닙니다.');
  await withdraw
    .getByRole('textbox', { name: /^기간이 지나기 전에 처리하는 사유/ })
    .fill('E2E: 회원이 탈퇴를 요청함');
  await withdraw.getByRole('textbox', { name: /^사유/ }).fill('E2E: 시험 계정 정리');
  await withdraw
    .getByRole('textbox', { name: /^회원에게 알릴 사유/ })
    .fill('E2E: 요청하신 대로 탈퇴 처리했습니다.');
  await withdraw.getByRole('radio', { name: /모두 삭제합니다/ }).check();
  await withdraw.getByRole('button', { name: '강제 탈퇴' }).click();
  await expect(h1(page, '회원 관리')).toBeVisible();
  await expect(notices(page)).toContainText(
    `${nickname} 님을 탈퇴시키고 계정 정보를 삭제했습니다.`,
  );
  await expect(main(page).getByRole('link', { name: nickname })).toHaveCount(0);
  expect(await meStatus(member)).toBe(401);
  // 계정을 파기한 뒤에도 해지를 알리는 메일은 간다
  const terminated = await latestMail(email, /회원 이용계약이 해지되었습니다/, OUTBOX_WAIT);
  expect(terminated.text).toContain('E2E: 요청하신 대로 탈퇴 처리했습니다.');
  // 쓴 글을 어떻게 했는지도 알린다
  expect(terminated.text).toContain('쓰신 글과 댓글도 삭제합니다.');
  await memberLogin(member, email);
  await expect(
    main(member).getByRole('alert').filter({ hasText: '로그인하지 못했습니다' }),
  ).toBeVisible();

  await member.context().close();
});
