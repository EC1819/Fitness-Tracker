package com.manny.fitness.importer;

import com.manny.fitness.model.Workout;
import com.manny.fitness.repository.WorkoutRepository;
import com.manny.fitness.service.WorkoutService;
import jakarta.validation.Validator;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jpa.autoconfigure.EntityManagerFactoryDependsOnPostProcessor;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

// The one-time history import, as its own small program: no web server, no login, no Claude tools, and no Flyway (it
// never changes the schema). It starts, imports (or dry-runs) the file once, prints the report and exits.
// See "How to run the import" in docs/design-v2.md.
//
// It is not a @SpringBootApplication. That would scan every package and start the whole app, which needs the login and
// OAuth secrets. Instead it names what it needs:
// - @EnableAutoConfiguration: Spring Boot's ready-made beans (DataSource, Hibernate, transactions, the Validator).
// - @EntityScan and @EnableJpaRepositories: this class is in importer/, and Spring Boot would only look for entities and
//   repositories there. These point it at the real model/ and repository/ packages.
// - @Import: WorkoutService and the import's own beans, without scanning for anything else.
// - @Profile("import"): the normal app scans this package too (BackendApplication scans everything under
//   com.manny.fitness). The profile keeps this class, and so everything it brings in, out of the normal app and tests.
@Configuration(proxyBeanMethods = false)
@EnableAutoConfiguration
@Profile(HistoryImportApplication.PROFILE)
@EntityScan(basePackageClasses = Workout.class)
@EnableJpaRepositories(basePackageClasses = WorkoutRepository.class)
@EnableConfigurationProperties(ImportSettings.class)
@Import({WorkoutService.class, ImportPreflight.class, HistoryImporter.class, HistoryImportRunner.class})
public class HistoryImportApplication {

    public static final String PROFILE = "import";

    @Bean
    ImportFileChecker importFileChecker(Validator validator) {
        return new ImportFileChecker(validator);
    }

    // Hibernate connects to the database as soon as it starts (to read its metadata and validate the tables). This makes
    // it wait for ImportPreflight, so the target and the file are checked before anything connects. static: a bean
    // that changes other beans' definitions must exist before them.
    @Bean
    static EntityManagerFactoryDependsOnPostProcessor entityManagerFactoryWaitsForPreflight() {
        return new EntityManagerFactoryDependsOnPostProcessor(ImportPreflight.class);
    }

    // Always the "import" profile (which reads application-import.yaml) and never a web server, however it is started.
    public static SpringApplication application() {
        SpringApplication application = new SpringApplication(HistoryImportApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.setAdditionalProfiles(PROFILE);
        return application;
    }

    // Exit code 0 when the import (or dry run) succeeded, 1 when anything failed or was refused.
    public static void main(String[] args) {
        int exitCode;
        try {
            ConfigurableApplicationContext context = application().run(args);
            exitCode = SpringApplication.exit(context);
        } catch (RuntimeException ex) {
            exitCode = 1;
        }
        System.exit(exitCode);
    }
}
