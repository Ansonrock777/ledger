package io.github.ansonrock777.ledger.architecture.fixture.reconciliation.engine;

import tools.jackson.databind.ObjectMapper;

/** Deliberately breaks the engine-purity rule with Jackson 3; only EnginePurityTest uses it. */
public class JacksonEngineClass {

    ObjectMapper mapper;
}
