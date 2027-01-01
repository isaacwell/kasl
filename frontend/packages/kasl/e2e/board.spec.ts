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
  useTheme,
  world,
} from './auth-helpers.ts';
import { holdEditorBundle } from './editor-helpers.ts';
import { chooseOption, expectChosen, optionsOf } from './select-helpers.ts';

/*
 * 기본 게시판(선택 모듈 `kasl-board`)의 관리자 화면: 게시판 설정(`/board-settings`)과 게시글(`/board-posts`).
 * 가짜 서버의 처음 상태: 게시판 3개(공지사항·자유게시판·자료실), 글 12건.
 */

const main = (page: Page) => page.getByRole('main');
const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });

interface Board {
  id: number;
  slug: string;
  name: string;
  open: boolean;
  descriptions: Record<string, string>;
  categories: { id: number; name: string; names: Record<string, string>; postCount: number }[];
}
const boards = async (page: Page) =>
  (await (await page.request.get('/api/admin/boards')).json()) as Board[];

test.describe('게시판 설정', () => {
  test('화면 구조와 메뉴', async ({ page }) => {
    await openLoggedIn(page, '/board-settings');

    await expect(main(page)).toMatchAriaSnapshot(`
      - heading "게시판 설정" [level=1]
      - paragraph
      - list "게시판 목록":
        - listitem:
          - strong: 공지사항
          - link "공지사항 편집"
    `);
    // 추가·삭제·순서는 없다. 이름·주소와 함께 누구에게 요청하는지 알린다
    await expect(main(page).getByRole('button')).toHaveCount(0);
    await expect(main(page).getByRole('link', { name: /새 게시판/ })).toHaveCount(0);
    await expect(
      main(page).getByText(/변경하려면 사이트 개발자에게 요청해 주세요\.$/),
    ).toBeVisible();
    // 글과 게시판 설정은 메뉴가 따로다(서버가 준 이름). 글은 콘텐츠 묶음이라 지금(설정 묶음)은 접혀 있다
    await expect(
      nav(page).getByRole('link', { name: '게시판', exact: true, includeHidden: true }),
    ).toHaveCount(1);
    await expect(nav(page).getByRole('link', { name: '게시판 설정' })).toHaveAttribute(
      'aria-current',
      'page',
    );
  });

  test('이름과 공개 주소는 읽기만 한다', async ({ page }) => {
    await openLoggedIn(page, '/board-settings/2');
    const identity = main(page).locator('[data-kasl-board-identity]');

    await expect(identity).toContainText('자유게시판');
    await expect(identity).toContainText('/boards/free');
    await expect(identity).toContainText('사이트 개발자에게 요청해 주세요.');
    await expect(identity.getByRole('textbox')).toHaveCount(0);
  });

  test('분류를 더하고 순서를 바꿔 저장한다', async ({ page }) => {
    await openLoggedIn(page, '/board-settings/2');

    await page.getByRole('button', { name: '분류 추가' }).click();
    await expect(page.getByRole('textbox', { name: '분류 이름 (1개 가운데 1번째)' })).toBeFocused();
    await page.keyboard.type('봄');
    await page.getByRole('button', { name: '분류 추가' }).click();
    await expect(page.getByRole('textbox', { name: '분류 이름 (2개 가운데 2번째)' })).toBeFocused();
    await page.keyboard.type('가을');
    await page.getByRole('button', { name: '가을 위로' }).press('Enter');
    await expect(liveRegion(page)).toHaveText('가을: 2개 중 1번째로 이동했습니다.');
    await expect(page.getByRole('button', { name: '가을 위로' })).toBeFocused();
    await page.getByRole('button', { name: '저장' }).click();

    await expect(actionStatus(page, /에 "자유게시판" 게시판을 저장했습니다\.$/)).toBeVisible();
    const saved = (await boards(page)).find((board) => board.slug === 'free');
    expect(saved?.categories.map((category) => category.name)).toEqual(['가을', '봄']);
  });

  test('사이트 설정에서 빠진 게시판: 목록과 편집 화면이 글이 방문자에게 보이지 않는다고 알리고, 새 글에서는 고를 수 없다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/board-settings', { closeBoard: 3 });
    const closed = main(page).getByRole('listitem').filter({ hasText: '사용하지 않음' });

    await expect(closed).toHaveCount(1);
    await expect(closed).toContainText('남아 있는 글이 방문자에게 표시되지 않습니다');
    await closed.getByRole('link').click();
    await expect(h1(page, '게시판 편집')).toBeVisible();
    await expect(main(page).getByText(/남아 있는 글이 방문자에게 표시되지 않습니다/)).toBeVisible();

    await page.goto('/board-posts/12');
    await expect(main(page).getByText('방문자에게 표시되지 않는 글입니다')).toBeVisible();
    await page.goto('/board-posts/new');
    expect(
      await optionsOf(page.getByRole('combobox', { name: '게시판' })).allInnerTexts(),
    ).not.toContainEqual(expect.stringContaining('archive'));
  });

  test('글이 있는 분류를 지우면 글을 이동할 곳을 꼭 고르게 하고, 저장하면 그 글이 옮겨진다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/board-settings/1');
    // 분류마다 글 수(휴지통 제외)와 자리를 보인다
    await expect(main(page).getByText('글 3건 · 1 / 2')).toBeVisible();

    await page.getByRole('button', { name: '안내 삭제' }).click();
    const dialog = dialogTitled(page, 'dialog', '"안내" 분류 삭제');
    await expect(dialog).toContainText('이 분류에 글이 3건 있습니다');
    // 미리 골라 두지 않는다. 고르지 않고 [삭제]를 누르면 오류를 글로 알리고 선택지로 간다
    await expect(dialog.getByRole('radio', { checked: true })).toHaveCount(0);
    await dialog.getByRole('button', { name: '삭제' }).click();
    await expect(
      dialog.getByRole('radiogroup', { name: /글을 이동할 곳/ }),
    ).toHaveAccessibleDescription('글을 이동할 곳을 선택해 주세요.');
    await expect(dialog.getByRole('radio', { name: '행사' })).toBeFocused();
    await page.keyboard.press('Space');
    await dialog.getByRole('button', { name: '삭제' }).click();

    await expect(liveRegion(page)).toHaveText(
      '안내를 목록에서 삭제했습니다. 저장하면 글 3건이 행사로 이동됩니다.',
    );
    await expect(page.getByRole('textbox', { name: '분류 이름 (1개 가운데 1번째)' })).toBeFocused();
    await expect(page.getByRole('textbox', { name: '분류 이름 (1개 가운데 1번째)' })).toHaveValue(
      '행사',
    );
    await expect(main(page).getByText('안내: 글 3건을 행사로 이동함')).toBeVisible();
    await page.getByRole('button', { name: '저장' }).click();

    await expect(actionStatus(page, /에 "공지사항" 게시판을 저장했습니다\.$/)).toBeVisible();
    const post = (await (await page.request.get('/api/admin/board-posts/1')).json()) as {
      categoryId: number | null;
    };
    expect(post.categoryId).toBe(2);
    await expect(main(page).getByText('글 6건 · 1 / 1')).toBeVisible();
  });

  test('글이 없는 분류는 묻지 않고 뺀다', async ({ page }) => {
    await openLoggedIn(page, '/board-settings/3');

    await page.getByRole('button', { name: '분류 추가' }).click();
    // 더한 칸으로 초점이 옮겨진 뒤에 친다(초점은 다시 그린 뒤에 옮겨진다)
    await expect(page.getByRole('textbox', { name: '분류 이름 (2개 가운데 2번째)' })).toBeFocused();
    await page.keyboard.type('양식');
    await page.getByRole('button', { name: '양식 삭제' }).click();
    await expect(page.getByRole('dialog')).toHaveCount(0);
    await expect(liveRegion(page)).toHaveText('양식을 목록에서 삭제했습니다. 저장해야 반영됩니다.');
    await expect(page.getByRole('textbox', { name: '분류 이름 (1개 가운데 1번째)' })).toBeFocused();
  });

  test('언어 탭: 화살표 키로 언어를 고르고, 다른 언어의 설명은 선택이며 기본 언어의 값이 대신 보인다고 알린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/board-settings/3');
    const korean = page.getByRole('tab', { name: '한국어 (기본)' });
    await expect(korean).toHaveAttribute('aria-selected', 'true');

    await korean.focus();
    await page.keyboard.press('ArrowRight');
    const english = page.getByRole('tab', { name: '영어' });
    await expect(english).toBeFocused();
    await expect(english).toHaveAttribute('aria-selected', 'true');
    const panel = page.getByRole('tabpanel', { name: '영어' });
    await expect(panel.getByRole('textbox', { name: '설명' })).toHaveAccessibleDescription(
      /비워 두면 기본 언어의 값이 표시됩니다: 서식과 자료를 내려받을 수 있습니다\./,
    );
    // 분류의 추가·삭제·순서는 기본 언어 탭에서만 한다
    await expect(panel.getByRole('button', { name: '분류 추가' })).toHaveCount(0);
    await panel.getByRole('textbox', { name: '"서식" 분류의 이름' }).fill('Forms');
    await page.getByRole('button', { name: '저장' }).click();

    await expect(actionStatus(page, /에 "자료실" 게시판을 저장했습니다\.$/)).toBeVisible();
    const saved = (await boards(page)).find((board) => board.slug === 'archive');
    expect(saved?.descriptions).toEqual({});
    expect(saved?.categories.map((category) => category.names)).toEqual([{ en: 'Forms' }]);
  });

  test('이 게시판의 댓글 설정을 요약하고 댓글 설정으로 가는 링크를 단다', async ({ page }) => {
    await openLoggedIn(page, '/board-settings/1');
    const line = main(page).locator('[data-kasl-board-comments]');

    await expect(line).toHaveText(
      '이 게시판의 댓글:댓글을 작성할 수 있는 사람: 회원과 비회원 · 회원 댓글: 바로 공개 · 비회원 댓글: 승인 후 공개댓글 설정에서 변경',
    );
    await line.getByRole('link', { name: '댓글 설정에서 변경' }).click();
    await expect(h1(page, '댓글 설정')).toBeVisible();
  });

  test('권한: 조회만 있어도 게시판 목록을 보고, 글 메뉴는 없다', async ({ page }) => {
    await openLoggedIn(page, '/board-settings', {
      superAdmin: false,
      permissions: ['board-settings:VIEW'],
    });

    await expect(main(page).getByRole('listitem')).toHaveCount(3);
    await expect(
      nav(page).getByRole('link', { name: '게시판', exact: true, includeHidden: true }),
    ).toHaveCount(0);
  });
});

test.describe('게시글', () => {
  test('목록: 게시판으로 거르고 [새 글]은 고른 게시판에서 시작한다', async ({ page }) => {
    await openLoggedIn(page, '/board-posts');

    await expect(main(page).getByText('모두 12건.')).toBeVisible();
    const pinned = main(page).getByRole('row').filter({ hasText: '이용 수칙 안내' });
    await expect(pinned).toContainText('고정');
    await expect(pinned).toContainText('공지사항 · 안내');
    await chooseOption(page.getByRole('combobox', { name: '게시판' }), { label: '자유게시판' });
    await expect(main(page).getByText('모두 12건.')).toBeVisible();
    await page.getByRole('button', { name: '적용' }).click();

    await expect(main(page).getByText('모두 3건.')).toBeVisible();
    await expect(page).toHaveURL(/boardId=2/);
    await page.getByRole('link', { name: '새 글' }).click();
    await expect(h1(page, '새 글')).toBeFocused();
    await expectChosen(page.getByRole('combobox', { name: '게시판' }), '2');
    // 분류가 없는 게시판에는 분류 칸이 없다
    await expect(page.getByRole('combobox', { name: '분류' })).toHaveCount(0);
  });

  test('목록: 언어 열에 언어 이름을 글자로 보이고, 언어 필터는 [적용] 뒤에 그 언어의 글만 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/board-posts');

    await expect(main(page).getByRole('columnheader', { name: '언어' })).toBeVisible();
    const english = main(page).getByRole('row').filter({ hasText: 'Opening hours' });
    await expect(english).toContainText('영어');
    await chooseOption(page.getByRole('combobox', { name: '언어' }), { label: '영어' });
    await expect(main(page).getByText('모두 12건.')).toBeVisible();
    await page.getByRole('button', { name: '적용' }).click();

    await expect(main(page).getByText('모두 1건.')).toBeVisible();
    await expect(page).toHaveURL(/locale=en/);
    await expect(english).toBeVisible();
  });

  test('새 글을 쓰고 공개한다: 게시판과 분류, 고정, 본문', async ({ page }) => {
    await openLoggedIn(page, '/board-posts/new');

    await chooseOption(page.getByRole('combobox', { name: '게시판' }), { label: '공지사항' });
    await chooseOption(page.getByRole('combobox', { name: '분류' }), { label: '행사' });
    await page.getByRole('textbox', { name: '제목' }).fill('겨울 행사 안내');
    await page.getByRole('checkbox', { name: '목록 맨 위에 고정' }).check();
    await page.getByRole('textbox', { name: '본문' }).click();
    await page.keyboard.type('겨울 행사를 엽니다.');
    await page.getByRole('button', { name: '저장', exact: true }).click();

    await expect(h1(page, '게시글 편집')).toBeVisible();
    await expect(notices(page)).toContainText('글을 임시 저장 상태로 저장했습니다.');
    // 맨 위 요약 줄: 상태 · 언어 · 마지막 저장
    await expect(page.locator('[data-kasl-edit-summary]')).toContainText('임시');
    await page
      .getByRole('region', { name: '공개 상태' })
      .getByRole('button', { name: '공개', exact: true })
      .click();
    await expect(notices(page)).toContainText('공개했습니다');
    // 공개 목록의 맨 위에 고정 글로 나온다
    const list = (await (
      await page.request.get('/api/public/board-posts?board=notice&page=1')
    ).json()) as { items: { title: string; pinned: boolean; category: { name: string } | null }[] };
    expect(list.items[0]).toMatchObject({
      title: '겨울 행사 안내',
      pinned: true,
      category: { name: '행사' },
    });
  });

  test('[저장하고 공개]: 새 글을 한 번에 만들고 공개한다', async ({ page }) => {
    await openLoggedIn(page, '/board-posts/new');

    await expect(page.getByText('새 글(아직 저장하지 않음)')).toBeVisible();
    await page.getByRole('textbox', { name: '제목' }).fill('바로 공개하는 글');
    await page.getByRole('textbox', { name: '본문' }).click();
    await page.keyboard.type('한 번에 공개합니다.');
    await page.getByRole('button', { name: '저장하고 공개' }).click();

    await expect(h1(page, '게시글 편집')).toBeVisible();
    await expect(notices(page)).toContainText('글을 만들고 공개했습니다.');
    const summary = page.locator('[data-kasl-edit-summary]');
    await expect(summary).toContainText('공개');
    await expect(summary).toContainText('마지막 저장');
    // 공개한 글에는 [저장하고 공개]가 없다
    await expect(page.getByRole('button', { name: '저장하고 공개' })).toHaveCount(0);
  });

  test('편집 화면의 배치: 넓으면 본문 단 오른쪽에 게시 설정 단, 좁으면 본문 아래 한 단', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1600, height: 900 });
    await openLoggedIn(page, '/board-posts/4');
    const mainColumn = page.locator('[data-kasl-edit-main]');
    const aside = page.getByRole('region', { name: '게시 설정' });
    await expect(aside.getByRole('heading', { level: 3, name: '공개 상태' })).toBeVisible();
    // 어느 게시판의 글인지는 제목보다 먼저 정한다
    await expect(aside.getByRole('combobox', { name: '게시판' })).toHaveCount(0);
    const boardBox = await mainColumn.getByRole('combobox', { name: '게시판' }).boundingBox();
    const titleBox = await mainColumn.getByRole('textbox', { name: '제목 (필수)' }).boundingBox();
    expect(boardBox?.y).toBeLessThan(titleBox?.y ?? 0);
    // 댓글 모듈이 게시 설정 단에 글 단위 댓글 상태와 [댓글 닫기]를 놓는다
    await expect(aside.getByRole('region', { name: '댓글' })).toBeVisible();
    await expect(aside.getByRole('button', { name: '댓글 작성 차단' })).toBeVisible();
    const wideMain = await mainColumn.boundingBox();
    const wideAside = await aside.boundingBox();
    expect(wideMain).not.toBeNull();
    expect(wideAside).not.toBeNull();
    if (wideMain === null || wideAside === null) return;
    // 같은 높이에서 시작하고 오른쪽에 놓인다
    expect(wideAside.x).toBeGreaterThanOrEqual(wideMain.x + wideMain.width);
    expect(Math.abs(wideAside.y - wideMain.y)).toBeLessThan(2);

    // 본문 영역이 64rem보다 좁으면 한 단: 게시 설정 단이 본문 단 아래, 저장 줄 위
    await page.setViewportSize({ width: 1024, height: 900 });
    await expect(async () => {
      const narrowMain = await mainColumn.boundingBox();
      const narrowAside = await aside.boundingBox();
      const save = await page.getByRole('button', { name: '저장', exact: true }).boundingBox();
      expect(narrowMain).not.toBeNull();
      expect(narrowAside).not.toBeNull();
      expect(save).not.toBeNull();
      if (narrowMain === null || narrowAside === null || save === null) return;
      expect(narrowAside.y).toBeGreaterThanOrEqual(narrowMain.y + narrowMain.height);
      expect(save.y).toBeGreaterThan(narrowAside.y + narrowAside.height);
      expect(Math.abs(narrowAside.x - narrowMain.x)).toBeLessThan(2);
    }).toPass();
  });

  test('게시판을 바꾸면 분류가 "분류 없음"으로 돌아가고 주소가 바뀐다고 알린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/board-posts/1');
    await expectChosen(page.getByRole('combobox', { name: '분류' }), '1');

    await chooseOption(page.getByRole('combobox', { name: '게시판' }), { label: '자료실' });
    await expectChosen(page.getByRole('combobox', { name: '분류' }), '');
    await expect(
      main(page).getByText(/다른 게시판으로 이동하면 공개 주소가 변경됩니다/),
    ).toBeVisible();
    // 편집기를 아직 불러오는 중이면 저장을 보내지 않는다
    await expect(page.getByRole('textbox', { name: '본문' })).toBeVisible();
    await page.getByRole('button', { name: '저장', exact: true }).click();

    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
    const rules = (await (await page.request.get('/api/admin/redirects?q=archive')).json()) as {
      items: { oldPath: string; newPath: string }[];
    };
    expect(rules.items).toMatchObject([
      { oldPath: '/boards/notice/1', newPath: '/boards/archive/1' },
    ]);
  });

  test('미리 보기는 공개 화면과 같은 제목 구조이고, 휴지통으로 옮기면 코어의 휴지통에 "게시글"로 들어간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/board-posts/12');
    await page.getByRole('link', { name: '미리 보기' }).click();

    await expect(h1(page, '신청서 서식')).toBeFocused();
    await expect(page).toHaveTitle(/^미리 보기: 신청서 서식/);
    await expect(main(page).getByRole('region', { name: '미리 보기' })).toBeVisible();
    await expect(
      main(page).getByRole('region', { name: '첨부 파일' }).getByRole('link'),
    ).toHaveText('참가 신청서.hwpx');
    await page.getByRole('link', { name: '편집 화면으로 돌아가기' }).click();
    await page.getByRole('button', { name: '휴지통으로' }).click();
    await dialogTitled(page, 'alertdialog', '휴지통으로 이동')
      .getByRole('button', { name: '휴지통으로 이동' })
      .click();

    await expect(h1(page, '게시판')).toBeVisible();
    await expect(notices(page)).toContainText('"신청서 서식"을 휴지통으로 이동했습니다.');
    const trash = (await (await page.request.get('/api/admin/trash?type=board-post')).json()) as {
      items: { typeLabel: string; title: string }[];
    };
    expect(trash.items.map((item) => item.title)).toContain('신청서 서식');
    expect(trash.items[0]?.typeLabel).toBe('게시글');
  });

  test('본문 에디터를 붙이는 도중에 레이아웃이 계산되어도 본문 칸이 줄지 않아, 페이지 끝의 [미리 보기]가 움직이지 않는다', async ({
    page,
  }) => {
    // 자리를 에디터로 바꾸는 커밋 안의 DOM 변경(자리 빼기, 틀 넣기, 편집 영역 붙이기)마다 레이아웃을 강제로 계산하고 잰다.
    // 실제로는 그 사이에 마우스 처리 등으로 레이아웃이 한 번 계산될 때 생긴다. 그때 칸이 줄어 있으면 WebKit은 스크롤을 문서
    // 끝에 맞춰 깎고, 칸이 다시 늘 때 기준점만큼 더해 화면이 위로 밀린다. 누르는 사이에 밀리면 클릭이 사라진다
    await page.addInitScript(() => {
      const probe = window as unknown as {
        __kaslMountLog?: { fieldHeight: number; scrollY: number; linkTop: number }[];
      };
      const record = (node: Node) => {
        const log = probe.__kaslMountLog;
        const field = document.querySelector('[data-kasl-body-field]');
        const link = document.querySelector('a[href^="/preview/"]');
        if (log === undefined || field === null || link === null || !field.contains(node)) return;
        log.push({
          fieldHeight: field.getBoundingClientRect().height,
          scrollY: window.scrollY,
          linkTop: link.getBoundingClientRect().top,
        });
      };
      // 원래 메서드를 감싸 DOM을 바꾼 바로 뒤에 잰다(재는 것이 곧 레이아웃 계산이다)
      const wrap = (prototype: object, name: string) => {
        const original = Object.getOwnPropertyDescriptor(prototype, name)?.value as (
          this: Node,
          ...args: unknown[]
        ) => unknown;
        Object.defineProperty(prototype, name, {
          configurable: true,
          writable: true,
          value(this: Node, ...args: unknown[]) {
            const result = original.apply(this, args);
            record(this);
            return result;
          },
        });
      };
      for (const name of ['appendChild', 'insertBefore', 'removeChild']) wrap(Node.prototype, name);
      wrap(Element.prototype, 'append');
    });
    // 에디터 번들(지연 로딩)을 붙잡아 두고 자리가 보이는 동안 페이지 끝으로 내린다
    const release = await holdEditorBundle(page);
    await openLoggedIn(page, '/board-posts/12');
    const preview = page.getByRole('link', { name: '미리 보기' });
    await expect(page.locator('[data-kasl-editor-loading]')).toBeVisible();
    await expect(page.getByRole('region', { name: '공개 상태' })).toBeVisible();
    const before = await page.evaluate(() => {
      window.scrollTo(0, document.documentElement.scrollHeight);
      const field = document.querySelector('[data-kasl-body-field]');
      const link = document.querySelector('a[href^="/preview/"]');
      (window as unknown as { __kaslMountLog: unknown[] }).__kaslMountLog = [];
      return {
        fieldHeight: field?.getBoundingClientRect().height ?? 0,
        scrollY: window.scrollY,
        linkTop: link?.getBoundingClientRect().top ?? 0,
      };
    });
    expect(before.scrollY).toBeGreaterThan(0);

    await release();
    await expect(page.getByRole('textbox', { name: '본문', exact: true })).toBeVisible();

    const log = await page.evaluate(
      () =>
        (
          window as unknown as {
            __kaslMountLog: { fieldHeight: number; scrollY: number; linkTop: number }[];
          }
        ).__kaslMountLog,
    );
    // 자리 빼기, 틀 넣기, 편집 영역 붙이기를 모두 지켜봤다
    expect(log.length).toBeGreaterThanOrEqual(3);
    for (const step of log) {
      expect(step.fieldHeight).toBeGreaterThanOrEqual(before.fieldHeight - 2);
      expect(step.scrollY).toBe(before.scrollY);
      expect(Math.abs(step.linkTop - before.linkTop)).toBeLessThanOrEqual(2);
    }
    await expect(preview).toBeInViewport();
    expect(await page.evaluate(() => window.scrollY)).toBe(before.scrollY);
  });

  // 위 테스트는 레이아웃을 강제로 계산하므로 브라우저가 스스로 하는 배치를 보지 못한다. 여기서는 재지 않고 붙인 뒤의 스크롤만
  // 본다(페이지 끝은 위 테스트가 본다).
  // WebKit은 새로 붙은 컨테이너 쿼리의 컨테이너(도구 모음)를 처음에 안쪽을 비운 채 한 번 배치한다. 잡아 둔 높이를 그 전에 풀면
  // 칸이 줄어 스크롤 기준점이 움직이고 화면이 도구 모음 높이만큼 밀린다. 선택 칸의 목록을 연 채 밀리면 선택지를 누르는 사이에
  // 목록이 옮겨 가 클릭이 사라진다
  for (const where of ['select', 'editor'] as const) {
    test(`본문 에디터가 붙어도 화면이 밀리지 않는다: ${where === 'select' ? '위 선택 칸의 목록을 연 채' : '에디터 안을 볼 때'}`, async ({
      page,
    }) => {
      const release = await holdEditorBundle(page);
      await openLoggedIn(page, '/board-posts/new');
      await expect(page.locator('[data-kasl-editor-loading]')).toBeVisible();
      const board = page.getByRole('combobox', { name: '게시판' });
      const listId = (await board.getAttribute('aria-controls')) ?? '';
      const list = page.locator(`[id="${listId}"]`);
      if (where === 'select') {
        await board.click();
        await expect(list).toBeVisible();
      } else {
        await page.evaluate(() => {
          const field = document.querySelector('[data-kasl-body-field]');
          window.scrollTo(0, window.scrollY + (field?.getBoundingClientRect().top ?? 0) + 200);
        });
      }
      const place = () =>
        page.evaluate(async (listId) => {
          // 스크롤 처리기(떠 있는 목록의 자리)가 따라온 뒤에 잰다
          await new Promise((resolve) =>
            requestAnimationFrame(() => requestAnimationFrame(resolve)),
          );
          return {
            scrollY: window.scrollY,
            listTop: document.getElementById(listId)?.getBoundingClientRect().top ?? null,
          };
        }, listId);
      const before = await place();
      // 게시판 칸은 에디터 위에 있어 페이지를 내리지 않은 채 목록을 연다
      if (where === 'editor') expect(before.scrollY).toBeGreaterThan(0);

      await release();
      await expect(page.getByRole('textbox', { name: '본문', exact: true })).toBeVisible();
      expect(await place()).toEqual(before);
      if (where === 'select') {
        await chooseOption(board, { label: '자유게시판' });
        await expect(board).toHaveText('자유게시판');
      }
    });
  }

  test('게시판 설정의 권한이 없어도 글의 권한만으로 게시판과 분류를 고른다', async ({ page }) => {
    await openLoggedIn(page, '/board-posts/new', {
      superAdmin: false,
      permissions: ['board:VIEW', 'board:CREATE'],
    });

    await expect(h1(page, '새 글')).toBeVisible();
    await expect(
      nav(page).getByRole('link', { name: '게시판 설정', includeHidden: true }),
    ).toHaveCount(0);
    await chooseOption(page.getByRole('combobox', { name: '게시판' }), { label: '공지사항' });
    await expect(optionsOf(page.getByRole('combobox', { name: '분류' }))).toHaveText([
      '분류 없음',
      '안내',
      '행사',
    ]);
    // 목록의 게시판 필터도 같은 목록을 쓴다
    await page.goto('/board-posts');
    await expect(optionsOf(page.getByRole('combobox', { name: '게시판' }))).toHaveCount(4);
  });

  test('게시판이 하나도 없으면 사이트 개발자에게 요청하라고 안내한다', async ({ page }) => {
    await openLoggedIn(page, '/board-posts/new', { boards: 'empty' });
    await expect(main(page).getByText('게시판이 없습니다', { exact: true })).toBeVisible();
    await expect(main(page).getByText(/사이트 개발자에게 요청해 주세요\.$/)).toBeVisible();

    await world(page, {});
    await page.goto('/board-settings');
    await expect(main(page).getByText('게시판이 없습니다', { exact: true })).toBeVisible();
    await expect(main(page).getByRole('link')).toHaveCount(0);
  });
});

test.describe('axe 접근성 검사 (위반 0건): 게시판', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 게시판 설정 목록`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/board-settings');
      await present(page, 'main ol li');

      await expectNoViolations(page);
    });

    for (const more of [false, true]) {
      test(`${theme} 테마${more ? ' · 선명하게' : ''}: 게시판 편집과 입력 오류, 언어 탭, 분류 삭제 대화상자`, async ({
        page,
      }) => {
        await useTheme(page, theme);
        if (more) {
          await page.addInitScript(() => {
            window.localStorage.setItem('kasl-admin-contrast', 'more');
          });
        }
        await openForAxe(page, '/board-settings/1');
        await present(page, 'main fieldset ol li');
        await present(page, 'main [data-kasl-board-comments]');
        await page.locator('main fieldset ol li input').first().fill('');
        await page.locator('main form button[type="submit"]').click();
        await present(page, 'main [aria-invalid="true"]');
        await expectNoViolations(page);

        // 다른 언어 탭(오류가 있는 탭에는 "확인 필요")과 분류 삭제 대화상자
        await page.locator('main [role="tab"]').nth(1).click();
        await present(page, 'main [role="tabpanel"]:not([hidden]) ol li input');
        await expectNoViolations(page);
        await page.locator('main [role="tab"]').first().click();
        await page.locator('main [data-category-remove]').first().click();
        await present(page, '[role="dialog"] [role="radiogroup"]');
        await expectNoViolations(page);
      });
    }

    test(`${theme} 테마: 게시글 목록`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/board-posts');
      await present(page, 'main table tbody tr');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 게시글 편집`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/board-posts/4');
      await present(page, '.kasl-editor-content');
      await present(page, '[data-kasl-publish-panel]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 게시글 미리 보기`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/preview/board-post/12');
      await present(page, '[data-kasl-board-post]');

      await expectNoViolations(page);
    });
  }

  test('넓은 화면(1600px) 게시글 편집: 두 단 배치에서 위반이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 1600, height: 900 });
    await openForAxe(page, '/board-posts/4');
    await present(page, '.kasl-editor-content');
    await present(page, '[data-kasl-edit-aside] [data-kasl-publish-panel]');

    await expectNoViolations(page);
  });

  for (const path of ['/board-settings', '/board-settings/1', '/board-posts', '/board-posts/4']) {
    test(`좁은 화면(320px) ${path}: 페이지 가로 스크롤이 없고 위반이 없다`, async ({ page }) => {
      await page.setViewportSize({ width: 320, height: 800 });
      await openForAxe(page, path);
      await present(page, 'main ol li, main table tbody tr, main form');

      expect(
        await page.evaluate(
          () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
        ),
      ).toBeLessThanOrEqual(0);
      await expectNoViolations(page);
    });
  }
});
