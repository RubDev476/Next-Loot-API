package com.rubdev476.nextloot.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Architectural fitness test verifying Hexagonal Architecture purity:
 * every source file under any {@code domain} package MUST remain pure Java with zero
 * Spring, Jakarta Persistence (JPA), Hibernate, or Servlet imports.
 */
class HexagonalArchitectureTest {

    private static final List<String> FORBIDDEN_DOMAIN_IMPORTS = List.of(
            "import org.springframework.",
            "import jakarta.persistence.",
            "import jakarta.servlet.",
            "import org.hibernate."
    );

    @Test
    void domainPackages_containZeroFrameworkOrPersistenceImports() throws IOException {
        Path mainJavaRoot = Path.of("src", "main", "java", "com", "rubdev476", "nextloot");
        assertThat(mainJavaRoot).exists();

        List<String> violations = new ArrayList<>();
        int checkedFiles = 0;

        try (Stream<Path> paths = Files.walk(mainJavaRoot)) {
            List<Path> domainFiles = paths
                    .filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> p.toString().replace('\\', '/').contains("/domain/"))
                    .toList();

            for (Path file : domainFiles) {
                checkedFiles++;
                List<String> lines = Files.readAllLines(file);
                for (int i = 0; i < lines.size(); i++) {
                    String trimmed = lines.get(i).trim();
                    for (String forbidden : FORBIDDEN_DOMAIN_IMPORTS) {
                        if (trimmed.startsWith(forbidden)) {
                            violations.add(file + ":" + (i + 1) + " -> " + trimmed);
                        }
                    }
                }
            }
        }

        assertThat(checkedFiles).isGreaterThan(15);
        assertThat(violations)
                .as("Domain packages must stay pure Java without Spring/JPA/Hibernate/Servlet dependencies")
                .isEmpty();
    }
}
