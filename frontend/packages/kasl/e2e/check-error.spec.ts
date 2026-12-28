import { expect, test } from '@playwright/test';

/*
 * 관리자 화면 폼의 체크박스·라디오 오류: 입력란의 오류와 같은 위험 색 테두리와 옅은 바탕이 되고, 답하면 사라진다.
 * 공개 토큰, Windows 대비 테마, 배치는 데모 사이트의 `check-shape.spec.ts`가 본다.
 */
for (const theme of ['light', 'dark'] as const) {
  test(`${theme}: 필수 체크박스·라디오를 비우고 보내면 입력란의 오류와 같은 색이 되고, 답하면 사라진다`, async ({
    page,
  }) => {
    await page.addInitScript((choice) => {
      window.localStorage.setItem('kasl-admin-theme', choice);
    }, theme);
    await page.goto('/');
    const form = page.getByRole('form', { name: '계정 정보 예시' });
    const agree = form.getByRole('checkbox', { name: /개인정보 처리 안내를 확인했습니다/ });
    const mail = form.getByRole('radio', { name: '이메일' });
    const name = form.getByRole('textbox', { name: /^이름/ });
    await form.getByRole('button', { name: '저장' }).click();
    await expect(agree).toHaveAttribute('aria-invalid', 'true');

    const field = await name.evaluate((element) => {
      const style = getComputedStyle(element);
      return { line: style.boxShadow, background: style.backgroundColor };
    });
    // 입력란의 초점 테두리와 선은 모두 위험 색이다
    for (const box of [agree, mail]) {
      const color = await box.evaluate((element) => getComputedStyle(element).borderTopColor);
      expect(field.line).toContain(color);
      await expect(box.locator('..')).toHaveCSS('background-color', field.background);
      await box.check();
      await expect(box).not.toHaveCSS('border-top-color', color);
      await expect(box.locator('..')).toHaveCSS('background-color', 'rgba(0, 0, 0, 0)');
    }
  });
}
