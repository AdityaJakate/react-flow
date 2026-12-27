-- The AI due and duty type pass (admin Jobs page, "Fill in due dates and duty types with AI"): when the AI was last
-- asked about this obligation. Set whether or not its answer was kept, so a run never pays twice for the same duty;
-- rows still waiting for RBI's text stay null and are asked once their text is stored.
alter table obligation add column due_ai_checked_at timestamptz;
