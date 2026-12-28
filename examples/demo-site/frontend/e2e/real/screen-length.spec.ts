import { ADMIN, expect, h1, loginAsAdmin, main, test } from './helpers.ts';
import { HEIGHT_LIMIT, documentHeight } from './screen-height-limit.ts';

/*
 * 화면 높이 한도: 길어지기 쉬운 관리자 화면(처리방침과 내부 관리계획의 목록, 초안 작성 도우미,
 * 대시보드)이 1280×800에서 정한 길이를 넘지 않는지 본다. 설명·안내를 더해 화면이 길어지면 여기서 드러난다.
 * 늘려야 하면 접을 수 있는 것을 먼저 접고, 그래도 필요하면 까닭과 함께 한도를 고친다.
 */

test.use({ viewport: { width: 1280, height: 800 } });

test('처리방침과 내부 관리계획의 목록, 도우미, 대시보드가 화면 높이 한도 안이고 따라가기 막대가 붙어도 넘지 않는다', async ({
  page,
  signedIn,
}) => {
  await loginAsAdmin(page, signedIn);

  // 첫 처리방침은 setup이 시행했다: 첫 작성 순서와 버튼 설명은 접혀 있다
  await page.goto(`${ADMIN}/policy-documents`);
  await expect(h1(page, /^개인정보 처리방침$/)).toBeVisible();
  await expect(main(page).locator('[data-kasl-policy-guide-folded]')).toBeVisible();
  const list = await documentHeight(page);

  // 내부 관리계획의 목록은 메뉴가 따로다. 생략할 수 있는 곳의 안내가 함께 보인다
  await page.goto(`${ADMIN}/internal-plan-documents`);
  await expect(h1(page, /^내부 관리계획$/)).toBeVisible();
  await expect(
    main(page).getByRole('region', { name: '내부 관리계획을 생략할 수 있는 곳' }),
  ).toBeVisible();
  const planList = await documentHeight(page);

  // 사이트 공개 준비: 대시보드의 길이와, 준비 목록에서 들어간 화면 위에 붙는 따라가기 막대의 길이를 잰다. 막대는 따라가는 동안
  // 모든 화면에 붙으므로(처리방침 목록 → 도우미 → 편집, 닫을 때까지) 아래의 모든 화면이 막대를 더해도 한도 안이어야 한다
  await page.goto(`${ADMIN}/`);
  await expect(h1(page, '대시보드')).toBeVisible();
  const launch = page.getByRole('region', { name: '사이트 공개 준비' });
  await expect(launch.getByRole('listitem').first()).toBeVisible();
  const dashboard = await documentHeight(page);
  const checklist = (await (
    await page.request.get('/api/admin/dashboard/launch-checklist')
  ).json()) as {
    steps: { label: string; state: string; link: string | null; deferred: object | null }[];
  };
  const open = checklist.steps.find(
    (step) => step.state !== 'DONE' && step.link !== null && step.deferred === null,
  );
  expect(open, '따라갈 수 있는 단계').toBeDefined();
  await launch.getByRole('link', { name: `${open?.label ?? ''} 하러 가기` }).click();
  const trail = page.getByRole('region', { name: '사이트 공개 준비 따라가기' });
  await expect(trail).toBeVisible();
  await page.goto(`${ADMIN}/policy-documents`);
  await expect(h1(page, /^개인정보 처리방침$/)).toBeVisible();
  await expect(trail).toHaveAttribute('data-kasl-launch-trail', 'following');
  const listWithTrail = await documentHeight(page);
  const trailCost = listWithTrail - list;
  await trail.getByRole('button', { name: '이 안내 닫기' }).click();
  await expect(trail).toHaveCount(0);

  // 처리방침 도우미도 단계가 있으면 단계마다 재고 가장 긴 단계를 본다
  await page.goto(`${ADMIN}/policy-documents/questions?kind=PRIVACY_POLICY`);
  await expect(h1(page, '개인정보 처리방침 초안 작성 도우미')).toBeVisible();
  await expect(page.getByRole('button', { name: '임시 저장' })).toBeVisible();
  const privacySteps: number[] = [await documentHeight(page)];
  const privacyStepCount = await main(page).locator('[data-kasl-policy-step]').count();
  if (privacyStepCount > 0) {
    const total = Number(
      /\/\s*(\d+)/u.exec(
        (await main(page).locator('[data-kasl-policy-step]').textContent()) ?? '',
      )?.[1] ?? '1',
    );
    for (let step = 2; step <= total; step++) {
      await page.getByRole('button', { name: '다음 단계' }).click();
      await expect(main(page).locator(`[data-kasl-policy-step="${String(step)}"]`)).toBeFocused();
      privacySteps.push(await documentHeight(page));
    }
  }
  const privacy = Math.max(...privacySteps);

  // 내부 관리계획 도우미는 한 화면이다. 가장 긴 정당한 상태(보호책임자를 지정하고 서버를 기관 안에 두며 운영을 맡김)를 잰다. 저장하지
  // 않는다(같은 DB를 쓰는 다른 테스트의 상태를 바꾸지 않는다). 다른 화면으로 가지 않고 끝낸다(저장하지 않은 변경의 확인 창)
  await page.goto(`${ADMIN}/internal-plan-documents/questions`);
  await expect(h1(page, '내부 관리계획 초안 작성 도우미')).toBeVisible();
  await expect(page.getByRole('button', { name: '임시 저장' })).toBeVisible();
  await page.waitForLoadState('networkidle');
  const empty = await documentHeight(page);
  const planQuestion = (id: string) => main(page).locator(`[data-kasl-policy-question="${id}"]`);
  await planQuestion('plan-solo').getByRole('radio').last().check();
  await planQuestion('plan-agency').getByRole('radio', { name: '맡겼습니다' }).check();
  await planQuestion('plan-2').getByRole('radio', { name: '임원', exact: true }).check();
  await planQuestion('plan-11').getByRole('radio').last().check();
  await expect(planQuestion('plan-2').getByRole('region', { name: /^미리 보기: / })).toContainText(
    '6개월 안에 개인정보보호위원회에 신고한다',
  );
  const answered = await documentHeight(page);
  const helper = Math.max(empty, answered);

  test.info().annotations.push({
    type: 'screen-length',
    description: `대시보드 ${String(dashboard)}, 따라가기 막대 ${String(trailCost)}, 처리방침 목록 ${String(list)}, 내부 관리계획 목록 ${String(planList)}, 도우미 ${String(empty)}·${String(answered)}(끝은 가장 긴 상태), 처리방침 도우미 ${privacySteps.join('·')}`,
  });
  expect.soft(list, `처리방침 목록 ${String(list)}px`).toBeLessThanOrEqual(HEIGHT_LIMIT.policyList);
  expect
    .soft(planList + trailCost, `막대가 붙은 내부 관리계획 목록 ${String(planList)}px`)
    .toBeLessThanOrEqual(HEIGHT_LIMIT.policyList);
  expect
    .soft(helper, `내부 관리계획 도우미 ${String(empty)}·${String(answered)}px(끝은 가장 긴 상태)`)
    .toBeLessThanOrEqual(HEIGHT_LIMIT.internalPlanHelper);
  expect
    .soft(privacy, `처리방침 도우미 단계별 ${privacySteps.join('·')}px`)
    .toBeLessThanOrEqual(HEIGHT_LIMIT.privacyHelper);
  expect
    .soft(dashboard, `대시보드 ${String(dashboard)}px`)
    .toBeLessThanOrEqual(HEIGHT_LIMIT.dashboard);
  // 따라가기 막대가 붙어도 한도 안이다(막대는 한 줄로 그린다)
  expect
    .soft(listWithTrail, `막대가 붙은 처리방침 목록 ${String(listWithTrail)}px`)
    .toBeLessThanOrEqual(HEIGHT_LIMIT.policyList);
  expect
    .soft(helper + trailCost, `막대(${String(trailCost)}px)가 붙은 내부 관리계획 도우미`)
    .toBeLessThanOrEqual(HEIGHT_LIMIT.internalPlanHelper);
  expect
    .soft(
      privacy + trailCost,
      `막대(${String(trailCost)}px)가 붙은 처리방침 도우미(단계별 ${privacySteps.join('·')})`,
    )
    .toBeLessThanOrEqual(HEIGHT_LIMIT.privacyHelper);
});
