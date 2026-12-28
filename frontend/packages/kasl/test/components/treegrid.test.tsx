// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { Treegrid as HeadlessTreegrid, type TreegridRow } from '../../src/headless/Treegrid.tsx';
import { Treegrid } from '../../src/ui/Treegrid.tsx';

/*
 * APG Treegrid (https://www.w3.org/WAI/ARIA/apg/patterns/treegrid/)의 키보드 표와 역할·속성 표를 옮긴 테스트다.
 * 행과 칸이 모두 초점을 받는 방식(행 초점)이다. 실제 키 입력은 E2E(`e2e/components/treegrid.spec.ts`)가 본다.
 */

afterEach(() => {
  cleanup();
});

const columns = [
  { id: 'subject', header: 'Subject' },
  { id: 'from', header: 'From' },
];
const rows: readonly TreegridRow[] = [
  {
    id: 'm1',
    cells: ['Meeting', 'Kim'],
    children: [
      { id: 'm1-r1', cells: ['Re: Meeting', 'Lee'], children: [] },
      { id: 'm1-r2', cells: ['Re: Re: Meeting', 'Park'] },
    ],
  },
  {
    id: 'm2',
    cells: ['Budget', 'Choi'],
    children: [{ id: 'm2-r1', cells: ['Re: Budget', 'Kim'] }],
  },
  { id: 'm3', cells: ['Party', 'Jung'] },
];

const row = (subject: string) =>
  screen.getAllByRole('row').find((element) => element.firstElementChild?.textContent === subject);
const rowOf = (subject: string) => {
  const found = row(subject);
  if (found === undefined) throw new Error(`no row ${subject}`);
  return found;
};
const cell = (name: string) => screen.getByRole('gridcell', { name });
const press = (target: Element, key: string, init: Record<string, unknown> = {}) => {
  fireEvent.keyDown(target, { key, ...init });
};

describe.each([
  ['headless', HeadlessTreegrid],
  ['ui', Treegrid],
] as const)('%s Treegrid', (_, Component) => {
  describe('역할·속성', () => {
    it('이름이 있는 treegrid 안에 row, columnheader, gridcell이 있다', () => {
      render(<Component label="Mail" columns={columns} rows={rows} />);
      expect(screen.getByRole('treegrid', { name: 'Mail' })).toBeTruthy();
      expect(screen.getAllByRole('columnheader').map((element) => element.textContent)).toEqual([
        'Subject',
        'From',
      ]);
      expect(screen.getAllByRole('row')).toHaveLength(4);
      expect(screen.getAllByRole('gridcell')).toHaveLength(6);
    });

    it('행마다 aria-level, aria-setsize, aria-posinset을 두고 부모 행에만 aria-expanded를 둔다', () => {
      render(<Component label="Mail" columns={columns} rows={rows} defaultExpanded={['m1']} />);
      expect(rowOf('Meeting').getAttribute('aria-level')).toBe('1');
      expect(rowOf('Meeting').getAttribute('aria-setsize')).toBe('3');
      expect(rowOf('Meeting').getAttribute('aria-expanded')).toBe('true');
      expect(rowOf('Budget').getAttribute('aria-expanded')).toBe('false');
      expect(rowOf('Party').hasAttribute('aria-expanded')).toBe(false);
      expect(rowOf('Re: Re: Meeting').getAttribute('aria-level')).toBe('2');
      expect(rowOf('Re: Re: Meeting').getAttribute('aria-posinset')).toBe('2');
      expect(rowOf('Re: Re: Meeting').hasAttribute('aria-expanded')).toBe(false);
    });

    it('접힌 행의 자식은 DOM에 없다', () => {
      render(<Component label="Mail" columns={columns} rows={rows} />);
      expect(row('Re: Budget')).toBeUndefined();
    });
  });

  describe('키보드 (행 초점)', () => {
    it('Tab은 한 번만 멈춘다: 처음에는 첫 행만 tabIndex 0이다', () => {
      render(<Component label="Mail" columns={columns} rows={rows} />);
      expect(rowOf('Meeting').tabIndex).toBe(0);
      expect(rowOf('Budget').tabIndex).toBe(-1);
      expect(cell('Meeting').tabIndex).toBe(-1);
    });

    it('오른쪽: 닫힌 부모 행은 펼치고(초점 그대로), 열린 행과 자식 없는 행은 첫 칸으로', () => {
      render(<Component label="Mail" columns={columns} rows={rows} />);
      rowOf('Meeting').focus();
      press(rowOf('Meeting'), 'ArrowRight');
      expect(rowOf('Meeting').getAttribute('aria-expanded')).toBe('true');
      expect(document.activeElement).toBe(rowOf('Meeting'));
      press(rowOf('Meeting'), 'ArrowRight');
      expect(document.activeElement).toBe(cell('Meeting'));
    });

    it('왼쪽: 열린 부모 행은 접고, 자식 행은 부모 행으로, 맨 위의 닫힌 행은 그대로', () => {
      render(<Component label="Mail" columns={columns} rows={rows} defaultExpanded={['m1']} />);
      rowOf('Re: Meeting').focus();
      press(rowOf('Re: Meeting'), 'ArrowLeft');
      expect(document.activeElement).toBe(rowOf('Meeting'));
      press(rowOf('Meeting'), 'ArrowLeft');
      expect(rowOf('Meeting').getAttribute('aria-expanded')).toBe('false');
      press(rowOf('Meeting'), 'ArrowLeft');
      expect(document.activeElement).toBe(rowOf('Meeting'));
    });

    it('아래·위는 행 사이, Home·End(Ctrl 함께도)는 첫 행·끝 행이다. 끝에서 멈춘다', () => {
      render(<Component label="Mail" columns={columns} rows={rows} />);
      rowOf('Meeting').focus();
      press(rowOf('Meeting'), 'ArrowUp');
      expect(document.activeElement).toBe(rowOf('Meeting'));
      press(rowOf('Meeting'), 'ArrowDown');
      expect(document.activeElement).toBe(rowOf('Budget'));
      press(rowOf('Budget'), 'End');
      expect(document.activeElement).toBe(rowOf('Party'));
      press(rowOf('Party'), 'Home', { ctrlKey: true });
      expect(document.activeElement).toBe(rowOf('Meeting'));
    });

    it('Enter는 부모 행을 펼치고 접고, 자식 없는 행이면 onActivate를 부른다', () => {
      const onActivate = vi.fn();
      render(<Component label="Mail" columns={columns} rows={rows} onActivate={onActivate} />);
      rowOf('Budget').focus();
      press(rowOf('Budget'), 'Enter');
      expect(rowOf('Budget').getAttribute('aria-expanded')).toBe('true');
      press(rowOf('Budget'), 'Enter');
      expect(rowOf('Budget').getAttribute('aria-expanded')).toBe('false');
      press(rowOf('Budget'), 'ArrowDown');
      press(rowOf('Party'), 'Enter');
      expect(onActivate).toHaveBeenLastCalledWith('m3');
    });
  });

  describe('키보드 (칸 초점)', () => {
    it('좌·우는 이웃 칸이고 첫 칸에서 왼쪽은 행으로 간다', () => {
      render(<Component label="Mail" columns={columns} rows={rows} />);
      cell('Meeting').focus();
      press(cell('Meeting'), 'ArrowRight');
      expect(document.activeElement).toBe(cell('Kim'));
      press(cell('Kim'), 'ArrowRight');
      expect(document.activeElement).toBe(cell('Kim'));
      press(cell('Kim'), 'ArrowLeft');
      press(cell('Meeting'), 'ArrowLeft');
      expect(document.activeElement).toBe(rowOf('Meeting'));
    });

    it('위·아래는 같은 열의 이웃 행, Home·End는 이 행의 처음·끝 칸, Ctrl+Home·End는 같은 열의 첫 행·끝 행이다', () => {
      render(<Component label="Mail" columns={columns} rows={rows} />);
      cell('Kim').focus();
      press(cell('Kim'), 'ArrowDown');
      expect(document.activeElement).toBe(cell('Choi'));
      press(cell('Choi'), 'Home');
      expect(document.activeElement).toBe(cell('Budget'));
      press(cell('Budget'), 'End');
      expect(document.activeElement).toBe(cell('Choi'));
      press(cell('Choi'), 'End', { ctrlKey: true });
      expect(document.activeElement).toBe(cell('Jung'));
      press(cell('Jung'), 'Home', { ctrlKey: true });
      expect(document.activeElement).toBe(cell('Kim'));
    });

    it('칸에서 Enter는 행 id와 열 id로 onActivate를 부른다', () => {
      const onActivate = vi.fn();
      render(<Component label="Mail" columns={columns} rows={rows} onActivate={onActivate} />);
      cell('Choi').focus();
      press(cell('Choi'), 'Enter');
      expect(onActivate).toHaveBeenLastCalledWith('m2', 'from');
    });

    it('입력기 조합 중인 키는 쓰지 않는다', () => {
      render(<Component label="Mail" columns={columns} rows={rows} />);
      rowOf('Meeting').focus();
      press(rowOf('Meeting'), 'ArrowRight', { isComposing: true });
      expect(rowOf('Meeting').getAttribute('aria-expanded')).toBe('false');
    });
  });

  it('부모 행의 첫 칸을 누르면 펼치고 접는다', () => {
    render(<Component label="Mail" columns={columns} rows={rows} />);
    fireEvent.click(cell('Budget'));
    expect(rowOf('Budget').getAttribute('aria-expanded')).toBe('true');
    fireEvent.click(cell('Choi'));
    expect(rowOf('Budget').getAttribute('aria-expanded')).toBe('true');
  });

  it('expanded를 주면 밖에서 상태를 쥐고 onExpandedChange로 알린다', () => {
    const onExpandedChange = vi.fn();
    function Controlled() {
      const [expanded, setExpanded] = useState<readonly string[]>(['m2']);
      return (
        <Component
          label="Mail"
          columns={columns}
          rows={rows}
          expanded={expanded}
          onExpandedChange={(next) => {
            onExpandedChange(next);
            setExpanded(next);
          }}
        />
      );
    }
    render(<Controlled />);
    expect(rowOf('Budget').getAttribute('aria-expanded')).toBe('true');
    rowOf('Meeting').focus();
    press(rowOf('Meeting'), 'ArrowRight');
    expect(onExpandedChange).toHaveBeenLastCalledWith(['m2', 'm1']);
    expect(rowOf('Meeting').getAttribute('aria-expanded')).toBe('true');
  });
});

describe.each([
  ['headless', HeadlessTreegrid],
  ['ui', Treegrid],
] as const)('%s Treegrid: 포인터', (_, Component) => {
  const treegrid = () => screen.getByRole('treegrid', { name: 'Mail' });
  const point = (target: Element, pointerType = 'mouse') => {
    fireEvent.pointerMove(target, { pointerType });
  };

  it('포인터는 칸 단위로 표시만 한다: 행에 초점이 있으면 초점과 Tab 자리는 그 행 그대로다', () => {
    render(<Component label="Mail" columns={columns} rows={rows} />);
    act(() => {
      rowOf('Meeting').focus();
    });
    expect(rowOf('Meeting').hasAttribute('data-active')).toBe(true);

    point(cell('Choi'));
    expect(document.activeElement).toBe(rowOf('Meeting'));
    expect(cell('Choi').hasAttribute('data-hover')).toBe(true);
    expect(treegrid().querySelectorAll('[data-hover]')).toHaveLength(1);
    expect(rowOf('Meeting').hasAttribute('data-active')).toBe(true);
  });

  it('초점이 밖에 있으면 포인터를 올린 칸에 표시(data-hover)만 하고 Tab 자리는 그대로다', () => {
    render(<Component label="Mail" columns={columns} rows={rows} />);

    point(cell('Jung'));
    expect(document.activeElement).toBe(document.body);
    expect(cell('Jung').tabIndex).toBe(-1);
    expect(rowOf('Meeting').tabIndex).toBe(0);
    expect(cell('Jung').hasAttribute('data-hover')).toBe(true);
  });

  it('키를 누르면 포인터가 다시 움직일 때까지 data-pointer가 떨어진다', () => {
    render(<Component label="Mail" columns={columns} rows={rows} />);
    act(() => {
      cell('Kim').focus();
    });
    point(cell('Kim'));
    expect(treegrid().hasAttribute('data-pointer')).toBe(true);

    press(cell('Kim'), 'ArrowDown');
    expect(treegrid().hasAttribute('data-pointer')).toBe(false);
    expect(document.activeElement).toBe(cell('Choi'));
  });

  it('키를 누르면 마우스 칸 표시(data-hover)를 지우고, 칸을 누르면 그 칸이 초점 칸이 되며 마우스 칸 표시를 지운다', () => {
    render(<Component label="Mail" columns={columns} rows={rows} />);
    act(() => {
      rowOf('Meeting').focus();
    });
    point(cell('Jung'));
    expect(cell('Jung').hasAttribute('data-hover')).toBe(true);

    press(rowOf('Meeting'), 'ArrowDown');
    expect(treegrid().querySelectorAll('[data-hover]')).toHaveLength(0);

    point(cell('Jung'));
    fireEvent.pointerDown(cell('Jung'), { pointerType: 'mouse' });
    act(() => {
      cell('Jung').focus();
    });
    fireEvent.click(cell('Jung'));
    expect(document.activeElement).toBe(cell('Jung'));
    expect(cell('Jung').tabIndex).toBe(0);
    expect(treegrid().hasAttribute('data-pointer')).toBe(false);
    expect(treegrid().querySelectorAll('[data-hover]')).toHaveLength(0);
  });
});

describe('ui Treegrid의 모양', () => {
  it('펼침 화살표는 장식이라 칸 이름에 들어가지 않고, 자식 행은 단계만큼 들여 쓴다', () => {
    render(<Treegrid label="Mail" columns={columns} rows={rows} defaultExpanded={['m1']} />);
    expect(cell('Meeting').querySelector('svg')?.getAttribute('aria-hidden')).toBe('true');
    const indent = cell('Re: Meeting').firstElementChild as HTMLElement;
    expect(indent.style.paddingInlineStart).toBe('1.5rem');
  });
});
