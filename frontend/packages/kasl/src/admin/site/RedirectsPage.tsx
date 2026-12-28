import { useShowFailure } from '../Failure.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { isApiError } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type { RedirectRule } from '../../api/types.ts';
import { focusByCode, useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import type { MenuAction } from '../../headless/MenuButton.tsx';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { AdminDialog, ConfirmDialog, useCloseGuard } from '../AdminDialog.tsx';
import { AdminForm, CheckboxField, TextField } from '../AdminForm.tsx';
import { ADMIN_MAIN_ID } from '../AdminLayout.tsx';
import { useCan } from '../auth/AuthProvider.tsx';
import { Button } from '../Button.tsx';
import { ListSearchForm, useListParams } from '../content/list.tsx';
import { paginationOf } from '../paging.ts';
import { DataTable } from '../DataTable.tsx';
import { useNotify } from '../Notice.tsx';
import { EmptyState, ErrorState, LoadingState, PageHeader } from '../parts.tsx';
import { StatusBadge } from '../StatusBadge.tsx';
import { REDIRECTS_URL, REDIRECT_MENU, redirectsUrl, useSiteApi } from './site-api.ts';

type Field = 'oldPath' | 'newPath' | 'note';
type Errors = Partial<Record<Field, string | undefined>>;

/** 규칙을 추가한 사람의 표시 이름. 여기에 없는 이름(사이트가 만든 기능)은 내부 이름 대신 "시스템(자동 추가)"로 보인다 */
const SOURCE_KEYS: ReadonlyMap<
  string,
  'kasl.redirects.source.admin' | 'kasl.redirects.source.board'
> = new Map([
  ['admin', 'kasl.redirects.source.admin'],
  ['board', 'kasl.redirects.source.board'],
]);

/**
 * 옛 주소 리다이렉트 (`/redirects`, 메뉴 `redirect`).
 *
 * 없는 주소(404가 될 요청)에 규칙이 있으면 서버가 새 주소로 301을 낸다. 주소를 바꾸는 기능(게시판의 주소 이름 변경 등)이
 * 규칙을 자동으로 넣고, 관리자는 여기서 직접 더하거나 지운다.
 *
 * - 규칙은 머리말의 [규칙 추가]로 여는 대화상자에서 추가한다.
 * - 경로는 언어 접두어 없이 적는다. 규칙 하나가 모든 언어판에 적용된다.
 * - 서버가 경로를 다듬는다(끝의 빗금, 퍼센트 인코딩). 새 주소는 사슬을 따라간 끝으로 바뀌어 올 수 있어, 저장된 값을 알림으로 보인다.
 * - 규칙은 없는 주소에만 적용된다. 옛 주소가 지금 쓰는 주소이거나 새 주소가 사이트에 없는 주소면 추가한 뒤와 목록에서 알린다(막지 않는다:
 *   페이지를 없애기 전에 미리 넣거나 곧 만들 주소를 적을 수 있다).
 * - 검색은 [검색]을 눌러야 적용한다. 규칙을 지우면 누른 버튼이 사라지므로 초점을 목록 제목으로 옮긴다.
 */
export function RedirectsPage() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useSiteApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const canCreate = useCan(`${REDIRECT_MENU}:CREATE`);
  const canDelete = useCan(`${REDIRECT_MENU}:DELETE`);
  const list = useListParams();
  const { q, page, setQuery } = list;
  const [adding, setAdding] = useState(false);
  const [busy, setBusy] = useState(false);
  const [removing, setRemoving] = useState<RedirectRule | null>(null);
  // 지운 행의 버튼은 사라진다. 초점이 갈 곳을 잃었으면 목록 제목으로 옮긴다
  const [listRef, focusList] = useRemovedRowFocus<HTMLTableCaptionElement>(ADMIN_MAIN_ID);

  const url = redirectsUrl(q, page, list.size);
  /** 규칙을 추가한 결과. 대화상자가 닫힌 뒤 머리말 아래에 보인다 */
  const added = useActionStatus();
  const rules = useQuery({
    queryKey: apiKey(url),
    queryFn: ({ signal }) => api.redirects(q, page, list.size, signal),
    placeholderData: (previous) => previous,
  });

  /** 추가한 규칙이 지금 적용되지 않거나 없는 주소로 보내면 알릴 문장. 없으면 빈 배열 */
  const warningsOf = (rule: RedirectRule): string[] => {
    const found = [
      ...(rule.oldPathLive
        ? [
            t(
              rule.prefix
                ? 'kasl.redirects.added.oldPathLivePrefix'
                : 'kasl.redirects.added.oldPathLive',
              { from: rule.oldPath },
            ),
          ]
        : []),
      ...(rule.newPathKnown
        ? []
        : [t('kasl.redirects.added.newPathUnknown', { to: rule.newPath })]),
    ];
    return found.length === 0 ? [] : [found.join(' ')];
  };

  const remove = () => {
    if (removing === null || busy) return;
    const rule = removing;
    setBusy(true);
    let gone = false;
    api
      .removeRedirect(rule.id)
      .then(
        async () => {
          await queryClient.invalidateQueries({ queryKey: [REDIRECTS_URL] });
          setRemoving(null);
          notify(t('kasl.redirects.removed', { from: rule.oldPath }));
          gone = true;
        },
        async (error: unknown) => {
          if (isApiError(error, 'not-found')) {
            await queryClient.invalidateQueries({ queryKey: [REDIRECTS_URL] });
            setRemoving(null);
            showFailure(t('kasl.redirects.gone', { from: rule.oldPath }));
            gone = true;
            return;
          }
          showFailure(error);
        },
      )
      .finally(() => {
        setBusy(false);
        if (gone) focusList();
      });
  };

  const header = (
    <PageHeader
      title={t('kasl.redirects.title')}
      description={t('kasl.redirects.description')}
      actions={
        canCreate && !rules.isPending && !isLoadFailed(rules) ? (
          <Button
            variant="primary"
            onClick={() => {
              added.reset();
              setAdding(true);
            }}
          >
            {t('kasl.redirects.add.action')}
          </Button>
        ) : undefined
      }
    />
  );
  if (rules.isPending) return <LoadingState />;
  if (isLoadFailed(rules)) {
    return (
      <>
        {header}
        <ErrorState onRetry={() => void rules.refetch()} />
      </>
    );
  }
  const data = rules.data;

  const rowActions = (rule: RedirectRule): MenuAction[] =>
    canDelete
      ? [
          {
            id: 'remove',
            label: t('kasl.redirects.remove'),
            onSelect: () => {
              setRemoving(rule);
            },
          },
        ]
      : [];

  return (
    <>
      {header}
      <ActionStatus state={added.state} className="mb-4" />
      <ListSearchForm label={t('kasl.redirects.search')} q={q} onSearch={setQuery} />
      {data.totalItems === 0 ? (
        <EmptyState
          title={q === '' ? t('kasl.redirects.empty') : t('kasl.redirects.emptySearch', { q })}
          description={q === '' ? t('kasl.redirects.emptyBody') : undefined}
        />
      ) : (
        <DataTable
          busy={rules.isPlaceholderData}
          captionRef={listRef}
          caption={t('kasl.redirects.caption')}
          summary={t('kasl.redirects.summary', { total: data.totalItems })}
          columns={[
            {
              id: 'oldPath',
              header: t('kasl.redirects.field.oldPath'),
              rowHeader: true,
              cell: (rule) => (
                <span className="flex flex-col items-start gap-1">
                  <span className="break-all">{rule.oldPath}</span>
                  {rule.oldPathLive && (
                    <StatusBadge tone="warning" wrap>
                      {t(
                        rule.prefix
                          ? 'kasl.redirects.state.belowOnly'
                          : 'kasl.redirects.state.notApplied',
                      )}
                    </StatusBadge>
                  )}
                </span>
              ),
            },
            {
              id: 'newPath',
              header: t('kasl.redirects.field.newPath'),
              cell: (rule) => (
                <span className="flex flex-col items-start gap-1">
                  <span className="break-all">{rule.newPath}</span>
                  {!rule.newPathKnown && (
                    <StatusBadge tone="warning" wrap>
                      {t('kasl.redirects.state.newPathUnknown')}
                    </StatusBadge>
                  )}
                </span>
              ),
            },
            {
              id: 'prefix',
              nowrap: true,
              header: t('kasl.redirects.column.scope'),
              cell: (rule) =>
                t(rule.prefix ? 'kasl.redirects.scope.prefix' : 'kasl.redirects.scope.exact'),
            },
            {
              id: 'source',
              nowrap: true,
              header: t('kasl.redirects.column.source'),
              cell: (rule) => t(SOURCE_KEYS.get(rule.source) ?? 'kasl.redirects.source.auto'),
            },
            {
              id: 'note',
              header: t('kasl.redirects.field.note'),
              cell: (rule) => rule.note ?? t('kasl.redirects.note.none'),
            },
            {
              id: 'createdAt',
              nowrap: true,
              header: t('kasl.redirects.column.createdAt'),
              cell: (rule) => formatDateTime(rule.createdAt, locale),
            },
          ]}
          rows={data.items}
          getRowId={(rule) => String(rule.id)}
          getRowName={(rule) => rule.oldPath}
          rowActions={rowActions}
          pagination={paginationOf(list, data)}
        />
      )}
      {adding && (
        <AddRedirectDialog
          onAdded={async (rule) => {
            setAdding(false);
            await queryClient.invalidateQueries({ queryKey: [REDIRECTS_URL] });
            // 서버가 다듬은 경로(사슬을 따라간 끝)를 그대로 알린다
            added.succeed((time) =>
              [
                t('kasl.redirects.added', { from: rule.oldPath, to: rule.newPath, time }),
                ...warningsOf(rule),
              ].join('. '),
            );
          }}
          onClose={() => {
            setAdding(false);
          }}
        />
      )}
      <p role="status">{busy && removing !== null ? t('kasl.content.working') : ''}</p>
      <ConfirmDialog
        open={removing !== null}
        title={t('kasl.redirects.remove')}
        description={t('kasl.redirects.remove.body', {
          from: removing?.oldPath ?? '',
          to: removing?.newPath ?? '',
        })}
        confirmLabel={t('kasl.redirects.remove')}
        danger
        busy={busy}
        onConfirm={remove}
        onCancel={() => {
          if (!busy) setRemoving(null);
        }}
      />
    </>
  );
}

/** 규칙 추가 대화상자. 실패하면 입력을 그대로 두고 이유를 대화상자 안에 보인다. */
function AddRedirectDialog({
  onAdded,
  onClose,
}: {
  /** 추가했다. 화면이 대화상자를 닫고 목록을 새로 읽은 뒤 알린다 */
  onAdded: (rule: RedirectRule) => Promise<unknown>;
  onClose: () => void;
}) {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const showFailure = useShowFailure();
  const formId = useId();
  const [oldPath, setOldPath] = useState('');
  const [newPath, setNewPath] = useState('');
  const [prefix, setPrefix] = useState(false);
  const [note, setNote] = useState('');
  const [errors, setErrors] = useState<Errors>({});
  const [busy, setBusy] = useState(false);
  const oldRef = useRef<HTMLInputElement>(null);
  const newRef = useRef<HTMLInputElement>(null);
  const noteRef = useRef<HTMLInputElement>(null);

  const fail = (found: Errors) => {
    setErrors(found);
    const first = (['oldPath', 'newPath', 'note'] as const).find(
      (field) => found[field] !== undefined,
    );
    if (first === undefined) return;
    announce(found[first] ?? '', 'assertive');
    const target = { oldPath: oldRef, newPath: newRef, note: noteRef }[first].current;
    if (target !== null) focusByCode(target);
  };

  const add = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: Errors = {};
    const from = oldPath.trim();
    const to = newPath.trim();
    if (from === '') found.oldPath = t('kasl.redirects.error.oldRequired');
    else if (!from.startsWith('/')) found.oldPath = t('kasl.redirects.error.notPath');
    if (to === '') found.newPath = t('kasl.redirects.error.newRequired');
    else if (!to.startsWith('/')) found.newPath = t('kasl.redirects.error.notPath');
    else if (from !== '' && from === to) found.newPath = t('kasl.redirects.error.same');
    if (Object.keys(found).length > 0) {
      fail(found);
      return;
    }
    setErrors({});
    setBusy(true);
    api
      .addRedirect({
        oldPath: from,
        newPath: to,
        prefix,
        note: note.trim() === '' ? null : note.trim(),
      })
      .then(onAdded, (error: unknown) => {
        if (isApiError(error, 'validation')) {
          const fromServer: Errors = {};
          for (const item of error.fieldErrors) {
            if (item.field === 'oldPath' || item.field === 'newPath' || item.field === 'note') {
              fromServer[item.field] ??= item.message;
            }
          }
          if (Object.keys(fromServer).length > 0) {
            fail(fromServer);
            return;
          }
        }
        if (isApiError(error, 'conflict')) {
          // 같은 옛 주소의 규칙이 이미 있다
          fail({ oldPath: error.detail ?? t('kasl.redirects.error.exists') });
          return;
        }
        showFailure(error);
      })
      .finally(() => {
        setBusy(false);
      });
  };

  const guard = useCloseGuard(busy, onClose);

  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={t('kasl.redirects.add.title')}
      initialFocus={oldRef}
      footer={
        <>
          <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button
            type="submit"
            form={formId}
            variant="primary"
            aria-disabled={busy ? true : undefined}
          >
            {t('kasl.redirects.add.action')}
          </Button>
        </>
      }
    >
      <AdminForm id={formId} onSubmit={add}>
        <TextField
          label={t('kasl.redirects.field.oldPath')}
          help={t('kasl.redirects.field.oldPath.help')}
          required
          autoComplete="off"
          spellCheck={false}
          value={oldPath}
          error={errors.oldPath}
          inputRef={oldRef}
          onChange={(value) => {
            setOldPath(value);
            setErrors((current) => ({ ...current, oldPath: undefined }));
          }}
        />
        <TextField
          label={t('kasl.redirects.field.newPath')}
          help={t('kasl.redirects.field.newPath.help')}
          required
          autoComplete="off"
          spellCheck={false}
          value={newPath}
          error={errors.newPath}
          inputRef={newRef}
          onChange={(value) => {
            setNewPath(value);
            setErrors((current) => ({ ...current, newPath: undefined }));
          }}
        />
        <CheckboxField
          label={t('kasl.redirects.field.prefix')}
          help={t('kasl.redirects.field.prefix.help')}
          value={prefix}
          onChange={setPrefix}
        />
        <TextField
          label={t('kasl.redirects.field.note')}
          help={t('kasl.redirects.field.note.help')}
          autoComplete="off"
          maxLength={200}
          value={note}
          error={errors.note}
          inputRef={noteRef}
          onChange={(value) => {
            setNote(value);
            setErrors((current) => ({ ...current, note: undefined }));
          }}
        />
      </AdminForm>
      <p role="status">{busy ? t('kasl.content.working') : ''}</p>
    </AdminDialog>
  );
}
