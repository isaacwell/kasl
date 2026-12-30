import { type Page, expect, test } from '@playwright/test';
import {
  ADMIN,
  END_OF_DOCUMENT,
  type Theme,
  editorArea,
  expandMenuGroups,
  expectNoViolations,
  h1,
  main,
  nav,
  notices,
  openForAxe,
  openLoggedIn,
  press,
  publishPanel,
  server,
  statusLine,
  tabTo,
  world,
  SAVED_AT,
  actionStatus,
} from './helpers.ts';
import { chooseOption } from './select-helpers.ts';

/*
 * 견본 게시물(게시물형)의 관리자 화면: 목록, 만들기·편집, 미리 보기.
 * 부품 하나하나의 동작은 코어의 E2E가 본다. 여기서는 화면으로 조립한 흐름을 본다.
 */

const POSTS = '/api/admin/example-posts';
const DAY = 24 * 60 * 60 * 1000;

interface Post {
  title: string;
  startsOn: string;
  endsOn: string | null;
  venue: string;
  status: string;
  locale: string;
  version: number;
  body: { html: string };
}

const titleField = (page: Page) => page.getByRole('textbox', { name: /^제목/ });
const startsOnField = (page: Page) => page.getByLabel(/^행사 시작일/);
const endsOnField = (page: Page) => page.getByLabel(/^행사 종료일/);
const venueField = (page: Page) => page.getByRole('textbox', { name: /^행사 장소/ });
const saveButton = (page: Page) => page.getByRole('button', { name: '저장', exact: true });
const postTable = (page: Page) => page.getByRole('table', { name: /행사 안내 목록/ });

/**
 * 키보드로 필수 칸인 행사 시작일과 장소를 채운다(하루 행사).
 * 날짜 칸 안의 조각을 치는 방식은 브라우저마다 달라 값은 한 번에 넣는다(마우스는 쓰지 않는다)
 */
async function fillEvent(page: Page, startsOn: string, venue: string): Promise<void> {
  await tabTo(page, startsOnField(page));
  await startsOnField(page).fill(startsOn);
  await tabTo(page, venueField(page));
  await page.keyboard.type(venue);
}

/** 편집 화면을 연다. 에디터 번들을 불러와 편집 영역이 보일 때까지 기다린다 */
async function openEdit(page: Page, id: number | 'new'): Promise<void> {
  await openLoggedIn(page, `/example-posts/${id}`);
  await expect(editorArea(page)).toBeVisible();
}

test.describe('화면 구조', () => {
  test('메뉴: 견본 기능 셋이 콘텐츠 묶음에서 코어 메뉴 뒤에 등록한 순서로 있다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/example-posts');
    // 메뉴는 지금 화면이 든 묶음만 펼친다. 전체 이름·순서를 보려고 모두 편다
    await expandMenuGroups(page);

    await expect(nav(page)).toMatchAriaSnapshot(`
      - navigation "관리자 메뉴":
        - list:
          - listitem:
            - link "대시보드"
        - heading "콘텐츠" [level=2]:
          - button "콘텐츠" [expanded]
        - list:
          - listitem:
            - link "팝업존"
          - listitem:
            - link "게시판"
          - listitem:
            - link "행사 안내"
          - listitem:
            - link "사업 분야"
          - listitem:
            - link "인사말"
          - listitem:
            - link "휴지통"
        - heading "소통·접수" [level=2]
        - list:
          - listitem:
            - link "폼 접수"
        - heading "개인정보" [level=2]
        - list:
          - listitem:
            - link "개인정보 처리방침"
          - listitem:
            - link "내부 관리계획"
        - heading "보안·점검" [level=2]
        - list:
          - listitem:
            - link "계정 관리"
          - listitem:
            - link "역할과 권한"
          - listitem:
            - link "감사 로그"
          - listitem:
            - link "정기 점검"
          - listitem:
            - link "IP 접근 제어"
        - heading "설정" [level=2]
        - list:
          - listitem:
            - link "게시판 설정"
          - listitem:
            - link "옛 주소 연결"
          - listitem:
            - link "사이트 설정"
    `);
  });

  test('목록', async ({ page }) => {
    await openLoggedIn(page, '/example-posts');
    await expect(postTable(page)).toBeVisible();

    await expect(main(page)).toMatchAriaSnapshot(`
      - heading "행사 안내" [level=1]
      - paragraph
      - link "새 글"
      - search "행사 안내 검색 조건":
        - combobox "언어"
        - searchbox "제목 검색"
        - button "적용"
      - table:
        - rowgroup:
          - row:
            - columnheader "제목"
            - columnheader "행사 날짜와 장소"
            - columnheader "공개 상태"
            - columnheader "언어"
            - columnheader "수정 일시"
            - columnheader "관리"
      - navigation:
        - list
    `);
  });

  test('편집', async ({ page }) => {
    await openEdit(page, 26);

    await expect(main(page)).toMatchAriaSnapshot(`
      - heading "행사 안내 편집" [level=1]
      - textbox "제목 (필수)"
      - textbox "행사 시작일 (필수)"
      - textbox "행사 종료일"
      - textbox "행사 장소 (필수)"
      - group "본문 (필수)":
        - group "본문 편집기":
          - toolbar "본문 서식 도구"
          - textbox "본문"
      - group "첨부 파일":
        - button "파일 선택"
      - region "게시 설정":
        - heading "게시 설정" [level=2]
        - region "공개 상태":
          - heading "공개 상태" [level=3]
          - button "공개"
          - button "예약 공개"
      - button "저장"
      - button "저장하고 공개"
      - link "목록으로"
      - link "미리 보기"
      - button "휴지통으로"
      - region "번역본":
        - heading "번역본" [level=2]
        - list:
          - listitem:
            - strong: 한국어
          - listitem:
            - strong: 영어
            - link "영어 번역 만들기"
    `);
    // 맨 위 요약 줄: 상태 · 언어 · 마지막 저장 시각
    await expect(page.locator('[data-kasl-edit-summary]')).toContainText(/상태\s*임시/);
    await expect(page.locator('[data-kasl-edit-summary]')).toContainText('마지막 저장');
  });

  test('미리 보기', async ({ page }) => {
    await openLoggedIn(page, '/preview/example-post/24');

    await expect(main(page)).toMatchAriaSnapshot(`
      - region "미리 보기":
        - link "편집 화면으로 돌아가기"
        - button "미리 보기 새로 고침"
      - article:
        - heading "봄 행사 안내" [level=1]
        - term: 행사 날짜
        - definition:
          - time: 2026. 4. 8.
          - text: "~"
          - time: 2026. 4. 9.
        - term: 장소
        - definition: 대강당과 앞마당
        - heading "행사 개요" [level=2]
    `);
  });
});

test.describe('목록', () => {
  test('스모크: 글이 최근 것부터 보이고 상태·언어가 글자로 보인다. 제목 링크로 편집 화면에 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/example-posts');
    const table = postTable(page);

    await expect(table).toContainText('모두 24건.');
    const scheduled = table.getByRole('row').filter({ hasText: '여름 공개 강좌 (예약)' });
    await expect(scheduled).toContainText(/예약\s*예약 시각/);
    await expect(table.getByRole('row').filter({ hasText: 'Year-end open house' })).toContainText(
      '영어',
    );
    // 행사 날짜와 장소
    const spring = table.getByRole('row').filter({ hasText: '봄 행사 안내' });
    await expect(spring).toContainText('2026. 4. 8. ~ 2026. 4. 9.');
    await expect(spring).toContainText('대강당과 앞마당');
    await expect(page).toHaveTitle('행사 안내 - KASL 데모');

    await press(page, table.getByRole('link', { name: '봄 행사 안내' }));

    await expect(h1(page, '행사 안내 편집')).toBeFocused();
    await expect(titleField(page)).toHaveValue('봄 행사 안내');
  });

  test('언어 필터는 [적용]을 눌러야 바뀌고 주소에 남는다. 그 언어의 글만 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/example-posts');
    const table = postTable(page);
    await expect(table).toContainText('모두 24건.');

    await chooseOption(page.getByRole('combobox', { name: '언어' }), { label: '영어' });
    await expect(table).toContainText('모두 24건.');
    await page.getByRole('button', { name: '적용' }).click();

    await expect(page).toHaveURL(/locale=en/);
    await expect(table.getByRole('row').filter({ hasText: 'Year-end open house' })).toBeVisible();
    await expect(table.getByRole('row').filter({ hasText: '봄 행사 안내' })).toHaveCount(0);
  });

  test('키보드만으로: 검색은 [적용]을 눌러야 적용되고 주소에 남는다. 쪽을 옮겨도 주소에 남는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/example-posts');
    const table = postTable(page);

    // 메뉴를 하나씩 지나지 않고 본문 바로가기로 건너간다(메뉴 항목 수가 바뀌어도 같은 흐름이다)
    await press(page, page.getByRole('link', { name: '본문 바로가기' }));
    await press(
      page,
      page.getByRole('navigation', { name: /페이지/ }).getByRole('button', { name: '2' }),
    );
    await expect(page).toHaveURL(/[?&]page=2/);
    await expect(table.getByRole('row').filter({ hasText: '신제품 체험회 3' })).toBeVisible();

    await tabTo(page, page.getByRole('searchbox', { name: '제목 검색' }), 'Shift+Tab');
    await page.keyboard.type('행사');
    await expect(page).not.toHaveURL(/q=/);
    await page.keyboard.press('Enter');

    await expect(page).toHaveURL(/[?&]q=/);
    await expect(page).not.toHaveURL(/page=/);
    await expect(table).toContainText('모두 4건.');
    await expect(table.getByRole('link', { name: '봄 행사 안내' })).toBeVisible();
  });

  test('권한: 조회만 할 수 있으면 [새 글]과 [휴지통으로]가 없고, 편집 화면의 저장과 공개는 쓸 수 없다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/example-posts', {
      superAdmin: false,
      permissions: ['example-post:VIEW'],
    });

    await expect(postTable(page)).toBeVisible();
    await expect(page.getByRole('link', { name: '새 글' })).toHaveCount(0);
    await expect(
      nav(page).getByRole('link', { name: '사업 분야', includeHidden: true }),
    ).toHaveCount(0);
    await press(page, postTable(page).getByRole('button', { name: '가을 체험 행사 초안 관리' }));
    await expect(page.getByRole('menuitem', { name: '휴지통으로' })).toHaveCount(0);
    await page.keyboard.press('Enter');

    await expect(h1(page, '행사 안내 편집')).toBeFocused();
    await expect(saveButton(page)).toHaveAttribute('aria-disabled', 'true');
    await expect(main(page)).toContainText('수정 권한이 없어 저장할 수 없습니다.');
    await expect(
      publishPanel(page).getByRole('button', { name: '공개', exact: true }),
    ).toHaveAttribute('aria-disabled', 'true');
    await expect(page.getByRole('button', { name: '휴지통으로' })).toHaveCount(0);
  });
});

test.describe('만들기와 공개', () => {
  test('키보드만으로: 새 글을 쓰고 저장하면 임시 상태의 편집 화면으로 가고, 거기서 공개한다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/example-posts');

    await press(page, page.getByRole('link', { name: '새 글' }));
    await expect(h1(page, '새 글')).toBeFocused();
    await expect(editorArea(page)).toBeVisible();
    await tabTo(page, titleField(page));
    await page.keyboard.type('키보드로 쓴 글');
    await fillEvent(page, '2026-05-20', '전시실');
    await tabTo(page, editorArea(page));
    await page.keyboard.type('본문 첫 문단입니다.');
    await press(page, saveButton(page));

    await expect(h1(page, '행사 안내 편집')).toBeFocused();
    await expect(page).toHaveURL(new RegExp(`${ADMIN}/example-posts/27$`));
    await expect(notices(page)).toContainText('글을 만들었습니다. 아직 임시 저장 상태입니다.');
    await expect(statusLine(page)).toHaveText(/임시/);
    await expect(titleField(page)).toHaveValue('키보드로 쓴 글');
    await expect(editorArea(page)).toContainText('본문 첫 문단입니다.');

    // 공개 상태 부품은 본문 뒤에 있다. 편집 영역은 Esc를 누른 뒤의 Tab으로 빠져나간다
    await tabTo(page, editorArea(page));
    await page.keyboard.press('Escape');
    await press(page, publishPanel(page).getByRole('button', { name: '공개', exact: true }));

    await expect(statusLine(page)).toHaveText(/공개\s*게시 시각/);
    await expect(statusLine(page)).toBeFocused();
    await expect(notices(page)).toContainText('공개했습니다. 방문자에게 표시됩니다.');
    const saved = await server<Post>(page, `${POSTS}/27`);
    expect(saved).toMatchObject({
      title: '키보드로 쓴 글',
      startsOn: '2026-05-20',
      endsOn: null,
      venue: '전시실',
      status: 'PUBLISHED',
      locale: 'ko',
    });
    expect(saved.body.html).toBe('<p>본문 첫 문단입니다.</p>');
  });

  test('키보드만으로: [저장하고 공개]는 새 글을 만들고 바로 공개한다', async ({ page }) => {
    await openEdit(page, 'new');

    await tabTo(page, titleField(page));
    await page.keyboard.type('바로 공개하는 글');
    await fillEvent(page, '2026-05-20', '전시실');
    await tabTo(page, editorArea(page));
    await page.keyboard.type('한 번에 공개합니다.');
    await page.keyboard.press('Escape');
    await press(page, page.getByRole('button', { name: '저장하고 공개' }));

    await expect(h1(page, '행사 안내 편집')).toBeFocused();
    await expect(notices(page)).toContainText('글을 만들고 공개했습니다.');
    await expect(statusLine(page)).toHaveText(/공개\s*게시 시각/);
    await expect(page.getByRole('button', { name: '저장하고 공개' })).toHaveCount(0);
    const saved = await server<Post>(page, `${POSTS}/27`);
    expect(saved).toMatchObject({ title: '바로 공개하는 글', status: 'PUBLISHED' });
  });

  test('제목, 행사 시작일과 장소, 본문이 비면 저장하지 않고, 칸 옆에 이유를 보이며 초점을 그 칸으로 옮긴다', async ({
    page,
  }) => {
    await openEdit(page, 'new');

    await press(page, saveButton(page));
    await expect(titleField(page)).toBeFocused();
    await expect(titleField(page)).toHaveAccessibleDescription(/제목을 입력해 주세요\./);

    await expect(startsOnField(page)).toHaveAccessibleDescription(/행사 시작일을 입력해 주세요\./);
    await expect(venueField(page)).toHaveAccessibleDescription(/행사 장소를 입력해 주세요\./);

    await page.keyboard.type('제목만 있는 글');
    await press(page, saveButton(page));
    await expect(startsOnField(page)).toBeFocused();

    await fillEvent(page, '2026-05-20', '전시실');
    await press(page, saveButton(page));
    await expect(editorArea(page)).toBeFocused();
    await expect(main(page)).toContainText('본문 입력란이 비어 있습니다. 내용을 입력해 주세요.');
    await expect(page).toHaveURL(new RegExp(`${ADMIN}/example-posts/new$`));
  });

  test('종료일이 시작일보다 앞서면 저장하지 않고, 종료일 칸 옆에 이유를 보이며 초점을 옮긴다. 고치면 저장된다', async ({
    page,
  }) => {
    await openEdit(page, 26);
    await tabTo(page, startsOnField(page));
    await startsOnField(page).fill('2026-10-10');
    await tabTo(page, endsOnField(page));
    await endsOnField(page).fill('2026-10-09');
    await press(page, saveButton(page));

    await expect(endsOnField(page)).toBeFocused();
    await expect(endsOnField(page)).toHaveAttribute('aria-invalid', 'true');
    await expect(endsOnField(page)).toHaveAccessibleDescription(
      /종료일은 시작일과 같거나 시작일보다 뒤여야 합니다\. 종료일을 다시 입력해 주세요\./,
    );

    await endsOnField(page).fill('2026-10-11');
    await press(page, saveButton(page));
    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
    expect(await server<Post>(page, `${POSTS}/26`)).toMatchObject({
      startsOn: '2026-10-10',
      endsOn: '2026-10-11',
    });
  });

  test('키보드만으로: 예약 공개. 예약 시각은 한국 시간으로 넣고, 예약한 뒤 취소할 수 있다', async ({
    page,
  }) => {
    await openEdit(page, 26);
    const group = publishPanel(page).getByRole('group', { name: '예약 공개 시각' });
    const day = new Date(Date.now() + 9 * 60 * 60 * 1000 + 2 * DAY).toISOString().slice(0, 10);

    await press(page, publishPanel(page).getByRole('button', { name: '예약 공개' }));
    // 날짜·시각 칸 안의 조각을 치는 방식은 브라우저마다 달라 값은 한 번에 넣는다(마우스는 쓰지 않는다)
    await tabTo(page, group.getByLabel(/^날짜/));
    await group.getByLabel(/^날짜/).fill(day);
    await tabTo(page, group.getByLabel(/^시각/));
    await group.getByLabel(/^시각/).fill('09:30');
    await page.keyboard.press('Enter');

    await expect(statusLine(page)).toHaveText(/예약\s*예약 시각 .*오전 9:30/);
    await expect(statusLine(page)).toBeFocused();
    await expect(notices(page)).toContainText(/오전 9:30에 공개하도록 예약했습니다\./);
    expect((await server<Post>(page, `${POSTS}/26`)).status).toBe('SCHEDULED');

    await press(page, publishPanel(page).getByRole('button', { name: '예약 취소' }));
    await expect(statusLine(page)).toHaveText(/임시/);
    expect((await server<Post>(page, `${POSTS}/26`)).status).toBe('DRAFT');
  });

  test('설명이 필요한 이미지가 있는 글은 공개를 거부하고, [해당 이미지로 이동]으로 본문의 그 이미지에 간다', async ({
    page,
  }) => {
    await openEdit(page, 23);
    await expect(publishPanel(page)).toContainText(
      '설명이 필요한 이미지 1개가 있습니다. 설명을 채워야 공개할 수 있습니다.',
    );

    // 공개 상태 부품은 본문 뒤에 있다. 편집 영역은 Esc를 누른 뒤의 Tab으로 빠져나간다
    await tabTo(page, editorArea(page));
    await page.keyboard.press('Escape');
    await press(page, publishPanel(page).getByRole('button', { name: '공개', exact: true }));

    const refusal =
      '설명이 필요한 이미지 1개가 있어 공개하지 못했습니다. 이미지 설명을 채우고 저장한 뒤 다시 공개해 주세요.';
    await expect(publishPanel(page)).toContainText(refusal);
    await expect(page.locator('[data-kasl-live] [role="alert"]')).toHaveText(refusal);
    expect((await server<Post>(page, `${POSTS}/23`)).status).toBe('DRAFT');

    await tabTo(
      page,
      publishPanel(page).getByRole('button', { name: '해당 이미지로 이동' }),
      'Shift+Tab',
    );
    await page.keyboard.press('Enter');

    await expect(editorArea(page)).toBeFocused();
    await expect(editorArea(page).locator('figure.kasl-image.is-selected')).toContainText(
      'IMG_0042.jpg',
    );
  });
});

test.describe('편집', () => {
  test('키보드만으로: 제목과 본문을 고쳐 저장한다. 저장하기 전에는 공개 상태를 바꿀 수 없다', async ({
    page,
  }) => {
    await openEdit(page, 26);
    const before = await server<Post>(page, `${POSTS}/26`);
    const publish = publishPanel(page).getByRole('button', { name: '공개', exact: true });

    await tabTo(page, titleField(page));
    await page.keyboard.press('ArrowRight');
    await page.keyboard.type(' (수정)');
    await tabTo(page, editorArea(page));
    await page.keyboard.press(END_OF_DOCUMENT);
    await page.keyboard.press('Enter');
    await page.keyboard.type('키보드로 더한 문단입니다.');
    await expect(publish).toHaveAttribute('aria-disabled', 'true');
    await expect(publishPanel(page)).toContainText(/저장하지 않은 변경이 있습니다/);

    await press(page, saveButton(page));

    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
    await expect(saveButton(page)).toBeFocused();
    const saved = await server<Post>(page, `${POSTS}/26`);
    expect(saved.title).toBe(`${before.title} (수정)`);
    expect(saved.body.html).toBe(`${before.body.html}<p>키보드로 더한 문단입니다.</p>`);
    expect(saved.version).toBe(before.version + 1);
    await expect(publish).not.toHaveAttribute('aria-disabled', 'true');
  });

  test('다른 관리자가 먼저 수정했으면(409) 입력을 그대로 두고, [최신 내용 다시 불러오기]를 눌러야 서버의 값으로 채운다', async ({
    page,
  }) => {
    await openEdit(page, 26);

    await tabTo(page, titleField(page));
    await page.keyboard.press('ArrowRight');
    await page.keyboard.type(' (내 수정)');
    await world(page, { touchPost: 26 });
    await press(page, saveButton(page));

    const reload = page.getByRole('button', { name: '최신 내용 다시 불러오기' });
    await expect(main(page)).toContainText('다른 곳에서 먼저 수정했습니다.');
    await expect(titleField(page)).toHaveValue('가을 체험 행사 초안 (내 수정)');
    expect((await server<Post>(page, `${POSTS}/26`)).title).toBe('가을 체험 행사 초안');

    await press(page, reload, 'Shift+Tab');

    await expect(reload).toHaveCount(0);
    await expect(titleField(page)).toHaveValue('가을 체험 행사 초안');
    // 누른 버튼이 사라졌으므로 초점은 본문 영역으로 온다
    await expect(main(page)).toBeFocused();

    // 다시 불러온 뒤에는 저장된다
    await tabTo(page, titleField(page));
    await page.keyboard.press('ArrowRight');
    await page.keyboard.type(' 2');
    await press(page, saveButton(page));
    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
    expect((await server<Post>(page, `${POSTS}/26`)).title).toBe('가을 체험 행사 초안 2');
  });

  test('나가기 경고: 저장하지 않은 변경이 있으면 [미리 보기]로 갈 때 묻는다', async ({ page }) => {
    await openEdit(page, 26);
    await tabTo(page, titleField(page));
    await page.keyboard.type('고치는 중');

    await press(page, page.getByRole('link', { name: '미리 보기' }));

    const dialog = page.getByRole('alertdialog', { name: '저장하지 않은 변경이 있습니다' });
    await expect(dialog.getByRole('button', { name: '계속 편집' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(dialog).toBeHidden();
    await expect(h1(page, '행사 안내 편집')).toBeVisible();
    await expect(titleField(page)).toHaveValue('고치는 중');
  });

  test('키보드만으로: 휴지통으로 옮기면 목록으로 돌아가 알리고, 코어의 휴지통 화면에서 복구한다(다시 공개되지는 않는다)', async ({
    page,
  }) => {
    const target = '2026년 사업 설명회';
    await openEdit(page, 22);

    await press(page, page.getByRole('button', { name: '휴지통으로' }));
    const dialog = page.getByRole('alertdialog', { name: '휴지통으로 이동' });
    await expect(dialog).toHaveAccessibleDescription(
      new RegExp(`"${target}"를 휴지통으로 이동합니다`),
    );
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    await page.keyboard.press('Tab');
    await page.keyboard.press('Enter');

    await expect(h1(page, '행사 안내')).toBeFocused();
    await expect(notices(page)).toContainText(`"${target}"를 휴지통으로 옮겼습니다.`);
    await expect(postTable(page)).toContainText('모두 23건.');
    await expect(postTable(page).getByRole('row').filter({ hasText: target })).toHaveCount(0);

    await press(page, nav(page).getByRole('link', { name: '휴지통' }), 'Shift+Tab');
    await expect(h1(page, '휴지통')).toBeFocused();
    await press(page, page.getByRole('button', { name: `${target} 관리` }));
    await expect(page.getByRole('menuitem', { name: '복구' })).toBeFocused();
    await page.keyboard.press('Enter');
    // 복구해도 다시 공개되지 않으므로 묻지 않는다
    await expect(notices(page)).toContainText(`"${target}"를 복구했습니다.`);

    await press(page, nav(page).getByRole('link', { name: '행사 안내' }), 'Shift+Tab');
    await expect(h1(page, '행사 안내')).toBeFocused();
    await expect(postTable(page).getByRole('row').filter({ hasText: target })).toContainText(
      '숨김',
    );
  });

  test('키보드만으로: 목록의 행 동작으로 휴지통에 옮기면 목록에서 빠지고 초점을 잃지 않는다', async ({
    page,
  }) => {
    const target = '가을 체험 행사 초안';
    await openLoggedIn(page, '/example-posts');

    await press(page, postTable(page).getByRole('button', { name: `${target} 관리` }));
    await page.keyboard.press('ArrowDown');
    await page.keyboard.press('ArrowDown');
    await expect(page.getByRole('menuitem', { name: '휴지통으로' })).toBeFocused();
    await page.keyboard.press('Enter');
    await page.keyboard.press('Tab');
    await page.keyboard.press('Enter');

    await expect(notices(page)).toContainText(`"${target}"을 휴지통으로 옮겼습니다.`);
    await expect(postTable(page).getByRole('row').filter({ hasText: target })).toHaveCount(0);
    await expect(postTable(page).locator('caption')).toBeFocused();
  });
});

test.describe('미리 보기', () => {
  test('공개 글: 미리 보기임을 글자로 알리고, 본문의 출력본(이미지 설명, 표 제목, 새 창 알림, 동영상 대본)이 그려진다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/preview/example-post/24');
    const banner = page.getByRole('region', { name: '미리 보기' });
    const article = page.getByRole('article');

    await expect(page).toHaveTitle('미리 보기: 봄 행사 안내 - KASL 데모');
    await expect(banner).toContainText('공개');
    await expect(h1(page, '봄 행사 안내')).toBeVisible();
    await expect(article.getByRole('heading', { level: 2, name: '행사 개요' })).toBeVisible();
    await expect(
      article.getByRole('img', { name: '봄 행사 포스터: 잔디밭에 선 세 사람과 해' }),
    ).toBeVisible();
    await expect(article.getByRole('table', { name: /행사 일정/ })).toBeVisible();
    await expect(article.getByRole('link', { name: '행사 안내 페이지 (새 창)' })).toHaveAttribute(
      'target',
      '_blank',
    );
    await expect(article.locator('[data-kasl-transcript]')).toContainText(
      '봄 행사에 오신 것을 환영합니다',
    );
    await expect(article.locator('iframe')).toHaveAttribute('title', '봄 행사 안내 영상');
  });

  test('키보드만으로: 편집 화면의 [미리 보기]로 임시 글을 보고, 돌아가는 링크로 편집 화면에 온다', async ({
    page,
  }) => {
    await openEdit(page, 26);

    await press(page, page.getByRole('link', { name: '미리 보기' }));

    await expect(page).toHaveURL(new RegExp(`${ADMIN}/preview/example-post/26$`));
    await expect(h1(page, '가을 체험 행사 초안')).toBeFocused();
    const banner = page.getByRole('region', { name: '미리 보기' });
    await expect(banner).toContainText('임시');
    await press(page, banner.getByRole('link', { name: '편집 화면으로 돌아가기' }));
    await expect(h1(page, '행사 안내 편집')).toBeFocused();
  });

  test('없는 글의 미리 보기는 오류와 돌아갈 길을 보인다', async ({ page }) => {
    await openLoggedIn(page, '/preview/example-post/999');

    await expect(h1(page, '행사 안내 미리 보기')).toBeVisible();
    await expect(main(page).getByRole('alert')).toBeVisible();
    await expect(page.getByRole('link', { name: '목록으로' })).toBeVisible();
  });
});

test.describe('접근성 (axe)', () => {
  // 검사할 화면마다 주소로 바로 열고 CSS 선택자로만 기다린다(`helpers.ts`의 `openForAxe`)
  const EDITOR = '.kasl-editor-content';
  const SCREENS: [name: string, path: string, ready: string][] = [
    ['목록', '/example-posts', 'table tbody tr'],
    ['만들기', '/example-posts/new', EDITOR],
    ['편집: 본문에 표·이미지·동영상이 있는 공개 글', '/example-posts/24', `${EDITOR} table`],
    ['편집: 설명이 필요한 이미지가 있는 임시 글', '/example-posts/23', `${EDITOR} figure`],
    ['편집: 첨부가 있는 글', '/example-posts/22', '[data-kasl-attachments-field] li'],
    ['미리 보기', '/preview/example-post/24', '[data-kasl-preview-content] table'],
  ];
  for (const theme of ['light', 'dark'] satisfies Theme[]) {
    for (const [name, path, ready] of SCREENS) {
      test(`${name} (${theme})`, async ({ page }) => {
        await openForAxe(page, path, ready, theme);
        await expectNoViolations(page);
      });
    }
  }

  test('저장 결과는 저장 버튼 옆 상태 줄(role=status)이 화면 낭독기에도 알린다', async ({
    page,
  }) => {
    await openEdit(page, 26);
    await tabTo(page, titleField(page));
    await page.keyboard.type('알림 확인');
    await tabTo(page, saveButton(page));
    await page.keyboard.press('Enter');
    // 같은 화면에 머무는 저장은 상태 줄이 알리고, 본문 위 알림 영역에는 쌓지 않는다
    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
    await expect(notices(page).getByText(/저장했습니다/)).toHaveCount(0);
  });
});

test('언어는 선택할 수 있는 새 글에서는 선택 칸에만, 저장한 뒤에는 위쪽 요약에만 보인다', async ({
  page,
}) => {
  await openEdit(page, 'new');
  const summary = page.locator('[data-kasl-edit-summary]');
  await expect(summary).toBeVisible();
  await expect(summary).not.toContainText('한국어');
  await expect(main(page).getByRole('combobox', { name: /^언어/ })).toContainText('한국어');

  await openEdit(page, 22);
  await expect(summary).toContainText('한국어');
  await expect(main(page).getByRole('combobox', { name: /^언어/ })).toHaveCount(0);
});
