package dev.isaacwell.kasl.comment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import dev.isaacwell.kasl.comment.internal.CommentEmailCodes;
import dev.isaacwell.kasl.comment.internal.CommentPublicController;
import dev.isaacwell.kasl.member.internal.MemberEmailCodes;
import dev.isaacwell.kasl.db.KaslMigrator;
import dev.isaacwell.kasl.db.MigrationReport;
import dev.isaacwell.kasl.db.MigrationSettings;
import dev.isaacwell.kasl.db.SchemaInspector;
import dev.isaacwell.kasl.db.SchemaViolation;
import dev.isaacwell.kasl.security.SameOriginOnly;
import dev.isaacwell.kasl.test.KaslArchitectureRules;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 댓글 모듈의 구조: 스키마 변경(코어 → 신고 → 회원 → 게시판 → 댓글 → 회원 연결 순서, 권한 규칙 위반 없음)과 운영 코드의 구조 규칙(ArchUnit).
 */
class CommentStructureTest {

    private static final String ROOT = "dev.isaacwell.kasl.comment";

    @Nested
    @DisplayName("다른 출처에 허용하지 않는 조회 테스트")
    class SameOriginOnlyTest {

        @Test
        @DisplayName("공개 조회 가운데 작성 표만 다른 출처에 허용하지 않는다")
        void publicGets_sameOriginOnly_isFormTokenOnly() {
            // When
            List<String> excluded = Arrays.stream(CommentPublicController.class.getDeclaredMethods())
                    .filter(method -> method.isAnnotationPresent(GetMapping.class))
                    .filter(method -> method.isAnnotationPresent(SameOriginOnly.class))
                    .flatMap(method -> Arrays.stream(method.getAnnotation(GetMapping.class)
                            .value()))
                    .toList();

            // Then
            assertThat(excluded).containsExactly(CommentPublicController.FORM_TOKEN);
        }
    }

    @Nested
    @DisplayName("migrate 테스트")
    class MigrateTest {

        @Test
        @DisplayName("댓글 모듈의 변경은 회원·게시판 뒤에, 회원 연결은 그 뒤에 적용되고 이력이 따로 남는다")
        void migrate_discoveredModules_appliesCommentAfterMemberAndBoard() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .createEmptyDatabase();
            database.bootstrap();

            // When
            MigrationReport report = database.migrate(KaslMigrator.discoverModules(), MigrationSettings.defaults());

            // Then
            assertThat(report.stages()).extracting(MigrationReport.Stage::name, MigrationReport.Stage::historyTable)
                    .containsExactly(tuple("core", "kasl.schema_history"),
                            tuple("moderation", "kasl.schema_history_moderation"), tuple("member",
                                    "kasl.schema_history_member"),
                            tuple("board", "kasl.schema_history_board"),
                            tuple(
                                    "comment", "kasl.schema_history_comment"),
                            tuple("comment_member", "kasl.schema_history_comment_member"));
        }

        @Test
        @DisplayName("댓글 모듈까지 적용한 DB에는 권한 규칙 위반이 없다")
        void inspect_databaseWithCommentSchema_hasNoViolations() {
            // Given
            SchemaInspector inspector = new SchemaInspector(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());

            // When
            List<SchemaViolation> violations = inspector.inspect();

            // Then
            assertThat(violations).isEmpty();
        }
    }

    @Nested
    @DisplayName("인증 코드 규칙 테스트")
    class EmailCodeRuleTest {

        @Test
        @DisplayName("비회원 이메일의 인증 코드는 기한·틀린 입력·연장·인증 뒤의 시간이 회원 가입의 코드와 같다: 두 구현이 어긋나지 않게 묶어 둔다")
        void emailCodes_limits_matchMemberCodes() {
            // Given
            List<Object> member = List.of(MemberEmailCodes.CODE_VALIDITY, MemberEmailCodes.MAX_ATTEMPTS,
                    MemberEmailCodes.MAX_EXTENSIONS, MemberEmailCodes.MAX_LIFETIME, MemberEmailCodes.VERIFIED_VALIDITY);

            // When
            List<Object> comment = List.of(CommentEmailCodes.CODE_VALIDITY, CommentEmailCodes.MAX_ATTEMPTS,
                    CommentEmailCodes.MAX_EXTENSIONS, CommentEmailCodes.MAX_LIFETIME,
                    CommentEmailCodes.VERIFIED_VALIDITY);

            // Then
            assertThat(comment).isEqualTo(member);
        }
    }

    @Nested
    @DisplayName("구조 규칙 테스트")
    class ArchitectureTest {

        @Test
        @DisplayName("댓글 모듈은 요청 경로를 RequestPaths로만 읽는다")
        void production_rawRequestPath_isNotRead() {
            // Given
            JavaClasses classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                    .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_JARS)
                    .importPackages(ROOT);

            // When, Then
            KaslArchitectureRules.requestPathIsReadThroughRequestPaths(ROOT)
                    .check(classes);
        }

        @Test
        @DisplayName("댓글 모듈은 올린 파일의 내용을 읽지 않고 악성프로그램 검사기를 부르지 않는다: 파일 영역에 맡긴다")
        void production_uploads_areLeftToFilesArea() {
            // Given
            JavaClasses classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                    .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_JARS)
                    .importPackages(ROOT);

            // When, Then
            KaslArchitectureRules.multipartContentIsReadByFilesOnly(ROOT)
                    .check(classes);
            KaslArchitectureRules.malwareScanIsCalledByFilesOnly(ROOT)
                    .check(classes);
        }

        @Test
        @DisplayName("댓글 모듈의 공개 타입은 internal 패키지의 타입을 메서드와 필드로 드러내지 않는다")
        void production_publicTypes_doNotExposeInternals() {
            // Given
            JavaClasses classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                    .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_JARS)
                    .importPackages(ROOT);

            // When, Then
            KaslArchitectureRules.publicTypesDoNotExposeInternals(ROOT)
                    .check(classes);
        }

        @Test
        @DisplayName("회원·게시판 모듈 없이도 켜지는 구성의 빈 메소드는 그 모듈의 타입을 시그니처에 두지 않는다: 없는 사이트에서 클래스를 못 찾아 시작이 멈춘다")
        void autoConfiguration_unconditionalBeanMethods_doNotTouchOptionalModules() {
            // Given
            List<Class<?>> configurations = unconditionalConfigurations(KaslCommentAutoConfiguration.class);

            // When
            List<String> violations = new ArrayList<>();
            for (Class<?> configuration : configurations) {
                for (Method method : configuration.getDeclaredMethods()) {
                    if (!method.isAnnotationPresent(Bean.class)) {
                        continue;
                    }
                    for (Class<?> type : signatureClasses(method)) {
                        if (touchesOptionalModule(type)) {
                            violations.add(configuration.getSimpleName() + "." + method.getName() + " -> "
                                    + type.getName());
                        }
                    }
                }
            }

            // Then
            assertThat(violations).isEmpty();
        }

        /** 회원·게시판 모듈의 클래스가 있을 때만 켜지는 구성과 그 안의 구성은 뺀다. */
        private static List<Class<?>> unconditionalConfigurations(Class<?> configuration) {
            ConditionalOnClass condition = configuration.getAnnotation(ConditionalOnClass.class);
            if (condition != null && Arrays.stream(condition.name())
                    .anyMatch(CommentStructureTest::inOptionalModule)) {
                return List.of();
            }
            List<Class<?>> result = new ArrayList<>(List.of(configuration));
            for (Class<?> nested : configuration.getDeclaredClasses()) {
                result.addAll(unconditionalConfigurations(nested));
            }
            return result;
        }

        /**
         * 회원·게시판 모듈의 타입이거나 그것을 상속·구현한 타입, 또는 그런 타입을 시그니처에 둔 댓글 모듈의 타입. Spring은 빈 메소드의 시그니처를 풀며 타입을 읽고, 만든 빈의 클래스도
         * 메소드·필드를 훑는다.
         */
        private static boolean touchesOptionalModule(Class<?> type) {
            if (hierarchyInOptionalModule(type)) {
                return true;
            }
            if (!type.getName()
                    .startsWith(ROOT + ".")) {
                return false;
            }
            Stream<Class<?>> members = Stream.concat(Stream.concat(Arrays.stream(type.getDeclaredMethods())
                    .flatMap(method -> signatureClasses(method).stream()),
                    Arrays.stream(type
                            .getDeclaredConstructors())
                            .flatMap(constructor -> signatureClasses(constructor).stream())),
                    Arrays.stream(type
                            .getDeclaredFields())
                            .map(Field::getType));
            return members.anyMatch(ArchitectureTest::hierarchyInOptionalModule);
        }

        private static boolean hierarchyInOptionalModule(Class<?> type) {
            if (inOptionalModule(type.getName())) {
                return true;
            }
            Class<?> superclass = type.getSuperclass();
            if (superclass != null && hierarchyInOptionalModule(superclass)) {
                return true;
            }
            return Arrays.stream(type.getInterfaces())
                    .anyMatch(ArchitectureTest::hierarchyInOptionalModule);
        }

        private static Set<Class<?>> signatureClasses(Executable executable) {
            Set<Class<?>> classes = new LinkedHashSet<>();
            for (Type type : executable.getGenericParameterTypes()) {
                collect(type, classes);
            }
            if (executable instanceof Method method) {
                collect(method.getGenericReturnType(), classes);
            }
            return classes;
        }

        private static void collect(Type type, Set<Class<?>> classes) {
            switch (type) {
                case Class<?> raw -> {
                    if (raw.isArray()) {
                        collect(raw.getComponentType(), classes);
                    } else {
                        classes.add(raw);
                    }
                }
                case ParameterizedType parameterized -> {
                    collect(parameterized.getRawType(), classes);
                    for (Type argument : parameterized.getActualTypeArguments()) {
                        collect(argument, classes);
                    }
                }
                case WildcardType wildcard -> {
                    for (Type bound : wildcard.getUpperBounds()) {
                        collect(bound, classes);
                    }
                    for (Type bound : wildcard.getLowerBounds()) {
                        collect(bound, classes);
                    }
                }
                case GenericArrayType array -> collect(array.getGenericComponentType(), classes);
                case TypeVariable<?> variable -> {
                    for (Type bound : variable.getBounds()) {
                        collect(bound, classes);
                    }
                }
                default -> {
                }
            }
        }
    }

    private static boolean inOptionalModule(String className) {
        return className.startsWith("dev.isaacwell.kasl.member.") || className.startsWith("dev.isaacwell.kasl.board.");
    }
}
