import { type Page, expect, test } from '@playwright/test';
import {
  type Theme,
  expectNoHorizontalScroll,
  expectNoViolations,
  main,
  open,
  openForAxe,
  tabTo,
  watch,
} from './helpers.ts';

/*
 * 첫 화면의 팝업존: 공지 팝업을 대신하는, 처음부터 화면 배치 안에 있는 공지 영역.
 * 처음 상태에서 게시 중인 한국어 공지는 3건이다(예정 1건, 종료 1건, 영어 1건은 보이지 않는다).
 */

/** 팝업존 영역. axe를 돌리는 테스트에서는 역할 대신 CSS로 고른다 */
const zone = (page: Page) => page.locator('[data-site-popup-slot] section');
const position = (page: Page) => zone(page).locator('[data-kasl-carousel-position]');
/** 알림 영역: 순서 글("2 / 3")에만 있다. 카드 본문과 펼친 글은 그 밖이다 */
const live = (page: Page) => zone(page).locator('[aria-live]');
const button = (page: Page, name: string) => zone(page).getByRole('button', { name, exact: true });

test.describe('화면 구조', () => {
  test('공지가 여러 건일 때: 제목, 정지·이전·다음, 순서, 전체 보기', async ({ page }) => {
    await open(page, '/');

    await expect(zone(page)).toMatchAriaSnapshot(`
      - heading "알림" [level=2]
      - button "자동 넘김 정지"
      - button "이전"
      - button "다음"
      - paragraph: 1 / 3
      - group "1 / 3":
        - link /봄 행사 포스터.*봄 행사 안내/:
          - img /봄 행사 포스터/
          - strong: 봄 행사 안내
        - button "이미지 내용 글로 보기" [expanded=false]
      - button "알림 전체 보기"
    `);
  });
});

test('숨긴 카드도 같은 자리를 차지하고, 보이지도 읽히지도 않는다', async ({ page }) => {
  await open(page, '/');
  const cards = zone(page).locator('.site-popup-slides > *');
  await expect(cards).toHaveCount(3);
  await expect(cards.locator('xpath=self::*[@hidden]')).toHaveCount(2);

  // 첫 화면의 HTML과 같은 규칙으로 그린 뒤 브라우저가 계산한 값을 본다
  const shapes = await cards.evaluateAll((elements) =>
    elements.map((element) => {
      const style = getComputedStyle(element);
      return {
        hidden: element.hasAttribute('hidden'),
        display: style.display,
        flexDirection: style.flexDirection,
        visibility: style.visibility,
        height: element.getBoundingClientRect().height,
        cell: element.parentElement!.getBoundingClientRect().height,
      };
    }),
  );
  const shown = shapes.filter((shape) => !shape.hidden);
  expect(shown).toHaveLength(1);
  for (const shape of shapes) {
    // Tailwind의 `[hidden] { display: none !important }`가 이기면 높이가 0이 된다
    expect(shape.height).toBeGreaterThan(0);
    // 모든 카드가 겹친 칸 하나의 높이를 그대로 차지한다
    expect(shape.height).toBe(shape.cell);
    // 숨긴 카드의 배치가 보이는 카드와 같다(`PopupZoneSlot`의 `card` 클래스와 `public.css`의 규칙이 어긋나지 않는다)
    expect({ display: shape.display, flexDirection: shape.flexDirection }).toEqual({
      display: shown[0]!.display,
      flexDirection: shown[0]!.flexDirection,
    });
    expect(shape.visibility).toBe(shape.hidden ? 'hidden' : 'visible');
  }
  // 숨긴 카드는 접근성 트리에도 없다
  await expect(zone(page).getByRole('group')).toHaveCount(1);
});

test.describe('사이트의 스타일이 카드에 visibility를 주어도', () => {
  // 사이트 스타일시트를 흉내 내어 넣는다. 공개 화면의 CSP는 인라인 스타일을 막으므로 이 검사에서만 건너뛴다
  test.use({ bypassCSP: true });

  test('숨긴 카드는 드러나지 않는다 (층 없는 규칙은 base 층의 !important에 진다)', async ({
    page,
  }) => {
    await open(page, '/');
    await page.addStyleTag({ content: '.site-popup-slides > * { visibility: visible }' });

    await expect(zone(page).getByRole('group')).toHaveCount(1);
    const visible = await zone(page)
      .locator('.site-popup-slides > *')
      .evaluateAll(
        (elements) =>
          elements.filter((element) => getComputedStyle(element).visibility === 'visible').length,
      );
    expect(visible).toBe(1);
  });
});

test('페이지를 열 때 화면을 가리는 대화상자가 없다 (KWCAG 7.2.1)', async ({ page }) => {
  await open(page, '/');

  await expect(page.getByRole('dialog')).toHaveCount(0);
  await expect(page.getByRole('alertdialog')).toHaveCount(0);
  // 팝업존은 배치 안에 있다: 제목(머리글 아래)과 "둘러보기" 사이에 놓인다
  const order = await page.evaluate(() =>
    [...document.querySelectorAll('main h1, main h2')].map((heading) => heading.textContent),
  );
  expect(order).toEqual(['홈', '알림', '둘러보기', '공지사항']);
});

test('키보드만으로: 정지, 이전, 다음, 전체 보기', async ({ page }) => {
  await open(page, '/');
  // 자동으로 넘어가는 동안에는 화면 낭독기에 읽히지 않는다
  await expect(live(page)).toHaveAttribute('aria-live', 'off');

  // 초점이 안으로 들어오면 멈추고, 그때부터 바뀐 내용을 읽는다
  await tabTo(page, button(page, '자동 넘김 정지'));
  await expect(live(page)).toHaveAttribute('aria-live', 'polite');
  await page.keyboard.press('Enter');
  await expect(button(page, '자동 넘김 시작')).toBeFocused();

  await tabTo(page, button(page, '다음'));
  await page.keyboard.press('Enter');
  await expect(position(page)).toHaveText('2 / 3');
  await expect(zone(page).getByRole('link', { name: /여름 강좌 접수 안내/ })).toBeVisible();
  await page.keyboard.press('Enter');
  await expect(position(page)).toHaveText('3 / 3');
  // 새 창으로 열리는 공지에는 알림이 붙는다
  await expect(zone(page).getByRole('link', { name: /시설 점검 안내.*새 창/ })).toHaveAttribute(
    'target',
    '_blank',
  );
  // 끝에서 다음은 처음으로 돌아간다
  await page.keyboard.press('Enter');
  await expect(position(page)).toHaveText('1 / 3');

  await tabTo(page, button(page, '이전'), 'Shift+Tab');
  await page.keyboard.press('Enter');
  await expect(position(page)).toHaveText('3 / 3');

  // 전체 보기: 모든 공지를 목록으로
  await tabTo(page, button(page, '알림 전체 보기'));
  await page.keyboard.press('Enter');
  await expect(button(page, '알림 전체 보기')).toHaveAttribute('aria-expanded', 'true');
  const all = zone(page).getByRole('list').getByRole('link');
  await expect(all).toHaveCount(3);
  await expect(all.first()).toHaveText('봄 행사 안내');
  // 목록은 항목마다 제목과 짧은 글, 이미지 내용을 보인다
  const first = zone(page).getByRole('list').getByRole('listitem').first();
  await expect(first).toContainText('4월 12일(토) 오전 10시, 잔디 광장');
  await expect(zone(page).getByRole('list').getByRole('listitem').nth(1)).toContainText(
    '여름 강좌 접수를 7월 1일부터 받습니다.',
  );
});

test.describe('포스터 카드: 이미지 내용을 글로 읽는다 (WCAG 1.4.5·2.2.2)', () => {
  const toggle = (page: Page) => button(page, '이미지 내용 글로 보기');
  const panel = (page: Page) => zone(page).getByRole('dialog', { name: '이미지 내용' });
  const card = (page: Page) => zone(page).getByRole('group', { name: '1 / 3' });
  /** 카드를 스크롤해야 하는 긴 글로 바꾼다 */
  const lengthen = (page: Page) =>
    zone(page)
      .locator('[data-kasl-text-alternative]')
      .first()
      .evaluate((element) => {
        element.textContent = Array.from({ length: 60 }, (_, line) => `${line + 1}번째 순서`).join(
          '\n',
        );
      });

  test('제목이 늘 보이고, 버튼은 링크 밖에 있으며 링크 이름에 이미지 내용이 들어가지 않는다', async ({
    page,
  }) => {
    await open(page, '/');
    await expect(card(page).getByText('봄 행사 안내', { exact: true })).toBeVisible();
    const link = card(page).getByRole('link');
    await expect(link).not.toContainText('잔디 광장');
    await expect(link.locator('button')).toHaveCount(0);
    await expect(card(page).getByText(/잔디 광장/)).toBeHidden();
    // 버튼은 24px 이상 (WCAG 2.5.8)
    const box = await toggle(page).boundingBox();
    expect(box?.height).toBeGreaterThanOrEqual(24);
  });

  test('버튼은 이미지의 오른쪽 아래에 있고, 열어도 카드와 아래 내용의 자리가 그대로다', async ({
    page,
  }) => {
    for (const width of [1280, 320]) {
      await page.setViewportSize({ width, height: 900 });
      await open(page, '/');
      await expect(toggle(page)).toHaveText('글로 보기');
      // 이미지는 상자 안에 통째로 보여 양옆이 비어 있다. 그림이 그려진 자리를 본다
      const image = await card(page)
        .getByRole('img')
        .evaluate(async (element: HTMLImageElement) => {
          await element.decode();
          const rect = element.getBoundingClientRect();
          const scale = Math.min(
            rect.width / element.naturalWidth,
            rect.height / element.naturalHeight,
          );
          const [width, height] = [element.naturalWidth * scale, element.naturalHeight * scale];
          return {
            x: rect.x + (rect.width - width) / 2,
            y: rect.y + (rect.height - height) / 2,
            width,
            height,
          };
        });
      const box = (await toggle(page).boundingBox())!;
      const right = image.x + image.width - (box.x + box.width);
      const bottom = image.y + image.height - (box.y + box.height);
      expect(right, `${width}px: 오른쪽 여백`).toBeGreaterThanOrEqual(0);
      expect(right, `${width}px: 오른쪽 여백`).toBeLessThan(16);
      expect(bottom, `${width}px: 아래 여백`).toBeGreaterThanOrEqual(0);
      expect(bottom, `${width}px: 아래 여백`).toBeLessThan(16);

      const places = () =>
        page.evaluate(() =>
          [
            ...document.querySelectorAll('[data-site-popup-slot] section, [data-kasl-popup-card]'),
            ...document.querySelectorAll('main h2'),
          ].map((element) => {
            const rect = element.getBoundingClientRect();
            return [Math.round(rect.top + window.scrollY), Math.round(rect.height)];
          }),
        );
      const before = await places();
      await lengthen(page);
      await toggle(page).click();
      await expect(panel(page)).toBeVisible();
      expect(await places(), `${width}px`).toEqual(before);
      await expectNoHorizontalScroll(page);
      // 덮은 상자가 카드와 같은 자리다
      const [cover, base] = [await panel(page).boundingBox(), await card(page).boundingBox()];
      expect(Math.round(cover!.height)).toBe(Math.round(base!.height));
      expect(Math.round(cover!.width)).toBe(Math.round(base!.width));
    }
  });

  test('키보드: 열면 그 자리에서 스크롤되고, 가려진 링크에는 초점이 가지 않으며, Esc로 닫으면 버튼으로 돌아간다', async ({
    page,
  }) => {
    await open(page, '/');
    await tabTo(page, toggle(page));
    await lengthen(page);
    await page.keyboard.press('Enter');
    await expect(panel(page)).toBeFocused();
    const scrolled = () => panel(page).evaluate((element) => element.scrollTop);
    expect(await scrolled()).toBe(0);
    await page.keyboard.press('PageDown');
    await expect.poll(scrolled).toBeGreaterThan(20);

    // [닫기]는 스크롤해도 상자 안에 보인다. 그 다음은 카드 밖이다
    const close = panel(page).getByRole('button', { name: '닫기' });
    await page.keyboard.press('Tab');
    await expect(close).toBeFocused();
    await expect(close).toBeInViewport({ ratio: 1 });
    await page.keyboard.press('Tab');
    await expect(button(page, '알림 전체 보기')).toBeFocused();
    await page.keyboard.press('Shift+Tab');
    await expect(close).toBeFocused();

    await page.keyboard.press('Escape');
    await expect(panel(page)).toBeHidden();
    await expect(toggle(page)).toBeFocused();
  });

  test('키보드로 열면 글이 보이고, 연 동안은 초점이 밖으로 나가도 넘기지 않는다', async ({
    page,
  }) => {
    await open(page, '/');
    await expect(zone(page)).toHaveAttribute('data-rotating', '');

    // 버튼에 초점이 있는 동안 멈춘다
    await tabTo(page, toggle(page));
    await expect(zone(page)).not.toHaveAttribute('data-rotating');
    await page.keyboard.press('Enter');
    await expect(panel(page).getByText(/4월 12일\(토\) 오전 10시, 잔디 광장/)).toBeVisible();
    // 연 글은 알림 영역 밖이라 저절로 읽히지 않는다
    await expect(live(page)).toHaveCount(1);
    await expect(zone(page).locator('[aria-live] [data-kasl-text-alternative]')).toHaveCount(0);

    // 초점을 영역 밖으로 옮겨도 연 동안은 멈춰 있다
    await main(page).getByRole('heading', { level: 2, name: '둘러보기' }).click();
    await expect(panel(page)).toBeVisible();
    await expect(panel(page)).not.toBeFocused();
    await expect(zone(page)).not.toHaveAttribute('data-rotating');
    await expect(live(page)).toHaveAttribute('aria-live', 'polite');
    await expect(position(page)).toHaveText('1 / 3');

    // 닫으면 다시 넘긴다(초점·마우스가 밖에 있을 때)
    await panel(page).getByRole('button', { name: '닫기' }).click();
    await expect(toggle(page)).toHaveAttribute('aria-expanded', 'false');
    await main(page).getByRole('heading', { level: 2, name: '둘러보기' }).click();
    await expect(zone(page)).toHaveAttribute('data-rotating', '');
  });

  test('연 채 다음 카드로 넘기면 닫히고 초점은 누른 버튼에 남는다', async ({ page }) => {
    await open(page, '/');
    await toggle(page).click();
    await expect(panel(page)).toBeVisible();

    await button(page, '다음').click();
    await button(page, '이전').click();

    await expect(toggle(page)).toHaveAttribute('aria-expanded', 'false');
    await expect(panel(page)).toBeHidden();
  });

  test.describe('글자를 두 배로 키우고 Windows 대비 테마를 써도', () => {
    // 글자 크기를 바꾸는 스타일을 넣는다. 공개 화면의 CSP는 인라인 스타일을 막으므로 이 검사에서만 건너뛴다
    test.use({ bypassCSP: true, forcedColors: 'active' });

    test('버튼과 덮은 상자가 화면 폭을 넘지 않고 테두리로 구분된다', async ({ page }) => {
      await page.setViewportSize({ width: 320, height: 800 });
      await open(page, '/');
      await page.addStyleTag({ content: 'html { font-size: 200% }' });
      const inside = async (target: ReturnType<typeof toggle>) => {
        const [box, base] = [await target.boundingBox(), await card(page).boundingBox()];
        expect(box!.x).toBeGreaterThanOrEqual(base!.x - 1);
        expect(box!.x + box!.width).toBeLessThanOrEqual(base!.x + base!.width + 1);
        expect(
          await target.evaluate((element) => {
            const style = getComputedStyle(element);
            return (
              style.borderTopStyle === 'solid' && style.borderTopColor !== style.backgroundColor
            );
          }),
        ).toBe(true);
      };
      await inside(toggle(page));
      await toggle(page).click();
      await inside(panel(page));
      await inside(panel(page).getByRole('button', { name: '닫기' }));
      await expectNoHorizontalScroll(page);
    });
  });
});

test('공지를 누르면 그 주소로 간다(사이트 안의 주소는 화면 안 이동)', async ({ page }) => {
  const problems = watch(page);
  await open(page, '/');
  await button(page, '자동 넘김 정지').click();

  await zone(page)
    .getByRole('link', { name: /봄 행사 포스터: 잔디밭에 선 세 사람과 해/ })
    .click();

  await expect(page).toHaveURL(/\/example-posts\/24$/);
  await expect(
    page.getByRole('heading', { level: 1, name: '봄 행사 안내', exact: true }),
  ).toBeFocused();
  expect(problems.errors).toEqual([]);
});

test('공지가 한 건이면 넘김 버튼을 그리지 않는다', async ({ page }) => {
  await open(page, '/', { popupZone: 'single' });

  await expect(zone(page).getByRole('heading', { name: '알림' })).toBeVisible();
  // 포스터 카드의 "글로 보기"만 있다
  await expect(zone(page).getByRole('button')).toHaveCount(1);
  await expect(button(page, '이미지 내용 글로 보기')).toBeVisible();
});

test.describe('잡아 둔 자리', () => {
  // 공지가 늦게 오거나 없어도 아래 내용이 밀리지 않게 높이를 미리 잡아 둔다. 그 자리가 빈 채 남지 않는지도 함께 본다
  const STATES = ['empty', 'single', 'text', 'texts', undefined] as const;
  const next = (page: Page) => main(page).getByRole('heading', { level: 2, name: '둘러보기' });

  for (const width of [1440, 768, 320]) {
    test(`공지의 모양과 관계없이 아래 내용의 자리가 같고, 자리 안에 빈 곳이 없다 (${width}px)`, async ({
      page,
    }) => {
      await page.setViewportSize({ width, height: 900 });
      const tops: number[] = [];
      for (const popupZone of STATES) {
        await open(page, '/', popupZone === undefined ? {} : { popupZone });
        await expect(next(page)).toBeVisible();
        const box = await page.evaluate(() => {
          const slot = document.querySelector('[data-site-popup-slot]')!;
          const notice = slot.querySelector('section');
          const bottomsOf = (elements: Iterable<Element>) =>
            [...elements]
              .filter((element) => element.checkVisibility())
              .map((element) => element.getBoundingClientRect().bottom);
          const heading = [...document.querySelectorAll('main h2')].find(
            (element) => element.textContent === '둘러보기',
          )!;
          return {
            // 공지 상자 안: 마지막 내용의 끝과 상자의 끝 사이(안쪽 여백 포함)
            inner:
              notice === null
                ? 0
                : notice.getBoundingClientRect().bottom -
                  Math.max(...bottomsOf(notice.querySelectorAll('p, a, img, button'))),
            // 보이는 내용의 끝과 자리의 끝 사이
            rest:
              slot.getBoundingClientRect().bottom -
              Math.max(...bottomsOf(slot.querySelectorAll('*'))),
            top: Math.round(heading.getBoundingClientRect().top + window.scrollY),
          };
        });
        expect(box.rest, `${popupZone ?? '여러 장'}: 자리 아래의 빈 곳`).toBeLessThan(2);
        expect(box.inner, `${popupZone ?? '여러 장'}: 공지 상자 안의 빈 곳`).toBeLessThan(100);
        tops.push(box.top);
      }
      expect(new Set(tops).size, `"둘러보기"의 자리: ${tops.join(', ')}`).toBe(1);
    });
  }

  test('글만 있는 공지 하나면 남은 자리에 공지가 없을 때의 내용을 함께 보인다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1440, height: 900 });
    await open(page, '/', { popupZone: 'text' });

    await expect(zone(page).getByText('여름 강좌 접수 안내', { exact: true })).toBeVisible();
    await expect(main(page).getByText('어서 오세요')).toBeVisible();
    // 함께 보이는 글이 공지가 없다고 말하지 않는다
    await expect(page.locator('[data-site-popup-slot]')).not.toContainText('없습니다');
  });
});

test('공지가 없으면 팝업존 영역을 그리지 않는다', async ({ page }) => {
  await open(page, '/', { popupZone: 'empty' });

  await expect(zone(page)).toHaveCount(0);
  await expect(main(page).getByText('어서 오세요')).toBeVisible();
});

test('영어판에는 영어 공지만 보인다', async ({ page }) => {
  await open(page, '/en');

  await expect(zone(page).getByRole('heading', { name: 'Notices' })).toBeVisible();
  await expect(zone(page).getByRole('link', { name: /Opening hours/ })).toHaveAttribute(
    'href',
    '/en/example-posts',
  );
});

test.describe('움직임 줄이기', () => {
  test.use({ reducedMotion: 'reduce' });

  test('자동으로 넘기지 않는다(시작을 누르면 넘긴다)', async ({ page }) => {
    await open(page, '/');

    await expect(button(page, '자동 넘김 시작')).toBeVisible();
    await expect(live(page)).toHaveAttribute('aria-live', 'polite');
    await expect(zone(page)).not.toHaveAttribute('data-rotating');
  });
});

test.describe('접근성 검사 (axe)', () => {
  for (const theme of ['light', 'dark'] satisfies Theme[]) {
    test(`전체 보기를 펼친 팝업존 (${theme})`, async ({ page }) => {
      await openForAxe(page, '/', theme, {}, '[data-site-popup-slot] h2');
      await page.getByRole('button', { name: '알림 전체 보기' }).click();
      await page.waitForFunction(
        () => document.querySelector('[data-site-popup-slot] [aria-expanded="true"]') !== null,
      );
      await expectNoViolations(page);
    });

    test(`이미지 내용을 펼친 팝업존 (${theme})`, async ({ page }) => {
      await openForAxe(page, '/', theme, {}, '[data-site-popup-slot] h2');
      await page.getByRole('button', { name: '이미지 내용 글로 보기' }).click();
      await page.waitForFunction(
        () =>
          document.querySelector('[data-site-popup-slot] [data-kasl-text-alternative]') !== null &&
          !document
            .querySelector('[data-site-popup-slot] [data-kasl-text-alternative]')!
            .closest('[hidden]'),
      );
      await expectNoViolations(page);
    });
  }
});
