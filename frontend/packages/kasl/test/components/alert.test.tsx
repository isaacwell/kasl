// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { StrictMode, useState } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type * as LiveRegionModule from '../../src/headless/a11y/live-region.tsx';
import { announce } from '../../src/headless/a11y/live-region.tsx';
import { Notice as AdminNotice } from '../../src/admin/Notice.tsx';
import { Alert, Notice } from '../../src/ui/Alert.tsx';

/*
 * APG Alert (https://www.w3.org/WAI/ARIA/apg/patterns/alert/): 초점을 옮기지 않고 중요한 글을 읽힌다. 키보드 규칙은 없다.
 * KASL은 알림마다 role="alert"를 두지 않고 화면의 알림 영역 하나(`announce`)로 보낸다. 알림 영역 자체는
 * `test/headless-a11y.test.tsx`가 보고, 여기서는 Alert가 무엇을 언제 보내는지를 본다.
 */

vi.mock('../../src/headless/a11y/live-region.tsx', async (importOriginal) => ({
  ...(await importOriginal<typeof LiveRegionModule>()),
  announce: vi.fn(),
}));

beforeEach(() => {
  vi.mocked(announce).mockClear();
});

afterEach(() => {
  cleanup();
});

describe('Alert', () => {
  describe('역할·속성', () => {
    it('role="alert"·aria-live 요소를 새로 끼우지 않는다 (알림 영역 하나로 보낸다)', () => {
      const { container } = render(<Alert tone="danger">Name is required.</Alert>);

      expect(container.querySelector('[role="alert"], [aria-live]')).toBeNull();
    });

    it('나타나면 색조 이름·제목·내용을 한 번 알린다. 오류는 assertive, 나머지는 polite다', () => {
      const { unmount } = render(
        <Alert tone="danger" title="Not sent">
          Name is required.
        </Alert>,
      );
      expect(announce).toHaveBeenCalledExactlyOnceWith(
        '오류: Not sent Name is required.',
        'assertive',
      );
      unmount();

      render(<Alert tone="success">Saved.</Alert>);
      expect(announce).toHaveBeenLastCalledWith('완료: Saved.', 'polite');
    });

    it('같은 글로 다시 그려지면(StrictMode 포함) 다시 알리지 않고, 글이 바뀌면 다시 알린다', () => {
      function Changing() {
        const [count, setCount] = useState(1);
        const [, rerender] = useState(0);
        return (
          <>
            <Alert>{`Items: ${String(count)}`}</Alert>
            <button
              type="button"
              onClick={() => {
                rerender((value) => value + 1);
              }}
            >
              same
            </button>
            <button
              type="button"
              onClick={() => {
                setCount((value) => value + 1);
              }}
            >
              more
            </button>
          </>
        );
      }
      render(
        <StrictMode>
          <Changing />
        </StrictMode>,
      );
      expect(announce).toHaveBeenCalledTimes(1);

      fireEvent.click(screen.getByRole('button', { name: 'same' }));
      expect(announce).toHaveBeenCalledTimes(1);
      fireEvent.click(screen.getByRole('button', { name: 'more' }));
      expect(announce).toHaveBeenCalledTimes(2);
      expect(announce).toHaveBeenLastCalledWith('안내: Items: 2', 'polite');
    });

    it('초점을 옮기지 않는다', () => {
      render(
        <>
          <button type="button">before</button>
          <Alert onDismiss={() => undefined}>Saved.</Alert>
        </>,
      );
      screen.getByRole('button', { name: 'before' }).focus();

      expect(document.activeElement).toBe(screen.getByRole('button', { name: 'before' }));
    });
  });
});

describe.each([
  ['ui Notice', Notice],
  ['ui Alert', Alert],
  ['admin Notice (다시 내보낸 것)', AdminNotice],
] as const)('%s의 모양과 문구', (_, Component) => {
  it('색조의 뜻을 화면 낭독기용 글자와 아이콘 모양으로도 전한다 (색만으로 전하지 않는다)', () => {
    const { container } = render(<Component tone="warning">Parking is limited.</Component>);

    expect(container.textContent).toBe('주의: Parking is limited.');
    expect(container.querySelector('svg')?.getAttribute('aria-hidden')).toBe('true');
  });

  it('onDismiss를 주면 이름 있는 닫기 버튼을 그린다. 저절로 사라지지 않는다', () => {
    const onDismiss = vi.fn();
    render(
      <Component tone="info" onDismiss={onDismiss}>
        Closed on Monday.
      </Component>,
    );

    fireEvent.click(screen.getByRole('button', { name: '알림 닫기' }));
    expect(onDismiss).toHaveBeenCalledOnce();
  });
});
