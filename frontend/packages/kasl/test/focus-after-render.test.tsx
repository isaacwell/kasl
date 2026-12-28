// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { startTransition, useRef, useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { focusByCode, useFocusAfterRender } from '../src/headless/a11y/focus.tsx';

const cleanups: (() => void)[] = [];

afterEach(() => {
  for (const done of cleanups.splice(0)) done();
  cleanup();
  vi.unstubAllGlobals();
});

/** 다음 화면 갱신이 React의 렌더보다 먼저 오는 PC(부하가 큰 PC)처럼, 프레임 요청을 바로 실행한다 */
function frameBeforeRender() {
  vi.stubGlobal('requestAnimationFrame', (callback: FrameRequestCallback) => {
    callback(0);
    return 0;
  });
}

/** 초점을 받는 순간 그 요소의 글을 차례로 적는다 */
function focusedTexts(): string[] {
  const seen: string[] = [];
  const record = (event: FocusEvent) => {
    if (event.target instanceof HTMLElement) seen.push(event.target.textContent);
  };
  document.addEventListener('focusin', record);
  cleanups.push(() => {
    document.removeEventListener('focusin', record);
  });
  return seen;
}

/**
 * [확인]을 누르면 비동기 응답 뒤에 결과 줄이 새로 나타나고 초점이 그리로 간다(접근 규칙 미리 보기, 댓글 결과와 같은 모양).
 * `way`가 초점을 옮기는 방법이다
 */
function Result({
  way,
  load,
  deferred = false,
}: {
  way: 'frame' | 'after-render';
  load: () => Promise<string>;
  deferred?: boolean;
}) {
  const [result, setResult] = useState<string | null>(null);
  const ref = useRef<HTMLParagraphElement>(null);
  const focusAfterRender = useFocusAfterRender();
  const show = (text: string) => {
    setResult(text);
    if (way === 'after-render') {
      focusAfterRender(ref);
      return;
    }
    requestAnimationFrame(() => {
      // eslint-disable-next-line kasl/no-focus-in-animation-frame -- 고친 결함을 재현하는 대조군
      if (ref.current !== null) focusByCode(ref.current);
    });
  };
  return (
    <>
      <button
        type="button"
        onClick={() => {
          void load().then((text) => {
            if (deferred) {
              // 급하지 않은 갱신: React가 더 늦게 그린다
              startTransition(() => {
                show(text);
              });
            } else show(text);
          });
        }}
      >
        확인
      </button>
      {result !== null && (
        <p ref={ref} tabIndex={-1}>
          {result}
        </p>
      )}
    </>
  );
}

describe('useFocusAfterRender', () => {
  it('requestAnimationFrame에 맡기면 렌더가 그 프레임보다 늦을 때 초점이 문서로 빠진다 (대조군)', async () => {
    frameBeforeRender();
    const seen = focusedTexts();
    render(<Result way="frame" load={() => Promise.resolve('막히지 않습니다')} />);

    fireEvent.click(screen.getByRole('button', { name: '확인' }));
    await screen.findByText('막히지 않습니다');

    expect(document.activeElement).toBe(document.body);
    expect(seen).toEqual([]);
  });

  it('비동기 응답 뒤 렌더가 프레임보다 늦어도 새로 나타난 결과에 초점이 가고, 그때 글이 이미 있다', async () => {
    frameBeforeRender();
    const seen = focusedTexts();
    render(<Result way="after-render" load={() => Promise.resolve('막히지 않습니다')} />);

    fireEvent.click(screen.getByRole('button', { name: '확인' }));
    const result = await screen.findByText('막히지 않습니다');

    expect(document.activeElement).toBe(result);
    expect(seen).toEqual(['막히지 않습니다']);
  });

  it('급하지 않은 갱신(startTransition)으로 렌더가 더 늦어져도 그 렌더 뒤에 옮긴다', async () => {
    frameBeforeRender();
    const seen = focusedTexts();
    let resolve: (text: string) => void = () => undefined;
    render(
      <Result
        way="after-render"
        deferred
        load={() =>
          new Promise<string>((done) => {
            resolve = done;
          })
        }
      />,
    );

    fireEvent.click(screen.getByRole('button', { name: '확인' }));
    await act(async () => {
      resolve('막힙니다');
      await Promise.resolve();
    });

    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByText('막힙니다'));
    });
    expect(seen).toEqual(['막힙니다']);
  });

  it('바뀐 상태가 없어도(같은 값) 옮기고, 대상 함수가 null이면 초점을 그대로 둔다', () => {
    function Same() {
      const [value, setValue] = useState('그대로');
      const ref = useRef<HTMLButtonElement>(null);
      const focusAfterRender = useFocusAfterRender();
      return (
        <>
          <button
            type="button"
            onClick={() => {
              setValue(value);
              focusAfterRender(ref);
            }}
          >
            같은 값
          </button>
          <button
            type="button"
            onClick={() => {
              focusAfterRender(() => null);
            }}
          >
            대상 없음
          </button>
          <button ref={ref} type="button">
            {value}
          </button>
        </>
      );
    }
    render(<Same />);

    fireEvent.click(screen.getByRole('button', { name: '같은 값' }));
    expect(document.activeElement).toBe(screen.getByRole('button', { name: '그대로' }));

    const none = screen.getByRole('button', { name: '대상 없음' });
    none.focus();
    fireEvent.click(none);
    expect(document.activeElement).toBe(none);
  });
});
