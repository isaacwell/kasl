import { type Page, expect, test } from '@playwright/test';
import {
  SAVED_AT,
  actionStatus,
  dialogTitled,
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
import type { FakeWorldPatch } from '../styleguide/fake-api.ts';
import { chooseOption, chosenValue, optionsOf } from './select-helpers.ts';
import { png } from './file-fixtures.ts';

/*
 * AI 모듈(선택 모듈 `kasl-ai`)의 관리자 화면: 작성 보조, 대체 텍스트 제안, AI 번역 초안, 관리자 챗봇, 사용량.
 * 가짜 서버(`styleguide/fake-ai.ts`)는 실제 AI를 부르지 않고 입력에서 만든 정해진 글을 돌려준다.
 * 처음 상태는 AI가 **꺼져 있다**: 켠 상황은 테스트마다 `{ ai: 'on' }`으로 만든다.
 * 게시판의 글 3번("시설 이용 시간 변경")의 본문에는 이메일 주소가 있어 개인정보 확인 흐름이 걸린다.
 */

const ON = { ai: 'on' } as const;
const main = (page: Page) => page.getByRole('main');
const editorArea = (page: Page) => page.getByRole('textbox', { name: '본문', exact: true });
const assist = (page: Page) => page.getByRole('region', { name: 'AI 작성 보조' });
const suggestion = (page: Page) => page.locator('[data-kasl-ai-suggestion]');
const header = (page: Page) => page.getByRole('banner');
const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });
/** 머리글의 [AI 도우미]: 곁 패널을 여닫는 버튼 */
const assistantToggle = (page: Page) => header(page).getByRole('button', { name: 'AI 도우미' });
const panel = (page: Page) => page.getByRole('complementary', { name: 'AI 도우미' });
const personalDialog = (page: Page) =>
  dialogTitled(page, 'alertdialog', '개인정보로 보이는 내용이 있습니다');
const sendImageDialog = (page: Page) => dialogTitled(page, 'alertdialog', '이미지 보내기');

interface BoardPost {
  id: number;
  title: string;
  status: string;
  aiAssist: string | null;
  body: { html: string };
}
const post = async (page: Page, id: number) =>
  (await (await page.request.get(`/api/admin/board-posts/${id}`)).json()) as BoardPost;

/** 본문을 그 글로 바꿔 쓴다(개인정보가 없는 글로 시작하려고) */
async function writeBody(page: Page, text: string): Promise<void> {
  await editorArea(page).click();
  await page.keyboard.press('ControlOrMeta+a');
  await page.keyboard.type(text);
}

test.describe('AI를 쓸 수 없을 때는 AI 버튼이 하나도 없다', () => {
  for (const [name, patch] of [
    ['꺼진 사이트(기본)', {}],
    ['모듈을 넣지 않은 사이트(404)', { ai: 'absent' }],
    ['일시 중지한 사이트', { ai: 'paused' }],
  ] as const) {
    test(`${name}: 편집 화면, 번역 만들기, 이미지 설명 칸, 상단 막대`, async ({ page }) => {
      await openLoggedIn(page, '/board-posts/3', patch);
      await expect(editorArea(page)).toBeVisible();
      // AI 상태를 묻는 요청이 끝난 뒤에 본다
      await page.waitForLoadState('networkidle');

      await expect(page.locator('[data-kasl-ai-writing]')).toHaveCount(0);
      await expect(main(page).getByRole('button', { name: /AI|요약|다듬기|초안/ })).toHaveCount(0);
      await expect(assistantToggle(page)).toHaveCount(0);
      await expect(page.getByRole('complementary')).toHaveCount(0);

      await page.goto('/translations/board-post/3/new?locale=en');
      await expect(editorArea(page)).toBeVisible();
      await page.waitForLoadState('networkidle');
      await expect(page.locator('[data-kasl-ai-translate]')).toHaveCount(0);

      await page.goto('/content');
      await page.locator('[data-kasl-image-slot-field] input[type="file"]').setInputFiles({
        name: 'banner.png',
        mimeType: 'image/png',
        buffer: png(200, 100),
      });
      await expect(page.getByText(/banner\.png, 가로 200px/)).toBeVisible();
      await page.waitForLoadState('networkidle');
      await expect(page.locator('[data-kasl-ai-alt]')).toHaveCount(0);
      // 관리자 챗봇의 곁 패널도 없다
      await expect(page.locator('[data-kasl-side-panel]')).toHaveCount(0);
      await expect(page.getByRole('textbox', { name: /^질문/ })).toHaveCount(0);
    });
  }

  test('꺼진 사이트: 사용량 메뉴도 없고 사용량 화면은 꺼져 있다고 알린다', async ({ page }) => {
    await openLoggedIn(page, '/ai/usage');

    await expect(main(page).getByText('AI 기능이 비활성화되어 있습니다')).toBeVisible();
    await expect(
      nav(page).getByRole('link', { name: 'AI 사용량', includeHidden: true }),
    ).toHaveCount(0);
    await expect(main(page).getByRole('table')).toHaveCount(0);
  });

  test('꺼진 사이트: 사이트 설정에 AI 탭이 없고, 역할의 권한 표와 배정되지 않은 메뉴 안내에 용어집이 없다. 켜면 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/site-settings');
    const tabs = main(page).getByRole('tablist', { name: '설정 묶음' });
    await expect(tabs.getByRole('tab', { name: '정기 점검' })).toBeVisible();
    await expect(tabs.getByRole('tab', { name: 'AI', exact: true })).toHaveCount(0);

    await openLoggedIn(page, '/roles', { reauthenticated: true });
    const unassigned = main(page).getByRole('region', { name: '역할에 배정되지 않은 메뉴' });
    await expect(unassigned).toContainText('팝업존');
    await expect(unassigned).not.toContainText('AI 번역 용어집');
    await page.goto('/roles/2');
    const popupZone = page.getByRole('checkbox', { name: '팝업존, 조회', exact: true });
    const glossary = page.getByRole('checkbox', { name: 'AI 번역 용어집, 조회', exact: true });
    await expect(popupZone).toBeVisible();
    await expect(glossary).toHaveCount(0);

    await openLoggedIn(page, '/roles/2', { ...ON, reauthenticated: true });
    await expect(glossary).toBeVisible();
    await page.goto('/site-settings');
    await expect(tabs.getByRole('tab', { name: 'AI', exact: true })).toBeVisible();
  });

  test('일시 중지: 최고관리자에게 사용량 메뉴는 남고(설정 묶음), 사용량 화면이 일시 중지를 알리며 사이트 설정으로 잇는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/', { ai: 'paused' });
    // 챗봇은 쓸 수 없어 머리글 버튼이 없다
    await expect(assistantToggle(page)).toHaveCount(0);

    await (await menuLink(page, 'AI 사용량')).click();
    await expect(h1(page, 'AI 사용량')).toBeFocused();
    await expect(main(page).getByText('AI 기능이 중지되어 있습니다')).toBeVisible();
    await main(page).getByRole('link', { name: '사이트 설정으로' }).click();
    await expect(h1(page, '사이트 설정')).toBeVisible();
    await expect(page).toHaveURL(/\/site-settings\?tab=ai$/);
  });
});

test.describe('작성 보조', () => {
  test('켠 작업의 버튼이 보이고, 개인정보가 있으면 확인을 받은 뒤에만 보낸다', async ({ page }) => {
    await openLoggedIn(page, '/board-posts/3', ON);
    await expect(editorArea(page)).toBeVisible();

    await expect(assist(page).getByRole('button')).toHaveText([
      '요약',
      '검색 설명',
      '다듬기',
      '초안 작성',
      '내용 점검',
    ]);
    await expect(assist(page).getByRole('textbox')).toHaveCount(2);
    await expect(assist(page)).toContainText('오늘 사용한 AI 요청: 3회 / 50회.');

    // 본문에 이메일 주소가 있다: 보내지 않고 묻는다. 처음 초점은 [보내지 않기]다
    const requests: unknown[] = [];
    page.on('request', (request) => {
      if (request.url().includes('/api/admin/ai/tasks/')) requests.push(request.postDataJSON());
    });
    await tabTo(page, assist(page).getByRole('button', { name: '요약' }));
    await page.keyboard.press('Enter');
    await expect(personalDialog(page)).toContainText(
      '이메일 주소로 보이는 내용이 있어 아직 보내지 않았습니다.',
    );
    await expect(personalDialog(page).getByRole('button', { name: '보내지 않기' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(liveRegion(page)).toHaveText('보내지 않았습니다.');
    await expect(suggestion(page)).toHaveCount(0);
    // 닫으면 초점이 누른 버튼으로 돌아온다
    await expect(assist(page).getByRole('button', { name: '요약' })).toBeFocused();

    await page.keyboard.press('Enter');
    await personalDialog(page).getByRole('button', { name: '확인하고 보내기' }).click();

    // 제안이 오면 한 번 알리고 초점이 제안의 제목으로 간다. "AI가 만든 내용"이라고 표시한다
    const heading = suggestion(page).getByRole('heading', { level: 3, name: '요약 제안' });
    await expect(heading).toBeFocused();
    await expect(liveRegion(page)).toHaveText('요약 제안이 준비되었습니다.');
    await expect(suggestion(page)).toContainText('AI가 만든 내용');
    await expect(suggestion(page)).toContainText('요약: 시설 이용 시간 변경의 본문입니다.');
    await expect(suggestion(page)).toContainText('이메일 주소는 확인을 거쳐 보냈습니다.');
    // 오늘 쓴 수도 화면을 새로 열지 않아도 바로 는다
    await expect(assist(page)).toContainText('오늘 사용한 AI 요청: 4회 / 50회.');
    // 두 번 눌렀다: 확인 없이 보낸 요청 둘은 서버가 막았고, 확인한 요청 하나만 `personalDataConfirmed`를 실었다
    expect(requests).toHaveLength(3);
    expect(requests[0]).not.toHaveProperty('personalDataConfirmed');
    expect(requests[1]).not.toHaveProperty('personalDataConfirmed');
    expect(requests[2]).toMatchObject({ personalDataConfirmed: true });
    // 제안만으로는 글이 바뀌지 않는다
    await expect(editorArea(page)).not.toContainText('요약:');
  });

  test('[적용]해야 본문에 들어가고, 적용한 글을 저장하면 요청에 aiAssist: WRITING이 실린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/board-posts/3', ON);
    await writeBody(page, '다음 달부터 여는 시간이 바뀝니다.');

    await assist(page).getByRole('button', { name: '요약' }).click();
    await expect(suggestion(page)).toContainText('요약: 다음 달부터 여는 시간이 바뀝니다.');
    await suggestion(page).getByRole('button', { name: '본문 맨 앞에 추가' }).click();

    await expect(liveRegion(page)).toHaveText('제안을 본문에 적용했습니다. 저장해야 반영됩니다.');
    await expect(assist(page).getByRole('heading', { level: 2 })).toBeFocused();
    await expect(suggestion(page)).toHaveCount(0);
    await expect(editorArea(page)).toContainText('요약: 다음 달부터 여는 시간이 바뀝니다.');
    expect((await post(page, 3)).body.html).not.toContain('요약:');

    const saved = page.waitForRequest(
      (request) => request.method() === 'PUT' && request.url().endsWith('/api/admin/board-posts/3'),
    );
    await page.getByRole('button', { name: '저장', exact: true }).click();
    expect((await saved).postDataJSON()).toMatchObject({ aiAssist: 'WRITING' });
    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
    const after = await post(page, 3);
    expect(after.aiAssist).toBe('WRITING');
    expect(after.body.html).toContain('<p>요약: 다음 달부터 여는 시간이 바뀝니다.</p>');

    // 편집 화면과 목록에 AI 도움 표시가 보인다
    await expect(main(page).getByText('AI 작성 보조', { exact: true }).first()).toBeVisible();
    await page.goto('/board-posts');
    await expect(
      page.getByRole('row', { name: /시설 이용 시간 변경/ }).getByText('AI 작성 보조'),
    ).toBeVisible();
  });

  test('제안을 버리고 저장하면 aiAssist를 보내지 않는다', async ({ page }) => {
    await openLoggedIn(page, '/board-posts/3', ON);
    await writeBody(page, '다음 달부터 여는 시간이 바뀝니다.');

    await assist(page).getByRole('button', { name: '다듬기' }).click();
    await expect(suggestion(page)).toContainText('(다듬음) 다음 달부터 여는 시간이 바뀝니다.');
    await suggestion(page).getByRole('button', { name: '적용하지 않음' }).click();
    await expect(liveRegion(page)).toHaveText('제안을 적용하지 않았습니다.');
    await expect(assist(page).getByRole('heading', { level: 2 })).toBeFocused();

    const saved = page.waitForRequest(
      (request) => request.method() === 'PUT' && request.url().endsWith('/api/admin/board-posts/3'),
    );
    await page.getByRole('button', { name: '저장', exact: true }).click();
    expect((await saved).postDataJSON()).not.toHaveProperty('aiAssist');
    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
    expect((await post(page, 3)).aiAssist).toBeNull();
  });

  test('HTML 결과(다듬기)만 HTML로 보이고 본문을 바꾼다. 글 결과(요약)는 태그도 글자로 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/board-posts/3', ON);
    await writeBody(page, '<b>굵게</b> 쓴 안내');

    await assist(page).getByRole('button', { name: '요약' }).click();
    await expect(suggestion(page)).toContainText('요약: <b>굵게</b> 쓴 안내');
    await expect(suggestion(page).locator('b')).toHaveCount(0);
    await suggestion(page).getByRole('button', { name: '적용하지 않음' }).click();

    await page.getByRole('textbox', { name: '요청 사항 (선택)' }).fill('문장을 짧게');
    await assist(page).getByRole('button', { name: '다듬기' }).click();
    const preview = suggestion(page).locator('[data-kasl-body]');
    await expect(preview.locator('p')).toHaveText([
      '(다듬음) <b>굵게</b> 쓴 안내',
      '요청 사항 반영: 문장을 짧게',
    ]);
    await suggestion(page).getByRole('button', { name: '본문을 이 내용으로 변경' }).click();
    await expect(editorArea(page).locator('p')).toHaveText([
      '(다듬음) <b>굵게</b> 쓴 안내',
      '요청 사항 반영: 문장을 짧게',
    ]);
  });

  test('검색 설명은 제목 제안을 제목 칸에 적용할 수 있고, 내용 점검은 찾은 문제를 글자로 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/board-posts/3', ON);
    await expect(editorArea(page)).toBeVisible();

    // 내용 점검은 개인정보를 가리고 보낸다(확인을 묻지 않는다)
    await assist(page).getByRole('button', { name: '내용 점검' }).click();
    await expect(suggestion(page).getByRole('listitem')).toContainText(['개인정보 노출']);
    await expect(suggestion(page)).toContainText('이메일 주소는 가리고 보냈습니다.');
    await expect(suggestion(page).getByRole('button')).toHaveText(['적용하지 않음']);
    await suggestion(page).getByRole('button', { name: '적용하지 않음' }).click();

    await writeBody(page, '여름 강좌를 엽니다.');
    await assist(page).getByRole('button', { name: '검색 설명' }).click();
    await expect(suggestion(page).getByRole('definition')).toHaveText([
      '여름 강좌를 엽니다. | 안내',
      '여름 강좌를 엽니다. 자세한 내용을 확인하세요.',
    ]);
    await suggestion(page).getByRole('button', { name: '제목에 적용' }).click();
    await expect(page.getByRole('textbox', { name: /^제목/ })).toHaveValue(
      '여름 강좌를 엽니다. | 안내',
    );
    await expect(liveRegion(page)).toHaveText('제안을 제목에 적용했습니다. 저장해야 반영됩니다.');
  });

  test('초안 쓰기는 개요가 있어야 하고, 초안은 [바꾸기]를 눌러야 본문이 된다', async ({ page }) => {
    await openLoggedIn(page, '/board-posts/new', ON);
    await expect(editorArea(page)).toBeVisible();
    const outline = page.getByRole('textbox', { name: '초안의 개요' });

    await assist(page).getByRole('button', { name: '초안 작성' }).click();
    await expect(outline).toBeFocused();
    await expect(outline).toHaveAccessibleDescription(/초안의 개요를 입력해 주세요\./);

    await outline.fill('여는 시간\n쉬는 날');
    await assist(page).getByRole('button', { name: '초안 작성' }).click();
    await expect(suggestion(page).locator('[data-kasl-body] p')).toHaveText([
      '여는 시간에 대해 안내드립니다.',
      '쉬는 날에 대해 안내드립니다.',
    ]);
    await suggestion(page).getByRole('button', { name: '본문을 이 내용으로 변경' }).click();
    await expect(editorArea(page).getByRole('heading', { name: '초안' })).toBeVisible();

    // 새 글을 만드는 요청에도 표시가 실린다
    await page.getByRole('textbox', { name: /^제목/ }).fill('여는 시간 안내');
    const created = page.waitForRequest(
      (request) => request.method() === 'POST' && request.url().endsWith('/api/admin/board-posts'),
    );
    await page.getByRole('button', { name: '저장', exact: true }).click();
    expect((await created).postDataJSON()).toMatchObject({ aiAssist: 'WRITING' });
    await expect(h1(page, '게시글 편집')).toBeVisible();
  });

  test('본문이 비어 있으면 보내지 않고 알린다', async ({ page }) => {
    await openLoggedIn(page, '/board-posts/new', ON);
    await expect(editorArea(page)).toBeVisible();

    await assist(page).getByRole('button', { name: '요약' }).click();
    await expect(assist(page)).toContainText(
      '본문이 비어 있습니다. 본문을 작성한 뒤 다시 시도해 주세요.',
    );
  });

  test('주민등록번호처럼 확인해도 보낼 수 없는 정보는 보낼 수 없다고 안내한다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/board-posts/3', ON);
    await writeBody(page, '신청자 900101-1234567');

    await assist(page).getByRole('button', { name: '다듬기' }).click();

    await expect(assist(page)).toContainText(
      '글에 주민등록번호로 보이는 내용이 있어 보낼 수 없습니다. 이 정보는 확인해도 AI 서비스로 보내지 않습니다.',
    );
    await expect(page.getByRole('alertdialog')).toHaveCount(0);
    await expect(suggestion(page)).toHaveCount(0);
  });

  for (const [name, patch, message] of [
    [
      '관리자 하루 한도(429)',
      { aiLimit: 'ADMIN_DAILY' },
      '오늘 사용할 수 있는 AI 요청을 모두 사용했습니다. 내일 다시 사용할 수 있습니다.',
    ],
    [
      '공급자의 사용 한도(503 ai-quota-exceeded)',
      { aiFailure: 'quota' },
      'AI 사용 한도에 도달했습니다. 최고관리자에게 알려 주세요.',
    ],
    [
      '공급자의 거절(422)',
      { aiFailure: 'refused' },
      'AI가 이 요청에는 답하지 않았습니다. 내용을 변경해 다시 시도하거나 직접 작성해 주세요.',
    ],
    [
      '사용할 수 없는 답(502)',
      { aiFailure: 'invalid-output' },
      'AI가 사용할 수 없는 답변을 생성했습니다(중간에 잘렸거나 형식이 맞지 않습니다). 다시 시도해 주세요.',
    ],
    [
      '공급자 장애(503)',
      { aiFailure: 'provider-failed' },
      'AI 서비스가 응답하지 않습니다. 잠시 후 다시 시도해 주세요.',
    ],
    [
      '시간 초과(503)',
      { aiFailure: 'timeout' },
      'AI 서비스의 응답이 늦어 중단했습니다. 잠시 후 다시 시도해 주세요.',
    ],
  ] as const) {
    test(`실패 안내: ${name}`, async ({ page }) => {
      await openLoggedIn(page, '/board-posts/3', { ...ON, ...patch });
      await writeBody(page, '다음 달부터 여는 시간이 바뀝니다.');

      await assist(page).getByRole('button', { name: '다듬기' }).click();

      await expect(assist(page)).toContainText(message);
      await expect(page.locator('[data-kasl-live] [role="alert"]')).toHaveText(message);
      await expect(suggestion(page)).toHaveCount(0);
    });
  }

  test('그사이 일시 중지되면(503 paused) 그렇게 안내한다', async ({ page }) => {
    await openLoggedIn(page, '/board-posts/3', ON);
    await writeBody(page, '다음 달부터 여는 시간이 바뀝니다.');
    await expect(assist(page)).toBeVisible();
    await world(page, { ai: 'paused' });

    await assist(page).getByRole('button', { name: '다듬기' }).click();
    await expect(assist(page)).toContainText('AI 기능이 중지되어 있습니다.');
  });
});

test.describe('대체 텍스트 제안', () => {
  const field = (page: Page) => page.getByRole('group', { name: '대표 이미지' });
  const upload = (page: Page, name: string) =>
    page.locator('[data-kasl-image-slot-field] input[type="file"]').setInputFiles({
      name,
      mimeType: 'image/png',
      buffer: png(200, 100),
    });

  /**
   * 견본 화면을 열고 본문 에디터가 그려질 때까지 기다린다(`content.spec.ts`의 `openContent`와 같다).
   * 에디터는 늦게 불러오고(`RichTextEditor`의 lazy), 그려지면 이미지 칸 위의 편집 폼이 500px 넘게 길어진다.
   * 그 순간이 마우스 누름과 뗌 사이에 끼면 WebKit에서 누름이 버튼에 닿지 않는다.
   */
  const openContent = async (page: Page, patch: FakeWorldPatch = ON) => {
    await openLoggedIn(page, '/content', patch);
    await expect(editorArea(page)).toBeVisible();
  };

  test('제안은 글자로 보이고, [설명 칸에 넣기]를 눌러야 칸에 들어간다', async ({ page }) => {
    await openContent(page);
    await upload(page, 'banner.png');
    // 이미지가 AI 서비스로 나간다는 것을 버튼 앞에 알린다
    await expect(field(page)).toContainText('사진 속 얼굴과 문서의 내용도 함께 전송됩니다.');

    await tabTo(page, field(page).getByRole('button', { name: 'AI로 설명 제안받기' }));
    await page.keyboard.press('Enter');
    // 누를 때마다 이미지를 보낼지 묻고, [보내기]를 눌러야 보낸다
    const sent = page.waitForRequest((request) => request.url().includes('/alt-text'));
    await sendImageDialog(page).getByRole('button', { name: '보내기', exact: true }).press('Enter');
    expect((await sent).postDataJSON()).toMatchObject({
      imageSendConfirmed: true,
      target: { menu: 'board', id: null },
    });

    await expect(liveRegion(page)).toHaveText('이미지 설명 제안이 준비되었습니다.');
    await expect(suggestion(page).locator('p[tabindex="-1"]')).toBeFocused();
    await expect(suggestion(page)).toContainText('AI가 만든 내용');
    await expect(suggestion(page).getByRole('definition')).toHaveText([
      '회색 바탕에 놓인 안내판 사진',
      '어서 오세요\n\n안내판 가운데에 글자가 한 줄 있습니다.',
    ]);
    // 아직 칸은 비어 있다
    await expect(field(page).getByRole('textbox', { name: /^대체 텍스트/ })).toHaveValue('');

    await suggestion(page).getByRole('button', { name: '설명 입력란에 입력' }).click();
    await expect(field(page).getByRole('radio', { name: /^대체 텍스트 입력/ })).toBeChecked();
    await expect(field(page).getByRole('textbox', { name: /^대체 텍스트/ })).toHaveValue(
      '회색 바탕에 놓인 안내판 사진',
    );
    // 이미지 속 글자와 도표 설명은 한 칸에 들어가고, 그 칸이 보이게 체크된다
    await expect(
      field(page).getByRole('checkbox', { name: '이미지에 글자나 도표가 있음' }),
    ).toBeChecked();
    await expect(
      field(page).getByRole('textbox', { name: /^이미지 내용을 글로 입력/ }),
    ).toHaveValue('어서 오세요\n\n안내판 가운데에 글자가 한 줄 있습니다.');
    await expect(liveRegion(page)).toHaveText(
      '제안을 설명 입력란에 입력했습니다. 내용을 확인하고 수정해 주세요.',
    );
    await expect(field(page).getByRole('button', { name: 'AI로 설명 제안받기' })).toBeFocused();
  });

  test('AI가 확신하지 못하면 "설명 요청"을 권한다', async ({ page }) => {
    await openContent(page);
    await upload(page, 'unclear.png');

    await field(page).getByRole('button', { name: 'AI로 설명 제안받기' }).click();
    await sendImageDialog(page).getByRole('button', { name: '보내기', exact: true }).click();

    await expect(liveRegion(page)).toHaveText(
      '이미지 설명 제안이 준비되었습니다. AI가 확신하지 못해 설명 요청을 권합니다.',
    );
    await expect(suggestion(page)).toContainText(
      'AI가 이 이미지를 확신하지 못합니다. "설명 요청"으로 두고 이미지를 아는 사람에게 확인을 부탁하는 것이 좋습니다.',
    );
    await suggestion(page).getByRole('button', { name: '설명 요청으로 두기' }).click();
    await expect(field(page).getByRole('radio', { name: /^설명 요청/ })).toBeChecked();
    await expect(field(page).getByRole('textbox', { name: /^대체 텍스트/ })).toHaveValue('');
  });

  test('[보내지 않기]를 누르면 이미지를 보내지 않는다', async ({ page }) => {
    await openContent(page);
    await upload(page, 'banner.png');
    let requested = false;
    page.on('request', (request) => {
      if (request.url().includes('/alt-text')) requested = true;
    });

    await field(page).getByRole('button', { name: 'AI로 설명 제안받기' }).click();
    await sendImageDialog(page).getByRole('button', { name: '보내지 않기' }).click();

    await expect(liveRegion(page)).toHaveText('이미지를 보내지 않았습니다.');
    await expect(suggestion(page)).toHaveCount(0);
    expect(requested).toBe(false);
  });

  test('사이트 설정에서 이미지 보내기를 켜지 않았으면 제안 버튼이 없다', async ({ page }) => {
    await openContent(page, { ...ON, aiAltTextImages: false });
    await upload(page, 'banner.png');

    await expect(field(page).getByRole('textbox', { name: /^대체 텍스트/ })).toBeVisible();
    await expect(field(page).getByRole('button', { name: 'AI로 설명 제안받기' })).toHaveCount(0);
  });
});

test.describe('AI 번역 초안', () => {
  const draft = (page: Page) => page.getByRole('region', { name: 'AI 번역 초안' });

  test('초안은 [폼에 입력]을 눌러야 들어가고, 저장한 글은 "AI 번역"으로 기록되어 목록에 표시된다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/translations/board-post/3/new?locale=en', ON);
    await expect(editorArea(page)).toBeVisible();

    await draft(page).getByRole('button', { name: '영어 번역 초안 만들기' }).click();
    // 원문에 이메일 주소가 있다
    await personalDialog(page).getByRole('button', { name: '확인하고 보내기' }).click();

    await expect(draft(page).getByRole('heading', { level: 3 })).toBeFocused();
    await expect(liveRegion(page)).toHaveText('영어 번역 초안이 준비되었습니다.');
    await expect(suggestion(page)).toContainText('AI가 만든 내용');
    await expect(suggestion(page).locator('[lang="en"] p')).toHaveText([
      '[en] 시설 이용 시간 변경',
      '[en] 시설 이용 시간 변경의 본문입니다.',
      '[en] 문의: office@example.org',
    ]);
    // 아직 폼은 원문 그대로다
    await expect(page.getByRole('textbox', { name: /^제목/ })).toHaveValue('시설 이용 시간 변경');

    await suggestion(page).getByRole('button', { name: '폼에 입력' }).click();
    await expect(page.getByRole('textbox', { name: /^제목/ })).toHaveValue(
      '[en] 시설 이용 시간 변경',
    );
    await expect(editorArea(page).locator('p').first()).toHaveText(
      '[en] 시설 이용 시간 변경의 본문입니다.',
    );
    await expect(
      main(page).getByText('저장한 글은 "AI 번역"으로 기록됩니다', { exact: false }),
    ).toBeVisible();

    // 사람이 고쳐서 저장한다
    await page.getByRole('textbox', { name: /^제목/ }).fill('Opening hours have changed');
    const sent = page.waitForRequest((request) => request.url().endsWith('/drafts'));
    await page.getByRole('button', { name: '번역 글 만들기' }).click();
    expect((await sent).postDataJSON()).toMatchObject({ locale: 'en', aiTranslated: true });

    await expect(h1(page, '게시글 편집')).toBeVisible();
    await expect(main(page).getByText('AI 번역', { exact: true }).first()).toBeVisible();
    const id = Number(/\/board-posts\/(\d+)$/.exec(page.url())?.[1]);
    expect(await post(page, id)).toMatchObject({ aiAssist: 'TRANSLATION', status: 'DRAFT' });
    // 번역 글을 고쳐 저장해도 "AI 번역" 기록은 지워지지 않는다
    await page.getByRole('button', { name: '저장', exact: true }).click();
    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
    expect((await post(page, id)).aiAssist).toBe('TRANSLATION');

    await page.goto('/board-posts');
    await expect(
      page.getByRole('row', { name: /Opening hours have changed/ }).getByText('AI 번역'),
    ).toBeVisible();
    // 공개하면 공개 응답에도 표시 값이 실린다(미리보기는 공개 상세와 같은 모양이다)
    await page.goto(`/preview/board-post/${id}`);
    await expect(page.locator('[data-kasl-ai-assist="TRANSLATION"]')).toHaveText(
      'AI 번역: AI가 번역한 글입니다. 원문과 뜻이 다를 수 있습니다.',
    );
  });

  test('초안을 넣지 않고 사람이 번역해 저장하면 "AI 번역"으로 기록되지 않는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/translations/board-post/3/new?locale=en', ON);
    await expect(editorArea(page)).toBeVisible();

    await draft(page).getByRole('button', { name: '영어 번역 초안 만들기' }).click();
    await personalDialog(page).getByRole('button', { name: '확인하고 보내기' }).click();
    await suggestion(page).getByRole('button', { name: '적용하지 않음' }).click();
    await expect(draft(page).getByRole('heading', { level: 2 })).toBeFocused();

    const sent = page.waitForRequest((request) => request.url().endsWith('/drafts'));
    await page.getByRole('button', { name: '번역 글 만들기' }).click();
    expect((await sent).postDataJSON()).not.toHaveProperty('aiTranslated');
    await expect(h1(page, '게시글 편집')).toBeVisible();
  });
});

test.describe('사용량', () => {
  test('요청 수와 토큰 수, 작업별 사용량과 대화 통계를 서버 값으로 보이고 금액은 보이지 않는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/', ON);
    // 사용량은 메뉴의 설정 묶음에 있다
    await (await menuLink(page, 'AI 사용량')).click();

    await expect(h1(page, 'AI 사용량')).toBeFocused();
    const summary = main(page).getByRole('region', { name: /사용량$/ });
    await expect(summary.getByRole('definition')).toHaveText(['128', '120,000', '30,000']);
    // 금액은 세지 않는다: 공급자의 단가가 바뀌면 틀린다
    await expect(summary).toContainText('이 화면에서는 요금을 계산하지 않습니다.');
    await expect(summary.getByRole('progressbar')).toHaveCount(0);
    await expect(main(page)).not.toContainText('US$');
    await expect(
      main(page)
        .getByRole('table', { name: /작업별 사용량/ })
        .getByRole('rowheader'),
    ).toHaveText([/다듬기$/, /번역 초안$/, /관리자 챗봇$/, /방문자 AI$/]);
    await expect(
      main(page)
        .getByRole('table', { name: /대화 통계/ })
        .getByRole('rowheader'),
    ).toHaveText([
      /AI 도우미: 질문$/,
      /방문자 AI: 질문$/,
      /방문자 AI: 개인정보 차단$/,
      /방문자 AI: 방문자 한도 초과$/,
    ]);

    // 조회할 달은 [연도][월]을 고른다. 처음부터 이번 달이 골라져 있다
    const year = main(page).getByRole('combobox', { name: '조회할 연도' });
    const month = main(page).getByRole('combobox', { name: '조회할 달' });
    expect(await chosenValue(year)).toMatch(/^\d{4}$/);
    expect(await chosenValue(month)).toMatch(/^([1-9]|1[0-2])$/);
    await expect(optionsOf(year)).toHaveCount(5);
    // 달을 바꿔 본다: 가장 이른 해의 1월
    await chooseOption(year, { index: 4 });
    await chooseOption(month, '1');
    const chosenYear = (await chosenValue(year)) ?? '';
    await page.getByRole('button', { name: '적용' }).click();
    await expect(
      main(page).getByRole('heading', { name: `${chosenYear}년 1월 사용량` }),
    ).toBeVisible();
    await expect(main(page).getByText('이 달에는 AI를 사용하지 않았습니다.')).toBeVisible();
  });

  test('키가 공급자의 사용 한도에 닿으면 경고를 보이고, 대시보드의 점검 알림이 사용량 화면으로 잇는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/ai/usage', { ...ON, aiQuotaReached: true });

    await expect(main(page).getByText('AI 사용 한도에 도달한 키가 있습니다')).toBeVisible();
    await expect(main(page)).toContainText('관리자 기능의 키:');
    const alerts = (await (
      await page.request.get('/api/admin/dashboard/review-alerts')
    ).json()) as { kind: string; link: string }[];
    expect(alerts.find((alert) => alert.kind === 'ai-quota')?.link).toBe('ai-usage');
  });

  test('최고관리자가 아니면 사용량 메뉴가 없고 주소로 들어와도 열리지 않는다', async ({ page }) => {
    await openLoggedIn(page, '/ai/usage', {
      ...ON,
      superAdmin: false,
      permissions: ['board:VIEW'],
    });

    await expect(h1(page, '접근 권한이 없습니다')).toBeVisible();
    await expect(assistantToggle(page)).toBeVisible();
    await expect(
      nav(page).getByRole('link', { name: 'AI 사용량', includeHidden: true }),
    ).toHaveCount(0);
  });
});

test.describe('번역 용어집', () => {
  test('메뉴의 설정 묶음에서 열고, 키보드로 줄을 더해 저장하면 다시 열어도 남는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/', ON);
    await expect(header(page).getByRole('link', { name: 'AI 번역 용어집' })).toHaveCount(0);
    await (await menuLink(page, 'AI 번역 용어집')).click();

    await expect(h1(page, 'AI 번역 용어집')).toBeFocused();
    await expect(page.getByRole('textbox', { name: '1번 원문 용어' })).toHaveValue('행사');
    await expect(page.getByRole('textbox', { name: '1번 번역(영어)' })).toHaveValue('event');
    await expect(page.getByRole('textbox', { name: /^번역하지 않을 용어/ })).toHaveValue(
      '데모재단',
    );

    await tabTo(page, page.getByRole('button', { name: '행 추가' }));
    await page.keyboard.press('Enter');
    // 더한 줄의 첫 칸으로 초점이 간다
    await expect(page.getByRole('textbox', { name: '2번 원문 용어' })).toBeFocused();
    await page.keyboard.type('강좌');
    await page.keyboard.press('Tab');
    await page.keyboard.type('course');

    const sent = page.waitForRequest(
      (request) => request.url().endsWith('/glossary') && request.method() === 'PUT',
    );
    await page.getByRole('button', { name: '저장', exact: true }).click();
    expect((await sent).postDataJSON()).toMatchObject({
      terms: [
        { term: '행사', translations: { en: 'event' } },
        { term: '강좌', translations: { en: 'course' } },
      ],
      keep: ['데모재단'],
    });
    await expect(actionStatus(page, /에 용어집을 저장했습니다\.$/)).toBeVisible();

    await page.reload();
    await expect(page.getByRole('textbox', { name: '2번 원문 용어' })).toHaveValue('강좌');
  });

  test('용어집 메뉴를 볼 수만 있으면 고칠 수 없다', async ({ page }) => {
    await openLoggedIn(page, '/ai/glossary', {
      ...ON,
      superAdmin: false,
      permissions: ['board:VIEW', 'ai-glossary:VIEW'],
    });

    await expect(main(page)).toContainText('이 용어집을 수정할 권한이 없어 보기만 할 수 있습니다.');
    await expect(page.getByRole('textbox', { name: '1번 원문 용어' })).toHaveAttribute(
      'readonly',
      '',
    );
    await expect(main(page).getByRole('button', { name: '저장', exact: true })).toHaveCount(0);
  });
});

test.describe('관리자 챗봇', () => {
  const question = (page: Page) => panel(page).getByRole('textbox', { name: /^질문/ });
  const log = (page: Page) => page.locator('[data-kasl-ai-log] > li');
  const cards = (page: Page) => page.getByRole('region', { name: '확인이 필요한 작업' });
  const send = (page: Page) => panel(page).getByRole('button', { name: '보내기', exact: true });

  async function ask(page: Page, text: string): Promise<void> {
    await question(page).fill(text);
    await send(page).click();
  }

  /** 대시보드에서 머리글의 [AI 도우미]로 곁 패널을 연다 */
  async function openAssistant(page: Page, patch: FakeWorldPatch = ON): Promise<void> {
    await openLoggedIn(page, '/', patch);
    await assistantToggle(page).click();
    await expect(question(page)).toBeFocused();
  }

  test('머리글 버튼으로 화면을 옮기지 않고 곁 패널을 열고, 답이 오면 한 번 알리며 초점은 질문 칸에 남는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/', ON);
    await expect(assistantToggle(page)).toHaveAttribute('aria-expanded', 'false');
    await expect(panel(page)).toHaveCount(0);
    await assistantToggle(page).click();

    // 화면은 그대로이고, 오른쪽 패널(이름 있는 보조 영역)이 열리며 초점이 질문 칸으로 간다
    await expect(page).toHaveURL(/\/$/);
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
    await expect(assistantToggle(page)).toHaveAttribute('aria-expanded', 'true');
    await expect(panel(page)).toBeVisible();
    await expect(question(page)).toBeFocused();
    await expect(panel(page).getByText('AI가 답변합니다.', { exact: false })).toBeVisible();
    // 넓은 화면에서는 본문과 나란히 있다
    const mainBox = await main(page).boundingBox();
    const panelBox = await panel(page).boundingBox();
    expect(mainBox !== null && panelBox !== null && panelBox.x >= mainBox.x + mainBox.width).toBe(
      true,
    );
    // 쓸 수 있는 도구와 위험 수준을 미리 보인다
    await expect(
      panel(page).getByRole('region', { name: '사용할 수 있는 도구' }).getByRole('listitem'),
    ).toHaveText(['게시글 목록 조회 (조회)', '게시글 숨기기 (변경, 확인한 뒤에만 실행)']);
    await expect(question(page)).toHaveAccessibleDescription(
      '2000자까지 입력할 수 있습니다. 이 대화의 남은 질문: 10개.',
    );

    // 키보드만으로 묻는다
    await tabTo(page, question(page));
    await page.keyboard.type('글 목록을 알려 줘');
    await page.keyboard.press('Tab');
    await expect(send(page)).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(log(page)).toHaveCount(2);
    await expect(log(page).nth(0)).toContainText('글 목록을 알려 줘');
    await expect(log(page).nth(1)).toContainText('AI가 만든 내용');
    await expect(log(page).nth(1)).toContainText('공개된 게시글은 8건입니다.');
    await expect(log(page).nth(1)).toContainText('도구: 게시글 목록 조회 (실행함)');
    await expect(liveRegion(page)).toHaveText(/^AI 답변: 공개된 게시글은 8건입니다\./);
    await expect(
      page.getByRole('status').filter({ hasText: 'AI가 답변을 작성하고 있습니다' }),
    ).toHaveCount(0);
    await expect(question(page)).toHaveValue('');
    await expect(question(page)).toHaveAccessibleDescription(/남은 질문: 9개\./);
  });

  test('메뉴를 옮겨도 패널과 대화가 남고, 답의 화면 링크는 본문만 바꾼다', async ({ page }) => {
    await openAssistant(page);
    await ask(page, '글 목록을 알려 줘');
    await expect(log(page)).toHaveCount(2);
    await question(page).fill('쓰던 질문');

    await (await menuLink(page, '휴지통')).click();
    await expect(h1(page, '휴지통')).toBeVisible();
    await expect(panel(page)).toBeVisible();
    await expect(log(page)).toHaveCount(2);
    await expect(question(page)).toHaveValue('쓰던 질문');

    await ask(page, '지운 글은 휴지통에서?');
    await expect(log(page)).toHaveCount(4);
    // 보이는 메뉴의 화면 주소만 링크다
    await expect(log(page).nth(3).getByRole('link')).toHaveText(['/trash']);
    await (await menuLink(page, '대시보드')).click();
    await expect(page).toHaveURL(/\/$/);
    await log(page).nth(3).getByRole('link', { name: '/trash' }).click();
    await expect(h1(page, '휴지통')).toBeVisible();
    await expect(panel(page)).toBeVisible();
    await expect(log(page)).toHaveCount(4);

    // 다시 읽어도 열린 채 대화를 잇는다(탭 저장소)
    await page.reload();
    await expect(panel(page)).toBeVisible();
    await expect(log(page)).toHaveCount(4);
  });

  test('키보드: 단축키로 본문과 패널을 오가고, Esc나 [닫기]로 닫으면 초점이 머리글 버튼으로 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/', ON);
    await expect(assistantToggle(page)).toHaveAttribute('aria-keyshortcuts', 'Alt+Shift+A');

    // 닫혀 있으면 연다
    await page.keyboard.press('Alt+Shift+KeyA');
    await expect(question(page)).toBeFocused();
    await expect(panel(page)).toContainText('Alt+Shift+A');

    // 패널 → 본문(들어오기 전 자리가 없으면 본문 영역) → 패널
    await page.keyboard.press('Alt+Shift+KeyA');
    await expect(main(page)).toBeFocused();
    await tabTo(page, nav(page).getByRole('link', { name: '대시보드' }), 'Shift+Tab');
    await page.keyboard.press('Alt+Shift+KeyA');
    await expect(question(page)).toBeFocused();
    await page.keyboard.press('Alt+Shift+KeyA');
    await expect(nav(page).getByRole('link', { name: '대시보드' })).toBeFocused();

    // 패널 안의 Esc는 닫고 초점을 머리글 버튼으로 돌린다
    await page.keyboard.press('Alt+Shift+KeyA');
    await expect(question(page)).toBeFocused();
    await page.keyboard.press('Escape');
    await expect(panel(page)).toHaveCount(0);
    await expect(assistantToggle(page)).toBeFocused();
    await expect(assistantToggle(page)).toHaveAttribute('aria-expanded', 'false');

    await page.keyboard.press('Enter');
    await expect(question(page)).toBeFocused();
    await panel(page).getByRole('button', { name: 'AI 도우미 닫기' }).click();
    await expect(assistantToggle(page)).toBeFocused();
  });

  test('넓은 화면에서는 분리선으로 폭을 바꾸고 이 브라우저에 기억한다', async ({ page }) => {
    await openAssistant(page);
    const resizer = page.getByRole('separator', { name: 'AI 도우미 너비 조절' });
    await expect(resizer).toHaveAttribute('aria-valuenow', '400');
    await resizer.focus();
    await page.keyboard.press('ArrowLeft');
    await expect(resizer).toHaveAttribute('aria-valuenow', '432');
    await expect.poll(async () => (await panel(page).boundingBox())?.width).toBe(432);
    await page.keyboard.press('Home');
    await expect(resizer).toHaveAttribute('aria-valuenow', '320');

    await page.reload();
    await expect(page.getByRole('separator', { name: 'AI 도우미 너비 조절' })).toHaveAttribute(
      'aria-valuenow',
      '320',
    );
  });

  test('좁은 화면에서는 패널이 화면 전체를 덮고, 나머지는 조작할 수 없으며, 화면 링크를 누르면 닫혀 본문을 보인다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 360, height: 800 });
    await openAssistant(page);
    const box = await panel(page).boundingBox();
    expect(box?.x).toBe(0);
    expect(box?.width).toBe(360);
    // 덮인 나머지는 inert라 초점이 가지 않는다
    await expect(page.locator('main')).toHaveAttribute('inert', '');
    await expect(page.locator('header')).toHaveAttribute('inert', '');
    await expect(page.getByRole('separator')).toHaveCount(0);

    await ask(page, '지운 글은 휴지통에서?');
    await log(page).nth(1).getByRole('link', { name: '/trash' }).click();
    await expect(panel(page)).toHaveCount(0);
    await expect(h1(page, '휴지통')).toBeVisible();
    await expect(page.locator('main')).not.toHaveAttribute('inert');

    // 다시 열면 대화가 남아 있다
    await assistantToggle(page).click();
    await expect(log(page)).toHaveCount(2);
    await page.keyboard.press('Alt+Shift+KeyA');
    await expect(panel(page)).toHaveCount(0);
    await expect(assistantToggle(page)).toBeFocused();
  });

  for (const size of [
    { width: 1440, height: 720 },
    { width: 320, height: 640 },
  ]) {
    test(`${String(size.width)}px: 질문 칸은 대화가 짧든 길든 패널 맨 아래에 붙고, 대화 영역만 스크롤한다`, async ({
      page,
    }) => {
      await page.setViewportSize(size);
      await openAssistant(page);
      const body = panel(page).locator('[data-kasl-side-panel-body]');
      const footer = panel(page).locator('[data-kasl-side-panel-footer]');
      /** 바닥(질문 칸)의 아래 끝과 패널의 아래 끝 사이 */
      const gap = async () => {
        const panelBox = await panel(page).boundingBox();
        const footerBox = await footer.boundingBox();
        if (panelBox === null || footerBox === null) throw new Error('패널이 그려지지 않았습니다');
        // 질문 칸 전체가 창 안에 있다(페이지 맨 위에서도 머리글 아래의 패널이 창 밖으로 넘치지 않는다)
        expect(footerBox.y + footerBox.height).toBeLessThanOrEqual(size.height);
        return panelBox.y + panelBox.height - (footerBox.y + footerBox.height);
      };
      const overflow = () =>
        body.evaluate((element) => element.scrollHeight - element.clientHeight);

      // 대화가 없어도 질문 칸은 패널 맨 아래에 있다(패널의 테두리 1px 안)
      await page.evaluate(() => {
        window.scrollTo(0, 0);
      });
      await expect(footer.getByRole('textbox', { name: /^질문/ })).toBeVisible();
      expect(await gap()).toBeLessThanOrEqual(1);

      // 대화가 길어지면 대화 영역만 스크롤하고, 질문 칸은 그대로 맨 아래다
      for (let count = 1; count === 1 || (count <= 5 && (await overflow()) <= 0); count += 1) {
        await ask(page, `질문 ${String(count)}: 글 목록을 알려 줘`);
        await expect(log(page)).toHaveCount(count * 2);
      }
      expect(await overflow()).toBeGreaterThan(0);
      expect(await gap()).toBeLessThanOrEqual(1);
      await expect(question(page)).toBeInViewport();
      // 새 답이 보이게 대화 영역이 옮겨 간다
      await expect(log(page).last()).toBeInViewport();
      // 넘치는 대화 영역은 키보드로도 스크롤할 수 있게 이름 있는 영역이 되어 초점을 받는다
      await expect(panel(page).getByRole('region', { name: 'AI 도우미 내용' })).toHaveAttribute(
        'tabindex',
        '0',
      );
    });
  }

  test('답은 꾸밈 없는 글이다: 태그가 글자로 보인다', async ({ page }) => {
    await openAssistant(page);

    await ask(page, '<b>굵게</b> <img src=x onerror=alert(1)>');

    await expect(log(page).nth(1)).toContainText(
      '"<b>굵게</b> <img src=x onerror=alert(1)>"에 대한 답입니다.',
    );
    await expect(log(page).locator('b, img')).toHaveCount(0);
  });

  test('변경 도구는 확인 카드가 되고, 키보드로 [실행]해야 실행된다', async ({ page }) => {
    await openAssistant(page);
    // 가장 최근에 공개한 글은 12번("신청서 서식")이다
    expect((await post(page, 12)).status).toBe('PUBLISHED');

    // 질문부터 키보드로 한다. 마우스로 [보내기]를 누른 바로 뒤의 Shift+Tab은 WebKit(Playwright의 Linux 빌드)에서 초점을
    // 옮기지 않는다(몇 번을 눌러도 [보내기]에 머문다. Tab은 움직인다). 키보드로만 쓰면 세 엔진 모두 같은 순서로 움직인다
    await tabTo(page, question(page));
    await page.keyboard.type('맨 위의 글을 숨겨 줘');
    await page.keyboard.press('Tab');
    await page.keyboard.press('Enter');

    await expect(log(page).nth(1)).toContainText('도구: 게시글 숨기기 (확인 대기)');
    await expect(liveRegion(page)).toHaveText(/확인이 필요한 작업이 1건 있습니다\.$/);
    // 무엇을 하려는지 카드에 적혀 있다. 아직 실행되지 않았다
    const card = cards(page).getByRole('listitem');
    await expect(card).toContainText('게시글 숨기기');
    await expect(card).toContainText(
      '"신청서 서식" 게시글을 숨김 상태로 바꿉니다. 방문자에게 보이지 않게 됩니다.',
    );
    expect((await post(page, 12)).status).toBe('PUBLISHED');

    await tabTo(page, card.getByRole('button', { name: '실행', exact: true }), 'Shift+Tab');
    await page.keyboard.press('Enter');

    // 버튼이 사라진 자리 대신 결과 줄로 초점이 간다
    const result = card.locator('p[tabindex="-1"]');
    await expect(result).toBeFocused();
    await expect(result).toHaveText(
      '실행했습니다: 게시글 숨기기. 게시글을 숨김 상태로 바꿨습니다.',
    );
    await expect(card.getByRole('button')).toHaveCount(0);
    expect((await post(page, 12)).status).toBe('HIDDEN');
  });

  test('[하지 않기]를 누르면 실행하지 않는다', async ({ page }) => {
    await openAssistant(page);

    await ask(page, '맨 위의 글을 숨겨 줘');
    const card = cards(page).getByRole('listitem');
    await card.getByRole('button', { name: '하지 않기' }).click();

    await expect(card.locator('p[tabindex="-1"]')).toHaveText(
      '실행하지 않았습니다: 게시글 숨기기.',
    );
    await expect(card.locator('p[tabindex="-1"]')).toBeFocused();
    expect((await post(page, 12)).status).toBe('PUBLISHED');
  });

  test('질문의 개인정보는 확인을 받은 뒤에만 보낸다', async ({ page }) => {
    await openAssistant(page);

    await ask(page, '010-1234-5678 번호로 온 문의에 답하는 법');
    await expect(personalDialog(page)).toContainText('전화번호로 보이는 내용');
    await personalDialog(page).getByRole('button', { name: '보내지 않기' }).click();
    await expect(log(page)).toHaveCount(0);
    // 쓴 글은 그대로 남는다
    await expect(question(page)).toHaveValue('010-1234-5678 번호로 온 문의에 답하는 법');

    await send(page).click();
    await personalDialog(page).getByRole('button', { name: '확인하고 보내기' }).click();
    await expect(log(page)).toHaveCount(2);
  });

  test('대화가 만료되면(410) 알리고 새 대화로 이어 간다', async ({ page }) => {
    await openAssistant(page);
    await ask(page, '첫 질문');
    await expect(log(page)).toHaveCount(2);
    await world(page, { aiExpireConversations: true });

    await ask(page, '둘째 질문');

    await expect(log(page)).toHaveCount(4);
    await expect(
      panel(page).getByText('앞의 대화가 만료되어 새 대화로 이어 갑니다.', { exact: false }),
    ).toBeVisible();
    await expect(liveRegion(page)).toHaveText(/^앞의 대화가 만료되어 새 대화로 이어 갑니다\./);
    // 새 대화의 첫 질문이다
    await expect(question(page)).toHaveAccessibleDescription(/남은 질문: 9개\./);
  });

  test('대화의 질문 수를 다 쓰면 새 대화를 권하고, [새 대화]는 처음으로 되돌린다', async ({
    page,
  }) => {
    await openAssistant(page, { ...ON, aiMaxQuestions: 1 });
    await expect(question(page)).toHaveAccessibleDescription(/남은 질문: 1개\./);

    await ask(page, '하나뿐인 질문');

    await expect(log(page)).toHaveCount(2);
    await expect(question(page)).toHaveCount(0);
    const notice = panel(page).locator('[data-kasl-notice]').filter({
      hasText: '이 대화에서 할 수 있는 질문을 모두 사용했습니다. 새 대화를 시작해 주세요.',
    });
    await notice.getByRole('button', { name: '새 대화' }).click();

    await expect(log(page)).toHaveCount(0);
    await expect(question(page)).toBeFocused();
    await expect(liveRegion(page)).toHaveText('새 대화를 시작합니다.');
  });

  test('한도 초과와 거절을 안내하고, 빈 질문은 보내지 않는다', async ({ page }) => {
    await openAssistant(page, { ...ON, aiFailure: 'quota' });

    await send(page).click();
    await expect(question(page)).toBeFocused();
    await expect(question(page)).toHaveAccessibleDescription(/^질문을 입력해 주세요\./);

    await ask(page, '안녕하세요');
    await expect(panel(page)).toContainText(
      'AI 사용 한도에 도달했습니다. 최고관리자에게 알려 주세요.',
    );
    await expect(log(page)).toHaveCount(0);
    await expect(question(page)).toHaveValue('안녕하세요');

    await world(page, { aiFailure: 'refused' });
    await send(page).click();
    await expect(log(page).nth(1)).toContainText('AI가 이 질문에는 답하지 않았습니다.');
    await expect(liveRegion(page)).toHaveText(/AI가 이 질문에는 답하지 않았습니다\.$/);
  });
});

test.describe('axe 접근성 검사 (위반 0건): AI', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 작성 보조의 제안`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/board-posts/4', ON);
      await present(page, '.kasl-editor-content');
      await page.locator('[data-kasl-ai-writing] button').nth(2).click();
      await page.locator('[role="alertdialog"] button').last().click();
      await present(page, '[data-kasl-ai-suggestion]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 개인정보 확인 대화상자`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/board-posts/4', ON);
      await present(page, '.kasl-editor-content');
      await page.locator('[data-kasl-ai-writing] button').first().click();
      await present(page, '[role="alertdialog"]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 대체 텍스트 제안`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/content', ON);
      await page.locator('[data-kasl-image-slot-field] input[type="file"]').setInputFiles({
        name: 'unclear.png',
        mimeType: 'image/png',
        buffer: png(200, 100),
      });
      await present(page, '[data-kasl-ai-alt] button');
      await page.locator('[data-kasl-ai-alt] button').click();
      await present(page, '[role="alertdialog"]');
      // 이미지를 보낼지 묻는 대화상자
      await expectNoViolations(page);
      await page.locator('[role="alertdialog"] button').last().click();
      await present(page, '[data-kasl-ai-suggestion]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: AI 번역 초안`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/translations/board-post/7/new?locale=en', ON);
      await present(page, '.kasl-editor-content');
      await page.locator('[data-kasl-ai-translate] button').click();
      await page.locator('[role="alertdialog"] button').last().click();
      await present(page, '[data-kasl-ai-suggestion]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 사용량`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/ai/usage', { ...ON, aiQuotaReached: true });
      await present(page, 'main table tbody tr');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 용어집`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/ai/glossary', ON);
      await present(page, '[data-kasl-ai-glossary-row]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 챗봇 곁 패널의 대화와 확인 카드`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/', ON);
      await present(page, '[data-kasl-side-panel-toggle]');
      await page.locator('[data-kasl-side-panel-toggle]').click();
      await page.locator('aside form textarea').fill('맨 위의 글을 숨겨 줘');
      await page.locator('aside form button[type="submit"]').click();
      await present(page, '[data-kasl-ai-action="PENDING"]');

      await expectNoViolations(page);
    });
  }

  for (const path of ['/board-posts/4', '/ai/usage', 'assistant', '/ai/glossary']) {
    test(`좁은 화면(320px) ${path}: 페이지 가로 스크롤이 없고 위반이 없다`, async ({ page }) => {
      await page.setViewportSize({ width: 320, height: 800 });
      // 챗봇은 화면이 아니라 곁 패널이다: 대시보드에서 열면 화면 전체를 덮는다
      await openForAxe(page, path === 'assistant' ? '/' : path, ON);
      if (path === 'assistant') {
        await present(page, '[data-kasl-side-panel-toggle]');
        await page.locator('[data-kasl-side-panel-toggle]').click();
        await page.locator('aside form textarea').fill('맨 위의 글을 숨겨 줘');
        await page.locator('aside form button[type="submit"]').click();
        await present(page, '[data-kasl-ai-action="PENDING"]');
      } else {
        await present(
          page,
          '[data-kasl-ai-writing], main table tbody tr, [data-kasl-ai-glossary-row]',
        );
      }

      expect(
        await page.evaluate(
          () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
        ),
      ).toBeLessThanOrEqual(0);
      await expectNoViolations(page);
    });
  }
});
