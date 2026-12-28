// @vitest-environment jsdom
import { Editor } from '@tiptap/core';
import { NodeSelection, TextSelection } from '@tiptap/pm/state';
import { afterEach, describe, expect, it } from 'vitest';
import { checkAllowlist } from '../src/editor/allowlist.ts';
import { DEFAULT_CONTENT_BACKGROUND } from '../src/editor/contrast.ts';
import {
  BLOCK_TYPES,
  blockTypeName,
  blockTypeTexts,
  headingName,
} from '../src/editor/block-type.ts';
import { blockTypeOf, describeBlock, describeFormat } from '../src/editor/describe.ts';
import { type ExtensionContext, buildExtensions } from '../src/editor/extensions.ts';
import { translator } from '../src/editor/i18n.ts';
import { collectImages, lint, toSavedHtml } from '../src/editor/lint.ts';
import type { EditorImageDescription } from '../src/editor/types.ts';

const t = translator('ko');
const editors: Editor[] = [];

afterEach(() => {
  for (const editor of editors.splice(0)) editor.destroy();
});

function createContext(images: readonly EditorImageDescription[] = []): ExtensionContext {
  return {
    t,
    background: DEFAULT_CONTENT_BACKGROUND,
    // 주소를 받지 않는 채로 둔다(테스트는 그림을 그리지 않는다)
    getImageSource: () => new Promise(() => undefined),
    descriptions: new Map(
      images.map((image) => [
        image.fileId,
        { altState: image.altState, alt: image.alt, longDescription: image.longDescription },
      ]),
    ),
    fileNames: new Map([['f_101', 'poster-2026.png']]),
    knownFiles: new Set(images.map((image) => image.fileId)),
    onRequestEdit: () => undefined,
    onRequestReplace: () => undefined,
    onPaste: () => undefined,
    onImageFiles: () => undefined,
    onRowAdded: () => undefined,
    onMarkToggled: () => undefined,
  };
}

/** 본문을 불러온 에디터 (화면 없이 문서 구조와 직렬화만 쓴다) */
function createEditor(html: string, images: readonly EditorImageDescription[] = []): Editor {
  const editor = new Editor({
    element: document.createElement('div'),
    extensions: buildExtensions(createContext(images)),
    content: html,
    injectCSS: false,
  });
  editors.push(editor);
  return editor;
}

const saved = (editor: Editor) => toSavedHtml(editor.getHTML());
const codes = (editor: Editor) =>
  lint(editor.state.doc, t, { fileName: (id) => (id === 'f_101' ? 'poster-2026.png' : undefined) })
    .map((issue) => `${issue.level}:${issue.code}`)
    .sort();

const RICH =
  '<h2>사업 안내</h2>' +
  '<p>첫 문단 <strong>굵게</strong> <em>기울임</em> <a href="/about">소개</a> ' +
  '<a href="https://example.org/" target="_blank" rel="noopener noreferrer">바깥</a> ' +
  '<span data-kasl-color="#0a5c36"><span lang="en">green</span></span><br>둘째 줄</p>' +
  '<h3 lang="en">Schedule</h3><h4>세부</h4>' +
  '<ul><li><p>하나</p><ol start="3"><li><p>셋</p></li></ol></li><li><p>둘</p></li></ul>' +
  '<blockquote lang="ja"><p>引用</p></blockquote><hr>' +
  '<table><caption><span data-kasl-table-title="">일정</span>' +
  '<span data-kasl-table-summary="">첫 행은 요일</span></caption><tbody>' +
  '<tr><th colspan="2"><p>월</p></th></tr>' +
  '<tr><td rowspan="2"><p>오전</p></td><td><p>회의</p><ul><li><p>안건</p></li></ul></td></tr>' +
  '<tr><td><img data-kasl-file="f_101"></td></tr></tbody></table>' +
  '<img data-kasl-file="f_102">' +
  '<div data-kasl-video="youtube" data-video-id="dQw4w9WgXcQ" data-title="행사 안내" data-sound="speech" ' +
  'data-captions="true" data-description="in-audio">대본 한 줄</div>';

const IMAGES: EditorImageDescription[] = [
  { fileId: 'f_101', altState: 'DECORATIVE', alt: '', longDescription: '' },
  { fileId: 'f_102', altState: 'DESCRIBED', alt: '행사장 전경', longDescription: '긴 설명' },
];

describe('저장 형식의 왕복', () => {
  it('저장본을 불러와 다시 저장해도 글자 하나 바뀌지 않는다', () => {
    const editor = createEditor(RICH, IMAGES);

    const first = saved(editor);
    const second = saved(createEditor(first, collectImages(editor.state.doc)));

    expect(first).toBe(RICH);
    expect(second).toBe(RICH);
  });

  it('저장본은 허용 목록 안에 있고 검사에 걸리는 것이 없다', () => {
    const editor = createEditor(RICH, IMAGES);

    expect(checkAllowlist(saved(editor))).toEqual([]);
    expect(codes(editor)).toEqual([]);
  });

  it('이미지 설명은 HTML이 아니라 목록으로 나가고, 불러올 때 목록에서 채운다', () => {
    const editor = createEditor(RICH, IMAGES);

    expect(saved(editor)).not.toMatch(/alt=|src=|longdesc|DESCRIBED/);
    expect(collectImages(editor.state.doc)).toEqual(IMAGES);
  });

  it('같은 파일을 두 번 넣어도 설명 목록에는 한 번만 나온다', () => {
    const editor = createEditor(
      '<img data-kasl-file="f_102"><p>가운데</p><img data-kasl-file="f_102">',
      IMAGES,
    );

    expect(collectImages(editor.state.doc)).toEqual([IMAGES[1]]);
  });

  it('끝의 빈 문단은 저장본에서 뗀다. 빈 본문은 빈 글이다', () => {
    expect(saved(createEditor(''))).toBe('');
    expect(saved(createEditor('<p>글</p><p></p><p></p>'))).toBe('<p>글</p>');
    expect(saved(createEditor('<hr>'))).toBe('<hr>');
  });

  it('표의 병합 값 1과 번호 목록의 시작 1은 속성으로 내지 않는다', () => {
    const editor = createEditor(
      '<ol start="1"><li><p>가</p></li></ol>' +
        '<table><caption><span data-kasl-table-title="">표</span></caption><tbody>' +
        '<tr><th colspan="1" rowspan="1"><p>가</p></th></tr></tbody></table>',
    );

    expect(saved(editor)).toBe(
      '<ol><li><p>가</p></li></ol><table><caption><span data-kasl-table-title="">표</span></caption>' +
        '<tbody><tr><th><p>가</p></th></tr></tbody></table>',
    );
  });
});

describe('허용 목록 밖의 것은 문서 구조가 받지 않는다', () => {
  it('style·class·id·스크립트·밑줄·글꼴·받지 않는 주소가 저장본에 남지 않고 글자는 남는다', () => {
    const editor = createEditor(
      '<h1 style="color:red" id="a" class="b">제목</h1><script>alert(1)</script>' +
        '<p onclick="x()" style="margin:0">글<u>밑줄</u><font color="red">색</font>' +
        '<a href="javascript:alert(1)">나쁜 링크</a><a href="ftp://example.org/a">옛 링크</a>' +
        '<a href="//evil.example/x">주소 없는 링크</a></p>' +
        '<ol type="a" start="x"><li>항목</li></ol><iframe src="https://evil.example"></iframe>' +
        '<div class="box"><p>상자 안</p></div>',
    );

    const html = saved(editor);

    expect(checkAllowlist(html)).toEqual([]);
    expect(html).not.toMatch(
      /style=|class=|id=|onclick|script|iframe|<u>|<font|javascript:|ftp:|type=/,
    );
    for (const text of ['제목', '밑줄', '색', '나쁜 링크', '옛 링크', '항목', '상자 안']) {
      expect(html).toContain(text);
    }
  });

  it('표 안의 표는 만들어지지 않는다. 안쪽 표는 밖으로 나오고 글자는 남는다', () => {
    const editor = createEditor(
      '<table><tbody><tr><th><p>밖</p><table><tbody><tr><td>안쪽</td></tr></tbody></table></th></tr></tbody></table>',
    );

    const html = saved(editor);

    expect(checkAllowlist(html)).not.toContain('nested table');
    expect(
      new DOMParser().parseFromString(html, 'text/html').querySelector('td table, th table'),
    ).toBeNull();
    expect(html).toContain('밖');
    expect(html).toContain('안쪽');
  });

  it('주소를 가진 <img>와 형식이 틀린 파일 id는 받지 않는다', () => {
    const editor = createEditor(
      '<p>가</p><img src="https://evil.example/x.png" alt="x" onerror="alert(1)">' +
        '<img data-kasl-file="../../etc/passwd"><img data-kasl-file="f_102">',
    );

    expect(saved(editor)).toBe('<p>가</p><img data-kasl-file="f_102">');
  });

  it('형식이 틀린 색, lang, 동영상 출처는 버린다', () => {
    const editor = createEditor(
      '<p><span data-kasl-color="red">가</span><span data-kasl-color="#0A5C36">나</span>' +
        '<span lang="x">다</span><span lang="en-US">라</span></p>' +
        '<div data-kasl-video="You Tube" data-video-id="a b">마</div>',
    );

    expect(saved(editor)).toBe(
      '<p>가<span data-kasl-color="#0a5c36">나</span>다<span lang="en-US">라</span></p><p>마</p>',
    );
  });

  it('붙여넣기에서 온 이미지 자리 표시는 문서에 남지만 허용 목록 밖이라 저장할 수 없다', () => {
    const editor = createEditor('<p>앞</p><img data-kasl-missing-image="" alt="조직도"><p>뒤</p>');

    expect(saved(editor)).toBe('<p>앞</p><img data-kasl-missing-image="" alt="조직도"><p>뒤</p>');
    expect(checkAllowlist(saved(editor))).not.toEqual([]);
    expect(codes(editor)).toEqual(['error:missingImage']);
  });
});

describe('lint: 콘텐츠 규칙 검사', () => {
  it('표: 제목 없음과 제목 칸 없음은 오류, 제목과 요약이 같으면 경고', () => {
    const noTitle = createEditor('<table><tbody><tr><td><p>가</p></td></tr></tbody></table>');
    const same = createEditor(
      '<table><caption><span data-kasl-table-title="">회비</span><span data-kasl-table-summary="">회비</span></caption>' +
        '<tbody><tr><th><p>가</p></th></tr></tbody></table>',
    );

    expect(codes(noTitle)).toEqual(['error:tableNoHeader', 'error:tableNoTitle']);
    expect(codes(same)).toEqual(['warning:tableSameSummary']);
  });

  it('표: 행·열·칸 수의 상한을 넘으면 오류, 상한을 넘는 병합 값은 읽지 않는다', () => {
    const caption = '<caption><span data-kasl-table-title="">큰 표</span></caption>';
    const header = '<tr><th><p>제목</p></th></tr>';
    const tooLong = createEditor(
      `<table>${caption}<tbody>${header}${'<tr><td><p>칸</p></td></tr>'.repeat(200)}</tbody></table>`,
    );
    const tooWide = createEditor(
      `<table>${caption}<tbody><tr>${'<th><p>제목</p></th>'.repeat(51)}</tr></tbody></table>`,
    );
    const hugeSpan = createEditor(
      `<table>${caption}<tbody><tr><th colspan="999" rowspan="999"><p>제목</p></th><td><p>칸</p></td></tr></tbody></table>`,
    );

    expect(codes(tooLong)).toEqual(['error:tableTooLarge']);
    expect(codes(tooWide)).toEqual(['error:tableTooLarge']);
    expect(codes(hugeSpan)).toEqual([]);
    expect(saved(hugeSpan)).not.toContain('999');
    expect(
      checkAllowlist(
        '<table><tbody><tr><th colspan="51" rowspan="201"><p>가</p></th></tr></tbody></table>',
      ),
    ).not.toEqual([]);
  });

  it('이미지: 설명 상태 없음, 빈 설명, 파일 이름, "사진" 같은 값은 오류', () => {
    const cases: [EditorImageDescription[], string[]][] = [
      [[], ['error:imageNoDescription']],
      [
        [{ fileId: 'f_101', altState: 'DESCRIBED', alt: ' ', longDescription: '' }],
        ['error:imageNoDescription'],
      ],
      [
        [{ fileId: 'f_101', altState: 'DESCRIBED', alt: 'poster-2026.png', longDescription: '' }],
        ['error:imageNoDescription'],
      ],
      [
        [{ fileId: 'f_101', altState: 'DESCRIBED', alt: 'IMG_0042.JPG', longDescription: '' }],
        ['error:imageNoDescription'],
      ],
      [
        [{ fileId: 'f_101', altState: 'DESCRIBED', alt: '사진', longDescription: '' }],
        ['error:imageNoDescription'],
      ],
      [
        [{ fileId: 'f_101', altState: 'DESCRIBED', alt: '이미지', longDescription: '' }],
        ['error:imageNoDescription'],
      ],
      [[{ fileId: 'f_101', altState: 'DESCRIBED', alt: '총회 포스터', longDescription: '' }], []],
      [[{ fileId: 'f_101', altState: 'DECORATIVE', alt: '', longDescription: '' }], []],
    ];

    for (const [images, expected] of cases) {
      expect(codes(createEditor('<img data-kasl-file="f_101">', images))).toEqual(expected);
    }
  });

  it('대체 텍스트가 "이미지"라는 말을 되풀이하면 경고만 하고 저장은 막지 않는다', () => {
    const lintOf = (alt: string) =>
      lint(
        createEditor('<img data-kasl-file="f_101">', [
          { fileId: 'f_101', altState: 'DESCRIBED', alt, longDescription: '' },
        ]).state.doc,
        t,
      );
    const warned = [
      '행사장 사진',
      '봄 행사 포스터 이미지',
      '사진: 행사장 전경',
      '이미지 : 안내도',
      '행사장 전경 사진입니다.',
      '마을 그림',
      'Main hall photo',
      // 잘못 걸리는 예: 이미지의 종류가 곧 내용이다. 경고일 뿐 막지 않는다
      'MRI 이미지',
      '가족 그림',
    ];
    for (const alt of warned) {
      const found = lintOf(alt);
      expect(
        found.map((issue) => `${issue.level}:${issue.code}`),
        alt,
      ).toEqual(['warning:imageAltRedundant']);
      expect(found[0]?.message).toBe(
        `이미지 "${alt}": 화면 낭독기가 이미 '이미지'라고 읽으므로 되풀이됩니다. 사진이라는 사실이 내용이면 그대로 두어도 됩니다.`,
      );
    }
    for (const alt of ['사진관 앞 거리', '그림책을 읽는 아이', '행사장 전경']) {
      expect(lintOf(alt), alt).toEqual([]);
    }
  });

  it('설명 요청 이미지는 경고로 표시한다(저장은 되고 공개는 안 된다)', () => {
    const editor = createEditor('<img data-kasl-file="f_101">', [
      { fileId: 'f_101', altState: 'REQUESTED', alt: '', longDescription: '' },
    ]);

    expect(codes(editor)).toEqual(['warning:imageRequested']);
  });

  it('제목: 단계를 건너뛰면 경고, 빈 제목도 경고. 차례대로면 문제없다', () => {
    expect(codes(createEditor('<h2>가</h2><h4>나</h4>'))).toEqual(['warning:headingSkipped']);
    expect(codes(createEditor('<h3>첫 제목</h3>'))).toEqual(['warning:headingSkipped']);
    expect(codes(createEditor('<h2>가</h2><h3></h3>'))).toEqual(['warning:headingEmpty']);
    expect(codes(createEditor('<h2>가</h2><h3>나</h3><h4>다</h4><h2>라</h2>'))).toEqual([]);
  });

  it('링크: "여기", "더보기", "click here"만 있는 문구는 경고', () => {
    const vague = createEditor(
      '<p><a href="/a">여기</a> <a href="/b">더보기</a> <a href="/c">Click here</a> <a href="/d">자세히 보기</a></p>',
    );
    const clear = createEditor('<p><a href="/a">여기에서 신청서 내려받기</a></p>');

    expect(codes(vague)).toEqual(Array(4).fill('warning:linkVague'));
    expect(codes(clear)).toEqual([]);
  });

  it('링크: 문구가 주소(URL)뿐이면 경고. 주소가 문장 속에 있으면 문제없다', () => {
    const bare = createEditor(
      '<p><a href="https://example.org/a">https://example.org/a</a> <a href="https://example.org/b">www.example.org</a></p>',
    );
    const described = createEditor(
      '<p><a href="https://example.org/a">신청 안내 (https://example.org/a)</a></p>',
    );

    expect(codes(bare)).toEqual(Array(2).fill('warning:linkUrlText'));
    expect(codes(described)).toEqual([]);
  });

  it('동영상: 제목과 소리 속성이 없으면 둘 다 오류로 알린다', () => {
    expect(
      codes(
        createEditor(
          '<div data-kasl-video="youtube" data-video-id="abcdef12345" data-captions="false">대본</div>',
        ),
      ),
    ).toEqual(['error:videoNoSound', 'error:videoNoTitle']);
  });

  it('동영상: 소리·자막·화면 해설·대본의 조건부 필수', () => {
    const video = (attributes: string, transcript = '') =>
      `<div data-kasl-video="youtube" data-video-id="abcdef12345" data-title="행사" ${attributes}>${transcript}</div>`;

    // 말소리: 자막 확인과 화면 해설이 있어야 한다. 대본만으로는 안 된다
    expect(codes(createEditor(video('data-sound="speech" data-captions="false"', '대본')))).toEqual(
      ['error:videoNoCaptions', 'error:videoNoDescription'],
    );
    expect(
      codes(
        createEditor(video('data-sound="speech" data-captions="true" data-description="in-audio"')),
      ),
    ).toEqual([]);
    // 한 사람만 말함(②)은 대본이 있어야 한다
    expect(
      codes(
        createEditor(
          video('data-sound="speech" data-captions="true" data-description="talking-head"'),
        ),
      ),
    ).toEqual(['error:videoNoTranscript']);
    // 음악·효과음만: 자막 확인은 받지 않고 대본과 ③·④ 중 하나를 받는다
    expect(codes(createEditor(video('data-sound="music" data-captions="false"', '풍경')))).toEqual([
      'error:videoNoDescription',
    ]);
    expect(
      codes(
        createEditor(
          video('data-sound="music" data-captions="false" data-description="none-needed"', '풍경'),
        ),
      ),
    ).toEqual(['error:videoNoDescription']);
    expect(
      codes(
        createEditor(
          video('data-sound="music" data-captions="false" data-description="in-audio"', '풍경'),
        ),
      ),
    ).toEqual([]);
    // 소리 없음: 대본(화면 설명)만 받는다
    expect(codes(createEditor(video('data-sound="none" data-captions="false"')))).toEqual([
      'error:videoNoTranscript',
    ]);
    expect(
      codes(createEditor(video('data-sound="none" data-captions="false"', '화면 설명'))),
    ).toEqual([]);
  });

  it('동영상: 화면 해설판(④)은 출처·id와 자막 확인을 받고, 본 동영상과 같으면 안 된다', () => {
    const separate = (described: string) =>
      createEditor(
        '<div data-kasl-video="youtube" data-video-id="abcdef12345" data-title="행사" data-sound="speech" ' +
          `data-captions="true" data-description="separate" ${described}></div>`,
      );

    expect(codes(separate(''))).toEqual([
      'error:videoDescribedInvalid',
      'error:videoDescribedNoCaptions',
    ]);
    expect(
      codes(
        separate(
          'data-described-video="youtube" data-described-id="abcdef12345" data-described-captions="true"',
        ),
      ),
    ).toEqual(['error:videoDescribedSame']);
    expect(
      codes(
        separate(
          'data-described-video="youtube" data-described-id="described01" data-described-captions="true"',
        ),
      ),
    ).toEqual([]);
  });

  it('글자 색: 대비가 모자라면 오류. 큰 제목(제목 2·3)은 3:1부터 통과', () => {
    // #8a8a8a: 흰 배경과 3.45:1
    expect(codes(createEditor('<p><span data-kasl-color="#8a8a8a">가</span></p>'))).toEqual([
      'error:colorContrast',
    ]);
    expect(codes(createEditor('<h2><span data-kasl-color="#8a8a8a">가</span></h2>'))).toEqual([]);
    expect(
      codes(
        createEditor('<h2>가</h2><h3>나</h3><h4><span data-kasl-color="#8a8a8a">다</span></h4>'),
      ),
    ).toEqual(['error:colorContrast']);
  });

  it('문구는 사전에서 오고 제목 단계는 대제목·중제목·소제목으로 부른다', () => {
    const editor = createEditor('<h2>가</h2><h4>세부 내용</h4><h3></h3>');

    const messages = lint(editor.state.doc, t).map((issue) => issue.message);

    expect(messages).toEqual([
      '제목 단계를 건너뛰었습니다: 대제목 다음에 소제목 ("세부 내용")',
      '빈 중제목이 있습니다.',
    ]);
    expect(lint(createEditor('<h3>첫 제목</h3>').state.doc, t)[0]?.message).toBe(
      '첫 제목이 중제목입니다. 본문의 제목은 대제목부터 시작합니다 ("첫 제목")',
    );
  });
});

describe('문단 모양', () => {
  function select(editor: Editor, from: string, to: string): void {
    const at = (text: string) => {
      let found = -1;
      editor.state.doc.descendants((node, pos) => {
        if (found < 0 && node.isText && (node.text ?? '').includes(text)) {
          found = pos + (node.text ?? '').indexOf(text);
        }
      });
      return found;
    };
    editor.view.dispatch(
      editor.state.tr.setSelection(
        TextSelection.create(editor.state.doc, at(from) + 1, at(to) + to.length),
      ),
    );
  }

  it('커서가 놓인 글 블록의 모양: 본문·대제목·중제목·소제목. 목록·인용·표 안의 문단은 본문', () => {
    const editor = createEditor(
      '<h2>가나</h2><h3>다라</h3><h4>마바</h4><p>사아</p><ul><li><p>자차</p></li></ul>' +
        '<blockquote><p>카타</p></blockquote>',
    );
    const at = (text: string) => {
      select(editor, text, text);
      return blockTypeOf(editor.state);
    };

    expect([at('가나'), at('다라'), at('마바'), at('사아'), at('자차'), at('카타')]).toEqual([
      'h2',
      'h3',
      'h4',
      'paragraph',
      'paragraph',
      'paragraph',
    ]);
  });

  it('여러 블록을 골랐으면 모두 같을 때만 그 모양, 섞였으면 mixed. 이미지를 골랐으면 none', () => {
    const editor = createEditor('<p>하나</p><p>둘</p><h2>셋</h2><img data-kasl-file="f_101">', [
      { fileId: 'f_101', altState: 'DESCRIBED', alt: '포스터', longDescription: '' },
    ]);

    select(editor, '하나', '둘');
    expect(blockTypeOf(editor.state)).toBe('paragraph');
    select(editor, '둘', '셋');
    expect(blockTypeOf(editor.state)).toBe('mixed');

    let imagePos = -1;
    editor.state.doc.descendants((node, pos) => {
      if (node.type.name === 'kaslImage') imagePos = pos;
    });
    editor.view.dispatch(
      editor.state.tr.setSelection(NodeSelection.create(editor.state.doc, imagePos)),
    );
    expect(blockTypeOf(editor.state)).toBe('none');
  });

  it('이름과 콤보박스의 폭을 잡는 글', () => {
    expect(BLOCK_TYPES.map((type) => blockTypeName(type, t))).toEqual([
      '본문',
      '대제목',
      '중제목',
      '소제목',
    ]);
    expect(blockTypeTexts(t)).toEqual([
      '본문',
      '대제목',
      '중제목',
      '소제목',
      '여러 모양',
      '해당 없음',
    ]);
    // 범위 밖 단계(붙여넣기 전의 h1·h5)는 가장 가까운 이름
    expect([headingName(1, t), headingName(5, t)]).toEqual(['대제목', '소제목']);
  });
});

describe('현재 서식 읽기', () => {
  /** 글자를 찾아 그 안에 커서를 둔다 */
  function caretIn(editor: Editor, text: string): void {
    let found = -1;
    editor.state.doc.descendants((node, pos) => {
      if (found < 0 && node.isText && (node.text ?? '').includes(text)) {
        found = pos + (node.text ?? '').indexOf(text) + 1;
      }
    });
    editor.view.dispatch(
      editor.state.tr.setSelection(TextSelection.create(editor.state.doc, found)),
    );
  }
  const languages = [{ code: 'en', label: '영어' }];

  it('제목 단계와 글자 서식을 읽는다', () => {
    const editor = createEditor(RICH, IMAGES);

    caretIn(editor, '사업');
    expect(describeFormat(editor.state, t, languages)).toBe('대제목. 글자 서식 없음');

    caretIn(editor, '굵게');
    expect(describeFormat(editor.state, t, languages)).toBe('본문 문단. 굵게');
  });

  it('글자 색은 이름과 값으로, 언어와 링크도 읽는다', () => {
    const editor = createEditor(RICH, IMAGES);

    caretIn(editor, 'green');
    expect(describeFormat(editor.state, t, languages)).toBe(
      '본문 문단. 글자 서식 없음. 글자 색 어두운 초록 #0a5c36. 언어 영어(en)',
    );

    caretIn(editor, '바깥');
    expect(describeFormat(editor.state, t, languages)).toBe(
      '본문 문단. 글자 서식 없음. 링크 https://example.org/, 새 창으로 열림',
    );

    caretIn(editor, 'Schedule');
    expect(describeFormat(editor.state, t, languages)).toBe(
      '중제목. 글자 서식 없음. 문단 언어 영어(en)',
    );
  });

  it('목록은 종류와 단계를, 표 안이면 표 제목과 행·열 위치를 읽는다', () => {
    const editor = createEditor(RICH, IMAGES);

    caretIn(editor, '셋');
    expect(describeBlock(editor.state, t)).toBe('번호 매기기 항목 2단계');

    caretIn(editor, '월');
    expect(describeFormat(editor.state, t, languages)).toBe(
      '본문 문단. 글자 서식 없음. 표 "일정" 1행 1열부터 1행 2열까지 (전체 3행 2열). 제목 셀',
    );

    caretIn(editor, '회의');
    expect(describeFormat(editor.state, t, languages)).toBe(
      '본문 문단. 글자 서식 없음. 표 "일정" 2행 2열 (전체 3행 2열)',
    );
  });

  it('이미지를 고르면 설명과 상태를 읽는다', () => {
    const editor = createEditor('<p>앞</p><img data-kasl-file="f_102">', IMAGES);

    editor.view.dispatch(editor.state.tr.setSelection(NodeSelection.create(editor.state.doc, 3)));

    expect(describeFormat(editor.state, t, languages)).toBe('이미지. 설명: 행사장 전경');
  });
});

describe('표 명령', () => {
  it('오른쪽·아래 칸과 병합하고 다시 나눈다', () => {
    const editor = createEditor(
      '<table><caption><span data-kasl-table-title="">표</span></caption><tbody>' +
        '<tr><th><p>가</p></th><th><p>나</p></th></tr><tr><td><p>다</p></td><td><p>라</p></td></tr></tbody></table>',
    );
    editor.commands.setTextSelection(5);

    expect(editor.can().mergeWithNeighbor('right')).toBe(true);
    editor.commands.mergeWithNeighbor('right');
    expect(saved(editor)).toContain('<tr><th colspan="2"><p>가</p><p>나</p></th></tr>');
    expect(editor.can().mergeWithNeighbor('right')).toBe(false);

    editor.commands.splitCell();
    expect(saved(editor)).not.toContain('colspan');
    expect(checkAllowlist(saved(editor))).toEqual([]);
  });

  it('문단의 언어를 지정하고 지운다', () => {
    const editor = createEditor('<p>Hello</p><p>둘째</p>');
    editor.commands.setTextSelection(2);

    editor.commands.setBlockLang('en');
    expect(saved(editor)).toBe('<p lang="en">Hello</p><p>둘째</p>');

    editor.commands.setBlockLang(null);
    expect(saved(editor)).toBe('<p>Hello</p><p>둘째</p>');
  });
});
