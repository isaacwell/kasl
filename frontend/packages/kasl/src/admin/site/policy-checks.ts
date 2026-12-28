import type {
  PolicyEnforceAnswer,
  PolicyEnforceItem,
  PolicyEnforceQuestion,
  PolicyKind,
} from '../../api/types.ts';
import { formatDate } from '../../i18n/format.ts';
import type { LawId } from '../legal-basis.ts';
import type { KaslAdminPlainKey, useKaslAdminT } from '../messages/index.ts';

type T = ReturnType<typeof useKaslAdminT>;

/**
 * 문서의 공개 화면 주소(공개 화면의 `PRIVACY_POLICY_PATH`·`CHILD_PRIVACY_PATH`·`TERMS_PATH`와 같다). 내부 관리계획은 공개하지 않아 없다.
 * 시행한 뒤 [홈페이지에 공개된 문서 보기](새 창)가 쓴다
 */
export function policyPublicPath(kind: PolicyKind): string | null {
  switch (kind) {
    case 'PRIVACY_POLICY':
      return '/privacy';
    case 'CHILD_PRIVACY':
      return '/privacy/children';
    case 'TERMS':
      return '/terms';
    case 'INTERNAL_PLAN':
      return null;
  }
}

/** 날짜(`2026-11-27`)를 한국 시간의 날짜로 적는다 */
export const dayText = (value: string, locale: string) =>
  formatDate(`${value}T00:00:00+09:00`, locale);

/** 시행하는 관리자가 본문이 실제와 같다고 확인하는 문장 */
export const READ_LABEL = {
  PRIVACY_POLICY: 'kasl.policy.enforce.read.privacy',
  CHILD_PRIVACY: 'kasl.policy.enforce.read.child',
  INTERNAL_PLAN: 'kasl.policy.enforce.read.plan',
  TERMS: 'kasl.policy.enforce.read.terms',
} as const satisfies Record<PolicyKind, string>;

/** 이용약관의 필수 항목의 근거 법령 */
const TERMS_LAW: Readonly<Record<string, LawId>> = {
  'terms-measures': 'networkAct',
  'terms-restriction': 'termsAct',
  'terms-important': 'termsAct',
  'terms-guest-important': 'termsAct',
  'terms-buyer-important': 'termsAct',
  'terms-no-deemed-consent': 'termsAct',
};

/** 처리방침의 필수 항목 가운데 시행령 제31조의 것. 나머지는 법 제30조다 */
const DECREE_ITEMS: ReadonlySet<string> = new Set([
  'privacy-items',
  'privacy-overseas',
  'privacy-safety',
  'privacy-overseas-direct',
]);

/** 필수 항목의 근거 법령. 내부 관리계획은 안전성 확보조치 기준이다 */
export function itemLaw(id: string): LawId {
  if (id.startsWith('terms-')) return TERMS_LAW[id] ?? 'termsAct';
  if (id.startsWith('plan-')) return 'safetyStandard';
  return DECREE_ITEMS.has(id) ? 'pipaDecree' : 'pipa';
}

/** 필수 항목의 이름과 근거 조문, 그 조문이 요구하는 것. 항목의 목록은 서버가 정하고(`PolicyChecklist`) 글은 이름으로 찾는다 */
export const itemLabel = (id: string, t: T) =>
  t(`kasl.policy.checklist.item.${id}` as KaslAdminPlainKey);
export const itemArticle = (id: string, t: T) =>
  t(`kasl.policy.checklist.item.${id}.article` as KaslAdminPlainKey);
export const itemSummary = (id: string, t: T) =>
  t(`kasl.policy.checklist.item.${id}.summary` as KaslAdminPlainKey);

/** 없어야 하는 조항. 시스템이 확인한 결과가 "있음"이 아니라 "없음"이다 */
const ABSENT_ITEM = 'terms-no-deemed-consent';

/** 시스템이 필수 항목 하나를 판정한 결과의 글 */
export function itemResultText({ id, result }: PolicyEnforceItem, t: T): string {
  switch (result) {
    case 'SAME':
      return t(
        id === ABSENT_ITEM
          ? 'kasl.policy.enforce.system.same.absent'
          : 'kasl.policy.enforce.system.same',
      );
    case 'KEPT':
      return t('kasl.policy.enforce.system.kept');
    case 'NOT_APPLICABLE':
      return t('kasl.policy.enforce.system.notApplicable', {
        basis: t(`kasl.policy.enforce.na.${id}` as KaslAdminPlainKey),
      });
    case 'ASK':
      return t('kasl.policy.enforce.system.ask');
  }
}

/** 필수 항목을 묻는 질문의 답. 굵은 표시와 없어야 하는 조항은 "다른 곳에 적었다"가 아니라 확인이다 */
function itemAnswerText(item: string | null, answer: PolicyEnforceAnswer, t: T): string {
  switch (answer) {
    case 'ELSEWHERE':
      return t('kasl.policy.enforce.q.elsewhere');
    case 'NOT_APPLICABLE':
      return t('kasl.policy.enforce.q.notApplicable');
    case 'CONFIRMED':
      return t(
        item === ABSENT_ITEM
          ? 'kasl.policy.enforce.q.deemed.check'
          : item === 'terms-guest-important'
            ? 'kasl.policy.enforce.q.important.check.guest'
            : item === 'terms-buyer-important'
              ? 'kasl.policy.enforce.q.important.check.buyers'
              : 'kasl.policy.enforce.q.important.check',
      );
  }
}

/** 질문의 답을 고르는 칸의 글이자 시행 기록에 보이는 글 */
export function answerText(
  question: Pick<PolicyEnforceQuestion, 'type' | 'item'>,
  answer: PolicyEnforceAnswer,
  values: { processorName: string; facts: number },
  t: T,
): string {
  switch (question.type) {
    case 'ITEM':
      return itemAnswerText(question.item, answer, t);
    case 'PROCESSOR_NAME':
      return t('kasl.policy.enforce.q.name', { name: values.processorName });
    case 'FACTS':
      return t('kasl.policy.enforce.q.facts', { count: values.facts });
    case 'STALE':
      return t('kasl.policy.enforce.q.stale');
    case 'SECTION':
      return t('kasl.policy.enforce.q.section');
    case 'GUEST_SECTION':
      return t('kasl.policy.enforce.q.guest');
    case 'AGENCY_MISMATCH':
      return t('kasl.policy.enforce.q.agency');
    case 'OVERSEAS_MATCH':
      return t('kasl.policy.enforce.q.overseas');
  }
}

/** 질문이 무엇에 관한 것인지. 필수 항목이면 항목의 이름, 빠진 항목이면 그 제목이다 */
export function questionSubject(
  question: Pick<PolicyEnforceQuestion, 'type' | 'item' | 'details'>,
  t: T,
): string {
  switch (question.type) {
    case 'ITEM':
      return itemLabel(question.item ?? '', t);
    case 'PROCESSOR_NAME':
      return t('kasl.policy.enforce.q.name.title');
    case 'FACTS':
      return t('kasl.policy.enforce.q.facts.title');
    case 'STALE':
      return t('kasl.policy.enforce.q.stale.title');
    case 'SECTION':
    case 'GUEST_SECTION':
      return question.details[0] ?? '';
    case 'AGENCY_MISMATCH':
      return t('kasl.policy.enforce.q.agency.title');
    case 'OVERSEAS_MATCH':
      return t('kasl.policy.enforce.q.overseas.title');
  }
}
