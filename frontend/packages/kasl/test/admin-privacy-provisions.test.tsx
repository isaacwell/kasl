// @vitest-environment jsdom
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { PrivacyProvision, ProvisionProfile } from '../src/admin/privacy/provisions-api.ts';
import {
  ME,
  asksBeforeUnload,
  createBackend,
  heading,
  heldRoute,
  json,
  loadingShown,
  me,
  mountApp,
  problem,
  refusedFirst,
  retryInDialog,
  actionFinished,
} from './admin-fixtures.tsx';
import { unmountAll } from './mounted.ts';
import { descriptionOf } from './visible-helpers.ts';

/*
 * 제공 기록·대장: 근거별 필수 입력, 공공기관만 쓸 수 있는 호(KASL은 공공기관을 지원하지 않아 선택지에 없다).
 * 날짜는 시계를 2026-12-06(한국 시간)으로 고정해 본다(타이머는 그대로 둔다).
 */

const PROFILE = 'GET /api/admin/privacy-provisions/profile';
const LIST = 'GET /api/admin/privacy-provisions?page=1&size=20';
const CREATE = 'POST /api/admin/privacy-provisions';
const DETAIL = 'GET /api/admin/privacy-provisions/2';
const UPDATE = 'PUT /api/admin/privacy-provisions/2';

type BasisLine = ProvisionProfile['bases'][number];

/** 서버 프로필의 근거 줄(`ProvisionLedgerController.profile`과 같은 모양) */
const line = (
  article: BasisLine['article'],
  item: number | null,
  fields: Partial<BasisLine> = {},
): BasisLine => ({
  article,
  item,
  publicOnly: false,
  contract: false,
  selectable: true,
  listOnly: article === 'A17_1_1' || article === 'A17_1_2' || article === 'A17_4',
  noteRequired: (article === 'A18_2' || article === 'A17_1_2') && item === 2,
  judgementFields: [],
  ...fields,
});

const profile = (): ProvisionProfile => ({
  today: '2026-12-06',
  retentionYears: 3,
  consentKinds: ['member'],
  bases: [
    line('WARRANT', null),
    line('A17_1_1', null),
    line('A17_1_2', 2),
    line('A17_1_2', 3, { publicOnly: true, selectable: false }),
    line('A17_1_2', 4, { contract: true, selectable: false }),
    line('A17_1_2', 5),
    line('A17_1_2', 6, { judgementFields: ['legitimateInterest'] }),
    line('A17_1_2', 7),
    line('A17_4', null, {
      judgementFields: ['relevance', 'predictability', 'harm', 'safeguards'],
    }),
    ...[1, 2, 3, 5, 6, 7, 8, 9, 10].map((item) => {
      const publicOnly = item >= 5 && item <= 9;
      return line('A18_2', item, { publicOnly, selectable: !publicOnly });
    }),
  ],
});

const provision = (overrides: Partial<PrivacyProvision> = {}): PrivacyProvision => ({
  id: 2,
  holdId: null,
  requestedOn: null,
  requester: null,
  useType: 'PURPOSE_OUT_USE',
  status: 'PROVIDED',
  requestType: null,
  recipientOrg: '시험시 보건소',
  recipientContact: null,
  purpose: '감염병 역학조사',
  basisArticle: 'A18_2',
  basisItem: 10,
  basisJudgement: {},
  legalBasisNote: null,
  recipientId: null,
  recipientRevision: null,
  items: '방문 기록 (12명)',
  providedOn: '2026-11-20',
  periodNote: null,
  form: null,
  limitationRequest: '역학조사 목적 외 이용 금지',
  scopes: [
    {
      id: 21,
      method: 'UNLISTED',
      subjectType: null,
      subjectRefs: [],
      condition: {},
      conditionSummary: null,
      asOf: null,
      description: '행사 참가자',
      sourceLocation: '총무팀 문서함',
      countAtRecord: 12,
      countNow: 0,
    },
  ],
  seriesOf: null,
  visibility: 'SHOWN',
  hiddenBasis: null,
  choiceReason: '공중위생',
  createdByName: '김관리',
  createdAt: '2026-11-20T01:00:00Z',
  updatedByName: null,
  updatedAt: null,
  version: 3,
  ...overrides,
});

const page = <T,>(items: T[]) => ({
  items,
  page: 1,
  size: 20,
  totalItems: items.length,
  totalPages: 1,
});

const admin = () =>
  me({
    superAdminFeatures: [{ key: 'privacy-provisions', label: '제공 기록·대장' }],
  });

const KINDS = 'GET /api/admin/data-subjects/kinds?context=provisions';
const PREVIEW = 'POST /api/admin/data-subjects/group-preview';
const kinds = () => ({
  items: [
    {
      type: 'member',
      label: '회원',
      canGroup: true,
      groupFields: [
        {
          name: 'status',
          label: '상태',
          kind: 'select',
          options: [{ value: 'ACTIVE', label: '활성' }],
        },
      ],
    },
  ],
});

const RECIPIENTS = 'GET /api/admin/privacy-provisions/recipients';

const routes = () => ({
  [ME]: () => json(200, admin()),
  [PROFILE]: () => json(200, profile()),
  [RECIPIENTS]: () => json(200, []),
  [KINDS]: () => json(200, kinds()),
  [LIST]: () =>
    json(
      200,
      page([
        provision({
          id: 1,
          useType: 'THIRD_PARTY',
          recipientOrg: '시험시 복지정책과',
          basisItem: 2,
        }),
        provision(),
      ]),
    ),
});

const notice = async () => within(await screen.findByRole('region', { name: '알림' }));

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date('2026-12-06T03:00:00Z'));
  vi.stubGlobal('scrollTo', vi.fn());
});

afterEach(() => {
  // mount()로 띄운 앱을 먼저 내린다(DOM을 비우기 전에, mounted.ts)
  unmountAll();
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

describe('제공 대장 목록', () => {
  it('기록을 행으로 보이고, 게재 칸은 없다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/privacy-provisions');
    await heading('제공 기록·대장');

    const table = within(await screen.findByRole('table', { name: /제공 대장/ }));
    expect(table.getByRole('rowheader', { name: '제공 기록 1번' })).toBeDefined();
    expect(table.getByRole('rowheader', { name: '제공 기록 2번' })).toBeDefined();
    expect(screen.queryByText(/게재/)).toBeNull();
  });

  it('종류의 이름을 받지 못하면 구역의 대상에 내부 키만 보이지 않고 그렇다고 알린다', async () => {
    const picked: PrivacyProvision['scopes'][number] = {
      id: 31,
      method: 'PICKED',
      subjectType: 'member',
      subjectRefs: ['member:1', 'member:2'],
      condition: {},
      conditionSummary: null,
      asOf: null,
      description: null,
      sourceLocation: null,
      countAtRecord: 2,
      countNow: 2,
    };
    const backend = createBackend({
      ...routes(),
      [KINDS]: () => json(500, {}),
      [LIST]: () => json(200, page([provision({ scopes: [picked] })])),
    });
    mountApp(backend.client, '/privacy-provisions');
    await heading('제공 기록·대장');
    const table = within(await screen.findByRole('table', { name: /제공 대장/ }));
    expect(await table.findByText(/이름을 불러오지 못한 항목\(member\)/)).toBeDefined();
  });

  it('대장이 왜 필요한지(열람 요구에 답할 때) 보인다', async () => {
    const backend = createBackend({ ...routes(), [LIST]: () => json(200, page([])) });
    mountApp(backend.client, '/privacy-provisions');
    await heading('제공 기록·대장');

    expect(
      screen.getByText(
        '정보주체가 열람을 요구하면 그 사람에게 제3자 제공 현황을 알려야 합니다. 제공할 때마다 이 대장에 기록해 두면 답할 수 있습니다.',
      ),
    ).toBeDefined();
    expect(screen.getByRole('button', { name: '대장 기록의 관련 법령' })).toBeDefined();
    expect(screen.getByText('「개인정보 보호법 시행령」 제41조 ① 제4호')).toBeDefined();
    expect(await screen.findByText('아직 제공 기록이 없습니다.')).toBeDefined();
  });

  it('내려받을 기간의 두 칸을 비우면 두 칸의 오류를 한 번에 보인다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/privacy-provisions');
    await heading('제공 기록·대장');
    fireEvent.click(screen.getByRole('button', { name: '대장 다운로드' }));
    const element = await screen.findByRole('dialog', { name: '대장 다운로드' });
    const part = within(element);
    const dates = [...element.querySelectorAll<HTMLInputElement>('input[type="date"]')];
    expect(dates).toHaveLength(2);
    for (const date of dates) fireEvent.change(date, { target: { value: '' } });
    fireEvent.click(part.getByRole('button', { name: '대장 다운로드' }));
    expect(dates.map((date) => date.getAttribute('aria-invalid'))).toEqual(['true', 'true']);
    expect(document.activeElement).toBe(dates[0]);
  });

  it('대장 내려받기는 사유를 묻고, 사유를 주소에 실어 보낸다', async () => {
    const download = vi.fn(
      () =>
        new Response('id\r\n', {
          status: 200,
          headers: {
            'Content-Type': 'text/csv',
            'Content-Disposition': 'attachment; filename="privacy-provisions.csv"',
          },
        }),
    );
    const exportKey =
      'GET /api/admin/privacy-provisions/export?from=2025-12-07&to=2026-12-06&reason=%EC%A0%95%EA%B8%B0+%EC%A0%90%EA%B2%80';
    const backend = createBackend({ ...routes(), [exportKey]: refusedFirst(download) });
    vi.stubGlobal(
      'URL',
      Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:x'), revokeObjectURL: vi.fn() }),
    );
    mountApp(backend.client, '/privacy-provisions');
    await heading('제공 기록·대장');

    fireEvent.click(screen.getByRole('button', { name: '대장 다운로드' }));
    const dialog = within(await screen.findByRole('dialog', { name: '대장 다운로드' }));
    fireEvent.click(dialog.getByRole('button', { name: '대장 다운로드' }));
    expect(await dialog.findByText(/^사유를/)).toBeDefined();
    expect(backend.count(exportKey)).toBe(0);

    fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), {
      target: { value: '정기 점검' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '대장 다운로드' }));
    await retryInDialog('대장 다운로드');
    expect(
      await (await notice()).findByText('privacy-provisions.csv 파일을 다운로드했습니다.'),
    ).toBeDefined();
    expect(download).toHaveBeenCalledTimes(1);
  });
});

describe('제공 기록 등록', () => {
  const form = () => within(screen.getByRole('main'));

  it('라디오는 기본값 없이 시작하고, 비운 필수 칸에 오류를 보이며 보내지 않는다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/privacy-provisions/new');
    await heading('제공 기록 등록');

    // 무엇을 적는지부터 고른다. 고르기 전에는 다른 칸이 없다
    const entry = form().getByRole('radiogroup', { name: /무엇을 기록하나요/ });
    expect(within(entry).queryAllByRole('radio', { checked: true })).toHaveLength(0);
    expect(form().queryByRole('radiogroup', { name: /이용·제공의 구분/ })).toBeNull();
    fireEvent.click(form().getByRole('button', { name: '대장에 기록' }));
    expect(entry.getAttribute('aria-invalid')).toBe('true');
    expect(backend.count(CREATE)).toBe(0);

    fireEvent.click(within(entry).getByRole('radio', { name: '그 밖의 목적 외 이용·제공' }));
    expect(form().queryByRole('radiogroup', { name: /요청의 종류/ })).toBeNull();
    for (const name of [/이용·제공의 구분/, /처리/, /법적 근거/]) {
      const group = form().getByRole('radiogroup', { name });
      expect(within(group).queryAllByRole('radio', { checked: true })).toHaveLength(0);
    }
    fireEvent.click(form().getByRole('button', { name: '대장에 기록' }));

    const useType = form().getByRole('radiogroup', { name: /이용·제공의 구분/ });
    expect(useType.getAttribute('aria-invalid')).toBe('true');
    await waitFor(() => {
      expect(document.activeElement).toBe(within(useType).getAllByRole('radio')[0]);
    });
    expect(form().getByText('이용한 부서나 제공받는 기관을 입력해 주세요.')).toBeDefined();
    expect(
      form().getByText(/법적 근거\(「개인정보 보호법」 제18조 제2항의 호\)를 선택해 주세요/),
    ).toBeDefined();
    expect(form().getByText('대상 정보주체를 하나 이상 추가해 주세요.')).toBeDefined();
    expect(backend.count(CREATE)).toBe(0);
  });

  it('임의제출은 근거 조문이, 제공했으면 제공한 날·제한 조치·본인 열람의 선택이 필수다', async () => {
    const backend = createBackend({
      ...routes(),
      [CREATE]: () => json(201, provision({ id: 9 })),
      'GET /api/admin/privacy-provisions/9': () => json(200, provision({ id: 9 })),
    });
    mountApp(backend.client, '/privacy-provisions/new');
    await heading('제공 기록 등록');

    fireEvent.click(form().getByRole('radio', { name: '수사기관의 요청' }));
    fireEvent.click(form().getByRole('radio', { name: '제3자 제공' }));
    fireEvent.click(form().getByRole('radio', { name: '임의제출' }));
    expect(form().getByText('임의제출은 근거가 있어야 제공할 수 있습니다')).toBeDefined();
    fireEvent.click(form().getByRole('radio', { name: '제공(이용)함' }));
    fireEvent.change(form().getByRole('textbox', { name: /이용 부서·제공받는 기관/ }), {
      target: { value: '시험경찰서 수사과' },
    });
    fireEvent.change(form().getByRole('textbox', { name: /^목적/ }), {
      target: { value: '수사' },
    });
    fireEvent.click(form().getByRole('radio', { name: /제2호\(다른 법률의 특별한 규정\)/ }));
    fireEvent.change(form().getByRole('textbox', { name: /항목과 범위/ }), {
      target: { value: '글 3건' },
    });
    fireEvent.click(form().getByRole('button', { name: '대장에 기록' }));

    expect(
      await form().findByText(
        '근거 조문을 입력해 주세요. 임의제출이거나 다른 법률의 특별한 규정이 근거이면 꼭 입력합니다.',
      ),
    ).toBeDefined();
    expect(
      form().getByText('제공(이용)한 날을 오늘이거나 그 전의 날로 입력해 주세요.'),
    ).toBeDefined();
    expect(
      form().getByText(
        '받는 자에게 요청한 이용 제한이나 안전성 확보 조치를 입력해 주세요(「개인정보 보호법」 제18조 제5항).',
      ),
    ).toBeDefined();
    const visibility = form().getByRole('radiogroup', {
      name: /본인이 열람을 요구할 때 표시 여부/,
    });
    expect(visibility.getAttribute('aria-invalid')).toBe('true');
    expect(backend.count(CREATE)).toBe(0);

    fireEvent.change(form().getByRole('textbox', { name: /근거 조문/ }), {
      target: { value: '통신비밀보호법 제13조' },
    });
    fireEvent.change(form().getByLabelText(/제공\(이용\)한 날/), {
      target: { value: '2026-12-05' },
    });
    fireEvent.change(form().getByRole('textbox', { name: /제한·안전 조치/ }), {
      target: { value: '수사 목적 외 이용 금지를 문서로 요청' },
    });
    fireEvent.click(form().getByRole('button', { name: '대상 정보주체 추가' }));
    const scope = within(form().getByRole('group', { name: '대상 정보주체 1' }));
    fireEvent.click(scope.getByRole('radio', { name: '사이트 기록 밖의 사람' }));
    fireEvent.change(scope.getByRole('textbox', { name: /누구인지/ }), {
      target: { value: '현장 참가자' },
    });
    fireEvent.change(scope.getByRole('textbox', { name: /원본 명단이 있는 곳/ }), {
      target: { value: '총무팀 문서함' },
    });
    fireEvent.change(scope.getByRole('textbox', { name: /대략의 인원/ }), {
      target: { value: '30' },
    });
    fireEvent.click(within(visibility).getByRole('radio', { name: '숨김' }));
    fireEvent.change(form().getByRole('textbox', { name: /숨기는 법적 근거/ }), {
      target: { value: '수사기관의 비밀유지 요청' },
    });
    fireEvent.change(form().getByRole('textbox', { name: /선택한 사유/ }), {
      target: { value: '수사 중' },
    });
    fireEvent.click(form().getByRole('button', { name: '대장에 기록' }));

    await heading('제공 기록 9번');
    expect(backend.bodyOf(CREATE)).toMatchObject({
      useType: 'THIRD_PARTY',
      status: 'PROVIDED',
      requestType: 'VOLUNTARY',
      basisArticle: 'A18_2',
      basisItem: 2,
      legalBasisNote: '통신비밀보호법 제13조',
      providedOn: '2026-12-05',
      limitationRequest: '수사 목적 외 이용 금지를 문서로 요청',
      scopes: [
        {
          method: 'UNLISTED',
          description: '현장 참가자',
          sourceLocation: '총무팀 문서함',
          approxCount: 30,
        },
      ],
      visibility: 'HIDDEN',
      hiddenBasis: '수사기관의 비밀유지 요청',
      choiceReason: '수사 중',
      version: 0,
    });
  });

  it('제5호부터 제9호는 목록에 없고 이유가 목록의 설명으로 읽히며, 임의제출에 7호를 쓸 수 없다고 알린다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/privacy-provisions/new');
    await heading('제공 기록 등록');

    fireEvent.click(form().getByRole('radio', { name: '그 밖의 목적 외 이용·제공' }));
    const group = form().getByRole('radiogroup', { name: /법적 근거/ });
    const radios = within(group).getAllByRole<HTMLInputElement>('radio');
    expect(radios.map((radio) => radio.value)).toEqual(['1', '2', '3', '10']);
    expect(
      radios.filter((radio) => radio.disabled || radio.getAttribute('aria-disabled') !== null),
    ).toEqual([]);
    expect(descriptionOf(group)).toContain(
      '제5호부터 제9호까지는 공공기관에만 적용되어 목록에 없습니다(제4호는 삭제된 호입니다). 요청서가 목록에 없는 호를 들었더라도 실제로 해당하는 호가 있을 때만 이용하거나 제공합니다.',
    );

    fireEvent.click(form().getByRole('radio', { name: '수사기관의 요청' }));
    fireEvent.click(form().getByRole('radio', { name: '임의제출' }));
    expect(
      form().getByText(
        /7호\(범죄 수사\)는 공공기관에만 적용되어 이 사이트는 근거로 사용할 수 없습니다\. 요청서가 7호를 들었더라도 .* 없으면 영장을 요구하거나 거절합니다\./,
      ),
    ).toBeDefined();
  });

  it('영장이면 근거가 영장으로 정해지고 제한 조치는 고를 수 있으며, 서버의 칸 오류를 그 칸에 붙인다', async () => {
    const backend = createBackend({
      ...routes(),
      [CREATE]: () =>
        problem(400, 'validation', {
          errors: [{ field: 'recipientOrg', message: '서버: 받는 곳을 확인해 주세요.' }],
        }),
    });
    mountApp(backend.client, '/privacy-provisions/new');
    await heading('제공 기록 등록');

    fireEvent.click(form().getByRole('radio', { name: '수사기관의 요청' }));
    fireEvent.click(form().getByRole('radio', { name: '제3자 제공' }));
    fireEvent.click(form().getByRole('radio', { name: '영장' }));
    expect(
      form().getByText('영장에 따라 제공한 자료는 수사기관이 본인에게 알립니다.'),
    ).toBeDefined();
    expect(form().getByText('「형사소송법」 제219조, 제106조 ④')).toBeDefined();
    expect(form().queryByRole('radiogroup', { name: /법적 근거/ })).toBeNull();
    fireEvent.click(form().getByRole('radio', { name: '제공(이용)함' }));
    fireEvent.change(form().getByRole('textbox', { name: /이용 부서·제공받는 기관/ }), {
      target: { value: '시험경찰서' },
    });
    fireEvent.change(form().getByRole('textbox', { name: /^목적/ }), {
      target: { value: '수사' },
    });
    fireEvent.change(form().getByRole('textbox', { name: /항목과 범위/ }), {
      target: { value: '글 3건' },
    });
    fireEvent.change(form().getByLabelText(/제공\(이용\)한 날/), {
      target: { value: '2026-12-01' },
    });
    fireEvent.click(form().getByRole('button', { name: '대상 정보주체 추가' }));
    const scope = within(form().getByRole('group', { name: '대상 정보주체 1' }));
    fireEvent.click(scope.getByRole('radio', { name: '사이트 기록 밖의 사람' }));
    fireEvent.change(scope.getByRole('textbox', { name: /누구인지/ }), {
      target: { value: '현장 참가자' },
    });
    fireEvent.change(scope.getByRole('textbox', { name: /원본 명단이 있는 곳/ }), {
      target: { value: '총무팀 문서함' },
    });
    fireEvent.click(form().getByRole('radio', { name: '표시' }));
    fireEvent.change(form().getByRole('textbox', { name: /선택한 사유/ }), {
      target: { value: '영장의 범위' },
    });
    fireEvent.click(form().getByRole('button', { name: '대장에 기록' }));

    expect(await form().findByText('서버: 받는 곳을 확인해 주세요.')).toBeDefined();
    expect(backend.bodyOf(CREATE)).toMatchObject({
      requestType: 'WARRANT',
      basisArticle: 'WARRANT',
      basisItem: null,
      limitationRequest: null,
    });
  });

  it.each([
    ['거절함', 'REFUSED'],
    ['영장을 요구함', 'WARRANT_REQUESTED'],
  ])('%s이면 법적 근거를 묻지 않고, 앞서 고른 근거도 보내지 않는다', async (name, status) => {
    const backend = createBackend({
      ...routes(),
      [CREATE]: () =>
        json(201, provision({ id: 9, status: 'REFUSED', basisArticle: null, basisItem: null })),
      'GET /api/admin/privacy-provisions/9': () =>
        json(
          200,
          provision({
            id: 9,
            status: 'REFUSED',
            basisArticle: null,
            basisItem: null,
            legalBasisNote: null,
          }),
        ),
    });
    mountApp(backend.client, '/privacy-provisions/new');
    await heading('제공 기록 등록');

    fireEvent.click(form().getByRole('radio', { name: '수사기관의 요청' }));
    fireEvent.click(form().getByRole('radio', { name: '제3자 제공' }));
    fireEvent.click(form().getByRole('radio', { name: '임의제출' }));
    fireEvent.click(form().getByRole('radio', { name: /제2호\(다른 법률의 특별한 규정\)/ }));
    fireEvent.change(form().getByRole('textbox', { name: /근거 조문/ }), {
      target: { value: '테스트법 제1조' },
    });
    fireEvent.click(form().getByRole('radio', { name }));
    expect(form().queryByRole('radiogroup', { name: /법적 근거/ })).toBeNull();
    expect(form().queryByRole('textbox', { name: /근거 조문/ })).toBeNull();
    expect(form().getByText(/제공하지 않았으므로 법적 근거를 선택하지 않습니다/)).toBeDefined();
    expect(form().queryByText(/요청을 받아 제공했습니다/)).toBeNull();
    fireEvent.change(form().getByRole('textbox', { name: /이용 부서·제공받는 기관/ }), {
      target: { value: '시험경찰서' },
    });
    fireEvent.change(form().getByRole('textbox', { name: /^목적/ }), { target: { value: '수사' } });
    fireEvent.change(form().getByRole('textbox', { name: /항목과 범위/ }), {
      target: { value: '글 3건' },
    });
    fireEvent.click(form().getByRole('button', { name: '대상 정보주체 추가' }));
    const scope = within(form().getByRole('group', { name: '대상 정보주체 1' }));
    fireEvent.click(scope.getByRole('radio', { name: '사이트 기록 밖의 사람' }));
    fireEvent.change(scope.getByRole('textbox', { name: /누구인지/ }), {
      target: { value: '현장 참가자' },
    });
    fireEvent.change(scope.getByRole('textbox', { name: /원본 명단이 있는 곳/ }), {
      target: { value: '총무팀 문서함' },
    });
    fireEvent.click(form().getByRole('button', { name: '대장에 기록' }));

    await heading('제공 기록 9번');
    expect(backend.bodyOf(CREATE)).toMatchObject({
      status,
      requestType: 'VOLUNTARY',
      basisArticle: null,
      basisItem: null,
      legalBasisNote: null,
    });
  });

  it('"영장을 요구함"은 임의제출 요청에만 보이고, 고른 뒤 다른 종류로 바꾸면 고르지 않은 것이 된다', async () => {
    mountApp(createBackend(routes()).client, '/privacy-provisions/new');
    await heading('제공 기록 등록');
    const statuses = () =>
      within(form().getByRole('radiogroup', { name: /^처리/ }))
        .getAllByRole<HTMLInputElement>('radio')
        .map((radio) => `${radio.value}${radio.checked ? ' 선택' : ''}`);

    fireEvent.click(form().getByRole('radio', { name: '그 밖의 목적 외 이용·제공' }));
    expect(statuses()).toEqual(['PROVIDED', 'REFUSED']);

    fireEvent.click(form().getByRole('radio', { name: '수사기관의 요청' }));
    fireEvent.click(form().getByRole('radio', { name: '임의제출' }));
    fireEvent.click(form().getByRole('radio', { name: '영장을 요구함' }));
    expect(statuses()).toEqual(['PROVIDED', 'WARRANT_REQUESTED 선택', 'REFUSED']);

    fireEvent.click(form().getByRole('radio', { name: '영장' }));
    expect(statuses()).toEqual(['PROVIDED', 'REFUSED']);
  });

  it('칸을 고치면 그 칸의 오류만 사라지고, 대상 정보주체는 고친 구역의 오류만 사라진다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/privacy-provisions/new');
    await heading('제공 기록 등록');
    fireEvent.click(form().getByRole('radio', { name: '그 밖의 목적 외 이용·제공' }));
    const add = form().getByRole('button', { name: '대상 정보주체 추가' });
    fireEvent.click(add);
    fireEvent.click(add);
    fireEvent.click(form().getByRole('button', { name: '대장에 기록' }));
    const invalid = (group: HTMLElement) => group.getAttribute('aria-invalid') === 'true';
    const useType = form().getByRole('radiogroup', { name: /이용·제공의 구분/ });
    const status = form().getByRole('radiogroup', { name: /처리/ });
    const methods = [1, 2].map((number) =>
      within(form().getByRole('group', { name: `대상 정보주체 ${String(number)}` })).getByRole(
        'radiogroup',
      ),
    );
    expect([useType, status, ...methods].map(invalid)).toEqual([true, true, true, true]);

    fireEvent.click(within(useType).getByRole('radio', { name: '목적 외 이용' }));
    fireEvent.click(
      within(methods[0] as HTMLElement).getByRole('radio', { name: '사이트 기록 밖의 사람' }),
    );
    expect([useType, status, ...methods].map(invalid)).toEqual([false, true, false, true]);
  });
});

describe('제공 기록 상세', () => {
  const main = () => within(screen.getByRole('main'));

  it('적은 내용을 읽기 전용으로 보이고 법적 보류 화면으로 잇는다. 수정 화면은 고친 내용을 버전과 함께 보내고 상세로 돌아온다', async () => {
    const warrant = provision({
      holdId: 1,
      requestType: 'WARRANT',
      basisArticle: 'WARRANT',
      basisItem: null,
      useType: 'THIRD_PARTY',
      recipientOrg: '시험경찰서 수사과',
      limitationRequest: null,
    });
    const backend = createBackend({
      ...routes(),
      [DETAIL]: () => json(200, warrant),
      [UPDATE]: () => json(200, { ...warrant, purpose: '수사 협조', version: 4 }),
    });
    mountApp(backend.client, '/privacy-provisions/2');
    await heading('제공 기록 2번');

    expect(main().getByText('법적 보류에 이어진 기록입니다')).toBeDefined();
    expect(main().getByRole('link', { name: '법적 보류 화면으로' }).getAttribute('href')).toBe(
      '/manage-7f3a/retention-holds/1',
    );
    const record = within(screen.getByRole('region', { name: '대장에 기록한 내용' }));
    expect(record.getByText('시험경찰서 수사과')).toBeDefined();
    expect(record.getAllByText('영장').length).toBeGreaterThan(0);
    expect(main().queryByRole('textbox')).toBeNull();

    fireEvent.click(record.getByRole('link', { name: '수정' }));
    await heading('제공 기록 2번 수정');
    expect(asksBeforeUnload()).toBe(false);
    fireEvent.change(main().getByRole('textbox', { name: /^목적/ }), {
      target: { value: '수사 협조' },
    });
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(main().getByRole('button', { name: '수정 내용 저장' }));
    expect(main().getByText('수정 사유를 입력해 주세요. 감사 로그에 남습니다.')).toBeDefined();
    expect(backend.count(UPDATE)).toBe(0);
    fireEvent.change(main().getByRole('textbox', { name: /수정 사유/ }), {
      target: { value: '목적 문구 정정' },
    });
    fireEvent.click(main().getByRole('button', { name: '수정 내용 저장' }));
    await heading('제공 기록 2번');
    expect(await screen.findByText('제공 기록 2번을 수정했습니다.')).toBeDefined();
    expect(backend.bodyOf(UPDATE)).toMatchObject({
      reason: '목적 문구 정정',
      scopes: [{ id: 21, method: 'UNLISTED', description: '행사 참가자', approxCount: 12 }],
      purpose: '수사 협조',
      requestType: 'WARRANT',
      basisArticle: 'WARRANT',
      version: 3,
    });
  });
});

describe('대상 정보주체', () => {
  const main = () => within(screen.getByRole('main'));
  const rebuildKey = 'POST /api/admin/privacy-provisions/2/scopes/31/rebuild';
  const groupScope = {
    id: 31,
    method: 'GROUP' as const,
    subjectType: 'member',
    subjectRefs: [],
    condition: { status: 'ACTIVE' },
    conditionSummary: '회원(상태 활성), 2026-11-20 기준',
    asOf: '2026-11-20',
    description: null,
    sourceLocation: null,
    countAtRecord: 120,
    countNow: 117,
  };

  /** 필수 칸을 채운 목적 외 이용(거절해 근거가 없다) */
  const fillBasics = () => {
    fireEvent.click(main().getByRole('radio', { name: '그 밖의 목적 외 이용·제공' }));
    fireEvent.click(main().getByRole('radio', { name: '목적 외 이용' }));
    fireEvent.click(main().getByRole('radio', { name: '거절함' }));
    fireEvent.change(main().getByRole('textbox', { name: /이용 부서·제공받는 기관/ }), {
      target: { value: '시험시 보건소' },
    });
    fireEvent.change(main().getByRole('textbox', { name: /^목적/ }), {
      target: { value: '역학조사' },
    });
    fireEvent.change(main().getByRole('textbox', { name: /항목과 범위/ }), {
      target: { value: '방문 기록' },
    });
  };

  it('구역의 방법은 기본값 없이 고르고, 묶음은 인원을 미리 보고 확인해야 보내며 409면 다시 확인하게 한다', async () => {
    let conflictOnce = true;
    const backend = createBackend({
      ...routes(),
      [PREVIEW]: () => json(200, { count: 3, summary: '회원 전체, 2026-12-01 기준' }),
      [CREATE]: () =>
        conflictOnce
          ? ((conflictOnce = false),
            problem(409, 'group-count-changed', {
              detail: '확인한 뒤에 명단이 바뀌었습니다(지금 4명).',
            }))
          : json(201, provision({ id: 9 })),
      'GET /api/admin/privacy-provisions/9': () => json(200, provision({ id: 9 })),
    });
    mountApp(backend.client, '/privacy-provisions/new');
    await heading('제공 기록 등록');
    fillBasics();

    fireEvent.click(main().getByRole('button', { name: '대상 정보주체 추가' }));
    const scope = within(main().getByRole('group', { name: '대상 정보주체 1' }));
    const method = scope.getByRole('radiogroup', { name: /선택하는 방법/ });
    expect(within(method).queryAllByRole('radio', { checked: true })).toHaveLength(0);
    fireEvent.click(main().getByRole('button', { name: '대장에 기록' }));
    expect(method.getAttribute('aria-invalid')).toBe('true');
    expect(backend.count(CREATE)).toBe(0);

    // 종류 목록은 구역 편집기가 보일 때 불러온다
    fireEvent.click(await within(method).findByRole('radio', { name: '묶음' }));
    fireEvent.change(await scope.findByLabelText(/^명단 기준일/, { selector: 'input' }), {
      target: { value: '2026-12-01' },
    });
    fireEvent.click(main().getByRole('button', { name: '대장에 기록' }));
    const needed = scope.getByText('인원을 미리 보고, 그 인원의 정보를 제공했는지 확인해 주세요.');
    expect(backend.count(CREATE)).toBe(0);
    // 아직 미리 보지 않았다: 초점은 [대상 정보주체 추가](Enter면 빈 구역이 생긴다)가 아니라 그 구역의 [인원 미리 보기]로 간다
    const previewButton = scope.getByRole('button', { name: '인원 미리 보기' });
    await waitFor(() => {
      expect(document.activeElement).toBe(previewButton);
    });
    expect(previewButton.getAttribute('aria-describedby')).toBe(needed.id);

    fireEvent.click(previewButton);
    const confirm = await scope.findByRole('checkbox', { name: /이 3명의 정보를 제공했습니다/ });
    expect(previewButton.hasAttribute('aria-describedby')).toBe(false);
    // 미리 봤지만 확인하지 않았다: 초점은 확인 체크박스로 간다
    fireEvent.click(main().getByRole('button', { name: '대장에 기록' }));
    await waitFor(() => {
      expect(document.activeElement).toBe(confirm);
    });
    expect(backend.count(CREATE)).toBe(0);
    fireEvent.click(confirm);
    fireEvent.click(main().getByRole('button', { name: '대장에 기록' }));
    expect(
      await scope.findByText(
        '확인한 뒤에 명단이 변경되었습니다. 인원을 다시 미리 보고 확인해 주세요.',
      ),
    ).toBeDefined();
    expect(scope.queryByRole('checkbox', { name: /정보를 제공했습니다/ })).toBeNull();
    await waitFor(() => {
      expect(document.activeElement).toBe(scope.getByRole('button', { name: '인원 미리 보기' }));
    });

    fireEvent.click(scope.getByRole('button', { name: '인원 미리 보기' }));
    fireEvent.click(await scope.findByRole('checkbox', { name: /이 3명의 정보를 제공했습니다/ }));
    fireEvent.click(main().getByRole('button', { name: '대장에 기록' }));
    await heading('제공 기록 9번');
    expect(backend.bodyOf(CREATE)).toMatchObject({
      scopes: [
        {
          method: 'GROUP',
          subjectType: 'member',
          asOf: '2026-12-01',
          confirmedCount: 3,
          condition: {},
        },
      ],
    });
  });

  it('상세는 구역마다 등록 때와 지금 인원을 보이고, 묶음의 명단을 사유와 함께 다시 만든다', async () => {
    const row = provision({ scopes: [groupScope], seriesOf: 2 });
    const backend = createBackend({
      ...routes(),
      [DETAIL]: () => json(200, row),
      'GET /api/admin/privacy-provisions/2/series': () =>
        json(200, {
          items: [
            { id: 2, providedOn: '2026-11-20' },
            { id: 5, providedOn: '2026-12-05' },
          ],
        }),
      [PREVIEW]: () => json(200, { count: 118, summary: '회원(상태 활성), 2026-12-01 기준' }),
      [rebuildKey]: () =>
        json(200, {
          ...row,
          version: 4,
          scopes: [{ ...groupScope, asOf: '2026-12-01', countAtRecord: 118, countNow: 118 }],
        }),
    });
    mountApp(backend.client, '/privacy-provisions/2');
    await heading('제공 기록 2번');

    const scope = within(
      within(main().getByRole('region', { name: '대상 정보주체' })).getByRole('region', {
        name: '대상 정보주체 1: 묶음',
      }),
    );
    expect(scope.getByText('등록 당시 120명 · 지금 117명(파기 3명)')).toBeDefined();

    const series = within(await main().findByRole('list', { name: '이 제공의 회차' }));
    expect(series.getByRole('link', { name: /제공 기록 5번/ })).toBeDefined();
    expect(
      main().getByRole('link', { name: '이 기록으로 다음 회차 기록' }).getAttribute('href'),
    ).toBe('/manage-7f3a/privacy-provisions/new?next=2');

    fireEvent.click(scope.getByRole('button', { name: '대상 정보주체 1의 명단 다시 만들기' }));
    const dialog = within(await screen.findByRole('dialog', { name: '명단 다시 만들기' }));
    fireEvent.change(dialog.getByLabelText(/^명단 기준일/, { selector: 'input' }), {
      target: { value: '2026-12-01' },
    });
    // 미리 보기 전에 보내면 초점은 [인원 미리 보기]로 간다
    fireEvent.click(dialog.getByRole('button', { name: '명단 다시 만들기' }));
    expect(document.activeElement).toBe(dialog.getByRole('button', { name: '인원 미리 보기' }));
    expect(
      dialog.getByRole('button', { name: '인원 미리 보기' }).getAttribute('aria-describedby'),
    ).toBe(dialog.getByText('인원을 미리 보고, 그 인원의 정보를 제공했는지 확인해 주세요.').id);
    fireEvent.click(dialog.getByRole('button', { name: '인원 미리 보기' }));
    fireEvent.click(
      await dialog.findByRole('checkbox', { name: /이 118명의 정보를 제공했습니다/ }),
    );
    fireEvent.click(dialog.getByRole('button', { name: '명단 다시 만들기' }));
    expect(
      await dialog.findByText('수정 사유를 입력해 주세요. 감사 로그에 남습니다.'),
    ).toBeDefined();
    expect(backend.count(rebuildKey)).toBe(0);

    fireEvent.change(dialog.getByRole('textbox', { name: /수정 사유/ }), {
      target: { value: '기준일을 잘못 입력' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '명단 다시 만들기' }));
    expect(await actionFinished('명단을 다시 만들었습니다. 지금 118명입니다.')).toBeDefined();
    expect(backend.bodyOf(rebuildKey)).toEqual({
      condition: { status: 'ACTIVE' },
      asOf: '2026-12-01',
      confirmedCount: 118,
      reason: '기준일을 잘못 입력',
      version: 3,
    });
  });

  it('명단 다시 만들기에서 서버가 돌려준 오류는 그 칸에 보이고 초점을 옮긴다. 칸이 없는 오류도 삼키지 않는다', async () => {
    const answers = [
      { field: 'confirmedCount', message: '확인한 인원을 다시 봐 주세요.' },
      { field: 'scopeId', message: '묶음 구역이 아닙니다.' },
    ];
    const backend = createBackend({
      ...routes(),
      [DETAIL]: () => json(200, provision({ version: 3, scopes: [groupScope] })),
      [PREVIEW]: () => json(200, { count: 118, summary: '이용 중 회원' }),
      [rebuildKey]: () => problem(400, 'validation', { errors: [answers.shift()] }),
    });
    mountApp(backend.client, '/privacy-provisions/2');
    await heading('제공 기록 2번');
    fireEvent.click(main().getByRole('button', { name: '대상 정보주체 1의 명단 다시 만들기' }));
    const dialog = within(await screen.findByRole('dialog', { name: '명단 다시 만들기' }));
    fireEvent.change(dialog.getByLabelText(/^명단 기준일/, { selector: 'input' }), {
      target: { value: '2026-12-01' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '인원 미리 보기' }));
    const confirm = await dialog.findByRole('checkbox', { name: /정보를 제공했습니다/ });
    fireEvent.click(confirm);
    fireEvent.change(dialog.getByRole('textbox', { name: /수정 사유/ }), {
      target: { value: '기준일을 잘못 입력' },
    });
    const send = dialog.getByRole('button', { name: '명단 다시 만들기' });
    fireEvent.click(send);
    expect(await dialog.findByText('확인한 인원을 다시 봐 주세요.')).toBeDefined();
    await waitFor(() => {
      expect(document.activeElement).toBe(confirm);
    });

    fireEvent.click(send);
    expect(await dialog.findByText(/묶음 구역이 아닙니다/)).toBeDefined();
  });

  it('다음 회차는 앞 회차의 칸과 구역을 채우고 회차를 이어 보낸다', async () => {
    const next = {
      useType: 'PURPOSE_OUT_USE',
      status: 'PROVIDED',
      requestType: null,
      recipientOrg: '시험시 보건소',
      purpose: '감염병 역학조사',
      basisArticle: 'A18_2',
      basisItem: 10,
      items: '방문 기록',
      providedOn: null,
      limitationRequest: '역학조사 목적 외 이용 금지',
      visibility: 'SHOWN',
      choiceReason: '공중위생',
      seriesOf: 2,
      scopes: [
        {
          method: 'UNLISTED',
          description: '행사 참가자',
          sourceLocation: '총무팀 문서함',
          approxCount: 12,
        },
      ],
      version: 0,
    };
    const backend = createBackend({
      ...routes(),
      'GET /api/admin/privacy-provisions/2/next': () => json(200, next),
      [CREATE]: () => json(201, provision({ id: 9, seriesOf: 2 })),
      'GET /api/admin/privacy-provisions/9': () => json(200, provision({ id: 9, seriesOf: 2 })),
    });
    mountApp(backend.client, '/privacy-provisions/new?next=2');
    await heading('제공 기록 등록');
    expect(await main().findByText('제공 기록 2번의 다음 회차를 기록합니다')).toBeDefined();
    expect(
      main().getByRole<HTMLInputElement>('textbox', { name: /이용 부서·제공받는 기관/ }).value,
    ).toBe('시험시 보건소');

    fireEvent.change(main().getByLabelText(/제공\(이용\)한 날/), {
      target: { value: '2026-12-05' },
    });
    fireEvent.click(main().getByRole('button', { name: '대장에 기록' }));
    await heading('제공 기록 9번');
    expect(backend.bodyOf(CREATE)).toMatchObject({
      seriesOf: 2,
      providedOn: '2026-12-05',
      scopes: [{ method: 'UNLISTED', description: '행사 참가자', approxCount: 12 }],
    });
  });
});

describe('늦은 응답이 아래 칸을 밀지 않는다', () => {
  it('목록은 설정이 온 뒤에 묻는다: 표가 늦게 와도 내려받기 폼은 표와 함께 보인다', async () => {
    const list = heldRoute(() => json(200, page([provision()])));
    const backend = createBackend({ ...routes(), [LIST]: list.route });
    mountApp(backend.client, '/privacy-provisions');
    await waitFor(() => {
      expect(backend.count(LIST)).toBe(1);
    });
    // 설정은 왔지만 목록을 기다리는 동안은 불러오는 중만 보인다(기한 4초보다 짧게 본다)
    await expect(
      screen.findByRole('button', { name: '대장 다운로드' }, { timeout: 300 }),
    ).rejects.toThrow();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      list.release();
      await Promise.resolve();
    });
    await heading('제공 기록·대장');
    expect(screen.getByRole('button', { name: '대장 다운로드' })).toBeDefined();
    expect(screen.getByRole('table', { name: /제공 대장/ })).toBeDefined();
  });

  it('상세의 회차 목록이 늦게 와도 적은 내용은 그 목록과 함께 보인다', async () => {
    const SERIES = 'GET /api/admin/privacy-provisions/2/series';
    const series = heldRoute(() =>
      json(200, {
        items: [
          { id: 2, providedOn: '2026-11-20' },
          { id: 5, providedOn: '2026-12-05' },
        ],
      }),
    );
    const backend = createBackend({
      ...routes(),
      [DETAIL]: () => json(200, provision({ seriesOf: 2 })),
      [SERIES]: series.route,
    });
    mountApp(backend.client, '/privacy-provisions/2');
    await waitFor(() => {
      expect(backend.count(SERIES)).toBe(1);
    });
    await expect(screen.findByRole('link', { name: '수정' }, { timeout: 300 })).rejects.toThrow();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      series.release();
      await Promise.resolve();
    });
    await heading('제공 기록 2번');
    expect(screen.getByRole('link', { name: '수정' })).toBeDefined();
    expect(screen.getByRole('list', { name: '이 제공의 회차' })).toBeDefined();
  });

  it('회차 목록으로 다른 회차에 가면(번호만 바뀐 이동) 그 회차의 늦은 응답을 다시 기다린다', async () => {
    const SERIES_5 = 'GET /api/admin/privacy-provisions/5/series';
    const items = [
      { id: 2, providedOn: '2026-11-20' },
      { id: 5, providedOn: '2026-12-05' },
    ];
    const series5 = heldRoute(() => json(200, { items }));
    const backend = createBackend({
      ...routes(),
      [DETAIL]: () => json(200, provision({ seriesOf: 2 })),
      'GET /api/admin/privacy-provisions/2/series': () => json(200, { items }),
      'GET /api/admin/privacy-provisions/5': () => json(200, provision({ id: 5, seriesOf: 2 })),
      [SERIES_5]: series5.route,
    });
    mountApp(backend.client, '/privacy-provisions/2');
    await heading('제공 기록 2번');

    fireEvent.click(screen.getByRole('link', { name: /제공 기록 5번/ }));
    await waitFor(() => {
      expect(backend.count(SERIES_5)).toBe(1);
    });
    // 같은 화면 부품이지만 대상이 바뀌었다: 그 회차의 회차 목록을 기다리는 동안 내용은 보이지 않는다
    await expect(
      screen.findByRole('heading', { level: 1, name: '제공 기록 5번' }, { timeout: 300 }),
    ).rejects.toThrow();
    expect(screen.queryByRole('link', { name: '수정' })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      series5.release();
      await Promise.resolve();
    });
    await heading('제공 기록 5번');
    expect(screen.getByRole('link', { name: '수정' })).toBeDefined();
    expect(screen.getByRole('list', { name: '이 제공의 회차' })).toBeDefined();
  });
});
