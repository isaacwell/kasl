import { type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  closeFailure,
  expectNoViolations,
  failureDialog,
  h1,
  openLoggedIn,
  openAdd,
} from './auth-helpers.ts';
import { checkRow, openPicker, pickFrom } from './picker-helpers.ts';
import { chooseOption } from './select-helpers.ts';

/*
 * 신고 모듈의 기관 요청 화면 (`/legal-requests`): 근거별 게시자 알림(긴급차단의 "알림 권장"은 미리 고르지 않는다),
 * 받은 서류의 보관(재인증 뒤 열기, 형식 확인), 게시중단 요청서 사본의 메일 기록, 기록 보관 붙잡기, 처리 기록 다운로드.
 * 가짜 서버(`fake-legal-requests.ts`)는 처음에 요청이 없다.
 */
test.use({ baseURL: LOCALHOST });

const main = (page: Page) => page.getByRole('main');
const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const PDF = Buffer.from('%PDF-1.4\n%견본\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF\n');

/** 대상 글은 번호 대신 찾아 고른다: 댓글 "견본 댓글 3"을 작성자로 찾아 고른다 */
async function pickTargetPost(page: Page) {
  const targets = main(page).getByRole('group', { name: /^대상 글/ });
  await pickFrom(page, targets, '댓글 찾기', '손님3', '견본 댓글 3 (3번)');
}

/** 구역의 제목 아래에 남는 결과 한 줄. 누른 자리에서 보이도록 화면 위의 알림 자리로 가지 않는다 */
async function expectResult(page: Page, region: string, text: string) {
  const result = main(page)
    .getByRole('region', { name: region, exact: true })
    .locator('[role="status"][data-kasl-action-status="done"]');
  await expect(result).toContainText(text);
  await expect(result).toBeInViewport();
  await expect(notices(page).filter({ hasText: text })).toHaveCount(0);
}

/** 게시중단이 꼭 묻는 저작물과 권리주장자 */
async function fillClaimant(page: Page) {
  await main(page)
    .getByRole('textbox', { name: /^저작물/ })
    .fill('봄 사진집');
  await main(page)
    .getByRole('textbox', { name: /^성명\(상호\)/ })
    .fill('나무사진관');
}

/** 게시중단 요청을 받은 요청서와 함께 등록하고 상세로 간다 */
async function registerTakedown(page: Page) {
  await openLoggedIn(page, '/legal-requests/new');
  await expect(h1(page, '기관 요청 등록')).toBeVisible();
  await chooseOption(main(page).getByRole('combobox', { name: /^근거/ }), 'COPYRIGHT_TAKEDOWN');
  await main(page).getByRole('radio', { name: '복제·전송의 중단' }).check();
  await fillClaimant(page);
  await chooseOption(main(page).getByRole('combobox', { name: /^글 종류/ }), 'comment');
  await pickTargetPost(page);
  const documents = main(page).getByRole('group', { name: '받은 요청서·명령서' });
  await expect(documents).toContainText('중단 통보 이메일에 사본을 붙입니다');
  await documents
    .locator('input[type="file"]')
    .setInputFiles({ name: '중단요청서.pdf', mimeType: 'application/pdf', buffer: PDF });
  await expect(documents.getByRole('button', { name: '중단요청서.pdf 제거' })).toBeVisible();
  await main(page).getByRole('button', { name: '등록', exact: true }).click();
  await expect(h1(page, '권리주장자의 복제·전송 중단 요청')).toBeVisible();
  // 고른 글이 등록에 실렸다
  await expect(main(page).getByRole('region', { name: '대상 글', exact: true })).toContainText(
    '댓글 3번',
  );
}

test.describe('기관 요청 등록', () => {
  test('긴급차단은 "알림 권장"과 이유를 보이되 알림 여부를 미리 고르지 않고, 고르지 않으면 등록하지 않는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/legal-requests/new');
    await chooseOption(main(page).getByRole('combobox', { name: /^근거/ }), 'COPYRIGHT_EMERGENCY');
    // 요청 주체가 법에 하나로 정해진 근거는 요청한 곳을 채운다
    const requester = main(page).getByRole('textbox', { name: /^요청한 곳/ });
    await expect(requester).toHaveValue('문화체육관광부장관');
    await main(page).getByRole('radio', { name: '접속차단' }).check();

    await expect(main(page).getByText(/알림을 권장합니다/)).toBeVisible();
    await expect(main(page).getByText(/게시자는 차단된 날부터 5일 안에/)).toBeVisible();
    const notify = main(page).getByRole('radiogroup', { name: /게시자에게 알릴지/ });
    await expect(notify.getByRole('radio', { checked: true })).toHaveCount(0);

    await chooseOption(main(page).getByRole('combobox', { name: /^글 종류/ }), 'comment');
    await pickTargetPost(page);
    await main(page).getByRole('button', { name: '등록', exact: true }).click();
    await expect(notify).toHaveAttribute('aria-invalid', 'true');
    await expect(h1(page, '기관 요청 등록')).toBeVisible();

    // 법이 통지를 정하지 않은 다른 근거(방송미디어통신위원회 명령)는 권장 없이 고르게 한다
    await chooseOption(main(page).getByRole('combobox', { name: /^근거/ }), 'KCC_ORDER');
    await expect(requester).toHaveValue('방송미디어통신위원회');
    await main(page).getByRole('radio', { name: '취급의 거부·정지·제한' }).check();
    await expect(main(page).getByRole('radiogroup', { name: /게시자에게 알릴지/ })).toBeVisible();
    await expect(main(page).getByText(/알림을 권장합니다/)).toHaveCount(0);
  });

  test('형식이 다른 파일은 받지 않는다(서버가 내용으로 확인)', async ({ page }) => {
    await openLoggedIn(page, '/legal-requests/new');
    await chooseOption(main(page).getByRole('combobox', { name: /^근거/ }), 'COPYRIGHT_TAKEDOWN');
    await main(page).getByRole('radio', { name: '복제·전송의 중단' }).check();
    await fillClaimant(page);
    await chooseOption(main(page).getByRole('combobox', { name: /^글 종류/ }), 'comment');
    await pickTargetPost(page);
    await main(page)
      .getByRole('group', { name: /^붙임 서류/ })
      .locator('input[type="file"]')
      .setInputFiles({ name: '메모.txt', mimeType: 'text/plain', buffer: Buffer.from('memo') });
    await main(page).getByRole('button', { name: '등록', exact: true }).click();

    await expect(failureDialog(page)).toContainText('PDF, JPEG, PNG 파일만 업로드할 수 있습니다.');
    await closeFailure(page);
    await expect(h1(page, '기관 요청 등록')).toBeVisible();
  });

  test('권리주장자 정보가 게시자에게 간다고 미리 알리고, 7 MB를 넘는 요청서는 그 칸에 오류를 보이고 초점을 옮긴다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/legal-requests/new');
    await chooseOption(main(page).getByRole('combobox', { name: /^근거/ }), 'COPYRIGHT_TAKEDOWN');
    await main(page).getByRole('radio', { name: '복제·전송의 중단' }).check();
    await fillClaimant(page);
    await expect(
      main(page).getByText(/권리주장자의 성명\(상호\)·전화번호·이메일·주소가/),
    ).toBeVisible();
    await chooseOption(main(page).getByRole('combobox', { name: /^글 종류/ }), 'comment');
    await pickTargetPost(page);
    const documents = main(page).getByRole('group', { name: '받은 요청서·명령서' });
    await documents.locator('input[type="file"]').setInputFiles({
      name: '큰요청서.pdf',
      mimeType: 'application/pdf',
      buffer: Buffer.concat([PDF, Buffer.alloc(7 * 1024 * 1024)]),
    });
    await main(page).getByRole('button', { name: '등록', exact: true }).click();

    const error = documents.getByText(/파일 하나와 합계가 7 MB를 넘을 수 없습니다/);
    await expect(error).toBeVisible();
    await expect(error).toBeFocused();
    await expect(h1(page, '기관 요청 등록')).toBeVisible();
  });
});

test.describe('기관 요청 상세', () => {
  test('받은 요청서는 재인증한 뒤 내려받고, 게시중단이면 등록할 때 사본을 보낸 기록이 남는다', async ({
    page,
  }) => {
    await registerTakedown(page);
    await expect(main(page).getByRole('region', { name: '처리 기록', exact: true })).toContainText(
      '요청서 사본 보냄',
    );
    const files = main(page).getByRole('region', { name: '받은 서류' });
    await expect(files).toContainText('요청서·명령서');

    const download = page.waitForEvent('download');
    await files.getByRole('button', { name: '중단요청서.pdf 열기(재인증)' }).click();
    await page
      .getByRole('dialog', { name: '본인 확인이 필요합니다' })
      .getByRole('button', { name: '패스키로 인증' })
      .click();
    expect((await download).suggestedFilename()).toBe('중단요청서.pdf');

    // 사본을 다시 보낼 수 있다(처리 기록에 하나 더). 보낸 이메일은 되돌릴 수 없어 확인을 거친다: 첫 초점은 [취소]다
    const send = files.getByRole('button', { name: '요청서 사본을 작성자에게 보내기' });
    await send.click();
    const confirm = page.getByRole('alertdialog', { name: '요청서 사본 보내기' });
    await expect(confirm).toContainText('보낸 이메일은 취소할 수 없습니다');
    await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(confirm).toBeHidden();
    await expect(send).toBeFocused();
    await send.click();
    await confirm.getByRole('button', { name: '사본 보내기' }).click();
    await expectResult(page, '받은 서류', '사본을 이메일로 보냈습니다.');
    await expect(
      main(page)
        .getByRole('region', { name: '처리 기록', exact: true })
        .getByText('요청서 사본 보냄'),
    ).toHaveCount(2);
    await expect(page.getByRole('heading', { name: '받은 서류' })).toBeFocused();
  });

  test('중단 통보 확인 전이면 저절로 나간 통보와 남은 일을 맨 위에 보이고, 버튼으로 마침 기록을 적으면 안내가 사라진다', async ({
    page,
  }) => {
    await registerTakedown(page);
    const guide = main(page).getByRole('region', { name: '중단 통보를 마쳤는지 확인해 주세요' });
    await expect(guide).toContainText('권리주장자의 이메일이 없어 통보하지 못했습니다');
    await expect(guide).toContainText('게시자 1명에게 통보 이메일과 요청서 사본을 보냈습니다');
    await guide.getByRole('button', { name: '중단 통보 마침 기록' }).press('Enter');
    const form = page.getByRole('dialog', { name: '처리 기록 입력' });
    const on = form.getByLabel(/^게시자가 통보를 받은 날/);
    await expect(on).toBeFocused();
    await expect(on).not.toHaveValue('');
    await form.getByRole('button', { name: '기록', exact: true }).click();
    await expectResult(page, '처리 기록', '기록했습니다.');
    await expect(guide).toHaveCount(0);
    await expect(page.getByRole('heading', { name: '처리 기록', exact: true })).toBeFocused();
    const events = main(page).getByRole('region', { name: '처리 기록', exact: true });
    await expect(events).toContainText('1명에게 보냄');
    await expect(events).not.toContainText('MAIL');
  });

  test('글 삭제는 확인을 거친다: 취소하면 그대로이고, 삭제하면 초점이 처리 기록으로 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/legal-requests/new');
    await chooseOption(main(page).getByRole('combobox', { name: /^근거/ }), 'KCC_ORDER');
    await main(page).getByRole('radio', { name: '취급의 거부·정지·제한' }).check();
    await chooseOption(main(page).getByRole('combobox', { name: /^의견제출/ }), 'GIVEN');
    const notify = main(page).getByRole('radiogroup', { name: /게시자에게 알릴지/ });
    await notify.getByRole('radio', { name: '알림', exact: true }).check();
    await main(page)
      .getByRole('textbox', { name: /그렇게 정한 이유/ })
      .fill('이의를 제기할 수 있게 알린다.');
    await chooseOption(main(page).getByRole('combobox', { name: /^글 종류/ }), 'comment');
    await pickTargetPost(page);
    await main(page).getByRole('button', { name: '등록', exact: true }).click();
    const form = await openAdd(page, '처리 기록 입력');
    await chooseOption(form.getByRole('combobox', { name: /할 일/ }), 'REMOVE');
    const submit = form.getByRole('button', { name: '기록', exact: true });
    await submit.click();
    const confirm = page.getByRole('alertdialog', { name: '게시물 삭제' });
    await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
    await page.keyboard.press('Escape');
    await expect(confirm).toBeHidden();
    // 확인하는 동안 거둔 폼이 입력한 그대로 돌아오고, 초점은 누르던 버튼에 있다
    await expect(submit).toBeFocused();
    await expect(form.getByRole('combobox', { name: /할 일/ })).toContainText('삭제');
    await submit.click();
    await confirm.getByRole('button', { name: '게시물 삭제' }).click();
    await expect(page.getByRole('heading', { name: '처리 기록', exact: true })).toBeFocused();
    await expect(form).toHaveCount(0);
  });

  test('320px 화면의 계정 정지 확인: 긴 통지 문안이 잘리지 않고 스크롤되며, 처음부터 읽을 수 있고 버튼까지 닿는다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 568 });
    await openLoggedIn(page, '/legal-requests/new');
    await chooseOption(main(page).getByRole('combobox', { name: /^근거/ }), 'COPYRIGHT_ORDER');
    await main(page)
      .getByRole('radio', { name: /계정.*정지/ })
      .check();
    await main(page)
      .getByRole('textbox', { name: /^명령·권고의 내용/ })
      .fill('경고를 세 번 받고도 같은 사진집을 다시 올렸다고 적힌 명령입니다. '.repeat(8));
    await chooseOption(main(page).getByRole('combobox', { name: /^글 종류/ }), 'member-post');
    const targets = main(page).getByRole('group', { name: /^대상 글/ });
    await pickFrom(page, targets, '회원 글 찾기', '견본 회원 글 3', '견본 회원 글 3 (3번)');
    await main(page).getByRole('button', { name: '등록', exact: true }).click();

    const form = await openAdd(page, '계정 정지 통지와 예약');
    await expectNoViolations(page);
    await form.getByRole('radio', { name: /3번/ }).check();
    await form.getByRole('textbox', { name: /정지 기간/ }).fill('30');
    await form.getByRole('button', { name: '통지 내용 미리 보기' }).click();
    const confirm = page.getByRole('alertdialog', { name: '통지하고 정지 예약' });
    await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
    // 첫 초점이 아래의 [취소]여도 제목부터 보인다: 확인할 내용을 건너뛰지 않는다
    await expect(confirm.getByRole('heading', { name: '통지하고 정지 예약' })).toBeInViewport({
      ratio: 1,
    });
    await expect(confirm.getByRole('button', { name: '취소' })).toBeInViewport({ ratio: 1 });
    // 붙여 둔 버튼 줄은 대화상자의 바닥까지 닿는다: 버튼 아래로 글이 비치지 않는다
    const row = confirm.getByRole('button', { name: '취소' }).locator('..');
    const bottoms = await Promise.all([confirm.boundingBox(), row.boundingBox()]);
    const [panelBox, rowBox] = bottoms.map((box) => (box === null ? 0 : box.y + box.height));
    expect(Math.abs((panelBox ?? 0) - (rowBox ?? 0))).toBeLessThanOrEqual(2);
    // 끝까지 내리면 통지 문안의 마지막 글이 버튼 줄에 가리지 않는다
    await confirm.evaluate((panel) => {
      panel.scrollTop = panel.scrollHeight;
    });
    const notice = await confirm.getByText(/경고를 세 번 받고도/).boundingBox();
    const pinned = await row.boundingBox();
    expect((notice?.y ?? 0) + (notice?.height ?? 0)).toBeLessThanOrEqual(pinned?.y ?? 0);
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth),
    ).toBe(true);
    await expectNoViolations(page);
    await confirm.getByRole('button', { name: '통지하고 정지 예약' }).click();
    await expect(notices(page)).toContainText('정지를 알리고 예약했습니다.');
    await expect(page.getByRole('heading', { name: '처리 기록', exact: true })).toBeFocused();
    await expect(main(page).getByRole('region', { name: '처리 기록', exact: true })).toContainText(
      /부터 .+ 0시까지 정지/,
    );
  });

  test('서류를 더 올리고, 분쟁 중이면 법적 보류를 설정했다가 해제한다', async ({ page }) => {
    await registerTakedown(page);
    const files = main(page).getByRole('region', { name: '받은 서류' });
    const add = await openAdd(page, '서류 추가');
    await expectNoViolations(page);
    await chooseOption(add.getByRole('combobox', { name: /^서류 종류/ }), 'ATTACHMENT');
    await add
      .locator('input[type="file"]')
      .setInputFiles({ name: '소명자료.pdf', mimeType: 'application/pdf', buffer: PDF });
    await add.getByRole('button', { name: '업로드' }).click();
    await expectResult(page, '받은 서류', '서류를 보관했습니다.');
    await expect(files.getByRole('button', { name: '소명자료.pdf 열기(재인증)' })).toBeVisible();

    const hold = main(page).getByRole('region', { name: '법적 보류' });
    const form = await openAdd(page, '보류 설정');
    await form.getByRole('button', { name: '보류 설정' }).click();
    await expect(form.getByText('보류 사유를 입력해 주세요.')).toBeVisible();
    await expectNoViolations(page);
    await form.getByRole('textbox', { name: /보류 사유/ }).fill('손해배상 소송 중');
    const next = new Date();
    next.setMonth(next.getMonth() + 6);
    await form.getByLabel(/^다시 확인할 날/).fill(next.toISOString().slice(0, 10));
    await form.getByRole('button', { name: '보류 설정' }).click();
    await expectResult(page, '법적 보류', '법적 보류를 설정했습니다.');
    await expect(hold).toContainText('보류 중: 손해배상 소송 중');

    // 풀면 기록이 다음 자동 삭제 때 지워진다: 확인 단계를 거친다(WCAG 3.3.4). 취소하면 그대로다
    await hold.getByRole('button', { name: '보류 해제' }).click();
    const confirm = page.getByRole('alertdialog', { name: '보류 해제' });
    await expect(confirm).toContainText('복구할 수 없습니다');
    await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(confirm).toBeHidden();
    await expect(hold).toContainText('보류 중: 손해배상 소송 중');
    await hold.getByRole('button', { name: '보류 해제' }).click();
    await confirm.getByRole('button', { name: '보류 해제' }).click();
    await expectResult(page, '법적 보류', '법적 보류를 해제했습니다.');
    await expect(hold.getByText(/보류 중:/)).toHaveCount(0);
    // [보류 해제] 버튼이 사라지므로 초점은 구역 제목으로 간다
    await expect(page.getByRole('heading', { name: '법적 보류' })).toBeFocused();
  });

  test('처리 기록을 쓰는 동안 다른 창에서 먼저 처리했으면(409) 글을 남긴 채 대화상자 안에 알린다', async ({
    page,
  }) => {
    await registerTakedown(page);
    const form = await openAdd(page, '처리 기록 입력');
    await chooseOption(form.getByRole('combobox', { name: /할 일/ }), 'CLAIMANT_NOTIFIED');
    const how = form.getByRole('textbox', { name: /방법/ });
    await how.fill('전화로 알림');

    // 다른 창에서 보류를 설정했다
    const other = await page.context().newPage();
    await other.goto(page.url());
    const next = new Date();
    next.setMonth(next.getMonth() + 6);
    const hold = await openAdd(other, '보류 설정');
    await hold.getByRole('textbox', { name: /보류 사유/ }).fill('소송 중');
    await hold.getByLabel(/^다시 확인할 날/).fill(next.toISOString().slice(0, 10));
    await hold.getByRole('button', { name: '보류 설정' }).click();
    await expectResult(other, '법적 보류', '법적 보류를 설정했습니다.');
    await other.close();

    await form.getByRole('button', { name: '기록', exact: true }).click();
    const reload = form.getByRole('button', { name: '최신 내용 다시 불러오기' });
    await expect(reload).toBeVisible();
    await expect(how).toHaveValue('전화로 알림');
    await expectNoViolations(page);
    await reload.click();
    await expect(reload).toHaveCount(0);
    await expect(form.getByRole('combobox', { name: /할 일/ })).toBeFocused();

    // 입력한 것이 없으면 묻지 않고 닫히며 초점이 연 버튼으로 돌아간다
    await page.keyboard.press('Escape');
    await expect(form).toBeHidden();
    await expect(
      main(page).getByRole('button', { name: '처리 기록 입력', exact: true }),
    ).toBeFocused();
  });

  test('게시자가 여럿이면 요청이 나뉘고, 재개를 요구한 글만 남기거나 글을 나누면 새 요청이 "함께 접수된 요청"에 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/legal-requests/new');
    await chooseOption(main(page).getByRole('combobox', { name: /^근거/ }), 'COPYRIGHT_TAKEDOWN');
    await main(page).getByRole('radio', { name: '복제·전송의 중단' }).check();
    await fillClaimant(page);
    await chooseOption(main(page).getByRole('combobox', { name: /^글 종류/ }), 'member-post');
    await expect(main(page).getByText(/게시자마다 요청을 따로 등록합니다/)).toBeVisible();
    // 견본의 회원 글은 홀수·짝수 번호로 글쓴 회원이 둘이다: 3·5·7번은 한 사람, 4번은 다른 사람
    const targets = main(page).getByRole('group', { name: /^대상 글/ });
    // 검색어를 바꿔 가며 골라도 앞에 고른 글이 남고, [선택] 한 번으로 모두 들어간다
    const dialog = await openPicker(page, targets, '회원 글 찾기');
    for (const id of [3, 4, 5, 7]) {
      await checkRow(dialog, String(id), `견본 회원 글 ${String(id)} (${String(id)}번)`);
    }
    await dialog.getByRole('button', { name: '선택', exact: true }).click();
    await expect(targets.getByRole('listitem')).toHaveCount(4);
    await main(page).getByRole('button', { name: '등록', exact: true }).click();
    await expect(notices(page)).toContainText('요청 2건으로 나누어 등록하고');
    const together = main(page).getByRole('region', { name: '함께 접수된 요청' });
    await expect(together.getByRole('link')).toHaveCount(1);
    await expectNoViolations(page);

    // 권리주장자에게 한 번에 알린 일을 다른 요청에도 적는다
    const form = page.getByRole('dialog', { name: '처리 기록 입력' });
    const save = form.getByRole('button', { name: '기록', exact: true });
    const events = page.getByRole('heading', { name: '처리 기록', exact: true });
    await openAdd(page, '처리 기록 입력');
    await chooseOption(form.getByRole('combobox', { name: /할 일/ }), 'CLAIMANT_NOTIFIED');
    await form.getByRole('textbox', { name: /방법/ }).fill('전화');
    await form.getByRole('checkbox', { name: '함께 접수된 다른 요청 1건에도 기록' }).check();
    await save.click();
    await expect(events).toBeFocused();

    await openAdd(page, '처리 기록 입력');
    await chooseOption(form.getByRole('combobox', { name: /할 일/ }), 'NOTICE_DONE');
    await save.click();
    await expect(events).toBeFocused();

    // 글 나누기: 다시 합칠 수 없어 확인을 거친다
    const split = await openAdd(page, '글 나누기');
    await split.getByRole('checkbox', { name: /7번/ }).check();
    await split.getByRole('button', { name: '글 나누기' }).click();
    const confirm = page.getByRole('alertdialog', { name: '글 나누기' });
    await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
    await confirm.getByRole('button', { name: '글 나누기' }).click();
    await expect(events).toBeFocused();
    await expect(together.getByRole('link')).toHaveCount(2);

    // 재개를 요구한 글은 미리 고르지 않는다. 고르지 않은 글은 새 요청으로 나뉜다
    await openAdd(page, '처리 기록 입력');
    await chooseOption(form.getByRole('combobox', { name: /할 일/ }), 'RESUME_REQUESTED');
    await form.getByRole('textbox', { name: /^성명/ }).fill('홍길동');
    const requested = form.getByRole('group', { name: /^재개를 요구한 글/ });
    await save.click();
    await expect(requested.getByText('재개를 요구한 글을 선택해 주세요.')).toBeVisible();
    await expect(requested.getByRole('checkbox').first()).toBeFocused();
    await expectNoViolations(page);
    await requested.getByRole('checkbox', { name: /3번/ }).check();
    await save.click();
    await expect(events).toBeFocused();
    await expect(together.getByRole('link')).toHaveCount(3);
    await expect(
      main(page).getByRole('region', { name: '대상 글', exact: true }),
    ).not.toContainText('5번');
  });

  test('기관이 일부 글만 철회하면 철회 기록에서 글 나누기로 가고, 나눈 요청에 철회를 기록하면 남은 글은 계속 가려져 있다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/legal-requests/new');
    await chooseOption(main(page).getByRole('combobox', { name: /^근거/ }), 'KCC_ORDER');
    await main(page).getByRole('radio', { name: '취급의 거부·정지·제한' }).check();
    await main(page)
      .getByRole('textbox', { name: /^요청한 곳/ })
      .fill('방송미디어통신위원회');
    await main(page)
      .getByRole('textbox', { name: /^문서 번호/ })
      .fill('2026-77');
    await chooseOption(main(page).getByRole('combobox', { name: /^의견제출/ }), 'GIVEN');
    await main(page)
      .getByRole('radiogroup', { name: /게시자에게 알릴지/ })
      .getByRole('radio')
      .last()
      .check();
    await main(page)
      .getByRole('textbox', { name: /^그렇게 정한 이유/ })
      .fill('명령서에 비공개로 처리하라고 적혀 있음');
    await chooseOption(main(page).getByRole('combobox', { name: /^글 종류/ }), 'member-post');
    const targets = main(page).getByRole('group', { name: /^대상 글/ });
    const picker = await openPicker(page, targets, '회원 글 찾기');
    for (const id of [3, 4, 5]) {
      await checkRow(picker, String(id), `견본 회원 글 ${String(id)} (${String(id)}번)`);
    }
    await picker.getByRole('button', { name: '선택', exact: true }).click();
    await main(page).getByRole('button', { name: '등록', exact: true }).click();
    const posts = main(page).getByRole('region', { name: '대상 글', exact: true });
    await expect(posts.getByText('숨김 처리함')).toHaveCount(3);

    // 철회를 고르면 모두 다시 공개된다고 알리고, 일부만이면 바로 글 나누기로 간다
    const form = await openAdd(page, '처리 기록 입력');
    await chooseOption(form.getByRole('combobox', { name: /할 일/ }), 'WITHDRAWN');
    await expect(
      form.getByRole('list', { name: '기록하면 다시 공개되는 글' }).getByRole('listitem'),
    ).toHaveCount(3);
    await expectNoViolations(page);
    await form.getByRole('button', { name: '글 나누기' }).click();
    const split = page.getByRole('dialog', { name: '글 나누기' });
    await expect(split.getByRole('checkbox').first()).toBeFocused();
    // 취소하면 처음 연 버튼으로 돌아간다
    await page.keyboard.press('Escape');
    await expect(split).toBeHidden();
    await expect(
      main(page).getByRole('button', { name: '처리 기록 입력', exact: true }),
    ).toBeFocused();

    await openAdd(page, '글 나누기');
    await split.getByRole('checkbox', { name: /견본 회원 글 4/ }).check();
    await split.getByRole('button', { name: '글 나누기' }).click();
    const confirm = page.getByRole('alertdialog', { name: '글 나누기' });
    await expect(confirm.getByRole('list', { name: '새 요청으로 이동하는 글' })).toContainText(
      '견본 회원 글 4',
    );
    await expect(
      confirm.getByRole('list', { name: '이 요청에 남는 글' }).getByRole('listitem'),
    ).toHaveCount(2);
    await expectNoViolations(page);
    await confirm.getByRole('button', { name: '글 나누기' }).click();
    const together = main(page).getByRole('region', { name: '함께 접수된 요청' });
    await expect(together).toContainText('견본 회원 글 4');
    // 결과는 초점이 간 처리 기록 아래에 보이고, 화면을 올리지 않고 그 링크로 새 요청에 간다
    const history = main(page).getByRole('region', { name: '처리 기록', exact: true });
    await expect(history.getByRole('heading')).toBeFocused();
    await expect(history.getByRole('status')).toContainText(/이동한 글은 새 요청 \d+에 있고/);
    const toCreated = history.getByRole('link', { name: /^요청 \d+ 보기$/ });
    await expect(toCreated).toBeInViewport();
    await expectNoViolations(page);

    // 새 요청에 철회를 기록하면 옮긴 글만 풀리고, 남은 글은 계속 가려진다고 제목으로 알린다
    await toCreated.click();
    await expect(posts).toContainText('견본 회원 글 4');
    // 앞 요청의 결과는 따라오지 않고, 처리 기록에서 앞 요청으로 돌아갈 수 있다
    await expect(history.getByRole('status')).toBeEmpty();
    await expect(history.getByRole('link', { name: /^요청 \d+$/ })).toHaveCount(1);
    await openAdd(page, '처리 기록 입력');
    await chooseOption(form.getByRole('combobox', { name: /할 일/ }), 'WITHDRAWN');
    await expect(
      form.getByRole('list', { name: '기록하면 다시 공개되는 글' }).getByRole('listitem'),
    ).toHaveText(/견본 회원 글 4/);
    await expect(
      form.getByRole('list', { name: /^계속 숨김 처리되는 글/ }).getByRole('listitem'),
    ).toHaveText([/견본 회원 글 3/, /견본 회원 글 5/]);
    await form.getByRole('button', { name: '기록', exact: true }).click();
    await expect(posts.getByText('숨김 처리함')).toHaveCount(0);
    await expect(together.getByText('숨김 처리함')).toHaveCount(2);

    // 좁은 화면에서도 옆으로 넘치지 않는다
    await page.setViewportSize({ width: 320, height: 720 });
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth),
    ).toBe(true);
  });

  test('저작권 게시중단은 권리주장자가 철회하면 재개 요청을 기다리지 않고 철회를 기록해 글을 다시 공개하고 끝낸다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 720 });
    await registerTakedown(page);
    const posts = main(page).getByRole('region', { name: '대상 글', exact: true });
    await expect(posts.getByText('숨김 처리함')).toHaveCount(1);
    const form = await openAdd(page, '처리 기록 입력');
    await chooseOption(form.getByRole('combobox', { name: /할 일/ }), 'WITHDRAWN');
    await expect(form.getByText(/권리주장자나 그 대리인이/)).toContainText(
      '중단한 사실을 이메일로 알린 게시자에게는 다시 공개한 사실도 이메일로 알립니다.',
    );
    await expect(
      form.getByRole('list', { name: '기록하면 다시 공개되는 글' }).getByRole('listitem'),
    ).toHaveCount(1);
    await expect(form.getByRole('textbox', { name: /^메모/ })).toHaveAccessibleDescription(
      /\[서류 추가\]/,
    );
    await expectNoViolations(page);
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth),
    ).toBe(true);
    await form.getByRole('textbox', { name: /^메모/ }).fill('권리주장자가 이메일로 철회함');
    await form.getByRole('button', { name: '기록', exact: true }).click();
    await expect(posts.getByText('숨김 처리함')).toHaveCount(0);
    const history = main(page).getByRole('region', { name: '처리 기록', exact: true });
    await expect(history).toContainText('요청 철회');
    await expect(history).toContainText('게시자에게 다시 공개한 사실을 알림');
    await expect(
      main(page).getByRole('button', { name: '처리 기록 입력', exact: true }),
    ).toHaveCount(0);
  });

  test('320px 화면: 나뉜 요청의 목록과 상세가 옆으로 넘치지 않는다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 720 });
    await openLoggedIn(page, '/legal-requests/new');
    await chooseOption(main(page).getByRole('combobox', { name: /^근거/ }), 'COPYRIGHT_TAKEDOWN');
    await main(page).getByRole('radio', { name: '복제·전송의 중단' }).check();
    await fillClaimant(page);
    await chooseOption(main(page).getByRole('combobox', { name: /^글 종류/ }), 'member-post');
    const targets = main(page).getByRole('group', { name: /^대상 글/ });
    const dialog = await openPicker(page, targets, '회원 글 찾기');
    for (const id of [3, 4, 5]) {
      await checkRow(dialog, String(id), `견본 회원 글 ${String(id)} (${String(id)}번)`);
    }
    await dialog.getByRole('button', { name: '선택', exact: true }).click();
    await main(page).getByRole('button', { name: '등록', exact: true }).click();
    await expect(main(page).getByRole('region', { name: '함께 접수된 요청' })).toBeVisible();
    const fits = () =>
      page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth);
    expect(await fits()).toBe(true);
    await page.goto('/legal-requests');
    await expect(main(page).getByText('/member-posts/3 외 1건')).toBeVisible();
    expect(await fits()).toBe(true);
    await expectNoViolations(page);
  });

  test('저작권 수령인을 공지하지 않았어도 등록은 되고 상세 화면이 알리며, 320px에서도 넘치지 않는다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 720 });
    await page.route('**/api/public/copyright-agent', async (route) => {
      const agent = (await (await route.fetch()).json()) as Record<string, unknown>;
      await route.fulfill({ json: { ...agent, configured: false } });
    });
    await registerTakedown(page);
    const warning = main(page).locator('[data-kasl-copyright-agent-missing]');
    await expect(warning).toContainText('수령인을 아직 공지하지 않았습니다');
    await expect(warning.getByRole('link', { name: '수령인 지정하기' })).toHaveAttribute(
      'href',
      /\/site-settings\?tab=copyright$/,
    );
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth),
    ).toBe(true);
    await expectNoViolations(page);
  });

  test('재개 통보에는 재개 요청서를 붙여야 하므로, 올리지 않았으면 재개를 인정하기 전에 알린다. 인정하지 않으면 남은 재개 요청 기간을 알린다', async ({
    page,
  }) => {
    await registerTakedown(page);
    const form = page.getByRole('dialog', { name: '처리 기록 입력' });
    const todo = form.getByRole('combobox', { name: /할 일/ });
    const save = form.getByRole('button', { name: '기록', exact: true });
    await openAdd(page, '처리 기록 입력');
    await chooseOption(todo, 'NOTICE_DONE');
    await form.getByLabel(/^게시자가 통보를 받은 날/).fill(new Date().toISOString().slice(0, 10));
    await save.click();
    await expect(main(page).getByRole('region', { name: '요청 내용' })).toContainText(
      '재개 요청 기간',
    );
    await openAdd(page, '처리 기록 입력');
    await chooseOption(todo, 'RESUME_REQUESTED');
    await form.getByRole('textbox', { name: /^성명/ }).fill('홍길동');
    await save.click();
    await expect(main(page).getByRole('region', { name: '요청 내용' })).toContainText(
      '재개 요청 판단',
    );
    await openAdd(page, '처리 기록 입력');
    await chooseOption(todo, 'RESUME_DECISION');
    await form.getByRole('radio', { name: '인정함(재개 예정)' }).check();
    await expect(form.getByText(/^재개 요청서가 업로드되지 않았습니다/)).toBeVisible();
    await expectNoViolations(page);

    // 인정하지 않아도 기간이 남았으면 이유와 날짜를 알리고 삭제는 고를 수 없다
    await form.getByRole('radio', { name: '인정하지 않음' }).check();
    await form.getByRole('radio', { name: '알리지 않음' }).check();
    await form.getByRole('textbox', { name: /인정하지 않는 이유/ }).fill('자료가 없음');
    await save.click();
    await expect(main(page).getByText(/재개 요청 기간이 .+까지 남아 있습니다/)).toBeVisible();
    await expectNoViolations(page);
  });

  test('법이 정한 재개예정일의 기간이 지났으면 저장하기 전에 경고하고, 먼 날도 경고만 하고 저장한다', async ({
    page,
  }, testInfo) => {
    const dayAfter = (days: number) =>
      new Date(Date.now() + days * 86_400_000).toISOString().slice(0, 10);
    await page.setViewportSize({ width: 320, height: 720 });
    await registerTakedown(page);
    const form = page.getByRole('dialog', { name: '처리 기록 입력' });
    const todo = form.getByRole('combobox', { name: /할 일/ });
    const save = form.getByRole('button', { name: '기록', exact: true });
    const summary = main(page).getByRole('region', { name: '요청 내용' });
    await openAdd(page, '처리 기록 입력');
    await chooseOption(todo, 'NOTICE_DONE');
    await form.getByLabel(/^게시자가 통보를 받은 날/).fill(dayAfter(-30));
    await save.click();
    await expect(summary).toContainText('재개 요청 기간');
    await openAdd(page, '처리 기록 입력');
    await chooseOption(todo, 'RESUME_REQUESTED');
    await form.getByLabel(/^있었던 날/).fill(dayAfter(-20));
    await form.getByRole('textbox', { name: /^성명/ }).fill('홍길동');
    await save.click();
    await expect(summary).toContainText('재개 요청 판단');
    await expect(main(page).getByRole('region', { name: '기한' })).toContainText(
      '끝나는 날의 제한 없음',
    );

    await openAdd(page, '처리 기록 입력');
    await chooseOption(todo, 'RESUME_DECISION');
    await form.getByRole('radio', { name: '인정함(재개 예정)' }).check();
    const resumeOn = form.getByLabel(/^재개예정일/).and(form.locator('input'));
    await expect(resumeOn).toHaveValue(dayAfter(1));
    await expect(form.getByText('법이 정한 재개예정일의 기간이 이미 지났습니다')).toBeVisible();
    await expect(page.locator('[data-kasl-live] [role="status"]')).toContainText(
      '법이 정한 재개예정일의 기간이 이미 지났습니다',
    );
    await resumeOn.fill(dayAfter(31));
    const later = form.getByText('선택한 날이 가장 이른 날보다 30일 늦습니다');
    await expect(later).toBeVisible();
    await expect(resumeOn).toHaveAccessibleDescription(/30일 늦습니다/);
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth),
    ).toBe(true);
    await expectNoViolations(page);
    await later.scrollIntoViewIfNeeded();
    await page.screenshot({ path: testInfo.outputPath('late-resume.png') });
    await save.click();
    await expect(summary).toContainText('재개 예정');
  });

  test('처리한 뒤 새 내용이 늦게 그려져 화면이 짧아져도 결과와 구역 제목이 창 안에 남는다', async ({
    page,
  }) => {
    // 다시 받은 내용은 `setTimeout(0)` 차례에 그려진다. 그 차례를 늦춰, 느린 기기에서처럼 결과보다 나중에 오게 한다
    await page.addInitScript(() => {
      const original = window.setTimeout.bind(window);
      const late = (handler: () => void, delay?: number, ...rest: unknown[]) =>
        original(handler, delay === undefined || delay === 0 ? 30 : delay, ...rest);
      window.setTimeout = late as typeof window.setTimeout;
    });
    await registerTakedown(page);
    const form = await openAdd(page, '처리 기록 입력');
    await chooseOption(form.getByRole('combobox', { name: /할 일/ }), 'NOTICE_DONE');
    await form.getByLabel(/^게시자가 통보를 받은 날/).fill(new Date().toISOString().slice(0, 10));
    await form.getByRole('button', { name: '기록', exact: true }).click();
    await expectResult(page, '처리 기록', '기록했습니다.');
    const heading = main(page).getByRole('heading', { name: '처리 기록', exact: true });
    await expect(heading).toBeFocused();
    await expect(heading).toBeInViewport();
  });

  test('목록: 기다리기만 하는 단계의 날짜가 무엇인지와 요청 번호를 보이고 1280px에서 표가 넘치지 않는다', async ({
    page,
  }) => {
    await registerTakedown(page);
    const form = await openAdd(page, '처리 기록 입력');
    await chooseOption(form.getByRole('combobox', { name: /할 일/ }), 'NOTICE_DONE');
    await form.getByLabel(/^게시자가 통보를 받은 날/).fill(new Date().toISOString().slice(0, 10));
    await form.getByRole('button', { name: '기록', exact: true }).click();
    await expectResult(page, '처리 기록', '기록했습니다.');
    await page.goto('/legal-requests');
    const table = main(page).getByRole('table', { name: '기관 요청 목록' });
    await expect(table).toContainText('재개 요청 기한');
    await expect(table).toContainText('요청 번호');
    expect(
      await table.evaluate((element) => {
        const box = element.parentElement;
        return box === null ? -1 : box.scrollWidth - box.clientWidth;
      }),
    ).toBeLessThanOrEqual(1);
  });

  test('접근성: 등록 화면과 상세 화면에 axe 위반이 없다', async ({ page }) => {
    await openLoggedIn(page, '/legal-requests/new');
    await chooseOption(main(page).getByRole('combobox', { name: /^근거/ }), 'COPYRIGHT_EMERGENCY');
    await main(page).getByRole('radio', { name: '접속차단' }).check();
    await chooseOption(main(page).getByRole('combobox', { name: /^글 종류/ }), 'comment');
    await pickTargetPost(page);
    await expectNoViolations(page);

    await registerTakedown(page);
    await expectNoViolations(page);
  });

  test('320px 화면: 처리 기록 대화상자가 옆으로 넘치지 않고, 입력한 뒤 Esc를 누르면 버릴지 묻는다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 568 });
    await registerTakedown(page);
    const opener = main(page).getByRole('button', { name: '처리 기록 입력', exact: true });
    await opener.press('Enter');
    const form = page.getByRole('dialog', { name: '처리 기록 입력' });
    const todo = form.getByRole('combobox', { name: /할 일/ });
    await expect(todo).toBeFocused();
    await chooseOption(todo, 'NOTE');
    await form.getByRole('textbox', { name: /메모/ }).fill('통화함');
    expect(await form.evaluate((panel) => panel.scrollWidth <= panel.clientWidth)).toBe(true);
    await expectNoViolations(page);
    await page.keyboard.press('Escape');
    await expect(form.getByRole('button', { name: '계속 입력' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(form.getByRole('textbox', { name: /메모/ })).toHaveValue('통화함');
    await page.keyboard.press('Escape');
    await form.getByRole('button', { name: '저장하지 않고 닫기' }).press('Enter');
    await expect(form).toBeHidden();
    await expect(opener).toBeFocused();
  });
});

test.describe('처리 기록 다운로드', () => {
  test('사유를 적고 재인증을 거쳐 CSV를 받는다. 사유와 기간은 쿼리로 간다', async ({ page }) => {
    await registerTakedown(page);
    await page.goto('/legal-requests');
    await expect(h1(page, '기관 요청')).toBeVisible();

    const requested = page.waitForRequest((request) => request.url().includes('/export'));
    const download = page.waitForEvent('download');
    await main(page).getByRole('button', { name: '처리 기록 다운로드' }).click();
    const dialog = page.getByRole('dialog', { name: '처리 기록 다운로드' });
    await expect(dialog).toContainText('연락처는 담지 않습니다');
    await dialog.getByLabel('사유').fill('저작권 분쟁 자료 제출');
    await dialog.getByRole('button', { name: '처리 기록 다운로드' }).click();
    await page
      .getByRole('dialog', { name: '본인 확인이 필요합니다' })
      .getByRole('button', { name: '패스키로 인증' })
      .click();

    expect((await download).suggestedFilename()).toMatch(/^legal-requests-.+\.csv$/);
    const url = new URL((await requested).url());
    expect(url.searchParams.get('reason')).toBe('저작권 분쟁 자료 제출');
    expect(url.searchParams.get('from')).toMatch(/^\d{4}-\d{2}-01$/);
  });
});
