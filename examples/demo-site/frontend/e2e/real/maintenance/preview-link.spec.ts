import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { ADMIN, expect, h1, loginAsAdmin, test } from '../helpers.ts';

/*
 * 점검 중 확인 링크: `./kasl-repo test e2e demo`의 점검 구성이 점검 표시 파일을 만들고 서버 명령
 * `issue-preview-link`로 받은 링크를 상태 폴더에 둔 뒤 이 묶음을 돈다(구성 `maintenance`).
 * 실제 서버 E2E에는 Caddy가 없다: 점검 중 쿠키 없는 요청을 앱이 직접 점검 안내(503)로 답하는 동작과, 링크 → 쿠키 →
 * 평소 주소의 공개 화면과 관리자 로그인까지를 본다. Caddy가 어느 요청을 넘기는지는 ./kasl-repo check deploy ⑥-2가 본다.
 */

/**
 * 쿠키가 없을 때의 점검 안내(첫 화면, 브라우저가 스스로 청하는 favicon)의 503은 이 흐름에 든 응답이다:
 * 감시가 세는 서버 오류에서 뺀다. 다른 5xx는 그대로 남아 테스트를 실패시킨다
 */
function forgiveMaintenanceNotices(serverErrors: string[]): void {
  const kept = serverErrors.filter((entry) => !/^503 .*\/(favicon\.ico)?$/.test(entry));
  serverErrors.splice(0, serverErrors.length, ...kept);
}

const previewLink = (): string =>
  readFileSync(join(process.env['KASL_E2E_STATE_DIR'] ?? '', 'preview-link'), 'utf8').trim();

test('점검 중: 쿠키 없는 방문자는 점검 안내, 확인 링크를 연 브라우저는 관리자 로그인까지 된다', async ({
  page,
  signedIn,
  problems,
}) => {
  const notice = await page.goto('/');
  expect(notice?.status()).toBe(503);
  expect(notice?.headers()['x-kasl-state']).toBe('maintenance');

  await page.goto(previewLink());
  await expect(
    page.getByRole('heading', { level: 1, name: '점검 중 사이트 확인', exact: true }),
  ).toBeVisible();
  await expect(
    page.getByText('이 브라우저에서 점검 중에도 사이트를 사용할 수 있습니다.'),
  ).toBeVisible();
  // 토큰은 주소에서 지워진다(방문 기록과 복사한 주소에 남지 않게)
  expect(new URL(page.url()).hash).toBe('');

  const home = await page.goto('/');
  expect(home?.status()).toBe(200);
  expect(home?.headers()['cache-control']).toBe('private, no-store');

  await loginAsAdmin(page, signedIn);
  await page.goto(`${ADMIN}/account`);
  await expect(h1(page, '내 계정')).toBeVisible();
  forgiveMaintenanceNotices(problems.serverErrors);
});

test('점검 중: 쓸 수 없는 확인 링크는 실패를 알린다', async ({ page, problems }) => {
  const link = previewLink();
  await page.goto(`${link.slice(0, link.indexOf('#'))}#not-a-valid-token`);
  await expect(page.getByRole('alert')).toContainText('사용할 수 없는 확인 링크입니다.');
  forgiveMaintenanceNotices(problems.serverErrors);
});
