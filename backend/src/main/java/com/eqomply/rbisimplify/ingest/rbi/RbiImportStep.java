package com.eqomply.rbisimplify.ingest.rbi;

import java.util.Map;

/**
 * Extra work that the nightly RBI import run does after its document pass, in the same run and under the same
 * switch (app.rbi-import.enabled). Each step decides for itself how often it really reads RBI, and keeps its own
 * last result for the import status.
 */
public interface RbiImportStep {
    /** The key of this step in the run's result and in GET /api/admin/import/rbi. */
    String key();

    /** Does the step's work and says what happened. Must not throw. */
    Map<String, Object> run();

    /** What the admin status shows for this step. */
    Map<String, Object> status();
}
