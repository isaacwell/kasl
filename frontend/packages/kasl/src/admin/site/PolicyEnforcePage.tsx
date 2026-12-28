import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type ReactNode, type SyntheticEvent, useId, useRef, useState } from 'react';
import { Navigate, useLocation, useNavigate, useParams } from 'react-router';
import { isApiError, isConflict, isSessionEnded } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type {
  PolicyDocumentDetail,
  PolicyEnforceAnswer,
  PolicyEnforcementView,
  PolicyEnforceQuestion,
  PolicyKind,
} from '../../api/types.ts';
import { focusByCode, useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { isoDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { usePageTitle } from '../../routing/RouterShell.tsx';
import { BodyHtml } from '../../site/BodyHtml.tsx';
import { HelpParagraph, labelClass } from '../../ui/form.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import {
  AdminForm,
  CheckboxField,
  RadioGroupField,
  TextAreaField,
  TextField,
  useFormGuard,
} from '../AdminForm.tsx';
import { useShowFailure } from '../Failure.tsx';
import { AdminNotFoundPage } from '../auth/pages.tsx';
import { Button, LinkButton, TextLink } from '../Button.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice, useNotify } from '../Notice.tsx';
import { useVerticalOverflow } from '../overflow.ts';
import { ErrorState, LoadingState, PageHeader } from '../parts.tsx';
import { REVIEW_ALERTS_URL } from '../review/review-api.ts';
import {
  answerText,
  dayText,
  itemArticle,
  itemLaw,
  itemSummary,
  policyPublicPath,
  questionSubject,
  READ_LABEL,
} from './policy-checks.ts';
import {
  CHILD_TRUSTEES,
  PLAN_AGENCY,
  PolicyAgencyMismatchNotice,
  TRUSTEES,
} from './PolicyAgencyMismatch.tsx';
import { POLICY_KIND_LABEL } from './PolicyDocumentsPage.tsx';
import { PolicyItemResults } from './PolicyItemResults.tsx';
import { OVERSEAS_FIRST, PolicyOverseasCheck } from './PolicyOverseasCheck.tsx';
import {
  EDIT_QUERY,
  enforcedState,
  POLICY_DOCUMENTS_URL,
  POLICY_KINDS_URL,
  policyComparisonPath,
  policyDocumentPath,
  policyEnforcementUrl,
  policyFillInPath,
  policyListPath,
  policyListTitle,
  policyQuestionsPath,
  policySectionsPath,
  INTERNAL_PLAN_DOCUMENTS_PATH,
  TERMS_DOCUMENTS_PATH,
  useSiteApi,
} from './site-api.ts';
import { termsText } from './terms-texts.ts';

type T = ReturnType<typeof useKaslAdminT>;

/** 두 날짜(`2026-11-27`) 사이의 날 수 */
const daysBetween = (from: string, to: string) =>
  Math.round((Date.parse(`${to}T00:00:00Z`) - Date.parse(`${from}T00:00:00Z`)) / 86_400_000);

const BODY_HELP = {
  PRIVACY_POLICY: 'kasl.policy.enforce.body.help',
  CHILD_PRIVACY: 'kasl.policy.enforce.body.help',
  INTERNAL_PLAN: 'kasl.policy.enforce.body.help.plan',
  TERMS: 'kasl.policy.enforce.body.help.terms',
} as const satisfies Record<PolicyKind, string>;

/** 초안의 마지막으로 저장한 본문. 화면 길이가 본문 길이를 따라가지 않게 높이를 정하고, 넘치면 키보드로도 스크롤한다(WCAG 2.1.1) */
function EnforceBody({ view }: { view: PolicyEnforcementView }) {
  const t = useKaslAdminT();
  const headingId = useId();
  const boxRef = useRef<HTMLDivElement>(null);
  // 넘칠 때는 스크롤 칸이 "본문" 구역이 된다. 감싸개까지 구역이면 이름이 같은 구역이 둘이라 감싸개는 구역으로 두지 않는다
  const scrollable = useVerticalOverflow(boxRef);
  return (
    <div className="mb-8 flex flex-col gap-2">
      <h2 id={headingId} className="text-xl font-bold">
        {t('kasl.policy.enforce.body')}
      </h2>
      <p className="text-text-muted">{t(BODY_HELP[view.kind])}</p>
      <div
        ref={boxRef}
        className="border-line rounded-card max-h-96 overflow-y-auto border p-4 md:max-h-160"
        {...(scrollable ? { role: 'region', tabIndex: 0, 'aria-labelledby': headingId } : {})}
        data-kasl-policy-enforce-body=""
      >
        <BodyHtml html={view.renderedHtml} className="max-w-prose" />
      </div>
    </div>
  );
}

/** 필수 항목이 본문에 있는지 시스템이 확인한 결과. 항목마다의 결과는 접어 둔다 */
function SystemChecks({ view }: { view: PolicyEnforcementView }) {
  const t = useKaslAdminT();
  const headingId = useId();
  const count = view.items.length;
  const rest = view.items.filter((item) => item.result === 'ASK').length;
  return (
    <section
      aria-labelledby={headingId}
      className="mb-8 flex flex-col gap-2"
      data-kasl-policy-system-checks=""
    >
      <h2 id={headingId} className="text-xl font-bold">
        {t('kasl.policy.enforce.system.title')}
      </h2>
      {count === 0 ? (
        view.kind === 'CHILD_PRIVACY' && <p>{t('kasl.policy.checklist.child')}</p>
      ) : (
        <>
          <p>
            {rest === 0
              ? t('kasl.policy.enforce.system.all', { count })
              : t('kasl.policy.enforce.system.some', { count, done: count - rest, rest })}
          </p>
          <p className="text-text-muted">{t('kasl.policy.enforce.system.scope')}</p>
        </>
      )}
      {view.processorName?.inBody === true && (
        <p>{t('kasl.policy.enforce.system.name', { name: view.processorName.name })}</p>
      )}
      {count > 0 && (
        <PolicyItemResults summary={t('kasl.policy.enforce.system.toggle')} items={view.items} />
      )}
    </section>
  );
}

/** 채우기 전에는 시행할 수 없는 것: 폼을 그리지 않고 어디를 채울지와 그 자리로 가는 링크만 보인다 */
function Blocked({ view }: { view: PolicyEnforcementView }) {
  const t = useKaslAdminT();
  const headingId = useId();
  const edit = (
    <TextLink to={policyDocumentPath(view.id, view.kind)}>
      {t('kasl.policy.enforce.editDraft')}
    </TextLink>
  );
  return (
    <section
      aria-labelledby={headingId}
      className="flex flex-col gap-3"
      data-kasl-policy-enforce-blocked=""
    >
      <h2 id={headingId} className="text-xl font-bold">
        {t('kasl.policy.enforce.blocked.title')}
      </h2>
      <p>{t('kasl.policy.enforce.blocked.lead')}</p>
      <ul className="flex list-disc flex-col gap-2 ps-5">
        {view.blockers.map((blocker) => {
          switch (blocker.type) {
            case 'PLACEHOLDERS':
              return blocker.places.map((place) => {
                const heading =
                  place.heading === '' ? t('kasl.policy.sections.preamble') : place.heading;
                return (
                  <li key={place.firstIndex} className="wrap-anywhere">
                    {t('kasl.policy.enforce.blocked.place', { heading, count: place.count })}{' '}
                    <TextLink
                      to={policyFillInPath(view.id, view.kind, place.firstIndex)}
                      aria-label={t('kasl.policy.enforce.blocked.goOf', { heading })}
                    >
                      {t('kasl.policy.enforce.blocked.go')}
                    </TextLink>
                  </li>
                );
              });
            case 'EMPTY_BODY':
              return (
                <li key="empty">
                  {t('kasl.policy.enforce.blocked.empty')} {edit}
                </li>
              );
            case 'OVERSEAS_ANSWERS':
              return (
                <li key="overseas">
                  {t('kasl.policy.enforce.blocked.overseas')}{' '}
                  <TextLink to={policyQuestionsPath(view.kind, view.id, OVERSEAS_FIRST)}>
                    {t('kasl.policy.enforce.blocked.overseas.go')}
                  </TextLink>
                </li>
              );
          }
        })}
      </ul>
    </section>
  );
}

/** 질문마다 묻는 까닭과 볼 자료 */
function QuestionReason({
  question,
  view,
}: {
  question: PolicyEnforceQuestion;
  view: PolicyEnforcementView;
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const subject = questionSubject(question, t);
  const { details, item, reason } = question;
  const first = details[0] ?? '';
  const name = view.processorName?.name ?? '';
  const list = (rows: readonly string[]) => (
    <ul className="list-disc ps-5">
      {rows.map((row) => (
        <li key={row} className="wrap-anywhere">
          {row === '' ? t('kasl.policy.sections.preamble') : row}
        </li>
      ))}
    </ul>
  );
  switch (question.type) {
    case 'ITEM': {
      const id = item ?? '';
      const basis = lawBasis(itemLaw(id), itemArticle(id, t), itemSummary(id, t));
      const say = (text: string) => (
        <HelpParagraph subject={subject} basis={basis}>
          {text}
        </HelpParagraph>
      );
      switch (reason) {
        case 'EMPTIED':
          return say(t('kasl.policy.enforce.q.item.emptied'));
        case 'COLUMN':
          return say(t('kasl.policy.enforce.q.item.column', { column: first }));
        case 'COUNTRY':
          return say(t('kasl.policy.enforce.q.item.country', { country: details.join(', ') }));
        case 'NOT_EMPHASIZED':
          return (
            <>
              {say(t('kasl.policy.enforce.q.important'))}
              {list(details)}
            </>
          );
        case 'EDITED':
          return (
            <>
              {say(t('kasl.policy.enforce.q.deemed'))}
              {list(details)}
            </>
          );
        default:
          return say(t('kasl.policy.enforce.q.item.missing'));
      }
    }
    case 'PROCESSOR_NAME':
      return (
        <>
          {reason !== 'OLD_NAME' && <p>{t('kasl.policy.enforce.q.name.missing', { name })}</p>}
          {first !== '' && <p>{t('kasl.policy.enforce.q.name.old', { old: first })}</p>}
        </>
      );
    case 'FACTS':
      return (
        <>
          <p>{t('kasl.policy.enforce.q.facts.lead')}</p>
          {list(
            question.facts.map((fact) =>
              t('kasl.policy.enforce.q.facts.item', {
                label: fact.label,
                value: fact.valueLabel ?? t('kasl.policy.none'),
                current: fact.currentValueLabel ?? t('kasl.policy.none'),
              }),
            ),
          )}
        </>
      );
    case 'STALE':
      return (
        <>
          <p>{t('kasl.policy.enforce.q.stale.lead')}</p>
          {list(details)}
        </>
      );
    case 'SECTION':
      return (
        <p>
          {t(
            reason === 'NEW'
              ? 'kasl.policy.enforce.q.section.new'
              : view.previousVersion === null
                ? 'kasl.policy.enforce.q.section.removedFirst'
                : 'kasl.policy.enforce.q.section.removed',
          )}
        </p>
      );
    case 'GUEST_SECTION':
      return <p>{t('kasl.policy.enforce.q.guest.lead')}</p>;
    case 'AGENCY_MISMATCH': {
      const child = view.kind === 'CHILD_PRIVACY';
      return (
        <PolicyAgencyMismatchNotice
          child={child}
          trustees={
            <TextLink
              to={policyQuestionsPath(view.kind, view.id, child ? CHILD_TRUSTEES : TRUSTEES)}
            >
              {t(
                child
                  ? 'kasl.policy.questions.agencyMismatch.child.outsourced.link'
                  : 'kasl.policy.questions.agencyMismatch.outsourced.link',
              )}
            </TextLink>
          }
          agency={
            <TextLink
              to={policyQuestionsPath(
                'INTERNAL_PLAN',
                view.kind === 'INTERNAL_PLAN' ? view.id : undefined,
                PLAN_AGENCY,
              )}
            >
              {t('kasl.policy.questions.agencyMismatch.own.link')}
            </TextLink>
          }
        />
      );
    }
    case 'OVERSEAS_MATCH':
      return (
        <>
          <p>{t('kasl.policy.enforce.q.overseas.lead')}</p>
          {view.overseas !== null && (
            <PolicyOverseasCheck overseas={view.overseas} documentId={view.id} inQuestion />
          )}
        </>
      );
  }
}

/** 고칠 것이 있을 때 갈 화면. 어긋난 위탁의 답은 안내 안에 그 질문으로 가는 링크가 있다 */
function QuestionFix({
  question,
  view,
}: {
  question: PolicyEnforceQuestion;
  view: PolicyEnforcementView;
}) {
  const t = useKaslAdminT();
  const subject = questionSubject(question, t);
  switch (question.type) {
    case 'AGENCY_MISMATCH':
      return null;
    case 'FACTS':
    case 'STALE':
    case 'SECTION':
    case 'GUEST_SECTION':
      return (
        <p>
          <TextLink
            to={policySectionsPath(view.id, view.kind)}
            aria-label={t('kasl.policy.enforce.q.fix.sectionsOf', { subject })}
          >
            {t('kasl.policy.enforce.q.fix.sections')}
          </TextLink>
        </p>
      );
    case 'ITEM':
    case 'PROCESSOR_NAME':
    case 'OVERSEAS_MATCH':
      return (
        <p>
          <TextLink
            to={policyDocumentPath(view.id, view.kind)}
            aria-label={t('kasl.policy.enforce.q.fix.draftOf', { subject })}
          >
            {t('kasl.policy.enforce.q.fix.draft')}
          </TextLink>
        </p>
      );
  }
}

interface QuestionProps {
  question: PolicyEnforceQuestion;
  view: PolicyEnforcementView;
  value: PolicyEnforceAnswer | undefined;
  error: string | undefined;
  inputRef: (element: HTMLInputElement | null) => void;
  onChange: (value: PolicyEnforceAnswer | undefined) => void;
}

/** 시스템이 판정하지 못해 관리자에게 묻는 것 하나. 답이 하나면 체크박스, 둘이면 라디오다 */
function Question({ question, view, value, error, inputRef, onChange }: QuestionProps) {
  const t = useKaslAdminT();
  const headingId = useId();
  const subject = questionSubject(question, t);
  const values = { processorName: view.processorName?.name ?? '', facts: question.facts.length };
  const only = question.options.length === 1 ? question.options[0] : undefined;
  return (
    <div
      role="group"
      aria-labelledby={headingId}
      className="border-line rounded-card flex flex-col gap-2 border p-4"
      data-kasl-policy-question={question.id}
    >
      <h3 id={headingId} className={`${labelClass} wrap-anywhere`}>
        {subject}
      </h3>
      <QuestionReason question={question} view={view} />
      <QuestionFix question={question} view={view} />
      {only !== undefined ? (
        <CheckboxField
          label={
            // 시행 기록에서는 표가 보이지 않으므로 이 화면에서만 "위 표"라고 적는다
            question.type === 'OVERSEAS_MATCH'
              ? t(
                  view.overseas !== null && view.overseas.transfers.length > 0
                    ? 'kasl.policy.enforce.q.overseas.table'
                    : 'kasl.policy.enforce.q.overseas.answer',
                )
              : answerText(question, only, values, t)
          }
          subject={subject}
          {...(question.type === 'PROCESSOR_NAME'
            ? { help: t('kasl.policy.enforce.q.name.help') }
            : question.type === 'AGENCY_MISMATCH'
              ? { help: t('kasl.policy.enforce.q.agency.help') }
              : {})}
          required
          value={value === only}
          error={error}
          inputRef={inputRef}
          onChange={(checked) => {
            onChange(checked ? only : undefined);
          }}
        />
      ) : (
        <RadioGroupField
          label={t('kasl.policy.enforce.q.choice')}
          within={headingId}
          name={`${headingId}-answer`}
          required
          value={value ?? ''}
          error={error}
          inputRef={inputRef}
          options={question.options.map((option) => ({
            value: option,
            label: answerText(question, option, values, t),
          }))}
          onChange={(next) => {
            onChange(question.options.find((option) => option === next));
          }}
        />
      )}
    </div>
  );
}

/** 폼의 칸과 그 오류. 질문의 오류는 `answers.<질문 이름>`이다(서버의 칸 이름과 같다) */
type Errors = Readonly<Record<string, string>>;

/** 먼저 채울 것이 새로 생겼다는 오류의 칸. 폼에는 없고 화면을 다시 읽으면 보인다 */
const BLOCKER_FIELDS: ReadonlySet<string> = new Set(['bodyHtml', 'overseas']);

interface FormProps {
  view: PolicyEnforcementView;
  /** 그사이 본문이나 설정이 달라졌다. 화면의 값을 다시 읽는다 */
  onChanged: () => Promise<void>;
  onEnforced: (enforced: PolicyDocumentDetail, effectiveDate: string) => Promise<void>;
}

/** 시행할 수 있는 초안: 확인할 것, 본문 확인, 변경의 성격, 시행일, 승인 기록, [시행] */
function EnforceForm({ view, onChanged, onEnforced }: FormProps) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useSiteApi();
  const lawBasis = useLawBasis();
  const status = useActionStatus();
  const baseId = useId();
  const plan = view.kind === 'INTERNAL_PLAN';
  const terms = termsText(view.termsAudience);
  // 화면을 연 날(한국 시간). 서버가 같은 규칙으로 다시 본다
  const [today] = useState(() => isoDate(Date.now()));
  const [answers, setAnswers] = useState<Readonly<Record<string, PolicyEnforceAnswer>>>({});
  const [bodyConfirmed, setBodyConfirmed] = useState(false);
  const [major, setMajor] = useState(false);
  const [reconsent, setReconsent] = useState(false);
  const [adverse, setAdverse] = useState<'yes' | 'no' | null>(null);
  const majorDate = view.majorRecommendedEffectiveDate;
  const adverseDate = view.adverseEarliestEffectiveDate;
  const adverseAsked = adverseDate !== null;
  // 권장 시행일은 변경의 성격에 따라 다르다. 더 이른 날도 고를 수 있지만 사유를 적는다. 불리한 약관 변경만 가장 이른 날보다 이르면
  // 막는다(약관이 약속한 예고 기간). 불리한지 답하기 전에는 날짜를 채우지 않는다
  const recommendedFor = (isMajor: boolean, answer: 'yes' | 'no' | null) =>
    (isMajor ? majorDate : answer === 'yes' ? adverseDate : null) ?? view.recommendedEffectiveDate;
  const recommended = adverseAsked && adverse === null ? today : recommendedFor(major, adverse);
  // 관리자가 직접 고른 시행일은 답을 바꿔도 그대로 둔다
  const [dateChosen, setDateChosen] = useState(false);
  const [effectiveDate, setEffectiveDate] = useState(adverseAsked ? '' : recommended);
  const [earlyReason, setEarlyReason] = useState('');
  // 파는 사이트의 약관은 불리하지 않은 변경도 예고 기간보다 이르게 시행할 수 없고, 바꾸는 이유를 방문자에게 알린다
  const [changeReason, setChangeReason] = useState('');
  const { noticeRequired } = view;
  const earliest = adverse === 'yes' || noticeRequired ? recommended : today;
  const early =
    adverse !== 'yes' &&
    !noticeRequired &&
    effectiveDate !== '' &&
    effectiveDate >= today &&
    effectiveDate < recommended;
  const [withApproval, setWithApproval] = useState(view.approvalRequired);
  const [name, setName] = useState('');
  const [title, setTitle] = useState('');
  const [approvedOn, setApprovedOn] = useState(today);
  const [reference, setReference] = useState('');
  const [errors, setErrors] = useState<Errors>({});
  const [busy, setBusy] = useState(false);
  const inputs = useRef(new Map<string, HTMLElement>());
  const guard = useFormGuard();

  const register = (field: string, element: HTMLElement | null) => {
    if (element === null) inputs.current.delete(field);
    else inputs.current.set(field, element);
  };
  const clear = (...fields: string[]) => {
    setErrors((current) =>
      Object.fromEntries(Object.entries(current).filter(([field]) => !fields.includes(field))),
    );
  };

  /** 칸마다의 오류를 보이고 화면에 놓인 차례대로 첫 오류 칸으로 초점을 옮긴다 */
  const fail = (found: Errors) => {
    setErrors(found);
    const order = [
      ...view.questions.map((question) => `answers.${question.id}`),
      'bodyConfirmed',
      'majorChange',
      'reconsentRequired',
      'adverseChange',
      'changeReason',
      'effectiveDate',
      'earlyReason',
      'approval.name',
      'approval.title',
      'approval.approvedOn',
    ];
    const first = order.find((field) => found[field] !== undefined);
    if (first === undefined) return;
    announce(found[first] ?? '', 'assertive');
    const input = inputs.current.get(first);
    if (input !== undefined) focusByCode(input);
  };

  const check = (): Errors => {
    const found: Record<string, string> = {};
    for (const question of view.questions) {
      if (answers[question.id] === undefined) {
        found[`answers.${question.id}`] = t('kasl.policy.enforce.answerRequired');
      }
    }
    if (!bodyConfirmed) found['bodyConfirmed'] = t('kasl.policy.enforce.read.required');
    if (adverseAsked && adverse === null) found['adverseChange'] = t(terms.adverseRequired);
    if (noticeRequired && changeReason.trim() === '') {
      found['changeReason'] = t('kasl.policy.enforce.changeReasonRequired');
    }
    if (effectiveDate === '') found['effectiveDate'] = t('kasl.policy.enforce.dateRequired');
    else if (adverse === 'yes' && effectiveDate < earliest) {
      found['effectiveDate'] = t(terms.adverseNotice, { date: dayText(earliest, locale) });
    } else if (effectiveDate < today) {
      found['effectiveDate'] = t('kasl.policy.enforce.datePast');
    } else if (noticeRequired && effectiveDate < earliest) {
      found['effectiveDate'] = t('kasl.policy.enforce.notice.date.error', {
        date: dayText(earliest, locale),
      });
    } else if (early && earlyReason.trim() === '') {
      found['earlyReason'] = t('kasl.policy.enforce.earlyReasonRequired');
    }
    if (withApproval) {
      if (name.trim() === '') found['approval.name'] = t('kasl.policy.approval.nameRequired');
      if (title.trim() === '') found['approval.title'] = t('kasl.policy.approval.titleRequired');
      if (approvedOn === '') {
        found['approval.approvedOn'] = t('kasl.policy.approval.dateRequired');
      } else if (approvedOn > today) {
        found['approval.approvedOn'] = t('kasl.policy.approval.dateFuture');
      }
    }
    return found;
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found = check();
    if (Object.keys(found).length > 0) {
      fail(found);
      return;
    }
    setErrors({});
    setBusy(true);
    status.start(t('kasl.content.working'));
    api
      .enforcePolicy(view.id, {
        effectiveDate,
        lockVersion: view.lockVersion,
        reviewToken: view.reviewToken,
        bodyConfirmed,
        answers,
        ...(majorDate === null
          ? {}
          : { majorChange: major, reconsentRequired: major && reconsent }),
        ...(adverseAsked ? { adverseChange: adverse === 'yes' } : {}),
        ...(noticeRequired ? { changeReason: changeReason.trim() } : {}),
        ...(early ? { earlyReason: earlyReason.trim() } : {}),
        ...(withApproval
          ? {
              approval: {
                name: name.trim(),
                title: title.trim(),
                approvedOn,
                ...(reference.trim() === '' ? {} : { reference: reference.trim() }),
              },
            }
          : {}),
      })
      .then(
        (enforced) => {
          guard.saved();
          return onEnforced(enforced, effectiveDate);
        },
        async (error: unknown) => {
          if (isSessionEnded(error)) return;
          const fields = isApiError(error, 'validation')
            ? error.fieldErrors.map((item) => item.field)
            : [];
          if (isConflict(error) || fields.some((field) => BLOCKER_FIELDS.has(field))) {
            // 다른 관리자가 본문을 고쳤거나 설정이 달라졌다. 확인한 것은 옛 내용의 것이므로 지우고, 날짜와 승인 기록은 남긴다
            setAnswers({});
            setBodyConfirmed(false);
            status.reset();
            await onChanged();
            return;
          }
          if (isApiError(error, 'validation')) {
            const found: Record<string, string> = {};
            for (const item of error.fieldErrors) {
              found[item.field === 'approval' ? 'approval.name' : item.field] ??= item.message;
            }
            // 화면에 없는 칸의 오류뿐이면 칸 옆에 보일 곳이 없다
            if (Object.keys(found).some((field) => inputs.current.has(field))) {
              status.failAtField({ as: 'action' });
              fail(found);
              return;
            }
          }
          status.fail(error, { as: 'action' });
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const later = effectiveDate > today;
  const date = effectiveDate === '' ? '' : dayText(effectiveDate, locale);
  const result = ((): string => {
    if (effectiveDate === '') return t('kasl.policy.enforce.result.noDate');
    if (plan) {
      if (later) return t('kasl.policy.enforce.result.plan.later', { date });
      return t(
        view.replacesCurrent
          ? 'kasl.policy.enforce.result.plan.now'
          : 'kasl.policy.enforce.result.plan.first',
      );
    }
    if (later) {
      // 공개 화면의 예고는 시행 중인 버전에 붙는다. 첫 버전과 아동용 안내는 시행일까지 공개 화면에 보이지 않는다
      if (!view.replacesCurrent || view.kind === 'CHILD_PRIVACY') {
        return t('kasl.policy.enforce.result.laterQuiet', { date });
      }
      return view.kind === 'TERMS'
        ? t(terms.resultLater, { date })
        : t('kasl.policy.enforce.result.later', { date });
    }
    if (view.kind === 'TERMS') return t(view.replacesCurrent ? terms.resultNow : terms.resultFirst);
    return t(
      view.replacesCurrent ? 'kasl.policy.enforce.result.now' : 'kasl.policy.enforce.result.first',
    );
  })();

  return (
    <AdminForm guardLeave={guard} onSubmit={submit}>
      {view.questions.length > 0 && (
        <section
          aria-labelledby={`${baseId}-questions`}
          className="flex flex-col gap-4"
          data-kasl-policy-questions-to-check=""
        >
          <h2 id={`${baseId}-questions`} className="text-xl font-bold">
            {t('kasl.policy.enforce.questions.title', { count: view.questions.length })}
          </h2>
          <p className="text-text-muted">{t('kasl.policy.enforce.questions.lead')}</p>
          {view.questions.map((question) => (
            <Question
              key={question.id}
              question={question}
              view={view}
              value={answers[question.id]}
              error={errors[`answers.${question.id}`]}
              inputRef={(element) => {
                register(`answers.${question.id}`, element);
              }}
              onChange={(value) => {
                setAnswers((current) => {
                  const { [question.id]: _old, ...others } = current;
                  return value === undefined ? others : { ...others, [question.id]: value };
                });
                clear(`answers.${question.id}`);
              }}
            />
          ))}
        </section>
      )}
      <section aria-labelledby={`${baseId}-form`} className="flex flex-col gap-7">
        <h2 id={`${baseId}-form`} className="text-xl font-bold">
          {t('kasl.policy.enforce.form.title')}
        </h2>
        <CheckboxField
          label={t(READ_LABEL[view.kind])}
          subject={t('kasl.policy.enforce.read.subject')}
          help={t('kasl.policy.enforce.read.help')}
          {...(view.kind === 'TERMS' ? { moreHelp: t(terms.readHelp) } : {})}
          required
          value={bodyConfirmed}
          error={errors['bodyConfirmed']}
          inputRef={(element) => {
            register('bodyConfirmed', element);
          }}
          onChange={(value) => {
            setBodyConfirmed(value);
            clear('bodyConfirmed');
          }}
        />
        {majorDate !== null && (
          <div className="flex flex-col gap-3">
            <CheckboxField
              label={t('kasl.policy.enforce.major')}
              help={t('kasl.policy.enforce.major.help', { date: dayText(majorDate, locale) })}
              value={major}
              error={errors['majorChange']}
              inputRef={(element) => {
                register('majorChange', element);
              }}
              onChange={(value) => {
                setMajor(value);
                if (!value) setReconsent(false);
                if (!dateChosen) setEffectiveDate(recommendedFor(value, adverse));
                clear('majorChange', 'reconsentRequired', 'effectiveDate', 'earlyReason');
              }}
            />
            {major && (
              <CheckboxField
                label={t('kasl.policy.enforce.reconsent')}
                help={t('kasl.policy.enforce.reconsent.help')}
                value={reconsent}
                error={errors['reconsentRequired']}
                inputRef={(element) => {
                  register('reconsentRequired', element);
                }}
                onChange={(value) => {
                  setReconsent(value);
                  clear('reconsentRequired');
                }}
              />
            )}
          </div>
        )}
        {adverseAsked && (
          <RadioGroupField
            label={t(terms.adverse)}
            subject={t('kasl.terms.flags.adverse.short')}
            help={t(terms.adverseHelp)}
            moreHelp={t(terms.adverseMore)}
            // 근거는 다시 동의를 받는 까닭이다. 회원이 없는 사이트에는 다시 동의할 사람이 없다
            basis={
              view.termsAudience === 'GUESTS' || view.termsAudience === 'BUYERS'
                ? undefined
                : lawBasis(
                    'termsAct',
                    t('kasl.terms.flags.adverse.help.basis.article'),
                    t('kasl.terms.flags.adverse.help.basis.summary'),
                  )
            }
            name={`${baseId}-adverse`}
            required
            value={adverse ?? ''}
            error={errors['adverseChange']}
            inputRef={(element) => {
              register('adverseChange', element);
            }}
            options={[
              { value: 'yes', label: t('kasl.terms.flags.adverse.yes') },
              { value: 'no', label: t(terms.adverseNo) },
            ]}
            onChange={(value) => {
              const answer = value === 'yes' ? 'yes' : 'no';
              setAdverse(answer);
              if (!dateChosen) setEffectiveDate(recommendedFor(major, answer));
              clear('adverseChange', 'effectiveDate', 'earlyReason');
            }}
          />
        )}
        {noticeRequired && (
          <TextAreaField
            label={t('kasl.policy.enforce.changeReason')}
            help={t('kasl.policy.enforce.changeReason.help')}
            required
            rows={2}
            maxLength={500}
            value={changeReason}
            error={errors['changeReason']}
            inputRef={(element) => {
              register('changeReason', element);
            }}
            onChange={(value) => {
              setChangeReason(value);
              clear('changeReason');
            }}
          />
        )}
        <TextField
          label={t('kasl.policy.enforce.date')}
          help={
            adverseAsked && adverse === null
              ? t(terms.dateHelp)
              : adverse === 'yes'
                ? t(terms.dateHelpAdverse, { date: dayText(earliest, locale) })
                : noticeRequired
                  ? t('kasl.policy.enforce.notice.date.help', { date: dayText(earliest, locale) })
                  : recommended > today
                    ? t('kasl.policy.enforce.date.helpNotice', {
                        date: dayText(recommended, locale),
                      })
                    : t('kasl.policy.enforce.date.help')
          }
          type="date"
          required
          autoComplete="off"
          min={earliest}
          value={effectiveDate}
          error={errors['effectiveDate']}
          inputRef={(element) => {
            register('effectiveDate', element);
          }}
          onChange={(value) => {
            setEffectiveDate(value);
            setDateChosen(value !== '');
            clear('effectiveDate', 'earlyReason');
          }}
        />
        {early && (
          <>
            <Notice tone="warning">
              {t(
                view.kind === 'TERMS'
                  ? 'kasl.terms.enforce.early'
                  : major
                    ? 'kasl.policy.enforce.earlyMajor'
                    : 'kasl.policy.enforce.early',
                {
                  recommended: daysBetween(today, recommended),
                  days: daysBetween(today, effectiveDate),
                },
              )}
            </Notice>
            <TextAreaField
              label={t('kasl.policy.enforce.earlyReason')}
              help={t('kasl.policy.enforce.earlyReason.help')}
              required
              rows={2}
              maxLength={500}
              value={earlyReason}
              error={errors['earlyReason']}
              inputRef={(element) => {
                register('earlyReason', element);
              }}
              onChange={(value) => {
                setEarlyReason(value);
                clear('earlyReason');
              }}
            />
          </>
        )}
        {!view.approvalRequired && (
          <CheckboxField
            label={t('kasl.policy.approval.toggle')}
            help={t('kasl.policy.approval.toggle.help')}
            value={withApproval}
            onChange={setWithApproval}
          />
        )}
        {withApproval && (
          <fieldset className="flex flex-col gap-4">
            <legend className={`mb-2 ${labelClass}`}>
              {t(
                view.approvalRequired
                  ? 'kasl.policy.approval.legendRequired'
                  : 'kasl.policy.approval.legend',
              )}
            </legend>
            <TextField
              label={t('kasl.policy.approval.name')}
              required
              autoComplete="off"
              value={name}
              error={errors['approval.name']}
              inputRef={(element) => {
                register('approval.name', element);
              }}
              onChange={(value) => {
                setName(value);
                clear('approval.name');
              }}
            />
            <TextField
              label={t('kasl.policy.approval.jobTitle')}
              help={t('kasl.policy.approval.jobTitle.help')}
              required
              autoComplete="off"
              value={title}
              error={errors['approval.title']}
              inputRef={(element) => {
                register('approval.title', element);
              }}
              onChange={(value) => {
                setTitle(value);
                clear('approval.title');
              }}
            />
            <TextField
              label={t('kasl.policy.approval.approvedOn')}
              type="date"
              required
              autoComplete="off"
              max={today}
              value={approvedOn}
              error={errors['approval.approvedOn']}
              inputRef={(element) => {
                register('approval.approvedOn', element);
              }}
              onChange={(value) => {
                setApprovedOn(value);
                clear('approval.approvedOn');
              }}
            />
            <TextField
              label={t('kasl.policy.approval.reference')}
              help={t('kasl.policy.approval.reference.help')}
              autoComplete="off"
              value={reference}
              onChange={setReference}
            />
          </fieldset>
        )}
        <div className="border-line flex flex-col items-start gap-3 border-t pt-4">
          {/* 되돌릴 수 없는 것과 누구에게 언제 보이는지. 버튼에 초점이 가면 함께 읽힌다 */}
          <p id={`${baseId}-result`} data-kasl-policy-enforce-result="">
            {result}
          </p>
          <Button
            type="submit"
            variant="primary"
            aria-disabled={busy ? true : undefined}
            aria-describedby={`${baseId}-result`}
          >
            {t(later ? 'kasl.policy.enforce.schedule' : 'kasl.policy.enforce.action')}
          </Button>
          <ActionStatus state={status.state} />
        </div>
      </section>
    </AdminForm>
  );
}

/**
 * 초안을 시행하는 화면 (`/policy-documents/:id/enforce`, 내부 관리계획은 `/internal-plan-documents/:id/enforce`, 이용약관은
 * `/terms-documents/:id/enforce`, 최고관리자). 문서 목록에서 초안의 [시행]으로 들어온다. 초안을 고치는 화면(`PolicyDetailPage`)과 나누어, 여기서는 마지막으로 저장한 본문을 읽고 시행만 한다.
 *
 * - 작성할 자리가 남았거나 본문이 비었으면 폼 대신 먼저 채울 것과 그 자리로 가는 링크만 보인다.
 * - 법이 정한 필수 항목이 본문에 있는지는 서버가 판정한다(`PolicyEnforceChecks`). 관리자에게는 서버가 판정하지 못한 것만 묻고(없으면 그
 *   구역이 없다), 본문이 실제와 같은지는 확인 하나로 받는다. 무엇을 물을지는 화면이 정하지 않는다.
 * - 시행 중인 처리방침을 바꾸면 중대한 변경인지, 이용약관을 바꾸면 회원에게 불리한 변경인지 답하고, 그에 따라 권장하는 시행일이 달라진다.
 * - 확인하는 사이에 다른 관리자가 본문을 고치거나 설정이 달라지면(409) 다시 읽어 확인을 다시 받는다. 시행일과 승인 기록은 남는다.
 * - 시행하면 목록으로 가고 초점은 그 버전의 줄로 간다. 초안이 아닌 버전의 주소면 그 버전의 화면으로 바꿔 준다.
 */
export function PolicyEnforcePage() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useSiteApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const focusAfterRender = useFocusAfterRender();
  const { pathname } = useLocation();
  const { id: param } = useParams();
  const id = Number(param);
  const valid = Number.isInteger(id) && id > 0;
  const changedRef = useRef<HTMLDivElement>(null);
  const [changed, setChanged] = useState(false);
  const enforcement = useQuery({
    queryKey: [...apiKey(policyEnforcementUrl(id)), 'edit'],
    queryFn: ({ signal }) => api.policyEnforcement(id, signal),
    enabled: valid,
    ...EDIT_QUERY,
  });
  const view = enforcement.data;
  const title =
    view === undefined
      ? null
      : t('kasl.policy.enforce.pageTitle', {
          kind: t(POLICY_KIND_LABEL[view.kind]),
          version: view.version,
        });
  usePageTitle(title);

  if (!valid) return <AdminNotFoundPage />;
  if (isConflict(enforcement.error)) {
    // 초안이 아니다(이미 시행했거나 예약했다)
    const kind = pathname.startsWith(TERMS_DOCUMENTS_PATH)
      ? 'TERMS'
      : pathname.startsWith(INTERNAL_PLAN_DOCUMENTS_PATH)
        ? 'INTERNAL_PLAN'
        : undefined;
    return <Navigate to={policyDocumentPath(id, kind)} replace />;
  }
  if (enforcement.isPending) return <LoadingState />;
  if (isLoadFailed(enforcement)) {
    return isApiError(enforcement.error, 'not-found') ? (
      <AdminNotFoundPage />
    ) : (
      <ErrorState onRetry={() => void enforcement.refetch()} />
    );
  }
  if (view === undefined || title === null) return <LoadingState />;

  const reload = async () => {
    const latest = await enforcement.refetch();
    if (latest.isError) {
      // 초안이 아니면 위에서 그 버전의 화면으로 바꾼다
      if (isConflict(latest.error)) {
        notify(t('kasl.policy.enforce.notDraft'), { tone: 'info', keepOnNavigate: true });
      } else {
        showFailure(latest.error);
      }
      return;
    }
    setChanged(true);
    focusAfterRender(changedRef);
  };

  const enforced = async (next: PolicyDocumentDetail, effectiveDate: string) => {
    await queryClient.invalidateQueries({ queryKey: [POLICY_DOCUMENTS_URL] });
    void queryClient.invalidateQueries({ queryKey: [POLICY_KINDS_URL] });
    void queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] });
    const publicPath = policyPublicPath(next.kind);
    notify(enforcedText(next, view, dayText(effectiveDate, locale), t), {
      keepOnNavigate: true,
      // 시행한 문서는 홈페이지에서 바로 확인한다
      ...(next.status === 'CURRENT' && publicPath !== null
        ? { link: { href: publicPath, label: t('kasl.policy.viewPublic') } }
        : {}),
    });
    void navigate(policyListPath(next.kind), { state: enforcedState(next.kind, next.version) });
  };

  const blocked = view.blockers.length > 0;
  let notice: ReactNode = null;
  if (changed) {
    notice = (
      <div ref={changedRef} role="alert" tabIndex={-1} className="mb-6 max-w-3xl">
        <Notice tone="warning">
          {t(blocked ? 'kasl.policy.enforce.changed.blocked' : 'kasl.policy.enforce.changed')}
        </Notice>
      </div>
    );
  }
  return (
    <>
      <PageHeader
        title={title}
        parent={{
          label: t(policyListTitle(view.kind)),
          to: policyListPath(view.kind),
        }}
        actions={
          <LinkButton to={policyDocumentPath(view.id, view.kind)}>
            {t('kasl.policy.enforce.editDraft')}
          </LinkButton>
        }
      />
      {notice}
      {view.previousVersion !== null && (
        <p className="mb-6">
          <TextLink to={policyComparisonPath(view.id, view.kind)}>
            {t('kasl.policy.compare.link', { version: view.previousVersion })}
          </TextLink>
        </p>
      )}
      {blocked ? (
        <Blocked view={view} />
      ) : (
        <>
          <EnforceBody view={view} />
          <SystemChecks view={view} />
          {view.overseas !== null &&
            !view.questions.some((question) => question.type === 'OVERSEAS_MATCH') && (
              <PolicyOverseasCheck overseas={view.overseas} documentId={view.id} />
            )}
          <EnforceForm view={view} onChanged={reload} onEnforced={enforced} />
        </>
      )}
    </>
  );
}

/** 시행하거나 예약한 뒤 목록에서 보일 알림 */
function enforcedText(
  next: PolicyDocumentDetail,
  view: PolicyEnforcementView,
  date: string,
  t: T,
): string {
  const values = { kind: t(POLICY_KIND_LABEL[next.kind]), version: next.version };
  if (next.status !== 'CURRENT') {
    return next.kind === 'TERMS' && view.replacesCurrent
      ? t('kasl.terms.enforce.scheduled', { version: next.version, date })
      : t('kasl.policy.enforce.scheduled', { ...values, date });
  }
  if (next.kind === 'TERMS' && !view.replacesCurrent) {
    return t(termsText(view.termsAudience).firstDone, { version: next.version });
  }
  return t(
    next.kind === 'INTERNAL_PLAN' ? 'kasl.policy.enforce.done.plan' : 'kasl.policy.enforce.done',
    values,
  );
}
