// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { Carousel as HeadlessCarousel } from '../../src/headless/Carousel.tsx';
import { CAROUSEL_CLASS_NAMES, Carousel, type CarouselProps } from '../../src/ui/Carousel.tsx';

/*
 * APG Carousel (https://www.w3.org/WAI/ARIA/apg/patterns/carousel/, 기본형)의 키보드 표와 역할·속성 표,
 * 그리고 KWCAG 6.2.2(정지 수단). 자동 넘김의 시간 규칙(마우스·초점으로 멈춤)은 `test/headless-parts.test.tsx`가 자세히 본다.
 * 버튼의 Enter·Space는 기본 `<button>`이 누름으로 바꾸므로 여기서는 누름으로 본다.
 */

beforeEach(() => {
  vi.useFakeTimers();
});

afterEach(() => {
  cleanup();
  vi.useRealTimers();
});

/** 두 부품이 함께 받는 속성만 쓴다 (제네릭 부품 둘의 합집합은 JSX로 부를 수 없다) */
type CarouselComponent = (props: {
  label: string;
  items: readonly string[];
  getKey: (item: string) => string;
  renderItem: (item: string) => ReactNode;
}) => ReactNode;

const renderCarousel = (Component: CarouselComponent) =>
  render(
    <Component
      label="Highlights"
      items={['one', 'two', 'three']}
      getKey={(item) => item}
      renderItem={(item) => <p>{item}</p>}
    />,
  );

const root = () => screen.getByRole('region', { name: 'Highlights' });
const visible = () =>
  within(root())
    .getAllByRole('group')
    .filter((slide) => !slide.hidden)
    .map((slide) => slide.textContent);

describe.each([
  ['headless', HeadlessCarousel],
  ['ui', Carousel],
] as const)('%s Carousel', (_, Component) => {
  describe('역할·속성', () => {
    it('캐러셀은 이름과 aria-roledescription("슬라이드 쇼")을 가진 구역이다', () => {
      renderCarousel(Component);

      expect(root().tagName).toBe('SECTION');
      expect(root().getAttribute('aria-roledescription')).toBe('슬라이드 쇼');
    });

    it('슬라이드는 "n / 전체" 이름과 aria-roledescription("슬라이드")을 가진 group이고, 지금 것만 보인다', () => {
      renderCarousel(Component);

      const slides = within(root()).getAllByRole('group', { hidden: true });
      expect(slides.map((slide) => slide.getAttribute('aria-label'))).toEqual([
        '1 / 3',
        '2 / 3',
        '3 / 3',
      ]);
      expect(slides[0]?.getAttribute('aria-roledescription')).toBe('슬라이드');
      expect(visible()).toEqual(['one']);
    });

    it('정지·이전·다음 버튼이 슬라이드보다 앞에 있고 정지 버튼이 맨 앞이다 (KWCAG 6.2.2)', () => {
      renderCarousel(Component);

      const buttons = within(root()).getAllByRole('button');
      expect(buttons.map((button) => button.textContent)).toEqual([
        '자동 넘김 정지',
        '이전',
        '다음',
      ]);
      const slides = document.getElementById(buttons[1]!.getAttribute('aria-controls')!)!;
      expect(
        buttons[0]!.compareDocumentPosition(slides) & Node.DOCUMENT_POSITION_FOLLOWING,
      ).toBeTruthy();
      // 알림 영역은 순서 글에만 있다. 슬라이드 본문은 그 밖이다(펼친 긴 글이 저절로 읽히지 않게)
      expect(slides.closest('[aria-live]')).toBeNull();
      expect(root().querySelectorAll('[aria-live]')).toHaveLength(1);
    });

    it('자동으로 넘어가는 동안 순서 글의 aria-live는 "off", 멈추면 "polite"다', () => {
      renderCarousel(Component);
      const slides = root().querySelector('[aria-live]')!;

      expect(slides.getAttribute('aria-live')).toBe('off');
      fireEvent.click(within(root()).getByRole('button', { name: '자동 넘김 정지' }));
      expect(slides.getAttribute('aria-live')).toBe('polite');
    });
  });

  describe('키보드 (버튼의 Enter·Space = 누름)', () => {
    it('다음·이전은 슬라이드를 옮기고 끝에서 이어진다', () => {
      renderCarousel(Component);

      fireEvent.click(within(root()).getByRole('button', { name: '다음' }));
      expect(visible()).toEqual(['two']);
      fireEvent.click(within(root()).getByRole('button', { name: '이전' }));
      fireEvent.click(within(root()).getByRole('button', { name: '이전' }));
      expect(visible()).toEqual(['three']);
    });

    it('정지 버튼은 자동 넘김을 멈추고 이름이 "자동 넘김 시작"으로 바뀐다. 다시 누르면 넘어간다', () => {
      renderCarousel(Component);
      const toggle = within(root()).getAllByRole('button')[0]!;

      fireEvent.click(toggle);
      expect(toggle.textContent).toBe('자동 넘김 시작');
      act(() => {
        vi.advanceTimersByTime(20_000);
      });
      expect(visible()).toEqual(['one']);

      fireEvent.click(toggle);
      expect(toggle.textContent).toBe('자동 넘김 정지');
      act(() => {
        vi.advanceTimersByTime(5000);
      });
      expect(visible()).toEqual(['two']);
    });
  });
});

describe('ui Carousel의 모양', () => {
  const renderStyled = (props: Partial<CarouselProps<string>>) => {
    render(
      <Carousel
        label="Highlights"
        items={['one', 'two']}
        getKey={(item) => item}
        renderItem={(item) => <p>{item}</p>}
        {...props}
      />,
    );
    return {
      controls: within(root()).getAllByRole('button')[0]!.parentElement!,
      slides: within(root()).getAllByRole('group')[0]!.parentElement!,
    };
  };

  it('bordered={false}면 슬라이드의 테두리와 안쪽 여백이 없다', () => {
    expect(renderStyled({}).slides.className).toBe(CAROUSEL_CLASS_NAMES.slides);
    cleanup();
    expect(renderStyled({ bordered: false }).slides.className).toBe('');
  });

  it('classNames는 준 부분만 기본 모양을 대신하고, 정지 버튼은 슬라이드보다 앞에 있다', () => {
    const { controls, slides } = renderStyled({
      bordered: false,
      className: 'mt-4',
      classNames: { root: 'grid', slides: 'rounded-card' },
    });

    expect(root().className).toBe('grid mt-4');
    expect(slides.className).toBe('rounded-card');
    expect(controls.className).toBe(CAROUSEL_CLASS_NAMES.controls);
    expect(controls.compareDocumentPosition(slides)).toBe(Node.DOCUMENT_POSITION_FOLLOWING);
    expect(controls.querySelector('button')?.textContent).toBe('자동 넘김 정지');
  });

  it('바깥 상자에 className을 더하고, 버튼은 글자가 있는 버튼이다', () => {
    render(
      <Carousel
        label="Highlights"
        items={['one', 'two']}
        getKey={(item) => item}
        renderItem={(item) => <p>{item}</p>}
        className="mt-4"
      />,
    );

    expect(root().classList.contains('mt-4')).toBe(true);
    for (const button of within(root()).getAllByRole('button')) {
      expect(button.textContent).not.toBe('');
      expect(button.className).toContain('min-h-10');
    }
  });
});
