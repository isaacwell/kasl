import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type ReactNode, useEffect, useMemo, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { api } from '../api/client.ts';
import { hasProblemCode, isApiError } from '../api/errors.ts';
import { apiKey, apiQuery, isLoadFailed } from '../api/query.ts';
import { fieldErrorsFromApi } from '../api/form-errors.ts';
import { announce } from '../headless/a11y/live-region.tsx';
import { type FormErrors, useForm } from '../headless/form.ts';
import { NewWindowLink } from '../headless/NewWindowLink.tsx';
import { formatDateTime, formatNumber } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { useMemberLoginRedirect } from '../member/login-redirect.ts';
import { useApiUrl, useLocalePath } from '../routing/RouterShell.tsx';
import { BusinessInfoDetails, SafePurchaseNotice, useBusinessInfo } from '../site/BusinessInfo.tsx';
import {
  PageTitle,
  linkClass,
  primaryButtonClass,
  standaloneLinkClass,
} from '../site-ui/parts.tsx';
import { termsVersionPath } from '../site/Terms.tsx';
import { Alert, Notice } from '../ui/Alert.tsx';
import { CheckboxField, Form } from '../ui/form.tsx';
import {
  ORDERS_PATH,
  type ConfirmationNotice,
  type OrderConfirmationPage,
  createCommerceApi,
  memberOrderUrl,
  orderPath,
} from './api.ts';
import { useCommerceT } from './messages/index.ts';
import { useWindowClosed } from './window-closed.ts';
import { useSubscriptionT } from './subscription/messages/index.ts';
import { SubscriptionTerms } from './subscription/SubscriptionTerms.tsx';
import {
  type CommercePageProps,
  ContactFacts,
  OrderAmounts,
  OrderLines,
  OrderNotFound,
  Section,
  SellerHelp,
  ToList,
  actionsClass,
  describeFailure,
  mutedClass,
  pageClass,
} from './parts.tsx';

/** 서버의 오류와 같은 이름: `confirmed.<항목>[.<상품의 순서>]` */
const noticeName = ({ item, lineSeq }: ConfirmationNotice): string =>
  `confirmed.${item}${lineSeq === null ? '' : `.${lineSeq}`}`;

/** 대체한 주문의 번호. 이전 구매자에게는 알리지 않으므로 없을 수 있다 */
const replacedByOf = (error: unknown): string | null => {
  const value = isApiError(error)
    ? (error.problem as { replacedBy?: unknown }).replacedBy
    : undefined;
  return typeof value === 'string' ? value : null;
};

/**
 * 주문 확인(`/orders/:orderNumber/confirm`). 구매자가 계약의 내용을 확인하고 결제하거나 확정한다(전자상거래법 제8조 ②, 제13조 ②, 제14조).
 *
 * - 고지와 동의의 문구는 서버가 내려 준 것을 그대로 표시하고, 보낼 때 표시한 문구의 해시를 함께 보낸다. 사이에 변경되었으면 다시
 *   표시하고 다시 확인받는다.
 * - 확인란은 미리 선택해 두지 않는다. 선택하지 않았으면 그 확인란에 오류를 연결하고 초점을 옮긴다.
 * - 거부되면 이유를 버튼 바로 위에 표시하고, 이미 선택한 확인란은 그대로 둔다.
 * - 결제하지 않고 나가는 방법을 결제 버튼과 같은 자리에 둔다.
 */
export function OrderConfirmPage(page: CommercePageProps) {
  const { orderNumber = '' } = useParams();
  const { loading: Loading, failed: Failed, client } = page;
  const apiUrl = useApiUrl();
  const url = apiUrl(memberOrderUrl(orderNumber, 'confirmation'));
  const query = useQuery({
    ...apiQuery<OrderConfirmationPage>(url, client ?? api),
    retry: false,
    staleTime: 0,
    // 읽는 도중에 문구가 변경되어 다시 그려지지 않게 한다. 변경되었는지는 보낼 때 서버가 확인한다
    refetchOnWindowFocus: false,
  });
  const redirecting = useMemberLoginRedirect(query.error);
  const { refetch } = query;
  // 결제창에서 [뒤로]로 돌아오면 브라우저가 이동하던 중의 화면을 그대로 되살린다. 지금 상태를 다시 받는다
  const [visit, setVisit] = useState(0);
  useEffect(() => {
    const restored = (event: PageTransitionEvent) => {
      if (!event.persisted) return;
      setVisit((current) => current + 1);
      void refetch();
    };
    window.addEventListener('pageshow', restored);
    return () => {
      window.removeEventListener('pageshow', restored);
    };
  }, [refetch]);
  const [renewed, setRenewed] = useState(false);
  // 결제창으로 이동했다가 [뒤로]로 돌아온 화면에는 앞의 안내를 남기지 않는다
  const closed = useWindowClosed(query.data !== undefined) && visit === 0;
  if (query.isPending || redirecting) return <Loading />;
  // 다시 받았더니 확인할 수 없는 주문이 되었으면(다른 창에서 결제함) 받아 둔 내용 대신 이유를 표시한다
  if (isApiError(query.error, 'conflict')) {
    return <Blocked error={query.error} orderNumber={orderNumber} />;
  }
  if (isLoadFailed(query)) {
    if (isApiError(query.error, 'not-found')) return <OrderNotFound />;
    return <Failed onRetry={() => void query.refetch()} />;
  }
  const data = query.data;
  return (
    <ConfirmContent
      // 문구가 변경되면 확인을 처음부터 다시 받는다
      key={`${String(visit)}:${data.notices.map((notice) => notice.textHash).join('|')}`}
      data={data}
      page={page}
      renewed={renewed}
      closed={closed}
      onNoticesChanged={async () => {
        setRenewed(true);
        await query.refetch();
      }}
    />
  );
}

/** 확인할 수 없는 주문: 이유와 다음에 할 일 */
function Blocked({ error, orderNumber }: { error: unknown; orderNumber: string }) {
  const t = useCommerceT();
  const changed = hasProblemCode(error, 'order-changed');
  return (
    <div className={pageClass}>
      <PageTitle>
        {t(
          changed && replacedByOf(error) !== null
            ? 'kasl.commerce.confirm.changed.title'
            : 'kasl.commerce.confirm.blocked.title',
        )}
      </PageTitle>
      <FailureNotice error={error} orderNumber={orderNumber} />
      <ToList />
    </div>
  );
}

/** 거부된 이유와 구매자가 다음에 할 일(새 주문, 결제 결과, 문의처) */
function FailureNotice({ error, orderNumber }: { error: unknown; orderNumber: string }) {
  const t = useCommerceT();
  const to = useLocalePath();
  const replacedBy = replacedByOf(error);
  let action: ReactNode = null;
  if (hasProblemCode(error, 'order-changed')) {
    action =
      replacedBy === null ? null : (
        <Link to={to(orderPath(replacedBy, 'confirm'))} className={standaloneLinkClass}>
          {t('kasl.commerce.confirm.changed.link')}
        </Link>
      );
  } else if (hasProblemCode(error, 'payment-in-progress')) {
    action = (
      <Link to={to(orderPath(orderNumber, 'result'))} className={standaloneLinkClass}>
        {t('kasl.commerce.confirm.inProgress.link')}
      </Link>
    );
  } else if (hasProblemCode(error, 'already-confirmed')) {
    action = (
      <Link to={to(orderPath(orderNumber))} className={standaloneLinkClass}>
        {t('kasl.commerce.toDetail')}
      </Link>
    );
  }
  return (
    <Notice
      tone="danger"
      {...(hasProblemCode(error, 'site-refused')
        ? { title: t('kasl.commerce.confirm.refused') }
        : {})}
      {...(action === null ? {} : { actions: action })}
    >
      <p className="whitespace-pre-line">{describeFailure(error, t)}</p>
      {action === null && <SellerHelp />}
    </Notice>
  );
}

/** 누르는 버튼의 이름. 결제창을 닫은 뒤의 안내가 같은 이름을 사용한다 */
function useSubmitLabel(data: OrderConfirmationPage): string {
  const t = useSubscriptionT();
  const amount = formatNumber(data.totalWon, useLocale());
  if (data.action === 'CONFIRM') return t('kasl.commerce.confirm.free');
  if (data.recurring === null) return t('kasl.commerce.confirm.pay', { amount });
  return data.totalWon === 0
    ? t('kasl.subscription.confirm.payFree')
    : t('kasl.subscription.confirm.pay', { amount });
}

/**
 * 구매자가 결제창이나 등록 창을 닫고 돌아왔다. 서버가 결제되지 않은 것을 확인한 뒤에만 이 화면으로 이동시키고, 결제되었거나 확인하지
 * 못했으면 결제 결과 화면으로 이동시킨다.
 */
function ClosedNotice({ data }: { data: OrderConfirmationPage }) {
  const t = useSubscriptionT();
  const button = useSubmitLabel(data);
  const recurring = data.recurring !== null;
  return (
    <Alert tone="info">
      <p>{t(recurring ? 'kasl.subscription.closed' : 'kasl.commerce.confirm.closed')}</p>
      {data.action !== 'UNAVAILABLE' && (
        <p>
          {t(recurring ? 'kasl.subscription.closed.again' : 'kasl.commerce.confirm.closed.again', {
            button,
          })}
        </p>
      )}
    </Alert>
  );
}

function ConfirmContent({
  data,
  page,
  renewed,
  closed,
  onNoticesChanged,
}: {
  data: OrderConfirmationPage;
  page: CommercePageProps;
  renewed: boolean;
  closed: boolean;
  onNoticesChanged: () => Promise<void>;
}) {
  const t = useSubscriptionT();
  const locale = useLocale();
  const recurring = data.recurring !== null;
  const free = data.totalWon === 0;
  return (
    <div className={pageClass} data-kasl-order-confirm="">
      <PageTitle
        lead={t(
          recurring
            ? 'kasl.subscription.confirm.lead'
            : free
              ? 'kasl.commerce.confirm.leadFree'
              : 'kasl.commerce.confirm.lead',
        )}
      >
        {t('kasl.commerce.confirm.title')}
      </PageTitle>
      {closed && <ClosedNotice data={data} />}
      <OrderLines lines={data.lines} />
      <OrderAmounts lines={data.lines} charges={data.charges} totalWon={data.totalWon} />
      {data.recurring !== null && (
        <SubscriptionTerms recurring={data.recurring} totalWon={data.totalWon} />
      )}
      <SellerSection />
      <ContactFacts title={t('kasl.commerce.buyer.title')} contact={data.buyer} />
      {data.recipient !== null && (
        <ContactFacts title={t('kasl.commerce.recipient.title')} contact={data.recipient} />
      )}
      <div className="flex flex-col gap-2">
        <p>{t(free ? 'kasl.commerce.confirm.wrongFree' : 'kasl.commerce.confirm.wrong')}</p>
        <SellerHelp />
      </div>
      {data.payableUntil !== null && data.action !== 'UNAVAILABLE' && (
        <p>
          {t(
            free ? 'kasl.commerce.confirm.payableUntilFree' : 'kasl.commerce.confirm.payableUntil',
            { date: formatDateTime(data.payableUntil, locale) },
          )}
        </p>
      )}
      {data.action === 'UNAVAILABLE' ? (
        <>
          <Notice tone="warning" title={t('kasl.commerce.confirm.unavailable.title')}>
            <p>{t('kasl.commerce.confirm.unavailable.body')}</p>
            <SellerHelp />
          </Notice>
          <ToList />
        </>
      ) : (
        <ConfirmForm
          data={data}
          page={page}
          renewed={renewed}
          onNoticesChanged={onNoticesChanged}
        />
      )}
    </div>
  );
}

/** 판매자의 정보. 결제하기 전에 누구와 계약하는지 푸터까지 내려가지 않고 확인할 수 있게 한다 */
function SellerSection() {
  const t = useCommerceT();
  const info = useBusinessInfo(true);
  if (info === null) return null;
  return (
    <Section title={t('kasl.commerce.seller.title')}>
      {/* 구매안전서비스는 결제 버튼 앞에서 따로 고지한다 */}
      <BusinessInfoDetails info={{ ...info, purchaseSafety: null }} linkClassName={linkClass} />
    </Section>
  );
}

function ConfirmForm({
  data,
  page,
  renewed,
  onNoticesChanged,
}: {
  data: OrderConfirmationPage;
  page: CommercePageProps;
  renewed: boolean;
  onNoticesChanged: () => Promise<void>;
}) {
  const t = useSubscriptionT();
  const to = useLocalePath();
  const apiUrl = useApiUrl();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const commerce = useMemo(() => createCommerceApi(page.client), [page.client]);
  const free = data.action === 'CONFIRM';
  const boxes = data.notices.filter((notice) => notice.checkbox);
  const [leaving, setLeaving] = useState(false);
  // 금액이 0원이어도 정기 결제는 결제 수단을 등록하는 창으로 이동한다
  const recurring = data.recurring !== null;
  const submitLabel = useSubmitLabel(data);
  const leavingText = t(recurring ? 'kasl.subscription.leaving' : 'kasl.commerce.confirm.leaving');
  const form = useForm<Record<string, boolean>>({
    initialValues: Object.fromEntries(boxes.map((notice) => [noticeName(notice), false])),
    validate: (values) =>
      Object.fromEntries(
        boxes
          .map(noticeName)
          .filter((name) => values[name] !== true)
          .map((name) => [name, t('kasl.commerce.confirm.noticeRequired')]),
      ),
    onSubmit: async () => {
      try {
        const result = await commerce.confirm(data.orderNumber, data.notices, apiUrl);
        if (result.launchPath !== null) {
          // 결제창은 이 사이트의 화면이 아니므로 문서를 이동한다
          setLeaving(true);
          announce(leavingText);
          window.location.assign(result.launchPath);
          return undefined;
        }
        // 확정하기 전에 받아 둔 상태가 다음 화면에 잠시 표시되지 않게 한다
        queryClient.removeQueries({ queryKey: apiKey(apiUrl(memberOrderUrl(data.orderNumber))) });
        await navigate(to(orderPath(data.orderNumber, 'result')), { replace: true });
        return undefined;
      } catch (error) {
        if (hasProblemCode(error, 'notices-changed')) {
          announce(t('kasl.commerce.confirm.noticesChanged'), 'assertive');
          await onNoticesChanged();
          return {};
        }
        const errors: FormErrors<Record<string, boolean>> | undefined = fieldErrorsFromApi(error);
        if (errors === undefined) throw error;
        return errors;
      }
    },
  });
  const goods = data.lines.some((line) => line.kind === 'GOODS');
  return (
    <Form onSubmit={form.handleSubmit}>
      <Section title={t('kasl.commerce.confirm.notices')} className="gap-5">
        <p className={mutedClass}>{t('kasl.commerce.confirm.noticesLead')}</p>
        {renewed && <Notice tone="warning">{t('kasl.commerce.confirm.noticesChanged')}</Notice>}
        {data.notices.map((notice) => {
          const name = noticeName(notice);
          if (!notice.checkbox) {
            return (
              <p key={name} className="whitespace-pre-line" data-kasl-order-notice={notice.item}>
                {notice.text}
              </p>
            );
          }
          const { value, ...field } = form.field(name);
          return (
            <CheckboxField
              key={name}
              {...field}
              value={value}
              label={notice.text}
              required
              data-kasl-order-notice={notice.item}
            />
          );
        })}
        {/* 표시한 버전을 연다. 지금 시행 중인 약관의 주소를 열면 그 사이에 변경된 약관이 표시될 수 있다 */}
        {data.termsVersion !== null && (
          <p>
            <NewWindowLink
              href={to(termsVersionPath(data.termsVersion))}
              className={standaloneLinkClass}
            >
              {t('kasl.commerce.confirm.termsLink', { version: data.termsVersion })}
            </NewWindowLink>
          </p>
        )}
      </Section>
      {goods && !free && <SafePurchaseNotice linkClassName={linkClass} />}
      <div className="flex flex-col gap-3">
        {/* 내용이 없어도 자리는 미리 둔다: 나중에 생긴 알림 영역의 글은 읽히지 않는 화면 낭독기가 있다 */}
        <div role="alert" data-kasl-order-failure="">
          {form.submitError !== null && (
            <FailureNotice error={form.submitError} orderNumber={data.orderNumber} />
          )}
        </div>
        <p id="kasl-order-submit-help" className={mutedClass}>
          {t(
            free
              ? 'kasl.commerce.confirm.freeHelp'
              : !recurring
                ? 'kasl.commerce.confirm.payHelp'
                : data.totalWon === 0
                  ? 'kasl.subscription.confirm.payFreeHelp'
                  : 'kasl.subscription.confirm.payHelp',
          )}
        </p>
        <div className={actionsClass}>
          <button
            type="submit"
            className={primaryButtonClass}
            aria-describedby="kasl-order-submit-help"
            aria-disabled={form.submitting || leaving ? true : undefined}
            onClick={(event) => {
              if (leaving) event.preventDefault();
            }}
          >
            {submitLabel}
          </button>
          <Link to={to(ORDERS_PATH)} className={standaloneLinkClass}>
            {t(
              data.totalWon === 0
                ? 'kasl.commerce.confirm.cancelFree'
                : 'kasl.commerce.confirm.cancel',
            )}
          </Link>
        </div>
        {leaving && <p>{leavingText}</p>}
      </div>
    </Form>
  );
}
