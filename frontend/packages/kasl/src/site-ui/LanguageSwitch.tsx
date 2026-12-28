import { useLocaleLinks } from '../routing/RouterShell.tsx';
import { Link } from 'react-router';
import { useSiteUiT } from './messages/index.ts';

/**
 * 언어 전환. 켜진 언어가 하나뿐이면 그리지 않는다.
 * 언어 이름은 각 언어의 말로 적고(`lang`으로 그 언어임을 알린다), 지금 언어는 굵기·밑줄과 `aria-current`로 알린다.
 * 목록·고정 페이지는 같은 주소의 그 언어판으로, 글 상세는 그 언어의 첫 화면으로 간다.
 */
export function LanguageSwitch() {
  const t = useSiteUiT();
  const links = useLocaleLinks();
  if (links.length === 0) return null;
  return (
    <nav aria-label={t('kasl.shell.language.label')}>
      <ul className="flex flex-wrap gap-1">
        {links.map((link) => (
          <li key={link.locale}>
            <Link
              to={link.href}
              lang={link.locale}
              hrefLang={link.locale}
              aria-current={link.current ? 'true' : undefined}
              className="rounded-control hover:kasl-overlay-fill inline-flex min-h-11 items-center px-2.5 decoration-2 underline-offset-8 transition-colors aria-[current=true]:font-bold aria-[current=true]:underline"
            >
              {link.label}
            </Link>
          </li>
        ))}
      </ul>
    </nav>
  );
}
