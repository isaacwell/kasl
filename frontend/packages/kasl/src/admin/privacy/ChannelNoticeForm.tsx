import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type ReactNode, type SyntheticEvent, useEffect, useRef, useState } from 'react';
import { useNavigate, useParams } from 'react-router';
import {
  type FieldError,
  hasProblemCode,
  isApiError,
  isConflict,
  isReauthRequired,
} from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { formatDateTime, formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { AdminForm, CheckboxField, useFormGuard } from '../AdminForm.tsx';
import { describeAuthError } from '../auth/errors.ts';
import { Button, LinkButton } from '../Button.tsx';
import { MailPreviewPanel } from '../mail/MailPreviewPanel.tsx';
import { SendConfirmDialog } from '../mail/SendConfirmDialog.tsx';
import { TestSendButton } from '../mail/TestSendButton.tsx';
import { describeManageError, reloadedResultsShown } from '../manage/actions.ts';
import { REAUTH_QUERY } from '../manage/manage-api.ts';
import { Notice, useNotify } from '../Notice.tsx';
import { BackLink, ErrorState, LoadingState, PageHeader, type ParentPage } from '../parts.tsx';
import { languageName } from '../translation/TranslationPanel.tsx';
import { BlockedNotice, DraftStatusLine, useProblemTexts } from './IncidentNoticeDraftStatus.tsx';
import { kindCode } from './IncidentNoticeQuestions.tsx';
import { useBlockLabel } from './IncidentNoticeTextFields.tsx';
import {
  type ChannelNoticePreview,
  type IncidentGroup,
  PRIVACY_INCIDENTS_PATH,
  PRIVACY_INCIDENTS_URL,
  type PrivacyIncident,
  VARIANT_ALL,
  currentNoticeDeadline,
  noticeDraftPath,
  noticeDraftUrl,
  privacyIncidentPath,
  privacyIncidentUrl,
  usePrivacyIncidentsApi,
} from './incidents-api.ts';

/** 메일 경로가 보내는 요청 */
export interface ChannelNoticeRequest<Target> {
  target: Target;
  /** 확인 대화상자에 보인 통지문의 버전과 이메일의 해시. 보내는 글이 그것과 다르면 서버가 409로 막는다 */
  draftVersion: number;
  previewHash: string;
  /** 확인 대화상자에 보인 언어마다의 받는 사람 수. 보내는 수가 그것과 다르면 서버가 409로 막는다 */
  expectedCounts: ChannelNoticePreview['byLocale'];
  /** 화면이 읽은 사고의 버전. 그사이 다른 통지나 수정이 있었으면 서버가 409로 막아 같은 통지가 두 번 나가지 않는다 */
  version: number;
}

/** 경로의 미리보기에 함께 오는 것: 이 경로로 실제로 나갈 이메일(통지문이 없으면 null) */
export interface WithNotice {
  notice: ChannelNoticePreview | null;
}

export interface ChannelNoticeFormProps<Target extends object, Preview extends WithNotice> {
  /** 이 경로가 닿는 유출 대상 */
  group: IncidentGroup;
  /** 화면 제목(경로의 이름) */
  heading: string;
  description: string;
  /** 대상을 고르는 칸. 미리 보기 버튼 위에 놓인다 */
  targetFields: ReactNode;
  /** 대상 칸의 값을 글로 적은 것. 바뀌면 앞서 본 미리 보기를 지운다 */
  targetKey: string;
  /** 대상 칸을 확인해 요청으로 만든다. 틀렸으면 그 칸에 오류를 보이고, `focus`면 첫 오류 칸으로 초점을 옮긴 뒤 null */
  readTarget: (focus: boolean) => Target | null;
  /**
   * 서버가 대상에 단 오류(`target`, `target.forms` 등)를 대상 칸에 보인다. `focus`면 첫 오류 칸으로 초점을 옮긴다.
   * 하나도 맡지 않았으면 false
   */
  showTargetErrors: (errors: readonly FieldError[], focus: boolean) => boolean;
  preview: (incidentId: number, target: Target) => Promise<Preview>;
  /** **되돌릴 수 없다**: 메일이 나가고 통지 하나가 사고에 더해진다 */
  send: (incidentId: number, request: ChannelNoticeRequest<Target>) => Promise<PrivacyIncident>;
  /** 미리 보기에서 메일을 보낼 수 */
  mailCount: (preview: Preview) => number;
  /** 미리 보기의 내용(대상 수, 연락처 모름 수, 홈페이지 게시 안내) */
  renderPreview: (preview: Preview) => ReactNode;
  /** 보낼 사람이 없을 때 대상 칸에 보일 글 */
  noRecipients: string;
  /** 확인 대화상자의 본문 ("{대상} {n명}에게 {통지 종류}의 이메일을 전송합니다") */
  confirmBody: (kindLabel: string, people: string) => string;
}

interface Shown<Target, Preview> {
  key: string;
  target: Target;
  preview: Preview;
}

/**
 * 메일 통지 경로 하나의 보내기 화면 (`/privacy-incidents/:id/<경로>`, 최고관리자 전용 + 재인증).
 * 폼 제출자(코어), 회원(회원 모듈), 비회원 댓글 작성자(댓글 모듈)의 화면이 대상 칸과 미리 보기만 달리해 이 틀을 쓴다.
 *
 * **보낸 메일은 되돌릴 수 없다.** 그래서 [통지 보내기]는 바로 보내지 않는다: 받는 사람 수와 이메일을 서버에 다시 물어
 * 확인 대화상자에 "몇 명에게 무엇이 나가는지"(제목과 본문 전체)를 보이고, 확인 칸을 체크해야 보낸다. 처음 초점은 [취소]다.
 * 글은 이 화면에서 고치지 않는다: 사고의 통지문을 읽기 전용으로 보이고, 보낼 때 본 글과 다르면 서버가 막는다.
 * 보내면 사고 상세로 돌아간다(통지 목록에 한 줄이 더해진다).
 */
export function ChannelNoticeForm<Target extends object, Preview extends WithNotice>({
  group,
  heading,
  description,
  targetFields,
  targetKey: ownTargetKey,
  readTarget: readOwnTarget,
  showTargetErrors,
  preview: previewOf,
  send: sendTo,
  mailCount,
  renderPreview,
  noRecipients,
  confirmBody,
}: ChannelNoticeFormProps<Target, Preview>) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = usePrivacyIncidentsApi();
  const notify = useNotify();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const id = Number(useParams()['id']);
  const valid = Number.isSafeInteger(id) && id > 0;
  const incident = useQuery({
    queryKey: apiKey(privacyIncidentUrl(id)),
    queryFn: ({ signal }) => api.get(id, signal),
    enabled: valid,
    ...REAUTH_QUERY,
  });
  const draftView = useQuery({
    queryKey: apiKey(noticeDraftUrl(id)),
    queryFn: ({ signal }) => api.noticeDraft(id, signal),
    enabled: valid,
    ...REAUTH_QUERY,
    // 다른 탭에서 통지문을 고치고 돌아올 수 있다: 늘 새로 받는다
    refetchOnMount: 'always',
    refetchOnWindowFocus: 'always',
  });
  const problemTexts = useProblemTexts();
  const plainLabel = useBlockLabel({}, false);
  // 이 경로의 이메일로 보낸 앞선 통지가 있으면, 이어지는 통지는 기본으로 그 통지의 대상이었던 사람에게만 보낸다
  const narrowable = draftView.data?.previousGroups.includes(group) ?? false;
  const [previousOnly, setPreviousOnly] = useState(true);
  const targetKey = JSON.stringify([ownTargetKey, narrowable && previousOnly]);
  const readTarget = (focus: boolean): Target | null => {
    const target = readOwnTarget(focus);
    return target === null || !narrowable
      ? target
      : { ...target, previousNoticeOnly: previousOnly };
  };
  const [shown, setShown] = useState<Shown<Target, Preview> | null>(null);
  const [confirming, setConfirming] = useState<{
    request: ChannelNoticeRequest<Target>;
    preview: Preview;
    notice: ChannelNoticePreview;
  } | null>(null);
  const [failure, setFailure] = useState<string | null>(null);
  const [refreshed, setRefreshed] = useState(false);
  const [busy, setBusy] = useState(false);
  const previewRef = useRef<HTMLDivElement>(null);
  const blockedRef = useRef<HTMLDivElement>(null);
  const focusAfterRender = useFocusAfterRender();
  const guard = useFormGuard();

  // 통지문이 그사이 바뀌었으면 앞의 미리보기는 나갈 글이 아니다: 숨기고(`current`) 새로 받아 알린다
  const version = draftView.data?.draft?.version;
  const outdated =
    shown !== null &&
    confirming === null &&
    version !== undefined &&
    version > (shown.preview.notice?.draftVersion ?? -1);
  useEffect(() => {
    if (!outdated) return undefined;
    let active = true;
    previewOf(id, shown.target).then(
      (result) => {
        if (!active) return;
        setShown({ ...shown, preview: result });
        setRefreshed(true);
      },
      () => {
        if (active) setShown(null);
      },
    );
    return () => {
      active = false;
    };
  }, [outdated, shown, id, previewOf]);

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
  const failed = isLoadFailed(incident) ? incident : isLoadFailed(draftView) ? draftView : null;
  if (failed !== null) {
    return (
      <>
        <PageHeader title={heading} parent={list} />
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
  if (incident.data === undefined || draftView.data === undefined) return <LoadingState />;
  const data = incident.data;
  const view = draftView.data;
  const lastNotice =
    data.notices.length === 0
      ? null
      : Math.max(...data.notices.map((notice) => Date.parse(notice.sentAt)));
  const people = (count: number) =>
    t('kasl.privacyIncidents.people', { count: formatNumber(count, locale) });

  const header = (
    <>
      <PageHeader
        title={heading}
        description={description}
        parent={{ to: privacyIncidentPath(id), label: data.title }}
      />
      <dl className="mb-6 flex flex-col gap-1" data-kasl-incident-summary="">
        <div className="flex flex-wrap gap-x-4">
          <dt className="text-text-muted w-40 shrink-0">{t('kasl.privacyIncidents.incident')}</dt>
          <dd>{data.title}</dd>
        </div>
        <div className="flex flex-wrap gap-x-4">
          <dt className="text-text-muted w-40 shrink-0">
            {t('kasl.privacyIncidents.clock.notice')}
          </dt>
          <dd>
            {t('kasl.privacyIncidents.channel.deadline', {
              deadline: formatDateTime(currentNoticeDeadline(data), locale),
            })}
          </dd>
        </div>
        {lastNotice !== null && (
          <div className="flex flex-wrap gap-x-4">
            <dt className="text-text-muted w-40 shrink-0">
              {t('kasl.privacyIncidents.section.notices')}
            </dt>
            <dd>
              {t('kasl.privacyIncidents.channel.already', {
                total: data.notices.length,
                at: formatDateTime(lastNotice, locale),
              })}
            </dd>
          </div>
        )}
      </dl>
    </>
  );
  if (data.status === 'CLOSED') {
    return (
      <>
        {header}
        <Notice tone="info" title={t('kasl.privacyIncidents.channel.closed.title')}>
          {t('kasl.privacyIncidents.channel.closed.body')}
        </Notice>
      </>
    );
  }

  const { draft } = view;
  if (draft === null) {
    return (
      <>
        {header}
        <Notice
          tone="info"
          actions={
            <LinkButton to={noticeDraftPath(id)} variant="primary">
              {t('kasl.privacyIncidents.draft.start')}
            </LinkButton>
          }
        >
          {t('kasl.privacyIncidents.draft.channel.none')}
        </Notice>
      </>
    );
  }

  const fail = (error: unknown) => {
    if (isApiError(error, 'validation') && showTargetErrors(error.fieldErrors, true)) return;
    setFailure(describeManageError(error, t)?.message ?? null);
  };

  const runPreview = () => {
    if (busy) return;
    setFailure(null);
    setRefreshed(false);
    const target = readTarget(true);
    if (target === null) return;
    setBusy(true);
    previewOf(id, target)
      .then((result) => {
        setShown({ key: targetKey, target, preview: result });
        // 결과가 버튼 아래에 나타난다: 결과가 그려진 뒤 그 자리로 초점을 옮겨 읽히게 한다. 그 사이에 대화상자가 열렸으면
        // (빠르게 [통지 보내기]) 대화상자의 초점을 빼앗지 않는다
        focusAfterRender(() => {
          const active = document.activeElement;
          if ((active?.closest('dialog, [role="dialog"], [role="alertdialog"]') ?? null) !== null)
            return null;
          return previewRef.current;
        });
      }, fail)
      .finally(() => {
        setBusy(false);
      });
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    setFailure(null);
    setRefreshed(false);
    const target = readTarget(true);
    if (target === null) return;
    if (blocked.length > 0) {
      focusAfterRender(blockedRef);
      return;
    }
    // 확인 대화상자에 적을 수와 이메일은 지금 서버에 다시 묻는다(앞서 본 미리보기 뒤에 조건이나 통지문이 바뀌었을 수 있다)
    setBusy(true);
    previewOf(id, target)
      .then((result) => {
        setShown({ key: targetKey, target, preview: result });
        if (mailCount(result) === 0) {
          showTargetErrors([{ field: 'target', message: noRecipients }], true);
          return;
        }
        const { notice } = result;
        if (notice === null || notice.problems.length > 0) {
          void draftView.refetch();
          focusAfterRender(blockedRef);
          return;
        }
        setConfirming({
          request: {
            target,
            draftVersion: notice.draftVersion,
            previewHash: notice.previewHash,
            expectedCounts: notice.byLocale,
            version: data.version,
          },
          preview: result,
          notice,
        });
      }, fail)
      .finally(() => {
        setBusy(false);
      });
  };

  const send = () => {
    if (confirming === null || busy) return;
    const { request } = confirming;
    setBusy(true);
    sendTo(id, request)
      .then(
        async (updated) => {
          setConfirming(null);
          queryClient.setQueryData(apiKey(privacyIncidentUrl(id)), updated);
          await queryClient.invalidateQueries({ queryKey: [PRIVACY_INCIDENTS_URL] });
          const recorded = updated.notices.reduce((last, item) =>
            item.id > last.id ? item : last,
          );
          notify(
            t('kasl.privacyIncidents.channel.sent', {
              people: people(recorded.recipientCount ?? 0),
            }),
            { keepOnNavigate: true },
          );
          guard.saved();
          await navigate(privacyIncidentPath(id));
        },
        async (error: unknown) => {
          // 확인한 글이나 받는 사람 수가 지금과 다르다: 메일은 나가지 않았다. 미리보기를 새로 받아 다시 확인하게 한다
          const recipientsChanged = hasProblemCode(error, 'recipients-changed');
          if (recipientsChanged || hasProblemCode(error, 'preview-stale')) {
            const [result] = await Promise.all([
              previewOf(id, request.target).catch(() => null),
              draftView.refetch(),
            ]);
            setConfirming(null);
            setShown(
              result === null ? null : { key: targetKey, target: request.target, preview: result },
            );
            setFailure(
              t(
                recipientsChanged
                  ? 'kasl.privacyIncidents.draft.channel.recipientsChanged'
                  : 'kasl.privacyIncidents.draft.channel.previewStale',
              ),
            );
            return;
          }
          // 그사이 사고가 바뀌었으면(다른 창이나 다른 사람이 보냈거나 고침) 고른 대상은 두고 최신 사고를 다시 불러온다
          const reloaded = isConflict(error);
          if (reloaded) {
            await incident.refetch();
            await reloadedResultsShown();
          }
          setConfirming(null);
          if (reloaded) setFailure(describeManageError(error, t, { reloaded })?.message ?? null);
          else fail(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const current = shown !== null && shown.key === targetKey ? shown.preview : null;
  const notice = outdated ? null : (current?.notice ?? null);
  const blocked = problemTexts(view, notice?.problems ?? view.problems);
  const mails = confirming === null ? '' : people(mailCount(confirming.preview));
  const variant = VARIANT_ALL in draft.texts ? VARIANT_ALL : group;
  // 닫히는 동안에도 제목이 비지 않게, 확인을 시작하기 전에는 지금 통지문의 종류를 쓴다
  const { kind, purpose } = confirming?.notice ?? draft;
  const kindLabel = t(`kasl.privacyIncidents.draft.kind.${kindCode(kind, purpose)}`);
  const languageCount = (tag: string, from: ChannelNoticePreview) =>
    t('kasl.privacyIncidents.draft.channel.count.byLanguage', {
      language: languageName(tag, locale),
      people: people(from.byLocale.find((item) => item.locale === tag)?.count ?? 0),
    });
  // 막지는 않지만 보내기 전에 알아야 하는 것: 이 통지에서 제외된 사람(이미 받은 사람 포함)과, 사고 기록이 바뀌어 새 초안과 달라진 칸
  const headings = view.headings[view.locales.find((item) => item.isDefault)?.tag ?? ''] ?? {};
  const cautions = (from: ChannelNoticePreview) => {
    const outdatedNames = [...new Set(from.outdated.flatMap((item) => item.blocks))].map(
      (block) => headings[block]?.replace(/^■\s*/, '') ?? plainLabel(block),
    );
    return (
      <>
        {from.excludedCount > 0 && (
          <div data-kasl-channel-excluded={from.excludedCount}>
            <Notice tone="info">
              {t(
                from.excludedReason === null || from.excludedReason === 'BREACH_NOTICED'
                  ? 'kasl.privacyIncidents.draft.channel.excluded'
                  : `kasl.privacyIncidents.draft.channel.excluded.${from.excludedReason}`,
                { people: people(from.excludedCount) },
              )}
            </Notice>
          </div>
        )}
        {from.alreadyNoticedCount > 0 && (
          <div data-kasl-channel-already-noticed={from.alreadyNoticedCount}>
            <Notice tone={from.forgottenFailureCount > 0 ? 'warning' : 'info'}>
              {t(
                from.forgottenFailureCount > 0
                  ? 'kasl.privacyIncidents.draft.channel.alreadyNoticed.forgotten'
                  : 'kasl.privacyIncidents.draft.channel.alreadyNoticed',
                {
                  people: people(from.alreadyNoticedCount),
                  failed: formatNumber(from.forgottenFailureCount, locale),
                  breach: t('kasl.privacyIncidents.draft.kind.BREACH'),
                  correction: t('kasl.privacyIncidents.draft.kind.CORRECTION'),
                },
              )}
            </Notice>
          </div>
        )}
        {from.withoutPreviousCount > 0 && from.kind !== 'POSSIBILITY' && (
          <div data-kasl-channel-without-previous={from.withoutPreviousCount}>
            <Notice tone="warning">
              {t(`kasl.privacyIncidents.draft.channel.withoutPrevious.${from.kind}`, {
                people: people(from.withoutPreviousCount),
                option: t('kasl.privacyIncidents.draft.channel.previousOnly'),
              })}
            </Notice>
          </div>
        )}
        {outdatedNames.length > 0 && (
          <div data-kasl-channel-outdated="">
            <Notice tone="warning">
              {t('kasl.privacyIncidents.draft.channel.outdated', {
                items: outdatedNames.join(', '),
              })}
            </Notice>
          </div>
        )}
      </>
    );
  };
  // 받는 사람이 없는 언어의 글은 나가지 않는다: 확인 대화상자에 보이지 않는다
  const sentMails =
    confirming?.notice.mail.filter((mail) =>
      confirming.notice.byLocale.some((item) => item.locale === mail.locale && item.count > 0),
    ) ?? [];
  return (
    <>
      {header}
      <div className="mb-6">
        <Notice tone="warning" title={t('kasl.privacyIncidents.irreversible.title')}>
          {t('kasl.privacyIncidents.irreversible.body')}
        </Notice>
      </div>
      <AdminForm guardLeave={guard} onSubmit={submit}>
        <section
          aria-labelledby="kasl-channel-draft"
          className="border-line rounded-card flex flex-col gap-3 border p-4"
          data-kasl-channel-draft=""
        >
          <h2 id="kasl-channel-draft" className="text-lg font-bold">
            {t('kasl.privacyIncidents.draft.channel.text')}
          </h2>
          <p>
            <DraftStatusLine draft={draft} />
          </p>
          <div>
            <LinkButton to={noticeDraftPath(id, { tab: variant })}>
              {t('kasl.privacyIncidents.draft.edit')}
            </LinkButton>
          </div>
        </section>
        {targetFields}
        {narrowable && (
          <CheckboxField
            label={t('kasl.privacyIncidents.draft.channel.previousOnly')}
            help={t('kasl.privacyIncidents.draft.channel.previousOnly.help')}
            value={previousOnly}
            onChange={setPreviousOnly}
          />
        )}
        <div>
          <Button aria-disabled={busy ? true : undefined} onClick={runPreview}>
            {t('kasl.privacyIncidents.preview.action')}
          </Button>
        </div>
        <div
          ref={previewRef}
          tabIndex={-1}
          role="group"
          aria-label={t('kasl.privacyIncidents.preview.title')}
          data-kasl-incident-preview=""
        >
          {current !== null && (
            <div className="flex flex-col gap-4">
              <Notice tone="info" title={t('kasl.privacyIncidents.preview.title')}>
                {/* 미리보기에 문단(관련 법령 버튼이 붙은 안내)이 들어가므로 블록으로 감싼다 */}
                <div className="flex flex-col gap-1">
                  {renderPreview(current)}
                  {notice !== null && notice.byLocale.length > 1 && (
                    <ul data-kasl-channel-languages="">
                      {notice.byLocale.map((item) => (
                        <li key={item.locale}>{languageCount(item.locale, notice)}</li>
                      ))}
                    </ul>
                  )}
                </div>
              </Notice>
              {notice !== null && cautions(notice)}
              {(notice?.mail ?? [{ locale: '', preview: null }]).map((mail) => (
                <MailPreviewPanel
                  key={mail.locale}
                  preview={mail.preview}
                  headingLevel={2}
                  lang={mail.locale}
                  {...(notice !== null && notice.mail.length > 1
                    ? {
                        title: t('kasl.mailPreview.title.language', {
                          language: languageName(mail.locale, locale),
                        }),
                      }
                    : {})}
                >
                  {notice !== null && (
                    <TestSendButton
                      {...(notice.mail.length > 1
                        ? {
                            label: t('kasl.mailTest.action.language', {
                              language: languageName(mail.locale, locale),
                            }),
                          }
                        : {})}
                      send={() =>
                        api.testSendNotice(id, {
                          variant,
                          locale: mail.locale,
                          version: notice.draftVersion,
                        })
                      }
                    />
                  )}
                </MailPreviewPanel>
              ))}
            </div>
          )}
        </div>
        <p role="status">{refreshed ? t('kasl.privacyIncidents.draft.channel.refreshed') : ''}</p>
        <div ref={blockedRef} tabIndex={-1}>
          <BlockedNotice
            id="kasl-channel-blocked"
            reasons={blocked}
            {...(view.problems.includes('kind')
              ? {
                  actions: (
                    <LinkButton to={noticeDraftPath(id, { next: true })}>
                      {t('kasl.privacyIncidents.draft.problem.kind.action')}
                    </LinkButton>
                  ),
                }
              : {})}
          />
        </div>
        {failure !== null && (
          <div role="alert">
            <Notice tone="danger">{failure}</Notice>
          </div>
        )}
        <div>
          <Button
            type="submit"
            variant="danger"
            aria-disabled={busy || blocked.length > 0 ? true : undefined}
            {...(blocked.length > 0 ? { 'aria-describedby': 'kasl-channel-blocked' } : {})}
          >
            {t('kasl.privacyIncidents.send.action')}
          </Button>
        </div>
        <p role="status">{busy ? t('kasl.content.working') : ''}</p>
      </AdminForm>

      <SendConfirmDialog
        open={confirming !== null}
        title={t('kasl.privacyIncidents.confirm.title', { kind: kindLabel })}
        description={confirming === null ? '' : confirmBody(kindLabel, mails)}
        mails={sentMails.map((mail) => ({
          id: mail.locale,
          preview: mail.preview,
          lang: mail.locale,
          ...(confirming !== null && sentMails.length > 1
            ? { label: languageCount(mail.locale, confirming.notice) }
            : {}),
        }))}
        irreversible={t('kasl.privacyIncidents.confirm.irreversible')}
        agreeLabel={t('kasl.privacyIncidents.confirm.agree', { people: mails })}
        agreeRequired={t('kasl.privacyIncidents.confirm.agree.required')}
        confirmLabel={t('kasl.privacyIncidents.confirm.action', { people: mails })}
        busy={busy}
        onCancel={() => {
          setConfirming(null);
        }}
        onConfirm={send}
      >
        {confirming !== null && cautions(confirming.notice)}
      </SendConfirmDialog>
    </>
  );
}
