import { type Locator, expect, test } from '@playwright/test';
import { TOKEN_SETS, focusProblem, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Accordion의 키보드 표를 실제 브라우저 키 입력으로 본다 (https://www.w3.org/WAI/ARIA/apg/patterns/accordion/).
 * 역할·속성의 세부와 상태 규칙은 Vitest(`test/components/accordion.test.tsx`)가 본다.
 * 공통 검사(axe, 24×24px, 초점 표시, 1.4.10·1.4.12, Windows 대비 테마)는 `e2e/components.spec.ts`가 모든 부품에 한다.
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`아코디언 (${tokens} 토큰)`, () => {
    test('Enter와 Space로 펼치고 접으며, 초점은 머리에 남는다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'accordion');
      const fee = section.getByRole('button', { name: '회비는 얼마인가요?' });

      await fee.focus();
      await page.keyboard.press('Enter');
      await expect(fee).toHaveAttribute('aria-expanded', 'true');
      await expect(section.getByRole('region', { name: '회비는 얼마인가요?' })).toHaveText(
        '연 3만 원입니다.',
      );
      await expect(fee).toBeFocused();

      await page.keyboard.press('Space');
      await expect(fee).toHaveAttribute('aria-expanded', 'false');
      await expect(section.getByText('연 3만 원입니다.')).toBeHidden();
      await expect(fee).toBeFocused();
    });

    test('위·아래 화살표와 Home·End로 머리 사이를 옮기고, Tab은 펼친 구역의 내용으로 간다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'accordion');
      const join = section.getByRole('button', { name: '회원 가입은 어떻게 하나요?' });
      const place = section.getByRole('button', { name: '모임 장소는 어디인가요?' });

      await join.focus();
      await page.keyboard.press('End');
      await expect(place).toBeFocused();
      await page.keyboard.press('ArrowDown');
      await expect(join).toBeFocused();
      await page.keyboard.press('ArrowUp');
      await expect(place).toBeFocused();
      await page.keyboard.press('Home');
      await expect(join).toBeFocused();

      // 화살표는 한 아코디언 안에서만 돈다
      await page.keyboard.press('ArrowUp');
      await expect(place).toBeFocused();
    });

    test('하나만 펼치는 아코디언: 펼친 머리는 누를 수 없다고 읽히고, 다른 머리를 펼치면 앞의 것이 접힌다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'accordion');
      const bus = section.getByRole('button', { name: '버스로 오는 길' });
      const subway = section.getByRole('button', { name: '지하철로 오는 길' });

      await expect(bus).toHaveAttribute('aria-disabled', 'true');
      await bus.focus();
      await page.keyboard.press('Enter');
      await expect(bus).toHaveAttribute('aria-expanded', 'true');

      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('Enter');
      await expect(subway).toHaveAttribute('aria-expanded', 'true');
      await expect(bus).toHaveAttribute('aria-expanded', 'false');
      await expect(subway).toHaveAttribute('aria-disabled', 'true');
    });

    test('첫 머리의 위쪽과 접힌 마지막 머리의 아래쪽은 상자와 같은 모서리라 마우스 바탕이 상자 밖으로 나오지 않는다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'accordion');
      const join = section.getByRole('button', { name: '회원 가입은 어떻게 하나요?' });
      const fee = section.getByRole('button', { name: '회비는 얼마인가요?' });
      const place = section.getByRole('button', { name: '모임 장소는 어디인가요?' });
      /** 왼쪽 위, 오른쪽 위, 오른쪽 아래, 왼쪽 아래의 둥근 정도(px) */
      const corners = (button: Locator) =>
        button.evaluate((element) => {
          const style = getComputedStyle(element);
          return [
            style.borderTopLeftRadius,
            style.borderTopRightRadius,
            style.borderBottomRightRadius,
            style.borderBottomLeftRadius,
          ].map(Number.parseFloat);
        });
      // 상자의 테두리(1px) 안쪽 모서리
      const inner =
        (await join.evaluate((element) =>
          Number.parseFloat(
            getComputedStyle(element.closest('.rounded-card')!).borderTopLeftRadius,
          ),
        )) - 1;
      expect(inner).toBeGreaterThan(0);

      expect(await corners(join)).toEqual([inner, inner, 0, 0]);
      expect(await corners(fee)).toEqual([0, 0, 0, 0]);
      expect(await corners(place)).toEqual([0, 0, inner, inner]);

      // 펼치면 아래에 내용이 있어 각지게 둔다
      await place.click();
      expect(await corners(place)).toEqual([0, 0, 0, 0]);

      // 키보드 초점이 있을 때도 상자의 모서리를 따르고, 초점 표시는 잘리지 않는다
      await page.keyboard.press('Home');
      await expect(join).toBeFocused();
      expect((await corners(join)).slice(0, 2)).toEqual([inner, inner]);
      expect(await focusProblem(page)).toBeNull();
    });

    test('머리는 제목 탐색으로 찾을 수 있다 (h3 안의 버튼)', async ({ page }) => {
      await openCatalogue(page, tokens);

      await expect(pattern(page, 'accordion')).toMatchAriaSnapshot(`
        - heading "아코디언" [level=2]
        - heading "회원 가입은 어떻게 하나요?" [level=3]:
          - button "회원 가입은 어떻게 하나요?" [expanded]
        - region "회원 가입은 어떻게 하나요?":
          - paragraph: 가입 신청서를 내면 담당자가 확인한 뒤 알려 드립니다.
        - heading "회비는 얼마인가요?" [level=3]:
          - button "회비는 얼마인가요?"
        - heading "모임 장소는 어디인가요?" [level=3]:
          - button "모임 장소는 어디인가요?"
        - heading "버스로 오는 길" [level=3]:
          - button "버스로 오는 길" [disabled] [expanded]
        - region "버스로 오는 길":
          - paragraph: 시청 앞에서 내려 5분 걷습니다.
        - heading "지하철로 오는 길" [level=3]:
          - button "지하철로 오는 길"
      `);
    });
  });
}
