// @vitest-environment jsdom
import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { HolidayList, HolidayView } from '../src/api/types.ts';
import {
  ME,
  createBackend,
  empty,
  heading,
  json,
  me,
  mountApp,
  problem,
  openDialog,
} from './admin-fixtures.tsx';
import { chooseOption } from './select-helpers.ts';
import { unmountAll } from './mounted.ts';

/*
 * 근무 시간 외 판정의 휴일 화면 (`/reviews/access/holidays`).
 */
const LIST = 'GET /api/admin/reviews/holidays';
const ADD = 'POST /api/admin/reviews/holidays';
const REMOVE = 'DELETE /api/admin/reviews/holidays/3';
const PAST =
  '지난 날짜입니다. 그날의 접속기록이 근무 시간 외로 다시 판정됩니다. 오늘 안에만 삭제할 수 있습니다.';
const CHECK = 'POST /api/admin/reviews/holidays/checks';

const reviewer = () =>
  me({
    superAdminFeatures: [{ key: 'reviews', label: '정기 점검' }],
  });

const holiday = (overrides: Partial<HolidayView>): HolidayView => ({
  id: 1,
  date: '2026-12-25',
  name: '기독탄신일',
  kind: 'PUBLIC',
  source: 'KASL',
  createdAt: '2026-01-01T00:00:00Z',
  createdByName: null,
  removable: false,
  ...overrides,
});

const list = (overrides: Partial<HolidayList> = {}): HolidayList => ({
  holidayOffHours: true,
  today: '2026-12-09',
  rulesLastYear: 2050,
  holidays: [
    holiday({ id: 1, date: '2026-10-05', name: '대체공휴일(개천절)', kind: 'SUBSTITUTE' }),
    holiday({
      id: 2,
      date: '2026-11-20',
      name: '지난 창립기념일',
      kind: 'ORGANIZATION',
      source: 'ADMIN',
      createdByName: '김관리',
    }),
    holiday({
      id: 3,
      date: '2026-12-31',
      name: '종무식',
      kind: 'ORGANIZATION',
      source: 'ADMIN',
      createdByName: '김관리',
      removable: true,
    }),
    holiday({ id: 4, date: '2027-01-01', name: '1월 1일' }),
  ],
  yearCheck: null,
  ...overrides,
});

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
  sessionStorage.clear();
});

afterEach(() => {
  // mount()로 띄운 앱을 먼저 내린다(DOM을 비우기 전에, mounted.ts)
  unmountAll();
  cleanup();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

const table = () => within(screen.getByRole('table', { name: '2026년 휴일' }));

/** 종무식의 삭제 메뉴를 눌러 확인 대화상자를 연다 */
const openRemove = async () => {
  const opener = table().getByRole('button', { name: /종무식/ });
  opener.focus();
  fireEvent.click(opener);
  fireEvent.click(screen.getByRole('menuitem', { name: '삭제' }));
  return within(await screen.findByRole('alertdialog', { name: '휴일 삭제' }));
};

describe('근무 시간 외 판정의 휴일', () => {
  it('올해의 휴일을 종류·추가한 사람과 함께 보이고, 삭제할 수 있는 날(`removable`)만 삭제 메뉴가 있다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [LIST]: () => json(200, list()),
    });

    mountApp(backend.client, '/reviews/access/holidays');
    await heading('근무 시간 외 판정의 휴일');

    expect(table().getAllByRole('rowheader')).toHaveLength(3);
    expect(table().getByText('대체공휴일')).toBeDefined();
    expect(table().getByText('시스템(자동 추가)')).toBeDefined();
    expect(table().queryByRole('button', { name: /대체공휴일\(개천절\)/ })).toBeNull();
    expect(table().queryByRole('button', { name: /지난 창립기념일/ })).toBeNull();
    expect(table().getByRole('button', { name: /종무식/ })).toBeDefined();
    // 삭제할 수 없는 이유를 표 위에서 알린다
    expect(screen.getByText(/지난 기록의 근무 시간 외 판정이 변경되지 않게/)).toBeDefined();
  });

  it('연도를 고르고 [적용]을 누르면 그 해의 휴일을 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [LIST]: () => json(200, list()),
    });

    mountApp(backend.client, '/reviews/access/holidays');
    await heading('근무 시간 외 판정의 휴일');
    chooseOption(screen.getByLabelText('연도'), '2027');
    expect(screen.queryByRole('table', { name: '2027년 휴일' })).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: '적용' }));

    const next = within(screen.getByRole('table', { name: '2027년 휴일' }));
    expect(next.getAllByRole('rowheader')).toHaveLength(1);
  });

  it('올해 남은 휴일이 없으면(연말에 시작한 사이트) 휴일이 있는 내년을 먼저 보이고, 올해를 선택하면 비어 있는 이유를 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [LIST]: () =>
        json(200, list({ holidays: [holiday({ id: 4, date: '2027-01-01', name: '1월 1일' })] })),
    });

    mountApp(backend.client, '/reviews/access/holidays');
    await heading('근무 시간 외 판정의 휴일');
    expect(screen.getByRole('table', { name: '2027년 휴일' })).toBeDefined();

    chooseOption(screen.getByLabelText('연도'), '2026');
    fireEvent.click(screen.getByRole('button', { name: '적용' }));
    expect(
      screen.getByText(
        '2026년의 남은 날에는 휴일이 없습니다. 이 사이트를 시작하기 전에 지난 휴일은 추가하지 않습니다.',
      ),
    ).toBeDefined();
  });

  it('추가는 날짜·종류·이름을 보낸다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [LIST]: () => json(200, list()),
      [ADD]: () =>
        json(
          201,
          holiday({
            id: 9,
            date: '2027-03-03',
            name: '제23대 국회의원 선거일',
            kind: 'ELECTION',
            source: 'ADMIN',
            removable: true,
          }),
        ),
    });

    mountApp(backend.client, '/reviews/access/holidays');
    await heading('근무 시간 외 판정의 휴일');
    const form = openDialog('휴일 추가');
    fireEvent.change(screen.getByLabelText(/^날짜/), { target: { value: '2027-03-03' } });
    chooseOption(screen.getByRole('combobox', { name: /^종류/ }), 'ELECTION');
    fireEvent.change(screen.getByLabelText(/^이름/), {
      target: { value: '제23대 국회의원 선거일' },
    });
    fireEvent.click(form.getByRole('button', { name: '휴일 추가' }));

    await waitFor(() => {
      expect(backend.bodyOf(ADD)).toEqual({
        date: '2027-03-03',
        kind: 'ELECTION',
        name: '제23대 국회의원 선거일',
      });
    });
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).toBeNull();
    });
    expect(document.activeElement).toBe(screen.getByRole('button', { name: '휴일 추가' }));
  });

  it('고친 칸의 오류만 사라지고 다른 칸의 오류는 남는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [LIST]: () => json(200, list()),
    });
    mountApp(backend.client, '/reviews/access/holidays');
    await heading('근무 시간 외 판정의 휴일');
    const form = openDialog('휴일 추가');
    fireEvent.click(form.getByRole('button', { name: '휴일 추가' }));
    expect(screen.getByText('날짜를 선택해 주세요.')).toBeDefined();
    expect(screen.getByText('이름을 입력해 주세요.')).toBeDefined();

    fireEvent.change(screen.getByLabelText(/^날짜/), { target: { value: '2027-03-03' } });
    expect(screen.queryByText('날짜를 선택해 주세요.')).toBeNull();
    expect(screen.getByText('이름을 입력해 주세요.')).toBeDefined();
  });

  it('지난 날을 선택하면 저장하기 전에 오늘만 삭제할 수 있음을 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [LIST]: () => json(200, list()),
    });
    mountApp(backend.client, '/reviews/access/holidays');
    await heading('근무 시간 외 판정의 휴일');
    openDialog('휴일 추가');
    const date = screen.getByLabelText(/^날짜/);

    fireEvent.change(date, { target: { value: '2026-12-08' } });
    expect(screen.getByText(PAST)).toBeDefined();
    fireEvent.change(date, { target: { value: '2026-12-09' } });
    expect(screen.queryByText(PAST)).toBeNull();
  });

  it('삭제는 확인을 거친다. 취소하면 보내지 않고 초점이 돌아오며, 삭제하면 목록 제목으로 초점이 간다', async () => {
    let removed = false;
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [LIST]: () =>
        json(
          200,
          list(removed ? { holidays: list().holidays.filter((item) => item.id !== 3) } : {}),
        ),
      [REMOVE]: () => {
        removed = true;
        return empty();
      },
    });
    mountApp(backend.client, '/reviews/access/holidays');
    await heading('근무 시간 외 판정의 휴일');

    const first = await openRemove();
    fireEvent.click(first.getByRole('button', { name: '취소' }));
    expect(screen.queryByRole('alertdialog')).toBeNull();
    await waitFor(() => {
      expect(document.activeElement).toBe(table().getByRole('button', { name: /종무식/ }));
    });
    expect(backend.count(REMOVE)).toBe(0);

    const second = await openRemove();
    fireEvent.click(second.getByRole('button', { name: '휴일 삭제' }));
    await waitFor(() => {
      expect(table().queryByText('종무식')).toBeNull();
    });
    await waitFor(() => {
      expect(document.activeElement?.tagName).toBe('H2');
    });
    expect(backend.count(REMOVE)).toBe(1);
  });

  it('삭제가 거부되면(409) 확인 대화상자 안에 서버가 알린 이유를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [LIST]: () => json(200, list()),
      'DELETE /api/admin/reviews/holidays/3': () =>
        problem(409, 'conflict', {
          detail: '오늘 이전의 휴일은 추가한 날에만 삭제할 수 있습니다.',
        }),
    });

    mountApp(backend.client, '/reviews/access/holidays');
    await heading('근무 시간 외 판정의 휴일');
    const dialog = await openRemove();
    fireEvent.click(dialog.getByRole('button', { name: '휴일 삭제' }));

    expect(await dialog.findByText(/오늘 이전의 휴일은 추가한 날에만/)).toBeDefined();
    expect(screen.getAllByRole('alertdialog')).toHaveLength(1);
  });

  it('12월에는 내년 공휴일을 확인하라고 안내하고 [확인함]은 그 해를 보낸다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [LIST]: () =>
        json(200, list({ yearCheck: { year: 2027, checkedAt: null, checkedByName: null } })),
      [CHECK]: () => json(200, list()),
    });

    mountApp(backend.client, '/reviews/access/holidays');
    await heading('근무 시간 외 판정의 휴일');
    expect(screen.getByText(/2027년 공휴일을 확인해 주세요/)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '확인함' }));

    await waitFor(() => {
      expect(backend.bodyOf(CHECK)).toEqual({ year: 2027 });
    });
  });

  it('지금 근무 시간 기준이 휴일을 근무 시간 외로 보지 않으면 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [LIST]: () => json(200, list({ holidayOffHours: false })),
      'DELETE /api/admin/reviews/holidays/3': () => empty(),
    });

    mountApp(backend.client, '/reviews/access/holidays');
    await heading('근무 시간 외 판정의 휴일');

    expect(screen.getByText(/휴일을 근무 시간 외로 보지 않습니다/)).toBeDefined();
  });
});
