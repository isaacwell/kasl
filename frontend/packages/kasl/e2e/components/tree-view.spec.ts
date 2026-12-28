import { type Locator, expect, test } from '@playwright/test';
import { TOKEN_SETS, chevronTransform, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Tree View의 키보드 표를 실제 브라우저 키 입력으로 본다 (https://www.w3.org/WAI/ARIA/apg/patterns/treeview/).
 * 초점은 트리(tree)에 있고 활성 노드는 aria-activedescendant가 가리킨다. 세부 규칙은 Vitest(`test/components/tree-view.test.tsx`).
 * 공통 검사(axe, 24×24px, 초점 표시, 1.4.10·1.4.12, Windows 대비 테마)는 `e2e/components.spec.ts`가 모든 부품에 한다.
 */

/** 트리의 활성 노드 (aria-activedescendant가 가리키는 노드) */
async function expectActive(tree: Locator, name: string): Promise<void> {
  const id = await tree.getAttribute('aria-activedescendant');
  expect(id).not.toBeNull();
  await expect(tree.page().locator(`[id="${id ?? ''}"] > :first-child`)).toHaveText(name);
}

for (const tokens of TOKEN_SETS) {
  test.describe(`트리 보기 (${tokens} 토큰)`, () => {
    test('Tab으로 들어오면 고른 노드가 활성이고, 화살표로 옮기며 펼치고 접는다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'tree-view');
      const tree = section.getByRole('tree', { name: '자료실 분류' });
      const forms = section.getByRole('treeitem', { name: '서식' });

      // 구역 제목을 Tab의 출발점으로 삼는다(관리자 화면의 <main>은 tabindex=-1이라 제목을 누르면 Chromium은 <main>에 초점을 준다)
      await section.getByRole('heading', { level: 2 }).evaluate((heading) => {
        heading.setAttribute('tabindex', '-1');
        heading.focus();
      });
      await page.keyboard.press('Tab');
      await expect(tree).toBeFocused();
      await expectActive(tree, '2026년');

      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('ArrowDown');
      await expectActive(tree, '서식');
      await expect(forms).toHaveAttribute('aria-expanded', 'false');
      await page.keyboard.press('ArrowRight');
      await expect(forms).toHaveAttribute('aria-expanded', 'true');
      await expectActive(tree, '서식');
      await page.keyboard.press('ArrowRight');
      await expectActive(tree, '가입 신청서');
      await page.keyboard.press('ArrowLeft');
      await expectActive(tree, '서식');
      await page.keyboard.press('ArrowLeft');
      await expect(forms).toHaveAttribute('aria-expanded', 'false');

      await page.keyboard.press('End');
      await expectActive(tree, '보관함 (준비 중)');
      await page.keyboard.press('Home');
      await expectActive(tree, '공지');
      await expect(tree).toBeFocused();
    });

    test('단일 선택: Enter·Space로 고르고 글자를 쳐서 찾는다(한글 첫소리)', async ({ page }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'tree-view');
      const tree = section.getByRole('tree', { name: '자료실 분류' });

      await tree.focus();
      // Playwright는 자판에 없는 글자(한글 자모)를 keydown으로 보내지 못해 이벤트를 직접 보낸다. 입력기 조합은 사람 확인에서 본다
      await tree.dispatchEvent('keydown', { key: 'ㅎ', bubbles: true });
      await expectActive(tree, '회의록');
      await page.keyboard.press('Enter');
      await expect(section.getByRole('treeitem', { name: '회의록' })).toHaveAttribute(
        'aria-selected',
        'true',
      );
      await expect(section.getByRole('treeitem', { name: '2026년' })).toHaveAttribute(
        'aria-selected',
        'false',
      );
      // 쓸 수 없는 노드는 고르지 않는다
      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('Space');
      await expect(section.getByRole('treeitem', { name: '보관함 (준비 중)' })).toHaveAttribute(
        'aria-selected',
        'false',
      );
    });

    test('다중 선택: Space는 고름을 바꾸고, Shift+아래 화살표는 옮기며 고른다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'tree-view');
      const tree = section.getByRole('tree', { name: '알림 받을 게시판' });
      const free = section.getByRole('treeitem', { name: '자유게시판' });
      const qna = section.getByRole('treeitem', { name: '묻고 답하기' });

      await tree.focus();
      await expectActive(tree, '공지사항');
      await page.keyboard.press('Space');
      await expect(section.getByRole('treeitem', { name: '공지사항' })).toHaveAttribute(
        'aria-selected',
        'false',
      );
      await page.keyboard.press('Shift+ArrowDown');
      await expect(free).toHaveAttribute('aria-selected', 'true');
      await page.keyboard.press('Shift+ArrowDown');
      await expect(qna).toHaveAttribute('aria-selected', 'true');
      await expect(free).toHaveAttribute('aria-selected', 'true');
    });

    test('노드를 누르면 트리에 초점이 가고 그 노드가 활성이 된다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'tree-view');
      const tree = section.getByRole('tree', { name: '자료실 분류' });

      await section.getByRole('treeitem', { name: '회의록' }).click();
      await expect(tree).toBeFocused();
      await expectActive(tree, '회의록');
      await expect(section.getByRole('treeitem', { name: '회의록' })).toHaveAttribute(
        'aria-selected',
        'true',
      );
    });

    test('펼친 노드의 화살표는 LTR·RTL 모두 아래(⌄)를 가리킨다: RTL은 뒤집은 뒤 -90°', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const row = pattern(page, 'tree-view').getByRole('treeitem', { name: '공지' });
      const icon = row.locator('svg').first();

      expect(await chevronTransform(page, icon, 'ltr')).toEqual({ rotate: '90deg', scale: 'none' });
      expect(await chevronTransform(page, icon, 'rtl')).toEqual({
        rotate: '-90deg',
        scale: '-1 1',
      });
    });

    test('구조: 단계와 펼침·고름이 읽힌다', async ({ page }) => {
      await openCatalogue(page, tokens);

      await expect(pattern(page, 'tree-view')).toMatchAriaSnapshot(`
        - heading "트리 보기" [level=2]
        - tree "자료실 분류":
          - treeitem "공지" [expanded]:
            - text: 공지
            - group:
              - treeitem "2026년" [selected]
              - treeitem "2025년"
          - treeitem "서식"
          - treeitem "회의록"
          - treeitem "보관함 (준비 중)" [disabled]
        - tree "알림 받을 게시판":
          - treeitem "게시판" [expanded]:
            - text: 게시판
            - group:
              - treeitem "공지사항" [selected]
              - treeitem "자유게시판"
              - treeitem "묻고 답하기"
          - treeitem "사진첩"
      `);
    });
  });
}
