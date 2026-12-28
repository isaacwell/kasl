import { type CDPSession, type Page, expect, test } from '@playwright/test';
import {
  backToEditor,
  caretToEnd,
  chooseBlockType,
  editorArea,
  enterEditor,
  load,
  makeTable,
  newParagraph,
  savedHtml,
  pressTool,
} from './editor-helpers.ts';

/*
 * 한글 입력기의 조합을 Chromium DevTools 프로토콜(Input.imeSetComposition)로 흉내 낸다.
 * 실제 입력기(Windows 한글 입력기, macOS 두벌식, 모바일 자판)와 같지는 않다.
 * 실제 자판처럼 낱자마다 keydown(keyCode 229)을 조합보다 먼저 보낸다. 에디터가 조합 전에 커서를 옮기는 자리가 keydown이다.
 * compositionstart·update·end와 beforeinput(insertCompositionText)이 실제 경로로 일어나는 것까지만 확인한다.
 * 실제 입력기로는 사람이 확인한다(`docs/editor-manual-check.md` "한글 입력").
 */
test.skip(({ browserName }) => browserName !== 'chromium', 'CDP가 있는 Chromium에서만 실행합니다');

const SYLLABLES: Record<string, string[]> = {
  한: ['ㅎ', '하', '한'],
  글: ['ㄱ', '그', '글'],
  입: ['ㅇ', '이', '입'],
  력: ['ㄹ', '려', '력'],
  표: ['ㅍ', '표'],
  색: ['ㅅ', '새', '색'],
};

async function composeSteps(cdp: CDPSession, syllable: string): Promise<void> {
  for (const step of SYLLABLES[syllable] ?? []) {
    // 입력기가 가져간 글쇠. 어느 글쇠인지는 결과와 관계가 없어 하나로 쓴다
    const key = { code: 'KeyG', windowsVirtualKeyCode: 229 };
    await cdp.send('Input.dispatchKeyEvent', { type: 'rawKeyDown', key: 'Process', ...key });
    await cdp.send('Input.imeSetComposition', {
      text: step,
      selectionStart: step.length,
      selectionEnd: step.length,
    });
    await cdp.send('Input.dispatchKeyEvent', { type: 'keyUp', key: 'Process', ...key });
  }
}

async function compose(cdp: CDPSession, word: string): Promise<void> {
  for (const syllable of word) {
    await composeSteps(cdp, syllable);
    // 다음 글자를 치면 앞 글자가 확정된다
    await cdp.send('Input.insertText', { text: syllable });
  }
}

async function setup(page: Page, query = ''): Promise<CDPSession> {
  await enterEditor(page, query);
  const cdp = await page.context().newCDPSession(page);
  await page.evaluate(() => {
    const log: string[] = [];
    Object.assign(window, { kaslIme: log });
    for (const type of ['compositionstart', 'compositionend']) {
      document.querySelector('.kasl-editor-content')?.addEventListener(type, () => log.push(type));
    }
  });
  return cdp;
}

test('문단: 조합 중 글자가 겹치거나 빠지지 않고, 조합 직후 Enter에도 마지막 글자가 남는다', async ({
  page,
}) => {
  const cdp = await setup(page);
  await page.keyboard.press('Enter');

  await compose(cdp, '한글입력');
  await page.keyboard.press('Enter');
  await compose(cdp, '한글');

  expect(await savedHtml(page)).toContain('<p>한글입력</p><p>한글</p>');
  const log = await page.evaluate(() => (window as unknown as { kaslIme: string[] }).kaslIme);
  expect(log.filter((type) => type === 'compositionstart')).toHaveLength(6);
  expect(log.filter((type) => type === 'compositionend')).toHaveLength(6);
});

test('조합이 끝나지 않은 상태에서 Enter를 눌러도 글자가 남는다', async ({ page }) => {
  const cdp = await setup(page);
  await page.keyboard.press('Enter');
  await compose(cdp, '한');

  await composeSteps(cdp, '글');
  // 실제 입력기는 Enter 때 조합을 확정한 뒤 줄을 바꾼다
  await cdp.send('Input.insertText', { text: '글' });
  await page.keyboard.press('Enter');
  await page.keyboard.type('abc');

  expect(await savedHtml(page)).toContain('<p>한글</p><p>abc</p>');
});

test('조합 중의 Esc는 나가기 키로 세지 않는다(다음 Tab이 편집 영역을 나가지 않는다)', async ({
  page,
}) => {
  const cdp = await setup(page);
  await makeTable(page, '표');

  await composeSteps(cdp, '한');
  // 조합 중에 누른 Esc는 입력기의 것이다(조합 취소)
  await cdp.send('Input.dispatchKeyEvent', {
    type: 'rawKeyDown',
    key: 'Escape',
    code: 'Escape',
    windowsVirtualKeyCode: 229,
  });
  await cdp.send('Input.insertText', { text: '한' });
  await page.keyboard.press('Tab');
  await page.keyboard.type('a');

  await expect(editorArea(page)).toBeFocused();
  expect(await savedHtml(page)).toContain('<th><p>한</p></th><th><p>a</p></th>');
});

test('굵게를 켠 직후와 색·언어 범위의 끝에서 조합한다', async ({ page }) => {
  const cdp = await setup(page);
  await page.keyboard.press('Enter');
  await page.keyboard.press('ControlOrMeta+b');
  await compose(cdp, '한글');
  await page.keyboard.press('ControlOrMeta+b');
  await compose(cdp, '입력');
  expect(await savedHtml(page)).toContain('<p><strong>한글</strong>입력</p>');

  await load(
    page,
    '<p>가<span data-kasl-color="#b42318">나</span></p><p><span lang="en">ab</span></p>',
  );
  const next = await page.context().newCDPSession(page);
  await page.evaluate(() => {
    (document.querySelector('.kasl-editor-content') as HTMLElement).focus();
    window.__pm().commands.setTextSelection(3); // 색 범위의 끝
  });
  await compose(next, '색');
  await caretToEnd(page);
  await compose(next, '글');

  const html = await savedHtml(page);
  expect(html).toContain('<span data-kasl-color="#b42318">나색</span>');
  expect(html).toContain('<span lang="en">ab글</span>');
});

test('제목·목록·표의 칸 안에서 조합하고 Tab으로 다음 칸으로 간다', async ({ page }) => {
  const cdp = await setup(page);
  await newParagraph(page, '');
  await chooseBlockType(page, '중제목');
  await compose(cdp, '한글');
  await page.keyboard.press('Enter');
  await pressTool(page, 'bulletList');
  await backToEditor(page);
  await compose(cdp, '입력');
  await page.keyboard.press('Enter');
  await compose(cdp, '한글');
  await page.keyboard.press('Enter');
  await page.keyboard.press('Enter'); // 목록에서 나온다

  await makeTable(page, '표');
  await compose(cdp, '표');
  await page.keyboard.press('Tab');
  await compose(cdp, '색');
  await page.keyboard.press('Tab');
  await compose(cdp, '글');

  const html = await savedHtml(page);
  expect(html).toContain('<h3>한글</h3><ul><li><p>입력</p></li><li><p>한글</p></li></ul>');
  expect(html).toContain('<tr><th><p>표</p></th><th><p>색</p></th><th><p>글</p></th></tr>');
});

test('이미지 바로 뒤의 빈 문단에서 조합한다', async ({ page }) => {
  await enterEditor(page);
  await load(page, '<img data-kasl-file="f_101">', [
    { fileId: 'f_101', altState: 'DECORATIVE', alt: '', longDescription: '' },
  ]);
  const cdp = await page.context().newCDPSession(page);
  await caretToEnd(page);

  await compose(cdp, '한글');

  expect(await savedHtml(page)).toBe('<img data-kasl-file="f_101"><p>한글</p>');
});

for (const { name, html, expected } of [
  {
    name: '본문이 이미지 하나뿐이면 뒤의 빈 문단에',
    html: '<img data-kasl-file="f_101">',
    expected: '<img data-kasl-file="f_101"><p>한글</p>',
  },
  {
    name: '이미지가 이어져 있으면 마지막 이미지 뒤의 문단에',
    html: '<img data-kasl-file="f_101"><img data-kasl-file="f_102">',
    expected: '<img data-kasl-file="f_101"><img data-kasl-file="f_102"><p>한글</p>',
  },
  {
    name: '앞에 문단이 있으면 그 끝에',
    html: '<p>가</p><img data-kasl-file="f_101"><p>나</p>',
    expected: '<p>가한글</p><img data-kasl-file="f_101"><p>나</p>',
  },
]) {
  test(`이미지를 클릭해 고른 채 조합하면 ${name} 겹치거나 빠지지 않고 들어간다`, async ({
    page,
  }) => {
    await enterEditor(page);
    await load(
      page,
      html,
      ['f_101', 'f_102'].map((fileId) => ({
        fileId,
        altState: 'DECORATIVE',
        alt: '',
        longDescription: '',
      })),
    );
    const cdp = await page.context().newCDPSession(page);
    await editorArea(page).locator('.kasl-image img').first().click();
    await expect(editorArea(page).locator('.kasl-image').first()).toHaveClass(/is-selected/);

    await compose(cdp, '한글');

    expect(await savedHtml(page)).toBe(expected);
  });
}

test('이미지 뒤의 빈 문단을 클릭해 조합한다', async ({ page }) => {
  await enterEditor(page);
  await load(page, '<img data-kasl-file="f_101"><p></p>', [
    { fileId: 'f_101', altState: 'DECORATIVE', alt: '', longDescription: '' },
  ]);
  const cdp = await page.context().newCDPSession(page);
  await editorArea(page).locator(':scope > p').click();

  await compose(cdp, '한글');

  expect(await savedHtml(page)).toBe('<img data-kasl-file="f_101"><p>한글</p>');
});

test('이미지를 고른 채 한/영 전환 글쇠를 눌러도 선택이 풀리지 않는다', async ({ page }) => {
  await enterEditor(page);
  await load(page, '<img data-kasl-file="f_101">', [
    { fileId: 'f_101', altState: 'DECORATIVE', alt: '', longDescription: '' },
  ]);
  const cdp = await page.context().newCDPSession(page);
  const image = editorArea(page).locator('.kasl-image');
  await image.locator('img').click();
  await cdp.send('Input.dispatchKeyEvent', {
    type: 'rawKeyDown',
    key: 'HangulMode',
    code: 'Lang1',
    windowsVirtualKeyCode: 229,
  });

  await expect(image).toHaveClass(/is-selected/);
});
