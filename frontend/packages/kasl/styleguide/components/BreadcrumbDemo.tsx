import { Breadcrumb } from '../../src/ui/index.ts';

/** 브레드크럼: 홈부터 지금 페이지까지. 마지막 항목이 지금 페이지다 */
export function BreadcrumbDemo() {
  return (
    <Breadcrumb
      items={[
        { label: '홈', href: '#' },
        { label: '소식', href: '#' },
        { label: '공지사항', href: '#' },
        { label: '2026년 정기 총회 안내' },
      ]}
    />
  );
}
