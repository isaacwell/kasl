import { useState } from 'react';
import { Link, useParams } from 'react-router';
import { NewWindowLink } from '../headless/NewWindowLink.tsx';
import { announce } from '../headless/a11y/live-region.tsx';
import { formatDateTime } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { useLocalePath } from '../routing/RouterShell.tsx';
import { PageTitle, linkClass, standaloneLinkClass, subtleButtonClass } from '../site-ui/parts.tsx';
import { Notice } from '../ui/Alert.tsx';
import { type ContractDocument, memberOrderUrl, orderPath } from './api.ts';
import { useCommerceT } from './messages/index.ts';
import { type CommercePageProps, actionsClass, pageClass, useMemberData } from './parts.tsx';

/**
 * 문서에 있는 이 사이트의 주소(적용되는 이용약관의 버전)를 링크로 표시한다. 문서에는 판매자와 구매자가 입력한 글도 있으므로 다른 사이트의
 * 주소는 글자로 둔다.
 */
function siteLinks(text: string) {
  return text.split(/(https?:\/\/\S+)/u).map((piece, index) =>
    piece.startsWith(`${window.location.origin}/`) ? (
      <NewWindowLink key={index} href={piece} className={linkClass}>
        {piece}
      </NewWindowLink>
    ) : (
      piece
    ),
  );
}

/**
 * 계약 내용을 적은 문서(`/orders/:orderNumber/contract`). 이메일로 보낸 것과 같은 내용이다. 구매자가 열람하고 인쇄하거나 파일로
 * 저장한다(전자상거래법 제13조 ②). 인쇄하면 버튼과 링크는 제외된다.
 */
export function OrderContractPage(page: CommercePageProps) {
  const { orderNumber = '' } = useParams();
  const t = useCommerceT();
  const locale = useLocale();
  const to = useLocalePath();
  const [saved, setSaved] = useState(false);
  const contract = useMemberData<ContractDocument>(memberOrderUrl(orderNumber, 'contract'), page);
  if (contract.data === undefined) return contract.view;
  const { text, createdAt, sentAt, deliveryFailedAt, rewritten, locale: written } = contract.data;
  const save = () => {
    // 메모장에서도 한글이 깨지지 않게 UTF-8 표시(BOM)를 앞에 둔다
    const url = URL.createObjectURL(
      new Blob(['\uFEFF', text], { type: 'text/plain;charset=utf-8' }),
    );
    const link = document.createElement('a');
    link.href = url;
    link.download = t('kasl.commerce.contract.fileName', { number: orderNumber });
    link.click();
    URL.revokeObjectURL(url);
    setSaved(true);
    announce(t('kasl.commerce.contract.saved'));
  };
  return (
    <div className={pageClass} data-kasl-order-contract="">
      <PageTitle lead={t('kasl.commerce.contract.lead')}>
        {t('kasl.commerce.contract.title')}
      </PageTitle>
      {sentAt !== null ? (
        <p>{t('kasl.commerce.contract.sentAt', { date: formatDateTime(sentAt, locale) })}</p>
      ) : (
        deliveryFailedAt !== null && (
          <Notice tone="warning">{t('kasl.commerce.contract.failed')}</Notice>
        )
      )}
      {rewritten && (
        <p>{t('kasl.commerce.contract.rewritten', { date: formatDateTime(createdAt, locale) })}</p>
      )}
      <div className={actionsClass}>
        <button
          type="button"
          className={subtleButtonClass}
          onClick={() => {
            window.print();
          }}
        >
          {t('kasl.commerce.contract.print')}
        </button>
        <button type="button" className={subtleButtonClass} onClick={save}>
          {t('kasl.commerce.contract.save')}
        </button>
      </div>
      {saved && <p className="print:hidden">{t('kasl.commerce.contract.saved')}</p>}
      <div
        className="border-line rounded-card border p-4 wrap-anywhere whitespace-pre-wrap"
        data-kasl-order-contract-text=""
        // 문서는 주문할 때의 언어로 작성되어 화면의 언어와 다를 수 있다
        {...(written === locale ? {} : { lang: written })}
      >
        {siteLinks(text)}
      </div>
      <Link to={to(orderPath(orderNumber))} className={`${standaloneLinkClass} print:hidden`}>
        {t('kasl.commerce.toDetail')}
      </Link>
    </div>
  );
}
