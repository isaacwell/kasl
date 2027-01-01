import { type Page, expect, test } from '@playwright/test';
import {
  SITE,
  type Theme,
  expectNoHorizontalScroll,
  expectNoViolations,
  h1,
  liveRegion,
  main,
  open,
  openForAxe,
  smallTargets,
  tabTo,
  watch,
  world,
} from './helpers.ts';

/*
 * 방문자 AI(레이아웃의 버튼과 대화 창, 선택 모듈 `kasl-ai`)와 공개 상세의 "AI 번역" 표시.
 * 데모는 AI를 꺼 둔다: 가짜 서버의 처음 상태가 그렇다. 켠 상황은 `{ ai: 'on' }`으로 만든다.
 * 상태는 첫 HTML의 초기 데이터로 온다: 화면은 `GET /api/public/ai/status`를 부르지 않는다.
 * 가짜 서버는 실제 AI를 부르지 않고 질문에서 만든 정해진 글을 돌려준다.
 */

const ON = { ai: 'on' } as const;
const assistant = (page: Page) => page.locator('[data-kasl-visitor-ai]');
const toggle = (page: Page) => page.getByRole('button', { name: '챗봇에게 물어보기' });
const question = (page: Page) => page.getByRole('textbox', { name: '질문' });
const send = (page: Page) => page.getByRole('button', { name: '보내기' });
const log = (page: Page) => page.locator('[data-kasl-ai-log] > li');
const alert = (page: Page) => assistant(page).getByRole('alert');

/** 페이지를 열고 레이아웃의 버튼으로 대화 창을 펼친다 */
async function start(
  page: Page,
  patch: Parameters<typeof open>[2] = ON,
  path = '/assistant',
): Promise<void> {
  await open(page, path, patch);
  await toggle(page).click();
  await expect(toggle(page)).toHaveAttribute('aria-expanded', 'true');
}

async function ask(page: Page, text: string): Promise<void> {
  await question(page).fill(text);
  await send(page).click();
}

test.describe('방문자 AI를 켜지 않은 사이트(기본)', () => {
  test('어느 페이지에도 버튼이 없고 AI의 API를 부르지 않는다. 안내 페이지에는 문의 링크가 있다', async ({
    page,
  }) => {
    const problems = watch(page);
    await open(page, '/assistant');
    await expect(h1(page, 'AI 안내')).toBeVisible();
    await expect(page).toHaveTitle(`AI 안내 - ${SITE}`);
    await page.waitForLoadState('networkidle');

    await expect(assistant(page)).toHaveCount(0);
    await expect(main(page).getByRole('button')).toHaveCount(0);
    await expect(main(page).getByRole('link', { name: '온라인 문의하기' })).toBeVisible();
    // 첫 HTML에 상태가 없으면 방문자 AI가 없는 사이트다: 상태를 묻지 않는다
    expect(problems.apiCalls).toEqual([]);
    expect(problems.errors).toEqual([]);

    await page.goto('/about');
    await expect(h1(page, '사이트 소개')).toBeVisible();
    await page.waitForLoadState('networkidle');
    await expect(assistant(page)).toHaveCount(0);
    expect(problems.apiCalls).toEqual([]);
  });

  test('켰더라도 켠 페이지(pages)가 아니면 버튼이 없다', async ({ page }) => {
    await open(page, '/assistant', { ...ON, aiVisitorPages: ['/contact'] });
    await page.waitForLoadState('networkidle');

    await expect(assistant(page)).toHaveCount(0);
  });
});

test.describe('방문자 AI를 켠 사이트의 레이아웃', () => {
  test('모든 페이지에 버튼이 있고, 페이지가 뜰 때도 옮겨 다닐 때도 상태 API를 부르지 않는다', async ({
    page,
  }) => {
    const problems = watch(page);
    await open(page, '/about', ON);
    await expect(h1(page, '사이트 소개')).toBeVisible();

    // 저절로 펼쳐지지 않는다
    await expect(toggle(page)).toHaveAttribute('aria-expanded', 'false');
    await page.waitForLoadState('networkidle');
    expect(problems.apiCalls).toEqual([]);

    // 화면 안에서 다른 페이지로 옮겨도 그대로 있고 다시 묻지 않는다
    await page.getByRole('navigation').getByRole('link', { name: '문의하기' }).click();
    await expect(h1(page, '문의하기')).toBeVisible();
    await expect(toggle(page)).toBeVisible();
    await page.waitForLoadState('networkidle');
    expect(problems.apiCalls.filter((url) => url.startsWith('/api/public/ai/'))).toEqual([]);
    expect(problems.errors).toEqual([]);
  });

  test('없는 주소(404 HTML 템플릿)에도 상태가 실려 버튼이 보인다', async ({ page }) => {
    const problems = watch(page);
    await world(page, { reset: true, ...ON });
    const response = await page.goto('/no-such-page');
    expect(response?.status()).toBe(404);

    await expect(toggle(page)).toBeVisible();
    await page.waitForLoadState('networkidle');
    expect(problems.apiCalls).toEqual([]);
  });
});

test.describe('방문자 AI', () => {
  test('AI라는 안내, 개인정보 안내, 문의 링크가 늘 보이고 키보드만으로 묻고 답을 듣는다', async ({
    page,
  }) => {
    const problems = watch(page);
    await open(page, '/assistant', ON);

    // 페이지를 열었을 때 저절로 펼쳐지지 않고 초점을 빼앗지 않는다
    await expect(toggle(page)).toHaveAttribute('aria-expanded', 'false');
    await expect(toggle(page)).not.toBeFocused();
    await tabTo(page, toggle(page));
    await page.keyboard.press('Enter');

    // 대화 창은 버튼 바로 아래에 펼쳐진다(레이어가 아니다). 문구는 서버가 준 것이다
    await expect(toggle(page)).toHaveAttribute('aria-expanded', 'true');
    await expect(assistant(page).getByRole('heading', { level: 2, name: '챗봇' })).toBeVisible();
    await expect(assistant(page)).toContainText(
      'AI가 답변합니다. 답변이 정확하지 않을 수 있으니 중요한 내용은 직접 확인해 주세요.',
    );
    await expect(assistant(page).getByRole('link', { name: '문의하기' })).toHaveAttribute(
      'href',
      '/contact',
    );
    await expect(question(page)).toHaveAccessibleDescription(
      'Enter를 누르면 줄이 바뀝니다. 보내려면 [보내기] 버튼을 누르세요. 질문은 답변을 만들기 위해 외부 AI 서비스로 전송되므로, 이름·연락처·주민등록번호 같은 개인정보는 입력하지 마세요. 500자까지 입력할 수 있습니다. 이 대화의 남은 질문: 10개.',
    );
    // 긴 질문을 붙여 넣어도 뒤를 자르지 않는다
    await question(page).fill('가'.repeat(503));
    await expect(question(page)).toHaveValue('가'.repeat(503));
    await send(page).click();
    await expect(assistant(page)).toContainText(
      '질문이 너무 깁니다. 500자까지 입력할 수 있으니 3자를 줄여 주세요.',
    );
    await expect(log(page)).toHaveCount(0);
    await question(page).fill('');
    // 펼치면 초점이 질문 칸으로 간다
    await expect(question(page)).toBeFocused();
    await page.keyboard.type('봄 행사 참가 신청은 어떻게 하나요?');
    await page.keyboard.press('Tab');
    await expect(send(page)).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(log(page)).toHaveCount(2);
    await expect(log(page).nth(0)).toContainText('봄 행사 참가 신청은 어떻게 하나요?');
    await expect(log(page).nth(1)).toContainText('챗봇');
    await expect(log(page).nth(1)).toContainText('"봄 행사 참가 신청 안내" 글에 안내가 있습니다.');
    // 답이 다 온 뒤에 한 번 읽는다
    await expect(liveRegion(page)).toHaveText(
      'AI 답변: "봄 행사 참가 신청 안내" 글에 안내가 있습니다.',
    );
    await expect(assistant(page).getByRole('status')).toHaveText('');
    await expect(question(page)).toHaveValue('');
    await expect(question(page)).toHaveAccessibleDescription(/남은 질문: 9개\./);
    expect(problems.errors).toEqual([]);
  });

  test('버튼으로 접고 펼친다. 펼치면 초점이 질문 칸으로 간다', async ({ page }) => {
    await start(page);

    await toggle(page).click();
    await expect(toggle(page)).toHaveAttribute('aria-expanded', 'false');
    await expect(question(page)).toBeHidden();

    await toggle(page).press('Enter');
    await expect(toggle(page)).toHaveAttribute('aria-expanded', 'true');
    await expect(question(page)).toBeFocused();
  });

  test('세션 값은 브라우저에서 만든 임의 값이고 탭의 저장소에만 있다. 질문에는 CSRF 토큰이 실린다', async ({
    page,
  }) => {
    await start(page);
    const sent: { body: Record<string, unknown>; csrf: string | undefined }[] = [];
    page.on('request', (request) => {
      if (request.url().endsWith('/api/public/ai/chat')) {
        sent.push({
          body: request.postDataJSON() as Record<string, unknown>,
          csrf: request.headers()['x-xsrf-token'],
        });
      }
    });

    await ask(page, '여는 시간이 언제인가요?');
    await expect(log(page)).toHaveCount(2);
    await ask(page, '쉬는 날은요?');
    await expect(log(page)).toHaveCount(4);

    const [first, second] = sent;
    expect(first?.body['sessionId']).toMatch(/^[A-Za-z0-9-]{8,64}$/);
    expect(second?.body['sessionId']).toBe(first?.body['sessionId']);
    // 서버는 대화를 저장하지 않는다: 서명된 대화 상태를 돌려받아 다음 질문에 그대로 보낸다
    expect(first?.body).not.toHaveProperty('state');
    expect(second?.body['state']).toEqual(expect.any(String));
    // 기본 언어의 화면은 언어를 보내지 않는다
    expect(first?.body).not.toHaveProperty('locale');
    expect(first?.csrf).toBeTruthy();
    const stored = await page.evaluate(() => ({
      session: window.sessionStorage.getItem('kasl-ai-session'),
      conversation: window.sessionStorage.getItem('kasl-ai-visitor-conversation'),
      local: Object.keys(window.localStorage).filter((key) => key.includes('ai')),
    }));
    expect(stored.session).toBe(first?.body['sessionId']);
    // 대화(서명된 상태와 화면의 줄)도 탭의 저장소에만 둔다
    expect(JSON.parse(stored.conversation ?? '{}')).toMatchObject({
      state: expect.any(String),
      turns: expect.any(Array),
    });
    expect(stored.local).toEqual([]);
  });

  test('답은 꾸밈 없는 글이다: 태그가 글자로 보인다', async ({ page }) => {
    await start(page);

    await ask(page, '<b>굵게</b> <img src=x onerror=alert(1)>');

    await expect(log(page).nth(1)).toContainText(
      '"<b>굵게</b> <img src=x onerror=alert(1)>"에 대해',
    );
    await expect(log(page).locator('b, img')).toHaveCount(0);
  });

  test('개인정보로 보이는 글은 확인 없이 막고, 지우고 다시 쓰라고 칸 옆에 알린다', async ({
    page,
  }) => {
    await start(page);

    await ask(page, '제 번호는 010-1234-5678입니다. 연락 주세요.');

    await expect(question(page)).toBeFocused();
    await expect(question(page)).toHaveAccessibleDescription(
      /^개인정보로 보이는 내용이 있어 보내지 않았습니다\. 해당 부분을 삭제하고 다시 입력해 주세요\./,
    );
    await expect(page.getByRole('alertdialog')).toHaveCount(0);
    await expect(log(page)).toHaveCount(0);
    // 쓴 글은 그대로 둔다
    await expect(question(page)).toHaveValue('제 번호는 010-1234-5678입니다. 연락 주세요.');
  });

  for (const [name, patch, message, contact] of [
    [
      '분당 한도',
      { aiLimit: 'VISITOR_MINUTE' },
      '질문이 잦습니다. 잠시 후 다시 시도해 주세요.',
      false,
    ],
    [
      '하루 한도',
      { aiLimit: 'SESSION_DAY' },
      '오늘 할 수 있는 질문을 모두 사용했습니다. 내일 다시 이용해 주세요.',
      false,
    ],
    ['방문자 키의 사용 한도', { aiFailure: 'quota' }, '지금은 이용할 수 없습니다.', true],
    ['공급자 장애', { aiFailure: 'provider-failed' }, '지금은 이용할 수 없습니다.', true],
  ] as const) {
    test(`한도 안내: ${name}`, async ({ page }) => {
      await start(page, { ...ON, ...patch });

      await ask(page, '여는 시간이 언제인가요?');

      await expect(alert(page)).toContainText(message);
      await expect(alert(page).getByRole('link', { name: '문의하기' })).toHaveCount(
        contact ? 1 : 0,
      );
      await expect(log(page)).toHaveCount(0);
      await expect(question(page)).toHaveValue('여는 시간이 언제인가요?');
    });
  }

  test('대화의 질문 수를 다 쓰면 새 대화를 권한다', async ({ page }) => {
    await start(page, { ...ON, aiMaxQuestions: 1 });
    await expect(question(page)).toHaveAccessibleDescription(/남은 질문: 1개\./);

    await ask(page, '여는 시간이 언제인가요?');

    await expect(log(page)).toHaveCount(2);
    await expect(question(page)).toHaveCount(0);
    await expect(assistant(page)).toContainText(
      '이 대화에서 할 수 있는 질문을 모두 사용했습니다. 새 대화를 시작해 주세요.',
    );
    await assistant(page).getByRole('button', { name: '새 대화' }).click();
    await expect(log(page)).toHaveCount(0);
    await expect(question(page)).toBeFocused();
    await expect(liveRegion(page)).toHaveText('새 대화를 시작합니다.');
  });

  test('대화가 만료되면(410) 알리고 새 대화로 이어 간다', async ({ page }) => {
    await start(page);
    await ask(page, '여는 시간이 언제인가요?');
    await expect(log(page)).toHaveCount(2);
    await world(page, { aiExpireConversations: true });

    await ask(page, '쉬는 날은요?');

    // 이어 쓸 수 없는 대화(서명이 틀림, 날이 바뀜, 오래 쓰지 않음)의 줄은 지우고 새 대화만 남긴다
    await expect(log(page)).toHaveCount(2);
    await expect(log(page).first()).toContainText('쉬는 날은요?');
    await expect(liveRegion(page)).toHaveText(/^앞의 대화가 만료되어 새 대화로 이어 갑니다\./);
    await expect(question(page)).toHaveAccessibleDescription(/남은 질문: 9개\./);
  });

  test('영어판: 서버가 준 영어 문구로 보이고 질문에 언어가 실린다', async ({ page }) => {
    await open(page, '/en/assistant', ON);

    await page.getByRole('button', { name: 'Ask Guide' }).click();
    await expect(assistant(page)).toContainText('An AI is answering. The answer may be inaccurate');
    await expect(assistant(page).getByRole('link', { name: 'Contact us' })).toHaveAttribute(
      'href',
      '/en/contact',
    );
    const sent = page.waitForRequest(
      (request) => new URL(request.url()).pathname === '/api/public/ai/chat',
    );
    await page.getByRole('textbox', { name: 'Question' }).fill('When are you open?');
    await page.getByRole('button', { name: 'Send' }).click();
    const request = await sent;
    expect(request.postDataJSON()).toMatchObject({ locale: 'en' });
    // 서버의 오류 문구도 화면의 언어로 온다
    expect(new URL(request.url()).searchParams.get('locale')).toBe('en');
    await expect(log(page).nth(1)).toContainText('Here is what I found about "When are you open?"');
  });
});

test.describe('공개 상세의 AI 표시', () => {
  test('AI 번역 글에는 "AI 번역"이 글자로 보이고, 그 밖의 글에는 없다', async ({ page }) => {
    await open(page, '/en/example-posts/20', { aiTranslatedPost: 20 });

    await expect(h1(page, 'Year-end open house')).toBeVisible();
    await expect(page.locator('[data-kasl-ai-assist="TRANSLATION"]')).toHaveText(
      'AI translation: this post was translated by AI. The meaning may differ from the original.',
    );

    await open(page, '/example-posts/24');
    await expect(h1(page, '봄 행사 안내')).toBeVisible();
    await expect(page.locator('[data-kasl-ai-assist]')).toHaveCount(0);
  });
});

test.describe('axe 접근성 검사 (위반 0건): 방문자 AI', () => {
  for (const theme of ['light', 'dark'] as const satisfies readonly Theme[]) {
    test(`${theme} 테마: 대화와 입력 오류`, async ({ page }) => {
      await openForAxe(page, '/assistant', theme, ON, '[data-kasl-visitor-ai] button');
      await toggle(page).click();
      await page.locator('[data-kasl-visitor-ai] textarea').fill('여는 시간이 언제인가요?');
      await page.locator('[data-kasl-visitor-ai] button[type="submit"]').click();
      await page.waitForFunction(
        () => document.querySelectorAll('[data-kasl-ai-log] > li').length === 2,
      );
      await page.locator('[data-kasl-visitor-ai] button[type="submit"]').click();
      await page.waitForFunction(
        () => document.querySelector('[data-kasl-visitor-ai] [aria-invalid="true"]') !== null,
      );

      await expectNoViolations(page);
    });

    test(`${theme} 테마: AI 번역 표시가 있는 상세`, async ({ page }) => {
      await openForAxe(page, '/en/example-posts/20', theme, { aiTranslatedPost: 20 });

      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 가로 스크롤이 없고 누르는 요소가 24px 이상이다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/assistant', 'light', ON, '[data-kasl-visitor-ai] button');
    await toggle(page).click();
    await page.locator('[data-kasl-visitor-ai] textarea').fill('여는 시간이 언제인가요?');
    await page.locator('[data-kasl-visitor-ai] button[type="submit"]').click();
    await page.waitForFunction(
      () => document.querySelectorAll('[data-kasl-ai-log] > li').length === 2,
    );

    await expectNoHorizontalScroll(page);
    expect(await smallTargets(page)).toEqual([]);
    await expectNoViolations(page);
  });
});
