import { useId, useRef } from 'react';
import { NumberField } from '../../admin/AdminForm.tsx';
import { Button } from '../../admin/Button.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import type { FormFieldBinding } from '../../headless/form.ts';
import { useCommerceAdminT } from './messages/index.ts';
import { amountError, useShown } from './parts.tsx';

type Translate = ReturnType<typeof useCommerceAdminT>;

/**
 * 환급할 금액의 검사: 정수이고, 남은 금액을 넘지 않고, 일부만 환급할 수 없는 결제이면 전액이어야 한다. 서버도 같은 값을 거부한다.
 */
export function refundAmountError(
  value: string,
  { min, leftWon, partiallyRefundable }: RefundLimits,
  won: (amount: number) => string,
  t: Translate,
): string | undefined {
  const invalid = amountError(value, min, t);
  if (invalid !== undefined) return invalid;
  if (Number(value) > leftWon) {
    return t('kasl.commerceAdmin.amount.tooMuch', { amount: won(leftWon) });
  }
  if (!partiallyRefundable && Number(value) > 0 && Number(value) < leftWon) {
    return t('kasl.commerceAdmin.amount.wholeOnly', { amount: won(leftWon) });
  }
  return undefined;
}

export interface RefundLimits {
  min: number;
  leftWon: number;
  /** 결제대행 업체가 일부만 환급할 수 있는지 */
  partiallyRefundable: boolean;
}

/** 환급할 금액. 남은 금액을 입력란의 설명으로 연결하고, [전액]은 남은 금액을 입력한다. 금액은 계산해 주지 않는다 */
export function AmountField({
  field,
  leftWon,
  help,
  note,
  fillAll = true,
}: {
  field: FormFieldBinding<string>;
  leftWon: number;
  help?: string;
  /** 남은 금액 앞에 함께 표시하고 입력란의 설명으로 연결하는 금액 */
  note?: string;
  /** 남은 금액을 입력하는 버튼. 일부만 환급하는 처리에서는 표시하지 않는다 */
  fillAll?: boolean;
}) {
  const t = useCommerceAdminT();
  const { won } = useShown();
  const leftId = useId();
  const rootRef = useRef<HTMLDivElement>(null);
  return (
    <div ref={rootRef} className="flex flex-col gap-2">
      <div id={leftId} className="font-bold">
        {note !== undefined && <p>{note}</p>}
        <p>{t('kasl.commerceAdmin.amount.left', { amount: won(leftWon) })}</p>
      </div>
      <NumberField
        {...field}
        label={t('kasl.commerceAdmin.amount')}
        {...(help === undefined ? {} : { help })}
        unit={t('kasl.commerceAdmin.unit.won')}
        width="md"
        maxDigits={12}
        describedBy={leftId}
        required
      />
      {fillAll && (
        <div>
          <Button
            onClick={() => {
              field.onChange(String(leftWon));
              announce(t('kasl.commerceAdmin.amount.filled', { amount: won(leftWon) }));
              // 버튼은 입력 이벤트를 내지 않는다. 폼이 입력한 것으로 알게(나가기 확인) 알린다
              rootRef.current?.dispatchEvent(new Event('input', { bubbles: true }));
            }}
          >
            {t('kasl.commerceAdmin.amount.all', { amount: won(leftWon) })}
          </Button>
        </div>
      )}
    </div>
  );
}
