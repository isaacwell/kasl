// 일부러 규칙을 어긴 페이지: 공개 페이지가 관리자 화면을 가져다 쓴다. 빌드가 잡는지 보는 데만 쓴다.
// eslint-disable-next-line kasl/no-admin-in-public -- 공개 번들에 관리자 코드가 닿는 경우를 만든다
import { NoticeAdminListPage } from '../../features/notice/admin/index.tsx';

export default function AdminLeakPage() {
  return <NoticeAdminListPage />;
}
