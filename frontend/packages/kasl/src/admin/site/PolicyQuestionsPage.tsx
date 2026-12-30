import {
  type KaslAdminMessageArgs,
  type KaslAdminMessageKey,
  useKaslAdminT,
} from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useHeldWhilePressed } from '../held-while-pressed.ts';
import {
  type ReactNode,
  type SyntheticEvent,
  useEffect,
  useId,
  useLayoutEffect,
  useRef,
  useState,
} from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import { isApiError, isConflict, isPolicyDraftIncomplete } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type {
  PolicyAnswer,
  PolicyDocumentDetail,
  PolicyField,
  PolicyKind,
  PolicyKnownValues,
  PolicyMissingItems,
  PolicyQuestion,
  PolicyQuestionPreview,
  PolicyQuestionsView,
} from '../../api/types.ts';
import { focusByCode, useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { HelpParagraph, type LegalBasisInfo } from '../../ui/form.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { AdminForm, CheckboxField, TextField } from '../AdminForm.tsx';
import { type AdminNavEntry, isNavPath, useAdminNav } from '../AdminLayout.tsx';
import { ACCESS_RULES_PATH } from '../access/access-api.ts';
import { useMe } from '../auth/AuthProvider.tsx';
import { AdminNotFoundPage } from '../auth/pages.tsx';
import { Button, TextLink } from '../Button.tsx';
import { type LawId, useLawBasis } from '../legal-basis.ts';
import {
  ConflictNotice,
  conflictReason,
  useLeaveGuard,
  useReloadLatest,
  conflictStatusText,
} from '../content/edit.tsx';
import { Notice, useNotify } from '../Notice.tsx';
import { DEFAULT_PAGE_SIZE } from '../paging.ts';
import { ErrorState, LoadingState, PageHeader } from '../parts.tsx';
import { StatusBadge } from '../StatusBadge.tsx';
import {
  InternalPlanOmissionPanel,
  useInternalPlanOmissionQuery,
} from '../review/InternalPlanOmission.tsx';
import { PRIVACY_TRAINING_PATH, WORK_HOURS_PATH } from '../review/review-api.ts';
import { POLICY_KIND_LABEL } from './PolicyDocumentsPage.tsx';
import { PolicyApplyDialog } from './PolicyApplyDialog.tsx';
import {
  PLAN_AGENCY,
  CHILD_TRUSTEES,
  PolicyAgencyMismatchNotice,
  TRUSTEES,
  isAgencyMismatch,
} from './PolicyAgencyMismatch.tsx';
import {
  PolicyMissingList,
  type MissingSetting,
  PolicyMissingSettings,
  missingSettingPath,
  useMissingSummary,
} from './PolicyMissingList.tsx';
import {
  type AnswerDraft,
  type DraftsOf,
  type FieldText,
  FieldInput,
  type FieldValue,
  OTHER,
  PreviewBox,
  draftOf,
  helperKey,
  initialDraft,
  isAsked,
  isEmpty,
  isStructured,
  PAYMENT_AGENT,
  reasonGuideKey,
  reasonTextKey,
  requestOf,
  shownFields,
  trusteeNames,
  useGuides,
  useStructuredText,
} from './policy-question-fields.tsx';
import { exampleNames } from './PolicyExampleFill.tsx';
import { ROW_EDIT, type RowText } from './PolicyRowsTable.tsx';
import { describeDuration, describePeriod } from './setting-inputs.tsx';
import {
  BUSINESS_INFO_PATH,
  EDIT_QUERY,
  LEGAL_PROFILE_PATH,
  POLICY_CONTACTS_PATH,
  POLICY_DOCUMENTS_URL,
  SITE_NAME_PATH,
  policyDocumentPath,
  policyListPath,
  policyListTitle,
  policyListUrl,
  policyMissingUrl,
  policyQuestionsPath,
  policyQuestionsUrl,
  useSiteApi,
} from './site-api.ts';
import { type TermsAudience, termsText } from './terms-texts.ts';

type T = ReturnType<typeof useKaslAdminT>;

/** 자리 표시가 없는 문구의 키(표에서 골라 그대로 읽는다) */
type PlainKey = {
  [K in KaslAdminMessageKey]: KaslAdminMessageArgs<K> extends [] ? K : never;
}[KaslAdminMessageKey];

/**
 * 질문이 기대는 조문 (조항은 법령 원문과 대조했다). 법령 이름과 원문 주소는 `legal-basis.ts`에,
 * 여러 질문이 함께 쓰는 조항·요약은 공유 키에 둔다. `options`는 선택지마다의 조문으로, 선택지에는 근거 자리가
 * 없어 (?)의 끝에 붙인다
 */
const BASIS = {
  basis15: {
    law: 'pipa',
    article: 'kasl.policy.questions.basis15.article',
    summary: 'kasl.policy.questions.basis15.summary',
    options: 'kasl.policy.questions.basis15.options',
  },
  basis17: {
    law: 'pipa',
    article: 'kasl.policy.questions.basis17.article',
    summary: 'kasl.policy.questions.basis17.summary',
    options: null,
  },
  basis26: {
    law: 'pipa',
    article: 'kasl.policy.questions.basis26.article',
    summary: 'kasl.policy.questions.basis26.summary',
    options: null,
  },
  basis23: {
    law: 'pipa',
    article: 'kasl.policy.questions.basis23.article',
    summary: 'kasl.policy.questions.basis23.summary',
    options: null,
  },
  basis288: {
    law: 'pipa',
    article: 'kasl.policy.questions.basis288.article',
    summary: 'kasl.policy.questions.basis288.summary',
    options: null,
  },
  basis30: {
    law: 'pipa',
    article: 'kasl.policy.questions.basis30.article',
    summary: 'kasl.policy.questions.basis30.summary',
    options: null,
  },
  basisPlan: {
    law: 'safetyStandard',
    article: 'kasl.policy.questions.basisPlan.article',
    summary: 'kasl.policy.questions.basisPlan.summary',
    options: null,
  },
  basisTermsClause: {
    law: 'termsAct',
    article: 'kasl.policy.questions.basisTermsClause.article',
    summary: 'kasl.policy.questions.basisTermsClause.summary',
    options: null,
  },
  basisTermsMeasures: {
    law: 'networkAct',
    article: 'kasl.policy.questions.basisTermsMeasures.article',
    summary: 'kasl.policy.questions.basisTermsMeasures.summary',
    options: null,
  },
  basisWithdrawal: {
    law: 'ecommerceAct',
    article: 'kasl.policy.questions.basisWithdrawal.article',
    summary: 'kasl.policy.questions.basisWithdrawal.summary',
    options: null,
  },
  basisShipping: {
    law: 'ecommerceAct',
    article: 'kasl.policy.questions.basisShipping.article',
    summary: 'kasl.policy.questions.basisShipping.summary',
    options: null,
  },
  basisChild: {
    law: 'pipa',
    article: 'kasl.policy.questions.basisChild.article',
    summary: 'kasl.policy.questions.basisChild.summary',
    options: null,
  },
} as const satisfies Record<
  string,
  { law: LawId; article: PlainKey; summary: PlainKey; options: PlainKey | null }
>;
type BasisId = keyof typeof BASIS;

interface QuestionText {
  label: PlainKey;
  /** 짧은 이름. 제목이 긴 질문문일 때 미리보기, 답 삭제, (?)·관련 법령 버튼의 이름에 쓴다 */
  short: PlainKey | null;
  /** 제목 아래에 늘 보이는 설명 */
  help: PlainKey | null;
  /** 선택지 묶음 바로 아래에 늘 보이는 글(선택지의 안내가 무엇을 기준으로 하는지) */
  note: PlainKey | null;
  /** (?)로 여는 보조 설명 */
  more: PlainKey | null;
  /** 글을 받는 선택지(`text`, `trustee`)의 글 칸 이름 */
  text: PlainKey | null;
  basis: BasisId | null;
}

/**
 * 질문 문구 한 벌. 키를 `help: '…'`처럼 이름 붙여 적는다: 칸 도움말 테스트(`field-help-text.test.ts`)가 이 모양으로 도움말 키를 찾는다
 */
const q = (text: {
  label: PlainKey;
  short?: PlainKey;
  help?: PlainKey;
  note?: PlainKey;
  more?: PlainKey;
  text?: PlainKey;
  basis?: BasisId;
}): QuestionText => ({
  label: text.label,
  short: text.short ?? null,
  help: text.help ?? null,
  note: text.note ?? null,
  more: text.more ?? null,
  text: text.text ?? null,
  basis: text.basis ?? null,
});

/** 질문마다의 문구. 서버의 질문 이름(`PolicyQuestions`)과 같다 */
const QUESTION_TEXT: Readonly<Record<string, QuestionText>> = {
  // 처리방침
  'identity-basis': q({
    label: 'kasl.policy.questions.q.identity-basis',
    short: 'kasl.policy.questions.q.identity-basis.short',
    help: 'kasl.policy.questions.q.identity-basis.help',
    more: 'kasl.policy.questions.q.identity-basis.more',
    basis: 'basis15',
  }),
  'invite-basis': q({
    label: 'kasl.policy.questions.q.invite-basis',
    short: 'kasl.policy.questions.q.invite-basis.short',
    help: 'kasl.policy.questions.q.invite-basis.help',
    more: 'kasl.policy.questions.q.invite-basis.more',
    basis: 'basis15',
  }),
  'sensitive-items': q({
    label: 'kasl.policy.questions.q.sensitive-items',
    short: 'kasl.policy.questions.q.sensitive-items.short',
    help: 'kasl.policy.questions.q.sensitive-items.help',
    basis: 'basis23',
  }),
  'other-processing': q({
    label: 'kasl.policy.questions.q.other-processing',
    short: 'kasl.policy.questions.q.other-processing.short',
    help: 'kasl.policy.questions.q.other-processing.help',
    basis: 'basis30',
  }),
  'identity-trustee': q({
    label: 'kasl.policy.questions.q.identity-trustee',
    short: 'kasl.policy.questions.q.identity-trustee.short',
    help: 'kasl.policy.questions.q.identity-trustee.help',
    text: 'kasl.policy.questions.q.identity-trustee.text',
    basis: 'basis26',
  }),
  'payment-agent-trustee': q({
    label: 'kasl.policy.questions.q.payment-agent-trustee',
    short: 'kasl.policy.questions.q.payment-agent-trustee.short',
    help: 'kasl.policy.questions.q.payment-agent-trustee.help',
    more: 'kasl.policy.questions.q.payment-agent-trustee.more',
    text: 'kasl.policy.questions.q.payment-agent-trustee.text',
    basis: 'basis26',
  }),
  trustees: q({
    label: 'kasl.policy.questions.q.trustees',
    short: 'kasl.policy.questions.q.trustees.short',
    help: 'kasl.policy.questions.q.trustees.help',
    more: 'kasl.policy.questions.q.trustees.more',
    basis: 'basis26',
  }),
  subcontract: q({
    label: 'kasl.policy.questions.q.subcontract',
    short: 'kasl.policy.questions.q.subcontract.short',
    help: 'kasl.policy.questions.q.subcontract.help',
    more: 'kasl.policy.questions.q.subcontract.more',
    basis: 'basis26',
  }),
  'overseas-backup': q({
    label: 'kasl.policy.questions.q.overseas-backup',
    short: 'kasl.policy.questions.q.overseas-backup.short',
    help: 'kasl.policy.questions.q.overseas-backup.help',
    basis: 'basis288',
  }),
  'overseas-hosting': q({
    label: 'kasl.policy.questions.q.overseas-hosting',
    short: 'kasl.policy.questions.q.overseas-hosting.short',
    help: 'kasl.policy.questions.q.overseas-hosting.help',
    basis: 'basis288',
  }),
  'overseas-relay': q({
    label: 'kasl.policy.questions.q.overseas-relay',
    short: 'kasl.policy.questions.q.overseas-relay.short',
    help: 'kasl.policy.questions.q.overseas-relay.help',
    basis: 'basis288',
  }),
  'overseas-mail': q({
    label: 'kasl.policy.questions.q.overseas-mail',
    short: 'kasl.policy.questions.q.overseas-mail.short',
    help: 'kasl.policy.questions.q.overseas-mail.help',
    basis: 'basis288',
  }),
  'overseas-other': q({
    label: 'kasl.policy.questions.q.overseas-other',
    short: 'kasl.policy.questions.q.overseas-other.short',
    help: 'kasl.policy.questions.q.overseas-other.help',
    basis: 'basis288',
  }),
  'ai-training-role': q({
    label: 'kasl.policy.questions.q.ai-training-role',
    short: 'kasl.policy.questions.q.ai-training-role.short',
    help: 'kasl.policy.questions.q.ai-training-role.help',
    note: 'kasl.policy.questions.q.ai-training-role.optionsNote',
    more: 'kasl.policy.questions.q.ai-training-role.more',
    basis: 'basis17',
  }),
  // 내부 관리계획(안전성 확보조치 기준 제4조 제1항)
  'plan-solo': q({
    label: 'kasl.policy.questions.q.plan-solo',
    short: 'kasl.policy.questions.q.plan-solo.short',
    help: 'kasl.policy.questions.q.plan-solo.help',
    more: 'kasl.policy.questions.q.plan-solo.more',
    basis: 'basisPlan',
  }),
  'plan-agency': q({
    label: 'kasl.policy.questions.q.plan-agency',
    short: 'kasl.policy.questions.q.plan-agency.short',
    help: 'kasl.policy.questions.q.plan-agency.help',
    basis: 'basisPlan',
  }),
  'plan-2': q({
    label: 'kasl.policy.questions.q.plan-2',
    short: 'kasl.policy.questions.q.plan-2.short',
    help: 'kasl.policy.questions.q.plan-2.help',
    more: 'kasl.policy.questions.q.plan-2.more',
    basis: 'basisPlan',
  }),
  'plan-7': q({
    label: 'kasl.policy.questions.q.plan-7',
    short: 'kasl.policy.questions.q.plan-7.short',
    help: 'kasl.policy.questions.q.plan-7.help',
    more: 'kasl.policy.questions.q.plan-7.more',
    basis: 'basisPlan',
  }),
  'plan-11': q({
    label: 'kasl.policy.questions.q.plan-11',
    short: 'kasl.policy.questions.q.plan-11.short',
    help: 'kasl.policy.questions.q.plan-11.help',
    basis: 'basisPlan',
  }),
  // 아동용 개인정보 안내
  'child-other-processing': q({
    label: 'kasl.policy.questions.q.child-other-processing',
    help: 'kasl.policy.questions.q.child-other-processing.help',
    basis: 'basisChild',
  }),
  'child-trustees': q({
    label: 'kasl.policy.questions.q.child-trustees',
    help: 'kasl.policy.questions.q.child-trustees.help',
    basis: 'basisChild',
  }),
  'child-overseas-other': q({
    label: 'kasl.policy.questions.q.child-overseas-other',
    help: 'kasl.policy.questions.q.child-overseas-other.help',
    basis: 'basisChild',
  }),
  'child-admin-ai': q({
    label: 'kasl.policy.questions.q.child-admin-ai',
    help: 'kasl.policy.questions.q.child-admin-ai.help',
    basis: 'basisChild',
  }),
  // 이용약관. AI·자동 프로그램에 의한 가입은 법에 정한 것이 없어 근거가 없다
  'terms-automated-signup': q({
    label: 'kasl.policy.questions.q.terms-automated-signup',
    help: 'kasl.policy.questions.q.terms-automated-signup.help',
  }),
  'terms-eligibility': q({
    label: 'kasl.policy.questions.q.terms-eligibility',
    help: 'kasl.policy.questions.q.terms-eligibility.help',
    basis: 'basisTermsClause',
  }),
  // 회원 없이 방문자의 게시물만 받는 사이트의 약관
  'terms-post-kind': q({
    label: 'kasl.policy.questions.q.terms-post-kind',
    help: 'kasl.policy.questions.q.terms-post-kind.help',
    basis: 'basisTermsMeasures',
  }),
  // 물건이나 유료 서비스를 파는 사이트의 약관
  'terms-sales-withdrawal': q({
    label: 'kasl.policy.questions.q.terms-sales-withdrawal',
    help: 'kasl.policy.questions.q.terms-sales-withdrawal.help',
    basis: 'basisWithdrawal',
  }),
  // 배송하는 물건을 파는 사이트만
  'terms-sales-shipping': q({
    label: 'kasl.policy.questions.q.terms-sales-shipping',
    help: 'kasl.policy.questions.q.terms-sales-shipping.help',
    more: 'kasl.policy.questions.q.terms-sales-shipping.more',
    basis: 'basisShipping',
  }),
};

const OPTION_LABEL = {
  none: 'kasl.policy.questions.option.none',
  text: 'kasl.policy.questions.option.text',
  rows: 'kasl.policy.questions.option.rows',
  trustee: 'kasl.policy.questions.option.trustee',
  'not-trustee': 'kasl.policy.questions.option.not-trustee',
  entrustment: 'kasl.policy.questions.option.entrustment',
  'third-party': 'kasl.policy.questions.option.third-party',
  disallow: 'kasl.policy.questions.option.disallow',
  allow: 'kasl.policy.questions.option.allow',
} as const satisfies Record<string, PlainKey>;

/** 질문에 따라 이름이 다른 선택지(`질문.선택지`) */
const OPTION_LABEL_OF = {
  'payment-agent-trustee.trustee': 'kasl.policy.questions.option.payment-agent-trustee.trustee',
  'payment-agent-trustee.not-used': 'kasl.policy.questions.option.payment-agent-trustee.not-used',
  'trustees.none': 'kasl.policy.questions.option.trustees.none',
  'child-trustees.none': 'kasl.policy.questions.option.trustees.none',
} as const satisfies Record<string, PlainKey>;

/** 근거를 고른 뒤 적는 글 칸의 이름(선택지마다) */
const OPTION_TEXT = {
  law: 'kasl.policy.questions.text.law',
} as const satisfies Record<string, PlainKey>;

/** 급박하거나 긴급한 경우에만 인정되는 처리 근거(제15조 제1항 제5호·제7호) */
const URGENT_BASES: ReadonlySet<string> = new Set(['vital-interest', 'public-safety']);

function lookup<V>(table: Readonly<Record<string, V>>, key: string): V | undefined {
  return Object.hasOwn(table, key) ? table[key] : undefined;
}

function questionText(id: string): QuestionText {
  return (
    lookup<QuestionText>(QUESTION_TEXT, id) ?? q({ label: 'kasl.policy.questions.list.title' })
  );
}

/** 도우미의 단계 하나: 이름, 묻는 질문, 묻는 이유 */
interface StepDefinition {
  title: PlainKey;
  ids: readonly string[];
  intro?: readonly PlainKey[];
  /** 그 질문 하나만 물을 때의 단계 이름(질문 → 문구). 묻지 않는 것(쓰지 않는 AI 등)을 단계 이름에 적지 않는다 */
  alone?: Readonly<Record<string, PlainKey>>;
}

/**
 * 처리방침 도우미의 단계. 칸으로 나눈 질문이 글 상자보다 길어 처리방침의 항목 차례로 여섯으로 나눈다: 처리 근거
 * (회원), 처리하는 개인정보, 위탁, 국외 이전 둘(저장하는 곳, 지나가거나 보내는 곳), 재위탁·AI. 처리 근거의 네
 * 질문이나 국외 이전의 다섯 질문을 한 단계에 두면 선택지마다의 안내와 저장한 수탁자의 칸으로 화면 높이 한도(3,000px)를 넘는다
 */
const PRIVACY_STEPS: readonly StepDefinition[] = [
  {
    title: 'kasl.policy.questions.step.privacy-1',
    ids: ['identity-basis', 'invite-basis'],
  },
  {
    title: 'kasl.policy.questions.step.privacy-2',
    ids: ['sensitive-items', 'other-processing'],
  },
  {
    title: 'kasl.policy.questions.step.privacy-3',
    ids: ['identity-trustee', PAYMENT_AGENT, 'trustees'],
  },
  {
    title: 'kasl.policy.questions.step.privacy-4',
    ids: ['overseas-backup', 'overseas-hosting'],
    intro: ['kasl.policy.questions.overseas.intro', 'kasl.policy.questions.overseas.intro.timing'],
  },
  {
    title: 'kasl.policy.questions.step.privacy-5',
    ids: ['overseas-relay', 'overseas-mail', 'overseas-other'],
  },
  {
    title: 'kasl.policy.questions.step.privacy-6',
    ids: ['subcontract', 'ai-training-role'],
    alone: {
      subcontract: 'kasl.policy.questions.step.privacy-6.subcontract',
      'ai-training-role': 'kasl.policy.questions.step.privacy-6.ai',
    },
  },
];

/**
 * 미리보기를 두는 질문: 고른 답이 다른 문장(조문, 호나 조항의 문단)으로 바뀌어 초안에 들어간다. 여기에 적지 않은 질문에는 미리보기가 없다.
 * 적은 글이나 고른 말이 그대로 들어가는 질문, 문서의 다른 자리를 고르기만 하는 질문, 추가한 항목을 표로 보이는 목록 질문은 적지 않는다: 답이 어디에
 * 들어가는지는 그 칸과 선택지의 안내가 알린다
 */
const PREVIEWED: ReadonlySet<string> = new Set([
  'identity-basis',
  'invite-basis',
  'plan-2',
  'plan-7',
  'plan-11',
  'child-admin-ai',
  'terms-automated-signup',
  'terms-sales-withdrawal',
  'terms-sales-shipping',
]);

interface QuestionStep {
  /** 단계 이름. 단계로 나누지 않으면 null */
  title: PlainKey | null;
  questions: PolicyQuestion[];
  /** 단계의 질문을 왜 묻는지. 질문마다의 설명으로 충분하면 없다 */
  intro?: readonly PlainKey[] | undefined;
  /** 그 질문 하나만 물을 때의 단계 이름 */
  alone?: Readonly<Record<string, PlainKey>> | undefined;
}

/** 지금 묻는 질문에 맞는 단계 이름 */
function stepTitleOf(
  step: QuestionStep,
  asked: (question: PolicyQuestion) => boolean = () => true,
) {
  const [only, ...others] = step.questions.filter(asked);
  return (
    (only !== undefined && others.length === 0 && step.alone !== undefined
      ? lookup<PlainKey>(step.alone, only.id)
      : undefined) ?? step.title
  );
}

/**
 * 질문을 단계로 나눈다. 처리방침만 나누고(내부 관리계획과 아동용 안내, 이용약관은 짧아 한 화면에 묻는다), 질문이 있는 단계가 둘 이상일 때만
 * 나눈다(아니면 한 단계에 서버의 차례대로). 단계에 없는 질문(서버에 새로 생긴 질문)은 마지막 단계의 끝에 둔다
 */
function stepsOf(view: PolicyQuestionsView): QuestionStep[] {
  const whole = [{ title: null, questions: view.questions }];
  const table = view.kind === 'PRIVACY_POLICY' ? PRIVACY_STEPS : null;
  if (table === null) return whole;
  const byId = new Map(view.questions.map((question) => [question.id, question]));
  const placed = new Set(table.flatMap((step) => step.ids));
  const steps: QuestionStep[] = table.map((step) => ({
    title: step.title,
    intro: step.intro,
    alone: step.alone,
    questions: step.ids.flatMap((id) => byId.get(id) ?? []),
  }));
  steps.at(-1)?.questions.push(...view.questions.filter((question) => !placed.has(question.id)));
  const filled = steps.filter((step) => step.questions.length > 0);
  return filled.length > 1 ? filled : whole;
}

/** 오류 칸 이름(`answers.<질문>.…`)의 질문 */
function questionOfField(field: string): string | undefined {
  return /^answers\.([^.[\]]+)/u.exec(field)?.[1];
}

type Errors = Readonly<Record<string, string>>;

/** 열람 청구를 받는 곳. 부서를 따로 두지 않았으면 보호책임자의 연락처로 안내한다(빠진 값이 아니다) */
function accessRequestText(known: PolicyKnownValues, t: T): string {
  if (known.accessRequest === null) return t('kasl.policy.questions.known.accessOfficer');
  return known.accessContactMissing
    ? t('kasl.policy.questions.known.accessContactMissing', { department: known.accessRequest })
    : known.accessRequest;
}

/** 가입 방식의 이름(서버 `member.signup-mode`의 값) */
const SIGNUP_MODE = {
  open: 'kasl.policy.questions.known.signupMode.open',
  approval: 'kasl.policy.questions.known.signupMode.approval',
  invite: 'kasl.policy.questions.known.signupMode.invite',
  closed: 'kasl.policy.questions.known.signupMode.closed',
} as const satisfies Record<string, PlainKey>;

/** 관리자가 가입할 사람을 정하는 가입 방식일 때, 자동 프로그램을 어떻게 걸러 낼 수 있는지 */
const SIGNUP_SCREENED = {
  approval: 'kasl.policy.questions.q.terms-automated-signup.note.approval',
  invite: 'kasl.policy.questions.q.terms-automated-signup.note.invite',
} as const satisfies Record<string, PlainKey>;

/** 내부 관리계획의 "혼자 운영하는지" 질문 */
const PLAN_SOLO = 'plan-solo';

/** 본인확인기관을 수탁자로 적는지 묻는 질문 */
const IDENTITY_TRUSTEE = 'identity-trustee';

/** 이용약관의 AI·자동 프로그램 질문 */
const TERMS_AUTOMATED = 'terms-automated-signup';

/**
 * AI·자동 프로그램 질문 아래에 늘 보이는 안내. 이 답은 약관의 조항만 정하므로, 가입을 실제로 줄이는 것(가입 방식)과 공개 화면을 읽어 가는
 * 로봇(다른 설정)을 함께 알린다
 */
function AutomatedSignupNote({ signupMode }: { signupMode: string }) {
  const t = useKaslAdminT();
  const screened = lookup<PlainKey>(SIGNUP_SCREENED, signupMode);
  const mode = lookup<PlainKey>(SIGNUP_MODE, signupMode);
  return (
    <Notice tone="info">
      <div className="flex flex-col gap-2" data-kasl-terms-automated-note="">
        <p>{t('kasl.policy.questions.q.terms-automated-signup.note.clauseOnly')}</p>
        {screened === undefined ? (
          <>
            <p>
              {t('kasl.policy.questions.q.terms-automated-signup.note.mode', {
                mode: mode === undefined ? signupMode : t(mode),
              })}
            </p>
            <ul className="flex list-disc flex-col gap-1 ps-5">
              <li>{t('kasl.policy.questions.q.terms-automated-signup.note.modes.approval')}</li>
              <li>{t('kasl.policy.questions.q.terms-automated-signup.note.modes.invite')}</li>
            </ul>
          </>
        ) : (
          <p>{t(screened)}</p>
        )}
        <p>{t('kasl.policy.questions.q.terms-automated-signup.note.modeChange')}</p>
        <p>{t('kasl.policy.questions.q.terms-automated-signup.note.crawlers')}</p>
      </div>
    </Notice>
  );
}

interface QuestionFieldProps {
  question: PolicyQuestion;
  draft: AnswerDraft;
  /** 질문마다의 답(다른 질문의 답에 따라 보이는 칸) */
  drafts: DraftsOf;
  errors: Errors;
  /** 목록의 표에서 고친 칸과 없앤 행의 오류를 정리한다 */
  changeErrors: (change: (errors: Errors) => Errors) => void;
  /** 답을 바꾼다. `immediate`이면 미리보기를 곧바로 부른다(라디오·체크박스), 아니면 입력을 멈춘 뒤 */
  onChange: (next: AnswerDraft, immediate: boolean) => void;
  /** 오류가 난 칸으로 초점을 옮기려고 칸을 등록한다(서버의 칸 이름으로) */
  register: (field: string) => (element: HTMLElement | null) => void;
  /** 그 칸으로 초점을 옮긴다(미리보기의 "아직 정하지 않은 칸") */
  onGoTo: (field: string) => void;
  /** 함께 쓰이는 문서의 안내를 질문 목록 위에 한 번만 보였으면 질문에는 짧은 표시만 둔다 */
  sharedOnce: boolean;
  /** 물건이나 유료 서비스를 파는 사이트의 처리방침인지. 수탁자 질문에 택배 업체도 적으라고 알린다 */
  selling: boolean;
  /** 다시 묻지 않는 값. 설정에서 가져온 칸의 빠진 값과 시스템이 아는 수탁자를 보이는 데 쓴다 */
  known: PolicyKnownValues;
  /** 이 질문의 미리보기. 아직 받지 않았으면 없다 */
  preview: PolicyQuestionPreview | undefined;
  /** 이 질문의 답이 다른 질문의 답과 어긋날 때 고르는 칸 아래에 보일 경고. 비교할 질문이 아니면 없다 */
  mismatch?: ReactNode;
  /** 질문 제목의 수준: 단계 제목(h3) 아래면 4, 단계가 없으면 질문 목록(h2) 바로 아래라 3 */
  headingLevel: 3 | 4;
}

/**
 * (?)로 펼치는 글. 줄마다 문단 하나이고, "- "로 시작하는 줄이 이어지면 목록 하나로 그린다.
 * 확인할 곳을 하나씩 짚는 안내가 한 덩어리 글이 되지 않게 한다
 */
function MoreText({ text }: { text: string }) {
  const blocks: { list: boolean; lines: string[] }[] = [];
  for (const line of text.split('\n')) {
    const list = line.startsWith('- ');
    const last = blocks.at(-1);
    if (list && last?.list === true) {
      last.lines.push(line.slice(2));
    } else {
      blocks.push({ list, lines: [list ? line.slice(2) : line] });
    }
  }
  return (
    <div className="flex flex-col gap-2">
      {blocks.map((block) =>
        block.list ? (
          <ul key={block.lines[0]} className="list-disc ps-6">
            {block.lines.map((line) => (
              <li key={line} className="break-words">
                {line}
              </li>
            ))}
          </ul>
        ) : (
          <p key={block.lines[0]}>{block.lines[0]}</p>
        ),
      )}
    </div>
  );
}

/**
 * 질문 하나: 칸들, 법의 빈틈이면 사유 칸, 답이 다른 문장으로 바뀌는 질문이면 그 아래 미리보기.
 * 칸으로 나눈 질문은 질문 이름을 제목(h4)으로 두고 칸마다 이름이 있다. 칸으로 나누지 않은 질문은 질문 이름이 첫 칸의 이름이다
 */
function QuestionField({
  question,
  draft,
  drafts,
  errors,
  changeErrors,
  onChange,
  register,
  onGoTo,
  sharedOnce,
  selling,
  known,
  preview,
  mismatch,
  headingLevel,
}: QuestionFieldProps) {
  const t = useKaslAdminT();
  const text = questionText(question.id);
  const label = t(text.label);
  const short = text.short === null ? label : t(text.short);
  const prefix = `answers.${question.id}`;
  const error = (field: string) => errors[`${prefix}.${field}`];
  const lawBasis = useLawBasis();
  const structuredText = useStructuredText();
  const guides = useGuides();
  const structured = isStructured(question);
  const Heading = headingLevel === 3 ? 'h3' : 'h4';
  const basisEntry = text.basis === null ? null : BASIS[text.basis];
  const basis: LegalBasisInfo | undefined =
    basisEntry === null
      ? undefined
      : lawBasis(basisEntry.law, t(basisEntry.article), t(basisEntry.summary));
  const help = text.help === null ? undefined : t(text.help);
  const answered = !isEmpty(question, draft, drafts);
  // 법에 정해진 기준이 없어 고르는 칸은 선택지 아래에 늘 보이는 문장이 정해져 있다. 질문마다의 이유는 (?)로 연다
  const choiceHelp =
    [
      text.note === null ? undefined : t(text.note),
      question.id === 'trustees' ? t('kasl.policy.questions.contractor') : undefined,
      selling && question.id === 'trustees'
        ? t('kasl.policy.questions.q.trustees.sellingNote')
        : undefined,
      question.lawGap ? t('kasl.policy.questions.lawGap') : undefined,
      // 사유 칸은 답을 고른 뒤에 나타난다: 고르기 전에는 언제 적는지 알린다
      question.lawGap && !answered ? t('kasl.policy.questions.lawGap.later') : undefined,
    ]
      .filter((each) => each !== undefined)
      .join(' ') || undefined;
  const moreParts = [text.more, basisEntry?.options ?? null]
    .filter((key) => key !== null)
    .map((key) => t(key));
  const moreHelp = moreParts.length === 0 ? undefined : <MoreText text={moreParts.join(' ')} />;
  const choice = typeof draft.fields['choice'] === 'string' ? draft.fields['choice'] : '';
  const hasChoice = question.fields.some((field) => field.id === 'choice');
  const kinds = question.kinds.map((kind) => t(POLICY_KIND_LABEL[kind]));
  const fields = shownFields(question, draft, drafts);

  /** 아직 보이지 않는 예시 목록과, 그 목록이 나타나게 하는 칸과 답 */
  const hiddenExamples = question.examples.flatMap((list) => {
    if (fields.some(({ id }) => id === list.field)) return [];
    const when = question.fields.find(({ id }) => id === list.field)?.showWhen ?? null;
    const option = when?.values[0];
    return when === null || when.question !== null || when.negate || option === undefined
      ? []
      : [{ list, by: when.field, option }];
  });
  const exampleNote =
    question.id === 'trustees'
      ? 'kasl.policy.questions.examples.note.trustees'
      : question.id === 'subcontract'
        ? 'kasl.policy.questions.examples.note.subcontract'
        : 'kasl.policy.questions.examples.note.overseas';

  const rootRef = useRef<HTMLDivElement>(null);
  const focusAfterRender = useFocusAfterRender();
  /** 그 선택지를 고르면 사유 칸을 채우는 문장. "직접 입력"처럼 문장이 없는 선택지는 빈 글이다 */
  const reasonOf = (option: string) => {
    const key = reasonTextKey(question, option);
    return key === undefined ? '' : t(key);
  };
  const setField = (id: string, value: FieldValue, immediate: boolean) => {
    // 법의 빈틈인 질문은 고른 선택지에 맞는 사유를 채운다. 직접 고친 사유(지금 선택지의 문장과 다른 글)는 덮어쓰지 않는다
    const own = draft.reason.trim();
    const refill =
      question.lawGap &&
      id === 'choice' &&
      typeof value === 'string' &&
      (own === '' || own === reasonOf(choice));
    onChange(
      {
        ...draft,
        fields: { ...draft.fields, [id]: value },
        ...(refill ? { reason: reasonOf(value) } : {}),
        touched: true,
      },
      immediate,
    );
  };
  const optionLabel = (option: string) => {
    const own = helperKey(`kasl.policy.questions.q.${question.id}.o.${option}`);
    if (own !== undefined) return t(own);
    if (option === OTHER) return t('kasl.policy.questions.option.other');
    const key =
      lookup<PlainKey>(OPTION_LABEL_OF, `${question.id}.${option}`) ??
      lookup<PlainKey>(OPTION_LABEL, option);
    return key === undefined ? option : t(key);
  };
  /** 칸으로 나누지 않은 질문의 칸 문구: 고르는 칸·글 질문은 질문의 문구, 글을 받는 선택지의 칸은 선택지의 글 칸 이름, 행은 수탁자의 칸 이름 */
  const legacyText = (field: PolicyField): FieldText => {
    // 선택지에 딸린 칸(제3자 제공의 근거)은 자기 문구를 쓴다
    if (helperKey(`kasl.policy.questions.q.${question.id}.f.${field.id}`) !== undefined) {
      return structuredText(question.id, field);
    }
    const { guide, otherHelp, columnHelp } = guides(question.id, field);
    const optionHelp = (option: string) => {
      const key = helperKey(`kasl.policy.questions.q.${question.id}.o.${option}.help`);
      return key === undefined ? undefined : t(key);
    };
    const column = (item: { id: string }) =>
      t(
        item.id === 'name'
          ? 'kasl.policy.questions.q.trustees.name'
          : 'kasl.policy.questions.q.trustees.task',
      );
    const shared = { option: optionLabel, optionHelp, otherHelp, column, columnHelp };
    if (field.id === 'text' && hasChoice) {
      const byOption = lookup<PlainKey>(OPTION_TEXT, choice);
      const textLabel =
        byOption !== undefined ? t(byOption) : text.text === null ? short : t(text.text);
      const providers =
        question.id === IDENTITY_TRUSTEE
          ? known.trustees
              .filter((trustee) => trustee.question === IDENTITY_TRUSTEE)
              .map((trustee) => trustee.name)
          : [];
      return {
        ...shared,
        label: textLabel,
        help:
          providers.length === 0
            ? guide
            : t('kasl.policy.questions.q.identity-trustee.providers', {
                providers: providers.join(', '),
              }),
      };
    }
    if (field.id === 'rows') return { ...shared, label: short };
    return { ...shared, label, subject: short, lead: help, help: choiceHelp, moreHelp, basis };
  };
  const fieldText = (field: PolicyField): FieldText => {
    if (!structured) return legacyText(field);
    const own = structuredText(question.id, field);
    return question.lawGap && field.id === 'choice' ? { ...own, help: choiceHelp } : own;
  };
  const trusteeRows: RowText = {
    row: (number) => t('kasl.policy.questions.q.trustees.row', { number }),
    add: t('kasl.policy.questions.q.trustees.add'),
  };
  // 모르는 질문의 오류(`answers.<질문>`)는 첫 칸에 보인다
  const firstField = question.fields[0]?.id;
  const fieldErrors: Errors =
    firstField === undefined || errors[prefix] === undefined
      ? errors
      : {
          ...errors,
          [`${prefix}.${firstField}`]: errors[`${prefix}.${firstField}`] ?? errors[prefix],
        };
  const fieldName = (id: string) => {
    // 법의 빈틈 질문의 사유는 칸의 정의 밖에 있다
    if (id === 'reason') return t('kasl.policy.questions.reason');
    const base = id.endsWith('-other') ? id.slice(0, -'-other'.length) : id;
    const field = question.fields.find((item) => item.id === base);
    if (field === undefined) return id;
    const name = fieldText(field).label;
    return base === id ? name : t('kasl.policy.questions.otherText', { label: name });
  };
  const reasonGuide = reasonGuideKey(question.id);
  const accounts = question.id === PLAN_SOLO ? (known.plan?.adminAccounts ?? null) : null;

  return (
    <div
      ref={rootRef}
      className="border-line flex flex-col gap-4 border-b pb-6"
      data-kasl-policy-question={question.id}
    >
      {(question.added || kinds.length > 1) && (
        <p className="flex flex-wrap items-center gap-2">
          {question.added && (
            <StatusBadge tone="info">{t('kasl.policy.questions.added')}</StatusBadge>
          )}
          {kinds.length > 1 && (
            <span className="text-text-muted text-help" data-kasl-policy-shared="">
              {/* 표시만 홀로 두면 무엇과 함께 쓰이는지 모른다: 짧은 표시에도 문서 이름을 붙인다 */}
              {sharedOnce
                ? t('kasl.policy.questions.sharedMarkOf', {
                    mark: t('kasl.policy.questions.sharedMark'),
                    kinds: kinds.join(', '),
                  })
                : t('kasl.policy.questions.shared', { kinds: kinds.join(', ') })}
            </span>
          )}
        </p>
      )}
      {question.state === 'confirm' && (
        <Notice tone="warning" title={t('kasl.policy.questions.confirm.title')}>
          {t('kasl.policy.questions.confirm.body')}
        </Notice>
      )}
      {question.answer === null && question.derivedAnswer !== null && (
        <p className="text-text-muted" data-kasl-policy-derived="">
          {t('kasl.policy.questions.derived')}
        </p>
      )}
      {structured && (
        <div className="flex flex-col gap-1">
          <Heading className="text-lg font-bold">{label}</Heading>
          {help !== undefined && (
            <HelpParagraph subject={short} basis={basis} moreHelp={moreHelp}>
              {help}
            </HelpParagraph>
          )}
          {question.id === 'subcontract' && (
            <p className="text-text-muted text-help">{t('kasl.policy.questions.contractor')}</p>
          )}
        </div>
      )}
      {fields.map((field) => (
        <div key={field.id} className="flex flex-col gap-1">
          <FieldInput
            questionId={question.id}
            // 칸으로 나눈 질문만 칸마다 필수 여부를 보인다. 이용약관은 질문이 모두 필수이고 다른 질문이 칸으로 나뉘어 있어 함께 보인다
            field={
              // 되풀이 목록의 필수 여부는 표시가 아니라 빈 표의 안내를 정한다: 그대로 둔다. 고른 답에 딸려
              // 나타나는 칸(수탁자의 법인 이름, 근거 법령)은 답을 고른 뒤에 꼭 적어야 하므로 필수라고 보인다
              structured ||
              question.id === TERMS_AUTOMATED ||
              field.kind === 'rows' ||
              field.id !== firstField
                ? field
                : { ...field, required: false }
            }
            text={fieldText(field)}
            draft={draft}
            errors={fieldErrors}
            changeErrors={changeErrors}
            register={register}
            trustees={trusteeNames(drafts, known.trustees)}
            examples={question.examples.find((list) => list.field === field.id)}
            exampleNote={t(exampleNote)}
            {...(field.id === 'rows' && !structured ? { rowText: trusteeRows } : {})}
            onChange={setField}
          />
          {/* 목록이 나타나기 전에도 예시가 있다는 것을 알린다. 답은 관리자가 고른다: 버튼은 목록과 함께 나타난다 */}
          {hiddenExamples
            .filter(({ by }) => by === field.id)
            .map(({ list, option }) => (
              <p
                key={list.field}
                className="text-text-muted text-help wrap-anywhere"
                data-kasl-policy-examples-hint={list.field}
              >
                {t('kasl.policy.questions.examples.hint', {
                  answer: fieldText(field).option(option),
                  names: exampleNames(list),
                })}
              </p>
            ))}
          {/* 서버가 국내에 있어도 맡긴 업체는 수탁자다: 이 질문의 "아니요"를 공개할 것이 없다는 뜻으로 읽지 않게 한다 */}
          {question.id === 'overseas-hosting' && field.id === 'choice' && (
            <div role="status">
              {choice === 'none' && (
                <p className="text-help">{t('kasl.policy.questions.q.overseas-hosting.trustee')}</p>
              )}
            </div>
          )}
          {mismatch !== undefined && field.id === 'choice' && <div role="status">{mismatch}</div>}
          {/* 답할 때 볼 값은 이 질문에만 있다. 계정이 여럿이어도 한 사람이 쓸 수 있어 저장은 막지 않는다 */}
          {accounts !== null && (
            <>
              <p className="text-help" data-kasl-policy-admin-accounts="">
                {t('kasl.policy.questions.q.plan-solo.accounts', { count: accounts })}
              </p>
              <div role="status">
                {choice === 'solo' && accounts > 1 && (
                  <Notice tone="warning">
                    {t('kasl.policy.questions.q.plan-solo.severalAccounts', { count: accounts })}
                  </Notice>
                )}
              </div>
            </>
          )}
        </div>
      ))}
      {question.id === TERMS_AUTOMATED && (known.terms?.signupMode ?? null) !== null && (
        <AutomatedSignupNote signupMode={known.terms?.signupMode ?? ''} />
      )}
      {URGENT_BASES.has(choice) && (
        <Notice tone="warning">{t('kasl.policy.questions.urgentBasis')}</Notice>
      )}
      {question.lawGap && answered && (
        <TextField
          label={t('kasl.policy.questions.reason')}
          help={[
            t('kasl.policy.questions.reason.help'),
            // 예는 마침표 없이 끝나므로 맨 뒤에 둔다
            reasonGuide === undefined ? undefined : t(reasonGuide),
          ]
            .filter((each) => each !== undefined)
            .join(' ')}
          required
          autoComplete="off"
          maxLength={300}
          value={draft.reason}
          error={error('reason')}
          inputRef={register(`${prefix}.reason`)}
          onChange={(value) => {
            onChange({ ...draft, reason: value, touched: true }, false);
          }}
        />
      )}
      {question.state === 'confirm' && (
        <CheckboxField
          label={t('kasl.policy.questions.confirm.check')}
          value={draft.confirmed}
          onChange={(confirmed) => {
            onChange({ ...draft, confirmed }, false);
          }}
        />
      )}
      {PREVIEWED.has(question.id) && (
        <PreviewBox
          label={short}
          preview={preview}
          answered={answered}
          fieldLabel={fieldName}
          onGoTo={(id) => {
            onGoTo(`${prefix}.${id}`);
          }}
          // 칸으로 나눈 질문은 질문 제목 아래, 나누지 않은 질문은 제목이 없어 질문과 같은 수준
          level={structured ? (headingLevel === 3 ? 4 : 5) : headingLevel}
        />
      )}
      {answered && (
        <p>
          <Button
            size="sm"
            aria-label={t('kasl.policy.questions.clearOf', { label: short })}
            onClick={() => {
              onChange({ ...draftOf(null), touched: true }, true);
              announce(t('kasl.policy.questions.cleared'));
              // 이 버튼은 답이 있을 때만 보인다: 다시 답할 첫 칸으로 간다
              focusAfterRender(
                () =>
                  rootRef.current?.querySelector<HTMLElement>('input, textarea') ??
                  rootRef.current?.querySelector<HTMLElement>('[role="combobox"]') ??
                  null,
              );
            }}
          >
            {t('kasl.policy.questions.clear')}
          </Button>
        </p>
      )}
    </div>
  );
}

/** "이미 정한 항목"의 한 줄: 이름의 문구 키와 값. `missing`이면 입력하지 않은 값, `more`는 이름 옆 (?)의 글 */
interface KnownRow {
  key: PlainKey;
  value: string;
  missing?: boolean;
  more?: PlainKey;
}

/** 이미 정한 항목의 묶음. 어디에서 변경하는지는 묶음마다 한 번만 적는다 */
interface KnownGroup {
  title: PlainKey;
  rows: readonly KnownRow[];
  /** 변경하는 화면(주소, 링크의 문구) */
  links?: readonly (readonly [string, PlainKey])[];
  /** 화면이 아니라 사이트 개발자가 변경하는 값의 안내 */
  note?: PlainKey;
}

/** 교육 일정의 값: 개인정보취급자 교육 화면과 같은 말로 보인다 */
const TRAINING_VALUES = {
  YEARLY: 'kasl.review.training.schedule.interval.YEARLY',
  HALF_YEARLY: 'kasl.review.training.schedule.interval.HALF_YEARLY',
  BEFORE_ACCESS: 'kasl.review.training.schedule.firstTraining.BEFORE_ACCESS',
  WITHIN_7_DAYS: 'kasl.review.training.schedule.firstTraining.WITHIN_7_DAYS',
  WITHIN_30_DAYS: 'kasl.review.training.schedule.firstTraining.WITHIN_30_DAYS',
  ONLINE: 'kasl.review.training.schedule.methods.ONLINE',
  HANDOUT: 'kasl.review.training.schedule.methods.HANDOUT',
  IN_PERSON: 'kasl.review.training.schedule.methods.IN_PERSON',
  EXTERNAL: 'kasl.review.training.schedule.methods.EXTERNAL',
} as const satisfies Record<string, PlainKey>;

const AI_TRAINING = {
  used: 'kasl.policy.questions.known.aiTraining.used',
  'not-used': 'kasl.policy.questions.known.aiTraining.not-used',
} as const satisfies Record<string, PlainKey>;

const UNDER_14 = {
  block: 'kasl.policy.questions.known.under14.block',
  'guardian-consent': 'kasl.policy.questions.known.under14.guardian-consent',
} as const satisfies Record<string, PlainKey>;

const SALES_KIND = {
  goods: 'kasl.policy.questions.known.salesKinds.goods',
  digital: 'kasl.policy.questions.known.salesKinds.digital',
  service: 'kasl.policy.questions.known.salesKinds.service',
} as const satisfies Record<string, PlainKey>;

const SALES_BUYERS = {
  members: 'kasl.policy.questions.known.salesBuyers.members',
  anyone: 'kasl.policy.questions.known.salesBuyers.anyone',
} as const satisfies Record<string, PlainKey>;

const SALES_RECURRING = {
  none: 'kasl.policy.questions.known.salesRecurring.none',
  'prorated-refund': 'kasl.policy.questions.known.salesRecurring.prorated-refund',
  'period-end-or-refund': 'kasl.policy.questions.known.salesRecurring.period-end-or-refund',
} as const satisfies Record<string, PlainKey>;

const SALES_ESCROW = {
  deposit: 'kasl.policy.questions.known.salesEscrow.deposit',
  insurance: 'kasl.policy.questions.known.salesEscrow.insurance',
  'not-applicable': 'kasl.policy.questions.known.salesEscrow.not-applicable',
  unset: 'kasl.policy.questions.known.salesEscrow.unset',
} as const satisfies Record<string, PlainKey>;

type PolicyTermsValues = NonNullable<PolicyKnownValues['terms']>;
type TermsSales = NonNullable<PolicyTermsValues['sales']>;

/** 파는 것의 이름을 쉼표로 이은 글 */
const salesKindsText = (sales: TermsSales, t: T) =>
  sales.kinds
    .map((kind) => {
      const key = lookup<PlainKey>(SALES_KIND, kind);
      return key === undefined ? kind : t(key);
    })
    .join(', ');

/** 이용약관의 판매에 관한 값: 관리자가 사업자 정보에서 변경하는 것과 개발자가 설정 파일에서 변경하는 것 */
function salesGroups(
  sales: TermsSales,
  setting: (key: PlainKey, value: string | null) => KnownRow,
  t: T,
): KnownGroup[] {
  const name = (names: Readonly<Record<string, PlainKey>>, value: string) => {
    const key = lookup<PlainKey>(names, value);
    return key === undefined ? value : t(key);
  };
  return [
    {
      title: 'kasl.policy.questions.known.group.business',
      rows: [
        setting('kasl.policy.questions.known.salesContact', sales.contact),
        ...(sales.escrow === null
          ? []
          : [
              {
                key: 'kasl.policy.questions.known.salesEscrow',
                value: name(SALES_ESCROW, sales.escrow),
              } as const,
            ]),
      ],
      links: [[BUSINESS_INFO_PATH, 'kasl.policy.questions.known.change.businessInfo']],
    },
    {
      title: 'kasl.policy.questions.known.group.sales',
      rows: [
        { key: 'kasl.policy.questions.known.salesKinds', value: salesKindsText(sales, t) },
        { key: 'kasl.policy.questions.known.salesBuyers', value: name(SALES_BUYERS, sales.buyers) },
        {
          key: 'kasl.policy.questions.known.salesRecurring',
          value: name(SALES_RECURRING, sales.recurring),
        },
      ],
      note: 'kasl.policy.questions.known.configFile',
    },
  ];
}

/**
 * 이용약관 초안이 설정 파일에서 채우는 값. 사이트에 없는 값은 줄을 두지 않는다: 초안도 그 조항이나 문장을 넣지 않으므로 "[작성 필요]"로
 * 남는 것이 없다
 */
function termsFileRows(terms: PolicyTermsValues, t: T): KnownRow[] {
  const name = (table: Readonly<Record<string, PlainKey>>, value: string) => {
    const key = lookup<PlainKey>(table, value);
    return key === undefined ? value : t(key);
  };
  // 회원 모듈이 없는 사이트에는 가입 방식이 없고, 회원의 게시물에 관한 값도 없다
  const members = terms.signupMode !== null;
  const rows: KnownRow[] = [];
  if (terms.signupMode !== null) {
    rows.push({
      key: 'kasl.policy.questions.known.signupMode',
      value: name(SIGNUP_MODE, terms.signupMode),
    });
  }
  if (terms.under14 !== null) {
    rows.push({ key: 'kasl.policy.questions.known.under14', value: name(UNDER_14, terms.under14) });
  }
  if (terms.approvalRetention !== null) {
    rows.push({
      key: 'kasl.policy.questions.known.approvalRetention',
      value: describePeriod(terms.approvalRetention, t),
    });
  }
  if (terms.dormantPurge !== null) {
    rows.push({
      key: 'kasl.policy.questions.known.dormantPurge',
      value:
        terms.dormantPurge === 'off'
          ? t('kasl.policy.questions.known.dormantPurge.off')
          : describePeriod(terms.dormantPurge, t),
    });
  }
  if (members) {
    rows.push({
      key: 'kasl.policy.questions.known.uploads',
      value: t(
        terms.uploads ? 'kasl.policy.questions.known.used' : 'kasl.policy.questions.known.notUsed',
      ),
    });
  }
  return rows;
}

/** 댓글 설정 화면(선택 모듈). 그 메뉴가 보이는 관리자만 링크로 간다 */
const COMMENT_SETTINGS_PATH = '/comment-settings';

/**
 * 이용약관 초안이 댓글 설정에서 채우는 값. 관리자가 [댓글 설정]에서 직접 변경하므로 개발자에게 요청하라고 하지 않는다. 그 메뉴가 보이지
 * 않으면(`canOpen`) 댓글을 쓰는 사이트에는 권한이 있는 관리자에게, 댓글이 없는 사이트에는 개발자에게 요청하라고 한다
 */
function commentGroup(terms: PolicyTermsValues, canOpen: boolean, t: T): KnownGroup {
  const used = (value: boolean) =>
    t(value ? 'kasl.policy.questions.known.used' : 'kasl.policy.questions.known.notUsed');
  const members = terms.signupMode !== null;
  const rows: KnownRow[] = [];
  if (members) {
    rows.push({ key: 'kasl.policy.questions.known.comments', value: used(terms.comments) });
  }
  // 구매자용 약관에는 게시물의 조항이 없다
  if (terms.guestComments || (!members && terms.audience !== 'BUYERS')) {
    rows.push({
      key: 'kasl.policy.questions.known.guestComments',
      value: used(terms.guestComments),
    });
  }
  return {
    title: 'kasl.policy.questions.known.group.comments',
    rows,
    ...(canOpen
      ? { links: [[COMMENT_SETTINGS_PATH, 'kasl.policy.questions.known.change.comments']] as const }
      : {
          note:
            terms.comments || terms.guestComments
              ? 'kasl.policy.questions.known.commentSettings'
              : 'kasl.policy.questions.known.configFile',
        }),
  };
}

/**
 * 비어 있으면 초안을 만들 수 없는 설정. 판정은 서버의 것(`missing`)이고, 받지 못했을 때만 보이는 값으로 정한다(내부 관리계획의 직위처럼
 * 문서마다 다른 것은 서버가 안다)
 */
function requiredSettings(
  kind: PolicyKind,
  known: PolicyKnownValues,
  missing: PolicyMissingItems | undefined,
): readonly MissingSetting[] {
  if (missing !== undefined) return missing.settings;
  const found: MissingSetting[] = known.processorName === null ? ['PROCESSOR_NAME'] : [];
  if (kind === 'TERMS') {
    if (known.terms?.siteName === null) found.push('SITE_NAME');
    if (known.terms?.sales?.contact === null) found.push('BUSINESS_INFO');
  }
  // 아동용 안내에는 보호책임자의 성명을 적지 않는다. 이용약관은 문의를 받는 곳으로 적고, 구매자용 약관은 사업자 정보의 연락처를 적는다
  if (kind !== 'CHILD_PRIVACY' && known.terms?.audience !== 'BUYERS' && known.officer === null) {
    found.push('OFFICER');
  }
  return found;
}

/** 다른 질문으로 가는 자리: 이 화면의 질문이면 그 자리로 옮기는 버튼, 아니면 내부 관리계획 도우미의 링크 */
function GoToQuestion({
  id,
  here,
  onGo,
  children,
}: {
  id: string;
  here: boolean;
  onGo: (id: string) => void;
  children: ReactNode;
}) {
  return here ? (
    <Button
      size="sm"
      onClick={() => {
        onGo(id);
      }}
    >
      {children}
    </Button>
  ) : (
    <TextLink to={policyQuestionsPath('INTERNAL_PLAN', undefined, id)}>{children}</TextLink>
  );
}

/** 개인정보 보호책임자의 직위를 적는 문서인지. 이용약관과 아동용 안내에는 직위를 적지 않으므로 비어도 빠진 값이 아니다 */
const writesTitle = (kind: PolicyKind) => kind === 'PRIVACY_POLICY' || kind === 'INTERNAL_PLAN';

/** 비어도 초안을 만들 수 있고 "[작성 필요]"로 남지도 않는 값. 그 문서에 적는 것만 센다 */
function optionalMissing(kind: PolicyKind, known: PolicyKnownValues, t: T): string[] {
  const names: string[] = [];
  if (writesTitle(kind) && known.officerTitleMissing) {
    names.push(t('kasl.policy.questions.known.officerTitle'));
  }
  if ((kind === 'PRIVACY_POLICY' || kind === 'CHILD_PRIVACY') && known.accessContactMissing) {
    names.push(t('kasl.policy.questions.known.accessContact'));
  }
  return names;
}

/**
 * 이 문서와 관계있는 묶음: 운영 주체와 책임자, 관리자 계정과 접속(내부 관리계획만), 보관 기간, 운영 주체의 법적 성격(내부 관리계획만), 회원과 게시물(이용약관만), 댓글(이용약관만), AI
 */
function knownGroups(
  kind: PolicyKind,
  known: PolicyKnownValues,
  nav: readonly AdminNavEntry[],
  t: T,
): KnownGroup[] {
  const filled = (key: PlainKey, value: string | null, empty: PlainKey): KnownRow =>
    value === null ? { key, value: t(empty), missing: true } : { key, value };
  /** 화면에서 정하는 값 */
  const setting = (key: PlainKey, value: string | null) =>
    filled(key, value, 'kasl.policy.questions.known.missingSetting');
  /** 설정 파일의 값. 비면 초안에 "[작성 필요]"로 남는다 */
  const file = (key: PlainKey, value: string | null) =>
    filled(key, value, 'kasl.policy.questions.known.missing');
  const days = (value: string | null) =>
    value === null
      ? null
      : value === '0'
        ? t('kasl.policy.questions.known.noBackup')
        : t('kasl.policy.questions.known.days', { days: value });
  const period = (value: string | null) => (value === null ? null : describePeriod(value, t));
  const onOff = (value: boolean) =>
    t(value ? 'kasl.policy.questions.known.used' : 'kasl.policy.questions.known.notUsed');

  const terms = kind === 'TERMS' ? known.terms : null;
  const plan = kind === 'INTERNAL_PLAN' ? known.plan : null;
  const officer = setting(
    'kasl.policy.questions.known.officer',
    known.officer !== null && known.officerTitleMissing && writesTitle(kind)
      ? t('kasl.policy.questions.known.officerTitleMissing', { officer: known.officer })
      : known.officer,
  );
  const groups: KnownGroup[] = [
    {
      title: 'kasl.policy.questions.known.group.officer',
      rows: [
        setting('kasl.policy.questions.known.processorName', known.processorName),
        // 아동용 안내에는 보호책임자의 성명을 적지 않으므로 비어도 빠진 값이 아니다
        ...(terms?.audience === 'BUYERS'
          ? // 구매자용 약관에는 보호책임자를 적지 않는다
            []
          : [kind === 'CHILD_PRIVACY' ? { key: officer.key, value: officer.value } : officer]),
        ...(kind === 'TERMS'
          ? terms === null
            ? []
            : [setting('kasl.policy.questions.known.siteName', terms.siteName)]
          : [
              {
                key: 'kasl.policy.questions.known.accessRequest',
                value: accessRequestText(known, t),
              } as const,
            ]),
      ],
      links: [
        [POLICY_CONTACTS_PATH, 'kasl.policy.questions.known.change.contacts'],
        ...(terms === null
          ? []
          : ([[SITE_NAME_PATH, 'kasl.policy.questions.known.change.siteName']] as const)),
      ],
    },
  ];
  if (plan !== null) {
    const access = (key: PlainKey, value: boolean | null): KnownRow[] =>
      value === null ? [] : [{ key, value: onOff(value) }];
    groups.push({
      title: 'kasl.policy.questions.known.group.admin',
      rows: [
        {
          key: 'kasl.policy.questions.known.adminAccounts',
          value: t('kasl.policy.questions.known.adminAccounts.count', {
            count: plan.adminAccounts,
          }),
        },
        ...(plan.sessionIdleTimeout === null
          ? []
          : [
              {
                key: 'kasl.policy.questions.known.sessionIdle',
                value: describeDuration(plan.sessionIdleTimeout, t),
              } as const,
            ]),
        ...access('kasl.policy.questions.known.domesticOnly', plan.domesticOnly),
        ...access('kasl.policy.questions.known.allowOnly', plan.allowOnly),
        {
          key: 'kasl.policy.questions.known.workHours',
          value: plan.workHours ?? t('kasl.policy.questions.known.workHours.unset'),
        },
      ],
      links: [
        [ACCESS_RULES_PATH, 'kasl.policy.questions.known.change.accessRules'],
        [WORK_HOURS_PATH, 'kasl.policy.questions.known.change.workHours'],
      ],
      note: 'kasl.policy.questions.known.adminFile',
    });
    if (plan.trainingInterval !== null && plan.trainingStart !== null) {
      const training = (key: PlainKey, values: string[]): KnownRow => ({
        key,
        value: values
          .map((value) => {
            const label = lookup<PlainKey>(TRAINING_VALUES, value);
            return label === undefined ? value : t(label);
          })
          .join(', '),
      });
      groups.push({
        title: 'kasl.policy.questions.known.group.training',
        rows: [
          training('kasl.review.training.schedule.interval', [plan.trainingInterval]),
          training('kasl.review.training.schedule.firstTraining', [plan.trainingStart]),
          training('kasl.review.training.schedule.methods', plan.trainingMethods),
        ],
        links: [[PRIVACY_TRAINING_PATH, 'kasl.policy.questions.known.change.training']],
      });
    }
  }
  const backup = file('kasl.policy.questions.known.backupDays', days(known.backupDays));
  groups.push({
    title: 'kasl.policy.questions.known.group.retention',
    rows:
      kind === 'TERMS'
        ? // 약관은 백업 날수를 모르면 그 문장을 넣지 않는다: 빠진 값이 아니다
          known.backupDays === null || terms?.audience === 'BUYERS'
          ? []
          : [backup]
        : [
            backup,
            file('kasl.policy.questions.known.accessLogDays', days(known.accessLogDays)),
            file('kasl.policy.questions.known.privacyRecords', period(known.privacyRecords)),
            ...(known.reportRecords === null
              ? []
              : [file('kasl.policy.questions.known.reportRecords', period(known.reportRecords))]),
          ],
    note: 'kasl.policy.questions.known.configFile',
  });
  if (plan !== null && plan.incidentReport !== null) {
    groups.push({
      title: 'kasl.policy.questions.known.group.legal',
      rows: [
        {
          key: 'kasl.policy.questions.known.incident',
          value: t(
            plan.incidentReport
              ? 'kasl.policy.questions.known.incident.yes'
              : 'kasl.policy.questions.known.incident.no',
          ),
          more: 'kasl.policy.questions.known.incident.more',
        },
        ...(plan.incidentReportReason === null
          ? []
          : [
              {
                key: 'kasl.policy.questions.known.incident.reason',
                value: plan.incidentReportReason,
              } as const,
            ]),
      ],
      links: [[LEGAL_PROFILE_PATH, 'kasl.policy.questions.known.change.legal']],
    });
  }
  if (terms !== null) {
    groups.push({
      title: 'kasl.policy.questions.known.group.members',
      rows: termsFileRows(terms, t),
      note: 'kasl.policy.questions.known.configFile',
    });
    groups.push(commentGroup(terms, isNavPath(nav, COMMENT_SETTINGS_PATH), t));
  }
  if (terms !== null && terms.sales !== null) {
    groups.push(...salesGroups(terms.sales, setting, t));
  }
  if (kind !== 'TERMS' && known.aiProvider !== null) {
    const trainingKey =
      known.aiTraining === null ? undefined : lookup<PlainKey>(AI_TRAINING, known.aiTraining);
    groups.push({
      title: 'kasl.policy.questions.known.group.ai',
      rows: [
        file('kasl.policy.questions.known.aiProvider', known.aiRecipient),
        file(
          'kasl.policy.questions.known.aiTraining',
          trainingKey === undefined ? known.aiTraining : t(trainingKey),
        ),
        file('kasl.policy.questions.known.aiRetention', known.aiRetention),
      ],
      note: 'kasl.policy.questions.known.configFile',
    });
  }
  return groups.filter((group) => group.rows.length > 0);
}

/** 묶음 하나: 제목, 값의 목록, 변경하는 곳. 경고 상자에 이미 있는 자리(`linked`)로는 링크를 또 두지 않는다 */
function KnownGroupView({
  group,
  linked = [],
  t,
}: {
  group: KnownGroup;
  linked?: readonly string[];
  t: T;
}) {
  const headingId = useId();
  const links = (group.links ?? []).filter(([path]) => !linked.includes(path));
  return (
    <section aria-labelledby={headingId} className="flex flex-col gap-1">
      <h3 id={headingId} className="font-bold">
        {t(group.title)}
      </h3>
      <dl className="flex flex-col gap-1">
        {group.rows.map((row) => (
          <div key={row.key} className="flex flex-wrap gap-x-3">
            <dt className="font-medium">{t(row.key)}</dt>
            <dd className="wrap-anywhere">
              {row.more === undefined ? (
                row.value
              ) : (
                <HelpParagraph subject={t(row.key)} moreHelp={t(row.more)}>
                  {row.value}
                </HelpParagraph>
              )}
            </dd>
          </div>
        ))}
      </dl>
      {links.length > 0 && (
        <p className="flex flex-wrap gap-x-4">
          {links.map(([path, label]) => (
            <TextLink key={path} to={path}>
              {t(label)}
            </TextLink>
          ))}
        </p>
      )}
      {group.note !== undefined && <p className="text-text-muted text-help">{t(group.note)}</p>}
    </section>
  );
}

/**
 * 다시 묻지 않는 값: 다른 메뉴와 설정 파일에서 온 값을 묶음으로 보인다. 입력하지 않은 값이 있는 묶음은 펼쳐 두고 나머지는 접는다.
 *
 * 비어서 초안을 막는 설정과 "[작성 필요]"로 남는 설정 파일의 값은 경고 상자가 알리고, 비어도 되는 값은 보통 글로 선택이라고 알린다.
 * 첫 단계에는 위의 상자(`PolicyMissingSettings`)가 빈 설정을 이미 하나씩 알리므로 되풀이하지 않는다(`listedAbove`).
 */
function KnownValues({
  kind,
  known,
  missing: missingItems,
  listedAbove,
  t,
}: {
  kind: PolicyKind;
  known: PolicyKnownValues;
  /** 서버가 알려 준 빠진 항목. 받지 못했으면 없다 */
  missing: PolicyMissingItems | undefined;
  listedAbove: boolean;
  t: T;
}) {
  const headingId = useId();
  const groups = knownGroups(kind, known, useAdminNav(), t);
  const incomplete = groups.filter((group) => group.rows.some((row) => row.missing === true));
  const complete = groups.filter((group) => !incomplete.includes(group));
  const required = requiredSettings(kind, known, missingItems);
  const warned = listedAbove ? [] : required;
  // 설정 파일의 값은 변경하는 화면이 없는 묶음에 있다
  const files = incomplete
    .filter((group) => group.links === undefined)
    .flatMap((group) => group.rows.filter((row) => row.missing === true))
    .map((row) => t(row.key));
  const optional = optionalMissing(kind, known, t);
  const settingName = (item: MissingSetting) => t(`kasl.policy.questions.missing.setting.${item}`);
  const onlyContacts = warned.every((item) => missingSettingPath(item) === POLICY_CONTACTS_PATH);
  const warning = (warned.length > 0 || files.length > 0) && (
    <Notice
      tone="warning"
      {...(warned.length === 0
        ? {}
        : {
            actions: onlyContacts ? (
              <TextLink to={POLICY_CONTACTS_PATH}>{t('kasl.policy.missingContacts.link')}</TextLink>
            ) : (
              warned.map((item) => (
                <TextLink key={item} to={missingSettingPath(item)}>
                  {t('kasl.policy.questions.missing.settingOf', { label: settingName(item) })}
                </TextLink>
              ))
            ),
          })}
    >
      {warned.length > 0 && (
        <p>
          {t('kasl.policy.questions.known.missingSettings', {
            count: warned.length,
            names: warned.map(settingName).join(', '),
          })}
        </p>
      )}
      {files.length > 0 && (
        <p>
          {t('kasl.policy.questions.known.missingFile', {
            count: files.length,
            names: files.join(', '),
          })}
        </p>
      )}
    </Notice>
  );
  // 경고할 것이 남았으면 선택인 값은 함께 말하지 않는다(처리방침에 적는 정보의 상태 줄과 같다)
  const plain = (() => {
    if (listedAbove && required.length > 0) return t('kasl.policy.questions.known.listedAbove');
    if (warning !== false) return null;
    return optional.length === 0
      ? t('kasl.policy.questions.known.allSet')
      : t('kasl.policy.questions.known.optional', { names: optional.join(', ') });
  })();
  return (
    <section aria-labelledby={headingId} className="mb-8 flex flex-col gap-3">
      <h2 id={headingId} className="text-xl font-bold">
        {t('kasl.policy.questions.known.title')}
      </h2>
      <p className="text-text-muted">{t('kasl.policy.questions.known.help')}</p>
      <div className="flex flex-col gap-3" data-kasl-policy-known-missing="">
        {warning}
        {plain !== null && <p>{plain}</p>}
        {incomplete.map((group) => (
          <KnownGroupView
            key={group.title}
            group={group}
            linked={warned.map(missingSettingPath)}
            t={t}
          />
        ))}
      </div>
      {complete.length > 0 && (
        <details className="border-line rounded-card border" data-kasl-policy-known="">
          <summary className="hover:kasl-overlay-fill rounded-card min-h-10 cursor-pointer px-4 py-2 font-medium">
            {t('kasl.policy.questions.known.show')}
          </summary>
          <div className="flex flex-col gap-4 px-4 pb-4">
            {complete.map((group) => (
              <KnownGroupView key={group.title} group={group} t={t} />
            ))}
          </div>
        </details>
      )}
    </section>
  );
}

/** 늘 보이는 "하기로 하는 일" */
const DUTIES = [
  'kasl.policy.questions.duties.training',
  'kasl.policy.questions.duties.devices',
  'kasl.policy.questions.duties.server',
  'kasl.policy.questions.duties.download',
  'kasl.policy.questions.duties.paper',
  'kasl.policy.questions.duties.vulnerability',
  'kasl.policy.questions.duties.breach',
] as const satisfies readonly PlainKey[];

/**
 * 내부 관리계획 초안에 미리 적어 둔 운영 방법. 묻지 않고 적은 것을 시행 전에 읽게 한다. 확인을 따로 받지 않는다(시행할 때 확인한다).
 * 수탁자의 일은 수탁자가 있거나 운영을 맡겼을 때, 출입통제는 서버가 내부에 있을 때만 보인다
 */
function PlanDuties({ drafts, known }: { drafts: DraftsOf; known: PolicyKnownValues }) {
  const t = useKaslAdminT();
  const headingId = useId();
  const answer = (question: string, field = 'choice') => drafts[question]?.fields[field];
  const duties: PlainKey[] = [...DUTIES];
  if (trusteeNames(drafts, known.trustees).length > 0 || answer(PLAN_AGENCY) === 'agency') {
    duties.push('kasl.policy.questions.duties.trustees');
  }
  if (answer('plan-11', 'server') === 'own-room') {
    duties.push('kasl.policy.questions.duties.ownRoom');
  }
  duties.push('kasl.policy.questions.duties.officer');
  return (
    <section
      aria-labelledby={headingId}
      className="mt-6 flex flex-col gap-3"
      data-kasl-policy-duties=""
    >
      <h2 id={headingId} className="text-xl font-bold">
        {t('kasl.policy.questions.duties.title')}
      </h2>
      <p>{t('kasl.policy.questions.duties.intro')}</p>
      <ul className="flex list-disc flex-col gap-1 ps-6">
        {duties.map((key) => (
          <li key={key}>{t(key)}</li>
        ))}
      </ul>
      {answer(PLAN_SOLO) === 'solo' && <p>{t('kasl.policy.questions.duties.solo')}</p>}
    </section>
  );
}

/** 결과 알림. 화면에서 채울 수 없어 초안에 남은 [작성 필요]가 있으면 그 수와 할 일을 덧붙인다 */
const withPlaceholders = (done: string, draft: PolicyDocumentDetail, t: T) =>
  draft.placeholders === 0
    ? done
    : `${done} ${t('kasl.policy.placeholdersLeft', { count: draft.placeholders })}`;

/** 본문에 글이 있는지(태그만 있으면 빈 본문이다) */
const hasText = (html: string) => html.replace(/<[^>]*>/gu, '').trim() !== '';

interface FormProps {
  view: PolicyQuestionsView;
  /** 답을 넣을 초안. 없으면 답만 저장하거나 새 초안을 만든다(`creates`) */
  draftId: number | undefined;
  /** 초안·예약·시행 중인 버전이 모두 없는 문서인지. 저장하면서 답으로 채운 첫 초안을 만들 수 있다 */
  creates: boolean;
  /** 초안을 만들지 못했을 때(그사이 다른 관리자가 만든 경우 등) 버전 목록을 다시 읽는다 */
  onCreateFailed: () => Promise<unknown>;
  onSaved: (view: PolicyQuestionsView) => void;
  onReload: () => void;
  /** 저장한 뒤 넣는 방법을 골라야 할 때(편집기에 이미 내용이 있다) */
  onApply: (draft: PolicyDocumentDetail) => void;
  /** 답으로 만든 초안을 본문에 넣은 뒤 편집기로 간다 */
  onComposed: (draft: PolicyDocumentDetail) => Promise<void>;
  /**
   * 보이는 단계(0부터)와 그것을 바꾸는 함수. 페이지가 가진다: 첫 단계에만 보이는 안내가 있는데, 폼이 단계를 갖고
   * 효과(useEffect)로 알리면 다음 단계가 그 안내와 함께 한 번 그려진다(화면 길이 측정이 그 순간을 잴 수 있다)
   */
  stepIndex: number;
  onStepIndex: (step: number) => void;
  /** 처음 열 때 초점을 둘 질문(다른 문서의 화면에서 이 질문을 고치러 왔을 때). 없으면 옮기지 않는다 */
  openedAt: string | null;
}

function QuestionsForm({
  view,
  draftId,
  creates,
  onCreateFailed,
  onSaved,
  onReload,
  onApply,
  onComposed,
  stepIndex,
  onStepIndex,
  openedAt,
}: FormProps) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useSiteApi();
  const notify = useNotify();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const status = useActionStatus();
  const listId = useId();
  const [drafts, setDrafts] = useState<Record<string, AnswerDraft>>(() =>
    Object.fromEntries(view.questions.map((question) => [question.id, initialDraft(question)])),
  );
  const [errors, setErrors] = useState<Errors>({});
  const [received, setPreviews] = useState<Readonly<Record<string, PolicyQuestionPreview>>>({});
  // 버튼을 누르는 사이에 받은 미리보기는 뗀 뒤에 보인다(누르는 사이에 버튼이 밀려 클릭이 사라지지 않게)
  const previews = useHeldWhilePressed(received);
  /** 미리보기를 부를 때: 바꾼 차례(늘면 다시 부른다)와 곧바로 부를지 */
  const [previewTick, setPreviewTick] = useState({ count: 0, immediate: true });
  const [dirty, setDirty] = useState(false);
  const [busy, setBusy] = useState(false);
  const [conflict, setConflict] = useState<string | null>(null);
  /** 초안을 만들기 전에 채워야 하는 항목. 서버가 알려 준 것이고, 다시 저장할 때까지 버튼 아래에 보인다 */
  const [missing, setMissing] = useState<PolicyMissingItems | null>(null);
  /** 목록이 나온 뒤에 고친 질문. 모두 답했으면 목록에서 뺀다 */
  const [editedSince, setEditedSince] = useState<ReadonlySet<string>>(new Set());
  const missingSummary = useMissingSummary();
  const fields = useRef(new Map<string, HTMLElement>());
  // 처리방침과 아동용 안내의 도우미는 경로가 같다(`?kind=`만 다르다). 그리로 가도 이 문서에 적은 답은 사라진다
  const leave = useLeaveGuard(dirty, { query: ['kind'] });
  /** 지금 묻는 질문. 묻지 않는 질문은 보이지도 세지도 보내지도 않는다(저장해 둔 답은 서버에 그대로 남는다) */
  const asked = (question: PolicyQuestion) => isAsked(question, drafts, view.known.trustees);
  // 물을 것이 없는 단계는 두지 않는다
  const allSteps = stepsOf(view);
  const steps = allSteps.filter(
    (item) => item.questions.length === 0 || item.questions.some(asked),
  );
  /** 답에 따라 제외한 단계의 이름. 전체 단계 수가 바뀐 이유를 알린다 */
  const skippedTitles = allSteps
    .filter((item) => !steps.includes(item))
    .map((item) => stepTitleOf(item))
    .flatMap((title) => (title === null ? [] : [t(title)]));
  const step = Math.min(stepIndex, Math.max(steps.length - 1, 0));
  const shown = (steps[step]?.questions ?? view.questions).filter(asked);
  const stepHeadingRef = useRef<HTMLHeadingElement>(null);
  /** 단계를 바꾼 뒤 초점을 옮길 곳: 단계 제목(null) 또는 오류 칸 이름 */
  const pendingFocus = useRef<{ field: string | null; open: boolean } | null>(null);

  /** 보낼 답(질문 이름마다). 저장과 미리보기가 같은 답을 보낸다 */
  const answersOf = (): Record<string, PolicyAnswer> => {
    const answers: Record<string, PolicyAnswer> = {};
    for (const question of view.questions) {
      if (!asked(question)) continue;
      const answer = requestOf(question, drafts[question.id] ?? draftOf(null), drafts);
      if (answer !== undefined) answers[question.id] = answer;
    }
    return answers;
  };

  // 미리보기: 글은 입력을 멈추고 0.5초 뒤, 라디오·체크박스는 바로 부른다. 앞선 요청은 취소하고, 받는 동안에는 앞의
  // 글을 그대로 둔다. 알리지 않는다(aria-live 없음, 초점을 옮기지 않음). 받지 못하면 앞의 글을 그대로 둔다
  useEffect(() => {
    const controller = new AbortController();
    const timer = window.setTimeout(
      () => {
        api
          .previewPolicyAnswers(
            { kind: view.kind, answers: answersOf(), full: false },
            controller.signal,
          )
          .then(
            (result) => {
              setPreviews(Object.fromEntries(result.questions.map((item) => [item.id, item])));
            },
            () => undefined,
          );
      },
      previewTick.immediate ? 0 : 500,
    );
    return () => {
      window.clearTimeout(timer);
      controller.abort();
    };
    // 답이 바뀔 때마다(차례가 늘 때) 부른다. 답 자체는 그때의 값을 읽는다
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [previewTick]);

  const register = (field: string) => (element: HTMLElement | null) => {
    if (element === null) fields.current.delete(field);
    else fields.current.set(field, element);
  };

  const stepOf = (field: string) => {
    const id = questionOfField(field);
    return steps.findIndex((item) => item.questions.some((question) => question.id === id));
  };

  /** 오류 칸으로 초점을 옮긴다. 칸이 없으면(행 수 초과, 되풀이 목록 등) 그 이름 아래의 첫 칸, 그것도 없으면 그 질문의 첫 칸으로.
   * `open`이면 표에 든 항목의 대화상자까지 연다: 채울 칸은 그 안에 있다 */
  const focusField = (field: string, open = false) => {
    const entries = [...fields.current.entries()];
    const question = `answers.${questionOfField(field) ?? ''}.`;
    const element =
      fields.current.get(field) ??
      entries.find(([name]) => name.startsWith(`${field}.`) || name.startsWith(`${field}[`))?.[1] ??
      entries.find(([name]) => name.startsWith(question))?.[1];
    if (element === undefined) return;
    focusByCode(element);
    if (open && element.hasAttribute(ROW_EDIT)) element.click();
  };

  // 단계를 바꾸면 그 단계의 칸이 그려진 뒤 초점을 옮긴다: 단계 제목, 또는 다른 단계의 오류 칸
  useLayoutEffect(() => {
    const target = pendingFocus.current;
    if (target === null) return;
    pendingFocus.current = null;
    if (target.field !== null) focusField(target.field, target.open);
    else if (stepHeadingRef.current !== null) focusByCode(stepHeadingRef.current);
  }, [step]);

  // 다른 화면의 링크가 짚은 질문으로 초점을 옮긴다. 주소의 경로가 바뀌어 들어오면 감싸개가 <h1>에 초점을 주므로(`PageHeading`의 효과) 그
  // 뒤에 도는 효과에서 옮긴다. 레이아웃 효과로 옮기면 제목이 초점을 다시 가져간다
  useEffect(() => {
    if (openedAt !== null) focusField(`answers.${openedAt}.choice`);
    // 처음 그릴 때 한 번만 옮긴다
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const moveTo = (next: number, field: string | null = null, open = false) => {
    if (next === step) {
      if (field !== null) focusField(field, open);
      return;
    }
    pendingFocus.current = { field, open };
    onStepIndex(next);
  };

  // 수탁자는 없다고, 운영은 맡겼다고 답하면 두 문서가 서로 다르게 쓴다. 처리방침의 도우미에는 운영 위탁 질문이 없어 저장한 답을 본다
  const ownQuestion = (id: string) => view.questions.some((question) => question.id === id);
  // 아동용 안내는 수탁자를 자기 질문으로 답한다
  const child = view.kind === 'CHILD_PRIVACY';
  const trusteesId = child ? CHILD_TRUSTEES : TRUSTEES;
  const mismatched = isAgencyMismatch(
    drafts[trusteesId]?.fields['choice'],
    ownQuestion(PLAN_AGENCY) ? drafts[PLAN_AGENCY]?.fields['choice'] : view.planAgency,
  );
  const mismatchAt = [PLAN_AGENCY, trusteesId].find((id) =>
    shown.some((question) => question.id === id),
  );
  const goToChoice = (id: string) => {
    const name = `answers.${id}.choice`;
    moveTo(stepOf(name), name);
  };
  const mismatchNotice = mismatched ? (
    <PolicyAgencyMismatchNotice
      child={child}
      trustees={
        <GoToQuestion id={trusteesId} here={ownQuestion(trusteesId)} onGo={goToChoice}>
          {t(
            child
              ? 'kasl.policy.questions.agencyMismatch.child.outsourced.link'
              : 'kasl.policy.questions.agencyMismatch.outsourced.link',
          )}
        </GoToQuestion>
      }
      agency={
        <GoToQuestion id={PLAN_AGENCY} here={ownQuestion(PLAN_AGENCY)} onGo={goToChoice}>
          {t('kasl.policy.questions.agencyMismatch.own.link')}
        </GoToQuestion>
      }
    />
  ) : null;

  const saved = () => {
    status.succeed((time) => t('kasl.policy.questions.saved', { time }));
  };

  /**
   * 답은 저장했고 초안은 그대로다: 채울 항목을 버튼 아래에 보이고 한 번 읽는다. 빠진 칸마다 오류를 붙이되 스크롤하거나
   * 초점을 옮기지 않는다: 목록의 [답하러 가기]가 그 칸으로 보낸다
   */
  const showMissing = (items: PolicyMissingItems) => {
    const order = steps.flatMap((item) => item.questions.map((question) => question.id));
    const sorted = {
      ...items,
      questions: [...items.questions].sort((a, b) => order.indexOf(a.id) - order.indexOf(b.id)),
    };
    saved();
    setEditedSince(new Set());
    setMissing(sorted);
    announce(missingSummary(sorted));
    const fieldOf = (item: PolicyMissingItems['questions'][number]) =>
      `answers.${item.id}${item.field === null ? '' : `.${item.field}`}`;
    setErrors(
      Object.fromEntries(
        sorted.questions.map((item) => [
          fieldOf(item),
          t(
            item.state === 'confirm'
              ? 'kasl.policy.questions.missing.confirmField'
              : 'kasl.policy.questions.missing.field',
          ),
        ]),
      ),
    );
  };

  /** 답을 초안에 넣는다: 빈 본문이면 바로, 내용이 있으면 넣는 방법을 고르게 한다 */
  const apply = async (id: number) => {
    const draft = await api.policy(id);
    if (!hasText(draft.bodyHtml)) {
      const composed = await api.composePolicy(id, { lockVersion: draft.lockVersion });
      leave.allowNext();
      await onComposed(composed);
      return;
    }
    saved();
    onApply(draft);
  };

  /**
   * 저장한 답으로 채운 초안을 만들고 편집기로 간다. 본문을 채운 채로 서버가 한 번에 만들므로 실패해도 빈 초안이 남지 않는다.
   * 도우미의 자리를 편집기로 바꾼다(`replace`): 뒤로 가면 초안을 만들기 전의 도우미가 아니라 문서 목록이다
   */
  const create = async () => {
    let created: PolicyDocumentDetail;
    try {
      created = await api.createPolicy({ kind: view.kind, source: 'ANSWERS' });
    } catch (error) {
      if (!isPolicyDraftIncomplete(error)) await onCreateFailed();
      throw error;
    }
    notify(
      withPlaceholders(t('kasl.policy.created.answers', { version: created.version }), created, t),
      { keepOnNavigate: true },
    );
    leave.allowNext();
    void navigate(policyDocumentPath(created.id, created.kind), { replace: true });
    void queryClient.invalidateQueries({ queryKey: [POLICY_DOCUMENTS_URL] });
  };

  /** 답을 초안까지 넣을 수 있는지: 열어 둔 초안에 넣거나 첫 초안을 만든다. 아니면 답만 저장한다 */
  const intoDraft = draftId !== undefined || creates;

  const save = (next: 'stay' | 'draft') => {
    if (busy) return;
    setErrors({});
    setConflict(null);
    setMissing(null);
    setBusy(true);
    status.start();
    const answers = answersOf();
    api
      .updatePolicyAnswers({ kind: view.kind, answers, version: view.version })
      .then(
        async (updated) => {
          setDirty(false);
          onSaved(updated);
          if (next === 'stay' || !intoDraft) {
            saved();
            return;
          }
          // 초안을 바꾸는 방법을 고르게 하기 전에 먼저 묻는다. 만들 때와 넣을 때 서버가 다시 본다
          const items = await api.policyMissing(view.kind);
          if (items.questions.length > 0 || items.settings.length > 0) {
            showMissing(items);
            return;
          }
          if (draftId !== undefined) await apply(draftId);
          else await create();
        },
        (error: unknown) => {
          if (isApiError(error, 'validation')) {
            const found: Record<string, string> = {};
            for (const item of error.fieldErrors) found[item.field] ??= item.message;
            setErrors(found);
            // 화면 차례로 첫 오류 칸: 단계로 나눴으면 다른 단계에 있을 수 있어 그 단계를 열고 칸으로 간다
            const order = steps.flatMap((item) => item.questions.map((question) => question.id));
            const rank = (field: string) => {
              const at = order.indexOf(questionOfField(field) ?? '');
              return at === -1 ? order.length : at;
            };
            const first = [...error.fieldErrors].sort((a, b) => rank(a.field) - rank(b.field))[0];
            if (first !== undefined) {
              announce(first.message, 'assertive');
              const target = stepOf(first.field);
              moveTo(target === -1 ? step : target, first.field);
            }
            status.failAtField();
            return;
          }
          if (isConflict(error)) {
            setConflict(conflictReason(error, t));
            status.fail(conflictStatusText(error, t));
            return;
          }
          status.fail(error);
        },
      )
      .catch((error: unknown) => {
        if (isPolicyDraftIncomplete(error)) {
          // 묻고 만드는 사이에 다른 관리자가 답이나 설정을 지웠다
          showMissing(error.problem['missing'] as PolicyMissingItems);
          return;
        }
        // 답은 저장했고 초안에 넣거나 초안을 만들지 못했다(그사이 초안이 시행되거나 다른 관리자가 고치거나 만든 경우 등)
        status.fail(error, { as: 'action', reloaded: isConflict(error) });
      })
      .finally(() => {
        setBusy(false);
      });
  };

  const lastStep = step === steps.length - 1;
  /** 초안을 만들거나 바꾸는 주 버튼은 마지막 단계에만 둔다. 단계가 하나면 그 단계가 마지막이다 */
  const finishing = intoDraft && lastStep;

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    // 중간 단계의 입력란에서 Enter를 눌러도 초안은 만들어지거나 바뀌지 않는다: 임시 저장과 같다
    save(finishing ? 'draft' : 'stay');
  };

  // 여러 질문이 같은 문서들에 함께 쓰이면 "이 답은 …에 함께 사용됩니다"를 질문마다 되풀이하지 않고 위에 한 번만 보인다
  const sharedSets = new Map<string, readonly PolicyKind[]>();
  let sharedCount = 0;
  for (const question of view.questions) {
    if (question.kinds.length > 1) {
      sharedCount += 1;
      sharedSets.set([...question.kinds].sort().join(','), question.kinds);
    }
  }
  const sharedKinds =
    sharedCount > 1 && sharedSets.size === 1 ? ([...sharedSets.values()][0] ?? null) : null;
  const current = steps[step];
  const stepTitle = steps.length > 1 && current !== undefined ? stepTitleOf(current, asked) : null;
  const stepIntro = steps[step]?.intro;
  // 지금 단계 밖의 오류: 저장 뒤 첫 오류의 단계로 옮겨도 다른 단계에 남은 오류가 있음을 알린다
  const otherErrorSteps = [...new Set(Object.keys(errors).map((field) => stepOf(field)))]
    .filter((index) => index !== -1 && index !== step)
    .sort((a, b) => a - b)
    .map((index) => index + 1);

  // 모두 답한 질문: 빈 칸이 없고 확인할 것이 없다. 다른 답으로 문장이 정해져 물을 칸이 없는 질문은 답이 없어도 모두 답한 것이다
  const settled = (question: PolicyQuestion) => {
    const preview = previews[question.id];
    const draft = drafts[question.id] ?? draftOf(null);
    if (question.state === 'confirm' && !draft.confirmed && !draft.touched) return false;
    return (
      preview !== undefined &&
      preview.missing.length === 0 &&
      (!isEmpty(question, draft, drafts) || preview.paragraphs.length > 0)
    );
  };
  // 모두 답한 질문의 수(이행 점검과 같은 문장 모양). 미리보기를 받은 뒤에 보인다. 받기 전에는 빈 줄로 자리를 잡아 둔다: 줄이 나중에
  // 끼어들면 아래의 칸이 밀려, 화면이 뜨자마자 누른 라디오를 빗나간다
  const counted = view.questions.filter(asked);
  const completed = counted.filter(settled).length;
  const missingNow =
    missing === null
      ? null
      : {
          ...missing,
          questions: missing.questions.filter((item) => {
            const question = view.questions.find(({ id }) => id === item.id);
            return question === undefined || !editedSince.has(item.id) || !settled(question);
          }),
        };
  const progress =
    Object.keys(previews).length === 0 ? (
      <p aria-hidden="true">{'\u00a0'}</p>
    ) : (
      <p className="text-text-muted" data-kasl-policy-progress="">
        {t('kasl.policy.questions.progress', {
          total: counted.length,
          count: completed,
        })}
      </p>
    );

  return (
    <AdminForm onSubmit={submit} wide>
      {conflict !== null && <ConflictNotice reason={conflict} onReload={onReload} />}
      <section aria-labelledby={listId} className="flex flex-col gap-6">
        <h2 id={listId} className="text-xl font-bold">
          {t('kasl.policy.questions.list.title')}
        </h2>
        {sharedKinds !== null && (
          <p className="text-text-muted" data-kasl-policy-shared-once="">
            {t('kasl.policy.questions.sharedOnce', {
              mark: t('kasl.policy.questions.sharedMark'),
              kinds: sharedKinds.map((kind) => t(POLICY_KIND_LABEL[kind])).join(', '),
            })}
          </p>
        )}
        {stepTitle !== null && (
          <div className="flex flex-col gap-1" data-kasl-policy-steps="">
            <h3
              ref={stepHeadingRef}
              tabIndex={-1}
              className="text-lg font-bold"
              data-kasl-policy-step={step + 1}
            >
              {t('kasl.policy.questions.step', {
                current: step + 1,
                total: steps.length,
                title: t(stepTitle),
              })}
            </h3>
            <p className="text-text-muted text-help">
              {t('kasl.policy.questions.step.help', { total: steps.length })}
              {intoDraft && ` ${t('kasl.policy.questions.step.help.draft')}`}
            </p>
            {skippedTitles.length > 0 && (
              <p className="text-text-muted text-help" data-kasl-policy-step-skipped="">
                {t('kasl.policy.questions.step.skipped', { titles: skippedTitles.join(', ') })}
              </p>
            )}
            {progress}
            {otherErrorSteps.length > 0 && (
              <p className="text-danger" data-kasl-policy-step-errors="">
                {t('kasl.policy.questions.step.otherErrors', {
                  steps: otherErrorSteps.join(', '),
                })}
              </p>
            )}
          </div>
        )}
        {stepIntro !== undefined && (
          <div className="flex flex-col gap-2" data-kasl-policy-step-intro="">
            {stepIntro.map((key) => (
              <p key={key}>{t(key)}</p>
            ))}
            {view.known.aiProvider !== null && (
              <p>{t('kasl.policy.questions.overseas.intro.ai')}</p>
            )}
          </div>
        )}
        {/* 비교할 질문이 이 단계에 없으면 단계 위에, 있으면 그 질문의 고르는 칸 아래에 알린다 */}
        {mismatchAt === undefined && mismatchNotice}
        {view.questions.length === 0 ? (
          <p>{t('kasl.policy.questions.none')}</p>
        ) : (
          shown.map((question) => (
            <QuestionField
              key={question.id}
              question={question}
              draft={drafts[question.id] ?? draftOf(null)}
              drafts={drafts}
              errors={errors}
              changeErrors={setErrors}
              register={register}
              onGoTo={focusField}
              sharedOnce={sharedKinds !== null}
              selling={view.questions.some(({ id }) => id === PAYMENT_AGENT)}
              known={view.known}
              preview={previews[question.id]}
              {...(question.id === mismatchAt ? { mismatch: mismatchNotice } : {})}
              headingLevel={stepTitle === null ? 3 : 4}
              onChange={(next, immediate) => {
                setDrafts((current) => ({ ...current, [question.id]: next }));
                setDirty(true);
                setEditedSince((ids) => new Set(ids).add(question.id));
                if (missing !== null) {
                  // 빠졌다고 붙인 오류는 그 질문을 고치면 뗀다. 아직 남은 것은 버튼 아래의 목록이 알린다
                  setErrors((current) =>
                    Object.fromEntries(
                      Object.entries(current).filter(
                        ([field]) => questionOfField(field) !== question.id,
                      ),
                    ),
                  );
                }
                status.markDirty();
                setPreviewTick((tick) => ({ count: tick.count + 1, immediate }));
              }}
            />
          ))
        )}
      </section>
      {view.kind === 'INTERNAL_PLAN' && view.questions.length > 0 && (
        <PlanDuties drafts={drafts} known={view.known} />
      )}
      <div className="flex flex-col gap-2" data-kasl-policy-actions="">
        {stepTitle === null && progress}
        {/* 주 버튼은 늘 하나다: 중간 단계는 [다음 단계], 마지막 단계는 초안을 만드는 버튼이나 저장. 이전·다음·초안 버튼은 왼쪽, 임시 저장은 줄의 오른쪽 끝이다. 좁으면 임시 저장이 다음 줄의 오른쪽으로 내려간다(DOM 순서 = 보이는 순서) */}
        <div className="flex flex-wrap gap-2">
          {step > 0 && (
            <Button
              key="prev"
              onClick={() => {
                moveTo(step - 1);
              }}
            >
              {t('kasl.policy.questions.step.prev')}
            </Button>
          )}
          {!lastStep && (
            <Button
              key="next"
              variant="primary"
              onClick={() => {
                moveTo(step + 1);
              }}
            >
              {t('kasl.policy.questions.step.next')}
            </Button>
          )}
          {finishing && (
            <Button
              key="finish"
              type="submit"
              variant="primary"
              aria-disabled={busy ? true : undefined}
            >
              {t(
                draftId === undefined
                  ? 'kasl.policy.questions.saveAndCreate'
                  : 'kasl.policy.questions.saveAndApply',
              )}
            </Button>
          )}
          {view.questions.length > 0 && (
            <Button
              // 초안을 만드는 단계가 아니면 Enter의 제출은 임시 저장이다: 적는 중에 누른 Enter로 단계가 넘어가지 않게 [다음 단계]는 제출하지
              // 않는다
              key={finishing ? 'save' : 'save-submit'}
              type={finishing ? 'button' : 'submit'}
              // 초안을 만들지 않는 도우미의 마지막 단계에서는 저장이 마지막 동작이다
              variant={lastStep && !finishing ? 'primary' : 'secondary'}
              className="ms-auto"
              aria-disabled={busy ? true : undefined}
              onClick={
                finishing
                  ? () => {
                      save('stay');
                    }
                  : undefined
              }
            >
              {t('kasl.policy.questions.save')}
            </Button>
          )}
        </div>
        <ActionStatus state={status.state} />
        {missingNow !== null && missingNow.questions.length + missingNow.settings.length > 0 && (
          <PolicyMissingList
            kind={view.kind}
            missing={missingNow}
            labelOf={(item) => {
              // 제목은 긴 질문문이라 미리보기·답 삭제와 같은 짧은 이름을 쓴다
              const text = questionText(item.id);
              const title = t(text.short ?? text.label);
              const at = stepOf(`answers.${item.id}`);
              return steps.length > 1 && at !== -1
                ? t('kasl.policy.questions.missing.step', { step: at + 1, title })
                : title;
            }}
            onAnswer={(item) => {
              const name = `answers.${item.id}`;
              const at = stepOf(name);
              moveTo(
                at === -1 ? step : at,
                item.field === null ? name : `${name}.${item.field}`,
                true,
              );
            }}
          />
        )}
        {stepTitle === null && intoDraft && view.questions.length > 0 && (
          <p className="text-text-muted text-help">{t('kasl.policy.questions.save.help')}</p>
        )}
        {view.updatedAt !== null && (
          <p className="text-text-muted text-help">
            {t('kasl.policy.questions.updatedAt', {
              time: formatDateTime(view.updatedAt, locale),
            })}
          </p>
        )}
      </div>
      {leave.dialog}
    </AdminForm>
  );
}

/**
 * 주소(`?kind=`)로 고르는 종류. 내부 관리계획(`/internal-plan-documents/questions`)과 이용약관(`/terms-documents/questions`)은 메뉴가 따로라
 * 자기 주소로 연다
 */
const KINDS: readonly PolicyKind[] = ['PRIVACY_POLICY', 'CHILD_PRIVACY'];

/**
 * 이용약관 도우미의 첫 안내: 초안이 무엇을 기준으로 하는지와, 공정거래위원회의 표준약관이 아니라는 것. 파는 사이트에는 판매의 조항이 들어
 * 있다는 것과 이 초안이 다루지 않는 판매를, 팔지 않는 사이트에는 팔게 되면 누구에게 알릴지를 적는다
 */
function TermsDraftNotice({
  audience,
  sales,
}: {
  audience: TermsAudience;
  sales: TermsSales | null;
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  return (
    <div className="mb-8" data-kasl-terms-draft-notice="">
      <Notice tone="info" title={t('kasl.policy.questions.terms.notice.title')}>
        <div className="flex flex-col gap-2">
          {audience !== 'BUYERS' && <p>{t(termsText(audience).draftScope)}</p>}
          {sales === null ? (
            <p>{t('kasl.policy.questions.terms.notice.notSelling')}</p>
          ) : (
            <>
              <p>
                {t(
                  sales.recurring === 'none'
                    ? 'kasl.policy.questions.terms.notice.selling'
                    : 'kasl.policy.questions.terms.notice.selling.recurring',
                  { kinds: salesKindsText(sales, t) },
                )}
              </p>
              <p>{t('kasl.policy.questions.terms.notice.selling.excluded')}</p>
            </>
          )}
          <p>{t('kasl.policy.questions.terms.notice.start')}</p>
          <HelpParagraph
            subject={t('kasl.policy.questions.terms.notice.title')}
            basis={lawBasis(
              'termsAct',
              t('kasl.policy.questions.terms.notice.standard.basis.article'),
              t('kasl.policy.questions.terms.notice.standard.basis.summary'),
            )}
          >
            {t(
              audience === 'BUYERS'
                ? 'kasl.policy.questions.terms.notice.selling.standard'
                : 'kasl.policy.questions.terms.notice.standard',
            )}
          </HelpParagraph>
        </div>
      </Notice>
    </div>
  );
}

export interface PolicyQuestionsPageProps {
  /** 이 화면이 다루는 종류. 없으면 주소의 `kind`로 정한다 */
  kind?: PolicyKind;
}

/**
 * 초안 작성 도우미 (`/policy-documents/questions?kind=…&draft=…`, 내부 관리계획은 `/internal-plan-documents/questions?draft=…`,
 * 이용약관은 `/terms-documents/questions?draft=…`, 최고관리자).
 *
 * 편집기의 [초안 작성 도우미]가 연다. 사이트가 정해야 하는 것을 묻고, 사이트 설정이나
 * 설정 파일에 이미 있는 값은 다시 묻지 않고 보이며 설정 화면으로 가는 링크를 둔다. 질문마다 묻는 이유를 보이고, 법의 빈틈인 질문은
 * 정해진 문장과 사유 칸을 둔다. 답은 사이트에 한 벌만 저장(`kasl.legal.policy-answers`)하고 모든 문서와 다음 버전이 함께 쓴다:
 * 공유 질문(수탁자, AI 학습 활용)은 그 사실을 보이고, 아동용 안내의 파생 질문은 처리방침의 답으로 미리 채운다. 질문이 바뀌어
 * 확인이 필요한 답은 확인하거나 고친 것만 보낸다(확인하기 전에는 초안에 쓰지 않는다).
 *
 * 초안을 만들거나 넣는 버튼은 답을 저장한 뒤 서버에 빠진 항목을 묻는다. 하나라도 있으면 초안은 그대로 두고 버튼 아래에 목록을 보인다.
 * `draft`가 있으면 저장한 뒤 그 초안에 넣는다: 빈 본문이면 바로 넣고 편집기로 돌아가며, 내용이 있으면 대화상자(`PolicyApplyDialog`)에서
 * 전체 변경(차이를 보고 확인)과 바뀌는 항목만 선택해 넣기(`PolicySectionsPage`) 가운데 고른다. `draft`가 없으면 그 문서의 버전을 보고 정한다: 초안·예약·시행
 * 중인 버전이 모두 없으면 여는 것만으로는 아무것도 만들지 않고, [저장하고 초안 만들기]가 답으로 채운 초안을 만들어 편집기로 간다.
 * 버전이 이미 있으면(점검 알림 등에서 왔으면) 답만 저장하고, 편집 중인 초안이 있으면 그 초안의 도우미로 가는 링크를 보인다.
 */
export function PolicyQuestionsPage(props: PolicyQuestionsPageProps = {}) {
  const [params] = useSearchParams();
  // 문서의 종류만 바뀌는 이동에서도 화면을 새로 그린다: 앞 문서의 답과 보고 있던 단계를 다음 문서에 남기지 않는다
  return <PolicyQuestionsOfKind key={props.kind ?? params.get('kind')} {...props} />;
}

function PolicyQuestionsOfKind({ kind: fixedKind }: PolicyQuestionsPageProps) {
  const t = useKaslAdminT();
  const reloadLatest = useReloadLatest();
  const api = useSiteApi();
  const queryClient = useQueryClient();
  const [params] = useSearchParams();
  // 종류가 없으면(점검 알림 등에서 왔으면) 처리방침의 질문부터 보인다
  const kindParam = params.get('kind') ?? 'PRIVACY_POLICY';
  const kind = fixedKind ?? KINDS.find((item) => item === kindParam);
  const draftParam = params.get('draft');
  const draftId = draftParam === null ? undefined : Number(draftParam);
  // 다른 문서의 화면이 고칠 질문을 짚어 보냈으면 그 질문의 단계를 연다
  const questionParam = params.get('question');
  const validDraft = draftId === undefined || (Number.isInteger(draftId) && draftId > 0);
  const [reloads, setReloads] = useState(0);
  const [applying, setApplying] = useState<PolicyDocumentDetail | null>(null);
  const notify = useNotify();
  const navigate = useNavigate();
  // 내부 관리계획의 단서 안내와 생략 기록은 첫 단계(운영 방식)에만 보인다: 단계마다 되풀이하면 단계의 높이 한도를 넘는다.
  // 단계는 여기서 가져 단서 안내와 단계가 같은 렌더에서 바뀐다
  const [chosenStep, setStep] = useState<number | null>(null);
  const questions = useQuery({
    queryKey: apiKey(policyQuestionsUrl(kind ?? 'PRIVACY_POLICY')),
    ...EDIT_QUERY,
    queryFn: ({ signal }) => api.policyQuestions(kind ?? 'PRIVACY_POLICY', signal),
    enabled: kind !== undefined,
  });
  // 초안 없이 열었으면 이 문서의 버전을 보고 첫 초안을 만들 수 있는지 정한다. 문서 목록의 첫 쪽과 같은 질의다
  const versions = useQuery({
    queryKey: apiKey(policyListUrl(kind ?? 'PRIVACY_POLICY', 1, DEFAULT_PAGE_SIZE)),
    queryFn: ({ signal }) => api.policies(kind ?? 'PRIVACY_POLICY', 1, DEFAULT_PAGE_SIZE, signal),
    enabled: kind !== undefined && draftId === undefined,
    // 답하는 중에 창을 오갔다고 저장 버튼을 바꾸지 않는다. 그사이 생긴 초안은 만들 때 서버가 409로 막는다
    refetchOnWindowFocus: false,
  });
  // 초안에 꼭 적는 설정이 비었는지 처음에 알린다: 모두 답한 뒤에 알면 설정 화면에 다녀와야 한다. 받지 못하면 두지 않는다(초안을 만들 때
  // 다시 묻는다)
  const missing = useQuery({
    queryKey: apiKey(policyMissingUrl(kind ?? 'PRIVACY_POLICY')),
    ...EDIT_QUERY,
    queryFn: ({ signal }) => api.policyMissing(kind ?? 'PRIVACY_POLICY', signal),
    enabled: kind !== undefined,
    retry: false,
  });
  const missingSettings = missing.data?.settings ?? [];
  // 첫 단계 위의 생략 기록(최고관리자)도 받은 뒤에 질문과 함께 그린다: 질문보다 늦게 도착해 그 사이에 그려지면 아래의 칸과
  // 버튼이 밀려, 누르던 [답변 삭제]·라디오의 클릭이 다른 곳에서 떼어져 사라진다
  const me = useMe();
  const omissionShown = kind === 'INTERNAL_PLAN' && me.superAdmin;
  const omission = useInternalPlanOmissionQuery(omissionShown);

  if (kind === undefined || !validDraft) return <AdminNotFoundPage />;
  const kindLabel = t(POLICY_KIND_LABEL[kind]);
  const header = (
    <PageHeader
      title={t('kasl.policy.questions.title', { kind: kindLabel })}
      description={t(
        kind === 'TERMS' ? 'kasl.policy.questions.terms.intro' : 'kasl.policy.questions.intro',
      )}
      parent={
        draftId === undefined
          ? {
              label: t(policyListTitle(kind)),
              to: policyListPath(kind),
            }
          : {
              label: t('kasl.policy.questions.editorParent'),
              to: policyDocumentPath(draftId, kind),
            }
      }
    />
  );
  // 처음 한 번 받을 때(성공이든 실패든)까지만 기다린다: 실패한 기록을 안내 구역이 다시 부르는 동안에도 기다리면 질문과 안내가
  // 번갈아 사라진다
  if (
    questions.isPending ||
    !missing.isFetched ||
    (draftId === undefined && versions.isPending) ||
    (omissionShown && !omission.isFetched)
  ) {
    return <LoadingState />;
  }
  if (isLoadFailed(questions) || (draftId === undefined && versions.data === undefined)) {
    return (
      <>
        {header}
        <ErrorState
          onRetry={() => {
            if (isLoadFailed(questions)) void questions.refetch();
            if (versions.isError) void versions.refetch();
          }}
        />
      </>
    );
  }
  const composed = async (next: PolicyDocumentDetail) => {
    await queryClient.invalidateQueries({ queryKey: [POLICY_DOCUMENTS_URL] });
    notify(withPlaceholders(t('kasl.policy.apply.done'), next, t), { keepOnNavigate: true });
    void navigate(policyDocumentPath(next.id, next.kind));
  };
  const questionStep = stepsOf(questions.data).findIndex((item) =>
    item.questions.some((question) => question.id === questionParam),
  );
  const step = chosenStep ?? Math.max(questionStep, 0);
  const items = draftId === undefined ? (versions.data?.items ?? []) : [];
  const editing = items.find((item) => item.status === 'DRAFT');
  const scheduled = items.find((item) => item.status === 'SCHEDULED');
  const creates = draftId === undefined && !items.some((item) => item.status !== 'ARCHIVED');
  return (
    <>
      {header}
      {draftId === undefined && !creates && (
        <div className="mb-6">
          {editing === undefined ? (
            <Notice tone="info">
              {scheduled === undefined
                ? t('kasl.policy.questions.noDraft')
                : t('kasl.policy.questions.scheduled', { version: scheduled.version })}
            </Notice>
          ) : (
            <Notice
              tone="info"
              actions={
                <TextLink to={policyQuestionsPath(kind, editing.id)}>
                  {t('kasl.policy.questions.draftExists.link')}
                </TextLink>
              }
            >
              {t('kasl.policy.questions.draftExists', { version: editing.version })}
            </Notice>
          )}
        </div>
      )}
      {kind === 'INTERNAL_PLAN' && step === 0 && (
        <InternalPlanOmissionPanel headingLevel={2} className="mb-6" />
      )}
      {kind === 'TERMS' && (
        <TermsDraftNotice
          audience={questions.data.known.terms?.audience ?? 'MEMBERS'}
          sales={questions.data.known.terms?.sales ?? null}
        />
      )}
      {step === 0 && missingSettings.length > 0 && (
        <PolicyMissingSettings settings={missingSettings} />
      )}
      <KnownValues
        kind={kind}
        known={questions.data.known}
        missing={missing.data}
        listedAbove={step === 0 && missingSettings.length > 0}
        t={t}
      />
      <QuestionsForm
        key={reloads}
        view={questions.data}
        draftId={draftId}
        creates={creates}
        onCreateFailed={() => versions.refetch()}
        onSaved={(saved) => {
          queryClient.setQueryData(apiKey(policyQuestionsUrl(kind)), saved);
          // 내부 관리계획은 답에 따라 꼭 필요한 설정이 달라진다(혼자 운영하면 보호책임자의 직위를 쓰지 않는다)
          if (kind === 'INTERNAL_PLAN') void missing.refetch();
        }}
        onReload={() => {
          reloadLatest(questions, () => {
            setReloads((count) => count + 1);
            setStep(0);
          });
        }}
        onApply={setApplying}
        onComposed={composed}
        stepIndex={step}
        onStepIndex={setStep}
        openedAt={chosenStep === null && questionStep !== -1 ? questionParam : null}
      />
      <PolicyApplyDialog
        draft={applying}
        onClose={() => {
          setApplying(null);
        }}
        onComposed={(next) => {
          void composed(next);
        }}
      />
    </>
  );
}
