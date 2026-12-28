import { expect, firstAdminSetup, loginAsAdmin, test } from '@isaacwell/kasl/testing/e2e-real';

// 설정 링크로 첫 관리자의 패스키를 등록한다. 다른 테스트는 그 패스키로 실제 로그인 절차를 거친다(인증을 우회하지 않는다)
firstAdminSetup();

interface LaunchChecklist {
  total: number;
  done: number;
  steps: { code: string; label: string; link: string | null }[];
  next: string | null;
}

// 첫 관리자는 대시보드의 "사이트 공개 준비" 목록을 따라 사이트를 준비한다. 단계의 수와 다음 단계는 서버가 사이트의 설정과 실제 상태로
// 정하므로, 화면의 진행 글을 API의 답과 비교한다. 다음 단계로 들어가면 화면 위에 따라가기 막대가 붙는지도 본다(아무것도 바꾸지 않는다)
test('첫 관리자의 대시보드에 사이트 공개 준비 목록이 있고, 다음 단계로 들어가면 따라가기 막대가 붙는다', async ({
  page,
  signedIn,
}) => {
  await loginAsAdmin(page, signedIn);
  const response = await page.request.get('/api/admin/dashboard/launch-checklist');
  expect(response.status()).toBe(200);
  const list = (await response.json()) as LaunchChecklist;
  const launch = page.getByRole('region', { name: '사이트 공개 준비' });
  await expect(launch.locator('[data-kasl-launch-progress]')).toContainText(
    `${String(list.total)}단계 가운데 ${String(list.done)}단계 완료`,
  );
  const next = list.steps.find((step) => step.code === list.next && step.link !== null);
  if (next === undefined) {
    test.skip(true, '화면에서 할 다음 단계가 없습니다');
    return;
  }
  const current = launch.locator(`[data-kasl-launch-step="${next.code}"]`);
  await expect(current).toHaveAttribute('aria-current', 'step');
  await current.getByRole('link', { name: `${next.label} 하러 가기` }).click();
  const trail = page.getByRole('region', { name: '사이트 공개 준비 따라가기' });
  await expect(trail).toContainText(`지금 하는 일: ${next.label}`);
  await trail.getByRole('button', { name: '이 안내 닫기' }).click();
  await expect(trail).toHaveCount(0);
});
