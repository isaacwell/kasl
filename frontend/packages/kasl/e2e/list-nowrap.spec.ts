import { type Locator, type Page, expect, test } from '@playwright/test';
import { LOCALHOST, openLoggedIn } from './auth-helpers.ts';

/*
 * 관리자 목록 표의 줄바꿈: 날짜·시각·상태·IP처럼 짧은 값과 짧은 작업 이름·행위자는 넓은 화면(1440px)에서 한 줄이고,
 * 한국어 낱말 가운데에서 줄을 나누지 않는다. 가짜 API의 처음 상태로 본다.
 */
test.use({ baseURL: LOCALHOST });

interface Measured {
  text: string;
  /** 글이 그려진 줄 수(글자 조각의 윗변 위치 수) */
  lines: number;
  width: number;
}

/** 칸들의 글, 줄 수, 너비. 줄이 많은 표에서 칸마다 브라우저를 부르면 느려 한 번에 잰다 */
async function measure(cells: Locator): Promise<Measured[]> {
  return cells.evaluateAll((elements) =>
    elements.map((element) => {
      const walker = document.createTreeWalker(element, NodeFilter.SHOW_TEXT);
      const tops = new Set<number>();
      for (let node = walker.nextNode(); node !== null; node = walker.nextNode()) {
        const range = document.createRange();
        range.selectNodeContents(node);
        for (const rect of range.getClientRects()) tops.add(Math.round(rect.top));
      }
      return {
        text: element.textContent.trim(),
        lines: tops.size,
        width: element.getBoundingClientRect().width,
      };
    }),
  );
}

/** 그 열 제목의 몇 번째 칸인지(1부터) */
async function columnIndex(table: Locator, header: string): Promise<number> {
  const headers = await table.getByRole('columnheader').allTextContents();
  const index = headers.findIndex((text) => text.trim() === header);
  if (index < 0) throw new Error(`열 ${header}이 없습니다`);
  return index + 1;
}

async function measureColumn(table: Locator, header: string): Promise<Measured[]> {
  const index = await columnIndex(table, header);
  const cells = await measure(table.locator(`tbody tr > :nth-child(${String(index)})`));
  expect(cells.length, `${header} 칸 수`).toBeGreaterThan(0);
  return cells;
}

test.describe('목록 표의 줄바꿈', () => {
  test.beforeEach(async ({ page }) => {
    await page.setViewportSize({ width: 1440, height: 900 });
  });

  test('감사 로그: 일시·작업 이름("휴지통으로 이동")·행위자("김관리 · 관리자")는 한 줄이고 대상 칸은 좁게 눌리지 않는다', async ({
    page,
  }) => {
    await openLoggedIn(page, '/audit-logs');
    const table = page.getByRole('table', { name: /감사 로그 기록/ });
    await expect(table.getByRole('row').nth(1)).toBeVisible();

    const [moved] = await measure(
      table.getByRole('rowheader', { name: '휴지통으로 이동' }).first(),
    );
    expect(moved?.lines).toBe(1);
    for (const { text, lines } of await measureColumn(table, '일시')) {
      // 자정을 걸친 묶음의 기간은 날짜가 둘이라 시작과 끝 사이에서 한 번 나뉜다(그 밖은 모두 한 줄)
      const dates = text.match(/\d{4}\. \d{1,2}\. \d{1,2}\./g) ?? [];
      expect(dates.length, `일시: ${text}`).toBeGreaterThan(0);
      expect(lines, `일시: ${text}`).toBeLessThanOrEqual(dates.length);
    }
    // 관리자·회원 행위자 칸은 이름 한 줄이다. 자동 처리의 긴 이름만 띄어쓰기에서 줄을 바꾼다. IP 주소는 [자세히]에서 본다
    const actors = await measure(
      table.locator('[data-kasl-audit-actor="ADMIN"], [data-kasl-audit-actor="MEMBER"]'),
    );
    expect(actors.length).toBeGreaterThan(0);
    for (const { text, lines } of actors) expect(lines, `행위자: ${text}`).toBe(1);
    await expect(table.getByText('김관리 · 관리자').first()).toBeVisible();
    // 대상 칸은 12rem 아래로 눌리지 않고 4줄을 넘지 않는다(70px로 눌리면 두세 글자마다 줄이 바뀐다)
    const targets = await measure(table.locator('[data-kasl-audit-target]'));
    expect(targets.length).toBeGreaterThan(0);
    for (const { text, lines, width } of targets) {
      expect(width, `대상 너비: ${text}`).toBeGreaterThanOrEqual(192);
      expect(lines, `대상: ${text}`).toBeLessThanOrEqual(4);
    }
  });

  test('휴지통: 종류·삭제한 사람·삭제 시각·영구 삭제 예정일은 한 줄이다', async ({ page }) => {
    await openLoggedIn(page, '/trash');
    const table = page.getByRole('table').first();
    await expect(table.getByRole('row').nth(1)).toBeVisible();
    for (const header of ['종류', '삭제한 사람', '삭제 시각', '영구 삭제 예정일']) {
      for (const { text, lines } of await measureColumn(table, header)) {
        expect(lines, `${header}: ${text}`).toBe(1);
      }
    }
  });
});

/**
 * 표의 날짜와 시각을 가장 긴 값(두 자리 월·일·시)으로 바꾼다. 가짜 API의 시각은 지금을 기준으로 하므로, 그대로 재면 시각이 두 자리인
 * 때(10~12시)에만 넘치는 표를 다른 시각에 돌린 테스트가 놓친다.
 */
async function widenDates(page: Page): Promise<void> {
  await page.evaluate(() => {
    for (const table of document.querySelectorAll('main table')) {
      const walker = document.createTreeWalker(table, NodeFilter.SHOW_TEXT);
      for (let node = walker.nextNode(); node !== null; node = walker.nextNode()) {
        const text = node.nodeValue ?? '';
        const wide = text
          .replace(
            /(\d{4}\.\s)\d{1,2}(\.\s)\d{1,2}\./g,
            (_, year: string, dot: string) => `${year}12${dot}28.`,
          )
          .replace(/((?:오전|오후)\s)\d{1,2}:\d{2}/g, (_, half: string) => `${half}12:48`);
        if (wide !== text) node.nodeValue = wide;
      }
    }
  });
}

/**
 * 표와 칸 안 요소가 넘치는 곳. 표 상자가 가로로 넘치는지(`table`), 칸 안 요소가 칸 밖으로 나갔는지(`cell`)를 글로 돌려준다.
 * 공용 버튼은 줄어들지 않아(`shrink-0`) 글이 접힐 것으로 잡힌 칸 폭을 넘쳐 옆 칸을 덮을 수 있다.
 */
async function overflowsOf(page: Page): Promise<string[]> {
  // 웹 글꼴이 오기 전의 대체 글꼴로 재지 않는다
  await page.evaluate(() => document.fonts.ready.then(() => undefined));
  return page.evaluate(() => {
    const found: string[] = [];
    for (const table of document.querySelectorAll('main table')) {
      const name = (table.querySelector('caption')?.firstChild?.textContent ?? '').trim();
      const box = table.parentElement;
      if (box !== null && box.scrollWidth > box.clientWidth + 1) {
        found.push(`table ${name}: ${String(box.scrollWidth)} > ${String(box.clientWidth)}`);
      }
      for (const cell of table.querySelectorAll('td, th')) {
        const edge = cell.getBoundingClientRect();
        for (const inner of cell.querySelectorAll('*')) {
          const rect = inner.getBoundingClientRect();
          if (rect.width > 0 && (rect.right > edge.right + 0.5 || rect.left < edge.left - 0.5)) {
            found.push(`cell ${name}: ${inner.textContent.trim().slice(0, 40)}`);
            break;
          }
        }
      }
    }
    return found;
  });
}

test.describe('1280px에서 관리자 목록 표가 넘치지 않는다', () => {
  // 넘침 스크롤은 좁은 화면을 위한 것이다. 창은 세 브라우저의 데스크톱 기본(1280×720)이다
  const screens: { path: string; table: RegExp }[] = [
    { path: '/board-posts', table: /게시글 목록/ },
    { path: '/comments', table: /댓글 목록/ },
    { path: '/trash', table: /휴지통의 글/ },
    { path: '/members', table: /회원 목록/ },
    { path: '/reports', table: /신고 목록/ },
    { path: '/forms', table: /공개 폼/ },
    { path: '/forms/contact', table: /접수 목록/ },
    { path: '/privacy-requests', table: /정보주체 요구/ },
    { path: '/privacy-incidents', table: /유출 사고 목록/ },
    { path: '/privacy-provisions', table: /제공 대장/ },
    { path: '/policy-documents', table: /처리방침의 버전 목록/ },
    { path: '/retention-holds', table: /법적 보류/ },
    { path: '/accounts', table: /관리자 계정/ },
    { path: '/roles', table: /^역할/ },
    { path: '/access-rules', table: /IP 규칙/ },
    { path: '/redirects', table: /연결 규칙/ },
    { path: '/comment-settings', table: /글 종류별 댓글 설정/ },
    { path: '/reviews/dormant-accounts', table: /안내 대상 계정/ },
    { path: '/reviews/access?tab=ips', table: /IP별 로그인 현황/ },
    { path: '/members/invites', table: /기한이 남은 초대/ },
    { path: '/audit-logs/seals', table: /일일 기록 목록/ },
    // 열은 다섯이다. 확인 결과는 작업 칸 안의 아래 줄에, IP 주소·사유는 [자세히]에 있다
    { path: '/audit-logs', table: /감사 로그 기록/ },
  ];
  for (const screen of screens) {
    test(screen.path, async ({ page }) => {
      await openLoggedIn(page, screen.path, { reauthenticated: true });
      await expect(
        page.getByRole('table', { name: screen.table }).getByRole('row').nth(1),
      ).toBeVisible();
      await widenDates(page);
      expect(await overflowsOf(page)).toEqual([]);
    });
  }

  test('IP 규칙의 만료 시각은 날짜와 시각 사이에서만 줄을 바꾼다', async ({ page }) => {
    await openLoggedIn(page, '/access-rules', { reauthenticated: true });
    const table = page.getByRole('table', { name: /IP 규칙/ });
    await expect(table.getByRole('row').nth(1)).toBeVisible();
    await widenDates(page);
    const until = (await measureColumn(table, '만료')).filter(({ text }) => text.endsWith('까지'));
    expect(until.length).toBeGreaterThan(0);
    for (const { text, lines } of until) {
      expect(text.replace(/\u00a0/g, '_')).toMatch(/\d{4}\._12\._28\. (오전|오후)_12:48까지$/);
      expect(lines, `만료: ${text}`).toBeLessThanOrEqual(2);
    }
  });
});

test.describe('320px에서 정렬 목록의 글 칸이 읽을 수 있는 폭을 지킨다', () => {
  // 편집 링크·버튼과 한 줄에 서느라 글 칸이 눌리면 글이 한 글자씩 접힌다. 자리가 모자라면 링크·버튼이 다음 줄로 간다
  for (const path of ['/popup-zone', '/board-settings']) {
    test(path, async ({ page }) => {
      await page.setViewportSize({ width: 320, height: 800 });
      await openLoggedIn(page, path);
      const texts = page
        .getByRole('main')
        .getByRole('listitem')
        .filter({ has: page.locator('strong') })
        .locator('span:has(> strong), span:has(> span > strong)');
      await expect(texts.first()).toBeVisible();
      await page.evaluate(() => document.fonts.ready.then(() => undefined));

      // 글 칸의 줄마다(제목, 주소·기간, 그 밖의 정보) 잰다
      const rows = await measure(
        page.getByRole('main').locator('li strong, li strong ~ span, li span:has(> strong) ~ span'),
      );
      expect(rows.length).toBeGreaterThan(0);
      for (const { text, lines } of rows) {
        expect(text.length / lines, `한 줄의 글자 수: ${text}`).toBeGreaterThanOrEqual(
          Math.min(text.length, 5),
        );
      }
      for (const { text, width } of await measure(texts)) {
        expect(width, `글 칸의 폭: ${text}`).toBeGreaterThanOrEqual(128);
      }
      expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(
        320,
      );
    });
  }
});
