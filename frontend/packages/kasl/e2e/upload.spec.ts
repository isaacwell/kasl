import { type FileChooser, type Locator, type Page, expect, test } from '@playwright/test';
import { expectNoViolations } from './axe.ts';
import { png } from './file-fixtures.ts';

type Theme = 'light' | 'dark';

/** 저장된 테마 선택으로 스타일 가이드를 연다 (`styleguide.spec.ts`와 같은 방식) */
async function openStyleGuide(page: Page, theme: Theme = 'light'): Promise<void> {
  await page.addInitScript((choice) => {
    window.localStorage.setItem('kasl-admin-theme', choice);
  }, theme);
  await page.goto('/');
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  const forcedColors = await page.evaluate(() => matchMedia('(forced-colors: active)').matches);
  if (forcedColors) await expect(page.locator('html')).not.toHaveAttribute('data-theme');
  else await expect(page.locator('html')).toHaveAttribute('data-theme', theme);
}

const liveRegion = (page: Page) => page.locator('[data-kasl-live] [role="status"]');

/**
 * 알림 영역에 나온 문구를 모두 적어 둔다. 진행 알림은 곧 다음 알림으로 바뀌므로
 * 그 순간을 기다려 잡으면 불안정하다. 적어 둔 것에서 찾는다.
 */
async function recordAnnouncements(page: Page): Promise<() => Promise<string>> {
  await page.addInitScript(() => {
    const seen: string[] = [];
    Object.assign(window, { kaslAnnounced: seen });
    new MutationObserver((records) => {
      for (const record of records) {
        const region =
          record.target instanceof Element ? record.target.closest('[data-kasl-live]') : null;
        const text = (record.target.textContent ?? '').trim();
        if (region !== null && text !== '' && seen.at(-1) !== text) seen.push(text);
      }
    }).observe(document, { childList: true, subtree: true });
  });
  return () =>
    page.evaluate(() =>
      (window as unknown as { kaslAnnounced: string[] }).kaslAnnounced.join('\n'),
    );
}
const alertRegion = (page: Page) => page.locator('[data-kasl-live] [role="alert"]');

/** HEIC인 것처럼 보이는 머리만 가진 파일 */
const HEIC = Buffer.concat([
  Buffer.from([0, 0, 0, 24]),
  Buffer.from('ftypheic', 'ascii'),
  Buffer.alloc(4),
  Buffer.from('mif1heic', 'ascii'),
]);

const heroField = (page: Page) => page.getByRole('group', { name: '대표 이미지' });
const bodyField = (page: Page) => page.getByRole('group', { name: /본문 이미지/ });
const documentField = (page: Page) => page.getByRole('group', { name: '첨부 파일', exact: true });
const fileInput = (field: Locator) => field.locator('input[type="file"]');

test.describe('업로드 부품: axe 접근성 검사 (위반 0건)', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 이미지를 올린 상태, 거부 안내, 설명 오류, 올리지 못한 문서가 보이는 화면`, async ({
      page,
    }) => {
      await openStyleGuide(page, theme);
      // 페이지 안의 조건(waitForFunction)과 CSS 선택자로 기다린다
      const images = page.locator('[data-section="이미지 올리기"] input[type="file"]');
      const exists = (selector: string) =>
        page.waitForFunction((target) => document.querySelector(target) !== null, selector);

      await images.nth(0).setInputFiles({
        name: 'banner.png',
        mimeType: 'image/png',
        buffer: png(200, 100),
      });
      await exists('[data-kasl-image]');
      await page.getByRole('button', { name: '대표 이미지 설명 확인' }).click();
      await exists('[role="radiogroup"][aria-invalid="true"]');
      await images.nth(1).setInputFiles({
        name: 'IMG_0001.HEIC',
        mimeType: 'image/heic',
        buffer: HEIC,
      });
      await exists('[data-section="이미지 올리기"] [data-kasl-notice]');
      await page.locator('[data-section="문서 첨부"] input[type="file"]').setInputFiles({
        name: 'page.html',
        mimeType: 'text/html',
        buffer: Buffer.from('<p>x</p>'),
      });
      await exists('[data-section="문서 첨부"] ul li');

      await expectNoViolations(page);
    });
  }
});

test.describe('이미지 올리기', () => {
  test('파일을 고르면 단계를 알리고, 이름·크기·상태를 글자로 보인다', async ({ page }) => {
    const announced = await recordAnnouncements(page);
    await openStyleGuide(page);
    const field = heroField(page);

    await fileInput(field).setInputFiles({
      name: 'banner.png',
      mimeType: 'image/png',
      buffer: png(200, 100),
    });

    await expect(field.getByText(/banner\.png, 가로 200px, 세로 100px, 336 B/)).toBeVisible();
    await expect
      .poll(announced)
      .toMatch(
        /banner\.png: 파일을 확인하는 중입니다\.\n(.*\n)*banner\.png: 업로드하는 중입니다\.\n(.*\n)*banner\.png를 업로드했습니다\. 가로 200px, 세로 100px\. .*흐리게 표시될 수 있습니다/,
      );
    await expect(field.getByText('비공개')).toBeVisible();
    await expect(field.getByText('다른 글에서도 사용 중')).toBeVisible();
    await expect(field.getByRole('button', { name: '다른 이미지로 교체' })).toBeVisible();
  });

  test('키보드: 파일 선택 버튼에서 Enter를 누르면 파일 선택 창이 열린다', async ({ page }) => {
    // 파일 선택 창을 받을 준비는 화면을 열기 전에 한다. Playwright는 'filechooser' 리스너를 붙일 때 브라우저에 가로채기를 켜는
    // 요청을 보내고 그 완료를 기다리지 않는다. 리스너를 붙이자마자 Enter를 누르면 가로채기가 켜지기 전에 창이 열려 이벤트가
    // 오지 않을 수 있다. 화면을 여는 동안의 왕복이 그 요청보다 뒤에 온다
    const chooser = new Promise<FileChooser>((resolve) => {
      page.once('filechooser', resolve);
    });
    await openStyleGuide(page);
    const button = heroField(page).getByRole('button', { name: '이미지 파일 선택' });

    await button.focus();
    await page.keyboard.press('Enter');

    expect((await chooser).isMultiple()).toBe(false);
  });

  test('설명 상태를 키보드로 고른다: 대체 텍스트 입력을 고르면 칸이 열리고, 파일 이름은 거부한다', async ({
    page,
  }) => {
    await openStyleGuide(page);
    const field = heroField(page);
    // 설명 칸은 이미지를 올린 뒤에 나온다
    await expect(field.getByRole('radiogroup', { name: /이미지 설명/ })).toHaveCount(0);
    await fileInput(field).setInputFiles({
      name: 'poster-2026.png',
      mimeType: 'image/png',
      buffer: png(200, 100),
    });
    await expect(field.getByText(/poster-2026\.png, 가로 200px/)).toBeVisible();
    const alt = field.getByRole('textbox', { name: /대체 텍스트/ });
    await expect(alt).toBeDisabled();

    await field.getByRole('radio', { name: '대체 텍스트 입력' }).focus();
    await page.keyboard.press('Space');
    await expect(alt).toBeEnabled();
    await alt.fill('poster-2026.png');
    await page.getByRole('button', { name: '대표 이미지 설명 확인' }).click();

    await expect(field.getByText(/파일 이름은 대체 텍스트로 사용할 수 없습니다/)).toBeVisible();

    // 화살표로 "설명 요청"으로 옮기면 저장할 수 있는 상태가 된다
    await field.getByRole('radio', { name: '대체 텍스트 입력' }).focus();
    await page.keyboard.press('ArrowDown');
    await page.keyboard.press('ArrowDown');
    await expect(field.getByRole('radio', { name: '설명 요청' })).toBeChecked();
    await page.getByRole('button', { name: '대표 이미지 설명 확인' }).click();
    await expect(field.getByText(/파일 이름은 대체 텍스트로 사용할 수 없습니다/)).toBeHidden();
  });

  test('기준점을 화살표 키로 고른다', async ({ page }) => {
    await openStyleGuide(page);
    const group = heroField(page).getByRole('radiogroup', { name: '기준점' });

    await group.getByRole('radio', { name: '가운데' }).focus();
    await page.keyboard.press('ArrowDown');
    await expect(group.getByRole('radio', { name: '위', exact: true })).toBeChecked();
    await page.keyboard.press('ArrowDown');

    await expect(group.getByRole('radio', { name: '아래' })).toBeChecked();
    await expect(group.getByRole('radio', { name: '아래' })).toBeFocused();
  });

  test('원본 한도를 넘으면 거부하고, 줄여서 올리기를 누르면 브라우저가 줄여서 올린다', async ({
    page,
  }) => {
    await openStyleGuide(page);
    const field = bodyField(page);

    await fileInput(field).setInputFiles({
      name: 'large.png',
      mimeType: 'image/png',
      buffer: png(200, 200),
    });

    await expect(field.getByText('large.png: 업로드하지 않았습니다')).toBeVisible();
    await expect(alertRegion(page)).toHaveText(/픽셀 수가 한도\(10,000 픽셀\)를 넘습니다/);
    const shrink = field.getByRole('button', { name: '줄여서 업로드' });
    await shrink.focus();
    await page.keyboard.press('Enter');

    await expect(field.getByText(/large\.png, 가로 100px, 세로 100px/)).toBeVisible();
    await expect(field.getByText('브라우저에서 줄여서 업로드했습니다.')).toBeVisible();
    await expect(field.getByText('설명 요청', { exact: true }).last()).toBeVisible();
    await expect(field.getByText('격리')).toBeVisible();
  });

  test('HEIC는 거부 사유를 바로 알리고 줄여서 올리기를 보이지 않는다', async ({ page }) => {
    await openStyleGuide(page);
    const field = bodyField(page);

    await fileInput(field).setInputFiles({
      name: 'IMG_0001.HEIC',
      mimeType: 'image/heic',
      buffer: HEIC,
    });

    await expect(alertRegion(page)).toHaveText(/JPEG로 변환해 업로드해 주세요/);
    await expect(field.getByRole('button', { name: '줄여서 업로드' })).toBeHidden();
  });

  test('보안 검사에서 차단된 파일은 문구로 알리고 값이 비어 있다', async ({ page }) => {
    await openStyleGuide(page);
    const field = heroField(page);

    await fileInput(field).setInputFiles({
      name: 'virus.png',
      mimeType: 'image/png',
      buffer: png(200, 100),
    });

    await expect(field.getByText(/보안 검사에서 차단된 파일입니다/)).toBeVisible();
    await expect(alertRegion(page)).toHaveText(/보안 검사에서 차단된 파일입니다/);
    await expect(field.getByRole('button', { name: '이미지 파일 선택' })).toBeVisible();
  });

  test('이미지를 빼면 초점이 파일 선택 버튼으로 간다', async ({ page }) => {
    await openStyleGuide(page);
    const field = heroField(page);
    await fileInput(field).setInputFiles({
      name: 'banner.png',
      mimeType: 'image/png',
      buffer: png(200, 100),
    });
    const remove = field.getByRole('button', { name: '이미지 제거' });
    await remove.focus();

    await page.keyboard.press('Enter');

    await expect(field.getByRole('button', { name: '이미지 파일 선택' })).toBeFocused();
    await expect(liveRegion(page)).toHaveText(/banner\.png를 제거했습니다/);
  });
});

test.describe('문서 첨부', () => {
  test('여러 개를 고르면 차례로 올리며 순서를 알리고, 올라간 파일이 첨부 목록에 더해진다', async ({
    page,
  }) => {
    const announced = await recordAnnouncements(page);
    await openStyleGuide(page);
    const field = documentField(page);
    const list = page.getByRole('list', { name: '첨부 파일 순서' });

    await fileInput(field).setInputFiles([
      { name: '안내문.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.7') },
      { name: '명단.xlsx', mimeType: 'application/octet-stream', buffer: Buffer.from('PK') },
    ]);

    await expect
      .poll(announced)
      .toMatch(
        /2개 중 1번째 업로드 중: 안내문\.pdf\n(.*\n)*2개 중 2번째 업로드 중: 명단\.xlsx\n(.*\n)*2개를 모두 업로드했습니다/,
      );
    await expect(list.getByRole('listitem')).toHaveCount(5);
    await expect(list.getByRole('listitem').last()).toContainText('명단.xlsx');
  });

  test('암호가 걸린 문서와 받지 않는 형식은 이유를 글자로 남긴다', async ({ page }) => {
    await openStyleGuide(page);
    const field = documentField(page);

    await fileInput(field).setInputFiles([
      { name: 'page.html', mimeType: 'text/html', buffer: Buffer.from('<p>x</p>') },
      { name: 'locked.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.7') },
    ]);

    await expect(field.getByText(/받지 않는 형식입니다/)).toBeVisible();
    await expect(
      field.getByText(/암호가 걸렸거나 너무 복잡해 검사할 수 없는 파일입니다/),
    ).toBeVisible();
    await expect(
      page.getByRole('list', { name: '첨부 파일 순서' }).getByRole('listitem'),
    ).toHaveCount(3);

    const dismiss = field.getByRole('button', { name: 'page.html 안내 닫기' });
    await dismiss.focus();
    await page.keyboard.press('Enter');
    await expect(field.getByText(/받지 않는 형식입니다/)).toBeHidden();
  });

  test('첨부 목록: 아래로 버튼으로 순서를 바꾸고, 빼면 초점이 다음 항목으로 간다', async ({
    page,
  }) => {
    await openStyleGuide(page);
    const list = page.getByRole('list', { name: '첨부 파일 순서' });
    const items = list.getByRole('listitem');
    await expect(items.nth(0)).toContainText('2.3 MB');
    await expect(items.nth(1)).toContainText('비공개');

    const down = list.getByRole('button', { name: '2026년 사업 계획서.pdf 아래로' });
    await down.focus();
    await page.keyboard.press('Enter');

    await expect(items.nth(1)).toContainText('2026년 사업 계획서.pdf');
    await expect(down).toBeFocused();
    await expect(liveRegion(page)).toHaveText(/3개 중 2번째로 이동했습니다/);

    await list.getByRole('button', { name: '2026년 사업 계획서.pdf 제거' }).focus();
    await page.keyboard.press('Enter');

    await expect(items).toHaveCount(2);
    await expect(list.getByRole('button', { name: '예산표.xlsx 제거' })).toBeFocused();
    await expect(liveRegion(page)).toHaveText(/목록에서 제거했습니다\. 글을 저장하면 반영됩니다/);
  });
});
