import { useEffect } from 'react';
import { Link, type RouteObject, useMatches, useRouteError } from 'react-router';
import { kaslI18n } from '../i18n/messages/index.ts';
import { useT } from '../i18n/react.tsx';
import { buttonClass } from '../ui/Button.tsx';
import type { KaslHandle } from './routes.ts';

export interface RouteErrorProps {
  /** 관리자 화면이면 첫 화면 링크를 "대시보드로"라 적는다 */
  admin?: boolean;
}

/**
 * 화면을 그리다 예외가 났을 때의 안내 (`errorElement`). React Router의 기본 화면(영어 메시지와 stack)
 * 대신 이 화면을 보인다. 오류 내용(stack)은 화면에 보이지 않고 개발자 도구의 콘솔에만 남긴다.
 * 그 화면의 라우트 자리에 그려지므로 머리글과 메뉴는 그대로 남는다(`withRouteErrors`).
 * 링크와 [새로 고침]은 문서를 새로 받는다: 배포 직후 옛 탭에서 나눠 받는 파일을 받지 못한 경우에도 다시 열린다.
 */
export function RouteError({ admin = false }: RouteErrorProps) {
  const t = useT(kaslI18n);
  const error = useRouteError();
  const matches = useMatches();
  useEffect(() => {
    console.error('[kasl] 화면을 그리지 못했습니다', error);
  }, [error]);
  const prefix = matches
    .map((match) => (match.handle as Partial<KaslHandle> | undefined)?.prefix)
    .findLast((value) => value !== undefined);
  return (
    <div className="flex flex-col items-start gap-4 py-6" data-kasl-route-error="">
      <h1 className="text-2xl font-bold">{t('kasl.route.failed.title')}</h1>
      <p role="alert" className="max-w-prose">
        {t('kasl.route.failed.body')}
      </p>
      <p className="flex flex-wrap gap-3">
        <button
          type="button"
          className={buttonClass('primary')}
          onClick={() => {
            window.location.reload();
          }}
        >
          {t('kasl.route.failed.reload')}
        </button>
        <Link
          reloadDocument
          to={prefix === undefined || prefix === '' ? '/' : prefix}
          className={buttonClass()}
        >
          {admin ? t('kasl.route.failed.dashboard') : t('kasl.route.failed.home')}
        </Link>
      </p>
    </div>
  );
}

/**
 * 라우트 트리의 모든 라우트에 `errorElement`를 붙인다(이미 있는 것은 그대로). 예외는 가장 가까운 라우트의 자리에 그려지므로
 * 화면 하나의 예외는 머리글·메뉴를 남기고 그 화면 자리에만 안내를 보인다.
 */
export function withRouteErrors(routes: RouteObject[], admin = false): RouteObject[] {
  return routes.map((route): RouteObject => {
    const children =
      route.children === undefined ? undefined : withRouteErrors(route.children, admin);
    const errorElement = route.errorElement ?? <RouteError admin={admin} />;
    return route.index === true
      ? { ...route, errorElement }
      : { ...route, errorElement, ...(children === undefined ? {} : { children }) };
  });
}
