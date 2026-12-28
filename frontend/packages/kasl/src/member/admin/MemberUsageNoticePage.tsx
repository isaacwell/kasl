import { useShowFailure } from '../../admin/Failure.tsx';
import { useMemberAdminT } from './messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import { hasProblemCode, isReauthRequired } from '../../api/errors.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { sameValues } from '../../headless/unsaved.tsx';
import { formatDateTime, formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { AdminForm, RadioGroupField, TextAreaField } from '../../admin/AdminForm.tsx';
import { describeAuthError } from '../../admin/auth/errors.ts';
import { Button, LinkButton } from '../../admin/Button.tsx';
import { useLeaveGuard } from '../../admin/content/edit.tsx';
import { MailPreviewPanel } from '../../admin/mail/MailPreviewPanel.tsx';
import { SendConfirmDialog } from '../../admin/mail/SendConfirmDialog.tsx';
import { TestSendButton } from '../../admin/mail/TestSendButton.tsx';
import { useMailPreview } from '../../admin/mail/use-mail-preview.ts';
import { REAUTH_QUERY } from '../../admin/manage/manage-api.ts';
import { Notice, useNotify } from '../../admin/Notice.tsx';
import { ErrorState, LoadingState, PageHeader } from '../../admin/parts.tsx';
import {
  REVIEW_ALERTS_URL,
  USAGE_NOTICES_PATH,
  USAGE_NOTICES_URL,
  USAGE_NOTICE_FORM_URL,
} from '../../admin/review/review-api.ts';
import { languageName } from '../../admin/translation/TranslationPanel.tsx';
import {
  MEMBER_USAGE_NOTICE_URL,
  type MemberUsageNoticeMailRequest,
  type MemberUsageNoticeMails,
  type MemberUsageNoticePreview,
  useMemberAdminApi,
} from './api.ts';
import { useLawBasis } from '../../admin/legal-basis.ts';
import {
  NoticeReviewSection,
  type NoticeCheckValues,
  missingNoticeChecks,
  noticeDecisions,
} from '../../admin/privacy/NoticeReview.tsx';

type Fields = {
  purposes?: string;
  provisions?: string;
  more?: string;
  provisionChecks?: string;
  myPageLink?: string;
};

/**
 * 회원에게 보내는 개인정보 이용·제공 내역 통지 (`/privacy/usage-notices/member-mail`, 최고관리자 전용 + 재인증).
 * 이용·제공 내역 통지 화면의 "회원에게 이메일로 통지 보내기" 링크가 오는 화면이다. 보낼 회원 수(통지를 거부한 회원은 빠진다)와
 * 처리방침에서 미리 채운 법정 항목 두 가지(시행령 제15조의3 제3항)를 보인다. 관리자가 내용을 고치면 회원이 받을 이메일을 바로 보이고,
 * 확인 대화상자에 같은 이메일을 다시 보인 뒤 보낸다. 확인한 이메일이나 받는 사람 수가 지금과 다르거나, 확인한 뒤에 통지가 이미
 * 나갔으면(응답을 받지 못해 다시 누름, 다른 창이나 다른 관리자) 서버가 409로 막는다. 앞서 보낸 통지는 화면과 확인 대화상자에 보인다.
 * 사이트가 통지 대상이 아니면 보내지 않고 그 화면에서 먼저 답하라고 안내한다(서버도 409로 막는다).
 */
export function MemberUsageNoticePage() {
  const t = useMemberAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = useMemberAdminApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const preview = useQuery({
    queryKey: apiKey(MEMBER_USAGE_NOTICE_URL),
    queryFn: ({ signal }) => api.previewUsageNotice(signal),
    ...REAUTH_QUERY,
  });
  // 고치기 전에는 비어 있고(null) 처리방침에서 미리 채운 문안을 보인다. 관리자가 고친 뒤 다시 불러와도 덮지 않는다
  const [editedPurposes, setPurposes] = useState<string | null>(null);
  const [editedProvisions, setProvisions] = useState<string | null>(null);
  const [more, setMore] = useState('');
  // 점검 표의 후보마다 통지에 넣었는지와 사유, 메일에 내 정보 링크를 넣을지(기본값 없음)
  const [checks, setChecks] = useState<NoticeCheckValues>({});
  const [missingChecks, setMissingChecks] = useState<ReadonlySet<string>>(new Set());
  const [myPageLink, setMyPageLink] = useState<'' | 'YES' | 'NO'>('');
  const [errors, setErrors] = useState<Fields>({});
  // 확인 대화상자를 열 때 서버에서 새로 받은 이메일과 보낼 요청
  const [confirming, setConfirming] = useState<{
    request: MemberUsageNoticeMailRequest;
    mails: MemberUsageNoticeMails;
    recipients: number;
    lastNotice: MemberUsageNoticePreview['lastNotice'];
  } | null>(null);
  const [busy, setBusy] = useState(false);
  const purposesRef = useRef<HTMLTextAreaElement>(null);
  const provisionsRef = useRef<HTMLTextAreaElement>(null);
  const moreRef = useRef<HTMLTextAreaElement>(null);
  const checksRef = useRef<HTMLDivElement>(null);
  const linkRef = useRef<HTMLInputElement>(null);
  const focusAfterRender = useFocusAfterRender();

  const items = preview.data?.items;
  const purposes = editedPurposes ?? items?.purposes ?? '';
  const provisions = editedProvisions ?? items?.provisions ?? '';
  // 점검 표는 폼 밖에 있어 폼의 입력만 보지 않고 값으로 본다
  const leave = useLeaveGuard(
    !sameValues(
      [purposes, provisions, more, myPageLink],
      [items?.purposes ?? '', items?.provisions ?? '', '', ''],
    ) || Object.keys(checks).length > 0,
  );
  // 꼭 있어야 하는 것이 비었으면 이메일을 만들지 않는다
  const mailRequest: MemberUsageNoticeMailRequest | null =
    preview.data?.target !== true ||
    purposes.trim() === '' ||
    provisions.trim() === '' ||
    myPageLink === ''
      ? null
      : {
          items: {
            purposes: purposes.trim(),
            provisions: provisions.trim(),
            more: more.trim() === '' ? null : more.trim(),
          },
          myPageLink: myPageLink === 'YES',
        };
  const mailPreview = useMailPreview(
    mailRequest === null ? null : JSON.stringify(mailRequest),
    (request, signal) =>
      api.previewUsageNoticeMail(JSON.parse(request) as MemberUsageNoticeMailRequest, signal),
  );

  const back = <LinkButton to={USAGE_NOTICES_PATH}>{t('kasl.usageNotice.back')}</LinkButton>;
  const heading = t('kasl.usageNotice.title');
  if (preview.isPending) return <LoadingState />;
  if (isLoadFailed(preview)) {
    return (
      <>
        <PageHeader title={heading} actions={back} />
        <ErrorState
          description={
            isReauthRequired(preview.error)
              ? t('kasl.manage.reauthNeeded')
              : describeAuthError(preview.error, t)
          }
          onRetry={() => void preview.refetch()}
        />
      </>
    );
  }
  const data = preview.data;
  const people = (count: number) => t('kasl.breach.people', { count: formatNumber(count, locale) });

  // 오류 표시(`aria-invalid`)가 그려진 뒤에 첫 오류 칸을 찾는다
  const show = (found: Fields) => {
    setErrors(found);
    focusAfterRender(() =>
      // 화면에 놓인 순서: 점검 표가 폼보다 위에 있다
      found.provisionChecks !== undefined
        ? (checksRef.current?.querySelector<HTMLElement>('[aria-invalid="true"]') ??
          checksRef.current)
        : found.purposes !== undefined
          ? purposesRef.current
          : found.provisions !== undefined
            ? provisionsRef.current
            : found.myPageLink !== undefined
              ? linkRef.current
              : moreRef.current,
    );
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const missing = missingNoticeChecks(data.provisionReview, checks);
    setMissingChecks(missing);
    const found: Fields = {};
    if (purposes.trim() === '') found.purposes = t('kasl.usageNotice.item.required');
    if (provisions.trim() === '') found.provisions = t('kasl.usageNotice.item.required');
    if (missing.size > 0) found.provisionChecks = t('kasl.noticeReview.checks.required');
    if (myPageLink === '') found.myPageLink = t('kasl.usageNotice.myPageLink.required');
    if (Object.keys(found).length > 0 || mailRequest === null) {
      show(found);
      return;
    }
    setErrors({});
    // 확인 대화상자에 보일 받는 사람 수와 이메일은 지금 서버에 다시 묻는다
    setBusy(true);
    Promise.all([api.previewUsageNotice(), api.previewUsageNoticeMail(mailRequest)])
      .then(([latest, mails]) => {
        queryClient.setQueryData(apiKey(MEMBER_USAGE_NOTICE_URL), latest);
        setConfirming({
          request: mailRequest,
          mails,
          recipients: latest.recipientCount,
          lastNotice: latest.lastNotice,
        });
      }, fail)
      .finally(() => {
        setBusy(false);
      });
  };

  // 서버가 칸에 단 오류는 그 칸에, 나머지는 공통 알림으로 보인다
  const fail = (error: unknown) => {
    const fields = fieldErrorsFromApi<Record<string, string>>(error);
    if (fields !== undefined) {
      const found: Fields = {};
      if (fields['items.purposes'] !== undefined) found.purposes = fields['items.purposes'];
      if (fields['items.provisions'] !== undefined) found.provisions = fields['items.provisions'];
      if (fields['provisionChecks'] !== undefined) {
        found.provisionChecks = fields['provisionChecks'];
        setMissingChecks(missingNoticeChecks(data.provisionReview, checks));
      }
      if (fields['myPageLink'] !== undefined) found.myPageLink = fields['myPageLink'];
      if (Object.keys(found).length > 0) {
        setConfirming(null);
        show(found);
        return;
      }
    }
    // 아무에게도 나가지 않았다. 받는 사람 수와 마지막 통지를 새로 받아 보이고, 다시 확인하게 한다
    const recipientsChanged = hasProblemCode(error, 'recipients-changed');
    if (recipientsChanged || hasProblemCode(error, 'usage-notice-already-sent')) {
      setConfirming(null);
      void preview.refetch();
      showFailure(
        recipientsChanged ? t('kasl.privacyIncidents.draft.channel.recipientsChanged') : error,
        { reloaded: true },
      );
      return;
    }
    // 확인한 이메일과 지금 나갈 이메일이 다르다: 아무에게도 나가지 않았다. 새로 받은 이메일을 보고 다시 확인하게 한다
    if (hasProblemCode(error, 'preview-stale')) {
      setConfirming(null);
      mailPreview.retry();
    }
    showFailure(error);
  };

  const send = () => {
    if (confirming === null || busy) return;
    setBusy(true);
    api
      .sendUsageNotice({
        ...confirming.request,
        provisionChecks: noticeDecisions(data.provisionReview, checks),
        previewHash: confirming.mails.previewHash,
        expectedRecipientCount: confirming.recipients,
        lastNoticeId: confirming.lastNotice?.id ?? null,
      })
      .then(async (record) => {
        setConfirming(null);
        await Promise.all([
          queryClient.invalidateQueries({ queryKey: [USAGE_NOTICES_URL] }),
          queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
          queryClient.invalidateQueries({ queryKey: [USAGE_NOTICE_FORM_URL] }),
          // 이 화면으로 돌아오면 방금 보낸 통지를 마지막 통지로 보인다
          queryClient.invalidateQueries({ queryKey: apiKey(MEMBER_USAGE_NOTICE_URL) }),
        ]);
        notify(t('kasl.usageNotice.sent', { people: people(record.recipientCount) }), {
          keepOnNavigate: true,
        });
        leave.allowNext();
        await navigate(USAGE_NOTICES_PATH);
      }, fail)
      .finally(() => {
        setBusy(false);
      });
  };

  const mails = people(data.recipientCount);
  const confirmed = people(confirming?.recipients ?? 0);
  const lastSent = (
    last: NonNullable<MemberUsageNoticePreview['lastNotice']>,
    key: 'kasl.usageNotice.preview.last' | 'kasl.usageNotice.confirm.last',
  ) =>
    t(key, {
      at: formatDateTime(last.recordedAt, locale),
      name: last.recordedByName,
      people: people(last.recipientCount),
    });
  const lastConfirmed = confirming?.lastNotice ?? null;
  const several = (mailPreview.result?.mail.length ?? 0) > 1;
  // 처리방침에서 그 항목을 찾아 채운 칸만 "채웠습니다"라고 알린다
  const filled = {
    purposes: (data.items.purposes ?? '').trim() !== '',
    provisions: (data.items.provisions ?? '').trim() !== '',
  };
  return (
    <>
      <PageHeader
        title={heading}
        description={t('kasl.usageNotice.description')}
        descriptionMore={t('kasl.usageNotice.description.more')}
        descriptionBasis={lawBasis(
          'pipa',
          t('kasl.usageNotice.description.basis.article'),
          t('kasl.usageNotice.description.basis.summary'),
        )}
        actions={back}
      />
      {!data.target ? (
        <Notice tone="warning" title={t('kasl.usageNotice.notTarget.title')}>
          {t('kasl.usageNotice.notTarget.body')}
        </Notice>
      ) : (
        <>
          <div className="mb-6" data-kasl-usage-notice-preview="">
            <Notice tone="info" title={t('kasl.usageNotice.preview.title')}>
              <span className="flex flex-col gap-1">
                <strong>{t('kasl.usageNotice.preview.recipients', { people: mails })}</strong>
                <span>
                  {t('kasl.usageNotice.preview.refused', { people: people(data.refusedCount) })}
                </span>
                <span>
                  {data.lastNotice === null
                    ? t('kasl.usageNotice.preview.never')
                    : lastSent(data.lastNotice, 'kasl.usageNotice.preview.last')}
                </span>
                <span>
                  {data.policyVersion === null
                    ? t('kasl.usageNotice.preview.noPolicy')
                    : t(
                        filled.purposes || filled.provisions
                          ? 'kasl.usageNotice.preview.policy'
                          : 'kasl.usageNotice.preview.policyNotFound',
                        { version: data.policyVersion },
                      )}
                </span>
              </span>
            </Notice>
          </div>
          {data.provisionReview !== null && (
            <NoticeReviewSection
              review={data.provisionReview}
              values={checks}
              missing={missingChecks}
              error={errors.provisionChecks}
              containerRef={checksRef}
              onChange={(key, value) => {
                setChecks((current) => ({ ...current, [key]: value }));
              }}
            />
          )}
          <AdminForm onSubmit={submit}>
            <TextAreaField
              label={t('kasl.usageNotice.purposes')}
              help={t(
                filled.purposes
                  ? 'kasl.usageNotice.purposes.help'
                  : 'kasl.usageNotice.purposes.help.empty',
              )}
              basis={lawBasis(
                'pipaDecree',
                t('kasl.usageNotice.purposes.help.basis.article'),
                t('kasl.usageNotice.purposes.help.basis.summary'),
              )}
              required
              rows={8}
              maxLength={8000}
              value={purposes}
              error={errors.purposes}
              inputRef={purposesRef}
              onChange={setPurposes}
            />
            <TextAreaField
              label={t('kasl.usageNotice.provisions')}
              help={t('kasl.usageNotice.provisions.help')}
              {...(filled.provisions
                ? { moreHelp: t('kasl.usageNotice.provisions.help.more') }
                : {})}
              basis={lawBasis(
                'pipaDecree',
                t('kasl.usageNotice.provisions.help.basis.article'),
                t('kasl.usageNotice.provisions.help.basis.summary'),
              )}
              required
              rows={5}
              maxLength={8000}
              value={provisions}
              error={errors.provisions}
              inputRef={provisionsRef}
              onChange={setProvisions}
            />
            <RadioGroupField
              label={t('kasl.usageNotice.myPageLink')}
              help={t('kasl.usageNotice.myPageLink.help')}
              moreHelp={t('kasl.usageNotice.myPageLink.help.more')}
              basis={lawBasis(
                'pipa',
                t('kasl.usageNotice.myPageLink.help.basis.article'),
                t('kasl.usageNotice.myPageLink.help.basis.summary'),
              )}
              required
              name="kasl-usage-notice-my-page-link"
              value={myPageLink}
              error={errors.myPageLink}
              inputRef={linkRef}
              onChange={(value) => {
                if (value === 'YES' || value === 'NO') setMyPageLink(value);
              }}
              options={[
                {
                  value: 'YES',
                  label: t('kasl.usageNotice.myPageLink.YES'),
                  help: t('kasl.usageNotice.myPageLink.YES.help'),
                },
                { value: 'NO', label: t('kasl.usageNotice.myPageLink.NO') },
              ]}
            />
            <TextAreaField
              label={t('kasl.usageNotice.more')}
              help={t('kasl.usageNotice.more.help')}
              moreHelp={t('kasl.usageNotice.more.help.more')}
              rows={3}
              maxLength={4000}
              value={more}
              error={errors.more}
              inputRef={moreRef}
              onChange={setMore}
            />
            <p>{t('kasl.usageNotice.fixed')}</p>
            {mailRequest === null ? (
              <Notice tone="info">{t('kasl.usageNotice.mail.incomplete')}</Notice>
            ) : (
              (mailPreview.result?.mail ?? [{ locale: '', preview: null }]).map((mail) => {
                const language = mail.locale === '' ? '' : languageName(mail.locale, locale);
                return (
                  <MailPreviewPanel
                    key={mail.locale}
                    preview={mail.preview}
                    headingLevel={2}
                    help={t('kasl.usageNotice.mail.help')}
                    failed={mailPreview.failed}
                    onRetry={mailPreview.retry}
                    {...(mail.locale === '' ? {} : { lang: mail.locale })}
                    {...(several
                      ? { title: t('kasl.mailPreview.title.language', { language }) }
                      : {})}
                  >
                    {mail.preview !== null && (
                      <TestSendButton
                        {...(several
                          ? { label: t('kasl.mailTest.action.language', { language }) }
                          : {})}
                        send={() =>
                          api.testSendUsageNotice({ ...mailRequest, locale: mail.locale })
                        }
                      />
                    )}
                  </MailPreviewPanel>
                );
              })
            )}
            <div>
              <Button type="submit" variant="danger" aria-disabled={busy ? true : undefined}>
                {t('kasl.usageNotice.send')}
              </Button>
            </div>
            <p role="status">{busy ? t('kasl.content.working') : ''}</p>
          </AdminForm>
        </>
      )}
      <SendConfirmDialog
        open={confirming !== null}
        title={t('kasl.usageNotice.confirm.title')}
        description={t('kasl.usageNotice.confirm.body', { people: confirmed })}
        mails={
          confirming?.mails.mail.map((mail) => ({
            id: mail.locale,
            preview: mail.preview,
            lang: mail.locale,
            ...(confirming.mails.mail.length > 1
              ? {
                  label: t('kasl.mailPreview.title.language', {
                    language: languageName(mail.locale, locale),
                  }),
                }
              : {}),
          })) ?? []
        }
        irreversible={t('kasl.usageNotice.confirm.irreversible')}
        agreeLabel={t(
          lastConfirmed === null
            ? 'kasl.usageNotice.confirm.agree'
            : 'kasl.usageNotice.confirm.agree.again',
          { people: confirmed },
        )}
        agreeRequired={t('kasl.usageNotice.confirm.agree.required')}
        confirmLabel={t('kasl.usageNotice.confirm.action', { people: confirmed })}
        busy={busy}
        onCancel={() => {
          setConfirming(null);
        }}
        onConfirm={send}
      >
        {lastConfirmed !== null && (
          <Notice tone="warning">{lastSent(lastConfirmed, 'kasl.usageNotice.confirm.last')}</Notice>
        )}
      </SendConfirmDialog>
      {leave.dialog}
    </>
  );
}
