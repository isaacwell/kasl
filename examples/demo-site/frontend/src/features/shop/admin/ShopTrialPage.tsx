import {
  ActionStatus,
  AdminForm,
  Button,
  CheckboxField,
  ErrorState,
  LoadingState,
  PageHeader,
  RadioGroupField,
  useActionStatus,
  useAuth,
  useCan,
} from '@isaacwell/kasl/admin';
import { apiKey, isLoadFailed } from '@isaacwell/kasl/api';
import { useT } from '@isaacwell/kasl/headless';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { shopAdminI18n } from './messages.ts';
import type { ShopOrderTrial } from '../api.ts';
import { SHOP_TRIAL_URL } from './api.ts';

const STAGES = ['NONE', 'CONFIRM', 'PAYMENT_APPROVAL'] as const;
type Stage = (typeof STAGES)[number];

/** 주문 처리 예약 (`/shop-trial`). 주문 한 건에 적용되면 서버가 예약을 해제하므로 화면을 열 때마다 다시 받는다 */
export function ShopTrialPage() {
  const t = useT(shopAdminI18n);
  const { client } = useAuth();
  const queryClient = useQueryClient();
  const canUpdate = useCan('shop-trial:UPDATE');
  const status = useActionStatus();
  // 변경하지 않은 항목은 서버의 값을 표시한다
  const [edited, setEdited] = useState<{ fail?: boolean; stage?: Stage }>({});
  const [saving, setSaving] = useState(false);
  const trial = useQuery({
    queryKey: apiKey(SHOP_TRIAL_URL),
    queryFn: ({ signal }) => client.get<ShopOrderTrial>(SHOP_TRIAL_URL, { signal }),
    staleTime: 0,
  });
  if (trial.isPending) return <LoadingState />;
  if (isLoadFailed(trial)) {
    return <ErrorState error={trial.error} onRetry={() => void trial.refetch()} />;
  }
  const fail = edited.fail ?? trial.data.failNextConfirmation;
  const stage = edited.stage ?? trial.data.refuseNextAt ?? 'NONE';
  const save = async () => {
    if (saving || !canUpdate) return;
    setSaving(true);
    status.start();
    try {
      const next = await client.put<ShopOrderTrial>(SHOP_TRIAL_URL, {
        failNextConfirmation: fail,
        refuseNextAt: stage === 'NONE' ? null : stage,
      } satisfies ShopOrderTrial);
      queryClient.setQueryData(apiKey(SHOP_TRIAL_URL), next);
      setEdited({});
      status.finish(t('site.shop.admin.trial.saved'));
    } catch (error) {
      status.fail(error);
    } finally {
      setSaving(false);
    }
  };
  return (
    <>
      <PageHeader
        title={t('site.shop.admin.trial.title')}
        description={t('site.shop.admin.trial.description')}
      />
      <AdminForm
        onSubmit={(event) => {
          event.preventDefault();
          void save();
        }}
      >
        <CheckboxField
          label={t('site.shop.admin.trial.fail')}
          help={t('site.shop.admin.trial.fail.help')}
          value={fail}
          onChange={(value) => {
            setEdited((current) => ({ ...current, fail: value }));
            status.markDirty();
          }}
        />
        <RadioGroupField
          label={t('site.shop.admin.trial.refuse')}
          help={t('site.shop.admin.trial.refuse.help')}
          name="refuseNextAt"
          value={stage}
          onChange={(value) => {
            setEdited((current) => ({ ...current, stage: value as Stage }));
            status.markDirty();
          }}
          options={STAGES.map((value) => ({
            value,
            label: t(`site.shop.admin.trial.refuse.${value}`),
          }))}
        />
        {canUpdate && (
          <div>
            <Button type="submit" variant="primary" aria-disabled={saving ? true : undefined}>
              {t('site.shop.admin.trial.save')}
            </Button>
          </div>
        )}
        <ActionStatus state={status.state} />
      </AdminForm>
    </>
  );
}
