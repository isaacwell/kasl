import { useId, useState } from 'react';
import { ProblemCode, hasProblemCode } from '../api/errors.ts';
import { formatDate } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { ToneIcon } from '../ui/Alert.tsx';
import type { MemberApi } from './api.ts';
import { useMemberT } from './messages/index.ts';
import { type MemberClassNames, describeFailure } from './parts.tsx';
import { TermsLink } from './terms-parts.tsx';
import type { MemberMe } from './types.ts';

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
