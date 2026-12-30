import type { Locator, Page } from '@playwright/test';
import { fillEvent, postTitle, publishExamplePost } from './admin-helpers.ts';
import {
  codeIn,
  editorArea,
  expect,
  h1,
  hydrated,
  latestMail,
  loginAsAdmin,
  main,
  menuLink,
  nav,
  notices,
  test,
  unique,
} from './helpers.ts';
import {
  PASSWORD,
  agreeSensitiveMembership,
  agreeTerms,
  memberName,
  result,
} from './member-helpers.ts';
import { chooseOption } from '../select-helpers.ts';

/*
 * 휴대전화 너비와 손가락 누르기: 방문자의 글 읽기·메뉴·문의, 회원 가입·로그인, 관리자의 글쓰기·공개.
 * 화면마다 가로 스크롤이 없는지, 눌러야 하는 버튼이 화면 안에 있고 다른 것에 가려지지 않았는지 본다.
 * 너비는 요즘 휴대전화 가운데 좁은 쪽인 360px이다(320px의 가로 스크롤은 가짜 API의 화면 E2E가 본다).
 */
test.use({ viewport: { width: 360, height: 740 }, hasTouch: true });

/** 가로 스크롤이 없다. 넘쳤으면 넘친 요소를 알린다 */
async function expectFits(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => {
    const root = document.documentElement;
    if (root.scrollWidth <= root.clientWidth) return [];
    return [...document.querySelectorAll('body *')]
      .filter((element) => element.getBoundingClientRect().right > root.clientWidth + 0.5)
      .slice(-5)
      .map((element) => element.outerHTML.slice(0, 160));
  });
  expect(overflow, `${page.url()}의 가로 스크롤`).toEqual([]);
}

/** 브라우저가 두 번 누르기로 치는 간격(0.3초)보다 넉넉한 시간 */
const DOUBLE_TAP_WINDOW = 500;

const lastTaps = new WeakMap<Page, { x: number; y: number; at: number }>();

/** 스크롤해서 앞에 누른 자리에 다른 칸이 왔으면 두 번 누르기가 되지 않을 때까지 기다린다. 사람은 이보다 늦게 누른다 */
async function avoidDoubleTap(target: Locator): Promise<void> {
  const page = target.page();
  const box = await target.boundingBox();
  if (box === null) throw new Error('누를 대상이 보이지 않습니다.');
  const x = box.x + box.width / 2;
  const y = box.y + box.height / 2;
  const last = lastTaps.get(page);
  if (last !== undefined && Math.hypot(x - last.x, y - last.y) < 100) {
    await page.waitForTimeout(Math.max(0, last.at + DOUBLE_TAP_WINDOW - Date.now()));
  }
  lastTaps.set(page, { x, y, at: Date.now() });
}

/** 화면 안에 다 들어오고 가운데를 누르면 그 요소가 눌리는지 본 뒤 손가락으로 누른다 */
async function tap(target: Locator): Promise<void> {
  await target.scrollIntoViewIfNeeded();
  // 창 가장자리에 1px이 안 되게 걸치면 가운데로 옮긴다. 늘 옮기면 잇따라 누르는 자리가 같아져 두 번 누르기가 된다
  await target.evaluate((element) => {
    const { top, bottom } = element.getBoundingClientRect();
    if (top < 1 || bottom > window.innerHeight - 1) element.scrollIntoView({ block: 'center' });
  });
  await expect(target).toBeInViewport({ ratio: 1 });
  await expect
    .poll(
      () =>
        target.evaluate((element) => {
          const box = element.getBoundingClientRect();
          const top = document.elementFromPoint(box.x + box.width / 2, box.y + box.height / 2);
          return top !== null && (element.contains(top) || top.contains(element));
        }),
      { message: '가려진 버튼' },
    )
    .toBe(true);
  await avoidDoubleTap(target);
  await target.tap();
}

test('방문자: 메뉴로 글을 찾아 읽고, 문의를 보내면 관리자에게 닿는다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const title = unique('휴대전화에서 읽는 글');
  const inquiry = unique('휴대전화에서 보낸 문의');

  // 관리자: 휴대전화로 글을 써서 공개한다
  await loginAsAdmin(page, signedIn);
  await expectFits(page);
  await expect(nav(page).getByRole('link', { name: '대시보드' })).toBeHidden();
  await tap(nav(page).getByRole('button', { name: '메뉴', exact: true }));
  const posts = await menuLink(page, '행사 안내', { exact: true });
  await expectFits(page);
  await tap(posts);
  await expect(page).toHaveURL(/\/example-posts$/);
  // 옮기면 메뉴가 접혀 본문이 바로 보인다
  await expect(nav(page).getByRole('link', { name: '대시보드' })).toBeHidden();
  await tap(page.getByRole('link', { name: '새 글' }));
  await expect(h1(page, '새 글')).toBeVisible();
  await expectFits(page);
  await tap(postTitle(page));
  await postTitle(page).fill(title);
  await fillEvent(page);
  await tap(editorArea(page));
  await page.keyboard.type('좁은 화면에서 쓴 본문입니다. '.repeat(6));
  await expectFits(page);
  await tap(page.getByRole('button', { name: '저장', exact: true }));
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  await expectFits(page);
  const id = new URL(page.url()).pathname.split('/').pop() ?? '';
  await publishExamplePost(page);
  await expect(notices(page)).toContainText('공개했습니다. 방문자에게 표시됩니다.');
  await expectFits(page);

  // 방문자: 첫 화면의 메뉴 → 목록 → 글
  const context = await browser.newContext({
    locale: 'ko-KR',
    viewport: { width: 360, height: 740 },
    hasTouch: true,
  });
  const visitor = await context.newPage();
  await visitor.goto('/');
  await hydrated(visitor, 'header a');
  await expectFits(visitor);
  const siteMenu = visitor.getByRole('banner').getByRole('button', { name: '메뉴', exact: true });
  await tap(siteMenu);
  await tap(visitor.getByRole('banner').getByRole('link', { name: '행사 안내', exact: true }));
  await expect(h1(visitor, '행사 안내')).toBeVisible();
  await expectFits(visitor);
  await tap(main(visitor).getByRole('link', { name: title }));
  await expect(h1(visitor, title)).toBeVisible();
  await expect(visitor).toHaveURL(new RegExp(`/example-posts/${id}$`));
  await expect(main(visitor)).toContainText('좁은 화면에서 쓴 본문입니다.');
  await expectFits(visitor);

  // 문의
  await tap(siteMenu);
  await tap(visitor.getByRole('banner').getByRole('link', { name: '문의하기', exact: true }));
  await expect(h1(visitor, '문의하기')).toBeVisible();
  const form = main(visitor);
  await expectFits(visitor);
  await form.getByLabel(/^이름/).fill('김민지');
  await form
    .getByLabel(/^이메일/)
    .fill(`mobile-${test.info().project.name}-${Date.now().toString(36)}@example.org`);
  await chooseOption(form.getByRole('combobox', { name: /^문의 종류/ }), 'partnership');
  await form.getByLabel(/^제목( \(필수\))?$/).fill(inquiry);
  await form.getByLabel(/^문의 내용/).fill('강의실을 빌릴 수 있는지 궁금합니다.');
  await tap(form.getByLabel(/^만 14세 이상입니다/));
  await tap(form.getByLabel(/개인정보 수집·이용에 동의합니다/));
  await tap(form.getByRole('button', { name: '보내기' }));
  await expect(form.getByRole('heading', { name: '접수했습니다' })).toBeVisible();
  await expectFits(visitor);
  await context.close();

  // 관리자: 폼 접수에서 연다
  await tap(nav(page).getByRole('button', { name: '메뉴', exact: true }));
  await tap(await menuLink(page, '폼 접수'));
  await tap(page.getByRole('table', { name: /공개 폼/ }).getByRole('link', { name: '문의하기' }));
  await expect(h1(page, '문의하기 접수')).toBeVisible();
  await expect(
    page
      .getByRole('table', { name: /접수 목록/ })
      .getByRole('row')
      .filter({ hasText: inquiry }),
  ).toHaveCount(1);
  await expectFits(page);
});

test('회원: 휴대전화에서 가입하고 로그인해 내 정보를 본다', async ({ page }) => {
  const stamp = `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
  const { email, nickname } = memberName('mobile', stamp);
  const form = main(page);

  await page.goto('/');
  await hydrated(page, 'header a');
  await tap(page.getByRole('banner').getByRole('button', { name: '메뉴', exact: true }));
  await tap(page.locator('[data-site-member-link]'));
  await expect(h1(page, '로그인')).toBeVisible();
  await expectFits(page);
  await tap(form.getByRole('link', { name: '회원 가입' }));
  await expect(h1(page, '회원 가입')).toBeVisible();
  await expectFits(page);
  await tap(form.getByRole('radio', { name: '만 14세 이상입니다' }));
  await tap(form.getByRole('button', { name: '다음' }));
  await form.getByLabel(/^이메일/).fill(email);
  await tap(form.getByRole('button', { name: '인증 코드 받기' }));
  await expect(form.getByRole('heading', { name: '인증 코드 입력' })).toBeFocused();
  await expectFits(page);
  await form.getByLabel(/^인증 코드/).fill(codeIn(await latestMail(email)));
  await tap(form.getByRole('button', { name: '확인' }));
  await expect(form.getByRole('heading', { name: '가입 정보 입력' })).toBeFocused();
  await expectFits(page);
  await form.getByLabel(/^닉네임/).fill(nickname);
  await form.getByLabel(/^비밀번호 \(/).fill(PASSWORD);
  await form.getByLabel(/^비밀번호 확인/).fill(PASSWORD);
  await agreeTerms(page);
  await agreeSensitiveMembership(page);
  await tap(form.getByRole('button', { name: '가입하기' }));
  await expect(result(page)).toContainText('가입했습니다. 이제 로그인할 수 있습니다.');

  await tap(form.getByRole('link', { name: '로그인' }));
  await expect(h1(page, '로그인')).toBeVisible();
  await form.getByLabel(/^이메일/).fill(email);
  await form.getByLabel(/^비밀번호 \(/).fill(PASSWORD);
  await tap(form.getByRole('button', { name: '로그인', exact: true }));
  await expect(h1(page, '내 정보')).toBeVisible();
  await expect(form).toContainText(`${nickname} 님의 회원 정보입니다.`);
  await expectFits(page);
});
