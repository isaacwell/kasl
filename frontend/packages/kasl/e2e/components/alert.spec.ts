import { expect, test } from '@playwright/test';
import { TOKEN_SETS, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Alert (https://www.w3.org/WAI/ARIA/apg/patterns/alert/): 나타난 알림이 초점을 옮기지 않고 화면의 알림 영역 하나로
 * 읽히는지를 실제 브라우저로 본다. Alert가 언제 무엇을 보내는지는 `test/components/alert.test.tsx`.
 */

const LIVE = '[data-kasl-live]';

for (const tokens of TOKEN_SETS) {
  test.describe(`알림 (${tokens} 토큰)`, () => {
    test('누르면 알림이 나타나 알림 영역으로 읽히고, 초점은 누른 버튼에 남는다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'alert');
      const send = section.getByRole('button', { name: '신청 보내기' });

      await send.focus();
      await page.keyboard.press('Enter');
      await expect(
        section.getByText('신청을 받았습니다. 접수 번호는 2026-0042입니다.'),
      ).toBeVisible();
      await expect(page.locator(`${LIVE} [role="status"]`)).toHaveText(
        '완료: 신청을 받았습니다. 접수 번호는 2026-0042입니다.',
      );
      await expect(send).toBeFocused();
      // 알림 상자에는 role="alert"·aria-live가 없다 (알림 영역 하나로 모은다)
      await expect(section.locator('[role="alert"], [aria-live]')).toHaveCount(0);
    });

    test('오류 알림은 바로 읽히는 쪽(assertive)으로 가고, 닫기 버튼으로만 사라진다', async ({
      page,
    }) => {
      await page.clock.install();
      await openCatalogue(page, tokens);
      const section = pattern(page, 'alert');

      await section.getByRole('button', { name: '빈 칸으로 보내기' }).click();
      await expect(page.locator(`${LIVE} [role="alert"]`)).toHaveText(
        '오류: 신청을 보내지 못했습니다 이름을 입력해 주세요.',
      );
      // 시간이 지나도 저절로 사라지지 않는다 (KWCAG 6.2.1)
      await page.clock.runFor(60_000);
      const message = section.getByText('이름을 입력해 주세요.');
      await expect(message).toBeVisible();

      const close = section.getByRole('button', { name: '알림 닫기' }).last();
      await close.focus();
      await page.keyboard.press('Enter');
      await expect(message).toBeHidden();
    });

    test('색조의 뜻은 화면 낭독기용 글자로도 전한다', async ({ page }) => {
      await openCatalogue(page, tokens);

      await expect(pattern(page, 'alert')).toMatchAriaSnapshot(`
        - heading "알림" [level=2]
        - text: "안내: 신청은 12월 20일까지 받습니다. 완료:"
        - strong: 신청을 마쳤습니다
        - text: "확인 메일을 보냈습니다. 주의: 주차 공간이 좁습니다. 대중교통을 이용해 주세요. 오류: 지금은 신청을 받지 않습니다."
        - button "신청 보내기"
        - button "빈 칸으로 보내기"
      `);
    });
  });
}
