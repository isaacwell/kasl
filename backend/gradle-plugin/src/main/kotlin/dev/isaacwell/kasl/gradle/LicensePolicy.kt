package dev.isaacwell.kasl.gradle

/**
 * 허용 라이선스 목록. 백엔드(이 파일)와 프론트(`@isaacwell/kasl/vite`의 `license-policy.ts`)가 같은 규칙을 쓴다.
 * 한쪽을 고치면 다른 쪽도 고친다(두 쪽의 테스트가 같은 사례를 본다).
 *
 * - 허용: 허용형(Apache-2.0, MIT, BSD, ISC, 0BSD, Zlib, 퍼블릭 도메인·CC0·Unlicense, UPL, BSL-1.0, Unicode, W3C, Python,
 *   BlueOak, Bouncy Castle), 파일 단위 약한 copyleft(EPL, MPL-2.0, CDDL: 고치지 않고 쓰면 고지만 한다),
 *   글꼴의 OFL-1.1, 자료의 CC-BY, 연결 예외가 붙은 GPL(`GPL-2.0 WITH Classpath-exception-2.0`).
 * - 거부: GPL·AGPL(사이트 코드 공개 의무가 생길 수 있다), LGPL(묶어서 내보내는 프론트는 다시 연결할 길을 줄 수 없고,
 *   백엔드도 사이트마다 판단이 필요하다), SSPL·BUSL·Elastic·Commons Clause(서비스 제공을 제한한다), 강한 copyleft의
 *   다른 라이선스(EUPL, OSL, CPAL, RPL, CC-BY-SA), 비상업 조건(CC-BY-NC).
 * - 모름: 위 어디에도 맞지 않거나 라이선스 정보가 없다. 사람이 판단해 사이트의 예외 목록에 사유와 함께 적는다.
 *
 * 한 구성 요소에 라이선스가 여럿이면(Maven POM의 목록) 고를 수 있는 것으로 보고 하나라도 허용이면 통과한다.
 * SPDX 식은 `OR`(하나라도), `AND`(모두), `WITH`(예외)를 읽는다.
 */
internal object LicensePolicy {
    enum class Verdict { ALLOWED, DENIED, UNKNOWN }

    data class Judgement(
        val verdict: Verdict,
        val label: String,
    )

    private val allowedIds =
        setOf(
            "apache-2.0", "apache-1.1", "mit", "mit-0", "x11", "bsd-2-clause", "bsd-3-clause", "bsd-3-clause-clear",
            "0bsd", "isc", "zlib", "unlicense", "cc0-1.0", "blueoak-1.0.0", "python-2.0", "psf-2.0", "upl-1.0",
            "bsl-1.0", "unicode-3.0", "unicode-dfs-2016", "w3c", "w3c-20150513", "epl-1.0", "epl-2.0", "edl-1.0",
            "mpl-2.0", "cddl-1.0", "cddl-1.1", "ofl-1.1", "cc-by-3.0", "cc-by-4.0", "bouncy-castle",
            "gpl-2.0-with-classpath-exception", "public-domain",
        )

    private val deniedIdPrefixes =
        listOf(
            "agpl", "gpl", "lgpl", "sspl", "busl", "elastic", "commons-clause", "eupl", "osl", "cpal", "rpl",
            "cc-by-sa", "cc-by-nc",
        )

    /** SPDX 식 하나(`MIT`, `EPL-2.0 OR GPL-2.0 WITH Classpath-exception-2.0`, `(MIT AND Zlib)`). */
    fun expression(text: String): Judgement {
        val cleaned = text.replace("(", " ").replace(")", " ").trim().replace(Regex("\\s+"), " ")
        val alternatives = cleaned.split(Regex(" OR ", RegexOption.IGNORE_CASE))
        val judged =
            alternatives.map { alternative ->
                val parts = alternative.split(Regex(" AND ", RegexOption.IGNORE_CASE)).map { part -> withException(part.trim()) }
                when {
                    parts.all { it.verdict == Verdict.ALLOWED } -> Judgement(Verdict.ALLOWED, parts.joinToString(" AND ") { it.label })
                    parts.any { it.verdict == Verdict.DENIED } -> Judgement(Verdict.DENIED, parts.joinToString(" AND ") { it.label })
                    else -> Judgement(Verdict.UNKNOWN, parts.joinToString(" AND ") { it.label })
                }
            }
        return pick(judged, text)
    }

    /** 고를 수 있는 라이선스 여럿(POM의 목록): 하나라도 허용이면 허용, 아니면 거부가 하나라도 있으면 거부. */
    fun pick(
        judged: List<Judgement>,
        whole: String,
    ): Judgement =
        judged.firstOrNull { it.verdict == Verdict.ALLOWED }
            ?: judged.firstOrNull { it.verdict == Verdict.DENIED }?.let { Judgement(Verdict.DENIED, whole) }
            ?: Judgement(Verdict.UNKNOWN, whole)

    private fun withException(part: String): Judgement {
        val pieces = part.split(Regex(" WITH ", RegexOption.IGNORE_CASE))
        val base = id(pieces[0])
        if (pieces.size == 2 && Regex("classpath|linking|universal-foss", RegexOption.IGNORE_CASE).containsMatchIn(pieces[1]) &&
            pieces[0].lowercase().startsWith("gpl")
        ) {
            return Judgement(Verdict.ALLOWED, part)
        }
        return if (pieces.size == 2) Judgement(base.verdict, part) else base
    }

    /** SPDX 식별자 하나. */
    fun id(id: String): Judgement {
        val key = id.trim().lowercase().removeSuffix("+")
        val plain = key.removeSuffix("-only").removeSuffix("-or-later")
        return when {
            plain in allowedIds -> Judgement(Verdict.ALLOWED, id)
            deniedIdPrefixes.any { plain.startsWith(it) } -> Judgement(Verdict.DENIED, id)
            else -> Judgement(Verdict.UNKNOWN, id)
        }
    }

    /** SPDX 식별자가 없는 라이선스(POM의 이름과 주소). 이름이나 주소의 낱말로 판정한다. */
    fun named(
        name: String?,
        url: String?,
    ): Judgement {
        val label = listOfNotNull(name?.trim()?.takeIf { it.isNotEmpty() }, url?.trim()?.takeIf { it.isNotEmpty() }).joinToString(" ")
        val text = " ${label.lowercase()} "
        fun has(vararg words: String) = words.any { text.contains(it) }

        fun word(pattern: String) = Regex(pattern).containsMatchIn(text)
        val verdict =
            when {
                has("affero") || word("\\bagpl") -> Verdict.DENIED
                has("lesser general public", "library general public") || word("\\blgpl") -> Verdict.DENIED
                (has("general public license") || word("\\bgpl")) && has("classpath", "linking exception", "cpe") -> Verdict.ALLOWED
                has("general public license") || word("\\bgpl") -> Verdict.DENIED
                has("server side public") || word("\\bsspl") -> Verdict.DENIED
                has("business source") || word("\\bbusl") || has("commons clause", "elastic license") -> Verdict.DENIED
                has("noncommercial", "non-commercial", "sharealike", "share-alike", "share alike") -> Verdict.DENIED
                has("european union public") || word("\\beupl") -> Verdict.DENIED
                has("apache") -> Verdict.ALLOWED
                has("eclipse distribution license") || word("\\bedl\\b") -> Verdict.ALLOWED
                has("eclipse public license") || word("\\bepl\\b") || word("\\bepl-") -> Verdict.ALLOWED
                word("mozilla public license[^0-9]*2") || word("\\bmpl[- ]?2") -> Verdict.ALLOWED
                has("common development and distribution") || word("\\bcddl") -> Verdict.ALLOWED
                word("\\bmit\\b") || has("opensource.org/licenses/mit") -> Verdict.ALLOWED
                word("\\bbsd\\b") || has("bsd-2", "bsd-3", "opensource.org/licenses/bsd") -> Verdict.ALLOWED
                has("public domain", "cc0", "unlicense") -> Verdict.ALLOWED
                word("\\bisc\\b") || word("\\bzlib\\b") || has("bouncy castle") -> Verdict.ALLOWED
                has("universal permissive") || word("\\bupl\\b") || has("boost software") -> Verdict.ALLOWED
                has("unicode license", "unicode, inc", "w3c software", "python software foundation", "blue oak") -> Verdict.ALLOWED
                has("sil open font") || word("\\bofl\\b") -> Verdict.ALLOWED
                has("creative commons attribution") -> Verdict.ALLOWED
                else -> Verdict.UNKNOWN
            }
        return Judgement(verdict, label.ifEmpty { "(이름 없음)" })
    }
}
