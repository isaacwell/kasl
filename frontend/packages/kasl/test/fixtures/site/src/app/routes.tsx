import type { PublicRoute } from '@isaacwell/kasl/site';
import { lazy } from 'react';
import { noticeRoutes } from '../features/notice/index.ts';
import { i18n } from '../i18n.ts';
import { AboutPage } from '../pages/about/AboutPage.tsx';
import {
  BrokenStylePage,
  BrokenSuspensePage,
  BrokenWindowPage,
} from '../pages/broken/BrokenPage.tsx';
import { HomePage } from '../pages/home/HomePage.tsx';

// 플러그인 검사용 스위치. 실제 사이트에는 없다.
const breakMode = import.meta.env.VITE_KASL_BREAK;

const broken = (page: PublicRoute['page']): PublicRoute => ({
  path: '/broken',
  page,
  render: 'prerender',
  title: i18n.text('broken.title'),
  description: i18n.text('broken.title'),
});

export const routes: PublicRoute[] = [
  {
    path: '/',
    page: HomePage,
    render: 'prerender',
    title: i18n.text('home.title'),
    description: i18n.text('home.description'),
  },
  {
    path: '/about',
    page: AboutPage,
    render: 'prerender',
    title: i18n.text('about.title'),
    description: i18n.text('about.description'),
  },
  ...noticeRoutes,
  ...(breakMode === 'window' ? [broken(BrokenWindowPage)] : []),
  ...(breakMode === 'suspense' ? [broken(BrokenSuspensePage)] : []),
  ...(breakMode === 'style' ? [broken(BrokenStylePage)] : []),
  // 나중에 불러오는 번들(동적 import)으로 관리자 코드가 닿는 경우
  ...(breakMode === 'admin-leak'
    ? [broken(lazy(() => import('../pages/broken/AdminLeakPage.tsx')))]
    : []),
  // 제목 선언을 빠뜨린 라우트: 타입 검사를 비켜 가도 빌드의 라우트 목록 검사가 잡는지 본다
  ...(breakMode === 'no-title'
    ? [{ path: '/untitled', page: AboutPage, render: 'server' } as unknown as PublicRoute]
    : []),
];
