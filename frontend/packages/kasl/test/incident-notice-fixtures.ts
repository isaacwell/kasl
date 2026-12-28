import {
  type Draft,
  type DraftIncident,
  channelNotice,
  routeNoticeDraft,
} from '../styleguide/fake-incident-notice-draft.ts';
import { Problem } from '../styleguide/fake-http.ts';
import type { ChannelNoticePreview, IncidentGroup } from '../src/admin/privacy/incidents-api.ts';
import { json, problem } from './admin-fixtures.tsx';

type Answer = Record<string, unknown>;

/** 빠진 것이 없는 통지문이 되는 답 */
export const FULL_ANSWERS: Answer = {
  incidentType: 'LEAK',
  leakedItems: {},
  measures: ['BLOCKED'],
  whenAndHow: '첨부파일의 공개 설정이 잘못되어 있었습니다.',
};

/**
 * 가짜 통지문 API(`styleguide/fake-incident-notice-draft.ts`)를 `createBackend`의 주소로 준다.
 * `incident`는 부를 때마다 지금의 사고를 돌려준다
 */
export function noticeDrafts(incident: () => DraftIncident & { status: string }) {
  const drafts = new Map<number, Draft>();
  const base = `/api/admin/privacy-incidents/${String(incident().id)}/notice-draft`;
  const call = (method: string, action: string, body: unknown) => {
    try {
      const reply = routeNoticeDraft(
        drafts,
        incident(),
        incident().status === 'OPEN',
        method,
        action,
        (body ?? {}) as Answer,
      );
      if (reply === null) return problem(404, 'not-found');
      return reply.status === 204
        ? new Response(null, { status: 204 })
        : json(reply.status, reply.body);
    } catch (error) {
      if (!(error instanceof Problem)) throw error;
      return problem(error.status, error.code, { detail: error.detail, ...error.extra });
    }
  };
  const key = (method: string, action: string) =>
    `${method} ${base}${action === '' ? '' : `/${action}`}`;
  const version = () => drafts.get(incident().id)?.version;
  return {
    keys: {
      VIEW: key('GET', ''),
      START: key('POST', 'start'),
      ANSWERS: key('PUT', 'answers'),
      TEXTS: key('PUT', 'texts'),
      REGENERATE: key('POST', 'regenerate'),
      POSTING: key('POST', 'posting'),
      PREVIEW: key('POST', 'preview'),
      TEST_SEND: key('POST', 'test-send'),
    },
    routes: Object.fromEntries(
      (
        [
          ['GET', ''],
          ['POST', 'start'],
          ['PUT', 'answers'],
          ['PUT', 'texts'],
          ['POST', 'regenerate'],
          ['POST', 'posting'],
          ['POST', 'preview'],
          ['POST', 'test-send'],
        ] as const
      ).map(([method, action]) => [
        key(method, action),
        (body: unknown) => call(method, action, body),
      ]),
    ),
    /** 화면을 거치지 않고 서버의 통지문을 바꾼다(다른 창이나 다른 관리자가 한 일) */
    change: (action: 'start' | 'answers' | 'texts' | 'posting', body: Answer = {}) =>
      call(action === 'answers' || action === 'texts' ? 'PUT' : 'POST', action, {
        ...body,
        ...(version() === undefined ? {} : { version: version() }),
      }),
    /** 통지문을 만들고 답을 채운다 */
    write: (answers: Answer = FULL_ANSWERS) => {
      call('POST', 'start', { kind: incident().kind });
      call('PUT', 'answers', { answers, version: version() });
    },
    version,
    channel: (group: IncidentGroup, count: number): ChannelNoticePreview | null =>
      channelNotice(drafts.get(incident().id), incident(), group, count),
  };
}
