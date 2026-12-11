package io.github.ansonrock777.ledger.architecture.fixture.reconciliation.engine;

import java.sql.Connection;

/** Deliberately breaks the engine-purity rule with plain JDBC; only EnginePurityTest uses it. */
public class JdbcEngineClass {

    Connection connection;
}
