// @vitest-environment jsdom
import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { AdminMe, SettingItem } from '../src/api/types.ts';
import { alertPath } from '../src/admin/review/ReviewAlerts.tsx';
import { createCommerceAdmin } from '../src/commerce/admin/index.ts';
import { exampleRefund } from '../src/commerce/subscription/admin/RefundSettingsSection.tsx';
import { ME, createBackend, heading, json, me, mountApp, problem } from './admin-fixtures.tsx';
import { adminOrder, COMMERCE_MENUS, pageOf } from './commerce-admin-fixtures.ts';
import {
  NEXT_DAY,
  NO_HOLD,
  REFUND_SETTINGS,
  SUBSCRIPTION_MENU,
  adminSubscription,
  announced,
  pricePreview,
  subscriptionRow,
} from './commerce-subscription-fixtures.ts';
import { unmountAll } from './mounted.ts';

/* 정기 결제의 관리자 화면: 목록, 상세와 판매자의 해지, 금액 변경의 예고, 환급액 계산의 설정 */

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
const DETAIL = `GET ${API}/5`;

const admin = (
  permissions: AdminMe['permissions'] = [
    'commerce-orders:VIEW',
    'commerce-subscriptions:VIEW',
    'commerce-subscriptions:UPDATE',
  ],
): AdminMe =>
  me({
    superAdmin: false,
    superAdminFeatures: [],
    permissions,
    menus: [...COMMERCE_MENUS, SUBSCRIPTION_MENU],
  });

const open = (
  path: string,
  title: string | RegExp,
  routes: Parameters<typeof createBackend>[0],
  account = admin(),
) => {
  const backend = createBackend({
    [ME]: () => json(200, account),
    [`GET ${API}/restore-hold`]: () => json(200, NO_HOLD),
    ...routes,
  });
  mountApp(backend.client, path, module);
  return heading(title).then(() => backend);
};
const button = (name: string | RegExp) => screen.getByRole('button', { name });
const type = (name: RegExp, value: string) => {
  fireEvent.change(screen.getByRole('textbox', { name }), {
    target: { value },
  });
};
const bodies = (backend: ReturnType<typeof createBackend>, key: string) =>
  backend.calls.filter((call) => call.key === key).map((call) => call.body);
const text = (element: Element | null) => (element?.textContent ?? '').replace(/\s+/g, ' ');

it('목록: 결제 실패의 횟수와 다시 결제하는 날, 해지 예약의 종료일을 글로 표시한다', async () => {
  await open('/commerce-subscriptions', '정기 결제', {
    [`GET ${API}?page=1&size=20`]: () =>
      json(
        200,
        pageOf([
          subscriptionRow({
            status: 'PAYMENT_FAILED',
            chargeFailures: 2,
            nextRetryOn: '2027-02-04',
          }),
          subscriptionRow({ id: 6, firstOrderNumber: 'S-2', status: 'CANCEL_SCHEDULED' }),
        ]),
      ),
  });
  const table = await screen.findByRole('table');
  expect(text(within(table).getByRole('row', { name: /S-1/ }))).toMatch(
    /결제 실패.*2번 실패함.*2027\. 2\. 4\.에 다시 결제/,
  );
  expect(text(within(table).getByRole('row', { name: /S-2/ }))).toMatch(
    /해지 예약.*2027\. 1\. 31\.에 종료/,
  );
});

describe('상세', () => {
  it('판매자의 해지는 환급액을 표시하고 이유와 표시한 금액을 보낸다', async () => {
    const backend = await open('/commerce-subscriptions/5', '정기 결제 전자책 이용권', {
      [DETAIL]: () => json(200, adminSubscription()),
      [`POST ${API}/5/cancel`]: () =>
        json(
          200,
          adminSubscription({
            summary: subscriptionRow({
              status: 'ENDED',
              endReason: 'SELLER',
              endedAt: '2027-01-11T01:00:00Z',
            }),
            paymentMethod: null,
          }),
        ),
    });
    expect(text(screen.getByRole('table', { name: /금액 변경과 구매자의 동의/ }))).toContain(
      '응답하지 않음',
    );
    fireEvent.click(button('정기 결제 해지'));
    const dialog = await screen.findByRole('dialog');
    expect(text(dialog)).toContain('6,707원을 구매자가 결제한 수단으로 환급');
    expect(text(dialog)).toContain('구매자에게는 표시하지 않습니다');
    fireEvent.change(within(dialog).getByRole('textbox'), { target: { value: '상품 판매 종료' } });
    fireEvent.click(within(dialog).getByRole('button', { name: '정기 결제 해지' }));
    await screen.findByText(/구매자의 정기 결제를 해지했습니다/);
    expect(bodies(backend, `POST ${API}/5/cancel`)).toEqual([
      { reason: '상품 판매 종료', refundWon: 6_707 },
    ]);
    expect(screen.queryByRole('button', { name: '정기 결제 해지' })).toBeNull();
  });

  it('그 사이에 환급액이 달라지면 대화상자와 입력한 이유를 유지하고 새 금액으로 다시 확인받는다', async () => {
    let changed = false;
    const current = () =>
      changed ? adminSubscription({ cancellation: NEXT_DAY }) : adminSubscription();
    const backend = await open('/commerce-subscriptions/5', '정기 결제 전자책 이용권', {
      [DETAIL]: () => json(200, current()),
      [`POST ${API}/5/cancel`]: () => {
        if (changed) return json(200, current());
        changed = true;
        return problem(409, 'refund-changed', {
          detail: '정기 결제를 해지할 때의 환급액이 6,388원으로 달라졌습니다.',
          refundWon: 6_388,
        });
      },
    });
    fireEvent.click(button('정기 결제 해지'));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByRole('textbox'), { target: { value: '상품 판매 종료' } });
    fireEvent.click(within(dialog).getByRole('button', { name: '정기 결제 해지' }));
    await within(dialog).findByText(/6,388원으로 달라졌습니다/);
    expect(text(dialog)).toContain('6,388원을 구매자가 결제한 수단으로 환급');
    expect(within(dialog).getByRole<HTMLTextAreaElement>('textbox').value).toBe('상품 판매 종료');
    await waitFor(() => {
      expect(
        within(dialog)
          .getByRole('button', { name: '정기 결제 해지' })
          .getAttribute('aria-disabled'),
      ).toBeNull();
    });
    fireEvent.click(within(dialog).getByRole('button', { name: '정기 결제 해지' }));
    await waitFor(() => {
      expect(bodies(backend, `POST ${API}/5/cancel`)).toEqual([
        { reason: '상품 판매 종료', refundWon: 6_707 },
        { reason: '상품 판매 종료', refundWon: 6_388 },
      ]);
    });
  });

  it('개발 환경의 작업은 서버가 허용할 때만 표시한다', async () => {
    let developmentActions = false;
    const routes = {
      [DETAIL]: () => json(200, adminSubscription({ developmentActions })),
      [`POST ${API}/5/charge-now`]: () => json(200, adminSubscription({ developmentActions })),
    };
    await open('/commerce-subscriptions/5', '정기 결제 전자책 이용권', routes);
    expect(screen.queryByRole('button', { name: '다음 회차를 지금 결제' })).toBeNull();
    unmountAll();
    cleanup();
    developmentActions = true;
    const backend = await open('/commerce-subscriptions/5', '정기 결제 전자책 이용권', routes);
    fireEvent.click(button('다음 회차를 지금 결제'));
    await screen.findByText(/다음 회차의 결제를 요청했습니다/);
    expect(bodies(backend, `POST ${API}/5/charge-now`)).toHaveLength(1);
  });

  it('개발 환경에서 앞당길 일수를 확인해 보내고, 새 결제일을 알린다', async () => {
    const backend = await open('/commerce-subscriptions/5', '정기 결제 전자책 이용권', {
      [DETAIL]: () => json(200, adminSubscription({ developmentActions: true })),
      [`POST ${API}/5/advance-dates`]: () =>
        json(
          200,
          adminSubscription({
            developmentActions: true,
            summary: subscriptionRow({ nextChargeOn: '2026-01-27' }),
          }),
        ),
    });
    const days = screen.getByRole('textbox', { name: /^앞당길 일수/ });
    fireEvent.click(button('날짜 앞당기기'));
    expect(await screen.findByText('앞당길 일수를 입력해 주세요.')).toBeTruthy();
    expect(document.activeElement).toBe(days);
    expect(bodies(backend, `POST ${API}/5/advance-dates`)).toEqual([]);
    fireEvent.change(days, { target: { value: '5' } });
    fireEvent.click(button('날짜 앞당기기'));
    await screen.findByText(/날짜를 앞당겼습니다\. 대금을 결제하는 다음 날은 2026\. 1\. 27\./);
    expect(bodies(backend, `POST ${API}/5/advance-dates`)).toEqual([{ days: 5 }]);
  });

  it('결제 실패와 결제 수단의 폐기 실패를 알리고, 종료된 정기 결제에는 결제 수단의 이름을 표시하지 않는다', async () => {
    await open('/commerce-subscriptions/5', '정기 결제 전자책 이용권', {
      [DETAIL]: () =>
        json(
          200,
          adminSubscription({
            summary: subscriptionRow({ status: 'ENDED', endReason: 'PAYMENT_FAILED' }),
            revokeFailed: true,
          }),
        ),
    });
    expect(screen.getByText(/결제 수단의 식별값을 폐기하지 못했습니다/)).toBeDefined();
    expect(screen.queryByText('카드 1234')).toBeNull();
    expect(screen.getByText(/종료된 정기 결제라/)).toBeDefined();
  });

  it('옮긴 인상은 처음 예고한 날과 이유를 표시한다', async () => {
    const [consent] = adminSubscription().priceConsents;
    await open('/commerce-subscriptions/5', '정기 결제 전자책 이용권', {
      [DETAIL]: () =>
        json(
          200,
          adminSubscription({
            priceConsents:
              consent === undefined
                ? []
                : [{ ...consent, appliesOn: '2027-03-01', postponedFrom: '2027-02-01' }],
          }),
        ),
    });
    expect(text(screen.getByRole('table', { name: /금액 변경과 구매자의 동의/ }))).toMatch(
      /2027\. 3\. 1\..*처음 예고한 2027\. 2\. 1\.에서 옮김.*종전 금액으로 결제/,
    );
  });

  it('결제 예정일이 지나 동의를 기다리면 결제하지 않은 이유와 관리자가 할 일을 알린다', async () => {
    const [consent] = adminSubscription().priceConsents;
    await open('/commerce-subscriptions/5', '정기 결제 전자책 이용권', {
      [DETAIL]: () =>
        json(
          200,
          adminSubscription({
            summary: subscriptionRow({ nextChargeOn: null, nextChargeWon: null }),
            priceConsents: consent === undefined ? [] : [{ ...consent, introEnded: true }],
          }),
        ),
    });
    expect(screen.getByText('구매자의 동의를 기다리고 있어 결제하지 않았습니다')).toBeDefined();
    // 이메일을 발송했으면 다른 방법으로 연락하라고 하지 않는다
    expect(screen.queryByText(/구매자의 연락처를 확인하고/)).toBeNull();
    expect(screen.getByText('예정된 결제 없음')).toBeDefined();
  });

  it('동의 요청을 발송하지 못했으면 그 시각과 관리자가 할 일을 알리고, 그 변경의 행에도 표시한다', async () => {
    const [consent] = adminSubscription().priceConsents;
    await open('/commerce-subscriptions/5', '정기 결제 전자책 이용권', {
      [DETAIL]: () =>
        json(
          200,
          adminSubscription({
            priceConsents:
              consent === undefined
                ? []
                : [{ ...consent, requestFailedAt: '2027-01-03T01:00:00Z' }],
          }),
        ),
    });
    expect(screen.getByText('구매자에게 동의 요청 이메일을 발송하지 못했습니다')).toBeDefined();
    expect(screen.getByText(/첫 주문의 상세에서 구매자의 연락처를 확인하고/)).toBeDefined();
    expect(text(screen.getByRole('table', { name: /금액 변경과 구매자의 동의/ }))).toMatch(
      /응답하지 않음2027\. 1\. 3\..*에 동의 요청 이메일을 발송하지 못함/,
    );
  });

  it('권한이 없으면 해지 버튼이 없고 이유를 알린다', async () => {
    await open(
      '/commerce-subscriptions/5',
      '정기 결제 전자책 이용권',
      { [DETAIL]: () => json(200, adminSubscription({ developmentActions: true })) },
      admin(['commerce-subscriptions:VIEW']),
    );
    expect(screen.getByText(/처리하는 권한이 없어/)).toBeDefined();
    expect(screen.queryByRole('button', { name: '정기 결제 해지' })).toBeNull();
    expect(screen.queryByRole('button', { name: '다음 회차를 지금 결제' })).toBeNull();
  });
});

it('주문 상세에서 그 주문의 정기 결제로 이동할 수 있다', async () => {
  await open('/commerce-orders/3', '주문 A-3', {
    'GET /api/admin/commerce/orders/3': () =>
      json(200, adminOrder({ subscriptionId: 5, cycleNo: 1 })),
  });
  expect(screen.getByRole('link', { name: '정기 결제 상세' }).getAttribute('href')).toMatch(
    /\/commerce-subscriptions\/5$/,
  );
});

it('할 일의 링크로 열면 동의 요청을 발송하지 못한 정기 결제만 조회하고 그 조건을 표시한다', async () => {
  const path = alertPath({
    kind: 'commerce-subscription-consent-request',
    link: 'commerce-subscriptions',
    menu: 'commerce-subscriptions',
  });
  if (path === undefined) throw new Error('할 일의 링크가 없습니다');
  const FAILED = `GET ${API}?page=1&size=20&filter=CONSENT_REQUEST_FAILED`;
  const backend = await open(path, '정기 결제', {
    [FAILED]: () => json(200, pageOf([subscriptionRow()])),
  });
  await screen.findByRole('link', { name: 'S-1' });
  expect(backend.calls.filter((call) => call.key.startsWith(`GET ${API}?`))).toHaveLength(1);
  expect(screen.getByRole('main').textContent).toContain('동의 요청 발송 실패');
});

describe('금액 변경의 예고', () => {
  const LIST = `GET ${API}/price-changes?page=1&size=20`;

  it('목록에 구매자의 응답을 종류마다 건수로 표시한다', async () => {
    await open('/commerce-subscriptions/price-changes', '금액 변경의 예고', {
      [LIST]: () => json(200, pageOf([announced()])),
    });
    await screen.findByText('동의 1건, 동의하지 않음 1건, 응답하지 않음 2건, 기한 지남 0건');
  });

  it('누락한 입력란을 알리고, 결제일까지의 기간이 짧을 때의 규칙을 안내한다', async () => {
    const backend = await open(
      '/commerce-subscriptions/price-changes/new',
      '금액 변경 예고하기',
      {},
    );
    // 구매자가 동의하지 않을 때의 처리는 미리 선택하지 않는다
    for (const name of ['지금 금액으로 계속 결제', '더 결제하지 않고 종료']) {
      expect(screen.getByRole<HTMLInputElement>('radio', { name }).checked).toBe(false);
    }
    // 도움말과 법의 근거는 버튼을 눌러 펼친다
    for (const [name, text] of [
      [/^적용 시작일/, /7일이 되지 않으면, 그 회차는 종전 금액으로 결제/],
      [/관련 법령/, /인상을 취소하거나 해지하는 조건·방법과 그 효과를 구매자에게 알려야/],
    ] as const) {
      const hidden = () => screen.getByText(text).closest('[hidden]') !== null;
      expect(hidden()).toBe(true);
      fireEvent.click(screen.getByRole('button', { name }));
      expect(hidden()).toBe(false);
    }
    fireEvent.click(button('예고할 내용 확인'));
    await screen.findByText('금액을 변경할 정기 결제를 선택해 주세요.');
    expect(screen.getByText('구매자가 동의하지 않을 때의 처리를 선택해 주세요.')).toBeDefined();
    expect(screen.getByText('구매자에게 알릴 이유를 입력해 주세요.')).toBeDefined();
    expect(bodies(backend, `POST ${API}/price-changes`)).toEqual([]);
  });

  const PREVIEW = `POST ${API}/price-changes/preview`;
  const ANNOUNCE = `POST ${API}/price-changes`;
  const draft = {
    siteItemReference: 'ebook',
    newPriceWon: 12_900,
    effectiveOn: '2099-02-01',
    withoutConsent: 'END',
    reason: '도서의 추가',
  };
  /** 입력을 마치고 확인하는 대화상자를 연다 */
  const review = async (replies: Parameters<typeof open>[2]) => {
    const backend = await open(
      '/commerce-subscriptions/price-changes/new',
      '금액 변경 예고하기',
      replies,
    );
    fireEvent.click(screen.getByRole('radio', { name: '상품의 참조값으로 지정' }));
    type(/^상품의 참조값/, ' ebook ');
    type(/^변경할 금액/, '12900');
    // 날짜 입력란은 textbox 역할이 아니다
    fireEvent.change(screen.getByLabelText(/^적용 시작일/, { selector: 'input' }), {
      target: { value: '2099-02-01' },
    });
    fireEvent.click(screen.getByRole('radio', { name: '더 결제하지 않고 종료' }));
    type(/^구매자에게 알릴 이유/, '도서의 추가');
    fireEvent.click(button('예고할 내용 확인'));
    return { backend, dialog: await screen.findByRole('alertdialog') };
  };

  it('예고하기 전에 대상의 수, 변경 전후의 금액, 적용일, 이메일의 수, 응답하지 않을 때의 처리를 표시한다', async () => {
    const { backend, dialog } = await review({ [PREVIEW]: () => json(200, pricePreview()) });
    const shown = dialog.textContent;
    for (const expected of [
      '정기 결제 4건',
      '제외하는 정기 결제해지를 예약함 1건\n지금 금액이 변경할 금액과 같음 2건구매자에게',
      '동의를 요청하는 이메일 3건',
      '금액 인하를 알리는 이메일 1건',
      '구매자가 동의하지 않거나 응답하지 않을 때더 결제하지 않고 종료',
      '도서의 추가',
      '전자책 이용권 3건: 9,900원에서 12,900원으로 변경하고, 구매자마다 2099',
      '잡지 구독 1건: 15,000원에서 12,900원으로 변경하고, 2099',
      '이 가운데 1건은 구매자가 응답할 기간이 7일보다 짧아',
    ]) {
      expect(shown).toContain(expected);
    }
    expect(bodies(backend, PREVIEW)).toEqual([draft]);
    fireEvent.click(within(dialog).getByRole('button', { name: '입력한 내용 수정' }));
    await waitFor(() => {
      expect(screen.queryByRole('alertdialog')).toBeNull();
    });
    expect(screen.getByLabelText<HTMLInputElement>(/^변경할 금액/).value).toMatch(/12,?900/);
    expect(bodies(backend, ANNOUNCE)).toEqual([]);
  });

  it('금액을 내리기만 하면 동의하지 않을 때의 처리를 표시하지 않는다', async () => {
    const { dialog } = await review({
      [PREVIEW]: () =>
        json(
          200,
          pricePreview({
            consentRequired: 0,
            cancelScheduled: 0,
            sameAmount: 0,
            postponed: 0,
          }),
        ),
    });
    expect(dialog.textContent).toContain('금액 인하를 알리는 이메일 4건');
    expect(dialog.textContent).not.toMatch(/동의|제외하는|7일/);
  });

  it('확인하면 확인한 대상의 수를 함께 보내고 목록으로 이동해 대상의 수를 알린다', async () => {
    const { backend, dialog } = await review({
      [PREVIEW]: () => json(200, pricePreview()),
      [ANNOUNCE]: () => json(200, announced({ siteItemReference: 'ebook' })),
      [LIST]: () => json(200, pageOf([announced({ siteItemReference: 'ebook' })])),
    });
    fireEvent.click(within(dialog).getByRole('button', { name: '금액 변경 예고' }));
    await screen.findByText('정기 결제 4건에 금액 변경을 예고했습니다.');
    expect(bodies(backend, ANNOUNCE)).toEqual([{ ...draft, expectedTargets: 4 }]);
  });

  it('처음부터 대상이 없으면 확인하는 대화상자를 열지 않고 이유를 알린다', async () => {
    const { dialog } = await review({
      [PREVIEW]: () => problem(409, 'conflict', { detail: '금액을 변경할 정기 결제가 없습니다.' }),
    });
    expect(within(dialog).getByText('금액을 변경할 정기 결제가 없습니다.')).toBeDefined();
    expect(screen.queryByRole('heading', { name: '예고할 내용 확인' })).toBeNull();
  });

  it.each(['예고할 때', '다시 계산할 때'])(
    '확인하는 동안 대상이 모두 없어지면(%s) 예고하지 않고 이유를 알리며 입력한 값을 유지한다',
    async (when) => {
      const noTarget = () =>
        problem(409, 'conflict', { detail: '금액을 변경할 정기 결제가 없습니다.' });
      let previews = 0;
      const { backend, dialog } = await review({
        [PREVIEW]: () => (previews++ === 0 ? json(200, pricePreview()) : noTarget()),
        [ANNOUNCE]: () =>
          when === '예고할 때' ? noTarget() : problem(409, 'price-change-targets-changed'),
      });
      fireEvent.click(within(dialog).getByRole('button', { name: '금액 변경 예고' }));
      await screen.findByText('금액을 변경할 정기 결제가 없습니다.');
      expect(screen.queryByRole('heading', { name: '예고할 내용 확인' })).toBeNull();
      expect(document.querySelector<HTMLTextAreaElement>('main textarea')?.value).toBe(
        '도서의 추가',
      );
      expect(bodies(backend, ANNOUNCE)).toHaveLength(1);
      expect(previews).toBe(when === '예고할 때' ? 1 : 2);
    },
  );

  it('확인하는 동안 대상이 달라지면 예고하지 않고 다시 계산한 내용을 확인받는다', async () => {
    let targets = 4;
    const { backend, dialog } = await review({
      [PREVIEW]: () => json(200, pricePreview({ targets })),
      [ANNOUNCE]: () => {
        if (targets === 5) return json(200, announced({ targets }));
        targets = 5;
        return problem(409, 'price-change-targets-changed');
      },
      [LIST]: () => json(200, pageOf([])),
    });
    const confirm = () => within(dialog).getByRole('button', { name: '금액 변경 예고' });
    fireEvent.click(confirm());
    await waitFor(() => {
      expect(within(dialog).getByRole('alert').textContent).toContain(
        '새 대상은 정기 결제 5건입니다',
      );
    });
    fireEvent.click(confirm());
    await screen.findByText('정기 결제 5건에 금액 변경을 예고했습니다.');
    expect(
      bodies(backend, ANNOUNCE).map(
        (body) => (body as { expectedTargets: number }).expectedTargets,
      ),
    ).toEqual([4, 5]);
  });
});

describe('환급액 계산의 설정', () => {
  it('견본: 두 선택의 결과가 서버의 계산과 같다', () => {
    // 9,900 × 20 ÷ 31 = 6,387.09…, 9,900 × 21 ÷ 31 = 6,706.45…
    expect(exampleRefund('USED', 'UP')).toEqual({ usedDays: 11, refundWon: 6_388 });
    expect(exampleRefund('USED', 'DOWN')).toEqual({ usedDays: 11, refundWon: 6_387 });
    expect(exampleRefund('UNUSED', 'UP')).toEqual({ usedDays: 10, refundWon: 6_707 });
    expect(exampleRefund('UNUSED', 'DOWN')).toEqual({ usedDays: 10, refundWon: 6_706 });
  });

  it('미리 선택하지 않고, 선택하면 견본의 환급액을 표시하며, 두 설정을 같은 이유로 저장한다', async () => {
    let items: SettingItem[] = REFUND_SETTINGS;
    const save = (index: number, value: string) => () => {
      items = items.map((item, at) =>
        at === index
          ? {
              ...item,
              values: item.values.map((cell) => ({ ...cell, value, stored: true, version: 1 })),
            }
          : item,
      );
      return json(200, items[index]);
    };
    const [day, rounding] = REFUND_SETTINGS.map((item) => `PUT /api/admin/settings/${item.key}`);
    const backend = await open(
      '/site-settings',
      '사이트 설정',
      {
        'GET /api/admin/settings': () => json(200, items),
        'GET /api/admin/settings/ai-crawlers/status': () => json(200, {}),
        [day ?? '']: save(0, 'UNUSED'),
        [rounding ?? '']: save(1, 'UP'),
      },
      me({ menus: [...COMMERCE_MENUS, SUBSCRIPTION_MENU] }),
    );
    const section = within(
      await screen.findByRole('region', { name: '정기 결제를 바로 해지할 때의 환급액' }),
    );
    const radios = section.getAllByRole<HTMLInputElement>('radio');
    expect(radios.map((radio) => radio.checked)).toEqual([false, false, false, false]);
    expect(section.getAllByRole('row')).toHaveLength(5);

    fireEvent.click(section.getByRole('button', { name: /저장/ }));
    expect(section.getAllByText('하나를 선택해 주세요.')).toHaveLength(2);

    fireEvent.click(section.getByRole('radio', { name: '이용하지 않은 날로 계산' }));
    fireEvent.click(section.getByRole('radio', { name: '올림' }));
    expect(section.getByText('지금 선택한 방법: 구매자의 환급액은 6,707원입니다.')).toBeDefined();
    fireEvent.change(section.getByRole('textbox'), { target: { value: '약관의 기준' } });
    fireEvent.click(section.getByRole('button', { name: /저장/ }));
    await section.findByText(/환급액의 계산 방법을 저장했습니다/);
    expect(bodies(backend, day ?? '')).toEqual([
      { value: 'UNUSED', reason: '약관의 기준', version: 0 },
    ]);
    expect(bodies(backend, rounding ?? '')).toEqual([
      { value: 'UP', reason: '약관의 기준', version: 0 },
    ]);
  });
});
