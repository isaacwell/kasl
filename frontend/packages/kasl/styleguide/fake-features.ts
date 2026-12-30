import {
  type ContentRequest,
  type ContentState,
  DEFAULT_LOCALE,
  type ImageDescription,
  MESSAGES,
  type TrashSource,
  iso,
  localeOf,
  publicImage,
  publicLocale,
  readDescription,
  requirePermission,
  requireText,
  saveImages,
  sentVersion,
} from './fake-content.ts';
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
import { dateErrorText } from '../src/headless/date.ts';
import { numberErrorText } from '../src/headless/number.ts';
import { contrastRatio, parseColor } from '../src/theme/contrast.ts';

/**
 * 가짜 API 가운데 코어 기능 쪽: 팝업존, 공개 폼, 웹 접근성 인증마크, 관리자 화면 모양.
 *
 * 응답의 모양(경로, 상태 코드, `code`, `errors[].field`)은 백엔드에 맞췄다:
 * `PopupZoneAdminController`·`PopupZonePublicController`·`PopupZone`, `FormAdminController`·`FormPublicController`·`FormSubmissionService`,
 * `AccessibilityMarkController`·`AccessibilityMarkPublicController`·`AccessibilityMarks`.
 * 흉내만 내는 것: 폼의 횟수 제한(상황 스위치 `formRateLimited`로 429를 낸다), 파기 예정일(받은 때 + 보유 기간),
 * 열람 기록(남기지 않는다). 팝업존 공지를 지우면 휴지통으로 가고(`popupZoneTrash`), 복구하면 목록의 맨 끝으로 돌아온다.
 *
 * 관리자 API의 로그인·CSRF 검사는 `fake-api.ts`가 먼저 한다. 공개 API는 로그인 없이 부르고, 폼 제출만 CSRF를 본다.
 */

const HOUR = 60 * 60 * 1000;
const DAY = 24 * HOUR;

/** 팝업존의 관리자 메뉴 키 (`PopupZone.TYPE`) */
export const POPUP_ZONE_MENU = 'popup-zone';

/** 폼마다 하나인 관리자 메뉴 키의 앞부분 (`PublicForm.MENU_PREFIX`) */
export const FORM_MENU_PREFIX = 'form-';

type Placement = 'TOP' | 'LEFT' | 'RIGHT' | 'CONTENT';
/** 이 사이트의 화면에 있는 팝업존 자리 (`kasl.popup-zone.placements`) */
const PLACEMENTS: readonly Placement[] = ['TOP', 'LEFT', 'CONTENT'];

interface FakePopupItem {
  id: number;
  title: string;
  text: string | null;
  image: ImageDescription | null;
  href: string | null;
  newWindow: boolean;
  placement: Placement;
  locale: string;
  startsAt: number;
  endsAt: number | null;
  sortOrder: number;
  version: number;
  /** 휴지통으로 옮긴 시각. 휴지통에 없으면 null */
  deletedAt: number | null;
}

type FieldType =
  'TEXT' | 'MULTILINE' | 'EMAIL' | 'PHONE' | 'SELECT' | 'CHECKBOX' | 'DATE' | 'NUMBER';

interface FakeFormField {
  name: string;
  type: FieldType;
  label: Record<string, string>;
  required: boolean;
  maxLength: number;
  personalData: boolean;
  options: { value: string; label: Record<string, string> }[];
  /** 관리자의 접수 목록에 값을 보이는 항목인지 (`FormField.asListColumn()`) */
  listColumn?: boolean;
  /** 레이블 아래, 입력란 위의 도움말 (`FormField.withHelp(…)`) */
  help?: Record<string, string>;
  /** 날짜·수 항목이 받는 범위 (`FormField.withMin(…)`, `withMax(…)`) */
  min?: string;
  max?: string;
}

/** 국외 이전 하나 (`OverseasTransfer`의 견본) */
interface FakeTransfer {
  recipient: string;
  contact: string;
  country: Record<string, string>;
  sentItems: Record<string, string>;
  whenHow: Record<string, string>;
  purpose: Record<string, string>;
  retention: Record<string, string>;
}

interface FakeFormDefinition {
  key: string;
  label: Record<string, string>;
  fields: FakeFormField[];
  purpose: Record<string, string>;
  retentionDays: number;
  retention: Record<string, string>;
  /** 동의를 받는 폼인지(수집·이용, 국외 이전이 있으면 그것도) */
  consentRequired: boolean;
  preContract: boolean;
  /** 시행 중인 처리방침의 국외 이전 가운데 이 폼의 정보에 닿는 것. 처리방침의 답이 정하고 폼의 정의에는 없다 */
  transfers: readonly FakeTransfer[];
  alternativeContact: Record<string, string> | null;
  /** 관리자가 답변하는 폼(1:1 문의)인지 */
  replyable: boolean;
}

type SubmissionStatus = 'RECEIVED' | 'IN_PROGRESS' | 'ANSWERED' | 'CLOSED';
const SUBMISSION_STATUSES: readonly string[] = ['RECEIVED', 'IN_PROGRESS', 'ANSWERED', 'CLOSED'];

interface FakeReply {
  body: string;
  repliedAt: number;
  updatedAt: number | null;
}

/**
 * 비회원의 답변 보기 링크(`/form-reply#<토큰>`)의 견본 토큰. 가짜 서버는 메일을 보내지 않으므로 이 토큰만 알아듣는다.
 * `SAMPLE_REPLY_TOKEN`은 답변이 있는 견본 문의를, `SAMPLE_WAITING_TOKEN`은 답변을 기다리는 문의를 연다. 그 밖의 토큰은 404다.
 */
export const SAMPLE_REPLY_TOKEN = 'sample-reply-token';
export const SAMPLE_WAITING_TOKEN = 'sample-waiting-token';

interface FakeSubmission {
  id: number;
  formKey: string;
  status: SubmissionStatus;
  locale: string;
  values: Record<string, string>;
  consentedAt: number | null;
  receivedAt: number;
  handledAt: number | null;
  purgeAt: number;
  version: number;
  reply: FakeReply | null;
  /** 관리자가 접수 목록에서 제목을 가렸는지 */
  listTitleHidden?: boolean;
}

/** 웹 접근성 인증마크 (`kasl.accessibility_mark`). 날짜는 한국 날짜(YYYY-MM-DD)다 */
interface FakeAccessibilityMark {
  certifier: string;
  certifiedOn: string;
  expiresOn: string;
  scope: string;
  image: ImageDescription;
  updatedByName: string;
  updatedAt: number;
  version: number;
}

/** 브라우저(쿠키)마다 따로 가지는 코어 기능의 상태 */
export interface FeatureState {
  /** 시행 중인 처리방침이 없어 가입·개인정보를 받는 양식·비회원 댓글을 받지 않는지. 요청마다 가짜 서버가 처리방침 상태로 맞춘다 */
  privacyPolicyPending: boolean;
  /** 웹 접근성 인증마크. 처음에는 없다 */
  accessibilityMark: FakeAccessibilityMark | null;
  /** 관리자 화면의 로고와 대표 색 */
  adminTheme: FakeAdminTheme;
  popupItems: FakePopupItem[];
  nextPopupId: number;
  forms: FakeFormDefinition[];
  submissions: FakeSubmission[];
  nextSubmissionId: number;
  /** 0보다 크면 폼 제출이 429를 준다(남은 횟수) */
  formRateLimited: number;
  /** 링크 다시 받기의 요청 수(주소마다 한도를 흉내 낸다: 3번을 넘으면 429) */
  replyLinkRequests: number;
  /** 받은 제출의 중복 방지 키(`폼 키 + 키` → 받은 때). 같은 키로 다시 보내면 처음 받은 때를 돌려준다 */
  receivedKeys: Record<string, number>;
}

/** `FakeWorldPatch` 가운데 코어 기능 쪽 항목 */
export interface FakeFeaturePatch {
  /** `empty`: 팝업존 공지를 모두 지운다. `single`: 이미지 공지 하나만, `text`: 글만 있는 공지 하나만, `texts`: 글만 있는 공지만 남긴다 */
  popupZone?: 'empty' | 'single' | 'text' | 'texts';
  /** 다른 관리자가 그 팝업존 공지를 먼저 고친 상황(버전이 올라간다) */
  touchPopupItem?: number;
  /** 폼 제출이 이만큼 429를 준다(횟수 제한) */
  formRateLimited?: number;
  /** 폼 접수 내역을 모두 지운다(빈 목록 화면) */
  submissions?: 'empty';
  /** 다른 관리자가 그 접수의 상태를 먼저 바꾼 상황(버전이 올라간다) */
  touchSubmission?: number;
  /**
   * 웹 접근성 인증마크. `shown`: 한 달 전에 인증받아 공개 중. `expiring`: 30일 뒤 만료(갱신 알림).
   * `expired`: 어제 만료(공개 화면에서 빠짐). `none`: 지운다.
   */
  accessibilityMark?: 'shown' | 'expiring' | 'expired' | 'none';
  /** 다른 관리자가 인증마크 정보를 먼저 고친 상황(버전이 올라간다) */
  touchAccessibilityMark?: boolean;
}

const text = (ko: string, en: string): Record<string, string> => ({ ko, en });
const localized = (value: Record<string, string>, locale: string) =>
  value[locale] ?? value[DEFAULT_LOCALE] ?? '';

/**
 * 견본 폼 셋: 동의를 받는 문의 폼(`contact`)과 개인정보를 받지 않는 의견 폼(`feedback`), 날짜와 수를 받고 정원을 확인하는 세미나 참가 신청 폼(`seminar`).
 * 견본 값의 이름·전화번호·주소는 모두 지어낸 것이다.
 */
function seedForms(): FakeFormDefinition[] {
  const field = (
    name: string,
    type: FieldType,
    label: Record<string, string>,
    required: boolean,
    maxLength: number,
    personalData: boolean,
    options: FakeFormField['options'] = [],
  ): FakeFormField => ({ name, type, label, required, maxLength, personalData, options });
  return [
    {
      key: 'contact',
      label: text('문의하기', 'Contact us'),
      fields: [
        field('name', 'TEXT', text('이름', 'Name'), true, 50, true),
        field('email', 'EMAIL', text('이메일', 'Email'), true, 254, true),
        {
          ...field(
            'phone',
            'PHONE',
            text(
              '전화번호(전화로도 답을 받고 싶을 때만)',
              'Phone number (only if you also want a reply by phone)',
            ),
            false,
            20,
            true,
          ),
          // 데모 백엔드의 site.form.contact.phone.help와 같은 글
          help: text(
            '입력하면 전화로도 연락드릴 수 있습니다. 이메일로만 답을 받으려면 비워 두세요.',
            'If you enter it, we may also reply by phone. Leave it empty to get the answer by email only.',
          ),
        },
        {
          ...field('topic', 'SELECT', text('문의 종류', 'Topic'), true, 30, false, [
            { value: 'product', label: text('제품·서비스', 'Products and services') },
            { value: 'partnership', label: text('제휴·협력', 'Partnerships') },
            { value: 'recruit', label: text('채용', 'Careers') },
            { value: 'etc', label: text('그 밖의 문의', 'Other') },
          ]),
          listColumn: true,
        },
        {
          ...field('title', 'TEXT', text('제목', 'Subject'), true, 100, false),
          listColumn: true,
          // 데모 백엔드의 site.form.contact.title.help와 같은 글
          help: text(
            '이름·연락처 같은 개인정보는 적지 마세요. 제목은 담당자가 보는 문의 목록에 그대로 보입니다.',
            'Please do not include personal information such as your name or contact details. The subject is shown as is in the list of inquiries that staff see.',
          ),
        },
        field('message', 'MULTILINE', text('문의 내용', 'Message'), true, 2000, false),
      ],
      purpose: text('문의 확인과 답변', 'Reading and answering your inquiry'),
      retentionDays: 365,
      retention: text('1년', '1 year'),
      consentRequired: true,
      preContract: false,
      transfers: [
        {
          recipient: 'Example Mail, Inc.',
          contact: 'privacy@mail.example.com',
          country: text('미국', 'United States'),
          sentItems: text(
            '답변을 알리는 이메일을 받는 주소(이메일)와 이메일 내용',
            'The address that receives the notice of our reply (Email) and the contents of that email',
          ),
          whenHow: text(
            '이메일을 보낼 때마다 네트워크로 전송',
            'Sent over the network each time an email is sent',
          ),
          purpose: text('이메일 발송', 'Sending email'),
          retention: text('발송 후 30일', '30 days after sending'),
        },
      ],
      alternativeContact: text(
        '전화 02-0000-0000 (평일 9시~18시)',
        'Phone 02-0000-0000 (weekdays 9:00-18:00)',
      ),
      replyable: true,
    },
    {
      key: 'feedback',
      label: text('홈페이지 의견', 'Website feedback'),
      fields: [field('message', 'MULTILINE', text('의견', 'Feedback'), true, 1000, false)],
      purpose: text('홈페이지 개선', 'Improving the website'),
      retentionDays: 180,
      retention: text('6개월', '6 months'),
      consentRequired: false,
      preContract: false,
      transfers: [],
      alternativeContact: null,
      replyable: false,
    },
    {
      // 데모 백엔드의 SeminarFeature와 같은 항목
      key: 'seminar',
      label: text('세미나 참가 신청', 'Seminar registration'),
      fields: [
        field('name', 'TEXT', text('이름', 'Name'), true, 50, true),
        field('email', 'EMAIL', text('이메일', 'Email'), true, 254, true),
        {
          ...field('attendOn', 'DATE', text('참가할 날짜', 'Date of attendance'), true, 10, false),
          listColumn: true,
          help: text(
            '같은 내용의 세미나를 날마다 엽니다. 내일부터 60일 뒤까지 신청할 수 있습니다.',
            'The same seminar is held every day. You can register for any date from tomorrow up to 60 days ahead.',
          ),
        },
        {
          ...field('people', 'NUMBER', text('참가 인원', 'Number of people'), true, 16, false),
          listColumn: true,
          min: '1',
          max: '10',
        },
      ],
      purpose: text(
        '세미나 참가 신청의 확인과 안내',
        'Checking your registration and sending you information about the seminar',
      ),
      retentionDays: 180,
      retention: text('6개월', '6 months'),
      consentRequired: true,
      preContract: false,
      transfers: [],
      alternativeContact: text(
        '전화 02-0000-0000 (평일 9시~18시)',
        'Phone 02-0000-0000 (weekdays 9:00-18:00)',
      ),
      replyable: false,
    },
  ];
}

function seedPopupItems(now: number): FakePopupItem[] {
  const item = (id: number, title: string, change: Partial<FakePopupItem> = {}): FakePopupItem => ({
    id,
    title,
    text: null,
    image: null,
    href: null,
    newWindow: false,
    placement: 'CONTENT',
    locale: DEFAULT_LOCALE,
    startsAt: now - 3 * DAY,
    endsAt: null,
    sortOrder: id - 1,
    version: 0,
    deletedAt: null,
    ...change,
  });
  return [
    item(1, '봄 행사 안내', {
      image: {
        fileId: 'f_101',
        altState: 'DESCRIBED',
        alt: '봄 행사 포스터: 잔디밭에 선 세 사람과 해',
        // 포스터라 이미지 내용을 글로 함께 받는다. 공개 카드에서는 "이미지 내용 글로 보기"로 펼친다
        longDescription: '봄 행사\n4월 12일(토) 오전 10시, 잔디 광장\n누구나 오실 수 있습니다.',
        focalPoint: null,
      },
      href: '/example-posts/24',
      endsAt: now + 20 * DAY,
    }),
    item(2, '여름 강좌 접수 안내', {
      text: '여름 강좌 접수를 7월 1일부터 받습니다. 자세한 내용은 행사 안내에서 확인해 주세요.',
      href: '/example-posts',
    }),
    item(3, '시설 점검 안내', {
      text: '매달 첫째 월요일 오전에는 시설 점검으로 문을 열지 않습니다.',
      href: 'https://example.org/notice',
      newWindow: true,
    }),
    item(4, '가을 음악회 예고', {
      text: '가을 음악회 일정을 곧 알려 드립니다.',
      startsAt: now + 10 * DAY,
      endsAt: now + 40 * DAY,
    }),
    item(5, '지난 겨울 휴관 안내', {
      text: '겨울 휴관이 끝났습니다.',
      startsAt: now - 60 * DAY,
      endsAt: now - 30 * DAY,
    }),
    item(6, 'Opening hours', {
      text: 'We are open on weekdays from 9:00 to 18:00.',
      locale: 'en',
      // 주소창에 보이는 그대로 적는다: 영어판의 글이면 접두어까지
      href: '/en/example-posts',
    }),
  ];
}

function seedSubmissions(now: number, forms: FakeFormDefinition[]): FakeSubmission[] {
  const contact = forms.find((form) => form.key === 'contact');
  const feedback = forms.find((form) => form.key === 'feedback');
  const submissions: FakeSubmission[] = [];
  const names = ['김민지', '이서연', '박준호', '최유진'];
  const titles = [
    '여름 강좌 일정 문의',
    '강의실 대여 문의',
    '주차 안내 요청',
    '행사 참가 신청 문의',
  ];
  for (let id = 1; id <= 24; id += 1) {
    const receivedAt = now - id * 7 * HOUR;
    const status: SubmissionStatus =
      id % 4 === 0 ? 'CLOSED' : id % 3 === 0 ? 'IN_PROGRESS' : 'RECEIVED';
    submissions.push({
      id,
      formKey: 'contact',
      status,
      locale: DEFAULT_LOCALE,
      values: {
        name: names[id % names.length] ?? '김민지',
        email: `sample${id}@example.org`,
        phone: id % 2 === 0 ? '010-0000-0000' : '',
        topic: id % 2 === 0 ? 'product' : 'partnership',
        // 3번은 제목에 전화번호(지어낸 값)를 적은 접수다: 목록에서 자동으로 가린다
        title:
          id === 3
            ? '010-0000-0000으로 연락 주세요'
            : `${titles[id % titles.length] ?? '문의'} ${id}`,
        message: `문의 ${id}번입니다 (테스트). 강좌 일정이 궁금합니다.`,
      },
      consentedAt: receivedAt,
      receivedAt,
      handledAt: status === 'RECEIVED' ? null : receivedAt + 2 * HOUR,
      purgeAt: receivedAt + (contact?.retentionDays ?? 365) * DAY,
      version: status === 'RECEIVED' ? 0 : 1,
      reply: null,
    });
  }
  submissions.push({
    id: 25,
    formKey: 'feedback',
    status: 'RECEIVED',
    locale: DEFAULT_LOCALE,
    values: { message: '글자를 조금 더 크게 해 주세요.' },
    consentedAt: null,
    receivedAt: now - 5 * HOUR,
    handledAt: null,
    purgeAt: now - 5 * HOUR + (feedback?.retentionDays ?? 180) * DAY,
    version: 0,
    reply: null,
  });
  return submissions;
}

export function createFeatures(now: number = Date.now()): FeatureState {
  const forms = seedForms();
  return {
    privacyPolicyPending: false,
    accessibilityMark: null,
    adminTheme: { color: ADMIN_DEFAULT_PRIMARY, version: null, logo: null },
    popupItems: seedPopupItems(now),
    nextPopupId: 7,
    forms,
    submissions: seedSubmissions(now, forms),
    nextSubmissionId: 26,
    formRateLimited: 0,
    replyLinkRequests: 0,
    receivedKeys: {},
  };
}

export function applyFeaturePatch(state: FeatureState, patch: FakeFeaturePatch): void {
  if (patch.popupZone === 'empty') state.popupItems = [];
  if (patch.popupZone === 'single')
    state.popupItems = state.popupItems.filter((item) => item.id === 1);
  if (patch.popupZone === 'text')
    state.popupItems = state.popupItems.filter((item) => item.id === 2);
  if (patch.popupZone === 'texts')
    state.popupItems = state.popupItems.filter((item) => item.image === null);
  if (patch.touchPopupItem !== undefined) {
    const item = state.popupItems.find((candidate) => candidate.id === patch.touchPopupItem);
    if (item !== undefined) item.version += 1;
  }
  if (patch.formRateLimited !== undefined) state.formRateLimited = patch.formRateLimited;
  if (patch.submissions === 'empty') state.submissions = [];
  if (patch.touchSubmission !== undefined) {
    const submission = state.submissions.find(
      (candidate) => candidate.id === patch.touchSubmission,
    );
    if (submission !== undefined) submission.version += 1;
  }
  if (patch.accessibilityMark !== undefined) {
    const today = koreanDate(Date.now());
    // 만료일 기준: 공개 중이면 11개월쯤 뒤, 만료 임박이면 30일 뒤, 만료됐으면 어제
    const expiresOn = {
      shown: addDays(addYears(today, 1), -31),
      expiring: addDays(today, 30),
      expired: addDays(today, -1),
      none: today,
    }[patch.accessibilityMark];
    state.accessibilityMark =
      patch.accessibilityMark === 'none'
        ? null
        : {
            certifier: ACCESSIBILITY_MARK_CERTIFIER,
            certifiedOn: addDays(addYears(expiresOn, -1), 1),
            expiresOn,
            scope: 'https://www.example.or.kr (국문 사이트 전체)',
            image: {
              fileId: 'f_104',
              altState: 'DESCRIBED',
              alt: markAlt(ACCESSIBILITY_MARK_CERTIFIER, expiresOn),
              longDescription: '',
              focalPoint: null,
            },
            updatedByName: '최고관리자',
            updatedAt: Date.now() - HOUR,
            version: 0,
          };
  }
  if (patch.touchAccessibilityMark === true && state.accessibilityMark !== null) {
    state.accessibilityMark.version += 1;
    state.accessibilityMark.updatedAt = Date.now();
  }
}

/* ---------- 웹 접근성 인증마크 ---------- */

export const ACCESSIBILITY_MARK_ADMIN_URL = '/api/admin/accessibility-mark';
export const ACCESSIBILITY_MARK_PUBLIC_URL = '/api/public/accessibility-mark';
/** 지어낸 마크의 인증기관. 화면은 인증기관을 채워 두지 않는다(마크에 적힌 이름을 그대로 적는다) */
const ACCESSIBILITY_MARK_CERTIFIER = '한국정보접근성인증평가원';
const MARK_ALERT_DAYS = 60;
const MARK_CERTIFIER_MAX = 100;
const MARK_SCOPE_MAX = 300;

/** 한국 날짜(YYYY-MM-DD) */
function koreanDate(at: number): string {
  return new Date(at + 9 * HOUR).toISOString().slice(0, 10);
}

function addDays(date: string, days: number): string {
  const value = new Date(`${date}T00:00:00Z`);
  value.setUTCDate(value.getUTCDate() + days);
  return value.toISOString().slice(0, 10);
}

/** 몇 해 뒤 같은 날. 없는 날(2월 29일)은 그달의 마지막 날 (`LocalDate.plusYears`) */
function addYears(date: string, years: number): string {
  const [year, month, day] = date.split('-').map(Number) as [number, number, number];
  const value = new Date(Date.UTC(year + years, month - 1, day));
  if (value.getUTCMonth() !== month - 1) value.setUTCDate(0);
  return value.toISOString().slice(0, 10);
}

const daysBetween = (from: string, to: string) =>
  Math.round((Date.parse(`${to}T00:00:00Z`) - Date.parse(`${from}T00:00:00Z`)) / DAY);

/** 서버가 만드는 한국어 대체 텍스트 (`kasl.accessibility.mark.alt`) */
const markAlt = (certifier: string, expiresOn: string) =>
  `웹 접근성 품질인증 마크 (인증기관 ${certifier}, 유효기간 ${expiresOn}까지)`;

function markStatus(mark: FakeAccessibilityMark, today: string) {
  if (today > mark.expiresOn) return 'EXPIRED' as const;
  if (today < mark.certifiedOn) return 'NOT_STARTED' as const;
  if (daysBetween(today, mark.expiresOn) <= MARK_ALERT_DAYS) return 'EXPIRING' as const;
  return 'SHOWN' as const;
}

function markView(mark: FakeAccessibilityMark, now: number) {
  const today = koreanDate(now);
  return {
    certifier: mark.certifier,
    certifiedOn: mark.certifiedOn,
    expiresOn: mark.expiresOn,
    scope: mark.scope,
    image: mark.image,
    altText: markAlt(mark.certifier, mark.expiresOn),
    status: markStatus(mark, today),
    daysLeft: daysBetween(today, mark.expiresOn),
    updatedByName: mark.updatedByName,
    updatedAt: iso(mark.updatedAt),
    version: mark.version,
  };
}

/** 지금 공개 화면에 보일 인증마크 (`AccessibilityMarks.notice`): 인증일부터 만료일까지(한국 날짜) */
export function accessibilityMarkNotice(
  state: FeatureState,
  content: ContentState,
  now: number = Date.now(),
) {
  const mark = state.accessibilityMark;
  const today = koreanDate(now);
  const image = mark === null ? null : publicImage(content, mark.image);
  const shown =
    mark !== null && image !== null && today >= mark.certifiedOn && today <= mark.expiresOn;
  return {
    mark: shown
      ? {
          certifier: mark.certifier,
          certifiedOn: mark.certifiedOn,
          expiresOn: mark.expiresOn,
          scope: mark.scope,
          image,
        }
      : null,
  };
}

function markLine(body: Record<string, unknown>, field: string, max: number, empty: string) {
  const raw = body[field];
  const value = typeof raw === 'string' ? raw.trim() : '';
  if (value === '') throw fieldError(field, empty);
  if ((value.match(/./gsu) ?? []).length > max) {
    throw fieldError(field, `${max}자 이하로 적어 주세요.`);
  }
  // eslint-disable-next-line no-control-regex -- 서버처럼 제어 문자(줄바꿈 포함)를 거부한다
  if (/[\u0000-\u001f\u007f-\u009f]/.test(value)) {
    throw fieldError(field, '한 줄로 적어 주세요.');
  }
  return value;
}

function markDate(body: Record<string, unknown>, field: string): string {
  const raw = body[field];
  if (
    typeof raw !== 'string' ||
    !/^\d{4}-\d{2}-\d{2}$/.test(raw) ||
    Number.isNaN(Date.parse(raw))
  ) {
    throw fieldError(field, MESSAGES.required);
  }
  return raw;
}

/** 인증마크의 관리 API (`AccessibilityMarkController`, 최고관리자, 재인증 없음) */
function routeAccessibilityMarkAdmin(
  state: FeatureState,
  content: ContentState,
  request: ContentRequest,
): Reply | null {
  const { method, body } = request;
  if (!request.superAdmin) throw forbidden('이 기능은 최고관리자만 사용할 수 있습니다.');
  const now = Date.now();
  if (method === 'GET') {
    return {
      status: 200,
      body: {
        mark: state.accessibilityMark === null ? null : markView(state.accessibilityMark, now),
        alertDaysBefore: MARK_ALERT_DAYS,
        maxCertifierLength: MARK_CERTIFIER_MAX,
        maxScopeLength: MARK_SCOPE_MAX,
      },
    };
  }
  if (method === 'DELETE') {
    if (state.accessibilityMark === null) throw notFound();
    state.accessibilityMark = null;
    return { status: 204 };
  }
  if (method !== 'PUT') return null;
  const certifier = markLine(body, 'certifier', MARK_CERTIFIER_MAX, '인증기관을 입력해 주세요.');
  const scope = markLine(body, 'scope', MARK_SCOPE_MAX, '인증 범위를 입력해 주세요.');
  const certifiedOn = markDate(body, 'certifiedOn');
  const expiresOn = markDate(body, 'expiresOn');
  if (expiresOn <= certifiedOn) throw fieldError('expiresOn', '만료일은 인증일보다 뒤여야 합니다.');
  if (expiresOn > addYears(certifiedOn, 1)) {
    throw fieldError(
      'expiresOn',
      '인증의 유효기간은 1년입니다(디지털포용법 시행령 제21조). 만료일은 인증일부터 1년을 넘을 수 없습니다. 인증서의 날짜를 확인해 주세요.',
    );
  }
  const fileId = typeof body['imageFileId'] === 'string' ? body['imageFileId'] : '';
  if (fileId === '') throw fieldError('imageFileId', MESSAGES.required);
  const version = sentVersion(body);
  const current = state.accessibilityMark;
  if (current === null ? version !== null : version !== current.version) {
    throw conflict(STALE_VERSION);
  }
  const alt = markAlt(certifier, expiresOn);
  const [image] = saveImages(
    content,
    current === null ? [] : [current.image],
    [fileId],
    [{ fileId, altState: 'DESCRIBED', alt, longDescription: '', focalPoint: null }],
    'imageFileId',
    true,
  );
  if (image === undefined) throw fieldError('imageFileId', MESSAGES.required);
  state.accessibilityMark = {
    certifier,
    certifiedOn,
    expiresOn,
    scope,
    image,
    updatedByName: '최고관리자',
    updatedAt: now,
    version: current === null ? 0 : current.version + 1,
  };
  return { status: 200, body: markView(state.accessibilityMark, now) };
}

/* ---------- 관리자 화면의 로고와 대표 색 ---------- */

/* eslint-disable kasl/no-raw-color -- 서버의 색 계산(`AdminTheme`)을 흉내 내는 기준값이다 */

export const ADMIN_THEME_URL = '/api/admin/admin-theme';
/** 관리자 주소 아래 테마 스타일 (`AdminThemes.STYLESHEET`) */
export const ADMIN_THEME_STYLESHEET = 'kasl-admin-theme.css';
const ADMIN_DEFAULT_PRIMARY = '#177245';
const ADMIN_LIGHT = { surface: '#ffffff', raised: '#f5f6f8', canvas: '#f1f3f6', text: '#1a1c20' };
const ADMIN_DARK = { surface: '#1b1c1f', raised: '#26272c', text: '#e6e7e9' };

/** 브라우저마다의 관리자 화면 모양. 처음에는 기본 녹색, 로고 없음 */
export interface FakeAdminTheme {
  color: string;
  version: number | null;
  /** 따로 고른 어두운 테마 대표 색과 초점 색. 빈 값이면 대표 색에서 계산 */
  dark?: string;
  darkVersion?: number | null;
  focus?: string;
  focusVersion?: number | null;
  logo: ImageDescription | null;
}

const hexRgb = (hex: string) =>
  [1, 3, 5].map((index) => Number.parseInt(hex.slice(index, index + 2), 16));
const rgbHex = (rgb: number[]) =>
  `#${rgb.map((value) => Math.round(value).toString(16).padStart(2, '0')).join('')}`;
const mixHex = (over: string, base: string, weight: number) => {
  const a = hexRgb(over);
  const b = hexRgb(base);
  return rgbHex(a.map((value, index) => value * weight + (b[index] ?? 0) * (1 - weight)));
};
const ratioOf = (a: string, b: string) => contrastRatio(parseColor(a), parseColor(b));

/**
 * 서버 `AdminTheme.palette`의 흉내. 밝은 테마는 고른 색 그대로(바탕과 3:1 미만이면 문제), 어두운 테마는 흰색을 섞어
 * 한 단 올린 바탕과 3:1이 될 때까지 밝힌다. 채움은 흰 글자 4.5:1이 될 때까지 검정을 섞고, 링크는 4.5:1이 될 때까지 옮긴다
 * (서버는 OKLCH 밝기를 옮긴다: 값이 조금 다를 수 있다).
 */
export function fakeAdminPalette(color: string, darkChoice = '', focusChoice = '') {
  const background = Math.min(
    ratioOf(color, ADMIN_LIGHT.surface),
    ratioOf(color, ADMIN_LIGHT.raised),
    ratioOf(color, ADMIN_LIGHT.canvas),
  );
  const onColor = (primary: string) =>
    ratioOf('#ffffff', primary) >= ratioOf(ADMIN_LIGHT.text, primary)
      ? '#ffffff'
      : ADMIN_LIGHT.text;
  const darkBase = darkChoice === '' ? color : darkChoice;
  const toward = (start: string, target: string, against: string, required: number) => {
    let value = start;
    for (let step = 1; step <= 100 && ratioOf(value, against) < required; step += 1) {
      value = mixHex(target, start, step / 100);
    }
    return value;
  };
  const dark = toward(darkBase, '#ffffff', ADMIN_DARK.raised, 3);
  const darkFill = toward(darkBase, '#000000', '#ffffff', 4.5);
  const lightFocus = focusChoice === '' ? color : focusChoice;
  const darkFocus =
    focusChoice === '' ? dark : toward(focusChoice, '#ffffff', ADMIN_DARK.raised, 3);
  const focusBackground = Math.min(
    ratioOf(lightFocus, ADMIN_LIGHT.surface),
    ratioOf(lightFocus, ADMIN_LIGHT.raised),
    ratioOf(lightFocus, ADMIN_LIGHT.canvas),
  );
  const selected = (primary: string, surface: string, text: string, tints: number[]) =>
    tints
      .map((tint) => mixHex(primary, surface, tint))
      .find((candidate) => ratioOf(candidate, text) >= 4.5 && ratioOf(candidate, primary) >= 3) ??
    surface;
  let suggestion: string | null = null;
  if (background < 3) {
    for (let step = 1; step <= 100 && suggestion === null; step += 1) {
      const candidate = mixHex('#000000', color, step / 100);
      if (ratioOf(candidate, ADMIN_LIGHT.canvas) >= 3) suggestion = candidate;
    }
  }
  const problems = [
    ...(background < 3
      ? [{ code: 'light-background', ratio: Math.floor(background * 100) / 100, required: 3 }]
      : []),
    ...(focusBackground < 3
      ? [{ code: 'focus-background', ratio: Math.floor(focusBackground * 100) / 100, required: 3 }]
      : []),
  ];
  return {
    color,
    darkColor: darkChoice === '' ? null : darkChoice,
    focusColor: focusChoice === '' ? null : focusChoice,
    light: {
      primary: color,
      onPrimary: onColor(color),
      fill: color,
      onFill: onColor(color),
      selected: selected(color, ADMIN_LIGHT.surface, ADMIN_LIGHT.text, [0.12, 0.08, 0.04, 0]),
      link: toward(color, '#000000', ADMIN_LIGHT.canvas, 4.5),
      focus: lightFocus,
    },
    dark: {
      primary: dark,
      onPrimary: onColor(dark),
      fill: darkFill,
      onFill: '#ffffff',
      selected: selected(dark, ADMIN_DARK.surface, ADMIN_DARK.text, [0.2, 0.12, 0.04, 0]),
      link: toward(dark, '#ffffff', ADMIN_DARK.raised, 4.5),
      focus: darkFocus,
    },
    problems,
    suggestion,
    focusSuggestion:
      focusBackground < 3 ? toward(lightFocus, '#000000', ADMIN_LIGHT.canvas, 3) : null,
    notes: [] as string[],
  };
}

function adminThemeView(theme: FakeAdminTheme, content: ContentState, editable: boolean) {
  return {
    primaryColor: theme.color,
    defaultPrimaryColor: ADMIN_DEFAULT_PRIMARY,
    version: theme.version,
    darkPrimaryColor: theme.dark === undefined || theme.dark === '' ? null : theme.dark,
    darkVersion: theme.darkVersion ?? null,
    focusColor: theme.focus === undefined || theme.focus === '' ? null : theme.focus,
    focusVersion: theme.focusVersion ?? null,
    palette: fakeAdminPalette(theme.color, theme.dark ?? '', theme.focus ?? ''),
    logo:
      theme.logo === null
        ? null
        : {
            fileId: theme.logo.fileId,
            altState: theme.logo.altState,
            alt: theme.logo.alt,
            longDescription: theme.logo.longDescription,
            focalPoint: theme.logo.focalPoint,
          },
    // 연결된 파일과 대체 텍스트로 정한다 (`AdminThemes.logoVersion`)
    logoVersion: logoVersion(theme),
    logoImage: publicImage(content, theme.logo),
    // 서버 `AdminThemes.stylesheetVersion`과 같은 모양: 대표 색[-d어두운 색][-f초점 색]
    stylesheetVersion:
      theme.color.slice(1) +
      (theme.dark === undefined || theme.dark === '' ? '' : `-d${theme.dark.slice(1)}`) +
      (theme.focus === undefined || theme.focus === '' ? '' : `-f${theme.focus.slice(1)}`),
    editable,
  };
}

/** 지금 로고의 버전. 로고가 없으면 null */
const logoVersion = (theme: FakeAdminTheme): string | null =>
  theme.logo === null ? null : `${theme.logo.fileId}:${theme.logo.alt}`;

/** 관리자 화면의 테마 스타일(`AdminThemes.stylesheet`). 기본 색이면 주석만 */
export function fakeAdminThemeStylesheet(state: FeatureState): string {
  const theme = state.adminTheme;
  const dark = theme.dark ?? '';
  const focus = theme.focus ?? '';
  if (theme.color === ADMIN_DEFAULT_PRIMARY && dark === '' && focus === '') {
    return '/* KASL 관리자 화면: 기본 대표 색 */\n';
  }
  const palette = fakeAdminPalette(theme.color, dark, focus);
  const vars = (colors: ReturnType<typeof fakeAdminPalette>['light']) =>
    ` --color-primary: ${colors.primary}; --color-on-primary: ${colors.onPrimary};` +
    ` --color-primary-fill: ${colors.fill}; --color-on-primary-fill: ${colors.onFill};` +
    ` --color-selected: ${colors.selected}; --color-link: ${colors.link}; --color-focus-ring: ${colors.focus};`;
  return `@media not (forced-colors: active) {\n  :root {${vars(palette.light)} }\n  :root[data-theme='dark'] {${vars(palette.dark)} }\n  @media (prefers-color-scheme: dark) {\n    :root:not([data-theme]) {${vars(palette.dark)} }\n  }\n}\n`;
}

/** 관리자 화면 모양의 API (`AdminThemeController`). 보기는 누구나, 바꾸기와 확인은 최고관리자만 */
function routeAdminTheme(
  state: FeatureState,
  content: ContentState,
  request: ContentRequest,
): Reply | null {
  const { method, path, body } = request;
  const theme = state.adminTheme;
  if (path === ADMIN_THEME_URL && method === 'GET') {
    return { status: 200, body: adminThemeView(theme, content, request.superAdmin) };
  }
  if (!request.superAdmin) throw forbidden('이 기능은 최고관리자만 사용할 수 있습니다.');
  const colorOf = () => {
    const raw = typeof body['primaryColor'] === 'string' ? body['primaryColor'].toLowerCase() : '';
    if (!/^#[0-9a-f]{6}$/.test(raw)) {
      throw fieldError(
        'primaryColor',
        '대표 색은 #과 16진수 여섯 자리로 적어 주세요(예: #177245).',
      );
    }
    return raw;
  };
  const checkVersion = () => {
    if (sentVersion(body) !== theme.version) throw conflict(STALE_VERSION);
  };
  const optionalOf = (field: string) => {
    const raw = typeof body[field] === 'string' ? body[field].trim().toLowerCase() : '';
    if (raw !== '' && !/^#[0-9a-f]{6}$/.test(raw)) {
      throw fieldError(field, '색은 #과 16진수 여섯 자리로 적어 주세요(예: #177245).');
    }
    return raw;
  };
  if (path === `${ADMIN_THEME_URL}/check` && method === 'POST') {
    return {
      status: 200,
      body: fakeAdminPalette(colorOf(), optionalOf('darkPrimaryColor'), optionalOf('focusColor')),
    };
  }
  if (path === `${ADMIN_THEME_URL}/color` && method === 'PUT') {
    const color = colorOf();
    const dark = optionalOf('darkPrimaryColor');
    const focus = optionalOf('focusColor');
    const palette = fakeAdminPalette(color, dark, focus);
    if (palette.problems.some((problem) => problem.code === 'focus-background')) {
      throw fieldError(
        'focusColor',
        '이 초점 색은 밝은 화면의 바탕과 대비가 3:1에 못 미쳐 사용할 수 없습니다. 더 진한 색을 골라 주세요.',
      );
    }
    if (palette.problems.length > 0) {
      throw fieldError(
        'primaryColor',
        '이 색은 밝은 화면의 바탕과 대비가 3:1에 못 미쳐 사용할 수 없습니다. 더 진한 색을 골라 주세요.',
      );
    }
    if (color !== theme.color) {
      checkVersion();
      theme.color = color;
      theme.version = (theme.version ?? -1) + 1;
    }
    if (dark !== (theme.dark ?? '')) {
      theme.dark = dark;
      theme.darkVersion = (theme.darkVersion ?? -1) + 1;
    }
    if (focus !== (theme.focus ?? '')) {
      theme.focus = focus;
      theme.focusVersion = (theme.focusVersion ?? -1) + 1;
    }
    return { status: 200, body: adminThemeView(theme, content, true) };
  }
  if (path === `${ADMIN_THEME_URL}/color` && method === 'DELETE') {
    checkVersion();
    theme.color = ADMIN_DEFAULT_PRIMARY;
    theme.version = (theme.version ?? -1) + 1;
    theme.dark = '';
    theme.focus = '';
    return { status: 200, body: adminThemeView(theme, content, true) };
  }
  if (path === `${ADMIN_THEME_URL}/logo` && method === 'PUT') {
    const logo = (body['logo'] ?? {}) as Record<string, unknown>;
    const fileId = typeof logo['fileId'] === 'string' ? logo['fileId'] : '';
    const alt = typeof logo['alt'] === 'string' ? logo['alt'].trim() : '';
    if (fileId === '' || logo['altState'] !== 'DESCRIBED' || alt === '') {
      throw fieldError('logo', '로고의 대체 텍스트를 적어 주세요. 장식으로 둘 수 없습니다.');
    }
    if ((body['version'] ?? null) !== logoVersion(theme)) throw conflict(STALE_VERSION);
    const [image] = saveImages(
      content,
      theme.logo === null ? [] : [theme.logo],
      [fileId],
      [{ fileId, altState: 'DESCRIBED', alt, longDescription: '', focalPoint: null }],
      'logo',
      true,
    );
    if (image === undefined) throw fieldError('logo', MESSAGES.required);
    theme.logo = image;
    return { status: 200, body: adminThemeView(theme, content, true) };
  }
  if (path === `${ADMIN_THEME_URL}/logo` && method === 'DELETE') {
    if (theme.logo !== null && (body['version'] ?? null) !== logoVersion(theme)) {
      throw conflict(STALE_VERSION);
    }
    theme.logo = null;
    return { status: 200, body: adminThemeView(theme, content, true) };
  }
  return null;
}
/* eslint-enable kasl/no-raw-color */

/* ---------- 팝업존 ---------- */

const popupState = (item: FakePopupItem, now: number) => {
  if (item.startsAt > now) return 'SCHEDULED';
  return item.endsAt !== null && item.endsAt <= now ? 'ENDED' : 'ACTIVE';
};

/** 휴지통에 없는 공지를 순서대로 */
const ordered = (items: FakePopupItem[]) =>
  items
    .filter((item) => item.deletedAt === null)
    .sort((a, b) => a.sortOrder - b.sortOrder || a.id - b.id);

/**
 * 팝업존 공지의 휴지통. `fake-content.ts`의 휴지통 API가 이 목록을 함께 보이고 복구·영구 삭제를 여기로 넘긴다.
 * 종류 이름은 메뉴 키와 같다(`PopupZone.TYPE`).
 */
export function popupZoneTrash(state: FeatureState): TrashSource {
  return {
    type: POPUP_ZONE_MENU,
    label: '팝업존 공지',
    items: () =>
      state.popupItems
        .filter((item) => item.deletedAt !== null)
        .map((item) => ({
          type: POPUP_ZONE_MENU,
          id: item.id,
          title: item.title,
          locale: item.locale,
          publishable: false,
          deletedAt: item.deletedAt ?? 0,
          restore: () => {
            item.deletedAt = null;
            item.sortOrder =
              Math.max(-1, ...ordered(state.popupItems).map((other) => other.sortOrder)) + 1;
          },
          purge: () => {
            state.popupItems = state.popupItems.filter((candidate) => candidate !== item);
          },
        })),
  };
}

const popupView = (item: FakePopupItem, now: number) => ({
  id: item.id,
  title: item.title,
  text: item.text,
  image: item.image,
  href: item.href,
  newWindow: item.newWindow,
  placement: item.placement,
  placed: PLACEMENTS.includes(item.placement),
  locale: item.locale,
  startsAt: iso(item.startsAt),
  endsAt: iso(item.endsAt),
  state: popupState(item, now),
  sortOrder: item.sortOrder,
  version: item.version,
});

const HREF_MESSAGE =
  '사이트 안의 주소(/로 시작)나 https:// 주소를 입력해 주세요. 빈칸과 따옴표는 쓸 수 없습니다.';

/** 링크 주소: 사이트 안의 경로나 `https://` 주소만 받는다 (`PopupZone.normalizeHref`) */
function normalizeHref(raw: unknown): string | null {
  if (typeof raw !== 'string' || raw.trim() === '') return null;
  const value = raw.trim();
  if (value.length > 500 || /[\s\\"<>]/.test(value)) throw fieldError('href', HREF_MESSAGE);
  if (value.startsWith('/') && !value.startsWith('//')) return value;
  try {
    const url = new URL(value);
    if (url.protocol === 'https:' && url.hostname !== '' && url.username === '') return value;
  } catch {
    // 아래에서 거부한다
  }
  throw fieldError('href', HREF_MESSAGE);
}

function instant(body: Record<string, unknown>, field: string, required: boolean): number | null {
  const raw = body[field];
  if (raw === undefined || raw === null || raw === '') {
    if (required) throw fieldError(field, MESSAGES.required);
    return null;
  }
  const at = typeof raw === 'string' ? Date.parse(raw) : Number.NaN;
  if (Number.isNaN(at)) throw fieldError(field, '날짜와 시각을 확인해 주세요.');
  return at;
}

function routePopupZoneAdmin(
  state: FeatureState,
  content: ContentState,
  request: ContentRequest,
): Reply | null {
  const { method, path, body } = request;
  const base = '/api/admin/popup-zone-items';
  const now = Date.now();

  const read = (before: FakePopupItem | null) => {
    const title = requireText(body, 'title', 200).trim();
    const rawText = body['text'];
    if (typeof rawText === 'string' && rawText.length > 4000) {
      throw fieldError('text', '4000자까지 입력할 수 있습니다.');
    }
    const placement = body['placement'];
    if (typeof placement !== 'string' || !(PLACEMENTS as readonly string[]).includes(placement)) {
      throw fieldError('placement', '이 사이트 화면에 없는 위치입니다.');
    }
    const startsAt = instant(body, 'startsAt', true) ?? now;
    const endsAt = instant(body, 'endsAt', false);
    if (endsAt !== null && endsAt <= startsAt) {
      throw fieldError('endsAt', '게시를 끝내는 시각은 시작하는 시각보다 뒤여야 합니다.');
    }
    const href = normalizeHref(body['href']);
    const rawImage = body['image'];
    const described =
      rawImage === undefined || rawImage === null ? null : readDescription(rawImage, 'image');
    // 공개 상태가 없는 기능이라("있으면 공개") 설명 요청 이미지는 409다
    const image =
      described === null
        ? null
        : (saveImages(
            content,
            before?.image === null || before?.image === undefined ? [] : [before.image],
            [described.fileId],
            [described],
            'image',
            true,
          )[0] ?? null);
    const text = typeof rawText === 'string' && rawText.trim() !== '' ? rawText.trim() : null;
    return {
      title,
      text,
      image,
      href,
      newWindow: body['newWindow'] === true,
      placement: placement as Placement,
      startsAt,
      endsAt,
    };
  };

  if (path === base && method === 'GET') {
    requirePermission(request, POPUP_ZONE_MENU, 'VIEW');
    return { status: 200, body: ordered(state.popupItems).map((item) => popupView(item, now)) };
  }
  if (path === `${base}/placements` && method === 'GET') {
    requirePermission(request, POPUP_ZONE_MENU, 'VIEW');
    return { status: 200, body: PLACEMENTS };
  }
  if (path === base && method === 'POST') {
    requirePermission(request, POPUP_ZONE_MENU, 'CREATE');
    const values = read(null);
    const item: FakePopupItem = {
      id: state.nextPopupId,
      ...values,
      locale: localeOf(body['locale']),
      sortOrder: Math.max(-1, ...state.popupItems.map((candidate) => candidate.sortOrder)) + 1,
      version: 0,
      deletedAt: null,
    };
    state.nextPopupId += 1;
    state.popupItems.push(item);
    return { status: 201, body: popupView(item, now) };
  }
  if (path === `${base}/order` && method === 'PUT') {
    requirePermission(request, POPUP_ZONE_MENU, 'UPDATE');
    const raw = body['ids'];
    const ids = (Array.isArray(raw) ? raw : []).map(Number);
    const known = ordered(state.popupItems)
      .map((item) => item.id)
      .sort((a, b) => a - b);
    const sent = [...ids].sort((a, b) => a - b);
    if (known.length !== sent.length || known.some((id, index) => id !== sent[index])) {
      throw fieldError('ids', '다른 곳에서 목록을 먼저 변경했습니다.');
    }
    ids.forEach((id, index) => {
      const item = state.popupItems.find((candidate) => candidate.id === id);
      if (item !== undefined && item.sortOrder !== index) {
        item.sortOrder = index;
        item.version += 1;
      }
    });
    return { status: 200, body: ordered(state.popupItems).map((item) => popupView(item, now)) };
  }
  const match = /^\/api\/admin\/popup-zone-items\/(\d+)$/.exec(path);
  if (match === null) return null;
  const item = ordered(state.popupItems).find((candidate) => candidate.id === Number(match[1]));
  if (method === 'GET') {
    requirePermission(request, POPUP_ZONE_MENU, 'VIEW');
    if (item === undefined) throw notFound();
    return { status: 200, body: popupView(item, now) };
  }
  if (method === 'PUT') {
    requirePermission(request, POPUP_ZONE_MENU, 'UPDATE');
    if (item === undefined) throw notFound();
    if (sentVersion(body) !== item.version) throw conflict(STALE_VERSION);
    Object.assign(item, read(item));
    item.version += 1;
    return { status: 200, body: popupView(item, now) };
  }
  if (method === 'DELETE') {
    requirePermission(request, POPUP_ZONE_MENU, 'DELETE');
    if (item === undefined) throw notFound();
    item.deletedAt = now;
    return { status: 204 };
  }
  return null;
}

/* ---------- 공개 폼 ---------- */

const EMAIL = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;
const PHONE = /^[0-9+\-() ]{7,20}$/;

const FORM_MESSAGES: Record<string, Record<string, string>> = {
  required: text('필수 항목입니다.', 'This field is required.'),
  invalid: text('값이 올바르지 않습니다.', 'The value is not valid.'),
  email: text('이메일 주소를 확인해 주세요.', 'Check the email address.'),
  phone: text('전화번호를 확인해 주세요.', 'Check the phone number.'),
  unknownField: text(
    '양식이 변경되어 현재 양식에 없는 항목이 들어 있습니다.',
    'The form has changed. Reload the page and try again.',
  ),
  collection: text(
    '개인정보 수집·이용에 동의해야 제출할 수 있습니다.',
    'You need to agree to the collection and use of personal information to submit this form.',
  ),
  validation: text('입력한 내용을 확인해 주세요.', 'Check what you entered.'),
  'policy-changed': text(
    '개인정보 처리방침이 변경되었습니다. 새 안내를 확인하고 다시 동의해 주세요.',
    'Our Privacy Policy has changed. Please review the updated notice and agree again.',
  ),
  rateLimited: text(
    '요청이 너무 많습니다. 잠시 뒤 다시 시도해 주세요.',
    'Too many requests. Try again in a little while.',
  ),
};
const formMessage = (key: string, locale: string) => localized(FORM_MESSAGES[key] ?? {}, locale);

/** 개인정보를 받는 양식인지 (`PublicForm.collectsPersonalData`) */
function personalForm(form: FakeFormDefinition): boolean {
  return form.fields.some((field) => field.personalData);
}

function formView(form: FakeFormDefinition, locale: string) {
  return {
    key: form.key,
    label: localized(form.label, locale),
    fields: form.fields.map((field) => ({
      name: field.name,
      type: field.type,
      label: localized(field.label, locale),
      required: field.required,
      maxLength: field.maxLength,
      options: field.options.map((option) => ({
        value: option.value,
        label: localized(option.label, locale),
      })),
      help: field.help === undefined ? null : localized(field.help, locale),
      min: field.min ?? null,
      max: field.max ?? null,
    })),
    purpose: localized(form.purpose, locale),
    retention: localized(form.retention, locale),
    personalItems: form.fields
      .filter((field) => field.personalData)
      .map((field) => localized(field.label, locale)),
    collectionConsentRequired: form.consentRequired,
    transfer:
      form.transfers.length === 0
        ? null
        : {
            consentRequired: form.consentRequired,
            items: form.transfers.map((transfer) => ({
              recipient: transfer.recipient,
              contact: transfer.contact,
              country: localized(transfer.country, locale),
              sentItems: localized(transfer.sentItems, locale),
              whenHow: localized(transfer.whenHow, locale),
              purpose: localized(transfer.purpose, locale),
              retention: localized(transfer.retention, locale),
            })),
            refusal: transferRefusal(form, locale),
          },
    alternativeContact:
      form.alternativeContact === null ? null : localized(form.alternativeContact, locale),
    policyUrl: locale === DEFAULT_LOCALE ? '/privacy' : `/${locale.toLowerCase()}/privacy`,
    policyVersion: form.fields.some((field) => field.personalData) ? FORM_POLICY_VERSION : null,
    replyable: form.replyable,
    privacyPolicyPending: false,
  };
}

/** 폼의 안내가 나온 처리방침의 버전 */
const FORM_POLICY_VERSION = '3';

/** 국외 이전을 거부하는 방법과 그 효과 (`FormSubmissionService.refusal`) */
function transferRefusal(form: FakeFormDefinition, locale: string): string {
  const contact =
    form.alternativeContact === null ? '' : localized(form.alternativeContact, locale);
  return locale === 'en'
    ? `If you do not agree to the overseas transfer of your personal information, you cannot submit this form. You can contact us another way instead. ${contact}`
    : `개인정보의 국외 이전에 동의하지 않으면 이 양식으로 보낼 수 없습니다. 대신 다음 방법으로 연락하실 수 있습니다. ${contact}`;
}

/** 제출 값을 폼 정의로 검사한다 (`FormSubmissionService.validate`). 오류의 칸 이름은 `values.<항목>`이다 */
function validateSubmission(
  form: FakeFormDefinition,
  submitted: Record<string, unknown>,
  locale: string,
): { values: Record<string, string>; errors: { field: string; message: string }[] } {
  const errors: { field: string; message: string }[] = [];
  const values: Record<string, string> = {};
  const known = new Set(form.fields.map((field) => field.name));
  if (Object.keys(submitted).some((name) => !known.has(name))) {
    errors.push({ field: 'values', message: formMessage('unknownField', locale) });
  }
  for (const field of form.fields) {
    const path = `values.${field.name}`;
    const raw = submitted[field.name];
    if (field.type === 'CHECKBOX') {
      if (raw !== undefined && raw !== null && typeof raw !== 'boolean') {
        errors.push({ field: path, message: formMessage('invalid', locale) });
        continue;
      }
      if (field.required && raw !== true) {
        errors.push({ field: path, message: formMessage('required', locale) });
      }
      values[field.name] = String(raw === true);
      continue;
    }
    if (raw !== undefined && raw !== null && typeof raw !== 'string') {
      errors.push({ field: path, message: formMessage('invalid', locale) });
      continue;
    }
    const value = (raw ?? '').trim();
    if (value === '') {
      if (field.required) errors.push({ field: path, message: formMessage('required', locale) });
      continue;
    }
    if (value.length > field.maxLength) {
      errors.push({
        field: path,
        message:
          locale === 'en'
            ? `Enter up to ${field.maxLength} characters.`
            : `${field.maxLength}자까지 입력할 수 있습니다.`,
      });
      continue;
    }
    if (field.type === 'EMAIL' && !EMAIL.test(value)) {
      errors.push({ field: path, message: formMessage('email', locale) });
      continue;
    }
    if (field.type === 'PHONE' && !PHONE.test(value)) {
      errors.push({ field: path, message: formMessage('phone', locale) });
      continue;
    }
    if (field.type === 'SELECT' && !field.options.some((option) => option.value === value)) {
      errors.push({ field: path, message: formMessage('invalid', locale) });
      continue;
    }
    if (field.type === 'DATE' || field.type === 'NUMBER') {
      const message = rangeError(field, value, locale);
      if (message !== undefined) {
        errors.push({ field: path, message });
        continue;
      }
    }
    values[field.name] = field.type === 'NUMBER' ? String(Number(value)) : value;
  }
  return { values, errors };
}

/** 날짜·수 값의 오류. 화면의 검사와 같은 규칙이라 그 함수를 쓴다 */
function rangeError(field: FakeFormField, value: string, locale: string): string | undefined {
  if (field.type === 'DATE')
    return dateErrorText(value, { min: field.min, max: field.max }, locale);
  return numberErrorText(
    value,
    {
      min: field.min === undefined ? undefined : Number(field.min),
      max: field.max === undefined ? undefined : Number(field.max),
      negative: field.min?.startsWith('-') === true,
    },
    locale,
  );
}

/**
 * 공개 API: 팝업존(`GET /api/public/popup-zone`), 폼 정의(`GET /api/public/forms/{key}`),
 * 폼 제출(`POST /api/public/forms/{key}/submissions`). 로그인 없이 부른다. 제출의 CSRF는 부르는 쪽이 먼저 본다.
 * 맡지 않는 주소면 null.
 */
export function routePublicFeatures(
  state: FeatureState,
  content: ContentState,
  request: Pick<ContentRequest, 'method' | 'path' | 'url' | 'body'>,
): Reply | null {
  const { method, path, url, body } = request;
  const locale = publicLocale(url);
  const now = Date.now();

  if (path === ACCESSIBILITY_MARK_PUBLIC_URL && method === 'GET') {
    // 기본 언어의 화면에만 낸다: 외국어 화면은 따로 인증받는 사이트다
    return {
      status: 200,
      body:
        locale === DEFAULT_LOCALE ? accessibilityMarkNotice(state, content, now) : { mark: null },
    };
  }
  if (path === '/api/public/popup-zone' && method === 'GET') {
    const placement = url.searchParams.get('placement');
    return {
      status: 200,
      body: ordered(state.popupItems)
        .filter(
          (item) =>
            item.locale === locale &&
            popupState(item, now) === 'ACTIVE' &&
            (placement === null || placement === item.placement),
        )
        .map((item) => ({
          id: item.id,
          title: item.title,
          image: publicImage(content, item.image),
          text: item.text,
          href: item.href,
          newWindow: item.newWindow,
          placement: item.placement,
        })),
    };
  }

  if (path === '/api/public/form-replies/view' && method === 'POST') {
    return { status: 200, body: sampleInquiry(state, body['token'], locale, now) };
  }
  if (path === '/api/public/form-replies/links' && method === 'POST') {
    const email = typeof body['email'] === 'string' ? body['email'].trim() : '';
    if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email)) {
      throw new Problem(400, 'validation', formMessage('validation', locale), {
        errors: [{ field: 'email', message: formMessage('email', locale) }],
      });
    }
    state.replyLinkRequests += 1;
    if (state.replyLinkRequests > 3) {
      throw new Problem(
        429,
        'rate-limited',
        formMessage('rateLimited', locale),
        {},
        {
          'Retry-After': '3600',
        },
      );
    }
    // 문의가 있든 없든 같은 204다(문의 존재를 드러내지 않는다). 가짜 서버는 메일을 보내지 않는다
    return { status: 204 };
  }

  const match = /^\/api\/public\/forms\/([a-z][a-z0-9-]*)(\/submissions)?$/.exec(path);
  if (match === null) return null;
  const form = state.forms.find((candidate) => candidate.key === match[1]);
  if (form === undefined) throw notFound();
  if (match[2] === undefined) {
    if (method !== 'GET') return null;
    return {
      status: 200,
      body: {
        ...formView(form, locale),
        privacyPolicyPending: state.privacyPolicyPending && personalForm(form),
      },
    };
  }
  if (method !== 'POST') return null;
  // 개인정보를 받는 양식은 처리방침을 시행하기 전에 받지 않는다 (`FormSubmissionService.submit`)
  if (state.privacyPolicyPending && personalForm(form)) {
    throw new Problem(
      409,
      'privacy-policy-required',
      '이 기능에 적용할 개인정보 처리방침을 준비하고 있어, 지금은 이 기능으로 개인정보를 받지 않습니다. 나중에 다시 이용해 주세요.',
    );
  }
  if (state.formRateLimited > 0) {
    state.formRateLimited -= 1;
    throw new Problem(
      429,
      'rate-limited',
      formMessage('rateLimited', locale),
      {},
      {
        'Retry-After': '120',
      },
    );
  }
  // 사람에게 보이지 않는 칸에 값이 있으면 받은 것처럼 답하고 저장하지 않는다
  const website = body['website'];
  if (typeof website === 'string' && website.trim() !== '') {
    return { status: 201, body: { receivedAt: iso(now) } };
  }
  // 같은 화면에서 다시 보낸 제출(같은 키)은 새로 받지 않고 처음 받은 때를 돌려준다
  const idempotencyKey =
    typeof body['idempotencyKey'] === 'string' ? `${form.key} ${body['idempotencyKey']}` : null;
  const before = idempotencyKey === null ? undefined : state.receivedKeys[idempotencyKey];
  if (before !== undefined) return { status: 201, body: { receivedAt: iso(before) } };
  const submitted =
    typeof body['values'] === 'object' && body['values'] !== null
      ? (body['values'] as Record<string, unknown>)
      : {};
  const { values, errors } = validateSubmission(form, submitted, locale);
  if (form.consentRequired) {
    const consent =
      typeof body['consent'] === 'object' && body['consent'] !== null
        ? (body['consent'] as Record<string, unknown>)
        : {};
    if (consent['fourteenOrOlder'] !== true) {
      const contact =
        form.alternativeContact === null ? '' : localized(form.alternativeContact, locale);
      errors.push({
        field: 'consent.fourteenOrOlder',
        message:
          locale === 'en'
            ? `Check the box to confirm that you are 14 or older to submit this form. If you are under 14, please contact us with a parent or guardian. ${contact}`
            : `만 14세 이상인지 체크해야 제출할 수 있습니다. 만 14세가 되지 않았으면 보호자와 함께 다음 방법으로 연락해 주세요. ${contact}`,
      });
    }
    if (consent['collection'] !== true) {
      errors.push({ field: 'consent.collection', message: formMessage('collection', locale) });
    }
    if (consent['policyVersion'] !== FORM_POLICY_VERSION) {
      throw new Problem(409, 'privacy-policy-changed', formMessage('policy-changed', locale));
    }
    if (form.transfers.length > 0 && consent['transfer'] !== true) {
      const contact =
        form.alternativeContact === null ? '' : localized(form.alternativeContact, locale);
      errors.push({
        field: 'consent.transfer',
        message:
          locale === 'en'
            ? `You need to agree to the overseas transfer of personal information to submit this form. If you do not agree, please contact us another way. ${contact}`
            : `개인정보의 국외 이전에 동의해야 제출할 수 있습니다. 동의하지 않으시면 다음 방법으로 연락해 주세요. ${contact}`,
      });
    }
  }
  if (errors.length > 0) {
    throw new Problem(400, 'validation', formMessage('validation', locale), { errors });
  }
  const rejected = form.key === 'seminar' ? seminarRejection(state, values, now, locale) : null;
  if (rejected !== null) {
    throw new Problem(400, 'validation', formMessage('validation', locale), { errors: [rejected] });
  }
  state.submissions.push({
    id: state.nextSubmissionId,
    formKey: form.key,
    status: 'RECEIVED',
    locale,
    values,
    consentedAt: form.consentRequired ? now : null,
    receivedAt: now,
    handledAt: null,
    purgeAt: now + form.retentionDays * DAY,
    version: 0,
    reply: null,
  });
  state.nextSubmissionId += 1;
  if (idempotencyKey !== null) state.receivedKeys[idempotencyKey] = now;
  return { status: 201, body: { receivedAt: iso(now) } };
}

/** 세미나의 접수 처리기가 거절하는 이유 (데모 백엔드의 `SeminarSeats`). 받으면 null */
function seminarRejection(
  state: FeatureState,
  values: Record<string, string>,
  now: number,
  locale: string,
): { field: string; message: string } | null {
  const day = (after: number) => new Date(now + 9 * HOUR + after * DAY).toISOString().slice(0, 10);
  const attendOn = values['attendOn'] ?? '';
  if (attendOn <= day(0) || attendOn > day(60)) {
    return {
      field: 'values.attendOn',
      message:
        locale === 'en'
          ? 'Enter a date from tomorrow up to 60 days ahead.'
          : '내일부터 60일 뒤까지의 날짜를 입력해 주세요.',
    };
  }
  const taken = state.submissions
    .filter((each) => each.formKey === 'seminar' && each.values['attendOn'] === attendOn)
    .reduce((sum, each) => sum + Number(each.values['people']), 0);
  const left = 30 - taken;
  if (left <= 0) {
    return {
      field: 'values.attendOn',
      message:
        locale === 'en'
          ? 'Registration for this date is closed. Please enter another date.'
          : '이 날짜는 신청이 마감되었습니다. 다른 날짜를 입력해 주세요.',
    };
  }
  if (Number(values['people']) <= left) return null;
  return {
    field: 'values.people',
    message:
      locale === 'en'
        ? `Only ${String(left)} more can register for this date. Reduce the number of people or enter another date.`
        : `이 날짜에는 ${String(left)}명까지 더 신청할 수 있습니다. 인원을 줄이거나 다른 날짜를 입력해 주세요.`,
  };
}

/** 개인정보로 보이는 모양(주민등록번호, 전화번호, 이메일)인지. 서버의 `PersonalDataPatterns`를 줄인 것이다 */
const PERSONAL_DATA_SHAPE =
  /[0-9]{6}[-\s]?[1-8][0-9]{6}|(?:\+82[-.\s]?1[016789]|01[016789])[-.\s]?[0-9]{3,4}[-.\s]?[0-9]{4}|0(?:2|[3-6][1-5]|70)[-.)\s]\s?[0-9]{3,4}[-.\s][0-9]{4}|[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)+/;

const listColumnsOf = (form: FakeFormDefinition) =>
  form.fields.filter((field) => field.listColumn === true);
const hideableOf = (form: FakeFormDefinition) =>
  listColumnsOf(form).filter((field) => field.type === 'TEXT');

/** 목록의 한 행에 보이는 항목 값 (`FormSubmissionService.listValues`) */
function listValues(form: FakeFormDefinition, submission: FakeSubmission) {
  return listColumnsOf(form).map((field) => {
    const value = submission.values[field.name] ?? '';
    if (value === '') return { name: field.name, value: null, hidden: null };
    if (field.type === 'TEXT' && submission.listTitleHidden === true) {
      return { name: field.name, value: null, hidden: 'ADMIN' };
    }
    if (field.type === 'TEXT' && PERSONAL_DATA_SHAPE.test(value)) {
      return { name: field.name, value: null, hidden: 'PERSONAL_DATA' };
    }
    return { name: field.name, value: optionLabel(field, value), hidden: null };
  });
}

/** 선택 항목 값의 선택지 글(관리자 화면이라 한국어). 선택지에 없는 값(옛 선택지)과 다른 종류는 값 그대로다 */
function optionLabel(field: FakeFormField, value: string): string {
  const option = field.options.find((candidate) => candidate.value === value);
  return option === undefined ? value : localized(option.label, DEFAULT_LOCALE);
}

const submissionSummary = (form: FakeFormDefinition) => (submission: FakeSubmission) => ({
  id: submission.id,
  status: submission.status,
  receivedAt: iso(submission.receivedAt),
  handledAt: iso(submission.handledAt),
  purgeAt: iso(submission.purgeAt),
  version: submission.version,
  listValues: listValues(form, submission),
});

function submissionDetail(form: FakeFormDefinition, submission: FakeSubmission) {
  return {
    id: submission.id,
    formKey: submission.formKey,
    status: submission.status,
    locale: submission.locale,
    // 관리자 화면은 한국어다
    values: form.fields
      .filter((field) => field.name in submission.values)
      .map((field) => ({
        name: field.name,
        label: localized(field.label, DEFAULT_LOCALE),
        // 상세도 목록과 같게 선택 항목은 선택지의 글로 보인다(예/아니요는 화면이 종류를 보고 읽는다)
        value: optionLabel(field, submission.values[field.name] ?? ''),
        personalData: field.personalData,
        type: field.type,
      })),
    consentedAt: iso(submission.consentedAt),
    consentText:
      submission.consentedAt === null
        ? null
        : `[만 14세 이상 확인] 제출한 사람이 "만 14세 이상입니다"에 직접 체크함 [수집·이용 동의] 항목: ${form.fields
            .filter((field) => field.personalData)
            .map((field) => localized(field.label, DEFAULT_LOCALE))
            .join(
              ', ',
            )} / 목적: ${localized(form.purpose, DEFAULT_LOCALE)} / 보유 기간: ${localized(
            form.retention,
            DEFAULT_LOCALE,
          )}${form.transfers
            .map(
              (transfer) =>
                ` [국외 이전 동의] 받는 곳: ${transfer.recipient} (${transfer.contact}) / 나라: ${localized(transfer.country, DEFAULT_LOCALE)} / 보내는 정보: ${localized(transfer.sentItems, DEFAULT_LOCALE)} / 보내는 시기와 방법: ${localized(transfer.whenHow, DEFAULT_LOCALE)} / 받는 곳의 이용 목적: ${localized(transfer.purpose, DEFAULT_LOCALE)} / 받는 곳의 보유·이용 기간: ${localized(transfer.retention, DEFAULT_LOCALE)}`,
            )
            .join('')}`,
    policyVersion: submission.consentedAt === null ? null : '3',
    receivedAt: iso(submission.receivedAt),
    handledBy: submission.handledAt === null ? null : 1,
    handledByName: submission.handledAt === null ? null : '김관리',
    handledAt: iso(submission.handledAt),
    purgeAt: iso(submission.purgeAt),
    version: submission.version,
    replyable: form.replyable,
    memberSubmitted: false,
    purgeCheck: 'FREE',
    hideableListColumns: hideableOf(form).map((field) => localized(field.label, DEFAULT_LOCALE)),
    listTitleHidden: submission.listTitleHidden === true,
    listAutoHidden: hideableOf(form).some((field) =>
      PERSONAL_DATA_SHAPE.test(submission.values[field.name] ?? ''),
    ),
    reply:
      submission.reply === null
        ? null
        : {
            body: submission.reply.body,
            repliedBy: 1,
            repliedByName: '김관리',
            repliedAt: iso(submission.reply.repliedAt),
            updatedBy: submission.reply.updatedAt === null ? null : 1,
            updatedByName: submission.reply.updatedAt === null ? null : '김관리',
            updatedAt: iso(submission.reply.updatedAt),
          },
  };
}

function routeFormsAdmin(state: FeatureState, request: ContentRequest): Reply | null {
  const { method, path, url, body } = request;
  const base = '/api/admin/forms';
  const menuOf = (form: FakeFormDefinition) => `${FORM_MENU_PREFIX}${form.key}`;
  const of = (form: FakeFormDefinition) =>
    state.submissions
      .filter((submission) => submission.formKey === form.key)
      .sort((a, b) => b.receivedAt - a.receivedAt || b.id - a.id);

  if (path === base && method === 'GET') {
    // 이 관리자가 조회 권한을 가진 폼만
    return {
      status: 200,
      body: state.forms
        .filter((form) => request.can(menuOf(form), 'VIEW'))
        .map((form) => {
          const count = (status: SubmissionStatus) =>
            of(form).filter((submission) => submission.status === status).length;
          return {
            key: form.key,
            label: localized(form.label, DEFAULT_LOCALE),
            menu: menuOf(form),
            personalData: form.fields.some((field) => field.personalData),
            preContract: form.preContract,
            retention: localized(form.retention, DEFAULT_LOCALE),
            received: count('RECEIVED'),
            inProgress: count('IN_PROGRESS'),
            answered: count('ANSWERED'),
            closed: count('CLOSED'),
            replyable: form.replyable,
            listColumns: listColumnsOf(form).map((field) => ({
              name: field.name,
              label: localized(field.label, DEFAULT_LOCALE),
              type: field.type,
            })),
          };
        }),
    };
  }
  const match =
    /^\/api\/admin\/forms\/([a-z][a-z0-9-]*)\/submissions(?:\/(\d+)(\/status|\/reply|\/list-title-hidden)?)?$/.exec(
      path,
    );
  if (match === null) return null;
  const form = state.forms.find((candidate) => candidate.key === match[1]);
  if (form === undefined) throw notFound();
  const require = (action: string) => {
    if (!request.can(menuOf(form), action)) throw forbidden(MESSAGES.forbidden);
  };
  if (match[2] === undefined) {
    if (method !== 'GET') return null;
    require('VIEW');
    const status = url.searchParams.get('status');
    const found = of(form).filter((submission) => status === null || submission.status === status);
    return { status: 200, body: paged(found.map(submissionSummary(form)), url) };
  }
  const submission = of(form).find((candidate) => candidate.id === Number(match[2]));
  if (match[3] === undefined && method === 'GET') {
    require('VIEW');
    if (submission === undefined) throw notFound();
    return { status: 200, body: submissionDetail(form, submission) };
  }
  if (match[3] === undefined && method === 'DELETE') {
    require('DELETE');
    if (submission === undefined) throw notFound();
    // 파기하는 까닭은 기본값 없이 고르고, 기타면 까닭을 적는다
    const cause = body['cause'];
    if (cause !== 'DATA_SUBJECT_REQUEST' && cause !== 'PURPOSE_ACHIEVED' && cause !== 'OTHER') {
      throw fieldError('cause', '파기 사유를 선택해 주세요.');
    }
    if (cause === 'OTHER' && (typeof body['reason'] !== 'string' || body['reason'].trim() === '')) {
      throw fieldError('reason', '사유를 입력해 주세요.');
    }
    state.submissions = state.submissions.filter((candidate) => candidate !== submission);
    return { status: 204 };
  }
  if (match[3] === '/status' && method === 'POST') {
    require('UPDATE');
    if (submission === undefined) throw notFound();
    const status = body['status'];
    if (typeof status !== 'string' || !SUBMISSION_STATUSES.includes(status)) {
      throw fieldError('status', MESSAGES.required);
    }
    if (status === 'ANSWERED' && submission.reply === null) {
      throw fieldError(
        'status',
        '답변을 입력하면 "답변 완료"가 됩니다. 답변 없이는 선택할 수 없습니다.',
      );
    }
    if (sentVersion(body) !== submission.version) throw conflict(STALE_VERSION);
    submission.status = status as SubmissionStatus;
    submission.handledAt = Date.now();
    submission.version += 1;
    return { status: 200, body: submissionDetail(form, submission) };
  }
  if (match[3] === '/list-title-hidden' && method === 'PUT') {
    // 목록에서만 가린다. 버전은 올리지 않는다
    require('UPDATE');
    if (submission === undefined || hideableOf(form).length === 0) throw notFound();
    submission.listTitleHidden = body['hidden'] === true;
    return { status: 200, body: submissionDetail(form, submission) };
  }
  if (match[3] === '/reply' && method === 'PUT') {
    require('UPDATE');
    if (submission === undefined || !form.replyable) throw notFound();
    const text = typeof body['body'] === 'string' ? body['body'].trim() : '';
    if (text === '') throw fieldError('body', MESSAGES.required);
    if (sentVersion(body) !== submission.version) throw conflict(STALE_VERSION);
    const now = Date.now();
    if (submission.reply === null) {
      submission.reply = { body: text, repliedAt: now, updatedAt: null };
      submission.status = 'ANSWERED';
      submission.handledAt = now;
    } else {
      submission.reply = { ...submission.reply, body: text, updatedAt: now };
    }
    submission.version += 1;
    return { status: 200, body: submissionDetail(form, submission) };
  }
  return null;
}

/** 견본 토큰으로 연 문의 (`POST /api/public/form-replies/view`). 그 밖의 토큰은 404다 */
function sampleInquiry(state: FeatureState, token: unknown, locale: string, now: number) {
  const contact = state.forms.find((form) => form.key === 'contact');
  if (contact === undefined || (token !== SAMPLE_REPLY_TOKEN && token !== SAMPLE_WAITING_TOKEN)) {
    throw notFound();
  }
  const label = (name: string) =>
    localized(contact.fields.find((field) => field.name === name)?.label ?? {}, locale);
  const answered = token === SAMPLE_REPLY_TOKEN;
  const receivedAt = now - 2 * DAY;
  return {
    id: 101,
    form: localized(contact.label, locale),
    receivedAt: iso(receivedAt),
    values: [
      { label: label('name'), value: '김민지' },
      { label: label('email'), value: 'visitor@example.org' },
      { label: label('message'), value: '강의실을 빌릴 수 있는지 궁금합니다.\n주말에도 되나요?' },
    ],
    answered,
    reply: answered
      ? '평일과 토요일에 빌릴 수 있습니다.\n홈페이지의 시설 이용 안내를 참고해 주세요.'
      : null,
    repliedAt: answered ? iso(now - DAY) : null,
    purgeAt: iso(receivedAt + contact.retentionDays * DAY),
    linkExpiresAt: iso(now + 6 * DAY),
    // 데모 사이트의 문의 화면
    formPage: '/contact',
  };
}

/**
 * 코어 기능의 관리자 API를 처리한다. 맡지 않는 주소면 null을 돌려준다.
 * 부르는 쪽(`fake-api.ts`)이 로그인과 CSRF를 이미 확인했다.
 */
export function routeFeatures(
  state: FeatureState,
  content: ContentState,
  request: ContentRequest,
): Reply | null {
  const { path } = request;
  if (path === ACCESSIBILITY_MARK_ADMIN_URL) {
    return routeAccessibilityMarkAdmin(state, content, request);
  }
  if (path.startsWith(ADMIN_THEME_URL)) return routeAdminTheme(state, content, request);
  if (path.startsWith('/api/admin/popup-zone-items')) {
    return routePopupZoneAdmin(state, content, request);
  }
  if (path.startsWith('/api/admin/forms')) return routeFormsAdmin(state, request);
  return null;
}

/** 폼마다 하나씩 생기는 관리자 메뉴(개인정보 처리 메뉴)의 키와 이름 */
export function formMenus(
  state: FeatureState,
): { key: string; label: string; personalData: boolean }[] {
  return state.forms.map((form) => ({
    key: `${FORM_MENU_PREFIX}${form.key}`,
    // 서버와 같다: 폼의 메뉴는 다른 메뉴와 헷갈리지 않게 폼 접수라고 적는다
    label: `폼 접수: ${localized(form.label, DEFAULT_LOCALE)}`,
    personalData: form.fields.some((field) => field.personalData),
  }));
}
