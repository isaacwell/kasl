import { type Locator, type Page, expect, test } from '@playwright/test';
import { type ColorTools, type Mark, installColorTools, lineContrast } from '../color-tools.ts';
import { TOKEN_SETS, type TokenSet, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * 활성 표시와 포인터를 실제 브라우저에서 본다.
 * - 떠 있는 목록·메뉴는 포인터를 올린 항목이 활성 항목이 된다. 늘 떠 있는 부품(그리드, 트리 그리드, 트리 보기, 따로 놓인
 *   목록 상자)은 마우스 표시만 옮긴다.
 * - 마우스 표시는 활성 표시와 같은 모양이고 표시는 늘 하나다: 활성 표시는 마우스가 다른 항목 위에 있을 때만 숨고, 키보드로
 *   옮기면 마우스 표시가 꺼진다. 누른 항목은 마우스를 치워도 활성 표시가 보인다.
 * - 반투명 겹침 바탕은 회색 상자 위에서도 상자와 다르고 글자와 4.5:1 이상이다.
 * - 네 테마(밝게, 어둡게, 선명하게, Windows 대비)에서 그려진 색의 대비로 잰다. 막대·선은 맞닿은 바탕과 3:1 이상이다
 *   (WCAG 1.4.11·2.4.7). Windows 대비 테마에서는 시스템 색을 쓰는지 본다.
 *
 * 동작의 세부(터치, 편집 중, 하위 메뉴)는 Vitest(`test/components/*.test.tsx`)가 본다.
 */

type Theme = 'light' | 'dark' | 'more' | 'forced';
const THEMES: readonly Theme[] = ['light', 'dark', 'more', 'forced'];

async function open(page: Page, tokens: TokenSet, theme: Theme): Promise<void> {
  if (theme === 'more') await page.emulateMedia({ contrast: 'more' });
  if (theme === 'forced') await page.emulateMedia({ forcedColors: 'active' });
  await openCatalogue(page, tokens, theme === 'dark' ? 'dark' : 'light');
}

/** 항목의 반투명 겹침 바탕. `container`는 대비를 비교할 바탕(목록의 판이나 회색 상자) */
async function overlayOf(
  item: Locator,
  container: Locator,
): Promise<{ layered: boolean; againstContainer: number; text: number }> {
  const handle = await container.elementHandle();
  return item.evaluate(
    (element, box) =>
      (window as unknown as { kaslColorTools: ColorTools }).kaslColorTools.overlay(element, box),
    handle,
  );
}

/**
 * 마우스 표시가 보인다: 반투명 겹침 바탕이 판과 다르고 글자와 4.5:1 이상. Windows 대비 테마는 바탕이 지워지므로
 * 안쪽 2px 선(CanvasText)
 */
async function expectHoverMark(item: Locator, container: Locator, theme: Theme): Promise<void> {
  await expect(item).toHaveAttribute('data-hover');
  if (theme === 'forced') {
    const style = await styleOf(item);
    expect(style.outlineStyle).toBe('solid');
    expect(style.outlineWidth).toBe('2px');
    expect(await forcedLineColors(item)).toContain(style.outlineColor);
    return;
  }
  const drawn = await overlayOf(item, container);
  expect(drawn.layered, '겹침 바탕').toBe(true);
  expect(drawn.againstContainer, '판과 다른 바탕').toBeGreaterThan(1.05);
  expect(drawn.text, '글자와 바탕의 대비').toBeGreaterThanOrEqual(4.5);
}

/** 마우스 표시와 활성 표시가 같은 모양이다: 막대의 굵기·색, 겹친 바탕 */
function expectSameShape(hovered: Mark, active: Mark, theme: Theme): void {
  expect(hovered.barWidth).toBe(active.barWidth);
  expect(hovered.barColor).toBe(active.barColor);
  if (theme !== 'forced') expect(hovered.barContrast).toBeGreaterThanOrEqual(3);
}

/** 마우스 표시가 그려지지 않았다 (겹침 바탕도, 대비 테마의 선도 없다) */
async function expectNoHoverMark(item: Locator): Promise<void> {
  const style = await styleOf(item);
  expect(style.outlineStyle).toBe('none');
  expect(await item.evaluate((element) => getComputedStyle(element).backgroundImage)).toBe('none');
}

/** 묶음(aria-activedescendant)이 가리키는 활성 항목의 글 */
async function activeNameOf(container: Locator): Promise<string | null> {
  return container.evaluate((element) => {
    const id = element.getAttribute('aria-activedescendant');
    if (id === null) return null;
    const target = document.getElementById(id);
    // 트리 노드는 자식 묶음을 품으므로 노드 줄(첫 자식)의 글을 읽는다
    const row = target?.getAttribute('role') === 'treeitem' ? target.firstElementChild : target;
    return row?.textContent.trim() ?? null;
  });
}

async function marksIn(container: Locator): Promise<Mark[]> {
  return container.evaluate((element) =>
    (window as unknown as { kaslColorTools: ColorTools }).kaslColorTools.marks(element),
  );
}

/**
 * 대비 테마에서 선·막대가 쓰는 시스템 색. 대비 테마의 색은 사용자가 고른 팔레트가 정하므로 대비 수치 대신
 * 시스템 색을 쓰는지를 본다. 브라우저가 흉내 내는 팔레트는 브라우저마다 달라 수치가 뜻이 없다
 * (Firefox의 Highlight #3399ff는 흰 Canvas와 2.94:1, Chromium은 짙은 남색).
 */
async function forcedLineColors(locator: Locator): Promise<string[]> {
  return locator.evaluate(() =>
    (window as unknown as { kaslColorTools: ColorTools }).kaslColorTools.systemColors([
      'Highlight',
      'CanvasText',
    ]),
  );
}

/** 선·막대가 보인다: 대비 테마에서는 시스템 색, 그 밖에는 맞닿은 바탕과 3:1 이상 */
async function expectVisibleLine(
  locator: Locator,
  theme: Theme,
  color: string,
  contrast: () => Promise<number>,
  label: string,
): Promise<void> {
  if (theme === 'forced') {
    expect(await forcedLineColors(locator), `${label}: 시스템 색`).toContain(color);
    return;
  }
  expect(await contrast(), `${label}: 바탕과의 대비`).toBeGreaterThanOrEqual(3);
}

/** 표시는 하나이고, 그 항목 이름과 막대 굵기·색이 맞다 */
async function expectSingleMark(container: Locator, name: string, theme: Theme): Promise<void> {
  await expect
    .poll(async () => (await marksIn(container)).map((mark) => mark.name))
    .toEqual([name]);
  const [mark] = await marksIn(container);
  if (mark === undefined) throw new Error(name);
  expect(mark.barWidth).toBe(3);
  await expectVisibleLine(
    container,
    theme,
    mark.barColor,
    () => Promise.resolve(mark.barContrast),
    `${name} 막대`,
  );
}

for (const tokens of TOKEN_SETS) {
  test.describe(`활성 표시 (${tokens} 토큰)`, () => {
    for (const theme of THEMES) {
      test(`${theme}: 목록 상자는 마우스를 올린 선택지에 활성과 같은 표시를 그리고, 활성은 누름과 키보드로만 옮긴다`, async ({
        page,
      }) => {
        await open(page, tokens, theme);
        await installColorTools(page);
        const listbox = pattern(page, 'listbox').getByRole('listbox', { name: '게시판 분류' });
        const option = (name: string) => listbox.getByRole('option', { name });

        // 마우스 표시: 막대 + 겹친 바탕(활성과 같은 모양). 고른 선택지(고른 바탕) 위에서도 보인다
        await option('교육').hover();
        await expect(listbox).toHaveAttribute('data-pointer');
        await expectHoverMark(option('교육'), listbox, theme);
        await expectSingleMark(listbox, '교육', theme);
        await option('행사').hover();
        await expectHoverMark(option('행사'), listbox, theme);
        await expectSingleMark(listbox, '행사', theme);
        const [hoverMark] = await marksIn(listbox);
        // 쓸 수 없는 선택지에는 마우스 표시를 그리지 않는다
        await option('지난 자료 (닫힘)').hover();
        await expectNoHoverMark(option('지난 자료 (닫힘)'));
        expect(await marksIn(listbox)).toEqual([]);

        // 누른 선택지가 활성이 되고 그 표시가 보인다. 마우스를 치워도 남는다
        await option('교육').click();
        await expect(listbox).toBeFocused();
        await expect.poll(() => activeNameOf(listbox)).toBe('교육');
        await expect(listbox).not.toHaveAttribute('data-pointer');
        await expectSingleMark(listbox, '교육', theme);
        await page.mouse.move(0, 0);
        await expectSingleMark(listbox, '교육', theme);
        const [activeMark] = await marksIn(listbox);
        if (hoverMark === undefined || activeMark === undefined) throw new Error('mark');
        expectSameShape(hoverMark, activeMark, theme);

        // 다른 선택지 위에서만 활성 표시가 숨는다(표시는 마우스 쪽 하나)
        await option('봉사').hover();
        expect(await activeNameOf(listbox)).toBe('교육');
        await expectSingleMark(listbox, '봉사', theme);
        await expectHoverMark(option('봉사'), listbox, theme);
        await option('교육').hover();
        await expectSingleMark(listbox, '교육', theme);

        // 키를 누르면 마우스 표시가 꺼지고 활성 자리에서 이어 간다
        await option('봉사').hover();
        await page.keyboard.press('ArrowUp');
        await expect(listbox).not.toHaveAttribute('data-pointer');
        await expectSingleMark(listbox, '행사', theme);
        await expectNoHoverMark(option('봉사'));

        // 마우스를 다시 움직이면 그 자리에 그리고, 떠나면 활성 표시가 다시 보인다
        await option('소식지').hover();
        await expectSingleMark(listbox, '소식지', theme);
        await page.mouse.move(0, 0);
        await expect(listbox).toHaveAttribute('data-pointer');
        await expectNoHoverMark(option('소식지'));
        await expectSingleMark(listbox, '행사', theme);
      });

      test(`${theme}: 선택 칸의 목록은 고른 선택지가 활성으로 열리고, 포인터를 올린 선택지로 막대가 옮겨 간다`, async ({
        page,
      }) => {
        await open(page, tokens, theme);
        await installColorTools(page);
        const section = pattern(page, 'select');
        await section.getByRole('combobox', { name: '게시판' }).click();
        const listbox = section.getByRole('listbox', { name: '게시판' });
        const option = (name: string) => listbox.getByRole('option', { name, exact: true });

        // 고른 선택지(고른 바탕) 위의 막대
        await expectSingleMark(listbox, '행사', theme);
        await option('소식지').hover();
        await expectSingleMark(listbox, '소식지', theme);
        // 쓸 수 없는 선택지에도 막대는 보인다
        await option('지난 자료 (닫힘)').hover();
        await expectSingleMark(listbox, '지난 자료 (닫힘)', theme);
        // 키보드로 옮기면 표시가 따라간다(표시는 하나)
        await page.keyboard.press('ArrowUp');
        await expectSingleMark(listbox, '교육', theme);
      });

      test(`${theme}: 트리 보기는 마우스를 올린 노드에 활성과 같은 표시를 그리고 활성은 누름과 키보드로만 옮긴다, 자식 없는 노드에는 점이 있다`, async ({
        page,
      }) => {
        await open(page, tokens, theme);
        await installColorTools(page);
        const tree = pattern(page, 'tree-view').getByRole('tree', { name: '자료실 분류' });
        const row = (name: string) =>
          tree.getByRole('treeitem', { name, exact: true }).locator('> div').first();

        // 마우스 표시: 막대 + 겹친 바탕(활성과 같은 모양). 고른 노드(고른 바탕) 위에서도 보인다
        await row('회의록').hover();
        await expect(tree).toHaveAttribute('data-pointer');
        await expectHoverMark(row('회의록'), tree, theme);
        await expectSingleMark(tree, '회의록', theme);
        await row('2026년').hover();
        await expectHoverMark(row('2026년'), tree, theme);
        await expectSingleMark(tree, '2026년', theme);
        await expectNoHoverMark(row('회의록'));
        const [hoverMark] = await marksIn(tree);
        await row('보관함 (준비 중)').hover();
        await expectNoHoverMark(row('보관함 (준비 중)'));

        // 누른 노드가 활성이 되고 골라지며 그 표시가 보인다. 마우스를 치워도 남는다
        await row('회의록').click();
        await expect(tree).toBeFocused();
        await expect.poll(() => activeNameOf(tree)).toBe('회의록');
        await expect(tree.getByRole('treeitem', { name: '회의록', exact: true })).toHaveAttribute(
          'aria-selected',
          'true',
        );
        await expect(tree).not.toHaveAttribute('data-pointer');
        await expectSingleMark(tree, '회의록', theme);
        await page.mouse.move(0, 0);
        await expectSingleMark(tree, '회의록', theme);
        const [activeMark] = await marksIn(tree);
        if (hoverMark === undefined || activeMark === undefined) throw new Error('mark');
        expectSameShape(hoverMark, activeMark, theme);

        // 다른 노드 위에서만 활성 표시가 숨는다
        await row('2025년').hover();
        expect(await activeNameOf(tree)).toBe('회의록');
        await expectSingleMark(tree, '2025년', theme);

        // 키를 누르면 마우스 표시가 꺼지고 활성 자리에서 이어 간다
        await page.keyboard.press('ArrowUp');
        await expect(tree).not.toHaveAttribute('data-pointer');
        await expectSingleMark(tree, '서식', theme);
        await expectNoHoverMark(row('2025년'));

        // 초점이 밖에 있어도 마우스는 표시만 옮긴다. 마우스가 떠나도 마우스 모드는 남고, Tab으로 밖에서 들어오면 끈다
        await page.keyboard.press('Tab');
        await expect(tree).not.toBeFocused();
        await row('공지').hover();
        await expectHoverMark(row('공지'), tree, theme);
        await expectSingleMark(tree, '공지', theme);
        await page.mouse.move(0, 0);
        await expect(tree).toHaveAttribute('data-pointer');
        await expectNoHoverMark(row('공지'));
        expect(await marksIn(tree)).toEqual([]);
        await page.keyboard.press('Shift+Tab');
        await expect(tree).toBeFocused();
        await expect(tree).not.toHaveAttribute('data-pointer');
        await expectSingleMark(tree, '서식', theme);

        const dot = row('회의록').locator('span[aria-hidden="true"] > span');
        const box = await dot.boundingBox();
        expect(box?.width).toBeCloseTo(5, 0);
        expect(box?.height).toBeCloseTo(5, 0);
        expect(
          await dot.evaluate((element) =>
            (window as unknown as { kaslColorTools: ColorTools }).kaslColorTools.painted(element),
          ),
        ).toBe(true);
      });

      test(`${theme}: 메뉴는 포인터를 올린 항목이 초점을 받고 막대가 보인다. 키보드로 옮기면 표시가 따라간다`, async ({
        page,
      }) => {
        await open(page, tokens, theme);
        await installColorTools(page);
        const section = pattern(page, 'menu-button');
        await section.getByRole('button', { name: '글 동작' }).click();
        const menu = section.getByRole('menu', { name: '글 동작' });
        const item = (name: string) => menu.getByRole('menuitem', { name, exact: true });

        await item('인쇄용 보기').hover();
        await expect(item('인쇄용 보기')).toBeFocused();
        await expectSingleMark(menu, '인쇄용 보기', theme);
        await page.keyboard.press('ArrowUp');
        await expect(item('주소 복사')).toBeFocused();
        await expectSingleMark(menu, '주소 복사', theme);
      });
    }

    for (const theme of ['light', 'dark', 'more'] as const) {
      test(`${theme}: 회색 상자(surface-raised) 위에서도 활성 바탕과 마우스 표시가 상자와 다르게 보인다`, async ({
        page,
      }) => {
        await open(page, tokens, theme);
        await installColorTools(page);
        const section = pattern(page, 'listbox');
        const single = section.getByRole('listbox', { name: '게시판 분류' });
        const multiple = section.getByRole('listbox', { name: '받을 알림' });
        const tree = pattern(page, 'tree-view').getByRole('tree', { name: '자료실 분류' });
        const row = (name: string) =>
          tree.getByRole('treeitem', { name, exact: true }).locator('> div').first();
        // 목록의 판을 회색 상자로 칠한다(회색 상자 안에 판 없이 놓인 목록과 같다)
        for (const box of [single, multiple, tree]) {
          await box.evaluate((element) => {
            (element as HTMLElement).style.backgroundColor = 'var(--color-surface-raised)';
          });
        }

        // 키보드 활성 바탕 (고르지 않은 항목)
        await multiple.focus();
        await page.keyboard.press('ArrowDown');
        await expectSingleMark(multiple, '행사', theme);
        const option = await overlayOf(multiple.getByRole('option', { name: '행사' }), multiple);
        expect(option.layered).toBe(true);
        expect(option.againstContainer).toBeGreaterThan(1.05);
        expect(option.text).toBeGreaterThanOrEqual(4.5);

        // 처음 들어오면 고른 노드(2026년)가 활성이다
        await tree.focus();
        await page.keyboard.press('ArrowDown');
        await expectSingleMark(tree, '2025년', theme);
        const node = await overlayOf(row('2025년'), tree);
        expect(node.layered).toBe(true);
        expect(node.againstContainer).toBeGreaterThan(1.05);
        expect(node.text).toBeGreaterThanOrEqual(4.5);

        // 마우스 표시
        await single.getByRole('option', { name: '교육' }).hover();
        await expectHoverMark(single.getByRole('option', { name: '교육' }), single, theme);
        await row('회의록').hover();
        await expectHoverMark(row('회의록'), tree, theme);
      });
    }

    test('메뉴 막대의 최상위 항목에는 막대가 없다', async ({ page }) => {
      await openCatalogue(page, tokens);
      await installColorTools(page);
      const bar = pattern(page, 'menubar').getByRole('menubar');
      const first = bar.getByRole('menuitem').first();

      await first.hover();
      await first.focus();
      expect(
        await first.evaluate((element) =>
          (window as unknown as { kaslColorTools: ColorTools }).kaslColorTools.drawsBar(element),
        ),
      ).toBe(false);
    });
  });
}

/** 요소의 그려진 값 몇 가지 */
interface Drawn {
  outlineStyle: string;
  outlineWidth: string;
  outlineOffset: string;
  outlineColor: string;
  boxShadow: string;
  borderBottomColor: string;
  textAlign: string;
  top: string;
}

async function styleOf(locator: Locator, pseudo: string | null = null): Promise<Drawn> {
  return locator.evaluate((element, which) => {
    const style = getComputedStyle(element, which);
    return {
      outlineStyle: style.outlineStyle,
      outlineWidth: style.outlineWidth,
      outlineOffset: style.outlineOffset,
      outlineColor: style.outlineColor,
      boxShadow: style.boxShadow,
      borderBottomColor: style.borderBottomColor,
      textAlign: style.textAlign,
      top: style.top,
    };
  }, pseudo);
}

/** 이 묶음 안에서 초점 선(outline)이 그려진 칸의 글 */
async function outlinedCells(container: Locator): Promise<string[]> {
  return container.evaluate((element) =>
    [...element.querySelectorAll('[role="gridcell"], [role="rowheader"]')]
      .filter((cell) => getComputedStyle(cell).outlineStyle !== 'none')
      .map((cell) => cell.textContent.trim()),
  );
}

for (const tokens of TOKEN_SETS) {
  test.describe(`표·그리드·트리 그리드 (${tokens} 토큰)`, () => {
    for (const theme of THEMES) {
      test(`${theme}: 표의 행 hover는 바탕과 위아래 2px 선이고 행 높이는 그대로다`, async ({
        page,
      }) => {
        await open(page, tokens, theme);
        await installColorTools(page);
        const table = pattern(page, 'table').getByRole('table');
        const row = (name: RegExp) => table.getByRole('row', { name });
        const second = row(/^2월 14일/);
        const first = row(/^1월 10일/);
        const before = await second.boundingBox();

        await second.hover();
        expect((await second.boundingBox())?.height).toBeCloseTo(before?.height ?? 0, 2);
        const cell = second.getByRole('cell').first();
        if (theme === 'forced') {
          const style = await styleOf(second);
          expect(style.outlineStyle).toBe('solid');
          expect(style.outlineWidth).toBe('2px');
          return;
        }
        const own = await styleOf(cell);
        const above = await styleOf(first.getByRole('cell').first());
        // 위 선(앞 행의 아래 선)과 아래 선(이 행의 아래 선)이 같은 대표 색이고, 안쪽 1px씩 더해 2px다
        expect(above.borderBottomColor).toBe(own.borderBottomColor);
        expect(own.boxShadow.match(/inset/g)).toHaveLength(2);
        expect(await lineContrast(cell, own.borderBottomColor)).toBeGreaterThanOrEqual(3);
        expect(
          await cell.evaluate((element) =>
            (window as unknown as { kaslColorTools: ColorTools }).kaslColorTools.painted(
              element.parentElement as Element,
            ),
          ),
        ).toBe(true);

        // 첫 행이면 위 선은 머리 행의 아래 선이다
        await first.hover();
        const head = await styleOf(table.getByRole('columnheader').first());
        expect(head.borderBottomColor).toBe(own.borderBottomColor);
      });

      test(`${theme}: 그리드는 포인터를 올린 칸에 초점과 같은 칸 안쪽 선을 그리고, 누른 칸은 마우스를 치워도 표시가 남는다`, async ({
        page,
      }) => {
        await open(page, tokens, theme);
        await installColorTools(page);
        const grid = pattern(page, 'grid').getByRole('grid', { name: '좌석 고르기' });
        const cell = (name: string) => grid.getByRole('gridcell', { name, exact: true });
        const lineWidth = theme === 'more' ? '3px' : '2px';

        await cell('A3').hover();
        await expect(grid).toHaveAttribute('data-pointer');
        expect(await outlinedCells(grid)).toEqual(['A3']);
        const mark = await styleOf(cell('A3'));
        expect(mark.outlineWidth).toBe(lineWidth);
        expect(mark.outlineOffset).toBe('-2px');
        await expectVisibleLine(
          cell('A3'),
          theme,
          mark.outlineColor,
          () => lineContrast(cell('A3'), mark.outlineColor),
          'A3 칸 선',
        );

        // 누른 칸이 Tab 자리가 되고 초점 표시가 보인다. 마우스를 치워도 남는다
        await cell('B1').click();
        await expect(cell('B1')).toBeFocused();
        await expect(grid).not.toHaveAttribute('data-pointer');
        expect(await outlinedCells(grid)).toEqual(['B1']);
        await page.mouse.move(0, 0);
        expect(await outlinedCells(grid)).toEqual(['B1']);
        // 초점 표시와 마우스 표시는 같은 모양이다
        const focusMark = await styleOf(cell('B1'));
        expect(focusMark.outlineStyle).toBe(mark.outlineStyle);
        expect(focusMark.outlineWidth).toBe(mark.outlineWidth);
        expect(focusMark.outlineOffset).toBe(mark.outlineOffset);
        expect(focusMark.outlineColor).toBe(mark.outlineColor);

        // 포인터는 초점을 옮기지 않는다. 다른 칸 위에서만 초점 표시가 숨는다(표시는 하나)
        await cell('C4').hover();
        await expect(cell('B1')).toBeFocused();
        expect(await outlinedCells(grid)).toEqual(['C4']);
        await cell('B1').hover();
        expect(await outlinedCells(grid)).toEqual(['B1']);
        // 키를 누르면 마우스 칸 표시가 꺼지고 초점 칸에서 이어 간다
        await cell('C4').hover();
        await page.keyboard.press('ArrowDown');
        await expect(cell('C1')).toBeFocused();
        await expect(grid).not.toHaveAttribute('data-pointer');
        expect(await outlinedCells(grid)).toEqual(['C1']);
        // 마우스를 다시 움직이면 그 칸만 그리고, 떠나면 초점 표시가 다시 보인다
        await cell('A3').hover();
        await expect(cell('C1')).toBeFocused();
        expect(await outlinedCells(grid)).toEqual(['A3']);
        await page.mouse.move(0, 0);
        expect(await outlinedCells(grid)).toEqual(['C1']);
        await page.keyboard.press('ArrowUp');
        await expect(cell('B1')).toBeFocused();
        expect(await outlinedCells(grid)).toEqual(['B1']);

        // 행 제목 칸의 초점 선도 칸 안쪽이다(가로 스크롤 상자에 잘리지 않는다)
        await page.keyboard.press('Home');
        await expect(grid.getByRole('rowheader', { name: 'B줄' })).toBeFocused();
        expect((await styleOf(grid.getByRole('rowheader', { name: 'B줄' }))).outlineOffset).toBe(
          '-2px',
        );

        // 초점이 밖에 있으면 포인터는 표시만 옮기고 Tab 자리는 그대로다. Tab으로 돌아오면 표시는 초점 하나
        await page.keyboard.press('Tab');
        await cell('A3').hover();
        await expect(grid).toHaveAttribute('data-pointer');
        expect(await outlinedCells(grid)).toEqual(['A3']);
        await page.keyboard.press('Shift+Tab');
        await expect(grid.getByRole('rowheader', { name: 'B줄' })).toBeFocused();
        await expect(grid).not.toHaveAttribute('data-pointer');
        expect(await outlinedCells(grid)).toEqual(['B줄']);

        if (theme !== 'forced') {
          // 고른 칸은 칸 테두리에서 3px 안쪽의 채움이다
          expect((await styleOf(cell('A2'), '::before')).top).toBe('3px');
        }
      });

      test(`${theme}: 트리 그리드는 칸을 누르면 그 칸에 표시가 남고, 포인터는 표시만 옮기며, 행 초점은 위아래 선이다`, async ({
        page,
      }) => {
        await open(page, tokens, theme);
        await installColorTools(page);
        const treegrid = pattern(page, 'treegrid').getByRole('treegrid', { name: '묻고 답하기' });
        const cell = (name: string) => treegrid.getByRole('gridcell', { name, exact: true });

        // 누른 칸은 마우스를 치워도 초점 표시가 남는다
        await cell('이서연').click();
        await expect(cell('이서연')).toBeFocused();
        expect(await outlinedCells(treegrid)).toEqual(['이서연']);
        await page.mouse.move(0, 0);
        expect(await outlinedCells(treegrid)).toEqual(['이서연']);
        const focusMark = await styleOf(cell('이서연'));

        await cell('11월 27일').hover();
        // 포인터는 초점을 옮기지 않는다. 표시는 마우스 칸 하나이고 초점 칸과 같은 모양이다
        await expect(cell('이서연')).toBeFocused();
        expect(await outlinedCells(treegrid)).toEqual(['11월 27일']);
        const mark = await styleOf(cell('11월 27일'));
        expect(mark.outlineOffset).toBe('-2px');
        expect(mark.outlineWidth).toBe(focusMark.outlineWidth);
        expect(mark.outlineColor).toBe(focusMark.outlineColor);
        await expectVisibleLine(
          cell('11월 27일'),
          theme,
          mark.outlineColor,
          () => lineContrast(cell('11월 27일'), mark.outlineColor),
          '11월 27일 칸 선',
        );

        // 키보드는 초점 칸에서 이어 간다. 행에 초점: 칸 표시는 없고 행 표시 하나
        await page.keyboard.press('Home');
        await page.keyboard.press('ArrowLeft');
        const row = treegrid
          .getByRole('row')
          .filter({ has: page.getByRole('gridcell', { name: '이서연', exact: true }) });
        await expect(row).toBeFocused();
        await expect(treegrid).not.toHaveAttribute('data-pointer');
        expect(await outlinedCells(treegrid)).toEqual([]);
        const rowMarked = async () => {
          const style = await styleOf(row);
          return theme === 'forced'
            ? style.outlineStyle === 'solid' && style.outlineWidth === '2px'
            : (style.boxShadow.match(/inset/g)?.length ?? 0) === 2;
        };
        expect(await rowMarked()).toBe(true);
        if (theme !== 'forced') expect((await styleOf(row)).outlineColor).toBe('rgba(0, 0, 0, 0)');

        // 마우스를 움직이면 행 표시는 숨고 마우스 칸만, 떠나면 행 표시가 다시 보인다
        await cell('11월 27일').hover();
        await expect(row).toBeFocused();
        expect(await outlinedCells(treegrid)).toEqual(['11월 27일']);
        expect(await rowMarked()).toBe(false);
        await page.mouse.move(0, 0);
        expect(await outlinedCells(treegrid)).toEqual([]);
        expect(await rowMarked()).toBe(true);

        // 초점이 밖에 있으면 포인터는 표시만 옮기고 Tab 자리는 그대로다. Tab으로 돌아오면 표시는 초점 하나
        await page.keyboard.press('Tab');
        await expect(row).not.toBeFocused();
        await cell('이서연').hover();
        await expect(treegrid).toHaveAttribute('data-pointer');
        expect(await outlinedCells(treegrid)).toEqual(['이서연']);
        await page.keyboard.press('Shift+Tab');
        await expect(row).toBeFocused();
        await expect(treegrid).not.toHaveAttribute('data-pointer');
        expect(await outlinedCells(treegrid)).toEqual([]);
        expect(await rowMarked()).toBe(true);
      });
    }

    test('표 머리의 정렬은 그 열의 칸 정렬과 같다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const table = pattern(page, 'table').getByRole('table');

      expect((await styleOf(table.getByRole('columnheader', { name: '모임' }))).textAlign).toBe(
        'start',
      );
      expect((await styleOf(table.getByRole('columnheader', { name: '정원(명)' }))).textAlign).toBe(
        'end',
      );
    });
  });
}
