-- The site-wide change feed (/api/changes): the newest changes first, after a given instant. Its rows leave out the
-- one-off back-fill V38 wrote (actor 'migration') and reviews, which change nothing in the register; the predicate
-- must stay the same as ChangeFeed's for the planner to use this index.
create index obligation_change_feed_idx on obligation_change (changed_at desc, id desc)
  where actor <> 'migration' and kind <> 'reviewed';
