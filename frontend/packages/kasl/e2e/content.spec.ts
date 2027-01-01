import { type Locator, type Page, expect, test } from '@playwright/test';
import type { FakeWorldPatch } from '../styleguide/fake-api.ts';
import {
  END_OF_DOCUMENT,
  LOCALHOST,
  expectNoViolations,
  h1,
  liveRegion,
  openForAxe,
  openLoggedIn,
  present,
  tabTo,
  useTheme,
  world,
  menuLink,
} from './auth-helpers.ts';
import { holdEditorBundle } from './editor-helpers.ts';
import { PDF, png } from './file-fixtures.ts';

/**
 * 콘텐츠 관리 부품의 E2E. 견본 화면(`styleguide/ContentGuide.tsx`)이 가짜 API의 견본 게시물·정렬 항목에 이어져 있다.
 * - `/content?post=<id>`: 편집 폼(제목, 본문, 첨부, 저장 줄, 나가기 경고)과 공개 상태 부품, 이미지 자리 칸, 목록 틀, 순서 저장
 * - `/content/preview/<id>`: 미리 보기 틀과 본문 출력 스타일
 *
 * 견본 게시물(`fake-content.ts`): 26 임시, 25 예약, 24 공개(본문 견본), 21 숨김, 23 설명 요청 이미지가 있는 임시, 22 첨부 2건.
 */
test.use({ baseURL: LOCALHOST });

const DAY = 24 * 60 * 60 * 1000;
const POSTS = '/api/admin/example-posts';
const ITEMS = '/api/admin/example-ordered-items';

const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });
const panel = (page: Page) => page.getByRole('region', { name: '공개 상태' });
const form = (page: Page) => page.getByRole('form', { name: '행사 안내 편집' });
const titleField = (page: Page) => form(page).getByRole('textbox', { name: /^제목/ });
const editorArea = (page: Page) => page.getByRole('textbox', { name: '본문', exact: true });
const bodyGroup = (page: Page) => page.locator('[data-kasl-body-field]');
const section = (page: Page, title: string) => page.locator(`[data-section="${title}"]`);
const attachmentsInput = (page: Page) =>
  page.locator('[data-kasl-attachments-field] input[type="file"]');
const attachmentList = (page: Page) => page.getByRole('list', { name: '첨부 파일 순서' });
const imageField = (page: Page) => page.getByRole('group', { name: '대표 이미지' });
const imageInput = (page: Page) => page.locator('[data-kasl-image-slot-field] input[type="file"]');
const postTable = (page: Page) => page.getByRole('table', { name: /행사 안내/ });
const orderList = (page: Page) => page.getByRole('list', { name: '사업 순서' });
const saveButton = (page: Page) => form(page).getByRole('button', { name: '저장', exact: true });

/** 탭 저장소에 자동 저장한 본문 작성분의 키 */
const draftKeys = (page: Page) =>
  page.evaluate(() =>
    Object.keys(sessionStorage).filter((key) => key.startsWith('kasl-admin-draft:')),
  );
/** 저장하지 않은 작성 내용의 복구를 묻는 안내 상자 */
const draftPrompt = (page: Page) => page.locator('[data-kasl-body-draft]');

/** 공개 상태 부품의 상태 줄(상태 이름과 설명). 상태가 바뀌면 초점이 여기로 온다 */
const statusLine = (page: Page) => panel(page).locator('p[tabindex="-1"]');

interface PostDetail {
  title: string;
  status: string;
  scheduledAt: string | null;
  publishedAt: string | null;
  version: number;
  body: { html: string };
  attachments: { name: string }[];
}

/** 가짜 서버에 저장된 견본 게시물 */
async function serverPost(page: Page, id: number): Promise<PostDetail> {
  const response = await page.request.get(`${POSTS}/${id}`);
  expect(response.status()).toBe(200);
  return (await response.json()) as PostDetail;
}

/** 견본 화면을 그 견본 게시물로 연다. 편집 폼과 공개 상태 부품이 그려질 때까지 기다린다 */
async function openContent(page: Page, post = 26, patch: FakeWorldPatch = {}): Promise<void> {
  await openLoggedIn(page, `/content?post=${post}`, patch);
  await expect(panel(page)).toBeVisible();
  await expect(editorArea(page)).toBeVisible();
}

/** 한국 시간의 날짜(`2026-12-01`). 오늘에서 `days`일 뒤 */
function kstDate(days: number): string {
  return new Date(Date.now() + 9 * 60 * 60 * 1000 + days * DAY).toISOString().slice(0, 10);
}

/**
 * Tab으로 제목 칸에 가서 끝에 글자를 덧붙인다. Tab으로 들어가면 칸의 글이 모두 선택되므로 먼저 →로 선택을 끝으로 접는다
 * (End는 macOS에서 커서를 옮기지 않는다)
 */
async function appendToTitle(page: Page, text: string): Promise<void> {
  await tabTo(page, titleField(page));
  await page.keyboard.press('ArrowRight');
  await page.keyboard.type(text);
}

/** Tab(지금 초점보다 앞에 있는 것은 Shift+Tab)으로 그 버튼까지 가서 Enter로 누른다 */
async function pressButton(
  page: Page,
  button: Locator,
  key: 'Tab' | 'Shift+Tab' = 'Tab',
): Promise<void> {
  await tabTo(page, button, key);
  await page.keyboard.press('Enter');
}

/**
 * Tab으로 날짜·시각 칸에 가서 값을 넣는다. 칸 안의 조각(연·월·일, 오전/오후)을 치는 방식은 브라우저마다 달라
 * 값은 한 번에 넣는다(마우스는 쓰지 않는다).
 */
async function fillSchedule(
  page: Page,
  date: string,
  time: string,
  toDate: 'Tab' | 'Shift+Tab' = 'Tab',
): Promise<void> {
  const group = panel(page).getByRole('group', { name: '예약 공개 시각' });
  await tabTo(page, group.getByLabel(/^날짜/), toDate);
  await group.getByLabel(/^날짜/).fill(date);
  await tabTo(page, group.getByLabel(/^시각/));
  await group.getByLabel(/^시각/).fill(time);
}

test.describe('공개 상태 부품', () => {
  test('키보드만으로: 임시 글을 공개하고, 숨기고, 임시로 되돌린다. 상태가 글자와 aria-live로 전해지고 초점이 상태 줄로 간다', async ({
    page,
  }) => {
    await openContent(page);
    await expect(statusLine(page)).toHaveText(/임시 저장\s*아직 방문자에게 표시되지 않습니다\./);

    await pressButton(page, panel(page).getByRole('button', { name: '공개', exact: true }));

    await expect(statusLine(page)).toHaveText(/공개\s*게시 시각 \d{4}\. \d{1,2}\. \d{1,2}\..*\d/);
    await expect(statusLine(page)).toBeFocused();
    await expect(notices(page)).toContainText('공개했습니다. 방문자에게 표시됩니다.');
    await expect(liveRegion(page)).toHaveText(/공개했습니다\. 방문자에게 표시됩니다\./);
    expect((await serverPost(page, 26)).status).toBe('PUBLISHED');
    // 상태에 따라 할 수 있는 일이 달라진다
    await expect(panel(page).getByRole('button')).toHaveText([
      '숨김으로 변경',
      '임시 저장 상태로 되돌리기',
    ]);

    await pressButton(page, panel(page).getByRole('button', { name: '숨김으로 변경' }));

    await expect(statusLine(page)).toHaveText(
      /숨김\s*공개를 내린 글입니다\. 방문자에게 표시되지 않습니다\./,
    );
    await expect(statusLine(page)).toBeFocused();
    await expect(liveRegion(page)).toHaveText(
      /숨김으로 변경했습니다\. 방문자에게 표시되지 않습니다\./,
    );
    expect((await serverPost(page, 26)).status).toBe('HIDDEN');
    await expect(panel(page).getByRole('button')).toHaveText([
      '다시 공개',
      '예약 공개',
      '임시 저장 상태로 되돌리기',
    ]);

    await pressButton(page, panel(page).getByRole('button', { name: '임시 저장 상태로 되돌리기' }));

    await expect(statusLine(page)).toHaveText(/임시 저장\s*아직 방문자에게 표시되지 않습니다\./);
    await expect(notices(page)).toContainText(
      '임시 저장 상태로 되돌렸습니다. 방문자에게 표시되지 않습니다.',
    );
    const saved = await serverPost(page, 26);
    expect(saved.status).toBe('DRAFT');
    // 처음 공개한 시각은 남는다
    expect(saved.publishedAt).not.toBeNull();
  });

  test('키보드만으로: 예약 공개. 빈 칸과 지난 시각은 칸 옆 오류로 거부하고, 예약한 뒤 취소한다', async ({
    page,
  }) => {
    await openContent(page);
    const schedule = panel(page).getByRole('button', { name: '예약 공개' });
    const group = panel(page).getByRole('group', { name: '예약 공개 시각' });
    await expect(schedule).toHaveAttribute('aria-expanded', 'false');

    await pressButton(page, schedule);

    await expect(schedule).toHaveAttribute('aria-expanded', 'true');
    await expect(group).toContainText('그 시각에 자동으로 공개됩니다.');
    const date = group.getByLabel(/^날짜/);
    const time = group.getByLabel(/^시각/);

    // 빈 채로 예약하면 두 칸에 오류가 붙고 첫 오류 칸으로 초점이 간다
    await pressButton(page, group.getByRole('button', { name: '예약하기' }));
    await expect(date).toBeFocused();
    await expect(date).toHaveAttribute('aria-invalid', 'true');
    await expect(date).toHaveAccessibleDescription(/공개할 날짜를 입력해 주세요\./);
    await expect(time).toHaveAccessibleDescription(/공개할 시각을 입력해 주세요\./);
    await expect(page.locator('[data-kasl-live] [role="alert"]')).toHaveText(
      '공개할 날짜를 입력해 주세요.',
    );

    // 지난 시각
    await fillSchedule(page, kstDate(-1), '09:30');
    await pressButton(page, group.getByRole('button', { name: '예약하기' }));
    await expect(time).toBeFocused();
    await expect(time).toHaveAttribute('aria-invalid', 'true');
    await expect(time).toHaveAccessibleDescription(
      /이미 지난 시각입니다\. 지금보다 뒤의 시각을 입력해 주세요\./,
    );
    await expect(date).not.toHaveAttribute('aria-invalid', 'true');
    expect((await serverPost(page, 26)).status).toBe('DRAFT');

    // 뒤의 시각: 칸에서 Enter로 예약한다
    const day = kstDate(2);
    await fillSchedule(page, day, '09:30', 'Shift+Tab');
    await page.keyboard.press('Enter');

    await expect(statusLine(page)).toHaveText(/예약\s*예약 시각 .*오전 9:30/);
    await expect(statusLine(page)).toBeFocused();
    await expect(notices(page)).toContainText(/오전 9:30에 공개하도록 예약했습니다\./);
    await expect(group).toBeHidden();
    const scheduled = await serverPost(page, 26);
    expect(scheduled.status).toBe('SCHEDULED');
    // 입력한 한국 시간 09:30은 UTC 00:30이다
    expect(scheduled.scheduledAt).toBe(`${day}T00:30:00.000Z`);
    await expect(panel(page).getByRole('button')).toHaveText([
      '지금 공개',
      '예약 시각 변경',
      '예약 취소',
    ]);

    // 예약 시각 바꾸기는 걸려 있는 시각에서 시작한다
    await pressButton(page, panel(page).getByRole('button', { name: '예약 시각 변경' }));
    await expect(date).toHaveValue(day);
    await expect(time).toHaveValue('09:30');

    await pressButton(page, panel(page).getByRole('button', { name: '예약 취소' }));

    await expect(statusLine(page)).toHaveText(/임시 저장\s*아직 방문자에게 표시되지 않습니다\./);
    await expect(notices(page)).toContainText('예약을 취소했습니다. 임시 저장 상태입니다.');
    const canceled = await serverPost(page, 26);
    expect(canceled.status).toBe('DRAFT');
    expect(canceled.scheduledAt).toBeNull();
  });

  test('예약 시각이 지난 글은 다시 열면 공개로 보인다', async ({ page }) => {
    await openContent(page, 25);
    await expect(statusLine(page)).toHaveText(/예약\s*예약 시각/);

    await world(page, { scheduleDue: 25 });
    await page.reload();

    await expect(statusLine(page)).toHaveText(/공개\s*게시 시각/);
  });

  test('설명이 필요한 이미지가 있는 글: 수를 미리 알리고, 공개하면 거부 안내와 함께 그 이미지로 갈 수 있다', async ({
    page,
  }) => {
    await openContent(page, 23);
    await expect(panel(page)).toContainText(
      '설명이 필요한 이미지 1개가 있습니다. 설명을 채워야 공개할 수 있습니다.',
    );

    await pressButton(page, panel(page).getByRole('button', { name: '공개', exact: true }));

    const refusal =
      '설명이 필요한 이미지 1개가 있어 공개하지 못했습니다. 이미지 설명을 채우고 저장한 뒤 다시 공개해 주세요.';
    await expect(panel(page)).toContainText(refusal);
    await expect(page.locator('[data-kasl-live] [role="alert"]')).toHaveText(refusal);
    await expect(statusLine(page)).toHaveText(/임시/);
    expect((await serverPost(page, 23)).status).toBe('DRAFT');

    await pressButton(
      page,
      panel(page).getByRole('button', { name: '해당 이미지로 이동' }),
      'Shift+Tab',
    );

    // 본문의 그 이미지가 골라지고 초점이 편집 영역으로 간다
    await expect(editorArea(page)).toBeFocused();
    await expect(editorArea(page).locator('figure.kasl-image.is-selected')).toContainText(
      'IMG_0042.jpg — 설명 요청됨 (공개할 수 없음)',
    );
  });

  test('다른 관리자가 먼저 수정했으면(409) 저절로 다시 불러오지 않고, [최신 내용 다시 불러오기]를 누른 뒤에 다시 할 수 있다', async ({
    page,
  }) => {
    await openContent(page);
    await world(page, { touchPost: 26 });
    const publish = panel(page).getByRole('button', { name: '공개', exact: true });

    await pressButton(page, publish);

    await expect(panel(page)).toContainText('다른 곳에서 먼저 수정했습니다.');
    await expect(panel(page)).toContainText(
      '최신 내용을 다시 불러오면 이 화면에 입력한 내용은 사라지니',
    );
    await expect(page.locator('[data-kasl-live] [role="alert"]')).toHaveText(
      /다른 곳에서 먼저 수정했습니다\./,
    );
    await expect(statusLine(page)).toHaveText(/임시/);
    // 다시 불러오기 전에는 상태를 바꿀 수 없다(버튼은 초점을 받지만 쓸 수 없는 상태다)
    await expect(publish).toHaveAttribute('aria-disabled', 'true');
    await expect(publish).toBeFocused();
    await page.keyboard.press('Enter');
    expect((await serverPost(page, 26)).status).toBe('DRAFT');

    await pressButton(
      page,
      panel(page).getByRole('button', { name: '최신 내용 다시 불러오기' }),
      'Shift+Tab',
    );

    await expect(panel(page).getByText('다른 곳에서 먼저 수정했습니다.')).toHaveCount(0);
    await expect(publish).not.toHaveAttribute('aria-disabled', 'true');
    await pressButton(page, publish);
    await expect(statusLine(page)).toHaveText(/공개\s*게시 시각/);
    expect((await serverPost(page, 26)).status).toBe('PUBLISHED');
  });

  test('저장하지 않은 변경이 있으면 먼저 저장하라고 알리고 상태를 바꾸지 않는다', async ({
    page,
  }) => {
    await openContent(page);
    await appendToTitle(page, ' (수정)');

    await expect(panel(page)).toContainText(
      '저장하지 않은 변경이 있습니다. 먼저 저장한 뒤 공개 상태를 변경해 주세요.',
    );
    const publish = panel(page).getByRole('button', { name: '공개', exact: true });
    await expect(publish).toHaveAttribute('aria-disabled', 'true');
    await pressButton(page, publish);

    await expect(page.locator('[data-kasl-live] [role="alert"]')).toHaveText(
      '저장하지 않은 변경이 있습니다. 먼저 저장한 뒤 공개 상태를 변경해 주세요.',
    );
    expect((await serverPost(page, 26)).status).toBe('DRAFT');
  });

  test('수정 권한이 없으면 버튼을 쓸 수 없고 이유를 글로 적는다', async ({ page }) => {
    await openContent(page, 26, { superAdmin: false, permissions: ['example-post:VIEW'] });

    await expect(panel(page)).toContainText('공개 상태를 변경할 권한이 없습니다.');
    const publish = panel(page).getByRole('button', { name: '공개', exact: true });
    await expect(publish).toHaveAttribute('aria-disabled', 'true');
    await pressButton(page, publish);

    await expect(page.locator('[data-kasl-live] [role="alert"]')).toHaveText(
      '공개 상태를 변경할 권한이 없습니다.',
    );
    expect((await serverPost(page, 26)).status).toBe('DRAFT');
    await expect(form(page)).toContainText('수정 권한이 없어 저장할 수 없습니다.');
    await expect(saveButton(page)).toHaveAttribute('aria-disabled', 'true');
  });
});

test.describe('본문 편집 폼', () => {
  test('키보드만으로: 제목과 본문을 고쳐 저장하면 서버에 저장되고, 저장 뒤에는 공개 상태를 바꿀 수 있다', async ({
    page,
  }) => {
    await openContent(page);
    const before = await serverPost(page, 26);

    await appendToTitle(page, ' (수정)');
    await tabTo(page, editorArea(page));
    await page.keyboard.press(END_OF_DOCUMENT);
    await page.keyboard.press('Enter');
    await page.keyboard.type('키보드로 더한 문단입니다.');
    await pressButton(page, saveButton(page));

    await expect(notices(page)).toContainText('저장했습니다.');
    const saved = await serverPost(page, 26);
    expect(saved.title).toBe(`${before.title} (수정)`);
    expect(saved.body.html).toBe(`${before.body.html}<p>키보드로 더한 문단입니다.</p>`);
    expect(saved.version).toBe(before.version + 1);
    // 저장했으므로 "먼저 저장" 안내가 사라지고 공개할 수 있다
    await expect(panel(page).getByText(/저장하지 않은 변경이 있습니다/)).toHaveCount(0);
    await pressButton(page, panel(page).getByRole('button', { name: '공개', exact: true }));
    await expect(statusLine(page)).toHaveText(/공개\s*게시 시각/);
  });

  test('제목이 비면 저장하지 않고 칸 옆에 오류를 보이며 초점을 그 칸으로 옮긴다', async ({
    page,
  }) => {
    await openContent(page);
    const before = await serverPost(page, 26);

    await tabTo(page, titleField(page));
    await page.keyboard.press('ControlOrMeta+a');
    await page.keyboard.press('Delete');
    await pressButton(page, saveButton(page));

    await expect(titleField(page)).toBeFocused();
    await expect(titleField(page)).toHaveAccessibleDescription(/제목을 입력해 주세요\./);
    expect((await serverPost(page, 26)).version).toBe(before.version);
  });

  test('본문이 비면 저장하지 않고 본문 칸 아래에 이유를 보이며 초점을 편집 영역으로 옮긴다', async ({
    page,
  }) => {
    await openContent(page);
    const before = await serverPost(page, 26);

    await tabTo(page, editorArea(page));
    await page.keyboard.press('ControlOrMeta+a');
    await page.keyboard.press('Delete');
    await pressButton(page, saveButton(page));

    await expect(bodyGroup(page)).toContainText(
      '본문 입력란이 비어 있습니다. 내용을 입력해 주세요.',
    );
    await expect(bodyGroup(page)).toHaveAccessibleDescription(/본문 입력란이 비어 있습니다\./);
    // 빈 본문의 저장 전 검사는 "문제가 없습니다"가 아니다(위 오류와 반대로 읽힌다)
    const issues = bodyGroup(page).getByRole('region', { name: /저장 전 검사/ });
    await expect(issues).toContainText('내용을 입력하면 검사합니다');
    await expect(issues).not.toContainText('문제가 없습니다');
    await expect(editorArea(page)).toBeFocused();
    expect((await serverPost(page, 26)).version).toBe(before.version);
  });

  test('서버가 본문을 거부하면(400 body.html) 서버의 이유와 고칠 방법을 본문 칸 아래에 보이고 초점을 본문으로 옮긴다', async ({
    page,
  }) => {
    await openContent(page);
    const before = await serverPost(page, 26);
    // 화면의 검사를 지나친 본문이 서버에서 걸리는 상황: 보내는 본문을 제목 없는 표로 바꿔 가짜 서버의 검사에 걸리게 한다
    await page.route(`**${POSTS}/26`, async (route) => {
      if (route.request().method() !== 'PUT') {
        await route.continue();
        return;
      }
      const sent = route.request().postDataJSON() as { body: { html: string } };
      sent.body.html += '<table><tbody><tr><th><p>칸</p></th></tr></tbody></table>';
      await route.continue({ postData: JSON.stringify(sent) });
    });

    await appendToTitle(page, ' (수정)');
    await pressButton(page, saveButton(page));

    const message =
      '제목이 없는 표가 1개 있습니다. 표 제목을 입력해 주세요. 본문에서 해당 부분을 수정한 뒤 다시 저장해 주세요.';
    await expect(bodyGroup(page)).toContainText(message);
    await expect(bodyGroup(page)).toHaveAccessibleDescription(message);
    await expect(page.locator('[data-kasl-live] [role="alert"]')).toHaveText(message);
    await expect(editorArea(page)).toBeFocused();
    // 입력한 값은 그대로고 저장되지 않았다
    await expect(titleField(page)).toHaveValue(`${before.title} (수정)`);
    expect((await serverPost(page, 26)).version).toBe(before.version);

    // 본문을 고치면 지난 안내가 사라지지는 않지만(서버 오류) 다시 저장하면 지워진다
    await page.unroute(`**${POSTS}/26`);
    await pressButton(page, saveButton(page));
    await expect(notices(page)).toContainText('저장했습니다.');
    await expect(bodyGroup(page)).not.toContainText('제목이 없는 표');
  });

  test('다른 관리자가 먼저 수정했으면(409) 입력을 그대로 두고, [최신 내용 다시 불러오기]를 누르면 서버의 값으로 채운다', async ({
    page,
  }) => {
    await openContent(page);
    const before = await serverPost(page, 26);
    await world(page, { touchPost: 26 });

    await appendToTitle(page, ' (내가 고침)');
    await pressButton(page, saveButton(page));

    const conflict = page.locator('[data-kasl-notice]').filter({
      hasText: '다른 곳에서 먼저 수정했습니다.',
    });
    await expect(conflict.first()).toBeVisible();
    await expect(titleField(page)).toHaveValue(`${before.title} (내가 고침)`);
    expect((await serverPost(page, 26)).title).toBe(before.title);

    await pressButton(
      page,
      page.getByRole('button', { name: '최신 내용 다시 불러오기' }).first(),
      'Shift+Tab',
    );

    await expect(conflict).toHaveCount(0);
    await expect(titleField(page)).toHaveValue(before.title);
    await expect(panel(page).getByText(/저장하지 않은 변경이 있습니다/)).toHaveCount(0);
  });

  test('나가기 경고: 저장하지 않은 변경이 있으면 메뉴로 나갈 때 묻는다. [계속 편집]이면 입력이 남고 [저장하지 않고 떠나기]면 떠난다', async ({
    page,
  }) => {
    await openContent(page);
    const before = await serverPost(page, 26);
    await appendToTitle(page, ' (수정)');

    const dashboard = nav(page).getByRole('link', { name: '대시보드' });
    await dashboard.focus();
    await page.keyboard.press('Enter');

    const dialog = page.getByRole('alertdialog', { name: '저장하지 않은 변경이 있습니다' });
    await expect(dialog).toHaveAccessibleDescription(
      '이 화면에서 나가면 입력한 내용이 사라집니다.',
    );
    await expect(dialog.getByRole('button', { name: '계속 편집' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(dialog).toBeHidden();
    await expect(page).toHaveURL(/\/content\?post=26$/);
    await expect(titleField(page)).toHaveValue(`${before.title} (수정)`);
    await expect(dashboard).toBeFocused();

    await page.keyboard.press('Enter');
    await expect(dialog.getByRole('button', { name: '계속 편집' })).toBeFocused();
    await page.keyboard.press('Tab');
    await expect(dialog.getByRole('button', { name: '저장하지 않고 나가기' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(h1(page, '스타일 가이드')).toBeFocused();
    expect((await serverPost(page, 26)).title).toBe(before.title);
  });

  test('나가기 경고: 본문만 바꿔도 묻고, 바꾼 것이 없거나 저장한 뒤에는 묻지 않는다', async ({
    page,
  }) => {
    await openContent(page);

    // 바꾼 것이 없으면 바로 떠난다
    await (await menuLink(page, '본문 에디터')).click();
    await expect(h1(page, '본문 에디터')).toBeVisible();
    await page.goBack();
    await expect(editorArea(page)).toBeVisible();

    await tabTo(page, editorArea(page));
    await page.keyboard.type('앞에 더한 글 ');
    await form(page).getByRole('link', { name: '목록으로' }).focus();
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('alertdialog', { name: '저장하지 않은 변경이 있습니다' });
    await expect(dialog).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(dialog).toBeHidden();

    await pressButton(page, saveButton(page), 'Shift+Tab');
    await expect(notices(page)).toContainText('저장했습니다.');
    await form(page).getByRole('link', { name: '목록으로' }).focus();
    await page.keyboard.press('Enter');

    await expect(h1(page, '스타일 가이드')).toBeVisible();
    await expect(page.getByRole('alertdialog')).toHaveCount(0);
  });

  test('작성 중인 본문은 탭 저장소에 자동 저장된다. 새로 고치면 복구를 묻고, 복구해 저장하면 지운다', async ({
    page,
  }) => {
    // 저장하지 않은 변경이 있으면 새로 고칠 때 브라우저가 묻는다(beforeunload). 떠나기로 답한다
    page.on('dialog', (dialog) => void dialog.accept());
    await openContent(page);
    await tabTo(page, editorArea(page));
    await page.keyboard.press(END_OF_DOCUMENT);
    await page.keyboard.press('Enter');
    await page.keyboard.type('새로 고치기 전에 쓴 문단');
    await expect.poll(() => draftKeys(page)).toEqual([expect.stringMatching(/\?post=26$/)]);
    // 공용 PC에 남지 않게 localStorage에는 두지 않는다
    expect(await page.evaluate(() => JSON.stringify(localStorage))).not.toContain('새로 고치기');

    await page.reload();
    await expect(editorArea(page)).toBeVisible();
    await expect(editorArea(page)).not.toContainText('새로 고치기 전에 쓴 문단');
    const prompt = draftPrompt(page);
    await expect(prompt).toContainText('저장하지 않은 작성 내용이 있습니다');
    // 초점을 빼앗지 않는 안내 상자다. 낭독기에는 한 번 알린다
    await expect(prompt.locator(':focus')).toHaveCount(0);
    await expect(liveRegion(page)).toContainText('저장하지 않은 작성 내용이 있습니다');

    await pressButton(page, prompt.getByRole('button', { name: '복구', exact: true }));
    await expect(prompt).toHaveCount(0);
    await expect(page.locator('[data-kasl-body-draft-result]')).toBeFocused();
    await expect(editorArea(page)).toContainText('새로 고치기 전에 쓴 문단');

    await pressButton(page, saveButton(page));
    await expect(notices(page)).toContainText('저장했습니다.');
    expect((await serverPost(page, 26)).body.html).toContain('<p>새로 고치기 전에 쓴 문단</p>');
    await expect.poll(() => draftKeys(page)).toEqual([]);
    await page.reload();
    await expect(editorArea(page)).toBeVisible();
    await expect(draftPrompt(page)).toHaveCount(0);
  });

  test('작성분은 글마다 따로다: 다른 글에서는 묻지 않고, 버리면 지운다', async ({ page }) => {
    page.on('dialog', (dialog) => void dialog.accept());
    await openContent(page, 26);
    await tabTo(page, editorArea(page));
    await page.keyboard.type('26번 글에 쓴 글 ');
    await expect.poll(() => draftKeys(page)).toHaveLength(1);

    await page.goto('/content?post=24');
    await expect(editorArea(page)).toBeVisible();
    await expect(panel(page)).toBeVisible();
    await expect(draftPrompt(page)).toHaveCount(0);

    await page.goto('/content?post=26');
    await expect(editorArea(page)).toBeVisible();
    const prompt = draftPrompt(page);
    await expect(prompt).toBeVisible();
    await pressButton(page, prompt.getByRole('button', { name: '삭제', exact: true }));
    await expect(prompt).toHaveCount(0);
    await expect(page.locator('[data-kasl-body-draft-result]')).toHaveText(
      '보관한 작성 내용을 삭제했습니다.',
    );
    await expect(editorArea(page)).not.toContainText('26번 글에 쓴 글');
    await expect.poll(() => draftKeys(page)).toEqual([]);
  });

  test('본문 에디터를 불러오는 동안 같은 높이의 자리를 잡아, 불러온 뒤에도 아래 칸이 밀리지 않는다', async ({
    page,
  }) => {
    // 에디터 번들(지연 로딩)을 붙잡아 두고 불러오기 전의 자리를 잰다
    const release = await holdEditorBundle(page);
    await openLoggedIn(page, '/content?post=26');
    const loading = page.locator('[data-kasl-editor-loading]');
    await expect(loading.getByRole('status')).toHaveText('본문 편집기를 불러오는 중입니다.');
    // 자리의 도구 모음은 보조기기에 숨기고 초점을 받지 않는다
    await expect(page.getByRole('toolbar')).toHaveCount(0);
    await expect(loading.locator('[tabindex], button, a, input')).toHaveCount(0);
    const attachments = form(page).getByRole('group', { name: '첨부 파일' });
    const before = await attachments.boundingBox();
    const toolIds = (selector: string) =>
      page
        .locator(`${selector} [data-tool]`)
        .evaluateAll((elements) => elements.map((element) => element.getAttribute('data-tool')));
    const placeholderTools = await toolIds('[data-kasl-toolbar-placeholder]');
    const placeholderHeight = (await page.locator('[data-kasl-toolbar-placeholder]').boundingBox())
      ?.height;

    await release();
    await expect(editorArea(page)).toBeVisible();
    await expect(loading).toHaveCount(0);
    await expect(bodyGroup(page).getByRole('heading', { name: /저장 전 검사/ })).toBeVisible();

    const after = await attachments.boundingBox();
    expect(before).not.toBeNull();
    expect(after).not.toBeNull();
    expect(Math.abs((after?.y ?? 0) - (before?.y ?? 0))).toBeLessThanOrEqual(2);
    // 자리의 도구 모음은 에디터의 도구 모음과 같은 도구·차례·높이다(다르면 줄 수가 달라진다)
    expect(await toolIds('[data-kasl-toolbar]')).toEqual(placeholderTools);
    expect(
      (await page.getByRole('toolbar', { name: '본문 서식 도구' }).boundingBox())?.height,
    ).toBe(placeholderHeight);
  });

  test('본문 에디터를 불러오기 전에 저장을 누르면 본문을 비워 저장하지 않고 다시 저장하라고 안내한다', async ({
    page,
  }) => {
    // 에디터 번들(지연 로딩과 관리자 화면의 미리 받기)을 붙잡아 둔다
    const release = await holdEditorBundle(page);
    await openLoggedIn(page, '/content?post=26');
    await expect(panel(page)).toBeVisible();
    await expect(page.locator('[data-kasl-editor-loading]').getByRole('status')).toBeVisible();
    const before = await serverPost(page, 26);
    expect(before.body.html).not.toBe('');

    await appendToTitle(page, ' 고침');
    await pressButton(page, saveButton(page));
    const notReady = '본문 편집기를 아직 불러오는 중입니다. 잠시 뒤 다시 저장해 주세요.';
    await expect(bodyGroup(page)).toContainText(notReady);
    await expect(page.locator('[data-kasl-live] [role="alert"]')).toHaveText(notReady);
    const unchanged = await serverPost(page, 26);
    expect(unchanged.version).toBe(before.version);
    expect(unchanged.body.html).toBe(before.body.html);

    await release();
    await expect(editorArea(page)).toBeVisible();
    await expect(saveButton(page)).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(notices(page)).toContainText('저장했습니다.');
    const saved = await serverPost(page, 26);
    expect(saved.title).toBe(`${before.title} 고침`);
    expect(saved.body.html).toBe(before.body.html);
  });
});

test.describe('첨부 파일 칸', () => {
  test('문서를 올리면 목록 끝에 더해지고, 순서를 바꾸고 빼서 저장하면 그 순서로 저장된다', async ({
    page,
  }) => {
    await openContent(page, 22);
    const items = attachmentList(page).getByRole('listitem');
    await expect(items).toHaveCount(2);
    await expect(items.nth(0)).toContainText('2026년 사업 계획서.pdf');

    await attachmentsInput(page).setInputFiles([
      { name: '안내문.pdf', mimeType: 'application/pdf', buffer: PDF },
      { name: '명단.xlsx', mimeType: 'application/octet-stream', buffer: Buffer.from('PK') },
    ]);

    await expect(items).toHaveCount(4);
    await expect(items.nth(2)).toContainText('안내문.pdf');
    await expect(items.nth(3)).toContainText('명단.xlsx');
    await expect(liveRegion(page)).toHaveText(/2개를 모두 업로드했습니다/);
    // 올리기만 해서는 글에 붙지 않는다
    expect((await serverPost(page, 22)).attachments).toHaveLength(2);
    await expect(panel(page)).toContainText('저장하지 않은 변경이 있습니다.');

    // 키보드로 순서를 바꾸고 뺀다
    const up = attachmentList(page).getByRole('button', { name: '명단.xlsx 위로' });
    await tabTo(page, up);
    await page.keyboard.press('Enter');
    await page.keyboard.press('Enter');
    await expect(items.nth(1)).toContainText('명단.xlsx');
    await expect(up).toBeFocused();
    await expect(liveRegion(page)).toHaveText(/명단\.xlsx: 4개 중 2번째로 이동했습니다/);

    await pressButton(
      page,
      attachmentList(page).getByRole('button', { name: '참가 신청서.hwpx 제거' }),
    );
    await expect(items).toHaveCount(3);
    await expect(
      attachmentList(page).getByRole('button', { name: '안내문.pdf 제거' }),
    ).toBeFocused();

    await pressButton(page, saveButton(page));

    await expect(notices(page)).toContainText('저장했습니다.');
    expect((await serverPost(page, 22)).attachments.map((file) => file.name)).toEqual([
      '2026년 사업 계획서.pdf',
      '명단.xlsx',
      '안내문.pdf',
    ]);
  });

  test('받지 않는 형식과 서버가 거부한 파일(이름 규칙)은 이유를 글자로 남기고 목록에 더하지 않는다', async ({
    page,
  }) => {
    await openContent(page, 22);
    const field = page.locator('[data-kasl-attachments-field]');

    await attachmentsInput(page).setInputFiles([
      { name: 'page.html', mimeType: 'text/html', buffer: Buffer.from('<p>x</p>') },
      { name: 'virus.pdf', mimeType: 'application/pdf', buffer: PDF },
      { name: 'locked.pdf', mimeType: 'application/pdf', buffer: PDF },
      { name: 'later.pdf', mimeType: 'application/pdf', buffer: PDF },
    ]);

    await expect(field.getByText(/받지 않는 형식입니다/)).toBeVisible();
    await expect(field.getByText(/보안 검사에서 차단된 파일입니다/)).toBeVisible();
    await expect(
      field.getByText(/암호가 걸렸거나 너무 복잡해 검사할 수 없는 파일입니다/),
    ).toBeVisible();
    await expect(
      field.getByText(/지금은 보안 검사를 할 수 없어 업로드하지 못했습니다/),
    ).toBeVisible();
    await expect(attachmentList(page).getByRole('listitem')).toHaveCount(2);
    // 올라간 것이 없으므로 바뀐 것도 없다
    await expect(panel(page).getByText(/저장하지 않은 변경이 있습니다/)).toHaveCount(0);
  });
});

test.describe('이미지 자리 칸', () => {
  test('서버의 슬롯 정의로 안내하고, 올린 이미지의 설명을 정해야 저장 요청의 값이 된다', async ({
    page,
  }) => {
    await openContent(page);
    const field = imageField(page);
    await expect(field).toContainText('권장 크기: 가로 2560px 이상.');
    // 서버의 요청에 기준점이 없어 기준점 선택은 보이지 않는다
    await expect(field.getByRole('radiogroup', { name: '기준점' })).toHaveCount(0);

    await imageInput(page).setInputFiles({
      name: 'banner.png',
      mimeType: 'image/png',
      buffer: png(200, 100),
    });

    await expect(field.getByText(/banner\.png, 가로 200px, 세로 100px/)).toBeVisible();
    await expect(
      field.getByText('가로가 권장 크기(2560px)보다 작아 흐리게 표시될 수 있습니다.'),
    ).toBeVisible();
    await expect(field.locator('[data-kasl-image] img')).toHaveAttribute(
      'src',
      /^\/__fake\/media\/f_201\?/,
    );

    // 설명 상태를 고르지 않으면 보낼 수 없다
    const check = section(page, '이미지 자리 칸').getByRole('button', { name: '대표 이미지 확인' });
    await pressButton(page, check);
    await expect(field.getByRole('radiogroup', { name: /이미지 설명/ })).toHaveAttribute(
      'aria-invalid',
      'true',
    );
    await expect(page.getByTestId('image-request')).toHaveText('-');

    await field.getByRole('radio', { name: '대체 텍스트 입력' }).focus();
    await page.keyboard.press('Space');
    await tabTo(page, field.getByRole('textbox', { name: /^대체 텍스트/ }));
    await page.keyboard.type('잔디밭에 선 세 사람');
    await pressButton(page, check);

    await expect(field.getByRole('radiogroup', { name: /이미지 설명/ })).not.toHaveAttribute(
      'aria-invalid',
      'true',
    );
    expect(JSON.parse(await page.getByTestId('image-request').innerText())).toEqual({
      fileId: 'f_201',
      altState: 'DESCRIBED',
      alt: '잔디밭에 선 세 사람',
      longDescription: '',
    });

    // 빼면 초점이 파일 선택 버튼으로 간다
    await pressButton(page, field.getByRole('button', { name: '이미지 제거' }), 'Shift+Tab');
    await expect(field.getByRole('button', { name: '이미지 파일 선택' })).toBeFocused();
    await expect(liveRegion(page)).toHaveText(/banner\.png를 제거했습니다/);
  });

  test('서버가 거부한 이미지(이름 규칙)는 문구로 알리고 값이 비어 있다', async ({ page }) => {
    await openContent(page);
    const field = imageField(page);

    await imageInput(page).setInputFiles({
      name: 'virus.png',
      mimeType: 'image/png',
      buffer: png(200, 100),
    });

    await expect(field.getByText(/보안 검사에서 차단된 파일입니다/)).toBeVisible();
    await expect(page.locator('[data-kasl-live] [role="alert"]')).toHaveText(
      /보안 검사에서 차단된 파일입니다/,
    );
    await expect(field.getByRole('button', { name: '이미지 파일 선택' })).toBeVisible();

    await imageInput(page).setInputFiles({
      name: 'interlaced.png',
      mimeType: 'image/png',
      buffer: png(200, 100),
    });
    await expect(field.getByText(/인터레이스/)).toBeVisible();
    await expect(field.locator('[data-kasl-image]')).toHaveCount(0);
  });
});

test.describe('목록 틀', () => {
  test('검색은 [검색]을 눌러야 적용되고 주소에 남는다. 상태 열은 글자로 상태와 예약 시각을 보인다', async ({
    page,
  }) => {
    await openContent(page);
    const table = postTable(page);
    await expect(table.getByRole('row')).toHaveCount(11);
    await expect(table).toContainText('모두 24건.');
    const scheduled = table.getByRole('row').filter({ hasText: '여름 공개 강좌 (예약)' });
    await expect(scheduled).toContainText(/예약\s*예약 시각 .*\d/);
    await expect(table.getByRole('row').filter({ hasText: '가을 체험 행사 초안' })).toContainText(
      '임시',
    );

    const search = section(page, '목록 틀').getByRole('search');
    await tabTo(page, search.getByRole('searchbox', { name: '제목 검색' }));
    await page.keyboard.type('  행사 ');
    await expect(table.getByRole('row')).toHaveCount(11);
    await page.keyboard.press('Enter');

    await expect(page).toHaveURL(/[?&]q=%ED%96%89%EC%82%AC/);
    await expect(table).toContainText('모두 4건.');
    await expect(table.getByRole('row')).toHaveCount(5);
    await expect(table).toContainText('봄 행사 안내');
    await expect(table).toContainText('지난 송년 행사 (내림)');
    // 고른 견본 글(주소의 다른 쿼리)은 그대로다
    await expect(page).toHaveURL(/[?&]post=26/);

    // 새로 고쳐도 같은 목록이다
    await page.reload();
    await expect(postTable(page)).toContainText('모두 4건.');
    await expect(search.getByRole('searchbox', { name: '제목 검색' })).toHaveValue('행사');
  });

  test('쪽을 옮기면 주소에 남고, 찾는 글이 없으면 빈 상태를 보인다', async ({ page }) => {
    await openContent(page);
    const table = postTable(page);
    const list = section(page, '목록 틀');

    await pressButton(page, list.getByRole('button', { name: '3페이지' }));

    await expect(page).toHaveURL(/[?&]page=3/);
    await expect(table.getByRole('row')).toHaveCount(5);
    await expect(list.getByRole('button', { name: '3페이지' })).toBeFocused();

    await list.getByRole('searchbox', { name: '제목 검색' }).fill('없는 글');
    await page.keyboard.press('Enter');

    await expect(list.getByText('찾는 글이 없습니다')).toBeVisible();
    await expect(page).not.toHaveURL(/[?&]page=/);
  });

  test('휴지통으로 이동: 공개가 내려간다고 알리는 확인을 거치고, 옮긴 글은 휴지통에 있다', async ({
    page,
  }) => {
    await openContent(page);
    const table = postTable(page);
    const target = '2026년 사업 설명회';

    await pressButton(page, table.getByRole('button', { name: `${target} 관리` }));
    await expect(page.getByRole('menuitem', { name: '휴지통으로 이동' })).toBeFocused();
    await page.keyboard.press('Enter');

    const dialog = page.getByRole('alertdialog', { name: '휴지통으로 이동' });
    await expect(dialog).toHaveAccessibleDescription(
      `"${target}"를 휴지통으로 이동합니다. 공개 중이면 공개가 내려갑니다. 휴지통에서 복구할 수 있고, 보관 기간이 지나면 영구 삭제됩니다.`,
    );
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    await page.keyboard.press('Tab');
    await page.keyboard.press('Enter');

    await expect(dialog).toBeHidden();
    await expect(notices(page)).toContainText(`"${target}"를 휴지통으로 이동했습니다.`);
    await expect(table.getByRole('row').filter({ hasText: target })).toHaveCount(0);
    await expect(table).toContainText('모두 23건.');

    await (await menuLink(page, '휴지통')).click();
    await expect(h1(page, '휴지통')).toBeFocused();
    const trashed = page.getByRole('table').getByRole('row').filter({ hasText: target });
    await expect(trashed).toContainText('행사 안내');
  });
});

test.describe('순서 저장', () => {
  const names = async (page: Page): Promise<string[]> => {
    const response = await page.request.get(ITEMS);
    return ((await response.json()) as { name: string }[]).map((item) => item.name);
  };

  test('키보드로 옮기면 화면의 순서가 바로 바뀌고 서버에 저장된다. 초점은 누른 버튼에 남는다', async ({
    page,
  }) => {
    await openContent(page);
    const items = orderList(page).getByRole('listitem');
    await expect(items).toHaveCount(4);
    const down = orderList(page).getByRole('button', { name: '기업 교육 아래로' });

    await pressButton(page, down);
    await page.keyboard.press('Enter');

    await expect(items.nth(2)).toContainText('기업 교육');
    await expect(down).toBeFocused();
    await expect(liveRegion(page)).toHaveText(/기업 교육: 4개 중 3번째로 이동했습니다/);
    await expect
      .poll(() => names(page))
      .toEqual(['경영 자문', '행사 대행', '기업 교육', '인쇄물 제작']);
    // 저장이 끝난 뒤에도 화면의 순서와 초점이 그대로다
    await expect(section(page, '순서 저장').getByRole('status')).toHaveText('');
    await expect(items.nth(2)).toContainText('기업 교육');
    await expect(down).toBeFocused();
  });

  test('그사이 다른 관리자가 항목을 지웠으면(400) 알리고 목록을 다시 불러온다', async ({
    page,
  }) => {
    await openContent(page);
    const items = orderList(page).getByRole('listitem');
    await expect(items).toHaveCount(4);
    await world(page, { trashOrderedItem: 4 });

    await pressButton(page, orderList(page).getByRole('button', { name: '기업 교육 아래로' }));

    const failure = page.getByRole('alertdialog', {
      name: '순서를 저장하지 못해 원래 순서로 되돌렸습니다.',
    });
    await expect(failure).toContainText(
      '다른 곳에서 목록을 먼저 변경했습니다. 목록을 다시 불러왔으니 확인한 뒤 다시 이동해 주세요.',
    );
    await failure.getByRole('button', { name: '닫기' }).click();
    await expect(items).toHaveCount(3);
    await expect(items.nth(0)).toContainText('기업 교육');
    expect(await names(page)).toEqual(['기업 교육', '경영 자문', '행사 대행']);
  });
});

test.describe('미리 보기 틀과 본문 출력 스타일', () => {
  const body = (page: Page) => page.locator('[data-kasl-body]');
  const banner = (page: Page) => page.getByRole('region', { name: '미리 보기' });

  async function openPreview(page: Page, post = 24): Promise<void> {
    await openLoggedIn(page, `/content/preview/${post}`);
    await expect(body(page)).toBeVisible();
  }

  test('편집 폼의 [미리 보기]로 들어가면 미리 보기임을 글자로 알리는 띠가 있고, 돌아가는 링크로 편집 화면에 간다', async ({
    page,
  }) => {
    await openContent(page);

    await form(page).getByRole('link', { name: '미리 보기' }).focus();
    await page.keyboard.press('Enter');

    await expect(h1(page, '가을 체험 행사 초안')).toBeFocused();
    await expect(page).toHaveTitle('미리 보기 - 데모문화재단');
    await expect(banner(page)).toContainText('임시');
    await expect(banner(page)).toContainText(
      '방문자에게 표시될 모습입니다. 이 화면은 관리자에게만 표시됩니다. 지금은 임시 저장 상태라 방문자에게 표시되지 않습니다.',
    );
    await expect(banner(page)).toContainText(/임시 주소입니다\(약 10분\)/);
    await expect(body(page)).toContainText('행사 안내 26번의 본문입니다 (테스트).');

    await pressButton(page, banner(page).getByRole('link', { name: '편집 화면으로 돌아가기' }));

    await expect(h1(page, '콘텐츠 부품')).toBeFocused();
    await expect(page).toHaveURL(/\/content\?post=26$/);
  });

  test('공개 글: 제목 구조, 이미지의 대체 텍스트, 표 제목, 새 창 알림, 대본이 출력본 그대로 그려진다', async ({
    page,
  }) => {
    await openPreview(page);

    await expect(banner(page)).toContainText('지금 공개 중입니다.');
    await expect(page.getByRole('main').getByRole('heading')).toHaveText([
      '봄 행사 안내',
      '행사 개요',
    ]);
    const content = body(page);
    await expect(
      content.getByRole('img', { name: '봄 행사 포스터: 잔디밭에 선 세 사람과 해' }),
    ).toBeVisible();
    await expect(content.getByRole('listitem')).toHaveText([
      '참가비는 없습니다.',
      '비가 오면 실내에서 엽니다.',
    ]);
    await expect(content.getByRole('blockquote')).toHaveText(
      '지난해에는 천 명이 넘게 다녀갔습니다.',
    );
    await expect(content.getByRole('table', { name: /행사 일정/ })).toBeVisible();
    await expect(content.getByRole('columnheader')).toHaveText(['날짜', '행사', '장소']);
    const link = content.getByRole('link', { name: /^행사 안내 페이지\s*\(새 창\)$/ });
    await expect(link).toHaveAttribute('target', '_blank');
    await expect(link).toHaveAttribute('rel', 'noopener noreferrer');
    // 동영상의 이름은 관리자가 입력한 제목이다. 해설판 링크는 틀 바로 뒤, 대본 앞에 있다
    const frame = content.locator('[data-kasl-video] iframe');
    await expect(frame).toHaveAttribute('title', '봄 행사 안내 영상');
    const described = content.getByRole('link', { name: "'봄 행사 안내 영상' 화면 해설판 보기" });
    await expect(described).toHaveAttribute('href', /kaslDemo002$/);
    const box = await described.boundingBox();
    expect(box?.height ?? 0).toBeGreaterThanOrEqual(24);
    expect(
      await described.evaluate((link) => {
        const video = link.closest('[data-kasl-video]');
        const children = [...(video?.children ?? [])];
        const holder = link.closest('[data-kasl-described-version]');
        const at = holder === null ? -1 : children.indexOf(holder);
        return [children[at - 1]?.tagName, children[at + 1]?.hasAttribute('data-kasl-transcript')];
      }),
    ).toEqual(['IFRAME', true]);
    await expect(content.locator('[data-kasl-transcript]')).toContainText(
      '진행자: 봄 행사에 오신 것을 환영합니다.',
    );
  });

  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 관리자가 고른 글자 색은 그 테마의 값(--kasl-text-${theme})으로 그려진다`, async ({
      page,
    }) => {
      await useTheme(page, theme);
      await openPreview(page);
      await expect(page.locator('html')).toHaveAttribute('data-theme', theme);
      const colored = body(page).locator('[data-kasl-color]');
      await expect(colored).toHaveText('신청 마감은 3월 31일');

      const colors = await colored.evaluate((element) => {
        // 변수의 값(#rrggbb)을 브라우저가 계산한 색 표기로 바꿔 비교한다
        const resolve = (name: string) => {
          const probe = document.createElement('span');
          probe.style.color = getComputedStyle(element).getPropertyValue(name).trim();
          element.append(probe);
          const color = getComputedStyle(probe).color;
          probe.remove();
          return color;
        };
        return {
          actual: getComputedStyle(element).color,
          light: resolve('--kasl-text-light'),
          dark: resolve('--kasl-text-dark'),
        };
      });

      expect(colors.light).toBe('rgb(179, 38, 30)');
      expect(colors.dark).not.toBe(colors.light);
      expect(colors.actual).toBe(theme === 'dark' ? colors.dark : colors.light);
    });
  }

  test('동영상 틀은 폭에 맞춘 16:9이고 본문 폭을 넘지 않는다. 이미지는 비율을 지킨다', async ({
    page,
  }) => {
    await openPreview(page);
    const frame = await body(page).locator('[data-kasl-video] iframe').boundingBox();
    const container = await body(page).boundingBox();
    if (frame === null || container === null) throw new Error('동영상 틀이 없습니다');

    expect(frame.width / frame.height).toBeCloseTo(16 / 9, 1);
    expect(Math.abs(frame.width - container.width)).toBeLessThanOrEqual(1);

    const image = body(page).getByRole('img');
    await image.scrollIntoViewIfNeeded();
    const box = await image.boundingBox();
    if (box === null) throw new Error('이미지가 없습니다');
    expect(box.width).toBeLessThanOrEqual(container.width + 1);
    expect(box.width / box.height).toBeCloseTo(1440 / 960, 1);
  });

  test('이미지 내용을 옮긴 글은 접혀 있고 키보드로 여닫는다', async ({ page }) => {
    await openPreview(page);
    const details = body(page).locator('details[data-kasl-long-description]');
    const summary = details.locator('summary');
    // 공개 <Image>의 펼침과 같은 이름이다 (KWCAG 3.2.4)
    await expect(summary).toHaveText('이미지 내용 글로 보기');
    await expect(details).not.toHaveAttribute('open');
    await expect(details.getByText('포스터 위쪽에 행사 이름이 있습니다.')).toBeHidden();

    await tabTo(page, summary);
    await page.keyboard.press('Enter');

    await expect(details).toHaveAttribute('open');
    await expect(details.getByText('포스터 위쪽에 행사 이름이 있습니다.')).toBeVisible();
    await expect(details.locator('p')).toHaveCount(2);
    await page.keyboard.press('Space');
    await expect(details).not.toHaveAttribute('open');
    await expect(summary).toBeFocused();
    const box = await summary.boundingBox();
    expect(box?.height).toBeGreaterThanOrEqual(24);
  });

  test('첨부가 있는 글은 본문 뒤에 첨부 파일 목록이 있다. [미리 보기 새로 고침]은 주소를 새로 받는다', async ({
    page,
  }) => {
    await openPreview(page, 22);
    const attachments = page.getByRole('region', { name: '첨부 파일' });
    const link = attachments.getByRole('link', { name: '2026년 사업 계획서.pdf' });
    await expect(attachments.getByRole('listitem')).toHaveCount(2);
    await expect(attachments).toContainText('(2.3 MB)');
    const first = await link.getAttribute('href');

    await pressButton(page, banner(page).getByRole('button', { name: '미리 보기 새로 고침' }));

    await expect(link).not.toHaveAttribute('href', first ?? '');
    await expect(banner(page).getByRole('button', { name: '미리 보기 새로 고침' })).toBeFocused();
  });

  test('없는 글의 미리 보기는 오류와 돌아갈 길을 보인다', async ({ page }) => {
    await openLoggedIn(page, '/content/preview/999');

    await expect(h1(page, '미리 보기')).toBeVisible();
    await expect(page.getByText('미리 보기를 불러오지 못했습니다')).toBeVisible();
    await expect(page.getByRole('link', { name: '콘텐츠 부품으로 돌아가기' })).toBeVisible();
  });
});

/*
 * axe 검사는 `openForAxe`로 열고 페이지 안의 조건(`present`, `waitForFunction`)으로 기다린다.
 * 상태마다 테스트를 나누고 주소로 바로 연다.
 */
test.describe('axe 접근성 검사 (위반 0건): 콘텐츠 부품', () => {
  const PANEL = '[data-kasl-publish-panel]';
  const FORM = 'form[aria-label="행사 안내 편집"]';
  const TITLE = `${FORM} input[type="text"]`;
  /** 견본 화면의 부품이 모두 그려질 때까지 기다린다 */
  async function contentReady(page: Page): Promise<void> {
    await present(page, PANEL);
    await present(page, '.kasl-editor-content');
    await present(page, '[data-section="목록 틀"] table');
    await present(page, '[data-section="순서 저장"] li');
  }
  const countIs = (page: Page, selector: string, count: number) =>
    page.waitForFunction(
      ([target, expected]) => document.querySelectorAll(target).length === expected,
      [selector, count] as const,
    );

  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 견본 화면 (임시 글)`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/content?post=26');
      await contentReady(page);

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 예약 칸의 오류, 설명이 필요한 이미지 안내가 보이는 상태`, async ({
      page,
    }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/content?post=23');
      await contentReady(page);
      await page.locator(`${PANEL} button[aria-expanded]`).click();
      await page.locator(`${PANEL} [role="group"] button`).click();
      await countIs(page, `${PANEL} [aria-invalid="true"]`, 2);

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 공개 거부 안내와 저장하지 않은 변경 안내`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/content?post=23');
      await contentReady(page);
      // 안내의 버튼과 예약 버튼을 뺀 첫 버튼이 [공개]다
      await page
        .locator(`${PANEL} button:not([aria-expanded]):not([data-kasl-notice] button)`)
        .first()
        .click();
      await page.waitForFunction(
        () =>
          document
            .querySelector('[data-kasl-live] [role="alert"]')
            ?.textContent.includes('공개하지 못했습니다') === true,
      );
      await page.locator(TITLE).fill('고친 제목');
      await countIs(page, `${PANEL} [data-kasl-notice]`, 2);

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 다른 관리자가 먼저 수정한 안내`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/content?post=26');
      await contentReady(page);
      // 화면이 글을 읽은 뒤에 다른 관리자가 고친다
      await world(page, { touchPost: 26 });
      await page.locator(`${FORM} button[type="submit"]`).click();
      await present(page, '[data-kasl-notice]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 나가기 확인 대화상자`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/content?post=26');
      await contentReady(page);
      await page.locator(TITLE).fill('고친 제목');
      await page.locator(`${FORM} a[href="/"]`).click();
      await present(page, '[role="alertdialog"]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 휴지통으로 이동 확인 대화상자`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/content?post=26');
      await contentReady(page);
      await page.locator('[data-section="목록 틀"] tbody tr:first-child button').click();
      await page.locator('[role="menuitem"]').click();
      await present(page, '[role="alertdialog"]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 올린 이미지와 설명 오류, 거부된 첨부가 보이는 상태`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/content?post=22');
      await contentReady(page);
      await imageInput(page).setInputFiles({
        name: 'banner.png',
        mimeType: 'image/png',
        buffer: png(200, 100),
      });
      await present(page, '[data-kasl-image]');
      await page
        .locator('[data-section="이미지 자리 칸"] button:not([data-kasl-image-slot-field] button)')
        .click();
      await present(page, '[data-kasl-image-slot-field] [role="radiogroup"][aria-invalid="true"]');
      await attachmentsInput(page).setInputFiles({
        name: 'page.html',
        mimeType: 'text/html',
        buffer: Buffer.from('<p>x</p>'),
      });
      await present(page, '[data-kasl-attachments-field] ul li');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 빈 목록과 불러오지 못한 글`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/content', { content: 'empty' });
      await page.waitForFunction(() => {
        const text = document.querySelector('main')?.textContent ?? '';
        return (
          text.includes('글을 불러오지 못했습니다') && text.includes('아직 행사 안내가 없습니다')
        );
      });

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 미리 보기 (본문 출력 스타일, 이미지 내용을 편 상태)`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/content/preview/24');
      await present(page, '[data-kasl-body] summary');
      await page.locator('[data-kasl-body] summary').click();
      await present(page, '[data-kasl-body] details[open]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 미리 보기 (첨부 파일)`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/content/preview/22');
      await present(page, 'article section li');

      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 견본 화면에 페이지 가로 스크롤이 없고 위반이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    const overflow = () =>
      page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
    await openForAxe(page, '/content?post=26');
    await contentReady(page);
    expect(await overflow()).toBeLessThanOrEqual(0);
    await expectNoViolations(page);
  });

  test('좁은 화면(320px): 미리 보기에 페이지 가로 스크롤이 없고 위반이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/content/preview/24');
    await present(page, '[data-kasl-body] table');

    // 표의 칸은 한두 글자 폭으로 줄지 않고, 넘친 표만 자기 상자 안에서 키보드로 스크롤한다
    const box = page.getByRole('region', { name: '행사 일정' });
    await expect(box).toHaveAttribute('tabindex', '0');
    const cells = await box
      .locator('th, td')
      .evaluateAll((all) =>
        all.map(
          (cell) =>
            cell.getBoundingClientRect().width / Number.parseFloat(getComputedStyle(cell).fontSize),
        ),
      );
    expect(Math.min(...cells)).toBeGreaterThanOrEqual(6);
    await box.focus();
    await page.keyboard.press('ArrowRight');
    await expect.poll(() => box.evaluate((element) => element.scrollLeft)).toBeGreaterThan(0);

    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      ),
    ).toBeLessThanOrEqual(0);
    await expectNoViolations(page);
  });
});

test.describe('심사 기준 검사: 콘텐츠 부품', () => {
  /** 누르는 요소 가운데 24×24px보다 작은 것 (`styleguide.spec.ts`와 같은 방식) */
  const smallTargets = (page: Page) =>
    page.evaluate(() => {
      const selector =
        'a[href], button, input:not([type="hidden"]), select, textarea, summary, [role="button"], [role="link"], [role="tab"], [role="menuitem"], [role="switch"]';
      return (
        [...document.querySelectorAll<HTMLElement>(selector)]
          .filter((element) => element.checkVisibility({ visibilityProperty: true }))
          .map((element) => ({ element, box: element.getBoundingClientRect() }))
          // 건너뛰기 링크는 초점을 받기 전에는 화면 밖(1px)에 있다
          .filter(({ element }) => !element.hasAttribute('data-kasl-skip-link'))
          // 본문 문장 안의 링크는 줄 높이를 따른다(WCAG 2.5.8의 inline 예외. KWCAG 6.1.3의 심사지침에는 이 예외가 없다)
          .filter(({ element }) => element.closest('[data-kasl-body] p') === null)
          .filter(({ box }) => box.width < 24 || box.height < 24)
          .map(
            ({ element, box }) =>
              `${element.tagName.toLowerCase()} "${(element.getAttribute('aria-label') ?? element.textContent).trim().slice(0, 30)}" ${Math.round(box.width)}×${Math.round(box.height)}`,
          )
      );
    });

  for (const width of [1280, 360]) {
    test(`누르는 요소는 24×24px 이상이다 (화면 폭 ${width}px)`, async ({ page }) => {
      await page.setViewportSize({ width, height: 900 });
      // 첨부가 있는 글: 첨부 목록의 버튼까지 잰다
      await openContent(page, 22);
      await expect(postTable(page)).toBeVisible();
      await expect(orderList(page)).toBeVisible();
      await expect(attachmentList(page).getByRole('listitem')).toHaveCount(2);
      expect(await smallTargets(page)).toEqual([]);

      // 임시 글: 접힌 예약 칸을 펴서 안의 요소도 잰다
      await page.goto('/content?post=26');
      await panel(page).getByRole('button', { name: '예약 공개' }).click();
      await expect(panel(page).getByRole('group', { name: '예약 공개 시각' })).toBeVisible();
      expect(await smallTargets(page)).toEqual([]);

      await page.goto('/content/preview/24');
      await expect(page.locator('[data-kasl-body] summary')).toBeVisible();
      expect(await smallTargets(page)).toEqual([]);
    });
  }
});

test.describe('화면 구조: 콘텐츠 부품', () => {
  test('견본 화면: 편집 폼은 제목 → 본문 → 첨부 → 저장 줄 순서이고 공개 상태는 이름 있는 구역이다', async ({
    page,
  }) => {
    await openContent(page);
    await expect(postTable(page)).toBeVisible();
    await expect(orderList(page)).toBeVisible();

    await expect(page.getByRole('main')).toMatchAriaSnapshot(`
      - heading "콘텐츠 부품" [level=1]
      - paragraph
      - heading "편집 폼과 공개 상태" [level=2]
      - navigation "글 고르기"
      - form "행사 안내 편집":
        - textbox "제목 (필수)"
        - group "본문 (필수)":
          - group "본문 편집기":
            - toolbar "본문 서식 도구"
            - textbox "본문"
            - region /저장 전 검사/:
              - heading /저장 전 검사/ [level=3]
        - group "첨부 파일":
          - button "파일 선택"
        - button "저장"
        - link "목록으로"
        - link "미리 보기"
        - status
      - region "공개 상태":
        - heading "공개 상태" [level=3]
        - paragraph
        - button "공개"
        - button "예약 공개"
        - status
      - heading "이미지 자리 칸" [level=2]
      - group "대표 이미지"
      - heading "목록 틀" [level=2]
      - search:
        - searchbox "제목 검색"
        - button "검색"
      - table:
        - rowgroup:
          - row:
            - columnheader "제목"
            - columnheader "공개 상태"
            - columnheader "수정 시각"
            - columnheader "관리"
      - heading "순서 저장" [level=2]
      - list "사업 순서"
    `);
  });

  test('미리 보기: 띠(이름 있는 구역) 다음에 내용이 오고 제목 구조는 h1 → 본문의 h2다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/content/preview/24');
    await expect(page.locator('[data-kasl-body]')).toBeVisible();

    await expect(page.getByRole('heading', { level: 1 })).toHaveCount(1);
    await expect(page.getByRole('main')).toMatchAriaSnapshot(`
      - region "미리 보기":
        - paragraph:
          - strong: 미리 보기
        - paragraph
        - paragraph
        - link "편집 화면으로 돌아가기"
        - button "미리 보기 새로 고침"
      - article:
        - heading "봄 행사 안내" [level=1]
        - paragraph:
          - time
        - heading "행사 개요" [level=2]
        - paragraph
        - list
        - blockquote
        - 'img "봄 행사 포스터: 잔디밭에 선 세 사람과 해"'
        - group
        - table:
          - caption
        - iframe
    `);
  });
});
