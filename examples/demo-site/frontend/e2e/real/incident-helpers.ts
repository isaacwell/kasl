import type { Page } from '@playwright/test';
import {
  expect,
  h1,
  latestMail,
  main,
  menuLink,
  notices,
  OUTBOX_WAIT,
  pickFrom,
} from './helpers.ts';

/*
 * 유출 사고의 처리: 기록 시작, 신고 기록, 통지문 작성, 회원에게 보내기, 종결.
 *
 * 최고관리자로 로그인하고 재인증한 화면에서 부른다(`startIncident`가 메뉴로 들어가며 재인증 창은 부르는 쪽이 다룬다).
 * 사고를 열린 채로 두면 대시보드에 기한 알림이 남아 같은 서버의 다른 테스트가 보는 대시보드를 바꾼다: 시작하면 곧바로 신고를
 * 기록하고(`recordReport`), 끝에서 종결한다(`closeIncident`).
 */

const kstLocal = (hoursAgo: number) =>
  new Date(Date.now() + (9 - hoursAgo) * 60 * 60 * 1000).toISOString().slice(0, 16);

export type IncidentGroupName = '회원' | '폼 제출자(문의·신청)';

/** 두 시간 전에 안 사고의 기록을 시작한다. 사고 상세에서 끝난다 */
export async function startIncident(
  page: Page,
  {
    title,
    kind,
    groups = ['회원'],
  }: { title: string; kind: '유출' | '유출 가능성'; groups?: readonly IncidentGroupName[] },
): Promise<void> {
  await main(page).getByRole('link', { name: '사고 기록 시작' }).click();
  await expect(h1(page, '사고 기록 시작')).toBeVisible();
  const form = main(page);
  await form.getByRole('textbox', { name: /^사고 이름/ }).fill(title);
  await form.getByRole('radio', { name: kind, exact: true }).check();
  const knownAt = form.getByRole('group', { name: /^알게 된 일시/ });
  await knownAt.getByLabel(/^날짜/).fill(kstLocal(2).slice(0, 10));
  await knownAt.getByLabel(/^시각/).fill(kstLocal(2).slice(11));
  await form.getByRole('textbox', { name: /^알게 된 경위/ }).fill('E2E: 모의 훈련');
  for (const group of groups) {
    await form.getByRole('checkbox', { name: group, exact: true }).check();
  }
  await form
    .getByRole('radiogroup', { name: /민감정보·고유식별정보가 들어 있나요/ })
    .getByRole('radio', { name: '아니요' })
    .check();
  await form
    .getByRole('radiogroup', { name: /외부의 불법 접근으로 생겼나요/ })
    .getByRole('radio', { name: '아니요' })
    .check();
  await form.getByRole('button', { name: '사고 기록 시작' }).click();
  await expect(h1(page, title)).toBeVisible();
  await expect(notices(page)).toContainText('사고 기록을 시작했습니다.');
}

/** 유출 사고 대응 화면을 메뉴로 연다. 재인증 창은 부르는 쪽이 통과한다 */
export async function openIncidents(page: Page): Promise<void> {
  await (await menuLink(page, '유출 사고 대응')).click();
}

/** 시작할 때는 "아직 안 함"(유출 가능성이면 "신고하지 않음")이다. 한 시간 전에 신고했다고 상세에서 적는다 */
export async function recordReport(page: Page, receipt: string): Promise<void> {
  const report = main(page).getByRole('region', { name: '신고 기록', exact: true });
  await expect(report).toContainText(/아직 안 함|신고하지 않음/);
  await main(page).getByRole('button', { name: '신고 기록 수정' }).click();
  await main(page)
    .getByRole('radiogroup', { name: /^개인정보보호위원회 신고/ })
    .getByRole('radio', { name: '신고함' })
    .check();
  const reportedAt = main(page).getByRole('group', { name: /^신고 일시/ });
  await reportedAt.getByLabel(/^날짜/).fill(kstLocal(1).slice(0, 10));
  await reportedAt.getByLabel(/^시각/).fill(kstLocal(1).slice(11));
  await main(page)
    .getByRole('textbox', { name: /^접수번호나 메모/ })
    .fill(receipt);
  await main(page).getByRole('button', { name: '신고 기록 저장' }).click();
  await expect(notices(page)).toContainText('신고 기록을 수정했습니다.');
  await expect(report).toContainText('신고함');
  await expect(report).toContainText(receipt);
}

/** 1단계의 첫 질문: 개인정보가 어떻게 되었는지. 통지문의 제목과 문장이 이 답을 따르며, 답해야 다음 단계로 간다 */
export async function chooseIncidentType(page: Page): Promise<void> {
  await main(page)
    .getByRole('radiogroup', { name: /^개인정보가 어떻게 되었나요/ })
    .getByRole('radio', { name: '유출', exact: true })
    .check();
}

/** 피해 신고를 받는 부서와 연락처. 처리방침의 연락처에 저장되어 있지 않은 것만 묻는다 */
export const contactQuestion = (page: Page) =>
  main(page).getByRole('group', { name: /^피해 신고를 받는 부서와 연락처/ });

export async function answerContact(page: Page): Promise<void> {
  const contact = contactQuestion(page);
  if ((await contact.count()) === 0) return;
  const department = contact.getByRole('textbox', { name: /^담당부서/ });
  if ((await department.count()) > 0) await department.fill('개인정보 보호 담당');
  const phone = contact.getByRole('textbox', { name: /^전화번호/ });
  if ((await phone.count()) > 0) await phone.fill('02-0000-0000');
}

/** 1단계의 질문에 답한다. 데모는 한국어와 영어를 쓰므로 영어를 쓰는 사람에게 보낼 통지문을 꼭 정해야 보낼 수 있다 */
export async function answerQuestions(
  page: Page,
  {
    items = [],
    measure = /^유출된 정보를 회수하거나/,
    english = 'default',
  }: { items?: readonly string[]; measure?: RegExp; english?: 'default' | 'write' },
): Promise<void> {
  await expect(main(page).getByRole('heading', { name: '1단계: 확인과 질문' })).toBeVisible();
  await chooseIncidentType(page);
  for (const item of items) {
    await main(page).getByRole('checkbox', { name: item, exact: true }).first().check();
  }
  await main(page).getByRole('checkbox', { name: measure }).check();
  await answerContact(page);
  await main(page)
    .getByRole('radiogroup', { name: /사용하는 사람에게 보낼 통지문/ })
    .getByRole('radio', { name: english === 'write' ? /통지문을 작성함/ : /^작성하지 않음/ })
    .check();
}

/** [다음]으로 초안을 만들고 2단계의 제목까지 간다 */
export async function toText(page: Page): Promise<void> {
  await main(page).getByRole('button', { name: '다음: 통지문 확인' }).click();
  await expect(main(page).getByRole('heading', { name: '2단계: 통지문 확인·수정' })).toBeFocused();
}

/** 미리보기에 있는 메일의 제목과 본문을 글자 그대로 읽는다 */
export async function previewed(page: Page): Promise<{ subject: string; text: string }> {
  const mail = main(page).locator('[data-kasl-mail-preview="ready"]').first();
  await expect(mail).toBeVisible();
  return {
    subject: (await mail.locator('[data-kasl-mail-subject]').textContent()) ?? '',
    text: (await mail.locator('[data-kasl-mail-body]').textContent()) ?? '',
  };
}

/** 회원 경로 화면에서 이메일 전체로 회원을 찾아 고르고 받는 사람 수를 확인한다 */
export async function chooseMembers(
  page: Page,
  members: readonly { email: string; nickname: string }[],
): Promise<void> {
  await main(page).getByRole('link', { name: '회원에게 이메일' }).click();
  await expect(h1(page, '회원에게 이메일 통지')).toBeVisible();
  await main(page)
    .getByRole('radio', { name: /^회원을 찾아 선택/ })
    .check();
  const recipients = main(page).getByRole('group', { name: /^보낼 회원/ });
  for (const { email, nickname } of members) {
    // 이메일 전체로 찾으면 그 회원 한 명이 나온다(결과에는 가린 이메일만 보인다)
    await pickFrom(page, recipients, '회원 찾기', email, `${nickname} 선택`);
  }
  await main(page).getByRole('button', { name: '받는 사람 수와 이메일 확인' }).click();
  const count = main(page).getByRole('group', { name: '받는 사람 수' });
  await expect(count).toContainText(`받는 사람은 ${String(members.length)}명입니다.`);
}

/** 확인 창에서 체크하고 보낸다. 사고 상세에서 끝난다 */
export async function sendNotice(page: Page, title: string, count: number): Promise<void> {
  await main(page).getByRole('button', { name: '통지 보내기' }).click();
  // 제목은 통지의 종류를 부른다(예: 유출 가능성 통지 보내기)
  const confirm = page.getByRole('alertdialog', { name: /통지.* 보내기$/ });
  // 되돌릴 수 없는 일이라 처음 초점은 [취소]다
  await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
  await confirm.getByRole('checkbox').check();
  await confirm.getByRole('button', { name: `${String(count)}명에게 전송` }).click();
  await expect(h1(page, title)).toBeVisible();
  await expect(notices(page)).toContainText(
    `${String(count)}명에게 보낼 이메일의 전송을 시작했습니다.`,
  );
}

/** 받은 메일의 제목과 본문이 화면에서 확인한 것과 글자 그대로 같다 */
export async function expectSameMail(
  to: string,
  seen: { subject: string; text: string },
): Promise<void> {
  const exact = new RegExp(`^${seen.subject.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}$`);
  const mail = await latestMail(to, exact, OUTBOX_WAIT);
  expect(mail.subject).toBe(seen.subject);
  expect(mail.text).toBe(seen.text);
}

/** 한 조치를 적고 종결한다 */
export async function closeIncident(page: Page, mitigation: string): Promise<void> {
  const close = main(page).getByRole('region', { name: '종결', exact: true });
  await close.getByRole('button', { name: '사고 종결' }).click();
  const closing = page.getByRole('alertdialog', { name: '사고 종결' });
  for (const confirmed of await closing.getByRole('checkbox').all()) await confirmed.check();
  await closing.getByRole('textbox', { name: /^피해 최소화 조치 내역/ }).fill(mitigation);
  await closing.getByRole('button', { name: '종결', exact: true }).click();
  await expect(notices(page)).toContainText('사고를 종결했습니다.');
}
