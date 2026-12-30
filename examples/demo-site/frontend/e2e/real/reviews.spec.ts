import { readFileSync } from 'node:fs';
import type { Page } from '@playwright/test';
import { inviteAdmin } from './admin-helpers.ts';
import {
  ADMIN,
  actionStatus,
  expect,
  h1,
  loginAsAdmin,
  main,
  notices,
  reauthenticate,
  test,
  unique,
  menuLink,
} from './helpers.ts';
import { unzip } from './zip.ts';

/*
 * 정기 점검을 실제 서버로 끝까지 본다:
 * 정기 권한 점검의 저장(계정마다 결정, 중지는 그 자리에서 적용), 장기 미사용 계정, 점검 기록 내보내기(zip의 내용).
 * 내부 관리계획 이행 점검은 시행 중인 계획이 있어야 하므로 계획을 시행하는 둘째 구성의 `alt/policy-wizard-enforce.spec.ts`가 본다.
 */

const decision = (page: Page, name: string) =>
  page.getByRole('group', { name: `${name} 계정의 결정` });

test('정기 권한 점검: 모든 계정의 결정을 저장하면 중지한 계정의 세션이 끝나고, 내보낸 zip에 기록이 있다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(180_000);
  await loginAsAdmin(page, signedIn);
  const target = await inviteAdmin(page, browser, 'review');
  const opinion = unique('권한 점검 의견');

  await (await menuLink(page, '정기 점검')).click();
  // 재인증은 방금 계정을 만들 때 했다(재인증한 지 얼마 안 됐으면 다시 묻지 않는다)
  await main(page).getByRole('link', { name: '정기 권한 점검' }).click();
  await expect(h1(page, '정기 권한 점검')).toBeVisible();

  // 결정이 빠진 채 저장하면 서버에 보내지 않고 빠진 계정을 알린다
  const groups = page.getByRole('group', { name: /계정의 결정$/ });
  await expect(decision(page, target.displayName)).toBeVisible();
  const total = await groups.count();
  await page.getByRole('button', { name: '점검 저장' }).click();
  await expect(page.getByText('유지, 권한 변경, 정지 가운데 하나를 선택해 주세요.')).toHaveCount(
    total,
  );

  // 방금 만든 계정은 중지, 나머지는 유지
  for (let index = 0; index < total; index += 1) {
    const group = groups.nth(index);
    const mine = (await group.getAttribute('aria-label')) ?? (await group.innerText());
    const suspend = mine.includes(target.displayName);
    await group.getByRole('radio', { name: suspend ? '정지' : '유지' }).check();
    await group
      .getByRole('textbox', { name: '사유 (필수)' })
      .fill(suspend ? 'E2E: 시험 계정 정리' : 'E2E: 업무 계속');
  }
  await page.getByRole('textbox', { name: /의견/ }).fill(opinion);
  await page.getByRole('button', { name: '점검 저장' }).click();
  await expect(notices(page)).toContainText(
    `정기 권한 점검을 저장했습니다. 유지 ${String(total - 1)}개, 권한 변경 0개, 정지 1개.`,
  );
  const done = page.getByRole('table', { name: /저장한 계정별 결정/ });
  await expect(done.getByRole('row').filter({ hasText: target.displayName })).toContainText('정지');

  // 중지가 그 자리에서 적용됐다: 그 계정의 세션이 끝났다
  expect((await target.page.request.get('/api/admin/auth/me')).status()).toBe(401);
  await target.context.close();

  // 점검 기록 내보내기: 사유를 적고 zip을 받는다. 방금 저장한 점검이 CSV에 있다
  await (await menuLink(page, '정기 점검')).click();
  await main(page).getByRole('link', { name: '점검 기록 내보내기' }).click();
  await expect(h1(page, /점검 기록/)).toBeVisible();
  const download = page.waitForEvent('download');
  await page.getByRole('button', { name: '다운로드' }).click();
  const dialog = page.getByRole('dialog', { name: '다운로드' });
  await dialog.getByLabel('사유').fill('E2E: 점검 기록 확인');
  await dialog.getByRole('button', { name: '다운로드' }).click();
  const file = await download;
  expect(file.suggestedFilename()).toMatch(/^review-records-\d{4}-\d\d-\d\d_\d{4}-\d\d-\d\d\.zip$/);
  await expect(notices(page)).toContainText(`${file.suggestedFilename()} 파일을 다운로드했습니다.`);
  // 브라우저가 컨테이너에 있어 file.path()는 쓸 수 없다: 이 PC로 받아 읽는다
  const saved = test.info().outputPath(file.suggestedFilename());
  await file.saveAs(saved);
  const entries = unzip(readFileSync(saved));
  const names = [...entries.keys()];
  expect(names.every((name) => name.endsWith('.csv'))).toBe(true);
  expect(names.length).toBeGreaterThanOrEqual(5);
  const all = [...entries.values()].join('\n');
  expect(all).toContain(opinion);
  expect(all).toContain(`${target.displayName},콘텐츠 담당자,정지,,E2E: 시험 계정 정리`);
});

test('장기 미사용 계정: 실제 서버의 기준과 목록이 열린다(방금 만든 계정은 대상이 아니다)', async ({
  page,
  signedIn,
}) => {
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '정기 점검')).click();
  await main(page).getByRole('link', { name: '장기 미사용 계정' }).click();
  await reauthenticate(page);
  await expect(h1(page, '장기 미사용 계정')).toBeVisible();

  // 새로 만든 DB에는 오래 사용하지 않은 계정이 없다. 대상이 아닌 계정을 유지로 남기려 하면 서버가 거부한다(409)
  await expect(page.getByText('안내할 계정이 없습니다')).toBeVisible();
  const token = (await page.request.get('/api/public/csrf-token')).headers()['x-xsrf-token'] ?? '';
  const me = (await (await page.request.get('/api/admin/auth/me')).json()) as { id: number };
  const refused = await page.request.post(
    `/api/admin/reviews/dormant-accounts/${String(me.id)}/keep`,
    { data: { reason: 'E2E: 대상이 아닌 계정' }, headers: { 'X-XSRF-TOKEN': token } },
  );
  expect(refused.status()).toBe(409);
});

test('내부 관리계획 이행 점검: 시행 중인 내부 관리계획이 없으면 답을 묻지 않고 할 일을 안내한다', async ({
  page,
  signedIn,
}) => {
  await loginAsAdmin(page, signedIn);
  await page.goto(`${ADMIN}/reviews/plan`);
  await expect(h1(page, '내부 관리계획 이행 점검')).toBeVisible();
  // 같은 DB를 쓰는 사이트 공개 준비 테스트가 잠시 생략한 것으로 기록해 두었을 수 있다
  await expect(
    main(page).getByText(
      /시행 중인 내부 관리계획이 없습니다|내부 관리계획을 생략해 이행 점검은 하지 않습니다/,
    ),
  ).toBeVisible();
  await expect(page.getByRole('link', { name: '이행 점검 시작' })).toHaveCount(0);
});

test('개인정보 이용·제공 내역 통지: 이 사이트의 운영 주체가 대상인지 답하면 저장하고, 올해의 답을 보여 준다', async ({
  page,
  signedIn,
}) => {
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '개인정보 이용·제공 내역 통지')).click();
  await expect(h1(page, '개인정보 이용·제공 내역 통지')).toBeVisible();
  await main(page).getByRole('radio', { name: '아닙니다' }).check();
  await main(page)
    .getByRole('button', { name: /^\d{4}년의 답변 저장$/ })
    .click();
  await expect(actionStatus(page, /\d{4}년의 답변을 저장했습니다\./)).toBeVisible();
  await expect(main(page)).toContainText(/\d{4}년의 답변은 "아닙니다"입니다/);
});
