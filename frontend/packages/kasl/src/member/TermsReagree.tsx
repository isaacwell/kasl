import { useQueryClient } from '@tanstack/react-query';
import { useEffect, useId, useState } from 'react';
import { Link, useLocation } from 'react-router';
import { api as defaultClient } from '../api/client.ts';
import { ProblemCode, hasProblemCode } from '../api/errors.ts';
import { apiKey } from '../api/query.ts';
import { announce } from '../headless/a11y/live-region.tsx';
import { formatDate } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { useLocalePath } from '../routing/RouterShell.tsx';
import { setMemberTermsUnagreed, useMemberTermsUnagreed } from '../site/member-terms.ts';
import { ToneIcon } from '../ui/Alert.tsx';
import { MEMBER_ME_PATH, MEMBER_ME_URL, type MemberApi } from './api.ts';
import { useMemberHint } from './MemberSession.tsx';
import { useMemberT } from './messages/index.ts';
import { type MemberClassNames, describeFailure } from './parts.tsx';
import { TermsLink } from './terms-parts.tsx';
import type { MemberMe } from './types.ts';

/**
 * 머리글 아래의 띠: 바뀐 이용약관에 아직 동의하지 않은 회원에게 모든 화면에서 보인다. 동의하는 자리는 내 정보라 그 화면에서는 보이지 않는다.
 *
 * 화면을 열 때마다 읽히지 않게 이름 있는 구역으로 둔다. 쓰는 사이 약관이 시행돼 요청이 막혔을 때만 알림 영역으로도 읽는다.
 */
export function MemberTermsBanner({ classNames }: { classNames: Pick<MemberClassNames, 'link'> }) {
  const t = useMemberT();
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

/**
 * 내 정보 맨 위의 재동의 구역: 바뀐 약관과 전에 동의한 약관을 새 창으로 보고 동의한다. 동의하지 않을 때 할 수 있는 일도 함께 적는다.
 *
 * 누른 순간 그사이 새 버전이 시행됐으면(409 `terms-changed`) 동의로 치지 않고, 내 정보를 다시 읽어 바뀐 버전으로 다시 묻는다.
 * 초점은 누른 버튼에 남고 까닭은 버튼 앞의 알림이 읽는다.
 */
export function TermsReagreePanel({
  api,
  me,
  version,
  classNames,
  onRefreshed,
  onAgreed,
}: {
  api: MemberApi;
  me: MemberMe;
  /** 지금 시행 중인 버전 */
  version: number;
  classNames: MemberClassNames;
  /** 약관이 또 바뀌어 내 정보를 다시 읽었다 */
  onRefreshed: (me: MemberMe) => void;
  onAgreed: (me: MemberMe, message: string) => void;
}) {
  const t = useMemberT();
  const locale = useLocale();
  const id = useId();
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  const agree = async () => {
    if (busy) return;
    setBusy(true);
    setFailure(null);
    try {
      const next = await api.agreeTerms(version);
      onAgreed(next, t('kasl.member.terms.reagree.done', { version }));
      return;
    } catch (error) {
      if (!hasProblemCode(error, ProblemCode.termsChanged)) {
        setFailure(describeFailure(error, t));
        return;
      }
    } finally {
      setBusy(false);
    }
    try {
      const latest = await api.me();
      onRefreshed(latest);
      setFailure(
        t('kasl.member.terms.reagree.changed', { version: latest.terms.currentVersion ?? '' }),
      );
    } catch (error) {
      setFailure(describeFailure(error, t));
    }
  };
  return (
    <section aria-labelledby={id} className={classNames.fieldset} data-kasl-member-reagree="">
      <h2 id={id} className={classNames.sectionTitle}>
        {t('kasl.member.terms.reagree.title')}
      </h2>
      <p>
        {t('kasl.member.terms.reagree.body', {
          version,
          date:
            me.terms.currentEffectiveFrom === null
              ? ''
              : formatDate(me.terms.currentEffectiveFrom, locale),
        })}
      </p>
      <ul className={classNames.list}>
        <li>
          <TermsLink classNames={classNames} version={version}>
            {t('kasl.member.terms.reagree.viewNew', { version })}
          </TermsLink>
        </li>
        <li>
          <TermsLink classNames={classNames} version={me.terms.agreedVersion}>
            {t('kasl.member.terms.reagree.viewAgreed', { version: me.terms.agreedVersion })}
          </TermsLink>
        </li>
      </ul>
      <p>{t('kasl.member.terms.reagree.minor')}</p>
      <p role="alert" className={failure === null ? undefined : classNames.alert}>
        {failure !== null ? <ToneIcon tone="danger" /> : null}
        {failure ?? ''}
      </p>
      <p className={classNames.actions}>
        <button
          type="button"
          className={classNames.button}
          aria-disabled={busy ? true : undefined}
          onClick={() => void agree()}
        >
          {t('kasl.member.terms.reagree.agree')}
        </button>
      </p>
      <p>{t('kasl.member.terms.reagree.decline')}</p>
    </section>
  );
}
