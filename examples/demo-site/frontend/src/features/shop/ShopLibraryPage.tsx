import { api, apiQuery, isApiError } from '@isaacwell/kasl/api';
import { focusByCode, useT } from '@isaacwell/kasl/headless';
import { useMemberLoginRedirect } from '@isaacwell/kasl/member';
import { useApiUrl, useLocalePath } from '@isaacwell/kasl/site';
import {
  ConfirmDialog,
  DateText,
  LoadFailed,
  Loading,
  PageTitle,
  alertClass,
  standaloneLinkClass,
  subtleButtonClass,
} from '@isaacwell/kasl/site-ui';
import { ToneIcon } from '@isaacwell/kasl/ui';
import { useQuery } from '@tanstack/react-query';
import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router';
import { shopI18n } from './messages.ts';
import {
  SHOP_ENTITLEMENTS_URL,
  SHOP_PATH,
  type ShopContent,
  type ShopEntitlementItem,
  shopEntitlementOpenUrl,
} from './api.ts';

/**
 * 내 콘텐츠 (`/shop-library`). 처음 열람하면 청약철회가 제한되는 상품은 열람하기 전에 그 사실을 다시 알리고 확인받는다.
 */
export function ShopLibraryPage() {
  const t = useT(shopI18n);
  const to = useLocalePath();
  const apiUrl = useApiUrl();
  const items = useQuery({
    ...apiQuery<ShopEntitlementItem[]>(apiUrl(SHOP_ENTITLEMENTS_URL)),
    retry: false,
    staleTime: 0,
  });
  const redirecting = useMemberLoginRedirect(items.error);
  const [asking, setAsking] = useState<ShopEntitlementItem | null>(null);
  const [content, setContent] = useState<ShopContent | null>(null);
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  const heading = useRef<HTMLHeadingElement>(null);
  useEffect(() => {
    if (content !== null && heading.current !== null) focusByCode(heading.current);
  }, [content]);

  if (items.isPending || redirecting) return <Loading />;
  if (items.data === undefined) return <LoadFailed onRetry={() => void items.refetch()} />;

  const read = async (item: ShopEntitlementItem) => {
    if (busy) return;
    setBusy(true);
    setFailure(null);
    try {
      const opened = await api.post<ShopContent>(apiUrl(shopEntitlementOpenUrl(item.id)), {});
      setAsking(null);
      setContent(opened);
      void items.refetch();
    } catch (error) {
      setFailure(
        isApiError(error) && error.kind !== 'server' && error.detail !== undefined
          ? error.detail
          : t('site.shop.library.failed'),
      );
    } finally {
      setBusy(false);
    }
  };
  return (
    <>
      <PageTitle lead={t('site.shop.library.lead')}>{t('site.shop.library.title')}</PageTitle>
      <p role="alert" className={failure === null || asking !== null ? undefined : alertClass}>
        {failure !== null && asking === null && (
          <>
            <ToneIcon tone="danger" />
            <span>{failure}</span>
          </>
        )}
      </p>
      {items.data.length === 0 ? (
        <p>{t('site.shop.library.empty')}</p>
      ) : (
        <ul className="border-line divide-line divide-y border-y" data-site-shop-library="">
          {items.data.map((item) => (
            <li key={item.id} className="flex flex-wrap items-center justify-between gap-4 py-4">
              <div>
                <p className="text-lg font-bold">{item.name}</p>
                <p className="text-text-muted">
                  {t('site.shop.library.granted')}
                  {': '}
                  <DateText value={item.grantedAt} />
                  {item.openedAt !== null && (
                    <span className="block">
                      {t('site.shop.library.opened')}
                      {': '}
                      <DateText value={item.openedAt} />
                    </span>
                  )}
                </p>
              </div>
              <button
                type="button"
                className={subtleButtonClass}
                aria-label={t('site.shop.library.open.name', { name: item.name })}
                onClick={() => {
                  setFailure(null);
                  if (item.openedAt === null && item.withdrawalNotice !== null) setAsking(item);
                  else void read(item);
                }}
              >
                {t('site.shop.library.open')}
              </button>
            </li>
          ))}
        </ul>
      )}
      {content !== null && (
        <article className="mt-10 max-w-3xl" data-site-shop-content="">
          <h2 ref={heading} tabIndex={-1} className="mb-3 text-2xl font-bold">
            {content.name}
          </h2>
          <p>{content.content}</p>
        </article>
      )}
      <p className="mt-8">
        <Link to={to(SHOP_PATH)} className={standaloneLinkClass}>
          {t('site.shop.back')}
        </Link>
      </p>
      <ConfirmDialog
        open={asking !== null}
        title={t('site.shop.library.start.title')}
        description={asking?.withdrawalNotice ?? ''}
        confirmLabel={t('site.shop.library.start')}
        cancelLabel={t('site.shop.library.cancel')}
        busy={busy}
        error={failure}
        onConfirm={() => {
          if (asking !== null) void read(asking);
        }}
        onCancel={() => {
          if (busy) return;
          setFailure(null);
          setAsking(null);
        }}
      />
    </>
  );
}
