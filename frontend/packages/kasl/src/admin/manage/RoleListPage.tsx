import { ADMIN_MAIN_ID } from '../AdminLayout.tsx';
import { useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { isReauthRequired } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import { ReasonDialog } from '../AdminDialog.tsx';
import { describeAuthError } from '../auth/errors.ts';
import { Button, LinkButton, TextLink } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { LockIcon } from '../icons.tsx';
import { Notice } from '../Notice.tsx';
import { ErrorState, PageHeader, WhenSettled } from '../parts.tsx';
import { useManageAction } from './actions.ts';
import { StatusBadge } from '../StatusBadge.tsx';
import {
  REAUTH_QUERY,
  ROLES_URL,
  ROLE_MENUS_URL,
  UNASSIGNED_MENUS_URL,
  useManageApi,
} from './manage-api.ts';
import type { MenuCatalog } from '../../api/types.ts';

export const ROLES_PATH = '/roles';

type Pending = { key: string; label: string; mark: boolean };

/**
 * 역할에 배정되지 않은 메뉴와 "최고관리자만 씀"으로 표시한 메뉴.
 * 배정되지 않은 메뉴는 두 길을 함께 안내한다: 다른 관리자도 쓰면 역할에 권한을 주고, 최고관리자만 쓸 메뉴면 표시한다.
 * 표시한 메뉴는 대시보드의 알림에서 빠지고, 나중에 새로 생긴 메뉴는 다시 알림에 나온다. 표시와 해제는 사유를 받아 감사 로그에 남긴다.
 */
function MenuMarks({ catalog }: { catalog: MenuCatalog }) {
  const t = useKaslAdminT();
  const api = useManageApi();
  const queryClient = useQueryClient();
  const { busy, run } = useManageAction();
  const [pending, setPending] = useState<Pending | null>(null);
  // 표시하거나 해제하면 그 메뉴의 버튼이 다른 구역으로 옮겨 간다
  const [markedRef, focusMarked] = useRemovedRowFocus<HTMLHeadingElement>(ADMIN_MAIN_ID);
  const label = (key: string) => catalog.menus.find((menu) => menu.key === key)?.label ?? key;
  const unassigned = catalog.unassignedMenus.map((key) => ({ key, label: label(key) }));
  const marked = catalog.superAdminOnlyMenus.map((key) => ({ key, label: label(key) }));

  const confirm = (reason: string) => {
    const target = pending;
    if (target === null) return;
    run(async () => {
      const next = await api.markSuperAdminOnly(target.key, target.mark, reason);
      queryClient.setQueryData(apiKey(ROLE_MENUS_URL), next);
      // 대시보드의 알림도 새 목록으로 다시 읽게 한다
      await queryClient.invalidateQueries({ queryKey: ['kasl', 'admin', 'dashboard'] });
      await queryClient.invalidateQueries({ queryKey: apiKey(UNASSIGNED_MENUS_URL) });
      setPending(null);
      focusMarked();
      return t(
        target.mark ? 'kasl.roles.superAdminOnly.marked' : 'kasl.roles.superAdminOnly.unmarked',
        {
          menu: target.label,
        },
      );
    });
  };

  return (
    <>
      {unassigned.length > 0 && (
        <section aria-label={t('kasl.roles.unassigned.title')} className="mb-4">
          <Notice
            tone="warning"
            title={t('kasl.roles.unassigned.title')}
            actions={
              <ul className="flex flex-col gap-2">
                {unassigned.map((menu) => (
                  <li key={menu.key}>
                    <Button
                      size="sm"
                      aria-disabled={busy ? true : undefined}
                      onClick={() => {
                        if (!busy) setPending({ ...menu, mark: true });
                      }}
                    >
                      {t('kasl.roles.superAdminOnly.mark', { menu: menu.label })}
                    </Button>
                  </li>
                ))}
              </ul>
            }
          >
            {t('kasl.roles.unassigned.body', {
              menus: unassigned.map((menu) => menu.label).join(', '),
            })}
          </Notice>
        </section>
      )}
      {marked.length > 0 && (
        <section aria-labelledby="kasl-roles-super-admin-only" className="mb-4">
          <h2 ref={markedRef} id="kasl-roles-super-admin-only" className="mb-1 text-lg font-bold">
            {t('kasl.roles.superAdminOnly.title')}
          </h2>
          <p className="text-text-muted mb-2">{t('kasl.roles.superAdminOnly.help')}</p>
          <ul className="flex flex-col gap-2">
            {marked.map((menu) => (
              <li key={menu.key} className="flex flex-wrap items-center gap-3">
                <span>{menu.label}</span>
                <Button
                  size="sm"
                  aria-disabled={busy ? true : undefined}
                  onClick={() => {
                    if (!busy) setPending({ ...menu, mark: false });
                  }}
                >
                  {t('kasl.roles.superAdminOnly.unmark', { menu: menu.label })}
                </Button>
              </li>
            ))}
          </ul>
        </section>
      )}
      <ReasonDialog
        open={pending !== null}
        title={
          pending === null
            ? ''
            : t(
                pending.mark
                  ? 'kasl.roles.superAdminOnly.mark'
                  : 'kasl.roles.superAdminOnly.unmark',
                { menu: pending.label },
              )
        }
        description={
          pending === null
            ? ''
            : t(
                pending.mark
                  ? 'kasl.roles.superAdminOnly.markBody'
                  : 'kasl.roles.superAdminOnly.unmarkBody',
                { menu: pending.label },
              )
        }
        reasonExample={t(
          pending?.mark === false
            ? 'kasl.reason.example.superAdminShared'
            : 'kasl.reason.example.superAdminOnly',
        )}
        confirmLabel={t(
          pending?.mark === false
            ? 'kasl.roles.superAdminOnly.unmarkAction'
            : 'kasl.roles.superAdminOnly.markAction',
        )}
        onCancel={() => {
          setPending(null);
        }}
        busy={busy}
        onConfirm={confirm}
      />
    </>
  );
}

/**
 * 역할 목록 (최고관리자 전용).
 * 권한을 준 역할이 하나도 없는 메뉴(새로 생긴 메뉴)를 위에서 알린다. 새 메뉴는 어느 역할에도 저절로 붙지 않는다.
 */
export function RoleListPage() {
  const t = useKaslAdminT();
  const api = useManageApi();
  const roles = useQuery({
    queryKey: apiKey(ROLES_URL),
    queryFn: ({ signal }) => api.roles(signal),
    ...REAUTH_QUERY,
  });
  const catalog = useQuery({
    queryKey: apiKey(ROLE_MENUS_URL),
    queryFn: ({ signal }) => api.roleMenus({ signal }),
    enabled: roles.data !== undefined,
    ...REAUTH_QUERY,
  });
  // 메뉴 목록은 역할이 온 뒤에 묻는다. 늦게 오면 배정되지 않은 메뉴의 알림이 표 위에 붙어 표를 민다: 첫 응답이 모두 온 뒤
  // 한 번에 보인다
  const settled = useFirstLoadsSettled(!roles.isPending);

  if (roles.isPending) return <WhenSettled settled={false} />;
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={t('kasl.roles.title')}
        description={t('kasl.roles.description')}
        actions={
          <LinkButton to={`${ROLES_PATH}/new`} variant="primary">
            {t('kasl.roles.create')}
          </LinkButton>
        }
      />
      {catalog.data !== undefined && <MenuMarks catalog={catalog.data} />}
      {roles.isError && (
        <ErrorState
          description={
            isReauthRequired(roles.error)
              ? t('kasl.manage.reauthNeeded')
              : describeAuthError(roles.error, t)
          }
          onRetry={() => {
            void roles.refetch();
          }}
        />
      )}
      {roles.data !== undefined && (
        <DataTable
          caption={t('kasl.roles.caption')}
          summary={t('kasl.roles.summary')}
          columns={[
            {
              id: 'name',
              header: t('kasl.roles.column.name'),
              rowHeader: true,
              cell: (role) => (
                <span className="flex flex-wrap items-center gap-2">
                  <TextLink to={`${ROLES_PATH}/${role.id}`}>{role.name}</TextLink>
                  {role.system && (
                    <StatusBadge icon={LockIcon}>{t('kasl.roles.system')}</StatusBadge>
                  )}
                  {role.orphanedPermissions.length > 0 && (
                    <StatusBadge tone="warning">{t('kasl.roles.orphaned.badge')}</StatusBadge>
                  )}
                </span>
              ),
            },
            {
              id: 'description',
              header: t('kasl.roles.column.description'),
              cell: (role) => role.description ?? '',
            },
            {
              id: 'permissions',
              header: t('kasl.roles.column.permissions'),
              cell: (role) =>
                role.system
                  ? t('kasl.roles.allPermissions')
                  : t('kasl.roles.permissionCount', { count: role.permissions.length }),
            },
            {
              id: 'accounts',
              nowrap: true,
              align: 'end',
              header: t('kasl.roles.column.accounts'),
              cell: (role) => t('kasl.roles.accountCount', { count: role.accountCount }),
            },
          ]}
          rows={roles.data}
          getRowId={(role) => String(role.id)}
          getRowName={(role) => role.name}
        />
      )}
    </WhenSettled>
  );
}
