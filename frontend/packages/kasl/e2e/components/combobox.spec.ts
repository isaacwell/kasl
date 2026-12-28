import { type Locator, expect, test } from '@playwright/test';
import { expectNoViolations } from '../axe.ts';
import { TOKEN_SETS, focusProblem, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Combobox(list autocomplete)의 키보드 표를 실제 브라우저 키 입력으로 본다 (https://www.w3.org/WAI/ARIA/apg/patterns/combobox/).
 * 역할·속성의 세부와 상태 규칙은 Vitest(`test/components/combobox.test.tsx`)가 본다.
 * 떠 있는 목록은 열어야 보이므로 여기서 열고 axe·초점 가림(2.4.11)·구조를 본다.
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`콤보 상자 (${tokens} 토큰)`, () => {
    test('글자를 치면 맞는 선택지가 뜨고, 화살표와 Enter로 고른다. 초점은 입력란에 남고 고르는 것만으로 제출되지 않는다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'combobox');
      const region = section.getByRole('combobox', { name: '지역' });
      const listbox = section.getByRole('listbox', { name: '지역' });

      await region.focus();
      await page.keyboard.type('광역');
      await expect(region).toHaveAttribute('aria-expanded', 'true');
      await expect(listbox.getByRole('option')).toHaveText([
        '부산광역시',
        '대구광역시',
        '인천광역시',
        '광주광역시',
      ]);
      await expect(region).not.toHaveAttribute('aria-activedescendant');

      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('ArrowDown');
      await expect(region).toHaveAttribute(
        'aria-activedescendant',
        (await listbox.getByRole('option', { name: '대구광역시' }).getAttribute('id')) ?? '',
      );
      await page.keyboard.press('Enter');
      await expect(region).toHaveValue('대구광역시');
      await expect(region).toHaveAttribute('aria-expanded', 'false');
      await expect(region).toBeFocused();
      await expect(section.getByText('대구광역시 모임을 찾았습니다.')).toBeHidden();

      // 닫힌 상태의 Enter는 폼 제출(기본 동작)이다. 고른 값으로 무엇을 할지는 버튼·제출이 정한다 (KWCAG 7.2.1)
      await page.keyboard.press('Enter');
      await expect(section.getByText('대구광역시 모임을 찾았습니다.')).toBeVisible();
    });

    test('한글을 쳐도 거르고, 결과 수가 알림 영역으로 읽힌다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const region = pattern(page, 'combobox').getByRole('combobox', { name: '지역' });

      await region.focus();
      await page.keyboard.type('서');
      await expect(pattern(page, 'combobox').getByRole('option')).toHaveText(['서울특별시']);
      await expect(page.locator('[data-kasl-live] [role="status"]')).toHaveText('검색 결과 1개');
    });

    test('위 화살표는 열고 마지막 선택지로, Esc는 목록을 닫고 다시 누르면 입력란을 비운다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'combobox');
      const region = section.getByRole('combobox', { name: '지역' });

      await region.focus();
      await page.keyboard.press('ArrowUp');
      await expect(region).toHaveAttribute('aria-expanded', 'true');
      await expect(
        section.getByRole('option', { name: '제주특별자치도 (준비 중)' }),
      ).toHaveAttribute('data-active');
      // 쓸 수 없는 선택지는 고르지 않는다
      await page.keyboard.press('Enter');
      await expect(region).toHaveValue('');

      await page.keyboard.type('부산');
      await page.keyboard.press('Escape');
      await expect(region).toHaveAttribute('aria-expanded', 'false');
      await expect(region).toHaveValue('부산');
      await page.keyboard.press('Escape');
      await expect(region).toHaveValue('');
      await expect(region).toBeFocused();
    });

    test('자동 선택 있음: 목록이 뜨면 첫 선택지가 활성이라 Enter 한 번으로 고른다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const department = pattern(page, 'combobox').getByRole('combobox', { name: '담당 부서' });

      await department.focus();
      await page.keyboard.type('부');
      await page.keyboard.press('Enter');
      await expect(department).toHaveValue('총무부');
    });

    test('열기 버튼을 누르면 목록이 뜨고 초점은 입력란에 남는다. 선택지를 누르면 고른다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'combobox');
      const region = section.getByRole('combobox', { name: '지역' });

      await section.getByRole('button', { name: '선택지 보기' }).first().click();
      await expect(region).toBeFocused();
      await section.getByRole('option', { name: '세종특별자치시' }).click();
      await expect(region).toHaveValue('세종특별자치시');
      await expect(region).toBeFocused();
    });

    /*
     * 목록이 어디에 놓일지는 입력란이 화면의 어디에 있느냐에 달렸다. 초점을 줄 때의 스크롤은 브라우저마다 달라서
     * (WebKit은 입력란이 화면 아래 끝에 걸치게 둔다) 입력란을 먼저 정한 자리로 스크롤해 두고 연다.
     */
    test('열린 목록: axe 위반이 없고, 아래에 자리가 있으면 목록이 입력란 아래에 놓여 초점을 가리지 않는다 (WCAG 2.4.11)', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'combobox');
      const region = section.getByRole('combobox', { name: '지역' });

      await scrollFieldTo(region, 'center');
      await region.focus();
      await page.keyboard.press('ArrowDown');
      const listbox = section.getByRole('listbox', { name: '지역' });
      await expect(listbox).toBeVisible();

      const { input, list } = await boxes(region, listbox);
      expect(list.y).toBeGreaterThanOrEqual(input.y + input.height);
      expect(list.width).toBeGreaterThanOrEqual(input.width);
      expect(await focusProblem(page)).toBeNull();
      await expectNoViolations(page);
    });

    test('열린 목록: 입력란이 화면 아래 끝에 있으면 목록을 위로 뒤집어 놓고, 그래도 입력란을 가리지 않는다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'combobox');
      const region = section.getByRole('combobox', { name: '지역' });

      await scrollFieldTo(region, 'end');
      await region.focus();
      await page.keyboard.press('ArrowDown');
      const listbox = section.getByRole('listbox', { name: '지역' });
      await expect(listbox).toBeVisible();
      await expect(listbox).toHaveAttribute('data-side', 'top');

      const { input, list } = await boxes(region, listbox);
      expect(list.y + list.height).toBeLessThanOrEqual(input.y);
      expect(list.y).toBeGreaterThanOrEqual(0);
      expect(await focusProblem(page)).toBeNull();
    });

    test('구조: 레이블·도움말이 연결된 콤보 상자와 떠 있는 목록', async ({ page }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'combobox');
      await section.getByRole('combobox', { name: '담당 부서' }).focus();
      await page.keyboard.press('ArrowDown');

      await expect(
        section.getByRole('combobox', { name: '담당 부서' }),
      ).toHaveAccessibleDescription('첫 선택지가 미리 골라져 Enter 한 번으로 넣습니다.');
      await expect(
        section.getByRole('combobox', { name: '교구 (필수)' }),
      ).toHaveAccessibleDescription('교구를 목록에서 고르세요.');
      await expect(section).toMatchAriaSnapshot(`
        - heading "콤보 상자" [level=2]
        - text: 지역
        - combobox "지역"
        - button "선택지 보기"
        - paragraph: /시·도 이름/
        - button "지역 모임 찾기"
        - text: 담당 부서
        - combobox "담당 부서" [expanded]
        - button "선택지 보기" [expanded]
        - listbox "담당 부서":
          - option "총무부"
          - option "교육부"
          - option "선교부"
          - option "재정부"
        - paragraph: /첫 선택지/
        - text: 교구 (필수)
        - combobox "교구 (필수)"
        - button "선택지 보기"
        - paragraph: 교구를 목록에서 고르세요.
      `);
    });
  });
}

/** 입력란을 화면 가운데(`center`) 또는 아래 끝(`end`)으로 스크롤하고, 그 화면이 그려질 때까지 기다린다 */
async function scrollFieldTo(field: Locator, block: 'center' | 'end'): Promise<void> {
  await field.evaluate(async (element, where) => {
    element.scrollIntoView({ block: where });
    await new Promise<void>((resolve) => {
      requestAnimationFrame(() => {
        requestAnimationFrame(() => {
          resolve();
        });
      });
    });
  }, block);
}

async function boxes(
  field: Locator,
  listbox: Locator,
): Promise<{
  input: { x: number; y: number; width: number; height: number };
  list: { x: number; y: number; width: number; height: number };
}> {
  const input = await field.boundingBox();
  const list = await listbox.boundingBox();
  if (input === null || list === null) throw new Error('입력란이나 목록이 화면에 없습니다');
  return { input, list };
}
