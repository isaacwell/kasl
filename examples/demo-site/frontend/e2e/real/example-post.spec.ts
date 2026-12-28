import { fillEvent } from './admin-helpers.ts';
import type { Page } from '@playwright/test';
import { png } from '../helpers.ts';
import {
  ADMIN,
  editorArea,
  eicar,
  expect,
  h1,
  loginAsAdmin,
  main,
  notices,
  pdf,
  publishPanel,
  statusLine,
  test,
  toolbar,
  unique,
  SAVED_AT,
  actionStatus,
  menuLink,
} from './helpers.ts';

/*
 * 견본 게시물(게시물형)의 한살이를 실제 서버로 끝까지 본다:
 * 쓰기(본문, 이미지 올리기 → imgproxy가 사본을 만든다, 문서 첨부) → 미리 보기 → 공개 → 공개 화면과 첫 HTML → 수정 →
 * 휴지통 → 복구 → 영구 삭제. 그리고 예약 공개.
 */

const titleField = (page: Page) => page.getByRole('textbox', { name: /^제목/ });
const saveButton = (page: Page) => page.getByRole('button', { name: '저장', exact: true });
const postTable = (page: Page) => page.getByRole('table', { name: /행사 안내 목록/ });

/** 편집 화면 주소에서 글 번호를 읽는다 */
function postId(page: Page): string {
  const id = /\/example-posts\/(\d+)$/.exec(new URL(page.url()).pathname)?.[1];
  if (id === undefined) throw new Error(`편집 화면이 아닙니다: ${page.url()}`);
  return id;
}

/** 새 글을 써서 저장한다(임시 상태의 편집 화면에서 끝난다) */
async function createDraft(page: Page, title: string, body: string): Promise<string> {
  await (await menuLink(page, '행사 안내', { exact: true })).click();
  await page.getByRole('link', { name: '새 글' }).click();
  await expect(h1(page, '새 글')).toBeVisible();
  await expect(editorArea(page)).toBeVisible();
  await titleField(page).fill(title);
  await fillEvent(page);
  await editorArea(page).click();
  await page.keyboard.type(body);
  return title;
}

test('쓰기 → 이미지·첨부 → 미리 보기 → 공개 → 공개 화면 → 수정 → 휴지통 → 복구 → 영구 삭제', async ({
  page,
  browser,
  signedIn,
}) => {
  const title = unique('실제 서버 글');
  const bodyText = '실제 서버에 저장하는 본문 첫 문단입니다.';
  await loginAsAdmin(page, signedIn);
  await createDraft(page, title, bodyText);

  // 본문에 이미지 넣기: 실제 올리기 API → imgproxy가 보관본과 사본을 만든다
  await toolbar(page).getByRole('button', { name: '이미지', exact: true }).click();
  const imageDialog = page.getByRole('dialog', { name: '이미지 넣기' });
  await imageDialog
    .locator('input[type="file"]')
    .setInputFiles({ name: 'hall-2026.png', mimeType: 'image/png', buffer: png(1200, 800) });
  await expect(imageDialog.getByText(/hall-2026\.png, 가로 1200px, 세로 800px/)).toBeVisible();
  await imageDialog.getByLabel('대체 텍스트 입력').check();
  await imageDialog.getByRole('textbox', { name: /^대체 텍스트/ }).fill('회색 강당 전경 사진');
  await imageDialog.getByRole('button', { name: '넣기' }).click();
  await expect(imageDialog).toBeHidden();
  await expect(editorArea(page).locator('figure.kasl-image img')).toBeVisible();

  // 문서 첨부: 개발 환경의 테스트용 검사기를 거친다
  const attachments = page.getByRole('group', { name: '첨부 파일', exact: true });
  await attachments
    .locator('input[type="file"]')
    .setInputFiles({ name: '안내문.pdf', mimeType: 'application/pdf', buffer: pdf() });
  await expect(
    page.getByRole('list', { name: '첨부 파일 순서' }).getByRole('listitem'),
  ).toContainText('안내문.pdf');

  await saveButton(page).click();
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  await expect(notices(page)).toContainText('글을 만들었습니다. 아직 임시 저장 상태입니다.');
  await expect(statusLine(page)).toHaveText(/임시/);
  const id = postId(page);
  // 다시 불러온 편집 화면에 저장한 값이 그대로 있다
  await page.reload();
  await expect(titleField(page)).toHaveValue(title);
  await expect(page.getByLabel(/^행사 시작일/)).toHaveValue('2026-04-08');
  await expect(page.getByLabel(/^행사 종료일/)).toHaveValue('');
  await expect(page.getByRole('textbox', { name: /^행사 장소/ })).toHaveValue('대강당');
  await expect(editorArea(page)).toContainText(bodyText);
  await expect(editorArea(page).locator('figure.kasl-image img')).toBeVisible();
  await expect(
    page.getByRole('list', { name: '첨부 파일 순서' }).getByRole('listitem'),
  ).toContainText('안내문.pdf');

  // 임시 글은 공개 주소로 닿지 않는다
  expect((await page.request.get(`/example-posts/${id}`)).status()).toBe(404);
  expect((await page.request.get(`/api/public/example-posts/${id}`)).status()).toBe(404);

  // 미리 보기: 출력본이 그려지고 이미지가 서명된 임시 주소로 온다
  await page.getByRole('link', { name: '미리 보기' }).click();
  await expect(h1(page, title)).toBeVisible();
  await expect(page.getByRole('region', { name: '미리 보기' })).toContainText('임시');
  await expect(page.getByRole('article').getByRole('definition')).toHaveText([
    '2026. 4. 8.',
    '대강당',
  ]);
  const previewImage = page.getByRole('article').getByRole('img', { name: '회색 강당 전경 사진' });
  await expect(previewImage).toBeVisible();
  const previewSrc = (await previewImage.getAttribute('src')) ?? '';
  const previewResponse = await page.request.get(previewSrc);
  expect(previewResponse.status()).toBe(200);
  expect(previewResponse.headers()['content-type']).toMatch(/^image\//);
  expect(previewResponse.headers()['cache-control']).toContain('no-store');
  await page.getByRole('link', { name: '편집 화면으로 돌아가기' }).click();
  await expect(h1(page, '행사 안내 편집')).toBeVisible();

  // 공개
  await publishPanel(page).getByRole('button', { name: '공개', exact: true }).click();
  await expect(statusLine(page)).toHaveText(/공개\s*게시 시각/);
  await expect(notices(page)).toContainText('공개했습니다. 방문자에게 보입니다.');

  // 공개 화면: 로그인하지 않은 새 브라우저로 본다
  const visitorContext = await browser.newContext({ locale: 'ko-KR' });
  const visitor = await visitorContext.newPage();
  const apiCalls: string[] = [];
  visitor.on('request', (request) => {
    const url = new URL(request.url());
    // 본문 뒤 댓글은 첫 HTML에 넣지 않고 화면이 불러온다: 글의 초기 데이터와 따로 센다
    if (url.pathname.startsWith('/api/') && !url.pathname.startsWith('/api/public/comments')) {
      apiCalls.push(url.pathname);
    }
  });
  const detail = await visitor.goto(`/example-posts/${id}`);
  expect(detail?.status()).toBe(200);
  const html = (await detail?.text()) ?? '';
  // 첫 HTML에 제목·본문·og·초기 데이터가 들어 있다
  expect(html).toMatch(new RegExp(`<title>${title}( - [^<]+)?</title>`));
  expect(html).toContain('data-kasl-ssr');
  expect(html).toContain(bodyText);
  expect(html).toContain('<p>행사 날짜: 2026. 4. 8.</p>');
  expect(html).toContain('<p>장소: 대강당</p>');
  expect(html).toContain(`<meta property="og:title" content="${title}"`);
  expect(html).toContain('id="kasl-data"');
  await expect(visitor.locator('#root [data-kasl-ssr]')).toHaveCount(0);
  await expect(h1(visitor, title)).toBeVisible();
  await expect(visitor.getByRole('main')).toContainText(bodyText);
  await expect(visitor.getByRole('article').getByRole('term')).toHaveText(['행사 날짜', '장소']);
  await expect(visitor.getByRole('article').getByRole('definition')).toHaveText([
    '2026. 4. 8.',
    '대강당',
  ]);
  const publicImage = visitor.getByRole('main').getByRole('img', { name: '회색 강당 전경 사진' });
  await expect(publicImage).toBeVisible();
  // 공개 이미지는 서명 없는 주소의 사본이고 실제로 내려온다(imgproxy가 만든 파일)
  const publicSrc = (await publicImage.getAttribute('src')) ?? '';
  expect(publicSrc).not.toContain('sig=');
  const imageResponse = await visitor.request.get(publicSrc);
  expect(imageResponse.status()).toBe(200);
  expect(imageResponse.headers()['content-type']).toMatch(/^image\//);
  expect((await imageResponse.body()).length).toBeGreaterThan(100);
  // 첨부 문서를 내려받을 수 있다
  const attachment = visitor.getByRole('main').getByRole('link', { name: /안내문\.pdf/ });
  await expect(attachment).toBeVisible();
  const attachmentResponse = await visitor.request.get(
    (await attachment.getAttribute('href')) ?? '',
  );
  expect(attachmentResponse.status()).toBe(200);
  expect(attachmentResponse.headers()['content-disposition']).toContain('attachment');
  await visitor.waitForLoadState('networkidle');
  // 초기 데이터로 그렸다: 공개 API를 다시 부르지 않았다
  expect(apiCalls).toEqual([]);

  // 목록에도 보이고, 목록에서 상세로 이동한다(이때는 API를 부른다)
  await visitor.goto('/example-posts');
  await visitor.getByRole('main').getByRole('link', { name: title }).click();
  await expect(h1(visitor, title)).toBeVisible();
  await expect(visitor).toHaveTitle(new RegExp(`^${title}`));

  // 수정: 제목과 종료일을 고쳐 저장하면 공개 화면에 반영된다
  const edited = `${title} (수정)`;
  await titleField(page).fill(edited);
  await page.getByLabel(/^행사 종료일/).fill('2026-04-09');
  await saveButton(page).click();
  await expect(actionStatus(page, SAVED_AT)).toBeVisible();
  await visitor.goto(`/example-posts/${id}`);
  await expect(h1(visitor, edited)).toBeVisible();
  await expect(visitor.getByRole('article').getByRole('definition').first()).toHaveText(
    '2026. 4. 8. ~ 2026. 4. 9.',
  );

  // 휴지통으로: 공개 화면에서 사라진다(404 상태 코드)
  await page.getByRole('button', { name: '휴지통으로' }).click();
  await page
    .getByRole('alertdialog', { name: '휴지통으로 옮기기' })
    .getByRole('button', { name: '휴지통으로 옮기기' })
    .click();
  await expect(h1(page, '행사 안내')).toBeVisible();
  await expect(notices(page)).toContainText(`"${edited}"을 휴지통으로 옮겼습니다.`);
  expect((await visitor.request.get(`/example-posts/${id}`)).status()).toBe(404);
  expect((await visitor.request.get(publicSrc)).status()).toBe(404);

  // 복구: 다시 공개되지는 않는다(숨김)
  await (await menuLink(page, '휴지통')).click();
  await expect(h1(page, '휴지통')).toBeVisible();
  await page.getByRole('button', { name: `${edited} 관리` }).click();
  await page.getByRole('menuitem', { name: '복구' }).click();
  await expect(notices(page)).toContainText(`"${edited}"을 복구했습니다.`);
  await (await menuLink(page, '행사 안내', { exact: true })).click();
  await expect(postTable(page).getByRole('row').filter({ hasText: edited })).toContainText('숨김');
  expect((await visitor.request.get(`/example-posts/${id}`)).status()).toBe(404);

  // 다시 휴지통으로 옮기고 영구 삭제한다(최고관리자)
  await postTable(page)
    .getByRole('button', { name: `${edited} 관리` })
    .click();
  await page.getByRole('menuitem', { name: '휴지통으로' }).click();
  await page
    .getByRole('alertdialog', { name: '휴지통으로 옮기기' })
    .getByRole('button', { name: '휴지통으로 옮기기' })
    .click();
  await expect(notices(page)).toContainText(`"${edited}"을 휴지통으로 옮겼습니다.`);
  await (await menuLink(page, '휴지통')).click();
  await page.getByRole('button', { name: `${edited} 관리` }).click();
  await page.getByRole('menuitem', { name: '영구 삭제' }).click();
  await page
    .getByRole('alertdialog', { name: '영구 삭제' })
    .getByRole('button', { name: '영구 삭제' })
    .click();
  await expect(notices(page)).toContainText(`"${edited}"을 영구 삭제했습니다.`);
  await expect(page.getByRole('button', { name: `${edited} 관리` })).toHaveCount(0);
  expect((await page.request.get(`/api/admin/example-posts/${id}`)).status()).toBe(404);

  await visitorContext.close();
});

test('예약 공개: 예약한 글은 시각 전에는 공개되지 않고, 예약을 취소할 수 있다', async ({
  page,
  signedIn,
}) => {
  const title = unique('예약 글');
  await loginAsAdmin(page, signedIn);
  await createDraft(page, title, '예약해 둘 본문입니다.');
  await saveButton(page).click();
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  const id = postId(page);

  const group = publishPanel(page).getByRole('group', { name: '예약 공개 시각' });
  const day = new Date(Date.now() + 9 * 60 * 60 * 1000 + 2 * 24 * 60 * 60 * 1000)
    .toISOString()
    .slice(0, 10);
  await publishPanel(page).getByRole('button', { name: '예약 공개' }).click();
  await group.getByLabel(/^날짜/).fill(day);
  await group.getByLabel(/^시각/).fill('09:30');
  await page.keyboard.press('Enter');

  await expect(statusLine(page)).toHaveText(/예약\s*예약 시각 .*오전 9:30/);
  await expect(notices(page)).toContainText(/오전 9:30에 공개하도록 예약했습니다\./);
  expect((await page.request.get(`/example-posts/${id}`)).status()).toBe(404);
  // 목록에서도 예약으로 보인다
  await page.goto(`${ADMIN}/example-posts`);
  await expect(postTable(page).getByRole('row').filter({ hasText: title })).toContainText(
    /예약\s*예약 시각/,
  );

  await postTable(page).getByRole('link', { name: title }).click();
  await publishPanel(page).getByRole('button', { name: '예약 취소' }).click();
  await expect(statusLine(page)).toHaveText(/임시/);
});

test('예약 공개: 예약한 시각이 되면 서버의 예약 작업이 공개하고, 공개 화면과 sitemap에 나온다', async ({
  page,
  signedIn,
}) => {
  // 예약 작업은 매분 5초에 돈다(`ContentScheduledJobs`). 시계를 속이지 않고 가장 가까운 분으로 예약해 그때까지 기다린다
  test.setTimeout(240_000);
  const title = unique('곧 공개될 예약 글');
  await loginAsAdmin(page, signedIn);
  await createDraft(page, title, '예약한 시각에 공개될 본문입니다.');
  await saveButton(page).click();
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  const id = postId(page);

  // 다음 분(초가 40을 넘었으면 그다음 분)의 한국 시간. 화면의 칸은 분 단위다
  const now = new Date();
  const at = new Date(now.getTime() + (now.getSeconds() > 40 ? 120_000 : 60_000));
  at.setSeconds(0, 0);
  const kst = new Date(at.getTime() + 9 * 60 * 60 * 1000).toISOString();
  const group = publishPanel(page).getByRole('group', { name: '예약 공개 시각' });
  await publishPanel(page).getByRole('button', { name: '예약 공개' }).click();
  await group.getByLabel(/^날짜/).fill(kst.slice(0, 10));
  await group.getByLabel(/^시각/).fill(kst.slice(11, 16));
  await page.keyboard.press('Enter');
  await expect(statusLine(page)).toHaveText(/예약\s*예약 시각/);

  // 시각 전에는 공개 화면에 없다
  expect(at.getTime()).toBeGreaterThan(Date.now());
  expect((await page.request.get(`/example-posts/${id}`)).status()).toBe(404);

  // 시각이 지나면 예약 작업이 공개한다(늦어도 예약 시각 다음의 매분 5초)
  await expect
    .poll(async () => (await page.request.get(`/example-posts/${id}`)).status(), {
      message: '예약한 글의 공개',
      timeout: 180_000,
      intervals: [5_000],
    })
    .toBe(200);
  expect(Date.now()).toBeGreaterThanOrEqual(at.getTime());
  expect(await (await page.request.get(`/example-posts/${id}`)).text()).toContain(title);
  await expect
    .poll(async () => (await page.request.get('/sitemap.xml')).text(), { message: 'sitemap 반영' })
    .toContain(`/example-posts/${id}`);
  // 관리자 화면에도 공개로 보이고, 방문자의 목록에 나온다
  await page.reload();
  await expect(statusLine(page)).toHaveText(/공개/);
  await page.goto('/example-posts');
  await expect(main(page).getByRole('link', { name: title })).toBeVisible();
});

test('제목과 본문이 비면 서버에 보내지 않고 칸 옆에 이유를 보인다', async ({ page, signedIn }) => {
  await loginAsAdmin(page, signedIn);
  await page.goto(`${ADMIN}/example-posts/new`);
  await expect(editorArea(page)).toBeVisible();

  await saveButton(page).click();
  await expect(titleField(page)).toBeFocused();
  await expect(titleField(page)).toHaveAccessibleDescription(/제목을 입력해 주세요\./);
  await expect(main(page)).toBeVisible();
});

test('문서 첨부의 업로드 검사: 악성프로그램 테스트 파일(EICAR)은 거부한다', async ({
  page,
  signedIn,
}) => {
  // 실시간 검사를 하는 백신(Windows의 V3 등)이 앱의 임시 파일을 먼저 지우거나 막아도 같은 422 blocked다
  await loginAsAdmin(page, signedIn);
  await page.goto(`${ADMIN}/example-posts/new`);
  await expect(editorArea(page)).toBeVisible();
  const attachments = page.getByRole('group', { name: '첨부 파일', exact: true });
  const refused = page.waitForResponse((response) =>
    response.url().endsWith('/api/admin/files/documents'),
  );
  await attachments
    .locator('input[type="file"]')
    .setInputFiles({ name: '시험.txt', mimeType: 'text/plain', buffer: eicar() });

  const response = await refused;
  expect(response.status()).toBe(422);
  expect(((await response.json()) as { code: string }).code).toBe('blocked');
  await expect(attachments).toContainText('보안 검사에서 차단된 파일입니다.');
  await expect(page.getByRole('list', { name: '첨부 파일 순서' })).toHaveCount(0);
});

test('태그와 RSS: 편집 화면의 태그 칸 → 공개 → 상세의 태그 → 태그별 목록, 피드에 요약만', async ({
  page,
  browser,
  signedIn,
}) => {
  const title = unique('태그 글');
  // 태그는 30자까지라 짧게 만든다(실행마다 다르다)
  const tag = `태그${Math.random().toString(36).slice(2, 10)}`;
  const draftTag = `임시${Math.random().toString(36).slice(2, 10)}`;
  await loginAsAdmin(page, signedIn);
  await createDraft(page, title, '태그와 피드를 보는 글의 본문입니다.');

  // 태그 칸: 글자를 치고 Enter로 붙인다. 붙인 태그는 이름 있는 목록에 보인다
  const tagInput = page.getByRole('combobox', { name: '태그' });
  await tagInput.fill(`  #${tag} `);
  await tagInput.press('Enter');
  await expect(page.getByRole('list', { name: '붙인 태그 1개' })).toContainText(tag);
  await saveButton(page).click();
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  const id = postId(page);
  await publishPanel(page).getByRole('button', { name: '공개', exact: true }).click();
  await expect(statusLine(page)).toHaveText(/공개\s*게시 시각/);

  // 임시 글에만 붙은 태그는 공개 쪽 어디에도 나오지 않는다
  await createDraft(page, unique('임시 글'), '아직 공개하지 않은 글입니다.');
  await page.getByRole('combobox', { name: '태그' }).fill(draftTag);
  await page.getByRole('button', { name: '태그 추가' }).click();
  await saveButton(page).click();
  await expect(h1(page, '행사 안내 편집')).toBeVisible();

  const visitorContext = await browser.newContext({ locale: 'ko-KR' });
  const visitor = await visitorContext.newPage();
  await visitor.goto(`/example-posts/${id}`);
  const tags = visitor.getByRole('list', { name: '태그' });
  await expect(tags.getByRole('link', { name: tag })).toBeVisible();
  await tags.getByRole('link', { name: tag }).click();
  await expect(h1(visitor, `태그: ${tag}`)).toBeVisible();
  await expect(visitor.getByRole('main').getByRole('link', { name: title })).toBeVisible();
  const tagPage = await visitor.request.get(`/example-posts/tags/${encodeURIComponent(tag)}`);
  expect(tagPage.status()).toBe(200);
  // 태그 화면은 색인하지 않는다(운영은 "noindex, follow", 개발 환경은 사이트 전체가 "noindex")
  expect(await tagPage.text()).toContain('<meta name="robots" content="noindex');
  expect(
    (await visitor.request.get(`/example-posts/tags/${encodeURIComponent(draftTag)}`)).status(),
  ).toBe(404);
  const tagList = await (await visitor.request.get('/api/public/example-posts/tags')).text();
  expect(tagList).toContain(tag);
  expect(tagList).not.toContain(draftTag);

  // RSS: 목록이 피드를 알리고, 피드에는 공개 글의 요약과 태그가 실린다
  const listHtml = await (await visitor.request.get('/example-posts')).text();
  expect(listHtml).toContain('<link rel="alternate" type="application/rss+xml"');
  const feed = await visitor.request.get('/example-posts/rss.xml');
  expect(feed.status()).toBe(200);
  expect(feed.headers()['content-type']).toBe('application/rss+xml;charset=UTF-8');
  const xml = await feed.text();
  expect(xml).toContain(`<title>${title}</title>`);
  expect(xml).toContain(`<category>${tag}</category>`);
  expect(xml).toContain(
    '<description>행사 날짜: 2026. 4. 8. / 장소: 대강당 / 태그와 피드를 보는 글의 본문입니다.</description>',
  );
  expect(xml).not.toContain('아직 공개하지 않은 글입니다.');
  await visitorContext.close();
});
