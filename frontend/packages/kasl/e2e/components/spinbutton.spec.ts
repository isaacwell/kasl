import { expect, test } from '@playwright/test';
import { TOKEN_SETS, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Spinbutton의 키보드 표를 실제 브라우저 키 입력으로 본다 (https://www.w3.org/WAI/ARIA/apg/patterns/spinbutton/).
 * 역할·속성의 세부와 상태 규칙은 Vitest(`test/components/spinbutton.test.tsx`)가 본다.
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`스핀 버튼 (${tokens} 토큰)`, () => {
    test('위·아래 화살표, PageUp·PageDown, Home·End로 값을 바꾸고 초점은 칸에 남는다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const guests = pattern(page, 'spinbutton').getByRole('spinbutton', { name: '참가 인원' });

      await guests.focus();
      await page.keyboard.press('ArrowUp');
      await expect(guests).toHaveAttribute('aria-valuenow', '3');
      await expect(guests).toHaveAttribute('aria-valuetext', '3명');
      await expect(guests).toHaveValue('3');
      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('ArrowDown');
      await expect(guests).toHaveAttribute('aria-valuenow', '1');
      await page.keyboard.press('PageUp');
      await expect(guests).toHaveAttribute('aria-valuenow', '10');
      await page.keyboard.press('Home');
      await expect(guests).toHaveAttribute('aria-valuenow', '1');
      await page.keyboard.press('End');
      await expect(guests).toHaveAttribute('aria-valuenow', '10');
      await expect(guests).toBeFocused();
    });

    test('숫자를 쳐서 Enter로 정하고, 범위 밖의 값은 끝값으로 맞춘다. Tab은 버튼을 건너뛰고 다음 칸으로 간다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'spinbutton');
      const guests = section.getByRole('spinbutton', { name: '참가 인원' });

      await guests.fill('7');
      await page.keyboard.press('Enter');
      await expect(guests).toHaveAttribute('aria-valuenow', '7');
      await guests.fill('30');
      await page.keyboard.press('Tab');
      await expect(guests).toHaveAttribute('aria-valuenow', '10');
      await expect(section.getByRole('spinbutton', { name: /어린이 수/ })).toBeFocused();
    });

    test('늘리기·줄이기 버튼을 누르면 값이 바뀌고 초점은 칸에 그대로 있다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'spinbutton');
      const guests = section.getByRole('spinbutton', { name: '참가 인원' });

      await guests.focus();
      await section.getByRole('button', { name: '참가 인원 늘리기' }).click();
      await expect(guests).toHaveAttribute('aria-valuenow', '3');
      await expect(guests).toBeFocused();
      await section.getByRole('button', { name: '참가 인원 줄이기' }).click();
      await expect(guests).toHaveAttribute('aria-valuenow', '2');
    });

    test('구조: 레이블, 값, 도움말', async ({ page }) => {
      await openCatalogue(page, tokens);

      await expect(pattern(page, 'spinbutton')).toMatchAriaSnapshot(`
        - heading "스핀 버튼" [level=2]
        - text: 참가 인원
        - button "참가 인원 줄이기"
        - spinbutton "참가 인원": "2"
        - button "참가 인원 늘리기"
        - paragraph: 1명부터 10명까지 신청할 수 있습니다.
        - text: /어린이 수/
        - button "어린이 수 줄이기" [disabled]
        - spinbutton /어린이 수/: "0"
        - button "어린이 수 늘리기"
        - paragraph: 어린이 수를 0부터 5 사이로 입력하세요.
      `);
    });
  });
}
