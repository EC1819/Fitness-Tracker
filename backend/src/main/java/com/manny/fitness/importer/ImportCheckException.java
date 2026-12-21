package com.manny.fitness.importer;

import java.util.List;

// A check of the import failed: the target, the file, the database's version or a post-insert check. Each problem is
// one line made by the importer itself, with dates, importKeys, positions and counts only, never notes or log text,
// so the whole list is safe to print.
public class ImportCheckException extends RuntimeException {

    private final List<String> problems;

    public ImportCheckException(List<String> problems) {
        super(String.join("; ", problems));
        this.problems = List.copyOf(problems);
    }

    public ImportCheckException(String problem) {
        this(List.of(problem));
    }

    public List<String> getProblems() {
        return problems;
    }
}
