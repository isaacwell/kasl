import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import {
  type BrowserContext,
  type Locator,
  type Page,
  test as base,
  expect,
} from '@playwright/test';
import {
  isWebKitCancelledSameOriginFetch,
  logLeakMarkersFixture,
  menuLink,
} from '@isaacwell/kasl/testing/e2e-real';
import { chooseOption } from '../select-helpers.ts';

export { menuLink };

/**
 * 실제 서버 E2E가 함께 쓰는 도구 (`playwright.real.config.ts`).
 *
 * 가짜 API의 E2E(`e2e/*.spec.ts`, `e2e/public/*.spec.ts`)가 화면의 세부 동작을 보고, 여기서는 **프론트와 실제 백엔드가
 * 맞물리는지**를 흐름 단위로 본다. 서버의 상태를 바꾸는 뒷문은 없다: 데이터는 화면으로 만들고, 메일은 개발용
 * 메일 수신(mailpit)에서 꺼낸다.
 */

function env(name: string): string {
  const value = process.env[name];
  if (value === undefined || value === '')
    throw new Error(`환경 변수 ${name}이 없습니다. ./kasl-repo test e2e demo로 실행하세요`);
  return value;
}

/** 관리자 화면의 주소 (`kasl.admin.path`) */
export const ADMIN = env('KASL_E2E_ADMIN_PATH');
/** 첫 관리자의 아이디 (`kasl.admin.bootstrap-username`) */
export const ADMIN_USERNAME = env('KASL_E2E_ADMIN_USERNAME');
const STATE_DIR = env('KASL_E2E_STATE_DIR');
/** 서버 명령 `issue-reset-link`가 발급한 첫 관리자의 설정 링크가 든 파일 */
export const SETUP_LINK_FILE = path.join(STATE_DIR, 'setup-link');
/**
 * setup(`first-admin.setup.ts`)이 잰 첫날 대시보드의 길이를 `launch-checklist.spec.ts`에 넘기는 파일.
 * 내용은 `FirstDayDashboard`. 처리방침을 이미 시행한 서버라 재지 못했으면 `skipped`에 그 까닭을 적는다
 */
export const FIRST_DAY_DASHBOARD_FILE = path.join(STATE_DIR, 'first-day-dashboard.json');

export type FirstDayDashboard =
  { height: number; openSteps: number; total: number } | { skipped: string };
const AUTH_DIR = path.join(STATE_DIR, 'auth');

/** 가상 인증기의 패스키(개인 키 포함). 테스트용 키이고 `build/` 아래에만 둔다 */
interface StoredPasskey {
  id: string;
  rpId: string;
  userHandle: string;
  privateKey: string;
  publicKey: string;
  signCount: number;
}

const passkeyFile = (account: string) => path.join(AUTH_DIR, `${account}.json`);

export function hasPasskey(account: string): boolean {
  return existsSync(passkeyFile(account));
}

/**
 * 가상 인증기에 든 패스키를 파일로 옮긴다(등록 직후, 그리고 서명할 때마다).
 * 서버는 서명 횟수가 되감기면 거부하므로 테스트가 끝날 때마다 지금 횟수를 적어 둔다.
 */
export async function savePasskeys(context: BrowserContext, account: string): Promise<void> {
  const held = await context.credentials.get({ rpId: 'localhost' });
  const known = hasPasskey(account)
    ? (JSON.parse(readFileSync(passkeyFile(account), 'utf8')) as StoredPasskey)
    : null;
  const current = known === null ? held[0] : held.find((item) => item.id === known.id);
  if (current === undefined) return;
  mkdirSync(AUTH_DIR, { recursive: true, mode: 0o700 });
  writeFileSync(passkeyFile(account), JSON.stringify(current), { mode: 0o600 });
}

/** 저장해 둔 패스키를 이 브라우저의 가상 인증기에 넣는다 */
async function seedPasskey(context: BrowserContext, account: string): Promise<void> {
  const passkey = JSON.parse(readFileSync(passkeyFile(account), 'utf8')) as StoredPasskey;
  await context.credentials.create(passkey.rpId, {
    id: passkey.id,
    userHandle: passkey.userHandle,
    privateKey: passkey.privateKey,
    publicKey: passkey.publicKey,
    signCount: passkey.signCount,
  });
  await context.credentials.install();
}

/** 화면에서 일어난 문제. 테스트가 끝날 때 비어 있어야 한다 */
export interface Problems {
  /** CSP 위반 (`securitypolicyviolation` 이벤트와 콘솔 메시지) */
  csp: string[];
  /** 잡히지 않은 예외와 React의 하이드레이션 오류 */
  errors: string[];
  /** 서버 오류(5xx) 응답 */
  serverErrors: string[];
}

interface Fixtures {
  problems: Problems;
  /** 이 테스트의 브라우저로 로그인한 계정들(끝날 때 서명 횟수를 적어 둔다) */
  signedIn: Set<string>;
  /** 로그 누출 검사: 끝날 때 이 브라우저의 쿠키와 비밀번호 칸에 넣은 값을 표시 값으로 알린다 */
  logLeakMarkers: undefined;
}

/** 그 브라우저의 화면에서 일어난 문제를 모은다. 테스트가 따로 연 브라우저(회원)는 직접 부르고 끝에 `expectNoProblems`로 확인한다 */
export async function watchProblems(
  context: BrowserContext,
  browserName: string,
  baseURL: string | undefined,
): Promise<Problems> {
  const problems: Problems = { csp: [], errors: [], serverErrors: [] };
  await context.addInitScript(() => {
    document.addEventListener('securitypolicyviolation', (event) => {
      console.error(`kasl-e2e-csp ${event.violatedDirective} ${event.blockedURI}`);
    });
  });
  context.on('console', (message) => {
    const text = message.text();
    if (/kasl-e2e-csp|Content[ -]Security[ -]Policy/i.test(text)) problems.csp.push(text);
    else if (/Minified React error|Hydration failed|did not match/i.test(text)) {
      problems.errors.push(text);
    }
  });
  context.on('weberror', (error) => {
    // 페이지 이동이 끊은 같은 출처 요청에 WebKit이 남기는 진단 글은 앱의 오류가 아니다
    if (isWebKitCancelledSameOriginFetch(browserName, error.error(), baseURL)) return;
    problems.errors.push(String(error.error()));
  });
  context.on('response', (response) => {
    if (response.status() >= 500) {
      problems.serverErrors.push(`${response.status()} ${response.url()}`);
    }
  });
  return problems;
}

export function expectNoProblems(problems: Problems): void {
  expect(problems, '화면에서 일어난 문제').toEqual({ csp: [], errors: [], serverErrors: [] });
}

/**
 * 모든 테스트에 붙는 감시: CSP 위반 0건, 잡히지 않은 예외와 하이드레이션 오류 0건, 5xx 응답 0건.
 * 401·404처럼 흐름에 들어 있는 4xx는 세지 않는다. 쿠키와 비밀번호 칸의 값은 로그 누출 검사의 표시 값으로 알린다.
 */
export const test = base.extend<Fixtures>({
  problems: [
    async ({ context, browserName, baseURL }, provide) => {
      const problems = await watchProblems(context, browserName, baseURL);
      await provide(problems);
      expectNoProblems(problems);
    },
    { auto: true },
  ],
  logLeakMarkers: [logLeakMarkersFixture, { auto: true }],
  signedIn: async ({ context }, provide) => {
    const accounts = new Set<string>();
    await provide(accounts);
    for (const account of accounts) await savePasskeys(context, account);
  },
});

export { expect };

/** 실행마다, 엔진마다 다른 이름을 만든다(같은 DB에 여러 번 돌려도 겹치지 않는다) */
export function unique(label: string): string {
  const stamp = Date.now().toString(36);
  const random = Math.floor(Math.random() * 1296)
    .toString(36)
    .padStart(2, '0');
  return `${label} ${test.info().project.name} ${stamp}${random}`;
}

/**
 * 그 화면의 제목(1단계). 글자로 준 이름은 전체가 같아야 한다: 일부만 맞아도 되면 목록의 제목 "팝업존"이 떠나온 편집 화면의
 * "팝업존 공지 편집"에도 맞아, 저장이 끝나기 전에 다음 줄로 넘어간다. 일부만 볼 때는 정규식을 준다
 */
export const h1 = (page: Page, name: string | RegExp) =>
  page.getByRole('heading', { level: 1, name, exact: true });
/** 본문 위의 알림 영역 (`useNotify`) */
export const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
/** 버튼 옆 상태 줄(`ActionStatus`). 같은 화면에 머무는 저장의 결과("〈시각〉에 저장했습니다")를 여기서 본다 */
export const actionStatus = (page: Page, text: string | RegExp) =>
  page.locator('main [role="status"][data-kasl-action-status]').filter({ hasText: text });
/** "〈시각〉에 저장했습니다." (한국어 화면의 시각 표기: "오후 3:04:12") */
export const SAVED_AT = /(오전|오후) \d{1,2}:\d{2}:\d{2}에 저장했습니다\./;
/** 관리자 메뉴 */
export const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });
export const main = (page: Page) => page.getByRole('main');

/** 관리자 화면의 탭을 누른다. 이름 뒤에 붙는 건수는 빼고 앞부분만 준다 */
export async function openTab(page: Page, name: string): Promise<void> {
  const tab = main(page).getByRole('tab', { name });
  await tab.click();
  await expect(tab).toHaveAttribute('aria-selected', 'true');
}
/**
 * 프리렌더한 페이지가 이어서 동작할 때(hydration)까지 기다린다.
 * 프리렌더한 HTML은 스크립트보다 먼저 보이므로, 글자가 보이자마자 누르면 아직 동작이 붙지 않은 버튼을 누르게 된다
 * (요청이 나가지 않고 아무 일도 일어나지 않는다: 실행 속도에 따라 결과가 달라진다). React가 요소에 동작을 붙였는지를
 * 본다(붙인 요소에는 `__reactProps$…` 키가 생긴다). 프리렌더한 페이지의 폼을 `goto` 바로 뒤에 쓸 때 부른다.
 */
export async function hydrated(page: Page, selector = 'main button'): Promise<void> {
  await page.waitForFunction((target) => {
    const element = document.querySelector(target);
    return element !== null && Object.keys(element).some((key) => key.startsWith('__reactProps$'));
  }, selector);
}
/** 본문 에디터의 편집 영역 */
export const editorArea = (page: Page, name = '본문') => page.getByRole('textbox', { name });
/** 재인증 창 */
export const reauthDialog = (page: Page) =>
  page.getByRole('dialog', { name: '본인 확인이 필요합니다' });

/**
 * 관리자 로그인 화면에서 패스키로 로그인한다. 저장한 세션을 쓰지 않고 실제 로그인 절차를 거친다.
 *
 * @param account 패스키를 저장해 둔 계정. 기본은 첫 관리자(최고관리자)
 */
export async function loginAsAdmin(
  page: Page,
  signedIn: Set<string>,
  account = ADMIN_USERNAME,
): Promise<void> {
  await seedAdminPasskey(page, signedIn, account);
  await page.goto(`${ADMIN}/login`);
  await page.getByRole('button', { name: '패스키로 로그인' }).click();
  await expect(h1(page, '대시보드')).toBeVisible();
}

/** 저장해 둔 관리자 패스키를 가상 인증기에 넣기만 한다(로그인 화면이 이미 떠 있을 때) */
export async function seedAdminPasskey(
  page: Page,
  signedIn: Set<string>,
  account = ADMIN_USERNAME,
): Promise<void> {
  await seedPasskey(page.context(), account);
  signedIn.add(account);
}

/** 재인증 창이 뜨면 패스키로 인증한다 */
export async function reauthenticate(page: Page): Promise<void> {
  await reauthDialog(page).getByRole('button', { name: '패스키로 인증' }).click();
  await expect(reauthDialog(page)).toHaveCount(0);
}

/** 발송 대기의 알림 메일이 나갈 때까지 기다릴 시간: 발송 작업은 20초마다 돈다 (`MailScheduledJobs`) */
export const OUTBOX_WAIT = 45_000;

/** 서버가 보낸 메일. 개발용 메일 수신(mailpit)이 받아 두고 밖으로 내보내지 않는다 */
export interface ReceivedMail {
  subject: string;
  text: string;
  html: string;
}

/** mailpit의 목록(`GET /api/v1/messages`)에 있는 메일 하나. 이 도구가 쓰는 필드만 적는다 */
interface MailpitSummary {
  ID: string;
  To: { Address: string }[];
  Subject: string;
}

/** mailpit의 API를 부른다. 브라우저는 컨테이너에 있어 이 주소에 닿지 않을 수 있으므로 `page.request`가 아니라 Node에서 부른다 */
async function mailpit<T>(route: string): Promise<T> {
  const response = await fetch(`${env('KASL_E2E_MAIL_URL')}/api/v1/${route}`);
  if (!response.ok) throw new Error(`메일을 읽지 못했습니다: ${route} ${String(response.status)}`);
  return (await response.json()) as T;
}

/** 그 주소로 간 메일. 최근 것이 먼저다 */
async function mailsTo(to: string, subject?: RegExp): Promise<MailpitSummary[]> {
  const { messages } = await mailpit<{ messages: MailpitSummary[] }>('messages?limit=500');
  return messages.filter(
    (mail) =>
      mail.To.some((recipient) => recipient.Address === to) &&
      (subject === undefined || subject.test(mail.Subject)),
  );
}

/**
 * 그 주소로 간 메일 가운데 제목이 맞는 것의 수.
 *
 * 메일은 화면의 응답과 따로 나간다. 가지 않았다는 것(0통, 더 가지 않음)은 갔다면 먼저 왔을 다른 메일이 온 것이나 전송이 끝난 것을
 * 확인한 뒤에 본다.
 */
export async function mailCount(to: string, subject: RegExp): Promise<number> {
  return (await mailsTo(to, subject)).length;
}

/**
 * 그 주소로 간 메일 가운데 가장 최근 것을 꺼낸다. 링크 메일은 커밋 뒤에 따로 보내므로 올 때까지 기다린다.
 *
 * @param timeout 기다릴 시간. 알림 메일(발송 대기에 쌓였다가 20초마다 나간다)은 `OUTBOX_WAIT`를 준다
 */
export async function latestMail(
  to: string,
  subject?: RegExp,
  timeout = 5_000,
): Promise<ReceivedMail> {
  let found: MailpitSummary | undefined;
  await expect
    .poll(
      async () => {
        [found] = await mailsTo(to, subject);
        return found !== undefined;
      },
      { message: `${to}로 간 메일`, timeout, intervals: [250, 500, 1_000] },
    )
    .toBe(true);
  if (found === undefined) throw new Error(`${to}로 간 메일이 없습니다`);
  const mail = await mailpit<{ Subject: string; Text: string; HTML: string }>(
    `message/${found.ID}`,
  );
  // 메일의 줄 끝은 CRLF다
  const lines = (value: string) => value.replaceAll('\r\n', '\n');
  return { subject: mail.Subject, text: lines(mail.Text), html: lines(mail.HTML) };
}

/** 메일 본문의 6자리 인증 코드(회원 가입·이메일 변경) */
export function codeIn(mail: ReceivedMail): string {
  const found = /(?:인증 코드|code)\D{0,20}(\d{6})(?!\d)/i.exec(mail.text);
  if (found === null) throw new Error(`메일에 인증 코드가 없습니다: ${mail.subject}`);
  return found[1] ?? '';
}

/** 메일 본문에서 이 사이트의 링크(토큰은 `#` 뒤)를 꺼내 경로만 돌려준다 */
export function linkIn(mail: ReceivedMail): string {
  const base = env('KASL_E2E_BASE_URL');
  const match = new RegExp(`${base.replace(/[.]/g, '\\.')}(/[^\\s"<>]*#[^\\s"<>]+)`).exec(
    mail.text,
  );
  if (match?.[1] === undefined) throw new Error(`메일에 링크가 없습니다: ${mail.subject}`);
  return match[1];
}

/** 한 쪽짜리 빈 PDF를 바이트로 만든다(실제 서버는 문서의 내용을 검사한다. 저장소에 테스트용 파일을 두지 않는다) */
export function pdf(): Buffer {
  const objects = [
    '<< /Type /Catalog /Pages 2 0 R >>',
    '<< /Type /Pages /Kids [3 0 R] /Count 1 >>',
    '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 200 200] >>',
  ];
  let body = '%PDF-1.4\n';
  const offsets: number[] = [];
  objects.forEach((object, index) => {
    offsets.push(body.length);
    body += `${String(index + 1)} 0 obj\n${object}\nendobj\n`;
  });
  const xref = body.length;
  body += `xref\n0 ${String(objects.length + 1)}\n0000000000 65535 f \n`;
  for (const offset of offsets) body += `${String(offset).padStart(10, '0')} 00000 n \n`;
  body += `trailer\n<< /Size ${String(objects.length + 1)} /Root 1 0 R >>\nstartxref\n${String(xref)}\n%%EOF\n`;
  return Buffer.from(body, 'latin1');
}

/**
 * 악성프로그램 테스트 문자열(EICAR). 백신이 저장소의 파일을 잡지 않게 나눠 적는다. 개발 환경의 테스트용 검사기도 이 문자열을
 * 탐지한다
 */
export function eicar(): Buffer {
  return Buffer.from(
    ['X5O!P%@AP[4\\PZX54(P^)7CC)7}$', 'EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*'].join(''),
    'latin1',
  );
}

/** 본문 서식 도구 */
export const toolbar = (page: Page) => page.getByRole('toolbar', { name: '본문 서식 도구' });
/** 공개 상태 부품과 그 안의 상태 줄 */
export const publishPanel = (page: Page) => page.getByRole('region', { name: '공개 상태' });
export const statusLine = (page: Page) => publishPanel(page).locator('p[tabindex="-1"]');

/**
 * 초안 작성 도우미에서 지금 단계의 보이는 칸 가운데 비어 있는 것을 채운다: 라디오·체크박스는 첫 선택지, 글은 견본 글, 목록에서 고르기는 첫 값.
 * 고른 값에 따라 칸이 새로 나타나거나 사라지므로 하나를 채울 때마다 다시 찾는다
 */
export async function fillVisibleFields(page: Page): Promise<void> {
  const questions = main(page).locator('[data-kasl-policy-question]');
  for (let filled = 0; filled < 100; filled++) {
    if (await fillOne(questions)) continue;
    if (!(await fillList(page, questions))) return;
  }
  throw new Error('입력란을 100번 채웠는데도 채울 입력란이 남아 있습니다');
}

/** 꼭 채워야 하는데 빈 목록에 항목을 하나 추가하거나, 더 입력할 것이 남은 항목을 채운다. 없으면 false */
async function fillList(page: Page, questions: Locator): Promise<boolean> {
  const add = questions
    .locator('fieldset')
    .filter({ hasText: '하나 이상 추가해 주세요.' })
    .getByRole('button', { name: /추가$/u });
  const edit = questions
    .getByRole('row')
    .filter({ hasText: '입력할 항목 있음' })
    .getByRole('button', { name: /수정$/u });
  const open = add.or(edit);
  if ((await open.count()) === 0) return false;
  await open.first().click();
  const dialog = page.getByRole('dialog');
  await expect(dialog).toBeVisible();
  for (let filled = 0; filled < 20 && (await fillOne(dialog)); filled++);
  await dialog.getByRole('button', { name: /^표에 (추가|반영)$/u }).click();
  await expect(dialog).toHaveCount(0);
  return true;
}

/** 비어 있는 칸 하나를 채운다. 채울 것이 없으면 false */
async function fillOne(questions: Locator): Promise<boolean> {
  for (const group of await questions.locator('[role="radiogroup"]:visible').all()) {
    if ((await group.locator('input[type="radio"]:checked').count()) === 0) {
      await group.getByRole('radio').first().check();
      return true;
    }
  }
  for (const set of await questions.locator('fieldset:visible').all()) {
    const boxes = set.getByRole('checkbox');
    if (
      (await boxes.count()) > 0 &&
      (await set.locator('input[type="checkbox"]:checked').count()) === 0
    ) {
      await boxes.first().check();
      return true;
    }
  }
  for (const combobox of await questions.locator('[role="combobox"]:visible').all()) {
    if ((await combobox.innerText()).trim() === '선택하지 않음') {
      await chooseOption(combobox, { index: 1 });
      return true;
    }
  }
  for (const input of await questions.locator('input:visible, textarea:visible').all()) {
    const type = (await input.getAttribute('type')) ?? 'text';
    if (type === 'radio' || type === 'checkbox' || (await input.inputValue()) !== '') continue;
    await input.fill('견본으로 적은 값');
    return true;
  }
  return false;
}

/** 찾아서 고르는 칸의 대화상자를 연다([회원 찾기] 같은 버튼) */
export async function openPicker(
  page: Page,
  scope: Locator,
  button: string | RegExp,
): Promise<Locator> {
  await scope.getByRole('button', { name: button, exact: true }).click();
  const dialog = page.getByRole('dialog', { name: button, exact: true });
  await expect(dialog.getByRole('searchbox', { name: '검색어 (필수)' })).toBeFocused();
  return dialog;
}

/** 연 대화상자에서 검색해 표의 행 하나를 고른다. `row`는 선택 칸의 이름("제목 (12번) 선택")이다 */
export async function checkRow(
  dialog: Locator,
  words: string,
  row: string | RegExp,
): Promise<void> {
  await dialog.getByRole('searchbox', { name: '검색어 (필수)' }).fill(words);
  await dialog.getByRole('button', { name: '검색', exact: true }).click();
  await dialog
    .getByRole('table', { name: /검색 결과/ })
    .getByLabel(row)
    .check();
}

/** 대화상자를 열어 검색하고, 행 하나를 골라 [선택]을 누른다 */
export async function pickFrom(
  page: Page,
  scope: Locator,
  button: string | RegExp,
  words: string,
  row: string | RegExp,
): Promise<void> {
  const dialog = await openPicker(page, scope, button);
  await checkRow(dialog, words, row);
  await dialog.getByRole('button', { name: '선택', exact: true }).click();
  await expect(dialog).toHaveCount(0);
}
