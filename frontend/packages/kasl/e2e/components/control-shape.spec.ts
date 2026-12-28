import { type Locator, type Page, expect, test } from '@playwright/test';
import { installColorTools, lineContrast } from '../color-tools.ts';
import { TOKEN_SETS, type TokenSet, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * 입력란과 버튼의 모양을 실제 브라우저에서 본다.
 * - 입력란(`kasl-control`): 평소 채움 + 아래 선 2px, 마우스면 채움이 진해지고, 초점이면 채움은 그대로이고 네 변 2px 초점 색,
 *   오류는 위험 색 바탕, 쓸 수 없으면 채움 없음. 회색 상자 안의 채움은 상자와 다르다(밝은 테마에서 더 밝다).
 *   선은 맞닿은 채움과 3:1 이상이다(1.4.11·2.4.7).
 * - 버튼: 테두리 있는 보통 버튼은 2px이고, 높이는 40px, 폭은 1px 테두리로 그린 것과 같다. 작은 버튼은 1px.
 * 입력란은 부품 목록에 같은 클래스의 칸을 넣어 상태마다 하나씩 본다(부품의 상태 조합이 모두 견본에 있지는 않다).
 */

type Theme = 'light' | 'dark' | 'more';
const THEMES: readonly Theme[] = ['light', 'dark', 'more'];

type Rgba = [number, number, number, number];

interface Shadow {
  color: Rgba;
  lengths: number[];
  inset: boolean;
}

interface Look {
  background: Rgba;
  shadows: Shadow[];
}

async function open(page: Page, tokens: TokenSet, theme: Theme): Promise<void> {
  if (theme === 'more') await page.emulateMedia({ contrast: 'more' });
  await openCatalogue(page, tokens, theme === 'dark' ? 'dark' : 'light');
  // 색 전환 도중의 값을 읽지 않는다
  await page.addStyleTag({ content: '* { transition: none !important; }' });
}

/** 상태마다 하나씩 입력란을 넣는다. 흰 판(`bg-surface`)과 회색 상자(`bg-surface-raised`) 안 */
async function insertProbe(page: Page): Promise<void> {
  await page.evaluate(() => {
    const control = 'kasl-control min-h-10 w-full px-3 py-1.5 text-base';
    const probe = document.createElement('div');
    probe.id = 'control-probe';
    probe.className = 'bg-surface flex flex-col gap-3 p-4';
    probe.innerHTML = `
      <input class="${control}" aria-label="평소">
      <input class="${control}" aria-label="오류" aria-invalid="true">
      <input class="${control}" aria-label="쓸 수 없음" disabled>
      <div class="${control}" role="combobox" tabindex="0" aria-label="쓸 수 없는 선택 칸" aria-disabled="true">고르세요</div>
      <textarea class="${control}" aria-label="여러 줄"></textarea>
      <div class="bg-surface-raised p-4" data-gray-box>
        <input class="${control}" aria-label="회색 상자 안">
      </div>`;
    document.querySelector('main')?.prepend(probe);
  });
}

/** 그려진 바탕과 그림자. 색은 캔버스에 칠해 sRGB로 읽는다(color-mix()·light-dark()도 같은 방법으로 읽힌다) */
async function look(locator: Locator): Promise<Look> {
  return locator.evaluate((element) => {
    const canvas = document.createElement('canvas');
    canvas.width = 1;
    canvas.height = 1;
    const context = canvas.getContext('2d', { willReadFrequently: true });
    if (context === null) throw new Error('canvas');
    const rgba = (color: string): [number, number, number, number] => {
      context.clearRect(0, 0, 1, 1);
      context.fillStyle = '#000';
      context.fillStyle = color;
      context.fillRect(0, 0, 1, 1);
      const [r = 0, g = 0, b = 0, a = 0] = context.getImageData(0, 0, 1, 1).data;
      return [r, g, b, Math.round((a / 255) * 100) / 100];
    };
    const style = getComputedStyle(element);
    const shadows =
      style.boxShadow === 'none'
        ? []
        : style.boxShadow.split(/,(?![^(]*\))/).map((one) => {
            const lengths = [...one.matchAll(/(-?\d+(?:\.\d+)?)px/g)].map((match) =>
              Number(match[1]),
            );
            const color = one
              .replace(/-?\d+(?:\.\d+)?px/g, '')
              .replace('inset', '')
              .trim();
            return { color: rgba(color), lengths, inset: one.includes('inset') };
          });
    return { background: rgba(style.backgroundColor), shadows };
  });
}

/** 그 자리에서 읽은 토큰 색 */
async function token(locator: Locator, name: string): Promise<Rgba> {
  return locator.evaluate((element, variable) => {
    const probe = document.createElement('i');
    probe.style.color = `var(${variable})`;
    (element.parentElement ?? element).append(probe);
    const value = getComputedStyle(probe).color;
    probe.remove();
    const canvas = document.createElement('canvas');
    canvas.width = 1;
    canvas.height = 1;
    const context = canvas.getContext('2d');
    if (context === null) throw new Error('canvas');
    context.fillStyle = value;
    context.fillRect(0, 0, 1, 1);
    const [r = 0, g = 0, b = 0, a = 0] = context.getImageData(0, 0, 1, 1).data;
    return [r, g, b, Math.round((a / 255) * 100) / 100] as [number, number, number, number];
  }, name);
}

/** 아래 선(안쪽 그림자 0 -2px)의 색. 없으면 null */
function bottomLine(drawn: Look): Rgba | null {
  return (
    drawn.shadows.find(
      (shadow) =>
        shadow.inset &&
        shadow.lengths[0] === 0 &&
        shadow.lengths[1] === -2 &&
        (shadow.lengths[3] ?? 0) === 0,
    )?.color ?? null
  );
}

/** 네 변 2px 선(안쪽 그림자 퍼짐 2px)의 색. 없으면 null */
function ring(drawn: Look): Rgba | null {
  return (
    drawn.shadows.find(
      (shadow) =>
        shadow.inset &&
        shadow.lengths[0] === 0 &&
        shadow.lengths[1] === 0 &&
        shadow.lengths[3] === 2,
    )?.color ?? null
  );
}

const css = ([r, g, b]: Rgba) => `rgb(${String(r)}, ${String(g)}, ${String(b)})`;

function luminance([r, g, b]: Rgba): number {
  const channel = (value: number) => {
    const c = value / 255;
    return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
  };
  return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b);
}

for (const tokens of TOKEN_SETS) {
  test.describe(`입력란 모양 (${tokens} 토큰)`, () => {
    for (const theme of THEMES) {
      test(`${theme}: 평소 아래 2px, 마우스는 채움이 진해지고, 초점은 채움 그대로 네 변 2px`, async ({
        page,
      }) => {
        await open(page, tokens, theme);
        await installColorTools(page);
        await insertProbe(page);
        const field = page.getByRole('textbox', { name: '평소', exact: true });
        const fill = await token(
          field,
          theme === 'more' ? '--color-surface' : '--color-surface-raised',
        );

        await page.mouse.move(0, 0);
        const plain = await look(field);
        expect(plain.background).toEqual(fill);
        const line = bottomLine(plain);
        expect(line).toEqual(await token(field, '--color-line-strong'));
        expect(await lineContrast(field, css(line ?? [0, 0, 0, 1]))).toBeGreaterThanOrEqual(3);
        if (theme === 'more') {
          // 선명하게: 흰 바탕에 네 변 1px
          expect(plain.shadows.some((shadow) => shadow.inset && shadow.lengths[3] === 1)).toBe(
            true,
          );
        }

        // 마우스: 채움 한 단 진하게, 아래 선은 보조 글자 색
        await field.hover();
        const hovered = await look(field);
        expect(hovered.background).not.toEqual(plain.background);
        expect(bottomLine(hovered)).toEqual(await token(field, '--color-text-muted'));

        // 초점: 채움은 평소 그대로(마우스를 올려도), 네 변 2px 초점 색
        await field.focus();
        const focused = await look(field);
        expect(focused.background).toEqual(plain.background);
        const focusColor = ring(focused);
        expect(focusColor).toEqual(await token(field, '--color-focus-ring'));
        expect(bottomLine(focused)).toBeNull();
        expect(await lineContrast(field, css(focusColor ?? [0, 0, 0, 1]))).toBeGreaterThanOrEqual(
          3,
        );
        await page.mouse.move(0, 0);
        expect((await look(field)).background).toEqual(plain.background);

        // 여러 줄 입력란도 같다
        const area = page.getByRole('textbox', { name: '여러 줄' });
        await area.focus();
        expect(ring(await look(area))).toEqual(focusColor);
      });

      test(`${theme}: 오류는 위험 색 바탕(마우스·초점에도), 쓸 수 없으면 채움 없음`, async ({
        page,
      }) => {
        await open(page, tokens, theme);
        await installColorTools(page);
        await insertProbe(page);
        const invalid = page.getByRole('textbox', { name: '오류' });
        const dangerSurface = await token(invalid, '--color-danger-surface');
        const danger = await token(invalid, '--color-danger');

        await page.mouse.move(0, 0);
        const plain = await look(invalid);
        expect(plain.background).toEqual(dangerSurface);
        expect(bottomLine(plain)).toEqual(danger);
        expect(await lineContrast(invalid, css(danger))).toBeGreaterThanOrEqual(3);
        await invalid.hover();
        expect((await look(invalid)).background).toEqual(dangerSurface);
        await invalid.focus();
        const focused = await look(invalid);
        expect(focused.background).toEqual(dangerSurface);
        expect(ring(focused)).toEqual(danger);

        for (const disabled of [
          page.getByRole('textbox', { name: '쓸 수 없음' }),
          page.getByRole('combobox', { name: '쓸 수 없는 선택 칸' }),
        ]) {
          await disabled.hover();
          expect((await look(disabled)).background[3]).toBe(0);
        }
      });

      test(`${theme}: 회색 상자 안의 채움은 상자와 다르고 아래 선은 채움과 3:1 이상이다`, async ({
        page,
      }) => {
        await open(page, tokens, theme);
        await installColorTools(page);
        await insertProbe(page);
        const field = page.getByRole('textbox', { name: '회색 상자 안' });
        const box = await look(page.locator('[data-gray-box]'));

        await page.mouse.move(0, 0);
        const plain = await look(field);
        expect(plain.background[3]).toBe(1);
        expect(plain.background).not.toEqual(box.background);
        // 밝은 테마와 선명하게에서는 상자보다 밝다(어두운 테마에서는 바탕 쪽으로 섞여 상자보다 어둡다)
        if (theme !== 'dark') {
          expect(luminance(plain.background)).toBeGreaterThan(luminance(box.background));
        }
        const line = bottomLine(plain);
        expect(line).toEqual(await token(field, '--color-line-strong'));
        expect(await lineContrast(field, css(line ?? [0, 0, 0, 1]))).toBeGreaterThanOrEqual(3);

        await field.hover();
        const hovered = await look(field);
        expect(hovered.background).not.toEqual(plain.background);
        await field.focus();
        const focused = await look(field);
        expect(focused.background).toEqual(plain.background);
        expect(
          await lineContrast(field, css(ring(focused) ?? [0, 0, 0, 1])),
        ).toBeGreaterThanOrEqual(3);
      });

      test(`${theme}: 스핀 버튼 상자도 입력란과 같다(평소·마우스·초점·오류·쓸 수 없음)`, async ({
        page,
      }) => {
        await open(page, tokens, theme);
        await installColorTools(page);
        const section = pattern(page, 'spinbutton');
        const input = section.getByRole('spinbutton', { name: '참가 인원' });
        const box = section.locator('.kasl-spin').first();

        // 평소: 채움 + 아래 2px (선명하게는 흰 바탕 + 네 변 1px)
        await page.mouse.move(0, 0);
        const plain = await look(box);
        expect(plain.background).toEqual(
          await token(box, theme === 'more' ? '--color-surface' : '--color-surface-raised'),
        );
        const line = bottomLine(plain);
        expect(line).toEqual(await token(box, '--color-line-strong'));
        expect(await lineContrast(box, css(line ?? [0, 0, 0, 1]))).toBeGreaterThanOrEqual(3);
        if (theme === 'more') {
          expect(plain.shadows.some((shadow) => shadow.inset && shadow.lengths[3] === 1)).toBe(
            true,
          );
        }

        // 마우스: 채움 한 단 진하게, 아래 선 보조 글자 색
        await input.hover();
        const hovered = await look(box);
        expect(hovered.background).not.toEqual(plain.background);
        expect(bottomLine(hovered)).toEqual(await token(box, '--color-text-muted'));

        // 초점: 채움 그대로(마우스를 올려도), 상자 네 변 2px 초점 색
        await input.focus();
        const focused = await look(box);
        expect(ring(focused)).toEqual(await token(box, '--color-focus-ring'));
        expect(bottomLine(focused)).toBeNull();
        expect(focused.background).toEqual(plain.background);

        // 오류: 위험 색 바탕 + 아래 2px 위험 색, 초점이면 네 변 2px 위험 색
        const invalidInput = section.getByRole('spinbutton', { name: '어린이 수' });
        const invalidBox = section.locator('.kasl-spin').nth(1);
        const dangerSurface = await token(invalidBox, '--color-danger-surface');
        const danger = await token(invalidBox, '--color-danger');
        await page.mouse.move(0, 0);
        const invalid = await look(invalidBox);
        expect(invalid.background).toEqual(dangerSurface);
        expect(bottomLine(invalid)).toEqual(danger);
        await invalidInput.hover();
        expect((await look(invalidBox)).background).toEqual(dangerSurface);
        await invalidInput.focus();
        const invalidFocused = await look(invalidBox);
        expect(invalidFocused.background).toEqual(dangerSurface);
        expect(ring(invalidFocused)).toEqual(danger);

        // 쓸 수 없음: 채움 없이 아래 2px 장식 선, 마우스 반응 없음
        await input.evaluate((element) => {
          (element as HTMLInputElement).blur();
          (element as HTMLInputElement).disabled = true;
        });
        await box.hover();
        const disabled = await look(box);
        expect(disabled.background[3]).toBe(0);
        expect(bottomLine(disabled)).toEqual(await token(box, '--color-line'));
      });
    }

    test('Windows 대비 테마: 아래 테두리 2px, 초점이면 네 변 2px과 초점 선', async ({ page }) => {
      await page.emulateMedia({ forcedColors: 'active' });
      await openCatalogue(page, tokens);
      await insertProbe(page);
      const field = page.getByRole('textbox', { name: '평소', exact: true });
      const widths = () =>
        field.evaluate((element) => {
          const style = getComputedStyle(element);
          return [
            style.borderTopWidth,
            style.borderRightWidth,
            style.borderBottomWidth,
            style.borderLeftWidth,
            style.outlineStyle,
          ];
        });

      expect(await widths()).toEqual(['1px', '1px', '2px', '1px', expect.any(String)]);
      await field.focus();
      expect(await widths()).toEqual(['2px', '2px', '2px', '2px', 'solid']);
    });
  });
}

/** 스타일 가이드(관리자 화면)를 연다 */
async function openStyleGuide(page: Page, theme: Theme | 'forced'): Promise<void> {
  if (theme === 'more') await page.emulateMedia({ contrast: 'more' });
  if (theme === 'forced') await page.emulateMedia({ forcedColors: 'active' });
  await page.addInitScript(
    (choice) => {
      window.localStorage.setItem('kasl-admin-theme', choice);
    },
    theme === 'dark' ? 'dark' : 'light',
  );
  await page.goto('/');
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
}

/** 테두리 두께, 크기, 그리고 1px 테두리와 `oldPadding` 옆 여백으로 그린 복제본의 폭(`oldWidth`) */
async function buttonBox(locator: Locator, oldPadding: string) {
  return locator.evaluate((element, padding) => {
    const style = getComputedStyle(element);
    const box = element.getBoundingClientRect();
    const before = element.cloneNode(true) as HTMLElement;
    before.style.borderWidth = '1px';
    before.style.paddingInline = padding;
    element.after(before);
    const oldWidth = before.getBoundingClientRect().width;
    before.remove();
    return {
      border: style.borderTopWidth,
      width: box.width,
      height: box.height,
      oldWidth,
    };
  }, oldPadding);
}

test.describe('버튼 테두리 2px', () => {
  for (const theme of [...THEMES, 'forced'] as const) {
    test(`${theme}: 테두리 있는 버튼은 2px이고 크기는 1px 테두리 때와 같다`, async ({ page }) => {
      await openStyleGuide(page, theme);
      const buttons = page.locator('main');
      const cases = [
        { name: '저장', padding: '1rem', height: 40 },
        { name: '취소', padding: '1rem', height: 40 },
        { name: '쓸 수 없음', padding: '1rem', height: 40 },
        { name: '영구 삭제', padding: '1rem', height: 40 },
        { name: '작은 버튼', padding: '0.75rem', height: 32, border: '1px' },
      ];
      for (const { name, padding, height, border = '2px' } of cases) {
        const button = buttons.getByRole('button', { name, exact: true }).first();
        const box = await buttonBox(button, padding);
        expect(box.border, name).toBe(border);
        expect(box.height, name).toBeCloseTo(height, 1);
        expect(box.width, name).toBeCloseTo(box.oldWidth, 1);
      }

      // 버튼 모양의 링크도 같다
      const link = buttons.getByRole('link', { name: '공지 관리로 이동' });
      const linkBox = await buttonBox(link, '1rem');
      expect(linkBox.border).toBe('2px');
      expect(linkBox.width).toBeCloseTo(linkBox.oldWidth, 1);

      // 테두리 있는 작은 아이콘 버튼은 1px에 32×32px, 테두리 없는 아이콘 버튼은 1px 투명 테두리 그대로다
      const icon = await buttonBox(buttons.getByRole('button', { name: '순서 위로' }), '0');
      expect(icon.border).toBe('1px');
      expect([icon.width, icon.height]).toEqual([32, 32]);
      const quiet = await buttonBox(
        buttons.getByRole('button', { name: '공지 닫기' }).first(),
        '0',
      );
      expect(quiet.border).toBe('1px');
    });
  }
});
