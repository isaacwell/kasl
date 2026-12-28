import type { ContentRequest } from './fake-content.ts';
import type { RetentionHoldCandidateView } from '../src/api/types.ts';
import { Problem, type Reply, fieldError, forbidden, notFound, paged } from './fake-http.ts';

/**
 * 가짜 법적 보류 API (`/api/admin/retention-holds`). 최고관리자 전용이고 조회까지 재인증이 필요하다.
 * 처음 상태: 영장 근거의 보류 하나(비밀유지 요청 없음, 본인 통지를 보낼 수 있음)와 열람 요구에 답변할 때 넣는 안내 문구(정하지 않음).
 * 등록은 받은 값을 그대로 쌓는다(서버의 검사는 백엔드 테스트가 본다). 화면의 흐름과 접근성을 보는 데만 쓴다.
 * 보류 사본: 처음 보류에는 회원 정보와, 그 회원이 쓴 댓글(불법촬영물 등 신고로 열람 제한, 그림 한 장)의 사본이 있다.
 * 근거가 "기타"가 아닌 새 보류는 대상 하나의 사본을 뜨고, 해제하면 그 보류의 사본을 지운다.
 */

const DAY = 24 * 60 * 60 * 1000;
const DEFAULT_TEXT =
  '관련 법률이 공개를 금지하거나 제한하는 정보(수사기관 요청 관련 포함)는 존재 여부를 포함하여 이 응답에 포함되지 않을 수 있습니다. 이에 이의가 있으면 개인정보 보호책임자에게 이의를 제기하실 수 있습니다.';
const BASIS_LABELS: Record<string, string> = {
  COURT_ORDER: '영장·법원 명령',
  STATUTORY: '법령상 보존 의무',
  OTHER: '기타',
};
const TYPES = [
  { type: 'comment', label: '댓글', memberScope: false },
  { type: 'form-submission', label: '폼 제출(문의)', memberScope: false },
  { type: 'member', label: '회원', memberScope: true },
];
/** 정보주체 종류의 기록인 보류 대상: 넘긴 자료의 대상 정보주체에 저절로 들어간다 */
const SUBJECT_TYPES = new Set(['member', 'form-submission', 'comment']);
/** 대상 찾기가 찾는 지어낸 대상. 종류마다 최근 것부터 */
const CANDIDATES: Record<string, Omit<RetentionHoldCandidateView, 'type'>[]> = {
  comment: [
    {
      id: 7,
      label: '행사 사진 잘 봤습니다',
      author: '지나가는 사람',
      date: '2026-11-30',
      status: '공개',
      detail: null,
    },
  ],
  'form-submission': [
    {
      id: 31,
      label: 'inquiry',
      author: '김가상',
      date: '2026-12-01',
      status: '접수',
      detail: 'vi***@example.com',
    },
  ],
  member: [
    {
      id: 42,
      label: '박민수',
      author: null,
      date: '2026-10-02',
      status: '활성',
      detail: 'mi***@example.com',
    },
    {
      id: 41,
      label: '최지영',
      author: null,
      date: '2026-10-01',
      status: '활성',
      detail: 'ji***@example.com',
    },
  ],
};

/** 보류에 이어진 열람 요구 (정보주체 요구 기록의 한 행) */
interface AccessRequest {
  id: number;
  requestedOn: string;
  channel: string;
  deadline: string;
  note: unknown;
  answeredOn: unknown;
  closed: boolean;
  editableHere: boolean;
}

type Hold = Record<string, unknown> & {
  id: number;
  version: number;
  provisions: unknown[];
  accessRequests: AccessRequest[];
};

/** 보류 사본 하나. 내용은 열 때만 준다 */
interface Snapshot {
  id: number;
  holdId: number;
  targetType: string;
  targetTypeLabel: string;
  targetId: number;
  via: 'DIRECT' | 'MEMBER';
  memberId: number | null;
  writtenAt: string | null;
  capturedAt: string;
  restricted: boolean;
  fields: { label: string; value: string }[];
  files: { id: number; name: string; contentType: string; content: string }[];
}

/** 1×1 PNG (흐리게 보이는 그림의 자리) */
const PIXEL_PNG =
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=';
/** 빈 ZIP (끝 표지만 있다) */
const EMPTY_ZIP = Buffer.concat([Buffer.from([0x50, 0x4b, 0x05, 0x06]), Buffer.alloc(18)]);
/** 테스트용 SHA-256 자리 (가짜 API는 계산하지 않는다) */
const FAKE_SHA = 'ab'.repeat(32);

const fileSize = (content: string) => Buffer.from(content, 'base64').length;

export interface RetentionState {
  holds: Hold[];
  nextId: number;
  snapshots: Snapshot[];
  nextSnapshotId: number;
  accessResponse: { choice: string; text: string };
}

/** 한국 날짜 (`YYYY-MM-DD`) */
function kstDate(at: number): string {
  return new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date(at));
}

const none = () => ({
  scope: null,
  accessHandling: null,
  noticePlan: null,
  releaseContactRequested: false,
  disclosure: null,
  consentNotice: null,
  choiceReason: null,
});

function hold(id: number, now: number, fields: Record<string, unknown>): Hold {
  const basis = typeof fields['basis'] === 'string' ? fields['basis'] : 'OTHER';
  return {
    id,
    targetType: 'member',
    targetTypeLabel: '회원',
    targetId: 41,
    periodFrom: null,
    periodTo: null,
    basis,
    basisLabel: BASIS_LABELS[basis] ?? basis,
    reason: '보전',
    reference: null,
    expiresOn: kstDate(now + 60 * DAY),
    active: true,
    extendable: true,
    createdByName: '김관리',
    createdAt: new Date(now).toISOString(),
    extendedAt: null,
    releasedAt: null,
    releasedByName: null,
    version: 0,
    reasonType: null,
    legalBasis: null,
    issuedOn: null,
    secrecy: null,
    consentItems: [],
    noticeAnswer: null,
    noticePermitted: false,
    noticeRecord: null,
    noticeSentAt: null,
    noticeSentByName: null,
    noticeMissing: false,
    noticeSendable: false,
    accessRequests: [],
    noticeExpectedAfterEnd: false,
    logFrom: null,
    logTo: null,
    logIp: null,
    investigation: none(),
    provisions: [],
    agencyNotifiedOn: null,
    agencyNoticeNote: null,
    ...fields,
  };
}

export function createRetention(now: number = Date.now()): RetentionState {
  return {
    holds: [
      hold(1, now, {
        basis: 'COURT_ORDER',
        basisLabel: BASIS_LABELS['COURT_ORDER'],
        reason: '압수·수색 영장에 따른 보전',
        reference: '시험-2026-0301',
        secrecy: false,
        noticePermitted: true,
        noticeSendable: true,
        noticeExpectedAfterEnd: true,
        investigation: {
          ...none(),
          scope: '2026년 10월에 쓴 글과 접속 기록',
          accessHandling: '평소대로 처리',
          noticePlan: '기소 뒤',
          releaseContactRequested: true,
        },
      }),
    ],
    nextId: 2,
    snapshots: [
      {
        id: 1,
        holdId: 1,
        targetType: 'member',
        targetTypeLabel: '회원',
        targetId: 41,
        via: 'DIRECT',
        memberId: 41,
        writtenAt: null,
        capturedAt: new Date(now).toISOString(),
        restricted: false,
        fields: [
          { label: '이름', value: '최지영' },
          { label: '이메일', value: 'jiyoung@example.com' },
        ],
        files: [],
      },
      {
        id: 2,
        holdId: 1,
        targetType: 'comment',
        targetTypeLabel: '댓글',
        targetId: 7,
        via: 'MEMBER',
        memberId: 41,
        writtenAt: new Date(now - 20 * DAY).toISOString(),
        capturedAt: new Date(now).toISOString(),
        restricted: true,
        fields: [{ label: '내용', value: '행사 사진 잘 봤습니다' }],
        files: [{ id: 5, name: 'photo.png', contentType: 'image/png', content: PIXEL_PNG }],
      },
    ],
    nextSnapshotId: 3,
    accessResponse: { choice: 'UNDECIDED', text: DEFAULT_TEXT },
  };
}

export interface RetentionHost {
  superAdmin: boolean;
  requireReauth: () => void;
}

const BASE = '/api/admin/retention-holds';

function snapshotView(snapshot: Snapshot) {
  return {
    id: snapshot.id,
    targetType: snapshot.targetType,
    targetTypeLabel: snapshot.targetTypeLabel,
    targetId: snapshot.targetId,
    via: snapshot.via,
    memberId: snapshot.memberId,
    writtenAt: snapshot.writtenAt,
    capturedAt: snapshot.capturedAt,
    fieldCount: snapshot.fields.length,
    fileCount: snapshot.files.length,
    fileBytes: snapshot.files.reduce((sum, file) => sum + fileSize(file.content), 0),
    restricted: snapshot.restricted,
  };
}

/** 열람 제한 사본은 사유가 있어야 열린다 */
function checkReason(snapshot: Snapshot, url: URL): void {
  if (snapshot.restricted && (url.searchParams.get('reason') ?? '').trim() === '') {
    throw fieldError('reason', '열람을 제한한 사본은 여는 사유를 입력해야 합니다.');
  }
}

function accessResponseView(state: RetentionState) {
  return {
    choice: state.accessResponse.choice,
    text: state.accessResponse.text,
    defaultText: DEFAULT_TEXT,
    customized: state.accessResponse.text !== DEFAULT_TEXT,
  };
}

export function routeRetention(
  state: RetentionState,
  host: RetentionHost,
  request: ContentRequest,
): Reply | null {
  const { method, path, body, url } = request;
  if (!path.startsWith(BASE)) return null;
  if (!host.superAdmin) throw forbidden('최고관리자만 할 수 있습니다.');
  const key = `${method} ${path.slice(BASE.length)}`;
  // 열람 요구에 답변할 때 넣는 안내 문구는 읽기에 재인증이 없고 저장에만 있다
  if (key !== 'GET /access-response-notice') host.requireReauth();
  const now = Date.now();
  if (key === 'GET /types') return { status: 200, body: TYPES };
  const targets = /^GET \/targets\/([^/]+?)(?:\/(\d+))?$/.exec(key);
  if (targets !== null) {
    const type = decodeURIComponent(targets[1] ?? '');
    if (targets[2] !== undefined) {
      const one = (CANDIDATES[type] ?? []).find((each) => String(each.id) === targets[2]);
      if (one === undefined) throw notFound();
      return { status: 200, body: { type, ...one } };
    }
    const query = (url.searchParams.get('q') ?? '').trim().toLowerCase();
    if (query === '') {
      throw fieldError('q', '검색어를 입력해 주세요.');
    }
    const found = (CANDIDATES[type] ?? []).filter(
      (each) =>
        String(each.id) === query ||
        each.label.toLowerCase().includes(query) ||
        (each.author ?? '').toLowerCase().includes(query) ||
        (each.detail ?? '').toLowerCase().includes(query),
    );
    return {
      status: 200,
      body: paged(
        found.map((each) => ({ type, ...each })),
        url,
      ),
    };
  }
  if (key === 'GET ') {
    const includeEnded = url.searchParams.get('includeEnded') === 'true';
    return {
      status: 200,
      body: paged(
        state.holds.filter((each) => includeEnded || each['active'] === true),
        url,
      ),
    };
  }
  if (key === 'GET /profile') {
    return {
      status: 200,
      body: {
        operatorKind: 'NON_PROFIT',
        preservationRequestWarning: true,
        otherDefaultExpiresOn: kstDate(now + 90 * DAY),
        maxExpiresOn: kstDate(now + 365 * DAY),
      },
    };
  }
  if (key === 'GET /access-response-notice') {
    return { status: 200, body: accessResponseView(state) };
  }
  if (key === 'PUT /access-response-notice') {
    const text =
      typeof body['text'] === 'string' && body['text'] !== '' ? body['text'] : DEFAULT_TEXT;
    state.accessResponse = { choice: String(body['choice']), text };
    return { status: 200, body: accessResponseView(state) };
  }
  if (key === 'POST ') {
    const type = TYPES.find((each) => each.type === body['targetType']);
    if (type === undefined)
      throw fieldError('targetType', '법적 보류를 설정할 수 없는 종류입니다.');
    const id = state.nextId;
    state.nextId += 1;
    const created = hold(id, now, {
      ...body,
      // 본인에게 알리기로 정함: 비밀유지 요청 없음, 또는 "보류 중에만 숨김"·"알림"
      noticeExpectedAfterEnd:
        body['secrecy'] === false ||
        body['disclosure'] === 'HIDE_WHILE_HELD' ||
        body['disclosure'] === 'NOTIFY',
      targetTypeLabel: type.label,
      investigation: {
        ...none(),
        scope: body['scope'] ?? null,
        accessHandling: body['accessHandling'] ?? null,
        noticePlan: body['noticePlan'] ?? null,
        releaseContactRequested: body['releaseContactRequested'] === true,
        disclosure: body['disclosure'] ?? null,
        consentNotice: body['consentNotice'] ?? null,
        choiceReason: body['choiceReason'] ?? null,
      },
    });
    state.holds.push(created);
    if (created['basis'] !== 'OTHER') {
      state.snapshots.push({
        id: state.nextSnapshotId,
        holdId: id,
        targetType: type.type,
        targetTypeLabel: type.label,
        targetId: Number(body['targetId']),
        via: 'DIRECT',
        memberId: type.type === 'member' ? Number(body['targetId']) : null,
        writtenAt: null,
        capturedAt: new Date(now).toISOString(),
        restricted: false,
        fields: [{ label: '내용', value: '등록할 때의 내용' }],
        files: [],
      });
      state.nextSnapshotId += 1;
    }
    return { status: 201, body: created };
  }
  if (key === 'POST /preview') {
    // 등록하면 뜰 사본의 건수. "기타"는 사본을 뜨지 않는다
    const type = TYPES.find((each) => each.type === body['targetType']);
    if (type === undefined)
      throw fieldError('targetType', '법적 보류를 설정할 수 없는 종류입니다.');
    if (body['basis'] === 'OTHER') {
      return { status: 200, body: { snapshots: false, counts: [], files: 0, bytes: 0 } };
    }
    const counts = [{ type: type.type, label: type.label, count: 1 }];
    if (type.memberScope) counts.push({ type: 'comment', label: '댓글', count: 1 });
    return {
      status: 200,
      body: {
        snapshots: true,
        counts,
        files: type.memberScope ? 1 : 0,
        bytes: type.memberScope ? fileSize(PIXEL_PNG) : 0,
      },
    };
  }
  const item = /^\/(\d+)(\/.*)?$/.exec(path.slice(BASE.length));
  if (item === null) return null;
  const found = state.holds.find((each) => each.id === Number(item[1]));
  if (found === undefined) throw notFound();
  const action = `${method} ${item[2] ?? ''}`;
  if (action === 'GET ') return { status: 200, body: found };
  if (action === 'GET /notice/preview') {
    return {
      status: 200,
      body: {
        to: 'member-41@example.com',
        subject: '[데모문화재단] 회원님의 정보를 보관하고 있음을 알려 드립니다',
        text: '법령에 따라 회원님의 정보를 일정 기간 보관하고 있습니다.',
      },
    };
  }
  const ofHold = state.snapshots.filter((each) => each.holdId === found.id);
  if (action === 'GET /snapshots') {
    return { status: 200, body: ofHold.map(snapshotView) };
  }
  if (action === 'GET /snapshots/export') {
    if ((url.searchParams.get('reason') ?? '').trim() === '') {
      throw fieldError('reason', '사유를 입력해야 합니다.');
    }
    if (ofHold.length === 0) throw new Problem(400, 'bad-request', '내보낼 사본이 없습니다.');
    return {
      status: 200,
      raw: { contentType: 'application/zip', data: EMPTY_ZIP },
      headers: {
        'Content-Disposition': `attachment; filename="hold-${String(found.id)}-snapshots.zip"`,
      },
    };
  }
  const snapshotPath = /^GET \/snapshots\/(\d+)(?:\/files\/(\d+))?$/.exec(action);
  if (snapshotPath !== null) {
    const snapshot = ofHold.find((each) => each.id === Number(snapshotPath[1]));
    if (snapshot === undefined) throw notFound();
    checkReason(snapshot, url);
    if (snapshotPath[2] === undefined) {
      return {
        status: 200,
        body: {
          snapshot: snapshotView(snapshot),
          fields: snapshot.fields,
          files: snapshot.files.map((file) => ({
            id: file.id,
            name: file.name,
            contentType: file.contentType,
            sizeBytes: fileSize(file.content),
            sha256: FAKE_SHA,
          })),
        },
      };
    }
    const file = snapshot.files.find((each) => each.id === Number(snapshotPath[2]));
    if (file === undefined) throw notFound();
    return {
      status: 200,
      body: {
        targetType: snapshot.targetType,
        targetId: snapshot.targetId,
        id: file.id,
        name: file.name,
        contentType: file.contentType,
        blurFirst: snapshot.restricted,
        content: file.content,
      },
    };
  }
  if (method !== 'POST') return null;
  found.version += 1;
  if (action === 'POST /notice/send') {
    found['noticeSentAt'] = new Date(now).toISOString();
    found['noticeSentByName'] = '김관리';
  } else if (action === 'POST /notice') {
    found['noticeAnswer'] = body['answer'] ?? null;
    found['noticePermitted'] = body['permitted'] === true;
    found['noticeRecord'] = body['record'] ?? null;
    if (found['active'] !== true && found['noticeRecord'] !== null) found['noticeMissing'] = false;
  } else if (action === 'POST /agency-notice') {
    // 보전조치 결과의 통보는 법령상 보존 의무의 보류에만 적는다(형사소송법 제215조의2 ⑤)
    if (found['basis'] !== 'STATUTORY') {
      throw new Problem(
        409,
        'conflict',
        '보전조치 결과의 통보는 근거가 "법령상 보존 의무"인 보류에만 기록합니다.',
      );
    }
    found['agencyNotifiedOn'] = body['agencyNotifiedOn'] ?? null;
    found['agencyNoticeNote'] = body['agencyNote'] ?? null;
  } else if (action === 'POST /access-request') {
    // 가장 최근의 열린 요구를 고치고, 없으면 새 요구를 적는다. 답한 날을 적으면 종결한다. 끝난 보류에는 새 요구를 적지 않는다
    const requestedOn = String(body['requestedOn']);
    const open = found.accessRequests.find((request) => !request.closed);
    if (open === undefined && found['active'] !== true) {
      throw new Problem(409, 'conflict', '끝난 보류에는 새 열람 요구를 적지 않습니다.');
    }
    const answeredOn = body['answeredOn'] ?? null;
    const request: AccessRequest = open ?? {
      id: 100 + found.id * 10 + found.accessRequests.length,
      requestedOn,
      channel: 'UNRECORDED',
      deadline: '',
      note: null,
      answeredOn: null,
      closed: false,
      editableHere: true,
    };
    request.requestedOn = requestedOn;
    request.channel = typeof body['channel'] === 'string' ? body['channel'] : 'UNRECORDED';
    request.deadline = kstDate(Date.parse(`${requestedOn}T00:00:00+09:00`) + 10 * DAY);
    request.note = body['note'] ?? null;
    request.answeredOn = answeredOn;
    request.closed = answeredOn !== null;
    if (open === undefined) found.accessRequests.unshift(request);
  } else if (action === 'POST /provisions') {
    // 대상 정보주체: 보류 대상이 정보주체 종류의 기록이면 "고른 사람"으로 저절로 넣고, 그 밖(글 등)은 구역을 꼭 받는다
    const given = Array.isArray(body['scopes'])
      ? (body['scopes'] as Record<string, unknown>[])
      : [];
    const targetType = String(found['targetType']);
    const subjectType = SUBJECT_TYPES.has(targetType) ? targetType : null;
    if (subjectType === null && given.length === 0) {
      throw fieldError('scopes', '대상 정보주체를 하나 이상 추가해 주세요.');
    }
    const scopes = [
      ...(subjectType === null
        ? []
        : [
            {
              method: 'PICKED',
              subjectType,
              subjectRefs: [`${subjectType}:${String(found['targetId'])}`],
            },
          ]),
      ...given,
    ].map((each, index) => ({
      id: found.provisions.length * 20 + index + 1,
      subjectType: null,
      subjectRefs: [],
      condition: {},
      conditionSummary: null,
      asOf: null,
      description: null,
      sourceLocation: null,
      ...each,
      countAtRecord:
        each['method'] === 'UNLISTED'
          ? (each['approxCount'] ?? null)
          : Array.isArray(each['subjectRefs'])
            ? each['subjectRefs'].length
            : (each['confirmedCount'] ?? 0),
      countNow: Array.isArray(each['subjectRefs'])
        ? each['subjectRefs'].length
        : (each['confirmedCount'] ?? 0),
    }));
    found.provisions.push({
      id: found.provisions.length + 1,
      holdId: found.id,
      status: 'PROVIDED',
      useType: 'THIRD_PARTY',
      recipientOrg: body['recipient'],
      recipientContact: null,
      legalBasisNote: null,
      limitationRequest: null,
      hiddenBasis: null,
      seriesOf: null,
      recipientId: null,
      recipientRevision: null,
      basisJudgement: {},
      ...body,
      // 넘긴 자료의 근거: 호가 없으면 영장, 있으면 제18조 제2항의 호
      basisArticle: typeof body['basisItem'] === 'number' ? 'A18_2' : 'WARRANT',
      scopes,
      createdByName: '김관리',
      createdAt: new Date(now).toISOString(),
    });
    return { status: 201, body: found };
  } else if (action === 'POST /release') {
    found['active'] = false;
    found['extendable'] = false;
    found['releasedAt'] = new Date(now).toISOString();
    found['releasedByName'] = '김관리';
    // 해제하면 따로 보관한 사본을 바로 파기한다
    state.snapshots = state.snapshots.filter((each) => each.holdId !== found.id);
    // 끝난 보류도 알리기로 정했는데 통지 기록이 없으면 "통지 기록 없음"
    found['noticeMissing'] =
      found['noticeExpectedAfterEnd'] === true &&
      found['noticeRecord'] === null &&
      found['noticeSentAt'] === null;
  } else if (action === 'POST /extend') {
    found['expiresOn'] = body['expiresOn'];
  } else {
    found.version -= 1;
    return null;
  }
  return { status: 200, body: found };
}
