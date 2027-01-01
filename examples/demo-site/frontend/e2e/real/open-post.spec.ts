import type { Page } from '@playwright/test';
import {
  OUTBOX_WAIT,
  actionStatus,
  expect,
  h1,
  latestMail,
  loginAsAdmin,
  main,
  menuLink,
  test,
} from './helpers.ts';
import { csrf, memberName, result, signUp } from './member-helpers.ts';
import { chooseOption } from '../select-helpers.ts';

/*
 * 비회원에게 공개하는 회원 글의 견본(회원 이야기): 등록 → 비회원의 열람과 신고 → 임시조치 → 작성자의 확인과 의견 제출 → 해제.
 * 기본 구성은 회원 업로드를 비활성화하므로 이미지 주소의 차단은 백엔드의 계약 테스트(`OpenPostPublicContentContractTest`)가 확인한다.
 */

const stampOf = () => `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
const place = (page: Page) => page.locator('[data-site-open-post-measure]');

interface ObjectionSettings {
  channel: string;
  removalDays: number | null;
  version: string;
}
const SETTINGS = '/api/admin/report-objection-settings';

/** 게시자의 의견을 받을 방법을 저장하고 전의 값을 돌려준다. 최고관리자로 로그인한 화면에서 호출한다 */
async function saveObjectionSettings(
  admin: Page,
  next: Pick<ObjectionSettings, 'channel' | 'removalDays'>,
): Promise<ObjectionSettings> {
  const before = (await (await admin.request.get(SETTINGS)).json()) as ObjectionSettings;
  const saved = await admin.request.put(SETTINGS, {
    data: {
      channel: next.channel,
      removalDays: next.removalDays,
      reason: 'E2E: 의견 제출 화면 확인',
      version: before.version,
    },
    headers: { 'X-XSRF-TOKEN': await csrf(admin) },
  });
  expect(saved.status()).toBe(200);
  return before;
}

test('비회원이 신고해 임시조치된 글은 공개 화면에서 사라지고, 작성자가 의견을 제출해 해제되면 다시 공개된다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(150_000);
  const stamp = stampOf();
  const { email, nickname } = memberName('story', stamp);
  const title = `둘레길 후기 ${stamp}`;
  const body = '전망대까지 두 시간이 걸렸습니다.';
  await loginAsAdmin(page, signedIn);
  const before = await saveObjectionSettings(page, { channel: 'FORM', removalDays: 30 });

  // 작성자: 등록하면 누구나 열람한다는 안내를 입력하기 전에 확인한다
  const author = await signUp(browser, email, nickname);
  await author.goto('/open-posts');
  await main(author).getByRole('link', { name: '이야기 등록' }).click();
  await expect(h1(author, '이야기 등록')).toBeVisible();
  await expect(main(author)).toContainText('등록하면 바로 공개되어');
  await main(author)
    .getByLabel(/^제목( \(필수\))?$/)
    .fill(title);
  await main(author).getByRole('textbox', { name: '내용', exact: true }).fill(body);
  await main(author).getByRole('button', { name: '등록', exact: true }).click();
  await expect(h1(author, title)).toBeVisible();
  const minePath = new URL(author.url()).pathname;
  const id = minePath.split('/').pop() ?? '';
  const path = `/open-posts/${id}`;
  await expect(author).toHaveURL(/\/open-posts\/mine\/\d+$/);

  // 비회원: 목록과 첫 HTML에 글이 있고 로그인하지 않고 신고한다
  const visitorContext = await browser.newContext({ locale: 'ko-KR' });
  const visitor = await visitorContext.newPage();
  const memberCalls: string[] = [];
  visitor.on('request', (request) => {
    if (request.url().includes('/api/member/open-posts')) memberCalls.push(request.url());
  });
  expect(await (await visitor.request.get(path)).text()).toContain(body);
  await visitor.goto('/open-posts');
  await main(visitor).getByRole('link', { name: title }).click();
  await expect(h1(visitor, title)).toBeVisible();
  await expect(main(visitor)).toContainText(nickname);
  await main(visitor).getByRole('button', { name: '이 글 신고', exact: true }).click();
  const report = visitor.getByRole('dialog', { name: '이 글 신고하기' });
  await report.getByRole('button', { name: '신고하기' }).click();
  await chooseOption(report.getByRole('combobox'), 'ABUSE');
  await report.getByRole('button', { name: '신고하기' }).click();
  await expect(result(visitor)).toContainText('신고를 접수했습니다');
  await report.getByRole('button', { name: '닫기', exact: true }).click();
  // 로그인한 흔적이 없는 방문자의 화면은 회원 API를 호출하지 않는다
  expect(memberCalls).toEqual([]);

  // 작성자가 공개 화면을 열면 신고 대신 내 글로 가는 링크가 있다
  await author.goto(path);
  await expect(author.locator('[data-site-open-post-own]')).toBeVisible();
  await expect(main(author).getByRole('button', { name: '이 글 신고' })).toHaveCount(0);

  // 관리자: 임시조치한다
  const openReport = async () => {
    await (await menuLink(page, '신고 처리')).click();
    await main(page)
      .getByRole('link', { name: `회원 이야기 ${id}번` })
      .first()
      .click();
    await expect(h1(page, `신고: 회원 이야기 ${id}번`)).toBeVisible();
    await main(page).getByRole('button', { name: '조치 입력' }).click();
  };
  const actions = page.getByRole('dialog', { name: '조치' });
  await openReport();
  await actions.getByRole('radio', { name: /^임시조치/ }).check();
  await actions.getByRole('textbox', { name: /임시조치 기간/ }).fill('14');
  await actions.getByRole('textbox', { name: /처리 사유/ }).fill('E2E: 확인하는 동안 숨김');
  await actions.getByRole('button', { name: '조치 저장' }).click();
  await expect(actionStatus(page, '임시조치했습니다. 글이 숨김 처리되었습니다.')).toBeInViewport();

  // 비회원: 상세, 목록, 첫 HTML에서 제목·내용·작성자가 사라지고 숨긴 사실만 남는다
  await visitor.goto(path);
  await expect(h1(visitor, '숨김 처리된 게시물입니다')).toBeVisible();
  await expect(place(visitor)).not.toContainText('신고');
  const hidden = await (await visitor.request.get(path)).text();
  const list = await (await visitor.request.get('/open-posts')).text();
  for (const text of [title, body, nickname]) {
    await expect(main(visitor)).not.toContainText(text);
    expect(hidden).not.toContain(text);
    expect(list).not.toContain(text);
  }

  // 작성자: 목록에서 확인하지 않은 조치를 알 수 있고, 내 글에서 확인하고 의견을 제출한다
  await author.goto('/open-posts/mine');
  const item = author.locator('[data-site-my-open-posts] > li').filter({ hasText: title });
  await expect(item).toContainText('확인하지 않은 조치가 있습니다');
  await item.getByRole('link', { name: title }).click();
  await expect(main(author)).toContainText('사이트 운영자의 임시조치로 이 게시물은');
  await expect(main(author)).not.toContainText(body);
  await main(author).getByRole('button', { name: '확인한 것으로 표시' }).click();
  await expect(main(author).getByRole('heading', { name: '이 글에 대한 조치' })).toBeFocused();
  await expect(main(author).getByRole('button', { name: '확인한 것으로 표시' })).toHaveCount(0);
  await main(author).getByRole('button', { name: '조치에 대한 의견 제출' }).click();
  const objection = author.getByRole('dialog', { name: '조치에 대한 의견 제출' });
  await objection.getByRole('textbox', { name: /^의견/ }).fill('직접 다녀온 후기입니다.');
  await objection.getByRole('button', { name: '의견 제출' }).click();
  await expect(objection).toContainText('의견을 제출했습니다.');
  await objection.getByRole('button', { name: '닫기', exact: true }).click();
  await expect(author.locator('[data-kasl-author-objection="RECEIVED"]')).toBeFocused();

  // 관리자: 의견을 확인하고 회신과 함께 해제한다
  const answer = '확인한 결과 문제가 없어 다시 공개했습니다.';
  await openReport();
  await expect(page.getByText('직접 다녀온 후기입니다.').first()).toBeVisible();
  await actions.getByRole('radio', { name: /^임시조치 해제/ }).check();
  await actions.getByRole('textbox', { name: /처리 사유/ }).fill('E2E: 문제없는 글');
  await actions.getByRole('textbox', { name: /^게시자에게 보낼 회신/ }).fill(answer);
  await actions.getByRole('button', { name: '조치 저장' }).click();
  await expect(actionStatus(page, '해제했습니다. 글이 다시 표시됩니다.')).toBeInViewport();

  await visitor.goto(path);
  await expect(h1(visitor, title)).toBeVisible();
  await expect(main(visitor)).toContainText(body);
  await author.goto(minePath);
  await expect(main(author)).toContainText('이 게시물의 숨김 처리가');
  await expect(main(author)).toContainText(body);
  const mail = await latestMail(email, /의견을 검토한 결과/, OUTBOX_WAIT);
  expect(mail.text).toContain(answer);

  // 작성자가 삭제하면 비회원에게는 없는 글이다
  await main(author).getByRole('button', { name: '글 삭제' }).click();
  await author
    .getByRole('alertdialog', { name: '글을 삭제할까요?' })
    .getByRole('button', { name: '삭제', exact: true })
    .click();
  await expect(h1(author, '내가 작성한 이야기')).toBeVisible();
  expect((await visitor.request.get(path)).status()).toBe(404);

  await saveObjectionSettings(page, before);
  await author.context().close();
  await visitorContext.close();
});
