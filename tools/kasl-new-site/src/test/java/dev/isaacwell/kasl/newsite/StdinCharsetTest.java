package dev.isaacwell.kasl.newsite;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 표준 입력의 문자셋 고르기. */
class StdinCharsetTest {

    @Test
    @DisplayName("stdin.encoding이 있으면 그것을 쓴다(한국어 Windows 콘솔은 MS949)")
    void choose_stdinEncoding_wins() {
        assertThat(StdinCharset.choose("MS949", "UTF-8")).isEqualTo(Charset.forName("MS949"));
        assertThat(StdinCharset.choose("UTF-8", "MS949")).isEqualTo(StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("stdin.encoding이 없거나 모르는 이름이면 native.encoding, 그것도 안 되면 UTF-8")
    void choose_missingOrUnknown_fallsBack() {
        assertThat(StdinCharset.choose(null, "MS949")).isEqualTo(Charset.forName("MS949"));
        assertThat(StdinCharset.choose("no-such-charset", "MS949")).isEqualTo(Charset.forName("MS949"));
        assertThat(StdinCharset.choose("", null)).isEqualTo(StandardCharsets.UTF_8);
        assertThat(StdinCharset.choose(null, "no-such-charset")).isEqualTo(StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("이 JVM의 값은 stdin.encoding 속성을 따른다")
    void current_followsProperty() {
        assertThat(StdinCharset.current()).isEqualTo(
                StdinCharset.choose(System.getProperty("stdin.encoding"), System.getProperty("native.encoding")));
    }
}
