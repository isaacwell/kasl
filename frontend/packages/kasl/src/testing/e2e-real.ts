import { appendFileSync, existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import {
  type BrowserContext,
  type Locator,
  type Page,
  test as base,
  expect,
} from '@playwright/test';
import { isWebKitCancelledSameOriginFetch } from './webkit-fetch.ts';

export { isWebKitCancelledSameOriginFetch };

/**
 * `@isaacwell/kasl/testing/e2e-real`: 실제 서버 E2E가 함께 쓰는 도구.
 * 사이트의 `playwright.real.config.ts`(`kaslRealE2eConfig()`, `@isaacwell/kasl-config/playwright`)와 `e2e/real/*.spec.ts`가 쓴다.
 * 서버의 상태를 바꾸는 뒷문은 없다: 데이터는 화면으로 만든다.
 *
 * 환경 변수(사이트의 `./kasl test e2e`, KASL 저장소의 `./kasl-repo test e2e demo`가 `KASL_E2E_STACK` 파일로 넘긴다)는 처음 쓸 때 읽는다:
 * 이 모듈을 가져오기만 해서는 실패하지 않는다.
 */

function env(name: string): string {
  const value = process.env[name];
  if (value === undefined || value === '')
    throw new Error(
      `${name}이 없습니다 (사이트는 ./kasl test e2e, KASL 저장소는 ./kasl-repo test e2e demo로 실행하세요)`,
    );
  return value;
}

/** 관리자 화면의 주소 (`kasl.admin.path`. e2e-real이 정한다) */
export const adminPath = (): string => env('KASL_E2E_ADMIN_PATH');
/** 첫 관리자의 아이디 (`kasl.admin.bootstrap-username`) */
export const adminUsername = (): string => env('KASL_E2E_ADMIN_USERNAME');
/** 서버 명령 `issue-reset-link`가 발급한 첫 관리자의 설정 링크가 든 파일 */
export const setupLinkFile = (): string => path.join(env('KASL_E2E_STATE_DIR'), 'setup-link');
const authDir = () => path.join(env('KASL_E2E_STATE_DIR'), 'auth');

/** 가상 인증기의 패스키(개인 키 포함). 테스트용 키이고 `build/` 아래에만 둔다 */
interface StoredPasskey {
  id: string;
  rpId: string;
  userHandle: string;
  privateKey: string;
  publicKey: string;
  signCount: number;
}

const passkeyFile = (account: string) => path.join(authDir(), `${account}.json`);

export function hasPasskey(account: string): boolean {
  return existsSync(passkeyFile(account));
}

/** 가상 인증기에 든 패스키를 파일로 옮긴다. 서버는 서명 횟수가 되감기면 거부하므로 로그인할 때마다 적어 둔다 */
export async function savePasskeys(context: BrowserContext, account: string): Promise<void> {
  const held = await context.credentials.get({ rpId: 'localhost' });
  const known = hasPasskey(account)
    ? (JSON.parse(readFileSync(passkeyFile(account), 'utf8')) as StoredPasskey)
    : null;
  const current = known === null ? held[0] : held.find((item) => item.id === known.id);
  if (current === undefined) return;
  mkdirSync(authDir(), { recursive: true, mode: 0o700 });
  writeFileSync(passkeyFile(account), JSON.stringify(current), { mode: 0o600 });
}

export async function seedPasskey(context: BrowserContext, account: string): Promise<void> {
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

/** 로그 누출 검사가 찾을 수 있는 가장 짧은 값. kasl-test의 `LogLeakMarkers.MIN_LENGTH`와 같다 */
const LOG_LEAK_MIN_LENGTH = 8;

function findableMarker(value: string): boolean {
  return value.length >= LOG_LEAK_MIN_LENGTH && !/[\r\n]/.test(value);
}

/**
 * 로그 누출 검사의 표시 값: 이 값이 띄운 앱의 기록(`app.log` 등)에 나오면 e2e-real이 실패한다. 테스트가 넣는 비밀스러운 값
 * (가짜 전화번호, 이름, 메일 링크의 토큰)을 알린다. 이메일·전화번호·주민등록번호 모양은 알리지 않아도 모양으로 찾는다. 브라우저의 쿠키와
 * 비밀번호 칸에 넣은 값은 `test`가 알아서 알린다(`browser.newContext()`로 따로 연 브라우저는 그 테스트가 직접 알린다).
 * 값은 e2e-real의 상태 폴더에 쌓인다. e2e-real 밖(상태 폴더가 없을 때)에서는 아무것도 하지 않는다.
 *
 * @throws Error 값이 8자보다 짧거나 줄바꿈이 있으면(검사가 찾을 수 없는 값이다. 길고 흔하지 않은 값으로 바꾼다)
 */
export function registerLogLeakMarker(...values: (string | null | undefined)[]): void {
  const lines: string[] = [];
  for (const value of values) {
    if (value === null || value === undefined) continue;
    if (!findableMarker(value)) {
      // 값 자체는 찍지 않는다(이 메시지도 기록에 남는다)
      throw new Error(
        `로그 누출 검사가 찾을 수 없는 표시 값입니다(길이 ${value.length}): ${LOG_LEAK_MIN_LENGTH}자 이상이고 줄바꿈이 없어야 합니다`,
      );
    }
    lines.push(`+${value}\n`);
  }
  const dir = process.env['KASL_E2E_STATE_DIR'];
  if (dir === undefined || dir === '' || !existsSync(dir) || lines.length === 0) return;
  appendFileSync(path.join(dir, 'log-leak-markers.txt'), lines.join(''), { mode: 0o600 });
}

/**
 * 로그 누출 검사의 자동 픽스처: 테스트가 끝날 때 그 브라우저의 쿠키(세션, CSRF)와 비밀번호 칸에 넣은 값을 표시 값으로 알린다.
 * 이 모듈의 `test`에 붙어 있다. 자기 `test`를 따로 만드는 곳(데모 사이트)은 `logLeakMarkers: [logLeakMarkersFixture, { auto: true }]`로 붙인다.
 */
export async function logLeakMarkersFixture(
  { context }: { context: BrowserContext },
  provide: (value: undefined) => Promise<void>,
): Promise<void> {
  const typed = new Set<string>();
  await context.exposeBinding('kaslLogLeakMarker', (_source, value: unknown) => {
    if (typeof value === 'string' && findableMarker(value)) typed.add(value);
  });
  await context.addInitScript(() => {
    document.addEventListener(
      'input',
      (event) => {
        const target = event.target;
        if (target instanceof HTMLInputElement && target.type === 'password') {
          const report = (window as unknown as { kaslLogLeakMarker?: (value: string) => unknown })
            .kaslLogLeakMarker;
          void report?.(target.value);
        }
      },
      true,
    );
  });
  await provide(undefined);
  for (const cookie of await context.cookies()) {
    if (findableMarker(cookie.value)) typed.add(cookie.value);
  }
  registerLogLeakMarker(...typed);
}

interface Fixtures {
  /** 화면에서 일어난 문제(CSP 위반, 잡히지 않은 예외, 5xx 응답). 테스트가 끝날 때 비어 있어야 한다 */
  problems: string[];
  /** 이 테스트의 브라우저로 로그인한 계정들(끝날 때 서명 횟수를 적어 둔다) */
  signedIn: Set<string>;
  /** 로그 누출 검사: 끝날 때 이 브라우저의 쿠키와 비밀번호 칸에 넣은 값을 표시 값으로 알린다 */
  logLeakMarkers: undefined;
}

export const test = base.extend<Fixtures>({
  problems: [
    async ({ context, browserName, baseURL }, provide) => {
      const problems: string[] = [];
      await context.addInitScript(() => {
        document.addEventListener('securitypolicyviolation', (event) => {
          console.error(`kasl-e2e-csp ${event.violatedDirective} ${event.blockedURI}`);
        });
      });
      context.on('console', (message) => {
        const text = message.text();
        if (/kasl-e2e-csp|Content[ -]Security[ -]Policy|Hydration failed/i.test(text)) {
          problems.push(text);
        }
      });
      context.on('weberror', (error) => {
        // 페이지 이동이 끊은 같은 출처 요청에 WebKit이 남기는 진단 글은 앱의 오류가 아니다
        if (isWebKitCancelledSameOriginFetch(browserName, error.error(), baseURL)) return;
        problems.push(String(error.error()));
      });
      context.on('response', (response) => {
        if (response.status() >= 500) problems.push(`${response.status()} ${response.url()}`);
      });
      await provide(problems);
      expect(problems, '화면에서 일어난 문제').toEqual([]);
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

/**
 * 그 화면의 제목(1단계). 글자로 준 이름은 전체가 같아야 한다: 일부만 맞아도 되면 목록의 제목 "팝업존"이 떠나온 편집 화면의
 * "팝업존 공지 편집"에도 맞아, 저장이 끝나기 전에 다음 줄로 넘어간다. 일부만 볼 때는 정규식을 준다
 */
export const h1 = (page: Page, name: string | RegExp) =>
  page.getByRole('heading', { level: 1, name, exact: true });

/**
 * 화면이 누름을 받을 준비가 될 때까지 기다린다. 첫 HTML은 스크립트가 준비되기 전에도 보여, 버튼이 보인다고 바로 누르면 아무 일도 없을 수 있다.
 * 공개 화면을 `page.goto`나 `page.reload`로 연 뒤 처음 누르기 전에 부른다. 화면 안에서 옮긴 뒤에는 필요 없다
 */
export async function waitUntilReady(page: Page): Promise<void> {
  await expect(page.locator('html[data-kasl-ready]')).toBeAttached();
}

/** 관리자 메뉴 */
export const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });

/**
 * 관리자 메뉴의 링크. 메뉴는 지금 화면이 든 묶음만 펼치므로, 링크가 든 묶음이 접혀 있으면 묶음 이름의 버튼으로 먼저 편다.
 * 보이는 링크를 돌려준다
 */
export async function menuLink(
  page: Page,
  name: string | RegExp,
  options: { exact?: boolean } = {},
): Promise<Locator> {
  const menu = nav(page);
  const anywhere = menu.getByRole('link', { name, ...options, includeHidden: true });
  await anywhere.waitFor({ state: 'attached' });
  const folded = await anywhere.evaluate((element) => {
    const list = element.closest('ul');
    return list?.hidden === true ? list.id : null;
  });
  if (folded !== null) await menu.locator(`button[aria-controls="${folded}"]`).click();
  const link = menu.getByRole('link', { name, ...options });
  await expect(link).toBeVisible();
  return link;
}

/** 관리자 로그인 화면에서 저장해 둔 패스키로 로그인한다. 저장한 세션을 쓰지 않고 실제 로그인 절차를 거친다 */
export async function loginAsAdmin(page: Page, signedIn: Set<string>): Promise<void> {
  await seedPasskey(page.context(), adminUsername());
  signedIn.add(adminUsername());
  await page.goto(`${adminPath()}/login`);
  await page.getByRole('button', { name: '패스키로 로그인' }).click();
  await expect(h1(page, '대시보드')).toBeVisible();
}

/**
 * 첫 관리자 만들기: 앱이 처음 뜰 때 `kasl.admin.bootstrap-username`의 최고관리자를 설정 대기 상태로 만들고, 서버 명령
 * `issue-reset-link`가 설정 링크를 발급한다(e2e-real이 파일로 넘겨준다). 그 링크를 열어 가상 인증기로 패스키를
 * 등록하고, 다른 테스트가 로그인에 쓰게 저장해 둔다. 띄워 둔 서버에 다시 돌리면 이미 등록했으므로 건너뛴다.
 *
 * 사이트의 `e2e/real/first-admin.setup.ts`는 이 함수를 한 번 부른다: `firstAdminSetup();`
 */
export function firstAdminSetup(): void {
  test('설정 링크로 첫 관리자의 패스키를 등록한다', async ({ page, context }) => {
    test.skip(hasPasskey(adminUsername()), '이미 등록했습니다');
    const link = readFileSync(setupLinkFile(), 'utf8').trim();
    await context.credentials.install();

    await page.goto(link);
    await expect(h1(page, '사이트 첫 설정')).toBeVisible();
    // 토큰은 주소에서 바로 지워진다
    await expect(page).toHaveURL(`${adminPath()}/setup`);
    await page.getByLabel('패스키 이름').fill('E2E 가상 인증기');
    // 첫 관리자는 이메일이 없어 여기서 함께 받는다
    await page.getByRole('textbox', { name: /^이메일/ }).fill('owner@example.org');
    await page.getByRole('button', { name: '패스키 등록' }).click();

    await expect(page.getByRole('heading', { name: '패스키를 등록했습니다' })).toBeFocused();
    await savePasskeys(context, adminUsername());
  });
}
