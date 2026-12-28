import { type Locator, type Page, expect } from '@playwright/test';

export type Theme = 'light' | 'dark';

/** 본문 에디터의 편집 영역 */
export const editorArea = (page: Page): Locator => page.getByRole('textbox', { name: '본문' });
export const toolbar = (page: Page): Locator =>
  page.getByRole('toolbar', { name: '본문 서식 도구' });
/** 화면 낭독기 알림 영역 (`announce`) */
export const liveRegion = (page: Page): Locator => page.locator('[data-kasl-live] [role="status"]');
/** 도구 모음 아래에 보이는 "현재 서식 읽기" 결과 */
export const formatReadout = (page: Page): Locator => page.locator('[data-kasl-format-readout]');

/**
 * 에디터 번들(지연 로딩)의 요청을 붙잡아 둔다. 화면을 열기 전에 부른다. E2E가 보는 개발 모드 번들은 에디터를 묶음
 * (`assets/EditorImpl-<해시>.js`)으로 보낸다. 돌려준 함수가 붙잡은 요청을 놓아 준다. 붙잡은 요청이 없으면 실패한다: 주소 모양이
 * 바뀌어 아무것도 붙잡지 못한 채 "불러오기 전" 테스트가 통과하는 일이 없게 한다
 */
export async function holdEditorBundle(page: Page): Promise<() => Promise<void>> {
  let release = (): void => undefined;
  const held = new Promise<void>((resolve) => {
    release = resolve;
  });
  let caught = 0;
  await page.route(/\/EditorImpl-[\w-]+\.js(?:\?|$)/, async (route) => {
    caught += 1;
    await held;
    await route.continue();
  });
  return async () => {
    await expect.poll(() => caught, { message: '붙잡은 에디터 번들 요청' }).toBeGreaterThan(0);
    release();
  };
}

/** 에디터 견본 화면을 연다. 에디터 번들을 불러와 편집 영역이 보일 때까지 기다린다 */
export async function openEditor(page: Page, query = '', theme: Theme = 'light'): Promise<void> {
  await page.addInitScript((choice) => {
    window.localStorage.setItem('kasl-admin-theme', choice);
    window.__pm = () =>
      (document.querySelector('.kasl-editor-content') as unknown as { editor: TiptapLike }).editor;
  }, theme);
  await page.goto(`/editor${query}`);
  await expect(editorArea(page)).toBeVisible();
  await page.waitForFunction(
    () => window.__kasl?.handle !== undefined && window.__kasl.handle !== null,
  );
}

/**
 * 제목 칸에서 Tab 두 번으로 편집 영역에 들어간다(마우스 없음). 커서는 본문 끝에 둔다.
 * 들어올 때의 사용법 알림이 나간 뒤에 돌려준다: 에디터는 잠깐 사이의 알림을 한 문장으로 모으므로, 기다리지 않으면 느린 때에
 * 다음 동작의 알림 앞에 사용법이 붙는다
 */
export async function enterEditor(page: Page, query = ''): Promise<void> {
  await openEditor(page, query);
  await page.getByLabel('제목', { exact: true }).focus();
  await page.keyboard.press('Tab'); // 도구 모음(탭 정지 하나)
  await page.keyboard.press('Tab'); // 편집 영역
  await expect(editorArea(page)).toBeFocused();
  await expect(liveRegion(page)).toContainText('Alt+F10');
  await caretToEnd(page);
}

/** 테스트가 쓰는 만큼만 적은 Tiptap 에디터의 모양 */
export interface TiptapLike {
  commands: {
    /** 저장본 HTML이나 문서 구조(JSON) */
    setContent: (content: unknown) => boolean;
    focus: (position?: 'start' | 'end' | number) => boolean;
    setTextSelection: (range: number | { from: number; to: number }) => boolean;
    setNodeSelection: (pos: number) => boolean;
    insertContent: (content: unknown) => boolean;
    selectAll: () => boolean;
  };
  state: {
    selection: { from: number; to: number; node?: { type: { name: string } } };
    doc: {
      textContent: string;
      content: { size: number };
      descendants: (
        visit: (
          node: { isText: boolean; text?: string; type: { name: string } },
          pos: number,
        ) => void,
      ) => void;
    };
  };
  getHTML: () => string;
}

declare global {
  interface Window {
    /** 편집 영역 안의 Tiptap 에디터. 본문 채우기, 선택 옮기기처럼 시나리오의 준비 단계에 쓴다 */
    __pm: () => TiptapLike;
  }
}

export async function caretToEnd(page: Page): Promise<void> {
  // Tiptap의 focus 명령은 다음 화면 갱신 때 초점을 옮긴다. 그 뒤에 이어 가야 초점을 도로 빼앗기지 않는다
  await page.evaluate(async () => {
    window.__pm().commands.focus('end');
    await new Promise((resolve) => requestAnimationFrame(() => requestAnimationFrame(resolve)));
  });
  await expect(editorArea(page)).toBeFocused();
}

/** 본문에서 글자를 찾아 선택한다 */
export async function selectText(page: Page, text: string): Promise<void> {
  const found = await page.evaluate((needle) => {
    const editor = window.__pm();
    const ranges: { from: number; to: number }[] = [];
    editor.state.doc.descendants((node, pos) => {
      const index = node.isText ? (node.text ?? '').indexOf(needle) : -1;
      if (index >= 0) ranges.push({ from: pos + index, to: pos + index + needle.length });
    });
    const [range] = ranges;
    if (range === undefined) return false;
    (document.querySelector('.kasl-editor-content') as HTMLElement).focus();
    return editor.commands.setTextSelection(range);
  }, text);
  expect(found).toBe(true);
}

export const activeTool = (page: Page): Promise<string | null> =>
  page.evaluate(() => (document.activeElement as HTMLElement | null)?.dataset['tool'] ?? null);

/** Alt+F10으로 도구 모음에 가서 화살표 키만으로 도구를 찾아 초점을 둔다(누르지 않는다) */
export async function focusTool(page: Page, id: string): Promise<void> {
  await page.keyboard.press('Alt+F10');
  await page.keyboard.press('Home');
  for (let step = 0; step < 40 && (await activeTool(page)) !== id; step += 1) {
    await page.keyboard.press('ArrowRight');
  }
  expect(await activeTool(page)).toBe(id);
}

/** Alt+F10으로 도구 모음에 가서 화살표 키만으로 버튼을 찾아 누른다 */
export async function pressTool(page: Page, id: string, key: 'Enter' | 'Space' = 'Enter') {
  await focusTool(page, id);
  await page.keyboard.press(key);
}

/** 도구 모음의 "문단 모양" 콤보박스 */
export const blockTypeBox = (page: Page): Locator =>
  toolbar(page).getByRole('combobox', { name: '문단 모양' });
/** 콤보박스에 보이는 지금 값 */
export const blockTypeValue = (page: Page): Locator =>
  blockTypeBox(page).locator('[data-kasl-select-value]');
export const blockTypeList = (page: Page): Locator =>
  page.getByRole('listbox', { name: '문단 모양' });

/** 콤보박스의 활성 선택지(aria-activedescendant)의 글 */
export async function activeOption(page: Page): Promise<string | null> {
  const id = await blockTypeBox(page).getAttribute('aria-activedescendant');
  return id === null ? null : page.locator(`[id="${id}"]`).textContent();
}

/**
 * 키보드만으로 문단 모양을 고른다: Alt+F10 → 콤보박스에서 Enter로 열고 → 화살표로 옮겨 → Enter.
 * 적용하면 초점은 편집 영역으로 돌아온다
 */
export async function chooseBlockType(page: Page, name: string): Promise<void> {
  await pressTool(page, 'blockType');
  await expect(blockTypeBox(page)).toHaveAttribute('aria-expanded', 'true');
  await page.keyboard.press('Home');
  for (let step = 0; step < 4 && (await activeOption(page)) !== name; step += 1) {
    await page.keyboard.press('ArrowDown');
  }
  expect(await activeOption(page)).toBe(name);
  await page.keyboard.press('Enter');
  await expect(editorArea(page)).toBeFocused();
  await expect(blockTypeValue(page)).toHaveText(name);
}

export async function backToEditor(page: Page): Promise<void> {
  await page.keyboard.press('Escape');
  await expect(editorArea(page)).toBeFocused();
}

export const snapshot = (page: Page) => page.evaluate(() => window.__kasl!.handle!.getSnapshot());
export const savedHtml = async (page: Page): Promise<string> => (await snapshot(page)).html;
export const violations = (page: Page): Promise<string[]> =>
  page.evaluate(() => window.__kasl!.checkAllowlist(window.__kasl!.handle!.getSnapshot().html));
export const issues = async (page: Page): Promise<string[]> =>
  (await snapshot(page)).issues.map((issue) => `${issue.level}:${issue.message}`);

/**
 * 화면의 검사 목록이 지금 본문의 검사 결과와 같아질 때까지 기다린다.
 *
 * 에디터는 본문이 바뀌고 0.2초 뒤(`LINT_DELAY`)에 검사 목록을 다시 그린다. 목록이 생기거나 길이가 바뀌면 에디터 아래의
 * 버튼이 밀린다. 본문을 바꾼 직후에 에디터 아래의 버튼을 누르는 테스트는 먼저 이것을 기다린다: 누르는 도중(mousedown과
 * mouseup 사이)에 버튼이 밀리면 click이 버튼에 닿지 않는다. Firefox는 두 이벤트를 따로 처리해서 그 틈에 걸릴 수 있다.
 */
export async function issuesShown(page: Page): Promise<void> {
  await page.waitForFunction(() => {
    const expected = window.__kasl?.handle?.getSnapshot().issues.length;
    return (
      expected !== undefined &&
      document.querySelectorAll('[data-kasl-issues] li').length === expected
    );
  });
}

/** 견본 화면의 에디터를 주어진 본문으로 새로 만든다(불러오기와 같은 경로) */
export async function load(
  page: Page,
  html: string,
  images: { fileId: string; altState: string; alt: string; longDescription: string }[] = [],
): Promise<void> {
  await page.evaluate(
    ([content, list]) => {
      // 지금 편집 영역에 표시를 남겨, 새로 만든 편집 영역과 구분한다
      document.querySelector('.kasl-editor-content')?.setAttribute('data-old', '');
      window.__kasl!.load({ html: content, images: list as never });
    },
    [html, images] as const,
  );
  await expect(page.locator('.kasl-editor-content:not([data-old])')).toBeVisible();
}

/** 새 문단을 만들고 글자를 친다 */
export async function newParagraph(page: Page, text: string): Promise<void> {
  await caretToEnd(page);
  await page.keyboard.press('Enter');
  await page.keyboard.type(text);
}

/** 키보드만으로 3행 3열 표를 만든다. 끝나면 첫 칸에 커서가 있다 */
export async function makeTable(
  page: Page,
  title = '분기별 예산',
  summary = '첫 행은 분기, 첫 열은 항목',
): Promise<void> {
  await pressTool(page, 'table');
  const dialog = page.getByRole('dialog', { name: '표 넣기' });
  await expect(dialog.getByLabel('표 제목')).toBeFocused();
  await page.keyboard.type(title);
  await page.keyboard.press('Tab');
  await page.keyboard.type(summary);
  await page.keyboard.press('Enter');
  await expect(dialog).toBeHidden();
  await expect(editorArea(page)).toBeFocused();
}

/** 1×1 PNG. 올리기 부품이 헤더를 읽으므로 진짜 PNG여야 한다 */
export const PNG_1X1 = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==',
  'base64',
);

export { expectNoViolations } from './axe.ts';
