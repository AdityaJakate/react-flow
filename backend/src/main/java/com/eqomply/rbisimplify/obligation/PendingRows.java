package com.eqomply.rbisimplify.obligation;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToLongFunction;

/**
 * Works through the obligation rows that still need a backfill step, a batch at a time: reads a batch in id order,
 * writes it in one transaction, and carries on after the last id read, so a row the step leaves pending is not read
 * twice in one run. Shared by the start-up backfills.
 */
final class PendingRows {
    static final int BATCH = 1000;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    PendingRows(JdbcTemplate jdbc, TransactionTemplate tx) {
        this.jdbc = jdbc; this.tx = tx;
    }

    /**
     * @param columns   the select list, starting with the row's id
     * @param pending   the condition that marks a row as still to do
     * @param update    the batch update, one {@code Object[]} of arguments per row
     * @param toUpdate  the update's arguments for a row
     * @return how many rows were written
     */
    <T> int process(String columns, String pending, RowMapper<T> mapper, ToLongFunction<T> id,
                    String update, int[] types, Function<T, Object[]> toUpdate) {
        String select = "select " + columns + " from obligation where (" + pending + ") and id > ? order by id limit " + BATCH;
        long after = 0;
        int written = 0;
        while (true) {
            List<T> rows = jdbc.query(select, mapper, after);
            if (rows.isEmpty()) return written;
            List<Object[]> args = new ArrayList<>(rows.size());
            for (T row : rows) args.add(toUpdate.apply(row));
            tx.executeWithoutResult(s -> jdbc.batchUpdate(update, args, types));
            written += rows.size();
            after = id.applyAsLong(rows.get(rows.size() - 1));
        }
    }
}
