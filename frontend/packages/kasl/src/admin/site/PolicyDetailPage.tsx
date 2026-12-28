import { useShowFailure } from '../Failure.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useEffect, useId, useLayoutEffect, useRef, useState } from 'react';
import { useNavigate, useParams, useSearchParams } from 'react-router';
import { isApiError, isConflict } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type {
  PolicyDocumentDetail,
  PolicyEnforcementRecord,
  PolicyKind,
  PolicyRenameView,
} from '../../api/types.ts';
import { focusByCode, useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { BodyHtml } from '../../site/BodyHtml.tsx';
import { formatDate, formatDateTime } from '../../i18n/format.ts';
import { REVIEW_ALERTS_URL } from '../review/review-api.ts';
import { useLocale } from '../../i18n/react.tsx';
import { PageHeading, usePageTitle } from '../../routing/RouterShell.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { ConfirmDialog } from '../AdminDialog.tsx';
import { AdminForm } from '../AdminForm.tsx';
import { AdminNotFoundPage } from '../auth/pages.tsx';
import { Button, LinkButton, TextLink } from '../Button.tsx';
import { BodyField, type BodyFieldHandle } from '../content/BodyField.tsx';
import {
  ConflictNotice,
  conflictReason,
  useLeaveGuard,
  useReloadLatest,
  conflictStatusText,
} from '../content/edit.tsx';
import { Notice, useNotify } from '../Notice.tsx';
import { ErrorState, LoadingState } from '../parts.tsx';
import { StatusBadge } from '../StatusBadge.tsx';
import {
  answerText,
  dayText,
  policyPublicPath,
  questionSubject,
  READ_LABEL,
} from './policy-checks.ts';
import { POLICY_KIND_LABEL, POLICY_STATUS, policyMajorBadge } from './PolicyDocumentsPage.tsx';
import { PolicyItemResults } from './PolicyItemResults.tsx';
import { markFillIns, PolicyDiffBox } from './PolicyDraftSections.tsx';
import {
  EDIT_QUERY,
  editKey,
  FILL_IN_PARAM,
  POLICY_CONTACTS_PATH,
  POLICY_DOCUMENTS_URL,
  POLICY_KINDS_URL,
  policyComparisonPath,
  policyDocumentPath,
  policyListPath,
  policyQuestionsPath,
  policySectionsUrl,
  useSiteApi,
} from './site-api.ts';

type T = ReturnType<typeof useKaslAdminT>;
/** 법 문구 개정 버전의 사실 이름 앞부분(서버 `PolicyTemplates.WORDING_FACT_PREFIX`) */
const WORDING_FACT = 'wording.';

/** 서버가 알려 준 비어 있는 법정 최소의 공용 값(`missingContacts`, `PolicyContacts.missingRequired`)의 이름 */
const MISSING_CONTACT = {
  processorName: 'kasl.policy.missingContacts.processorName',
  officerIdentity: 'kasl.policy.missingContacts.officerIdentity',
  officerContact: 'kasl.policy.missingContacts.officerContact',
} as const;

/** 본문에 글이 있는지(태그만 있으면 빈 본문이다) */
const hasText = (html: string) => html.replace(/<[^>]*>/gu, '').trim() !== '';

/** 저장한 초안이 아직 누구에게 보이지 않는지와 다음에 할 일. 내부 관리계획은 공개하지 않는 문서라 관리자를 두고 말한다 */
const SAVED = {
  public: {
    ready: 'kasl.policy.saved.notPublic',
    fillIns: 'kasl.policy.saved.notPublic.fillIns',
  },
  plan: { ready: 'kasl.policy.saved.plan', fillIns: 'kasl.policy.saved.plan.fillIns' },
} as const;

interface DraftProps {
  detail: PolicyDocumentDetail;
  /** 서버가 준 새 상세로 화면을 바꾼다 */
  onChanged: (detail: PolicyDocumentDetail) => void;
  onReload: () => void;
  /** 편집기를 열면서 갈 작성할 자리의 차례(0부터). 없으면 null */
  fillIn: number | null;
}

/**
 * 초안의 편집: [초안 작성 도우미]·[미리 보기] 도구, 본문, 저장, 초안 삭제. 시행은 문서 목록의 [시행]에서 하고, 저장한 상태면 그것을 알린다.
 * 직전 버전의 처리자 이름이 본문에 남아 있으면 [이름만 변경 도우미]로 차이를 보고 편집기에 넣는다.
 */
function DraftEditor({ detail, onChanged, onReload, fillIn }: DraftProps) {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const body = useRef<BodyFieldHandle>(null);
  const [dirty, setDirty] = useState(false);
  const [saving, setSaving] = useState(false);
  const [bodyError, setBodyError] = useState<string>();
  const [conflict, setConflict] = useState<string | null>(null);
  const [previewOpen, setPreviewOpen] = useState(false);
  const [renaming, setRenaming] = useState<PolicyRenameView | null>(null);
  const [renameBusy, setRenameBusy] = useState(false);
  const [confirmingDelete, setConfirmingDelete] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const status = useActionStatus();
  const renameStatus = useActionStatus();
  const leave = useLeaveGuard(dirty);
  // 미리 보기를 열면 그 제목으로 초점을 옮긴다
  const previewHeading = useRef<HTMLHeadingElement>(null);
  const previewShown = useRef(previewOpen);
  useLayoutEffect(() => {
    if (previewShown.current === previewOpen) return;
    previewShown.current = previewOpen;
    if (previewOpen && previewHeading.current !== null) focusByCode(previewHeading.current);
  }, [previewOpen]);
  // 시행 화면의 "먼저 채울 것"에서 왔으면 그 자리로 간다(편집기를 불러온 뒤)
  useEffect(() => {
    if (fillIn !== null) body.current?.goToFillIn(fillIn);
  }, [fillIn]);
  const changed = () => {
    setDirty(true);
    status.markDirty();
  };
  const missing = detail.missingContacts.flatMap((key) => {
    const label = MISSING_CONTACT[key as keyof typeof MISSING_CONTACT] as
      (typeof MISSING_CONTACT)[keyof typeof MISSING_CONTACT] | undefined;
    return label === undefined ? [] : [t(label)];
  });

  const openRename = () => {
    if (renameBusy) return;
    if (dirty) {
      renameStatus.fail(t('kasl.policy.rename.dirty'), { as: 'action' });
      return;
    }
    setRenameBusy(true);
    renameStatus.start(t('kasl.content.working'));
    api
      .policyRename(detail.id)
      .then(
        (view) => {
          renameStatus.reset();
          setRenaming(view);
        },
        (error: unknown) => {
          renameStatus.fail(error, { as: 'action' });
        },
      )
      .finally(() => {
        setRenameBusy(false);
      });
  };

  /** 이름을 바꾼 본문을 편집기에 넣는다. 저장은 관리자가 확인한 뒤 한다 */
  const applyRename = () => {
    if (renaming === null) return;
    body.current?.replace({ html: renaming.bodyHtml, images: [] });
    setRenaming(null);
    changed();
    renameStatus.succeed((time) => t('kasl.policy.rename.done', { time }));
  };

  const remove = () => {
    if (deleting) return;
    setDeleting(true);
    api
      .deletePolicy(detail.id)
      .then(
        async () => {
          await queryClient.invalidateQueries({ queryKey: [POLICY_DOCUMENTS_URL] });
          notify(t('kasl.policy.delete.done', { version: detail.version }), {
            keepOnNavigate: true,
          });
          leave.allowNext();
          void navigate(policyListPath(detail.kind));
        },
        (error: unknown) => {
          showFailure(error);
        },
      )
      .finally(() => {
        setDeleting(false);
      });
  };

  const saved = SAVED[detail.kind === 'INTERNAL_PLAN' ? 'plan' : 'public'];
  const savedText =
    detail.placeholders === 0 ? t(saved.ready) : t(saved.fillIns, { count: detail.placeholders });

  const save = (event: SyntheticEvent) => {
    event.preventDefault();
    if (saving) return;
    const request = body.current?.read();
    if (request === null || request === undefined) return;
    setBodyError(undefined);
    setConflict(null);
    setSaving(true);
    status.start();
    api
      .updatePolicy(detail.id, {
        bodyHtml: request.html,
        lockVersion: body.current?.baseVersion(detail.lockVersion) ?? detail.lockVersion,
      })
      .then(
        (saved) => {
          setDirty(false);
          // 탭에 자동 저장한 작성분을 지운다
          body.current?.saved();
          // 같은 화면에 머물므로 결과는 버튼 옆 상태 줄만 알린다(알림 영역은 스크롤 위쪽이라 보이지 않을 수 있다)
          status.succeed();
          onChanged(saved);
        },
        (error: unknown) => {
          if (isApiError(error, 'validation')) {
            const inBody = error.fieldErrors.find((item) => item.field === 'bodyHtml');
            if (inBody !== undefined) {
              setBodyError(inBody.message);
              announce(inBody.message, 'assertive');
              body.current?.focus();
              status.failAtField();
              return;
            }
          }
          if (isConflict(error)) {
            // 다른 관리자가 먼저 고쳤거나 그사이 시행됐다. 입력한 내용은 그대로 두고 알린다
            setConflict(conflictReason(error, t));
            status.fail(conflictStatusText(error, t));
            return;
          }
          status.fail(error);
        },
      )
      .finally(() => {
        setSaving(false);
      });
  };

  return (
    <section aria-labelledby="kasl-policy-edit" className="mb-10">
      <h2 id="kasl-policy-edit" tabIndex={-1} className="mb-3 text-xl font-bold">
        {t('kasl.policy.edit.title')}
      </h2>
      <p className="mb-4 flex flex-wrap gap-2" data-kasl-policy-tools="">
        <LinkButton to={policyQuestionsPath(detail.kind, detail.id)}>
          {t('kasl.policy.helper.open')}
        </LinkButton>
        <Button
          aria-expanded={previewOpen}
          aria-controls="kasl-policy-preview-panel"
          onClick={() => {
            setPreviewOpen((open) => !open);
          }}
        >
          {t(previewOpen ? 'kasl.policy.preview.hide' : 'kasl.policy.preview.show')}
        </Button>
      </p>
      <div id="kasl-policy-preview-panel" hidden={!previewOpen}>
        {previewOpen && (
          <section aria-labelledby="kasl-policy-preview" className="mb-6 flex flex-col gap-3">
            <h3
              id="kasl-policy-preview"
              ref={previewHeading}
              tabIndex={-1}
              className="text-lg font-bold"
            >
              {t('kasl.policy.preview.title')}
            </h3>
            <p className="text-text-muted">{t('kasl.policy.preview.help')}</p>
            {dirty && <Notice tone="warning">{t('kasl.policy.preview.unsaved')}</Notice>}
            {hasText(detail.bodyHtml) ? (
              <div
                className="kasl-policy-preview border-line rounded-card border p-4"
                data-kasl-policy-preview=""
              >
                <BodyHtml html={markFillIns(detail.renderedHtml)} className="max-w-prose" />
              </div>
            ) : (
              <p>{t('kasl.policy.preview.empty')}</p>
            )}
          </section>
        )}
      </div>
      {detail.renameFrom !== null && detail.currentProcessorName !== null && (
        <div className="mb-4 flex flex-col items-start gap-2" data-kasl-policy-rename="">
          <Notice tone="warning">
            {t('kasl.policy.rename.notice', {
              from: detail.renameFrom,
              to: detail.currentProcessorName,
            })}
          </Notice>
          <Button aria-disabled={renameBusy ? true : undefined} onClick={openRename}>
            {t('kasl.policy.rename.action')}
          </Button>
          <ActionStatus state={renameStatus.state} />
        </div>
      )}
      <AdminForm onSubmit={save}>
        {!hasText(detail.bodyHtml) && !dirty && (
          <Notice tone="info">{t('kasl.policy.edit.empty')}</Notice>
        )}
        {conflict !== null && <ConflictNotice reason={conflict} onReload={onReload} />}
        {detail.processorNameMissing && (
          <Notice tone="warning">
            {t('kasl.policy.processorNameMissing', { name: detail.currentProcessorName ?? '' })}
          </Notice>
        )}
        {missing.length > 0 && (
          // 비어 있는 공용 값은 본문에 작성할 자리로 남는다. 본문에 직접 적을 수도 있지만 설정에 적으면 다음 버전에도 쓰인다
          <Notice tone="warning">
            <p>{t('kasl.policy.missingContacts', { items: missing.join(', ') })}</p>
            <p className="mt-1">
              <TextLink to={POLICY_CONTACTS_PATH}>{t('kasl.policy.missingContacts.link')}</TextLink>
            </p>
          </Notice>
        )}
        <BodyField
          label={t('kasl.policy.field.body')}
          help={t('kasl.policy.field.body.help')}
          moreHelp={t('kasl.policy.field.body.help.more')}
          initialValue={{ html: detail.bodyHtml, images: [] }}
          version={detail.lockVersion}
          handleRef={body}
          error={bodyError}
          sectionHeadingLevel={3}
          highlightFillIns
          images={false}
          videos={false}
          onChange={changed}
        />
        <div className="border-line flex flex-col gap-2 border-t pt-4">
          <div className="flex flex-wrap gap-2">
            <Button type="submit" variant="primary" aria-disabled={saving ? true : undefined}>
              {t('kasl.policy.save')}
            </Button>
            <Button
              variant="danger"
              className="ms-auto"
              aria-disabled={deleting ? true : undefined}
              onClick={() => {
                if (!deleting) setConfirmingDelete(true);
              }}
            >
              {t('kasl.policy.delete.action')}
            </Button>
          </div>
          <ActionStatus state={status.state} />
          {/* 고치기 시작하면 숨기고 저장하면 다시 보이며 상태 줄에 이어 읽힌다. 도우미로 만든 직후와 다시 열었을 때도 같은 안내다 */}
          <div role="status" data-kasl-policy-saved="">
            {!dirty && hasText(detail.bodyHtml) && (
              <Notice
                tone="info"
                actions={
                  <TextLink to={policyListPath(detail.kind)}>
                    {t('kasl.policy.saved.toList')}
                  </TextLink>
                }
              >
                {savedText}
              </Notice>
            )}
          </div>
        </div>
      </AdminForm>
      <ConfirmDialog
        open={confirmingDelete}
        title={t('kasl.policy.delete.action')}
        description={t('kasl.policy.delete.body', { version: detail.version })}
        confirmLabel={t('kasl.policy.delete.action')}
        danger
        busy={deleting}
        onConfirm={remove}
        onCancel={() => {
          if (!deleting) setConfirmingDelete(false);
        }}
      />
      <ConfirmDialog
        open={renaming !== null}
        title={t('kasl.policy.rename.confirm.title')}
        description={
          renaming === null
            ? ''
            : t('kasl.policy.rename.confirm.body', {
                from: renaming.from,
                to: renaming.to,
                count: renaming.count,
              })
        }
        confirmLabel={t('kasl.policy.rename.confirm.action')}
        onConfirm={applyRename}
        onCancel={() => {
          setRenaming(null);
        }}
      >
        {renaming !== null && (
          <PolicyDiffBox
            before={detail.renderedHtml}
            after={renaming.renderedHtml}
            caption={t('kasl.policy.rename.diff.caption')}
          />
        )}
      </ConfirmDialog>
      {leave.dialog}
    </section>
  );
}

/** 시행한 버전의 기록: 시행할 때 시스템이 확인한 것(접어 둔다)과 시행한 관리자가 확인한 것 */
function EnforcementRecord({
  record,
  kind,
}: {
  record: PolicyEnforcementRecord;
  kind: PolicyKind;
}) {
  const t = useKaslAdminT();
  const headingId = useId();
  const { items, processorName, answers } = record;
  const values = { processorName: processorName?.name ?? '' };
  return (
    <section
      aria-labelledby={headingId}
      className="mb-6 flex flex-col gap-2"
      data-kasl-policy-enforcement-record=""
    >
      <h2 id={headingId} className="text-lg font-bold">
        {t('kasl.policy.record.title')}
      </h2>
      {items.length > 0 && (
        <PolicyItemResults
          summary={t('kasl.policy.record.system', { count: items.length })}
          items={items}
        />
      )}
      {processorName?.inBody === true && (
        <p>{t('kasl.policy.enforce.system.name', { name: processorName.name })}</p>
      )}
      <h3 className="font-medium">{t('kasl.policy.record.human')}</h3>
      <ul className="list-disc ps-5">
        <li>{t(READ_LABEL[kind])}</li>
        {answers.map((entry, index) => {
          const answer = answerText(
            entry,
            entry.answer,
            { ...values, facts: entry.details.length },
            t,
          );
          // 무엇을 보고 답했는지. 빠진 항목은 이름이 곧 제목이고, 다른 곳에 적었다는 답에는 붙일 것이 없다
          const seen =
            entry.type === 'FACTS' ||
            entry.type === 'STALE' ||
            (entry.type === 'ITEM' && entry.answer === 'CONFIRMED')
              ? entry.details.map((detail) =>
                  detail === '' ? t('kasl.policy.sections.preamble') : detail,
                )
              : [];
          return (
            <li key={index} className="wrap-anywhere">
              {t('kasl.policy.record.answer', { subject: questionSubject(entry, t), answer })}
              {seen.length > 0 && ` (${seen.join(', ')})`}
            </li>
          );
        })}
      </ul>
    </section>
  );
}

/**
 * 설정이 달라진 버전에서 할 일. 시행 중인 버전은 같은 문서의 초안이나 시행 예정인 버전을 함께 본다(서버 `PolicyDocuments.update`와 같은
 * 판정): 달라진 설정이 들어 있는 버전을 이미 예약했으면 할 일이 없고, 초안이 있거나 예약한 버전도 다르면 새 버전을 만들 수 없다.
 */
function outdatedCase({ status, pending }: PolicyDocumentDetail): keyof typeof OUTDATED_TEXT {
  if (status === 'SCHEDULED') return 'scheduled';
  if (status !== 'CURRENT') return 'other';
  if (pending === null) return 'current';
  if (pending.status !== 'SCHEDULED') return 'draft';
  return pending.changedFacts === 0 ? 'covered' : 'pendingStale';
}

const OUTDATED_TEXT = {
  current: 'kasl.policy.outdated.current',
  draft: 'kasl.policy.outdated.draft',
  covered: 'kasl.policy.outdated.covered',
  pendingStale: 'kasl.policy.outdated.pendingStale',
  scheduled: 'kasl.policy.outdated.scheduled',
  other: 'kasl.policy.outdated.other',
} as const;

/** 버전의 요약: 상태, 시행일, 승인 기록, 설정 요약의 비교 */
function Summary({ detail, t }: { detail: PolicyDocumentDetail; t: T }) {
  const locale = useLocale();
  const factsId = useId();
  const changed = detail.facts.filter((fact) => fact.changed);
  // 법 문구 개정 버전이 오르면 다시 만들도록 안내한다
  const wordingChanged = changed.some((fact) => fact.key.startsWith(WORDING_FACT));
  const { pending } = detail;
  const covered = outdatedCase(detail) === 'covered';
  const row = (label: string, value: string) => (
    <div className="flex flex-wrap gap-x-3">
      <dt className="font-medium">{label}</dt>
      <dd>{value}</dd>
    </div>
  );
  return (
    <>
      <dl className="mb-4 flex flex-col gap-1">
        {detail.effectiveFrom !== null &&
          row(
            t(
              detail.status === 'SCHEDULED'
                ? 'kasl.policy.summary.scheduledOn'
                : 'kasl.policy.column.effectiveFrom',
            ),
            formatDate(detail.effectiveFrom, locale),
          )}
        {detail.effectiveTo !== null &&
          row(t('kasl.policy.column.effectiveTo'), formatDate(detail.effectiveTo, locale))}
        {detail.approval !== null &&
          row(
            t('kasl.policy.column.approval'),
            t('kasl.policy.approval.detail', {
              name: detail.approval.name,
              title: detail.approval.title ?? '',
              date: dayText(detail.approval.approvedOn, locale),
              reference: detail.approval.reference ?? t('kasl.policy.none'),
            }),
          )}
        {row(t('kasl.policy.summary.updatedAt'), formatDateTime(detail.updatedAt, locale))}
      </dl>
      {detail.enforcement !== null && (
        <EnforcementRecord record={detail.enforcement} kind={detail.kind} />
      )}
      {detail.outdated && (
        <section aria-labelledby={factsId} className="mb-6">
          <Notice
            tone={covered ? 'info' : 'warning'}
            title={t(covered ? 'kasl.policy.outdated.coveredTitle' : 'kasl.policy.outdated.title')}
            {...(pending === null
              ? {}
              : {
                  actions: (
                    <TextLink to={policyDocumentPath(pending.id, detail.kind)}>
                      {t('kasl.policy.outdated.toPending', { version: pending.version })}
                    </TextLink>
                  ),
                })}
          >
            {t(OUTDATED_TEXT[outdatedCase(detail)], {
              count: changed.length,
              version: pending?.version ?? detail.version,
              date: pending?.effectiveFrom ? formatDate(pending.effectiveFrom, locale) : '',
              pendingCount: pending?.changedFacts ?? 0,
            })}
            {wordingChanged && !covered && (
              <span className="mt-1 block" data-kasl-policy-wording-changed="">
                {t('kasl.policy.outdated.wording')}
              </span>
            )}
          </Notice>
          <div className="mt-2">
            <table className="w-full table-fixed text-left wrap-anywhere">
              <caption id={factsId} className="mb-1 text-left font-medium">
                {t('kasl.policy.facts.caption')}
              </caption>
              <thead>
                <tr>
                  <th scope="col" className="border-line border-b p-2">
                    {t('kasl.policy.facts.key')}
                  </th>
                  <th scope="col" className="border-line border-b p-2">
                    {t('kasl.policy.facts.value')}
                  </th>
                  <th scope="col" className="border-line border-b p-2">
                    {t('kasl.policy.facts.currentValue')}
                  </th>
                </tr>
              </thead>
              <tbody>
                {changed.map((fact) => (
                  <tr key={fact.key}>
                    <th scope="row" className="border-line border-b p-2 font-normal">
                      {fact.label}
                    </th>
                    <td className="border-line border-b p-2">
                      {fact.valueLabel ?? t('kasl.policy.none')}
                    </td>
                    <td className="border-line border-b p-2">
                      {fact.currentValueLabel ?? t('kasl.policy.none')}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      )}
    </>
  );
}

const BACK_TO_LIST = {
  PRIVACY_POLICY: 'kasl.policy.backToList',
  CHILD_PRIVACY: 'kasl.policy.backToList',
  INTERNAL_PLAN: 'kasl.internalPlanDocuments.backToList',
  TERMS: 'kasl.terms.backToList',
} as const satisfies Record<PolicyKind, string>;

/**
 * 처리방침·아동용 안내·내부 관리계획·이용약관의 버전 하나 (`/policy-documents/:id`, 내부 관리계획은 `/internal-plan-documents/:id`,
 * 이용약관은 `/terms-documents/:id`, 최고관리자).
 *
 * - **초안**: 늘 편집기를 보인다. 처음 만든 버전은 빈 본문이고, 다음 버전은 시행 중인 버전의 본문을 복사한다. 편집기 위의
 *   [초안 작성 도우미]가 질문 화면을 열어 답으로 만든 초안을 넣고(편집기에 내용이 있으면 전체 바꾸기와 항목만 골라 넣기 가운데
 *   고른다), [미리 보기]가 저장한 본문을 공개 화면 모양으로 펼친다. 직전 버전의 처리자 이름이 본문에 남아 있으면
 *   [이름만 변경 도우미]를 보인다. 본문을 고쳐(이미지는 넣을 수 없다) 저장하거나 초안을 지우는 것까지만 한다. 시행에 관한 것은 문서 목록의
 *   [시행]으로 여는 화면(`PolicyEnforcePage`)에만 있고, 저장한 상태면 아직 공개되지 않았다는 것과 그 길을 알린다.
 *   작성할 자리(`[작성 필요: …]`)가 남아 있으면 시행할 수 없다. 편집기가 그 자리를 칠하고 남은 수를 세며, 시행 화면이 `?fillIn=N`으로
 *   그 자리를 바로 연다. 처리자 이름·보호책임자·열람 청구 접수 부서는 사이트 설정의 값이 초안에 들어가고, 비어 있으면 설정으로 가는 링크를 보인다.
 * - **시행 예정**: 본문을 보이고 예약을 취소할 수 있다(초안으로 돌아간다).
 * - **시행 중·이전 버전**: 본문, 승인 기록, 시행할 때 확인한 것을 보인다. 고칠 수 없다(바꾸려면 새 버전을 만든다).
 * - 시행·예약 취소·삭제는 재인증을 거친다(API 클라이언트가 패스키 확인 창을 띄운다).
 * - 잠금 값은 `lockVersion`이다(`version`은 버전 번호). 다른 관리자가 먼저 고쳤으면 저절로 덮어쓰지 않는다.
 */
export function PolicyDetailPage() {
  const t = useKaslAdminT();
  const reloadLatest = useReloadLatest();
  const api = useSiteApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const { id: param } = useParams();
  const id = Number(param);
  const valid = Number.isInteger(id) && id > 0;
  const focusAfterRender = useFocusAfterRender();
  /** 시행하거나 예약을 취소하면 화면이 바뀌어 누른 버튼이 사라진다. 바뀐 상태는 제목 바로 아래에 있다 */
  const focusTitle = () => {
    focusAfterRender(() => document.querySelector<HTMLElement>('main h1'));
  };
  const [busy, setBusy] = useState(false);
  const [cancelling, setCancelling] = useState(false);
  /** 최신 내용을 다시 불러올 때마다 올린다. 에디터를 새 본문으로 다시 만든다 */
  const [reloads, setReloads] = useState(0);
  // 시행 화면의 "먼저 채울 것"에서 온 자리. 한 번만 쓰고 주소에서 지운다: 탭에 자동 저장한 작성분은 주소마다 따로다
  const [query, setQuery] = useSearchParams();
  const [fillIn] = useState(() => {
    const value = query.get(FILL_IN_PARAM);
    return value !== null && /^\d{1,4}$/u.test(value) ? Number(value) : null;
  });
  const asked = query.has(FILL_IN_PARAM);
  useEffect(() => {
    if (asked) setQuery({}, { replace: true });
  }, [asked, setQuery]);
  const policy = useQuery({
    queryKey: editKey(id),
    queryFn: ({ signal }) => api.policy(id, signal),
    enabled: valid,
    ...EDIT_QUERY,
  });

  // 문서 제목에 종류와 버전 번호를 적는다. 화면이 읽은 값만 넘긴다: 감싸개가 같은 주소를 따로 조회하면
  // 창을 오갈 때 다시 불러와 편집 중인 본문이 바뀐다
  usePageTitle(
    policy.data === undefined
      ? null
      : t('kasl.policy.versionOf', {
          kind: t(POLICY_KIND_LABEL[policy.data.kind]),
          version: policy.data.version,
        }),
  );

  if (!valid) return <AdminNotFoundPage />;
  if (policy.isPending) return <LoadingState />;
  if (isLoadFailed(policy)) {
    return isApiError(policy.error, 'not-found') ? (
      <AdminNotFoundPage />
    ) : (
      <ErrorState onRetry={() => void policy.refetch()} />
    );
  }
  const detail = policy.data;
  const kindLabel = t(POLICY_KIND_LABEL[detail.kind]);
  const setDetail = (next: PolicyDocumentDetail) => {
    queryClient.setQueryData(editKey(id), next);
    // 항목마다의 "직접 고침"과 남은 자리가 달라졌을 수 있다
    void queryClient.invalidateQueries({ queryKey: apiKey(policySectionsUrl(id)) });
  };
  const reloadEditor = () => {
    reloadLatest(policy, () => {
      setReloads((count) => count + 1);
    });
  };

  const cancelSchedule = () => {
    if (busy) return;
    setBusy(true);
    api
      .cancelPolicySchedule(detail.id)
      .then(
        async (next) => {
          await queryClient.invalidateQueries({ queryKey: [POLICY_DOCUMENTS_URL] });
          void queryClient.invalidateQueries({ queryKey: [POLICY_KINDS_URL] });
          // 예약한 버전이 설정과 맞아 그쳤던 알림이 다시 나온다
          void queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] });
          notify(t('kasl.policy.cancel.done'));
          setCancelling(false);
          setDetail(next);
          focusTitle();
        },
        async (error: unknown) => {
          const reloaded = isConflict(error);
          if (reloaded) {
            await policy.refetch();
            setCancelling(false);
            focusTitle();
          }
          showFailure(error, { reloaded });
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <>
      <header className="mb-6 flex flex-col gap-2">
        <PageHeading className="text-2xl font-bold">
          {t('kasl.policy.versionOf', { kind: kindLabel, version: detail.version })}
        </PageHeading>
        <p className="flex flex-wrap items-center gap-2">
          <StatusBadge tone={POLICY_STATUS[detail.status].tone}>
            {t(POLICY_STATUS[detail.status].label)}
          </StatusBadge>
          {detail.majorChange && (
            <StatusBadge tone="warning">
              {t(policyMajorBadge(detail.kind, detail.termsAudience))}
            </StatusBadge>
          )}
          {detail.reconsentRequired && (
            <StatusBadge tone="warning">{t('kasl.policy.badge.reconsent')}</StatusBadge>
          )}
        </p>
        <p className="flex flex-wrap gap-x-4 gap-y-1">
          <TextLink to={policyListPath(detail.kind)}>{t(BACK_TO_LIST[detail.kind])}</TextLink>
          {detail.previousVersion !== null && (
            <TextLink to={policyComparisonPath(detail.id, detail.kind)}>
              {t('kasl.policy.compare.link', { version: detail.previousVersion })}
            </TextLink>
          )}
        </p>
      </header>
      <Summary detail={detail} t={t} />
      {detail.status === 'DRAFT' ? (
        <>
          {/* 저장해도 에디터는 그대로 둔다(초점과 커서를 잃지 않게). 다시 불러올 때만 새 본문으로 다시 만든다 */}
          <DraftEditor
            key={`edit-${reloads}`}
            detail={detail}
            onChanged={setDetail}
            onReload={reloadEditor}
            fillIn={fillIn}
          />
        </>
      ) : (
        <>
          {detail.status === 'SCHEDULED' && (
            <div className="mb-6 flex flex-col items-start gap-2">
              <Notice tone="info">{t('kasl.policy.scheduled.notice')}</Notice>
              <Button
                aria-disabled={busy ? true : undefined}
                onClick={() => {
                  if (!busy) setCancelling(true);
                }}
              >
                {t('kasl.policy.cancel.action')}
              </Button>
            </div>
          )}
          <section aria-labelledby="kasl-policy-body">
            <h2 id="kasl-policy-body" className="mb-3 text-xl font-bold">
              {t('kasl.policy.field.body')}
            </h2>
            <div className="border-line rounded-card border p-4">
              <BodyHtml html={detail.renderedHtml} className="max-w-prose" />
            </div>
          </section>
          {detail.status === 'CURRENT' && (
            <p className="mt-6 flex flex-wrap items-center gap-4">
              {/* 초안이나 시행 예정인 버전이 있으면 새 버전을 만들 수 없다 */}
              {detail.pending === null && (
                <LinkButton to={policyListPath(detail.kind)}>
                  {t('kasl.policy.toNewVersion')}
                </LinkButton>
              )}
              {policyPublicPath(detail.kind) !== null && (
                <TextLink
                  href={policyPublicPath(detail.kind) ?? ''}
                  newWindow
                  data-kasl-policy-public=""
                >
                  {t('kasl.policy.viewPublic')}
                </TextLink>
              )}
            </p>
          )}
        </>
      )}
      <ConfirmDialog
        open={cancelling}
        title={t('kasl.policy.cancel.action')}
        description={t('kasl.policy.cancel.body')}
        confirmLabel={t('kasl.policy.cancel.action')}
        cancelLabel={t('kasl.confirm.close')}
        busy={busy}
        onConfirm={cancelSchedule}
        onCancel={() => {
          if (!busy) setCancelling(false);
        }}
      />
    </>
  );
}
