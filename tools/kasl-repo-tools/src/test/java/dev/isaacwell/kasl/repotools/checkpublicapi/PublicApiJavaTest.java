package dev.isaacwell.kasl.repotools.checkpublicapi;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 견본 소스를 컴파일해 목록의 줄이 정한 모양인지 본다. */
class PublicApiJavaTest {

    @TempDir
    private Path dir;

    @Nested
    @DisplayName("대상 타입 테스트")
    class TypesTest {

        @Test
        @DisplayName("internal·autoconfigure 패키지, @ModuleApi 타입과 그 안의 타입, public이 아닌 타입은 빠진다")
        void lines_hiddenTypes_areLeftOut() throws IOException {
            // When
            List<String> lines = CompiledSources.lines(dir,
                    "package p.a; public interface Open { interface Nested {} }",
                    "package p.a.internal; public interface Inside {}",
                    "package p.a.internal.deep; public interface Deeper {}",
                    "package p.autoconfigure; public interface Auto {}",
                    "package p.a; @dev.isaacwell.kasl.core.ModuleApi public interface Marked { interface Child {} }",
                    "package p.a; interface Hidden {}",
                    "package p.a; public class Holder { private Holder() {} static class Quiet {} public static final class Seen { private Seen() {} } }");

            // Then
            assertThat(lines).containsExactly("m p.a.Holder class", "m p.a.Holder.Seen class final",
                    "m p.a.Open interface", "m p.a.Open.Nested interface");
        }

        @Test
        @DisplayName("타입의 줄에 종류, 제한, 타입 매개변수, 상위 타입, @Deprecated를 적고, 쓸 수 없는 상위 타입은 그 위의 타입으로 바꿔 적는다")
        void lines_typeDeclaration_isWritten() throws IOException {
            // When
            List<String> lines = CompiledSources.lines(dir,
                    "package p.a; public abstract class Base<T extends Number & Runnable, U> implements p.a.internal.Middle, Comparable<Base<T, U>> { Base() {} }",
                    "package p.a.internal; public interface Middle extends java.io.Closeable {}",
                    "package p.a; @Deprecated public sealed interface Shape permits Shape.Dot { final class Dot implements Shape { Dot() {} } }",
                    "package p.a; public @interface Mark {}");

            // Then
            assertThat(lines).contains(
                    "m p.a.Base class abstract <T extends java.lang.Number & java.lang.Runnable,U> extends:java.io.Closeable extends:java.lang.Comparable<p.a.Base<T,U>>",
                    "m p.a.Shape interface sealed @Deprecated", "m p.a.Shape.Dot class final extends:p.a.Shape",
                    "m p.a.Mark annotation");
        }
    }

    @Nested
    @DisplayName("멤버 테스트")
    class MembersTest {

        @Test
        @DisplayName("@ModuleApi가 붙은 메서드는 적지 않는다")
        void lines_markedMethod_isLeftOut() throws IOException {
            // When
            List<String> lines = CompiledSources.lines(dir,
                    "package p.a; public final class Kind { private Kind() {} public void open() {} @dev.isaacwell.kasl.core.ModuleApi public void forModules() {} }");

            // Then
            assertThat(lines).containsExactly("m p.a.Kind class final", "m p.a.Kind#open():void");
        }

        @Test
        @DisplayName("public·protected 멤버만 적고 제네릭, 가변 인자, 속성을 남긴다. 값과 Object의 메서드는 적지 않는다")
        void lines_classMembers_areWritten() throws IOException {
            // When
            List<String> lines = CompiledSources.lines(dir,
                    """
                            package p.a;
                            import java.util.*;
                            public class Tool {
                                public static final String NAME = "값";
                                protected int count;
                                int quiet;
                                protected Tool(List<? extends Number> numbers) {}
                                public <T extends Comparable<T>> Map<String, T[]> pick(T first, String... rest) { return Map.of(); }
                                protected final void close() {}
                                @Deprecated public static void old() {}
                                void hidden() {}
                                private void own() {}
                                @Override public String toString() { return ""; }
                                @Override public boolean equals(Object other) { return this == other; }
                                @Override public int hashCode() { return 1; }
                            }
                            """);

            // Then
            assertThat(lines).containsExactly("m p.a.Tool class",
                    "m p.a.Tool#<init>(java.util.List<? extends java.lang.Number>) protected",
                    "m p.a.Tool#NAME:java.lang.String static final",
                    "m p.a.Tool#close():void protected final",
                    "m p.a.Tool#count:int protected",
                    "m p.a.Tool#old():void static @Deprecated",
                    "m p.a.Tool#pick(T,java.lang.String...):java.util.Map<java.lang.String,T[]> <T extends java.lang.Comparable<T>>");
        }

        @Test
        @DisplayName("인터페이스의 abstract·default·static, 애너테이션 요소의 기본값, enum 상수, record 구성 요소를 적는다")
        void lines_otherKinds_areWritten() throws IOException {
            // When
            List<String> lines = CompiledSources.lines(dir,
                    "package p.a; public interface Port { void open(); default void close() {} static Port of() { return null; } private void own() {} }",
                    "package p.a; public @interface Mark { String name(); int size() default 1; }",
                    "package p.a; public enum Level { LOW { @Override int n() { return 1; } }, HIGH; int n() { return 2; } }",
                    "package p.a; public record Point(int x, java.util.List<String> names) {}");

            // Then
            assertThat(lines).containsExactlyInAnyOrder("m p.a.Port interface", "m p.a.Port#open():void abstract",
                    "m p.a.Port#close():void default", "m p.a.Port#of():p.a.Port static", "m p.a.Mark annotation",
                    "m p.a.Mark#name():java.lang.String abstract", "m p.a.Mark#size():int default",
                    "m p.a.Level enum", "m p.a.Level#LOW constant", "m p.a.Level#HIGH constant",
                    "m p.a.Point record", "m p.a.Point#<init>(int,java.util.List<java.lang.String>)",
                    "m p.a.Point#x:int component", "m p.a.Point#x():int",
                    "m p.a.Point#names:java.util.List<java.lang.String> component",
                    "m p.a.Point#names():java.util.List<java.lang.String>");
        }

        @Test
        @DisplayName("인자에 쓸 수 없는 KASL 타입이 있는 생성자는 빼고, 메서드는 그대로 적는다")
        void lines_constructorWithHiddenArgument_isLeftOut() throws IOException {
            // When
            List<String> lines = CompiledSources.lines(dir,
                    "package p.a.internal; public class Store {}",
                    "package p.a; @dev.isaacwell.kasl.core.ModuleApi public interface Port {}",
                    "package p.a; public class Service { public Service(java.util.List<p.a.internal.Store> stores) {} public Service(Port port) {} public Service(String name) {} public void use(Port port) {} }");

            // Then
            assertThat(lines).containsExactly("m p.a.Service class", "m p.a.Service#<init>(java.lang.String)",
                    "m p.a.Service#use(p.a.Port):void");
        }

        @Test
        @DisplayName("쓸 수 없는 KASL 타입을 돌려주거나 담은 줄만 드러난 것으로 찾는다. 빠지는 생성자와 표시한 메서드는 세지 않는다")
        void exposures_hiddenTypeInMembers_areFound() throws IOException {
            // When
            List<String> exposures = CompiledSources.exposures(dir,
                    "package p.a; @dev.isaacwell.kasl.core.ModuleApi public final class Views { private Views() {} public record Fact(String name) {} }",
                    "package p.a; public final class Open { public Open(Views.Fact fact) {} public java.util.List<Views.Fact> facts() { return null; } public String name() { return null; } @dev.isaacwell.kasl.core.ModuleApi public Views.Fact first() { return null; } }");

            // Then
            assertThat(exposures).containsExactly("m p.a.Open#facts():java.util.List<p.a.Views.Fact>");
        }

        @Test
        @DisplayName("쓸 수 없는 상위 타입에서 물려받은 public 멤버는 하위 타입의 멤버로 적는다")
        void lines_membersOfHiddenParent_belongToChild() throws IOException {
            // When
            List<String> lines = CompiledSources.lines(dir,
                    "package p.a; abstract class Parent { public void run() {} public int same() { return 1; } static void quiet() {} }",
                    "package p.a; public class Child extends Parent { @Override public int same() { return 2; } }");

            // Then
            assertThat(lines).containsExactly("m p.a.Child class", "m p.a.Child#<init>()", "m p.a.Child#run():void",
                    "m p.a.Child#same():int");
        }
    }
}
