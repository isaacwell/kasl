import { randomBytes } from 'node:crypto';
import {
  Problem,
  type Reply,
  STALE_VERSION,
  conflict,
  fieldError,
  forbidden,
  notFound,
  paged,
} from './fake-http.ts';

/**
 * 가짜 관리자 API의 콘텐츠 쪽: 파일(이미지·문서 올리기, 슬롯, 미리보기 주소), 에디터의 동영상 출처, 휴지통,
 * 데모 사이트의 견본 셋(게시물형 `example-posts`, 정렬 목록형 `example-ordered-items`, 단일 페이지형 `example-page`).
 *
 * 주소·요청·응답·상태 코드·`code`는 백엔드에 맞췄다: `AdminImageController`, `AdminFileController`, `EditorController`,
 * `TrashController`, 데모 사이트의 `ExamplePostAdminController`·`ExampleOrderedAdminController`·`ExamplePageAdminController`,
 * 그리고 그 뒤의 `Publishing`(공개 상태), `Trash`, `HtmlBodies`·`LinkedImages`(본문과 이미지 설명).
 * 흉내만 내는 것: HTML 정화(저장을 막는 문제만 정규식으로 찾고 본문은 받은 그대로 둔다), 악성프로그램 검사와 형식 판정
 * (파일 이름으로 거부 사유를 고른다), 출력본(`renderedHtml`, 정규식 치환), 서명(주소에 `exp`·`sig`만 붙인다).
 *
 * 로그인·CSRF 검사는 `fake-api.ts`가 먼저 한다. 여기서는 메뉴 권한(`메뉴:동작`)만 본다.
 */

const HOUR = 60 * 60 * 1000;
const DAY = 24 * HOUR;
const TRASH_RETENTION = 30 * DAY;
const PREVIEW_SECONDS = 10 * 60;
const IMAGE_MAX_BYTES = 25 * 1024 * 1024;
const DOCUMENT_MAX_BYTES = 20 * 1024 * 1024;
/** 미리보기로 돌려줄 수 있게 메모리에 들고 있는 올린 파일의 크기 상한. 넘으면 견본 그림을 대신 보인다 */
const KEEP_BYTES = 8 * 1024 * 1024;
const DOCUMENT_EXTENSIONS = /\.(pdf|hwp|hwpx|docx?|xlsx?|pptx?|txt)$/i;
export const LOCALES = ['ko', 'en'];
export const DEFAULT_LOCALE = 'ko';
const ADMIN_ID = 1;
/** 가짜 서버의 관리자 이름(`fake-api.ts`의 계정과 같다) */
const ADMIN_NAME = '김관리';

const POST_MENU = 'example-post';
const ORDERED_MENU = 'example-ordered';
const PAGE_MENU = 'example-page';

/** 휴지통을 쓰는 콘텐츠 종류. 이름은 데모 사이트의 기능 문구 파일(`messages/site/<기능>.properties`)과 같다 */
const TRASH_TYPES = [
  { type: POST_MENU, label: '행사 안내' },
  { type: ORDERED_MENU, label: '사업 분야' },
] as const;

export const MESSAGES = {
  required: '값을 입력해 주세요.',
  forbidden: '이 작업을 할 권한이 없습니다.',
  endsBeforeStarts:
    '종료일은 시작일과 같거나 시작일보다 뒤여야 합니다. 종료일을 다시 입력해 주세요.',
  unknownLocale: '이 사이트에서 사용하지 않는 언어입니다.',
  unknownFile: '찾을 수 없는 파일이 있습니다. 파일을 다시 업로드해 주세요.',
  descriptionUndecided:
    '설명을 정하지 않은 이미지가 있습니다. 대체 텍스트를 입력하거나 장식용 이미지, 설명 요청 중 하나를 선택해 주세요.',
  altRequired: '대체 텍스트를 입력해 주세요.',
  altNotDescriptive:
    '파일 이름이나 "이미지", "사진" 같은 말은 대체 텍스트로 사용할 수 없습니다. 이미지의 내용을 입력해 주세요.',
  requestedOnPublished:
    '이미 공개된 글에는 설명을 요청한 이미지를 넣을 수 없습니다. 글을 임시로 돌린 뒤 요청해 주세요.',
  scheduleTimeRequired: '예약할 시각을 입력해 주세요.',
  scheduleInPast: '예약 시각은 현재 시각보다 뒤여야 합니다.',
  reorderMismatch: '다른 곳에서 목록을 먼저 변경했습니다.',
  restoreConflict:
    '글 주소처럼 겹치면 안 되는 값을 다른 글이 이미 사용하고 있어 복구할 수 없습니다.',
  superAdminOnly: '이 기능은 최고관리자만 사용할 수 있습니다.',
  unknownSlot: '없는 이미지 슬롯입니다.',
  defaultAltTooLong: '기본 설명은 500자 안으로 입력해 주세요.',
};

/** 올리기 거부 (`UploadRejectedException.Reason`): 상태 코드와 문구 */
const UPLOAD_REJECTIONS = {
  blocked: [422, '보안 검사에서 차단된 파일입니다.'],
  scanUnavailable: [503, '지금은 파일의 보안 검사를 할 수 없습니다. 잠시 후 다시 시도해 주세요.'],
  unscannable: [
    422,
    '암호가 걸렸거나 너무 복잡해 검사할 수 없는 파일입니다. 암호를 해제해 다시 업로드해 주세요.',
  ],
  unsupported: [
    415,
    '업로드할 수 없는 형식의 파일입니다. PDF, HWP, HWPX, DOC(X), XLS(X), PPT(X), TXT 파일만 업로드할 수 있습니다.',
  ],
  macro: [
    422,
    '매크로가 포함된 문서는 업로드할 수 없습니다. 매크로를 삭제하고 매크로 없는 형식(DOCX, XLSX, PPTX 등)으로 저장해 다시 업로드해 주세요.',
  ],
  tooLarge: [413, '파일이 너무 큽니다. 용량을 줄여 다시 업로드해 주세요.'],
  overLimit: [413, '이미지가 너무 큽니다. 크기를 줄여 다시 업로드해 주세요.'],
  tooTall: [422, '이미지의 세로가 너무 깁니다. 나눠서 업로드해 주세요.'],
  interlaced: [
    422,
    '인터레이스 PNG는 업로드할 수 없습니다. 인터레이스 없이 다시 저장해 업로드해 주세요.',
  ],
  failed: [500, '파일을 저장하지 못했습니다. 잠시 후 다시 시도해 주세요.'],
} as const;

type UploadRejection = keyof typeof UPLOAD_REJECTIONS;

const uploadRejected = (reason: UploadRejection, detail?: string) =>
  new Problem(UPLOAD_REJECTIONS[reason][0], reason, detail ?? UPLOAD_REJECTIONS[reason][1]);

type AltState = 'DESCRIBED' | 'DECORATIVE' | 'REQUESTED';
type PublishStatus = 'DRAFT' | 'SCHEDULED' | 'PUBLISHED' | 'HIDDEN';
const ALT_STATES: readonly string[] = ['DESCRIBED', 'DECORATIVE', 'REQUESTED'];
const STATUSES: readonly string[] = ['DRAFT', 'SCHEDULED', 'PUBLISHED', 'HIDDEN'];

export interface FakeFile {
  id: string;
  kind: 'IMAGE' | 'DOCUMENT';
  name: string;
  contentType: string;
  sizeBytes: number;
  width: number | null;
  height: number | null;
  createdAt: number;
  /** 올린 내용. 미리 넣어 둔 견본 파일은 null이다(견본 그림을 대신 보인다) */
  data: Buffer | null;
}

export interface ImageDescription {
  fileId: string;
  altState: AltState;
  alt: string;
  longDescription: string;
  /** 기준점(0~1). 응답에서는 없으면 null이다 */
  focalPoint: { x: number; y: number } | null;
}

interface FakePost {
  id: number;
  title: string;
  /** 행사 시작일·종료일(`YYYY-MM-DD`)과 장소. 하루 행사면 종료일이 null이다 */
  startsOn: string;
  endsOn: string | null;
  venue: string;
  locale: string;
  status: PublishStatus;
  publishedAt: number | null;
  scheduledAt: number | null;
  html: string;
  images: ImageDescription[];
  attachments: string[];
  updatedAt: number;
  version: number;
  deletedAt: number | null;
  /** 조회수 (`kasl.view_count`). 공개 상세를 부를 때마다 센다. 미리보기는 세지 않는다 */
  views: number;
  /** 번역 묶음. 번역이 없으면 비어 있다 (`translation_group_id`) */
  groupId?: string | null;
  /** AI 도움 기록 (`kasl.ai_assist`) */
  aiAssist?: FakeAiAssist | null;
  /** 태그(붙인 순서, `kasl.content_tag`). 없으면 빈 목록이다 */
  tags?: string[];
}

/** AI 도움 기록의 종류 (`AiAssistKind`) */
export type FakeAiAssist = 'WRITING' | 'TRANSLATION';

/**
 * 저장 요청의 `aiAssist`를 기록에 반영한다 (`AiAssistMarks.claim`): 보내지 않으면 그대로, `WRITING`이면 작성 보조로
 * (AI 번역은 낮추지 않는다), `NONE`이면 작성 보조 기록만 지운다(AI 번역은 저장으로 지워지지 않는다).
 */
export function claimAiAssist(
  current: FakeAiAssist | null | undefined,
  body: Record<string, unknown>,
): FakeAiAssist | null {
  const before = current ?? null;
  if (before === 'TRANSLATION') return before;
  if (body['aiAssist'] === 'WRITING') return 'WRITING';
  if (body['aiAssist'] === 'NONE') return null;
  return before;
}

/** 공개 응답에 실을 AI 도움 표시 (`AiAssistMarks.publicLabel`): AI 번역은 늘, 작성 보조는 사이트가 켰을 때만(가짜 서버는 꺼 둔다) */
export const publicAiAssist = (value: FakeAiAssist | null | undefined) =>
  value === 'TRANSLATION' ? value : null;

/** 번역 묶음 API(`fake-ai.ts`)가 글의 종류마다 쓰는 연결 (콘텐츠 종류의 `withTranslation`) */
export interface FakeTranslatable {
  id: number;
  locale: string;
  status: 'DRAFT' | 'SCHEDULED' | 'PUBLISHED' | 'HIDDEN';
  title: string;
  html: string;
  images: ImageDescription[];
  groupId: string | null;
  aiAssist: FakeAiAssist | null;
}

export interface FakeTranslationSource {
  /** 종류 이름 (콘텐츠 종류의 이름) */
  type: string;
  /** 권한을 보는 메뉴 */
  menu: string;
  /** 휴지통에 없는 글 */
  all: () => FakeTranslatable[];
  /** 글의 번역 묶음을 정한다 */
  setGroup: (id: number, groupId: string) => void;
  /** 원문과 같은 묶음에 새 언어의 임시 글을 만든다. 본문은 저장할 때와 같은 검사를 거친다 */
  create: (
    source: FakeTranslatable,
    draft: {
      locale: string;
      title: string;
      body: Record<string, unknown>;
      aiAssist: FakeAiAssist | null;
    },
  ) => FakeTranslatable;
}

interface FakeOrdered {
  id: number;
  name: string;
  description: string;
  image: ImageDescription | null;
  sortOrder: number;
  version: number;
  deletedAt: number | null;
}

interface FakePage {
  locale: string;
  title: string;
  html: string;
  images: ImageDescription[];
  updatedAt: number;
  version: number;
}

/** 브라우저(쿠키)마다 따로 가지는 콘텐츠 상태 */
export interface ContentState {
  files: Map<string, FakeFile>;
  nextFileId: number;
  posts: FakePost[];
  nextPostId: number;
  ordered: FakeOrdered[];
  nextOrderedId: number;
  pages: Map<string, FakePage>;
  /** 휴지통 복구가 고유값 충돌로 409를 준다 */
  restoreConflict: boolean;
  /** 휴지통 복구가 slug 충돌로 409 `slug-conflict`를 준다(겹친 값). 새 slug를 보내면 복구된다 */
  restoreSlugConflict: string | null;
  /** 다른 영역의 휴지통(팝업존 공지). 그 영역이 종류와 지금 휴지통에 있는 글을 내놓는다 (`fake-features.ts`) */
  trashSources: TrashSource[];
}

/** 휴지통에 든 글 하나와 복구·영구 삭제 */
export interface Trashed {
  type: string;
  id: number;
  title: string;
  /** 글의 언어. 공개 상태가 없는 종류(정렬 목록형 견본)는 없다 */
  locale?: string;
  /** 공개·비공개 상태가 있는 종류인지. 없으면 복구하자마자 방문자에게 다시 보인다 */
  publishable: boolean;
  deletedAt: number;
  restore: () => void;
  purge: () => void;
}

/** 휴지통에 글을 내놓는 다른 영역 */
export interface TrashSource {
  type: string;
  label: string;
  /** 그 종류의 삭제 권한을 보는 메뉴 키. 없으면 종류 이름과 같다 */
  menu?: string;
  items: () => Trashed[];
}

/** `FakeWorldPatch` 가운데 콘텐츠 쪽 항목 */
export interface FakeContentPatch {
  /** 견본 게시물·정렬 항목·페이지·휴지통을 비운다(빈 목록 화면). 견본 파일은 남는다 */
  content?: 'empty';
  /** 다른 관리자가 그 견본 게시물을 먼저 고친 상황(버전이 올라간다) */
  touchPost?: number;
  /** 다른 관리자가 그 견본 정렬 항목을 먼저 고친 상황(버전이 올라간다) */
  touchOrderedItem?: number;
  /** 다른 관리자가 그 언어판의 견본 페이지를 먼저 저장한 상황(버전이 올라간다. 없던 언어판이면 생긴다) */
  touchPage?: string;
  /** 다른 관리자가 그 견본 정렬 항목을 먼저 지운 상황(휴지통으로 간다. 순서 바꾸기가 400을 받는다) */
  trashOrderedItem?: number;
  /** 휴지통 복구가 고유값 충돌로 409를 준다 */
  restoreConflict?: boolean;
  /**
   * 휴지통 복구가 slug 충돌로 409 `slug-conflict`를 준다(겹친 값). 새 slug를 보내면 복구되고,
   * 새 slug가 이 값이거나 `taken`으로 시작하면 다시 `slug-conflict`다
   */
  restoreSlugConflict?: string | null;
  /** 그 견본 게시물의 예약 시각이 지난 것으로 한다(다음 요청 때 예약 공개가 실행된다) */
  scheduleDue?: number;
  /** 공개된 견본 게시물을 이만큼 더 만든다(공개 목록의 쪽 나눔을 보려고). 오래된 글로 들어가 목록의 뒤쪽에 놓인다 */
  extraPublishedPosts?: number;
  /** 그 견본 게시물이 AI 번역으로 기록된 상황(공개 상세에 "AI 번역" 표시가 실린다) */
  aiTranslatedPost?: number;
}

/** 한 요청에서 콘텐츠 쪽이 알아야 하는 것. 로그인과 CSRF는 이미 확인된 뒤다 */
export interface ContentRequest {
  method: string;
  path: string;
  url: URL;
  body: Record<string, unknown>;
  form: FakeForm | null;
  superAdmin: boolean;
  /** 이 관리자가 그 메뉴의 그 동작을 할 수 있는지 */
  can: (menu: string, action: string) => boolean;
}

/** 읽어 둔 멀티파트 본문 */
export interface FakeForm {
  fields: Map<string, string>;
  files: Map<string, { name: string; type: string; data: Buffer }>;
}

/** 멀티파트 본문을 읽는다. 읽지 못하면 빈 값(필드가 없는 요청으로 본다) */
export async function readMultipart(buffer: Buffer, contentType: string): Promise<FakeForm> {
  const form: FakeForm = { fields: new Map(), files: new Map() };
  let parsed: FormData;
  try {
    parsed = await new Response(new Uint8Array(buffer), {
      headers: { 'content-type': contentType },
    }).formData();
  } catch {
    return form;
  }
  const pending: Promise<void>[] = [];
  parsed.forEach((value, name) => {
    if (typeof value === 'string') {
      form.fields.set(name, value);
      return;
    }
    pending.push(
      value.arrayBuffer().then((bytes) => {
        form.files.set(name, { name: value.name, type: value.type, data: Buffer.from(bytes) });
      }),
    );
  });
  await Promise.all(pending);
  return form;
}

/* ---------- 처음 상태 ---------- */

const RICH_BODY = [
  '<h2>행사 개요</h2>',
  '<p>올해 봄 행사는 <strong>4월 둘째 주</strong>에 엽니다. ' +
    // eslint-disable-next-line kasl/no-raw-color -- 부품의 색이 아니라 저장본에 든 글자 색의 견본이다
    '<span data-kasl-color="#b3261e">신청 마감은 3월 31일</span>입니다. 자세한 내용은 ' +
    '<a href="https://example.org/spring" target="_blank" rel="noopener noreferrer">행사 안내 페이지</a>에서 볼 수 있습니다.</p>',
  '<ul><li><p>참가비는 없습니다.</p></li><li><p>비가 오면 실내에서 엽니다.</p></li></ul>',
  '<blockquote><p>지난해에는 천 명이 넘게 다녀갔습니다.</p></blockquote>',
  '<img data-kasl-file="f_101">',
  '<table><caption><span data-kasl-table-title>행사 일정</span>' +
    '<span data-kasl-table-summary>날짜별 행사와 장소</span></caption><tbody>' +
    '<tr><th><p>날짜</p></th><th><p>행사</p></th><th><p>장소</p></th></tr>' +
    '<tr><td><p>4월 8일</p></td><td><p>개막식</p></td><td><p>대강당</p></td></tr>' +
    '<tr><td><p>4월 9일</p></td><td><p>체험 마당</p></td><td><p>앞마당</p></td></tr>' +
    '</tbody></table>',
  '<div data-kasl-video="youtube" data-video-id="kaslDemo001" data-title="봄 행사 안내 영상" ' +
    'data-sound="speech" data-captions="true" data-description="separate" data-described-video="youtube" ' +
    'data-described-id="kaslDemo002" data-described-captions="true">' +
    '진행자: 봄 행사에 오신 것을 환영합니다. 올해 일정과 장소를 차례로 안내합니다.</div>',
].join('');

const POST_TITLES = [
  '고객 초청 설명회',
  '봄 공개 강좌',
  '신제품 체험회',
  '나눔 바자회',
  '누리집 개편 설명회',
  '여름 문화 축제',
  '도서 나눔 마당',
  '안전 체험 교육',
  '고객 간담회',
  '가을 음악회',
];

const VENUES = ['대강당', '1층 전시실', '회의실', '앞마당'];

function seedFile(
  id: string,
  kind: FakeFile['kind'],
  name: string,
  contentType: string,
  sizeBytes: number,
  size: [number, number] | null,
  createdAt: number,
): FakeFile {
  return {
    id,
    kind,
    name,
    contentType,
    sizeBytes,
    width: size?.[0] ?? null,
    height: size?.[1] ?? null,
    createdAt,
    data: null,
  };
}

/** 견본 행사의 날짜와 장소. 번호에 따라 정해져 같은 글은 늘 같은 값이다. 셋에 하나는 이틀 동안 연다 */
function seedEvent(id: number): Pick<FakePost, 'startsOn' | 'endsOn' | 'venue'> {
  const month = String((Math.floor(id / 27) % 12) + 1).padStart(2, '0');
  const day = (offset: number) =>
    `2026-${month}-${String((id % 27) + 1 + offset).padStart(2, '0')}`;
  return {
    startsOn: day(0),
    endsOn: id % 3 === 0 ? day(1) : null,
    venue: VENUES[id % VENUES.length] ?? '',
  };
}

function seedPosts(now: number): FakePost[] {
  const posts: FakePost[] = [];
  for (let id = 1; id <= 26; id += 1) {
    // 다섯에 하나씩 임시·숨김, 나머지는 공개. 뒤쪽의 글(21~26)은 아래에서 따로 정한다
    const status: PublishStatus = id % 5 === 0 ? 'DRAFT' : id % 7 === 0 ? 'HIDDEN' : 'PUBLISHED';
    const title = `${POST_TITLES[(id - 1) % POST_TITLES.length] ?? '행사'} ${id}`;
    posts.push({
      id,
      title,
      ...seedEvent(id),
      locale: DEFAULT_LOCALE,
      status,
      publishedAt: status === 'DRAFT' ? null : now - (40 - id) * DAY,
      scheduledAt: null,
      html: `<p>행사 안내 ${id}번의 본문입니다 (테스트).</p><p>문의: office@example.org</p>`,
      images: [],
      attachments: [],
      updatedAt: now - (30 - id) * HOUR,
      version: 0,
      deletedAt: null,
      // 견본 글은 번호에 따라 조회수가 다르다(같은 실행에서 늘 같은 값)
      views: id * 3,
      // 견본 태그: 짝수 글은 "행사", 3의 배수 글은 "안내"
      tags: [...(id % 2 === 0 ? ['행사'] : []), ...(id % 3 === 0 ? ['안내'] : [])],
    });
  }
  const set = (id: number, change: Partial<FakePost>) => {
    const post = posts.find((candidate) => candidate.id === id);
    if (post !== undefined) Object.assign(post, change);
  };
  // 휴지통에 든 글: 공개였던 글은 숨김으로, 임시는 그대로 들어가 있다
  set(5, { status: 'DRAFT', publishedAt: null, deletedAt: now - 2 * DAY });
  set(12, { status: 'HIDDEN', deletedAt: now - 10 * DAY });
  set(20, {
    title: 'Year-end open house',
    startsOn: '2026-12-30',
    endsOn: '2026-12-31',
    venue: 'Main hall',
    locale: 'en',
    status: 'PUBLISHED',
    html: '<p>Everyone is welcome. No registration is needed.</p>',
    publishedAt: now - 20 * DAY,
  });
  set(21, { title: '지난 송년 행사 (내림)', status: 'HIDDEN', publishedAt: now - 60 * DAY });
  set(22, {
    title: '2026년 사업 설명회',
    startsOn: '2026-03-05',
    endsOn: null,
    venue: '대강당',
    status: 'PUBLISHED',
    publishedAt: now - 3 * DAY,
    html: '<p>2026년 사업 계획서와 참가 신청서를 첨부합니다.</p>',
    attachments: ['f_1', 'f_2'],
  });
  set(23, {
    title: '현장 체험 행사 (설명 요청 중)',
    status: 'DRAFT',
    publishedAt: null,
    html: '<p>지난 체험 행사의 사진입니다. 설명은 담당자에게 요청했습니다.</p><img data-kasl-file="f_102">',
    images: [
      { fileId: 'f_102', altState: 'REQUESTED', alt: '', longDescription: '', focalPoint: null },
    ],
  });
  set(24, {
    title: '봄 행사 안내',
    // 본문의 표(`RICH_BODY`)와 같은 날짜와 장소
    startsOn: '2026-04-08',
    endsOn: '2026-04-09',
    venue: '대강당과 앞마당',
    status: 'PUBLISHED',
    publishedAt: now - DAY,
    html: RICH_BODY,
    images: [
      {
        fileId: 'f_101',
        altState: 'DESCRIBED',
        alt: '봄 행사 포스터: 잔디밭에 선 세 사람과 해',
        longDescription:
          '포스터 위쪽에 행사 이름이 있습니다.\n가운데에 세 사람이 나란히 서 있고 오른쪽 위에 해가 떠 있습니다.',
        focalPoint: null,
      },
    ],
  });
  set(25, {
    title: '여름 공개 강좌 (예약)',
    status: 'SCHEDULED',
    publishedAt: null,
    scheduledAt: now + 3 * DAY,
  });
  set(26, { title: '가을 체험 행사 초안', status: 'DRAFT', publishedAt: null });
  return posts;
}

/**
 * 처음 상태. 견본 게시물 24건(26번까지, 5·12번은 휴지통), 정렬 항목 4건(5번은 휴지통), 페이지는 `ko`만 저장돼 있다.
 */
export function createContent(now: number = Date.now()): ContentState {
  const files = new Map<string, FakeFile>();
  for (const file of [
    seedFile('f_1', 'DOCUMENT', '2026년 사업 계획서.pdf', 'application/pdf', 2_400_000, null, now),
    seedFile('f_2', 'DOCUMENT', '참가 신청서.hwpx', 'application/hwp+zip', 48_000, null, now),
    seedFile(
      'f_3',
      'DOCUMENT',
      '예산표.xlsx',
      'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
      310_000,
      null,
      now,
    ),
    seedFile('f_101', 'IMAGE', 'poster-2026.png', 'image/png', 184_000, [1440, 960], now),
    seedFile('f_102', 'IMAGE', 'IMG_0042.jpg', 'image/jpeg', 52_000, [480, 320], now),
    seedFile('f_103', 'IMAGE', '기업-교육.jpg', 'image/jpeg', 210_000, [1440, 960], now),
    seedFile('f_104', 'IMAGE', '무늬.png', 'image/png', 12_000, [480, 320], now),
    seedFile('f_105', 'IMAGE', '재단-전경.jpg', 'image/jpeg', 230_000, [1440, 960], now),
  ]) {
    files.set(file.id, { ...file, createdAt: now - 5 * DAY });
  }
  const item = (
    id: number,
    name: string,
    description: string,
    image: ImageDescription | null,
    deletedAt: number | null = null,
  ): FakeOrdered => ({ id, name, description, image, sortOrder: id - 1, version: 0, deletedAt });
  return {
    files,
    nextFileId: 201,
    posts: seedPosts(now),
    nextPostId: 27,
    ordered: [
      item(1, '기업 교육', '기업 임직원을 위한 맞춤 교육 과정을 운영합니다.', {
        fileId: 'f_103',
        altState: 'DESCRIBED',
        alt: '회의실에서 교육을 듣는 직원들',
        longDescription: '',
        focalPoint: null,
      }),
      item(2, '경영 자문', '작은 회사의 운영 고민을 함께 풉니다.', null),
      item(3, '행사 대행', '기업 행사와 설명회를 기획하고 진행합니다.', {
        fileId: 'f_104',
        altState: 'DECORATIVE',
        alt: '',
        longDescription: '',
        focalPoint: null,
      }),
      item(4, '인쇄물 제작', '안내서와 홍보물을 만들어 드립니다.', null),
      item(5, '판촉물 제작 (종료한 사업)', '2025년까지 운영했습니다.', null, now - 5 * DAY),
    ],
    nextOrderedId: 6,
    pages: new Map([
      [
        'ko',
        {
          locale: 'ko',
          title: '재단 소개',
          html:
            '<h2>하는 일</h2><p>지역 주민을 위한 강좌와 행사를 엽니다.</p>' +
            '<img data-kasl-file="f_105"><h2>찾아오는 길</h2><p>데모시 중앙로 1</p>',
          images: [
            {
              fileId: 'f_105',
              altState: 'DESCRIBED',
              alt: '잔디밭 너머로 보이는 재단 건물',
              longDescription: '',
              focalPoint: null,
            },
          ],
          updatedAt: now - 7 * DAY,
          version: 2,
        },
      ],
    ]),
    restoreConflict: false,
    restoreSlugConflict: null,
    trashSources: [],
  };
}

export function applyContentPatch(state: ContentState, patch: FakeContentPatch): void {
  if (patch.aiTranslatedPost !== undefined) {
    const post = state.posts.find((candidate) => candidate.id === patch.aiTranslatedPost);
    if (post !== undefined) post.aiAssist = 'TRANSLATION';
  }
  const now = Date.now();
  if (patch.content === 'empty') {
    state.posts = [];
    state.ordered = [];
    state.pages = new Map();
  }
  if (patch.touchPost !== undefined) {
    const post = state.posts.find((candidate) => candidate.id === patch.touchPost);
    if (post !== undefined) {
      post.version += 1;
      post.updatedAt = now;
    }
  }
  if (patch.touchOrderedItem !== undefined) {
    const item = state.ordered.find((candidate) => candidate.id === patch.touchOrderedItem);
    if (item !== undefined) item.version += 1;
  }
  if (patch.touchPage !== undefined) {
    const page = state.pages.get(patch.touchPage);
    if (page !== undefined) {
      page.version += 1;
      page.updatedAt = now;
    } else {
      state.pages.set(patch.touchPage, {
        locale: patch.touchPage,
        title: '다른 관리자가 먼저 저장한 페이지',
        html: '<p>다른 관리자가 먼저 저장했습니다.</p>',
        images: [],
        updatedAt: now,
        version: 0,
      });
    }
  }
  if (patch.trashOrderedItem !== undefined) {
    const item = state.ordered.find((candidate) => candidate.id === patch.trashOrderedItem);
    if (item !== undefined) item.deletedAt ??= now;
  }
  for (let index = 0; index < (patch.extraPublishedPosts ?? 0); index += 1) {
    const id = state.nextPostId;
    state.nextPostId += 1;
    state.posts.push({
      id,
      title: `지난 행사 ${index + 1}`,
      ...seedEvent(id),
      locale: DEFAULT_LOCALE,
      status: 'PUBLISHED',
      publishedAt: now - (100 + index) * DAY,
      scheduledAt: null,
      html: `<p>지난 행사 ${index + 1}번의 본문입니다.</p>`,
      images: [],
      attachments: [],
      updatedAt: now - (100 + index) * DAY,
      version: 0,
      deletedAt: null,
      // 견본 글은 번호에 따라 조회수가 다르다(같은 실행에서 늘 같은 값)
      views: id * 3,
    });
  }
  if (patch.restoreConflict !== undefined) state.restoreConflict = patch.restoreConflict;
  if (patch.restoreSlugConflict !== undefined) {
    state.restoreSlugConflict = patch.restoreSlugConflict;
  }
  if (patch.scheduleDue !== undefined) {
    const post = state.posts.find((candidate) => candidate.id === patch.scheduleDue);
    if (post?.status === 'SCHEDULED') post.scheduledAt = now - 1000;
  }
}

/* ---------- 파일 ---------- */

interface Slot {
  name: string;
  displayWidth: number;
  storeWidth: number;
  storeHeight: number;
  maxHeight: number | null;
  rule: 'ASPECT' | 'FIT' | 'MAX_HEIGHT';
  aspect: string | null;
  aspectMin: string | null;
  aspectMax: string | null;
  format: string;
  variants: number[];
}

/** 코어의 기본 슬롯 다섯 (`ImageSlots.defaults()`) */
const SLOTS: Slot[] = [
  {
    name: 'hero',
    displayWidth: 1280,
    storeWidth: 2560,
    storeHeight: 4096,
    maxHeight: null,
    rule: 'ASPECT',
    aspect: null,
    aspectMin: '16:9',
    aspectMax: '3:1',
    format: 'jpg',
    variants: [960, 1440, 1920, 2560],
  },
  {
    name: 'content',
    displayWidth: 760,
    storeWidth: 1520,
    storeHeight: 4096,
    maxHeight: 4096,
    rule: 'MAX_HEIGHT',
    aspect: null,
    aspectMin: null,
    aspectMax: null,
    format: 'jpg',
    variants: [480, 960, 1520],
  },
  {
    name: 'gallery',
    displayWidth: 1024,
    storeWidth: 2048,
    storeHeight: 2048,
    maxHeight: null,
    rule: 'FIT',
    aspect: null,
    aspectMin: null,
    aspectMax: null,
    format: 'jpg',
    variants: [480, 960, 1440, 2048],
  },
  {
    name: 'portrait',
    displayWidth: 320,
    storeWidth: 640,
    storeHeight: 4096,
    maxHeight: null,
    rule: 'ASPECT',
    aspect: '3:4',
    aspectMin: null,
    aspectMax: null,
    format: 'jpg',
    variants: [480, 640],
  },
  {
    name: 'logo',
    displayWidth: 400,
    storeWidth: 800,
    storeHeight: 800,
    maxHeight: null,
    rule: 'FIT',
    aspect: null,
    aspectMin: null,
    aspectMax: null,
    format: 'png',
    variants: [480, 800],
  },
];

/** 본문에 넣을 수 있는 동영상 출처 (`VideoProviders`의 기본 목록) */
export const VIDEO_PROVIDERS = [
  {
    id: 'youtube',
    label: 'YouTube',
    urlPatterns: [
      '^https?://(?:www\\.|m\\.)?youtube\\.com/watch\\?(?:.*&)?v=([A-Za-z0-9_-]{6,20})',
      '^https?://youtu\\.be/([A-Za-z0-9_-]{6,20})',
      '^https?://(?:www\\.)?youtube(?:-nocookie)?\\.com/(?:embed|shorts|live)/([A-Za-z0-9_-]{6,20})',
    ],
  },
  {
    id: 'vimeo',
    label: 'Vimeo',
    urlPatterns: [
      '^https?://(?:www\\.)?vimeo\\.com/([0-9]{1,20})',
      '^https?://player\\.vimeo\\.com/video/([0-9]{1,20})',
    ],
  },
];

interface ImageHeader {
  width: number;
  height: number;
  interlaced: boolean;
}

/** PNG·JPEG의 머리에서 가로·세로를 읽는다. 둘 다 아니면 null */
function readImageHeader(data: Buffer): ImageHeader | null {
  if (data.length >= 29 && data.readUInt32BE(0) === 0x89504e47) {
    return {
      width: data.readUInt32BE(16),
      height: data.readUInt32BE(20),
      interlaced: data[28] === 1,
    };
  }
  if (data.length < 4 || data[0] !== 0xff || data[1] !== 0xd8) return null;
  let at = 2;
  while (at + 9 < data.length) {
    const marker = data[at + 1] ?? 0;
    if (data[at] !== 0xff || marker === 0xff) {
      at += 1;
    } else if (marker >= 0xc0 && marker <= 0xcf && ![0xc4, 0xc8, 0xcc].includes(marker)) {
      // SOF: 길이(2) 정밀도(1) 세로(2) 가로(2)
      return {
        height: data.readUInt16BE(at + 5),
        width: data.readUInt16BE(at + 7),
        interlaced: false,
      };
    } else if (marker === 0x01 || (marker >= 0xd0 && marker <= 0xd8)) {
      at += 2;
    } else {
      at += 2 + data.readUInt16BE(at + 2);
    }
  }
  return { width: 0, height: 0, interlaced: false };
}

/**
 * 파일 이름으로 고르는 거부 사유(악성프로그램 검사 등 가짜 서버가 실제로 할 수 없는 판정).
 * 이름에 든 말: `virus` 차단, `later` 검사 불가(503), `locked` 검사할 수 없는 파일, `macro`·`.docm` 등 매크로 문서(422),
 * `broken` 저장 실패(500),
 * `toolarge` 용량 초과(413), `interlaced` 인터레이스(이미지), `tootall` 세로 초과(이미지)
 */
function rejectionByName(name: string, kind: 'image' | 'document'): UploadRejection | null {
  const lower = name.toLowerCase();
  if (lower.includes('virus')) return 'blocked';
  if (lower.includes('later')) return 'scanUnavailable';
  if (lower.includes('locked')) return 'unscannable';
  if (kind === 'document' && (lower.includes('macro') || /\.(docm|xlsm|pptm)$/.test(lower)))
    return 'macro';
  if (lower.includes('broken')) return 'failed';
  if (lower.includes('toolarge')) return kind === 'image' ? 'overLimit' : 'tooLarge';
  if (kind === 'image' && lower.includes('interlaced')) return 'interlaced';
  if (kind === 'image' && lower.includes('tootall')) return 'tooTall';
  return null;
}

const signature = (seconds: number) =>
  `exp=${Math.floor(Date.now() / 1000) + seconds}&sig=${randomBytes(9).toString('base64url')}`;

/** 서명된 임시 주소의 모양. 올린 파일은 그 내용을, 견본 파일은 `public/`의 견본 그림을 가리킨다 */
export function signedUrl(file: FakeFile, width?: number): string {
  if (file.data !== null || file.kind === 'DOCUMENT') {
    return `/__fake/media/${file.id}?${signature(PREVIEW_SECONDS)}`;
  }
  const small = (file.width ?? 0) <= 480 || (width !== undefined && width > 0 && width <= 480);
  return `/${small ? 'sample-480.svg' : 'sample-1440.svg'}?${signature(PREVIEW_SECONDS)}`;
}

const expiresAt = () => new Date(Date.now() + PREVIEW_SECONDS * 1000).toISOString();

interface Usage {
  owner: string;
  altState: AltState | null;
  public: boolean;
}

/** 이 파일이 쓰인 곳(휴지통에 든 글 포함) */
function usages(state: ContentState, fileId: string): Usage[] {
  const found: Usage[] = [];
  for (const post of state.posts) {
    const image = post.images.find((candidate) => candidate.fileId === fileId);
    if (image === undefined && !post.attachments.includes(fileId)) continue;
    found.push({
      owner: `${POST_MENU}:${post.id}`,
      altState: image?.altState ?? null,
      public: post.status === 'PUBLISHED' && post.deletedAt === null,
    });
  }
  for (const item of state.ordered) {
    if (item.image?.fileId !== fileId) continue;
    found.push({
      owner: `${ORDERED_MENU}:${item.id}`,
      altState: item.image.altState,
      public: item.deletedAt === null,
    });
  }
  for (const page of state.pages.values()) {
    const image = page.images.find((candidate) => candidate.fileId === fileId);
    if (image === undefined) continue;
    found.push({ owner: `${PAGE_MENU}:${page.locale}`, altState: image.altState, public: true });
  }
  return found;
}

function storeFile(
  state: ContentState,
  kind: FakeFile['kind'],
  upload: { name: string; type: string; data: Buffer },
  size: [number, number] | null,
): FakeFile {
  const file: FakeFile = {
    id: `f_${state.nextFileId}`,
    kind,
    name: upload.name,
    contentType: upload.type === '' ? 'application/octet-stream' : upload.type,
    sizeBytes: upload.data.length,
    width: size?.[0] ?? null,
    height: size?.[1] ?? null,
    createdAt: Date.now(),
    data: upload.data.length <= KEEP_BYTES ? upload.data : null,
  };
  state.nextFileId += 1;
  state.files.set(file.id, file);
  return file;
}

function routeFiles(state: ContentState, request: ContentRequest): Reply | null {
  const { method, path, url, form } = request;
  const key = `${method} ${path}`;

  if (key === 'GET /api/admin/image-slots') {
    return {
      status: 200,
      body: {
        available: true,
        limits: {
          maxBytes: IMAGE_MAX_BYTES,
          jpegPixels: 50_000_000,
          progressiveJpegPixels: 16_000_000,
          pngPixels: 16_000_000,
        },
        slots: SLOTS.map((slot) => ({
          ...slot,
          recommendedWidth: slot.storeWidth,
        })),
        changedSlots: [],
      },
    };
  }
  if (key === 'GET /api/admin/editor/video-providers') {
    return { status: 200, body: VIDEO_PROVIDERS };
  }
  if (key === 'POST /api/admin/files/images') {
    const upload = form?.files.get('file');
    if (upload === undefined) throw fieldError('file', MESSAGES.required);
    const slot = SLOTS.find((candidate) => candidate.name === form?.fields.get('slot'));
    if (slot === undefined) throw fieldError('slot', MESSAGES.unknownSlot);
    if ((form?.fields.get('defaultAlt') ?? '').trim().length > 500) {
      throw fieldError('defaultAlt', MESSAGES.defaultAltTooLong);
    }
    const byName = rejectionByName(upload.name, 'image');
    if (byName !== null) throw uploadRejected(byName);
    if (upload.data.length > IMAGE_MAX_BYTES) throw uploadRejected('overLimit');
    const header = readImageHeader(upload.data);
    if (header === null) {
      throw uploadRejected(
        'unsupported',
        '업로드할 수 없는 형식의 이미지입니다. JPEG와 PNG 이미지만 업로드할 수 있습니다.',
      );
    }
    if (header.interlaced) throw uploadRejected('interlaced');
    // 보관본: 슬롯의 보관 폭보다 넓으면 줄인다
    const scale = header.width > slot.storeWidth ? slot.storeWidth / header.width : 1;
    const width = Math.round(header.width * scale);
    const height = Math.round(header.height * scale);
    if (slot.maxHeight !== null && height > slot.maxHeight) {
      throw uploadRejected(
        'tooTall',
        `이미지의 세로가 너무 깁니다. 세로 ${slot.maxHeight}px 이하로 나눠서 업로드해 주세요.`,
      );
    }
    const file = storeFile(state, 'IMAGE', upload, [width, height]);
    return {
      status: 201,
      body: {
        fileId: file.id,
        name: file.name,
        width,
        height,
        sizeBytes: file.sizeBytes,
        previewUrl: signedUrl(file, 480),
        previewExpiresAt: expiresAt(),
        small: width < slot.storeWidth,
      },
    };
  }
  if (key === 'POST /api/admin/files/documents') {
    const upload = form?.files.get('file');
    if (upload === undefined) throw fieldError('file', MESSAGES.required);
    const byName = rejectionByName(upload.name, 'document');
    if (byName !== null) throw uploadRejected(byName);
    if (!DOCUMENT_EXTENSIONS.test(upload.name)) throw uploadRejected('unsupported');
    if (upload.data.length > DOCUMENT_MAX_BYTES) throw uploadRejected('tooLarge');
    const file = storeFile(state, 'DOCUMENT', upload, null);
    return {
      status: 201,
      body: { fileId: file.id, name: file.name, sizeBytes: file.sizeBytes },
    };
  }

  const match = /^\/api\/admin\/files\/([A-Za-z0-9_-]{1,64})(\/preview-url)?$/.exec(path);
  if (match === null) return null;
  const file = state.files.get(match[1] ?? '');
  if (file === undefined) throw notFound();
  if (method === 'GET' && match[2] !== undefined) {
    const width = Number(url.searchParams.get('width') ?? '0') || undefined;
    return {
      status: 200,
      body: {
        url: signedUrl(file, width),
        expiresAt: expiresAt(),
        name: file.name,
        width: file.width,
        height: file.height,
        sizeBytes: file.sizeBytes,
      },
    };
  }
  const used = usages(state, file.id);
  if (method === 'GET') {
    const owners = new Set(used.map((usage) => usage.owner));
    const editing =
      url.searchParams.has('ownerType') && url.searchParams.has('ownerId')
        ? `${url.searchParams.get('ownerType') ?? ''}:${url.searchParams.get('ownerId') ?? ''}`
        : null;
    const usedElsewhere =
      editing === null ? owners.size > 1 : [...owners].some((owner) => owner !== editing);
    const statuses: string[] = [];
    if (!used.some((usage) => usage.public)) statuses.push('private');
    if (used.some((usage) => usage.altState === 'REQUESTED')) statuses.push('altRequested');
    if (usedElsewhere) statuses.push('usedElsewhere');
    return {
      status: 200,
      body: {
        fileId: file.id,
        kind: file.kind,
        name: file.name,
        contentType: file.contentType,
        sizeBytes: file.sizeBytes,
        width: file.width,
        height: file.height,
        statuses,
        temporary: used.length === 0,
        ownerCount: owners.size,
        createdAt: new Date(file.createdAt).toISOString(),
      },
    };
  }
  if (method === 'DELETE') {
    // 글에 붙지 않은 임시 파일만 지운다. 붙은 파일은 그대로 둔다
    if (used.length === 0) state.files.delete(file.id);
    return { status: 204 };
  }
  return null;
}

/**
 * 로그인 검사 없이 주는 것(서명된 주소의 흉내): 올린 파일의 내용 `/__fake/media/{id}`와
 * 출력본 동영상 틀의 자리 `/__fake/embed/{출처}/{id}`(외부 망에 나가지 않게 로컬 주소를 쓴다).
 */
export function routeFakeAsset(state: ContentState, method: string, path: string): Reply | null {
  if (method !== 'GET') return null;
  const media = /^\/__fake\/media\/([A-Za-z0-9_-]{1,64})$/.exec(path);
  if (media !== null) {
    const file = state.files.get(media[1] ?? '');
    if (file === undefined) throw notFound();
    return {
      status: 200,
      raw:
        file.data === null
          ? { contentType: 'text/plain; charset=utf-8', data: `테스트 파일: ${file.name}` }
          : { contentType: file.contentType, data: file.data },
    };
  }
  const embed = /^\/__fake\/embed\/([a-z][a-z0-9]{1,31})\/([A-Za-z0-9_-]{1,64})$/.exec(path);
  if (embed !== null) {
    return {
      status: 200,
      raw: {
        contentType: 'text/html; charset=utf-8',
        data:
          '<!doctype html><html lang="ko"><head><meta charset="utf-8"><title>동영상 자리</title></head>' +
          `<body><p>동영상 자리 (${embed[1] ?? ''}: ${embed[2] ?? ''})</p></body></html>`,
      },
    };
  }
  return null;
}

/* ---------- 본문과 이미지 설명 ---------- */

const GENERIC_ALT = /^(이미지|사진|그림|image|img|photo|picture|pic)$/i;
const FILE_NAME_ALT = /^.*\.(png|jpe?g|gif|webp|svg|bmp|heic|heif|avif|tiff?)$/i;

const escapeHtml = (value: string) =>
  value
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;');

const stripTags = (html: string) => html.replace(/<[^>]*>/g, '');

/** 본문에 든 이미지의 파일 id(처음 나온 순서대로, 한 번씩) */
function fileIdsIn(html: string): string[] {
  const ids = new Set<string>();
  for (const match of html.matchAll(/<img\b[^>]*\bdata-kasl-file="([^"]*)"/g)) {
    ids.add(match[1] ?? '');
  }
  return [...ids];
}

/** 밝은 배경(흰색)과의 대비. 글자 색 검사에 쓴다 */
function contrastWithWhite(hex: string): number {
  const channel = (at: number) => {
    const value = Number.parseInt(hex.slice(at, at + 2), 16) / 255;
    return value <= 0.03928 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4;
  };
  const luminance = 0.2126 * channel(1) + 0.7152 * channel(3) + 0.0722 * channel(5);
  return 1.05 / (luminance + 0.05);
}

/**
 * 저장을 막는 본문의 문제(정화기가 고칠 수 없는 것). 실제 정화기는 본문을 다시 짓지만 여기서는 찾기만 한다:
 * 제목 없는 표, 제목 칸 없는 표, 허용하지 않는 출처의 동영상, 제목·소리·자막·화면 해설·대본을 갖추지 않은 동영상, 대비가 낮은 글자 색(흰 배경과 4.5:1 미만).
 */
function htmlIssues(html: string): string[] {
  const issues: string[] = [];
  const tables = html.match(/<table\b[\s\S]*?<\/table>/g) ?? [];
  const untitled = tables.filter((table) => {
    const title = /<span data-kasl-table-title(?:="")?>([\s\S]*?)<\/span>/.exec(table);
    return title === null || stripTags(title[1] ?? '').trim() === '';
  }).length;
  const headerless = tables.filter((table) => !/<th\b/.test(table)).length;
  const videos = [...html.matchAll(/<div\b[^>]*\bdata-kasl-video="([^"]*)"/g)].filter(
    (match) => !VIDEO_PROVIDERS.some((provider) => provider.id === match[1]),
  ).length;
  const colors = [...html.matchAll(/\bdata-kasl-color="(#[0-9a-fA-F]{6})"/g)].filter(
    (match) => contrastWithWhite(match[1] ?? '') < 4.5,
  ).length;
  if (colors > 0) {
    issues.push(
      `본문 배경과의 대비가 낮아 사용할 수 없는 글자 색이 ${colors}곳 있습니다. 더 진한 색으로 변경해 주세요.`,
    );
  }
  if (untitled > 0) {
    issues.push(`제목이 없는 표가 ${untitled}개 있습니다. 표 제목을 입력해 주세요.`);
  }
  if (headerless > 0) {
    issues.push(
      `제목 셀이 없는 표가 ${headerless}개 있습니다. 제목 행이나 제목 열을 지정해 주세요.`,
    );
  }
  if (videos > 0) issues.push(`넣을 수 없는 출처의 동영상이 ${videos}개 있습니다.`);
  // 동영상의 제목·소리·자막·화면 해설·대본 (`HtmlIssue.VIDEO_*`). 허용한 출처의 동영상만 본다
  const counts = new Map<keyof typeof VIDEO_ISSUE_TEXT, number>();
  for (const match of html.matchAll(
    /<div\b([^>]*\bdata-kasl-video="[^"]*"[^>]*)>([\s\S]*?)<\/div>/g,
  )) {
    const attributes = match[1] ?? '';
    const provider = attr(attributes, 'data-kasl-video');
    if (!VIDEO_PROVIDERS.some((candidate) => candidate.id === provider)) continue;
    for (const problem of fakeVideoProblems(attributes, stripTags(match[2] ?? '').trim())) {
      counts.set(problem, (counts.get(problem) ?? 0) + 1);
    }
  }
  for (const [problem, count] of counts) {
    issues.push(VIDEO_ISSUE_TEXT[problem].replace('{0}', String(count)));
  }
  return issues;
}

/** 여는 태그의 속성 값 하나(없으면 null). 값의 `&quot;` 등은 풀지 않는다 */
function attr(attributes: string, name: string): string | null {
  return new RegExp(`\\b${name}="([^"]*)"`).exec(attributes)?.[1] ?? null;
}

/** 서버의 `HtmlIssue.VIDEO_*` 문구 */
const VIDEO_ISSUE_TEXT = {
  title: '제목이 없는 동영상이 {0}개 있습니다. 동영상의 제목을 입력해 주세요.',
  sound:
    '소리를 선택하지 않은 동영상이 {0}개 있습니다. 동영상을 선택해 말소리, 음악·효과음, 소리 없음 중 하나를 선택해 주세요.',
  captions:
    '말소리가 있는데 자막을 확인하지 않은 동영상이 {0}개 있습니다. 자막이 있는지 확인해 체크해 주세요. 자막이 없으면 자막을 단 뒤에 추가해 주세요.',
  description:
    '화면 해설을 선택하지 않은 동영상이 {0}개 있습니다. 동영상을 선택해 화면 해설 항목 중 하나를 선택해 주세요.',
  described:
    '화면 해설판의 주소가 없거나 넣을 수 없는 출처인 동영상이 {0}개 있습니다. 해설판의 주소를 확인해 주세요.',
  transcript:
    '대본(화면 설명)이 없는 동영상이 {0}개 있습니다. 말소리가 없거나 한 사람만 말하는 동영상은 대본을 입력해 주세요.',
} as const;

/** 동영상 하나의 문제(서버 `HtmlCleaner.video`의 흉내. 해설판의 같은 영상·자막은 `described` 하나로 센다) */
function fakeVideoProblems(
  attributes: string,
  transcript: string,
): (keyof typeof VIDEO_ISSUE_TEXT)[] {
  const problems: (keyof typeof VIDEO_ISSUE_TEXT)[] = [];
  if ((attr(attributes, 'data-title') ?? '').trim() === '') problems.push('title');
  const sound = attr(attributes, 'data-sound');
  if (sound !== 'speech' && sound !== 'music' && sound !== 'none') problems.push('sound');
  if (sound === 'speech' && attr(attributes, 'data-captions') !== 'true') problems.push('captions');
  const description = attr(attributes, 'data-description');
  const choices =
    sound === 'speech'
      ? ['none-needed', 'talking-head', 'in-audio', 'separate']
      : sound === 'music'
        ? ['in-audio', 'separate']
        : [];
  if (choices.length > 0 && (description === null || !choices.includes(description))) {
    problems.push('description');
  }
  if (
    description === 'separate' &&
    choices.includes('separate') &&
    (!VIDEO_PROVIDERS.some(
      (provider) => provider.id === attr(attributes, 'data-described-video'),
    ) ||
      (attr(attributes, 'data-described-id') ?? '') === '' ||
      attr(attributes, 'data-described-captions') !== 'true')
  ) {
    problems.push('described');
  }
  const needsTranscript =
    sound === 'music' || sound === 'none' || (sound === 'speech' && description === 'talking-head');
  if (needsTranscript && transcript === '') problems.push('transcript');
  return problems;
}

/** 요청의 이미지 설명 하나를 읽는다(형식 검사) */
export function readDescription(raw: unknown, field: string): ImageDescription {
  const value = typeof raw === 'object' && raw !== null ? (raw as Record<string, unknown>) : {};
  const fileId = typeof value['fileId'] === 'string' ? value['fileId'] : '';
  if (fileId.trim() === '' || fileId.length > 64) {
    throw fieldError(`${field}.fileId`, MESSAGES.required);
  }
  const altState = value['altState'];
  if (typeof altState !== 'string' || !ALT_STATES.includes(altState)) {
    throw fieldError(`${field}.altState`, MESSAGES.required);
  }
  const alt = typeof value['alt'] === 'string' ? value['alt'] : '';
  const longDescription =
    typeof value['longDescription'] === 'string' ? value['longDescription'] : '';
  if (alt.length > 500) throw fieldError(`${field}.alt`, '500자까지 입력할 수 있습니다.');
  if (longDescription.length > 5000) {
    throw fieldError(`${field}.longDescription`, '5000자까지 입력할 수 있습니다.');
  }
  return {
    fileId,
    altState: altState as AltState,
    alt,
    longDescription,
    focalPoint: readFocalPoint(value['focalPoint'], field),
  };
}

/** 요청의 기준점. 보내지 않았으면 null("그대로 둔다"), 값은 0~1이고 소수 셋째 자리로 맞춘다 */
function readFocalPoint(raw: unknown, field: string): { x: number; y: number } | null {
  if (raw === undefined || raw === null) return null;
  const { x, y } = raw as { x?: unknown; y?: unknown };
  const valid = (value: unknown): value is number =>
    typeof value === 'number' && value >= 0 && value <= 1;
  if (!valid(x) || !valid(y)) throw fieldError(`${field}.focalPoint`, MESSAGES.required);
  const round = (value: number) => Math.round(value * 1000) / 1000;
  return { x: round(x), y: round(y) };
}

/**
 * 한 자리의 이미지를 `fileIds`로 맞추고 설명을 반영한 결과를 돌려준다 (`LinkedImages.save`). 상태는 바꾸지 않는다.
 *
 * - 새로 붙는 파일이 없거나 이미지가 아니면 400 (`field`)
 * - 대체 텍스트가 비었거나 설명이 아니면(파일 이름, "사진") 400 (`field`)
 * - 공개 중인 글의 이미지를 설명 요청으로 바꾸면 409 `description-required`와 `imageCount`
 * - 요청이 기준점을 보내지 않았으면 가진 값을 그대로 둔다
 * - 설명 상태를 정하지 않은 이미지가 남으면 400 (`field`)
 */
export function saveImages(
  state: ContentState,
  before: ImageDescription[],
  fileIds: string[],
  descriptions: ImageDescription[],
  field: string,
  ownerPublic: boolean,
): ImageDescription[] {
  const next = new Map<string, ImageDescription | null>();
  let requested = 0;
  for (const fileId of fileIds) {
    const linked = before.find((candidate) => candidate.fileId === fileId);
    if (linked === undefined && state.files.get(fileId)?.kind !== 'IMAGE') {
      throw fieldError(field, MESSAGES.unknownFile);
    }
    next.set(fileId, linked ?? null);
  }
  for (const input of descriptions) {
    if (!next.has(input.fileId)) continue;
    let described: ImageDescription;
    const current = next.get(input.fileId) ?? null;
    // 기준점을 보내지 않은 요청은 가진 값을 그대로 둔다
    const focalPoint = input.focalPoint ?? current?.focalPoint ?? null;
    if (input.altState === 'DESCRIBED') {
      const alt = input.alt.trim();
      if (alt === '') throw fieldError(field, MESSAGES.altRequired);
      const name = state.files.get(input.fileId)?.name ?? '';
      if (
        GENERIC_ALT.test(alt) ||
        FILE_NAME_ALT.test(alt) ||
        alt.toLowerCase() === name.toLowerCase()
      ) {
        throw fieldError(field, MESSAGES.altNotDescriptive);
      }
      described = { ...input, alt, focalPoint };
    } else {
      described = { ...input, alt: '', focalPoint };
    }
    const same =
      current !== null &&
      current.altState === described.altState &&
      current.alt === described.alt &&
      current.longDescription === described.longDescription;
    if (!same && described.altState === 'REQUESTED' && ownerPublic) requested += 1;
    next.set(input.fileId, described);
  }
  if (requested > 0) {
    throw new Problem(
      409,
      'description-required',
      `이미 공개된 글에는 설명을 요청한 이미지(${requested}개)를 추가할 수 없습니다. 설명을 입력하거나, 글을 임시로 돌린 뒤 요청해 주세요.`,
      { imageCount: requested },
    );
  }
  return fileIds.map((fileId) => {
    const described = next.get(fileId) ?? null;
    if (described === null) throw fieldError(field, MESSAGES.descriptionUndecided);
    return described;
  });
}

/**
 * 요청의 `body`(`{ html, images }`)를 검사해 저장할 값을 돌려준다 (`HtmlBodies.save`).
 * 본문의 문제는 400 `validation`의 `errors[].field = 'body.html'`, 이미지의 문제는 `'body.images'`다.
 */
export function saveBody(
  state: ContentState,
  body: Record<string, unknown>,
  before: ImageDescription[],
  ownerPublic: boolean,
): { html: string; images: ImageDescription[] } {
  const raw = body['body'];
  if (typeof raw !== 'object' || raw === null) throw fieldError('body', MESSAGES.required);
  const { html, images } = raw as { html?: unknown; images?: unknown };
  if (typeof html !== 'string') throw fieldError('body.html', MESSAGES.required);
  if (html.length > 1_000_000) {
    throw fieldError('body.html', '1000000자까지 입력할 수 있습니다.');
  }
  const descriptions = (Array.isArray(images) ? images : []).map((image, index) =>
    readDescription(image, `body.images[${index}]`),
  );
  const issues = htmlIssues(html);
  if (issues.length > 0) {
    throw new Problem(400, 'validation', '입력한 내용을 확인해 주세요.', {
      errors: issues.map((message) => ({ field: 'body.html', message })),
    });
  }
  return {
    html,
    images: saveImages(state, before, fileIdsIn(html), descriptions, 'body.images', ownerPublic),
  };
}

/**
 * 회원이 쓴 본문의 저장 (`MemberBodies.save`): 접근성 문제로 거부하지 않고, 새로 넣은 이미지는 그 회원이 올린 것만 받는다.
 * 읽을 것이 없는 본문은 400이다.
 */
export function saveMemberBody(
  state: ContentState,
  body: Record<string, unknown>,
  before: ImageDescription[],
  isOwn: (fileId: string) => boolean,
): { html: string; images: ImageDescription[] } {
  const raw = body['body'];
  if (typeof raw !== 'object' || raw === null) throw fieldError('body', MESSAGES.required);
  const { html, images } = raw as { html?: unknown; images?: unknown };
  if (typeof html !== 'string') throw fieldError('body.html', MESSAGES.required);
  if (html.length > 200_000) {
    throw fieldError('body.html', '200000자까지 입력할 수 있습니다.');
  }
  const fileIds = fileIdsIn(html);
  if (fileIds.some((id) => !before.some((image) => image.fileId === id) && !isOwn(id))) {
    throw fieldError('body.images', MESSAGES.unknownFile);
  }
  if (fileIds.length === 0 && !/data-kasl-video=/.test(html) && stripTags(html).trim() === '') {
    throw fieldError('body.html', MESSAGES.required);
  }
  const descriptions = (Array.isArray(images) ? images : []).map((image, index) =>
    readDescription(image, `body.images[${index}]`),
  );
  return { html, images: saveImages(state, before, fileIds, descriptions, 'body.images', true) };
}

/** 회원이 쓴 본문의 출력 (`MemberBodies.render`): 바깥 링크에 `rel="ugc nofollow noopener"`가 붙는다 */
export function renderMemberBody(
  state: ContentState,
  html: string,
  images: ImageDescription[],
): string {
  return renderBody(state, html, images).replace(
    /<a\b((?:(?!\brel=)[^>])*\bhref="https?:[^>]*)>/g,
    '<a$1 rel="ugc nofollow noopener">',
  );
}

/** 어두운 배경에서 쓸 색(흉내): 흰색 쪽으로 섞어 밝힌다 */
function lighten(hex: string): string {
  const mix = (at: number) =>
    Math.round(Number.parseInt(hex.slice(at, at + 2), 16) * 0.4 + 255 * 0.6)
      .toString(16)
      .padStart(2, '0');
  return `#${mix(1)}${mix(3)}${mix(5)}`;
}

/**
 * 저장본을 출력본 모양으로 바꾼다 (미리보기라 설명 요청 이미지도 나온다).
 * 정규식 치환이라 표의 `scope`·`headers`는 넣지 않는다. 동영상 틀의 주소는 로컬 주소다.
 */
export function renderBody(state: ContentState, html: string, images: ImageDescription[]): string {
  const query = signature(PREVIEW_SECONDS);
  let videos = 0;
  let untitled = 0;
  return html
    .replace(/<img\b[^>]*\bdata-kasl-file="([^"]*)"[^>]*>/g, (_tag, fileId: string) => {
      const file = state.files.get(fileId);
      const described = images.find((candidate) => candidate.fileId === fileId);
      if (file?.kind !== 'IMAGE' || file.width === null || file.height === null) return '';
      const full = signedUrl(file);
      const candidates =
        file.data === null && file.width > 480
          ? `/sample-480.svg?${query} 480w, ${full} ${file.width}w`
          : `${full} ${file.width}w`;
      const alt = described?.altState === 'DESCRIBED' ? described.alt : '';
      const image =
        `<img src="${full}" srcset="${candidates}" sizes="(min-width: 760px) 760px, 100vw" ` +
        `width="${file.width}" height="${file.height}" alt="${escapeHtml(alt)}" loading="lazy" decoding="async">`;
      const lines = (described?.longDescription ?? '')
        .split('\n')
        .map((line) => line.trim())
        .filter((line) => line !== '');
      if (lines.length === 0) return image;
      return (
        `${image}<details data-kasl-long-description><summary>이미지 내용 글로 보기</summary>` +
        `${lines.map((line) => `<p>${escapeHtml(line)}</p>`).join('')}</details>`
      );
    })
    .replace(
      /<span data-kasl-color="(#[0-9a-fA-F]{6})">/g,
      (_tag, color: string) =>
        `<span data-kasl-color="${color}" style="--kasl-text-light:${color};--kasl-text-dark:${lighten(color)}">`,
    )
    .replace(
      /(<a\b[^>]*\btarget="_blank"[^>]*>)([\s\S]*?)<\/a>/g,
      (_tag, open: string, inner: string) =>
        `${open}${inner}<span data-kasl-new-window> (새 창)</span></a>`,
    )
    .replace(
      /<div\b([^>]*\bdata-kasl-video="([^"]*)"[^>]*)>([\s\S]*?)<\/div>/g,
      (_tag, attributes: string, providerId: string, inner: string) => {
        // 서버의 `BodyHtmlRenderer.video`와 같은 모양
        videos += 1;
        const provider = VIDEO_PROVIDERS.find((candidate) => candidate.id === providerId);
        const videoId = /\bdata-video-id="([A-Za-z0-9_-]{1,64})"/.exec(attributes)?.[1];
        const transcript = stripTags(inner).trim();
        const transcriptId = `kasl-fake-v${String(videos)}-transcript`;
        let title = attr(attributes, 'data-title') ?? '';
        if (title.trim() === '' && provider !== undefined) {
          untitled += 1;
          title = `${provider.label} 동영상 ${String(untitled)}`;
        }
        const describedBy =
          attr(attributes, 'data-description') === 'talking-head' && transcript !== ''
            ? ` aria-describedby="${transcriptId}"`
            : '';
        const frame =
          provider === undefined || videoId === undefined
            ? ''
            : `<iframe src="/__fake/embed/${provider.id}/${videoId}" title="${title}" ` +
              `loading="lazy" referrerpolicy="strict-origin-when-cross-origin" allowfullscreen=""${describedBy}></iframe>`;
        const describedId = attr(attributes, 'data-described-id');
        const describedProvider = VIDEO_PROVIDERS.find(
          (candidate) => candidate.id === attr(attributes, 'data-described-video'),
        );
        const describedLink =
          frame !== '' &&
          attr(attributes, 'data-description') === 'separate' &&
          describedProvider !== undefined &&
          describedId !== null
            ? `<p data-kasl-described-version=""><a href="/__fake/embed/${describedProvider.id}/${describedId}">` +
              `'${title}' 화면 해설판 보기</a></p>`
            : '';
        const note =
          attr(attributes, 'data-sound') === 'music'
            ? '<p data-kasl-video-note="">이 영상의 소리는 배경 음악뿐입니다.</p>'
            : '';
        return (
          `<div${attributes}>${frame}${describedLink}${note}` +
          `${transcript === '' ? '' : `<div data-kasl-transcript id="${transcriptId}"><p><strong>동영상 대본</strong></p><p>${transcript}</p></div>`}</div>`
        );
      },
    );
}

/* ---------- 공통 ---------- */

export function iso(at: number): string;
export function iso(at: number | null): string | null;
export function iso(at: number | null): string | null {
  return at === null ? null : new Date(at).toISOString();
}

export function requireText(body: Record<string, unknown>, field: string, max: number): string {
  const value = body[field];
  if (typeof value !== 'string' || value.trim() === '') throw fieldError(field, MESSAGES.required);
  if (value.length > max) throw fieldError(field, `${max}자까지 입력할 수 있습니다.`);
  return value;
}

/** 요청의 `version`. 없으면 null */
export function sentVersion(body: Record<string, unknown>): number | null {
  const sent = body['version'];
  return sent === undefined || sent === null ? null : Number(sent);
}

export function localeOf(tag: unknown): string {
  if (typeof tag !== 'string' || tag.trim() === '') return DEFAULT_LOCALE;
  if (!LOCALES.includes(tag)) throw fieldError('locale', MESSAGES.unknownLocale);
  return tag;
}

export function requirePermission(request: ContentRequest, menu: string, action: string): void {
  if (!request.can(menu, action)) throw forbidden(MESSAGES.forbidden);
}

/* ---------- 견본 게시물 ---------- */

const missingDescriptions = (post: FakePost) =>
  post.images.filter((image) => image.altState === 'REQUESTED').length;

export const descriptionRequired = (count: number) =>
  new Problem(
    409,
    'description-required',
    `설명이 필요한 이미지가 ${count}개 있어 공개할 수 없습니다. 이미지 설명을 채운 뒤 다시 시도해 주세요.`,
    { imageCount: count },
  );

function postItem(post: FakePost) {
  return {
    id: post.id,
    title: post.title,
    startsOn: post.startsOn,
    endsOn: post.endsOn,
    venue: post.venue,
    locale: post.locale,
    status: post.status,
    publishedAt: iso(post.publishedAt),
    scheduledAt: iso(post.scheduledAt),
    updatedAt: iso(post.updatedAt),
    version: post.version,
    // AI 도움 기록(`kasl-ai`). 기록이 없으면 `null`이다
    aiAssist: post.aiAssist ?? null,
    tags: post.tags ?? [],
  };
}

/** 태그 정규화(`TagNames`): 앞뒤·이어진 공백, 앞의 #, 대소문자를 가리지 않는 중복. 규칙에 어긋나면 400 */
function readTags(
  state: ContentState,
  body: Record<string, unknown>,
  post: FakePost | null,
): string[] {
  const raw = Array.isArray(body['tags']) ? (body['tags'] as unknown[]) : [];
  const byKey = new Map<string, string>();
  for (const value of raw) {
    if (typeof value !== 'string') continue;
    const name = value
      .normalize('NFC')
      .replace(/\s+/gu, ' ')
      .trim()
      .replace(/^[#\s]+/u, '');
    if (name === '') continue;
    if ((name.match(/./gsu) ?? []).length > 30)
      throw fieldError('tags', '태그는 30자까지 입력할 수 있습니다.');
    if (/[/\\?#%,]/u.test(name))
      throw fieldError('tags', '태그에는 / \\ ? # % , 를 사용할 수 없습니다.');
    const key = name.toLowerCase();
    if (!byKey.has(key)) byKey.set(key, name);
  }
  if (byKey.size > 10) throw fieldError('tags', '태그는 10개까지 붙일 수 있습니다.');
  // 같은 기능·언어에 이미 쓰인 태그면 그 모양을 따른다
  const locale = post?.locale ?? localeOf(body['locale']);
  return [...byKey.entries()].map(([key, name]) => {
    for (const other of state.posts) {
      if (other === post || other.locale !== locale) continue;
      const used = (other.tags ?? []).find((tag) => tag.toLowerCase() === key);
      if (used !== undefined) return used;
    }
    return name;
  });
}

/** 공개 글에 붙은 태그와 글 수(`Tags.publicTags`): 많이 쓰인 것부터, 같으면 이름 순 */
function publicTagCounts(state: ContentState, locale: string): { name: string; count: number }[] {
  const counts = new Map<string, { name: string; count: number }>();
  for (const post of publishedPosts(state, locale)) {
    for (const tag of post.tags ?? []) {
      const key = tag.toLowerCase();
      const entry = counts.get(key) ?? { name: tag, count: 0 };
      entry.count += 1;
      counts.set(key, entry);
    }
  }
  return [...counts.values()].sort((a, b) => b.count - a.count || a.name.localeCompare(b.name));
}

function postDetail(state: ContentState, post: FakePost) {
  return {
    id: post.id,
    title: post.title,
    startsOn: post.startsOn,
    endsOn: post.endsOn,
    venue: post.venue,
    locale: post.locale,
    status: post.status,
    publishedAt: iso(post.publishedAt),
    scheduledAt: iso(post.scheduledAt),
    body: { html: post.html, images: post.images },
    attachments: post.attachments.flatMap((fileId) => {
      const file = state.files.get(fileId);
      return file === undefined ? [] : [{ fileId, name: file.name, sizeBytes: file.sizeBytes }];
    }),
    missingDescriptions: missingDescriptions(post),
    updatedAt: iso(post.updatedAt),
    version: post.version,
    // AI 도움 기록(`kasl-ai`). 기록이 없으면 `null`이다
    aiAssist: post.aiAssist ?? null,
  };
}

/** 예약 시각이 된 글을 공개한다(백엔드의 예약 작업). 설명이 필요한 이미지가 남은 글은 그대로 둔다 */
function publishDue(state: ContentState, now: number): void {
  for (const post of state.posts) {
    if (post.status !== 'SCHEDULED' || post.deletedAt !== null) continue;
    if (post.scheduledAt === null || post.scheduledAt > now || missingDescriptions(post) > 0) {
      continue;
    }
    post.status = 'PUBLISHED';
    post.publishedAt ??= now;
    post.scheduledAt = null;
    post.version += 1;
    post.updatedAt = now;
  }
}

/** 첨부 문서의 파일 id 목록을 읽는다. 새로 붙는 것은 있는 문서여야 한다 */
export function readAttachments(
  state: ContentState,
  body: Record<string, unknown>,
  before: string[],
): string[] {
  const raw = body['attachmentFileIds'];
  const ids = (Array.isArray(raw) ? raw : []).map((value) => String(value));
  for (const fileId of ids) {
    if (!before.includes(fileId) && state.files.get(fileId)?.kind !== 'DOCUMENT') {
      throw fieldError('attachmentFileIds', MESSAGES.unknownFile);
    }
  }
  return [...new Set(ids)];
}

/** 행사 날짜와 장소 (`ExamplePostRequest`의 검증과 `ExamplePostService.requireEventDates`) */
function readEvent(body: Record<string, unknown>): Pick<FakePost, 'startsOn' | 'endsOn' | 'venue'> {
  const startsOn = requireText(body, 'startsOn', 10);
  const venue = requireText(body, 'venue', 100);
  const endsOn = typeof body['endsOn'] === 'string' ? body['endsOn'] : null;
  if (endsOn !== null && endsOn < startsOn) throw fieldError('endsOn', MESSAGES.endsBeforeStarts);
  return { startsOn, endsOn, venue };
}

function routePosts(state: ContentState, request: ContentRequest): Reply | null {
  const { method, path, url, body } = request;
  const base = '/api/admin/example-posts';
  const now = Date.now();
  const live = () => state.posts.filter((post) => post.deletedAt === null);

  if (path === base && method === 'GET') {
    requirePermission(request, POST_MENU, 'VIEW');
    const q = (url.searchParams.get('q') ?? '').trim().toLowerCase();
    // 언어 필터: 비면 모든 언어
    const locale = url.searchParams.get('locale') ?? '';
    const found = live()
      .filter((post) => q === '' || post.title.toLowerCase().includes(q))
      .filter((post) => locale === '' || post.locale === locale)
      .sort((a, b) => b.id - a.id);
    return { status: 200, body: paged(found.map(postItem), url) };
  }
  if (path === base && method === 'POST') {
    requirePermission(request, POST_MENU, 'CREATE');
    const title = requireText(body, 'title', 200);
    // 본문의 형식 오류(`body` 없음)가 언어 검사보다 먼저다
    if (typeof body['body'] !== 'object' || body['body'] === null) {
      throw fieldError('body', MESSAGES.required);
    }
    const event = readEvent(body);
    const locale = localeOf(body['locale']);
    const saved = saveBody(state, body, [], false);
    const post: FakePost = {
      id: state.nextPostId,
      title,
      ...event,
      locale,
      status: 'DRAFT',
      publishedAt: null,
      scheduledAt: null,
      html: saved.html,
      images: saved.images,
      attachments: readAttachments(state, body, []),
      updatedAt: now,
      version: 0,
      deletedAt: null,
      views: 0,
      aiAssist: claimAiAssist(null, body),
    };
    post.tags = readTags(state, body, post);
    state.nextPostId += 1;
    state.posts.push(post);
    return { status: 201, body: postDetail(state, post) };
  }

  const match = /^\/api\/admin\/example-posts\/(\d+)(\/preview|\/status)?$/.exec(path);
  if (match === null) return null;
  const action = match[2] ?? '';
  const find = () => {
    const post = live().find((candidate) => candidate.id === Number(match[1]));
    if (post === undefined) throw notFound();
    return post;
  };

  if (method === 'GET' && action === '') {
    requirePermission(request, POST_MENU, 'VIEW');
    return { status: 200, body: postDetail(state, find()) };
  }
  if (method === 'GET' && action === '/preview') {
    requirePermission(request, POST_MENU, 'VIEW');
    const post = find();
    return {
      status: 200,
      body: {
        id: post.id,
        title: post.title,
        startsOn: post.startsOn,
        endsOn: post.endsOn,
        venue: post.venue,
        locale: post.locale,
        publishedAt: iso(post.publishedAt),
        renderedHtml: renderBody(state, post.html, post.images),
        attachments: post.attachments.flatMap((fileId) => {
          const file = state.files.get(fileId);
          if (file === undefined) return [];
          return [
            {
              name: file.name,
              url: signedUrl(file),
              sizeBytes: file.sizeBytes,
              contentType: file.contentType,
            },
          ];
        }),
        views: post.views,
        aiAssist: publicAiAssist(post.aiAssist),
        tags: post.tags ?? [],
      },
    };
  }
  if (method === 'PUT' && action === '') {
    requirePermission(request, POST_MENU, 'UPDATE');
    const title = requireText(body, 'title', 200);
    if (typeof body['body'] !== 'object' || body['body'] === null) {
      throw fieldError('body', MESSAGES.required);
    }
    const event = readEvent(body);
    const post = find();
    if (sentVersion(body) !== post.version) throw conflict(STALE_VERSION);
    const saved = saveBody(state, body, post.images, post.status === 'PUBLISHED');
    const attachments = readAttachments(state, body, post.attachments);
    // 공개 중인 글을 고치면서 설명 없는 이미지가 생기지 않았는지 본다 (`Publishing.verify`)
    const missing = saved.images.filter((image) => image.altState === 'REQUESTED').length;
    if (post.status === 'PUBLISHED' && missing > 0) throw descriptionRequired(missing);
    Object.assign(post, {
      title,
      ...event,
      html: saved.html,
      images: saved.images,
      attachments,
      updatedAt: now,
      version: post.version + 1,
      aiAssist: claimAiAssist(post.aiAssist, body),
      tags: readTags(state, body, post),
    });
    return { status: 200, body: postDetail(state, post) };
  }
  if (method === 'POST' && action === '/status') {
    requirePermission(request, POST_MENU, 'UPDATE');
    const target = body['status'];
    if (typeof target !== 'string' || !STATUSES.includes(target)) {
      throw fieldError('status', MESSAGES.required);
    }
    const post = find();
    // 요청의 version은 꼭 있어야 하는 값이다(없으면 0으로 읽힌다)
    if ((sentVersion(body) ?? 0) !== post.version) throw conflict(STALE_VERSION);
    const snapshot = () => JSON.stringify([post.status, post.publishedAt, post.scheduledAt]);
    const before = snapshot();
    if (target === 'SCHEDULED') {
      // 예약은 설명이 필요한 이미지가 있어도 걸린다(그 시각까지 채우면 된다)
      const publishAt = body['publishAt'];
      if (typeof publishAt !== 'string' || publishAt === '') {
        throw fieldError('publishAt', MESSAGES.scheduleTimeRequired);
      }
      const at = Date.parse(publishAt);
      if (Number.isNaN(at)) throw fieldError('publishAt', MESSAGES.scheduleTimeRequired);
      if (at <= now) throw fieldError('publishAt', MESSAGES.scheduleInPast);
      post.status = 'SCHEDULED';
      post.scheduledAt = at;
    } else if (target !== post.status) {
      if (target === 'PUBLISHED') {
        const missing = missingDescriptions(post);
        if (missing > 0) throw descriptionRequired(missing);
        // 숨겼다가 다시 공개해도 처음 공개한 시각은 바뀌지 않는다
        post.publishedAt ??= now;
      }
      post.status = target as PublishStatus;
      post.scheduledAt = null;
    }
    // 이미 그 상태면 아무것도 바뀌지 않는다(버전도 그대로)
    if (before !== snapshot()) {
      post.version += 1;
      post.updatedAt = now;
    }
    return { status: 200, body: postDetail(state, post) };
  }
  if (method === 'DELETE' && action === '') {
    requirePermission(request, POST_MENU, 'DELETE');
    const post = find();
    // 휴지통으로 옮기면 공개는 숨김으로, 예약은 임시로 내려간다
    if (post.status === 'PUBLISHED') post.status = 'HIDDEN';
    if (post.status === 'SCHEDULED') post.status = 'DRAFT';
    post.scheduledAt = null;
    post.deletedAt = now;
    post.version += 1;
    return { status: 204 };
  }
  return null;
}

/** 견본 게시물의 번역 연결 (`ExamplePostFeature`의 `withTranslation`) */
export function postTranslations(state: ContentState): FakeTranslationSource {
  const view = (post: FakePost): FakeTranslatable => ({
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
    type: POST_MENU,
    menu: POST_MENU,
    all: () => state.posts.filter((post) => post.deletedAt === null).map(view),
    setGroup: (id, groupId) => {
      const post = state.posts.find((candidate) => candidate.id === id);
      if (post !== undefined) post.groupId = groupId;
    },
    create: (source, draft) => {
      const saved = saveBody(state, { body: draft.body }, [], false);
      // 행사 날짜와 장소는 원문에서 이어받는다
      const original = state.posts.find((candidate) => candidate.id === source.id);
      const post: FakePost = {
        id: state.nextPostId,
        title: draft.title,
        startsOn: original?.startsOn ?? '',
        endsOn: original?.endsOn ?? null,
        venue: original?.venue ?? '',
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
        views: 0,
        groupId: source.groupId,
        aiAssist: draft.aiAssist,
      };
      state.nextPostId += 1;
      state.posts.push(post);
      return view(post);
    },
  };
}

/* ---------- 견본 정렬 목록 ---------- */

const orderedView = ({ id, name, description, image, sortOrder, version }: FakeOrdered) => ({
  id,
  name,
  description,
  image,
  sortOrder,
  version,
});

function routeOrdered(state: ContentState, request: ContentRequest): Reply | null {
  const { method, path, body } = request;
  const base = '/api/admin/example-ordered-items';
  const now = Date.now();
  const live = () =>
    state.ordered
      .filter((item) => item.deletedAt === null)
      .sort((a, b) => a.sortOrder - b.sortOrder || a.id - b.id);

  /** 요청의 이름·설명·이미지를 읽는다. 공개 상태가 없는 기능이라("있으면 공개") 설명 요청 이미지는 409다 */
  const read = () => {
    const name = requireText(body, 'name', 100);
    const description = body['description'];
    if (typeof description !== 'string') throw fieldError('description', MESSAGES.required);
    if (description.length > 1000) {
      throw fieldError('description', '1000자까지 입력할 수 있습니다.');
    }
    const raw = body['image'];
    const image = raw === undefined || raw === null ? null : readDescription(raw, 'image');
    return { name, description, image };
  };
  const saveImage = (image: ImageDescription | null, before: ImageDescription | null) =>
    image === null
      ? null
      : (saveImages(
          state,
          before === null ? [] : [before],
          [image.fileId],
          [image],
          'image',
          true,
        )[0] ?? null);

  if (path === base && method === 'GET') {
    requirePermission(request, ORDERED_MENU, 'VIEW');
    return { status: 200, body: live().map(orderedView) };
  }
  if (path === base && method === 'POST') {
    requirePermission(request, ORDERED_MENU, 'CREATE');
    const input = read();
    const item: FakeOrdered = {
      id: state.nextOrderedId,
      name: input.name,
      description: input.description,
      image: saveImage(input.image, null),
      // 새 항목은 맨 끝에 둔다
      sortOrder: Math.max(-1, ...live().map((candidate) => candidate.sortOrder)) + 1,
      version: 0,
      deletedAt: null,
    };
    state.nextOrderedId += 1;
    state.ordered.push(item);
    return { status: 201, body: orderedView(item) };
  }
  if (path === `${base}/order` && method === 'PUT') {
    requirePermission(request, ORDERED_MENU, 'UPDATE');
    const raw = body['ids'];
    const ids = (Array.isArray(raw) ? raw : []).map(Number);
    if (ids.length === 0) throw fieldError('ids', MESSAGES.required);
    const current = live();
    // 지금 있는 항목을 빠짐없이 한 번씩 담아야 한다(그사이 누가 더하거나 지웠으면 거부)
    const matches =
      ids.length === current.length &&
      new Set(ids).size === ids.length &&
      current.every((item) => ids.includes(item.id));
    if (!matches) throw fieldError('ids', MESSAGES.reorderMismatch);
    for (const item of current) {
      const sortOrder = ids.indexOf(item.id);
      if (item.sortOrder !== sortOrder) {
        item.sortOrder = sortOrder;
        item.version += 1;
      }
    }
    return { status: 200, body: live().map(orderedView) };
  }

  const match = /^\/api\/admin\/example-ordered-items\/(\d+)$/.exec(path);
  if (match === null) return null;
  const find = () => {
    const item = live().find((candidate) => candidate.id === Number(match[1]));
    if (item === undefined) throw notFound();
    return item;
  };
  if (method === 'GET') {
    requirePermission(request, ORDERED_MENU, 'VIEW');
    return { status: 200, body: orderedView(find()) };
  }
  if (method === 'PUT') {
    requirePermission(request, ORDERED_MENU, 'UPDATE');
    const input = read();
    const item = find();
    if (sentVersion(body) !== item.version) throw conflict(STALE_VERSION);
    const image = saveImage(input.image, item.image);
    Object.assign(item, {
      name: input.name,
      description: input.description,
      image,
      version: item.version + 1,
    });
    return { status: 200, body: orderedView(item) };
  }
  if (method === 'DELETE') {
    requirePermission(request, ORDERED_MENU, 'DELETE');
    const item = find();
    item.deletedAt = now;
    item.version += 1;
    return { status: 204 };
  }
  return null;
}

/* ---------- 견본 페이지 ---------- */

function routePage(state: ContentState, request: ContentRequest): Reply | null {
  const { method, path, url, body } = request;
  if (path !== '/api/admin/example-page') return null;
  const view = (page: FakePage) => ({
    locale: page.locale,
    title: page.title,
    body: { html: page.html, images: page.images },
    updatedAt: iso(page.updatedAt),
    version: page.version,
  });
  if (method === 'GET') {
    requirePermission(request, PAGE_MENU, 'VIEW');
    const locale = localeOf(url.searchParams.get('locale'));
    const page = state.pages.get(locale);
    // 아직 저장한 적이 없는 언어판은 빈 값과 version = null이다
    if (page === undefined) {
      return {
        status: 200,
        body: { locale, title: '', body: { html: '', images: [] }, updatedAt: null, version: null },
      };
    }
    return { status: 200, body: view(page) };
  }
  if (method === 'PUT') {
    requirePermission(request, PAGE_MENU, 'UPDATE');
    const title = requireText(body, 'title', 200);
    if (typeof body['body'] !== 'object' || body['body'] === null) {
      throw fieldError('body', MESSAGES.required);
    }
    const locale = localeOf(body['locale']);
    const found = state.pages.get(locale);
    const version = sentVersion(body);
    // 처음 저장인 줄 알았는데 이미 있거나, 읽은 뒤에 다른 사람이 먼저 고쳤으면 409
    if (found === undefined ? version !== null : version !== found.version) {
      throw conflict(STALE_VERSION);
    }
    // 저장하면 바로 공개되는 기능이라 설명 요청 이미지는 409다
    const saved = saveBody(state, body, found?.images ?? [], true);
    const page: FakePage = {
      locale,
      title,
      html: saved.html,
      images: saved.images,
      updatedAt: Date.now(),
      version: found === undefined ? 0 : found.version + 1,
    };
    state.pages.set(locale, page);
    return { status: 200, body: view(page) };
  }
  return null;
}

/* ---------- 휴지통 ---------- */

const trashTypes = (state: ContentState): { type: string; label: string; menu?: string }[] => [
  ...TRASH_TYPES,
  ...state.trashSources,
];

function trashed(state: ContentState): Trashed[] {
  const items: Trashed[] = state.trashSources.flatMap((source) => source.items());
  for (const post of state.posts) {
    if (post.deletedAt === null) continue;
    items.push({
      type: POST_MENU,
      id: post.id,
      title: post.title,
      locale: post.locale,
      publishable: true,
      deletedAt: post.deletedAt,
      // 복구해도 다시 공개되지 않는다(옮길 때 내린 상태 그대로)
      restore: () => {
        post.deletedAt = null;
        post.version += 1;
      },
      purge: () => {
        state.posts = state.posts.filter((candidate) => candidate !== post);
      },
    });
  }
  for (const item of state.ordered) {
    if (item.deletedAt === null) continue;
    items.push({
      type: ORDERED_MENU,
      id: item.id,
      title: item.name,
      publishable: false,
      deletedAt: item.deletedAt,
      restore: () => {
        item.deletedAt = null;
        item.version += 1;
      },
      purge: () => {
        state.ordered = state.ordered.filter((candidate) => candidate !== item);
      },
    });
  }
  return items;
}

function routeTrash(state: ContentState, request: ContentRequest): Reply | null {
  const { method, path, url, body } = request;
  const base = '/api/admin/trash';
  if (path === `${base}/types` && method === 'GET') {
    // 삭제 권한이 있는 종류와 글 수. 글이 없는 종류도 나온다
    const all = trashed(state);
    return {
      status: 200,
      body: trashTypes(state)
        .filter((type) => request.can(type.menu ?? type.type, 'DELETE'))
        .map((type) => ({
          type: type.type,
          typeLabel: type.label,
          count: all.filter((item) => item.type === type.type).length,
        })),
    };
  }
  if (path === base && method === 'GET') {
    // 이 관리자가 삭제 권한을 가진 종류만, 최근에 옮긴 것부터
    const filter = url.searchParams.get('type');
    // 언어로 걸러도 언어가 없는 종류의 글은 남는다(어느 언어의 화면에나 보인다)
    const locale = url.searchParams.get('locale');
    const labels = new Map<string, string>(
      trashTypes(state)
        .filter(
          (type) =>
            request.can(type.menu ?? type.type, 'DELETE') &&
            (filter === null || filter === type.type),
        )
        .map((type) => [type.type, type.label]),
    );
    const items = trashed(state)
      .filter((item) => labels.has(item.type))
      .filter((item) => locale === null || item.locale === undefined || item.locale === locale)
      .sort((a, b) => b.deletedAt - a.deletedAt || a.type.localeCompare(b.type) || a.id - b.id)
      .map((item) => ({
        type: item.type,
        typeLabel: labels.get(item.type) ?? item.type,
        id: item.id,
        title: item.title,
        deletedAt: iso(item.deletedAt),
        deletedBy: ADMIN_ID,
        deletedByName: ADMIN_NAME,
        purgeAt: iso(item.deletedAt + TRASH_RETENTION),
        purgeHeldAt: null,
        purgeCheck: 'FREE',
        locale: item.locale ?? null,
        publishable: item.publishable,
      }));
    return { status: 200, body: paged(items, url) };
  }
  const match = /^\/api\/admin\/trash\/([a-z][a-z0-9-]*)\/(\d+)(\/restore)?$/.exec(path);
  if (match === null) return null;
  const restore = match[3] !== undefined;
  if (!((restore && method === 'POST') || (!restore && method === 'DELETE'))) return null;
  // 영구 삭제는 최고관리자만 한다(종류나 글이 있는지보다 먼저 본다)
  if (!restore && !request.superAdmin) throw forbidden(MESSAGES.superAdminOnly);
  const type = trashTypes(state).find((candidate) => candidate.type === match[1]);
  if (type === undefined) throw notFound();
  if (restore && !request.can(type.menu ?? type.type, 'DELETE'))
    throw forbidden(MESSAGES.forbidden);
  const item = trashed(state).find(
    (candidate) => candidate.type === type.type && candidate.id === Number(match[2]),
  );
  if (item === undefined) throw notFound();
  if (restore) {
    if (state.restoreConflict) throw conflict(MESSAGES.restoreConflict);
    const sent = body['slug'];
    const slug = typeof sent === 'string' ? sent.trim() : null;
    const taken = state.restoreSlugConflict;
    if (slug !== null) {
      // slug 열을 알리지 않은 종류에 slug를 주면 400이다. 가짜 서버는 충돌 상황에서만 slug를 받는다
      if (taken === null) throw fieldError('slug', '글 주소가 없는 종류의 글입니다.');
      if (slug.length > 100 || !/^[a-z0-9]+(?:-[a-z0-9]+)*$/.test(slug)) {
        throw fieldError(
          'slug',
          '글 주소는 영문 소문자와 숫자, 그 사이의 하이픈(-)으로 100자까지 입력해 주세요.',
        );
      }
    }
    if (taken !== null) {
      const clash =
        slug === null ? taken : slug === taken || slug.startsWith('taken') ? slug : null;
      if (clash !== null) {
        throw new Problem(
          409,
          'slug-conflict',
          `같은 글 주소(${clash})를 사용하는 글이 이미 있습니다. 다른 글 주소를 입력해 복구해 주세요.`,
          { slug: clash },
        );
      }
      state.restoreSlugConflict = null;
    }
    item.restore();
  } else {
    item.purge();
  }
  return { status: 204 };
}

/* ---------- 공개 API (데모 사이트의 공개 화면) ---------- */

/** 공개 API의 `locale` 쿼리. 켠 언어가 아니면 기본 언어다 */
export function publicLocale(url: URL): string {
  const tag = url.searchParams.get('locale');
  return tag !== null && LOCALES.includes(tag) ? tag : DEFAULT_LOCALE;
}

/**
 * 공개 응답의 이미지 (`PublicImage`). 견본 파일은 `public/`의 견본 그림을 가리킨다(서명 없는 공개 주소).
 * 설명 요청 이미지와 없는 파일은 null이다.
 */
export function publicImage(state: ContentState, image: ImageDescription | null) {
  if (image === null || image.altState === 'REQUESTED') return null;
  const file = state.files.get(image.fileId);
  if (file?.kind !== 'IMAGE' || file.width === null || file.height === null) return null;
  const sample = file.data === null;
  const large = file.width > 480;
  return {
    url: sample ? `/${large ? 'sample-1440.svg' : 'sample-480.svg'}` : `/__fake/media/${file.id}`,
    width: file.width,
    height: file.height,
    variants: sample && large ? [{ width: 480, url: '/sample-480.svg' }] : [],
    alt: image.altState === 'DESCRIBED' ? image.alt : '',
    longDescription: image.longDescription === '' ? null : image.longDescription,
    focalPoint: image.focalPoint,
  };
}

/** 공개된 견본 게시물(그 언어의 것, 최근에 게시한 것부터) */
function publishedPosts(state: ContentState, locale: string): FakePost[] {
  return state.posts
    .filter(
      (post) => post.deletedAt === null && post.status === 'PUBLISHED' && post.locale === locale,
    )
    .sort((a, b) => (b.publishedAt ?? 0) - (a.publishedAt ?? 0) || b.id - a.id);
}

/**
 * 데모 견본의 공개 API (`ExamplePostPublicController`, `ExampleOrderedPublicController`, `ExamplePagePublicController`).
 * 로그인 없이 부른다. 공개가 아닌 글·다른 언어의 글·휴지통의 글은 404다. 맡지 않는 주소면 null.
 */
export function routePublicContent(
  state: ContentState,
  request: Pick<ContentRequest, 'method' | 'path' | 'url'>,
): Reply | null {
  const { method, path, url } = request;
  if (method !== 'GET') return null;
  publishDue(state, Date.now());
  const locale = publicLocale(url);
  if (path === '/api/public/example-posts') {
    const q = (url.searchParams.get('q') ?? '').trim().toLowerCase();
    const found = publishedPosts(state, locale).filter(
      (post) => q === '' || post.title.toLowerCase().includes(q),
    );
    return {
      status: 200,
      body: paged(
        found.map((post) => ({
          id: post.id,
          title: post.title,
          startsOn: post.startsOn,
          endsOn: post.endsOn,
          venue: post.venue,
          publishedAt: iso(post.publishedAt),
        })),
        url,
      ),
    };
  }
  const post = /^\/api\/public\/example-posts\/(\d+)$/.exec(path);
  if (post !== null) {
    const found = publishedPosts(state, locale).find(
      (candidate) => candidate.id === Number(post[1]),
    );
    if (found === undefined) throw notFound();
    // 공개 상세가 조회를 센다 (`ViewCounts.record`)
    found.views += 1;
    return {
      status: 200,
      body: {
        id: found.id,
        title: found.title,
        startsOn: found.startsOn,
        endsOn: found.endsOn,
        venue: found.venue,
        locale: found.locale,
        publishedAt: iso(found.publishedAt),
        renderedHtml: renderBody(state, found.html, found.images),
        attachments: found.attachments.flatMap((fileId) => {
          const file = state.files.get(fileId);
          if (file === undefined) return [];
          return [
            {
              name: file.name,
              url: `/__fake/media/${file.id}`,
              sizeBytes: file.sizeBytes,
              contentType: file.contentType,
            },
          ];
        }),
        views: found.views,
        aiAssist: publicAiAssist(found.aiAssist),
        tags: found.tags ?? [],
      },
    };
  }
  // 공개 태그 목록과 태그별 목록: 공개 글에 붙은 태그만
  if (path === '/api/public/example-posts/tags') {
    return { status: 200, body: publicTagCounts(state, locale) };
  }
  const tagged = /^\/api\/public\/example-posts\/tags\/([^/]+)$/.exec(path);
  if (tagged !== null) {
    const key = decodeURIComponent(tagged[1] ?? '')
      .trim()
      .replace(/^#+/u, '')
      .toLowerCase();
    const entry = publicTagCounts(state, locale).find((tag) => tag.name.toLowerCase() === key);
    if (entry === undefined) throw notFound();
    const found = publishedPosts(state, locale).filter((post) =>
      (post.tags ?? []).some((tag) => tag.toLowerCase() === key),
    );
    return {
      status: 200,
      body: {
        tag: entry.name,
        posts: paged(
          found.map((post) => ({
            id: post.id,
            title: post.title,
            startsOn: post.startsOn,
            endsOn: post.endsOn,
            venue: post.venue,
            publishedAt: iso(post.publishedAt),
          })),
          url,
        ),
      },
    };
  }
  if (path === '/api/public/example-ordered-items') {
    return {
      status: 200,
      body: state.ordered
        .filter((item) => item.deletedAt === null)
        .sort((a, b) => a.sortOrder - b.sortOrder || a.id - b.id)
        .map((item) => ({
          id: item.id,
          name: item.name,
          description: item.description,
          image: publicImage(state, item.image),
        })),
    };
  }
  if (path === '/api/public/example-page') {
    const page = state.pages.get(locale);
    if (page === undefined) throw notFound();
    return {
      status: 200,
      body: {
        locale: page.locale,
        title: page.title,
        renderedHtml: renderBody(state, page.html, page.images),
        updatedAt: iso(page.updatedAt),
      },
    };
  }
  return null;
}

/**
 * 콘텐츠 쪽 API를 처리한다. 맡지 않는 주소면 null을 돌려준다.
 * 부르는 쪽(`fake-api.ts`)이 로그인과 CSRF를 이미 확인했다.
 */
export function routeContent(state: ContentState, request: ContentRequest): Reply | null {
  const { path } = request;
  publishDue(state, Date.now());
  if (
    path.startsWith('/api/admin/files/') ||
    path === '/api/admin/image-slots' ||
    path === '/api/admin/editor/video-providers'
  ) {
    return routeFiles(state, request);
  }
  if (path.startsWith('/api/admin/trash')) return routeTrash(state, request);
  if (path.startsWith('/api/admin/example-posts')) return routePosts(state, request);
  // 태그 입력 제안(`TagAdminController`): 그 언어의 글에 쓰인 태그 중 검색어가 든 것, 많이 쓰인 것부터
  if (path === '/api/admin/tags/example-post' && request.method === 'GET') {
    requirePermission(request, POST_MENU, 'VIEW');
    const locale = request.url.searchParams.get('locale') ?? DEFAULT_LOCALE;
    const q = (request.url.searchParams.get('q') ?? '').trim().toLowerCase();
    const counts = new Map<string, { name: string; count: number }>();
    for (const post of state.posts) {
      if (post.locale !== locale) continue;
      for (const tag of post.tags ?? []) {
        const key = tag.toLowerCase();
        if (q !== '' && !key.includes(q)) continue;
        const entry = counts.get(key) ?? { name: tag, count: 0 };
        entry.count += 1;
        counts.set(key, entry);
      }
    }
    return {
      status: 200,
      body: [...counts.values()]
        .sort((a, b) => b.count - a.count || a.name.localeCompare(b.name))
        .slice(0, 20)
        .map((entry) => entry.name),
    };
  }
  if (path.startsWith('/api/admin/example-ordered-items')) return routeOrdered(state, request);
  if (path.startsWith('/api/admin/example-page')) return routePage(state, request);
  return null;
}
