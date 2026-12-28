import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type ReactNode, type RefObject, type SyntheticEvent, useRef, useState } from 'react';
import { useNavigate, useParams, useSearchParams } from 'react-router';
import { isApiError, isConflict, isReauthRequired } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { HelpParagraph } from '../../ui/form.tsx';
import { ConfirmDialog } from '../AdminDialog.tsx';
import { AdminForm, CheckboxField, RadioGroupField } from '../AdminForm.tsx';
import { useCan } from '../auth/AuthProvider.tsx';
import { describeAuthError } from '../auth/errors.ts';
import { Button, TextLink } from '../Button.tsx';
import { useLeaveGuard, useReloadLatest } from '../content/edit.tsx';
import { copyText } from '../copy-text.ts';
import { MailPreviewPanel } from '../mail/MailPreviewPanel.tsx';
import { TestSendButton } from '../mail/TestSendButton.tsx';
import { useMailPreview } from '../mail/use-mail-preview.ts';
import { describeManageError, reloadedResultsShown } from '../manage/actions.ts';
import { REAUTH_QUERY } from '../manage/manage-api.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice, useNotify } from '../Notice.tsx';
import {
  AdminTabs,
  BackLink,
  ErrorState,
  LoadingState,
  PageHeader,
  type ParentPage,
} from '../parts.tsx';
import { POPUP_ZONE_MENU, POPUP_ZONE_PATH } from '../popupzone/popup-zone-api.ts';
import { PRIVACY_SETTINGS_PATH, SITE_NAME_PATH } from '../site/site-api.ts';
import { languageName } from '../translation/TranslationPanel.tsx';
import { useLegalFacts } from './IncidentForm.tsx';
import { screenHeadings } from './IncidentNoticeDraftStatus.tsx';
import {
  IncidentNoticeQuestions,
  type QuestionErrors,
  type QuestionValues,
  answersOf,
  errorOrder,
  kindCode,
  kindOf,
  nextValues,
  questionValues,
  skippedCount,
} from './IncidentNoticeQuestions.tsx';
import {
  type DraftText,
  IncidentNoticeTextFields,
  type MissingItem,
  MissingItemsNotice,
  type TextEdits,
  blocksOf,
  storedText,
  useBlockLabel,
} from './IncidentNoticeTextFields.tsx';
import {
  INCIDENT_GROUPS,
  type IncidentGroup,
  type NoticeDraft,
  type NoticeDraftView,
  PRIVACY_INCIDENTS_PATH,
  type PrivacyIncident,
  SUBJECT_BLOCK,
  VARIANT_ALL,
  VARIANT_POSTING,
  currentNoticeDeadline,
  noticeDraftUrl,
  privacyIncidentPath,
  privacyIncidentUrl,
  usePrivacyIncidentsApi,
} from './incidents-api.ts';

const STEP_PARAM = 'step';
const TEXT_STEP = 'text';
const TAB_PARAM = 'tab';
const NEXT_PARAM = 'next';

/** 유출 대상마다 글이 다른 칸(서버의 `IncidentNoticeBlocks.PER_GROUP`). 다른 유출 대상의 통지문에 함께 저장하지 않는다 */
const PER_GROUP: readonly string[] = ['leakedItems', 'mitigation'];

const textKey = (variant: string, locale: string) => `${variant}/${locale}`;

/** 이메일 통지문의 대상 이름. 유출된 항목이 모두 같으면 한 벌(`ALL`)이다 */
const mailVariants = (draft: NoticeDraft): string[] =>
  [VARIANT_ALL, ...INCIDENT_GROUPS].filter((variant) => variant in draft.texts);

const activeLocales = (view: NoticeDraftView, draft: NoticeDraft): string[] =>
  view.locales
    .filter((item) => item.isDefault || draft.languages[item.tag] === 'WRITE')
    .map((item) => item.tag);

/** 저장한 글과 다른 칸만 남긴다. 다시 만들어 없어진 칸의 수정은 버린다 */
function pendingOf(text: DraftText | undefined, edits: TextEdits | undefined): TextEdits {
  if (text === undefined || edits === undefined) return {};
  const blocks = [SUBJECT_BLOCK, ...blocksOf(text)];
  return Object.fromEntries(
    Object.entries(edits).filter(
      ([block, value]) => blocks.includes(block) && value !== storedText(text, block),
    ),
  );
}

/** 저장하지 않은 글을 요청의 모양으로 */
function textBody(edits: TextEdits): { subject?: string; blocks?: Record<string, string> } {
  const { [SUBJECT_BLOCK]: subject, ...blocks } = edits;
  return {
    ...(subject === undefined ? {} : { subject }),
    ...(Object.keys(blocks).length === 0 ? {} : { blocks }),
  };
}

/**
 * 유출 통지문 작성 (`/privacy-incidents/:id/notice-draft`, 최고관리자 전용 + 재인증).
 * 1단계에서 사고 기록에 없는 것만 묻고, 2단계에서 서버가 만든 초안을 고치며 받는 사람이 볼 이메일을 그대로 본다.
 * 이 화면에서는 정보주체에게 메일이 나가지 않는다. 나가는 것은 로그인한 관리자 본인에게 보내는 테스트 발송뿐이다.
 */
export function IncidentNoticeDraftPage() {
  const t = useKaslAdminT();
  const api = usePrivacyIncidentsApi();
  const id = Number(useParams()['id']);
  const valid = Number.isSafeInteger(id) && id > 0;
  const facts = useLegalFacts();
  const incident = useQuery({
    queryKey: apiKey(privacyIncidentUrl(id)),
    queryFn: ({ signal }) => api.get(id, signal),
    enabled: valid,
    ...REAUTH_QUERY,
  });
  const view = useQuery({
    queryKey: apiKey(noticeDraftUrl(id)),
    queryFn: ({ signal }) => api.noticeDraft(id, signal),
    enabled: valid,
    // 다른 화면이 받아 둔 옛 통지문으로 칸을 채우지 않는다
    refetchOnMount: 'always',
    ...REAUTH_QUERY,
  });
  const list: ParentPage = { to: PRIVACY_INCIDENTS_PATH, label: t('kasl.privacyIncidents.title') };
  if (!valid || isApiError(incident.error, 'not-found')) {
    return (
      <>
        <PageHeader
          title={t('kasl.privacyIncidents.notFound.title')}
          description={t('kasl.privacyIncidents.notFound.body')}
        />
        <BackLink {...list} />
      </>
    );
  }
  const failed = isLoadFailed(incident) ? incident : isLoadFailed(view) ? view : null;
  if (failed !== null) {
    return (
      <>
        <PageHeader title={t('kasl.privacyIncidents.draft.page.title')} parent={list} />
        <ErrorState
          description={
            isReauthRequired(failed.error)
              ? t('kasl.manage.reauthNeeded')
              : describeAuthError(failed.error, t)
          }
          onRetry={() => void failed.refetch()}
        />
      </>
    );
  }
  if (
    incident.data === undefined ||
    view.data === undefined ||
    !view.isFetchedAfterMount ||
    facts === null
  ) {
    return <LoadingState />;
  }
  const header = (
    <PageHeader
      title={t('kasl.privacyIncidents.draft.page.title')}
      description={t('kasl.privacyIncidents.draft.page.description')}
      parent={{ to: privacyIncidentPath(id), label: incident.data.title }}
    />
  );
  if (incident.data.status === 'CLOSED') {
    return (
      <>
        {header}
        <Notice tone="info" title={t('kasl.privacyIncidents.channel.closed.title')}>
          {t('kasl.privacyIncidents.draft.closed')}
        </Notice>
      </>
    );
  }
  return (
    <>
      {header}
      <DraftEditor
        key={id}
        incident={incident.data}
        view={view.data}
        postingMinDays={facts.rules.postingMinDays}
        reload={(options) => view.refetch(options)}
      />
    </>
  );
}

function DraftEditor({
  incident,
  view,
  postingMinDays,
  reload,
}: {
  incident: PrivacyIncident;
  view: NoticeDraftView;
  postingMinDays: number;
  reload: (options: { throwOnError: true }) => Promise<unknown>;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = usePrivacyIncidentsApi();
  const notify = useNotify();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const reloadLatest = useReloadLatest();
  const focusAfterRender = useFocusAfterRender();
  const [params, setParams] = useSearchParams();
  const { draft, known } = view;
  // 이미 알린 통지문이거나 사고의 종류와 어긋난 통지문일 때만 새로 시작한다: 쓰던 통지문을 주소만으로 지우지 않는다
  const kindMismatch = view.problems.includes('kind');
  const starting =
    draft === null || (params.has(NEXT_PARAM) && (view.sentWithThisDraft > 0 || kindMismatch));
  // 새 통지문은 지금 통지문을 대신한다: 아직 이메일로 알리지 않은 유출 대상이 있으면 시작하기 전에 확인받는다
  const [replacing, setReplacing] = useState(false);
  const leftBehind =
    starting && draft !== null && !kindMismatch
      ? view.groupsWithoutMail.map((group) => t(`kasl.privacyIncidents.group.${group}`)).join(', ')
      : '';
  // 잘못 고른 종류를 바꿀 수 있어야 한다. 이미 알린 통지문의 종류는 바꾸지 않고 다음 통지문을 새로 시작한다
  const currentKind = draft === null ? '' : kindCode(draft.kind, draft.purpose);
  const choosing =
    starting ||
    (view.sentWithThisDraft === 0 &&
      known.kindChoices.some((choice) => kindCode(choice.kind, choice.purpose) === currentKind));
  const textStep = !starting && params.get(STEP_PARAM) === TEXT_STEP;

  const snapshot = (values: QuestionValues) =>
    JSON.stringify([values.kind, answersOf(values, known)]);
  const [values, setValues] = useState<QuestionValues>(() =>
    starting ? nextValues(draft, known) : questionValues(draft, known),
  );
  const [saved, setSaved] = useState(() => snapshot(values));
  const [wasStarting, setWasStarting] = useState(starting);
  if (wasStarting !== starting) {
    setWasStarting(starting);
    if (starting) {
      const next = nextValues(draft, known);
      setValues(next);
      setSaved(snapshot(next));
    }
  }
  const [edits, setEdits] = useState<Readonly<Record<string, TextEdits>>>({});
  const [errors, setErrors] = useState<QuestionErrors>({});
  const [failure, setFailure] = useState<string | null>(null);
  const [conflict, setConflict] = useState(false);
  const [busy, setBusy] = useState(false);
  const [elements] = useState(() => new Map<string, HTMLElement>());
  const refFor = (field: string) => (element: HTMLElement | null) => {
    if (element === null) elements.delete(field);
    else elements.set(field, element);
  };
  const stepRef = useRef<HTMLHeadingElement>(null);

  const answersDirty = snapshot(values) !== saved;
  const pending =
    draft === null
      ? []
      : [...mailVariants(draft), VARIANT_POSTING].flatMap((variant) =>
          activeLocales(view, draft).flatMap((tag) => {
            const changed = pendingOf(draft.texts[variant]?.[tag], edits[textKey(variant, tag)]);
            return Object.keys(changed).length === 0 ? [] : [{ variant, locale: tag, changed }];
          }),
        );
  const leave = useLeaveGuard(answersDirty || pending.length > 0);

  const show = (next: NoticeDraftView) => {
    queryClient.setQueryData(apiKey(noticeDraftUrl(incident.id)), next);
  };
  const go = (step: 'questions' | 'text') => {
    setParams(
      (current) => {
        const next = new URLSearchParams(current);
        next.delete(NEXT_PARAM);
        if (step === 'text') next.set(STEP_PARAM, TEXT_STEP);
        else {
          next.delete(STEP_PARAM);
          next.delete(TAB_PARAM);
        }
        return next;
      },
      { flushSync: true },
    );
    setErrors({});
    setFailure(null);
    focusAfterRender(stepRef);
  };
  /** 실패를 칸이나 화면 아래에 보인다. `order`는 화면에 있는 칸의 차례 */
  const fail = (error: unknown, order: readonly string[]) => {
    if (isConflict(error)) {
      setConflict(true);
      return;
    }
    if (isApiError(error, 'validation')) {
      const found: Record<string, string> = {};
      for (const fieldError of error.fieldErrors) {
        if (order.includes(fieldError.field)) found[fieldError.field] ??= fieldError.message;
      }
      const first = order.find((field) => found[field] !== undefined);
      if (first !== undefined) {
        setErrors(found);
        focusAfterRender(() => elements.get(first.replace(/^blocks\./, '')) ?? null);
        return;
      }
    }
    setFailure(describeManageError(error, t)?.message ?? null);
  };

  const saveAnswers = async () => {
    if (values.kind === '') return;
    let current = view;
    // 종류마다 항목이 다르므로 통지문을 새로 만든다
    const restarting = starting || values.kind !== currentKind;
    if (restarting) {
      current = await api.startNoticeDraft(incident.id, {
        ...kindOf(values.kind),
        ...(draft === null ? {} : { version: draft.version }),
      });
      show(current);
      setEdits({});
    }
    if (current.draft === null) return;
    // 유출 대상이 바뀌었으면 답이 같아도 다시 저장해야 통지문이 새 대상에 맞는다
    if (restarting || answersDirty || view.problems.includes('groups')) {
      const sent = snapshot(values);
      show(
        await api.saveNoticeAnswers(incident.id, {
          ...answersOf(values, known),
          version: current.draft.version,
        }),
      );
      setSaved(sent);
    }
  };

  const submitAnswers = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    setFailure(null);
    const found: Record<string, string> = {
      ...(values.incidentType === ''
        ? { 'answers.incidentType': t('kasl.privacyIncidents.draft.type.required') }
        : {}),
      ...(values.kind === '' ? { kind: t('kasl.privacyIncidents.error.noticeKind') } : {}),
    };
    setErrors(found);
    const first = errorOrder(known.groups).find((field) => found[field] !== undefined);
    if (first !== undefined) {
      focusAfterRender(() => elements.get(first) ?? null);
      return;
    }
    if (leftBehind === '') sendAnswers();
    else setReplacing(true);
  };
  const sendAnswers = () => {
    setBusy(true);
    saveAnswers()
      .then(
        () => {
          go('text');
        },
        (error: unknown) => {
          fail(error, errorOrder(known.groups));
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const alerts = (
    <>
      {conflict && (
        <div role="alert">
          <Notice
            tone="danger"
            title={t('kasl.privacyIncidents.draft.conflict')}
            actions={
              <Button
                size="sm"
                onClick={() => {
                  reloadLatest({ refetch: reload }, () => {
                    setConflict(false);
                  });
                }}
              >
                {t('kasl.privacyIncidents.draft.conflict.reload')}
              </Button>
            }
          >
            {t('kasl.privacyIncidents.draft.conflict.next')}
          </Notice>
        </div>
      )}
      {failure !== null && (
        <div role="alert">
          <Notice tone="danger">{failure}</Notice>
        </div>
      )}
    </>
  );
  const mismatch = kindMismatch && !starting && (
    <Notice
      tone="warning"
      actions={
        <Button
          size="sm"
          onClick={() => {
            setParams({ [NEXT_PARAM]: '1' }, { flushSync: true });
            focusAfterRender(stepRef);
          }}
        >
          {t('kasl.privacyIncidents.draft.problem.kind.action')}
        </Button>
      }
    >
      {t('kasl.privacyIncidents.draft.problem.kind')}
    </Notice>
  );

  if (!textStep) {
    return (
      <div className="flex flex-col gap-6" data-kasl-draft-step="questions">
        <h2 ref={stepRef} tabIndex={-1} className="text-xl font-bold">
          {t('kasl.privacyIncidents.draft.step.questions')}
        </h2>
        <p className="font-bold">
          {t('kasl.privacyIncidents.draft.deadline', {
            deadline: formatDateTime(currentNoticeDeadline(incident), locale),
          })}
        </p>
        {mismatch}
        {leftBehind !== '' && (
          <div data-kasl-draft-left-behind="">
            <Notice tone="warning">
              {t('kasl.privacyIncidents.draft.next.leftBehind', { groups: leftBehind })}
            </Notice>
          </div>
        )}
        <KnownFacts incident={incident} view={view} kind={values.kind} />
        <section aria-labelledby="kasl-draft-questions" className="flex flex-col gap-4">
          <h3 id="kasl-draft-questions" className="text-lg font-bold">
            {t('kasl.privacyIncidents.draft.questions.title')}
          </h3>
          <p>{t('kasl.privacyIncidents.draft.questions.count.help')}</p>
          <AdminForm onSubmit={submitAnswers}>
            <IncidentNoticeQuestions
              view={view}
              choosing={choosing}
              replacing={!starting && values.kind !== '' && values.kind !== currentKind}
              sensitiveOrUnique={incident.sensitiveOrUnique}
              values={values}
              errors={errors}
              refFor={refFor}
              onChange={(next, fields) => {
                setValues(next);
                setErrors((current) =>
                  Object.fromEntries(
                    Object.entries(current).filter(([field]) => !fields.includes(field)),
                  ),
                );
              }}
            />
            {alerts}
            <div>
              <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
                {t('kasl.privacyIncidents.draft.toText')}
              </Button>
            </div>
            <p role="status">{busy ? t('kasl.content.working') : ''}</p>
          </AdminForm>
        </section>
        <ConfirmDialog
          open={replacing}
          title={t('kasl.privacyIncidents.draft.next')}
          description={t('kasl.privacyIncidents.draft.next.leftBehind', { groups: leftBehind })}
          confirmLabel={t('kasl.privacyIncidents.draft.next.replace')}
          onCancel={() => {
            setReplacing(false);
          }}
          onConfirm={() => {
            setReplacing(false);
            sendAnswers();
          }}
        />
        {leave.dialog}
      </div>
    );
  }

  return (
    <TextStep
      incident={incident}
      view={view}
      draft={draft}
      postingMinDays={postingMinDays}
      skipped={skippedCount(values, known)}
      stepRef={stepRef}
      notices={
        <>
          {alerts}
          {mismatch}
        </>
      }
      leaveDialog={leave.dialog}
      edits={edits}
      pending={pending}
      errors={errors}
      busy={busy}
      elements={elements}
      refFor={refFor}
      focusAfterRender={focusAfterRender}
      onEdit={(key, block, value) => {
        setEdits((current) => ({ ...current, [key]: { ...current[key], [block]: value } }));
        const field = block === SUBJECT_BLOCK ? block : `blocks.${block}`;
        setErrors((current) =>
          Object.fromEntries(Object.entries(current).filter(([name]) => name !== field)),
        );
      }}
      onDrop={(key, block, value) => {
        // 저장하는 사이에 더 고친 글은 남긴다
        setEdits((current) => ({
          ...current,
          [key]: Object.fromEntries(
            Object.entries(current[key] ?? {}).filter(
              ([name, now]) => name !== block || now !== value,
            ),
          ),
        }));
      }}
      onLeaveTab={() => {
        setErrors({});
      }}
      onBack={() => {
        go('questions');
      }}
      run={(work, done) => {
        if (busy) return;
        setBusy(true);
        setFailure(null);
        setErrors({});
        work(show)
          .then(done, (error: unknown) => {
            fail(error, [
              SUBJECT_BLOCK,
              ...Object.values(draft.texts)
                .flatMap((byLocale) => Object.values(byLocale))
                .flatMap(blocksOf)
                .map((block) => `blocks.${block}`),
            ]);
          })
          .finally(() => {
            setBusy(false);
          });
      }}
      onDone={(back) => {
        notify(t('kasl.privacyIncidents.draft.saved'), { keepOnNavigate: back });
        if (back) {
          leave.allowNext();
          void navigate(privacyIncidentPath(incident.id));
        }
      }}
    />
  );
}

/** 묻지 않고 보이기만 하는 사실. 사실과 다르면 그것을 고치는 화면으로 간다 */
function KnownFacts({
  incident,
  view,
  kind,
}: {
  incident: PrivacyIncident;
  view: NoticeDraftView;
  kind: QuestionValues['kind'];
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const { known } = view;
  const none = t('kasl.privacyIncidents.draft.known.none');
  const { officer } = known;
  const contact = [officer.department, officer.officerName, officer.phone, officer.email]
    .filter((part) => part !== null && part !== '')
    .join(', ');
  const notSaved = [
    ...(officer.department === null && !officer.noDepartment
      ? [t('kasl.privacyIncidents.draft.q4.department')]
      : []),
    ...(officer.phone === null ? [t('kasl.privacyIncidents.draft.q4.phone')] : []),
    ...(officer.email === null ? [t('kasl.privacyIncidents.draft.q4.email')] : []),
  ];
  const reported = (value: boolean) =>
    t(
      value
        ? 'kasl.privacyIncidents.draft.known.reported'
        : 'kasl.privacyIncidents.draft.known.notReported',
    );
  return (
    <section
      aria-labelledby="kasl-draft-known"
      className="border-line rounded-card flex flex-col gap-4 border p-4"
      data-kasl-draft-known=""
    >
      <h3 id="kasl-draft-known" className="text-lg font-bold">
        {t('kasl.privacyIncidents.draft.known.title')}
      </h3>
      <p>{t('kasl.privacyIncidents.draft.known.help')}</p>
      <Facts
        to={privacyIncidentPath(incident.id)}
        link={t('kasl.privacyIncidents.draft.known.link.incident')}
        rows={[
          ...(kind === ''
            ? []
            : ([
                [
                  t('kasl.privacyIncidents.draft.known.kind'),
                  known.previousNotice === null && (kind === 'BREACH' || kind === 'POSSIBILITY')
                    ? t('kasl.privacyIncidents.draft.known.kind.from', {
                        kind: t(`kasl.privacyIncidents.kind.${incident.kind}`),
                        notice: t(`kasl.privacyIncidents.draft.kind.${kind}`),
                      })
                    : t(`kasl.privacyIncidents.draft.kind.${kind}`),
                ],
              ] satisfies [string, string][])),
          [t('kasl.privacyIncidents.field.knownAt'), formatDateTime(known.knownAt, locale)],
          ...(known.breachConfirmedAt === null
            ? []
            : ([
                [
                  t('kasl.privacyIncidents.field.breachConfirmedAt'),
                  formatDateTime(known.breachConfirmedAt, locale),
                ],
              ] satisfies [string, string][])),
          [
            t('kasl.privacyIncidents.field.affectedGroups'),
            known.groups.map((group) => t(`kasl.privacyIncidents.group.${group}`)).join(', '),
          ],
          [
            t('kasl.privacyIncidents.draft.known.report'),
            `${reported(known.reported)}. ${t('kasl.privacyIncidents.draft.known.report.note')}`,
          ],
          ...(incident.externalIntrusion === 'NO'
            ? []
            : ([
                [
                  t('kasl.privacyIncidents.field.intrusionReportStatus'),
                  reported(known.intrusionReported),
                ],
              ] satisfies [string, string][])),
          ...(known.previousNotice === null
            ? []
            : ([
                [
                  t('kasl.privacyIncidents.draft.known.previous'),
                  t('kasl.privacyIncidents.draft.known.previous.value', {
                    kind: t(`kasl.privacyIncidents.noticeKind.${known.previousNotice.kind}`),
                    at: formatDateTime(known.previousNotice.sentAt, locale),
                  }),
                ],
              ] satisfies [string, string][])),
        ]}
      />
      <Facts
        to={SITE_NAME_PATH}
        link={t('kasl.privacyIncidents.draft.known.link.organization')}
        rows={[
          [t('kasl.privacyIncidents.draft.known.processor'), known.processorName ?? none],
          [t('kasl.privacyIncidents.draft.known.site'), known.siteName],
        ]}
      />
      <Facts
        to={PRIVACY_SETTINGS_PATH}
        link={t('kasl.privacyIncidents.draft.known.link.contact')}
        rows={[
          [
            t('kasl.privacyIncidents.draft.known.contact'),
            contact === ''
              ? t('kasl.privacyIncidents.draft.known.contact.none')
              : [
                  `${contact} (${t('kasl.privacyIncidents.draft.known.contact.from')})`,
                  ...(known.contactKnown
                    ? []
                    : [
                        t('kasl.privacyIncidents.draft.known.contact.missing', {
                          items: notSaved.join(', '),
                        }),
                      ]),
                ].join('. '),
          ],
        ]}
      />
    </section>
  );
}

function Facts({
  rows,
  to,
  link,
}: {
  rows: readonly [label: string, value: string][];
  to: string;
  link: string;
}) {
  return (
    <div className="flex flex-col gap-2">
      <dl className="flex flex-col gap-2">
        {rows.map(([label, value]) => (
          <div key={label} className="flex flex-wrap gap-x-4">
            <dt className="text-text-muted w-48 shrink-0">{label}</dt>
            <dd className="min-w-0 flex-1 basis-56 wrap-anywhere">{value}</dd>
          </div>
        ))}
      </dl>
      <p>
        <TextLink to={to}>{link}</TextLink>
      </p>
    </div>
  );
}

interface Pending {
  variant: string;
  locale: string;
  changed: TextEdits;
}

type Show = (view: NoticeDraftView) => void;

interface TextStepProps {
  incident: PrivacyIncident;
  view: NoticeDraftView;
  draft: NoticeDraft;
  postingMinDays: number;
  skipped: number;
  stepRef: RefObject<HTMLHeadingElement | null>;
  notices: ReactNode;
  leaveDialog: ReactNode;
  edits: Readonly<Record<string, TextEdits>>;
  pending: readonly Pending[];
  errors: QuestionErrors;
  busy: boolean;
  elements: ReadonlyMap<string, HTMLElement>;
  refFor: (field: string) => (element: HTMLElement | null) => void;
  focusAfterRender: ReturnType<typeof useFocusAfterRender>;
  onEdit: (key: string, block: string, value: string) => void;
  onDrop: (key: string, block: string, value: string | undefined) => void;
  onLeaveTab: () => void;
  onBack: () => void;
  /** 서버의 통지문을 고치는 일. 응답을 받을 때마다 `show`로 화면에 넣는다 */
  run: (work: (show: Show) => Promise<void>, done: () => void) => void;
  onDone: (back: boolean) => void;
}

function TextStep({
  incident,
  view,
  draft,
  postingMinDays,
  skipped,
  stepRef,
  notices,
  leaveDialog,
  edits,
  pending,
  errors,
  busy,
  elements,
  refFor,
  focusAfterRender,
  onEdit,
  onDrop,
  onLeaveTab,
  onBack,
  run,
  onDone,
}: TextStepProps) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = usePrivacyIncidentsApi();
  const [params, setParams] = useSearchParams();
  const [chosenLocale, setChosenLocale] = useState<string | null>(null);
  const [shared, setShared] = useState(true);
  const variants = mailVariants(draft);
  const tabs = [...variants, VARIANT_POSTING];
  const requested = params.get(TAB_PARAM);
  const variant = tabs.find((tab) => tab === requested) ?? tabs[0] ?? VARIANT_POSTING;
  const posting = variant === VARIANT_POSTING;
  const tags = activeLocales(view, draft);
  const defaultTag = view.locales.find((item) => item.isDefault)?.tag ?? tags[0] ?? 'ko';
  const tag = tags.find((item) => item === chosenLocale) ?? defaultTag;
  const text = draft.texts[variant]?.[tag];
  const key = textKey(variant, tag);
  const changed = pendingOf(text, edits[key]);
  const unsaved = Object.keys(changed).length > 0;
  const headings = view.headings[tag] ?? {};
  // 빠진 항목의 이름은 화면의 언어로 적는다: 칸의 제목은 그 통지문의 언어다
  const label = useBlockLabel(screenHeadings(view, locale), posting);
  const kind = kindCode(draft.kind, draft.purpose);
  const several = variants.length > 1;
  // 게시문은 누가 읽는지 가릴 수 없다: 유출된 사람이 있는 사고에 "유출되지 않았다"고 게시하지 않는다(서버도 만들지 않는다)
  const postable =
    draft.kind !== 'NOT_LEAKED' ||
    (incident.kind !== 'BREACH' && incident.notices.every((notice) => notice.kind !== 'BREACH'));

  const tabLabel = (tab: string) =>
    tab === VARIANT_POSTING
      ? t('kasl.privacyIncidents.draft.variant.posting')
      : tab === VARIANT_ALL
        ? t('kasl.privacyIncidents.draft.variant.mail')
        : t('kasl.privacyIncidents.draft.variant.group', {
            group: t(`kasl.privacyIncidents.group.${tab as IncidentGroup}`),
          });
  const open = (tab: string) => {
    onLeaveTab();
    setParams(
      (current) => {
        const next = new URLSearchParams(current);
        next.set(TAB_PARAM, tab);
        return next;
      },
      { replace: true, flushSync: true },
    );
  };
  const here = (found: NoticeDraftView['missing']) =>
    found.find((item) => item.variant === variant && item.locale === tag)?.blocks ?? [];

  const missing: MissingItem[] = view.missing.flatMap((found) =>
    found.blocks.map((block) => {
      const name = label(block);
      const where = [
        ...(tabs.length > 1 && found.variant !== variant ? [tabLabel(found.variant)] : []),
        ...(tags.length > 1
          ? [
              t('kasl.privacyIncidents.draft.missing.language', {
                language: languageName(found.locale, locale),
              }),
            ]
          : []),
      ];
      const entered = pending.find(
        (item) => item.variant === found.variant && item.locale === found.locale,
      )?.changed[block];
      return {
        id: `${textKey(found.variant, found.locale)}/${block}`,
        label:
          where.length === 0
            ? name
            : t('kasl.privacyIncidents.draft.missing.where', {
                item: name,
                where: where.join(', '),
              }),

        filled: entered !== undefined && entered.trim() !== '',
        onGo: () => {
          setChosenLocale(found.locale);
          if (found.variant !== variant) open(found.variant);
          focusAfterRender(() => elements.get(block) ?? null);
        },
      };
    }),
  );

  const save = async (show: Show) => {
    let { version } = draft;
    for (const item of pending) {
      const elsewhere = pending
        .filter((other) => other.locale === item.locale && other.variant !== item.variant)
        .flatMap((other) => Object.keys(other.changed));
      // 다른 유출 대상의 통지문에서 따로 고친 칸은 덮지 않는다
      const also =
        shared && several && item.variant !== VARIANT_POSTING
          ? Object.keys(item.changed).filter(
              (block) => !PER_GROUP.includes(block) && !elsewhere.includes(block),
            )
          : [];
      let next: NoticeDraftView;
      try {
        next = await api.saveNoticeTexts(incident.id, {
          variant: item.variant,
          locale: item.locale,
          ...textBody(item.changed),
          alsoOtherGroups: also,
          version,
        });
      } catch (error) {
        // 오류가 난 통지문을 열어 그 칸을 보인다
        setChosenLocale(item.locale);
        if (item.variant !== variant) open(item.variant);
        throw error;
      }
      show(next);
      // 저장한 글이 화면에 온 뒤에 수정을 비운다: 먼저 비우면 고치기 전의 글이 잠깐 보인다
      await reloadedResultsShown();
      for (const [block, value] of Object.entries(item.changed)) {
        onDrop(textKey(item.variant, item.locale), block, value);
      }
      version = next.draft?.version ?? version;
    }
  };
  const submit = (back: boolean) => {
    run(save, () => {
      onDone(back);
    });
  };

  const unchosen = view.locales.filter((item) => !item.isDefault && !(item.tag in draft.languages));
  const editor =
    text === undefined ? null : (
      <>
        <IncidentNoticeTextFields
          key={key}
          kind={kind}
          posting={posting}
          text={text}
          headings={headings}
          siteName={view.known.siteName}
          lang={tag}
          language={languageName(tag, locale)}
          defaultLanguage={languageName(defaultTag, locale)}
          edits={changed}
          errors={errors}
          contactWarnings={here(view.contactWarnings)}
          outdated={here(view.outdated)}
          busy={busy}
          refFor={refFor}
          elementOf={(block) => elements.get(block) ?? null}
          focusAfterRender={focusAfterRender}
          onEdit={(block, value) => {
            onEdit(key, block, value);
          }}
          onRegenerate={(block) => {
            run(
              async (show) => {
                show(
                  await api.regenerateNoticeText(incident.id, {
                    variant,
                    locale: tag,
                    block,
                    version: draft.version,
                  }),
                );
                await reloadedResultsShown();
                onDrop(key, block, edits[key]?.[block]);
              },
              () => undefined,
            );
          }}
        />
        {several && !posting && (
          <CheckboxField
            label={t('kasl.privacyIncidents.draft.text.alsoOtherGroups')}
            help={t('kasl.privacyIncidents.draft.text.alsoOtherGroups.help')}
            value={shared}
            onChange={setShared}
          />
        )}
      </>
    );

  return (
    <div className="flex flex-col gap-6" data-kasl-draft-step="text">
      <h2 ref={stepRef} tabIndex={-1} className="text-xl font-bold">
        {t('kasl.privacyIncidents.draft.step.text')}
      </h2>
      {notices}
      {skipped > 0 && (
        <Notice tone="info">
          {t('kasl.privacyIncidents.draft.answers.skipped', { count: skipped })}
        </Notice>
      )}
      {view.sentWithThisDraft > 0 && (
        <Notice tone="info">
          {t('kasl.privacyIncidents.draft.text.sent', { count: view.sentWithThisDraft })}
        </Notice>
      )}
      {view.problems.includes('type') && (
        <Notice tone="warning">{t('kasl.privacyIncidents.draft.problem.type')}</Notice>
      )}
      {view.problems.includes('groups') && (
        <Notice tone="warning">{t('kasl.privacyIncidents.draft.problem.groups')}</Notice>
      )}
      {view.problems.includes('sensitive') && (
        <Notice tone="warning">{t('kasl.privacyIncidents.draft.q1.sensitiveMismatch')}</Notice>
      )}
      {view.problems.includes('language') &&
        unchosen.map((item) => (
          <Notice key={item.tag} tone="warning">
            {t('kasl.privacyIncidents.draft.problem.language', {
              language: languageName(item.tag, locale),
            })}
          </Notice>
        ))}
      <MissingItemsNotice kind={kind} items={missing} />
      {several && <p>{t('kasl.privacyIncidents.draft.variant.help')}</p>}
      <AdminForm
        wide
        onSubmit={(event) => {
          event.preventDefault();
          submit(false);
        }}
      >
        <AdminTabs
          label={t('kasl.privacyIncidents.draft.text.variants')}
          value={variant}
          onChange={open}
          items={tabs.map((tab) => ({
            id: tab,
            label: tabLabel(tab),
            panel:
              tab !== variant ? null : (
                <div className="flex max-w-3xl flex-col gap-6" data-kasl-draft-variant={tab}>
                  <p>
                    {t('kasl.privacyIncidents.draft.text.block.help')}{' '}
                    {t('kasl.privacyIncidents.draft.text.fixed')}
                  </p>
                  {tags.length > 1 && (
                    <RadioGroupField
                      label={t('kasl.privacyIncidents.draft.text.language')}
                      name="noticeTextLanguage"
                      inline
                      value={tag}
                      onChange={(value) => {
                        onLeaveTab();
                        setChosenLocale(value);
                      }}
                      options={tags.map((item) => ({
                        value: item,
                        label: languageName(item, locale),
                      }))}
                    />
                  )}
                  {posting && !postable && (
                    <Notice tone="warning">
                      {t('kasl.privacyIncidents.draft.posting.notLeaked')}
                    </Notice>
                  )}
                  {posting && postable && (
                    <PostingBuild
                      exists={text !== undefined}
                      stale={view.postingStale}
                      edited={unsaved || (text?.edited.length ?? 0) > 0}
                      blocked={pending.length > 0}
                      busy={busy}
                      onBuild={() => {
                        run(
                          async (show) => {
                            show(await api.buildNoticePosting(incident.id, draft.version));
                          },
                          () => {
                            focusAfterRender(() => elements.get(SUBJECT_BLOCK) ?? null);
                          },
                        );
                      }}
                    />
                  )}
                  {(!posting || postable) && editor}
                  {text !== undefined && (!posting || postable) && (
                    <DraftPreview
                      incidentId={incident.id}
                      variant={variant}
                      locale={tag}
                      severalLocales={tags.length > 1}
                      version={draft.version}
                      changed={changed}
                      postingMinDays={postingMinDays}
                    />
                  )}
                </div>
              ),
          }))}
        />
        <div className="flex flex-wrap gap-2">
          <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
            {t('kasl.privacyIncidents.draft.save')}
          </Button>
          <Button
            aria-disabled={busy ? true : undefined}
            onClick={() => {
              submit(true);
            }}
          >
            {t('kasl.privacyIncidents.draft.saveAndBack')}
          </Button>
          <Button onClick={onBack}>{t('kasl.privacyIncidents.draft.toQuestions')}</Button>
        </div>
        <p role="status">{busy ? t('kasl.content.working') : ''}</p>
      </AdminForm>
      {leaveDialog}
    </div>
  );
}

/** 게시문을 만들거나 다시 만드는 버튼. 저장하지 않은 글이 있으면 먼저 저장한다: 게시문은 저장한 이메일 통지문에서 만든다 */
function PostingBuild({
  exists,
  stale,
  edited,
  blocked,
  busy,
  onBuild,
}: {
  exists: boolean;
  stale: boolean;
  edited: boolean;
  blocked: boolean;
  busy: boolean;
  onBuild: () => void;
}) {
  const t = useKaslAdminT();
  const [asking, setAsking] = useState(false);
  if (exists && !stale) return null;
  const action = t(
    exists
      ? 'kasl.privacyIncidents.draft.posting.rebuild'
      : 'kasl.privacyIncidents.draft.posting.build',
  );
  return (
    <>
      <Notice
        tone={exists ? 'warning' : 'info'}
        actions={
          <div className="flex flex-col items-start gap-2">
            <Button
              size="sm"
              aria-disabled={blocked || busy ? true : undefined}
              {...(blocked ? { 'aria-describedby': 'kasl-draft-posting-blocked' } : {})}
              onClick={() => {
                if (blocked || busy) return;
                if (exists && edited) setAsking(true);
                else onBuild();
              }}
            >
              {action}
            </Button>
            {blocked && (
              <p id="kasl-draft-posting-blocked">
                {t('kasl.privacyIncidents.draft.posting.build.unsaved')}
              </p>
            )}
          </div>
        }
      >
        {t(
          exists
            ? 'kasl.privacyIncidents.draft.posting.stale'
            : 'kasl.privacyIncidents.draft.posting.none',
        )}
      </Notice>
      <ConfirmDialog
        open={asking}
        title={action}
        description={t('kasl.privacyIncidents.draft.posting.rebuild.confirm')}
        confirmLabel={action}
        onCancel={() => {
          setAsking(false);
        }}
        onConfirm={() => {
          setAsking(false);
          onBuild();
        }}
      />
    </>
  );
}

/**
 * 지금 칸에 있는 글로 서버가 만든 이메일(또는 게시문). 칸을 고치면 앞의 미리보기를 곧바로 지우고, 입력을 멈춘 뒤 새로 받는다.
 * 늦게 온 앞의 응답은 버린다
 */
function DraftPreview({
  incidentId,
  variant,
  locale,
  severalLocales,
  version,
  changed,
  postingMinDays,
}: {
  incidentId: number;
  variant: string;
  locale: string;
  severalLocales: boolean;
  version: number;
  changed: TextEdits;
  postingMinDays: number;
}) {
  const t = useKaslAdminT();
  const uiLocale = useLocale();
  const api = usePrivacyIncidentsApi();
  const canPost = useCan(`${POPUP_ZONE_MENU}:VIEW`);
  const [copied, setCopied] = useState<boolean | null>(null);
  const posting = variant === VARIANT_POSTING;
  const unsaved = Object.keys(changed).length > 0;
  // 저장하지 않은 수정이 없으면 기다리지 않고 받는다. 버전은 다른 곳에서 저장한 글로 바뀐 것을 알아본다
  const { result, failed, retry } = useMailPreview(
    JSON.stringify([version, { variant, locale, ...textBody(changed) }]),
    (request, signal) =>
      api.previewNoticeText(
        incidentId,
        (JSON.parse(request) as [number, Parameters<typeof api.previewNoticeText>[1]])[1],
        signal,
      ),
    { immediate: !unsaved },
  );
  const preview = result?.preview ?? null;
  const language = languageName(locale, uiLocale);
  return (
    <MailPreviewPanel
      preview={preview}
      failed={failed}
      onRetry={retry}
      lang={locale}
      {...(posting
        ? { title: t('kasl.privacyIncidents.draft.text.posting.title'), help: null }
        : severalLocales
          ? { title: t('kasl.mailPreview.title.language', { language }) }
          : {})}
    >
      {unsaved && <p>{t('kasl.privacyIncidents.draft.text.preview.unsaved')}</p>}
      {posting ? (
        <div className="flex flex-col items-start gap-2">
          <p>{t('kasl.privacyIncidents.draft.posting.where', { days: postingMinDays })}</p>
          <div className="flex flex-wrap items-center gap-4">
            <Button
              aria-disabled={unsaved || preview === null ? true : undefined}
              {...(unsaved ? { 'aria-describedby': 'kasl-draft-copy-blocked' } : {})}
              onClick={() => {
                if (unsaved || preview === null) return;
                setCopied(null);
                void copyText(`${preview.subject}\n\n${preview.text}`).then(setCopied);
              }}
            >
              {t('kasl.privacyIncidents.draft.posting.copy')}
            </Button>
            {canPost && (
              <TextLink to={POPUP_ZONE_PATH}>
                {t('kasl.privacyIncidents.draft.posting.popupZone')}
              </TextLink>
            )}
          </div>
          {unsaved && (
            <p id="kasl-draft-copy-blocked">{t('kasl.privacyIncidents.draft.posting.unsaved')}</p>
          )}
          <p role="status">
            {copied === null
              ? ''
              : t(
                  copied
                    ? 'kasl.privacyIncidents.draft.posting.copied'
                    : 'kasl.privacyIncidents.draft.posting.copyFailed',
                )}
          </p>
        </div>
      ) : (
        <>
          <TestSendButton
            key={`${variant}/${locale}`}
            unsaved={unsaved}
            {...(severalLocales ? { label: t('kasl.mailTest.action.language', { language }) } : {})}
            send={() => api.testSendNotice(incidentId, { variant, locale, version })}
          />
          <HelpParagraph subject={t('kasl.privacyIncidents.draft.text.mail.title')}>
            {t('kasl.privacyIncidents.draft.text.mail.help')}
          </HelpParagraph>
        </>
      )}
    </MailPreviewPanel>
  );
}
