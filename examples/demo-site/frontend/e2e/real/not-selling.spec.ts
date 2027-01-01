import { ADMIN, expect, h1, loginAsAdmin, main, menuLink, test } from './helpers.ts';

/*
 * 데모의 기본값은 물건이나 유료 서비스를 판매하지 않는 사이트다. 판매하는 사이트에만 있는 화면과 표시가 하나도 없는지 본다.
 * 판매하는 사이트는 넷째 구성에서 본다(`selling/selling.spec.ts`).
 */
test('판매하지 않는 사이트에는 사업자 정보의 표시와 메뉴, 공개 준비 단계가 없다', async ({
  page,
  signedIn,
}) => {
  await page.goto('/');
  const footer = page.getByRole('contentinfo');
  await expect(footer).toBeVisible();
  await expect(footer.locator('[data-kasl-business-info]')).toBeEmpty();
  expect((await page.request.get('/api/public/business-info')).status()).toBe(404);

  await loginAsAdmin(page, signedIn);
  await menuLink(page, '운영 주체의 법적 성격');
  for (const name of ['사업자 정보', '분리 보관한 거래 기록']) {
    await expect(page.getByRole('link', { name, exact: true })).toHaveCount(0);
  }
  const response = await page.request.get('/api/admin/dashboard/launch-checklist');
  const { steps } = (await response.json()) as { steps: { code: string }[] };
  expect(steps.map((step) => step.code)).not.toContain('business-info');
  await page.goto(`${ADMIN}/business-info`);
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  await expect(h1(page, '사업자 정보')).toHaveCount(0);
  await expect(main(page)).not.toContainText('통신판매업');
});
