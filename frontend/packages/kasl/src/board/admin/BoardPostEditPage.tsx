import { useShowFailure } from '../../admin/Failure.tsx';
import { useBoardAdminT } from './messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useRef, useState } from 'react';
import { useNavigate, useParams, useSearchParams } from 'react-router';
import {
  AdminForm,
  CheckboxField,
  FieldRow,
  SelectField,
  TextField,
} from '../../admin/AdminForm.tsx';
import { useActionStatus } from '../../admin/ActionStatus.tsx';
import { useCan } from '../../admin/auth/AuthProvider.tsx';
import { Button, LinkButton } from '../../admin/Button.tsx';
import { BodyField, type BodyFieldHandle } from '../../admin/content/BodyField.tsx';
import {
  ConflictNotice,
  MoveToTrashDialog,
  SaveBar,
  useLeaveGuard,
  useReloadLatest,
  usePublishAfterSave,
  useSaveFailure,
} from '../../admin/content/edit.tsx';
import { EditLayout, EditSummary } from '../../admin/content/EditLayout.tsx';
import {
  AttachmentsField,
  toAttachmentFileIds,
  toAttachments,
} from '../../admin/content/fields.tsx';
import { publicContentPath } from '../../admin/content/locales.tsx';
import { PublishPanel } from '../../admin/content/PublishPanel.tsx';
import { ImageContext, PostCommentStatusSlot, WritingAssistSlot } from '../../admin/extensions.tsx';
import { Notice, useNotify } from '../../admin/Notice.tsx';
import { ErrorState, LoadingState, PageHeader } from '../../admin/parts.tsx';
import { type AiAssistChange, AiAssistMark } from '../../admin/translation/AiAssistMark.tsx';
import { TranslationPanel } from '../../admin/translation/TranslationPanel.tsx';
import type { Attachment } from '../../admin/upload/AttachmentList.tsx';
import { isApiError } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { useForm } from '../../headless/form.ts';
import { useLocale } from '../../i18n/react.tsx';
import { useKaslAdminT } from '../../admin/messages/index.ts';
import {
  BOARD_CHOICES_URL,
  BOARD_MENU,
  BOARD_POSTS_PATH,
  BOARD_POST_TYPE,
  type BoardChoice,
  type BoardPostAdmin,
  boardPostAdminPath,
  boardPostAdminUrl,
  boardPostPreviewPath,
  useBoardAdminApi,
} from './api.ts';
import { boardPostPath } from '../api.ts';

const EDIT_QUERY = { staleTime: Infinity, gcTime: 0 } as const;
const editKey = (id: number) => [...apiKey(boardPostAdminUrl(id)), 'edit'] as const;
/** 분류 없음 */
const NONE = '';

const languageName = (tag: string, displayLocale: string) =>
  new Intl.DisplayNames([displayLocale], { type: 'language' }).of(tag) ?? tag;

export interface BoardPostEditPageProps {
  /** 사이트의 언어(`siteConfig.i18n.locales`, 첫 번째가 기본 언어). 새 글의 언어를 고르는 칸에 쓴다 */
  locales: readonly string[];
}

/** 게시글 만들기(`/board-posts/new`)와 편집(`/board-posts/:id`) */
export function BoardPostEditPage({ locales }: BoardPostEditPageProps) {
  const t = useBoardAdminT();
  const reloadLatest = useReloadLatest();
  const api = useBoardAdminApi();
  const params = useParams();
  const id = params['id'] === undefined ? null : Number(params['id']);
  const [reloads, setReloads] = useState(0);
  const post = useQuery({
    queryKey: editKey(id ?? 0),
    queryFn: ({ signal }) => api.post(id ?? 0, { signal }),
    enabled: id !== null,
    ...EDIT_QUERY,
  });
  // 게시판과 분류의 선택지. 글의 조회 권한(`board:VIEW`)으로 받는다(게시판 설정의 권한이 없어도 된다)
  const boards = useQuery({
    queryKey: apiKey(BOARD_CHOICES_URL),
    queryFn: ({ signal }) => api.boardChoices({ signal }),
    retry: false,
  });

  if (boards.isPending || (id !== null && post.isPending)) return <LoadingState />;
  if (isLoadFailed(boards)) {
    return (
      <>
        <PageHeader title={t(id === null ? 'kasl.board.post.new' : 'kasl.board.post.edit')} />
        {isApiError(boards.error, 'forbidden') ? (
          <Notice tone="danger" title={t('kasl.board.post.boards.forbidden.title')}>
            {t('kasl.board.post.boards.forbidden.body')}
          </Notice>
        ) : (
          <ErrorState onRetry={() => void boards.refetch()} />
        )}
      </>
    );
  }
  if (id !== null && isLoadFailed(post))
    return (
      <ErrorState
        error={post.error}
        onRetry={() => void post.refetch()}
        backTo={BOARD_POSTS_PATH}
      />
    );
  return (
    <BoardPostForm
      key={id === null ? 'new' : `${id}:${reloads}`}
      post={id === null ? null : (post.data ?? null)}
      boards={boards.data}
      locales={locales}
      {...(id === null
        ? {}
        : {
            onReload: () => {
              reloadLatest(post, () => {
                setReloads((count) => count + 1);
              });
            },
          })}
    />
  );
}

/** 폼의 값. 키는 요청의 필드 이름과 같게 둔다: 서버가 돌려준 칸 오류(`errors[].field`)가 그 칸에 붙는다 */
interface Values {
  boardId: string;
  categoryId: string;
  title: string;
  pinned: boolean;
  locale: string;
  attachmentFileIds: Attachment[];
}

interface BoardPostFormProps {
  post: BoardPostAdmin | null;
  boards: readonly BoardChoice[];
  locales: readonly string[];
  onReload?: () => void;
}

/**
 * 게시글의 편집 폼: 게시판과 분류, 제목, 고정 여부, 본문, 첨부 파일, 그리고 공개 상태.
 *
 * - 분류의 선택지는 고른 게시판의 것이다. 게시판을 바꾸면 분류는 "분류 없음"으로 돌아간다(다른 게시판의 분류는 쓸 수 없다).
 * - 글을 다른 게시판으로 옮기면 공개 주소가 바뀐다. 옛 주소는 서버가 새 주소로 잇는다.
 * - 새 글은 임시 상태로 만들어지고, 편집 화면의 공개 상태 부품에서 공개한다.
 */
function BoardPostForm({ post, boards, locales, onReload }: BoardPostFormProps) {
  /** 공개 화면의 주소(게시판 주소와 글 번호, 기본 언어가 아니면 언어 접두어). 게시판을 고를 수 없으면 없다 */
  const publicHref = (saved: BoardPostAdmin): string | null => {
    const board = boards.find((each) => each.id === saved.boardId);
    if (board?.open !== true) return null;
    return publicContentPath(
      boardPostPath(board.slug, saved.id),
      saved.locale,
      locales[0] ?? saved.locale,
    );
  };
  const t = useBoardAdminT();
  const kaslT = useKaslAdminT();
  const locale = useLocale();
  const api = useBoardAdminApi();
  const navigate = useNavigate();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const [searchParams] = useSearchParams();
  const canSave = useCan(`${BOARD_MENU}:${post === null ? 'CREATE' : 'UPDATE'}`);
  const canDelete = useCan(`${BOARD_MENU}:DELETE`);
  // 공개는 수정 권한으로 한다(공개 상태 부품과 같다). 새 글을 만들며 공개하려면 만들기와 수정 권한이 모두 있어야 한다
  const canPublish = useCan(`${BOARD_MENU}:UPDATE`);
  const body = useRef<BodyFieldHandle>(null);
  const [dirty, setDirty] = useState(false);
  const [trashOpen, setTrashOpen] = useState(false);
  const [trashing, setTrashing] = useState(false);
  /** 저장 요청에 실을 AI 도움 기록. AI가 만든 제안을 적용하면 `WRITING`, [AI 표시 제거]를 누르면 `NONE`이다 */
  const [aiChange, setAiChange] = useState<AiAssistChange>(null);
  // 고친 글을 저장하면 이 화면에 머문다. 결과와, 새 글을 만들지 못한 이유는 저장 버튼 아래 상태 줄이 알린다
  const status = useActionStatus();
  const publishAfter = usePublishAfterSave(status);
  const failure = useSaveFailure<Values>({
    status,
    body,
    fields: ['boardId', 'categoryId', 'title', 'pinned', 'locale', 'attachmentFileIds'],
  });
  const leave = useLeaveGuard(dirty);

  const accept = (saved: BoardPostAdmin) => {
    queryClient.setQueryData(editKey(saved.id), saved);
  };
  // 목록에서 게시판을 골라 [새 글]을 눌렀으면 그 게시판에서 시작한다
  const preset = searchParams.get('boardId') ?? '';
  const openBoards = boards.filter((board) => board.open);
  const initialBoard =
    post !== null
      ? String(post.boardId)
      : openBoards.some((board) => String(board.id) === preset)
        ? preset
        : String(openBoards[0]?.id ?? '');

  const form = useForm<Values>({
    initialValues: {
      boardId: initialBoard,
      categoryId: post === null || post.categoryId === null ? NONE : String(post.categoryId),
      title: post?.title ?? '',
      pinned: post?.pinned ?? false,
      locale: post?.locale ?? locales[0] ?? 'ko',
      attachmentFileIds: toAttachments(post?.attachments ?? []),
    },
    validate: (values) => ({
      ...(values.boardId === '' ? { boardId: t('kasl.board.post.error.boardRequired') } : {}),
      ...(values.title.trim() === '' ? { title: t('kasl.board.post.error.titleRequired') } : {}),
    }),
    // 다른 칸이 막히면 본문의 이유도 함께 보인다(빠진 칸을 한 번에). 본문만 막히면 저장할 때 본문 칸이 알린다
    checkBody: () => body.current?.check() ?? true,
    onSubmit: async (values) => {
      const publish = publishAfter.take();
      return failure.run(async () => {
        const request = body.current?.read();
        if (request === null || request === undefined) {
          status.failAtField();
          return;
        }
        const content = {
          boardId: Number(values.boardId),
          categoryId: values.categoryId === NONE ? null : Number(values.categoryId),
          title: values.title.trim(),
          body: request,
          attachmentFileIds: toAttachmentFileIds(values.attachmentFileIds),
          pinned: values.pinned,
          // 바꾼 것이 없으면 보내지 않는다: 서버가 기록을 그대로 둔다
          ...(aiChange === null ? {} : { aiAssist: aiChange }),
        };
        if (post === null) {
          const created = await api.createPost({ ...content, locale: values.locale });
          leave.allowNext();
          // [저장하고 공개]: 만든 뒤 이어서 공개한다. 공개하지 못하면 이유를 알리고 임시 글의 편집 화면으로 간다
          const published =
            publish &&
            (await publishAfter.publish(
              () =>
                api.changePostStatus(created.id, {
                  status: 'PUBLISHED',
                  version: created.version,
                }),
              { keepOnNavigate: true },
            ));
          if (!publish || published) {
            notify(t(published ? 'kasl.board.post.createdPublished' : 'kasl.board.post.created'), {
              keepOnNavigate: true,
            });
          }
          void navigate(boardPostAdminPath(created.id));
        } else {
          const saved = await api.updatePost(post.id, {
            ...content,
            version: body.current?.baseVersion(post.version) ?? post.version,
          });
          accept(saved);
          setDirty(false);
          setAiChange(null);
          const published =
            publish &&
            (await publishAfter.publish(async () => {
              accept(
                await api.changePostStatus(post.id, {
                  status: 'PUBLISHED',
                  version: saved.version,
                }),
              );
            }));
          // 공개하지 못했으면 `publish`가 상태 줄에 이유를 보였다
          if (published)
            status.succeed((time) => kaslT('kasl.content.save.savedAndPublished', { time }));
          else if (!publish) status.succeed();
        }
      });
    },
  });
  const edited =
    <Value,>(onChange: (value: Value) => void) =>
    (value: Value) => {
      onChange(value);
      setDirty(true);
      status.markDirty();
    };
  const boardId = form.field('boardId');
  const categoryId = form.field('categoryId');
  const title = form.field('title');
  const pinned = form.field('pinned');
  const postLocale = form.field('locale');
  const attachments = form.field('attachmentFileIds');
  const board = boards.find((candidate) => String(candidate.id) === boardId.value);
  // 사이트 설정에서 빠진 게시판은 그 게시판에 이미 있는 글에서만 보인다(새로 고를 수 없다)
  const selectable = boards.filter(
    (candidate) => candidate.open || (post !== null && candidate.id === post.boardId),
  );
  const moved = post !== null && boardId.value !== String(post.boardId);

  const moveToTrash = () => {
    if (post === null || trashing) return;
    setTrashing(true);
    api
      .removePost(post.id)
      .then(
        () => {
          leave.allowNext();
          setTrashOpen(false);
          notify(t('kasl.board.post.trashed', { title: post.title }), { keepOnNavigate: true });
          void navigate(BOARD_POSTS_PATH);
        },
        (error: unknown) => {
          showFailure(error);
        },
      )
      .finally(() => {
        setTrashing(false);
      });
  };

  if (post === null && selectable.length === 0) {
    return (
      <>
        <PageHeader title={t('kasl.board.post.new')} />
        <Notice tone="warning" title={t('kasl.board.post.boards.none.title')}>
          {t('kasl.board.post.boards.none.body')}
        </Notice>
      </>
    );
  }

  return (
    <>
      <PageHeader
        title={t(post === null ? 'kasl.board.post.new' : 'kasl.board.post.edit')}
        description={post === null ? t('kasl.board.post.new.description') : undefined}
      />
      <div className="flex flex-col gap-6">
        <AiAssistMark
          saved={post?.aiAssist}
          change={aiChange}
          onChange={edited(setAiChange)}
          canSave={canSave}
        />
        <EditSummary
          status={post?.status}
          scheduledAt={post?.scheduledAt}
          // 새 글의 언어는 아래의 선택 칸이 보인다. 같은 말을 두 번 보이지 않는다
          language={
            post !== null && locales.length > 1 ? languageName(postLocale.value, locale) : undefined
          }
          savedAt={post?.updatedAt}
        />
        {failure.conflict && <ConflictNotice reason={failure.conflictReason} onReload={onReload} />}
        {/* 이미지 설명 칸의 AI 대체 텍스트 제안이 글의 제목을 함께 보낸다(AI 모듈이 있는 사이트만) */}
        <ImageContext value={title.value} target={{ menu: BOARD_MENU, id: post?.id ?? null }}>
          <AdminForm wide onSubmit={form.handleSubmit}>
            <EditLayout
              main={
                <>
                  {/* 어디에 어떤 언어로 올리는 글인지 먼저 정한다: 게시판에 따라 고를 수 있는 분류가 다르다 */}
                  <FieldRow>
                    <SelectField
                      label={t('kasl.board.post.field.board')}
                      width="md"
                      required
                      value={boardId.value}
                      onChange={(value) => {
                        edited(boardId.onChange)(value);
                        // 다른 게시판의 분류는 쓸 수 없다
                        categoryId.onChange(NONE);
                      }}
                      error={boardId.error}
                      inputRef={boardId.inputRef}
                      options={selectable.map((candidate) => ({
                        value: String(candidate.id),
                        label: candidate.open
                          ? candidate.name
                          : t('kasl.board.post.board.closed', { board: candidate.name }),
                      }))}
                    />
                    {board !== undefined && board.categories.length > 0 && (
                      <SelectField
                        label={t('kasl.board.post.field.category')}
                        width="md"
                        value={categoryId.value}
                        onChange={edited(categoryId.onChange)}
                        error={categoryId.error}
                        inputRef={categoryId.inputRef}
                        options={[
                          { value: NONE, label: t('kasl.board.post.category.none') },
                          ...board.categories.map((category) => ({
                            value: String(category.id),
                            label: category.name,
                          })),
                        ]}
                      />
                    )}
                    {post === null && locales.length > 1 && (
                      <SelectField
                        label={t('kasl.board.post.field.locale')}
                        width="md"
                        help={t('kasl.board.post.field.locale.help')}
                        value={postLocale.value}
                        onChange={edited(postLocale.onChange)}
                        error={postLocale.error}
                        inputRef={postLocale.inputRef}
                        options={locales.map((tag) => ({
                          value: tag,
                          label: languageName(tag, locale),
                        }))}
                      />
                    )}
                  </FieldRow>
                  {board?.open === false && (
                    <Notice tone="warning" title={t('kasl.board.post.closed.title')}>
                      {t('kasl.board.post.closed.body')}
                    </Notice>
                  )}
                  {moved && <Notice tone="info">{t('kasl.board.post.moved')}</Notice>}
                  <TextField
                    label={t('kasl.board.post.field.title')}
                    width="wide"
                    autoComplete="off"
                    required
                    maxLength={200}
                    lang={postLocale.value}
                    value={title.value}
                    onChange={edited(title.onChange)}
                    error={title.error}
                    inputRef={title.inputRef}
                  />
                  <BodyField
                    label={t('kasl.board.post.field.body')}
                    required
                    initialValue={post?.body}
                    version={post?.version}
                    handleRef={body}
                    error={failure.bodyError}
                    draftTitle={title.value}
                    onRestoreTitle={edited(title.onChange)}
                    onChange={() => {
                      setDirty(true);
                      status.markDirty();
                    }}
                  />
                  <AttachmentsField
                    label={t('kasl.board.post.field.attachments')}
                    value={attachments.value}
                    onChange={edited(attachments.onChange)}
                    error={attachments.error}
                  />
                </>
              }
              aside={
                <>
                  {post !== null && (
                    <PublishPanel
                      value={post}
                      canUpdate={canSave}
                      dirty={dirty}
                      headingLevel={3}
                      framed={false}
                      onChange={async (request) => {
                        accept(await api.changePostStatus(post.id, request));
                      }}
                      onGoToImages={() => body.current?.goToImageNeedingDescription()}
                      {...(onReload === undefined ? {} : { onReload })}
                      publicHref={publicHref(post)}
                    />
                  )}
                  <CheckboxField
                    label={t('kasl.board.post.field.pinned')}
                    help={t('kasl.board.post.field.pinned.help')}
                    value={pinned.value}
                    onChange={edited(pinned.onChange)}
                    error={pinned.error}
                    inputRef={pinned.inputRef}
                  />
                  {post !== null && <PostCommentStatusSlot type={BOARD_POST_TYPE} id={post.id} />}
                </>
              }
              footer={
                <SaveBar
                  saving={form.submitting}
                  cancelTo={BOARD_POSTS_PATH}
                  canSave={canSave}
                  status={status.state}
                  onChoosePublish={
                    canPublish && (post === null || post.status === 'DRAFT')
                      ? publishAfter.choose
                      : undefined
                  }
                >
                  {post !== null && (
                    <LinkButton to={boardPostPreviewPath(post.id)}>
                      {t('kasl.board.post.action.preview')}
                    </LinkButton>
                  )}
                  {post !== null && canDelete && (
                    <Button
                      variant="danger"
                      className="ml-auto"
                      onClick={() => {
                        setTrashOpen(true);
                      }}
                    >
                      {t('kasl.board.post.action.trash')}
                    </Button>
                  )}
                </SaveBar>
              }
            />
          </AdminForm>
        </ImageContext>
        <WritingAssistSlot
          target={{ menu: BOARD_MENU, id: post?.id ?? null }}
          body={body}
          title={{ value: title.value, apply: edited(title.onChange) }}
          onApplied={() => {
            setAiChange('WRITING');
          }}
        />
        {post !== null && (
          <TranslationPanel type={BOARD_POST_TYPE} id={post.id} version={post.version} />
        )}
      </div>
      <MoveToTrashDialog
        open={trashOpen}
        name={post?.title ?? ''}
        busy={trashing}
        onConfirm={moveToTrash}
        onCancel={() => {
          if (!trashing) setTrashOpen(false);
        }}
      />
      {leave.dialog}
    </>
  );
}
