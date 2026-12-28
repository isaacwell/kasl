/** sRGB 색. 채널은 0~1, `alpha`는 0(투명)~1(불투명) */
export interface Rgb {
  r: number;
  g: number;
  b: number;
  alpha: number;
}

/**
 * 대비 기준의 종류 (KWCAG 2.2, `docs/accessibility-design-rules.md` "색과 글자").
 *
 * - `text`: 본문 글자 4.5:1
 * - `large-text`: 큰 글자(24px 이상, 굵으면 18.66px 이상) 3:1
 * - `ui`: 초점 표시, 아이콘, 입력란 테두리처럼 글자가 아닌 것 3:1
 */
export type ContrastLevel = 'text' | 'large-text' | 'ui';

export const CONTRAST_MINIMUM: Readonly<Record<ContrastLevel, number>> = {
  text: 4.5,
  'large-text': 3,
  ui: 3,
};

function clamp01(value: number): number {
  return Math.min(1, Math.max(0, value));
}

/** `50%` → 0.5, `0.5` → 0.5 (`scale`은 숫자로 적었을 때의 최댓값) */
function channel(text: string, scale: number): number {
  const value = Number.parseFloat(text);
  if (Number.isNaN(value)) throw new Error(`숫자가 아닙니다: "${text}"`);
  return text.trim().endsWith('%') ? value / 100 : value / scale;
}

function hue(text: string): number {
  const value = Number.parseFloat(text);
  if (Number.isNaN(value)) throw new Error(`숫자가 아닙니다: "${text}"`);
  const unit = text.trim().replace(/^[-+\d.e]+/i, '');
  if (unit === 'turn') return value * 360;
  if (unit === 'rad') return (value * 180) / Math.PI;
  if (unit === 'grad') return value * 0.9;
  return value;
}

function parseHex(hex: string): Rgb {
  const digits =
    hex.length <= 4 ? Array.from(hex, (digit) => digit + digit) : (hex.match(/../g) ?? []);
  const [r = 0, g = 0, b = 0, alpha = 255] = digits.map((pair) => Number.parseInt(pair, 16));
  return { r: r / 255, g: g / 255, b: b / 255, alpha: alpha / 255 };
}

function hslToRgb(h: number, s: number, l: number): [number, number, number] {
  const a = s * Math.min(l, 1 - l);
  const f = (n: number) => {
    const k = (n + h / 30) % 12;
    return l - a * Math.max(-1, Math.min(k - 3, 9 - k, 1));
  };
  return [f(0), f(8), f(4)];
}

function linearToSrgb(value: number): number {
  return value <= 0.0031308 ? 12.92 * value : 1.055 * value ** (1 / 2.4) - 0.055;
}

/** OKLCH → sRGB. sRGB 범위를 벗어난 색은 채널을 잘라 낸다(브라우저의 표시와 조금 다를 수 있다). */
function oklchToRgb(
  lightness: number,
  chroma: number,
  hueDegrees: number,
): [number, number, number] {
  const radians = (hueDegrees * Math.PI) / 180;
  const a = chroma * Math.cos(radians);
  const b = chroma * Math.sin(radians);
  const l = (lightness + 0.3963377774 * a + 0.2158037573 * b) ** 3;
  const m = (lightness - 0.1055613458 * a - 0.0638541728 * b) ** 3;
  const s = (lightness - 0.0894841775 * a - 1.291485548 * b) ** 3;
  return [
    4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
    -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
    -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s,
  ].map((value) => clamp01(linearToSrgb(value))) as [number, number, number];
}

/**
 * CSS 색 값을 sRGB로 읽는다.
 * 토큰에 쓰는 표기만 다룬다: `#rgb`·`#rrggbb`(알파 포함), `rgb()`, `hsl()`, `oklch()`, `white`·`black`.
 *
 * @throws 다루지 않는 표기면 던진다. 대비를 계산할 수 없는 토큰을 조용히 넘기지 않기 위해서다
 */
export function parseColor(input: string): Rgb {
  const value = input.trim().toLowerCase();
  if (value === 'white') return { r: 1, g: 1, b: 1, alpha: 1 };
  if (value === 'black') return { r: 0, g: 0, b: 0, alpha: 1 };

  const hex = /^#([0-9a-f]{3,4}|[0-9a-f]{6}|[0-9a-f]{8})$/.exec(value);
  if (hex?.[1] !== undefined) return parseHex(hex[1]);

  const call = /^(rgba?|hsla?|oklch)\((.*)\)$/.exec(value);
  if (call !== null) {
    const [, name = '', body = ''] = call;
    const [colorPart = '', alphaPart] = body.split('/');
    const parts = colorPart.split(/[\s,]+/).filter((part) => part !== '');
    // 옛 표기 rgba(0, 0, 0, 0.5)의 네 번째 값
    const alphaText = alphaPart ?? (parts.length === 4 ? parts.pop() : undefined);
    const [first, second, third] = parts;
    if (parts.length !== 3 || first === undefined || second === undefined || third === undefined) {
      throw new Error(`색 값을 해석할 수 없습니다: "${input}"`);
    }
    const alpha = alphaText === undefined ? 1 : clamp01(channel(alphaText, 1));
    let rgb: [number, number, number];
    if (name.startsWith('rgb')) {
      rgb = [channel(first, 255), channel(second, 255), channel(third, 255)];
    } else if (name.startsWith('hsl')) {
      rgb = hslToRgb(((hue(first) % 360) + 360) % 360, channel(second, 100), channel(third, 100));
    } else {
      // 채도는 숫자 그대로이고, 백분율이면 100%가 0.4다
      const chroma = channel(second, 1) * (second.endsWith('%') ? 0.4 : 1);
      rgb = oklchToRgb(channel(first, 1), chroma, hue(third));
    }
    const [r, g, b] = rgb;
    return { r: clamp01(r), g: clamp01(g), b: clamp01(b), alpha };
  }
  throw new Error(
    `색 값을 해석할 수 없습니다: "${input}" (16진수, rgb, hsl, oklch 표기만 다룹니다)`,
  );
}

/** 반투명한 색을 배경 위에 얹었을 때 보이는 색 */
export function composite(foreground: Rgb, background: Rgb): Rgb {
  const mix = (front: number, back: number) =>
    front * foreground.alpha + back * (1 - foreground.alpha);
  return {
    r: mix(foreground.r, background.r),
    g: mix(foreground.g, background.g),
    b: mix(foreground.b, background.b),
    alpha: 1,
  };
}

/** WCAG 상대 휘도 (0=검정, 1=흰색) */
export function relativeLuminance(color: Rgb): number {
  const linear = (value: number) =>
    value <= 0.04045 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4;
  return 0.2126 * linear(color.r) + 0.7152 * linear(color.g) + 0.0722 * linear(color.b);
}

/**
 * 두 색의 WCAG 대비(1~21). 글자가 반투명하면 배경 위에 얹은 색으로 계산한다.
 *
 * @throws 배경이 반투명하면 던진다. 그 뒤에 무엇이 있는지 알 수 없어 계산할 수 없다
 */
export function contrastRatio(foreground: Rgb, background: Rgb): number {
  if (background.alpha < 1) throw new Error('배경색이 반투명하면 대비를 계산할 수 없습니다');
  const front = relativeLuminance(composite(foreground, background));
  const back = relativeLuminance(background);
  return (Math.max(front, back) + 0.05) / (Math.min(front, back) + 0.05);
}

/** 대표 색 위에 올릴 글자색의 기본 후보: 흰색과, 순수 검정을 피한 짙은 회색 */
// eslint-disable-next-line kasl/no-raw-color -- 부품의 색이 아니라 대비 계산의 기준값이다
const READABLE_TEXT_CANDIDATES: readonly string[] = ['#ffffff', '#1a1a1a'];

/**
 * 배경 위에서 가장 잘 읽히는 글자색을 후보에서 고른다.
 * 관리자 테마의 대표 색이 밝아도 버튼 글자가 읽히게 하는 데 쓴다.
 *
 * @returns 고른 색과 그 대비. 대비가 4.5에 못 미치면 호출한 쪽이 대표 색을 거부해야 한다
 */
export function readableTextColor(
  background: string,
  candidates: readonly string[] = READABLE_TEXT_CANDIDATES,
): { color: string; ratio: number } {
  const back = parseColor(background);
  let best: { color: string; ratio: number } | undefined;
  for (const candidate of candidates) {
    const ratio = contrastRatio(parseColor(candidate), back);
    if (best === undefined || ratio > best.ratio) best = { color: candidate, ratio };
  }
  if (best === undefined) throw new Error('글자색 후보가 없습니다');
  return best;
}
