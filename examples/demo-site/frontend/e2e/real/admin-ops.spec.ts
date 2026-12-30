import { fillEvent } from './admin-helpers.ts';
import type { Page } from '@playwright/test';
import {
  ADMIN,
  actionStatus,
  editorArea,
  expect,
  h1,
  latestMail,
  linkIn,
  loginAsAdmin,
  main,
  nav,
  OUTBOX_WAIT,
  reauthenticate,
  SAVED_AT,
  test,
  toolbar,
  unique,
  menuLink,
  pickFrom,
} from './helpers.ts';
import { confirmPolicy, koreanDate, openEnforce } from './policy-enforce.ts';
import { expectNoViolations } from '../helpers.ts';
import { chooseOption } from '../select-helpers.ts';

/*
 * 운영 기능을 실제 서버로 본다: 공개 폼 제출과 접수 관리, 감사 로그와 개인정보 열람 기록, 점검 알림,
 * IP 접근 제어(자기 잠김 거부), 사이트 설정, 처리방침의 시행과 /privacy, AI가 꺼진 화면.
 */

const auditTable = (page: Page) => page.getByRole('table', { name: /감사 로그 기록/ });

test('공개 폼: 방문자가 문의를 내면 접수 관리에 보이고, 열람이 감사 로그에 남는다', async ({
  page,
  browser,
  signedIn,
}) => {
  const email = `visitor-${test.info().project.name}-${Date.now().toString(36)}@example.org`;
  const message = unique('강의실을 빌릴 수 있는지 궁금합니다');
  const title = unique('강의실 대여 문의');

  // 방문자(로그인 없음)
  const visitorContext = await browser.newContext({ locale: 'ko-KR' });
  const visitor = await visitorContext.newPage();
  await visitor.goto('/contact');
  const form = visitor.getByRole('main');
  await form.getByLabel(/^이름/).fill('김민지');
  await form.getByLabel(/^이메일/).fill(email);
  await chooseOption(form.getByRole('combobox', { name: /^문의 종류/ }), 'partnership');
  // 제목 칸의 도움말은 실제 서버의 문구 사전에서 온다(withHelp)
  await expect(form.getByLabel(/^제목( \(필수\))?$/)).toHaveAccessibleDescription(
    /개인정보는 적지 마세요/,
  );
  await form.getByLabel(/^제목( \(필수\))?$/).fill(title);
  await form.getByLabel(/^문의 내용/).fill(message);
  // 동의 없이는 서버에 보내지 않는다
  await form.getByRole('button', { name: '보내기' }).click();
  await expect(form.getByRole('heading', { name: '접수했습니다' })).toHaveCount(0);
  await form.getByLabel(/^만 14세 이상입니다/).check();
  await form.getByLabel(/개인정보 수집·이용에 동의합니다/).check();
  // 첫 처리방침은 해외로 보내는 개인정보가 없다는 답으로 시행했다: 국외 이전 안내와 동의가 없다
  await expect(form.locator('[data-kasl-form-transfer]')).toHaveCount(0);
  await expect(form.getByLabel(/개인정보의 국외 이전에 동의합니다/)).toHaveCount(0);
  // 첫 제출은 서버에 닿지만 응답이 끊긴다. 다시 보내도 한 번만 접수된다
  let attempts = 0;
  await visitor.route('**/api/public/forms/contact/submissions', async (route) => {
    attempts += 1;
    if (attempts === 1) {
      await route.fetch();
      await route.abort('failed');
      return;
    }
    await route.continue();
  });
  await form.getByRole('button', { name: '보내기' }).click();
  await expect(form.getByRole('alert')).toContainText('접수됐는지 확인하지 못했습니다');
  await form.getByRole('button', { name: '보내기' }).click();
  await expect(form.getByRole('heading', { name: '접수했습니다' })).toBeVisible();
  expect(attempts).toBe(2);
  await visitorContext.close();

  // 관리자: 접수 목록 → 상세
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '폼 접수')).click();
  await page
    .getByRole('table', { name: /공개 폼/ })
    .getByRole('link', { name: '문의하기' })
    .click();
  await expect(h1(page, '문의하기 접수')).toBeVisible();
  const submissions = page.getByRole('table', { name: /접수 목록/ });
  // 목록에는 문의 종류와 제목만 있고 이름·연락처·본문은 없다
  const row = submissions.getByRole('row').filter({ hasText: title });
  await expect(row).toHaveCount(1);
  await expect(row).toContainText('제휴·협력');
  await expect(submissions).not.toContainText(email);
  await expect(submissions).not.toContainText(message);
  await row.getByRole('link', { name: /^접수 \d+번$/ }).click();
  await expect(h1(page, /문의하기 접수 \d+번/)).toBeVisible();
  const values = page.getByRole('region', { name: '제출 내용' });
  await expect(values).toContainText(email);
  await expect(values).toContainText(message);
  // 선택 항목은 목록과 같게 선택지의 글로 보인다(저장값 partnership가 아니다)
  await expect(values).toContainText('제휴·협력');
  await expect(values).not.toContainText('partnership');
  await expect(page.getByRole('region', { name: '접수 기록' })).toContainText('수집·이용 동의');
  const submissionHeading = (await h1(page, /문의하기 접수 \d+번/).textContent()) ?? '';
  const submissionName = /접수 \d+번/.exec(submissionHeading)?.[0] ?? '';

  // 목록에서 제목을 가린다: 목록에서만 가리고 원문은 상세에 남는다
  await page.getByRole('button', { name: '목록에서 제목 가리기' }).click();
  await expect(actionStatus(page, '목록에서 가렸습니다')).toBeInViewport();
  await expect(values).toContainText(title);
  await page.getByRole('link', { name: '문의하기 접수로 돌아가기' }).click();
  const hiddenRow = submissions
    .getByRole('row')
    .filter({ has: page.getByRole('rowheader', { name: submissionName, exact: true }) });
  await expect(hiddenRow).toContainText('가린 제목 (관리자가 가림)');
  await expect(submissions).not.toContainText(title);
  await hiddenRow.getByRole('link', { name: submissionName, exact: true }).click();
  await expect(h1(page, /문의하기 접수 \d+번/)).toBeVisible();

  // 답변을 등록하면 상태가 "답변 완료"가 되고 문의자에게 링크 메일이 간다. 답변 칸의 (?) 도움말
  // 단추가 아니라 [답변 등록]을 누른다
  const reply = page.getByRole('region', { name: '답변' });
  await reply.getByRole('textbox', { name: /^답변 내용/ }).fill('평일 오후에 빌릴 수 있습니다.');
  await reply.getByRole('button', { name: '답변 등록', exact: true }).click();
  await expect(actionStatus(page, '답변을 등록하고 문의자에게 알렸습니다')).toBeInViewport();
  await expect(page.getByRole('region', { name: '접수 기록' })).toContainText('답변 완료');
  const replyMail = await latestMail(email, undefined, OUTBOX_WAIT);
  const replyLink = linkIn(replyMail);
  const readerContext = await browser.newContext({ locale: 'ko-KR' });
  const reader = await readerContext.newPage();
  await reader.goto(replyLink);
  await expect(reader.getByRole('main')).toContainText('평일 오후에 빌릴 수 있습니다.');
  // 답변 화면에서 문의 화면으로 돌아갈 수 있다(데모가 폼을 등록할 때 알려 준 경로)
  await expect(
    reader.getByRole('main').getByRole('link', { name: '다시 문의하기' }),
  ).toHaveAttribute('href', '/contact');
  await readerContext.close();

  // 처리 상태를 바꾼다
  await chooseOption(page.getByRole('combobox', { name: '처리 상태' }), { label: '종료' });
  await page.getByRole('button', { name: '상태 변경' }).click();
  await expect(actionStatus(page, /상태/)).toBeInViewport();

  // 감사 로그: 개인정보 열람(목록·상세)이 자동으로 남았다
  await (await menuLink(page, '감사 로그')).click();
  await expect(h1(page, '감사 로그')).toBeVisible();
  await expect(auditTable(page)).toContainText('개인정보 상세 열람');
  await expect(auditTable(page)).toContainText('개인정보 목록 조회');
  await expect(auditTable(page)).toContainText('폼 접수 목록에서 제목 가리기');
  await expect(auditTable(page)).not.toContainText(title);
});

test('감사 로그: 로그인과 글 작업이 남아 있고, 조건으로 걸러 본다. 봉인 화면이 열린다', async ({
  page,
  signedIn,
}) => {
  const title = unique('감사 기록용 글');
  await loginAsAdmin(page, signedIn);
  await page.goto(`${ADMIN}/example-posts/new`);
  await expect(editorArea(page)).toBeVisible();
  await page.getByRole('textbox', { name: /^제목/ }).fill(title);
  await fillEvent(page);
  await editorArea(page).click();
  await page.keyboard.type('감사 로그에 남을 글입니다.');
  await page.getByRole('button', { name: '저장', exact: true }).click();
  await expect(h1(page, '행사 안내 편집')).toBeVisible();

  await (await menuLink(page, '감사 로그')).click();
  await expect(h1(page, '감사 로그')).toBeVisible();
  // 가장 최근 기록에 방금 만든 글이 대상 이름으로 보인다
  await expect(auditTable(page)).toContainText(title);
  await expect(auditTable(page)).toContainText('로그인');
  // 코드 대신 이름: 행위자는 "이름 · 관리자", 일시 칸에는 KST를 붙이지 않는다
  await expect(auditTable(page)).toContainText(' · 관리자');
  await expect(auditTable(page)).not.toContainText('KST');
  await expect(auditTable(page)).not.toContainText('auth.login');

  // 서버의 이름 찾기: 자세한 조건에서 대상 이름·제목으로 거른다
  const filters = page.getByRole('search', { name: '조회 조건' });
  await filters.getByText('자세한 조건', { exact: true }).click();
  await filters.getByRole('textbox', { name: '대상 이름·제목' }).fill(title);
  await filters.getByRole('button', { name: '적용' }).click();
  await expect(page).toHaveURL(/target=/);
  await expect(auditTable(page)).toContainText(title);
  await expect(auditTable(page)).not.toContainText('로그인');
  await page.getByRole('link', { name: '조건 초기화' }).click();
  await expect(page).not.toHaveURL(/target=/);

  // 서버의 조회 조건: 작업 종류로 거른다. 지운 화면이 다 그려지기 전에 골라도 고른 것이 남고, 지운 조건은 돌아오지 않는다
  await chooseOption(filters.getByRole('combobox', { name: '작업 종류' }), 'auth.login');
  await filters.getByRole('button', { name: '적용' }).click();
  await expect(page).toHaveURL(/action=auth\.login/);
  await expect(page).not.toHaveURL(/target=/);
  await filters.getByText('자세한 조건', { exact: true }).click();
  await expect(filters.getByRole('textbox', { name: '대상 이름·제목' })).toHaveValue('');
  await expect(auditTable(page)).not.toContainText(title);
  await expect(auditTable(page).getByRole('row').nth(1)).toContainText('로그인');
  await page.getByRole('link', { name: '조건 초기화' }).click();
  await expect(page).not.toHaveURL(/action=/);

  // 대상은 번호 대신 찾아 고른다: 글의 종류를 고르면 제목으로 찾고 결과에서 그 글을 고른다.
  // 손으로 펼친 자세한 조건은 조건 초기화 뒤에도 펼친 채 남으므로, 접혀 있을 때만 펼친다
  const more = filters.locator('details');
  if ((await more.getAttribute('open')) === null)
    await filters.getByText('자세한 조건', { exact: true }).click();
  await expect(more).toHaveAttribute('open', '');
  await chooseOption(filters.getByRole('combobox', { name: '대상 종류' }), 'example-post');
  const target = filters.getByRole('group', { name: /^대상\(/ });
  await expect(filters.getByRole('textbox', { name: '대상 이름·제목' })).toHaveCount(0);
  await pickFrom(page, target, / 찾기$/, title, new RegExp(`^${title} \\(\\d+번\\) 선택$`));
  await filters.getByRole('button', { name: '적용' }).click();
  await expect(page).toHaveURL(/targetType=example-post&targetId=\d+/);
  await expect(auditTable(page)).toContainText(title);
  await expect(auditTable(page)).not.toContainText('로그인');
  // 주소로 다시 열어도 고른 글의 이름이 보인다
  await page.reload();
  await expect(target.getByText(new RegExp(`^${title} \\(\\d+번\\)$`))).toBeVisible();

  await page.getByRole('link', { name: '위·변조 검증 결과 보기' }).click();
  await expect(h1(page, /위·변조 검증/)).toBeVisible();
});

test('대시보드의 할 일과 정기 점검 화면이 실제 서버의 값으로 열린다', async ({
  page,
  signedIn,
}) => {
  await loginAsAdmin(page, signedIn);
  // 새 사이트: 시행 중인 내부 관리계획이 없다는 것 등 챙길 일이 알림으로 뜬다
  await expect(page.getByRole('region', { name: '할 일', exact: true })).toBeVisible();

  await (await menuLink(page, '정기 점검')).click();
  await expect(h1(page, '정기 점검')).toBeVisible();
  await expect(main(page).getByRole('alert')).toHaveCount(0);
});

test('IP 접근 제어: 규칙을 넣고 지운다. 지금 접속한 IP를 막는 규칙은 저장하지 않는다', async ({
  page,
  signedIn,
}) => {
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, 'IP 접근 제어')).click();
  await reauthenticate(page);
  await expect(h1(page, 'IP 접근 제어')).toBeVisible();
  const opener = main(page).getByRole('button', { name: '규칙 추가' });
  const add = page.getByRole('dialog', { name: '규칙 추가' });
  const rules = page.getByRole('table', { name: /IP 규칙/ });
  const range = add.getByRole('textbox', { name: 'IP 주소나 대역 (필수)' });
  const reason = add.getByRole('textbox', { name: '사유 (필수)' });
  // 문서용 대역(RFC 5737)의 주소 하나. 실행마다 다른 주소를 쓴다
  const block = `203.0.113.${String(1 + Math.floor(Math.random() * 254))}`;

  await opener.click();
  await range.fill(block);
  await reason.fill('E2E: 문서용 대역 차단');
  await add.getByRole('button', { name: '규칙 추가' }).click();
  // 조사는 주소의 끝자리 읽기로 고른다: 1·3·6·7·8과 0으로 끝나면 "을", 그 밖은 "를"
  const josa = /[136780]$/.test(block) ? '을' : '를';
  // 같은 화면에 머무는 결과는 목록 위 상태 줄이 알린다
  await expect(actionStatus(page, `차단 규칙 ${block}${josa} 추가했습니다.`)).toBeVisible();
  await expect(rules.getByRole('row').filter({ hasText: block })).toBeVisible();

  // 지금 접속한 IP(이 PC)를 막는 규칙은 409 `ip-self-lockout`으로 거부된다
  const status = (await (await page.request.get('/api/admin/access-rules/status')).json()) as {
    currentIp: string;
  };
  await opener.click();
  await range.fill(status.currentIp);
  await reason.fill('E2E: 자기 잠김');
  await add.getByRole('button', { name: '규칙 추가' }).click();
  await expect(add).toContainText(/지금 접속한 IP\(.*저장하지 않았습니다\./);
  await add.getByRole('button', { name: '취소' }).click();
  await add.getByRole('button', { name: '저장하지 않고 닫기' }).click();
  await expect(rules.getByRole('row').filter({ hasText: status.currentIp })).toHaveCount(0);

  // 지운다(사유 필수)
  await rules
    .getByRole('button', { name: new RegExp(`${block.replace(/[./]/g, '\\$&')} 관리`) })
    .click();
  await page.getByRole('menuitem', { name: '규칙 삭제' }).click();
  const dialog = page.getByRole('dialog', { name: '규칙 삭제' });
  await dialog.getByLabel('사유').fill('E2E: 정리');
  await dialog.getByRole('button', { name: '규칙 삭제' }).click();
  await expect(rules.getByRole('row').filter({ hasText: block })).toHaveCount(0);
});

test('사이트 설정: 사이트 이름을 바꾸면 첫 HTML의 제목과 사이트 이름 메타, 화면의 머리글과 바닥글이 바뀐다', async ({
  page,
  signedIn,
}) => {
  const siteName = unique('KASL 데모');
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '사이트 설정')).click();
  await expect(h1(page, '사이트 설정')).toBeVisible();
  const card = main(page).getByRole('region', { name: '사이트 이름' });
  await card.getByRole('textbox', { name: '사이트 이름 (한국어)' }).fill(siteName);
  await card.getByRole('button', { name: '사이트 이름 (한국어) 저장' }).click();
  // 같은 화면에 머무는 저장은 버튼 아래 상태 줄이 알린다
  await expect(card.locator('[role="status"][data-kasl-action-status="done"]')).toContainText(
    /저장했습니다/,
  );

  const html = await (await page.request.get('/about')).text();
  expect(html).toContain(`<title>사이트 소개 - ${siteName}</title>`);
  expect(html).toContain(`<meta name="kasl-site-name" content="${siteName}"`);
  // 화면도 서버가 준 사이트 이름을 쓴다
  await page.goto('/about');
  await expect(page).toHaveTitle(`사이트 소개 - ${siteName}`);
  // 머리글의 첫 화면 링크와 바닥글도 그 이름이다. 미리 만든 HTML에는 빌드에 든 이름이 있고 이은 뒤에 바뀐다
  await expect(page.getByRole('banner').getByRole('link', { name: siteName })).toBeVisible();
  await expect(page.getByRole('contentinfo').getByText(siteName, { exact: true })).toBeVisible();
  // 화면에서 언어를 바꾸면 그 언어의 주소를 바로 열었을 때와 같은 이름이다
  const english = await (await page.request.get('/en/about')).text();
  const englishTitle = /<title>([^<]*)<\/title>/.exec(english)?.[1] ?? '';
  await page
    .getByRole('navigation', { name: '언어' })
    .getByRole('link', { name: 'English' })
    .click();
  await expect(page).toHaveURL(/\/en\/about$/);
  await expect(page).toHaveTitle(englishTitle);
  // 관리자 화면의 제목에도 붙는다
  await page.goto(`${ADMIN}/site-settings`);
  await expect(page).toHaveTitle(`사이트 설정 - ${siteName}`);
  // 데모는 AI를 꺼 두었다: 바꾸어도 아무 일이 없는 설정과 메뉴를 보이지 않는다
  const tabs = main(page).getByRole('tablist', { name: '설정 묶음' });
  await expect(tabs.getByRole('tab', { name: '정기 점검' })).toBeVisible();
  await expect(tabs.getByRole('tab', { name: 'AI', exact: true })).toHaveCount(0);
});

test('사이트 설정: 열람 안내 문구를 기본 글 그대로 사유 없이 저장하고, 다시 열어도 고른 값이 남는다', async ({
  page,
  signedIn,
}) => {
  await loginAsAdmin(page, signedIn);
  const section = main(page).getByRole('region', {
    name: '개인정보 열람 요구에 답변할 때 추가하는 안내 문구',
  });
  const choices = [
    '위 안내 문구를 누구에게나 항상 안내합니다',
    '위 안내 문구를 숨긴 내역이 있는 사람에게만 안내합니다',
  ];
  for (const choice of choices) {
    await page.goto(`${ADMIN}/site-settings?tab=privacy`);
    await expect(section.getByRole('blockquote')).toContainText('관련 법률이 공개를 금지하거나');
    await section.getByRole('radio', { name: choice }).check();
    await section.getByRole('button', { name: '안내 문구 설정 저장' }).click();
    if (choice === choices[0]) await reauthenticate(page);
    await expect(section.locator('[data-kasl-action-status="done"]')).toContainText(
      '안내 문구 설정을 저장했습니다',
    );
    await page.reload();
    await expect(section.getByRole('radio', { name: choice })).toBeChecked();
  }
});

test('처리방침: 시행 중인 버전을 바탕으로 새 버전을 만들고, 권장보다 이른 시행일은 사유를 받는다', async ({
  page,
  signedIn,
}) => {
  const marker = unique('처리방침 본문');
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '개인정보 처리방침', { exact: true })).click();
  await expect(h1(page, /^개인정보 처리방침$/)).toBeVisible();
  // 첫 처리방침은 setup(first-admin.setup.ts)이 화면으로 시행했다(시행 전에는 가입·문의를 받지 않는다).
  // 시행 중인 버전이 있으면 [새 버전 만들기](지금 버전을 바탕으로)가 주 버튼이다
  await page
    .getByRole('button', { name: '개인정보 처리방침: 새 버전 만들기(지금 버전을 바탕으로)' })
    .click();
  // 다음 버전은 지금 버전을 복사해 바로 편집기로 연다
  await expect(editorArea(page)).toBeVisible();
  await editorArea(page).click();
  await page.keyboard.press('ControlOrMeta+A');
  await page.keyboard.type(`${marker}. 바꾼 본문입니다.`);
  await expect(toolbar(page)).toBeVisible();
  await page.getByRole('button', { name: '저장', exact: true }).click();
  // 저장의 결과는 버튼 아래 상태 줄이 알린다
  await expect(actionStatus(page, SAVED_AT)).toBeVisible();

  // 오늘로 시행하려면 경고와 함께 사유를 받는다(권장 예고 기간). 사유 없이는 보내지 않고 초안은 지운다
  await openEnforce(page, '개인정보 처리방침');
  await page.getByRole('textbox', { name: '시행일' }).fill(koreanDate());
  await expect(main(page)).toContainText('7일 전에 공개 화면에 예고하기를 권장합니다');
  await confirmPolicy(page);
  await page.getByRole('button', { name: '시행', exact: true }).click();
  await expect(
    page.getByRole('textbox', { name: '권장보다 이르게 시행하는 사유' }),
  ).toHaveAccessibleDescription(/사유를 입력해 주세요/);
  await page.getByRole('link', { name: '초안 수정', exact: true }).first().click();
  // 시행 화면에 입력한 것이 있어 떠나기 전에 묻는다
  await page.getByRole('alertdialog').getByRole('button', { name: '저장하지 않고 나가기' }).click();
  await page.getByRole('button', { name: '초안 삭제' }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: '초안 삭제' }).click();
  await reauthenticate(page);
  await expect(h1(page, /^개인정보 처리방침$/)).toBeVisible();

  // 시행 중인 버전은 그대로 공개돼 있다
  await page.goto('/privacy');
  await expect(h1(page, /개인정보 처리방침$/)).toBeVisible();
  await expect(main(page)).not.toContainText(marker);
  // 자동 목차: 서문 다음에 있고, 누르면 그 제목에 초점이 간다
  const toc = main(page).getByRole('navigation', { name: '목차' });
  await toc.getByRole('link', { name: '보유 기간' }).click();
  await expect(page).toHaveURL(/\/privacy#sec-/);
  await expect(main(page).getByRole('heading', { level: 2, name: '보유 기간' })).toBeFocused();
  await expectNoViolations(page);

  // 푸터의 링크로도 간다
  await page.goto('/');
  await page.getByRole('contentinfo').getByRole('link', { name: '개인정보 처리방침' }).click();
  await expect(h1(page, /개인정보 처리방침$/)).toBeVisible();
});

test('AI 모듈이 꺼진 사이트: 편집 화면에 AI 버튼이 없고 AI 메뉴도 없다', async ({
  page,
  signedIn,
}) => {
  await loginAsAdmin(page, signedIn);
  const status = await page.request.get('/api/admin/ai/status');
  expect(status.status()).toBe(200);
  expect(((await status.json()) as { available: boolean }).available).toBe(false);

  await expect(nav(page).getByRole('link', { name: /AI/, includeHidden: true })).toHaveCount(0);
  await page.goto(`${ADMIN}/example-posts/new`);
  await expect(editorArea(page)).toBeVisible();
  await expect(main(page).getByRole('button', { name: /AI/ })).toHaveCount(0);
  await expect(main(page)).not.toContainText('AI');
  // 공개 화면에도 방문자 AI가 없다
  const visitor = await page.request.get('/api/public/ai/status');
  expect([200, 404]).toContain(visitor.status());
  await page.goto('/');
  await expect(page.getByRole('button', { name: /AI|챗봇/ })).toHaveCount(0);
});
