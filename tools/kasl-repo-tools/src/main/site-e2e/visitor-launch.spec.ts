import type { Page } from '@playwright/test';
import { expectNoViolationsInThemes } from '@isaacwell/kasl/testing/axe';
import {
  adminPath,
  expect,
  h1,
  loginAsAdmin,
  menuLink,
  test,
} from '@isaacwell/kasl/testing/e2e-real';

/*
 * 새 사이트의 공개 준비를 끝까지: 갓 만든 사이트의 "사이트 공개 준비" 목록을 화면으로 마치고, 첫 공지를 올려 방문자와 검색엔진이 볼 수
 * 있게 되는 것까지 본다. 선택 모듈이 없고 한국어만 쓰는 사이트다. 데모 사이트는 준비를 마친 상태에서 다른 테스트가 함께 돌아 이 흐름을
 * 처음부터 볼 수 없다.
 *
 * KASL 저장소의 새 사이트 검사(`test new-site`)가 만든 사이트의 `frontend/e2e/real/`에 잠시 넣어 돌린다. 사이트 템플릿에는 두지 않는다:
 * 사이트를 바꾸는 테스트라 `site.spec.ts`(빈 상태)의 뒤에 돌아야 하고, 사이트가 모듈을 더하면 준비 단계도 달라져 사이트마다 고쳐야 한다.
 *
 * 두 엔진이 같은 DB로 차례로 돈다. 첫 엔진이 단계를 끝내고, 둘째 엔진은 끝난 상태가 남아 있는지와 방문자의 화면을 본다.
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

/** 첫 관리자가 첫 설정에서 적은 이메일 (`firstAdminSetup()`) */
const OWNER_EMAIL = 'owner@example.org';
const SITE_NAME = '데모상사 누리집';
/** 처리방침의 본문. 필수 항목의 제목이 없는 글이라 시행할 때 관리자가 확인해 답한다 */
const POLICY_TEXT =
  '이 사이트는 방문자의 개인정보를 받지 않습니다. 접속 기록만 정한 기간 보관합니다.';

const main = (page: Page) => page.getByRole('main');
const launch = (page: Page) => page.getByRole('region', { name: '사이트 공개 준비' });
const trail = (page: Page) => page.getByRole('region', { name: '사이트 공개 준비 따라가기' });
const reauthDialog = (page: Page) => page.getByRole('dialog', { name: '본인 확인이 필요합니다' });
const firstHtml = async (page: Page, path: string) => (await page.request.get(path)).text();

async function checklist(page: Page): Promise<Checklist> {
  const response = await page.request.get('/api/admin/dashboard/launch-checklist');
  expect(response.status()).toBe(200);
  return (await response.json()) as Checklist;
}

interface MailSummary {
  ID: string;
  To: { Address: string }[] | null;
  Subject: string;
}

/** 첫 설정 때 받은 확인 메일의 링크. 개발용 실행의 앱이 보낸 메일은 메일 수신(mailpit)이 받고, 그 API로 읽는다 */
async function confirmLink(): Promise<string> {
  const mailUrl = process.env['KASL_E2E_MAIL_URL'] ?? '';
  expect(mailUrl, 'stack.env의 KASL_E2E_MAIL_URL').not.toBe('');
  let id = '';
  await expect
    .poll(
      async () => {
        const response = await fetch(`${mailUrl}/api/v1/messages?limit=500`);
        const { messages } = (await response.json()) as { messages: MailSummary[] };
        const mail = messages.find(
          (each) =>
            each.To?.[0]?.Address === OWNER_EMAIL && each.Subject.includes('이메일 주소 확인'),
        );
        id = mail?.ID ?? '';
        return id;
      },
      { message: '첫 관리자의 이메일 확인 메일' },
    )
    .not.toBe('');
  const response = await fetch(`${mailUrl}/api/v1/message/${id}`);
  const { Text: text } = (await response.json()) as { Text: string };
  const link = /https?:\/\/[^/\s]+(\/[^\s"<>]*#[^\s"<>]+)/.exec(text)?.[1];
  expect(link, '메일의 확인 링크').toBeDefined();
  return link ?? '';
}

/** 처리방침 편집기: 빈 화면에서 본문을 적어 초안을 저장한다 */
async function draftPolicy(page: Page): Promise<void> {
  await page.getByRole('button', { name: '개인정보 처리방침: 빈 화면으로 시작' }).click();
  await expect(h1(page, /^개인정보 처리방침 버전 \d+$/)).toBeVisible();
  await page.getByRole('textbox', { name: '본문' }).click();
  await page.keyboard.type(POLICY_TEXT);
  await page.getByRole('button', { name: '저장', exact: true }).click();
}

/** 국외 이전 질문에 모두 "아니요"로 답해 저장하고 시행 화면으로 돌아온다. 빈 화면에서 시작한 처리방침도 이 답이 있어야 시행한다 */
async function answerOverseas(page: Page): Promise<void> {
  const enforcePage = page.url();
  await main(page).getByRole('link', { name: '국외 이전 질문으로 이동' }).click();
  const step = main(page).locator('[data-kasl-policy-step]');
  const questions = main(page).locator('[data-kasl-policy-question^="overseas-"]');
  await expect(questions.first()).toBeVisible();
  while ((await questions.count()) > 0) {
    for (const no of await questions.getByRole('radio', { name: '아니요', exact: true }).all()) {
      await no.check();
    }
    const next = page.getByRole('button', { name: '다음 단계' });
    if ((await next.count()) === 0) break;
    const now = Number(await step.getAttribute('data-kasl-policy-step'));
    await next.click();
    await expect(step).toHaveAttribute('data-kasl-policy-step', String(now + 1));
  }
  await page.getByRole('button', { name: '임시 저장' }).click();
  await expect(main(page)).toContainText('답변을 저장했습니다');
  await page.goto(enforcePage);
  await expect(h1(page, /^개인정보 처리방침 버전 \d+ 시행$/)).toBeVisible();
}

/**
 * 공개 준비의 단계는 시행 화면으로 바로 간다. 첫 버전은 예고 없이 오늘 시행한다. 직접 적은 글이라 시스템이 필수 항목의 제목을 찾지 못하므로
 * 묻는 것마다 답한다
 */
async function enforcePolicy(page: Page): Promise<void> {
  await expect(h1(page, /^개인정보 처리방침 버전 \d+ 시행$/)).toBeVisible();
  const read = page.getByRole('checkbox', { name: /^본문을 읽었고/ });
  const blocked = main(page).locator('[data-kasl-policy-enforce-blocked]');
  await expect(read.or(blocked)).toBeVisible();
  if (await blocked.isVisible()) await answerOverseas(page);
  await expect(read).toBeVisible();
  for (const question of await main(page).locator('[data-kasl-policy-question]').all()) {
    await question.locator('input').first().check();
  }
  await read.check();
  await page.getByRole('button', { name: '시행', exact: true }).click();
  const enforced = main(page).getByRole('row').filter({ hasText: '시행 중' });
  await expect(reauthDialog(page).or(enforced)).toBeVisible();
  if (await reauthDialog(page).isVisible()) {
    await reauthDialog(page).getByRole('button', { name: '패스키로 인증' }).click();
  }
  await expect(enforced).toBeVisible();
}

/** 따라가는 단계를 그 화면에서 끝낸다 */
async function finish(page: Page, step: Step): Promise<void> {
  const officer = page.getByRole('group', { name: /^개인정보 보호책임자/ });
  switch (step.code) {
    case 'mail-check':
      await page.goto(await confirmLink());
      await expect(page.getByRole('heading', { name: '이메일 주소를 확인했습니다' })).toBeVisible();
      await page.goto(`${adminPath()}/account`);
      return;
    case 'site-name': {
      const card = main(page).getByRole('region', { name: '사이트 이름' });
      await card.getByRole('textbox', { name: /^사이트 이름/ }).fill(SITE_NAME);
      await card.getByRole('button', { name: /저장$/ }).click();
      return;
    }
    case 'policy-contacts': {
      await officer.getByRole('textbox', { name: '성명' }).fill('김하늘');
      await officer.getByRole('textbox', { name: '전화번호' }).fill('02-0000-0000');
      await page.getByRole('button', { name: '처리방침에 기재하는 정보 저장' }).click();
      // 연락처를 적은 뒤에는 안내 문구를 누구에게 안내할지가 남는다. 막대가 그 자리로 잇는다
      const title = '개인정보 열람 요구에 답변할 때 추가하는 안내 문구';
      await trail(page)
        .getByRole('link', { name: `남은 일: ${title}로 가기` })
        .click();
      const notice = main(page).getByRole('region', { name: title });
      await notice
        .getByRole('radio', { name: '위 안내 문구를 숨긴 내역이 있는 사람에게만 안내합니다' })
        .check();
      await notice.getByRole('button', { name: '안내 문구 설정 저장' }).click();
      const saved = notice.locator('[data-kasl-action-status="done"]');
      await expect(reauthDialog(page).or(saved)).toBeVisible();
      if (await reauthDialog(page).isVisible()) {
        await reauthDialog(page).getByRole('button', { name: '패스키로 인증' }).click();
      }
      await expect(saved).toBeVisible();
      return;
    }
    case 'policy-contacts-recommended':
      await officer.getByRole('textbox', { name: /^개인정보 보호 담당부서/ }).fill('사무국');
      await officer.getByRole('textbox', { name: '이메일' }).fill('privacy@example.org');
      await page.getByRole('button', { name: '처리방침에 기재하는 정보 저장' }).click();
      return;
    case 'privacy-policy-draft':
      await draftPolicy(page);
      return;
    case 'privacy-policy-effect':
      await enforcePolicy(page);
      return;
    case 'internal-plan': {
      // 정보주체 1만 명 미만의 소상공인은 세우지 않아도 된다. 그 근거를 기록해 단계를 마친다
      const panel = main(page).getByRole('region', { name: '내부 관리계획을 생략할 수 있는 곳' });
      await panel.getByRole('button', { name: '내부 관리계획 생략함으로 기록' }).click();
      const dialog = page.getByRole('dialog', { name: '내부 관리계획을 생략함으로 기록' });
      await dialog.getByRole('radio', { name: '소상공인', exact: true }).check();
      await dialog
        .getByRole('checkbox', { name: /^개인정보를 처리하는 정보주체가 1만 명 미만입니다/ })
        .check();
      await dialog.getByRole('button', { name: '생략함으로 기록', exact: true }).click();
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
      throw new Error(
        `새 사이트의 공개 준비에 이 테스트가 끝내는 방법을 모르는 단계가 있습니다: ${step.code}`,
      );
  }
}

test('새 사이트의 공개 준비를 마치고 첫 공지를 올리면 방문자와 검색엔진이 본다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(180_000);
  const visitorContext = await browser.newContext({ locale: 'ko-KR' });
  const visitor = await visitorContext.newPage();
  await loginAsAdmin(page, signedIn);
  const first = await checklist(page);
  const enforced = first.steps.find((step) => step.code === 'privacy-policy-effect');
  if (enforced?.state !== 'DONE') {
    // 준비 전: 처리방침 주소는 "준비 중"이고 검색엔진에 내놓지 않는다
    const pending = await firstHtml(visitor, '/privacy');
    expect(pending).toMatch(/<meta name="robots" content="noindex/);
  }

  // 목록의 순서대로 한 단계씩: 들어가서 끝내면 막대가 마쳤다고 알리고, 목록으로 돌아오면 다음 단계가 앞에 있다
  let list = first;
  for (let guard = 0; list.next !== null; guard += 1) {
    expect(guard, '단계가 끝나지 않고 되풀이됩니다').toBeLessThan(list.total + 1);
    const step = list.steps.find((each) => each.code === list.next) as Step;
    await launch(page)
      .getByRole('link', { name: `${step.label} 하러 가기` })
      .click();
    await expect(trail(page)).toContainText(`지금 하는 일: ${step.label}`);
    await finish(page, step);
    await expect(trail(page)).toContainText('마쳤습니다.');
    await page.goto(`${adminPath()}/`);
    await expect(h1(page, '대시보드')).toBeVisible();
    list = await checklist(page);
  }

  // 단계가 모두 끝나 준비 목록이 사라졌다
  for (const step of list.steps) expect(step.state, step.code).toBe('DONE');
  await page.goto(`${adminPath()}/`);
  await expect(h1(page, '대시보드')).toBeVisible();
  await expect(launch(page)).toHaveCount(0);

  // 첫 공지를 올린다
  const notice = `문을 열었습니다 ${test.info().project.name} ${Date.now().toString(36)}`;
  await (await menuLink(page, '팝업존', { exact: true })).click();
  await main(page).getByRole('link', { name: '새 공지' }).first().click();
  await page.getByRole('textbox', { name: /^제목/ }).fill(notice);
  await page.getByRole('textbox', { name: /^내용/ }).fill('새 누리집에서 소식을 전합니다.');
  await page.getByRole('textbox', { name: /^시작 날짜/ }).fill('2026-01-05');
  await page.getByRole('textbox', { name: /^시작 시각/ }).fill('09:00');
  await main(page).getByRole('button', { name: '저장', exact: true }).click();
  await expect(h1(page, '팝업존')).toBeVisible();
  await expect(main(page).getByRole('listitem').filter({ hasText: notice })).toBeVisible();

  // 방문자: 로그인하지 않은 브라우저의 첫 화면에서 공지를, 바닥글에서 처리방침을 본다
  // 기본 첫 화면은 미리 만든 HTML이고 공지는 화면이 받아 온다(사이트가 자기 첫 화면을 만들면 첫 HTML에 넣을 수 있다: 그 경우는 데모 사이트의 E2E가 본다)
  await visitor.goto('/');
  await expect(main(visitor).getByText(notice).first()).toBeVisible();
  await expect(visitor).toHaveTitle(new RegExp(SITE_NAME));
  await visitor
    .getByRole('contentinfo')
    .getByRole('link', { name: /개인정보 처리방침/ })
    .click();
  await expect(h1(visitor, /개인정보 처리방침/)).toBeVisible();
  await expect(main(visitor)).toContainText(POLICY_TEXT);
  await expectNoViolationsInThemes(visitor);

  // 검색엔진: robots.txt가 열려 있고, 첫 화면과 처리방침에 noindex가 없으며 처리방침이 sitemap에 있다
  const robots = await firstHtml(visitor, '/robots.txt');
  expect(robots).toMatch(/^User-agent: \*\nDisallow: \/api\/$/m);
  expect(robots).toContain('/sitemap.xml');
  // 서버는 만든 sitemap을 10분 둔다(`kasl.seo.sitemap-cache-ttl`). 그래서 시행하기 전에는 sitemap을 열지 않는다
  expect(await firstHtml(visitor, '/sitemap.xml')).toContain('/privacy<');
  for (const path of ['/', '/about', '/privacy']) {
    const response = await visitor.request.get(path);
    expect(response.status(), path).toBe(200);
    expect(await response.text(), path).not.toMatch(/<meta name="robots" content="noindex/);
    expect(response.headers()['x-robots-tag'], path).toBeUndefined();
  }

  // 공지를 내리면 방문자에게서도 사라진다(뒤에 도는 엔진이 빈 첫 화면에서 시작한다)
  await page.getByRole('button', { name: `${notice} 휴지통으로` }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: '휴지통으로 이동' }).click();
  await expect(main(page).getByRole('listitem').filter({ hasText: notice })).toHaveCount(0);
  // 첫 화면의 공지는 첫 HTML에 담겨 온다. 따로 불러오기를 기다리지 않는다
  await visitor.goto('/');
  await expect(main(visitor)).toContainText('홈페이지를 방문해 주셔서 감사합니다.');
  await expect(main(visitor)).not.toContainText(notice);
  await visitorContext.close();
});
