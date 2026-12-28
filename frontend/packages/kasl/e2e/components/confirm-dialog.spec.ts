import { type Page, expect, test } from '@playwright/test';
import { expectNoViolations } from '../axe.ts';
import { TOKEN_SETS, openCatalogue, pattern } from '../components-helpers.ts';
import { TEXT_SPACING_CSS, clippedTextIn } from '../page-checks.ts';

/*
 * 공개 화면의 확인 대화상자(`@isaacwell/kasl/site-ui`의 `ConfirmDialog`)를 실제 브라우저 키 입력으로 본다
 * (APG Alert Dialog, https://www.w3.org/WAI/ARIA/apg/patterns/alertdialog/).
 * 버튼 차례와 속성의 세부는 Vitest(`test/dialog-button-order.test.tsx`)가 본다.
 */

const TITLE = '글을 삭제할까요?';
const FAILURE = '글을 삭제하지 못했습니다. 잠시 뒤에 다시 시도해 주세요.';
const dialogOf = (page: Page) => page.getByRole('alertdialog', { name: TITLE });

for (const tokens of TOKEN_SETS) {
  test.describe(`확인 대화상자 (${tokens} 토큰)`, () => {
    test('처음 초점은 [취소]라 Enter를 두 번 눌러도 실행되지 않고, Tab은 안에서 돌며, 닫으면 연 버튼으로 돌아간다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const opener = pattern(page, 'confirm-dialog').getByRole('button', { name: '내 글 삭제' });
      const dialog = dialogOf(page);
      const cancel = dialog.getByRole('button', { name: '취소' });
      const confirm = dialog.getByRole('button', { name: '삭제' });

      await opener.focus();
      await page.keyboard.press('Enter');
      await expect(cancel).toBeFocused();
      await expect(dialog).toHaveAccessibleDescription(
        '달린 댓글도 함께 지워지고 되돌릴 수 없습니다.',
      );
      await page.keyboard.press('Enter');
      await expect(dialog).toBeHidden();
      await expect(opener).toBeFocused();
      await expect(pattern(page, 'confirm-dialog').getByRole('status')).toHaveText('');

      await page.keyboard.press('Enter');
      await page.keyboard.press('Tab');
      await expect(confirm).toBeFocused();
      await page.keyboard.press('Tab');
      await expect(cancel).toBeFocused();
      await page.keyboard.press('Shift+Tab');
      await expect(confirm).toBeFocused();
      await page.keyboard.press('Escape');
      await expect(dialog).toBeHidden();
      await expect(opener).toBeFocused();
    });

    test('처리 중에는 닫히지 않고, 실패하면 열어 둔 채 이유를 보이며, 다시 눌러 끝내면 연 버튼으로 돌아간다', async ({
      page,
    }) => {
      await page.clock.install();
      await openCatalogue(page, tokens);
      const section = pattern(page, 'confirm-dialog');
      const opener = section.getByRole('button', { name: '내 글 삭제' });
      const dialog = dialogOf(page);
      const confirm = dialog.getByRole('button', { name: '삭제' });

      await opener.focus();
      await page.keyboard.press('Enter');
      await page.keyboard.press('Tab');
      await page.keyboard.press('Enter');
      await expect(confirm).toHaveAttribute('aria-disabled', 'true');
      await expect(confirm).toBeFocused();
      await page.keyboard.press('Escape');
      await expect(dialog).toBeVisible();

      await page.clock.runFor(1_000);
      await expect(dialog.getByRole('alert')).toHaveText(FAILURE);
      await expect(confirm).toBeFocused();
      await expect(confirm).not.toHaveAttribute('aria-disabled');

      await page.keyboard.press('Enter');
      await page.clock.runFor(1_000);
      await expect(dialog).toBeHidden();
      await expect(section.getByRole('status')).toHaveText('글을 삭제했습니다.');
      await expect(opener).toBeFocused();
    });

    for (const theme of ['light', 'dark'] as const) {
      test(`${theme} 테마: 실패를 보이는 상태에서 위반이 없다`, async ({ page }) => {
        await openCatalogue(page, tokens, theme);
        await pattern(page, 'confirm-dialog').getByRole('button', { name: '내 글 삭제' }).click();
        await dialogOf(page).getByRole('button', { name: '삭제' }).click();
        await expect(dialogOf(page).getByRole('alert')).toHaveText(FAILURE);
        await expectNoViolations(page);
      });
    }

    // 1280px 화면을 200%로 확대하면 640px, 400%면 320px 너비다
    for (const width of [320, 640]) {
      test(`${String(width)}px 너비에서 글자 간격을 늘려도 잘리지 않고 버튼이 화면 안에 있다`, async ({
        page,
      }) => {
        await page.setViewportSize({ width, height: width === 320 ? 480 : 360 });
        await openCatalogue(page, tokens);
        await page.addStyleTag({ content: TEXT_SPACING_CSS });
        await pattern(page, 'confirm-dialog').getByRole('button', { name: '내 글 삭제' }).click();
        const dialog = dialogOf(page);
        await dialog.getByRole('button', { name: '삭제' }).click();
        await expect(dialog.getByRole('alert')).toHaveText(FAILURE);

        expect(await clippedTextIn(page, '[role="alertdialog"]')).toEqual([]);
        expect(
          await dialog.evaluate((element) => element.scrollWidth - element.clientWidth),
        ).toBeLessThanOrEqual(0);
        const box = await dialog.boundingBox();
        expect(box?.x ?? -1).toBeGreaterThanOrEqual(0);
        expect((box?.x ?? 0) + (box?.width ?? width + 1)).toBeLessThanOrEqual(width);
        for (const name of ['취소', '삭제']) {
          const button = dialog.getByRole('button', { name });
          await button.focus();
          await expect(button).toBeInViewport({ ratio: 1 });
        }
      });
    }
  });
}
