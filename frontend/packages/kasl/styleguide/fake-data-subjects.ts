import { maskEmail } from './fake-member-more.ts';
import type {
  DataSubjectCandidate,
  DataSubjectContext,
  DataSubjectKind,
} from '../src/admin/privacy/data-subjects-api.ts';
import type { ContentRequest } from './fake-content.ts';
import { type Reply, fieldError, forbidden, paged } from './fake-http.ts';

/*
 * 가짜 정보주체 찾기 API (`/api/admin/data-subjects`). 화면의 흐름과 접근성을 보는 데만 쓴다.
 * 응답의 모양은 백엔드 명세에서 만든 타입(`src/admin/privacy/data-subjects-api.ts`가 이름을 붙인 것)이다.
 * 원천은 다른 가짜 묶음의 상태(회원, 폼 제출, 비회원 댓글)를 그대로 읽는다: 회원 관리에서 본 사람과 같은 번호다.
 *
 * 자리(`context`)마다 종류와 권한:
 * - `provisions`(제공 대장): 회원(묶음 가능), 폼 제출(묶음 가능), 비회원 댓글. 최고관리자 + 재인증
 * - `privacy-requests`(정보주체 요구): 회원, 폼 제출, 비회원 댓글. 메뉴 `privacy-requests`의 조회 권한(이름 보기)·
 *   등록·수정 권한(찾기)
 * - `breach`(회원 유출 통지): 회원만. 최고관리자 + 재인증
 * - `audit`(감사 로그 필터): 회원, 폼 제출, 비회원 댓글. 최고관리자
 * 흉내만 내는 것: 결과를 본 개인정보 열람 기록.
 */

const BASE = '/api/admin/data-subjects';
const MIN_QUERY = 2;
const DAY = 86_400_000;
const CONTEXTS: readonly DataSubjectContext[] = [
  'provisions',
  'privacy-requests',
  'breach',
  'audit',
];

const MEMBER_STATUS: Record<string, string> = {
  APPROVAL_PENDING: '승인 대기',
  ACTIVE: '활성',
  SUSPENDED: '정지',
  GUARDIAN_REQUIRED: '보호자 동의 필요',
};
const SUBMISSION_STATUS: Record<string, string> = {
  RECEIVED: '접수',
  IN_PROGRESS: '처리 중',
  ANSWERED: '답변함',
  CLOSED: '종결',
};

/** 찾기가 읽는 원천. 가짜 서버의 다른 묶음이 채운다 */
export interface DataSubjectHost {
  superAdmin: boolean;
  can: (menu: string, action: string) => boolean;
  requireReauth: () => void;
  members: () => readonly {
    id: number;
    nickname: string;
    email: string;
    status: string;
    createdAt: number;
  }[];
  submissions: () => readonly {
    id: number;
    formKey: string;
    formName: string;
    name: string | null;
    email: string | null;
    status: string;
    receivedAt: number;
  }[];
  forms: () => readonly { key: string; name: string }[];
  guestComments: () => readonly {
    id: number;
    nickname: string;
    body: string | null;
    createdAt: number;
  }[];
}

/** 한국 날짜 */
const kstDate = (at: number) => new Date(at + 9 * 3_600_000).toISOString().slice(0, 10);

interface Source {
  kind: DataSubjectKind;
  /** 최근 것부터 */
  all: () => {
    candidate: DataSubjectCandidate;
    words: string[];
    at: number;
    extra: Record<string, string>;
  }[];
}

function sources(host: DataSubjectHost): Source[] {
  const member: Source = {
    kind: {
      type: 'member',
      label: '회원',
      canGroup: true,
      groupFields: [
        {
          name: 'status',
          label: '상태',
          kind: 'select',
          options: Object.entries(MEMBER_STATUS).map(([value, label]) => ({ value, label })),
        },
        { name: 'joinedFrom', label: '가입 시작 날짜', kind: 'date', options: null },
        { name: 'joinedTo', label: '가입 끝 날짜', kind: 'date', options: null },
      ],
    },
    all: () =>
      [...host.members()]
        .sort((a, b) => b.createdAt - a.createdAt)
        .map((each) => ({
          candidate: {
            ref: `member:${String(each.id)}`,
            type: 'member',
            id: each.id,
            label: each.nickname,
            secondary: maskEmail(each.email),
            date: kstDate(each.createdAt),
            status: MEMBER_STATUS[each.status] ?? each.status,
            parent: null,
          },
          words: [each.nickname, each.email, String(each.id)],
          at: each.createdAt,
          extra: { status: each.status },
        })),
  };
  const submission: Source = {
    kind: {
      type: 'form-submission',
      label: '폼 접수',
      canGroup: true,
      groupFields: [
        {
          name: 'form',
          label: '폼',
          kind: 'select',
          options: host.forms().map((form) => ({ value: form.key, label: form.name })),
        },
        { name: 'submittedFrom', label: '제출 시작 날짜', kind: 'date', options: null },
        { name: 'submittedTo', label: '제출 끝 날짜', kind: 'date', options: null },
      ],
    },
    all: () =>
      [...host.submissions()]
        .sort((a, b) => b.receivedAt - a.receivedAt)
        .map((each) => ({
          candidate: {
            ref: `form-submission:${String(each.id)}`,
            type: 'form-submission',
            id: each.id,
            label: each.name === null ? each.formName : `${each.formName} · ${each.name}`,
            secondary: each.email === null ? null : maskEmail(each.email),
            date: kstDate(each.receivedAt),
            status: SUBMISSION_STATUS[each.status] ?? each.status,
            // 폼 제출의 상세 주소(`/forms/<폼>/<번호>`)를 만드는 데 쓰는 폼의 키
            parent: each.formKey,
          },
          words: [each.formName, each.name ?? '', each.email ?? ''],
          at: each.receivedAt,
          extra: { form: each.formKey },
        })),
  };
  const comment: Source = {
    kind: { type: 'comment', label: '비회원 댓글', canGroup: false, groupFields: [] },
    all: () =>
      [...host.guestComments()]
        .sort((a, b) => b.createdAt - a.createdAt)
        .map((each) => ({
          candidate: {
            ref: `comment:${String(each.id)}`,
            type: 'comment',
            id: each.id,
            label: each.nickname,
            secondary: each.body === null ? null : each.body.slice(0, 20),
            date: kstDate(each.createdAt),
            status: null,
            parent: null,
          },
          // 암호문 이메일로는 찾지 않는다
          words: [each.nickname, each.body ?? ''],
          at: each.createdAt,
          extra: {},
        })),
  };
  return [member, submission, comment];
}

function kindsOf(host: DataSubjectHost, context: DataSubjectContext): Source[] {
  const all = sources(host);
  if (context === 'breach') return all.filter((source) => source.kind.type === 'member');
  return all;
}

function contextOf(value: unknown): DataSubjectContext {
  const found = CONTEXTS.find((context) => context === value);
  if (found === undefined) throw fieldError('context', '쓰는 자리를 알 수 없습니다.');
  return found;
}

/** 자리마다의 권한. `look`은 이름만 다시 보는 것(상세 화면) */
function authorize(host: DataSubjectHost, context: DataSubjectContext, look: boolean): void {
  switch (context) {
    case 'privacy-requests':
      if (
        !host.can('privacy-requests', 'CREATE') &&
        !host.can('privacy-requests', 'UPDATE') &&
        !(look && host.can('privacy-requests', 'VIEW'))
      ) {
        throw forbidden('이 작업을 할 권한이 없습니다.');
      }
      return;
    case 'audit':
      if (!host.superAdmin) throw forbidden('최고관리자만 사용할 수 있습니다.');
      return;
    case 'provisions':
    case 'breach':
      if (!host.superAdmin) throw forbidden('최고관리자만 사용할 수 있습니다.');
      host.requireReauth();
      return;
  }
}

/** 묶음 조건에 맞는지(기준일까지 가입·제출한 사람) */
function inGroup(
  entry: { at: number; extra: Record<string, string> },
  condition: Record<string, unknown>,
  asOf: string,
): boolean {
  const day = kstDate(entry.at);
  if (day > asOf) return false;
  for (const [name, raw] of Object.entries(condition)) {
    const wanted = typeof raw === 'string' ? raw : '';
    if (wanted === '') continue;
    if (name === 'joinedFrom' || name === 'submittedFrom') {
      if (day < wanted) return false;
    } else if (name === 'joinedTo' || name === 'submittedTo') {
      if (day > wanted) return false;
    } else if (entry.extra[name] !== wanted) {
      return false;
    }
  }
  return true;
}

function summaryOf(source: Source, condition: Record<string, unknown>, asOf: string): string {
  const parts: string[] = [];
  for (const field of source.kind.groupFields) {
    const raw = condition[field.name];
    if (typeof raw !== 'string' || raw === '') continue;
    const shown = field.options?.find((option) => option.value === raw)?.label ?? raw;
    parts.push(`${field.label} ${shown}`);
  }
  const what =
    parts.length === 0 ? `${source.kind.label} 전체` : `${source.kind.label}(${parts.join(', ')})`;
  return `${what}, ${asOf} 기준`;
}

/** 관리자 API. 이 묶음의 주소가 아니면 null */
export function routeDataSubjects(host: DataSubjectHost, request: ContentRequest): Reply | null {
  const { method, path, url, body } = request;
  if (!path.startsWith(`${BASE}/`)) return null;
  const key = `${method} ${path}`;

  if (key === `GET ${BASE}/kinds`) {
    const context = contextOf(url.searchParams.get('context'));
    authorize(host, context, true);
    return { status: 200, body: { items: kindsOf(host, context).map((source) => source.kind) } };
  }

  if (key === `GET ${BASE}/search`) {
    const context = contextOf(url.searchParams.get('context'));
    authorize(host, context, false);
    const source = kindsOf(host, context).find(
      (each) => each.kind.type === url.searchParams.get('type'),
    );
    if (source === undefined) throw fieldError('type', '고를 수 없는 종류입니다.');
    const q = (url.searchParams.get('q') ?? '').trim();
    if (q.length < MIN_QUERY) throw fieldError('q', '두 글자 이상 입력해 주세요.');
    const words = q.toLocaleLowerCase();
    const digits = /^\d+$/.test(q);
    const found = source
      .all()
      .filter((entry) =>
        digits && source.kind.type === 'member'
          ? String(entry.candidate.id) === q
          : entry.words.some((word) => word.toLocaleLowerCase().includes(words)),
      )
      .map((entry) => entry.candidate);
    return { status: 200, body: paged(found, url) };
  }

  if (key === `POST ${BASE}/describe`) {
    const context = contextOf(body['context']);
    authorize(host, context, true);
    const refs = Array.isArray(body['refs'])
      ? body['refs'].filter((ref): ref is string => typeof ref === 'string')
      : [];
    if (refs.length > 1000) throw fieldError('refs', '한 번에 1,000개까지 물을 수 있습니다.');
    const all = new Map(
      kindsOf(host, context).flatMap((source) =>
        source.all().map((entry) => [entry.candidate.ref, entry.candidate] as const),
      ),
    );
    const items: DataSubjectCandidate[] = [];
    const missing: string[] = [];
    for (const ref of refs) {
      const found = all.get(ref);
      if (found === undefined) missing.push(ref);
      else items.push(found);
    }
    return { status: 200, body: { items, missing } };
  }

  if (key === `POST ${BASE}/group-preview`) {
    const context = contextOf(body['context']);
    authorize(host, context, false);
    const source = kindsOf(host, context).find((each) => each.kind.type === body['type']);
    if (source === undefined || !source.kind.canGroup) {
      throw fieldError('type', '묶음으로 고를 수 없는 종류입니다.');
    }
    const asOf = typeof body['asOf'] === 'string' ? body['asOf'] : '';
    if (!/^\d{4}-\d{2}-\d{2}$/.test(asOf)) throw fieldError('asOf', '명단 기준일을 입력해 주세요.');
    if (asOf > kstDate(Date.now() + DAY)) {
      throw fieldError('asOf', '명단 기준일은 오늘이거나 그 전이어야 합니다.');
    }
    const raw = body['condition'];
    const condition =
      raw !== null && typeof raw === 'object' && !Array.isArray(raw)
        ? (raw as Record<string, unknown>)
        : {};
    const count = source.all().filter((entry) => inGroup(entry, condition, asOf)).length;
    return { status: 200, body: { count, summary: summaryOf(source, condition, asOf) } };
  }

  return null;
}

/** 가짜 제공 대장이 묶음 명단을 고정할 때 쓴다: 조건과 기준일에 맞는 참조 */
export function groupRefs(
  host: DataSubjectHost,
  type: string,
  condition: Record<string, unknown>,
  asOf: string,
): string[] | null {
  const source = sources(host).find((each) => each.kind.type === type);
  if (source === undefined || !source.kind.canGroup) return null;
  return source
    .all()
    .filter((entry) => inGroup(entry, condition, asOf))
    .map((entry) => entry.candidate.ref);
}

/** 지금 남아 있는 참조만 거른다(원천이 파기된 것은 빠진다) */
export function existingRefs(host: DataSubjectHost, refs: readonly string[]): string[] {
  const all = new Set(
    sources(host).flatMap((source) => source.all().map((entry) => entry.candidate.ref)),
  );
  return refs.filter((ref) => all.has(ref));
}

/** 종류의 이름표(없으면 참조의 앞부분) */
export function kindLabelOf(host: DataSubjectHost, type: string): string {
  return sources(host).find((each) => each.kind.type === type)?.kind.label ?? type;
}
