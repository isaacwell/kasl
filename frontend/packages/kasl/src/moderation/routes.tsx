import type { PublicRoute } from '../routing/routes.ts';
import { lazyPage } from '../site/lazy-page.tsx';
import type { ComponentType } from 'react';
import type { CopyrightPageOptions } from './CopyrightPage.tsx';
import type { ReportObjectionPageProps } from './ReportObjectionPage.tsx';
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

export interface ReportObjectionRoutesOptions extends ReportObjectionPageProps {
  /** 화면의 주소(언어 접두어 제외). 서버 설정 `kasl.report.objection.page-path`와 같은 글자로 정한다 */
  path: string;
  /** 화면의 코드를 받는 동안 그릴 사이트의 화면 */
  loading: ComponentType;
}

/**
 * 조치에 대한 의견 제출 화면의 라우트. 서버가 첫 HTML을 그린다(`render: 'server'`). 서버 설정 `kasl.report.objection.page-path`가 있는
 * 사이트에 더한다: 어느 한쪽에만 있으면 서버가 시작할 때 알린다.
 */
export function createReportObjectionRoutes({
  path,
  loading,
  ...page
}: ReportObjectionRoutesOptions): PublicRoute[] {
  const Page = lazyPage(async () => {
    const { ReportObjectionPage } = await import('./ReportObjectionPage.tsx');
    return () => <ReportObjectionPage {...page} />;
  }, loading);
  return [
    {
      path,
      page: Page,
      render: 'server',
      title: reportShellI18n.text('kasl.report.objection.pageTitle'),
    },
  ];
}
