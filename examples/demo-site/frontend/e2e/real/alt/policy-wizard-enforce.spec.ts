import { readFileSync } from 'node:fs';
import type { Page } from '@playwright/test';
import {
  ADMIN,
  editorArea,
  expect,
  h1,
  loginAsAdmin,
  main,
  menuLink,
  notices,
  reauthDialog,
  reauthenticate,
  test,
  unique,
} from '../helpers.ts';
import { draftByHelper } from '../policy-draft.ts';
import {
  confirmPolicy,
  discardLeftovers,
  enforce,
  koreanDate,
  openEnforce,
} from '../policy-enforce.ts';
import { HEIGHT_LIMIT, documentHeight } from '../screen-height-limit.ts';
import { unzip } from '../zip.ts';

/*
 * 초안 작성 도우미 세 가지(처리방침, 내부 관리계획, 아동용 안내)를 처음 단계부터 시행까지 실제 서버로 본다: 질문에 모두 답하고, 초안을
 * 만들고, 시행 화면에서 본문을 확인하고 시행한다. 테스트용 AI 업체의 정보 말고는 본문을 고쳐 적지 않으므로 도우미의 초안이 그대로 시행할 수 있는지가 드러난다.
 * 시행한 버전은 지울 수 없어 같은 DB로 나중에 도는 둘째 구성에 두고, 버전 번호를 정해 두지 않는다.
 */

/** 시행한 계획의 이행 점검: 하나만 그렇지 않다고 답해 저장하고, 조치 완료를 기록하고, 상세와 내보낸 파일에서 본다 */
async function reviewPlan(page: Page): Promise<void> {
  const summary = unique('이행 점검 종합 의견');
  const action = unique('접속기록 점검 순서 문서화');
  await (await menuLink(page, '정기 점검')).click();
  await main(page).getByRole('link', { name: '내부 관리계획 이행 점검' }).click();
  await main(page).getByRole('link', { name: '이행 점검 시작' }).click();
  await expect(h1(page, '내부 관리계획 이행 점검하기')).toBeVisible();
  const groups = main(page).locator('[data-kasl-plan-group]');
  await expect(groups).toHaveCount(5);
  const height = await documentHeight(page);
  expect.soft(height, `이행 점검 ${String(height)}px`).toBeLessThanOrEqual(HEIGHT_LIMIT.planReview);

  // 빈 채로 저장하면 서버에 보내지 않고 첫 묶음으로 간다
  await page.getByRole('button', { name: '이행 점검 답변 저장' }).click();
  await expect(groups.first().getByRole('radio').first()).toBeFocused();
  for (const group of await groups.all()) {
    await group.getByRole('radio', { name: '모두 그렇습니다' }).check();
    // 앞서 저장한 점검에서 조치하기로 한 것이 남아 있으면 어떻게 고쳤는지도 적는다
    for (const fixed of await group.getByRole('textbox', { name: /^어떻게 조치했나요/ }).all()) {
      await fixed.fill('E2E: 지난 점검에서 조치하기로 한 것을 고침');
    }
  }
  const access = page.getByRole('group', { name: '관리자 화면 접속과 접속기록', exact: true });
  await access.getByRole('radio', { name: '그렇지 않은 것이 있습니다' }).check();
  await access.getByRole('checkbox', { name: /^8호 / }).check();
  await access.getByRole('textbox', { name: /^무엇이 다른가요/ }).fill('E2E: 점검 순서가 없음');
  await access.getByRole('textbox', { name: /^어떻게 조치할까요/ }).fill(action);
  await access
    .getByLabel(/^언제까지 조치할까요/)
    .fill(await page.getByLabel('점검일').inputValue());
  await page.getByRole('textbox', { name: '종합 의견' }).fill(summary);
  await page.getByRole('button', { name: '이행 점검 답변 저장' }).click();
  // 저장하면 첫 화면으로 돌아가 결과를 알린다
  await expect(h1(page, '내부 관리계획 이행 점검')).toBeVisible();
  await expect(notices(page)).toContainText('내부 관리계획 이행 점검을 저장했습니다.');

  // 조치 완료를 덧붙인다: 고치거나 지우지 않고 기록이 쌓인다
  const done = unique('점검 순서를 문서로 만듦');
  const followUp = page.getByRole('region', { name: '지난 이행 점검에서 조치하기로 한 것' });
  await followUp.getByRole('button', { name: /^8호 .+: 조치 완료 기록$/ }).click();
  const record = page.getByRole('dialog', { name: '조치 완료 기록' });
  await record.getByRole('textbox', { name: /^한 일/ }).fill(done);
  await record.getByRole('button', { name: '조치 완료 기록' }).click();
  await expect(record).toBeHidden();
  await expect(followUp.getByRole('button', { name: /^8호 .+: 완료 취소$/ })).toBeVisible();

  const row = page
    .getByRole('table', { name: /지난 이행 점검 최근/ })
    .getByRole('row')
    .filter({ hasText: '미흡 1' })
    .first();
  await row.getByRole('link', { name: /이행 점검 자세히$/ }).click();
  await expect(h1(page, /이행 점검 기록/)).toBeVisible();
  const items = page.getByRole('table', { name: /항목별 결과/ });
  await expect(items.getByRole('row')).toHaveCount(19);
  await expect(items.getByRole('row').filter({ hasText: action })).toContainText('미흡');

  // 내보낸 이행 점검 파일에는 호마다 한 줄, 조치 기록은 따로 한 파일이다
  await (await menuLink(page, '정기 점검')).click();
  await main(page).getByRole('link', { name: '점검 기록 내보내기' }).click();
  await expect(h1(page, /점검 기록/)).toBeVisible();
  const download = page.waitForEvent('download');
  await page.getByRole('button', { name: '다운로드' }).click();
  const dialog = page.getByRole('dialog', { name: '다운로드' });
  await dialog.getByLabel('사유').fill('E2E: 이행 점검 기록 확인');
  await dialog.getByRole('button', { name: '다운로드' }).click();
  // 본인 확인은 시행할 때 방금 했으면 묻지 않는다
  await expect(
    reauthDialog(page).or(notices(page).getByText(/파일을 다운로드했습니다/)),
  ).toBeVisible();
  if (await reauthDialog(page).isVisible()) await reauthenticate(page);
  const file = await download;
  const saved = test.info().outputPath(file.suggestedFilename());
  await file.saveAs(saved);
  const entries = [...unzip(readFileSync(saved)).entries()];
  const text = (name: string) => entries.find(([each]) => each.endsWith(name))?.[1] ?? '';
  expect(text('plan-review-action.csv')).toContain(done);
  const lines = text('plan-review.csv')
    .split('\n')
    .filter((line) => line.includes(summary));
  expect(lines).toHaveLength(18);
  expect(lines.some((line) => line.includes('접속기록') && line.includes(action))).toBe(true);
}

test('처리방침 도우미: 처음부터 시행까지 가고, 시행한 뒤에 갱신 필요가 되지 않는다', async ({
  page,
  signedIn,
}) => {
  test.setTimeout(180_000);
  await loginAsAdmin(page, signedIn);

  await discardLeftovers(page, '/policy-documents', '개인정보 처리방침');
  await draftByHelper(page, '개인정보 처리방침');
  await expect(editorArea(page)).toContainText('관리적 조치: 접속기록과 접근 권한의 정기 점검');
  // 사이트 기능이 코드에 선언한 처리는 도우미가 묻지 않아도 처리 목적·항목 표의 행이 된다
  await expect(
    editorArea(page)
      .getByRole('row')
      .filter({ hasText: '동호회 게시판에 회원이 쓴 글의 게시와 관리' }),
  ).toContainText('제15조제1항제4호');
  // 내부 관리계획은 처리방침 뒤에 세우므로 처리방침에 세웠다고 적지 않는다
  await expect(editorArea(page)).not.toContainText('내부 관리계획 수립');
  const draftUrl = page.url();

  // 내부 관리계획의 생략 기록이 처리방침을 바꾸지 않는 것은 `PolicyFactsConfirmApiTest`가, 화면에서 기록하고 취소하는 것은
  // `launch-checklist.spec.ts`가 본다. 이 DB에는 앞선 테스트가 시행한 계획이 있을 수 있고, 그러면 생략을 기록하지 못한다
  await openEnforce(page, '개인정보 처리방침');
  const date = page.getByRole('textbox', { name: '시행일' });
  const early = (await date.inputValue()) !== koreanDate();
  await date.fill(koreanDate());
  // 필수 항목은 도우미가 만든 그대로거나 AI 업체의 정보만 적어 시스템이 모두 확인하고, 달라진 설정도 없어 따로 묻지 않는다
  expect(await confirmPolicy(page, early ? 'E2E: 도우미로 만든 초안 시행' : undefined)).toEqual([]);
  await enforce(page, '개인정보 처리방침');
  await page.goto(`${ADMIN}/policy-documents`);
  const list = main(page).locator('[data-kasl-policy-kind="PRIVACY_POLICY"]');
  await expect(list.getByRole('row').filter({ hasText: '시행 중' })).toHaveCount(1);
  await page.goto(draftUrl);
  await expect(main(page).getByText('시행 중', { exact: true }).first()).toBeVisible();
  await expect(main(page)).not.toContainText('갱신이 필요합니다');
  expect(await (await page.request.get('/privacy')).text()).not.toContain('내부 관리계획 수립');
});

test('내부 관리계획 도우미: 처음부터 시행까지 가고, 시행한 계획의 이행 점검을 다섯 묶음으로 답하면 18개 호의 기록이 남는다', async ({
  page,
  signedIn,
}) => {
  test.setTimeout(300_000);
  await loginAsAdmin(page, signedIn);
  await discardLeftovers(page, '/internal-plan-documents', '내부 관리계획');
  await draftByHelper(page, '내부 관리계획');
  await openEnforce(page, '내부 관리계획');
  expect(await confirmPolicy(page)).toEqual([]);
  await page.getByRole('textbox', { name: '승인자 이름' }).fill('김하늘');
  await page.getByRole('textbox', { name: '승인자 직위' }).fill('대표');
  await page.getByRole('textbox', { name: '승인일' }).fill(koreanDate());
  await enforce(page, '내부 관리계획');
  // 최고관리자는 관리 화면의 링크로 읽기 화면을 연다
  await page.goto(`${ADMIN}/internal-plan-documents`);
  await main(page).getByRole('link', { name: '시행 중인 버전 읽기' }).click();
  await expect(page).toHaveURL(/\/internal-plan$/);
  await expect(h1(page, /^내부 관리계획$/)).toBeVisible();
  await expect(main(page)).toContainText('18. ');
  await reviewPlan(page);
});

test('아동용 안내 도우미: 처음부터 시행까지 가고, 방문자가 쉬운 말 안내를 본다', async ({
  page,
  signedIn,
}) => {
  test.setTimeout(120_000);
  await loginAsAdmin(page, signedIn);
  await discardLeftovers(page, '/policy-documents', '아동용 개인정보 안내');
  await draftByHelper(page, '아동용 개인정보 안내');
  await openEnforce(page, '아동용 개인정보 안내');
  await confirmPolicy(page);
  await enforce(page, '아동용 개인정보 안내');
  await page.goto('/privacy/children');
  await expect(main(page)).toContainText('내 정보는 무엇에 이용되나요?');
  await expect(main(page)).toContainText('나는 어떤 권리가 있나요?');
});
