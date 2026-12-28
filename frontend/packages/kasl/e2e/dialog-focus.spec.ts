import { type Locator, type Page, expect, test } from '@playwright/test';
import { LOCALHOST, openLoggedIn } from './auth-helpers.ts';
import { openPicker, searchBox } from './picker-helpers.ts';
import { chooseOption } from './select-helpers.ts';

/*
 * 아래에 붙인 버튼 줄이 있는 대화상자에서 초점을 받은 요소가 그 줄이나 창 밖에 가려지지 않는지(WCAG 2.4.11) 본다.
 * 열었을 때의 첫 초점, Tab과 Shift+Tab으로 옮긴 초점을 모두 본다. 640×360은 1280×720 창을 200%로, 320px 폭은 1280px 창을 400%로
 * 확대한 크기다. 버튼 줄은 낮은 창(대화상자마다 20rem이나 30rem)에서는 붙지 않으므로, 붙는 높이와 붙지 않는 높이를 함께 본다.
 */

test.use({ baseURL: LOCALHOST });

const main = (page: Page) => page.getByRole('main');
const SMALL = [
  { width: 640, height: 360 },
  { width: 320, height: 360 },
  { width: 320, height: 568 },
  { width: 320, height: 256 },
] as const;
const sizeName = ({ width, height }: { width: number; height: number }) =>
  `${String(width)}×${String(height)}`;

/** 초점을 받은 요소가 가려졌으면 그 까닭. 위·가운데·아래를 본다(위아래 끝의 1px은 반올림으로 걸칠 수 있어 뺀다) */
const covered = (page: Page): Promise<string | null> =>
  page.evaluate(async () => {
    // 브라우저가 미룬 초점 스크롤까지 끝난 뒤에 본다
    await new Promise((done) => requestAnimationFrame(() => requestAnimationFrame(done)));
    const element = document.activeElement;
    if (element === null || element === document.body) return '초점이 없다';
    const text = (element.getAttribute('aria-label') ?? element.textContent).trim().slice(0, 30);
    const name = `${element.tagName.toLowerCase()}[${element.getAttribute('name') ?? element.getAttribute('type') ?? ''}] ${text}`;
    const { left, width, top, bottom } = element.getBoundingClientRect();
    // 보이는 자리보다 큰 칸(낮은 창의 여러 줄 칸)은 위쪽만 보일 수 있다
    const tall = bottom - top > window.innerHeight / 2;
    for (const y of tall ? [top + 2] : [top + 2, (top + bottom) / 2, bottom - 2]) {
      const shown = document.elementFromPoint(left + width / 2, y);
      if (shown === null) return `${name}: 창 밖에 있다 (${String(Math.round(y))}px)`;
      // 넓은 요소의 가운데에 겹쳐 그린 아이콘·레이블은 같은 상자 안의 것이다. 대화상자의 버튼 줄과 뒤 화면만 가린 것으로 본다
      const inFooter = shown.closest('[data-kasl-dialog-actions]');
      if (inFooter !== null && !inFooter.contains(element)) return `${name}: 버튼 줄에 가렸다`;
      if (shown.closest('[role="dialog"],[role="alertdialog"]') === null) {
        return `${name}: 대화상자의 보이는 부분 밖에 있다`;
      }
    }
    return null;
  });

/** 첫 초점부터 대화상자를 한 바퀴 돌며 가려진 요소를 모은다 */
async function coveredOnWalk(page: Page, limit = 40): Promise<string[]> {
  const found: string[] = [];
  const check = async (step: string) => {
    const reason = await covered(page);
    if (reason !== null) found.push(`${step} ${reason}`);
  };
  await check('처음:');
  for (const key of ['Tab', 'Shift+Tab']) {
    for (let press = 1; press <= limit; press += 1) {
      await page.keyboard.press(key);
      await check(`${key} ${String(press)}번:`);
    }
  }
  return found;
}

const FINDERS: {
  name: string;
  path: string;
  open: (page: Page) => Promise<Locator>;
  words: string;
}[] = [
  {
    name: '정보주체 찾기(여러 사람)',
    path: '/data-subject-picker',
    open: (page) =>
      openPicker(
        page,
        main(page).getByRole('group', { name: '제공한 사람', exact: true }),
        '정보주체 찾기',
      ),
    words: 'example.com',
  },
  {
    name: '정보주체 찾기(한 사람)',
    path: '/data-subject-picker',
    open: (page) =>
      openPicker(
        page,
        main(page).getByRole('group', { name: '한 사람만 고르기', exact: true }),
        '정보주체 찾기',
      ),
    words: 'example.com',
  },
  {
    name: '보류할 회원 찾기',
    path: '/retention-holds/new',
    open: async (page) => {
      await chooseOption(main(page).getByRole('combobox', { name: /대상의 종류/ }), 'member');
      return openPicker(page, main(page), '회원 찾기');
    },
    words: 'example',
  },
  {
    name: '기관 요청의 글 찾기',
    path: '/legal-requests/new',
    open: async (page) => {
      await chooseOption(main(page).getByRole('combobox', { name: /^글 종류/ }), 'member-post');
      return openPicker(page, main(page), '회원 글 찾기');
    },
    words: '견본',
  },
  {
    name: '신고 대상 글 찾기',
    path: '/reports/agency',
    open: async (page) => {
      await chooseOption(main(page).getByRole('combobox', { name: /^글 종류/ }), 'member-post');
      return openPicker(page, main(page), '회원 글 찾기');
    },
    words: '견본',
  },
];

for (const size of SMALL) {
  test.describe(`찾기 대화상자(${sizeName(size)})`, () => {
    for (const finder of FINDERS) {
      test(`${finder.name}: 열 때와 검색한 뒤에 초점을 받은 요소가 가려지지 않고, 자리가 있으면 검색 결과의 수도 보인다`, async ({
        page,
      }) => {
        await page.setViewportSize(size);
        await openLoggedIn(page, finder.path, { reauthenticated: true });
        const dialog = await finder.open(page);
        expect(await covered(page)).toBeNull();
        expect(await coveredOnWalk(page, 12)).toEqual([]);

        await searchBox(dialog).focus();
        await searchBox(dialog).fill(finder.words);
        await page.keyboard.press('Enter');
        const status = dialog.locator('[data-kasl-picker-status]');
        await expect(status).toHaveText(/^\d+건을 찾았습니다\.$/);
        // 초점은 검색어에 그대로 있고, 결과가 나온 것을 화면에서도 알 수 있다. 검색어부터 결과 수까지가 보이는 높이보다 길면 초점이 먼저다
        await expect(searchBox(dialog)).toBeFocused();
        await expect
          .poll(() =>
            status.evaluate((line) => {
              const { left, top, bottom } = line.getBoundingClientRect();
              const seen = [top + 2, bottom - 2].every((y) =>
                line.contains(document.elementFromPoint(left + 4, y)),
              );
              if (seen) return 'seen';
              const actions = document.querySelector('[data-kasl-dialog-actions]');
              const pinned = actions !== null && getComputedStyle(actions).position === 'sticky';
              const room =
                window.innerHeight - (pinned ? actions.getBoundingClientRect().height : 0);
              const query = document.activeElement?.getBoundingClientRect().top ?? 0;
              // 창 둘레의 여백과 초점 표시의 간격(px)
              return bottom - query > room - 40 ? 'too tall' : 'covered';
            }),
          )
          .toMatch(size.width > 320 || size.height > 360 ? /^seen$/ : /^(seen|too tall)$/);
        expect(await covered(page)).toBeNull();
        expect(await coveredOnWalk(page, 30)).toEqual([]);
      });
    }
  });
}

/** 찾기가 아닌, 버튼 줄을 아래에 붙인 대화상자 */
const PINNED: { name: string; path: string; open: (page: Page) => Promise<void> }[] = [
  {
    name: '홈페이지 게시 기록',
    path: '/privacy-incidents/1',
    open: async (page) => {
      await main(page).getByRole('button', { name: '홈페이지 게시 기록' }).click();
      const dialog = page.getByRole('dialog', { name: '홈페이지 게시 기록' });
      await dialog.getByRole('radio', { name: /^다른 글을 게시함/ }).check();
    },
  },
  {
    name: '회원 강제 탈퇴',
    path: '/members/1',
    open: async (page) => {
      await main(page).getByRole('tab', { name: '회원 조치' }).click();
      await main(page).getByRole('button', { name: '강제 탈퇴' }).click();
      await expect(page.locator('[role="dialog"],[role="alertdialog"]')).toBeVisible();
    },
  },
];

for (const size of [...SMALL, { width: 640, height: 480 }]) {
  test.describe(`버튼 줄을 붙인 대화상자(${sizeName(size)})`, () => {
    for (const target of PINNED) {
      test(`${target.name}: 초점을 받은 요소가 가려지지 않는다`, async ({ page }) => {
        await page.setViewportSize(size);
        await openLoggedIn(page, target.path, { reauthenticated: true });
        await target.open(page);
        expect(await coveredOnWalk(page, 24)).toEqual([]);
      });
    }
  });
}
