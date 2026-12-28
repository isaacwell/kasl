import type { ContentRequest } from './fake-content.ts';
import {
  type Reply,
  Problem,
  conflict,
  fieldError,
  forbidden,
  notFound,
  paged,
} from './fake-http.ts';

/**
 * 가짜 개인정보 노출 점검(`/api/admin/exposure`, 메뉴 `exposure`)과 저장할 때의 경고(422 `exposure-warning`).
 * 화면의 흐름과 접근성을 보는 데만 쓴다. 찾기는 주민등록번호 형식(`YYMMDD-NNNNNNN`) 하나만 흉내 내고, 형식 검증·등급·명단은
 * 백엔드 테스트(`ExposureDetectorTest`, `ExposuresTest`)가 본다.
 * 처음 상태: 공개 중인 행사 안내 하나(확실: 주민등록번호 3건, 전화번호 명단 6건)와 댓글 하나(의심: 계좌번호 1건), 허용 값 하나.
 * 처리 기한(30일)이 지난 숨긴 글이 셋 있다: 관리 화면이 있는 행사 안내, 관리 화면이 없는 회원 글, 작성자가 고쳤지만 찾은 것이 남은 댓글.
 * 기한이 다가온 숨긴 글은 작성자가 고쳐 찾은 것이 없는 댓글 하나다. 처리 중인 신고가 있어 지울 수 없는 회원 글 하나는 기한이 넉넉히 남았다. 휴지통에 있는 행사 안내는 어느 쪽에도 들지 않는다.
 */

const MENU = 'exposure';
const DAY = 24 * 60 * 60 * 1000;
/** 처리 기한(`ExposureService.HIDE_MAX_DAYS`)과 알리기 시작하는 날 수(`ExposureFeature.HIDE_DEADLINE_ALERT_DAYS`) */
const HIDE_MAX_DAYS = 30;
const ALERT_DAYS = 7;
const BASE = '/api/admin/exposure';
/** 처리 중인 신고가 있어 지울 수 없는 이유 (`kasl.exposure.error.delete-locked`) */
const LOCKED =
  '이 글이나 이 글의 댓글에 처리 중인 신고가 있어 삭제할 수 없습니다. 신고를 먼저 처리해 주세요.';
const RESIDENT = /\b\d{6}-[1-8]\d{6}\b/g;

type Grade = 'CERTAIN' | 'SUSPECT';

export interface Finding {
  field: string;
  kind: string;
  grade: Grade;
  count: number;
  list: boolean;
}

interface FakeFinding {
  id: number;
  targetType: string;
  targetId: number;
  label: string | null;
  status: 'OPEN' | 'HIDDEN' | 'AUTHOR_EDITED' | 'DISMISSED';
  origin: 'SCAN' | 'WRITE_CONFIRM';
  findings: Finding[];
  firstFoundAt: string;
  checkedAt: string;
  handledAt: string | null;
  handledByName: string | null;
  note: string | null;
  adminPath: string | null;
  hideable: boolean;
  version: number;
  /** 관리자가 관리 화면에서 고칠 수 있는지 (`ExposureSource.adminEditable`) */
  adminEditable: boolean;
  authorEditedAt: string | null;
  recheck: Finding[] | null;
  /** 대상이 휴지통에 있는지(실제 서버는 콘텐츠 표에서 읽는다) */
  trashed: boolean;
  /** 관리 화면이 없는 종류를 이 목록에서 지우는 길 (`ExposureDeletion.OnFindings`). 관리 화면이 있으면 null */
  deletion: FakeDeletion | null;
}

/** 회원 글처럼 다루는 메뉴가 없는 종류라 최고관리자만 지운다. `locked`는 지울 수 없는 이유다 */
interface FakeDeletion {
  menu: string | null;
  restorable: boolean;
  notice: string;
  locked: string | null;
  purgeCheck: 'FREE' | 'REASON_REQUIRED';
  notifiesAuthor: boolean;
}

interface FakeAllowed {
  id: number;
  /** 화면에 보이는 가린 형태 (`ExposureService.allowDisplay`). 원문은 보내지 않는다 */
  value: string;
  /** 비교할 값(실제 서버는 암호화해 둔다). 화면에는 보내지 않는다 */
  key: string;
  description: string;
  createdAt: string;
}

export interface ExposureState {
  findings: FakeFinding[];
  allowed: FakeAllowed[];
  nextId: number;
  lastFullScanAt: string;
}

export function createExposure(now: number = Date.now()): ExposureState {
  const at = new Date(now - 6 * 60 * 60 * 1000).toISOString();
  /** 숨긴 글 하나. `edited`를 주면 작성자가 고친 글이고, 그 값은 다시 검사해 찾은 것이다 */
  const hidden = (
    id: number,
    targetType: string,
    targetId: number,
    label: string | null,
    adminPath: string | null,
    daysAgo: number,
    {
      trashed = false,
      adminEditable = false,
      edited,
      deletion = null,
    }: {
      trashed?: boolean;
      adminEditable?: boolean;
      edited?: Finding[];
      deletion?: FakeDeletion | null;
    },
  ): FakeFinding => {
    // 남은 날·지난 날이 테스트가 도는 동안 바뀌지 않게 날의 경계에서 한 시간 떼어 둔다
    const hiddenAt = new Date(now - daysAgo * DAY + 60 * 60 * 1000).toISOString();
    return {
      id,
      targetType,
      targetId,
      label,
      status: edited === undefined ? 'HIDDEN' : 'AUTHOR_EDITED',
      origin: 'SCAN',
      findings: [
        { field: 'body', kind: 'RESIDENT_NUMBER', grade: 'CERTAIN', count: 1, list: false },
      ],
      firstFoundAt: hiddenAt,
      checkedAt: at,
      handledAt: hiddenAt,
      handledByName: '김관리',
      note: null,
      adminPath,
      hideable: true,
      version: 1,
      adminEditable,
      authorEditedAt: edited === undefined ? null : at,
      recheck: edited ?? null,
      trashed,
      deletion,
    };
  };
  const memberPost = (locked: string | null): FakeDeletion => ({
    menu: null,
    restorable: false,
    notice: '붙인 이미지와 이 글에 달린 댓글도 함께 삭제됩니다.',
    locked,
    purgeCheck: 'FREE',
    notifiesAuthor: true,
  });
  return {
    findings: [
      {
        id: 1,
        targetType: 'example-post',
        targetId: 22,
        label: '봉사자 명단 안내',
        status: 'OPEN',
        origin: 'SCAN',
        findings: [
          { field: 'body', kind: 'RESIDENT_NUMBER', grade: 'CERTAIN', count: 3, list: false },
          { field: 'body', kind: 'PHONE', grade: 'CERTAIN', count: 6, list: true },
        ],
        firstFoundAt: at,
        checkedAt: at,
        handledAt: null,
        handledByName: null,
        note: null,
        adminPath: null,
        hideable: true,
        version: 0,
        adminEditable: true,
        authorEditedAt: null,
        recheck: null,
        trashed: false,
        deletion: null,
      },
      {
        id: 2,
        targetType: 'comment',
        targetId: 3,
        label: null,
        status: 'OPEN',
        origin: 'SCAN',
        findings: [
          { field: 'body', kind: 'ACCOUNT_NUMBER', grade: 'SUSPECT', count: 1, list: false },
        ],
        firstFoundAt: at,
        checkedAt: at,
        handledAt: null,
        handledByName: null,
        note: null,
        adminPath: '/comments/3',
        hideable: true,
        version: 0,
        adminEditable: false,
        authorEditedAt: null,
        recheck: null,
        trashed: false,
        deletion: null,
      },
      hidden(3, 'example-post', 24, '봄 행사 참가자 안내', '/content?post=24', 40, {
        adminEditable: true,
      }),
      hidden(4, 'member-post', 7, '모임 연락처', null, 40, { deletion: memberPost(null) }),
      hidden(5, 'example-post', 12, '지난 행사 신청서', '/content?post=12', 40, {
        adminEditable: true,
        trashed: true,
      }),
      // 남은 날은 올림이라 나흘과 한 시간이 남은 이 글은 '남은 날 5일'이다
      hidden(6, 'comment', 8, null, '/comments/8', 26, { edited: [] }),
      hidden(7, 'comment', 9, null, '/comments/9', 33, {
        edited: [{ field: 'body', kind: 'PHONE', grade: 'SUSPECT', count: 1, list: false }],
      }),
      hidden(8, 'member-post', 11, '분실물 찾는 글', null, 10, { deletion: memberPost(LOCKED) }),
    ],
    allowed: [
      { id: 1, value: '*****1234', key: '020001234', description: '기관 대표번호', createdAt: at },
    ],
    nextId: 9,
    lastFullScanAt: at,
  };
}

/** 태그를 걷어 낸 글 */
const text = (html: string) => html.replace(/<[^>]*>/g, ' ');

const digits = (value: string) => value.replace(/\D/g, '');

/** 허용 값의 가린 형태: 이메일은 첫 글자와 도메인, 번호는 끝 네 자리만 (`ExposureService.allowDisplay`) */
const allowDisplay = (key: string) => {
  const at = key.indexOf('@');
  if (at > 0) return key.slice(0, 1) + '*'.repeat(Math.max(1, at - 1)) + key.slice(at);
  return '*'.repeat(Math.max(0, key.length - 4)) + key.slice(-4);
};

const allowedView = ({ key: _key, ...entry }: FakeAllowed) => entry;

/**
 * 저장할 때의 검사 (`Exposures.checkWrite`). 확인 헤더 없이 보낸 글에 주민등록번호 형식이 있으면 422로 되돌리고,
 * 확인했으면 찾은 것을 돌려준다(저장한 뒤 `recordConfirmed`로 목록에 올린다). 없으면 null.
 */
export function checkWrite(
  state: ExposureState,
  fields: Record<string, string>,
  confirmed: boolean,
): Finding[] | null {
  const allowed = new Set(state.allowed.map((entry) => entry.key));
  const found: Finding[] = [];
  for (const [field, value] of Object.entries(fields)) {
    const count = (text(value).match(RESIDENT) ?? []).filter(
      (match) => !allowed.has(digits(match)),
    ).length;
    if (count > 0) {
      found.push({ field, kind: 'RESIDENT_NUMBER', grade: 'CERTAIN', count, list: false });
    }
  }
  if (found.length === 0) return null;
  if (!confirmed) {
    const total = found.reduce((sum, finding) => sum + finding.count, 0);
    throw new Problem(
      422,
      'exposure-warning',
      `이 글에 개인정보로 보이는 값이 ${total}건 있습니다. 공개되면 누구나 볼 수 있습니다. 고치거나, 공개해도 되는 값인지 확인한 뒤 그대로 올려 주세요.`,
      { findings: found },
    );
  }
  return found;
}

/** [그대로 저장]로 저장한 글을 목록에 올린다 */
export function recordConfirmed(
  state: ExposureState,
  targetType: string,
  targetId: number,
  title: string,
  findings: Finding[],
): void {
  const now = new Date().toISOString();
  const label = title.replace(RESIDENT, (match) => `${match.slice(0, 8)}******`);
  const existing = state.findings.find(
    (row) => row.targetType === targetType && row.targetId === targetId,
  );
  if (existing !== undefined) {
    Object.assign(existing, {
      label,
      findings,
      status: 'OPEN',
      origin: 'WRITE_CONFIRM',
      checkedAt: now,
      version: existing.version + 1,
    });
    return;
  }
  state.findings.unshift({
    id: state.nextId++,
    targetType,
    targetId,
    label,
    status: 'OPEN',
    origin: 'WRITE_CONFIRM',
    findings,
    firstFoundAt: now,
    checkedAt: now,
    handledAt: null,
    handledByName: null,
    note: null,
    adminPath: null,
    hideable: true,
    version: 0,
    adminEditable: true,
    authorEditedAt: null,
    recheck: null,
    trashed: false,
    deletion: null,
  });
}

const topGrade = (row: FakeFinding): Grade =>
  row.findings.some((finding) => finding.grade === 'CERTAIN') ? 'CERTAIN' : 'SUSPECT';

const isHidden = (row: FakeFinding) => row.status === 'HIDDEN' || row.status === 'AUTHOR_EDITED';

/** 처리 기한. 숨긴 글이 아니거나 휴지통에 있으면 null (`ExposureService.view`) */
const deadlineOf = (row: FakeFinding): number | null =>
  isHidden(row) && !row.trashed && row.handledAt !== null
    ? Date.parse(row.handledAt) + HIDE_MAX_DAYS * DAY
    : null;

const matchesDeadline = (row: FakeFinding, filter: string): boolean => {
  const deadline = deadlineOf(row);
  if (deadline === null) return false;
  const left = deadline - Date.now();
  return filter === 'OVERDUE' ? left <= 0 : left > 0 && left <= ALERT_DAYS * DAY;
};

const contentOpen = (row: FakeFinding): boolean =>
  row.targetType === 'member-post' &&
  row.status !== 'DISMISSED' &&
  (row.deletion?.locked ?? null) === null;

const view = (row: FakeFinding) => {
  const deadline = deadlineOf(row);
  const left = deadline === null ? null : deadline - Date.now();
  return {
    ...row,
    // 처리할 일이 남은 행에서만 열고, 처리 중인 신고로 막은 글은 열지 않는다
    contentViewable: contentOpen(row),
    contentClosed:
      row.targetType === 'member-post' && row.status !== 'DISMISSED' && !contentOpen(row),
    topGrade: topGrade(row),
    listed: row.findings.some((finding) => finding.list),
    hideDeadline: deadline === null ? null : new Date(deadline).toISOString(),
    remainingDays: left !== null && left > 0 ? Math.ceil(left / DAY) : null,
    overdueDays: left !== null && left <= 0 ? Math.max(1, Math.ceil(-left / DAY)) : null,
  };
};

/** 처리 전인 확실 행의 수 (점검 알림 `exposure-findings`) */
export function openCertain(state: ExposureState): number {
  return state.findings.filter((row) => row.status === 'OPEN' && topGrade(row) === 'CERTAIN')
    .length;
}

/** 관리자 API. 이 묶음의 주소가 아니면 null */
export function routeExposure(
  state: ExposureState,
  request: ContentRequest,
  adminName: string,
): Reply | null {
  const { method, path, url, body } = request;
  if (path !== BASE && !path.startsWith(`${BASE}/`)) return null;
  const require = (action: string) => {
    if (!request.can(MENU, action)) throw forbidden('이 메뉴의 권한이 없습니다.');
  };
  if (method === 'GET' && path === BASE) {
    require('VIEW');
    return {
      status: 200,
      body: {
        types: ['example-post', 'board-post', 'comment', 'member-post'],
        lastFullScanAt: state.lastFullScanAt,
        listMinRows: 5,
        hideMaxDays: HIDE_MAX_DAYS,
        hideDeadlineAlertDays: ALERT_DAYS,
        hiddenCount: state.findings.filter((row) => row.status === 'HIDDEN' && !row.trashed).length,
        authorEditedCount: state.findings.filter(
          (row) => row.status === 'AUTHOR_EDITED' && !row.trashed,
        ).length,
        hideDeadlineSoonCount: state.findings.filter((row) => matchesDeadline(row, 'SOON')).length,
        hideOverdueCount: state.findings.filter((row) => matchesDeadline(row, 'OVERDUE')).length,
      },
    };
  }
  if (method === 'GET' && path === `${BASE}/findings`) {
    require('VIEW');
    const status = url.searchParams.get('status');
    const grade = url.searchParams.get('grade');
    const kind = url.searchParams.get('kind');
    const deadline = url.searchParams.get('hideDeadline');
    const rows = state.findings
      .filter((row) => status === null || row.status === status)
      .filter((row) => deadline === null || matchesDeadline(row, deadline))
      .filter((row) => grade === null || topGrade(row) === grade)
      .filter((row) => kind === null || row.findings.some((finding) => finding.kind === kind));
    return {
      status: 200,
      body: paged(
        rows.map((row) => view(row)),
        url,
      ),
    };
  }
  const content = /^\/api\/admin\/exposure\/findings\/(\d+)\/content$/.exec(path);
  if (method === 'GET' && content !== null) {
    require('VIEW');
    const row = state.findings.find((candidate) => candidate.id === Number(content[1]));
    // 관리 화면이 있는 종류는 그 화면에서 연다 (`ExposureService.content`)
    if (row === undefined || !contentOpen(row)) throw notFound();
    return {
      status: 200,
      body: {
        title: row.label ?? '',
        body: '견본 번호가 들어 있는 모임 연락처입니다.',
        subjectRef: `member-post:${row.targetId}`,
      },
    };
  }
  const action =
    /^\/api\/admin\/exposure\/findings\/(\d+)\/(hide|unhide|keep-hidden|dismiss|delete)$/.exec(
      path,
    );
  if (method === 'POST' && action !== null) {
    require('UPDATE');
    const row = state.findings.find((candidate) => candidate.id === Number(action[1]));
    if (row === undefined) throw notFound();
    if (body['version'] !== row.version) throw conflict('다른 곳에서 먼저 처리했습니다.');
    const verb = action[2];
    if (verb === 'delete') {
      const reason = typeof body['reason'] === 'string' ? body['reason'].trim() : '';
      if (reason === '') throw fieldError('reason', '삭제하는 사유를 입력해 주세요.');
      if (!isHidden(row)) throw conflict('숨긴 항목만 여기서 삭제할 수 있습니다.');
      if (row.deletion === null) {
        throw conflict('이 종류의 글은 글의 관리 화면에서 삭제해 주세요.');
      }
      const allowed =
        row.deletion.menu === null ? request.superAdmin : request.can(row.deletion.menu, 'DELETE');
      if (!allowed) throw forbidden('이 글을 삭제할 권한이 없습니다.');
      if (row.deletion.locked !== null) throw conflict(row.deletion.locked);
      state.findings.splice(state.findings.indexOf(row), 1);
      return { status: 204 };
    }
    if (verb === 'unhide') {
      if (row.status !== 'HIDDEN' && row.status !== 'AUTHOR_EDITED') {
        throw conflict('가린 항목만 되돌릴 수 있습니다.');
      }
      // 지금 내용의 검사는 작성자가 고칠 때의 결과로 흉내 낸다(고치지 않은 글은 가릴 때 찾은 것이 남아 있다)
      const found = row.recheck ?? row.findings;
      if (found.length === 0) {
        state.findings.splice(state.findings.indexOf(row), 1);
        return { status: 200, body: { outcome: 'FINISHED', finding: null } };
      }
      Object.assign(row, {
        status: 'OPEN',
        findings: found,
        note: null,
        authorEditedAt: null,
        recheck: null,
        handledAt: null,
        handledByName: null,
        version: row.version + 1,
      });
      return { status: 200, body: { outcome: 'FOUND', finding: view(row) } };
    } else if (verb === 'keep-hidden') {
      if (row.status !== 'AUTHOR_EDITED') throw conflict('작성자가 고친 항목이 아닙니다.');
      if (matchesDeadline(row, 'OVERDUE')) {
        throw conflict('숨긴 글을 처리할 기한이 지나 숨김을 유지할 수 없습니다.');
      }
      row.status = 'HIDDEN';
      row.authorEditedAt = null;
      row.recheck = null;
      row.version += 1;
      return { status: 200, body: view(row) };
    } else {
      if (row.status !== 'OPEN') {
        throw conflict('처리 전인 항목만 가리거나 문제없음으로 처리할 수 있습니다.');
      }
      row.status = verb === 'hide' ? 'HIDDEN' : 'DISMISSED';
      const note = typeof body['note'] === 'string' ? body['note'].trim() : '';
      if (verb === 'dismiss' && note === '') {
        throw fieldError('note', '판단한 이유를 입력해 주세요.');
      }
      row.note = verb === 'dismiss' ? note : null;
    }
    row.handledAt = new Date().toISOString();
    row.handledByName = adminName;
    row.version += 1;
    return { status: 200, body: view(row) };
  }
  if (path === `${BASE}/allowed-values`) {
    if (method === 'GET') {
      require('VIEW');
      return { status: 200, body: state.allowed.map(allowedView) };
    }
    if (method === 'POST') {
      require('UPDATE');
      const value = typeof body['value'] === 'string' ? body['value'].trim() : '';
      const description = typeof body['description'] === 'string' ? body['description'].trim() : '';
      if (!/@/.test(value) && digits(value).length < 4) {
        throw fieldError('value', '허용 값은 숫자 4자리 이상이거나 이메일 주소여야 합니다.');
      }
      if (value.match(RESIDENT) !== null) {
        throw fieldError(
          'value',
          '주민등록번호처럼 공개할 수 없는 값은 허용 값으로 둘 수 없습니다.',
        );
      }
      if (description === '') throw fieldError('description', '입력해 주세요.');
      const key = /@/.test(value) ? value.toLowerCase() : digits(value);
      if (state.allowed.some((entry) => entry.key === key)) {
        throw conflict('이미 등록된 허용 값입니다.');
      }
      const entry = {
        id: state.nextId++,
        value: allowDisplay(key),
        key,
        description,
        createdAt: new Date().toISOString(),
      };
      state.allowed.push(entry);
      return { status: 200, body: allowedView(entry) };
    }
  }
  const remove = /^\/api\/admin\/exposure\/allowed-values\/(\d+)$/.exec(path);
  if (method === 'DELETE' && remove !== null) {
    require('UPDATE');
    const at = state.allowed.findIndex((entry) => entry.id === Number(remove[1]));
    if (at < 0) throw notFound();
    state.allowed.splice(at, 1);
    return { status: 204 };
  }
  return null;
}
