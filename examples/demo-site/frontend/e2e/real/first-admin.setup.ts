import { readFileSync, writeFileSync } from 'node:fs';
import {
  ADMIN,
  ADMIN_USERNAME,
  FIRST_DAY_DASHBOARD_FILE,
  type FirstDayDashboard,
  SAVED_AT,
  SETUP_LINK_FILE,
  actionStatus,
  editorArea,
  expect,
  fillVisibleFields,
  h1,
  hasPasskey,
  loginAsAdmin,
  main,
  notices,
  reauthenticate,
  savePasskeys,
  test,
  toolbar,
  unique,
} from './helpers.ts';
import { documentHeight } from './screen-height-limit.ts';
import {
  confirmPolicy,
  discardLeftovers,
  enforce,
  koreanDate,
  openEnforce,
} from './policy-enforce.ts';
import { TERMS_TEXT, draftTerms, enforceTerms } from './terms-helpers.ts';

/**
 * 첫 관리자 만들기.
 *
 * 앱이 처음 뜰 때 `kasl.admin.bootstrap-username`의 최고관리자를 설정 대기 상태로 만들고, 서버 명령 `issue-reset-link`가
 * 설정 링크를 발급한다(`./kasl-repo test e2e demo`가 파일로 넘겨준다). 여기서는 그 링크를 브라우저로 열어 가상 인증기로 패스키를
 * 등록하고, 등록한 패스키(테스트용 키)를 다른 테스트가 로그인에 쓰게 저장해 둔다.
 *
 * 같은 서버에서 다음 구성(점검 구성, 둘째 구성)을 돌릴 때는 이미 등록했으므로 건너뛴다.
 */
test('설정 링크로 첫 관리자의 패스키를 등록하고 로그인한다', async ({ page, context }) => {
  test.skip(hasPasskey(ADMIN_USERNAME), '첫 관리자의 패스키를 이미 등록했습니다');
  const link = readFileSync(SETUP_LINK_FILE, 'utf8').trim();
  await context.credentials.install();

  await page.goto(link).catch(async (error: unknown) => {
    // 첫 탐색: macOS podman machine은 다른 컨테이너가 뜰 때 포트 전달을 바꿔 ERR_NETWORK_CHANGED가 난다(토큰은 # 뒤라 아직 안 쓰였다)
    if (!(error instanceof Error) || !error.message.includes('ERR_NETWORK_CHANGED')) throw error;
    await page.goto(link);
  });
  // 첫 관리자의 첫 설정은 초대·재설정과 다른 문구다
  await expect(h1(page, '사이트 첫 설정')).toBeVisible();
  await expect(page.getByRole('main')).toContainText(
    '이 사이트를 관리할 첫 관리자 계정을 만듭니다',
  );
  // 토큰은 주소에서 바로 지워진다
  await expect(page).toHaveURL(`${ADMIN}/setup`);
  await expect(page.getByRole('main')).toContainText(ADMIN_USERNAME);

  await page.getByLabel('패스키 이름').fill('E2E 가상 인증기');
  // 첫 관리자는 이메일이 없어 여기서 함께 받는다
  await page.getByRole('textbox', { name: /^이메일/ }).fill('owner@example.org');
  await page.getByRole('button', { name: '패스키 등록' }).click();

  await expect(page.getByRole('heading', { name: '패스키를 등록했습니다' })).toBeFocused();
  // 복구 코드 10개가 이 화면에서 한 번만 보인다
  await expect(
    page.getByRole('region', { name: '복구 코드를 지금 보관하세요' }).getByRole('listitem'),
  ).toHaveCount(10);
  await savePasskeys(context, ADMIN_USERNAME);

  // 설정은 로그인이 아니다. 로그인 화면에서 방금 등록한 패스키로 로그인한다
  await page.getByRole('checkbox', { name: '복구 코드를 보관했습니다' }).check();
  await page.getByRole('button', { name: '로그인 화면으로' }).click();
  await page.getByRole('button', { name: '패스키로 로그인' }).click();
  await expect(h1(page, '대시보드')).toBeVisible();
  await savePasskeys(context, ADMIN_USERNAME);

  // 같은 링크는 다시 쓸 수 없다
  await page.goto(link);
  await expect(page.getByRole('main')).toContainText('사용할 수 없는 링크');
});

/**
 * 첫 처리방침 시행. 처리방침을 시행하기 전에는 회원 가입과 개인정보를 받는 공개 폼을 받지 않으므로(서버가 거부하고 화면은
 * "준비 중"을 보인다), 가입·문의를 쓰는 다른 테스트보다 먼저 그 안내를 보고 화면으로 첫 처리방침을 시행한다.
 * 본문의 제목 둘("처리 목적", "보유 기간")은 공개 화면의 자동 목차를 보는 테스트(`admin-ops.spec.ts`)가 쓴다.
 *
 * 같은 서버에서 다음 구성(점검 구성 등)을 돌릴 때는 이미 시행했으므로 건너뛴다.
 */
test('처리방침을 시행하기 전에는 가입·문의를 받지 않고, 화면으로 첫 처리방침을 시행하면 문의를 받는다', async ({
  page,
  signedIn,
}) => {
  const policy = await page.request.get('/api/public/privacy-policy');
  // 시행 전에만 404다. 다음 구성에서는 이미 시행했거나(200) 점검 중(503)이다
  if (policy.status() !== 404) {
    // 첫날 대시보드를 잴 수 없다: 앞 실행이 남긴 값을 이번 값으로 읽지 않게 까닭을 적어 둔다
    const skipped: FirstDayDashboard = { skipped: '처리방침을 이미 시행한 서버' };
    writeFileSync(FIRST_DAY_DASHBOARD_FILE, JSON.stringify(skipped));
  }
  test.skip(policy.status() !== 404, '처리방침을 이미 시행했습니다');
  const pending = main(page).locator('[data-kasl-privacy-pending]');
  const signupPending = main(page).locator('[data-kasl-signup-pending]');

  // 방문자: 문의 양식과 가입 양식 대신 "준비 중" 안내를 본다. API도 거부한다(화면만 막지 않는다)
  await page.goto('/contact');
  await expect(pending).toHaveText(/지금은 이 양식을 받지 않습니다/);
  await expect(main(page).getByRole('button', { name: '보내기' })).toHaveCount(0);
  await page.goto('/member/signup');
  await expect(h1(page, '회원 가입')).toBeVisible();
  await expect(signupPending).toHaveText(/^가입을 준비하고 있습니다/);
  const options = (await (await page.request.get('/api/member/auth/signup-options')).json()) as {
    privacyPolicyPending: boolean;
    termsPending: boolean;
  };
  expect(options.privacyPolicyPending).toBe(true);
  expect(options.termsPending).toBe(true);

  // 관리자: 대시보드의 "사이트 공개 준비" 목록이 처리방침 시행 단계를 끝내지 않은 것으로 보이고 그 이유로 받지 않는다는 것을 알린다.
  // 공개 준비 단계가 맡은 알림은 점검 알림(review-alerts)이 아니라 이 목록에 있다(화면이 받는 응답으로 본다)
  await loginAsAdmin(page, signedIn);
  const checklist = (await (
    await page.request.get('/api/admin/dashboard/launch-checklist')
  ).json()) as { steps: { code: string; label: string; state: string; reason: string }[] };
  const effect = checklist.steps.find((step) => step.code === 'privacy-policy-effect');
  expect(effect?.state).toBe('OPEN');
  expect(effect?.reason).toContain(
    '처리방침을 시행해야 회원 가입, 문의 같은 개인정보를 받는 양식과 비회원 댓글, 방문자 AI의 질문을 받습니다',
  );

  // 진짜 첫날(준비 단계가 하나도 끝나지 않은 날)의 대시보드 길이를 잰다. 단언은 `launch-checklist.spec.ts`가 한다: setup이 실패하면 그
  // 엔진의 E2E가 모두 건너뛰어지므로 여기서는 재기만 한다. setup은 늘 Chromium이다 (`screen-height-limit.ts`)
  await page.setViewportSize({ width: 1280, height: 800 });
  const openSteps = checklist.steps.filter((step) => step.state !== 'DONE').length;
  await expect(page.locator('[data-kasl-launch-step]')).toHaveCount(openSteps);
  await expect(page.getByRole('region', { name: '최근 활동' })).toBeVisible();
  await expect(page.getByRole('region', { name: '계정 안전' })).toBeVisible();
  await expect(page.locator('[data-kasl-dashboard-summary]')).not.toContainText('…');
  await page.evaluate(async () => {
    await document.fonts.ready;
  });
  const firstDay: FirstDayDashboard = {
    height: await documentHeight(page),
    openSteps,
    total: checklist.steps.length,
  };
  writeFileSync(FIRST_DAY_DASHBOARD_FILE, JSON.stringify(firstDay));
  test.info().annotations.push({
    type: '화면 길이',
    description: `첫날 대시보드 ${String(firstDay.height)}px (1280×800, 할 일 ${String(openSteps)}/${String(firstDay.total)}단계)`,
  });

  // 대시보드의 "사이트 공개 준비" 목록에서 처리방침에 적는 정보부터 입력한다: 보호책임자를 적어야 도우미로 초안을 만들 수 있다.
  // 들어간 화면 위에 따라가기 막대가 있다. 직위는 내부 관리계획의 초안에 쓴다
  const launch = page.getByRole('region', { name: '사이트 공개 준비' });
  const trail = page.getByRole('region', { name: '사이트 공개 준비 따라가기' });
  const contacts = checklist.steps.find((step) => step.code === 'policy-contacts');
  await launch.getByRole('link', { name: `${contacts?.label ?? ''} 하러 가기` }).click();
  await expect(trail).toHaveAttribute('data-kasl-launch-trail', 'following');
  const officer = page.getByRole('group', { name: /^개인정보 보호책임자/ });
  await officer.getByRole('textbox', { name: '성명' }).fill('김하늘');
  await officer.getByRole('textbox', { name: '직위' }).fill('사무국장');
  await officer.getByRole('textbox', { name: '전화번호' }).fill('02-0000-0000');
  await page.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }).click();
  await expect(actionStatus(page, SAVED_AT)).toBeVisible();
  // 연락처를 모두 적어도 안내 문구를 누구에게 안내할지 정하지 않으면 이 단계는 끝나지 않고, 막대와 상태 줄이 남은 일로 잇는다.
  // 여기서는 정하지 않고 다음 단계로 간다: 그래도 도우미가 알리는지 아래에서 본다
  const remaining = '남은 일: 개인정보 열람 요구에 답변할 때 추가하는 안내 문구로 가기';
  await expect(trail).toHaveAttribute('data-kasl-launch-trail', 'following');
  await expect(trail.getByRole('link', { name: remaining })).toBeVisible();
  await expect(
    main(page).locator('[data-kasl-action-status="done"] ~ [data-kasl-launch-trail-remaining]'),
  ).toContainText(remaining);
  // 열람 청구는 처음부터 보호책임자의 연락처로 함께 받는다. 따로 둔다고 풀고 부서 이름을 비우면 저장하지 않는다
  const access = page.getByRole('group', { name: '열람 청구 접수 부서' });
  const byOfficer = access.getByRole('checkbox', {
    name: '개인정보 보호책임자(담당부서)의 연락처로 함께 받습니다',
  });
  const accessDepartment = access.getByRole('textbox', { name: /^부서 이름/ });
  await expect(byOfficer).toBeChecked();
  await byOfficer.uncheck();
  await page.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }).click();
  await expect(accessDepartment).toBeFocused();
  await expect(accessDepartment).toHaveAccessibleDescription(/부서 이름을 입력해 주세요/);
  await byOfficer.check();
  await page.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }).click();
  await expect(actionStatus(page, SAVED_AT)).toBeVisible();
  await page.goto(`${ADMIN}/`);
  const contactsStep = launch.locator('[data-kasl-launch-step="policy-contacts"]');
  await expect(contactsStep).toContainText('누구에게 안내할지 선택하면 완료됩니다');
  await expect(
    contactsStep.getByRole('link', { name: `${contacts?.label ?? ''} 하러 가기` }),
  ).toHaveAttribute('href', /#kasl-retention-access-response$/);

  // 이제 처리방침 초안 단계로 들어간다
  await launch.getByRole('link', { name: '개인정보 처리방침 초안 하러 가기' }).click();
  await expect(h1(page, /^개인정보 처리방침$/)).toBeVisible();
  await expect(trail).toContainText('지금 하는 일: 개인정보 처리방침 초안');

  // 처음 만드는 처리방침은 초안 작성 도우미를 바로 연다. 도우미를 여는 것만으로는 초안이 생기지 않는다. 수탁자를 적어 초안에 들어가는지 본다.
  // 질문에 모두 답하고 사이트 설정의 값까지 채워야 초안이 만들어진다
  const marker = unique('처리방침 본문');
  await page.getByRole('link', { name: '개인정보 처리방침: 초안 작성 도우미로 시작' }).click();
  await expect(h1(page, '개인정보 처리방침 초안 작성 도우미')).toBeVisible();
  await expect(trail).toContainText('지금 하는 일: 개인정보 처리방침 초안');
  const none = (await (
    await page.request.get('/api/admin/policy-documents?page=1&size=20&kind=PRIVACY_POLICY')
  ).json()) as { totalItems: number };
  expect(none.totalItems).toBe(0);
  // 접수 부서를 비운 것은 빠진 값이 아니다. 아직 정하지 않은 안내 문구만 경고한다
  await expect(main(page).locator('[data-kasl-policy-missing-settings]')).toContainText(
    '사이트 설정에서 입력할 항목 1개',
  );
  await main(page).getByText('이미 정한 항목 보기').click();
  await expect(
    main(page).getByText('따로 두지 않음 (개인정보 보호책임자의 연락처로 안내합니다)'),
  ).toBeVisible();
  // 초안을 만드는 버튼은 마지막 단계에만 있다. 단계마다 보이는 칸을 채우며 끝까지 간다
  const stepHeading = main(page).locator('[data-kasl-policy-step]');
  const toLastStep = async (each: () => Promise<void>) => {
    for (;;) {
      await each();
      const [, at = '', total = ''] = /(\d+)\/(\d+)/.exec(await stepHeading.innerText()) ?? [];
      if (at === total) return;
      await page.getByRole('button', { name: '다음 단계' }).click();
      await expect(stepHeading).toHaveAttribute('data-kasl-policy-step', String(Number(at) + 1));
    }
  };
  const trustees = page.getByRole('radiogroup', { name: /^서버 운영이나 이메일 발송같이/u });
  await toLastStep(async () => {
    // 수탁자는 처리 위탁 단계에 있다
    if ((await trustees.count()) > 0) {
      await trustees.getByRole('radio', { name: '수탁자가 있습니다' }).check();
      await page.getByRole('button', { name: '수탁자 추가' }).click();
      const row = page.getByRole('dialog');
      await row.getByRole('textbox', { name: '수탁자 이름' }).fill('가나클라우드');
      await row.getByRole('textbox', { name: '위탁 업무' }).fill('서버 운영');
      await row.getByRole('button', { name: '표에 추가' }).click();
      await expect(main(page).getByRole('rowheader', { name: '가나클라우드' })).toBeVisible();
    }
    await fillVisibleFields(page);
  });
  // 사이트 설정의 값(열람 안내 문구를 표시하는 방법)이 비어 있으면 답만 저장하고 초안은 만들지 않으며, 버튼 아래에서 그 설정으로 간다
  await page.getByRole('button', { name: '저장하고 초안 만들기' }).click();
  const missing = main(page).locator('[data-kasl-policy-missing-items]');
  await expect(missing).toContainText('사이트 설정에서 입력할 항목 1개');
  await expect(missing).not.toContainText('답하지 않은 질문');
  await missing.getByRole('link', { name: /: 설정으로 가기$/ }).click();
  const notice = main(page).getByRole('region', {
    name: '개인정보 열람 요구에 답변할 때 추가하는 안내 문구',
  });
  await notice
    .getByRole('radio', { name: '위 안내 문구를 숨긴 내역이 있는 사람에게만 안내합니다' })
    .check();
  await notice.getByRole('button', { name: '안내 문구 설정 저장' }).click();
  await reauthenticate(page);
  await expect(notice.locator('[data-kasl-action-status="done"]')).toContainText(
    '안내 문구 설정을 저장했습니다',
  );
  await page.goBack();
  await expect(h1(page, '개인정보 처리방침 초안 작성 도우미')).toBeVisible();
  await toLastStep(() => Promise.resolve());
  await page.getByRole('button', { name: '저장하고 초안 만들기' }).click();
  await expect(h1(page, /^개인정보 처리방침 버전 \d+$/)).toBeVisible();
  await expect(notices(page)).toContainText(/답한 내용으로 버전 \d+의 초안을 만들었습니다\./);
  await expect(editorArea(page)).toContainText('가나클라우드');
  // 모두 답하고 설정까지 채웠으므로 작성할 자리가 남지 않고, 초안 단계를 바로 마친다
  await expect(editorArea(page)).not.toContainText('[작성 필요');
  await expect(trail).toHaveAttribute('data-kasl-launch-trail', 'finished');

  // 초안을 편집기에서 고친다. 다른 테스트가 찾을 글이 있게 본문을 통째로 바꾼다.
  // 서문과 제목 둘("## "로 제목 2)을 써서 공개 화면의 자동 목차를 본다
  await editorArea(page).click();
  await page.keyboard.press('ControlOrMeta+A');
  await page.keyboard.type(`${marker}. 이 사이트는 문의에 답하려고 이름과 이메일을 처리합니다.`);
  await page.keyboard.press('Enter');
  await page.keyboard.type('## 처리 목적');
  await page.keyboard.press('Enter');
  await page.keyboard.type('문의에 답합니다.');
  await page.keyboard.press('Enter');
  await page.keyboard.type('## 보유 기간');
  await page.keyboard.press('Enter');
  await page.keyboard.type('답한 뒤 1년 보관합니다.');
  await expect(toolbar(page)).toBeVisible();
  await page.getByRole('button', { name: '저장', exact: true }).click();
  // 저장의 결과는 버튼 아래 상태 줄이 알린다
  await expect(actionStatus(page, SAVED_AT)).toBeVisible();
  // 막대는 마친 그대로이고, 저장 버튼 곁의 상태 줄에도 다음 할 일 링크가 있다
  await expect(trail).toHaveAttribute('data-kasl-launch-trail', 'finished');
  await expect(trail).toContainText('개인정보 처리방침 초안을 마쳤습니다.');
  const afterDraft = (await (
    await page.request.get('/api/admin/dashboard/launch-checklist')
  ).json()) as { next: string | null; steps: { code: string; label: string }[] };
  const nextLabel = afterDraft.steps.find((step) => step.code === afterDraft.next)?.label;
  expect(nextLabel).toBeDefined();
  await expect(
    trail.getByRole('link', { name: `다음 할 일: ${nextLabel ?? ''}`, exact: false }),
  ).toBeVisible();
  await expect(
    main(page).locator('[data-kasl-action-status="done"] ~ [data-kasl-launch-trail-next]'),
  ).toContainText(`다음 할 일: ${nextLabel ?? ''}`);

  // 첫 버전은 예고 없이 오늘 시행한다. 본문을 통째로 바꿔 시스템이 필수 항목의 제목을 찾지 못하므로 항목마다 다른 곳에 적었다고 답한다.
  // 안내 문구를 저장할 때 한 본인 확인이 아직 유효해 다시 묻지 않는다
  await openEnforce(page, '개인정보 처리방침');
  await expect(page.getByRole('textbox', { name: '시행일' })).toHaveValue(koreanDate());
  expect((await confirmPolicy(page)).length).toBeGreaterThan(0);
  await enforce(page, '개인정보 처리방침');

  const html = await (await page.request.get('/privacy')).text();
  expect(html).toContain(marker);
  // 첫 HTML(JS 없이 보는 화면)에도 목차와 제목 id가 있다
  expect(html).toContain('<a href="#sec-보유-기간">보유 기간</a>');
  expect(html).toContain('<h2 id="sec-보유-기간">보유 기간</h2>');
  await page.goto('/privacy');
  await expect(h1(page, /개인정보 처리방침$/)).toBeVisible();
  await expect(main(page)).toContainText(marker);

  // 이제 문의 양식이 열린다. 가입은 이용약관도 시행해야 받는다(다음 테스트)
  await page.goto('/contact');
  await expect(main(page).getByRole('button', { name: '보내기' })).toBeVisible();
  await expect(pending).toHaveCount(0);
  await page.goto('/member/signup');
  await expect(signupPending).toHaveText(/이용약관/);
});

/**
 * 첫 이용약관 시행. 이용약관을 시행하기 전에는 회원 가입과 비회원 댓글을 받지 않으므로 그것을 쓰는 다른 테스트보다 먼저, 대시보드의 준비 목록에서
 * 들어가 화면으로 시행한다. 같은 서버에서 다음 구성을 돌릴 때는 이미 시행했으므로 건너뛴다.
 */
test('이용약관을 시행하기 전에는 가입을 받지 않고, 화면으로 첫 이용약관을 시행하면 받는다', async ({
  page,
  signedIn,
}) => {
  const reply = await page.request.get('/api/public/terms');
  const enforced =
    reply.status() !== 200 || ((await reply.json()) as { current: unknown }).current !== null;
  test.skip(enforced, '이용약관을 이미 시행했거나 점검 중입니다');

  await loginAsAdmin(page, signedIn);
  const launch = page.getByRole('region', { name: '사이트 공개 준비' });
  const trail = page.getByRole('region', { name: '사이트 공개 준비 따라가기' });
  const { steps } = (await (
    await page.request.get('/api/admin/dashboard/launch-checklist')
  ).json()) as { steps: { code: string; label: string; reason: string }[] };
  expect(steps.find((step) => step.code === 'terms-effect')?.reason).toContain(
    '이용약관을 시행해야 회원 가입과 비회원 댓글을 받습니다',
  );
  for (const [code, finish] of [
    ['terms-draft', draftTerms],
    ['terms-effect', enforceTerms],
  ] as const) {
    const label = steps.find((step) => step.code === code)?.label ?? '';
    await page.goto(`${ADMIN}/`);
    await launch.getByRole('link', { name: `${label} 하러 가기` }).click();
    await expect(trail).toContainText(`지금 하는 일: ${label}`);
    await finish(page);
    await expect(trail).toHaveAttribute('data-kasl-launch-trail', 'finished');
  }
  // 방문자는 이용약관 화면의 첫 HTML에서 시행한 본문을 본다
  expect(await (await page.request.get('/terms')).text()).toContain(TERMS_TEXT);

  await page.goto('/member/signup');
  await expect(main(page).getByRole('radiogroup', { name: /나이 확인/ })).toBeVisible();
  await expect(main(page).locator('[data-kasl-signup-pending]')).toHaveCount(0);
});

/**
 * AI를 켜서 다시 실행한 둘째 구성: 시행 중인 처리방침은 AI를 켜기 전의 것이라 방문자의 질문을 외부로 보내는 것을 다루지 않는다. 방문자 AI를 쓰는
 * 다른 테스트보다 먼저 관리자 화면의 안내를 보고, 새 버전을 화면으로 시행해 질문을 받게 한다. AI가 꺼진 구성에서는 건너뛴다.
 */
test('처리방침을 시행한 뒤 켠 방문자 AI는 질문을 받지 않고, 새 버전을 시행하면 받는다', async ({
  page,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const pending = async () => {
    const reply = await page.request.get('/api/public/ai/status');
    if (reply.status() !== 200) return false;
    const status = (await reply.json()) as { available: boolean; privacyPolicyPending?: boolean };
    return status.available && status.privacyPolicyPending === true;
  };
  test.skip(!(await pending()), '방문자 AI가 꺼져 있거나 처리방침이 이미 다룹니다');

  await loginAsAdmin(page, signedIn);
  for (const path of ['/ai/usage', '/site-settings?tab=ai']) {
    await page.goto(`${ADMIN}${path}`);
    await expect(main(page).locator('[data-kasl-visitor-ai-blocked]')).toContainText(
      '방문자 AI가 방문자의 질문을 받지 않고 있습니다',
    );
  }
  await discardLeftovers(page, '/policy-documents', '개인정보 처리방침');
  const gaps = main(page).locator('[data-kasl-privacy-gaps]');
  await expect(gaps).toContainText('지금은 방문자 AI가 방문자의 질문을 받지 않습니다.');
  await page
    .getByRole('button', { name: '개인정보 처리방침: 새 버전 만들기(지금 버전을 바탕으로)' })
    .click();
  await expect(editorArea(page)).toBeVisible();
  await openEnforce(page, '개인정보 처리방침');
  await page.getByRole('textbox', { name: '시행일' }).fill(koreanDate());
  expect(await confirmPolicy(page, 'E2E: 방문자 AI를 다루는 버전')).toContain('facts');
  await enforce(page, '개인정보 처리방침');

  await expect(gaps).toHaveCount(0);
  expect(await pending()).toBe(false);
});
