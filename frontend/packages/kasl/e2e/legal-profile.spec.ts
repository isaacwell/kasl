import { type Page, expect, test } from '@playwright/test';
import {
  LOCALHOST,
  expectNoViolations,
  h1,
  openForAxe,
  openLoggedIn,
  present,
  useTheme,
  menuLink,
} from './auth-helpers.ts';

/*
 * 운영 주체의 법적 성격 (`/legal-profile`): 답은 사이트의 설정 파일(`kasl.legal`)에만 있고, 이 화면은 보기만 한다.
 * 질문마다 지금 답, "왜 묻나요?", "이 답변으로 변경되는 것"을 보인다(개발 이야기는 두지 않는다). 가짜 서버의
 * 처음 상태: 민간 비영리, 회원 사실이 민감정보가 아님, 손해배상책임 보장은 기준 미만, 정보통신서비스 제공자 아님, 사전조치의무사업자 아님(질문 7).
 * `legal` 패치로 다른 답을 준다(`all-duties`: 질문 2~7이 모두 의무가 있는 쪽의 답).
 */

test.use({ baseURL: LOCALHOST });

const main = (page: Page) => page.getByRole('main');

/** 질문마다 접힌 설명(왜 묻나요?, 이 답변으로 변경되는 것, 판단 기준)을 모두 편다 */
async function openExplains(page: Page) {
  const summaries = main(page).locator('[data-kasl-legal-explain] > summary');
  await expect(summaries).toHaveCount(7);
  for (const summary of await summaries.all()) await summary.click();
}

test.describe('운영 주체의 법적 성격', () => {
  test('메뉴에서 열면 일곱 질문의 지금 답과 왜 묻는지, 바뀌는 것, 지금 적용되는 것이 보이고 고칠 칸은 없다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/');
    await (await menuLink(page, '운영 주체의 법적 성격')).click();

    await expect(h1(page, '운영 주체의 법적 성격')).toBeVisible();
    // 맨 위의 표로 현재 답을 훑어보고, 설명은 질문마다 접혀 있다가 펼친다
    const answers = main(page).getByRole('table', { name: '질문과 현재 답변' });
    await expect(answers.getByRole('row', { name: /^1\. 운영 주체의 종류/ })).toContainText(
      '민간 비영리',
    );
    await expect(main(page).getByRole('heading', { name: '왜 묻나요?' })).toHaveCount(0);
    await openExplains(page);
    await expect(main(page).getByRole('heading', { name: '왜 묻나요?' })).toHaveCount(7);
    await expect(main(page).getByRole('heading', { name: '이 답변으로 변경되는 것' })).toHaveCount(
      7,
    );
    await expect(main(page).getByRole('heading', { name: '개발에 미치는 것' })).toHaveCount(0);
    await expect(main(page).getByRole('region', { name: '1. 운영 주체의 종류' })).toContainText(
      '민간 비영리',
    );
    await expect(main(page)).toContainText(
      '운영 주체의 성격이 변경되었으면 사이트 개발자에게 알려 주세요',
    );
    await expect(
      main(page).getByRole('region', { name: '현재 답변으로 적용되는 것' }),
    ).toContainText('법적 의무가 아닐 수 있지만');
    await expect(main(page).getByRole('radio')).toHaveCount(0);
    await expect(main(page).getByRole('button', { name: /저장/ })).toHaveCount(0);
  });

  test('질문 7은 사전조치의무사업자의 판단 기준과 시작 검사로 지키는 의무, 이 사이트에 없는 의무를 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/legal-profile');
    await openExplains(page);

    const preventive = main(page).getByRole('region', { name: '7. 사전조치의무사업자인가요?' });
    await expect(preventive).toContainText('아니요');
    await expect(preventive).toContainText('전기통신사업법」 제22조의5 ②');
    // 판단 기준: 규모와 관계없는 서비스(1호)와, 서비스 종류·빠지는 서비스·규모(2호)
    const criteria = preventive.getByRole('region', { name: /^판단 기준/ });
    await expect(criteria).toContainText('매출과 이용자 수에 관계없이 "예"입니다');
    await expect(criteria).toContainText('여러 사람과 나누는 서비스');
    await expect(criteria).toContainText('국가·지방자치단체·공공기관의 서비스는 빠집니다');
    await expect(criteria).toContainText('매출이 10억 원 이상');
    await expect(criteria).toContainText('하루 평균 이용자가 10만 명 이상');
    // 앱이 시작할 때 확인하는 의무와 이 사이트에 없는 의무
    await expect(preventive).toContainText('앱이 시작할 때 확인하거나');
    await expect(preventive).toContainText('3년보다 짧아도 불법촬영물등 신고는 3년 동안 보관하고');
    await expect(preventive).toContainText('사전 안내를 비활성화할 수 없습니다');
    await expect(preventive).toContainText('유통방지 계획(같은 기준 제3조)은 이 사이트에 없습니다');
    await expect(
      main(page).getByRole('region', { name: '현재 답변으로 적용되는 것' }),
    ).toContainText(
      '사전조치의무사업자의 의무(불법촬영물등 신고 기록의 3년 보관 등)를 앱이 확인하지 않습니다',
    );
    // 화면 문구에 프레임워크 이름을 쓰지 않는다
    await expect(main(page)).not.toContainText('KASL');
  });

  test('질문 5·6은 사이트가 판정하지 않고 기준·면제·최저가입금액을 보인다', async ({ page }) => {
    await openLoggedIn(page, '/legal-profile');
    await openExplains(page);

    const damage = main(page).getByRole('region', { name: /^5\. 손해배상책임 보장/ });
    await expect(damage).toContainText('기준 미만');
    await expect(damage).toContainText(
      '이 사이트는 매출액과 정보주체 수를 알 수 없어 판정하지 않으니',
    );
    await expect(damage.getByRole('table', { name: /최저가입금액/ })).toBeVisible();
    const ciso = main(page).getByRole('region', { name: /^6\. 정보보호 최고책임자/ });
    await expect(ciso).toContainText('정보통신서비스 제공자 아님');
    await expect(ciso).toContainText(
      '개인정보 처리방침을 공개해야 하는 중기업은 신고 면제가 아닙니다',
    );
    await expect(ciso).toContainText('정보보호 현황과 주요 사항의 이사회 보고');
    await expect(ciso).toContainText('정보보호위원회를 설치·운영해야 합니다');
    await expect(
      ciso.getByRole('region', { name: '중기업과 개인정보 처리방침(원문)' }),
    ).toContainText('개인정보 처리방침을 공개해야 하는 개인정보처리자');
    // 법령 원문은 접혀 있고, 원문을 어떻게 읽는지는 늘 보인다
    const policy = ciso.getByRole('region', { name: '중기업과 개인정보 처리방침(원문)' });
    const act30 = policy.getByText('개인정보 보호법 제30조(개인정보 처리방침의 수립 및 공개)');
    await expect(act30).toBeHidden();
    await expect(
      policy.getByText(
        /중기업은 정보통신망법 시행령 제36조의7 ① 1호 다목 3\)에 해당해 신고 면제가 아닙니다/,
      ),
    ).toBeVisible();
    await policy.getByText('법령 원문 보기').click();
    await expect(act30).toBeVisible();
    // 소기업·중기업 판단 방법은 접혀 있다가 펼치면 업종별 표가 보인다
    const smeTable = ciso.getByRole('table', { name: /주된 업종별 평균매출액등 기준/ });
    await expect(smeTable).toBeHidden();
    await ciso.getByText(/^소기업·중기업인지 판단하는 방법/).click();
    await expect(smeTable).toBeVisible();
    await expect(smeTable.getByRole('row', { name: /정보통신업 \(J\)/ })).toContainText('50억원');
    await expect(
      main(page).getByRole('region', { name: '현재 답변으로 적용되는 것' }),
    ).toContainText('정보보호 최고책임자의 지정·신고를 안내하지 않습니다');
  });

  test('대상인 의무를 했는지 의무마다 따로 기록하고, 아직이면 대상이 아닐 때 할 일을 안내한다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/legal-profile', { legal: 'all-duties' });
    const damage = page.locator('[data-kasl-scale-duty="damageGuarantee"]');
    const ciso = page.locator('[data-kasl-scale-duty="ciso"]');
    await expect(damage).toContainText('보관 중인 기록이 없습니다.');
    await expect(damage.getByRole('radio', { checked: true })).toHaveCount(0);

    await damage.getByRole('button', { name: '손해배상책임 보장 기록 저장' }).click();
    await expect(damage.getByRole('radio').first()).toBeFocused();
    await expect(damage.getByRole('radiogroup')).toHaveAccessibleDescription(
      /손해배상책임 보장을 했는지 선택해 주세요/,
    );
    await damage.getByRole('radio', { name: '조치했음' }).check();
    await damage.getByRole('button', { name: '손해배상책임 보장 기록 저장' }).click();
    await expect(damage.locator('[data-kasl-scale-duty-last]')).toContainText('"조치했음"');

    await ciso.getByRole('radio', { name: '아직 하지 않음' }).check();
    await expect(ciso).toContainText('대상이 아니라고 판단했다면');
    await expect(ciso.getByRole('link', { name: /emsit\.go\.kr/ })).toBeVisible();
    await expectNoViolations(page);
    // 다른 의무의 답은 저장하지 않는다
    await expect(ciso.locator('[data-kasl-scale-duty-last]')).toContainText(
      '보관 중인 기록이 없습니다.',
    );
  });

  test('질문 4는 부가통신사업자인지 고르는 기준과, 법령에 분명한 기준이 없는 경우를 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/legal-profile', { legal: 'all-duties' });
    await openExplains(page);

    const telecom = main(page).getByRole('region', { name: '4. 부가통신사업자인가요?' });
    await expect(telecom.getByRole('definition')).toHaveText('예');
    const criteria = telecom.getByRole('region', { name: /^판단 기준/ });
    await expect(criteria).toContainText('자본금이 1억원 이하면 신고한 것으로 봅니다');
    await expect(criteria).toContainText('법령에 분명한 기준이 없습니다');
    await expect(main(page)).not.toContainText('모름');
  });

  test('질문 1은 공공기관·학교가 지원 대상이 아닌 이유와 그 답으로는 사이트가 시작하지 않는다는 것을 보인다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/legal-profile');

    const question = main(page).getByRole('region', { name: '1. 운영 주체의 종류' });
    await expect(question).toContainText('공공기관과 학교는 지원 대상이 아닙니다');
    await expect(question).toContainText(
      '공공기관·학교: 지원 대상이 아니어서 이 답변으로는 사이트가 시작하지 않습니다.',
    );
    await expect(question).toContainText(
      '「공공기록물 관리에 관한 법률 시행령」 제3조(공공기관의 범위)',
    );
  });
});

test.describe('axe 접근성 검사 (위반 0건): 운영 주체의 법적 성격', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 질문과 예시 표, 판단 기준`, async ({ page }) => {
      await useTheme(page, theme);
      await openForAxe(page, '/legal-profile', { legal: 'all-duties' });
      await present(page, 'main table');
      // 접힌 설명 속의 표(판단 예시 등)도 검사한다
      await openExplains(page);

      await expectNoViolations(page);
    });
  }

  test('좁은 화면(320px): 페이지 가로 스크롤이 없고 위반이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openForAxe(page, '/legal-profile');
    await present(page, 'main table');

    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      ),
    ).toBeLessThanOrEqual(0);
    await expectNoViolations(page);
  });
});
