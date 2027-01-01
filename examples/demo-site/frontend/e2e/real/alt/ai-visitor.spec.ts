import { fillEvent } from '../admin-helpers.ts';
import type { Page } from '@playwright/test';
import {
  editorArea,
  expect,
  h1,
  loginAsAdmin,
  main,
  publishPanel,
  statusLine,
  test,
  unique,
  menuLink,
} from '../helpers.ts';

/*
 * 방문자 AI를 실제 서버로 본다 (둘째 구성: `./kasl-repo test e2e demo`).
 * 공급자는 개발용 가짜(`fake`)다. 상태는 서버가 첫 HTML의 초기 데이터에 싣고, 화면은 상태 API를 부르지 않는다.
 * 대화, 공개 검색 도구(공개된 글만), 개인정보 차단, 대화의 질문 수 한도(3문), 끄기 스위치를 본다.
 */

const FAKE = '가짜 AI 서비스의 응답입니다. 실제 AI를 부르지 않았습니다.';
const assistant = (page: Page) => page.locator('[data-kasl-visitor-ai]');
const toggle = (page: Page) => page.getByRole('button', { name: '챗봇에게 물어보기' });
const question = (page: Page) => page.getByRole('textbox', { name: '질문' });
const log = (page: Page) => page.locator('[data-kasl-ai-log] > li');

async function ask(page: Page, text: string): Promise<void> {
  await question(page).fill(text);
  await page.getByRole('button', { name: '보내기' }).click();
}

/** 화면이 부른 `/api/**` 주소를 모은다 */
function apiCalls(page: Page): string[] {
  const calls: string[] = [];
  page.on('request', (request) => {
    const url = new URL(request.url());
    if (url.pathname.startsWith('/api/')) calls.push(url.pathname);
  });
  return calls;
}

test('첫 HTML에 상태가 실려 있고, 레이아웃의 버튼이 상태 API를 부르지 않고 뜬다(404 HTML 템플릿 포함)', async ({
  page,
  request,
}) => {
  // 서버가 채운 첫 HTML: 초기 데이터의 값이 상태 API의 응답과 같다
  const status = (await (await request.get('/api/public/ai/status')).json()) as {
    available: boolean;
    name: string;
    maxQuestions: number;
  };
  expect(status).toMatchObject({ available: true, name: '챗봇', maxQuestions: 3 });
  for (const path of ['/about', '/example-posts', '/assistant', '/no-such-page']) {
    const html = await (await request.get(path)).text();
    const data = /<script type="application\/json" id="kasl-data">(.*?)<\/script>/s.exec(html)?.[1];
    const queries = (
      JSON.parse(data ?? '{"queries":[]}') as { queries: { url: string; data: unknown }[] }
    ).queries;
    expect(queries.find((query) => query.url === '/api/public/ai/status')?.data, path).toEqual(
      status,
    );
  }
  // 영어판에는 영어의 상태가 그 언어의 주소로 실린다
  const english = await (await request.get('/en/about')).text();
  expect(english).toContain('"url":"/api/public/ai/status?locale=en"');

  const calls = apiCalls(page);
  await page.goto('/about');
  await expect(toggle(page)).toHaveAttribute('aria-expanded', 'false');
  await page.waitForLoadState('networkidle');
  expect(calls).toEqual([]);
  // 화면 안에서 옮겨 다녀도 다시 묻지 않는다
  await page.getByRole('navigation').getByRole('link', { name: '문의하기' }).click();
  await expect(
    page.getByRole('heading', { level: 1, name: '문의하기', exact: true }),
  ).toBeVisible();
  await expect(toggle(page)).toBeVisible();
  expect(calls.filter((url) => url.startsWith('/api/public/ai/'))).toEqual([]);

  // 없는 주소의 404 HTML 템플릿에서도 버튼이 뜬다
  const missing = await page.goto('/no-such-page');
  expect(missing?.status()).toBe(404);
  await expect(toggle(page)).toBeVisible();
});

test('대화: AI라는 안내와 개인정보 안내가 보이고, 개인정보는 막고, 대화 하나는 3문까지다', async ({
  page,
}) => {
  await page.goto('/assistant');
  await toggle(page).click();
  await expect(toggle(page)).toHaveAttribute('aria-expanded', 'true');
  await expect(assistant(page).getByRole('heading', { level: 2, name: '챗봇' })).toBeVisible();
  await expect(assistant(page)).toContainText('AI가 답변합니다');
  await expect(assistant(page).getByRole('link', { name: '문의하기' })).toHaveAttribute(
    'href',
    '/contact',
  );
  await expect(question(page)).toHaveAccessibleDescription(
    /^Enter를 누르면 줄이 바뀝니다\. 보내려면 \[보내기\] 버튼을 누르세요\. 질문은 답변을 만들기 위해 외부 AI 서비스로 전송되므로, 이름·연락처·주민등록번호 같은 개인정보는 입력하지 마세요\./,
  );
  await expect(question(page)).toHaveAccessibleDescription(/남은 질문: 3개\./);

  // 개인정보로 보이는 글은 확인 없이 막는다(지어낸 번호다). 질문 수는 줄지 않는다
  await ask(page, '제 번호는 010-0000-1234입니다. 연락 주세요.');
  await expect(question(page)).toHaveAccessibleDescription(
    /^개인정보로 보이는 내용이 있어 보내지 않았습니다\./,
  );
  await expect(page.getByRole('alertdialog')).toHaveCount(0);
  await expect(log(page)).toHaveCount(0);

  // 질문에는 CSRF 토큰과 브라우저가 만든 세션 값이 실린다. 답은 꾸밈 없는 글이다
  const sent = page.waitForRequest((request) => request.url().endsWith('/api/public/ai/chat'));
  await ask(page, '여는 시간이 언제인가요?');
  const first = await sent;
  expect(first.headers()['x-xsrf-token']).toBeTruthy();
  expect((first.postDataJSON() as { sessionId: string }).sessionId).toMatch(/^[A-Za-z0-9-]{8,64}$/);
  await expect(log(page)).toHaveCount(2);
  await expect(log(page).nth(1)).toContainText(FAKE);
  await expect(log(page).locator('p p, b, img')).toHaveCount(0);
  // 답에 태그 글자(`<p>` 등)가 보이지 않는다. 말풍선은 채팅방처럼 내 말 오른쪽·AI 왼쪽이다
  await expect(log(page).nth(1)).not.toContainText('<');
  await expect(log(page).nth(0)).toHaveAttribute('data-from', 'self');
  await expect(log(page).nth(1)).toHaveAttribute('data-from', 'other');
  await expect(question(page)).toHaveAccessibleDescription(/남은 질문: 2개\./);

  await ask(page, '쉬는 날은요?');
  await expect(log(page)).toHaveCount(4);
  await ask(page, '주차할 수 있나요?');
  await expect(log(page)).toHaveCount(6);

  // 3문을 다 썼다: 새 대화를 권한다
  await expect(question(page)).toHaveCount(0);
  await expect(assistant(page)).toContainText(
    '이 대화에서 할 수 있는 질문을 모두 사용했습니다. 새 대화를 시작해 주세요.',
  );
  await assistant(page).getByRole('button', { name: '새 대화' }).click();
  await expect(log(page)).toHaveCount(0);
  await expect(question(page)).toBeFocused();
});

test('공개 검색 도구: 공개한 글은 찾고, 임시 글은 찾지 못한다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(90_000);
  const word = `검색어${Date.now().toString(36)}${test.info().project.name.slice(0, 2)}`;
  const published = unique(`공개한 ${word} 안내`);
  const hidden = unique(`숨은 ${word} 초안`);
  await loginAsAdmin(page, signedIn);
  for (const title of [published, hidden]) {
    await (await menuLink(page, '행사 안내', { exact: true })).click();
    await page.getByRole('link', { name: '새 글' }).click();
    await expect(editorArea(page)).toBeVisible();
    await page.getByRole('textbox', { name: /^제목/ }).fill(title);
    await fillEvent(page);
    await editorArea(page).click();
    await page.keyboard.type('방문자 AI의 공개 검색을 확인하는 글입니다.');
    await page.getByRole('button', { name: '저장', exact: true }).click();
    await expect(h1(page, '행사 안내 편집')).toBeVisible();
    if (title === published) {
      await publishPanel(page).getByRole('button', { name: '공개', exact: true }).click();
      await expect(statusLine(page)).toHaveText(/공개\s*게시 시각/);
    }
  }

  // 방문자(로그인 없음): 가짜 공급자의 각본으로 모델이 공개 검색 도구를 부르게 한다
  const context = await browser.newContext({ locale: 'ko-KR' });
  const visitor = await context.newPage();
  await visitor.goto('/about');
  await toggle(visitor).click();
  await ask(visitor, `/tool search_public_content {"query":"${word}"}`);
  await expect(log(visitor)).toHaveCount(2);
  await expect(log(visitor).nth(1)).toContainText('도구 결과:');
  await expect(log(visitor).nth(1)).toContainText(published);
  await expect(log(visitor).nth(1)).not.toContainText(hidden);

  // 방문자에게는 관리자 도구가 없다: 각본이 가리켜도 부르지 않는다
  await ask(visitor, '/tool usage_summary {}');
  await expect(log(visitor)).toHaveCount(4);
  await expect(log(visitor).nth(3)).toContainText(FAKE);
  await expect(log(visitor).nth(3)).not.toContainText('도구 결과:');
  await context.close();
});

test('끄기 스위치: 일시 중지하면 첫 HTML의 상태가 꺼짐으로 바뀌어 버튼이 사라지고, 풀면 돌아온다', async ({
  page,
  browser,
  signedIn,
}) => {
  await loginAsAdmin(page, signedIn);
  const open = async () => {
    const context = await browser.newContext({ locale: 'ko-KR' });
    const visitor = await context.newPage();
    const calls = apiCalls(visitor);
    await visitor.goto('/about');
    await expect(
      visitor.getByRole('heading', { level: 1, name: '사이트 소개', exact: true }),
    ).toBeVisible();
    await visitor.waitForLoadState('networkidle');
    return { context, visitor, calls };
  };
  const pause = async (on: boolean) => {
    await (await menuLink(page, '사이트 설정')).click();
    await expect(h1(page, '사이트 설정')).toBeVisible();
    await main(page).getByRole('tab', { name: 'AI', exact: true }).click();
    const card = main(page).getByRole('region', { name: 'AI 기능', exact: true });
    // 예/아니요 설정은 라디오다(이름은 서버의 선택지 이름 "사용"·"사용하지 않음")
    await card.getByRole('radio', { name: on ? '사용하지 않음' : '사용', exact: true }).check();
    await card.getByRole('textbox', { name: /사유/ }).fill('E2E: 끄기 스위치 확인');
    await card.getByRole('button', { name: /저장$/ }).click();
    await expect(card.locator('[role="status"][data-kasl-action-status="done"]')).toContainText(
      /저장했습니다/,
    );
  };

  await pause(true);
  try {
    const paused = await open();
    // 상태는 여전히 첫 HTML에 실려 온다(쓸 수 없음): 버튼도 호출도 없다
    await expect(toggle(paused.visitor)).toHaveCount(0);
    expect(paused.calls).toEqual([]);
    const html = await (await page.request.get('/about')).text();
    expect(html).toContain('"url":"/api/public/ai/status","data":{"available":false');
    await paused.context.close();
  } finally {
    await pause(false);
  }
  const resumed = await open();
  await expect(toggle(resumed.visitor)).toBeVisible();
  await resumed.context.close();
});
