// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { Accordion as HeadlessAccordion } from '../../src/headless/Accordion.tsx';
import { Accordion } from '../../src/ui/Accordion.tsx';

/*
 * APG Accordion (https://www.w3.org/WAI/ARIA/apg/patterns/accordion/)의 키보드 표와 역할·속성 표를 그대로 옮긴 테스트다.
 * Enter·Space는 기본 `<button>`이 누름으로 바꾸므로 여기서는 누름으로 보고, 실제 키 입력은 E2E(`e2e/components/accordion.spec.ts`)가 본다.
 */

afterEach(() => {
  cleanup();
});

const items = [
  { id: 'q1', title: 'Question 1', content: 'Answer 1' },
  { id: 'q2', title: 'Question 2', content: 'Answer 2' },
  { id: 'q3', title: 'Question 3', content: 'Answer 3' },
];

const button = (index: number) => screen.getByRole('button', { name: `Question ${String(index)}` });
const panelOf = (element: HTMLElement) =>
  document.getElementById(element.getAttribute('aria-controls') ?? '');

describe.each([
  ['headless', HeadlessAccordion],
  ['ui', Accordion],
] as const)('%s Accordion', (_, Component) => {
  describe('역할·속성', () => {
    it('머리는 지정한 단계의 제목 요소 안에 있는 버튼 하나다', () => {
      render(<Component items={items} headingLevel={3} />);

      const headings = screen.getAllByRole('heading', { level: 3 });
      expect(headings).toHaveLength(3);
      expect(headings[0]?.children).toHaveLength(1);
      expect(button(1).parentElement?.tagName).toBe('H3');
    });

    it('aria-expanded가 상태를 알리고 aria-controls가 구역을 가리킨다. 접힌 구역은 hidden이다', () => {
      render(<Component items={items} headingLevel={2} />);
      const panel = panelOf(button(1));

      expect(button(1).getAttribute('aria-expanded')).toBe('false');
      expect(panel?.hidden).toBe(true);
      fireEvent.click(button(1));
      expect(button(1).getAttribute('aria-expanded')).toBe('true');
      expect(panel?.hidden).toBe(false);
      expect(panel?.textContent).toBe('Answer 1');
    });

    it('구역이 6개 이하면 머리와 연결된 region이고, 많으면 region을 두지 않는다', () => {
      const { unmount } = render(
        <Component items={items} headingLevel={3} defaultOpenIds={['q1']} />,
      );
      expect(screen.getByRole('region', { name: 'Question 1' }).textContent).toBe('Answer 1');
      unmount();

      const many = Array.from({ length: 7 }, (_, index) => ({
        id: `m${String(index)}`,
        title: `Many ${String(index)}`,
        content: `Body ${String(index)}`,
      }));
      render(<Component items={many} headingLevel={3} defaultOpenIds={['m0']} />);
      expect(screen.queryByRole('region')).toBeNull();
      expect(screen.getByText('Body 0').hidden).toBe(false);
    });

    it('하나만 펼치고 접을 수 없게 하면 펼친 머리는 aria-disabled이고 눌러도 접히지 않는다', () => {
      render(
        <Component
          items={items}
          headingLevel={3}
          multiple={false}
          collapsible={false}
          defaultOpenIds={['q1']}
        />,
      );

      expect(button(1).getAttribute('aria-disabled')).toBe('true');
      fireEvent.click(button(1));
      expect(button(1).getAttribute('aria-expanded')).toBe('true');
      fireEvent.click(button(2));
      expect(button(1).getAttribute('aria-expanded')).toBe('false');
      expect(button(1).hasAttribute('aria-disabled')).toBe(false);
      expect(button(2).getAttribute('aria-disabled')).toBe('true');
    });
  });

  describe('키보드', () => {
    it('위·아래 화살표는 머리 사이를 옮기고 끝에서 이어진다. Home·End는 처음과 끝으로 간다', () => {
      render(<Component items={items} headingLevel={3} />);

      button(1).focus();
      fireEvent.keyDown(button(1), { key: 'ArrowDown' });
      expect(document.activeElement).toBe(button(2));
      fireEvent.keyDown(button(2), { key: 'End' });
      expect(document.activeElement).toBe(button(3));
      fireEvent.keyDown(button(3), { key: 'ArrowDown' });
      expect(document.activeElement).toBe(button(1));
      fireEvent.keyDown(button(1), { key: 'ArrowUp' });
      expect(document.activeElement).toBe(button(3));
      fireEvent.keyDown(button(3), { key: 'Home' });
      expect(document.activeElement).toBe(button(1));
    });

    it('좌·우 화살표는 쓰지 않는다 (구역 안의 입력란 등에 넘긴다)', () => {
      render(<Component items={items} headingLevel={3} />);

      button(1).focus();
      fireEvent.keyDown(button(1), { key: 'ArrowRight' });
      expect(document.activeElement).toBe(button(1));
    });
  });

  describe('상태', () => {
    it('multiple=false면 다른 머리를 펼칠 때 앞의 것이 접힌다', () => {
      render(<Component items={items} headingLevel={3} multiple={false} />);

      fireEvent.click(button(1));
      fireEvent.click(button(2));
      expect(button(1).getAttribute('aria-expanded')).toBe('false');
      expect(button(2).getAttribute('aria-expanded')).toBe('true');
      fireEvent.click(button(2));
      expect(button(2).getAttribute('aria-expanded')).toBe('false');
    });

    it('value를 주면 밖에서 상태를 쥐고 onChange로 바뀔 값을 알린다', () => {
      const onChange = vi.fn();
      function Controlled() {
        const [open, setOpen] = useState<readonly string[]>(['q2']);
        return (
          <Component
            items={items}
            headingLevel={3}
            value={open}
            onChange={(next) => {
              onChange(next);
              setOpen(next);
            }}
          />
        );
      }
      render(<Controlled />);

      expect(button(2).getAttribute('aria-expanded')).toBe('true');
      fireEvent.click(button(1));
      expect(onChange).toHaveBeenLastCalledWith(['q2', 'q1']);
      expect(button(1).getAttribute('aria-expanded')).toBe('true');
    });
  });
});

describe('ui Accordion의 모양', () => {
  it('화살표 아이콘은 장식이라 버튼 이름에 들어가지 않는다', () => {
    render(<Accordion items={items} headingLevel={3} className="mt-4" />);

    const icon = button(1).querySelector('svg');
    expect(icon?.getAttribute('aria-hidden')).toBe('true');
    expect(button(1).textContent).toBe('Question 1');
  });

  it('바깥 상자에 className을 더한다', () => {
    const { container } = render(<Accordion items={items} headingLevel={3} className="mt-4" />);

    expect(container.firstElementChild?.classList.contains('mt-4')).toBe(true);
  });
});
