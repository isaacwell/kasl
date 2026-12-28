import type { FormFieldBinding } from '../headless/form.ts';
import { NewWindowLink } from '../headless/NewWindowLink.tsx';
import { formatDate } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { useLocalePath } from '../routing/RouterShell.tsx';
import { TERMS_PATH, termsVersionPath } from '../site/Terms.tsx';
import { useMemberT } from './messages/index.ts';
import { CheckRow, type MemberClassNames } from './parts.tsx';
import type { MemberSignupOptions } from './types.ts';

/**
 * 이용약관을 새 창으로 여는 링크. 같은 탭에서 열면 가입 화면을 떠나 적은 값이 사라진다(적은 값은 이 기기에 저장하지 않는다)
 */
export function TermsLink({
  classNames,
  version,
  children,
}: {
  classNames: MemberClassNames;
  /** 보일 버전. 주지 않으면 지금 시행 중인 약관이다 */
  version?: number;
  children: string;
}) {
  const to = useLocalePath();
  return (
    <NewWindowLink
      href={to(version === undefined ? TERMS_PATH : termsVersionPath(version))}
      className={classNames.link}
      data-kasl-member-terms-link=""
    >
      {children}
    </NewWindowLink>
  );
}

/**
 * 가입할 때의 이용약관 동의(필수). 계약의 동의라 개인정보의 선택 동의와 다른 묶음으로 두고, 한 번에 모두 체크하는 칸은 두지 않는다
 * (개인정보 보호법 제22조 ①의 구분 동의). 레이블의 버전이 서버로 보내는 버전이다
 */
export function TermsAgreementField({
  options,
  classNames,
  ...field
}: FormFieldBinding<boolean> & {
  options: Pick<MemberSignupOptions, 'termsVersion' | 'termsEffectiveFrom'>;
  classNames: MemberClassNames;
}) {
  const t = useMemberT();
  const locale = useLocale();
  return (
    <fieldset className={classNames.fieldset} data-kasl-member-terms="">
      <legend className={classNames.legend}>{t('kasl.member.signup.terms.legend')}</legend>
      <p className={classNames.help}>{t('kasl.member.signup.terms.help')}</p>
      <p>
        <TermsLink classNames={classNames}>{t('kasl.member.signup.terms.view')}</TermsLink>
      </p>
      <CheckRow
        label={t('kasl.member.signup.terms.agree', {
          version: options.termsVersion ?? '',
          date:
            options.termsEffectiveFrom === null
              ? ''
              : formatDate(options.termsEffectiveFrom, locale),
        })}
        required
        {...field}
        classNames={classNames}
      />
    </fieldset>
  );
}
