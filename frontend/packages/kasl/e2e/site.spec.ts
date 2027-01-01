import { type Page, expect, test } from '@playwright/test';
import {
  END_OF_DOCUMENT,
  LOCALHOST,
  SAVED_AT,
  actionStatus,
  confirmPolicy,
  dialogTitled,
  expectNoViolations,
  failedStatus,
  h1,
  loggedInWorld,
  menuLink,
  openForAxe,
  openLoggedIn,
  present,
  tabTo,
  useTheme,
  world,
  toLastPolicyStep,
  openAdd,
} from './auth-helpers.ts';
import type { FakeWorldPatch } from '../styleguide/fake-api.ts';
import { holdEditorBundle } from './editor-helpers.ts';
import { chooseOption } from './select-helpers.ts';

/*
 * 사이트 운영 화면: 옛 주소 연결(`/redirects`), 사이트 설정과 AI 크롤러(`/site-settings`),
 * 개인정보 처리방침과 아동용 개인정보 안내(`/policy-documents`), 내부 관리계획(`/internal-plan-documents`), 시행 중인 내부 관리계획 읽기(`/internal-plan`).
 * 가짜 서버의 처음 상태: 리다이렉트 3건, 처리방침은 이전 버전 하나와 시행 중인 버전 하나, 내부 관리계획은 없다.
 */

// 재인증(패스키)을 거치는 화면이 있다. WebAuthn의 RP ID는 도메인이어야 해서 `localhost`로 연다
test.use({ baseURL: LOCALHOST });

const main = (page: Page) => page.getByRole('main');
const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });
const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });
async function noSideScroll(page: Page): Promise<void> {
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    ),
  ).toBeLessThanOrEqual(0);
}

test.describe('옛 주소 연결', () => {
  test('화면 구조', async ({ page }) => {
    await openLoggedIn(page, '/redirects');
    await expect(main(page).getByRole('row')).toHaveCount(4);

    await expect(main(page)).toMatchAriaSnapshot(`
      - heading "옛 주소 연결" [level=1]
      - paragraph
      - search:
        - searchbox "주소·메모 검색"
        - button "검색"
      - table:
        - rowgroup:
          - row:
            - columnheader "옛 주소"
            - columnheader "새 주소"
            - columnheader "범위"
            - columnheader "추가한 사람"
            - columnheader "메모"
            - columnheader "추가한 일시"
            - columnheader "관리"
      - status
    `);
    // 서버의 메뉴(코어 구역, 설정 분류)에 서버가 준 이름으로 보인다
    await expect(nav(page).getByRole('link', { name: '옛 주소 연결' })).toHaveAttribute(
      'aria-current',
      'page',
    );
  });

  test('키보드로 규칙을 넣는다: 서버가 다듬은 경로를 알리고 초점이 [규칙 추가]로 돌아간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/redirects');

    const opener = main(page).getByRole('button', { name: '규칙 추가' });
    await tabTo(page, opener);
    await page.keyboard.press('Enter');
    await expect(page.getByRole('textbox', { name: '옛 주소' })).toBeFocused();
    await page.keyboard.type('/old/guide/');
    await page.keyboard.press('Tab');
    await page.keyboard.type('/about');
    await page.keyboard.press('Enter');

    await expect(actionStatus(page, '규칙을 추가했습니다: /old/guide → /about')).toBeVisible();
    await expect(page.getByRole('dialog')).toHaveCount(0);
    await expect(opener).toBeFocused();
    await expect(main(page).getByRole('rowheader', { name: '/old/guide' })).toBeVisible();
  });

  test('서버가 거부하면 그 칸 옆에 이유를 보이고 초점을 옮긴다: 언어 접두어, 같은 옛 주소', async ({
    page,
  }) => {
    await openLoggedIn(page, '/redirects');
    const dialog = await openAdd(page, '규칙 추가');
    const oldPath = page.getByRole('textbox', { name: '옛 주소' });

    await oldPath.fill('/en/intro');
    await page.getByRole('textbox', { name: '새 주소' }).fill('/about');
    await dialog.getByRole('button', { name: '규칙 추가' }).click();
    await expect(oldPath).toHaveAccessibleDescription(/옛 주소는 \/en 같은 언어 표시를 제외하고/);
    await expect(oldPath).toBeFocused();
    await expect(oldPath).toHaveAttribute('aria-invalid', 'true');

    await oldPath.fill('/intro');
    await dialog.getByRole('button', { name: '규칙 추가' }).click();
    await expect(oldPath).toHaveAccessibleDescription(/같은 옛 주소의 규칙이 이미 있습니다/);
    await dialog.getByRole('button', { name: '취소' }).click();
    await dialog.getByRole('button', { name: '저장하지 않고 닫기' }).click();
    await expect(main(page).getByRole('row')).toHaveCount(4);
  });

  test('검색은 [검색]을 눌러야 적용되고 주소에 남는다. 규칙을 지우면 초점이 본문으로 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/redirects');

    await page.getByRole('searchbox', { name: '주소·메모 검색' }).fill('소개');
    await expect(main(page).getByRole('row')).toHaveCount(4);
    await page.getByRole('button', { name: '검색', exact: true }).click();
    await expect(main(page).getByRole('row')).toHaveCount(2);
    await expect(page).toHaveURL(/\?q=/);

    await page.getByRole('button', { name: '/intro 관리' }).click();
    await page.getByRole('menuitem', { name: '규칙 삭제' }).click();
    const dialog = dialogTitled(page, 'alertdialog', '규칙 삭제');
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    await dialog.getByRole('button', { name: '규칙 삭제' }).click();

    await expect(notices(page)).toContainText('/intro의 규칙을 삭제했습니다.');
    await expect(main(page).getByText('"소개"에 맞는 규칙이 없습니다')).toBeVisible();
    await expect(main(page)).toBeFocused();
  });

  test('권한: 조회만 있으면 [규칙 추가]와 삭제가 없고, 메뉴 권한이 없으면 접근 권한 없음이다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/redirects', {
      superAdmin: false,
      permissions: ['redirect:VIEW'],
    });
    await expect(main(page).getByRole('row')).toHaveCount(4);
    await expect(page.getByRole('button', { name: '규칙 추가' })).toHaveCount(0);
    await expect(page.getByRole('button', { name: '/intro 관리' })).toHaveCount(0);

    await world(page, { superAdmin: false, permissions: [] });
    await page.goto('/redirects');
    await expect(h1(page, '접근 권한이 없습니다')).toBeVisible();
  });
});

test.describe('사이트 설정', () => {
  const card = (page: Page, label: string) => main(page).getByRole('region', { name: label });

  test('언어별 값을 저장한다: 그 언어의 칸만 바뀌고 "변경한 값"으로 보인다', async ({ page }) => {
    await openLoggedIn(page, '/site-settings');
    const name = card(page, '사이트 이름');

    // 칸의 이름은 설정의 이름이고 언어별 값이면 언어를 붙인다
    await expect(name.getByRole('textbox', { name: '사이트 이름 (한국어)' })).toHaveValue(
      '데모문화재단',
    );
    await name.getByRole('textbox', { name: '사이트 이름 (영어)' }).fill('Sample Organisation');
    await name.getByRole('button', { name: '사이트 이름 (영어) 저장' }).click();

    await expect(actionStatus(page, '"사이트 이름"의 영어 값을 저장했습니다.')).toBeVisible();
    await expect(name.getByText(/^변경한 값 · /)).toHaveCount(2);
    const saved = (await (await page.request.get('/api/admin/settings')).json()) as {
      key: string;
      values: { locale: string | null; value: unknown; stored: boolean }[];
    }[];
    expect(saved.find((item) => item.key === 'kasl.site.name')?.values[1]).toMatchObject({
      locale: 'en',
      value: 'Sample Organisation',
      stored: true,
    });
  });

  test('언어별 칸의 저장 결과는 다음 언어의 칸보다 누른 버튼에 가깝게 보인다', async ({ page }) => {
    await openLoggedIn(page, '/site-settings');
    const name = card(page, '사이트 이름');
    await name.getByRole('textbox', { name: '사이트 이름 (한국어)' }).fill('견본문화재단');
    const button = name.getByRole('button', { name: '사이트 이름 (한국어) 저장' });
    await button.click();

    const result = actionStatus(page, '"사이트 이름"의 한국어 값을 저장했습니다.');
    await expect(result).toBeVisible();
    const [above, line, below] = await Promise.all([
      button.boundingBox(),
      result.boundingBox(),
      name.locator('[data-kasl-setting-cell="en"]').boundingBox(),
    ]);
    if (above === null || line === null || below === null) throw new Error('보이지 않는 요소');
    expect(line.y - (above.y + above.height)).toBeLessThan(below.y - (line.y + line.height));
  });

  test('값을 서버가 거부하면 그 칸 옆에 서버의 글을 보인다(법정 기준, 범위)', async ({ page }) => {
    await openLoggedIn(page, '/site-settings?tab=sample');
    const size = card(page, '목록의 한 쪽 글 수');
    const input = size.getByRole('textbox', { name: '목록의 한 쪽 글 수' });

    await input.fill('');
    await size.getByRole('button', { name: '목록의 한 쪽 글 수 저장' }).click();
    await expect(input).toHaveAccessibleDescription(/숫자를 입력해 주세요/);
    await expect(input).toBeFocused();

    await input.fill('500');
    await size.getByRole('button', { name: '목록의 한 쪽 글 수 저장' }).click();
    await expect(input).toHaveAccessibleDescription(/5에서 50 사이의 수를 넣어 주세요/);
    await expect(input).toHaveValue('500');
  });

  test('불법촬영물 등 신고로 바로 숨김 처리되는 글의 수: 키보드로 도움말을 펼치고, 범위 밖의 값은 칸 옆에서 알리며, 사유와 함께 저장한다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/site-settings?tab=report');
    const form = card(page, '불법촬영물 등 신고로 바로 숨김 처리되는 글의 수');
    await expect(form).toContainText(
      '다른 사유의 신고는 접수해도 글을 바로 숨김 처리하지 않으므로',
    );
    const memberLimit = form.getByRole('textbox', {
      name: '회원 한 명의 신고로 하루에 숨김 처리되는 글의 수',
    });
    await expect(memberLimit).toHaveValue('10');
    await expect(
      form.getByRole('textbox', { name: '비회원 한 사람의 신고로 하루에 숨김 처리되는 글의 수' }),
    ).toHaveValue('3');
    await expect(
      form.getByRole('textbox', {
        name: '비회원의 신고로 한 시간에 숨김 처리되는 글의 수(사이트 전체)',
      }),
    ).toHaveValue('10');

    await tabTo(
      page,
      form.getByRole('button', { name: '회원 한 명의 신고로 하루에 숨김 처리되는 글의 수 도움말' }),
    );
    await page.keyboard.press('Enter');
    await expect(form.getByText(/^값을 늘리면 여러 글을 신고한 피해자가/).first()).toBeVisible();

    const save = form.getByRole('button', {
      name: '불법촬영물 등 신고로 바로 숨김 처리되는 글의 수 저장',
    });
    await memberLimit.fill('101');
    await form.getByRole('textbox', { name: '사유' }).fill('신고가 몰려 조정');
    await save.click();
    await expect(memberLimit).toHaveAccessibleDescription(/1에서 100 사이의 수를 입력해 주세요/);
    await expect(memberLimit).toBeFocused();

    await memberLimit.fill('20');
    await save.click();
    await expect(
      actionStatus(page, '"불법촬영물 등 신고로 바로 숨김 처리되는 글의 수"를 저장했습니다.'),
    ).toBeVisible();
    await expect(memberLimit).toHaveValue('20');
  });

  test('AI 크롤러: 사유와 본인 확인을 거쳐 바꾸면 앞단 반영 대기가 뜨고 [반영 완료]로 푼다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/site-settings?tab=search');
    const status = main(page).getByRole('region', { name: 'AI 크롤러 설정의 반영 상태' });
    const crawlers = card(page, 'AI 크롤러');

    await expect(status).toContainText('현재 설정은 "차단"입니다(사이트의 기본값)');
    await chooseOption(crawlers.getByRole('combobox', { name: 'AI 크롤러' }), 'ALLOW');
    await crawlers.getByRole('button', { name: 'AI 크롤러 저장' }).click();
    // 사유가 없으면 보내지 않는다
    await expect(crawlers.getByRole('textbox', { name: '사유' })).toBeFocused();
    await crawlers.getByRole('textbox', { name: '사유' }).fill('운영위원회 결정');
    await crawlers.getByRole('button', { name: 'AI 크롤러 저장' }).click();
    // 보안 설정이라 패스키로 다시 인증한다
    const reauth = page.getByRole('dialog', { name: '본인 확인이 필요합니다' });
    await reauth.getByRole('button', { name: '패스키로 인증' }).click();

    await expect(actionStatus(page, '"AI 크롤러"를 저장했습니다.')).toBeVisible();
    await expect(status).toContainText('CDN·웹 방화벽 설정 반영을 기다리는 중입니다');
    await expect(status).toContainText('"허용"으로 맞춘 뒤 [반영 완료]를 눌러 주세요.');
    await status.getByRole('button', { name: '반영 완료' }).click();

    await expect(notices(page)).toContainText('CDN·웹 방화벽 설정 반영을 확인했습니다.');
    await expect(status.getByRole('button', { name: '반영 완료' })).toHaveCount(0);
    await expect(status.getByRole('heading', { name: 'AI 크롤러 설정의 반영 상태' })).toBeFocused();
    await expect(status).toContainText('현재 설정은 "허용"입니다(관리자가 정한 값)');
  });

  test('전용 화면에서 바꾸는 설정은 값만 보이고 그 화면으로 간다', async ({ page }) => {
    await openLoggedIn(page, '/site-settings?tab=security');
    const domestic = card(page, '관리자 접속은 국내 IP만');

    await expect(domestic.getByText('여기서는 볼 수만 있음')).toBeVisible();
    await expect(domestic.getByRole('button')).toHaveCount(0);
    // 범용 API로는 서버도 막는다
    const token = await page.request.get('/api/public/csrf-token');
    const reply = await page.request.put('/api/admin/settings/kasl.access.admin-domestic-only', {
      data: { value: false, reason: '시험' },
      headers: { 'X-XSRF-TOKEN': token.headers()['x-xsrf-token'] ?? '' },
    });
    expect(reply.status()).toBe(409);
    expect(((await reply.json()) as { code: string }).code).toBe('setting-read-only');
    await domestic.getByRole('link', { name: /변경하는 화면으로/ }).click();
    await expect(page).toHaveURL(/\/access-rules$/);
  });

  test('대시보드의 점검 알림과 공개 준비에서 사이트 설정과 내부 관리계획 화면으로 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/', { aiCrawlersPending: 'ALLOW' });
    const alerts = page.getByRole('region', { name: '할 일', exact: true });

    await expect(alerts.getByRole('link', { name: 'AI 크롤러 설정 지금 처리' })).toHaveAttribute(
      'href',
      '/site-settings?tab=search',
    );
    // 내부 관리계획이 없다는 일은 할 일이 아니라 사이트 공개 준비가 안내한다
    await page
      .getByRole('region', { name: '사이트 공개 준비' })
      .getByRole('link', { name: '내부 관리계획 하러 가기' })
      .click();
    await expect(h1(page, /^내부 관리계획$/)).toBeFocused();
    await expect(page).toHaveURL(/\/internal-plan-documents$/);
  });

  test('내부 관리계획의 새 버전이 시행되면 최고관리자가 아닌 관리자의 대시보드에도 읽어 달라고 알리고, 읽기 화면을 연 뒤에는 사라진다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/', { currentPlan: true, superAdmin: false, permissions: [] });
    const alerts = page.getByRole('region', { name: '할 일', exact: true });
    await expect(alerts).toContainText('내부 관리계획의 새 버전(버전 1)이');

    await alerts.getByRole('link', { name: '내부 관리계획 새 버전 지금 처리' }).click();
    await expect(h1(page, /^내부 관리계획$/)).toBeFocused();
    await expect(page.getByText(/^버전 1, .+ 시행$/)).toBeVisible();
    // 메뉴의 "내부 관리계획"은 하나이고 이 관리자에게는 읽기 화면을 연다
    const planLink = nav(page).getByRole('link', { name: /내부 관리계획/ });
    await expect(planLink).toHaveCount(1);
    await expect(planLink).toHaveAttribute('href', /\/internal-plan$/);
    await expect(planLink).toHaveAttribute('aria-current', 'page');
    // 이행 점검 화면에 들어갈 수 없는 관리자에게는 그리로 가는 링크가 없다
    await expect(page.getByRole('link', { name: '연간 이행 점검 기록 보기' })).toHaveCount(0);
    await (await menuLink(page, '대시보드')).click();

    // 옛 화면에서 아래 확인이 지나가지 않게 대시보드가 그려진 뒤에 본다
    await expect(nav(page).getByRole('link', { name: '대시보드' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    await expect(page.getByText('내부 관리계획의 새 버전(버전 1)이', { exact: false })).toHaveCount(
      0,
    );
  });

  test('설정은 묶음별 탭이다: 화살표·Home·End로 옮기면 바로 열리고 주소에 남으며, Tab은 패널로 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/site-settings', { ai: 'on' });
    const tablist = main(page).getByRole('tablist', { name: '설정 묶음' });
    const tab = (name: string) => tablist.getByRole('tab', { name });

    await expect(tablist.getByRole('tab')).toHaveText([
      '기본 정보',
      '개인정보 처리방침',
      '검색·AI 수집',
      '보안·접근',
      '신고 처리',
      '저작권',
      '정기 점검',
      'AI',
      '견본 기능',
      '기타',
    ]);
    await expect(tab('기본 정보')).toHaveAttribute('aria-selected', 'true');
    await expect(card(page, '사이트 이름')).toBeVisible();
    await expect(card(page, 'AI 크롤러')).toHaveCount(0);

    const historyLength = await page.evaluate(() => window.history.length);
    await tab('기본 정보').focus();
    await page.keyboard.press('ArrowRight');
    await expect(tab('개인정보 처리방침')).toBeFocused();
    await expect(page).toHaveURL(/\/site-settings\?tab=privacy$/);
    await expect(
      main(page).getByRole('heading', { name: '개인정보 처리방침에 기재하는 정보' }),
    ).toBeVisible();
    await expect(
      main(page).getByRole('region', {
        name: '개인정보 열람 요구에 답변할 때 추가하는 안내 문구',
        exact: true,
      }),
    ).toBeVisible();
    await page.keyboard.press('ArrowRight');
    await expect(tab('검색·AI 수집')).toBeFocused();
    await expect(tab('검색·AI 수집')).toHaveAttribute('aria-selected', 'true');
    await expect(page).toHaveURL(/\/site-settings\?tab=search$/);
    await expect(main(page).getByRole('region', { name: 'AI 크롤러', exact: true })).toBeVisible();
    await expect(
      main(page).getByRole('region', { name: 'AI 크롤러 설정의 반영 상태' }),
    ).toBeVisible();

    await page.keyboard.press('End');
    await expect(tab('기타')).toBeFocused();
    await expect(card(page, '문의 보관 기간')).toBeVisible();
    await page.keyboard.press('Home');
    await expect(tab('기본 정보')).toBeFocused();
    await expect(page).toHaveURL(/\/site-settings\?tab=basic$/);
    await page.keyboard.press('Tab');
    await expect(main(page).getByRole('tabpanel', { name: '기본 정보' })).toBeFocused();

    // 탭을 옮긴 것은 방문 기록에 쌓이지 않는다(뒤로 가기로 탭마다 되돌아가지 않는다)
    expect(await page.evaluate(() => window.history.length)).toBe(historyLength);
  });

  test('열람 안내 문구: 고르기 전에도 문구를 보이고, 장단점이 선택지의 설명으로 읽히며, 320px에서 넘치지 않고 사유 없이 저장한다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openLoggedIn(page, '/site-settings?tab=privacy', { reauthenticated: true });
    const section = main(page).getByRole('region', {
      name: '개인정보 열람 요구에 답변할 때 추가하는 안내 문구',
      exact: true,
    });
    await expect(section.getByRole('blockquote')).toContainText(
      '이에 이의가 있으면 개인정보 보호책임자에게 이의를 제기하실 수 있습니다.',
    );
    const include = section.getByRole('radio', {
      name: '위 안내 문구를 누구에게나 항상 안내합니다',
    });
    const omit = section.getByRole('radio', {
      name: '위 안내 문구를 숨긴 내역이 있는 사람에게만 안내합니다',
    });
    await expect(include).not.toBeChecked();
    await expect(omit).not.toBeChecked();
    await expect(include).toHaveAccessibleDescription(
      '개인정보 열람을 요구한 사람에게 답변할 때, 숨긴 내역이 있든 없든 항상 위 안내 문구를 표시합니다. 개인정보 처리방침에도 같은 내용을 표시합니다. 장점: 모두에게 같은 문구를 안내하므로, 당사자가 수사 사실을 알아채기 어렵습니다. 단점: 숨긴 내역이 없는 사람도 숨겨진 내역이 있다고 오해할 수 있습니다.',
    );
    await expect(omit).toHaveAccessibleDescription(/장점: .+ 단점: .+/);
    await include.check();
    await expect(section.getByRole('listitem')).toHaveText([
      /^자동으로 들어가는 곳: 새로 만드는 개인정보 처리방침 초안/,
      /^직접 입력할 곳: 이메일이나 서면으로 보내는 답변/,
    ]);
    await noSideScroll(page);
    await expectNoViolations(page);
    // 고치는 칸은 버튼을 눌러야 열리고, 연 채로도 넘치지 않는다
    await expect(section.getByRole('textbox')).toHaveCount(0);
    await section.getByRole('button', { name: '안내 문구 수정' }).click();
    await expect(section.getByRole('textbox', { name: /^안내 문구/ })).toBeFocused();
    await noSideScroll(page);
    await expectNoViolations(page);
    await section.getByRole('button', { name: '수정 취소' }).click();
    await expect(section.getByRole('button', { name: '안내 문구 수정' })).toBeFocused();
    await section.getByRole('button', { name: '안내 문구 설정 저장' }).click();
    await expect(section.locator('[data-kasl-action-status="done"]')).toContainText(
      '안내 문구 설정을 저장했습니다',
    );
  });

  test('주소의 ?tab=이 틀리면 첫 탭을 연다', async ({ page }) => {
    await openLoggedIn(page, '/site-settings?tab=nothing');

    await expect(main(page).getByRole('tab', { name: '기본 정보' })).toHaveAttribute(
      'aria-selected',
      'true',
    );
  });

  test('최고관리자가 아니면 메뉴에 없고, 권한으로 열린 설정만 보인다', async ({ page }) => {
    await openLoggedIn(page, '/site-settings', {
      superAdmin: false,
      permissions: ['popup-zone:VIEW', 'popup-zone:UPDATE'],
    });

    // 관리자 화면 모양은 최고관리자가 아니어도 읽기 전용으로 보인다
    await expect(main(page).getByRole('heading', { level: 2 })).toHaveText([
      '사이트 로고',
      '관리자 화면 모양',
      '목록의 한 쪽 글 수',
    ]);
    await expect(
      main(page)
        .getByRole('region', { name: '관리자 화면 모양' })
        .getByRole('button', { name: '대표 색 저장' }),
    ).toHaveCount(0);
    await expect(
      nav(page).getByRole('link', { name: '사이트 설정', includeHidden: true }),
    ).toHaveCount(0);
  });
});

test.describe('개인정보 처리방침과 내부 관리계획', () => {
  const kind = (page: Page, key: string) => main(page).locator(`[data-kasl-policy-kind="${key}"]`);
  /** 초안을 고치는 화면에서 문서 목록을 거쳐 그 초안을 시행하는 화면으로 간다 */
  const toEnforce = async (page: Page, title: string) => {
    await main(page).getByRole('link', { name: '문서 목록으로' }).click();
    await main(page)
      .getByRole('link', { name: `${title} 시행` })
      .click();
    await expect(h1(page, `${title} 시행`)).toBeFocused();
  };

  test('목록: 처리방침과 내부 관리계획을 메뉴를 나누어 보이고, 시행 중인 버전이 없으면 알린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/policy-documents');
    const privacy = kind(page, 'PRIVACY_POLICY');

    await expect(privacy.getByRole('row')).toHaveCount(3);
    await expect(
      privacy.getByRole('row').filter({ hasText: '개인정보 처리방침 버전 2' }),
    ).toContainText('시행 중');
    await expect(
      privacy.getByRole('row').filter({ hasText: '개인정보 처리방침 버전 1' }),
    ).toContainText('이전 버전');
    await expect(kind(page, 'INTERNAL_PLAN')).toHaveCount(0);
    await expect(
      nav(page).getByRole('link', { name: '개인정보 처리방침', exact: true }),
    ).toHaveAttribute('aria-current', 'page');

    const planLink = nav(page).getByRole('link', { name: '내부 관리계획', exact: true });
    await planLink.click();
    await expect(h1(page, /^내부 관리계획$/)).toBeFocused();
    await expect(planLink).toHaveAttribute('aria-current', 'page');
    const plan = kind(page, 'INTERNAL_PLAN');
    await expect(plan).toContainText('시행 중인 내부 관리계획이 없습니다.');
    await expect(plan.getByRole('table')).toHaveCount(0);
    await expect(kind(page, 'PRIVACY_POLICY')).toHaveCount(0);
    // 시행 중인 버전이 없으면 읽기 화면으로 가는 링크도 없다. 메뉴는 이것 하나다
    await expect(main(page).getByRole('link', { name: '시행 중인 버전 읽기' })).toHaveCount(0);
    await expect(nav(page).getByRole('link', { name: /내부 관리계획/ })).toHaveCount(1);
  });

  test('최고관리자는 내부 관리계획 관리 화면의 링크로 시행 중인 버전을 읽고, 그동안에도 메뉴의 내부 관리계획이 지금 위치다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/internal-plan-documents', { currentPlan: true });
    const planLink = nav(page).getByRole('link', { name: /내부 관리계획/ });
    await expect(planLink).toHaveCount(1);

    await main(page).getByRole('link', { name: '시행 중인 버전 읽기' }).click();
    await expect(page).toHaveURL(/\/internal-plan$/);
    await expect(h1(page, /^내부 관리계획$/)).toBeFocused();
    await expect(page.getByText(/^버전 1, .+ 시행$/)).toBeVisible();
    await expect(planLink).toHaveCount(1);
    await expect(planLink).toBeVisible();
    await expect(planLink).toHaveAttribute('aria-current', 'page');

    // 읽은 버전의 알림은 최고관리자의 대시보드에서도 사라진다
    await (await menuLink(page, '대시보드')).click();
    await expect(nav(page).getByRole('link', { name: '대시보드' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    await expect(page.getByRole('region', { name: '할 일', exact: true })).toBeVisible();
    await expect(page.getByText('내부 관리계획의 새 버전(버전 1)이', { exact: false })).toHaveCount(
      0,
    );
  });

  test('내부 관리계획의 새 버전 알림은 최고관리자도 읽기 화면으로 데려간다', async ({ page }) => {
    await openLoggedIn(page, '/', { currentPlan: true });
    await page
      .getByRole('region', { name: '할 일', exact: true })
      .getByRole('link', { name: '내부 관리계획 새 버전 지금 처리' })
      .click();
    await expect(page).toHaveURL(/\/internal-plan$/);
    await expect(page.getByText(/^버전 1, .+ 시행$/)).toBeVisible();
    await page.getByRole('link', { name: '내부 관리계획 목록으로' }).click();
    await expect(page).toHaveURL(/\/internal-plan-documents$/);
  });

  test('처리방침을 바꾼다: 새 버전 → 본문 저장 → 목록에서 시행 화면 → 중대한 변경 표시와 권장 예고 기간 뒤로 시행 예약 → 예약 취소', async ({
    page,
  }) => {
    await openLoggedIn(page, '/policy-documents', { reauthenticated: true });
    await kind(page, 'PRIVACY_POLICY')
      .getByRole('button', { name: '개인정보 처리방침: 새 버전 만들기(지금 버전을 바탕으로)' })
      .click();

    await expect(h1(page, '개인정보 처리방침 버전 3')).toBeFocused();
    await expect(notices(page)).toContainText(
      '시행 중인 내용을 복사해 버전 3의 초안을 만들었습니다.',
    );
    // 새 버전은 바로 편집기로 연다. 다음 버전은 시행 중인 버전의 본문을 복사한다
    await expect(page.getByRole('heading', { name: '초안 편집', level: 2 })).toBeVisible();
    // 단계로 나눠 묻는 것은 초안 작성 도우미뿐이다
    await expect(page.getByRole('heading', { name: /^\d+\/\d+단계: / })).toHaveCount(0);
    // 초안 화면은 본문만 고친다: 중대한 변경과 시행일은 시행 화면에서 정한다
    await expect(page.getByRole('checkbox', { name: /중대한 변경/ })).toHaveCount(0);
    await expect(page.getByRole('textbox', { name: '시행일' })).toHaveCount(0);
    const editor = page.getByRole('textbox', { name: '본문' });
    await editor.click();
    await page.keyboard.press(END_OF_DOCUMENT);
    await page.keyboard.press('Enter');
    await page.keyboard.type('새로 넣은 문단입니다.');
    await expect(main(page).locator('[data-kasl-policy-saved]')).toBeEmpty();
    await expect(main(page).getByText('저장하지 않은 변경이 있습니다.')).toBeVisible();
    await page.getByRole('button', { name: '저장', exact: true }).click();
    // 결과는 버튼 옆 상태 줄이 알리고, 위쪽 알림 영역에는 같은 글을 내지 않는다(두 번 읽히지 않게)
    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
    // 앞 화면에서 가져온 안내(새 버전을 만들었다)도 저장하면 사라지므로 알림 영역이 아예 없을 수 있다
    await expect(notices(page).getByText(/저장했습니다/)).toHaveCount(0);
    await expect(main(page).getByText('저장하지 않은 변경이 있습니다.')).toHaveCount(0);
    // 저장해도 초점이 저장 버튼에 남는다
    await expect(page.getByRole('button', { name: '저장', exact: true })).toBeFocused();

    await expect(main(page).locator('[data-kasl-policy-saved]')).toContainText(
      '아직 방문자에게 공개되지 않았습니다. 공개하려면 문서 목록에서 [시행]을 눌러 주세요.',
    );

    await toEnforce(page, '개인정보 처리방침 버전 3');
    await expect(main(page).locator('[data-kasl-policy-enforce-body]')).toContainText(
      '새로 넣은 문단입니다.',
    );
    await page.getByRole('checkbox', { name: '이 버전에는 중대한 변경이 있습니다' }).check();
    // 중대한 변경은 30일 뒤를 권장한다. 더 이른 날은 막지 않고 경고와 함께 사유를 받는다
    const date = page.getByRole('textbox', { name: '시행일' });
    await expect(date).toHaveAccessibleDescription(/이후를 권장합니다/);
    const recommended = await date.inputValue();
    const today = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date());
    expect((Date.parse(recommended) - Date.parse(today)) / 86_400_000).toBe(30);
    await date.fill(today);
    await expect(main(page)).toContainText(
      '중대한 변경은 30일 전에 공개 화면에 예고하기를 권장합니다. 현재 시행일은 0일 뒤입니다.',
    );
    await confirmPolicy(page);
    await page.getByRole('button', { name: '시행', exact: true }).click();
    const reason = page.getByRole('textbox', { name: '권장보다 이르게 시행하는 사유' });
    await expect(reason).toBeFocused();
    await expect(reason).toHaveAccessibleDescription(/사유를 입력해 주세요/);

    // 권장 날짜로 돌리면 경고와 사유 칸이 사라진다
    await date.fill(recommended);
    await expect(reason).toHaveCount(0);
    await expect(main(page).locator('[data-kasl-policy-enforce-result]')).toContainText(
      '그날 0시에 시행합니다.',
    );
    await page.getByRole('button', { name: '시행 예약', exact: true }).click();

    await expect(notices(page)).toContainText('에 시행하도록 예약했습니다.');
    // 목록으로 가고 초점은 예약한 버전의 줄이다
    const row = kind(page, 'PRIVACY_POLICY')
      .getByRole('row')
      .filter({ hasText: '개인정보 처리방침 버전 3' });
    await expect(row.getByRole('link')).toBeFocused();
    await expect(row).toContainText('시행 예정');
    // 공개 API의 예고에 실린다
    const current = (await (await page.request.get('/api/public/privacy-policy')).json()) as {
      version: number;
      upcoming: { version: number; majorChange: boolean } | null;
    };
    expect(current).toMatchObject({ version: 2, upcoming: { version: 3, majorChange: true } });

    await row.getByRole('link', { name: '개인정보 처리방침 버전 3' }).click();
    await expect(main(page).getByText('새로 넣은 문단입니다.')).toBeVisible();
    await expect(page.getByRole('button', { name: '저장', exact: true })).toHaveCount(0);
    await page.getByRole('button', { name: '시행 예약 취소' }).click();
    await dialogTitled(page, 'alertdialog', '시행 예약 취소')
      .getByRole('button', { name: '시행 예약 취소' })
      .click();
    await expect(notices(page)).toContainText('시행 예약을 취소했습니다. 초안으로 돌아갔습니다.');
    await expect(page.getByRole('heading', { level: 1 })).toBeFocused();
    await expect(page.getByRole('button', { name: '저장', exact: true })).toBeVisible();
  });

  test('오탈자 정정처럼 바로 시행한다: 권장보다 이르면 사유를 적고 시행한다', async ({ page }) => {
    await openLoggedIn(page, '/policy-documents', { reauthenticated: true });
    await kind(page, 'PRIVACY_POLICY')
      .getByRole('button', { name: '개인정보 처리방침: 새 버전 만들기(지금 버전을 바탕으로)' })
      .click();
    await expect(h1(page, '개인정보 처리방침 버전 3')).toBeFocused();
    await toEnforce(page, '개인정보 처리방침 버전 3');

    const today = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date());
    await page.getByRole('textbox', { name: '시행일' }).fill(today);
    await expect(main(page)).toContainText(
      '처리방침을 변경할 때는 7일 전에 공개 화면에 예고하기를 권장합니다. 현재 시행일은 0일 뒤입니다.',
    );
    await page.getByRole('textbox', { name: '권장보다 이르게 시행하는 사유' }).fill('오탈자 정정');
    await confirmPolicy(page);
    // 본문을 확인하지 않으면 시행하지 않고 그 칸으로 간다
    const read = page.getByRole('checkbox', { name: /^본문을 읽었고/ });
    await read.uncheck();
    await page.getByRole('button', { name: '시행', exact: true }).click();
    await expect(read).toBeFocused();
    await expect(read).toHaveAccessibleDescription(/본문을 읽고 확인해 주세요/);
    await read.check();
    await page.getByRole('button', { name: '시행', exact: true }).click();

    await expect(notices(page)).toContainText('시행했습니다.');
    const row = main(page).getByRole('row').filter({ hasText: '개인정보 처리방침 버전 3' });
    await expect(row.getByRole('link')).toBeFocused();
    await expect(row).toContainText('시행 중');
    // 시스템이 확인한 것과 관리자가 확인한 것이 시행한 버전에 남는다
    await row.getByRole('link', { name: '개인정보 처리방침 버전 3' }).click();
    const record = main(page).getByRole('region', { name: '시행할 때 확인한 것' });
    await record.getByText('시스템이 확인한 것 14개').click();
    await expect(record.getByRole('table').getByRole('row')).toHaveCount(15);
    await expect(record).toContainText('이 항목을 본문의 다른 곳에 기재했습니다');
  });

  test('시행한 뒤 켠 비회원 댓글과 방문자 AI: 공개 준비와 문서 목록, 각 기능의 화면이 받지 않는 이유와 푸는 방법을 알리고, 새 버전을 시행하면 사라진다', async ({
    page,
  }) => {
    const gaps = main(page).locator('[data-kasl-privacy-gaps]');
    const guests = main(page).locator('[data-kasl-guest-comments-blocked]');
    const visitorAi = main(page).locator('[data-kasl-visitor-ai-blocked]');
    await openForAxe(page, '/policy-documents', {
      ai: 'on',
      privacyGaps: ['GUEST_COMMENTS', 'VISITOR_AI'],
      reauthenticated: true,
    });
    await expect(gaps).toContainText('지금은 비회원 댓글을 받지 않습니다.');
    await expect(gaps).toContainText('지금은 방문자 AI가 방문자의 질문을 받지 않습니다.');
    await expectNoViolations(page);
    await page.goto('/');
    await expect(page.getByRole('region', { name: '사이트 공개 준비' })).toContainText(
      '지금은 비회원 댓글과 방문자 AI의 질문을 받지 않습니다.',
    );
    for (const [path, blocked] of [
      ['/comments', guests],
      ['/comment-settings', guests],
      ['/ai/usage', visitorAi],
      ['/site-settings?tab=ai', visitorAi],
    ] as const) {
      await page.goto(path);
      await expect(blocked).toContainText('개인정보 처리방침');
      await expectNoViolations(page);
    }
    await page.setViewportSize({ width: 320, height: 800 });
    await noSideScroll(page);
    await page.setViewportSize({ width: 1280, height: 800 });
    await visitorAi.getByRole('link', { name: '개인정보 처리방침으로 가기' }).click();
    await expect(h1(page, /^개인정보 처리방침$/)).toBeFocused();

    await kind(page, 'PRIVACY_POLICY')
      .getByRole('button', { name: '개인정보 처리방침: 새 버전 만들기(지금 버전을 바탕으로)' })
      .click();
    await expect(h1(page, '개인정보 처리방침 버전 3')).toBeFocused();
    await toEnforce(page, '개인정보 처리방침 버전 3');
    const today = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date());
    await page.getByRole('textbox', { name: '시행일' }).fill(today);
    await page
      .getByRole('textbox', { name: '권장보다 이르게 시행하는 사유' })
      .fill('막힌 기능을 다시 받음');
    await confirmPolicy(page);
    await page.getByRole('button', { name: '시행', exact: true }).click();
    await expect(notices(page)).toContainText('시행했습니다.');
    await expect(gaps).toHaveCount(0);
    for (const [path, title, blocked] of [
      ['/comments', '댓글 관리', guests],
      ['/site-settings?tab=ai', '사이트 설정', visitorAi],
    ] as const) {
      await page.goto(path);
      await expect(h1(page, title)).toBeVisible();
      await expect(blocked).toHaveCount(0);
    }
  });

  for (const width of [1280, 320]) {
    test(`시행 화면의 확인할 것(${String(width)}px): 답이 둘이면 화살표로 고르고, 답하지 않은 것이 있으면 그 질문으로 간다`, async ({
      page,
    }) => {
      await page.setViewportSize({ width, height: 900 });
      await openLoggedIn(page, '/policy-documents');
      await kind(page, 'PRIVACY_POLICY')
        .getByRole('button', { name: '개인정보 처리방침: 새 버전 만들기(지금 버전을 바탕으로)' })
        .click();
      await expect(h1(page, '개인정보 처리방침 버전 3')).toBeFocused();
      await toEnforce(page, '개인정보 처리방침 버전 3');
      const group = page.locator('[data-kasl-policy-question="item:privacy-third-party"]');
      const elsewhere = group.getByRole('radio', {
        name: '이 항목을 본문의 다른 곳에 기재했습니다',
      });
      const none = group.getByRole('radio', { name: '이 사이트는 이 항목에 해당하지 않습니다' });
      const read = page.getByRole('checkbox', { name: /^본문을 읽었고/ });

      // 아무것도 미리 고르지 않는다. 답하지 않으면 첫 질문으로 가고 예약하지 않는다
      await expect(elsewhere).not.toBeChecked();
      await read.check();
      await page.getByRole('button', { name: '시행 예약', exact: true }).click();
      await expect(elsewhere).toBeFocused();
      await expect(main(page).getByText('확인하고 표시해 주세요.').first()).toBeVisible();
      await noSideScroll(page);
      await expectNoViolations(page);
      await page.keyboard.press('ArrowDown');
      await expect(none).toBeChecked();

      // 확인을 해제하면 다시 막는다
      await confirmPolicy(page);
      const rights = page
        .locator('[data-kasl-policy-question="item:privacy-rights"]')
        .getByRole('checkbox');
      await rights.focus();
      await page.keyboard.press('Space');
      await expect(rights).not.toBeChecked();
      await page.getByRole('button', { name: '시행 예약', exact: true }).click();
      await expect(rights).toBeFocused();
      await expect(h1(page, '개인정보 처리방침 버전 3 시행')).toBeVisible();
    });
  }

  test('작성할 자리가 남은 초안: 목록이 몇 곳인지 알리고, 시행 화면은 폼 대신 그 자리로 가는 링크를 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/policy-documents', { policies: 'draft' });
    await expect(kind(page, 'PRIVACY_POLICY')).toContainText('작성할 곳 1개 남음');
    await main(page).getByRole('link', { name: '개인정보 처리방침 버전 3 시행' }).click();
    const blocked = main(page).getByRole('region', { name: '먼저 채울 것' });
    await expect(blocked).toContainText('제3자 제공: 작성할 곳 1개');
    await expect(page.getByRole('button', { name: '시행', exact: true })).toHaveCount(0);
    await expectNoViolations(page);
    await blocked.getByRole('link', { name: '제3자 제공: 초안의 이 자리로 이동' }).click();
    // 편집기를 불러온 뒤 그 자리를 선택한다. 자리의 차례는 주소에서 지운다
    await expect(page.getByRole('textbox', { name: '본문' })).toBeFocused();
    await expect(page).toHaveURL(/\/policy-documents\/3$/);
    expect(await page.evaluate(() => getSelection()?.toString() ?? '')).toContain('작성 필요');
  });

  test('아동용 개인정보 안내: 14세 미만 가입을 켠 사이트에만 있고, 처리방침이 바뀌면 [확인함]으로 확인한다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/policy-documents', { childPrivacy: 'check' });
    const child = kind(page, 'CHILD_PRIVACY');

    await expect(main(page).locator('[data-kasl-policy-kind]')).toHaveCount(2);
    await expect(child.getByRole('heading', { level: 2 })).toHaveText('아동용 개인정보 안내');
    await expect(
      child.getByRole('row').filter({ hasText: '아동용 개인정보 안내 버전 1' }),
    ).toContainText('시행 중');
    await expect(child).toContainText('처리방침의 새 버전(버전 2)이');
    await child.getByRole('button', { name: '확인함 (수정할 것 없음)' }).click();

    await expect(notices(page)).toContainText('아동용 개인정보 안내를 확인했습니다.');
    await expect(child.getByRole('button', { name: '확인함 (수정할 것 없음)' })).toHaveCount(0);
  });

  test('아동용 개인정보 안내의 새 버전: 쉬운 말 제목의 초안이고, 자리 표시가 남아 있으면 시행 화면이 먼저 채울 것을 알린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/policy-documents', {
      childPrivacy: 'available',
      policyReady: 'all',
    });
    // 시행 중인 버전이 없으면 주 버튼은 [초안 작성 도우미로 시작]이다: 도우미만 열고 초안은 만들지 않는다
    await kind(page, 'CHILD_PRIVACY')
      .getByRole('link', { name: '아동용 개인정보 안내: 초안 작성 도우미로 시작' })
      .click();

    await expect(h1(page, '아동용 개인정보 안내 초안 작성 도우미')).toBeFocused();
    await expect(notices(page)).toHaveCount(0);
    // 초안을 만들지 않고 나갈 수 있다: 답만 저장하고 목록으로 돌아가면 여전히 버전이 없다
    await page.getByRole('button', { name: '임시 저장' }).click();
    await expect(actionStatus(page, /답변을 저장했습니다/)).toBeVisible();
    await main(page)
      .getByRole('link', { name: /목록으로|돌아가기/ })
      .first()
      .click();
    await expect(h1(page, /^개인정보 처리방침$/)).toBeFocused();
    await expect(kind(page, 'CHILD_PRIVACY').getByRole('table')).toHaveCount(0);
    await kind(page, 'CHILD_PRIVACY')
      .getByRole('link', { name: '아동용 개인정보 안내: 초안 작성 도우미로 시작' })
      .click();
    await page.getByRole('button', { name: '저장하고 초안 만들기' }).click();

    await expect(h1(page, '아동용 개인정보 안내 버전 1')).toBeFocused();
    await expect(notices(page)).toContainText('답한 내용으로 버전 1의 초안을 만들었습니다.');
    await expect(page.getByRole('textbox', { name: '본문' })).toContainText(
      '내 정보는 무엇에 이용되나요?',
    );
    // 아동용 안내에는 법이 정한 필수 항목이 없고, 남은 자리를 채운 뒤에 시행한다
    await main(page).getByRole('link', { name: '문서 목록으로' }).click();
    await main(page).getByRole('link', { name: '아동용 개인정보 안내 버전 1 시행' }).click();
    await expect(main(page).getByRole('region', { name: '먼저 채울 것' })).toContainText(
      '내 정보는 무엇에 이용되나요?: 작성할 곳 1개',
    );
  });

  test('만 14세 미만 가입을 켜지 않은 사이트에는 아동용 개인정보 안내가 없다', async ({ page }) => {
    await openLoggedIn(page, '/policy-documents');

    await expect(kind(page, 'PRIVACY_POLICY').getByRole('row')).toHaveCount(3);
    await expect(kind(page, 'CHILD_PRIVACY')).toHaveCount(0);
  });

  test('내부 관리계획의 첫 버전: 초안의 자리 표시가 남아 있으면 시행할 수 없다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/internal-plan-documents', {
      reauthenticated: true,
      policyReady: 'all',
    });
    await kind(page, 'INTERNAL_PLAN')
      .getByRole('button', { name: '내부 관리계획: 빈 화면으로 시작' })
      .click();

    await expect(h1(page, '내부 관리계획 버전 1')).toBeFocused();
    await main(page).getByRole('link', { name: '초안 작성 도우미' }).click();
    await expect(h1(page, '내부 관리계획 초안 작성 도우미')).toBeFocused();
    // 질문이 적어 단계로 나누지 않고 한 화면에서 묻는다. 시스템이 아는 값은 묻지 않고 접어서 보인다
    await expect(page.getByRole('button', { name: '다음 단계' })).toHaveCount(0);
    await expect(main(page).locator('[data-kasl-policy-question]')).toHaveCount(3);
    await main(page).getByText('이미 정한 항목 보기').click();
    await expect(page.getByRole('link', { name: 'IP 접근 제어에서 변경' })).toBeVisible();
    // 수탁자는 처리방침과 함께 쓰는 답이다
    await expect(
      main(page).locator('[data-kasl-policy-question="trustees"] [data-kasl-policy-shared]'),
    ).toHaveText('이 답변은 개인정보 처리방침, 내부 관리계획에 함께 사용됩니다.');
    // 묻지 않고 초안에 적는 운영 방법은 읽는 목록이다. 서버가 내부에 있으면 출입통제의 일이 더해진다
    const duties = page.getByRole('region', {
      name: '이 계획을 시행하면 하기로 하는 일',
    });
    await expect(duties.getByRole('listitem')).toHaveCount(8);
    await page.getByRole('radio', { name: '우리 건물 안(전산실 등)' }).check();
    await expect(duties.getByRole('listitem')).toHaveCount(9);
    await page.getByRole('button', { name: '저장하고 초안에 반영' }).click();
    await expect(h1(page, '내부 관리계획 버전 1')).toBeFocused();
    // 편집기 위 막대: 남은 자리 수와 [다음 자리로]. 누르면 첫 자리를 선택하고 알린다
    await expect(main(page).getByText('[작성 필요] 18곳 남음')).toBeVisible();
    await page.getByRole('button', { name: '다음 자리로' }).click();
    await expect(page.getByRole('textbox', { name: '본문' })).toBeFocused();
    await expect(page.locator('.kasl-editor-content .kasl-fill-in').first()).toBeVisible();
    // 시행 화면은 항목마다 채울 곳을 보인다
    await toEnforce(page, '내부 관리계획 버전 1');
    await expect(main(page).getByRole('link', { name: /초안의 이 자리로 이동$/ })).toHaveCount(18);
    await expect(page.getByRole('button', { name: '시행', exact: true })).toHaveCount(0);
  });

  for (const width of [1280, 320]) {
    test(`도우미의 버튼 줄(${String(width)}px): 임시 저장은 줄의 오른쪽 끝이고, 중간 단계의 입력란에서 Enter를 눌러도 초안에 넣지 않는다`, async ({
      page,
    }) => {
      await page.setViewportSize({ width, height: 900 });
      await openLoggedIn(page, '/policy-documents', { reauthenticated: true });
      await kind(page, 'PRIVACY_POLICY')
        .getByRole('button', { name: '개인정보 처리방침: 새 버전 만들기(지금 버전을 바탕으로)' })
        .click();
      await expect(h1(page, '개인정보 처리방침 버전 3')).toBeFocused();
      await main(page).getByRole('link', { name: '초안 작성 도우미' }).click();
      await expect(h1(page, '개인정보 처리방침 초안 작성 도우미')).toBeFocused();
      const row = main(page).locator('[data-kasl-policy-actions]');
      const save = row.getByRole('button', { name: '임시 저장' });
      const finish = row.getByRole('button', { name: '저장하고 초안에 반영' });
      /** 버튼은 겹치지 않고 DOM의 차례대로 놓이며, 마지막(임시 저장)은 줄의 오른쪽 끝에 닿는다 */
      const expectLayout = async () => {
        const boxes = await row.getByRole('button').evaluateAll((buttons) =>
          buttons.map((button) => {
            const { left, right, top, bottom } = button.getBoundingClientRect();
            return { left, right, top, bottom };
          }),
        );
        boxes.slice(1).forEach((box, index) => {
          const before = boxes[index];
          if (before === undefined) return;
          expect(box.left >= before.right || box.top >= before.bottom).toBe(true);
        });
        const edge = await row.evaluate((element) => element.getBoundingClientRect().right);
        expect(Math.abs((boxes.at(-1)?.right ?? 0) - edge)).toBeLessThanOrEqual(1);
        await noSideScroll(page);
      };
      await expect(save).toBeVisible();
      await expect(finish).toHaveCount(0);
      await expectLayout();

      // 수탁자 질문은 "처리하는 개인정보" 다음의 "처리 위탁" 단계에 있다
      await page.getByRole('button', { name: '다음 단계' }).click();
      await page.getByRole('button', { name: '다음 단계' }).click();
      await page.getByRole('radio', { name: '수탁자가 있습니다' }).check();
      // 대화상자에서 누른 Enter는 표에 추가할 뿐 답을 저장하지 않는다
      await page.getByRole('button', { name: '수탁자 추가' }).click();
      const trustee = page.getByRole('dialog').getByRole('textbox', { name: /^수탁자 이름/ });
      await trustee.fill('가나클라우드');
      await trustee.press('Enter');
      await expect(page.getByRole('dialog')).toHaveCount(0);
      await expect(main(page).getByRole('rowheader', { name: '가나클라우드' })).toBeVisible();
      await expect(actionStatus(page, /답변을 저장했습니다/)).toHaveCount(0);
      await page.getByRole('button', { name: '이전 단계' }).click();
      await page.getByRole('button', { name: '이전 단계' }).click();
      await page.getByRole('radio', { name: /정보주체의 동의/ }).check();
      await page.getByRole('textbox', { name: '이렇게 정한 사유' }).press('Enter');
      await expect(actionStatus(page, /답변을 저장했습니다/)).toBeVisible();
      await expect(h1(page, '개인정보 처리방침 초안 작성 도우미')).toBeVisible();

      await toLastPolicyStep(page);
      await expect(finish).toBeVisible();
      await expectLayout();
      // 초안은 그대로다
      await main(page)
        .getByRole('link', { name: /돌아가기$/ })
        .click();
      await expect(page.getByRole('textbox', { name: '본문' })).toContainText('문의에 답하기 위해');
    });
  }

  test('도우미: [다음 단계]를 누르는 사이에 미리보기가 도착해도 버튼이 밀리지 않아 클릭이 사라지지 않는다', async ({
    page,
  }) => {
    // 미리보기는 서버에서 받아 그린다. 누름과 뗌 사이에 도착한 미리보기를 바로 그리면 위가 길어져 버튼이 밀리고, 떼는 곳이
    // 다른 요소가 되어 클릭이 사라진다. 그래서 누르는 동안 받은 미리보기는 뗀 뒤에 그린다
    let release = () => {};
    const held = new Promise<void>((resolve) => {
      release = resolve;
    });
    let hold = false;
    await page.route('**/api/admin/policy-questions/preview', async (route) => {
      if (!hold) {
        await route.continue();
        return;
      }
      await held;
      const body = route.request().postDataJSON() as { answers: Record<string, unknown> };
      await route.fulfill({
        json: {
          questions: Object.keys(body.answers).map((id) => ({
            id,
            fixed: [],
            paragraphs: Array.from({ length: 12 }, (_, at) => `미리보기 문단 ${String(at + 1)}`),
            missing: [],
          })),
          html: null,
        },
      });
    });
    await openLoggedIn(page, '/policy-documents/questions?kind=PRIVACY_POLICY');
    await expect(h1(page, '개인정보 처리방침 초안 작성 도우미')).toBeVisible();
    const stepHeading = (name: string) => page.getByRole('heading', { level: 3, name });
    await expect(stepHeading('1/3단계: 처리 근거: 회원')).toBeVisible();
    hold = true;
    const answered = page.waitForRequest('**/api/admin/policy-questions/preview');
    await main(page)
      .getByRole('radio', { name: /정보주체의 동의/ })
      .check();
    await answered;

    const next = page.getByRole('button', { name: '다음 단계' });
    await next.scrollIntoViewIfNeeded();
    const box = await next.boundingBox();
    if (box === null) throw new Error('[다음 단계]가 보이지 않습니다');
    await page.mouse.move(box.x + box.width / 2, box.y + box.height / 2);
    await page.mouse.down();
    // 누르고 있는 사이에 미리보기가 도착한다: 받은 뒤 두 프레임을 기다려도 버튼은 그 자리다
    const arrived = page.waitForResponse('**/api/admin/policy-questions/preview');
    release();
    await arrived;
    await page.evaluate(
      () =>
        new Promise<void>((resolve) => {
          requestAnimationFrame(() => {
            requestAnimationFrame(() => {
              resolve();
            });
          });
        }),
    );
    expect((await next.boundingBox())?.y).toBe(box.y);
    await expect(main(page).getByText('미리보기 문단 12')).toHaveCount(0);
    await page.mouse.up();
    await expect(stepHeading('2/3단계: 처리하는 개인정보')).toBeFocused();
  });

  test('도우미: 질문 위의 생략 기록을 받은 뒤에 질문을 함께 그려, 누르는 사이에 [답변 삭제]가 밀리지 않는다', async ({
    page,
  }) => {
    // 질문 위의 생략 기록(최고관리자)은 따로 받는다. [답변 삭제]를 누르는 사이에 그려지면 아래의 질문과 버튼이 밀려 떼는
    // 곳이 다른 요소가 되고 클릭이 사라진다. 그래서 화면은 생략 기록까지 받은 뒤에 한 번에 그린다
    let release = () => {};
    const held = new Promise<void>((resolve) => {
      release = resolve;
    });
    await page.route('**/api/admin/policy-documents/internal-plan/omission', async (route) => {
      await held;
      await route.continue();
    });
    await loggedInWorld(page);
    await page.goto('/internal-plan-documents/questions');
    const plan2 = main(page).locator('[data-kasl-policy-question="plan-2"]');
    // 생략 기록을 받기 전에는 질문을 보이지 않는다
    await expect(main(page).getByRole('status').filter({ hasText: '불러오는 중' })).toBeVisible();
    await expect(plan2).toHaveCount(0);
    release();
    await expect(plan2).toBeVisible();
    await expect(main(page).locator('[data-kasl-plan-omission]')).toBeVisible();
    // 생략 기록과 질문이 함께 그려진 뒤에는 답을 고르고 [답변 삭제]를 눌러 지운다
    await plan2.getByRole('radio', { name: /^대표자 \(소상공인이라/ }).check();
    await plan2.getByRole('button', { name: /: 답변 삭제$/ }).click();
    await expect(plan2.getByRole('button', { name: /: 답변 삭제$/ })).toHaveCount(0);
    await expect(plan2.getByRole('radio', { name: /^대표자 \(소상공인이라/ })).not.toBeChecked();
  });

  test('비어 있는 공용 값은 초안에서 사이트 설정으로 가서 적는다: 제목에 초점, 형식 오류는 칸 옆, 저장 결과는 상태 줄', async ({
    page,
  }) => {
    await openLoggedIn(page, '/policy-documents/3', { policies: 'draft' });
    await expect(
      main(page).getByText(
        /사이트 설정에 아직 입력하지 않은 값이 있습니다: 보호책임자의 성명이나 담당부서 이름, 보호책임자의 전화번호나 이메일/,
      ),
    ).toBeVisible();
    await main(page).getByRole('link', { name: '사이트 설정에서 입력' }).click();

    await expect(page).toHaveURL(/\/site-settings\?tab=privacy#kasl-policy-contacts$/);
    await expect(
      page.getByRole('heading', { name: '개인정보 처리방침에 기재하는 정보' }),
    ).toBeFocused();
    const officer = page.getByRole('group', { name: '개인정보 보호책임자' });
    await officer.getByRole('textbox', { name: '성명' }).fill('김하늘');
    await officer.getByRole('textbox', { name: '직위' }).fill('사무국장');
    await officer.getByRole('textbox', { name: '전화번호' }).fill('02-0000-0000');
    await officer.getByRole('textbox', { name: '이메일' }).fill('privacy');
    await page.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }).click();

    const email = officer.getByRole('textbox', { name: '이메일' });
    await expect(email).toBeFocused();
    await expect(email).toHaveAccessibleDescription(/이메일 형식이 아닙니다/);
    await email.fill('privacy@example.org');
    await page.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }).click();
    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
    // 법정 최소를 채웠으므로 상태 줄은 필수 항목을 모두 입력했다고 하고, 권장하는 부서 이름은 선택이라고 알린다
    const section = page.locator('#kasl-policy-contacts');
    await expect(
      section.getByText(
        '필수 항목은 모두 입력했습니다. 담당부서 이름까지 입력하면 더 좋습니다(선택).',
      ),
    ).toBeVisible();
  });

  test('담당부서가 따로 없으면 담당부서 칸만 비고 쓸 수 없으며, 열람 청구 접수 부서는 저장되고 권장 항목도 모두 입력한 것으로 본다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/site-settings?tab=privacy#kasl-policy-contacts');
    const section = page.locator('#kasl-policy-contacts');
    const officer = page.getByRole('group', { name: '개인정보 보호책임자와 담당부서' });
    await expect(
      section.getByText('필수 항목이 남았습니다: 성명이나 담당부서 이름, 전화번호나 이메일.'),
    ).toBeVisible();
    await officer.getByRole('textbox', { name: '성명' }).fill('김하늘');
    await officer.getByRole('textbox', { name: '전화번호' }).fill('02-0000-0000');
    await officer.getByRole('textbox', { name: '이메일' }).fill('privacy@example.org');
    const none = officer.getByRole('checkbox', { name: '담당부서가 따로 없습니다' });
    const department = officer.getByRole('textbox', { name: /^개인정보 보호 담당부서/ });
    await department.fill('총무팀');
    await none.check();
    await expect(department).toBeVisible();
    await expect(department).toBeDisabled();
    await expect(department).toHaveValue('');
    // 저장하기 전에 풀면 적은 값이 돌아온다
    await none.uncheck();
    await expect(department).toBeEnabled();
    await expect(department).toHaveValue('총무팀');
    await none.check();
    const accessDepartment = section.getByRole('textbox', { name: /^부서 이름/ });
    const accessContact = section.getByRole('textbox', { name: /^연락처/ });
    await section
      .getByRole('checkbox', { name: '개인정보 보호책임자(담당부서)의 연락처로 함께 받습니다' })
      .uncheck();
    await accessDepartment.fill('고객지원팀');
    await accessContact.fill('02-0000-0001');
    await page.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }).click();
    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
    await expect(section.getByText('필수 항목과 권장 항목을 모두 입력했습니다.')).toBeVisible();
    // 다시 열어도 담당부서는 비어 쓸 수 없고 열람 청구 접수 부서는 남아 있다
    await expect(none).toBeChecked();
    await expect(department).toBeDisabled();
    await expect(accessDepartment).toHaveValue('고객지원팀');
    await expect(accessContact).toHaveValue('02-0000-0001');
    // 저장한 뒤에는 되살리지 않는다
    await none.uncheck();
    await expect(department).toHaveValue('');
  });

  test('열람 청구는 처음에 보호책임자의 연락처로 함께 받는다. 키보드로 풀면 부서 이름이 필수이고, 비우면 그 칸에 오류를 보이며, 다시 고르면 저장되고 도우미도 빠진 값으로 세지 않는다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openLoggedIn(page, '/site-settings?tab=privacy#kasl-policy-contacts', {
      policyReady: 'settings',
    });
    const section = page.locator('#kasl-policy-contacts');
    const access = section.getByRole('group', { name: '열람 청구 접수 부서' });
    const byOfficer = access.getByRole('checkbox', {
      name: '개인정보 보호책임자(담당부서)의 연락처로 함께 받습니다',
    });
    const department = access.getByRole('textbox', { name: /^부서 이름/ });
    const contact = access.getByRole('textbox', { name: /^연락처/ });
    const save = section.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' });
    await expect(byOfficer).toBeChecked();
    await expect(department).toBeDisabled();
    await expect(contact).toBeDisabled();
    await expectNoViolations(page);

    await byOfficer.focus();
    await page.keyboard.press('Space');
    await expect(byOfficer).not.toBeChecked();
    await page.keyboard.press('Tab');
    await expect(department).toBeFocused();
    await expect(department).toHaveAttribute('required', '');
    await contact.fill('02-0000-0001');
    await save.press('Enter');
    await expect(department).toBeFocused();
    await expect(department).toHaveAccessibleDescription(
      /부서 이름을 입력해 주세요\. 따로 받는 부서가/,
    );
    await expect(contact).toHaveValue('02-0000-0001');
    await expectNoViolations(page);
    const overflow = await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    );
    expect(overflow).toBeLessThanOrEqual(0);

    // 다시 고르면 오류가 사라지고, 저장하기 전에 풀면 적은 값이 돌아온다
    await byOfficer.press('Space');
    await expect(contact).toHaveValue('');
    await expect(access.getByText(/^부서 이름을 입력해 주세요/)).toHaveCount(0);
    await byOfficer.press('Space');
    await expect(contact).toHaveValue('02-0000-0001');
    await byOfficer.press('Space');
    await save.press('Enter');
    await expect(actionStatus(page, SAVED_AT)).toBeVisible();

    await openLoggedIn(page, '/policy-documents/questions?kind=PRIVACY_POLICY', {
      policyReady: 'settings',
    });
    await main(page).getByText('이미 정한 항목 보기').click();
    await expect(
      main(page).getByText('따로 두지 않음 (개인정보 보호책임자의 연락처로 안내합니다)'),
    ).toBeVisible();
    await expect(main(page).locator('[data-kasl-policy-known-missing]')).not.toContainText(
      '열람 청구 접수 부서',
    );
  });

  test('도우미는 빈 설정을 첫 단계에는 하나씩, 다음 단계에는 한 상자로 경고하고 설정으로 가는 링크를 상자 안에 둔다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openLoggedIn(page, '/policy-documents/questions?kind=PRIVACY_POLICY');
    const first = main(page).locator('[data-kasl-policy-missing-settings] [data-kasl-notice]');
    await expect(first).toContainText('주의: 먼저 입력할 설정이 있습니다.');
    const known = main(page).locator('[data-kasl-policy-known-missing]');
    await expect(known.locator('[data-kasl-notice]')).toHaveCount(0);
    await expect(known).toContainText('꼭 필요한 값이 비어 있습니다.');
    await expectNoViolations(page);

    await page.getByRole('button', { name: '다음 단계' }).click();
    await expect(first).toHaveCount(0);
    const warning = known.locator('[data-kasl-notice]');
    await expect(warning).toContainText(
      /주의: 입력하지 않은 값이 \d개 있습니다: .*보호책임자의 성명/,
    );
    await expectNoViolations(page);
    const overflow = await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    );
    expect(overflow).toBeLessThanOrEqual(0);
    await warning.getByRole('link').first().click();
    await expect(page).toHaveURL(/\/site-settings\?tab=privacy#kasl-policy-contacts$/);
  });

  test('처리자 이름을 바꾸면 바뀐 사유를 고르고, 영업양도·합병이면 정보주체에게 알릴 것을 그 자리에서 안내한다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/site-settings?tab=privacy#kasl-policy-contacts');
    // 민간 비영리 단체라 이름 칸은 "법인·단체 이름"이다
    const name = page.getByRole('textbox', { name: '법인·단체 이름' });
    await name.fill('샘플문화재단');
    const reason = page.getByRole('radiogroup', { name: /^이름이 변경된 사유/ });
    await expect(reason).toBeVisible();
    await page.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }).click();
    await expect(reason.getByRole('radio').first()).toBeFocused();
    await expect(reason).toHaveAccessibleDescription(/이름이 변경된 사유를 선택해 주세요/);

    await reason.getByRole('radio', { name: /영업양도/ }).check();
    await expect(main(page).getByText('정보주체에게 미리 알려야 합니다')).toBeVisible();
    await page.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }).click();
    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
    // 저장하면 사유 칸이 사라진다(지금 이름과 같다)
    await expect(reason).toHaveCount(0);
  });

  test('구역 제목 아래 설명과 묶음 칸(보호책임자) 아래 설명이 같은 폭(폼의 폭)에서 줄을 바꾼다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1280, height: 900 });
    await openLoggedIn(page, '/site-settings?tab=privacy#kasl-policy-contacts');
    const section = page.locator('#kasl-policy-contacts');
    const sectionHelp = section.locator('h2 + p');
    const officerHelp = page
      .getByRole('group', { name: '개인정보 보호책임자' })
      .locator('p')
      .first();
    const form = section.locator('form');
    const [a, b, f] = await Promise.all([
      sectionHelp.boundingBox(),
      officerHelp.boundingBox(),
      form.boundingBox(),
    ]);
    expect(a?.width).toBeGreaterThan(0);
    expect(Math.abs((a?.width ?? 0) - (b?.width ?? -1))).toBeLessThanOrEqual(1);
    expect(Math.abs((a?.width ?? 0) - (f?.width ?? -1))).toBeLessThanOrEqual(1);
  });

  test('시행하거나 예약한 문서가 없으면 이름을 처음 적을 때 바뀐 사유를 묻지 않는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/site-settings?tab=privacy#kasl-policy-contacts', {
      policies: 'empty',
    });
    await page.getByRole('textbox', { name: '법인·단체 이름' }).fill('샘플문화재단');
    await expect(page.getByRole('radiogroup', { name: /^이름이 변경된 사유/ })).toHaveCount(0);
    await page.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }).click();
    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
  });

  test('화면을 연 뒤 다른 관리자가 문서를 시행해 서버가 사유를 물으면(400) 사유 칸이 나타나고 초점이 그 칸으로 간다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/site-settings?tab=privacy#kasl-policy-contacts', {
      policies: 'empty',
    });
    // 그사이 다른 관리자가 처리방침을 시행했다: 저장은 사유를 묻고(400), 다시 읽은 조회 값은 운영을 시작한 상태다
    let enforced = false;
    await page.route('**/api/admin/policy-contacts', async (route) => {
      if (route.request().method() === 'PUT' && !enforced) {
        enforced = true;
        await route.fulfill({
          status: 400,
          contentType: 'application/problem+json',
          body: JSON.stringify({
            type: 'about:blank',
            title: 'validation',
            status: 400,
            code: 'validation',
            detail: '입력한 내용을 확인해 주세요.',
            errors: [{ field: 'nameChange', message: '이름이 변경된 사유를 골라 주세요.' }],
          }),
        });
        return;
      }
      if (route.request().method() === 'GET' && enforced) {
        const response = await route.fetch();
        const view = (await response.json()) as Record<string, unknown>;
        await route.fulfill({ response, json: { ...view, processorNameInEffect: true } });
        return;
      }
      await route.continue();
    });
    const name = page.getByRole('textbox', { name: '법인·단체 이름' });
    await name.fill('샘플문화재단');
    const reason = page.getByRole('radiogroup', { name: /^이름이 변경된 사유/ });
    await expect(reason).toHaveCount(0);
    await page.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }).click();

    await expect(reason).toBeVisible();
    await expect(reason.getByRole('radio').first()).toBeFocused();
    await expect(reason).toHaveAccessibleDescription(/이름이 변경된 사유를 골라 주세요/);
    await expect(name).toHaveValue('샘플문화재단');
    await reason.getByRole('radio', { name: /상호\(명칭\)만/ }).check();
    await page.getByRole('button', { name: '개인정보 처리방침에 기재하는 정보 저장' }).click();
    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
  });

  test('초안을 지운다: 위험 확인을 거쳐 목록으로 돌아간다', async ({ page }) => {
    await openLoggedIn(page, '/policy-documents/3', {
      policies: 'draft',
      reauthenticated: true,
    });
    await expect(h1(page, '개인정보 처리방침 버전 3')).toBeVisible();

    await page.getByRole('button', { name: '초안 삭제' }).click();
    const dialog = dialogTitled(page, 'alertdialog', '초안 삭제');
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    await dialog.getByRole('button', { name: '초안 삭제' }).click();

    await expect(h1(page, /^개인정보 처리방침$/)).toBeVisible();
    await expect(notices(page)).toContainText('버전 3의 초안을 삭제했습니다.');
  });

  test('초안 삭제를 누르는 사이에 편집기가 도착해도 버튼이 밀리지 않아 클릭이 사라지지 않는다', async ({
    page,
  }) => {
    // 본문이 불러오는 동안의 자리보다 길어 편집기가 붙으면 아래의 버튼이 밀린다. 누름과 뗌 사이에 붙으면 떼는 곳이 다른
    // 요소가 되어 클릭이 사라진다. 그래서 편집기는 뗀 뒤에 붙는다
    const release = await holdEditorBundle(page);
    await openLoggedIn(page, '/policy-documents/3', { policies: 'draft', reauthenticated: true });
    const loading = page.locator('[data-kasl-editor-loading]');
    await expect(loading).toBeVisible();
    const remove = page.getByRole('button', { name: '초안 삭제' });
    await remove.scrollIntoViewIfNeeded();
    const box = await remove.boundingBox();
    if (box === null) throw new Error('[초안 삭제]가 보이지 않습니다');
    await page.mouse.move(box.x + box.width / 2, box.y + box.height / 2);
    await page.mouse.down();
    const arrived = page.waitForResponse(/\/EditorImpl-[\w-]+\.js(?:\?|$)/);
    await release();
    await (await arrived).finished();
    // 받은 묶음을 실행하고 그릴 틈을 준다. 같은 묶음을 다시 가져오면 실행이 끝난 뒤에 돌아온다
    await page.evaluate(
      async (url) => {
        await import(url);
        for (let frame = 0; frame < 10; frame += 1) await new Promise(requestAnimationFrame);
      },
      (await arrived).url(),
    );
    await expect(loading).toBeVisible();
    expect((await remove.boundingBox())?.y).toBe(box.y);
    await page.mouse.up();

    const dialog = dialogTitled(page, 'alertdialog', '초안 삭제');
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    // 떼면 편집기가 붙고, 붙어도 대화상자와 초점은 그대로다
    await expect(loading).toHaveCount(0);
    await expect(page.locator('.kasl-editor-content')).toHaveCount(1);
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
  });

  test('다른 관리자가 먼저 고쳤으면 덮어쓰지 않고, 누를 때만 다시 불러온다', async ({ page }) => {
    await openLoggedIn(page, '/policy-documents/3', { policies: 'draft' });
    await expect(page.getByRole('textbox', { name: '본문' })).toBeVisible();
    await world(page, { touchPolicy: 3 });

    await page.getByRole('button', { name: '저장', exact: true }).click();
    await expect(
      main(page).getByText('다른 곳에서 먼저 수정했습니다.', { exact: true }),
    ).toBeVisible();
    await expect(failedStatus(page, '다른 곳에서 먼저 수정했습니다.')).toBeVisible();
    await page.getByRole('button', { name: '최신 내용 다시 불러오기' }).click();
    await expect(main(page).getByText('다른 곳에서 먼저 수정했습니다.')).toHaveCount(0);
    await page.getByRole('button', { name: '저장', exact: true }).click();
    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
  });

  test('처리방침 초안: 편집기의 [초안 작성 도우미]로 답하고 → 바뀌는 항목만 골라 넣거나 전체를 바꾸고 → 미리 보기로 확인한다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/policy-documents', { reauthenticated: true, policyReady: 'all' });
    await kind(page, 'PRIVACY_POLICY')
      .getByRole('button', { name: '개인정보 처리방침: 새 버전 만들기(지금 버전을 바탕으로)' })
      .click();
    await expect(h1(page, '개인정보 처리방침 버전 3')).toBeFocused();
    const editor = page.getByRole('textbox', { name: '본문' });
    await expect(editor).toContainText('문의에 답하기 위해');

    // 저장하지 않은 편집이 있으면 도우미로 가기 전에 묻는다
    await editor.click();
    await page.keyboard.press(END_OF_DOCUMENT);
    await page.keyboard.press('Enter');
    await page.keyboard.type('직접 적은 문단입니다.');
    await main(page).getByRole('link', { name: '초안 작성 도우미' }).click();
    await dialogTitled(page, 'alertdialog', '저장하지 않은 변경이 있습니다')
      .getByRole('button', { name: '계속 편집' })
      .click();
    await expect(editor).toContainText('직접 적은 문단입니다.');
    await page.getByRole('button', { name: '저장', exact: true }).click();
    await expect(actionStatus(page, SAVED_AT)).toBeVisible();
    await main(page).getByRole('link', { name: '초안 작성 도우미' }).click();

    // 도우미: 이미 정한 값은 다시 묻지 않고 보인다
    await expect(h1(page, '개인정보 처리방침 초안 작성 도우미')).toBeFocused();
    // 값의 목록은 접혀 있고 비어 있는 값의 수는 접힌 채로 보인다. 변경하는 곳의 링크는 묶음마다 목록 안에 있다
    await expect(main(page).getByText('개인정보처리자의 이름')).toBeHidden();
    await expect(main(page).locator('[data-kasl-policy-known-missing]')).toBeVisible();
    await main(page).getByText('이미 정한 항목 보기').click();
    await expect(
      main(page).getByRole('link', { name: '개인정보 처리방침에 기재하는 정보에서 변경' }),
    ).toBeVisible();
    await expect(main(page).getByText('개인정보처리자의 이름')).toBeVisible();

    // 법의 빈틈인 질문: 정해진 문장이 늘 보이고, 답하면 사유 칸이 나온다
    const basis = page.getByRole('radiogroup', {
      name: /^회원 가입 초대를 받을 사람의 이메일을/u,
    });
    await expect(basis).toHaveAccessibleDescription(
      /법령에 정해진 기준이 없어 직접 정해야 하는 항목입니다/,
    );
    await expect(basis.getByRole('radio', { name: /공공기관의 소관 업무/ })).toHaveCount(0);
    // 저장해 둔 답을 지우고 처음부터 답한다
    await main(page)
      .locator('[data-kasl-policy-question="invite-basis"]')
      .getByRole('button', { name: /답변 삭제$/u })
      .click();
    await expect(basis.getByRole('radio', { checked: true })).toHaveCount(0);
    // 선택지를 바꾸면 사유도 그 선택지의 문장으로 바뀐다. 이 테스트는 사유를 비운 때의 안내도 보려고 비운다
    const filled = page.getByRole('textbox', { name: '이렇게 정한 사유' });
    await basis.getByRole('radio', { name: /정보주체의 동의/ }).check();
    await expect(filled).toHaveValue(/동의를 받아 초대하는 것으로 정했습니다/);
    await basis.getByRole('radio', { name: /정당한 이익/ }).check();
    await expect(filled).toHaveValue(/이메일이 필요하고, 그 이익이/);
    await filled.fill('');
    // 수탁자: 처리 위탁 단계에서 있으면 행을 적고, 없으면 "수탁자 없음"을 고른다
    const trustees = page.getByRole('radiogroup', { name: /^서버 운영이나 이메일 발송같이/u });
    await page.getByRole('button', { name: '다음 단계' }).click();
    await page.getByRole('button', { name: '다음 단계' }).click();
    await expect(
      main(page).locator('[data-kasl-policy-step]').filter({ hasText: '처리 위탁' }),
    ).toBeFocused();
    await trustees.getByRole('radio', { name: '수탁자가 있습니다' }).check();
    await page.getByRole('button', { name: '수탁자 추가' }).click();
    const row = page.getByRole('dialog');
    await row.getByRole('textbox', { name: '수탁자 이름' }).fill('가나클라우드');
    await row.getByRole('textbox', { name: '위탁 업무' }).fill('서버 운영');
    await row.getByRole('button', { name: '표에 추가' }).click();
    await toLastPolicyStep(page);
    await page.getByRole('button', { name: '저장하고 초안에 반영' }).click();
    // 사유가 비어도 답은 저장되지만 일부만 답한 것이라 초안에는 넣지 않고, 버튼 아래에서 그 칸으로 간다
    const missing = main(page).locator('[data-kasl-policy-missing-items]');
    await expect(missing).toContainText('답하지 않은 질문 1개');
    await expect(actionStatus(page, /답변을 저장했습니다/)).toBeVisible();
    await missing.getByRole('button', { name: /^1단계: .+: 답하러 가기$/ }).click();
    const reason = page.getByRole('textbox', { name: '이렇게 정한 사유' });
    await expect(reason).toBeFocused();
    await reason.fill('소속 회원만 초대합니다');
    await toLastPolicyStep(page);
    await page.getByRole('button', { name: '저장하고 초안에 반영' }).click();

    // 편집기에 내용이 있으면 반영하는 방법을 고른다. 먼저 바뀌는 항목만 골라 넣는다
    const apply = dialogTitled(page, 'dialog', '초안에 반영');
    await expect(apply.getByRole('radio', { name: '전체 변경' })).toBeFocused();
    await apply.getByRole('radio', { name: '변경되는 항목만 선택해 반영' }).check();
    await apply.getByRole('button', { name: '다음' }).click();
    await expect(h1(page, '변경되는 항목만 선택해 반영')).toBeFocused();
    // 도우미의 입력란이 없는 다른 화면이고, 새로 고침과 뒤로 가기가 된다
    await expect(page).toHaveURL(/\/policy-documents\/3\/sections$/);
    await expect(main(page).locator('[data-kasl-policy-question]')).toHaveCount(0);
    await page.reload();
    await expect(h1(page, '변경되는 항목만 선택해 반영')).toBeVisible();
    const purpose = main(page).locator('[data-kasl-policy-section="처리 목적"]');
    await purpose.getByRole('button', { name: '처리 목적: 이 항목 다시 만들기' }).click();
    const confirm = dialogTitled(page, 'alertdialog', '직접 수정한 항목 다시 만들기');
    await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
    await expect(confirm.getByRole('table')).toContainText('문의에 답하기 위해');
    await confirm.getByRole('button', { name: '다시 만들기' }).click();
    await expect(purpose.getByText(/"처리 목적" 항목을 다시 만들었습니다/)).toBeVisible();
    await expect(purpose).toContainText('변경 없음');
    await expect(purpose.getByRole('button')).toHaveCount(0);

    await main(page).getByRole('link', { name: '편집기로 돌아가기' }).last().click();
    await expect(h1(page, '개인정보 처리방침 버전 3')).toBeFocused();
    await expect(editor).toContainText('개인정보처리자의 정당한 이익');
    await expect(editor).toContainText('직접 적은 문단입니다.');
    await expect(editor).not.toContainText('가나클라우드');

    // 전체 바꾸기: 저장한 답이 다시 채워져 있고, 차이를 보고 확인한 뒤 바꾼다
    await main(page).getByRole('link', { name: '초안 작성 도우미' }).click();
    await expect(h1(page, '개인정보 처리방침 초안 작성 도우미')).toBeFocused();
    await expect(page.getByRole('textbox', { name: '이렇게 정한 사유' })).toHaveValue(
      '소속 회원만 초대합니다',
    );
    await toLastPolicyStep(page);
    await page.getByRole('button', { name: '저장하고 초안에 반영' }).click();
    await apply.getByRole('radio', { name: '전체 변경' }).check();
    await apply.getByRole('button', { name: '다음' }).click();
    const whole = dialogTitled(page, 'dialog', '본문 전체 변경');
    await expect(whole.getByRole('heading', { name: '본문 전체 변경' })).toBeFocused();
    await expect(page.getByRole('dialog')).toHaveCount(1);
    await expect(whole.getByRole('table')).toContainText('가나클라우드: 서버 운영');
    await expect(whole.getByRole('table')).toContainText('직접 적은 문단입니다.');
    await whole.getByRole('button', { name: '전체 변경' }).click();

    await expect(h1(page, '개인정보 처리방침 버전 3')).toBeFocused();
    await expect(notices(page)).toContainText('답변으로 만든 초안을 본문에 반영했습니다.');
    await expect(editor).toContainText('가나클라우드: 서버 운영');
    await expect(editor).not.toContainText('직접 적은 문단입니다.');

    // 미리 보기: 저장한 본문을 공개 화면 모양으로 펼치고 작성할 자리를 칠한다
    await main(page).getByRole('button', { name: '미리 보기' }).click();
    await expect(page.getByRole('heading', { name: '미리 보기', level: 3 })).toBeFocused();
    await expect(main(page).getByRole('button', { name: '미리 보기 닫기' })).toHaveAttribute(
      'aria-expanded',
      'true',
    );
    const preview = main(page).locator('[data-kasl-policy-preview]');
    await expect(preview.getByText('가나클라우드: 서버 운영')).toBeVisible();
    await expect(preview.locator('.kasl-fill-in').first()).toBeVisible();
  });

  test('맨 아래 항목을 삭제하면 초점이 옮겨 간 앞 항목에 결과가 보인다', async ({ page }) => {
    const OLD = '예전 조항';
    let removed = false;
    // 창보다 긴 목록의 맨 아래에, 현재 설정으로 만든 초안에는 없는 항목이 있다
    await page.route('**/api/admin/policy-documents/3/sections', async (route) => {
      const response = await route.fetch();
      const view = (await response.json()) as { sections: Record<string, unknown>[] };
      const extra = (heading: string, state: string) => ({
        ...view.sections[0],
        heading,
        renderedHtml: `<h2>${heading}</h2><p>${heading}의 내용</p>`,
        regeneratedHtml: null,
        edited: false,
        differs: false,
        state,
      });
      const own = Array.from({ length: 12 }, (_, index) => extra(`추가 조항 ${index + 1}`, 'OWN'));
      const sections = [...view.sections, ...own, ...(removed ? [] : [extra(OLD, 'RETIRED')])];
      await route.fulfill({ response, json: { ...view, sections } });
    });
    await page.route('**/api/admin/policy-documents/3/sections/remove', async (route) => {
      removed = true;
      const url = route
        .request()
        .url()
        .replace(/\/sections\/remove$/, '');
      await route.fulfill({ response: await route.fetch({ url, method: 'GET' }) });
    });
    await openLoggedIn(page, '/policy-documents/3/sections', { policies: 'draft' });
    await main(page)
      .getByRole('button', { name: `${OLD}: 이 항목 삭제` })
      .click();
    const confirm = dialogTitled(page, 'alertdialog', '이 항목 삭제');
    await expect(confirm.getByRole('table')).toContainText('삭제할 내용');
    await expect(confirm.getByRole('table')).not.toContainText('삭제됨');
    await confirm.getByRole('button', { name: '삭제', exact: true }).click();

    const landing = main(page).locator('[data-kasl-policy-section="추가 조항 12"]');
    await expect(landing.getByText('추가 조항 12', { exact: true })).toBeFocused();
    await expect(landing.getByText(`"${OLD}" 항목을 삭제했습니다`)).toBeInViewport();
  });

  test('빠진 항목의 [설정으로 가기]는 그 설정 구역의 제목으로 초점을 옮기고, 뒤로 가면 저장한 답이 남은 도우미다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/policy-documents/questions?kind=PRIVACY_POLICY&draft=3', {
      policies: 'draft',
    });
    await page
      .locator('[data-kasl-policy-question="invite-basis"] input[type="radio"]')
      .first()
      .check();
    await toLastPolicyStep(page);
    await page.getByRole('button', { name: '저장하고 초안에 반영' }).click();
    await main(page)
      .locator('[data-kasl-policy-missing-items]')
      .getByRole('link', { name: /안내 문구를 표시하는 방법: 설정으로 가기$/ })
      .click();
    await expect(
      page.getByRole('heading', { name: '개인정보 열람 요구에 답변할 때 추가하는 안내 문구' }),
    ).toBeFocused();
    await page.goBack();
    await expect(h1(page, '개인정보 처리방침 초안 작성 도우미')).toBeVisible();
    await expect(
      page.locator('[data-kasl-policy-question="invite-basis"] input[type="radio"]').first(),
    ).toBeChecked();
  });

  test('초안에 반영 대화상자: 좁고 낮은 화면(320×568)에서 버튼이 보이고, 긴 표는 키보드로 스크롤하며, 초점이 대화상자를 벗어나지 않고 Esc로 닫으면 누른 버튼으로 돌아간다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 568 });
    await openLoggedIn(page, '/policy-documents/questions?kind=PRIVACY_POLICY&draft=3', {
      policies: 'draft',
      policyReady: 'all',
    });
    await toLastPolicyStep(page);
    const opener = page.getByRole('button', { name: '저장하고 초안에 반영' });
    await opener.click();
    const choose = dialogTitled(page, 'dialog', '초안에 반영');
    await expect(choose.getByRole('radio', { name: '전체 변경' })).toBeFocused();
    await choose.getByRole('radio', { name: '전체 변경' }).check();
    await choose.getByRole('button', { name: '다음' }).click();

    const whole = dialogTitled(page, 'dialog', '본문 전체 변경');
    await expect(whole.getByRole('heading', { name: '본문 전체 변경' })).toBeFocused();
    for (const name of ['취소', '이전', '전체 변경']) {
      await expect(whole.getByRole('button', { name, exact: true })).toBeInViewport({ ratio: 1 });
    }
    await noSideScroll(page);
    // 표의 상자는 초점을 받아 화살표 키로 스크롤한다
    const box = whole.locator('[data-kasl-policy-diff-box]');
    await tabTo(page, box);
    await page.keyboard.press('End');
    await expect.poll(() => box.evaluate((element) => element.scrollTop)).toBeGreaterThan(0);
    // 대화상자의 모든 자리를 지나도 초점이 밖으로 나가지 않는다
    for (let count = 0; count < 8; count += 1) {
      await page.keyboard.press('Tab');
      expect(
        await page.evaluate(
          () => document.activeElement?.closest('[role="dialog"]') !== null || !document.hasFocus(),
        ),
      ).toBe(true);
    }
    await page.keyboard.press('Escape');
    await expect(page.getByRole('dialog')).toHaveCount(0);
    await expect(opener).toBeFocused();
    await expect(actionStatus(page, /답변을 저장했습니다/)).toBeVisible();
  });

  test('비교표: 직전 버전과 달라진 줄을 표로 보이고, 구분을 글자로 적는다', async ({ page }) => {
    await openLoggedIn(page, '/policy-documents/2');
    await page.getByRole('link', { name: '버전 1과 비교' }).click();

    await expect(h1(page, '개인정보 처리방침 버전 2와 버전 1의 비교')).toBeFocused();
    await expect(main(page).getByText('달라진 곳이 1곳 있습니다.')).toBeVisible();
    const rows = main(page).getByRole('table').getByRole('row');
    await expect(rows).toHaveCount(2);
    await expect(rows.nth(1)).toContainText('바뀜');
    await expect(rows.nth(1)).toContainText('6개월 보관한 뒤');
    await expect(rows.nth(1)).toContainText('1년 보관한 뒤');
    await page.getByRole('checkbox', { name: '달라지지 않은 부분도 보기' }).check();
    await expect(rows.filter({ hasText: '같음' }).first()).toBeVisible();
  });

  test('비교표: 320px에서는 변경 전과 변경 후를 위아래로 쌓고 칸마다 어느 쪽인지 적는다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openLoggedIn(page, '/policy-documents/2/comparison');

    const cells = main(page).locator('tbody tr').first().getByRole('cell');
    await expect(cells.nth(1).getByText('변경 전 (버전 1)')).toBeVisible();
    await expect(cells.nth(2).getByText('변경 후 (버전 2)')).toBeVisible();
    const before = await cells.nth(1).boundingBox();
    const after = await cells.nth(2).boundingBox();
    if (before === null || after === null) throw new Error('비교표의 칸이 보이지 않습니다.');
    expect(after.y).toBeGreaterThanOrEqual(before.y + before.height);
    await noSideScroll(page);
  });

  test('설정이 달라졌으면 "갱신 필요"와 달라진 항목을 보인다', async ({ page }) => {
    await openLoggedIn(page, '/policy-documents/2', { policyFactsChanged: true });

    await expect(main(page).getByText('갱신이 필요합니다')).toBeVisible();
    const facts = main(page).getByRole('table', { name: '달라진 사이트 설정' });
    await expect(facts.getByRole('row').nth(1)).toHaveText(/"문의" 폼의 보관 기간.*1년.*2년/);
  });

  test('달라진 설정을 넣은 버전을 예약하면 할 일 알림이 그치고 시행 중인 버전이 그 사실을 보인다. 예약을 취소하면 다시 알린다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/policy-documents', {
      reauthenticated: true,
      policyFactsChanged: true,
    });
    const alert = async () =>
      (
        (await (await page.request.get('/api/admin/dashboard/review-alerts')).json()) as {
          kind: string;
          reason: string;
        }[]
      ).find((item) => item.kind === 'privacy-policy-outdated')?.reason;
    expect(await alert()).toBe('facts-changed');
    await kind(page, 'PRIVACY_POLICY')
      .getByRole('button', { name: '개인정보 처리방침: 새 버전 만들기(지금 버전을 바탕으로)' })
      .click();
    await expect(h1(page, '개인정보 처리방침 버전 3')).toBeFocused();
    await toEnforce(page, '개인정보 처리방침 버전 3');
    await confirmPolicy(page);
    await page.getByRole('button', { name: '시행 예약', exact: true }).click();
    await expect(notices(page)).toContainText('에 시행하도록 예약했습니다.');
    expect(await alert()).toBeUndefined();

    await main(page).getByRole('link', { name: '개인정보 처리방침 버전 2' }).click();
    await expect(main(page).getByText('달라진 설정을 반영한 버전이 시행 예정입니다')).toBeVisible();
    await expect(main(page).getByText('갱신이 필요합니다')).toHaveCount(0);
    await main(page).getByRole('link', { name: '버전 3 보기' }).click();
    await expect(h1(page, '개인정보 처리방침 버전 3')).toBeVisible();
    await page.getByRole('button', { name: '시행 예약 취소' }).click();
    await dialogTitled(page, 'alertdialog', '시행 예약 취소')
      .getByRole('button', { name: '시행 예약 취소' })
      .click();
    await expect(notices(page)).toContainText('시행 예약을 취소했습니다.');
    expect(await alert()).toBe('facts-changed-draft');
  });

  test('초안을 만든 뒤에 설정이 달라졌으면 확인하고 시행하고, 시행한 뒤에는 "갱신 필요"가 남지 않는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/policy-documents', { reauthenticated: true });
    await kind(page, 'PRIVACY_POLICY')
      .getByRole('button', { name: '개인정보 처리방침: 새 버전 만들기(지금 버전을 바탕으로)' })
      .click();
    await expect(h1(page, '개인정보 처리방침 버전 3')).toBeFocused();
    await world(page, { policyFactsChanged: true });
    await toEnforce(page, '개인정보 처리방침 버전 3');
    const facts = main(page).locator('[data-kasl-policy-question="facts"]');
    await expect(facts.getByRole('listitem')).toHaveText([
      '"문의" 폼의 보관 기간: 초안을 만들 때 1년, 지금 2년',
    ]);

    const today = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date());
    await page.getByRole('textbox', { name: '시행일' }).fill(today);
    await page.getByRole('textbox', { name: '권장보다 이르게 시행하는 사유' }).fill('설정 반영');
    await confirmPolicy(page);
    const check = facts.getByRole('checkbox', { name: /^달라진 사이트 설정 1건을/ });
    await check.uncheck();
    await page.getByRole('button', { name: '시행', exact: true }).click();
    await expect(check).toBeFocused();
    await check.check();
    await page.getByRole('button', { name: '시행', exact: true }).click();

    await expect(notices(page)).toContainText('시행했습니다.');
    await expect(main(page).getByText('갱신이 필요합니다')).toHaveCount(0);
    await page.goto('/policy-documents');
    await expect(kind(page, 'PRIVACY_POLICY')).toContainText('버전 3');
    await expect(kind(page, 'PRIVACY_POLICY')).not.toContainText('갱신이 필요합니다');
  });

  test('최고관리자가 아니면 관리 화면이 메뉴에 없고 주소로 들어와도 접근 권한 없음이다. 메뉴의 내부 관리계획은 읽기 화면을 연다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/policy-documents', {
      superAdmin: false,
      permissions: ['redirect:VIEW'],
    });

    await expect(h1(page, '접근 권한이 없습니다')).toBeVisible();
    await expect(
      nav(page).getByRole('link', { name: '개인정보 처리방침', exact: true, includeHidden: true }),
    ).toHaveCount(0);
    await expect(
      nav(page).locator('a[href$="/policy-documents"], a[href$="/internal-plan-documents"]'),
    ).toHaveCount(0);
    const plan = nav(page).getByRole('link', { name: /내부 관리계획/, includeHidden: true });
    await expect(plan).toHaveCount(1);
    await expect(plan).toHaveAttribute('href', /\/internal-plan$/);
  });
});

test.describe('axe 접근성 검사 (위반 0건): 사이트 운영 화면', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 리다이렉트 목록과 입력 오류`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/redirects');
      await present(page, 'main table tbody tr');
      const dialog = await openAdd(page, '규칙 추가');
      await dialog.getByRole('button', { name: '규칙 추가' }).click();
      await present(page, '[role="dialog"] [aria-invalid="true"]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 사이트 설정과 AI 크롤러 반영 대기`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/site-settings?tab=search', {
        aiCrawlersPending: 'ALLOW',
        noAlertRecipients: true,
      });
      await present(page, '[data-kasl-setting="kasl.seo.ai-crawlers"]');
      await present(page, '#kasl-ai-crawlers');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 저작권 수령인 폼의 입력 오류와 묶음 폼`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/site-settings?tab=copyright', { ai: 'on' });
      await present(page, '[data-kasl-copyright-agent-state]');
      await page.getByRole('radio', { name: '팩스 없음' }).check();
      await page.getByRole('button', { name: '저작권 수령인 저장' }).click();
      await present(page, 'main [aria-invalid="true"]');
      await expectNoViolations(page);

      await page.goto('/site-settings?tab=ai');
      await present(page, '[data-kasl-setting-form="ai-admin-limits"] input');
      await expectNoViolations(page);

      await page.goto('/site-settings?tab=report');
      await present(page, '[data-kasl-setting-form="report-auto-block"] input');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 정기 점검 탭의 점검 기록 보관 기간(1년: 법정 하한과 영향, 도움말 펼침)`, async ({
      page,
    }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/site-settings?tab=review', { reviewRetentionYears: 1 });
      await present(page, '[data-kasl-review-retention-impact]');
      await main(page)
        .getByRole('region', { name: '점검 기록 보관 기간' })
        .getByRole('button', { name: '점검 기록 보관 기간 도움말' })
        .click();
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 개인정보 처리방침 목록`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/policy-documents', { policies: 'scheduled' });
      await present(page, '[data-kasl-policy-kind="PRIVACY_POLICY"] table tbody tr');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 내부 관리계획 목록`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/internal-plan-documents', { currentPlan: true });
      await present(page, '[data-kasl-policy-kind="INTERNAL_PLAN"] table tbody tr');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 아동용 개인정보 안내가 있는 목록과 확인 안내`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/policy-documents', { childPrivacy: 'check' });
      await present(page, '[data-kasl-policy-kind="CHILD_PRIVACY"] table tbody tr');
      await present(page, '[data-kasl-child-privacy-check]');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 권장보다 이른 시행일의 경고와 사유 칸`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/policy-documents');
      await main(page)
        .getByRole('button', { name: '개인정보 처리방침: 새 버전 만들기(지금 버전을 바탕으로)' })
        .click();
      await main(page).getByRole('link', { name: '문서 목록으로' }).click();
      await main(page).getByRole('link', { name: '개인정보 처리방침 버전 3 시행' }).click();
      const today = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date());
      await page.getByRole('textbox', { name: '시행일' }).fill(today);
      await page
        .getByRole('textbox', { name: '권장보다 이르게 시행하는 사유' })
        .scrollIntoViewIfNeeded();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 내부 관리계획 읽기(시행 중인 버전이 없을 때와 있을 때)`, async ({
      page,
    }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/internal-plan');
      // 빈 상태에는 고를 표지가 없어 글로 기다린다
      await page.waitForFunction(() =>
        document
          .querySelector('main')
          ?.textContent.includes('아직 시행 중인 내부 관리계획이 없습니다'),
      );
      await expectNoViolations(page);

      await openForAxe(page, '/internal-plan', { currentPlan: true });
      await present(page, 'main article h2');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 버전 정보와 오픈소스 고지`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/system-info');
      await present(page, 'main dl');
      await expectNoViolations(page);

      await page.getByRole('link', { name: '오픈소스 고지' }).click();
      await present(page, 'main table tbody tr');
      await expectNoViolations(page);

      // 라이선스 원문 탭: 원문을 모두 펼친 모양도 본다
      await page.getByRole('tab', { name: '라이선스 원문' }).click();
      await page.getByRole('button', { name: '표시된 원문 모두 펼치기' }).click();
      await present(page, 'main details[open] pre');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 초안 편집, 미리 보기`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/policy-documents/3', { policies: 'draft' });
      await present(page, '.kasl-editor-content');
      await expectNoViolations(page);

      await page.locator('[data-kasl-policy-tools] button').click();
      await present(page, '.kasl-policy-preview .kasl-fill-in');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 시행 화면(막힘, 확인할 것이 있을 때와 없을 때)과 시행 기록`, async ({
      page,
    }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/policy-documents/3/enforce', { policies: 'draft' });
      await present(page, '[data-kasl-policy-enforce-blocked]');
      await expectNoViolations(page);

      await openForAxe(page, '/policy-documents', { reauthenticated: true });
      await main(page)
        .getByRole('button', { name: '개인정보 처리방침: 새 버전 만들기(지금 버전을 바탕으로)' })
        .click();
      await main(page).getByRole('link', { name: '문서 목록으로' }).click();
      await main(page).getByRole('link', { name: '개인정보 처리방침 버전 3 시행' }).click();
      await present(page, '[data-kasl-policy-questions-to-check]');
      await main(page).getByText('항목별 결과 보기').click();
      await page.getByRole('checkbox', { name: '이 버전에는 중대한 변경이 있습니다' }).check();
      await page.getByRole('checkbox', { name: '승인 기록 남기기' }).check();
      await expectNoViolations(page);
      await page.getByRole('checkbox', { name: '승인 기록 남기기' }).uncheck();
      await confirmPolicy(page);
      await page.getByRole('button', { name: '시행 예약', exact: true }).click();
      await expect(notices(page)).toContainText('예약했습니다.');
      await main(page).getByRole('link', { name: '개인정보 처리방침 버전 3', exact: true }).click();
      await main(page).getByText('시스템이 확인한 것 14개').click();
      await expectNoViolations(page);

      // 도우미가 만든 그대로인 이용약관은 물을 것이 없다
      await openForAxe(page, '/terms-documents/questions', {
        terms: 'needed',
        termsAudience: 'GUESTS',
        policyReady: 'settings',
      });
      await page.getByRole('button', { name: '저장하고 초안 만들기' }).click();
      await main(page).getByRole('link', { name: '문서 목록으로' }).click();
      await main(page).getByRole('link', { name: '이용약관 버전 1 시행' }).click();
      await present(page, '[data-kasl-policy-system-checks]');
      await expect(page.locator('[data-kasl-policy-questions-to-check]')).toHaveCount(0);
      await expectNoViolations(page);
    });

    // 작성할 자리 강조는 네 화면(도우미, 편집기, 미리 보기, 사이트 설정)에 걸친다. 한 테스트로 차례로 검사하면 제한 시간(30초)에
    // 닿을 수 있어(도우미는 질문마다 미리보기가 붙는다) 화면마다 테스트를 나눈다
    for (const more of [false, true]) {
      const label = `${theme} 테마${more ? '(선명하게)' : ''}`;

      /** 선명하게 설정을 고른다(테마는 테스트가 `useTheme`으로 고른다) */
      async function chooseContrast(page: Page): Promise<void> {
        if (more) {
          await page.addInitScript(() => {
            window.localStorage.setItem('kasl-admin-contrast', 'more');
          });
        }
      }

      /** 내부 관리계획 도우미를 연다(한 화면이다) */
      async function openPolicyHelper(page: Page, patch: FakeWorldPatch = {}): Promise<void> {
        await chooseContrast(page);
        await openForAxe(page, '/internal-plan-documents', { reauthenticated: true, ...patch });
        await page
          .locator('[data-kasl-policy-kind="INTERNAL_PLAN"] button')
          .filter({ hasText: '빈 화면' })
          .first()
          .click();
        await present(page, '[data-kasl-policy-tools] a');
        await page.locator('[data-kasl-policy-tools] a').click();
        await present(page, '[data-kasl-policy-question] input[type="radio"]');
      }

      test(`${label}: 작성할 자리 강조 — 초안 작성 도우미`, async ({ page }) => {
        await useTheme(page, theme);
        await openPolicyHelper(page);
        await expectNoViolations(page);
      });

      /** 도우미로 초안을 넣는다. 편집기가 작성할 자리를 칠한다 */
      async function openFilledDraft(page: Page): Promise<void> {
        await openPolicyHelper(page, { policyReady: 'all' });
        await page.locator('main form button[type="submit"]').click();
        await present(page, '.kasl-editor-content .kasl-fill-in');
        await present(page, '[data-kasl-fill-in-bar]');
      }

      test(`${label}: 작성할 자리 강조 — 도우미로 넣은 초안의 편집기`, async ({ page }) => {
        await useTheme(page, theme);
        await openFilledDraft(page);
        await expectNoViolations(page);
      });

      test(`${label}: 작성할 자리 강조 — 도우미로 넣은 초안의 미리 보기`, async ({ page }) => {
        await useTheme(page, theme);
        await openFilledDraft(page);
        // 미리 보기도 편집기와 같은 모양으로 작성할 자리를 칠한다
        await page.locator('[data-kasl-policy-tools] button').click();
        await present(page, '.kasl-policy-preview .kasl-fill-in');
        await expectNoViolations(page);
      });

      test(`${label}: 사이트 설정의 처리방침에 적는 정보`, async ({ page }) => {
        await useTheme(page, theme);
        await chooseContrast(page);
        await openForAxe(page, '/site-settings?tab=privacy#kasl-policy-contacts', {
          reauthenticated: true,
        });
        await present(page, '[data-kasl-policy-contacts] input');
        await expectNoViolations(page);
      });
    }

    test(`${theme} 테마: 초안 작성 도우미와 입력 오류`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/policy-documents/questions?kind=PRIVACY_POLICY');
      await present(page, '[data-kasl-policy-question="invite-basis"] input');
      await page.locator('[data-kasl-policy-question="invite-basis"] input').first().check();
      // 대괄호는 작성할 자리의 표시라 받지 않는다(빈 사유는 오류가 아니다)
      await page.getByRole('textbox', { name: '이렇게 정한 사유' }).fill('[사유]');
      // 수탁자가 있다고 고르면 추가한 항목의 표가 나온다(처리 위탁 단계)
      await page.getByRole('button', { name: '다음 단계' }).click();
      await page.getByRole('button', { name: '다음 단계' }).click();
      await present(page, '[data-kasl-policy-question="trustees"] input[type="radio"]');
      await page
        .locator('[data-kasl-policy-question="trustees"] input[type="radio"]')
        .last()
        .check();
      await present(page, '[data-kasl-policy-question="trustees"] table');
      await page.locator('main form button[type="submit"]').click();
      await present(page, '[data-kasl-policy-question="invite-basis"] [aria-invalid="true"]');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 초안을 만들기 전에 채워야 하는 항목의 목록`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/policy-documents/questions?kind=PRIVACY_POLICY&draft=3', {
        policies: 'draft',
      });
      await present(page, 'main form button[type="submit"]');
      await toLastPolicyStep(page);
      await page.locator('main form button[type="submit"]').click();
      await present(page, '[data-kasl-policy-missing-items] a');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 도우미의 반영하는 방법 고르기, 항목 차이와 전체 차이 확인`, async ({
      page,
    }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/policy-documents/questions?kind=PRIVACY_POLICY&draft=3', {
        policies: 'draft',
        policyReady: 'all',
      });
      const apply = page.getByRole('dialog');
      const openApply = async () => {
        await present(page, 'main form button[type="submit"]');
        await toLastPolicyStep(page);
        await page.locator('main form button[type="submit"]').click();
        await present(page, '[role="dialog"] input[type="radio"]');
      };
      await openApply();
      await apply.getByRole('button', { name: '다음' }).click();
      await present(page, '[role="dialog"] [aria-invalid="true"]');
      await expectNoViolations(page);

      await apply.getByRole('radio').first().check();
      await apply.getByRole('button', { name: '다음' }).click();
      await present(page, '[role="dialog"] [data-kasl-section-diff] tbody tr');
      await expectNoViolations(page);
      await page.keyboard.press('Escape');

      await openApply();
      await apply.getByRole('radio').last().check();
      await apply.getByRole('button', { name: '다음' }).click();
      await present(
        page,
        '[data-kasl-policy-section="처리 목적"] [data-kasl-section-tools] button',
      );
      await expectNoViolations(page);
      await page
        .locator('[data-kasl-policy-section="처리 목적"] [data-kasl-section-tools] button')
        .click();
      await present(page, '[role="alertdialog"] [data-kasl-section-diff] tbody tr');
      await expectNoViolations(page);
    });

    test(`${theme} 테마: 시행 중인 버전(갱신 필요)과 비교표`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/policy-documents/2', { policyFactsChanged: true });
      await present(page, 'main table tbody tr');
      await expectNoViolations(page);

      await page.goto('/policy-documents/2/comparison');
      await present(page, 'main table tbody tr');
      await expectNoViolations(page);
    });
  }

  for (const [path, patch] of [
    ['/redirects', {}],
    ['/site-settings', {}],
    ['/site-settings?tab=copyright', {}],
    ['/site-settings?tab=review', { reviewRetentionYears: 1 }],
    ['/site-settings?tab=ai', { ai: 'on' }],
    ['/policy-documents', {}],
    ['/policy-documents', { childPrivacy: 'check' }],
    ['/policy-documents/2/comparison', {}],
    ['/policy-documents/questions?kind=PRIVACY_POLICY', {}],
    ['/internal-plan-documents', {}],
    ['/internal-plan-documents/questions', {}],
    ['/policy-documents/3', { policies: 'draft' }],
    ['/policy-documents/3/enforce', { policies: 'draft' }],
    ['/policy-documents/3/sections', { policies: 'draft' }],
    ['/internal-plan', { currentPlan: true }],
    ['/system-info/notices', {}],
    ['/system-info/notices?tab=data', {}],
    ['/system-info/notices?tab=texts', {}],
  ] as const) {
    const label = 'childPrivacy' in patch ? `${path} (아동용 안내)` : path;
    test(`좁은 화면(320px) ${label}: 페이지 가로 스크롤이 없고 위반이 없다`, async ({ page }) => {
      await page.setViewportSize({ width: 320, height: 800 });
      await openForAxe(page, path, patch);
      await present(page, 'main h2, main table, main pre, main [data-kasl-policy-section]');

      await noSideScroll(page);
      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px) 오픈소스 고지: 원문을 모두 펼쳐도 긴 주소와 원문이 접혀 가로 스크롤이 없다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/system-info/notices?tab=texts');
    await page.getByRole('button', { name: '표시된 원문 모두 펼치기' }).click();
    await present(page, 'main details[open] pre');

    await noSideScroll(page);
    await expectNoViolations(page);
  });
});
