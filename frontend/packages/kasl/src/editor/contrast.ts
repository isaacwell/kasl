/*
 * 글자 색의 대비 계산과 어두운 테마용 밝기 보정.
 * 서버(Java `ColorContrast`)도 저장할 때 같은 계산을 다시 하므로 부동소수 연산만 쓰고 순서를 바꾸지 않는다.
 */

export type RgbTuple = readonly [number, number, number];

/** 저장본에 적는 색상 값의 형식 */
export const HEX_RE = /^#[0-9a-f]{6}$/i;

/** 본문이 놓이는 배경색. 대비를 이 값과 비교한다 */
export interface ContentBackground {
  /** 밝은 테마의 본문 배경 (`#rrggbb`) */
  light: string;
  /** 어두운 테마의 본문 배경 (`#rrggbb`) */
  dark: string;
}

export function toHex(rgb: readonly number[]): string {
  return `#${rgb.map((value) => Math.round(value).toString(16).padStart(2, '0')).join('')}`;
}

/** 기본 배경: 밝은 테마는 흰색, 어두운 테마는 관리자 화면의 바탕(`--color-surface`)과 같은 값 */
export const DEFAULT_CONTENT_BACKGROUND: ContentBackground = {
  light: toHex([255, 255, 255]),
  dark: toHex([27, 28, 31]),
};

/** 기준: 본문 글자 4.5:1, 큰 글자 3:1 (KWCAG 5.4.3) */
export const TEXT_CONTRAST = 4.5;
export const LARGE_TEXT_CONTRAST = 3;

export function parseHex(hex: string): RgbTuple {
  return [
    parseInt(hex.slice(1, 3), 16),
    parseInt(hex.slice(3, 5), 16),
    parseInt(hex.slice(5, 7), 16),
  ];
}

function channel(value: number): number {
  const scaled = value / 255;
  return scaled <= 0.04045 ? scaled / 12.92 : Math.pow((scaled + 0.055) / 1.055, 2.4);
}

/** WCAG 2.x 상대 휘도 */
export function luminance(hex: string): number {
  const [red, green, blue] = parseHex(hex);
  return 0.2126 * channel(red) + 0.7152 * channel(green) + 0.0722 * channel(blue);
}

/** 두 색의 대비 (1~21) */
export function contrast(first: string, second: string): number {
  const a = luminance(first);
  const b = luminance(second);
  return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
}

/** @returns [색상 0~1, 채도 0~1, 밝기 0~1] */
export function rgbToHsl(rgb: RgbTuple): [number, number, number] {
  const red = rgb[0] / 255;
  const green = rgb[1] / 255;
  const blue = rgb[2] / 255;
  const max = Math.max(red, green, blue);
  const min = Math.min(red, green, blue);
  const lightness = (max + min) / 2;
  if (max === min) return [0, 0, lightness];
  const delta = max - min;
  const saturation = lightness > 0.5 ? delta / (2 - max - min) : delta / (max + min);
  let hue: number;
  if (max === red) hue = (green - blue) / delta + (green < blue ? 6 : 0);
  else if (max === green) hue = (blue - red) / delta + 2;
  else hue = (red - green) / delta + 4;
  return [hue / 6, saturation, lightness];
}

/** sRGB → OKLab [L, a, b] */
function oklab(rgb: RgbTuple): [number, number, number] {
  const red = channel(rgb[0]);
  const green = channel(rgb[1]);
  const blue = channel(rgb[2]);
  const l = Math.cbrt(0.4122214708 * red + 0.5363325363 * green + 0.0514459929 * blue);
  const m = Math.cbrt(0.2119034982 * red + 0.6806995451 * green + 0.1073969566 * blue);
  const s = Math.cbrt(0.0883024619 * red + 0.2817188376 * green + 0.6299787005 * blue);
  return [
    0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s,
    1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s,
    0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s,
  ];
}

/** sRGB → OKLCH [L 0~1, C, h 라디안] */
export function oklch(rgb: RgbTuple): [number, number, number] {
  const [lightness, a, b] = oklab(rgb);
  return [lightness, Math.hypot(a, b), Math.atan2(b, a)];
}

/** OKLCH → 선형 sRGB (색역 밖이면 0~1을 벗어난다) */
function linear(lightness: number, chroma: number, hue: number): [number, number, number] {
  const a = chroma * Math.cos(hue);
  const b = chroma * Math.sin(hue);
  const l = Math.pow(lightness + 0.3963377774 * a + 0.2158037573 * b, 3);
  const m = Math.pow(lightness - 0.1055613458 * a - 0.0638541728 * b, 3);
  const s = Math.pow(lightness - 0.0894841775 * a - 1.291485548 * b, 3);
  return [
    4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
    -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
    -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s,
  ];
}

const inGamut = (rgb: readonly number[]) =>
  rgb.every((value) => value >= -1e-6 && value <= 1 + 1e-6);

/** 선형 값 → sRGB 0~255 */
const unchannel = (value: number) =>
  (value <= 0.0031308 ? 12.92 * value : 1.055 * Math.pow(value, 1 / 2.4) - 0.055) * 255;

/** OKLCH의 색. 색역 밖이면 채도만 색역 안에 드는 가장 큰 값으로 줄인다(이분 탐색 30번) */
function oklchHex(lightness: number, chroma: number, hue: number): string {
  let fitted = chroma;
  if (!inGamut(linear(lightness, fitted, hue))) {
    let low = 0;
    let high = fitted;
    for (let i = 0; i < 30; i += 1) {
      const middle = (low + high) / 2;
      if (inGamut(linear(lightness, middle, hue))) low = middle;
      else high = middle;
    }
    fitted = low;
  }
  return toHex(
    linear(lightness, fitted, hue).map((value) => unchannel(Math.min(1, Math.max(0, value)))),
  );
}

/**
 * 어두운 테마에서 보일 색. OKLCH의 색상(h)과 채도(C)는 그대로 두고 밝기(L)만 0.01씩 올려
 * 어두운 배경과의 대비가 기준을 넘는 첫 값을 고른다(색역을 벗어나면 채도만 줄인다). 이미 넘으면 그대로 둔다.
 */
export function adjustForDark(
  hex: string,
  threshold: number = TEXT_CONTRAST,
  darkBackground: string = DEFAULT_CONTENT_BACKGROUND.dark,
): string {
  if (contrast(hex, darkBackground) >= threshold) return hex.toLowerCase();
  const [lightness, chroma, hue] = oklch(parseHex(hex));
  for (let step = 1; step <= 100; step += 1) {
    const next = oklchHex(Math.max(0, Math.min(1, lightness + step / 100)), chroma, hue);
    if (contrast(next, darkBackground) >= threshold) return next;
  }
  return toHex([255, 255, 255]);
}

/**
 * 글자가 놓인 블록에 따른 기준. 제목 2(24px 굵게)와 제목 3(20px 굵게)은 큰 글자(굵은 18.66px 이상)라 3:1,
 * 그 밖은 4.5:1이다. 출력 화면의 글자 크기가 이보다 작으면 사이트가 기준을 높여야 한다.
 */
export function thresholdFor(blockName: string, level?: number): number {
  return blockName === 'heading' && (level === 2 || level === 3)
    ? LARGE_TEXT_CONTRAST
    : TEXT_CONTRAST;
}

/** 색 이름의 종류. 화면 낭독기 사용자에게 값(#rrggbb)과 함께 읽어 준다 */
export type ColorName =
  | 'black'
  | 'white'
  | 'gray'
  | 'red'
  | 'orange'
  | 'brown'
  | 'yellow'
  | 'green'
  | 'cyan'
  | 'blue'
  | 'purple'
  | 'pink';

export type ColorTone = 'dark' | 'plain' | 'light';

/** 색상 값을 사람이 아는 이름으로 어림한다 (정확한 색 이름이 아니라 "어두운 파랑" 정도의 안내). */
export function describeColor(hex: string): { name: ColorName; tone: ColorTone } {
  const [hue, saturation, lightness] = rgbToHsl(parseHex(hex));
  const degrees = hue * 360;
  if (lightness <= 0.06) return { name: 'black', tone: 'plain' };
  if (lightness >= 0.96) return { name: 'white', tone: 'plain' };
  const tone: ColorTone = lightness < 0.3 ? 'dark' : lightness > 0.7 ? 'light' : 'plain';
  if (saturation < 0.12) return { name: 'gray', tone };
  let name: ColorName;
  if (degrees < 15 || degrees >= 345) name = 'red';
  else if (degrees < 45) name = lightness < 0.4 ? 'brown' : 'orange';
  else if (degrees < 70) name = lightness < 0.35 ? 'brown' : 'yellow';
  else if (degrees < 165) name = 'green';
  else if (degrees < 200) name = 'cyan';
  else if (degrees < 255) name = 'blue';
  else if (degrees < 290) name = 'purple';
  else name = 'pink';
  return { name, tone };
}
