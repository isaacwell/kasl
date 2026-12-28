import { expect, test } from '@playwright/test';
import { TOKEN_SETS, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Checkbox (Mixed-State)의 키보드 표를 실제 브라우저 키 입력으로 본다
 * (https://www.w3.org/WAI/ARIA/apg/patterns/checkbox/examples/checkbox-mixed/). 기본 체크박스라 Space는 브라우저가 처리한다.
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`체크박스 묶음 (${tokens} 토큰)`, () => {
    test('Space로 부모를 누르면 일부 → 모두 → 없음 → 전에 고른 일부로 돈다', async ({ page }) => {
      await openCatalogue(page, tokens);
      // 묶음(group)을 거쳐 찾으면 Firefox에서 toHaveJSProperty 뒤에 페이지가 죽는다. 이름이 구역 안에서 하나뿐이라 바로 찾는다
      const group = pattern(page, 'checkbox-group');
      const all = group.getByRole('checkbox', { name: '모든 식사' });
      const lunch = group.getByRole('checkbox', { name: '점심' });
      const snack = group.getByRole('checkbox', { name: '간식' });

      await expect(all).toHaveJSProperty('indeterminate', true);
      await all.focus();
      await page.keyboard.press('Space');
      await expect(all).toBeChecked();
      await expect(snack).toBeChecked();
      await page.keyboard.press('Space');
      await expect(all).not.toBeChecked();
      await expect(lunch).not.toBeChecked();
      await page.keyboard.press('Space');
      await expect(all).toHaveJSProperty('indeterminate', true);
      await expect(lunch).toBeChecked();
      await expect(snack).not.toBeChecked();
      await expect(all).toBeFocused();
    });

    test('Tab은 부모와 자식을 차례로 지나고, 자식의 Space는 그 체크박스만 바꾸며 부모의 상태가 따라간다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      // 위 테스트와 같은 이유로 묶음을 거치지 않고 찾는다
      const group = pattern(page, 'checkbox-group');
      const all = group.getByRole('checkbox', { name: '모든 식사' });

      await all.focus();
      await page.keyboard.press('Tab');
      await expect(group.getByRole('checkbox', { name: '점심' })).toBeFocused();
      await page.keyboard.press('Tab');
      await page.keyboard.press('Space');
      await page.keyboard.press('Tab');
      await page.keyboard.press('Space');
      await expect(all).toBeChecked();
      await expect(all).toHaveJSProperty('indeterminate', false);
    });

    test('구조: 묶음 이름, 부모가 일부 선택(mixed)으로 읽힌다', async ({ page }) => {
      await openCatalogue(page, tokens);

      await expect(pattern(page, 'checkbox-group')).toMatchAriaSnapshot(`
        - heading "체크박스 묶음" [level=2]
        - group "식사 신청":
          - checkbox "모든 식사" [checked=mixed]
          - text: 모든 식사
          - list:
            - listitem:
              - checkbox "점심" [checked]
              - text: 점심
            - listitem:
              - checkbox "간식"
              - text: 간식
            - listitem:
              - checkbox "저녁"
              - text: 저녁
          - paragraph: 필요한 식사만 고르세요.
        - group /받을 소식/:
          - text: /받을 소식/
          - checkbox "모든 소식"
          - text: 모든 소식
          - list:
            - listitem:
              - checkbox "이메일"
              - text: 이메일
            - listitem:
              - checkbox "문자"
              - text: 문자
            - listitem:
              - checkbox "우편 (준비 중)" [disabled]
              - text: 우편 (준비 중)
          - paragraph: 받을 소식을 하나 이상 고르세요.
      `);
    });
  });
}
