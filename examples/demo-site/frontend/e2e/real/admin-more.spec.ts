import { fillEvent } from './admin-helpers.ts';
import {
  actionStatus,
  ADMIN,
  expect,
  h1,
  loginAsAdmin,
  main,
  menuLink,
  notices,
  test,
  unique,
} from './helpers.ts';

/*
 * 쓰기가 있는 운영 화면 몇 가지를 실제 서버로 더 본다: 옛 주소 연결(공개 주소의 301), 접속기록 점검 저장,
 * 공개 목록의 검색과 영어판.
 */

test('옛 주소 연결: 규칙을 넣으면 없는 주소가 301로 옮겨 가고, 지우면 다시 404다', async ({
  page,
  signedIn,
}) => {
  const oldPath = `/old-${test.info().project.name}-${Date.now().toString(36)}`;
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '옛 주소 연결')).click();
  await expect(h1(page, '옛 주소 연결')).toBeVisible();
  expect((await page.request.get(oldPath, { maxRedirects: 0 })).status()).toBe(404);

  await main(page).getByRole('button', { name: '규칙 추가' }).click();
  await page.getByRole('textbox', { name: '옛 주소' }).fill(`${oldPath}/`);
  await page.getByRole('textbox', { name: '새 주소' }).fill('/about');
  await page.getByRole('dialog').getByRole('button', { name: '규칙 추가' }).click();
  // 경로는 서버가 다듬어 돌려준다(끝의 빗금 제거)
  await expect(main(page).getByRole('table')).toContainText(oldPath);

  const moved = await page.request.get(oldPath, { maxRedirects: 0 });
  expect(moved.status()).toBe(301);
  expect(moved.headers()['location']).toBe('/about');
  await page.goto(oldPath);
  await expect(h1(page, '사이트 소개')).toBeVisible();

  await page.goto(`${ADMIN}/redirects`);
  await page.getByRole('button', { name: `${oldPath} 관리` }).click();
  await page.getByRole('menuitem', { name: '규칙 삭제' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: '규칙 삭제' }).click();
  await expect(page.getByRole('button', { name: `${oldPath} 관리` })).toHaveCount(0);
  expect((await page.request.get(oldPath, { maxRedirects: 0 })).status()).toBe(404);
});

test('옛 주소 연결의 경고: 지금 사용하는 주소와 없는 새 주소는 이유를 알리고, 그 규칙은 방문자를 옮기지 않거나 아래 주소만 옮긴다', async ({
  page,
  browser,
  signedIn,
}) => {
  const stamp = `${test.info().project.name}-${Date.now().toString(36)}`;
  const missing = `/moved-${stamp}`;
  const table = main(page).getByRole('table');
  const row = (path: string) =>
    table.getByRole('row').filter({ has: page.getByRole('rowheader', { name: path }) });
  const dialog = page.getByRole('dialog', { name: '규칙 추가' });
  const add = async (from: string, to: string, prefix = false) => {
    // 거절되면 대화상자가 열린 채로 남는다: 그대로 고쳐 다시 누른다
    if (!(await dialog.isVisible())) {
      await main(page).getByRole('button', { name: '규칙 추가' }).click();
    }
    await page.getByRole('textbox', { name: '옛 주소' }).fill(from);
    await page.getByRole('textbox', { name: '새 주소' }).fill(to);
    await page.getByRole('checkbox', { name: '아래 주소도 함께 옮기기' }).setChecked(prefix);
    await dialog.getByRole('button', { name: '규칙 추가' }).click();
  };
  const remove = async (path: string) => {
    await page.getByRole('button', { name: `${path} 관리` }).click();
    await page.getByRole('menuitem', { name: '규칙 삭제' }).click();
    await page.getByRole('alertdialog').getByRole('button', { name: '규칙 삭제' }).click();
    await expect(page.getByRole('button', { name: `${path} 관리` })).toHaveCount(0);
  };
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '옛 주소 연결')).click();
  await expect(h1(page, '옛 주소 연결')).toBeVisible();

  // 다른 사이트의 주소는 받지 않는다
  await add(missing, 'https://example.org/');
  await expect(dialog).toContainText('다른 사이트의 주소는 입력할 수 없습니다.');
  await expect(row(missing)).toHaveCount(0);

  // 지금 사용하는 주소: 아래의 없는 주소만 옮긴다
  await add('/history', '/about', true);
  await expect(main(page)).toContainText('이 규칙은 그 아래의 없는 주소에만 적용됩니다.');
  await expect(row('/history')).toContainText('아래의 없는 주소에만 적용');
  // 새 주소가 사이트에 없다
  await add(missing, `/nowhere-${stamp}`);
  await expect(main(page)).toContainText('지금 사이트에 없는 주소입니다. 맞는지 확인해 주세요.');
  await expect(row(missing)).toContainText('지금 사이트에 없는 주소');

  // 방문자: 있는 페이지는 그대로 열리고, 그 아래의 없는 주소만 새 자리로 간다
  const context = await browser.newContext({ locale: 'ko-KR' });
  const visitor = await context.newPage();
  expect((await visitor.goto('/history'))?.status()).toBe(200);
  await expect(visitor).toHaveURL(/\/history$/);
  const below = await visitor.request.get('/history/1990', { maxRedirects: 0 });
  expect(below.status()).toBe(301);
  expect(below.headers()['location']).toBe('/about/1990');
  // 없는 주소로 보내는 규칙은 방문자가 "없는 페이지" 안내를 본다. 되풀이해 옮기지 않는다
  expect((await visitor.goto(missing))?.status()).toBe(404);
  await expect(visitor).toHaveURL(new RegExp(`/nowhere-${stamp}$`));
  await expect(h1(visitor, '페이지를 찾을 수 없습니다')).toBeVisible();
  await context.close();

  await remove('/history');
  await remove(missing);
  expect((await page.request.get('/history/1990', { maxRedirects: 0 })).status()).toBe(404);
});

test('접속기록 점검: 실제 기록으로 요약을 보이고, 의견을 저장하면 점검 기록에 남는다', async ({
  page,
  signedIn,
}) => {
  const opinion = unique('이상 없음');
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '정기 점검')).click();
  await main(page).getByRole('link', { name: '접속기록 점검' }).click();
  await expect(h1(page, '접속기록 점검')).toBeVisible();
  // 앞서 점검했으면 저장 폼이 없다: 보이는 기간을 적용해 그 기간을 점검한다
  await main(page)
    .getByRole('search', { name: '점검 기간 변경' })
    .getByRole('button', { name: '적용' })
    .click();
  await expect(page.getByRole('table', { name: /이상 징후 종류별 건수/ })).toBeVisible();

  await page.getByRole('textbox', { name: '의견 (필수)' }).fill(opinion);
  await page.getByRole('checkbox', { name: '서버 접속기록을 운영 보고로 확인했습니다' }).check();
  await page.getByRole('button', { name: '점검 저장' }).click();
  await expect(actionStatus(page, '접속기록 점검을 저장했습니다.')).toBeInViewport();
  await expect(
    main(page).getByRole('heading', { name: '지금 점검할 접속기록이 없습니다' }),
  ).toBeVisible();
  await expect(page.getByRole('table', { name: /최근 접속기록 점검/ })).toContainText(opinion);
});

test('공개 목록: 검색어가 주소에 남고 서버가 거른 결과가 보인다. 영어판은 영어 글만 보인다', async ({
  page,
  signedIn,
}) => {
  const word = `찾을말${Date.now().toString(36)}`;
  const title = `${word} ${test.info().project.name} 글`;
  await loginAsAdmin(page, signedIn);
  await page.goto(`${ADMIN}/example-posts/new`);
  await expect(page.getByRole('textbox', { name: '본문' })).toBeVisible();
  await page.getByRole('textbox', { name: /^제목/ }).fill(title);
  await fillEvent(page);
  await page.getByRole('textbox', { name: '본문' }).click();
  await page.keyboard.type('검색으로 찾을 글입니다.');
  await page.getByRole('button', { name: '저장', exact: true }).click();
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  await page
    .getByRole('region', { name: '공개 상태' })
    .getByRole('button', { name: '공개', exact: true })
    .click();
  await expect(notices(page)).toContainText('공개했습니다.');

  await page.goto('/example-posts');
  await page.getByRole('searchbox').fill(word);
  await page.keyboard.press('Enter');
  await expect(page).toHaveURL(/[?&]q=/);
  const list = main(page)
    .getByRole('list')
    .filter({ has: page.getByRole('link', { name: title }) });
  await expect(list.getByRole('listitem')).toHaveCount(1);
  // 같은 주소를 서버에 바로 물어도(첫 HTML) 같은 결과다
  const html = await (
    await page.request.get(new URL(page.url()).pathname + new URL(page.url()).search)
  ).text();
  expect(html).toContain(title);

  // 한국어로 쓴 글은 영어판 목록에 없다
  expect(await (await page.request.get('/en/example-posts')).text()).not.toContain(title);
});
