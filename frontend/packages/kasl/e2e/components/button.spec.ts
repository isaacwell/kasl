import { expect, test } from '@playwright/test';
import { TOKEN_SETS, openCatalogue, pattern } from '../components-helpers.ts';
import {
  expectForcedStateMark,
  expectNoForcedStateMark,
  expectNormalFill,
} from '../forced-colors.ts';

/*
 * 기본 UI 버튼의 모양을 본다. 버튼은 기본 `<button>`이라 키보드는 브라우저가 처리한다.
 * 공통 검사(axe, 24×24px, 초점 표시, 1.4.10·1.4.12, Windows 대비 테마)는 `e2e/components.spec.ts`가 모든 부품에 한다.
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`버튼 (${tokens} 토큰)`, () => {
    test('Windows 대비 테마(forced-colors)에서 눌린 테두리 없는 아이콘 버튼은 채우지 않고 Highlight 테두리로 보인다', async ({
      page,
    }) => {
      await page.emulateMedia({ forcedColors: 'active' });
      await openCatalogue(page, tokens);
      // 버튼의 색 전환 도중의 값을 읽지 않는다
      await page.addStyleTag({ content: '* { transition: none !important; }' });
      const section = pattern(page, 'button');
      const lock = section.getByRole('button', { name: '편집 잠금' });
      await expect(lock).toHaveAttribute('aria-pressed', 'true');
      const size = async () => {
        const box = await lock.boundingBox();
        return { width: box?.width, height: box?.height };
      };
      const pressedSize = await size();

      // 아이콘이라 굵기 없이 테두리의 있고 없음이 표시다
      await expectForcedStateMark(lock);
      // 누르지 않은 테두리 없는 아이콘 버튼에는 그 테두리가 없다
      await expectNoForcedStateMark(section.getByRole('button', { name: '안내 닫기' }));
      await lock.click();
      await expect(lock).toHaveAttribute('aria-pressed', 'false');
      // 초점을 뺀다: Chromium은 대비 테마에서 초점을 받은 버튼의 테두리(1px)를 스스로 Highlight로 그린다(초점 표시이지 누름 표시가 아니다)
      await lock.blur();
      await page.mouse.move(0, 0);
      await expectNoForcedStateMark(lock);
      // 테두리가 생기고 없어져도 크기는 그대로다
      expect(await size()).toEqual(pressedSize);
      await lock.click();

      // 평소 모양(대표 색 채움)은 그대로다
      await page.emulateMedia({ forcedColors: 'none' });
      await expect(lock).toHaveAttribute('aria-pressed', 'true');
      await expectNormalFill(lock);
    });
  });
}
