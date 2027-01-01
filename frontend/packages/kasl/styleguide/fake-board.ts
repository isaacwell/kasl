import {
  type ContentRequest,
  type ContentState,
  type FakeAiAssist,
  type FakeTranslatable,
  type FakeTranslationSource,
  type ImageDescription,
  type TrashSource,
  claimAiAssist,
  descriptionRequired,
  iso,
  localeOf,
  publicAiAssist,
  publicLocale,
  readAttachments,
  renderBody,
  requirePermission,
  requireText,
  saveBody,
  sentVersion,
  signedUrl,
} from './fake-content.ts';
import {
  Problem,
  type Reply,
  STALE_VERSION,
  conflict,
  fieldError,
  notFound,
  paged,
} from './fake-http.ts';
import type { components } from '../src/board/generated/schema.ts';
import { rendered } from './rendered-html.ts';

/** 응답의 모양은 백엔드 명세에서 만든 타입으로 검사한다: 가짜가 실제와 벌어지면 컴파일되지 않는다 */
type Api = components['schemas'];

/**
 * 가짜 API 가운데 기본 게시판(선택 모듈 `kasl-board`): 게시판의 설명과 분류, 게시글, 공개 API.
 *
 * 응답의 모양(경로, 상태 코드, `code`, `errors[].field`, 문구)은 백엔드에 맞췄다:
 * `BoardAdminController`·`BoardService`, `BoardPostAdminController`·`BoardPostService`, `BoardPublicController`.
 * 본문과 첨부, 공개 상태의 규칙은 견본 게시물(`fake-content.ts`)과 같은 함수를 쓴다.
 * 흉내만 내는 것: 조회수(게시글은 세지 않는다), 감사 기록. 번역 묶음은 `fake-ai.ts`가 `boardTranslations`로 잇는다.
 * 게시판의 주소·이름·순서는 사이트 설정(`kasl.board.boards`)의 값이라 처음 상태에 적어 두고 API로는 바꾸지 않는다.
 * 설명·분류 이름은 언어별 값이 있고, 기본 언어는 `ko`다(가짜 사이트의 언어는 `ko`, `en`).
 */

const DAY = 24 * 60 * 60 * 1000;
const BOARD_MENU = 'board';
const SETTINGS_MENU = 'board-settings';
/** 휴지통의 종류 이름 (`BoardFeature.POST_TYPE`) */
export const BOARD_POST_TYPE = 'board-post';
const STATUSES = ['DRAFT', 'SCHEDULED', 'PUBLISHED', 'HIDDEN'];
type Status = 'DRAFT' | 'SCHEDULED' | 'PUBLISHED' | 'HIDDEN';

/** 가짜 사이트의 기본 언어와 다른 언어 (`KaslLocales`) */
const DEFAULT_LOCALE = 'ko';
const OTHER_LOCALES = ['en'];

interface FakeCategory {
  id: number;
  /** 기본 언어 이름 */
  name: string;
  /** 다른 언어의 이름(넣은 언어만) */
  names: Record<string, string>;
}

interface FakeBoard {
  id: number;
  slug: string;
  /** 사이트 설정에 적은 이름(언어 → 이름) */
  names: Record<string, string>;
  /** 사이트 설정에 있는 게시판인지. 아니면 글이 방문자에게 보이지 않는다 */
  open: boolean;
  /** 기본 언어의 설명 */
  description: string;
  /** 다른 언어의 설명(넣은 언어만) */
  descriptions: Record<string, string>;
  categories: FakeCategory[];
  updatedAt: number;
  version: number;
}

interface FakeBoardPost {
  id: number;
  boardId: number;
  categoryId: number | null;
  title: string;
  pinned: boolean;
  locale: string;
  status: Status;
  publishedAt: number | null;
  scheduledAt: number | null;
  html: string;
  images: ImageDescription[];
  attachments: string[];
  updatedAt: number;
  version: number;
  deletedAt: number | null;
  /** 번역 묶음. 번역이 없으면 비어 있다 */
  groupId?: string | null;
  /** AI 도움 기록 (`kasl.ai_assist`) */
  aiAssist?: FakeAiAssist | null;
}

export interface BoardState {
  boards: FakeBoard[];
  nextCategoryId: number;
  posts: FakeBoardPost[];
  nextPostId: number;
}

/** `FakeWorldPatch` 가운데 게시판 쪽 항목 */
export interface FakeBoardPatch {
  /** 게시판과 글을 모두 비운다(빈 목록 화면) */
  boards?: 'empty';
  /** 다른 관리자가 그 게시판을 먼저 고친 상황(버전이 올라간다) */
  touchBoard?: number;
  /** 다른 관리자가 그 게시글을 먼저 고친 상황(버전이 올라간다) */
  touchBoardPost?: number;
  /** 공개된 게시글을 첫 게시판에 이만큼 더 만든다(쪽 나눔을 보려고) */
  extraBoardPosts?: number;
  /** 사이트 설정에서 그 게시판을 뺀 상황(글은 남고 방문자에게 보이지 않는다) */
  closeBoard?: number;
}

/** 다른 영역과 잇는 것: 글을 다른 게시판으로 옮겨 주소가 바뀌면 옛 주소 연결을 남긴다 (`Redirects.moved`) */
export interface BoardHost {
  moved: (oldPath: string, newPath: string, prefix: boolean) => void;
}

/** 데모 사이트의 게시판(`application.yaml`의 `kasl.board.boards`)과 그 글의 제목. 나머지 값은 아래의 처음 상태와 같다 */
const DEMO_BOARDS: Readonly<Record<number, Pick<FakeBoard, 'slug' | 'names'>>> = {
  2: { slug: 'press', names: { ko: '보도자료', en: 'Press releases' } },
  3: { slug: 'library', names: { ko: '자료실', en: 'Resources' } },
};
const DEMO_TITLES: Readonly<Record<number, string>> = {
  9: '기업 교육 과정을 새로 열었습니다',
  10: '숨긴 보도자료',
  11: '경영 자문 서비스 안내',
};

/** 처음 상태. 데모 사이트(`demo`)는 게시판의 주소와 이름이 그 사이트의 설정과 같다 */
export function createBoard(now: number = Date.now(), demo = false): BoardState {
  const state = createDefaultBoard(now);
  if (!demo) return state;
  return {
    ...state,
    boards: state.boards.map((board) => ({ ...board, ...DEMO_BOARDS[board.id] })),
    posts: state.posts.map((post) => {
      const title = DEMO_TITLES[post.id];
      return title === undefined ? post : { ...post, title, html: `<p>${title}의 본문입니다.</p>` };
    }),
  };
}

function createDefaultBoard(now: number): BoardState {
  const post = (
    id: number,
    boardId: number,
    title: string,
    change: Partial<FakeBoardPost> = {},
  ): FakeBoardPost => ({
    id,
    boardId,
    categoryId: null,
    title,
    pinned: false,
    locale: 'ko',
    status: 'PUBLISHED',
    publishedAt: now - (30 - id) * DAY,
    scheduledAt: null,
    html: `<p>${title}의 본문입니다.</p><p>문의: office@example.org</p>`,
    images: [],
    attachments: [],
    updatedAt: now - (30 - id) * DAY,
    version: 0,
    deletedAt: null,
    ...change,
  });
  return {
    boards: [
      {
        id: 1,
        slug: 'notice',
        names: { ko: '공지사항', en: 'Notices' },
        open: true,
        description: '재단의 새 소식과 안내를 올립니다.',
        descriptions: { en: 'News and announcements from us.' },
        categories: [
          { id: 1, name: '안내', names: { en: 'Information' } },
          { id: 2, name: '행사', names: { en: 'Events' } },
        ],
        updatedAt: now - 60 * DAY,
        version: 1,
      },
      {
        id: 2,
        slug: 'free',
        names: { ko: '자유게시판', en: 'Free board' },
        open: true,
        description: '',
        descriptions: {},
        categories: [],
        updatedAt: now - 50 * DAY,
        version: 0,
      },
      {
        id: 3,
        slug: 'archive',
        names: { ko: '자료실', en: 'Downloads' },
        open: true,
        description: '서식과 자료를 내려받을 수 있습니다.',
        // 영어 설명이 없다: 영어 화면에서는 기본 언어의 설명이 보인다
        descriptions: {},
        categories: [{ id: 3, name: '서식', names: {} }],
        updatedAt: now - 40 * DAY,
        version: 0,
      },
    ],
    nextCategoryId: 4,
    posts: [
      post(1, 1, '홈페이지를 새로 열었습니다', { categoryId: 1 }),
      post(2, 1, '봄 행사 참가 신청 안내', { categoryId: 2 }),
      post(3, 1, '시설 이용 시간 변경', { categoryId: 1 }),
      post(4, 1, '이용 수칙 안내', { categoryId: 1, pinned: true }),
      post(5, 1, '여름 강좌 일정', { categoryId: 2, status: 'DRAFT', publishedAt: null }),
      post(6, 1, '가을 음악회 예고', {
        categoryId: 2,
        status: 'SCHEDULED',
        publishedAt: null,
        scheduledAt: now + 5 * DAY,
      }),
      post(7, 1, '분류 없는 공지'),
      post(8, 1, 'Opening hours', { locale: 'en' }),
      post(9, 2, '첫 글을 남깁니다'),
      post(10, 2, '숨긴 글', { status: 'HIDDEN' }),
      post(11, 2, '둘째 글을 남깁니다'),
      post(12, 3, '신청서 서식', { categoryId: 3, attachments: ['f_2'] }),
    ],
    nextPostId: 13,
  };
}

export function applyBoardPatch(state: BoardState, patch: FakeBoardPatch): void {
  const now = Date.now();
  if (patch.boards === 'empty') {
    state.boards = [];
    state.posts = [];
  }
  if (patch.touchBoard !== undefined) {
    const board = state.boards.find((candidate) => candidate.id === patch.touchBoard);
    if (board !== undefined) board.version += 1;
  }
  if (patch.touchBoardPost !== undefined) {
    const post = state.posts.find((candidate) => candidate.id === patch.touchBoardPost);
    if (post !== undefined) post.version += 1;
  }
  const first = state.boards[0];
  for (let index = 0; index < (patch.extraBoardPosts ?? 0) && first !== undefined; index += 1) {
    const id = state.nextPostId;
    state.nextPostId += 1;
    state.posts.push({
      id,
      boardId: first.id,
      categoryId: null,
      title: `지난 공지 ${index + 1}`,
      pinned: false,
      locale: 'ko',
      status: 'PUBLISHED',
      publishedAt: now - (100 + index) * DAY,
      scheduledAt: null,
      html: `<p>지난 공지 ${index + 1}번의 본문입니다.</p>`,
      images: [],
      attachments: [],
      updatedAt: now - (100 + index) * DAY,
      version: 0,
      deletedAt: null,
    });
  }
  const closed = state.boards.find((board) => board.id === patch.closeBoard);
  if (closed !== undefined) {
    closed.open = false;
    // 설정에서 빠진 게시판은 관리자 목록의 끝에 온다
    state.boards = [...state.boards.filter((board) => board !== closed), closed];
  }
}

/** 휴지통에 든 게시글을 코어의 휴지통 화면에 내놓는다 */
export function boardTrash(state: BoardState): TrashSource {
  return {
    type: BOARD_POST_TYPE,
    label: '게시글',
    menu: BOARD_MENU,
    items: () =>
      state.posts
        .filter((post) => post.deletedAt !== null)
        .map((post) => ({
          type: BOARD_POST_TYPE,
          id: post.id,
          title: post.title,
          locale: post.locale,
          publishable: true,
          deletedAt: post.deletedAt ?? 0,
          restore: () => {
            post.deletedAt = null;
            post.version += 1;
          },
          purge: () => {
            state.posts = state.posts.filter((candidate) => candidate !== post);
          },
        })),
  };
}

const live = (state: BoardState) => state.posts.filter((post) => post.deletedAt === null);
/** 이름 (`DeclaredBoards.nameOf`). 설정에서 빠진 게시판은 주소 이름으로 보인다 */
const nameOf = (board: FakeBoard, locale: string) =>
  board.open ? (board.names[locale] ?? board.slug) : board.slug;
const listPath = (slug: string) => `/boards/${slug}`;

/** 그 언어의 분류 이름. 없으면 기본 언어 이름이고 `locale`이 그 이름의 언어다 (`BoardCategoryView`) */
function categoryView(category: FakeCategory, locale: string): Api['BoardCategoryView'] {
  const name = category.names[locale];
  return name === undefined
    ? { id: category.id, name: category.name, locale: DEFAULT_LOCALE }
    : { id: category.id, name, locale };
}

function categoryOfPost(
  state: BoardState,
  post: FakeBoardPost,
  locale: string,
): Api['BoardCategoryView'] | null {
  const board = state.boards.find((candidate) => candidate.id === post.boardId);
  const category = board?.categories.find((item) => item.id === post.categoryId);
  return category === undefined ? null : categoryView(category, locale);
}

/** 그 언어의 게시판 (`BoardView`). 설명은 없으면 기본 언어의 값이고 그 언어를 싣는다 */
function boardView(board: FakeBoard, locale: string): Api['BoardView'] {
  const description = locale === DEFAULT_LOCALE ? undefined : board.descriptions[locale];
  return {
    id: board.id,
    slug: board.slug,
    name: nameOf(board, locale),
    nameLocale: locale,
    description: description ?? board.description,
    descriptionLocale: description === undefined ? DEFAULT_LOCALE : locale,
    categories: board.categories.map((category) => categoryView(category, locale)),
  };
}

function boardAdminView(state: BoardState, board: FakeBoard): Api['BoardAdminView'] {
  return {
    id: board.id,
    slug: board.slug,
    name: nameOf(board, DEFAULT_LOCALE),
    open: board.open,
    description: board.description,
    descriptions: board.descriptions,
    // 분류별 글 수는 휴지통의 글을 세지 않는다
    categories: board.categories.map((category) => ({
      ...category,
      postCount: live(state).filter((post) => post.categoryId === category.id).length,
    })),
    postCount: live(state).filter((post) => post.boardId === board.id).length,
    updatedAt: iso(board.updatedAt),
    version: board.version,
  };
}

/* ---------- 게시판의 설명과 분류 ---------- */

/** 이름이 같은지 비교할 형태: 앞뒤 공백, 유니코드 정규화, 대소문자를 무시한다 (`BoardService.comparable`) */
const comparable = (name: string) => name.trim().normalize('NFC').toLowerCase();

const objectOf = (value: unknown): Record<string, unknown> =>
  typeof value === 'object' && value !== null ? (value as Record<string, unknown>) : {};

/** 다른 언어의 값을 받는다. 기본 언어나 켜지 않은 언어면 400 (`kasl.error.unknown-locale`) */
function otherLocale(field: string, locale: string): string {
  if (!OTHER_LOCALES.includes(locale)) {
    throw fieldError(field, '사이트에서 사용하지 않는 언어입니다.');
  }
  return locale;
}

function readDescriptions(body: Record<string, unknown>): Record<string, string> | null {
  if (body['descriptions'] === undefined || body['descriptions'] === null) return null;
  const descriptions: Record<string, string> = {};
  for (const [locale, raw] of Object.entries(objectOf(body['descriptions']))) {
    otherLocale('descriptions', locale);
    const text = typeof raw === 'string' ? raw.trim() : '';
    if (text.length > 500) {
      throw fieldError(`descriptions[${locale}]`, '500자까지 입력할 수 있습니다.');
    }
    if (text !== '') descriptions[locale] = text;
  }
  return descriptions;
}

function readBoard(body: Record<string, unknown>, board: FakeBoard) {
  const description = typeof body['description'] === 'string' ? body['description'].trim() : '';
  if (description.length > 500) throw fieldError('description', '500자까지 입력할 수 있습니다.');
  const descriptions = readDescriptions(body);
  const raw = Array.isArray(body['categories']) ? (body['categories'] as unknown[]) : [];
  if (raw.length > 50) throw fieldError('categories', '50개까지 추가할 수 있습니다.');
  // 이름은 같은 게시판·같은 언어 안에서만 겹치지 않으면 된다
  const seen = new Map<string, Set<string>>();
  const unique = (field: string, locale: string, value: string) => {
    const names = seen.get(locale) ?? new Set<string>();
    seen.set(locale, names);
    if (names.has(comparable(value))) throw fieldError(field, '같은 이름의 분류가 이미 있습니다.');
    names.add(comparable(value));
  };
  const categories = raw.map((entry, index) => {
    const value = objectOf(entry);
    const categoryName = typeof value['name'] === 'string' ? value['name'].trim() : '';
    if (categoryName === '' || categoryName.length > 50) {
      throw fieldError(`categories[${index}].name`, '필수 항목입니다.');
    }
    unique(`categories[${index}].name`, DEFAULT_LOCALE, categoryName);
    const names: Record<string, string> = {};
    for (const [locale, other] of Object.entries(objectOf(value['names']))) {
      const field = `categories[${index}].names[${locale}]`;
      otherLocale(field, locale);
      const text = typeof other === 'string' ? other.trim() : '';
      if (text.length > 50) throw fieldError(field, '50자까지 입력할 수 있습니다.');
      if (text === '') continue;
      unique(field, locale, text);
      names[locale] = text;
    }
    const id = value['id'];
    if (id === undefined || id === null) return { id: null, name: categoryName, names };
    if (!board.categories.some((category) => category.id === Number(id))) {
      throw fieldError(
        `categories[${index}].id`,
        '이 게시판에 없는 분류입니다. 화면을 새로 고친 뒤 다시 시도해 주세요.',
      );
    }
    return { id: Number(id), name: categoryName, names };
  });
  return { description, descriptions, categories };
}

/**
 * 지운 분류의 글을 옮긴다 (`BoardService.moveRemovedCategoryPosts`). 글(휴지통 밖)이 있는 분류는 `categoryRemovals`에
 * 옮길 곳이 있어야 하고, 옮길 곳은 남는 분류이거나 분류 없음(null)이다. 휴지통의 글도 함께 옮긴다.
 */
function moveRemovedPosts(
  state: BoardState,
  board: FakeBoard,
  kept: readonly (number | null)[],
  body: Record<string, unknown>,
): void {
  const removed = board.categories.filter((category) => !kept.includes(category.id));
  const raw = Array.isArray(body['categoryRemovals'])
    ? (body['categoryRemovals'] as unknown[])
    : [];
  const moves = new Map<number, number | null>();
  raw.forEach((entry, index) => {
    const value = objectOf(entry);
    const id = Number(value['id']);
    if (!removed.some((category) => category.id === id)) {
      throw fieldError(`categoryRemovals[${index}].id`, '삭제하는 분류가 아닙니다.');
    }
    const target = value['moveTo'];
    const moveTo = target === undefined || target === null ? null : Number(target);
    if (moveTo !== null && !kept.includes(moveTo)) {
      throw fieldError(`categoryRemovals[${index}].moveTo`, '남는 분류로만 옮길 수 있습니다.');
    }
    moves.set(id, moveTo);
  });
  for (const category of removed) {
    const hasPosts = live(state).some((post) => post.categoryId === category.id);
    if (hasPosts && !moves.has(category.id)) {
      throw fieldError(
        'categoryRemovals',
        `글이 있는 분류 "${category.name}"을(를) 삭제하려면 그 글을 이동할 분류를 선택해야 합니다.`,
      );
    }
    for (const post of state.posts) {
      if (post.categoryId === category.id) post.categoryId = moves.get(category.id) ?? null;
    }
  }
}

function routeBoards(state: BoardState, request: ContentRequest): Reply | null {
  const { method, path, body } = request;
  const base = '/api/admin/boards';
  const now = Date.now();
  const assign = (
    categories: { id: number | null; name: string; names: Record<string, string> }[],
  ): FakeCategory[] =>
    categories.map((category) => {
      if (category.id !== null) return { ...category, id: category.id };
      const id = state.nextCategoryId;
      state.nextCategoryId += 1;
      return { ...category, id };
    });

  if (path === base && method === 'GET') {
    requirePermission(request, SETTINGS_MENU, 'VIEW');
    return { status: 200, body: state.boards.map((board) => boardAdminView(state, board)) };
  }
  const match = /^\/api\/admin\/boards\/(\d+)$/.exec(path);
  if (match === null) return null;
  const board = state.boards.find((candidate) => candidate.id === Number(match[1]));
  if (method === 'GET') {
    requirePermission(request, SETTINGS_MENU, 'VIEW');
    if (board === undefined) throw notFound();
    return { status: 200, body: boardAdminView(state, board) };
  }
  if (method === 'PUT') {
    requirePermission(request, SETTINGS_MENU, 'UPDATE');
    if (board === undefined) throw notFound();
    const input = readBoard(body, board);
    if (sentVersion(body) !== board.version) throw conflict(STALE_VERSION);
    // 지운 분류의 글은 관리자가 고른 곳으로 옮긴다
    moveRemovedPosts(
      state,
      board,
      input.categories.map((category) => category.id),
      body,
    );
    const categories = assign(input.categories);
    Object.assign(board, {
      description: input.description,
      descriptions: input.descriptions ?? board.descriptions,
      categories,
      updatedAt: now,
      version: board.version + 1,
    });
    return { status: 200, body: boardAdminView(state, board) };
  }
  return null;
}

/* ---------- 게시글 ---------- */

/** 설정에서 빠진 게시판 (`kasl.board.error.board-not-open`) */
const NOT_OPEN =
  '사이트에서 사용하지 않는 게시판입니다. 글을 등록하거나 공개하려면 다른 게시판을 선택해 주세요.';

const missing = (post: FakeBoardPost) =>
  post.images.filter((image) => image.altState === 'REQUESTED').length;

function publishDue(state: BoardState, now: number): void {
  for (const post of state.posts) {
    if (post.status !== 'SCHEDULED' || post.deletedAt !== null) continue;
    if (post.scheduledAt === null || post.scheduledAt > now || missing(post) > 0) continue;
    post.status = 'PUBLISHED';
    post.publishedAt ??= now;
    post.scheduledAt = null;
    post.version += 1;
  }
}

function postItem(state: BoardState, post: FakeBoardPost): Api['BoardPostAdminItem'] {
  const board = state.boards.find((candidate) => candidate.id === post.boardId);
  return {
    id: post.id,
    boardId: post.boardId,
    boardName: board === undefined ? '' : nameOf(board, DEFAULT_LOCALE),
    boardOpen: board?.open ?? false,
    category: categoryOfPost(state, post, DEFAULT_LOCALE),
    title: post.title,
    pinned: post.pinned,
    locale: post.locale,
    status: post.status,
    publishedAt: iso(post.publishedAt),
    scheduledAt: iso(post.scheduledAt),
    updatedAt: iso(post.updatedAt),
    version: post.version,
    // AI 도움 기록(`kasl-ai`). 기록이 없으면 `null`이다
    aiAssist: post.aiAssist ?? null,
  };
}

function postDetail(content: ContentState, post: FakeBoardPost): Api['BoardPostAdminDetail'] {
  return {
    id: post.id,
    boardId: post.boardId,
    categoryId: post.categoryId,
    title: post.title,
    pinned: post.pinned,
    locale: post.locale,
    status: post.status,
    publishedAt: iso(post.publishedAt),
    scheduledAt: iso(post.scheduledAt),
    body: { html: post.html, images: post.images },
    attachments: post.attachments.flatMap((fileId) => {
      const file = content.files.get(fileId);
      return file === undefined ? [] : [{ fileId, name: file.name, sizeBytes: file.sizeBytes }];
    }),
    missingDescriptions: missing(post),
    updatedAt: iso(post.updatedAt),
    version: post.version,
    // AI 도움 기록(`kasl-ai`). 기록이 없으면 `null`이다
    aiAssist: post.aiAssist ?? null,
  };
}

/** 공개 상세와 미리보기의 모양 (`BoardPostDetail`). 미리보기에서는 첨부의 주소가 서명된 임시 주소다 */
function publicDetail(
  state: BoardState,
  content: ContentState,
  post: FakeBoardPost,
  preview: boolean,
): Api['BoardPostDetail'] {
  const board = state.boards.find((candidate) => candidate.id === post.boardId);
  // 게시판·분류 이름은 글의 언어로 고른다
  const view = board === undefined ? null : boardView(board, post.locale);
  return {
    id: post.id,
    board: {
      slug: view?.slug ?? '',
      name: view?.name ?? '',
      nameLocale: view?.nameLocale ?? DEFAULT_LOCALE,
    },
    category: categoryOfPost(state, post, post.locale),
    title: post.title,
    locale: post.locale,
    pinned: post.pinned,
    publishedAt: iso(post.publishedAt),
    renderedHtml: rendered(renderBody(content, post.html, post.images)),
    attachments: post.attachments.flatMap((fileId) => {
      const file = content.files.get(fileId);
      if (file === undefined) return [];
      return [
        {
          name: file.name,
          url: preview ? signedUrl(file) : `/__fake/media/${file.id}`,
          sizeBytes: file.sizeBytes,
          contentType: file.contentType,
        },
      ];
    }),
    aiAssist: publicAiAssist(post.aiAssist),
  };
}

/**
 * 요청의 게시판과 분류를 읽는다. 분류는 그 게시판의 것이어야 하고, 설정에서 빠진 게시판은 글이 이미 거기 있을 때만 받는다
 * (`current`는 글이 지금 있는 게시판)
 */
function readPlacement(state: BoardState, body: Record<string, unknown>, current: number | null) {
  const board = state.boards.find((candidate) => candidate.id === Number(body['boardId']));
  if (body['boardId'] === undefined || body['boardId'] === null) {
    throw fieldError('boardId', '필수 항목입니다.');
  }
  if (board === undefined) throw fieldError('boardId', '없는 게시판입니다.');
  if (!board.open && board.id !== current) throw fieldError('boardId', NOT_OPEN);
  const raw = body['categoryId'];
  const categoryId = raw === undefined || raw === null ? null : Number(raw);
  if (categoryId !== null && !board.categories.some((category) => category.id === categoryId)) {
    throw fieldError('categoryId', '이 게시판의 분류가 아닙니다.');
  }
  return { board, categoryId };
}

function routePosts(
  state: BoardState,
  content: ContentState,
  host: BoardHost,
  request: ContentRequest,
): Reply | null {
  const { method, path, url, body } = request;
  const base = '/api/admin/board-posts';
  const now = Date.now();

  // 글을 쓰는 화면이 고를 게시판과 분류: 글의 조회 권한으로 받는다
  if (path === `${base}/boards` && method === 'GET') {
    requirePermission(request, BOARD_MENU, 'VIEW');
    return {
      status: 200,
      body: state.boards.map((board) => ({
        id: board.id,
        slug: board.slug,
        name: nameOf(board, DEFAULT_LOCALE),
        open: board.open,
        categories: board.categories.map((category) => categoryView(category, DEFAULT_LOCALE)),
      })) satisfies Api['BoardChoice'][],
    };
  }
  if (path === base && method === 'GET') {
    requirePermission(request, BOARD_MENU, 'VIEW');
    const boardId = url.searchParams.get('boardId');
    const locale = url.searchParams.get('locale');
    const q = (url.searchParams.get('q') ?? '').trim().toLowerCase();
    const found = live(state)
      .filter((post) => boardId === null || post.boardId === Number(boardId))
      .filter((post) => locale === null || post.locale === locale)
      .filter((post) => q === '' || post.title.toLowerCase().includes(q))
      .sort((a, b) => b.id - a.id);
    return {
      status: 200,
      body: paged(
        found.map((post) => postItem(state, post)),
        url,
      ) satisfies Api['PageResponseBoardPostAdminItem'],
    };
  }
  if (path === base && method === 'POST') {
    requirePermission(request, BOARD_MENU, 'CREATE');
    const title = requireText(body, 'title', 200);
    if (typeof body['body'] !== 'object' || body['body'] === null) {
      throw fieldError('body', '필수 항목입니다.');
    }
    const { board, categoryId } = readPlacement(state, body, null);
    const locale = localeOf(body['locale']);
    const saved = saveBody(content, body, [], false);
    const post: FakeBoardPost = {
      id: state.nextPostId,
      boardId: board.id,
      categoryId,
      title,
      pinned: body['pinned'] === true,
      locale,
      status: 'DRAFT',
      publishedAt: null,
      scheduledAt: null,
      html: saved.html,
      images: saved.images,
      attachments: readAttachments(content, body, []),
      updatedAt: now,
      version: 0,
      deletedAt: null,
      aiAssist: claimAiAssist(null, body),
    };
    state.nextPostId += 1;
    state.posts.push(post);
    return { status: 201, body: postDetail(content, post) };
  }

  const match = /^\/api\/admin\/board-posts\/(\d+)(\/preview|\/status)?$/.exec(path);
  if (match === null) return null;
  const action = match[2] ?? '';
  const find = () => {
    const post = live(state).find((candidate) => candidate.id === Number(match[1]));
    if (post === undefined) throw notFound();
    return post;
  };
  if (method === 'GET' && action === '') {
    requirePermission(request, BOARD_MENU, 'VIEW');
    return { status: 200, body: postDetail(content, find()) };
  }
  if (method === 'GET' && action === '/preview') {
    requirePermission(request, BOARD_MENU, 'VIEW');
    return { status: 200, body: publicDetail(state, content, find(), true) };
  }
  if (method === 'PUT' && action === '') {
    requirePermission(request, BOARD_MENU, 'UPDATE');
    const title = requireText(body, 'title', 200);
    if (typeof body['body'] !== 'object' || body['body'] === null) {
      throw fieldError('body', '필수 항목입니다.');
    }
    const post = find();
    const { board, categoryId } = readPlacement(state, body, post.boardId);
    if (sentVersion(body) !== post.version) throw conflict(STALE_VERSION);
    const saved = saveBody(content, body, post.images, post.status === 'PUBLISHED');
    const attachments = readAttachments(content, body, post.attachments);
    const requested = saved.images.filter((image) => image.altState === 'REQUESTED').length;
    if (post.status === 'PUBLISHED' && requested > 0) throw descriptionRequired(requested);
    const old = state.boards.find((candidate) => candidate.id === post.boardId);
    if (old !== undefined && old.id !== board.id) {
      // 다른 게시판으로 옮기면 글의 주소가 바뀐다
      host.moved(`${listPath(old.slug)}/${post.id}`, `${listPath(board.slug)}/${post.id}`, false);
    }
    Object.assign(post, {
      boardId: board.id,
      categoryId,
      title,
      pinned: body['pinned'] === true,
      html: saved.html,
      images: saved.images,
      attachments,
      updatedAt: now,
      version: post.version + 1,
      aiAssist: claimAiAssist(post.aiAssist, body),
    });
    return { status: 200, body: postDetail(content, post) };
  }
  if (method === 'POST' && action === '/status') {
    requirePermission(request, BOARD_MENU, 'UPDATE');
    const target = body['status'];
    if (typeof target !== 'string' || !STATUSES.includes(target)) {
      throw fieldError('status', '필수 항목입니다.');
    }
    const post = find();
    if ((sentVersion(body) ?? 0) !== post.version) throw conflict(STALE_VERSION);
    const snapshot = () => JSON.stringify([post.status, post.publishedAt, post.scheduledAt]);
    const before = snapshot();
    const owner = state.boards.find((candidate) => candidate.id === post.boardId);
    if ((target === 'SCHEDULED' || target === 'PUBLISHED') && owner?.open === false) {
      throw fieldError('status', NOT_OPEN);
    }
    if (target === 'SCHEDULED') {
      const at = typeof body['publishAt'] === 'string' ? Date.parse(body['publishAt']) : Number.NaN;
      if (Number.isNaN(at)) throw fieldError('publishAt', '예약할 시각을 입력해 주세요.');
      if (at <= now) throw fieldError('publishAt', '예약 시각은 현재 시각보다 뒤여야 합니다.');
      post.status = 'SCHEDULED';
      post.scheduledAt = at;
    } else if (target !== post.status) {
      if (target === 'PUBLISHED') {
        const count = missing(post);
        if (count > 0) throw descriptionRequired(count);
        post.publishedAt ??= now;
      }
      post.status = target as Status;
      post.scheduledAt = null;
    }
    if (before !== snapshot()) {
      post.version += 1;
      post.updatedAt = now;
    }
    return { status: 200, body: postDetail(content, post) };
  }
  if (method === 'DELETE' && action === '') {
    requirePermission(request, BOARD_MENU, 'DELETE');
    const post = find();
    if (post.status === 'PUBLISHED') post.status = 'HIDDEN';
    if (post.status === 'SCHEDULED') post.status = 'DRAFT';
    post.scheduledAt = null;
    post.deletedAt = now;
    post.version += 1;
    return { status: 204 };
  }
  return null;
}

/** 게시글의 번역 연결 (`KaslBoardAutoConfiguration.boardPostContent`의 번역 부분). 번역 글은 원문과 같은 게시판·분류에 생긴다 */
export function boardTranslations(state: BoardState, content: ContentState): FakeTranslationSource {
  const view = (post: FakeBoardPost): FakeTranslatable => ({
    id: post.id,
    locale: post.locale,
    status: post.status,
    title: post.title,
    html: post.html,
    images: post.images,
    groupId: post.groupId ?? null,
    aiAssist: post.aiAssist ?? null,
  });
  return {
    type: BOARD_POST_TYPE,
    menu: BOARD_MENU,
    all: () => live(state).map(view),
    setGroup: (id, groupId) => {
      const post = state.posts.find((candidate) => candidate.id === id);
      if (post !== undefined) post.groupId = groupId;
    },
    create: (source, draft) => {
      const original = state.posts.find((candidate) => candidate.id === source.id);
      const saved = saveBody(content, { body: draft.body }, [], false);
      const post: FakeBoardPost = {
        id: state.nextPostId,
        boardId: original?.boardId ?? 0,
        categoryId: original?.categoryId ?? null,
        title: draft.title,
        pinned: false,
        locale: draft.locale,
        status: 'DRAFT',
        publishedAt: null,
        scheduledAt: null,
        html: saved.html,
        images: saved.images,
        attachments: [],
        updatedAt: Date.now(),
        version: 0,
        deletedAt: null,
        groupId: source.groupId,
        aiAssist: draft.aiAssist,
      };
      state.nextPostId += 1;
      state.posts.push(post);
      return view(post);
    },
  };
}

/** 게시판 쪽 관리자 API를 처리한다. 맡지 않는 주소면 null */
export function routeBoard(
  state: BoardState,
  content: ContentState,
  host: BoardHost,
  request: ContentRequest,
): Reply | null {
  const { path } = request;
  publishDue(state, Date.now());
  if (path.startsWith('/api/admin/board-posts')) return routePosts(state, content, host, request);
  if (path.startsWith('/api/admin/boards')) return routeBoards(state, request);
  return null;
}

/**
 * 게시판의 공개 API (`BoardPublicController`). 공개가 아닌 글·다른 언어의 글·휴지통의 글은 404다. 맡지 않는 주소면 null.
 * 목록은 고정 글이 먼저이고 그다음 최근에 게시한 글부터다.
 */
export function routePublicBoard(
  state: BoardState,
  content: ContentState,
  request: Pick<ContentRequest, 'method' | 'path' | 'url'>,
): Reply | null {
  const { method, path, url } = request;
  if (method !== 'GET') return null;
  publishDue(state, Date.now());
  const locale = publicLocale(url);
  const boards = state.boards.filter((candidate) => candidate.open);
  const published = live(state).filter(
    (post) =>
      post.status === 'PUBLISHED' &&
      post.locale === locale &&
      boards.some((candidate) => candidate.id === post.boardId),
  );
  const board = /^\/api\/public\/boards\/([^/]+)$/.exec(path);
  if (board !== null) {
    const found = boards.find((candidate) => candidate.slug === board[1]);
    if (found === undefined) throw notFound();
    return { status: 200, body: boardView(found, locale) satisfies Api['BoardView'] };
  }
  if (path === '/api/public/board-posts') {
    const slug = url.searchParams.get('board');
    const category = url.searchParams.get('category');
    if (category !== null && !/^\d{1,18}$/.test(category)) {
      throw new Problem(400, 'bad-request', '요청을 처리할 수 없습니다.');
    }
    const q = (url.searchParams.get('q') ?? '').trim().toLowerCase();
    const target = slug === null ? null : boards.find((candidate) => candidate.slug === slug);
    if (slug !== null && target === undefined) throw notFound();
    const found = published
      .filter((post) => target === null || target === undefined || post.boardId === target.id)
      .filter((post) => category === null || post.categoryId === Number(category))
      .filter((post) => q === '' || post.title.toLowerCase().includes(q))
      .sort(
        (a, b) =>
          Number(b.pinned) - Number(a.pinned) ||
          (b.publishedAt ?? 0) - (a.publishedAt ?? 0) ||
          b.id - a.id,
      )
      .map((post) => {
        const owner = state.boards.find((candidate) => candidate.id === post.boardId);
        return {
          id: post.id,
          boardSlug: owner?.slug ?? '',
          category: categoryOfPost(state, post, post.locale),
          title: post.title,
          pinned: post.pinned,
          publishedAt: iso(post.publishedAt),
        };
      });
    return { status: 200, body: paged(found, url) satisfies Api['PageResponseBoardPostSummary'] };
  }
  const detail = /^\/api\/public\/board-posts\/(\d+)$/.exec(path);
  if (detail !== null) {
    const found = published.find((post) => post.id === Number(detail[1]));
    if (found === undefined) throw notFound();
    return { status: 200, body: publicDetail(state, content, found, false) };
  }
  return null;
}
