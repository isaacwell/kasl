import { useQuery } from '@tanstack/react-query';
import { apiKey } from '../../api/query.ts';
import type { LegalNotices } from '../../api/types.ts';
import { LEGAL_NOTICES_URL, useSiteApi } from '../site/site-api.ts';

/** 운영 주체의 법적 성격 가운데 침해사고 신고와 이용자 통지의 문구를 정하는 것 */
export interface ProviderFacts {
  /** 정보통신서비스 제공자인지. 침해사고 신고와 이용자 통지가 법적 의무인지를 정한다 */
  provider: boolean;
  /** 제공자가 아니라는 답이 다른 답과 어긋난 이유. 어긋나지 않으면 null */
  providerConflict: LegalNotices['providerAnswersConflict'];
}

/** 운영 주체의 법적 성격. 불러오는 동안은 null이고, 불러오지 못하면 엄격한 쪽(제공자, 민감정보 처리)으로 본다 */
export function useSiteLegalFacts(): (ProviderFacts & { sensitive: boolean }) | null {
  const api = useSiteApi();
  const notices = useQuery({
    queryKey: apiKey(LEGAL_NOTICES_URL),
    queryFn: ({ signal }) => api.legalNotices(signal),
    retry: false,
  });
  if (notices.isPending) return null;
  return {
    sensitive: notices.data?.sensitive ?? true,
    provider: notices.data?.provider ?? true,
    providerConflict: notices.data?.providerAnswersConflict ?? null,
  };
}
