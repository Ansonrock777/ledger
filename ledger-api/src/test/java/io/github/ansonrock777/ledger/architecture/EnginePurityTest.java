package io.github.ansonrock777.ledger.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import io.github.ansonrock777.ledger.architecture.fixture.reconciliation.engine.ImpureEngineClass;
import org.junit.jupiter.api.Test;

/**
 * The reconciliation engine is pure Java (BUILD-PROMPT 5.1): no Spring, JDBC or Jackson, so it can
 * be unit- and property-tested fast and never depends on how data is stored or sent.
 */
class EnginePurityTest {

    static final ArchRule ENGINE_IS_PURE_JAVA = noClasses()
            .that()
            .resideInAPackage("..reconciliation.engine..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "org.springframework..", "java.sql..", "javax.sql..", "tools.jackson..", "com.fasterxml.jackson..")
            .because("the matching engine must stay pure Java (no Spring, JDBC or Jackson)")
            // The engine package arrives in M5.2; until then the rule has nothing to check.
            .allowEmptyShould(true);

    @Test
    void engineHasNoFrameworkDependencies() {
        JavaClasses production = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("io.github.ansonrock777.ledger");
        ENGINE_IS_PURE_JAVA.check(production);
    }

    @Test
    void ruleCatchesAnEngineClassThatImportsSpring() {
        JavaClasses impure = new ClassFileImporter().importClasses(ImpureEngineClass.class);
        assertThatThrownBy(() -> ENGINE_IS_PURE_JAVA.check(impure))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("ImpureEngineClass")
                .hasMessageContaining("org.springframework");
    }
}
