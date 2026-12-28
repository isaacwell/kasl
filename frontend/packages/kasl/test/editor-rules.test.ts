// @vitest-environment jsdom
import { describe, expect, it } from 'vitest';
import { ALLOWLIST, checkAllowlist } from '../src/editor/allowlist.ts';
import {
  DEFAULT_CONTENT_BACKGROUND,
  adjustForDark,
  contrast,
  describeColor,
  luminance,
  oklch,
  parseHex,
  thresholdFor,
} from '../src/editor/contrast.ts';
import { describeColorValue } from '../src/editor/describe.ts';
import { translator } from '../src/editor/i18n.ts';
import { extractVideoId } from '../src/editor/dialogs.tsx';

const WHITE = '#ffffff';
const BLACK = '#000000';
const { dark: DARK } = DEFAULT_CONTENT_BACKGROUND;

describe('대비 계산 (WCAG 2.x)', () => {
  it('검정과 흰색은 21:1, 같은 색은 1:1이다', () => {
    expect(contrast(BLACK, WHITE)).toBeCloseTo(21, 5);
    expect(contrast(WHITE, BLACK)).toBeCloseTo(21, 5);
    expect(contrast('#767676', '#767676')).toBe(1);
  });

  it('알려진 값과 맞는다', () => {
    // #767676은 흰 배경에서 4.5:1을 겨우 넘는 회색으로 알려져 있다
    expect(contrast('#767676', WHITE)).toBeCloseTo(4.54, 2);
    expect(contrast('#777777', WHITE)).toBeLessThan(4.5);
    expect(contrast('#b42318', WHITE)).toBeCloseTo(6.57, 1);
    expect(contrast('#ffcc00', WHITE)).toBeCloseTo(1.51, 1);
    expect(luminance(WHITE)).toBeCloseTo(1, 10);
    expect(luminance(BLACK)).toBe(0);
  });

  it('기준: 제목 2·3은 큰 글자라 3:1, 제목 4와 문단은 4.5:1', () => {
    expect(thresholdFor('heading', 2)).toBe(3);
    expect(thresholdFor('heading', 3)).toBe(3);
    expect(thresholdFor('heading', 4)).toBe(4.5);
    expect(thresholdFor('paragraph')).toBe(4.5);
  });
});

describe('어두운 테마용 밝기 보정', () => {
  const samples = ['#b42318', '#1a3c8f', '#0a5c36', '#5b21b6', '#000000', '#7a4f00', '#c00000'];

  it('보정한 값은 어두운 배경에서 기준을 넘는다', () => {
    for (const color of samples) {
      expect(contrast(adjustForDark(color), DARK), color).toBeGreaterThanOrEqual(4.5);
    }
  });

  it('OKLCH 색상(h)은 그대로 두고 밝기(L)만 올린다', () => {
    for (const color of ['#b42318', '#1a3c8f', '#0a5c36', '#5b21b6']) {
      const [lightness, , hue] = oklch(parseHex(color));
      const [adjustedLightness, , adjustedHue] = oklch(parseHex(adjustForDark(color)));
      expect(Math.abs(adjustedHue - hue), color).toBeLessThan(0.05);
      expect(adjustedLightness, color).toBeGreaterThan(lightness);
    }
  });

  it('서버(ColorContrastTest)와 같은 값을 낸다', () => {
    // 같은 표를 ColorContrastTest가 비교한다. 한쪽만 바꾸면 에디터가 보인 색과 저장본의 색이 달라진다
    expect(
      ['#000000', '#b42318', '#1a3c8f', '#7a0010', '#000080'].map((color) => adjustForDark(color)),
    ).toEqual(['#868686', '#e65545', '#5881db', '#d6615c', '#4a7ef6']);
  });

  it('이미 기준을 넘는 색은 바꾸지 않는다(소문자로만 맞춘다)', () => {
    expect(adjustForDark('#FFD54F')).toBe('#ffd54f');
    expect(adjustForDark('#8ab4f8')).toBe('#8ab4f8');
  });

  it('기준과 배경을 바꿔 줄 수 있다', () => {
    const large = adjustForDark('#1a3c8f', 3);
    const normal = adjustForDark('#1a3c8f', 4.5);

    expect(contrast(large, DARK)).toBeGreaterThanOrEqual(3);
    expect(contrast(normal, DARK)).toBeGreaterThan(contrast(large, DARK));
    expect(contrast(adjustForDark('#1a3c8f', 4.5, '#000000'), '#000000')).toBeGreaterThanOrEqual(
      4.5,
    );
  });

  it('같은 입력에는 늘 같은 값이 나온다(서버의 계산과 비교할 기준 값)', () => {
    expect(adjustForDark('#b42318')).toBe(adjustForDark('#B42318'));
    expect(adjustForDark('#000000')).toMatch(/^#([0-9a-f]{2})\1\1$/);
  });
});

describe('색 이름', () => {
  it('값을 사람이 아는 이름으로 어림한다', () => {
    expect(describeColor('#000000')).toEqual({ name: 'black', tone: 'plain' });
    expect(describeColor('#ffffff')).toEqual({ name: 'white', tone: 'plain' });
    expect(describeColor('#767676').name).toBe('gray');
    expect(describeColor('#b42318').name).toBe('red');
    expect(describeColor('#1a56db').name).toBe('blue');
    expect(describeColor('#0a5c36')).toEqual({ name: 'green', tone: 'dark' });
    expect(describeColor('#ffcc00').name).toBe('yellow');
    expect(describeColor('#5b21b6').name).toBe('purple');
  });

  it('이름과 값을 함께 읽는다', () => {
    expect(describeColorValue('#0a5c36', translator('ko'))).toBe('어두운 초록 #0a5c36');
    expect(describeColorValue('#b42318', translator('ko'))).toBe('빨강 #b42318');
    expect(describeColorValue('#0a5c36', translator('en'))).toBe('dark green #0a5c36');
  });
});

describe('허용 목록 검사', () => {
  const TABLE =
    '<table><caption><span data-kasl-table-title="">제목</span><span data-kasl-table-summary="">요약</span></caption>' +
    '<tbody><tr><th colspan="2"><p>가</p></th></tr><tr><td><p>나</p></td><td rowspan="2"><p>다</p></td></tr></tbody></table>';

  it('에디터가 내는 모양은 통과한다', () => {
    const html =
      '<h2 lang="en">Title</h2><p>글 <strong>굵게</strong> <em>기울임</em><br>' +
      '<a href="https://example.org/">바깥</a> <a href="/in" target="_blank" rel="noopener noreferrer">새 창</a> ' +
      '<a href="mailto:a@example.org">메일</a> <a href="tel:02-000-0000">전화</a> <a href="#top">위로</a> ' +
      '<span data-kasl-color="#0a5c36">색</span> <span lang="zh-Hans">语言</span></p>' +
      '<ul><li><p>하나</p><ol start="3"><li><p>셋</p></li></ol></li></ul><blockquote><p>인용</p></blockquote><hr>' +
      `${TABLE}<img data-kasl-file="f_101">` +
      '<div data-kasl-video="youtube" data-video-id="dQw4w9WgXcQ" data-captions="true">대본</div>';

    expect(checkAllowlist(html)).toEqual([]);
  });

  it('목록에 없는 태그와 속성을 잡는다', () => {
    expect(checkAllowlist('<h1>가</h1>')).toEqual(['tag <h1>']);
    expect(checkAllowlist('<p style="color:red">가</p>')).toEqual(['attribute <p style>']);
    expect(checkAllowlist('<p id="a" class="b">가</p>')).toEqual([
      'attribute <p id>',
      'attribute <p class>',
    ]);
    expect(checkAllowlist('<p><u>가</u></p>')).toEqual(['tag <u>']);
    expect(checkAllowlist('<script>x</script>')).toEqual(['tag <script>']);
  });

  it('값의 형식을 본다: 주소, 색, 언어, 파일 id, 병합 수', () => {
    expect(checkAllowlist('<p><a href="javascript:alert(1)">가</a></p>')).toHaveLength(1);
    expect(checkAllowlist('<p><a href="//evil.example/">가</a></p>')).toHaveLength(1);
    expect(checkAllowlist('<p><a href="ftp://example.org/">가</a></p>')).toHaveLength(1);
    expect(checkAllowlist('<p><span data-kasl-color="red">가</span></p>')).toHaveLength(1);
    expect(checkAllowlist('<p><span data-kasl-color="#ABCDEF">가</span></p>')).toHaveLength(1);
    expect(checkAllowlist('<p lang="한국어">가</p>')).toHaveLength(1);
    expect(checkAllowlist('<img data-kasl-file="../x">')).toHaveLength(1);
    expect(checkAllowlist(TABLE.replace('colspan="2"', 'colspan="0"'))).toHaveLength(1);
  });

  it('구조를 본다: 표 제목과 제목 칸, 표 안의 표, 부모가 정해진 태그', () => {
    expect(checkAllowlist('<table><tbody><tr><td><p>가</p></td></tr></tbody></table>')).toEqual([
      'table without title',
      'table without th',
    ]);
    expect(checkAllowlist(TABLE.replace('<p>나</p>', `<p>나</p>${TABLE}`))).toContain(
      'nested table',
    );
    expect(checkAllowlist('<li><p>가</p></li>')).toContain('parent <li> in <body>');
    expect(checkAllowlist('<p><span>가</span></p>')).toContain('span needs exactly one attribute');
    expect(checkAllowlist('<strong>가</strong>')).toContain('inline <strong> outside a text block');
    expect(checkAllowlist('<p><img data-kasl-file="f_1"></p>')).toContain('parent <img> in <p>');
  });

  it('링크와 이미지와 동영상의 필수 속성을 본다', () => {
    expect(checkAllowlist('<p><a>가</a></p>')).toEqual(['a without href']);
    expect(checkAllowlist('<p><a href="/a" target="_blank">가</a></p>')).toEqual([
      'a target/rel must come together',
    ]);
    expect(checkAllowlist('<img>')).toEqual(['img without file id']);
    expect(checkAllowlist('<div>가</div>')).toEqual(['div is not a video']);
    expect(
      checkAllowlist(
        '<div data-kasl-video="youtube" data-video-id="abc" data-captions="true"><p>가</p></div>',
      ),
    ).toContain('video transcript must be plain text');
  });

  it('허용하는 태그는 스물둘이고 style·id·class는 어디에도 없다', () => {
    expect(Object.keys(ALLOWLIST)).toHaveLength(22);
    for (const attributes of Object.values(ALLOWLIST)) {
      expect(Object.keys(attributes)).not.toEqual(expect.arrayContaining(['style']));
      expect(Object.keys(attributes)).not.toEqual(expect.arrayContaining(['id']));
      expect(Object.keys(attributes)).not.toEqual(expect.arrayContaining(['class']));
    }
  });
});

describe('동영상 주소에서 id 뽑기', () => {
  const youtube = {
    id: 'youtube',
    label: 'YouTube',
    urlPatterns: [
      String.raw`^https?://(?:www\.)?youtube\.com/watch\?(?:.*&)?v=([A-Za-z0-9_-]{6,64})`,
      String.raw`^https?://youtu\.be/([A-Za-z0-9_-]{6,64})`,
    ],
  };

  it('출처가 준 정규식에 맞으면 id만 뽑고, 아니면 입력을 그대로 쓴다', () => {
    expect(extractVideoId('https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=10', youtube)).toBe(
      'dQw4w9WgXcQ',
    );
    expect(extractVideoId(' https://youtu.be/dQw4w9WgXcQ ', youtube)).toBe('dQw4w9WgXcQ');
    expect(extractVideoId('dQw4w9WgXcQ', youtube)).toBe('dQw4w9WgXcQ');
    expect(extractVideoId('dQw4w9WgXcQ', undefined)).toBe('dQw4w9WgXcQ');
  });
});
