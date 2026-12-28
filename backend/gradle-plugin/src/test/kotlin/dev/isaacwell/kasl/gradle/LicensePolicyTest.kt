package dev.isaacwell.kasl.gradle

import dev.isaacwell.kasl.gradle.LicensePolicy.Verdict
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory

/** 허용 라이선스 목록의 판정. 프론트의 `license-policy.test.ts`와 같은 사례를 본다. */
class LicensePolicyTest {
    @TestFactory
    fun expression(): List<DynamicTest> =
        listOf(
            "MIT" to Verdict.ALLOWED,
            "Apache-2.0" to Verdict.ALLOWED,
            "(MIT OR Apache-2.0)" to Verdict.ALLOWED,
            "EPL-2.0 OR GPL-2.0 WITH Classpath-exception-2.0" to Verdict.ALLOWED,
            "GPL-2.0-only WITH Classpath-exception-2.0" to Verdict.ALLOWED,
            "MPL-2.0" to Verdict.ALLOWED,
            "OFL-1.1" to Verdict.ALLOWED,
            "CC-BY-4.0" to Verdict.ALLOWED,
            "MIT AND Zlib" to Verdict.ALLOWED,
            "LGPL-3.0-only OR MIT" to Verdict.ALLOWED,
            "GPL-3.0-or-later" to Verdict.DENIED,
            "AGPL-3.0-only" to Verdict.DENIED,
            "LGPL-2.1-or-later" to Verdict.DENIED,
            "SSPL-1.0" to Verdict.DENIED,
            "BUSL-1.1" to Verdict.DENIED,
            "CC-BY-NC-4.0" to Verdict.DENIED,
            "MIT AND GPL-3.0-only" to Verdict.DENIED,
            "WTFPL" to Verdict.UNKNOWN,
            "SEE LICENSE IN LICENSE.md" to Verdict.UNKNOWN,
        ).map { (text, expected) ->
            DynamicTest.dynamicTest("$text → $expected") {
                assertThat(LicensePolicy.expression(text).verdict).isEqualTo(expected)
            }
        }

    @TestFactory
    fun named(): List<DynamicTest> =
        listOf(
            "The Apache Software License, Version 2.0" to Verdict.ALLOWED,
            "Eclipse Public License v2.0" to Verdict.ALLOWED,
            "Eclipse Distribution License - v 1.0" to Verdict.ALLOWED,
            "GNU General Public License, version 2 with the GNU Classpath Exception" to Verdict.ALLOWED,
            "CDDL + GPLv2 with classpath exception" to Verdict.ALLOWED,
            "Mozilla Public License Version 2.0" to Verdict.ALLOWED,
            "The MIT License" to Verdict.ALLOWED,
            "New BSD License" to Verdict.ALLOWED,
            "Bouncy Castle Licence" to Verdict.ALLOWED,
            "Public Domain" to Verdict.ALLOWED,
            "GNU General Public License v3.0" to Verdict.DENIED,
            "GNU Affero General Public License" to Verdict.DENIED,
            "GNU Lesser General Public License" to Verdict.DENIED,
            "Server Side Public License" to Verdict.DENIED,
            "Creative Commons Attribution-NonCommercial 4.0" to Verdict.DENIED,
            "Proprietary" to Verdict.UNKNOWN,
        ).map { (name, expected) ->
            DynamicTest.dynamicTest("$name → $expected") {
                assertThat(LicensePolicy.named(name, null).verdict).isEqualTo(expected)
            }
        }
}
