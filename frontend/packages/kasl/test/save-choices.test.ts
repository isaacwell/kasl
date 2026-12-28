/**
 * 화면이 고르게 하는 선택지가 서버가 받는 선택지와 같은지. 사례 표 `fixtures/save-choices.json`은 백엔드의
 * `PrivacySaveChoicesTest`(kasl-core)도 읽어, 표의 선택지는 모두 저장되고 표에 없는 것은 거부되는지 API로 본다. 한쪽만 바꾸면
 * 화면이 보인 것을 골랐는데 저장이 거부된다.
 */
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import {
  INCIDENT_ANSWERS,
  INCIDENT_GROUPS,
  INCIDENT_KINDS,
  INTRUSION_REPORT_STATUSES,
  MANUAL_CHANNEL,
  NOTICE_KINDS,
  POSTING_CHANNEL,
  REPORT_STATUSES,
  reportRequired,
} from '../src/admin/privacy/incidents-api.ts';
import {
  PROVISION_REQUEST_KINDS,
  PROVISION_STATUSES,
  PROVISION_USE_TYPES,
  PROVISION_VISIBILITIES,
  provisionStatusesFor,
} from '../src/admin/privacy/provisions-api.ts';
import {
  PRIVACY_REQUEST_CHANNELS,
  PRIVACY_REQUEST_KINDS,
  PRIVACY_REQUEST_OUTCOMES,
  PRIVACY_REQUEST_RELATIONS,
  type PrivacyRequestKind,
  type PrivacyRequestProfile,
  outcomeBlocked,
  proofsFor,
  notListedBasesFor,
  refusalBasesFor,
} from '../src/admin/privacy/requests-api.ts';

const { request, incident, provision } = JSON.parse(
  readFileSync(path.join(import.meta.dirname, 'fixtures/save-choices.json'), 'utf8'),
) as {
  request: {
    channels: string[];
    kinds: string[];
    proofs: Record<string, string[]>;
    outcomes: Record<string, string[]>;
    outcomesOfHeld: Record<string, string[]>;
    refusalBases: Record<string, string[]>;
  };
  incident: {
    kinds: string[];
    groups: string[];
    answers: string[];
    reportStatuses: string[];
    intrusionReportStatuses: string[];
    notRequiredAllowed: {
      sensitiveOrUnique: string;
      externalIntrusion: string;
      subjects: number;
    }[];
    subjects: number[];
    noticeKinds: string[];
    recordChannels: string[];
  };
  provision: {
    useTypes: string[];
    statuses: string[];
    requestTypes: string[];
    visibilities: string[];
    statusesForVoluntaryOnly: string[];
  };
};

describe('정보주체 요구의 선택지', () => {
  it('받은 경로와 종류는 서버가 받는 것과 같다', () => {
    expect([...PRIVACY_REQUEST_CHANNELS]).toEqual(request.channels);
    expect([...PRIVACY_REQUEST_KINDS]).toEqual(request.kinds);
  });

  it('요구한 사람마다 고를 수 있는 확인 서류가 서버가 받는 것과 같다', () => {
    const shown = PRIVACY_REQUEST_RELATIONS.map((relation) => [relation, [...proofsFor(relation)]]);
    expect(Object.fromEntries(shown)).toEqual(request.proofs);
  });

  it.each([
    ['보통 요구', false, request.outcomes],
    ['보류에 이어진 요구', true, request.outcomesOfHeld],
  ] as const)(
    '%s에서 고를 수 있는 결과가 서버가 받는 것과 같다',
    (_, superAdminRequired, table) => {
      for (const [kind, outcomes] of Object.entries(table)) {
        const kinds = [kind as PrivacyRequestKind];
        expect(
          PRIVACY_REQUEST_OUTCOMES.filter(
            (outcome) => !outcomeBlocked(outcome, { kinds, superAdminRequired }),
          ),
          kind,
        ).toEqual(outcomes);
      }
    },
  );

  it('거절 근거는 요구의 종류 가운데 하나라도 쓸 수 있는 것을 보인다', () => {
    const basis = (name: string, kinds: PrivacyRequestKind[], publicOnly = false) =>
      ({
        basis: name,
        publicOnly,
        kinds,
      }) as PrivacyRequestProfile['refusalBases'][number];
    const profile = {
      refusalBases: [
        basis('A35_4_1', ['ACCESS']),
        basis('A35_4_3', ['ACCESS'], true),
        basis('A36_1', ['DELETION']),
        basis('A37_2_1', ['SUSPENSION', 'CONSENT_WITHDRAWAL']),
        basis('A37_2_3', ['SUSPENSION', 'CONSENT_WITHDRAWAL'], true),
      ],
    };
    expect(
      refusalBasesFor(profile, ['ACCESS', 'CONSENT_WITHDRAWAL']).map((each) => each.basis),
    ).toEqual(['A35_4_1', 'A37_2_1']);
    // 공공기관만 쓰는 근거는 빼고, 요구의 종류에 해당하는 것만 이유를 적게 돌려준다
    expect(notListedBasesFor(profile, ['ACCESS'])).toEqual(['A35_4_3']);
    expect(notListedBasesFor(profile, ['SUSPENSION'])).toEqual(['A37_2_3']);
    expect(notListedBasesFor(profile, ['DELETION'])).toEqual([]);
  });
});

describe('개인정보 사고의 선택지', () => {
  it('종류, 무리, 답, 신고 상태는 서버가 받는 것과 같다', () => {
    expect([...INCIDENT_KINDS]).toEqual(incident.kinds);
    expect([...INCIDENT_GROUPS]).toEqual(incident.groups);
    expect([...INCIDENT_ANSWERS]).toEqual(incident.answers);
    expect([...REPORT_STATUSES]).toEqual(incident.reportStatuses);
    expect([...INTRUSION_REPORT_STATUSES]).toEqual(incident.intrusionReportStatuses);
  });

  it('"신고 대상 아님"은 표가 받는다고 한 답에서만 고를 수 있다', () => {
    const allowed = INCIDENT_ANSWERS.flatMap((sensitiveOrUnique) =>
      INCIDENT_ANSWERS.flatMap((externalIntrusion) =>
        incident.subjects.map((subjects) => ({
          kind: 'BREACH' as const,
          sensitiveOrUnique,
          externalIntrusion,
          subjects,
        })),
      ),
    )
      .filter((values) => !reportRequired(values, false, { reportMinSubjects: 1000 }))
      .map(({ kind: _, ...values }) => values);
    expect(allowed).toEqual(incident.notRequiredAllowed);
  });
  it('통지의 종류와 직접 기록하는 경로는 서버가 받는 것과 같다', () => {
    expect([...NOTICE_KINDS]).toEqual(incident.noticeKinds);
    expect([MANUAL_CHANNEL, POSTING_CHANNEL]).toEqual(incident.recordChannels);
  });
});

describe('제공 기록의 선택지', () => {
  it('이용 구분, 처리 상태, 요청의 종류, 열람 표시는 서버가 받는 것과 같다', () => {
    expect([...PROVISION_USE_TYPES]).toEqual(provision.useTypes);
    expect([...PROVISION_STATUSES]).toEqual(provision.statuses);
    expect([...PROVISION_REQUEST_KINDS]).toEqual(provision.requestTypes);
    expect([...PROVISION_VISIBILITIES]).toEqual(provision.visibilities);
  });

  it.each([null, ...provision.requestTypes])(
    '요청의 종류가 %s일 때 고를 수 있는 처리 상태는 서버가 받는 것과 같다',
    (requestType) => {
      expect([...provisionStatusesFor(requestType)]).toEqual(
        provision.statuses.filter(
          (status) =>
            requestType === 'VOLUNTARY' || !provision.statusesForVoluntaryOnly.includes(status),
        ),
      );
    },
  );
});
