// @vitest-environment jsdom
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, onTestFinished, vi } from 'vitest';
import type { AdminMe } from '../src/api/types.ts';
import type {
  AdminWithdrawalDetail,
  AdminWithdrawalItem,
  CorrectionOptions,
  CorrectionRequest,
  CorrectionResult,
  RejectionOption,
} from '../src/commerce/admin/api.ts';
import { createCommerceAdmin } from '../src/commerce/admin/index.ts';
import { koCommerceAdmin } from '../src/commerce/admin/messages/ko.ts';
import { ME, createBackend, heading, json, me, mountApp, problem } from './admin-fixtures.tsx';
import {
  COMMERCE_MENUS,
  NO_RESTORE,
  adminOrder,
  adminPayment,
  adminRefund,
  adminWithdrawal,
  adminWithdrawalItem,
  correctionOptions,
  orderRow,
  pageOf,
  withdrawalRow,
} from './commerce-admin-fixtures.ts';
import { line, withdrawalItem } from './commerce-fixtures.ts';
import { unmountAll } from './mounted.ts';
import { chooseOption } from './select-helpers.ts';

/* 주문·결제 모듈의 관리자 화면: 화면이 보내는 요청과 입력의 검사를 본다. 키보드·초점·axe는 화면 E2E가 본다 */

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
const ORDER = 'GET /api/admin/commerce/orders/3';
const WITHDRAWAL = 'GET /api/admin/commerce/withdrawals/7';
const ACCEPT = 'POST /api/admin/commerce/withdrawals/7/accept';
const REJECT = 'POST /api/admin/commerce/withdrawals/7/reject';

const admin = (
  permissions: AdminMe['permissions'] = [
    'commerce-orders:VIEW',
    'commerce-orders:UPDATE',
    'commerce-refunds:VIEW',
    'commerce-refunds:UPDATE',
  ],
): AdminMe => me({ superAdmin: false, superAdminFeatures: [], permissions, menus: COMMERCE_MENUS });

type Routes = Parameters<typeof createBackend>[0];

const open = (path: string, title: string | RegExp, routes: Routes, account = admin()) => {
  const backend = createBackend({
    [ME]: () => json(200, account),
    'GET /api/admin/commerce/refunds/restore': () => json(200, NO_RESTORE),
    ...routes,
  });
  mountApp(backend.client, path, module);
  return heading(title).then(() => backend);
};

const button = (name: string | RegExp) => screen.getByRole('button', { name });
const input = (name: string | RegExp) =>
  screen.getByLabelText(name, { selector: 'input, textarea' });
const type = (name: string | RegExp, value: string) => {
  fireEvent.change(input(name), { target: { value } });
};
/** 입력란에 `aria-describedby`로 연결된 글 */
const describedText = (element: HTMLElement) =>
  (element.getAttribute('aria-describedby') ?? '')
    .split(' ')
    .map((id) => document.getElementById(id)?.textContent ?? '')
    .join(' ');
const bodyOf = (backend: ReturnType<typeof createBackend>, key: string) => {
  const call = backend.calls.find((item) => item.key === key);
  return call?.body;
};
const sentTo = (backend: ReturnType<typeof createBackend>, key: string) =>
  backend.calls.filter((item) => item.key === key);
/** 서버의 소스에서 종류의 값을 찾는다. 서버에 종류가 추가되었는데 화면에 이름이 없으면 테스트가 실패하게 한다 */
const serverValues = (file: string, pattern: RegExp) => {
  const source = readFileSync(
    path.resolve(
      import.meta.dirname,
      '../../../../backend/kasl-commerce/src/main/java/dev/isaacwell/kasl/commerce',
      file,
    ),
    'utf8',
  );
  const values = [...source.matchAll(pattern)].map((found) => found[1] ?? '');
  expect(values.length).toBeGreaterThan(2);
  return values;
};
const UNNAMED = '이 화면에 이름이 등록되지 않은 항목';

describe('주문', () => {
  it('상세: 판매자의 주소가 없는 계약 문서를 다시 보내면 새 문서를 작성한다고 알리고, 이전 문서를 이력으로 표시한다', async () => {
    const earlier = {
      createdAt: '2027-01-01T00:10:00Z',
      sentAt: '2027-01-01T00:11:00Z',
      deliveryFailedAt: null,
      sellerAddressIncluded: false,
      locale: 'ko',
    };
    const rewritten = {
      ...earlier,
      createdAt: '2027-01-05T00:10:00Z',
      sentAt: null,
      sellerAddressIncluded: true,
    };
    await open('/commerce-orders/3', '주문 A-3', {
      [ORDER]: () => json(200, adminOrder({ contract: earlier })),
      'POST /api/admin/commerce/orders/3/contract/resend': () =>
        json(200, adminOrder({ contract: rewritten, earlierContracts: [earlier] })),
    });
    expect(screen.getByText(/^문서에 판매자의 주소가 없습니다/)).toBeDefined();
    expect(screen.queryByText(/^다시 작성하기 전의 문서/)).toBeNull();

    fireEvent.click(button('계약 문서 다시 보내기'));
    const dialog = await screen.findByRole('alertdialog');
    expect(within(dialog).getByText(/추가한 새 문서를 작성해/)).toBeDefined();
    fireEvent.click(within(dialog).getByRole('button', { name: '계약 문서 다시 보내기' }));

    expect(await screen.findByText(/^다시 작성하기 전의 문서/)).toBeDefined();
    expect(screen.queryByText(/^문서에 판매자의 주소가 없습니다/)).toBeNull();
    expect(screen.getByText('아직 보내지 않음')).toBeDefined();
  });

  it('목록: 처리하지 못한 것을 색이 아니라 글로 표시하고, 조건을 적용해야 다시 조회한다', async () => {
    const backend = await open('/commerce-orders', '주문', {
      'GET /api/admin/commerce/orders?page=1&size=20': () =>
        json(
          200,
          pageOf([
            orderRow({ status: 'PENDING', followupFailed: true, withdrawalOpen: true }),
            orderRow({ id: 4, orderNumber: 'A-4', cancelFailed: true }),
          ]),
        ),
      'GET /api/admin/commerce/orders?page=1&size=20&filter=FOLLOWUP': () => json(200, pageOf([])),
    });
    const table = await screen.findByRole('table');
    expect(within(table).getByText('결제됨, 처리하지 못함')).toBeDefined();
    expect(within(table).getByText('주문 처리 실패')).toBeDefined();
    expect(within(table).getByText('청약철회 처리 필요')).toBeDefined();
    expect(within(table).getByText('결제 취소 실패')).toBeDefined();
    expect(within(table).getAllByText('원목 책장 외 1개')).toHaveLength(2);

    const before = backend.calls.length;
    chooseOption(screen.getByRole('combobox', { name: /조건/ }), 'FOLLOWUP');
    expect(backend.calls.length).toBe(before);
    fireEvent.click(button('적용'));
    await screen.findByText(/조건에 맞는 내역이 없습니다/);
  });

  it('상세: 결제되었지만 처리하지 못한 주문은 오류와 할 일을 알리고, 결제 취소는 이유를 받는다', async () => {
    const pending = adminOrder({
      status: 'PENDING',
      confirmedAt: null,
      followupFailure: { count: 3, failedAt: '2027-01-01T01:00:00Z', error: '재고 처리 오류' },
      actions: {
        supply: false,
        checkPayment: false,
        retry: true,
        cancelPayment: true,
        refund: false,
        resendContract: false,
      },
    });
    const backend = await open('/commerce-orders/3', '주문 A-3', {
      [ORDER]: () => json(200, pending),
      'POST /api/admin/commerce/orders/3/cancel-payment': () =>
        json(200, adminOrder({ status: 'VOID', voidCause: 'PAYMENT_CANCELLED' })),
    });
    expect(screen.getByText(/처리에 3번 실패했습니다.*재고 처리 오류/)).toBeDefined();
    expect(screen.queryByRole('button', { name: '환급 요청' })).toBeNull();

    fireEvent.click(button('결제 취소'));
    const dialog = await screen.findByRole('dialog');
    expect(
      within(dialog).getByText(/구매자에게 결제한 금액 전액\(53,000원\)을 환급/),
    ).toBeDefined();
    fireEvent.change(within(dialog).getByRole('textbox'), { target: { value: '재고 없음' } });
    fireEvent.click(within(dialog).getByRole('button', { name: '결제 취소' }));
    await waitFor(() => {
      expect(bodyOf(backend, 'POST /api/admin/commerce/orders/3/cancel-payment')).toEqual({
        reason: '재고 없음',
      });
    });
  });

  it('상세: 끝난 시각은 공급을 마친 주문과 계약이 취소된 주문을 구분해 표시한다', async () => {
    let status: 'CANCELLED' | 'COMPLETED' = 'CANCELLED';
    const routes = {
      [ORDER]: () => json(200, adminOrder({ status, completedAt: '2027-01-02T03:00:00Z' })),
    };
    await open('/commerce-orders/3', '주문 A-3', routes);
    expect(screen.getByText('계약이 취소된 시각')).toBeDefined();
    expect(screen.queryByText('공급을 마친 시각')).toBeNull();
    cleanup();
    status = 'COMPLETED';
    await open('/commerce-orders/3', '주문 A-3', routes);
    expect(screen.getByText('공급을 마친 시각')).toBeDefined();
    expect(screen.queryByText('계약이 취소된 시각')).toBeNull();
  });

  it('권한이 없으면 처리하는 버튼이 없고 이유를 알린다', async () => {
    await open(
      '/commerce-orders/3',
      '주문 A-3',
      { [ORDER]: () => json(200, adminOrder({ refunds: [adminRefund()] })) },
      admin(['commerce-orders:VIEW']),
    );
    expect(screen.getByText(/처리하는 권한이 없어/)).toBeDefined();
    for (const name of ['공급 기록', '환급 요청', '청약철회 신청 등록', '환급 다시 요청']) {
      expect(screen.queryByRole('button', { name })).toBeNull();
      expect(screen.queryByRole('link', { name })).toBeNull();
    }
  });
});

describe('환급', () => {
  const openDialog = async (name: string, routes: Routes = {}, order = adminOrder()) => {
    const backend = await open('/commerce-orders/3', '주문 A-3', {
      [ORDER]: () => json(200, order),
      ...routes,
    });
    fireEvent.click(button(name));
    return { backend, dialog: within(await screen.findByRole('dialog')) };
  };

  it('남은 금액을 넘으면 요청하지 않고, 오류를 입력란에 연결하고 초점을 옮긴다', async () => {
    const order = adminOrder({
      payments: [adminPayment({ refundedWon: 10_000, refundPendingWon: 3_000 })],
    });
    const { backend, dialog } = await openDialog('환급 요청', {}, order);
    const amount = dialog.getByLabelText(/환급할 금액/);
    expect(describedText(amount)).toContain('환급할 수 있는 남은 금액: 40,000원');
    fireEvent.change(amount, { target: { value: '40001' } });
    fireEvent.click(dialog.getByRole('button', { name: '환급 요청' }));
    await waitFor(() => {
      expect(amount.getAttribute('aria-invalid')).toBe('true');
    });
    expect(describedText(amount)).toContain('40,000원 이하로 입력해 주세요');
    expect(document.activeElement).toBe(amount);
    expect(backend.calls.some((call) => call.key.startsWith('POST'))).toBe(false);
  });

  it('[전액]은 남은 금액을 입력하고, 이유를 미리 선택하지 않는다', async () => {
    const { backend, dialog } = await openDialog('환급 요청', {
      'POST /api/admin/commerce/refunds': () => json(201, adminRefund({ status: 'REQUESTED' })),
    });
    fireEvent.click(dialog.getByRole('button', { name: /남은 금액 전액 입력/ }));
    fireEvent.click(dialog.getByRole('button', { name: '환급 요청' }));
    await dialog.findByText('환급하는 이유를 선택해 주세요.');
    chooseOption(dialog.getByRole('combobox'), 'SUPPLY_IMPOSSIBLE');
    expect(
      dialog.getByText(
        /3영업일 안에 환급하거나 환급에 필요한 조치를 해야 합니다\(전자상거래법 제15조 제2항\)/,
      ),
    ).toBeDefined();
    fireEvent.click(dialog.getByRole('button', { name: '환급 요청' }));
    await waitFor(() => {
      expect(bodyOf(backend, 'POST /api/admin/commerce/refunds')).toEqual({
        orderId: 3,
        amountWon: 53_000,
        reason: 'SUPPLY_IMPOSSIBLE',
        reasonText: null,
      });
    });
  });

  it('일부만 환급할 수 없는 결제는 전액이 아니면 입력란에 오류를 표시한다', async () => {
    const { dialog } = await openDialog(
      '환급 요청',
      {},
      adminOrder({ payments: [adminPayment({ partiallyRefundable: false })] }),
    );
    const amount = dialog.getByLabelText(/환급할 금액/);
    fireEvent.change(amount, { target: { value: '100' } });
    fireEvent.click(dialog.getByRole('button', { name: '환급 요청' }));
    await waitFor(() => {
      expect(describedText(amount)).toContain('일부만 환급하는 것을 지원하지 않습니다');
    });
  });

  it('서버가 거부한 금액의 오류는 그 입력란에 표시한다', async () => {
    const { dialog } = await openDialog('환급 요청', {
      'POST /api/admin/commerce/refunds': () =>
        problem(400, 'invalid-input', {
          errors: [{ field: 'amountWon', code: 'x', message: '환급할 수 있는 금액보다 많습니다.' }],
        }),
    });
    const amount = dialog.getByLabelText(/환급할 금액/);
    fireEvent.change(amount, { target: { value: '100' } });
    chooseOption(dialog.getByRole('combobox'), 'AGREEMENT');
    fireEvent.click(dialog.getByRole('button', { name: '환급 요청' }));
    await waitFor(() => {
      expect(describedText(amount)).toContain('환급할 수 있는 금액보다 많습니다.');
    });
  });

  it('직접 환급한 사실: 지연배상금의 뜻을 입력란에 연결하고 구분해 보낸다', async () => {
    const { backend, dialog } = await openDialog('직접 환급한 사실의 기록', {
      'POST /api/admin/commerce/refunds/manual': () =>
        json(201, adminRefund({ status: 'SUCCEEDED', origin: 'manual' })),
    });
    expect(dialog.getByText(/결제를 취소해 환급하는 것이 원칙입니다/)).toBeDefined();
    const interest = dialog.getByLabelText(/지연배상금/);
    expect(describedText(interest)).toContain(
      '환급 기한이 지났을 때 판매자가 구매자에게 지급하는 지연배상금입니다.',
    );
    fireEvent.change(dialog.getByLabelText(/환급할 금액/), { target: { value: '53000' } });
    fireEvent.change(dialog.getByLabelText(/구매자에게 환급한 날/), {
      target: { value: '2020-01-02' },
    });
    fireEvent.change(dialog.getByLabelText(/환급한 방법/), { target: { value: '계좌 이체' } });
    fireEvent.change(interest, { target: { value: '120' } });
    chooseOption(dialog.getByRole('combobox'), 'AGREEMENT');
    fireEvent.click(dialog.getByRole('button', { name: '기록 저장' }));
    await waitFor(() => {
      expect(bodyOf(backend, 'POST /api/admin/commerce/refunds/manual')).toMatchObject({
        amountWon: 53_000,
        delayInterestWon: 120,
        refundedOn: '2020-01-02',
        method: '계좌 이체',
      });
    });
  });
});

describe('서버가 정하는 종류의 이름', () => {
  it('구매자가 확인한 내용의 종류마다 이름이 있고, 모르는 종류의 식별자는 표시하지 않는다', async () => {
    const items = serverValues('internal/OrderNotices.java', /String [A-Z_]+ = "([a-z-]+)";/gu);
    expect(items).toContain('return-cost');
    const confirmation = (item: string) => ({
      item,
      messageKey: 'k',
      lineSeq: null,
      confirmedAt: '2027-01-01T00:04:00Z',
      locale: 'ko',
      textHash: 'h',
    });
    await open('/commerce-orders/3', '주문 A-3', {
      [ORDER]: () =>
        json(200, adminOrder({ confirmations: [...items, 'not-named'].map(confirmation) })),
    });
    const names = within(screen.getByRole('table', { name: '구매자가 주문할 때 확인한 내용' }))
      .getAllByRole('rowheader')
      .map((cell) => cell.textContent);
    expect(new Set(names).size).toBe(items.length + 1);
    expect(names.findIndex((name) => name.endsWith(UNNAMED))).toBe(items.length);
    expect(names.join()).not.toMatch(/[a-z]-[a-z]/);
  });

  it('환급이 실패한 이유와 처리 방법의 종류마다 이름이 있다', async () => {
    const failures = serverValues('internal/refund/RefundFailure.java', /^ {4}([A-Z_]+)\(/gmu);
    const origins = serverValues('RefundOrigin.java', /^ {4}[A-Z_]+\("([a-z-]+)"\)/gmu);
    await open('/commerce-orders/3', '주문 A-3', {
      [ORDER]: () =>
        json(
          200,
          adminOrder({
            refunds: [
              ...failures.map((failureCategory, index) =>
                adminRefund({
                  id: 100 + index,
                  failureCategory,
                  failureText: `서버의 설명 ${failureCategory}`,
                }),
              ),
              ...origins.map((origin, index) => adminRefund({ id: 200 + index, origin })),
            ],
          }),
        ),
    });
    const text = screen.getByRole('table', { name: '환급 내역' }).textContent;
    expect(text).not.toContain(UNNAMED);
    for (const failure of failures) {
      const key = `kasl.commerceAdmin.refund.failure.${failure}`;
      const name = (koCommerceAdmin as Record<string, string>)[key];
      expect(name, key).toBeDefined();
      expect(text).toContain(name);
      // 서버가 작성한 설명을 업체의 응답으로 표시하지 않는다
      expect(text.includes(`서버의 설명 ${failure}`), failure).toBe(failure === 'REJECTED');
    }
  });
});

describe('직접 환급의 카드 안내', () => {
  it.each([
    { method: 'CARD', status: 'PAID', shown: true },
    { method: null, status: 'PAID', shown: true },
    { method: null, status: 'FAILED', shown: false },
  ] as const)(
    '$status 결제의 방법이 $method이면 카드 안내의 표시는 $shown이다',
    async ({ method, status, shown }) => {
      await open('/commerce-orders/3', '주문 A-3', {
        [ORDER]: () => json(200, adminOrder({ payments: [adminPayment({ method, status })] })),
      });
      fireEvent.click(button('직접 환급한 사실의 기록'));
      const dialog = within(await screen.findByRole('dialog'));
      expect(dialog.queryByText(/결제를 취소해 환급하는 것이 원칙입니다/) !== null).toBe(shown);
    },
  );
});

describe('환급의 지연배상금', () => {
  const show = (...refunds: ReturnType<typeof adminRefund>[]) =>
    open('/commerce-orders/3', '주문 A-3', { [ORDER]: () => json(200, adminOrder({ refunds })) });

  it('끝난 환급은 확정한 금액으로, 끝나지 않은 환급은 예상 금액으로 표시하고 따로 지급하라고 알린다', async () => {
    await show(
      adminRefund({ id: 1, status: 'SUCCEEDED', retryable: false, delayInterestWon: 100 }),
      adminRefund({ id: 2, status: 'REQUESTED', retryable: false, delayInterestWon: 200 }),
      adminRefund({ id: 3, status: 'FAILED', retryable: true, delayInterestWon: 300 }),
      adminRefund({ id: 4, status: 'FAILED', retryable: false, delayInterestWon: 400 }),
    );
    for (const text of [
      '지연배상금: 100원',
      '예상 지연배상금(오늘 환급을 마치는 경우): 200원',
      '예상 지연배상금(오늘 환급을 마치는 경우): 300원',
      '지연배상금: 400원',
    ]) {
      expect(screen.getByText(text)).toBeDefined();
    }
    expect(screen.getByText(/구매자에게 따로 지급해 주세요/)).toBeDefined();
  });

  it('지연배상금이 없거나 지급한 기록이 있으면 따로 지급하라고 알리지 않고, 지급한 날과 방법을 표시한다', async () => {
    await show(
      adminRefund({ id: 1 }),
      adminRefund({
        id: 2,
        status: 'SUCCEEDED',
        origin: 'manual',
        retryable: false,
        delayInterestWon: 100,
        delayInterestPaidOn: '2027-01-09',
        delayInterestMethod: '계좌 이체',
      }),
    );
    expect(screen.getByText('지연배상금: 100원')).toBeDefined();
    expect(screen.getByText(/지연배상금을 지급한 날: 2027.*9.*방법: 계좌 이체/)).toBeDefined();
    expect(screen.queryByText(/따로 지급해 주세요/)).toBeNull();
  });

  const RECORD = '지연배상금을 지급한 사실의 기록';
  const PAY = 'POST /api/admin/commerce/refunds/31/delay-interest-payment';
  const owing = adminRefund({ status: 'SUCCEEDED', retryable: false, delayInterestWon: 1_200 });
  const openRecord = async (routes: Routes) => {
    const backend = await open('/commerce-orders/3', '주문 A-3', {
      [ORDER]: () => json(200, adminOrder({ refunds: [owing] })),
      ...routes,
    });
    expect(screen.getByText('지연배상금을 지급한 기록 없음')).toBeDefined();
    fireEvent.click(button(/ 관리$/));
    fireEvent.click(await screen.findByRole('menuitem', { name: RECORD }));
    const dialog = within(await screen.findByRole('dialog'));
    fireEvent.click(dialog.getByRole('button', { name: '입력한 내용 확인' }));
    await dialog.findByText('지연배상금을 지급한 방법을 입력해 주세요.');
    const method = dialog.getByLabelText(/지연배상금을 지급한 방법/);
    expect(describedText(method)).toContain('계좌번호와 전화번호는 입력하지 않습니다');
    fireEvent.change(dialog.getByLabelText(/지연배상금을 지급한 날/), {
      target: { value: '2020-01-02' },
    });
    fireEvent.change(method, { target: { value: '계좌 이체' } });
    fireEvent.click(dialog.getByRole('button', { name: '입력한 내용 확인' }));
    const confirm = within(await screen.findByRole('alertdialog'));
    expect(confirm.getByText(/변경하거나 삭제할 수 없습니다/)).toBeDefined();
    for (const text of ['1,200원', '계좌 이체']) expect(confirm.getByText(text)).toBeDefined();
    expect(sentTo(backend, PAY)).toHaveLength(0);
    return { backend, confirm };
  };

  it('지급한 사실은 입력한 내용을 다시 보여 준 뒤에 기록한다', async () => {
    const { backend, confirm } = await openRecord({ [PAY]: () => json(200, owing) });
    fireEvent.click(confirm.getByRole('button', { name: '기록 저장' }));
    await screen.findByText('지연배상금을 지급한 사실을 기록했습니다.');
    expect(sentTo(backend, PAY).map(({ body }) => body)).toEqual([
      { paidOn: '2020-01-02', method: '계좌 이체' },
    ]);
  });

  it('서버가 거부한 입력은 확인을 닫고 그 입력란에 표시한다', async () => {
    const { confirm } = await openRecord({
      [PAY]: () =>
        problem(400, 'invalid-input', {
          errors: [{ field: 'paidOn', code: 'x', message: '환급을 마친 날보다 앞섭니다.' }],
        }),
    });
    fireEvent.click(confirm.getByRole('button', { name: '기록 저장' }));
    await waitFor(() => {
      expect(describedText(input(/지연배상금을 지급한 날/))).toContain(
        '환급을 마친 날보다 앞섭니다.',
      );
    });
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });
});

describe('실패한 환급', () => {
  const RETRY = '환급 다시 요청';

  it('업체에서 환급한 금액이 확인되면 다시 요청하는 버튼 대신 이유와 새로 요청하라는 안내를 표시한다', async () => {
    await open('/commerce-orders/3', '주문 A-3', {
      [ORDER]: () =>
        json(
          200,
          adminOrder({
            refunds: [adminRefund({ failureCategory: 'REFUNDED_AT_PROVIDER', retryable: false })],
          }),
        ),
    });
    expect(screen.getByText(/다시 시도할 수 없습니다.*새로 요청해 주세요/)).toBeDefined();
    expect(screen.queryByRole('button', { name: / 관리$/ })).toBeNull();
    expect(button('환급 요청')).toBeDefined();
  });

  it('다시 요청할 수 있는 환급은 확인을 받은 뒤 다시 요청한다', async () => {
    const backend = await open('/commerce-orders/3', '주문 A-3', {
      [ORDER]: () => json(200, adminOrder({ refunds: [adminRefund()] })),
      'POST /api/admin/commerce/refunds/31/retry': () =>
        json(200, adminRefund({ status: 'REQUESTED' })),
    });
    expect(screen.getByText('결제대행 업체가 환급을 거절했습니다.')).toBeDefined();
    fireEvent.click(button(/ 관리$/));
    fireEvent.click(await screen.findByRole('menuitem', { name: RETRY }));
    const dialog = within(await screen.findByRole('alertdialog'));
    fireEvent.click(dialog.getByRole('button', { name: RETRY }));
    await screen.findByText(/환급을 다시 요청했습니다/);
    expect(backend.calls.map((call) => call.key)).toContain(
      'POST /api/admin/commerce/refunds/31/retry',
    );
  });

  const REPLACE = '실패한 환급을 직접 환급한 것으로 기록';
  const MANUAL = 'POST /api/admin/commerce/refunds/31/manual-replacement';
  const failed = adminRefund({ manuallyReplaceable: true, manualAmountWon: 7_000 });
  const openReplace = async () => {
    fireEvent.click(button(/ 관리$/));
    fireEvent.click(await screen.findByRole('menuitem', { name: REPLACE }));
    const dialog = within(await screen.findByRole('dialog'));
    fireEvent.change(dialog.getByLabelText(/구매자에게 환급한 날/), {
      target: { value: '2020-01-02' },
    });
    fireEvent.change(dialog.getByLabelText(/환급한 방법/), { target: { value: '계좌 이체' } });
    return dialog;
  };

  it('직접 환급한 것으로 기록할 때 금액은 입력하지 않고 서버가 정한 남은 금액을 표시하고 보낸다', async () => {
    const backend = await open('/commerce-orders/3', '주문 A-3', {
      [ORDER]: () => json(200, adminOrder({ refunds: [failed] })),
      [MANUAL]: () => json(201, adminRefund({ status: 'SUCCEEDED', origin: 'manual' })),
    });
    const dialog = await openReplace();
    expect(dialog.queryByLabelText(/환급한 금액/)).toBeNull();
    expect(dialog.getByText('판매자가 직접 환급한 금액').nextElementSibling?.textContent).toBe(
      '7,000원',
    );
    expect(dialog.getByText(/마지막으로 환급한 날로 한 번만/)).toBeDefined();
    fireEvent.click(dialog.getByRole('button', { name: '기록 저장' }));
    await screen.findByText('판매자가 구매자에게 직접 환급한 사실을 기록했습니다.');
    expect(bodyOf(backend, MANUAL)).toEqual({
      amountWon: 7_000,
      refundedOn: '2020-01-02',
      method: '계좌 이체',
      delayInterestWon: null,
    });
  });

  it('그 사이에 남은 금액이 달라졌으면 입력한 값을 두고 새 금액을 표시한다', async () => {
    let left = 7_000;
    const backend = await open('/commerce-orders/3', '주문 A-3', {
      [ORDER]: () => json(200, adminOrder({ refunds: [{ ...failed, manualAmountWon: left }] })),
      [MANUAL]: () => {
        left = 5_000;
        return problem(409, 'conflict');
      },
    });
    const dialog = await openReplace();
    fireEvent.click(dialog.getByRole('button', { name: '기록 저장' }));
    await dialog.findByText('5,000원');
    expect(dialog.getByLabelText<HTMLInputElement>(/환급한 방법/).value).toBe('계좌 이체');
    fireEvent.click(dialog.getByRole('button', { name: '기록 저장' }));
    await waitFor(() => {
      expect(sentTo(backend, MANUAL).map(({ body }) => body)).toMatchObject([
        { amountWon: 7_000 },
        { amountWon: 5_000 },
      ]);
    });
  });

  const DISMISS = 'POST /api/admin/commerce/refunds/31/dismissal';
  const END = '환급하지 않기로 하고 끝내기';

  it('환급하지 않기로 하고 끝낼 수 있는 환급은 이유를 받고, 금액과 이유를 다시 보여 준 뒤에 끝낸다', async () => {
    let refused = false;
    const backend = await open('/commerce-orders/3', '주문 A-3', {
      [ORDER]: () => json(200, adminOrder({ refunds: [{ ...failed, dismissible: true }] })),
      [DISMISS]: () => {
        if (refused) return json(200, adminRefund({ failureCategory: 'DISMISSED' }));
        refused = true;
        return problem(400, 'invalid-input', {
          errors: [{ field: 'reason', code: 'x', message: '전화번호를 입력하지 마세요.' }],
        });
      },
    });
    fireEvent.click(button(/ 관리$/));
    fireEvent.click(await screen.findByRole('menuitem', { name: END }));
    const dialog = within(await screen.findByRole('dialog'));
    expect(dialog.getByText(/법에 따라 구매자에게 돌려주어야 하는 환급은/)).toBeDefined();
    fireEvent.click(dialog.getByRole('button', { name: '입력한 내용 확인' }));
    await dialog.findByText('환급하지 않기로 한 이유를 입력해 주세요.');
    const reason = () => input(/환급하지 않기로 한 이유/);
    expect(describedText(reason())).toContain(
      '구매자의 이름, 연락처, 계좌번호는 입력하지 않습니다',
    );
    const confirm = async (value: string) => {
      fireEvent.change(reason(), { target: { value } });
      fireEvent.click(button('입력한 내용 확인'));
      const alert = within(await screen.findByRole('alertdialog'));
      for (const text of ['7,000원', value]) expect(alert.getByText(text)).toBeDefined();
      expect(alert.getByText(/되돌릴 수 없습니다/)).toBeDefined();
      fireEvent.click(alert.getByRole('button', { name: '환급하지 않고 끝내기' }));
    };
    await confirm('구매자와 합의함 010-0000-0000');
    await waitFor(() => {
      expect(describedText(reason())).toContain('전화번호를 입력하지 마세요.');
    });
    await confirm('구매자와 합의함');
    await screen.findByText(/구매자에게 환급하지 않기로 하고 끝냈습니다/);
    expect(sentTo(backend, DISMISS).map(({ body }) => body)).toEqual([
      { reason: '구매자와 합의함 010-0000-0000' },
      { reason: '구매자와 합의함' },
    ]);
  });

  it('끝낼 수 없는 환급에는 그 동작이 없고, 끝낸 환급은 때와 처리한 사람, 이유를 표시한다', async () => {
    await open('/commerce-orders/3', '주문 A-3', {
      [ORDER]: () =>
        json(
          200,
          adminOrder({
            refunds: [
              failed,
              adminRefund({
                id: 32,
                retryable: false,
                failureCategory: 'DISMISSED',
                failureText: null,
                dismissedAt: '2027-01-05T00:00:00Z',
                dismissedBy: 'admin:1',
                dismissedReason: '구매자와 합의함',
              }),
            ],
          }),
        ),
    });
    expect(screen.getByText(/환급하지 않기로 하고 끝냈습니다/)).toBeDefined();
    expect(screen.getByText(/끝낸 시각: 2027.*끝낸 사람: /)).toBeDefined();
    expect(screen.getByText('환급하지 않기로 한 이유: 구매자와 합의함')).toBeDefined();
    fireEvent.click(button(/ 관리$/));
    await screen.findByRole('menuitem', { name: REPLACE });
    expect(screen.queryByRole('menuitem', { name: END })).toBeNull();
  });

  const SAME = 'POST /api/admin/commerce/refunds/31/provider-refund-confirmation';
  const asked = {
    ...failed,
    failureCategory: 'PROVIDER_REFUND_FOUND',
    retryable: true,
    confirmableWon: 5_000,
  };

  it('업체의 환급과 같은 것일 수 있는 환급은 제외할 금액과 남는 금액을 표시하고 확인받은 뒤에 끝낸다', async () => {
    const backend = await open('/commerce-orders/3', '주문 A-3', {
      [ORDER]: () => json(200, adminOrder({ refunds: [asked] })),
      [SAME]: () => json(200, adminRefund()),
    });
    expect(screen.getByText(/같은 환급을 요청하면 구매자에게 두 번 환급되므로/)).toBeDefined();
    fireEvent.click(button(/ 관리$/));
    fireEvent.click(
      await screen.findByRole('menuitem', { name: '업체의 환급과 같은 환급으로 확인' }),
    );
    const alert = within(await screen.findByRole('alertdialog'));
    for (const text of ['7,000원', '5,000원', '2,000원'])
      expect(alert.getByText(text)).toBeDefined();
    fireEvent.click(alert.getByRole('button', { name: '같은 환급으로 확인' }));
    await screen.findByText(/같은 환급으로 확인했습니다/);
    expect(sentTo(backend, SAME)).toHaveLength(1);
  });

  it('업체의 환급과 같은 것일 수 있는 환급을 다시 요청하면 두 번 환급될 수 있음을 먼저 알린다', async () => {
    await open('/commerce-orders/3', '주문 A-3', {
      [ORDER]: () => json(200, adminOrder({ refunds: [asked] })),
    });
    fireEvent.click(button(/ 관리$/));
    fireEvent.click(await screen.findByRole('menuitem', { name: '환급 다시 요청' }));
    const alert = within(await screen.findByRole('alertdialog'));
    expect(alert.getByText(/5,000원이 이 환급과 다른 환급인지 먼저 확인/)).toBeDefined();
    expect(alert.getByText(/구매자에게 두 번 환급됩니다/)).toBeDefined();
  });

  it('업체의 환급을 기한이 빠른 환급부터 제외했고 남은 환급이 있으면 금액과 확인할 내용을 안내한다', async () => {
    const provider = (id: number, amountWon: number) =>
      adminRefund({
        id,
        amountWon,
        status: 'SUCCEEDED',
        origin: 'provider-side',
        providerMatch: 'ORDERED',
        failureCategory: null,
        failureText: null,
        retryable: false,
      });
    let refunds = [failed, provider(32, 3_000), provider(33, 2_000)];
    const routes = { [ORDER]: () => json(200, adminOrder({ refunds })) };
    await open('/commerce-orders/3', '주문 A-3', routes);
    expect(screen.getByText(/환급 5,000원을 기한이 빠른 환급부터 제외했습니다/)).toBeDefined();
    expect(screen.getByText(/구매자에게 새로 환급해 주세요/)).toBeDefined();
    cleanup();
    refunds = [provider(32, 3_000)];
    await open('/commerce-orders/3', '주문 A-3', routes);
    expect(screen.queryByText(/구매자에게 새로 환급해 주세요/)).toBeNull();
    expect(screen.getByText(/기한이 빠른 환급부터 이 금액을 제외했습니다/)).toBeDefined();
  });

  it('배송한 상품과 그 밖의 상품의 기한이 다른 환급은 대금마다 기한을 나누어 표시한다', async () => {
    const mixed = { amountWon: 10_000, goodsAmountWon: 7_000, dueOn: '2027-01-06' };
    await open('/commerce-orders/3', '주문 A-3', {
      [ORDER]: () =>
        json(
          200,
          adminOrder({
            refunds: [
              adminRefund(mixed),
              adminRefund({ ...mixed, id: 32, goodsDueOn: '2027-01-11' }),
            ],
          }),
        ),
    });
    expect(screen.getAllByText(/그 밖의 상품의 대금 3,000원: 환급 기한: 2027.*6/)).toHaveLength(2);
    expect(screen.getByText(/배송한 상품의 대금 7,000원: .*아직 돌려받은 기록 없음/)).toBeDefined();
    expect(screen.getByText(/배송한 상품의 대금 7,000원: 환급 기한: 2027.*11/)).toBeDefined();
  });

  it.each(['환급 요청', '직접 환급한 사실의 기록'])(
    '실패한 환급이 남아 있으면 "%s"에서 알리고, 환급 내역의 제목으로 초점을 옮길 수 있다',
    async (name) => {
      await open('/commerce-orders/3', '주문 A-3', {
        [ORDER]: () => json(200, adminOrder({ refunds: [failed] })),
      });
      fireEvent.click(button(name));
      const dialog = within(await screen.findByRole('dialog'));
      expect(dialog.getByText('실패한 환급이 남아 있습니다')).toBeDefined();
      fireEvent.click(dialog.getByRole('button', { name: '실패한 환급 내역으로 이동' }));
      await waitFor(() => {
        expect(document.activeElement).toBe(
          screen.getByRole('heading', { level: 2, name: '환급 내역' }),
        );
      });
      expect(screen.queryByRole('dialog')).toBeNull();
    },
  );
});

const PROCESS = '/commerce-refunds/withdrawals/7/process';
const openProcess = (withdrawal: AdminWithdrawalDetail, routes: Routes = {}) =>
  open(PROCESS, '청약철회 처리', {
    [WITHDRAWAL]: () => json(200, withdrawal),
    [ORDER]: () => json(200, adminOrder()),
    ...routes,
  });
const decided = (status: 'ACCEPTED' | 'REJECTED' = 'ACCEPTED') => {
  const body = adminWithdrawal({ summary: withdrawalRow({ status }) });
  return { [status === 'ACCEPTED' ? ACCEPT : REJECT]: () => json(200, body) };
};
const choose = (name: string | RegExp) => {
  fireEvent.click(screen.getByRole('radio', { name }));
};
const DETAIL = '주문 A-3의 청약철회';
const SUBMIT = '수락하고 환급 요청';
/** 상품 둘 가운데 하나만 신청했고 주문에 할인이 있는 청약철회 */
const discounted = () =>
  adminWithdrawal({
    lines: [line(), line({ seq: 2, name: '책상', option: null })],
    charges: [{ kind: 'DISCOUNT', label: '할인', amountWon: 10_000 }],
    paidWon: 90_000,
    refundableWon: 90_000,
  });

describe('법에 따라 돌려주어야 하는 환급의 금액 정정', () => {
  const PAGE = '/commerce-refunds/refunds/31/correction';
  const TITLE = '실패한 환급의 금액 정정';
  const OPTIONS = 'GET /api/admin/commerce/refunds/31/correction';
  const CORRECT = 'POST /api/admin/commerce/refunds/31/correction';
  const AMOUNT = /^앞으로 더 환급할 금액/;
  const REASON = /^구매자에게 알릴 정정 이유/;
  const corrected = adminRefund({ retryable: false, failureCategory: 'CORRECTED' });
  const successor = adminRefund({ id: 40, status: 'REQUESTED', amountWon: 20_000 });
  const result = (change: Partial<CorrectionResult> = {}): CorrectionResult => ({
    corrected,
    successor,
    buyerNotified: true,
    ...change,
  });
  const openPage = (
    options: Partial<CorrectionOptions> = {},
    routes: Routes = {},
    account = admin(),
  ) =>
    open(
      PAGE,
      TITLE,
      {
        [OPTIONS]: () => json(200, correctionOptions(options)),
        [ORDER]: () => json(200, adminOrder({ refunds: [adminRefund({ correctable: true })] })),
        [CORRECT]: () => json(200, result()),
        ...routes,
      },
      account,
    );
  const choose = (name: string | RegExp) => {
    fireEvent.click(screen.getByRole('radio', { name }));
  };
  const submit = () => {
    fireEvent.click(button('입력한 내용 확인'));
  };
  const confirmDialog = async () => within(await screen.findByRole('alertdialog'));

  // 처리한 뒤 주문의 환급 내역으로 이동한다. jsdom에는 scrollIntoView가 없다
  beforeEach(() => {
    HTMLElement.prototype.scrollIntoView = vi.fn();
    onTestFinished(() => {
      Reflect.deleteProperty(HTMLElement.prototype, 'scrollIntoView');
    });
  });

  it('환급 내역의 관리 메뉴는 정정할 수 있는 환급에만 동작을 표시하고, 이 화면으로 이동한다', async () => {
    await open('/commerce-orders/3', /^주문 A-3/, {
      [ORDER]: () =>
        json(200, adminOrder({ refunds: [adminRefund({ correctable: true }), corrected] })),
      [OPTIONS]: () => json(200, correctionOptions()),
    });
    const table = await screen.findByRole('table', { name: '환급 내역' });
    const menus = within(table).getAllByRole('button', { name: / 관리$/ });
    expect(menus).toHaveLength(1);
    fireEvent.click(menus[0] as HTMLElement);
    fireEvent.click(await screen.findByRole('menuitem', { name: TITLE }));
    await heading(TITLE);
    await screen.findByText('정정하기 전에 확인할 값');
  });

  it('일부 금액: 이미 환급한 금액과의 합계를 표시하고, 확인한 뒤에 남은 금액과 함께 보낸다', async () => {
    const backend = await openPage();
    expect((await screen.findAllByText('30,000원')).length).toBeGreaterThan(0);
    expect(describedText(input(AMOUNT))).toContain('정정하기 전의 환급 합계: 35,000원');
    type(AMOUNT, '20000');
    expect(describedText(input(AMOUNT))).toContain(
      '정정한 뒤의 환급 합계: 25,000원(이미 환급한 금액 5,000원 + 앞으로 더 환급할 금액 20,000원)',
    );
    choose(/잘못 입력했거나/);
    type(REASON, ' 배송비를 두 번 더했습니다. ');
    choose(/결제대행 업체에 환급을 요청/);
    submit();
    const dialog = await confirmDialog();
    expect(dialog.getByText(/되돌릴 수 없습니다/)).toBeDefined();
    expect(dialog.getByText('25,000원')).toBeDefined();
    expect(sentTo(backend, CORRECT)).toHaveLength(0);
    fireEvent.click(dialog.getByRole('button', { name: '환급 금액 정정' }));
    await screen.findByText(/환급 금액을 정정하고 결제대행 업체에 환급을 요청했습니다/);
    expect(bodyOf(backend, CORRECT)).toEqual({
      owedWon: 30_000,
      amountWon: 20_000,
      basis: 'ENTRY_MISTAKE',
      reason: '배송비를 두 번 더했습니다.',
      settlement: 'REQUEST',
      manual: null,
    });
    await heading(/^주문 A-3/);
  });

  it('누락하거나 허용하지 않는 입력은 각 입력란에 표시하고 보내지 않는다', async () => {
    const backend = await openPage();
    await screen.findByLabelText(AMOUNT);
    submit();
    await screen.findByText('금액을 입력해 주세요.');
    expect(screen.getByText('금액을 정정하는 근거를 선택해 주세요.')).toBeDefined();
    expect(screen.getByText('구매자에게 알릴 정정 이유를 입력해 주세요.')).toBeDefined();

    type(AMOUNT, '30000');
    submit();
    await screen.findByText(/남은 금액 30,000원보다 적은 금액을 입력해 주세요/);
    await screen.findByText('정정한 금액의 처리 방법을 선택해 주세요.');

    type(AMOUNT, '14999');
    choose(/잘못 입력했거나/);
    submit();
    await screen.findByText(/합계가 20,000원 이상이어야 합니다/);
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(sentTo(backend, CORRECT)).toHaveLength(0);
  });

  it('선택할 수 없는 근거는 이유와 함께 표시하고 선택되지 않는다', async () => {
    await openPage();
    const refused = await screen.findByRole<HTMLInputElement>('radio', { name: /반환 비용/ });
    expect(refused.getAttribute('aria-disabled')).toBe('true');
    expect(describedText(refused)).toContain(
      '선택할 수 없는 이유: 판매자가 반환 비용을 부담합니다.',
    );
    fireEvent.click(refused);
    expect(refused.checked).toBe(false);
  });

  it('0원: 처리 방법을 묻지 않고, 사용할 수 없는 근거를 알리며, 더 환급하지 않는 것을 확인한다', async () => {
    const backend = await openPage({}, { [CORRECT]: () => json(200, result({ successor: null })) });
    await screen.findByLabelText(AMOUNT);
    type(AMOUNT, '0');
    expect(screen.getByText(/0원을 입력하면 판매자가 구매자에게 더 환급하지 않고/)).toBeDefined();
    expect(screen.queryByRole('radiogroup', { name: /처리 방법/ })).toBeNull();
    choose(/잘못 입력했거나/);
    type(REASON, '상품을 사용했습니다.');
    submit();
    await screen.findByText('20,000원보다 적게 환급하려면 근거가 필요합니다.');
    choose(/일부를 사용하거나/);
    submit();
    const dialog = await confirmDialog();
    expect(dialog.getByText(/대금을 더 돌려주지 않습니다/)).toBeDefined();
    fireEvent.click(dialog.getByRole('button', { name: '더 환급하지 않고 끝내기' }));
    await screen.findByText(/더 환급하지 않고 이 환급을 끝냈습니다/);
    expect(bodyOf(backend, CORRECT)).toMatchObject({
      amountWon: 0,
      basis: 'PARTIAL_USE',
      settlement: null,
      manual: null,
    });
  });

  it('직접 환급: 업체가 일부 환급을 지원하지 않으면 요청을 선택할 수 없고, 환급한 내용을 함께 보낸다', async () => {
    const backend = await openPage(
      { requestSupported: false, buyerEmailKnown: false },
      {
        [CORRECT]: () =>
          json(
            200,
            result({
              successor: { ...successor, status: 'SUCCEEDED', origin: 'manual' },
              buyerNotified: false,
            }),
          ),
      },
    );
    await screen.findByText(/구매자의 이메일 주소가 없어/);
    type(AMOUNT, '20000');
    choose(/일부를 사용하거나/);
    type(REASON, '상품을 사용했습니다.');
    const request = screen.getByRole('radio', { name: /업체에 환급을 요청/ });
    expect(request.getAttribute('aria-disabled')).toBe('true');
    expect(describedText(request)).toContain('일부만 환급하는 것을 지원하지 않아');
    choose(/이미 직접 환급한 사실/);
    expect(screen.getByText(/결제를 취소해 환급하는 것이 원칙입니다/)).toBeDefined();
    submit();
    await screen.findByText('환급한 방법을 입력해 주세요.');
    type(/환급한 날/, '2026-12-30');
    type(/^환급한 방법/, '계좌 이체');
    submit();
    const dialog = await confirmDialog();
    expect(dialog.getByText('계좌 이체')).toBeDefined();
    fireEvent.click(dialog.getByRole('button', { name: '환급 금액 정정' }));
    await screen.findByText(/직접 환급한 사실을 기록했습니다.*구매자에게 직접 알려 주세요/);
    expect(bodyOf(backend, CORRECT)).toMatchObject({
      settlement: 'MANUAL',
      manual: { refundedOn: '2026-12-30', method: '계좌 이체', delayInterestWon: null },
    });
  });

  const fill = async () => {
    await screen.findByLabelText(AMOUNT);
    type(AMOUNT, '20000');
    choose(/일부를 사용하거나/);
    type(REASON, '상품을 사용했습니다.');
    choose(/업체에 환급을 요청/);
    submit();
    fireEvent.click((await confirmDialog()).getByRole('button', { name: '환급 금액 정정' }));
  };

  it('같은 결제의 다른 환급 때문에 남은 금액이 부족하면 이유와 처리 방법을 안내하고, 정정하기 전의 합계는 환급하기로 한 금액으로 표시한다', async () => {
    await openPage({ owedWon: 60_000, refundedWon: 0, beforeWon: 100_000 });
    await screen.findByText('결제에서 더 환급할 수 있는 금액이 부족합니다');
    expect(screen.getByText(/더 환급할 수 있는 금액은 60,000원입니다/)).toBeDefined();
    expect(describedText(input(AMOUNT))).toContain('정정하기 전의 환급 합계: 100,000원');
  });

  it('남은 금액이 달라져 서버가 거부하면 다시 조회해 알리고, 입력한 값을 유지한다', async () => {
    let owedWon = 30_000;
    const backend = await openPage(
      {},
      {
        [OPTIONS]: () => json(200, correctionOptions({ owedWon })),
        [CORRECT]: () => {
          if (owedWon === 25_000) return json(200, result());
          owedWon = 25_000;
          return problem(409, 'refund-correct-stale', { detail: '남은 금액이 달라졌습니다.' });
        },
      },
    );
    await fill();
    await screen.findByText('화면을 연 뒤에 남은 금액이 30,000원에서 25,000원으로 달라졌습니다.', {
      exact: false,
    });
    expect((input(AMOUNT) as HTMLInputElement).value).toMatch(/20,?000/);
    expect((input(REASON) as HTMLInputElement).value).toBe('상품을 사용했습니다.');
    const failed = await confirmDialog();
    expect(
      failed.getByText(/남은 금액이 달라졌습니다\. 최신 내용을 다시 불러왔습니다/),
    ).toBeDefined();
    fireEvent.click(failed.getByRole('button', { name: '닫기' }));
    submit();
    fireEvent.click((await confirmDialog()).getByRole('button', { name: '환급 금액 정정' }));
    await screen.findByText(/환급을 요청했습니다/);
    expect(sentTo(backend, CORRECT).map(({ body }) => (body as CorrectionRequest).owedWon)).toEqual(
      [30_000, 25_000],
    );
  });

  it('서버가 거부한 항목은 그 입력란에 표시하고, 나머지 거부는 서버의 문구를 표시한다', async () => {
    let conflict = false;
    await openPage(
      {},
      {
        [CORRECT]: () =>
          conflict
            ? problem(409, 'conflict', { detail: '이 환급은 처리하는 중입니다.' })
            : problem(400, 'validation', {
                errors: [{ field: 'reason', message: '전화번호를 입력하지 마세요.' }],
              }),
      },
    );
    await fill();
    await screen.findByText('전화번호를 입력하지 마세요.');
    await waitFor(() => {
      expect(document.activeElement).toBe(input(REASON));
    });
    conflict = true;
    type(REASON, '상품의 일부를 사용했습니다.');
    submit();
    fireEvent.click((await confirmDialog()).getByRole('button', { name: '환급 금액 정정' }));
    await screen.findByText('이 환급은 처리하는 중입니다.', { exact: false });
  });

  it('함께 끝나는 환급이 여러 건이면 화면과 확인하는 대화상자에 표시한다', async () => {
    await openPage({ closingRefundIds: [31, 32] });
    await screen.findByText('정정하면 실패한 환급 2건이 함께 끝납니다');
    expect(await screen.findByText('환급 번호 32')).toBeDefined();
    type(AMOUNT, '20000');
    choose(/일부를 사용하거나/);
    type(REASON, '상품을 사용했습니다.');
    choose(/업체에 환급을 요청/);
    submit();
    expect((await confirmDialog()).getByText(/환급 번호 32/)).toBeDefined();
  });

  it('새 환급도 실패했으면 성공으로 알리지 않는다', async () => {
    await openPage(
      {},
      { [CORRECT]: () => json(200, result({ successor: { ...successor, status: 'FAILED' } })) },
    );
    await fill();
    await screen.findByText(/정정한 금액의 환급도 실패했습니다/);
  });

  it('수정 권한이 없으면 값만 표시하고, 정정할 수 없는 환급이면 서버의 이유를 표시한다', async () => {
    await openPage({}, {}, admin(['commerce-orders:VIEW', 'commerce-refunds:VIEW']));
    await screen.findByText(/정정할 권한이 없습니다/);
    expect(screen.queryByLabelText(AMOUNT)).toBeNull();
    unmountAll();
    cleanup();
    await openPage(
      {},
      { [OPTIONS]: () => problem(409, 'conflict', { detail: '이미 정정한 환급입니다.' }) },
    );
    await screen.findByText('이미 정정한 환급입니다.');
    expect(screen.queryByLabelText(AMOUNT)).toBeNull();
  });

  it('정정한 환급은 정정하기 전과 뒤의 금액, 근거, 이유, 처리한 사람을 표시한다', async () => {
    await open('/commerce-orders/3', /^주문 A-3/, {
      [ORDER]: () =>
        json(
          200,
          adminOrder({
            refunds: [
              {
                ...corrected,
                correctedAt: '2027-01-05T00:00:00Z',
                correctedBy: 'admin:1',
                correctedAmountWon: 2_000,
                correctedBasis: 'PARTIAL_USE',
                correctedReason: '상품을 사용함',
                correctedSuccessorId: 40,
              },
              { ...successor, id: 40 },
            ],
          }),
        ),
    });
    await screen.findByText('정정하기 전의 환급 금액: 10,000원, 정정한 뒤 더 환급할 금액: 2,000원');
    expect(screen.getByText('정정한 근거: 구매자가 상품의 일부를 사용하거나 소비함')).toBeDefined();
    expect(screen.getByText('정정한 이유: 상품을 사용함')).toBeDefined();
    expect(screen.getByText(/^정정한 시각: /)).toBeDefined();
    expect(screen.getByText(/환급 금액을 정정하고 끝냈습니다/)).toBeDefined();
    fireEvent.click(
      screen.getByRole('link', {
        name: '정정한 금액의 새 환급(환급 번호 40, 2,000원)으로 이동',
      }),
    );
    await waitFor(() => {
      expect(document.activeElement?.textContent).toContain('환급 번호 40');
    });
  });
});

describe('청약철회의 수락', () => {
  it('수락과 금액을 미리 정하지 않고, 남은 금액을 넘으면 오류를 입력란에 연결한다', async () => {
    const backend = await openProcess(adminWithdrawal());
    for (const radio of screen.getAllByRole<HTMLInputElement>('radio')) {
      expect(radio.checked).toBe(false);
    }
    expect(screen.queryByLabelText(/^환급할 금액/)).toBeNull();
    fireEvent.click(button('청약철회 처리'));
    await screen.findByText('수락 또는 거절을 선택해 주세요.');
    choose('수락');
    const amount = input(/환급할 금액/);
    expect((amount as HTMLInputElement).value).toBe('');
    fireEvent.change(amount, { target: { value: '53001' } });
    fireEvent.click(button(SUBMIT));
    await waitFor(() => {
      expect(describedText(amount)).toContain('53,000원 이하로 입력해 주세요');
    });
    expect(document.activeElement).toBe(amount);
    expect(bodyOf(backend, ACCEPT)).toBeUndefined();
  });

  it('주문의 상품을 모두 수락하면서 남은 금액보다 적게 환급하면 법령을 안내하고 근거를 받는다', async () => {
    const backend = await openProcess(adminWithdrawal(), decided());
    choose('수락');
    const status = document.querySelector('[data-kasl-shortfall]');
    expect(status?.getAttribute('role')).toBe('status');
    expect(status?.textContent).toBe('');
    type(/환급할 금액/, '40000');
    expect(status?.textContent).toContain('위약금이나 손해배상을 제외할 수 없습니다');
    fireEvent.click(button(SUBMIT));
    await screen.findByText('수락한 상품의 대금보다 적게 환급하는 근거를 선택해 주세요.');
    // 근거의 조건은 선택하기 전에 읽을 수 있어야 한다
    expect(screen.getByText(/사용하거나 소비해 얻은 이익만큼/)).toBeDefined();
    choose('그 밖의 이유');
    fireEvent.click(button(SUBMIT));
    await screen.findByText(/"그 밖의 이유"를 선택했으면/);
    type(/근거의 상세 내용/, '사용한 부품 13,000원');
    fireEvent.click(button(SUBMIT));
    await heading(DETAIL);
    expect(bodyOf(backend, ACCEPT)).toEqual({
      refundWon: 40_000,
      rejections: [],
      shortfallBasis: 'OTHER',
      shortfallReason: '사용한 부품 13,000원',
    });
  });

  it('주문의 일부만 수락하고 할인을 나누어 적용한 범위이면 근거는 선택이다', async () => {
    const backend = await openProcess(discounted(), decided());
    choose('수락');
    expect(screen.getByText(/수락한 상품의 대금: 50,000원/)).toBeDefined();
    type(/환급할 금액/, '45000');
    expect(document.querySelector('[data-kasl-shortfall]')?.textContent).toContain(
      '근거를 기록하지 않아도 됩니다',
    );
    choose(/주문의 할인을 나누어 적용함/);
    fireEvent.click(button(SUBMIT));
    await heading(DETAIL);
    expect(bodyOf(backend, ACCEPT)).toMatchObject({ refundWon: 45_000, shortfallBasis: null });
  });

  it('환급할 금액이 없는 주문은 금액을 묻지 않고 환급 없이 수락한다', async () => {
    const backend = await openProcess(
      adminWithdrawal({ paidWon: 0, refundableWon: 0, charges: [] }),
      decided(),
    );
    choose('수락');
    expect(screen.getByText(/환급할 금액이 없습니다/)).toBeDefined();
    expect(screen.queryByLabelText(/^환급할 금액/)).toBeNull();
    fireEvent.click(button('환급 없이 수락'));
    await heading(DETAIL);
    expect(bodyOf(backend, ACCEPT)).toMatchObject({ refundWon: 0, shortfallBasis: null });
  });

  it('표시·계약과 다르다는 신청은 수락하는 근거를 묻고, 일반 청약철회로 수락하는 이유는 필수다', async () => {
    const backend = await openProcess(
      adminWithdrawal({ summary: withdrawalRow({ ground: 'NOT_AS_AGREED' }) }),
      decided(),
    );
    choose('수락');
    const requested = screen.getByRole<HTMLInputElement>('radio', {
      name: '구매자가 신청한 이유대로 수락',
    });
    const ordinary = screen.getByRole<HTMLInputElement>('radio', { name: '일반 청약철회로 수락' });
    expect([requested.checked, ordinary.checked]).toEqual([false, false]);
    expect(describedText(requested)).toContain('돌려보내는 비용은 판매자가 부담합니다');
    expect(describedText(ordinary)).toContain('돌려보내는 비용은 구매자가 부담합니다');
    type(/환급할 금액/, '53000');
    fireEvent.click(button(SUBMIT));
    await screen.findByText('수락하는 근거를 선택해 주세요.');
    fireEvent.click(ordinary);
    fireEvent.click(button(SUBMIT));
    await screen.findByText('일반 청약철회로 수락하는 이유를 입력해 주세요.');
    type(/일반 청약철회로 수락하는 이유/, '표시한 색과 같습니다.');
    fireEvent.click(button(SUBMIT));
    await heading(DETAIL);
    expect(bodyOf(backend, ACCEPT)).toMatchObject({
      asChangeOfMind: true,
      asChangeOfMindReason: '표시한 색과 같습니다.',
    });
  });

  it('신청한 이유대로 수락하면 판매자가 부담하는 비용의 근거를 표시하지 않고, 앞서 선택했어도 보내지 않는다', async () => {
    const backend = await openProcess(
      adminWithdrawal({ summary: withdrawalRow({ ground: 'NOT_AS_AGREED' }) }),
    );
    choose('수락');
    type(/환급할 금액/, '50000');
    choose(/반환 비용을 제외하기로/);
    choose('구매자가 신청한 이유대로 수락');
    expect(screen.queryByRole('radio', { name: /반환 비용을 제외하기로/ })).toBeNull();
    expect(screen.getByRole('radio', { name: /일부를 사용하거나/ })).toBeDefined();
    fireEvent.click(button(SUBMIT));
    await screen.findByText('수락한 상품의 대금보다 적게 환급하는 근거를 선택해 주세요.');
    expect(bodyOf(backend, ACCEPT)).toBeUndefined();
  });

  it('반환 비용을 판매자가 부담한다고 표시했으면 그 비용을 제외하는 근거가 없다', async () => {
    await openProcess(
      adminWithdrawal({ returnCost: { kind: 'SELLER', amountWon: null, method: null } }),
    );
    choose('수락');
    type(/환급할 금액/, '50000');
    expect(screen.getByRole('radio', { name: /일부를 사용하거나/ })).toBeDefined();
    expect(screen.queryByRole('radio', { name: /반환 비용을 제외하기로/ })).toBeNull();
  });

  it('환급 기한이 지났으면 지연배상금을 지급해야 하는 것을 알린다', async () => {
    await openProcess(
      adminWithdrawal({ summary: withdrawalRow({ businessDaysLeft: -2 }), delayInterestWon: 65 }),
    );
    expect(screen.getByText('2영업일 지남')).toBeDefined();
    expect(screen.getByText(/지연배상금은 65원입니다/)).toBeDefined();
  });

  describe('앞의 환급이 끝나지 않았으면', () => {
    const TITLE = '이 주문에 끝나지 않은 환급이 있어 아직 수락할 수 없습니다';

    it('미리 알 수 있을 때는 수락을 선택하면 바로 알리고, 주문의 환급 내역으로 이동하는 링크를 표시한다', async () => {
      await openProcess(adminWithdrawal({ refundPendingWon: 1_000 }));
      expect(screen.queryByText(TITLE)).toBeNull();
      choose('수락');
      expect(screen.getByText(TITLE)).toBeDefined();
      expect(screen.getByText(/접수된 상태로 유지되고 자동으로 처리되지 않습니다/)).toBeDefined();
      const link = screen.getByRole('link', { name: '환급 내역으로 이동' });
      expect(link.getAttribute('href')).toMatch(/\/commerce-orders\/3#kasl-order-refunds$/);
    });

    it('환급 내역의 주소로 열면 그 제목으로 초점이 간다', async () => {
      // jsdom에는 스크롤이 없다
      HTMLElement.prototype.scrollIntoView = vi.fn();
      onTestFinished(() => {
        Reflect.deleteProperty(HTMLElement.prototype, 'scrollIntoView');
      });
      await open('/commerce-orders/3#kasl-order-refunds', '주문 A-3', {
        [ORDER]: () => json(200, adminOrder()),
      });
      await waitFor(() => {
        expect(document.activeElement).toBe(
          screen.getByRole('heading', { level: 2, name: '환급 내역' }),
        );
      });
    });

    it('주문 메뉴의 권한이 없으면 서버가 거부한 뒤에 그 문구와 환급 목록의 링크를 표시하고, 입력한 값을 유지한다', async () => {
      const detail = '이 주문에 끝나지 않은 환급이 있어 청약철회를 수락할 수 없습니다.';
      await open(
        PROCESS,
        '청약철회 처리',
        {
          [WITHDRAWAL]: () => json(200, adminWithdrawal()),
          [ACCEPT]: () => problem(409, 'conflict', { detail }),
        },
        admin(['commerce-refunds:VIEW', 'commerce-refunds:UPDATE']),
      );
      choose('수락');
      type(/환급할 금액/, '53000');
      expect(screen.queryByRole('link', { name: '환급 내역으로 이동' })).toBeNull();
      fireEvent.click(button(SUBMIT));
      await screen.findByText(`${detail} 최신 내용을 다시 불러왔습니다`, { exact: false });
      expect((input(/환급할 금액/) as HTMLInputElement).value).toMatch(/53,?000/);
      expect(screen.getByRole('link', { name: '환급 내역으로 이동' }).getAttribute('href')).toMatch(
        /\/commerce-refunds\/refunds\?q=A-3$/,
      );
    });
  });
});

describe('청약철회의 거절', () => {
  const fillReason = (value: string) => {
    type(/^구매자에게 알릴 거절 이유/, value);
  };

  it('근거의 선택지와 선택할 수 없는 이유는 서버의 응답으로 표시하고, 이유는 필수다', async () => {
    const backend = await openProcess(adminWithdrawal(), decided('REJECTED'));
    choose('거절');
    const group = within(screen.getByRole('radiogroup', { name: /거절하는 근거/ }));
    const radios = group.getAllByRole<HTMLInputElement>('radio');
    expect(radios).toHaveLength(2);
    expect(radios.some((radio) => radio.checked)).toBe(false);
    // 근거의 조건은 선택하기 전에 읽을 수 있어야 한다
    expect(screen.getByText(/포장을 훼손한 경우에는/)).toBeDefined();
    const excluded = document.querySelector('[data-kasl-excluded-bases]');
    expect(excluded?.textContent).toContain('기간이 지남');
    expect(excluded?.textContent).toContain(
      '선택할 수 없는 이유: 아직 청약철회를 할 수 있는 기간입니다.',
    );
    // 모두 거절하면 환급을 묻지 않는다
    expect(screen.queryByLabelText(/^환급할 금액/)).toBeNull();
    fireEvent.click(button('청약철회 거절'));
    await screen.findByText('거절하는 근거를 선택해 주세요.');
    expect(screen.getByText('구매자에게 알릴 거절 이유를 입력해 주세요.')).toBeDefined();
    choose(/훼손됨/);
    fillReason('상판이 깨져 있습니다.');
    fireEvent.click(button('청약철회 거절'));
    await heading(DETAIL);
    expect(bodyOf(backend, REJECT)).toEqual({
      rejections: [
        {
          lineSeq: 1,
          quantity: null,
          basis: 'DAMAGED_BY_BUYER',
          reason: '상판이 깨져 있습니다.',
          ordinaryBasis: null,
          ordinaryReason: null,
        },
      ],
    });
  });

  it('상품마다 정하고, 일부 수량만 거절하면 나머지를 수락하는 요청 하나로 보낸다', async () => {
    const desk = adminWithdrawalItem({
      item: withdrawalItem({ lineSeq: 2, name: '책상', option: null, quantity: 3 }),
    });
    const backend = await openProcess(
      adminWithdrawal({
        items: [adminWithdrawalItem(), desk],
        lines: [line(), line({ seq: 2, name: '책상', option: null, quantity: 3 })],
        paidWon: 200_000,
        refundableWon: 200_000,
        charges: [],
      }),
      decided(),
    );
    const chooseIn = (group: RegExp, name: string | RegExp) => {
      fireEvent.click(
        within(screen.getByRole('radiogroup', { name: group })).getByRole('radio', { name }),
      );
    };
    chooseIn(/원목 책장 \(밝은 색\): 청약철회의 처리/, '수락');
    chooseIn(/책상: 청약철회의 처리/, '거절');
    const rejected = input(/책상: 거절할 수량/);
    expect((rejected as HTMLInputElement).value).toBe('3');
    fireEvent.change(rejected, { target: { value: '4' } });
    chooseIn(/책상: 거절하는 근거/, /훼손됨/);
    type(/책상: 구매자에게 알릴 거절 이유/, '다리가 부러졌습니다.');
    fireEvent.click(button(/^(수락하고 환급 요청|청약철회 거절)$/));
    await waitFor(() => {
      expect(rejected.getAttribute('aria-invalid')).toBe('true');
    });
    expect(document.activeElement).toBe(rejected);

    fireEvent.change(rejected, { target: { value: '1' } });
    expect(screen.getByText(/수락한 상품의 대금: 150,000원/)).toBeDefined();
    type(/환급할 금액/, '150000');
    fireEvent.click(button(SUBMIT));
    await heading(DETAIL);
    expect(bodyOf(backend, ACCEPT)).toEqual({
      refundWon: 150_000,
      rejections: [
        {
          lineSeq: 2,
          quantity: 1,
          basis: 'DAMAGED_BY_BUYER',
          reason: '다리가 부러졌습니다.',
          ordinaryBasis: null,
          ordinaryReason: null,
        },
      ],
      shortfallBasis: null,
      shortfallReason: null,
    });
  });

  describe('표시·계약과 다르지 않다고 거절할 때', () => {
    const option = (basis: RejectionOption['basis'], selectable = true): RejectionOption => ({
      basis,
      selectable,
      reason: selectable ? null : '일반 청약철회 기간 안입니다.',
      guide: null,
    });
    const notAsAgreed = (ordinaryRejection: AdminWithdrawalItem['ordinaryRejection']) =>
      adminWithdrawal({
        summary: withdrawalRow({ ground: 'NOT_AS_AGREED' }),
        items: [
          adminWithdrawalItem({ rejectionOptions: [option('AS_AGREED')], ordinaryRejection }),
        ],
      });
    const OPTIONS = { decided: null, options: [option('USED'), option('PERIOD_PASSED', false)] };
    const PASSED = { decided: 'PERIOD_PASSED' as const, options: [] };
    const chooseAsAgreed = () => {
      choose('거절');
      choose(/내용과 다르지 않음/);
      fillReason('표시한 색과 같습니다.');
    };
    const fillOrdinary = () => {
      choose(/일부를 소비해/);
      type(/일반 청약철회의 거절 이유/, '조립해 사용했습니다.');
    };
    const submit = () => {
      fireEvent.click(button('청약철회 거절'));
    };
    const rejection = (ordinaryBasis: string | null, ordinaryReason: string | null) => ({
      rejections: [
        {
          lineSeq: 1,
          quantity: null,
          basis: 'AS_AGREED',
          reason: '표시한 색과 같습니다.',
          ordinaryBasis,
          ordinaryReason,
        },
      ],
    });

    it('일반 청약철회도 할 수 없는 근거와 이유를 함께 받아 보낸다', async () => {
      const backend = await openProcess(notAsAgreed(OPTIONS), decided('REJECTED'));
      chooseAsAgreed();
      submit();
      await screen.findByText('일반 청약철회도 할 수 없는 근거를 선택해 주세요.');
      expect(screen.getByText('일반 청약철회도 할 수 없는 이유를 입력해 주세요.')).toBeDefined();
      expect(sentTo(backend, REJECT)).toHaveLength(0);

      fillOrdinary();
      submit();
      await heading(DETAIL);
      expect(bodyOf(backend, REJECT)).toEqual(rejection('USED', '조립해 사용했습니다.'));
    });

    it('기간이 지났으면 선택하지 않고 안내만 표시한다', async () => {
      const backend = await openProcess(notAsAgreed(PASSED), decided('REJECTED'));
      chooseAsAgreed();
      expect(screen.getByText(/기간이 지나 일반 청약철회도 할 수 없습니다/)).toBeDefined();
      submit();
      await heading(DETAIL);
      expect(bodyOf(backend, REJECT)).toEqual(rejection(null, null));
    });

    it('입력하는 동안 기간이 지나 서버가 거부하면 다시 조회해 안내로 바꾸고, 다시 제출하면 근거를 보내지 않는다', async () => {
      let passed = false;
      const detail = '일반 청약철회 기간이 지난 신청입니다.';
      const backend = await openProcess(adminWithdrawal(), {
        [WITHDRAWAL]: () => json(200, notAsAgreed(passed ? PASSED : OPTIONS)),
        [REJECT]: () => {
          passed = true;
          return problem(409, 'conflict', { detail });
        },
      });
      chooseAsAgreed();
      fillOrdinary();
      submit();
      await screen.findByText(`${detail} 최신 내용을 다시 불러왔습니다`, { exact: false });
      await screen.findByText(/기간이 지나 일반 청약철회도 할 수 없습니다/);
      expect(screen.queryByRole('radiogroup', { name: /일반 청약철회도/ })).toBeNull();
      expect((input(/^구매자에게 알릴 거절 이유/) as HTMLInputElement).value).toBe(
        '표시한 색과 같습니다.',
      );
      submit();
      await waitFor(() => {
        expect(sentTo(backend, REJECT).map(({ body }) => body)).toEqual([
          rejection('USED', '조립해 사용했습니다.'),
          rejection(null, null),
        ]);
      });
    });
  });

  it('거절할 수 있는 근거가 없는 상품은 묻지 않고 수락하는 것과 이유를 표시한다', async () => {
    const reason = '일반 청약철회 기간 안입니다.';
    await openProcess(
      adminWithdrawal({
        items: [
          adminWithdrawalItem({
            rejectionOptions: [{ basis: 'AS_AGREED', selectable: false, reason, guide: null }],
          }),
        ],
      }),
    );
    expect(screen.queryByRole('radio', { name: '거절' })).toBeNull();
    expect(screen.getByText(/거절할 수 있는 법령의 근거가 없어 수락합니다/)).toBeDefined();
    expect(screen.getByText(/일반 청약철회 기간 안입니다/)).toBeDefined();
    expect(button(SUBMIT)).toBeDefined();
  });
});

describe('청약철회 상세', () => {
  const openDetail = (withdrawal: AdminWithdrawalDetail) =>
    open('/commerce-refunds/withdrawals/7', DETAIL, {
      [WITHDRAWAL]: () => json(200, withdrawal),
      [ORDER]: () => json(200, adminOrder()),
    });

  it('처리하지 않은 신청은 처리하는 화면으로 이동하는 링크를 표시한다', async () => {
    await openDetail(adminWithdrawal());
    expect(screen.getByRole('link', { name: '청약철회 처리' }).getAttribute('href')).toMatch(
      /\/commerce-refunds\/withdrawals\/7\/process$/,
    );
  });

  it('돌려받을 물건과 그 밖의 상품이 함께 있으면 환급 기한을 나누어 표시한다', async () => {
    await openDetail(
      adminWithdrawal({ summary: withdrawalRow({ refundDueRule: 'MIXED', returnedOn: null }) }),
    );
    const due = document.querySelector('[data-kasl-withdrawal-due="MIXED"]')?.textContent;
    expect(due).toContain('2027');
    expect(due).toContain('배송한 상품: 판매자가 돌려받은 날부터 3영업일');
  });

  it('수락한 근거와 이유, 상품마다 처리한 수량과 거절한 이유, 전달하지 못한 오류를 표시한다', async () => {
    await openDetail(
      adminWithdrawal({
        summary: withdrawalRow({
          status: 'ACCEPTED',
          ground: 'NOT_AS_AGREED',
          partlyRejected: true,
          deliveryFailed: true,
        }),
        items: [
          adminWithdrawalItem({
            item: withdrawalItem({
              quantity: 3,
              acceptedQuantity: 2,
              rejectedQuantity: 1,
              rejectionBasis: 'USED',
              rejectionReason: '한 개는 조립해 사용했습니다.',
            }),
          }),
        ],
        decidedAt: '2027-01-07T00:00:00Z',
        decidedBy: 'admin:1',
        acceptedGround: 'CHANGE_OF_MIND',
        acceptedGroundReason: '표시한 색과 같습니다.',
        acceptedRefundWon: 53_000,
        deliveryError: '배송 중지 실패',
        deliveryFailedAt: '2027-01-07T00:00:00Z',
      }),
    );
    expect(screen.getByText('판매자가 수락한 근거').nextElementSibling?.textContent).toBe(
      '구매자의 단순 변심',
    );
    expect(screen.getByText('표시한 색과 같습니다.')).toBeDefined();
    const table = within(screen.getByRole('table', { name: /청약철회한 상품/ }));
    const cells = within(table.getAllByRole('row')[1] as HTMLElement)
      .getAllByRole('cell')
      .map((cell) => cell.textContent);
    expect(cells.slice(1, 4)).toEqual(['구매자가 신청한 수량3', '수락한 수량2', '거절한 수량1']);
    expect(table.getByText('한 개는 조립해 사용했습니다.')).toBeDefined();
    expect(screen.getByText(/배송 중지 실패/)).toBeDefined();
    expect(button('사이트 처리에 다시 전달')).toBeDefined();
  });
});

describe('청약철회 신청 등록', () => {
  it('주소의 주문을 선택한 상태로 열고, 구매자가 보낸 날을 받아 등록한다', async () => {
    const REGISTER = 'POST /api/admin/commerce/withdrawals';
    const backend = await open('/commerce-refunds/withdrawals/new?order=3', '청약철회 신청 등록', {
      [ORDER]: () => json(200, adminOrder()),
      [REGISTER]: () => json(201, adminWithdrawal()),
      [WITHDRAWAL]: () => json(200, adminWithdrawal()),
    });
    await screen.findByText(/A-3/);
    fireEvent.click(button('신청 등록'));
    await screen.findByText('구매자가 알린 방법을 선택해 주세요.');
    chooseOption(screen.getByRole('combobox', { name: /구매자가 알린 방법/ }), 'POST');
    const declared = input(/구매자가 청약철회를 한 날/);
    expect(describedText(declared)).toContain('구매자가 보낸 날을 입력합니다');
    fireEvent.change(declared, { target: { value: '2020-01-02' } });
    fireEvent.click(screen.getByRole('radio', { name: '구매자의 단순 변심' }));
    fireEvent.click(button('신청 등록'));
    await heading('주문 A-3의 청약철회');
    expect(bodyOf(backend, REGISTER)).toEqual({
      orderId: 3,
      channel: 'POST',
      declaredOn: '2020-01-02',
      ground: 'CHANGE_OF_MIND',
      knownOn: null,
      detail: null,
      contactName: null,
      contactEmail: null,
      items: [{ lineSeq: 1, quantity: 1 }],
    });
  });

  const REGISTER_PATH = '/commerce-refunds/withdrawals/new?order=3';

  it('아직 청약철회하지 않은 수량까지 선택할 수 있다', async () => {
    await open(REGISTER_PATH, '청약철회 신청 등록', {
      [ORDER]: () =>
        json(200, adminOrder({ lines: [line({ quantity: 3, withdrawnQuantity: 1 })] })),
    });
    const quantity = await screen.findByRole<HTMLInputElement>('textbox', {
      name: /청약철회할 수량/,
    });
    expect(quantity.value).toBe('2');
  });

  it('상품을 모두 청약철회한 주문은 등록할 수 없다고 알린다', async () => {
    await open(REGISTER_PATH, '청약철회 신청 등록', {
      [ORDER]: () => json(200, adminOrder({ lines: [line({ withdrawnQuantity: 1 })] })),
    });
    expect(await screen.findByText(/청약철회할 수 있는 상품이 남아 있지 않습니다/)).toBeDefined();
  });

  it('주문 메뉴의 권한이 없으면 필요한 권한을 알린다', async () => {
    await open(
      '/commerce-refunds/withdrawals/new',
      '청약철회 신청 등록',
      {},
      admin(['commerce-refunds:VIEW', 'commerce-refunds:UPDATE']),
    );
    expect(screen.getByText(/"주문" 메뉴의 열람 권한이 필요합니다/)).toBeDefined();
    expect(screen.queryByRole('button', { name: '신청 등록' })).toBeNull();
  });
});
