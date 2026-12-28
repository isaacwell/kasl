import { type Locator, expect, test } from '@playwright/test';
import { expectNoViolations } from '../axe.ts';
import { TOKEN_SETS, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * 칸의 보조 도움말((?))과 [관련 법령]: 펼친 내용은 누른 버튼 바로 아래에 보인다.
 * 견본(`styleguide/components/FieldHelpDemo.tsx`)은 (?)를 받는 폼 칸의 종류마다 하나씩이다. 문서 순서와 칸의 설명은
 * Vitest(`test/more-help-place.test.tsx`)가 본다.
 */

/** 버튼의 아래와 펼친 내용의 위 사이에 허락하는 틈(px): 글 한 줄보다 작다. 이보다 멀면 사이에 다른 것이 끼었다는 뜻이다 */
const GAP = 24;

const panelOf = async (button: Locator) =>
  button.page().locator(`[id="${(await button.getAttribute('aria-controls')) ?? ''}"]`);

async function boxOf(target: Locator) {
  const box = await target.boundingBox();
  expect(box).not.toBeNull();
  return { top: box!.y, bottom: box!.y + box!.height, left: box!.x, right: box!.x + box!.width };
}

/** 펼친 내용이 버튼 바로 아래에 보이는지 */
async function expectRightBelow(button: Locator) {
  const panel = await panelOf(button);
  await expect(panel).toBeVisible();
  // 좁으면 버튼과 나란한 글이 버튼보다 아래까지 간다: 도움말 문단은 (?) 뒤의 [관련 법령]이 다음 줄로 넘어가고, 체크박스는 이름이 두 줄이
  // 되어도 (?)가 첫 줄에 있다. 이때는 문단이나 체크박스 줄의 끝에서 잰다
  const line = button.locator('xpath=(ancestor::p | ancestor::div[input[@type="checkbox"]])[1]');
  const from = await boxOf((await line.count()) === 0 ? button : line);
  const to = await boxOf(panel);
  expect(to.top).toBeGreaterThanOrEqual(from.bottom);
  expect(to.top - from.bottom).toBeLessThan(GAP);
}

for (const tokens of TOKEN_SETS) {
  test.describe(`칸의 도움말 (${tokens} 토큰)`, () => {
    for (const width of [1280, 320]) {
      test(`${String(width)}px: 칸의 종류마다 (?)의 글이 버튼 바로 아래에 보이고, 모두 펼쳐도 위반과 가로 스크롤이 없다`, async ({
        page,
      }) => {
        await page.setViewportSize({ width, height: 900 });
        await openCatalogue(page, tokens);
        const buttons = pattern(page, 'field-help').locator(
          '[data-kasl-field-help-demo] [data-kasl-more-help]',
        );
        await expect(buttons).toHaveCount(10);
        for (const button of await buttons.all()) {
          await button.click();
          await expect(button).toHaveAttribute('aria-expanded', 'true');
          await expect(button).toBeFocused();
          await expectRightBelow(button);
        }
        const overflow = await page.evaluate(
          () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
        );
        expect(overflow).toBe(0);
        await expectNoViolations(page);
      });
    }

    test('라디오 묶음: (?)와 [관련 법령]을 함께 펼치면 저마다 자기 버튼 아래이고, 선택지가 그 사이에 있다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const group = pattern(page, 'field-help').getByRole('radiogroup', {
        name: /^신청서 보관 기간/,
      });
      const more = group.getByRole('button', { name: '신청서 보관 기간 도움말' });
      const basis = group.getByRole('button', { name: '신청서 보관 기간의 관련 법령' });
      await more.click();
      await basis.click();

      await expectRightBelow(more);
      await expectRightBelow(basis);
      const help = await boxOf(await panelOf(more));
      const law = await boxOf(await panelOf(basis));
      for (const radio of await group.getByRole('radio').all()) {
        const option = await boxOf(radio);
        expect(option.top).toBeGreaterThanOrEqual(help.bottom);
        expect(option.bottom).toBeLessThanOrEqual(law.top);
      }
      await expectNoViolations(page);
    });

    test('키보드: (?)를 펼치고 Tab을 누르면 펼친 글을 지나 그 칸으로 간다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'field-help');
      await section.getByRole('button', { name: '행사 메모 도움말' }).focus();
      await page.keyboard.press('Enter');
      await expectRightBelow(section.getByRole('button', { name: '행사 메모 도움말' }));
      await page.keyboard.press('Tab');
      await expect(section.getByRole('textbox', { name: '행사 메모' })).toBeFocused();
    });
  });
}
