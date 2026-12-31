import {
  type Reply,
  Problem,
  STALE_VERSION,
  conflict,
  fieldError,
  forbidden,
  notFound,
  paged,
} from './fake-http.ts';
import type { FakeForm } from './fake-content.ts';
import type { components } from '../src/moderation/generated/schema.ts';

/** 응답의 모양은 백엔드 명세에서 만든 타입으로 검사한다: 가짜가 실제와 벌어지면 컴파일되지 않는다 */
type Api = components['schemas'];
type LegalRequest = Api['LegalRequestView'];
type LegalFile = Api['LegalRequestFileView'];
type FileKind = LegalFile['kind'];

/*
 * 신고 모듈의 가짜 기관 요청 API (`/api/admin/legal-requests`). 응답의 모양(경로, 상태 코드, `code`, `errors[].field`)은
 * 백엔드 `LegalRequestController`에 맞췄다. 근거는 다섯만 둔다(선거관리위원회 요청, 방송미디어통신위원회 명령, 긴급차단, 저작권 계정 정지 명령, 저작권 게시중단).
 * 흉내만 내는 것: 글 가리기, 메일(처리 기록만 남긴다), 감사 기록, 기한 계산(게시중단의 통보 기한만, 휴일 없이), 보관 기간의 파기.
 * 받은 서류는 내용의 첫 바이트로 PDF·JPEG·PNG만 받고(아니면 415 `unsupported`), 여는 것은 재인증이 필요하다.
 */

const MENU = 'reports';
const BASE = '/api/admin/legal-requests';
/** 보관 기간의 근거 목록 (서버 `kasl.legal-request.retention.basis`의 줄 일부) */
const RETENTION_BASIS = [
  '기간을 정한 법이 없습니다: 개인정보 보호법 제21조 제1항은 목적을 이루면 파기하라고만 정합니다. 아래는 기간을 선택할 때 참고할 시효와 기한입니다.',
  '선거관리위원회 요청: 따르지 않은 죄(공직선거법 제256조 제3항 제1호 마목)의 공소시효는 선거일 후 6개월(제268조 제1항), 과태료(제261조 제6항 제4호)는 위반행위가 끝난 날부터 5년이 지나면 부과할 수 없습니다(질서위반행위규제법 제19조 제1항).',
  '방송미디어통신위원회 명령: 불이행(정보통신망법 제73조 제5호, 2년 이하 징역)의 공소시효는 5년입니다(형사소송법 제249조 제1항 제5호).',
  '손해배상: 근거와 관계없이 조치(또는 따르지 않은 것)를 두고 불법행위로 청구하는 권리는 손해와 가해자를 안 날부터 3년, 불법행위를 한 날부터 10년이 지나면 시효로 소멸합니다(민법 제766조 제1항·제2항).',
].join('\n');
const MAX_FILES = 10;

const BASES: Api['BasisView'][] = [
  {
    basis: 'ELECTION',
    dueRequired: true,
    opinion: false,
    optional: false,
    measures: [
      { measure: 'DELETE', authorNotice: 'ALWAYS', blocks: true, noticeRecommended: false },
      { measure: 'RESTRICT', authorNotice: 'ALWAYS', blocks: true, noticeRecommended: false },
    ],
  },
  {
    basis: 'KCC_ORDER',
    dueRequired: false,
    opinion: true,
    optional: false,
    measures: [
      { measure: 'RESTRICT', authorNotice: 'CHOOSE', blocks: true, noticeRecommended: false },
    ],
  },
  {
    basis: 'COPYRIGHT_EMERGENCY',
    dueRequired: false,
    opinion: false,
    optional: false,
    measures: [
      { measure: 'BLOCK_ACCESS', authorNotice: 'CHOOSE', blocks: true, noticeRecommended: true },
    ],
  },
  {
    basis: 'COPYRIGHT_ORDER',
    dueRequired: false,
    opinion: false,
    optional: false,
    measures: [
      {
        measure: 'SUSPEND_ACCOUNT',
        authorNotice: 'ALWAYS',
        blocks: false,
        noticeRecommended: false,
      },
    ],
  },
  {
    basis: 'COPYRIGHT_TAKEDOWN',
    dueRequired: false,
    opinion: false,
    optional: false,
    measures: [{ measure: 'STOP', authorNotice: 'ALWAYS', blocks: true, noticeRecommended: false }],
  },
];

interface StoredFile extends LegalFile {
  data: Buffer;
}

interface StoredRequest {
  view: LegalRequest;
  files: StoredFile[];
}

export interface LegalRequestState {
  requests: StoredRequest[];
  nextId: number;
  nextFileId: number;
  nextEventId: number;
  nextTargetId: number;
  nextIntakeNo: number;
  objection: Api['ReportObjectionSettingsView'];
}

export function createLegalRequests(): LegalRequestState {
  return {
    requests: [],
    nextId: 1,
    nextFileId: 1,
    nextEventId: 1,
    nextTargetId: 1,
    nextIntakeNo: 1,
    objection: {
      channel: 'CONTACT',
      removalDays: null,
      pagePath: '/report-objection',
      maxDays: 180,
      recordMonths: 36,
      version: '0.0',
    },
  };
}

/**
 * 공개 "저작권 보호 안내"(`/copyright`)의 수령인 (`GET /api/public/copyright-agent`, `CopyrightAgentView`).
 * 가짜 API는 사이트 설정의 수령인을 다 적은 사이트처럼 늘 같은 값을 준다. 기간은 `ComplianceDefaults.COPYRIGHT_RESUME_REQUEST_DAYS`
 */
const COPYRIGHT_AGENT: Api['CopyrightAgentView'] = {
  configured: true,
  name: '김저작',
  department: '운영지원팀',
  phone: '02-123-4567',
  fax: null,
  faxNoneReason: '팩스를 두지 않음',
  email: 'copyright@example.org',
  address: '서울특별시 중구 세종대로 1',
  resumeRequestDays: 30,
};

/** 신고 모듈의 공개 API(저작권 수령인). 맡지 않는 주소면 null */
export function routePublicLegal(request: { method: string; path: string }): Reply | null {
  if (request.method === 'GET' && request.path === '/api/public/copyright-agent') {
    return { status: 200, body: COPYRIGHT_AGENT };
  }
  return null;
}

export interface LegalRequestHost {
  can: (menu: string, action: string) => boolean;
  requireReauth: () => void;
  me: { displayName: string };
}

export interface LegalRequestRequest {
  method: string;
  path: string;
  url: URL;
  body: Record<string, unknown>;
  form: FakeForm | null;
}

const today = () => new Date().toISOString().slice(0, 10);

const plusDays = (days: number) =>
  new Date(Date.now() + days * 86_400_000).toISOString().slice(0, 10);
/** 중단한 날부터 통보를 마칠 날수 (`ComplianceDefaults.COPYRIGHT_TAKEDOWN_NOTICE_DAYS`) */
const TAKEDOWN_NOTICE_DAYS = 3;
/** 통보받은 날부터 재개를 요청할 수 있는 날수 (`ComplianceDefaults.COPYRIGHT_RESUME_REQUEST_DAYS`) */
const RESUME_REQUEST_DAYS = 30;

/** 재개예정일로 고를 수 있는 날(서버의 `resumeDates`와 같다). 요구받은 날의 7일 이후부터 14일까지, 남은 날이 없으면 내일부터 */
function resumeDates(on: unknown): Api['LegalRequestView']['deadlines'] {
  const requested = typeof on === 'string' ? on : plusDays(0);
  const after = (days: number) =>
    new Date(Date.parse(requested) + days * 86_400_000).toISOString().slice(0, 10);
  const row = (
    kind: Api['LegalRequestView']['deadlines'][number]['kind'],
    recommended: string,
    statutory: string,
  ) => ({ kind, recommended, statutory, done: false, immediate: false });
  const tomorrow = plusDays(1);
  const [first, last] = [after(7), after(14)];
  if (last < tomorrow) {
    return [row('RESUME_DATE_PASSED', first, last), row('RESUME_DATE_FROM', tomorrow, tomorrow)];
  }
  return [row('RESUME_DATE_RANGE', first < tomorrow ? tomorrow : first, last)];
}

type TargetRef = Api['LegalRequestCreate']['targets'][number];

/** 게시중단이면 게시자마다 나눈다. 견본의 회원 글은 홀수·짝수 번호로 글쓴 회원이 둘이고, 댓글은 비회원이 써서 글마다 나눈다 */
function groupByAuthor(targets: TargetRef[], takedown: boolean): TargetRef[][] {
  const groups = new Map<string, TargetRef[]>();
  for (const target of targets) {
    const key = !takedown
      ? ''
      : target.targetType === 'member-post'
        ? `member:${String(target.targetId % 2)}`
        : `target:${String(target.targetId)}`;
    groups.set(key, [...(groups.get(key) ?? []), target]);
  }
  return [...groups.values()];
}

function detectType(data: Buffer): string | null {
  if (data.subarray(0, 5).toString('latin1') === '%PDF-') return 'application/pdf';
  if (data[0] === 0xff && data[1] === 0xd8 && data[2] === 0xff) return 'image/jpeg';
  if (data.subarray(0, 8).equals(Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]))) {
    return 'image/png';
  }
  return null;
}

function siblingsOf(state: LegalRequestState, stored: StoredRequest): Api['SiblingView'][] {
  return state.requests
    .filter((each) => each !== stored && each.view.intakeNo === stored.view.intakeNo)
    .map(({ view: { id, targets, status, stage, stageOn } }) => ({
      id,
      targets,
      status,
      stage,
      stageOn,
    }));
}

function view(state: LegalRequestState, stored: StoredRequest): LegalRequest {
  return {
    ...stored.view,
    siblings: siblingsOf(state, stored),
    splittable:
      stored.view.targets.length > 1 &&
      (stored.view.status === 'OPEN' ||
        (stored.view.blocked && stored.view.basis !== 'COPYRIGHT_TAKEDOWN')),
    files: stored.files.map(({ data: _data, ...file }) => file),
  };
}

function addEvent(
  state: LegalRequestState,
  stored: StoredRequest,
  kind: Api['EventView']['kind'],
  host: LegalRequestHost,
  extra: Partial<Api['EventView']> = {},
) {
  stored.view.events.push({
    id: state.nextEventId++,
    kind,
    occurredOn: today(),
    channel: null,
    result: null,
    note: null,
    createdByName: host.me.displayName,
    createdAt: new Date().toISOString(),
    ...extra,
  });
  stored.view.version += 1;
}

/** 멀티파트의 파일을 확인해 담는다. 형식이 다르면 415, 빈 파일이면 400, 너무 많으면 400 */
function storeFiles(
  state: LegalRequestState,
  stored: StoredRequest,
  uploads: { kind: FileKind; name: string; data: Buffer }[],
  host: LegalRequestHost,
) {
  if (stored.files.length + uploads.length > MAX_FILES) {
    throw fieldError('files', `서류는 요청 하나에 ${MAX_FILES}개까지 올릴 수 있습니다.`);
  }
  const checked = uploads.map((upload) => {
    if (upload.data.length === 0) throw fieldError('files', '빈 파일은 업로드할 수 없습니다.');
    const type = detectType(upload.data);
    if (type === null) {
      throw new Problem(415, 'unsupported', 'PDF, JPEG, PNG 파일만 업로드할 수 있습니다.');
    }
    return { ...upload, type };
  });
  for (const upload of checked) {
    stored.files.push({
      id: state.nextFileId++,
      kind: upload.kind,
      name: upload.name,
      contentType: upload.type,
      size: upload.data.length,
      createdByName: host.me.displayName,
      createdAt: new Date().toISOString(),
      data: upload.data,
    });
  }
}

function formFile(form: FakeForm | null, name: string) {
  const file = form?.files.get(name);
  return file === undefined ? [] : [file];
}

function create(
  state: LegalRequestState,
  host: LegalRequestHost,
  body: Record<string, unknown>,
  uploads: { kind: FileKind; name: string; data: Buffer }[],
): Api['LegalRequestCreated'] {
  const request = body as Partial<Api['LegalRequestCreate']>;
  const basis = BASES.find((each) => each.basis === request.basis);
  if (basis === undefined) throw fieldError('basis', '근거를 골라 주세요.');
  const measure = basis.measures.find((each) => each.measure === request.measure);
  if (measure === undefined)
    throw fieldError('measure', '이 근거에서 고를 수 없는 요청 내용입니다.');
  if (measure.authorNotice === 'CHOOSE' && typeof request.notifyAuthor !== 'boolean') {
    throw fieldError(
      'notifyAuthor',
      '게시자에게 알릴지 알리지 않을지 선택해 주세요. 법이 정하지 않아 담당자가 정합니다.',
    );
  }
  const takedown = basis.basis === 'COPYRIGHT_TAKEDOWN';
  const intakeNo = state.nextIntakeNo++;
  const created = groupByAuthor(request.targets ?? [], takedown).map((targets) =>
    register(state, host, { request, intakeNo, targets, measure, takedown, uploads }),
  );
  return { intakeNo, requests: created.map((stored) => view(state, stored)) };
}

function register(
  state: LegalRequestState,
  host: LegalRequestHost,
  {
    request,
    intakeNo,
    targets,
    measure,
    takedown,
    uploads,
  }: {
    request: Partial<Api['LegalRequestCreate']>;
    intakeNo: number;
    targets: TargetRef[];
    measure: Api['MeasureView'];
    takedown: boolean;
    uploads: { kind: FileKind; name: string; data: Buffer }[];
  },
): StoredRequest {
  const suspension = measure.measure === 'SUSPEND_ACCOUNT';
  const now = new Date().toISOString();
  const stored: StoredRequest = {
    view: {
      id: state.nextId++,
      intakeNo,
      basis: request.basis ?? 'COPYRIGHT_TAKEDOWN',
      measure: measure.measure,
      // 권리주장자와 후보자의 이름은 암호화한 연락처에만 둔다
      requester: takedown || request.basis === 'CANDIDATE' ? '-' : (request.requester ?? ''),
      receivedOn: request.receivedOn ?? today(),
      dueOn: request.dueOn ?? null,
      documentNo: request.documentNo ?? null,
      detail: request.detail ?? null,
      work: request.work ?? null,
      comply: null,
      complyReason: null,
      notifyAuthor: measure.authorNotice === 'CHOOSE' ? (request.notifyAuthor ?? null) : null,
      notifyReason: request.notifyReason ?? null,
      opinion: request.opinion ?? null,
      status: 'OPEN',
      stage: takedown ? 'NOTICE_PENDING' : suspension ? 'SUSPENSION_PENDING' : null,
      stageOn: null,
      blocked: measure.blocks,
      claimant: takedown,
      resumeRequester: false,
      candidate: request.basis === 'CANDIDATE',
      closedAt: null,
      resultReportedOn: null,
      createdAt: now,
      createdByName: host.me.displayName,
      deadlines: takedown
        ? [
            {
              kind: 'TAKEDOWN_NOTICE',
              recommended: plusDays(TAKEDOWN_NOTICE_DAYS),
              statutory: plusDays(TAKEDOWN_NOTICE_DAYS),
              done: false,
              immediate: false,
            },
          ]
        : [],
      targets: targets.map((target) => ({
        id: state.nextTargetId++,
        targetType: target.targetType,
        targetId: target.targetId,
        location:
          target.targetType === 'member-post' ? `/member-posts/${String(target.targetId)}` : null,
        memberAuthor: target.targetType === 'member-post',
        reportId: null,
        reportStatus: measure.blocks ? 'BLOCKED' : null,
        // 견본은 막은 글의 제목을 보이도록 설정한 사이트다. 댓글에는 제목이 없다
        title:
          target.targetType === 'member-post' ? `견본 회원 글 ${String(target.targetId)}` : null,
        titleHidden: null,
      })),
      siblings: [],
      events: [],
      // 가린 글이 남아 있으면 끝낼 수 없다: 철회나 단계의 기록으로 푼다
      objectionResults: [],
      actions: takedown
        ? ['NOTE', 'WITHDRAWN', 'CLAIMANT_NOTIFIED', 'COPY_SENT', 'NOTICE_DONE']
        : suspension
          ? ['NOTE', 'NOT_SUSPENDED']
          : measure.blocks
            ? ['NOTE', 'WITHDRAWN', 'REMOVE']
            : ['NOTE', 'CLOSE'],
      files: [],
      splittable: false,
      retentionHoldReason: null,
      retentionHoldReviewOn: null,
      version: 0,
    },
    files: [],
  };
  storeFiles(state, stored, uploads, host);
  if (takedown) {
    // 등록하면 권리주장자와 게시자에게 중단 통보 메일이 저절로 간다. 요청서를 올렸으면 게시자의 메일에 사본이 붙는다
    if ((request.claimant?.email ?? '') !== '') {
      addEvent(state, stored, 'CLAIMANT_NOTIFIED', host, { channel: 'MAIL', result: 'stopped' });
    }
    addEvent(state, stored, 'AUTHOR_NOTIFIED', host, {
      channel: 'MAIL',
      // 게시자마다 나눈 요청이라 받는 사람은 하나다(같은 사람의 여러 글이면 한 번만 보낸다)
      result: '1',
    });
    if (stored.files.some((file) => file.kind === 'REQUEST')) {
      addEvent(state, stored, 'COPY_SENT', host, { channel: 'MAIL', result: 'request' });
    }
  }
  stored.view.version = 0;
  state.requests.push(stored);
  return stored;
}

/** 글 일부를 새 요청으로 옮긴다: 처리 기록과 서류는 그대로 따라간다. 양쪽에 나눈 사실을 적는다 */
function splitOff(
  state: LegalRequestState,
  stored: StoredRequest,
  moved: readonly number[],
  host: LegalRequestHost,
) {
  const created: StoredRequest = {
    view: {
      ...stored.view,
      id: state.nextId++,
      targets: stored.view.targets.filter((target) => moved.includes(target.id)),
      events: stored.view.events.map((event) => ({ ...event, id: state.nextEventId++ })),
      deadlines: stored.view.deadlines.map((deadline) => ({ ...deadline })),
      actions: [...stored.view.actions],
    },
    files: stored.files.map((file) => ({ ...file, id: state.nextFileId++ })),
  };
  stored.view.targets = stored.view.targets.filter((target) => !moved.includes(target.id));
  state.requests.push(created);
  addEvent(state, stored, 'SPLIT', host, { result: String(created.view.id) });
  addEvent(state, created, 'SPLIT', host, { result: String(stored.view.id) });
}

/** 이 요청의 글 번호만 고른다. 없으면 빈 목록 */
function chosenTargets(stored: StoredRequest, value: unknown): number[] {
  const known = stored.view.targets.map((target) => target.id);
  return Array.isArray(value) ? known.filter((id) => value.includes(id)) : [];
}

function findRequest(state: LegalRequestState, id: string): StoredRequest {
  const stored = state.requests.find((each) => each.view.id === Number(id));
  if (stored === undefined) throw notFound();
  return stored;
}

function sameVersion(stored: StoredRequest, version: unknown) {
  if (version !== stored.view.version) throw conflict(STALE_VERSION);
}

function csvLine(cells: string[]): string {
  return cells.map((cell) => `"${cell.replaceAll('"', '""')}"`).join(',');
}

/** 기관 요청의 관리자 API를 처리한다. 맡지 않는 주소면 null. 로그인과 CSRF 검사는 부르는 쪽이 먼저 한다 */
export function routeLegalRequests(
  state: LegalRequestState,
  host: LegalRequestHost,
  request: LegalRequestRequest,
): Reply | null {
  const { method, path, url, body, form } = request;
  const need = (action: string) => {
    if (!host.can(MENU, action)) throw forbidden('이 작업을 할 권한이 없습니다.');
  };
  if (path === '/api/admin/reports/registration' && method === 'GET') {
    need('VIEW');
    return {
      status: 200,
      body: {
        termsInForce: true,
        maxMeasureDays: 30,
        alertOnReceiptTypes: [],
        alertRecipients: true,
      },
    };
  }
  // 조치에 대한 게시자의 의견을 받는 방법(최고관리자)
  if (path === '/api/admin/report-objection-settings') {
    if (method === 'GET') return { status: 200, body: state.objection };
    if (method !== 'PUT') return null;
    if (body['version'] !== state.objection.version) throw conflict(STALE_VERSION);
    const form = body['channel'] === 'FORM';
    const days = body['removalDays'];
    if (form && (typeof days !== 'number' || days < 1 || days > state.objection.maxDays)) {
      throw fieldError('removalDays', '1에서 180 사이의 날수를 입력해 주세요.');
    }
    state.objection = {
      ...state.objection,
      channel: form ? 'FORM' : 'CONTACT',
      removalDays: typeof days === 'number' ? days : state.objection.removalDays,
      version: `${state.objection.version}+`,
    };
    return { status: 200, body: state.objection };
  }
  if (path === '/api/admin/reports/target-types' && method === 'GET') {
    need('VIEW');
    return { status: 200, body: ['member-post', 'comment'] };
  }
  // 처리를 마친 신고 기록의 보관 햇수(사이트 구성의 값). 견본은 사전조치의무사업자가 아니라 불법촬영물등 신고도 같은 값이다
  if (path === '/api/admin/reports/retention' && method === 'GET') {
    need('VIEW');
    return { status: 200, body: { years: 3, illegalFilmingYears: 3 } };
  }
  // 대신 등록하는 요청의 대상 글 찾기: 회원 글 12개, 댓글 12개의 견본
  const targetMatch = /^\/api\/admin\/reports\/targets\/([a-z0-9-]+)$/.exec(path);
  if (targetMatch !== null && method === 'GET') {
    need('UPDATE');
    const type = targetMatch[1] ?? '';
    if (type !== 'member-post' && type !== 'comment') throw notFound();
    const q = (url.searchParams.get('q') ?? '').trim();
    // 응답의 모양은 생성된 API 타입에 묶는다: 서버의 응답과 어긋나면 타입 검사가 잡는다
    // 결과가 여러 페이지에 걸치도록 60건을 둔다
    const candidates = Array.from({ length: 60 }, (_, index): Api['ReportTargetCandidateView'] => {
      const id = 60 - index;
      const date = new Date(Date.UTC(2026, 9, 1 + id)).toISOString().slice(0, 10);
      return type === 'member-post'
        ? {
            type,
            id,
            label: `견본 회원 글 ${String(id)}`,
            author: `회원${String(id)}`,
            date,
            status: id % 10 === 0 ? '비공개' : '공개',
            detail: null,
            publicPath: `/community/${String(id)}`,
          }
        : {
            type,
            id,
            label: `견본 댓글 ${String(id)}`,
            author: `손님${String(id)}`,
            date,
            status: '공개',
            detail: null,
            publicPath: null,
          };
    });
    return {
      status: 200,
      body: paged(
        candidates.filter(
          (candidate) =>
            candidate.label.includes(q) ||
            (candidate.author ?? '').includes(q) ||
            String(candidate.id) === q,
        ),
        url,
      ),
    };
  }
  if (path !== BASE && !path.startsWith(`${BASE}/`)) return null;

  // 끝난 요청의 연락처·서류와 처리 경과의 보관 기간(설정 파일 값, 보기만). 근거 목록은 서버 문구의 줄과 같다
  if (path === `${BASE}/retention` && method === 'GET') {
    need('VIEW');
    return {
      status: 200,
      body: { recordsYears: 3, documentsMonths: 6, basis: RETENTION_BASIS },
    };
  }
  if (path === `${BASE}/bases` && method === 'GET') {
    need('VIEW');
    return { status: 200, body: BASES };
  }
  if (path === BASE && method === 'GET') {
    need('VIEW');
    const status = url.searchParams.get('status');
    const items = state.requests
      .filter((each) => status === null || status === '' || each.view.status === status)
      .map((each) => ({ ...view(state, each), siblings: [] }))
      .reverse();
    return { status: 200, body: paged(items, url) };
  }
  if (path === BASE && method === 'POST') {
    need('UPDATE');
    return { status: 201, body: create(state, host, body, []) };
  }
  if (path === `${BASE}/with-files` && method === 'POST') {
    need('UPDATE');
    const part = form?.files.get('request');
    const json = part === undefined ? form?.fields.get('request') : part.data.toString('utf8');
    const parsed = JSON.parse(json ?? '{}') as Record<string, unknown>;
    const uploads = [
      ...formFile(form, 'requestDocuments').map((file) => ({ ...file, kind: 'REQUEST' as const })),
      ...formFile(form, 'attachments').map((file) => ({ ...file, kind: 'ATTACHMENT' as const })),
    ];
    return { status: 201, body: create(state, host, parsed, uploads) };
  }
  if (path === `${BASE}/export` && method === 'GET') {
    need('EXPORT');
    host.requireReauth();
    if ((url.searchParams.get('reason') ?? '').trim() === '') {
      throw fieldError('reason', '사유를 입력해 주세요.');
    }
    const from = url.searchParams.get('from') ?? '';
    const to = url.searchParams.get('to') ?? '';
    const lines = [
      csvLine(['요청 번호', '접수 번호', '근거', '요청 내용', '받은 날', '상태']),
      ...state.requests
        .filter((each) => each.view.receivedOn >= from && each.view.receivedOn <= to)
        .map((each) =>
          csvLine([
            String(each.view.id),
            String(each.view.intakeNo),
            each.view.basis,
            each.view.measure,
            each.view.receivedOn,
            each.view.status,
          ]),
        ),
    ];
    const name = `legal-requests-${from}-${to}.csv`;
    return {
      status: 200,
      raw: { contentType: 'text/csv; charset=utf-8', data: `\uFEFF${lines.join('\r\n')}\r\n` },
      headers: { 'Content-Disposition': `attachment; filename="${name}"` },
    };
  }

  const fileMatch = /^\/api\/admin\/legal-requests\/(\d+)\/files\/(\d+)$/.exec(path);
  if (fileMatch !== null && method === 'GET') {
    need('VIEW');
    const stored = findRequest(state, fileMatch[1] ?? '');
    host.requireReauth();
    const file = stored.files.find((each) => each.id === Number(fileMatch[2]));
    if (file === undefined) throw notFound();
    return {
      status: 200,
      body: {
        requestId: stored.view.id,
        id: file.id,
        name: file.name,
        contentType: file.contentType,
        content: file.data.toString('base64'),
      } satisfies Api['FileContent'],
    };
  }
  const match = /^\/api\/admin\/legal-requests\/(\d+)(\/[a-z-]+)?$/.exec(path);
  if (match === null) throw notFound();
  const stored = findRequest(state, match[1] ?? '');
  const action = match[2] ?? '';
  if (action === '' && method === 'GET') {
    need('VIEW');
    return { status: 200, body: view(state, stored) };
  }
  need('UPDATE');
  if (action === '/files' && method === 'POST') {
    if (stored.view.status === 'CLOSED') {
      throw conflict('끝난 요청에는 서류를 추가할 수 없습니다.');
    }
    const kind = (url.searchParams.get('kind') ?? 'ATTACHMENT') as FileKind;
    storeFiles(
      state,
      stored,
      formFile(form, 'files').map((file) => ({ ...file, kind })),
      host,
    );
    stored.view.version += 1;
    return { status: 200, body: view(state, stored) };
  }
  if (action === '/copies' && method === 'POST') {
    sameVersion(stored, body['version']);
    const kind = body['kind'] as FileKind;
    if (!stored.files.some((file) => file.kind === kind)) {
      throw conflict('보낼 서류가 없습니다. 먼저 서류를 업로드해 주세요.');
    }
    addEvent(state, stored, 'COPY_SENT', host, {
      channel: 'MAIL',
      result: kind === 'REQUEST' ? 'request' : 'resume',
    });
    return { status: 200, body: view(state, stored) };
  }
  if (action === '/retention-hold' && method === 'POST') {
    sameVersion(stored, body['version']);
    const reason = typeof body['reason'] === 'string' ? body['reason'].trim() : '';
    const reviewOn = typeof body['reviewOn'] === 'string' ? body['reviewOn'] : '';
    if (reason === '') {
      throw fieldError('reason', '법적 보류 사유(진행 중인 분쟁·소송)를 입력해 주세요.');
    }
    const limit = new Date();
    limit.setFullYear(limit.getFullYear() + 1);
    if (reviewOn <= today() || reviewOn > limit.toISOString().slice(0, 10)) {
      throw fieldError('reviewOn', '다시 확인할 날은 내일부터 1년 안이어야 합니다.');
    }
    stored.view.retentionHoldReason = reason;
    stored.view.retentionHoldReviewOn = reviewOn;
    addEvent(state, stored, 'RETENTION_HELD', host, { note: reason });
    return { status: 200, body: view(state, stored) };
  }
  if (action === '/retention-hold' && method === 'DELETE') {
    sameVersion(stored, Number(url.searchParams.get('version')));
    stored.view.retentionHoldReason = null;
    stored.view.retentionHoldReviewOn = null;
    addEvent(state, stored, 'RETENTION_RELEASED', host);
    return { status: 200, body: view(state, stored) };
  }
  if (action === '/split' && method === 'POST') {
    sameVersion(stored, body['version']);
    const moved = chosenTargets(stored, body['targetIds']);
    if (moved.length === 0 || moved.length === stored.view.targets.length) {
      throw fieldError(
        'targetIds',
        '이동할 글을 하나 이상 선택하고, 이 요청에 글을 하나 이상 남겨 주세요.',
      );
    }
    splitOff(state, stored, moved, host);
    return { status: 200, body: view(state, stored) };
  }
  if (action === '/suspension' && method === 'POST') {
    sameVersion(stored, body['version']);
    if (stored.view.stage !== 'SUSPENSION_PENDING') {
      throw conflict('지금 단계에서 할 수 없는 일입니다. 화면을 새로 고쳐 다시 확인해 주세요.');
    }
    const from = plusDays(8);
    const until = plusDays(8 + Number(body['days']));
    stored.view.stage = null;
    stored.view.actions = ['NOTE', 'WITHDRAWN'];
    addEvent(state, stored, 'SUSPENSION_SCHEDULED', host, {
      channel: 'MAIL',
      result: `${from}~${until}`,
    });
    return { status: 200, body: view(state, stored) };
  }
  if (action === '/actions' && method === 'POST') {
    sameVersion(stored, body['version']);
    const kind = body['action'];
    if (kind === 'CLOSE' && !stored.view.actions.includes('CLOSE')) {
      throw conflict('가린 글이 남아 있어 끝낼 수 없습니다. 철회나 삭제를 적어 주세요.');
    }
    if (kind === 'WITHDRAWN' && stored.view.actions.includes('WITHDRAWN')) {
      for (const target of stored.view.targets) {
        if (target.reportStatus === 'BLOCKED') target.reportStatus = 'RESTORED';
      }
      stored.view.blocked = false;
      stored.view.status = 'CLOSED';
      stored.view.closedAt = new Date().toISOString();
      stored.view.stage = null;
      stored.view.stageOn = null;
      stored.view.actions = [];
      addEvent(state, stored, 'WITHDRAWN', host);
      // 가린 것을 이메일로 알린 게시자에게만 다시 공개한 것을 알린다
      if (stored.view.events.some((event) => event.kind === 'AUTHOR_NOTIFIED')) {
        addEvent(state, stored, 'AUTHOR_REOPEN_NOTIFIED', host, { channel: 'MAIL', result: '1' });
      }
    } else if (kind === 'REMOVE' && stored.view.actions.includes('REMOVE')) {
      for (const target of stored.view.targets) target.reportStatus = 'REMOVED';
      stored.view.blocked = false;
      stored.view.status = 'CLOSED';
      stored.view.closedAt = new Date().toISOString();
      stored.view.actions = [];
      addEvent(state, stored, 'REMOVED', host);
    } else if (kind === 'NOTICE_DONE' && stored.view.actions.includes('NOTICE_DONE')) {
      stored.view.stage = 'RESUME_WINDOW';
      stored.view.stageOn = plusDays(RESUME_REQUEST_DAYS);
      stored.view.actions = ['NOTE', 'WITHDRAWN', 'RESUME_REQUESTED'];
      for (const deadline of stored.view.deadlines) deadline.done = true;
      addEvent(state, stored, 'NOTICE_DONE', host, {
        occurredOn: typeof body['on'] === 'string' ? body['on'] : today(),
      });
    } else if (kind === 'CLAIMANT_NOTIFIED' && stored.view.actions.includes('CLAIMANT_NOTIFIED')) {
      const channel = typeof body['channel'] === 'string' ? body['channel'] : null;
      addEvent(state, stored, 'CLAIMANT_NOTIFIED', host, { channel });
      if (body['alsoSiblings'] === true) {
        for (const each of state.requests) {
          if (
            each !== stored &&
            each.view.intakeNo === stored.view.intakeNo &&
            each.view.stage === 'NOTICE_PENDING'
          ) {
            addEvent(state, each, 'CLAIMANT_NOTIFIED', host, { channel });
          }
        }
      }
    } else if (kind === 'RESUME_REQUESTED' && stored.view.actions.includes('RESUME_REQUESTED')) {
      if (stored.view.targets.length > 1) {
        const requested = chosenTargets(stored, body['targetIds']);
        if (requested.length === 0) {
          throw fieldError('targetIds', '재개를 요구한 글을 선택해 주세요.');
        }
        const rest = stored.view.targets
          .map((target) => target.id)
          .filter((id) => !requested.includes(id));
        if (rest.length > 0) splitOff(state, stored, rest, host);
      }
      stored.view.stage = 'RESUME_DECISION';
      stored.view.stageOn = plusDays(3);
      stored.view.resumeRequester = true;
      stored.view.deadlines.push(...resumeDates(body['on']));
      stored.view.actions = ['NOTE', 'WITHDRAWN', 'RESUME_DECISION'];
      addEvent(state, stored, 'RESUME_REQUESTED', host);
    } else if (kind === 'RESUME_DECISION' && stored.view.actions.includes('RESUME_DECISION')) {
      if (body['accept'] === true) {
        const resumeOn = typeof body['resumeOn'] === 'string' ? body['resumeOn'] : plusDays(7);
        stored.view.stage = 'RESUME_SCHEDULED';
        stored.view.stageOn = resumeOn;
        stored.view.actions = ['NOTE', 'WITHDRAWN', 'CLAIMANT_NOTIFIED', 'COPY_SENT'];
        addEvent(state, stored, 'RESUME_ACCEPTED', host, { result: resumeOn });
      } else {
        // 재개 요청 기간이 남아 있으면 그 기간으로 돌아간다(가짜는 늘 남아 있다)
        stored.view.stage = 'RESUME_WINDOW';
        stored.view.stageOn = plusDays(RESUME_REQUEST_DAYS);
        stored.view.actions = ['NOTE', 'WITHDRAWN', 'RESUME_REQUESTED'];
        addEvent(state, stored, 'RESUME_REJECTED', host, {
          channel: body['notifyRejection'] === true ? 'notify' : 'no-notify',
        });
      }
    } else if (kind === 'CLOSE') {
      stored.view.status = 'CLOSED';
      stored.view.closedAt = new Date().toISOString();
      stored.view.actions = [];
      addEvent(state, stored, 'CLOSED', host);
    } else if (kind === 'NOTE') {
      addEvent(state, stored, 'NOTE', host, {
        note: typeof body['note'] === 'string' ? body['note'] : null,
      });
    } else {
      throw conflict('지금 단계에서 할 수 없는 일입니다. 화면을 새로 고쳐 다시 확인해 주세요.');
    }
    return { status: 200, body: view(state, stored) };
  }
  throw notFound();
}
