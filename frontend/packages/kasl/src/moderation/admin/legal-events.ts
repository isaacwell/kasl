import { formatDate } from '../../i18n/format.ts';
import type { LegalRequest } from './legal-api.ts';
import type { useReportsAdminT } from './messages/index.ts';

export type LegalEvent = LegalRequest['events'][number];

type T = ReturnType<typeof useReportsAdminT>;

/** 서버가 적은 이메일 발송. 관리자가 적은 방법은 글 그대로다 */
const MAIL = 'MAIL';

const COUNT = /^\d+$/u;
const DAY = /^\d{4}-\d{2}-\d{2}$/u;

type Describe = (event: LegalEvent, t: T, locale: string) => (string | null)[];

const channelOf = (event: LegalEvent, t: T) =>
  event.channel === MAIL ? t('kasl.legalRequests.eventDetail.mail') : event.channel;

/** 방법(이메일, 전화 등)만 있는 사건. 결과 칸은 비어 있다 */
const channelOnly: Describe = (event, t) => [channelOf(event, t)];

/** 처리한 사람이 적은 메모뿐인 사건 */
const nothing: Describe = () => [];

const people =
  (key: 'kasl.legalRequests.eventDetail.sent' | 'kasl.legalRequests.eventDetail.missing') =>
  (event: LegalEvent, t: T) =>
    event.result !== null && COUNT.test(event.result)
      ? t(key, { count: Number(event.result) })
      : null;

const sentTo: Describe = (event, t) => [
  channelOf(event, t),
  people('kasl.legalRequests.eventDetail.sent')(event, t),
];

const reviewDay: Describe = (event, t, locale) => [
  event.result !== null && DAY.test(event.result)
    ? t('kasl.legalRequests.eventDetail.reviewOn', { date: formatDate(event.result, locale) })
    : null,
];

/** 글을 나눈 상대 요청의 번호 */
const otherRequest: Describe = (event, t) => [
  event.result !== null && COUNT.test(event.result)
    ? t('kasl.legalRequests.eventDetail.splitWith', { id: event.result })
    : null,
];

/**
 * 사건 종류마다 방법·결과 칸을 푸는 법. 두 칸에는 서버가 정한 값(코드, 사람 수, 날짜)과 관리자가 적은 글이 섞여 있어 종류를 보고
 * 풀어야 한다. 종류가 늘면 여기에서 타입 오류가 난다: 코드 값이 그대로 화면에 나가지 않게 한다.
 */
const DESCRIBE: Record<LegalEvent['kind'], Describe> = {
  AUTHOR_NOTIFIED: sentTo,
  AUTHOR_NOT_REACHED: (event, t) => [people('kasl.legalRequests.eventDetail.missing')(event, t)],
  AUTHOR_REOPEN_NOTIFIED: sentTo,
  AUTHOR_REOPEN_NOT_REACHED: (event, t) => [
    people('kasl.legalRequests.eventDetail.missing')(event, t),
  ],
  WARNING_DELIVERED: sentTo,
  SITE_OBJECTION: nothing,
  AUTHOR_OBJECTION: channelOnly,
  OBJECTION_RESULT: (event, t) => [
    event.result === 'WITHDRAWN' ||
    event.result === 'DISMISSED' ||
    event.result === 'REJECTED' ||
    event.result === 'ACCEPTED'
      ? t(`kasl.legalRequests.objectionResult.${event.result}`)
      : null,
  ],
  WITHDRAWN: nothing,
  RELEASE_ORDER: nothing,
  CONFIRMED: nothing,
  REMOVED: nothing,
  RESTORED: nothing,
  RESULT_REPORTED: nothing,
  BOARD_NOTICE_POSTED: nothing,
  CLAIMANT_NOTIFIED: (event, t) => [
    channelOf(event, t),
    event.result === 'stopped' || event.result === 'resume'
      ? t(`kasl.legalRequests.eventDetail.claimant.${event.result}`)
      : null,
  ],
  COPY_SENT: (event, t) => [
    channelOf(event, t),
    event.result === 'request' || event.result === 'resume'
      ? t(`kasl.legalRequests.eventDetail.copy.${event.result}`)
      : null,
  ],
  NOTICE_DONE: nothing,
  RESUME_REQUESTED: nothing,
  RESUME_ACCEPTED: (event, t, locale) => [
    event.result !== null && DAY.test(event.result)
      ? t('kasl.legalRequests.eventDetail.resumeOn', { date: formatDate(event.result, locale) })
      : null,
  ],
  RESUME_REJECTED: (event, t) => [
    event.channel === 'notify' || event.channel === 'no-notify'
      ? t(`kasl.legalRequests.eventDetail.rejection.${event.channel}`)
      : null,
  ],
  SUIT_FILED: (event, t) => [
    event.channel === null
      ? null
      : t('kasl.legalRequests.eventDetail.court', { court: event.channel }),
    event.result === null
      ? null
      : t('kasl.legalRequests.eventDetail.caseNo', { caseNo: event.result }),
  ],
  RESUMED: nothing,
  WINDOW_ENDED: nothing,
  KEPT: reviewDay,
  AUTO_REMOVED: nothing,
  WAIT_RESTARTED: nothing,
  SUSPENSION_SCHEDULED: (event, t, locale) => {
    const [from = '', until = ''] = (event.result ?? '').split('~');
    return [
      channelOf(event, t),
      DAY.test(from) && DAY.test(until)
        ? t('kasl.legalRequests.eventDetail.suspension', {
            from: formatDate(from, locale),
            until: formatDate(until, locale),
          })
        : null,
    ];
  },
  SUSPENSION_ELSEWHERE: otherRequest,
  NOT_SUSPENDED: nothing,
  CLOSED: nothing,
  NOTE: nothing,
  RETENTION_HELD: reviewDay,
  RETENTION_RELEASED: nothing,
  SPLIT: otherRequest,
};

/** 처리 기록 한 줄의 방법·결과를 읽을 수 있는 글로. 없는 것은 뺀다 */
export function legalEventDetails(event: LegalEvent, t: T, locale: string): string[] {
  return DESCRIBE[event.kind](event, t, locale).filter((text) => text !== null);
}

/** 이 사건의 결과 칸이 가리키는 다른 요청의 번호. 화면이 그 요청으로 가는 링크를 둔다. 다른 요청을 가리키지 않으면 null */
export function linkedRequestId(event: LegalEvent): number | null {
  return DESCRIBE[event.kind] === otherRequest && event.result !== null && COUNT.test(event.result)
    ? Number(event.result)
    : null;
}

/** 조건에 맞는 마지막 사건 */
const lastOf = (events: readonly LegalEvent[], match: (event: LegalEvent) => boolean) =>
  events.filter(match).at(-1);

/**
 * 재개를 인정할 때 권리주장자에게 보내는 통보에 붙을 재개 요청서가 있는지. 서버와 같게, 앞의 재개 요청을 인정하지 않았으면 그 뒤에
 * 업로드한 것만 센다(앞의 요청서는 이번 재개 요청의 것이 아니다)
 */
export function hasResumeRequestFile(request: Pick<LegalRequest, 'files' | 'events'>): boolean {
  const rejected = lastOf(request.events, (event) => event.kind === 'RESUME_REJECTED');
  return request.files.some(
    (file) =>
      file.kind === 'RESUME_REQUEST' &&
      (rejected === undefined || Date.parse(file.createdAt) > Date.parse(rejected.createdAt)),
  );
}

/**
 * 재개를 인정했는데 권리주장자에게 재개 요청서 사본을 보낸 기록이 아직 없는지. 서버가 이메일로 보낸 사본에는 종류가 적히고
 * (`resume`), 관리자가 적은 "요청서 사본 보냄"에는 종류가 없어 인정한 뒤에 적은 것을 재개 요청서로 본다
 */
export function resumeCopyPending(request: Pick<LegalRequest, 'stage' | 'events'>): boolean {
  if (request.stage !== 'RESUME_SCHEDULED') return false;
  const idOf = (kind: LegalEvent['kind']) =>
    lastOf(request.events, (event) => event.kind === kind)?.id ?? 0;
  const requested = idOf('RESUME_REQUESTED');
  const accepted = idOf('RESUME_ACCEPTED');
  return !request.events.some(
    (event) =>
      event.kind === 'COPY_SENT' &&
      (event.result === 'resume'
        ? event.id > requested
        : event.result === null && event.id > accepted),
  );
}

/** 방금 글을 나눠 만든 새 요청의 번호. 서버가 나눈 뒤의 원래 요청에 적은 마지막 기록에서 읽는다 */
export function splitRequestId(request: Pick<LegalRequest, 'events'>): number | null {
  const split = lastOf(request.events, (event) => event.kind === 'SPLIT');
  return split === undefined ? null : linkedRequestId(split);
}

/** 중단 통보를 마치기 전에 보이는 안내의 재료: 지금까지의 처리 기록에서 읽는다 */
export interface TakedownNoticeProgress {
  /** 권리주장자에게 알렸는지: 이메일로, 다른 방법으로(관리자가 적음), 아직 */
  claimant: 'mail' | 'other' | 'none';
  /** 이메일을 보낸 게시자 수 */
  mailedAuthors: number;
  /** 요청서 사본을 보냈는지 */
  copySent: boolean;
  /** 연락처가 없어 이메일을 보내지 못한 게시자 수. 다른 방법으로 알린 기록이 있으면 0 */
  missingAuthors: number;
  /** 게시자에게 다른 방법으로 알린 기록이 있는지 */
  authorOther: boolean;
  /** 게시자에게 마지막으로 알린 날. 없으면 빈 글 */
  authorNotifiedOn: string;
}

export function takedownNoticeProgress(events: readonly LegalEvent[]): TakedownNoticeProgress {
  const count = (event: LegalEvent) => Number(event.result ?? 0);
  const claimant = events.filter((event) => event.kind === 'CLAIMANT_NOTIFIED');
  const authors = events.filter((event) => event.kind === 'AUTHOR_NOTIFIED');
  const mailed = authors.filter((event) => event.channel === MAIL);
  const authorOther = authors.length > mailed.length;
  return {
    claimant: claimant.some((event) => event.channel === MAIL)
      ? 'mail'
      : claimant.length > 0
        ? 'other'
        : 'none',
    mailedAuthors: mailed.reduce((sum, event) => sum + count(event), 0),
    copySent: events.some((event) => event.kind === 'COPY_SENT'),
    missingAuthors: authorOther
      ? 0
      : events
          .filter((event) => event.kind === 'AUTHOR_NOT_REACHED')
          .reduce((sum, event) => sum + count(event), 0),
    authorOther,
    authorNotifiedOn: authors.at(-1)?.occurredOn ?? '',
  };
}
