import { useQueryClient } from '@tanstack/react-query';
import { useEffect } from 'react';
import { Link, useLocation } from 'react-router';
import { api as defaultClient } from '../api/client.ts';
import { apiKey } from '../api/query.ts';
import { announce } from '../headless/a11y/live-region.tsx';
import { useLocalePath } from '../routing/RouterShell.tsx';
import { setMemberTermsUnagreed, useMemberTermsUnagreed } from '../site/member-terms.ts';
import { ToneIcon } from '../ui/Alert.tsx';
import { MEMBER_ME_PATH, MEMBER_ME_URL } from './api.ts';
import { useMemberHint } from './MemberSession.tsx';
import { useMemberShellT } from './messages/shell.ts';
import type { MemberClassNames } from './parts.tsx';

/**
 * 머리글 아래의 띠: 바뀐 이용약관에 아직 동의하지 않은 회원에게 모든 화면에서 보인다. 동의하는 자리는 내 정보라 그 화면에서는 보이지 않는다.
 *
 * 화면을 열 때마다 읽히지 않게 이름 있는 구역으로 둔다. 쓰는 사이 약관이 시행돼 요청이 막혔을 때만 알림 영역으로도 읽는다.
 */
export function MemberTermsBanner({ classNames }: { classNames: Pick<MemberClassNames, 'link'> }) {
  const t = useMemberShellT();
  const to = useLocalePath();
  const { pathname } = useLocation();
  const queryClient = useQueryClient();
  const hinted = useMemberHint();
  const unagreed = useMemberTermsUnagreed();
  const text = t('kasl.member.terms.reagree.banner');
  useEffect(
    () =>
      defaultClient.use({
        onTermsAgreementRequired: () => {
          setMemberTermsUnagreed(true);
          announce(text);
          // 캐시의 내 정보는 시행 전에 받은 것이다: 내 정보 화면이 바로 동의를 묻게 다시 받는다
          void queryClient.invalidateQueries({ queryKey: apiKey(MEMBER_ME_URL) });
        },
      }),
    [queryClient, text],
  );
  // 다른 창이나 기기에서 동의하고 돌아왔을 수 있다. 동의해야 하는 동안만 이 창으로 돌아올 때마다 내 정보를 다시 받는다.
  // 창을 나란히 두면 `visibilitychange`가 없고 휴대전화는 `focus`가 없을 수 있어 둘 다 듣는다
  const awaiting = hinted && unagreed;
  useEffect(() => {
    if (!awaiting) return undefined;
    const onReturn = () => {
      if (document.visibilityState !== 'visible') return;
      void queryClient.refetchQueries(
        { queryKey: apiKey(MEMBER_ME_URL), type: 'active' },
        { cancelRefetch: false },
      );
    };
    window.addEventListener('focus', onReturn);
    document.addEventListener('visibilitychange', onReturn);
    return () => {
      window.removeEventListener('focus', onReturn);
      document.removeEventListener('visibilitychange', onReturn);
    };
  }, [awaiting, queryClient]);
  if (!hinted || !unagreed || pathname === to(MEMBER_ME_PATH)) return null;
  return (
    <section
      aria-label={t('kasl.member.terms.reagree.region')}
      className="border-line bg-surface-raised border-b"
      data-kasl-member-terms-banner=""
    >
      <div className="max-w-page mx-auto flex items-start gap-3 px-4 py-2 md:px-6">
        <ToneIcon tone="warning" />
        <p className="min-w-0">
          <strong>{text}</strong>{' '}
          <Link to={to(MEMBER_ME_PATH)} className={classNames.link}>
            {t('kasl.member.terms.reagree.bannerLink')}
          </Link>
        </p>
      </div>
    </section>
  );
}
