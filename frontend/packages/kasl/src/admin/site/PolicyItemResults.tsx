import type { PolicyEnforceItem } from '../../api/types.ts';
import { useLawBasis } from '../legal-basis.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { itemArticle, itemLabel, itemLaw, itemResultText, itemSummary } from './policy-checks.ts';

/** 필수 항목마다 시스템이 판정한 결과의 표. 접어 둔다. 시행 화면과 시행한 버전의 기록이 함께 쓴다 */
export function PolicyItemResults({
  summary,
  items,
}: {
  /** 펼치는 버튼의 글 */
  summary: string;
  items: readonly PolicyEnforceItem[];
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  return (
    <details className="border-line rounded-card max-w-3xl border" data-kasl-policy-item-results="">
      <summary className="hover:kasl-overlay-fill rounded-card min-h-10 cursor-pointer px-4 py-2 font-medium">
        {summary}
      </summary>
      <div className="px-4 pb-4">
        <table className="w-full table-fixed text-left wrap-anywhere">
          <caption className="mb-1 text-left font-medium">
            {t('kasl.policy.enforce.system.caption')}
          </caption>
          <thead>
            <tr>
              <th scope="col" className="border-line border-b p-2">
                {t('kasl.policy.enforce.system.column.item')}
              </th>
              <th scope="col" className="border-line border-b p-2">
                {t('kasl.policy.enforce.system.column.result')}
              </th>
            </tr>
          </thead>
          <tbody>
            {items.map((item) => {
              const { law, article } = lawBasis(
                itemLaw(item.id),
                itemArticle(item.id, t),
                itemSummary(item.id, t),
              );
              return (
                <tr key={item.id}>
                  <th scope="row" className="border-line border-b p-2 font-normal">
                    {itemLabel(item.id, t)} ({law} {article})
                  </th>
                  <td className="border-line border-b p-2">{itemResultText(item, t)}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </details>
  );
}
