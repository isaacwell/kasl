import { useMemo, useState } from 'react';
import { useParams } from 'react-router';
import { hasProblemCode } from '../../api/errors.ts';
import { useHeadingFocus } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { useApiUrl } from '../../routing/RouterShell.tsx';
import { PageTitle, subtleButtonClass } from '../../site-ui/parts.tsx';
import { Notice } from '../../ui/Alert.tsx';
import {
  type CommercePageProps,
  Facts,
  Section,
  SellerHelp,
  mutedClass,
  pageClass,
  sectionTitleClass,
  useDay,
  useWon,
} from '../parts.tsx';
import { type MyPriceChange, type MySubscriptionDetail, createSubscriptionApi } from './api.ts';
import { useSubscriptionT } from './messages/index.ts';
import {
  FailureArea,
  LeavingNote,
  MethodFailure,
  ToSubscription,
  useAction,
  useSubscription,
} from './parts.tsx';

/**
 * 금액 변경의 동의(`/orders/subscriptions/:id/price-change`). 판매자는 구매자가 동의한 경우에만 변경한 금액으로 결제한다.
 *
 * - 동의하는 내용은 서버가 내려 준 글을 그대로 표시하고, 표시한 글의 해시를 함께 보낸다. 사이에 변경되었으면 다시 표시하고 다시 응답받는다.
 * - 두 응답은 같은 크기와 모양의 버튼이고 미리 선택하지 않는다. 화면을 닫으면 아무것도 보내지 않는다.
 */
export function SubscriptionPricePage(page: CommercePageProps) {
  const { id = '' } = useParams();
  const t = useSubscriptionT();
  const subscription = useSubscription(id, page);
  if (subscription.data === undefined) return subscription.view;
  const { data } = subscription;
  return (
    <div className={pageClass} data-kasl-subscription-price={data.priceChange?.status ?? ''}>
      <PageTitle>{t('kasl.subscription.price.title')}</PageTitle>
      {data.priceChange === null ? (
        <Notice tone="info" title={t('kasl.subscription.price.none.title')}>
          {t('kasl.subscription.price.none.body')}
        </Notice>
      ) : (
        <Change detail={data} change={data.priceChange} page={page} reload={subscription.refetch} />
      )}
      <SellerHelp />
      <ToSubscription id={data.summary.id} />
    </div>
  );
}

function Change({
  detail,
  change,
  page,
  reload,
}: {
  detail: MySubscriptionDetail;
  change: MyPriceChange;
  page: CommercePageProps;
  reload: () => Promise<unknown>;
}) {
  const t = useSubscriptionT();
  const day = useDay();
  const won = useWon();
  const apiUrl = useApiUrl();
  const subscriptions = useMemo(
    () => createSubscriptionApi(page.client, apiUrl),
    [page.client, apiUrl],
  );
  const { id, name } = detail.summary;
  const [renewed, setRenewed] = useState(false);
  const [headingRef, focusHeading] = useHeadingFocus();
  const action = useAction(() => void reload());
  const date = day(change.appliesOn);
  const pending = change.status === 'PENDING';

  const answer = (value: 'consent' | 'decline') => {
    action.run(async () => {
      try {
        const result = await subscriptions.answerPriceChange(id, value, change.textHash);
        if (result.launchPath !== null) return result.launchPath;
        setRenewed(false);
        await reload();
        focusHeading();
        announce(
          t(
            value === 'consent'
              ? 'kasl.subscription.price.done.CONSENTED'
              : 'kasl.subscription.price.done.DECLINED',
          ),
        );
        return null;
      } catch (error) {
        await reload();
        if (!hasProblemCode(error, 'notices-changed')) throw error;
        setRenewed(true);
        announce(t('kasl.subscription.price.changed'), 'assertive');
        return null;
      }
    });
  };
  const disabled = action.busy ? true : undefined;
  return (
    <>
      <Facts
        items={[
          [t('kasl.subscription.field.name'), name],
          [t('kasl.subscription.price.current'), won(change.currentPriceWon)],
          [t('kasl.subscription.price.next'), won(change.newPriceWon)],
          [t('kasl.subscription.price.appliesOn'), date],
          change.respondBy !== null
            ? [t('kasl.subscription.price.respondBy'), day(change.respondBy)]
            : null,
        ]}
      />
      <Section title={t('kasl.subscription.price.text')}>
        {renewed && <Notice tone="warning">{t('kasl.subscription.price.changed')}</Notice>}
        <p className="whitespace-pre-line" data-kasl-consent-text="">
          {change.text}
        </p>
      </Section>
      <section aria-labelledby="kasl-price-answer" className="flex flex-col gap-4">
        <h2 id="kasl-price-answer" ref={headingRef} className={sectionTitleClass}>
          {t('kasl.subscription.price.answer')}
        </h2>
        <Answered change={change} />
        <MethodFailure detail={detail} />
        {pending && !change.answerable && (
          <p>{t('kasl.subscription.price.answerFrom', { date: day(change.answerFrom) })}</p>
        )}
        <FailureArea error={action.error} />
        {change.answerable && (pending || change.status === 'DECLINED') && (
          <>
            {change.paymentMethodRequired && (
              <p id="kasl-price-method">{t('kasl.subscription.price.methodRequired')}</p>
            )}
            {/* 두 버튼은 크기와 모양이 같다: 동의를 강조하지 않는다 */}
            <div className="grid gap-4 sm:grid-cols-2">
              <button
                type="button"
                className={`${subtleButtonClass} w-full`}
                aria-disabled={disabled}
                aria-describedby={change.paymentMethodRequired ? 'kasl-price-method' : undefined}
                onClick={() => {
                  answer('consent');
                }}
              >
                {t('kasl.subscription.price.consent')}
              </button>
              {pending && (
                <button
                  type="button"
                  className={`${subtleButtonClass} w-full`}
                  aria-disabled={disabled}
                  onClick={() => {
                    answer('decline');
                  }}
                >
                  {t('kasl.subscription.price.decline')}
                </button>
              )}
            </div>
            {pending && change.respondBy !== null && (
              <p className={mutedClass}>
                {t('kasl.subscription.price.optional', { date: day(change.respondBy) })}
              </p>
            )}
            <LeavingNote action={action} />
          </>
        )}
      </section>
    </>
  );
}

/** 구매자가 이미 한 응답과 그 결과 */
function Answered({ change }: { change: MyPriceChange }) {
  const t = useSubscriptionT();
  const locale = useLocale();
  const day = useDay();
  const date = day(change.appliesOn);
  if (change.status === 'CONSENTED') {
    return (
      <Notice tone="success" title={t('kasl.subscription.price.done.CONSENTED')}>
        {t('kasl.subscription.price.done.CONSENTED.body', {
          date,
          next: formatNumber(change.newPriceWon, locale),
        })}
      </Notice>
    );
  }
  if (change.status !== 'DECLINED') return null;
  return (
    <Notice tone="info" title={t('kasl.subscription.price.done.DECLINED')}>
      <p>
        {change.withoutConsent === 'END'
          ? t('kasl.subscription.price.done.DECLINED.END', { date })
          : t('kasl.subscription.price.done.DECLINED.KEEP_PRICE', {
              current: formatNumber(change.currentPriceWon, locale),
            })}
      </p>
      {change.respondBy !== null && (
        <p>{t('kasl.subscription.price.done.DECLINED.until', { date: day(change.respondBy) })}</p>
      )}
    </Notice>
  );
}
