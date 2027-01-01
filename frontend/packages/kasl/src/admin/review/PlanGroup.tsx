import { type ReactNode, useId, useRef } from 'react';
import { useHref } from 'react-router';
import type {
  PlanAccountView,
  PlanCheckView,
  PlanGroupAnswer,
  PlanGroupView,
  PlanSectionView,
} from '../../api/types.ts';
import { formatDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { BodyHtml } from '../../site/BodyHtml.tsx';
import { ToneIcon } from '../../ui/Alert.tsx';
import { CheckboxField, CheckboxGroupError, HelpParagraph } from '../../ui/form.tsx';
import { RadioGroupField, TextAreaField, TextField } from '../AdminForm.tsx';
import { TextLink } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { Notice } from '../Notice.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { FollowUpStatus, checkName, isOpen, useDay } from './PlanFollowUp.tsx';
import { useVerticalOverflow } from '../overflow.ts';
import { ACCESS_RULES_PATH } from '../access/access-api.ts';
import { AUDIT_LOGS_PATH } from '../audit/audit-api.ts';
import { ACCOUNTS_PATH } from '../manage/AccountListPage.tsx';
import { PRIVACY_INCIDENTS_PATH } from '../privacy/incidents-api.ts';
import { RETENTION_HOLDS_PATH } from '../retention/retention-api.ts';
import {
  ACCESS_REVIEW_PATH,
  ACCOUNT_REVIEW_PATH,
  DORMANT_ACCOUNTS_PATH,
  PRIVACY_TRAINING_PATH,
} from './review-api.ts';
import {
  INTERNAL_PLAN_PATH,
  POLICY_CONTACTS_PATH,
  POLICY_QUESTIONS_PATH,
} from '../site/site-api.ts';

/**
 * 이 화면이 근거 문구를 가진 호의 키(서버 `InternalPlanItem`), 호 번호의 순서. 서버가 이 목록에 없는 번호를 주면(고시 개정 뒤 화면이
 * 아직 바뀌지 않은 경우) 근거 버튼 없이 보인다. 키마다 근거 문구가 있는지는 타입 검사가 본다.
 */
export const PLAN_ITEM_KEYS = [
  'organization',
  'officer',
  'roles',
  'supervision-training',
  'access-rights',
  'access-control',
  'encryption',
  'access-logs',
  'malware',
  'vulnerability',
  'physical',
  'output-copy',
  'destruction',
  'breach-response',
  'risk',
  'trustees',
  'plan-upkeep',
  'others',
] as const;

/** 값을 보거나 고치는 화면. 서버가 준 이름(`PlanValueView.link`)마다의 경로 */
const LINK_PATH = {
  'policy-contacts': POLICY_CONTACTS_PATH,
  accounts: ACCOUNTS_PATH,
  'account-review': ACCOUNT_REVIEW_PATH,
  'privacy-training': PRIVACY_TRAINING_PATH,
  'dormant-accounts': DORMANT_ACCOUNTS_PATH,
  'access-rules': ACCESS_RULES_PATH,
  'access-review': ACCESS_REVIEW_PATH,
  audit: AUDIT_LOGS_PATH,
  'retention-holds': RETENTION_HOLDS_PATH,
  'privacy-incidents': PRIVACY_INCIDENTS_PATH,
  'internal-plan': INTERNAL_PLAN_PATH,
  'policy-questions': POLICY_QUESTIONS_PATH,
} as const;
type LinkName = keyof typeof LINK_PATH;
const isLinkName = (name: string): name is LinkName => Object.hasOwn(LINK_PATH, name);

const ANSWERS: readonly PlanGroupAnswer[] = ['ALL_TRUE', 'SOME_NOT'];

export type PlanFields = { reviewedOn?: string; summary?: string; groups?: string } & Partial<
  Record<`groups.${string}` | `checks.${string}`, string>
>;

/** 확인할 것 하나에 적은 것 */
export interface CheckAnswer {
  /** "그렇지 않은 것"으로 선택했는지. 묶음의 답이 "그렇지 않은 것이 있습니다"일 때만 쓴다 */
  notTrue: boolean;
  /** 무엇이 다른가요 */
  memo: string;
  /** 어떻게 고칠까요 */
  action: string;
  /** 언제까지 고칠까요 */
  actionDueOn: string;
  /** 어떻게 고쳤나요: 지난 점검에서 고치기로 한 것을 이번에 그렇다고 답할 때만 묻는다 */
  fixed: string;
}
export const EMPTY_CHECK: CheckAnswer = {
  notTrue: false,
  memo: '',
  action: '',
  actionDueOn: '',
  fixed: '',
};

/** 그렇지 않다고 답한 것인지 */
export const isNotTrue = (answer: PlanGroupAnswer | undefined, check: CheckAnswer): boolean =>
  answer === 'SOME_NOT' && check.notTrue;

/** 지난 점검에서 고치기로 하고 조치 완료를 기록하지 않은 것을 이번에 그렇다고 답했는지. 어떻게 고쳤는지가 필수다 */
export const needsFixed = (
  view: PlanCheckView,
  answer: PlanGroupAnswer | undefined,
  check: CheckAnswer,
): boolean =>
  (answer === 'ALL_TRUE' || (answer === 'SOME_NOT' && !check.notTrue)) &&
  isOpen(view.last?.followUp);

interface PlanGroupProps {
  group: PlanGroupView;
  /** 관리자 계정 표. "사람과 권한" 묶음에만 있다 */
  accounts: readonly PlanAccountView[];
  answer: PlanGroupAnswer | undefined;
  checkOf: (key: string) => CheckAnswer;
  errors: PlanFields;
  reviewedOn: string;
  dueLimit: string | undefined;
  onAnswer: (answer: PlanGroupAnswer) => void;
  onCheck: (key: string, patch: Partial<CheckAnswer>) => void;
  /** 묶음의 답을 지우는 버튼. 답이 있을 때만 보인다. 라디오는 한 번 고르면 풀 수 없다 */
  clearButton: ReactNode;
  registerRef: (field: string, element: HTMLElement | null) => void;
}

/**
 * 이행 점검의 묶음 하나: 지금 값 → 답하기 전에 확인할 사실 → 확인할 것 → 답. 사실은 저장을 막지 않는다.
 * "그렇지 않은 것이 있습니다"를 고르면 어느 것인지 체크하고, 체크한 것마다 다른 점·고칠 방법·기한이 그 체크박스 바로 뒤에 나타난다.
 */
export function PlanGroup({
  group,
  accounts,
  answer,
  checkOf,
  errors,
  reviewedOn,
  dueLimit,
  onAnswer,
  onCheck,
  clearButton,
  registerRef,
}: PlanGroupProps) {
  const t = useKaslAdminT();
  const id = useId();
  const answerField = `groups.${group.key}.answer` as const;
  const checksField = `groups.${group.key}.checks` as const;
  const checksError = errors[checksField];
  const fixed = group.checks.filter((check) => needsFixed(check, answer, checkOf(check.key)));
  const fixedFields = (check: PlanCheckView) => (
    <TextAreaField
      label={t('kasl.review.plan.check.fixed')}
      help={t('kasl.review.plan.check.fixed.help')}
      required
      rows={2}
      maxLength={1000}
      value={checkOf(check.key).fixed}
      error={errors[`checks.${check.key}.memo`]}
      inputRef={(element: HTMLTextAreaElement | null) => {
        registerRef(`checks.${check.key}.memo`, element);
      }}
      onChange={(value) => {
        onCheck(check.key, { fixed: value });
      }}
    />
  );
  return (
    <fieldset
      className="border-line rounded-card flex max-w-3xl flex-col gap-4 border p-4"
      data-kasl-plan-group={group.key}
    >
      <legend className="px-1">
        <h2 id={`${id}-legend`} className="text-xl font-bold">
          {group.title}
        </h2>
      </legend>
      {group.values.length > 0 && (
        <div className="flex flex-col gap-2">
          <h3 className="font-bold">{t('kasl.review.plan.group.values')}</h3>
          <dl className="flex flex-col gap-1">
            {group.values.map((value) => (
              <div key={value.key} data-kasl-plan-value={value.key}>
                <dt className="inline font-medium">{value.label}: </dt>
                <dd className="inline">
                  {value.text}
                  {value.link !== null && isLinkName(value.link) && (
                    <>
                      {' '}
                      <ValueLink name={value.link} />
                    </>
                  )}
                </dd>
              </div>
            ))}
          </dl>
        </div>
      )}
      {accounts.length > 0 && <Accounts accounts={accounts} />}
      {group.notices.length > 0 && (
        <div data-kasl-plan-notices="">
          <Notice tone="warning" title={t('kasl.review.plan.group.notices')}>
            <ul className="flex list-disc flex-col gap-1 ps-6">
              {group.notices.map((notice) => (
                <li key={notice}>{notice}</li>
              ))}
            </ul>
          </Notice>
        </div>
      )}
      <div className="flex flex-col gap-2">
        <h3 className="font-bold">{t('kasl.review.plan.group.checks')}</h3>
        <ul className="flex flex-col gap-4">
          {group.checks.map((check) => (
            <li key={check.key} data-kasl-plan-check={check.key}>
              <CheckText check={check} />
            </li>
          ))}
        </ul>
      </div>
      <RadioGroupField
        label={t('kasl.review.plan.group.question')}
        within={`${id}-legend`}
        name={`plan-group-${group.key}`}
        required
        value={answer ?? ''}
        error={errors[answerField]}
        inputRef={(element: HTMLInputElement | null) => {
          registerRef(answerField, element);
        }}
        onChange={(value) => {
          onAnswer(value as PlanGroupAnswer);
        }}
        options={ANSWERS.map((value) => ({
          value,
          label: t(`kasl.review.plan.group.${value}`),
          // 고칠 방법과 기한의 안내는 이 답을 고른 뒤 입력란 앞에 한 번 보인다. 여기서는 고르기 전에 알아야 하는 것만 적는다
          ...(value === 'SOME_NOT' ? { help: t('kasl.review.plan.group.SOME_NOT.help') } : {}),
        }))}
      />
      {answer === 'ALL_TRUE' &&
        fixed.map((check) => (
          <div
            key={check.key}
            role="group"
            aria-label={checkName(check, t)}
            className="border-line flex flex-col gap-2 border-s-4 ps-3"
          >
            <p className="font-medium">{checkName(check, t)}</p>
            {fixedFields(check)}
          </div>
        ))}
      {answer === 'SOME_NOT' && (
        <div
          role="group"
          aria-labelledby={`${id}-legend ${id}-which`}
          aria-describedby={`${id}-which-lead`}
          className="flex flex-col gap-3"
        >
          <p id={`${id}-which`} className="font-bold">
            {t('kasl.review.plan.group.which')}
          </p>
          <p id={`${id}-which-lead`}>{t('kasl.review.plan.group.which.lead')}</p>
          {group.checks.map((check, index) => {
            const entry = checkOf(check.key);
            const name = checkName(check, t);
            return (
              <div key={check.key} className="flex flex-col gap-2">
                <CheckboxField
                  label={name}
                  value={entry.notTrue}
                  {...(checksError === undefined
                    ? {}
                    : { error: checksError, errorAt: `${id}-which-error` })}
                  announceError={index === 0}
                  inputRef={(element: HTMLInputElement | null) => {
                    if (index === 0) registerRef(checksField, element);
                  }}
                  onChange={(value) => {
                    onCheck(check.key, { notTrue: value });
                  }}
                />
                {entry.notTrue ? (
                  <div
                    role="group"
                    aria-label={name}
                    className="border-line ms-2 flex flex-col gap-3 border-s-4 ps-4"
                  >
                    <TextAreaField
                      label={t('kasl.review.plan.check.memo')}
                      help={t('kasl.review.plan.check.memo.help')}
                      required
                      rows={2}
                      maxLength={1000}
                      value={entry.memo}
                      error={errors[`checks.${check.key}.memo`]}
                      inputRef={(element: HTMLTextAreaElement | null) => {
                        registerRef(`checks.${check.key}.memo`, element);
                      }}
                      onChange={(value) => {
                        onCheck(check.key, { memo: value });
                      }}
                    />
                    <TextAreaField
                      label={t('kasl.review.plan.check.action')}
                      help={t('kasl.review.plan.check.action.help')}
                      required
                      rows={2}
                      maxLength={1000}
                      value={entry.action}
                      error={errors[`checks.${check.key}.action`]}
                      inputRef={(element: HTMLTextAreaElement | null) => {
                        registerRef(`checks.${check.key}.action`, element);
                      }}
                      onChange={(value) => {
                        onCheck(check.key, { action: value });
                      }}
                    />
                    <TextField
                      label={t('kasl.review.plan.check.dueOn')}
                      help={t('kasl.review.plan.check.dueOn.help')}
                      type="date"
                      autoComplete="off"
                      required
                      {...(reviewedOn === '' ? {} : { min: reviewedOn })}
                      {...(dueLimit === undefined ? {} : { max: dueLimit })}
                      value={entry.actionDueOn}
                      error={errors[`checks.${check.key}.actionDueOn`]}
                      inputRef={(element: HTMLInputElement | null) => {
                        registerRef(`checks.${check.key}.actionDueOn`, element);
                      }}
                      onChange={(value) => {
                        onCheck(check.key, { actionDueOn: value });
                      }}
                    />
                  </div>
                ) : (
                  needsFixed(check, answer, entry) && (
                    <div
                      role="group"
                      aria-label={name}
                      className="border-line ms-2 border-s-4 ps-4"
                    >
                      {fixedFields(check)}
                    </div>
                  )
                )}
              </div>
            );
          })}
          <CheckboxGroupError id={`${id}-which-error`} error={checksError} />
        </div>
      )}
      {answer !== undefined && clearButton}
    </fieldset>
  );
}

/** 값을 보거나 고치는 화면으로 가는 링크. 답하던 것을 잃지 않게 새 창으로 연다 */
function ValueLink({ name }: { name: LinkName }) {
  const t = useKaslAdminT();
  const href = useHref(LINK_PATH[name]);
  return (
    <TextLink href={href} newWindow>
      {t(`kasl.review.plan.link.${name}`)}
    </TextLink>
  );
}

/** 관리자 계정 표. 화면 길이가 계정 수를 따라가지 않게 높이를 정하고, 넘치면 키보드로도 스크롤한다(WCAG 2.1.1). 계정 수는 표 위의 값에 있다. 높이는 넘칠 때 마지막 줄이 반쯤 잘려 아래에 더 있음이 보이게 정했다 */
function Accounts({ accounts }: { accounts: readonly PlanAccountView[] }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const boxRef = useRef<HTMLDivElement>(null);
  const scrollable = useVerticalOverflow(boxRef);
  return (
    <div
      ref={boxRef}
      className={`max-h-100 overflow-y-auto ${scrollable ? 'border-line rounded-card border' : ''}`.trim()}
      {...(scrollable
        ? { role: 'region', tabIndex: 0, 'aria-label': t('kasl.review.plan.accounts') }
        : {})}
      data-kasl-plan-accounts=""
    >
      <DataTable
        caption={t('kasl.review.plan.accounts')}
        columns={[
          {
            id: 'name',
            header: t('kasl.review.plan.accounts.name'),
            rowHeader: true,
            cell: (row) => row.name,
          },
          { id: 'role', header: t('kasl.review.plan.accounts.role'), cell: (row) => row.roleName },
          {
            id: 'personalData',
            header: t('kasl.review.plan.accounts.personalData'),
            cell: (row) =>
              t(`kasl.review.plan.accounts.personalData.${row.personalData ? 'yes' : 'no'}`),
          },
          {
            id: 'lastLogin',
            nowrap: true,
            header: t('kasl.review.plan.accounts.lastLogin'),
            cell: (row) =>
              row.lastLoginAt === null
                ? t('kasl.review.plan.accounts.lastLogin.never')
                : formatDate(row.lastLoginAt, locale),
          },
        ]}
        rows={[...accounts]}
        getRowId={(row) => `${row.name} ${row.createdAt}`}
        getRowName={(row) => row.name}
      />
    </div>
  );
}

/**
 * 확인할 것 하나: 이름과 문장, 지난 점검에서 고치기로 한 것, 계획에 적은 글.
 * 문장이 "내부 관리계획 N번에 적은 대로"라고 하면 그 글을 접지 않고 문장 바로 아래에 보인다. 아니면 접어 둔다.
 */
function CheckText({ check }: { check: PlanCheckView }) {
  const t = useKaslAdminT();
  const day = useDay();
  const last = check.last;
  const sections = check.numbers.map((number) => (
    <PlanSection
      key={number}
      number={number}
      check={check}
      section={check.sections.find((section) => section.number === number)}
    />
  ));
  return (
    <div className="flex flex-col gap-2">
      <p>
        <strong className="block">{checkName(check, t)}</strong>
        {check.text}
      </p>
      {last !== null && (
        <div className="border-warning border-s-4 ps-3" data-kasl-plan-check-last="">
          <p className="flex items-start gap-1">
            <ToneIcon tone="warning" />
            <span>
              {t('kasl.review.plan.check.last', {
                date: day(last.reviewedOn),
                action: last.action ?? '',
                due: day(last.followUp.dueOn),
              })}
            </span>
          </p>
          <p>
            {t('kasl.review.plan.check.last.state')}: <FollowUpStatus followUp={last.followUp} />
          </p>
        </div>
      )}
      {check.sectionsShown ? (
        <div className="bg-surface-raised rounded-card p-3">{sections}</div>
      ) : (
        <details className="border-line rounded-card border">
          <summary className="hover:kasl-overlay-fill rounded-card min-h-10 cursor-pointer px-4 py-2">
            {t('kasl.review.plan.sections.summary')}
          </summary>
          <div className="px-4 pb-4">{sections}</div>
        </details>
      )}
    </div>
  );
}

/** 내부 관리계획의 그 번호의 글과 근거. 관리자가 제목을 바꿔 찾지 못했으면 그 사실을 적는다 */
function PlanSection({
  number,
  check,
  section,
}: {
  number: number;
  check: PlanCheckView;
  section: PlanSectionView | undefined;
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const key = PLAN_ITEM_KEYS[number - 1];
  return (
    <div className="flex flex-col gap-1" data-kasl-plan-section={number}>
      <HelpParagraph
        className="font-medium"
        subject={section?.title ?? check.title}
        {...(key === undefined
          ? {}
          : {
              basis: lawBasis(
                'safetyStandard',
                t(`kasl.review.plan.item.${key}.basis.article`),
                t(`kasl.review.plan.item.${key}.basis.summary`),
              ),
            })}
      >
        {section === undefined
          ? t('kasl.review.plan.sections.missing', { number })
          : t('kasl.review.plan.sections.name', { number, title: section.title })}
      </HelpParagraph>
      {/* 읽는 문서가 아니라 답할 때 비교하는 글이라 줄 간격과 문단 사이를 폼의 다른 글에 맞춘다 */}
      {section !== undefined && (
        <BodyHtml html={section.renderedHtml} className="leading-normal [&>*+*]:mt-1.5" />
      )}
    </div>
  );
}
