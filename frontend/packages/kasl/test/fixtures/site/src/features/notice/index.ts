import { type PublicRoute, dataTitle } from '@isaacwell/kasl/site';
import { i18n } from '../../i18n.ts';
import { type Notice, NoticeDetailPage, NoticeListPage, noticeApi } from './pages.tsx';

// 공개 쪽만 내보낸다. 관리자 쪽은 ./admin/index.tsx
export const noticeRoutes: PublicRoute[] = [
  { path: '/notices', page: NoticeListPage, render: 'server', title: i18n.text('notice.title') },
  {
    path: '/notices/:id',
    page: NoticeDetailPage,
    render: 'server',
    title: dataTitle<Notice>({
      api: (params) => noticeApi.detail(params['id']),
      from: (notice) => notice.title,
    }),
  },
];
