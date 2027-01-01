import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type ReactNode, useRef, useState } from 'react';
import { ActionStatus, useActionStatus } from '../../admin/ActionStatus.tsx';
import { ConfirmDialog } from '../../admin/AdminDialog.tsx';
import { AdminForm, CheckboxField } from '../../admin/AdminForm.tsx';
import { useCan } from '../../admin/auth/AuthProvider.tsx';
import { Button, TextLink } from '../../admin/Button.tsx';
import { DataTable } from '../../admin/DataTable.tsx';
import { useManageAction } from '../../admin/manage/actions.ts';
import { Notice } from '../../admin/Notice.tsx';
import { StatusBadge } from '../../admin/StatusBadge.tsx';
import { isNoLongerAvailable } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { useHeadingFocus } from '../../headless/a11y/focus.tsx';
import {
  COMMERCE_SUBSCRIPTIONS_MENU,
  COMMERCE_SUBSCRIPTIONS_PATH,
} from '../subscription/admin/api.ts';
import {
  COMMERCE_REFUNDS_MENU,
  COMMERCE_REFUNDS_PATH,
  REFUND_RESTORE_URL,
  type RestoreNotice,
  type UnappliedRefund,
  useCommerceAdminApi,
} from './api.ts';
import { useCommerceAdminT } from './messages/index.ts';
import { Facts, Section, actorText, useShown } from './parts.tsx';

/*
 * 백업에서 복원한 뒤의 환급 안내. 점검 알림의 링크가 여는 청약철회 목록의 위쪽에 표시한다. 정기 결제를 제공하지 않는 사이트에서는 복원한 사실을
 * 알리고 확인을 끝내는 유일한 화면이다
 */

/** 복원한 적이 없고 확인할 것도 없으면 표시하지 않는다. 불러오지 못하면 확인할 것이 없는 것으로 오인하지 않게 알린다 */
export function RefundRestoreArea() {
  const t = useCommerceAdminT();
  const api = useCommerceAdminApi();
  const queryClient = useQueryClient();
  const notice = useQuery({
    queryKey: apiKey(REFUND_RESTORE_URL),
    queryFn: ({ signal }) => api.restoreNotice({ signal }),
  });
  const status = useActionStatus();
  const [handled, setHandled] = useState(false);
  const [checking, setChecking] = useState<UnappliedRefund | null>(null);
  const [headingRef, focusHeading] = useHeadingFocus();
  const { busy, runAt } = useManageAction({ onConflict: () => notice.refetch() });
  if (notice.isPending) return null;
  if (isLoadFailed(notice)) {
    return (
      <div className="mb-8">
        <Notice
          tone="warning"
          title={t('kasl.commerceAdmin.restore.loadFailed.title')}
          actions={
            <Button onClick={() => void notice.refetch()}>
              {t('kasl.commerceAdmin.restore.loadFailed.retry')}
            </Button>
          }
        >
          {t('kasl.commerceAdmin.restore.loadFailed.body')}
        </Notice>
      </div>
    );
  }
  const { data } = notice;
  if (!data.held && data.unapplied.length === 0 && data.stoppedRefunds === 0 && !handled) {
    return null;
  }
  // 처리하면 누른 버튼이 사라진다
  const finished = (message: string) => {
    setHandled(true);
    setChecking(null);
    focusHeading();
    return message;
  };
  const release = (detectedAt: string) => {
    runAt(status, async () => {
      const updated = await api.releaseRestoreNotice(detectedAt);
      queryClient.setQueryData(apiKey(REFUND_RESTORE_URL), updated);
      return finished(t('kasl.commerceAdmin.restore.release.done'));
    });
  };
  const confirm = ({ id }: UnappliedRefund) => {
    runAt(status, async () => {
      try {
        const updated = await api.confirmUnappliedRefund(id);
        queryClient.setQueryData(apiKey(REFUND_RESTORE_URL), updated);
      } catch (error) {
        if (!isNoLongerAvailable(error)) throw error;
        await notice.refetch();
        return finished(t('kasl.commerceAdmin.restore.unapplied.gone'));
      }
      return finished(t('kasl.commerceAdmin.restore.unapplied.done'));
    });
  };
  return (
    <Section
      title={t(
        data.held ? 'kasl.commerceAdmin.restore.title' : 'kasl.commerceAdmin.restore.restTitle',
      )}
      headingRef={headingRef}
    >
      {data.held ? (
        <Held
          // 다시 복원했으면 새로 확인받는다
          key={data.detectedAt}
          notice={data}
          busy={busy}
          onRelease={release}
        />
      ) : (
        <State notice={data} />
      )}
      {data.unapplied.length > 0 && <Unapplied refunds={data.unapplied} onCheck={setChecking} />}
      <ActionStatus state={status.state} />
      <UnappliedDialog
        refund={checking}
        busy={busy}
        onClose={() => {
          setChecking(null);
        }}
        onConfirm={confirm}
      />
    </Section>
  );
}

/** 복원한 시각과 자동으로 확인한 결과 */
function State({ notice }: { notice: RestoreNotice }) {
  const t = useCommerceAdminT();
  const { time } = useShown();
  const { held, detectedAt, logUntil, releasedAt, releasedBy, matchedRefunds, stoppedRefunds } =
    notice;
  return (
    <>
      <Facts
        items={[
          [t('kasl.commerceAdmin.restore.detectedAt'), time(detectedAt)],
          held
            ? [
                t('kasl.commerceAdmin.restore.logUntil'),
                logUntil === null
                  ? t('kasl.commerceAdmin.restore.logUntil.none')
                  : t('kasl.commerceAdmin.restore.logUntil.value', { time: time(logUntil) }),
              ]
            : null,
          releasedAt === null || held
            ? null
            : [
                t('kasl.commerceAdmin.restore.releasedAt'),
                t('kasl.commerceAdmin.order.by', {
                  time: time(releasedAt),
                  actor: actorText(releasedBy, t),
                }),
              ],
          [
            t('kasl.commerceAdmin.restore.matched'),
            t('kasl.commerceAdmin.restore.matched.value', { count: matchedRefunds }),
          ],
          [
            t('kasl.commerceAdmin.restore.stopped'),
            stoppedRefunds === 0 ? (
              t('kasl.commerceAdmin.restore.stopped.none')
            ) : (
              <TextLink key="stopped" to={`${COMMERCE_REFUNDS_PATH}?filter=FAILED`}>
                {t('kasl.commerceAdmin.restore.stopped.show', { count: stoppedRefunds })}
              </TextLink>
            ),
          ],
        ]}
      />
      {stoppedRefunds > 0 && <p>{t('kasl.commerceAdmin.restore.stopped.how')}</p>}
    </>
  );
}

function Held({
  notice,
  busy,
  onRelease,
}: {
  notice: RestoreNotice;
  busy: boolean;
  onRelease: (detectedAt: string) => void;
}) {
  const t = useCommerceAdminT();
  const { time } = useShown();
  const canUpdate = useCan(`${COMMERCE_REFUNDS_MENU}:UPDATE`);
  const canSubscriptions = useCan(`${COMMERCE_SUBSCRIPTIONS_MENU}:VIEW`);
  const { source, detectedAt, lostSince, releasable } = notice;
  // 복원 뒤에 실행해야 하는 작업의 기록이 없다. 복원이 아니라 서버의 이전일 수도 있다
  const unsure = source !== 'REPLAY';
  const steps = [
    unsure ? t('kasl.commerceAdmin.restore.step.operator') : null,
    lostSince === null
      ? t('kasl.commerceAdmin.restore.step.compareSinceBackup', { to: time(detectedAt) })
      : t('kasl.commerceAdmin.restore.step.compare', {
          from: time(lostSince),
          to: time(detectedAt),
        }),
    t('kasl.commerceAdmin.restore.step.withdrawals'),
    t('kasl.commerceAdmin.restore.step.twice'),
    unsure ? t('kasl.commerceAdmin.restore.step.moved') : null,
  ].filter((step) => step !== null);
  return (
    <>
      <Notice tone="warning" title={t('kasl.commerceAdmin.restore.notice.title')}>
        <p>
          {t(`kasl.commerceAdmin.restore.source.${source ?? 'MARK'}`)}{' '}
          {t('kasl.commerceAdmin.restore.why')}
        </p>
        {unsure && <p>{t('kasl.commerceAdmin.restore.operator')}</p>}
      </Notice>
      <State notice={notice} />
      <h3 className="font-bold">{t('kasl.commerceAdmin.restore.steps')}</h3>
      <ol className="flex list-decimal flex-col gap-1 ps-6">
        {steps.map((step) => (
          <li key={step}>{step}</li>
        ))}
      </ol>
      {!releasable ? (
        <p>
          {t('kasl.commerceAdmin.restore.subscriptions')}{' '}
          {canSubscriptions && (
            <TextLink to={COMMERCE_SUBSCRIPTIONS_PATH}>
              {t('kasl.commerceAdmin.restore.subscriptions.link')}
            </TextLink>
          )}
        </p>
      ) : canUpdate ? (
        <RestoreConfirmForm
          label={t('kasl.commerceAdmin.restore.confirm')}
          help={t('kasl.commerceAdmin.restore.confirm.help')}
          required={t('kasl.commerceAdmin.restore.confirm.required')}
          submit={t('kasl.commerceAdmin.restore.release')}
          working={t('kasl.content.working')}
          busy={busy}
          onConfirm={() => {
            if (detectedAt !== null) onRelease(detectedAt);
          }}
        />
      ) : (
        <p>{t('kasl.commerceAdmin.restore.noPermission')}</p>
      )}
    </>
  );
}

/** 확인했음을 선택해야 끝낼 수 있는 폼. 정기 결제 화면의 보류 해제와 함께 사용한다 */
export function RestoreConfirmForm({
  label,
  help,
  required,
  submit,
  working,
  busy,
  onConfirm,
}: {
  label: string;
  help: string;
  /** 선택하지 않고 버튼을 눌렀을 때의 오류 */
  required: string;
  submit: string;
  working: string;
  busy: boolean;
  onConfirm: () => void;
}) {
  const [confirmed, setConfirmed] = useState(false);
  const [missing, setMissing] = useState(false);
  const checkbox = useRef<HTMLInputElement>(null);
  return (
    <AdminForm
      aria-label={submit}
      className="flex flex-col items-start gap-3"
      onSubmit={(event) => {
        event.preventDefault();
        if (busy) return;
        setMissing(!confirmed);
        if (confirmed) onConfirm();
        else checkbox.current?.focus();
      }}
    >
      <CheckboxField
        inputRef={checkbox}
        required
        label={label}
        help={help}
        error={missing ? required : undefined}
        value={confirmed}
        onChange={(value) => {
          setConfirmed(value);
          if (value) setMissing(false);
        }}
      />
      <Button type="submit" aria-disabled={busy ? true : undefined}>
        {submit}
      </Button>
      <p role="status">{busy ? working : ''}</p>
    </AdminForm>
  );
}

/** 백업한 뒤에 직접 환급한 기록 가운데 이 사이트의 결제에 반영하지 못한 것 */
function Unapplied({
  refunds,
  onCheck,
}: {
  refunds: readonly UnappliedRefund[];
  onCheck: (refund: UnappliedRefund) => void;
}) {
  const t = useCommerceAdminT();
  const { won, day } = useShown();
  const canUpdate = useCan(`${COMMERCE_REFUNDS_MENU}:UPDATE`);
  const columns: {
    id: string;
    header: string;
    rowHeader?: boolean;
    align?: 'end';
    nowrap?: boolean;
    cell: (refund: UnappliedRefund) => ReactNode;
  }[] = [
    {
      id: 'order',
      header: t('kasl.commerce.field.number'),
      rowHeader: true,
      // 열을 나누면 1280px 폭에서 [확인함] 버튼이 잘린다
      cell: (refund) => (
        <span className="flex flex-col">
          <span className="wrap-anywhere">{refund.orderNumber}</span>
          <span className="text-text-muted text-sm font-normal wrap-anywhere">
            {t('kasl.commerceAdmin.restore.unapplied.attemptRef.value', {
              number: refund.attemptRef,
            })}
          </span>
        </span>
      ),
    },
    {
      id: 'amount',
      header: t('kasl.commerceAdmin.restore.unapplied.amount'),
      align: 'end',
      nowrap: true,
      cell: (refund) => won(refund.amountWon),
    },
    {
      id: 'refundedOn',
      header: t('kasl.commerceAdmin.restore.unapplied.refundedOn'),
      nowrap: true,
      cell: (refund) => day(refund.refundedOn),
    },
    {
      id: 'reason',
      header: t('kasl.commerceAdmin.refund.reason'),
      cell: (refund) => t(`kasl.commerceAdmin.refund.reason.${refund.reason}`),
    },
    {
      id: 'state',
      header: t('kasl.commerceAdmin.field.status'),
      cell: (refund) => (
        <span className="flex flex-col items-start gap-1">
          <StatusBadge tone={refund.unapplied === 'WAITING' ? 'info' : 'warning'}>
            {t(`kasl.commerceAdmin.restore.unapplied.${refund.unapplied}`)}
          </StatusBadge>
          <span>{t(`kasl.commerceAdmin.restore.unapplied.${refund.unapplied}.help`)}</span>
        </span>
      ),
    },
  ];
  if (canUpdate && refunds.some((refund) => refund.unapplied !== 'WAITING')) {
    columns.push({
      id: 'check',
      header: t('kasl.commerceAdmin.restore.unapplied.action'),
      nowrap: true,
      cell: (refund) =>
        refund.unapplied === 'WAITING' ? null : (
          <Button
            aria-label={t('kasl.commerceAdmin.restore.unapplied.checkOf', {
              number: refund.orderNumber,
            })}
            onClick={() => {
              onCheck(refund);
            }}
          >
            {t('kasl.commerceAdmin.restore.unapplied.check')}
          </Button>
        ),
    });
  }
  return (
    <>
      <h3 className="font-bold">{t('kasl.commerceAdmin.restore.unapplied.title')}</h3>
      <p>{t('kasl.commerceAdmin.restore.unapplied.body')}</p>
      <DataTable
        caption={t('kasl.commerceAdmin.restore.unapplied.title')}
        captionHidden
        columns={columns}
        rows={refunds}
        getRowId={(refund) => String(refund.id)}
        getRowName={(refund) => refund.orderNumber}
      />
    </>
  );
}

function UnappliedDialog({
  refund,
  busy,
  onClose,
  onConfirm,
}: {
  refund: UnappliedRefund | null;
  busy: boolean;
  onClose: () => void;
  onConfirm: (refund: UnappliedRefund) => void;
}) {
  const t = useCommerceAdminT();
  const { won, day } = useShown();
  return (
    <ConfirmDialog
      open={refund !== null}
      title={t('kasl.commerceAdmin.restore.unapplied.confirm')}
      description={t('kasl.commerceAdmin.restore.unapplied.confirm.body')}
      confirmLabel={t('kasl.commerceAdmin.restore.unapplied.check')}
      busy={busy}
      onCancel={onClose}
      onConfirm={() => {
        if (refund !== null) onConfirm(refund);
      }}
    >
      <Facts
        items={[
          [t('kasl.commerce.field.number'), refund?.orderNumber],
          [t('kasl.commerceAdmin.restore.unapplied.attemptRef'), refund?.attemptRef],
          [t('kasl.commerceAdmin.restore.unapplied.amount'), won(refund?.amountWon ?? null)],
          [t('kasl.commerceAdmin.restore.unapplied.refundedOn'), day(refund?.refundedOn ?? null)],
        ]}
      />
    </ConfirmDialog>
  );
}
