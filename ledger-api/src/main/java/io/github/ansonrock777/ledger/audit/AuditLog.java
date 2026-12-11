package io.github.ansonrock777.ledger.audit;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * The audit trail (BUILD-PROMPT 5.3, M4.2): who did what to which row. Rows are written in the
 * caller's transaction (MANDATORY: there must be one), so the audit row commits or rolls back
 * together with the action it describes. The table is append-only.
 */
@Repository
public class AuditLog {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    AuditLog(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** {@code detail} is any record or map; it is stored as JSON (a parameter, never spliced into SQL). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(long actorUserId, String action, String entity, long entityId, Object detail) {
        jdbc.sql("""
                        INSERT INTO audit_log (actor_user_id, action, entity, entity_id, detail)
                        VALUES (:actor, :action, :entity, :id, CAST(:detail AS jsonb))
                        """)
                .param("actor", actorUserId)
                .param("action", action)
                .param("entity", entity)
                .param("id", entityId)
                .param("detail", json.writeValueAsString(detail))
                .update();
    }
}
