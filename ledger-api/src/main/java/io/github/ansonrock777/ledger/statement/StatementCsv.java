package io.github.ansonrock777.ledger.statement;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Parses a bank statement CSV (BUILD-PROMPT 9.3) and trusts nothing in it (M5.1): strict UTF-8,
 * the exact header, exactly five fields per row, whole paise only, real dates, bounded lengths,
 * no duplicate bank line ids. Every problem is reported with its line number, so the bank file can
 * be fixed in one go. Pure Java: no Spring, easy to test.
 *
 * <p>Format: {@code bank_line_id,value_date,amount_paise,reference,description}; plus = money in.
 * Fields may be quoted ("...") to hold commas; a quote inside a quoted field is written "".
 */
final class StatementCsv {

    static final String HEADER = "bank_line_id,value_date,amount_paise,reference,description";
    static final int MAX_ROWS = 10_000;
    static final int MAX_ERRORS = 50;
    private static final Pattern WHOLE_PAISE = Pattern.compile("-?[0-9]{1,15}");
    /** NUL, stray CR, tabs...: invisible in a spreadsheet, refused by Postgres (NUL) or confusing later. */
    private static final Pattern CONTROL = Pattern.compile("\\p{Cntrl}");

    private static final Pattern BANK_LINE_ID = Pattern.compile("[A-Za-z0-9._:/-]{1,64}");

    record Row(
            int lineNumber,
            String bankLineId,
            LocalDate valueDate,
            long amount,
            String reference,
            String description) {}

    record Parsed(List<Row> rows, List<String> errors) {

        boolean ok() {
            return errors.isEmpty();
        }
    }

    private StatementCsv() {}

    static Parsed parse(byte[] bytes) {
        List<String> errors = new ArrayList<>();
        String text;
        try {
            text = StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            return new Parsed(List.of(), List.of("The file is not valid UTF-8 text."));
        }
        if (text.startsWith("﻿")) {
            text = text.substring(1); // a byte-order mark some spreadsheet programs add
        }
        List<String> lines = new ArrayList<>(List.of(text.split("\r?\n", -1)));
        if (!lines.isEmpty() && lines.getLast().isEmpty()) {
            lines.removeLast(); // the newline at the end of the last row
        }
        if (lines.isEmpty() || !lines.getFirst().equals(HEADER)) {
            return new Parsed(List.of(), List.of("line 1: the header must be exactly: " + HEADER));
        }
        if (lines.size() - 1 > MAX_ROWS) {
            return new Parsed(List.of(), List.of("The file has more than %d rows.".formatted(MAX_ROWS)));
        }
        if (lines.size() == 1) {
            return new Parsed(List.of(), List.of("The file has no rows after the header."));
        }

        List<Row> rows = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        for (int i = 1; i < lines.size() && errors.size() < MAX_ERRORS; i++) {
            int lineNumber = i + 1;
            List<String> fields = fields(lines.get(i));
            if (fields == null) {
                errors.add("line %d: badly quoted field".formatted(lineNumber));
                continue;
            }
            if (fields.size() != 5) {
                errors.add("line %d: expected 5 fields, found %d".formatted(lineNumber, fields.size()));
                continue;
            }
            int before = errors.size();
            String id = fields.get(0);
            if (!BANK_LINE_ID.matcher(id).matches()) {
                errors.add("line %d: bank_line_id must be 1-64 letters, digits or . _ : / -".formatted(lineNumber));
            } else if (!seenIds.add(id)) {
                errors.add("line %d: bank_line_id %s appears twice in this file".formatted(lineNumber, id));
            }
            LocalDate date = null;
            try {
                date = LocalDate.parse(fields.get(1));
                // Java accepts "+999999999-12-31" and "-5000-01-01"; no bank statement has them.
                if (date.getYear() < 1900 || date.getYear() > 2100) {
                    throw new DateTimeParseException("year out of range", fields.get(1), 0);
                }
            } catch (DateTimeParseException e) {
                errors.add("line %d: value_date must be a date like 2026-12-11".formatted(lineNumber));
            }
            long amount = 0;
            if (!WHOLE_PAISE.matcher(fields.get(2)).matches()) {
                errors.add("line %d: amount_paise must be a whole number of paise like 150000 or -2500"
                        .formatted(lineNumber));
            } else if ((amount = Long.parseLong(fields.get(2))) == 0) {
                errors.add("line %d: amount_paise must not be 0".formatted(lineNumber));
            }
            String reference = fields.get(3);
            if (reference.length() > 140) {
                errors.add("line %d: reference is longer than 140 characters".formatted(lineNumber));
            } else if (CONTROL.matcher(reference).find()) {
                errors.add("line %d: reference contains a control character".formatted(lineNumber));
            }
            String description = fields.get(4);
            if (description.length() > 500) {
                errors.add("line %d: description is longer than 500 characters".formatted(lineNumber));
            } else if (CONTROL.matcher(description).find()) {
                errors.add("line %d: description contains a control character".formatted(lineNumber));
            }
            if (errors.size() == before) {
                rows.add(new Row(lineNumber, id, date, amount, reference, description.isEmpty() ? null : description));
            }
        }
        return errors.isEmpty() ? new Parsed(rows, List.of()) : new Parsed(List.of(), errors);
    }

    /** Splits one row into fields; null if a quote is not closed or text follows a closing quote. */
    static List<String> fields(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        int i = 0;
        while (true) {
            if (i < line.length() && line.charAt(i) == '"') {
                i++; // quoted field
                while (true) {
                    if (i >= line.length()) {
                        return null; // no closing quote
                    }
                    char c = line.charAt(i++);
                    if (c == '"') {
                        if (i < line.length() && line.charAt(i) == '"') {
                            field.append('"'); // "" inside quotes is one quote
                            i++;
                        } else {
                            break;
                        }
                    } else {
                        field.append(c);
                    }
                }
                if (i < line.length() && line.charAt(i) != ',') {
                    return null; // text after the closing quote
                }
            } else {
                while (i < line.length() && line.charAt(i) != ',') {
                    char c = line.charAt(i++);
                    if (c == '"') {
                        return null; // a quote in the middle of an unquoted field
                    }
                    field.append(c);
                }
            }
            out.add(field.toString());
            field.setLength(0);
            if (i >= line.length()) {
                return out;
            }
            i++; // skip the comma
        }
    }
}
