package com.feeaudit.ingest;

import java.util.List;

public record IngestResult(
        long rowsRead,
        long inserted,
        long alreadyPresent,
        long rejected,
        List<String> sampleErrors) {
}