import type { PublicRoute } from '../routing/routes.ts';
import { lazyPage } from '../site/lazy-page.tsx';
import type { CopyrightPageOptions } from './CopyrightPage.tsx';
import { reportShellI18n } from './messages/shell.ts';

/** 공개 화면의 주소(언어 접두어 제외). 백엔드 `CopyrightPublicPages.PATH`와 같은 글자다 */
export const COPYRIGHT_PATH = '/copyright';

/**
 * "저작권 보호 안내"의 라우트. 공개 라우트 목록에 더한다. 서버가 첫 HTML을 그린다(`render: 'server'`).
 */
export function createCopyrightRoutes(options: CopyrightPageOptions): PublicRoute[] {
  const Page = lazyPage(async () => {
    const { CopyrightPage } = await import('./CopyrightPage.tsx');
    return () => <CopyrightPage {...options} />;
  }, options.loading);
  return [
    {
      path: COPYRIGHT_PATH,
      page: Page,
      render: 'server',
      title: reportShellI18n.text('kasl.report.copyright.title'),
    },
  ];
}
