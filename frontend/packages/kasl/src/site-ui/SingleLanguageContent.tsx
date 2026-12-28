import type { ReactNode } from 'react';
import { useKaslT, useLocale } from '../i18n/react.tsx';
import { useDefaultLocale } from '../routing/RouterShell.tsx';
import { ToneIcon } from '../ui/Alert.tsx';

export interface SingleLanguageContentProps {
  children: ReactNode;
  /** 안내 줄의 클래스 */
  noticeClassName?: string | undefined;
}

/**
 * 언어별로 두지 않는 글(처리방침, 언어 열이 없는 목록)을 감싼다. 화면의 언어가 기본 언어가 아니면
 * 한 언어로만 있다는 안내를 화면의 언어로 보이고, 글에는 그 글의 언어를 `lang`으로 알린다(화면 낭독기가 맞는 발음으로 읽는다, WCAG 3.1.2).
 * 기본 언어의 화면에서는 자식만 그린다.
 */
export function SingleLanguageContent({ children, noticeClassName }: SingleLanguageContentProps) {
  const content = useDefaultLocale();
  if (content.current) return children;
  return (
    <>
      <SingleLanguageNotice noticeClassName={noticeClassName} />
      <div lang={content.locale}>{children}</div>
    </>
  );
}

/** 안내 줄만. 글과 화면의 문구가 섞인 화면(버전 비교표)이 쓴다: 그런 화면은 `lang`을 글마다 직접 붙인다 */
export function SingleLanguageNotice({
  noticeClassName,
}: Pick<SingleLanguageContentProps, 'noticeClassName'>) {
  const t = useKaslT();
  const locale = useLocale();
  const content = useDefaultLocale();
  if (content.current) return null;
  const language =
    new Intl.DisplayNames([locale], { type: 'language' }).of(content.locale) ?? content.locale;
  return (
    <p className={noticeClassName} data-kasl-single-language="">
      <ToneIcon tone="info" />
      {t('kasl.locale.onlyIn', { languages: language })}
    </p>
  );
}
