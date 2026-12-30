import type { Locator, Page } from '@playwright/test';
import { chooseOption } from '../../select-helpers.ts';
import { ADMIN, expect, h1, loginAsAdmin, main, test } from '../helpers.ts';
import {
  confirmPolicy,
  discardLeftovers,
  enforce,
  koreanDate,
  openEnforce,
} from '../policy-enforce.ts';

/*
 * 처리방침 도우미의 국외 이전 답이 문의 양식의 안내와 동의를 정하는지 실제 서버로 본다: 답은 저장한 때가 아니라 처리방침을 시행한 때부터 양식에
 * 적용되고, 양식을 연 사이에 새 버전이 시행되면 입력한 값을 둔 채 바뀐 안내로 다시 동의받는다.
 * 시행한 버전은 지울 수 없어 같은 DB로 나중에 도는 둘째 구성에 둔다. 끝에는 국외 이전이 없는 버전을 다시 시행해 둔다.
 */

const TITLE = '개인정보 처리방침';

const QUESTIONS = [
  'overseas-backup',
  'overseas-hosting',
  'overseas-relay',
  'overseas-mail',
  'overseas-other',
] as const;
type Question = (typeof QUESTIONS)[number];

interface Recipient {
  /** 답할 선택(질문 안에서 몇 번째 라디오 묶음인지). 접속기록은 백업 질문의 둘째 묶음이다 */
  group: number;
  name: string;
  contact: string;
  /** 화면에 보이는 나라 이름 */
  country: string;
  retention: string;
  retentionEn?: string | undefined;
}

const NOTICE = '[data-kasl-form-transfer]';
const TRANSFER = /개인정보의 국외 이전에 동의합니다/;

const block = (page: Page, id: Question): Locator =>
  main(page).locator(`[data-kasl-policy-question="${id}"]`);

/** 국외 이전 질문 다섯 개에 답하고 저장한다. 주지 않은 질문은 모두 "아니요"다 */
async function answer(page: Page, yes: Partial<Record<Question, Recipient>>): Promise<void> {
  await page.goto(
    `${ADMIN}/policy-documents/questions?kind=PRIVACY_POLICY&question=overseas-backup`,
  );
  await expect(h1(page, '개인정보 처리방침 초안 작성 도우미')).toBeVisible();
  await expect(block(page, 'overseas-backup')).toBeVisible();
  for (const id of QUESTIONS) {
    if ((await block(page, id).count()) === 0) {
      await page.getByRole('button', { name: '다음 단계' }).click();
      await expect(block(page, id)).toBeVisible();
    }
    const groups = id === 'overseas-backup' ? 2 : 1;
    for (let group = 0; group < groups; group++) {
      const no = block(page, id).getByRole('radio', { name: '아니요', exact: true }).nth(group);
      await no.check();
    }
    const recipient = yes[id];
    if (recipient === undefined) continue;
    await block(page, id)
      .getByRole('radio', { name: '예', exact: true })
      .nth(recipient.group)
      .check();
    await block(page, id).getByRole('button', { name: /추가$/u }).click();
    const dialog = page.getByRole('dialog');
    const cell = (name: RegExp) => dialog.getByRole('textbox', { name });
    await cell(/^받는 업체의 이름/u).fill(recipient.name);
    await cell(/^받는 업체의 연락처/u).fill(recipient.contact);
    await chooseOption(dialog.getByRole('combobox', { name: /^받는 나라/u }), {
      label: recipient.country,
    });
    await cell(/^받는 업체가 보관하는 기간(?! \(영어\))/u).fill(recipient.retention);
    if (recipient.retentionEn !== undefined) {
      await cell(/^받는 업체가 보관하는 기간 \(영어\)/u).fill(recipient.retentionEn);
    }
    await dialog.getByRole('button', { name: '표에 추가' }).click();
    await expect(block(page, id).getByRole('rowheader', { name: recipient.name })).toBeVisible();
  }
  await page.getByRole('button', { name: '임시 저장' }).click();
  await expect(main(page)).toContainText('답변을 저장했습니다');
}

/**
 * 지금 버전을 바탕으로 새 버전을 만들어 오늘 시행한다. 양식이 읽는 것은 본문이 아니라 답이라 본문은 그대로 두고, 그래서 시행 화면이 묻는
 * 것에는 확인했다고 답한다. `look`는 시행 화면의 국외 이전 안내를 본다
 */
async function enforceCopy(page: Page, look?: (notice: Locator) => Promise<void>): Promise<void> {
  await page.goto(`${ADMIN}/policy-documents`);
  await page
    .getByRole('button', { name: `${TITLE}: 새 버전 만들기(지금 버전을 바탕으로)` })
    .click();
  await expect(h1(page, new RegExp(`^${TITLE} 버전 \\d+$`))).toBeVisible();
  await page.goto(`${ADMIN}/policy-documents`);
  await openEnforce(page, TITLE);
  const overseas = main(page).locator('[data-kasl-policy-overseas-check]');
  await expect(overseas).toBeVisible();
  await look?.(overseas);
  await page.getByRole('textbox', { name: '시행일' }).fill(koreanDate());
  await confirmPolicy(page, 'E2E: 국외 이전의 답 변경');
  await enforce(page, TITLE);
}

/** 문의 양식의 필수 칸을 채운다. 동의는 하지 않는다 */
async function fillInquiry(visitor: Page, name: string): Promise<void> {
  const form = main(visitor);
  await form.getByLabel(/^이름/).fill(name);
  await form.getByLabel(/^이메일/).fill(`overseas-${Date.now().toString(36)}@example.org`);
  await chooseOption(form.getByRole('combobox', { name: /^문의 종류/ }), 'partnership');
  await form.getByLabel(/^제목( \(필수\))?$/).fill('강의실 대여 문의');
  await form.getByLabel(/^문의 내용/).fill('강의실을 빌릴 수 있는지 궁금합니다.');
  await form.getByLabel(/^만 14세 이상입니다/).check();
}

const BACKUP: Recipient = {
  group: 0,
  name: 'Example Storage, Inc.',
  contact: 'privacy@storage.example',
  country: '미국',
  retention: '백업마다 60일',
  retentionEn: 'Up to 60 days per backup',
};

test('국외 이전의 답: 시행한 처리방침이 문의 양식의 안내와 동의를 정하고, 양식을 연 사이에 바뀌면 다시 동의받는다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(300_000);
  await loginAsAdmin(page, signedIn);
  await discardLeftovers(page, '/policy-documents', TITLE);
  const context = await browser.newContext({ locale: 'ko-KR' });
  const visitor = await context.newPage();
  const form = main(visitor);
  const done = form.getByRole('heading', { name: '접수했습니다' });

  await test.step('해외로 보내는 것이 없으면 양식에 안내와 체크박스가 없고, 그대로 접수된다', async () => {
    await answer(page, {});
    await enforceCopy(page, async (overseas) => {
      await expect(overseas).toContainText('해외로 보내는 개인정보가 없다고 답했습니다.');
    });
    await visitor.goto('/contact');
    await fillInquiry(visitor, '김민지');
    await expect(visitor.locator(NOTICE)).toHaveCount(0);
    await expect(form.getByLabel(TRANSFER)).toHaveCount(0);
    await form.getByLabel(/개인정보 수집·이용에 동의합니다/).check();
    await form.getByRole('button', { name: '보내기' }).click();
    await expect(done).toBeVisible();
  });

  await test.step('답을 저장하기만 하면 양식은 그대로이고, 시행하면 다시 동의받는다', async () => {
    await answer(page, { 'overseas-backup': BACKUP });
    await visitor.goto('/contact');
    await expect(form.getByRole('button', { name: '보내기' })).toBeVisible();
    await expect(visitor.locator(NOTICE)).toHaveCount(0);
    await fillInquiry(visitor, '이하늘');
    await form.getByLabel(/개인정보 수집·이용에 동의합니다/).check();

    await enforceCopy(page, async (overseas) => {
      await expect(overseas.getByRole('row').nth(1)).toContainText('Example Storage, Inc.');
      await expect(overseas).toContainText(
        '문의하기: 방문자에게 안내하고 국외 이전 동의를 받습니다.',
      );
    });

    await form.getByRole('button', { name: '보내기' }).click();
    await expect(visitor.locator('[data-kasl-policy-changed]')).toBeFocused();
    await expect(done).toHaveCount(0);
    await expect(form.getByLabel(/^이름/)).toHaveValue('이하늘');
    await expect(form.getByLabel(/^문의 내용/)).toHaveValue('강의실을 빌릴 수 있는지 궁금합니다.');
    await expect(form.getByLabel(/개인정보 수집·이용에 동의합니다/)).not.toBeChecked();
    await expect(form.getByLabel(TRANSFER)).not.toBeChecked();
    const notice = visitor.locator(NOTICE);
    await expect(notice).toContainText('Example Storage, Inc. (privacy@storage.example)');
    await expect(notice).toContainText('미국');
    await expect(notice).toContainText('백업마다 60일');

    // 국외 이전에 동의하지 않으면 접수하지 않는다
    await form.getByLabel(/개인정보 수집·이용에 동의합니다/).check();
    await form.getByRole('button', { name: '보내기' }).click();
    await expect(form.getByLabel(TRANSFER)).toBeFocused();
    await expect(done).toHaveCount(0);
    await form.getByLabel(TRANSFER).check();
    await form.getByRole('button', { name: '보내기' }).click();
    await expect(done).toBeVisible();
  });

  await test.step('영어 화면의 안내는 영어로 나온다', async () => {
    await visitor.goto('/en/contact');
    const notice = visitor.locator(NOTICE);
    await expect(notice).toContainText('Example Storage, Inc. (privacy@storage.example)');
    await expect(notice).toContainText('United States');
    await expect(notice).toContainText('Up to 60 days per backup');
    await expect(notice).not.toContainText(/[가-힣]/);
  });

  await test.step('접속기록만 해외에 보관하면 양식에는 안내하지 않는다', async () => {
    await answer(page, { 'overseas-backup': { ...BACKUP, group: 1, retentionEn: undefined } });
    await enforceCopy(page, async (overseas) => {
      await expect(overseas).toContainText('양식에는 안내가 표시되지 않습니다.');
    });
    await visitor.goto('/contact');
    await expect(form.getByRole('button', { name: '보내기' })).toBeVisible();
    await expect(visitor.locator(NOTICE)).toHaveCount(0);
  });

  await test.step('이메일만 해외에서 보내면 답변하는 문의 양식에 안내한다', async () => {
    await answer(page, {
      'overseas-mail': { ...BACKUP, name: 'Example Mail, Inc.', retention: '발송 후 30일' },
    });
    await enforceCopy(page);
    await visitor.goto('/contact');
    const notice = visitor.locator(NOTICE);
    await expect(notice).toContainText('Example Mail, Inc.');
    await expect(notice).toContainText('발송 후 30일');
    await expect(form.getByLabel(TRANSFER)).toBeVisible();
  });

  await test.step('다른 테스트를 위해 국외 이전이 없는 버전을 시행해 둔다', async () => {
    await answer(page, {});
    await enforceCopy(page);
    await visitor.goto('/contact');
    await expect(form.getByRole('button', { name: '보내기' })).toBeVisible();
    await expect(visitor.locator(NOTICE)).toHaveCount(0);
  });
  await context.close();
});
