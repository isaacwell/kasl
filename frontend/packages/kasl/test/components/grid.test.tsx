// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { gridMoveOf, moveGridPosition } from '../../src/headless/a11y/grid.ts';
import { Grid as HeadlessGrid } from '../../src/headless/Grid.tsx';
import { Grid } from '../../src/ui/Grid.tsx';

/*
 * APG Grid (https://www.w3.org/WAI/ARIA/apg/patterns/grid/)의 데이터 그리드 키보드 표와 역할·속성 표를 옮긴 테스트다.
 * 실제 키 입력은 E2E(`e2e/components/grid.spec.ts`)가 본다.
 */

afterEach(() => {
  cleanup();
});

const columns = [
  { id: 'name', header: 'Name' },
  { id: 'a', header: 'A' },
  { id: 'b', header: 'B' },
  { id: 'c', header: 'C' },
];
const rows = ['r1', 'r2', 'r3', 'r4'].map((id) => ({
  id,
  cells: [id.toUpperCase(), `${id}a`, `${id}b`, `${id}c`],
}));

const cell = (name: string) => screen.getByRole('gridcell', { name });
const press = (target: Element, key: string, init: Record<string, unknown> = {}) => {
  fireEvent.keyDown(target, { key, ...init });
};

describe('2차원 이동 도우미', () => {
  it('키를 칸 이동으로 읽는다. Ctrl+Home·End는 처음·끝 칸, 오른쪽에서 왼쪽 문서는 좌·우를 바꾼다', () => {
    const key = (k: string, extra: Partial<Record<'ctrlKey' | 'shiftKey', boolean>> = {}) => ({
      key: k,
      ctrlKey: false,
      metaKey: false,
      shiftKey: false,
      altKey: false,
      ...extra,
    });
    expect(gridMoveOf(key('ArrowRight'))).toBe('right');
    expect(gridMoveOf(key('ArrowRight'), { rtl: true })).toBe('left');
    expect(gridMoveOf(key('Home'))).toBe('rowStart');
    expect(gridMoveOf(key('Home', { ctrlKey: true }))).toBe('first');
    expect(gridMoveOf(key('End', { ctrlKey: true }))).toBe('last');
    expect(gridMoveOf(key('ArrowDown', { shiftKey: true }))).toBeNull();
    expect(gridMoveOf({ ...key('ArrowDown'), isComposing: true })).toBeNull();
  });

  it('가장자리에서 멈춘다. 행 초점(col -1)에서는 Home·End가 첫 행·끝 행이고 좌·우는 그대로다', () => {
    const size = { rowCount: 3, colCount: 3, pageSize: 2 };
    expect(moveGridPosition({ row: 0, col: 0 }, 'left', size)).toEqual({ row: 0, col: 0 });
    expect(moveGridPosition({ row: 2, col: 2 }, 'down', size)).toEqual({ row: 2, col: 2 });
    expect(moveGridPosition({ row: 0, col: 1 }, 'pageDown', size)).toEqual({ row: 2, col: 1 });
    expect(moveGridPosition({ row: 1, col: -1 }, 'rowEnd', size)).toEqual({ row: 2, col: -1 });
    expect(moveGridPosition({ row: 1, col: -1 }, 'right', size)).toEqual({ row: 1, col: -1 });
    expect(moveGridPosition({ row: 1, col: 1 }, 'last', size)).toEqual({ row: 2, col: 2 });
    expect(moveGridPosition({ row: 1, col: 1 }, 'last', { ...size, keepColumn: true })).toEqual({
      row: 2,
      col: 1,
    });
  });
});

describe.each([
  ['headless', HeadlessGrid],
  ['ui', Grid],
] as const)('%s Grid', (_, Component) => {
  describe('역할·속성', () => {
    it('이름이 있는 grid 안에 row, columnheader, gridcell이 있다. 첫 열을 rowheader로 둘 수 있다', () => {
      render(<Component label="Seats" columns={columns} rows={rows} rowHeader />);

      const grid = screen.getByRole('grid', { name: 'Seats' });
      expect(screen.getAllByRole('row')).toHaveLength(5);
      expect(screen.getAllByRole('columnheader').map((element) => element.textContent)).toEqual([
        'Name',
        'A',
        'B',
        'C',
      ]);
      expect(screen.getAllByRole('rowheader')).toHaveLength(4);
      expect(screen.getAllByRole('gridcell')).toHaveLength(12);
      expect(grid.hasAttribute('aria-multiselectable')).toBe(false);
    });

    it('보이는 제목과 설명이 있으면 aria-labelledby, aria-describedby로 잇는다', () => {
      render(
        <>
          <h3 id="title">Seat map</h3>
          <p id="help">Taken seats are disabled.</p>
          <Component labelledBy="title" describedBy="help" columns={columns} rows={rows} />
        </>,
      );
      const grid = screen.getByRole('grid', { name: 'Seat map' });
      expect(grid.getAttribute('aria-describedby')).toBe('help');
    });

    it('고를 수 있으면 칸마다 aria-selected를 두고(행 제목은 빼고), 다중이면 aria-multiselectable', () => {
      render(
        <Component
          label="Seats"
          columns={columns}
          rows={rows}
          rowHeader
          selectionMode="multiple"
          defaultValue={['r1/a']}
        />,
      );
      expect(screen.getByRole('grid').getAttribute('aria-multiselectable')).toBe('true');
      expect(cell('r1a').getAttribute('aria-selected')).toBe('true');
      expect(cell('r1b').getAttribute('aria-selected')).toBe('false');
      expect(screen.getAllByRole('rowheader')[0]?.hasAttribute('aria-selected')).toBe(false);
    });

    it('고르지 않는 그리드는 aria-selected를 두지 않는다. 쓸 수 없는 칸은 aria-disabled다', () => {
      render(
        <Component
          label="Seats"
          columns={columns}
          rows={rows}
          isCellDisabled={(row, column) => row === 'r2' && column === 'b'}
        />,
      );
      expect(cell('r1a').hasAttribute('aria-selected')).toBe(false);
      expect(cell('r2b').getAttribute('aria-disabled')).toBe('true');
    });
  });

  describe('키보드', () => {
    it('Tab은 한 번만 멈춘다: 처음에는 첫 칸만 tabIndex 0이고, 옮기면 그 칸이 된다', () => {
      render(<Component label="Seats" columns={columns} rows={rows} />);
      expect(cell('R1').tabIndex).toBe(0);
      expect(cell('r1a').tabIndex).toBe(-1);
      cell('R1').focus();
      press(cell('R1'), 'ArrowRight');
      expect(document.activeElement).toBe(cell('r1a'));
      expect(cell('r1a').tabIndex).toBe(0);
      expect(cell('R1').tabIndex).toBe(-1);
    });

    it('화살표는 한 칸씩 옮기고 가장자리에서 멈춘다', () => {
      render(<Component label="Seats" columns={columns} rows={rows} />);
      cell('R1').focus();
      press(cell('R1'), 'ArrowLeft');
      expect(document.activeElement).toBe(cell('R1'));
      press(cell('R1'), 'ArrowUp');
      expect(document.activeElement).toBe(cell('R1'));
      press(cell('R1'), 'ArrowDown');
      expect(document.activeElement).toBe(cell('R2'));
      press(cell('R2'), 'ArrowRight');
      expect(document.activeElement).toBe(cell('r2a'));
      press(cell('r2a'), 'ArrowUp');
      expect(document.activeElement).toBe(cell('r1a'));
    });

    it('Home·End는 이 행의 처음·끝 칸, Ctrl+Home·Ctrl+End는 첫 칸·끝 칸이다', () => {
      render(<Component label="Seats" columns={columns} rows={rows} />);
      cell('r2a').focus();
      press(cell('r2a'), 'End');
      expect(document.activeElement).toBe(cell('r2c'));
      press(cell('r2c'), 'Home');
      expect(document.activeElement).toBe(cell('R2'));
      press(cell('R2'), 'End', { ctrlKey: true });
      expect(document.activeElement).toBe(cell('r4c'));
      press(cell('r4c'), 'Home', { ctrlKey: true });
      expect(document.activeElement).toBe(cell('R1'));
    });

    it('PageDown·PageUp은 pageSize 행씩 옮기고 끝에서 멈춘다', () => {
      render(<Component label="Seats" columns={columns} rows={rows} pageSize={2} />);
      cell('r1b').focus();
      press(cell('r1b'), 'PageDown');
      expect(document.activeElement).toBe(cell('r3b'));
      press(cell('r3b'), 'PageDown');
      expect(document.activeElement).toBe(cell('r4b'));
      press(cell('r4b'), 'PageUp');
      expect(document.activeElement).toBe(cell('r2b'));
    });

    it('칸 안에 링크가 있으면 칸 대신 링크가 초점을 받는다', () => {
      const linked = rows.map((row) => ({
        ...row,
        cells: [
          row.cells[0],
          <a key="a" href={`#${row.id}`}>
            Link {row.id}
          </a>,
          row.cells[2],
          row.cells[3],
        ],
      }));
      render(<Component label="Seats" columns={columns} rows={linked} />);
      const link = screen.getByRole('link', { name: 'Link r1' });
      expect(link.tabIndex).toBe(-1);
      expect(screen.getByRole('link', { name: 'Link r2' }).tabIndex).toBe(-1);
      cell('R1').focus();
      press(cell('R1'), 'ArrowRight');
      expect(document.activeElement).toBe(link);
      expect(link.tabIndex).toBe(0);
      press(link, 'ArrowRight');
      expect(document.activeElement).toBe(cell('r1b'));
    });

    it('단일 선택: Space와 Enter가 칸을 고르고 Enter는 onActivate를 부른다. 쓸 수 없는 칸은 고르지 않는다', () => {
      const onActivate = vi.fn();
      render(
        <Component
          label="Seats"
          columns={columns}
          rows={rows}
          selectionMode="single"
          onActivate={onActivate}
          isCellDisabled={(row, column) => row === 'r1' && column === 'b'}
        />,
      );
      cell('r1a').focus();
      press(cell('r1a'), ' ');
      expect(cell('r1a').getAttribute('aria-selected')).toBe('true');
      press(cell('r1a'), 'ArrowRight');
      press(cell('r1b'), 'Enter');
      expect(cell('r1b').getAttribute('aria-selected')).toBe('false');
      expect(onActivate).not.toHaveBeenCalled();
      press(cell('r1b'), 'ArrowRight');
      press(cell('r1c'), 'Enter');
      expect(cell('r1c').getAttribute('aria-selected')).toBe('true');
      expect(cell('r1a').getAttribute('aria-selected')).toBe('false');
      expect(onActivate).toHaveBeenLastCalledWith('r1', 'c');
    });

    it('다중 선택: Space는 고름을 바꾸고 Ctrl+A는 모두 고른다(행 제목·쓸 수 없는 칸 제외)', () => {
      const onChange = vi.fn();
      render(
        <Component
          label="Seats"
          columns={columns}
          rows={rows.slice(0, 2)}
          rowHeader
          selectionMode="multiple"
          onChange={onChange}
          isCellDisabled={(row, column) => row === 'r2' && column === 'c'}
        />,
      );
      cell('r1a').focus();
      press(cell('r1a'), ' ');
      press(cell('r1a'), 'ArrowDown');
      press(cell('r2a'), ' ');
      expect(onChange).toHaveBeenLastCalledWith(['r1/a', 'r2/a']);
      press(cell('r2a'), ' ');
      expect(onChange).toHaveBeenLastCalledWith(['r1/a']);
      press(cell('r2a'), 'a', { ctrlKey: true });
      expect(onChange).toHaveBeenLastCalledWith(['r1/a', 'r1/b', 'r1/c', 'r2/a', 'r2/b']);
    });

    it('입력기 조합 중인 키는 쓰지 않는다', () => {
      render(<Component label="Seats" columns={columns} rows={rows} />);
      cell('R1').focus();
      press(cell('R1'), 'ArrowDown', { isComposing: true });
      expect(document.activeElement).toBe(cell('R1'));
    });
  });

  describe('상태', () => {
    it('칸을 누르면 그 칸이 Tab이 멈추는 칸이 된다', () => {
      render(<Component label="Seats" columns={columns} rows={rows} />);
      act(() => {
        cell('r3b').focus();
      });
      expect(cell('r3b').tabIndex).toBe(0);
      expect(cell('R1').tabIndex).toBe(-1);
    });

    it('value를 주면 밖에서 상태를 쥐고 onChange로 알린다', () => {
      const onChange = vi.fn();
      function Controlled() {
        const [value, setValue] = useState<readonly string[]>(['r2/b']);
        return (
          <Component
            label="Seats"
            columns={columns}
            rows={rows}
            selectionMode="multiple"
            value={value}
            onChange={(next) => {
              onChange(next);
              setValue(next);
            }}
          />
        );
      }
      render(<Controlled />);
      expect(cell('r2b').getAttribute('aria-selected')).toBe('true');
      fireEvent.click(cell('r1a'));
      expect(onChange).toHaveBeenLastCalledWith(['r2/b', 'r1/a']);
      expect(cell('r1a').getAttribute('aria-selected')).toBe('true');
    });
  });
});

describe.each([
  ['headless', HeadlessGrid],
  ['ui', Grid],
] as const)('%s Grid: 포인터', (_, Component) => {
  const grid = () => screen.getByRole('grid', { name: 'Seats' });
  const point = (target: Element, pointerType = 'mouse') => {
    fireEvent.pointerMove(target, { pointerType });
  };

  it('초점이 그리드 밖에 있으면 포인터를 올린 칸에 표시(data-hover)만 하고 Tab 자리와 초점은 그대로다', () => {
    render(
      <>
        <button type="button">Before</button>
        <Component label="Seats" columns={columns} rows={rows} />
      </>,
    );
    const before = screen.getByRole('button', { name: 'Before' });
    before.focus();

    point(cell('r2b'));
    expect(document.activeElement).toBe(before);
    expect(cell('r2b').tabIndex).toBe(-1);
    expect(cell('R1').tabIndex).toBe(0);
    expect(cell('r2b').hasAttribute('data-active')).toBe(false);
    expect(cell('r2b').hasAttribute('data-hover')).toBe(true);
    expect(grid().querySelectorAll('[data-hover]')).toHaveLength(1);
    expect(grid().hasAttribute('data-pointer')).toBe(true);
  });

  it('초점이 그리드 안에 있어도 포인터는 초점을 옮기지 않고, 키보드는 초점 칸에서 이어 간다', () => {
    render(<Component label="Seats" columns={columns} rows={rows} />);
    act(() => {
      cell('R1').focus();
    });

    point(cell('r3c'));
    expect(document.activeElement).toBe(cell('R1'));
    expect(cell('r3c').hasAttribute('data-hover')).toBe(true);
    expect(cell('R1').hasAttribute('data-active')).toBe(true);
    press(cell('R1'), 'ArrowRight');
    expect(document.activeElement).toBe(cell('r1a'));
    expect(grid().hasAttribute('data-pointer')).toBe(false);
  });

  it('칸을 누르면 그 칸이 Tab 자리가 되고 마우스 칸 표시를 지운다(초점 표시가 보인다)', () => {
    render(<Component label="Seats" columns={columns} rows={rows} />);

    point(cell('r2b'));
    expect(cell('r2b').hasAttribute('data-hover')).toBe(true);
    fireEvent.pointerDown(cell('r2b'), { pointerType: 'mouse' });
    act(() => {
      cell('r2b').focus();
    });
    fireEvent.click(cell('r2b'));
    expect(document.activeElement).toBe(cell('r2b'));
    expect(cell('r2b').tabIndex).toBe(0);
    expect(grid().hasAttribute('data-pointer')).toBe(false);
    expect(grid().querySelectorAll('[data-hover]')).toHaveLength(0);
    // 누른 칸의 초점 표시가 마우스를 치워도 보이는지는 E2E가 본다(kasl-grid-marks, jsdom은 CSS를 그리지 않는다)

    point(cell('r3c'));
    expect(cell('r3c').hasAttribute('data-hover')).toBe(true);
    expect(document.activeElement).toBe(cell('r2b'));
  });

  it('칸 안에 위젯이 있으면 칸의 빈 곳을 눌러도 그 위젯이 초점을 받는다', () => {
    const linked = rows.map((row) => ({
      ...row,
      cells: [
        row.cells[0],
        <button key="b" type="button">{`Book ${row.id}`}</button>,
        row.cells[2],
        row.cells[3],
      ],
    }));
    render(<Component label="Seats" columns={columns} rows={linked} />);
    const book = screen.getByRole('button', { name: 'Book r2' });

    fireEvent.click(book.closest('[role="gridcell"]') as Element);
    expect(document.activeElement).toBe(book);
    expect(book.tabIndex).toBe(0);
  });

  it('칸 안의 입력란에서 편집 중이면 옮기지 않는다', () => {
    const editable = rows.map((row) => ({
      ...row,
      cells: [
        row.cells[0],
        <input key="i" aria-label={`Note ${row.id}`} />,
        row.cells[2],
        row.cells[3],
      ],
    }));
    render(<Component label="Seats" columns={columns} rows={editable} />);
    const note = screen.getByRole('textbox', { name: 'Note r1' });
    act(() => {
      note.focus();
    });

    point(cell('r2b'));
    expect(document.activeElement).toBe(note);
    // 편집 중에는 포인터 칸을 표시하지 않는다(입력란의 초점 선이 보여야 한다)
    expect(grid().hasAttribute('data-pointer')).toBe(false);
    expect(grid().querySelectorAll('[data-hover]')).toHaveLength(0);
  });

  it('키를 누르면 포인터가 다시 움직일 때까지 data-pointer가 떨어지고, 그리드를 떠나면 표시 칸만 지운다', () => {
    render(<Component label="Seats" columns={columns} rows={rows} />);
    act(() => {
      cell('R1').focus();
    });
    point(cell('r1a'));
    expect(grid().hasAttribute('data-pointer')).toBe(true);

    press(cell('r1a'), 'ArrowDown');
    expect(grid().hasAttribute('data-pointer')).toBe(false);
    expect(document.activeElement).toBe(cell('r2a'));

    point(cell('r2a'));
    expect(grid().hasAttribute('data-pointer')).toBe(true);
    fireEvent.pointerLeave(grid());
    // 떠나면 마우스 칸 표시만 지운다(초점 표시는 다른 칸 위에 마우스가 있을 때만 숨으므로 다시 보인다)
    expect(grid().hasAttribute('data-pointer')).toBe(true);
    expect(grid().querySelectorAll('[data-hover]')).toHaveLength(0);
  });

  it('키를 누르면 마우스 칸 표시(data-hover)를 지우고, 마우스를 다시 움직이면 그 자리에 다시 그린다', () => {
    render(<Component label="Seats" columns={columns} rows={rows} />);
    act(() => {
      cell('R1').focus();
    });
    point(cell('r3c'));
    expect(cell('r3c').hasAttribute('data-hover')).toBe(true);

    press(cell('R1'), 'ArrowRight');
    expect(grid().querySelectorAll('[data-hover]')).toHaveLength(0);
    expect(document.activeElement).toBe(cell('r1a'));

    point(cell('r3c'));
    expect(cell('r3c').hasAttribute('data-hover')).toBe(true);
  });

  it('터치로 끌 때는 활성 칸을 옮기지 않는다', () => {
    render(<Component label="Seats" columns={columns} rows={rows} />);

    point(cell('r4c'), 'touch');
    expect(cell('R1').tabIndex).toBe(0);
  });
});

describe('ui Grid의 모양', () => {
  it('고른 칸의 체크 표시는 장식이고 칸 이름에 들어가지 않는다', () => {
    render(
      <Grid
        label="Seats"
        columns={columns}
        rows={rows}
        selectionMode="multiple"
        defaultValue={['r1/a']}
      />,
    );
    expect(cell('r1a').querySelector('svg')?.getAttribute('aria-hidden')).toBe('true');
    expect(cell('r1a').className).toContain('aria-selected:font-bold');
  });
});
