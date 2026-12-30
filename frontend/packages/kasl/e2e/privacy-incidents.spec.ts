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
} from './auth-helpers.ts';
import { writeNotice, writeNoticeThenOpen } from './incident-notice-helpers.ts';

/*
 * 유출 사고 대응 (`/privacy-incidents`, 최고관리자 전용 + 재인증): 사고 열기, 폼 제출자 메일 통지(미리 보기·확인
 * 대화상자·보내기), 신고 기록, 홈페이지 게시 기록, 종결.
 * 가짜 서버의 처음 상태(`fake-privacy-incidents.ts`): 30시간 전에 안 사고 1번 하나(외부 접근 모름, 신고 둘 다 "아직 안 함",
 * 통지 없음). 폼 제출은 문의하기 6건(주소 4개, 이메일 없음 1건)과 추천 신청 3건이 2~7일 전에 들어와 있다.
 */

test.use({ baseURL: LOCALHOST });

const HOUR = 60 * 60 * 1000;
const DAY = 24 * HOUR;
const main = (page: Page) => page.getByRole('main');
const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
/** 한국 시간의 날짜와 시각(`2026-12-01T09:30`) */
const kstLocal = (at: number) => new Date(at + 9 * HOUR).toISOString().slice(0, 16);
/** 한국 시간의 날짜 */
const kstDate = (at: number) => new Date(at + 9 * HOUR).toISOString().slice(0, 10);

/** 이름 있는 묶음 안의 날짜 칸과 시각 칸을 채운다 */
async function fillDateTime(scope: Locator, name: RegExp, value: string): Promise<void> {
  const group = scope.getByRole('group', { name });
  await group.getByLabel(/^날짜/).fill(value.slice(0, 10));
  await group.getByLabel(/^시각/).fill(value.slice(11));
}

const TITLE = '회원 명부 메일 오발송';

async function openIncident(page: Page): Promise<void> {
  await openLoggedIn(page, '/privacy-incidents/new', { reauthenticated: true });
  await expect(h1(page, '사고 기록 시작')).toBeVisible();
  const form = main(page);
  await form.getByRole('textbox', { name: /^사고 이름/ }).fill(TITLE);
  await form.getByRole('radio', { name: '유출', exact: true }).check();
  await fillDateTime(form, /^알게 된 일시/, kstLocal(Date.now() - HOUR));
  await form.getByRole('textbox', { name: /^알게 된 경위/ }).fill('받은 사람이 알려 왔습니다.');
  await form.getByRole('checkbox', { name: '폼 제출자(문의·신청)' }).check();
  // 메일 경로가 없는 대상도 함께 유출됐다
  await form.getByRole('checkbox', { name: '관리자', exact: true }).check();
  await form
    .getByRole('radiogroup', { name: /민감정보·고유식별정보가 들어 있나요/ })
    .getByRole('radio', { name: '아니요' })
    .check();
  await form
    .getByRole('radiogroup', { name: /외부의 불법 접근으로 생겼나요/ })
    .getByRole('radio', { name: '아니요' })
    .check();
  await form.getByRole('button', { name: '사고 기록 시작' }).click();
  await expect(h1(page, TITLE)).toBeVisible();
  await expect(notices(page)).toContainText('사고 기록을 시작했습니다.');
}

/** 폼 경로 화면에서 문의하기·추천 신청(신청인 이메일)과 최근 10일을 고른다 */
async function chooseForms(page: Page): Promise<void> {
  const form = main(page);
  await form.getByRole('checkbox', { name: '문의하기' }).check();
  await form.getByRole('checkbox', { name: '추천 신청' }).check();
  await form.getByLabel(/^시작 날짜/).fill(kstDate(Date.now() - 10 * DAY));
  await form.getByLabel(/^끝 날짜/).fill(kstDate(Date.now()));
}

test.describe('유출 사고의 처리 흐름', () => {
  test('사고를 열고, 통지문을 작성해 폼 제출자에게 메일로 알리고, 신고와 게시를 기록한 뒤 종결한다', async ({
    page,
  }) => {
    await openIncident(page);

    // 처음에는 통지가 없어 종결할 수 없고, 그 까닭을 보인다
    const close = main(page).getByRole('region', { name: '종결', exact: true });
    await expect(close).toContainText('통지 기록이 없습니다.');
    await expect(close.getByRole('button', { name: '사고 종결' })).toHaveCount(0);

    // 통지문을 먼저 작성해야 메일 경로로 갈 수 있다
    await main(page).getByRole('link', { name: '통지문 작성' }).click();
    await writeNotice(page);
    const mail = main(page).getByRole('region', { name: '받는 사람이 보는 이메일' }).first();
    await expect(mail).toContainText('유출된 정보를 회수하거나 삭제하도록 요청하였습니다.');
    await main(page).getByRole('button', { name: '저장하고 사고로 돌아가기' }).click();
    await expect(h1(page, TITLE)).toBeVisible();

    // 폼 경로: 이메일 항목이 여럿인 폼은 기본값 없이 고른다
    await main(page).getByRole('link', { name: '폼 제출자에게 이메일' }).click();
    await expect(h1(page, '폼 제출자에게 이메일 통지')).toBeVisible();
    await chooseForms(page);
    const field = main(page).getByRole('radiogroup', {
      name: /추천 신청: 어느 항목이 제출한 본인의 주소인가요/,
    });
    await expect(field.getByRole('radio', { checked: true })).toHaveCount(0);
    await main(page).getByRole('button', { name: '받는 사람 수와 이메일 확인' }).click();
    await expect(field.getByRole('radio').first()).toBeFocused();
    await field.getByRole('radio', { name: '신청인 이메일' }).check();
    await main(page).getByRole('button', { name: '받는 사람 수와 이메일 확인' }).click();
    const preview = main(page).getByRole('group', { name: '받는 사람 수' });
    await expect(preview).toContainText('받는 사람은 7명입니다.');
    await expect(preview).toContainText(
      '이메일 주소가 없어 이메일로 알릴 수 없는 사람이 1명 있습니다',
    );

    await main(page).getByRole('button', { name: '통지 보내기' }).click();
    const confirm = page.getByRole('alertdialog', { name: '유출 통지 보내기' });
    await expect(confirm).toContainText('폼 제출자 7명에게 유출 통지의 이메일을 전송합니다.');
    // 되돌릴 수 없는 일: 처음 초점은 [취소]고, 확인 칸을 체크해야 나간다
    await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
    await confirm.getByRole('button', { name: '7명에게 전송' }).click();
    await expect(confirm.getByText('보내려면 위 내용을 확인하고 체크해 주세요.')).toBeVisible();
    await confirm.getByRole('checkbox').check();
    await confirm.getByRole('button', { name: '7명에게 전송' }).click();

    await expect(h1(page, TITLE)).toBeVisible();
    await expect(notices(page)).toContainText('7명에게 보낼 이메일의 전송을 시작했습니다.');
    await expect(main(page).locator('[data-kasl-incident-clock="notice"]')).toHaveAttribute(
      'data-state',
      'done',
    );

    // 메일로 알리지 못한 대상이 남아 종결할 수 없다
    const notice = main(page).getByRole('region', { name: '통지', exact: true });
    await expect(notice).toContainText('아직 통지 기록이 없는 유출 대상이 있습니다');
    await expect(close).toContainText(/관리자.*에게 알린 기록이 없습니다/);
    await expect(main(page).locator('[data-kasl-incident-clock="notice"]')).toContainText(
      '통지 기록이 없는 유출 대상: 관리자',
    );
    await expectNoViolations(page);

    // 개인정보보호위원회 신고 기록
    await expect(close).toContainText('개인정보보호위원회 신고가 "아직 안 함"입니다.');
    await main(page).getByRole('button', { name: '신고 기록 수정' }).click();
    await main(page)
      .getByRole('radiogroup', { name: /^개인정보보호위원회 신고/ })
      .getByRole('radio', { name: '신고함' })
      .check();
    await fillDateTime(main(page), /^신고 일시/, kstLocal(Date.now() - 10 * 60 * 1000));
    await main(page).getByRole('button', { name: '신고 기록 저장' }).click();
    await expect(notices(page)).toContainText('신고 기록을 수정했습니다.');
    await expect(main(page).locator('[data-kasl-incident-clock="report"]')).toHaveAttribute(
      'data-state',
      'done',
    );

    // 홈페이지 게시: 30일보다 짧으면 기록하지 않는다 (시행령 제39조 ③)
    await main(page).getByRole('button', { name: '홈페이지 게시 기록' }).click();
    const posting = page.getByRole('dialog', { name: '홈페이지 게시 기록' });
    // 게시문을 만들지 않았으면 게시한 글 전체를 붙여 넣는다
    await posting.getByRole('radio', { name: /^다른 글을 게시함/ }).check();
    await posting.getByRole('radio', { name: /^유출 통지/ }).check();
    await posting.getByRole('textbox', { name: /^게시한 글 전체/ }).fill('이름이 유출되었습니다.');
    await posting.getByRole('textbox', { name: /^게시한 곳/ }).fill('https://example.org/notice/1');
    await fillDateTime(posting, /^게시 시작 일시/, kstLocal(Date.now() - 10 * 60 * 1000));
    await posting
      .getByLabel(/^게시 끝 날짜/)
      .and(page.locator('input'))
      .fill(kstDate(Date.now() + 10 * DAY));
    await posting.getByRole('button', { name: '홈페이지 게시 기록' }).click();
    await expect(posting.getByText(/30일 이상 게시해야 합니다/)).toBeVisible();
    await posting
      .getByLabel(/^게시 끝 날짜/)
      .and(page.locator('input'))
      .fill(kstDate(Date.now() + 30 * DAY));
    await posting.getByRole('button', { name: '홈페이지 게시 기록' }).click();
    await expect(posting).toBeHidden();
    await expect(notices(page)).toContainText('홈페이지 게시를 기록했습니다.');
    await expect(
      main(page).getByRole('region', { name: '통지', exact: true }).locator('tbody tr'),
    ).toHaveCount(2);

    // 종결: 되돌릴 수 없는 일이라 경고 대화상자에서 한 조치를 적는다
    await close.getByRole('button', { name: '사고 종결' }).click();
    const closing = page.getByRole('alertdialog', { name: '사고 종결' });
    await expect(closing.getByRole('button', { name: '취소' })).toBeFocused();
    // 게시가 메일을 받지 않은 대상에게도 닿았는지는 셈할 수 없어 확인을 받는다
    await closing.getByRole('button', { name: '종결', exact: true }).click();
    const covered = closing.getByRole('checkbox', { name: /홈페이지 게시로 알렸습니다/ });
    await expect(covered).toBeFocused();
    await expectNoViolations(page);
    await covered.check();
    await closing.getByRole('button', { name: '종결', exact: true }).click();
    const mitigation = closing.getByRole('textbox', { name: /^피해 최소화 조치 내역/ });
    await expect(mitigation).toBeFocused();
    await mitigation.fill('받은 사람에게 삭제를 요청하고 삭제 확인을 받았습니다.');
    // 입력한 것이 있으면 Esc는 먼저 묻고, 묻는 중의 Esc는 쓰던 칸으로 돌아간다
    await page.keyboard.press('Escape');
    await expect(closing.getByRole('button', { name: '계속 입력' })).toBeFocused();
    await expectNoViolations(page);
    await page.keyboard.press('Escape');
    await expect(mitigation).toBeFocused();
    await expect(mitigation).toHaveValue('받은 사람에게 삭제를 요청하고 삭제 확인을 받았습니다.');
    await closing.getByRole('button', { name: '종결', exact: true }).click();
    await expect(closing).toBeHidden();
    await expect(notices(page)).toContainText('사고를 종결했습니다.');
    await expect(main(page).getByRole('link', { name: '폼 제출자에게 이메일' })).toHaveCount(0);

    // 추가로 확인된 내용은 다시 열어 알린다 (시행령 제39조 ②)
    await close.getByRole('button', { name: '사고 종결 취소', exact: true }).click();
    await page
      .getByRole('alertdialog', { name: '사고 종결 취소' })
      .getByRole('button', { name: '종결 취소', exact: true })
      .click();
    await expect(notices(page)).toContainText('사고의 종결을 취소했습니다.');
    await expect(main(page).getByRole('link', { name: '폼 제출자에게 이메일' })).toBeVisible();
    await expect(close.getByRole('button', { name: '사고 종결' })).toBeVisible();
  });

  test('처음 사고는 세 기한이 모두 남아 있고, 외부 접근이 모름이면 침해사고 신고 기한을 함께 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/privacy-incidents', { reauthenticated: true });
    await expect(h1(page, '유출 사고 대응')).toBeVisible();
    await main(page).getByRole('link', { name: '문의 게시판 첨부파일 공개 설정 오류' }).click();
    await expect(h1(page, '문의 게시판 첨부파일 공개 설정 오류')).toBeVisible();

    // 30시간 전에 안 사고: 72시간 기한 둘은 남았고 24시간 기한은 지났다
    const clock = (id: string) => main(page).locator(`[data-kasl-incident-clock="${id}"]`);
    await expect(clock('notice')).toHaveAttribute('data-state', 'pending');
    await expect(clock('report')).toHaveAttribute('data-state', 'pending');
    await expect(clock('intrusion')).toHaveAttribute('data-state', 'overdue');
    // 조문은 문장 끝의 [관련 법령] 버튼이 펼치는 곳에 있다
    await expect(clock('intrusion')).toContainText(
      '「정보통신망 이용촉진 및 정보보호 등에 관한 법률」 제48조의3 ①',
    );
    await expect(clock('intrusion').getByRole('button', { name: /의 관련 법령$/ })).toBeVisible();
    // 아직 신고하지 않은 동안 신고할 사이트의 링크가 기한과 함께 보인다
    await expect(clock('report').getByRole('link', { name: /개인정보 포털/ })).toHaveAttribute(
      'href',
      'https://www.privacy.go.kr',
    );
    await expect(clock('intrusion').getByRole('link', { name: /보호나라/ })).toHaveAttribute(
      'href',
      'https://www.boho.or.kr',
    );
  });

  test('사고 정보와 신고 기록의 수정은 열면 첫 칸으로, 취소하거나 저장하면 연 버튼으로 초점이 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/privacy-incidents/1', { reauthenticated: true });
    const info = main(page).getByRole('button', { name: '사고 정보 수정' });
    await info.click();
    await expect(main(page).getByRole('textbox', { name: /^사고 이름/ })).toBeFocused();
    await main(page).getByRole('button', { name: '취소' }).click();
    await expect(info).toBeFocused();

    const report = main(page).getByRole('button', { name: '신고 기록 수정' });
    await report.click();
    await expect(
      main(page)
        .getByRole('radiogroup', { name: /^개인정보보호위원회 신고/ })
        .getByRole('radio')
        .first(),
    ).toBeFocused();
    await main(page).getByRole('button', { name: '취소' }).click();
    await expect(report).toBeFocused();

    await report.click();
    await main(page).getByRole('button', { name: '신고 기록 저장' }).click();
    await expect(report).toBeFocused();
  });

  test('일시는 시각만 넣으면 날짜 칸을 짚고 [지금]으로 두 칸을 채운다. 정보주체 수는 숫자만 받고 쉼표를 넣는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/privacy-incidents/new', { reauthenticated: true });
    const form = main(page);
    await form.getByRole('textbox', { name: /^사고 이름/ }).fill(TITLE);
    await form.getByRole('radio', { name: '유출', exact: true }).check();
    const known = form.getByRole('group', { name: '알게 된 일시' });
    const date = known.getByLabel(/^날짜/);
    await known.getByLabel(/^시각/).fill('09:30');
    await form.getByRole('button', { name: '사고 기록 시작' }).click();
    await expect(date).toBeFocused();
    await expect(date).toHaveAccessibleDescription(/날짜를 입력해 주세요/);
    await expect(known.getByText('시각을 입력해 주세요.')).toHaveCount(0);

    await known.getByRole('button', { name: '알게 된 일시에 지금 일시 입력' }).click();
    await expect(date).toHaveValue(/^\d{4}-\d{2}-\d{2}$/);
    await expect(known.getByText('날짜를 입력해 주세요.')).toHaveCount(0);

    // 정보주체 수는 시작한 뒤의 사고 정보에서 받는다
    await page.goto('/privacy-incidents/1');
    await form.getByRole('button', { name: '사고 정보 수정' }).click();
    const people = form.getByRole('textbox', { name: '정보주체 수(추정)' });
    await people.fill('');
    await people.focus();
    await page.keyboard.type('12a345');
    await expect(people).toHaveValue('12,345');
    await expect(people).toHaveAccessibleDescription(/^명 /);
  });

  test('유출 가능성으로 작성한 통지문은 사고를 유출로 바꾸면 이메일로 보낼 수 없고, 새로 작성하라고 안내한다', async ({
    page,
  }) => {
    const save = async (kind: '유출' | '유출 가능성') => {
      await main(page).getByRole('button', { name: '사고 정보 수정' }).click();
      await main(page).getByRole('radio', { name: kind, exact: true }).check();
      if (kind === '유출') {
        await main(page)
          .getByRole('button', { name: '유출을 확인한 일시에 지금 일시 입력' })
          .click();
        await expectNoViolations(page);
      }
      await main(page).getByRole('button', { name: '사고 정보 저장' }).click();
      await expect(main(page).getByRole('button', { name: '사고 정보 수정' })).toBeFocused();
    };
    await openLoggedIn(page, '/privacy-incidents/1', { reauthenticated: true });
    await save('유출 가능성');
    await expect(main(page).locator('[data-kasl-incident-possibility]')).toContainText(
      '유출되지 않은 것을 확인했으면',
    );
    await main(page).getByRole('link', { name: '통지문 작성' }).click();
    await writeNotice(page);
    await main(page).getByRole('button', { name: '저장하고 사고로 돌아가기' }).click();
    const email = main(page).getByRole('link', { name: '폼 제출자에게 이메일' });
    await expect(email).toBeVisible();

    await save('유출');
    await expect(main(page).locator('[data-kasl-incident-possibility]')).toHaveCount(0);
    await expect(email).toHaveCount(0);
    await expect(main(page).locator('[data-kasl-incident-draft]')).toContainText(
      '사고의 종류가 통지문을 작성한 뒤에 변경되었습니다.',
    );
    await expect(
      main(page).getByRole('link', { name: '지금 사고에 맞는 통지문 작성' }),
    ).toBeVisible();
    await expectNoViolations(page);
  });

  test('통지 이메일이 실패한 사고를 목록에서 찾아, 본인 확인을 취소했다가 다시 시도해도 초점이 대화상자에 남고, 전송하지 못한 사람을 확인한 뒤 닫으면 버튼으로 돌아온다', async ({
    page,
  }) => {
    // 가짜 서버의 메일은 모두 전송된다: 사고의 응답을 일부가 실패한 것으로 바꾼다
    const failedNotice = {
      id: 1,
      kind: 'BREACH',
      channel: 'form-mail',
      audience: '문의하기',
      recipientCount: 3,
      unknownContactCount: 0,
      people: { firstNoticed: 3, firstBreachNoticed: 3 },
      mail: { pending: 0, sent: 2, failed: 1 },
      purpose: null,
      variant: 'ALL',
      contents: {
        ko: { subject: '개인정보 유출 사실을 알려 드립니다', text: '유출된 항목: 이름' },
      },
      contentHash: '0'.repeat(64),
      manualMethod: null,
      postingLocation: null,
      postingFrom: null,
      postingUntil: null,
      sentAt: new Date(Date.now() - DAY).toISOString(),
      createdByName: '김관리',
    };
    const fail = <T extends object>(incident: T) => ({
      ...incident,
      notices: [failedNotice],
      untoldFailedMails: 1,
    });
    await page.route(/\/api\/admin\/privacy-incidents\?/, async (route) => {
      const response = await route.fetch();
      if (!response.ok()) return route.fulfill({ response });
      const list = (await response.json()) as { items: object[] };
      return route.fulfill({ response, json: { ...list, items: list.items.map(fail) } });
    });
    await page.route(/\/api\/admin\/privacy-incidents\/1$/, async (route) => {
      const response = await route.fetch();
      if (!response.ok()) return route.fulfill({ response });
      return route.fulfill({ response, json: fail((await response.json()) as object) });
    });
    let verified = false;
    await page.route('**/api/admin/auth/reauth/verify*', async (route) => {
      verified = true;
      await route.fallback();
    });
    await page.route(/\/privacy-incidents\/1\/notices\/1\/failed-recipients/, (route) => {
      if (!verified) {
        return route.fulfill({
          status: 403,
          contentType: 'application/problem+json',
          json: { status: 403, code: 'reauth-required', detail: '패스키로 다시 인증해 주세요.' },
        });
      }
      return route.fulfill({
        json: {
          forgotten: false,
          unmatched: 0,
          people: {
            items: [
              {
                email: 'kim-0199@example.com',
                addressChanged: false,
                recordCount: 1,
                records: [
                  {
                    ref: 'form-submission:31',
                    type: 'form-submission',
                    id: 31,
                    label: '문의하기',
                    date: '2026-12-01',
                    parent: 'contact',
                  },
                ],
              },
            ],
            page: 1,
            size: 20,
            totalItems: 1,
            totalPages: 1,
          },
        },
      });
    });
    await openLoggedIn(page, '/privacy-incidents', { reauthenticated: true });
    const row = main(page).getByRole('row', { name: /이메일 전송 실패 1통/ });
    await expect(row).toBeVisible();
    await expectNoViolations(page);
    await row.getByRole('link').click();

    const open = main(page).getByRole('button', { name: /^전송하지 못한 사람 보기/ });
    // 줄마다 있는 [알린 글 보기]도 일시, 통지 방법, 대상으로 구분된다
    await expect(main(page).locator('summary').filter({ hasText: '알린 글 보기' })).toHaveText(
      /^알린 글 보기 \(.+, 폼 제출자에게 이메일, 문의하기\)$/,
    );
    await open.click();
    const reauth = page.getByRole('dialog', { name: '본인 확인이 필요합니다' });
    await reauth.getByRole('button', { name: '취소' }).click();
    const dialog = page.getByRole('dialog', { name: '통지 이메일을 전송하지 못한 사람' });
    await dialog.getByRole('button', { name: '다시 시도' }).press('Enter');
    // [다시 시도]가 사라져도 본인 확인을 마치면 초점이 대화상자로 돌아와 Esc로 닫힌다
    await reauth.getByRole('button', { name: '패스키로 인증' }).press('Enter');
    await expect(dialog.getByRole('row', { name: /kim-0199@example\.com/ })).toBeVisible();
    await expect(reauth).toBeHidden();
    await expect(dialog).toBeFocused();
    await page.keyboard.press('Escape');
    await expect(dialog).toBeHidden();
    await expect(open).toBeFocused();

    await open.click();
    await expect(dialog.getByRole('row', { name: /kim-0199@example\.com/ })).toBeVisible();
    await expect(dialog.getByRole('link', { name: /^문의하기 제출 31번/ })).toBeVisible();
    await expectNoViolations(page);
    await dialog.getByRole('button', { name: '닫기' }).last().click();
    await expect(dialog).toBeHidden();
    await expect(open).toBeFocused();
  });

  test('전송 결과를 새로 고치면 결과를 글로 알리고, 전송이 끝나 버튼이 사라지면 초점이 결과로 간다', async ({
    page,
  }) => {
    let mail = { pending: 2, sent: 1, failed: 0 };
    await page.route(/\/api\/admin\/privacy-incidents\/1$/, async (route) => {
      const response = await route.fetch();
      if (!response.ok()) return route.fulfill({ response });
      const incident = (await response.json()) as object;
      return route.fulfill({
        response,
        json: {
          ...incident,
          notices: [
            {
              id: 1,
              kind: 'BREACH',
              channel: 'form-mail',
              audience: '문의하기',
              recipientCount: 3,
              unknownContactCount: 0,
              people: { firstNoticed: 3, firstBreachNoticed: 3 },
              mail,
              purpose: null,
              variant: 'ALL',
              contents: { ko: { subject: '유출 통지', text: '유출된 항목: 이름' } },
              contentHash: '0'.repeat(64),
              manualMethod: null,
              postingLocation: null,
              postingFrom: null,
              postingUntil: null,
              sentAt: new Date(Date.now() - DAY).toISOString(),
              createdByName: '김관리',
            },
          ],
        },
      });
    });
    await openLoggedIn(page, '/privacy-incidents/1', { reauthenticated: true });
    const refresh = main(page).getByRole('button', { name: '전송 결과 새로 고침' });
    await refresh.focus();
    await page.keyboard.press('Enter');
    await expect(
      main(page)
        .getByRole('status')
        .filter({ hasText: /이메일 2통이 아직 전송 중입니다/ }),
    ).toBeVisible();
    await expect(refresh).toBeFocused();
    await expectNoViolations(page);

    mail = { pending: 0, sent: 2, failed: 1 };
    await page.keyboard.press('Enter');
    const finished = main(page).getByText(/전송하지 못한 이메일이 1통 있습니다\.$/);
    await expect(finished).toBeFocused();
    await expect(finished).toBeInViewport();
    await expect(refresh).toHaveCount(0);
    await expect(
      main(page).getByRole('button', { name: /^전송하지 못한 사람 보기 .*문의하기\)$/ }),
    ).toBeVisible();
    await expectNoViolations(page);
  });

  test('최고관리자가 아니면 화면 대신 "접근 권한 없음"을 그린다', async ({ page }) => {
    await openLoggedIn(page, '/privacy-incidents/1', {
      reauthenticated: true,
      superAdmin: false,
      permissions: ['members:VIEW'],
    });
    await expect(h1(page, '접근 권한이 없습니다')).toBeVisible();
  });
});

test.describe('유출 통지문 작성', () => {
  const PATH = '/privacy-incidents/1/notice-draft';

  test('키보드만으로 모르는 것을 두고 초안을 만들고, 빠진 항목을 채워 저장한다', async ({
    page,
  }) => {
    await openLoggedIn(page, PATH, { reauthenticated: true });
    await expect(h1(page, '통지문 작성')).toBeVisible();
    // 개인정보가 어떻게 되었는지만 답하면 나머지는 답하지 않아도 다음 단계로 간다
    const type = main(page).getByRole('radio', { name: '유출', exact: true });
    await tabTo(page, type);
    await page.keyboard.press('Space');
    await expect(type).toBeChecked();
    const next = main(page).getByRole('button', { name: '다음: 통지문 확인' });
    await tabTo(page, next);
    await page.keyboard.press('Enter');
    await expect(
      main(page).getByRole('heading', { name: '2단계: 통지문 확인·수정' }),
    ).toBeFocused();
    await expect(main(page)).toContainText('유출된 개인정보의 항목은 아직 확인하지 못했습니다.');

    // 누락된 법정 항목의 이름을 누르면 그 칸으로 간다
    const missing = main(page).locator('[data-kasl-draft-missing]');
    await expect(missing.getByRole('listitem')).toHaveCount(1);
    await tabTo(page, missing.getByRole('button').or(missing.getByRole('link')).first());
    await page.keyboard.press('Enter');
    const response = main(page).getByRole('textbox', { name: /대응조치와 피해 구제절차/ });
    await expect(response).toBeFocused();
    await response.fill('첨부파일의 공개 설정을 고쳤습니다.');
    const mail = main(page).getByRole('region', { name: '받는 사람이 보는 이메일' });
    await expect(mail).toContainText('첨부파일의 공개 설정을 고쳤습니다.');
    await expect(mail).not.toContainText('작성 필요');

    // 저장하지 않은 글은 테스트 발송하지 않는다. 떠나려 하면 묻는다
    const test = main(page).getByRole('button', { name: '나에게 테스트 발송' });
    await expect(test).toHaveAttribute('aria-disabled', 'true');
    await main(page).getByRole('button', { name: '저장', exact: true }).click();
    await expect(notices(page)).toContainText('통지문을 저장했습니다.');
    await expect(missing).toHaveCount(0);
    await test.click();
    await expect(main(page)).toContainText('정보주체에게는 전송되지 않았습니다.');
    // 통지로 세지 않는다
    await page.goto('/privacy-incidents/1');
    await expect(main(page).locator('[data-kasl-incident-clock="notice"]')).toHaveAttribute(
      'data-state',
      'pending',
    );
  });

  test('유출 대상마다 항목이 다르면 통지문을 탭으로 나누고, 고른 탭이 주소에 남는다', async ({
    page,
  }) => {
    await openLoggedIn(page, PATH, { reauthenticated: true });
    const [forms, members] = ['FORM_SUBMITTERS', 'MEMBERS'].map((group) =>
      main(page).locator(`[data-kasl-draft-group="${group}"]`),
    ) as [Locator, Locator];
    await main(page).getByRole('radio', { name: '유출', exact: true }).check();
    await forms.getByRole('checkbox', { name: '이름', exact: true }).check();
    await members.getByRole('checkbox', { name: '첫 번째 유출 대상과 같음' }).uncheck();
    await members.getByRole('checkbox', { name: '비밀번호', exact: true }).check();
    await main(page)
      .getByRole('checkbox', { name: /^수사기관에/ })
      .check();
    await main(page).getByRole('button', { name: '다음: 통지문 확인' }).click();

    await expect(main(page).getByRole('tab')).toHaveCount(3);
    const forMembers = main(page).getByRole('tab', { name: /^회원에게/ });
    await forMembers.click();
    await expect(page).toHaveURL(/tab=MEMBERS/);
    await expect(main(page).getByRole('region', { name: '받는 사람이 보는 이메일' })).toContainText(
      '개인정보 항목은 비밀번호입니다.',
    );
    await page.reload();
    await expect(forMembers).toHaveAttribute('aria-selected', 'true');
  });
});

test.describe('axe 접근성 검사 (위반 0건): 유출 사고', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 통지문의 질문과 글, 홈페이지 게시문`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/privacy-incidents/1/notice-draft', { reauthenticated: true });
      await present(page, 'main [data-kasl-draft-known]');
      await expectNoViolations(page);
      await writeNotice(page);
      await present(page, 'main [data-kasl-mail-preview="ready"]');
      await expectNoViolations(page);
      await page.getByRole('tab', { name: '홈페이지 게시문' }).click();
      await page.getByRole('button', { name: '홈페이지 게시문 만들기' }).click();
      await present(page, 'main [data-kasl-mail-preview="ready"]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 사고 목록, 사고 열기의 입력 오류`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/privacy-incidents', { reauthenticated: true });
      await present(page, 'main table tbody tr');
      await expectNoViolations(page);

      await page.goto('/privacy-incidents/new');
      await present(page, 'main form');
      await page.locator('main form button[type="submit"]').click();
      await present(page, 'main [aria-invalid="true"]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 사고 상세(기한, 종결할 수 없는 까닭)와 게시 기록 대화상자`, async ({
      page,
    }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/privacy-incidents/1', { reauthenticated: true });
      await present(page, 'main [data-kasl-incident-close-blockers]');
      await expectNoViolations(page);

      await page.locator('main button', { hasText: '신고 기록 수정' }).click();
      await present(page, 'main input[name="reportStatus"]');
      await expectNoViolations(page);

      await page.locator('main button', { hasText: '홈페이지 게시 기록' }).click();
      await present(page, '[role="dialog"] form');
      await page.locator('[role="dialog"] button[type="submit"]').click();
      await present(page, '[role="dialog"] [aria-invalid="true"]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 폼 제출자 메일 통지의 미리 보기와 확인 대화상자`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/privacy-incidents/1', { reauthenticated: true });
      await writeNoticeThenOpen(page, 1, '/privacy-incidents/1/form-notices');
      await present(page, 'main form');
      await chooseForms(page);
      await page.locator('main button', { hasText: '받는 사람 수와 이메일 확인' }).click();
      await present(page, 'main [aria-invalid="true"]');
      await expectNoViolations(page);

      await page.locator('main input[value="applicantEmail"]').check();
      await page.locator('main button', { hasText: '통지 보내기' }).click();
      await present(page, '[role="alertdialog"] input[type="checkbox"]');
      await expectNoViolations(page);
    });
  }

  for (const path of [
    '/privacy-incidents',
    '/privacy-incidents/new',
    '/privacy-incidents/1',
    '/privacy-incidents/1/notice-draft',
    '/privacy-incidents/1/form-notices',
  ]) {
    test(`좁은 화면(320px) ${path}: 페이지 가로 스크롤이 없고 위반이 없다`, async ({ page }) => {
      await page.setViewportSize({ width: 320, height: 800 });
      await openForAxe(page, path, { reauthenticated: true });
      await present(
        page,
        'main table tbody tr, main form, main dl, main [data-kasl-incident-summary]',
      );

      expect(
        await page.evaluate(
          () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
        ),
      ).toBeLessThanOrEqual(0);
      await expectNoViolations(page);
    });
  }
});
