// @vitest-environment jsdom
import { act, cleanup, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { Table } from '../../src/ui/Table.tsx';

/*
 * APG Table (https://www.w3.org/WAI/ARIA/apg/patterns/table/)의 역할·속성 표. 기본 요소 `<table>`이라 키보드 규칙은 없다.
 * 좁은 화면에서 표 상자 안에서만 가로로 스크롤하는지는 E2E(`e2e/components/table.spec.ts`)가 실제 너비로 본다.
 */

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

interface Row {
  name: string;
  seats: number;
}

const rows: Row[] = [
  { name: 'Reading club', seats: 15 },
  { name: 'Walking', seats: 50 },
];

const renderTable = () =>
  render(
    <Table
      caption="Meetings"
      rows={rows}
      getRowKey={(row) => row.name}
      columns={[
        { key: 'name', header: 'Meeting', cell: (row) => row.name, rowHeader: true },
        { key: 'seats', header: 'Seats', cell: (row) => row.seats, align: 'end' },
      ]}
    />,
  );

describe('Table', () => {
  describe('역할·속성', () => {
    it('표 제목(caption)이 표의 이름이다', () => {
      renderTable();

      const table = screen.getByRole('table', { name: 'Meetings' });
      expect(table.querySelector('caption')?.textContent).toBe('Meetings');
    });

    it('열 제목은 th scope="col", 행 제목은 th scope="row"다', () => {
      renderTable();

      const headers = screen.getAllByRole('columnheader');
      expect(headers.map((header) => [header.textContent, header.getAttribute('scope')])).toEqual([
        ['Meeting', 'col'],
        ['Seats', 'col'],
      ]);
      const rowHeaders = screen.getAllByRole('rowheader');
      expect(rowHeaders.map((header) => header.getAttribute('scope'))).toEqual(['row', 'row']);
      expect(within(screen.getAllByRole('row')[1]!).getByRole('cell').textContent).toBe('15');
    });

    it('열 제목의 정렬은 그 열의 칸 정렬과 같다(숫자 열은 끝 쪽)', () => {
      renderTable();

      const [name, seats] = screen.getAllByRole('columnheader');
      expect(name?.className.split(' ')).toContain('text-start');
      expect(seats?.className.split(' ')).toContain('text-end');
      expect(
        within(screen.getAllByRole('row')[1]!).getByRole('cell').className.split(' '),
      ).toContain('text-end');
    });

    it('nowrap을 지정한 열의 칸은 모든 폭에서 줄을 바꾸지 않고, 그 표의 나머지 열은 낱말 단위로 줄을 바꾼다', () => {
      render(
        <Table
          caption="Meetings"
          rows={rows}
          getRowKey={(row) => row.name}
          columns={[
            {
              key: 'name',
              header: 'Meeting',
              cell: (row) => row.name,
              rowHeader: true,
              nowrap: true,
            },
            { key: 'seats', header: 'Seats', cell: (row) => row.seats },
          ]}
        />,
      );

      const row = within(screen.getAllByRole('row')[1]!);
      expect(row.getByRole('rowheader').className.split(' ')).toContain('whitespace-nowrap');
      const cell = row.getByRole('cell').className.split(' ');
      expect(cell).not.toContain('whitespace-nowrap');
      expect(cell).toContain('wrap-break-word');
    });

    it('nowrap을 지정하지 않은 표의 칸에는 줄바꿈 클래스가 없다', () => {
      renderTable();

      const row = within(screen.getAllByRole('row')[1]!);
      for (const cell of [row.getByRole('rowheader'), row.getByRole('cell')]) {
        expect(cell.className).not.toMatch(/whitespace-nowrap|wrap-break-word/);
      }
    });

    it('행 hover 규칙(kasl-table-hover)은 표에 붙는다', () => {
      renderTable();

      expect(screen.getByRole('table').className.split(' ')).toContain('kasl-table-hover');
    });

    it('넘치지 않으면 표 상자는 초점을 받지 않고 역할도 없다', () => {
      const { container } = renderTable();
      const box = container.firstElementChild!;

      expect(box.hasAttribute('tabindex')).toBe(false);
      expect(box.hasAttribute('role')).toBe(false);
    });

    it('표가 상자보다 넓으면 상자가 표 제목을 이름으로 한 region이 되고 초점을 받는다 (키보드로 스크롤)', () => {
      let resize: () => void = () => undefined;
      vi.stubGlobal(
        'ResizeObserver',
        class {
          constructor(callback: () => void) {
            resize = callback;
          }
          observe() {}
          disconnect() {}
        },
      );
      const { container } = renderTable();
      const box = container.firstElementChild as HTMLElement;

      Object.defineProperty(box, 'scrollWidth', { configurable: true, value: 600 });
      Object.defineProperty(box, 'clientWidth', { configurable: true, value: 300 });
      act(() => {
        resize();
      });

      expect(screen.getByRole('region', { name: 'Meetings' })).toBe(box);
      expect(box.tabIndex).toBe(0);
    });
  });
});
