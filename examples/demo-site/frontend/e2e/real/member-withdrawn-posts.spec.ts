import { ADMIN, actionStatus, expect, h1, loginAsAdmin, main, notices, test } from './helpers.ts';
import { PASSWORD, memberLink, openMeTab, section, signUp } from './member-helpers.ts';

/*
 * 탈퇴하며 남긴 글의 나중 삭제 요구를 실제 서버로 본다:
 * 회원이 글을 쓰고 "남깁니다"(고르는 자리의 안내)로 탈퇴 → 관리자가 정보주체 요구로 받아
 * 처리를 고르고 글의 주소로 찾아 지운다 → 지운 글은 공개 목록에서 빠진다.
 */

const today = () => new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Seoul' });

test('탈퇴하며 남긴 글을 정보주체 요구로 찾아 지운다', async ({ page, browser, signedIn }) => {
  const stamp = `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
  const email = `left-${stamp}@example.org`;
  const nickname = `남김${stamp}`.slice(0, 20);
  const title = `남긴 글 ${stamp}`;

  // 회원: 글을 쓰고, 글을 남기고 탈퇴한다. "남깁니다"는 고르는 자리에서 뒤따를 일을 알린다
  const author = await signUp(browser, email, nickname);
  await author.getByRole('navigation').getByRole('link', { name: '동호회 게시판' }).first().click();
  await expect(h1(author, '동호회 게시판')).toBeVisible();
  await main(author).getByRole('link', { name: '글 쓰기' }).click();
  await expect(h1(author, '글 쓰기')).toBeVisible();
  const write = main(author);
  await write.getByLabel(/^제목( \(필수\))?$/).fill(title);
  await write
    .getByRole('textbox', { name: '내용', exact: true })
    .fill('탈퇴한 뒤 지워 달라고 할 글입니다.');
  await write.getByRole('button', { name: '글 등록' }).click();
  await expect(h1(author, title)).toBeVisible();
  const address = author.url();
  const postId = new URL(address).pathname.split('/').pop() ?? '';

  await author.goto('/member/me');
  await expect(h1(author, '내 정보')).toBeVisible();
  await openMeTab(author, '회원 탈퇴');
  const withdraw = section(author, '회원 탈퇴');
  const keep = withdraw.getByRole('radio', { name: /^남깁니다/ });
  await expect(keep).toHaveAccessibleDescription(/본인이 작성한 것인지 확인할 수 없습니다/);
  await keep.check();
  await withdraw.getByLabel(/^현재 비밀번호/).fill(PASSWORD);
  await withdraw.getByRole('button', { name: '탈퇴하기' }).click();
  await author.getByRole('alertdialog').getByRole('button', { name: '탈퇴하기' }).click();
  await expect(author).toHaveURL(/\/$/);
  // 결과는 옮겨 간 홈 화면에도 보인다
  await expect(author.locator('[data-kasl-navigation-notice]')).toContainText(
    '탈퇴 처리가 끝났습니다.',
  );
  await expect(memberLink(author)).toHaveText('로그인');

  // 관리자: 요구를 접수한다
  await loginAsAdmin(page, signedIn);
  await page.goto(`${ADMIN}/privacy-requests/new`);
  await expect(h1(page, '요구 접수')).toBeVisible();
  const form = main(page);
  await form.getByLabel(/^받은 날/).fill(today());
  await form.getByRole('radio', { name: '이메일' }).check();
  await form.getByRole('checkbox', { name: '삭제(제36조)' }).check();
  await form.getByRole('radio', { name: '본인' }).check();
  await form.getByRole('textbox', { name: /무엇을 요구했는지/ }).fill('탈퇴하며 남긴 글의 삭제');
  await form.getByRole('checkbox', { name: /탈퇴한 회원이 남긴 글의 삭제 요구/ }).check();
  await form.getByRole('textbox', { name: /^이름/ }).fill('시험 요청인');
  await form.getByRole('textbox', { name: /^연락처/ }).fill('requester@example.org');
  await form.getByRole('button', { name: '접수' }).click();
  await expect(notices(page)).toContainText('요구를 접수했습니다.');
  // 알림은 상세로 옮기기 전에 뜬다: 접수 폼에도 "본인 확인 방법" 칸이 있어, 상세의 제목을 먼저 보지 않으면 사라질 폼에 적는다
  await expect(h1(page, /\(\d+번\)$/)).toBeVisible();

  // 처리를 기본값 없이 고르고, 글의 주소로 찾아 지정한 뒤 확인을 거쳐 지운다
  const choice = main(page).getByRole('radiogroup', { name: /^처리/ });
  await expect(choice.getByRole('radio', { checked: true })).toHaveCount(0);
  await main(page)
    .getByRole('textbox', { name: /본인 확인 방법/ })
    .fill('요청 메일의 글 제목·쓴 날이 일치함');
  await choice.getByRole('radio', { name: /요청자를 알아볼 수 있는 내용/ }).check();
  await main(page)
    .getByRole('textbox', { name: /근거와 사유/ })
    .fill('E2E: 본문에 요청자를 알아볼 수 있는 내용이 있다');
  await main(page)
    .getByRole('textbox', { name: /글의 주소/ })
    .fill(address);
  await main(page).getByRole('button', { name: '찾기', exact: true }).click();
  const picked = main(page).getByRole('list', { name: '지정한 글' });
  await expect(picked).toContainText(title);
  await expect(picked).toContainText('삭제 가능');
  await main(page).getByRole('button', { name: '결정 기록' }).click();
  const dialog = page.getByRole('alertdialog');
  await expect(dialog).toContainText('지정한 글 1개를 삭제합니다');
  await dialog.getByRole('button', { name: '삭제하고 기록' }).click();
  await expect(actionStatus(page, '결정을 기록했습니다.')).toBeInViewport();
  await expect(main(page)).toContainText(`동호회 게시글 #${postId}: 삭제함`);

  // 지운 글은 더 찾아지지 않는다(이미 지운 글로 보인다)
  const lookup = await page.request.get(
    `/api/admin/privacy-requests/withdrawn-content?${new URLSearchParams({ address }).toString()}`,
  );
  expect(lookup.status()).toBe(200);
  expect(((await lookup.json()) as { erased: boolean }).erased).toBe(true);
});
