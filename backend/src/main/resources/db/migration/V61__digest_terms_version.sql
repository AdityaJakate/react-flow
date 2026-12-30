-- Phase 2, C12: which version of the short terms of use a reader saw when signing up for the weekly email.
alter table digest_subscription add column terms_version varchar(20);
