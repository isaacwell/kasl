import { type Locator, type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  expectNoViolations,
  h1,
  openForAxe,
  openLoggedIn,
  present,
  useTheme,
  actionStatus,
} from './auth-helpers.ts';

/*
 * 정보주체 요구 (`/privacy-requests`, 메뉴 `privacy-requests`): 접수 → 본인 확인 → 결정 → 결과 통지.
 * 가짜 서버의 처음 상태(`fake-privacy-requests.ts`): 기한이 사흘 남은 열린 열람 요구(1번), 법적 보류에 이어진
 * 열린 열람 요구(2번), 종결한 삭제 요구(3번). 공공기관만 쓰는 근거는 선택지에 없다.
 * 날짜는 화면이 받은 오늘(날짜 칸의 `max`)을 그대로 쓴다: 테스트가 시계를 따로 읽지 않는다.
 */

test.use({ baseURL: LOCALHOST });

const main = (page: Page) => page.getByRole('main');
const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });

/** 날짜 칸에 화면이 허용하는 마지막 날(오늘)을 넣는다 */
async function fillToday(page: Page, label: RegExp): Promise<void> {
  const input = main(page).getByLabel(label);
  const today = await input.getAttribute('max');
  expect(today).toMatch(/^\d{4}-\d{2}-\d{2}$/);
  await input.fill(today ?? '');
}

/**
 * 열람 요구를 처리함·일부 처리함·정보 없음으로 정할 때 대장의 기록 밖 제공(가짜 대장 2번)과 원본에서 확인할 계속 제공
 * (가짜 목록 3번)마다 원본 명단 확인을 고른다
 */
async function checkUnlisted(page: Page): Promise<void> {
  const groups = main(page)
    .locator('[data-kasl-request-unlisted-checks], [data-kasl-request-recipient-checks]')
    .getByRole('radiogroup');
  for (let at = 0; at < (await groups.count()); at += 1) {
    await groups.nth(at).getByRole('radio', { name: '원본 명단에 없음' }).check();
  }
}

async function fillIntake(page: Page): Promise<void> {
  const form = main(page);
  await fillToday(page, /^받은 날/);
  await form.getByRole('radio', { name: '이메일' }).check();
  await form.getByRole('checkbox', { name: '열람(제35조)' }).check();
  await form.getByRole('radio', { name: '본인' }).check();
  await form.getByRole('textbox', { name: /무엇을 요구했는지/ }).fill('문의 내용의 열람');
  await form.getByRole('textbox', { name: /^이름/ }).fill('시험 요청인');
  await form.getByRole('textbox', { name: /^연락처/ }).fill('requester@example.com');
}

test.describe('정보주체 요구', () => {
  test('요구를 접수하고 본인 확인·거절 결정을 적은 뒤 결과 통지로 종결한다', async ({ page }) => {
    await openLoggedIn(page, '/privacy-requests');
    await expect(h1(page, '정보주체 요구')).toBeVisible();
    await expect(
      main(page).getByText(/받은 날부터 10일 안에 요구한 사람에게 결과를 알려야 합니다/),
    ).toBeVisible();
    await expect(main(page).getByRole('cell', { name: /^기한 .*\(3일 남음\)$/ })).toBeVisible();

    await main(page).getByRole('link', { name: '요구 접수' }).click();
    await expect(h1(page, '요구 접수')).toBeVisible();
    await main(page).getByRole('button', { name: '접수' }).click();
    await expect(
      main(page).getByText('받은 날을 입력해 주세요. 오늘이거나 그 전이어야 합니다.'),
    ).toBeVisible();
    await expect(main(page).getByLabel(/^받은 날/)).toBeFocused();

    await fillIntake(page);
    await main(page).getByRole('button', { name: '접수' }).click();
    await expect(notices(page)).toContainText('요구를 접수했습니다.');
    await expect(page.getByRole('heading', { level: 1, name: /\(4번\)$/ })).toBeVisible();
    await expect(page.locator('[data-kasl-privacy-request-deadline]')).toHaveText(
      /^기한 .*\(10일 남음\)$/,
    );

    await main(page)
      .getByRole('textbox', { name: /본인 확인 방법/ })
      .fill('회신 메일로 받은 내용 대조');
    await main(page).getByRole('radio', { name: '거절함' }).check();
    const basis = main(page).getByRole('radiogroup', { name: /거절·일부 제한의 근거/ });
    // 열람의 근거는 셋이고, 공공기관만 쓰는 3호는 목록에 없으며 이유가 읽힌다
    await expect(basis.getByRole('radio')).toHaveCount(3);
    await expect(basis.getByRole('radio', { name: /제35조 제4항 제3호/ })).toHaveCount(0);
    await expect(basis).toHaveAccessibleDescription(/제35조 제4항 제3호.*목록에 없습니다/);
    await basis.getByRole('radio', { name: /제35조 제4항 제2호/ }).check();
    await main(page)
      .getByRole('textbox', { name: /이의제기 방법/ })
      .fill('개인정보 보호책임자에게 전자우편');
    await main(page).getByRole('button', { name: '결정 기록' }).click();
    await expect(actionStatus(page, '결정을 기록했습니다.')).toBeInViewport();

    await expect(
      main(page).getByText('결과를 알리면 요구한 사람의 이름·연락처 원문을 삭제합니다.'),
    ).toBeVisible();
    await fillToday(page, /^결과를 알린 날/);
    await main(page)
      .getByRole('textbox', { name: /^알린 방법/ })
      .fill('전자우편');
    await main(page).getByRole('button', { name: '통지 기록' }).click();
    const dialog = page.getByRole('alertdialog');
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    await dialog.getByRole('button', { name: '기록하고 종결' }).click();

    await expect(actionStatus(page, '결과 통지를 기록하고 요구를 종결했습니다.')).toBeInViewport();
    await expect(main(page).getByText('종결', { exact: true })).toBeVisible();
    await expect(main(page).getByText('결과를 알려 삭제했습니다')).toHaveCount(2);
  });

  test('법정대리인의 요구는 확인 서류를 고르기 전에 결정하지 못하고, 고른 서류가 기록에 남는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/privacy-requests/new');
    await expect(h1(page, '요구 접수')).toBeVisible();
    await fillIntake(page);
    await main(page)
      .getByRole('radio', {
        name: '만 14세 미만 아동의 법정대리인(「개인정보 보호법」 제38조 제2항)',
      })
      .check();
    await expect(main(page).getByText('법정대리인의 서류는 사례마다 선택합니다')).toBeVisible();
    // 접수 때는 비워 둘 수 있다
    await main(page).getByRole('button', { name: '접수' }).click();
    await expect(notices(page)).toContainText('요구를 접수했습니다.');
    // 알림은 상세로 옮기기 전에 뜬다: 접수 폼에도 같은 이름의 칸이 있어 상세가 뜬 것을 먼저 본다
    await expect(page.getByRole('heading', { level: 1, name: /\(4번\)$/ })).toBeVisible();

    await main(page)
      .getByRole('textbox', { name: /본인 확인 방법/ })
      .fill('방문해 보호자 신분증 확인');
    await main(page).getByRole('radio', { name: '요구대로 처리함' }).check();
    await main(page).getByRole('button', { name: '결정 기록' }).click();
    const proof = main(page).getByRole('radiogroup', { name: /받은 확인 서류/ });
    await expect(
      proof.getByText('대리권을 확인한 서류를 선택해 주세요. 결정하기 전에 꼭 선택해야 합니다.'),
    ).toBeVisible();
    await expect(proof.getByRole('radio').first()).toBeFocused();

    await proof.getByRole('radio', { name: /^법정대리인임을 증명하는 서류/ }).check();
    await checkUnlisted(page);
    await main(page).getByRole('button', { name: '결정 기록' }).click();
    await expect(actionStatus(page, '결정을 기록했습니다.')).toBeInViewport();
    await expect(
      main(page).getByText('법정대리인임을 증명하는 서류(가족관계증명서, 후견 등기사항증명서 등)'),
    ).toBeVisible();
  });

  test('확인하기 전에 거둬들인 요구는 확인 방법·서류 없이 경로와 사유를 남겨 결정하고, 결정한 요구는 확인 방법을 비울 수 없다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/privacy-requests/new');
    await expect(h1(page, '요구 접수')).toBeVisible();
    await fillIntake(page);
    await main(page)
      .getByRole('radio', {
        name: '만 14세 미만 아동의 법정대리인(「개인정보 보호법」 제38조 제2항)',
      })
      .check();
    // 접수 때는 서류를 비워도 된다: 잘못 골랐으면 비운 상태로 되돌린다
    const intakeProof = main(page).getByRole('radiogroup', { name: /받은 확인 서류/ });
    const notYet = intakeProof.getByRole('radio', { name: '아직 확인하지 않음' });
    await expect(notYet).toBeChecked();
    await intakeProof.getByRole('radio', { name: /^위임장/ }).check();
    await notYet.check();
    await main(page).getByRole('button', { name: '접수' }).click();
    await expect(page.getByRole('heading', { level: 1, name: /\(4번\)$/ })).toBeVisible();

    const identity = main(page).getByRole('textbox', { name: /본인 확인 방법/ });
    const proof = main(page).getByRole('radiogroup', { name: /받은 확인 서류/ });
    await expect(identity).toHaveAttribute('required', '');
    await expect(proof).toHaveAttribute('aria-required', 'true');
    await main(page).getByRole('radio', { name: '요구한 사람이 취하함' }).check();
    await expect(identity).not.toHaveAttribute('required', '');
    await expect(proof).not.toHaveAttribute('aria-required', 'true');
    const note = main(page).getByRole('textbox', { name: /취하한 경로와 사유/ });
    await main(page).getByRole('button', { name: '결정 기록' }).click();
    await expect(main(page).getByText(/취하한 경로와 사유를 입력해 주세요/)).toBeVisible();
    await expect(note).toBeFocused();

    await note.fill('오늘 전화로 보호자가 요구를 취하함(서류를 내기 전)');
    await main(page).getByRole('button', { name: '결정 기록' }).click();
    await expect(actionStatus(page, '결정을 기록했습니다.')).toBeInViewport();
    // 단계 목록과 결정의 확인 방법·받은 서류 줄
    await expect(main(page).getByText('본인 확인: 확인하기 전에 취하함')).toBeVisible();
    await expect(main(page).getByText('확인하기 전에 취하함', { exact: true })).toHaveCount(2);
    await expect(
      main(page).getByText('오늘 전화로 보호자가 요구를 취하함(서류를 내기 전)'),
    ).toBeVisible();

    // 처리함으로 다시 정하면 확인이 다시 필요하고, 정한 뒤에는 접수 고치기로 확인 방법을 비울 수 없다
    await main(page).getByRole('button', { name: '결정 수정' }).click();
    await main(page).getByRole('radio', { name: '요구대로 처리함' }).check();
    await identity.fill('방문해 보호자 신분증 확인');
    await proof.getByRole('radio', { name: /^법정대리인임을 증명하는 서류/ }).check();
    await checkUnlisted(page);
    await main(page).getByRole('button', { name: '결정 기록' }).click();
    // 알림 영역에는 앞 결정의 같은 알림이 남아 있을 수 있다: 결정 폼이 닫히고 [결정 수정]이 돌아온 것을 본다
    await expect(main(page).getByRole('button', { name: '결정 수정' })).toBeVisible();

    await main(page).getByRole('link', { name: '접수 내용 수정' }).click();
    const editIdentity = main(page).getByRole('textbox', { name: /본인 확인 방법/ });
    await expect(editIdentity).toHaveAttribute('required', '');
    await editIdentity.fill('');
    await main(page).getByRole('button', { name: '수정 내용 저장' }).click();
    await expect(
      main(page).getByText(/결과를 정한 요구라 본인\(대리인\) 확인 방법을 비울 수 없습니다/),
    ).toBeVisible();
    await expect(editIdentity).toBeFocused();
  });

  test('본인 확인이 끝내 되지 않으면 거절이 아닌 결과로, 확인 요청 기록과 통지문을 남겨 닫는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/privacy-requests/1');
    await expect(page.locator('[data-kasl-privacy-request-deadline]')).toBeVisible();
    await main(page).getByRole('button', { name: '확인되지 않아 종결', exact: true }).click();
    const form = main(page).locator('[data-kasl-unverified-form]');
    await expect(
      form.getByRole('heading', { name: '확인되지 않아 종결', exact: true }),
    ).toBeVisible();
    // 거절 근거 목록 대신 정해진 근거, 받지 않은 서류 안내, 법정 기한과 열람 연기로 가는 길
    await expect(
      form.getByText('개인정보 보호법 시행령 제46조 제1항', { exact: true }),
    ).toBeVisible();
    await expect(
      form.getByText(/신분증 사본 등\)를 요구했다가 제출하지 않았다는 이유로는/),
    ).toBeVisible();
    await expect(form.getByText(/법정 기한: 받은 날부터 10일, .*\(3일 남음\)/)).toBeVisible();
    await expect(form.getByRole('button', { name: '열람 연기' })).toBeVisible();

    await form.getByRole('button', { name: '확인되지 않아 종결', exact: true }).click();
    await expect(form.getByRole('checkbox', { name: /위 안내를 읽었습니다/ })).toBeFocused();

    await form.getByRole('checkbox', { name: /위 안내를 읽었습니다/ }).check();
    await fillToday(page, /확인 요청 1의 요청한 날/);
    await form.getByRole('combobox', { name: /확인 요청 1의 연락 경로/ }).click();
    await page.getByRole('option', { name: '이메일' }).click();
    await form
      .getByRole('textbox', { name: /확인 요청 1의 요청한 확인 방법/ })
      .fill('문의할 때 적은 이메일로 회신 요청');
    await form.getByRole('radio', { name: /응답 없음/ }).check();
    await form
      .getByRole('textbox', { name: /이의제기 방법/ })
      .fill('개인정보 보호책임자에게 전자우편');
    await form.getByRole('textbox', { name: /지금 종결하는 사유/ }).fill('기한까지 응답 없음');
    const text = form.getByRole('textbox', { name: /^통지문/ });
    await expect(text).toHaveValue(/본인\(대리인\) 확인이 되지 않아 처리하지 못함/);
    await expect(text).toHaveValue(/문의할 때 적은 이메일로 회신 요청/);
    await expect(text).toHaveValue(/이의제기 방법: 개인정보 보호책임자에게 전자우편/);
    await expect(text).not.toHaveValue(/시험 요청인|requester@example\.com|응답 없음/);
    await expect(form.getByText('보낼 연락처: requester@example.com')).toBeVisible();

    await fillToday(page, /^결과를 알린 날/);
    await form.getByRole('textbox', { name: /^알린 방법/ }).fill('전자우편');
    await form.getByRole('button', { name: '확인되지 않아 종결', exact: true }).click();
    const dialog = page.getByRole('alertdialog');
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    await dialog.getByRole('button', { name: '기록하고 종결' }).click();

    await expect(
      actionStatus(page, '확인되지 않아 처리하지 못한 것으로 기록하고 요구를 종결했습니다.'),
    ).toBeInViewport();
    await expect(main(page).getByText('본인 확인: 확인되지 않음')).toBeVisible();
    await expect(
      main(page).getByText('본인(대리인) 확인이 되지 않아 처리하지 못함', { exact: true }),
    ).toBeVisible();
    await expect(main(page).getByText(/이메일: 문의할 때 적은 이메일로 회신 요청/)).toBeVisible();
    await expect(main(page).getByText('결과를 알려 삭제했습니다')).toHaveCount(2);
  });

  test('확인한 방법에 신분증의 번호를 적으면 그 칸에 까닭을 알리고 적은 글을 남긴다', async ({
    page,
  }) => {
    const refusal = '번호를 삭제하고 방법만 입력해 주세요.';
    const guidance = /주민등록번호 등 .+ 번호와 이름, 연락처는 입력하지 않습니다/;
    const refused = async (box: Locator, value: string) => {
      await expect(box).toBeFocused();
      await expect(box).toHaveAttribute('aria-invalid', 'true');
      await expect(box).toHaveAccessibleDescription(new RegExp(refusal));
      await expect(box).toHaveValue(value);
    };
    const number = '신분증 900101-1234560 확인';

    await openLoggedIn(page, '/privacy-requests/new');
    await expect(h1(page, '요구 접수')).toBeVisible();
    await fillIntake(page);
    await main(page)
      .getByRole('radio', {
        name: '만 14세 미만 아동의 법정대리인(「개인정보 보호법」 제38조 제2항)',
      })
      .check();
    await main(page)
      .getByRole('radio', { name: /^그 밖의 방법/ })
      .check();
    const identity = main(page).getByRole('textbox', { name: /본인 확인 방법/ });
    const note = main(page).getByRole('textbox', { name: /^확인한 방법/ });
    await expect(identity).toHaveAccessibleDescription(guidance);
    await expect(note).toHaveAccessibleDescription(guidance);
    await identity.fill(number);
    await note.fill('등록된 전화번호로 전화해 확인');
    await main(page).getByRole('button', { name: '접수' }).click();
    await refused(identity, number);
    await identity.fill('방문해 신분증으로 확인');
    await note.fill(number);
    await main(page).getByRole('button', { name: '접수' }).click();
    await refused(note, number);
    await note.fill('등록된 전화번호로 전화해 확인');
    await main(page).getByRole('button', { name: '접수' }).click();
    await expect(page.getByRole('heading', { level: 1, name: /\(4번\)$/ })).toBeVisible();

    // 통지문에 그대로 들어가는 칸
    await page.goto('/privacy-requests/1');
    await main(page).getByRole('button', { name: '확인되지 않아 종결', exact: true }).click();
    const form = main(page).locator('[data-kasl-unverified-form]');
    await form.getByRole('checkbox', { name: /위 안내를 읽었습니다/ }).check();
    await fillToday(page, /확인 요청 1의 요청한 날/);
    await form.getByRole('combobox', { name: /확인 요청 1의 연락 경로/ }).click();
    await page.getByRole('option', { name: '이메일' }).click();
    const method = form.getByRole('textbox', { name: /확인 요청 1의 요청한 확인 방법/ });
    await expect(method).toHaveAccessibleDescription(guidance);
    await method.fill(number);
    await form.getByRole('radio', { name: /응답 없음/ }).check();
    await form.getByRole('textbox', { name: /이의제기 방법/ }).fill('전자우편');
    await form.getByRole('textbox', { name: /지금 종결하는 사유/ }).fill('기한까지 응답 없음');
    await fillToday(page, /^결과를 알린 날/);
    await form.getByRole('textbox', { name: /^알린 방법/ }).fill('전자우편');
    await form.getByRole('button', { name: '확인되지 않아 종결', exact: true }).click();
    await page.getByRole('alertdialog').getByRole('button', { name: '기록하고 종결' }).click();
    await refused(method, number);
  });

  test('확인되지 않아 닫기는 열면 첫 칸으로, 취소하면 연 버튼으로 초점이 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/privacy-requests/1');
    const close = main(page).getByRole('button', { name: '확인되지 않아 종결', exact: true });
    await close.click();
    await expect(main(page).getByRole('checkbox', { name: /위 안내를 읽었습니다/ })).toBeFocused();
    await main(page)
      .locator('[data-kasl-unverified-form]')
      .getByRole('button', { name: '취소' })
      .click();
    await expect(close).toBeFocused();
  });

  test('접수 내용은 별도 화면에서 고친다: 취소하거나 저장하면 상세로 돌아가고, 적은 내용이 있으면 떠나기 전에 확인한다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/privacy-requests/1');
    const edit = main(page).getByRole('link', { name: '접수 내용 수정' });
    await edit.press('Enter');
    await expect(h1(page, '접수 내용 수정')).toBeVisible();
    await expect(main(page).getByRole('button', { name: '결정 기록' })).toHaveCount(0);
    await main(page).getByRole('link', { name: '취소' }).press('Enter');
    await expect(edit).toBeVisible();

    await edit.press('Enter');
    const wanted = main(page).getByRole('textbox', { name: /무엇을 요구했는지/ });
    await wanted.fill('가입 정보와 문의 내용의 열람');
    await main(page).getByRole('link', { name: '취소' }).click();
    await page.getByRole('alertdialog').getByRole('button').first().click();
    await expect(wanted).toHaveValue('가입 정보와 문의 내용의 열람');
    // 확인 창이 닫히며 초점을 [취소]로 돌려준 뒤에 키를 누른다. 그 전에 누르면 초점이 옮겨 가 저장이 눌리지 않는다
    await expect(main(page).getByRole('link', { name: '취소' })).toBeFocused();
    await main(page).getByRole('button', { name: '수정 내용 저장' }).press('Enter');
    await expect(edit).toBeVisible();
    await expect(notices(page)).toContainText('접수 내용을 수정했습니다.');
    await expect(main(page).getByText('가입 정보와 문의 내용의 열람')).toBeVisible();
  });

  test('열람 연기를 입력하다 Esc를 누르면 묻고, 묻는 중의 Esc는 쓰던 칸으로 돌아간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/privacy-requests/1');
    const opener = main(page).getByRole('button', { name: '열람 연기' });
    const dialog = page.getByRole('dialog', { name: '열람 연기' });
    await opener.press('Enter');
    await expect(dialog).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(dialog).toHaveCount(0);
    await expect(opener).toBeFocused();

    await opener.press('Enter');
    const reason = dialog.getByRole('textbox', { name: /^연기 사유/ });
    await reason.fill('요구받은 자료를 찾는 중');
    await page.keyboard.press('Escape');
    const keep = dialog.getByRole('button', { name: '계속 입력' });
    await expect(keep).toBeFocused();
    await expect(keep).toBeInViewport();
    await expectNoViolations(page);
    await page.screenshot({ path: test.info().outputPath('defer-asks.png') });
    await page.keyboard.press('Escape');
    await expect(reason).toBeFocused();
    await expect(reason).toHaveValue('요구받은 자료를 찾는 중');

    await dialog.getByRole('button', { name: '취소' }).click();
    await dialog.getByRole('button', { name: '저장하지 않고 닫기' }).click();
    await expect(dialog).toHaveCount(0);
    await expect(opener).toBeFocused();
  });

  test('결정을 입력하다 확인되지 않아 종결로 바꾸면 묻고, 계속 입력하면 글과 초점이 남는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/privacy-requests/1');
    const identity = main(page).getByRole('textbox', { name: /본인 확인 방법/ });
    await identity.fill('회신 메일로 받은 내용 대조');
    const change = main(page).getByRole('button', { name: '확인되지 않아 종결', exact: true });
    const question = page.getByRole('alertdialog', { name: '저장하지 않은 변경이 있습니다' });
    await change.press('Enter');
    await expect(question.getByRole('button', { name: '계속 입력' })).toBeFocused();
    await expectNoViolations(page);
    await page.screenshot({ path: test.info().outputPath('form-asks.png') });
    await page.keyboard.press('Escape');
    await expect(question).toHaveCount(0);
    await expect(change).toBeFocused();
    await expect(identity).toHaveValue('회신 메일로 받은 내용 대조');

    await change.press('Enter');
    await question.getByRole('button', { name: '저장하지 않고 닫기' }).click();
    await expect(main(page).getByRole('checkbox', { name: /위 안내를 읽었습니다/ })).toBeFocused();
    // 새로 연 폼은 손대지 않았으므로 묻지 않는다
    await main(page)
      .locator('[data-kasl-unverified-form]')
      .getByRole('button', { name: '취소' })
      .click();
    await expect(question).toHaveCount(0);
    await expect(change).toBeFocused();
    await expect(identity).toHaveValue('');
  });

  test('결정을 저장하거나 수정을 취소하면 결정 수정 버튼으로 초점이 간다', async ({ page }) => {
    await openLoggedIn(page, '/privacy-requests/1');

    await main(page)
      .getByRole('textbox', { name: /본인 확인 방법/ })
      .fill('회신 메일로 받은 내용 대조');
    await main(page).getByRole('radio', { name: '요구대로 처리함' }).check();
    await checkUnlisted(page);
    await main(page).getByRole('button', { name: '결정 기록' }).click();
    const again = main(page).getByRole('button', { name: '결정 수정' });
    await expect(again).toBeFocused();

    await again.click();
    await expect(main(page).getByRole('textbox', { name: /본인 확인 방법/ })).toBeFocused();
    await main(page).getByRole('button', { name: '취소' }).click();
    await expect(again).toBeFocused();
  });

  test('저장한 결정이 화면에 늦게 반영되어도 폼이 사라진 뒤 결정 수정 버튼으로 초점이 간다', async ({
    page,
  }) => {
    // 새 데이터의 알림은 0초 타이머로 온다. 그 타이머를 늦춰, 결과를 알린 뒤에도 폼이 잠시 남는 느린 기기를 만든다
    await page.addInitScript(() => {
      const original = window.setTimeout.bind(window);
      window.setTimeout = ((handler: TimerHandler, delay?: number, ...args: unknown[]) =>
        original(handler, delay === undefined || delay <= 0 ? 200 : delay, ...args)) as never;
    });
    await openLoggedIn(page, '/privacy-requests/1');

    await main(page)
      .getByRole('textbox', { name: /본인 확인 방법/ })
      .fill('회신 메일로 받은 내용 대조');
    await main(page).getByRole('radio', { name: '요구대로 처리함' }).check();
    await checkUnlisted(page);
    await main(page).getByRole('button', { name: '결정 기록' }).click();
    await expect(main(page).getByRole('button', { name: '결정 수정' })).toBeFocused();
  });

  test('메뉴의 조회 권한만 있는 담당자는 보류에 이어진 요구에서 최고관리자의 확인이 필요하다는 것만 본다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/privacy-requests/2', {
      superAdmin: false,
      permissions: ['privacy-requests:VIEW'],
    });
    await expect(main(page).getByText('결정 전에 최고관리자의 확인이 필요합니다.')).toBeVisible();
    await expect(main(page).getByRole('button', { name: '결정 기록' })).toHaveCount(0);
    await expect(main(page).getByRole('link', { name: '접수 내용 수정' })).toHaveCount(0);
    await expect(main(page).getByText(/법적 보류/)).toHaveCount(0);
  });
});

test.describe('axe 접근성 검사 (위반 0건): 정보주체 요구', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 목록, 접수 폼의 입력 오류, 거절 결정 칸과 열람 연기 대화상자`, async ({
      page,
    }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/privacy-requests');
      await present(page, 'main table');
      await expectNoViolations(page);

      await page.goto('/privacy-requests/new');
      await present(page, 'main form');
      await main(page).getByRole('button', { name: '접수' }).click();
      await present(page, 'main [aria-invalid="true"]');
      await expectNoViolations(page);

      await page.goto('/privacy-requests/1');
      await present(page, '[data-kasl-privacy-request-deadline]');
      await main(page).getByRole('radio', { name: '거절함' }).check();
      await main(page).getByRole('button', { name: '열람 연기' }).click();
      await present(page, '[role="dialog"] textarea');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 확인되지 않아 닫기 폼과 입력 오류`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/privacy-requests/1');
      await present(page, '[data-kasl-privacy-request-deadline]');
      await main(page).getByRole('button', { name: '확인되지 않아 종결', exact: true }).click();
      await present(page, '[data-kasl-unverified-form]');
      await main(page)
        .locator('[data-kasl-unverified-form]')
        .getByRole('button', { name: '확인되지 않아 종결', exact: true })
        .click();
      await present(page, 'main [aria-invalid="true"]');
      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 접수 내용 수정의 가로 스크롤이 없고 위반이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/privacy-requests/1/edit');
    await present(page, 'main form');
    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      ),
    ).toBeLessThanOrEqual(0);
    await expectNoViolations(page);
  });

  test('좁은 화면(320px): 상세의 가로 스크롤이 없고 위반이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/privacy-requests/1');
    await present(page, '[data-kasl-privacy-request-deadline]');
    // 확인되지 않아 닫기 폼(확인 요청 기록의 칸 줄)도 펼쳐 둔다
    await main(page).getByRole('button', { name: '확인되지 않아 종결', exact: true }).click();
    await present(page, '[data-kasl-unverified-form]');
    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      ),
    ).toBeLessThanOrEqual(0);
    await expectNoViolations(page);
  });
});
