// @vitest-environment jsdom
import { cleanup, render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { afterEach, describe, expect, it } from 'vitest';
import { RenderLinkProvider } from '../../src/headless/link.tsx';
import { LocaleProvider } from '../../src/i18n/react.tsx';
import { LinkButton, TextLink } from '../../src/ui/Button.tsx';
import { Breadcrumb } from '../../src/ui/Breadcrumb.tsx';

/*
 * APG Breadcrumb (https://www.w3.org/WAI/ARIA/apg/patterns/breadcrumb/)의 역할·속성 표. 키보드 규칙은 없다(링크의 기본 동작).
 * 기본 요소로 만든 부품이라 headless가 없다.
 */

afterEach(() => {
  cleanup();
});

const items = [
  { label: 'Home', href: '/' },
  { label: 'News', to: '/news' },
  { label: 'Annual meeting' },
];

describe('Breadcrumb', () => {
  describe('역할·속성', () => {
    it('이름 있는 nav 랜드마크 안의 순서 있는 목록이다. 기본 이름은 "현재 위치"다', () => {
      render(
        <MemoryRouter>
          <Breadcrumb items={items} />
        </MemoryRouter>,
      );

      const nav = screen.getByRole('navigation', { name: '현재 위치' });
      const list = within(nav).getByRole('list');
      expect(list.tagName).toBe('OL');
      expect(within(list).getAllByRole('listitem')).toHaveLength(3);
    });

    it('마지막 항목(지금 페이지)만 aria-current="page"다', () => {
      render(
        <MemoryRouter>
          <Breadcrumb items={[...items.slice(0, 2), { label: 'Annual meeting', href: '/m' }]} />
        </MemoryRouter>,
      );

      const links = screen.getAllByRole('link');
      expect(links.map((link) => link.getAttribute('aria-current'))).toEqual([null, null, 'page']);
      expect(links[1]?.getAttribute('href')).toBe('/news');
    });

    it('지금 페이지에 주소가 없으면 링크가 아닌 글자로 aria-current="page"다', () => {
      render(
        <MemoryRouter>
          <Breadcrumb items={items} />
        </MemoryRouter>,
      );

      expect(screen.getAllByRole('link')).toHaveLength(2);
      expect(screen.getByText('Annual meeting').getAttribute('aria-current')).toBe('page');
    });

    it('주소 없는 중간 항목은 링크의 색과 밑줄이 없는 글자이고, 지금 페이지로 읽히지 않는다', () => {
      render(
        <MemoryRouter>
          <Breadcrumb
            items={[
              { label: 'Home', href: '/' },
              { label: 'Programs' },
              { label: 'Classes', to: '/classes' },
              { label: 'Drawing' },
            ]}
          />
        </MemoryRouter>,
      );

      const group = screen.getByText('Programs');
      expect(group.tagName).toBe('SPAN');
      expect(group.hasAttribute('aria-current')).toBe(false);
      const classes = group.className.split(' ');
      expect(classes).not.toContain('underline');
      expect(classes).not.toContain('text-link');
      // 굵은 글자는 지금 페이지의 표시다
      expect(classes).not.toContain('font-bold');
      expect(screen.getByRole('link', { name: 'Classes' }).className).toContain('underline');
    });

    it('사이의 화살표는 장식이라 읽히지 않는다', () => {
      render(
        <MemoryRouter>
          <Breadcrumb items={items} />
        </MemoryRouter>,
      );

      const icons = screen.getByRole('navigation').querySelectorAll('svg');
      expect(icons).toHaveLength(2);
      expect([...icons].every((icon) => icon.getAttribute('aria-hidden') === 'true')).toBe(true);
    });

    it('이름은 label로 바꾸고, 화면 언어를 따른다', () => {
      const { unmount } = render(
        <MemoryRouter>
          <Breadcrumb items={items} label="게시판 위치" />
        </MemoryRouter>,
      );
      expect(screen.getByRole('navigation', { name: '게시판 위치' })).toBeDefined();
      unmount();

      render(
        <LocaleProvider value="en">
          <MemoryRouter>
            <Breadcrumb items={items} />
          </MemoryRouter>
        </LocaleProvider>,
      );
      expect(screen.getByRole('navigation', { name: 'Breadcrumb' })).toBeDefined();
    });
  });

  describe('링크 (라우터에 기대지 않는다)', () => {
    it('RenderLinkProvider가 없으면 to를 보통 링크(<a href>)로 그린다', () => {
      render(
        <>
          <Breadcrumb items={items} />
          <LinkButton to="/write">Write</LinkButton>
          <TextLink to="/more">More</TextLink>
        </>,
      );

      expect(screen.getByRole('link', { name: 'News' }).getAttribute('href')).toBe('/news');
      expect(screen.getByRole('link', { name: 'Write' }).getAttribute('href')).toBe('/write');
      expect(screen.getByRole('link', { name: 'More' }).getAttribute('href')).toBe('/more');
    });

    it('RenderLinkProvider가 준 함수로 to를 그린다(앱의 라우터 링크)', () => {
      render(
        <RenderLinkProvider
          render={({ to, children, ...rest }) => (
            <a href={`/app${to}`} data-router="yes" {...rest}>
              {children}
            </a>
          )}
        >
          <Breadcrumb items={items} />
          <LinkButton to="/write">Write</LinkButton>
        </RenderLinkProvider>,
      );

      const news = screen.getByRole('link', { name: 'News' });
      expect(news.getAttribute('href')).toBe('/app/news');
      expect(news.dataset['router']).toBe('yes');
      // 바깥 주소(href)는 라우터 링크로 그리지 않는다
      expect(screen.getByRole('link', { name: 'Home' }).dataset['router']).toBeUndefined();
      expect(screen.getByRole('link', { name: 'Write' }).getAttribute('href')).toBe('/app/write');
    });
  });
});
