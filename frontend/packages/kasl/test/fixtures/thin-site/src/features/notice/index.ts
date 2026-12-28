import { defineFeature } from '@isaacwell/kasl/site';
import { i18n } from '../../i18n.ts';
import { NoticeListPage } from './NoticeListPage.tsx';

// 기능의 공개 쪽. 관리자 쪽은 ./admin/index.tsx
export default defineFeature({
  id: 'notice',
  routes: [
    {
      path: '/notices',
      page: NoticeListPage,
      render: 'server',
      title: i18n.text('notice.title'),
      menu: i18n.text('notice.menu'),
    },
  ],
});
