import { apiQuery, isLoadFailed } from '@isaacwell/kasl/api';
import { ORDERS_PATH } from '@isaacwell/kasl/commerce';
import { useT } from '@isaacwell/kasl/headless';
import { useApiUrl, useLocalePath } from '@isaacwell/kasl/site';
import {
  LoadFailed,
  Loading,
  NotFoundPage,
  PageTitle,
  isNotFound,
  primaryButtonClass,
  standaloneLinkClass,
} from '@isaacwell/kasl/site-ui';
import { Notice } from '@isaacwell/kasl/ui';
import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router';
import { shopI18n } from './messages.ts';
import {
  SHOP_LIBRARY_PATH,
  SHOP_PATH,
  SHOP_PRODUCTS_URL,
  type ShopProductDetail,
  type ShopProductItem,
  shopOrderPath,
  shopProductPath,
  shopProductUrl,
} from './api.ts';
import { ShopPrice } from './parts.tsx';

/** 상품 목록 (`/shop`). 처음 들어올 때는 서버가 첫 HTML에 넣은 초기 데이터를 사용한다 */
export function ShopListPage() {
  const t = useT(shopI18n);
  const to = useLocalePath();
  const apiUrl = useApiUrl();
  const products = useQuery(apiQuery<ShopProductItem[]>(apiUrl(SHOP_PRODUCTS_URL)));

  if (products.isPending) return <Loading />;
  if (products.data === undefined) return <LoadFailed onRetry={() => void products.refetch()} />;
  return (
    <>
      <PageTitle lead={t('site.shop.lead')}>{t('site.shop.title')}</PageTitle>
      <p className="mb-6 flex flex-wrap gap-x-6 gap-y-2">
        <Link to={to(SHOP_LIBRARY_PATH)} className={standaloneLinkClass}>
          {t('site.shop.library.link')}
        </Link>
        <Link to={to(ORDERS_PATH)} className={standaloneLinkClass}>
          {t('site.shop.orders.link')}
        </Link>
      </p>
      <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3" data-site-shop-products="">
        {products.data.map((item) => (
          <li
            key={item.id}
            className="border-line bg-surface rounded-card shadow-card flex flex-col gap-2 border p-5"
          >
            <h2 className="text-lg font-bold">
              <Link to={to(shopProductPath(item.id))} className={standaloneLinkClass}>
                {item.name}
              </Link>
            </h2>
            <p className="text-text-muted">{item.summary}</p>
            <p>
              <ShopPrice item={item} />
            </p>
          </li>
        ))}
      </ul>
    </>
  );
}

/** 상품 상세 (`/shop/:id`). 청약철회가 제한되는 상품이면 주문하기 전에 그 사실을 표시한다 */
export function ShopProductPage() {
  const t = useT(shopI18n);
  const to = useLocalePath();
  const apiUrl = useApiUrl();
  const { id } = useParams();
  const product = useQuery(apiQuery<ShopProductDetail>(apiUrl(shopProductUrl(id))));

  if (product.isPending) return <Loading />;
  if (isLoadFailed(product)) {
    return isNotFound(product.error) ? (
      <NotFoundPage />
    ) : (
      <LoadFailed onRetry={() => void product.refetch()} />
    );
  }
  const { item, description, supply, facts, withdrawalNotice, preview } = product.data;
  return (
    <article className="flex max-w-3xl flex-col gap-6" data-site-shop-product={item.id}>
      <PageTitle lead={item.summary}>{item.name}</PageTitle>
      <p>{description}</p>
      <dl className="border-line divide-line divide-y border-y">
        {[
          { label: t('site.shop.price'), value: <ShopPrice item={item} /> },
          ...facts,
          { label: t('site.shop.supply'), value: supply },
        ].map(({ label, value }) => (
          <div key={label} className="grid gap-x-4 gap-y-1 py-3 sm:grid-cols-4">
            <dt className="font-bold">{label}</dt>
            <dd className="sm:col-span-3">{value}</dd>
          </div>
        ))}
      </dl>
      {preview !== null && (
        <section>
          <h2 className="mb-2 text-xl font-bold">{t('site.shop.preview')}</h2>
          <p>{preview}</p>
        </section>
      )}
      {withdrawalNotice !== null && (
        <Notice tone="warning" title={t('site.shop.withdrawal')}>
          {withdrawalNotice}
        </Notice>
      )}
      <p className="flex flex-wrap items-center gap-x-6 gap-y-3">
        <Link to={to(shopOrderPath(item.id))} className={primaryButtonClass}>
          {t(item.method === 'QUOTE' ? 'site.shop.quote.link' : 'site.shop.order.link')}
        </Link>
        <Link to={to(SHOP_PATH)} className={standaloneLinkClass}>
          {t('site.shop.back')}
        </Link>
      </p>
    </article>
  );
}
