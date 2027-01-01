// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { createPortal } from 'react-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../src/api/errors.ts';
import { Carousel, type CarouselButtonContents } from '../src/headless/Carousel.tsx';
import { Disclosure } from '../src/headless/Disclosure.tsx';
import { Gallery } from '../src/site/Gallery.tsx';
import {
  type PublicImage,
  ResponsiveImage,
  buildSrcSet,
  focalPosition,
} from '../src/headless/Image.tsx';
import { Image, ImageSlotsProvider } from '../src/site/Image.tsx';
import { Audio, Video } from '../src/headless/Media.tsx';
import { MenuButton } from '../src/headless/MenuButton.tsx';
import { NavMenu } from '../src/headless/NavMenu.tsx';
import { NewWindowLink } from '../src/headless/NewWindowLink.tsx';
import { Pagination, pageRange } from '../src/headless/Pagination.tsx';
import { PopupZone } from '../src/site/PopupZone.tsx';
import { Tabs } from '../src/headless/Tabs.tsx';
import { LIVE_REGION_ATTRIBUTE, LiveRegion } from '../src/headless/a11y/live-region.tsx';
import {
  type FormErrors,
  unplacedFieldErrorText,
  useField,
  useForm,
} from '../src/headless/form.ts';
import { fieldErrorsFromApi } from '../src/api/form-errors.ts';
import { LocaleProvider } from '../src/i18n/react.tsx';

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  document.body.replaceChildren();
});

const photo: PublicImage = {
  url: 'https://media.example/a/2048.webp',
  width: 2048,
  height: 1365,
  variants: [
    { width: 960, url: 'https://media.example/a/960.webp' },
    { width: 480, url: 'https://media.example/a/480.webp' },
    { width: 1440, url: 'https://media.example/a/1440.webp' },
  ],
  alt: '봄 모임 단체 사진',
  longDescription: null,
  focalPoint: { x: 0.25, y: 0.8 },
};

describe('NavMenu', () => {
  const items = [
    { id: 'home', label: 'Home', href: '/' },
    {
      id: 'about',
      label: 'About',
      children: [
        { id: 'greeting', label: 'Greeting', href: '/about/greeting', current: true },
        {
          id: 'history',
          label: 'History',
          href: '/about/history',
          children: [{ id: 'y2020', label: '2020s', href: '/about/history/2020' }],
        },
      ],
    },
    { id: 'news', label: 'News', children: [{ id: 'notice', label: 'Notices', href: '/notices' }] },
  ];
  const setup = () => {
    render(<NavMenu label="Site menu" items={items} />);
    return {
      about: screen.getByRole('button', { name: 'About' }),
      news: screen.getByRole('button', { name: 'News' }),
    };
  };

  it('2단계 이상은 ul > li > ul 계층으로 그리고 지금 위치에 aria-current를 붙인다', () => {
    const { about } = setup();
    fireEvent.click(about);

    const nav = screen.getByRole('navigation', { name: 'Site menu' });
    const history = within(nav).getByRole('link', { name: 'History' });
    expect(history.closest('li')!.querySelector(':scope > ul a')!.textContent).toBe('2020s');
    expect(history.closest('ul')!.parentElement!.closest('li')!.contains(about)).toBe(true);
    expect(screen.getByRole('link', { name: 'Greeting' }).getAttribute('aria-current')).toBe(
      'page',
    );
    expect(screen.getByRole('link', { name: 'Home' }).hasAttribute('aria-current')).toBe(false);
  });

  it('지금 위치가 든 묶음의 버튼은 접혀 있어도 aria-current로 알린다', () => {
    const { about, news } = setup();
    expect(about.getAttribute('aria-current')).toBe('true');
    expect(news.hasAttribute('aria-current')).toBe(false);
  });

  it('버튼으로 하위 메뉴를 펴고, 하나를 펴면 다른 것은 접힌다', () => {
    const { about, news } = setup();
    expect(about.getAttribute('aria-expanded')).toBe('false');
    expect(screen.queryByRole('link', { name: 'Greeting' })).toBeNull();

    fireEvent.click(about);
    expect(about.getAttribute('aria-expanded')).toBe('true');
    expect(document.getElementById(about.getAttribute('aria-controls')!)!.hidden).toBe(false);

    fireEvent.click(news);
    expect(about.getAttribute('aria-expanded')).toBe('false');
    expect(news.getAttribute('aria-expanded')).toBe('true');
  });

  it('화살표로 옮기고 Esc로 접으면 초점이 그 버튼으로 돌아간다', () => {
    const { about } = setup();
    const home = screen.getByRole('link', { name: 'Home' });

    home.focus();
    fireEvent.keyDown(home, { key: 'ArrowRight' });
    expect(document.activeElement).toBe(about);
    fireEvent.keyDown(about, { key: 'End' });
    expect(document.activeElement).toBe(screen.getByRole('button', { name: 'News' }));
    fireEvent.keyDown(document.activeElement!, { key: 'Home' });
    expect(document.activeElement).toBe(home);

    about.focus();
    fireEvent.click(about);
    fireEvent.keyDown(about, { key: 'ArrowDown' });
    expect(document.activeElement).toBe(screen.getByRole('link', { name: 'Greeting' }));
    fireEvent.keyDown(document.activeElement!, { key: 'ArrowDown' });
    expect(document.activeElement).toBe(screen.getByRole('link', { name: 'History' }));
    fireEvent.keyDown(document.activeElement!, { key: 'Escape' });

    expect(about.getAttribute('aria-expanded')).toBe('false');
    expect(document.activeElement).toBe(about);
  });

  it('초점이 메뉴 밖으로 나가면 접힌다', () => {
    const { about } = setup();
    fireEvent.click(about);

    fireEvent.blur(about, { relatedTarget: document.body });

    expect(about.getAttribute('aria-expanded')).toBe('false');
  });
});

it('NavMenu의 buttonIcon은 펼침 버튼의 이름 뒤에 놓이고 이름은 그대로다', () => {
  render(
    <NavMenu
      label="Site menu"
      items={[{ id: 'a', label: 'About', children: [{ id: 'b', label: 'Team', href: '/team' }] }]}
      buttonIcon={<svg aria-hidden="true" data-testid="icon" />}
    />,
  );
  expect(screen.getByRole('button', { name: 'About' }).contains(screen.getByTestId('icon'))).toBe(
    true,
  );
});

describe('MenuButton', () => {
  const setup = () => {
    const onEdit = vi.fn();
    const onDelete = vi.fn();
    render(
      <MenuButton
        aria-label="Notice 1 actions"
        items={[
          { id: 'edit', label: 'Edit', onSelect: onEdit },
          { id: 'hide', label: 'Hide', onSelect: vi.fn() },
          { id: 'delete', label: 'Delete', onSelect: onDelete, disabled: true },
        ]}
      >
        …
      </MenuButton>,
    );
    return { button: screen.getByRole('button', { name: 'Notice 1 actions' }), onEdit, onDelete };
  };
  const item = (name: string) => screen.getByRole('menuitem', { name });

  it('누르면 메뉴가 열리고 첫 항목이 초점을 받는다', () => {
    const { button } = setup();
    expect(button.getAttribute('aria-haspopup')).toBe('menu');
    expect(button.getAttribute('aria-expanded')).toBe('false');

    fireEvent.click(button);

    expect(button.getAttribute('aria-expanded')).toBe('true');
    expect(screen.getByRole('menu', { name: 'Notice 1 actions' })).toBeDefined();
    expect(document.activeElement).toBe(item('Edit'));
  });

  it('위 화살표로 열면 마지막 항목, 메뉴 안에서는 화살표·Home·End로 옮긴다', () => {
    const { button } = setup();

    fireEvent.keyDown(button, { key: 'ArrowUp' });
    expect(document.activeElement).toBe(item('Delete'));
    fireEvent.keyDown(item('Delete'), { key: 'ArrowDown' });
    expect(document.activeElement).toBe(item('Edit'));
    fireEvent.keyDown(item('Edit'), { key: 'ArrowUp' });
    expect(document.activeElement).toBe(item('Delete'));
    fireEvent.keyDown(item('Delete'), { key: 'Home' });
    expect(document.activeElement).toBe(item('Edit'));
    fireEvent.keyDown(item('Edit'), { key: 'End' });
    expect(document.activeElement).toBe(item('Delete'));
  });

  it('Esc로 닫으면 초점이 버튼으로 돌아간다', () => {
    const { button } = setup();
    fireEvent.click(button);

    fireEvent.keyDown(item('Edit'), { key: 'Escape' });

    expect(screen.queryByRole('menu')).toBeNull();
    expect(document.activeElement).toBe(button);
  });

  it('항목을 고르면 실행하고 닫는다. 쓸 수 없는 항목은 실행하지 않는다', () => {
    const { button, onEdit, onDelete } = setup();

    fireEvent.click(button);
    fireEvent.click(item('Delete'));
    expect(onDelete).not.toHaveBeenCalled();
    expect(item('Delete').getAttribute('aria-disabled')).toBe('true');

    fireEvent.click(item('Edit'));
    expect(onEdit).toHaveBeenCalledOnce();
    expect(screen.queryByRole('menu')).toBeNull();
    expect(document.activeElement).toBe(button);
  });

  it('바깥을 누르면 닫힌다', () => {
    const { button } = setup();
    fireEvent.click(button);

    fireEvent.pointerDown(document.body);

    expect(screen.queryByRole('menu')).toBeNull();
  });
});

describe('Tabs', () => {
  const items = [
    { id: 'a', label: 'Profile', panel: <p>profile panel</p> },
    { id: 'b', label: 'Passkeys', panel: <p>passkey panel</p> },
    { id: 'c', label: 'History', panel: <p>history panel</p> },
  ];
  const tab = (name: string) => screen.getByRole('tab', { name });

  it('고른 탭과 패널을 ARIA로 연결하고 Tab은 고른 탭에만 멈춘다', () => {
    render(<Tabs label="Account" items={items} />);

    expect(screen.getByRole('tablist', { name: 'Account' })).toBeDefined();
    expect(tab('Profile').getAttribute('aria-selected')).toBe('true');
    expect([tab('Profile').tabIndex, tab('Passkeys').tabIndex]).toEqual([0, -1]);
    const panel = screen.getByRole('tabpanel', { name: 'Profile' });
    expect(panel.id).toBe(tab('Profile').getAttribute('aria-controls'));
    expect(panel.textContent).toBe('profile panel');
    expect(screen.queryByText('passkey panel')!.closest('[hidden]')).not.toBeNull();
  });

  it('화살표·Home·End로 옮기면 그 탭이 열린다 (자동 선택)', () => {
    const onChange = vi.fn();
    render(<Tabs label="Account" items={items} onChange={onChange} />);

    tab('Profile').focus();
    fireEvent.keyDown(tab('Profile'), { key: 'ArrowRight' });
    expect(document.activeElement).toBe(tab('Passkeys'));
    expect(tab('Passkeys').getAttribute('aria-selected')).toBe('true');
    expect(onChange).toHaveBeenLastCalledWith('b');

    fireEvent.keyDown(tab('Passkeys'), { key: 'End' });
    expect(tab('History').getAttribute('aria-selected')).toBe('true');
    fireEvent.keyDown(tab('History'), { key: 'ArrowRight' });
    expect(tab('Profile').getAttribute('aria-selected')).toBe('true');
    fireEvent.keyDown(tab('Profile'), { key: 'ArrowLeft' });
    expect(document.activeElement).toBe(tab('History'));
  });

  it('manual이면 화살표는 초점만 옮기고 눌러야 열린다', () => {
    render(<Tabs label="Account" items={items} activation="manual" />);

    tab('Profile').focus();
    fireEvent.keyDown(tab('Profile'), { key: 'ArrowRight' });
    expect(document.activeElement).toBe(tab('Passkeys'));
    expect(tab('Profile').getAttribute('aria-selected')).toBe('true');

    fireEvent.click(tab('Passkeys'));
    expect(tab('Passkeys').getAttribute('aria-selected')).toBe('true');
  });
});

// Accordion은 `test/components/accordion.test.tsx`
describe('Disclosure', () => {
  it('Disclosure: 버튼이 aria-expanded로 상태를 알리고 접힌 내용은 hidden이다', () => {
    render(<Disclosure summary="Long description">details</Disclosure>);
    const button = screen.getByRole('button', { name: 'Long description' });
    const panel = document.getElementById(button.getAttribute('aria-controls')!)!;

    expect(button.getAttribute('aria-expanded')).toBe('false');
    expect(panel.hidden).toBe(true);
    fireEvent.click(button);
    expect(button.getAttribute('aria-expanded')).toBe('true');
    expect(panel.hidden).toBe(false);
  });
});

describe('Pagination', () => {
  it('pageRange: 처음·끝·지금 쪽 둘레만 고르고 건너뛴 자리를 표시한다', () => {
    expect(pageRange(6, 20)).toEqual([1, 'gap', 5, 6, 7, 'gap', 20]);
    expect(pageRange(1, 3)).toEqual([1, 2, 3]);
    expect(pageRange(3, 5)).toEqual([1, 2, 3, 4, 5]);
    expect(pageRange(1, 20)).toEqual([1, 2, 'gap', 20]);
    expect(pageRange(1, 0)).toEqual([]);
  });

  it('지금 쪽에 aria-current와 "현재 쪽" 이름을 주고 쪽마다 주소를 건다', () => {
    render(<Pagination page={2} pageCount={5} getHref={(page) => `/notices?page=${page}`} />);
    const nav = screen.getByRole('navigation', { name: '페이지 이동' });

    const current = within(nav).getByRole('link', { name: '현재 페이지, 2페이지' });
    expect(current.getAttribute('aria-current')).toBe('page');
    expect(current.getAttribute('href')).toBe('/notices?page=2');
    expect(within(nav).getByRole('link', { name: '3페이지' }).hasAttribute('aria-current')).toBe(
      false,
    );
    expect(within(nav).getByRole('link', { name: '이전 페이지' }).getAttribute('href')).toBe(
      '/notices?page=1',
    );
  });

  it('첫 쪽의 "이전 쪽"은 없애지 않고 aria-disabled로 둔다 (초점을 잃지 않게)', () => {
    const onPageChange = vi.fn();
    render(<Pagination page={1} pageCount={3} onPageChange={onPageChange} />);

    const previous = screen.getByRole('button', { name: '이전 페이지' });
    expect(previous.getAttribute('aria-disabled')).toBe('true');
    fireEvent.click(previous);
    expect(onPageChange).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: '다음 페이지' }));
    expect(onPageChange).toHaveBeenCalledWith(2);
  });

  it('쪽이 하나뿐이면 그리지 않고, 화면 언어의 문구를 쓴다', () => {
    const { container } = render(<Pagination page={1} pageCount={1} onPageChange={vi.fn()} />);
    expect(container.innerHTML).toBe('');

    render(
      <LocaleProvider value="en">
        <Pagination page={1} pageCount={2} onPageChange={vi.fn()} />
      </LocaleProvider>,
    );
    expect(screen.getByRole('navigation', { name: 'Pagination' })).toBeDefined();
    expect(screen.getByRole('button', { name: 'Current page, page 1' })).toBeDefined();
  });
});

describe('Carousel', () => {
  const setup = (props: { autoPlay?: boolean; buttons?: CarouselButtonContents } = {}) => {
    vi.useFakeTimers();
    render(
      <Carousel
        label="Highlights"
        items={['one', 'two', 'three']}
        getKey={(item) => item}
        renderItem={(item) => <p>{item}</p>}
        interval={5000}
        {...props}
      />,
    );
    const root = screen.getByRole('region', { name: 'Highlights' });
    const next = within(root).getByRole('button', { name: '다음' });
    return {
      root,
      /** 슬라이드 영역(스와이프를 받는다) */
      slides: document.getElementById(next.getAttribute('aria-controls')!)!,
      /** 알림 영역: 순서 글에만 있다 */
      live: root.querySelector('[aria-live]')!,
      visible: () =>
        within(root)
          .getAllByRole('group')
          .map((slide) => slide.textContent),
      position: () => root.querySelector('[data-kasl-carousel-position]')!.textContent,
    };
  };
  const tick = (ms: number) => {
    act(() => {
      vi.advanceTimersByTime(ms);
    });
  };

  it('정지·이전·다음 버튼을 항상 그리고 정지 버튼이 맨 앞에 있다', () => {
    const { root } = setup();

    const buttons = within(root)
      .getAllByRole('button')
      .map((button) => button.textContent);
    expect(buttons).toEqual(['자동 넘김 정지', '이전', '다음']);
    expect(root.getAttribute('aria-roledescription')).toBe('슬라이드 쇼');
    const slide = within(root).getByRole('group', { name: '1 / 3' });
    expect(slide.getAttribute('aria-roledescription')).toBe('슬라이드');
  });

  it('자동으로 넘어가는 동안 aria-live는 off이고 지금 슬라이드만 보인다', () => {
    const { live, visible, position } = setup();
    expect(live.getAttribute('aria-live')).toBe('off');
    expect(visible()).toEqual(['one']);

    tick(5000);
    expect(visible()).toEqual(['two']);
    expect(position()).toBe('2 / 3');
    tick(5000);
    tick(5000);
    expect(visible()).toEqual(['one']);
  });

  it('마우스가 올라가면 멈추고 aria-live가 polite가 된다. 떠나면 다시 넘어간다', () => {
    const { root, live, visible } = setup();

    fireEvent.mouseEnter(root);
    tick(20_000);
    expect(visible()).toEqual(['one']);
    expect(live.getAttribute('aria-live')).toBe('polite');

    fireEvent.mouseLeave(root);
    expect(live.getAttribute('aria-live')).toBe('off');
    tick(5000);
    expect(visible()).toEqual(['two']);
  });

  it('안에 초점이 있는 동안 멈추고, 초점이 밖으로 나가면 다시 넘어간다', () => {
    const { root, visible } = setup();
    const next = within(root).getByRole('button', { name: '다음' });

    fireEvent.focus(next);
    tick(20_000);
    expect(visible()).toEqual(['one']);

    // 안의 다른 버튼으로 옮긴 것은 나간 것이 아니다
    fireEvent.blur(next, { relatedTarget: within(root).getByRole('button', { name: '이전' }) });
    tick(20_000);
    expect(visible()).toEqual(['one']);

    fireEvent.blur(next, { relatedTarget: document.body });
    tick(5000);
    expect(visible()).toEqual(['two']);
  });

  it('정지를 누르면 다시 재생을 누를 때까지 멈춘다', () => {
    const { root, live, visible } = setup();

    fireEvent.click(within(root).getByRole('button', { name: '자동 넘김 정지' }));
    tick(30_000);
    expect(visible()).toEqual(['one']);
    expect(live.getAttribute('aria-live')).toBe('polite');

    fireEvent.click(within(root).getByRole('button', { name: '자동 넘김 시작' }));
    tick(5000);
    expect(visible()).toEqual(['two']);
  });

  it('data-stopped는 정지를 눌렀을 때만 있고, 마우스가 올라가 잠시 멈춘 동안에는 없다', () => {
    const { root } = setup();
    const state = () => [root.hasAttribute('data-rotating'), root.hasAttribute('data-stopped')];
    expect(state()).toEqual([true, false]);

    fireEvent.mouseEnter(root);
    expect(state()).toEqual([false, false]);

    fireEvent.click(within(root).getByRole('button', { name: '자동 넘김 정지' }));
    fireEvent.mouseLeave(root);
    expect(state()).toEqual([false, true]);
  });

  describe('버튼의 내용', () => {
    const errors = () =>
      vi
        .mocked(console.error)
        .mock.calls.map(([message]) => String(message))
        .filter((message) => message.includes('넘김 버튼'));
    const icon = (name: string) => <svg aria-hidden="true" data-testid={name} />;

    beforeEach(() => {
      vi.spyOn(console, 'error').mockImplementation(() => undefined);
    });

    it('아이콘을 넣어도 이름은 부품이 지정하고, 정지와 시작의 아이콘이 상태를 따른다', () => {
      const { root } = setup({
        buttons: {
          stop: icon('stop'),
          start: icon('start'),
          previous: icon('previous'),
          next: icon('next'),
        },
      });

      const stop = within(root).getByRole('button', { name: '자동 넘김 정지' });
      expect(within(stop).getByTestId('stop')).toBeDefined();
      fireEvent.click(stop);
      const start = within(root).getByRole('button', { name: '자동 넘김 시작' });
      expect(within(start).getByTestId('start')).toBeDefined();
      for (const name of ['이전', '다음']) {
        expect(within(root).getByRole('button', { name }).textContent).toBe('');
      }
      expect(errors()).toEqual([]);
    });

    it('넣은 글이 이름에 들어 있으면 그대로 두고, 들어 있지 않으면 콘솔에 알린다 (KWCAG 6.5.3)', () => {
      setup({ buttons: { stop: <span>정지</span>, next: <span>뒤로</span> } });

      expect(errors()).toHaveLength(1);
      expect(errors()[0]).toContain('"뒤로"');
      expect(errors()[0]).toContain('"다음"');
    });
  });

  it('이전·다음 버튼으로 넘기고 끝에서 처음으로 이어진다', () => {
    const { root, visible } = setup({ autoPlay: false });

    fireEvent.click(within(root).getByRole('button', { name: '이전' }));
    expect(visible()).toEqual(['three']);
    fireEvent.click(within(root).getByRole('button', { name: '다음' }));
    expect(visible()).toEqual(['one']);
  });

  it('스와이프로도 넘어간다 (버튼이 대안이다)', () => {
    const { slides, visible } = setup({ autoPlay: false });

    fireEvent.pointerDown(slides, { clientX: 200, pointerType: 'touch' });
    fireEvent.pointerUp(slides, { clientX: 100, pointerType: 'touch' });
    expect(visible()).toEqual(['two']);
    fireEvent.pointerDown(slides, { clientX: 100, pointerType: 'touch' });
    fireEvent.pointerUp(slides, { clientX: 120, pointerType: 'touch' });
    expect(visible()).toEqual(['two']);
  });

  it('마우스로 끄는 것(글 고르기)은 스와이프로 보지 않는다', () => {
    const { slides, visible } = setup({ autoPlay: false });

    fireEvent.pointerDown(slides, { clientX: 200, pointerType: 'mouse' });
    fireEvent.pointerUp(slides, { clientX: 20, pointerType: 'mouse' });

    expect(visible()).toEqual(['one']);
  });

  it('알림 영역은 순서 글에만 있고 슬라이드 본문은 그 밖이다', () => {
    const { root, slides, live } = setup({ autoPlay: false });

    expect(root.querySelectorAll('[aria-live]')).toHaveLength(1);
    expect(live.hasAttribute('data-kasl-carousel-position')).toBe(true);
    expect(live.getAttribute('aria-atomic')).toBe('true');
    expect(slides.closest('[aria-live]')).toBeNull();
  });

  it('"움직임 줄이기" 설정이면 자동으로 넘기지 않는다', () => {
    vi.stubGlobal('matchMedia', (query: string) => ({
      matches: query.includes('reduce'),
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
    }));
    const { root, live, visible } = setup();

    tick(30_000);

    expect(visible()).toEqual(['one']);
    expect(live.getAttribute('aria-live')).toBe('polite');
    expect(within(root).getByRole('button', { name: '자동 넘김 시작' })).toBeDefined();
  });
});

describe('PopupZone', () => {
  const items = [
    { id: 1, title: '점검 안내', text: '12월 3일 새벽', href: '/notices/1' },
    { id: 2, title: '후원 안내', href: 'https://example.org/', newWindow: true },
    { id: 3, title: '봄 모임', image: photo, href: '/notices/3' },
  ];

  it('공지가 없으면 영역 자체를 그리지 않는다', () => {
    const { container } = render(<PopupZone title="알림" items={[]} />);

    expect(container.innerHTML).toBe('');
  });

  it('제목이 있는 영역이고 순서를 글자로 보이며 정지·이전·다음을 둔다', () => {
    render(<PopupZone title="알림" items={items} placement="top" />);
    const zone = screen.getByRole('region', { name: '알림' });

    expect(within(zone).getByRole('heading', { level: 2, name: '알림' })).toBeDefined();
    expect(zone.getAttribute('data-placement')).toBe('top');
    expect(zone.querySelector('[data-kasl-carousel-position]')!.textContent).toBe('1 / 3');
    expect(within(zone).getByRole('button', { name: '자동 넘김 정지' })).toBeDefined();
    expect(within(zone).getByRole('button', { name: '이전' })).toBeDefined();
    expect(within(zone).getByRole('button', { name: '다음' })).toBeDefined();
    expect(zone.querySelector('[aria-live]')!.getAttribute('aria-live')).toBe('off');
  });

  it('사용자가 다음을 누르면(초점이 안에 있으면) aria-live가 polite가 되어 바뀐 공지를 읽는다', () => {
    render(<PopupZone title="알림" items={items} />);
    const zone = screen.getByRole('region', { name: '알림' });
    const next = within(zone).getByRole('button', { name: '다음' });

    fireEvent.focus(next);
    fireEvent.click(next);

    expect(zone.querySelector('[aria-live]')!.getAttribute('aria-live')).toBe('polite');
    expect(within(zone).getByRole('group', { name: '2 / 3' }).hidden).toBe(false);
    // 새 창으로 여는 공지에는 알림 글자가 붙는다
    const link = within(zone).getByRole('link', { name: /후원 안내.*새 창/ });
    expect(link.getAttribute('target')).toBe('_blank');
  });

  it('"전체 보기"로 모든 공지를 목록으로 볼 수 있다', () => {
    render(<PopupZone title="알림" items={items} autoPlay={false} />);
    const button = screen.getByRole('button', { name: '알림 전체 보기' });

    fireEvent.click(button);

    const list = document.getElementById(button.getAttribute('aria-controls')!)!;
    expect(within(list).getAllByRole('listitem')).toHaveLength(3);
    expect(within(list).getByRole('link', { name: '봄 모임' }).getAttribute('href')).toBe(
      '/notices/3',
    );
  });

  describe('글자나 도표가 있는 이미지 카드', () => {
    const poster = {
      id: 7,
      title: '봄 음악회',
      image: {
        ...photo,
        alt: '봄 음악회 포스터',
        longDescription: '4월 5일 오후 3시\n본당',
      },
      text: '무료로 관람합니다',
      href: '/notices/7',
    };
    const zoneItems = [poster, ...items];
    const tick = (ms: number) => {
      act(() => {
        vi.advanceTimersByTime(ms);
      });
    };
    const shown = (zone: HTMLElement) =>
      within(zone)
        .getAllByRole('group', { hidden: true })
        .findIndex((slide) => !slide.hidden);

    it('제목과 짧은 글이 늘 보이고 이미지 내용은 링크 밖의 버튼 하나로 연다(링크 이름이 짧다)', () => {
      render(<PopupZone title="알림" items={zoneItems} autoPlay={false} />);
      const zone = screen.getByRole('region', { name: '알림' });
      const slide = within(zone).getByRole('group', { name: '1 / 4' });

      const link = within(slide).getByRole('link');
      expect(link.textContent).toBe('봄 음악회무료로 관람합니다');
      expect(within(slide).getAllByRole('button')).toHaveLength(1);
      expect(within(link).getByRole('img', { name: '봄 음악회 포스터' })).toBeDefined();
      expect(link.querySelector('button')).toBeNull();
      const toggle = within(slide).getByRole('button', { name: '이미지 내용 글로 보기' });
      const panel = document.getElementById(toggle.getAttribute('aria-controls')!)!;
      expect(panel.hidden).toBe(true);
      fireEvent.click(toggle);
      expect(panel.hidden).toBe(false);
      expect(within(panel).getByText(/4월 5일 오후 3시/).textContent).toBe(
        '4월 5일 오후 3시\n본당',
      );
      // 펼친 글은 알림 영역 밖이다: 멈춘 동안 펼쳐도 긴 글이 저절로 읽히지 않는다. 알림 영역은 순서 글 하나뿐
      expect(panel.closest('[aria-live]')).toBeNull();
      expect(zone.querySelectorAll('[aria-live]')).toHaveLength(1);
      expect(zone.querySelector('[aria-live]')!.hasAttribute('data-kasl-carousel-position')).toBe(
        true,
      );

      // 글자가 없는 사진 카드와 글 카드는 짧은 글을 바로 보인다
      fireEvent.click(within(zone).getByRole('button', { name: '다음' }));
      const card = within(zone).getByRole('group', { name: '2 / 4' });
      expect(within(card).getByText('12월 3일 새벽')).toBeDefined();
      expect(within(card).queryByRole('button')).toBeNull();
      expect(card.hasAttribute('data-kasl-popup-card')).toBe(false);
    });

    it('"글로 보기"를 누르면 글이 카드를 덮고 초점이 그리로 간다. 가려진 것은 inert다', () => {
      render(<PopupZone title="알림" items={zoneItems} autoPlay={false} />);
      const slide = screen.getByRole('group', { name: '1 / 4' });
      const opener = within(slide).getByRole('button', { name: '이미지 내용 글로 보기' });
      expect(opener.textContent).toBe('글로 보기');
      expect(slide.hasAttribute('data-kasl-popup-card')).toBe(true);

      for (const closeBy of ['Escape', '닫기']) {
        fireEvent.click(opener);
        const dialog = within(slide).getByRole('dialog', { name: '이미지 내용' });
        expect(dialog.hasAttribute('aria-modal')).toBe(false);
        expect(document.activeElement).toBe(dialog);
        const covered = opener.parentElement!;
        expect(covered.hasAttribute('inert')).toBe(true);
        expect(covered.contains(slide.querySelector('a'))).toBe(true);

        if (closeBy === 'Escape') fireEvent.keyDown(dialog, { key: 'Escape' });
        else fireEvent.click(within(dialog).getByRole('button', { name: '닫기' }));
        expect(dialog.hidden).toBe(true);
        expect(covered.hasAttribute('inert')).toBe(false);
        expect(document.activeElement).toBe(opener);
      }
    });

    it('imageText="inline"이면 카드 안의 펼침이고, 그 모양만 지정하면 개발 콘솔에 오류로 알린다', () => {
      const error = vi.spyOn(console, 'error').mockImplementation(() => undefined);
      const looks = { textAlternative: { root: 'my-text' } };
      const inline = render(
        <PopupZone
          title="알림"
          items={zoneItems}
          autoPlay={false}
          imageText="inline"
          classNames={looks}
        />,
      );
      const toggle = screen.getByRole('button', { name: '이미지 내용 글로 보기' });
      expect(toggle.closest('.my-text')).not.toBeNull();
      expect(inline.container.querySelector('[data-kasl-popup-card],[role="dialog"]')).toBeNull();
      expect(error).not.toHaveBeenCalled();
      inline.unmount();

      render(<PopupZone title="알림" items={zoneItems} autoPlay={false} classNames={looks} />);
      expect(error).toHaveBeenCalledTimes(1);
      expect(error.mock.calls[0]?.[0]).toContain('imageText="inline"');
      error.mockRestore();
    });

    it('연 동안 자동 넘김을 멈추고, 닫으면 다시 넘긴다 (2.2.2)', () => {
      vi.useFakeTimers();
      render(<PopupZone title="알림" items={zoneItems} interval={5000} />);
      const zone = screen.getByRole('region', { name: '알림' });
      const toggle = within(zone).getByRole('button', { name: '이미지 내용 글로 보기' });

      fireEvent.click(toggle);
      tick(20000);
      expect(shown(zone)).toBe(0);
      expect(zone.hasAttribute('data-rotating')).toBe(false);

      // 닫으면 초점이 연 버튼으로 돌아가고, 그 초점이 영역을 떠나면 넘긴다
      fireEvent.click(within(zone).getByRole('button', { name: '닫기' }));
      act(() => {
        toggle.blur();
      });
      expect(zone.hasAttribute('data-rotating')).toBe(true);
      tick(5000);
      expect(shown(zone)).toBe(1);
    });

    it('연 채 다음 카드로 넘기면 닫힌다', () => {
      render(<PopupZone title="알림" items={zoneItems} autoPlay={false} />);
      const zone = screen.getByRole('region', { name: '알림' });
      const toggle = within(zone).getByRole('button', { name: '이미지 내용 글로 보기' });
      fireEvent.click(toggle);

      fireEvent.click(within(zone).getByRole('button', { name: '다음' }));
      fireEvent.click(within(zone).getByRole('button', { name: '이전' }));

      expect(toggle.getAttribute('aria-expanded')).toBe('false');
    });

    it('"전체 보기" 목록은 항목마다 제목과 짧은 글, 이미지 내용을 보인다', () => {
      render(<PopupZone title="알림" items={zoneItems} autoPlay={false} />);
      const button = screen.getByRole('button', { name: '알림 전체 보기' });
      fireEvent.click(button);

      const list = document.getElementById(button.getAttribute('aria-controls')!)!;
      const first = within(list).getAllByRole('listitem')[0]!;
      expect(within(first).getByRole('link', { name: '봄 음악회' })).toBeDefined();
      expect(first.textContent).toContain('무료로 관람합니다');
      expect(first.textContent).toContain('4월 5일 오후 3시\n본당');
    });
  });

  describe('한 화면에 팝업존이 여럿일 때', () => {
    const zones = (interval?: number) => {
      const timing = interval === undefined ? { autoPlay: false } : { interval };
      const { container } = render(
        <>
          <PopupZone title="상단 알림" items={items} placement="top" {...timing} />
          <PopupZone title="본문 알림" items={items} placement="content" {...timing} />
        </>,
      );
      return {
        container,
        top: screen.getByRole('region', { name: '상단 알림' }),
        content: screen.getByRole('region', { name: '본문 알림' }),
      };
    };
    const position = (zone: HTMLElement) =>
      zone.querySelector('[data-kasl-carousel-position]')!.textContent;

    it('id가 겹치지 않고, 버튼은 자기 영역의 카드와 목록을 가리킨다', () => {
      const { container, top, content } = zones();

      const ids = [...container.querySelectorAll('[id]')].map((element) => element.id);
      expect(new Set(ids).size).toBe(ids.length);
      for (const zone of [top, content]) {
        const controls = [...zone.querySelectorAll('[aria-controls]')];
        expect(controls.length).toBeGreaterThan(0);
        for (const control of controls) {
          const target = document.getElementById(control.getAttribute('aria-controls')!);
          expect(zone.contains(target)).toBe(true);
        }
      }
    });

    it('한 팝업존을 넘기거나 전체 보기를 펼쳐도 다른 팝업존은 그대로다', () => {
      const { top, content } = zones();

      fireEvent.click(within(content).getByRole('button', { name: '다음' }));
      fireEvent.click(within(content).getByRole('button', { name: '본문 알림 전체 보기' }));

      expect([position(top), position(content)]).toEqual(['1 / 3', '2 / 3']);
      expect(
        within(top)
          .getByRole('button', { name: '상단 알림 전체 보기' })
          .getAttribute('aria-expanded'),
      ).toBe('false');
    });

    it('한 팝업존의 자동 넘김을 정지해도 다른 팝업존은 계속 넘어간다 (2.2.2)', () => {
      vi.useFakeTimers();
      const { top, content } = zones(5000);

      fireEvent.click(within(top).getByRole('button', { name: '자동 넘김 정지' }));
      act(() => {
        vi.advanceTimersByTime(5000);
      });

      expect([position(top), position(content)]).toEqual(['1 / 3', '2 / 3']);
      expect(within(top).getByRole('button', { name: '자동 넘김 시작' })).toBeDefined();
      expect(within(content).getByRole('button', { name: '자동 넘김 정지' })).toBeDefined();
    });
  });

  it('공지가 하나면 넘길 것이 없으므로 버튼을 그리지 않는다', () => {
    render(<PopupZone title="알림" items={items.slice(0, 1)} />);

    expect(screen.queryByRole('button')).toBeNull();
    expect(screen.getByRole('link', { name: /점검 안내/ })).toBeDefined();
  });

  it('서버가 없는 값을 null로 내도 이미지·글·링크 없이 제목만 그린다', () => {
    render(
      <PopupZone
        title="알림"
        items={[{ id: 9, title: '휴관 안내', image: null, text: null, href: null }]}
      />,
    );

    expect(screen.getByText('휴관 안내')).toBeDefined();
    expect(screen.queryByRole('img')).toBeNull();
    expect(screen.queryByRole('link')).toBeNull();
  });
});

describe('Gallery', () => {
  const items = [
    { id: 1, image: photo, caption: '2026년 봄' },
    { id: 2, image: { ...photo, alt: '' } },
    { id: 3, image: { ...photo, alt: '회관 앞' } },
  ];

  it('작은 사진은 이름이 있는 버튼이다 (대체 텍스트가 없으면 순서로 부른다)', () => {
    render(<Gallery items={items} />);

    expect(screen.getByRole('button', { name: '봄 모임 단체 사진 크게 보기' })).toBeDefined();
    expect(screen.getByRole('button', { name: '사진 2 크게 보기' })).toBeDefined();
  });

  it('확대 보기는 대화상자로 열리고 버튼·화살표·스와이프로 넘기며 순서를 알린다', () => {
    render(<Gallery items={items} />);
    const thumbnail = screen.getByRole('button', { name: '봄 모임 단체 사진 크게 보기' });
    thumbnail.focus();
    fireEvent.click(thumbnail);

    const dialog = screen.getByRole('dialog', { name: '사진 크게 보기' });
    const position = dialog.querySelector('[aria-live="polite"]')!;
    expect(document.activeElement).toBe(within(dialog).getByRole('button', { name: '닫기' }));
    expect(position.textContent).toBe('1 / 3');
    expect(within(dialog).getByText('2026년 봄')).toBeDefined();

    fireEvent.click(within(dialog).getByRole('button', { name: '다음 사진' }));
    expect(position.textContent).toBe('2 / 3');
    fireEvent.keyDown(within(dialog).getByRole('button', { name: '닫기' }), { key: 'ArrowRight' });
    expect(position.textContent).toBe('3 / 3');
    fireEvent.keyDown(within(dialog).getByRole('button', { name: '닫기' }), { key: 'ArrowRight' });
    expect(position.textContent).toBe('1 / 3');
    fireEvent.click(within(dialog).getByRole('button', { name: '이전 사진' }));
    expect(position.textContent).toBe('3 / 3');

    const figure = dialog.querySelector('figure')!;
    fireEvent.pointerDown(figure, { clientX: 100 });
    fireEvent.pointerUp(figure, { clientX: 200 });
    expect(position.textContent).toBe('2 / 3');

    fireEvent.keyDown(dialog, { key: 'Escape' });
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(document.activeElement).toBe(thumbnail);
  });
});

describe('NewWindowLink', () => {
  it('새 창임을 아이콘과 화면 낭독기용 글자로 미리 알린다', () => {
    render(<NewWindowLink href="https://example.org/">운영 안내서</NewWindowLink>);

    const link = screen.getByRole('link', { name: '운영 안내서 (새 창)' });
    expect(link.getAttribute('target')).toBe('_blank');
    expect(link.getAttribute('rel')).toBe('noopener noreferrer');
    expect(link.querySelector('[data-kasl-new-window]')!.getAttribute('aria-hidden')).toBe('true');
  });
});

describe('Video와 Audio', () => {
  it('자동 재생이면 항상 무음이다', () => {
    render(<Video title="Intro" src="/intro.mp4" autoPlay transcript="scene description" />);
    const video = screen.getByLabelText<HTMLVideoElement>('Intro');

    expect(video.autoplay).toBe(true);
    expect(video.muted).toBe(true);
  });

  it('자동 재생하면서 조작 막대가 없으면 정지·재생 버튼을 둔다', () => {
    render(<Video title="Background" src="/bg.mp4" autoPlay loop />);
    const video = screen.getByLabelText<HTMLVideoElement>('Background');
    const pause = vi.spyOn(video, 'pause').mockImplementation(() => undefined);
    // jsdom은 재생하지 않는다. 재생 중인 상태를 흉내 낸다
    Object.defineProperty(video, 'paused', { get: () => false });

    expect(video.controls).toBe(false);
    fireEvent.click(screen.getByRole('button', { name: '동영상 정지' }));

    expect(pause).toHaveBeenCalledOnce();
    fireEvent.pause(video);
    expect(screen.getByRole('button', { name: '동영상 재생' })).toBeDefined();
  });

  it('"움직임 줄이기" 설정이면 자동 재생하지 않는다', () => {
    vi.stubGlobal('matchMedia', (query: string) => ({
      matches: query.includes('reduce'),
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
    }));

    render(<Video title="Background" src="/bg.mp4" autoPlay loop />);

    expect(screen.getByLabelText<HTMLVideoElement>('Background').autoplay).toBe(false);
    expect(screen.getByRole('button', { name: '동영상 재생' })).toBeDefined();
  });

  it('자막 트랙을 넣고 대본을 동영상 바로 아래에 그린다', () => {
    render(
      <Video
        title="Intro"
        src="/intro.mp4"
        captions={[{ src: '/intro.ko.vtt', srcLang: 'ko', label: '한국어' }]}
        transcript={<p>대본 내용</p>}
      />,
    );
    const video = screen.getByLabelText<HTMLVideoElement>('Intro');

    expect(video.controls).toBe(true);
    expect(video.muted).toBe(false);
    expect(video.querySelector('track')!.getAttribute('kind')).toBe('captions');
    expect(video.nextElementSibling!.textContent).toBe('대본 내용');
  });

  it('오디오도 자동 재생이면 무음이고 조작 막대를 항상 보인다', () => {
    render(<Audio title="Sermon" src="/a.mp3" autoPlay transcript="text" />);
    const audio = screen.getByLabelText<HTMLAudioElement>('Sermon');

    expect(audio.muted).toBe(true);
    expect(audio.controls).toBe(true);
    expect(audio.nextElementSibling!.textContent).toBe('text');
  });
});

describe('Image', () => {
  it('buildSrcSet: 사본과 보관본을 모두 폭 순서로 후보에 넣는다', () => {
    expect(buildSrcSet(photo)).toBe(
      'https://media.example/a/480.webp 480w, https://media.example/a/960.webp 960w, ' +
        'https://media.example/a/1440.webp 1440w, https://media.example/a/2048.webp 2048w',
    );
  });

  it('buildSrcSet: 사본이 480 하나뿐인 슬롯도 보관본이 후보에 들어간다', () => {
    const portrait: PublicImage = {
      ...photo,
      url: '/p/640.webp',
      width: 640,
      height: 853,
      variants: [{ width: 480, url: '/p/480.webp' }],
    };

    expect(buildSrcSet(portrait)).toBe('/p/480.webp 480w, /p/640.webp 640w');
  });

  it('buildSrcSet: 보관본과 폭이 같은 사본이 있으면 한 번만 넣는다', () => {
    const small: PublicImage = {
      ...photo,
      url: '/s/original.webp',
      width: 480,
      height: 320,
      variants: [{ width: 480, url: '/s/480.webp' }],
    };

    expect(buildSrcSet(small)).toBe('/s/480.webp 480w');
  });

  it('보관본의 크기, 대체 텍스트, 슬롯의 기본 sizes를 넣는다', () => {
    render(<Image file={photo} slot="gallery" />);
    const image = screen.getByRole<HTMLImageElement>('img', { name: '봄 모임 단체 사진' });

    expect(image.getAttribute('width')).toBe('2048');
    expect(image.getAttribute('height')).toBe('1365');
    expect(image.getAttribute('sizes')).toBe('(min-width: 1024px) 1024px, 100vw');
    expect(image.getAttribute('srcset')).toBe(buildSrcSet(photo));
    // srcset을 모르는 환경: 슬롯 표시 폭(1024) 이상에서 가장 작은 후보
    expect(image.getAttribute('src')).toBe('https://media.example/a/1440.webp');
    expect(image.style.objectFit).toBe('');
  });

  it('이미지 내용을 옮긴 글은 이미지 뒤의 펼침으로 보이고, 링크·버튼 안이면 longDescription={false}로 끈다', () => {
    const chart = {
      ...photo,
      alt: '연도별 회원 수',
      longDescription: '2024년 120명\n2025년 150명',
    };
    const { unmount } = render(<Image file={chart} />);
    const toggle = screen.getByRole('button', { name: '이미지 내용 글로 보기' });
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    const panel = document.getElementById(toggle.getAttribute('aria-controls')!)!;
    expect(panel.hidden).toBe(true);

    fireEvent.click(toggle);

    expect(toggle.getAttribute('aria-expanded')).toBe('true');
    expect(panel.hidden).toBe(false);
    expect(panel.textContent).toBe('2024년 120명\n2025년 150명');
    unmount();

    render(<Image file={chart} longDescription={false} />);
    expect(screen.queryByRole('button')).toBeNull();
  });

  it('장식용 이미지는 빈 alt로 낸다', () => {
    const { container } = render(<Image file={{ ...photo, alt: '' }} sizes="50vw" />);
    const image = container.querySelector('img')!;

    expect(image.getAttribute('alt')).toBe('');
    expect(image.getAttribute('sizes')).toBe('50vw');
  });

  it('고정 비율 슬롯은 잘라 보여 주고 기준점을 object-position으로 쓴다', () => {
    render(<Image file={photo} slot="portrait" />);
    const image = screen.getByRole<HTMLImageElement>('img');

    expect(image.style.aspectRatio).toBe('3 / 4');
    expect(image.style.objectFit).toBe('cover');
    expect(image.style.objectPosition).toBe('25% 80%');
    expect(focalPosition({ ...photo, focalPoint: null })).toBe('50% 50%');
  });

  it('ResponsiveImage는 사이트 설정 없이 받은 배치로 그린다', () => {
    render(<ResponsiveImage file={photo} layout={{ displayWidth: 960, aspect: '1:1' }} />);
    const image = screen.getByRole<HTMLImageElement>('img');

    expect(image.getAttribute('sizes')).toBe('(min-width: 960px) 960px, 100vw');
    expect(image.getAttribute('src')).toBe('https://media.example/a/960.webp');
    expect(image.style.aspectRatio).toBe('1 / 1');
    expect(image.style.objectFit).toBe('cover');
  });

  it('ResponsiveImage는 배치가 없으면 화면 폭이고 자르지 않는다', () => {
    render(<ResponsiveImage file={photo} />);
    const image = screen.getByRole<HTMLImageElement>('img');

    expect(image.getAttribute('sizes')).toBe('100vw');
    expect(image.style.objectFit).toBe('');
  });

  it('슬롯 값은 사이트 설정에서 읽는다', () => {
    render(
      <ImageSlotsProvider
        value={{ hero: { displayWidth: 1440, variants: [960, 1440], aspect: '16:9' } }}
      >
        <Image file={photo} slot="hero" />
      </ImageSlotsProvider>,
    );
    const image = screen.getByRole<HTMLImageElement>('img');

    expect(image.getAttribute('sizes')).toBe('(min-width: 1440px) 1440px, 100vw');
    expect(image.style.aspectRatio).toBe('16 / 9');
  });
});

describe('useForm과 useField', () => {
  interface Values {
    name: string;
    email: string;
  }

  function Field({
    label,
    binding,
  }: {
    label: string;
    binding: ReturnType<ReturnType<typeof useForm<Values>>['field']>;
  }) {
    const field = useField({ error: binding.error, required: true });
    return (
      <div>
        <label {...field.labelProps}>{label}</label>
        <input
          {...field.controlProps}
          ref={binding.inputRef}
          value={binding.value}
          onChange={(event) => {
            binding.onChange(event.target.value);
          }}
        />
        {binding.error !== undefined && <p {...field.errorProps}>{binding.error}</p>}
      </div>
    );
  }

  function Form({ onSubmit }: { onSubmit: (values: Values) => Promise<undefined> | undefined }) {
    const form = useForm<Values>({
      initialValues: { name: '', email: '' },
      validate: (values) => ({
        ...(values.email.includes('@')
          ? {}
          : { email: 'Enter an email address like a@example.org.' }),
        ...(values.name === '' ? { name: 'Enter your name.' } : {}),
      }),
      onSubmit,
    });
    return (
      <form noValidate aria-label="profile" onSubmit={form.handleSubmit}>
        <Field label="Name" binding={form.field('name')} />
        <Field label="Email" binding={form.field('email')} />
        <button type="submit">Save</button>
        {form.submitError !== null && <p role="alert">failed</p>}
      </form>
    );
  }

  const input = (name: string) => screen.getByRole<HTMLInputElement>('textbox', { name });

  it('오류를 칸에 연결하고, 화면에서 가장 앞에 있는 오류 칸으로 초점을 옮기고, 알린다', () => {
    const onSubmit = vi.fn();
    render(<LiveRegion />);
    render(<Form onSubmit={onSubmit} />);
    fireEvent.change(input('Email'), { target: { value: 'wrong' } });

    fireEvent.submit(screen.getByRole('form'));

    expect(onSubmit).not.toHaveBeenCalled();
    expect(document.activeElement).toBe(input('Name'));
    expect(input('Name').getAttribute('aria-invalid')).toBe('true');
    expect(
      document.getElementById(input('Name').getAttribute('aria-describedby')!)!.textContent,
    ).toBe('Enter your name.');
    expect(input('Name').required).toBe(true);
    expect(
      document.querySelector(`[${LIVE_REGION_ATTRIBUTE}] [role="alert"]`)!.textContent,
    ).toContain('오류가 2개');
  });

  it('다른 칸이 막혔을 때만 본문을 검사하고, 본문도 막혔으면 세어 한 번 알린다. 초점은 막힌 첫 칸이다', () => {
    const checkBody = vi.fn(() => false);
    const onSubmit = vi.fn(() => undefined);
    function WithBody() {
      const form = useForm({
        initialValues: { title: '' },
        validate: (values): FormErrors<{ title: string }> =>
          values.title === '' ? { title: 'Enter a title.' } : {},
        checkBody,
        onSubmit,
      });
      return (
        <form noValidate aria-label="post" onSubmit={form.handleSubmit}>
          <Field label="Title" binding={form.field('title')} />
        </form>
      );
    }
    render(<LiveRegion />);
    render(<WithBody />);
    const announced = () =>
      document.querySelector(`[${LIVE_REGION_ATTRIBUTE}] [role="alert"]`)!.textContent;

    fireEvent.submit(screen.getByRole('form'));
    expect(checkBody).toHaveBeenCalledTimes(1);
    expect(announced().match(/오류가 \d개/g)).toEqual(['오류가 2개']);
    expect(document.activeElement).toBe(input('Title'));

    checkBody.mockReturnValue(true);
    fireEvent.submit(screen.getByRole('form'));
    expect(announced().match(/오류가 \d개/g)).toEqual(['오류가 1개']);

    // 막힌 칸이 없으면 부르지 않는다: 저장할 때 본문 칸이 스스로 알린다
    checkBody.mockClear();
    fireEvent.change(input('Title'), { target: { value: 'Spring' } });
    fireEvent.submit(screen.getByRole('form'));
    expect(checkBody).not.toHaveBeenCalled();
  });

  it('폼 안에서 띄운 대화상자(포털)의 폼이 낸 제출은 이 폼의 제출로 다루지 않는다', () => {
    // 본문 에디터의 "이미지 추가"처럼, 폼 안의 부품이 문서의 다른 자리(포털)에 자기 폼을 그리는 경우다.
    // 그 폼의 submit은 React 트리를 따라 바깥 폼의 onSubmit까지 올라온다
    function WithDialog({ onSubmit }: { onSubmit: () => undefined }) {
      const form = useForm<Values>({
        initialValues: { name: 'Kim', email: 'kim@example.org' },
        onSubmit,
      });
      return (
        <form noValidate aria-label="outer" onSubmit={form.handleSubmit}>
          {createPortal(
            <form
              aria-label="dialog"
              onSubmit={(event) => {
                event.preventDefault();
              }}
            />,
            document.body,
          )}
        </form>
      );
    }
    const onSubmit = vi.fn(() => undefined);
    render(<WithDialog onSubmit={onSubmit} />);

    fireEvent.submit(screen.getByRole('form', { name: 'dialog' }));
    expect(onSubmit).not.toHaveBeenCalled();

    fireEvent.submit(screen.getByRole('form', { name: 'outer' }));
    return vi.waitFor(() => {
      expect(onSubmit).toHaveBeenCalledTimes(1);
    });
  });

  it('오류가 나도 입력값을 지우지 않고, 고친 칸의 오류만 지운다', () => {
    render(<Form onSubmit={vi.fn()} />);
    fireEvent.change(input('Email'), { target: { value: 'wrong' } });
    fireEvent.submit(screen.getByRole('form'));

    expect(input('Email').value).toBe('wrong');
    fireEvent.change(input('Name'), { target: { value: 'Kim' } });

    expect(input('Name').hasAttribute('aria-invalid')).toBe(false);
    expect(input('Email').getAttribute('aria-invalid')).toBe('true');
  });

  it('검사를 통과하면 값을 보내고, 던진 오류는 submitError로 돌려준다', async () => {
    const onSubmit = vi.fn((_: Values) => Promise.reject(new Error('down')));
    render(<Form onSubmit={onSubmit} />);
    fireEvent.change(input('Name'), { target: { value: 'Kim' } });
    fireEvent.change(input('Email'), { target: { value: 'kim@example.org' } });

    fireEvent.submit(screen.getByRole('form'));

    expect(await screen.findByRole('alert')).toBeDefined();
    expect(onSubmit).toHaveBeenCalledWith({ name: 'Kim', email: 'kim@example.org' });
    expect(input('Name').value).toBe('Kim');
  });

  it('보내는 중에 다시 제출해도 한 번만 보낸다', async () => {
    let finish: (value: undefined) => void = () => undefined;
    const onSubmit = vi.fn(
      (_: Values) =>
        new Promise<undefined>((resolve) => {
          finish = resolve;
        }),
    );
    render(<Form onSubmit={onSubmit} />);
    fireEvent.change(input('Name'), { target: { value: 'Kim' } });
    fireEvent.change(input('Email'), { target: { value: 'kim@example.org' } });

    fireEvent.submit(screen.getByRole('form'));
    fireEvent.submit(screen.getByRole('form'));
    await vi.waitFor(() => {
      expect(onSubmit).toHaveBeenCalledTimes(1);
    });
    fireEvent.submit(screen.getByRole('form'));
    expect(onSubmit).toHaveBeenCalledTimes(1);

    // 끝난 뒤에는 다시 보낼 수 있다
    await act(async () => {
      finish(undefined);
      await Promise.resolve();
    });
    fireEvent.submit(screen.getByRole('form'));
    await vi.waitFor(() => {
      expect(onSubmit).toHaveBeenCalledTimes(2);
    });
  });

  it('화면에 없는 칸의 서버 오류는 submitError(UnplacedFieldErrors)로 돌려준다', async () => {
    function ServerForm() {
      const form = useForm<Values>({
        initialValues: { name: 'Kim', email: 'kim@example.org' },
        onSubmit: () =>
          ({ name: 'Name is taken.', 'items[0]': 'Choose a kind.' }) as FormErrors<Values>,
      });
      return (
        <form noValidate aria-label="server" onSubmit={form.handleSubmit}>
          <Field label="Name" binding={form.field('name')} />
          <p data-testid="failure">{unplacedFieldErrorText(form.submitError) ?? ''}</p>
        </form>
      );
    }
    render(<ServerForm />);

    fireEvent.submit(screen.getByRole('form'));

    await vi.waitFor(() => {
      expect(screen.getByTestId('failure').textContent).toBe('Choose a kind.');
    });
    expect(input('Name').getAttribute('aria-invalid')).toBe('true');
  });

  it('showErrors를 직접 불러도 화면에 없는 칸의 오류는 submitError에 남고, 다음 검사에서 지워진다', () => {
    const logged = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    function DirectForm() {
      const form = useForm<Values>({ initialValues: { name: '', email: '' }, onSubmit: vi.fn() });
      return (
        <form noValidate aria-label="direct" onSubmit={form.handleSubmit}>
          <Field label="Name" binding={form.field('name')} />
          <p data-testid="failure">{unplacedFieldErrorText(form.submitError) ?? ''}</p>
          <button
            type="button"
            onClick={() => {
              form.showErrors({ password: 'Wrong password.' } as FormErrors<Values>);
            }}
          >
            unplaced
          </button>
          <button
            type="button"
            onClick={() => {
              form.showErrors({ name: 'Name is taken.' });
            }}
          >
            placed
          </button>
        </form>
      );
    }
    render(<DirectForm />);

    fireEvent.click(screen.getByRole('button', { name: 'unplaced' }));
    expect(screen.getByTestId('failure').textContent).toBe('Wrong password.');
    // 칸 이름이 어긋난 것은 개발할 때 드러난다
    expect(logged).toHaveBeenCalledWith('폼에 없는 칸의 오류: password');

    fireEvent.click(screen.getByRole('button', { name: 'placed' }));
    expect(screen.getByTestId('failure').textContent).toBe('');
    expect(document.activeElement).toBe(input('Name'));
    logged.mockRestore();
  });

  it('레이블은 입력과 1:1로 연결된다', () => {
    render(<Form onSubmit={vi.fn()} />);

    const labels = [...document.querySelectorAll('label')];
    expect(labels.map((label) => label.htmlFor)).toEqual([input('Name').id, input('Email').id]);
    expect(new Set(labels.map((label) => label.htmlFor)).size).toBe(2);
  });

  it('fieldErrorsFromApi: 서버의 검증 오류(메시지 키)를 칸 오류로 바꾼다', () => {
    const error = new ApiError('validation', 400, {
      errors: [
        { field: 'title', message: 'kasl.validation.required' },
        { field: 'title', message: 'kasl.validation.length' },
      ],
    });

    expect(fieldErrorsFromApi(error, (fieldError) => `[${fieldError.message}]`)).toEqual({
      title: '[kasl.validation.required]',
    });
    expect(fieldErrorsFromApi(new Error('other'), () => '')).toBeUndefined();
  });
});
