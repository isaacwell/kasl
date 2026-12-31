import { type Page } from '@playwright/test';
import { ADMIN, expect, h1, main, notices, reauthDialog, reauthenticate } from './helpers.ts';

/*
 * 저장한 초안을 문서 목록에서 시행하는 순서. 처리방침, 내부 관리계획, 아동용 안내, 이용약관이 같은 화면을 쓴다.
 */

/** 한국 시간으로 오늘에서 며칠 뒤의 날짜(YYYY-MM-DD) */
export function koreanDate(days = 0): string {
  return new Date(Date.now() + 9 * 60 * 60 * 1000 + days * 86_400_000).toISOString().slice(0, 10);
}

/**
 * 앞선 테스트가 중간에 실패해 남긴 초안과 시행 예약을 지운다. 초안이 있으면 목록에 [새 버전 만들기]가 없어, 치우지 않으면 뒤의 테스트가
 * 같은 이유로 잇달아 실패한다. 남은 것이 없으면 목록만 연다. `path`는 문서 목록의 경로다
 */
export async function discardLeftovers(page: Page, path: string, title: string): Promise<void> {
  const versions = main(page)
    .getByRole('row')
    .filter({ has: page.getByRole('link', { name: new RegExp(`^${title} 버전 \\d+$`) }) });
  // 버전이 하나도 없으면 줄 대신 첫 초안을 만드는 버튼이 있다
  const empty = main(page).getByRole('button', { name: `${title}: 빈 화면으로 시작` });
  // 본인 확인을 한 지 오래됐으면 다시 묻는다. 끝나면 그 버튼이 사라진다
  const confirm = async (name: string) => {
    const button = main(page).getByRole('button', { name, exact: true });
    await button.click();
    const asked = page.getByRole('alertdialog');
    await asked.getByRole('button', { name, exact: true }).click();
    // 대화상자가 떠 있는 동안에는 뒤의 버튼이 역할로 찾아지지 않으므로 대화상자가 닫혔는지도 본다
    await expect
      .poll(
        async () =>
          (await reauthDialog(page).isVisible()) ||
          ((await asked.count()) === 0 && (await button.count()) === 0),
      )
      .toBe(true);
    if (await reauthDialog(page).isVisible()) await reauthenticate(page);
    await expect(button).toHaveCount(0);
  };
  for (;;) {
    await page.goto(`${ADMIN}${path}`);
    await expect(versions.or(empty).first()).toBeVisible();
    const scheduled = versions.filter({ has: page.getByRole('cell', { name: '시행 예정' }) });
    const drafts = versions.filter({ has: page.getByRole('cell', { name: '초안', exact: true }) });
    const reserved = (await scheduled.count()) > 0;
    if (!reserved && (await drafts.count()) === 0) return;
    await (reserved ? scheduled : drafts).first().getByRole('link').click();
    await expect(h1(page, new RegExp(`^${title} 버전 \\d+$`))).toBeVisible();
    if (reserved) {
      await confirm('시행 예약 취소');
      await expect(notices(page)).toContainText('시행 예약을 취소했습니다.');
    }
    await confirm('초안 삭제');
  }
}

/** 초안을 고치는 화면이면 문서 목록으로 돌아가, 목록에서 그 초안의 [시행]을 누른다. 이미 시행 화면이면 그대로 둔다 */
export async function openEnforce(page: Page, title: string): Promise<void> {
  const heading = h1(page, new RegExp(`^${title} 버전 \\d+ 시행$`));
  const enforce = main(page).getByRole('link', { name: new RegExp(`^${title} 버전 \\d+ 시행$`) });
  const back = main(page).getByRole('link', { name: '문서 목록으로' });
  await expect(heading.or(enforce).or(back).first()).toBeVisible();
  if (await heading.isVisible()) return;
  if (await back.isVisible()) await back.click();
  await enforce.click();
  await expect(heading).toBeVisible();
}

/**
 * 시행 화면에서 관리자가 확인할 것에 모두 답한다. 시스템이 판정하지 못해 묻는 것은 첫 번째 답을 고르고(답이 둘이면 "본문의 다른 곳에
 * 적었습니다"), 권장보다 이르면 사유를 적는다. 물은 것의 이름을 돌려준다
 */
export async function confirmPolicy(page: Page, reason?: string): Promise<string[]> {
  const read = main(page).getByRole('checkbox', { name: /^본문을 읽었고/ });
  await expect(read).toBeVisible();
  const asked: string[] = [];
  for (const question of await main(page).locator('[data-kasl-policy-question]').all()) {
    asked.push((await question.getAttribute('data-kasl-policy-question')) ?? '');
    await question.locator('input').first().check();
  }
  await read.check();
  if (reason !== undefined) {
    await page.getByRole('textbox', { name: '권장보다 이르게 시행하는 사유' }).fill(reason);
  }
  return asked;
}

/**
 * [시행]이나 [시행 예약]을 누르고 목록에서 그 버전의 줄을 본다. 본인 확인은 방금 했으면 묻지 않으므로 창이 떴을 때만 한다. 버전 번호를
 * 돌려준다
 */
export async function enforce(page: Page, title: string, scheduled = false): Promise<number> {
  const version = Number(
    /버전 (\d+) 시행$/.exec(await page.getByRole('heading', { level: 1 }).innerText())?.[1],
  );
  await page.getByRole('button', { name: scheduled ? '시행 예약' : '시행', exact: true }).click();
  const row = main(page)
    .getByRole('row')
    .filter({ has: page.getByRole('link', { name: `${title} 버전 ${String(version)}` }) });
  await expect(reauthDialog(page).or(row)).toBeVisible();
  if (await reauthDialog(page).isVisible()) await reauthenticate(page);
  await expect(row).toContainText(scheduled ? '시행 예정' : '시행 중');
  await expect(row.getByRole('link')).toBeFocused();
  await expect(notices(page)).toContainText(
    scheduled ? /예약했습니다/ : /시행(했습니다|하고 홈페이지에 공개했습니다)/,
  );
  return version;
}
