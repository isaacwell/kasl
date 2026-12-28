import { expect, test } from '@playwright/test';
import { TOKEN_SETS, openCatalogue, pattern } from '../components-helpers.ts';
import {
  expectForcedStateMark,
  expectNoForcedStateMark,
  expectNormalFill,
} from '../forced-colors.ts';

/*
 * APG Toolbar의 키보드 표를 실제 브라우저 키 입력으로 본다 (https://www.w3.org/WAI/ARIA/apg/patterns/toolbar/).
 * 역할·속성의 세부와 상태 규칙은 Vitest(`test/components/toolbar.test.tsx`)가 본다.
 * 공통 검사(axe, 24×24px, 초점 표시, 1.4.10·1.4.12, Windows 대비 테마)는 `e2e/components.spec.ts`가 모든 부품에 한다.
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`도구 모음 (${tokens} 토큰)`, () => {
    test('Tab은 도구 모음에 한 번 멈추고, 화살표·Home·End로 옮기며, 다시 들어오면 머물던 항목으로 온다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'toolbar');
      const bold = section.getByRole('button', { name: '굵게' });
      const italic = section.getByRole('button', { name: '기울임' });
      const size = section.getByRole('button', { name: /글자 크기/ });

      // 구역 제목을 Tab의 출발점으로 삼는다(관리자 화면의 <main>은 tabindex=-1이라 제목을 누르면 Chromium은 <main>에 초점을 준다)
      await section.getByRole('heading', { level: 2 }).evaluate((heading) => {
        heading.setAttribute('tabindex', '-1');
        heading.focus();
      });
      await page.keyboard.press('Tab');
      await expect(bold).toBeFocused();
      await page.keyboard.press('ArrowRight');
      await expect(italic).toBeFocused();
      // 끝 항목(되돌리기)은 쓸 수 없어 건너뛴다
      await page.keyboard.press('End');
      await expect(size).toBeFocused();
      await page.keyboard.press('ArrowRight');
      await expect(bold).toBeFocused();
      await page.keyboard.press('ArrowLeft');
      await expect(size).toBeFocused();
      await page.keyboard.press('Home');
      await expect(bold).toBeFocused();
      await page.keyboard.press('ArrowRight');

      // 다음 Tab은 도구 모음을 떠나고, Shift+Tab으로 돌아오면 머물던 항목이다
      await page.keyboard.press('Tab');
      expect(
        await page.evaluate(() => document.activeElement?.closest('[role="toolbar"]') === null),
      ).toBe(true);
      await page.keyboard.press('Shift+Tab');
      await expect(italic).toBeFocused();
    });

    test('누름·고름은 테두리 색과 굵기로도 보인다', async ({ page }) => {
      await openCatalogue(page, tokens);
      // 버튼의 색 전환 도중의 값을 읽지 않는다
      await page.addStyleTag({ content: '* { transition: none !important; }' });
      const section = pattern(page, 'toolbar');
      const look = (name: string) =>
        section.getByRole('button', { name, exact: true }).evaluate((button) => {
          const style = getComputedStyle(button);
          return {
            weight: style.fontWeight,
            width: style.borderTopWidth,
            shadow: style.boxShadow,
            border: style.borderTopColor,
            text: style.color,
            background: style.backgroundColor,
          };
        });
      const pressed = await look('굵게');
      const plain = await look('기울임');

      // 테두리는 1px(편집기 도구 모음과 같다), 누름·고름은 안쪽 그림자 1px을 더해 2px로 보인다
      expect(pressed.width).toBe('1px');
      expect(plain.width).toBe('1px');
      expect(pressed.shadow).toMatch(/inset/);
      expect(plain.shadow).toBe('none');
      expect(Number(pressed.weight)).toBeGreaterThan(Number(plain.weight));
      // 눌린 테두리는 글자 색이다(평소 테두리와 다르다)
      expect(pressed.border).toBe(pressed.text);
      expect(plain.border).not.toBe(pressed.border);
    });

    test('Windows 대비 테마(forced-colors)에서 누름·고름은 채우지 않고 Highlight 테두리와 굵은 글자로 보인다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      // 버튼의 색 전환 도중의 값을 읽지 않는다
      await page.addStyleTag({ content: '* { transition: none !important; }' });
      const section = pattern(page, 'toolbar');
      const bold = section.getByRole('button', { name: '굵게', exact: true });
      const left = section.getByRole('radio', { name: '왼쪽' });
      await expect(bold).toHaveAttribute('aria-pressed', 'true');
      await expect(left).toHaveAttribute('aria-checked', 'true');
      const sizes = () =>
        Promise.all(
          [bold, left].map((one) =>
            one.evaluate((element) => {
              const box = element.getBoundingClientRect();
              return { width: box.width, height: box.height };
            }),
          ),
        );
      const normalSizes = await sizes();

      await page.emulateMedia({ forcedColors: 'active' });
      await expectForcedStateMark(bold, { weight: 700 });
      await expectForcedStateMark(left, { weight: 700 });
      // 누르지 않은 버튼과 고르지 않은 라디오에는 그 테두리가 없다
      await expectNoForcedStateMark(section.getByRole('button', { name: '기울임', exact: true }));
      await expectNoForcedStateMark(section.getByRole('radio', { name: '가운데' }));
      // 테두리가 두꺼워진 만큼 옆 여백을 줄여 크기는 평소와 같다
      expect(await sizes()).toEqual(normalSizes);

      // 평소 모양(선택 바탕 채움)은 그대로다
      await page.emulateMedia({ forcedColors: 'none' });
      await expectNormalFill(bold);
      await expectNormalFill(left);
    });

    test('토글 버튼은 Enter·Space로 누름 상태를 바꾼다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const italic = pattern(page, 'toolbar').getByRole('button', { name: '기울임' });

      await italic.focus();
      await page.keyboard.press('Enter');
      await expect(italic).toHaveAttribute('aria-pressed', 'true');
      await page.keyboard.press('Space');
      await expect(italic).toHaveAttribute('aria-pressed', 'false');
    });

    test('라디오 묶음: 좌·우 화살표는 도구 모음 이동, 위·아래 화살표는 묶음 안에서 옮기며 고른다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'toolbar');
      const left = section.getByRole('radio', { name: '왼쪽' });
      const center = section.getByRole('radio', { name: '가운데' });
      const right = section.getByRole('radio', { name: '오른쪽' });

      await left.focus();
      await page.keyboard.press('ArrowRight');
      await expect(center).toBeFocused();
      await expect(left).toHaveAttribute('aria-checked', 'true');
      await page.keyboard.press('ArrowDown');
      await expect(right).toBeFocused();
      await expect(right).toHaveAttribute('aria-checked', 'true');
      await page.keyboard.press('ArrowDown');
      await expect(left).toBeFocused();
      await expect(left).toHaveAttribute('aria-checked', 'true');
      await page.keyboard.press('ArrowRight');
      await page.keyboard.press('Space');
      await expect(center).toHaveAttribute('aria-checked', 'true');
    });

    test('메뉴 버튼: 아래 화살표로 열고, Esc로 닫으면 초점이 버튼으로 돌아온다. 고른 항목이 버튼에 보인다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'toolbar');
      const size = section.getByRole('button', { name: /글자 크기/ });

      await size.focus();
      await page.keyboard.press('ArrowDown');
      await expect(section.getByRole('menuitem', { name: '작게' })).toBeFocused();
      await page.keyboard.press('Escape');
      await expect(size).toBeFocused();
      await expect(section.getByRole('menu')).toHaveCount(0);

      await page.keyboard.press('Enter');
      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('Enter');
      await expect(size).toBeFocused();
      await expect(size).toHaveText('글자 크기: 크게');
    });

    test('구조: 이름이 있는 도구 모음 안에 토글 버튼, 라디오 묶음, 메뉴 버튼', async ({ page }) => {
      await openCatalogue(page, tokens);

      await expect(pattern(page, 'toolbar')).toMatchAriaSnapshot(`
        - heading "도구 모음" [level=2]
        - toolbar "글 모양":
          - button "굵게" [pressed]
          - button "기울임"
          - button "밑줄"
          - radiogroup "문단 정렬":
            - radio "왼쪽" [checked]
            - radio "가운데"
            - radio "오른쪽"
          - button /글자 크기/
          - button "되돌리기" [disabled]
      `);
    });
  });
}
