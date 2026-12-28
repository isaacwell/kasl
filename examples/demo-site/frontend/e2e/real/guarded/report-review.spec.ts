import type { Browser, Page } from '@playwright/test';
import {
  OUTBOX_WAIT,
  actionStatus,
  expect,
  h1,
  latestMail,
  loginAsAdmin,
  openTab,
  main,
  menuLink,
  reauthDialog,
  reauthenticate,
  test,
} from '../helpers.ts';
import { memberLogin, memberName, result, submitSignUp } from '../member-helpers.ts';
import { chooseOption } from '../../select-helpers.ts';

/*
 * 불법촬영물 신고의 심의 요청 (`kasl.legal.telecom-business=yes`, 셋째 구성): 심의 요청은 부가통신사업자만 한다.
 * 데모의 기본 답은 "아니요"라 그때의 흐름(직접 확인해 처리)은 기본 구성에서 본다(`member-more.spec.ts`).
 * 이 구성은 가입을 관리자가 승인하므로, 글쓴이와 신고인을 승인해 로그인시킨다.
 */

const stampOf = () => `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;

/** 가입을 신청하고 관리자 화면(`admin`)에서 승인한 뒤 로그인한 화면을 돌려준다 */
async function join(
  browser: Browser,
  admin: Page,
  { email, nickname }: { email: string; nickname: string },
): Promise<Page> {
  const member = await submitSignUp(browser, email, nickname);
  await expect(result(member)).toContainText('가입 신청을 받았습니다.');
  await (await menuLink(admin, '회원 관리')).click();
  await main(admin).getByRole('link', { name: nickname }).click();
  const title = h1(admin, `회원: ${nickname}`);
  await expect(reauthDialog(admin).or(title)).toBeVisible();
  if (await reauthDialog(admin).isVisible()) await reauthenticate(admin);
  await expect(title).toBeVisible();
  await openTab(admin, '회원 조치');
  await main(admin).getByRole('button', { name: '가입 승인' }).click();
  await admin
    .getByRole('dialog', { name: '가입 승인' })
    .getByRole('button', { name: '가입 승인' })
    .click();
  await expect(actionStatus(admin, `${nickname} 님의 가입을 승인했습니다.`)).toBeInViewport();
  await memberLogin(member, email);
  await expect(h1(member, '내 정보')).toBeVisible();
  return member;
}

/** 동호회 게시판에 글을 하나 쓰고 그 글의 주소와 번호를 돌려준다 */
async function writePost(author: Page, title: string, body: string) {
  await author.goto('/member-posts/new');
  await expect(h1(author, '글 쓰기')).toBeVisible();
  const write = main(author);
  await write.getByLabel(/^제목( \(필수\))?$/).fill(title);
  await write.getByRole('textbox', { name: '내용', exact: true }).fill(body);
  await write.getByRole('button', { name: '글 등록' }).click();
  await expect(h1(author, title)).toBeVisible();
  const path = new URL(author.url()).pathname;
  return { path, id: path.split('/').pop() ?? '' };
}

/** 글이 지워지는 조치는 되돌릴 수 없어 확인을 거친다 */
async function confirmRemoval(admin: Page): Promise<void> {
  const confirm = admin.getByRole('alertdialog', { name: '게시물 삭제' });
  await expect(confirm.getByRole('button', { name: '취소' })).toBeFocused();
  await confirm.getByRole('button', { name: '게시물 삭제' }).click();
}

test('불법촬영물 정식 신고 → 심의 요청 → "해당" 통보로 삭제, 신고인에게 결과 메일', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(150_000);
  const stamp = stampOf();
  const authorName = memberName('filmw', stamp);
  const reporterName = memberName('filmr', stamp);
  await loginAsAdmin(page, signedIn);
  const author = await join(browser, page, authorName);
  const reporter = await join(browser, page, reporterName);
  const body = '회원만 보는 글의 내용입니다.';
  const post = await writePost(author, `심의할 글 ${stamp}`, body);
  // 정식 신고서에 적는 테스트용 값(실제 사람의 것이 아니다)
  const formalName = `시험신고인${stamp}`;
  const formalEmail = `formal-${stamp}@example.org`;

  // 1단계: 세부 사유를 골라 신고하면 바로 가려진다. 2단계: 같은 대화상자에서 정식 신고서를 낸다
  await reporter.goto(post.path);
  await main(reporter).getByRole('button', { name: '이 글 신고', exact: true }).click();
  const form = reporter.getByRole('dialog', { name: '이 글 신고하기' });
  await form.getByRole('button', { name: '신고하기' }).click();
  await chooseOption(form.getByRole('combobox'), 'ILLEGAL_FILMING');
  await form
    .getByRole('checkbox', {
      name: /^불법촬영물: 성적 욕망이나 수치심을 일으킬 수 있는 몸을 찍히는/,
    })
    .check();
  await form.getByRole('button', { name: '신고하기' }).click();
  await expect(result(reporter)).toContainText('신고하신 글을 숨김 처리해 둘 수 있습니다');
  await expect(form).toContainText('이 신고서의 정보가 위원회에 전달될 수 있습니다.');
  await form.getByLabel(/^성명/).fill(formalName);
  await form.getByLabel(/^휴대폰 번호/).fill('010-0000-0000');
  await form.getByLabel(/^이메일/).fill(formalEmail);
  await form.getByRole('checkbox', { name: /수집·이용에 동의합니다/ }).check();
  await form.getByRole('button', { name: '정식 신고서 제출' }).click();
  await expect(result(reporter)).toContainText('정식 신고서를 받았습니다');
  await form.getByRole('button', { name: '닫기', exact: true }).click();
  await latestMail(formalEmail, /신고·삭제요청을 받았습니다/, OUTBOX_WAIT);

  // 관리자: 본인 확인은 앞의 가입 승인에서 방금 했으면 다시 묻지 않는다
  await (await menuLink(page, '신고 처리')).click();
  await main(page)
    .getByRole('link', { name: `동호회 게시글 ${post.id}번` })
    .click();
  await expect(h1(page, `신고: 동호회 게시글 ${post.id}번`)).toBeVisible();
  await expect(main(page)).toContainText('신고인 정보가 없다는 것은 해제 사유가 아닙니다');
  await main(page).getByRole('button', { name: '정식 신고서 보기' }).click();
  const formal = main(page).getByText(formalName);
  await expect(reauthDialog(page).or(formal)).toBeVisible();
  if (await reauthDialog(page).isVisible()) await reauthenticate(page);
  await expect(formal).toBeVisible();

  // 심의 요청: 차단을 유지한다. 심의 중에는 해제를 고를 수 없다
  await main(page).getByRole('button', { name: '조치 입력' }).click();
  const actions = page.getByRole('dialog', { name: '조치' });
  await actions.getByRole('radio', { name: /^심의 요청함/ }).check();
  await expect(actions).toContainText('글의 주소와 글 화면을 캡처한 파일을 준비해 주세요.');
  await actions
    .getByRole('textbox', { name: /처리 사유/ })
    .fill('E2E: 판단이 어려워 심의를 요청함');
  await actions.getByRole('button', { name: '조치 저장' }).click();
  await expect(actionStatus(page, '심의 요청을 기록했습니다')).toBeInViewport();
  await main(page).getByRole('button', { name: '조치 입력' }).click();
  await expect(actions.getByRole('radio', { name: /^숨김 처리 해제/ })).toHaveCount(0);

  // "해당" 통보: 글을 지우고 정식 신고서의 이메일로 결과를 알린다
  await actions.getByRole('radio', { name: /^심의 결과 입력/ }).check();
  await actions.getByRole('radio', { name: /^해당/ }).check();
  await actions.getByRole('textbox', { name: /처리 사유/ }).fill('E2E: 해당 통보를 받음');
  await actions.getByRole('button', { name: '조치 저장' }).click();
  await confirmRemoval(page);
  await expect(
    actionStatus(page, '"해당" 통보를 기록하고 게시물을 삭제했습니다.'),
  ).toBeInViewport();
  await reporter.goto(post.path);
  await expect(reporter.locator('[data-site-member-post-measure]')).toBeVisible();
  await expect(main(reporter)).not.toContainText(body);
  await latestMail(formalEmail, /신고하신 .*삭제되었습니다/, OUTBOX_WAIT);
  // 처리 이력에 앞의 심의 요청과 그 사유도 남는다
  const history = main(page).getByRole('table', { name: /처리 이력/ });
  await expect(history).toContainText('E2E: 판단이 어려워 심의를 요청함');
  await expect(history).toContainText('E2E: 해당 통보를 받음');

  await author.context().close();
  await reporter.context().close();
});

test('위원회가 심의하지 않으면 통보받은 사유를 남기고, 글은 가려 둔 채 해제할지 삭제할지 정한다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(150_000);
  const stamp = stampOf();
  await loginAsAdmin(page, signedIn);
  const author = await join(browser, page, memberName('nrevw', stamp));
  const reporter = await join(browser, page, memberName('nrevr', stamp));
  const body = '심의하지 않은 글의 내용입니다.';
  const post = await writePost(author, `심의하지 않을 글 ${stamp}`, body);

  await reporter.goto(post.path);
  await main(reporter).getByRole('button', { name: '이 글 신고', exact: true }).click();
  const form = reporter.getByRole('dialog', { name: '이 글 신고하기' });
  await form.getByRole('button', { name: '신고하기' }).click();
  await chooseOption(form.getByRole('combobox'), 'ILLEGAL_FILMING');
  await form.getByRole('checkbox', { name: /^허위영상물: 얼굴/ }).check();
  await form.getByRole('button', { name: '신고하기' }).click();
  await expect(result(reporter)).toContainText('신고하신 글을 숨김 처리해 둘 수 있습니다');
  await form.getByRole('button', { name: '남기지 않고 닫기' }).click();

  await (await menuLink(page, '신고 처리')).click();
  await main(page)
    .getByRole('link', { name: `동호회 게시글 ${post.id}번` })
    .click();
  await main(page).getByRole('button', { name: '조치 입력' }).click();
  const actions = page.getByRole('dialog', { name: '조치' });
  await actions.getByRole('radio', { name: /^심의 요청함/ }).check();
  await actions.getByRole('textbox', { name: /처리 사유/ }).fill('E2E: 심의를 요청함');
  await actions.getByRole('button', { name: '조치 저장' }).click();
  await expect(actionStatus(page, '심의 요청을 기록했습니다')).toBeInViewport();
  await main(page).getByRole('button', { name: '조치 입력' }).click();

  await actions.getByRole('radio', { name: /^심의 결과 입력/ }).check();
  await actions.getByRole('radio', { name: /^심의하지 않음/ }).check();
  await actions.getByRole('textbox', { name: /처리 사유/ }).fill('E2E: 통보를 받음');
  await actions.getByRole('button', { name: '조치 저장' }).click();
  await expect(actions).toContainText('위원회가 알려 온 사유를 입력해 주세요.');
  const reason = 'E2E: 보완 자료가 없어 심의하지 않음';
  await actions.getByRole('textbox', { name: /^심의하지 않은 사유/ }).fill(reason);
  await actions.getByRole('button', { name: '조치 저장' }).click();
  await expect(
    actionStatus(page, '심의하지 않는다는 통보와 사유를 기록했습니다.'),
  ).toBeInViewport();
  await expect(main(page).getByRole('region', { name: '심의', exact: true })).toContainText(reason);

  // 글은 그대로 가려져 있고, 다시 심의를 요청하지 않고 해제하거나 삭제한다
  await main(page).getByRole('button', { name: '조치 입력' }).click();
  await expect(actions.getByRole('radio', { name: /심의/ })).toHaveCount(0);
  await expect(actions.getByRole('radio', { name: /^숨김 처리 해제/ })).toHaveCount(1);
  await author.goto(post.path);
  await expect(author.locator('[data-site-member-post-measure]')).toBeVisible();
  await expect(main(author)).not.toContainText(body);
  await author.context().close();
  await reporter.context().close();
});
