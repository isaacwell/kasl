// @vitest-environment jsdom
/*
 * 에디터가 서버 정화와 맞추는 규칙. 서버가 정화하면 달라지는 저장본을 에디터가 내지 않는지 본다:
 * 칸 안 목록 항목의 블록과 표, 링크 주소, 빈칸 정리, 그리고 이미지 바로 뒤에 넣는 블록.
 * 저장본의 견본은 `editor-output.test.ts`가, 서버 쪽은 `HtmlSanitizerTest`가 본다.
 */
import { Editor, type JSONContent } from '@tiptap/core';
import { NodeSelection } from '@tiptap/pm/state';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { HREF_RE, checkAllowlist } from '../src/editor/allowlist.ts';
import { DEFAULT_CONTENT_BACKGROUND } from '../src/editor/contrast.ts';
import {
  type CellFixKind,
  type ExtensionContext,
  buildExtensions,
  insertBlock,
} from '../src/editor/extensions.ts';
import { translator } from '../src/editor/i18n.ts';
import { cleanLabel, cleanTranscript, lint, toSavedHtml } from '../src/editor/lint.ts';
import { cleanPastedHTML } from '../src/editor/paste.ts';

const t = translator('ko');
const editors: Editor[] = [];

afterEach(() => {
  for (const editor of editors.splice(0)) editor.destroy();
  vi.useRealTimers();
});

function createEditor(
  content: string | JSONContent,
  onCellContentFixed?: (kinds: readonly CellFixKind[]) => void,
): Editor {
  const context: ExtensionContext = {
    t,
    background: DEFAULT_CONTENT_BACKGROUND,
    getImageSource: () => new Promise(() => undefined),
    descriptions: new Map([['f_1', { altState: 'DECORATIVE', alt: '', longDescription: '' }]]),
    fileNames: new Map(),
    knownFiles: new Set(['f_1']),
    onRequestEdit: () => undefined,
    onRequestReplace: () => undefined,
    onPaste: () => undefined,
    onImageFiles: () => undefined,
    onRowAdded: () => undefined,
    onMarkToggled: () => undefined,
    ...(onCellContentFixed === undefined ? {} : { onCellContentFixed }),
  };
  const editor = new Editor({
    element: document.createElement('div'),
    extensions: buildExtensions(context),
    content,
    injectCSS: false,
  });
  editors.push(editor);
  return editor;
}

const saved = (editor: Editor) => toSavedHtml(editor.getHTML());
const errors = (editor: Editor) =>
  lint(editor.state.doc, t)
    .filter((issue) => issue.level === 'error')
    .map((issue) => issue.code);

const text = (value: string): JSONContent => ({ type: 'text', text: value });
const p = (value?: string): JSONContent => ({
  type: 'paragraph',
  ...(value === undefined ? {} : { content: [text(value)] }),
});
const li = (...content: JSONContent[]): JSONContent => ({ type: 'listItem', content });
const ul = (...items: JSONContent[]): JSONContent => ({ type: 'bulletList', content: items });
const video = (videoId: string, transcript = ''): JSONContent => ({
  type: 'kaslVideo',
  attrs: {
    provider: 'youtube',
    videoId,
    title: '안내 영상',
    sound: 'speech',
    hasCaptions: true,
    description: 'in-audio',
    transcript,
  },
});
const table = (title: string, ...cellContent: JSONContent[]): JSONContent => ({
  type: 'table',
  attrs: { title, summary: '' },
  content: [{ type: 'tableRow', content: [{ type: 'tableHeader', content: cellContent }] }],
});
const doc = (...content: JSONContent[]): JSONContent => ({ type: 'doc', content });

/** 칸 안 목록의 항목에 제목·인용·구분선·동영상이 든 문서(그런 본문을 불러온 상황) */
const CELL_BLOCKS = doc(
  table(
    '칸 안 목록',
    ul(
      li(
        p('항목'),
        { type: 'heading', attrs: { level: 3, lang: 'en' }, content: [text('Heading')] },
        { type: 'blockquote', content: [p('항목 안 인용')] },
        { type: 'horizontalRule' },
        video('incell00001', '칸 안 동영상의 대본'),
      ),
    ),
  ),
  p('표 다음'),
);

describe('칸 안 목록의 항목 (칸 안에는 문단·목록·이미지만)', () => {
  it('불러온 본문에 제목·인용·구분선·동영상이 있으면 저장 전 검사가 오류로 막는다', () => {
    const editor = createEditor(CELL_BLOCKS);

    expect(errors(editor)).toEqual(['cellBlock', 'cellBlock', 'cellBlock', 'cellBlock']);
    const messages = lint(editor.state.doc, t).map((issue) => issue.message);
    expect(messages[0]).toBe(
      '표의 셀 안에는 제목을 추가할 수 없습니다. 표 밖으로 이동하거나 삭제해 주세요.',
    );
    expect(messages.join(' ')).toMatch(/인용.*구분선.*동영상/);
    // 프론트 허용 목록도 같은 것을 잡는다
    expect(checkAllowlist(saved(editor))).toEqual([
      '<h3> in a table cell',
      '<blockquote> in a table cell',
      '<hr> in a table cell',
      '<div> in a table cell',
    ]);
  });

  it('칸 안 항목 속 표는 허용 목록이 잡을 뿐 아니라 저장도 막는다', () => {
    const editor = createEditor(
      doc(table('바깥 표', ul(li(p('항목'), table('안쪽 표', p('안쪽 칸')))))),
    );

    expect(errors(editor)).toEqual(['nestedTable']);
    expect(checkAllowlist(saved(editor))).toContain('nested table');
    expect(lint(editor.state.doc, t)[0]?.message).toMatch(/표 안에는 표를 추가할 수 없습니다/);
  });

  it('표 밖의 목록 항목에는 제목·인용·구분선·동영상을 그대로 둘 수 있다', () => {
    const editor = createEditor(
      doc(
        ul(
          li(
            p('항목'),
            { type: 'heading', attrs: { level: 3 }, content: [text('제목')] },
            { type: 'blockquote', content: [p('인용')] },
            { type: 'horizontalRule' },
            video('listed00001'),
          ),
        ),
      ),
    );

    expect(errors(editor)).toEqual([]);
    expect(checkAllowlist(saved(editor))).toEqual([]);
  });

  it('편집하면 에디터가 글자를 잃지 않는 쪽으로 고친다: 제목은 문단, 인용은 풀고, 구분선은 빼고, 동영상은 표 뒤로', () => {
    vi.useFakeTimers();
    const fixed = vi.fn();
    const editor = createEditor(CELL_BLOCKS, fixed);

    // 아무 변경이나 일어나면 칸 규칙이 돈다
    editor.commands.insertContentAt(editor.state.doc.content.size, p('끝'));
    vi.runAllTimers();

    expect(saved(editor)).toBe(
      '<table><caption><span data-kasl-table-title="">칸 안 목록</span></caption><tbody><tr><th><ul><li>' +
        '<p>항목</p><p lang="en">Heading</p><p>항목 안 인용</p></li></ul></th></tr></tbody></table>' +
        '<div data-kasl-video="youtube" data-video-id="incell00001" data-title="안내 영상" data-sound="speech" data-captions="true" data-description="in-audio">칸 안 동영상의 대본</div>' +
        '<p>표 다음</p><p>끝</p>',
    );
    expect(errors(editor)).toEqual([]);
    expect(checkAllowlist(saved(editor))).toEqual([]);
    expect(fixed).toHaveBeenCalledExactlyOnceWith(['heading', 'blockquote', 'rule', 'video']);
  });

  it('칸 안 항목 속 표는 제목과 칸의 내용을 문단으로 푼다', () => {
    const editor = createEditor(
      doc(
        table('바깥 표', ul(li(p('항목'), table('안쪽 표', p('안쪽 칸'), ul(li(p('안쪽 항목'))))))),
      ),
    );

    editor.commands.insertContentAt(editor.state.doc.content.size, p('끝'));

    expect(saved(editor)).toBe(
      '<table><caption><span data-kasl-table-title="">바깥 표</span></caption><tbody><tr><th><ul><li>' +
        '<p>항목</p><p>안쪽 표</p><p>안쪽 칸</p><ul><li><p>안쪽 항목</p></li></ul></li></ul></th></tr></tbody></table>' +
        '<p>끝</p>',
    );
    expect(errors(editor)).toEqual([]);
  });

  it('칸 안 항목에서 제목 단추를 눌러도 제목이 되지 않는다', () => {
    const editor = createEditor(doc(table('표', ul(li(p('항목'))))));
    let inside = -1;
    editor.state.doc.descendants((node, pos) => {
      if (node.isText && node.text === '항목') inside = pos;
    });
    editor.commands.setTextSelection(inside + 1);

    editor.commands.setHeading({ level: 2 });

    // 제목 명령은 목록을 먼저 푼다. 칸에는 제목이 올 수 없어 문단으로 남는다
    expect(saved(editor)).toContain('<p>항목</p>');
    expect(saved(editor)).not.toContain('<h2>');
    expect(errors(editor)).toEqual([]);
  });
});

describe('링크 주소 (주소 전체를 본다)', () => {
  it('빈칸·제어 문자가 들었거나 /\\로 시작하는 주소는 링크가 아니다', () => {
    for (const href of [
      'https://example.org/a?b=1&c=2#d',
      'http://example.org/',
      'mailto:help@example.org?subject=%EB%AC%B8',
      'tel:+82-2-000-0000',
      '/소개/오시는길?탭=버스',
      '/',
      '#top',
      'HTTPS://EXAMPLE.ORG/A',
    ]) {
      expect(HREF_RE.test(href), href).toBe(true);
    }
    for (const href of [
      '/files/annual report.pdf',
      'https://example.org/a b',
      'https://example.org/\ttab',
      'https://example.org/line\nbreak',
      '/\\other.example/path',
      '//other.example/path',
      'https://example.org/\u0000',
      'https://example.org/\u007f',
      ' /leading',
      'javascript:alert(1)',
      '',
    ]) {
      expect(HREF_RE.test(href), JSON.stringify(href)).toBe(false);
    }
  });

  it('checkAllowlist가 주소 전체로 잡는다', () => {
    expect(checkAllowlist('<p><a href="/files/annual report.pdf">가</a></p>')).toHaveLength(1);
    expect(checkAllowlist('<p><a href="/\\other.example/path">가</a></p>')).toHaveLength(1);
    expect(checkAllowlist('<p><a href="/files/annual-report.pdf">가</a></p>')).toEqual([]);
  });

  it('그런 주소의 링크가 문서에 있으면 저장 전 검사가 오류로 막는다', () => {
    const link = (href: string, value: string): JSONContent => ({
      type: 'text',
      text: value,
      marks: [{ type: 'link', attrs: { href, newWindow: false } }],
    });
    const editor = createEditor(
      doc(
        { type: 'paragraph', content: [link('/files/annual report.pdf', '빈칸이 든 주소')] },
        { type: 'paragraph', content: [link('/\\other.example/path', '역빗금 주소')] },
        { type: 'paragraph', content: [link('/files/annual-report.pdf', '바른 주소')] },
      ),
    );

    expect(errors(editor)).toEqual(['linkInvalid', 'linkInvalid']);
    expect(lint(editor.state.doc, t)[0]?.message).toMatch(
      /^링크 "빈칸이 든 주소"의 주소를 사용할 수 없습니다/,
    );
  });

  it('저장본을 불러올 때 그런 주소의 링크는 풀리고 글자만 남는다(서버의 정화와 같다)', () => {
    const editor = createEditor(
      '<p><a href="/files/annual report.pdf">빈칸이 든 주소</a></p>' +
        '<p><a href="/\\other.example/path">역빗금으로 시작하는 주소</a></p><p><a href="/ok">바른 주소</a></p>',
    );

    expect(saved(editor)).toBe(
      '<p>빈칸이 든 주소</p><p>역빗금으로 시작하는 주소</p><p><a href="/ok">바른 주소</a></p>',
    );
  });

  it('붙여 넣은 글의 빈칸이 든 주소도 링크를 풀고 센다', () => {
    const cleaned = cleanPastedHTML(
      '<p><a href="https://example.org/a b">빈칸</a> <a href="https://example.org/ok">바른</a></p>',
      { background: '#ffffff' },
    );

    expect(cleaned.html).not.toContain('a b');
    expect(cleaned.html).toContain('href="https://example.org/ok"');
    expect(cleaned.report.linksUnwrapped).toBe(1);
  });
});

describe('저장본의 빈칸 정리 (toSavedHtml)', () => {
  it('블록 앞뒤의 빈칸을 떼고 이어진 빈칸·탭·줄바꿈을 한 칸으로 한다(꾸밈의 경계를 넘어서도)', () => {
    expect(toSavedHtml('<p> 가  나\t다\n라 </p>')).toBe('<p>가 나 다 라</p>');
    expect(toSavedHtml('<p><strong>가 </strong> 나</p>')).toBe('<p><strong>가 </strong>나</p>');
    expect(toSavedHtml('<p><strong> 가 </strong></p>')).toBe('<p><strong>가</strong></p>');
    expect(toSavedHtml('<p>가 <br> 나</p>')).toBe('<p>가 <br>나</p>');
    expect(toSavedHtml('<h2>제목 </h2><ul><li><p> 항목</p></li></ul>')).toBe(
      '<h2>제목</h2><ul><li><p>항목</p></li></ul>',
    );
  });

  it('빈칸뿐인 꾸밈은 꾸밈째 떼고, 빈칸뿐인 문단은 빈 문단이 된다(끝이면 뗀다)', () => {
    expect(toSavedHtml('<p><strong> </strong>가</p>')).toBe('<p>가</p>');
    expect(toSavedHtml('<p><a href="/a"><em> </em></a>가</p>')).toBe('<p>가</p>');
    expect(toSavedHtml('<p>가</p><p> </p><p>나</p><p> </p>')).toBe('<p>가</p><p></p><p>나</p>');
  });

  it('줄바꿈 없는 공백은 사용자가 넣은 글자라 그대로 둔다', () => {
    expect(toSavedHtml('<p>&nbsp;가&nbsp;&nbsp;나 &nbsp;</p>')).toBe(
      '<p>&nbsp;가&nbsp;&nbsp;나 &nbsp;</p>',
    );
  });

  it('끝의 빈 문단은 lang이 있어도 떼고, 가운데의 것은 둔다', () => {
    expect(toSavedHtml('<p>글</p><p lang="en"></p>')).toBe('<p>글</p>');
    expect(toSavedHtml('<p>글</p><p></p><p lang="en"></p><p lang="ja"></p>')).toBe('<p>글</p>');
    expect(toSavedHtml('<p lang="en"></p><p>글</p>')).toBe('<p lang="en"></p><p>글</p>');
    expect(toSavedHtml('<p></p>')).toBe('');
  });

  it('표 제목·요약: 이어진 빈칸은 한 칸, 앞뒤 빈칸은 뗀다. 줄바꿈 없는 공백은 그대로', () => {
    expect(cleanLabel('  빈칸  둘과\t탭\n줄 ')).toBe('빈칸 둘과 탭 줄');
    expect(cleanLabel('줄바꿈 없는  공백')).toBe('줄바꿈 없는  공백');
    expect(
      toSavedHtml(
        '<table><caption><span data-kasl-table-title=""> 빈칸  둘 </span></caption>' +
          '<tbody><tr><th><p>칸</p></th></tr></tbody></table>',
      ),
    ).toBe(
      '<table><caption><span data-kasl-table-title="">빈칸 둘</span></caption>' +
        '<tbody><tr><th><p>칸</p></th></tr></tbody></table>',
    );
  });

  it('동영상 대본: 앞뒤의 빈칸과 빈 줄만 떼고 가운데의 줄 나눔과 빈칸은 그대로 둔다', () => {
    expect(cleanTranscript('\n\n  첫째 줄\r\n둘째  줄\r\n\n넷째 줄 \n\n')).toBe(
      '첫째 줄\n둘째  줄\n\n넷째 줄',
    );
    expect(cleanTranscript(' \n\t')).toBe('');
  });

  it('정리할 것이 없는 저장본은 한 글자도 바꾸지 않는다', () => {
    const html =
      '<p>보통 글자와 <strong>굵은 글자</strong>, <a href="/a?b=1&amp;c=2">링크 &amp; &lt;글자&gt;</a>.</p>' +
      '<img data-kasl-file="f_1"><hr><p></p><p>끝</p>';

    expect(toSavedHtml(html)).toBe(html);
  });
});

describe('이미지·동영상 바로 뒤에 블록 넣기', () => {
  const IMAGE: JSONContent = {
    type: 'kaslImage',
    attrs: { fileId: 'f_1', altState: 'DECORATIVE', alt: '', longDesc: '' },
  };

  it('이미지를 고른 채로 동영상을 넣어도 이미지가 동영상으로 바뀌지 않는다(그 뒤에 들어간다)', () => {
    const editor = createEditor(doc(p('앞'), IMAGE, p('뒤')));
    let imagePos = -1;
    editor.state.doc.descendants((node, pos) => {
      if (node.type.name === 'kaslImage') imagePos = pos;
    });
    editor.view.dispatch(
      editor.state.tr.setSelection(NodeSelection.create(editor.state.doc, imagePos)),
    );

    expect(insertBlock(editor, video('after000001'))).toBe(true);

    expect(saved(editor)).toBe(
      '<p>앞</p><img data-kasl-file="f_1">' +
        '<div data-kasl-video="youtube" data-video-id="after000001" data-title="안내 영상" data-sound="speech" data-captions="true" data-description="in-audio"></div><p>뒤</p>',
    );
  });

  it('방금 넣은 이미지 바로 뒤에 동영상을 넣어도 이미지가 남는다', () => {
    const editor = createEditor(doc(p('앞')));
    editor.commands.setTextSelection(editor.state.doc.content.size - 1);

    expect(insertBlock(editor, IMAGE)).toBe(true);
    expect(insertBlock(editor, video('after000002'))).toBe(true);
    expect(insertBlock(editor, IMAGE)).toBe(true);

    expect(saved(editor)).toBe(
      '<p>앞</p><img data-kasl-file="f_1">' +
        '<div data-kasl-video="youtube" data-video-id="after000002" data-title="안내 영상" data-sound="speech" data-captions="true" data-description="in-audio"></div>' +
        '<img data-kasl-file="f_1">',
    );
  });

  it('붙여넣지 못한 이미지의 자리 표시를 고른 채로 넣으면 그 자리를 대신한다', () => {
    const editor = createEditor(doc(p('앞'), { type: 'kaslMissingImage', attrs: { alt: '' } }));
    let missing = -1;
    editor.state.doc.descendants((node, pos) => {
      if (node.type.name === 'kaslMissingImage') missing = pos;
    });
    editor.view.dispatch(
      editor.state.tr.setSelection(NodeSelection.create(editor.state.doc, missing)),
    );

    expect(insertBlock(editor, IMAGE)).toBe(true);

    expect(saved(editor)).toBe('<p>앞</p><img data-kasl-file="f_1">');
  });

  it('글자 위치에서는 그 자리에 넣는다', () => {
    const editor = createEditor(doc(p('앞')));
    editor.commands.setTextSelection(editor.state.doc.content.size - 1);

    expect(insertBlock(editor, video('plain000001'))).toBe(true);

    expect(saved(editor)).toBe(
      '<p>앞</p><div data-kasl-video="youtube" data-video-id="plain000001" data-title="안내 영상" data-sound="speech" data-captions="true" data-description="in-audio"></div>',
    );
  });
});
