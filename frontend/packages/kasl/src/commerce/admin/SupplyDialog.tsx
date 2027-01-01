import { useState } from 'react';
import { RadioGroupField } from '../../admin/AdminForm.tsx';
import { DateTimeField } from '../../admin/DateTimeField.tsx';
import { kstLocalInstant } from '../../admin/content/kst.ts';
import { FormDialog } from '../../admin/FormDialog.tsx';
import { type AdminOrderDetail, useCommerceAdminApi } from './api.ts';
import { useCommerceAdminT } from './messages/index.ts';
import { useProcessForm } from './parts.tsx';

const ALL_LINES = 'all';

interface SupplyValues {
  lineSeq: string;
  stage: '' | 'started' | 'completed';
  at: string;
}

/** 상품의 공급 기록. 물건은 발송과 받은 때, 용역과 디지털 콘텐츠는 제공의 시작과 끝을 기록한다 */
export function SupplyDialog({
  order,
  onClose,
  onDone,
  onFailed,
}: {
  order: AdminOrderDetail;
  onClose: () => void;
  onDone: (updated: AdminOrderDetail) => Promise<void>;
  onFailed: () => void;
}) {
  const t = useCommerceAdminT();
  const api = useCommerceAdminApi();
  const waiting = order.lines.filter((line) => line.suppliedAt === null);
  const single = waiting.length === 1 ? waiting[0] : undefined;
  const [opened] = useState(() => Date.now());
  const targets = (lineSeq: string) =>
    lineSeq === ALL_LINES ? waiting : waiting.filter((line) => String(line.seq) === lineSeq);
  const form = useProcessForm<SupplyValues>({
    initialValues: { lineSeq: single === undefined ? '' : String(single.seq), stage: '', at: '' },
    validate: ({ lineSeq, stage, at }) => {
      const instant = kstLocalInstant(at);
      return {
        ...(lineSeq === '' ? { lineSeq: t('kasl.commerceAdmin.supply.line.required') } : {}),
        ...(stage === '' ? { stage: t('kasl.commerceAdmin.supply.stage.required') } : {}),
        ...(instant === null
          ? { at: t('kasl.commerceAdmin.supply.at.required') }
          : Date.parse(instant) > Math.max(opened, Date.now())
            ? { at: t('kasl.commerceAdmin.supply.at.future') }
            : {}),
      };
    },
    save: async ({ lineSeq, stage, at }) => {
      await onDone(
        await api.supply(order.id, {
          lineSeq: lineSeq === ALL_LINES ? null : Number(lineSeq),
          completed: stage === 'completed',
          at: kstLocalInstant(at) ?? '',
        }),
      );
    },
    reloaded: true,
    onFailed,
  });
  const chosen = targets(form.values.lineSeq);
  const kinds = new Set((chosen.length === 0 ? waiting : chosen).map((line) => line.kind));
  const goods = kinds.has('GOODS');
  // 물건과 용역이 함께 있으면 두 가지를 모두 적은 이름을 사용한다
  const wording = goods ? (kinds.size === 1 ? 'GOODS' : 'MIXED') : 'SERVICE';
  const started = chosen.length > 0 && chosen.every((line) => line.supplyStartedAt !== null);
  const lineField = form.field('lineSeq');
  const stageField = form.field('stage');
  const { name: _name, ...at } = form.field('at');
  return (
    <FormDialog
      title={t('kasl.commerceAdmin.supply.title')}
      description={t('kasl.commerceAdmin.supply.body')}
      submitLabel={t('kasl.commerceAdmin.supply.submit')}
      busy={form.submitting}
      onSubmit={form.handleSubmit}
      onClose={onClose}
    >
      {single === undefined && (
        <RadioGroupField
          {...lineField}
          onChange={(value) => {
            lineField.onChange(value);
            // 상품마다 선택할 수 있는 단계가 다르다
            if (targets(value).every((line) => line.supplyStartedAt !== null)) {
              if (form.values.stage === 'started') stageField.onChange('');
            }
          }}
          label={t('kasl.commerceAdmin.supply.line')}
          required
          options={[
            { value: ALL_LINES, label: t('kasl.commerceAdmin.supply.line.all') },
            ...waiting.map((line) => ({ value: String(line.seq), label: line.name })),
          ]}
        />
      )}
      <RadioGroupField
        {...stageField}
        onChange={(value) => {
          stageField.onChange(value as SupplyValues['stage']);
        }}
        label={t('kasl.commerceAdmin.supply.stage')}
        required
        options={(started ? (['completed'] as const) : (['started', 'completed'] as const)).map(
          (value) => ({
            value,
            label: t(`kasl.commerceAdmin.supply.stage.${value}.${wording}`),
          }),
        )}
      />
      <DateTimeField
        {...at}
        label={t('kasl.commerceAdmin.supply.at')}
        help={t('kasl.commerceAdmin.supply.at.help')}
        required
        nowButton
      />
    </FormDialog>
  );
}
