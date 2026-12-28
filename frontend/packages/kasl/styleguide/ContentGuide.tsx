import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type ReactNode, type RefObject, useRef, useState } from 'react';
import { useParams, useSearchParams } from 'react-router';
import {
  AdminForm,
  type Attachment,
  AttachmentsField,
  BodyField,
  type BodyFieldHandle,
  type BodyView,
  Button,
  ConflictNotice,
  type ContentAttachment,
  DataTable,
  EMPTY_IMAGE_FIELD,
  EmptyState,
  ErrorState,
  type ImageDescriptionView,
  type ImageFieldValue,
  ImageContext,
  ImageSlotField,
  LinkButton,
  ListSearchForm,
  LoadingState,
  MoveToTrashDialog,
  PageHeader,
  PreviewContent,
  type PreviewDocument,
  PreviewFrame,
  PublishPanel,
  type PublishState,
  PublishStatusCell,
  ReorderList,
  SaveBar,
  TRASH_URL,
  TextField,
  announce,
  can,
  imageFieldProblem,
  listUrl,
  toAttachmentFileIds,
  toAttachments,
  toImageRequest,
  useAuth,
  useForm,
  useLeaveGuard,
  useListParams,
  useMe,
  useActionStatus,
  useNotify,
  useShowFailure,
  useReorderSave,
  useSaveFailure,
} from '../src/admin/index.ts';
import { apiKey } from '../src/api/query.ts';
import type { PageResponse } from '../src/api/types.ts';
import { formatDateTime } from '../src/i18n/format.ts';
import { useKaslAdminT } from '../src/admin/messages/index.ts';
import { useBoardAdminT } from '../src/board/admin/messages/index.ts';
import { useLocale } from '../src/i18n/react.tsx';
import type { RenderedHtml } from '../src/api/rendered-html.ts';

/*
 * 콘텐츠 관리 부품의 견본 화면(개발 전용). 가짜 API(`fake-content.ts`)의 견본 게시물·정렬 항목에 이어 실제로 동작한다.
 * - `/content?post=<id>`: 그 견본 게시물의 편집 폼(제목, 본문, 첨부, 저장 줄, 나가기 경고)과 공개 상태 부품
 * - `/content/preview/<id>`: 미리보기 틀과 본문 출력 스타일(`BodyHtml` + `body.css`)
 * E2E(`e2e/content.spec.ts`)가 이 화면을 쓴다.
 */

const POSTS = '/api/admin/example-posts';
const ITEMS = '/api/admin/example-ordered-items';
const LIST_SIZE = 10;
const DEFAULT_POST = 26;

/** 상태별 견본 게시물 (`fake-content.ts`의 `seedPosts`) */
const SAMPLES = [
  { id: 26, label: '임시 글' },
  { id: 25, label: '예약 글' },
  { id: 24, label: '공개 글 (본문 예시)' },
  { id: 21, label: '숨김 글' },
  { id: 23, label: '설명이 필요한 이미지가 있는 글' },
  { id: 22, label: '첨부가 있는 글' },
];

/** 견본 게시물의 관리자 상세 응답 (데모 사이트의 `ExamplePostDetail`) */
interface PostDetail extends PublishState {
  id: number;
  title: string;
  startsOn: string;
  endsOn: string | null;
  venue: string;
  locale: string;
  body: BodyView;
  attachments: ContentAttachment[];
}

interface PostItem {
  id: number;
  title: string;
  status: PublishState['status'];
  scheduledAt: string | null;
  updatedAt: string;
}

interface PostPreview {
  id: number;
  title: string;
  locale: string;
  publishedAt: string | null;
  renderedHtml: RenderedHtml;
  attachments: PreviewDocument[];
}

interface OrderedItem {
  id: number;
  name: string;
  description: string;
  image: ImageDescriptionView | null;
}

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="border-line mb-10 border-b pb-8" data-section={title}>
      <h2 className="mb-4 text-xl font-bold">{title}</h2>
      <div className="flex flex-col gap-6">{children}</div>
    </section>
  );
}

/** 스타일 가이드의 메뉴에는 견본 메뉴가 없어 최고관리자는 따로 본다(서버도 그렇게 판단한다) */
function useCanPost(action: 'UPDATE' | 'DELETE'): boolean {
  const me = useMe();
  return me.superAdmin || can(me, `example-post:${action}`);
}

/* ---------- 편집 폼과 공개 상태 ---------- */

interface Values {
  title: string;
}

interface PostFormProps {
  detail: PostDetail;
  canUpdate: boolean;
  bodyRef: RefObject<BodyFieldHandle | null>;
  onDirty: (dirty: boolean) => void;
  onSaved: (saved: PostDetail) => void;
  onReload: () => void;
}

/** 레시피대로 조립한 편집 폼: 제목 칸, 본문 칸, 첨부 칸, 저장 줄, 나가기 경고, 저장 실패 잇기 */
function PostForm({ detail, canUpdate, bodyRef, onDirty, onSaved, onReload }: PostFormProps) {
  const { client } = useAuth();
  const notify = useNotify();
  const [changed, setChanged] = useState(false);
  const [attachments, setAttachments] = useState<Attachment[]>(() =>
    toAttachments(detail.attachments),
  );
  const status = useActionStatus();
  const failure = useSaveFailure<Values>({ status, body: bodyRef, fields: ['title'] });
  const leave = useLeaveGuard(changed);
  const mark = (dirty: boolean) => {
    setChanged(dirty);
    onDirty(dirty);
  };
  const form = useForm<Values>({
    initialValues: { title: detail.title },
    validate: (values) => (values.title.trim() === '' ? { title: '제목을 입력해 주세요.' } : {}),
    onSubmit: (values) =>
      failure.run(async () => {
        const request = bodyRef.current?.read();
        // 본문 칸이 이유를 보이고 초점을 옮겼다
        if (request === null || request === undefined) {
          status.failAtField();
          return;
        }
        const saved = await client.put<PostDetail>(`${POSTS}/${detail.id}`, {
          title: values.title,
          // 이 화면은 날짜와 장소의 칸을 두지 않는다. 읽은 값을 그대로 돌려보낸다
          startsOn: detail.startsOn,
          endsOn: detail.endsOn,
          venue: detail.venue,
          body: request,
          attachmentFileIds: toAttachmentFileIds(attachments),
          // 탭에 자동 저장한 작성분을 복구했으면 그 작성분의 버전으로 대조받는다
          version: bodyRef.current?.baseVersion(detail.version) ?? detail.version,
        });
        onSaved(saved);
        mark(false);
        status.reset();
        notify('저장했습니다.');
      }),
  });
  const title = form.field('title');

  return (
    <>
      {failure.conflict && (
        <ConflictNotice
          reason={failure.conflictReason}
          onReload={() => {
            failure.clear();
            onReload();
          }}
        />
      )}
      <AdminForm onSubmit={form.handleSubmit} aria-label="행사 안내 편집">
        <TextField
          label="제목"
          autoComplete="off"
          required
          value={title.value}
          onChange={(value) => {
            title.onChange(value);
            mark(true);
          }}
          error={title.error}
          inputRef={title.inputRef}
        />
        <BodyField
          label="본문"
          required
          sectionHeadingLevel={3}
          initialValue={detail.body}
          version={detail.version}
          handleRef={bodyRef}
          error={failure.bodyError}
          onChange={() => {
            mark(true);
          }}
        />
        <AttachmentsField
          label="첨부 파일"
          value={attachments}
          onChange={(next) => {
            setAttachments(next);
            mark(true);
          }}
        />
        <SaveBar saving={form.submitting} cancelTo="/" canSave={canUpdate} status={status.state}>
          <LinkButton to={`/content/preview/${detail.id}`}>미리 보기</LinkButton>
        </SaveBar>
      </AdminForm>
      {leave.dialog}
    </>
  );
}

function PostDemo({ id }: { id: number }) {
  const { client } = useAuth();
  const queryClient = useQueryClient();
  const canUpdate = useCanPost('UPDATE');
  const body = useRef<BodyFieldHandle>(null);
  const [dirty, setDirty] = useState(false);
  /** 최신 내용을 다시 불러올 때마다 올린다. 편집 폼을 새로 만들어 서버의 값으로 채운다 */
  const [reloads, setReloads] = useState(0);
  const url = `${POSTS}/${id}`;
  const post = useQuery({
    queryKey: apiKey(url),
    queryFn: ({ signal }) => client.get<PostDetail>(url, { signal }),
    // 편집 중인 글은 저절로 다시 불러오지 않는다(다른 관리자가 먼저 고친 것은 저장할 때 409로 안다)
    staleTime: Infinity,
    refetchOnWindowFocus: false,
  });

  if (post.isPending) return <LoadingState />;
  if (post.isError) {
    return (
      <ErrorState
        title="글을 불러오지 못했습니다"
        onRetry={() => {
          void post.refetch();
        }}
      />
    );
  }
  const detail = post.data;
  const store = (next: PostDetail) => {
    queryClient.setQueryData(apiKey(url), next);
    void queryClient.invalidateQueries({ queryKey: [POSTS] });
  };
  const reload = () => {
    void post.refetch().then(() => {
      setDirty(false);
      setReloads((count) => count + 1);
    });
  };

  return (
    <div className="grid items-start gap-6 xl:grid-cols-3">
      <div className="flex min-w-0 flex-col gap-4 xl:col-span-2">
        <PostForm
          key={reloads}
          detail={detail}
          canUpdate={canUpdate}
          bodyRef={body}
          onDirty={setDirty}
          onSaved={store}
          onReload={reload}
        />
      </div>
      <PublishPanel
        value={detail}
        canUpdate={canUpdate}
        dirty={dirty}
        headingLevel={3}
        onChange={async (request) => {
          store(await client.post<PostDetail>(`${url}/status`, request));
        }}
        onGoToImages={() => {
          body.current?.goToImageNeedingDescription();
        }}
        onReload={reload}
        publicHref={null}
      />
    </div>
  );
}

/* ---------- 이미지 자리 칸 ---------- */

function ImageSlotDemo() {
  const t = useKaslAdminT();
  const [image, setImage] = useState<ImageFieldValue>(EMPTY_IMAGE_FIELD);
  const [error, setError] = useState<string>();
  const [request, setRequest] = useState('');
  return (
    <>
      {/* 새 게시물을 쓰는 화면처럼 알린다: 대체 텍스트 제안은 그 글을 고칠 권한이 있어야 나온다 */}
      <ImageContext value="행사 안내" target={{ menu: 'board', id: null }}>
        <ImageSlotField
          label="대표 이미지"
          slot="hero"
          value={image}
          error={error}
          onChange={(next) => {
            setImage(next);
            setError(undefined);
            setRequest('');
          }}
        />
      </ImageContext>
      <div>
        <Button
          onClick={() => {
            const problem = imageFieldProblem(image);
            setError(problem === undefined ? undefined : t(problem));
            setRequest(problem === undefined ? JSON.stringify(toImageRequest(image)) : '');
            announce(problem === undefined ? '대표 이미지를 확인했습니다.' : '설명을 고쳐 주세요.');
          }}
        >
          대표 이미지 확인
        </Button>
      </div>
      <p>
        저장 요청에 실을 값:{' '}
        <code data-testid="image-request">{request === '' ? '-' : request}</code>
      </p>
    </>
  );
}

/* ---------- 목록 틀 ---------- */

function ListDemo() {
  const { client } = useAuth();
  const locale = useLocale();
  const boardT = useBoardAdminT();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const canDelete = useCanPost('DELETE');
  const list = useListParams();
  const [target, setTarget] = useState<PostItem | null>(null);
  const [busy, setBusy] = useState(false);
  const url = listUrl(POSTS, { page: list.page, size: LIST_SIZE, q: list.q });
  const posts = useQuery({
    queryKey: apiKey(url),
    queryFn: ({ signal }) => client.get<PageResponse<PostItem>>(url, { signal }),
    placeholderData: (previous) => previous,
  });

  const moveToTrash = () => {
    if (target === null || busy) return;
    setBusy(true);
    client
      .delete(`${POSTS}/${target.id}`)
      .then(
        async () => {
          await Promise.all([
            queryClient.invalidateQueries({ queryKey: [POSTS] }),
            queryClient.invalidateQueries({ queryKey: [TRASH_URL] }),
          ]);
          setTarget(null);
          notify(boardT('kasl.board.post.trashed', { title: target.title }));
        },
        (error: unknown) => {
          showFailure(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <>
      <ListSearchForm label="제목 검색" q={list.q} onSearch={list.setQuery} />
      {posts.isPending && <LoadingState />}
      {posts.isError && (
        <ErrorState
          onRetry={() => {
            void posts.refetch();
          }}
        />
      )}
      {posts.data !== undefined && (
        <DataTable
          caption="행사 안내"
          summary={`모두 ${posts.data.totalItems}건. 최근에 쓴 글부터 보입니다.`}
          columns={[
            { id: 'title', header: '제목', rowHeader: true, cell: (post) => post.title },
            {
              id: 'status',
              header: '공개 상태',
              cell: (post) => (
                <PublishStatusCell status={post.status} scheduledAt={post.scheduledAt} />
              ),
            },
            {
              id: 'updatedAt',
              header: '수정 시각',
              cell: (post) => formatDateTime(post.updatedAt, locale),
            },
          ]}
          rows={posts.data.items}
          getRowId={(post) => String(post.id)}
          getRowName={(post) => post.title}
          rowActions={(post) =>
            canDelete
              ? [
                  {
                    id: 'trash',
                    label: '휴지통으로 옮기기',
                    onSelect: () => {
                      setTarget(post);
                    },
                  },
                ]
              : []
          }
          empty={
            <EmptyState
              title={list.q === '' ? '아직 행사 안내가 없습니다' : '찾는 글이 없습니다'}
              description={list.q === '' ? undefined : '검색어를 바꿔 다시 찾아 주세요.'}
            />
          }
          {...(posts.data.totalPages > 1
            ? {
                pagination: {
                  page: posts.data.page,
                  pageCount: posts.data.totalPages,
                  onPageChange: list.setPage,
                },
              }
            : {})}
        />
      )}
      <MoveToTrashDialog
        open={target !== null}
        name={target?.title ?? ''}
        busy={busy}
        onConfirm={moveToTrash}
        onCancel={() => {
          if (!busy) setTarget(null);
        }}
      />
    </>
  );
}

/* ---------- 순서 저장 ---------- */

function OrderDemo() {
  const { client } = useAuth();
  const queryClient = useQueryClient();
  const items = useQuery({
    queryKey: apiKey(ITEMS),
    queryFn: ({ signal }) => client.get<OrderedItem[]>(ITEMS, { signal }),
  });
  const order = useReorderSave({
    items: items.data ?? [],
    getId: (item: OrderedItem) => item.id,
    save: (ids) => client.put(`${ITEMS}/order`, { ids }),
    onSettled: () => queryClient.invalidateQueries({ queryKey: apiKey(ITEMS) }),
  });

  if (items.isPending) return <LoadingState />;
  if (items.isError) {
    return (
      <ErrorState
        onRetry={() => {
          void items.refetch();
        }}
      />
    );
  }
  return (
    <>
      <p className="text-text-muted">
        옮기는 즉시 화면의 순서가 바뀌고 서버에 저장합니다. 저장하지 못하면 원래 순서로 되돌립니다.
      </p>
      <ReorderList
        label="사업 순서"
        items={order.items}
        getId={(item) => String(item.id)}
        getName={(item) => item.name}
        onReorder={order.reorder}
      />
      <p role="status">{order.saving ? '순서를 저장하는 중입니다.' : ''}</p>
    </>
  );
}

/* ---------- 화면 ---------- */

/** 콘텐츠 관리 부품 견본 (`/content`) */
export function ContentGuide() {
  const [params] = useSearchParams();
  const postId = Math.floor(Number(params.get('post') ?? DEFAULT_POST)) || DEFAULT_POST;
  return (
    <>
      <PageHeader
        title="콘텐츠 부품"
        description="사이트 기능의 관리자 화면이 조립해 쓰는 부품입니다. 가짜 API의 행사 안내와 사업 분야에 이어져 있습니다."
      />
      <Section title="편집 폼과 공개 상태">
        <nav aria-label="글 고르기">
          <ul className="flex flex-wrap gap-2">
            {SAMPLES.map((sample) => (
              <li key={sample.id}>
                <LinkButton to={`/content?post=${sample.id}`} size="sm">
                  {sample.label}
                </LinkButton>
              </li>
            ))}
          </ul>
        </nav>
        <p>{`지금 고른 글: ${postId}번`}</p>
        <PostDemo key={postId} id={postId} />
      </Section>
      <Section title="이미지 자리 칸">
        <ImageSlotDemo />
      </Section>
      <Section title="목록 틀">
        <ListDemo />
      </Section>
      <Section title="순서 저장">
        <OrderDemo />
      </Section>
    </>
  );
}

/** 미리보기 틀과 본문 출력 스타일의 견본 (`/content/preview/:id`) */
export function ContentPreview() {
  const { client } = useAuth();
  const id = Number(useParams()['id']);
  const previewUrl = `${POSTS}/${id}/preview`;
  const preview = useQuery({
    queryKey: apiKey(previewUrl),
    queryFn: ({ signal }) => client.get<PostPreview>(previewUrl, { signal }),
    // 미리보기는 열 때마다 새로 받는다(이미지·첨부의 주소가 임시 주소다)
    gcTime: 0,
  });
  const detail = useQuery({
    queryKey: apiKey(`${POSTS}/${id}`),
    queryFn: ({ signal }) => client.get<PostDetail>(`${POSTS}/${id}`, { signal }),
  });

  if (preview.isPending || detail.isPending) return <LoadingState />;
  if (preview.isError || detail.isError) {
    return (
      <>
        <PageHeader title="미리 보기" />
        <ErrorState
          title="미리 보기를 불러오지 못했습니다"
          onRetry={() => {
            void preview.refetch();
            void detail.refetch();
          }}
        />
        <LinkButton to="/content">콘텐츠 부품으로 돌아가기</LinkButton>
      </>
    );
  }
  const { title, renderedHtml, publishedAt, attachments, locale } = preview.data;
  return (
    <PreviewFrame
      editTo={`/content?post=${id}`}
      status={detail.data.status}
      onRefresh={() => {
        void preview.refetch();
      }}
    >
      <PreviewContent
        title={title}
        renderedHtml={renderedHtml}
        publishedAt={publishedAt}
        attachments={attachments}
        {...(locale === 'ko' ? {} : { lang: locale })}
      />
    </PreviewFrame>
  );
}
