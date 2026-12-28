import { useId } from 'react';
import { Link } from 'react-router';
import { localize } from '../i18n/dictionary.ts';
import { useLocale } from '../i18n/react.tsx';
import {
  ADMIN_DASHBOARD,
  ADMIN_NAV_GROUPS,
  ADMIN_NAV_GROUP_LABEL,
  type AdminNavGroup,
  type AdminNavEntry,
  useAdminNav,
  useAdminNavPending,
} from './AdminLayout.tsx';
import { useKaslAdminT } from './messages/index.ts';
import { LoadingState, PageHeader } from './parts.tsx';

/** 전체 메뉴 화면의 주소 */
export const ALL_MENUS_PATH = '/all-menus';

const LINK = 'text-link inline-flex min-h-6 items-center underline underline-offset-4';

/** 묶음 하나: 제목(`<h2>`)과 그 묶음의 화면 목록 */
function GroupSection({ group, items }: { group: AdminNavGroup; items: readonly AdminNavEntry[] }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const heading = useId();
  return (
    <section aria-labelledby={heading} className="flex flex-col gap-3">
      <h2 id={heading} className="text-lg font-bold">
        {t(ADMIN_NAV_GROUP_LABEL[group])}
      </h2>
      <ul className="flex flex-col gap-2">
        {items.map((item) => (
          <li key={item.to} className="flex flex-col">
            <Link to={item.to} className={LINK}>
              {localize(item.label, locale)}
            </Link>
            {item.description !== undefined && (
              <span className="text-text-muted text-sm">{localize(item.description, locale)}</span>
            )}
          </li>
        ))}
      </ul>
    </section>
  );
}

/**
 * 전체 메뉴 (`/all-menus`, WCAG 2.4.5 여러 방법). 관리자 메뉴 말고 화면을 찾는 둘째 길이다.
 * 메뉴와 같은 목록(`useAdminNav`, 서버의 메뉴·권한으로 거른 것)을 묶음마다 모두 펼쳐 보인다. 메뉴에서 접어 둔 묶음도 여기서는 펼쳐 있다.
 * 항목에 한 줄 설명(`description`)이 있으면 이름 아래에 보인다: 처음 쓰는 관리자가 이름만으로 쓰임을 짐작하기 어려운 메뉴와
 * 일이 생겼을 때만 쓰는 메뉴를 여기서 알아본다. 왼쪽 메뉴는 이름만 둔다.
 * 머리글의 [전체 메뉴] 링크가 모든 화면에서 이리로 잇는다(`AdminShell`).
 */
export function AllMenusPage() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const nav = useAdminNav();
  const pending = useAdminNavPending();
  // 메뉴가 확정되기 전에 그리면 늦게 오는 항목이 목록 사이에 끼어든다. 확정된 뒤에 한 번만 그린다
  if (pending) return <LoadingState />;
  const groups = ADMIN_NAV_GROUPS.map((group) => ({
    group,
    items: nav.filter((item) => (item.group ?? 'site') === group),
  })).filter((entry) => entry.items.length > 0);

  return (
    <>
      <PageHeader
        title={t('kasl.admin.allMenus.title')}
        description={t('kasl.admin.allMenus.description')}
      />
      <div className="flex flex-col gap-8">
        <p>
          <Link to={ADMIN_DASHBOARD.to} className={LINK}>
            {localize(ADMIN_DASHBOARD.label, locale)}
          </Link>
        </p>
        {/* 넓은 화면에서는 묶음을 여러 단으로 놓는다. 읽는 순서는 메뉴의 묶음 순서 그대로다 */}
        <div className="grid gap-8 md:grid-cols-2 xl:grid-cols-3">
          {groups.map(({ group, items }) => (
            <GroupSection key={group} group={group} items={items} />
          ))}
        </div>
      </div>
    </>
  );
}
