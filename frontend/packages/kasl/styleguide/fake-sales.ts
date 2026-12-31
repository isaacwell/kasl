import type { FakeSales } from './fake-site.ts';
import {
  Problem,
  type Reply,
  STALE_VERSION,
  conflict,
  forbidden,
  notFound,
  paged,
} from './fake-http.ts';

/*
 * 가짜 API 가운데 물건이나 유료 서비스를 파는 사이트의 것: 사업자 정보 (`BusinessInfoController`, `BusinessInfoPublicController`)와
 * 분리 보관한 거래 기록(`TradeRecordController`, 최고관리자 전용 + 조회도 재인증).
 * 팔지 않는 사이트이면 주소가 없다(404).
 */

export const BUSINESS_INFO_ADMIN_URL = '/api/admin/business-info';
export const BUSINESS_INFO_PUBLIC_URL = '/api/public/business-info';

export const TRADE_RECORDS_URL = '/api/admin/trade-records';

const CONTRACT = '계약 또는 청약철회 등에 관한 기록';
const PAYMENT = '대금결제 및 재화 등의 공급에 관한 기록';
const COMPLAINT = '소비자의 불만 또는 분쟁처리에 관한 기록';

const BASES: Record<string, string> = {
  [CONTRACT]: `${CONTRACT}: 5년(전자상거래법 시행령 제6조 ① 제2호)`,
  [PAYMENT]: `${PAYMENT}: 5년(전자상거래법 시행령 제6조 ① 제3호)`,
  [COMPLAINT]: `${COMPLAINT}: 3년(전자상거래법 시행령 제6조 ① 제4호)`,
};

/** 분리 보관한 거래 기록. 모두 지어낸 견본이다 */
const TRADE_RECORDS: {
  id: number;
  reference: string;
  name: string | null;
  email: string | null;
  phone: string | null;
  address: string | null;
  completedOn: string;
  separatedOn: string;
  expiresOn: string;
  held: boolean;
  /** 없으면 계약과 대금결제의 기록 */
  kinds?: string[];
}[] = [
  {
    id: 1,
    reference: 'ORD-2026-000123',
    name: '박바람',
    email: 'wind@example.org',
    phone: '010-0000-0001',
    address: '서울특별시 중구 세종대로 110',
    completedOn: '2026-07-01',
    separatedOn: '2026-09-15',
    expiresOn: '2031-07-02',
    held: false,
  },
  {
    id: 2,
    reference: 'ORD-2026-000200',
    name: '박바람',
    email: 'wind@example.org',
    phone: null,
    address: null,
    completedOn: '2026-08-20',
    separatedOn: '2026-09-15',
    expiresOn: '2031-08-21',
    held: true,
  },
  {
    // 이름을 받지 않은 구매자가, 첫 기록을 분리한 뒤에 낸 불만
    id: 3,
    reference: 'ORD-2026-000123',
    name: null,
    email: 'wind@example.org',
    phone: null,
    address: null,
    completedOn: '2026-10-05',
    separatedOn: '2026-10-06',
    expiresOn: '2029-10-06',
    held: false,
    kinds: [COMPLAINT],
  },
];

const FIELDS = [
  'representative',
  'address',
  'complaintAddress',
  'phone',
  'email',
  'registrationNumber',
  'mailOrderReport',
  'mailOrderNumber',
  'mailOrderAgency',
  'hostingProvider',
  'purchaseSafety',
  'purchaseSafetyProvider',
  'purchaseSafetyRegistration',
  'purchaseSafetyUrl',
] as const;
type Field = (typeof FIELDS)[number];

export interface SalesState {
  business: Record<Field, string>;
  version: number;
}

export interface FakeSalesPatch {
  /** 사업자 정보를 채운다. `not-reported`: 통신판매업 신고만 남았다 */
  businessInfo?: 'complete' | 'not-reported';
  /** 다른 관리자가 사업자 정보를 먼저 바꿨다 */
  touchBusinessInfo?: true;
}

export function createSalesState(): SalesState {
  const business = Object.fromEntries(FIELDS.map((field) => [field, ''])) as Record<Field, string>;
  // 개발자가 설정 파일에 적은 처음 값
  business.hostingProvider = '견본호스팅';
  return { business, version: 0 };
}

export function applySalesPatch(state: SalesState, patch: FakeSalesPatch): void {
  if (patch.businessInfo !== undefined) {
    const reported = patch.businessInfo === 'complete';
    state.business = {
      representative: '김하늘',
      address: '서울특별시 중구 세종대로 110',
      complaintAddress: '',
      phone: '02-0000-0000',
      email: 'help@example.org',
      registrationNumber: '123-45-67891',
      mailOrderReport: reported ? 'REPORTED' : 'NOT_YET',
      mailOrderNumber: reported ? '제2026-서울중구-0000호' : '',
      mailOrderAgency: reported ? '서울특별시 중구청' : '',
      hostingProvider: '견본호스팅',
      purchaseSafety: 'DEPOSIT',
      purchaseSafetyProvider: '견본페이',
      purchaseSafetyRegistration: '02-004-00000',
      purchaseSafetyUrl: 'https://example.org/escrow',
    };
  }
  if (patch.touchBusinessInfo === true) {
    state.business.representative = '이바다';
    state.version += 1;
  }
}

function required(state: SalesState['business'], goods: boolean): Field[] {
  const fields: Field[] = [
    'representative',
    'address',
    'phone',
    'email',
    'registrationNumber',
    'mailOrderReport',
  ];
  if (state.mailOrderReport === 'REPORTED') fields.push('mailOrderNumber', 'mailOrderAgency');
  fields.push('hostingProvider');
  if (goods) {
    fields.push('purchaseSafety');
    if (state.purchaseSafety === 'DEPOSIT' || state.purchaseSafety === 'INSURANCE') {
      fields.push('purchaseSafetyProvider');
      if (state.purchaseSafety === 'DEPOSIT') fields.push('purchaseSafetyRegistration');
      fields.push('purchaseSafetyUrl');
    }
  }
  return fields;
}

/** 얼마나 채웠는지 (`BusinessInfo.state`) */
export function businessInfoState(state: SalesState, sales: FakeSales) {
  const missing = required(state.business, sales.kinds.includes('GOODS')).some(
    (field) => state.business[field] === '',
  );
  if (missing) return 'MISSING' as const;
  return state.business.mailOrderReport === 'NOT_YET'
    ? ('NOT_REPORTED' as const)
    : ('COMPLETE' as const);
}

const orNull = (value: string) => (value === '' ? null : value);

/** 공개 응답 (`BusinessInfo.notice`) */
function publicInfo(state: SalesState, tradeName: string) {
  const info = state.business;
  if (info.representative === '') return null;
  const joined = info.purchaseSafety === 'DEPOSIT' || info.purchaseSafety === 'INSURANCE';
  return {
    tradeName,
    representative: info.representative,
    address: info.address,
    complaintAddress: orNull(info.complaintAddress),
    phone: info.phone,
    email: info.email,
    registrationNumber: info.registrationNumber,
    mailOrder:
      info.mailOrderReport === 'NOT_YET'
        ? null
        : {
            exempt: info.mailOrderReport === 'EXEMPT',
            number: orNull(info.mailOrderNumber),
            agency: orNull(info.mailOrderAgency),
          },
    hostingProvider: info.hostingProvider,
    purchaseSafety: joined
      ? {
          provider: info.purchaseSafetyProvider,
          registrationNumber: orNull(info.purchaseSafetyRegistration),
          url: info.purchaseSafetyUrl,
        }
      : null,
  };
}

/** 맡지 않는 주소이거나 팔지 않는 사이트이면 null */
export function routeSales(
  state: SalesState,
  sales: FakeSales | null,
  host: { superAdmin: boolean; tradeName: string; requireReauth?: () => void },
  request: { method: string; path: string; url: URL; body: Record<string, unknown> },
): Reply | null {
  const { method, path, body } = request;
  if (sales === null) return null;
  if (path === BUSINESS_INFO_PUBLIC_URL && method === 'GET') {
    return { status: 200, body: { info: publicInfo(state, host.tradeName) } };
  }
  if (path.startsWith(TRADE_RECORDS_URL)) return routeTradeRecords(host, request);
  if (path !== BUSINESS_INFO_ADMIN_URL) return null;
  if (!host.superAdmin) throw forbidden('이 기능은 최고관리자만 쓸 수 있습니다.');
  const goods = sales.kinds.includes('GOODS');
  const view = () => ({
    ...state.business,
    tradeName: host.tradeName,
    mailOrderReport: orNull(state.business.mailOrderReport),
    purchaseSafety: orNull(state.business.purchaseSafety),
    sellsGoods: goods,
    changeReportDays: 15,
    state: businessInfoState(state, sales),
    version: String(state.version),
  });
  if (method === 'GET') return { status: 200, body: view() };
  if (method !== 'PUT') return null;
  const next = Object.fromEntries(
    FIELDS.map((field) => {
      const value = body[field];
      return [field, typeof value === 'string' ? value.trim() : ''];
    }),
  ) as Record<Field, string>;
  const errors = required(next, goods)
    .filter((field) => next[field] === '')
    .map((field) => ({
      field,
      message: '꼭 표시해야 하는 정보입니다. 입력하거나 선택해 주세요.',
    }));
  if (errors.length > 0) {
    throw new Problem(400, 'validation', '입력한 내용을 확인해 주세요.', { errors });
  }
  if (body['version'] !== String(state.version)) throw conflict(STALE_VERSION);
  state.business = next;
  state.version += 1;
  return { status: 200, body: view() };
}

function routeTradeRecords(
  host: { superAdmin: boolean; requireReauth?: () => void },
  { method, path, url }: { method: string; path: string; url: URL },
): Reply | null {
  if (method !== 'GET') return null;
  if (!host.superAdmin) throw forbidden('이 기능은 최고관리자만 쓸 수 있습니다.');
  host.requireReauth?.();
  const kindsOf = (record: (typeof TRADE_RECORDS)[number]) => record.kinds ?? [CONTRACT, PAYMENT];
  if (path === TRADE_RECORDS_URL) {
    const query = (url.searchParams.get('q') ?? '').trim();
    if (query.length < 2) {
      throw new Problem(400, 'validation', '검색할 내용을 2글자 이상 입력해 주세요.');
    }
    const found = TRADE_RECORDS.filter((record) =>
      [record.name, record.email, record.phone, record.reference].some(
        (value) => value?.toLowerCase().includes(query.toLowerCase()) === true,
      ),
    ).map((each) => ({
      id: each.id,
      reference: each.reference,
      name: each.name,
      kinds: kindsOf(each),
      completedOn: each.completedOn,
      expiresOn: each.expiresOn,
    }));
    return { status: 200, body: paged(found, url) };
  }
  const id = Number(path.slice(TRADE_RECORDS_URL.length + 1));
  const record = TRADE_RECORDS.find((each) => each.id === id);
  if (record === undefined) throw notFound();
  return {
    status: 200,
    body: {
      ...record,
      kinds: kindsOf(record),
      bases: kindsOf(record).map((kind) => BASES[kind]),
      fields: [
        { label: '주문한 상품', value: '견본 상품 1개' },
        { label: '결제 금액', value: '10,000원' },
      ],
      related: TRADE_RECORDS.filter(
        (each) => each.reference === record.reference && each.id !== record.id,
      ).map((each) => ({
        id: each.id,
        kinds: kindsOf(each),
        completedOn: each.completedOn,
        expiresOn: each.expiresOn,
      })),
    },
  };
}
