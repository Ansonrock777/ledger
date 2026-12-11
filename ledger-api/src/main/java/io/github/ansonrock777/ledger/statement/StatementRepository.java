package io.github.ansonrock777.ledger.statement;

import io.github.ansonrock777.ledger.statement.StatementCsv.Row;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class StatementRepository {

    record Statement(long id, String filename, String sha256, long uploadedBy, Instant uploadedAt, long lineCount) {}

    record Line(
            long id, String bankLineId, LocalDate valueDate, long amountPaise, String reference, String description) {}

    private final JdbcClient jdbc;

    StatementRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    boolean shaExists(String sha256) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM statements WHERE file_sha256 = :s)")
                .param("s", sha256)
                .query(Boolean.class)
                .single();
    }

    /** Bank line ids from this list that are already stored (from an earlier statement). */
    List<String> existingBankLineIds(List<String> ids) {
        return jdbc.sql("SELECT bank_line_id FROM statement_lines WHERE bank_line_id = ANY(:ids) ORDER BY bank_line_id")
                .param("ids", ids.toArray(String[]::new))
                .query(String.class)
                .list();
    }

    long insertStatement(String filename, String sha256, long uploadedBy) {
        return jdbc.sql("""
                        INSERT INTO statements (filename, file_sha256, uploaded_by)
                        VALUES (:f, :s, :by) RETURNING id
                        """)
                .param("f", filename)
                .param("s", sha256)
                .param("by", uploadedBy)
                .query(Long.class)
                .single();
    }

    void insertLine(long statementId, Row row) {
        jdbc.sql("""
                        INSERT INTO statement_lines (statement_id, bank_line_id, value_date, amount, reference, description)
                        VALUES (:s, :b, :d, :a, :r, :desc)
                        """)
                .param("s", statementId)
                .param("b", row.bankLineId())
                .param("d", row.valueDate())
                .param("a", row.amount())
                .param("r", row.reference())
                .param("desc", row.description())
                .update();
    }

    Optional<Statement> find(long id) {
        return jdbc.sql("""
                        SELECT s.id, s.filename, s.file_sha256, s.uploaded_by, s.uploaded_at,
                               (SELECT count(*) FROM statement_lines l WHERE l.statement_id = s.id) AS line_count
                        FROM statements s WHERE s.id = :id
                        """)
                .param("id", id)
                .query((rs, n) -> new Statement(
                        rs.getLong("id"),
                        rs.getString("filename"),
                        rs.getString("file_sha256"),
                        rs.getLong("uploaded_by"),
                        rs.getObject("uploaded_at", OffsetDateTime.class).toInstant(),
                        rs.getLong("line_count")))
                .optional();
    }

    List<Line> lines(long statementId) {
        return jdbc.sql("""
                        SELECT id, bank_line_id, value_date, amount, reference, description
                        FROM statement_lines WHERE statement_id = :s ORDER BY id
                        """)
                .param("s", statementId)
                .query((rs, n) -> new Line(
                        rs.getLong("id"),
                        rs.getString("bank_line_id"),
                        rs.getObject("value_date", LocalDate.class),
                        rs.getLong("amount"),
                        rs.getString("reference"),
                        rs.getString("description")))
                .list();
    }
}
