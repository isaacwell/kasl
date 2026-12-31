import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import type { PublicBusinessInfo } from '../src/api/types.ts';
import { LiveRegion } from '../src/headless/index.ts';
import { LocaleProvider } from '../src/i18n/react.tsx';
import { linkClass } from '../src/site-ui/parts.tsx';
import { BusinessInfoDetails } from '../src/site/BusinessInfo.tsx';
import { applyThemeChoice, readThemeChoice } from '../src/theme/theme.ts';
import { Catalogue } from './components/Catalogue.tsx';

/*
 * 기본 UI 부품을 공개 토큰(`styles/public-tokens.css`)으로 그린 견본 화면 (`/public.html`, 개발 전용).
 * 관리자 화면의 `/components`와 같은 목록이다. 두 화면을 비교해 토큰 계약이 지켜지는지 본다.
 */

const BUSINESS_INFO_SAMPLE: PublicBusinessInfo = {
  tradeName: '데모재단',
  representative: '김하늘',
  address: '서울특별시 중구 세종대로 110',
  complaintAddress: null,
  phone: '02-0000-0000',
  email: 'help@example.org',
  registrationNumber: '123-45-67891',
  mailOrder: { exempt: false, number: '제2026-서울중구-0000호', agency: '서울특별시 중구청' },
  hostingProvider: '견본호스팅',
  purchaseSafety: {
    provider: '견본페이',
    registrationNumber: '02-004-00000',
    url: 'https://example.org/escrow',
  },
};

// 운영에서는 <head>의 인라인 스크립트가 하는 일이다
applyThemeChoice('public', readThemeChoice('public'));

const root = document.getElementById('root');
if (root === null) throw new Error('앱을 그릴 #root 요소가 없습니다');

createRoot(root).render(
  <StrictMode>
    <LiveRegion />
    <main className="max-w-page mx-auto flex flex-col gap-8 px-4 py-8">
      <h1 className="text-3xl font-bold">기본 UI 부품 (공개 토큰)</h1>
      <Catalogue />
      {/* 본문 폭(`max-w-prose`)이 토큰(`--container-prose`)을 따르는지 E2E가 본다 */}
      <section aria-labelledby="prose-sample">
        <h2 id="prose-sample" className="mb-3 text-2xl font-bold">
          본문 폭
        </h2>
        <p data-prose-sample="" className="max-w-prose">
          본문은 한 줄이 너무 길면 다음 줄의 처음을 찾기 어렵고, 너무 짧으면 눈이 자주 되돌아갑니다.
          이 문단은 소개와 안내, 게시판의 글이 놓이는 폭으로 그려집니다. 넓은 화면에서 창을 더
          넓혀도 한 줄의 글자 수는 늘어나지 않습니다.
        </p>
      </section>
      {/* 파는 사이트의 푸터에 놓이는 사업자 정보와 구매안전서비스 */}
      <LocaleProvider value="ko">
        <section aria-labelledby="business-info-sample" className="text-text-muted">
          <h2 id="business-info-sample" className="text-text mb-3 text-2xl font-bold">
            사업자 정보
          </h2>
          <BusinessInfoDetails info={BUSINESS_INFO_SAMPLE} linkClassName={linkClass} />
        </section>
      </LocaleProvider>
    </main>
  </StrictMode>,
);
