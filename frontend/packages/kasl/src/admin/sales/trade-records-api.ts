import { useMemo } from 'react';
import type { ApiClient } from '../../api/client.ts';
import type {
  PageResponse,
  TradeRecordDetailView,
  TradeRecordSummaryView,
} from '../../api/types.ts';
import { useAuth } from '../auth/AuthProvider.tsx';
import { listUrl } from '../content/list.tsx';

export const TRADE_RECORDS_URL = '/api/admin/trade-records';
export const TRADE_RECORDS_PATH = '/trade-records';
/** 서버의 최고관리자 전용 기능 목록에서 이 화면의 키. 물건이나 유료 서비스를 파는 사이트에만 있다 */
export const FEATURE_TRADE_RECORDS = 'trade-records';
/** 법적 보류에서 이 기록의 종류 (`TradeRecords.HOLD_TYPE`) */
export const TRADE_RECORD_HOLD_TYPE = 'separated-trade-record';
/** 찾는 말의 가장 짧은 길이 (`TradeRecords.MIN_QUERY`) */
export const TRADE_RECORD_MIN_QUERY = 2;

export function tradeRecordsUrl(q: string, page: number, size: number): string {
  return listUrl(TRADE_RECORDS_URL, { page, size, q });
}

export function tradeRecordUrl(id: number): string {
  return `${TRADE_RECORDS_URL}/${String(id)}`;
}

function tradeRecordsApi(client: ApiClient) {
  return {
    search: (q: string, page: number, size: number, signal: AbortSignal) =>
      client.get<PageResponse<TradeRecordSummaryView>>(tradeRecordsUrl(q, page, size), { signal }),
    open: (id: number, signal: AbortSignal) =>
      client.get<TradeRecordDetailView>(tradeRecordUrl(id), { signal }),
  };
}

export function useTradeRecordsApi() {
  const { client } = useAuth();
  return useMemo(() => tradeRecordsApi(client), [client]);
}
