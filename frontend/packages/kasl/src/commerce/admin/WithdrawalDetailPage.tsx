import { useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { ActionStatus, useActionStatus } from '../../admin/ActionStatus.tsx';
import { ConfirmDialog } from '../../admin/AdminDialog.tsx';
import { TextField } from '../../admin/AdminForm.tsx';
import { ADMIN_MAIN_ID } from '../../admin/AdminLayout.tsx';
import { useCan } from '../../admin/auth/AuthProvider.tsx';
import { Button, LinkButton, TextLink } from '../../admin/Button.tsx';
import { DataTable, type DataTableColumn } from '../../admin/DataTable.tsx';
import { FormDialog } from '../../admin/FormDialog.tsx';
import { LeaveGuardScope } from '../../admin/LeaveGuardScope.tsx';
import { useManageAction } from '../../admin/manage/actions.ts';
import { Notice } from '../../admin/Notice.tsx';
import { PageHeader } from '../../admin/parts.tsx';
import { PersonalDataNotice } from '../../admin/PersonalDataNotice.tsx';
import { apiKey } from '../../api/query.ts';
import { useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import { formatNumber, isoDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import type { WithdrawalItem } from '../api.ts';
import { itemName } from '../withdrawal-items.tsx';
import {
  ADMIN_WITHDRAWALS_URL,
  type AdminWithdrawalDetail,
  COMMERCE_ORDERS_MENU,
  COMMERCE_REFUNDS_MENU,
  COMMERCE_WITHDRAWALS_PATH,
  adminWithdrawalUrl,
  commerceOrderPath,
  commerceWithdrawalProcessPath,
  useCommerceAdminApi,
} from './api.ts';
import { useCommerceAdminT } from './messages/index.ts';
import {
  DelayInterestNotice,
  Facts,
  Section,
  WithdrawalStatusBadge,
  actorText,
  useProcessForm,
  useRefundColumns,
  useShown,
} from './parts.tsx';
import { entry, pastDateError } from './RefundDialogs.tsx';
import {
  WithdrawalReference,
  WithdrawalScreen,
  basisText,
  shortfallText,
  useWithdrawalOrder,
} from './withdrawal-parts.tsx';

/** 청약철회 상세(`/commerce-refunds/withdrawals/:id`, 메뉴 `commerce-refunds`) */
export function CommerceWithdrawalDetailPage() {
  return (
    <WithdrawalScreen>
      {(withdrawal, reload) => (
        <LeaveGuardScope>
          <Detail key={withdrawal.summary.id} withdrawal={withdrawal} reload={reload} />
        </LeaveGuardScope>
      )}
    </WithdrawalScreen>
  );
}

function Detail({
  withdrawal,
  reload,
}: {
  withdrawal: AdminWithdrawalDetail;
  reload: () => Promise<unknown>;
}) {
  const t = useCommerceAdminT();
  const api = useCommerceAdminApi();
  const queryClient = useQueryClient();
  const { won, day, time } = useShown();
  const { summary } = withdrawal;
  const canUpdate = useCan(`${COMMERCE_REFUNDS_MENU}:UPDATE`);
  const canViewOrder = useCan(`${COMMERCE_ORDERS_MENU}:VIEW`);
  const order = useWithdrawalOrder(summary.orderId);
  const refundColumns = useRefundColumns(false);
  const [opened, setOpened] = useState<'returned' | 'redeliver' | null>(null);
  const status = useActionStatus();
  const { busy, runAt } = useManageAction({ onConflict: reload });
  const [actionsRef, focusActions] = useRemovedRowFocus<HTMLHeadingElement>(ADMIN_MAIN_ID);
  const close = () => {
    setOpened(null);
  };
  const finished = async (message: string, updated: AdminWithdrawalDetail) => {
    queryClient.setQueryData(apiKey(adminWithdrawalUrl(summary.id)), updated);
    await queryClient.invalidateQueries({
      predicate: ({ queryKey: [url] }) =>
        typeof url === 'string' && url.startsWith(`${ADMIN_WITHDRAWALS_URL}?`),
      refetchType: 'none',
    });
    setOpened(null);
    focusActions();
    status.finish(message);
  };
  const waiting = summary.status === 'REQUESTED';
  // 물건은 돌려받은 날부터 환급 기한을 계산한다(전자상거래법 제18조 제2항 제1호)
  const goods = summary.refundDueRule !== 'FROM_DECLARATION';
  const returnable =
    goods &&
    summary.returnedOn === null &&
    summary.closedAt === null &&
    (waiting || summary.status === 'ACCEPTED');
  return (
    <>
      <PageHeader
        title={t('kasl.commerceAdmin.withdrawal.heading', { number: summary.orderNumber })}
        parent={{
          to: COMMERCE_WITHDRAWALS_PATH,
          label: t('kasl.commerceAdmin.withdrawals.title'),
        }}
      />
      <PersonalDataNotice />
      {summary.deliveryFailed && (
        <div className="mb-6">
          <Notice tone="danger" title={t('kasl.commerceAdmin.withdrawal.flag.delivery')}>
            <p>{t('kasl.commerceAdmin.withdrawal.delivery.body')}</p>
            <p className="wrap-anywhere">
              {t('kasl.commerceAdmin.withdrawal.delivery.error', {
                time: time(withdrawal.deliveryFailedAt),
                error: withdrawal.deliveryError ?? t('kasl.commerceAdmin.none'),
              })}
            </p>
          </Notice>
        </div>
      )}

      <Section title={t('kasl.commerceAdmin.withdrawal.actions')} headingRef={actionsRef}>
        {waiting && <p>{t('kasl.commerceAdmin.withdrawal.actions.body')}</p>}
        {!canUpdate ? (
          <p>{t('kasl.commerceAdmin.order.noPermission')}</p>
        ) : !waiting && !returnable && !summary.deliveryFailed ? (
          <p>{t('kasl.commerceAdmin.withdrawal.noActions')}</p>
        ) : (
          <div className="flex flex-wrap gap-2">
            {waiting && (
              <LinkButton to={commerceWithdrawalProcessPath(summary.id)}>
                {t('kasl.commerceAdmin.process.title')}
              </LinkButton>
            )}
            {returnable && (
              <Button
                onClick={() => {
                  setOpened('returned');
                }}
              >
                {t('kasl.commerceAdmin.returned.title')}
              </Button>
            )}
            {summary.deliveryFailed && (
              <Button
                onClick={() => {
                  setOpened('redeliver');
                }}
              >
                {t('kasl.commerceAdmin.redeliver.title')}
              </Button>
            )}
          </div>
        )}
        <p role="status">{busy ? t('kasl.content.working') : ''}</p>
        <ActionStatus state={status.state} />
      </Section>

      <Section title={t('kasl.commerceAdmin.withdrawal.section')}>
        <Facts
          items={[
            [
              t('kasl.commerce.field.number'),
              canViewOrder ? (
                <TextLink key="order" to={commerceOrderPath(summary.orderId)}>
                  {summary.orderNumber}
                </TextLink>
              ) : (
                summary.orderNumber
              ),
            ],
            [
              t('kasl.commerceAdmin.field.status'),
              <WithdrawalStatusBadge
                key="status"
                status={summary.status}
                partlyRejected={summary.partlyRejected}
              />,
            ],
            [
              t('kasl.commerce.withdrawal.ground'),
              t(`kasl.commerceAdmin.withdrawal.ground.${summary.ground}`),
            ],
            withdrawal.knownOn === null
              ? null
              : [t('kasl.commerceAdmin.withdrawal.knownOn'), day(withdrawal.knownOn)],
            [
              t('kasl.commerceAdmin.withdrawal.detail'),
              withdrawal.detail ?? t('kasl.commerceAdmin.withdrawal.noDetail'),
            ],
            [
              t('kasl.commerceAdmin.withdrawal.channel'),
              t(`kasl.commerceAdmin.withdrawal.channel.${summary.channel}`),
            ],
            [
              t('kasl.commerceAdmin.withdrawal.receivedAt'),
              t('kasl.commerceAdmin.order.by', {
                time: time(summary.receivedAt),
                actor: actorText(withdrawal.registeredBy, t),
              }),
            ],
            withdrawal.contactName === null
              ? null
              : [t('kasl.commerceAdmin.withdrawal.contactName'), withdrawal.contactName],
            withdrawal.contactEmail === null
              ? null
              : [t('kasl.commerceAdmin.withdrawal.contactEmail'), withdrawal.contactEmail],
            goods
              ? [
                  t('kasl.commerceAdmin.withdrawal.returnedOn'),
                  summary.returnedOn === null
                    ? t('kasl.commerceAdmin.withdrawal.notReturned')
                    : day(summary.returnedOn),
                ]
              : null,
          ]}
        />
        <ItemTable withdrawal={withdrawal} />
      </Section>

      {withdrawal.decidedAt !== null && (
        <Section title={t('kasl.commerceAdmin.withdrawal.decision')}>
          <Facts
            items={[
              [
                t('kasl.commerceAdmin.withdrawal.decidedAt'),
                t('kasl.commerceAdmin.order.by', {
                  time: time(withdrawal.decidedAt),
                  actor: actorText(withdrawal.decidedBy, t),
                }),
              ],
              withdrawal.acceptedGround === null
                ? null
                : [
                    t('kasl.commerceAdmin.withdrawal.acceptedGround'),
                    t(`kasl.commerceAdmin.withdrawal.ground.${withdrawal.acceptedGround}`),
                  ],
              withdrawal.acceptedGroundReason === null
                ? null
                : [
                    t('kasl.commerceAdmin.withdrawal.acceptedGroundReason'),
                    withdrawal.acceptedGroundReason,
                  ],
              withdrawal.acceptedRefundWon === null
                ? null
                : [
                    t('kasl.commerceAdmin.withdrawal.acceptedRefund'),
                    won(withdrawal.acceptedRefundWon),
                  ],
              withdrawal.shortfallBasis === null
                ? null
                : [
                    t('kasl.commerceAdmin.accept.shortfall'),
                    shortfallText(withdrawal.shortfallBasis, t),
                  ],
              withdrawal.shortfallReason === null
                ? null
                : [t('kasl.commerceAdmin.accept.shortfallReason'), withdrawal.shortfallReason],
            ]}
          />
        </Section>
      )}

      <WithdrawalReference withdrawal={withdrawal} order={order} />

      <Section title={t('kasl.commerceAdmin.refunds.title')}>
        <DelayInterestNotice refunds={withdrawal.refunds} />
        <DataTable
          caption={t('kasl.commerceAdmin.refunds.title')}
          captionHidden
          empty={t('kasl.commerceAdmin.withdrawal.refunds.empty')}
          columns={refundColumns}
          rows={withdrawal.refunds}
          getRowId={(refund) => String(refund.id)}
          getRowName={(refund) => time(refund.requestedAt)}
        />
      </Section>

      {opened === 'returned' && (
        <ReturnedDialog
          withdrawal={withdrawal}
          onClose={close}
          onFailed={() => void reload()}
          onDone={(updated) => finished(t('kasl.commerceAdmin.returned.done'), updated)}
        />
      )}
      <ConfirmDialog
        open={opened === 'redeliver'}
        title={t('kasl.commerceAdmin.redeliver.title')}
        description={t('kasl.commerceAdmin.redeliver.body')}
        confirmLabel={t('kasl.commerceAdmin.redeliver.title')}
        busy={busy}
        onCancel={close}
        onConfirm={() => {
          runAt(status, async () => {
            try {
              await finished(
                t('kasl.commerceAdmin.redeliver.done'),
                await api.redeliver(summary.id),
              );
            } catch (error) {
              await reload();
              throw error;
            }
            return null;
          });
        }}
      />
    </>
  );
}

interface DialogProps {
  withdrawal: AdminWithdrawalDetail;
  onClose: () => void;
  onDone: (updated: AdminWithdrawalDetail) => Promise<void>;
  onFailed: () => void;
}

/** 청약철회한 상품. 처리했으면 상품마다 수락한 수량과 거절한 수량, 구매자에게 알린 근거와 이유를 함께 표시한다 */
function ItemTable({ withdrawal }: { withdrawal: AdminWithdrawalDetail }) {
  const t = useCommerceAdminT();
  const locale = useLocale();
  const { won, none } = useShown();
  const { status } = withdrawal.summary;
  const decided = status === 'ACCEPTED' || status === 'REJECTED';
  const columns: DataTableColumn<WithdrawalItem>[] = [
    {
      id: 'name',
      header: t('kasl.commerceAdmin.line.name'),
      rowHeader: true,
      cell: itemName,
    },
    {
      id: 'price',
      header: t('kasl.commerce.lines.unitPrice'),
      align: 'end',
      nowrap: true,
      cell: (item) => won(item.unitPriceWon),
    },
    {
      id: 'requested',
      header: t('kasl.commerceAdmin.withdrawal.item.requested'),
      align: 'end',
      cell: (item) => formatNumber(item.quantity, locale),
    },
  ];
  const results: DataTableColumn<WithdrawalItem>[] = [
    {
      id: 'accepted',
      header: t('kasl.commerceAdmin.withdrawal.item.accepted'),
      align: 'end',
      cell: (item) => formatNumber(item.acceptedQuantity, locale),
    },
    {
      id: 'rejected',
      header: t('kasl.commerceAdmin.withdrawal.item.rejected'),
      align: 'end',
      cell: (item) => formatNumber(item.rejectedQuantity, locale),
    },
    {
      id: 'reason',
      header: t('kasl.commerceAdmin.withdrawal.item.reason'),
      cell: (item) =>
        item.rejectionBasis === null ? (
          none
        ) : (
          <span className="flex min-w-60 flex-col gap-1">
            <span>{basisText(item.rejectionBasis, t)}</span>
            <span className="whitespace-pre-line">{item.rejectionReason}</span>
            {item.ordinaryRejectionBasis !== null && (
              <>
                <span>
                  {t('kasl.commerceAdmin.withdrawal.item.ordinary', {
                    basis: basisText(item.ordinaryRejectionBasis, t),
                  })}
                </span>
                <span className="whitespace-pre-line">{item.ordinaryRejectionReason}</span>
              </>
            )}
          </span>
        ),
    },
  ];
  return (
    <DataTable
      caption={t('kasl.commerceAdmin.withdrawal.items')}
      columns={decided ? [...columns, ...results] : columns}
      rows={withdrawal.items.map(({ item }) => item)}
      getRowId={(item) => String(item.lineSeq)}
      getRowName={itemName}
    />
  );
}

/** 판매자가 물건을 돌려받은 날의 기록. 물건의 환급 기한은 이날부터 계산한다 */
function ReturnedDialog({ withdrawal, onClose, onDone, onFailed }: DialogProps) {
  const t = useCommerceAdminT();
  const api = useCommerceAdminApi();
  const [today] = useState(() => isoDate(Date.now()));
  const form = useProcessForm<{ returnedOn: string }>({
    initialValues: { returnedOn: '' },
    validate: ({ returnedOn }) => entry('returnedOn', pastDateError(returnedOn, today, t)),
    save: async ({ returnedOn }) => {
      await onDone(await api.recordReturned(withdrawal.summary.id, returnedOn));
    },
    reloaded: true,
    onFailed,
  });
  return (
    <FormDialog
      title={t('kasl.commerceAdmin.returned.title')}
      description={t('kasl.commerceAdmin.returned.body')}
      submitLabel={t('kasl.commerceAdmin.returned.submit')}
      busy={form.submitting}
      onSubmit={form.handleSubmit}
      onClose={onClose}
    >
      <TextField
        {...form.field('returnedOn')}
        type="date"
        width="md"
        autoComplete="off"
        label={t('kasl.commerceAdmin.withdrawal.returnedOn')}
        help={t('kasl.commerceAdmin.returned.help')}
        max={today}
        required
      />
    </FormDialog>
  );
}
