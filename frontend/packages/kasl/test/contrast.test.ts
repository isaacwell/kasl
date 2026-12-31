import { mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import { main } from '../src/cli/contrast.ts';
import {
  contrastRatio,
  parseColor,
  readableTextColor,
  relativeLuminance,
} from '../src/theme/contrast.ts';
import { checkContrast, formatContrastReport, parseTokenCss } from '../src/theme/tokens.ts';

const ratio = (foreground: string, background: string) =>
  contrastRatio(parseColor(foreground), parseColor(background));

const TOKENS = `
/* @contrast --color-text, --color-text-muted on --color-surface */
/* @contrast --color-focus-ring on --color-surface ui */
@theme {
  --color-surface: light-dark(#fff, #1b1c1f);
  --color-text: light-dark(#1a1a1a, #e6e6e6);
  --color-text-muted: light-dark(#5a5a5a, #a8a8a8);
  --color-focus-ring: light-dark(#0b57d0, #8ab4f8);
  --radius-card: 0.5rem;
}
`;

describe('parseColor', () => {
  it('16진수 표기를 읽는다', () => {
    expect(parseColor('#fff')).toEqual({ r: 1, g: 1, b: 1, alpha: 1 });
    expect(parseColor('#FF0000')).toEqual({ r: 1, g: 0, b: 0, alpha: 1 });
    expect(parseColor('#00000080').alpha).toBeCloseTo(0.5, 2);
  });

  it('rgb()와 hsl()을 읽는다', () => {
    expect(parseColor('rgb(255 0 0)')).toEqual(parseColor('#ff0000'));
    expect(parseColor('rgba(0, 0, 0, 0.5)').alpha).toBe(0.5);
    expect(parseColor('rgb(0 0 0 / 50%)').alpha).toBe(0.5);
    expect(parseColor('hsl(120 100% 50%)')).toEqual(parseColor('#00ff00'));
  });

  it('oklch()를 sRGB로 바꾼다', () => {
    const white = parseColor('oklch(1 0 0)');
    const red = parseColor('oklch(62.8% 0.2577 29.23)');

    expect(white.r).toBeCloseTo(1, 2);
    expect(red.r).toBeCloseTo(1, 1);
    expect(red.g).toBeCloseTo(0, 1);
    expect(red.b).toBeCloseTo(0, 1);
  });

  it('다루지 않는 표기는 던진다 (조용히 넘기지 않는다)', () => {
    expect(() => parseColor('Canvas')).toThrow(/해석할 수 없습니다/);
    expect(() => parseColor('color-mix(in srgb, red, blue)')).toThrow(/해석할 수 없습니다/);
  });
});

describe('contrastRatio', () => {
  it('검정과 흰색은 21:1이다', () => {
    expect(ratio('#000', '#fff')).toBeCloseTo(21, 5);
  });

  it('같은 색은 1:1이다', () => {
    expect(ratio('#777', '#777')).toBeCloseTo(1, 5);
  });

  it('글자와 배경을 바꿔도 값이 같다', () => {
    expect(ratio('#0b57d0', '#fff')).toBeCloseTo(ratio('#fff', '#0b57d0'), 10);
  });

  it('알려진 경계값: 흰 바탕의 #767676은 4.5:1을 넘고 #777777은 못 넘는다', () => {
    expect(ratio('#767676', '#fff')).toBeGreaterThanOrEqual(4.5);
    expect(ratio('#777777', '#fff')).toBeLessThan(4.5);
  });

  it('반투명한 글자는 배경 위에 얹은 색으로 계산한다', () => {
    expect(ratio('rgb(0 0 0 / 50%)', '#fff')).toBeCloseTo(ratio('#808080', '#fff'), 1);
  });

  it('반투명한 배경은 계산할 수 없어 던진다', () => {
    expect(() => ratio('#000', 'rgb(255 255 255 / 50%)')).toThrow(/반투명/);
  });

  it('상대 휘도는 검정 0, 흰색 1이다', () => {
    expect(relativeLuminance(parseColor('#000'))).toBe(0);
    expect(relativeLuminance(parseColor('#fff'))).toBeCloseTo(1, 10);
  });
});

describe('readableTextColor', () => {
  it('어두운 대표 색에는 흰 글자를 고른다', () => {
    expect(readableTextColor('#0b57d0').color).toBe('#ffffff');
  });

  it('밝은 대표 색에는 어두운 글자를 고른다', () => {
    const picked = readableTextColor('#ffd400');

    expect(picked.color).toBe('#1a1a1a');
    expect(picked.ratio).toBeGreaterThanOrEqual(4.5);
  });
});

describe('parseTokenCss', () => {
  it('@theme의 토큰과 @contrast 조합을 읽는다', () => {
    const sheet = parseTokenCss(TOKENS);

    expect(sheet.tokens.get('--color-surface')).toBe('light-dark(#fff, #1b1c1f)');
    expect(sheet.pairs).toEqual([
      { foreground: '--color-text', background: '--color-surface', level: 'text' },
      { foreground: '--color-text-muted', background: '--color-surface', level: 'text' },
      { foreground: '--color-focus-ring', background: '--color-surface', level: 'ui' },
    ]);
  });

  it('대비 증가에서 바뀌는 토큰을 따로 읽고 forced-colors는 읽지 않는다', () => {
    const sheet = parseTokenCss(`${TOKENS}
      @media (prefers-contrast: more) { :root { --color-text-muted: light-dark(#000, #fff); } }
      @media (forced-colors: active) { :root { --color-text: CanvasText; } }
      .card { --color-text: #f00; }
    `);

    expect([...sheet.moreContrast.keys()]).toEqual(['--color-text-muted']);
    expect(sheet.tokens.get('--color-text')).toBe('light-dark(#1a1a1a, #e6e6e6)');
  });

  it('@variant more-contrast 안의 선언도 대비 증가 값으로 읽는다 (사용자가 고른 "선명하게")', () => {
    const sheet = parseTokenCss(`${TOKENS}
      :root { @variant more-contrast { --color-text-muted: light-dark(#000, #fff); } }
      :root { @variant dark { --color-text: #f00; } }
    `);

    expect(sheet.moreContrast.get('--color-text-muted')).toBe('light-dark(#000, #fff)');
    expect(sheet.tokens.get('--color-text-muted')).toBe('light-dark(#5a5a5a, #a8a8a8)');
    expect(sheet.tokens.get('--color-text')).toBe('light-dark(#1a1a1a, #e6e6e6)');
  });

  it('형식이 틀린 @contrast 선언은 던진다', () => {
    expect(() => parseTokenCss('/* @contrast --color-text --color-surface */')).toThrow(
      /@contrast 선언을 해석할 수 없습니다/,
    );
  });
});

describe('checkContrast', () => {
  it('두 테마 모두 기준을 넘으면 통과다', () => {
    const report = checkContrast(parseTokenCss(TOKENS), ['light', 'dark']);

    expect(report.ok).toBe(true);
    expect(report.results).toHaveLength(6);
  });

  it('어두운 테마만 미달이어도 실패다', () => {
    // Given: 어두운 테마의 보조 글자가 배경과 비슷하다
    const css = TOKENS.replace('#a8a8a8', '#5a5a5a');

    // When
    const report = checkContrast(parseTokenCss(css), ['light', 'dark']);

    // Then
    expect(report.ok).toBe(false);
    expect(report.results.filter((result) => !result.pass)).toMatchObject([
      { foreground: '--color-text-muted', theme: 'dark', required: 4.5 },
    ]);
  });

  it('다크 모드를 끈 사이트는 밝은 테마만 검사한다', () => {
    const css = TOKENS.replace('#a8a8a8', '#5a5a5a');

    const report = checkContrast(parseTokenCss(css), ['light']);

    expect(report.ok).toBe(true);
    expect(report.results.every((result) => result.theme === 'light')).toBe(true);
  });

  it('초점 표시는 3:1이 기준이다', () => {
    // Given: 흰 바탕에서 3:1과 4.5:1 사이인 색
    const css = TOKENS.replace('light-dark(#0b57d0, #8ab4f8)', 'light-dark(#8a8a8a, #8ab4f8)');

    // When
    const report = checkContrast(parseTokenCss(css), ['light']);

    // Then
    const focus = report.results.find((result) => result.foreground === '--color-focus-ring');
    expect(focus).toMatchObject({ required: 3, pass: true });
    expect(focus?.ratio).toBeLessThan(4.5);
  });

  it('대비 증가에서 바뀐 값도 검사한다', () => {
    const css = `${TOKENS}
      @media (prefers-contrast: more) { :root { --color-text-muted: light-dark(#ccc, #fff); } }`;

    const report = checkContrast(parseTokenCss(css), ['light']);

    expect(report.results.filter((result) => !result.pass)).toMatchObject([
      { foreground: '--color-text-muted', preference: 'more', theme: 'light' },
    ]);
  });

  it('다른 토큰을 가리키는 토큰(var)을 풀어서 계산한다', () => {
    const css = TOKENS.replace(
      '--color-focus-ring: light-dark(#0b57d0, #8ab4f8);',
      '--color-focus-ring: var(--color-text);',
    );

    const report = checkContrast(parseTokenCss(css), ['light', 'dark']);

    expect(report.ok).toBe(true);
  });

  it('조합 선언이 없으면 실패다', () => {
    const report = checkContrast(parseTokenCss('@theme { --color-text: #000; }'), ['light']);

    expect(report.ok).toBe(false);
    expect(report.errors[0]).toMatch(/@contrast 선언이 하나도 없습니다/);
  });

  it('초점 표시 조합이 없으면 실패다', () => {
    const css = TOKENS.replace('/* @contrast --color-focus-ring on --color-surface ui */', '');

    const report = checkContrast(parseTokenCss(css), ['light']);

    expect(report.ok).toBe(false);
    expect(report.errors.join('\n')).toMatch(/--color-focus-ring/);
  });

  it('없는 토큰이나 해석할 수 없는 색은 오류로 모은다', () => {
    const css = `
      /* @contrast --color-missing on --color-surface */
      /* @contrast --color-focus-ring on --color-surface ui */
      @theme { --color-surface: #fff; --color-focus-ring: Highlight; }`;

    const report = checkContrast(parseTokenCss(css), ['light']);

    expect(report.ok).toBe(false);
    expect(report.errors).toHaveLength(2);
    expect(report.errors.join('\n')).toMatch(/--color-missing이 없습니다/);
  });

  it('보고서에는 미달한 조합과 필요한 대비를 적는다', () => {
    const css = TOKENS.replace('#a8a8a8', '#5a5a5a');
    const report = checkContrast(parseTokenCss(css), ['light', 'dark']);

    const text = formatContrastReport(report, 'tokens.css');

    expect(text).toMatch(
      /미달 {2}2\.\d\d:1 \(기준 4\.5:1, text\) {2}--color-text-muted on --color-surface {2}\[dark\]/,
    );
    expect(text).not.toMatch(/통과 /);
  });
});

describe('kasl-contrast 명령', () => {
  function run(css: string, flags: string[] = []): { code: number; output: string } {
    const directory = mkdtempSync(path.join(tmpdir(), 'kasl-contrast-'));
    try {
      const file = path.join(directory, 'tokens.css');
      writeFileSync(file, css);
      const lines: string[] = [];
      const code = main([...flags, file], (text) => lines.push(text));
      return { code, output: lines.join('\n') };
    } finally {
      rmSync(directory, { recursive: true, force: true });
    }
  }

  it('통과하면 종료 코드 0이다', () => {
    const result = run(TOKENS);

    expect(result.code).toBe(0);
    expect(result.output).toMatch(/6개 모두 통과/);
  });

  it('미달이면 종료 코드 1이다', () => {
    expect(run(TOKENS.replace('#a8a8a8', '#5a5a5a')).code).toBe(1);
  });

  it('--light-only는 밝은 테마만 본다', () => {
    expect(run(TOKENS.replace('#a8a8a8', '#5a5a5a'), ['--light-only']).code).toBe(0);
  });

  describe('--merge', () => {
    /** 파일을 차례로 만들어 함께 준다 */
    function runFiles(files: Record<string, string>, flags: string[]) {
      const directory = mkdtempSync(path.join(tmpdir(), 'kasl-contrast-'));
      try {
        for (const [name, css] of Object.entries(files))
          writeFileSync(path.join(directory, name), css);
        const lines: string[] = [];
        const paths = Object.keys(files).map((name) => path.join(directory, name));
        const code = main([...flags, ...paths], (text) => lines.push(text));
        return { code, output: lines.join('\n') };
      } finally {
        rmSync(directory, { recursive: true, force: true });
      }
    }
    const change = (value: string) => `:root { --color-text-muted: ${value}; }`;

    it('뒤 파일이 바꾼 값을 앞 파일의 조합으로 검사한다. 선언은 한 파일에만 있어도 된다', () => {
      const good = runFiles({ 'base.css': TOKENS, 'site.css': change('#6b6b6b') }, [
        '--merge',
        '--light-only',
      ]);
      expect(good.code).toBe(0);
      expect(good.output).toMatch(/base\.css \+ .*site\.css/);
      expect(good.output).toMatch(/조합 3개 모두 통과/);

      const bad = runFiles({ 'base.css': TOKENS, 'site.css': change('#aaa') }, [
        '--merge',
        '--light-only',
      ]);
      expect(bad.code).toBe(1);
      expect(bad.output).toMatch(/미달 .*--color-text-muted on --color-surface/);
    });

    it('순서대로 합친다: 같은 이름은 마지막 파일의 값이다', () => {
      const files = { '1.css': TOKENS, '2.css': change('#aaa'), '3.css': change('#333') };

      expect(runFiles(files, ['--merge', '--light-only']).code).toBe(0);
    });

    it('대비 증가에서만 바꾼 값도 합쳐 검사한다', () => {
      const more = `@media (prefers-contrast: more) { ${change('#aaa')} }`;
      const result = runFiles({ 'base.css': TOKENS, 'site.css': more }, [
        '--merge',
        '--light-only',
      ]);

      expect(result.code).toBe(1);
      expect(result.output).toMatch(/\[light, 대비 증가\]/);
    });

    it('잘못된 선언은 그 파일의 이름과 줄로 알린다', () => {
      const result = runFiles({ 'base.css': TOKENS, 'site.css': '\n/* @contrast wrong */' }, [
        '--merge',
      ]);

      expect(result.code).toBe(1);
      expect(result.output).toMatch(/site\.css:2: @contrast 선언을 해석할 수 없습니다/);
    });

    it('주지 않으면 전처럼 파일마다 따로 검사한다', () => {
      const result = runFiles({ 'base.css': TOKENS, 'site.css': change('#6b6b6b') }, []);

      expect(result.code).toBe(1);
      expect(result.output.match(/대비 검사:/g)).toHaveLength(2);
      expect(result.output).toMatch(/@contrast 선언이 하나도 없습니다/);
    });
  });

  it('파일을 주지 않으면 사용법을 보이고 종료 코드 2다', () => {
    const lines: string[] = [];

    expect(main([], (text) => lines.push(text))).toBe(2);
    expect(lines.join('\n')).toMatch(/사용법/);
  });
});
