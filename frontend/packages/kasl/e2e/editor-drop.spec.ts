import { type Locator, type Page, expect, test } from '@playwright/test';
import {
  PNG_1X1,
  editorArea,
  enterEditor,
  expectNoViolations,
  liveRegion,
  load,
  openEditor,
  savedHtml,
  selectText,
  toolbar,
} from './editor-helpers.ts';

/*
 * 파일 끌어 놓기. 막지 않으면 브라우저가 놓은 파일을 연다: Chromium은 새 탭, 그 밖의 엔진은 보던 화면이 바뀌어 쓰던 글을 잃는다.
 * OS에서 파일을 끌어오는 동작은 Chromium만 흉내 낼 수 있어(`Input.dispatchDragEvent`) 실제로 열리지 않는지는 Chromium에서 보고,
 * 모든 엔진에서는 이벤트의 기본 동작이 막혔는지를 본다.
 */

interface Dropped {
  name: string;
  type: string;
}

const CAPTURE: Dropped = { name: 'poster-2026.png', type: 'image/png' };
const PDF: Dropped = { name: '계획서.pdf', type: 'application/pdf' };

/** 요소의 한 점에 파일을 끌어 놓고, dragover와 drop의 기본 동작이 막혔는지 돌려준다 */
async function dropFiles(place: Locator, files: readonly Dropped[]) {
  return place.evaluate(
    (element, { list, bytes }) => {
      const transfer = new DataTransfer();
      for (const file of list) {
        transfer.items.add(new File([new Uint8Array(bytes)], file.name, { type: file.type }));
      }
      const box = element.getBoundingClientRect();
      const send = (type: 'dragover' | 'drop') => {
        const event = new DragEvent(type, {
          dataTransfer: transfer,
          bubbles: true,
          cancelable: true,
          clientX: box.left + 5,
          clientY: box.top + box.height / 2,
        });
        // Firefox는 생성자에 준 dataTransfer를 받지 않는다
        if (event.dataTransfer !== transfer) {
          Object.defineProperty(event, 'dataTransfer', { value: transfer });
        }
        element.dispatchEvent(event);
        return event.defaultPrevented;
      };
      return { over: send('dragover'), drop: send('drop') };
    },
    { list: files, bytes: [...PNG_1X1] },
  );
}

const paragraph = (page: Page, text: string) =>
  editorArea(page).locator('p').filter({ hasText: text });
const report = (page: Page) => page.locator('[data-kasl-paste-report]');
const BLOCKED = { over: true, drop: true };

test('이미지 파일을 끌어 놓으면 붙여넣기처럼 업로드 대화상자가 열리고, 놓은 자리에 들어간다', async ({
  page,
}) => {
  await enterEditor(page, '?empty');
  await load(page, '<p>첫 문단</p><p>둘째 문단</p>');

  // 업로드의 진행이 곧이어 같은 자리를 바꾸므로 지나간 알림까지 모아 본다
  const said = await liveRegion(page).evaluateHandle((region) => {
    const texts: string[] = [];
    new MutationObserver(() => texts.push(region.textContent)).observe(region, {
      childList: true,
      characterData: true,
      subtree: true,
    });
    return texts;
  });

  expect(await dropFiles(paragraph(page, '첫 문단'), [CAPTURE])).toEqual(BLOCKED);

  await expect
    .poll(() => said.jsonValue())
    .toContain(
      '끌어 놓은 이미지 파일 1개 중 첫 번째를 업로드합니다. 업로드한 뒤 설명을 입력해 주세요.',
    );
  const dialog = page.getByRole('dialog');
  await expect(dialog.getByText('poster-2026.png, 가로 640px, 세로 360px')).toBeVisible();
  await dialog.getByLabel('대체 텍스트 입력').check();
  await dialog.getByRole('textbox', { name: /^대체 텍스트/ }).fill('정기총회 포스터');
  await dialog.getByRole('button', { name: '추가' }).click();
  await expect(dialog).toHaveCount(0);
  const saved = await savedHtml(page);
  expect(saved.indexOf('<img')).toBeGreaterThan(-1);
  expect(saved.indexOf('<img')).toBeLessThan(saved.indexOf('둘째 문단'));
  expect(saved).toContain('첫 문단');
});

test('이미지가 아닌 파일은 열지도 넣지도 않고, 까닭을 화면과 소리로 알린다', async ({ page }) => {
  await enterEditor(page, '?empty');
  await load(page, '<p>쓰던 글</p>');

  expect(await dropFiles(paragraph(page, '쓰던 글'), [PDF])).toEqual(BLOCKED);

  const reason =
    '이미지가 아닌 파일 1개는 추가하지 않았습니다. 본문에는 이미지 파일만 끌어 놓을 수 있습니다.';
  await expect(liveRegion(page)).toHaveText(reason);
  await expect(report(page)).toContainText(reason);
  await expect(
    report(page).getByRole('heading', { name: '마지막으로 끌어 놓은 결과' }),
  ).toBeVisible();
  await expect(page.getByRole('dialog')).toHaveCount(0);
  expect(await savedHtml(page)).toBe('<p>쓰던 글</p>');
  await expectNoViolations(page);
});

test('이미지와 다른 파일을 함께 놓으면 이미지는 업로드하고 나머지를 넣지 않은 것을 알린다', async ({
  page,
}) => {
  await enterEditor(page, '?empty');

  expect(await dropFiles(editorArea(page), [PDF, CAPTURE])).toEqual(BLOCKED);

  await expect(page.getByRole('dialog').getByText(/^poster-2026\.png, 가로/)).toBeVisible();
  await expect(report(page)).toContainText('이미지가 아닌 파일 1개는 추가하지 않았습니다.');
});

test('이미지를 받지 않는 본문에 문서 파일을 놓으면 파일을 넣을 수 없다고 알린다', async ({
  page,
}) => {
  await enterEditor(page, '?empty&no-images');

  expect(await dropFiles(editorArea(page), [PDF])).toEqual(BLOCKED);

  await expect(liveRegion(page)).toHaveText(
    '파일 1개는 추가하지 않았습니다. 이 본문에는 파일을 포함할 수 없습니다.',
  );
  expect(await savedHtml(page)).toBe('');
});

test('도구 모음과 제목 칸에 놓은 파일도 브라우저가 열지 않는다', async ({ page }) => {
  await openEditor(page);

  expect(await dropFiles(toolbar(page), [CAPTURE])).toEqual(BLOCKED);
  expect(await dropFiles(page.getByLabel('제목', { exact: true }), [PDF])).toEqual(BLOCKED);
  await expect(page.getByRole('dialog')).toHaveCount(0);
});

test('본문의 글자를 끌어 옮기기는 그대로 된다', async ({ page }) => {
  await enterEditor(page, '?empty');
  await load(page, '<p>옮길낱말 앞</p><p>둘째 문단</p>');
  await selectText(page, '옮길낱말');
  const from = await page.evaluate(() => {
    const box = window.getSelection()?.getRangeAt(0).getBoundingClientRect();
    if (box === undefined) throw new Error('고른 글자가 없습니다');
    return { x: box.left + box.width / 2, y: box.top + box.height / 2 };
  });
  const target = await paragraph(page, '둘째 문단').boundingBox();
  if (target === null) throw new Error('둘째 문단이 없습니다');

  await page.mouse.move(from.x, from.y);
  await page.mouse.down();
  await page.mouse.move(from.x + 10, from.y + 5, { steps: 3 });
  await page.mouse.move(target.x + 2, target.y + target.height / 2, { steps: 6 });
  await page.mouse.up();

  await expect.poll(() => savedHtml(page)).toMatch(/<p>\s*앞<\/p><p>옮길낱말둘째 문단<\/p>/);
  await expect(page.getByRole('dialog')).toHaveCount(0);
});

test('실제로 끌어 온 파일도 새 탭이나 보던 화면에 열리지 않는다', async ({ page, browserName }) => {
  test.skip(browserName !== 'chromium', 'OS에서 끌어 온 파일은 Chromium만 흉내 낼 수 있습니다');
  await openEditor(page);
  const cdp = await page.context().newCDPSession(page);
  for (const place of [editorArea(page), toolbar(page), page.getByLabel('제목', { exact: true })]) {
    const box = await place.boundingBox();
    if (box === null) throw new Error('놓을 자리가 없습니다');
    const at = { x: box.x + 30, y: box.y + Math.min(12, box.height / 2) };
    // 브라우저 컨테이너에 늘 있는 파일이다. 내용은 읽지 않는다
    const data = { items: [], files: ['/etc/os-release'], dragOperationsMask: 1 };
    for (const type of ['dragEnter', 'dragOver', 'drop'] as const) {
      await cdp.send('Input.dispatchDragEvent', { type, ...at, data });
    }
  }

  // 편집 영역에 놓은 파일의 까닭이 보이면 놓기가 처리된 것이다
  await expect(report(page)).toContainText('이미지가 아닌 파일 1개는 추가하지 않았습니다.');
  // 막지 않으면 탭이 곧바로 생긴다. 뒤이은 화면 왕복으로 그 틈을 준다
  await openEditor(page);
  expect(page.context().pages()).toHaveLength(1);
});
