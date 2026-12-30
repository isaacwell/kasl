import { type Locator, type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  expectNoViolations,
  h1,
  openForAxe,
  openLoggedIn,
  present,
  tabTo,
  useTheme,
  actionStatus,
  openAdd,
} from './auth-helpers.ts';
import { chooseOption } from './select-helpers.ts';

/*
 * 개인정보 노출 예방 (보호법 제34조의2 ①): 글을 저장할 때의 경고 창, "개인정보 노출 점검" 화면(`/exposure`, 메뉴 `exposure`),
 * 문서 첨부 칸의 확인 안내. 가짜 서버(`styleguide/fake-exposure.ts`)는 주민등록번호 형식만 찾고, 처음 목록에는 공개 중인 행사 안내
 * 하나(확실)와 댓글 하나(의심)가 있다. 처리 기한(30일)이 지난 숨긴 글이 셋(관리 화면이 있는 행사 안내, 관리 화면이 없는 회원 글, 작성자가
 * 고쳤지만 찾은 것이 남은 댓글), 기한이 다가온 숨긴 글이 하나(작성자가 고친 댓글), 처리 중인 신고가 있는 숨긴 회원 글이 하나, 휴지통에
 * 있는 숨긴 행사 안내가 하나 있다. 번호는 형식만 맞춰 지어낸 것이다.
 */

test.use({ baseURL: LOCALHOST });

const POSTS = '/api/admin/example-posts';
/** 지어낸 주민등록번호 */
const RESIDENT = '900101-1234560';

const main = (page: Page) => page.getByRole('main');
const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const form = (page: Page) => page.getByRole('form', { name: '행사 안내 편집' });
const titleField = (page: Page) => form(page).getByRole('textbox', { name: /^제목/ });
const saveButton = (page: Page) => form(page).getByRole('button', { name: '저장', exact: true });
const editorArea = (page: Page) => page.getByRole('textbox', { name: '본문', exact: true });
const warning = (page: Page) =>
  page.getByRole('alertdialog', { name: '개인정보가 들어 있는 것 같습니다' });
const findings = (page: Page) => main(page).getByRole('table', { name: '개인정보 노출 점검 결과' });

async function serverVersion(page: Page, id: number): Promise<number> {
  const response = await page.request.get(`${POSTS}/${id}`);
  expect(response.status()).toBe(200);
  return ((await response.json()) as { version: number }).version;
}

/** 그 행의 동작 메뉴에서 항목을 고른다(키보드로) */
async function rowAction(
  page: Page,
  table: Locator,
  name: string,
  action: string,
  key: 'Tab' | 'Shift+Tab' = 'Tab',
): Promise<void> {
  await tabTo(page, table.getByRole('button', { name: `${name} 관리` }), key);
  await page.keyboard.press('Enter');
  await page.getByRole('menuitem', { name: action }).click();
}

test.describe('글을 저장할 때의 개인정보 노출 경고', () => {
  test('[고치기]에 초점이 가고 저장하지 않으며, [그대로 저장]이면 저장하고 점검 목록에 올린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/content?post=26');
    await expect(editorArea(page)).toBeVisible();
    const before = await serverVersion(page, 26);

    // Tab으로 들어가면 글이 모두 선택되어 있다. →로 선택을 끝으로 접는다(End는 macOS에서 커서를 옮기지 않는다)
    await tabTo(page, titleField(page));
    await page.keyboard.press('ArrowRight');
    await page.keyboard.type(` 신청자 ${RESIDENT}`);
    await tabTo(page, saveButton(page));
    await page.keyboard.press('Enter');

    const dialog = warning(page);
    await expect(dialog).toBeVisible();
    await expect(dialog).toContainText('제목: 주민등록번호 1건(확실)');
    // 조문은 문장 끝의 [관련 법령] 버튼으로 펼친다
    await expect(
      dialog.getByRole('button', { name: '개인정보 노출 점검의 관련 법령' }),
    ).toBeVisible();
    // 값 자체는 창에 다시 보이지 않는다
    await expect(dialog).not.toContainText(RESIDENT);
    await expect(dialog.getByRole('button', { name: '수정' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(dialog).toHaveCount(0);
    expect(await serverVersion(page, 26)).toBe(before);

    await tabTo(page, saveButton(page));
    await page.keyboard.press('Enter');
    await expect(warning(page)).toBeVisible();
    await warning(page).getByRole('button', { name: '그대로 저장' }).click();
    await expect(notices(page)).toContainText('저장했습니다.');
    expect(await serverVersion(page, 26)).toBe(before + 1);

    await page.goto('/exposure');
    await expect(h1(page, '개인정보 노출 점검')).toBeVisible();
    const row = findings(page).getByRole('row', { name: /가을 체험 행사 초안/ });
    await expect(row).toContainText('작성자가 경고를 보고 그대로 올림');
    await expect(row).toContainText('제목: 주민등록번호 1건(확실)');
    await expect(row).not.toContainText(RESIDENT);
  });

  test('문서 첨부 칸은 첨부 파일의 개인정보를 알려 주지 않는다는 것과 업로드하기 전의 확인을 안내한다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/content?post=26');
    await expect(form(page)).toBeVisible();
    await expect(form(page)).toContainText(
      '첨부 파일에 주민등록번호, 계좌번호, 연락처 같은 개인정보가 있어도 업로드할 때 따로 알려 드리지 않습니다. 명단이나 신청서 같은 파일은 업로드하기 전에 열어서 직접 확인해 주세요.',
    );
  });
});

test.describe('개인정보 노출 점검 화면', () => {
  test('머리에 첨부 파일을 검사하지 않는다는 한계를 밝히고, 찾은 값 없이 종류·건수·등급을 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/exposure');
    await expect(h1(page, '개인정보 노출 점검')).toBeVisible();
    await expect(main(page)).toContainText('첨부 파일의 내용은 검사하지 않습니다.');
    const row = findings(page).getByRole('row', { name: /봉사자 명단 안내/ });
    await expect(row).toContainText('본문: 주민등록번호 3건(확실)');
    await expect(row).toContainText('본문: 전화번호 6건(확실, 명단으로 표시됨)');
  });

  test('[가리기]와 [되돌리기], 이유를 꼭 적는 [문제없음]', async ({ page }) => {
    await openLoggedIn(page, '/exposure');
    await expect(findings(page)).toBeVisible();

    await rowAction(page, findings(page), '봉사자 명단 안내', '숨김');
    const hide = page.getByRole('alertdialog', { name: '숨김' });
    await expect(hide.getByRole('button', { name: '취소' })).toBeFocused();
    // 숨긴 동안 작성자가 고칠 수 있게 자리와 이유가 남으므로 없앨 글은 삭제하라고 알린다
    await expect(hide).toContainText('광고처럼 없앨 글은 숨기지 말고 삭제해 주세요.');
    await expect(hide).toContainText(
      '숨긴 때부터 30일 안에 삭제, 수정한 뒤 공개, 숨김 해제 가운데 하나를 꼭 선택해야 합니다.',
    );
    await hide.getByRole('button', { name: '숨김' }).click();
    // 이어서 할 일과 기한을 함께 알린다
    await expect(
      actionStatus(
        page,
        /"봉사자 명단 안내"를 숨겼습니다\. 처리 상태 "숨김"에서 .+까지 \[처리 정하기\]로 처리해 주세요\./,
      ),
    ).toBeVisible();
    await expect(findings(page).getByRole('row', { name: /봉사자 명단 안내/ })).toHaveCount(0);

    // 고른 조건은 [적용]을 눌러야 목록에 적용된다
    await chooseOption(main(page).getByRole('combobox', { name: '처리 상태' }), { label: '숨김' });
    await expect(findings(page).getByRole('row', { name: /댓글 3번/ })).toHaveCount(1);
    await main(page)
      .getByRole('search', { name: '개인정보 노출 점검 검색 조건' })
      .getByRole('button', { name: '적용' })
      .click();
    await expect(findings(page).getByRole('row', { name: /봉사자 명단 안내/ })).toContainText(
      '숨김',
    );
    // 숨긴 때부터 처리 기한을 센다
    await expect(findings(page).getByRole('row', { name: /봉사자 명단 안내/ })).toContainText(
      '남은 날 30일',
    );
    await rowAction(page, findings(page), '봉사자 명단 안내', '숨김 해제');
    await page
      .getByRole('alertdialog', { name: '숨김 해제' })
      .getByRole('button', { name: '숨김 해제' })
      .click();
    // 찾은 것이 남은 글은 끝난 것이 아니라 처리 전으로 돌아간다
    await expect(
      actionStatus(
        page,
        '"봉사자 명단 안내"를 다시 공개했습니다. 다시 검사에서 찾은 것이 남아 있어 "처리 전"으로 돌아갔습니다.',
      ),
    ).toBeVisible();

    await chooseOption(main(page).getByRole('combobox', { name: '처리 상태' }), {
      label: '처리 전',
    });
    await main(page)
      .getByRole('search', { name: '개인정보 노출 점검 검색 조건' })
      .getByRole('button', { name: '적용' })
      .click();
    await rowAction(page, findings(page), '댓글 3번', '문제없음');
    const dismiss = page.getByRole('dialog', { name: '문제없음' });
    await dismiss.getByRole('button', { name: '문제없음' }).click();
    await expect(dismiss).toContainText('사유를 입력해 주세요.');
    await expect(dismiss.getByRole('textbox', { name: /판단한 이유/ })).toBeFocused();
    await page.keyboard.type('공개한 후원 계좌');
    await dismiss.getByRole('button', { name: '문제없음' }).click();
    await expect(actionStatus(page, '"댓글 3번"을 문제없음으로 처리했습니다.')).toBeVisible();
    await expect(findings(page).getByRole('row', { name: /댓글 3번/ })).toHaveCount(0);
  });

  test('처리 전이 비면 처리를 정해야 하는 숨긴 글이 남았음을 알리고, 버튼으로 그 목록을 연다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/exposure');
    await expect(findings(page)).toBeVisible();
    for (const name of ['봉사자 명단 안내', '댓글 3번']) {
      await rowAction(page, findings(page), name, '숨김');
      await page
        .getByRole('alertdialog', { name: '숨김' })
        .getByRole('button', { name: '숨김' })
        .click();
      await expect(findings(page).getByRole('row', { name: new RegExp(name) })).toHaveCount(0);
      // 처리가 끝나면 대화상자가 닫히고 표 위에 결과가 남으며, 초점은 표 제목으로 간다
      await expect(page.getByRole('alertdialog', { name: '숨김' })).toHaveCount(0);
      await expect(actionStatus(page, `"${name}"`)).toBeVisible();
      await expect(findings(page).locator('caption')).toBeFocused();
      if (name === '봉사자 명단 안내') {
        // 표 제목에서 Tab을 누르면 남은 행으로 이어진다(Firefox는 그대로 두면 표를 건너뛴다). Shift+Tab은 표 앞으로 간다
        await page.keyboard.press('Shift+Tab');
        await expect(findings(page).locator(':focus')).toHaveCount(0);
        await expect(findings(page)).not.toBeFocused();
        await page.keyboard.press('Tab');
        await expect(findings(page).getByRole('link', { name: /댓글 3번/ })).toBeFocused();
        await page.keyboard.press('Shift+Tab');
        await expect(findings(page).locator(':focus')).toHaveCount(0);
      }
    }

    await expect(findings(page)).toContainText('처리 전인 글이 없습니다.');
    await expect(findings(page)).toContainText('숨긴 글 5건은 기한 안에 처리를 정해야 합니다.');
    // 새로 연 화면에서도 남은 일을 알린다
    await page.goto('/exposure');
    await expect(findings(page).getByRole('button', { name: '숨긴 글 보기' })).toBeVisible();
    await expectNoViolations(page);
    await findings(page).getByRole('button', { name: '숨긴 글 보기' }).click();
    await expect(main(page).getByRole('combobox', { name: '처리 상태' })).toContainText('숨김');
    await expect(findings(page).getByRole('row', { name: /봉사자 명단 안내/ })).toContainText(
      '남은 날 30일',
    );
    // 누른 버튼은 사라졌으므로 초점은 표로 간다
    await expect(findings(page).locator('caption')).toBeFocused();

    // 작성자가 고쳐 확인을 기다리는 글은 "숨김" 상태의 목록에 없으므로 따로 세어 알리고, 그 목록으로 가는 버튼을 둔다
    await page.goto('/exposure');
    await expect(findings(page)).toContainText(
      '숨긴 뒤에 작성자가 수정한 글 2건은 관리자의 확인을 기다립니다.',
    );
    await findings(page).getByRole('button', { name: '작성자가 수정한 글 보기' }).click();
    await expect(main(page).getByRole('combobox', { name: '처리 상태' })).toContainText(
      '작성자가 수정함',
    );
    await expect(findings(page).locator('tbody').getByRole('row')).toHaveCount(2);
    await expect(findings(page).locator('caption')).toBeFocused();
  });

  test('허용 값을 더하고 지운다', async ({ page }) => {
    await openLoggedIn(page, '/exposure');
    const allowed = main(page).getByRole('table', { name: '허용 값' });
    await expect(allowed).toContainText('대표번호');

    const dialog = await openAdd(page, '허용 값 추가');
    await dialog.getByRole('button', { name: '허용 값 추가' }).click();
    // 빠진 칸을 한 번에 알리고 초점은 첫 칸으로 간다
    const value = dialog.getByRole('textbox', { name: /^값/ });
    await expect(value).toHaveAccessibleDescription(/허용할 값을 입력해 주세요\./);
    await expect(value).toBeFocused();
    await expect(dialog.getByRole('textbox', { name: /^설명/ })).toHaveAccessibleDescription(
      /무엇인지 설명을 입력해 주세요\./,
    );
    await value.fill('02-0000-5678');
    await dialog.getByRole('textbox', { name: /^설명/ }).fill('후원 문의 번호');
    await dialog.getByRole('button', { name: '허용 값 추가' }).click();
    await expect(actionStatus(page, '허용 값을 추가했습니다.')).toBeVisible();
    await expect(allowed).toContainText('후원 문의 번호');
    // 허용 값은 끝 네 자리만 보인다
    await expect(allowed).toContainText('******5678');
    await expect(allowed).not.toContainText('02-0000-5678');

    // 추가 버튼을 누른 뒤의 초점은 브라우저마다 달라(WebKit은 누른 버튼에 초점을 두지 않는다) 동작 버튼을 바로 누른다
    await allowed.getByRole('button', { name: '******5678 관리' }).click();
    await page.getByRole('menuitem', { name: '******5678 삭제' }).click();
    await page
      .getByRole('alertdialog', { name: '******5678 삭제' })
      .getByRole('button', { name: '******5678 삭제' })
      .click();
    await expect(notices(page)).toContainText('허용 값을 삭제했습니다.');
    await expect(allowed).not.toContainText('후원 문의 번호');
  });

  test('조회 권한만 있으면 동작 메뉴와 [허용 값 추가]가 없다', async ({ page }) => {
    await openLoggedIn(page, '/exposure', { superAdmin: false, permissions: ['exposure:VIEW'] });
    await expect(findings(page)).toBeVisible();
    await expect(findings(page).getByRole('button', { name: / 관리$/ })).toHaveCount(0);
    await expect(main(page).getByRole('button', { name: '허용 값 추가' })).toHaveCount(0);
  });
});

test.describe('숨긴 글의 처리 기한', () => {
  const decide = (page: Page) => page.getByRole('dialog', { name: '숨긴 글의 처리 정하기' });
  const row = (page: Page, name: RegExp) => findings(page).getByRole('row', { name });

  /** 목록 위 알림의 버튼으로 기한이 지난 글만 본다 */
  async function showOverdue(page: Page): Promise<void> {
    await expect(main(page)).toContainText(
      '숨긴 뒤 30일의 처리 기한이 지난 글·댓글이 3건 있습니다.',
    );
    await main(page).getByRole('button', { name: '기한 지난 글 보기' }).click();
    await expect(row(page, /봄 행사 참가자 안내/)).toBeVisible();
  }

  /** 목록 위 알림의 버튼으로 기한이 다가온 글만 본다 */
  async function showSoon(page: Page): Promise<void> {
    await expect(main(page)).toContainText(
      '처리 기한이 7일 안에 끝나는 숨긴 글·댓글이 1건 있습니다.',
    );
    await main(page).getByRole('button', { name: '기한이 다가온 글 보기' }).click();
    await expect(row(page, /댓글 8번/)).toBeVisible();
  }

  test('알림의 버튼은 필터를 바꿔 그 글만 보이고, 남은 날과 지난 날을 글자로 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/exposure');
    const status = main(page).getByRole('combobox', { name: '처리 상태' });

    await showOverdue(page);
    await expect(status).toContainText('숨김(기한 지남)');
    await expect(row(page, /봄 행사 참가자 안내/)).toContainText('기한 10일 지남');
    await expect(row(page, /모임 연락처/)).toBeVisible();
    await expect(row(page, /댓글 9번/)).toContainText('기한 3일 지남');
    // 휴지통에 있는 글은 이미 삭제를 골랐으므로 기한을 묻지 않는다
    await expect(row(page, /지난 행사 신청서/)).toHaveCount(0);
    await expect(row(page, /댓글 8번/)).toHaveCount(0);

    await showSoon(page);
    await expect(status).toContainText('숨김(기한 임박)');
    await expect(row(page, /댓글 8번/)).toContainText('남은 날 5일');
    await expect(row(page, /봄 행사 참가자 안내/)).toHaveCount(0);
  });

  test('휴지통에 있는 숨긴 글은 기한 대신 "휴지통에 있음"을 보인다', async ({ page }) => {
    await openLoggedIn(page, '/exposure');
    await chooseOption(main(page).getByRole('combobox', { name: '처리 상태' }), { label: '숨김' });
    await main(page)
      .getByRole('search', { name: '개인정보 노출 점검 검색 조건' })
      .getByRole('button', { name: '적용' })
      .click();
    await expect(row(page, /지난 행사 신청서/)).toContainText('휴지통에 있음');
    await expect(row(page, /지난 행사 신청서/)).not.toContainText(/기한|남은 날/);
  });

  test('[처리 정하기]는 고르지 않으면 오류로 알리고, "숨김 해제"를 고르면 다시 공개한다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/exposure');
    await showOverdue(page);
    await rowAction(page, findings(page), '봄 행사 참가자 안내', '처리 정하기');
    await expect(decide(page)).toContainText('숨긴 사실을 작성자에게 자동으로 알리지 않습니다.');
    await expect(decide(page).getByRole('radio')).toHaveCount(3);
    await expect(decide(page).getByRole('radio', { checked: true })).toHaveCount(0);

    await decide(page).getByRole('button', { name: '선택한 대로 진행' }).click();
    await expect(decide(page)).toContainText('처리 방법을 선택해 주세요.');
    await expect(decide(page).getByRole('radio', { name: '삭제' })).toBeFocused();

    await decide(page).getByRole('radio', { name: '숨김 해제' }).check();
    await decide(page).getByRole('button', { name: '선택한 대로 진행' }).click();
    await expect(actionStatus(page, '"봄 행사 참가자 안내"를 다시 공개했습니다.')).toBeVisible();
    await expect(row(page, /봄 행사 참가자 안내/)).toHaveCount(0);
    await expect(main(page)).toContainText('처리 기한이 지난 글·댓글이 2건 있습니다.');
  });

  for (const choice of ['삭제', '수정한 뒤 공개']) {
    test(`관리 화면이 있는 글의 "${choice}"는 그 글의 관리 화면으로 간다`, async ({ page }) => {
      await openLoggedIn(page, '/exposure');
      await showOverdue(page);
      await rowAction(page, findings(page), '봄 행사 참가자 안내', '처리 정하기');
      await decide(page).getByRole('radio', { name: choice }).check();
      await decide(page).getByRole('button', { name: '선택한 대로 진행' }).click();
      await expect(page).toHaveURL(/\/content\?post=24$/);
    });
  }

  const remove = (page: Page) => page.getByRole('dialog', { name: '숨긴 글 삭제' });

  /** 처리 상태 "숨김"으로 거른다(기한이 넉넉한 글까지 보인다) */
  async function showHidden(page: Page): Promise<void> {
    await chooseOption(main(page).getByRole('combobox', { name: '처리 상태' }), { label: '숨김' });
    await main(page)
      .getByRole('search', { name: '개인정보 노출 점검 검색 조건' })
      .getByRole('button', { name: '적용' })
      .click();
  }

  test('관리 화면이 없는 글은 사유를 적고 목록에서 바로 삭제하고, 행과 기한 지남 알림이 바로 줄어든다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/exposure');
    await showOverdue(page);
    await rowAction(page, findings(page), '모임 연락처', '처리 정하기');
    await expect(decide(page)).toContainText('이 목록에서 바로 삭제합니다.');
    // 키보드만으로 고르고 진행한다
    await expect(decide(page).getByRole('radio', { name: '삭제' })).toBeFocused();
    await page.keyboard.press('Space');
    await expect(decide(page).getByRole('radio', { name: '삭제' })).toBeChecked();
    await page.keyboard.press('Enter');

    const reason = remove(page).getByRole('textbox', { name: /^삭제하는 사유/ });
    await expect(reason).toBeFocused();
    await expect(remove(page)).toContainText('삭제하면 되돌릴 수 없습니다.');
    await expect(remove(page)).toContainText('붙인 이미지와 이 글에 달린 댓글도 함께 삭제됩니다.');
    await expect(remove(page)).toContainText('삭제하면 작성자에게 이메일로 알립니다.');
    await expect(remove(page)).toContainText(
      '입력한 사유는 감사 로그에만 남고 작성자에게 보내지 않습니다.',
    );

    // 사유가 비었으면 지우지 않고 오류를 알린다
    await remove(page).getByRole('button', { name: '숨긴 글 삭제' }).click();
    await expect(reason).toHaveAttribute('aria-invalid', 'true');
    await expect(reason).toBeFocused();
    await reason.fill('작성자가 고치지 않음');
    await remove(page).getByRole('button', { name: '숨긴 글 삭제' }).click();

    await expect(actionStatus(page, '"모임 연락처"를 삭제했습니다.')).toBeVisible();
    await expect(row(page, /모임 연락처/)).toHaveCount(0);
    await expect(main(page)).toContainText('처리 기한이 지난 글·댓글이 2건 있습니다.');
  });

  test('삭제 창을 취소하면 지우지 않고 초점이 그 행의 관리 버튼으로 돌아온다', async ({ page }) => {
    await openLoggedIn(page, '/exposure');
    await showOverdue(page);
    await rowAction(page, findings(page), '모임 연락처', '처리 정하기');
    await decide(page).getByRole('radio', { name: '삭제' }).check();
    await decide(page).getByRole('button', { name: '선택한 대로 진행' }).click();
    await remove(page).getByRole('button', { name: '취소' }).click();
    await expect(remove(page)).toHaveCount(0);
    await expect(findings(page).getByRole('button', { name: '모임 연락처 관리' })).toBeFocused();
    await expect(row(page, /모임 연락처/)).toBeVisible();
  });

  test('처리 중인 신고가 있는 글은 "삭제"를, 작성자만 고치는 글은 "수정한 뒤 공개"를 고를 수 없고 이유를 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/exposure');
    await showHidden(page);
    await rowAction(page, findings(page), '분실물 찾는 글', '처리 정하기');
    await expect(decide(page)).toContainText(
      '이 글이나 이 글의 댓글에 처리 중인 신고가 있어 삭제할 수 없습니다. 신고를 먼저 처리해 주세요.',
    );
    await expect(decide(page)).toContainText(
      '이 글은 작성자만 수정할 수 있어 아직 선택할 수 없습니다.',
    );
    for (const name of ['삭제', '수정한 뒤 공개']) {
      const radio = decide(page).getByRole('radio', { name });
      await expect(radio).toHaveAttribute('aria-disabled', 'true');
      await radio.click({ force: true });
      await expect(radio).not.toBeChecked();
    }
    await decide(page).getByRole('button', { name: '취소' }).click();
    await expect(findings(page).getByRole('button', { name: '분실물 찾는 글 관리' })).toBeFocused();
  });

  test('노출 점검의 수정 권한만 있으면 관리 화면이 없는 글의 "삭제"를 고를 수 없고 이유를 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/exposure', {
      superAdmin: false,
      permissions: ['exposure:VIEW', 'exposure:UPDATE'],
    });
    await showOverdue(page);
    await rowAction(page, findings(page), '모임 연락처', '처리 정하기');
    await expect(decide(page)).toContainText(
      '이 종류의 글은 최고관리자만 삭제할 수 있어 선택할 수 없습니다.',
    );
    await expect(decide(page).getByRole('radio', { name: '삭제' })).toHaveAttribute(
      'aria-disabled',
      'true',
    );
  });

  test('작성자가 고친 글은 "수정한 뒤 공개"로 바로 다시 공개한다', async ({ page }) => {
    await openLoggedIn(page, '/exposure');
    await showSoon(page);
    await rowAction(page, findings(page), '댓글 8번', '처리 정하기');
    await decide(page).getByRole('radio', { name: '수정한 뒤 공개' }).check();
    await decide(page).getByRole('button', { name: '선택한 대로 진행' }).click();
    await expect(
      actionStatus(
        page,
        '"댓글 8번"을 다시 공개했습니다. 다시 검사에서 찾은 것이 없어 처리를 마쳤고 목록에서 제외되었습니다.',
      ),
    ).toBeVisible();
    // 처리를 마쳤으므로 모든 상태를 보여도 없다
    await chooseOption(main(page).getByRole('combobox', { name: '처리 상태' }), { label: '모두' });
    await main(page)
      .getByRole('search', { name: '개인정보 노출 점검 검색 조건' })
      .getByRole('button', { name: '적용' })
      .click();
    await expect(row(page, /봉사자 명단 안내/)).toBeVisible();
    await expect(row(page, /댓글 8번/)).toHaveCount(0);
  });

  test('[숨김 유지]는 기한이 늘지 않음을 보이고, 유지한 뒤에도 남은 날이 그대로다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/exposure');
    await showSoon(page);
    await rowAction(page, findings(page), '댓글 8번', '숨김 유지');
    const keep = page.getByRole('alertdialog', { name: '숨김 유지' });
    await expect(keep).toContainText('처리 기한은 늘어나지 않습니다.');
    await expect(keep).toContainText('(남은 날 5일)');
    await keep.getByRole('button', { name: '숨김 유지' }).click();
    await expect(actionStatus(page, '"댓글 8번"의 숨김을 유지했습니다.')).toBeVisible();
    await expect(row(page, /댓글 8번/)).toContainText('남은 날 5일');
    await expect(row(page, /댓글 8번/)).not.toContainText('작성자가 수정함');
  });

  test('기한이 지나면 [숨김 유지]를 고를 수 없고 이유를 이름에 보인다', async ({ page }) => {
    await openLoggedIn(page, '/exposure');
    await showOverdue(page);
    await findings(page).getByRole('button', { name: '댓글 9번 관리' }).click();
    const item = page.getByRole('menuitem', { name: '숨김 유지(기한이 지나 선택할 수 없음)' });
    await expect(item).toHaveAttribute('aria-disabled', 'true');
    await item.click({ force: true });
    await expect(page.getByRole('alertdialog')).toHaveCount(0);
  });

  test('관리 화면이 없는 글은 [내용 보기]로 글을 열어 확인하고, 닫으면 초점이 그 행으로 돌아온다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openLoggedIn(page, '/exposure');
    await showOverdue(page);
    await rowAction(page, findings(page), '모임 연락처', '내용 보기');

    const dialog = page.getByRole('dialog', { name: '글의 내용' });
    await expect(dialog).toContainText('견본 번호가 들어 있는 모임 연락처입니다.');
    await expectNoViolations(page);
    await dialog.getByRole('button', { name: '닫기' }).last().click();
    await expect(findings(page).getByRole('button', { name: '모임 연락처 관리' })).toBeFocused();
  });

  test('다른 이유로 이미 보이지 않는 글은 [내용 보기] 대신 열 수 없다고 알리고, 처리는 할 수 있다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/exposure');
    await chooseOption(main(page).getByRole('combobox', { name: '처리 상태' }), { label: '숨김' });
    await main(page)
      .getByRole('search', { name: '개인정보 노출 점검 검색 조건' })
      .getByRole('button', { name: '적용' })
      .click();
    await expect(row(page, /분실물 찾는 글/)).toContainText('내용을 열 수 없습니다.');
    await findings(page).getByRole('button', { name: '분실물 찾는 글 관리' }).click();
    await expect(page.getByRole('menuitem')).toHaveText(['처리 정하기', '숨김 해제']);
  });

  test('조회 권한만 있으면 기한은 보이지만 처리할 수 없다', async ({ page }) => {
    await openLoggedIn(page, '/exposure', { superAdmin: false, permissions: ['exposure:VIEW'] });
    await showOverdue(page);
    await expect(row(page, /봄 행사 참가자 안내/)).toContainText('기한 10일 지남');
    // 관리 화면이 없는 글의 메뉴에는 읽기만 있다
    const menus = findings(page).getByRole('button', { name: / 관리$/ });
    await expect(menus).toHaveCount(1);
    await menus.click();
    await expect(page.getByRole('menuitem')).toHaveText(['내용 보기']);
  });
});

test.describe('axe 접근성 검사 (위반 0건): 개인정보 노출 예방', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 점검 화면(기한 알림 포함)과 문제없음 이유 창`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/exposure');
      await present(page, 'main table');
      await expectNoViolations(page);

      await rowAction(page, findings(page), '봉사자 명단 안내', '문제없음');
      await present(page, '[role="dialog"] textarea');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 기한이 지난 목록과 처리 창·삭제 창`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/exposure');
      await present(page, 'main table');
      // 처리 창은 고를 수 없는 선택지가 있는 글로, 고르지 않은 오류가 보이는 상태까지 본다
      await main(page).getByRole('button', { name: '기한 지난 글 보기' }).click();
      await expect(findings(page).getByRole('row', { name: /모임 연락처/ })).toBeVisible();
      await expectNoViolations(page);
      await rowAction(page, findings(page), '모임 연락처', '처리 정하기');
      await present(page, '[role="dialog"] input[type="radio"][aria-disabled="true"]');
      await page.locator('[role="dialog"] button[type="submit"]').click();
      await present(page, '[role="dialog"] [role="radiogroup"][aria-invalid="true"]');
      await expectNoViolations(page);
      // 삭제 창은 사유의 오류가 보이는 상태로 본다
      await page.locator('[role="dialog"] input[type="radio"][value="delete"]').check();
      await page.locator('[role="dialog"] button[type="submit"]').click();
      await present(page, '[role="dialog"] textarea');
      await page.locator('[role="dialog"] button[type="submit"]').click();
      await present(page, '[role="dialog"] textarea[aria-invalid="true"]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 저장할 때의 경고 창`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/content?post=26');
      await present(page, '[data-kasl-body-field] [contenteditable="true"]');
      await titleField(page).fill(`신청자 ${RESIDENT}`);
      await saveButton(page).click();
      await present(page, '[role="alertdialog"]');
      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 점검 화면의 가로 스크롤이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/exposure');
    await present(page, 'main table');
    const overflow = await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    );
    expect(overflow).toBeLessThanOrEqual(0);
  });
});
