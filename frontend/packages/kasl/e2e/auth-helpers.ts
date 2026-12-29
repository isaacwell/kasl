import { type BrowserContext, type Locator, type Page, expect } from '@playwright/test';
import type { FakeMail, FakeWorldPatch } from '../styleguide/fake-api.ts';
import { awaitStableDate } from './midnight.ts';

/**
 * 관리자 인증·관리 화면 E2E가 함께 쓰는 도구. 백엔드 대신 스타일 가이드 서버(개발 서버, E2E는 개발 모드 번들의
 * 미리보기 서버)의 가짜 API(`styleguide/fake-api.ts`)를 쓰고, 패스키는 Playwright의 가상 인증기
 * (`browserContext.credentials`)가 답한다.
 *
 * WebAuthn의 RP ID는 도메인이어야 해서(IP 주소 불가) 이 화면들의 E2E는 `localhost`로 연다.
 */
export const E2E_PORT = Number(process.env['KASL_E2E_PORT'] ?? 5331);
export const LOCALHOST = `http://localhost:${E2E_PORT}`;

/**
 * 편집 영역의 문서 끝으로 가는 키. macOS는 Cmd+↓이고 Ctrl+End는 커서를 옮기지 않는다.
 * 브라우저가 저장소의 브라우저 컨테이너(`PW_TEST_CONNECT_WS_ENDPOINT`)에 있으면 OS와 관계없이 리눅스라 Ctrl+End다.
 */
export const END_OF_DOCUMENT =
  process.platform === 'darwin' && process.env['PW_TEST_CONNECT_WS_ENDPOINT'] === undefined
    ? 'Meta+ArrowDown'
    : 'Control+End';

export type Theme = 'light' | 'dark';

/** 가짜 서버의 상황을 바꾼다. 쿠키로 브라우저(테스트)마다 따로 상태를 가진다 */
export async function world(page: Page, patch: FakeWorldPatch): Promise<void> {
  if (patch.reset === true) await awaitStableDate();
  const response = await page.request.post('/__fake/world', { data: patch });
  expect(response.status()).toBe(204);
}

/** 가짜 서버가 보낸 메일. 오래된 것이 먼저다 */
export async function sentMails(page: Page): Promise<FakeMail[]> {
  return (await (await page.request.get('/__fake/mails')).json()) as FakeMail[];
}

/**
 * 가짜 서버가 그 주소로 마지막에 보낸 메일의 링크를 연다. 메일의 링크는 화면을 새로 받으므로, 지금 화면과 `#` 뒤만 다른
 * 주소여도 새로 받도록 빈 화면을 거친다
 */
export async function openMailLink(page: Page, to: string, subject: string): Promise<void> {
  // 메일을 보내는 요청의 응답을 화면이 받기 전에 부를 수 있어 올 때까지 기다린다
  let mail: FakeMail | undefined;
  await expect
    .poll(
      async () => {
        mail = (await sentMails(page)).filter((sent) => sent.to === to).at(-1);
        return mail?.subject;
      },
      { message: `${to}로 보낸 메일` },
    )
    .toContain(subject);
  const link = /https?:\/\/\S+#\S+/.exec(mail?.text ?? '')?.[0];
  if (link === undefined) throw new Error(`메일에 링크가 없습니다: ${subject}`);
  await page.goto('about:blank');
  await page.goto(link);
}

/** 가상 인증기를 켠다. 미리 넣은 패스키가 있으면 그 id를 돌려준다 */
export async function authenticator(context: BrowserContext, seed = false): Promise<string> {
  const credential = seed ? await context.credentials.create('localhost') : null;
  await context.credentials.install();
  return credential?.id ?? '';
}

/** 로그인한 상태(가상 인증기에 그 세션의 패스키가 있다)의 가짜 서버를 준비한다 */
export async function loggedInWorld(page: Page, patch: FakeWorldPatch = {}): Promise<void> {
  const credentialId = await authenticator(page.context(), true);
  await world(page, {
    reset: true,
    passkeys: [
      { credentialId, name: '사무실 PC' },
      { credentialId: 'c2Vjb25kLWtleQ', name: '내 휴대폰' },
    ],
    ...patch,
  });
}

/** 로그인한 상태(가상 인증기에 그 세션의 패스키가 있다)로 화면을 연다 */
export async function openLoggedIn(
  page: Page,
  path: string,
  patch: FakeWorldPatch = {},
): Promise<void> {
  await loggedInWorld(page, patch);
  await page.goto(path);
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
}

/** 본문의 탭을 누른다. 이름에 붙는 건수는 빼고 앞부분만 준다 */
export async function openTab(page: Page, name: string): Promise<void> {
  const tab = page.getByRole('main').getByRole('tab', { name });
  await tab.click();
  await expect(tab).toHaveAttribute('aria-selected', 'true');
}

/** 그 선택자의 요소가 생길 때까지 페이지 안에서 기다린다 */
export async function present(page: Page, selector: string): Promise<void> {
  await page.waitForFunction((target) => document.querySelector(target) !== null, selector);
}

/**
 * axe를 돌릴 화면을 로그인한 상태로 연다. `openLoggedIn`과 같지만 `expect(locator)`로 되풀이해 기다리지 않고
 * 페이지 안의 조건(`present`)으로만 기다린다. `openLoggedIn`으로 열어도 된다.
 *
 * ## axe와 Firefox의 페이지 충돌("Page crashed")
 *
 * Playwright의 Firefox 빌드는 같은 요소의 `ariaLabelledByElements`를 두 자바스크립트 세계에서 읽으면 페이지가 죽는다.
 * - Playwright는 `getByRole(…, { name })`의 이름을 계산할 때 격리된 세계에서 읽는다. 이름 없는 `getByRole`, `getByText`,
 *   CSS 로케이터는 읽지 않는다.
 * - axe는 `aria-labelledby`를 보는 규칙(`aria-allowed-attr`, `nested-interactive`, `target-size` 등)에서
 *   페이지 세계로 읽는다.
 * - 어느 쪽이 먼저 읽어도 죽는다. 끄는 Firefox 설정(`firefoxUserPrefs`)은 없다.
 *
 * `src/testing/axe.ts`의 `runAxe`가 axe가 도는 동안 이 속성을 페이지 세계에서 가려 막는다(`withoutElementReflection`).
 * 그래서 테스트에서 지킬 것은 셋이다.
 * - axe를 `AxeBuilder`로 직접 부르지 않는다. `expectNoViolations`나 `runAxe`를 쓴다.
 * - 이 속성을 읽는 코드를 `page.evaluate`에 넣지 않는다.
 * - 방금 올린 이미지에 `toHaveJSProperty('naturalWidth', …)`를 쓰지 않는다. Firefox에서 페이지가 죽을 수 있다(원인 미확인).
 */
export async function openForAxe(
  page: Page,
  path: string,
  patch: FakeWorldPatch = {},
): Promise<void> {
  await loggedInWorld(page, patch);
  await page.goto(path);
  await present(page, 'h1');
}

export async function useTheme(page: Page, theme: Theme): Promise<void> {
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
  // 메뉴가 늘면 본문의 요소까지 가는 Tab 수도 는다(선택 모듈의 메뉴 포함). 넉넉한 상한까지만 누른다
  for (let presses = 0; presses < 100; presses += 1) {
    if (await target.evaluate((element) => element === document.activeElement)) return;
    await page.keyboard.press(key);
  }
  await expect(target).toBeFocused();
}

/**
 * 안의 제목으로 대화상자를 찾는다. 대화상자의 이름은 제목에서 오므로 `getByRole(role, { name })`을 써도 된다.
 */
export const dialogTitled = (page: Page, role: 'dialog' | 'alertdialog', title: string) =>
  page.getByRole(role).filter({ has: page.getByRole('heading', { name: title, exact: true }) });

export const liveRegion = (page: Page) => page.locator('[data-kasl-live] [role="status"]');
/**
 * 그 화면의 제목(1단계). 글자로 준 이름은 전체가 같아야 한다: 일부만 맞아도 되면 목록의 제목 "팝업존"이 떠나온 편집 화면의
 * "팝업존 공지 편집"에도 맞아, 저장이 끝나기 전에 다음 줄로 넘어간다. 일부만 볼 때는 정규식을 준다
 */
export const h1 = (page: Page, name: string | RegExp) =>
  page.getByRole('heading', { level: 1, name, exact: true });

/**
 * 버튼 옆 상태 줄(`ActionStatus`)의 읽히는 부분. 같은 화면에 머무는 저장·처리의 결과("〈시각〉에 저장했습니다")를 여기서 본다.
 * 글로 거른다: 한 화면에 상태 줄이 여럿일 수 있다.
 */
export const actionStatus = (page: Page, text: string | RegExp) =>
  page.locator('main [role="status"][data-kasl-action-status]').filter({ hasText: text });

/** "〈시각〉에 저장했습니다." (한국어 화면의 시각 표기: "오후 3:04:12") */
export const SAVED_AT = /(오전|오후) \d{1,2}:\d{2}:\d{2}에 저장했습니다\./;

/** "〈시각〉에 처리했습니다." */
export const DONE_AT = /(오전|오후) \d{1,2}:\d{2}:\d{2}에 처리했습니다\./;

/** 버튼 아래 상태 줄에 보이는 실패의 이유. 같은 줄의 읽히는 부분(role="status")은 실패하면 비어 있어 뺀다 */
export const failedStatus = (page: Page, text: string | RegExp) =>
  page.locator('main [data-kasl-action-status="failed"]:not([role])').filter({ hasText: text });

/** 목록 위의 버튼(`opener`)을 눌러 등록 대화상자(제목 `title`)를 연다 */
export async function openAdd(page: Page, opener: string, title = opener): Promise<Locator> {
  await page.getByRole('main').getByRole('button', { name: opener, exact: true }).click();
  const dialog = page.getByRole('dialog', { name: title, exact: true });
  await expect(dialog).toBeVisible();
  return dialog;
}

/** 상태 줄이 없는 동작의 실패를 보이는 오류 대화상자 */
export const failureDialog = (page: Page) =>
  page.getByRole('alertdialog', { name: '처리하지 못했습니다', exact: true });

/** 오류 대화상자를 닫는다 */
export async function closeFailure(page: Page): Promise<void> {
  await failureDialog(page).getByRole('button', { name: '닫기' }).click();
  await expect(failureDialog(page)).toHaveCount(0);
}

export { expectNoViolations } from './axe.ts';

/**
 * 관리자 메뉴의 링크. 메뉴는 지금 화면이 든 묶음만 펼치므로, 링크가 든 묶음이 접혀 있으면 묶음 이름의 버튼으로 먼저 편다.
 * 보이는 링크를 돌려준다.
 *
 * 먼저 메뉴가 주소에 맞게 그려지기를 기다린다: 링크를 누르면 주소는 바로 바뀌지만 새 화면과 메뉴(지금 위치 표시, 펼친 묶음)는
 * 라우터의 전환이 끝나야 바뀐다. 그 사이에 묶음이 펼쳐졌는지 보면 옛 화면의 묶음을 보고, 곧 새 화면의 묶음 상태로 접힌다
 */
export async function menuLink(
  page: Page,
  name: string | RegExp,
  options: { exact?: boolean } = {},
): Promise<Locator> {
  const menu = page.getByRole('navigation', { name: '관리자 메뉴' });
  await expect.poll(() => menu.evaluate(menuMatchesAddress)).toBe(true);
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

/**
 * 메뉴의 지금 위치 표시(`aria-current="page"`)가 주소와 맞는지. 메뉴 링크는 주소가 같거나(대시보드 `/`는 같을 때만)
 * 주소가 그 링크 아래(`/roles/1`)일 때 지금 위치다. 최고관리자가 내부 관리계획의 읽기 화면에 있을 때는 관리 화면의 메뉴가
 * 지금 위치다. 브라우저 안에서 돈다
 */
function menuMatchesAddress(menu: HTMLElement): boolean {
  const path = location.pathname;
  return Array.from(menu.querySelectorAll('a[href]')).every((link) => {
    const to = new URL((link as HTMLAnchorElement).href).pathname;
    const here =
      to === path ||
      (to !== '/' && path.startsWith(`${to}/`)) ||
      (to === '/internal-plan-documents' && path === '/internal-plan');
    return (link.getAttribute('aria-current') === 'page') === here;
  });
}

/**
 * 관리자 메뉴의 묶음이 보일 때까지 기다린다. 모듈이 메뉴 항목을 확인하는 동안(navPending) 메뉴는 대시보드만 그리고 묶음은 확정된 뒤에
 * 그린다: 그 전에 묶음을 세면 0개라 펼 것도, 넘칠 것도 없는 것으로 보인다
 */
export async function menuGroupsShown(page: Page): Promise<void> {
  const menu = page.getByRole('navigation', { name: '관리자 메뉴' });
  await expect(menu.getByRole('heading', { level: 2 }).first()).toBeVisible();
}

/** 관리자 메뉴의 묶음을 모두 편다. 메뉴 전체의 이름·순서(화면 구조)를 볼 때 쓴다: 메뉴는 지금 화면이 든 묶음만 펼친다 */
export async function expandMenuGroups(page: Page): Promise<void> {
  const menu = page.getByRole('navigation', { name: '관리자 메뉴' });
  await menuGroupsShown(page);
  const folded = menu.locator('h2 button[aria-expanded="false"]');
  while ((await folded.count()) > 0) await folded.first().click();
}

/** 초안 작성 도우미의 마지막 단계까지 간다. 초안을 만들거나 바꾸는 주 버튼은 마지막 단계에만 있다 */
export async function toLastPolicyStep(page: Page): Promise<void> {
  const heading = page.locator('[data-kasl-policy-step]');
  for (;;) {
    const [, at = '', total = ''] = /(\d+)\/(\d+)/.exec(await heading.innerText()) ?? [];
    if (at === total) return;
    await page.getByRole('button', { name: '다음 단계' }).click();
    await expect(heading).toHaveAttribute('data-kasl-policy-step', String(Number(at) + 1));
  }
}

/**
 * 시행 화면에서 관리자가 확인할 것에 모두 답한다: 시스템이 판정하지 못해 묻는 것(답이 둘이면 "본문의 다른 곳에 적었습니다")과 본문 확인.
 * 묻는 것이 없는 초안이면 본문 확인만 한다
 */
export async function confirmPolicy(page: Page): Promise<void> {
  const read = page.getByRole('checkbox', { name: /^본문을 읽었고/ });
  await expect(read).toBeVisible();
  for (const question of await page.locator('[data-kasl-policy-question]').all()) {
    await question.locator('input').first().check();
  }
  await read.check();
}
