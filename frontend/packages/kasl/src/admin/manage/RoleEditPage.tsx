import { ADMIN_MAIN_ID, useAdminNav, useAdminNavPending } from '../AdminLayout.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { type UseQueryResult, useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useRef, useState } from 'react';
import { useNavigate, useParams } from 'react-router';
import { isApiError, isReauthRequired } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type { AdminRole, MenuCatalog } from '../../api/types.ts';
import { localize } from '../../i18n/dictionary.ts';
import { useLocale } from '../../i18n/react.tsx';
import { focusByCode, useFocusAfterRender, useRemountFocus } from '../../headless/a11y/focus.tsx';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { ReasonDialog } from '../AdminDialog.tsx';
import { AdminForm, SelectField, TextAreaField, TextField, useFormGuard } from '../AdminForm.tsx';
import { useMe } from '../auth/AuthProvider.tsx';
import { exclusiveFeatures } from '../auth/nav.ts';
import { describeAuthError } from '../auth/errors.ts';
import { Button, LinkButton } from '../Button.tsx';
import { ConflictNotice, useReloadLatest } from '../content/edit.tsx';
import { useHeldDraft, useHeldForms } from '../held-forms.ts';
import { Notice } from '../Notice.tsx';
import { BackLink, ErrorState, LoadingState, PageHeader } from '../parts.tsx';
import { useManageAction } from './actions.ts';
import {
  ACCOUNTS_URL,
  REAUTH_QUERY,
  ROLES_URL,
  ROLE_MENUS_URL,
  useManageApi,
} from './manage-api.ts';
import { samePermissions, toPermissions } from './permission-grid.ts';
import { PermissionGrid } from './PermissionGrid.tsx';
import { ROLES_PATH } from './RoleListPage.tsx';
import { FieldError as ErrorText, HelpParagraph } from '../../ui/form.tsx';
import { useLawBasis } from '../legal-basis.ts';

type Action = 'save' | 'delete' | 'clean';

/**
 * 역할 만들기·편집 (최고관리자 전용).
 *
 * 주소가 `/roles/new`면 새 역할(아무 권한 없이 시작), `/roles/<id>`면 그 역할의 편집이다.
 * 저장·삭제는 **사유 입력 대화상자**를 거친다. 권한을 바꾸면 그 역할을 가진 계정의 세션이 끝난다는 것을 미리 알린다.
 * 최고관리자 역할은 읽기 전용이고, 역할로 나눠 줄 수 없는 "최고관리자 전용 기능"을 따로 보인다.
 */
export function RoleEditPage() {
  const t = useKaslAdminT();
  const api = useManageApi();
  const param = useParams()['id'];
  const id = param === undefined ? null : Number(param);
  const valid = id === null || Number.isInteger(id);

  const catalog = useQuery({
    queryKey: apiKey(ROLE_MENUS_URL),
    queryFn: ({ signal }) => api.roleMenus({ signal }),
    enabled: valid,
    ...REAUTH_QUERY,
  });
  const role = useQuery({
    queryKey: apiKey(`${ROLES_URL}/${id ?? 0}`),
    queryFn: ({ signal }) => api.role(id ?? 0, signal),
    enabled: id !== null && valid && catalog.data !== undefined,
    ...REAUTH_QUERY,
  });

  // 새 역할 화면의 "기존 역할의 권한으로 시작"이 쓰는 목록. 늦게 와서 화면이 밀리지 않게 함께 기다린다
  const roles = useQuery({
    queryKey: apiKey(ROLES_URL),
    queryFn: ({ signal }) => api.roles(signal),
    enabled: id === null && valid && catalog.data !== undefined,
    ...REAUTH_QUERY,
  });

  // 저장하거나 정리하면 누른 버튼이 사라질 수 있다
  const areaRef = useRemountFocus<HTMLDivElement>(role.data?.version, ADMIN_MAIN_ID);

  const title = id === null ? t('kasl.roles.create') : t('kasl.roles.edit.title');
  if (!valid || isApiError(role.error, 'not-found')) {
    return (
      <>
        <PageHeader
          title={t('kasl.roles.notFound.title')}
          description={t('kasl.roles.notFound.body')}
        />
        <BackLink to={ROLES_PATH} label={t('kasl.roles.title')} />
      </>
    );
  }
  const failed = isLoadFailed(catalog) ? catalog.error : isLoadFailed(role) ? role.error : null;
  if (failed !== null) {
    return (
      <>
        <PageHeader title={title} />
        <ErrorState
          description={
            isReauthRequired(failed) ? t('kasl.manage.reauthNeeded') : describeAuthError(failed, t)
          }
          onRetry={() => {
            void (isLoadFailed(catalog) ? catalog.refetch() : role.refetch());
          }}
        />
      </>
    );
  }
  if (
    catalog.data === undefined ||
    (id !== null && role.data === undefined) ||
    (id === null && roles.isPending)
  ) {
    return <LoadingState />;
  }
  if (role.data?.system === true) return <SystemRole role={role.data} />;
  return (
    <div ref={areaRef} className="contents">
      <RoleForm
        // 다른 역할이면 새로 시작한다. 버전이 바뀌어도 고치던 칸은 남긴다(`useHeldForms`)
        key={id ?? 'new'}
        role={role.data ?? null}
        catalog={catalog.data}
        roles={roles.data ?? null}
        query={role}
      />
    </div>
  );
}

/** 최고관리자 역할: 고칠 수 없다. 모든 권한과 최고관리자 전용 기능을 글로 보인다 */
function SystemRole({ role }: { role: AdminRole }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const me = useMe();
  const nav = useAdminNav();
  // 모듈의 메뉴(AI 사용량)는 켜졌는지 확인한 뒤에 정해진다. 늦게 끼어들지 않게 확정된 뒤에 한 번만 그린다
  if (useAdminNavPending()) return <LoadingState />;
  return (
    <>
      <PageHeader
        title={t('kasl.roles.heading', { name: role.name })}
        description={t('kasl.roles.system.body')}
        parent={{ to: ROLES_PATH, label: t('kasl.roles.title') }}
      />
      <section
        aria-label={t('kasl.roles.section.permissions')}
        className="mb-8 flex flex-col gap-2"
      >
        <h2 className="text-xl font-bold">{t('kasl.roles.section.permissions')}</h2>
        <p>{t('kasl.roles.system.all')}</p>
        <p>{t('kasl.roles.accountCount', { count: role.accountCount })}</p>
      </section>
      <section aria-label={t('kasl.roles.section.exclusive')} className="flex flex-col gap-2">
        <h2 className="text-xl font-bold">{t('kasl.roles.section.exclusive')}</h2>
        <p>{t('kasl.roles.exclusive.body')}</p>
        <ul className="flex list-disc flex-col gap-1 ps-5">
          {exclusiveFeatures(me, nav).map((feature) => (
            <li key={feature.key}>{localize(feature.label, locale)}</li>
          ))}
        </ul>
      </section>
    </>
  );
}

interface RoleFormProps {
  /** 편집할 역할. 새 역할이면 null */
  role: AdminRole | null;
  catalog: MenuCatalog;
  /** 새 역할에서 권한을 복사해 올 수 있는 기존 역할. 목록을 받지 못했으면 null(복사 선택을 두지 않는다) */
  roles: readonly AdminRole[] | null;
  /** 그 역할의 조회 */
  query: UseQueryResult<AdminRole>;
}

interface RoleValues {
  name: string;
  description: string;
  selection: ReadonlySet<string>;
}

function RoleForm({ role, catalog, roles, query }: RoleFormProps) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const api = useManageApi();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const forms = useHeldForms(role, (each) => each?.version);
  const reloadLatest = useReloadLatest();
  const form = forms.form('edit');
  const { values, change } = useHeldDraft<AdminRole | null, RoleValues>(form, {
    name: role?.name ?? '',
    description: role?.description ?? '',
    selection: new Set(role?.permissions ?? []),
  });
  const { name, description, selection } = values;
  const [errors, setErrors] = useState<{
    name?: string | undefined;
    permissions?: string | undefined;
  }>({});
  const [action, setAction] = useState<Action | null>(null);
  const nameRef = useRef<HTMLInputElement>(null);
  const saveStatus = useActionStatus();
  const cleanStatus = useActionStatus();
  /** 칸을 고치면 앞의 저장 결과를 지운다: 저장한 뒤 고친 것까지 저장한 것으로 읽히지 않게 */
  const edit = (patch: Partial<RoleValues>) => {
    change(patch);
    saveStatus.reset();
  };
  const { busy, run, runAt } = useManageAction({
    onConflict: () => {
      setAction(null);
      return forms.conflict(() => query.refetch());
    },
  });
  const focusAfterRender = useFocusAfterRender();
  // 새 역할은 빈 표에서 시작하되, 비슷한 기존 역할의 권한을 채워 넣고 고칠 수도 있다(메뉴×동작의 칸을 하나씩 채우지 않게)
  const [copyFrom, setCopyFrom] = useState('');
  const copyable = (roles ?? []).filter((each) => !each.system);

  const accountCount = role?.accountCount ?? 0;
  const orphaned = role?.orphanedPermissions ?? [];
  const permissions = toPermissions(selection, catalog.menus);
  const permissionsChanged = role !== null && !samePermissions(permissions, role.permissions);

  const invalidate = async () => {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: apiKey(ROLES_URL) }),
      queryClient.invalidateQueries({ queryKey: apiKey(ROLE_MENUS_URL) }),
      // 계정 화면이 역할 이름을 보인다
      queryClient.invalidateQueries({
        predicate: (query) => {
          const path = query.queryKey[0];
          return typeof path === 'string' && path.startsWith(ACCOUNTS_URL);
        },
      }),
    ]);
  };

  /** 바뀐 역할을 화면에 넣는다. 먼저 대화상자를 닫아, 사라지는 버튼으로 초점이 돌아간 뒤 새 화면이 자리를 정하게 한다 */
  const store = async (from: AdminRole | null, updated: AdminRole, saved?: string) => {
    setAction(null);
    forms.done(from, updated, saved);
    queryClient.setQueryData(apiKey(`${ROLES_URL}/${updated.id}`), updated);
    await invalidate();
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    const trimmed = name.trim();
    if (trimmed === '') {
      setErrors({ name: t('kasl.roles.field.name.required') });
      if (nameRef.current !== null) focusByCode(nameRef.current);
      return;
    }
    setErrors({});
    setAction('save');
  };

  /** 서버의 필드 오류는 사유 대화상자를 닫고 칸 옆에 보인다. 다시 던져 오류 대화상자로도 알린다 */
  const withFieldErrors = async <Result,>(request: Promise<Result>): Promise<Result> => {
    try {
      return await request;
    } catch (cause) {
      const fieldErrors = fieldErrorsFromApi<{ name: string; permissions: string }>(cause);
      if (
        fieldErrors !== undefined &&
        (fieldErrors.name ?? fieldErrors.permissions) !== undefined
      ) {
        setErrors(fieldErrors);
        setAction(null);
        if (fieldErrors.name !== undefined) focusAfterRender(nameRef);
      }
      throw cause;
    }
  };

  const guard = useFormGuard();

  const body = (reason: string, granted: string[]) => {
    const trimmedDescription = description.trim();
    return {
      name: name.trim(),
      ...(trimmedDescription === '' ? {} : { description: trimmedDescription }),
      permissions: granted,
      ...(form.data === null ? {} : { version: form.data.version }),
      reason,
    };
  };

  const perform: Record<Action, (reason: string) => Promise<string | null>> = {
    save: async (reason) => {
      if (role === null) {
        const created = await withFieldErrors(api.createRole(body(reason, permissions)));
        await invalidate();
        guard.saved();
        void navigate(ROLES_PATH);
        return t('kasl.roles.create.done', { name: created.name });
      }
      const updated = await withFieldErrors(api.updateRole(role.id, body(reason, permissions)));
      await store(form.data, updated, 'edit');
      guard.saved();
      return permissionsChanged && accountCount > 0
        ? t('kasl.roles.save.doneSessions', { name: updated.name, count: accountCount })
        : t('kasl.roles.save.done', { name: updated.name });
    },
    clean: async (reason) => {
      if (role === null) return null;
      // 저장하면 서버가 없어진 메뉴의 권한 행을 지운다. 지금 저장된 권한은 그대로 보낸다
      const updated = await api.updateRole(role.id, {
        name: role.name,
        ...((role.description ?? null) === null ? {} : { description: role.description ?? '' }),
        permissions: role.permissions,
        version: role.version,
        reason,
      });
      await store(role, updated);
      return t('kasl.roles.orphaned.done', { name: updated.name });
    },
    delete: async (reason) => {
      if (role === null) return null;
      await api.deleteRole(role.id, reason);
      await invalidate();
      guard.saved();
      void navigate(ROLES_PATH);
      return t('kasl.roles.delete.done', { name: role.name });
    },
  };

  const dialogs = {
    save: {
      title: role === null ? t('kasl.roles.create.submit') : t('kasl.roles.save.action'),
      body:
        role === null
          ? t('kasl.roles.create.reasonBody')
          : t('kasl.roles.save.reasonBody', { count: accountCount }),
      example: t('kasl.reason.example.roleSave'),
    },
    clean: {
      title: t('kasl.roles.orphaned.action'),
      body: t('kasl.roles.orphaned.reasonBody'),
      example: t('kasl.reason.example.roleClean'),
    },
    delete: {
      title: t('kasl.roles.delete.action'),
      body: t('kasl.roles.delete.reasonBody', { name: role?.name ?? '' }),
      example: t('kasl.reason.example.roleDelete'),
    },
  } satisfies Record<Action, { title: string; body: string; example: string }>;
  const dialog = action === null ? null : dialogs[action];

  return (
    <>
      <PageHeader
        title={
          role === null ? t('kasl.roles.create') : t('kasl.roles.heading', { name: role.name })
        }
        description={role === null ? t('kasl.roles.create.body') : t('kasl.roles.edit.body')}
        parent={{ to: ROLES_PATH, label: t('kasl.roles.title') }}
      />
      {forms.stale && (
        <div className="mb-4">
          <ConflictNotice
            onReload={() => {
              reloadLatest(query, forms.discard);
            }}
          />
        </div>
      )}
      {orphaned.length > 0 && (
        <div className="mb-4">
          <Notice
            tone="warning"
            title={t('kasl.roles.orphaned.title')}
            actions={
              <Button
                size="sm"
                onClick={() => {
                  setAction('clean');
                }}
              >
                {t('kasl.roles.orphaned.action')}
              </Button>
            }
          >
            {t('kasl.roles.orphaned.body', { permissions: orphaned.join(', ') })}
          </Notice>
        </div>
      )}
      {/* 정리하면 위의 안내와 버튼이 사라진다. 결과는 그 자리에 보인다 */}
      <ActionStatus state={cleanStatus.state} className="mb-4" />
      <AdminForm guardLeave={guard} onSubmit={submit}>
        <div className="flex max-w-xl flex-col gap-5">
          <TextField
            label={t('kasl.roles.field.name')}
            required
            autoComplete="off"
            maxLength={50}
            value={name}
            error={errors.name}
            inputRef={nameRef}
            onChange={(value) => {
              edit({ name: value });
              setErrors((current) => ({ ...current, name: undefined }));
            }}
          />
          <TextAreaField
            label={t('kasl.roles.field.description')}
            help={t('kasl.roles.field.description.help')}
            autoComplete="off"
            maxLength={200}
            rows={2}
            value={description}
            onChange={(value) => {
              edit({ description: value });
            }}
          />
        </div>
        <section aria-label={t('kasl.roles.section.permissions')} className="flex flex-col gap-3">
          <h2 className="text-xl font-bold">{t('kasl.roles.section.permissions')}</h2>
          <p>{t('kasl.roles.grid.help')}</p>
          {role === null && copyable.length > 0 && (
            <SelectField
              label={t('kasl.roles.copy.field')}
              help={t('kasl.roles.copy.help')}
              optional
              width="md"
              value={copyFrom}
              onChange={(value) => {
                setCopyFrom(value);
                const source = copyable.find((each) => String(each.id) === value);
                edit({ selection: new Set(source?.permissions ?? []) });
              }}
              options={[
                { value: '', label: t('kasl.roles.copy.none') },
                ...copyable.map((each) => ({ value: String(each.id), label: each.name })),
              ]}
            />
          )}
          {catalog.menus.some((menu) => menu.personalData) && (
            // 고시 제5조 ①: 개인정보를 다루는 메뉴는 꼭 필요한 사람에게만
            <HelpParagraph
              subject={t('kasl.roles.grid.personalData')}
              moreHelp={t('kasl.roles.grid.personalData.help.more')}
              basis={lawBasis(
                'safetyStandard',
                t('kasl.roles.grid.personalData.help.basis.article'),
                t('kasl.roles.grid.personalData.help.basis.summary'),
              )}
            >
              {t('kasl.roles.grid.personalData.help')}
            </HelpParagraph>
          )}
          {catalog.menus.length === 0 ? (
            <p className="text-text-muted">{t('kasl.roles.grid.empty')}</p>
          ) : (
            <PermissionGrid
              caption={t('kasl.roles.grid.caption')}
              menus={catalog.menus}
              selection={selection}
              onChange={(next) => {
                edit({ selection: next });
                setErrors((current) => ({ ...current, permissions: undefined }));
              }}
            />
          )}
          <p>{t('kasl.roles.grid.selected', { count: permissions.length })}</p>
          {errors.permissions !== undefined && (
            <ErrorText role="alert">{errors.permissions}</ErrorText>
          )}
        </section>
        {role !== null && accountCount > 0 && (
          <Notice tone="warning">{t('kasl.roles.save.sessions', { count: accountCount })}</Notice>
        )}
        <div className="flex flex-wrap items-center gap-3">
          <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
            {role === null ? t('kasl.roles.create.submit') : t('kasl.roles.save.action')}
          </Button>
          <LinkButton to={ROLES_PATH}>{t('kasl.confirm.cancel')}</LinkButton>
          <p role="status">{busy ? t('kasl.account.working') : ''}</p>
        </div>
        <ActionStatus state={saveStatus.state} />
      </AdminForm>
      {role !== null && (
        <section
          aria-label={t('kasl.roles.section.delete')}
          className="border-line mt-10 flex flex-col items-start gap-3 border-t pt-6"
        >
          <h2 className="text-xl font-bold">{t('kasl.roles.section.delete')}</h2>
          {accountCount > 0 ? (
            <p>{t('kasl.roles.delete.inUse', { count: accountCount })}</p>
          ) : (
            <>
              <p>{t('kasl.roles.delete.body')}</p>
              <Button
                variant="danger"
                onClick={() => {
                  setAction('delete');
                }}
              >
                {t('kasl.roles.delete.action')}
              </Button>
            </>
          )}
        </section>
      )}
      <ReasonDialog
        open={dialog !== null}
        danger={action === 'delete'}
        title={dialog?.title ?? ''}
        description={dialog?.body ?? ''}
        confirmLabel={dialog?.title ?? ''}
        reasonExample={dialog?.example ?? ''}
        busy={busy}
        onCancel={() => {
          setAction(null);
        }}
        onConfirm={(reason) => {
          const kind = action;
          if (kind === null) return;
          const act = async () => {
            const message = await perform[kind](reason);
            setAction(null);
            return message;
          };
          if (kind === 'delete' || (kind === 'save' && role === null)) {
            // 목록으로 돌아가는 작업(만들기, 삭제)의 결과는 목록 화면에서 보인다
            run(act, { keepOnNavigate: true });
          } else runAt(kind === 'clean' ? cleanStatus : saveStatus, act);
        }}
      />
    </>
  );
}
