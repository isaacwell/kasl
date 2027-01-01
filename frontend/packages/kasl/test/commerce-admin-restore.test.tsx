// @vitest-environment jsdom
import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { alertPath } from '../src/admin/review/ReviewAlerts.tsx';
import type { AdminMe } from '../src/api/types.ts';
import { createCommerceAdmin } from '../src/commerce/admin/index.ts';
import { ME, createBackend, heading, json, me, mountApp, problem } from './admin-fixtures.tsx';
import {
  COMMERCE_MENUS,
  NO_RESTORE,
  pageOf,
  restoreNotice,
  unappliedRefund,
  withdrawalRow,
} from './commerce-admin-fixtures.ts';
import { SUBSCRIPTION_MENU } from './commerce-subscription-fixtures.ts';
import { unmountAll } from './mounted.ts';

/* 백업에서 복원한 뒤의 환급 안내: 청약철회 목록의 위쪽 */

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
});

afterEach(() => {
  unmountAll();
  cleanup();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

const module = createCommerceAdmin();
const API = '/api/admin/commerce';
const NOTICE = `GET ${API}/refunds/restore`;
const RELEASE = `POST ${API}/refunds/restore/release`;
const CONFIRM = `POST ${API}/refunds/restore/unapplied/51/confirm`;
const TITLE = '백업에서 복원한 뒤의 환급 확인';
const REST = '복원한 뒤에 확인할 환급';
const REFUNDS: AdminMe['permissions'] = ['commerce-refunds:VIEW', 'commerce-refunds:UPDATE'];

const open = async (
  routes: Parameters<typeof createBackend>[0],
  permissions = REFUNDS,
  // 결제의 점검 알림이 여는 주소
  path = alertPath({ kind: 'commerce-payment', link: 'commerce-refunds', menu: null }) ?? '',
) => {
  const account = me({
    superAdmin: false,
    superAdminFeatures: [],
    permissions,
    menus: [...COMMERCE_MENUS, SUBSCRIPTION_MENU],
  });
  const backend = createBackend({
    [ME]: () => json(200, account),
    [`GET ${API}/withdrawals?page=1&size=20`]: () => json(200, pageOf([withdrawalRow()])),
    ...routes,
  });
  mountApp(backend.client, path, module);
  await heading('청약철회·환급');
  return backend;
};
const bodies = (backend: ReturnType<typeof createBackend>, key: string) =>
  backend.calls.filter((call) => call.key === key).map((call) => call.body);
const text = (element: Element | null) => (element?.textContent ?? '').replace(/\s+/g, ' ');
const region = (name: string) => screen.findByRole('region', { name });
const button = (name: string) => screen.getByRole('button', { name });
const confirmBox = () =>
  screen.getByRole<HTMLInputElement>('checkbox', { name: /처리한 환급을 모두 확인/ });
const openDialog = async () => {
  fireEvent.click(button('주문 20270202-000009의 환급 확인함'));
  return screen.findByRole('alertdialog', { name: '직접 환급한 내역을 확인함' });
};
const accept = (dialog: HTMLElement) => {
  fireEvent.click(within(dialog).getByRole('button', { name: '확인함' }));
};

describe('복원한 뒤의 환급 안내', () => {
  it('점검 알림의 링크로 열면 기록이 없을 수 있는 기간과 확인할 내용, 자동으로 확인한 결과를 표시한다', async () => {
    await open({ [NOTICE]: () => json(200, restoreNotice()) });
    const area = text(await region(TITLE));
    for (const part of [
      '백업에서 복원했거나 서버를 이전한 것으로 보입니다.',
      '서버 운영자에게 먼저 알려 주세요',
      '다시 반영한 기록 없음',
      '2건. 결제대행 업체에 다시 요청하지 않았습니다.',
      '"업체의 환급과 같은 환급으로 확인"을, 다른 환급이면 "환급 다시 요청"을',
      '서버만 이전했으면',
    ]) {
      expect(area).toContain(part);
    }
    expect(area).toMatch(/2027\. 2\. 3\..*7:30부터 2027\. 2\. 3\..*10:00까지 판매자가/);
    expect(area).not.toContain('KASL');
    expect(
      screen.getByRole('link', { name: '3건. 실패한 환급 목록에서 확인' }).getAttribute('href'),
    ).toMatch(/\/commerce-refunds\/refunds\?filter=FAILED$/);
  });

  it('서버 운영자가 복원을 마쳤으면 서버의 이전을 묻지 않고, 백업한 시각을 모르면 백업한 때부터 확인하게 한다', async () => {
    await open({
      [NOTICE]: () =>
        json(
          200,
          restoreNotice({
            source: 'REPLAY',
            lostSince: null,
            logUntil: '2027-02-02T22:30:00Z',
            stoppedRefunds: 0,
            unapplied: [],
          }),
        ),
    });
    const area = text(await region(TITLE));
    expect(area).toContain('서버 운영자가 이 사이트를 백업에서 복원했습니다');
    expect(area).toContain('백업한 때부터 2027. 2. 3.');
    expect(area).not.toContain('서버 운영자에게 먼저');
    expect(area).not.toContain('서버만 이전했으면');
    expect(screen.queryByRole('link', { name: /실패한 환급 목록/ })).toBeNull();
    expect(screen.queryByRole('table', { name: /직접 환급/ })).toBeNull();
  });

  it('확인란을 선택하지 않으면 끝내지 않고, 선택하면 표시한 시각을 함께 보내고 제목으로 초점을 옮긴다', async () => {
    const shown = restoreNotice({ stoppedRefunds: 0, unapplied: [] });
    const released = {
      ...shown,
      held: false,
      releasable: false,
      releasedAt: '2027-02-03T03:00:00Z',
      releasedBy: 'admin:1',
    };
    const backend = await open({
      [NOTICE]: () => json(200, shown),
      [RELEASE]: () => json(200, released),
    });
    await region(TITLE);
    fireEvent.click(button('환급의 확인 마치기'));
    await screen.findByText('판매자가 처리한 환급을 확인한 뒤 선택해 주세요.');
    expect(document.activeElement).toBe(confirmBox());
    expect(bodies(backend, RELEASE)).toEqual([]);

    fireEvent.click(confirmBox());
    fireEvent.click(button('환급의 확인 마치기'));
    await screen.findByText('복원한 뒤의 환급 확인을 마쳤습니다.');
    expect(bodies(backend, RELEASE)).toEqual([{ confirmed: true, detectedAt: shown.detectedAt }]);
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('heading', { name: REST }));
    });
    expect(text(await region(REST))).toContain('환급의 확인을 마친 시각');
    expect(screen.queryByRole('checkbox', { name: /환급을 모두 확인/ })).toBeNull();
  });

  it('화면을 표시한 뒤에 다시 복원했으면 끝내지 않고 최신 내용으로 다시 확인받는다', async () => {
    let detectedAt = '2027-02-03T01:00:00Z';
    await open({
      [NOTICE]: () => json(200, restoreNotice({ detectedAt })),
      [RELEASE]: () => {
        detectedAt = '2027-02-04T05:00:00Z';
        return problem(409, 'restore-hold-changed', { detail: '상태가 달라졌습니다.' });
      },
    });
    await region(TITLE);
    fireEvent.click(confirmBox());
    fireEvent.click(button('환급의 확인 마치기'));
    await screen.findByText(/상태가 달라졌습니다.*최신 내용을 다시 불러왔습니다/);
    expect(text(await region(TITLE))).toContain('2027. 2. 4.');
    expect(confirmBox().checked).toBe(false);
  });

  it('정기 결제를 제공하는 사이트이면 정기 결제 화면에서 보류를 해제하게 하고, 그 화면의 권한이 없으면 링크가 없다', async () => {
    const routes = { [NOTICE]: () => json(200, restoreNotice({ releasable: false })) };
    await open(routes, [...REFUNDS, 'commerce-subscriptions:VIEW']);
    expect(text(await region(TITLE))).toContain('자동 결제의 보류를 해제하면 함께 끝납니다');
    expect(
      screen.getByRole('link', { name: '정기 결제 화면에서 보류 확인' }).getAttribute('href'),
    ).toMatch(/\/commerce-subscriptions$/);
    expect(screen.queryByRole('button', { name: '환급의 확인 마치기' })).toBeNull();
    unmountAll();
    cleanup();
    await open(routes);
    await region(TITLE);
    expect(screen.queryByRole('link', { name: /보류 확인/ })).toBeNull();
  });

  it('수정 권한이 없으면 처리하는 버튼이 없고 누구에게 알릴지 표시한다', async () => {
    await open({ [NOTICE]: () => json(200, restoreNotice()) }, ['commerce-refunds:VIEW']);
    const area = await region(TITLE);
    expect(text(area)).toContain('청약철회와 환급을 처리하는 담당자에게 알려 주세요');
    expect(within(area).queryByRole('button')).toBeNull();
    expect(within(area).queryByRole('checkbox')).toBeNull();
  });

  it('복원한 적이 없거나 확인할 것이 없으면 표시하지 않는다', async () => {
    for (const notice of [
      NO_RESTORE,
      restoreNotice({ held: false, stoppedRefunds: 0, unapplied: [] }),
    ]) {
      await open({ [NOTICE]: () => json(200, notice) });
      await screen.findByRole('table');
      expect(screen.queryByText(/백업에서 복원|복원한 뒤에/)).toBeNull();
      unmountAll();
      cleanup();
    }
  });

  it('불러오지 못하면 다시 환급할 수 있음을 알리고 다시 확인하게 한다', async () => {
    let failed = true;
    await open({
      [NOTICE]: () => (failed ? problem(500, 'internal') : json(200, restoreNotice())),
    });
    await screen.findByText(/확인할 환급이 있는지 불러오지 못했습니다/);
    failed = false;
    fireEvent.click(button('확인할 환급 다시 불러오기'));
    await region(TITLE);
  });
});

describe('주문에 반영하지 못한 직접 환급', () => {
  it('확인을 마친 뒤에도 표시하고, 이유마다 할 일을 글로 구분하며, 확인 중인 것은 처리하지 않게 한다', async () => {
    await open({ [NOTICE]: () => json(200, restoreNotice({ held: false })) });
    await region(REST);
    const table = within(screen.getByRole('table', { name: '주문에 반영하지 못한 직접 환급' }));
    const row = (number: string) => table.getByRole('row', { name: new RegExp(number) });
    expect(text(row('000009'))).toMatch(
      /O-9-1-0123456789abcdef.*12,000원.*2027\. 2\. 2\..*구매자의 청약철회.*결제를 찾지 못함/,
    );
    expect(text(row('000010'))).toContain('이미 기록했을 수 있으므로');
    expect(text(row('000011'))).toContain('확인되면 자동으로 반영합니다');
    expect(within(row('000011')).queryByRole('button')).toBeNull();
  });

  it('대조한 것을 대화상자에서 확인한 뒤에만 본문 없이 보내고, 목록에서 삭제되면 제목으로 초점을 옮긴다', async () => {
    const backend = await open({
      [NOTICE]: () =>
        json(
          200,
          restoreNotice({ held: false, stoppedRefunds: 0, unapplied: [unappliedRefund()] }),
        ),
      [CONFIRM]: () => json(200, restoreNotice({ held: false, stoppedRefunds: 0, unapplied: [] })),
    });
    await region(REST);
    const dialog = await openDialog();
    expect(text(dialog)).toMatch(/다시 환급하지 않게 했는지 확인.*되돌릴 수 없습니다/);
    expect(text(dialog)).toContain('12,000원');
    expect(bodies(backend, CONFIRM)).toEqual([]);
    accept(dialog);
    await screen.findByText('직접 환급한 내역을 확인한 것으로 기록했습니다.');
    expect(bodies(backend, CONFIRM)).toHaveLength(1);
    expect(bodies(backend, CONFIRM)[0] ?? null).toBeNull();
    expect(screen.queryByRole('table', { name: /직접 환급/ })).toBeNull();
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('heading', { name: REST }));
    });
  });

  it('다른 관리자가 먼저 확인했으면 다시 조회하고 그 사실을 알린다', async () => {
    let rows = [unappliedRefund()];
    const backend = await open({
      [NOTICE]: () => json(200, restoreNotice({ unapplied: rows })),
      [CONFIRM]: () => {
        rows = [];
        return problem(404, 'not-found');
      },
    });
    await region(TITLE);
    accept(await openDialog());
    await screen.findByText(/이미 확인했거나 자동으로 반영한 환급입니다/);
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(screen.queryByRole('table', { name: /직접 환급/ })).toBeNull();
    expect(backend.count(NOTICE)).toBe(2);
  });
});
