import { type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  expectNoViolations,
  h1,
  openForAxe,
  openLoggedIn,
  present,
  useTheme,
  actionStatus,
  openAdd,
} from './auth-helpers.ts';
import { checkRow, openPicker, pickFrom, searchBox } from './picker-helpers.ts';
import { chooseOption } from './select-helpers.ts';

/*
 * 법적 보류 (`/retention-holds`): 근거마다 받는 법적 확인, 법이 정하지 않은 자리의 선택(기본값 없음),
 * 보류 상세(`/retention-holds/:id`)의 본인 통지·열람 요구, 제공한 자료 추가(`/retention-holds/:id/provisions/new`). 새 보류 등록은 따로 화면(`/retention-holds/new`)이고, 열람 요구에 답변할 때 넣는 안내 문구는
 * 사이트 설정 "개인정보 처리방침" 탭에 있다(정하지 않았으면 보류 화면에 경고와 링크).
 * 가짜 서버의 처음 상태: 영장 근거의 회원 41번 보류 하나(비밀유지 요청 없음), 안내 문구는 정하지 않음, 사이트는 영리 목적이 아님.
 * 그 보류의 사본: 회원 41번과, 그 회원이 쓴 댓글 7번(불법촬영물 등 신고로 열람 제한, 그림 한 장).
 */

test.use({ baseURL: LOCALHOST });

const main = (page: Page) => page.getByRole('main');
const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
/** 새 보류 등록 화면(`/retention-holds/new`)의 본문 */
const addForm = (page: Page) => main(page);

async function openDetail(page: Page): Promise<void> {
  await main(page).getByRole('link', { name: '회원 41번', exact: true }).click();
  await expect(h1(page, '회원 41번 보류')).toBeVisible();
}

/** 30일 뒤 (한국 날짜). 보류 만료일의 상한(1년) 안이다 */
const inMonth = () =>
  new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(
    new Date(Date.now() + 30 * 24 * 60 * 60 * 1000),
  );

async function noSideScroll(page: Page): Promise<void> {
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    ),
  ).toBeLessThanOrEqual(0);
}

test.describe('법적 보류의 법적 확인', () => {
  test('법령상 보존 의무를 고르면 영리 목적이 아닌 사이트라고 경고하고, 본인에게 드러낼지는 기본값 없이 고른다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/retention-holds/new', { reauthenticated: true });
    await expect(h1(page, '보류 등록')).toBeVisible();
    const form = addForm(page);

    await form.getByRole('radio', { name: '법령상 보존 의무' }).check();

    await expect(form.getByText(/영리 목적이 아닌 곳으로 설정되어/)).toBeVisible();
    const disclosure = form.getByRole('radiogroup', { name: /본인에게 드러낼지/ });
    await expect(disclosure.getByRole('radio', { checked: true })).toHaveCount(0);
    await form.getByRole('button', { name: '보관할 내용 확인' }).click();
    await expect(form.getByText('본인에게 드러낼지 선택해 주세요.')).toBeVisible();
  });

  test('대상은 번호를 적지 않고 닉네임으로 찾아 고른다. 고르지 않으면 등록하지 않는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/retention-holds/new', { reauthenticated: true });
    await expect(h1(page, '보류 등록')).toBeVisible();
    const form = addForm(page);

    await chooseOption(form.getByRole('combobox', { name: /대상의 종류/ }), 'member');
    await expect(form.getByRole('textbox', { name: /대상의 번호/ })).toHaveCount(0);
    const dialog = await openPicker(page, form, '회원 찾기');
    await searchBox(dialog).fill('최지');
    // 이 칸의 Enter는 보류 등록이 아니라 찾기다
    await searchBox(dialog).press('Enter');
    const results = dialog.getByRole('table', { name: /회원 검색 결과/ });
    await expect(results.getByRole('radio')).toHaveCount(1);
    // 이메일은 가린 것만 보인다
    await expect(results).toContainText('ji***@example.com');
    await page.keyboard.press('Escape');
    await expect(form.getByRole('button', { name: '회원 찾기' })).toBeFocused();

    await form.getByRole('radio', { name: /^기타/ }).check();
    await form.getByRole('radio', { name: '소송' }).check();
    await form.getByRole('textbox', { name: /^사유/ }).fill('분쟁 중인 회원');
    await form.getByRole('button', { name: '보류 등록' }).click();
    await expect(form.getByText('보류할 대상을 찾아 하나를 선택해 주세요.').first()).toBeVisible();

    await expect(form.getByRole('button', { name: '회원 찾기' })).toBeFocused();
    await pickFrom(page, form, '회원 찾기', '최지', '최지영 (41번)');
    await form.getByRole('button', { name: '보류 등록' }).click();
    // 등록하면 보류 목록으로 돌아가 알린다
    await expect(h1(page, '법적 보류')).toBeVisible();
    await expect(notices(page)).toContainText('회원 41번에 보류를 등록했습니다.');
  });

  for (const width of [1280, 320]) {
    test(`만료일 변경은 대화상자에서 하고, 취소하면 연 버튼으로 돌아온다(${width}px)`, async ({
      page,
    }) => {
      await page.setViewportSize({ width, height: 800 });
      await openLoggedIn(page, '/retention-holds', { reauthenticated: true });
      const opener = main(page).getByRole('button', { name: '회원 41번 관리' });
      await opener.click();
      await page.getByRole('menuitem', { name: '만료일 변경' }).click();
      const dialog = page.getByRole('dialog', { name: /보류의 만료일 변경$/ });
      await expect(dialog.getByLabel(/만료일/)).toBeFocused();
      await expectNoViolations(page);
      await page.keyboard.press('Escape');
      await expect(dialog).toHaveCount(0);
      await expect(opener).toBeFocused();

      await opener.click();
      await page.getByRole('menuitem', { name: '만료일 변경' }).click();
      await dialog.getByLabel(/만료일/).fill(inMonth());
      await dialog.getByRole('textbox', { name: /사유/ }).fill('재판이 이어짐');
      await dialog.getByRole('button', { name: '만료일 저장' }).click();
      await expect(dialog).toHaveCount(0);
      await expect(actionStatus(page, '보류의 만료일을 변경했습니다.')).toBeInViewport();
    });
  }

  test('보류 상세에서 통지를 미리 보고 보내며, 넘긴 자료를 기록한다', async ({ page }) => {
    await openLoggedIn(page, '/retention-holds', { reauthenticated: true });
    await openDetail(page);
    const detail = main(page);

    await detail.getByRole('button', { name: '보낼 통지 미리 보기' }).click();
    const confirm = page.getByRole('alertdialog', { name: '통지 보내기' });
    await expect(confirm).toContainText('member-41@example.com');
    await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
    await expectNoViolations(page);
    await confirm.getByRole('button', { name: '통지 보내기' }).click();
    await expect(notices(page)).toContainText('통지를 보냈습니다.');

    await detail.getByRole('link', { name: '제공한 자료 추가' }).click();
    await expect(h1(page, '수사기관에 제공한 자료 추가')).toBeVisible();
    await expect(page).toHaveURL(/\/retention-holds\/1\/provisions\/new$/);
    await expectNoViolations(page);
    await expect(
      detail.getByText('영장에 따라 제공한 자료는 수사기관이 본인에게 알립니다.'),
    ).toBeVisible();
    await detail.getByLabel('제공한 날').fill('2026-11-02');
    await detail.getByRole('textbox', { name: /^받은 곳(?!의)/ }).fill('시험경찰서 수사과');
    await detail.getByRole('textbox', { name: /제공 목적/ }).fill('사기 사건 수사');
    await detail.getByRole('textbox', { name: /제공한 항목과 범위/ }).fill('글 3건');
    await detail.getByRole('radio', { name: '영장' }).check();
    await detail.getByRole('radio', { name: '표시' }).check();
    await detail.getByRole('textbox', { name: /선택한 사유/ }).fill('영장의 범위 그대로');
    await detail.getByRole('button', { name: '제공한 자료 추가', exact: true }).click();

    await expect(h1(page, '회원 41번 보류')).toBeVisible();
    await expect(notices(page)).toContainText('수사기관에 제공한 자료를 추가했습니다.');
    await expect(detail.getByRole('table', { name: '제공한 자료' })).toContainText(
      '시험경찰서 수사과',
    );
  });

  for (const width of [1280, 320]) {
    test(`본인의 열람 요구는 대화상자에서 추가하고, 답한 날은 그 요구를 고쳐 입력한다(${width}px)`, async ({
      page,
    }) => {
      await page.setViewportSize({ width, height: 800 });
      await openLoggedIn(page, '/retention-holds/1', { reauthenticated: true });
      const part = main(page).getByRole('region', { name: '본인의 열람 요구' });
      const today = await page.evaluate(() =>
        new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date()),
      );

      const add = await openAdd(page, '열람 요구 추가');
      await expect(add.getByLabel(/^받은 날/)).toBeFocused();
      await expectNoViolations(page);
      await add.getByLabel(/^받은 날/).fill(today);
      await add.getByRole('radio', { name: '이메일' }).check();
      await add.getByRole('button', { name: '열람 요구 추가' }).click();
      await expect(add).toHaveCount(0);
      await expect(actionStatus(page, '열람 요구 기록을 저장했습니다.')).toBeInViewport();
      // 답하지 않은 요구가 있으면 새로 추가하지 않는다
      await expect(part.getByRole('button', { name: '열람 요구 추가' })).toHaveCount(0);

      await part.getByRole('button', { name: /관리$/ }).click();
      await page.getByRole('menuitem', { name: '열람 요구 기록 수정' }).click();
      const edit = page.getByRole('dialog', { name: '열람 요구 기록 수정' });
      await edit.getByLabel(/^답한 날/).fill(today);
      await edit.getByRole('button', { name: '열람 요구 기록 저장' }).click();
      await expect(edit).toHaveCount(0);
      await expect(part.getByRole('button', { name: '열람 요구 추가' })).toBeVisible();
      await noSideScroll(page);
    });
  }

  test('등록: 영장 근거는 보관할 내용을 보여 준 뒤 등록하고, 등록한 보류의 상세에 사본이 있다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/retention-holds/new', { reauthenticated: true });
    await expect(h1(page, '보류 등록')).toBeVisible();
    const form = addForm(page);

    await chooseOption(form.getByRole('combobox', { name: /대상의 종류/ }), 'comment');
    await pickFrom(page, form, '댓글 찾기', '7', '행사 사진 잘 봤습니다 (7번)');
    await form.getByRole('textbox', { name: /^사유/ }).fill('압수·수색 영장');
    await form.getByRole('radio', { name: '영장·법원 명령' }).check();
    await form.getByRole('textbox', { name: /영장\(명령\) 번호/ }).fill('시험-2026-0401');
    await form.getByRole('radio', { name: '있음' }).check();
    await form.getByRole('textbox', { name: /보전 범위/ }).fill('댓글 7번');
    await form.getByRole('textbox', { name: /열람·탈퇴 요구의 처리/ }).fill('평소대로 처리');
    await form.getByRole('textbox', { name: /통지 예정 시기/ }).fill('기소 뒤');
    await form
      .getByRole('checkbox', { name: /보전할 필요가 없어지면 우리에게 알려 달라고/ })
      .check();
    await form.getByLabel(/만료일/).fill(inMonth());
    await form.getByRole('button', { name: '보관할 내용 확인' }).click();

    const preview = form.getByRole('heading', { name: '등록하면 따로 보관할 내용' });
    await expect(preview).toBeFocused();
    await expect(form.getByText('댓글 1건')).toBeVisible();
    await form.getByRole('button', { name: '보류 등록' }).click();
    await expect(h1(page, '법적 보류')).toBeVisible();

    await main(page).getByRole('link', { name: '댓글 7번', exact: true }).click();
    const kept = main(page).getByRole('region', { name: '보관한 사본' });
    await expect(kept.getByRole('rowheader', { name: '댓글 7번' })).toBeVisible();
  });

  test('보류 상세의 사본: 열람 제한 사본은 사유를 받아 열고 그림은 먼저 흐리게, 내보내기는 사유를 받아 ZIP으로', async ({
    page,
  }) => {
    await openLoggedIn(page, '/retention-holds', { reauthenticated: true });
    await openDetail(page);
    const kept = main(page).getByRole('region', { name: '보관한 사본' });

    await expect(kept.getByText('열람 제한: 사유 필요')).toBeVisible();
    await kept.getByRole('button', { name: '댓글 7번의 보관한 내용 열기' }).click();
    const dialog = page.getByRole('dialog', { name: '열기' });
    await dialog.getByRole('textbox', { name: /사유/ }).fill('수사기관 제출 확인');
    await dialog.getByRole('button', { name: '열기' }).click();
    await expect(kept.getByRole('heading', { name: '댓글 7번의 보관한 내용' })).toBeFocused();
    await expect(kept.getByText('행사 사진 잘 봤습니다')).toBeVisible();

    await kept.getByRole('button', { name: 'photo.png 파일 열기' }).click();
    const image = kept.getByRole('img', { name: '보관한 파일 photo.png' });
    await expect(image).toHaveAttribute('data-drawn', 'true');
    await expect(image).toHaveAttribute('data-blurred', 'true');
    await kept.getByRole('button', { name: '원본 보기' }).click();
    await expect(image).not.toHaveAttribute('data-blurred');

    await kept.getByRole('button', { name: 'ZIP 다운로드' }).click();
    const exportDialog = page.getByRole('dialog', { name: 'ZIP 다운로드' });
    await exportDialog.getByRole('textbox', { name: /사유/ }).fill('경찰서 공문');
    const download = page.waitForEvent('download');
    await exportDialog.getByRole('button', { name: 'ZIP 다운로드' }).click();
    expect((await download).suggestedFilename()).toBe('hold-1-snapshots.zip');
  });

  test('보류 해제 대화상자는 푼 뒤에 할 일(본인 통지와 통지 기록)을 보인다', async ({ page }) => {
    await openLoggedIn(page, '/retention-holds', { reauthenticated: true });
    await main(page).getByRole('button', { name: '회원 41번 관리' }).click();
    await page.getByRole('menuitem', { name: '보류 해제' }).click();
    const dialog = page.getByRole('dialog', { name: '보류 해제' });

    await expect(dialog.getByText('해제한 뒤에 할 일')).toBeVisible();
    await expect(
      dialog.getByText(/해제한 뒤 본인에게 알리고 .*"통지 기록"을 입력해 주세요/),
    ).toBeVisible();
  });

  test('보류 목록 화면의 [새 보류 등록]이 따로 화면을 열고, 안내 문구를 정하지 않았으면 설정 탭으로 가는 경고를 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/retention-holds', { reauthenticated: true });
    await expect(h1(page, '법적 보류')).toBeVisible();
    await expect(main(page).getByRole('button', { name: '보류 등록' })).toHaveCount(0);
    await expect(
      main(page).getByRole('region', { name: '개인정보 열람 요구에 답변할 때 추가하는 안내 문구' }),
    ).toHaveCount(0);

    const settings = main(page).getByRole('link', {
      name: '사이트 설정의 개인정보 처리방침 탭에서 정하기',
    });
    await expect(settings).toBeVisible();
    await expect(
      main(page).getByText(
        /개인정보 열람 요구에 답변할 때 추가하는 안내 문구를 어떻게 표시할지 아직 정하지 않았습니다/,
      ),
    ).toBeVisible();
    await main(page).getByRole('link', { name: '보류 등록' }).click();
    await expect(h1(page, '보류 등록')).toBeVisible();
    await expect(page).toHaveURL(/\/retention-holds\/new$/);

    await page.goBack();
    await expect(h1(page, '법적 보류')).toBeVisible();
    await settings.click();
    await expect(page).toHaveURL(/\/site-settings\?tab=privacy$/);
    await expect(page.getByRole('tab', { name: '개인정보 처리방침' })).toHaveAttribute(
      'aria-selected',
      'true',
    );
  });
});

test.describe('axe 접근성 검사 (위반 0건): 법적 보류', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 대상 찾기 결과, 보전요청의 선택과 경고, 보류 상세, 입력 오류`, async ({
      page,
    }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/retention-holds', { reauthenticated: true });
      await present(page, 'main table');
      await openDetail(page);
      await expectNoViolations(page);

      await openForAxe(page, '/retention-holds/new', { reauthenticated: true });
      const form = addForm(page);
      // 대상 찾기의 결과도 함께 검사한다
      await chooseOption(form.getByRole('combobox', { name: /대상의 종류/ }), 'member');
      const dialog = await openPicker(page, form, '회원 찾기');
      await checkRow(dialog, 'example', '최지영 (41번)');
      await expectNoViolations(page);
      await dialog.getByRole('button', { name: '선택', exact: true }).click();
      await present(page, 'main [data-kasl-picked="41"]');
      await form.getByRole('radio', { name: '법령상 보존 의무' }).check();
      await form.getByRole('button', { name: '보관할 내용 확인' }).click();
      await present(page, 'main [aria-invalid="true"]');

      await expectNoViolations(page);
    });
  }

  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 보관한 사본의 열람 제한 안내, 연 내용과 흐린 그림`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/retention-holds', { reauthenticated: true });
      await present(page, 'main table');
      await openDetail(page);
      const kept = main(page).getByRole('region', { name: '보관한 사본' });
      await kept.getByRole('button', { name: '댓글 7번의 보관한 내용 열기' }).click();
      const dialog = page.getByRole('dialog', { name: '열기' });
      await dialog.getByRole('textbox', { name: /사유/ }).fill('수사기관 제출 확인');
      await dialog.getByRole('button', { name: '열기' }).click();
      await kept.getByRole('button', { name: 'photo.png 파일 열기' }).click();
      await present(page, 'main [data-kasl-retention-snapshot-file] [data-drawn="true"]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 등록 전 보관할 내용`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/retention-holds/new', { reauthenticated: true });
      const form = addForm(page);
      await chooseOption(form.getByRole('combobox', { name: /대상의 종류/ }), 'member');
      await pickFrom(page, form, '회원 찾기', '41', '최지영 (41번)');
      await form.getByRole('textbox', { name: /^사유/ }).fill('영장');
      await form.getByRole('radio', { name: '영장·법원 명령' }).check();
      await form.getByRole('textbox', { name: /영장\(명령\) 번호/ }).fill('시험-2026-0401');
      await form.getByRole('radio', { name: '있음' }).check();
      await form.getByRole('textbox', { name: /보전 범위/ }).fill('회원 정보');
      await form.getByRole('textbox', { name: /열람·탈퇴 요구의 처리/ }).fill('평소대로 처리');
      await form.getByRole('textbox', { name: /통지 예정 시기/ }).fill('기소 뒤');
      await form
        .getByRole('checkbox', { name: /보전할 필요가 없어지면 우리에게 알려 달라고/ })
        .check();
      await form.getByLabel(/만료일/).fill(inMonth());
      await form.getByRole('button', { name: '보관할 내용 확인' }).click();
      await present(page, 'main [data-kasl-retention-preview]');
      await expectNoViolations(page);
    });
  }

  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 보류 해제 대화상자의 푼 뒤에 할 일`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/retention-holds', { reauthenticated: true });
      await present(page, 'main table');
      await main(page).getByRole('button', { name: '회원 41번 관리' }).click();
      await page.getByRole('menuitem', { name: '보류 해제' }).click();
      await present(page, '[role="dialog"] [data-kasl-retention-release-after]');

      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 페이지 가로 스크롤이 없고 위반이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/retention-holds', { reauthenticated: true });
    await present(page, 'main table');
    await openDetail(page);
    await noSideScroll(page);
    await expectNoViolations(page);

    await openForAxe(page, '/retention-holds/1/provisions/new', { reauthenticated: true });
    await present(page, 'main form');
    await main(page).getByRole('button', { name: '제공한 자료 추가', exact: true }).click();
    await present(page, 'main [aria-invalid="true"]');
    await noSideScroll(page);
    await expectNoViolations(page);

    await openForAxe(page, '/retention-holds/new', { reauthenticated: true });
    await addForm(page).getByRole('radio', { name: '법령상 보존 의무' }).check();
    await noSideScroll(page);
    await expectNoViolations(page);
  });
});
