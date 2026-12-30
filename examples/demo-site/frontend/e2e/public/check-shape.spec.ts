import { type Locator, type Page, expect, test } from '@playwright/test';
import { chooseTheme, main, open } from './helpers.ts';

/*
 * 공개 화면 폼의 체크박스·라디오: 관리자 화면과 같은 직접 그린 모양(`kasl-check`)과 마우스 판을
 * 공개 토큰으로 그려진 색에서 본다. 밝게·어둡게·선명하게·Windows 대비 테마.
 * - 모양: 브라우저 기본 모양이 아니고(appearance: none) 24×24px, 2px 테두리가 바탕과 3:1 이상
 * - 켜짐: 체크박스는 채움 바탕 + 테두리로 그린 체크(체크와 채움 3:1 이상), 라디오는 대표 색 테두리 + 점
 * - 마우스: 상자나 레이블 글자 위에서 둘레 3px 옅은 판(Windows 대비 테마는 2px 점선), 치우면 없다
 * - 초점: 2px 이상의 실선, 바탕과 3:1 이상, 마우스 판과 겹쳐도 남는다
 * - 오류: 상자 테두리와 줄의 바탕이 입력란의 오류와 같은 색이고, 배치가 밀리지 않는다(Windows 대비 테마는 굵은 테두리)
 * 공개 폼(`SiteForm`)은 문의하기, 회원 폼(`memberClassNames`)은 가입 화면의 나이 확인 라디오로 본다.
 */

type Theme = 'light' | 'dark' | 'more' | 'forced';
const THEMES: readonly Theme[] = ['light', 'dark', 'more', 'forced'];

async function openIn(page: Page, path: string, theme: Theme): Promise<void> {
  if (theme === 'more') await page.emulateMedia({ contrast: 'more' });
  if (theme === 'forced') await page.emulateMedia({ forcedColors: 'active' });
  await chooseTheme(page, theme === 'dark' ? 'dark' : 'light');
  await open(page, path);
}

interface Drawn {
  appearance: string;
  width: number;
  height: number;
  borderWidth: string;
  borderStyle: string;
  /** 테두리와 뒤 바탕의 대비 */
  border: number;
  /** 켜짐 표시(::before)가 그려지는지 */
  mark: boolean;
  /** 체크(::before 테두리)와 상자 바탕의 대비. 라디오는 점과 뒤 바탕의 대비 */
  markContrast: number;
  boxShadow: string;
  /** 둘레 판(반투명 그림자)을 뒤 바탕에 겹쳐 그린 색과 그 바탕의 대비 (판이 없으면 1) */
  ring: number;
  outlineStyle: string;
  outlineWidth: number;
  /** 초점 선과 뒤 바탕의 대비 */
  outline: number;
}

/** 그려진 모양과 색. 색은 캔버스에 칠해 sRGB로 읽는다(light-dark()·color-mix()도 같은 방법으로 읽힌다) */
async function drawn(locator: Locator): Promise<Drawn> {
  return locator.evaluate((element) => {
    const canvas = document.createElement('canvas');
    canvas.width = 1;
    canvas.height = 1;
    const context = canvas.getContext('2d', { willReadFrequently: true });
    if (context === null) throw new Error('canvas');
    type Rgb = [number, number, number];
    const paint = (colors: string[]): Rgb => {
      context.clearRect(0, 0, 1, 1);
      for (const color of colors) {
        context.fillStyle = color;
        context.fillRect(0, 0, 1, 1);
      }
      const [r = 0, g = 0, b = 0] = context.getImageData(0, 0, 1, 1).data;
      return [r, g, b];
    };
    const opaque = (color: string) => {
      context.clearRect(0, 0, 1, 1);
      context.fillStyle = color;
      context.fillRect(0, 0, 1, 1);
      return (context.getImageData(0, 0, 1, 1).data[3] ?? 0) > 250;
    };
    /** 요소 뒤의 불투명한 바탕(계산값). 투명하면 조상으로 거슬러 올라간다 */
    const behind = (node: Element | null): string => {
      for (let current = node; current !== null; current = current.parentElement) {
        const color = getComputedStyle(current).backgroundColor;
        if (opaque(color)) return color;
      }
      return 'white';
    };
    const luminance = ([r, g, b]: Rgb) => {
      const channel = (value: number) => {
        const c = value / 255;
        return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
      };
      return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b);
    };
    const contrast = (a: Rgb, b: Rgb) => {
      const [high, low] = [luminance(a), luminance(b)].sort((x, y) => y - x) as [number, number];
      return (high + 0.05) / (low + 0.05);
    };
    const style = getComputedStyle(element);
    const before = getComputedStyle(element, '::before');
    const baseColor = behind(element.parentElement);
    const base = paint([baseColor]);
    const box = paint([behind(element)]);
    const mark = before.content !== 'none' && before.content !== 'normal';
    const ring = /^(.*) 0px 0px 0px 3px$/.exec(style.boxShadow)?.[1];
    const rect = element.getBoundingClientRect();
    const isRadio = (element as HTMLInputElement).type === 'radio';
    return {
      appearance: style.appearance,
      width: rect.width,
      height: rect.height,
      borderWidth: style.borderTopWidth,
      borderStyle: style.borderTopStyle,
      border: contrast(paint([style.borderTopColor]), base),
      mark,
      markContrast: mark
        ? contrast(
            paint([isRadio ? before.borderTopColor : before.borderRightColor]),
            isRadio ? base : box,
          )
        : 1,
      boxShadow: style.boxShadow,
      ring: ring === undefined ? 1 : contrast(paint([baseColor, ring]), base),
      outlineStyle: style.outlineStyle,
      outlineWidth: Number.parseFloat(style.outlineWidth),
      outline: contrast(paint([style.outlineColor]), base),
    };
  });
}

/** 직접 그린 모양: 24×24px, 2px 실선 테두리가 바탕과 3:1 이상 (Windows 대비 테마는 시스템 색이라 대비를 재지 않는다) */
async function expectShape(locator: Locator, theme: Theme, label: string): Promise<void> {
  const shape = await drawn(locator);
  expect(shape.appearance, `${label}: 직접 그린 모양`).toBe('none');
  expect(shape.width, label).toBe(24);
  expect(shape.height, label).toBe(24);
  expect(shape.borderWidth, `${label}: 테두리`).toBe('2px');
  expect(shape.borderStyle, label).toBe('solid');
  if (theme !== 'forced') expect(shape.border, `${label}: 테두리 대비`).toBeGreaterThanOrEqual(3);
}

async function expectRing(locator: Locator, theme: Theme, label: string): Promise<void> {
  const shape = await drawn(locator);
  if (theme === 'forced') {
    expect(shape.outlineStyle, `${label}: 점선`).toBe('dotted');
    expect(shape.outlineWidth, label).toBe(2);
    return;
  }
  expect(shape.boxShadow, `${label}: 둘레 3px 판`).toMatch(/ 0px 0px 0px 3px$/);
  expect(shape.ring, `${label}: 바탕과 다른 판`).toBeGreaterThan(1.1);
}

async function expectNoRing(locator: Locator, label: string): Promise<void> {
  const shape = await drawn(locator);
  expect(shape.boxShadow, label).toBe('none');
  expect(shape.outlineStyle, label).toBe('none');
}

async function moveAway(page: Page): Promise<void> {
  await page.mouse.move(0, 0);
}

/** 상자와 그 줄의 모양과 자리. 자리는 줄 안에서 재고(위에 뜬 다른 오류로 화면이 밀려도 같다) 줄의 크기를 함께 본다 */
async function rowOf(locator: Locator) {
  return locator.evaluate((element) => {
    const row = element.parentElement;
    if (row === null) throw new Error('row');
    const box = element.getBoundingClientRect();
    const around = row.getBoundingClientRect();
    const style = getComputedStyle(element);
    return {
      borderColor: style.borderTopColor,
      borderWidth: style.borderTopWidth,
      background: getComputedStyle(row).backgroundColor,
      place: [box.x - around.x, box.y - around.y, box.width, around.width, around.height],
    };
  });
}

/** `rowOf`의 `place`에 든 값의 이름. 순서가 같다 */
const PLACE = ['상자의 가로 자리', '상자의 세로 자리', '상자의 폭', '줄의 폭', '줄의 높이'];

/** 오류가 난 상자: 같은 폼에서 오류가 난 입력란의 선·바탕과 같은 색이고, 자리와 크기는 오류 전과 같다 */
async function expectInvalidLook(
  locator: Locator,
  before: Awaited<ReturnType<typeof rowOf>>,
  input: Locator,
  theme: Theme,
  label: string,
): Promise<void> {
  const after = await rowOf(locator);
  // 화면 위에서 잰 두 값의 차라, 줄이 화면의 다른 높이로 옮겨지면 소수점 아래 다섯째 자리가 달라진다(Firefox).
  // 브라우저가 배치에 쓰는 가장 작은 단위(1/64px)보다 작은 0.005px까지만 같은 자리로 본다
  expect(after.place).toHaveLength(before.place.length);
  for (const [index, value] of after.place.entries()) {
    expect(value, `${label}: 배치가 밀리지 않음 (${PLACE[index] ?? ''})`).toBeCloseTo(
      before.place[index] ?? Number.NaN,
      2,
    );
  }
  if (theme === 'forced') {
    expect(after.borderWidth, `${label}: 굵은 테두리`).toBe('4px');
    return;
  }
  const field = await input.evaluate((element) => {
    const style = getComputedStyle(element);
    return { line: style.boxShadow, background: style.backgroundColor };
  });
  expect(after.borderColor, `${label}: 오류 전과 다른 색`).not.toBe(before.borderColor);
  expect(field.line, `${label}: 입력란의 오류 선과 같은 색`).toContain(after.borderColor);
  expect(after.background, `${label}: 입력란의 오류 바탕과 같은 색`).toBe(field.background);
  expect(after.borderWidth, label).toBe('2px');
  expect((await drawn(locator)).border, `${label}: 테두리 대비`).toBeGreaterThanOrEqual(3);
}

test.describe('공개 화면 폼의 체크박스·라디오', () => {
  for (const theme of THEMES) {
    test(`${theme}: 문의하기의 체크박스는 직접 그린 모양이고, 켜짐은 채움 + 체크, 마우스 판과 초점 선이 보인다`, async ({
      page,
    }) => {
      await openIn(page, '/contact', theme);
      const transfer = main(page).getByRole('checkbox', {
        name: /개인정보의 국외 이전에 동의합니다/,
      });
      const consent = main(page).getByRole('checkbox', { name: /개인정보 수집·이용에 동의합니다/ });
      await expect(transfer).not.toBeChecked();

      await expectShape(transfer, theme, '체크박스');
      // 동의 체크박스는 개인정보 안내 상자(한 단 올린 바탕) 가까이에 있어도 같은 모양이다
      await expectShape(consent, theme, '동의 체크박스');
      expect(
        (await drawn(transfer)).mark,
        '선택하지 않은 체크박스에는 체크 표시가 없어야 합니다',
      ).toBe(false);

      await expectNoRing(transfer, '마우스 전');
      await transfer.hover();
      await expectRing(transfer, theme, '상자 위');
      await moveAway(page);
      await expectNoRing(transfer, '마우스를 치운 뒤');
      await main(page).locator('label', { hasText: '개인정보의 국외 이전에 동의합니다' }).hover();
      await expectRing(transfer, theme, '레이블 글자 위');

      await transfer.check();
      const on = await drawn(transfer);
      expect(on.mark, '켜짐: 테두리로 그린 체크').toBe(true);
      if (theme !== 'forced') expect(on.markContrast, '체크와 채움').toBeGreaterThanOrEqual(3);
      await expectRing(transfer, theme, '켜진 상자의 레이블 위');

      await moveAway(page);
      await transfer.focus();
      await page.keyboard.press('Shift+Tab');
      await page.keyboard.press('Tab');
      await expect(transfer).toBeFocused();
      await transfer.hover();
      const focused = await drawn(transfer);
      expect(focused.outlineStyle, '초점 선').toBe('solid');
      expect(focused.outlineWidth).toBeGreaterThanOrEqual(2);
      if (theme !== 'forced') {
        expect(focused.outline, '초점 선 대비').toBeGreaterThanOrEqual(3);
        expect(focused.boxShadow, '마우스 판과 함께').toMatch(/ 0px 0px 0px 3px$/);
      }
    });

    test(`${theme}: 회원 가입의 라디오는 원으로 그리고, 고르면 대비 있는 점이 보이며, 레이블 위에서도 마우스 판이 보인다`, async ({
      page,
    }) => {
      await openIn(page, '/member/signup', theme);
      const over = main(page).getByRole('radio', { name: '만 14세 이상입니다' });
      await expect(over).not.toBeChecked();
      await expectShape(over, theme, '라디오');
      expect(
        await over.evaluate((element) => getComputedStyle(element).borderTopLeftRadius),
        '원',
      ).toBe('50%');

      await expectNoRing(over, '마우스 전');
      await main(page).locator('label', { hasText: '만 14세 이상입니다' }).hover();
      await expectRing(over, theme, '레이블 글자 위');

      await over.check();
      const chosen = await drawn(over);
      expect(chosen.mark, '고름: 가운데 점').toBe(true);
      if (theme !== 'forced') expect(chosen.markContrast, '점과 바탕').toBeGreaterThanOrEqual(3);
    });

    test(`${theme}: 필수인데 선택하지 않고 보내면 체크박스·라디오도 입력란처럼 오류 색으로 바뀌고 초점 선이 함께 보인다`, async ({
      page,
    }) => {
      await openIn(page, '/contact', theme);
      const consent = main(page).getByRole('checkbox', { name: /개인정보 수집·이용에 동의합니다/ });
      const consentBefore = await rowOf(consent);
      await main(page).getByRole('button', { name: '보내기' }).click();
      await expect(consent).toHaveAttribute('aria-invalid', 'true');
      await expect(consent).toHaveAccessibleDescription(/동의/);
      const contactInput = main(page).locator('input.kasl-control[aria-invalid="true"]').first();
      await expectInvalidLook(consent, consentBefore, contactInput, theme, '동의 체크박스');

      await open(page, '/privacy-request');
      const kinds = main(page)
        .getByRole('group', { name: /요구하실 내용/ })
        .getByRole('checkbox');
      const relations = main(page).getByRole('radiogroup').getByRole('radio');
      const kindsBefore = [await rowOf(kinds.first()), await rowOf(kinds.last())] as const;
      const relationBefore = await rowOf(relations.last());
      await main(page).getByRole('button', { name: '요구 보내기' }).click();
      await expect(kinds.first()).toBeFocused();
      // 오류는 첫 항목이 알리고 나머지는 모양만 같다
      await expect(kinds.first()).toHaveAttribute('aria-invalid', 'true');
      await expect(kinds.last()).not.toHaveAttribute('aria-invalid');
      const input = main(page).locator('.kasl-control[aria-invalid="true"]').first();
      await expectInvalidLook(kinds.first(), kindsBefore[0], input, theme, '묶음의 첫 체크박스');
      await expectInvalidLook(kinds.last(), kindsBefore[1], input, theme, '묶음의 끝 체크박스');
      await expectInvalidLook(relations.last(), relationBefore, input, theme, '라디오');

      await page.keyboard.press('Tab');
      const focused = await drawn(kinds.nth(1));
      expect(focused.outlineStyle, '오류와 함께 보이는 초점 선').toBe('solid');
      expect(focused.outlineWidth).toBeGreaterThanOrEqual(2);
      if (theme !== 'forced') {
        expect(focused.outline, '초점 선 대비').toBeGreaterThanOrEqual(3);
      }
    });
  }
});
