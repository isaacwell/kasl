// @vitest-environment jsdom
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type {
  PrivacyProvision,
  ProvisionProfile,
  ProvisionRecipient,
} from '../src/admin/privacy/provisions-api.ts';
import {
  ME,
  createBackend,
  heading,
  heldRoute,
  json,
  loadingShown,
  me,
  mountApp,
} from './admin-fixtures.tsx';
import { chooseOption } from './select-helpers.ts';
import { unmountAll } from './mounted.ts';
import { descriptionOf } from './visible-helpers.ts';

/*
 * 제공받는 자 목록과 대장의 회차: 위탁 확인, 기본값 없는 근거, 고를 수 없는 줄의 이유, 고칠 때 잠기는 칸, 끝내기,
 * 대장 적기에서 목록 항목을 골라 회차로 적기. 시계는 2026-12-06(한국 시간)으로 고정한다.
 */

const PROFILE = 'GET /api/admin/privacy-provisions/profile';
const RECIPIENTS = 'GET /api/admin/privacy-provisions/recipients';
const REGISTER = 'POST /api/admin/privacy-provisions/recipients';
const DETAIL = 'GET /api/admin/privacy-provisions/recipients/1';
const UPDATE = 'PUT /api/admin/privacy-provisions/recipients/1';
const END = 'POST /api/admin/privacy-provisions/recipients/1/end';
const KINDS = 'GET /api/admin/data-subjects/kinds?context=provisions';
const CREATE = 'POST /api/admin/privacy-provisions';

type BasisLine = ProvisionProfile['bases'][number];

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

const recipient = (overrides: Partial<ProvisionRecipient> = {}): ProvisionRecipient => ({
  id: 1,
  name: '데모손해보험',
  contact: '고객지원팀 1588-0000',
  purpose: '회원 대상 상해보험 가입',
  items: '이름, 생년월일',
  recipientRetention: '계약 종료 뒤 5년',
  basisArticle: 'A17_1_1',
  basisItem: null,
  basisJudgement: {},
  legalBasisNote: null,
  consentSource: 'MEMBER_ITEM',
  consentOutsideNote: null,
  refusalDisadvantage: null,
  basisReason: '회원이 원할 때만 가입',
  subjectType: 'member',
  delivery: 'PER_ROUND',
  deliveryReason: '분기마다 명단을 보낸다',
  overseas: false,
  visibility: 'SHOWN',
  hiddenBasis: null,
  startedOn: '2026-09-01',
  endedOn: null,
  endReason: null,
  revision: 1,
  roundCount: 2,
  createdByName: '김관리',
  createdAt: '2026-09-01T01:00:00Z',
  updatedByName: null,
  updatedAt: null,
  version: 0,
  ...overrides,
});

const kinds = () => ({
  items: [{ type: 'member', label: '회원', canGroup: false, groupFields: [] }],
});

const admin = () =>
  me({ superAdminFeatures: [{ key: 'privacy-provisions', label: '제공 기록·대장' }] });

const routes = () => ({
  [ME]: () => json(200, admin()),
  [PROFILE]: () => json(200, profile()),
  [KINDS]: () => json(200, kinds()),
  [RECIPIENTS]: () => json(200, [recipient()]),
  [DETAIL]: () => json(200, recipient()),
});

const main = () => within(screen.getByRole('main'));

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

describe('제공받는 자 목록', () => {
  it('탭으로 제공 기록과 오가고, 항목을 표로 보인다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/privacy-provisions/recipients');
    await heading('제공받는 자 목록');

    const tabs = within(screen.getByRole('navigation', { name: '제공 대장의 화면' }));
    expect(tabs.getByRole('link', { name: '제공받는 자 목록' }).getAttribute('aria-current')).toBe(
      'page',
    );
    expect(tabs.getByRole('link', { name: '제공 기록' }).getAttribute('aria-current')).toBeNull();

    const table = within(await screen.findByRole('table', { name: /제공받는 자 목록/ }));
    expect(table.getByRole('link', { name: '데모손해보험' })).toBeDefined();
    expect(
      table.getByText('「개인정보 보호법」 제17조 제1항 제1호(정보주체의 동의)'),
    ).toBeDefined();
    expect(table.getByText('회차마다 제공')).toBeDefined();
  });

  it('개인정보가 제공되는 사람의 종류 이름이 올 때까지 표를 그리지 않아 내부 키가 보이지 않는다', async () => {
    const held = heldRoute(() => json(200, kinds()));
    const backend = createBackend({ ...routes(), [KINDS]: held.route });
    mountApp(backend.client, '/privacy-provisions/recipients');
    await waitFor(() => {
      expect(backend.count(RECIPIENTS)).toBe(1);
      expect(backend.count(KINDS)).toBe(1);
    });
    await act(() => new Promise((resolve) => setTimeout(resolve, 50)));
    expect(loadingShown()).toBe(true);
    expect(screen.queryByRole('table')).toBeNull();

    await act(async () => {
      held.release();
      await Promise.resolve();
    });
    expect(await screen.findByRole('table', { name: /제공받는 자 목록/ })).toBeDefined();
  });
});

describe('제공받는 자 등록', () => {
  it('위탁 확인과 근거를 기본값 없이 받고, 계약으로 모은 호는 이유를 보이고 공공기관만 쓰는 호는 목록에 없다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/privacy-provisions/recipients/new');
    await heading('제공받는 자 등록');

    const article = main().getByRole('radiogroup', { name: /제공의 근거/ });
    expect(within(article).queryAllByRole('radio', { checked: true })).toHaveLength(0);
    fireEvent.click(main().getByRole('button', { name: '등록' }));
    const confirm = main().getByRole('checkbox', {
      name: /받는 곳이 수탁자가 아니라 제3자임을 확인했습니다/,
    });
    await waitFor(() => {
      expect(document.activeElement).toBe(confirm);
    });
    expect(main().getByText('받는 곳이 수탁자가 아니라 제3자인지 확인해 주세요.')).toBeDefined();
    expect(article.getAttribute('aria-invalid')).toBe('true');
    expect(backend.count(REGISTER)).toBe(0);

    fireEvent.click(within(article).getByRole('radio', { name: /제17조 제1항 제2호/ }));
    const itemGroup = main().getByRole('radiogroup', { name: /처음 그 정보를 모은 근거/ });
    const items = within(itemGroup);
    expect(
      items
        .getByRole<HTMLInputElement>('radio', { name: /제4호\(계약/ })
        .getAttribute('aria-disabled'),
    ).toBe('true');
    expect(items.getAllByRole<HTMLInputElement>('radio').map((radio) => radio.value)).toEqual([
      '2',
      '4',
      '5',
      '6',
      '7',
    ]);
    expect(descriptionOf(itemGroup)).toContain(
      '제3호(공공기관의 소관 업무)는 공공기관에만 적용되어 목록에 없습니다.',
    );
    expect(
      items.getByText(
        '계약을 이행하려고 모은 정보는 이 근거로 제공할 수 없습니다. 제공하려면 정보주체의 동의를 받습니다.',
      ),
    ).toBeDefined();
    // 정당한 이익(6호)이면 판단 글을 받는다
    fireEvent.click(items.getByRole('radio', { name: /제6호\(개인정보처리자의 정당한 이익/ }));
    expect(main().getByRole('textbox', { name: /정당한 이익/ })).toBeDefined();

    fireEvent.click(within(article).getByRole('radio', { name: /제18조 제2항/ }));
    const beyond = main().getByRole('radiogroup', { name: /목적 외 제공의 호/ });
    expect(
      within(beyond)
        .getAllByRole<HTMLInputElement>('radio')
        .map((radio) => radio.value),
    ).toEqual(['1', '2', '3', '10']);
    expect(descriptionOf(beyond)).toContain(
      '제5호부터 제9호까지는 공공기관에만 적용되어 목록에 없습니다.',
    );
  });

  it('정보주체 기록 종류가 늦게 와도 선택지가 늘어 제공 방식을 밀지 않게 모두 온 뒤 한 번에 보인다', async () => {
    const held = heldRoute(() => json(200, kinds()));
    const backend = createBackend({ ...routes(), [KINDS]: held.route });
    mountApp(backend.client, '/privacy-provisions/recipients/new');
    await waitFor(() => {
      expect(backend.count(KINDS)).toBe(1);
    });
    // 근거 목록(프로필)은 왔지만 종류를 기다리는 동안은 불러오는 중만 보인다(기한 4초보다 짧게 본다)
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(screen.getByRole('radiogroup', { name: /제공 방식/, hidden: true })).toBeDefined();
    });
    expect(screen.queryByRole('radiogroup', { name: /제공 방식/ })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      held.release();
      await Promise.resolve();
    });
    await heading('제공받는 자 등록');
    // 제공 방식이 보일 때 위의 종류 선택지는 이미 그려져 있다
    expect(main().getByRole('radiogroup', { name: /제공 방식/ })).toBeDefined();
    const subject = within(
      main().getByRole('radiogroup', { name: /개인정보가 제공되는 사람의 종류/ }),
    );
    expect(subject.getByRole('radio', { name: /회원/ })).toBeDefined();
    expect(loadingShown()).toBe(false);
  });

  it('목적 외 제공 항목을 등록하면 상세로 가서 처리방침 반영을 안내한다', async () => {
    const created = recipient({
      id: 1,
      name: '시험시 보건소',
      basisArticle: 'A18_2',
      basisItem: 10,
      consentSource: null,
      contact: null,
      recipientRetention: null,
      subjectType: null,
      delivery: 'CONTINUOUS',
      roundCount: 0,
    });
    const backend = createBackend({
      ...routes(),
      [REGISTER]: () => json(201, created),
      [DETAIL]: () => json(200, created),
    });
    mountApp(backend.client, '/privacy-provisions/recipients/new');
    await heading('제공받는 자 등록');

    fireEvent.click(
      main().getByRole('checkbox', { name: /받는 곳이 수탁자가 아니라 제3자임을 확인했습니다/ }),
    );
    fireEvent.change(main().getByRole('textbox', { name: /^제공받는 자(?!의)/ }), {
      target: { value: '시험시 보건소' },
    });
    fireEvent.change(main().getByRole('textbox', { name: /제공받는 자의 이용 목적/ }), {
      target: { value: '감염병 역학조사' },
    });
    fireEvent.change(main().getByRole('textbox', { name: /제공하는 항목/ }), {
      target: { value: '방문 기록' },
    });
    fireEvent.click(main().getByRole('radio', { name: /제18조 제2항: 목적 외 제공/ }));
    fireEvent.click(main().getByRole('radio', { name: /제10호\(공중위생/ }));
    fireEvent.change(main().getByRole('textbox', { name: /이 근거를 선택한 사유/ }), {
      target: { value: '감염병 대응' },
    });
    fireEvent.click(main().getByRole('radio', { name: '사이트 기록 밖의 사람' }));
    fireEvent.click(main().getByRole('radio', { name: '계속 제공' }));
    fireEvent.change(main().getByRole('textbox', { name: /제공 방식을 선택한 사유/ }), {
      target: { value: '유행 기간 동안 날마다 보낸다' },
    });
    fireEvent.click(main().getByRole('radio', { name: '국외로 제공하지 않음' }));
    fireEvent.click(main().getByRole('radio', { name: '표시' }));
    fireEvent.change(main().getByLabelText(/제공 시작일/), { target: { value: '2026-12-01' } });
    fireEvent.click(main().getByRole('button', { name: '등록' }));

    await heading('시험시 보건소');
    expect(backend.bodyOf(REGISTER)).toMatchObject({
      thirdPartyConfirmed: true,
      name: '시험시 보건소',
      basisArticle: 'A18_2',
      basisItem: 10,
      consentSource: null,
      subjectType: null,
      delivery: 'CONTINUOUS',
      overseas: false,
      visibility: 'SHOWN',
      startedOn: '2026-12-01',
      version: 0,
    });
    expect(main().getByText('개인정보 처리방침에 반영해야 합니다')).toBeDefined();
    expect(
      main().getByRole('link', { name: '개인정보 처리방침 초안 작성 도우미로' }),
    ).toBeDefined();
  });
});

describe('제공받는 자 상세', () => {
  it('회원 동의 항목이면 가입 안내와 등록한 내용을 보이고, 수정 화면에서는 조문·동의를 받는 곳·대상 종류가 잠기며 사유를 받는다', async () => {
    const backend = createBackend({
      ...routes(),
      [UPDATE]: () => json(200, recipient({ purpose: '보험 가입', revision: 2, version: 1 })),
    });
    mountApp(backend.client, '/privacy-provisions/recipients/1');
    await heading('데모손해보험');

    expect(
      main().getByText(
        '다음 가입부터 동의 항목이 표시됩니다. 가입한 회원은 내 정보에서 동의할 수 있습니다.',
      ),
    ).toBeDefined();
    expect(main().queryByRole('textbox')).toBeNull();
    const record = within(screen.getByRole('region', { name: '등록한 내용' }));
    expect(record.getByText('제공받는 자의 이용 목적')).toBeDefined();
    fireEvent.click(record.getByRole('link', { name: '수정' }));
    await heading('데모손해보험 수정');

    expect(main().queryByRole('radiogroup', { name: /제공의 근거/ })).toBeNull();
    expect(main().queryByRole('radiogroup', { name: /동의를 받는 곳/ })).toBeNull();
    expect(main().queryByRole('checkbox', { name: /수탁자가 아니라/ })).toBeNull();

    fireEvent.change(main().getByRole('textbox', { name: /제공받는 자의 이용 목적/ }), {
      target: { value: '보험 가입' },
    });
    fireEvent.click(main().getByRole('button', { name: '수정 내용 저장' }));
    expect(await main().findByText(/사유를 입력해 주세요/)).toBeDefined();
    expect(backend.count(UPDATE)).toBe(0);
    fireEvent.change(main().getByRole('textbox', { name: /^수정 사유/ }), {
      target: { value: '목적 문구 정정' },
    });
    fireEvent.click(main().getByRole('button', { name: '수정 내용 저장' }));
    await waitFor(() => {
      expect(backend.count(UPDATE)).toBe(1);
    });
    expect(backend.bodyOf(UPDATE)).toMatchObject({
      purpose: '보험 가입',
      basisArticle: 'A17_1_1',
      consentSource: 'MEMBER_ITEM',
      subjectType: 'member',
      reason: '목적 문구 정정',
      version: 0,
    });
    // 저장하면 상세로 돌아온다
    await heading('데모손해보험');
    expect(await screen.findByText('데모손해보험 항목을 수정했습니다.')).toBeDefined();
  });

  it('끝난 항목의 수정 주소로 들어오면 상세로 보낸다', async () => {
    const backend = createBackend({
      ...routes(),
      [DETAIL]: () => json(200, recipient({ endedOn: '2026-12-05', endReason: '계약 종료' })),
    });
    mountApp(backend.client, '/privacy-provisions/recipients/1/edit');
    await heading('데모손해보험');
    expect(screen.getByRole('region', { name: '끝난 항목입니다' })).toBeDefined();
    expect(main().queryByRole('textbox')).toBeNull();
  });

  it('끝내기는 끝난 날과 사유를 받는다', async () => {
    const backend = createBackend({
      ...routes(),
      [END]: () =>
        json(200, recipient({ endedOn: '2026-12-05', endReason: '계약 종료', version: 1 })),
    });
    mountApp(backend.client, '/privacy-provisions/recipients/1');
    await heading('데모손해보험');

    fireEvent.click(main().getByRole('button', { name: '이 항목 끝내기' }));
    const dialog = within(await screen.findByRole('dialog', { name: '끝내기' }));
    // 끝난 날은 오늘로 채워져 있고, 시작일보다 앞서면 받지 않는다
    fireEvent.change(dialog.getByLabelText(/끝난 날/), { target: { value: '2026-08-01' } });
    fireEvent.click(dialog.getByRole('button', { name: '이 항목 끝내기' }));
    expect(
      await dialog.findByText('끝난 날은 시작일 이후이고 오늘이거나 그 전이어야 합니다.'),
    ).toBeDefined();
    expect(dialog.getByText('끝내는 사유를 입력해 주세요.')).toBeDefined();
    expect(backend.count(END)).toBe(0);

    fireEvent.change(dialog.getByLabelText(/끝난 날/), { target: { value: '2026-12-05' } });
    // 고친 칸의 오류만 사라진다
    expect(dialog.queryByText(/끝난 날은 시작일 이후이고/)).toBeNull();
    expect(dialog.getByText('끝내는 사유를 입력해 주세요.')).toBeDefined();
    fireEvent.change(dialog.getByRole('textbox', { name: /끝내는 사유/ }), {
      target: { value: '계약 종료' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '이 항목 끝내기' }));
    await waitFor(() => {
      expect(backend.count(END)).toBe(1);
    });
    expect(backend.bodyOf(END)).toEqual({
      endedOn: '2026-12-05',
      reason: '계약 종료',
      version: 0,
    });
  });
});

describe('대장의 회차', () => {
  it('목록 항목을 고르면 받는 자·목적·근거를 읽기 전용으로 보이고, 날짜는 항목의 기간 안에서, 구역은 항목의 규칙대로 받는다', async () => {
    const round: PrivacyProvision = {
      id: 9,
      holdId: null,
      requestedOn: null,
      requester: null,
      useType: 'THIRD_PARTY',
      status: 'PROVIDED',
      requestType: null,
      recipientOrg: '데모손해보험',
      recipientContact: '고객지원팀 1588-0000',
      purpose: '회원 대상 상해보험 가입',
      basisArticle: 'A17_1_1',
      basisItem: null,
      basisJudgement: {},
      legalBasisNote: null,
      recipientId: 1,
      recipientRevision: 1,
      items: '이름, 생년월일',
      providedOn: '2026-12-05',
      periodNote: null,
      form: null,
      limitationRequest: null,
      scopes: [],
      seriesOf: null,
      visibility: 'SHOWN',
      hiddenBasis: null,
      choiceReason: null,
      createdByName: '김관리',
      createdAt: '2026-12-06T01:00:00Z',
      updatedByName: null,
      updatedAt: null,
      version: 0,
    };
    const backend = createBackend({
      ...routes(),
      [CREATE]: () => json(201, round),
      'GET /api/admin/privacy-provisions/9': () => json(200, round),
    });
    mountApp(backend.client, '/privacy-provisions/new');
    await heading('제공 기록 등록');

    fireEvent.click(main().getByRole('radio', { name: '제공받는 자 목록의 제공' }));
    const select = await main().findByRole('combobox', { name: /제공받는 자 목록의 항목/ });
    fireEvent.click(main().getByRole('button', { name: '대장에 기록' }));
    expect(await main().findByText('제공받는 자 목록의 항목을 선택해 주세요.')).toBeDefined();
    expect(backend.count(CREATE)).toBe(0);

    chooseOption(select, '데모손해보험: 회원 대상 상해보험 가입');
    expect(main().getByText('목록에 기재된 내용(버전 1)')).toBeDefined();
    expect(main().getByText('회원 대상 상해보험 가입')).toBeDefined();
    expect(main().queryByRole('textbox', { name: /이용 부서·제공받는 기관/ })).toBeNull();
    // 시작일보다 앞선 날은 받지 않는다
    fireEvent.change(main().getByLabelText(/제공\(이용\)한 날/), {
      target: { value: '2026-08-01' },
    });
    fireEvent.click(main().getByRole('button', { name: '대장에 기록' }));
    expect(
      await main().findByText('제공한 날은 그 항목의 시작일과 끝난 날 사이여야 합니다.'),
    ).toBeDefined();

    fireEvent.change(main().getByLabelText(/제공\(이용\)한 날/), {
      target: { value: '2026-12-05' },
    });
    fireEvent.click(main().getByRole('button', { name: '대상 정보주체 추가' }));
    const scope = within(main().getByRole('group', { name: '대상 정보주체 1' }));
    // 회원 동의 근거면 원본 명단 방식은 없다
    expect(scope.queryByRole('radio', { name: '사이트 기록 밖의 사람' })).toBeNull();
    expect(
      main().getByText(
        '이 항목은 회원의 동의가 근거이므로 회원 중 제공한 날에 동의한 사람만 담깁니다. 원본 명단 방식은 사용할 수 없습니다.',
      ),
    ).toBeDefined();
  });
});
