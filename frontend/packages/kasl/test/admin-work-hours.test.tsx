// @vitest-environment jsdom
import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { WorkHoursPage, WorkHoursVersion } from '../src/api/types.ts';
import {
  describeWorkDays,
  groupWorkDays,
  minuteOf,
  neighborsOf,
} from '../src/admin/review/work-hours.ts';
import {
  ME,
  createBackend,
  heading,
  json,
  me,
  mountApp,
  problem,
  openDialog,
  actionDone,
} from './admin-fixtures.tsx';
import { chooseOption } from './select-helpers.ts';
import { unmountAll } from './mounted.ts';

/*
 * 근무 시간 외 판정의 기준 화면 (`/reviews/access/work-hours`).
 */
const PAGE = 'GET /api/admin/reviews/work-hours';
const CHANGE = 'POST /api/admin/reviews/work-hours';
const EXEMPT = 'POST /api/admin/reviews/work-hours/exemptions';

const reviewer = () =>
  me({
    superAdminFeatures: [{ key: 'reviews', label: '정기 점검' }],
  });

const WEEKDAYS = (['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY'] as const).map((day) => ({
  day,
  start: '09:00',
  end: '18:00',
}));

const version = (overrides: Partial<WorkHoursVersion>): WorkHoursVersion => ({
  id: 1,
  effectiveFrom: '1970-01-01T00:00:00Z',
  enabled: true,
  reason: null,
  holidaysOff: true,
  days: WEEKDAYS,
  source: 'CONFIG',
  createdAt: '1970-01-01T00:00:00Z',
  createdByName: null,
  current: true,
  removable: false,
  ...overrides,
});

const page = (overrides: Partial<WorkHoursPage> = {}): WorkHoursPage => {
  const scheduled = version({
    id: 3,
    effectiveFrom: '2027-01-01T00:00:00+09:00',
    source: 'ADMIN',
    createdAt: '2026-12-10T01:00:00Z',
    createdByName: '김관리',
    days: [...WEEKDAYS, { day: 'SATURDAY', start: '10:00', end: '14:00' }],
    current: false,
    removable: true,
  });
  const initial = version({ current: true });
  return {
    today: '2026-12-11',
    lastEffectiveOn: '2027-12-11',
    current: initial,
    versions: [scheduled, initial],
    exemptions: [
      {
        id: 7,
        adminId: 5,
        adminName: '박교대',
        reason: '야간 교대 근무',
        startedAt: '2026-12-01T01:00:00Z',
        startedByName: '김관리',
        endedAt: null,
        endedByName: null,
      },
    ],
    candidates: [{ id: 6, displayName: '이상담', roleName: '상담원' }],
    ...overrides,
  };
};

/** 새 기준을 추가하는 화면으로 간다 */
const openForm = async () => {
  fireEvent.click(screen.getByRole('link', { name: '새 기준 추가' }));
  await heading('새 기준 추가');
};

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

describe('근무 시간 요약', () => {
  it('이어진 요일을 묶어 "월~금 09:00~18:00, 토·일 쉼"으로 쓴다', () => {
    const text = describeWorkDays(
      WEEKDAYS,
      (day) => ({ MONDAY: '월', FRIDAY: '금', SATURDAY: '토', SUNDAY: '일' })[day as string] ?? day,
      (days, time) => (time === null ? `${days} 쉼` : `${days} ${time.start}~${time.end}`),
      ', ',
    );

    expect(text).toBe('월~금 09:00~18:00, 토·일 쉼');
  });

  it('근무 시간이 다른 요일은 따로 묶는다', () => {
    const groups = groupWorkDays([...WEEKDAYS, { day: 'SATURDAY', start: '10:00', end: '14:00' }]);

    expect(groups.map((group) => group.days.length)).toEqual([5, 1, 1]);
  });

  it('시각은 HH:mm만 받고, 끝 시각은 24:00도 받는다', () => {
    expect([
      minuteOf('09:30'),
      minuteOf('24:00'),
      minuteOf('24:00', true),
      minuteOf('9:00'),
    ]).toEqual([570, null, 1440, null]);
  });
});

describe('근무 시간 외 판정의 기준', () => {
  it('판정이 위반 기준이 아니라는 안내와 근거, 지금 기준의 요일별 근무 시간을 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [PAGE]: () => json(200, page()),
    });

    mountApp(backend.client, '/reviews/access/work-hours');
    await heading('근무 시간 외 판정의 기준');

    expect(screen.getByText(/법이 정한 위반 기준이 아니라/)).toBeDefined();
    expect(screen.getByText('「개인정보의 안전성 확보조치 기준」 제8조 ②')).toBeDefined();
    expect(screen.getByRole('button', { name: '근무 시간 외 판정이란 도움말' })).toBeDefined();
    expect(screen.getByText(/개인별 근무표는 받지 않습니다/)).toBeDefined();
    const current = within(screen.getByRole('table', { name: '지금 기준의 요일별 근무 시간' }));
    expect(
      within(
        current.getByRole('rowheader', { name: '토요일' }).closest('tr') as HTMLElement,
      ).getByRole('cell').textContent,
    ).toContain('쉬는 요일');
  });

  it('이력의 모든 행에 "이 기준으로 새 기준 추가"가 있고, 앞으로 적용될 기준만 삭제 메뉴가 있다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [PAGE]: () => json(200, page()),
    });

    mountApp(backend.client, '/reviews/access/work-hours');
    await heading('근무 시간 외 판정의 기준');

    const history = within(screen.getByRole('table', { name: '근무 시간 기준 변경 이력' }));
    expect(history.getByText('적용 예정')).toBeDefined();
    expect(history.getByText('지금 적용 중')).toBeDefined();
    expect(history.getByText('시스템(기본값)')).toBeDefined();
    const menus = history.getAllByRole('button');
    expect(menus).toHaveLength(2);
    fireEvent.click(menus[0] as HTMLElement);
    expect(screen.getByRole('menuitem', { name: '이 기준으로 새 기준 추가' })).toBeDefined();
    expect(screen.getByRole('menuitem', { name: '삭제' })).toBeDefined();
    fireEvent.keyDown(screen.getByRole('menuitem', { name: '삭제' }), { key: 'Escape' });
    fireEvent.click(menus[1] as HTMLElement);
    expect(screen.getByRole('menuitem', { name: '이 기준으로 새 기준 추가' })).toBeDefined();
    expect(screen.queryByRole('menuitem', { name: '삭제' })).toBeNull();
    expect(history.getByText(/월~금 09:00~18:00, 토 10:00~14:00, 일 쉼, 휴일 쉼/)).toBeDefined();
  });

  it('토요일 근무를 켜서 저장하면 근무하는 요일만 보낸다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [PAGE]: () => json(200, page()),
      [CHANGE]: () => json(201, version({ id: 9, source: 'ADMIN' })),
    });

    mountApp(backend.client, '/reviews/access/work-hours');
    await heading('근무 시간 외 판정의 기준');
    await openForm();
    fireEvent.click(screen.getByLabelText('토요일 근무함'));
    fireEvent.change(screen.getByLabelText(/^토요일 시작/), { target: { value: '10:00' } });
    fireEvent.change(screen.getByLabelText(/^토요일 끝/), { target: { value: '14:00' } });
    fireEvent.click(screen.getByRole('button', { name: '새 기준 저장' }));

    await waitFor(() => {
      expect(backend.bodyOf(CHANGE)).toEqual({
        effectiveOn: '2026-12-11',
        enabled: true,
        reason: null,
        holidaysOff: true,
        days: [...WEEKDAYS, { day: 'SATURDAY', start: '10:00', end: '14:00' }],
      });
    });
  });

  it('시작이 끝보다 늦으면 보내지 않고 칸 옆에 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [PAGE]: () => json(200, page()),
    });

    mountApp(backend.client, '/reviews/access/work-hours');
    await heading('근무 시간 외 판정의 기준');
    await openForm();
    fireEvent.change(screen.getByLabelText(/^월요일 끝/), { target: { value: '08:00' } });
    fireEvent.click(screen.getByRole('button', { name: '새 기준 저장' }));

    expect(await screen.findByText('시작은 끝보다 앞이어야 합니다.')).toBeDefined();
    expect(backend.count(CHANGE)).toBe(0);
  });

  it('모든 계정의 판정을 끌 때는 사유가 필요하고, 다른 이상 징후는 그대로 본다고 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [PAGE]: () => json(200, page()),
      [CHANGE]: () => json(201, version({ id: 9, enabled: false, reason: '24시간 운영' })),
    });

    mountApp(backend.client, '/reviews/access/work-hours');
    await heading('근무 시간 외 판정의 기준');
    await openForm();
    fireEvent.click(screen.getByLabelText('모든 계정을 판정하지 않습니다'));
    expect(screen.getByText(/반복 실패, 대량 조회, 새 IP.*그대로 봅니다/)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '새 기준 저장' }));
    expect(await screen.findByText('사유를 입력해 주세요.')).toBeDefined();

    fireEvent.change(screen.getByLabelText(/^판정하지 않는 사유/), {
      target: { value: '24시간 운영' },
    });
    fireEvent.click(screen.getByRole('button', { name: '새 기준 저장' }));

    await waitFor(() => {
      expect(backend.bodyOf(CHANGE)).toMatchObject({ enabled: false, reason: '24시간 운영' });
    });
  });

  it('지금 모든 계정의 판정이 꺼져 있으면 사유를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [PAGE]: () =>
        json(
          200,
          page({
            current: version({ enabled: false, reason: '24시간 상담 운영', source: 'ADMIN' }),
          }),
        ),
    });

    mountApp(backend.client, '/reviews/access/work-hours');
    await heading('근무 시간 외 판정의 기준');

    expect(screen.getByText(/사유: 24시간 상담 운영/)).toBeDefined();
  });

  it('계정을 제외할 때 계정과 사유를 보내고, 제외 중인 계정은 [다시 판정] 메뉴가 있다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [PAGE]: () => json(200, page()),
      [EXEMPT]: () =>
        json(201, {
          id: 8,
          adminId: 6,
          adminName: '이상담',
          reason: '야간 상담',
          startedAt: '2026-12-11T01:00:00Z',
          startedByName: '김관리',
          endedAt: null,
          endedByName: null,
        }),
    });

    mountApp(backend.client, '/reviews/access/work-hours');
    await heading('근무 시간 외 판정의 기준');
    const exemptions = within(screen.getByRole('table', { name: '판정에서 제외한 계정' }));
    expect(exemptions.getByRole('button', { name: /박교대/ })).toBeDefined();
    const form = openDialog('판정에서 제외할 계정 추가');
    chooseOption(form.getByRole('combobox', { name: /^계정/ }), '6');
    fireEvent.change(screen.getByLabelText(/^제외 사유/), { target: { value: '야간 상담' } });
    fireEvent.click(form.getByRole('button', { name: '판정에서 제외' }));

    await waitFor(() => {
      expect(backend.bodyOf(EXEMPT)).toEqual({ adminId: 6, reason: '야간 상담' });
    });
    expect(await actionDone('이상담 계정을 근무 시간 외 판정에서 제외했습니다.')).toBeDefined();
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('제외할 수 있는 계정이 없으면 추가 버튼 대신 그 이유를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [PAGE]: () => json(200, page({ candidates: [] })),
    });

    mountApp(backend.client, '/reviews/access/work-hours');
    await heading('근무 시간 외 판정의 기준');

    expect(screen.getByText('제외할 수 있는 계정이 없습니다.')).toBeDefined();
    expect(screen.queryByRole('button', { name: '판정에서 제외할 계정 추가' })).toBeNull();
  });

  it('적용할 기준의 삭제는 확인을 거치고, 거부되면(409) 그 대화상자 안에 서버가 알린 이유를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [PAGE]: () => json(200, page()),
      'DELETE /api/admin/reviews/work-hours/3': () =>
        problem(409, 'conflict', { detail: '이미 적용된 근무 시간 기준은 삭제할 수 없습니다.' }),
    });

    mountApp(backend.client, '/reviews/access/work-hours');
    await heading('근무 시간 외 판정의 기준');
    const history = within(screen.getByRole('table', { name: '근무 시간 기준 변경 이력' }));
    fireEvent.click(history.getAllByRole('button')[0] as HTMLElement);
    fireEvent.click(screen.getByRole('menuitem', { name: '삭제' }));

    const dialog = within(await screen.findByRole('alertdialog', { name: '기준 삭제' }));
    expect(backend.count('DELETE /api/admin/reviews/work-hours/3')).toBe(0);
    fireEvent.click(dialog.getByRole('button', { name: '기준 삭제' }));

    expect(
      await dialog.findByText('이미 적용된 근무 시간 기준은 삭제할 수 없습니다.'),
    ).toBeDefined();
    expect(screen.getAllByRole('alertdialog')).toHaveLength(1);
  });
});

describe('새 기준 입력', () => {
  const mounted = async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [PAGE]: () => json(200, page()),
    });
    mountApp(backend.client, '/reviews/access/work-hours');
    await heading('근무 시간 외 판정의 기준');
    return backend;
  };

  it('[새 기준 추가]는 다른 화면을 열고, 지금 기준의 값과 오늘로 채워 둔다', async () => {
    await mounted();
    // 이력 화면에는 폼이 없다
    expect(screen.queryByLabelText(/^적용 시작일/)).toBeNull();

    await openForm();
    expect(window.location.pathname).toBe('/manage-7f3a/reviews/access/work-hours/new');
    expect(screen.getByLabelText<HTMLInputElement>(/^적용 시작일/).value).toBe('2026-12-11');
    expect(screen.getByLabelText<HTMLInputElement>(/^월요일 시작/).value).toBe('09:00');
    expect(screen.queryByLabelText(/^토요일 시작/)).toBeNull();
    expect(
      within(screen.getByRole('main'))
        .getByRole('link', { name: '근무 시간 외 판정의 기준' })
        .getAttribute('href'),
    ).toBe('/manage-7f3a/reviews/access/work-hours');
  });

  it('적용 시작일 아래에 직전 기준과 다음 적용 예정 기준을 알리고, 칸의 설명으로 연결한다', async () => {
    await mounted();
    await openForm();
    const effectiveOn = screen.getByLabelText(/^적용 시작일/);
    const describedBy = () =>
      (effectiveOn.getAttribute('aria-describedby') ?? '')
        .split(' ')
        .map((id) => document.getElementById(id)?.textContent ?? '')
        .join(' ');

    expect(describedBy()).toContain(
      '이 날짜 직전의 기준: 월~금 09:00~18:00, 토·일 쉼, 휴일 쉼 (지금 기준, 기본값)',
    );
    expect(describedBy()).toContain(
      '이 기준은 2027. 1. 1.에 적용 예정인 기준이 시작되기 전까지만 적용됩니다.',
    );

    fireEvent.change(effectiveOn, { target: { value: '2027-02-01' } });
    expect(describedBy()).toContain(
      '이 날짜 직전의 기준: 월~금 09:00~18:00, 토 10:00~14:00, 일 쉼, 휴일 쉼 (2027. 1. 1.부터 적용 예정)',
    );
    expect(describedBy()).not.toContain('전까지만');
    expect(effectiveOn.closest('[aria-live]')).toBeNull();
  });

  it('같은 날 시작하는 기준이 있으면 미리 알리고 보내지 않는다', async () => {
    const backend = await mounted();
    await openForm();
    const effectiveOn = screen.getByLabelText(/^적용 시작일/);
    fireEvent.change(effectiveOn, { target: { value: '2027-01-01' } });
    expect(
      screen.getByText(/이 날짜부터 적용하는 기준이 이미 있어 저장할 수 없습니다/),
    ).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: '새 기준 저장' }));
    await waitFor(() => {
      expect(effectiveOn.getAttribute('aria-invalid')).toBe('true');
    });
    expect(document.activeElement).toBe(effectiveOn);
    expect(backend.count(CHANGE)).toBe(0);
  });

  it('[직전 기준의 값으로 채우기]는 직전 기준의 값으로 채우고, 날짜만 바꾸면 입력을 덮어쓰지 않는다', async () => {
    await mounted();
    await openForm();
    fireEvent.change(screen.getByLabelText(/^적용 시작일/), { target: { value: '2027-02-01' } });
    expect(screen.queryByLabelText(/^토요일 시작/)).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: '직전 기준의 값으로 채우기' }));
    expect(screen.getByLabelText<HTMLInputElement>(/^토요일 시작/).value).toBe('10:00');
    expect(screen.getByLabelText<HTMLInputElement>(/^토요일 끝/).value).toBe('14:00');

    fireEvent.change(screen.getByLabelText(/^적용 시작일/), { target: { value: '2026-12-20' } });
    expect(screen.getByLabelText<HTMLInputElement>(/^토요일 시작/).value).toBe('10:00');
  });

  it('이력 행의 "이 기준으로 새 기준 추가"는 그 행의 값으로 채운 화면을 열고 적용 시작일은 오늘이다', async () => {
    await mounted();
    const history = within(screen.getByRole('table', { name: '근무 시간 기준 변경 이력' }));
    fireEvent.click(history.getAllByRole('button')[0] as HTMLElement);
    fireEvent.click(screen.getByRole('menuitem', { name: '이 기준으로 새 기준 추가' }));

    await heading('새 기준 추가');
    const effectiveOn = screen.getByLabelText<HTMLInputElement>(/^적용 시작일/);
    expect(effectiveOn.value).toBe('2026-12-11');
    expect(screen.getByLabelText<HTMLInputElement>(/^토요일 시작/).value).toBe('10:00');
  });

  it('저장에 성공하면 근무 시간 화면으로 돌아가 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, reviewer()),
      [PAGE]: () => json(200, page()),
      [CHANGE]: () => json(201, version({ id: 9, source: 'ADMIN' })),
    });
    mountApp(backend.client, '/reviews/access/work-hours');
    await heading('근무 시간 외 판정의 기준');
    await openForm();
    fireEvent.click(screen.getByRole('button', { name: '새 기준 저장' }));

    await heading('근무 시간 외 판정의 기준');
    expect(
      await within(screen.getByRole('region', { name: '알림' })).findByText(
        '2026. 12. 11.부터 적용할 기준을 저장했습니다.',
      ),
    ).toBeDefined();
    expect(screen.queryByLabelText(/^적용 시작일/)).toBeNull();
  });
});

describe('적용 시작일의 앞뒤 기준', () => {
  const scheduled = (id: number, effectiveFrom: string): WorkHoursVersion =>
    version({ id, effectiveFrom, source: 'ADMIN', current: false, removable: true });
  const data = {
    today: '2026-12-11',
    current: version({}),
    versions: [
      scheduled(4, '2027-03-01T00:00:00+09:00'),
      scheduled(3, '2027-01-01T00:00:00+09:00'),
      version({}),
    ],
  };

  it('두 적용 예정 기준 사이의 날은 앞의 것이 직전, 뒤의 것이 다음이다', () => {
    const found = neighborsOf(data, '2027-02-01');
    expect([found.previous?.id, found.next?.id, found.duplicate]).toEqual([3, 4, false]);
  });

  it('오늘은 지금 기준이 직전이고 가장 이른 적용 예정이 다음이다', () => {
    const found = neighborsOf(data, '2026-12-11');
    expect([found.previous?.id, found.next?.id, found.duplicate]).toEqual([1, 3, false]);
  });

  it('적용 예정 기준과 같은 날이면 겹친다고 알린다', () => {
    const found = neighborsOf(data, '2027-03-01');
    expect([found.previous?.id, found.next?.id, found.duplicate]).toEqual([3, undefined, true]);
  });
});
