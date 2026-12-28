import {
  ADMIN,
  editorArea,
  expect,
  fillVisibleFields,
  h1,
  loginAsAdmin,
  main,
  notices,
  reauthenticate,
  test,
} from './helpers.ts';
import { openEnforce } from './policy-enforce.ts';
import { HEIGHT_LIMIT, documentHeight } from './screen-height-limit.ts';

/*
 * 내부 관리계획 초안 작성 도우미: 기관에 관한 다섯 질문과 처리방침과 함께 쓰는 질문을 한 화면에서 묻고, 답할 때마다 서버가 만든 문장을
 * 미리보기로 보인다. 저장하지 않는다(같은 DB를 쓰는 다른 테스트의 상태를 바꾸지 않는다).
 */
test('내부 관리계획 도우미는 한 화면에서 묻고, 고른 답이 미리보기의 문장이 되며, 하기로 하는 일을 목록으로 보인다', async ({
  page,
  signedIn,
}) => {
  await loginAsAdmin(page, signedIn);
  await page.goto(`${ADMIN}/internal-plan-documents/questions`);
  await expect(h1(page, '내부 관리계획 초안 작성 도우미')).toBeVisible();
  await expect(page.getByRole('button', { name: '다음 단계' })).toHaveCount(0);
  const questions = main(page).locator('[data-kasl-policy-question]');
  await expect(questions.first()).toBeVisible();
  const ids = await questions.evaluateAll((elements) =>
    elements.map((element) => element.getAttribute('data-kasl-policy-question')),
  );
  expect(ids.slice(0, 2)).toEqual(['plan-solo', 'plan-agency']);
  expect(ids).toContain('plan-2');
  expect(ids).toContain('plan-11');

  // 2호: 고른 지정 근거가 미리보기의 문장이 된다
  const plan2 = main(page).locator('[data-kasl-policy-question="plan-2"]');
  const preview2 = plan2.getByRole('region', { name: /^미리 보기: / });
  await plan2.getByRole('radio', { name: /^대표자 \(보호책임자로 지정했습니다\)/ }).check();
  await expect(preview2).toContainText('제32조제2항제2호가목');
  await plan2.getByRole('radio', { name: /^대표자 \(소상공인이라/ }).check();
  await expect(preview2).toContainText('제31조제1항 단서');

  // 11호: 서버가 기관 안에 있으면 출입통제의 문장과 하기로 하는 일이 더해진다
  const duties = page.getByRole('region', {
    name: '이 계획을 시행하면 기관이 하기로 하는 일',
  });
  const ownRoom = duties.getByRole('listitem').filter({ hasText: '서버가 있는 방을 잠그고' });
  const plan11 = main(page).locator('[data-kasl-policy-question="plan-11"]');
  await plan11.getByRole('radio', { name: '클라우드나 데이터센터 업체의 시설' }).check();
  await expect(ownRoom).toHaveCount(0);
  await plan11.getByRole('radio', { name: '우리 건물 안(전산실 등)' }).check();
  await expect(ownRoom).toHaveCount(1);
  await expect(plan11.getByRole('region', { name: /^미리 보기: / })).toContainText('출입');

  // 시스템이 아는 값은 묻지 않고 접어서 보인다
  await main(page).getByText('이미 정한 항목 보기').click();
  await expect(page.getByRole('heading', { name: '관리자 계정과 접속' })).toBeVisible();
});

/*
 * 도우미의 끝까지: 보이는 칸을 모두 채워(라디오는 첫 선택지) [저장하고 초안 만들기]를 누르면, 초안에
 * 작성할 자리가 하나도 남지 않고(보호책임자의 성명·직위·전화번호는 setup이 사이트 설정에 적었다) 시행 화면이 필수 항목 18개 호를 모두 확인해 따로 묻는 것이 없다. 같은 DB를 다른 테스트와 세 엔진이 함께 쓰므로 시행하지 않고, 끝에 초안을 지우고
 * 이 테스트가 답한 질문의 답을 지운다(문서 전체의 내용은 서버의 골든 테스트 `PolicyDraftGoldenTest`가 본다).
 */
test('모든 칸을 채워 저장하고 초안을 만들면 작성할 자리가 남지 않는다', async ({
  page,
  signedIn,
}) => {
  test.slow();
  await loginAsAdmin(page, signedIn);
  // 이 테스트 앞에 답이 있던 질문(첫 처리방침 시행 때 답한 수탁자 등)은 끝에 지우지 않는다
  const before = (await (
    await page.request.get('/api/admin/policy-questions?kind=INTERNAL_PLAN')
  ).json()) as { questions: { id: string; state: string }[] };
  const answeredBefore = new Set(
    before.questions.filter((question) => question.state !== 'unanswered').map((q) => q.id),
  );

  await page.goto(`${ADMIN}/internal-plan-documents`);
  await expect(h1(page, /^내부 관리계획$/)).toBeVisible();
  await page.getByRole('link', { name: '내부 관리계획: 초안 작성 도우미로 시작' }).click();
  await expect(h1(page, '내부 관리계획 초안 작성 도우미')).toBeVisible();
  await expect(main(page).locator('[data-kasl-policy-question]').first()).toBeVisible();
  await fillVisibleFields(page);
  await page.getByRole('button', { name: '저장하고 초안 만들기' }).click();
  await expect(h1(page, /^내부 관리계획 버전 \d+$/)).toBeVisible();
  await expect(editorArea(page)).toContainText('개인정보 보호책임자');
  // 도우미가 묻지 않는 보호책임자의 값도 사이트 설정에 적어야 초안이 만들어지므로 작성할 자리가 남지 않는다
  await expect(editorArea(page)).toContainText('김하늘');
  const remaining = (await editorArea(page).innerText()).match(/\[작성 필요: [^\]]*\]/gu) ?? [];
  expect(remaining).toEqual([]);
  // 도우미가 만든 그대로이므로 시스템이 18개 호를 모두 확인하고 관리자에게 따로 묻지 않는다
  await openEnforce(page, '내부 관리계획');
  await expect(main(page)).toContainText(
    '시스템이 필수 항목 18개가 본문에 있는지 모두 확인했습니다.',
  );
  await expect(main(page).locator('[data-kasl-policy-question]')).toHaveCount(0);
  // 문서가 가장 긴 내부 관리계획도 본문과 항목별 결과가 화면 길이를 늘리지 않는다
  await page.setViewportSize({ width: 1280, height: 800 });
  const height = await documentHeight(page);
  test
    .info()
    .annotations.push({ type: 'screen-length', description: `시행 화면 ${String(height)}` });
  expect(height).toBeLessThanOrEqual(HEIGHT_LIMIT.policyEnforce);
  await main(page).getByRole('link', { name: '초안 수정', exact: true }).click();

  // 뒷정리: 초안을 지우고, 이 테스트가 답한 질문의 답을 지운다
  await page.getByRole('button', { name: '초안 삭제' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: '초안 삭제' }).click();
  // 초안 삭제는 본인 확인을 다시 받는다
  await reauthenticate(page);
  await expect(notices(page)).toContainText('초안을 삭제했습니다');
  await page.goto(`${ADMIN}/internal-plan-documents/questions`);
  await expect(h1(page, '내부 관리계획 초안 작성 도우미')).toBeVisible();
  await expect(main(page).locator('[data-kasl-policy-question]').first()).toBeVisible();
  for (const question of await main(page).locator('[data-kasl-policy-question]').all()) {
    const id = (await question.getAttribute('data-kasl-policy-question')) ?? '';
    if (answeredBefore.has(id)) continue;
    const clear = question.getByRole('button', { name: /: 답 삭제$/ });
    if ((await clear.count()) > 0) {
      await clear.click();
      // 지운 답은 그 자리에서 비고 [답 삭제]가 없어진다(클릭이 사라졌으면 여기서 드러난다)
      await expect(clear).toHaveCount(0);
    }
  }
  await page.getByRole('button', { name: '임시 저장' }).click();
  await expect(main(page)).toContainText('답을 저장했습니다');
  const after = (await (
    await page.request.get('/api/admin/policy-questions?kind=INTERNAL_PLAN')
  ).json()) as { questions: { id: string; state: string }[] };
  expect(
    after.questions
      .filter((question) => question.state !== 'unanswered')
      .map((question) => question.id)
      .sort(),
  ).toEqual([...answeredBefore].sort());
});
