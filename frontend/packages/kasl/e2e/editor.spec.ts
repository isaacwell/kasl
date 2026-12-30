import { type Locator, type Page, expect, test } from '@playwright/test';
import { installColorTools, lineContrast } from './color-tools.ts';
import {
  PNG_1X1,
  activeOption,
  activeTool,
  backToEditor,
  blockTypeBox,
  blockTypeList,
  blockTypeValue,
  chooseBlockType,
  caretToEnd,
  editorArea,
  enterEditor,
  expectNoViolations,
  focusTool,
  formatReadout,
  issues,
  liveRegion,
  load,
  makeTable,
  newParagraph,
  openEditor,
  savedHtml,
  selectText,
  snapshot,
  toolbar,
  pressTool,
  violations,
} from './editor-helpers.ts';
import {
  expectForcedStateMark,
  expectNoForcedStateMark,
  expectNormalFill,
} from './forced-colors.ts';
import { chooseOption } from './select-helpers.ts';

/*
 * 본문 에디터의 키보드 시나리오, 저장 형식, 접근성 트리, axe 검사.
 * 화면 낭독기가 실제로 어떻게 읽는지는 사람이 확인한다(`docs/editor-manual-check.md`).
 * 여기서는 읽힐 재료(역할, 이름, 상태, aria-live 문구)가 있는지를 본다.
 */

test.describe('도구 모음 (APG toolbar)', () => {
  test('탭 정지 하나, 화살표·Home·End 이동, Alt+F10과 Esc로 오간다', async ({ page }) => {
    await openEditor(page);
    await page.getByLabel('제목', { exact: true }).focus();

    // 첫 도구는 "서식" 묶음의 문단 모양 콤보박스다. 화살표는 묶음 이름에 멈추지 않는다
    await page.keyboard.press('Tab');
    expect(await activeTool(page)).toBe('blockType');
    await page.keyboard.press('ArrowRight');
    expect(await activeTool(page)).toBe('bold');
    await page.keyboard.press('ArrowLeft');
    await page.keyboard.press('ArrowLeft'); // 처음에서 왼쪽 → 끝으로
    expect(await activeTool(page)).toBe('help');
    await page.keyboard.press('Home');
    expect(await activeTool(page)).toBe('blockType');
    for (let step = 0; step < 8; step += 1) await page.keyboard.press('ArrowRight');
    expect(await activeTool(page)).toBe('link'); // "서식" 끝에서 → "삽입"의 첫 도구
    await page.keyboard.press('End');
    expect(await activeTool(page)).toBe('help');
    await expect(toolbar(page).locator('[tabindex="0"]')).toHaveCount(1);

    // Tab 한 번에 편집 영역으로, Alt+F10은 마지막에 있던 버튼으로 돌아온다
    await page.keyboard.press('Tab');
    await expect(editorArea(page)).toBeFocused();
    await page.keyboard.press('Alt+F10');
    expect(await activeTool(page)).toBe('help');
    await page.keyboard.press('Escape');
    await expect(editorArea(page)).toBeFocused();
  });

  test('역할과 이름: 도구 모음, 기호 버튼의 기능 이름, 편집 영역', async ({ page }) => {
    await openEditor(page);

    const editorId = await editorArea(page).getAttribute('id');
    await expect(toolbar(page)).toHaveAttribute('aria-controls', editorId ?? '');
    // 아이콘 도구: 이름은 aria-label, 툴팁은 같은 이름을 눈으로만 보인다(설명으로 잇지 않는다)
    const bold = toolbar(page).getByRole('button', { name: '굵게' });
    await expect(bold).toHaveAttribute('aria-label', '굵게');
    await expect(bold).not.toHaveAttribute('aria-describedby');
    await bold.focus();
    await expect(page.getByRole('tooltip', { name: '굵게 (Ctrl+B)' })).toBeVisible();
    for (const name of ['서식', '삽입', '표', '이동', '편집']) {
      await expect(toolbar(page).getByRole('group', { name, exact: true })).toBeVisible();
    }
    await expect(editorArea(page)).toHaveAttribute('aria-multiline', 'true');
    await expect(page.getByRole('group', { name: '본문 편집기' })).toBeVisible();
  });

  test('쓸 수 없는 버튼도 초점을 받고, 누르면 이유를 알린다', async ({ page }) => {
    await enterEditor(page);

    await pressTool(page, 'rowAdd');

    await expect(toolbar(page).getByRole('button', { name: '아래에 행 추가' })).toBeFocused();
    await expect(toolbar(page).getByRole('button', { name: '아래에 행 추가' })).toHaveAttribute(
      'aria-disabled',
      'true',
    );
    await expect(liveRegion(page)).toContainText(
      '아래에 행 추가: 지금은 사용할 수 없습니다. 표 안에서만 사용할 수 있습니다.',
    );
  });

  test('Windows 대비 테마(forced-colors)에서 켜진 서식 도구는 채우지 않고 Highlight 테두리로 보인다', async ({
    page,
  }) => {
    await page.emulateMedia({ forcedColors: 'active' });
    await enterEditor(page);
    await selectText(page, '본문을');
    await pressTool(page, 'bold');
    const bold = toolbar(page).getByRole('button', { name: '굵게' });
    await expect(bold).toHaveAttribute('aria-pressed', 'true');

    await expectForcedStateMark(bold);
    // 꺼진 서식 도구에는 그 테두리가 없다
    await expectNoForcedStateMark(
      toolbar(page).locator('button[aria-pressed="false"]:not([aria-disabled="true"])').first(),
    );

    // 평소 모양(대표 색 채움)은 그대로다
    await page.emulateMedia({ forcedColors: 'none' });
    await expectNormalFill(bold);
  });

  test('굵게: 도구 모음에서 눌러도 선택이 남고, 눌림 상태와 알림이 바뀐다', async ({ page }) => {
    await enterEditor(page);
    await selectText(page, '본문을');

    await pressTool(page, 'bold');
    await expect(toolbar(page).getByRole('button', { name: '굵게' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    await expect(liveRegion(page)).toContainText('굵게 적용');
    expect(await savedHtml(page)).toContain('<strong>본문을</strong>');

    // 편집 영역의 단축키로 꺼도 알린다
    await backToEditor(page);
    await page.keyboard.press('ControlOrMeta+b');
    await expect(liveRegion(page)).toContainText('굵게 해제');
    expect(await savedHtml(page)).not.toContain('<strong>본문을</strong>');
  });
});

test.describe('도구 모음의 묶음 이름, 표 도구, 문단 모양', () => {
  const OUTSIDE = '표 안에서만 사용할 수 있습니다.';
  const group = (page: Page, name: string) =>
    toolbar(page).getByRole('group', { name, exact: true });
  const tool = (page: Page, id: string) => toolbar(page).locator(`[data-tool="${id}"]`);

  test('넓은 화면은 묶음마다 한 줄이고 아이콘이 세로로 줄을 맞춘다. 좁은 화면은 이름이 아이콘 줄 위에 있다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1280, height: 900 });
    await openEditor(page);

    const firsts = await Promise.all(
      ['blockType', 'link', 'tableTitle', 'undo'].map((id) => tool(page, id).boundingBox()),
    );
    expect(new Set(firsts.map((box) => Math.round(box?.x ?? -1))).size).toBe(1);
    for (const [name, first] of [
      ['서식', 'blockType'],
      ['표', 'tableTitle'],
    ] as const) {
      const label = await group(page, name).getByText(name, { exact: true }).boundingBox();
      const box = await tool(page, first).boundingBox();
      // 이름은 같은 줄의 앞(시작 쪽)
      expect((label?.x ?? 0) + (label?.width ?? 0)).toBeLessThanOrEqual(box?.x ?? 0);
      expect(label?.y ?? 0).toBeGreaterThanOrEqual(box?.y ?? 0);
      expect((label?.y ?? 0) + (label?.height ?? 0)).toBeLessThanOrEqual(
        (box?.y ?? 0) + (box?.height ?? 0),
      );
    }

    await page.setViewportSize({ width: 360, height: 800 });
    const label = await group(page, '서식').getByText('서식', { exact: true }).boundingBox();
    const box = await tool(page, 'blockType').boundingBox();
    expect((label?.y ?? 0) + (label?.height ?? 0)).toBeLessThanOrEqual((box?.y ?? 0) + 1);
    // 좁은 화면에서도 가로로 넘치지 않는다 (1.4.10)
    const overflow = await toolbar(page).evaluate(
      (element) => element.scrollWidth - element.clientWidth,
    );
    expect(overflow).toBeLessThanOrEqual(0);
  });

  test('표 도구는 아이콘 버튼이다. 표 밖에서는 쓸 수 없고 이유는 묶음에 한 번만 보인다', async ({
    page,
  }) => {
    await enterEditor(page);
    const table = group(page, '표');
    const names = [
      '표 제목 편집',
      '아래에 행 추가',
      '행 삭제',
      '오른쪽에 열 추가',
      '열 삭제',
      '오른쪽 셀과 병합',
      '아래 셀과 병합',
      '선택한 셀 병합',
      '셀 나누기',
      '첫 행을 제목 행으로',
      '첫 열을 제목 열로',
      '표 삭제',
    ];
    await expect(table.getByRole('button')).toHaveCount(names.length);
    for (const name of names) {
      const button = table.getByRole('button', { name, exact: true });
      await expect(button).toHaveAttribute('aria-disabled', 'true');
      await expect(button).toHaveText('');
      await expect(button.locator('svg')).toHaveCount(1);
    }
    await expect(table.getByText(OUTSIDE)).toHaveCount(1);
    await expect(table.getByText(OUTSIDE)).toBeVisible();
    await expect(table).toHaveAccessibleDescription(OUTSIDE);

    // 쓸 수 없는 도구의 아이콘은 도구 모음 바탕과 3:1 이상이고 쓸 수 있는 도구와 색이 다르다
    await installColorTools(page);
    const disabled = table.getByRole('button', { name: '행 삭제', exact: true });
    const enabled = group(page, '서식')
      .locator('button:not([aria-disabled="true"], [aria-pressed="true"])')
      .first();
    const colorOf = (locator: Locator) =>
      locator.evaluate((element) => getComputedStyle(element).color);
    const disabledColor = await colorOf(disabled);
    expect(disabledColor).not.toBe(await colorOf(enabled));
    expect(await lineContrast(disabled, disabledColor)).toBeGreaterThanOrEqual(3);

    // 표 안: 쓸 수 있고 이유 글은 숨는다(자리는 남는다)
    await makeTable(page);
    const before = await toolbar(page).boundingBox();
    await expect(table.getByText(OUTSIDE)).toBeHidden();
    await expect(table).not.toHaveAttribute('aria-describedby');
    await expect(table.getByRole('button', { name: '아래에 행 추가' })).not.toHaveAttribute(
      'aria-disabled',
    );
    await caretToEnd(page);
    await expect(table.getByText(OUTSIDE)).toBeVisible();
    expect((await toolbar(page).boundingBox())?.height).toBe(before?.height);

    // 아이콘 버튼의 툴팁은 이름과 단축키
    await makeTable(page, '두 번째 표');
    await focusTool(page, 'tableTitle');
    await expect(page.getByRole('tooltip', { name: '표 제목 편집 (Alt+Enter)' })).toBeVisible();
  });

  test('툴팁과 Esc: 포인터로 뜬 툴팁은 Esc가 툴팁만 닫고, 도구에 초점이 있으면 Esc 한 번에 편집 영역으로 돌아간다', async ({
    page,
  }) => {
    await enterEditor(page);
    await makeTable(page);

    // 포인터만 올린 툴팁: 초점은 편집 영역에 남고 Esc는 툴팁만 닫는다(편집 영역 나가기를 준비하지 않는다)
    await group(page, '표').getByRole('button', { name: '행 삭제' }).hover();
    const tip = page.getByRole('tooltip', { name: '행 삭제', exact: true });
    await expect(tip).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(tip).toBeHidden();
    await expect(editorArea(page)).toBeFocused();
    await page.keyboard.press('Tab'); // 나가기가 준비되지 않았으므로 표의 다음 셀로 간다
    await expect(editorArea(page)).toBeFocused();
    await page.mouse.move(0, 0);

    // 도구에 초점이 있어 뜬 툴팁: Esc 한 번에 툴팁이 닫히며 편집 영역으로 돌아간다
    await focusTool(page, 'rowAdd');
    await expect(page.getByRole('tooltip', { name: '아래에 행 추가' })).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(editorArea(page)).toBeFocused();
    await expect(page.getByRole('tooltip')).toHaveCount(0);
  });

  test('문단 모양 콤보박스: 키보드로 열고 고르고 적용한다. Esc는 목록만 닫는다', async ({
    page,
  }) => {
    await enterEditor(page);
    await newParagraph(page, '행사 일정');
    await expect(blockTypeValue(page)).toHaveText('본문');

    await focusTool(page, 'blockType');
    await expect(blockTypeBox(page)).toHaveAttribute('aria-expanded', 'false');
    // 툴팁과 설명에 단계 설명이 있다
    await expect(page.getByRole('tooltip')).toContainText('대제목은 글 제목의 바로 아래 단계');
    await expect(blockTypeBox(page)).toHaveAccessibleDescription(
      /대제목은 글 제목의 바로 아래 단계/,
    );

    // Alt+↓로 열면 지금 값이 활성 항목이고 툴팁은 숨는다
    await page.keyboard.press('Alt+ArrowDown');
    await expect(blockTypeBox(page)).toHaveAttribute('aria-expanded', 'true');
    await expect(blockTypeList(page)).toBeVisible();
    await expect(page.getByRole('tooltip')).toHaveCount(0);
    expect(await activeOption(page)).toBe('본문');
    await expect(blockTypeList(page).getByRole('option', { name: '본문' })).toHaveAttribute(
      'aria-selected',
      'true',
    );
    await page.keyboard.press('ArrowDown');
    expect(await activeOption(page)).toBe('대제목');

    // Esc: 목록만 닫고 초점은 콤보박스, 본문은 그대로
    await page.keyboard.press('Escape');
    await expect(blockTypeList(page)).toBeHidden();
    await expect(blockTypeBox(page)).toBeFocused();
    expect(await savedHtml(page)).toContain('<p>행사 일정</p>');

    // Enter로 열고 ↓, Enter로 적용하면 편집 영역의 원래 자리로 돌아간다
    await page.keyboard.press('Enter');
    await page.keyboard.press('ArrowDown');
    await page.keyboard.press('Enter');
    await expect(editorArea(page)).toBeFocused();
    await expect(blockTypeValue(page)).toHaveText('대제목');
    await expect(liveRegion(page)).toContainText('대제목');
    await page.keyboard.type('표');
    expect(await savedHtml(page)).toContain('<h2>행사 일정표</h2>');

    // Space로도 열고, 다시 열면 고른 것이 표시된다
    await focusTool(page, 'blockType');
    await page.keyboard.press('Space');
    await expect(blockTypeList(page).getByRole('option', { name: '대제목' })).toHaveAttribute(
      'aria-selected',
      'true',
    );
    await page.keyboard.press('Escape');
    await page.keyboard.press('Escape');
    await expect(editorArea(page)).toBeFocused();
  });

  test('문단 모양 단축키 Ctrl+Alt+0·2·3·4, 여러 모양이 섞인 선택은 "여러 모양"', async ({
    page,
  }) => {
    await enterEditor(page);
    await newParagraph(page, '둘째');

    await page.keyboard.press('ControlOrMeta+Alt+3');
    await expect(blockTypeValue(page)).toHaveText('중제목');
    await page.keyboard.press('ControlOrMeta+Alt+0');
    await expect(blockTypeValue(page)).toHaveText('본문');
    await page.keyboard.press('ControlOrMeta+Alt+2');
    await expect(blockTypeValue(page)).toHaveText('대제목');
    expect(await savedHtml(page)).toContain('<h2>둘째</h2>');

    await page.keyboard.press('ControlOrMeta+a');
    await expect(blockTypeValue(page)).toHaveText('여러 모양');
    await blockTypeBox(page).click();
    await expect(blockTypeList(page).getByRole('option', { selected: true })).toHaveCount(0);
    await page.keyboard.press('Escape');
  });

  for (const theme of ['light', 'dark'] as const) {
    test(`axe ${theme} 테마: 문단 모양 목록이 열리고 표 안에 커서가 있는 도구 모음`, async ({
      page,
    }) => {
      await openEditor(page, '', theme);
      await caretToEnd(page);
      await makeTable(page);
      // 새 표의 제목 셀이 비어 있으면 본문 쪽 위반이 나므로 채운다(여기서 보는 것은 도구 모음이다)
      for (const text of ['항목', '1분기', '2분기']) {
        await page.keyboard.type(text);
        await page.keyboard.press('Tab');
      }
      await blockTypeBox(page).click();
      await expect(blockTypeList(page)).toBeVisible();

      await expectNoViolations(page);
    });
  }
});

test.describe('편집 영역: 들어오기, 나가기, 읽어 주기', () => {
  test('처음 들어올 때 사용법을 한 번 알린다', async ({ page }) => {
    await enterEditor(page);

    await expect(liveRegion(page)).toContainText('도구 모음은 Alt+F10, 나가려면 Esc 뒤 Tab');
  });

  test('Esc 뒤 Tab은 편집 영역 밖 다음 요소로, Esc 뒤 Shift+Tab은 도구 모음으로 나간다', async ({
    page,
  }) => {
    await enterEditor(page);
    await makeTable(page);

    // 표 안에서 Tab은 다음 칸이다. 갇히지 않게 Esc가 나가는 길을 연다
    await page.keyboard.press('Escape');
    await expect(liveRegion(page)).toContainText('Tab을 누르면 편집 영역 밖으로 나갑니다.');
    await page.keyboard.press('Tab');
    // 편집 영역 다음은 저장 전 검사의 (?)다
    await expect(page.getByRole('button', { name: '저장 전 검사 도움말' })).toBeFocused();

    await page.keyboard.press('Shift+Tab');
    await expect(editorArea(page)).toBeFocused();
    await page.keyboard.press('Escape');
    await page.keyboard.press('Shift+Tab');
    expect(await activeTool(page)).not.toBeNull();
  });

  test('Esc를 누르지 않은 Tab은 표에서 다음 칸으로 간다', async ({ page }) => {
    await enterEditor(page);
    await makeTable(page);

    await page.keyboard.type('가');
    await page.keyboard.press('Tab');
    await page.keyboard.type('나');

    await expect(editorArea(page)).toBeFocused();
    expect(await savedHtml(page)).toContain('<th><p>가</p></th><th><p>나</p></th>');
  });

  test('현재 서식 읽기(Alt+F9): 제목 단계, 굵게, 글자 색, 언어, 링크', async ({ page }) => {
    await openEditor(page);
    await load(
      page,
      '<h3>행사 안내</h3>' +
        '<p><strong><em><span data-kasl-color="#b42318"><span lang="en">Hello</span></span></em></strong> ' +
        '<a href="https://example.org/a" target="_blank" rel="noopener noreferrer">신청서 내려받기</a></p>',
    );

    await selectText(page, '행사');
    await page.keyboard.press('Alt+F9');
    await expect(liveRegion(page)).toContainText('중제목. 글자 서식 없음');
    // 같은 문장이 도구 모음 아래에 보인다. 초점은 본문에 그대로 있다
    await expect(formatReadout(page)).toBeVisible();
    await expect(formatReadout(page)).toContainText('현재 서식 중제목. 글자 서식 없음');
    await expect(editorArea(page)).toBeFocused();

    // 커서를 옮기면 지난 위치의 서식이므로 사라진다
    await selectText(page, 'Hello');
    await expect(formatReadout(page)).toBeHidden();
    await page.keyboard.press('Alt+F9');
    const hello = '본문 문단. 굵게, 기울임. 글자 색 빨강 #b42318. 언어 영어(en)';
    await expect(liveRegion(page)).toContainText(hello);
    await expect(formatReadout(page)).toContainText(hello);

    // Esc로 닫고, 다시 누르면 다시 보인다
    await page.keyboard.press('Escape');
    await expect(formatReadout(page)).toBeHidden();
    await page.keyboard.press('Alt+F9');
    await expect(formatReadout(page)).toContainText(hello);

    await selectText(page, '신청서');
    await page.keyboard.press('Alt+F9');
    await expect(liveRegion(page)).toContainText('링크 https://example.org/a, 새 창으로 열림');
    await expect(formatReadout(page)).toContainText('링크 https://example.org/a, 새 창으로 열림');

    // 화살표로 커서를 옮기거나 글을 치면 사라진다
    await page.keyboard.press('ArrowRight');
    await expect(formatReadout(page)).toBeHidden();
    await page.keyboard.press('Alt+F9');
    await expect(formatReadout(page)).toBeVisible();
    await page.keyboard.type('가');
    await expect(formatReadout(page)).toBeHidden();
  });

  test('현재 서식 읽기: 표 안이면 표 제목과 행·열 위치를 읽는다', async ({ page }) => {
    await enterEditor(page);
    await makeTable(page);
    await page.keyboard.press('Tab');

    await page.keyboard.press('Alt+F9');

    await expect(liveRegion(page)).toContainText(
      '표 "분기별 예산" 1행 2열 (전체 3행 3열). 제목 셀',
    );

    await expect(formatReadout(page)).toContainText(
      '표 "분기별 예산" 1행 2열 (전체 3행 3열). 제목 셀',
    );
    // 보이는 상자는 live 영역이 아니다: 낭독기 알림은 화면 밖 알림 영역 하나로만 나간다
    await expect(formatReadout(page)).not.toHaveAttribute('aria-live', /./);
    expect(
      await formatReadout(page).evaluate(
        (box) => box.closest('[aria-live], [role="status"], [role="alert"]') === null,
      ),
    ).toBe(true);

    // 도구 모음의 버튼으로도 같은 것을 읽고 보인다. 초점은 버튼에 남는다
    await pressTool(page, 'readFormat');
    await expect(liveRegion(page)).toContainText('표 "분기별 예산" 1행 2열');
    await expect(formatReadout(page)).toContainText('표 "분기별 예산" 1행 2열');
    expect(await activeTool(page)).toBe('readFormat');

    // [닫기]로 닫으면 본문의 원래 자리로 돌아간다
    await formatReadout(page).getByRole('button', { name: '현재 서식 닫기' }).click();
    await expect(formatReadout(page)).toBeHidden();
    await expect(editorArea(page)).toBeFocused();
    await page.keyboard.type('항목');
    expect(await savedHtml(page)).toContain('<th><p>항목</p></th>');
  });

  test('현재 서식 상자: Windows 대비 테마와 320px 폭에서도 테두리·글자가 남고 넘치지 않는다', async ({
    page,
  }) => {
    await page.emulateMedia({ forcedColors: 'active' });
    await page.setViewportSize({ width: 320, height: 800 });
    await enterEditor(page);
    await newParagraph(page, '아주 긴 문단');
    await page.keyboard.press('Alt+F9');

    const box = formatReadout(page);
    await expect(box).toBeVisible();
    // 바탕색이 빠져도 아래 선과 아이콘·굵은 이름으로 구분된다
    const look = await box.evaluate((element) => {
      const style = getComputedStyle(element);
      return {
        border: style.borderBottomStyle,
        width: Number.parseFloat(style.borderBottomWidth),
        overflow: element.scrollWidth - element.clientWidth,
        right: element.getBoundingClientRect().right,
      };
    });
    expect(look.border).toBe('solid');
    expect(look.width).toBeGreaterThanOrEqual(1);
    expect(look.overflow).toBeLessThanOrEqual(0);
    expect(look.right).toBeLessThanOrEqual(320);
    await expect(box.getByText('현재 서식', { exact: true })).toBeVisible();
    await expect(box.getByRole('button', { name: '현재 서식 닫기' })).toBeVisible();
    const pageOverflow = await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    );
    expect(pageOverflow).toBeLessThanOrEqual(0);
  });

  test('단축키 도움말(Alt+0): 대화상자가 열리고 닫으면 본문으로 돌아온다', async ({ page }) => {
    await enterEditor(page);

    await page.keyboard.press('Alt+0');
    const dialog = page.getByRole('dialog', { name: '편집기 단축키' });
    await expect(dialog).toBeVisible();
    await expect(dialog.getByRole('rowheader', { name: 'Alt+F10' })).toBeVisible();
    await expect(dialog.getByRole('rowheader', { name: 'Alt+F9' })).toBeVisible();

    await page.keyboard.press('Escape');
    await expect(dialog).toBeHidden();
    await expect(editorArea(page)).toBeFocused();
  });

  test('문단 종류가 바뀌면 알린다: 도구 모음, 자동 변환, 제목 끝의 Enter', async ({ page }) => {
    await enterEditor(page);
    await newParagraph(page, '소제목');

    await chooseBlockType(page, '중제목');
    await expect(liveRegion(page)).toContainText('중제목');

    await page.keyboard.press('Enter');
    await expect(liveRegion(page)).toContainText('본문 문단');

    // "1. "을 치면 번호 목록이 된다. 조용히 바뀌지 않는다
    await page.keyboard.type('1. ');
    await expect(liveRegion(page)).toContainText('번호 매기기 항목');
    await page.keyboard.type('첫째');
    expect(await savedHtml(page)).toContain('<h3>소제목</h3><ol><li><p>첫째</p></li></ol>');
  });
});

test.describe('표', () => {
  test('키보드만으로 표 만들기, 칸 이동, 마지막 칸의 Tab은 새 행, 병합, 제목 편집', async ({
    page,
  }) => {
    await enterEditor(page);
    await makeTable(page);
    await expect(liveRegion(page)).toContainText(
      '표를 추가했습니다. 3행 3열, 첫 행은 제목 행입니다. 커서는 첫 셀에 있습니다.',
    );

    // 아홉 칸을 Tab으로 돌며 채운다
    const cells = ['항목', '1분기', '2분기', '인건비', '120', '130', '운영비', '40', '45'];
    for (const [index, text] of cells.entries()) {
      if (index > 0) await page.keyboard.press('Tab');
      await page.keyboard.type(text);
    }
    await expect(editorArea(page).getByRole('row')).toHaveCount(3);

    // 마지막 칸에서 Tab: 새 행이 생기고 그 첫 칸으로 간다
    await page.keyboard.press('Tab');
    await expect(liveRegion(page)).toContainText(
      '마지막 셀이라 새 행을 추가했습니다. 4행 1열 (전체 4행 3열)',
    );
    await expect(editorArea(page).getByRole('row')).toHaveCount(4);
    await page.keyboard.type('합계');

    // 오른쪽 칸과 병합
    await page.keyboard.press('Tab');
    await pressTool(page, 'mergeRight');
    await expect(liveRegion(page)).toContainText(
      '오른쪽 셀과 병합했습니다. 4행 2열부터 4행 3열까지 (전체 4행 3열)',
    );
    await backToEditor(page);
    await page.keyboard.type('335');

    // Alt+Enter로 표 제목을 고친다. 닫으면 표 안의 원래 자리로 돌아온다
    await page.keyboard.press('Alt+Enter');
    const dialog = page.getByRole('dialog', { name: '표 제목·요약 편집' });
    await expect(dialog.getByLabel('표 제목')).toHaveValue('분기별 예산');
    await page.keyboard.press('ControlOrMeta+a');
    await page.keyboard.type('2026년 분기별 예산');
    await page.keyboard.press('Enter');
    await expect(dialog).toBeHidden();
    await expect(editorArea(page)).toBeFocused();
    await expect(liveRegion(page)).toContainText('표 제목을 수정했습니다.');
    await page.keyboard.type('만');

    const html = await savedHtml(page);
    expect(html).toContain(
      '<table><caption><span data-kasl-table-title="">2026년 분기별 예산</span>' +
        '<span data-kasl-table-summary="">첫 행은 분기, 첫 열은 항목</span></caption><tbody>' +
        '<tr><th><p>항목</p></th><th><p>1분기</p></th><th><p>2분기</p></th></tr>',
    );
    expect(html).toContain('<tr><td><p>합계</p></td><td colspan="2"><p>335만</p></td></tr>');
    expect(html).not.toMatch(/style=|class=|id=|colgroup|colwidth/);
    expect(await violations(page)).toEqual([]);
    expect(await issues(page)).toEqual([]);
  });

  test('표 제목 없이는 만들 수 없고 오류가 칸에 연결된다. 제목과 요약이 같아도 안 된다', async ({
    page,
  }) => {
    await enterEditor(page);
    await pressTool(page, 'table');
    const dialog = page.getByRole('dialog', { name: '표 추가' });

    await page.keyboard.press('Enter');
    await expect(dialog.getByText('표 제목을 입력해 주세요.')).toBeVisible();
    await expect(dialog.getByLabel('표 제목')).toBeFocused();
    await expect(dialog.getByLabel('표 제목')).toHaveAttribute('aria-invalid', 'true');

    await page.keyboard.type('회비');
    await page.keyboard.press('Tab');
    await page.keyboard.type('회비');
    await page.keyboard.press('Enter');
    await expect(dialog.getByText('표 제목과 요약이 같습니다.')).toBeVisible();
    await expect(dialog.getByLabel('표 요약')).toBeFocused();

    // 입력한 것이 있으면 Esc는 먼저 묻고, 묻는 중의 Esc는 쓰던 칸으로 돌아간다
    await page.keyboard.press('Escape');
    await expect(dialog.getByRole('button', { name: '계속 입력' })).toBeFocused();
    await expectNoViolations(page);
    await page.keyboard.press('Escape');
    await expect(dialog.getByLabel('표 요약')).toBeFocused();
    await expect(dialog.getByLabel('표 요약')).toHaveValue('회비');

    // 적용하지 않고 닫으면 연 자리(도구 모음의 버튼)로 돌아간다
    await page.keyboard.press('Escape');
    await dialog.getByRole('button', { name: '적용하지 않고 닫기' }).press('Enter');
    await expect(dialog).toBeHidden();
    expect(await activeTool(page)).toBe('table');
    expect(await savedHtml(page)).not.toContain('<table');
  });

  test('첫 행을 제목 행으로: 끄면 제목 칸이 없어 저장이 막히고, 다시 켜면 풀린다', async ({
    page,
  }) => {
    await enterEditor(page, '?empty');
    await makeTable(page, '표');

    await pressTool(page, 'headerRow');
    await expect(liveRegion(page)).toContainText('첫 행의 제목 셀 여부를 변경했습니다.');
    expect(await savedHtml(page)).not.toContain('<th>');
    expect((await snapshot(page)).issues.map((issue) => issue.code)).toEqual(['tableNoHeader']);

    await page.keyboard.press('Enter');
    expect(await savedHtml(page)).toContain(
      '<tr><th><p></p></th><th><p></p></th><th><p></p></th></tr>',
    );
    expect((await snapshot(page)).canSave).toBe(true);
  });

  test('표 안에서는 표를 넣을 수 없다 (표 안의 표 금지)', async ({ page }) => {
    await enterEditor(page);
    await makeTable(page);

    await pressTool(page, 'table');

    await expect(liveRegion(page)).toContainText('표 안에는 표를 추가할 수 없습니다.');
    await expect(page.getByRole('dialog')).toHaveCount(0);
  });

  test('제목 칸이 없는 표와 제목 없는 표는 저장이 막히고, 검사 목록에서 그 자리로 간다', async ({
    page,
  }) => {
    await openEditor(page);
    await load(
      page,
      '<p>앞 문단</p><table><tbody><tr><td><p>가</p></td><td><p>나</p></td></tr></tbody></table>',
    );

    const list = page.locator('[data-kasl-issues]');
    await expect(list.getByText('표 제목이 없습니다.')).toBeVisible();
    await expect(list.getByText('제목 셀이 없습니다.')).toBeVisible();
    await page.getByRole('button', { name: '저장본 만들기' }).click();
    await expect(page.getByTestId('save-error')).toContainText(
      '저장할 수 없습니다. 고쳐야 할 항목 2건',
    );

    await list.getByRole('button', { name: '해당 위치로 이동: 표 제목이 없습니다.' }).click();
    await expect(editorArea(page)).toBeFocused();
    await page.keyboard.press('Alt+F9');
    await expect(liveRegion(page)).toContainText('표 "제목 없음" 1행 1열 (전체 1행 2열)');
  });
});

test.describe('제목과 링크', () => {
  test('제목은 2~4단계(대제목·중제목·소제목)만 있고, 단계를 건너뛰면 경고한다', async ({
    page,
  }) => {
    await enterEditor(page);
    await newParagraph(page, '세부 내용');

    await chooseBlockType(page, '소제목');

    expect(await issues(page)).toEqual([
      'warning:제목 단계를 건너뛰었습니다: 대제목 다음에 소제목 ("세부 내용")',
    ]);
    expect(await savedHtml(page)).toContain('<h4>세부 내용</h4>');
    await blockTypeBox(page).click();
    await expect(blockTypeList(page).getByRole('option')).toHaveText([
      '본문',
      '대제목',
      '중제목',
      '소제목',
    ]);
    await page.keyboard.press('Escape');
    // 불러온 본문의 h1·h5는 문서 구조에 없어 문단이 된다
    await load(page, '<h1>큰 제목</h1><h5>작은 제목</h5>');
    expect(await savedHtml(page)).not.toMatch(/<h1|<h5/);
  });

  test('링크: 뜻 없는 문구는 경고, 새 창 표시, 받지 않는 주소는 거부', async ({ page }) => {
    await enterEditor(page);
    await newParagraph(page, '');

    await pressTool(page, 'link');
    const dialog = page.getByRole('dialog', { name: '링크' });
    await expect(dialog.getByLabel('링크 문구')).toBeFocused();
    await page.keyboard.type('여기');
    await page.keyboard.press('Tab');
    await page.keyboard.type('javascript:alert(1)');
    await page.keyboard.press('Enter');
    await expect(
      dialog.getByText('주소는 https://, http://, mailto:, tel: 또는 /로'),
    ).toBeVisible();
    await expect(dialog.getByLabel('주소')).toBeFocused();

    // 주소 전체를 본다: 빈칸이 든 주소와 /\\로 시작하는 주소는 서버가 링크로 받지 않는다
    for (const bad of ['/files/annual report.pdf', '/\\other.example/path']) {
      await page.keyboard.press('ControlOrMeta+a');
      await page.keyboard.type(bad);
      await page.keyboard.press('Enter');
      await expect(dialog.getByLabel('주소')).toHaveAttribute('aria-invalid', 'true');
      await expect(dialog.getByLabel('주소')).toBeFocused();
    }

    await page.keyboard.press('ControlOrMeta+a');
    await page.keyboard.type('https://example.org/apply');
    await page.keyboard.press('Tab');
    await page.keyboard.press('Space'); // 새 창으로 열기
    await page.keyboard.press('Enter');
    await expect(dialog).toBeHidden();
    await expect(liveRegion(page)).toContainText('링크를 적용했습니다. 새 창으로 열립니다.');

    expect(await savedHtml(page)).toContain(
      '<a href="https://example.org/apply" target="_blank" rel="noopener noreferrer">여기</a>',
    );
    expect(await issues(page)).toEqual([
      'warning:링크 문구 "여기"만으로는 어디로 가는지 알 수 없습니다. 화면 낭독기 사용자는 링크만 모아 듣기도 합니다. "자세히" 대신 무엇을 하는 링크인지 작성해 주세요. 예: 2026년 장학생 모집 공고 보기. 같은 문장만 읽어도 어디로 가는지 분명하면 그대로 두어도 됩니다.',
    ]);
    expect(await violations(page)).toEqual([]);
  });
});

test.describe('이미지 = 파일 id 노드', () => {
  test('키보드로 올리고 설명을 고른다. 파일 이름은 거부, 저장본에는 파일 id만 남는다', async ({
    page,
  }) => {
    await enterEditor(page);

    await pressTool(page, 'image');
    const dialog = page.getByRole('dialog', { name: '이미지 추가' });
    await expect(dialog).toBeVisible();
    // 고르지 않고 넣기: 파일부터 올리라고 알린다
    await dialog.getByRole('button', { name: '추가' }).click();
    await expect(page.locator('[data-kasl-live] [role="alert"]')).toContainText(
      '이미지 파일을 먼저 업로드해 주세요.',
    );
    await dialog
      .locator('input[type="file"]')
      .setInputFiles({ name: 'poster-2026.png', mimeType: 'image/png', buffer: PNG_1X1 });
    await expect(dialog.getByText('poster-2026.png, 가로 640px, 세로 360px')).toBeVisible();

    // 설명 상태를 고르지 않으면 넣을 수 없다
    await dialog.getByRole('button', { name: '추가' }).click();
    await expect(dialog.getByRole('radiogroup', { name: /이미지 설명/ })).toHaveAttribute(
      'aria-invalid',
      'true',
    );
    await expect(dialog).toBeVisible();

    // 파일 이름을 대체 텍스트로 쓰면 거부한다
    await dialog.getByLabel('대체 텍스트 입력').check();
    await dialog.getByRole('textbox', { name: /^대체 텍스트/ }).fill('poster-2026.png');
    await dialog.getByRole('button', { name: '추가' }).click();
    await expect(dialog).toBeVisible();
    await dialog.getByRole('textbox', { name: /^대체 텍스트/ }).fill('사진');
    await dialog.getByRole('button', { name: '추가' }).click();
    await expect(dialog).toBeVisible();

    await dialog.getByRole('textbox', { name: /^대체 텍스트/ }).fill('2026년 정기총회 포스터');
    // 글자가 있다고 체크하고 내용을 비우면 넣지 않고 그 칸으로 초점을 옮긴다
    await dialog.getByRole('checkbox', { name: '이미지에 글자나 도표가 있음' }).check();
    const content = dialog.getByRole('textbox', { name: /^이미지 내용을 글로 입력/ });
    await dialog.getByRole('button', { name: '추가' }).click();
    await expect(content).toBeFocused();
    await expect(content).toHaveAccessibleDescription(/이미지 내용을 글로 입력해 주세요\./);
    await content.fill('일시: 3월 14일 오후 2시. 장소: 대강당.');
    await dialog.getByRole('button', { name: '추가' }).click();
    await expect(dialog).toBeHidden();
    await expect(editorArea(page)).toBeFocused();
    await expect(liveRegion(page)).toContainText('이미지를 추가했습니다.');

    const saved = await snapshot(page);
    expect(saved.html).toMatch(/<img data-kasl-file="f_\d+">$/);
    expect(saved.html).not.toMatch(/src=|alt=|width=/);
    expect(saved.images).toEqual([
      {
        fileId: expect.stringMatching(/^f_\d+$/) as unknown as string,
        altState: 'DESCRIBED',
        alt: '2026년 정기총회 포스터',
        longDescription: '일시: 3월 14일 오후 2시. 장소: 대강당.',
      },
    ]);
    expect(saved.canSave).toBe(true);
    expect(await violations(page)).toEqual([]);
    // 편집 화면의 이미지는 파일 이름이 아니라 설명으로 읽힌다
    await expect(
      editorArea(page).getByRole('img', { name: '이미지, 설명: 2026년 정기총회 포스터' }),
    ).toBeVisible();
  });

  test('화살표로 이미지에 닿으면 설명과 상태를 알리고, Enter로 설명을 고친다', async ({ page }) => {
    await openEditor(page);
    await load(page, '<p>앞</p><img data-kasl-file="f_101"><p>뒤</p>', [
      { fileId: 'f_101', altState: 'DESCRIBED', alt: '총회 포스터', longDescription: '' },
    ]);
    await caretToEnd(page);

    await page.keyboard.press('ArrowLeft');
    await page.keyboard.press('ArrowLeft');
    await expect(liveRegion(page)).toContainText(
      '이미지 선택됨. 설명: 총회 포스터. Enter를 누르면 설명을 수정합니다.',
    );

    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: '이미지 설명 편집' });
    await expect(dialog.getByRole('textbox', { name: /^대체 텍스트/ })).toBeFocused();
    await dialog.getByLabel('설명 요청').check();
    await page.keyboard.press('Enter');
    await expect(dialog).toBeHidden();
    await expect(liveRegion(page)).toContainText('이미지 설명을 수정했습니다.');

    await expect(
      editorArea(page).getByRole('img', { name: '이미지, 설명 요청됨 (공개할 수 없음)' }),
    ).toBeVisible();
    const saved = await snapshot(page);
    expect(saved.images).toEqual([
      { fileId: 'f_101', altState: 'REQUESTED', alt: '', longDescription: '' },
    ]);
    expect(saved.canSave).toBe(true);
    expect(saved.hasRequestedImages).toBe(true);
    expect(saved.issues.map((issue) => issue.code)).toEqual(['imageRequested']);
  });

  test('이미지를 고른 직후 키를 쉬지 않고 이어 눌러도 선택이 풀리지 않는다', async ({ page }) => {
    await openEditor(page);
    await load(page, '<p>앞</p><img data-kasl-file="f_101"><p>뒤</p>', [
      { fileId: 'f_101', altState: 'DECORATIVE', alt: '', longDescription: '' },
    ]);

    for (let round = 0; round < 15; round += 1) {
      await caretToEnd(page);
      // 브라우저의 캐럿 이동(문서 끝으로) 직후 0ms 간격으로 화살표와 Enter를 보낸다
      await page.keyboard.press('ControlOrMeta+End');
      await page.keyboard.press('ArrowLeft');
      await page.keyboard.press('ArrowLeft');
      await page.keyboard.press('Enter');
      const dialog = page.getByRole('dialog', { name: '이미지 설명 편집' });
      await expect(dialog, `${round + 1}번째`).toBeVisible();
      await page.keyboard.press('Escape');
      await expect(dialog).toBeHidden();
    }
    expect(await savedHtml(page)).toBe('<p>앞</p><img data-kasl-file="f_101"><p>뒤</p>');
  });

  test('같은 파일을 두 번 넣으면 설명은 하나를 함께 쓴다', async ({ page }) => {
    await openEditor(page);
    await load(page, '<img data-kasl-file="f_102"><p>가운데</p><img data-kasl-file="f_102">', [
      { fileId: 'f_102', altState: 'DESCRIBED', alt: '행사장 전경', longDescription: '' },
    ]);
    await expect(
      editorArea(page).getByRole('img', { name: '이미지, 설명: 행사장 전경' }),
    ).toHaveCount(2);

    await page.evaluate(() => {
      (document.querySelector('.kasl-editor-content') as HTMLElement).focus();
      window.__pm().commands.setNodeSelection(0);
    });
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: '이미지 설명 편집' });
    await dialog.getByRole('textbox', { name: /^대체 텍스트/ }).fill('강당에 모인 회원들');
    await page.keyboard.press('Enter');
    await expect(dialog).toBeHidden();

    await expect(
      editorArea(page).getByRole('img', { name: '이미지, 설명: 강당에 모인 회원들' }),
    ).toHaveCount(2);
    expect((await snapshot(page)).images).toEqual([
      { fileId: 'f_102', altState: 'DESCRIBED', alt: '강당에 모인 회원들', longDescription: '' },
    ]);
  });

  test('설명이 없는 이미지는 저장이 막힌다. 주소가 있는 <img>는 받아들이지 않는다', async ({
    page,
  }) => {
    await openEditor(page);
    await load(
      page,
      '<p>가</p><img data-kasl-file="f_102"><img src="https://evil.example/x.png" alt="x" onerror="alert(1)">',
    );

    expect(await savedHtml(page)).toBe('<p>가</p><img data-kasl-file="f_102">');
    const saved = await snapshot(page);
    expect(saved.canSave).toBe(false);
    expect(saved.issues.map((issue) => issue.code)).toEqual(['imageNoDescription']);
    await expect(
      editorArea(page).getByRole('img', { name: '이미지, 설명 없음 (저장할 수 없음)' }),
    ).toBeVisible();
  });

  test('서명된 주소를 만료 전에 다시 받는다', async ({ page }) => {
    await openEditor(page, '?ttl=1500');
    await load(page, '<img data-kasl-file="f_101">', [
      { fileId: 'f_101', altState: 'DECORATIVE', alt: '', longDescription: '' },
    ]);

    await expect
      .poll(() => page.evaluate(() => window.__kasl!.issued.length), { timeout: 10_000 })
      .toBeGreaterThanOrEqual(3);

    const gaps = await page.evaluate(() => {
      const times = window.__kasl!.issued.map((item) => item.at);
      return times.slice(1).map((time, index) => time - (times[index] ?? 0));
    });
    // 만료(1.5초)보다 먼저 받는다
    for (const gap of gaps) expect(gap).toBeLessThan(1500);
  });
});

test.describe('글자 색', () => {
  test('대비가 모자란 색은 적용되지 않고, 통과한 색은 전용 속성으로만 저장된다', async ({
    page,
  }) => {
    await enterEditor(page);
    await newParagraph(page, '중요한 안내입니다');
    await selectText(page, '중요한');

    await pressTool(page, 'color');
    const dialog = page.getByRole('dialog', { name: '글자 색' });
    await expect(dialog.getByLabel('색상 값')).toBeFocused();
    await page.keyboard.press('ControlOrMeta+a');
    await page.keyboard.type('#ffcc00');
    await expect(
      dialog.getByText(/적용 불가: 본문 배경과의 대비 1\.5\d:1, 기준 4\.5:1에 못 미쳐/),
    ).toBeVisible();
    await page.keyboard.press('Enter');
    await expect(dialog).toBeVisible();
    await expect(dialog.getByLabel('색상 값')).toHaveAttribute('aria-invalid', 'true');

    await page.keyboard.press('ControlOrMeta+a');
    await page.keyboard.type('#b42318');
    await expect(dialog.getByText(/통과: 본문 배경과의 대비 6\.\d\d:1/)).toBeVisible();
    await page.keyboard.press('Enter');
    await expect(dialog).toBeHidden();
    await expect(liveRegion(page)).toContainText('글자 색 빨강 #b42318을 적용했습니다.');

    const html = await savedHtml(page);
    expect(html).toContain('<p><span data-kasl-color="#b42318">중요한</span> 안내입니다</p>');
    expect(html).not.toContain('style=');
    expect(await violations(page)).toEqual([]);

    // 편집 화면: 밝은 테마 값과 어두운 테마용 보정 값을 함께 갖는다
    const colors = await editorArea(page)
      .locator('[data-kasl-color]')
      .evaluate((element) => ({
        light: (element as HTMLElement).style.getPropertyValue('--kasl-text-light'),
        dark: (element as HTMLElement).style.getPropertyValue('--kasl-text-dark'),
        shown: getComputedStyle(element).color,
      }));
    expect(colors.light).toBe('#b42318');
    expect(colors.dark).not.toBe('#b42318');
    expect(colors.shown).toBe('rgb(180, 35, 24)');
  });

  test('어두운 테마에서는 보정한 색으로 보인다', async ({ page }) => {
    await openEditor(page, '', 'dark');
    await load(page, '<p><span data-kasl-color="#1a3c8f">짙은 파랑</span></p>');

    const shown = await editorArea(page)
      .locator('[data-kasl-color]')
      .evaluate((element) => ({
        color: getComputedStyle(element).color,
        dark: (element as HTMLElement).style.getPropertyValue('--kasl-text-dark'),
      }));

    expect(shown.dark).not.toBe('#1a3c8f');
    const [red, green, blue] = [1, 3, 5].map((start) =>
      parseInt(shown.dark.slice(start, start + 2), 16),
    );
    expect(shown.color).toBe(`rgb(${red}, ${green}, ${blue})`);
  });

  test('형식이 틀린 색과 style 속성은 불러와도 남지 않는다', async ({ page }) => {
    await openEditor(page);

    await load(
      page,
      '<p><span data-kasl-color="red">가</span><span style="color:#f00">나</span>' +
        '<span data-kasl-color="#12345">다</span><span data-kasl-color="#0A5C36">라</span></p>',
    );

    expect(await savedHtml(page)).toBe('<p>가나다<span data-kasl-color="#0a5c36">라</span></p>');
  });
});

test.describe('언어 표시와 동영상', () => {
  test('글자 범위와 문단에 lang을 지정한다', async ({ page }) => {
    await enterEditor(page);
    await newParagraph(page, '주제는 Accessibility for all 입니다');
    await selectText(page, 'Accessibility for all');

    await pressTool(page, 'lang');
    const dialog = page.getByRole('dialog', { name: '다른 언어 표시' });
    await expect(dialog.getByLabel('언어')).toBeFocused();
    await expect(dialog.getByLabel('선택한 글자만')).toBeChecked();
    // 선택 칸에서 Enter는 목록을 연다. 제출은 [적용]으로
    await dialog.getByRole('button', { name: '적용' }).click();
    await expect(dialog).toBeHidden();
    await expect(liveRegion(page)).toContainText('선택한 글자의 언어를 영어(en)로 표시했습니다.');
    expect(await savedHtml(page)).toContain(
      '<p>주제는 <span lang="en">Accessibility for all</span> 입니다</p>',
    );

    await newParagraph(page, 'こんにちは');
    await pressTool(page, 'lang');
    await expect(dialog.getByLabel('문단(또는 제목) 전체')).toBeChecked();
    await chooseOption(dialog.getByRole('combobox', { name: '언어' }), 'ja');
    await dialog.getByRole('button', { name: '적용' }).click();
    await expect(dialog).toBeHidden();
    expect(await savedHtml(page)).toContain('<p lang="ja">こんにちは</p>');
    expect(await violations(page)).toEqual([]);
  });

  test('동영상: 제목·소리·자막·화면 해설을 키보드로 골라야 넣고, 주소에서 id를 뽑는다', async ({
    page,
  }) => {
    await enterEditor(page);

    await pressTool(page, 'video');
    const dialog = page.getByRole('dialog', { name: '동영상 추가' });
    await expect(dialog.getByLabel('동영상 주소 또는 id')).toBeFocused();
    await page.keyboard.type('https://www.youtube.com/watch?v=dQw4w9WgXcQ');
    await page.keyboard.press('Enter');
    // 빠진 것을 화면 차례대로: 제목부터
    await expect(dialog.getByText('동영상 제목을 입력해 주세요.')).toBeVisible();
    const title = dialog.getByRole('textbox', { name: /^동영상 제목/ });
    await expect(title).toBeFocused();
    await expect(title).toHaveAccessibleDescription(/화면 낭독기는 이 이름으로 동영상을 찾습니다/);
    await page.keyboard.type('2026년 사업 안내');
    await page.keyboard.press('Enter');
    await expect(dialog.getByText('소리를 선택해 주세요.')).toBeVisible();
    const sound = dialog.getByRole('radiogroup', { name: /^소리/ });
    await expect(sound.getByRole('radio', { name: '말소리가 있음' })).toBeFocused();
    await page.keyboard.press('Space');
    await page.keyboard.press('Enter');
    // 말소리가 있으면 자막 확인이 있어야 한다(대본만으로는 안 된다, WCAG 1.2.2)
    const captions = dialog.getByRole('checkbox', {
      name: /동영상에 자막이 들어 있음을 확인했습니다/,
    });
    await expect(captions).toBeFocused();
    await page.keyboard.press('Space');
    await page.keyboard.press('Enter');
    const description = dialog.getByRole('radiogroup', { name: /^화면 해설/ });
    await expect(dialog.getByText('화면 해설 항목 중 하나를 선택해 주세요.')).toBeVisible();
    await expect(description).toHaveAccessibleDescription(
      /화면에만 표시되는 정보를 알 수 있어야 합니다/,
    );
    await expectNoViolations(page);
    await description.getByRole('radio', { name: '해설이 소리에 들어 있음' }).check();
    await dialog.getByRole('button', { name: '추가' }).click();
    await expect(dialog).toBeHidden();
    await expect(liveRegion(page)).toContainText('동영상을 추가했습니다.');

    expect(await savedHtml(page)).toContain(
      '<div data-kasl-video="youtube" data-video-id="dQw4w9WgXcQ" data-title="2026년 사업 안내" ' +
        'data-sound="speech" data-captions="true" data-description="in-audio"></div>',
    );
    expect(await violations(page)).toEqual([]);
    expect(await issues(page)).toEqual([]);
  });

  test('동영상: 화면 해설을 고르지 않은 옛 동영상은 검사 목록에서 그 동영상으로 가 대화상자를 연다', async ({
    page,
  }) => {
    await openEditor(page);
    await load(
      page,
      '<p>앞 문단</p><div data-kasl-video="youtube" data-video-id="dQw4w9WgXcQ" data-title="행사" ' +
        'data-sound="speech" data-captions="true">대본</div>',
    );

    const list = page.locator('[data-kasl-issues]');
    const message =
      '동영상(행사): 화면 해설을 선택하지 않았습니다. [해당 위치로 이동]을 눌러 화면 해설 항목 중 하나를 선택해 주세요.';
    await expect(list.getByText(message)).toBeVisible();
    await list.getByRole('button', { name: `해당 위치로 이동: ${message}` }).press('Enter');

    const dialog = page.getByRole('dialog', { name: '동영상 정보 편집' });
    await expect(dialog).toBeVisible();
    await expect(dialog.getByRole('textbox', { name: /^동영상 제목/ })).toHaveValue('행사');
    // 첫 문제 칸(화면 해설)에서 시작한다
    const notNeeded = dialog
      .getByRole('radiogroup', { name: /^화면 해설/ })
      .getByRole('radio', { name: /^해설 필요 없음/ });
    await expect(notNeeded).toBeFocused();
    await notNeeded.check();
    await dialog.getByRole('button', { name: '적용' }).click();
    await expect(dialog).toBeHidden();
    await expect(list.getByText(message)).toBeHidden();
    expect(await savedHtml(page)).toContain('data-description="none-needed"');
  });
});

test.describe('서버 정화와 맞추기', () => {
  test('이미지를 넣은 바로 뒤에 동영상을 넣어도 이미지가 동영상으로 바뀌지 않는다', async ({
    page,
  }) => {
    await enterEditor(page);
    await page.keyboard.type('앞 문단');
    // 이미지 대화상자가 넣는 것과 같은 모양으로 넣는다. 넣은 이미지는 고른 채로 남는다
    const selected = await page.evaluate(() => {
      const editor = window.__pm();
      editor.commands.insertContent({
        type: 'kaslImage',
        attrs: { fileId: 'f_101', altState: 'DECORATIVE', alt: '', longDesc: '' },
      });
      return editor.state.selection.node?.type.name ?? null;
    });
    expect(selected).toBe('kaslImage');

    await pressTool(page, 'video');
    const dialog = page.getByRole('dialog', { name: '동영상 추가' });
    await dialog.getByLabel('동영상 주소 또는 id').fill('dQw4w9WgXcQ');
    await dialog.getByRole('textbox', { name: /^동영상 제목/ }).fill('행사 안내');
    await dialog.getByRole('radio', { name: '말소리가 있음' }).check();
    await dialog
      .getByRole('checkbox', { name: /^동영상에 자막이 들어 있음을 확인했습니다/ })
      .check();
    await dialog.getByRole('radio', { name: '해설이 소리에 들어 있음' }).check();
    await dialog.getByRole('button', { name: '추가' }).click();
    await expect(dialog).toBeHidden();

    // 이미지는 그대로 있고 동영상은 그 뒤에 들어갔다(견본 본문의 끝에 이어 썼다)
    expect(
      (await savedHtml(page)).endsWith(
        '앞 문단</p><img data-kasl-file="f_101">' +
          '<div data-kasl-video="youtube" data-video-id="dQw4w9WgXcQ" data-title="행사 안내" ' +
          'data-sound="speech" data-captions="true" data-description="in-audio"></div>',
      ),
    ).toBe(true);
    expect(await violations(page)).toEqual([]);
  });

  test('표의 칸 안 목록 항목에 든 제목·인용·구분선·동영상·표는 저장을 막고, 편집하면 고쳐서 알린다', async ({
    page,
  }) => {
    await enterEditor(page);
    await load(
      page,
      '<table><caption><span data-kasl-table-title="">칸 안 목록</span></caption><tbody><tr><th><ul><li>' +
        '<p>항목</p><h3>항목 안 제목</h3><blockquote><p>항목 안 인용</p></blockquote><hr>' +
        '<div data-kasl-video="youtube" data-video-id="incell00001" data-title="안내 영상" data-sound="speech" data-captions="true" data-description="in-audio">대본</div>' +
        '</li></ul></th></tr></tbody></table><p>끝</p>',
    );

    expect((await snapshot(page)).canSave).toBe(false);
    expect((await issues(page)).filter((issue) => issue.startsWith('error:'))).toEqual([
      'error:표의 셀 안에는 제목을 추가할 수 없습니다. 표 밖으로 이동하거나 삭제해 주세요.',
      'error:표의 셀 안에는 인용을 추가할 수 없습니다. 표 밖으로 이동하거나 삭제해 주세요.',
      'error:표의 셀 안에는 구분선을 추가할 수 없습니다. 표 밖으로 이동하거나 삭제해 주세요.',
      'error:표의 셀 안에는 동영상을 추가할 수 없습니다. 표 밖으로 이동하거나 삭제해 주세요.',
    ]);

    // 본문을 고치면 에디터가 글자를 잃지 않는 쪽으로 고치고 무엇을 했는지 읽어 준다
    await caretToEnd(page);
    await page.keyboard.type('!');
    await expect(liveRegion(page)).toContainText(
      '표의 셀 안에는 문단, 목록, 이미지만 추가할 수 있습니다. 제목은 문단으로 변경했습니다. 인용은 풀어서 추가했습니다. 구분선은 제거했습니다. 동영상은 표 뒤로 이동했습니다.',
    );
    expect(await savedHtml(page)).toBe(
      '<table><caption><span data-kasl-table-title="">칸 안 목록</span></caption><tbody><tr><th><ul><li>' +
        '<p>항목</p><p>항목 안 제목</p><p>항목 안 인용</p></li></ul></th></tr></tbody></table>' +
        '<div data-kasl-video="youtube" data-video-id="incell00001" data-title="안내 영상" data-sound="speech" data-captions="true" data-description="in-audio">대본</div><p>끝!</p>',
    );
    expect((await snapshot(page)).canSave).toBe(true);
    expect(await violations(page)).toEqual([]);
  });

  test('저장본의 빈칸을 정리한다: 블록 앞뒤, 이어진 빈칸, 표 제목, 끝의 lang 빈 문단, 대본의 앞뒤 빈 줄', async ({
    page,
  }) => {
    await enterEditor(page);
    await page.evaluate(() => {
      window.__pm().commands.setContent({
        type: 'doc',
        content: [
          { type: 'paragraph', content: [{ type: 'text', text: ' 앞뒤  빈칸 ' }] },
          {
            type: 'table',
            attrs: { title: ' 제목의   빈칸 ', summary: '' },
            content: [
              {
                type: 'tableRow',
                content: [
                  {
                    type: 'tableHeader',
                    content: [{ type: 'paragraph', content: [{ type: 'text', text: '칸 ' }] }],
                  },
                ],
              },
            ],
          },
          {
            type: 'kaslVideo',
            attrs: {
              provider: 'youtube',
              videoId: 'spaces00001',
              title: ' 안내   영상 ',
              sound: 'speech',
              hasCaptions: true,
              description: 'in-audio',
              transcript: '\n 첫째 줄\n둘째 줄 \n\n',
            },
          },
          { type: 'paragraph', attrs: { lang: 'en' } },
        ],
      });
    });

    expect(await savedHtml(page)).toBe(
      '<p>앞뒤 빈칸</p><table><caption><span data-kasl-table-title="">제목의 빈칸</span></caption>' +
        '<tbody><tr><th><p>칸</p></th></tr></tbody></table>' +
        '<div data-kasl-video="youtube" data-video-id="spaces00001" data-title="안내 영상" data-sound="speech" data-captions="true" data-description="in-audio">첫째 줄\n둘째 줄</div>',
    );
    expect(await violations(page)).toEqual([]);
  });
});

test.describe('저장 형식', () => {
  const RICH =
    '<h2>사업 안내</h2>' +
    '<p>첫 문단 <strong>굵게</strong> <em>기울임</em> <a href="/about">소개</a> ' +
    '<span data-kasl-color="#0a5c36"><span lang="en">green</span></span><br>둘째 줄</p>' +
    '<h3 lang="en">Schedule</h3>' +
    '<ul><li><p>하나</p><ol start="3"><li><p>셋</p></li></ol></li><li><p>둘</p></li></ul>' +
    '<blockquote><p>인용문</p></blockquote><hr>' +
    '<table><caption><span data-kasl-table-title="">일정</span>' +
    '<span data-kasl-table-summary="">첫 행은 요일</span></caption><tbody>' +
    '<tr><th colspan="2"><p>월</p></th></tr>' +
    '<tr><td rowspan="2"><p>오전</p></td><td><p>회의</p><ul><li><p>안건</p></li></ul></td></tr>' +
    '<tr><td><img data-kasl-file="f_101"></td></tr></tbody></table>' +
    '<img data-kasl-file="f_102">' +
    '<div data-kasl-video="youtube" data-video-id="dQw4w9WgXcQ" data-title="행사 안내" data-sound="speech" ' +
    'data-captions="true" data-description="in-audio">대본 한 줄</div>';
  const IMAGES = [
    { fileId: 'f_101', altState: 'DECORATIVE', alt: '', longDescription: '' },
    { fileId: 'f_102', altState: 'DESCRIBED', alt: '행사장 전경', longDescription: '이미지 내용' },
  ];

  test('저장본 → 불러오기 → 저장본이 글자 하나 바뀌지 않는다', async ({ page }) => {
    await openEditor(page);
    await load(page, RICH, IMAGES);

    const first = await snapshot(page);
    expect(first.html).toBe(RICH);
    expect(first.images).toEqual(IMAGES);
    expect(first.issues).toEqual([]);
    expect(await violations(page)).toEqual([]);

    await load(page, first.html, [...first.images]);
    const second = await snapshot(page);
    expect(second.html).toBe(first.html);
    expect(second.images).toEqual(first.images);
  });

  test('화면의 "저장본을 다시 불러오기"로도 같은 저장본이 나온다', async ({ page }) => {
    await openEditor(page);
    await load(page, RICH, IMAGES);

    await page.getByRole('button', { name: '저장본 만들기' }).click();
    await expect(page.getByTestId('allowlist')).toHaveText('허용 목록 검사: 통과');
    await page.getByRole('button', { name: '저장본을 다시 불러오기' }).click();
    await page.getByRole('button', { name: '저장본 만들기' }).click();

    await expect(page.getByTestId('saved-html')).toHaveText(RICH);
  });

  test('더러운 HTML을 불러와도 저장본은 허용 목록 안에 있다', async ({ page }) => {
    await openEditor(page);

    await load(
      page,
      '<h1 style="color:red" id="a" class="b">제목</h1><script>alert(1)</script>' +
        '<p onclick="x()" style="margin:0">글<u>밑줄</u><font color="red">색</font>' +
        '<a href="javascript:alert(1)">나쁜 링크</a><a href="ftp://example.org/a">옛 링크</a></p>' +
        '<ol type="a" start="x"><li>항목</li></ol><iframe src="https://evil.example"></iframe>' +
        '<div class="box"><p>상자 안</p></div><table><tr><td><table><tr><td>안쪽</td></tr></table></td></tr></table>',
    );

    const html = await savedHtml(page);
    expect(html).not.toMatch(
      /style=|class=|id=|onclick|script|iframe|<u>|<font|javascript:|ftp:|type=/,
    );
    for (const text of ['제목', '밑줄', '색', '나쁜 링크', '옛 링크', '항목', '상자 안', '안쪽']) {
      expect(html).toContain(text);
    }
    const known = (await violations(page)).filter((item) => !/^table without/.test(item));
    expect(known).toEqual([]);
  });

  test('끝의 빈 문단은 저장본에서 뗀다. 빈 본문은 빈 글이다', async ({ page }) => {
    await openEditor(page, '?empty');

    expect(await savedHtml(page)).toBe('');

    await enterEditor(page, '?empty');
    await makeTable(page, '표');
    expect(await savedHtml(page)).toMatch(/<\/table>$/);
  });

  test('본문이 바뀌면 바깥에 알린다 (onChange)', async ({ page }) => {
    await enterEditor(page);

    await page.keyboard.type('가');

    await expect(page.getByTestId('changes')).not.toHaveText('바뀐 횟수 0');
  });
});

test.describe('직접 확인할 내용', () => {
  test('저장 전 검사와 한 구역에 있고, 자동 검사의 한계는 제목 옆 (?)로 알리며, 자동으로 못 잡는 일곱 가지는 키보드로 펼치면 보인다', async ({
    page,
  }) => {
    await openEditor(page);
    const checks = page.locator('[data-kasl-manual-checks]');
    // 검사 목록 바로 아래에 있고 검사 항목과 섞이지 않는다
    await expect(page.locator('[data-kasl-issues] + [data-kasl-manual-checks]')).toHaveCount(1);
    const section = page.getByRole('region', {
      name: '저장 전 검사: 문제가 없습니다',
      exact: true,
    });
    await expect(section.locator('[data-kasl-manual-checks]')).toHaveCount(1);
    const limit = section.getByText('자동 검사로 웹 접근성 문제를 모두 찾지는 못합니다.');
    await expect(limit).toBeHidden();
    const help = section.getByRole('button', { name: '저장 전 검사 도움말' });
    await help.focus();
    await page.keyboard.press('Enter');
    await expect(help).toHaveAttribute('aria-expanded', 'true');
    await expect(limit).toBeVisible();
    await page.keyboard.press('Tab');
    await expect(checks.locator('summary')).toBeFocused();
    const first = checks.locator('[data-kasl-manual-check]').first();
    await expect(first).toBeHidden();

    const summary = checks.locator('summary');
    await expect(summary).toHaveText('웹 접근성을 위해 직접 확인할 내용 (7가지)');
    await summary.focus();
    await page.keyboard.press('Enter');
    await expect(checks.getByRole('listitem')).toHaveCount(7);
    await expect(checks).toContainText('"오른쪽 표", "빨간 글씨"');
    await page.keyboard.press('Enter');
    await expect(first).toBeHidden();
  });

  test('항목의 (?)를 키보드로 펼치고 닫으면 지침의 버전과 이름, 자세한 설명이 버튼 아래에 보인다', async ({
    page,
  }) => {
    await openEditor(page);
    const checks = page.locator('[data-kasl-manual-checks]');
    await checks.locator('summary').focus();
    await page.keyboard.press('Enter');
    await page.keyboard.press('Tab');
    const button = checks.getByRole('button', { name: '이미지 설명의 뜻 도움말' });
    await expect(button).toBeFocused();
    const criterion = checks.getByText(
      '한국형 웹 콘텐츠 접근성 지침(KWCAG) 2.2의 5.1.1 적절한 대체 텍스트 제공',
    );
    await expect(criterion).toBeHidden();

    await page.keyboard.press('Enter');
    await expect(button).toHaveAttribute('aria-expanded', 'true');
    await expect(button).toBeFocused();
    await expect(criterion).toBeVisible();
    await expect(checks.getByText('시청 앞 광장에서 시민 30여 명이')).toBeVisible();

    await page.keyboard.press('Space');
    await expect(button).toHaveAttribute('aria-expanded', 'false');
    await expect(criterion).toBeHidden();
  });

  for (const theme of ['light', 'dark'] as const) {
    test(`axe ${theme} 테마: 설명을 모두 펼친 목록은 위반이 없고 320px 폭에서도 넘치지 않는다`, async ({
      page,
    }) => {
      await openEditor(page, '', theme);
      const checks = page.locator('[data-kasl-manual-checks]');
      await checks.locator('summary').click();
      const buttons = checks.getByRole('button');
      await expect(buttons).toHaveCount(7);
      for (const button of await buttons.all()) await button.click();
      await expect(checks.getByText('확인하는 이유')).toHaveCount(7);
      await expect(checks.getByText('확인하는 이유').last()).toBeVisible();
      await expectNoViolations(page);

      await page.setViewportSize({ width: 320, height: 800 });
      expect(
        await checks.evaluate((root) =>
          [root, ...root.querySelectorAll('*')]
            .filter((element) => element.getBoundingClientRect().right > window.innerWidth)
            .map((element) => element.outerHTML.slice(0, 80)),
        ),
      ).toEqual([]);
    });
  }
});

test.describe('접근성 트리와 axe', () => {
  const STRUCTURE =
    '<h2>사업 안내</h2><h3>일정</h3><p>문단 <a href="https://example.org/">신청 안내</a></p>' +
    '<ul><li><p>하나</p></li><li><p>둘</p></li></ul><ol><li><p>첫째</p></li></ol>' +
    '<table><caption><span data-kasl-table-title="">분기별 예산</span></caption><tbody>' +
    '<tr><th><p>항목</p></th><th><p>1분기</p></th></tr>' +
    '<tr><td><p>인건비</p></td><td><p>120</p></td></tr></tbody></table>' +
    '<img data-kasl-file="f_101"><img data-kasl-missing-image="" alt="조직도">';

  test('편집 영역의 구조가 접근성 트리에 그대로 나온다: 제목 단계, 목록, 표, 열 제목', async ({
    page,
  }) => {
    await openEditor(page);
    await load(page, STRUCTURE, [
      { fileId: 'f_101', altState: 'DESCRIBED', alt: '총회 포스터', longDescription: '' },
    ]);

    await expect(editorArea(page)).toMatchAriaSnapshot(`
      - textbox "본문":
        - heading "사업 안내" [level=2]
        - heading "일정" [level=3]
        - paragraph:
          - text: 문단
          - link "신청 안내":
            - /url: https://example.org/
        - list:
          - listitem:
            - paragraph: 하나
          - listitem:
            - paragraph: 둘
        - list:
          - listitem:
            - paragraph: 첫째
        - table "분기별 예산":
          - caption: 분기별 예산
          - rowgroup:
            - row "항목 1분기":
              - columnheader "항목":
                - paragraph: 항목
              - columnheader "1분기":
                - paragraph: 1분기
            - row "인건비 120":
              - cell "인건비":
                - paragraph: 인건비
              - cell "120":
                - paragraph: "120"
    `);
    // 이미지는 파일 이름이 아니라 설명으로, 자리 표시는 글로 읽힌다
    await expect(
      editorArea(page).getByRole('img', { name: '이미지, 설명: 총회 포스터' }),
    ).toBeVisible();
    await expect(
      editorArea(page).getByText('붙여 넣지 못한 이미지가 있던 자리입니다(원본 설명: 조직도)'),
    ).toBeVisible();
  });

  for (const theme of ['light', 'dark'] as const) {
    test(`axe ${theme} 테마: 표·이미지·자리 표시·검사 목록이 있는 화면`, async ({ page }) => {
      await openEditor(page, '', theme);
      await load(
        page,
        `${STRUCTURE}<p><span data-kasl-color="#b42318">붉은 글자</span></p><table><tbody><tr><td><p>제목 없는 표</p></td></tr></tbody></table>`,
        [{ fileId: 'f_101', altState: 'REQUESTED', alt: '', longDescription: '' }],
      );
      await expect(page.locator('[data-kasl-issues] li').first()).toBeVisible();
      await expect(editorArea(page).locator('figure img')).toHaveAttribute('src', /^data:/);

      await expectNoViolations(page);
    });

    test(`axe ${theme} 테마: 현재 서식 상자가 보이는 화면`, async ({ page }) => {
      await openEditor(page, '', theme);
      await selectText(page, '본문을');
      await page.keyboard.press('Alt+F9');
      await expect(formatReadout(page)).toBeVisible();

      await expectNoViolations(page);
    });

    // 대화상자가 열린 상태. 페이지 안의 조건(waitForFunction)으로 기다린다
    for (const dialog of [
      { title: '표 추가(오류가 보이는 상태)', tool: 'table', submit: true },
      { title: '이미지 추가', tool: 'image', submit: false },
      { title: '글자 색', tool: 'color', submit: false },
      { title: '링크', tool: 'link', submit: true },
      { title: '단축키 도움말', tool: 'help', submit: false },
    ]) {
      test(`axe ${theme} 테마: 대화상자 ${dialog.title}`, async ({ page }) => {
        const exists = (selector: string) =>
          page.waitForFunction((target) => document.querySelector(target) !== null, selector);
        await openEditor(page, '', theme);
        await selectText(page, '본문을');

        await page.locator(`[data-tool="${dialog.tool}"]`).click();
        await exists('[role="dialog"]');
        if (dialog.submit) {
          await page.locator('[role="dialog"] button[type="submit"]').click();
          await exists('[role="dialog"] [aria-invalid="true"]');
        }

        await expectNoViolations(page);
      });
    }
  }

  test('도구 모음의 버튼은 24×24px 이상이다 (KWCAG 6.1.3)', async ({ page }) => {
    await openEditor(page);

    // 버튼과 콤보박스(문단 모양, 이동 대상), 열린 목록(문단 모양)의 선택지. 닫힌 목록(이동 대상)의 선택지는 그려지지 않아 잴 것이 없다
    await blockTypeBox(page).click();
    await expect(blockTypeList(page)).toBeVisible();
    const targets = page.locator(
      '[data-kasl-toolbar] :is(button, [role="combobox"]), [data-kasl-toolbar] [role="listbox"]:visible [role="option"]',
    );
    expect(await blockTypeList(page).getByRole('option').count()).toBeGreaterThan(0);
    const sizes = await targets.evaluateAll((buttons) =>
      buttons.map((button) => {
        const box = button.getBoundingClientRect();
        return Math.min(box.width, box.height);
      }),
    );

    expect(Math.min(...sizes)).toBeGreaterThanOrEqual(24);
  });
});
