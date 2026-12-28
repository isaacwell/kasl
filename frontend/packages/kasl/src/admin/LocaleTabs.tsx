import { useKaslAdminT } from './messages/index.ts';
import type { ReactNode } from 'react';
import { FieldErrorIcon } from '../ui/form.tsx';
import { AdminTabs } from './parts.tsx';
import { useLanguageName } from './type-names.ts';

export interface LocaleTabsProps {
  /** 사이트가 켠 언어(BCP 47). 첫째가 기본 언어다 */
  locales: readonly string[];
  /** 선택한 언어. 상태는 쓰는 쪽이 갖는다(오류가 난 언어의 탭으로 옮기려면 이 값을 바꾼다) */
  value: string;
  onChange: (locale: string) => void;
  /** 입력을 확인해야 하는 언어(오류가 있는 탭). 탭 이름 뒤에 아이콘과 글로 알린다(색만으로 알리지 않는다) */
  invalid?: ReadonlySet<string>;
  /** 언어 하나의 입력란들. 언어가 하나인 사이트에서는 탭 없이 이것만 그린다 */
  children: (locale: string) => ReactNode;
}

/**
 * 언어별 입력 탭. 짧은 설정 문구(게시판 이름·설명, 분류 이름, 사이트 설정의 언어별 문구)를 언어마다 한 탭에서 입력한다.
 *
 * - 언어가 하나인 사이트에서는 탭이 없고 입력란이 그대로 보인다(다국어를 쓰지 않는 사이트는 겉이 달라지지 않는다).
 * - 탭 이름은 그 언어의 이름이고 기본 언어에는 "(기본)"을 붙인다. 동작은 공용 탭(APG Tabs: 화살표·Home·End)이다.
 * - 모든 언어의 입력란이 늘 그려져 있고 고르지 않은 탭은 숨긴다. 탭을 옮겨도 입력한 값은 그대로다.
 * - 오류가 있는 언어의 탭에는 오류 아이콘과 "확인 필요"를 붙인다. 화면은 오류가 난 언어의 탭을 열고 그 입력란으로 초점을 옮긴다.
 */
export function LocaleTabs({ locales, value, onChange, invalid, children }: LocaleTabsProps) {
  const t = useKaslAdminT();
  const languageName = useLanguageName();
  const [first] = locales;
  if (locales.length <= 1) return <>{children(first ?? value)}</>;
  return (
    <AdminTabs
      label={t('kasl.localeTabs.label')}
      value={value}
      onChange={onChange}
      items={locales.map((locale, index) => ({
        id: locale,
        label: (
          <>
            {index === 0
              ? t('kasl.localeTabs.default', { language: languageName(locale) })
              : languageName(locale)}
            {invalid?.has(locale) === true && (
              <span className="text-danger inline-flex items-center gap-1 text-sm font-medium">
                <FieldErrorIcon />
                {t('kasl.localeTabs.invalid')}
              </span>
            )}
          </>
        ),
        panel: <div className="flex flex-col gap-5">{children(locale)}</div>,
      }))}
    />
  );
}
