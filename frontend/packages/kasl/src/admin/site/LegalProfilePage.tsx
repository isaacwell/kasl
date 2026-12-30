import { type KaslAdminMessageKey, useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type { LegalNotices, LegalProfileView } from '../../api/types.ts';
import { ErrorState, LoadingState, PageHeader } from '../parts.tsx';
import { LEGAL_PROFILE_URL, useSiteApi } from './site-api.ts';
import { HelpParagraph } from '../../ui/form.tsx';
import { ScaleDutiesGuide, ScaleDutyRecords } from './ScaleDuties.tsx';
import { MsitReportPlace } from './MsitReportPlace.tsx';

/** 질문 3의 예시 표: 행마다 단체의 종류와 답 */
const SENSITIVE_EXAMPLES = [
  'patients',
  'religion',
  'union',
  'party',
  'community',
  'business',
] as const;

/** `SINGLE_PARENT_WELFARE` → `single-parent-welfare`. 메시지 키의 형식을 타입으로도 맞춘다 */
type Kebab<S extends string> = S extends `${infer A}_${infer B}`
  ? `${Lowercase<A>}-${Kebab<B>}`
  : Lowercase<S>;
const kebab = <S extends string>(value: S) => value.toLowerCase().replaceAll('_', '-') as Kebab<S>;

/** 질문 5의 최저가입금액 표(시행령 별표 1의4): 행은 정보주체 수, 열은 매출액 */
const AMOUNT_ROWS = ['small', 'medium', 'large'] as const;
const AMOUNT_COLUMNS = ['low', 'mid', 'high'] as const;

/** 질문 6: 정보보호 최고책임자가 총괄하는 업무(법 제45조의3 ④ 1호 가~바, 사목은 시행령 제36조의7 ⑦) */
const CISO_DUTIES = [
  'plan',
  'audit',
  'risk',
  'training',
  'resources',
  'board',
  'review',
  'vendors',
] as const;

/**
 * 질문 6의 소기업·중기업 판단 표: 중소기업기본법 시행령 별표 1(중소기업 기준)과 별표 3(소기업 기준)의 주된 업종별 평균매출액등(억원 이하).
 * 행 순서와 업종 이름은 별표 1을 따르고, 분류기호는 한국표준산업분류다(별표 비고 1). 별표 3은 임대업을 따로 두지 않고 N 전체를
 * 30억원으로 정한다. 법령이 바뀌면 중소기업기본법 시행령의 별표 1·3 원문과 다시 대조한다.
 * 숫자는 화면에 보이기만 하고 KASL이 셈하지 않아 `ComplianceDefaults`가 아니라 여기에 둔다.
 */
const SME_INDUSTRIES = [
  { id: 'pulp', code: 'C17', sme: 1800, small: 80 },
  { id: 'primary-metal', code: 'C24', sme: 1800, small: 140 },
  { id: 'electrical', code: 'C28', sme: 1800, small: 120 },
  { id: 'apparel', code: 'C14', sme: 1500, small: 120 },
  { id: 'leather', code: 'C15', sme: 1500, small: 120 },
  { id: 'furniture', code: 'C32', sme: 1500, small: 120 },
  { id: 'food', code: 'C10', sme: 1200, small: 120 },
  { id: 'chemical', code: 'C20', sme: 1200, small: 120 },
  { id: 'rubber', code: 'C22', sme: 1200, small: 80 },
  { id: 'fabricated-metal', code: 'C25', sme: 1200, small: 120 },
  { id: 'machinery', code: 'C29', sme: 1200, small: 120 },
  { id: 'motor-vehicle', code: 'C30', sme: 1200, small: 120 },
  { id: 'other-transport', code: 'C31', sme: 1200, small: 80 },
  { id: 'construction', code: 'F', sme: 1200, small: 80 },
  { id: 'wholesale-retail', code: 'G', sme: 1200, small: 60 },
  { id: 'agriculture', code: 'A', sme: 1000, small: 80 },
  { id: 'mining', code: 'B', sme: 1000, small: 80 },
  { id: 'tobacco', code: 'C12', sme: 1000, small: 80 },
  { id: 'textile', code: 'C13', sme: 1000, small: 80 },
  { id: 'wood', code: 'C16', sme: 1000, small: 80 },
  { id: 'coke', code: 'C19', sme: 1000, small: 140 },
  { id: 'electronics', code: 'C26', sme: 1000, small: 120 },
  { id: 'other-manufacturing', code: 'C33', sme: 1000, small: 80 },
  { id: 'utilities', code: 'D', sme: 1000, small: 120 },
  { id: 'water-supply', code: 'E36', sme: 1000, small: 120 },
  { id: 'transport', code: 'H', sme: 1000, small: 100 },
  { id: 'information', code: 'J', sme: 1000, small: 50 },
  { id: 'beverage', code: 'C11', sme: 800, small: 120 },
  { id: 'printing', code: 'C18', sme: 800, small: 80 },
  { id: 'pharmaceutical', code: 'C21', sme: 800, small: 120 },
  { id: 'non-metallic', code: 'C23', sme: 800, small: 120 },
  { id: 'precision', code: 'C27', sme: 800, small: 80 },
  { id: 'sewage', code: 'E', except: 'E36', sme: 800, small: 40 },
  { id: 'business-support', code: 'N', except: 'N76', sme: 800, small: 30 },
  { id: 'repair-machinery', code: 'C34', sme: 600, small: 15 },
  { id: 'professional', code: 'M', sme: 600, small: 30 },
  { id: 'health-welfare', code: 'Q', sme: 600, small: 15 },
  { id: 'arts', code: 'R', sme: 600, small: 30 },
  { id: 'personal-service', code: 'S', except: 'S94', sme: 600, small: 15 },
  { id: 'accommodation', code: 'I', sme: 400, small: 15 },
  { id: 'finance', code: 'K', sme: 400, small: 100 },
  { id: 'real-estate', code: 'L', sme: 400, small: 40 },
  { id: 'rental', code: 'N76', sme: 400, small: 30 },
  { id: 'education', code: 'P', sme: 400, small: 15 },
] as const;

type Index = 1 | 2 | 3 | 4 | 5 | 6 | 7;

/** "이 답변으로 변경되는 것"의 목록 항목. 답에 따라 바뀌는 것이 여럿인 질문만 둔다(머리 문장은 `kasl.legal.q<n>.changes`) */
const CHANGE_ITEMS = {
  1: ['kasl.legal.q1.changes.duty', 'kasl.legal.q1.changes.public'],
  2: [],
  3: [
    'kasl.legal.q3.changes.consent',
    'kasl.legal.q3.changes.policy',
    'kasl.legal.q3.changes.breach',
  ],
  4: [
    'kasl.legal.q4.changes.yes',
    'kasl.legal.q4.changes.no',
    'kasl.legal.q4.changes.reviewYes',
    'kasl.legal.q4.changes.reviewNo',
  ],
  5: [
    'kasl.legal.q5.changes.notice',
    'kasl.legal.q5.changes.review',
    'kasl.legal.q5.changes.alert',
  ],
  6: [
    'kasl.legal.q6.changes.notice',
    'kasl.legal.q6.changes.review',
    'kasl.legal.q6.changes.alert',
  ],
  7: [
    'kasl.legal.q7.changes.reports',
    'kasl.legal.q7.changes.comments',
    'kasl.legal.q7.changes.notice',
    'kasl.legal.q7.changes.policy',
    'kasl.legal.q7.changes.other',
  ],
} as const satisfies Record<Index, readonly KaslAdminMessageKey[]>;
type ChangeItem = (typeof CHANGE_ITEMS)[Index][number];

/**
 * 운영 주체의 법적 성격 (`/legal-profile`, 최고관리자 전용. 답은 보기만 한다).
 *
 * 답은 사이트의 설정 파일(`kasl.legal`)에만 있다. 개발자가 고쳐 배포한다: 운영 중에 답이 바뀌면 이미 쌓인
 * 데이터와 보류가 앞의 답에 맞춰져 있어 검토가 필요하기 때문이다. 일곱 질문마다 지금 답,
 * "왜 묻나요?", "이 답변으로 변경되는 것"을 보인다. 같은 뜻의 글이 새 사이트 생성기의 질문에도 있다(`LegalQuestionTexts`).
 * 이 화면은 사이트의 관리자가 보므로 생성기에 있는 "개발에 미치는 것"과 개발 용어는 두지 않는다.
 * 일곱 질문에 "모름"은 없다: 답이 하나라도 없으면 앱이 시작하지 않는다.
 *
 * 공공기관·학교는 KASL의 지원 대상이 아니어서 그 값으로는 앱이 시작하지 않는다(이 화면에 올 일이 없다).
 * 질문 1의 "왜 묻나요?"에 그 이유와 공공기관의 범위를 정한 법령 원문을 보여 경계에 있는 곳을 운영 주체가 직접 판단하게 한다(KASL이 판정하지 않는다).
 *
 * 질문 5·6(규모에 따른 의무)도 KASL이 판정하지 않는다: 매출액·정보주체 수, 자본금·기업 규모는 KASL이 알 수 없어
 * 시행령의 기준과 면제를 보이고 운영 주체가 고른다. 대상이라고 답한 의무를 했는지는 답 아래의 "의무를 이행한 기록"에 남긴다.
 */
export function LegalProfilePage() {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const state = useQuery({
    queryKey: apiKey(LEGAL_PROFILE_URL),
    queryFn: ({ signal }) => api.legalProfile(signal),
  });

  const header = (
    <PageHeader title={t('kasl.legal.title')} description={t('kasl.legal.description')} />
  );
  if (state.isPending) return <LoadingState />;
  if (isLoadFailed(state)) {
    return (
      <>
        {header}
        <ErrorState onRetry={() => void state.refetch()} />
      </>
    );
  }
  const view = state.data;

  return (
    <>
      {header}
      <div className="mb-6 flex max-w-3xl flex-col gap-2">
        <HelpParagraph subject={t('kasl.legal.title')} moreHelp={t('kasl.legal.lead.more')}>
          {t('kasl.legal.lead')}
        </HelpParagraph>
        <p className="font-bold">{t('kasl.legal.changed')}</p>
      </div>
      <AnswerSummary
        answers={[
          [1, typeAnswer(view)],
          [2, facilitiesAnswer(view)],
          [3, yesNo(view.sensitiveMembership)],
          [4, yesNo(view.telecomBusiness)],
          [5, t(`kasl.legal.damage.${kebab(view.damageGuarantee)}`)],
          [6, t(`kasl.legal.ciso.${kebab(view.ciso)}`)],
          [7, yesNo(view.preventiveMeasureOperator)],
        ]}
      />
      {view.sales && <Sales sales={view.sales} />}
      <div className="flex max-w-3xl flex-col gap-6">
        <Question index={1} id="type" answer={typeAnswer(view)}>
          <PublicInstitutionLaw />
        </Question>
        <Question index={2} id="child" answer={facilitiesAnswer(view)} />
        <Question index={3} id="sensitive" answer={yesNo(view.sensitiveMembership)}>
          <Examples />
        </Question>
        <Question index={4} id="telecom" answer={yesNo(view.telecomBusiness)}>
          <TelecomCriteria />
        </Question>
        <Question
          index={5}
          id="damage"
          answer={t(`kasl.legal.damage.${kebab(view.damageGuarantee)}`)}
        >
          <DamageGuaranteeCriteria />
        </Question>
        <Question index={6} id="ciso" answer={t(`kasl.legal.ciso.${kebab(view.ciso)}`)}>
          <CisoCriteria />
        </Question>
        <Question index={7} id="preventive" answer={yesNo(view.preventiveMeasureOperator)}>
          <PreventiveCriteria />
        </Question>
      </div>
      <Applied view={view} />
      <ScaleDutyRecords />
      <ScaleDutiesGuide />
    </>
  );

  function typeAnswer(profile: LegalProfileView): string {
    return t(`kasl.legal.type.${kebab(profile.organizationType)}`);
  }

  function facilitiesAnswer(profile: LegalProfileView): string {
    const facilities = profile.childProtectionFacilities;
    if (facilities.length === 0) return t('kasl.legal.facility.none');
    return facilities.map((facility) => t(`kasl.legal.facility.${kebab(facility)}`)).join(', ');
  }

  function yesNo(answer: 'YES' | 'NO'): string {
    return t(`kasl.legal.answer.${kebab(answer)}`);
  }
}

/**
 * 물건이나 유료 서비스를 파는 사이트에만 보이는 한 묶음: 개발자가 구성 파일에 선언한 것. 관리자에게는 묻지 않는다.
 * 비영리 단체이면 전자상거래법이 적용된다는 것과 질문 4·6의 답을 다시 보라는 것을 함께 알린다
 */
function Sales({ sales }: { sales: NonNullable<LegalProfileView['sales']> }) {
  const t = useKaslAdminT();
  const rows = [
    ['kinds', sales.kinds.map((kind) => t(`kasl.legal.sales.kind.${kebab(kind)}`)).join(', ')],
    ['buyers', t(sales.guestBuyers ? 'kasl.legal.sales.anyone' : 'kasl.legal.sales.members')],
    ['recurring', t(`kasl.legal.sales.recurring.${kebab(sales.recurring)}`)],
  ] as const;
  return (
    <section
      aria-labelledby="kasl-legal-sales"
      className="border-line rounded-card mb-6 max-w-3xl border p-4"
    >
      <h2 id="kasl-legal-sales" className="mb-2 text-lg font-bold">
        {t('kasl.legal.sales.title')}
      </h2>
      <p className="mb-3">{t('kasl.legal.sales.lead')}</p>
      <dl className="flex flex-col gap-2">
        {rows.map(([id, value]) => (
          <div key={id}>
            <dt className="font-bold">{t(`kasl.legal.sales.${id}`)}</dt>
            <dd>{value}</dd>
          </div>
        ))}
      </dl>
      {sales.nonprofit && <p className="mt-3">{t('kasl.legal.sales.nonprofit')}</p>}
    </section>
  );
}

/**
 * 질문 4의 판단 기준: 전기통신사업법 제2조 6호·7호·12호·14호, 제22조 ①·②·⑤, 시행령 제30조. 비영리 단체의 게시판이나 회사 소개
 * 사이트에 적용되는지는 법령에 분명한 기준이 없어 그 사실을 알리고 운영 주체가 고르게 한다
 */
function TelecomCriteria() {
  const t = useKaslAdminT();
  return (
    <section aria-labelledby="kasl-legal-q4-criteria" className="mt-2">
      <h3 id="kasl-legal-q4-criteria" className="font-bold">
        {t('kasl.legal.q4.criteria.title')}
      </h3>
      <p className="mb-2">{t('kasl.legal.q4.criteria.what')}</p>
      <ol className="list-decimal ps-6">
        <li>{t('kasl.legal.q4.criteria.registered')}</li>
        <li>{t('kasl.legal.q4.criteria.special')}</li>
        <li>{t('kasl.legal.q4.criteria.deemed')}</li>
        <li>
          {t('kasl.legal.q4.criteria.required')} <MsitReportPlace duty="telecom" />
        </li>
        <li>{t('kasl.legal.q4.criteria.none')}</li>
      </ol>
      <p className="mt-2">{t('kasl.legal.q4.criteria.gap')}</p>
    </section>
  );
}

/** 질문 7의 판단 기준: 전기통신사업법 시행령 제30조의6 ① 1호(규모와 관계없음)·2호와 별표 3의2. KASL은 판정하지 않고 운영 주체가 고른다 */
function PreventiveCriteria() {
  const t = useKaslAdminT();
  return (
    <section aria-labelledby="kasl-legal-q7-criteria" className="mt-2">
      <h3 id="kasl-legal-q7-criteria" className="font-bold">
        {t('kasl.legal.q7.criteria.title')}
      </h3>
      <p className="mb-2">{t('kasl.legal.q7.criteria.special')}</p>
      <p className="mb-2">{t('kasl.legal.q7.criteria.general')}</p>
      <ul className="list-disc ps-6">
        <li>{t('kasl.legal.q7.criteria.service')}</li>
        <li>{t('kasl.legal.q7.criteria.excluded')}</li>
        <li>{t('kasl.legal.q7.criteria.scale')}</li>
      </ul>
      <p className="mt-2">{t('kasl.legal.q7.criteria.yearly')}</p>
    </section>
  );
}

/** 일곱 질문과 현재 답을 한 표로: 설명을 펼치지 않고 지금 무엇으로 되어 있는지 훑어본다 */
function AnswerSummary({ answers }: { answers: readonly (readonly [Index, string])[] }) {
  const t = useKaslAdminT();
  return (
    <table className="mb-6 w-full max-w-3xl border-collapse text-left" data-kasl-legal-summary="">
      <caption className="mb-2 text-left text-lg font-bold">
        {t('kasl.legal.summary.caption')}
      </caption>
      <thead>
        <tr>
          <th scope="col" className="border-line border-b p-2">
            {t('kasl.legal.summary.question')}
          </th>
          <th scope="col" className="border-line border-b p-2">
            {t('kasl.legal.current')}
          </th>
        </tr>
      </thead>
      <tbody>
        {answers.map(([index, answer]) => (
          <tr key={index}>
            <th scope="row" className="border-line border-b p-2 font-normal">
              {t(`kasl.legal.q${index}.title`)}
            </th>
            <td className="border-line border-b p-2">{answer}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

/** 질문 하나의 묶음: 제목, 지금 답, 왜 묻나요?, 이 답변으로 변경되는 것(머리 문장과 항목) */
function Question({
  index,
  id,
  answer,
  children,
}: {
  index: Index;
  id: string;
  answer: string;
  children?: React.ReactNode;
}) {
  const t = useKaslAdminT();
  const headingId = `kasl-legal-q${index}`;
  const items: readonly ChangeItem[] = CHANGE_ITEMS[index];
  return (
    <section
      aria-labelledby={headingId}
      className="border-line rounded-card border p-4"
      data-kasl-legal-question={id}
    >
      <h2 id={headingId} className="mb-3 text-lg font-bold">
        {t(`kasl.legal.q${index}.title`)}
      </h2>
      <dl className="mb-3">
        <dt className="font-bold">{t('kasl.legal.current')}</dt>
        <dd>{answer}</dd>
      </dl>
      {/* 담당자는 대개 현재 답을 확인하러 온다. 이유·바뀌는 것·판단 기준은 질문마다 접어 두고 한 번 눌러 연다 */}
      <details data-kasl-legal-explain={id}>
        <summary className="cursor-pointer underline">{t('kasl.legal.explain.summary')}</summary>
        <div className="mt-3">
          <h3 className="font-bold">{t('kasl.legal.why')}</h3>
          <p className="mb-3">{t(`kasl.legal.q${index}.why`)}</p>
          <h3 className="font-bold">{t('kasl.legal.changes')}</h3>
          <p className={items.length === 0 && children === undefined ? '' : 'mb-2'}>
            {t(`kasl.legal.q${index}.changes`)}
          </p>
          {items.length > 0 && (
            <ul className={`list-disc ps-6 ${children === undefined ? '' : 'mb-4'}`}>
              {items.map((item) => (
                <li key={item}>{t(item)}</li>
              ))}
            </ul>
          )}
          {children}
        </div>
      </details>
    </section>
  );
}

/** 질문 1의 판단 근거: 공공기관의 범위를 정한 법령 원문. KASL은 판정하지 않고 운영 주체가 읽고 고른다. 원문은 접어 둔다 */
function PublicInstitutionLaw() {
  const t = useKaslAdminT();
  return (
    <section aria-labelledby="kasl-legal-q1-law" className="mt-2">
      <h3 id="kasl-legal-q1-law" className="font-bold">
        {t('kasl.legal.q1.law.title')}
      </h3>
      <details className="mt-2" data-kasl-legal-original="q1">
        <summary className="cursor-pointer underline">
          {t('kasl.legal.law.original.summary')}
        </summary>
        <blockquote className="border-line mt-2 flex flex-col gap-2 border-s-4 ps-4">
          <p>
            <cite className="block font-bold not-italic">{t('kasl.legal.q1.law.act')}</cite>
            {t('kasl.legal.q1.law.act.text')}
          </p>
          <div>
            <cite className="block font-bold not-italic">{t('kasl.legal.q1.law.decree')}</cite>
            <p>{t('kasl.legal.q1.law.decree.text')}</p>
            <ul className="mt-1 flex flex-col gap-1">
              <li>{t('kasl.legal.q1.law.item1')}</li>
              <li>{t('kasl.legal.q1.law.item2')}</li>
              <li>{t('kasl.legal.q1.law.item3')}</li>
              <li>{t('kasl.legal.q1.law.item4')}</li>
              <li>{t('kasl.legal.q1.law.item5')}</li>
            </ul>
          </div>
          <div>
            <p>{t('kasl.legal.q1.law.amended')}</p>
            <ul className="mt-1 flex flex-col gap-1">
              <li>{t('kasl.legal.q1.law.amended.item3')}</li>
              <li>{t('kasl.legal.q1.law.amended.item3-2')}</li>
            </ul>
          </div>
        </blockquote>
      </details>
    </section>
  );
}

/** 질문 3의 판단 예시 */
function Examples() {
  const t = useKaslAdminT();
  return (
    <table className="w-full border-collapse text-left">
      <caption className="mb-2 text-left font-bold">{t('kasl.legal.q3.examples.caption')}</caption>
      <thead>
        <tr>
          <th scope="col" className="border-line border-b p-2">
            {t('kasl.legal.q3.examples.group')}
          </th>
          <th scope="col" className="border-line border-b p-2">
            {t('kasl.legal.q3.examples.answer')}
          </th>
        </tr>
      </thead>
      <tbody>
        {SENSITIVE_EXAMPLES.map((example) => (
          <tr key={example}>
            <th scope="row" className="border-line border-b p-2 font-normal">
              {t(`kasl.legal.q3.examples.${example}`)}
            </th>
            <td className="border-line border-b p-2">
              {t(`kasl.legal.q3.examples.${example}.answer`)}
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

/** 질문 6의 답으로 적용되는 것: 지정·신고, 지정만, 해당 없음 */
function cisoApplied(
  view: LegalProfileView,
): 'kasl.legal.applied.ciso' | 'kasl.legal.applied.cisoDesignate' | 'kasl.legal.applied.noCiso' {
  if (view.notices.cisoDuty) return 'kasl.legal.applied.ciso';
  return view.ciso === 'DESIGNATE'
    ? 'kasl.legal.applied.cisoDesignate'
    : 'kasl.legal.applied.noCiso';
}

/** 질문 5의 판단 기준: 대상의 두 요건, 면제, 최저가입금액 */
function DamageGuaranteeCriteria() {
  const t = useKaslAdminT();
  return (
    <div className="flex flex-col gap-4">
      <section aria-labelledby="kasl-legal-q5-criteria">
        <h3 id="kasl-legal-q5-criteria" className="font-bold">
          {t('kasl.legal.q5.criteria.title')}
        </h3>
        <ul className="list-disc ps-6">
          <li>{t('kasl.legal.q5.criteria.revenue')}</li>
          <li>{t('kasl.legal.q5.criteria.subjects')}</li>
        </ul>
        <p className="mt-1">{t('kasl.legal.q5.criteria.how')}</p>
        <p className="mt-1">{t('kasl.legal.q5.criteria.scale')}</p>
      </section>
      <section aria-labelledby="kasl-legal-q5-exempt">
        <h3 id="kasl-legal-q5-exempt" className="font-bold">
          {t('kasl.legal.q5.exempt.title')}
        </h3>
        <ul className="list-disc ps-6">
          <li>{t('kasl.legal.q5.exempt.public-interest')}</li>
          <li>{t('kasl.legal.q5.exempt.nonprofit')}</li>
          <li>{t('kasl.legal.q5.exempt.small-business')}</li>
          <li>{t('kasl.legal.q5.exempt.other-law')}</li>
        </ul>
        <p className="mt-1">{t('kasl.legal.q5.exempt.only')}</p>
      </section>
      <table className="w-full border-collapse text-left">
        <caption className="mb-2 text-left font-bold">{t('kasl.legal.q5.amounts.caption')}</caption>
        <thead>
          <tr>
            <th scope="col" className="border-line border-b p-2">
              {t('kasl.legal.q5.amounts.subjects')}
            </th>
            {AMOUNT_COLUMNS.map((column) => (
              <th key={column} scope="col" className="border-line border-b p-2">
                {t(`kasl.legal.q5.amounts.revenue-${column}`)}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {AMOUNT_ROWS.map((row) => (
            <tr key={row}>
              <th scope="row" className="border-line border-b p-2 font-normal">
                {t(`kasl.legal.q5.amounts.${row}`)}
              </th>
              {AMOUNT_COLUMNS.map((column) => (
                <td key={column} className="border-line border-b p-2">
                  {t(`kasl.legal.q5.amounts.${row}.${column}`)}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

/** 질문 6의 판단 기준: 신고 면제, 누가 맡는지, 신고 기한과 자격 */
function CisoCriteria() {
  const t = useKaslAdminT();
  return (
    <section aria-labelledby="kasl-legal-q6-criteria">
      <h3 id="kasl-legal-q6-criteria" className="font-bold">
        {t('kasl.legal.q6.criteria.title')}
      </h3>
      <ol className="mb-2 list-decimal ps-6">
        <li>{t('kasl.legal.q6.criteria.how.none')}</li>
        <li>{t('kasl.legal.q6.criteria.how.designate')}</li>
        <li>{t('kasl.legal.q6.criteria.how.report')}</li>
      </ol>
      <ul className="list-disc ps-6">
        <li>{t('kasl.legal.q6.criteria.exempt')}</li>
        <li>{t('kasl.legal.q6.criteria.deemed')}</li>
        <li>{t('kasl.legal.q6.criteria.who')}</li>
        <li>{t('kasl.legal.q6.criteria.large')}</li>
        <li>{t('kasl.legal.q6.criteria.deadline')}</li>
        <li>{t('kasl.legal.q6.criteria.qualification')}</li>
      </ul>
      <PrivacyPolicyLaw />
      <SmeGuide />
      <h3 id="kasl-legal-q6-duties" className="mt-3 font-bold">
        {t('kasl.legal.q6.duties.title')}
      </h3>
      <ul aria-labelledby="kasl-legal-q6-duties" className="list-disc ps-6">
        {CISO_DUTIES.map((duty) => (
          <li key={duty}>{t(`kasl.legal.q6.duties.${duty}`)}</li>
        ))}
      </ul>
      <p className="mt-1">{t('kasl.legal.q6.duties.optional')}</p>
      <h3 id="kasl-legal-q6-committee" className="mt-3 font-bold">
        {t('kasl.legal.q6.committee.title')}
      </h3>
      <p>{t('kasl.legal.q6.committee.body')}</p>
    </section>
  );
}

/**
 * 질문 6: 중기업의 신고 면제 조건 "처리방침을 공개해야 하는 개인정보처리자가 아닐 것"(망법 시행령 제36조의7 ① 1호 다목 3))이 누구를
 * 가리키는지 원문으로 보인다. 보호법 제30조 ①·②는 모든 개인정보처리자에게 처리방침의 수립·공개를 요구한다.
 */
function PrivacyPolicyLaw() {
  const t = useKaslAdminT();
  return (
    <section aria-labelledby="kasl-legal-q6-policy" className="mt-3">
      <h3 id="kasl-legal-q6-policy" className="font-bold">
        {t('kasl.legal.q6.policy.title')}
      </h3>
      <p>{t('kasl.legal.q6.policy.lead')}</p>
      <details className="mt-2" data-kasl-legal-original="q6">
        <summary className="cursor-pointer underline">
          {t('kasl.legal.law.original.summary')}
        </summary>
        <blockquote className="border-line mt-2 flex flex-col gap-2 border-s-4 ps-4">
          <div>
            <cite className="block font-bold not-italic">{t('kasl.legal.q6.policy.decree')}</cite>
            <p>{t('kasl.legal.q6.policy.decree.text')}</p>
            <ul className="mt-1 flex flex-col gap-1">
              <li>{t('kasl.legal.q6.policy.decree.item1')}</li>
              <li>{t('kasl.legal.q6.policy.decree.item2')}</li>
              <li>{t('kasl.legal.q6.policy.decree.item3')}</li>
              <li>{t('kasl.legal.q6.policy.decree.item4')}</li>
            </ul>
          </div>
          <div>
            <cite className="block font-bold not-italic">{t('kasl.legal.q6.policy.act30')}</cite>
            <p>{t('kasl.legal.q6.policy.act30.para1')}</p>
            <p>{t('kasl.legal.q6.policy.act30.para2')}</p>
          </div>
          <div>
            <cite className="block font-bold not-italic">{t('kasl.legal.q6.policy.act2')}</cite>
            <p>{t('kasl.legal.q6.policy.act2.text')}</p>
          </div>
        </blockquote>
      </details>
      <p className="mt-2">{t('kasl.legal.q6.policy.reading')}</p>
    </section>
  );
}

/**
 * 질문 6: 소기업·중기업인지 판단하는 방법(중소기업기본법 제2조, 시행령 제3조·제4조·제7조·제7조의2·제8조, 별표 1·3). 길어서 접어 둔다.
 * KASL은 매출액·자산총액을 알 수 없어 판정하지 않는다. 비영리 법인·단체에의 적용은 법령에 정함이 없어 빈틈으로 밝히고 운영 주체가 고른다.
 */
function SmeGuide() {
  const t = useKaslAdminT();
  const amount = (value: (typeof SME_INDUSTRIES)[number]['sme' | 'small']) =>
    t(`kasl.legal.q6.sme.amount.${value}`);
  const code = (row: (typeof SME_INDUSTRIES)[number]) =>
    'except' in row
      ? t('kasl.legal.q6.sme.table.except', { code: row.code, except: row.except })
      : row.code;
  return (
    <details className="border-line rounded-card mt-3 border p-4" data-kasl-legal-sme="">
      <summary className="cursor-pointer font-bold">{t('kasl.legal.q6.sme.summary')}</summary>
      <div className="mt-3 flex flex-col gap-4">
        <p>{t('kasl.legal.q6.sme.lead')}</p>
        <section aria-labelledby="kasl-legal-q6-sme-range">
          <h4 id="kasl-legal-q6-sme-range" className="font-bold">
            {t('kasl.legal.q6.sme.range.title')}
          </h4>
          <ul className="list-disc ps-6">
            <li>{t('kasl.legal.q6.sme.range.profit')}</li>
            <li>{t('kasl.legal.q6.sme.range.size')}</li>
            <li>{t('kasl.legal.q6.sme.range.independence')}</li>
            <li>{t('kasl.legal.q6.sme.range.group')}</li>
            <li>{t('kasl.legal.q6.sme.range.grace')}</li>
            <li>{t('kasl.legal.q6.sme.range.period')}</li>
          </ul>
        </section>
        <section aria-labelledby="kasl-legal-q6-sme-split">
          <h4 id="kasl-legal-q6-sme-split" className="font-bold">
            {t('kasl.legal.q6.sme.split.title')}
          </h4>
          <ul className="list-disc ps-6">
            <li>{t('kasl.legal.q6.sme.split.small')}</li>
            <li>{t('kasl.legal.q6.sme.split.medium')}</li>
            <li>{t('kasl.legal.q6.sme.split.neither')}</li>
          </ul>
        </section>
        <section aria-labelledby="kasl-legal-q6-sme-calc">
          <h4 id="kasl-legal-q6-sme-calc" className="font-bold">
            {t('kasl.legal.q6.sme.calc.title')}
          </h4>
          <ul className="list-disc ps-6">
            <li>{t('kasl.legal.q6.sme.calc.revenue')}</li>
            <li>{t('kasl.legal.q6.sme.calc.average')}</li>
            <li>{t('kasl.legal.q6.sme.calc.industry')}</li>
            <li>{t('kasl.legal.q6.sme.calc.assets')}</li>
          </ul>
        </section>
        <div>
          <table className="w-full border-collapse text-left">
            <caption className="mb-2 text-left font-bold">
              {t('kasl.legal.q6.sme.table.caption')}
            </caption>
            <thead>
              <tr>
                <th scope="col" className="border-line border-b p-2">
                  {t('kasl.legal.q6.sme.table.industry')}
                </th>
                <th scope="col" className="border-line border-b p-2">
                  {t('kasl.legal.q6.sme.table.sme')}
                </th>
                <th scope="col" className="border-line border-b p-2">
                  {t('kasl.legal.q6.sme.table.small')}
                </th>
              </tr>
            </thead>
            <tbody>
              {SME_INDUSTRIES.map((row) => (
                <tr key={row.id}>
                  <th scope="row" className="border-line border-b p-2 font-normal">
                    {`${t(`kasl.legal.q6.sme.industry.${row.id}`)} (${code(row)})`}
                  </th>
                  <td className="border-line border-b p-2">{amount(row.sme)}</td>
                  <td className="border-line border-b p-2">{amount(row.small)}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <p className="mt-2">{t('kasl.legal.q6.sme.table.note')}</p>
        </div>
        <section aria-labelledby="kasl-legal-q6-sme-check">
          <h4 id="kasl-legal-q6-sme-check" className="font-bold">
            {t('kasl.legal.q6.sme.check.title')}
          </h4>
          <p>{t('kasl.legal.q6.sme.check.body')}</p>
        </section>
        <section aria-labelledby="kasl-legal-q6-sme-nonprofit">
          <h4 id="kasl-legal-q6-sme-nonprofit" className="font-bold">
            {t('kasl.legal.q6.sme.nonprofit.title')}
          </h4>
          <ul className="list-disc ps-6">
            <li>{t('kasl.legal.q6.sme.nonprofit.scope')}</li>
            <li>{t('kasl.legal.q6.sme.nonprofit.amended')}</li>
            <li>{t('kasl.legal.q6.sme.nonprofit.gap')}</li>
          </ul>
        </section>
      </div>
    </details>
  );
}

/** 지금 답으로 적용되는 것 */
function Applied({ view }: { view: LegalProfileView }) {
  const t = useKaslAdminT();
  const notices: LegalNotices = view.notices;
  const items: { key: string; text: string; place?: 'ciso' | 'telecom' }[] = [];
  const add = (text: string, place?: 'ciso' | 'telecom') => {
    items.push({ key: text, text, ...(place === undefined ? {} : { place }) });
  };
  add(t(notices.provider ? 'kasl.legal.applied.commercial' : 'kasl.legal.applied.noncommercial'));
  if (notices.childProtectionReporter) add(t('kasl.legal.applied.childProtection'));
  add(t(notices.sensitive ? 'kasl.legal.applied.sensitive' : 'kasl.legal.applied.notSensitive'));
  add(
    t(
      notices.communicationsSecrecyBasis
        ? 'kasl.legal.applied.telecom'
        : 'kasl.legal.applied.noTelecom',
    ),
  );
  // 신고했는지는 답으로 알 수 없어 신고해야 하는 경우를 함께 적는다
  if (view.telecomBusiness === 'YES') add(t('kasl.legal.applied.telecomReport'), 'telecom');
  add(
    t(
      notices.damageGuaranteeDuty
        ? 'kasl.legal.applied.damageGuarantee'
        : 'kasl.legal.applied.noDamageGuarantee',
    ),
  );
  add(t(cisoApplied(view)), notices.cisoDuty ? 'ciso' : undefined);
  add(
    t(
      notices.preventiveMeasureDuty
        ? 'kasl.legal.applied.preventive'
        : 'kasl.legal.applied.noPreventive',
    ),
  );
  return (
    <section
      aria-labelledby="kasl-legal-applied"
      className="border-line rounded-card mt-6 max-w-3xl border p-4"
    >
      <h2 id="kasl-legal-applied" className="mb-3 text-lg font-bold">
        {t('kasl.legal.applied.title')}
      </h2>
      <ul className="list-disc ps-6">
        {items.map((item) => (
          <li key={item.key}>
            {item.text}
            {item.place !== undefined && (
              <>
                {' '}
                <MsitReportPlace duty={item.place} />
              </>
            )}
          </li>
        ))}
      </ul>
    </section>
  );
}
