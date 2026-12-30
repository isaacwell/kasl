import type { Browser, Page } from '@playwright/test';
import {
  ADMIN,
  OUTBOX_WAIT,
  codeIn,
  expect,
  h1,
  latestMail,
  mailCount,
  loginAsAdmin,
  main,
  notices,
  pickFrom,
  reauthenticate,
  test,
} from './helpers.ts';
import {
  answerContact,
  answerQuestions,
  chooseIncidentType,
  chooseMembers,
  closeIncident,
  contactQuestion,
  expectSameMail,
  openIncidents,
  previewed,
  recordReport,
  sendNotice,
  startIncident,
  toText,
} from './incident-helpers.ts';
import { PASSWORD, memberName, result, signUp } from './member-helpers.ts';

/*
 * 유출 통지문 작성 도우미를 실제 서버로 끝까지 본다: 모르는 것을 둔 채 보내기, 다른 창의 수정,
 * 유출 대상마다 다른 통지문과 홈페이지 게시문, 가능성 통지 뒤의 확정과 유출이 아님, 두 언어.
 * 미리보기에서 본 글과 받은 메일은 글자 그대로 비교한다. 메일은 개발용 메일 수신(mailpit)에서 꺼낸다.
 * 폼 제출자에게는 보내지 않는다: 폼 경로는 폼과 기간으로만 고르므로 같은 서버의 다른 테스트가 만든 제출자에게도 메일이 간다.
 * 그 경로의 발송은 백엔드 통합 테스트가 본다. 테스트 발송은 `alt/incident-notice-test-send.spec.ts`가 본다.
 */

const stampOf = () => `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;

/** 최고관리자로 들어가 사고 기록을 시작하고 신고를 적는다. 사고 상세에서 끝난다 */
async function open(
  page: Page,
  signedIn: Set<string>,
  incident: Parameters<typeof startIncident>[1],
): Promise<void> {
  await loginAsAdmin(page, signedIn);
  await openIncidents(page);
  await reauthenticate(page);
  await startIncident(page, incident);
  await recordReport(page, `E2E 접수번호 (${incident.title})`);
}

/** 영어 화면에서 가입한다. 가입한 화면의 언어가 회원의 언어가 되어 메일이 영어로 간다 */
async function signUpInEnglish(browser: Browser, email: string, nickname: string): Promise<void> {
  const context = await browser.newContext({ locale: 'en-US' });
  const page = await context.newPage();
  await page.goto('/en/member/signup');
  await main(page).getByRole('radio', { name: 'I am 14 or older' }).check();
  await main(page).getByRole('button', { name: 'Next' }).click();
  await main(page)
    .getByLabel(/^Email/)
    .fill(email);
  await main(page).getByRole('button', { name: 'Get verification code' }).click();
  await main(page)
    .getByLabel(/^Verification code/)
    .fill(codeIn(await latestMail(email)));
  await main(page).getByRole('button', { name: 'Confirm' }).click();
  await main(page)
    .getByLabel(/^Nickname/)
    .fill(nickname);
  await main(page)
    .getByLabel(/^Password \(/)
    .fill(PASSWORD);
  await main(page)
    .getByLabel(/^Confirm password/)
    .fill(PASSWORD);
  await main(page)
    .getByRole('checkbox', { name: /^I agree to the Terms of Use/ })
    .check();
  const membership = main(page).getByRole('group', {
    name: 'Separate consent to processing sensitive information',
  });
  if ((await membership.count()) > 0) await membership.getByRole('checkbox').check();
  await main(page).getByRole('button', { name: 'Sign up' }).click();
  await expect(result(page)).toContainText('You have signed up.');
  await context.close();
}

test('모르는 것을 둔 채로도 통지문을 만들어 보낼 수 있고, 받은 이메일이 미리보기와 글자 그대로 같다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const stamp = stampOf();
  const target = memberName('unknown', stamp);
  const member = await signUp(browser, target.email, target.nickname);
  const title = `E2E 모르는 채로 알림 ${stamp}`;
  await open(page, signedIn, { title, kind: '유출' });
  await main(page).getByRole('link', { name: '통지문 작성' }).click();

  // 개인정보가 어떻게 되었는지는 꼭 답하고, 처리방침에 없는 연락처도 적는다. 그 밖에 답하지 않은 항목은 "확인하지 못했다"로 채워지고, 지어낼 수 없는 대응조치만 빠진 항목으로 남는다
  await chooseIncidentType(page);
  await answerContact(page);
  await main(page).getByRole('button', { name: '다음: 통지문 확인' }).click();
  await expect(main(page)).toContainText('유출된 개인정보의 항목은 아직 확인하지 못했습니다.');
  const missing = main(page).locator('[data-kasl-draft-missing]');
  await expect(missing.getByRole('listitem')).toHaveCount(1);
  await expect(missing).toContainText('대응조치와 피해 구제절차');

  await main(page).getByRole('button', { name: '이전: 확인과 질문' }).click();
  await answerQuestions(page, { measure: /^아직 조치를 시작하지 못했고/ });
  await toText(page);
  await expect(missing).toHaveCount(0);
  await main(page).getByRole('button', { name: '저장하고 사고로 돌아가기' }).click();

  await chooseMembers(page, [target]);
  const seen = await previewed(page);
  expect(seen.text).toContain('아직 확인하지 못했습니다.');
  await sendNotice(page, title, 1);
  await expectSameMail(target.email, seen);

  // 통지 목록에 남은 글도 보낸 글과 같다
  const row = main(page)
    .getByRole('region', { name: '통지', exact: true })
    .locator('tbody tr')
    .first();
  await row.getByText('알린 글 보기').click();
  await expect(row).toContainText(seen.subject);
  await expect(row).toContainText('유출된 개인정보의 항목은 아직 확인하지 못했습니다.');
  await closeIncident(page, '원인을 확인하고 경로를 차단함');
  await member.context().close();
});

test('키보드만으로 통지문을 만들고 보낸다', async ({ page, browser, signedIn }) => {
  test.setTimeout(180_000);
  const stamp = stampOf();
  const target = memberName('keyboard', stamp);
  const member = await signUp(browser, target.email, target.nickname);
  const title = `E2E 키보드로 알림 ${stamp}`;
  await open(page, signedIn, { title, kind: '유출' });

  /** Tab으로 그 요소까지 간다. 상한을 넘기면 실패한다 */
  const tabTo = async (target: ReturnType<Page['locator']>) => {
    await expect(target).toHaveCount(1);
    for (let presses = 0; presses < 150; presses += 1) {
      if (await target.evaluate((element) => element === document.activeElement)) return;
      await page.keyboard.press('Tab');
    }
    await expect(target).toBeFocused();
  };
  const press = async (target: ReturnType<Page['locator']>, key: 'Enter' | 'Space') => {
    await tabTo(target);
    await page.keyboard.press(key);
  };

  await press(main(page).getByRole('link', { name: '통지문 작성' }), 'Enter');
  await expect(h1(page, '통지문 작성')).toBeVisible();
  const type = main(page).getByRole('radiogroup', { name: /^개인정보가 어떻게 되었나요/ });
  await press(type.getByRole('radio').first(), 'Space');
  await expect(type.getByRole('radio', { name: '유출', exact: true })).toBeChecked();
  await press(main(page).getByRole('checkbox', { name: '이메일 주소', exact: true }), 'Space');
  await press(main(page).getByRole('checkbox', { name: /^수사기관에 신고함/ }), 'Space');
  const contact = contactQuestion(page);
  if ((await contact.count()) > 0) {
    const department = contact.getByRole('textbox', { name: /^담당부서/ });
    if ((await department.count()) > 0) {
      await tabTo(department);
      await page.keyboard.type('개인정보 보호 담당');
    }
    const phone = contact.getByRole('textbox', { name: /^전화번호/ });
    if ((await phone.count()) > 0) {
      await tabTo(phone);
      await page.keyboard.type('02-0000-0000');
    }
  }
  // 라디오는 첫 항목에 초점이 가고 화살표로 고른다
  const english = main(page).getByRole('radiogroup', { name: /사용하는 사람에게 보낼 통지문/ });
  await tabTo(english.getByRole('radio').first());
  await page.keyboard.press('ArrowDown');
  await expect(english.getByRole('radio', { name: /^작성하지 않음/ })).toBeChecked();
  await press(main(page).getByRole('button', { name: '다음: 통지문 확인' }), 'Enter');
  await expect(main(page).getByRole('heading', { name: '2단계: 통지문 확인·수정' })).toBeFocused();
  await press(main(page).getByRole('button', { name: '저장하고 사고로 돌아가기' }), 'Enter');
  await expect(h1(page, title)).toBeVisible();

  await press(main(page).getByRole('link', { name: '회원에게 이메일' }), 'Enter');
  await expect(h1(page, '회원에게 이메일 통지')).toBeVisible();
  const way = main(page).getByRole('radio', { name: /^회원을 찾아 선택/ });
  await tabTo(main(page).getByRole('radio', { name: /^모든 회원/ }));
  for (let moves = 0; moves < 5 && !(await way.isChecked()); moves += 1) {
    await page.keyboard.press('ArrowDown');
  }
  await expect(way).toBeChecked();
  const recipients = main(page).getByRole('group', { name: /^보낼 회원/ });
  await press(recipients.getByRole('button', { name: '회원 찾기', exact: true }), 'Enter');
  const picker = page.getByRole('dialog', { name: '회원 찾기', exact: true });
  await expect(picker.getByRole('searchbox', { name: '검색어 (필수)' })).toBeFocused();
  await page.keyboard.type(target.email);
  await page.keyboard.press('Enter');
  const found = picker
    .getByRole('table', { name: /검색 결과/ })
    .getByLabel(`${target.nickname} 선택`);
  await expect(found).toBeVisible();
  await press(found, 'Space');
  await press(picker.getByRole('button', { name: '선택', exact: true }), 'Enter');
  await expect(picker).toHaveCount(0);
  await press(main(page).getByRole('button', { name: '통지 보내기' }), 'Enter');

  const confirm = page.getByRole('alertdialog', { name: '유출 통지 보내기' });
  await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
  await press(confirm.getByRole('checkbox'), 'Space');
  await press(confirm.getByRole('button', { name: '1명에게 전송' }), 'Enter');
  await expect(notices(page)).toContainText('1명에게 보낼 이메일의 전송을 시작했습니다.');
  await latestMail(target.email, /유출 사실/, OUTBOX_WAIT);
  await closeIncident(page, '수사기관에 신고하고 경로를 차단함');
  await member.context().close();
});

test('보내기 전에 다른 창에서 통지문을 고치면 이메일이 나가지 않고, 새 미리보기를 확인한 뒤에 나간다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(150_000);
  const stamp = stampOf();
  const target = memberName('stale', stamp);
  const member = await signUp(browser, target.email, target.nickname);
  const title = `E2E 다른 창의 수정 ${stamp}`;
  await open(page, signedIn, { title, kind: '유출' });
  const incident = page.url();
  await main(page).getByRole('link', { name: '통지문 작성' }).click();
  await answerQuestions(page, { items: ['이름'] });
  await toText(page);
  await main(page).getByRole('button', { name: '저장하고 사고로 돌아가기' }).click();
  await chooseMembers(page, [target]);
  await main(page).getByRole('button', { name: '통지 보내기' }).click();
  const confirm = page.getByRole('alertdialog', { name: '유출 통지 보내기' });
  await confirm.getByRole('checkbox').check();

  // 확인 창을 연 사이에 같은 관리자가 다른 탭에서 맺음말을 고친다
  const closing = `다른 탭에서 고친 맺음말입니다. ${stamp}`;
  const other = await page.context().newPage();
  await other.goto(`${incident}/notice-draft?step=text`);
  await main(other)
    .getByRole('textbox', { name: /^맺음말/ })
    .fill(closing);
  await main(other).getByRole('button', { name: '저장', exact: true }).click();
  await expect(notices(other)).toContainText('통지문을 저장했습니다.');
  await other.close();

  await confirm.getByRole('button', { name: '1명에게 전송' }).click();
  await expect(confirm).toBeHidden();
  await expect(
    main(page).getByRole('alert').filter({ hasText: '이메일이 전송되지 않았습니다' }),
  ).toBeVisible();
  expect(await mailCount(target.email, /유출/)).toBe(0);
  await expect(main(page).locator('[data-kasl-mail-body]')).toContainText(closing);

  const seen = await previewed(page);
  await sendNotice(page, title, 1);
  await expectSameMail(target.email, seen);
  expect(seen.text).toContain(closing);
  expect(await mailCount(target.email, /유출/)).toBe(1);
  await closeIncident(page, '경로를 차단함');
  await member.context().close();
});

test('유출 대상마다 항목이 다르면 통지문이 나뉘고, 게시문을 팝업존에 올려 기록하면 종결할 수 있다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(180_000);
  const stamp = stampOf();
  const target = memberName('groups', stamp);
  const member = await signUp(browser, target.email, target.nickname);
  const title = `E2E 대상별 통지문 ${stamp}`;
  await open(page, signedIn, {
    title,
    kind: '유출',
    groups: ['회원', '폼 제출자(문의·신청)'],
  });
  await main(page).getByRole('link', { name: '통지문 작성' }).click();
  const group = (name: string) => main(page).locator(`[data-kasl-draft-group="${name}"]`);
  await main(page).getByRole('checkbox', { name: '첫 번째 유출 대상과 같음' }).uncheck();
  await group('MEMBERS').getByRole('checkbox', { name: '닉네임', exact: true }).check();
  await group('FORM_SUBMITTERS')
    .getByRole('checkbox', { name: '문의·신청에 적은 내용', exact: true })
    .check();
  await answerQuestions(page, {});
  await toText(page);

  // 이메일 통지문 둘과 홈페이지 게시문. 서로의 항목이 섞이지 않는다
  await expect(main(page).getByRole('tab')).toHaveCount(3);
  await main(page)
    .getByRole('tab', { name: /^회원에게/ })
    .click();
  const forMembers = await previewed(page);
  expect(forMembers.text).toContain('닉네임');
  expect(forMembers.text).not.toContain('문의·신청에 적은 내용');
  await main(page)
    .getByRole('tab', { name: /^폼 제출자/ })
    .click();
  await expect(main(page).locator('[data-kasl-mail-body]')).toContainText('문의·신청에 적은 내용');
  await main(page).getByRole('tab', { name: '홈페이지 게시문' }).click();
  await main(page).getByRole('button', { name: '홈페이지 게시문 만들기' }).click();
  await expect(main(page).getByRole('button', { name: '게시문 복사' })).toBeVisible();
  const posting = await previewed(page);
  expect(posting.text).toContain('닉네임');
  expect(posting.text).toContain('문의·신청에 적은 내용');
  expect(posting.text).not.toContain('귀하');
  await main(page).getByRole('button', { name: '저장하고 사고로 돌아가기' }).click();
  const incident = page.url();

  await chooseMembers(page, [target]);
  const seen = await previewed(page);
  expect(seen.text).toBe(forMembers.text);
  await sendNotice(page, title, 1);
  await expectSameMail(target.email, seen);
  await expect(main(page).getByRole('region', { name: '종결', exact: true })).toContainText(
    '폼 제출자',
  );

  // 게시문을 팝업존에 올린다. 방문자가 첫 화면에서 본다
  const popup = `${posting.subject} ${stamp}`;
  await page.goto(`${ADMIN}/popup-zone`);
  await main(page).getByRole('link', { name: '새 공지' }).first().click();
  await page.getByRole('textbox', { name: /^제목/ }).fill(popup);
  await page
    .getByRole('textbox', { name: '내용', exact: true })
    .fill('문의하기를 이용하신 분의 개인정보가 유출되어 알려 드립니다.');
  await page.getByRole('textbox', { name: /^시작 날짜/ }).fill('2026-01-05');
  await page.getByRole('textbox', { name: /^시작 시각/ }).fill('09:00');
  await page.getByRole('button', { name: '저장', exact: true }).click();
  await expect(h1(page, '팝업존')).toBeVisible();
  const visitorContext = await browser.newContext({ locale: 'ko-KR' });
  const visitor = await visitorContext.newPage();
  await visitor.goto('/');
  await expect(main(visitor).getByText(popup).first()).toBeVisible();
  await visitorContext.close();

  await page.goto(incident);
  await main(page).getByRole('button', { name: '홈페이지 게시 기록' }).click();
  const record = page.getByRole('dialog', { name: '홈페이지 게시 기록' });
  await record.getByRole('radio', { name: /^이 화면의 홈페이지 게시문을 게시함/ }).check();
  await record.getByRole('textbox', { name: /^게시한 곳/ }).fill('첫 화면의 팝업존');
  await record.getByRole('button', { name: /에 지금 일시 입력$/ }).click();
  const until = new Date(Date.now() + (9 + 24 * 31) * 60 * 60 * 1000).toISOString().slice(0, 10);
  await record
    .getByLabel(/^게시 끝 날짜/)
    .and(page.locator('input'))
    .fill(until);
  await record.getByRole('button', { name: '홈페이지 게시 기록' }).click();
  await expect(notices(page)).toContainText('홈페이지 게시를 기록했습니다.');
  await closeIncident(page, '공개된 첨부 파일을 지움');

  // 만든 공지를 치운다(첫 화면은 다른 테스트도 본다)
  await page.goto(`${ADMIN}/popup-zone`);
  await page.getByRole('button', { name: `${popup} 휴지통으로` }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: '휴지통으로 이동' }).click();
  await expect(main(page).getByRole('listitem').filter({ hasText: popup })).toHaveCount(0);
  await member.context().close();
});

test('유출 가능성으로 작성한 통지문은 사고를 유출로 바꾸면 보낼 수 없고, 새로 작성한 유출 통지문이 나간다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(150_000);
  const stamp = stampOf();
  const target = memberName('kind', stamp);
  const member = await signUp(browser, target.email, target.nickname);
  const title = `E2E 종류가 바뀐 통지문 ${stamp}`;
  await open(page, signedIn, { title, kind: '유출 가능성' });
  await main(page).getByRole('link', { name: '통지문 작성' }).click();
  await answerQuestions(page, { items: ['이름'] });
  await toText(page);
  await main(page).getByRole('button', { name: '저장하고 사고로 돌아가기' }).click();
  await expect(h1(page, title)).toBeVisible();
  await expect(main(page).getByRole('link', { name: '회원에게 이메일' })).toBeVisible();

  await main(page).getByRole('button', { name: '사고 정보 수정' }).click();
  await main(page).getByRole('radio', { name: '유출', exact: true }).check();
  await main(page).getByRole('button', { name: '유출을 확인한 일시에 지금 일시 입력' }).click();
  await main(page).getByRole('button', { name: '사고 정보 저장' }).click();
  await expect(notices(page)).toContainText('사고 정보를 수정했습니다.');
  await expect(main(page).getByRole('link', { name: '회원에게 이메일' })).toHaveCount(0);
  const incident = page.url();
  await page.goto(`${incident}/member-notices`);
  await expect(h1(page, '회원에게 이메일 통지')).toBeVisible();
  await expect(main(page)).toContainText('사고의 종류가 통지문을 작성한 뒤에 변경되었습니다.');
  await expect(main(page).getByRole('button', { name: '통지 보내기' })).toHaveAttribute(
    'aria-disabled',
    'true',
  );
  expect(await mailCount(target.email, /유출/)).toBe(0);

  // 새 통지문은 앞의 답을 가져오고 확정된 유출로 적는다. "가능성"은 언제 무엇을 알았는지의 사실에만 나온다
  await page.goto(incident);
  await main(page).getByRole('link', { name: '지금 사고에 맞는 통지문 작성' }).click();
  await expect(main(page).getByRole('checkbox', { name: '이름', exact: true })).toBeChecked();
  await toText(page);
  await main(page).getByRole('button', { name: '저장하고 사고로 돌아가기' }).click();
  await chooseMembers(page, [target]);
  const seen = await previewed(page);
  expect(seen.subject).not.toContain('가능성');
  expect(seen.text).toContain('유출을 확인한 날은');
  expect(seen.text.replace(/저희가 유출 가능성을 알게 된 날은/, '')).not.toContain('가능성');
  await sendNotice(page, title, 1);
  await expectSameMail(target.email, seen);
  expect(await mailCount(target.email, /유출/)).toBe(1);
  // 통지 목록은 실제로 전송된 수를 보인다
  const rows = main(page).getByRole('region', { name: '통지', exact: true }).locator('tbody tr');
  await expect(async () => {
    await page.reload();
    await expect(rows.first()).toContainText('전송됨 1통', { timeout: 2_000 });
  }).toPass({ timeout: 20_000 });
  await closeIncident(page, '원인을 확인하고 경로를 차단함');
  await member.context().close();
});

for (const { name, change, choice, subject } of [
  {
    name: '유출이 아니면 확인 결과를',
    change: false,
    choice: /^유출되지 않음 통지/,
    subject: /유출 가능성 확인 결과 안내/,
  },
  {
    name: '유출이 확인되면 확정된 유출 통지를',
    change: true,
    choice: /^유출 통지/,
    subject: /개인정보 유출이 확인되어/,
  },
]) {
  test(`유출 가능성을 알린 뒤, ${name} 다음 통지문으로 다시 알린다`, async ({
    page,
    browser,
    signedIn,
  }) => {
    test.setTimeout(180_000);
    const stamp = stampOf();
    const target = memberName('next', stamp);
    const member = await signUp(browser, target.email, target.nickname);
    const title = `E2E 가능성 뒤의 통지 ${stamp}`;
    await open(page, signedIn, { title, kind: '유출 가능성' });
    await main(page).getByRole('link', { name: '통지문 작성' }).click();
    await answerQuestions(page, { items: ['이름'] });
    await toText(page);
    await main(page).getByRole('button', { name: '저장하고 사고로 돌아가기' }).click();
    await chooseMembers(page, [target]);
    const first = await previewed(page);
    await sendNotice(page, title, 1);
    await expectSameMail(target.email, first);

    if (change) {
      await main(page).getByRole('button', { name: '사고 정보 수정' }).click();
      await main(page).getByRole('radio', { name: '유출', exact: true }).check();
      await main(page).getByRole('button', { name: '유출을 확인한 일시에 지금 일시 입력' }).click();
      await main(page).getByRole('button', { name: '사고 정보 저장' }).click();
      await expect(main(page).getByRole('button', { name: '사고 정보 수정' })).toBeFocused();
      // 유출 가능성만 알린 채로는 유출을 확인한 때부터의 72시간이 남고, 유출 통지 전에는 종결할 수 없다
      const clock = main(page).locator('[data-kasl-incident-clock="breach"]');
      await expect(clock).toHaveAttribute('data-state', 'pending');
      const close = main(page).getByRole('region', { name: '종결', exact: true });
      await expect(close.getByRole('button', { name: '사고 종결' })).toHaveCount(0);
    }
    // 종류가 바뀐 사고에서는 지금 통지문으로 보낼 수 없어, 새로 작성하는 버튼 하나만 보인다
    const next = change ? '지금 사고에 맞는 통지문 작성' : '다음 통지문 작성';
    await main(page).getByRole('link', { name: next }).click();
    await expect(h1(page, '통지문 작성')).toBeVisible();
    const kind = main(page).getByRole('radio', { name: choice });
    if ((await kind.count()) > 0) await kind.check();
    await main(page).getByRole('button', { name: '다음: 통지문 확인' }).click();
    await main(page).getByRole('button', { name: '저장하고 사고로 돌아가기' }).click();
    await chooseMembers(page, [target]);
    const second = await previewed(page);
    expect(second.subject).toMatch(subject);
    await sendNotice(page, title, 1);
    await expectSameMail(target.email, second);

    // 앞에 보낸 통지의 기록은 바뀌지 않는다
    const rows = main(page).getByRole('region', { name: '통지', exact: true }).locator('tbody tr');
    await expect(rows).toHaveCount(2);
    for (const row of await rows.all()) await row.getByText('알린 글 보기').click();
    await expect(rows.filter({ hasText: first.subject })).toHaveCount(1);
    await expect(rows.filter({ hasText: second.subject })).toHaveCount(1);
    await closeIncident(page, '확인을 마침');
    await member.context().close();
  });
}

test('유출 가능성 통지를 받지 않은 회원이 빠지면 몇 명인지 알리고, 선택을 해제하면 그 회원에게도 사실에 맞는 유출 통지가 간다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(180_000);
  const stamp = stampOf();
  const told = memberName('told', stamp);
  const added = memberName('added', stamp);
  const members = [
    await signUp(browser, told.email, told.nickname),
    await signUp(browser, added.email, added.nickname),
  ];
  const title = `E2E 나중에 확인한 회원 ${stamp}`;
  await open(page, signedIn, { title, kind: '유출 가능성' });
  await main(page).getByRole('link', { name: '통지문 작성' }).click();
  await answerQuestions(page, { items: ['이름'] });
  await toText(page);
  await main(page).getByRole('button', { name: '저장하고 사고로 돌아가기' }).click();
  await chooseMembers(page, [told]);
  await sendNotice(page, title, 1);
  await main(page).getByRole('button', { name: '사고 정보 수정' }).click();
  await main(page).getByRole('radio', { name: '유출', exact: true }).check();
  await main(page).getByRole('button', { name: '유출을 확인한 일시에 지금 일시 입력' }).click();
  await main(page).getByRole('button', { name: '사고 정보 저장' }).click();
  await main(page).getByRole('link', { name: '지금 사고에 맞는 통지문 작성' }).click();
  // 가능성을 이미 알린 사고라 이번에 보낼 통지의 종류를 묻는다
  await main(page)
    .getByRole('radio', { name: /^유출 통지/ })
    .check();
  await toText(page);
  await main(page).getByRole('button', { name: '저장하고 사고로 돌아가기' }).click();

  await chooseMembers(page, [told]);
  const skipped = main(page).locator('[data-kasl-channel-without-previous]');
  await expect(skipped).toHaveCount(0);
  const recipients = main(page).getByRole('group', { name: /^보낼 회원/ });
  await pickFrom(page, recipients, '회원 찾기', added.email, `${added.nickname} 선택`);
  const check = main(page).getByRole('button', { name: '받는 사람 수와 이메일 확인' });
  await check.click();
  await expect(skipped).toContainText('유출 가능성 통지의 이메일이 전송되지 않은 1명은');
  await main(page).getByRole('button', { name: '통지 보내기' }).click();
  const confirm = page.getByRole('alertdialog', { name: '유출 통지 보내기' });
  await expect(confirm.locator('[data-kasl-channel-without-previous="1"]')).toBeVisible();
  await confirm.getByRole('button', { name: '취소' }).click();

  await main(page)
    .getByRole('checkbox', { name: /^앞선 이메일 통지의 대상이었던 사람에게만 보내기/ })
    .uncheck();
  await check.click();
  await expect(main(page).getByRole('group', { name: '받는 사람 수' })).toContainText(
    '받는 사람은 2명입니다.',
  );
  await expect(skipped).toHaveCount(0);
  const seen = await previewed(page);
  expect(seen.text).toMatch(/유출 가능성 안내를 받으셨다면, 이 통지는 그 건을 확인한 결과입니다\./);
  expect(seen.text).not.toContain('알려 드린 건');
  await sendNotice(page, title, 2);
  await expectSameMail(added.email, seen);
  await closeIncident(page, '경로를 차단함');
  for (const member of members) await member.context().close();
});

test('두 언어: 언어를 정하지 않으면 보낼 수 없고, 영어 통지문을 쓰면 회원마다 자기 언어의 이메일만 받는다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(180_000);
  const stamp = stampOf();
  const korean = memberName('ko', stamp);
  const english = memberName('en', stamp);
  const member = await signUp(browser, korean.email, korean.nickname);
  await signUpInEnglish(browser, english.email, english.nickname);
  const title = `E2E 두 언어 통지 ${stamp}`;
  await open(page, signedIn, { title, kind: '유출' });
  await main(page).getByRole('link', { name: '통지문 작성' }).click();
  await chooseIncidentType(page);
  await main(page).getByRole('checkbox', { name: '이름', exact: true }).check();
  await main(page)
    .getByRole('textbox', { name: /^유출된 시점과 경위/ })
    .fill('12월 1일에 첨부 파일의 공개 설정이 잘못되었습니다.');
  await main(page)
    .getByRole('checkbox', { name: /^원인이 된 취약점이나/ })
    .check();
  await main(page).getByRole('button', { name: '다음: 통지문 확인' }).click();
  await expect(main(page)).toContainText('어떤 통지문을 보낼지 선택하고 저장해야');

  // 직접 쓴 글은 번역되지 않는다: 영어로 다시 적기 전에는 빠진 채로 남는다
  await main(page).getByRole('button', { name: '이전: 확인과 질문' }).click();
  await answerQuestions(page, { measure: /^원인이 된 취약점이나/, english: 'write' });
  await toText(page);
  await main(page)
    .getByRole('radiogroup', { name: /^통지문의 언어/ })
    .getByRole('radio', { name: '영어' })
    .check();
  await expect(main(page)).toContainText(
    '한국어로 작성한 글이 그대로 있습니다. 영어로 다시 입력해 주세요.',
  );
  const when = main(page).locator('[data-kasl-draft-variant] textarea').filter({
    hasText: '첨부 파일의 공개 설정이',
  });
  await when.fill('On December 1, an attachment was made public by mistake.');
  await main(page).getByRole('button', { name: '저장하고 사고로 돌아가기' }).click();
  await expect(h1(page, title)).toBeVisible();

  await chooseMembers(page, [korean, english]);
  const languages = main(page).locator('[data-kasl-channel-languages]');
  await expect(languages).toContainText('한국어 통지문: 1명');
  await expect(languages).toContainText('영어 통지문: 1명');
  await sendNotice(page, title, 2);
  const inKorean = await latestMail(korean.email, /유출/, OUTBOX_WAIT);
  expect(inKorean.text).toContain('첨부 파일의 공개 설정이 잘못되었습니다.');
  expect(inKorean.text).not.toContain('made public by mistake');
  const inEnglish = await latestMail(english.email, /personal (information|data)/i, OUTBOX_WAIT);
  expect(inEnglish.text).toContain('an attachment was made public by mistake.');
  expect(inEnglish.text).not.toMatch(/공개 설정이|유출된/);
  await closeIncident(page, '공개 설정을 고침');
  await member.context().close();
});
