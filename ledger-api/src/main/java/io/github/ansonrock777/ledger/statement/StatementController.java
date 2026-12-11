package io.github.ansonrock777.ledger.statement;

import io.github.ansonrock777.ledger.common.ApiProblem;
import io.github.ansonrock777.ledger.security.LedgerUser;
import io.github.ansonrock777.ledger.statement.StatementCsv.Parsed;
import io.github.ansonrock777.ledger.statement.StatementCsv.Row;
import io.github.ansonrock777.ledger.statement.StatementRepository.Line;
import io.github.ansonrock777.ledger.statement.StatementRepository.Statement;
import java.io.IOException;
import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Bank statement upload (M5.1). STAFF only (SecurityConfig). Size is capped by
 * spring.servlet.multipart (413 above it); the content is checked by {@link StatementCsv}.
 */
@RestController
class StatementController {

    record StatementView(long id, String filename, String sha256, long lineCount, java.time.Instant uploadedAt) {

        static StatementView of(Statement s) {
            return new StatementView(s.id(), s.filename(), s.sha256(), s.lineCount(), s.uploadedAt());
        }
    }

    record StatementDetail(StatementView statement, List<Line> lines) {}

    static final long MAX_BYTES = 1024 * 1024;

    private final StatementRepository statements;

    StatementController(StatementRepository statements) {
        this.statements = statements;
    }

    @PostMapping("/statements")
    @Transactional
    ResponseEntity<StatementView> upload(
            @AuthenticationPrincipal LedgerUser me, @RequestParam("file") MultipartFile file) throws IOException {
        // spring.servlet.multipart stops bigger uploads before they reach us; checked here too so the
        // limit holds whatever the servlet settings are (and so a test can prove it).
        if (file.getSize() > MAX_BYTES) {
            throw new ApiProblem(
                    HttpStatus.CONTENT_TOO_LARGE, "File too large", "A statement file may be at most 1 MB.");
        }
        byte[] bytes = file.getBytes();
        String sha = sha256Hex(bytes);
        // The same file twice is refused (also by the UNIQUE index, if two uploads race).
        if (statements.shaExists(sha)) {
            throw ApiProblem.conflict("This exact file was already uploaded.");
        }
        Parsed parsed = StatementCsv.parse(bytes);
        if (!parsed.ok()) {
            throw new ApiProblem(
                    HttpStatus.BAD_REQUEST,
                    "Invalid statement",
                    "The file has problems; nothing was saved.",
                    parsed.errors());
        }
        List<String> ids = parsed.rows().stream().map(Row::bankLineId).toList();
        List<String> known = statements.existingBankLineIds(ids);
        if (!known.isEmpty()) {
            throw new ApiProblem(
                    HttpStatus.CONFLICT,
                    "Conflict",
                    "%d bank line(s) were already uploaded in an earlier statement; nothing was saved."
                            .formatted(known.size()),
                    known.stream()
                            .limit(StatementCsv.MAX_ERRORS)
                            .map(id -> "bank_line_id " + id)
                            .toList());
        }
        long id;
        try {
            id = statements.insertStatement(filename(file), sha, me.id());
            for (Row row : parsed.rows()) {
                statements.insertLine(id, row);
            }
        } catch (DuplicateKeyException race) {
            throw ApiProblem.conflict("This file or one of its bank lines was uploaded at the same moment.");
        }
        Statement saved = statements.find(id).orElseThrow();
        return ResponseEntity.created(URI.create("/statements/" + id)).body(StatementView.of(saved));
    }

    @GetMapping("/statements/{id}")
    StatementDetail get(@PathVariable long id) {
        Statement s = statements
                .find(id)
                .orElseThrow(() -> ApiProblem.notFound("Statement %d does not exist.".formatted(id)));
        return new StatementDetail(StatementView.of(s), statements.lines(id));
    }

    /** Only the last path part of the name the browser sent, at most 255 characters. */
    static String filename(MultipartFile file) {
        String original = file.getOriginalFilename();
        if (original == null || original.isBlank()) {
            return "statement.csv";
        }
        String path = original.replace('\\', '/');
        String name = path.substring(path.lastIndexOf('/') + 1)
                .replaceAll("\\p{Cntrl}", "")
                .strip();
        if (name.isEmpty()) {
            return "statement.csv";
        }
        return name.length() > 255 ? name.substring(0, 255) : name;
    }

    static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available in the JDK", e);
        }
    }
}
