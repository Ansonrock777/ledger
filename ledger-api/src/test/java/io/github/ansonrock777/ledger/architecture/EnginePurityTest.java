package io.github.ansonrock777.ledger.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import io.github.ansonrock777.ledger.architecture.fixture.reconciliation.engine.ImpureEngineClass;
import io.github.ansonrock777.ledger.architecture.fixture.reconciliation.engine.JacksonEngineClass;
import io.github.ansonrock777.ledger.architecture.fixture.reconciliation.engine.JdbcEngineClass;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The reconciliation engine is pure Java (BUILD-PROMPT 5.1): no Spring, JDBC, database driver or
 * Jackson, so it can be unit- and property-tested fast and never depends on how data is stored or sent.
 */
class EnginePurityTest {

    static final ArchRule ENGINE_IS_PURE_JAVA = noClasses()
            .that()
            .resideInAPackage("..reconciliation.engine..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "org.springframework..",
                    "java.sql..",
                    "javax.sql..",
                    "org.postgresql..",
                    "tools.jackson..",
                    "com.fasterxml.jackson..")
            .because("the matching engine must stay pure Java (no Spring, JDBC or Jackson)")
            // The engine package arrives in M5.2; until then the rule has nothing to check (D-023).
            .allowEmptyShould(true);

    @Test
    void engineHasNoFrameworkDependencies() {
        JavaClasses production = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("io.github.ansonrock777.ledger");
        ENGINE_IS_PURE_JAVA.check(production);
    }

    static Stream<Arguments> impureEngineClasses() {
        return Stream.of(
                Arguments.of(ImpureEngineClass.class, "org.springframework"),
                Arguments.of(JdbcEngineClass.class, "java.sql"),
                Arguments.of(JacksonEngineClass.class, "tools.jackson"));
    }

    @ParameterizedTest
    @MethodSource("impureEngineClasses")
    void ruleCatchesAnEngineClassWithAForbiddenDependency(Class<?> impure, String forbiddenPackage) {
        JavaClasses classes = new ClassFileImporter().importClasses(impure);
        assertThatThrownBy(() -> ENGINE_IS_PURE_JAVA.check(classes))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining(impure.getSimpleName())
                .hasMessageContaining(forbiddenPackage);
    }
}
