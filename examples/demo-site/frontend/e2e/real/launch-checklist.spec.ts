import type { Page } from '@playwright/test';
import { existsSync, readFileSync } from 'node:fs';
import {
  ADMIN,
  FIRST_DAY_DASHBOARD_FILE,
  type FirstDayDashboard,
  SAVED_AT,
  actionStatus,
  expect,
  h1,
  latestMail,
  linkIn,
  loginAsAdmin,
  main,
  notices,
  test,
} from './helpers.ts';
import { HEIGHT_LIMIT, documentHeight } from './screen-height-limit.ts';

/*
 * 사이트 공개 준비: 새 사이트의 첫 관리자가 대시보드의 준비 목록을 따라 단계를 끝내고,
 * 되돌릴 수 없는 권장 단계는 미룬다. 단계와 완료는 서버가 실제 상태에서 세므로 화면의 숫자를 API의 응답과 맞춰 본다.
 *
 * 처리방침과 이용약관의 초안·시행은 setup(`first-admin.setup.ts`)이 이 목록에서 들어가 끝냈다. 이 스펙은 그 뒤의 상태에서 시작하고, 같은 DB를 쓰는
 * 다른 테스트가 먼저 끝낸 단계(사이트 이름 등)는 완료로 둔다. 미룬 단계와 내부 관리계획의 생략 기록은 끝에
 * 되돌려 둔다.
 */

interface Step {
  code: string;
  label: string;
  state: 'DONE' | 'OPEN' | 'WAITING' | 'UNKNOWN';
  link: string | null;
  deferrable: boolean;
  deferred: { at: string; by: string } | null;
}

interface Checklist {
  total: number;
  done: number;
  deferred: number;
  steps: Step[];
  next: string | null;
}

/** 첫 관리자가 첫 설정에서 적은 이메일 (`first-admin.setup.ts`) */
const OWNER_EMAIL = 'owner@example.org';

/** 화면에서 끝내지 않고 미루는 권장 단계: 아동용 안내는 시행하면 되돌릴 수 없다 */
const DEFER = new Set(['child-privacy']);

// 화면 높이 한도(`screen-height-limit.ts`)와 같은 크기에서 대시보드를 잰다
test.use({ viewport: { width: 1280, height: 800 } });

const launch = (page: Page) => page.getByRole('region', { name: '사이트 공개 준비' });
const trail = (page: Page) => page.getByRole('region', { name: '사이트 공개 준비 따라가기' });

async function checklist(page: Page): Promise<Checklist> {
  const response = await page.request.get('/api/admin/dashboard/launch-checklist');
  expect(response.status()).toBe(200);
  return (await response.json()) as Checklist;
}

async function openDashboard(page: Page): Promise<void> {
  await page.goto(`${ADMIN}/`);
  await expect(h1(page, '대시보드')).toBeVisible();
}

/** 따라가는 단계를 화면에서 끝낸다. 들어간 화면 위에 막대가 있다 */
async function finish(page: Page, step: Step): Promise<void> {
  await expect(trail(page)).toContainText(`지금 하는 일: ${step.label}`);
  switch (step.code) {
    case 'mail-check': {
      // 첫 설정 때 받은 확인 이메일의 링크를 연다(같은 탭: 따라가기는 탭 저장소에 있다)
      const link = linkIn(await latestMail(OWNER_EMAIL, /이메일 주소 확인/));
      await page.goto(link);
      await expect(page.getByRole('heading', { name: '이메일 주소를 확인했습니다' })).toBeVisible();
      await page.goto(`${ADMIN}/account`);
      await expect(h1(page, '내 계정')).toBeVisible();
      return;
    }
    case 'site-name': {
      const card = main(page).getByRole('region', { name: '사이트 이름' });
      await card.getByRole('textbox', { name: '사이트 이름 (한국어)' }).fill('KASL 데모');
      await card.getByRole('button', { name: '사이트 이름 (한국어) 저장' }).click();
      await expect(card.locator('[role="status"][data-kasl-action-status="done"]')).toContainText(
        /저장했습니다/,
      );
      return;
    }
    case 'policy-contacts': {
      const officer = page.getByRole('group', { name: /^개인정보 보호책임자/ });
      const fill = async (name: string, value: string) => {
        const box = officer.getByRole('textbox', { name });
        if ((await box.inputValue()) === '') await box.fill(value);
      };
      // 법정 최소(성명, 전화번호)만 채워도 끝난다. 나머지(부서, 이메일)는 화면이 선택이라고 알린다
      await fill('성명', '김하늘');
      await fill('전화번호', '02-0000-0000');
      await page.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }).click();
      await expect(actionStatus(page, SAVED_AT)).toBeVisible();
      return;
    }
    case 'copyright-agent': {
      const agent = main(page).getByRole('region', { name: '저작권 수령인' });
      const fill = async (name: string, value: string) => {
        const box = agent.getByRole('textbox', { name });
        if ((await box.inputValue()) === '') await box.fill(value);
      };
      await fill('저작권 수령인 성명', '김하늘');
      await fill('저작권 수령인 소속 부서', '사무국');
      await fill('저작권 수령인 전화번호', '02-0000-0000');
      await agent.getByRole('radio', { name: '팩스 없음' }).check();
      await fill('팩스가 없는 사유', '팩스를 쓰지 않습니다');
      await fill('저작권 수령인 이메일', 'copyright@example.org');
      await fill('우편물을 받을 주소', '서울특별시 중구 세종대로 110');
      await agent.getByRole('button', { name: '저작권 수령인 저장' }).click();
      await expect(agent.locator('[role="status"][data-kasl-action-status="done"]')).toBeVisible();
      // 방문자는 저작권 안내의 첫 HTML에서 신고받을 사람과 연락할 곳을 본다
      const html = await (await page.request.get('/copyright')).text();
      for (const name of [
        '저작권 수령인 성명',
        '저작권 수령인 전화번호',
        '저작권 수령인 이메일',
        '우편물을 받을 주소',
      ]) {
        expect(html, name).toContain(await agent.getByRole('textbox', { name }).inputValue());
      }
      return;
    }
    case 'internal-plan': {
      // 이 구성은 정보주체 1만 명 미만의 단체로 보고 생략한 근거를 기록한다. 시행과 달리 취소할 수 있어 끝에 되돌린다
      const panel = main(page).getByRole('region', { name: '내부 관리계획을 생략할 수 있는 곳' });
      await panel.getByRole('button', { name: '내부 관리계획 생략함으로 기록' }).click();
      const dialog = page.getByRole('dialog', { name: '내부 관리계획을 생략함으로 기록' });
      await dialog.getByRole('radio', { name: '단체', exact: true }).check();
      await dialog
        .getByRole('checkbox', { name: /^개인정보를 처리하는 정보주체가 1만 명 미만입니다/ })
        .check();
      await dialog.getByRole('button', { name: '생략함으로 기록', exact: true }).click();
      await expect(panel).toContainText('구분: 단체');
      return;
    }
    case 'privacy-training': {
      // 첫 관리자가 스스로 교육을 받고 기록한다
      const record = main(page);
      await record.getByRole('checkbox').first().check();
      await record
        .getByRole('textbox', { name: '교육 내용' })
        .fill('개인정보배움터 개인정보취급자 과정, 온라인 강의');
      await record.getByRole('button', { name: '교육 기록 저장' }).click();
      await expect(h1(page, '개인정보취급자 교육')).toBeVisible();
      return;
    }
    default:
      throw new Error(`이 스펙이 화면에서 끝내는 법을 모르는 단계: ${step.code}`);
  }
}

/** 대시보드의 진행 글과 단계 수가 API와 같다 */
async function expectListMatches(page: Page, list: Checklist): Promise<void> {
  const progress = `${String(list.total)}단계 가운데 ${String(list.done)}단계 완료`;
  await expect(launch(page).locator('[data-kasl-launch-progress]')).toContainText(progress);
  const active = list.steps.filter((step) => step.deferred === null);
  await expect(launch(page).getByRole('list').first().getByRole('listitem')).toHaveCount(
    active.length,
  );
  if (list.next !== null) {
    const next = list.steps.find((step) => step.code === list.next);
    await expect(launch(page).locator(`[data-kasl-launch-step="${list.next}"]`)).toHaveAttribute(
      'aria-current',
      'step',
    );
    await expect(launch(page).locator(`[data-kasl-launch-step="${list.next}"]`)).toContainText(
      next?.label ?? '',
    );
  }
}

test('새 사이트의 첫 관리자가 준비 목록을 따라 단계를 끝내고, 화면에서 끝낼 수 없는 권장 단계는 미뤘다가 되돌린다', async ({
  page,
  signedIn,
}) => {
  test.setTimeout(180_000);
  await loginAsAdmin(page, signedIn);
  const first = await checklist(page);
  // 법정 단계와 가입을 막는 이용약관은 미룰 수 없고, 처리방침과 이용약관은 setup이 이 목록에서 들어가 시행했다
  for (const step of first.steps) {
    if (
      [
        'policy-contacts',
        'privacy-policy-draft',
        'privacy-policy-effect',
        'terms-draft',
        'terms-effect',
        'copyright-agent',
      ].includes(step.code)
    ) {
      expect(step.deferrable, step.code).toBe(false);
    }
  }
  expect(first.steps.find((step) => step.code === 'privacy-policy-effect')?.state).toBe('DONE');
  expect(first.steps.find((step) => step.code === 'terms-effect')?.state).toBe('DONE');
  test.skip(first.done === first.total, '모든 단계를 이미 끝냈습니다');
  await expectListMatches(page, first);
  // 진짜 첫날(단계가 모두 할 일)의 대시보드는 setup이 처리방침 단계에 들어가기 전에 Chromium으로 재서 넘겼다
  if (!existsSync(FIRST_DAY_DASHBOARD_FILE)) {
    throw new Error(
      `setup(first-admin.setup.ts)이 첫날 대시보드의 길이를 남기지 않았습니다: ${FIRST_DAY_DASHBOARD_FILE}`,
    );
  }
  const measured = JSON.parse(readFileSync(FIRST_DAY_DASHBOARD_FILE, 'utf8')) as FirstDayDashboard;
  if ('skipped' in measured) {
    test.info().annotations.push({
      type: '화면 길이',
      description: `첫날 대시보드를 재지 못함: ${measured.skipped}`,
    });
  } else {
    test.info().annotations.push({
      type: '화면 길이',
      description: `첫날 대시보드 ${String(measured.height)}px (setup의 Chromium, 1280×800, 할 일 ${String(measured.openSteps)}/${String(measured.total)}단계)`,
    });
    expect
      .soft(measured.height, `첫날 대시보드 ${String(measured.height)}px (setup의 Chromium)`)
      .toBeLessThanOrEqual(HEIGHT_LIMIT.dashboard);
  }
  // 처리방침과 이용약관 단계를 끝낸 뒤의 대시보드도 엔진마다 잰다
  const afterPolicy = await documentHeight(page);
  test.info().annotations.push({
    type: '화면 길이',
    description: `처리방침과 이용약관 단계 뒤 대시보드 ${String(afterPolicy)}px (1280×800)`,
  });
  expect
    .soft(afterPolicy, `처리방침과 이용약관 단계 뒤 대시보드 ${String(afterPolicy)}px`)
    .toBeLessThanOrEqual(HEIGHT_LIMIT.dashboard);

  // 권장 단계 하나를 미뤘다가 되돌린다: 연기한 일로 옮겨 진행 글에 "연기한 일 N건"이 붙고, 되돌리면 할 일로 돌아온다
  const sample = first.steps.find(
    (step) => step.deferrable && step.deferred === null && step.state === 'OPEN',
  );
  if (sample !== undefined) {
    await launch(page)
      .getByRole('button', { name: `${sample.label} 나중에 하기` })
      .click();
    await expect(
      launch(page).getByRole('heading', { name: '사이트 공개 준비', level: 2 }),
    ).toBeFocused();
    const deferredTitle = launch(page).getByRole('heading', { name: '연기한 일', level: 3 });
    await expect(deferredTitle).toBeVisible();
    await expect(launch(page)).toContainText(`연기한 일 ${String(first.deferred + 1)}건`);
    expect(
      (await checklist(page)).steps.find((step) => step.code === sample.code)?.deferred,
    ).not.toBeNull();
    await launch(page)
      .getByRole('button', { name: `${sample.label} 다시 할 일로` })
      .click();
    await expect(
      launch(page).getByRole('button', { name: `${sample.label} 나중에 하기` }),
    ).toBeVisible();
    if (first.deferred === 0) await expect(deferredTitle).toHaveCount(0);
    expect((await checklist(page)).deferred).toBe(first.deferred);
  }

  // 다음 할 일을 차례대로 따라간다. 막대의 "다음 할 일"로 이어 가고, 화면에서 끝낼 수 없는 권장 단계를 만나면 목록에서 미룬다
  let list = first;
  let fromTrail = false;
  for (let guard = 0; list.next !== null; guard += 1) {
    expect(guard, '다음 할 일을 단계 수보다 많이 따라갔는데도 끝나지 않습니다').toBeLessThan(
      list.total + 2,
    );
    const step = list.steps.find((each) => each.code === list.next) as Step;
    if (DEFER.has(step.code)) {
      expect(step.deferrable, step.code).toBe(true);
      if (fromTrail) {
        await trail(page).getByRole('link', { name: '준비 목록으로' }).click();
        await expect(h1(page, '대시보드')).toBeVisible();
        // 대시보드를 열면 따라가기가 끝난다
        await expect(trail(page)).toHaveCount(0);
      }
      await launch(page)
        .getByRole('button', { name: `${step.label} 나중에 하기` })
        .click();
      // 연기한 일로 옮겨 [다시 할 일로]가 생긴 뒤에 다음 상태를 읽는다
      await expect(
        launch(page).getByRole('button', { name: `${step.label} 다시 할 일로` }),
      ).toBeVisible();
      fromTrail = false;
    } else {
      if (!fromTrail) {
        await launch(page)
          .getByRole('link', { name: `${step.label} 하러 가기` })
          .click();
      }
      await expect(trail(page)).toHaveAttribute('data-kasl-launch-trail', 'following');
      await finish(page, step);
      // 저장하면 서버가 다시 센 상태로 막대가 "마쳤습니다"로 바뀐다
      await expect(trail(page)).toHaveAttribute('data-kasl-launch-trail', 'finished');
      await expect(trail(page)).toContainText(step.label);
      await expect(trail(page)).toContainText('마쳤습니다.');
      const after = await checklist(page);
      expect(after.steps.find((each) => each.code === step.code)?.state).toBe('DONE');
      const next = after.steps.find((each) => each.code === after.next);
      if (next !== undefined && !DEFER.has(next.code)) {
        await trail(page)
          .getByRole('link', { name: new RegExp(`^다음 할 일: ${next.label}`) })
          .click();
        fromTrail = true;
      } else if (next !== undefined) {
        // 다음이 미룰 단계면 막대의 링크 대신 목록으로 간다
        await expect(trail(page).getByRole('link', { name: /^다음 할 일: / })).toBeVisible();
        fromTrail = true;
      } else {
        await expect(trail(page)).toContainText(
          /남은 할 일이 없습니다|모두 마쳤습니다|지금 바로 할 수 있는 준비가 없습니다/,
        );
        await trail(page).getByRole('link', { name: '대시보드로' }).click();
        await expect(h1(page, '대시보드')).toBeVisible();
        fromTrail = false;
      }
    }
    list = await checklist(page);
  }

  // 남은 것은 연기한 일과 갈 화면이 없는 단계(첫 백업의 기다림)뿐이다
  await openDashboard(page);
  const last = await checklist(page);
  for (const step of last.steps) {
    if (step.deferred === null && step.state !== 'DONE') expect(step.link, step.code).toBeNull();
  }
  // 공개 준비가 맡은 알림은 할 일에 다시 나오지 않는다(미룬 단계의 알림도)
  const alerts = page.getByRole('region', { name: '할 일', exact: true });
  if ((await alerts.count()) > 0) {
    await expect(alerts).not.toContainText('시행 중인 내부 관리계획이 없습니다');
  }
  const onlyDeferred = last.steps.every((step) => step.deferred !== null || step.state === 'DONE');
  if (onlyDeferred && last.deferred > 0) {
    // 남은 것이 연기한 일뿐이면 한 줄로 접힌다
    await expect(launch(page)).toContainText(
      `사이트 공개 준비: 연기한 일 ${String(last.deferred)}건`,
    );
    await launch(page).getByRole('button', { name: '펴기' }).click();
  } else if (last.done === last.total) {
    await expect(launch(page)).toHaveCount(0);
  }

  // 뒷정리: 미룬 단계를 다시 할 일로 되돌린다(같은 DB를 쓰는 다른 테스트의 상태를 바꾸지 않는다)
  for (const step of last.steps.filter((each) => each.deferred !== null)) {
    if (first.steps.find((each) => each.code === step.code)?.deferred !== null) continue;
    await launch(page)
      .getByRole('button', { name: `${step.label} 다시 할 일로` })
      .click();
    await expect(
      launch(page).getByRole('button', { name: `${step.label} 다시 할 일로` }),
    ).toHaveCount(0);
  }
  expect((await checklist(page)).deferred).toBe(first.deferred);
  // 생략 기록도 이 테스트가 남긴 것이면 취소한다. 취소하면 내부 관리계획이 다시 할 일이 된다
  const planState = (from: Checklist) =>
    from.steps.find((step) => step.code === 'internal-plan')?.state;
  if (planState(first) !== 'DONE') {
    await page.goto(`${ADMIN}/internal-plan-documents`);
    await main(page).getByRole('button', { name: '생략 기록 취소' }).click();
    await expect(notices(page)).toContainText('생략 기록을 취소했습니다.');
    expect(planState(await checklist(page))).toBe('OPEN');
  }
});
