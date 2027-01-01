import { api, apiQuery, fieldErrorsFromApi, isApiError, isLoadFailed } from '@isaacwell/kasl/api';
import { ORDERS_PATH } from '@isaacwell/kasl/commerce';
import { useForm, useT } from '@isaacwell/kasl/headless';
import { useMemberLoginRedirect } from '@isaacwell/kasl/member';
import { useApiUrl, useLocalePath, useNavigateWithNotice } from '@isaacwell/kasl/site';
import {
  LoadFailed,
  Loading,
  NotFoundPage,
  PageTitle,
  isNotFound,
  standaloneLinkClass,
} from '@isaacwell/kasl/site-ui';
import {
  Button,
  CheckboxField,
  FieldError,
  Form,
  NumberField,
  RadioGroupField,
  TextField,
} from '@isaacwell/kasl/ui';
import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { shopI18n } from './messages.ts';
import {
  SHOP_ENTITLEMENTS_URL,
  SHOP_ORDERS_URL,
  SHOP_QUOTES_URL,
  type ShopEntitlementItem,
  type ShopOrderPlaced,
  type ShopOrderRequest,
  type ShopProductDetail,
  type ShopQuoteRequest,
  type ShopQuoteWork,
  shopProductPath,
  shopProductUrl,
} from './api.ts';
import { useWon } from './parts.tsx';

/** 새길 이름의 최대 글자 수. 서버의 `ShopService.MAX_ENGRAVING`과 같다 */
const ENGRAVING_MAX = 10;

/** 견적의 최대 수량. 서버의 `ShopQuoteRequest`와 같다 */
const QUOTE_QUANTITY_MAX = 100;

const WORKS: readonly ShopQuoteWork[] = ['BUSINESS_CARD', 'BANNER', 'BOOKLET'];

/** 1부터 `max`까지의 정수인지 */
const quantityValid = (value: string, max: number) =>
  /^\d+$/.test(value.trim()) && Number(value) >= 1 && Number(value) <= max;

/**
 * 주문서 (`/shop/:id/order`). 회원만 사용한다. 금액은 서버가 상품에서 정하므로 보내지 않는다. 주문을 만들면 모듈의 주문 확인 화면으로 이동한다.
 */
export function ShopOrderPage() {
  const apiUrl = useApiUrl();
  const { id } = useParams();
  const product = useQuery(apiQuery<ShopProductDetail>(apiUrl(shopProductUrl(id))));
  // 입력하기 전에 로그인했는지 확인한다: 작성한 뒤에 로그인 화면으로 보내면 입력한 내용을 잃는다
  const access = useQuery({
    ...apiQuery<ShopEntitlementItem[]>(apiUrl(SHOP_ENTITLEMENTS_URL)),
    retry: false,
    refetchOnWindowFocus: false,
  });
  const redirecting = useMemberLoginRedirect(access.error);

  if (product.isPending || access.isPending || redirecting) return <Loading />;
  if (isLoadFailed(product)) {
    return isNotFound(product.error) ? (
      <NotFoundPage />
    ) : (
      <LoadFailed onRetry={() => void product.refetch()} />
    );
  }
  if (isLoadFailed(access)) return <LoadFailed onRetry={() => void access.refetch()} />;
  return product.data.item.method === 'QUOTE' ? (
    <QuoteForm product={product.data} />
  ) : (
    <OrderForm product={product.data} />
  );
}

/** 요청하지 못한 이유. 서버가 이유를 주면 그대로 표시한다 */
function useFailureText(error: unknown): string | null {
  const t = useT(shopI18n);
  if (error === null || error === undefined) return null;
  return isApiError(error) && error.kind !== 'server' && error.detail !== undefined
    ? error.detail
    : t('site.shop.order.failed');
}

function BackToProduct({ product }: { product: ShopProductDetail }) {
  const t = useT(shopI18n);
  const to = useLocalePath();
  return (
    <p className="mt-6">
      <Link to={to(shopProductPath(product.item.id))} className={standaloneLinkClass}>
        {t('site.shop.backToProduct')}
      </Link>
    </p>
  );
}

/** 주문서의 입력값 */
interface OrderValues {
  quantity: string;
  engraving: string;
  name: string;
  phone: string;
  address: string;
}

function OrderForm({ product }: { product: ShopProductDetail }) {
  const t = useT(shopI18n);
  const to = useLocalePath();
  const navigate = useNavigate();
  const won = useWon();
  const { item, maxQuantity, engraved, companions } = product;
  const [added, setAdded] = useState<readonly string[]>([]);
  const shipped = item.shippingWon > 0;
  const form = useForm<OrderValues>({
    initialValues: { quantity: '1', engraving: '', name: '', phone: '', address: '' },
    validate: (values) => ({
      ...(quantityValid(values.quantity, maxQuantity)
        ? {}
        : { quantity: t('site.shop.order.quantity.invalid', { max: maxQuantity }) }),
      ...(engraved && values.engraving.trim() === ''
        ? { engraving: t('site.shop.order.engraving.required') }
        : {}),
      ...(shipped && values.name.trim() === '' ? { name: t('site.shop.order.name.required') } : {}),
      ...(shipped && values.phone.trim() === ''
        ? { phone: t('site.shop.order.phone.required') }
        : {}),
      ...(shipped && values.address.trim() === ''
        ? { address: t('site.shop.order.address.required') }
        : {}),
    }),
    onSubmit: async (values) => {
      try {
        const placed = await api.post<ShopOrderPlaced>(SHOP_ORDERS_URL, {
          product: item.id,
          quantity: Number(values.quantity),
          engraving: engraved ? values.engraving : null,
          recipient: shipped
            ? { name: values.name, phone: values.phone, address: values.address }
            : null,
          companions: [...added],
        } satisfies ShopOrderRequest);
        void navigate(to(placed.confirmationPath));
        return undefined;
      } catch (error) {
        const fields = fieldErrorsFromApi<typeof values>(error);
        if (fields !== undefined) return fields;
        throw error;
      }
    },
  });
  const failure = useFailureText(form.submitError);
  const quantity = quantityValid(form.values.quantity, maxQuantity)
    ? Number(form.values.quantity)
    : 1;
  const companionWon = companions
    .filter((companion) => added.includes(companion.id))
    .reduce((sum, companion) => sum + (companion.priceWon ?? 0), 0);
  const total = won((item.priceWon ?? 0) * quantity + companionWon + item.shippingWon);
  return (
    <article className="max-w-3xl">
      <PageTitle lead={t('site.shop.order.lead')}>{t('site.shop.order.title')}</PageTitle>
      <p className="mb-6 text-lg font-bold">{item.name}</p>
      <Form onSubmit={form.handleSubmit}>
        {maxQuantity > 1 && (
          <NumberField label={t('site.shop.order.quantity')} required {...form.field('quantity')} />
        )}
        {engraved && (
          <TextField
            label={t('site.shop.order.engraving')}
            help={t('site.shop.order.engraving.help', { max: ENGRAVING_MAX })}
            required
            maxLength={ENGRAVING_MAX}
            autoComplete="off"
            {...form.field('engraving')}
          />
        )}
        {companions.map((companion) => (
          <CheckboxField
            key={companion.id}
            label={t('site.shop.order.companion', {
              name: companion.name,
              price: won(companion.priceWon ?? 0),
            })}
            help={t('site.shop.order.companion.help')}
            value={added.includes(companion.id)}
            onChange={(checked) => {
              setAdded((current) =>
                checked
                  ? [...current, companion.id]
                  : current.filter((entry) => entry !== companion.id),
              );
            }}
          />
        ))}
        {shipped && (
          <fieldset className="flex flex-col gap-6">
            <legend className="mb-4 text-xl font-bold">{t('site.shop.order.recipient')}</legend>
            <TextField
              label={t('site.shop.order.name')}
              required
              maxLength={100}
              characterCount={false}
              autoComplete="shipping name"
              {...form.field('name')}
            />
            <TextField
              label={t('site.shop.order.phone')}
              type="tel"
              required
              maxLength={30}
              characterCount={false}
              autoComplete="shipping tel"
              {...form.field('phone')}
            />
            <TextField
              label={t('site.shop.order.address')}
              required
              maxLength={500}
              characterCount={false}
              autoComplete="shipping street-address"
              {...form.field('address')}
            />
          </fieldset>
        )}
        <p className="text-lg font-bold" data-site-shop-total="">
          {shipped
            ? t('site.shop.order.total.shipping', { total, shipping: won(item.shippingWon) })
            : item.cycle !== null
              ? t(`site.shop.order.total.cycle.${item.cycle}`, { total })
              : t('site.shop.order.total', { total })}
        </p>
        {failure !== null && <FieldError role="alert">{failure}</FieldError>}
        <div>
          <Button type="submit" variant="primary" aria-disabled={form.submitting}>
            {t('site.shop.order.submit')}
          </Button>
        </div>
      </Form>
      <BackToProduct product={product} />
    </article>
  );
}

function QuoteForm({ product }: { product: ShopProductDetail }) {
  const t = useT(shopI18n);
  const to = useLocalePath();
  const navigateWithNotice = useNavigateWithNotice();
  const form = useForm({
    initialValues: { work: '', quantity: '1' },
    validate: ({ work, quantity }) => ({
      ...(work === '' ? { work: t('site.shop.quote.work.required') } : {}),
      ...(quantityValid(quantity, QUOTE_QUANTITY_MAX)
        ? {}
        : { quantity: t('site.shop.order.quantity.invalid', { max: QUOTE_QUANTITY_MAX }) }),
    }),
    onSubmit: async (values) => {
      try {
        await api.post<undefined>(SHOP_QUOTES_URL, {
          work: values.work as ShopQuoteWork,
          quantity: Number(values.quantity),
        } satisfies ShopQuoteRequest);
        void navigateWithNotice(to(ORDERS_PATH), t('site.shop.quote.done'));
        return undefined;
      } catch (error) {
        const fields = fieldErrorsFromApi<typeof values>(error);
        if (fields !== undefined) return fields;
        throw error;
      }
    },
  });
  const failure = useFailureText(form.submitError);
  return (
    <article className="max-w-3xl">
      <PageTitle lead={t('site.shop.order.lead.quote')}>{t('site.shop.quote.link')}</PageTitle>
      <Form onSubmit={form.handleSubmit}>
        <RadioGroupField
          label={t('site.shop.quote.work')}
          required
          options={WORKS.map((work) => ({ value: work, label: t(`site.shop.quote.work.${work}`) }))}
          {...form.field('work')}
        />
        <NumberField label={t('site.shop.order.quantity')} required {...form.field('quantity')} />
        {failure !== null && <FieldError role="alert">{failure}</FieldError>}
        <div>
          <Button type="submit" variant="primary" aria-disabled={form.submitting}>
            {t('site.shop.quote.submit')}
          </Button>
        </div>
      </Form>
      <BackToProduct product={product} />
    </article>
  );
}
