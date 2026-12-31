import { expect, test } from '@playwright/test';
import { expectNoViolations } from '../axe.ts';
import { TOKEN_SETS, focusProblem, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Menu Button과 그 메뉴의 키보드 표를 실제 브라우저 키 입력으로 본다 (https://www.w3.org/WAI/ARIA/apg/patterns/menu-button/).
 * 역할·속성의 세부는 Vitest(`test/components/menu-button.test.tsx`)가 본다. 메뉴는 열어야 보이므로 여기서 열고 axe·초점 가림을 본다.
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`메뉴 버튼 (${tokens} 토큰)`, () => {
    test('Enter·Space·아래 화살표로 열면 첫 항목, 위 화살표는 마지막 항목. Esc는 닫고 버튼으로 돌아간다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'menu-button');
      const button = section.getByRole('button', { name: '글 동작' });

      for (const key of ['Enter', 'Space', 'ArrowDown']) {
        await button.focus();
        await page.keyboard.press(key);
        await expect(button).toHaveAttribute('aria-expanded', 'true');
        await expect(section.getByRole('menuitem', { name: '주소 복사' })).toBeFocused();
        await page.keyboard.press('Escape');
        await expect(section.getByRole('menu')).toBeHidden();
        await expect(button).toBeFocused();
      }
      await page.keyboard.press('ArrowUp');
      await expect(section.getByRole('menuitem', { name: '공유' })).toBeFocused();
    });

    test('메뉴 안: 화살표(끝에서 이어짐)·Home·End·글자로 옮기고, Enter로 실행하면 닫고 버튼으로 돌아간다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'menu-button');
      const button = section.getByRole('button', { name: '글 동작' });
      const item = (name: string) => section.getByRole('menuitem', { name });

      await button.focus();
      await page.keyboard.press('Enter');
      await page.keyboard.press('ArrowUp');
      await expect(item('공유')).toBeFocused();
      await page.keyboard.press('ArrowDown');
      await expect(item('주소 복사')).toBeFocused();
      await page.keyboard.press('End');
      await expect(item('공유')).toBeFocused();
      await page.keyboard.press('Home');
      await page.keyboard.press('ArrowDown');
      await expect(item('인쇄용 보기')).toBeFocused();

      // 쓸 수 없는 항목은 초점은 받고 실행되지 않는다
      await page.keyboard.press('ArrowDown');
      await expect(item('삭제 (권한 없음)')).toBeFocused();
      await page.keyboard.press('Enter');
      await expect(section.getByRole('menu')).toBeVisible();

      await page.keyboard.press('ArrowUp');
      await page.keyboard.press('Enter');
      await expect(section.getByText('마지막으로 고른 동작: 인쇄용 보기')).toBeVisible();
      await expect(section.getByRole('menu')).toBeHidden();
      await expect(button).toBeFocused();
    });

    test('체크·라디오 항목은 Space로 메뉴를 연 채 바꾸고, 하위 메뉴는 오른쪽 화살표로 열고 왼쪽 화살표로 닫는다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'menu-button');
      const pin = section.getByRole('menuitemcheckbox', { name: '맨 위에 고정' });

      await section.getByRole('button', { name: '글 동작' }).focus();
      await page.keyboard.press('ArrowDown');
      for (let step = 0; step < 3; step += 1) await page.keyboard.press('ArrowDown');
      await expect(pin).toBeFocused();
      await page.keyboard.press('Space');
      await expect(pin).toHaveAttribute('aria-checked', 'true');
      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('Space');
      await expect(
        section.getByRole('menuitemradio', { name: '오래된 댓글 먼저' }),
      ).toHaveAttribute('aria-checked', 'true');
      await expect(section.getByRole('menuitemradio', { name: '최신 댓글 먼저' })).toHaveAttribute(
        'aria-checked',
        'false',
      );

      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('ArrowRight');
      const share = section.getByRole('menu', { name: '공유' });
      await expect(share.getByRole('menuitem', { name: '전자우편으로 보내기' })).toBeFocused();
      await page.keyboard.press('ArrowLeft');
      await expect(share).toBeHidden();
      await expect(section.getByRole('menuitem', { name: '공유' })).toBeFocused();
    });

    test('Tab은 메뉴를 닫고 버튼 다음 요소로 간다. 바깥을 누르면 닫힌다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'menu-button');

      await section.getByRole('button', { name: '글 동작' }).focus();
      await page.keyboard.press('Enter');
      await page.keyboard.press('Tab');
      await expect(section.getByRole('menu')).toBeHidden();
      await expect(section.getByRole('button', { name: '첨부 파일 동작' })).toBeFocused();

      await page.keyboard.press('Enter');
      await expect(section.getByRole('menu', { name: '첨부 파일 동작' })).toBeVisible();
      await section.getByText(/마지막으로 고른 동작/).click();
      await expect(section.getByRole('menu')).toBeHidden();
    });

    test('열린 메뉴: axe 위반이 없고, 아래에 자리가 있으면 메뉴는 버튼 아래에 놓여 초점 받은 항목이 가려지지 않는다 (WCAG 2.4.11)', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'menu-button');
      const button = section.getByRole('button', { name: '글 동작' });

      // 메뉴가 들어갈 자리를 아래에 남긴다: 고정한 머리글이 있는 화면에서는 가운데로 스크롤하면 아래 자리가 모자라 위로 열린다
      await button.evaluate((element) => {
        element.scrollIntoView({ block: 'start' });
      });
      await button.focus();
      // WebKit은 초점을 받은 요소로의 스크롤을 다음 작업으로 미루고, 그 전에 초점이 다른 곳(고정 위치의 메뉴 항목)으로 가면
      // 스크롤하지 않는다. 버튼이 화면에 들어온 것(사람이 초점을 보고 키를 누르는 상태)을 본 뒤에 연다. 바로 누르면 화면 밖의
      // 버튼에 맞춰 메뉴가 화면 아래 끝으로 당겨져 놓인다
      await expect(button).toBeInViewport();
      await page.keyboard.press('Enter');
      await page.keyboard.press('End');
      await page.keyboard.press('ArrowRight');
      await expect(section.getByRole('menu', { name: '공유' })).toBeVisible();

      // 두 상자를 같은 순간에 잰다
      const menu = await section.getByRole('menu', { name: '글 동작' }).elementHandle();
      const { buttonBottom, menuTop } = await button.evaluate(
        (opener, popup) => ({
          buttonBottom: opener.getBoundingClientRect().bottom,
          menuTop: popup.getBoundingClientRect().top,
        }),
        menu,
      );
      expect(menuTop).toBeGreaterThanOrEqual(buttonBottom);
      expect(await focusProblem(page)).toBeNull();
      await expectNoViolations(page);
    });

    test('아이콘 버튼의 메뉴는 버튼의 끝(오른쪽)에 맞춰 놓인다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'menu-button');
      const button = section.getByRole('button', { name: '첨부 파일 동작' });

      await button.click();
      const buttonBox = await button.boundingBox();
      const menuBox = await section.getByRole('menu', { name: '첨부 파일 동작' }).boundingBox();
      expect(
        Math.abs(
          (menuBox?.x ?? 0) + (menuBox?.width ?? 0) - (buttonBox?.x ?? 0) - (buttonBox?.width ?? 0),
        ),
      ).toBeLessThanOrEqual(1);
    });

    test('구조: 메뉴 버튼과 열린 메뉴', async ({ page }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'menu-button');
      await section.getByRole('button', { name: '글 동작' }).click();

      await expect(section).toMatchAriaSnapshot(`
        - heading "메뉴 버튼" [level=2]
        - button "글 동작" [expanded]
        - menu "글 동작":
          - menuitem "주소 복사"
          - menuitem "인쇄용 보기"
          - menuitem "삭제 (권한 없음)" [disabled]
          - separator
          - menuitemcheckbox "맨 위에 고정"
          - group "댓글 정렬":
            - menuitemradio "최신 댓글 먼저" [checked]
            - menuitemradio "오래된 댓글 먼저"
          - menuitem "공유"
        - button "첨부 파일 동작"
        - paragraph: "마지막으로 고른 동작: 없음"
      `);
    });
  });
}
