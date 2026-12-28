import { expect, h1, main, test } from './helpers.ts';
import { PASSWORD, memberName, openMeTab, section, signUp } from './member-helpers.ts';

/*
 * 로그인 유지: 로그인 화면의 "로그인 유지"(기본 꺼짐)를 켜고 로그인하면 브라우저를 닫았다 열어도
 * 로그인이 이어지고, 내 정보의 기기 목록에서 그 기기를 로그아웃하면 그 브라우저는 다시 로그인해야 한다.
 * 브라우저를 닫는 것은 로그인 유지 쿠키만 새 브라우저 컨텍스트로 옮겨 흉내 낸다(세션 쿠키는 브라우저를 닫으면 사라진다).
 */

const stampOf = () => `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;

test('로그인 유지를 켜고 로그인 → 브라우저를 닫았다 열어도 로그인이 이어짐 → 다른 기기에서 로그아웃', async ({
  browser,
}) => {
  test.setTimeout(120_000);
  const { email, nickname } = memberName('keep', stampOf());
  // 첫 기기: 가입하고 로그인 유지 없이 로그인해 둔다
  const first = await signUp(browser, email, nickname);
  await openMeTab(first, '로그인과 보안');
  const devices = section(first, '로그인 유지 중인 기기');
  await expect(devices).toContainText('로그인 유지를 사용하는 기기가 없습니다.');

  // 둘째 기기: 로그인 유지를 켜고 로그인한다(기본은 꺼져 있다)
  const keptContext = await browser.newContext({ locale: 'ko-KR' });
  const kept = await keptContext.newPage();
  await kept.goto('/member/login');
  await expect(h1(kept, '로그인')).toBeVisible();
  const keep = main(kept).getByRole('checkbox', { name: '로그인 유지' });
  await expect(keep).not.toBeChecked();
  await main(kept)
    .getByLabel(/^이메일/)
    .fill(email);
  await main(kept)
    .getByLabel(/^비밀번호 \(/)
    .fill(PASSWORD);
  await keep.check();
  await main(kept).getByRole('button', { name: '로그인', exact: true }).click();
  await expect(h1(kept, '내 정보')).toBeVisible();
  await openMeTab(kept, '로그인과 보안');
  await expect(section(kept, '로그인 유지 중인 기기')).toContainText('이 기기');

  // 브라우저를 닫았다 연다: 세션 쿠키는 사라지고 로그인 유지 쿠키만 남는다
  const keepCookie = (await keptContext.cookies()).find((cookie) =>
    cookie.name.endsWith('KASL-MEMBER-KEEP'),
  );
  expect(keepCookie?.httpOnly).toBe(true);
  expect(keepCookie?.sameSite).toBe('Lax');
  await keptContext.close();
  const reopenedContext = await browser.newContext({ locale: 'ko-KR' });
  if (keepCookie !== undefined) await reopenedContext.addCookies([keepCookie]);
  const reopened = await reopenedContext.newPage();
  await reopened.goto('/member/me');
  await expect(h1(reopened, '내 정보')).toBeVisible();
  await expect(main(reopened)).toContainText(`${nickname} 님의 회원 정보입니다.`);
  expect((await reopened.request.get('/api/member/me')).status()).toBe(200);

  // 첫 기기의 기기 목록에 둘째 기기가 보인다. 로그아웃하면 둘째 기기의 로그인이 끝난다
  await first.reload();
  await expect(h1(first, '내 정보')).toBeVisible();
  await openMeTab(first, '로그인과 보안');
  const listed = section(first, '로그인 유지 중인 기기');
  await expect(listed.getByRole('listitem')).toHaveCount(1);
  await expect(listed.getByRole('listitem')).not.toContainText('이 기기');
  await listed
    .getByRole('listitem')
    .getByRole('button', { name: / 로그아웃$/ })
    .first()
    .click();
  await expect(listed).toContainText('로그인 유지를 사용하는 기기가 없습니다.');
  expect((await reopened.request.get('/api/member/me')).status()).toBe(401);

  await reopenedContext.close();
  await first.context().close();
});
