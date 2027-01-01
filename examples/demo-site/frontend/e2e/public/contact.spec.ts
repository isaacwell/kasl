import { type Page, expect, test } from '@playwright/test';
import {
  SITE,
  type Theme,
  expectNoViolations,
  h1,
  liveRegion,
  main,
  mainNav,
  open,
  openForAxe,
  tabTo,
  watch,
} from './helpers.ts';
import { chooseOption } from '../select-helpers.ts';

/*
 * 공개 폼: 문의하기. 항목과 개인정보 안내·동의는 서버의 폼 정의로 그린다.
 * 가짜 서버의 `contact` 폼은 항목 종류 여섯 가지(제목 포함 일곱 칸)와 확인·동의 체크박스 셋을 갖는다.
 */

const field = (page: Page, name: string | RegExp) => main(page).getByLabel(name);
const submit = (page: Page) => main(page).getByRole('button', { name: '보내기' });
const FOURTEEN = /^만 14세 이상입니다/;
const COLLECTION = /개인정보 수집·이용에 동의합니다/;
const TRANSFER = /개인정보의 국외 이전에 동의합니다/;

interface Submission {
  id: number;
  status: string;
}

/** 가짜 서버에 쌓인 접수 건수(관리자 API로 읽는다) */
async function received(page: Page): Promise<number> {
  const response = await page.request.get('/api/admin/forms/contact/submissions?size=100');
  expect(response.status()).toBe(200);
  return ((await response.json()) as { items: Submission[]; totalItems: number }).totalItems;
}

/** 필수 항목과 동의를 키보드로 채운다 */
async function fill(page: Page): Promise<void> {
  await tabTo(page, field(page, /^이름/));
  await page.keyboard.type('김민지');
  await page.keyboard.press('Tab');
  await page.keyboard.type('visitor@example.org');
  await page.keyboard.press('Tab');
  await page.keyboard.type('010-0000-0000');
  await page.keyboard.press('Tab');
  await chooseOption(main(page).getByRole('combobox', { name: /^문의 종류/ }), 'partnership');
  await page.keyboard.press('Tab');
  await page.keyboard.type('강의실 대여 문의');
  await page.keyboard.press('Tab');
  await page.keyboard.type('강의실을 빌릴 수 있는지 궁금합니다.');
}

test.describe('화면 구조', () => {
  test('문의하기', async ({ page }) => {
    await open(page, '/contact');

    await expect(main(page)).toMatchAriaSnapshot(`
      - heading "문의하기" [level=1]
      - paragraph
      - text: 이름 (필수)
      - textbox "이름 (필수)"
      - text: 이메일 (필수)
      - textbox "이메일 (필수)"
      - text: 전화번호(전화로도 답을 받고 싶을 때만) (선택)
      - paragraph: 입력하면 전화로도 연락드릴 수 있습니다. 이메일로만 답을 받으려면 비워 두세요.
      - textbox "전화번호(전화로도 답을 받고 싶을 때만) (선택)"
      - text: 문의 종류 (필수)
      - combobox "문의 종류 (필수)"
      - text: 제목 (필수)
      - paragraph: 이름·연락처 같은 개인정보는 적지 마세요. 제목은 담당자가 보는 문의 목록에 그대로 보입니다.
      - textbox "제목 (필수)"
      - text: 문의 내용 (필수)
      - textbox "문의 내용 (필수)"
      - heading "개인정보 수집·이용 안내" [level=2]
      - term: 수집 항목
      - definition: 이름, 이메일, 전화번호(전화로도 답을 받고 싶을 때만)
      - term: 수집·이용 목적
      - definition: 문의 확인과 답변
      - term: 보유 기간
      - definition: 1년
      - paragraph
      - paragraph:
        - link "개인정보 처리방침 보기 (새 창)"
      - checkbox "만 14세 이상입니다 (필수)"
      - text: 만 14세 이상입니다 (필수)
      - paragraph: /만 14세가 되지 않았으면 이 양식을 보내지 말고 보호자와 함께/
      - checkbox "개인정보 수집·이용에 동의합니다 (필수)"
      - text: 개인정보 수집·이용에 동의합니다 (필수)
      - heading "개인정보의 국외 이전 안내" [level=2]
      - paragraph: 이 양식에 입력하신 정보는 아래와 같이 해외로 보내집니다.
      - term: 받는 곳(연락처)
      - definition: Example Mail, Inc. (privacy@mail.example.com)
      - term: 받는 나라
      - definition: 미국
      - term: 보내는 정보
      - definition: 답변을 알리는 이메일을 받는 주소(이메일)와 이메일 내용
      - term: 보내는 시기와 방법
      - definition: 이메일을 보낼 때마다 네트워크로 전송
      - term: 받는 곳의 이용 목적
      - definition: 이메일 발송
      - term: 받는 곳의 보유·이용 기간
      - definition: 발송 후 30일
      - paragraph
      - checkbox "개인정보의 국외 이전에 동의합니다 (필수)"
      - text: 개인정보의 국외 이전에 동의합니다 (필수)
      - button "보내기"
    `);
    await expect(page).toHaveTitle(`문의하기 - ${SITE}`);
  });
});

test('새 창 링크의 아이콘은 어느 폭에서 줄이 바뀌어도 마지막 낱말과 같은 줄에 있다', async ({
  page,
}) => {
  await open(page, '/contact');
  const link = main(page).getByRole('link', { name: '개인정보 처리방침 보기 (새 창)' });
  await expect(link).toBeVisible();

  const result = await link.evaluate((anchor) => {
    const box = anchor.parentElement;
    const icon = anchor.querySelector('svg');
    const text = [...anchor.childNodes].find((node) => node.nodeType === Node.TEXT_NODE);
    if (box === null || icon === null || text === undefined) {
      throw new Error('링크의 글이나 아이콘이 없습니다');
    }
    const length = text.textContent?.length ?? 0;
    const last = document.createRange();
    last.setStart(text, length - 1);
    last.setEnd(text, length);
    const whole = document.createRange();
    whole.selectNodeContents(text);
    const apart: number[] = [];
    let wrapped = 0;
    for (let width = 80; width <= 320; width += 2) {
      box.style.width = `${String(width)}px`;
      const word = last.getBoundingClientRect();
      const mark = icon.getBoundingClientRect();
      const middle = (mark.top + mark.bottom) / 2;
      if (middle < word.top || middle > word.bottom) {
        apart.push(width);
      }
      if (whole.getClientRects().length > 1) {
        wrapped += 1;
      }
    }
    return { apart, wrapped };
  });

  expect(result.wrapped).toBeGreaterThan(0);
  expect(result.apart).toEqual([]);
});

test('제목 칸의 도움말: 레이블 아래에 글로 보이고 입력란의 설명으로 읽힌다. 오류가 나면 오류와 함께 읽힌다', async ({
  page,
}) => {
  await open(page, '/contact');

  const help = main(page).getByText(
    '이름·연락처 같은 개인정보는 적지 마세요. 제목은 담당자가 보는 문의 목록에 그대로 보입니다.',
  );
  await expect(help).toBeVisible();
  const title = field(page, /^제목/);
  await expect(title).toHaveAccessibleDescription(
    '이름·연락처 같은 개인정보는 적지 마세요. 제목은 담당자가 보는 문의 목록에 그대로 보입니다.',
  );
  // 레이블 → 도움말 → 입력란 순서로 놓인다
  const helpBox = await help.boundingBox();
  const titleBox = await title.boundingBox();
  expect(helpBox !== null && titleBox !== null && helpBox.y < titleBox.y).toBe(true);

  await submit(page).click();
  await expect(title).toHaveAttribute('aria-invalid', 'true');
  await expect(title).toHaveAccessibleDescription(
    '제목: 내용을 입력해 주세요. 이름·연락처 같은 개인정보는 적지 마세요. 제목은 담당자가 보는 문의 목록에 그대로 보입니다.',
  );
});

test.describe('보내기 (키보드만으로)', () => {
  test('채우고 동의하면 접수되고, 완료 안내로 초점이 간다', async ({ page }) => {
    const problems = watch(page);
    await open(page, '/contact');
    const before = await received(page);
    await fill(page);

    // 확인·동의 체크박스는 처음에 꺼져 있다
    await expect(field(page, FOURTEEN)).not.toBeChecked();
    await expect(field(page, COLLECTION)).not.toBeChecked();
    await expect(field(page, TRANSFER)).not.toBeChecked();
    await tabTo(page, field(page, FOURTEEN));
    await expect(field(page, FOURTEEN)).toHaveAccessibleDescription(
      /보호자\(법정대리인\)의 동의가 있어야 합니다.*전화 02-0000-0000/,
    );
    await page.keyboard.press('Space');
    await tabTo(page, field(page, COLLECTION));
    await page.keyboard.press('Space');
    await tabTo(page, field(page, TRANSFER));
    await page.keyboard.press('Space');
    await tabTo(page, submit(page));
    await page.keyboard.press('Enter');

    const done = main(page).getByRole('heading', { name: '접수했습니다' });
    await expect(done).toBeFocused();
    await expect(liveRegion(page)).toHaveText('접수했습니다');
    await expect(main(page).getByText(/에 접수했습니다\.$/)).toBeVisible();
    // 답변하는 폼(1:1 문의)이라 답변을 메일로 알린다고 덧붙이고, 오타를 알아보게 적은 주소를 그대로 보인다
    await expect(page.locator('[data-kasl-form-reply-to]')).toHaveText(
      '답변이 등록되면 이 주소로 알려 드립니다: visitor@example.org',
    );
    await expect(main(page).getByText(/주소가 틀렸다면 답변을 받을 수 없으니/)).toBeVisible();
    // 답변 링크 다시 받기는 언제 쓰는지와 함께 맨 아래에 있다
    await expect(page.locator('[data-kasl-form-reply-link]')).toContainText(
      '답변 알림 이메일을 분실했다면 답변 보는 링크 다시 받기',
    );
    // 폼은 사라지고 완료 안내만 남는다
    await expect(submit(page)).toHaveCount(0);
    expect(await received(page)).toBe(before + 1);
    // 제출은 CSRF 토큰을 받아 보낸다
    expect(problems.apiCalls).toContain('/api/public/csrf-token');
    expect(problems.errors).toEqual([]);

    // 새로 작성하기: 빈 폼으로 돌아온다
    await main(page).getByRole('button', { name: '새로 작성하기' }).click();
    await expect(field(page, /^이름/)).toHaveValue('');
    await expect(field(page, COLLECTION)).not.toBeChecked();
  });

  test('비우고 보내면 칸 옆에 고칠 방법이 나오고, 첫 오류 칸으로 초점이 간다', async ({ page }) => {
    await open(page, '/contact');
    const before = await received(page);

    await tabTo(page, submit(page));
    await page.keyboard.press('Enter');

    const name = field(page, /^이름/);
    await expect(name).toBeFocused();
    await expect(name).toHaveAttribute('aria-invalid', 'true');
    await expect(name).toHaveAccessibleDescription('이름: 내용을 입력해 주세요.');
    await expect(field(page, /^문의 종류/)).toHaveAccessibleDescription(
      '문의 종류: 하나를 선택해 주세요.',
    );
    // 동의하지 않으면 보낼 수 없고, 다른 연락 방법을 알려 준다
    await expect(field(page, TRANSFER)).toHaveAccessibleDescription(
      /국외 이전에 동의해야 보낼 수 있습니다.*전화 02-0000-0000/,
    );
    await expect(
      liveRegion(page).or(page.locator('[data-kasl-live] [role="alert"]')),
    ).toContainText([/오류가 8개 있습니다/]);
    expect(await received(page)).toBe(before);

    // 값을 고치면 그 칸의 오류만 사라지고 입력한 값은 남는다
    await page.keyboard.type('김민지');
    await expect(name).not.toHaveAttribute('aria-invalid');
    await expect(field(page, /^이메일/)).toHaveAttribute('aria-invalid', 'true');
    await expect(name).toHaveValue('김민지');
  });

  test('틀린 이메일: 칸 옆에 예시와 함께 알린다', async ({ page }) => {
    await open(page, '/contact');
    await fill(page);
    await field(page, /^이메일/).fill('visitor');
    await field(page, FOURTEEN).check();
    await field(page, COLLECTION).check();
    await field(page, TRANSFER).check();

    await submit(page).click();

    await expect(field(page, /^이메일/)).toBeFocused();
    await expect(field(page, /^이메일/)).toHaveAccessibleDescription(
      '이메일 주소를 확인해 주세요. 예: name@example.org',
    );
  });

  test('서버가 돌려준 검증 오류도 같은 칸 옆에 보인다', async ({ page }) => {
    await open(page, '/contact');
    await fill(page);
    // 화면의 검사는 통과하지만 서버는 거부하는 전화번호
    await field(page, /^전화번호/).fill('전화 주세요');
    await field(page, FOURTEEN).check();
    await field(page, COLLECTION).check();
    await field(page, TRANSFER).check();

    await submit(page).click();

    await expect(field(page, /^전화번호/)).toBeFocused();
    await expect(field(page, /^전화번호/)).toHaveAccessibleDescription(
      '전화번호를 확인해 주세요. 입력하면 전화로도 연락드릴 수 있습니다. 이메일로만 답을 받으려면 비워 두세요.',
    );
    // 입력한 값은 그대로다
    await expect(field(page, /^이름/)).toHaveValue('김민지');
  });

  test('횟수 제한(429): 기다릴 시간을 알리고 입력한 값은 그대로 둔다', async ({ page }) => {
    await open(page, '/contact', { formRateLimited: 1 });
    await fill(page);
    await field(page, FOURTEEN).check();
    await field(page, COLLECTION).check();
    await field(page, TRANSFER).check();

    await submit(page).click();

    await expect(main(page).getByRole('alert')).toHaveText(
      '요청이 많아 접수하지 못했습니다. 2분쯤 뒤에 다시 보내 주세요. 입력한 내용은 그대로 있습니다.',
    );
    await expect(field(page, /^이름/)).toHaveValue('김민지');

    // 다시 보내면 접수된다
    await submit(page).click();
    await expect(main(page).getByRole('heading', { name: '접수했습니다' })).toBeFocused();
  });

  test('응답을 받지 못해 다시 보내도 한 번만 접수된다: 같은 화면의 제출은 같은 키를 보낸다', async ({
    page,
  }) => {
    await open(page, '/contact');
    const before = await received(page);
    await fill(page);
    await field(page, FOURTEEN).check();
    await field(page, COLLECTION).check();
    await field(page, TRANSFER).check();

    // 첫 제출은 서버에 닿지만 응답이 끊긴다
    const keys: unknown[] = [];
    await page.route('**/api/public/forms/contact/submissions', async (route) => {
      keys.push((route.request().postDataJSON() as Record<string, unknown>)['idempotencyKey']);
      if (keys.length === 1) {
        await route.fetch();
        await route.abort('failed');
        return;
      }
      await route.continue();
    });
    await submit(page).click();
    await expect(main(page).getByRole('alert')).toHaveText(
      '접수됐는지 확인하지 못했습니다. 잠시 뒤에 다시 보내 주세요. 이미 접수됐더라도 두 번 접수되지 않습니다. 입력한 내용은 그대로 있습니다.',
    );
    await expect(field(page, /^이름/)).toHaveValue('김민지');
    expect(await received(page)).toBe(before + 1);

    await submit(page).click();
    await expect(main(page).getByRole('heading', { name: '접수했습니다' })).toBeFocused();
    expect(keys).toHaveLength(2);
    expect(typeof keys[0]).toBe('string');
    expect(keys[1]).toBe(keys[0]);
    expect(await received(page)).toBe(before + 1);

    // [새로 작성하기]는 새 제출이다: 키가 바뀐다
    await main(page).getByRole('button', { name: '새로 작성하기' }).click();
    await fill(page);
    await field(page, FOURTEEN).check();
    await field(page, COLLECTION).check();
    await field(page, TRANSFER).check();
    await submit(page).click();
    await expect(main(page).getByRole('heading', { name: '접수했습니다' })).toBeFocused();
    expect(keys).toHaveLength(3);
    expect(keys[2]).not.toBe(keys[0]);
    expect(await received(page)).toBe(before + 2);
  });
});

test.describe('쓰던 문의를 두고 떠날 때', () => {
  const MESSAGE = '아직 보내지 않았습니다. 이 화면에서 나가면 이 양식에 입력한 내용이 삭제됩니다.';
  const back = (page: Page) =>
    page.evaluate(() => {
      history.back();
    });
  const leaving = (page: Page) => page.getByRole('alertdialog');

  /** 다른 화면에서 들어온다: 뒤로 가기가 화면 안의 이동이다 */
  async function enter(page: Page): Promise<void> {
    await open(page, '/about');
    await page.locator('a[href="/contact"]').first().click();
    await expect(h1(page, '문의하기')).toBeFocused();
    await expect(field(page, /^이름/)).toBeVisible();
  }

  test('적은 내용이 없으면 묻지 않고 뒤로 간다', async ({ page }) => {
    await enter(page);
    await back(page);
    await expect(page).toHaveURL(/\/about$/);
    await expect(leaving(page)).toHaveCount(0);
  });

  test('적은 내용이 있으면 뒤로 가기와 메뉴에서 묻는다. 계속 작성하면 쓰던 칸으로 돌아오고, 나가면 떠난다', async ({
    page,
  }) => {
    const problems = watch(page);
    await enter(page);
    const message = field(page, /^문의 내용/);
    await message.fill('강의실을 빌릴 수 있는지 궁금합니다.');

    await back(page);
    await expect(leaving(page)).toContainText(MESSAGE);
    await expect(leaving(page).getByRole('button', { name: '계속 작성' })).toBeFocused();
    await expectNoViolations(page);
    await page.keyboard.press('Escape');
    await expect(leaving(page)).toHaveCount(0);
    await expect(message).toBeFocused();
    await expect(message).toHaveValue('강의실을 빌릴 수 있는지 궁금합니다.');
    await expect(page).toHaveURL(/\/contact$/);

    const menu = mainNav(page).getByRole('link', { name: '인사말' });
    // 메뉴는 폼보다 앞에 있다. 앞으로만 가면 Firefox는 문서 끝을 지난 뒤 처음이 아니라 글을 쓰던 칸에서 다시 시작한다
    await tabTo(page, menu, 'Shift+Tab');
    await page.keyboard.press('Enter');
    await expect(leaving(page)).toContainText(MESSAGE);
    await page.keyboard.press('Enter');
    await expect(leaving(page)).toHaveCount(0);
    await expect(menu).toBeFocused();

    await page.keyboard.press('Enter');
    await leaving(page).getByRole('button', { name: '나가기' }).click();
    await expect(h1(page, '재단 소개')).toBeFocused();
    await expect(leaving(page)).toHaveCount(0);
    expect(problems.errors).toEqual([]);
  });

  test('새로 고침은 적은 내용이 있을 때만 브라우저가 묻고, 보낸 뒤에는 새로 고침도 뒤로 가기도 묻지 않는다', async ({
    page,
  }) => {
    const asked: string[] = [];
    page.on('dialog', (dialog) => {
      asked.push(dialog.type());
      void dialog.dismiss();
    });
    await enter(page);
    await page.reload();
    expect(asked).toEqual([]);
    await fill(page);
    // 머무르겠다고 답하면 이동이 끊긴다
    await page.reload({ timeout: 2_000 }).catch(() => undefined);
    expect(asked).toEqual(['beforeunload']);
    await expect(field(page, /^이름/)).toHaveValue('김민지');

    await field(page, FOURTEEN).check();
    await field(page, COLLECTION).check();
    await field(page, TRANSFER).check();
    await submit(page).click();
    await expect(main(page).getByRole('heading', { name: '접수했습니다' })).toBeFocused();
    await back(page);
    await expect(page).toHaveURL(/\/about$/);
    await expect(leaving(page)).toHaveCount(0);
    expect(asked).toEqual(['beforeunload']);
  });
});

test('사람에게 보이지 않는 칸은 Tab과 화면 낭독기에서 빠져 있다', async ({ page }) => {
  await open(page, '/contact');
  const honeypot = page.locator('input[name="website"]');

  await expect(honeypot).toHaveAttribute('tabindex', '-1');
  await expect(honeypot).not.toBeInViewport();
  expect(
    await honeypot.evaluate((element) => element.closest('[aria-hidden="true"]') !== null),
  ).toBe(true);
  // 이름으로 찾는 입력에는 잡히지 않는다
  await expect(page.getByRole('textbox', { name: '이 입력란은 비워 두세요' })).toHaveCount(0);
});

test('영어판: 폼의 문구와 오류가 영어로 나온다', async ({ page }) => {
  await open(page, '/en/contact');

  await expect(
    main(page).getByRole('heading', { level: 1, name: 'Contact us', exact: true }),
  ).toBeVisible();
  await expect(main(page).getByLabel(/^Name/)).toBeVisible();
  await expect(
    main(page).getByRole('heading', { name: 'How we use your personal information' }),
  ).toBeVisible();
  await expect(main(page).getByRole('link', { name: 'Read the privacy policy' })).toHaveAttribute(
    'href',
    '/en/privacy',
  );
  await main(page).getByRole('button', { name: 'Send' }).click();
  await expect(main(page).getByLabel(/^Name/)).toHaveAccessibleDescription('Name: enter a value.');
});

test.describe('접근성 검사 (axe)', () => {
  for (const theme of ['light', 'dark'] satisfies Theme[]) {
    test(`빈 폼 (${theme})`, async ({ page }) => {
      await openForAxe(page, '/contact', theme, {}, 'main form button[type="submit"]');
      await expectNoViolations(page);
    });

    test(`오류가 보이는 폼 (${theme})`, async ({ page }) => {
      await openForAxe(page, '/contact', theme, {}, 'main form button[type="submit"]');
      await page.locator('main form button[type="submit"]').click();
      await page.waitForFunction(
        () => document.querySelectorAll('main form [aria-invalid="true"]').length >= 8,
      );
      await expectNoViolations(page);
    });

    test(`접수 완료 (${theme})`, async ({ page }) => {
      await openForAxe(page, '/contact', theme, {}, 'main form button[type="submit"]');
      await page.locator('main form input[name="name"]').fill('김민지');
      await page.locator('main form input[name="email"]').fill('visitor@example.org');
      await chooseOption(
        page.locator('main form [role="combobox"]:has(~ input[name="topic"])'),
        'etc',
      );
      await page.locator('main form input[name="title"]').fill('견학 문의');
      await page.locator('main form textarea[name="message"]').fill('문의입니다 (테스트).');
      await page.locator('main form input[name="consent.fourteenOrOlder"]').check();
      await page.locator('main form input[name="consent.collection"]').check();
      await page.locator('main form input[name="consent.transfer"]').check();
      await page.locator('main form button[type="submit"]').click();
      await page.waitForFunction(() => document.querySelector('main form') === null);
      await expectNoViolations(page);
    });
  }
});
