import { createHash } from 'node:crypto';
import { Problem, type Reply, conflict, fieldError } from './fake-http.ts';
import type { components } from '../src/api/generated/schema.ts';

/**
 * 가짜 유출 통지문(`/api/admin/privacy-incidents/{id}/notice-draft`). 답을 넣으면 글이 만들어지고, 고친 칸은 답이 바뀌어도
 * 남고, 확인한 글과 다르면 보내지 않는 흐름만 흉내 낸다. 언어는 한국어 하나이고 문장은 서버의 초안보다 적다.
 * 글을 만드는 규칙과 검사는 백엔드 테스트가 본다.
 */

type Api = components['schemas'];
export type Draft = Api['IncidentNoticeDraft'];
type View = Api['IncidentNoticeDraftView'];
type Answers = Api['IncidentNoticeAnswers'];
type Text = Api['DraftText'];
type Notice = Api['Notice'];
type Group = Api['Known']['groups'][number];

/** 통지문이 쓰는 사고의 값 */
export interface DraftIncident {
  id: number;
  kind: 'BREACH' | 'POSSIBILITY';
  knownAt: string;
  breachConfirmedAt: string | null;
  occurredNote: string | null;
  affectedGroups: Group[];
  sensitiveOrUnique: string;
  reportStatus: string;
  intrusionReportStatus: string | null;
  notices: Notice[];
}

const LOCALE = 'ko';
const SITE = '데모문화재단';
const ALL = 'ALL';
const POSTING = 'POSTING';
const PLACEHOLDER = '[작성 필요:';
const OFFICER: Api['OfficerContact'] = {
  department: '개인정보 보호 담당',
  email: 'privacy@example.org',
  noDepartment: false,
  officerName: '박보호',
  phone: '02-0000-0000',
};
const ORDER = [
  'intro',
  'update',
  'correction',
  'result',
  'leakedItems',
  'whenAndHow',
  'mitigation',
  'response',
  'contact',
  'rights',
  'followUp',
  'closing',
];
const PER_GROUP = ['leakedItems', 'mitigation'];
const EMPTY: Answers = {
  contact: null,
  incidentType: null,
  leakedItems: {},
  measures: [],
  measuresOther: null,
  notLeakedHow: null,
  passwordState: null,
  remedy: null,
  update: null,
  whenAndHow: null,
  whenAndHowUnknown: false,
};
const HEADINGS: Record<string, string> = {
  update: '■ 추가로 확인된 내용',
  correction: '■ 바로잡는 내용',
  result: '■ 확인 결과',
  leakedItems: '■ 유출된 개인정보 항목',
  whenAndHow: '■ 유출된 시점과 경위',
  mitigation: '■ 피해를 줄이기 위해 하실 수 있는 일',
  response: '■ 대응조치와 피해 구제절차',
  contact: '■ 피해 신고·상담을 받는 부서와 연락처',
  rights: '■ 손해배상 청구 등 법적 권리와 행사 방법',
  followUp: '■ 추가 통지',
};
const ITEMS: Record<string, string> = {
  NAME: '이름',
  LOGIN_ID: '아이디',
  NICKNAME: '닉네임',
  EMAIL: '이메일 주소',
  PASSWORD: '비밀번호',
  MOBILE: '휴대전화번호',
  HOME_PHONE: '집 전화번호',
  WORK_PHONE: '회사 전화번호',
  BIRTH_DATE: '생년월일',
  ADDRESS: '주소',
  INQUIRY: '문의·신청에 적은 내용',
  ATTACHMENT: '문의·신청에 첨부한 파일',
  COMMENT: '비공개로 쓴 글이나 댓글',
  IP: '접속 IP 주소',
  RRN: '주민등록번호',
  PASSPORT: '여권번호',
  DRIVER_LICENSE: '운전면허번호',
  ALIEN_REGISTRATION: '외국인등록번호',
  BANK_ACCOUNT: '계좌번호',
  CARD: '신용카드번호',
};
const UNIQUE = ['RRN', 'PASSPORT', 'DRIVER_LICENSE', 'ALIEN_REGISTRATION'];
const MEASURES: Record<string, string> = {
  BLOCKED: '유출 경로를 확인하여 차단하였습니다.',
  PATCHED: '원인이 된 취약점을 점검하고 보완하였습니다.',
  RETRIEVED: '유출된 정보를 회수하거나 삭제하도록 요청하였습니다.',
  DELETED_CONFIRMED: '유출된 정보가 삭제된 것을 확인하였습니다.',
  PASSWORD_RESET:
    '해당 계정의 비밀번호를 초기화하였습니다. 다음에 로그인하실 때 비밀번호를 새로 정하셔야 합니다.',
  SESSIONS_ENDED: '해당 계정의 로그인을 모두 종료하였습니다.',
  POLICE: '수사기관에 신고하였습니다.',
  NONE_YET:
    '현재 유출의 원인과 범위를 확인하고 있습니다. 조치한 내용은 확인되는 대로 다시 알려 드리겠습니다.',
};

const sha256 = (value: string) => createHash('sha256').update(value).digest('hex');
const koreanDay = (at: string) =>
  new Intl.DateTimeFormat('ko-KR', { dateStyle: 'long', timeZone: 'Asia/Seoul' }).format(
    new Date(at),
  );
const possible = (draft: Pick<Draft, 'kind'>) => draft.kind === 'POSSIBILITY';

/** 글이 다른 통지문의 수: 유출된 항목이 모두 같으면 한 벌이다 */
function variantsOf(kind: Draft['kind'], answers: Answers, groups: readonly Group[]): string[] {
  const [first, ...rest] = groups;
  if (kind === 'NOT_LEAKED' || first === undefined) return [ALL];
  const same = rest.every((group) => {
    const given = answers.leakedItems[group];
    return given === undefined || given.sameAsFirst;
  });
  return same ? [ALL] : [...groups];
}

function generate(
  draft: Pick<Draft, 'kind' | 'purpose' | 'answers'>,
  incident: DraftIncident,
  variant: string,
): Text {
  const { kind, purpose, answers } = draft;
  const maybe = possible(draft);
  const last = incident.notices.at(-1);
  const before = koreanDay(last?.sentAt ?? incident.knownAt);
  const contact = `담당 부서: ${OFFICER.department ?? ''}\n전화번호: ${OFFICER.phone ?? ''}\n이메일: ${OFFICER.email ?? ''}`;
  const law = '「개인정보 보호법」 제34조에 따라 알려 드립니다.';
  const text = (subject: string, blocks: Record<string, string>): Text => ({
    subject,
    blocks: Object.fromEntries(
      ORDER.flatMap((id) => (blocks[id] === undefined ? [] : [[id, blocks[id]]])),
    ),
    edited: [],
    untranslated: [],
  });
  if (kind === 'FOLLOW_UP') {
    const correcting = purpose === 'CORRECTION';
    return text(
      correcting
        ? '앞서 보낸 개인정보 유출 통지의 내용을 바로잡습니다'
        : '개인정보 유출 관련 추가 안내',
      {
        intro: correcting
          ? `${SITE}에서 ${before}에 알린 개인정보 유출 통지의 내용 가운데 사실과 다른 부분이 있어 바로잡습니다.`
          : `${SITE}에서 개인정보 유출 건에 대해 추가로 확인된 내용을 알려 드립니다. ${before}에 이 건의 통지를 받으셨다면, 이 통지는 그 뒤에 확인된 내용입니다.`,
        [correcting ? 'correction' : 'update']:
          answers.update ??
          `${PLACEHOLDER} ${correcting ? '바로잡는 내용' : '추가로 확인된 내용'}]`,
        contact,
        closing: SITE,
      },
    );
  }
  if (kind === 'NOT_LEAKED') {
    return text('개인정보 유출 가능성 확인 결과 안내', {
      intro: `${SITE}에서 개인정보 유출 가능성이 있던 건을 확인한 결과를 알려 드립니다. ${before}에 유출 가능성 안내를 받으셨다면, 이 통지는 그 건을 확인한 결과입니다.`,
      result: [
        '확인한 결과, 귀하의 개인정보는 유출되지 않은 것으로 확인되었습니다.',
        ...(answers.notLeakedHow === null ? [] : [answers.notLeakedHow]),
      ].join('\n'),
      contact,
      closing: SITE,
    });
  }
  const group = variant === ALL || variant === POSTING ? incident.affectedGroups[0] : variant;
  const given = answers.leakedItems[group ?? ''];
  const items = [
    ...(given?.items ?? []).flatMap((item) => (ITEMS[item] === undefined ? [] : [ITEMS[item]])),
    ...(given?.others ?? []),
  ];
  const measures = [
    ...answers.measures.map((measure) => MEASURES[measure] ?? ''),
    ...(answers.measuresOther === null ? [] : [answers.measuresOther]),
  ];
  const verb = maybe ? '유출되었을 가능성이 있는' : '유출된';
  return text(
    maybe ? '개인정보 유출 가능성을 알려 드립니다' : '개인정보 유출 사실을 알려 드립니다',
    {
      intro: maybe
        ? `${SITE}에서 귀하의 개인정보가 유출되었을 가능성이 있어 ${law} 귀하의 개인정보가 실제로 유출되었는지는 아직 확인되지 않았습니다.`
        : `${SITE}에서 ${variant === POSTING ? '' : '귀하의 '}개인정보가 유출된 사실을 확인하여 ${law}`,
      leakedItems:
        items.length === 0
          ? `${verb} 개인정보의 항목은 아직 확인하지 못했습니다. 확인되는 즉시 다시 알려 드리겠습니다.`
          : `${verb} 개인정보 항목은 ${items.join(', ')}${
              items.length === 1 ? '' : ` 총 ${String(items.length)}개 항목`
            }입니다.`,
      whenAndHow: `저희가 이 사실을 알게 된 날은 ${koreanDay(incident.knownAt)}입니다.\n${
        answers.whenAndHow ??
        '유출된 시점과 경위는 현재 확인하고 있습니다. 확인되는 즉시 다시 알려 드리겠습니다.'
      }`,
      mitigation: [
        '- 출처가 분명하지 않은 문자나 이메일의 링크를 누르지 마시고, 전화·문자·이메일로 개인정보나 금융정보를 입력하라는 요구에 응하지 말아 주세요.',
        ...((given?.items ?? []).includes('PASSWORD')
          ? ['- 저희 사이트의 비밀번호를 즉시 변경해 주세요.']
          : []),
        '- 피해가 의심되면 아래의 담당 부서로 알려 주세요.',
      ].join('\n'),
      response: [
        ...(measures.length === 0 ? [`${PLACEHOLDER} 지금까지 한 대응조치]`] : measures),
        answers.remedy ??
          '피해가 발생했거나 의심되시면 아래의 담당 부서로 알려 주세요. 확인한 뒤 피해 구제 절차를 안내해 드리겠습니다.',
      ].join('\n'),
      contact,
      ...(maybe
        ? {
            followUp:
              '귀하의 개인정보가 실제로 유출되었는지 확인되면, 유출된 경우와 유출되지 않은 경우 모두 그 결과를 다시 알려 드리겠습니다.',
          }
        : {
            rights: [
              '이번 유출로 손해를 입으신 경우 아래의 방법으로 권리를 구제받으실 수 있습니다.',
              '- 손해배상 청구: 저희가 「개인정보 보호법」을 위반한 행위로 손해를 입으셨다면 저희에게 손해배상을 청구하실 수 있습니다(같은 법 제39조).',
              '- 분쟁조정 신청: 개인정보 분쟁조정위원회에 분쟁조정을 신청하실 수 있습니다(같은 법 제43조).',
            ].join('\n'),
          }),
      closing: maybe ? SITE : `개인정보가 유출된 데 대하여 사과드립니다.\n${SITE}`,
    },
  );
}

const required = (draft: Draft): string[] => {
  switch (draft.kind) {
    case 'FOLLOW_UP':
      return ['intro', draft.purpose === 'CORRECTION' ? 'correction' : 'update', 'contact'];
    case 'NOT_LEAKED':
      return ['intro', 'result', 'contact'];
    default:
      return [
        'intro',
        'leakedItems',
        'whenAndHow',
        'mitigation',
        'response',
        'contact',
        draft.kind === 'POSSIBILITY' ? 'followUp' : 'rights',
      ];
  }
};

const missingIn = (draft: Draft, blocks: Record<string, string>) =>
  ORDER.filter((id) => {
    const text = blocks[id] ?? '';
    return (required(draft).includes(id) && text.trim() === '') || text.includes(PLACEHOLDER);
  });

const mailVariants = (draft: Draft) =>
  Object.keys(draft.texts).filter((variant) => variant !== POSTING);

function textOf(draft: Draft, variant: string): Text {
  const text = draft.texts[variant]?.[LOCALE];
  if (text === undefined) throw fieldError('variant', '통지문의 대상을 선택해 주세요.');
  return text;
}

function render(draft: Draft, text: Text, posting: boolean): Api['MailPreview'] {
  const suffix = possible(draft) ? ' 가능성이 있는' : '';
  const body = Object.entries(text.blocks)
    .filter(([, value]) => value.trim() !== '')
    .map(([id, value]) => {
      const heading = HEADINGS[id];
      if (heading === undefined) return value;
      return `${suffix === '' ? heading : heading.replace('유출된', `유출${suffix}`)}\n${value}`;
    })
    .join('\n\n');
  const mail = {
    from: posting ? null : `${SITE} <noreply@example.org>`,
    subject: posting ? text.subject : `[${SITE}] ${text.subject}`,
    text: posting ? body : `${body}\n\n--\n이 이메일은 발신 전용입니다.`,
  };
  return { ...mail, hash: sha256(`${mail.subject}\n${mail.text}`) };
}

const mailHash = (draft: Draft) =>
  sha256(
    mailVariants(draft)
      .map((variant) => render(draft, textOf(draft, variant), false).hash)
      .join('\n'),
  );

/** 사고의 종류가 통지문을 작성한 뒤에 바뀌었는지 */
const kindChanged = (draft: Draft, incident: DraftIncident) =>
  draft.incidentKind !== incident.kind &&
  (draft.kind === 'BREACH' || draft.kind === 'POSSIBILITY'
    ? draft.kind !== incident.kind
    : incident.kind === 'BREACH');

/** 메일 경로의 이름 → 그 경로가 닿는 유출 대상 */
const CHANNEL_GROUPS: Record<string, Group> = {
  'form-mail': 'FORM_SUBMITTERS',
  'member-mail': 'MEMBERS',
  'comment-mail': 'GUEST_COMMENTERS',
};

/** 이 통지문이 잇는 통지를 이메일로 받은 사람이 있는 유출 대상 */
function previousGroups(draft: Draft, incident: DraftIncident): Group[] {
  if (draft.basisNoticeId === null || draft.kind === 'POSSIBILITY') return [];
  const basis = draft.basisNoticeId;
  const groups = incident.notices
    .filter((notice) => notice.id <= basis)
    .filter((notice) => draft.kind === 'FOLLOW_UP' || notice.kind === 'POSSIBILITY')
    .flatMap((notice) => CHANNEL_GROUPS[notice.channel] ?? []);
  return [...new Set(groups)];
}

function problemsOf(draft: Draft, incident: DraftIncident): string[] {
  const now = variantsOf(draft.kind, draft.answers, incident.affectedGroups);
  const uniqueLeaked = Object.values(draft.answers.leakedItems).some((given) =>
    given.items.some((item) => UNIQUE.includes(item)),
  );
  return [
    ...(kindChanged(draft, incident) ? ['kind'] : []),
    ...(draft.answers.incidentType === null ? ['type'] : []),
    ...([...now].sort().join() === [...mailVariants(draft)].sort().join() ? [] : ['groups']),
    ...(uniqueLeaked && incident.sensitiveOrUnique === 'NO' && draft.kind !== 'NOT_LEAKED'
      ? ['sensitive']
      : []),
    ...(mailVariants(draft).some(
      (variant) => missingIn(draft, textOf(draft, variant).blocks).length > 0,
    )
      ? ['missing']
      : []),
  ];
}

function kindChoices(incident: DraftIncident): Api['KindChoice'][] {
  if (incident.notices.length === 0) return [{ kind: incident.kind, purpose: null }];
  return [
    { kind: 'BREACH', purpose: null },
    { kind: 'POSSIBILITY', purpose: null },
    { kind: 'FOLLOW_UP', purpose: 'UPDATE' },
    { kind: 'FOLLOW_UP', purpose: 'CORRECTION' },
    ...(incident.notices.some((notice) => notice.kind === 'POSSIBILITY')
      ? [{ kind: 'NOT_LEAKED' as const, purpose: null }]
      : []),
  ];
}

export function draftView(draft: Draft | undefined, incident: DraftIncident): View {
  const last = incident.notices.at(-1);
  const known: Api['Known'] = {
    breachConfirmedAt: incident.breachConfirmedAt,
    contactKnown: true,
    groups: incident.affectedGroups,
    intrusionReported: incident.intrusionReportStatus === 'REPORTED',
    kindChoices: kindChoices(incident),
    knownAt: incident.knownAt,
    occurredNote: incident.occurredNote,
    officer: OFFICER,
    possible: incident.kind === 'POSSIBILITY',
    previousNotice: last === undefined ? null : { kind: last.kind, sentAt: last.sentAt },
    processorName: SITE,
    reported: incident.reportStatus === 'REPORTED',
    siteName: SITE,
  };
  const groupsWithoutMail = incident.affectedGroups.filter(
    (group) => !incident.notices.some((notice) => CHANNEL_GROUPS[notice.channel] === group),
  );
  const locales = [{ isDefault: true, label: '한국어', tag: LOCALE }];
  if (draft === undefined) {
    return {
      contactWarnings: [],
      draft: null,
      groupsWithoutMail,
      headings: {},
      known,
      locales,
      missing: [],
      outdated: [],
      postingStale: false,
      previousGroups: [],
      problems: [],
      sentBeforeLastEdit: 0,
      sentWithThisDraft: 0,
    };
  }
  const blocksOf = (find: (variant: string, text: Text) => string[]) =>
    Object.keys(draft.texts).flatMap((variant) => {
      const blocks = find(variant, textOf(draft, variant));
      return blocks.length === 0 ? [] : [{ blocks, locale: LOCALE, variant }];
    });
  const sent = incident.notices.filter(
    (notice) =>
      notice.variant !== 'OTHER' &&
      (draft.basisNoticeId === null || notice.id > draft.basisNoticeId),
  );
  return {
    contactWarnings: [],
    draft,
    groupsWithoutMail,
    headings: { [LOCALE]: HEADINGS },
    known,
    locales,
    missing: blocksOf((_, text) => missingIn(draft, text.blocks)),
    outdated: blocksOf((variant, text) => {
      if (variant === POSTING) return [];
      const now = generate(draft, incident, variant);
      return Object.keys(text.blocks).filter(
        (id) => !text.edited.includes(id) && text.blocks[id] !== now.blocks[id],
      );
    }),
    postingStale: draft.postingBuiltFrom !== null && draft.postingBuiltFrom !== mailHash(draft),
    previousGroups: previousGroups(draft, incident),
    problems: problemsOf(draft, incident),
    sentBeforeLastEdit: sent.filter((notice) => {
      const text = draft.texts[notice.variant]?.[LOCALE];
      if (text === undefined) return true;
      const plain = notice.channel === 'MANUAL' || notice.channel === 'POSTING';
      return render(draft, text, plain).text !== notice.contents[LOCALE]?.text;
    }).length,
    sentWithThisDraft: sent.length,
  };
}

/** 답이 바뀐 글: 고친 칸은 남긴다. 대상이 새로 나뉘면 대상마다 다른 칸은 새로 만든다 */
function rebuild(draft: Draft, incident: DraftIncident): Draft['texts'] {
  const old = mailVariants(draft)[0];
  const texts: Draft['texts'] = {};
  for (const variant of variantsOf(draft.kind, draft.answers, incident.affectedGroups)) {
    const moved = draft.texts[variant] === undefined;
    const before = draft.texts[moved ? (old ?? '') : variant]?.[LOCALE];
    const made = generate(draft, incident, variant);
    for (const id of before?.edited ?? []) {
      if (moved && PER_GROUP.includes(id)) continue;
      if (id === 'subject') made.subject = before?.subject ?? made.subject;
      else if (before?.blocks[id] !== undefined) made.blocks[id] = before.blocks[id];
      made.edited.push(id);
    }
    texts[variant] = { [LOCALE]: made };
  }
  const posting = draft.texts[POSTING];
  if (posting !== undefined) texts[POSTING] = posting;
  return texts;
}

function edit(
  draft: Draft,
  incident: DraftIncident,
  variant: string,
  subject: unknown,
  blocks: Record<string, string>,
  only?: readonly string[],
): void {
  const text = textOf(draft, variant);
  const made = generate(draft, incident, variant);
  const values = { ...(typeof subject === 'string' ? { subject } : {}), ...blocks };
  for (const [id, value] of Object.entries(values)) {
    if (only !== undefined && !only.includes(id)) continue;
    const next = value.trim();
    if (/https?:\/\/|www\./i.test(next)) {
      throw fieldError(
        id === 'subject' ? id : `blocks.${id}`,
        '통지문에는 링크를 넣을 수 없습니다. 주소 대신 찾아가는 방법을 글로 적어 주세요.',
      );
    }
    if (next === (id === 'subject' ? text.subject : text.blocks[id])) continue;
    if (id === 'subject') text.subject = next;
    else text.blocks[id] = next;
    text.edited = text.edited.filter((item) => item !== id);
    if (next !== (id === 'subject' ? made.subject : made.blocks[id])) text.edited.push(id);
  }
}

const nameOf = (value: unknown) => (typeof value === 'string' ? value : '');
const object = (value: unknown): Record<string, unknown> =>
  typeof value === 'object' && value !== null && !Array.isArray(value)
    ? (value as Record<string, unknown>)
    : {};

/** 통지문 API. 맡지 않는 주소면 null */
export function routeNoticeDraft(
  drafts: Map<number, Draft>,
  incident: DraftIncident,
  open: boolean,
  method: string,
  action: string,
  body: Record<string, unknown>,
): Reply | null {
  const draft = drafts.get(incident.id);
  const ok = () => ({ status: 200, body: draftView(drafts.get(incident.id), incident) });
  if (action === '' && method === 'GET') return ok();
  const variant = nameOf(body['variant']);
  if (action === 'preview' && method === 'POST') {
    if (draft === undefined) throw conflict('아직 통지문이 없습니다.');
    const stored = textOf(draft, variant);
    const entered: Text = {
      ...stored,
      subject: typeof body['subject'] === 'string' ? body['subject'] : stored.subject,
      blocks: { ...stored.blocks, ...(object(body['blocks']) as Record<string, string>) },
    };
    return {
      status: 200,
      body: {
        contactWarnings: [],
        draftVersion: draft.version,
        missing: missingIn(draft, entered.blocks),
        preview: render(draft, entered, variant === POSTING),
      } satisfies Api['TextPreview'],
    };
  }
  if (!open) throw conflict('종결한 사고의 통지문은 수정할 수 없습니다.');
  if ((body['version'] ?? undefined) !== draft?.version) {
    throw conflict('다른 곳에서 먼저 수정했습니다.');
  }
  const now = new Date().toISOString();
  if (action === 'start' && method === 'POST') {
    const chosen = kindChoices(incident).find(
      (choice) => choice.kind === body['kind'] && choice.purpose === (body['purpose'] ?? null),
    );
    if (chosen === undefined) throw fieldError('kind', '통지의 종류를 선택해 주세요.');
    const answers = { ...(draft?.answers ?? EMPTY), update: null, notLeakedHow: null };
    const fresh: Draft = {
      ...chosen,
      answers,
      basisNoticeId: incident.notices.at(-1)?.id ?? null,
      createdAt: now,
      incidentKind: incident.kind,
      languages: {},
      postingBuiltFrom: null,
      texts: {},
      updatedAt: now,
      updatedByName: '김관리',
      version: (draft?.version ?? 0) + 1,
    };
    fresh.texts = rebuild(fresh, incident);
    drafts.set(incident.id, fresh);
    return ok();
  }
  if (draft === undefined) throw conflict('아직 통지문이 없습니다.');
  if (action === 'test-send' && method === 'POST') return { status: 204 };
  const next = structuredClone(draft);
  if (action === 'answers' && method === 'PUT') {
    next.answers = { ...EMPTY, ...(object(body['answers']) as Partial<Answers>) };
    if (next.answers.incidentType === null) {
      throw fieldError('answers.incidentType', '어떤 사고인지 선택해 주세요.');
    }
    if (next.answers.measures.includes('NONE_YET') && next.answers.measures.length > 1) {
      throw fieldError(
        'answers.measures',
        '"아직 조치를 시작하지 못함"은 다른 조치와 함께 선택할 수 없습니다.',
      );
    }
    next.texts = rebuild(next, incident);
  } else if (action === 'texts' && method === 'PUT') {
    const blocks = object(body['blocks']) as Record<string, string>;
    edit(next, incident, variant, body['subject'], blocks);
    const shared = Array.isArray(body['alsoOtherGroups'])
      ? body['alsoOtherGroups'].map(String).filter((id) => !PER_GROUP.includes(id))
      : [];
    for (const other of mailVariants(next)) {
      if (shared.length > 0 && other !== variant && variant !== POSTING) {
        edit(next, incident, other, body['subject'], blocks, shared);
      }
    }
  } else if (action === 'regenerate' && method === 'POST') {
    const text = textOf(next, variant);
    const made = generate(next, incident, variant);
    const block = typeof body['block'] === 'string' ? body['block'] : null;
    if (block === null) next.texts[variant] = { [LOCALE]: made };
    else {
      text.edited = text.edited.filter((item) => item !== block);
      if (block === 'subject') text.subject = made.subject;
      else text.blocks[block] = made.blocks[block] ?? '';
    }
  } else if (action === 'posting' && method === 'POST') {
    next.texts[POSTING] = { [LOCALE]: generate(next, incident, POSTING) };
    next.postingBuiltFrom = mailHash(next);
  } else {
    return null;
  }
  next.version += 1;
  next.updatedAt = now;
  drafts.set(incident.id, next);
  return ok();
}

/** 메일 경로의 미리보기: 그 유출 대상에게 나갈 이메일. 통지문이 없으면 null */
export function channelNotice(
  draft: Draft | undefined,
  incident: DraftIncident,
  group: Group,
  count: number,
): Api['ChannelPreview'] | null {
  if (draft === undefined) return null;
  const variant = draft.texts[ALL] === undefined ? group : ALL;
  const text = draft.texts[variant]?.[LOCALE];
  const mail = text === undefined ? [] : [{ locale: LOCALE, preview: render(draft, text, false) }];
  return {
    byLocale: [{ count, locale: LOCALE }],
    draftVersion: draft.version,
    excludedCount: 0,
    excludedReason: null,
    alreadyNoticedCount: 0,
    forgottenFailureCount: 0,
    withoutPreviousCount: 0,
    kind: draft.kind,
    mail,
    missing: draftView(draft, incident).missing,
    outdated: draftView(draft, incident).outdated,
    previewHash: sha256(mail.map((item) => item.preview.hash).join('\n')),
    problems: [...problemsOf(draft, incident), ...(text === undefined ? ['group'] : [])],
    purpose: draft.purpose,
  };
}

type Written = Pick<Notice, 'contentHash' | 'contents' | 'kind' | 'purpose' | 'variant'>;

const stale = () =>
  new Problem(
    409,
    'preview-stale',
    '통지문이 수정되어 확인한 내용과 다릅니다. 아무것도 발송하지 않았습니다. 새 미리보기를 확인한 뒤 다시 발송해 주세요.',
  );

/** 메일 경로로 보낼 글: 확인한 버전·해시·받는 사람 수와 다르면 막는다 */
export function sendingText(
  draft: Draft | undefined,
  incident: DraftIncident,
  group: Group,
  count: number,
  body: Record<string, unknown>,
): Written {
  if (draft === undefined) throw fieldError('draft', '아직 통지문이 없습니다.');
  const notice = channelNotice(draft, incident, group, count);
  if (
    notice === null ||
    body['draftVersion'] !== draft.version ||
    body['previewHash'] !== notice.previewHash
  ) {
    throw stale();
  }
  if (notice.problems.length > 0) throw fieldError('draft', '통지문을 먼저 완성해 주세요.');
  if (JSON.stringify(body['expectedCounts']) !== JSON.stringify(notice.byLocale)) {
    throw new Problem(
      409,
      'recipients-changed',
      '확인하는 동안 받는 사람의 수가 변경되었습니다. 아무것도 발송하지 않았습니다. 새 수를 확인한 뒤 다시 발송해 주세요.',
    );
  }
  const contents = Object.fromEntries(
    notice.mail.map((mail) => [
      mail.locale,
      { subject: mail.preview.subject, text: mail.preview.text },
    ]),
  );
  return {
    contentHash: notice.previewHash,
    contents,
    kind: draft.kind,
    purpose: draft.purpose,
    variant: draft.texts[ALL] === undefined ? group : ALL,
  };
}

/** 직접 알림·게시의 글: 통지문의 글이거나 화면에 붙여 넣은 다른 글 */
export function manualText(
  draft: Draft | undefined,
  posting: boolean,
  body: Record<string, unknown>,
): Written {
  if (body['source'] === 'OTHER') {
    const kind = (['BREACH', 'POSSIBILITY', 'FOLLOW_UP', 'NOT_LEAKED'] as const).find(
      (value) => value === body['kind'],
    );
    if (kind === undefined) throw fieldError('kind', '통지의 종류를 선택해 주세요.');
    const text = typeof body['text'] === 'string' ? body['text'].trim() : '';
    if (text === '') throw fieldError('text', '정보주체에게 알린 글을 입력해 주세요.');
    return {
      contentHash: sha256(text),
      contents: { '': { subject: null, text } },
      kind,
      purpose: (['UPDATE', 'CORRECTION'] as const).find((v) => v === body['purpose']) ?? null,
      variant: 'OTHER',
    };
  }
  if (body['source'] !== 'DRAFT') {
    throw fieldError('source', '정보주체에게 어느 글로 알렸는지 선택해 주세요.');
  }
  if (draft === undefined) throw fieldError('source', '아직 통지문이 없습니다.');
  if (body['draftVersion'] !== draft.version) throw stale();
  const variant = posting ? POSTING : nameOf(body['variant']);
  const text = draft.texts[variant]?.[LOCALE];
  if (text === undefined) {
    throw posting
      ? fieldError('source', '아직 홈페이지 게시문이 없습니다.')
      : fieldError('variant', '어느 유출 대상에게 쓴 통지문인지 선택해 주세요.');
  }
  if (missingIn(draft, text.blocks).length > 0) {
    throw fieldError('source', '통지문에 채우지 않은 항목이 있습니다.');
  }
  const written = render(draft, text, true);
  return {
    contentHash: written.hash,
    contents: { [LOCALE]: { subject: written.subject, text: written.text } },
    kind: draft.kind,
    purpose: draft.purpose,
    variant,
  };
}
