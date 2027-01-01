import { useQuery } from '@tanstack/react-query';
import { type ComponentType, Fragment, type ReactNode, useId } from 'react';
import { Link } from 'react-router';
import { api, type ApiClient } from '../api/client.ts';
import { isApiError, isRateLimited } from '../api/errors.ts';
import { apiQuery, isLoadFailed } from '../api/query.ts';
import { unplacedFieldErrorText } from '../headless/form.ts';
import { formatDate, formatDateTime, formatNumber } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { useMemberLoginRedirect } from '../member/login-redirect.ts';
import { useLocalePath } from '../routing/RouterShell.tsx';
import { useBusinessInfo } from '../site/BusinessInfo.tsx';
import { PageTitle, linkClass, standaloneLinkClass } from '../site-ui/parts.tsx';
import {
  ORDERS_PATH,
  type OrderChargeItem,
  type OrderContact,
  type OrderLineItem,
  type OrderRecurring,
} from './api.ts';
import { useCommerceT } from './messages/index.ts';

/** 주문 화면이 함께 받는 값. 라우트가 전달한다 */
export interface CommercePageProps {
  /** 불러오는 동안 표시할 화면 */
  loading: ComponentType;
  /** 불러오지 못했을 때 표시할 화면 */
  failed: ComponentType<{ onRetry: () => void }>;
  /** 기본은 코어의 API 클라이언트(CSRF를 처리한다) */
  client?: ApiClient | undefined;
}

type Translate = ReturnType<typeof useCommerceT>;

/** 화면 바깥 상자: 본문 폭으로 제한한 세로 배치 */
export const pageClass = 'flex max-w-prose flex-col gap-8';
export const sectionTitleClass = 'text-xl font-bold';
export const mutedClass = 'text-text-muted';
/** 버튼과 링크의 줄. 좁은 화면과 확대에서는 줄을 바꾼다 */
export const actionsClass = 'flex flex-wrap items-center gap-x-4 gap-y-3 *:max-w-full print:hidden';

/** 금액: "12,000원" */
export function useWon(): (amount: number) => string {
  const t = useCommerceT();
  const locale = useLocale();
  return (amount) => t('kasl.commerce.won', { amount: formatNumber(amount, locale) });
}

/** 한국 날짜(`YYYY-MM-DD`)를 화면의 언어로 표시한다 */
export function useDay(): (date: string) => string {
  const locale = useLocale();
  return (date) => formatDate(`${date}T00:00:00+09:00`, locale);
}

/** 요청이 실패했을 때의 안내 문구. 서버가 이유를 보냈으면 그 이유다 */
export function describeFailure(error: unknown, t: Translate): string {
  const unplaced = unplacedFieldErrorText(error);
  if (unplaced !== null) return unplaced;
  if (isRateLimited(error)) {
    return error.retryAfter === undefined
      ? t('kasl.commerce.error.rateLimited')
      : t('kasl.commerce.error.rateLimitedFor', {
          minutes: Math.max(1, Math.ceil(error.retryAfter / 60)),
        });
  }
  if (isApiError(error, 'network')) return t('kasl.commerce.error.network');
  if (isApiError(error) && error.detail !== undefined && error.kind !== 'server') {
    return error.detail;
  }
  if (isApiError(error) && error.traceId !== undefined) {
    return t('kasl.commerce.error.unknownTrace', { traceId: error.traceId });
  }
  return t('kasl.commerce.error.unknown');
}

/** 화면이 그릴 조회의 결과: 받은 값이거나, 대신 그릴 화면 */
export type Loaded<T> =
  { data: T; view: null; refetch: () => Promise<unknown> } | { data: undefined; view: ReactNode };

/**
 * 회원의 API를 조회한다. 로그인하지 않았으면 로그인 화면으로 이동하고(로그인하면 보던 화면으로 돌아온다), 없는 주문과 다른 회원의
 * 주문은 같은 안내(`missing`)를 표시한다. 다시 받지 못해도 이미 받은 내용은 그대로 둔다.
 */
export function useMemberData<T>(
  url: string,
  page: CommercePageProps,
  missing: ReactNode = <OrderNotFound />,
): Loaded<T> {
  const { loading: Loading, failed: Failed, client } = page;
  const query = useQuery({
    ...apiQuery<T>(url, client ?? api),
    retry: false,
    staleTime: 0,
  });
  const redirecting = useMemberLoginRedirect(query.error);
  if (query.isPending || redirecting) return { data: undefined, view: <Loading /> };
  if (isLoadFailed(query)) {
    return {
      data: undefined,
      view: isApiError(query.error, 'not-found') ? (
        missing
      ) : (
        <Failed onRetry={() => void query.refetch()} />
      ),
    };
  }
  return { data: query.data, view: null, refetch: () => query.refetch() };
}

/** 없는 주문이거나 다른 회원의 주문 */
export function OrderNotFound() {
  const t = useCommerceT();
  return (
    <div className="flex flex-col items-start gap-4">
      <PageTitle lead={t('kasl.commerce.notFound.body')}>
        {t('kasl.commerce.notFound.title')}
      </PageTitle>
      <ToList />
    </div>
  );
}

/** 주문 내역으로 이동하는 링크 */
export function ToList() {
  const t = useCommerceT();
  const to = useLocalePath();
  return (
    <Link to={to(ORDERS_PATH)} className={standaloneLinkClass}>
      {t('kasl.commerce.toList')}
    </Link>
  );
}

export interface SectionProps {
  title: string;
  children: ReactNode;
  className?: string;
}

/** 제목이 있는 구역 */
export function Section({ title, children, className = '' }: SectionProps) {
  const id = useId();
  return (
    <section aria-labelledby={id} className={`flex flex-col gap-3 ${className}`.trim()}>
      <h2 id={id} className={sectionTitleClass}>
        {title}
      </h2>
      {children}
    </section>
  );
}

/** 이름과 값의 줄. 값이 없는 줄은 그리지 않는다 */
export type Fact = readonly [name: string, value: ReactNode];

/** 이름과 값의 목록. 좁은 화면에서는 값이 이름의 아래로 내려간다 */
export function Facts({ items }: { items: readonly (Fact | null)[] }) {
  return (
    <dl className="flex flex-col gap-2">
      {items
        .filter((item): item is Fact => item !== null && item[1] !== null && item[1] !== '')
        .map(([name, value]) => (
          <div key={name} className="flex flex-wrap gap-x-4">
            <dt className={`${mutedClass} w-48 max-w-full shrink-0`}>{name}</dt>
            <dd className="min-w-0 flex-1 basis-48 wrap-anywhere whitespace-pre-line">{value}</dd>
          </div>
        ))}
    </dl>
  );
}

/** 상품의 공급이 어디까지 진행되었는지. 공급할 것이 없는 상품이면 null */
export function supplyText(line: OrderLineItem, t: Translate, locale: string): string | null {
  if (line.kind === 'NONE') return null;
  // 용역과 디지털 콘텐츠는 보내지 않고 제공한다
  const kind = line.kind === 'GOODS' ? 'GOODS' : 'SERVICE';
  if (line.suppliedAt !== null) {
    return t(`kasl.commerce.supply.${kind}.completed`, {
      date: formatDate(line.suppliedAt, locale),
    });
  }
  if (line.supplyStartedAt !== null) {
    return t(`kasl.commerce.supply.${kind}.started`, {
      date: formatDate(line.supplyStartedAt, locale),
    });
  }
  return t(`kasl.commerce.supply.${kind}.before`);
}

/** 주문한 상품. `supply`면 공급이 진행된 상태도 표시한다 */
export function OrderLines({
  lines,
  supply = false,
}: {
  lines: readonly OrderLineItem[];
  supply?: boolean;
}) {
  const t = useCommerceT();
  const locale = useLocale();
  const won = useWon();
  return (
    <Section title={t('kasl.commerce.lines.title')}>
      <ul className="flex flex-col gap-3">
        {lines.map((line) => (
          <li
            key={line.seq}
            className="border-line rounded-card flex flex-col gap-3 border p-4"
            data-kasl-order-line={line.seq}
          >
            <h3 className="font-bold wrap-anywhere">{line.name}</h3>
            <Facts
              items={[
                line.option === null ? null : [t('kasl.commerce.lines.option'), line.option],
                [t('kasl.commerce.lines.quantity'), formatNumber(line.quantity, locale)],
                [t('kasl.commerce.lines.unitPrice'), won(line.unitPriceWon)],
                [t('kasl.commerce.lines.amount'), won(line.amountWon)],
                line.supplyTerms === null
                  ? null
                  : [t('kasl.commerce.lines.supplyTerms'), line.supplyTerms],
                ...line.info.map((info): Fact => [info.label, info.value]),
                supply ? [t('kasl.commerce.lines.supply'), supplyText(line, t, locale)] : null,
              ]}
            />
          </li>
        ))}
      </ul>
    </Section>
  );
}

/**
 * 금액의 내역과 총금액. 총금액은 색이나 크기가 아니라 이름("총금액")으로 구분하고, 할인은 이름과 빼기 기호로 표시한다.
 */
export function OrderAmounts({
  lines,
  charges,
  totalWon,
  refundedWon = 0,
}: {
  lines: readonly OrderLineItem[];
  charges: readonly OrderChargeItem[];
  totalWon: number;
  refundedWon?: number;
}) {
  const t = useCommerceT();
  const locale = useLocale();
  const won = useWon();
  const rows: { name: string; amount: string }[] = [
    {
      name: t('kasl.commerce.amounts.lines'),
      amount: won(lines.reduce((sum, line) => sum + line.amountWon, 0)),
    },
    ...charges.map((charge) => ({
      name:
        charge.kind === 'DISCOUNT'
          ? t('kasl.commerce.amounts.discount', { label: charge.label })
          : charge.label,
      amount:
        charge.kind === 'DISCOUNT'
          ? t('kasl.commerce.minusWon', { amount: formatNumber(charge.amountWon, locale) })
          : won(charge.amountWon),
    })),
  ];
  const row = 'flex flex-wrap justify-between gap-x-4';
  return (
    <Section title={t('kasl.commerce.amounts.title')}>
      <dl className="flex flex-col gap-2">
        {rows.map(({ name, amount }, index) => (
          <div key={`${name}-${String(index)}`} className={row}>
            <dt className="min-w-0 wrap-anywhere">{name}</dt>
            <dd className="ms-auto tabular-nums">{amount}</dd>
          </div>
        ))}
        <div className={`${row} border-line-strong border-t pt-2 text-lg font-bold`}>
          <dt>{t('kasl.commerce.amounts.total')}</dt>
          <dd className="ms-auto tabular-nums">{won(totalWon)}</dd>
        </div>
        {refundedWon > 0 && (
          <div className={row}>
            <dt>{t('kasl.commerce.field.refunded')}</dt>
            <dd className="ms-auto tabular-nums">{won(refundedWon)}</dd>
          </div>
        )}
      </dl>
      {totalWon === 0 && <p>{t('kasl.commerce.amounts.totalFree')}</p>}
    </Section>
  );
}

/** 정기 결제의 조건. 첫 결제의 금액과 그 뒤의 금액을 구분한다 */
export function RecurringTerms({
  recurring,
  totalWon,
}: {
  recurring: OrderRecurring;
  totalWon: number;
}) {
  const t = useCommerceT();
  const won = useWon();
  return (
    <Section title={t('kasl.commerce.recurring.title')}>
      <Facts
        items={[
          [
            t('kasl.commerce.recurring.cycle'),
            t(`kasl.commerce.recurring.cycle.${recurring.cycleUnit}`, {
              count: recurring.cycleCount,
            }),
          ],
          [t('kasl.commerce.recurring.first'), won(totalWon)],
          [
            recurring.introCycles > 0
              ? t('kasl.commerce.recurring.regularAfterIntro', { count: recurring.introCycles })
              : t('kasl.commerce.recurring.regular'),
            won(recurring.regularPriceWon),
          ],
        ]}
      />
    </Section>
  );
}

/** 구매자나 받는 사람의 연락처 */
export function ContactFacts({ title, contact }: { title: string; contact: OrderContact }) {
  const t = useCommerceT();
  const items: Fact[] = [
    [t('kasl.commerce.contact.name'), contact.name],
    [t('kasl.commerce.contact.email'), contact.email],
    [t('kasl.commerce.contact.phone'), contact.phone],
    [t('kasl.commerce.contact.address'), contact.address],
  ];
  return (
    <Section title={title}>
      {items.every(([, value]) => value === null) ? (
        <p>{t('kasl.commerce.contact.erased')}</p>
      ) : (
        <Facts items={items} />
      )}
    </Section>
  );
}

/** 판매자의 문의처(관리자가 입력한 사업자 정보의 전화번호와 이메일 주소). 입력하기 전이면 그리지 않는다 */
export function SellerHelp() {
  const t = useCommerceT();
  const info = useBusinessInfo(true);
  if (info === null) return null;
  const links = [
    {
      href: `tel:${info.phone.replaceAll(/[^0-9+]/g, '')}`,
      text: t('kasl.commerce.help.phone', { phone: info.phone }),
    },
    { href: `mailto:${info.email}`, text: t('kasl.commerce.help.email', { email: info.email }) },
  ];
  return (
    <p data-kasl-seller-help="">
      {t('kasl.commerce.help.lead')}
      {links.map(({ href, text }) => (
        <Fragment key={href}>
          {' '}
          <a href={href} className={`${linkClass} wrap-anywhere`}>
            {text}
          </a>
        </Fragment>
      ))}
    </p>
  );
}

/** 결제한 시각 등의 표시 */
export function DateTimeText({ value }: { value: string }) {
  const locale = useLocale();
  return <time dateTime={value}>{formatDateTime(value, locale)}</time>;
}
