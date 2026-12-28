package dev.isaacwell.kasl.member.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.member.MemberConsentItem;
import dev.isaacwell.kasl.member.MemberExtension;
import dev.isaacwell.kasl.member.MemberField;
import dev.isaacwell.kasl.member.MemberFieldClass;
import dev.isaacwell.kasl.policy.PolicyFact;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 사이트 부가 정보의 등록 검사: 분류하지 않은 칸이 있으면 등록이 실패해 앱이 시작하지 않는다.
 */
class MemberExtensionsTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory()
            .getValidator();

    private static MemberExtensions createExtensions(MemberExtension<?>... extensions) {
        return new MemberExtensions(List.of(extensions), VALIDATOR, JsonMapper.builder()
                .build(), new StaticMessageSource());
    }

    private static <T extends Record> MemberExtension<T> createExtension(String key, Class<T> type) {
        return createExtension(key, type, false);
    }

    private static <T extends Record> MemberExtension<T> createExtension(String key, Class<T> type,
            boolean requiredAtSignup) {
        return new MemberExtension<>() {

            @Override
            public String key() {
                return key;
            }

            @Override
            public Class<T> type() {
                return type;
            }

            @Override
            public @Nullable T find(long memberId) {
                return null;
            }

            @Override
            public void save(long memberId, T value) {
            }

            @Override
            public void delete(long memberId) {
            }

            @Override
            public boolean requiredAtSignup() {
                return requiredAtSignup;
            }
        };
    }

    record Classified(@MemberField(value = MemberFieldClass.GENERAL, label = "test.department") String department,
            @MemberField(value = MemberFieldClass.SENSITIVE, label = "test.position") @Nullable String position) {
    }

    record GeneralOnly(@MemberField(value = MemberFieldClass.GENERAL, label = "test.department") String department) {
    }

    record Unclassified(@MemberField(value = MemberFieldClass.GENERAL, label = "test.department") String department,
            String position) {
    }

    record MixedNeeds(@MemberField(value = MemberFieldClass.GENERAL, label = "test.department") String department,
            @MemberField(value = MemberFieldClass.GENERAL, label = "test.phone") @Nullable String phone,
            @MemberField(value = MemberFieldClass.GENERAL, label = "test.unit") @Nullable @NotBlank String unit,
            @MemberField(value = MemberFieldClass.SENSITIVE, label = "test.position") @Nullable String position) {
    }

    record MandatorySensitive(
            @MemberField(value = MemberFieldClass.SENSITIVE, label = "test.position") @NotBlank String position) {
    }

    record PrimitiveSensitive(@MemberField(value = MemberFieldClass.SENSITIVE, label = "test.flag") boolean flag) {
    }

    @Nested
    @DisplayName("생성자 테스트")
    class ConstructorTest {

        @Test
        @DisplayName("분류하지 않은 칸이 하나라도 있으면 등록이 실패하고 어느 칸인지 알린다")
        void constructor_unclassifiedField_throwsNamingTheField() {
            // Given
            MemberExtension<Unclassified> extension = createExtension("profile", Unclassified.class);

            // When & Then
            assertThatThrownBy(() -> createExtensions(extension)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Unclassified.position")
                    .hasMessageContaining("@MemberField");
        }

        @Test
        @DisplayName("민감정보 칸이 비울 수 없는 타입이면 등록이 실패한다")
        void constructor_primitiveSensitiveField_throws() {
            // Given
            MemberExtension<PrimitiveSensitive> extension = createExtension("flags", PrimitiveSensitive.class);

            // When & Then
            assertThatThrownBy(() -> createExtensions(extension)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("PrimitiveSensitive.flag");
        }

        @Test
        @DisplayName("민감정보 칸이 빈 값을 거부하면 동의하지 않은 사람이 가입할 수 없으므로 등록이 실패한다")
        void constructor_mandatorySensitiveField_throws() {
            // Given
            MemberExtension<MandatorySensitive> extension = createExtension("profile", MandatorySensitive.class);

            // When & Then
            assertThatThrownBy(() -> createExtensions(extension)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("MandatorySensitive.position");
        }

        @Test
        @DisplayName("같은 이름의 부가 정보를 두 번 등록하면 실패한다")
        void constructor_duplicateKey_throws() {
            // Given
            MemberExtension<GeneralOnly> first = createExtension("profile", GeneralOnly.class);
            MemberExtension<Classified> second = createExtension("profile", Classified.class);

            // When & Then
            assertThatThrownBy(() -> createExtensions(first, second)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("profile");
        }

        @Test
        @DisplayName("이름이 규칙을 어기면 등록이 실패한다")
        void constructor_invalidKey_throws() {
            // Given
            MemberExtension<GeneralOnly> extension = createExtension("Profile_Info", GeneralOnly.class);

            // When & Then
            assertThatThrownBy(() -> createExtensions(extension)).isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("policyFacts 테스트")
    class PolicyFactsTest {

        @Test
        @DisplayName("가입 때 꼭 받는 부가 정보는 비울 수 없는 칸만 필수로, 민감정보는 따로 낸다")
        void policyFacts_requiredExtension_marksOnlyMandatoryFieldsRequired() {
            // Given
            MemberExtensions extensions = createExtensions(createExtension("profile", MixedNeeds.class, true));

            // When
            List<PolicyFact> facts = extensions.policyFacts();

            // Then
            assertThat(facts).containsExactly(PolicyFact.of("member.extension.items",
                    "test.department:required,test.phone:optional,test.unit:required"),
                    PolicyFact.of(
                            "member.extension.sensitive-items", "test.position"));
        }

        @Test
        @DisplayName("비워도 가입되는 부가 정보는 모든 칸이 선택이다")
        void policyFacts_optionalExtension_marksEveryFieldOptional() {
            // Given
            MemberExtensions extensions = createExtensions(createExtension("unit", GeneralOnly.class));

            // When
            List<PolicyFact> facts = extensions.policyFacts();

            // Then
            assertThat(facts).containsExactly(PolicyFact.of("member.extension.items", "test.department:optional"));
        }

        @Test
        @DisplayName("부가 정보가 없으면 사실도 없다")
        void policyFacts_noExtension_isEmpty() {
            // Given
            MemberExtensions extensions = createExtensions();

            // When & Then
            assertThat(extensions.policyFacts()).isEmpty();
        }
    }

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        private static final JsonMapper MAPPER = JsonMapper.builder()
                .build();

        @Test
        @DisplayName("필수로 표시한 칸을 비우면 거부하고, 선택인 칸은 비워도 받는다")
        void parse_blankFields_matchesDeclaredNeed() {
            // Given
            MemberExtensions extensions = createExtensions(createExtension("profile", MixedNeeds.class, true));
            Map<String, JsonNode> filled = Map.of("profile", MAPPER.readTree("{\"department\":\"가\",\"unit\":\"나\"}"));
            Map<String, JsonNode> empty = Map.of("profile", MAPPER.readTree("{}"));

            // When & Then
            assertThat(extensions.parse(filled, consent -> false, true)).containsKey("profile");
            assertThatThrownBy(() -> extensions.parse(empty, consent -> false, true)).isInstanceOfSatisfying(
                    InvalidInputException.class,
                    thrown -> assertThat(thrown.fieldMessages()).extracting(FieldMessage::field)
                            .containsExactlyInAnyOrder("extensions.profile.department", "extensions.profile.unit"));
        }
    }

    @Nested
    @DisplayName("consentItems 테스트")
    class ConsentItemsTest {

        @Test
        @DisplayName("민감정보 칸이 있는 부가 정보마다 동의 항목 sensitive-<이름>이 만들어진다")
        void consentItems_extensionWithSensitiveField_createsConsentItem() {
            // Given
            MemberExtensions extensions = createExtensions(createExtension("profile", Classified.class));

            // When
            List<MemberConsentItem> items = extensions.consentItems();

            // Then
            assertThat(items).extracting(MemberConsentItem::key)
                    .containsExactly("sensitive-profile");
        }

        @Test
        @DisplayName("일반 칸만 있는 부가 정보에는 동의 항목을 만들지 않는다")
        void consentItems_generalOnly_createsNothing() {
            // Given
            MemberExtensions extensions = createExtensions(createExtension("unit", GeneralOnly.class));

            // When
            List<MemberConsentItem> items = extensions.consentItems();

            // Then
            assertThat(items).isEmpty();
        }
    }

    @Nested
    @DisplayName("deleteAll 테스트")
    class DeleteAllTest {

        @Test
        @DisplayName("사이트의 delete가 값을 지우지 않으면 실패해 파기가 되돌아간다")
        void deleteAll_valueRemains_fails() {
            // Given
            MemberExtensions extensions = createExtensions(new MemberExtension<GeneralOnly>() {

                @Override
                public String key() {
                    return "profile";
                }

                @Override
                public Class<GeneralOnly> type() {
                    return GeneralOnly.class;
                }

                @Override
                public GeneralOnly find(long memberId) {
                    return new GeneralOnly("청년부");
                }

                @Override
                public void save(long memberId, GeneralOnly value) {
                }

                @Override
                public void delete(long memberId) {
                }
            });

            // When & Then
            assertThatThrownBy(() -> extensions.deleteAll(1)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("profile");
        }
    }
}
