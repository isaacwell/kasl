import { useId } from 'react';
import { type FormErrors, type FormState } from '../headless/form.ts';
import { numberErrorText, numberRangeText } from '../headless/number.ts';
import { formatNumber } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { CheckboxField, CheckboxGroupError } from '../ui/form.tsx';
import { NumberField } from '../ui/NumberField.tsx';
import type { OrderReturnCost, WithdrawalQuantity } from './api.ts';
import type { useCommerceT } from './messages/index.ts';

/* 청약철회할 상품과 수량의 선택, 반환 비용의 문구. 구매자의 신청 화면과 관리자의 등록 화면이 함께 사용한다 */

type Translate = ReturnType<typeof useCommerceT>;

/** 청약철회할 수 있는 상품 */
export interface WithdrawalChoice {
  /** 폼의 값을 구분하는 이름. 주문을 바꿀 수 있는 폼에서는 주문마다 다르게 준다 */
  key: string;
  lineSeq: number;
  /** 화면에 표시하는 상품의 이름(`itemName`) */
  name: string;
  /** 청약철회할 수 있는 최대 수량 */
  max: number;
}

/** 폼의 값. 값이 없는 상품은 전체를 선택한 것으로 본다: 처음에는 청약철회할 수 있는 상품을 모두 선택한다 */
export interface WithdrawalItemValues {
  [take: `take:${string}`]: boolean;
  [quantity: `quantity:${string}`]: string;
}

/** 이름이 같고 선택 사항만 다른 상품을 구분한다 */
export function itemName({ name, option }: { name: string; option: string | null }): string {
  return option === null ? name : `${name} (${option})`;
}

/** 상품이 하나이고 수량이 1이면 선택할 것이 없다 */
export function asksItems(choices: readonly WithdrawalChoice[]): boolean {
  return choices.length > 1 || choices.some(({ max }) => max > 1);
}

const taken = (
  values: WithdrawalItemValues,
  { key }: WithdrawalChoice,
  choices: readonly WithdrawalChoice[],
) => choices.length === 1 || (values[`take:${key}`] ?? true);

const quantityOf = (values: WithdrawalItemValues, { key, max }: WithdrawalChoice) =>
  max === 1 ? '1' : (values[`quantity:${key}`] ?? String(max));

export function selectedItems(
  values: WithdrawalItemValues,
  choices: readonly WithdrawalChoice[],
): WithdrawalQuantity[] {
  return choices
    .filter((choice) => taken(values, choice, choices))
    .map((choice) => ({ lineSeq: choice.lineSeq, quantity: Number(quantityOf(values, choice)) }));
}

/** 상품을 하나도 선택하지 않았거나 수량이 범위를 벗어난 오류 */
export function itemErrors(
  values: WithdrawalItemValues,
  choices: readonly WithdrawalChoice[],
  t: Translate,
  locale: string,
): FormErrors<WithdrawalItemValues> {
  const [first] = choices;
  const selected = choices.filter((choice) => taken(values, choice, choices));
  if (first !== undefined && selected.length === 0) {
    return { [`take:${first.key}`]: t('kasl.commerce.withdrawal.items.required') };
  }
  return Object.fromEntries(
    selected.flatMap((choice): [string, string][] => {
      const value = quantityOf(values, choice);
      const error =
        value === ''
          ? t('kasl.commerce.withdrawal.items.quantityRequired')
          : numberErrorText(value, { min: 1, max: choice.max }, locale);
      return error === undefined ? [] : [[`quantity:${choice.key}`, error]];
    }),
  );
}

/** 상품의 확인란과, 선택한 상품의 수량. 상품이 하나이면 수량만 입력한다 */
export function WithdrawalItemFields({
  form,
  choices,
  legend,
  help,
  t,
}: {
  form: Pick<FormState<WithdrawalItemValues>, 'field' | 'values'>;
  choices: readonly WithdrawalChoice[];
  legend: string;
  /** 왜 묻는지 */
  help: string;
  t: Translate;
}) {
  const locale = useLocale();
  const errorId = useId();
  const [first] = choices;
  if (first === undefined || !asksItems(choices)) return null;
  const { values } = form;
  const none = !choices.some((choice) => taken(values, choice, choices));
  // 다른 상품을 선택해도 오류가 사라지도록, 하나도 선택하지 않은 동안에만 표시한다
  const error = none ? form.field(`take:${first.key}`).error : undefined;
  return (
    <fieldset className="flex min-w-0 flex-col gap-3" data-kasl-withdrawal-items="">
      <legend className="mb-1 font-bold">{legend}</legend>
      <p>{help}</p>
      {choices.map((choice, index) => {
        const selected = taken(values, choice, choices);
        return (
          <div key={choice.key} className="flex flex-col gap-2">
            {choices.length > 1 && (
              <CheckboxField
                {...form.field(`take:${choice.key}`)}
                value={selected}
                label={choice.name}
                error={error}
                errorAt={errorId}
                announceError={index === 0}
                {...(choice.max > 1
                  ? {
                      help: t('kasl.commerce.withdrawal.items.available', {
                        count: formatNumber(choice.max, locale),
                      }),
                    }
                  : {})}
              />
            )}
            {selected && choice.max > 1 && (
              <NumberField
                {...form.field(`quantity:${choice.key}`)}
                value={quantityOf(values, choice)}
                label={t('kasl.commerce.withdrawal.items.quantity', { name: choice.name })}
                help={numberRangeText({ min: 1, max: choice.max }, locale)}
                unit={t('kasl.commerce.withdrawal.items.unit')}
                width="md"
                maxDigits={6}
                required
              />
            )}
          </div>
        );
      })}
      <CheckboxGroupError id={errorId} error={error} />
    </fieldset>
  );
}

/** 단순 변심으로 청약철회를 할 때 물건을 돌려보내는 비용을 누가 얼마나 부담하는지. 판매자가 주문할 때 표시한 내용이다 */
export function returnCostText(cost: OrderReturnCost, t: Translate, locale: string): string {
  if (cost.kind === 'SELLER') return t('kasl.commerce.returnCost.SELLER');
  if (cost.kind === 'BUYER_AMOUNT' && cost.amountWon !== null) {
    return t('kasl.commerce.returnCost.BUYER_AMOUNT', {
      amount: formatNumber(cost.amountWon, locale),
    });
  }
  return t('kasl.commerce.returnCost.BUYER_METHOD', { method: cost.method ?? '' });
}
