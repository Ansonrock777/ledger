package io.github.ansonrock777.ledger.architecture.fixture.reconciliation.engine;

import org.springframework.jdbc.core.simple.JdbcClient;

/** Deliberately breaks the engine-purity rule; only EnginePurityTest uses it, to prove the rule fires. */
public class ImpureEngineClass {

    JdbcClient jdbc;
}
