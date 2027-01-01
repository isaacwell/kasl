import type {
  CancellationOption,
  CancellationPage,
  MyPriceChange,
  MySubscriptionDetail,
  MySubscriptionSummary,
  RefundCalculation,
} from '../src/commerce/subscription/api.ts';
import type {
  AdminPriceChange,
  AdminSubscriptionDetail,
  AdminSubscriptionSummary,
  PriceChangePreview,
  RestoreHold,
} from '../src/commerce/subscription/admin/api.ts';
import type { OrderRecurring } from '../src/commerce/api.ts';
import type { SettingItem } from '../src/api/types.ts';

/* 정기 결제 화면의 단위 테스트와 화면 E2E가 함께 사용하는 응답: 1월 1일에 9,900원을 결제하고 1월 11일에 확인하는 정기 결제 */

export const recurring = (change: Partial<OrderRecurring> = {}): OrderRecurring => ({
  regularPriceWon: 9_900,
  cycleUnit: 'MONTH',
  cycleCount: 1,
  introCycles: 0,
  withoutConsent: 'KEEP_PRICE',
  nextChargeOn: '2027-02-01',
  regularChargeOn: null,
  cancellationChoices: ['PERIOD_END', 'IMMEDIATE_REFUND'],
  ...change,
});

export const subscriptionSummary = (
  change: Partial<MySubscriptionSummary> = {},
): MySubscriptionSummary => ({
  id: 5,
  name: '전자책 이용권',
  status: 'ACTIVE',
  amountWon: 9_900,
  cycleUnit: 'MONTH',
  cycleCount: 1,
  currentPeriodStart: '2027-01-01',
  currentPeriodEnd: '2027-01-31',
  nextChargeOn: '2027-02-01',
  nextChargeWon: 9_900,
  consentRequested: false,
  endedAt: null,
  endReason: null,
  ...change,
});

export const priceChange = (change: Partial<MyPriceChange> = {}): MyPriceChange => ({
  id: 9,
  introEnded: false,
  currentPriceWon: 9_900,
  newPriceWon: 12_900,
  appliesOn: '2027-02-01',
  answerFrom: '2027-01-02',
  respondBy: '2027-01-31',
  answerable: true,
  status: 'PENDING',
  withoutConsent: 'KEEP_PRICE',
  text: '2027년 2월 1일에 결제하는 회차부터 9,900원을 12,900원으로 변경하는 데 동의합니다.\n판매자가 알린 이유: 이용할 수 있는 도서의 추가',
  textHash: 'p1',
  paymentMethod: '카드 1234',
  paymentMethodRequired: false,
  ...change,
});

export const subscription = (change: Partial<MySubscriptionDetail> = {}): MySubscriptionDetail => ({
  summary: subscriptionSummary(),
  paymentMethod: '카드 1234',
  paymentMethodFailure: null,
  nextRetryOn: null,
  cancelChoice: null,
  cancelRequestedAt: null,
  priceChange: null,
  cycles: [
    {
      cycleNo: 1,
      orderNumber: 'S-1',
      amountWon: 9_900,
      status: 'CONFIRMED',
      paidAt: '2027-01-01T00:10:00Z',
    },
  ],
  ...change,
});

export const calculation = (change: Partial<RefundCalculation> = {}): RefundCalculation => ({
  paidWon: 9_900,
  periodDays: 31,
  usedDays: 10,
  cancelDayUsed: false,
  refundedWon: 0,
  roundedUp: true,
  ...change,
});

export const AT_PERIOD_END: CancellationOption = {
  choice: 'PERIOD_END',
  endsOn: '2027-01-31',
  refundWon: 0,
  calculation: null,
};

export const immediately = (change: Partial<CancellationOption> = {}): CancellationOption => ({
  choice: 'IMMEDIATE_REFUND',
  endsOn: '2027-01-11',
  refundWon: 6_707,
  calculation: calculation(),
  ...change,
});

export const cancellation = (change: Partial<CancellationPage> = {}): CancellationPage => ({
  subscriptionId: 5,
  settingsDecided: true,
  options: [AT_PERIOD_END, immediately()],
  ...change,
});

/** 자정이 지난 뒤의 해지 화면: 이용한 날이 하루 늘고 환급액이 줄었다 */
export const NEXT_DAY = cancellation({
  options: [
    AT_PERIOD_END,
    immediately({
      endsOn: '2027-01-12',
      refundWon: 6_388,
      calculation: calculation({ usedDays: 11 }),
    }),
  ],
});

export const REFUND_CHANGED = {
  status: 409,
  body: {
    status: 409,
    code: 'refund-changed',
    detail: '정기 결제를 해지할 때의 환급액이 6,388원으로 달라졌습니다.',
    refundWon: 6_388,
  },
};

export const SUBSCRIPTION_MENU = {
  key: 'commerce-subscriptions',
  label: '정기 결제',
  group: 'ENGAGEMENT' as const,
  zone: 'CORE' as const,
  order: 340,
  personalData: true,
  actions: ['VIEW' as const, 'UPDATE' as const],
};

export const subscriptionRow = (
  change: Partial<AdminSubscriptionSummary> = {},
): AdminSubscriptionSummary => ({
  id: 5,
  firstOrderId: 3,
  firstOrderNumber: 'S-1',
  name: '전자책 이용권',
  buyerEmailMasked: 'bu***@example.com',
  status: 'ACTIVE',
  amountWon: 9_900,
  cycleUnit: 'MONTH',
  cycleCount: 1,
  currentCycleNo: 1,
  currentPeriodStart: '2027-01-01',
  currentPeriodEnd: '2027-01-31',
  nextChargeOn: '2027-02-01',
  nextChargeWon: 9_900,
  chargeFailures: 0,
  nextRetryOn: null,
  endedAt: null,
  endReason: null,
  restoreReview: null,
  refundCheckNeeded: false,
  ...change,
});

export const adminSubscription = (
  change: Partial<AdminSubscriptionDetail> = {},
): AdminSubscriptionDetail => ({
  summary: subscriptionRow(),
  memberId: 5,
  regularPriceWon: 9_900,
  introCycles: 0,
  introWithoutConsent: 'KEEP_PRICE',
  cancelChoice: null,
  cancelRequestedAt: null,
  cancelRequestedBy: null,
  cancelReason: null,
  paymentMethod: '카드 1234',
  revokeFailed: false,
  developmentActions: false,
  cancellation: cancellation({ options: [immediately()] }),
  priceConsents: [
    {
      priceChangeId: 9,
      introEnded: false,
      newPriceWon: 12_900,
      appliesCycleNo: 2,
      appliesOn: '2027-02-01',
      postponedFrom: null,
      status: 'PENDING',
      respondedAt: null,
      requestFailedAt: null,
    },
  ],
  cycles: subscription().cycles,
  inquiryFailedAt: null,
  restoreReview: null,
  refundCheck: null,
  ...change,
});

/** 복원한 적이 없는 사이트의 응답 */
export const NO_HOLD: RestoreHold = {
  held: false,
  source: null,
  detectedAt: null,
  logUntil: null,
  adopted: 0,
  reviews: 0,
  waiting: 0,
  refundChecks: 0,
  unappliedRefunds: 0,
  matchedRefunds: 0,
  releasedAt: null,
  releasedBy: null,
};

export const restoreHold = (change: Partial<RestoreHold> = {}): RestoreHold => ({
  ...NO_HOLD,
  held: true,
  source: 'MARK',
  detectedAt: '2027-02-03T01:00:00.123456Z',
  adopted: 3,
  reviews: 2,
  waiting: 4,
  refundChecks: 1,
  matchedRefunds: 1,
  ...change,
});

type Review = NonNullable<AdminSubscriptionDetail['restoreReview']>;
type RefundCheck = NonNullable<AdminSubscriptionDetail['refundCheck']>;

export const restoreReview = (change: Partial<Review> = {}): Review => ({
  reason: 'AMOUNT_MISMATCH',
  cycleNo: 3,
  expectedWon: 9_900,
  payments: [
    {
      attemptRef: 'R-5-3-1-0123456789abcdef',
      providerPaymentId: 'pay-20270202-0001',
      paidWon: 11_000,
      refundedWon: 0,
    },
  ],
  clearable: true,
  ...change,
});

export const refundCheck = (change: Partial<RefundCheck> = {}): RefundCheck => ({
  since: '2027-02-03T01:00:00Z',
  orderId: 3,
  orderNumber: 'S-1',
  refundWon: 6_707,
  foundPayments: [],
  checkedAt: null,
  checkedBy: null,
  decision: null,
  ...change,
});

export const pricePreview = (change: Partial<PriceChangePreview> = {}): PriceChangePreview => ({
  targets: 4,
  ended: 0,
  cancelScheduled: 1,
  sameAmount: 2,
  consentRequired: 3,
  postponed: 1,
  groups: [
    {
      name: '전자책 이용권',
      oldWon: 9_900,
      count: 3,
      firstAppliesOn: '2099-02-01',
      lastAppliesOn: '2099-03-15',
    },
    {
      name: '잡지 구독',
      oldWon: 15_000,
      count: 1,
      firstAppliesOn: '2099-02-10',
      lastAppliesOn: '2099-02-10',
    },
  ],
  ...change,
});

export const announced = (change: Partial<AdminPriceChange> = {}): AdminPriceChange => ({
  id: 9,
  announcedAt: '2027-01-02T01:00:00Z',
  announcedBy: 'admin:1',
  effectiveOn: '2027-02-01',
  newPriceWon: 12_900,
  siteItemReference: null,
  reason: '이용할 수 있는 도서의 추가',
  withoutConsent: 'KEEP_PRICE',
  targets: 4,
  consented: 1,
  declined: 1,
  pending: 2,
  lapsed: 0,
  ...change,
});

const refundSetting = (
  key: string,
  label: string,
  optionLabels: Record<string, string>,
): SettingItem => ({
  key,
  label,
  help: '법령이 정하지 않은 값이라 판매자가 선택합니다.',
  moreHelp: null,
  basis: null,
  group: { id: 'basic', title: '기본 정보', order: 100 },
  format: 'enum',
  options: Object.keys(optionLabels),
  optionLabels,
  localized: false,
  superAdminOnly: true,
  permission: null,
  requiresReauth: false,
  requiresReason: true,
  readOnly: false,
  required: false,
  defaultValue: 'UNDECIDED',
  min: null,
  max: null,
  unit: null,
  screen: null,
  form: null,
  values: [
    { locale: null, value: 'UNDECIDED', stored: false, version: 0, updatedAt: null, summary: null },
  ],
});

export const REFUND_SETTINGS: SettingItem[] = [
  refundSetting('kasl.commerce.recurring-refund.cancel-day', '정기 결제를 해지한 날의 처리', {
    UNDECIDED: '선택하지 않음',
    USED: '이용한 날로 계산',
    UNUSED: '이용하지 않은 날로 계산',
  }),
  refundSetting('kasl.commerce.recurring-refund.rounding', '정기 결제 환급액의 1원 미만 처리', {
    UNDECIDED: '선택하지 않음',
    UP: '올림',
    DOWN: '버림',
  }),
];
