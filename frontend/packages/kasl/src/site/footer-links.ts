import { useContext, useMemo } from 'react';
import type { SiteMenuEntry } from './define.ts';
import { NoTermsPageContext, useAttached } from './served-name.ts';
import { TERMS_PATH } from './Terms.tsx';

/**
 * 푸터와 사이트맵에 보일 링크. 이용약관을 만들 수 없는 사이트(회원도 신고 대상도 없고 판매도 하지 않는다)에서는 이용약관 링크를 뺀다:
 * 신고 모듈이 링크를 더하지만 신고 대상은 백엔드에 등록하므로 빌드할 때는 알 수 없다. 미리 만든 HTML에는 링크가 있어 이은 뒤에 뺀다.
 */
export function useShownFooterLinks(built: readonly SiteMenuEntry[]): readonly SiteMenuEntry[] {
  const noTerms = useContext(NoTermsPageContext);
  const attached = useAttached();
  return useMemo(
    () => (attached && noTerms ? built.filter((link) => link.path !== TERMS_PATH) : built),
    [attached, built, noTerms],
  );
}
