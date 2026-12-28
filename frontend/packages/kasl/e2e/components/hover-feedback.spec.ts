import { type Locator, type Page, expect, test } from '@playwright/test';
import { type ColorTools, installColorTools } from '../color-tools.ts';
import { TOKEN_SETS, type TokenSet, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * 마우스 반응을 실제 브라우저에서 그려진 색으로 본다.
 * ① 체크박스·라디오·스위치: 상자 위나 레이블 글자 위에 마우스를 올리면 둘레에 3px 옅은 판(반투명 그림자)이 보인다.
 *    고른 상태든 아니든 같고, 쓸 수 없으면 없다. 초점 선과 겹쳐도 초점 선이 남는다. Windows 대비 테마는 2px 점선 outline.
 * ② 눌린 토글 버튼: 마우스를 올리면 고른 바탕이 한 단 진해진다(반투명 겹침).
 * ③ 바탕이 투명한 부품(아코디언 머리, 탭): 회색 상자(surface-raised) 위에서도 마우스 바탕이 상자와 다르다.
 */

type Theme = 'light' | 'dark' | 'more' | 'forced';
const THEMES: readonly Theme[] = ['light', 'dark', 'more', 'forced'];

async function open(page: Page, tokens: TokenSet, theme: Theme): Promise<void> {
  if (theme === 'more') await page.emulateMedia({ contrast: 'more' });
  if (theme === 'forced') await page.emulateMedia({ forcedColors: 'active' });
  await openCatalogue(page, tokens, theme === 'dark' ? 'dark' : 'light');
  await installColorTools(page);
}

interface Ring {
  boxShadow: string;
  outlineStyle: string;
  outlineWidth: string;
  /** 그림자 색을 뒤 바탕에 겹쳐 그린 색과 그 바탕의 대비 (그림자가 없으면 1) */
  contrast: number;
}

/** 체크박스·스위치 둘레의 그려진 판 */
async function ringOf(locator: Locator): Promise<Ring> {
  return locator.evaluate((element) => {
    const style = getComputedStyle(element);
    const match = /^(.*) 0px 0px 0px 3px$/.exec(style.boxShadow);
    const tools = (window as unknown as { kaslColorTools: ColorTools }).kaslColorTools;
    return {
      boxShadow: style.boxShadow,
      outlineStyle: style.outlineStyle,
      outlineWidth: style.outlineWidth,
      contrast: match?.[1] === undefined ? 1 : tools.layeredContrast(match[1], element),
    };
  });
}

/** 마우스 판이 보인다: 테마에서는 둘레 3px 반투명 판이 뒤 바탕과 다르고, Windows 대비 테마에서는 2px 점선 */
async function expectRing(locator: Locator, theme: Theme, label: string): Promise<void> {
  const ring = await ringOf(locator);
  if (theme === 'forced') {
    expect(ring.outlineStyle, `${label}: 점선`).toBe('dotted');
    expect(ring.outlineWidth, label).toBe('2px');
    return;
  }
  expect(ring.boxShadow, `${label}: 둘레 3px 판`).toMatch(/ 0px 0px 0px 3px$/);
  expect(ring.contrast, `${label}: 바탕과 다른 판`).toBeGreaterThan(1.1);
}

async function expectNoRing(locator: Locator, label: string): Promise<void> {
  const ring = await ringOf(locator);
  expect(ring.boxShadow, label).toBe('none');
  expect(ring.outlineStyle, label).toBe('none');
}

/** 반투명 겹침 바탕. `container`는 대비를 비교할 바탕 */
async function overlayOf(
  item: Locator,
  container: Locator,
): Promise<{ layered: boolean; againstContainer: number; text: number }> {
  const handle = await container.elementHandle();
  return item.evaluate(
    (element, box) =>
      (window as unknown as { kaslColorTools: ColorTools }).kaslColorTools.overlay(element, box),
    handle,
  );
}

/** 마우스를 화면 구석으로 치운다 */
async function moveAway(page: Page): Promise<void> {
  await page.mouse.move(0, 0);
}

for (const tokens of TOKEN_SETS) {
  test.describe(`마우스 반응 (${tokens} 토큰)`, () => {
    for (const theme of THEMES) {
      test(`${theme}: 체크박스는 상자나 레이블 위에 마우스를 올리면 둘레에 판이 보이고, 쓸 수 없으면 없다`, async ({
        page,
      }) => {
        await open(page, tokens, theme);
        const section = pattern(page, 'checkbox-group');
        const snack = section.getByRole('checkbox', { name: '간식' });
        const lunch = section.getByRole('checkbox', { name: '점심' });
        const post = section.getByRole('checkbox', { name: '우편 (준비 중)' });
        await expect(lunch).toBeChecked();
        await expect(snack).not.toBeChecked();

        await expectNoRing(snack, '마우스 전');
        await snack.hover();
        await expectRing(snack, theme, '고르지 않은 상자 위');
        await moveAway(page);
        await expectNoRing(snack, '마우스를 치운 뒤');

        await section.locator('label', { hasText: '간식' }).hover();
        await expectRing(snack, theme, '레이블 글자 위');

        await lunch.hover();
        await expectRing(lunch, theme, '고른 상자 위');

        await post.hover({ force: true });
        await expectNoRing(post, '쓸 수 없는 상자');
        await section.locator('label', { hasText: '우편' }).hover();
        await expectNoRing(post, '쓸 수 없는 상자의 레이블');
      });

      test(`${theme}: 체크박스의 초점 선은 마우스 판과 겹쳐도 남는다`, async ({ page }) => {
        await open(page, tokens, theme);
        const section = pattern(page, 'checkbox-group');
        const snack = section.getByRole('checkbox', { name: '간식' });
        await section.getByRole('checkbox', { name: '점심' }).focus();
        await page.keyboard.press('Tab');
        await expect(snack).toBeFocused();
        await snack.hover();

        const ring = await ringOf(snack);
        expect(ring.outlineStyle, '초점 선').toBe('solid');
        expect(Number.parseFloat(ring.outlineWidth)).toBeGreaterThanOrEqual(2);
        if (theme !== 'forced') expect(ring.boxShadow).toMatch(/ 0px 0px 0px 3px$/);
      });

      if (theme !== 'forced') {
        test(`${theme}: 눌린 토글 버튼은 마우스를 올리면 고른 바탕이 한 단 진해진다`, async ({
          page,
        }) => {
          await open(page, tokens, theme);
          const captions = pattern(page, 'toggle-button').getByRole('button', { name: '자막' });
          await expect(captions).toHaveAttribute('aria-pressed', 'true');

          expect((await overlayOf(captions, captions)).layered, '마우스 전').toBe(false);
          await captions.hover();
          const drawn = await overlayOf(captions, captions);
          expect(drawn.layered, '겹침 바탕').toBe(true);
          expect(drawn.againstContainer, '고른 항목의 바탕보다 진해야 합니다').toBeGreaterThan(
            1.05,
          );
          expect(drawn.text, '글자와 바탕의 대비').toBeGreaterThanOrEqual(4.5);
        });

        test(`${theme}: 회색 상자 위의 아코디언 머리·탭도 마우스 바탕이 상자와 다르다`, async ({
          page,
        }) => {
          await open(page, tokens, theme);
          const accordion = pattern(page, 'accordion');
          const tabs = pattern(page, 'tabs');
          for (const box of [accordion, tabs]) {
            await box.evaluate((element) => {
              (element as HTMLElement).style.backgroundColor = 'var(--color-surface-raised)';
            });
          }
          const header = accordion.getByRole('button', { name: '회비는 얼마인가요?' });
          const tab = tabs.getByRole('tab', { name: '일정' });

          for (const [target, box, label] of [
            [header, accordion, '아코디언 머리'],
            [tab, tabs, '탭'],
          ] as const) {
            expect((await overlayOf(target, box)).layered, `${label}: 마우스 전`).toBe(false);
            await target.hover();
            const drawn = await overlayOf(target, box);
            expect(drawn.layered, `${label}: 겹침 바탕`).toBe(true);
            expect(drawn.againstContainer, `${label}: 상자와 다른 바탕`).toBeGreaterThan(1.05);
            expect(drawn.text, `${label}: 글자와 바탕의 대비`).toBeGreaterThanOrEqual(4.5);
          }
        });
      }
    }
  });
}

test.describe('스위치의 마우스 반응', () => {
  for (const theme of THEMES) {
    test(`${theme}: 스위치는 막대나 레이블 위에 마우스를 올리면 둘레에 판이 보인다`, async ({
      page,
    }) => {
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
      await installColorTools(page);
      const toggle = page.getByRole('switch', { name: '작성 중인 글 자동 저장' });

      await expectNoRing(toggle, '마우스 전');
      await toggle.hover();
      await expectRing(toggle, theme, '막대 위');
      await moveAway(page);
      await page.locator('label', { hasText: '작성 중인 글 자동 저장' }).hover();
      await expectRing(toggle, theme, '레이블 글자 위');
    });
  }
});
