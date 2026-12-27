import type { QueryClient } from '@tanstack/react-query';

/** Query keys of the Reports tab and its count on the subnav. */
export const reportKeys = {
  list: ['admin-reports'] as const,
  count: ['reports-count'] as const,
};

/** Every report or review change refreshes the Reports list and the new count. */
export const invalidateReports = (qc: QueryClient) => Promise.all([
  qc.invalidateQueries({ queryKey: reportKeys.list }),
  qc.invalidateQueries({ queryKey: reportKeys.count }),
]);
