package com.manny.fitness.importer;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Profile;

// The settings of one import run, from app.import.* (command-line arguments like --app.import.file=...).
// file: the import file. expectedSha256: the fingerprint the file must have. commit: false (the default) is a dry run.
// confirmTarget: host:port/database, which must equal where spring.datasource.url points.
//
// @Profile: the normal app scans this package for settings classes too (@ConfigurationPropertiesScan), and the profile
// keeps it out there. Only HistoryImportApplication, which turns on the "import" profile, has these settings.
@Profile(HistoryImportApplication.PROFILE)
@ConfigurationProperties("app.import")
public record ImportSettings(String file, String expectedSha256, boolean commit, String confirmTarget) {
}
