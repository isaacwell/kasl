import type { ContentRequest } from './fake-content.ts';
import { type Reply, conflict, fieldError, forbidden, notFound } from './fake-http.ts';

/**
 * 가짜 API 가운데 근무 시간 외 판정의 기준 (`/api/admin/reviews/work-hours`).
 * 모양은 `WorkHoursController`에 맞췄다. 기준 변경 이력(적용 시작 순)과 계정별 제외를 메모리에 둔다.
 * 처음 기준은 설정 파일의 기본값(월~금 09:00~18:00, 토·일 쉼, 휴일 쉼)이다.
 */

const DAYS = [
  'MONDAY',
  'TUESDAY',
  'WEDNESDAY',
  'THURSDAY',
  'FRIDAY',
  'SATURDAY',
  'SUNDAY',
] as const;

type Day = (typeof DAYS)[number];

interface FakeWorkDay {
  day: Day;
  start: string;
  end: string;
}

interface FakeVersion {
  id: number;
  effectiveFrom: string;
  enabled: boolean;
  reason: string | null;
  holidaysOff: boolean;
  days: FakeWorkDay[];
  source: 'CONFIG' | 'ADMIN';
  createdAt: string;
  createdByName: string | null;
}

interface FakeExemption {
  id: number;
  adminId: number;
  adminName: string;
  reason: string;
  startedAt: string;
  startedByName: string;
  endedAt: string | null;
  endedByName: string | null;
}

export interface WorkHoursState {
  versions: FakeVersion[];
  exemptions: FakeExemption[];
  nextId: number;
}

/** 이 영역이 쓰는 호스트의 일부(`ReviewHost`와 같은 모양) */
export interface WorkHoursHost {
  superAdmin: boolean;
  me: { id: number; displayName: string; roleName: string };
  requireReauth: () => void;
  accounts: () => { id: number; displayName: string; roleName: string }[];
}

const KST = 9 * 60 * 60 * 1000;
const TIME = /^([01]\d|2[0-3]):[0-5]\d$/;
const DATE = /^\d{4}-\d{2}-\d{2}$/;

const at = (value: number) => new Date(value).toISOString();
const todayKst = () => new Date(Date.now() + KST).toISOString().slice(0, 10);
const minuteOf = (value: string, end: boolean) => {
  if (end && value === '24:00') return 24 * 60;
  if (!TIME.test(value)) return null;
  const [hour, minute] = value.split(':').map(Number);
  return (hour ?? 0) * 60 + (minute ?? 0);
};

export function initialWorkHours(): WorkHoursState {
  return {
    versions: [
      {
        id: 1,
        effectiveFrom: '1970-01-01T00:00:00.000Z',
        enabled: true,
        reason: null,
        holidaysOff: true,
        days: DAYS.slice(0, 5).map((day) => ({ day, start: '09:00', end: '18:00' })),
        source: 'CONFIG',
        createdAt: '1970-01-01T00:00:00.000Z',
        createdByName: null,
      },
    ],
    exemptions: [],
    nextId: 2,
  };
}

function current(state: WorkHoursState, now: number): FakeVersion {
  let found = state.versions[0];
  for (const version of state.versions) {
    if (Date.parse(version.effectiveFrom) <= now) found = version;
  }
  if (found === undefined) throw new Error('지금 적용할 근무 시간 기준이 없습니다');
  return found;
}

/** 접속기록 점검 화면의 요약(`WorkHoursStatus`) */
export function workHoursStatus(state: WorkHoursState, from: number, to: number) {
  const now = Date.now();
  const now_ = current(state, now);
  const versions = state.versions;
  let disabledInPeriod = false;
  let changedInPeriod = false;
  versions.forEach((version, index) => {
    const start = index === 0 ? -Infinity : Date.parse(version.effectiveFrom);
    const next = versions[index + 1];
    const end = next === undefined ? Infinity : Date.parse(next.effectiveFrom);
    if (!version.enabled && start < to && end > from) disabledInPeriod = true;
    if (index > 0 && start > from && start < to) changedInPeriod = true;
  });
  const exempted = new Set(
    state.exemptions
      .filter(
        (each) =>
          Date.parse(each.startedAt) < to &&
          (each.endedAt === null || Date.parse(each.endedAt) > from),
      )
      .map((each) => each.adminId),
  );
  return {
    enabled: now_.enabled,
    reason: now_.reason,
    holidaysOff: now_.holidaysOff,
    days: now_.days,
    disabledInPeriod,
    changedInPeriod,
    exemptedAccounts: exempted.size,
  };
}

function page(state: WorkHoursState, host: WorkHoursHost) {
  const now = Date.now();
  const today = todayKst();
  const active = current(state, now);
  const view = (version: FakeVersion) => ({
    ...version,
    current: version.id === active.id,
    removable: version.source === 'ADMIN' && Date.parse(version.effectiveFrom) > now,
  });
  const open = new Set(
    state.exemptions.filter((each) => each.endedAt === null).map((each) => each.adminId),
  );
  const exemptions = [...state.exemptions]
    .reverse()
    .sort((a, b) => Number(a.endedAt !== null) - Number(b.endedAt !== null));
  return {
    today,
    lastEffectiveOn: `${Number(today.slice(0, 4)) + 1}${today.slice(4)}`,
    current: view(active),
    versions: [...state.versions].reverse().map(view),
    exemptions,
    candidates: host
      .accounts()
      .filter((account) => !open.has(account.id))
      .map((account) => ({
        id: account.id,
        displayName: account.displayName,
        roleName: account.roleName,
      })),
  };
}

const textOf = (body: Record<string, unknown>, field: string) => {
  const value = body[field];
  return typeof value === 'string' ? value.trim() : '';
};

export function routeWorkHours(
  state: WorkHoursState,
  host: WorkHoursHost,
  request: ContentRequest,
): Reply | null {
  const { method, path, body } = request;
  if (!host.superAdmin) throw forbidden('이 기능은 최고관리자만 사용할 수 있습니다.');
  const base = '/api/admin/reviews/work-hours';
  if (path === base && method === 'GET') return { status: 200, body: page(state, host) };
  if (path === base && method === 'POST') {
    host.requireReauth();
    const effectiveOn = textOf(body, 'effectiveOn');
    const today = todayKst();
    if (!DATE.test(effectiveOn) || effectiveOn < today) {
      throw fieldError(
        'effectiveOn',
        '적용 시작일은 오늘이나 그 뒤여야 합니다. 지난 기록은 그때의 기준으로 판정합니다.',
      );
    }
    const enabled = body['enabled'] !== false;
    const reason = textOf(body, 'reason');
    if (!enabled && reason === '') throw fieldError('reason', '사유를 입력해 주세요.');
    const days: FakeWorkDay[] = [];
    const requested = Array.isArray(body['days'])
      ? (body['days'] as Record<string, unknown>[])
      : [];
    for (const each of requested) {
      const day = textOf(each, 'day') as Day;
      const start = textOf(each, 'start');
      const end = textOf(each, 'end');
      const startMinute = minuteOf(start, false);
      const endMinute = minuteOf(end, true);
      if (startMinute === null || endMinute === null || startMinute >= endMinute) {
        throw fieldError(`days.${day}`, '근무 시간의 시작은 끝보다 앞이어야 합니다.');
      }
      days.push({ day, start, end });
    }
    const now = Date.now();
    const from = effectiveOn === today ? at(now) : `${effectiveOn}T00:00:00+09:00`;
    const effectiveFrom = at(Date.parse(from));
    if (state.versions.some((version) => version.effectiveFrom === effectiveFrom)) {
      throw fieldError(
        'effectiveOn',
        '같은 날부터 적용하는 기준이 이미 있습니다. 앞으로 적용될 기준을 삭제한 뒤 다시 저장해 주세요.',
      );
    }
    const version: FakeVersion = {
      id: state.nextId,
      effectiveFrom,
      enabled,
      reason: enabled ? null : reason,
      holidaysOff: body['holidaysOff'] !== false,
      days,
      source: 'ADMIN',
      createdAt: at(now),
      createdByName: host.me.displayName,
    };
    state.nextId += 1;
    state.versions.push(version);
    state.versions.sort((a, b) => a.effectiveFrom.localeCompare(b.effectiveFrom));
    return {
      status: 201,
      body: {
        ...version,
        current: Date.parse(effectiveFrom) <= now,
        removable: Date.parse(effectiveFrom) > now,
      },
    };
  }
  const versionMatch = /^\/api\/admin\/reviews\/work-hours\/(\d+)$/.exec(path);
  if (versionMatch !== null && method === 'DELETE') {
    host.requireReauth();
    const id = Number(versionMatch[1]);
    const index = state.versions.findIndex((version) => version.id === id);
    const version = state.versions[index];
    if (version === undefined) throw notFound();
    if (version.source === 'CONFIG' || Date.parse(version.effectiveFrom) <= Date.now()) {
      throw conflict(
        '이미 적용된 근무 시간 기준은 삭제할 수 없습니다. 지난 기록의 근무 시간 외 판정이 변경되지 않게 하기 위해서입니다. 바꾸려면 새 기준을 추가해 주세요.',
      );
    }
    state.versions.splice(index, 1);
    return { status: 204, body: null };
  }
  if (path === `${base}/exemptions` && method === 'POST') {
    host.requireReauth();
    const reason = textOf(body, 'reason');
    if (reason === '') throw fieldError('reason', '사유를 입력해 주세요.');
    const account = host.accounts().find((each) => each.id === Number(body['adminId']));
    if (account === undefined) throw fieldError('adminId', '관리자 계정을 찾을 수 없습니다.');
    if (state.exemptions.some((each) => each.adminId === account.id && each.endedAt === null)) {
      throw fieldError('adminId', '이미 근무 시간 외 판정에서 제외한 계정입니다.');
    }
    const exemption: FakeExemption = {
      id: state.nextId,
      adminId: account.id,
      adminName: account.displayName,
      reason,
      startedAt: at(Date.now()),
      startedByName: host.me.displayName,
      endedAt: null,
      endedByName: null,
    };
    state.nextId += 1;
    state.exemptions.push(exemption);
    return { status: 201, body: exemption };
  }
  const endMatch = /^\/api\/admin\/reviews\/work-hours\/exemptions\/(\d+)\/end$/.exec(path);
  if (endMatch !== null && method === 'POST') {
    host.requireReauth();
    const exemption = state.exemptions.find((each) => each.id === Number(endMatch[1]));
    if (exemption === undefined) throw notFound();
    if (exemption.endedAt !== null) throw conflict('이미 다시 판정하고 있는 계정입니다.');
    exemption.endedAt = at(Date.now());
    exemption.endedByName = host.me.displayName;
    return { status: 200, body: exemption };
  }
  return null;
}
