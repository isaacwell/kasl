// @vitest-environment jsdom
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { Editor } from '@tiptap/core';
import { afterEach, describe, expect, it } from 'vitest';
import { checkAllowlist } from '../src/editor/allowlist.ts';
import { DEFAULT_CONTENT_BACKGROUND } from '../src/editor/contrast.ts';
import { buildExtensions } from '../src/editor/extensions.ts';
import { translator } from '../src/editor/i18n.ts';
import { toSavedHtml } from '../src/editor/lint.ts';
import {
  type PasteReport,
  cleanPastedHTML,
  describeReport,
  detectSource,
  mediaFileIdOf,
  plainToHTML,
  toHex,
} from '../src/editor/paste.ts';

/*
 * 붙여넣기 정리 규칙.
 * 견본(`fixtures/paste/`)은 지어낸 글로 만든 문서를 실제 프로그램에서 복사해 받은 클립보드 내용이다. 메모장과 웹 페이지
 * 견본만 직접 만들었다(`fixtures/paste/README.md`). 브라우저에서의 같은 검사는 `e2e/editor-paste.spec.ts`가 한다.
 */

const FIXTURES = path.join(path.dirname(fileURLToPath(import.meta.url)), 'fixtures/paste');
const fixture = (name: string) => readFileSync(path.join(FIXTURES, name), 'utf8');
const t = translator('ko');
const editors: Editor[] = [];

afterEach(() => {
  for (const editor of editors.splice(0)) editor.destroy();
});

/** 정리한 HTML을 에디터의 문서 구조로 읽어 저장본으로 낸다 (붙여 넣은 뒤 저장한 것과 같다) */
function throughEditor(html: string): string {
  const editor = new Editor({
    element: document.createElement('div'),
    injectCSS: false,
    extensions: buildExtensions({
      t,
      background: DEFAULT_CONTENT_BACKGROUND,
      getImageSource: () => new Promise(() => undefined),
      descriptions: new Map(),
      fileNames: new Map(),
      knownFiles: new Set(),
      onRequestEdit: () => undefined,
      onRequestReplace: () => undefined,
      onPaste: () => undefined,
      onImageFiles: () => undefined,
      onRowAdded: () => undefined,
      onMarkToggled: () => undefined,
    }),
    content: html,
  });
  editors.push(editor);
  return toSavedHtml(editor.getHTML());
}

function paste(raw: string): { saved: string; report: PasteReport } {
  const cleaned = cleanPastedHTML(raw);
  return { saved: throughEditor(cleaned.html), report: cleaned.report };
}

/**
 * 원본 HTML에서 사람이 읽는 글자만 뽑는다(정리 코드와 따로 만든 계산).
 * 빼는 것: script·style·숨긴 요소, 워드의 목록 기호(진짜 목록이 되면 브라우저가 다시 그린다). 공백은 모두 없애고 비교한다.
 */
function sourceText(raw: string): string {
  const parsed = new DOMParser().parseFromString(raw, 'text/html');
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
}

function savedText(saved: string): string {
  return new DOMParser().parseFromString(saved, 'text/html').body.textContent.replace(/\s+/g, '');
}

/** 표 제목과 이미지 자리 표시만 빼면 허용 목록 안이어야 한다 */
function unexpectedViolations(saved: string): string[] {
  return checkAllowlist(saved).filter(
    (item) =>
      !/^table without title$|data-kasl-missing-image|^img without file id$|^attribute <img alt>$/.test(
        item,
      ),
  );
}

describe('출처 판별', () => {
  it('머리 정보와 표식으로 프로그램을 알아본다', () => {
    expect(detectSource(fixture('word-desktop.html'))).toBe('word');
    expect(detectSource(fixture('word-online.html'))).toBe('word-online');
    expect(detectSource(fixture('word-online-chrome.html'))).toBe('word-online');
    expect(detectSource(fixture('hwp-basic.html'))).toBe('hwp');
    expect(detectSource(fixture('excel-range.html'))).toBe('excel');
    expect(detectSource(fixture('excel-cell.html'))).toBe('excel');
    expect(detectSource(fixture('gdocs.html'))).toBe('gdocs');
    expect(detectSource(fixture('web-page.html'))).toBe('web');
    expect(detectSource('<p data-pm-slice="1 1 []">가</p>')).toBe('internal');
  });
});

describe('견본별 정리: 글자는 하나도 버리지 않고 구조를 살린다', () => {
  it('한글 2024: 목록(왼쪽 여백 들여쓰기 포함)·병합 표·굵게·기울임·그림·빈 문단', () => {
    const raw = fixture('hwp-basic.html');

    const { saved, report } = paste(raw);

    expect(savedText(saved)).toBe(sourceText(raw));
    expect(unexpectedViolations(saved)).toEqual([]);
    expect(saved).not.toMatch(
      /\s(style|class|lang|valign|id|width|height)=|mso-|<o:p|hwpjson|Hancom|file:\/\/|<u>/,
    );
    // 한글은 제목을 태그로 주지 않는다. 굵고 큰 문단을 제목으로 올리지 않고 센다
    expect(saved).not.toMatch(/<h[1-6]/);
    expect(
      saved.startsWith('<p><strong>데모시 문화센터 여름 강좌 안내</strong></p><p>데모시'),
    ).toBe(true);
    expect(saved).toContain(
      '<p>강좌는 모두 <strong>무료</strong>이며, 재료비가 있는 강좌만 <em>따로 안내</em>합니다.',
    );
    // 글머리표 하위 항목은 단계(level2)가 아니라 왼쪽 여백으로 온다. 여백을 단계로 읽어 중첩 목록으로
    expect(saved).toContain(
      '<p><strong>강좌 목록</strong></p><ul><li><p>생활 공예</p><ul><li><p>한지 공예</p></li><li><p>매듭 공예</p></li></ul></li>' +
        '<li><p>디지털 기초</p><ul><li><p>스마트폰 사진 정리</p></li></ul></li></ul>',
    );
    // 번호 목록과 하위 번호(가.)는 단계로 온다. 번호 글자는 목록이 다시 그린다
    expect(saved).toContain(
      '<ol><li><p>홈페이지에서 신청서를 내려받습니다.</p></li><li><p>신청서를 작성합니다.</p>' +
        '<ol><li><p>연락처는 꼭 적습니다.</p></li></ol></li><li><p>안내 창구에 냅니다.</p></li></ol>',
    );
    // 문단 안에 든 표(<p><table>)를 꺼내 표 앞에 빈 문단이 생기지 않는다. 병합을 지키고 첫 행을 제목 행으로
    expect(saved).toContain(
      '<p><strong>강좌 일정표</strong></p><table><caption><span data-kasl-table-title=""></span></caption><tbody>' +
        '<tr><th><p><strong>구분</strong></p></th><th><p><strong>강좌</strong></p></th>',
    );
    expect(saved).toContain(
      '<tr><td rowspan="2"><p>공예</p></td><td><p>한지 공예</p></td><td><p>화</p></td><td><p>10:00~12:00</p></td></tr>' +
        '<tr><td><p>매듭 공예</p></td><td><p>목</p></td><td><p>14:00~16:00</p></td></tr>' +
        '<tr><td colspan="2"><p>디지털 기초</p></td>',
    );
    // 그리기 개체(VML 사각형과 file:/// 대체 그림)는 자리 표시로. 한글이 저절로 넣은 설명("사각형입니다.")은 버린다
    expect(saved).toContain(
      '</table><img data-kasl-missing-image=""><p>자세한 내용은 <a href="https://example.org/culture">데모시 문화센터 누리집</a>에서 볼 수 있습니다.</p>',
    );
    expect(saved).not.toContain('<p></p>');
    expect(saved.endsWith('<p>끝.</p>')).toBe(true);
    expect(report).toMatchObject({
      source: 'hwp',
      listsRebuilt: 2,
      listsTypeUnknown: 0,
      headingMap: {},
      fakeHeadings: 4,
      tables: 1,
      tablesNeedTitle: 1,
      headerRowsSet: 1,
      singleCellTablesUnwrapped: 0,
      imagesDropped: 1,
      colorsKept: 0,
      colorsDropped: 1, // 빨강(#ff0000)은 흰 바탕에서 대비가 4.5:1에 못 미친다
      linksUnwrapped: 0,
    });
  });

  it('워드(데스크톱): 제목 네 단계·중첩 글머리표·번호 목록·병합 표·색·떠 있는 그림', () => {
    const raw = fixture('word-desktop.html');

    const { saved, report } = paste(raw);

    expect(savedText(saved)).toBe(sourceText(raw));
    expect(unexpectedViolations(saved)).toEqual([]);
    expect(saved).not.toMatch(
      /\s(style|class|lang|width|valign|align)=|mso-|<o:p|MsoNormal|file:\/\/|v:shapes/,
    );
    // 제목: h1~h4 → 순서대로 h2~h4. 네 단계라 h3·h4가 h4로 합쳐진다
    expect(saved).toContain(
      '<h2>데모시 문화재단 청년 예술가 지원 사업 공고</h2><h3>사업 개요</h3>',
    );
    expect(saved).toContain('<h4>신청 자격</h4>');
    expect(saved).toContain('<h4>지원 금액</h4>');
    // 워드식 목록(문단 + mso-list, Wingdings 기호) → 진짜 중첩 목록. 기호는 사라진다
    expect(saved).toContain(
      '<ul><li><p>데모시에 사는 만 19세 이상 39세 이하의 예술가</p></li><li><p>다음 분야에서 활동한 경력이 있는 사람</p>' +
        '<ul><li><p>시각 예술</p></li><li><p>공연 예술</p></li></ul></li><li><p>올해 다른 공공 지원을 받지 않은 사람</p></li></ul>',
    );
    expect(saved).toContain(
      '<ol><li><p>재단 누리집에서 신청서를 내려받습니다.</p></li><li><p>신청서와 활동 증빙을 준비합니다.</p></li>' +
        '<li><p>전자우편으로 제출합니다.</p></li></ol>',
    );
    // 표: 첫 행이 제목 행, 행·열 병합 유지
    expect(saved).toContain(
      '<tr><td rowspan="2"><p>개인</p></td><td><p>활동비</p></td><td><p>300만 원</p></td></tr>' +
        '<tr><td><p>재료비</p></td><td><p>100만 원</p></td></tr><tr><td colspan="2"><p>단체</p></td>',
    );
    // 굵고 큰 글자 문단은 제목으로 올리지 않는다
    expect(saved).toContain('<p><strong>신청 방법</strong></p>');
    expect(saved).toContain(
      '<p><span data-kasl-color="#ee0000">제출 마감 뒤에 도착한 신청서는 받지 않습니다.</span></p>',
    );
    // 떠 있는 그림은 자리를 잡는 빈 표(<!--[if !vml]--> 안)에 담겨 온다. 표는 버리고 그림 자리만, 설명은 살린다
    expect(saved).toContain(
      '<img data-kasl-missing-image="" alt="행사 포스터"><p>자세한 내용은 <a href="https://example.org/arts">데모시 문화재단 누리집</a>에서 확인할 수 있습니다.</p>',
    );
    expect(saved.match(/<table>/g)?.length).toBe(1);
    expect(saved).not.toContain('<p></p>');
    expect(saved.endsWith('<p>끝.</p>')).toBe(true);
    expect(report).toMatchObject({
      source: 'word',
      listsRebuilt: 2,
      listsTypeUnknown: 0,
      headingMap: { '1': 2, '2': 3, '3': 4, '4': 4 },
      headingsMerged: true,
      fakeHeadings: 1,
      tables: 1,
      tablesNeedTitle: 1,
      captionsAdopted: 0,
      headerRowsSet: 1,
      singleCellTablesUnwrapped: 0,
      imagesDropped: 1,
      colorsKept: 1,
      linksUnwrapped: 0,
    });
  });

  it.each(['word-online.html', 'word-online-chrome.html'])(
    '워드(웹) %s: 따로 선 목록 조각을 하나의 중첩 목록으로, role=heading을 제목으로',
    (name) => {
      const raw = fixture(name);

      const { saved, report } = paste(raw);

      expect(savedText(saved)).toBe(sourceText(raw));
      expect(saved).toBe(
        '<h2>데모시 문화센터 자원봉사자 모집</h2><h3>모집 분야</h3>' +
          '<ul><li><p>행사 안내</p><ul><li><p>입구 안내</p></li><li><p>좌석 안내</p><ul><li><p>어린이석 안내</p></li></ul></li></ul></li>' +
          '<li><p>전시 해설</p></li></ul><h3>활동 조건</h3>' +
          '<p>자원봉사자는 한 달에 두 번 이상 활동할 수 있어야 합니다. 활동한 시간은 <strong>자원봉사 확인서</strong>로 발급합니다.</p>' +
          '<ol><li><p>온라인 신청서를 냅니다.</p></li><li><p>짧은 면담을 합니다.</p><ol><li><p>면담은 30분 안팎입니다.</p></li></ol></li>' +
          '<li><p>첫 활동 전에 교육을 받습니다.</p></li></ol><p>끝.</p>',
      );
      expect(report).toMatchObject({
        source: 'word-online',
        listsRebuilt: 2,
        headingMap: { '1': 2, '2': 3 },
      });
    },
  );

  it('엑셀: 셀 범위 → 표(병합 유지, 빈 칸 유지, 첫 행 제목 행, 제목 필요)', () => {
    const raw = fixture('excel-range.html');

    const { saved, report } = paste(raw);

    expect(savedText(saved)).toBe(sourceText(raw));
    expect(saved).toBe(
      '<table><caption><span data-kasl-table-title=""></span></caption><tbody>' +
        '<tr><th><p>강좌명</p></th><th><p>요일</p></th><th><p>정원</p></th></tr>' +
        '<tr><td><p>한지 공예</p></td><td><p>화</p></td><td><p>15</p></td></tr>' +
        '<tr><td><p>매듭 공예</p></td><td><p>목</p></td><td><p>12</p></td></tr>' +
        '<tr><td colspan="2"><p>디지털 기초</p></td><td><p>20</p></td></tr>' +
        '<tr><td><p>합계</p></td><td><p></p></td><td><p>47</p></td></tr>' +
        '</tbody></table>',
    );
    expect(report).toMatchObject({
      source: 'excel',
      tables: 1,
      tablesNeedTitle: 1,
      headerRowsSet: 1,
      imagesDropped: 0,
    });
  });

  it('엑셀에서 칸 하나만 복사하면 표가 아니라 문단이 된다', () => {
    const { saved, report } = paste(fixture('excel-cell.html'));

    expect(saved).toBe('<p>화</p>');
    expect(report).toMatchObject({ source: 'excel', tables: 0, singleCellTablesUnwrapped: 1 });
  });

  it('구글 문서: 감싸개 <b>, span 스타일의 굵게·기울임, 직접 자식 하위 목록, 병합 표, 외부 그림', () => {
    const raw = fixture('gdocs.html');

    const { saved, report } = paste(raw);

    expect(savedText(saved)).toBe(sourceText(raw));
    expect(unexpectedViolations(saved)).toEqual([]);
    expect(saved).not.toMatch(
      /\s(style|class|id|dir|role|aria-level)=|googleusercontent|DRAWING-ID/,
    );
    expect(saved).toContain('<h2>데모시 도서관 이용 안내</h2><h3>빌릴 수 있는 것</h3>');
    expect(saved).toContain(
      '<p>도서관 회원이면 누구나 <strong>책</strong>과 <em>잡지</em>를 빌릴 수 있습니다.',
    );
    expect(saved).toContain(
      '<ul><li><p>일반 도서</p><ul><li><p>소설</p></li><li><p>어린이 책</p></li></ul></li><li><p>정기 간행물</p></li></ul>',
    );
    expect(saved).toContain(
      '<tr><th><p><strong>구분</strong></p></th><th><p><strong>권수</strong></p></th><th><p><strong>기간</strong></p></th></tr>',
    );
    expect(saved).toContain(
      '<td colspan="2"><p>반납 연장</p></td><td><p>14일, 한 번 연장</p></td>',
    );
    expect(saved).toContain(
      '</table><img data-kasl-missing-image=""><p>자세한 내용은 <a href="https://example.org/library">',
    );
    expect(saved.endsWith('<p>끝.</p>')).toBe(true);
    expect(report).toMatchObject({
      source: 'gdocs',
      headingMap: { '1': 2, '2': 3 },
      tables: 1,
      tablesNeedTitle: 1,
      headerRowsSet: 1,
      imagesDropped: 1,
    });
  });

  it('웹 페이지(Chrome): 계산된 스타일·class·쓸 수 없는 링크·숨긴 글자를 걷어 내고 구조만. 밖에서 온 data-kasl-*는 믿지 않는다', () => {
    const raw = fixture('web-page.html');

    const { saved, report } = paste(raw);

    expect(savedText(saved)).toBe(sourceText(raw));
    expect(unexpectedViolations(saved)).toEqual([]);
    expect(saved).not.toMatch(
      /\s(style|class|id|on\w+|scope|title|width|loading)=|javascript:|f_999|#ffff00|숨긴 추적 글자|rgb\(/,
    );
    // h1, h2, h5 → 순서대로 h2, h3, h4
    expect(saved).toContain('<h2>데모시 시립 수영장 다시 엽니다</h2><h3>운영 시간</h3>');
    expect(saved).toContain('<h4>이용 요금</h4>');
    // 웹에서 온 lang은 살린다. 본문 색(회색 계열)과 링크 색은 버리고 대비가 되는 색만 남긴다
    expect(saved).toContain('<span lang="en">Grand Opening</span>');
    expect(saved).toContain('<em>누구나</em>');
    expect(saved).toContain('<strong><span data-kasl-color="#b00020">선착순 100명</span></strong>');
    expect(saved).toContain(
      '신청하기 <a href="https://example.org/pool" target="_blank" rel="noopener noreferrer">수영장 안내 홈페이지</a>',
    );
    // 겹친 <br>은 하나로, 끝의 것은 없앤다. <pre>의 줄바꿈은 <br>로
    expect(saved).toContain('<p>평일 06:00~21:00<br>주말 09:00~18:00</p>');
    expect(saved).toContain('<p>문의 전화<br>031-000-0000</p>');
    expect(saved).toContain('<img data-kasl-missing-image="" alt="새로 단장한 수영장 전경"><h4>');
    // caption이 표 제목, thead·tfoot을 풀어 차례대로, 표 안의 표는 풀어서 글자로
    expect(saved).toContain(
      '<table><caption><span data-kasl-table-title="">수영장 이용 요금</span></caption><tbody>' +
        '<tr><th><p>구분</p></th><th><p>어른</p></th><th><p>어린이</p></th></tr><tr><th><p>1회</p></th>',
    );
    expect(saved).toContain(
      '<td colspan="2"><p>어른 60,000원</p><p>어린이 30,000원</p></td></tr>' +
        '<tr><td colspan="3"><p>장애인·국가유공자는 반값입니다.</p></td></tr></tbody></table>',
    );
    expect(saved).toContain(
      '<ul><li><p>수영모를 꼭 씁니다.</p></li><li><p>음식물은 가지고 들어갈 수 없습니다.</p><ul><li><p>물은 됩니다.</p></li></ul></li></ul>',
    );
    expect(saved.endsWith('<img data-kasl-missing-image=""><p>밖에서 온 색 속성</p>')).toBe(true);
    expect(report).toMatchObject({
      source: 'web',
      headingMap: { '1': 2, '2': 3, '5': 4 },
      tables: 1,
      tablesNeedTitle: 0,
      headerRowsSet: 0,
      nestedTablesFlattened: 1,
      imagesDropped: 2,
      colorsKept: 1,
      colorsDropped: 0,
      linksUnwrapped: 1,
    });
  });

  it('메모장(글자만): CRLF 줄은 문단, 탭으로 나뉜 줄은 표, 태그처럼 보이는 글자는 글자로, 줄 앞 전각 공백은 뗀다', () => {
    const raw = fixture('notepad.txt');

    const built = plainToHTML(raw);
    const saved = throughEditor(built.html);

    expect(raw).toContain('\r\n');
    expect(saved).toBe(
      '<p>데모시 주민센터 이전 안내</p><p>주민센터는 다음 달 2일부터 새 건물에서 문을 엽니다.</p>' +
        '<p>전화번호와 업무 시간은 그대로입니다.</p>' +
        '<p>&lt;b&gt;굵게&lt;/b&gt;처럼 보이는 글자와 &amp; 기호도 글자 그대로 들어갑니다.</p>' +
        '<table><caption><span data-kasl-table-title=""></span></caption><tbody>' +
        '<tr><th><p>창구</p></th><th><p>업무</p></th><th><p>시간</p></th></tr>' +
        '<tr><td><p>1번</p></td><td><p>전입 신고</p></td><td><p>09:00~18:00</p></td></tr>' +
        '<tr><td><p>2번</p></td><td><p>증명서 발급</p></td><td><p>09:00~18:00</p></td></tr></tbody></table>' +
        '<p>담당 부서: 민원봉사과</p><p>끝.</p>',
    );
    expect(savedText(saved)).toBe(raw.replace(/\s+/g, ''));
    expect(built.report).toMatchObject({ source: 'plain', tsvTables: 1, tablesNeedTitle: 1 });
  });
});

describe('견본에 없는 모양 (실물 견본에 나오지 않아 짧은 마크업으로 확인한다)', () => {
  it('칸 없는 행을 버리면 그 행에 걸친 위 칸의 행 병합을 줄여 다음 행이 밀리지 않는다 (워드·한글의 표)', () => {
    const raw =
      '<table><caption>요금</caption><tr><th rowspan="3">구분</th><th rowspan="2">요금</th></tr>' +
      '<tr></tr><tr><td rowspan="2">어른</td></tr><tr><td>끝</td><td>값</td></tr></table>';

    const cleaned = cleanPastedHTML(raw);

    expect(cleaned.html).toContain('<th rowspan="2">구분</th><th>요금</th>');
    expect(cleaned.html).toContain('<td rowspan="2">어른</td>');
    expect(cleaned.html).not.toContain('<tr></tr>');
  });

  it('워드: 표 바로 앞의 캡션 문단(MsoCaption)을 표 제목으로 쓴다', () => {
    const { saved, report } = paste(
      '<html xmlns:w="urn:schemas-microsoft-com:office:word"><body>' +
        '<p class=MsoCaption>표 1. 분기별 지원 금액</p>' +
        '<table class=MsoTableGrid><tr><td><p class=MsoNormal>구분</p></td><td><p class=MsoNormal>금액</p></td></tr>' +
        '<tr><td><p class=MsoNormal>상반기</p></td><td><p class=MsoNormal>300</p></td></tr></table></body></html>',
    );

    expect(saved).toContain(
      '<table><caption><span data-kasl-table-title="">표 1. 분기별 지원 금액</span></caption>',
    );
    expect(report).toMatchObject({ captionsAdopted: 1, tablesNeedTitle: 0 });
  });

  it('워드(웹): 제목 칸(role=columnheader·rowheader)은 제목 칸으로 두고 첫 행을 따로 지정하지 않는다', () => {
    const { saved, report } = paste(
      '<div class="OutlineElement Ltr"><table><tbody><tr><td role="columnheader"><p>민원 종류</p></td><td role="columnheader"><p>처리 기한</p></td></tr>' +
        '<tr><td role="rowheader"><p>일반 민원</p></td><td><p>7일</p></td></tr></tbody></table></div>',
    );

    expect(saved).toContain(
      '<tr><th><p>민원 종류</p></th><th><p>처리 기한</p></th></tr><tr><th><p>일반 민원</p></th><td><p>7일</p></td></tr>',
    );
    expect(report).toMatchObject({ source: 'word-online', headerRowsSet: 0 });
  });

  it('한글: 목록 정의(<style>의 @list)가 없고 기호도 없으면 글머리 목록으로 넣고 모양을 모른다고 알린다', () => {
    // 브라우저가 클립보드에 쓸 때 <style>을 걸러 내면 이렇게 온다
    const { saved, report } = paste(
      '<p class="0" style="mso-pagination:none;mso-list:l0 level1 lfo1">하나</p>' +
        '<p class="0" style="mso-pagination:none;margin-left:20.0pt;mso-list:l0 level1 lfo1">둘</p>' +
        '<p class="0" style="mso-pagination:none;mso-fareast-font-family:함초롬바탕">끝</p>',
    );

    expect(saved).toBe('<ul><li><p>하나</p><ul><li><p>둘</p></li></ul></li></ul><p>끝</p>');
    expect(report).toMatchObject({ source: 'hwp', listsRebuilt: 1, listsTypeUnknown: 1 });
  });

  it('한글·워드: <img> 없이 VML(v:imagedata)로만 온 그림도 자리 표시를 남긴다. 저절로 붙은 설명은 버린다', () => {
    const { saved, report } = paste(
      '<html xmlns:v="urn:schemas-microsoft-com:vml"><body><p class=MsoNormal>위 문단</p>' +
        '<p class=MsoNormal><!--[if gte vml 1]><v:shape><v:imagedata src="file:///C:/a.png" o:title="조직도"/></v:shape><![endif]--></p>' +
        '<p class=MsoNormal><!--[if gte vml 1]><v:shape><v:imagedata src="file:///C:/b.png" o:title="EMB0000abcd"/></v:shape><![endif]--></p>' +
        '<p class=MsoNormal><img src="file:///C:/c.gif" alt="그림입니다.&#13;원본 그림의 이름: c.png"></p>' +
        '<p class=MsoNormal>아래 문단</p></body></html>',
    );

    expect(saved).toBe(
      '<p>위 문단</p><img data-kasl-missing-image="" alt="조직도"><img data-kasl-missing-image="">' +
        '<img data-kasl-missing-image=""><p>아래 문단</p>',
    );
    expect(report.imagesDropped).toBe(3);
  });

  it('위·아래 첨자(태그와 스타일 모두)는 일반 글자가 되고 그것을 센다', () => {
    const { saved, report } = paste(
      '<p>m<sup>2</sup>와 H<sub>2</sub>O, 각주<span style="vertical-align:super">1</span></p>',
    );

    expect(saved).toBe('<p>m2와 H2O, 각주1</p>');
    expect(report.supSub).toBe(3);
  });

  it('웹 페이지의 script·style·iframe·svg·폼 요소는 글자째 버린다', () => {
    const { html } = cleanPastedHTML(
      '<meta charset="utf-8"><script>alert(1)</script><style>p{color:red}</style><p>본문</p>' +
        '<iframe src="https://example.org/ad"></iframe><svg><text>그림 글자</text></svg><select><option>고르기</option></select>',
    );

    expect(html).toBe('<p>본문</p>');
  });
});

describe('정리 규칙', () => {
  it('이 에디터에서 복사한 것은 정리하지 않는다', () => {
    const internal = '<p data-pm-slice="1 1 []"><span data-kasl-color="#b42318">가</span></p>';

    expect(cleanPastedHTML(internal).html).toBe(internal);
  });

  it('밖에서 온 data-kasl-* 속성(파일 id, 색)은 지운다', () => {
    const { html } = cleanPastedHTML(
      '<p><span data-kasl-color="#ffff00">노랑</span></p><img data-kasl-file="f_999">' +
        '<div data-kasl-video="youtube" data-video-id="abcdefgh">대본</div>',
    );

    expect(html).not.toMatch(/data-kasl-(file|color|video)|f_999/);
    expect(html).toContain('노랑');
    expect(html).toContain('대본');
  });

  it('글자 색: 대비가 기준을 넘는 색만 가져오고, 검정·회색·링크·제목의 색은 조용히 버린다', () => {
    const { html, report } = cleanPastedHTML(
      '<p><span style="color:#c00000">진한 빨강</span> <span style="color:#ffcc00">노랑</span> ' +
        '<span style="color:rgb(0, 0, 255)">파랑</span> <span style="color:#333">회색</span> ' +
        '<font color="#0b6b3a">초록</font> <a href="https://example.org" style="color:#c00000">링크</a></p>' +
        '<h2 style="color:#c00000">제목</h2>',
    );

    expect(html).toContain('<span data-kasl-color="#c00000">진한 빨강</span>');
    expect(html).toContain('<span data-kasl-color="#0000ff">파랑</span>');
    expect(html).toContain('<span data-kasl-color="#0b6b3a">초록</span>');
    expect(html).not.toMatch(/ffcc00|#333|style=/);
    expect(html.match(/data-kasl-color/g)?.length).toBe(3);
    expect(report).toMatchObject({ colorsKept: 3, colorsDropped: 1 });
  });

  it('색 값 읽기: #rgb, #rrggbb, rgb(), 투명·자동은 없음', () => {
    expect(toHex('#abc')).toBe('#aabbcc');
    expect(toHex('#A1B2C3')).toBe('#a1b2c3');
    expect(toHex('rgb(255, 0, 16)')).toBe('#ff0010');
    expect(toHex('rgba(255, 0, 16, 0.5)')).toBeNull();
    expect(toHex('windowtext')).toBeNull();
    expect(toHex('transparent')).toBeNull();
    expect(toHex('')).toBeNull();
  });

  it('링크: http·https·mailto·tel만 남기고 그 밖은 글자만 남긴다', () => {
    const { html, report } = cleanPastedHTML(
      '<p><a href="https://a.example/">가</a><a href="mailto:a@example.org">나</a><a href="tel:02-000-0000">다</a>' +
        '<a href="javascript:alert(1)">라</a><a href="file:///C:/a.docx">마</a><a href="/relative">바</a><a name="_Toc1">사</a></p>',
    );

    expect(html.match(/<a /g)?.length).toBe(3);
    expect(html).not.toMatch(/javascript:|file:|relative/);
    for (const text of ['라', '마', '바', '사']) expect(html).toContain(text);
    expect(report.linksUnwrapped).toBe(3);
  });

  it('워드: 지운 글자(변경 내용 추적)와 메모는 빼고, 번호 붙은 제목의 번호는 글자로 남긴다', () => {
    const { html } = cleanPastedHTML(
      '<html xmlns:w="urn:schemas-microsoft-com:office:word"><body>' +
        '<p class=MsoNormal>남는 글자<del>지운 글자</del><span class=MsoCommentReference>[a1]</span></p>' +
        "<h1 style='mso-list:l0 level1 lfo1'><span style='mso-list:Ignore'>1.<span>&nbsp;&nbsp;</span></span>개요</h1>" +
        '</body></html>',
    );

    expect(html).toContain('남는 글자');
    expect(html).not.toMatch(/지운 글자|\[a1\]/);
    expect(throughEditor(html)).toContain('<h2>1. 개요</h2>');
  });

  it('제목 단계가 많으면 순서만 지켜 2~4로 줄이고 알린다. 범위 안이면 건드리지 않는다', () => {
    const many = cleanPastedHTML('<h1>가</h1><h2>나</h2><h3>다</h3><h4>라</h4><h6>마</h6>');
    const fine = cleanPastedHTML('<h2>가</h2><h4>나</h4>');

    expect(many.html).toBe('<h2>가</h2><h3>나</h3><h4>다</h4><h4>라</h4><h4>마</h4>');
    expect(many.report.headingsMerged).toBe(true);
    expect(fine.html).toBe('<h2>가</h2><h4>나</h4>');
    expect(fine.report.headingMap).toEqual({});
  });

  it('빈 문단은 없애고, 문단 안의 줄 나눔은 하나만 남기고, 특수 공백은 보통 칸으로 바꾼다', () => {
    const { html, report } = cleanPastedHTML(
      '<p>가&nbsp;나<br><br>다<br></p><p>&nbsp;</p><p></p><p>\u3000들여쓴 줄\u200b</p>',
    );

    expect(html).toBe('<p>가 나<br>다</p><p>들여쓴 줄</p>');
    expect(report.emptyBlocksRemoved).toBe(2);
  });

  it('글자만: 탭으로 나뉜 줄이 같은 칸 수로 두 줄 이상일 때만 표가 된다', () => {
    expect(plainToHTML('가\t나\n다\t라').html).toBe(
      '<table><tbody><tr><th>가</th><th>나</th></tr><tr><td>다</td><td>라</td></tr></tbody></table>',
    );
    expect(plainToHTML('가\t나\n다').html).toBe('<p>가 나</p><p>다</p>');
    expect(plainToHTML('가\t나\n다\t라\t마').html).toBe('<p>가 나</p><p>다 라 마</p>');
  });
});

describe('결과 알림 문장', () => {
  it('첫 문장은 출처와 함께 "붙여 넣었습니다", 나머지는 넣지 못한 것과 더 채워야 할 것', () => {
    const { report } = paste(fixture('excel-range.html'));

    expect(describeReport(report, t)).toEqual([
      '엑셀에서 복사한 내용을 붙여 넣었습니다.',
      '표 1개에 제목이 필요합니다. 표 안에서 Alt+Enter로 입력해 주세요.',
      '표 1개의 첫 행을 제목 행으로 지정했습니다. 제목 행이 아니면 해제해 주세요.',
    ]);
  });

  it('출처를 모르면 "붙여 넣었습니다"만, 제목 단계를 맞춘 것과 이미지 수를 알린다', () => {
    const lines = describeReport(paste(fixture('web-page.html')).report, t);

    expect(lines[0]).toBe('붙여 넣었습니다.');
    expect(lines).toContain('표 안의 표 1개는 풀어서 글자로 추가했습니다.');
    expect(lines).toContain(
      '이미지 2개는 붙여 넣지 못했습니다. 해당 위치에 표시를 남겼으니 이미지를 업로드해 교체해 주세요.',
    );
    expect(lines).toContain(
      '제목 단계를 맞췄습니다: 제목 1 → 대제목, 제목 2 → 중제목, 제목 5 → 소제목.',
    );
  });

  it('가나다·①·a 번호의 목록은 1, 2, 3이 되었다고 알리고, 원래 1, 2, 3인 목록은 알리지 않는다', () => {
    const item = (list: string, marker: string) =>
      `<p class="MsoNormal" style="mso-list:${list} level1 lfo1"><span style="mso-list:Ignore">${marker}<span>&nbsp;</span></span>항목</p>`;
    const renumbered = (html: string) => cleanPastedHTML(html).report.listsRenumbered;

    expect(renumbered(item('l0', '가.') + item('l0', '나.'))).toBe(1);
    expect(renumbered(`${item('l0', '①')}<p>사이 글</p>${item('l1', 'a)')}`)).toBe(2);
    expect(renumbered(item('l0', '1.') + item('l0', '2.'))).toBe(0);
    expect(renumbered('<ol type="a"><li>항목</li></ol>')).toBe(1);
    expect(renumbered('<ol><li style="list-style-type:lower-roman">항목</li></ol>')).toBe(1);
    expect(renumbered('<ol style="list-style-type:decimal"><li>항목</li></ol>')).toBe(0);
    expect(cleanPastedHTML(fixture('word-online-chrome.html')).report.listsRenumbered).toBe(1);
    expect(describeReport(cleanPastedHTML(item('l0', '가.')).report, t)).toContain(
      '목록 1개는 번호 모양(가나다, ①, a 등)이 1, 2, 3으로 변경되었습니다. 본문에 "나.항"처럼 번호로 가리킨 곳이 있으면 확인해 주세요.',
    );
  });

  it('영어 사전은 수에 따라 문장이 달라진다', () => {
    const en = translator('en');
    const { report } = paste(fixture('web-page.html'));

    const lines = describeReport(report, en);

    expect(lines[0]).toBe('Pasted.');
    expect(lines).toContain('1 nested table was flattened into text.');
    expect(lines.some((line) => line.startsWith('2 images could not be pasted.'))).toBe(true);
  });
});

describe('다른 글에서 복사한 이미지', () => {
  const UUID = '0b9f4c1e-7d2a-4e8b-9c3f-5a6d7e8f9012';

  it('media 주소 모양이면 파일 id를 읽고, 아니면 읽지 않는다', () => {
    expect(mediaFileIdOf(`https://www.example.org/media/2026/12/${UUID}/image.jpg`)).toBe(UUID);
    expect(mediaFileIdOf(`/media/2026/12/${UUID.toUpperCase()}/480.png?v=1`)).toBe(UUID);
    expect(mediaFileIdOf(`https://www.example.org/media/2026/12/${UUID}/image.gif`)).toBeNull();
    expect(mediaFileIdOf('file:///C:/a.png')).toBeNull();
    expect(mediaFileIdOf(`https://www.example.org/media/${UUID}/image.jpg`)).toBeNull();
    expect(mediaFileIdOf(null)).toBeNull();
  });

  it('이 사이트의 이미지는 원본 id를 실은 자리 표시로 바꾸고 사본을 만들 수로 센다', () => {
    const { html, report } = cleanPastedHTML(
      `<p>안내</p><img alt="포스터" src="https://www.example.org/media/2026/12/${UUID}/image.png">` +
        '<img alt="다른 곳" src="https://cdn.example.com/a.png">',
    );

    expect(html).toContain(`data-kasl-copy-from="${UUID}"`);
    expect(html.match(/data-kasl-missing-image/g)).toHaveLength(2);
    // 저장본에는 원본 id가 나가지 않는다(자리 표시는 그대로 남아 저장을 막는다)
    expect(
      paste(`<img alt="포스터" src="https://www.example.org/media/2026/12/${UUID}/image.png">`)
        .saved,
    ).toBe('<img data-kasl-missing-image="" alt="포스터">');
    expect(report.imagesToCopy).toBe(1);
    expect(report.imagesDropped).toBe(1);
    expect(describeReport(report, t)).toContain(
      '다른 글의 이미지 1개는 이 글에 사용할 사본을 만들고 있습니다. 끝나면 다시 알려 드립니다.',
    );
  });

  it('클립보드가 실어 보낸 자리 표시의 원본 id는 믿지 않는다', () => {
    const { html, report } = cleanPastedHTML(
      '<p>글</p><img data-kasl-missing-image="" data-kasl-copy-from="f_101" src="https://cdn.example.com/a.png">',
    );

    expect(html).not.toContain('f_101');
    expect(report.imagesToCopy).toBe(0);
  });

  it('영어 사전은 수에 따라 문장이 달라진다', () => {
    const report = { ...paste('<p>x</p>').report, imagesToCopy: 2 };

    expect(describeReport(report, translator('en'))).toContain(
      'Copies of 2 images from other posts are being made for this post. You will be told when they are done.',
    );
  });
});

describe('이미지를 받지 않는 본문', () => {
  const textOnly = (raw: string) => {
    const cleaned = cleanPastedHTML(raw, { images: false });
    return { saved: throughEditor(cleaned.html), report: cleaned.report };
  };

  it('글자와 표는 넣고 이미지는 자리 표시 없이 뺀 뒤 몇 개를 뺐는지 알린다', () => {
    const { saved, report } = textOnly(
      '<p>앞<img src="file:///C:/a.png" alt="조직도">뒤</p><p><img src="https://cdn.example.com/b.png"></p>' +
        `<p><img src="https://www.example.org/media/2026/12/0f8fad5b-d9cb-469f-a165-70867728950e/image.png"></p><p>끝</p>`,
    );

    expect(saved).toBe('<p>앞뒤</p><p>끝</p>');
    expect(report).toMatchObject({ imagesOmitted: 3, imagesDropped: 0, imagesToCopy: 0 });
    expect(describeReport(report, t)).toEqual([
      '붙여 넣었습니다.',
      '이미지 3개는 추가하지 않았습니다. 이 본문에는 이미지를 포함할 수 없습니다.',
    ]);
  });

  it.each(['word-desktop.html', 'hwp-basic.html'])(
    '%s: 떠 있는 그림(VML)도 빼고 글자는 그대로 둔다',
    (name) => {
      const raw = fixture(name);
      const { saved, report } = textOnly(raw);

      expect(saved).not.toContain('<img');
      expect(savedText(saved)).toBe(sourceText(raw));
      expect(report.imagesOmitted).toBe(1);
    },
  );
});
