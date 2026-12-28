import {
  ADMIN_MAIN_ID,
  AdminForm,
  type AiAssistChange,
  AiAssistMark,
  type Attachment,
  AttachmentsField,
  BodyField,
  type BodyFieldHandle,
  Button,
  ConflictNotice,
  EditLayout,
  EditSummary,
  ErrorState,
  FieldRow,
  LinkButton,
  LoadingState,
  MoveToTrashDialog,
  PageHeader,
  PostCommentStatusSlot,
  PublishPanel,
  SaveBar,
  ImageContext,
  SelectField,
  TagsField,
  TextField,
  TranslationPanel,
  WritingAssistSlot,
  publicContentPath,
  focusByCode,
  toAttachmentFileIds,
  toAttachments,
  useCan,
  useForm,
  useLeaveGuard,
  useReloadLatest,
  useNotify,
  useShowFailure,
  useActionStatus,
  usePublishAfterSave,
  useSaveFailure,
  useKaslAdminT,
} from '@isaacwell/kasl/admin';
import { apiKey, isLoadFailed } from '@isaacwell/kasl/api';
import { useLocale, useT } from '@isaacwell/kasl/headless';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useRef, useState } from 'react';
import { useNavigate, useParams } from 'react-router';
import { siteConfig } from '../../../generated/build-settings.ts';
import { i18n } from '../../../i18n.ts';
import { examplePostPublicPath } from '../api.ts';
import type { ExamplePost } from '../types.ts';
import {
  EXAMPLE_POSTS_PATH,
  examplePostPath,
  examplePostPreviewPath,
  examplePostUrl,
  useExamplePostApi,
} from './api.ts';
import { languageName } from './ExamplePostAdminListPage.tsx';

/**
 * 편집 화면이 글을 읽는 방식: 열 때마다 새로 받고(`gcTime: 0`), 편집하는 동안에는 뒤에서 다시 받지 않는다(`staleTime`).
 * 뒤에서 다시 받으면 화면이 읽은 `version`이 사용자 모르게 최신으로 바뀌어, 다른 사람의 수정을 덮어쓰게 된다.
 * 그래서 쿼리 키도 편집 화면만의 것을 쓴다(같은 글을 읽는 다른 화면의 조회와 섞이지 않게).
 */
const EDIT_QUERY = { staleTime: Infinity, gcTime: 0 } as const;
/** 행사 장소의 최대 글자 수. 서버(`ExamplePostDtos.MAX_VENUE_LENGTH`)와 같다 */
const MAX_VENUE_LENGTH = 100;
const editKey = (id: number) => [...apiKey(examplePostUrl(id)), 'edit'] as const;

/**
 * 견본 게시물 만들기(`/example-posts/new`)와 편집(`/example-posts/:id`).
 * 글을 불러온 뒤에 폼을 그린다. [최신 내용 다시 불러오기]를 누르면 다시 받아 폼을 새로 만든다.
 */
export function ExamplePostAdminEditPage() {
  const reloadLatest = useReloadLatest();
  const api = useExamplePostApi();
  const params = useParams();
  const id = params['id'] === undefined ? null : Number(params['id']);
  const [reloads, setReloads] = useState(0);
  const post = useQuery({
    queryKey: editKey(id ?? 0),
    queryFn: ({ signal }) => api.get(id ?? 0, { signal }),
    enabled: id !== null,
    ...EDIT_QUERY,
  });

  // 다시 불러오면 누른 버튼(안내 상자)이 사라진다. 초점을 본문으로 옮긴다
  useEffect(() => {
    const main = document.getElementById(ADMIN_MAIN_ID);
    if (reloads > 0 && main !== null) focusByCode(main);
  }, [reloads]);

  if (id === null) return <ExamplePostForm key="new" post={null} />;
  if (post.isPending) return <LoadingState />;
  if (isLoadFailed(post)) {
    return (
      <ErrorState
        error={post.error}
        onRetry={() => void post.refetch()}
        backTo={EXAMPLE_POSTS_PATH}
      />
    );
  }
  return (
    <ExamplePostForm
      key={`${id}:${reloads}`}
      post={post.data}
      onReload={() => {
        reloadLatest(post, () => {
          setReloads((count) => count + 1);
        });
      }}
    />
  );
}

/** 폼의 값. 키는 요청의 필드 이름과 같게 둔다: 서버가 돌려준 칸 오류(`errors[].field`)가 그 칸에 붙는다 */
interface Values {
  title: string;
  locale: string;
  attachmentFileIds: Attachment[];
  tags: string[];
  /** 행사 시작일·종료일(`YYYY-MM-DD`). 종료일이 빈 글이면 하루 행사다 */
  startsOn: string;
  endsOn: string;
  venue: string;
}

interface ExamplePostFormProps {
  /** 편집할 글. 새 글이면 null */
  post: ExamplePost | null;
  onReload?: () => void;
}

function ExamplePostForm({ post, onReload }: ExamplePostFormProps) {
  const t = useT(i18n);
  const kaslT = useKaslAdminT();
  const locale = useLocale();
  const api = useExamplePostApi();
  const navigate = useNavigate();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const canSave = useCan(post === null ? 'example-post:CREATE' : 'example-post:UPDATE');
  const canDelete = useCan('example-post:DELETE');
  // 공개는 수정 권한으로 한다(공개 상태 부품과 같다)
  const canPublish = useCan('example-post:UPDATE');
  /** [저장하고 공개]: 누른 버튼을 기억했다가 저장한 뒤 이어서 공개한다 */
  const body = useRef<BodyFieldHandle>(null);
  /** 저장하지 않은 변경이 있는지. 칸을 고칠 때 켜고 저장하면 끈다 */
  const [dirty, setDirty] = useState(false);
  const [trashOpen, setTrashOpen] = useState(false);
  const [trashing, setTrashing] = useState(false);
  /** 저장 요청에 실을 AI 도움 기록. AI가 만든 제안을 적용하면 `WRITING`, [AI 표시 제거]를 누르면 `NONE`이다 */
  const [aiChange, setAiChange] = useState<AiAssistChange>(null);
  /** 저장 버튼 아래 상태 줄. 고친 글을 저장하면 이 화면에 머물고 결과를 여기에 보인다. 저장하지 못한 이유도 여기에 보인다 */
  const status = useActionStatus();
  const publishAfter = usePublishAfterSave(status);
  const failure = useSaveFailure<Values>({
    status,
    body,
    fields: ['title', 'locale', 'attachmentFileIds', 'tags', 'startsOn', 'endsOn', 'venue'],
  });
  const leave = useLeaveGuard(dirty);

  /** 서버가 돌려준 새 값(저장, 공개 상태 변경)을 화면의 글로 삼는다 */
  const accept = (saved: ExamplePost) => {
    queryClient.setQueryData(editKey(saved.id), saved);
  };

  const form = useForm<Values>({
    initialValues: {
      title: post?.title ?? '',
      locale: post?.locale ?? siteConfig.i18n.defaultLocale,
      attachmentFileIds: toAttachments(post?.attachments ?? []),
      tags: post?.tags ?? [],
      startsOn: post?.startsOn ?? '',
      endsOn: post?.endsOn ?? '',
      venue: post?.venue ?? '',
    },
    validate: (values) => {
      const errors: { -readonly [Name in keyof Values]?: string } = {};
      if (values.title.trim() === '') errors.title = t('site.example-post.field.title.required');
      if (values.startsOn === '') {
        errors.startsOn = t('site.example-post.field.startsOn.required');
      } else if (values.endsOn !== '' && values.endsOn < values.startsOn) {
        // `YYYY-MM-DD`는 글자 순서가 날짜 순서다
        errors.endsOn = t('site.example-post.field.endsOn.beforeStart');
      }
      if (values.venue.trim() === '') errors.venue = t('site.example-post.field.venue.required');
      return errors;
    },
    // 막힌 칸이 있으면 본문의 이유도 함께 보인다(빠진 칸을 한 번에). 본문만 막히면 저장할 때 본문 칸이 알린다
    checkBody: () => body.current?.check() ?? true,
    onSubmit: async (values) => {
      const publish = publishAfter.take();
      return failure.run(async () => {
        const request = body.current?.read();
        // 본문을 저장할 수 없으면 본문 칸이 이유를 보이고 초점을 옮겼다
        if (request === null || request === undefined) {
          status.failAtField();
          return;
        }
        const content = {
          title: values.title.trim(),
          body: request,
          attachmentFileIds: toAttachmentFileIds(values.attachmentFileIds),
          // 태그는 서버가 정규화한다(앞뒤 공백, 대소문자를 가리지 않는 중복)
          tags: values.tags,
          startsOn: values.startsOn,
          endsOn: values.endsOn === '' ? null : values.endsOn,
          venue: values.venue.trim(),
          // 바꾼 것이 없으면 보내지 않는다: 서버가 AI 도움 기록을 그대로 둔다
          ...(aiChange === null ? {} : { aiAssist: aiChange }),
        };
        if (post === null) {
          // 새 글은 임시 상태다. [저장하고 공개]를 눌렀으면 이어서 공개한다
          const created = await api.create({ ...content, locale: values.locale });
          leave.allowNext();
          const published =
            publish &&
            (await publishAfter.publish(
              () => api.changeStatus(created.id, { status: 'PUBLISHED', version: created.version }),
              { keepOnNavigate: true },
            ));
          if (!publish || published) {
            notify(
              t(published ? 'site.example-post.createdPublished' : 'site.example-post.created'),
              { keepOnNavigate: true },
            );
          }
          void navigate(examplePostPath(created.id));
        } else {
          const saved = await api.update(post.id, {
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
                await api.changeStatus(post.id, { status: 'PUBLISHED', version: saved.version }),
              );
            }));
          if (published) {
            status.succeed((time) => kaslT('kasl.content.save.savedAndPublished', { time }));
          } else if (!publish) {
            status.succeed();
          }
          // 저장했지만 공개하지 못했으면 `publish`가 상태 줄에 이유를 보였다
        }
      });
    },
  });
  /** 칸을 고치면 "저장하지 않은 변경 있음"으로 둔다 */
  const edited =
    <Value,>(onChange: (value: Value) => void) =>
    (value: Value) => {
      onChange(value);
      setDirty(true);
      status.markDirty();
    };
  const title = form.field('title');
  const postLocale = form.field('locale');
  const attachments = form.field('attachmentFileIds');
  const tags = form.field('tags');
  const startsOn = form.field('startsOn');
  const endsOn = form.field('endsOn');
  const venue = form.field('venue');

  const moveToTrash = () => {
    if (post === null || trashing) return;
    setTrashing(true);
    api
      .remove(post.id)
      .then(
        () => {
          leave.allowNext();
          setTrashOpen(false);
          notify(t('site.example-post.trashed', { title: post.title }), { keepOnNavigate: true });
          void navigate(EXAMPLE_POSTS_PATH);
        },
        (error: unknown) => {
          showFailure(error);
        },
      )
      .finally(() => {
        setTrashing(false);
      });
  };

  return (
    <>
      <PageHeader
        title={post === null ? t('site.example-post.new') : t('site.example-post.edit')}
        description={post === null ? t('site.example-post.new.description') : undefined}
      />
      <div className="flex flex-col gap-6">
        <AiAssistMark
          saved={post?.aiAssist}
          change={aiChange}
          onChange={edited(setAiChange)}
          canSave={canSave}
        />
        {/* 맨 위 요약 줄: 상태 · 언어 · 마지막 저장 시각 */}
        <EditSummary
          status={post?.status}
          scheduledAt={post?.scheduledAt}
          language={
            // 새 글의 언어는 아래의 선택 칸이 보인다. 같은 말을 두 번 보이지 않는다
            post !== null && siteConfig.i18n.locales.length > 1
              ? languageName(postLocale.value, locale)
              : undefined
          }
          savedAt={post?.updatedAt}
        />
        {failure.conflict && <ConflictNotice reason={failure.conflictReason} onReload={onReload} />}
        {/* 이미지 설명 칸의 AI 대체 텍스트 제안이 글의 제목을 함께 보낸다(AI 모듈이 있는 사이트만) */}
        <ImageContext value={title.value} target={{ menu: 'example-post', id: post?.id ?? null }}>
          {/* 두 단 배치: 본문 단(내용 칸)과 게시 설정 단. 자리가 64rem보다 좁으면 한 단이다 */}
          <AdminForm wide onSubmit={form.handleSubmit}>
            <EditLayout
              main={
                <>
                  {post === null && (
                    <SelectField
                      label={t('site.example-post.field.locale')}
                      width="md"
                      help={t('site.example-post.field.locale.help')}
                      value={postLocale.value}
                      onChange={edited(postLocale.onChange)}
                      error={postLocale.error}
                      inputRef={postLocale.inputRef}
                      options={siteConfig.i18n.locales.map((tag) => ({
                        value: tag,
                        label: languageName(tag, locale),
                      }))}
                    />
                  )}
                  <TextField
                    label={t('site.example-post.field.title')}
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
                  {/* 행사 날짜와 장소: 기본 게시판에 없는 이 기능만의 칸 */}
                  <FieldRow>
                    <TextField
                      label={t('site.example-post.field.startsOn')}
                      type="date"
                      width="sm"
                      autoComplete="off"
                      required
                      value={startsOn.value}
                      onChange={edited(startsOn.onChange)}
                      error={startsOn.error}
                      inputRef={startsOn.inputRef}
                    />
                    <TextField
                      label={t('site.example-post.field.endsOn')}
                      help={t('site.example-post.field.endsOn.help')}
                      type="date"
                      width="sm"
                      autoComplete="off"
                      value={endsOn.value}
                      onChange={edited(endsOn.onChange)}
                      error={endsOn.error}
                      inputRef={endsOn.inputRef}
                    />
                  </FieldRow>
                  <TextField
                    label={t('site.example-post.field.venue')}
                    autoComplete="off"
                    required
                    maxLength={MAX_VENUE_LENGTH}
                    lang={postLocale.value}
                    value={venue.value}
                    onChange={edited(venue.onChange)}
                    error={venue.error}
                    inputRef={venue.inputRef}
                  />
                  <BodyField
                    label={t('site.example-post.field.body')}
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
                    label={t('site.example-post.field.attachments')}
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
                        accept(await api.changeStatus(post.id, request));
                      }}
                      onGoToImages={() => body.current?.goToImageNeedingDescription()}
                      {...(onReload === undefined ? {} : { onReload })}
                      publicHref={publicContentPath(
                        examplePostPublicPath(post.id),
                        post.locale,
                        siteConfig.i18n.defaultLocale,
                      )}
                    />
                  )}
                  {/* 태그: 입력 제안은 이 종류·언어의 글에 쓰인 태그다(KASL 콤보 상자) */}
                  <TagsField
                    label={t('site.example-post.field.tags')}
                    type="example-post"
                    locale={postLocale.value}
                    value={tags.value}
                    onChange={edited(tags.onChange)}
                    error={tags.error}
                  />
                  {/* 글 단위 댓글 상태와 [댓글 닫기]. 댓글 모듈이 없거나 권한이 없으면 아무것도 그리지 않는다 */}
                  {post !== null && <PostCommentStatusSlot type="example-post" id={post.id} />}
                </>
              }
              footer={
                <SaveBar
                  saving={form.submitting}
                  cancelTo={EXAMPLE_POSTS_PATH}
                  canSave={canSave}
                  status={status.state}
                  onChoosePublish={
                    canPublish && (post === null || post.status === 'DRAFT')
                      ? publishAfter.choose
                      : undefined
                  }
                >
                  {post !== null && (
                    <LinkButton to={examplePostPreviewPath(post.id)}>
                      {t('site.example-post.action.preview')}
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
                      {t('site.example-post.action.trash')}
                    </Button>
                  )}
                </SaveBar>
              }
            />
          </AdminForm>
        </ImageContext>
        {/* AI 모듈이 있는 사이트에서만 보인다. 제안은 [적용]을 눌러야 글에 들어간다 */}
        <WritingAssistSlot
          target={{ menu: 'example-post', id: post?.id ?? null }}
          body={body}
          title={{ value: title.value, apply: edited(title.onChange) }}
          onApplied={() => {
            setAiChange('WRITING');
          }}
        />
        {/* 언어판: 같은 묶음의 번역과 "번역 만들기". 언어가 하나뿐인 사이트에서는 보이지 않는다 */}
        {post !== null && (
          <TranslationPanel type="example-post" id={post.id} version={post.version} />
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
