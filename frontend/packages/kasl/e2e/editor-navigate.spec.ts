import { type Page, expect, test } from '@playwright/test';
import {
  activeTool,
  editorArea,
  expectNoViolations,
  focusTool,
  liveRegion,
  load,
  openEditor,
  toolbar,
} from './editor-helpers.ts';

/*
 * 구조 단위 이동(ATAG A.3.4.1)과 본문 찾기(ATAG A.3.5.1). 본문을 채운 뒤에는 키보드만 쓴다.
 * 화면 낭독기가 실제로 어떻게 읽는지는 사람이 확인한다. 여기서는 알림 문구, 커서(선택)의 자리, 보이는 표시를 본다.
 */

const IMAGES = [
  {
    fileId: 'f_101',
    altState: 'DESCRIBED',
    alt: '강당 전경',
    longDescription: '무대 위 현수막에 개회식이라고 적혀 있다',
  },
];

// 제목 둘, 이미지(설명·이미지 내용 글), 표(제목·요약), 동영상(제목·대본), 검사 문제(소제목으로 단계를 건너뜀)
const BODY =
  '<h2>개요</h2>' +
  '<p>개회식은 강당에서 합니다.</p>' +
  '<img data-kasl-file="f_101">' +
  '<h4>일정</h4>' +
  '<table><caption><span data-kasl-table-title="">행사 일정표</span><span data-kasl-table-summary="">개회식부터 폐회식까지</span></caption>' +
  '<tbody><tr><th><p>시간</p></th><th><p>순서</p></th></tr><tr><td><p>10시</p></td><td><p>개회식</p></td></tr></tbody></table>' +
  '<div data-kasl-video="youtube" data-video-id="abcdefghijk" data-title="개회식 영상" data-sound="speech" data-captions="true" data-description="in-audio">사회자: 개회식을 시작하겠습니다.</div>' +
  '<p>끝</p>';

const findBar = (page: Page) => page.getByRole('search', { name: '본문에서 찾기' });
const findInput = (page: Page) => findBar(page).getByRole('textbox', { name: '찾을 글' });
const findStatus = (page: Page) => findBar(page).locator('[data-kasl-find-status]');
const moveTarget = (page: Page) => toolbar(page).getByRole('combobox', { name: '이동 대상' });
const navMark = (page: Page) => editorArea(page).locator('.kasl-nav-current');

/** 지금 선택: 고른 노드의 이름, 또는 선택한 글 */
const selection = (page: Page) =>
  page.evaluate(() => {
    const { state } = window.__pm();
    const { from, to, node } = state.selection;
    return {
      node: node?.type.name ?? null,
      text: (
        document.querySelector('.kasl-editor-content') as unknown as {
          editor: { state: { doc: { textBetween: (a: number, b: number) => string } } };
        }
      ).editor.state.doc.textBetween(from, to),
    };
  });

/** 처음 들어올 때 한 번 알리는 사용법 */
const ENTER_HELP =
  '편집 영역입니다. 도구 모음은 Alt+F10, 나가려면 Esc 뒤 Tab, 현재 서식 읽기는 Alt+F9, 단축키 도움말은 Alt+0입니다.';

/**
 * 본문을 채우고, 제목 칸에서 Tab으로 편집 영역에 들어가 Ctrl+Home으로 본문 처음에 커서를 둔다.
 * 들어올 때의 사용법 알림이 나간 뒤에 돌려준다. 에디터는 잠깐(수십 ms) 사이의 알림을 한 문장으로 모으므로, 사람이 들어와
 * 사용법을 들은 뒤 이동하는 순서를 지키지 않으면 사용법과 이동 알림이 한 문장으로 붙는다(사람은 그만큼 빨리 누르지 않는다)
 */
async function enterAtStart(page: Page): Promise<void> {
  await openEditor(page);
  await load(page, BODY, IMAGES);
  await page.getByLabel('제목', { exact: true }).focus();
  await page.keyboard.press('Tab');
  await page.keyboard.press('Tab');
  await expect(editorArea(page)).toBeFocused();
  await expect(liveRegion(page)).toHaveText(ENTER_HELP);
  await page.keyboard.press('ControlOrMeta+Home');
}

test.describe('구조 단위 이동 (ATAG A.3.4.1)', () => {
  test('Alt+PageDown·Alt+PageUp으로 제목 사이를 옮기고 한 번 알린다. 더 없으면 그렇다고 알린다', async ({
    page,
  }) => {
    await enterAtStart(page);

    // 첫 제목 안의 커서는 지나온 자리가 아니다: 다음은 둘째 제목
    await page.keyboard.press('Alt+PageDown');
    await expect(liveRegion(page)).toHaveText('소제목: 일정으로 이동했습니다.');
    await expect(editorArea(page)).toBeFocused();
    await expect(navMark(page)).toHaveText('일정');
    await expect(navMark(page)).toHaveJSProperty('tagName', 'H4');

    await page.keyboard.press('Alt+PageDown');
    await expect(liveRegion(page)).toHaveText('다음 제목이 없습니다.');

    await page.keyboard.press('Alt+PageUp');
    await expect(liveRegion(page)).toHaveText('대제목: 개요로 이동했습니다.');
    await expect(navMark(page)).toHaveText('개요');
    // 커서는 그 제목 안에 있고 이어 쓸 수 있다. 커서를 옮기면 칠한 표시는 사라진다
    await page.keyboard.press('End');
    await page.keyboard.type('와 목적');
    await expect(editorArea(page).getByRole('heading', { level: 2 })).toHaveText('개요와 목적');
    await expect(navMark(page)).toHaveCount(0);

    await page.keyboard.press('Alt+PageUp');
    await expect(liveRegion(page)).toHaveText('이전 제목이 없습니다.');
  });

  test('Alt+Shift+PageDown으로 이동 대상을 바꿔 표·이미지·검사 문제로 옮긴다', async ({ page }) => {
    await enterAtStart(page);

    await page.keyboard.press('Alt+Shift+PageDown');
    await expect(liveRegion(page)).toContainText('이동 대상: 표.');
    await expect(moveTarget(page)).toContainText('표');
    await expect(toolbar(page).getByRole('button', { name: '다음 표로' })).toBeVisible();
    await page.keyboard.press('Alt+PageDown');
    await expect(liveRegion(page)).toHaveText('표: 행사 일정표로 이동했습니다.');
    await expect(navMark(page)).toHaveJSProperty('tagName', 'TABLE');
    expect((await selection(page)).node).toBeNull();

    await page.keyboard.press('Alt+Shift+PageDown');
    await expect(liveRegion(page)).toContainText('이동 대상: 이미지.');
    // 이미지는 표보다 앞에 있다
    await page.keyboard.press('Alt+PageDown');
    await expect(liveRegion(page)).toHaveText('다음 이미지가 없습니다.');
    await page.keyboard.press('Alt+PageUp');
    await expect(liveRegion(page)).toHaveText('이미지로 이동했습니다. 설명: 강당 전경');
    expect((await selection(page)).node).toBe('kaslImage');

    await page.keyboard.press('Alt+Shift+PageDown');
    await expect(liveRegion(page)).toContainText('이동 대상: 검사 문제.');
    await page.keyboard.press('Alt+PageDown');
    await expect(liveRegion(page)).toHaveText(
      '검사 문제로 이동했습니다. 경고: 제목 단계를 건너뛰었습니다: 대제목 다음에 소제목 ("일정")',
    );
    await page.keyboard.press('Alt+PageDown');
    await expect(liveRegion(page)).toHaveText('다음 검사 문제가 없습니다.');

    // 거꾸로 돌면 제목으로 돌아온다
    await page.keyboard.press('Alt+Shift+PageUp');
    await expect(liveRegion(page)).toContainText('이동 대상: 이미지.');
    await page.keyboard.press('Alt+Shift+PageUp');
    await expect(liveRegion(page)).toContainText('이동 대상: 표.');
    await page.keyboard.press('Alt+Shift+PageUp');
    await expect(liveRegion(page)).toContainText('이동 대상: 제목.');
  });

  test('도구 모음의 "이동" 묶음: 이동 대상 콤보박스와 이전·다음 버튼을 키보드로 쓴다', async ({
    page,
  }) => {
    await enterAtStart(page);

    await expect(toolbar(page).getByRole('group', { name: '이동', exact: true })).toBeVisible();
    // 이동 대상을 콤보박스에서 고른다(Enter로 열고 ↓로 옮겨 Enter). 초점은 도구 모음에 남는다
    await focusTool(page, 'moveTarget');
    await page.keyboard.press('Enter');
    await expect(moveTarget(page)).toHaveAttribute('aria-expanded', 'true');
    await page.keyboard.press('ArrowDown');
    await page.keyboard.press('Enter');
    await expect(liveRegion(page)).toContainText('이동 대상: 표.');
    expect(await activeTool(page)).toBe('moveTarget');

    // 바로 옆의 [이전 표로]·[다음 표로]. 이름과 툴팁에 단축키가 있다
    await page.keyboard.press('ArrowRight');
    await page.keyboard.press('ArrowRight');
    expect(await activeTool(page)).toBe('moveNext');
    const next = toolbar(page).getByRole('button', { name: '다음 표로' });
    await expect(next).toHaveAttribute('aria-keyshortcuts', 'Alt+PageDown');
    await expect(page.getByRole('tooltip', { name: '다음 표로 (Alt+PageDown)' })).toBeVisible();
    await page.keyboard.press('Enter');
    await expect(liveRegion(page)).toHaveText('표: 행사 일정표로 이동했습니다.');
    // 도구 모음에 남아 이어 누를 수 있고, 칠한 표시로 어디인지 보인다
    expect(await activeTool(page)).toBe('moveNext');
    await expect(navMark(page)).toBeVisible();
    await page.keyboard.press('Enter');
    await expect(liveRegion(page)).toHaveText('다음 표가 없습니다.');

    // Esc로 편집 영역에 돌아가면 커서는 표 안에 있다
    await page.keyboard.press('Escape');
    await expect(editorArea(page)).toBeFocused();
    expect((await selection(page)).node).toBeNull();
    expect(
      await page.evaluate(() => {
        const node = window.getSelection()?.anchorNode ?? null;
        const element = node instanceof Element ? node : (node?.parentElement ?? null);
        return element?.closest('table') !== null;
      }),
    ).toBe(true);
  });

  test('단축키 도움말에 이동과 찾기의 키가 있다', async ({ page }) => {
    await enterAtStart(page);
    await page.keyboard.press('Alt+0');
    const dialog = page.getByRole('dialog', { name: '편집기 단축키' });
    await expect(dialog).toBeVisible();
    for (const key of [
      'Alt+PageDown',
      'Alt+PageUp',
      'Alt+Shift+PageDown',
      'Alt+Shift+PageUp',
      'Alt+Shift+F',
    ]) {
      await expect(
        dialog.locator('kbd', { hasText: new RegExp(`^${key.replaceAll('+', '\\+')}$`) }),
      ).toHaveCount(1);
    }
    await expect(dialog).toContainText('Ctrl+F는 브라우저의 찾기입니다');
  });
});

test.describe('본문 찾기 (ATAG A.3.5.1)', () => {
  test('Alt+Shift+F로 열고, 이미지 설명에서 찾으면 그 이미지를 고르고 알린다', async ({ page }) => {
    await enterAtStart(page);

    await page.keyboard.press('Alt+Shift+F');
    await expect(findInput(page)).toBeFocused();
    // Alt+Shift+F의 글자가 칸이나 본문에 들어가지 않는다
    await expect(findInput(page)).toHaveValue('');

    await page.keyboard.type('강당 전경');
    // 찾은 수는 입력을 멈추면 한 번 알린다
    await expect(liveRegion(page)).toHaveText('찾은 곳 1개');
    await expect(findStatus(page)).toHaveText('찾은 곳 1개');

    await page.keyboard.press('Enter');
    await expect(findStatus(page)).toHaveText('1/1, 이미지 설명에서 찾음');
    await expect(liveRegion(page)).toHaveText('1/1. 이미지 설명에서 찾음: 강당 전경');
    expect((await selection(page)).node).toBe('kaslImage');
    // 초점은 찾기 칸에 남아 이어 찾을 수 있다
    await expect(findInput(page)).toBeFocused();
  });

  test('본문 글과 대체 텍스트를 차례로 옮겨 가며 "3/7"처럼 보인다. 끝을 넘으면 처음으로, Esc는 찾은 자리로 돌아간다', async ({
    page,
  }) => {
    await enterAtStart(page);
    await page.keyboard.press('Alt+Shift+F');
    await page.keyboard.type('개회식');
    await expect(liveRegion(page)).toHaveText('찾은 곳 6개');

    const expected = [
      ['1/6, 본문에서 찾음', null],
      ['2/6, 이미지 내용 글에서 찾음', 'kaslImage'],
      ['3/6, 표 요약에서 찾음', null],
      ['4/6, 본문에서 찾음', null],
      ['5/6, 동영상 제목에서 찾음', 'kaslVideo'],
      ['6/6, 동영상 대본에서 찾음', 'kaslVideo'],
    ] as const;
    for (const [status, node] of expected) {
      await page.keyboard.press('Enter');
      await expect(findStatus(page)).toHaveText(status);
      expect((await selection(page)).node).toBe(node);
    }
    // 본문 글은 찾은 글자를 선택하고 칠해 보인다(색만이 아니라 테두리)
    await page.keyboard.press('Shift+Enter');
    await page.keyboard.press('Shift+Enter');
    await expect(findStatus(page)).toHaveText('4/6, 본문에서 찾음');
    expect((await selection(page)).text).toBe('개회식');
    await expect(navMark(page)).toHaveText('개회식');
    await expect(navMark(page)).toHaveCSS('outline-style', 'solid');
    await expect(liveRegion(page)).toContainText('4/6.');
    await expect(liveRegion(page)).toContainText('개회식');

    // 끝을 넘으면 처음으로 돌아가고 그렇다고 알린다
    await page.keyboard.press('Enter');
    await page.keyboard.press('Enter');
    await page.keyboard.press('Enter');
    await expect(findStatus(page)).toHaveText('1/6, 본문에서 찾음');
    await expect(liveRegion(page)).toContainText('끝까지 찾아 처음부터 다시 찾았습니다.');

    // Esc: 찾기 칸을 닫고 찾은 자리(선택)로 편집 영역에 돌아간다. 이어 치면 찾은 글을 바꿔 쓴다
    await page.keyboard.press('Escape');
    await expect(findBar(page)).toHaveCount(0);
    await expect(editorArea(page)).toBeFocused();
    await expect(navMark(page)).toHaveCount(0);
    await page.keyboard.type('기념식');
    await expect(editorArea(page).locator('p').first()).toHaveText('기념식은 강당에서 합니다.');
  });

  test('없으면 알리고, 도구 모음의 [본문에서 찾기]로도 연다. Ctrl+F는 가로채지 않는다', async ({
    page,
  }) => {
    await enterAtStart(page);

    // Ctrl+F는 브라우저 찾기로 남긴다: 에디터의 찾기 칸이 열리지 않는다
    await page.keyboard.press('ControlOrMeta+f');
    await expect(findBar(page)).toHaveCount(0);

    await focusTool(page, 'find');
    await expect(toolbar(page).getByRole('button', { name: '본문에서 찾기' })).toHaveAttribute(
      'aria-keyshortcuts',
      'Alt+Shift+F',
    );
    await page.keyboard.press('Enter');
    await expect(findInput(page)).toBeFocused();
    await page.keyboard.type('없는 말');
    await expect(liveRegion(page)).toHaveText('찾은 곳이 없습니다.');
    await page.keyboard.press('Enter');
    await expect(findStatus(page)).toHaveText('찾은 곳이 없습니다.');

    // 닫은 뒤 편집 영역에서 다시 Alt+Shift+F로 연다
    await page.keyboard.press('Escape');
    await expect(editorArea(page)).toBeFocused();
    await page.keyboard.press('Alt+Shift+F');
    await expect(findInput(page)).toBeFocused();
    await page.keyboard.type('일정표');
    await expect(findInput(page)).toHaveValue('일정표');
    await page.keyboard.press('Enter');
    await expect(findStatus(page)).toHaveText('1/1, 표 제목에서 찾음');
    await expect(navMark(page)).toHaveJSProperty('tagName', 'TABLE');

    // 닫기 버튼(찾을 글 → 이전 → 다음 → 닫기, Tab으로 가서 Enter)
    for (let step = 0; step < 3; step += 1) await page.keyboard.press('Tab');
    await expect(findBar(page).getByRole('button', { name: '본문에서 찾기 닫기' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(findBar(page)).toHaveCount(0);
    await expect(editorArea(page)).toBeFocused();
  });

  for (const theme of ['light', 'dark'] as const) {
    test(`axe ${theme} 테마: 찾기 칸이 열려 찾은 곳을 칠한 화면`, async ({ page }) => {
      await openEditor(page, '', theme);
      // 제목 단계를 건너뛰지 않은 본문(axe의 heading-order는 이 검사의 대상이 아니다)
      await load(page, BODY.replace('<h4>일정</h4>', '<h3>일정</h3>'), IMAGES);
      await page.getByLabel('제목', { exact: true }).focus();
      await page.keyboard.press('Tab');
      await page.keyboard.press('Tab');
      await page.keyboard.press('Alt+Shift+F');
      await page.keyboard.type('개회식');
      await page.keyboard.press('Enter');
      await expect(findStatus(page)).toHaveText('1/6, 본문에서 찾음');
      await expect(navMark(page)).toBeVisible();

      await expectNoViolations(page);
    });
  }
});
