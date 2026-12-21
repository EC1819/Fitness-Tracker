package com.manny.fitness.importer;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

// Spring Boot calls every ApplicationRunner once the context has started. This one runs the import with what the
// preflight checked, prints the report, and fails the run when the import didn't succeed, so the process ends with
// exit code 1. It only exists in the "import" profile, so the normal app never runs it.
@Component
@Profile(HistoryImportApplication.PROFILE)
public class HistoryImportRunner implements ApplicationRunner {

    private final ImportPreflight preflight;
    private final HistoryImporter importer;

    public HistoryImportRunner(ImportPreflight preflight, HistoryImporter importer) {
        this.preflight = preflight;
        this.importer = importer;
    }

    @Override
    public void run(ApplicationArguments args) {
        ImportReport report = importer.run(preflight.result());
        System.out.print(report.format());
        System.out.flush();
        if (!report.succeeded()) {
            throw new IllegalStateException("The history import failed and was rolled back. See the report above.");
        }
    }
}
