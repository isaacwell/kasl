import { type Locator, type Page, expect, test } from '@playwright/test';
import { catalogQuestions } from '../test/policy-questions-catalog.ts';
import { LOCALHOST, actionStatus, h1, openLoggedIn, openTab } from './auth-helpers.ts';
import { PDF, png } from './file-fixtures.ts';
import { chooseOption } from './select-helpers.ts';

/*
 * 누른 버튼이 사라지는 동작 뒤의 초점 (KWCAG 6.1.2). 그대로 두면 초점이 문서 처음(body)으로 떨어져, 키보드 사용자는 처음부터 다시
 * 와야 하고 화면 낭독기는 자리를 잃는다.
 * - 저장하면 새 버전으로 통째로 다시 그리는 폼: 새 화면의 같은 버튼(없으면 그 구역의 제목)
 * - 저장하기 전에 행을 빼는 폼: 다음 행(없으면 앞 행, 그것도 없으면 더하는 버튼)
 */

test.use({ baseURL: LOCALHOST });

const main = (page: Page) => page.getByRole('main');

/** 키보드로 누른다 */
async function press(button: Locator): Promise<void> {
  await button.focus();
  await button.press('Enter');
}

/** 초점이 그 요소로 가고, 뒤늦게 다시 그려도 그대로인지 본다 */
async function expectKept(page: Page, target: Locator): Promise<void> {
  await expect(target).toBeFocused();
  // 다시 불러온 내용이 그려질 차례(타이머와 두 화면)를 보낸 뒤에도 남아 있어야 한다
  await page.evaluate(
    () =>
      new Promise((resolve) => {
        setTimeout(() => requestAnimationFrame(() => requestAnimationFrame(resolve)), 50);
      }),
  );
  await expect(target).toBeFocused();
}

/** 사유 대화상자에 사유를 적고 확인 버튼(맨 뒤)을 키보드로 누른다 */
async function confirmWithReason(page: Page, reason: string): Promise<void> {
  const dialog = page.getByRole('dialog');
  await dialog.getByRole('textbox', { name: /사유/ }).fill(reason);
  await press(dialog.getByRole('button').last());
  await expect(dialog).toHaveCount(0);
}

/** 그 요청을 버전 충돌(409)로 답한다 */
async function conflictOn(page: Page, method: string, url: RegExp): Promise<void> {
  await page.route(url, async (route) => {
    if (route.request().method() !== method) {
      await route.fallback();
      return;
    }
    await route.fulfill({
      status: 409,
      contentType: 'application/problem+json',
      json: { status: 409, code: 'conflict', detail: '다른 곳에서 먼저 수정했습니다.' },
    });
  });
}

test.describe('저장하면 다시 그리는 폼', () => {
  test('계정 정보를 저장하면 저장 버튼에, 정지하면 구역 제목에, 재설정 링크를 보내면 누른 버튼에 초점이 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/accounts/2', { reauthenticated: true });
    const edit = main(page).getByRole('region', { name: '정보 수정' });
    await edit.getByRole('textbox', { name: /^이름/ }).fill('이담당 수정');
    const save = edit.getByRole('button', { name: '수정 내용 저장' });
    await press(save);
    await confirmWithReason(page, '이름을 바로잡음');
    await expect(h1(page, '계정: 이담당 수정')).toBeVisible();
    await expectKept(page, save);

    await openTab(page, '로그인 링크와 로그인 상태');
    const reset = main(page).getByRole('button', { name: '재설정 링크 발급' });
    await press(reset);
    await confirmWithReason(page, '기기를 잃어버림');
    await expectKept(page, reset);

    await openTab(page, '역할과 정지');
    const access = main(page).getByRole('region', { name: '정지와 정지 해제' });
    await press(access.getByRole('button', { name: '계정 정지' }));
    await confirmWithReason(page, '퇴직');
    await expect(access.getByRole('button', { name: '계정 정지', exact: true })).toHaveCount(0);
    await expectKept(page, access.getByRole('heading', { name: '정지와 정지 해제' }));
  });

  test('역할을 저장하면 초점이 저장 버튼에 남는다', async ({ page }) => {
    await openLoggedIn(page, '/roles/2', { reauthenticated: true });
    await main(page).getByRole('textbox', { name: /설명/ }).first().fill('바꾼 설명');
    const save = main(page).getByRole('button', { name: '역할 저장' });
    await press(save);
    await confirmWithReason(page, '설명을 바로잡음');
    await expect(actionStatus(page, /역할을 저장했습니다/)).toBeInViewport();
    await expectKept(page, save);
  });

  test('접수의 상태를 바꾸면 그 버튼에, 답변을 등록하면 이름이 [답변 수정]으로 바뀐 같은 버튼에 초점이 남는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/forms/contact/1');
    await chooseOption(page.getByRole('combobox', { name: '처리 상태' }), { label: '종료' });
    const change = page.getByRole('button', { name: '상태 변경' });
    await press(change);
    await expect(actionStatus(page, /접수 1번/)).toBeInViewport();
    await expectKept(page, change);

    const reply = page.getByRole('region', { name: '답변', exact: true });
    await reply.getByRole('textbox').fill('다음 주에 열립니다.');
    await press(reply.getByRole('button', { name: '답변 등록' }));
    await expectKept(page, reply.getByRole('button', { name: '답변 수정' }));
  });

  test('용어집을 저장하면 초점이 저장 버튼에 남는다', async ({ page }) => {
    await openLoggedIn(page, '/ai/glossary', { ai: 'on' });
    await page.getByRole('textbox', { name: '1번 원문 용어' }).fill('큰 행사');
    const save = main(page).getByRole('button', { name: '저장', exact: true });
    await press(save);
    await expect(main(page).getByText(/에 용어집을 저장했습니다\.$/)).toBeVisible();
    await expectKept(page, save);
  });

  test('접근성 인증 정보를 저장하면 초점이 저장 버튼에 남는다', async ({ page }) => {
    await openLoggedIn(page, '/accessibility-mark', { accessibilityMark: 'shown' });
    await page.getByRole('textbox', { name: /^인증 범위/ }).fill('https://www.example.or.kr/new');
    const save = main(page).getByRole('button', { name: '저장', exact: true });
    await press(save);
    await expect(page.locator('[data-kasl-action-status="done"]')).toBeVisible();
    await expectKept(page, save);
  });

  test('제공 기록을 수정하면 상세로 돌아가고 초점이 제목으로 간다', async ({ page }) => {
    await openLoggedIn(page, '/privacy-provisions/4/edit', { reauthenticated: true });
    await main(page).getByRole('textbox', { name: /^목적/ }).fill('생활체육 실적 보고(수정)');
    await main(page)
      .getByRole('textbox', { name: /^수정 사유/ })
      .fill('목적을 바로잡음');
    const save = main(page).getByRole('button', { name: '수정 내용 저장' });
    await press(save);
    await expect(page.getByRole('region', { name: '알림', exact: true })).toContainText(
      '제공 기록 4번을 수정했습니다.',
    );
    await expectKept(
      page,
      page.getByRole('heading', { level: 1, name: '제공 기록 4번', exact: true }),
    );
  });

  test('제공받는 자 항목을 수정하면 상세로 돌아가고 초점이 제목으로 간다', async ({ page }) => {
    await openLoggedIn(page, '/privacy-provisions/recipients/1/edit', { reauthenticated: true });
    await main(page)
      .getByRole('textbox', { name: /제공받는 자의 이용 목적/ })
      .fill('자원봉사 실적 보고(수정)');
    await main(page)
      .getByRole('textbox', { name: /^수정 사유/ })
      .fill('목적을 바로잡음');
    const save = main(page).getByRole('button', { name: '수정 내용 저장' });
    await press(save);
    await expect(page.getByRole('region', { name: '알림', exact: true })).toContainText(
      '데모손해보험 항목을 수정했습니다.',
    );
    await expectKept(
      page,
      page.getByRole('heading', { level: 1, name: '데모손해보험', exact: true }),
    );
  });

  test('제공받는 자 항목을 끝내면 초점이 끝난 기록의 제목으로 간다', async ({ page }) => {
    await openLoggedIn(page, '/privacy-provisions/recipients/1', { reauthenticated: true });
    await press(main(page).getByRole('button', { name: '이 항목 끝내기' }));
    const dialog = page.getByRole('dialog');
    await dialog.getByRole('textbox', { name: /사유/ }).fill('계약이 끝남');
    await press(dialog.getByRole('button').last());
    await expect(dialog).toHaveCount(0);
    const ended = main(page).getByRole('region', { name: '끝난 항목입니다' });
    await expect(ended).toContainText('계약이 끝남');
    await expectKept(page, ended.getByRole('heading', { name: '끝난 항목입니다' }));
  });

  test('열람 답변의 안내 문구 설정을 바꿔 저장하면 초점이 저장 버튼에 남는다', async ({ page }) => {
    await openLoggedIn(page, '/site-settings?tab=privacy', { reauthenticated: true });
    await main(page)
      .getByRole('radio', { name: '위 안내 문구를 누구에게나 항상 안내합니다' })
      .check();
    const save = main(page).getByRole('button', { name: '안내 문구 설정 저장' });
    await press(save);
    await expect(main(page).getByText(/에 안내 문구 설정을 저장했습니다/)).toBeVisible();
    await expectKept(page, save);
  });

  test('관리자 화면의 대표 색을 저장하면 저장 버튼에, 기본값으로 되돌리면 구역 제목에 초점이 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/site-settings');
    const section = main(page).getByRole('region', { name: '관리자 화면 모양' });
    await section.getByText(/대표 색 보기·변경/).click();
    await section.getByRole('textbox', { name: /^대표 색(?! 팔레트)/ }).fill('#7a1fa2');
    const save = section.getByRole('button', { name: '대표 색 저장' });
    await expect(save).not.toHaveAttribute('aria-disabled', 'true');
    await press(save);
    const reset = section.getByRole('button', { name: '기본값으로 되돌리기' });
    await expect(reset).toBeVisible();
    await expectKept(page, save);

    await press(reset);
    await expect(reset).toHaveCount(0);
    await expectKept(page, section.getByRole('heading', { level: 2, name: '관리자 화면 모양' }));
  });
});

test.describe('[최신 내용 다시 불러오기]', () => {
  for (const [name, path, url, save] of [
    ['처리방침 초안', '/policy-documents/3', /\/api\/admin\/policy-documents\/3$/, '저장'],
    [
      '초안 작성 도우미',
      '/internal-plan-documents/questions',
      /\/api\/admin\/policy-questions(\?.*)?$/,
      '임시 저장',
    ],
    ['게시글', '/board-posts/4', /\/api\/admin\/board-posts\/4$/, '저장'],
  ] as const) {
    test(`${name}: 안내가 사라지면 초점이 본문으로 간다`, async ({ page }) => {
      await openLoggedIn(page, path, { policies: 'draft' });
      await conflictOn(page, 'PUT', url);
      if (name !== '초안 작성 도우미') {
        // 편집기를 아직 불러오는 중이면 저장을 보내지 않는다
        await expect(page.getByRole('textbox', { name: '본문' })).toBeVisible();
      }
      await press(main(page).getByRole('button', { name: save, exact: true }).first());
      const reload = main(page).getByRole('button', { name: '최신 내용 다시 불러오기' });
      await press(reload.first());
      await expect(reload).toHaveCount(0);
      await expectKept(page, main(page));
    });
  }
});

test.describe('저장하기 전에 빼는 행', () => {
  test('용어집: 다음 행의 첫 칸, 마지막 행이면 앞 행, 모두 빼면 [행 추가]', async ({ page }) => {
    await openLoggedIn(page, '/ai/glossary', { ai: 'on' });
    const add = main(page).getByRole('button', { name: '행 추가' });
    const term = (number: number) => page.getByRole('textbox', { name: `${number}번 원문 용어` });
    const remove = (number: number) => page.getByRole('button', { name: `${number}번 행 삭제` });
    for (const word of ['강좌', '대관']) {
      await press(add);
      await page.keyboard.type(word);
    }
    await expect(term(3)).toHaveValue('대관');

    await press(remove(1));
    await expect(term(1)).toHaveValue('강좌');
    await expectKept(page, term(1));

    await press(remove(2));
    await expectKept(page, term(1));

    await press(remove(1));
    await expectKept(page, add);
  });

  test('제공 기록의 대상 정보주체', async ({ page }) => {
    await openLoggedIn(page, '/privacy-provisions/new', { reauthenticated: true });
    await main(page).getByRole('radio', { name: '그 밖의 목적 외 이용·제공' }).check();
    const add = main(page).getByRole('button', { name: '대상 정보주체 추가' });
    await press(add);
    await press(add);
    await press(main(page).getByRole('button', { name: '대상 정보주체 1 제거' }));
    const scope = main(page).getByRole('group', { name: '대상 정보주체 1', exact: true });
    await expectKept(page, scope.getByRole('radio').first());
    await press(main(page).getByRole('button', { name: '대상 정보주체 1 제거' }));
    await expectKept(page, add);
  });

  test('본인 확인 요청 기록', async ({ page }) => {
    await openLoggedIn(page, '/privacy-requests/1');
    await main(page).getByRole('button', { name: '확인되지 않아 종결', exact: true }).click();
    await press(main(page).getByRole('button', { name: '확인 요청 기록 추가' }));
    await press(main(page).getByRole('button', { name: '확인 요청 2 삭제' }));
    await expectKept(page, page.getByLabel(/확인 요청 1의 요청한 날/).and(page.locator('input')));
  });

  test('기관 요청의 붙임 서류', async ({ page }) => {
    await openLoggedIn(page, '/legal-requests/new');
    await chooseOption(main(page).getByRole('combobox', { name: /^근거/ }), 'COPYRIGHT_TAKEDOWN');
    const files = main(page).getByRole('group', { name: /^붙임 서류/ });
    await files.locator('input[type="file"]').setInputFiles([
      { name: '가.pdf', mimeType: 'application/pdf', buffer: PDF },
      { name: '나.pdf', mimeType: 'application/pdf', buffer: PDF },
    ]);
    await press(files.getByRole('button', { name: /가\.pdf/ }));
    await expectKept(page, files.getByRole('button', { name: /나\.pdf/ }));
    await press(files.getByRole('button', { name: /나\.pdf/ }));
    await expectKept(page, files.locator('[data-kasl-pick]'));
  });

  test('문서 첨부: 올리지 못한 파일의 안내를 닫음', async ({ page }) => {
    await page.goto('/');
    const field = page.getByRole('group', { name: '첨부 파일', exact: true });
    await field.locator('input[type="file"]').setInputFiles([
      { name: 'a.html', mimeType: 'text/html', buffer: Buffer.from('<p>x</p>') },
      { name: 'b.html', mimeType: 'text/html', buffer: Buffer.from('<p>x</p>') },
    ]);
    await press(field.getByRole('button', { name: 'a.html 안내 닫기' }));
    await expectKept(page, field.getByRole('button', { name: 'b.html 안내 닫기' }));
    await press(field.getByRole('button', { name: 'b.html 안내 닫기' }));
    await expectKept(page, field.locator('[data-kasl-pick]'));
  });

  test('이미지: [줄여서 업로드]와 [취소]', async ({ page }) => {
    await page.goto('/');
    const field = page.getByRole('group', { name: /본문 이미지/ });
    await field
      .locator('input[type="file"]')
      .setInputFiles({ name: 'large.png', mimeType: 'image/png', buffer: png(200, 200) });
    await press(field.getByRole('button', { name: '줄여서 업로드' }));
    await expectKept(page, field.locator('[data-kasl-pick]'));
    await expect(field.getByText(/large\.png, 가로 100px/)).toBeVisible();
    await expectKept(page, field.locator('[data-kasl-pick]'));
  });

  test('초안 작성 도우미의 답변 삭제', async ({ page }) => {
    await page.route('**/api/admin/policy-questions?*', async (route) => {
      await route.fulfill({
        json: {
          kind: 'INTERNAL_PLAN',
          questions: catalogQuestions().filter((each) => each.kinds.includes('INTERNAL_PLAN')),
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
            aiProvider: null,
            aiRecipient: null,
            aiTraining: null,
            aiRetention: null,
            trustees: [],
            plan: null,
            terms: null,
          },
          version: 0,
          updatedAt: null,
        },
      });
    });
    await openLoggedIn(page, '/internal-plan-documents/questions');
    const question = main(page)
      .locator('[data-kasl-policy-question]')
      .filter({ has: page.getByRole('radio') })
      .first();
    await question.getByRole('radio').first().check();
    await press(question.getByRole('button', { name: /답변 삭제$/ }));
    await expect(question.getByRole('button', { name: /답변 삭제$/ })).toHaveCount(0);
    await expectKept(page, question.locator('input, textarea').first());
  });

  test('감사 로그의 대상 조건', async ({ page }) => {
    await openLoggedIn(page, '/audit-logs?targetType=site-setting&targetId=9');
    await press(main(page).getByRole('button', { name: '대상 조건 제거' }));
    await expectKept(page, main(page).getByRole('combobox', { name: /^대상 종류/ }));
  });

  test('관리자 화면 모양의 [비우고 대표 색에서 계산]과 제안한 색 쓰기', async ({ page }) => {
    await openLoggedIn(page, '/site-settings');
    const section = main(page).getByRole('region', { name: '관리자 화면 모양' });
    await section.getByText(/대표 색 보기·변경/).click();
    const dark = section.getByRole('textbox', { name: /^어두운 화면의 대표 색(?! 팔레트)/ });
    await dark.fill('#90caf9');
    await press(section.getByRole('button', { name: '비우고 대표 색에서 계산' }));
    await expect(dark).toHaveValue('');
    await expectKept(page, dark);

    const primary = section.getByRole('textbox', { name: /^대표 색(?! 팔레트)/ });
    await primary.fill('#ffe082');
    await press(section.getByRole('button', { name: '제안 색 사용' }));
    await expect(primary).not.toHaveValue('#ffe082');
    await expectKept(page, primary);
  });
});

test.describe('조건이나 칸이 사라지는 누름', () => {
  test('감사 로그의 [조건 초기화]는 옆의 [적용]으로, 댓글의 방문자 조건을 지우면 본문으로 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/audit-logs?targetType=notice&targetId=99');
    const clear = main(page).getByRole('link', { name: '조건 초기화' });
    await press(clear);
    await expect(clear).toHaveCount(0);
    await expectKept(page, main(page).getByRole('button', { name: '적용', exact: true }));

    await openLoggedIn(page, '/comments?sameVisitorOf=1');
    await press(main(page).getByRole('link', { name: '모든 댓글 보기' }));
    await expect(main(page).getByRole('combobox', { name: '상태' })).toBeVisible();
    await expectKept(page, main(page));
  });

  test('관리자 AI의 마지막 질문을 보내 질문 칸이 사라지면 [새 대화]로 간다', async ({ page }) => {
    await openLoggedIn(page, '/', { ai: 'on', aiMaxQuestions: 1 });
    await press(page.getByRole('banner').getByRole('button', { name: 'AI 도우미' }));
    const panel = page.getByRole('complementary', { name: 'AI 도우미' });
    const question = panel.getByRole('textbox', { name: /^질문/ });
    await question.fill('하나뿐인 질문');
    await press(panel.getByRole('button', { name: '보내기' }));
    await expect(question).toHaveCount(0);
    await expectKept(
      page,
      panel.locator('[data-kasl-notice]').getByRole('button', { name: '새 대화' }),
    );
  });
});

test.describe('사유 대화상자 위에 본인 확인 창이 겹칠 때', () => {
  test('취소하면 적은 사유가 남은 채 대화상자로 돌아오고, 다시 눌러 확인하면 처리된 뒤 초점이 목록 제목으로 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/access-rules', { reauthenticated: true });
    // 화면을 여는 데 쓴 본인 확인이 끝난 상황: 삭제 요청만 두 번 다시 확인하게 한다
    let refusals = 2;
    await page.route(/\/api\/admin\/access-rules\/\d+/, async (route) => {
      if (route.request().method() !== 'DELETE' || refusals === 0) {
        await route.fallback();
        return;
      }
      refusals -= 1;
      await route.fulfill({
        status: 403,
        contentType: 'application/problem+json',
        json: { status: 403, code: 'reauth-required', detail: '패스키로 다시 인증해 주세요.' },
      });
    });
    const rules = page.getByRole('table', { name: /IP 규칙/ });
    await press(rules.getByRole('button', { name: '차단 198.51.100.77 관리' }));
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: '규칙 삭제' });
    const reason = dialog.getByLabel('사유');
    await reason.fill('오탐으로 확인');
    const confirm = dialog.getByRole('button', { name: '규칙 삭제' });
    await press(confirm);

    const reauth = page.getByRole('dialog', { name: '본인 확인이 필요합니다' });
    await expect(reauth.getByRole('button', { name: '패스키로 인증' })).toBeFocused();
    await press(reauth.getByRole('button', { name: '취소' }));
    await expect(reauth).toHaveCount(0);
    await expect(reason).toHaveValue('오탐으로 확인');
    await expectKept(page, confirm);

    await page.keyboard.press('Enter');
    await expect(reauth.getByRole('button', { name: '패스키로 인증' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(dialog).toHaveCount(0);
    await expect(rules.getByRole('row')).toHaveCount(2);
    await expectKept(page, rules.locator('caption'));
  });
});

test.describe('쓰던 글이 남아야 하는 처리', () => {
  test('접수: 답변을 쓰는 동안 상태를 바꿔도 답변이 남고, 이어서 등록된다', async ({ page }) => {
    await openLoggedIn(page, '/forms/contact/1');
    const reply = page.getByRole('region', { name: '답변', exact: true });
    await reply.getByRole('textbox').fill('쓰던 답변입니다.');
    await chooseOption(page.getByRole('combobox', { name: '처리 상태' }), { label: '종료' });
    await press(page.getByRole('button', { name: '상태 변경' }));
    await expect(actionStatus(page, /접수 1번/)).toBeInViewport();
    await expect(reply.getByRole('textbox')).toHaveValue('쓰던 답변입니다.');

    await press(reply.getByRole('button', { name: '답변 등록' }));
    await expect(reply.getByRole('button', { name: '답변 수정' })).toBeVisible();
    await expect(reply.getByRole('textbox')).toHaveValue('쓰던 답변입니다.');
  });

  test('계정: 이름을 고치는 동안 정지해도 고친 이름이 남고, 이어서 저장된다', async ({ page }) => {
    await openLoggedIn(page, '/accounts/2', { reauthenticated: true });
    const name = main(page)
      .getByRole('region', { name: '정보 수정' })
      .getByRole('textbox', { name: /^이름/ });
    await name.fill('고치던 이름');
    // 다른 탭에 다녀와도 입력이 남는다
    await openTab(page, '역할과 정지');
    await press(main(page).getByRole('button', { name: '계정 정지' }));
    await confirmWithReason(page, '퇴직');
    await expect(main(page).getByRole('button', { name: '계정 정지', exact: true })).toHaveCount(0);
    await openTab(page, '계정 정보');
    await expect(name).toHaveValue('고치던 이름');

    await press(main(page).getByRole('button', { name: '수정 내용 저장' }));
    await confirmWithReason(page, '이름을 바로잡음');
    await expect(h1(page, '계정: 고치던 이름')).toBeVisible();
  });

  test('계정: 다른 관리자가 먼저 고쳤으면(409) 고친 이름이 남고, 다시 눌러도 덮어쓰지 않으며, [최신 내용 다시 불러오기]를 누를 때만 다시 채운다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/accounts/2', { reauthenticated: true });
    const name = main(page)
      .getByRole('region', { name: '정보 수정' })
      .getByRole('textbox', { name: /^이름/ });
    const before = await name.inputValue();
    await name.fill('고치던 이름');
    await page.request.post('/__fake/world', { data: { touchAccount: 2 } });
    const failure = page.getByRole('alertdialog', { name: '처리하지 못했습니다', exact: true });
    for (const reason of ['이름을 바로잡음', '다시 저장']) {
      await press(main(page).getByRole('button', { name: '수정 내용 저장' }));
      await confirmWithReason(page, reason);
      await expect(failure).toContainText('다른 곳에서 먼저 수정했습니다.');
      await press(failure.getByRole('button', { name: '닫기' }));
      await expect(name).toHaveValue('고치던 이름');
    }

    const reload = main(page).getByRole('button', { name: '최신 내용 다시 불러오기' });
    await press(reload);
    await expect(reload).toHaveCount(0);
    await expect(name).toHaveValue(before);
    await expectKept(page, main(page));
  });
});

test.describe('쓰던 글을 두고 떠날 때', () => {
  test('신고 처리: 확인 대화상자에서 [취소]한 뒤에도 묻고, 저장한 뒤에는 묻지 않는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/reports');
    await main(page).getByRole('link', { name: '회원 글 2번' }).click();
    const open = main(page).getByRole('button', { name: '조치 입력' });
    await open.click();
    const form = page.getByRole('dialog', { name: '조치' });
    await form.getByRole('radio', { name: /^삭제/ }).check();
    await form.getByRole('textbox', { name: /처리 사유/ }).fill('권리침해');
    await press(form.getByRole('button', { name: '조치 저장' }));
    const confirm = page.getByRole('alertdialog', { name: '게시물 삭제' });
    await press(confirm.getByRole('button', { name: '취소' }));
    await expect(confirm).toHaveCount(0);

    const dashboard = page
      .getByRole('navigation', { name: '관리자 메뉴' })
      .getByRole('link', { name: '대시보드' });
    const leaving = page.getByRole('alertdialog', { name: '저장하지 않은 변경이 있습니다' });
    // 대화상자를 연 동안에는 메뉴를 누를 수 없다: 브라우저의 뒤로 가기로 떠난다
    await page.goBack();
    await press(leaving.getByRole('button', { name: '계속 편집' }));
    await expect(leaving).toHaveCount(0);
    await expect(form.getByRole('textbox', { name: /처리 사유/ })).toHaveValue('권리침해');

    await press(form.getByRole('button', { name: '조치 저장' }));
    await press(confirm.getByRole('button', { name: '게시물 삭제' }));
    await expect(confirm).toHaveCount(0);
    await expect(form).toHaveCount(0);
    await press(dashboard);
    await expect(page).toHaveURL(/:\d+\/$/);
    await expect(form).toHaveCount(0);
    await expect(leaving).toHaveCount(0);
  });

  for (const [name, path] of [
    ['접속기록 점검', '/reviews/access'],
    ['기관 요청 등록', '/legal-requests/new'],
  ] as const) {
    test(`${name}: 메뉴를 누르면 묻고, [계속 편집]이면 쓴 글이 그대로다`, async ({ page }) => {
      await openLoggedIn(page, path, { reauthenticated: true });
      const field = main(page).locator('textarea:visible').first();
      await field.fill('옮겨 적기 전에는 잃으면 안 되는 글');
      const dashboard = page
        .getByRole('navigation', { name: '관리자 메뉴' })
        .getByRole('link', { name: '대시보드' });
      await press(dashboard);
      const dialog = page.getByRole('alertdialog', { name: '저장하지 않은 변경이 있습니다' });
      await expect(dialog.getByRole('button', { name: '계속 편집' })).toBeFocused();
      await page.keyboard.press('Enter');
      await expect(dialog).toHaveCount(0);
      await expect(field).toHaveValue('옮겨 적기 전에는 잃으면 안 되는 글');
      await expectKept(page, dashboard);
    });
  }
});
