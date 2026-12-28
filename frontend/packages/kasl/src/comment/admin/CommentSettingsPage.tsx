import { ADMIN_MAIN_ID } from '../../admin/AdminLayout.tsx';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import {
  ActionStatus,
  type ActionStatusControl,
  useActionStatus,
} from '../../admin/ActionStatus.tsx';
import { AdminDialog, ConfirmDialog, useCloseGuard } from '../../admin/AdminDialog.tsx';
import { useShowFailure } from '../../admin/Failure.tsx';
import { AdminForm, RadioGroupField, TextField } from '../../admin/AdminForm.tsx';
import { useCan } from '../../admin/auth/AuthProvider.tsx';
import { Button } from '../../admin/Button.tsx';
import { LeaveGuardScope, useUnsavedInput } from '../../admin/LeaveGuardScope.tsx';
import { DataTable } from '../../admin/DataTable.tsx';
import { useManageAction } from '../../admin/manage/actions.ts';
import { ListSearchForm } from '../../admin/content/list.tsx';
import { usePagingState } from '../../admin/paging.ts';
import { AdminTabs, ErrorState, LoadingState, PageHeader } from '../../admin/parts.tsx';
import { pageOf } from '../../admin/review/paged-rows.ts';
import { StatusBadge } from '../../admin/StatusBadge.tsx';
import { useTabParam } from '../../admin/tab-param.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { focusByCode, useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import {
  ADMIN_COMMENT_SETTINGS_URL,
  COMMENT_AUDIENCES,
  COMMENT_BANNED_WORDS_URL,
  COMMENT_BLOCKS_URL,
  COMMENT_REVIEWS,
  COMMENT_SETTINGS_GUEST_STATUS_URL,
  COMMENT_SETTINGS_MENU,
  type CommentAudienceValue,
  type CommentBannedWord,
  type CommentBlock,
  type CommentReviewValue,
  type CommentSetting,
  useCommentAdminApi,
} from './api.ts';
import { useCommentAdminT } from './messages/index.ts';
import { useTypeName, useTypeNames } from '../../admin/type-names.ts';
import { GuestBlockedNotice, QueryFailed, Section, useGuestStatusQuery } from './parts.tsx';

/** 설정의 이름: 기능 종류의 이름과 묶음 */
const settingName = (setting: CommentSetting, typeName: (type: string) => string) =>
  setting.scope === '*'
    ? typeName(setting.type)
    : `${typeName(setting.type)} · ${setting.scopeLabel ?? setting.scope}`;

const takesMembers = (audience: CommentAudienceValue) =>
  audience === 'MEMBERS' || audience === 'BOTH';
const takesGuests = (audience: CommentAudienceValue) =>
  audience === 'GUESTS' || audience === 'BOTH';

const settingKey = (setting: CommentSetting) => `${setting.type}|${setting.scope}`;

/**
 * 댓글 설정 (`/comment-settings`, 메뉴 `comment-settings`). 기능(과 그 묶음)마다 댓글을 쓸 수 있는 사람과 회원·비회원 댓글의 검토 방식,
 * 금지어, 막은 방문자를 탭으로 나눈다(`?tab=policy|words|blocks`). 방문자를 막는 것은 댓글 상세에서 한다.
 *
 * 쓰지 않는 것은 보이지 않는다: 회원이 없는 사이트에는 회원 댓글의 선택지가 없고, 댓글을 쓸 수 없는 사람의 검토 방식은 묻지 않으며,
 * 비회원 댓글을 받는 곳도 막은 방문자도 없으면 막은 방문자 탭이 없다.
 */
export function CommentSettingsPage() {
  const t = useCommentAdminT();
  const api = useCommentAdminApi();
  const tabParam = useTabParam();
  const settings = useQuery({
    queryKey: apiKey(ADMIN_COMMENT_SETTINGS_URL),
    queryFn: ({ signal }) => api.settings({ signal }),
  });
  const guestStatus = useGuestStatusQuery(COMMENT_SETTINGS_GUEST_STATUS_URL);
  const blocks = useBlocksQuery();
  const { settled: named } = useTypeNames();
  if (settings.isPending || !guestStatus.isFetched || blocks.isPending || !named) {
    return <LoadingState />;
  }
  if (isLoadFailed(settings)) {
    return (
      <QueryFailed
        title={t('kasl.commentSettings.title')}
        error={settings.error}
        onRetry={() => void settings.refetch()}
      />
    );
  }
  // 막은 방문자: 비회원 댓글을 받는 곳이 없으면 막은 기록이 남아 있을 때만 보인다
  const blocksShown =
    settings.data.some((setting) => takesGuests(setting.audience)) ||
    blocks.isError ||
    blocks.data.length > 0;
  const selectedTab = tabParam.selected(['policy', 'words', ...(blocksShown ? ['blocks'] : [])]);
  return (
    <LeaveGuardScope>
      <PageHeader
        title={t('kasl.commentSettings.title')}
        description={t('kasl.commentSettings.description')}
      />
      <GuestBlockedNotice status={guestStatus.data} />
      <AdminTabs
        label={t('kasl.commentSettings.tabs')}
        {...(selectedTab === undefined ? {} : { value: selectedTab })}
        onChange={tabParam.select}
        items={[
          {
            id: 'policy',
            label: t('kasl.commentSettings.policy.title'),
            panel: (
              <PolicySection
                settings={settings.data}
                guestsOnly={guestStatus.data?.guestsOnly === true}
              />
            ),
          },
          {
            id: 'words',
            label: t('kasl.commentSettings.words.title'),
            panel: <BannedWordsSection />,
          },
          ...(blocksShown
            ? [
                {
                  id: 'blocks',
                  label: t('kasl.commentSettings.blocks.title'),
                  panel: <BlocksSection />,
                },
              ]
            : []),
        ]}
      />
    </LeaveGuardScope>
  );
}

function PolicySection({
  settings,
  guestsOnly,
}: {
  settings: CommentSetting[];
  guestsOnly: boolean;
}) {
  const t = useCommentAdminT();
  const typeName = useTypeName();
  const canUpdate = useCan(`${COMMENT_SETTINGS_MENU}:UPDATE`);
  const [editing, setEditing] = useState<CommentSetting | null>(null);
  const paging = usePagingState();
  const status = useActionStatus();
  return (
    <Section id="kasl-comment-policy" title={t('kasl.commentSettings.policy.title')}>
      <DataTable
        caption={t('kasl.commentSettings.policy.caption')}
        columns={[
          {
            id: 'target',
            header: t('kasl.commentSettings.field.target'),
            rowHeader: true,
            cell: (setting) => settingName(setting, typeName),
          },
          {
            id: 'scope',
            header: t('kasl.commentSettings.field.scope'),
            cell: (setting) => (
              <span className="flex flex-wrap items-center gap-2">
                {setting.scope === '*'
                  ? t('kasl.commentSettings.scope.all')
                  : (setting.scopeLabel ?? setting.scope)}
                <StatusBadge tone={setting.customized ? 'info' : 'neutral'}>
                  {t(
                    setting.customized
                      ? 'kasl.commentSettings.customized'
                      : 'kasl.commentSettings.default',
                  )}
                </StatusBadge>
              </span>
            ),
          },
          {
            id: 'audience',
            nowrap: true,
            header: t('kasl.commentSettings.field.audience'),
            cell: (setting) => t(`kasl.commentSettings.audience.${setting.audience}`),
          },
          ...(guestsOnly
            ? []
            : [
                {
                  id: 'memberReview',
                  nowrap: true,
                  header: t('kasl.commentSettings.field.memberReview'),
                  cell: (setting: CommentSetting) =>
                    takesMembers(setting.audience)
                      ? t(`kasl.commentSettings.review.${setting.memberReview}`)
                      : t('kasl.commentSettings.review.none'),
                },
              ]),
          {
            id: 'guestReview',
            nowrap: true,
            header: t('kasl.commentSettings.field.guestReview'),
            cell: (setting) =>
              takesGuests(setting.audience)
                ? t(`kasl.commentSettings.review.${setting.guestReview}`)
                : t('kasl.commentSettings.review.none'),
          },
        ]}
        {...pageOf(paging, settings)}
        getRowId={settingKey}
        getRowName={(setting) => settingName(setting, typeName)}
        {...(canUpdate
          ? {
              rowActions: (setting: CommentSetting) => [
                {
                  id: 'edit',
                  label: t('kasl.commentSettings.edit'),
                  onSelect: () => {
                    setEditing(setting);
                  },
                },
              ],
            }
          : {})}
        empty={t('kasl.commentSettings.empty')}
      />
      <ActionStatus state={status.state} />
      {editing !== null && (
        <SettingDialog
          setting={editing}
          status={status}
          guestsOnly={guestsOnly}
          onClose={() => {
            setEditing(null);
          }}
        />
      )}
    </Section>
  );
}

function SettingDialog({
  setting,
  status,
  onClose,
  guestsOnly,
}: {
  setting: CommentSetting;
  /** 회원이 없어 비회원만 댓글을 쓰는 사이트인지. 이용약관에 비회원 댓글의 조항이 따로 없다 */
  guestsOnly: boolean;
  /** 저장 결과를 보일 상태 줄(표 아래) */
  status: ActionStatusControl;
  onClose: () => void;
}) {
  const t = useCommentAdminT();
  const typeName = useTypeName();
  const api = useCommentAdminApi();
  const queryClient = useQueryClient();
  const [audience, setAudience] = useState<CommentAudienceValue>(setting.audience);
  const [memberReview, setMemberReview] = useState<CommentReviewValue>(setting.memberReview);
  const [guestReview, setGuestReview] = useState<CommentReviewValue>(setting.guestReview);
  const formId = useId();
  useUnsavedInput(
    audience !== setting.audience ||
      memberReview !== setting.memberReview ||
      guestReview !== setting.guestReview,
  );
  const { busy, runAt } = useManageAction({
    onConflict: () =>
      queryClient.invalidateQueries({ queryKey: apiKey(ADMIN_COMMENT_SETTINGS_URL) }),
  });
  const guard = useCloseGuard(busy, onClose);
  const title = t('kasl.commentSettings.edit.title', { target: settingName(setting, typeName) });

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    runAt(status, async () => {
      await api.updateSetting({
        type: setting.type,
        scope: setting.scope,
        audience,
        memberReview,
        guestReview,
        version: setting.version,
      });
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: apiKey(ADMIN_COMMENT_SETTINGS_URL) }),
        // 비회원 댓글을 켜거나 껐으면 막혔다는 안내도 바뀐다
        queryClient.invalidateQueries({ queryKey: apiKey(COMMENT_SETTINGS_GUEST_STATUS_URL) }),
      ]);
      onClose();
      return t('kasl.commentSettings.saved');
    });
  };

  return (
    <AdminDialog
      open
      title={title}
      onClose={guard.close}
      closeGuard={guard}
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
            {t('kasl.commentSettings.save')}
          </Button>
        </>
      }
    >
      <AdminForm id={formId} onSubmit={submit}>
        <p>{t('kasl.commentSettings.edit.help')}</p>
        <RadioGroupField
          label={t('kasl.commentSettings.field.audience')}
          name="audience"
          value={audience}
          onChange={(value) => {
            setAudience(value as CommentAudienceValue);
          }}
          // 회원만 보는 콘텐츠는 비회원 댓글을, 회원이 없는 사이트는 회원 댓글을 받을 수 없다 (서버도 400으로 거부한다)
          options={COMMENT_AUDIENCES.filter(
            (value) =>
              !(setting.membersOnly && takesGuests(value)) && !(guestsOnly && takesMembers(value)),
          ).map((value) => ({
            value,
            label: t(`kasl.commentSettings.audience.${value}`),
          }))}
        />
        {/* 비회원 댓글을 받으면 처리방침의 처리 항목이 바뀌고(comment.guest 사실), 이용약관이 비회원의 댓글을 다뤄야 받는다 */}
        {takesGuests(audience) && (
          <>
            <p>{t('kasl.commentSettings.edit.guestPolicy')}</p>
            <p>
              {t(
                guestsOnly
                  ? 'kasl.commentSettings.edit.guestTerms.guestsOnly'
                  : 'kasl.commentSettings.edit.guestTerms',
              )}
            </p>
          </>
        )}
        {takesMembers(audience) && (
          <RadioGroupField
            label={t('kasl.commentSettings.field.memberReview')}
            name="memberReview"
            value={memberReview}
            onChange={(value) => {
              setMemberReview(value as CommentReviewValue);
            }}
            options={COMMENT_REVIEWS.map((value) => ({
              value,
              label: t(`kasl.commentSettings.review.${value}`),
            }))}
          />
        )}
        {takesGuests(audience) && (
          <RadioGroupField
            label={t('kasl.commentSettings.field.guestReview')}
            name="guestReview"
            value={guestReview}
            onChange={(value) => {
              setGuestReview(value as CommentReviewValue);
            }}
            options={COMMENT_REVIEWS.map((value) => ({
              value,
              label: t(`kasl.commentSettings.review.${value}`),
            }))}
          />
        )}
      </AdminForm>
    </AdminDialog>
  );
}

function BannedWordsSection() {
  const t = useCommentAdminT();
  const api = useCommentAdminApi();
  const queryClient = useQueryClient();
  const canUpdate = useCan(`${COMMENT_SETTINGS_MENU}:UPDATE`);
  const words = useQuery({
    queryKey: apiKey(COMMENT_BANNED_WORDS_URL),
    queryFn: ({ signal }) => api.bannedWords({ signal }),
  });
  const [adding, setAdding] = useState(false);
  const [q, setQ] = useState('');
  const paging = usePagingState();
  const [removing, setRemoving] = useState<CommentBannedWord | null>(null);
  const status = useActionStatus();
  const { busy, runAt } = useManageAction();
  const [captionRef, focusList] = useRemovedRowFocus<HTMLTableCaptionElement>(ADMIN_MAIN_ID);
  const refresh = () =>
    queryClient.invalidateQueries({ queryKey: apiKey(COMMENT_BANNED_WORDS_URL) });

  const remove = (target: CommentBannedWord) => {
    runAt(status, async () => {
      await api.deleteBannedWord(target.id);
      await refresh();
      setRemoving(null);
      focusList();
      return t('kasl.commentSettings.words.deleted', { word: target.word });
    });
  };

  return (
    <Section id="kasl-comment-words" title={t('kasl.commentSettings.words.title')}>
      <p>{t('kasl.commentSettings.words.help')}</p>
      {canUpdate && (
        <p>
          <Button
            variant="primary"
            onClick={() => {
              status.reset();
              setAdding(true);
            }}
          >
            {t('kasl.commentSettings.words.add')}
          </Button>
        </p>
      )}
      <ActionStatus state={status.state} />
      {words.isPending ? (
        <LoadingState />
      ) : words.isError ? (
        <ErrorState onRetry={() => void words.refetch()} />
      ) : (
        <>
          <ListSearchForm
            label={t('kasl.commentSettings.words.search')}
            q={q}
            onSearch={(next) => {
              setQ(next.trim());
              paging.setPage(1);
            }}
          />
          <DataTable
            captionRef={captionRef}
            caption={t('kasl.commentSettings.words.caption')}
            columns={[
              {
                id: 'word',
                header: t('kasl.commentSettings.words.word'),
                rowHeader: true,
                cell: (item) => item.word,
              },
            ]}
            {...pageOf(
              paging,
              words.data.filter((item) => item.word.toLowerCase().includes(q.toLowerCase())),
            )}
            getRowId={(item) => String(item.id)}
            getRowName={(item) => item.word}
            {...(canUpdate
              ? {
                  rowActions: (item: CommentBannedWord) => [
                    {
                      id: 'delete',
                      label: t('kasl.commentSettings.words.delete', { word: item.word }),
                      onSelect: () => {
                        setRemoving(item);
                      },
                    },
                  ],
                }
              : {})}
            empty={
              q === ''
                ? t('kasl.commentSettings.words.empty')
                : t('kasl.commentSettings.words.emptySearch', { q })
            }
          />
        </>
      )}
      {adding && (
        <AddWordDialog
          onAdded={async (word) => {
            await refresh();
            setAdding(false);
            // 추가한 금지어가 검색 조건에 가려지지 않게 전체 목록으로 돌아간다
            setQ('');
            paging.setPage(1);
            status.finish(t('kasl.commentSettings.words.added', { word }));
          }}
          onClose={() => {
            setAdding(false);
          }}
        />
      )}
      <ConfirmDialog
        open={removing !== null}
        title={t('kasl.commentSettings.words.deleteConfirm.title')}
        description={
          removing === null
            ? ''
            : t('kasl.commentSettings.words.deleteConfirm.body', { word: removing.word })
        }
        confirmLabel={
          removing === null ? '' : t('kasl.commentSettings.words.delete', { word: removing.word })
        }
        danger
        busy={busy}
        onConfirm={() => {
          if (removing !== null) remove(removing);
        }}
        onCancel={() => {
          setRemoving(null);
        }}
      />
    </Section>
  );
}

/** 금지어 추가 대화상자. 목록의 검색 칸과 섞이지 않게 나눈다. 실패하면 입력을 그대로 두고 이유를 대화상자 안에 보인다 */
function AddWordDialog({
  onAdded,
  onClose,
}: {
  onAdded: (word: string) => Promise<unknown>;
  onClose: () => void;
}) {
  const t = useCommentAdminT();
  const api = useCommentAdminApi();
  const showFailure = useShowFailure();
  const formId = useId();
  const [word, setWord] = useState('');
  useUnsavedInput(word !== '');
  const [error, setError] = useState<string | undefined>();
  const [busy, setBusy] = useState(false);
  const wordRef = useRef<HTMLInputElement>(null);
  const guard = useCloseGuard(busy, onClose);

  const reject = (message: string) => {
    setError(message);
    if (wordRef.current !== null) focusByCode(wordRef.current);
  };
  const add = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const text = word.trim();
    if (text === '') {
      reject(t('kasl.commentSettings.words.required'));
      return;
    }
    setError(undefined);
    setBusy(true);
    api
      .addBannedWord(text)
      .then(
        () => onAdded(text),
        (failure: unknown) => {
          const field = fieldErrorsFromApi<{ word: string }>(failure)?.word;
          if (field === undefined) showFailure(failure);
          else reject(field);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={t('kasl.commentSettings.words.add')}
      initialFocus={wordRef}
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
            {t('kasl.commentSettings.words.addConfirm')}
          </Button>
        </>
      }
    >
      <AdminForm id={formId} onSubmit={add}>
        <TextField
          label={t('kasl.commentSettings.words.word')}
          required
          maxLength={50}
          autoComplete="off"
          value={word}
          error={error}
          inputRef={wordRef}
          onChange={(value) => {
            setWord(value);
            setError(undefined);
          }}
        />
      </AdminForm>
    </AdminDialog>
  );
}

function useBlocksQuery() {
  const api = useCommentAdminApi();
  return useQuery({
    queryKey: apiKey(COMMENT_BLOCKS_URL),
    queryFn: ({ signal }) => api.blocks({ signal }),
  });
}

/** 막은 방문자 */
function BlocksSection() {
  const t = useCommentAdminT();
  const locale = useLocale();
  const api = useCommentAdminApi();
  const queryClient = useQueryClient();
  const canUpdate = useCan(`${COMMENT_SETTINGS_MENU}:UPDATE`);
  const blocks = useBlocksQuery();
  const paging = usePagingState();
  const { run } = useManageAction();
  const [captionRef, focusList] = useRemovedRowFocus<HTMLTableCaptionElement>(ADMIN_MAIN_ID);
  const blockName = (block: CommentBlock) =>
    t('kasl.commentSettings.blocks.name', { at: formatDateTime(block.createdAt, locale) });

  const unblock = (block: CommentBlock) => {
    run(async () => {
      await api.unblock(block.id);
      await queryClient.invalidateQueries({ queryKey: apiKey(COMMENT_BLOCKS_URL) });
      focusList();
      return t('kasl.commentSettings.blocks.unblocked');
    });
  };

  return (
    <Section id="kasl-comment-blocks" title={t('kasl.commentSettings.blocks.title')}>
      <p>{t('kasl.commentSettings.blocks.help')}</p>
      {blocks.isPending ? (
        <LoadingState />
      ) : blocks.isError ? (
        <ErrorState onRetry={() => void blocks.refetch()} />
      ) : (
        <DataTable
          captionRef={captionRef}
          caption={t('kasl.commentSettings.blocks.caption')}
          columns={[
            {
              id: 'createdAt',
              nowrap: true,
              header: t('kasl.commentSettings.blocks.createdAt'),
              rowHeader: true,
              cell: (block) => formatDateTime(block.createdAt, locale),
            },
            {
              id: 'until',
              nowrap: true,
              header: t('kasl.commentSettings.blocks.until'),
              cell: (block) => formatDateTime(block.until, locale),
            },
            {
              id: 'reason',
              header: t('kasl.commentSettings.blocks.reason'),
              cell: (block) => block.reason ?? '',
            },
          ]}
          {...pageOf(paging, blocks.data)}
          getRowId={(block) => String(block.id)}
          getRowName={blockName}
          {...(canUpdate
            ? {
                rowActions: (block: CommentBlock) => [
                  {
                    id: 'unblock',
                    label: t('kasl.commentSettings.blocks.unblock'),
                    onSelect: () => {
                      unblock(block);
                    },
                  },
                ],
              }
            : {})}
          empty={t('kasl.commentSettings.blocks.empty')}
        />
      )}
    </Section>
  );
}
