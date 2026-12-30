import type { ContentRequest } from './fake-content.ts';
import { type Reply, fieldError, forbidden } from './fake-http.ts';
import {
  type SiteState,
  TERMS_OPENS,
  currentOf,
  emptyBody,
  missingContacts,
  placeholders,
  privacyGapText,
} from './fake-site.ts';
import { type SalesState, businessInfoState } from './fake-sales.ts';

/**
 * 가짜 API 가운데 대시보드의 사이트 공개 준비 (`/api/admin/dashboard/launch-checklist`)와
 * 내부 관리계획의 생략 기록 (`/api/admin/policy-documents/internal-plan/omission`).
 * 모양은 `LaunchChecklistController`·`InternalPlanOmissionController`에 맞췄다. 단계의 완료는 서버처럼
 * 사이트 상태(처리방침·내부 관리계획·연락처)에서 셈하고, 미룬 단계와 생략 기록만 따로 둔다.
 * 확인 이메일·사이트 이름·법적 성격·저작권 수령인은 처음부터 마친 것으로 둔다(가짜 사이트의 값이 있다).
 */

export interface LaunchState {
  deferrals: Map<string, { at: string; by: string }>;
  omission: { entity: string; recordedAt: string; recordedByName: string } | null;
}

export interface LaunchHost {
  superAdmin: boolean;
  me: { displayName: string };
}

/**
 * 공개 준비가 맡아 최고관리자의 할 일에서 빠지는 알림 (서버의 `LaunchChecklist.coveredAlertKinds`).
 * 개인정보취급자 교육은 그 단계가 할 일로 남은 동안만 빠지므로 `fake-review.ts`가 교육 기록을 보고 뺀다
 */
export const LAUNCH_COVERED_KINDS = new Set([
  'privacy-policy-missing',
  'child-privacy-missing',
  'terms-missing',
  'internal-plan-missing',
  'copyright-agent-unset',
]);

export function createLaunch(): LaunchState {
  return { deferrals: new Map(), omission: null };
}

type Duty = 'REQUIRED' | 'REQUIRED_UNLESS_EXEMPT' | 'RECOMMENDED';
type StepState = 'DONE' | 'OPEN' | 'WAITING' | 'UNKNOWN';

interface FakeStep {
  code: string;
  label: string;
  reason: string;
  duty: Duty;
  basis: string | null;
  link: string | null;
  state: StepState;
  stateNote: string | null;
  linkId: number | null;
}

const ENTITIES = ['SMALL_BUSINESS', 'INDIVIDUAL', 'ORGANIZATION'];

const dateText = (iso: string) => {
  const kst = new Date(Date.parse(iso) + 9 * 60 * 60 * 1000);
  return `${kst.getUTCFullYear()}. ${kst.getUTCMonth() + 1}. ${kst.getUTCDate()}.`;
};

/** 초안만 있을 때의 초안 단계 (`CoreLaunchSteps.draft`): 빈 본문이면 할 일, `[작성 필요`가 남으면 남은 수, 아니면 완료 */
function draftState(draft: { id: number; bodyHtml: string }) {
  const left = placeholders(draft.bodyHtml);
  return {
    state: emptyBody(draft.bodyHtml) || left > 0 ? ('OPEN' as const) : ('DONE' as const),
    stateNote: left > 0 ? `[작성 필요] ${left}곳 남음` : null,
    linkId: draft.id,
  };
}

function steps(
  site: SiteState,
  launch: LaunchState,
  sales: SalesState,
  trained: boolean | 'purged',
  accessNoticeDecided: boolean,
): FakeStep[] {
  const done = { state: 'DONE' as const, stateNote: null, linkId: null };
  const open = { state: 'OPEN' as const, stateNote: null, linkId: null };
  const privacy = site.policies.filter((policy) => policy.kind === 'PRIVACY_POLICY');
  const current = currentOf(site, 'PRIVACY_POLICY');
  const scheduled = privacy.find((policy) => policy.status === 'SCHEDULED');
  const draft = privacy.find((policy) => policy.status === 'DRAFT');
  /** 켠 기능을 시행 중인 처리방침이 다루지 않아 다시 할 일이 됐는지 (`CoreLaunchSteps.privacyEffect`) */
  const uncovered = current !== undefined && site.privacyGaps.length > 0;
  const plan = currentOf(site, 'INTERNAL_PLAN');
  /** 연락처는 모두 적었고 안내 문구 선택만 남았는지 (`CoreLaunchSteps.policyContacts`) */
  const noticeLeft =
    missingContacts(site).length === 0 && current === undefined && !accessNoticeDecided;
  const list: FakeStep[] = [
    {
      code: 'mail-check',
      label: '확인 이메일 열기',
      reason:
        '내 계정에 적은 이메일로 온 확인 링크를 엽니다. 보안 알림과 요구·신고 결과 통지가 실제로 도착하는지 확인하는 일입니다. 법이 정한 일은 아니지만 공개 전에 해 두기를 권합니다.',
      duty: 'RECOMMENDED',
      basis: null,
      link: 'account',
      ...done,
    },
    {
      code: 'site-name',
      label: '사이트 이름',
      reason:
        '페이지 제목과 검색 결과에 사용되는 이름입니다. 방문자가 어느 사이트인지 알 수 있게 채워 두기를 권합니다.',
      duty: 'RECOMMENDED',
      basis: null,
      link: 'site-settings-basic',
      ...done,
    },
    {
      code: 'policy-contacts',
      label: '개인정보 처리방침에 기재하는 정보',
      reason: noticeLeft
        ? '개인정보 보호책임자의 성명이나 담당부서의 이름, 연락처, 개인정보처리자 이름은 모두 입력했습니다. 개인정보 열람 요구에 답변할 때 추가하는 안내 문구를 누구에게 안내할지 선택하면 완료됩니다. 법이 정한 선택은 아니지만, 선택해야 초안 작성 도우미로 개인정보 처리방침 초안을 만들 수 있습니다.'
        : '처리방침에는 개인정보 보호책임자의 성명이나 개인정보 보호 업무를 담당하는 부서의 이름, 그리고 연락처를 꼭 기재해야 합니다. 개인정보처리자 이름과 함께 먼저 채우면 처리방침 초안에 바로 들어갑니다. 개인정보 열람 요구에 답변할 때 추가하는 안내 문구를 누구에게 안내할지도 선택해야 완료됩니다.',
      duty: 'REQUIRED',
      basis: '개인정보 보호법 제30조 ① 제6호',
      link: noticeLeft ? 'access-response-notice' : 'policy-contacts',
      ...(missingContacts(site).length === 0 && !noticeLeft ? done : open),
    },
    // 물건이나 유료 서비스를 파는 사이트에만 있다
    ...(site.legal.sales === null
      ? []
      : [
          {
            code: 'business-info',
            label: '사업자 정보',
            reason:
              '사업자 정보를 입력합니다. 방문자에게 판매자가 누구인지 알리는 정보이며, 입력하면 모든 공개 화면 아래쪽에 표시됩니다. 표시하지 않으면 1천만원 이하의 과태료를 받을 수 있습니다(전자상거래법 제45조 ④ 제2호). 통신판매업 신고까지 마치거나 신고 면제 대상으로 선택하면 완료됩니다.',
            duty: 'REQUIRED' as const,
            basis: '전자상거래 등에서의 소비자보호에 관한 법률 제10조 ①, 제13조 ①',
            link: 'business-info',
            ...(businessInfoState(sales, site.legal.sales) === 'COMPLETE' ? done : open),
          },
        ]),
    {
      code: 'privacy-policy-draft',
      label: '개인정보 처리방침 초안',
      reason:
        '개인정보 처리방침은 개인정보를 받는 모든 사이트가 정해 공개해야 합니다. 질문에 모두 답하면 초안이 만들어집니다. 시행은 다음 단계에서 진행합니다.',
      duty: 'REQUIRED',
      basis: '개인정보 보호법 제30조 ①',
      link: 'policy-documents',
      ...(current !== undefined || scheduled !== undefined
        ? done
        : draft === undefined
          ? open
          : draftState(draft)),
    },
    {
      code: 'privacy-policy-effect',
      label: '개인정보 처리방침 시행',
      reason: uncovered
        ? `시행 중인 개인정보 처리방침이 ${privacyGapText(site.privacyGaps)} ${
            draft === undefined
              ? '문서 목록에서 [새 버전 만들기]를 눌러 달라진 설정을 반영한 초안을 만든 뒤 시행하면 받습니다. 본문에 이미 기재했다면 새 버전을 만들어 그대로 시행하면 됩니다.'
              : '작성 중인 초안에 달라진 설정을 반영해 시행하면 받습니다. 초안을 저장한 뒤 문서 목록에서 이 문서의 [시행]을 누릅니다.'
          }`
        : '처리방침을 시행해야 회원 가입, 문의 같은 개인정보를 받는 양식과 비회원 댓글, 방문자 AI의 질문을 받습니다. 시행하면 누구나 볼 수 있게 공개됩니다.',
      duty: 'REQUIRED',
      basis: '개인정보 보호법 제30조 ①·②, 시행령 제31조 ②',
      link: 'policy-documents',
      ...(current !== undefined && !uncovered
        ? done
        : scheduled !== undefined && scheduled.effectiveFrom !== null
          ? {
              state: 'WAITING' as const,
              stateNote: `${dateText(new Date(scheduled.effectiveFrom).toISOString())} 시행 예정`,
              linkId: scheduled.id,
            }
          : { ...open, linkId: draft?.id ?? null }),
    },
  ];
  if (site.termsNeeded) {
    const inForce = currentOf(site, 'TERMS');
    const opens = TERMS_OPENS[site.termsAudience].what;
    const version = (status: string) =>
      site.policies.find((policy) => policy.kind === 'TERMS' && policy.status === status);
    const waiting = version('SCHEDULED');
    const written = version('DRAFT');
    const basis =
      '정보통신망 이용촉진 및 정보보호 등에 관한 법률 제44조의2 ⑤, 약관의 규제에 관한 법률 제3조';
    list.push(
      {
        code: 'terms-draft',
        label: '이용약관 초안',
        reason:
          opens === null
            ? '물건이나 유료 서비스를 파는 사이트는 구매자가 이용약관을 처음 화면에서 볼 수 있게 해야 합니다. 약관에는 주문, 결제, 공급, 청약철회, 환급을 기재합니다. 시행은 다음 단계에서 진행합니다.'
            : `이용약관을 시행해야 ${opens} 받습니다. ${
                site.termsAudience === 'GUESTS'
                  ? '약관에는 게시물 신고·임시조치의 내용과 절차를 미리 밝혀야 합니다.'
                  : '약관에는 게시물 신고·임시조치의 절차와 이용 제한의 사유를 미리 밝혀야 합니다.'
              } 시행은 다음 단계에서 진행합니다.`,
        duty: 'REQUIRED',
        basis,
        link: 'terms-documents',
        ...(inForce !== undefined || waiting !== undefined
          ? done
          : written === undefined
            ? open
            : draftState(written)),
      },
      {
        code: 'terms-effect',
        label: '이용약관 시행',
        reason:
          opens === null
            ? '물건이나 유료 서비스를 파는 사이트는 구매자가 이용약관을 처음 화면에서 볼 수 있게 해야 합니다. 시행하면 누구나 볼 수 있게 공개됩니다.'
            : `이용약관을 시행해야 ${opens} 받습니다. 시행하면 누구나 볼 수 있게 공개됩니다.`,
        duty: 'REQUIRED',
        basis,
        link: 'terms-documents',
        ...(inForce !== undefined ? done : { ...open, linkId: written?.id ?? null }),
      },
    );
  }
  if (site.under14) {
    list.push({
      code: 'child-privacy',
      label: '아동용 개인정보 안내',
      reason:
        '만 14세 미만도 가입할 수 있게 했습니다. 아동에게 개인정보 처리를 알릴 때는 이해하기 쉬운 양식과 말을 사용해야 합니다(개인정보 보호법 제22조의2 ③). 아동용 안내를 따로 두는 것은 개인정보 처리방침 작성지침이 권장합니다.',
      duty: 'RECOMMENDED',
      basis: null,
      link: 'policy-documents',
      ...(currentOf(site, 'CHILD_PRIVACY') === undefined ? open : done),
    });
  }
  list.push(
    {
      code: 'copyright-agent',
      label: '저작권 수령인',
      reason:
        '게시물의 저작권 침해 신고를 받을 수령인을 지정하고 성명, 소속 부서, 전화번호, 팩스 번호, 이메일 주소, 우편물을 받을 주소를 모두 공지해야 합니다. 공지하지 않으면 저작권 침해에 대한 책임 제한을 받지 못할 수 있습니다.',
      duty: 'REQUIRED',
      basis: '저작권법 제103조 ④',
      link: 'site-settings-copyright',
      ...done,
    },
    // 가짜 사이트는 관리자가 여럿이라 늘 의무다. 교육 기록이 하나라도 있으면 완료이고, 그 뒤 추가한 관리자는 할 일이 알린다
    {
      code: 'privacy-training',
      label: '개인정보취급자 교육',
      reason:
        '회원·신청자의 개인정보를 다루는 관리자에게 정기적으로 교육해야 합니다. 관리자가 개인정보를 다루기 전에 교육을 받게 하고, 교육한 날짜와 교육받은 관리자를 기록하면 완료됩니다. 교육은 개인정보배움터의 온라인 강의로 할 수 있습니다.',
      duty: 'REQUIRED',
      basis: '개인정보 보호법 제28조 ②',
      link: 'privacy-training',
      ...(trained === true ? done : open),
    },
    {
      code: 'internal-plan',
      label: '내부 관리계획',
      reason:
        '개인정보를 안전하게 다루기 위한 기관 안의 계획입니다. 1만 명 미만의 정보주체의 개인정보를 처리하는 소상공인·개인·단체는 생략할 수 있고, 소상공인이 아닌 기업은 정보주체 수와 관계없이 세워야 합니다. 생략해도 안전조치와 교육은 그대로라 작성을 권장합니다.',
      duty: 'REQUIRED_UNLESS_EXEMPT',
      basis: '개인정보 보호법 제29조, 개인정보의 안전성 확보조치 기준 제4조 ①',
      link: 'internal-plan-documents',
      ...(plan !== undefined
        ? done
        : launch.omission === null
          ? open
          : {
              state: 'DONE' as const,
              stateNote: `생략함: ${dateText(launch.omission.recordedAt)} ${launch.omission.recordedByName} 님이 기록`,
              linkId: null,
            }),
    },
  );
  return trained === 'purged' ? list.filter((step) => step.code !== 'privacy-training') : list;
}

function view(
  site: SiteState,
  launch: LaunchState,
  sales: SalesState,
  trained: boolean | 'purged',
  accessNoticeDecided: boolean,
) {
  const list = steps(site, launch, sales, trained, accessNoticeDecided).map((step, index) => {
    const deferrable = step.duty !== 'REQUIRED';
    const deferral = launch.deferrals.get(step.code);
    return {
      code: step.code,
      order: (index + 1) * 100,
      label: step.label,
      reason: step.reason,
      duty: step.duty,
      basis: step.basis,
      state: step.state,
      stateNote: step.stateNote,
      link: step.link,
      linkId: step.linkId,
      deferrable,
      deferred: deferral === undefined || step.state === 'DONE' || !deferrable ? null : deferral,
    };
  });
  const next =
    list.find((step) => step.state === 'OPEN' && step.deferred === null && step.link !== null)
      ?.code ?? null;
  return {
    total: list.length,
    done: list.filter((step) => step.state === 'DONE').length,
    deferred: list.filter((step) => step.deferred !== null).length,
    steps: list,
    next,
  };
}

const omissionView = (launch: LaunchState, site: SiteState) => ({
  omission: launch.omission,
  organizationType: site.legal.organizationType,
  planExists: site.policies.some(
    (policy) =>
      policy.kind === 'INTERNAL_PLAN' &&
      (policy.status === 'CURRENT' || policy.status === 'SCHEDULED'),
  ),
});

export function routeLaunch(
  launch: LaunchState,
  site: SiteState,
  sales: SalesState,
  /** 개인정보취급자 교육 기록이 하나라도 있는지. 모두 파기되었을 수 있으면 `purged`이고 단계를 뺀다 (`CoreLaunchSteps`) */
  trained: boolean | 'purged',
  /** 열람 요구에 답변할 때 넣는 안내 문구를 누구에게 안내할지 정했는지 (`fake-retention.ts`) */
  accessNoticeDecided: boolean,
  host: LaunchHost,
  request: ContentRequest,
): Reply | null {
  const { method, path, body } = request;
  const deferral = /^\/api\/admin\/launch-checklist\/steps\/([^/]+)\/deferral$/.exec(path);
  const isChecklist = path === '/api/admin/dashboard/launch-checklist';
  const isOmission = path === '/api/admin/policy-documents/internal-plan/omission';
  if (!isChecklist && deferral === null && !isOmission) return null;
  if (!host.superAdmin) throw forbidden('이 기능은 최고관리자만 사용할 수 있습니다.');
  if (isChecklist) {
    return method === 'GET'
      ? { status: 200, body: view(site, launch, sales, trained, accessNoticeDecided) }
      : null;
  }
  if (deferral !== null) {
    const code = decodeURIComponent(deferral[1] ?? '');
    const step = steps(site, launch, sales, trained, accessNoticeDecided).find(
      (each) => each.code === code,
    );
    if (step === undefined) throw fieldError('step', '이 사이트에 없는 준비 단계입니다.');
    if (step.duty === 'REQUIRED') throw fieldError('step', '법이 정한 일이라 연기할 수 없습니다.');
    if (method === 'POST') {
      if (step.state !== 'DONE' && !launch.deferrals.has(code)) {
        launch.deferrals.set(code, { at: new Date().toISOString(), by: host.me.displayName });
      }
    } else if (method === 'DELETE') {
      launch.deferrals.delete(code);
    } else {
      return null;
    }
    return { status: 200, body: view(site, launch, sales, trained, accessNoticeDecided) };
  }
  if (method === 'GET') return { status: 200, body: omissionView(launch, site) };
  if (method === 'DELETE') {
    launch.omission = null;
    return { status: 200, body: omissionView(launch, site) };
  }
  if (method !== 'PUT') return null;
  const entity = body['entity'];
  if (typeof entity !== 'string' || !ENTITIES.includes(entity)) {
    throw fieldError('entity', '소상공인, 개인, 단체 가운데 하나를 선택해 주세요.');
  }
  if (body['underTenThousand'] !== true) {
    throw fieldError(
      'underTenThousand',
      '처리하는 정보주체가 1만 명 미만일 때만 생략할 수 있습니다.',
    );
  }
  launch.omission = {
    entity,
    recordedAt: new Date().toISOString(),
    recordedByName: host.me.displayName,
  };
  return { status: 200, body: omissionView(launch, site) };
}
