import { deflateSync } from 'node:zlib';
import { type Locator, type Page, expect } from '@playwright/test';
// 가짜 백엔드의 상황 패치. 이 저장소 안에서만 통한다(`vite.config.ts`의 설명 참고)
import type {
  FakeMail,
  FakeWorldPatch,
} from '../../../../frontend/packages/kasl/styleguide/fake-api.ts';
import { awaitStableDate } from '../../../../frontend/packages/kasl/e2e/midnight.ts';

// axe 검사는 코어·사이트와 같은 것을 쓴다. `AxeBuilder`를 직접 부르지 않는다(Firefox가 죽지 않게 하는 처리가 그 안에만 있다)
export { expectNoViolations } from '@isaacwell/kasl/testing/axe';

/**
 * 데모 사이트 E2E가 함께 쓰는 도구. 코어 E2E의 도우미(`frontend/packages/kasl/e2e/auth-helpers.ts`)와 같은 방식이다.
 * 백엔드 대신 개발 서버의 가짜 관리자 API를 쓰고, 패스키는 Playwright의 가상 인증기가 답한다.
 */

/** 개발 서버의 관리자 주소 (`vite.config.ts`의 `ADMIN_BASE`) */
export const ADMIN = '/admin';

/**
 * 편집 영역의 문서 끝으로 가는 키. macOS는 Cmd+↓이고 Ctrl+End는 아무 일도 하지 않는다.
 * 한 줄 입력칸의 끝은 End 대신 →로 간다(Tab으로 들어가면 글이 모두 선택되어 있고, macOS의 End는 커서를 옮기지 않는다).
 * 브라우저가 저장소의 브라우저 컨테이너(`PW_TEST_CONNECT_WS_ENDPOINT`)에 있으면 OS와 관계없이 리눅스라 Ctrl+End다.
 */
export const END_OF_DOCUMENT =
  process.platform === 'darwin' && process.env['PW_TEST_CONNECT_WS_ENDPOINT'] === undefined
    ? 'Meta+ArrowDown'
    : 'Control+End';

export type Theme = 'light' | 'dark';
export type { FakeWorldPatch };

/** 가짜 서버의 상황을 바꾼다. 쿠키로 브라우저(테스트)마다 따로 상태를 가진다 */
export async function world(page: Page, patch: FakeWorldPatch): Promise<void> {
  if (patch.reset === true) await awaitStableDate();
  const response = await page.request.post('/__fake/world', { data: patch });
  expect(response.status()).toBe(204);
}

/** 가짜 서버가 그 주소로 보낸 메일. 오래된 것이 먼저다 */
export async function mailsTo(page: Page, to: string): Promise<FakeMail[]> {
  const mails = (await (await page.request.get('/__fake/mails')).json()) as FakeMail[];
  return mails.filter((mail) => mail.to === to);
}

/** 가짜 서버가 그 주소로 마지막으로 보낸 메일의 본문 */
export async function lastMailText(page: Page, to: string): Promise<string> {
  const mail = (await mailsTo(page, to)).at(-1);
  expect(mail, `${to}로 보낸 이메일`).toBeDefined();
  return mail?.text ?? '';
}

/** 가짜 서버가 그 주소로 마지막으로 보낸 메일의 6자리 인증 코드 */
export async function lastMailCode(page: Page, to: string): Promise<string> {
  const code = /인증 코드: (\d{6})/.exec(await lastMailText(page, to));
  expect(code, '메일의 인증 코드').not.toBeNull();
  return code?.[1] ?? '';
}

/**
 * 로그인한 상태(가상 인증기에 그 세션의 패스키가 있다)로 관리자 화면을 연다.
 *
 * @param path 관리자 주소 아래의 경로. 예: `/example-posts`
 * @param patch 가짜 서버의 상황(권한, 빈 목록 등). 기본은 처음 상태의 최고관리자
 */
export async function openLoggedIn(
  page: Page,
  path: string,
  patch: FakeWorldPatch = {},
): Promise<void> {
  const credential = await page.context().credentials.create('localhost');
  await page.context().credentials.install();
  await world(page, {
    reset: true,
    passkeys: [{ credentialId: credential.id, name: '사무실 PC' }],
    ...patch,
  });
  await page.goto(`${ADMIN}${path}`);
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
}

/** 관리자 화면의 테마를 고른다(화면을 열기 전에 부른다) */
export async function chooseTheme(page: Page, theme: Theme): Promise<void> {
  await page.addInitScript((choice) => {
    window.localStorage.setItem('kasl-admin-theme', choice);
  }, theme);
}

/** Tab만 눌러 그 요소까지 간다(마우스를 쓰지 않는다) */
export async function tabTo(
  page: Page,
  target: Locator,
  key: 'Tab' | 'Shift+Tab' = 'Tab',
): Promise<void> {
  for (let presses = 0; presses < 80; presses += 1) {
    if (await target.evaluate((element) => element === document.activeElement)) return;
    await page.keyboard.press(key);
  }
  await expect(target).toBeFocused();
}

/** Tab으로 그 버튼(이나 링크)까지 가서 Enter로 누른다 */
export async function press(
  page: Page,
  target: Locator,
  key: 'Tab' | 'Shift+Tab' = 'Tab',
): Promise<void> {
  await tabTo(page, target, key);
  await page.keyboard.press('Enter');
}

/** 가짜 서버에 저장된 값을 읽는다(화면을 거치지 않고 저장 결과를 확인한다) */
export async function server<T>(page: Page, url: string): Promise<T> {
  const response = await page.request.get(url);
  expect(response.status()).toBe(200);
  return (await response.json()) as T;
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
/** 화면 낭독기 알림 영역 (`announce`) */
export const liveRegion = (page: Page) => page.locator('[data-kasl-live] [role="status"]');
/** 관리자 메뉴 */
export const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });
/** 본문 영역 */
export const main = (page: Page) => page.getByRole('main');
/** 공개 상태 부품과 그 안의 상태 줄(상태가 바뀌면 초점이 여기로 온다) */
export const publishPanel = (page: Page) => page.getByRole('region', { name: '공개 상태' });
export const statusLine = (page: Page) => publishPanel(page).locator('p[tabindex="-1"]');
/** 본문 에디터의 편집 영역 */
export const editorArea = (page: Page, name = '본문') => page.getByRole('textbox', { name });

/**
 * axe로 검사할 화면을 주소로 바로 연다. 그 화면이 다 그려졌음을 CSS 선택자(`ready`)로 기다린다.
 *
 * 로케이터로 기다리지 않고 페이지 안의 조건으로만 기다린다. 이 방식이 더 빠르다.
 * 가짜 서버의 처음 상태는 로그인한 최고관리자라 가상 인증기도 켜지 않는다.
 */
export async function openForAxe(
  page: Page,
  path: string,
  ready: string,
  theme: Theme,
  patch: FakeWorldPatch = {},
): Promise<void> {
  await chooseTheme(page, theme);
  await world(page, { reset: true, ...patch });
  await page.goto(`${ADMIN}${path}`);
  await page.waitForFunction((selector) => document.querySelector(selector) !== null, ready);
}

function crc32(bytes: Uint8Array): number {
  let crc = 0xffffffff;
  for (const byte of bytes) {
    crc ^= byte;
    for (let bit = 0; bit < 8; bit += 1) crc = (crc >>> 1) ^ (crc & 1 ? 0xedb88320 : 0);
  }
  return (crc ^ 0xffffffff) >>> 0;
}

/** 브라우저가 실제로 디코딩할 수 있는 단색 PNG를 바이트로 만든다(저장소에 테스트용 파일을 두지 않는다) */
export function png(width: number, height: number): Buffer {
  const chunk = (type: string, data: Buffer): Buffer => {
    const body = Buffer.concat([Buffer.from(type, 'ascii'), data]);
    const length = Buffer.alloc(4);
    length.writeUInt32BE(data.length);
    const crc = Buffer.alloc(4);
    crc.writeUInt32BE(crc32(body));
    return Buffer.concat([length, body, crc]);
  };
  const header = Buffer.alloc(13);
  header.writeUInt32BE(width, 0);
  header.writeUInt32BE(height, 4);
  header.set([8, 2, 0, 0, 0], 8);
  // 줄마다 필터 바이트 0 + RGB
  const row = Buffer.concat([Buffer.from([0]), Buffer.alloc(width * 3, 0x66)]);
  const pixels = Buffer.concat(Array.from({ length: height }, () => row));
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', header),
    chunk('IDAT', deflateSync(pixels)),
    chunk('IEND', Buffer.alloc(0)),
  ]);
}

/**
 * 관리자 메뉴의 링크. 메뉴는 지금 화면이 든 묶음만 펼치므로, 링크가 든 묶음이 접혀 있으면 묶음 이름의 버튼으로 먼저 편다.
 * 보이는 링크를 돌려준다
 */
export async function menuLink(
  page: Page,
  name: string | RegExp,
  options: { exact?: boolean } = {},
): Promise<Locator> {
  const menu = page.getByRole('navigation', { name: '관리자 메뉴' });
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

/** 관리자 메뉴의 묶음을 모두 편다. 메뉴 전체의 이름·순서(화면 구조)를 볼 때 쓴다: 메뉴는 지금 화면이 든 묶음만 펼친다 */
export async function expandMenuGroups(page: Page): Promise<void> {
  const menu = page.getByRole('navigation', { name: '관리자 메뉴' });
  await expect(menu.getByRole('heading', { level: 2 }).first()).toBeVisible();
  const folded = menu.locator('h2 button[aria-expanded="false"]');
  while ((await folded.count()) > 0) await folded.first().click();
}
