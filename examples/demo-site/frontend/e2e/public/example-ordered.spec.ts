import { expect, test } from '@playwright/test';
import {
  SITE,
  type Theme,
  expectNoViolations,
  h1,
  main,
  open,
  openForAxe,
  watch,
} from './helpers.ts';

/*
 * 견본 정렬 목록(정렬 목록형)의 공개 화면: 관리자가 정한 순서대로 보이는 목록 하나다.
 */

test.describe('화면 구조', () => {
  test('목록', async ({ page }) => {
    await open(page, '/example-ordered');

    await expect(main(page)).toMatchAriaSnapshot(`
      - heading "사업 분야" [level=1]
      - list:
        - listitem:
          - img "회의실에서 교육을 듣는 직원들"
          - heading "기업 교육" [level=2]
          - paragraph
        - listitem:
          - heading "경영 자문" [level=2]
          - paragraph
        - listitem:
          - heading "행사 대행" [level=2]
          - paragraph
        - listitem:
          - heading "인쇄물 제작" [level=2]
          - paragraph
    `);
    await expect(page).toHaveTitle(`사업 분야 - ${SITE}`);
  });
});

test('이미지는 크기와 srcset을 갖고, 장식용 이미지는 빈 대체 텍스트다', async ({ page }) => {
  await open(page, '/example-ordered');

  const described = main(page).getByRole('img', { name: '회의실에서 교육을 듣는 직원들' });
  // 불러오기 전에 자리를 잡는다
  await expect(described).toHaveAttribute('width', '1440');
  await expect(described).toHaveAttribute('height', '960');
  await expect(described).toHaveAttribute('srcset', /480w.*1440w/);
  // 휴지통의 항목은 보이지 않는다
  await expect(main(page).getByText('판촉물 제작')).toHaveCount(0);
  // 장식용 이미지는 이름이 없어 화면 낭독기가 건너뛴다
  await expect(main(page).locator('img[alt=""]')).toHaveCount(1);
});

test('항목이 없을 때', async ({ page }) => {
  await open(page, '/example-ordered', { content: 'empty' });

  await expect(h1(page, '사업 분야')).toBeVisible();
  await expect(main(page).getByText('아직 항목이 없습니다.')).toBeVisible();
});

test('영어판: 제목과 안내는 영어로 보이고, 항목은 한 언어로만 있다고 알린다', async ({ page }) => {
  const problems = watch(page);
  await open(page, '/en/example-ordered');

  await expect(h1(page, 'Business areas')).toBeVisible();
  await expect(page).toHaveTitle('Business areas - KASL Demo');
  // 항목은 언어별로 두지 않는다: 한국어로만 있다고 알리고 내용의 언어를 적는다
  await expect(main(page).locator('[data-kasl-single-language]')).toContainText('Korean');
  await expect(main(page).locator('[lang="ko"]').getByRole('listitem')).not.toHaveCount(0);
  expect(problems.apiCalls).toEqual([]);
});

test.describe('접근성 검사 (axe)', () => {
  for (const theme of ['light', 'dark'] satisfies Theme[]) {
    test(`목록 (${theme})`, async ({ page }) => {
      await openForAxe(page, '/example-ordered', theme, {}, 'main li h2');
      await expectNoViolations(page);
    });
  }
});
