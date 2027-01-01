import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type ReactNode, useState } from 'react';
import { api } from '../api/client.ts';
import { apiKey } from '../api/query.ts';
import type { PublicBusinessInfo, PublicBusinessInfoView } from '../api/types.ts';
import { NewWindowLink } from '../headless/NewWindowLink.tsx';
import { useKaslT } from '../i18n/react.tsx';
import { useApiUrl } from '../routing/RouterShell.tsx';
import { useSite } from './context.tsx';
import { useHydrated } from './DataSection.tsx';

/** 사업자 정보의 공개 API (`BusinessInfoPublicController`). 관리자가 적었으면 모든 공개 페이지의 첫 HTML에 응답이 실려 온다 */
export const BUSINESS_INFO_URL = '/api/public/business-info';

/** 금융감독원 웹사이트. 결제대금예치를 제공하는 사업자의 전자금융업 등록 여부를 확인한다 */
export const FSS_URL = 'https://www.fss.or.kr';

/** 공정거래위원회의 통신판매 사업자정보 조회 화면 */
export function businessCheckUrl(registrationNumber: string): string {
  return `https://www.ftc.go.kr/bizCommPop.do?wrkr_no=${registrationNumber.replaceAll('-', '')}`;
}

/**
 * 첫 HTML에 실린 사업자 정보. 실린 것이 없으면 API를 부르지 않는다(`always`면 부른다). 미리 만든 HTML에 이어 붙는 첫 렌더에서는 null이다.
 * 주문 화면이 판매자의 정보와 문의처를 같은 조회로 표시한다
 */
export function useBusinessInfo(always: boolean): PublicBusinessInfo | null {
  const { config } = useSite();
  const apiUrl = useApiUrl();
  const url = apiUrl(BUSINESS_INFO_URL);
  const queryClient = useQueryClient();
  // 첫 HTML에 어느 언어의 응답이든 실려 있었는지: 서버는 적은 정보가 있을 때만 싣는다
  const [seeded] = useState(() =>
    queryClient
      .getQueryCache()
      .findAll({ queryKey: [BUSINESS_INFO_URL] })
      .some((query) => query.state.data !== undefined),
  );
  const result = useQuery({
    queryKey: apiKey(url),
    queryFn: ({ signal }) => api.get<PublicBusinessInfoView>(url, { signal }).catch(() => null),
    enabled: config.sells === true && (seeded || always),
    retry: false,
    staleTime: Infinity,
    refetchOnWindowFocus: false,
  });
  const hydrated = useHydrated();
  return config.sells === true && hydrated ? (result.data?.info ?? null) : null;
}

export interface BusinessInfoProps {
  /** 바깥 상자의 클래스 */
  className?: string;
  /** 링크의 클래스 */
  linkClassName?: string;
}

/**
 * 판매자의 정보(전자상거래법 제10조 ①, 제13조 ①)와 구매안전서비스의 가입 표시. 기본 배치(`DefaultLayout`)는 푸터의 연락처 다음에
 * 둔다. 배치를 바꾼 사이트는 모든 페이지의 푸터에 이 부품을 둔다: 빠뜨리면 빌드가 실패한다(`checkBusinessInfo`).
 *
 * - 물건이나 유료 서비스를 파는 사이트(`config.sells`)가 아니면 아무것도 그리지 않는다.
 * - 관리자가 아직 적지 않았으면 빈 자리만 둔다. 미리 만든 HTML에도 빈 자리만 있다(값은 요청할 때 서버가 싣는다).
 * - 값은 관리자가 적은 한국어라 `lang="ko"`를 붙인다(WCAG 3.1.2). 이름은 화면의 언어로 적는다.
 * - 구매안전서비스는 사업자 정보 바로 옆(좁은 화면은 아래)에 테두리와 제목이 있는 상자로 둔다: 글자 크기는 사업자 정보와 같고, 색만으로
 *   구분하지 않는다(구매안전서비스에 대한 통신판매업자의 표시·광고 또는 고지의 방법에 관한 고시 Ⅲ).
 */
export function BusinessInfo({ className, linkClassName }: BusinessInfoProps) {
  const { config } = useSite();
  const info = useBusinessInfo(false);
  if (config.sells !== true) return null;
  return (
    <div data-kasl-business-info="" className={className}>
      {info !== null && <BusinessInfoDetails info={info} linkClassName={linkClassName} />}
    </div>
  );
}

/** 사업자 정보의 모양. 공개 화면의 자리(`BusinessInfo`)와 견본 화면이 함께 쓴다 */
export function BusinessInfoDetails({
  info,
  linkClassName,
}: {
  info: PublicBusinessInfo;
  linkClassName: string | undefined;
}) {
  const t = useKaslT();
  const report = info.mailOrder;
  return (
    <div className="grid items-start gap-x-8 gap-y-4 md:grid-cols-2">
      <dl aria-label={t('kasl.businessInfo.label')} className="min-w-0">
        {info.tradeName !== null && (
          <Row name={t('kasl.businessInfo.tradeName')}>{info.tradeName}</Row>
        )}
        <Row name={t('kasl.businessInfo.representative')}>{info.representative}</Row>
        <Row name={t('kasl.businessInfo.address')}>{info.address}</Row>
        {info.complaintAddress !== null && (
          <Row name={t('kasl.businessInfo.complaintAddress')}>{info.complaintAddress}</Row>
        )}
        <Row name={t('kasl.businessInfo.phone')}>
          <a href={`tel:${info.phone.replaceAll(/[^0-9+]/g, '')}`} className={linkClassName}>
            {info.phone}
          </a>
        </Row>
        <Row name={t('kasl.businessInfo.email')}>
          <a href={`mailto:${info.email}`} className={linkClassName}>
            {info.email}
          </a>
        </Row>
        <Row
          name={t('kasl.businessInfo.registrationNumber')}
          after={
            <NewWindowLink
              href={businessCheckUrl(info.registrationNumber)}
              className={linkClassName}
            >
              {t('kasl.businessInfo.check')}
            </NewWindowLink>
          }
        >
          {info.registrationNumber}
        </Row>
        {report !== null &&
          (report.exempt ? (
            <div>
              <dt className="inline">{t('kasl.businessInfo.mailOrder')}</dt>{' '}
              <dd className="inline">{t('kasl.businessInfo.mailOrder.exempt')}</dd>
            </div>
          ) : (
            <Row name={t('kasl.businessInfo.mailOrder')}>
              {report.number} ({report.agency})
            </Row>
          ))}
        <Row name={t('kasl.businessInfo.hostingProvider')}>{info.hostingProvider}</Row>
      </dl>
      {info.purchaseSafety !== null && (
        <SafePurchaseBox safety={info.purchaseSafety} linkClassName={linkClassName} />
      )}
    </div>
  );
}

function Row({ name, children, after }: { name: string; children: ReactNode; after?: ReactNode }) {
  return (
    <div>
      <dt className="inline">{name}</dt>{' '}
      <dd className="inline wrap-anywhere">
        <span lang="ko">{children}</span>
        {after !== undefined && <> {after}</>}
      </dd>
    </div>
  );
}

type SafePurchase = NonNullable<PublicBusinessInfo['purchaseSafety']>;

function SafePurchaseBox({
  safety,
  linkClassName,
  children,
}: {
  safety: SafePurchase;
  linkClassName: string | undefined;
  children?: ReactNode;
}) {
  const t = useKaslT();
  return (
    <div
      role="group"
      aria-label={t('kasl.businessInfo.safety')}
      className="border-line-strong rounded-control text-text max-w-prose min-w-0 border p-3"
      data-kasl-safe-purchase=""
    >
      <p className="font-bold">{t('kasl.businessInfo.safety')}</p>
      <p>{t('kasl.businessInfo.safety.body')}</p>
      <dl>
        <Row name={t('kasl.businessInfo.safety.provider')}>{safety.provider}</Row>
        {safety.registrationNumber !== null && (
          <Row name={t('kasl.businessInfo.safety.registration')}>{safety.registrationNumber}</Row>
        )}
      </dl>
      {children}
      <p>
        <NewWindowLink href={safety.url} className={linkClassName}>
          {t('kasl.businessInfo.safety.check')}
        </NewWindowLink>
      </p>
    </div>
  );
}

export interface SafePurchaseNoticeProps {
  /** 링크의 클래스 */
  linkClassName?: string;
}

/**
 * 결제 화면의 구매안전서비스 고지. 사이트가 만든 결제 화면에서 **결제 수단을 선택하는 칸 바로 위**에 둔다(고시 Ⅳ: 소비자가 결제 수단을
 * 선택하기 전에 고지한다). 가입하지 않았거나 대상이 아니면 아무것도 그리지 않는다.
 *
 * 결제대금예치이면 제공 사업자의 등록 여부를 금융감독원 웹사이트에서 확인할 수 있다는 것과 그 주소를 함께 알린다.
 */
export function SafePurchaseNotice({ linkClassName }: SafePurchaseNoticeProps) {
  const t = useKaslT();
  const safety = useBusinessInfo(true)?.purchaseSafety ?? null;
  if (safety === null) return null;
  return (
    <SafePurchaseBox safety={safety} linkClassName={linkClassName}>
      {safety.registrationNumber !== null && (
        <p>
          {t('kasl.businessInfo.safety.fss')}{' '}
          <NewWindowLink href={FSS_URL} className={linkClassName}>
            {FSS_URL}
          </NewWindowLink>
        </p>
      )}
    </SafePurchaseBox>
  );
}
