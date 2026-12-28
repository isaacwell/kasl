import '@isaacwell/kasl/styles/admin.css';
import { createAdminApp } from '@isaacwell/kasl/admin';
import { noticeAdminNav, noticeAdminRoutes } from '../features/notice/admin/index.tsx';

// 기능마다 한 줄씩 등록한다
createAdminApp({
  nav: [...noticeAdminNav],
  routes: [...noticeAdminRoutes],
}).mount();
