import { useId } from 'react';
import { Link } from 'react-router';
import { useLocalePath } from '../routing/RouterShell.tsx';
import type { SiteModule } from '../site/define.ts';
import { LoadFailed, Loading, standaloneLinkClass } from '../site-ui/parts.tsx';
import { ORDERS_PATH } from './api.ts';
import { useCommerceShellT } from './messages/shell.ts';
import { createCommerceRoutes } from './routes.tsx';

/*
 * `@isaacwell/kasl/commerce/site`: 주문·결제(선택 모듈 `kasl-commerce`)의 사이트 묶음.
 * `defineSite({ modules: [moderation(), member(), commerce()] })`로 넣으면 구매자 화면(`/orders/…`)과 회원 내 정보의 "주문 내역" 링크가 더해진다.
 * 회원 모듈(`member()`)이 함께 있어야 한다. 관리자 화면은 관리자 진입 파일이 `@isaacwell/kasl/commerce/admin`에서 불러온다. 백엔드에
 * `kasl-commerce` 의존성이 함께 있어야 한다.
 */

/** 내 정보의 "문의와 기록"에 두는 주문 내역의 링크 */
function MemberOrders() {
  const t = useCommerceShellT();
  const to = useLocalePath();
  const id = useId();
  return (
    <section
      aria-labelledby={id}
      className="border-line flex flex-col gap-4 border-t pt-6"
      data-kasl-member-orders=""
    >
      <h2 id={id} className="text-xl font-bold">
        {t('kasl.commerce.list.title')}
      </h2>
      <p>{t('kasl.commerce.member.body')}</p>
      <p>
        <Link to={to(ORDERS_PATH)} className={standaloneLinkClass}>
          {t('kasl.commerce.member.link')}
        </Link>
      </p>
    </section>
  );
}

/** 주문·결제 모듈의 사이트 묶음 */
export function commerce(): SiteModule {
  return {
    id: 'commerce',
    routes: createCommerceRoutes({ loading: Loading, failed: LoadFailed }),
    layout: { memberSections: MemberOrders },
  };
}
