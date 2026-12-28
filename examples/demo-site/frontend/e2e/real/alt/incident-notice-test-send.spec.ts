import type { Page } from '@playwright/test';
import {
  ADMIN,
  OUTBOX_WAIT,
  expect,
  h1,
  latestMail,
  mailCount,
  linkIn,
  loginAsAdmin,
  main,
  notices,
  reauthenticate,
  test,
} from '../helpers.ts';
import {
  answerQuestions,
  closeIncident,
  openIncidents,
  previewed,
  recordReport,
  startIncident,
  toText,
} from '../incident-helpers.ts';

/*
 * 유출 통지문의 [나에게 테스트 발송]을 실제 서버로 본다. 확인된 이메일이 있어야 하는데, 첫 관리자의 이메일은 첫 구성의 사이트 공개
 * 준비(`launch-checklist.spec.ts`)가 확인하는 것도 본다. 그래서 같은 DB로 나중에 도는 둘째 구성에 두고, 이 파일만 골라 돌려
 * 아직 확인되지 않았으면 여기서 확인한다.
 */

/** 첫 관리자가 첫 설정에서 적은 이메일 (`first-admin.setup.ts`). 확인하기 전에는 내 계정의 이메일이 비어 있다 */
const OWNER_EMAIL = 'owner@example.org';

interface Me {
  email: string;
  emailVerified: boolean;
}

const readMe = async (page: Page) =>
  (await (await page.request.get('/api/admin/auth/me')).json()) as Me;

/** 로그인한 관리자의 이메일이 아직 확인되지 않았으면 확인 이메일을 다시 받아 링크를 연다. 재인증했는지 돌려준다 */
async function verifyMyEmail(page: Page): Promise<boolean> {
  if ((await readMe(page)).emailVerified) return false;
  await page.goto(`${ADMIN}/account`);
  const subject = /이메일 주소 확인/;
  const earlier = await mailCount(OWNER_EMAIL, subject);
  await main(page).getByRole('button', { name: '확인 이메일 다시 보내기' }).click();
  await reauthenticate(page);
  // 다시 보내면 앞서 받은 메일의 링크는 쓸 수 없다. 새 메일이 온 뒤에 꺼낸다
  await expect
    .poll(() => mailCount(OWNER_EMAIL, subject), { timeout: OUTBOX_WAIT })
    .toBeGreaterThan(earlier);
  const mail = await latestMail(OWNER_EMAIL, subject);
  await page.goto(linkIn(mail));
  await expect(page.getByRole('heading', { name: '이메일 주소를 확인했습니다' })).toBeVisible();
  await page.goto(ADMIN);
  return true;
}

test('글을 고치면 미리보기가 바뀌고, 테스트 발송은 저장한 글을 나에게만 보내며 통지로 세지 않는다', async ({
  page,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const stamp = `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
  const title = `E2E 고친 글의 미리보기 ${stamp}`;
  const subject = `개인정보 유출을 알려 드립니다 ${stamp}`;
  await loginAsAdmin(page, signedIn);
  const reauthenticated = await verifyMyEmail(page);
  await openIncidents(page);
  if (!reauthenticated) await reauthenticate(page);
  await startIncident(page, { title, kind: '유출 가능성' });
  await recordReport(page, `E2E 접수번호 ${stamp}`);
  await main(page).getByRole('link', { name: '통지문 작성' }).click();
  await answerQuestions(page, { items: ['이름'] });
  await toText(page);

  const before = await previewed(page);
  await main(page)
    .getByRole('textbox', { name: /^이메일 제목/ })
    .fill(subject);
  await main(page)
    .getByRole('textbox', { name: /^머리말/ })
    .fill(`확인 중인 내용을 먼저 알려 드립니다. ${stamp}`);
  const mail = main(page).getByRole('region', { name: '받는 사람이 보는 이메일' });
  await expect(mail).toContainText(subject);
  await expect(mail).toContainText(`확인 중인 내용을 먼저 알려 드립니다. ${stamp}`);
  await expect(mail).not.toContainText(before.subject);

  // 저장하지 않은 글은 보내지 않는다
  const send = main(page).getByRole('button', { name: '나에게 테스트 발송' });
  await expect(send).toHaveAttribute('aria-disabled', 'true');
  await main(page).getByRole('button', { name: '저장', exact: true }).click();
  await expect(notices(page)).toContainText('통지문을 저장했습니다.');
  const seen = await previewed(page);
  const me = await readMe(page);
  expect(me.emailVerified).toBe(true);
  await send.click();
  await expect(main(page)).toContainText('정보주체에게는 전송되지 않았습니다.');
  const received = await latestMail(me.email, new RegExp(stamp), OUTBOX_WAIT);
  expect(received.subject).toBe(`[테스트 발송] ${seen.subject}`);
  expect(received.text).toContain(seen.text);
  expect(await mailCount(me.email, new RegExp(stamp))).toBe(1);

  // 통지로 세지 않는다: 목록은 비었고 통지 기한은 그대로 남아 있다
  await main(page).getByRole('button', { name: '저장하고 사고로 돌아가기' }).click();
  await expect(h1(page, title)).toBeVisible();
  await expect(main(page).getByRole('region', { name: '통지', exact: true })).toContainText(
    '아직 통지가 없습니다.',
  );
  await expect(main(page).locator('[data-kasl-incident-clock="notice"]')).toHaveAttribute(
    'data-state',
    'pending',
  );

  // 종결하려면 알린 기록이 있어야 한다: 전화로 알렸다고 적는다
  await main(page).getByRole('button', { name: '직접 알림 기록' }).click();
  const manual = page.getByRole('dialog', { name: '직접 알림 기록' });
  await manual.getByRole('radio', { name: /^이 화면의 통지문으로 알림/ }).check();
  await manual.getByRole('textbox', { name: /알린 방법/ }).fill('전화');
  await manual.getByRole('button', { name: /에 지금 일시 입력$/ }).click();
  await manual.getByRole('button', { name: '직접 알림 기록' }).click();
  await expect(notices(page)).toContainText('직접 알림을 기록했습니다.');
  await closeIncident(page, '전화로 알리고 경로를 차단함');
});
