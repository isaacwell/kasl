import { readFileSync } from 'node:fs';
import path from 'node:path';
import { type Page, expect, test } from '@playwright/test';
import {
  PNG_1X1,
  type TiptapLike,
  editorArea,
  enterEditor,
  issuesShown,
  expectNoViolations,
  issues,
  liveRegion,
  load,
  openEditor,
  savedHtml,
  snapshot,
  violations,
} from './editor-helpers.ts';

/*
 * 붙여넣기. 견본은 단위 테스트(`test/editor-paste.test.ts`)와 같은 것을 쓴다.
 * 여기서는 브라우저의 paste 이벤트로 넣었을 때 본문에 들어간 결과와 알림을 본다.
 * 견본은 지어낸 글로 만든 문서를 실제 프로그램에서 복사해 받은 클립보드 내용이다(메모장·웹 페이지만 직접 만들었다,
 * `test/fixtures/paste/README.md`). 프로그램이 버전을 바꾸면 사람이 다시 확인한다(`docs/editor-manual-check.md`).
 */

const FIXTURES = path.join(import.meta.dirname, '../test/fixtures/paste');
const fixture = (name: string) => readFileSync(path.join(FIXTURES, name), 'utf8');
const fixtureBytes = (name: string) => [...readFileSync(path.join(FIXTURES, name))];

interface Clip {
  html?: string;
  text?: string;
  files?: { name: string; type: string; bytes: number[] }[];
}

/** 편집 영역에 paste 이벤트를 보낸다. 클립보드 데이터에 text/html, text/plain, 파일을 싣는다 */
async function paste(page: Page, clip: Clip): Promise<void> {
  await page.evaluate((data) => {
    const transfer = new DataTransfer();
    if (data.html !== undefined) transfer.setData('text/html', data.html);
    if (data.text !== undefined) transfer.setData('text/plain', data.text);
    for (const file of data.files ?? []) {
      transfer.items.add(new File([new Uint8Array(file.bytes)], file.name, { type: file.type }));
    }
    let event: Event;
    try {
      event = new ClipboardEvent('paste', {
        clipboardData: transfer,
        bubbles: true,
        cancelable: true,
      });
    } catch {
      event = new Event('paste', { bubbles: true, cancelable: true });
    }
    // Firefox는 생성자에 준 clipboardData를 받지 않는다
    if ((event as ClipboardEvent).clipboardData !== transfer) {
      Object.defineProperty(event, 'clipboardData', { value: transfer });
    }
    document.querySelector('.kasl-editor-content')?.dispatchEvent(event);
  }, clip);
}

/** 편집 영역에 파일을 끌어 놓는다. 브라우저의 기본 동작(파일 열기)이 막혔는지 돌려준다 */
async function dropFile(page: Page, file: { name: string; type: string; bytes: number[] }) {
  return page.evaluate((data) => {
    const area = document.querySelector('.kasl-editor-content');
    if (area === null) throw new Error('편집 영역이 없습니다');
    const transfer = new DataTransfer();
    transfer.items.add(new File([new Uint8Array(data.bytes)], data.name, { type: data.type }));
    const box = area.getBoundingClientRect();
    const event = new DragEvent('drop', {
      dataTransfer: transfer,
      bubbles: true,
      cancelable: true,
      clientX: box.left + 20,
      clientY: box.top + 20,
    });
    if (event.dataTransfer !== transfer) {
      Object.defineProperty(event, 'dataTransfer', { value: transfer });
    }
    area.dispatchEvent(event);
    return event.defaultPrevented;
  }, file);
}

/** 원본 HTML에서 사람이 읽는 글자만 뽑는다(정리 코드와 따로 만든 계산). 공백은 모두 없애고 비교한다 */
const sourceText = (page: Page, raw: string): Promise<string> =>
  page.evaluate((html) => {
    const parsed = new DOMParser().parseFromString(html, 'text/html');
    parsed
      .querySelectorAll('script, style, head, title, xml, svg, iframe, template, noscript')
      .forEach((element) => {
        element.remove();
      });
    parsed.querySelectorAll('[style]').forEach((element) => {
      if (
        /display:\s*none|mso-hide:\s*all|mso-list:\s*Ignore/i.test(
          element.getAttribute('style') ?? '',
        )
      ) {
        element.remove();
      }
    });
    return parsed.body.textContent.replace(/[\s\u200b\ufeff]+/g, '');
  }, raw);

const savedText = async (page: Page): Promise<string> => {
  const html = await savedHtml(page);
  return page.evaluate(
    (value) =>
      new DOMParser().parseFromString(value, 'text/html').body.textContent.replace(/\s+/g, ''),
    html,
  );
};

/** 빈 본문에서 시작해 견본을 붙여 넣고 저장본을 돌려준다 */
async function pasteInto(page: Page, clip: Clip): Promise<string> {
  await enterEditor(page, '?empty');
  await paste(page, clip);
  await expect(liveRegion(page)).toContainText('붙여 넣었습니다.');
  return savedHtml(page);
}

/** 표 제목과 이미지 자리 표시만 빼면 허용 목록 안이어야 한다 */
async function expectOnlyKnownViolations(page: Page): Promise<void> {
  const unexpected = (await violations(page)).filter(
    (item) =>
      !/^table without title$|data-kasl-missing-image|^img without file id$|^attribute <img alt>$/.test(
        item,
      ),
  );
  expect(unexpected).toEqual([]);
}

const pasteReport = (page: Page) => page.locator('[data-kasl-paste-report]');

test.describe('견본 붙여넣기: 글자는 그대로, 구조는 살리고, 결과를 알린다', () => {
  test('워드(데스크톱): 목록·제목·병합 표·색·떠 있는 그림, 결과 문장과 목록', async ({ page }) => {
    const raw = fixture('word-desktop.html');

    const html = await pasteInto(page, { html: raw, text: fixture('word-desktop.txt') });

    expect(await savedText(page)).toBe(await sourceText(page, raw));
    await expectOnlyKnownViolations(page);
    expect(html).not.toMatch(
      /\s(style|class|lang|width|valign|align)=|mso-|<o:p|MsoNormal|file:\/\/|v:shapes/,
    );
    expect(html).toContain('<h2>데모시 문화재단 청년 예술가 지원 사업 공고</h2><h3>사업 개요</h3>');
    expect(html).toContain(
      '<li><p>다음 분야에서 활동한 경력이 있는 사람</p><ul><li><p>시각 예술</p></li><li><p>공연 예술</p></li></ul></li>',
    );
    expect(html).toContain(
      '<ol><li><p>재단 누리집에서 신청서를 내려받습니다.</p></li><li><p>신청서와 활동 증빙을 준비합니다.</p></li>' +
        '<li><p>전자우편으로 제출합니다.</p></li></ol>',
    );
    expect(html).toContain(
      '<span data-kasl-color="#ee0000">제출 마감 뒤에 도착한 신청서는 받지 않습니다.</span>',
    );
    expect(html).toContain(
      '<tr><td rowspan="2"><p>개인</p></td><td><p>활동비</p></td><td><p>300만 원</p></td></tr>',
    );
    expect(html).toContain('<td colspan="2"><p>단체</p></td>');
    expect(html).toContain('<img data-kasl-missing-image="" alt="행사 포스터">');
    expect(html.match(/<table>/g)?.length).toBe(1);

    // 결과를 한 번에 묶어 알리고, 다시 읽을 수 있게 화면에도 남긴다
    await expect(liveRegion(page)).toContainText(
      '워드에서 복사한 내용을 붙여 넣었습니다. 표 1개에 제목이 필요합니다. 표 안에서 Alt+Enter로 입력해 주세요. ' +
        '표 1개의 첫 행을 제목 행으로 지정했습니다. 제목 행이 아니면 해제해 주세요. ' +
        '이미지 1개는 붙여 넣지 못했습니다. 해당 위치에 표시를 남겼으니 이미지를 업로드해 교체해 주세요. ' +
        '제목 단계를 맞췄습니다: 제목 1 → 대제목, 제목 2 → 중제목, 제목 3 → 소제목. 단계가 많아 일부가 소제목으로 합쳐졌습니다. ' +
        '제목처럼 보이는 굵은 문단 1개는 문단으로 추가했습니다. 제목이면 문단 모양에서 제목 단계를 선택해 주세요.',
    );
    await expect(page.getByRole('heading', { name: '마지막 붙여넣기 결과' })).toBeVisible();
    await expect(pasteReport(page).getByRole('listitem')).toHaveCount(5);
    // 이미지 자리와 제목 없는 표가 남아 있으면 저장할 수 없다
    expect((await issues(page)).filter((issue) => issue.startsWith('error:'))).toEqual([
      'error:표 제목이 없습니다.',
      'error:붙여 넣지 못한 이미지 자리가 남아 있습니다. 이미지를 업로드해 교체하거나 삭제해 주세요.',
    ]);
  });

  test('한글 2024: 문단·여백으로 들여쓴 목록·병합 표·그리기 개체·빈 문단. 저장이 막히고 이유가 읽힌다', async ({
    page,
  }) => {
    const raw = fixture('hwp-basic.html');

    const html = await pasteInto(page, { html: raw, text: fixture('hwp-basic.txt') });

    expect(await savedText(page)).toBe(await sourceText(page, raw));
    await expectOnlyKnownViolations(page);
    expect(html).not.toMatch(/\s(style|class|lang|valign|id)=|mso-|<o:p|hwpjson|Hancom|file:\/\//);
    expect(html).not.toMatch(/<h[1-6]/);
    expect(html).toContain(
      '<p>강좌는 모두 <strong>무료</strong>이며, 재료비가 있는 강좌만 <em>따로 안내</em>합니다. 문의는 문화센터 안내 창구로 해 주십시오.</p>',
    );
    expect(html).toContain(
      '<ul><li><p>생활 공예</p><ul><li><p>한지 공예</p></li><li><p>매듭 공예</p></li></ul></li>' +
        '<li><p>디지털 기초</p><ul><li><p>스마트폰 사진 정리</p></li></ul></li></ul>',
    );
    expect(html).toContain(
      '<li><p>신청서를 작성합니다.</p><ol><li><p>연락처는 꼭 적습니다.</p></li></ol></li>',
    );
    expect(html).toContain(
      '<p><strong>강좌 일정표</strong></p><table><caption><span data-kasl-table-title=""></span></caption>',
    );
    expect(html).toContain(
      '<tr><td rowspan="2"><p>공예</p></td><td><p>한지 공예</p></td><td><p>화</p></td><td><p>10:00~12:00</p></td></tr>',
    );
    expect(html).toContain('</table><img data-kasl-missing-image=""><p>자세한 내용은 ');
    expect(html).not.toContain('<p></p>');
    expect(html.endsWith('<p>끝.</p>')).toBe(true);
    for (const part of [
      '한글에서 복사한 내용을 붙여 넣었습니다.',
      '표 1개에 제목이 필요합니다.',
      '이미지 1개는 붙여 넣지 못했습니다.',
      '대비가 낮은 글자 색 1곳을 제거했습니다.',
      '제목처럼 보이는 굵은 문단 4개는 문단으로 추가했습니다.',
    ]) {
      await expect(liveRegion(page)).toContainText(part);
    }

    // 검사 목록은 붙여 넣고 0.2초 뒤(검사 지연)에 그려지며 아래의 버튼을 민다. 목록이 그려진 뒤에 누른다: 누르는 사이에
    // 밀리면 Firefox에서는 click이 버튼에 닿지 않아 오류 문구가 빈 채로 남는다(`issuesShown` 설명)
    await issuesShown(page);
    await page.getByRole('button', { name: '저장본 만들기' }).click();
    await expect(page.getByTestId('save-error')).toContainText(
      '저장할 수 없습니다. 고쳐야 할 항목 2건',
    );
  });

  test('엑셀(범위): 셀 범위는 표가 된다. 함께 온 셀 그림(image/png)은 쓰지 않고, 알림대로 제목을 넣으면 저장된다', async ({
    page,
  }) => {
    const raw = fixture('excel-range.html');

    const html = await pasteInto(page, {
      html: raw,
      text: fixture('excel-range.txt'),
      files: [
        { name: 'image.png', type: 'image/png', bytes: fixtureBytes('excel-range.file1.png') },
      ],
    });

    expect(await savedText(page)).toBe(await sourceText(page, raw));
    expect(html).toContain(
      '<tr><th><p>강좌명</p></th><th><p>요일</p></th><th><p>정원</p></th></tr>',
    );
    expect(html).toContain('<tr><td colspan="2"><p>디지털 기초</p></td><td><p>20</p></td></tr>');
    await expect(liveRegion(page)).toContainText(
      '엑셀에서 복사한 내용을 붙여 넣었습니다. 표 1개에 제목이 필요합니다. 표 안에서 Alt+Enter로 입력해 주세요. ' +
        '표 1개의 첫 행을 제목 행으로 지정했습니다. 제목 행이 아니면 해제해 주세요.',
    );
    await expect(page.getByRole('dialog')).toHaveCount(0);

    await editorArea(page).locator('td').first().click();
    await page.keyboard.press('Alt+Enter');
    const dialog = page.getByRole('dialog', { name: '표 제목·요약 편집' });
    await expect(dialog.getByLabel('표 제목')).toBeFocused();
    await page.keyboard.type('여름 강좌 정원');
    await page.keyboard.press('Enter');
    await expect(dialog).toBeHidden();
    expect((await snapshot(page)).canSave).toBe(true);
    expect(await violations(page)).toEqual([]);
  });

  test('엑셀(한 칸): 셀 그림과 함께 와도 이미지 추가로 가지 않고 글자 한 문단이 된다', async ({
    page,
  }) => {
    const html = await pasteInto(page, {
      html: fixture('excel-cell.html'),
      text: fixture('excel-cell.txt'),
      files: [
        { name: 'image.png', type: 'image/png', bytes: fixtureBytes('excel-cell.file1.png') },
      ],
    });

    expect(html).toBe('<p>화</p>');
    await expect(liveRegion(page)).toContainText(
      '엑셀에서 복사한 내용을 붙여 넣었습니다. 셀이 하나뿐인 표 1개는 문단으로 추가했습니다.',
    );
    await expect(page.getByRole('dialog')).toHaveCount(0);
  });

  for (const name of [
    'gdocs.html',
    'web-page.html',
    'word-online.html',
    'word-online-chrome.html',
  ]) {
    test(`${name}: 글자가 빠지지 않고 저장본이 허용 목록 안에 있다`, async ({ page }) => {
      const raw = fixture(name);

      const html = await pasteInto(page, { html: raw });

      const text = await savedText(page);
      // 빈 것끼리 비교하는 일이 없게
      expect(text.length).toBeGreaterThan(40);
      expect(text).toBe(await sourceText(page, raw));
      await expectOnlyKnownViolations(page);
      expect(html).not.toMatch(
        /\s(style|class|id|dir|role|on\w+)=|javascript:|f_999|숨긴 추적 글자|<p><\/p>/,
      );
    });
  }

  test('메모장(글자만): 줄은 문단, 탭으로 나뉜 줄은 표가 되고 그것을 알린다', async ({ page }) => {
    const raw = fixture('notepad.txt');

    const html = await pasteInto(page, { text: raw });

    expect(html).toContain(
      '<p>&lt;b&gt;굵게&lt;/b&gt;처럼 보이는 글자와 &amp; 기호도 글자 그대로 들어갑니다.</p>',
    );
    expect(html).toContain('<tr><th><p>창구</p></th><th><p>업무</p></th><th><p>시간</p></th></tr>');
    expect(html).toContain('<p>담당 부서: 민원봉사과</p>');
    expect(await savedText(page)).toBe(raw.replace(/\s+/g, ''));
    await expect(liveRegion(page)).toContainText('탭으로 나뉜 줄을 표 1개로 추가했습니다.');
  });
});

test.describe('붙여넣기 동작', () => {
  test('문단 가운데에 붙여 넣어도 앞뒤 글이 남고, 실행 취소 한 번으로 되돌아간다', async ({
    page,
  }) => {
    const raw = fixture('hwp-basic.html');
    await openEditor(page);
    await load(page, '<p>앞글 뒷글</p>');
    await page.evaluate(() => {
      (document.querySelector('.kasl-editor-content') as HTMLElement).focus();
      window.__pm().commands.setTextSelection(3); // "앞글" 바로 뒤
    });

    await paste(page, { html: raw });
    await expect(liveRegion(page)).toContainText('한글에서 복사한 내용을 붙여 넣었습니다.');

    const html = await savedHtml(page);
    expect(html.startsWith('<p>앞글<strong>데모시 문화센터 여름 강좌 안내</strong></p>')).toBe(
      true,
    );
    expect(html.endsWith('<p>끝. 뒷글</p>')).toBe(true);
    expect(await savedText(page)).toBe(`앞글${await sourceText(page, raw)}뒷글`);

    await page.keyboard.press('ControlOrMeta+z');
    expect(await savedHtml(page)).toBe('<p>앞글 뒷글</p>');
  });

  test('표의 칸 안에 표를 붙여 넣어도 표 안의 표가 생기지 않고 글자가 남는다', async ({ page }) => {
    await openEditor(page);
    await load(
      page,
      '<table><caption><span data-kasl-table-title="">바깥</span></caption><tbody>' +
        '<tr><th><p>가</p></th><th><p>나</p></th></tr><tr><td><p>다</p></td><td><p>라</p></td></tr></tbody></table>',
    );
    await editorArea(page).locator('td').last().click();

    await paste(page, {
      html: '<p>문단 하나</p><table><tr><td>안1</td><td>안2</td></tr><tr><td>안3</td><td>안4</td></tr></table>',
    });
    await expect(liveRegion(page)).toContainText('붙여 넣었습니다.');

    const html = await savedHtml(page);
    expect(await violations(page)).not.toContain('nested table');
    for (const text of ['가', '나', '다', '라', '문단 하나', '안1', '안2', '안3', '안4']) {
      expect(html).toContain(text);
    }
  });

  test('이 에디터에서 복사한 것은 정리하지 않고 그대로 붙는다 (색, 표 제목, 이미지 설명 유지)', async ({
    page,
  }) => {
    const source =
      '<p>가 <span data-kasl-color="#b42318">색</span></p>' +
      '<table><caption><span data-kasl-table-title="">표</span></caption><tbody>' +
      '<tr><th><p>나</p></th></tr><tr><td><p>다</p></td></tr></tbody></table><img data-kasl-file="f_101">';
    const images = [
      { fileId: 'f_101', altState: 'DESCRIBED', alt: '총회 포스터', longDescription: '' },
    ];
    await openEditor(page);
    await load(page, source, images);
    // 실제 복사가 싣는 HTML을 받아 온다
    const copied = await page.evaluate(() => {
      const element = document.querySelector('.kasl-editor-content') as HTMLElement;
      element.focus();
      window.__pm().commands.selectAll();
      const transfer = new DataTransfer();
      const event = new Event('copy', { bubbles: true, cancelable: true });
      Object.defineProperty(event, 'clipboardData', { value: transfer });
      element.dispatchEvent(event);
      return { html: transfer.getData('text/html'), text: transfer.getData('text/plain') };
    });
    expect(copied.html).toContain('data-pm-slice');

    await page.keyboard.press('ControlOrMeta+a');
    await page.keyboard.press('Delete');
    await paste(page, copied);
    await expect(liveRegion(page)).toContainText('붙여 넣었습니다.');

    const saved = await snapshot(page);
    expect(saved.html).toBe(source);
    expect(saved.images).toEqual(images);
  });

  test('이 에디터의 조각처럼 꾸민 HTML이라도 이 글에서 확인되지 않은 파일 id는 받지 않는다', async ({
    page,
  }) => {
    await enterEditor(page, '?empty');

    await paste(page, {
      html: '<p data-pm-slice="1 1 []">글</p><img data-kasl-file="f_999" data-pm-slice="0 0 []">',
    });
    // 다른 글의 이미지일 수 있어 서버에 사본을 물어보지만, 가짜 서버가 모르는 id라 거부되어 자리 표시로 남는다.
    // 붙여넣기 알림은 곧 사본 결과 알림으로 바뀌므로, 둘 다 남는 "마지막 붙여넣기 결과" 목록으로 본다
    await expect(liveRegion(page)).toContainText('사본을 만들 수 없어 자리 표시로 남겼습니다.');
    const pasteReport = page.locator('[data-kasl-paste-report]');
    await expect(pasteReport).toContainText(
      '다른 글의 이미지 1개는 이 글에 사용할 사본을 만들고 있습니다.',
    );
    await expect(pasteReport).toContainText('사본을 만들 수 없어 자리 표시로 남겼습니다.');

    expect(await savedHtml(page)).not.toContain('f_999');
    expect(await savedHtml(page)).toBe('<p>글</p><img data-kasl-missing-image="">');
    expect((await snapshot(page)).images).toEqual([]);
    await expect(editorArea(page)).toContainText('사본을 만들 수 없었습니다');
  });

  test('다른 글에서 복사한 조각의 이미지는 서버가 만든 사본의 새 id로 바뀐다', async ({ page }) => {
    await enterEditor(page, '?empty');

    await paste(page, {
      html: '<p data-pm-slice="1 1 []">글</p><img data-kasl-file="f_301" data-pm-slice="0 0 []">',
    });
    await expect(liveRegion(page)).toContainText(
      '다른 글의 이미지 1개를 이 글의 사본으로 추가했습니다.',
    );

    const saved = await snapshot(page);
    expect(saved.html).toMatch(/^<p>글<\/p><img data-kasl-file="f_\d+">$/);
    expect(saved.html).not.toContain('f_301');
    // 조각에는 설명이 실려 오지 않고 원본에 정해진 공개 설명도 없으니, 설명 상태는 작성자가 고를 때까지 비어 저장을 막는다
    expect(saved.images).toEqual([]);
    expect(saved.canSave).toBe(false);
  });

  test('공개 화면에서 복사한 이 사이트의 이미지는 사본으로 들어가고 원본 설명을 미리 채운다', async ({
    page,
  }) => {
    await enterEditor(page, '?empty');

    await paste(page, {
      html:
        '<p>안내</p><p><img alt="공지 포스터" src="https://www.example.org/media/2026/12/' +
        '0b9f4c1e-7d2a-4e8b-9c3f-5a6d7e8f9012/image.png"></p>',
    });
    await expect(liveRegion(page)).toContainText(
      '다른 글의 이미지 1개를 이 글의 사본으로 추가했습니다.',
    );

    const saved = await snapshot(page);
    expect(saved.html).toMatch(/^<p>안내<\/p><img data-kasl-file="f_\d+">$/);
    expect(saved.images).toEqual([
      expect.objectContaining({ altState: 'DESCRIBED', alt: '공지 포스터', longDescription: '' }),
    ]);
    expect(saved.html).not.toContain('example.org');
  });

  test('사본을 만들 수 없는 이미지는 원본 설명을 지닌 자리 표시로 남고 그 까닭을 글로 보인다', async ({
    page,
  }) => {
    await enterEditor(page, '?empty');

    await paste(page, {
      html:
        '<p><img alt="조직도" src="https://www.example.org/media/2026/12/' +
        'aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee/480.png"></p>',
    });
    await expect(liveRegion(page)).toContainText('사본을 만들 수 없어 자리 표시로 남겼습니다.');

    expect(await savedHtml(page)).toBe('<img data-kasl-missing-image="" alt="조직도">');
    await expect(editorArea(page)).toContainText('사본을 만들 수 없었습니다');
    await expect(editorArea(page)).toContainText('조직도');
  });

  test('글자 없이 이미지 파일만 있으면(화면 캡처) 이미지 추가로 넘겨 바로 올린다', async ({
    page,
  }) => {
    await enterEditor(page, '?empty');

    await paste(page, {
      files: [{ name: 'capture.png', type: 'image/png', bytes: [...PNG_1X1] }],
    });

    const dialog = page.getByRole('dialog', { name: '이미지 추가' });
    await expect(dialog).toBeVisible();
    await expect(dialog.getByText('capture.png, 가로 640px, 세로 360px')).toBeVisible();
    expect(await savedHtml(page)).toBe('');

    await dialog.getByLabel('장식용 이미지').check();
    await dialog.getByRole('button', { name: '추가' }).click();
    await expect(dialog).toBeHidden();
    expect(await savedHtml(page)).toMatch(/^<img data-kasl-file="f_\d+">$/);
  });

  test('이미지 자리 표시: 검사 목록에서 그 자리로 가 Enter를 누르면 이미지를 올려 바꾼다', async ({
    page,
  }) => {
    await enterEditor(page, '?empty');
    await paste(page, {
      html: '<p>위 문단</p><p><img src="file:///C:/a.png" alt="조직도"></p><p>아래 문단</p>',
    });
    await expect(liveRegion(page)).toContainText('이미지 1개는 붙여 넣지 못했습니다.');
    expect(await savedHtml(page)).toBe(
      '<p>위 문단</p><img data-kasl-missing-image="" alt="조직도"><p>아래 문단</p>',
    );

    const goTo = page
      .locator('[data-kasl-issues]')
      .getByRole('button', { name: /해당 위치로 이동/ });
    await goTo.focus();
    await page.keyboard.press('Enter');
    await expect(editorArea(page)).toBeFocused();
    await expect(liveRegion(page)).toContainText('이미지가 있던 자리');

    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: '이미지 추가' });
    // 자리 표시에 남은 원본 설명을 "입력"으로 미리 채웠다고 알린다 (ATAG B.1.2.2)
    await expect(
      dialog.getByText(/원본의 설명\("조직도"\)을 대체 텍스트에 미리 채웠습니다/),
    ).toBeVisible();
    await dialog
      .locator('input[type="file"]')
      .setInputFiles({ name: 'chart.png', mimeType: 'image/png', buffer: PNG_1X1 });
    await expect(dialog.getByText('chart.png, 가로 640px')).toBeVisible();
    await expect(dialog.getByLabel('대체 텍스트 입력')).toBeChecked();
    const altBox = dialog.getByRole('textbox', { name: /^대체 텍스트/ });
    await expect(altBox).toHaveValue('조직도');
    // 미리 채운 값은 작성자가 고친다
    await altBox.fill('사무국 아래 세 팀이 있는 조직도');
    await dialog.getByRole('button', { name: '추가' }).click();
    await expect(dialog).toBeHidden();

    expect(await savedHtml(page)).toMatch(
      /^<p>위 문단<\/p><img data-kasl-file="f_\d+"><p>아래 문단<\/p>$/,
    );
    expect(await violations(page)).toEqual([]);
    expect((await snapshot(page)).canSave).toBe(true);
  });

  test('실제 클립보드로 붙여넣기: 시스템 클립보드에 쓴 뒤 Ctrl+V', async ({
    page,
    browserName,
    context,
  }) => {
    test.skip(browserName !== 'chromium', '클립보드 권한을 줄 수 있는 것은 Chromium뿐입니다');
    await context.grantPermissions(['clipboard-read', 'clipboard-write']);
    await enterEditor(page, '?empty');

    // 브라우저가 클립보드에 쓸 때 HTML을 한 번 걸러 낸다(주석과 style 요소가 빠진다). 그래도 결과가 같은지 본다
    await page.evaluate(async (html) => {
      await navigator.clipboard.write([
        new ClipboardItem({
          'text/html': new Blob([html], { type: 'text/html' }),
          'text/plain': new Blob(['plain'], { type: 'text/plain' }),
        }),
      ]);
    }, fixture('hwp-basic.html'));
    await page.keyboard.press('ControlOrMeta+v');
    await expect(liveRegion(page)).toContainText('붙여 넣었습니다.');

    const html = await savedHtml(page);
    expect(html).toContain(
      '<li><p>생활 공예</p><ul><li><p>한지 공예</p></li><li><p>매듭 공예</p></li></ul></li>',
    );
    expect(html).toContain(
      '<li><p>신청서를 작성합니다.</p><ol><li><p>연락처는 꼭 적습니다.</p></li></ol></li>',
    );
    expect(html).toContain('<td colspan="2"><p>디지털 기초</p></td>');
    expect(html).not.toMatch(/\s(style|class|lang)=/);
  });
});

test('붙여넣기 결과는 편집기 아래에 남고, 닫으면 초점이 본문의 원래 자리로 가며, 다음 붙여넣기의 결과로 바뀐다', async ({
  page,
}) => {
  await enterEditor(page, '?empty');
  await paste(page, { html: fixture('hwp-basic.html') });
  await expect(pasteReport(page)).toBeVisible();
  const caret = () =>
    editorArea(page).evaluate(
      (element) => (element as unknown as { editor: TiptapLike }).editor.state.selection.from,
    );
  const before = await caret();

  await pasteReport(page).getByRole('button', { name: '마지막 붙여넣기 결과 닫기' }).click();
  await expect(pasteReport(page)).toHaveCount(0);
  await expect(editorArea(page)).toBeFocused();
  expect(await caret()).toBe(before);

  // 새 결과가 나타나고, 닫기 버튼에서 Esc로도 닫는다
  await page.keyboard.press('ControlOrMeta+a');
  await page.keyboard.press('Delete');
  await paste(page, { html: '<h1>안내</h1><p>글</p>' });
  await expect(pasteReport(page).getByRole('listitem')).toHaveText([/제목 단계를 맞췄습니다/]);
  await pasteReport(page).getByRole('button', { name: /닫기/ }).focus();
  await page.keyboard.press('Escape');
  await expect(pasteReport(page)).toHaveCount(0);
  await expect(editorArea(page)).toBeFocused();
});

for (const theme of ['light', 'dark'] as const) {
  test(`axe ${theme} 테마: 붙여 넣은 뒤의 화면 (자리 표시, 결과 목록, 제목 없는 표)`, async ({
    page,
  }) => {
    await openEditor(page, '?empty', theme);
    await page.evaluate(() => {
      (document.querySelector('.kasl-editor-content') as HTMLElement).focus();
    });
    await paste(page, { html: fixture('hwp-basic.html') });
    await page.waitForFunction(
      () =>
        document.querySelector('[data-kasl-paste-report] li') !== null &&
        document.querySelector('[data-kasl-issues] li') !== null,
    );

    await expectNoViolations(page);
  });
}

test('clipboard-dump.html: 붙여 넣은 형식을 모두 보여 주고 파일로 내려 준다', async ({ page }) => {
  await page.goto('/clipboard-dump.html');
  await page.getByLabel('견본 이름').fill('hwp2022-table');

  await page.evaluate((html) => {
    const transfer = new DataTransfer();
    transfer.setData('text/html', html);
    transfer.setData('text/plain', '글자');
    transfer.setData('text/rtf', '{\\rtf1 x}');
    transfer.items.add(
      new File([new Uint8Array([137, 80, 78, 71])], 'image.png', { type: 'image/png' }),
    );
    const event = new Event('paste', { bubbles: true, cancelable: true });
    Object.defineProperty(event, 'clipboardData', { value: transfer });
    document.querySelector('#target')?.dispatchEvent(event);
  }, fixture('hwp-basic.html'));

  await expect(page.getByRole('status')).toHaveText(
    '형식 3개, 파일 1개를 받았습니다. "모두 저장"을 누르세요.',
  );
  await expect(page.getByLabel('text/html 내용')).toHaveValue(/hwp_editor_board_content/);
  const names: string[] = [];
  page.on('download', (download) => names.push(download.suggestedFilename()));
  await page.getByRole('button', { name: '모두 저장' }).click();
  await expect
    .poll(() => names.sort().join(','))
    .toBe(
      'hwp2022-table.file1.png,hwp2022-table.html,hwp2022-table.info.json,hwp2022-table.rtf,hwp2022-table.txt',
    );
});

test('clipboard-dump.html: 정보 파일(info.json)만 따로 받고, 받은 뒤에 고친 메모가 적힌다', async ({
  page,
}) => {
  await page.goto('/clipboard-dump.html');
  const saveInfo = page.getByRole('button', { name: '정보 파일만 저장' });
  await expect(saveInfo).toBeDisabled();
  await page.getByLabel('견본 이름').fill('excel-cell');
  await page.evaluate(() => {
    const transfer = new DataTransfer();
    transfer.setData('text/html', '<table><tr><td>화</td></tr></table>');
    transfer.setData('text/plain', '화');
    const event = new Event('paste', { bubbles: true, cancelable: true });
    Object.defineProperty(event, 'clipboardData', { value: transfer });
    document.querySelector('#target')?.dispatchEvent(event);
  });
  await expect(page.getByRole('status')).toContainText('형식 2개, 파일 0개를 받았습니다.');
  await page.getByLabel(/^메모/).fill('엑셀, 칸 하나');

  const [download] = await Promise.all([page.waitForEvent('download'), saveInfo.click()]);

  expect(download.suggestedFilename()).toBe('excel-cell.info.json');
  // 브라우저가 컨테이너에 있어 download.path()는 쓸 수 없다: 이 PC로 받아 읽는다
  const saved = test.info().outputPath(download.suggestedFilename());
  await download.saveAs(saved);
  const info = JSON.parse(readFileSync(saved, 'utf8')) as {
    name: string;
    note: string;
    how: string;
    items: { type: string; file: string; bytes: number }[];
  };
  expect(info).toMatchObject({ name: 'excel-cell', note: '엑셀, 칸 하나', how: 'paste 이벤트' });
  expect(info.items.map((item) => item.file).sort()).toEqual(['excel-cell.html', 'excel-cell.txt']);
});

test.describe('이미지를 받지 않는 본문(images={false})', () => {
  const REFUSED = '이미지 1개는 추가하지 않았습니다. 이 본문에는 이미지를 포함할 수 없습니다.';
  const capture = { name: 'capture.png', type: 'image/png', bytes: [...PNG_1X1] };

  test('도구 모음에 이미지 버튼이 없고 다른 넣기 버튼은 그대로다', async ({ page }) => {
    await openEditor(page, '?no-images');

    const insert = page.getByRole('toolbar', { name: '본문 서식 도구' }).getByRole('group', {
      name: '삽입',
    });
    await expect(insert.getByRole('button')).toHaveCount(4);
    await expect(insert.getByRole('button', { name: '이미지' })).toHaveCount(0);
    await expectNoViolations(page);
  });

  test('글과 함께 온 이미지는 빼고 글만 넣으며, 뺀 것을 화면과 소리로 알린다', async ({ page }) => {
    await enterEditor(page, '?empty&no-images');

    await paste(page, {
      html: '<p>위 문단</p><p><img src="file:///C:/a.png" alt="조직도"></p><p>아래 문단</p>',
    });

    await expect(liveRegion(page)).toContainText(`붙여 넣었습니다. ${REFUSED}`);
    await expect(pasteReport(page).getByRole('listitem')).toHaveText([REFUSED]);
    expect(await savedHtml(page)).toBe('<p>위 문단</p><p>아래 문단</p>');
    expect((await snapshot(page)).canSave).toBe(true);
  });

  test('이미지만 붙여넣으면(화면 캡처, 웹의 이미지) 아무것도 넣지 않고 이유를 알린다', async ({
    page,
  }) => {
    await enterEditor(page, '?empty&no-images');

    await paste(page, { files: [capture] });
    await expect(liveRegion(page)).toHaveText(REFUSED);
    await expect(pasteReport(page).getByRole('listitem')).toHaveText([REFUSED]);
    await expect(page.getByRole('dialog')).toHaveCount(0);

    await paste(page, { html: '<img src="https://cdn.example.com/a.png">', files: [capture] });
    await expect(pasteReport(page).getByRole('listitem')).toHaveText([REFUSED]);
    expect(await savedHtml(page)).toBe('');
  });

  test('이미지 파일을 끌어 놓으면 넣지 않고 알리며, 브라우저가 그 파일을 열지 않는다', async ({
    page,
  }) => {
    await enterEditor(page, '?empty&no-images');

    expect(await dropFile(page, capture)).toBe(true);

    await expect(liveRegion(page)).toHaveText(REFUSED);
    await expect(page.getByRole('dialog')).toHaveCount(0);
    expect(await savedHtml(page)).toBe('');
  });
});
