import { expect, test } from '@playwright/test';
import { openCatalogue, pattern } from '../components-helpers.ts';

/* 업로드하기 전 파일의 미리보기(`ImageFilePreview`)가 실제로 그려지는지. 견본은 `styleguide/components/ImageFilePreviewDemo.tsx` */

test('선택한 이미지를 그리고, 읽지 못하는 파일은 글로 알린다', async ({ page }) => {
  await openCatalogue(page, 'public');
  const section = pattern(page, 'image-file-preview');
  const input = section.getByLabel('미리 볼 이미지');
  const png = await page.evaluate(() => {
    const canvas = document.createElement('canvas');
    canvas.width = 2048;
    canvas.height = 1024;
    const context = canvas.getContext('2d');
    if (context !== null) {
      context.fillStyle = 'rgb(200, 30, 30)';
      context.fillRect(0, 0, 2048, 1024);
    }
    return canvas.toDataURL('image/png').split(',')[1] ?? '';
  });
  await input.setInputFiles({
    name: 'river.png',
    mimeType: 'image/png',
    buffer: Buffer.from(png, 'base64'),
  });
  const canvas = section.locator('canvas');
  await expect(canvas).toBeVisible();
  const drawn = await canvas.evaluate((element: HTMLCanvasElement) => ({
    size: [element.width, element.height],
    red: element.getContext('2d')?.getImageData(5, 5, 1, 1).data[0],
  }));
  expect(drawn).toEqual({ size: [1024, 512], red: 200 });
  await input.setInputFiles({
    name: 'broken.png',
    mimeType: 'image/png',
    buffer: Buffer.from('이미지가 아닌 글'),
  });
  await expect(section.getByRole('status')).toHaveText('이 파일은 미리보기를 표시할 수 없습니다.');
});
