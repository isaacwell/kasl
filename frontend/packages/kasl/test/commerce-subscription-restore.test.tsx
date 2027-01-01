// @vitest-environment jsdom
import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { AdminMe } from '../src/api/types.ts';
import { createCommerceAdmin } from '../src/commerce/admin/index.ts';
import { ME, createBackend, heading, json, me, mountApp, problem } from './admin-fixtures.tsx';
import { COMMERCE_MENUS, adminRefund, pageOf } from './commerce-admin-fixtures.ts';
import {
  NO_HOLD,
  SUBSCRIPTION_MENU,
  adminSubscription,
  refundCheck,
  restoreHold,
  restoreReview,
  subscriptionRow,
} from './commerce-subscription-fixtures.ts';
import { unmountAll } from './mounted.ts';

/* 백업에서 복원한 뒤의 관리자 화면: 자동 결제의 보류와 해제, 발견한 결제의 확인, 환급 여부의 확인 */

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
const API = '/api/admin/commerce/subscriptions';
const LIST = `GET ${API}?page=1&size=20`;
const HOLD = `GET ${API}/restore-hold`;
const RELEASE = `POST ${API}/restore-hold/release`;
const DETAIL = `GET ${API}/5`;
const CLEAR = `POST ${API}/5/restore-review/clear`;
const CHECK = `POST ${API}/5/refund-check`;
const ALL: AdminMe['permissions'] = [
  'commerce-orders:VIEW',
  'commerce-refunds:VIEW',
  'commerce-subscriptions:VIEW',
  'commerce-subscriptions:UPDATE',
];

const open = async (
  path: string,
  title: string,
  routes: Parameters<typeof createBackend>[0],
  permissions = ALL,
) => {
  const account = me({
    superAdmin: false,
    superAdminFeatures: [],
    permissions,
    menus: [...COMMERCE_MENUS, SUBSCRIPTION_MENU],
  });
  const backend = createBackend({
    [ME]: () => json(200, account),
    [HOLD]: () => json(200, NO_HOLD),
    [LIST]: () => json(200, pageOf([subscriptionRow()])),
    ...routes,
  });
  mountApp(backend.client, path, module);
  await heading(title);
  return backend;
};
const openList = (routes: Parameters<typeof createBackend>[0], permissions = ALL) =>
  open('/commerce-subscriptions', '정기 결제', routes, permissions);
const openDetail = (
  detail: ReturnType<typeof adminSubscription>,
  routes: Parameters<typeof createBackend>[0] = {},
  permissions = ALL,
) =>
  open(
    '/commerce-subscriptions/5',
    '정기 결제 전자책 이용권',
    { [DETAIL]: () => json(200, detail), ...routes },
    permissions,
  );
const bodies = (backend: ReturnType<typeof createBackend>, key: string) =>
  backend.calls.filter((call) => call.key === key).map((call) => call.body);
const text = (element: Element | null) => (element?.textContent ?? '').replace(/\s+/g, ' ');
const region = (name: string) => screen.findByRole('region', { name });
const button = (name: string) => screen.getByRole('button', { name });
const confirmBox = () =>
  screen.getByRole<HTMLInputElement>('checkbox', { name: /구매자가 신청한 해지를 모두 확인/ });
const ended = (change = {}) =>
  subscriptionRow({
    status: 'ENDED',
    endReason: 'SELLER',
    endedAt: '2027-02-03T01:00:00Z',
    nextChargeOn: null,
    ...change,
  });

describe('자동 결제의 보류', () => {
  it('복원이나 서버의 이전으로 보이면 서버 운영자에게 먼저 알리게 하고, 이유와 확인할 내용과 해제한 뒤의 결제를 표시한다', async () => {
    await openList({ [HOLD]: () => json(200, restoreHold()) });
    const hold = text(await region('자동 결제의 보류'));
    for (const part of [
      '백업에서 복원했거나 서버를 이전한 것으로 보입니다.',
      '해지한 구매자에게 결제하지 않도록 보류했습니다',
      '서버 운영자에게 먼저 알려 주세요',
      '다시 반영한 기록 없음',
      '실패한 결제의 재시도',
      '백업한 때부터 2027. 2. 3.',
      '서버만 이전했으면',
      '결제일이 지난 정기 결제 4건의 결제를 1시간 안에 시작합니다',
      '1건. 결제대행 업체에 다시 요청하지 않았으며',
    ]) {
      expect(hold).toContain(part);
    }
    expect(hold).not.toContain('KASL');
    expect(
      screen.getByRole('link', { name: '결제를 확인할 2건만 목록에 표시' }).getAttribute('href'),
    ).toMatch(/\/commerce-subscriptions\?filter=RESTORE_REVIEW$/);
    expect(
      screen
        .getByRole('link', { name: '환급 여부를 확인할 1건만 목록에 표시' })
        .getAttribute('href'),
    ).toMatch(/\/commerce-subscriptions\?filter=REFUND_CHECK$/);
  });

  it('결제대행 업체에서 기록에 없는 결제를 발견해 보류했으면 그 사실을 함께 알린다', async () => {
    await openList({ [HOLD]: () => json(200, restoreHold({ source: 'PROVIDER' })) });
    expect(text(await region('자동 결제의 보류'))).toMatch(
      /백업에서 복원했거나 서버를 이전한 것으로 보입니다\. .*결제대행 업체에서 확인되었습니다.*서버 운영자에게 먼저/,
    );
  });

  it('서버 운영자가 복원을 마쳤으면 다시 반영한 시각부터 복원할 때까지만 확인하게 한다', async () => {
    await openList({
      [HOLD]: () =>
        json(
          200,
          restoreHold({
            source: 'REPLAY',
            logUntil: '2027-02-02T22:30:00Z',
            waiting: 0,
            reviews: 0,
            matchedRefunds: 0,
          }),
        ),
    });
    const hold = text(await region('자동 결제의 보류'));
    expect(hold).toContain('서버 운영자가 이 사이트를 백업에서 복원했습니다');
    expect(hold).toMatch(/2027\. 2\. 3\..*7:30부터 2027\. 2\. 3\..*10:00까지 구매자가 해지를/);
    expect(hold).toContain('결제일이 지난 정기 결제가 없습니다');
    expect(hold).not.toContain('서버 운영자에게 먼저');
    expect(hold).not.toContain('서버만 이전했으면');
    expect(screen.queryByRole('link', { name: /결제를 확인할/ })).toBeNull();
  });

  it('확인란을 선택하지 않으면 해제하지 않고 이유를 알리며, 선택하면 표시한 보류의 시작을 함께 보내고 제목으로 초점을 옮긴다', async () => {
    let held = true;
    const shown = restoreHold();
    const released = restoreHold({
      held: false,
      waiting: 0,
      reviews: 0,
      refundChecks: 0,
      releasedAt: '2027-02-03T03:00:00Z',
      releasedBy: 'admin:1',
    });
    const backend = await openList({
      [HOLD]: () => json(200, held ? shown : released),
      [RELEASE]: () => {
        held = false;
        return json(200, released);
      },
    });
    await region('자동 결제의 보류');
    expect(confirmBox().checked).toBe(false);
    fireEvent.click(button('자동 결제의 보류 해제'));
    await screen.findByText('구매자가 신청한 해지를 확인한 뒤 선택해 주세요.');
    expect(document.activeElement).toBe(confirmBox());
    expect(bodies(backend, RELEASE)).toEqual([]);

    fireEvent.click(confirmBox());
    fireEvent.click(button('자동 결제의 보류 해제'));
    await screen.findByText(/자동 결제의 보류를 해제했습니다/);
    expect(bodies(backend, RELEASE)).toEqual([{ confirmed: true, detectedAt: shown.detectedAt }]);
    const title = screen.getByRole('heading', { name: '복원한 뒤에 확인할 정기 결제' });
    await waitFor(() => {
      expect(document.activeElement).toBe(title);
    });
    expect(screen.queryByRole('checkbox', { name: /해지를 모두 확인/ })).toBeNull();
    expect(text(await region('복원한 뒤에 확인할 정기 결제'))).toContain('보류를 해제한 시각');
  });

  it('화면을 표시한 뒤에 다시 보류했으면 해제하지 않고, 최신 내용을 표시해 다시 확인받는다', async () => {
    let detectedAt = '2027-02-03T01:00:00Z';
    const backend = await openList({
      [HOLD]: () => json(200, restoreHold({ detectedAt })),
      [RELEASE]: () => {
        detectedAt = '2027-02-04T05:00:00Z';
        return problem(409, 'restore-hold-changed', {
          detail: '화면을 표시한 뒤에 복원 안내의 내용이 달라졌습니다.',
        });
      },
    });
    await region('자동 결제의 보류');
    fireEvent.click(confirmBox());
    fireEvent.click(button('자동 결제의 보류 해제'));
    await screen.findByText(/복원 안내의 내용이 달라졌습니다.*최신 내용을 다시 불러왔습니다/);
    expect(text(await region('자동 결제의 보류'))).toContain('2027. 2. 4.');
    expect(confirmBox().checked).toBe(false);
    expect(bodies(backend, RELEASE)).toHaveLength(1);
  });

  it('권한이 없으면 확인란과 버튼이 없고 누구에게 알릴지 표시한다', async () => {
    await openList({ [HOLD]: () => json(200, restoreHold()) }, ['commerce-subscriptions:VIEW']);
    expect(text(await region('자동 결제의 보류'))).toContain(
      '정기 결제를 처리하는 담당자에게 알려 주세요',
    );
    expect(screen.queryByRole('checkbox', { name: /해지를 모두 확인/ })).toBeNull();
    expect(screen.queryByRole('button', { name: '자동 결제의 보류 해제' })).toBeNull();
  });

  it('보류하지 않고 확인할 것도 없으면 표시하지 않고, 해제한 뒤에 확인할 것이 남았으면 그것만 표시한다', async () => {
    await openList({});
    await screen.findByRole('table');
    expect(screen.queryByText(/자동 결제의 보류|복원한 뒤에/)).toBeNull();
    unmountAll();
    cleanup();
    await openList({
      [HOLD]: () => json(200, restoreHold({ held: false, waiting: 0, refundChecks: 0 })),
    });
    const rest = text(await region('복원한 뒤에 확인할 정기 결제'));
    expect(rest).toContain('결제를 확인할 2건만 목록에 표시');
    expect(rest).not.toContain('해제하기 전에 확인할 내용');
  });

  it('주문에 반영하지 못한 직접 환급이 있으면 환급 화면으로 안내하고, 그 화면의 권한이 없으면 글로만 표시한다', async () => {
    const routes = {
      [HOLD]: () =>
        json(200, restoreHold({ held: false, reviews: 0, refundChecks: 0, unappliedRefunds: 2 })),
    };
    await openList(routes);
    await region('복원한 뒤에 확인할 정기 결제');
    expect(
      screen.getByRole('link', { name: '2건. 청약철회·환급 화면에서 확인' }).getAttribute('href'),
    ).toMatch(/\/commerce-refunds$/);
    unmountAll();
    cleanup();
    await openList(routes, ['commerce-subscriptions:VIEW']);
    expect(text(await region('복원한 뒤에 확인할 정기 결제'))).toContain(
      '2건. 청약철회와 환급을 처리하는 담당자에게 알려 주세요.',
    );
    expect(screen.queryByRole('link', { name: /환급 화면에서 확인/ })).toBeNull();
  });

  it('보류의 상태를 불러오지 못하면 보류하고 있을 수 있음을 알리고 다시 확인하게 한다', async () => {
    let failed = true;
    await openList({
      [HOLD]: () => (failed ? problem(500, 'internal') : json(200, restoreHold())),
    });
    await screen.findByText('자동 결제를 보류하고 있는지 확인하지 못했습니다');
    failed = false;
    fireEvent.click(button('보류 상태 다시 확인'));
    await region('자동 결제의 보류');
  });
});

it('목록: 확인할 것을 글로 표시하고, 확인할 때까지 결제하지 않음을 다음 처리에 표시한다', async () => {
  await openList({
    [LIST]: () =>
      json(
        200,
        pageOf([
          subscriptionRow({ restoreReview: 'MULTIPLE' }),
          ended({ id: 6, firstOrderNumber: 'S-2', refundCheckNeeded: true }),
        ]),
      ),
  });
  const table = within(await screen.findByRole('table'));
  expect(text(table.getByRole('row', { name: /S-1/ }))).toMatch(
    /이용 중.*결제 확인 필요.*확인할 때까지 결제하지 않음/,
  );
  expect(text(table.getByRole('row', { name: /S-2/ }))).toMatch(/종료됨.*환급 여부 확인 필요/);
});

describe('결제대행 업체에서 발견한 결제의 확인', () => {
  const reviewed = (review = restoreReview(), summary = subscriptionRow()) =>
    adminSubscription({
      summary: { ...summary, restoreReview: review.reason },
      restoreReview: review,
    });
  const TITLE = '결제대행 업체에서 발견한 결제의 확인';

  it('이유와 금액과 업체의 번호를 표시하고, 환급이 남아 있으면 서버의 이유를 알린 뒤 다시 시도하게 한다', async () => {
    let refunded = false;
    const backend = await openDetail(reviewed(), {
      [CLEAR]: () =>
        refunded
          ? json(200, adminSubscription())
          : problem(409, 'restore-review-not-refunded', {
              detail: '결제대행 업체에 이 회차의 결제가 남아 있어 새로 결제할 수 없습니다.',
            }),
    });
    const section = text(await region(TITLE));
    for (const part of [
      '결제한 금액이 이 사이트의 기록과 다릅니다',
      '3회차',
      '9,900원',
      '11,000원',
      'pay-20270202-0001',
      'R-5-3-1-0123456789abcdef',
      '해지해도 자동으로 환급되지 않으므로',
    ]) {
      expect(section).toContain(part);
    }
    fireEvent.click(button('새로 결제'));
    const dialog = within(await screen.findByRole('alertdialog', { name: '새로 결제' }));
    fireEvent.click(dialog.getByRole('button', { name: '새로 결제' }));
    await dialog.findByText(/결제가 남아 있어 새로 결제할 수 없습니다/);
    refunded = true;
    await waitFor(() => {
      expect(
        dialog.getByRole('button', { name: '새로 결제' }).getAttribute('aria-disabled'),
      ).toBeNull();
    });
    fireEvent.click(dialog.getByRole('button', { name: '새로 결제' }));
    await screen.findByText(/환급한 것을 확인했습니다\. 이 회차를 1시간 안에 새로 결제합니다/);
    expect(screen.queryByRole('region', { name: TITLE })).toBeNull();
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('heading', { name: '정기 결제 처리' }));
    });
    expect(bodies(backend, CLEAR)).toHaveLength(2);
  });

  it('더 결제할 수 없는 회차이면 해지만 안내한다', async () => {
    await openDetail(
      reviewed(
        restoreReview({
          reason: 'ATTEMPTS_EXHAUSTED',
          expectedWon: null,
          payments: [],
          clearable: false,
        }),
      ),
    );
    const section = await region(TITLE);
    expect(text(section)).toContain('해지하고, 구매자에게 다시 신청하도록 안내합니다');
    expect(within(section).queryByRole('button')).toBeNull();
    expect(within(section).queryByRole('table')).toBeNull();
    expect(button('정기 결제 해지')).toBeDefined();
  });

  it('동의한 기록이 없어 금액을 계산할 수 없으면 그 이유를 표시한다', async () => {
    await openDetail(reviewed(restoreReview({ expectedWon: null })));
    expect(text(await region(TITLE))).toContain('구매자가 동의한 기록이 없음');
  });

  it('종료한 정기 결제는 새로 결제하지 않고 확인을 마친다', async () => {
    const backend = await openDetail(reviewed(restoreReview(), ended()), {
      [CLEAR]: () => json(200, adminSubscription({ summary: ended() })),
    });
    expect(screen.queryByRole('button', { name: '새로 결제' })).toBeNull();
    expect(screen.getByText(/위의 확인할 내용만 처리할 수 있습니다/)).toBeDefined();
    fireEvent.click(button('확인함'));
    const dialog = within(await screen.findByRole('alertdialog', { name: '확인함' }));
    fireEvent.click(dialog.getByRole('button', { name: '확인함' }));
    await screen.findByText(/발견한 결제의 확인을 마쳤습니다/);
    expect(bodies(backend, CLEAR)).toHaveLength(1);
  });

  it('종료한 정기 결제의 결제가 업체에 남아 있으면 환급 여부의 확인으로 이어지고, 조회하지 못하면 그대로 둔다', async () => {
    let available = false;
    await openDetail(reviewed(restoreReview(), ended()), {
      [CLEAR]: () =>
        available
          ? json(
              200,
              adminSubscription({
                summary: ended({ refundCheckNeeded: true }),
                refundCheck: refundCheck({
                  refundWon: 0,
                  foundPayments: restoreReview().payments,
                }),
              }),
            )
          : problem(409, 'restore-review-unavailable', {
              detail: '결제대행 업체에 조회하지 못해 환급 여부를 확인하지 못했습니다.',
            }),
    });
    fireEvent.click(button('확인함'));
    const dialog = within(await screen.findByRole('alertdialog', { name: '확인함' }));
    fireEvent.click(dialog.getByRole('button', { name: '확인함' }));
    await dialog.findByText(/조회하지 못해 환급 여부를 확인하지 못했습니다/);
    expect(screen.getByRole('region', { name: TITLE, hidden: true })).toBeDefined();
    available = true;
    await waitFor(() => {
      expect(
        dialog.getByRole('button', { name: '확인함' }).getAttribute('aria-disabled'),
      ).toBeNull();
    });
    fireEvent.click(dialog.getByRole('button', { name: '확인함' }));
    await screen.findByText(/업체에 결제가 남아 있습니다\. 구매자에게 환급했는지 확인/);
    expect(screen.queryByRole('region', { name: TITLE })).toBeNull();
    await region('구매자에게 환급했는지 확인');
  });

  it('해지를 예약한 정기 결제는 새로 결제한다고 안내하지 않는다', async () => {
    await openDetail(reviewed(restoreReview(), subscriptionRow({ status: 'CANCEL_SCHEDULED' })));
    await region(TITLE);
    expect(button('환급한 것을 확인')).toBeDefined();
    expect(screen.queryByRole('button', { name: '새로 결제' })).toBeNull();
  });

  it('결제에 실패한 정기 결제이면 다시 결제하는 날을 표시하지 않고, 권한이 없으면 버튼이 없다', async () => {
    await openDetail(
      reviewed(
        restoreReview(),
        subscriptionRow({
          status: 'PAYMENT_FAILED',
          chargeFailures: 2,
          nextRetryOn: '2027-02-04',
        }),
      ),
      {},
      ['commerce-subscriptions:VIEW'],
    );
    await region(TITLE);
    expect(screen.getByText(/2번 실패했습니다\. 이 화면에 함께 표시한 이유로/)).toBeDefined();
    expect(screen.queryByText(/2027\. 2\. 4\.에 다시 결제/)).toBeNull();
    expect(screen.queryByRole('button', { name: '새로 결제' })).toBeNull();
  });
});

describe('복원하면서 종료한 정기 결제의 환급 여부 확인', () => {
  const TITLE = '구매자에게 환급했는지 확인';
  const checking = (change = {}) =>
    adminSubscription({
      summary: ended({ refundCheckNeeded: refundCheck(change).checkedAt === null }),
      refundCheck: refundCheck(change),
    });
  const done = (decision: 'REQUESTED' | 'CONFIRMED') =>
    checking({
      refundWon: 0,
      checkedAt: '2027-02-03T03:00:00Z',
      checkedBy: 'admin:1',
      decision,
    });

  it('표시한 금액으로 환급을 요청하고, 금액이 달라졌으면 새 금액을 확인받는다', async () => {
    let refundWon = 6_707;
    const backend = await openDetail(checking(), {
      [DETAIL]: () => json(200, checking({ refundWon })),
      [CHECK]: () => {
        if (refundWon === 6_388) return json(200, done('REQUESTED'));
        refundWon = 6_388;
        return problem(409, 'refund-changed', { detail: '환급액이 6,388원으로 달라졌습니다.' });
      },
    });
    expect(text(await region(TITLE))).toMatch(/이미 환급했을 수 있어.*6,707원/);
    fireEvent.click(button('구매자에게 환급 요청'));
    const box = await screen.findByRole('alertdialog', { name: '구매자에게 환급 요청' });
    const send = () => within(box).getByRole('button', { name: '구매자에게 환급 요청' });
    fireEvent.click(send());
    await within(box).findByText(/6,388원으로 달라졌습니다/);
    expect(text(box)).toContain('6,388원을 환급하도록');
    await waitFor(() => {
      expect(send().getAttribute('aria-disabled')).toBeNull();
    });
    fireEvent.click(send());
    await screen.findByText(/환급을 요청했습니다/);
    expect(bodies(backend, CHECK)).toEqual([
      { decision: 'REQUESTED', refundWon: 6_707 },
      { decision: 'REQUESTED', refundWon: 6_388 },
    ]);
    const section = await region(TITLE);
    expect(text(section)).toContain('구매자에게 환급을 요청함');
    expect(within(section).queryByRole('button')).toBeNull();
  });

  it('이미 환급한 것을 확인하면 금액 없이 기록한다', async () => {
    const backend = await openDetail(checking(), {
      [CHECK]: () => json(200, done('CONFIRMED')),
    });
    await region(TITLE);
    fireEvent.click(button('이미 환급한 것을 확인함'));
    const dialog = within(await screen.findByRole('alertdialog'));
    fireEvent.click(dialog.getByRole('button', { name: '이미 환급한 것을 확인함' }));
    await screen.findByText(/환급 여부를 확인한 것으로 기록했습니다/);
    expect(bodies(backend, CHECK)).toEqual([{ decision: 'CONFIRMED' }]);
  });

  it('환급할 금액이 없으면 환급을 요청하는 버튼이 없다', async () => {
    await openDetail(checking({ refundWon: 0 }));
    const section = within(await region(TITLE));
    expect(section.getAllByRole('button').map((item) => item.textContent)).toEqual(['확인함']);
  });

  it('이 사이트에 주문이 없는 결제는 업체의 관리 화면에서 먼저 환급하게 하고, 이 사이트에서 요청하는 금액과 구분한다', async () => {
    await openDetail(checking({ foundPayments: restoreReview().payments }));
    const section = await region(TITLE);
    expect(text(section)).toMatch(
      /R-5-3-1-0123456789abcdef.*11,000원.*업체의 관리 화면에서 먼저 환급합니다.*이 사이트에서는 환급할 수 없습니다/,
    );
    expect(within(section).getByRole('table', { name: /발견한 결제/ })).toBeDefined();
    fireEvent.click(button('구매자에게 환급 요청'));
    const dialog = text(await screen.findByRole('alertdialog'));
    expect(dialog).toContain('6,707원을 환급하도록');
    expect(dialog).toContain('발견한 결제는 포함하지 않습니다');
  });
});

it('상세: 업체에 조회하지 못해 미룬 결제를 결제 거절과 구분하고, 보류하고 있으면 목록으로 안내한다', async () => {
  await openDetail(adminSubscription({ inquiryFailedAt: '2027-02-01T00:10:00Z' }), {
    [HOLD]: () => json(200, restoreHold()),
  });
  expect(screen.getByText(/업체가 결제를 거절한 것이 아닙니다/)).toBeDefined();
  expect(screen.queryByText('구매자의 대금을 결제하지 못했습니다')).toBeNull();
  const link = await screen.findByRole('link', { name: '보류의 이유와 해제 방법' });
  expect(link.getAttribute('href')).toMatch(/\/commerce-subscriptions$/);
});

it('환급 내역: 복원하기 전에 처리한 환급으로 확인한 것과, 확인하지 못해 요청하지 않은 것을 구분한다', async () => {
  await open('/commerce-refunds/refunds', '환급 내역', {
    'GET /api/admin/commerce/refunds?page=1&size=20': () =>
      json(
        200,
        pageOf([
          adminRefund({
            status: 'SUCCEEDED',
            completedAt: '2027-02-03T02:00:00Z',
            failureCategory: null,
            failureText: null,
            restoreMatchedAt: '2027-02-03T02:00:00Z',
          }),
          adminRefund({
            id: 32,
            orderNumber: 'A-4',
            failureCategory: 'FOUND_AFTER_RESTORE',
            correctedAt: '2027-02-03T03:00:00Z',
            correctedBy: 'admin:1',
            correctedAmountWon: 0,
            correctedBasis: 'REFUNDED_BEFORE_RESTORE',
            correctedReason: '이미 환급함',
          }),
        ]),
      ),
  });
  const table = within(await screen.findByRole('table'));
  expect(text(table.getByRole('row', { name: /A-3/ }))).toContain('이미 처리한 환급으로 확인해');
  const other = text(table.getByRole('row', { name: /A-4/ }));
  expect(other).toContain('이 환급을 요청하지 않았습니다');
  expect(other).toContain('백업에서 복원하기 전에 판매자가 이미 환급함');
});
