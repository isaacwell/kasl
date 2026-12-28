import { type Page, expect, test } from '@playwright/test';
import { openCatalogue, pattern } from '../components-helpers.ts';

/*
 * 수 입력란(NumberField)을 실제 키 입력으로 본다: 쉼표, 커서, 지우기, 실행 취소, 붙여넣기.
 * 견본은 `styleguide/components/NumberFieldDemo.tsx`. 규칙의 세부는 Vitest(`test/ui-number-field.test.tsx`)가 본다.
 */

const people = (page: Page) =>
  pattern(page, 'number-field').getByRole('textbox', { name: '참석한 사람 수' });
const saved = (page: Page) => pattern(page, 'number-field').getByTestId('number-value');
const caret = (page: Page) =>
  people(page).evaluate((input: HTMLInputElement) => input.selectionStart);
const setCaret = (page: Page, start: number, end = start) =>
  people(page).evaluate(
    (input: HTMLInputElement, [from, to]) => {
      input.setSelectionRange(from!, to!);
    },
    [start, end],
  );

test.describe('수 입력란', () => {
  test.beforeEach(async ({ page }) => {
    await openCatalogue(page, 'admin');
    await people(page).focus();
  });

  test('치는 동안 쉼표가 붙고, 가운데에 넣어도 커서가 튀지 않는다. 값에는 쉼표가 없다', async ({
    page,
  }) => {
    await page.keyboard.type('1234567');
    await expect(people(page)).toHaveValue('1,234,567');
    await expect(saved(page)).toHaveText('1234567');

    await setCaret(page, 2);
    await page.keyboard.type('99');
    await expect(people(page)).toHaveValue('199,234,567');
    expect(await caret(page)).toBe(3);
  });

  test('쉼표 옆에서 Backspace와 Delete는 쉼표가 아니라 옆의 숫자를 지운다', async ({ page }) => {
    await page.keyboard.type('1234567');
    await setCaret(page, 6);
    await page.keyboard.press('Backspace');
    await expect(people(page)).toHaveValue('123,567');
    expect(await caret(page)).toBe(3);

    await page.keyboard.press('Delete');
    await expect(people(page)).toHaveValue('12,367');
    expect(await caret(page)).toBe(4);
  });

  test('문자는 들어가지 않고, 고른 글 위에 쳐도 지워지지 않으며, 이유를 보인다', async ({
    page,
  }) => {
    await page.keyboard.type('1200');
    await setCaret(page, 0, 5);
    await page.keyboard.type('a');
    await expect(people(page)).toHaveValue('1,200');
    await expect(people(page)).toHaveAccessibleDescription(/숫자만 입력할 수 있습니다/);

    await page.keyboard.type('5');
    await expect(people(page)).toHaveValue('5');
    await expect(people(page)).not.toHaveAccessibleDescription(/숫자만 입력할 수 있습니다/);
  });

  test('정수 칸에 소수점이나 빼기 기호를 치면 다른 수가 되지 않고 오류로 보이며, 지우면 거둔다', async ({
    page,
  }) => {
    await page.keyboard.type('1.5');
    await expect(people(page)).toHaveValue('1.5');
    await expect(people(page)).toHaveAttribute('aria-invalid', 'true');
    await expect(people(page)).toHaveAccessibleDescription(
      /소수점\(\.\)이나 빼기 기호\(-\)가 없는/,
    );
    await page.keyboard.press('Backspace');
    await page.keyboard.press('Backspace');
    await expect(people(page)).toHaveValue('1');
    await expect(people(page)).not.toHaveAttribute('aria-invalid', 'true');

    await setCaret(page, 0);
    await page.keyboard.type('-');
    await expect(people(page)).toHaveValue('-1');
    await expect(people(page)).toHaveAttribute('aria-invalid', 'true');
    await expect(saved(page)).toHaveText('-1');
  });

  test('실행 취소와 다시 실행: 이어 친 숫자는 한 번에, 지운 것은 따로 되돌린다', async ({
    page,
  }) => {
    await page.keyboard.type('12345');
    await page.keyboard.press('Backspace');
    await expect(people(page)).toHaveValue('1,234');
    await page.keyboard.press('ControlOrMeta+z');
    await expect(people(page)).toHaveValue('12,345');
    await expect(saved(page)).toHaveText('12345');
    await page.keyboard.press('ControlOrMeta+z');
    await expect(people(page)).toHaveValue('');
    await page.keyboard.press('ControlOrMeta+Shift+z');
    await expect(people(page)).toHaveValue('12,345');
  });

  test('붙여 넣은 글은 숫자만 남는다', async ({ page }) => {
    const other = pattern(page, 'character-count').getByRole('textbox', { name: '메모' });
    await other.fill('총 1,000명');
    await other.press('ControlOrMeta+a');
    await other.press('ControlOrMeta+c');
    await people(page).focus();
    await page.keyboard.press('ControlOrMeta+v');
    await expect(people(page)).toHaveValue('1,000');
    await expect(saved(page)).toHaveText('1000');
  });

  test('좁은 화면에서 글자를 두 배로 키워도 단위가 칸 옆 같은 줄에 있다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await page.addStyleTag({ content: 'html { font-size: 200% !important; }' });
    const unit = pattern(page, 'number-field').getByText('명', { exact: true });
    const [input, label] = await Promise.all([people(page).boundingBox(), unit.boundingBox()]);
    if (input === null || label === null) throw new Error('보이지 않는 요소');
    expect(label.x).toBeGreaterThanOrEqual(input.x + input.width);
    expect(label.x + label.width).toBeLessThanOrEqual(320);
    expect(label.y).toBeLessThan(input.y + input.height);
  });
});
