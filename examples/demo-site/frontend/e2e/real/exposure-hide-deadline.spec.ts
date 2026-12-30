import { fillEvent } from './admin-helpers.ts';
import type { Page } from '@playwright/test';
import { chooseOption } from '../select-helpers.ts';
import {
  ADMIN,
  SAVED_AT,
  actionStatus,
  editorArea,
  expect,
  h1,
  loginAsAdmin,
  main,
  menuLink,
  notices,
  publishPanel,
  statusLine,
  test,
  unique,
} from './helpers.ts';

/*
 * 숨긴 글의 처리 기한을 실제 서버로 본다: 관리자가 경고를 보고도 그대로 올려 공개한 글을 노출 점검에서 숨기면 30일의 기한이 시작되고,
 * [처리 정하기]에서 "수정한 뒤 공개"를 골라 그 글의 관리 화면에서 개인정보를 고치고 공개하면 점검 목록에서 바로 빠진다.
 * 만든 글은 끝에 휴지통으로 옮긴다. 기한이 다가오거나 지난 뒤의 동작은 시계를 옮길 수 있는 백엔드 테스트(`ExposuresTest`)가 본다.
 */

/** 형식만 맞춰 지어낸 주민등록번호 */
const RESIDENT = '900101-1234560';

const findings = (page: Page) => main(page).getByRole('table', { name: '개인정보 노출 점검 결과' });

/** 점검 화면을 열고 처리 상태로 거른다 */
async function openFindings(page: Page, status: string): Promise<void> {
  await (await menuLink(page, '개인정보 노출 점검')).click();
  await expect(h1(page, '개인정보 노출 점검')).toBeVisible();
  await chooseOption(main(page).getByRole('combobox', { name: '처리 상태' }), { label: status });
  await main(page)
    .getByRole('search', { name: '개인정보 노출 점검 검색 조건' })
    .getByRole('button', { name: '적용' })
    .click();
}

async function rowAction(page: Page, title: string, action: string): Promise<void> {
  await findings(page)
    .getByRole('button', { name: `${title} 관리` })
    .click();
  await page.getByRole('menuitem', { name: action, exact: true }).click();
}

test('숨긴 글은 30일의 처리 기한이 보이고, 수정한 뒤 공개하면 점검 목록에서 바로 빠진다', async ({
  page,
  signedIn,
}) => {
  await loginAsAdmin(page, signedIn);

  // 경고를 보고도 그대로 올려 공개한 글
  const title = unique('노출 점검 숨김 글');
  await page.goto(`${ADMIN}/example-posts/new`);
  await expect(editorArea(page)).toBeVisible();
  await page.getByRole('textbox', { name: /^제목/ }).fill(title);
  await fillEvent(page);
  await editorArea(page).click();
  await page.keyboard.type(`신청자 번호 ${RESIDENT}`);
  await page.getByRole('button', { name: '저장', exact: true }).click();
  const warning = page.getByRole('alertdialog', { name: '개인정보가 들어 있는 것 같습니다' });
  await warning.getByRole('button', { name: '그대로 저장' }).click();
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  // 숨길 수 있는 것은 공개 중인 글이다
  await publishPanel(page).getByRole('button', { name: '공개', exact: true }).click();
  await expect(notices(page)).toContainText('공개했습니다. 방문자에게 표시됩니다.');
  const editPath = new URL(page.url()).pathname;

  // 노출 점검에서 숨긴다: 숨길 때부터 기한이 있음을 알린다
  await openFindings(page, '처리 전');
  await rowAction(page, title, '숨김');
  const hide = page.getByRole('alertdialog', { name: '숨김' });
  await expect(hide).toContainText('숨긴 때부터 30일 안에');
  await hide.getByRole('button', { name: '숨김' }).click();
  // 조사는 제목의 끝 글자에 따라 풀리고, 읽는 법을 모르는 로마자로 끝나면 "을(를)"로 남는다
  await expect(
    actionStatus(page, new RegExp(`"${title}"(?:을|를|을\\(를\\)) 숨겼습니다\\.`)),
  ).toBeVisible();

  await openFindings(page, '숨김');
  await expect(findings(page).getByRole('row', { name: new RegExp(title) })).toContainText(
    '남은 날 30일',
  );

  // 수정한 뒤 공개: 그 글의 관리 화면으로 간다
  await rowAction(page, title, '처리 정하기');
  const decide = page.getByRole('dialog', { name: '숨긴 글의 처리 정하기' });
  await expect(decide.getByRole('radio', { checked: true })).toHaveCount(0);
  await decide.getByRole('radio', { name: '수정한 뒤 공개' }).check();
  await decide.getByRole('button', { name: '선택한 대로 진행' }).click();
  await expect(page).toHaveURL(new RegExp(`${editPath}$`));
  await expect(editorArea(page)).toContainText(RESIDENT);
  await editorArea(page).fill('신청자 번호는 지웠습니다');
  await page.getByRole('button', { name: '저장', exact: true }).click();
  await expect(actionStatus(page, SAVED_AT)).toBeVisible();
  // 숨긴 글의 공개 버튼은 "다시 공개"다. 처음 공개할 때의 알림과 헷갈리지 않게 공개 상태로 확인한다
  await publishPanel(page).getByRole('button', { name: '다시 공개', exact: true }).click();
  await expect(statusLine(page)).toHaveText(/공개\s*게시 시각/);

  // 밤마다의 점검을 기다리지 않고 목록에서 빠졌다
  const left = await page.request.get('/api/admin/exposure/findings?size=100');
  expect(left.status()).toBe(200);
  const labels = ((await left.json()) as { items: { label: string | null }[] }).items.map(
    (item) => item.label,
  );
  expect(labels).not.toContain(title);

  // 만든 글을 휴지통으로 옮긴다
  await page.getByRole('button', { name: '휴지통으로' }).click();
  await page
    .getByRole('alertdialog', { name: '휴지통으로 이동' })
    .getByRole('button', { name: '휴지통으로 이동' })
    .click();
  await expect(notices(page)).toContainText('휴지통으로 옮겼습니다.');
});
