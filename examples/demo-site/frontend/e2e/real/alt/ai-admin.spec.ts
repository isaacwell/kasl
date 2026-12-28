import { fillEvent } from '../admin-helpers.ts';
import type { Page } from '@playwright/test';
import { png } from '../../helpers.ts';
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
  actionStatus,
  menuLink,
} from '../helpers.ts';

/*
 * AI를 켠 구성의 관리자 화면을 실제 서버로 본다 (둘째 구성: `./kasl-repo test e2e demo`).
 * 공급자는 개발용 가짜(`fake`)다: 바깥으로 아무것도 보내지 않고 정해진 글을 답한다. 실제 LLM API는 부르지 않는다.
 * 작성 보조 제안 → 적용 → 저장(`aiAssist`), 개인정보 확인·차단, 대체 텍스트 제안(사이트 설정으로 켜고 누를 때마다 확인),
 * 번역 초안, 사용량(금액 없음), 관리자 챗봇의 확인 카드(서명된 대화).
 */

/** 가짜 공급자가 답하는 글 (`FakeAiProvider.TEXT`) */
const FAKE = '가짜 AI 서비스의 응답입니다. 실제 AI를 부르지 않았습니다.';
const header = (page: Page) => page.getByRole('banner');
/** 관리자 챗봇의 곁 패널. 머리글의 [AI 도우미] 버튼으로 연다 */
const assistantPanel = (page: Page) => page.getByRole('complementary', { name: 'AI 도우미' });
const assist = (page: Page) => page.getByRole('region', { name: 'AI 작성 보조' });
const suggestion = (page: Page) => page.locator('[data-kasl-ai-suggestion]');
const titleField = (page: Page) => page.getByRole('textbox', { name: /^제목/ });
const personalDialog = (page: Page) =>
  page.getByRole('alertdialog', { name: '개인정보로 보이는 내용이 있습니다' });
const liveAlert = (page: Page) => page.locator('[data-kasl-live] [role="alert"]');
const sendImageDialog = (page: Page) => page.getByRole('alertdialog', { name: '이미지 보내기' });
const postId = (page: Page) =>
  Number(/\/example-posts\/(\d+)$/.exec(new URL(page.url()).pathname)?.[1]);

/** 새 견본 게시물의 편집 화면을 열고 제목과 본문을 쓴다(저장 전) */
async function writeNew(page: Page, title: string, body: string): Promise<void> {
  await (await menuLink(page, '행사 안내', { exact: true })).click();
  await page.getByRole('link', { name: '새 글' }).click();
  await expect(editorArea(page)).toBeVisible();
  await titleField(page).fill(title);
  await fillEvent(page);
  await editorArea(page).click();
  await page.keyboard.type(body);
}

test('AI를 켠 사이트: 상태 API가 켜져 있고 머리글에 AI 도우미 버튼이, 메뉴의 설정 묶음에 사용량이 있다', async ({
  page,
  signedIn,
}) => {
  await loginAsAdmin(page, signedIn);
  const status = (await (await page.request.get('/api/admin/ai/status')).json()) as {
    available: boolean;
    provider: string;
    tasks: { key: string }[];
  };
  expect(status.available).toBe(true);
  expect(status.provider).toBe('fake');
  // 대체 텍스트 제안은 사이트 설정으로 켜야 나온다(기본 꺼짐). 다른 테스트가 켰을 수 있어 여기서는 보지 않는다
  expect(status.tasks.map((task) => task.key)).toEqual(
    expect.arrayContaining(['summarize', 'polish', 'draft', 'translate']),
  );
  await expect(header(page).getByRole('button', { name: 'AI 도우미' })).toBeVisible();
  // 메뉴는 지금 화면의 묶음만 펼치므로 설정 묶음을 펴서 본다
  await menuLink(page, 'AI 사용량');
  await expect(header(page).getByRole('link', { name: 'AI 사용량' })).toHaveCount(0);
});

test('작성 보조: 제안 → 적용 → 저장하면 요청에 aiAssist가 실리고 목록과 상세에 표시된다', async ({
  page,
  signedIn,
}) => {
  const title = unique('AI 작성 보조 글');
  await loginAsAdmin(page, signedIn);
  await writeNew(page, title, '시설 이용 시간이 바뀝니다. 평일은 9시부터 18시까지입니다.');

  await expect(assist(page).getByRole('button', { name: '요약' })).toBeVisible();
  await assist(page).getByRole('button', { name: '요약' }).click();
  await expect(
    suggestion(page).getByRole('heading', { level: 3, name: '요약 제안' }),
  ).toBeFocused();
  await expect(suggestion(page)).toContainText('AI가 만든 내용');
  await expect(suggestion(page)).toContainText(FAKE);
  // 제안일 뿐이다: 적용하기 전에는 본문이 그대로다
  await expect(editorArea(page)).not.toContainText(FAKE);
  await suggestion(page).getByRole('button', { name: '본문 맨 앞에 넣기' }).click();
  await expect(editorArea(page)).toContainText(FAKE);

  const saved = page.waitForRequest(
    (request) => request.method() === 'POST' && request.url().endsWith('/api/admin/example-posts'),
  );
  await page.getByRole('button', { name: '저장', exact: true }).click();
  expect(((await saved).postDataJSON() as { aiAssist?: string }).aiAssist).toBe('WRITING');
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  const id = postId(page);
  const detail = (await (
    await page.request.get(`/api/admin/example-posts/${String(id)}`)
  ).json()) as { aiAssist: string | null };
  expect(detail.aiAssist).toBe('WRITING');
  await expect(main(page).getByText('AI 작성 보조', { exact: true }).first()).toBeVisible();

  // 목록에도 표시된다
  await (await menuLink(page, '행사 안내', { exact: true })).click();
  await expect(
    page.getByRole('row').filter({ hasText: title }).getByText('AI 작성 보조').first(),
  ).toBeVisible();
  // 작성 보조는 공개 화면에 표시하지 않는다(기본): 공개 상세의 값은 null이다
  await page.getByRole('link', { name: title }).click();
  await publishPanel(page).getByRole('button', { name: '공개', exact: true }).click();
  await expect(statusLine(page)).toHaveText(/공개\s*게시 시각/);
  const open = (await (
    await page.request.get(`/api/public/example-posts/${String(id)}`)
  ).json()) as { aiAssist: string | null };
  expect(open.aiAssist).toBeNull();
});

test('개인정보: 전화번호는 확인한 뒤에만 보내고, 주민등록번호 형식은 보내지 않는다', async ({
  page,
  signedIn,
}) => {
  await loginAsAdmin(page, signedIn);
  // 테스트용으로 지어낸 번호다(실제 번호가 아니다)
  await writeNew(page, unique('개인정보 확인'), '문의는 010-0000-1234 번으로 주세요.');

  await assist(page).getByRole('button', { name: '다듬기' }).click();
  await expect(personalDialog(page)).toContainText('전화번호로 보이는 내용');
  await personalDialog(page).getByRole('button', { name: '보내지 않기' }).click();
  await expect(suggestion(page)).toHaveCount(0);

  await assist(page).getByRole('button', { name: '다듬기' }).click();
  await personalDialog(page).getByRole('button', { name: '확인하고 보내기' }).click();
  await expect(suggestion(page).getByRole('heading', { level: 3 })).toBeFocused();
  await suggestion(page).getByRole('button', { name: '적용하지 않음' }).click();

  // 확인해도 보낼 수 없는 정보
  await editorArea(page).click();
  await page.keyboard.press('ControlOrMeta+A');
  await page.keyboard.type('신청자 900101-1234567');
  await assist(page).getByRole('button', { name: '다듬기' }).click();
  await expect(liveAlert(page)).toContainText(
    '글에 주민등록번호로 보이는 내용이 있어 보낼 수 없습니다. 이 정보는 확인해도 AI 서비스로 보내지 않습니다.',
  );
  await expect(page.getByRole('alertdialog')).toHaveCount(0);
  await expect(suggestion(page)).toHaveCount(0);
});

test('대체 텍스트 제안: 올린 이미지의 설명을 제안받아 칸에 넣는다(저장은 사람이 한다)', async ({
  page,
  signedIn,
}) => {
  await loginAsAdmin(page, signedIn);
  // 최고관리자가 사이트 설정에서 사유와 함께 켠다(감사 로그에 남는다). 두 브라우저가 같은 서버를 쓰므로 켜기만 한다
  await (await menuLink(page, '사이트 설정')).click();
  await main(page).getByRole('tab', { name: 'AI', exact: true }).click();
  const setting = main(page).getByRole('region', { name: '대체 텍스트 제안에 이미지 보내기' });
  // 예/아니요 설정은 라디오이고 선택지 이름은 설정마다 준다
  await setting.getByRole('radio', { name: '보냄', exact: true }).check();
  await setting
    .getByRole('textbox', { name: /^사유/ })
    .fill('실제 서버 E2E: 대체 텍스트 제안 확인');
  await setting.getByRole('button', { name: '대체 텍스트 제안에 이미지 보내기 저장' }).click();
  await expect(
    actionStatus(
      page,
      /(오전|오후) \d{1,2}:\d{2}:\d{2}에 "대체 텍스트 제안에 이미지 보내기"를 저장했습니다\./,
    ),
  ).toBeVisible();
  const status = (await (await page.request.get('/api/admin/ai/status')).json()) as {
    tasks: { key: string }[];
  };
  expect(status.tasks.map((task) => task.key)).toContain('alt-text');
  // AI 상태는 화면을 연 때 받아 둔다: 새로 열어 켠 값을 받는다
  await page.reload();

  await (await menuLink(page, '사업 분야', { exact: true })).click();
  await page.getByRole('link', { name: '새 항목' }).first().click();
  const field = page.getByRole('group', { name: /^이미지/ }).first();
  await field
    .locator('input[type="file"]')
    .setInputFiles({ name: 'office.png', mimeType: 'image/png', buffer: png(600, 800) });
  await expect(field.getByText(/office\.png, 가로 \d+px, 세로 \d+px/)).toBeVisible();
  // 이미지가 AI 서비스로 나간다는 것을 버튼 앞에 알린다
  await expect(field).toContainText('사진 속 얼굴과 문서의 내용도 함께 전송됩니다.');

  await field.getByRole('button', { name: 'AI로 설명 제안받기' }).click();
  // 누를 때마다 확인을 받는다. 확인한 요청에만 imageSendConfirmed가 실리고, 서버는 그것 없이는 받지 않는다
  const sent = page.waitForRequest((request) => request.url().endsWith('/api/admin/ai/alt-text'));
  await sendImageDialog(page).getByRole('button', { name: '보내기', exact: true }).click();
  expect((await sent).postDataJSON()).toMatchObject({
    imageSendConfirmed: true,
    target: { menu: 'example-ordered', id: null },
  });
  await expect(suggestion(page)).toContainText('AI가 만든 내용');
  await expect(suggestion(page).getByRole('definition').first()).toHaveText(FAKE);
  await expect(field.getByRole('textbox', { name: /^대체 텍스트/ })).toHaveValue('');
  await suggestion(page).getByRole('button', { name: '설명 입력란에 넣기' }).click();
  await expect(field.getByRole('radio', { name: /^대체 텍스트 입력/ })).toBeChecked();
  await expect(field.getByRole('textbox', { name: /^대체 텍스트/ })).toHaveValue(FAKE);
});

test('번역 초안: 제안을 폼에 넣어 저장하면 "AI 번역"으로 기록되고 공개 화면에 표시된다', async ({
  page,
  signedIn,
}) => {
  const title = unique('AI로 번역할 글');
  const english = unique('AI translated post');
  await loginAsAdmin(page, signedIn);
  await writeNew(page, title, '원문의 첫 문단입니다.');
  await page.getByRole('button', { name: '저장', exact: true }).click();
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  await page
    .locator('[data-kasl-translations]')
    .getByRole('link', { name: '영어 번역 만들기' })
    .click();
  await expect(h1(page, '번역 만들기')).toBeVisible();

  const draft = page.getByRole('region', { name: 'AI 번역 초안' });
  await draft.getByRole('button', { name: '영어 번역 초안 만들기' }).click();
  await expect(draft.getByRole('heading', { level: 3 })).toBeFocused();
  await expect(suggestion(page)).toContainText('AI가 만든 내용');
  // 제안은 저장되지 않았다: 폼은 아직 원문이다
  await expect(titleField(page)).toHaveValue(title);
  await suggestion(page).getByRole('button', { name: '폼에 넣기' }).click();
  await expect(titleField(page)).toHaveValue(FAKE);
  await expect(editorArea(page)).toContainText(FAKE);
  await expect(main(page)).toContainText('저장한 글은 "AI 번역"으로 기록됩니다');

  // 사람이 확인하고 고쳐 저장한다
  await titleField(page).fill(english);
  await page.getByRole('button', { name: '번역 글 만들기' }).click();
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  const id = postId(page);
  await expect(main(page).getByText('AI 번역', { exact: true }).first()).toBeVisible();
  await publishPanel(page).getByRole('button', { name: '공개', exact: true }).click();
  await expect(statusLine(page)).toHaveText(/공개\s*게시 시각/);

  // 공개 화면: AI 번역 글은 방문자에게 그렇게 알린다
  await page.goto(`/en/example-posts/${String(id)}`);
  await expect(page.getByRole('heading', { level: 1, name: english, exact: true })).toBeVisible();
  await expect(page.locator('[data-kasl-ai-assist="TRANSLATION"]')).toContainText(
    'this post was translated by AI',
  );
});

test('관리자 챗봇: 변경 도구는 확인 카드가 되고 [실행]해야 실행된다. 사용량 화면에 호출이 잡힌다', async ({
  page,
  signedIn,
}) => {
  test.setTimeout(90_000);
  const title = unique('챗봇으로 번역 글을 만들 글');
  await loginAsAdmin(page, signedIn);
  await writeNew(page, title, '챗봇이 영어판 임시 글을 만들 글입니다.');
  await page.getByRole('button', { name: '저장', exact: true }).click();
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  const id = postId(page);
  const slots = async () =>
    (
      (await (
        await page.request.get(`/api/admin/translations/example-post/${String(id)}`)
      ).json()) as { locales: { locale: string; entry: { status: string } | null }[] }
    ).locales;

  // 머리글 버튼은 화면을 옮기지 않고 오른쪽 곁 패널을 연다
  await header(page).getByRole('button', { name: 'AI 도우미' }).click();
  const panel = assistantPanel(page);
  const question = panel.getByRole('textbox', { name: /^질문/ });
  await expect(question).toBeFocused();
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  await expect(panel.getByText('AI가 답변합니다.', { exact: false })).toBeVisible();
  const tools = panel.getByRole('region', { name: '사용할 수 있는 도구' });
  await expect(
    tools.getByRole('listitem').filter({ hasText: '확인한 뒤에만 실행' }),
  ).not.toHaveCount(0);
  const log = panel.locator('[data-kasl-ai-log] > li');
  const cards = panel.getByRole('region', { name: '확인이 필요한 작업' });
  const send = panel.getByRole('button', { name: '보내기', exact: true });

  // 평범한 질문: 가짜 공급자의 글이 꾸밈 없는 글로 온다(태그가 글자로 보이지 않는다)
  await question.fill('글 쓰는 법을 알려 줘');
  await send.click();
  await expect(log).toHaveCount(2);
  await expect(log.nth(1)).toContainText(FAKE);
  await expect(log.nth(1)).not.toContainText('<p>');
  await expect(log.nth(1)).toContainText('AI가 만든 내용');

  // 변경 도구: 가짜 공급자의 각본(`/tool 이름 인자`)으로 모델이 번역 임시 글 만들기를 부르게 한다
  await question.fill(
    `이 글의 영어판을 만들어 줘 /tool create_translation_draft {"type":"example-post","id":${String(id)},"locale":"en"}`,
  );
  await send.click();
  await expect(log).toHaveCount(4);
  await expect(log.nth(3)).toContainText('(확인 대기)');
  const card = cards.getByRole('listitem');
  await expect(card).toContainText('행사 안내');
  // 카드만 생겼다: 아직 실행되지 않았다
  expect((await slots()).find((slot) => slot.locale === 'en')?.entry).toBeNull();

  await card.getByRole('button', { name: '실행', exact: true }).click();
  const outcome = card.locator('p[tabindex="-1"]');
  await expect(outcome).toBeFocused();
  await expect(outcome).toContainText('실행했습니다');
  await expect(outcome).toContainText('영어 번역 글을 임시 저장 상태로 만들었습니다(글 번호 ');
  await expect(card.getByRole('button')).toHaveCount(0);
  expect((await slots()).find((slot) => slot.locale === 'en')?.entry?.status).toBe('DRAFT');

  // [하지 않기]는 실행하지 않는다(같은 언어판이 이미 있어 실행했다면 실패했을 요청이다)
  await question.fill(
    `/tool create_translation_draft {"type":"example-post","id":${String(id)},"locale":"en"}`,
  );
  await send.click();
  await expect(log).toHaveCount(6);
  const second = cards.getByRole('listitem').filter({ has: page.getByRole('button') });
  await second.getByRole('button', { name: '하지 않기' }).click();
  await expect(cards.getByRole('listitem').locator('p[tabindex="-1"]').last()).toContainText(
    '실행하지 않았습니다',
  );

  // 사용량(메뉴의 설정 묶음): 이번 달의 호출이 서버 값으로 잡힌다. 금액은 세지 않는다. 메뉴를 옮겨도 패널과 대화는 남는다
  await (await menuLink(page, 'AI 사용량')).click();
  await expect(h1(page, 'AI 사용량')).toBeVisible();
  await expect(panel).toBeVisible();
  await expect(log).toHaveCount(6);
  const usage = (await (await page.request.get('/api/admin/ai/usage')).json()) as {
    requests: number;
    inputTokens: number;
    tasks: { task: string; requests: number }[];
  };
  expect(usage).not.toHaveProperty('budget');
  expect(usage.inputTokens).toBeGreaterThan(0);
  expect(usage.requests).toBeGreaterThanOrEqual(3);
  expect(
    usage.tasks.find((task) => task.task === 'admin-assistant')?.requests,
  ).toBeGreaterThanOrEqual(3);
  await expect(
    main(page)
      .getByRole('table', { name: /작업별 사용량/ })
      .getByRole('rowheader')
      .filter({ hasText: '관리자 챗봇' }),
  ).toBeVisible();
  await expect(main(page).getByRole('progressbar')).toHaveCount(0);
  await expect(main(page)).toContainText('이 화면에서는 요금을 계산하지 않습니다.');
});
