import { type ApiClient, api } from '../api/client.ts';
import type { components } from './generated/schema.ts';

/*
 * 신고 기능의 공개 API (`/api/public/reports`). 선택 모듈 `kasl-moderation`에 있다: 회원 글과 댓글이 같은 신고 기능을 쓴다.
 * 타입은 이 모듈의 OpenAPI 명세에서 만든 것(`generated/schema.ts`)에 이름을 붙인 것이다.
 */
type Schemas = components['schemas'];

/** 신고 접수 주소(로그인 없이, CSRF, IP별 10분 5건) */
export const REPORTS_URL = '/api/public/reports';

/** 정식 신고·삭제요청서 접수 주소 */
export const REPORT_FORMAL_URL = '/api/public/reports/formal';

/** 종류마다 받는 신고 사유의 주소 */
export const REPORT_OPTIONS_URL = '/api/public/reports/options';

/** 연락처를 받는 신고 화면의 국외 이전 안내 주소 */
export const REPORT_TRANSFERS_URL = '/api/public/reports/overseas-transfers';

/** 신고 사유 */
export type ReportReason = Schemas['ReportRequest']['reason'];

/** 신고 사유 (`ReportReason`). 명세의 값과 어긋나면 컴파일되지 않는다 */
export const REPORT_REASONS = [
  'RIGHTS_INFRINGEMENT',
  'ILLEGAL_FILMING',
  'ILLEGAL_CONTENT',
  'SPAM',
  'ABUSE',
  'OTHER',
] as const satisfies readonly ReportReason[];

/** 불법촬영물 신고의 세부 사유 (`IllegalFilmingKind`, 별지 서식의 다섯 칸) */
export type IllegalFilmingKind = NonNullable<Schemas['ReportRequest']['illegalKinds']>[number];

export const ILLEGAL_FILMING_KINDS = [
  'NONCONSENSUAL_FILMING',
  'NONCONSENSUAL_DISTRIBUTION',
  'SYNTHETIC_MEDIA',
  'SYNTHETIC_MEDIA_DISTRIBUTION',
  'CHILD_SEXUAL_EXPLOITATION',
] as const satisfies readonly IllegalFilmingKind[];

/** 신고 접수 요청. `targetType`은 기능이 정한 값이고(`ReportTarget`) `targetId`는 수다 */
export type ReportRequest = Schemas['ReportRequest'];

/** 신고 접수의 응답. 불법촬영물 신고면 `formalToken`(정식 신고를 이어 낼 일회용 값, 30분)이 온다 */
export type ReportReceipt = Schemas['ReportReceipt'];

/** 정식 신고·삭제요청서. `token`은 신고 접수 응답의 일회용 값 */
export type ReportFormalRequest = Schemas['ReportFormalRequest'];

/** 정식 신고의 응답. `noticeDueOn`은 처리 결과를 알릴 기한(신고일부터 14일) */
export type ReportFormalReceipt = Schemas['ReportFormalReceipt'];

/**
 * 연락처를 받는 신고 화면의 국외 이전 안내. 시행 중인 처리방침에 신고한 사람의 정보에 닿는 이전이 없으면 `null`이다.
 * `rights`는 비회원의 이메일을 받는 권리침해 신고, `formal`은 정식 신고·삭제요청서의 안내다
 */
export type ReportTransfers = Schemas['ReportTransfersView'];

/** 신고 화면이 표시할 것: 그 종류가 받는 신고 사유 */
export type ReportOptions = Schemas['ReportOptionsView'];

/** 신고 공개 API */
export interface ReportApi {
  report: (request: ReportRequest) => Promise<ReportReceipt>;
  reportFormal: (request: ReportFormalRequest) => Promise<ReportFormalReceipt>;
  /** 그 종류가 받는 신고 사유를 읽는다 */
  options: (targetType: string) => Promise<ReportOptions>;
  /** 국외 이전 안내를 그 언어로 읽는다 */
  transfers: (locale: string) => Promise<ReportTransfers>;
}

/** 신고 공개 API를 만든다. 클라이언트를 주지 않으면 코어의 기본 클라이언트(CSRF 포함)를 쓴다 */
export function createReportApi(client: ApiClient = api): ReportApi {
  return {
    report: (request) => client.post<ReportReceipt>(REPORTS_URL, request),
    reportFormal: (request) => client.post<ReportFormalReceipt>(REPORT_FORMAL_URL, request),
    options: (targetType) =>
      client.get<ReportOptions>(
        `${REPORT_OPTIONS_URL}?targetType=${encodeURIComponent(targetType)}`,
      ),
    transfers: (locale) =>
      client.get<ReportTransfers>(`${REPORT_TRANSFERS_URL}?locale=${encodeURIComponent(locale)}`),
  };
}
