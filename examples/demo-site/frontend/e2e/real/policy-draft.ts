import type { Page } from '@playwright/test';
import {
  actionStatus,
  ADMIN,
  editorArea,
  expect,
  fillVisibleFields,
  h1,
  main,
  notices,
  SAVED_AT,
} from './helpers.ts';

/*
 * 초안 작성 도우미로 문서의 초안을 만드는 순서. 처리방침, 내부 관리계획, 아동용 안내가 같은 화면을 쓴다.
 */

/**
 * 문서 목록에서 도우미를 열어 단계마다 빈 칸을 채우며 끝까지 가서 초안을 만든다. 시행 중인 버전이 없으면 [초안 작성 도우미로 시작]으로,
 * 있으면 새 버전을 만들어 그 편집기의 [초안 작성 도우미]로 열고 본문 전체를 바꾼다
 */
export async function draftByHelper(page: Page, title: string): Promise<void> {
  const list = title === '내부 관리계획' ? 'internal-plan-documents' : 'policy-documents';
  await page.goto(`${ADMIN}/${list}`);
  const start = page.getByRole('link', { name: `${title}: 초안 작성 도우미로 시작` });
  const copy = page.getByRole('button', {
    name: `${title}: 새 버전 만들기(지금 버전을 바탕으로)`,
  });
  await expect(start.or(copy)).toBeVisible();
  const first = await start.isVisible();
  if (first) {
    await start.click();
  } else {
    await copy.click();
    await expect(h1(page, new RegExp(`^${title} 버전 \\d+$`))).toBeVisible();
    await page.getByRole('link', { name: '초안 작성 도우미', exact: true }).click();
  }
  await expect(h1(page, `${title} 초안 작성 도우미`)).toBeVisible();
  const heading = main(page).locator('[data-kasl-policy-step]');
  const next = page.getByRole('button', { name: '다음 단계' });
  await expect(main(page).locator('[data-kasl-policy-question]').first()).toBeVisible();
  while ((await next.count()) > 0) {
    await fillVisibleFields(page);
    const step = Number(await heading.getAttribute('data-kasl-policy-step'));
    await next.click();
    await expect(heading).toHaveAttribute('data-kasl-policy-step', String(step + 1));
  }
  await fillVisibleFields(page);
  if (first) {
    await page.getByRole('button', { name: '저장하고 초안 만들기' }).click();
  } else {
    await page.getByRole('button', { name: '저장하고 초안에 넣기' }).click();
    await page.getByRole('radio', { name: '전체 변경' }).check();
    await page.getByRole('button', { name: '다음', exact: true }).click();
    await page.getByRole('button', { name: '전체 변경', exact: true }).click();
  }
  await expect(notices(page)).toContainText('초안');
  await expect(h1(page, new RegExp(`^${title} 버전 \\d+$`))).toBeVisible();
  await expect(editorArea(page)).not.toHaveText('');
  await fillAiVendor(page);
}

/**
 * 남을 수 있는 자리는 AI 업체의 것뿐이다. 데모의 설정 파일에 예시 업체(`kasl.ai.transfer`)가 있어 보통은 남지 않는다. 남으면 편집기의
 * [다음 자리로]로 가서 적고 저장한다
 */
async function fillAiVendor(page: Page): Promise<void> {
  const left = async () =>
    (await editorArea(page).innerText()).match(/\[작성 필요[^\]]*\]/gu) ?? [];
  const places = await left();
  const vendor = /AI 서비스 제공 업체|「개인정보 보호법」 제28조의8제1항의 해당 호/u;
  expect(places.filter((place) => !vendor.test(place))).toEqual([]);
  if (places.length === 0) return;
  for (let rest = places.length; rest > 0; rest--) {
    await page.getByRole('button', { name: '다음 자리로' }).click();
    await page.keyboard.type('견본 AI 회사');
    await expect.poll(async () => (await left()).length).toBe(rest - 1);
  }
  await page.getByRole('button', { name: '저장', exact: true }).click();
  await expect(actionStatus(page, SAVED_AT)).toBeVisible();
}
