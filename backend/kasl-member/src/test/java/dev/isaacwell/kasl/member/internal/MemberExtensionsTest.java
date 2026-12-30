package dev.isaacwell.kasl.member.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.annotation.JsonValue;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.member.MemberConsentItem;
import dev.isaacwell.kasl.member.MemberExtension;
import dev.isaacwell.kasl.member.MemberField;
import dev.isaacwell.kasl.member.MemberFieldClass;
import dev.isaacwell.kasl.policy.PolicyFact;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
        return createExtensions(choiceLabels(), extensions);
    }

    private static MemberExtensions createExtensions(StaticMessageSource messages, MemberExtension<?>... extensions) {
        return new MemberExtensions(List.of(extensions), VALIDATOR, messages, Locale.KOREAN);
    }

    private static StaticMessageSource choiceLabels() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage("test.region.SEOUL", Locale.KOREAN, "서울");
        messages.addMessage("test.region.BUSAN", Locale.KOREAN, "부산");
        return messages;
    }

    private static <T extends Record> MemberExtension<T> createExtension(String key, Class<T> type) {
        return createExtension(key, type, false);
    }

    private static <T extends Record> MemberExtension<T> createExtension(String key, Class<T> type,
            boolean requiredAtSignup) {
        return createExtension(key, type, requiredAtSignup, () -> null);
    }

    private static <T extends Record> MemberExtension<T> createExtension(String key, Class<T> type,
            boolean requiredAtSignup, Supplier<@Nullable T> stored) {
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
                return stored.get();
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

    enum Region {
        SEOUL, BUSAN;

        /** 응답이 상수의 이름 대신 다른 글로 나가지 않는지 보려고 둔다. */
        @JsonValue
        String code() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    record EveryType(@MemberField(value = MemberFieldClass.GENERAL, label = "test.nick") @Size(max = 5) String nick,
            @MemberField(value = MemberFieldClass.GENERAL, label = "test.intro", multiline = true) @Nullable @Size(max = 20) String intro,
            @MemberField(value = MemberFieldClass.GENERAL, label = "test.region") @Nullable Region region,
            @MemberField(value = MemberFieldClass.GENERAL, label = "test.joined") @Nullable LocalDate joined,
            @MemberField(value = MemberFieldClass.GENERAL, label = "test.mentor") boolean mentor,
            @MemberField(value = MemberFieldClass.GENERAL, label = "test.newsletter") @Nullable Boolean newsletter,
            @MemberField(value = MemberFieldClass.GENERAL, label = "test.term") @Nullable @Min(1) @Max(99) Integer term,
            @MemberField(value = MemberFieldClass.GENERAL, label = "test.points") @Nullable @PositiveOrZero Long points) {
    }

    record PrimitiveNumber(@MemberField(value = MemberFieldClass.GENERAL, label = "test.term") int term) {
    }

    record DecimalNumber(@MemberField(value = MemberFieldClass.GENERAL, label = "test.fee") BigDecimal fee) {
    }

    record ManyValues(@MemberField(value = MemberFieldClass.GENERAL, label = "test.tags") List<String> tags) {
    }

    record MultilineNumber(
            @MemberField(value = MemberFieldClass.GENERAL, label = "test.term", multiline = true) @Nullable Integer term) {
    }

    record MustCheck(@MemberField(value = MemberFieldClass.GENERAL, label = "test.agree") @AssertTrue boolean agree) {
    }

    record Joined(
            @MemberField(value = MemberFieldClass.GENERAL, label = "test.joined") @Nullable @PastOrPresent LocalDate joined,
            @MemberField(value = MemberFieldClass.GENERAL, label = "test.term") @Nullable @Min(value = 1, message = "기수를 확인해 주세요.") Integer term) {
    }

    record Period(@MemberField(value = MemberFieldClass.GENERAL, label = "test.from") @Nullable Integer from,
            @MemberField(value = MemberFieldClass.GENERAL, label = "test.to") @Nullable Integer to) {

        Period {
            if (from != null && to != null && from > to) {
                throw new IllegalArgumentException("거꾸로입니다");
            }
        }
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

        @ParameterizedTest
        @ValueSource(classes = {PrimitiveNumber.class, DecimalNumber.class, ManyValues.class, MultilineNumber.class,
                MustCheck.class})
        @DisplayName("입력 형식을 정할 수 없는 칸이 있으면 등록이 실패하고 어느 칸인지 알린다")
        void constructor_unsupportedField_throwsNamingTheField(Class<? extends Record> type) {
            // Given
            MemberExtension<? extends Record> extension = createExtension("profile", type);

            // When & Then
            assertThatThrownBy(() -> createExtensions(extension)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(type.getName() + "." + type.getRecordComponents()[0].getName());
        }

        @Test
        @DisplayName("선택지의 문구가 사전에 없으면 등록이 실패하고 없는 키를 알린다")
        void constructor_missingChoiceLabel_throwsNamingTheKey() {
            // Given
            StaticMessageSource messages = new StaticMessageSource();
            messages.addMessage("test.region.SEOUL", Locale.KOREAN, "서울");

            // When & Then
            assertThatThrownBy(() -> createExtensions(messages, createExtension("profile", EveryType.class)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("test.region.BUSAN")
                    .hasMessageNotContaining("test.region.SEOUL");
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
    @DisplayName("입력 형식 테스트")
    class InputTypeTest {

        private static final JsonMapper MAPPER = JsonMapper.builder()
                .build();

        private static MemberExtensions everyType(@Nullable EveryType stored) {
            return createExtensions(createExtension("profile", EveryType.class, false, () -> stored));
        }

        private static List<String> errorsOf(MemberExtensions extensions, String json) {
            try {
                extensions.parse(Map.of("profile", MAPPER.readTree(json)), consent -> false, false);
                return List.of();
            } catch (InvalidInputException e) {
                return e.fieldMessages()
                        .stream()
                        .map(message -> message.field()
                                .replace("extensions.profile.", "") + "="
                                + message.messageKey()
                                        .replace("kasl.member.error.extension-", ""))
                        .toList();
            }
        }

        @Test
        @DisplayName("칸의 타입과 검증에서 화면의 입력 형식, 선택지, 길이와 범위를 정한다")
        void options_everyType_describesInput() {
            // When
            List<String> fields = everyType(null).options(Locale.KOREAN)
                    .getFirst()
                    .fields()
                    .stream()
                    .map(field -> field.name() + " " + field.type() + " " + field.options()
                            .stream()
                            .map(choice -> choice.value() + ":" + choice.label())
                            .toList() + " " + field.maxLength() + " " + field.min() + " " + field.max() + " "
                            + field
                                    .requiredToSave())
                    .toList();

            // Then
            assertThat(fields).containsExactly("nick TEXT [] 5 null null true",
                    "intro MULTILINE [] 20 null null false",
                    "region SELECT [SEOUL:서울, BUSAN:부산] null null null false",
                    "joined DATE [] null null null false",
                    "mentor CHECKBOX [] null null null false",
                    "newsletter CHECKBOX [] null null null false",
                    "term NUMBER [] null 1 99 false",
                    "points NUMBER [] null 0 null false");
        }

        @Test
        @DisplayName("요청의 값을 칸의 타입으로 바꾼다. 수는 글로 와도 받는다")
        void parse_validValues_convertsToFieldTypes() {
            // Given
            String json = """
                    {"nick":"가나","intro":"첫 줄\\n둘째 줄","region":"BUSAN","joined":"2024-02-29","mentor":true,
                     "newsletter":false,"term":"12","points":9007199254740991}
                    """;

            // When
            Map<String, Record> parsed = everyType(null).parse(Map.of("profile", MAPPER.readTree(json)),
                    consent -> false, false);

            // Then
            assertThat(parsed.get("profile")).isEqualTo(new EveryType("가나", "첫 줄\n둘째 줄", Region.BUSAN, LocalDate.of(
                    2024, 2, 29), true, false, 12, 9_007_199_254_740_991L));
        }

        @Test
        @DisplayName("비운 칸은 null이고, 비울 수 없는 체크 칸은 체크하지 않은 것으로 저장한다")
        void parse_blankValues_keepsUnansweredApart() {
            // Given
            String json = "{\"nick\":\"가\",\"region\":\"\",\"joined\":\"\",\"mentor\":null,\"newsletter\":null,\"term\":\"\"}";

            // When
            Map<String, Record> parsed = everyType(null).parse(Map.of("profile", MAPPER.readTree(json)),
                    consent -> false, false);

            // Then
            assertThat(parsed.get("profile")).isEqualTo(new EveryType("가", null, null, null, false, null, null,
                    null));
        }

        @Test
        @DisplayName("바꾸지 못한 값은 버리지 않고 칸마다 오류로 알린다")
        void parse_unreadableValues_reportsEachField() {
            // Given
            String json = """
                    {"nick":"가\\n나","intro":["글"],"region":"DAEGU","joined":"incomplete","mentor":"예",
                     "term":"1.5","points":9007199254740992}
                    """;

            // When & Then
            assertThat(errorsOf(everyType(null), json)).containsExactly("nick=single-line", "intro=shape",
                    "region=choice", "joined=date", "mentor=shape", "term=number", "points=number-size");
        }

        @ParameterizedTest
        @ValueSource(strings = {"2026-02-30", "2026-1-5", "+12026-01-01", "0000-01-01", "2026-01-01T00:00:00"})
        @DisplayName("달력에 없거나 연-월-일이 아닌 날짜는 그 칸의 오류다")
        void parse_invalidDate_reportsField(String date) {
            // When & Then
            assertThat(errorsOf(everyType(null), "{\"nick\":\"가\",\"joined\":\"" + date + "\"}")).containsExactly(
                    "joined=date");
        }

        @Test
        @DisplayName("형식이 틀린 칸이 있어도 다른 칸의 검증 오류를 함께 알린다")
        void parse_mixedErrors_reportsAll() {
            // When & Then
            assertThat(errorsOf(everyType(null), "{\"joined\":\"어제\",\"term\":100}")).containsExactly(
                    "nick=required", "joined=date", "term=kasl.validation.number.max");
        }

        @Test
        @DisplayName("검증 라이브러리의 기본 문구는 문구 사전의 글로 바꾸고, 사이트가 제약에 직접 적은 문구는 그대로 알린다")
        void parse_constraintMessages_usesDictionaryUnlessCustom() {
            // Given
            MemberExtensions extensions = createExtensions(createExtension("profile", Joined.class));
            String future = LocalDate.now(ZoneId.systemDefault())
                    .plusDays(2)
                    .toString();

            // When & Then
            assertThatThrownBy(() -> extensions.parse(Map.of("profile", MAPPER.readTree("{\"joined\":\"" + future
                    + "\",\"term\":0}")), consent -> false, false)).isInstanceOfSatisfying(InvalidInputException.class,
                            e -> assertThat(e.fieldMessages()).containsExactly(FieldMessage.of(
                                    "extensions.profile.joined", "kasl.validation.date.past-or-present"),
                                    FieldMessage
                                            .of("extensions.profile.term", "kasl.member.error.extension-invalid",
                                                    "기수를 확인해 주세요.")));
        }

        @Test
        @DisplayName("record의 생성자가 거부한 값은 서버 오류가 아니라 입력 오류다")
        void parse_constructorRejects_reportsExtension() {
            // Given
            MemberExtensions extensions = createExtensions(createExtension("profile", Period.class));

            // When & Then
            assertThat(errorsOf(extensions, "{\"from\":3,\"to\":1}")).containsExactly(
                    "extensions.profile=shape");
        }

        @Test
        @DisplayName("저장된 값은 Jackson 설정과 관계없이 선택지의 이름과 연-월-일로 내보낸다")
        void read_storedValue_usesInputFormat() {
            // Given
            EveryType stored = new EveryType("가", null, Region.SEOUL, LocalDate.of(2020, 1, 2), false, true, 3, null);

            // When
            JsonNode json = MAPPER.valueToTree(everyType(stored).read(1)
                    .values());

            // Then
            assertThat(json).isEqualTo(MAPPER.readTree("""
                    {"profile":{"nick":"가","intro":null,"region":"SEOUL","joined":"2020-01-02","mentor":false,
                     "newsletter":true,"term":3,"points":null}}
                    """));
        }

        @Test
        @DisplayName("전에 저장된 범위 밖의 값은 그대로 내보내고, 그대로 다시 저장하려 하면 그 칸의 오류로 알린다")
        void read_storedOutOfRange_isKeptAndReportedOnSave() {
            // Given
            MemberExtensions extensions = everyType(new EveryType("한도를 넘는 이름", null, null, null, false, null, 150,
                    null));

            // When
            JsonNode json = MAPPER.valueToTree(extensions.read(1)
                    .values());

            // Then
            assertThat(json.get("profile")
                    .get("term")
                    .asInt()).isEqualTo(150);
            assertThat(errorsOf(extensions, json.get("profile")
                    .toString())).containsExactly("nick=kasl.validation.length.max",
                            "term=kasl.validation.number.max");
        }

        @Test
        @DisplayName("저장된 값을 읽지 못하면 그 부가 정보만 읽지 못한 것으로 알리고, 덮어쓰는 저장을 거부한다")
        void read_findFails_marksUnreadableAndRefusesOverwrite() {
            // Given
            MemberExtensions extensions = createExtensions(createExtension("broken", EveryType.class, false, () -> {
                throw new IllegalArgumentException("No enum constant DAEGU");
            }), createExtension("unit", GeneralOnly.class, false, () -> new GeneralOnly("청년부")));

            // When
            MemberExtensions.Stored stored = extensions.read(1);

            // Then
            assertThat(stored.unreadable()).containsExactly("broken");
            assertThat(stored.values()).containsEntry("broken", null)
                    .containsEntry("unit", Map.of("department", "청년부"));
            assertThatThrownBy(() -> extensions.requireReadable(1, "broken")).isInstanceOf(ConflictException.class);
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
