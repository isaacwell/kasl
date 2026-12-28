/**
 * 허용 라이선스 목록. 백엔드(사이트 Gradle 플러그인의 `LicensePolicy.kt`)와 같은 규칙이다. 한쪽을 고치면 다른 쪽도
 * 고친다(두 쪽의 테스트가 같은 사례를 본다).
 *
 * - 허용: 허용형(Apache-2.0, MIT, BSD, ISC, 0BSD, Zlib, 퍼블릭 도메인·CC0·Unlicense, UPL, BSL-1.0, Unicode, W3C, Python,
 *   BlueOak), 파일 단위 약한 copyleft(EPL, MPL-2.0, CDDL), 글꼴의 OFL-1.1, 자료의 CC-BY, 연결 예외가 붙은 GPL.
 * - 거부: GPL·AGPL, LGPL(묶어서 내보내는 화면 번들은 다시 연결할 길을 줄 수 없다), SSPL·BUSL·Elastic·Commons Clause,
 *   강한 copyleft의 다른 라이선스(EUPL, OSL, CPAL, RPL, CC-BY-SA), 비상업 조건(CC-BY-NC).
 * - 모름: 위 어디에도 맞지 않거나 라이선스 정보가 없다. 사람이 판단해 `kasl({ licenses: { allow } })`에 사유와 함께 적는다.
 */
export type LicenseVerdict = 'allowed' | 'denied' | 'unknown';

export interface LicenseJudgement {
  verdict: LicenseVerdict;
  label: string;
}

const ALLOWED_IDS = new Set([
  'apache-2.0',
  'apache-1.1',
  'mit',
  'mit-0',
  'x11',
  'bsd-2-clause',
  'bsd-3-clause',
  'bsd-3-clause-clear',
  '0bsd',
  'isc',
  'zlib',
  'unlicense',
  'cc0-1.0',
  'blueoak-1.0.0',
  'python-2.0',
  'psf-2.0',
  'upl-1.0',
  'bsl-1.0',
  'unicode-3.0',
  'unicode-dfs-2016',
  'w3c',
  'w3c-20150513',
  'epl-1.0',
  'epl-2.0',
  'edl-1.0',
  'mpl-2.0',
  'cddl-1.0',
  'cddl-1.1',
  'ofl-1.1',
  'cc-by-3.0',
  'cc-by-4.0',
  'gpl-2.0-with-classpath-exception',
  'public-domain',
]);

const DENIED_PREFIXES = [
  'agpl',
  'gpl',
  'lgpl',
  'sspl',
  'busl',
  'elastic',
  'commons-clause',
  'eupl',
  'osl',
  'cpal',
  'rpl',
  'cc-by-sa',
  'cc-by-nc',
];

/** SPDX 식별자 하나 */
export function judgeLicenseId(id: string): LicenseJudgement {
  const key = id.trim().toLowerCase().replace(/\+$/, '');
  const plain = key.replace(/-only$/, '').replace(/-or-later$/, '');
  if (ALLOWED_IDS.has(plain)) return { verdict: 'allowed', label: id };
  if (DENIED_PREFIXES.some((prefix) => plain.startsWith(prefix))) {
    return { verdict: 'denied', label: id };
  }
  return { verdict: 'unknown', label: id };
}

function withException(part: string): LicenseJudgement {
  const pieces = part.split(/ WITH /i);
  const base = judgeLicenseId(pieces[0] ?? '');
  if (pieces.length === 2) {
    const exception = pieces[1] ?? '';
    if (
      /classpath|linking|universal-foss/i.test(exception) &&
      (pieces[0] ?? '').toLowerCase().startsWith('gpl')
    ) {
      return { verdict: 'allowed', label: part };
    }
    return { verdict: base.verdict, label: part };
  }
  return base;
}

/** 고를 수 있는 라이선스 여럿: 하나라도 허용이면 허용, 아니면 거부가 하나라도 있으면 거부 */
export function pickLicense(judged: readonly LicenseJudgement[], whole: string): LicenseJudgement {
  const allowed = judged.find((item) => item.verdict === 'allowed');
  if (allowed !== undefined) return allowed;
  if (judged.some((item) => item.verdict === 'denied')) return { verdict: 'denied', label: whole };
  return { verdict: 'unknown', label: whole };
}

/** SPDX 식(`MIT`, `(MIT OR Apache-2.0)`, `EPL-2.0 OR GPL-2.0 WITH Classpath-exception-2.0`) */
export function judgeLicenseExpression(text: string): LicenseJudgement {
  const cleaned = text.replace(/[()]/g, ' ').trim().replace(/\s+/g, ' ');
  const judged = cleaned.split(/ OR /i).map((alternative): LicenseJudgement => {
    const parts = alternative.split(/ AND /i).map((part) => withException(part.trim()));
    const label = parts.map((part) => part.label).join(' AND ');
    if (parts.every((part) => part.verdict === 'allowed')) return { verdict: 'allowed', label };
    if (parts.some((part) => part.verdict === 'denied')) return { verdict: 'denied', label };
    return { verdict: 'unknown', label };
  });
  return pickLicense(judged, text);
}

/** SPDX 식별자가 아닌 라이선스 이름(옛 `package.json`의 `licenses` 목록 등). 낱말로 판정한다 */
export function judgeLicenseName(name: string): LicenseJudgement {
  const label = name.trim();
  const text = ` ${label.toLowerCase()} `;
  const has = (...words: string[]) => words.some((word) => text.includes(word));
  const verdict = ((): LicenseVerdict => {
    if (has('affero') || /\bagpl/.test(text)) return 'denied';
    if (has('lesser general public', 'library general public') || /\blgpl/.test(text)) {
      return 'denied';
    }
    const gpl = has('general public license') || /\bgpl/.test(text);
    if (gpl && has('classpath', 'linking exception', 'cpe')) return 'allowed';
    if (gpl) return 'denied';
    if (has('server side public') || /\bsspl/.test(text)) return 'denied';
    if (has('business source', 'commons clause', 'elastic license') || /\bbusl/.test(text)) {
      return 'denied';
    }
    if (has('noncommercial', 'non-commercial', 'sharealike', 'share-alike', 'share alike')) {
      return 'denied';
    }
    if (has('european union public') || /\beupl/.test(text)) return 'denied';
    if (has('apache')) return 'allowed';
    if (has('eclipse distribution license') || /\bedl\b/.test(text)) return 'allowed';
    if (has('eclipse public license') || /\bepl\b/.test(text) || /\bepl-/.test(text))
      return 'allowed';
    if (/mozilla public license[^0-9]*2/.test(text) || /\bmpl[- ]?2/.test(text)) return 'allowed';
    if (has('common development and distribution') || /\bcddl/.test(text)) return 'allowed';
    if (/\bmit\b/.test(text) || /\bbsd\b/.test(text) || has('bsd-2', 'bsd-3')) return 'allowed';
    if (has('public domain', 'cc0', 'unlicense')) return 'allowed';
    if (/\bisc\b/.test(text) || /\bzlib\b/.test(text) || has('bouncy castle')) return 'allowed';
    if (has('universal permissive', 'boost software') || /\bupl\b/.test(text)) return 'allowed';
    if (has('unicode license', 'w3c software', 'python software foundation', 'blue oak')) {
      return 'allowed';
    }
    if (has('sil open font') || /\bofl\b/.test(text)) return 'allowed';
    if (has('creative commons attribution')) return 'allowed';
    return 'unknown';
  })();
  return { verdict, label: label === '' ? '(이름 없음)' : label };
}
