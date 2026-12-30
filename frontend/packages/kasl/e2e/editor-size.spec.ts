import { type Locator, type Page, expect, test } from '@playwright/test';
import { openLoggedIn } from './auth-helpers.ts';
import {
  type TiptapLike,
  blockTypeList,
  editorArea,
  focusTool,
  formatReadout,
  liveRegion,
  openEditor,
  toolbar,
} from './editor-helpers.ts';

/*
 * 본문 편집기의 크기: 놓인 자리의 너비를 모두 쓰고, 글이 길어도 틀이 창보다 높아지지 않아 도구 모음이 늘 보인다.
 */

const frame = (page: Page) => page.locator('.kasl-editor-frame');
const LONG =
  '<h2>처음 제목</h2>' +
  Array.from({ length: 60 }, (_, index) => `<p>${String(index + 1)}번째 문단입니다.</p>`).join('') +
  '<h2>끝 제목</h2><p>마지막 문단입니다.</p>';

/** 편집기에 긴 글을 넣는다. 견본 화면이 아니라 실제 편집 화면에서도 된다 */
async function fillLong(page: Page): Promise<void> {
  await expect(editorArea(page)).toBeVisible();
  await editorArea(page).evaluate((element, html) => {
    (element as unknown as { editor: TiptapLike }).editor.commands.setContent(html);
  }, LONG);
  await expect(editorArea(page)).toContainText('마지막 문단입니다.');
}

/** 편집기의 상태에 있는 커서의 자리. 브라우저가 화면에서 먼저 옮긴 커서는 편집기가 받아들인 뒤에 여기에 나타난다 */
const caret = (page: Page) =>
  editorArea(page).evaluate(
    (element) => (element as unknown as { editor: TiptapLike }).editor.state.selection.from,
  );

async function box(locator: Locator) {
  const found = await locator.boundingBox();
  expect(found).not.toBeNull();
  return found ?? { x: 0, y: 0, width: 0, height: 0 };
}

/** 창 위쪽에 고정한 머리글이 덮는 높이. 고정하지 않은 화면(견본, 낮은 창)에서는 0이다 */
const pinnedTop = (page: Page) =>
  page.evaluate(
    () =>
      document.querySelector('[data-kasl-admin-header="pinned"]')?.getBoundingClientRect().height ??
      0,
  );

/** 요소가 세로로 창 안에(고정한 머리글 아래에) 모두 있는지 */
async function expectInWindow(page: Page, locator: Locator): Promise<void> {
  await expect(async () => {
    const { y, height } = await box(locator);
    expect(y).toBeGreaterThanOrEqual(await pinnedTop(page));
    expect(y + height).toBeLessThanOrEqual(page.viewportSize()?.height ?? 0);
  }).toPass({ timeout: 5000 });
}

test.describe('본문 편집기의 너비', () => {
  test('넓은 창의 두 단 화면: 편집기와 제목이 게시 설정 단 옆까지 넓어지고, 게시 설정 단은 22rem, 나머지 칸은 48rem까지다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1920, height: 1080 });
    await openLoggedIn(page, '/board-posts/4');
    await expect(editorArea(page)).toBeVisible();

    const editor = await box(frame(page));
    const aside = await box(page.getByRole('region', { name: '게시 설정' }));
    const title = await box(page.getByRole('textbox', { name: '제목' }));
    const attachments = await box(page.getByRole('group', { name: '첨부 파일' }));
    expect(aside.width).toBe(352);
    // 두 단 사이의 간격(2rem)만 남기고 모두 쓴다
    expect(Math.abs(aside.x - (editor.x + editor.width) - 32)).toBeLessThanOrEqual(1);
    expect(editor.width).toBeGreaterThan(1100);
    expect(Math.abs(title.width - editor.width)).toBeLessThanOrEqual(1);
    expect(attachments.width).toBeLessThanOrEqual(768);
  });

  test('한 단 화면(번역 만들기): 편집기가 본문 영역을 모두 쓰고 언어 칸은 48rem까지다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1440, height: 900 });
    await openLoggedIn(page, '/translations/board-post/3/new?locale=en');
    await expect(editorArea(page)).toBeVisible();

    const form = await box(
      page
        .getByRole('main')
        .locator('form')
        .filter({ has: frame(page) }),
    );
    const editor = await box(frame(page));
    expect(editor.width).toBeGreaterThan(1000);
    expect(Math.abs(form.width - editor.width)).toBeLessThanOrEqual(1);
    const language = page.getByRole('main').getByRole('combobox', { name: /번역할 언어/ });
    expect((await box(language)).width).toBe(768);
  });

  test('아주 넓으면 도구 모음의 짧은 묶음이 둘씩 한 줄에 놓이고 차례는 그대로다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1920, height: 1080 });
    await openLoggedIn(page, '/board-posts/4');
    await expect(editorArea(page)).toBeVisible();

    const groups = toolbar(page).getByRole('group');
    await expect(groups).toHaveCount(5);
    const boxes = await Promise.all([0, 1, 2, 3, 4].map((index) => box(groups.nth(index))));
    const [format, insert, table, move, edit] = boxes.map(({ y }) => Math.round(y));
    expect(insert).toBe(format);
    expect(table).toBeGreaterThan(format ?? 0);
    expect(move).toBeGreaterThan(table ?? 0);
    expect(edit).toBe(move);
    for (const [index, name] of ['서식', '삽입', '표', '이동', '편집'].entries()) {
      await expect(groups.nth(index)).toHaveAccessibleName(name);
      await expect(groups.nth(index).getByText(name, { exact: true }).first()).toBeVisible();
    }
  });
});

test.describe('본문 편집기의 높이', () => {
  for (const size of [
    { width: 1440, height: 900 },
    { width: 1024, height: 768 },
    { width: 390, height: 844 },
  ]) {
    test(`긴 글: 틀이 창보다 높아지지 않고, 글의 끝에서도 도구를 바로 누른다 (${String(size.width)}px)`, async ({
      page,
    }) => {
      await page.setViewportSize(size);
      await openLoggedIn(page, '/board-posts/4');
      await fillLong(page);
      expect((await box(frame(page))).height).toBeLessThanOrEqual(size.height);

      // 편집 영역 안을 스크롤해 끝의 글을 누르고 쓴다
      await editorArea(page).getByText('마지막 문단입니다.').click();
      await page.keyboard.press('End');
      await page.keyboard.type(' 덧붙임');
      await expectInWindow(page, toolbar(page));
      await expectInWindow(page, editorArea(page).getByText('덧붙임'));

      // 도구를 누르느라 페이지를 스크롤하지 않는다
      const scrolled = await page.evaluate(() => window.scrollY);
      const quote = toolbar(page).getByRole('button', { name: '인용' });
      await quote.click();
      await expect(quote).toHaveAttribute('aria-pressed', 'true');
      expect(await page.evaluate(() => window.scrollY)).toBe(scrolled);
      await expect(editorArea(page).locator('blockquote')).toContainText('덧붙임');
      // 커서를 끝에서 처음으로 옮겨도 처음 줄과 도구 모음이 함께 보인다
      // ProseMirror는 편집 영역이 초점을 받고 0.2초 안에 커서가 글의 처음으로 가면 브라우저가 초점을 주며 옮긴 것으로 보고 되돌린다. 위의
      // 클릭부터 여기까지가 그보다 짧으면 Ctrl+Home도 되돌려지므로 옮겨질 때까지 누른다. 화면은 되돌리기 전에 잠깐 처음을 보이므로
      // 스크롤한 자리가 아니라 편집기가 받아들인 커서를 본다
      await expect(async () => {
        await page.keyboard.press('ControlOrMeta+Home');
        expect(await caret(page)).toBe(1);
      }).toPass({ timeout: 5000 });
      await expectInWindow(page, editorArea(page).getByText('처음 제목'));
      await expectInWindow(page, toolbar(page));
    });
  }

  test('찾기 줄과 현재 서식 상자가 열려도 도구 모음·찾은 곳과 함께 보인다', async ({ page }) => {
    await page.setViewportSize({ width: 1280, height: 720 });
    await openEditor(page);
    await fillLong(page);
    const last = editorArea(page).getByText('마지막 문단입니다.');
    await last.click();
    // 현재 서식 상자가 편집 영역을 줄여도 맨 아래 줄의 커서가 가려지지 않는다
    await page.keyboard.press('Alt+F9');
    await expect(formatReadout(page)).toBeVisible();
    await expectInWindow(page, frame(page));
    await expect(async () => {
      const area = await box(editorArea(page));
      const line = await box(last);
      expect(line.y + line.height).toBeLessThanOrEqual(area.y + area.height);
    }).toPass({ timeout: 5000 });

    await page.keyboard.press('Alt+Shift+F');
    const bar = page.getByRole('search', { name: '본문에서 찾기' });
    await bar.getByRole('textbox', { name: '찾을 글' }).fill('2번째 문단');
    await page.keyboard.press('Enter');
    await page.keyboard.press('Shift+Enter');
    const mark = editorArea(page).locator('.kasl-nav-current');
    await expect(mark).toBeVisible();
    await expect(async () => {
      const area = await box(editorArea(page));
      const found = await box(mark);
      expect(found.y).toBeGreaterThanOrEqual(area.y);
      expect(found.y + found.height).toBeLessThanOrEqual(area.y + area.height);
    }).toPass({ timeout: 5000 });
    await expectInWindow(page, toolbar(page));
    await expectInWindow(page, bar);
  });

  test('검사 목록의 [이동]: 페이지를 내려 도구 모음이 나가 있어도 문제 자리와 도구 모음이 함께 보인다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1440, height: 900 });
    await openEditor(page);
    await editorArea(page).evaluate((element, html) => {
      (element as unknown as { editor: TiptapLike }).editor.commands.setContent(html);
    }, `${LONG}<h4>건너뛴 제목</h4>`);
    const go = page.locator('[data-kasl-issues]').getByRole('button', { name: /이동/ }).first();
    await expect(go).toBeVisible();
    await page.evaluate(() => {
      window.scrollTo(0, document.documentElement.scrollHeight);
    });
    await go.click();
    await expect(editorArea(page)).toBeFocused();
    await expect(liveRegion(page)).not.toBeEmpty();
    await expectInWindow(page, editorArea(page).getByText('건너뛴 제목'));
    await expectInWindow(page, toolbar(page));
  });

  test('낮은 창(200% 확대)에서는 한도가 없어 페이지로 스크롤하고, 짧은 글은 넓은 창에서도 작게 시작한다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 640, height: 360 });
    await openEditor(page);
    await fillLong(page);
    const inner = () =>
      editorArea(page).evaluate((element) => element.scrollHeight - element.clientHeight);
    expect(await inner()).toBeLessThanOrEqual(1);
    expect((await box(editorArea(page))).height).toBeGreaterThan(1000);

    await page.setViewportSize({ width: 1440, height: 900 });
    await expect.poll(inner).toBeGreaterThan(500);
    await editorArea(page).evaluate((element) => {
      (element as unknown as { editor: TiptapLike }).editor.commands.setContent('<p>짧은 글</p>');
    });
    await expect.poll(async () => (await box(editorArea(page))).height).toBeLessThan(200);
  });

  test('320px에서 가로로 넘치지 않고, 인쇄하면 글을 모두 찍는다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 640 });
    await openLoggedIn(page, '/board-posts/4');
    await fillLong(page);
    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      ),
    ).toBeLessThanOrEqual(0);

    await page.setViewportSize({ width: 1024, height: 768 });
    await page.emulateMedia({ media: 'print' });
    expect(
      await editorArea(page).evaluate((element) => element.scrollHeight - element.clientHeight),
    ).toBeLessThanOrEqual(1);
  });
});

test.describe('편집기 아래의 상태 영역', () => {
  const status = (page: Page) => page.locator('[data-kasl-editor-status]');
  const setContent = (page: Page, html: string) =>
    editorArea(page).evaluate((element, content) => {
      (element as unknown as { editor: TiptapLike }).editor.commands.setContent(content);
    }, html);

  for (const width of [1440, 390]) {
    test(`${width}px: 본문 바로 아래에 같은 너비로 이어지고, 목록이 길어도 본문의 높이를 줄이지 않는다`, async ({
      page,
    }) => {
      await page.setViewportSize({ width, height: 900 });
      await openEditor(page);
      await fillLong(page);
      const heading = page.locator('[data-kasl-issues]').getByRole('heading');
      await expect(heading).toHaveText('저장 전 검사: 문제가 없습니다');

      const top = await box(frame(page));
      const below = await box(status(page));
      expect(Math.abs(below.y - (top.y + top.height))).toBeLessThanOrEqual(1);
      expect(Math.abs(below.x - top.x)).toBeLessThanOrEqual(1);
      expect(Math.abs(below.width - top.width)).toBeLessThanOrEqual(1);
      const area = await box(editorArea(page));

      const table = '<table><tbody><tr><td><p>가</p></td><td><p>나</p></td></tr></tbody></table>';
      await setContent(page, `${LONG}<h4>건너뛴 제목</h4>${table.repeat(6)}`);
      await expect(heading).toHaveText(
        /^저장 전 검사: 수정해야 저장되는 항목 \d+건, 확인하면 좋은 항목 \d+건$/,
      );
      expect((await box(status(page))).height).toBeGreaterThan(below.height + 200);
      expect((await box(editorArea(page))).height).toBeCloseTo(area.height, 0);
      expect((await box(toolbar(page))).height).toBeLessThan(top.height);
      await setContent(page, '<h2>제목</h2><h4>건너뛴 제목</h4>');
      await expect(heading).toHaveText('저장 전 검사: 확인하면 좋은 항목 1건');
      await setContent(page, `<p>글</p>${table}`);
      await expect(heading).toHaveText('저장 전 검사: 수정해야 저장되는 항목 2건');
    });
  }
});

test.describe('편집기와 상태 영역을 한 화면에 담기', () => {
  const status = (page: Page) => page.locator('[data-kasl-editor-status]');

  for (const size of [
    { width: 1920, height: 1080 },
    { width: 1440, height: 900 },
    { width: 1024, height: 768 },
  ]) {
    test(`긴 글: 도구 모음부터 접힌 "직접 확인할 내용"까지 창 안에 함께 보인다 (${String(size.width)}px)`, async ({
      page,
    }) => {
      await page.setViewportSize(size);
      await openLoggedIn(page, '/board-posts/4');
      await fillLong(page);
      await expect(async () => {
        const top = await box(frame(page));
        const below = await box(status(page));
        // 틀의 위아래 테두리 2px는 위아래 여백 2rem 안에 든다
        const most = size.height - (await pinnedTop(page)) - 32 + 2;
        expect(below.y + below.height - top.y).toBeLessThanOrEqual(most + 0.5);
        // 남는 자리는 본문이 모두 쓴다
        expect(below.y + below.height - top.y).toBeGreaterThan(most - 4);
      }).toPass({ timeout: 5000 });
    });
  }

  test('붙여넣기 결과가 나타나거나 도움말과 확인 목록을 펼쳐도 본문의 높이는 그대로다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1440, height: 900 });
    await openEditor(page);
    await fillLong(page);
    const area = await box(editorArea(page));
    const below = await box(status(page));

    await editorArea(page).evaluate((element) => {
      const data = new DataTransfer();
      data.setData(
        'text/html',
        '<p style="color:red;font-size:30px">가</p><script>1</script><h1>나</h1>',
      );
      const event = new Event('paste', { bubbles: true, cancelable: true });
      // Firefox는 ClipboardEvent의 생성자에 준 clipboardData를 받지 않는다
      Object.defineProperty(event, 'clipboardData', { value: data });
      element.dispatchEvent(event);
    });
    await expect(page.locator('[data-kasl-paste-report]')).toBeVisible();
    await page.getByRole('button', { name: '저장 전 검사 도움말' }).click();
    await expect(page.getByText('자동 검사로 웹 접근성 문제를 모두')).toBeVisible();
    expect((await box(editorArea(page))).height).toBeCloseTo(area.height, 0);
    await page.locator('[data-kasl-manual-checks] summary').click();
    await expect(page.locator('[data-kasl-manual-check]').first()).toBeVisible();
    expect((await box(status(page))).height).toBeGreaterThan(below.height + 100);
    expect((await box(editorArea(page))).height).toBeCloseTo(area.height, 0);
  });
});

test.describe('도구 모음의 줄 이동', () => {
  /** 초점이 있는 도구와 그 자리 */
  const current = (page: Page) =>
    page.evaluate(() => {
      const element = document.activeElement as HTMLElement;
      const { top, bottom, left, right } = element.getBoundingClientRect();
      return { tool: element.dataset['tool'], top, bottom, left, right };
    });

  for (const width of [1920, 390]) {
    test(`${width}px: 위·아래 화살표로 보이는 윗줄·아랫줄의 가까운 도구로 가고, 끝 줄에서는 머문다`, async ({
      page,
    }) => {
      // 도구 모음이 창에 모두 들어가야 초점을 따라 페이지가 스크롤되지 않는다
      await page.setViewportSize({ width, height: 1000 });
      await openEditor(page);
      await fillLong(page);
      await editorArea(page).focus();
      await focusTool(page, 'bold');
      const scrolled = await page.evaluate(() => window.scrollY);
      const first = await current(page);

      await page.keyboard.press('ArrowUp');
      expect((await current(page)).tool).toBe('bold');
      const visited = [first];
      for (;;) {
        const before = visited[visited.length - 1]!;
        await page.keyboard.press('ArrowDown');
        const next = await current(page);
        if (next.tool === before.tool) break;
        // 한 줄씩 내려가고, 건너뛴 줄이 없다
        expect(next.top).toBeGreaterThanOrEqual(before.bottom);
        const between = await page.locator('[data-kasl-toolbar] [data-tool]').evaluateAll(
          (tools, [from, to]) =>
            tools.filter((tool) => {
              const { top, bottom } = tool.getBoundingClientRect();
              return top >= from && bottom <= to;
            }).length,
          [before.bottom, next.top] as const,
        );
        expect(between).toBe(0);
        visited.push(next);
        expect(visited.length).toBeLessThan(20);
        if (next.tool === 'moveTarget') {
          // 선택 칸에서는 아래 화살표가 목록을 연다. 옆 도구로 나가 이어서 내려간다
          await page.keyboard.press('ArrowRight');
          visited.push(await current(page));
        }
      }
      expect(visited.length).toBeGreaterThanOrEqual(3);
      const lowest = await page
        .locator('[data-kasl-toolbar] [data-tool]')
        .evaluateAll((tools) => Math.max(...tools.map((tool) => tool.getBoundingClientRect().top)));
      expect((await current(page)).top).toBeCloseTo(lowest, 0);

      for (let count = 0; count < 20 && (await current(page)).top > first.top + 2; count++) {
        if ((await current(page)).tool === 'moveTarget') await page.keyboard.press('ArrowRight');
        await page.keyboard.press('ArrowUp');
      }
      expect((await current(page)).top).toBeCloseTo(first.top, 0);
      expect(await page.evaluate(() => window.scrollY)).toBe(scrolled);
      await expect(page.locator('[data-kasl-toolbar] [tabindex="0"]')).toHaveCount(1);
    });
  }

  test('Alt+F10으로 처음 닿는 "문단 모양" 칸에서도 위·아래가 줄을 옮기고, 목록은 Enter·Space·Alt+아래 화살표로 연다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1280, height: 900 });
    await openEditor(page);
    await editorArea(page).focus();
    await page.keyboard.press('Alt+F10');
    const first = await current(page);
    expect(first.tool).toBe('blockType');
    await page.keyboard.press('ArrowDown');
    await expect(blockTypeList(page)).toBeHidden();
    expect((await current(page)).top).toBeGreaterThanOrEqual(first.bottom);
    await page.keyboard.press('ArrowUp');
    expect((await current(page)).tool).toBe('blockType');
    // 첫 줄의 위로는 가지 않는다
    await page.keyboard.press('ArrowUp');
    expect((await current(page)).tool).toBe('blockType');
    await expect(blockTypeList(page)).toBeHidden();

    for (const key of ['Enter', 'Space', 'Alt+ArrowDown']) {
      await page.keyboard.press(key);
      await expect(blockTypeList(page)).toBeVisible();
      // 열린 동안에는 위·아래가 항목을 옮긴다
      await page.keyboard.press('ArrowDown');
      expect((await current(page)).tool).toBe('blockType');
      await page.keyboard.press('Escape');
      await expect(blockTypeList(page)).toBeHidden();
    }
  });
});
