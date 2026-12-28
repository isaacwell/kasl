import { expect, test } from '@playwright/test';
import { SITE, h1, main, mainNav, open, tabTo } from './helpers.ts';

/*
 * 사이트맵(`/site-map`, WCAG 2.4.5 여러 방법): 코어가 메뉴 선언으로 만드는 페이지. 주 메뉴 말고 페이지를 찾는 둘째 길이다.
 * 검색엔진용 `sitemap.xml`과는 다른 페이지다. axe·320px·누르는 크기·글자 간격·초점 검사는 `layout.spec.ts`의 화면 목록에 있다.
 */

test.describe('사이트맵 (WCAG 2.4.5)', () => {
  test('모든 페이지의 푸터에서 키보드로 가고, 주 메뉴의 모든 항목이 같은 순서로 있다', async ({
    page,
  }) => {
    await open(page, '/about');
    const footerLink = page.getByRole('contentinfo').getByRole('link', { name: '사이트맵' });
    await tabTo(page, footerLink);
    await page.keyboard.press('Enter');

    await expect(h1(page, '사이트맵')).toBeFocused();
    await expect(page).toHaveTitle(`사이트맵 - ${SITE}`);
    const menuNames = await mainNav(page).getByRole('link').allTextContents();
    const section = main(page).getByRole('region', { name: '주 메뉴' });
    await expect(section.getByRole('link')).toHaveText(menuNames);

    // 사이트맵에서 페이지로 간다
    await section.getByRole('link', { name: '연혁' }).click();
    await expect(h1(page, '연혁')).toBeVisible();
  });

  test('화면 구조: 제목, 주 메뉴 구역, 그 밖의 페이지 구역. 랜드마크와 건너뛰기 링크는 다른 페이지와 같다', async ({
    page,
  }) => {
    await open(page, '/site-map');

    await expect(main(page)).toMatchAriaSnapshot(`
      - heading "사이트맵" [level=1]
      - paragraph
      - region "주 메뉴":
        - heading "주 메뉴" [level=2]
        - list:
          - listitem:
            - link "인사말"
          - listitem:
            - link "연혁"
          - listitem:
            - link "사업 분야"
          - listitem:
            - link "행사 안내"
          - listitem:
            - link "공지사항"
          - listitem:
            - link "보도자료"
          - listitem:
            - link "자료실"
          - listitem:
            - link "동호회 게시판"
          - listitem:
            - link "문의하기"
          - listitem:
            - link "사이트 소개"
      - region "그 밖의 페이지":
        - heading "그 밖의 페이지" [level=2]
        - list:
          - listitem:
            - link "첫 화면"
          - listitem:
            - link "저작권 보호 안내"
          - listitem:
            - link "이용약관"
          - listitem:
            - link "개인정보 처리방침"
          - listitem:
            - link "개인정보 열람·정정·삭제·처리정지 요구"
    `);
    await expect(page.getByRole('link', { name: '본문 바로가기' })).toHaveCount(1);
    await expect(page.getByRole('banner')).toHaveCount(1);
    await expect(page.getByRole('contentinfo')).toHaveCount(1);
  });

  test('첫 HTML(프리렌더)에 목록이 다 들어 있다: 화면 그리기를 기다리지 않아도 읽힌다', async ({
    request,
  }) => {
    const response = await request.get('/site-map');
    expect(response.status()).toBe(200);
    const html = await response.text();
    expect(html).toContain(`<title>사이트맵 - ${SITE}</title>`);
    expect(html).toContain('href="/history"');
    expect(html).toContain('href="/privacy"');
    // 선택 모듈(신고, 회원)의 푸터 링크도 데이터라서 사이트맵에 들어간다
    expect(html).toContain('href="/copyright"');
    expect(html).toContain('href="/terms"');
  });

  test('선택 모듈의 푸터 링크(저작권 보호 안내)도 푸터와 같은 이름으로 사이트맵의 그 밖의 페이지에 있다', async ({
    page,
  }) => {
    await open(page, '/site-map');
    const footer = page.getByRole('contentinfo');
    await expect(footer.getByRole('link', { name: '저작권 보호 안내' })).toHaveAttribute(
      'href',
      '/copyright',
    );
    const more = main(page).getByRole('region', { name: '그 밖의 페이지' });
    await more.getByRole('link', { name: '저작권 보호 안내' }).click();
    await expect(h1(page, '저작권 보호 안내')).toBeVisible();
  });

  test('영어 화면은 영어 메뉴로 그리고, 한국어로만 제공하는 페이지는 메뉴처럼 빠진다', async ({
    page,
  }) => {
    await open(page, '/en/site-map');

    await expect(h1(page, 'Site map')).toBeVisible();
    const menuNames = await page
      .getByRole('navigation', { name: 'Main menu' })
      .getByRole('link')
      .allTextContents();
    expect(menuNames).not.toContain('History');
    await expect(
      main(page).getByRole('region', { name: 'Main menu' }).getByRole('link'),
    ).toHaveText(menuNames);
    await expect(main(page).getByRole('link', { name: 'History' })).toHaveCount(0);
  });
});
