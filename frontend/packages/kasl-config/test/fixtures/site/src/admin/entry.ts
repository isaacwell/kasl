// 올바른 관리자 진입: 기능의 admin/index만, 코어의 관리자 진입점과 스타일
import '@isaacwell/kasl/styles/admin.css';

export type { AdminRoute } from '@isaacwell/kasl/admin';
export { aInternal } from '../features/a/admin/index.ts';
export { bAdmin } from '../features/b/admin/index.ts';
