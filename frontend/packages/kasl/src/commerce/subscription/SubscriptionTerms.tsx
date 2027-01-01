import { formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import type { OrderRecurring } from '../api.ts';
import { type Fact, Facts, Section, useDay, useWon } from '../parts.tsx';
import { useSubscriptionT } from './messages/index.ts';

/** 주문 확인의 정기 결제 조건: 주기, 이번 금액과 그 뒤의 금액, 다음 결제일과 정상 금액의 결제일, 할인·무료가 끝날 때의 동의, 해지의 방법과 효과 */
export function SubscriptionTerms({
  recurring,
  totalWon,
}: {
  recurring: OrderRecurring;
  totalWon: number;
}) {
  const t = useSubscriptionT();
  const won = useWon();
  const count = recurring.introCycles;
  const charges = useCharges(recurring, totalWon);
  return (
    <Section title={t('kasl.commerce.recurring.title')}>
      <Facts
        items={[
          [
            t('kasl.subscription.field.cycle'),
            t(`kasl.commerce.recurring.cycle.${recurring.cycleUnit}`, {
              count: recurring.cycleCount,
            }),
          ],
          [t('kasl.subscription.terms.first'), won(totalWon)],
          ...charges,
          [
            count > 0
              ? t('kasl.subscription.terms.afterIntro', { count })
              : t('kasl.subscription.terms.regular'),
            won(recurring.regularPriceWon),
          ],
        ]}
      />
      <ul className="flex list-disc flex-col gap-1 ps-6">
        <li>{t('kasl.subscription.terms.auto')}</li>
        {count > 0 && (
          <li>{t(`kasl.subscription.terms.intro.${recurring.withoutConsent}`, { count })}</li>
        )}
        <li>
          {t(
            recurring.cancellationChoices.includes('PERIOD_END')
              ? 'kasl.subscription.terms.cancel.both'
              : 'kasl.subscription.terms.cancel.refund',
          )}
        </li>
      </ul>
    </Section>
  );
}

/**
 * 다음 결제일과 정상 금액의 결제일. `nextChargeOn`은 2회차의 날이므로, 무료 기간이 2회차까지 이어지면 결제하지 않는 날이다. 그때는 결제하지 않는
 * 회차의 수와 처음 결제하는 날만 표시한다.
 */
function useCharges(recurring: OrderRecurring, totalWon: number): (Fact | null)[] {
  const t = useSubscriptionT();
  const locale = useLocale();
  const day = useDay();
  const { introCycles, nextChargeOn, regularChargeOn, regularPriceWon } = recurring;
  if (nextChargeOn === null) return [];
  const charge = (date: string, won: number) =>
    t('kasl.subscription.terms.nextChargeValue', {
      date: day(date),
      amount: formatNumber(won, locale),
    });
  if (introCycles < 2 || regularChargeOn === null) {
    return [[t('kasl.subscription.terms.nextCharge'), charge(nextChargeOn, regularPriceWon)]];
  }
  if (totalWon === 0) {
    return [
      [
        t('kasl.subscription.terms.free'),
        t('kasl.subscription.terms.freeValue', { count: introCycles }),
      ],
      [t('kasl.subscription.terms.firstCharge'), charge(regularChargeOn, regularPriceWon)],
    ];
  }
  return [
    [t('kasl.subscription.terms.nextCharge'), charge(nextChargeOn, totalWon)],
    [t('kasl.subscription.terms.regularCharge'), charge(regularChargeOn, regularPriceWon)],
  ];
}
