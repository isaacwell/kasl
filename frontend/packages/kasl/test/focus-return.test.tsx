// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useRef, useState } from 'react';
import { afterEach, expect, it, vi } from 'vitest';
import { useFocusTrap } from '../src/headless/index.ts';

/*
 * 대화상자를 닫을 때 연 자리로 돌려주는 초점. 브라우저가 미뤄 두는 초점 스크롤이 남으면 이어서 열린 대화상자가 내려간 채 열린다.
 */

function Trap({ onClose }: { onClose: () => void }) {
  const panel = useRef<HTMLDivElement>(null);
  useFocusTrap(panel, { active: true });
  return (
    <div ref={panel} role="dialog" aria-label="확인">
      <button type="button" onClick={onClose}>
        취소
      </button>
    </div>
  );
}

function Page() {
  const [open, setOpen] = useState(false);
  return (
    <>
      <button
        type="button"
        onClick={() => {
          setOpen(true);
        }}
      >
        열기
      </button>
      {open && (
        <Trap
          onClose={() => {
            setOpen(false);
          }}
        />
      )}
    </>
  );
}

const original = Object.getOwnPropertyDescriptor(Element.prototype, 'scrollIntoView');

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  if (original === undefined) Reflect.deleteProperty(Element.prototype, 'scrollIntoView');
  else Object.defineProperty(Element.prototype, 'scrollIntoView', original);
});

it('연 버튼으로 초점을 돌려줄 때 스크롤을 브라우저에 맡기지 않고 바로 한다', () => {
  const scrolled: Element[] = [];
  Element.prototype.scrollIntoView = function (this: Element) {
    scrolled.push(this);
  };
  render(<Page />);
  const opener = screen.getByRole('button', { name: '열기' });
  opener.focus();
  fireEvent.click(opener);
  scrolled.length = 0;
  const focus = vi.spyOn(opener, 'focus');

  fireEvent.click(screen.getByRole('button', { name: '취소' }));

  expect(document.activeElement).toBe(opener);
  expect(focus.mock.calls).toEqual([[{ preventScroll: true }]]);
  expect(scrolled).toEqual([opener]);
});
