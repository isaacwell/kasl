import postcss, {
  type AtRule,
  type Container,
  type Declaration,
  type Document,
  type Rule,
} from 'postcss';
import {
  CONTRAST_MINIMUM,
  type ContrastLevel,
  type Rgb,
  contrastRatio,
  parseColor,
} from './contrast.ts';

export type ThemeName = 'light' | 'dark';

/** 기기의 "대비 증가"(`prefers-contrast: more`)가 꺼졌을 때와 켜졌을 때 */
export type ContrastPreference = 'default' | 'more';

/** 초점 표시 토큰. 모든 토큰 파일이 조합을 선언해야 한다 */
export const FOCUS_RING_TOKEN = '--color-focus-ring';

/**
 * 대비를 검사할 글자·배경 조합 하나.
 *
 * 토큰 파일의 주석으로 선언한다:
 *
 * ```css
 * /* @contrast --color-text on --color-surface *\/
 * /* @contrast --color-text, --color-text-muted on --color-surface, --color-surface-raised *\/
 * /* @contrast --color-focus-ring on --color-surface ui *\/
 * ```
 *
 * 쉼표로 여럿을 적으면 모든 짝을 검사한다. 끝의 기준(`text`, `large-text`, `ui`)을 빼면 `text`(4.5:1)다.
 */
export interface ContrastPair {
  foreground: string;
  background: string;
  level: ContrastLevel;
}

/** 토큰 파일에서 읽은 것 */
export interface TokenSheet {
  /** 토큰 이름 → 선언한 값 그대로 (`light-dark(#fff, #1b1c1f)`) */
  tokens: ReadonlyMap<string, string>;
  /** `prefers-contrast: more`에서 바뀌는 토큰 */
  moreContrast: ReadonlyMap<string, string>;
  pairs: readonly ContrastPair[];
}

export interface ContrastResult extends ContrastPair {
  theme: ThemeName;
  preference: ContrastPreference;
  ratio: number;
  required: number;
  pass: boolean;
}

export interface ContrastReport {
  results: ContrastResult[];
  /** 계산하지 못한 것(없는 토큰, 해석할 수 없는 색, 빠진 선언). 하나라도 있으면 실패다 */
  errors: string[];
  ok: boolean;
}

const DIRECTIVE = /^@contrast\s+(.+?)\s+on\s+(.+?)(?:\s+(text|large-text|ui))?$/;

/** 선언을 감싼 규칙과 at-rule을 안쪽부터 */
function ancestors(declaration: Declaration): (AtRule | Rule)[] {
  const found: (AtRule | Rule)[] = [];
  let node: Container | Document | undefined = declaration.parent;
  while (node !== undefined) {
    if (node.type === 'atrule' || node.type === 'rule') found.push(node as AtRule | Rule);
    node = node.parent;
  }
  return found;
}

function mediaOf(declaration: Declaration): string[] {
  return ancestors(declaration)
    .filter((node): node is AtRule => node.type === 'atrule' && node.name === 'media')
    .map((node) => node.params);
}

/** `@variant 이름 { … }`(Tailwind)으로 감싼 선언의 변형 이름 */
function variantsOf(declaration: Declaration): string[] {
  return ancestors(declaration)
    .filter((node): node is AtRule => node.type === 'atrule' && node.name === 'variant')
    .map((node) => node.params.trim());
}

const MORE_CONTRAST_MEDIA = /prefers-contrast:\s*more/;

/**
 * 대비 증가 값을 담는 Tailwind 변형의 이름. 기기의 "대비 증가"와 사용자가 고른 "선명하게"(관리자 화면의 `data-contrast`)를
 * 한 규칙으로 켤 때 쓴다(`admin-tokens.css`). 두 경우의 값이 같으므로 대비 검사는 한 번 계산한다.
 */
const MORE_CONTRAST_VARIANT = 'more-contrast';

/** 토큰을 선언하는 자리인지: `@theme` 블록 또는 `:root` 규칙 */
function isTokenScope(declaration: Declaration): boolean {
  for (const node of ancestors(declaration)) {
    if (node.type === 'atrule' && node.name === 'theme') return true;
    if (node.type === 'rule') {
      return node.selectors.every((selector) => selector === ':root' || selector === ':host');
    }
  }
  return false;
}

function splitList(text: string): string[] {
  return text
    .split(',')
    .map((item) => item.trim())
    .filter((item) => item !== '');
}

/**
 * 토큰 CSS에서 토큰 값과 대비 조합 선언을 읽는다.
 * `@theme`와 `:root`의 선언을 기본 값으로, `@media (prefers-contrast: more)` 또는 `@variant more-contrast` 안의 선언을
 * 대비 증가 값으로 읽는다.
 * `forced-colors`는 시스템 색을 쓰므로 계산하지 않는다.
 *
 * @throws `@contrast` 주석의 형식이 틀리면 던진다
 */
export function parseTokenCss(css: string, from?: string): TokenSheet {
  const root = postcss.parse(css, from === undefined ? {} : { from });
  const tokens = new Map<string, string>();
  const moreContrast = new Map<string, string>();
  const pairs: ContrastPair[] = [];

  root.walkDecls(/^--/, (declaration) => {
    if (!isTokenScope(declaration)) return;
    const media = mediaOf(declaration);
    const variants = variantsOf(declaration);
    if (media.length === 0 && variants.length === 0) {
      tokens.set(declaration.prop, declaration.value);
    } else if (
      (media.length === 1 && variants.length === 0 && MORE_CONTRAST_MEDIA.test(media[0] ?? '')) ||
      (media.length === 0 && variants.length === 1 && variants[0] === MORE_CONTRAST_VARIANT)
    ) {
      moreContrast.set(declaration.prop, declaration.value);
    }
  });

  root.walkComments((comment) => {
    for (const line of comment.text.split('\n').map((text) => text.trim())) {
      if (!line.startsWith('@contrast')) continue;
      const match = DIRECTIVE.exec(line);
      if (match === null) {
        const where = `${from ?? 'tokens'}:${comment.source?.start?.line ?? '?'}`;
        throw new Error(
          `${where}: @contrast 선언을 해석할 수 없습니다: "${line}" (형식: @contrast <글자 토큰> on <배경 토큰> [text|large-text|ui])`,
        );
      }
      const [, foregrounds = '', backgrounds = '', level = 'text'] = match;
      for (const foreground of splitList(foregrounds)) {
        for (const background of splitList(backgrounds)) {
          pairs.push({ foreground, background, level: level as ContrastLevel });
        }
      }
    }
  });

  return { tokens, moreContrast, pairs };
}

/** `light-dark(a, b)`에서 테마에 맞는 쪽을 고른다. 괄호 안의 쉼표는 나누지 않는다. */
function pickTheme(value: string, theme: ThemeName): string {
  const match = /^light-dark\((.*)\)$/s.exec(value.trim());
  if (match?.[1] === undefined) return value.trim();
  let depth = 0;
  for (let index = 0; index < match[1].length; index += 1) {
    const char = match[1][index];
    if (char === '(') depth += 1;
    else if (char === ')') depth -= 1;
    else if (char === ',' && depth === 0) {
      return (theme === 'light' ? match[1].slice(0, index) : match[1].slice(index + 1)).trim();
    }
  }
  throw new Error(`light-dark()의 값이 둘이 아닙니다: "${value}"`);
}

function resolveToken(
  name: string,
  theme: ThemeName,
  lookup: (token: string) => string | undefined,
  seen: readonly string[] = [],
): Rgb {
  if (seen.includes(name))
    throw new Error(`토큰이 서로를 가리킵니다: ${[...seen, name].join(' → ')}`);
  const declared = lookup(name);
  if (declared === undefined) throw new Error(`토큰 ${name}이 없습니다`);
  const value = pickTheme(declared, theme);
  const reference = /^var\(\s*(--[\w-]+)\s*\)$/.exec(value);
  if (reference?.[1] !== undefined) {
    return resolveToken(reference[1], theme, lookup, [...seen, name]);
  }
  try {
    return parseColor(value);
  } catch (error) {
    throw new Error(`토큰 ${name}: ${error instanceof Error ? error.message : String(error)}`, {
      cause: error,
    });
  }
}

/**
 * 선언한 모든 조합의 대비를 계산한다.
 * 테마마다, 그리고 "대비 증가"에서 바뀌는 토큰이 있으면 그 상태에서도 계산한다.
 * 한쪽이라도 기준(글자 4.5:1, 큰 글자·초점 표시 3:1)에 못 미치면 `ok`가 false다.
 *
 * @param themes 검사할 테마. 공개 다크 모드를 끈 사이트는 `['light']`, 그 밖에는 둘 다
 */
export function checkContrast(sheet: TokenSheet, themes: readonly ThemeName[]): ContrastReport {
  const results: ContrastResult[] = [];
  const errors: string[] = [];

  if (sheet.pairs.length === 0) {
    errors.push('@contrast 선언이 하나도 없습니다. 글자·배경 조합을 토큰 파일에 선언하세요.');
  }
  if (!sheet.pairs.some((pair) => pair.foreground === FOCUS_RING_TOKEN)) {
    errors.push(
      `초점 표시(${FOCUS_RING_TOKEN})의 조합 선언이 없습니다. 배경마다 ui 기준으로 선언하세요.`,
    );
  }

  const preferences: ContrastPreference[] =
    sheet.moreContrast.size > 0 ? ['default', 'more'] : ['default'];

  for (const theme of themes) {
    for (const preference of preferences) {
      const lookup = (token: string) =>
        (preference === 'more' ? sheet.moreContrast.get(token) : undefined) ??
        sheet.tokens.get(token);
      for (const pair of sheet.pairs) {
        try {
          const ratio = contrastRatio(
            resolveToken(pair.foreground, theme, lookup),
            resolveToken(pair.background, theme, lookup),
          );
          const required = CONTRAST_MINIMUM[pair.level];
          results.push({ ...pair, theme, preference, ratio, required, pass: ratio >= required });
        } catch (error) {
          const message = error instanceof Error ? error.message : String(error);
          const text = `${pair.foreground} on ${pair.background} (${theme}): ${message}`;
          if (!errors.includes(text)) errors.push(text);
        }
      }
    }
  }

  return { results, errors, ok: errors.length === 0 && results.every((result) => result.pass) };
}

/**
 * 검사 결과를 사람이 읽는 글로 만든다. 기준에 못 미친 조합과 오류를 적고 끝에 요약을 붙인다.
 *
 * @param all 통과한 조합도 모두 적을지
 */
export function formatContrastReport(report: ContrastReport, label: string, all = false): string {
  const lines = [`대비 검사: ${label}`];
  for (const result of report.results) {
    if (result.pass && !all) continue;
    const state = result.preference === 'more' ? `${result.theme}, 대비 증가` : result.theme;
    const mark = result.pass ? '통과' : '미달';
    lines.push(
      `  ${mark}  ${result.ratio.toFixed(2)}:1 (기준 ${result.required}:1, ${result.level})  ` +
        `${result.foreground} on ${result.background}  [${state}]`,
    );
  }
  for (const error of report.errors) lines.push(`  오류  ${error}`);
  const failed = report.results.filter((result) => !result.pass).length + report.errors.length;
  lines.push(
    failed === 0
      ? `  조합 ${report.results.length}개 모두 통과`
      : `  ${failed}개가 기준에 못 미칩니다`,
  );
  return lines.join('\n');
}
