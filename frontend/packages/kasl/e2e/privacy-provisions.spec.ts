import { type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  expectNoViolations,
  openForAxe,
  openLoggedIn,
  present,
  useTheme,
  menuLink,
} from './auth-helpers.ts';
import { pickFrom } from './picker-helpers.ts';

/*
 * 제공 기록·대장(`/privacy-provisions`).
 * 가짜 서버의 처음 상태(`styleguide/fake-privacy-provisions.ts`): 2호로 제공한 1번(회원 한 명), 10호로 이용한 2번(사이트 기록 밖의 사람),
 * 보류 1번에서 넘긴 3번(영장), 정기 제공 두 회차 4번·5번(회원 묶음, 4번에는 그 뒤 파기된 사람이 하나 있다),
 * 제공받는 자 목록 1번의 회차 6번. 목록에는 회원 동의 1번(회차마다), 법령상 의무 2번(계속), 끝난 3번이 있다.
 * 공공기관만 쓸 수 있는 근거(제5~9호)는 공공기관을 지원하지 않으므로 선택지에 없다.
 */

test.use({ baseURL: LOCALHOST });

const main = (page: Page) => page.getByRole('main');
const notices = (page: Page) => page.getByRole('region', { name: '알림', exact: true });

test.describe('제공 기록·대장', () => {
  test('대장이 왜 필요한지 보이고, 공공기관만 쓰는 근거는 목록에 없고 이유가 읽힌다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/privacy-provisions', { reauthenticated: true });
    await expect(
      page.getByRole('heading', { level: 1, name: '제공 기록·대장', exact: true }),
    ).toBeVisible();
    await expect(
      main(page).getByText(
        /정보주체가 열람을 요구하면 그 사람에게 제3자 제공 현황을 알려야 합니다/,
      ),
    ).toBeVisible();
    await expect(main(page).getByRole('row').filter({ hasText: '제공 기록 2번' })).toBeVisible();
    await expect(main(page).getByText(/게재/)).toHaveCount(0);

    await openLoggedIn(page, '/privacy-provisions/new', { reauthenticated: true });
    await main(page).getByRole('radio', { name: '그 밖의 목적 외 이용·제공' }).check();
    const basis = main(page).getByRole('radiogroup', { name: /법적 근거/ });
    await expect(basis.getByRole('radio')).toHaveCount(4);
    await expect(basis.getByRole('radio', { name: /제[5-9]호/ })).toHaveCount(0);
    await expect(basis).toHaveAccessibleDescription(
      /제5호부터 제9호까지는 공공기관에만 적용되어 목록에 없습니다/,
    );
    // 키보드로 한 칸씩 가면 건너뛰는 번호 없이 다음 근거가 선택된다
    await basis.getByRole('radio', { name: /제3호\(급박한/ }).check();
    await page.keyboard.press('ArrowDown');
    await expect(basis.getByRole('radio', { name: /제10호\(공중위생/ })).toBeChecked();

    // 요청서가 7호를 들고 온 임의제출이면 쓸 수 없다는 것과 할 일을 함께 알린다
    await main(page).getByRole('radio', { name: '수사기관의 요청' }).check();
    await main(page).getByRole('radio', { name: '임의제출' }).check();
    await expect(main(page).locator('[data-kasl-provision-voluntary]')).toContainText(
      '요청서가 7호를 들었더라도',
    );
  });

  test('근거별 필수 입력을 채워 새 기록을 적으면 상세로 간다', async ({ page }) => {
    await openLoggedIn(page, '/privacy-provisions/new', { reauthenticated: true });
    const form = main(page);

    // 무엇을 적는지는 기본값 없이 고른다
    await form.getByRole('button', { name: '대장에 기록' }).click();
    const entry = form.getByRole('radiogroup', { name: /무엇을 기록하나요/ });
    await expect(entry).toHaveAttribute('aria-invalid', 'true');
    await expect(entry.getByRole('radio').first()).toBeFocused();
    await entry.getByRole('radio', { name: '수사기관의 요청' }).check();
    await form.getByRole('button', { name: '대장에 기록' }).click();
    await expect(form.getByText('이용한 부서나 제공받는 기관을 입력해 주세요.')).toBeVisible();

    await form.getByRole('radio', { name: '제3자 제공' }).check();
    await form.getByRole('radio', { name: '임의제출' }).check();
    await expect(form.getByText('임의제출은 근거가 있어야 제공할 수 있습니다')).toBeVisible();
    await form.getByRole('radio', { name: '제공(이용)함' }).check();
    await form.getByRole('textbox', { name: /이용 부서·제공받는 기관/ }).fill('시험경찰서 수사과');
    await form.getByRole('textbox', { name: /^목적/ }).fill('사기 사건 수사');
    await form.getByRole('radio', { name: /제2호\(다른 법률의 특별한 규정\)/ }).check();
    await form.getByRole('textbox', { name: /근거 조문/ }).fill('통신비밀보호법 제13조');
    await form.getByRole('textbox', { name: /항목과 범위/ }).fill('글 3건');
    await form.getByLabel(/제공\(이용\)한 날/).fill('2026-11-20');
    await form
      .getByRole('textbox', { name: /제한·안전 조치/ })
      .fill('수사 목적 외 이용 금지를 문서로 요청');
    await form.getByRole('radio', { name: '표시' }).check();
    await form.getByRole('textbox', { name: /선택한 사유/ }).fill('비밀유지 요청이 없음');
    await form.getByRole('button', { name: '대장에 기록' }).click();
    await expect(form.getByText('대상 정보주체를 하나 이상 추가해 주세요.')).toBeVisible();
    await expect(form.getByRole('button', { name: '대상 정보주체 추가' })).toBeFocused();

    // 대상 정보주체: 고른 사람 구역 하나
    await page.keyboard.press('Enter');
    const scope = form.getByRole('group', { name: '대상 정보주체 1', exact: true });
    await scope.getByRole('radio', { name: /^선택한 사람/ }).check();
    await scope.getByRole('combobox', { name: /^정보주체 종류/ }).click();
    await page.getByRole('option', { name: '회원', exact: true }).click();
    await pickFrom(page, scope, '회원 찾기', 'park.stop', '박정지');
    await form.getByRole('button', { name: '대장에 기록' }).click();

    await expect(
      page.getByRole('heading', { level: 1, name: '제공 기록 7번', exact: true }),
    ).toBeVisible();
    await expect(notices(page)).toContainText('제공 기록 7번을 대장에 기록했습니다.');
    const saved = main(page).getByRole('region', { name: '대상 정보주체 1: 선택한 사람' });
    await expect(saved.locator('[data-kasl-data-subject-name]')).toHaveText(
      /^박정지 \(회원 \d+번\)$/,
    );
  });

  test('거절한 임의제출 요청은 법적 근거 없이 적고, 목록에 "해당 없음"으로 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/privacy-provisions/new', { reauthenticated: true });
    const form = main(page);
    await form.getByRole('radio', { name: '수사기관의 요청' }).check();
    await form.getByRole('radio', { name: '제3자 제공' }).check();
    await form.getByRole('radio', { name: '임의제출' }).check();
    await form.getByRole('radio', { name: '거절함' }).check();
    await expect(form.getByRole('radiogroup', { name: /법적 근거/ })).toHaveCount(0);
    await expect(form.getByText(/제공하지 않았으므로 법적 근거를 선택하지 않습니다/)).toBeVisible();
    await form.getByRole('textbox', { name: /이용 부서·제공받는 기관/ }).fill('시험경찰서 수사과');
    await form.getByRole('textbox', { name: /^목적/ }).fill('사기 사건 수사');
    await form.getByRole('textbox', { name: /항목과 범위/ }).fill('글 3건');
    await form.getByRole('button', { name: '대상 정보주체 추가' }).click();
    const scope = form.getByRole('group', { name: '대상 정보주체 1', exact: true });
    await scope.getByRole('radio', { name: '사이트 기록 밖의 사람' }).check();
    await scope.getByRole('textbox', { name: /누구인지/ }).fill('현장 참가자');
    await scope.getByRole('textbox', { name: /원본 명단이 있는 곳/ }).fill('총무팀 문서함');
    await form.getByRole('button', { name: '대장에 기록' }).click();
    await expect(
      page.getByRole('heading', { level: 1, name: '제공 기록 7번', exact: true }),
    ).toBeVisible();

    await (await menuLink(page, '제공 기록·대장')).click();
    await expect(
      main(page)
        .getByRole('row')
        .filter({ hasText: '제공 기록 7번' })
        .getByText('해당 없음(제공하지 않음)'),
    ).toBeVisible();
  });

  test('묶음 구역은 키보드만으로 인원을 미리 보고 확인해야 기록한다', async ({ page }) => {
    await openLoggedIn(page, '/privacy-provisions/new', { reauthenticated: true });
    const form = main(page);
    await form.getByRole('radio', { name: '그 밖의 목적 외 이용·제공' }).check();
    await form.getByRole('radio', { name: '목적 외 이용', exact: true }).check();
    await form.getByRole('radio', { name: '제공(이용)함' }).check();
    await form.getByRole('textbox', { name: /이용 부서·제공받는 기관/ }).fill('시험시 보건소');
    await form.getByRole('textbox', { name: /^목적/ }).fill('감염병 역학조사');
    await form.getByRole('radio', { name: /제10호/ }).check();
    await form.getByRole('textbox', { name: /항목과 범위/ }).fill('연락처');
    await form.getByLabel(/제공\(이용\)한 날/).fill('2026-11-20');
    await form.getByRole('textbox', { name: /제한·안전 조치/ }).fill('역학조사 목적 외 이용 금지');
    await form.getByRole('radio', { name: '표시' }).check();
    await form.getByRole('textbox', { name: /선택한 사유/ }).fill('공중위생을 위한 이용');

    await form.getByRole('button', { name: '대상 정보주체 추가' }).focus();
    await page.keyboard.press('Enter');
    const scope = form.getByRole('group', { name: '대상 정보주체 1', exact: true });
    const method = scope.getByRole('radiogroup', { name: /선택하는 방법/ });
    await expect(method.getByRole('radio', { checked: true })).toHaveCount(0);
    await method.getByRole('radio', { name: /^선택한 사람/ }).focus();
    await page.keyboard.press('ArrowDown');
    await expect(method.getByRole('radio', { name: /^묶음/ })).toBeChecked();
    await scope.getByRole('combobox', { name: /^정보주체 종류/ }).click();
    await page.getByRole('option', { name: '회원', exact: true }).click();
    const asOf = scope.getByLabel(/^명단 기준일/).and(page.locator('input'));
    await asOf.fill('2026-11-20');
    await form.getByRole('button', { name: '대장에 기록' }).click();
    await expect(
      scope.getByText('인원을 미리 보고, 그 인원의 정보를 제공했는지 확인해 주세요.'),
    ).toBeVisible();

    // 아직 미리 보지 않았으니 초점은 그 구역의 [인원 미리 보기]로 간다(초점은 다음 그리기에 옮긴다)
    await expect(scope.getByRole('button', { name: '인원 미리 보기' })).toBeFocused();
    await page.keyboard.press('Enter');
    const confirm = scope.getByRole('checkbox', { name: /정보를 제공했습니다/ });
    await confirm.focus();
    await page.keyboard.press('Space');
    await expect(confirm).toBeChecked();
    await form.getByRole('button', { name: '대장에 기록' }).click();

    await expect(
      page.getByRole('heading', { level: 1, name: '제공 기록 7번', exact: true }),
    ).toBeVisible();
    await expect(
      main(page)
        .getByRole('region', { name: '대상 정보주체 1: 묶음' })
        .getByText(/^등록 당시 \d+명/),
    ).toBeVisible();
  });

  test('정기 제공: 회차 목록에서 다음 회차를 이어 적고, 파기된 사람은 지금 인원에서 빠진다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/privacy-provisions/4', { reauthenticated: true });
    await expect(
      page.getByRole('heading', { level: 1, name: '제공 기록 4번', exact: true }),
    ).toBeVisible();
    const scopes = main(page).getByRole('region', { name: '대상 정보주체' });
    await expect(scopes.getByText('등록 당시 2명 · 지금 1명(파기 1명)')).toBeVisible();
    const series = main(page).getByRole('list', { name: '이 제공의 회차' });
    await expect(series.getByRole('listitem')).toHaveCount(2);

    await main(page).getByRole('link', { name: '이 기록으로 다음 회차 기록' }).click();
    await expect(
      page.getByRole('heading', { level: 1, name: '제공 기록 등록', exact: true }),
    ).toBeVisible();
    const form = main(page);
    await expect(form.getByRole('textbox', { name: /이용 부서·제공받는 기관/ })).toHaveValue(
      '시험시 체육회',
    );
    await form.getByLabel(/제공\(이용\)한 날/).fill('2026-11-25');
    const scope = form.getByRole('group', { name: '대상 정보주체 1', exact: true });
    await scope
      .getByLabel(/^명단 기준일/)
      .and(page.locator('input'))
      .fill('2026-11-25');
    await scope.getByRole('button', { name: '인원 미리 보기' }).click();
    await scope.getByRole('checkbox', { name: /정보를 제공했습니다/ }).check();
    await form.getByRole('button', { name: '대장에 기록' }).click();

    await expect(
      page.getByRole('heading', { level: 1, name: '제공 기록 7번', exact: true }),
    ).toBeVisible();
    await expect(
      main(page).getByRole('list', { name: '이 제공의 회차' }).getByRole('listitem'),
    ).toHaveCount(3);
  });
});

test.describe('제공받는 자 목록', () => {
  test('목록에 등록하고 대장 적기에서 그 항목의 회차로 적는다', async ({ page }) => {
    await openLoggedIn(page, '/privacy-provisions', { reauthenticated: true });
    const tabs = page.getByRole('navigation', { name: '제공 대장의 화면' });
    await tabs.getByRole('link', { name: '제공받는 자 목록' }).click();
    await expect(
      page.getByRole('heading', { level: 1, name: '제공받는 자 목록', exact: true }),
    ).toBeVisible();
    await expect(tabs.getByRole('link', { name: '제공받는 자 목록' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    await expect(main(page).getByRole('link', { name: '시험시 자원봉사센터' })).toBeVisible();

    await main(page).getByRole('link', { name: '제공받는 자 등록' }).click();
    await expect(
      page.getByRole('heading', { level: 1, name: '제공받는 자 등록', exact: true }),
    ).toBeVisible();
    const form = main(page);
    // 근거는 기본값이 없고, 위탁 확인이 먼저다
    const article = form.getByRole('radiogroup', { name: /제공의 근거/ });
    await expect(article.getByRole('radio', { checked: true })).toHaveCount(0);
    await form.getByRole('button', { name: '등록', exact: true }).click();
    await expect(
      form.getByRole('checkbox', { name: /받는 곳이 수탁자가 아니라 제3자임을 확인했습니다/ }),
    ).toBeFocused();
    await page.keyboard.press('Space');

    await form.getByRole('textbox', { name: /^제공받는 자(?!의)/ }).fill('시험시 체육회');
    await form.getByRole('textbox', { name: /제공받는 자의 이용 목적/ }).fill('생활체육 실적 보고');
    await form.getByRole('textbox', { name: /제공하는 항목/ }).fill('이름, 참여 종목');
    await article.getByRole('radio', { name: /제17조 제1항 제2호/ }).check();
    const items = form.getByRole('radiogroup', { name: /처음 그 정보를 모은 근거/ });
    await expect(items.getByRole('radio', { name: /제4호\(계약/ })).toBeDisabled();
    await items.getByRole('radio', { name: /제2호\(법률의 특별한 규정/ }).check();
    await form.getByRole('textbox', { name: /근거 조문/ }).fill('국민체육진흥법');
    await form.getByRole('textbox', { name: /이 근거를 선택한 사유/ }).fill('법령상 보고 의무');
    await form
      .getByRole('radiogroup', { name: /개인정보가 제공되는 사람의 종류/ })
      .getByRole('radio', { name: '회원', exact: true })
      .check();
    await form.getByRole('radio', { name: '회차마다 제공' }).check();
    await form
      .getByRole('textbox', { name: /제공 방식을 선택한 사유/ })
      .fill('해마다 한 번 보낸다');
    await form.getByRole('radio', { name: '국외로 제공하지 않음' }).check();
    await form.getByRole('radio', { name: '표시' }).check();
    await form.getByLabel(/제공 시작일/).fill('2026-11-01');
    await form.getByRole('button', { name: '등록', exact: true }).click();

    await expect(
      page.getByRole('heading', { level: 1, name: '시험시 체육회', exact: true }),
    ).toBeVisible();
    await expect(main(page).getByText('개인정보 처리방침에 반영해야 합니다')).toBeVisible();
    await expect(
      main(page).getByRole('link', { name: '개인정보 처리방침 초안 작성 도우미로' }),
    ).toBeVisible();

    // 대장 적기: 목록 항목을 고르면 받는 자·목적·근거가 읽기 전용으로 보인다(가짜 서버의 상태를 잃지 않게 화면 안에서 옮겨 간다)
    await (await menuLink(page, '제공 기록·대장')).click();
    await main(page).getByRole('link', { name: '제공 기록 등록' }).click();
    await expect(
      page.getByRole('heading', { level: 1, name: '제공 기록 등록', exact: true }),
    ).toBeVisible();
    const round = main(page);
    await round.getByRole('radio', { name: '제공받는 자 목록의 제공' }).check();
    await round.getByRole('combobox', { name: /제공받는 자 목록의 항목/ }).click();
    await page.getByRole('option', { name: '시험시 체육회: 생활체육 실적 보고' }).click();
    await expect(round.getByText('목록에 기재된 내용(버전 1)')).toBeVisible();
    await expect(round.getByRole('textbox', { name: /이용 부서·제공받는 기관/ })).toHaveCount(0);
    await round.getByLabel(/제공\(이용\)한 날/).fill('2026-11-20');
    await round.getByRole('button', { name: '대상 정보주체 추가' }).click();
    const scope = round.getByRole('group', { name: '대상 정보주체 1', exact: true });
    // 항목의 대상 종류(회원)만 고를 수 있다
    await expect(round.getByText('이 항목은 회원에게만 제공합니다.')).toBeVisible();
    await scope.getByRole('radio', { name: /^선택한 사람/ }).check();
    await pickFrom(page, scope, '회원 찾기', 'park.stop', '박정지');
    await round.getByRole('button', { name: '대장에 기록' }).click();

    await expect(
      page.getByRole('heading', { level: 1, name: '제공 기록 7번', exact: true }),
    ).toBeVisible();
    await expect(main(page).getByText('목록에서 가져온 내용(버전 1)')).toBeVisible();
    await expect(
      main(page).getByRole('link', { name: '제공받는 자 목록의 항목 보기' }),
    ).toHaveAttribute('href', /\/privacy-provisions\/recipients\/4$/);
  });
});

test.describe('axe 접근성 검사 (위반 0건): 제공 기록·대장', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 대장 목록`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/privacy-provisions', { reauthenticated: true });
      await present(page, 'main table');

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 새 기록의 입력 오류와 임의제출 경고`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/privacy-provisions/new', { reauthenticated: true });
      await present(page, 'main form');
      await main(page).getByRole('radio', { name: '수사기관의 요청' }).check();
      await main(page).getByRole('radio', { name: '임의제출' }).check();
      await main(page).getByRole('radio', { name: '제공(이용)함' }).check();
      await main(page).getByRole('button', { name: '대장에 기록' }).click();
      await present(page, 'main [aria-invalid="true"]');

      await expectNoViolations(page);
    });
  }

  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 제공받는 자 목록과 등록의 입력 오류`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/privacy-provisions/recipients', { reauthenticated: true });
      await present(page, 'main table');
      await expectNoViolations(page);

      await openForAxe(page, '/privacy-provisions/recipients/new', { reauthenticated: true });
      await present(page, 'main form');
      await main(page)
        .getByRole('radio', { name: /제17조 제4항/ })
        .check();
      await main(page).getByRole('radio', { name: '계속 제공' }).check();
      await main(page).getByRole('button', { name: '등록', exact: true }).click();
      await present(page, 'main [aria-invalid="true"]');
      await expectNoViolations(page);
    });
  }

  test('제공받는 자 상세와 끝내기 대화상자, 끝난 항목', async ({ page }) => {
    await openForAxe(page, '/privacy-provisions/recipients/1', { reauthenticated: true });
    await expect(main(page).getByRole('region', { name: '등록한 내용' })).toBeVisible();
    await expectNoViolations(page);
    await main(page).getByRole('button', { name: '이 항목 끝내기' }).click();
    await present(page, '[role="dialog"]');
    await expectNoViolations(page);

    await openForAxe(page, '/privacy-provisions/recipients/3', { reauthenticated: true });
    await expect(main(page).getByText('끝난 항목입니다')).toBeVisible();
    await expectNoViolations(page);
  });

  test('좁은 화면(320px): 제공받는 자 등록과 회차 적기에 가로 스크롤이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    const noScroll = async () => {
      expect(
        await page.evaluate(
          () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
        ),
      ).toBeLessThanOrEqual(0);
    };
    await openForAxe(page, '/privacy-provisions/recipients/new', { reauthenticated: true });
    await present(page, 'main form');
    await main(page)
      .getByRole('radio', { name: /제17조 제1항 제1호/ })
      .check();
    await noScroll();
    await expectNoViolations(page);

    await openForAxe(page, '/privacy-provisions/new', { reauthenticated: true });
    await present(page, 'main form');
    await main(page).getByRole('radio', { name: '제공받는 자 목록의 제공' }).check();
    await main(page)
      .getByRole('combobox', { name: /제공받는 자 목록의 항목/ })
      .click();
    await page.getByRole('option', { name: /^데모손해보험/ }).click();
    await present(page, '[data-kasl-provision-recipient-summary]');
    await noScroll();
    await expectNoViolations(page);
  });

  for (const [name, path] of [
    ['제공 기록 수정', '/privacy-provisions/4/edit'],
    ['제공받는 자 수정', '/privacy-provisions/recipients/1/edit'],
  ] as const) {
    test(`${name} 화면은 320px에서도 가로 스크롤이 없고 위반이 없다`, async ({ page }) => {
      await page.setViewportSize({ width: 320, height: 800 });
      await openForAxe(page, path, { reauthenticated: true });
      await present(page, 'main form');
      expect(
        await page.evaluate(
          () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
        ),
      ).toBeLessThanOrEqual(0);
      await expectNoViolations(page);
    });
  }

  test('상세: 대상 정보주체와 회차, 명단 다시 만들기 대화상자', async ({ page }) => {
    await openForAxe(page, '/privacy-provisions/4', { reauthenticated: true });
    await present(page, '[data-kasl-provision-scope]');
    await expectNoViolations(page);
    await main(page).getByRole('button', { name: '대상 정보주체 1의 명단 다시 만들기' }).click();
    await present(page, '[role="dialog"]');
    await expectNoViolations(page);
  });

  test('좁은 화면(320px): 상세에 가로 스크롤이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/privacy-provisions/4', { reauthenticated: true });
    await present(page, '[data-kasl-provision-scope]');
    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      ),
    ).toBeLessThanOrEqual(0);
    await expectNoViolations(page);
  });

  test('좁은 화면(320px): 새 기록 화면에 가로 스크롤이 없고 위반이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/privacy-provisions/new', { reauthenticated: true });
    await present(page, 'main form');
    await main(page).getByRole('radio', { name: '그 밖의 목적 외 이용·제공' }).check();
    await main(page).getByRole('button', { name: '대상 정보주체 추가' }).click();
    await main(page)
      .getByRole('group', { name: '대상 정보주체 1', exact: true })
      .getByRole('radio', { name: /^사이트 기록 밖의 사람/ })
      .check();

    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      ),
    ).toBeLessThanOrEqual(0);
    await expectNoViolations(page);
  });
});
