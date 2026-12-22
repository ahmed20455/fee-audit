package com.feeaudit.report;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import com.feeaudit.common.SqlResources;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Streams the anomalies table as CSV, neutralising spreadsheet formula injection. */
@Service
public class AnomalyCsvExporter {

    private static final String HEADER = "txn_id,seller_id,type,expected_fee,charged_fee,detected_at";
    private static final String NEWLINE = "\r\n";
    private static final String FORMULA_TRIGGERS = "=+-@\t\r";

    private final JdbcClient jdbc;
    private final SqlResources sql;

    public AnomalyCsvExporter(JdbcClient jdbc, SqlResources sql) {
        this.jdbc = jdbc;
        this.sql = sql;
    }

    public void write(OutputStream out) throws IOException {
        var writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
        writer.write(HEADER + NEWLINE);
        try {
            jdbc.sql(sql.load("anomalies_export")).query(rs -> {
                try {
                    writer.write(String.join(",",
                            text(rs.getString("txn_id")),
                            text(rs.getString("seller_id")),
                            text(rs.getString("type")),
                            number(rs.getBigDecimal("expected_fee")),
                            number(rs.getBigDecimal("charged_fee")),
                            text(rs.getString("detected_at"))) + NEWLINE);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
        writer.flush();
    }

    /**
     * Text cells starting with = + - @ are prefixed with an apostrophe so Excel and Sheets treat them as
     * text, not formulas. Seller IDs come from uploaded files, so they cannot be trusted.
     */
    static String text(String value) {
        if (value == null) {
            return "";
        }
        String cell = value;
        if (!cell.isEmpty() && FORMULA_TRIGGERS.indexOf(cell.charAt(0)) >= 0) {
            cell = "'" + cell;
        }
        if (cell.contains(",") || cell.contains("\"") || cell.contains("\n") || cell.contains("\r")) {
            cell = "\"" + cell.replace("\"", "\"\"") + "\"";
        }
        return cell;
    }

    private static String number(BigDecimal value) {
        return value == null ? "" : value.toPlainString();
    }
}