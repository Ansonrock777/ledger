package io.github.ansonrock777.ledger.statement;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ansonrock777.ledger.statement.StatementCsv.Parsed;
import io.github.ansonrock777.ledger.statement.StatementCsv.Row;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** M5.1: the CSV parser trusts nothing and names the line of every problem. */
class StatementCsvTest {

    private static Parsed parse(String text) {
        return StatementCsv.parse(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void goodFileWithQuotesBomAndCrlf() {
        Parsed p = parse("﻿" + StatementCsv.HEADER + "\r\n"
                + "B1,2026-12-01,150000,INV-1023,Salary\r\n"
                + "B2,2026-12-02,-2500,\"REF,WITH,COMMAS\",\"He said \"\"hi\"\"\"\r\n"
                + "B3,2026-12-03,99,,\r\n");
        assertThat(p.errors()).isEmpty();
        assertThat(p.rows())
                .containsExactly(
                        new Row(2, "B1", LocalDate.of(2026, 12, 1), 150_000, "INV-1023", "Salary"),
                        new Row(3, "B2", LocalDate.of(2026, 12, 2), -2_500, "REF,WITH,COMMAS", "He said \"hi\""),
                        new Row(4, "B3", LocalDate.of(2026, 12, 3), 99, "", null));
    }

    @Test
    void everyBadRowIsReportedWithItsLineNumberAndNothingIsKept() {
        Parsed p = parse(StatementCsv.HEADER + "\n"
                + "B1,2026-12-01,150000,OK,\n"
                + "B2,2026-12-01,1500.00,DECIMAL,\n"
                + "B3,01/12/2026,100,BAD DATE,\n"
                + "B4,2026-12-01,0,ZERO,\n"
                + "B1,2026-12-01,100,DUPLICATE ID,\n"
                + "B6,2026-12-01,100\n"
                + "B7,2026-12-01,100,\"unclosed,\n"
                + "bad id!,2026-12-01,100,X,\n"
                + "B9,2026-12-01,+100,PLUS SIGN,\n"
                + "B10,2026-12-01,100," + "R".repeat(141) + ",\n"
                + "B11,2026-12-01,100,NUL\u0000REF,\n"
                + "B12,2026-12-01,100,X,stray CR\r\r\n");
        assertThat(p.rows()).isEmpty();
        assertThat(p.errors())
                .containsExactly(
                        "line 3: amount_paise must be a whole number of paise like 150000 or -2500",
                        "line 4: value_date must be a date like 2026-12-11",
                        "line 5: amount_paise must not be 0",
                        "line 6: bank_line_id B1 appears twice in this file",
                        "line 7: expected 5 fields, found 3",
                        "line 8: badly quoted field",
                        "line 9: bank_line_id must be 1-64 letters, digits or . _ : / -",
                        "line 10: amount_paise must be a whole number of paise like 150000 or -2500",
                        "line 11: reference is longer than 140 characters",
                        "line 12: reference contains a control character",
                        "line 13: description contains a control character");
    }

    @Test
    void wrongHeaderEmptyFileAndNonUtf8AreRefused() {
        assertThat(parse("id,date,amount,ref,desc\nB1,2026-12-01,1,X,\n").errors())
                .containsExactly("line 1: the header must be exactly: " + StatementCsv.HEADER);
        assertThat(parse("").errors()).hasSize(1);
        assertThat(parse(StatementCsv.HEADER + "\n").errors())
                .containsExactly("The file has no rows after the header.");
        byte[] latin1 = (StatementCsv.HEADER + "\nB1,2026-12-01,100,CAFÉ,\n").getBytes(StandardCharsets.ISO_8859_1);
        assertThat(StatementCsv.parse(latin1).errors()).containsExactly("The file is not valid UTF-8 text.");
    }

    @Test
    void tooManyRowsIsRefusedWithoutParsingThem() {
        StringBuilder csv = new StringBuilder(StatementCsv.HEADER).append('\n');
        for (int i = 0; i <= StatementCsv.MAX_ROWS; i++) {
            csv.append("B").append(i).append(",2026-12-01,1,X,\n");
        }
        assertThat(parse(csv.toString()).errors()).containsExactly("The file has more than 10000 rows.");
    }

    @Test
    void errorListIsCapped() {
        StringBuilder csv = new StringBuilder(StatementCsv.HEADER).append('\n');
        for (int i = 0; i < 200; i++) {
            csv.append("B").append(i).append(",nope,1,X,\n");
        }
        assertThat(parse(csv.toString()).errors()).hasSize(StatementCsv.MAX_ERRORS);
    }
}
