import { readFileSync, readdirSync } from 'node:fs';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import { ADMIN_NARROW_QUERY, ADMIN_WIDE_MIN } from '../src/admin/layout-breakpoint.ts';
import { parseTokenCss } from '../src/theme/tokens.ts';
import { UI_COLOR_TOKENS, UI_RADIUS_TOKENS, UI_TEXT_TOKENS } from '../src/ui/tokens.ts';

/*
 * 기본 UI의 토큰 계약: `@isaacwell/kasl/ui`의 부품 하나가 관리자 화면과 공개 화면에서 모두 제대로 그려지려면
 * 두 토큰 파일이 같은 이름을 모두 정의하고, 부품은 그 이름만 써야 한다.
 */

const PACKAGE = path.resolve(import.meta.dirname, '..');
const read = (file: string) => readFileSync(path.join(PACKAGE, file), 'utf8');
const TOKEN_FILES = ['styles/admin-tokens.css', 'styles/public-tokens.css'] as const;

/** `@media (forced-colors: active) { … }` 블록의 내용 */
function forcedColorsBlock(css: string): string {
  const start = css.indexOf('@media (forced-colors: active)');
  if (start < 0) return '';
  const end = css.indexOf('}\n  }', start);
  return css.slice(start, end);
}

function uiSources(): { file: string; code: string }[] {
  const dir = path.join(PACKAGE, 'src/ui');
  return readdirSync(dir, { recursive: true, encoding: 'utf8' })
    .filter((file) => /\.tsx?$/.test(file))
    .map((file) => ({ file, code: readFileSync(path.join(dir, file), 'utf8') }));
}

describe.each(TOKEN_FILES)('토큰 파일 %s', (file) => {
  const css = read(file);
  const sheet = parseTokenCss(css, file);

  it('계약의 색·모서리·글자 크기 토큰을 모두 정의한다', () => {
    const missing = [
      ...UI_COLOR_TOKENS.map((name) => `--color-${name}`),
      ...UI_RADIUS_TOKENS.map((name) => `--radius-${name}`),
      ...UI_TEXT_TOKENS.map((name) => `--text-${name}`),
    ].filter((name) => !sheet.tokens.has(name));

    expect(missing).toEqual([]);
  });

  it('Windows 대비 테마에서 계약의 색 토큰을 모두 시스템 색으로 다시 정한다', () => {
    const block = forcedColorsBlock(css);
    const missing = UI_COLOR_TOKENS.filter((name) => !block.includes(`--color-${name}:`));

    expect(missing).toEqual([]);
  });
});

it('관리자 토큰이 선언한 대비 조합 중 계약 토큰끼리의 것은 공개 토큰도 선언한다', () => {
  const contract = new Set(UI_COLOR_TOKENS.map((name) => `--color-${name}`));
  const key = (pair: { foreground: string; background: string }) =>
    `${pair.foreground} on ${pair.background}`;
  const [admin, site] = TOKEN_FILES.map((file) => parseTokenCss(read(file), file));
  const publicPairs = new Set(site!.pairs.map(key));
  const missing = admin!.pairs
    .filter((pair) => contract.has(pair.foreground) && contract.has(pair.background))
    .map(key)
    .filter((pair) => !publicPairs.has(pair));

  expect(missing).toEqual([]);
});

describe('기본 UI 부품 (src/ui)', () => {
  // 색을 쓰는 Tailwind 유틸리티: bg-primary, text-on-primary, border-line-strong, outline-focus-ring …
  const COLOR_UTILITY =
    /(?:^|[\s:'"`])(?:bg|text|border(?:-[trblxyse])?|outline|ring|fill|stroke|decoration|divide|accent|caret|from|to|via)-([a-z]+(?:-[a-z]+)*)/g;
  const NOT_COLOR = new Set([
    // 크기·정렬·모양을 뜻하는 유틸리티 (색이 아니다)
    ...['xs', 'sm', 'base', 'lg', 'xl', '2xl', '3xl', 'start', 'end', 'center', 'left', 'right'],
    ...['transparent', 'current', 'inherit', 'none', 'solid', 'dashed', 'dotted', 'double'],
    ...[
      'hidden',
      'collapse',
      'separate',
      'wrap',
      'nowrap',
      'balance',
      'pretty',
      'ellipsis',
      'clip',
    ],
    ...['offset', 'inset', 'auto', 'x', 'y', 's', 'e', 't', 'b', 'l', 'r'],
  ]);
  const contract = new Set<string>(UI_COLOR_TOKENS);
  const known = new Set(
    TOKEN_FILES.flatMap((file) =>
      [...parseTokenCss(read(file), file).tokens.keys()]
        .filter((name) => name.startsWith('--color-'))
        .map((name) => name.slice('--color-'.length)),
    ),
  );

  it('계약 밖의 색 토큰(관리자 전용, 공개 전용)을 쓰지 않는다', () => {
    const outside: string[] = [];
    for (const { file, code } of uiSources()) {
      const used = [
        ...[...code.matchAll(COLOR_UTILITY)].map((match) => match[1] ?? ''),
        ...[...code.matchAll(/var\(--color-([a-z-]+)\)/g)].map((match) => match[1] ?? ''),
      ];
      for (const name of used) {
        if (NOT_COLOR.has(name) || /^\d/.test(name)) continue;
        // 토큰 파일에 없는 이름은 색이 아니다(text-start 등). 토큰 파일에 있는데 계약에 없으면 잘못 쓴 것이다
        if (known.has(name) && !contract.has(name)) outside.push(`${file}: ${name}`);
      }
    }

    expect(outside).toEqual([]);
  });

  it('흰 글자를 얹는 대표 색·위험 색 바탕은 채움 토큰이다', () => {
    // 표시 토큰(primary, danger) 위에 on-primary·on-danger 글자를 얹지 않는다: 어두운 테마에서 흰 글자가 4.5:1이 못 된다
    const roots = [
      'src/ui',
      'src/admin',
      'src/site-ui',
      'src/member',
      'src/comment',
      'src/ai',
      'src/commerce',
    ];
    const found: string[] = [];
    for (const root of roots) {
      const dir = path.join(PACKAGE, root);
      for (const file of readdirSync(dir, { recursive: true, encoding: 'utf8' })) {
        if (!/\.tsx?$/.test(file)) continue;
        // 스타일 가이드의 토큰 견본은 토큰 쌍(on-primary on primary)을 그대로 보인다
        if (file === 'StyleGuidePage.tsx') continue;
        const code = readFileSync(path.join(dir, file), 'utf8');
        for (const match of code.matchAll(
          /(?:^|[\s:'"`])(text-on-(?:primary|danger))(?=[\s'"`]|$)/gm,
        )) {
          found.push(`${root}/${file}: ${match[1] ?? ''}`);
        }
      }
    }

    expect(found).toEqual([]);
  });

  it('관리자 코드를 가져오지 않는다 (공개 번들에 들어간다)', () => {
    const imports = uiSources().filter(({ code }) => /from '\.\.\/admin\//.test(code));

    expect(imports.map(({ file }) => file)).toEqual([]);
  });
});

describe('관리자 화면의 넓은 배치 기준 폭', () => {
  it('CSS 토큰과 곁 패널의 미디어 쿼리가 같은 값이다', () => {
    const css = read('styles/admin-tokens.css');
    const match = /--breakpoint-admin-wide:\s*([^;]+);/.exec(css);
    expect(match?.[1]?.trim()).toBe(ADMIN_WIDE_MIN);
    expect(ADMIN_NARROW_QUERY).toBe(`not all and (min-width: ${ADMIN_WIDE_MIN})`);
  });

  it('메뉴·곁 패널의 배치는 md 경계가 아니라 이 기준 폭으로 바꾼다', () => {
    for (const file of ['src/admin/AdminLayout.tsx', 'src/admin/SidePanel.tsx']) {
      const code = read(file);
      expect(code, file).toContain('admin-wide:');
      // 줄·고정·숨김·덮기를 md로 바꾸지 않는다. 여백(p-*, px-* 등)과 그 여백을 덮는 음수 바깥 여백(-mx-* 등)만
      // 창 폭(md)을 따른다
      const layout = [...code.matchAll(/\b(?:max-)?md:([\w/-]+)/g)]
        .map((each) => each[1] ?? '')
        .filter((name) => !/^(?:p|-m)[xytbse]?-/.test(name));
      expect(layout, file).toEqual([]);
    }
  });
});
