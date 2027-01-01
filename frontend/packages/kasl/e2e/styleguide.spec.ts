import { type Page, expect, test } from '@playwright/test';
import {
  expandMenuGroups,
  h1,
  menuGroupsShown,
  menuLink,
  openLoggedIn,
  tabTo,
} from './auth-helpers.ts';
import { expectNoViolations } from './axe.ts';
import { type ColorTools, installColorTools } from './color-tools.ts';
import {
  expectForcedStateMark,
  expectNoForcedStateMark,
  expectNormalFill,
} from './forced-colors.ts';

type Theme = 'light' | 'dark';

/** 저장된 테마 선택으로 스타일 가이드를 연다 (운영에서는 <head>의 인라인 스크립트가 같은 키를 읽는다) */
async function openStyleGuide(page: Page, theme: Theme = 'light', path = '/'): Promise<void> {
  await page.addInitScript((choice) => {
    window.localStorage.setItem('kasl-admin-theme', choice);
  }, theme);
  await page.goto(path);
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  // Windows 대비 테마에서는 사용자 선택을 적용하지 않는다(그 설정이 이긴다)
  const forcedColors = await page.evaluate(() => matchMedia('(forced-colors: active)').matches);
  if (forcedColors) await expect(page.locator('html')).not.toHaveAttribute('data-theme');
  else await expect(page.locator('html')).toHaveAttribute('data-theme', theme);
}

const liveRegion = (page: Page) => page.locator('[data-kasl-live] [role="status"]');

test.describe('axe 접근성 검사 (위반 0건)', () => {
  for (const theme of ['light', 'dark'] as const) {
    test(`${theme} 테마: 모든 부품을 펼쳐 놓은 화면`, async ({ page }) => {
      await openStyleGuide(page, theme);

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 확인 대화상자가 열린 상태`, async ({ page }) => {
      await openStyleGuide(page, theme);
      await page.getByRole('button', { name: '영구 삭제 확인 열기' }).click();
      await expect(page.getByRole('alertdialog')).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 사유 입력 대화상자에 오류가 보이는 상태`, async ({ page }) => {
      await openStyleGuide(page, theme);
      await page.getByRole('button', { name: '사유 입력 열기' }).click();
      await page.getByRole('button', { name: '다운로드' }).click();
      await expect(page.getByText(/^사유를 입력해 주세요\./)).toBeVisible();

      await expectNoViolations(page);
    });

    test(`${theme} 테마: 폼 오류, 상태 줄의 오류, 행 동작 메뉴, 알림이 보이는 상태`, async ({
      page,
    }) => {
      await openStyleGuide(page, theme);
      await page.getByRole('button', { name: '저장', exact: true }).last().click();
      await expect(page.getByText('이름을 입력해 주세요.')).toBeVisible();
      await page.getByRole('button', { name: '상태 줄이 있는 저장' }).click();
      await expect(
        page.getByText('저장하지 못했습니다: 연결을 확인하고 다시 시도해 주세요.').first(),
      ).toBeVisible();
      await page.getByRole('button', { name: '저장 알림 보내기' }).click();
      await page.getByRole('button', { name: '1월 정기 모임 안내 관리' }).click();
      await expect(page.getByRole('menu')).toBeVisible();

      await expectNoViolations(page);
    });
  }

  // Playwright의 Firefox 빌드는 이름으로 찾은 요소의 `ariaLabelledByElements`를 axe가 다시 읽으면 페이지가 죽는다.
  // `src/testing/axe.ts`의 `withoutElementReflection`이 막는지 본다. 막지 못하면 "Page crashed"로 실패한다
  test('이름(aria-labelledby)으로 요소를 찾은 뒤에 돌려도, 돌린 뒤에 다시 찾아도 된다', async ({
    page,
  }) => {
    await openStyleGuide(page);
    await expect(page.getByRole('region', { name: '할 일', exact: true })).toBeVisible();

    await expectNoViolations(page);
    await expect(page.getByRole('region', { name: '할 일', exact: true })).toBeVisible();
    await expectNoViolations(page);
  });

  test('대비 증가 설정(prefers-contrast: more)에서도 위반이 없다', async ({ page }) => {
    await page.emulateMedia({ contrast: 'more' });
    await openStyleGuide(page, 'dark');

    await expectNoViolations(page);
  });

  test('좁은 화면(320px)에서 가로 스크롤이 없고 위반이 없다', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await openStyleGuide(page);

    const overflow = await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    );
    expect(overflow).toBeLessThanOrEqual(0);
    await expectNoViolations(page);
  });
});

test.describe('키보드 시나리오', () => {
  test('건너뛰기 링크: 맨 앞에 있고 누르면 초점이 본문으로 간다', async ({ page }) => {
    await openStyleGuide(page);

    await page.keyboard.press('Tab');
    const skip = page.getByRole('link', { name: '본문 바로가기' });
    await expect(skip).toBeFocused();
    await expect(skip).toBeInViewport();
    await page.keyboard.press('Enter');

    await expect(page.getByRole('main')).toBeFocused();
  });

  test('메뉴: 이동하면 제목이 바뀌고 초점이 <h1>으로 가며 지금 위치가 표시된다', async ({
    page,
  }) => {
    await openStyleGuide(page);
    const nav = page.getByRole('navigation', { name: '관리자 메뉴' });
    await expect(nav.getByRole('link', { name: '대시보드' })).toHaveAttribute(
      'aria-current',
      'page',
    );

    await (await menuLink(page, '공지 관리')).focus();
    await page.keyboard.press('Enter');

    await expect(page).toHaveTitle('공지 관리 - 데모문화재단');
    await expect(
      page.getByRole('heading', { level: 1, name: '공지 관리', exact: true }),
    ).toBeFocused();
    await expect(nav.getByRole('link', { name: '공지 관리' })).toHaveAttribute(
      'aria-current',
      'page',
    );
    await expect(nav.getByRole('link', { name: '대시보드' })).not.toHaveAttribute('aria-current');
  });

  test('디스클로저 내비게이션(headless): Enter로 펴고 화살표로 옮기고 Esc로 접는다', async ({
    page,
  }) => {
    await openStyleGuide(page);
    const nav = page.getByRole('navigation', { name: '예시 사이트 메뉴' });
    const about = nav.getByRole('button', { name: '소개' });

    await about.focus();
    await page.keyboard.press('Enter');
    await expect(about).toHaveAttribute('aria-expanded', 'true');
    await page.keyboard.press('ArrowDown');
    await expect(nav.getByRole('link', { name: '인사말' })).toBeFocused();
    await page.keyboard.press('ArrowDown');
    await expect(nav.getByRole('link', { name: '연혁' })).toBeFocused();
    await page.keyboard.press('Escape');

    await expect(about).toHaveAttribute('aria-expanded', 'false');
    await expect(about).toBeFocused();
    await expect(nav.getByRole('link', { name: '인사말' })).toBeHidden();
  });

  test('확인 대화상자: 초점이 취소로 들어가 안에서 돌고, Esc로 닫으면 연 버튼으로 돌아온다', async ({
    page,
  }) => {
    await openStyleGuide(page);
    const opener = page.getByRole('button', { name: '영구 삭제 확인 열기' });

    await opener.focus();
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('alertdialog', { name: '공지 3건을 영구 삭제할까요?' });
    await expect(dialog).toBeVisible();
    await expect(dialog).toHaveAccessibleDescription(/되돌릴 수 없습니다/);
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    await page.keyboard.press('Tab');
    await expect(dialog.getByRole('button', { name: '영구 삭제' })).toBeFocused();
    await page.keyboard.press('Tab');
    await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
    await page.keyboard.press('Shift+Tab');
    await expect(dialog.getByRole('button', { name: '영구 삭제' })).toBeFocused();
    await page.keyboard.press('Escape');

    await expect(dialog).toBeHidden();
    await expect(opener).toBeFocused();
  });

  test('사유 입력: 사유 없이 확인하면 칸 옆에 오류가 나오고 초점이 칸으로 간다', async ({
    page,
  }) => {
    await openStyleGuide(page);
    await page.getByRole('button', { name: '사유 입력 열기' }).focus();
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: '접속 기록 다운로드' });
    const reason = dialog.getByRole('textbox', { name: /사유/ });
    await expect(reason).toBeFocused();

    await dialog.getByRole('button', { name: '다운로드' }).focus();
    await page.keyboard.press('Enter');

    await expect(dialog).toBeVisible();
    await expect(reason).toBeFocused();
    await expect(reason).toHaveAttribute('aria-invalid', 'true');
    await expect(reason).toHaveAccessibleDescription(/사유를 입력해 주세요/);

    await page.keyboard.type('분기 점검 자료 제출');
    await page.keyboard.press('Tab');
    await page.keyboard.press('Tab');
    await page.keyboard.press('Enter');
    await expect(dialog).toBeHidden();
    await expect(page.getByRole('region', { name: '알림', exact: true })).toContainText(
      '다운로드를 시작했습니다. 사유: 분기 점검 자료 제출',
    );
  });

  test('표 정렬: 열 제목 버튼으로 정렬하면 aria-sort와 알림이 바뀌고 초점이 남는다', async ({
    page,
  }) => {
    await openStyleGuide(page);
    const table = page.getByRole('table', { name: /공지 목록/ });
    const header = table.getByRole('columnheader', { name: '제목' });
    const button = header.getByRole('button', { name: '제목' });
    await expect(header).toHaveAttribute('aria-sort', 'none');

    await button.focus();
    await page.keyboard.press('Enter');
    await expect(header).toHaveAttribute('aria-sort', 'ascending');
    await expect(table.getByRole('rowheader').first()).toHaveText(/^(제목)?1월 정기 모임 안내$/);
    await expect(liveRegion(page)).toHaveText(/제목 오름차순으로 정렬했습니다/);

    await page.keyboard.press('Enter');
    await expect(header).toHaveAttribute('aria-sort', 'descending');
    await expect(table.getByRole('rowheader').first()).toHaveText(/^(제목)?12월 정기 모임 안내$/);
    await expect(liveRegion(page)).toHaveText(/제목 내림차순으로 정렬했습니다/);
    await expect(button).toBeFocused();
  });

  for (const theme of ['light', 'dark'] as const) {
    test(`${theme}: 상태 표시는 알약 모양이고, 회색 상태도 마우스를 올린 표 행 위에서 바탕이 보인다`, async ({
      page,
    }) => {
      await openStyleGuide(page, theme);
      await installColorTools(page);
      const table = page.getByRole('table', { name: /공지 목록/ });
      const badge = table.getByText('숨김', { exact: true }).first();
      const row = badge.locator('xpath=ancestor::tr[1]');

      const shape = await badge.evaluate((element) => ({
        radius: parseFloat(getComputedStyle(element).borderTopLeftRadius),
        height: element.getBoundingClientRect().height,
      }));
      expect(shape.radius, '끝이 완전히 둥글어야 합니다').toBeGreaterThanOrEqual(shape.height / 2);

      await row.hover({ position: { x: 4, y: 4 } });
      const drawn = await badge.evaluate(
        (element, container) =>
          (window as unknown as { kaslColorTools: ColorTools }).kaslColorTools.overlay(
            element,
            container as Element,
          ),
        await row.elementHandle(),
      );
      expect(drawn.layered, '겹침 바탕').toBe(true);
      expect(drawn.againstContainer, '마우스를 올린 행 바탕과 달라야 합니다').toBeGreaterThan(1.05);
      expect(drawn.text, '글자와 바탕의 대비').toBeGreaterThanOrEqual(4.5);
    });
  }

  test('표 머리의 정렬 버튼: 마우스 바탕은 반투명 겹침, 40px 높이에 머리 줄 높이는 그대로, 머리 글자는 칸 글자와 줄이 맞는다', async ({
    page,
  }) => {
    await openStyleGuide(page);
    await installColorTools(page);
    const table = page.getByRole('table', { name: /공지 목록/ });
    const header = table.getByRole('columnheader', { name: '제목' });
    const button = header.getByRole('button', { name: '제목' });
    const plain = table.getByRole('columnheader').last();
    const before = await header.boundingBox();

    await button.hover();
    const drawn = await button.evaluate(
      (element, box) =>
        (window as unknown as { kaslColorTools: ColorTools }).kaslColorTools.overlay(element, box),
      await header.elementHandle(),
    );
    expect(drawn.layered, '겹침 바탕').toBe(true);
    expect(drawn.againstContainer, '머리 줄과 다른 바탕').toBeGreaterThan(1.05);
    expect(drawn.text, '글자와 바탕의 대비').toBeGreaterThanOrEqual(4.5);

    const box = await button.boundingBox();
    expect(box?.height).toBeCloseTo(40, 0);
    // 위아래 바깥 여백 -4px라 머리 줄 높이는 정렬 버튼이 없는 머리 칸과 같고, 올려도 바뀌지 않는다
    expect((await header.boundingBox())?.height).toBeCloseTo(before?.height ?? 0, 1);
    expect((await header.boundingBox())?.height).toBeCloseTo(
      (await plain.boundingBox())?.height ?? 0,
      1,
    );
    const sides = await button.evaluate((element) => {
      const style = getComputedStyle(element);
      return { start: style.paddingInlineStart, end: style.paddingInlineEnd };
    });
    expect(sides).toEqual({ start: '12px', end: '6px' });
    // 머리 글자의 시작이 머리 칸의 안쪽 시작(아래 칸 글자와 같은 자리)이다
    const headerStart = await header.evaluate(
      (element) =>
        element.getBoundingClientRect().left +
        Number.parseFloat(getComputedStyle(element).paddingLeft),
    );
    expect((box?.x ?? 0) + 12).toBeCloseTo(headerStart, 0);
  });

  test('표 머리의 정렬 버튼: 좁은 화면에서는 테두리 있는 버튼 모양 그대로다', async ({ page }) => {
    await page.setViewportSize({ width: 600, height: 900 });
    await openStyleGuide(page);
    const table = page.getByRole('table', { name: /공지 목록/ });
    const button = table.getByRole('button', { name: '제목', exact: true });
    await expect(button).toBeVisible();
    const style = await button.evaluate((element) => {
      const computed = getComputedStyle(element);
      return {
        border: computed.borderTopWidth,
        marginStart: computed.marginInlineStart,
        marginTop: computed.marginTop,
        minHeight: computed.minHeight,
        paddingStart: computed.paddingInlineStart,
      };
    });
    expect(style).toEqual({
      border: '1px',
      marginStart: '0px',
      marginTop: '0px',
      minHeight: '32px',
      paddingStart: '8px',
    });
  });

  test('표의 행 동작 메뉴: 화살표·Home·End로 옮기고 Esc로 닫으면 버튼으로 돌아온다', async ({
    page,
  }) => {
    await openStyleGuide(page);
    const table = page.getByRole('table', { name: /공지 목록/ });
    const button = table.getByRole('button', { name: '12월 정기 모임 안내 관리' });

    await button.focus();
    await page.keyboard.press('Enter');
    const menu = page.getByRole('menu', { name: '12월 정기 모임 안내 관리' });
    await expect(menu.getByRole('menuitem', { name: '수정' })).toBeFocused();
    await page.keyboard.press('ArrowDown');
    await expect(menu.getByRole('menuitem', { name: '숨김' })).toBeFocused();
    await page.keyboard.press('End');
    await expect(menu.getByRole('menuitem', { name: /휴지통으로/ })).toBeFocused();
    await page.keyboard.press('Home');
    await expect(menu.getByRole('menuitem', { name: '수정' })).toBeFocused();
    await page.keyboard.press('Escape');

    await expect(menu).toBeHidden();
    await expect(button).toBeFocused();
  });

  test('표의 쪽 이동과 선택: 쪽을 바꿔도 초점이 남고, 고른 수가 글자로 보인다', async ({
    page,
  }) => {
    await openStyleGuide(page);
    const table = page.getByRole('table', { name: /공지 목록/ });
    const pages = page.getByRole('navigation', { name: '페이지 이동' });

    await table.getByRole('checkbox', { name: '12월 정기 모임 안내 선택' }).focus();
    await page.keyboard.press('Space');
    await expect(table.getByText('1개 선택됨')).toBeVisible();

    const second = pages.getByRole('button', { name: '2페이지' });
    await second.focus();
    await page.keyboard.press('Enter');
    await expect(pages.getByRole('button', { name: '현재 페이지, 2페이지' })).toBeFocused();
    await expect(liveRegion(page)).toHaveText(/2페이지로 이동했습니다/);
    await expect(table.getByText('1개 선택됨')).toBeVisible();
  });

  test('순서 바꾸기: 위로 버튼으로 옮기면 순서와 알림이 바뀌고 초점이 그 항목에 남는다', async ({
    page,
  }) => {
    await openStyleGuide(page);
    const list = page.getByRole('list', { name: '메뉴 순서' });
    const names = () => list.getByRole('listitem').locator('span:nth-of-type(2)').allTextContents();
    expect(await names()).toEqual(['소개', '공지사항', '행사', '오시는 길']);

    const up = list.getByRole('button', { name: '행사 위로' });
    await up.focus();
    await page.keyboard.press('Enter');
    expect(await names()).toEqual(['소개', '행사', '공지사항', '오시는 길']);
    await expect(up).toBeFocused();
    await expect(liveRegion(page)).toHaveText(/행사: 4개 중 2번째로 이동했습니다/);

    await page.keyboard.press('Enter');
    expect(await names()).toEqual(['행사', '소개', '공지사항', '오시는 길']);
    await expect(up).toBeFocused();
    await expect(up).toHaveAttribute('aria-disabled', 'true');

    // 맨 위에서 한 번 더: 순서는 그대로이고 이유를 알린다
    await page.keyboard.press('Enter');
    expect(await names()).toEqual(['행사', '소개', '공지사항', '오시는 길']);
    await expect(liveRegion(page)).toHaveText(/행사: 이미 맨 위입니다/);
  });

  test('탭: 화살표로 옮기면 그 탭이 열리고 Home·End가 처음과 끝으로 간다', async ({ page }) => {
    await openStyleGuide(page);
    const tabs = page.getByRole('tablist', { name: '계정 정보' });

    await tabs.getByRole('tab', { name: '기본 정보' }).focus();
    await page.keyboard.press('ArrowRight');
    await expect(tabs.getByRole('tab', { name: '패스키' })).toBeFocused();
    await expect(tabs.getByRole('tab', { name: '패스키' })).toHaveAttribute(
      'aria-selected',
      'true',
    );
    await expect(page.getByRole('tabpanel', { name: '패스키' })).toBeVisible();
    await page.keyboard.press('End');
    await expect(tabs.getByRole('tab', { name: '접속 기록' })).toBeFocused();
    await page.keyboard.press('Home');
    await expect(tabs.getByRole('tab', { name: '기본 정보' })).toHaveAttribute(
      'aria-selected',
      'true',
    );
  });

  test('폼: 오류가 있으면 첫 오류 칸으로 초점이 가고 입력값이 남는다', async ({ page }) => {
    await openStyleGuide(page);
    const form = page.getByRole('form', { name: '계정 정보 예시' });
    await form.getByRole('textbox', { name: /메일 주소/ }).fill('잘못된 주소');

    await form.getByRole('button', { name: '저장' }).focus();
    await page.keyboard.press('Enter');

    const name = form.getByRole('textbox', { name: /이름/ });
    await expect(name).toBeFocused();
    await expect(name).toHaveAccessibleDescription(/이름을 입력해 주세요/);
    await expect(form.getByRole('textbox', { name: /메일 주소/ })).toHaveValue('잘못된 주소');
    await expect(page.locator('[data-kasl-live] [role="alert"]')).toHaveText(/오류가 4개/);
  });

  test('캐러셀: 초점이 들어가면 멈추고, 정지·이전·다음 버튼이 동작한다', async ({ page }) => {
    await openStyleGuide(page);
    const carousel = page.getByRole('region', { name: '주요 소식' });
    const slides = carousel.locator('[aria-live]');
    await expect(slides).toHaveAttribute('aria-live', 'off');

    await carousel.getByRole('button', { name: '자동 넘김 정지' }).focus();
    await expect(slides).toHaveAttribute('aria-live', 'polite');
    const before = await carousel.locator('[data-kasl-carousel-position]').textContent();
    await carousel.getByRole('button', { name: '다음' }).focus();
    await page.keyboard.press('Enter');
    await expect(carousel.locator('[data-kasl-carousel-position]')).not.toHaveText(before ?? '');

    await carousel.getByRole('button', { name: '자동 넘김 정지' }).focus();
    await page.keyboard.press('Enter');
    await expect(carousel.getByRole('button', { name: '자동 넘김 시작' })).toBeFocused();
  });
});

test.describe('심사 기준 검사', () => {
  for (const width of [1280, 360]) {
    test(`누르는 요소는 24×24px 이상이다 (화면 폭 ${width}px)`, async ({ page }) => {
      await page.setViewportSize({ width, height: 900 });
      await openStyleGuide(page);
      // 접힌 것을 펴서 안의 요소도 잰다
      if (width < 768) await page.getByRole('button', { name: '메뉴', exact: true }).click();
      await page.getByRole('button', { name: /전체 보기/ }).click();

      const small = await page.evaluate(() => {
        const selector =
          'a[href], button, input:not([type="hidden"]), select, textarea, summary, [role="button"], [role="link"], [role="tab"], [role="menuitem"], [role="switch"]';
        return (
          [...document.querySelectorAll<HTMLElement>(selector)]
            .filter((element) => element.checkVisibility({ visibilityProperty: true }))
            .map((element) => ({ element, box: element.getBoundingClientRect() }))
            // 건너뛰기 링크는 초점을 받기 전에는 화면 밖(1px)에 있다
            .filter(({ element }) => !element.hasAttribute('data-kasl-skip-link'))
            .filter(({ box }) => box.width < 24 || box.height < 24)
            .map(
              ({ element, box }) =>
                `${element.tagName.toLowerCase()} "${(element.getAttribute('aria-label') ?? element.textContent).trim().slice(0, 30)}" ${Math.round(box.width)}×${Math.round(box.height)}`,
            )
        );
      });

      expect(small).toEqual([]);
    });
  }

  test('본문 위쪽 내용이 늘어도 읽던 자리가 밀리지 않는다 (스크롤 고정)', async ({ page }) => {
    await page.setViewportSize({ width: 1280, height: 800 });
    await openStyleGuide(page);
    const main = page.locator('main');
    const reading = main.locator('h2').nth(3);
    // 읽던 자리를 화면 가운데에 두고, 그보다 위(화면 밖)에 300px의 내용을 끼운 뒤 한 번 그려지기를 기다린다
    await reading.evaluate(async (element) => {
      element.scrollIntoView({ block: 'center' });
      await new Promise<void>((resolve) => {
        requestAnimationFrame(() => {
          requestAnimationFrame(() => {
            resolve();
          });
        });
      });
    });
    const before = await reading.evaluate((element) => element.getBoundingClientRect().top);

    await main.evaluate(async (element) => {
      const inserted = document.createElement('div');
      inserted.style.height = '300px';
      element.prepend(inserted);
      await new Promise<void>((resolve) => {
        requestAnimationFrame(() => {
          requestAnimationFrame(() => {
            resolve();
          });
        });
      });
    });
    const after = await reading.evaluate((element) => element.getBoundingClientRect().top);

    expect(Math.abs(after - before)).toBeLessThanOrEqual(1);
  });

  test('페이지를 열 때 화면을 가리는 대화상자가 없다', async ({ page }) => {
    await openStyleGuide(page);

    await expect(page.locator('[role="dialog"], [role="alertdialog"]')).toHaveCount(0);
  });

  test('Windows 대비 테마(forced-colors)에서 버튼 테두리와 초점 표시가 남는다', async ({
    page,
  }) => {
    await page.emulateMedia({ forcedColors: 'active' });
    await openStyleGuide(page);
    const save = page.getByRole('button', { name: '저장', exact: true }).first();

    await save.focus();
    await page.keyboard.press('Shift+Tab');
    await page.keyboard.press('Tab');
    const style = await save.evaluate((element) => {
      const computed = getComputedStyle(element);
      return {
        border: computed.borderTopWidth,
        borderStyle: computed.borderTopStyle,
        outline: computed.outlineStyle,
        outlineWidth: computed.outlineWidth,
      };
    });

    expect(style.borderStyle).toBe('solid');
    expect(Number.parseFloat(style.border)).toBeGreaterThanOrEqual(1);
    expect(style.outline).toBe('solid');
    expect(Number.parseFloat(style.outlineWidth)).toBeGreaterThanOrEqual(2);
  });

  test('Windows 대비 테마(forced-colors)에서 메뉴의 지금 위치는 채우지 않고 Highlight 테두리와 굵은 글자로 보인다', async ({
    page,
  }) => {
    await page.emulateMedia({ forcedColors: 'active' });
    await openStyleGuide(page, 'light', '/notices');
    const nav = page.getByRole('navigation', { name: '관리자 메뉴' });
    const current = nav.locator('a[aria-current="page"]');
    await expect(current).toHaveCount(1);
    const style = await current.evaluate((element) => {
      const system = (name: string) => {
        const probe = document.createElement('span');
        probe.style.color = name;
        document.body.append(probe);
        const value = getComputedStyle(probe).color;
        probe.remove();
        return value;
      };
      const computed = getComputedStyle(element);
      return {
        color: computed.color,
        canvasText: system('CanvasText'),
        highlight: system('Highlight'),
        background: computed.backgroundColor,
        borderStyle: computed.borderTopStyle,
        borderWidth: computed.borderTopWidth,
        borderColor: computed.borderTopColor,
        weight: Number(computed.fontWeight),
      };
    });

    // 바탕을 채우지 않는다(투명): Highlight 위의 HighlightText는 팔레트에 따라 대비가 모자란다
    expect(style.background).toMatch(/^rgba\(\d+, \d+, \d+, 0\)$/);
    expect(style.color).toBe(style.canvasText);
    expect(style.borderStyle).toBe('solid');
    expect(style.borderWidth).toBe('2px');
    expect(style.borderColor).toBe(style.highlight);
    expect(style.weight).toBeGreaterThanOrEqual(700);
  });

  test('Windows 대비 테마(forced-colors)에서 지금 쪽 번호는 채우지 않고 Highlight 테두리와 굵은 글자로 보인다', async ({
    page,
  }) => {
    await page.emulateMedia({ forcedColors: 'active' });
    await openStyleGuide(page);
    const pages = page.getByRole('navigation', { name: '페이지 이동' });
    const current = pages.locator('[aria-current="page"]');
    await expect(current).toHaveCount(1);

    await expectForcedStateMark(current, { weight: 700 });
    // 지금 쪽이 아닌 번호에는 그 테두리가 없다
    await expectNoForcedStateMark(pages.getByRole('button', { name: '2페이지', exact: true }));

    // 평소 모양(대표 색 채움)은 그대로다
    await page.emulateMedia({ forcedColors: 'none' });
    await expectNormalFill(current);
  });
});

test.describe('화면 구조', () => {
  test('관리자 레이아웃의 메뉴·제목 구조가 그대로다', async ({ page }) => {
    await openStyleGuide(page, 'light', '/notices');

    // 메뉴 이름·순서, 랜드마크, 제목 구조만 본다(데이터는 넣지 않는다).
    // 이 스냅샷이 바뀌면 관리자에게 보일 "바뀐 점 안내"가 필요한지 판단한다 (`docs/design-guide-kasl.md` 5절)
    await expect(page.locator('body')).toMatchAriaSnapshot(`
      - link "본문 바로가기"
      - banner:
        - paragraph: 데모문화재단
        - button "화면 모드"
      - navigation "관리자 메뉴":
        - list:
          - listitem:
            - link "대시보드"
        - heading "콘텐츠" [level=2]:
          - button "콘텐츠" [expanded]
        - list:
          - listitem:
            - link "팝업존"
          - listitem:
            - link "게시판"
          - listitem:
            - link "댓글 관리"
          - listitem:
            - link "공지 관리"
          - listitem:
            - link "행사 신청 관리"
          - listitem:
            - link "휴지통"
        - heading "소통·접수" [level=2]:
          - button "소통·접수"
        - heading "개인정보" [level=2]:
          - button "개인정보"
        - heading "보안·점검" [level=2]:
          - button "보안·점검"
        - heading "설정" [level=2]:
          - button "설정"
        - heading "사이트 기능" [level=2]:
          - button "사이트 기능"
      - main:
        - heading "공지 관리" [level=1]
    `);
  });
});

test.describe('관리자 메뉴 묶음', () => {
  const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });
  const expandedGroups = (page: Page) =>
    nav(page).locator('h2 button[aria-expanded="true"]').allTextContents();

  test('지금 화면이 든 묶음만 펼친다. 묶음 밖(대시보드)에서는 모두 접혀 있고 키보드로 펴고 접는다', async ({
    page,
  }) => {
    await openStyleGuide(page);
    await menuGroupsShown(page);
    expect(await expandedGroups(page)).toEqual([]);
    const security = nav(page).getByRole('button', { name: '보안·점검' });
    await expect(security).toHaveAttribute('aria-expanded', 'false');
    await expect(nav(page).getByRole('link', { name: '감사 로그' })).toBeHidden();

    await security.focus();
    await page.keyboard.press('Enter');
    await expect(security).toHaveAttribute('aria-expanded', 'true');
    await expect(nav(page).getByRole('link', { name: '감사 로그' })).toBeVisible();
    await expect(security).toBeFocused();
    await page.keyboard.press('Space');
    await expect(security).toHaveAttribute('aria-expanded', 'false');

    // 펴고 접은 것은 저장하지 않는다
    await security.click();
    await page.reload();
    await expect(nav(page).getByRole('button', { name: '보안·점검' })).toHaveAttribute(
      'aria-expanded',
      'false',
    );
  });

  test('같은 묶음 안에서 옮기면 펼친 묶음이 남고, 다른 묶음의 화면으로 가면 그 묶음만 펼친다', async ({
    page,
  }) => {
    await openStyleGuide(page, 'light', '/notices');
    expect(await expandedGroups(page)).toEqual(['콘텐츠']);
    await nav(page).getByRole('button', { name: '설정' }).click();
    expect(await expandedGroups(page)).toEqual(['콘텐츠', '설정']);

    // 같은 콘텐츠 묶음의 다른 화면: 펼친 설정 묶음이 그대로다
    await nav(page).getByRole('link', { name: '휴지통' }).click();
    await expect(h1(page, '휴지통')).toBeFocused();
    expect(await expandedGroups(page)).toEqual(['콘텐츠', '설정']);

    // 다른 묶음(보안·점검)의 화면: 그 묶음만 펼친다
    await (await menuLink(page, '감사 로그')).click();
    await expect(h1(page, '감사 로그')).toBeFocused();
    expect(await expandedGroups(page)).toEqual(['보안·점검']);
    await expect(nav(page).getByRole('link', { name: '감사 로그' })).toHaveAttribute(
      'aria-current',
      'page',
    );
  });

  test('묶음이 접힌 메뉴도 axe 위반이 없다 (어두운 테마)', async ({ page }) => {
    await openStyleGuide(page, 'dark');
    await expect(nav(page).getByRole('button', { name: '설정' })).toHaveAttribute(
      'aria-expanded',
      'false',
    );

    await expectNoViolations(page);
  });
});

test.describe('메뉴 더 보기', () => {
  const nav = (page: Page) => page.getByRole('navigation', { name: '관리자 메뉴' });
  const more = (page: Page) => nav(page).getByRole('button', { name: '메뉴 더 보기' });
  /** 초점 받은 요소가 [메뉴 더 보기](흐림 포함)에 가리지 않는지. 부드러운 스크롤이 끝나기를 기다린다 */
  async function focusedNotCovered(page: Page): Promise<void> {
    await expect
      .poll(() =>
        page.evaluate(() => {
          const focused = document.activeElement;
          const cover = [...document.querySelectorAll('nav button')].find(
            (button) => button.textContent === '메뉴 더 보기',
          )?.parentElement;
          if (!(focused instanceof HTMLElement) || cover === undefined || cover === null) return 0;
          // 가려진 높이(px). 0 이하면 가리지 않는다
          return focused.getBoundingClientRect().bottom - cover.getBoundingClientRect().top;
        }),
      )
      .toBeLessThanOrEqual(1);
  }

  test('메뉴가 넘치면 아래쪽에 [메뉴 더 보기]가 있고, 누르면 가려진 첫 항목으로 초점을 옮긴다. 끝에서는 사라진다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1280, height: 600 });
    await openStyleGuide(page);
    await menuGroupsShown(page);
    await expect(more(page)).toHaveCount(0);
    await expandMenuGroups(page); // 창 높이를 넘게 편다
    await expect(more(page)).toBeVisible();

    const box = nav(page).locator('div.overflow-anchor-none').first();
    const before = await box.evaluate((element) => element.scrollTop);
    await more(page).click();
    const focused = page.locator(':focus');
    await expect(focused).toBeInViewport();
    await expect.poll(() => box.evaluate((element) => element.scrollTop)).toBeGreaterThan(before);
    await focusedNotCovered(page);

    // 끝까지 내려가면 사라지고, 다시 올리면 돌아온다
    await box.evaluate((element) => {
      element.scrollTo({ top: element.scrollHeight });
    });
    await expect(more(page)).toHaveCount(0);
    await box.evaluate((element) => {
      element.scrollTo({ top: 0 });
    });
    await expect(more(page)).toBeVisible();
  });

  test('키보드: 머리글 다음에 [메뉴 더 보기]를 만나 Enter로 아래로 건너뛰고, Tab으로 옮긴 초점은 그 버튼에 가리지 않는다', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1280, height: 600 });
    await openStyleGuide(page);
    await expandMenuGroups(page); // 창 높이를 넘게 편다
    await expect(more(page)).toBeVisible();

    // 머리글(메뉴 바로 앞)에서 Tab으로 들어간다. 묶음을 펴려고 누른 버튼이 Tab의 출발점이 되지 않게 초점을 옮긴다
    await page.getByRole('banner').getByRole('button', { name: '화면 모드' }).focus();
    await tabTo(page, more(page));
    await page.keyboard.press('Enter');
    const focused = page.locator(':focus');
    await expect(focused).not.toHaveText('메뉴 더 보기');
    await expect(focused).toBeInViewport();

    // 처음부터 Tab으로 메뉴를 차례로 지나도 초점이 [메뉴 더 보기]에 가리지 않는다 (WCAG 2.4.11)
    await nav(page).getByRole('link', { name: '대시보드' }).focus();
    for (let presses = 0; presses < 40 && (await more(page).count()) > 0; presses += 1) {
      await page.keyboard.press('Tab');
      if ((await page.locator('nav :focus').count()) === 0) break;
      await focusedNotCovered(page);
    }
  });

  test('본문이 길어 페이지가 스크롤될 때도 페이지 맨 위에서 [메뉴 더 보기]가 창 안에 보이고, 스크롤해도 창 안에 남는다', async ({
    page,
  }) => {
    // 머리글 아래에서 시작하는 메뉴를 창 높이만큼 두면 아래 끝의 버튼이 창 밖으로 나가 본문을 내려야만 보인다
    await page.setViewportSize({ width: 1280, height: 700 });
    await openLoggedIn(page, '/site-settings?tab=privacy');
    await expandMenuGroups(page); // 창 높이를 넘게 편다
    // 묶음을 펴느라 메뉴 안이 아래로 스크롤되었을 수 있다: 메뉴와 페이지를 모두 맨 위로
    await nav(page)
      .locator('div.overflow-anchor-none')
      .first()
      .evaluate((element) => {
        element.scrollTo({ top: 0 });
      });
    await page.evaluate(() => {
      window.scrollTo(0, 0);
    });
    expect(
      await page.evaluate(() => document.documentElement.scrollHeight > window.innerHeight),
    ).toBe(true);
    await expect(more(page)).toBeInViewport({ ratio: 1 });
    const menu = await nav(page).boundingBox();
    expect((menu?.y ?? 0) + (menu?.height ?? 0)).toBeLessThanOrEqual(700);

    await page.evaluate(() => {
      window.scrollTo(0, 200);
    });
    await expect(more(page)).toBeInViewport({ ratio: 1 });
    await expect
      .poll(async () => {
        const box = await nav(page).boundingBox();
        return (box?.y ?? 0) + (box?.height ?? 0);
      })
      .toBeLessThanOrEqual(700);
  });

  test('200% 확대처럼 창이 낮아도(1100×400) 메뉴 안에서 스크롤되고 [메뉴 더 보기]가 가리지 않으며 axe 위반이 없다', async ({
    page,
  }) => {
    // 2200×800 창을 200%로 확대하면 CSS 픽셀로 1100×400이다: 넓은 배치(64rem 이상) 그대로 메뉴가 창 위쪽에 붙는다
    await page.setViewportSize({ width: 1100, height: 400 });
    await openStyleGuide(page, 'light', '/notices');
    await expect(more(page)).toBeVisible();
    const menu = await nav(page).boundingBox();
    expect(menu?.height ?? 0).toBeLessThanOrEqual(400);

    await nav(page).getByRole('link', { name: '휴지통' }).focus();
    await focusedNotCovered(page);
    await expectNoViolations(page);
  });
});

test.describe('머리글의 화면 모드 메뉴', () => {
  const themeButton = (page: Page) =>
    page.getByRole('banner').getByRole('button', { name: '화면 모드' });

  test('키보드로 메뉴를 열어 테마를 고르면 바로 바뀌고, 지금 선택은 aria-checked로 보인다', async ({
    page,
  }) => {
    await openStyleGuide(page, 'light');
    await themeButton(page).focus();
    await page.keyboard.press('Enter');

    const menu = page.getByRole('menu');
    await expect(menu.getByRole('menuitemradio', { name: '밝게' })).toHaveAttribute(
      'aria-checked',
      'true',
    );
    await expect(menu.getByRole('menuitemradio', { name: '기기 설정' })).toBeFocused();
    await page.keyboard.press('ArrowDown');
    await page.keyboard.press('ArrowDown');
    await expect(menu.getByRole('menuitemradio', { name: '어둡게' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(page.locator('html')).toHaveAttribute('data-theme', 'dark');
    await expect(themeButton(page)).toBeFocused();
    await expect(liveRegion(page)).toHaveText('화면 모드를 변경했습니다: 어둡게');
    expect(await page.evaluate(() => localStorage.getItem('kasl-admin-theme'))).toBe('dark');
  });

  test('"선명하게"를 켜면 대비 증가 값이 적용되고 다시 열어도 유지되며 axe 위반이 없다', async ({
    page,
  }) => {
    await openStyleGuide(page, 'light');
    const muted = () =>
      page.evaluate(() =>
        getComputedStyle(document.documentElement).getPropertyValue('--color-text-muted').trim(),
      );
    const before = await muted();

    await themeButton(page).click();
    await page.getByRole('menuitemcheckbox', { name: '선명하게 (대비 높이기)' }).click();

    await expect(page.locator('html')).toHaveAttribute('data-contrast', 'more');
    expect(await muted()).not.toBe(before);
    await page.reload();
    await expect(page.locator('html')).toHaveAttribute('data-contrast', 'more');
    await themeButton(page).click();
    await expect(
      page.getByRole('menuitemcheckbox', { name: '선명하게 (대비 높이기)' }),
    ).toHaveAttribute('aria-checked', 'true');
    await page.keyboard.press('Escape');

    await expectNoViolations(page);
  });
});

test('선택 칸: 꺾쇠는 20px이고, 열린 목록은 모든 브라우저에서 콤보 상자 목록과 같은 모양이다', async ({
  page,
}) => {
  await page.goto('/');
  const select = page.getByRole('combobox', { name: '역할' });
  const arrow = select.locator('[aria-hidden="true"]').last();
  expect(await arrow.evaluate((element) => element.getBoundingClientRect().width)).toBe(20);

  await select.focus();
  await page.keyboard.press('Space');
  await expect(select).toHaveAttribute('aria-expanded', 'true');
  const listbox = page.getByRole('listbox', { name: '역할' });
  await page.keyboard.press('ArrowDown');
  const option = listbox.getByRole('option').nth(1);
  await expect(option).toHaveAttribute('data-active');
  await expect(select).toBeFocused();
  // 활성 항목: 40px 이상, 시작 쪽 3px 세로 막대. 목록 판은 둥근 모서리와 테두리
  const look = await option.evaluate((element) => {
    const bar = getComputedStyle(element, '::before');
    const list = element.parentElement;
    return {
      height: element.getBoundingClientRect().height,
      bar: bar.display,
      barWidth: bar.borderInlineStartWidth,
      listBorder: list === null ? '' : getComputedStyle(list).borderTopWidth,
      listRadius: list === null ? '' : getComputedStyle(list).borderTopLeftRadius,
    };
  });
  expect(look.height).toBeGreaterThanOrEqual(40);
  expect(look.bar).toBe('block');
  expect(look.barWidth).toBe('3px');
  expect(look.listBorder).toBe('1px');
  expect(look.listRadius).not.toBe('0px');

  await page.keyboard.press('Enter');
  await expect(select).toHaveAttribute('aria-expanded', 'false');
  await expect(select).toHaveText('운영자');
  await expectNoViolations(page);
});
