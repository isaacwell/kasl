import { expect, test } from '@playwright/test';
import { main, open } from './helpers.ts';

/* 검색 칸의 오류(글자 수 넘침)가 보여도 [검색] 버튼은 입력 칸과 같은 줄에 있다. 오류는 칸 아래의 줄에 놓인다. */

for (const path of ['/boards/notice', '/example-posts']) {
  for (const width of [1440, 320]) {
    test(`${path} (${width}px): 오류가 보여도 [검색] 버튼이 입력 칸에서 어긋나지 않는다`, async ({
      page,
    }) => {
      await page.setViewportSize({ width, height: 900 });
      await open(page, path);
      const input = main(page).getByRole('searchbox');
      const submit = main(page).getByRole('button', { name: '검색', exact: true });

      await input.fill('가'.repeat(130));
      const error = main(page).getByText(/30자를 줄여 주세요/);
      await expect(error).toBeVisible();

      const [field, button, note] = await Promise.all([
        input.boundingBox(),
        submit.boundingBox(),
        error.boundingBox(),
      ]);
      expect(Math.abs(field!.y - button!.y)).toBeLessThan(2);
      expect(Math.abs(field!.y + field!.height - (button!.y + button!.height))).toBeLessThan(2);
      expect(note!.y).toBeGreaterThanOrEqual(field!.y + field!.height);
      expect(button!.x).toBeGreaterThanOrEqual(field!.x + field!.width);
    });
  }
}
