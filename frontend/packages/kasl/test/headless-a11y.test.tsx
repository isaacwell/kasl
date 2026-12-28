// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useMemo, useRef, useState } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { Dialog, DialogDescription, DialogTitle } from '../src/headless/Dialog.tsx';
import {
  SkipLink,
  focusByCode,
  isFocusMovedByCode,
  tabbableElements,
  useRovingTabIndex,
} from '../src/headless/a11y/focus.tsx';
import {
  LIVE_REGION_ATTRIBUTE,
  LiveRegion,
  announce,
  useSteppedAnnounce,
} from '../src/headless/a11y/live-region.tsx';
import { useDismiss } from '../src/headless/a11y/popup.ts';
import { motionSafe, prefersReducedMotion } from '../src/headless/a11y/motion.ts';

beforeEach(() => {
  vi.useFakeTimers();
});

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
});

const polite = () => document.querySelector(`[${LIVE_REGION_ATTRIBUTE}] [role="status"]`)!;
const assertive = () => document.querySelector(`[${LIVE_REGION_ATTRIBUTE}] [role="alert"]`)!;

describe('announce', () => {
  it('polite와 assertive 문구를 각자의 알림 영역에 넣는다', () => {
    render(<LiveRegion />);

    announce('저장했습니다.');
    announce('저장하지 못했습니다.', 'assertive');

    expect(polite().getAttribute('aria-live')).toBe('polite');
    expect(polite().textContent).toBe('저장했습니다.');
    expect(assertive().getAttribute('aria-live')).toBe('assertive');
    expect(assertive().textContent).toBe('저장하지 못했습니다.');
  });

  it('같은 문구를 다시 알리면 다른 글이 되도록 바꿔 넣어 다시 읽히게 한다', () => {
    render(<LiveRegion />);

    announce('저장했습니다.');
    const first = polite().firstChild;
    announce('저장했습니다.');

    expect(polite().firstChild).not.toBe(first);
    expect(polite().textContent).toBe('저장했습니다.\u00A0');
    announce('저장했습니다.');
    expect(polite().textContent).toBe('저장했습니다.');
  });

  it('읽힌 문구는 시간이 지나면 지운다 (가상 커서가 지난 알림을 만나지 않게)', () => {
    render(<LiveRegion />);
    announce('저장했습니다.');

    vi.advanceTimersByTime(10_000);

    expect(polite().textContent).toBe('');
  });

  it('알림 영역이 없으면 만들고, 빈 영역이 먼저 있도록 조금 뒤에 문구를 넣는다', () => {
    announce('저장했습니다.');

    expect(polite().textContent).toBe('');
    vi.advanceTimersByTime(100);
    expect(polite().textContent).toBe('저장했습니다.');
  });

  it('영역을 만든 직후에 이어서 부른 알림이 먼저 부른 알림에 덮이지 않는다', () => {
    announce('편집 영역입니다.');
    vi.advanceTimersByTime(40);
    // 영역이 아직 준비되지 않았을 때 온 두 번째 알림
    announce('저장했습니다.');

    vi.advanceTimersByTime(100);

    expect(polite().textContent).toBe('저장했습니다.');
  });
});

describe('useSteppedAnnounce', () => {
  function Progress({ value }: { value: number | null }) {
    useSteppedAnnounce(value, [0, 50, 100], (step) => `${step}% 업로드했습니다.`);
    return null;
  }

  it('단계를 넘을 때만 알린다 (매번 읽지 않는다)', () => {
    render(<LiveRegion />);
    const { rerender } = render(<Progress value={0} />);
    expect(polite().textContent).toBe('0% 업로드했습니다.');
    const message = polite().firstChild;

    rerender(<Progress value={20} />);
    rerender(<Progress value={49} />);
    expect(polite().firstChild).toBe(message);

    rerender(<Progress value={63} />);
    expect(polite().textContent).toBe('50% 업로드했습니다.');
    rerender(<Progress value={100} />);
    expect(polite().textContent).toBe('100% 업로드했습니다.');
  });
});

describe('focusByCode', () => {
  it('코드가 옮긴 초점에 표시를 남겨 focusin 처리기가 구분할 수 있다', () => {
    render(
      <>
        <button type="button">code</button>
        <button type="button">user</button>
      </>,
    );
    const seen: boolean[] = [];
    document.addEventListener('focusin', (event) => seen.push(isFocusMovedByCode(event)));

    focusByCode(screen.getByRole('button', { name: 'code' }));
    screen.getByRole('button', { name: 'user' }).focus();

    expect(seen).toEqual([true, false]);
    expect(isFocusMovedByCode()).toBe(false);
  });
});

describe('tabbableElements', () => {
  it('Tab이 닿는 요소만 문서 순서로 돌려준다', () => {
    render(
      <div data-testid="box">
        <a href="/a">link</a>
        <button type="button" disabled>
          disabled
        </button>
        <button type="button" tabIndex={-1}>
          skipped
        </button>
        <div hidden>
          <button type="button">hidden</button>
        </div>
        <input aria-label="input" />
      </div>,
    );

    const found = tabbableElements(screen.getByTestId('box'));

    expect(found.map((element) => element.tagName)).toEqual(['A', 'INPUT']);
  });
});

describe('Dialog', () => {
  function Example({ role = 'dialog' as 'dialog' | 'alertdialog' }) {
    const [open, setOpen] = useState(false);
    const close = () => {
      setOpen(false);
    };
    return (
      <>
        <div id="page">
          <button
            type="button"
            onClick={() => {
              setOpen(true);
            }}
          >
            open
          </button>
        </div>
        <Dialog open={open} onClose={close} role={role}>
          <DialogTitle>Delete notice</DialogTitle>
          <DialogDescription>This cannot be undone.</DialogDescription>
          <button type="button" onClick={close}>
            cancel
          </button>
          <button type="button">delete</button>
        </Dialog>
      </>
    );
  }

  function open(role?: 'dialog' | 'alertdialog') {
    render(<Example {...(role === undefined ? {} : { role })} />, {
      container: document.body.appendChild(document.createElement('div')),
    });
    const opener = screen.getByRole('button', { name: 'open' });
    opener.focus();
    fireEvent.click(opener);
    return opener;
  }

  it('열리면 이름·설명이 연결되고 초점이 첫 조작 요소로 들어간다', () => {
    open();

    const dialog = screen.getByRole('dialog', { name: 'Delete notice' });
    expect(dialog.getAttribute('aria-modal')).toBe('true');
    expect(document.getElementById(dialog.getAttribute('aria-describedby')!)!.textContent).toBe(
      'This cannot be undone.',
    );
    expect(document.activeElement).toBe(screen.getByRole('button', { name: 'cancel' }));
  });

  it('Tab과 Shift+Tab이 대화상자 안에서 돈다 (키보드 함정 없이 Esc로 나간다)', () => {
    open();
    const cancel = screen.getByRole('button', { name: 'cancel' });
    const remove = screen.getByRole('button', { name: 'delete' });

    remove.focus();
    fireEvent.keyDown(remove, { key: 'Tab' });
    expect(document.activeElement).toBe(cancel);
    fireEvent.keyDown(cancel, { key: 'Tab', shiftKey: true });
    expect(document.activeElement).toBe(remove);
  });

  it('열려 있는 동안 배경은 inert이고 알림 영역은 남겨 둔다', () => {
    announce('ready');
    open();

    expect(document.getElementById('page')!.closest('[inert]')).not.toBeNull();
    expect(document.querySelector(`[${LIVE_REGION_ATTRIBUTE}]`)!.hasAttribute('inert')).toBe(false);
    expect(document.body.style.overflow).toBe('hidden');
  });

  it('Esc로 닫으면 배경이 풀리고 초점이 연 버튼으로 돌아간다', () => {
    const opener = open();

    fireEvent.keyDown(screen.getByRole('dialog'), { key: 'Escape' });

    expect(screen.queryByRole('dialog')).toBeNull();
    expect(document.querySelector('[inert]')).toBeNull();
    expect(document.activeElement).toBe(opener);
    expect(document.body.style.overflow).toBe('');
  });

  it('일반 대화상자는 바깥을 누르면 닫히고, 경고 대화상자는 닫히지 않는다', () => {
    open();
    fireEvent.click(document.querySelector('[data-kasl-backdrop]')!);
    expect(screen.queryByRole('dialog')).toBeNull();
    cleanup();
    document.body.replaceChildren();

    open('alertdialog');
    fireEvent.click(document.querySelector('[data-kasl-backdrop]')!);
    expect(screen.getByRole('alertdialog')).toBeDefined();
  });
});

describe('한글을 조합하는 중의 Esc', () => {
  // Safari는 조합을 끝낸 뒤에 그 키를 isComposing 없이 keyCode 229로 보낸다
  const composing = [
    { key: 'Escape', isComposing: true },
    { key: 'Escape', keyCode: 229 },
  ];

  it('대화상자를 닫지 않는다. 조합이 아닐 때의 Esc는 닫는다', () => {
    const onClose = vi.fn();
    render(
      <Dialog open onClose={onClose}>
        <DialogTitle>이름</DialogTitle>
        <input aria-label="이름" />
      </Dialog>,
    );
    const input = screen.getByRole('textbox');
    for (const init of composing) fireEvent.keyDown(input, init);
    expect(onClose).not.toHaveBeenCalled();
    fireEvent.keyDown(input, { key: 'Escape' });
    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('떠 있는 목록을 닫지 않는다. 조합이 아닐 때의 Esc는 닫는다', () => {
    const onDismiss = vi.fn();
    function Popup() {
      const input = useRef<HTMLInputElement>(null);
      useDismiss(
        useMemo(() => [input], []),
        { enabled: true, onDismiss },
      );
      return <input ref={input} aria-label="찾기" />;
    }
    render(<Popup />);
    const input = screen.getByRole('textbox');
    for (const init of composing) fireEvent.keyDown(input, init);
    expect(onDismiss).not.toHaveBeenCalled();
    fireEvent.keyDown(input, { key: 'Escape' });
    expect(onDismiss).toHaveBeenCalledWith('escape');
  });
});

describe('겹친 Dialog', () => {
  function Nested() {
    const [outer, setOuter] = useState(true);
    const [inner, setInner] = useState(true);
    return (
      <Dialog
        open={outer}
        onClose={() => {
          setOuter(false);
        }}
      >
        <DialogTitle>Outer</DialogTitle>
        <button
          type="button"
          onClick={() => {
            setOuter(false);
          }}
        >
          finish
        </button>
        <Dialog
          open={inner}
          role="alertdialog"
          onClose={() => {
            setInner(false);
          }}
        >
          <DialogTitle>Inner</DialogTitle>
          <button type="button">extend</button>
        </Dialog>
      </Dialog>
    );
  }

  it('Esc는 안쪽 것만 닫고, 배경의 스크롤은 바깥 것까지 닫혀야 풀린다', () => {
    render(<Nested />);

    fireEvent.keyDown(screen.getByRole('alertdialog'), { key: 'Escape' });
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(screen.getByRole('dialog', { name: 'Outer' })).toBeDefined();
    expect(document.body.style.overflow).toBe('hidden');

    fireEvent.keyDown(screen.getByRole('dialog'), { key: 'Escape' });
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(document.body.style.overflow).toBe('');
  });

  it('안쪽 것이 열린 채 함께 사라져도 배경의 스크롤이 풀린다', () => {
    render(<Nested />);

    fireEvent.click(screen.getByText('finish'));

    expect(document.querySelector('[data-kasl-dialog-root]')).toBeNull();
    expect(document.body.style.overflow).toBe('');
  });
});

describe('useRovingTabIndex', () => {
  function Toolbar() {
    const ref = useRef<HTMLDivElement>(null);
    const roving = useRovingTabIndex(ref, { count: 3, isDisabled: (index) => index === 1 });
    return (
      <div ref={ref} role="toolbar" aria-label="tools">
        {['a', 'b', 'c'].map((name, index) => (
          <button key={name} type="button" {...roving.itemProps(index)}>
            {name}
          </button>
        ))}
      </div>
    );
  }
  const button = (name: string) => screen.getByRole('button', { name });

  it('Tab은 한 항목에만 멈추고 화살표·Home·End로 옮긴다 (쓸 수 없는 항목은 건너뛴다)', () => {
    render(<Toolbar />);
    expect(['a', 'b', 'c'].map((name) => button(name).tabIndex)).toEqual([0, -1, -1]);

    button('a').focus();
    fireEvent.keyDown(button('a'), { key: 'ArrowRight' });
    expect(document.activeElement).toBe(button('c'));
    expect(['a', 'b', 'c'].map((name) => button(name).tabIndex)).toEqual([-1, -1, 0]);

    fireEvent.keyDown(button('c'), { key: 'ArrowRight' });
    expect(document.activeElement).toBe(button('a'));
    fireEvent.keyDown(button('a'), { key: 'End' });
    expect(document.activeElement).toBe(button('c'));
    fireEvent.keyDown(button('c'), { key: 'Home' });
    expect(document.activeElement).toBe(button('a'));
  });
});

describe('SkipLink', () => {
  it('누르면 주소를 바꾸지 않고 초점을 본문으로 옮긴다', () => {
    render(
      <>
        <SkipLink targetId="main">Skip to main</SkipLink>
        <main id="main" tabIndex={-1} />
      </>,
    );

    const notPrevented = fireEvent.click(screen.getByRole('link', { name: 'Skip to main' }));

    expect(notPrevented).toBe(false);
    expect(document.activeElement).toBe(screen.getByRole('main'));
  });
});

describe('prefersReducedMotion', () => {
  it('기기의 "움직임 줄이기" 설정을 읽는다', () => {
    expect(prefersReducedMotion()).toBe(false);

    vi.stubGlobal('matchMedia', (query: string) => ({ matches: query.includes('reduce') }));

    expect(prefersReducedMotion()).toBe(true);
    expect(motionSafe(prefersReducedMotion(), 300, 0)).toBe(0);
  });
});
