// 일부러 규칙을 어긴 페이지들. 빌드가 잡는지 보는 데만 쓴다.
import { useT } from '@isaacwell/kasl/headless';
import { PageHeading } from '@isaacwell/kasl/site';
import { Suspense } from 'react';
import { i18n } from '../../i18n.ts';

/** 그리는 도중에 브라우저 전용 값을 쓴다 (Node에는 window가 없다) */
export function BrokenWindowPage() {
  const t = useT(i18n);
  return (
    <PageHeading>
      {t('broken.title')} {window.innerWidth}
    </PageHeading>
  );
}

function Thrower(): never {
  throw new Error('KASL_FIXTURE_SUSPENSE_ERROR');
}

/** Suspense 안에서 오류가 난다. 그냥 두면 대체 화면이 HTML로 나간다 */
export function BrokenSuspensePage() {
  const t = useT(i18n);
  return (
    <>
      <PageHeading>{t('broken.title')}</PageHeading>
      <Suspense fallback={<p>{t('notice.loading')}</p>}>
        <Thrower />
      </Suspense>
    </>
  );
}

/** <style> 블록을 끼워 넣는다 (CSP가 막는다) */
export function BrokenStylePage() {
  const t = useT(i18n);
  return (
    <>
      <PageHeading>{t('broken.title')}</PageHeading>
      <style>{'p { margin: 0 }'}</style>
    </>
  );
}
