import { apiQuery } from '@isaacwell/kasl/api';
import { useT } from '@isaacwell/kasl/headless';
import { Image, useApiUrl } from '@isaacwell/kasl/site';
import { useQuery } from '@tanstack/react-query';
import { i18n } from '../../i18n.ts';
import { LoadFailed, Loading, PageTitle, SingleLanguageContent } from '@isaacwell/kasl/site-ui';
import { EXAMPLE_ORDERED_URL } from './api.ts';
import type { ExampleOrderedView } from './types.ts';

/**
 * 견본 정렬 목록 (`/example-ordered`, 데이터 페이지). 관리자가 정한 순서 그대로 보인다.
 * 항목은 언어별로 두지 않으므로 `SingleLanguageContent`로 감싼다: 다른 언어의 화면에서 한 언어로만 있다고 알리고 내용의 언어를 `lang`으로 적는다.
 * 이미지는 코어의 `<Image>`로 그린다: `srcset`, 크기(자리를 미리 잡는다), 대체 텍스트가 서버가 준 값 그대로 들어간다.
 */
export function ExampleOrderedListPage() {
  const t = useT(i18n);
  const apiUrl = useApiUrl();
  const list = useQuery(apiQuery<ExampleOrderedView[]>(apiUrl(EXAMPLE_ORDERED_URL)));

  if (list.isPending) return <Loading />;
  if (list.isError) return <LoadFailed onRetry={() => void list.refetch()} />;
  return (
    <>
      <PageTitle>{t('site.example-ordered.title')}</PageTitle>
      {list.data.length === 0 ? (
        <p>{t('site.example-ordered.public.empty')}</p>
      ) : (
        <SingleLanguageContent>
          <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {list.data.map((item) => (
              <li
                key={item.id}
                className="border-line bg-surface-raised rounded-card flex flex-col gap-2 border p-4"
              >
                {item.image !== null && (
                  <Image
                    file={item.image}
                    slot="content"
                    sizes="(min-width: 1024px) 22rem, (min-width: 640px) 50vw, 100vw"
                    className="rounded-control h-auto w-full"
                  />
                )}
                <h2 className="text-xl font-bold">{item.name}</h2>
                {item.description !== '' && <p>{item.description}</p>}
              </li>
            ))}
          </ul>
        </SingleLanguageContent>
      )}
    </>
  );
}
