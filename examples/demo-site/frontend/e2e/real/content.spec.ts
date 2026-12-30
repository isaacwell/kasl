import type { Page } from '@playwright/test';
import { png } from '../helpers.ts';
import {
  ADMIN,
  editorArea,
  expect,
  h1,
  loginAsAdmin,
  main,
  notices,
  publishPanel,
  statusLine,
  test,
  unique,
  actionStatus,
  menuLink,
} from './helpers.ts';
import { chooseOption } from '../select-helpers.ts';

/*
 * 게시물형 밖의 콘텐츠를 실제 서버로 본다: 정렬 목록형·단일 페이지형 견본, 게시판(kasl-board), 팝업존.
 * 저마다 관리자 화면에서 만들고 공개 화면(과 첫 HTML)에 나오는지 본다.
 */

const saveButton = (page: Page) => page.getByRole('button', { name: '저장', exact: true });

/** 서버가 처음 낸 HTML(스크립트가 돌기 전) */
async function firstHtml(page: Page, path: string): Promise<string> {
  const response = await page.request.get(path);
  expect(response.status(), path).toBe(200);
  return response.text();
}

test('정렬 목록형: 이미지가 있는 항목을 만들면 공개 목록과 첫 HTML에 나오고, 휴지통으로 옮기면 사라진다', async ({
  page,
  signedIn,
}) => {
  const name = unique('정렬 항목');
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '사업 분야', { exact: true })).click();
  await page.getByRole('link', { name: '새 항목' }).first().click();
  await page.getByRole('textbox', { name: /^이름/ }).fill(name);
  await page.getByRole('textbox', { name: /^설명/ }).fill('실제 서버에 저장하는 항목입니다.');
  const field = page.getByRole('group', { name: /^이미지/ }).first();
  await field
    .locator('input[type="file"]')
    .setInputFiles({ name: 'office.png', mimeType: 'image/png', buffer: png(600, 800) });
  await expect(field.getByText(/office\.png, 가로 \d+px, 세로 \d+px/)).toBeVisible();
  await field.getByRole('radio', { name: '대체 텍스트 입력' }).check();
  await field.getByRole('textbox', { name: /^대체 텍스트/ }).fill('책상이 줄지어 놓인 사무실');
  await saveButton(page).click();

  await expect(h1(page, '사업 분야')).toBeVisible();
  await expect(notices(page)).toContainText(`"${name}" 항목을 저장했습니다.`);
  const order = page.getByRole('list', { name: '사업 순서' });
  await expect(order.getByRole('listitem').filter({ hasText: name })).toBeVisible();

  // 공개 화면: 저장하면 바로 공개되는 기능이다
  const html = await firstHtml(page, '/example-ordered');
  expect(html).toContain(name);
  await page.goto('/example-ordered');
  const item = main(page).getByRole('listitem').filter({ hasText: name });
  await expect(item).toBeVisible();
  const image = item.getByRole('img', { name: '책상이 줄지어 놓인 사무실' });
  await expect(image).toBeVisible();
  expect((await page.request.get((await image.getAttribute('src')) ?? '')).status()).toBe(200);

  // 휴지통으로 옮기면 공개 목록에서 빠진다
  await page.goto(`${ADMIN}/example-ordered-items`);
  await order.getByRole('button', { name: `${name} 휴지통으로` }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: '휴지통으로 이동' }).click();
  await expect(order.getByRole('listitem').filter({ hasText: name })).toHaveCount(0);
  expect(await firstHtml(page, '/example-ordered')).not.toContain(name);
});

test('단일 페이지형: 저장하면 공개 화면과 첫 HTML의 제목·본문이 바뀐다', async ({
  page,
  signedIn,
}) => {
  const title = unique('재단 소개');
  const body = `${title}의 본문입니다.`;
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '인사말', { exact: true })).click();
  await expect(editorArea(page)).toBeVisible();
  await page.getByRole('textbox', { name: /^제목/ }).fill(title);
  await editorArea(page).click();
  await page.keyboard.press('ControlOrMeta+A');
  await page.keyboard.type(body);
  await saveButton(page).click();
  await expect(actionStatus(page, /에 한국어 페이지를 저장했습니다\./)).toBeVisible();

  const html = await firstHtml(page, '/example-page');
  expect(html).toMatch(new RegExp(`<title>${title}( - [^<]+)?</title>`));
  expect(html).toContain(body);
  await page.goto('/example-page');
  await expect(h1(page, title)).toBeVisible();
  await expect(main(page)).toContainText(body);
  // 영어판은 따로 저장하기 전에는 없다(404 상태 코드)
  expect((await page.request.get('/en/example-page')).status()).toBe(404);
});

test('게시판: 분류를 더하고 글을 써서 공개하면 공개 목록과 상세에 나온다', async ({
  page,
  signedIn,
}) => {
  // 게시판은 데모의 설정(kasl.board.boards)에 적혀 있다. 분류는 엔진마다 따로 더한다
  const boardName = '공지사항';
  const slug = 'notice';
  const category = unique('분류');
  const title = unique('게시판 글');
  await loginAsAdmin(page, signedIn);

  await (await menuLink(page, '게시판 설정')).click();
  await page.getByRole('link', { name: `${boardName} 편집` }).click();
  await expect(h1(page, '게시판 편집')).toBeVisible();
  await expect(main(page).locator('[data-kasl-board-identity]')).toContainText(`/boards/${slug}`);
  await page.getByRole('button', { name: '분류 추가' }).click();
  // 앞서 돈 엔진이 더한 분류가 있을 수 있다. 더한 분류는 목록의 끝에 들어간다
  await page
    .getByRole('textbox', { name: /^분류 이름/ })
    .last()
    .fill(category);
  await page.getByRole('button', { name: '저장' }).click();
  await expect(actionStatus(page, `"${boardName}" 게시판을 저장했습니다.`)).toBeVisible();

  await (await menuLink(page, '게시판', { exact: true })).click();
  await expect(h1(page, '게시판')).toBeVisible();
  await page.getByRole('link', { name: '새 글' }).first().click();
  // 목록 화면에도 "게시판" 필터가 있다. 새 글 화면이 뜬 뒤에 고른다
  await expect(h1(page, '새 글')).toBeVisible();
  await chooseOption(page.getByRole('combobox', { name: '게시판' }), { label: boardName });
  await chooseOption(page.getByRole('combobox', { name: '분류' }), { label: category });
  await page.getByRole('textbox', { name: '제목' }).fill(title);
  await editorArea(page).click();
  await page.keyboard.type('게시판에 올리는 글입니다.');
  await page.getByRole('button', { name: '저장', exact: true }).click();
  await expect(statusLine(page)).toHaveText(/임시/);
  await publishPanel(page).getByRole('button', { name: '공개', exact: true }).click();
  await expect(statusLine(page)).toHaveText(/공개\s*게시 시각/);

  // 공개 화면: 목록 → 상세. 첫 HTML에도 글이 있다
  const listHtml = await firstHtml(page, `/boards/${slug}`);
  expect(listHtml).toContain(boardName);
  expect(listHtml).toContain(title);
  await page.goto(`/boards/${slug}`);
  await expect(h1(page, boardName)).toBeVisible();
  await main(page).getByRole('link', { name: title }).click();
  await expect(h1(page, title)).toBeVisible();
  await expect(main(page)).toContainText('게시판에 올리는 글입니다.');
  const detailHtml = await firstHtml(page, new URL(page.url()).pathname);
  expect(detailHtml).toContain(title);
  expect(detailHtml).toContain('게시판에 올리는 글입니다.');
});

test('팝업존: 포스터의 내용을 이미지 칸에서 한 번 적으면 첫 화면의 카드에서 "글로 보기"로 읽는다', async ({
  page,
  signedIn,
}) => {
  const title = unique('포스터 공지');
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '팝업존')).click();
  await main(page).getByRole('link', { name: '새 공지' }).first().click();
  await page.getByRole('textbox', { name: /^제목/ }).fill(title);
  const field = page.getByRole('group', { name: /^이미지/ }).first();
  await field
    .locator('input[type="file"]')
    .setInputFiles({ name: 'poster.png', mimeType: 'image/png', buffer: png(600, 800) });
  await expect(field.getByText(/poster\.png, 가로 \d+px, 세로 \d+px/)).toBeVisible();
  await field.getByRole('radio', { name: '대체 텍스트 입력' }).check();
  await field.getByRole('textbox', { name: /^대체 텍스트/ }).fill('봄 음악회 포스터');
  await field.getByRole('checkbox', { name: '이미지에 글자나 도표가 있음' }).check();
  await saveButton(page).click();
  const content = field.getByRole('textbox', { name: /^이미지 내용을 글로 입력/ });
  await expect(content).toBeFocused();
  await content.fill('4월 5일 오후 3시\n대강당');
  await page.getByRole('textbox', { name: '내용', exact: true }).fill('무료로 관람합니다.');
  await saveButton(page).click();
  await expect(h1(page, '팝업존')).toBeVisible();

  // 카드에는 짧은 글이 바로 보이고, 이미지 내용은 버튼 하나로 읽는다. 자동 넘김과 관계없이 보이게 그 카드까지 넘긴다
  await page.goto('/');
  const zone = page.locator('[data-site-popup-slot] section');
  const card = zone.getByRole('group').filter({ hasText: title });
  const stop = zone.getByRole('button', { name: '자동 넘김 정지' });
  if ((await stop.count()) > 0) {
    await stop.click();
    await expect(async () => {
      if (!(await card.isVisible())) await zone.getByRole('button', { name: '다음' }).click();
      await expect(card).toBeVisible({ timeout: 500 });
    }).toPass();
  }
  await expect(card).toContainText('무료로 관람합니다.');
  await expect(card.getByRole('button')).toHaveCount(1);
  await card.getByRole('button', { name: '이미지 내용 글로 보기' }).click();
  await expect(card.getByRole('dialog', { name: '이미지 내용' })).toContainText('4월 5일 오후 3시');

  await page.goto(`${ADMIN}/popup-zone`);
  await page.getByRole('button', { name: `${title} 휴지통으로` }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: '휴지통으로 이동' }).click();
  await expect(main(page).getByRole('listitem').filter({ hasText: title })).toHaveCount(0);
});

test('팝업존: 공지를 만들면 첫 화면에 나오고, 휴지통으로 옮기면 사라진다', async ({
  page,
  signedIn,
}) => {
  const title = unique('팝업 공지');
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '팝업존')).click();
  await main(page).getByRole('link', { name: '새 공지' }).first().click();
  await page.getByRole('textbox', { name: /^제목/ }).fill(title);
  await page
    .getByRole('textbox', { name: '내용', exact: true })
    .fill('실제 서버가 내주는 팝업존 공지입니다.');
  // 데모의 화면에는 "본문 안" 자리 하나뿐이라 위치를 묻지 않는다
  await expect(page.getByRole('combobox', { name: /^위치/ })).toHaveCount(0);
  await page.getByRole('textbox', { name: /^시작 날짜/ }).fill('2026-01-05');
  await page.getByRole('textbox', { name: /^시작 시각/ }).fill('09:00');
  await saveButton(page).click();
  await expect(h1(page, '팝업존')).toBeVisible();
  await expect(main(page).getByRole('listitem').filter({ hasText: title })).toBeVisible();

  // 프리렌더한 화면의 스타일이 자리를 미리 확보하도록 첫 HTML에 공지가 있다는 표시가 있다. 화면 안에서 이동하면 삭제한다
  const first = await page.request.get('/');
  expect(await first.text()).toContain('data-kasl-page-flags="popup-zone-content"');

  // 첫 화면: 초기 데이터에 실려 오고(프리렌더 파일 + 서버가 채운 데이터) 화면에 보인다
  expect(await firstHtml(page, '/')).toContain(title);
  await page.goto('/');
  await expect(main(page).getByText(title).first()).toBeVisible();

  await page.goto(`${ADMIN}/popup-zone`);
  await page.getByRole('button', { name: `${title} 휴지통으로` }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: '휴지통으로 이동' }).click();
  await expect(main(page).getByRole('listitem').filter({ hasText: title })).toHaveCount(0);
  expect(await firstHtml(page, '/')).not.toContain(title);
});
