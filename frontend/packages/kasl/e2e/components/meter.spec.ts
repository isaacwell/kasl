import { type Locator, expect, test } from '@playwright/test';
import { installColorTools, lineContrast } from '../color-tools.ts';
import { TOKEN_SETS, focusPatternStart, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Meter (https://www.w3.org/WAI/ARIA/apg/patterns/meter/): 키보드 규칙이 없다. 구조와, 초점을 받지 않는지를
 * 실제 브라우저로 본다. 기본 <meter>의 막대는 브라우저마다 속 구조가 달라 다시 칠할 수 없어 막대를 직접 그린다.
 * 그 모양이 엔진과 관계없이 토큰대로인지도 본다.
 */

/** 막대의 계산된 모양: 채운 부분의 바탕색·바탕 그림, 틀 선(::before)의 색·두께, 틀과 채운 부분의 폭 */
async function bar(meter: Locator) {
  return meter.evaluate((element) => {
    const track = element.parentElement?.querySelector('.kasl-meter');
    const fill = track?.querySelector('.kasl-meter-fill');
    if (!(track instanceof HTMLElement) || !(fill instanceof HTMLElement)) throw new Error('막대');
    const canvas = document.createElement('canvas');
    canvas.width = 1;
    canvas.height = 1;
    const context = canvas.getContext('2d', { willReadFrequently: true });
    if (context === null) throw new Error('canvas');
    const rgba = (color: string) => {
      context.clearRect(0, 0, 1, 1);
      context.fillStyle = '#000';
      context.fillStyle = color;
      context.fillRect(0, 0, 1, 1);
      return [...context.getImageData(0, 0, 1, 1).data].join(',');
    };
    /** 토큰·시스템 색을 막대 안의 탐침으로 읽는다(같은 forced-color-adjust 아래) */
    const resolve = (value: string) => {
      const probe = document.createElement('i');
      probe.style.backgroundColor = value;
      track.append(probe);
      const color = getComputedStyle(probe).backgroundColor;
      probe.remove();
      return rgba(color);
    };
    const fillStyle = getComputedStyle(fill);
    const line = getComputedStyle(track, '::before');
    return {
      hidden: track.getAttribute('aria-hidden'),
      fill: rgba(fillStyle.backgroundColor),
      fillRaw: fillStyle.backgroundColor,
      fillImage: fillStyle.backgroundImage,
      fillHeight: fill.getBoundingClientRect().height,
      line: rgba(line.backgroundColor),
      lineRaw: line.backgroundColor,
      lineHeight: Number.parseFloat(line.height),
      ratio: fill.getBoundingClientRect().width / track.getBoundingClientRect().width,
      primary: resolve('var(--color-primary)'),
      lineStrong: resolve('var(--color-line-strong)'),
      highlight: resolve('Highlight'),
      canvasText: resolve('CanvasText'),
      canvas: resolve('Canvas'),
    };
  });
}

for (const tokens of TOKEN_SETS) {
  test.describe(`게이지 (${tokens} 토큰)`, () => {
    test('구조: 레이블이 이름이고 값 글이 읽힌다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'meter');

      await expect(section.getByRole('meter', { name: '신청 마감률' })).toHaveAttribute(
        'aria-valuetext',
        '75%',
      );
      await expect(section.getByRole('meter', { name: '첨부 파일 용량' })).toHaveAttribute(
        'aria-valuetext',
        '10MB 중 7.5MB',
      );
      await expect(section).toMatchAriaSnapshot(`
        - heading "게이지" [level=2]
        - text: 신청 마감률
        - meter "신청 마감률"
        - text: 첨부 파일 용량
        - meter "첨부 파일 용량"
      `);
    });

    test('Tab은 게이지에 멈추지 않는다 (바꿀 수 있는 값이 아니다)', async ({ page }) => {
      await openCatalogue(page, tokens);

      await focusPatternStart(page, 'meter');
      await page.keyboard.press('Tab');
      const inside = await page.evaluate(
        () => document.activeElement?.closest('[data-pattern="meter"]') !== null,
      );
      expect(inside).toBe(false);
    });

    for (const theme of ['light', 'dark'] as const) {
      test(`${theme}: 막대는 슬라이더처럼 그린다(채운 부분 primary·그라데이션 없음, 틀 line-strong, 값 비율, 3:1)`, async ({
        page,
      }) => {
        await openCatalogue(page, tokens, theme);
        await installColorTools(page);
        const section = pattern(page, 'meter');

        for (const name of ['신청 마감률', '첨부 파일 용량']) {
          const meter = section.getByRole('meter', { name });
          const look = await bar(meter);
          expect(look.hidden).toBe('true');
          expect(look.fill).toBe(look.primary);
          expect(look.fillImage).toBe('none');
          expect(look.fillHeight).toBeCloseTo(6, 0);
          expect(look.line).toBe(look.lineStrong);
          expect(look.lineHeight).toBe(4);
          // 두 견본 모두 75%(75/100, 7.5/10)
          expect(look.ratio).toBeCloseTo(0.75, 2);
          // 틀 선과 채운 부분이 바탕과 3:1 (1.4.11)
          const track = meter.locator('xpath=..').locator('.kasl-meter');
          expect(await lineContrast(track, look.fillRaw)).toBeGreaterThanOrEqual(3);
          expect(await lineContrast(track, look.lineRaw)).toBeGreaterThanOrEqual(3);
        }
      });
    }

    test('Windows 대비 테마: 틀은 CanvasText, 채운 부분은 Highlight로 보인다', async ({ page }) => {
      await page.emulateMedia({ forcedColors: 'active' });
      await openCatalogue(page, tokens);
      const meter = pattern(page, 'meter').getByRole('meter', { name: '신청 마감률' });

      const look = await bar(meter);
      expect(look.fill).toBe(look.highlight);
      expect(look.line).toBe(look.canvasText);
      expect(look.fill).not.toBe(look.canvas);
      expect(look.ratio).toBeCloseTo(0.75, 2);
    });
  });
}
