import { type Page, expect, test } from '@playwright/test';
import type { PolicyKind, PolicyKnownValues, PolicyQuestion } from '../src/api/types.ts';
import { catalogQuestions } from '../test/policy-questions-catalog.ts';
import {
  LOCALHOST,
  expectNoViolations,
  loggedInWorld,
  openForAxe,
  present,
  useTheme,
} from './auth-helpers.ts';
import { chooseOption } from './select-helpers.ts';

/*
 * 초안 작성 도우미의 질문 전체(가짜 서버는 질문 몇 개만 갖는다). 질문의 정의는 서버의 질문 목록 스냅숏에서 읽어 응답으로 주고,
 * 고를 수 있는 칸을 모두 펼친 채로 접근성과 좁은 화면을 본다.
 */

test.use({ baseURL: LOCALHOST });

/** 서버의 자료 파일이 보내는 모양의 예시 하나 */
const example = (
  id: string,
  vendor: string,
  label: string,
  cells: Record<string, string>,
): PolicyQuestion['examples'][number]['items'][number] => ({
  id,
  vendor,
  label,
  cells,
  notes: [
    {
      column: 'name' in cells ? 'name' : 'retention',
      text: '저장소를 만든 담당자에게 물어봐 주세요.',
    },
  ],
  choice: null,
  sources: ['https://example.com/a-long-address/for-the-published-terms-of-service'],
  checkedOn: '2026-12-25',
});

/** 업체 예시: 수탁자는 여러 개, 백업의 두 목록은 위치를 더 고르는 것 하나 */
const withExamples = (question: PolicyQuestion): PolicyQuestion => ({
  ...question,
  examples:
    question.id === 'trustees'
      ? [
          {
            field: 'rows',
            maxRows: 30,
            items: [
              example('server', '○○클라우드', '○○클라우드: 서버와 데이터베이스', {
                name: '주식회사 ○○클라우드',
                task: '서버와 데이터베이스의 제공',
              }),
              example('mail', '○○클라우드', '○○클라우드: 이메일 발송', {
                name: '주식회사 ○○클라우드',
                task: '이메일 발송',
              }),
              example('relay', 'Example Relay', 'Example Relay: 접속 중계와 보안', {
                name: 'Example Relay, Inc.',
                task: '접속 중계와 보안',
              }),
            ],
          },
        ]
      : question.id === 'overseas-backup'
        ? ['rows', 'record-rows'].map((field) => ({
            field,
            maxRows: 30,
            items: [
              {
                ...example('storage', '○○', '○○ 저장소', { recipient: 'Example Storage, Inc.' }),
                choice: {
                  label: '저장소의 위치나 관할',
                  help: '저장소의 위치에 따라 받는 나라가 다릅니다.',
                  options: [
                    { id: 'us', label: '관할을 미국(us)으로 지정', cells: { country: 'us' } },
                    { id: 'jp', label: '위치가 일본(jp)', cells: { country: 'jp' } },
                  ],
                },
              },
            ],
          }))
        : [],
});

/** 약관 도우미의 "이미 정한 항목". 회원을 받고 판매하지 않는 사이트다. 모양이 응답과 다르면 컴파일되지 않는다 */
const TERMS_VALUES: NonNullable<PolicyKnownValues['terms']> = {
  siteName: '데모재단',
  audience: 'MEMBERS',
  signupMode: 'approval',
  under14: 'guardian-consent',
  approvalRetention: 'P30D',
  dormantPurge: 'P1Y',
  comments: true,
  uploads: true,
  guestComments: false,
  sales: null,
};

async function routeQuestions(page: Page, kind: PolicyKind, planAgency: string | null = null) {
  await page.route('**/api/admin/policy-questions?*', async (route) => {
    await route.fulfill({
      json: {
        kind,
        questions: catalogQuestions()
          .filter((question) => question.kinds.includes(kind))
          .map(withExamples),
        known: {
          processorName: '데모재단',
          officer: null,
          officerTitleMissing: false,
          accessRequest: null,
          accessContactMissing: false,
          backupDays: '30',
          privacyRecords: 'P3Y',
          reportRecords: 'P1Y',
          accessLogDays: '90',
          aiProvider: 'anthropic',
          aiRecipient: null,
          aiTraining: null,
          aiRetention: null,
          trustees: [],
          plan:
            kind === 'INTERNAL_PLAN'
              ? {
                  adminAccounts: 3,
                  sessionIdleTimeout: 'PT15M',
                  domesticOnly: true,
                  allowOnly: false,
                  workHours: '월~금 09:00~18:00, 토·일은 쉬는 날',
                  trainingInterval: 'YEARLY',
                  trainingStart: 'BEFORE_ACCESS',
                  trainingMethods: ['ONLINE'],
                  incidentReport: false,
                  incidentReportReason: '영리를 목적으로 하지 않는 단체',
                }
              : null,
          terms: kind === 'TERMS' ? TERMS_VALUES : null,
        },
        planAgency,
        version: 0,
        updatedAt: null,
      },
    });
  });
}

/** 지금 단계(대화상자가 열려 있으면 그 안)의 라디오는 마지막 선택지("있습니다", "그 밖에" 등)를, 체크박스는 모두 골라 숨은 칸을 펼친다 */
async function expandAll(page: Page) {
  // 칸이 수십 개라 하나씩 브라우저를 오가며 누르면 단계마다 몇 초가 걸린다. 한 번에 넘겨 차례로 누른다
  const left = await page.evaluate(async () => {
    /** 펼쳐야 하는데 아직 고르지 않은 칸: 라디오는 이름마다 마지막 선택지, 체크박스는 전부 */
    const unchecked = () => {
      const inputs = [
        ...document.querySelectorAll<HTMLInputElement>(
          document.querySelector('[role="dialog"]') === null
            ? '[data-kasl-policy-question] input'
            : '[role="dialog"] input',
        ),
      ];
      const lastRadios = new Map(
        inputs.filter((input) => input.type === 'radio').map((radio) => [radio.name, radio]),
      );
      return [
        ...lastRadios.values(),
        ...inputs.filter((input) => input.type === 'checkbox'),
      ].filter((input) => !input.checked && !input.disabled);
    };
    // 누르면 새 칸이 생길 수 있어 남은 칸이 없을 때까지 되풀이한다. 누를 때마다 화면이 그려지기를 기다려 앞의 답을 잃지 않게 한다
    for (let round = 0; round < 200; round += 1) {
      const next = unchecked()[0];
      if (next === undefined) break;
      next.click();
      await new Promise((resolve) => setTimeout(resolve));
    }
    return unchecked().map((input) => input.name || input.id);
  });
  expect(left, '펼치지 못한 칸').toEqual([]);
  // 자동으로 적는 문장의 묶음을 펼치고, 문장 하나를 고치는 칸도 연다
  for (const cells of await page.locator('[data-kasl-policy-auto-cells]').all()) {
    await cells.locator('summary').click();
    await cells
      .getByRole('button', { name: /직접 수정$/u })
      .first()
      .click();
  }
}

/**
 * 지금 단계의 목록마다 항목을 추가하는 대화상자를 열어 칸을 모두 펼치고 본 뒤, 첫 글 칸만 적어 표에 추가한다. 표에는 더 입력할 것이
 * 남은 항목이 하나씩 보인다
 */
async function eachList(page: Page, look: (question: string) => Promise<void>) {
  const adds = page.locator('[data-kasl-policy-question] button', { hasText: /추가$/u });
  const dialog = page.getByRole('dialog');
  for (let at = 0; at < (await adds.count()); at += 1) {
    const add = adds.nth(at);
    const question = await add.evaluate(
      (button) =>
        button.closest('[data-kasl-policy-question]')?.getAttribute('data-kasl-policy-question') ??
        '',
    );
    await add.click();
    await expandAll(page);
    await look(question);
    await dialog.getByRole('textbox').first().fill('가나다라');
    await dialog.getByRole('button', { name: '표에 추가' }).click();
    await expect(dialog).toHaveCount(0);
    await expect(add).toBeFocused();
  }
}

/** 받는 업체를 적는 네 질문의 대화상자는 칸이 같다: axe는 하나만 본다(폭은 모두 본다) */
const SAME_DIALOG = ['overseas-hosting', 'overseas-relay', 'overseas-mail'];

const STEPS = { PRIVACY_POLICY: 6, INTERNAL_PLAN: 1, CHILD_PRIVACY: 1, TERMS: 1 } as const;

for (const kind of ['PRIVACY_POLICY', 'INTERNAL_PLAN', 'CHILD_PRIVACY', 'TERMS'] as const) {
  test.describe(`초안 작성 도우미의 질문 전체: ${kind}`, () => {
    const path =
      kind === 'TERMS'
        ? '/terms-documents/questions'
        : kind === 'INTERNAL_PLAN'
          ? '/internal-plan-documents/questions'
          : `/policy-documents/questions?kind=${kind}`;

    async function eachStep(
      page: Page,
      look: (step: number) => Promise<void>,
      lookDialog: (question: string) => Promise<void>,
      from = 1,
      to: number = STEPS[kind],
    ) {
      for (let step = 1; step <= to; step += 1) {
        if (step > 1) {
          await page.getByRole('button', { name: '다음 단계' }).click();
          await present(page, `[data-kasl-policy-step="${String(step)}"]`);
        }
        if (step < from) continue;
        await expandAll(page);
        await eachList(page, lookDialog);
        await look(step);
      }
    }

    for (const theme of ['light', 'dark'] as const) {
      // axe는 긴 단계마다 몇 초가 걸린다. 한 테스트에 모든 단계를 넣지 않고 세 단계씩 나눈다
      for (let from = 1; from <= STEPS[kind]; from += 3) {
        const to = Math.min(from + 2, STEPS[kind]);
        test(`${theme} 테마: ${String(from)}~${String(to)}단계의 모든 칸을 펼쳐도 axe 위반이 없다`, async ({
          page,
        }) => {
          await useTheme(page, theme);
          await routeQuestions(page, kind);
          await openForAxe(page, path);
          await present(page, '[data-kasl-policy-question]');
          await eachStep(
            page,
            async () => {
              await expectNoViolations(page);
            },
            async (question) => {
              if (!SAME_DIALOG.includes(question)) await expectNoViolations(page);
            },
            from,
            to,
          );
        });
      }
    }

    test('폭 320px에서 모든 칸을 펼쳐도 가로로 넘치지 않는다', async ({ page }) => {
      await page.setViewportSize({ width: 320, height: 800 });
      await routeQuestions(page, kind);
      await loggedInWorld(page);
      await page.goto(path);
      await present(page, '[data-kasl-policy-question]');
      await eachStep(
        page,
        async (step) => {
          await expectNoOverflow(page, `${String(step)}단계`);
        },
        async (question) => {
          await expectNoOverflow(page, `${question}의 대화상자`);
        },
      );
    });
  });
}

for (const [name, size] of [
  ['폭 320px', { width: 320, height: 640 }],
  ['200% 확대한 노트북 화면', { width: 640, height: 400 }],
  ['넓은 화면', { width: 1280, height: 900 }],
] as const) {
  test(`${name}: 사이트 밖에서 받는 개인정보를 대화상자에서 두 개 추가하면 표에 보이고, 고치고 삭제해도 초점이 표에 남는다`, async ({
    page,
  }) => {
    const shot = (file: string) => page.screenshot({ path: test.info().outputPath(file) });
    await page.setViewportSize(size);
    await routeQuestions(page, 'PRIVACY_POLICY');
    await openForAxe(
      page,
      '/policy-documents/questions?kind=PRIVACY_POLICY&question=other-processing',
    );
    const question = page.locator('[data-kasl-policy-question="other-processing"]');
    await question.getByRole('radio', { name: '있습니다' }).check();
    await question.screenshot({ path: test.info().outputPath('1-empty.png') });
    const add = question.getByRole('button', { name: /추가$/u });
    const dialog = page.getByRole('dialog');
    const cell = (label: RegExp) => dialog.getByRole('textbox', { name: label });
    const basis = dialog.getByRole('radiogroup', { name: /^법적 근거/u });

    // 끝까지 적은 항목과, 근거 법령을 비워 둔 항목
    await add.click();
    await expect(cell(/^처리 목적/u)).toBeFocused();
    await shot('2-dialog.png');
    // 칸이 많아 스크롤되는 대화상자여도 [표에 추가]는 처음부터 보인다. 낮은 창에서는 버튼 줄이 칸을 가리지 않게 끝에 둔다
    if (size.height >= 480) {
      await expect(dialog.getByRole('button', { name: '표에 추가' })).toBeInViewport({ ratio: 1 });
    }
    await cell(/^처리 목적/u).fill('행사 참가 신청 접수와 안내');
    await cell(/^처리 항목/u).fill('이름, 전화번호, 이메일 주소, 참가를 원하는 날짜');
    await basis.getByRole('radio', { name: /^신청이나 주문/u }).check();
    await cell(/^보유 기간/u).fill('행사가 끝난 뒤 1년');
    await page.keyboard.press('Enter');
    await expect(dialog).toHaveCount(0);
    await expect(add).toBeFocused();
    await page.keyboard.press('Enter');
    await cell(/^처리 목적/u).fill('기부금 영수증 발급');
    await cell(/^처리 항목/u).fill('이름, 주민등록번호');
    await basis.getByRole('radio', { name: /^법에서 보관/u }).check();
    await cell(/^보유 기간/u).fill('5년');
    await dialog.getByRole('button', { name: '표에 추가' }).click();
    const rows = question.getByRole('table').getByRole('row');
    await expect(rows).toHaveCount(3);
    await expect(rows.nth(1)).toContainText('입력 완료');
    await expect(rows.nth(2)).toContainText('입력할 항목 있음');
    await expect(rows.nth(2)).toContainText('근거 법령과 조문');
    await expectNoOverflow(page);
    await expectNoViolations(page);
    await question.screenshot({ path: test.info().outputPath('3-table.png') });

    // [수정]은 채울 칸으로 데려가고, 입력한 뒤 취소하면 묻는다
    await rows.nth(2).getByRole('button', { name: /수정$/u }).click();
    await expect(cell(/^근거 법령과 조문/u)).toBeFocused();
    await cell(/^근거 법령과 조문/u).fill('소득세법 제160조의3');
    await expectNoOverflow(page);
    await shot('4-edit.png');
    await dialog.getByRole('button', { name: '취소' }).click();
    await dialog.getByRole('button', { name: '계속 입력' }).click();
    await dialog.getByRole('button', { name: '표에 반영' }).click();
    await expect(rows.nth(2)).toContainText('입력 완료');
    await expect(rows.nth(2).getByRole('button', { name: /수정$/u })).toBeFocused();

    await rows.nth(1).getByRole('button', { name: /삭제$/u }).click();
    await expect(rows).toHaveCount(2);
    await expect(rows.nth(1).getByRole('button', { name: /수정$/u })).toBeFocused();
    await rows.nth(1).getByRole('button', { name: /삭제$/u }).click();
    await expect(add).toBeFocused();
  });
}

test('미리보기를 받아 답한 수를 보여도 아래의 질문이 밀리지 않는다', async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 900 });
  await routeQuestions(page, 'PRIVACY_POLICY');
  let release = () => {};
  const released = new Promise<void>((resolve) => {
    release = resolve;
  });
  await page.route('**/api/admin/policy-questions/preview', async (route) => {
    await released;
    await route.fallback();
  });
  await openForAxe(page, '/policy-documents/questions?kind=PRIVACY_POLICY');
  const first = page.locator('[data-kasl-policy-question]').first();
  await expect(first).toBeVisible();
  const progress = page.locator('[data-kasl-policy-progress]');
  await expect(progress).toHaveCount(0);
  const top = () => first.evaluate((element) => element.getBoundingClientRect().top + scrollY);
  const before = await top();
  release();
  await expect(progress).toBeVisible();
  expect(await top()).toBe(before);
});

test('국외 이전의 항목은 표에서 구분되고, 저장할 때 오류가 난 항목은 표에 글로 알리며 [수정]으로 간다', async ({
  page,
}) => {
  await page.setViewportSize({ width: 1280, height: 900 });
  await routeQuestions(page, 'PRIVACY_POLICY');
  await page.route('**/api/admin/policy-questions', async (route) => {
    await route.fulfill({
      status: 400,
      contentType: 'application/problem+json',
      json: {
        type: 'about:blank',
        title: '입력한 내용을 확인해 주세요.',
        status: 400,
        code: 'validation',
        errors: [
          {
            field: 'answers.overseas-mail.rows[0].contact',
            message: '작성할 자리의 표시인 대괄호는 적을 수 없습니다.',
          },
        ],
      },
    });
  });
  await openForAxe(page, '/policy-documents/questions?kind=PRIVACY_POLICY&question=overseas-mail');
  const question = page.locator('[data-kasl-policy-question="overseas-mail"]');
  await question.getByRole('radio', { name: '예' }).check();
  await question.getByRole('button', { name: /추가$/u }).click();
  const dialog = page.getByRole('dialog');
  await dialog.getByRole('textbox', { name: /^받는 업체의 이름/u }).fill('Example Mail, Inc.');
  await dialog.getByRole('textbox', { name: /^받는 업체의 연락처/u }).fill('[연락처]');
  await chooseOption(dialog.getByRole('combobox', { name: /^받는 나라/u }), { label: '미국' });
  await page.screenshot({ path: test.info().outputPath('1-dialog.png') });
  await dialog.getByRole('button', { name: '표에 추가' }).click();
  await page.getByRole('button', { name: '임시 저장' }).click();
  const edit = question.getByRole('button', { name: /수정$/u });
  await expect(edit).toBeFocused();
  await expect(question.getByRole('table')).toContainText(
    '받는 업체의 연락처: 작성할 자리의 표시인 대괄호는',
  );
  await expectNoViolations(page);
  await question.screenshot({ path: test.info().outputPath('2-error.png') });
  await page.keyboard.press('Enter');
  const contact = dialog.getByRole('textbox', { name: /^받는 업체의 연락처/u });
  await expect(contact).toBeFocused();
  await expect(contact).toHaveAttribute('aria-invalid', 'true');
  await contact.fill('privacy@mail.example');
  await dialog.getByRole('button', { name: '표에 반영' }).click();
  await expect(question.getByRole('table')).not.toContainText('대괄호');
});

/** 화면이 좁은 창의 폭을 넘지 않는지 */
async function expectNoOverflow(page: Page, where?: string) {
  const over = await page.evaluate(() => {
    const dialog = document.querySelector('[role="dialog"]');
    return Math.max(
      document.documentElement.scrollWidth - document.documentElement.clientWidth,
      dialog === null ? 0 : dialog.scrollWidth - dialog.clientWidth,
    );
  });
  expect(over, where).toBeLessThanOrEqual(0);
}

for (const [name, size] of [
  ['폭 320px', { width: 320, height: 640 }],
  ['200% 확대한 노트북 화면', { width: 640, height: 400 }],
  ['넓은 화면', { width: 1280, height: 900 }],
] as const) {
  test(`${name}: 수탁자의 예시를 대화상자에서 키보드로 여러 개 선택해 한 번에 채운다`, async ({
    page,
  }) => {
    await page.setViewportSize(size);
    await routeQuestions(page, 'PRIVACY_POLICY');
    await openForAxe(page, '/policy-documents/questions?kind=PRIVACY_POLICY&question=trustees');
    const question = page.locator('[data-kasl-policy-question="trustees"]');
    await expect(question.locator('[data-kasl-policy-examples-hint]')).toContainText(
      '○○클라우드, Example Relay',
    );
    await question.screenshot({ path: test.info().outputPath('1-hint.png') });
    await question.getByRole('radio', { name: /^수탁자가 있습니다/u }).check();
    const opener = question.getByRole('button', { name: /예시로 채우기$/u });
    await opener.focus();
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog');
    await expect(
      dialog.getByRole('checkbox', { name: '○○클라우드: 서버와 데이터베이스' }),
    ).toBeFocused();
    await page.screenshot({ path: test.info().outputPath('2-dialog.png') });
    await page.keyboard.press('Space');
    await dialog.getByRole('checkbox', { name: 'Example Relay: 접속 중계와 보안' }).check();
    await expectNoOverflow(page);
    await expectNoViolations(page);
    await page.screenshot({ path: test.info().outputPath('3-picked.png') });
    // 선택한 것이 있으면 닫기 전에 묻는다
    await page.keyboard.press('Escape');
    await dialog.getByRole('button', { name: '저장하지 않고 닫기' }).click();
    await expect(opener).toBeFocused();
    await expect(question.locator('[data-kasl-policy-row]')).toHaveCount(0);

    await opener.click();
    await dialog.getByRole('checkbox', { name: '○○클라우드: 서버와 데이터베이스' }).check();
    await dialog.getByRole('checkbox', { name: 'Example Relay: 접속 중계와 보안' }).check();
    await dialog.getByRole('button', { name: '선택한 예시로 채우기' }).click();
    await expect(dialog).toHaveCount(0);
    await expect(question.locator('[data-kasl-policy-row]')).toHaveCount(2);
    await expect(question.getByRole('button', { name: /^1번째 수탁자.*수정$/u })).toBeFocused();
    await question.locator('[data-kasl-policy-example-result] summary').click();
    await expectNoOverflow(page);
    await expectNoViolations(page);
    await question.screenshot({ path: test.info().outputPath('4-filled.png') });
    await opener.click();
    await expect(
      dialog.getByRole('checkbox', { name: '○○클라우드: 서버와 데이터베이스' }),
    ).toBeDisabled();
    await expectNoViolations(page);
  });
}

test('백업의 예시는 위치를 선택해 표에 추가하고 그 항목의 [수정]이 직접 적을 첫 칸으로 데려가며, 자동 문장을 고치고 되돌린다', async ({
  page,
}) => {
  await page.setViewportSize({ width: 320, height: 800 });
  await routeQuestions(page, 'PRIVACY_POLICY');
  await openForAxe(
    page,
    '/policy-documents/questions?kind=PRIVACY_POLICY&question=overseas-backup',
  );
  const question = page.locator('[data-kasl-policy-question="overseas-backup"]');
  await expect(question.locator('[data-kasl-policy-examples-hint]')).toHaveCount(2);
  await question.screenshot({ path: test.info().outputPath('1-hint.png') });
  await question.getByRole('radio', { name: '예' }).first().check();
  await question.getByRole('button', { name: /예시로 채우기$/u }).click();
  const dialog = page.getByRole('dialog');
  const fill = dialog.getByRole('button', { name: '이 예시로 채우기' });
  const where = dialog.getByRole('combobox', { name: /^저장소의 위치나 관할/u });
  await fill.click();
  await expect(where).toBeFocused();
  await expect(where).toHaveAttribute('aria-invalid', 'true');
  await expectNoOverflow(page);
  await expectNoViolations(page);
  await page.screenshot({ path: test.info().outputPath('2-error.png') });
  await chooseOption(where, { label: '관할을 미국(us)으로 지정' });
  await fill.click();
  await expect(question.getByRole('table')).toContainText('Example Storage, Inc.');
  await expect(question.getByRole('button', { name: /수정$/u })).toBeFocused();
  await question.screenshot({ path: test.info().outputPath('3-filled.png') });
  await page.keyboard.press('Enter');
  await expect(dialog.getByRole('textbox', { name: /^받는 업체의 연락처/u })).toBeFocused();

  // 자동으로 적는 문장을 고치고 되돌린다
  const cells = dialog.locator('[data-kasl-policy-auto-cells]');
  await cells.locator('summary').click();
  await cells.getByRole('button', { name: /보내는 정보 직접 수정$/u }).click();
  await expect(cells.getByRole('textbox', { name: /^보내는 정보/u })).toBeFocused();
  await expectNoViolations(page);
  await cells.getByRole('button', { name: /보내는 정보 자동 문장으로 되돌리기$/u }).click();
  await expect(cells.getByRole('button', { name: /보내는 정보 직접 수정$/u })).toBeFocused();
});

test('수탁자는 없고 운영은 맡겼다고 답하면 두 도우미 모두 어긋난다고 알리고, 링크로 고칠 질문에 간다', async ({
  page,
}) => {
  const alert = page.locator('[data-kasl-policy-agency-mismatch]');
  // 처리방침 도우미: 운영을 맡겼다는 답은 내부 관리계획에 이미 저장돼 있다
  await routeQuestions(page, 'PRIVACY_POLICY', 'agency');
  await openForAxe(page, '/policy-documents/questions?kind=PRIVACY_POLICY&question=trustees');
  const trustees = page.locator('[data-kasl-policy-question="trustees"]');
  await expect(trustees).toBeVisible();
  await expect(alert).toHaveCount(0);
  await trustees.getByRole('radio').first().check();
  await expect(alert).toBeVisible();
  await expectNoViolations(page);

  // 내부 관리계획 도우미: 두 질문이 한 화면에 있다. 이 화면에서 고른 답으로 알리고, 경고의 버튼이 고칠 질문으로 간다
  await routeQuestions(page, 'INTERNAL_PLAN');
  await page.goto('/internal-plan-documents/questions?question=trustees');
  await expect(trustees).toBeVisible();
  await trustees.getByRole('radio').first().check();
  await expect(alert).toHaveCount(0);
  const agency = page.locator('[data-kasl-policy-question="plan-agency"]');
  await agency.getByRole('radio', { name: '맡겼습니다' }).check();
  await expect(alert).toBeVisible();
  await expectNoViolations(page);
  await page.getByRole('button', { name: '수탁자 질문으로 가기' }).click();
  await expect(trustees.getByRole('radio').first()).toBeFocused();
  await expect(alert).toBeVisible();
  // 수탁자가 없으면 재수탁자를 묻지 않는다. 경고를 보고 수탁자를 적기로 하면 경고가 사라지고 재수탁자를 묻는다
  const subcontract = page.locator('[data-kasl-policy-question="subcontract"]');
  await expect(subcontract).toHaveCount(0);
  await trustees.getByRole('radio', { name: /^수탁자가 있습니다/u }).check();
  await expect(alert).toHaveCount(0);
  await expect(subcontract).toBeVisible();
  const dialog = page.getByRole('dialog');
  const trusteeName = dialog.getByRole('textbox', { name: /^수탁자 이름/u });
  await trustees.getByRole('button', { name: '수탁자 추가' }).click();
  await trusteeName.fill('가나클라우드');
  await dialog.getByRole('button', { name: '표에 추가' }).click();
  await subcontract.getByRole('radio', { name: '있습니다', exact: true }).check();
  await subcontract.getByRole('button', { name: '직접 적는 재수탁자 추가' }).click();
  const chosen = dialog.getByRole('combobox', { name: /^수탁자 이름/u });
  await expect(chosen).toBeFocused();
  await chooseOption(chosen, '가나클라우드');
  await dialog.getByRole('button', { name: '표에 추가' }).click();
  // 고른 뒤에 업체 이름을 고치면 표와 그 칸에서 알린다
  await trustees.getByRole('button', { name: /수정$/u }).click();
  await trusteeName.fill('가나다클라우드');
  await dialog.getByRole('button', { name: '표에 반영' }).click();
  await expect(subcontract.getByRole('table').last()).toContainText('수정할 항목 있음');
  await expectNoViolations(page);
  await subcontract.getByRole('button', { name: /수정$/u }).click();
  await expect(chosen).toBeFocused();
  await expect(chosen).toHaveAttribute('aria-invalid', 'true');
  await expect(chosen).toContainText('가나클라우드(수탁자 목록에 없음)');
  await expectNoViolations(page);
});

test('내부 관리계획 도우미: 이미 정한 항목을 펼치고 하기로 하는 일이 모두 보여도 폭 320px에 맞고 axe 위반이 없다', async ({
  page,
}) => {
  await page.setViewportSize({ width: 320, height: 800 });
  await routeQuestions(page, 'INTERNAL_PLAN');
  await openForAxe(page, '/internal-plan-documents/questions');
  await present(page, '[data-kasl-policy-question]');
  await page.locator('[data-kasl-policy-known] summary').click();
  await expect(page.getByRole('heading', { name: '관리자 계정과 접속' })).toBeVisible();
  await page.getByRole('radio', { name: '혼자 운영합니다' }).check();
  await page.getByRole('radio', { name: '맡겼습니다' }).check();
  await page.getByRole('radio', { name: '우리 건물 안(전산실 등)' }).check();
  const duties = page.getByRole('region', {
    name: '이 계획을 시행하면 기관이 하기로 하는 일',
  });
  await expect(duties.getByRole('listitem')).toHaveCount(10);
  const over = await page.evaluate(
    () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
  );
  expect(over).toBeLessThanOrEqual(0);
  await expectNoViolations(page);
});

test('도움말 (?) 버튼과 [관련 법령]은 글줄의 가운데에 놓인다', async ({ page }) => {
  for (const width of [1280, 320]) {
    await page.setViewportSize({ width, height: 900 });
    await loggedInWorld(page);
    await page.goto('/site-settings?tab=privacy');
    await present(page, '[data-kasl-legal-basis]');
    // 화면의 모든 도움말 문단과 체크박스 레이블에서 버튼과 그 줄의 글자를 비교한다
    const rows = page
      .getByRole('main')
      .locator('p:has(button), [data-kasl-field] > div:has(> input[type="checkbox"]):has(button)');
    await expect(rows.filter({ visible: true }).first()).toBeVisible();
    const measured = await rows.evaluateAll((paragraphs) =>
      paragraphs
        .filter((paragraph) => paragraph.getClientRects().length > 0)
        .flatMap((paragraph) => {
          const walker = document.createTreeWalker(paragraph, NodeFilter.SHOW_TEXT);
          const lines: DOMRect[] = [];
          while (walker.nextNode()) {
            const node = walker.currentNode;
            if (node.parentElement?.closest('button') !== null) continue;
            const range = document.createRange();
            range.selectNodeContents(node);
            lines.push(...range.getClientRects());
          }
          return [...paragraph.querySelectorAll('button')].flatMap((button) => {
            const box = button.getBoundingClientRect();
            const middle = (box.top + box.bottom) / 2;
            // 버튼이 다음 줄로 넘어가 같은 줄에 글이 없으면 비교하지 않는다
            const line = lines.find((rect) => rect.top <= middle && middle <= rect.bottom);
            if (line === undefined) return [];
            return [
              {
                text: paragraph.textContent.slice(0, 30),
                off: Math.abs(middle - (line.top + line.bottom) / 2),
              },
            ];
          });
        }),
    );
    // 비교한 것이 없어 저절로 통과하지 않게 한다. 좁은 화면에서는 버튼만 다음 줄로 넘어간 문단이 빠져 수가 적다
    expect(measured.length, `${String(width)}px`).toBeGreaterThanOrEqual(3);
    expect(measured.filter((item) => item.off > 1.5)).toEqual([]);
  }
});
