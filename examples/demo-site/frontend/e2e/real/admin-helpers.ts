import type { Browser, BrowserContext, Page } from '@playwright/test';
import {
  editorArea,
  expect,
  h1,
  latestMail,
  linkIn,
  notices,
  publishPanel,
  reauthenticate,
  savePasskeys,
  statusLine,
  test,
  menuLink,
} from './helpers.ts';
import { chooseOption } from '../select-helpers.ts';

/** 초대해 만든 관리자 한 사람: 자기 브라우저(가상 인증기에 패스키가 있다)와 처음 받은 복구 코드 */
export interface InvitedAdmin {
  username: string;
  email: string;
  displayName: string;
  context: BrowserContext;
  page: Page;
  recoveryCodes: string[];
}

/**
 * 최고관리자(**방금 로그인한** `owner`: 계정 관리가 재인증을 묻는다)가 관리자를 초대하고, 초대받은 사람이 메일의 링크로 패스키를 등록해 로그인한다.
 * 계정·권한을 바꾸는 흐름(복구, 기기 추가, 이메일 변경, 권한 점검, 장기 미사용)은 첫 관리자가 아니라 이렇게 만든 계정으로 본다:
 * 첫 관리자의 패스키가 복구로 무효가 되거나 계정이 중지되면 다른 테스트가 돌 수 없다.
 *
 * @param label 계정 이름에 붙일 짧은 글자(영문 소문자·숫자)
 * @param role 부여할 역할의 이름
 * @param reauthenticated `owner`가 이미 재인증했는지(역할을 먼저 만든 테스트). 그러면 계정 관리가 다시 묻지 않는다
 */
export async function inviteAdmin(
  owner: Page,
  browser: Browser,
  label: string,
  { role = '콘텐츠 담당자', reauthenticated = false } = {},
): Promise<InvitedAdmin> {
  const suffix = `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
  const username = `e2e-${label}-${suffix}`;
  const email = `${username}@example.org`;
  const displayName = `직원 ${label} ${suffix}`;

  await (await menuLink(owner, '계정 관리')).click();
  if (!reauthenticated) await reauthenticate(owner);
  await expect(h1(owner, '계정 관리')).toBeVisible();
  await owner.getByRole('link', { name: '계정 만들기' }).click();
  await expect(h1(owner, '계정 만들기')).toBeVisible();
  await owner.getByLabel('아이디').fill(username);
  await owner.getByRole('textbox', { name: '이름 (필수)', exact: true }).fill(displayName);
  await owner.getByLabel('이메일').fill(email);
  await chooseOption(owner.getByRole('combobox', { name: '역할' }), { label: role });
  await owner.getByLabel('부여 사유').fill('E2E: 계정 흐름 확인');
  await owner.getByRole('button', { name: '계정 만들고 초대 이메일 보내기' }).click();
  await expect(notices(owner)).toContainText(`${email} 주소로 초대 이메일을 보냈습니다.`);

  const mail = await latestMail(email, /초대/);
  const context = await browser.newContext({ locale: 'ko-KR' });
  await context.credentials.install();
  const page = await context.newPage();
  await page.goto(linkIn(mail));
  await expect(h1(page, '패스키 등록')).toBeVisible();
  await page.getByLabel('패스키 이름').fill('처음 기기');
  await page.getByRole('button', { name: '패스키 등록' }).click();
  await expect(page.getByRole('heading', { name: '패스키를 등록했습니다' })).toBeVisible();
  const recoveryCodes = await page
    .getByRole('region', { name: '복구 코드를 지금 보관하세요' })
    .getByRole('listitem')
    .allInnerTexts();
  expect(recoveryCodes).toHaveLength(10);
  await savePasskeys(context, username);

  await page.getByRole('checkbox', { name: '복구 코드를 보관했습니다' }).check();
  await page.getByRole('button', { name: '로그인 화면으로' }).click();
  await page.getByRole('button', { name: '패스키로 로그인' }).click();
  await expect(h1(page, '대시보드')).toBeVisible();
  return { username, email, displayName, context, page, recoveryCodes };
}

/** 행사 안내 편집 화면(새 글, 고치기)에서 저장 버튼과 제목 칸 */
export const saveButton = (page: Page) => page.getByRole('button', { name: '저장', exact: true });
export const postTitle = (page: Page) => page.getByRole('textbox', { name: /^제목/ });

/** 행사 안내의 필수 칸인 시작일과 장소를 채운다(하루 행사). 제목과 본문은 테스트마다 따로 적는다 */
export async function fillEvent(page: Page): Promise<void> {
  await page.getByLabel(/^행사 시작일/).fill('2026-04-08');
  await page.getByRole('textbox', { name: /^행사 장소/ }).fill('대강당');
}

/** 행사 안내를 새로 써서 저장하고(임시 상태의 편집 화면에서 끝난다) 글 번호를 돌려준다 */
export async function writeExamplePost(page: Page, title: string, body: string): Promise<string> {
  await (await menuLink(page, '행사 안내', { exact: true })).click();
  await page.getByRole('link', { name: '새 글' }).click();
  await expect(h1(page, '새 글')).toBeVisible();
  await postTitle(page).fill(title);
  await fillEvent(page);
  await editorArea(page).click();
  await page.keyboard.type(body);
  await saveButton(page).click();
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  const id = /\/example-posts\/(\d+)$/.exec(new URL(page.url()).pathname)?.[1];
  if (id === undefined) throw new Error(`편집 화면이 아닙니다: ${page.url()}`);
  return id;
}

/** 편집 화면의 글을 공개한다 */
export async function publishExamplePost(page: Page): Promise<void> {
  await publishPanel(page).getByRole('button', { name: '공개', exact: true }).click();
  await expect(statusLine(page)).toHaveText(/공개\s*게시 시각/);
}
