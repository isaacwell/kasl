// @vitest-environment jsdom
import { act, cleanup, fireEvent, render } from '@testing-library/react';
import { useRef } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { usePinnedHeader } from '../src/admin/pinned-header.ts';

/** 창 위쪽에 고정하는 머리글: 고정하는 조건과 초점이 머리글에 가리지 않게 옮기는 것. 실제 배치는 e2e(`pinned-header.spec.ts`)가 본다 */

const HEADER_HEIGHT = 80;
const rects = new Map<string, { top: number; height: number }>();

function Probe({ wide }: { wide: boolean }) {
  const ref = useRef<HTMLDivElement>(null);
  const pinned = usePinnedHeader(ref, wide);
  return (
    <>
      <div ref={ref} data-testid="header" data-kasl-admin-header={pinned ? 'pinned' : ''}>
        <button data-testid="in-header">머리글의 버튼</button>
      </div>
      <button data-testid="button">본문의 버튼</button>
    </>
  );
}

const pinnedTop = () => document.documentElement.style.getPropertyValue('--kasl-pinned-top');

function windowHeight(height: number): void {
  vi.spyOn(window, 'innerHeight', 'get').mockReturnValue(height);
}

beforeEach(() => {
  rects.clear();
  rects.set('header', { top: 0, height: HEADER_HEIGHT });
  vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockImplementation(function (
    this: HTMLElement,
  ) {
    const { top, height } = rects.get(this.dataset['testid'] ?? '') ?? { top: 0, height: 0 };
    return new DOMRect(0, top, 100, height);
  });
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe('머리글을 고정하는 조건', () => {
  it('넓은 배치이고 머리글이 창 높이의 15%를 넘지 않으면 고정하고 높이를 문서에 둔다', () => {
    windowHeight(900);
    const view = render(<Probe wide />);
    expect(view.getByTestId('header').dataset['kaslAdminHeader']).toBe('pinned');
    expect(pinnedTop()).toBe('80px');
  });

  it('좁은 화면에서는 고정하지 않는다', () => {
    windowHeight(900);
    const view = render(<Probe wide={false} />);
    expect(view.getByTestId('header').dataset['kaslAdminHeader']).toBe('');
    expect(pinnedTop()).toBe('');
  });

  it('창이 낮아지면 고정을 풀고, 다시 높아지면 고정한다', () => {
    windowHeight(900);
    const view = render(<Probe wide />);
    windowHeight(500);
    act(() => {
      window.dispatchEvent(new Event('resize'));
    });
    expect(view.getByTestId('header').dataset['kaslAdminHeader']).toBe('');
    expect(pinnedTop()).toBe('');

    windowHeight(900);
    act(() => {
      window.dispatchEvent(new Event('resize'));
    });
    expect(pinnedTop()).toBe('80px');
  });

  it('관리자 화면을 떠나면 문서에 둔 값을 지운다', () => {
    windowHeight(900);
    const view = render(<Probe wide />);
    view.unmount();
    expect(pinnedTop()).toBe('');
  });
});

describe('초점을 받은 요소', () => {
  const open = () => {
    windowHeight(900);
    const scrollBy = vi.spyOn(window, 'scrollBy').mockImplementation(() => undefined);
    return { view: render(<Probe wide />), scrollBy };
  };

  it('머리글에 가리면 가린 만큼 창을 올린다', () => {
    const { view, scrollBy } = open();
    rects.set('button', { top: 30, height: 40 });
    fireEvent.focusIn(view.getByTestId('button'));
    expect(scrollBy).toHaveBeenCalledWith({ top: 30 - 84, behavior: 'instant' });
  });

  it('머리글 아래에 보이면 창을 움직이지 않는다', () => {
    const { view, scrollBy } = open();
    rects.set('button', { top: 120, height: 40 });
    fireEvent.focusIn(view.getByTestId('button'));
    expect(scrollBy).not.toHaveBeenCalled();
  });

  it('보이는 자리보다 큰 요소는 일부가 보이면 움직이지 않는다', () => {
    const { view, scrollBy } = open();
    rects.set('button', { top: -500, height: 2000 });
    fireEvent.focusIn(view.getByTestId('button'));
    expect(scrollBy).not.toHaveBeenCalled();
  });

  it('머리글 안의 요소나 마우스로 누르는 중에 받은 초점으로는 움직이지 않는다', () => {
    const { view, scrollBy } = open();
    rects.set('in-header', { top: 20, height: 30 });
    fireEvent.focusIn(view.getByTestId('in-header'));
    rects.set('button', { top: 30, height: 40 });
    fireEvent.pointerDown(view.getByTestId('button'));
    fireEvent.focusIn(view.getByTestId('button'));
    expect(scrollBy).not.toHaveBeenCalled();
  });
});
