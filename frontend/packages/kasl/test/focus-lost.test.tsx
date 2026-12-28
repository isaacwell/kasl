// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it } from 'vitest';
import { useRemountFocus, useRemovedRowFocus } from '../src/headless/index.ts';

/*
 * 누른 버튼이 화면에서 사라졌을 때의 초점 (KWCAG 6.1.2). 그대로 두면 초점이 문서 처음(body)으로 떨어진다.
 */

afterEach(() => {
  cleanup();
});

describe('useRemovedRowFocus', () => {
  function List({ keepRow = false, headingGone = false }) {
    const [rows, setRows] = useState(['가', '나']);
    const [listRef, focusList] = useRemovedRowFocus<HTMLHeadingElement>('main');
    const showHeading = !headingGone || rows.length > 1;
    return (
      <main id="main">
        {showHeading && <h2 ref={listRef}>목록</h2>}
        {rows.map((row) => (
          <button
            key={row}
            type="button"
            onClick={() => {
              if (!keepRow) setRows((current) => current.filter((each) => each !== row));
              focusList();
            }}
          >
            {row}
          </button>
        ))}
      </main>
    );
  }
  const press = (name: string) => {
    const button = screen.getByRole('button', { name });
    button.focus();
    fireEvent.click(button);
  };

  it('누른 버튼이 사라졌으면 목록 제목으로 옮긴다', () => {
    render(<List />);
    press('가');
    expect(document.activeElement).toBe(screen.getByRole('heading', { name: '목록' }));
  });

  it('제목도 사라졌으면 fallbackId의 요소로 옮긴다', () => {
    render(<List headingGone />);
    press('가');
    expect(document.activeElement).toBe(screen.getByRole('main'));
  });

  it('버튼이 그대로 있으면 옮기지 않는다', async () => {
    render(<List keepRow />);
    press('가');
    await new Promise((resolve) => setTimeout(resolve, 10));
    expect(document.activeElement).toBe(screen.getByRole('button', { name: '가' }));
  });

  it('다시 불러온 목록이 늦게 그려져 그 뒤에 버튼이 사라져도 옮긴다', async () => {
    function Late() {
      const [shown, setShown] = useState(true);
      const [listRef, focusList] = useRemovedRowFocus<HTMLHeadingElement>();
      return (
        <>
          <h2 ref={listRef}>목록</h2>
          {shown && (
            <button
              type="button"
              onClick={() => {
                setTimeout(() => {
                  setShown(false);
                }, 0);
                focusList();
              }}
            >
              삭제
            </button>
          )}
        </>
      );
    }
    render(<Late />);
    press('삭제');
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('heading', { name: '목록' }));
    });
  });

  it('버튼으로 옮길 때는 그 버튼을 Tab 순서에서 빼지 않는다', () => {
    function Reset() {
      const [stored, setStored] = useState(true);
      const [saveRef, focusSave] = useRemovedRowFocus<HTMLButtonElement>();
      return (
        <>
          <button ref={saveRef} type="button">
            저장
          </button>
          {stored && (
            <button
              type="button"
              onClick={() => {
                setStored(false);
                focusSave();
              }}
            >
              기본값으로
            </button>
          )}
        </>
      );
    }
    render(<Reset />);
    press('기본값으로');
    const save = screen.getByRole('button', { name: '저장' });
    expect(document.activeElement).toBe(save);
    expect(save.getAttribute('tabindex')).toBeNull();
  });
});

describe('useRemountFocus', () => {
  /** 저장할 때마다 버전이 올라 안쪽을 통째로 새로 그리는 화면 */
  function Page() {
    const [version, setVersion] = useState(1);
    const areaRef = useRemountFocus<HTMLDivElement>(version);
    const next = () => {
      setVersion((current) => current + 1);
    };
    return (
      <>
        <button type="button" onClick={next}>
          바깥
        </button>
        <div ref={areaRef}>
          <div key={version}>
            <section>
              <h2>정보</h2>
              <button type="button" onClick={next}>
                저장
              </button>
            </section>
            <section>
              <h2>조치</h2>
              {version === 1 && (
                <button type="button" onClick={next}>
                  정지
                </button>
              )}
              <button type="button">저장</button>
            </section>
          </div>
        </div>
      </>
    );
  }
  const press = (button: HTMLElement) => {
    button.focus();
    fireEvent.click(button);
  };

  it('새로 그린 화면의 같은 구역에서 누른 버튼과 이름이 같은 버튼으로 옮긴다', () => {
    render(<Page />);
    const [before] = screen.getAllByRole('button', { name: '저장' });
    press(before as HTMLElement);
    const [after] = screen.getAllByRole('button', { name: '저장' });
    expect(after).not.toBe(before);
    expect(document.activeElement).toBe(after);
  });

  it('그 버튼이 없으면 구역 제목으로 옮긴다', () => {
    render(<Page />);
    press(screen.getByRole('button', { name: '정지' }));
    expect(document.activeElement).toBe(screen.getByRole('heading', { name: '조치' }));
  });

  it('초점이 바깥에 남아 있으면 옮기지 않는다', () => {
    render(<Page />);
    screen.getAllByRole('button', { name: '저장' })[0]?.focus();
    const outside = screen.getByRole('button', { name: '바깥' });
    press(outside);
    expect(document.activeElement).toBe(outside);
  });
});
