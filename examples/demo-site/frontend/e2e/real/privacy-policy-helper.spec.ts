import type { Page } from '@playwright/test';
import { chooseOption } from '../select-helpers.ts';
import { ADMIN, expect, h1, loginAsAdmin, main, test } from './helpers.ts';

/*
 * 처리방침 도우미의 되풀이 목록: 대화상자에서 적은 항목이 표에 보이고, 그대로 처리방침의 표의 행이 되는지 실제 서버의 문장으로 본다.
 * 저장하지 않는다(같은 DB를 쓰는 화면 높이 한도의 측정을 바꾸지 않는다).
 */

interface DraftCell {
  text: string;
  href: string | null;
}

/**
 * 지금 적은 답으로 서버가 만든 처리방침 초안의 표에서, 이 글이 든 행들. 화면의 미리보기 요청에 문서 전체를 함께 달라고 덧붙여 받으므로
 * 저장하지 않고 초안을 본다. 다 적을 때까지 응답이 여러 번 온다
 */
async function watchDraft(
  page: Page,
): Promise<(texts: readonly string[]) => Promise<DraftCell[][]>> {
  const url = '**/api/admin/policy-questions/preview';
  let html = '';
  await page.route(url, async (route) => {
    const body = route.request().postDataJSON() as Record<string, unknown>;
    await route.continue({ postData: { ...body, full: true } });
  });
  page.on('response', (response) => {
    if (!response.url().endsWith('/api/admin/policy-questions/preview') || !response.ok()) return;
    void response.json().then(
      (body: { html: string | null }) => {
        html = body.html ?? '';
      },
      () => undefined,
    );
  });
  return (texts) =>
    page.evaluate(
      ({ html, texts }) =>
        [...new DOMParser().parseFromString(html, 'text/html').querySelectorAll('tr')]
          .filter((row) => texts.some((text) => row.textContent.includes(text)))
          .map((row) =>
            [...row.querySelectorAll('td')].map((cell) => ({
              text: cell.textContent,
              href: cell.querySelector('a')?.getAttribute('href') ?? null,
            })),
          ),
      { html, texts },
    );
}

test('사이트 밖에서 받는 개인정보를 두 개 추가하면 표에 보이고, 처리방침의 처리 목적·항목 표의 두 행이 된다', async ({
  page,
  signedIn,
}) => {
  const written = await watchDraft(page);
  await loginAsAdmin(page, signedIn);
  await page.goto(`${ADMIN}/policy-documents/questions?kind=PRIVACY_POLICY`);
  await expect(h1(page, '개인정보 처리방침 초안 작성 도우미')).toBeVisible();
  const question = main(page).locator('[data-kasl-policy-question="other-processing"]');
  const next = page.getByRole('button', { name: '다음 단계' });
  await expect(next).toBeVisible();
  while ((await question.count()) === 0) await next.click();

  await question.getByRole('radio', { name: '있습니다' }).check();
  const dialog = page.getByRole('dialog');
  const cell = (name: RegExp) => dialog.getByRole('textbox', { name });
  const add = async (
    [purpose, items, retention]: readonly [string, string, string],
    basis: RegExp,
    law?: string,
  ) => {
    await question.getByRole('button', { name: /추가$/u }).click();
    await cell(/^처리 목적/u).fill(purpose);
    await cell(/^처리 항목/u).fill(items);
    await dialog.getByRole('radio', { name: basis }).check();
    if (law !== undefined) await cell(/^근거 법령과 조문/u).fill(law);
    await cell(/^보유 기간/u).fill(retention);
    await dialog.getByRole('button', { name: '표에 추가' }).click();
    await expect(dialog).toHaveCount(0);
  };
  await add(['팩스로 고객 문의 접수', '이름 & 전화번호', '처리 후 1년'], /^신청이나 주문/u);
  await add(['기부금 영수증 발급', '이름', '5년'], /^법에서 보관/u, '소득세법 제160조의3');

  const rows = question.getByRole('table').getByRole('row');
  await expect(rows).toHaveCount(3);
  await expect(rows.nth(1)).toContainText('팩스로 고객 문의 접수');
  await expect(rows.nth(1)).toContainText('입력 완료');
  await expect(rows.nth(2)).toContainText('기부금 영수증 발급');
  await expect(rows.nth(2)).toContainText('입력 완료');
  await expect
    .poll(async () =>
      (await written(['팩스로 고객 문의 접수', '기부금 영수증 발급'])).map((row) =>
        row.map(({ text }) => text),
      ),
    )
    .toEqual([
      [
        expect.stringMatching(/제15조제1항제4호/u),
        '팩스로 고객 문의 접수',
        '이름 & 전화번호',
        '처리 후 1년',
      ],
      [
        expect.stringMatching(/제15조제1항제2호\(법령상 의무 준수: 소득세법 제160조의3\)/u),
        '기부금 영수증 발급',
        '이름',
        '5년',
      ],
    ]);
});

test('재수탁자를 공개한 페이지의 주소는 표에서 열어 볼 수 있고, 처리방침에는 이름 있는 링크로, 직접 적은 재수탁자는 그 아래 행으로 들어간다', async ({
  page,
  signedIn,
}) => {
  const written = await watchDraft(page);
  await loginAsAdmin(page, signedIn);
  await page.goto(`${ADMIN}/policy-documents/questions?kind=PRIVACY_POLICY`);
  await expect(h1(page, '개인정보 처리방침 초안 작성 도우미')).toBeVisible();
  const question = main(page).locator('[data-kasl-policy-question="subcontract"]');
  const next = page.getByRole('button', { name: '다음 단계' });
  await expect(next).toBeVisible();
  while ((await question.count()) === 0) await next.click();

  await question.getByRole('radio', { name: '있습니다', exact: true }).check();
  const dialog = page.getByRole('dialog');
  // 수탁자는 적지 않고, 수탁자 질문에 적어 둔 업체 가운데서 고른다
  const trustee = dialog.getByRole('combobox', { name: /^수탁자 이름/u });
  await question.getByRole('button', { name: '재수탁자를 공개한 페이지 추가' }).click();
  await chooseOption(trustee, '가나클라우드');
  await dialog.getByRole('textbox', { name: /^페이지 주소/u }).fill('https://gana.example/list');
  await dialog.getByRole('button', { name: '표에 추가' }).click();
  await question.getByRole('button', { name: '직접 입력하는 재수탁자 추가' }).click();
  await chooseOption(trustee, '가나클라우드');
  await dialog.getByRole('textbox', { name: /^재수탁자 이름/u }).fill('다라호스팅');
  await dialog.getByRole('textbox', { name: /^재위탁 업무/u }).fill('백업 보관');
  await dialog.getByRole('button', { name: '표에 추가' }).click();

  await expect(question.getByRole('link', { name: /gana\.example/u })).toHaveAttribute(
    'href',
    'https://gana.example/list',
  );
  await expect(question.getByRole('row').filter({ hasText: '다라호스팅' })).toContainText(
    '입력 완료',
  );
  const subcontractors = ['가나클라우드의 재수탁자 목록', '다라호스팅'];
  await expect.poll(async () => (await written(subcontractors)).length).toBe(2);
  const [link, direct] = await written(subcontractors);
  const listed = link?.find(({ href }) => href !== null);
  expect(listed?.text).toMatch(/^가나클라우드의 재수탁자 목록/u);
  expect(listed?.href).toBe('https://gana.example/list');
  expect(direct?.map(({ text }) => text)).toEqual(['가나클라우드', '다라호스팅', '백업 보관']);
});
