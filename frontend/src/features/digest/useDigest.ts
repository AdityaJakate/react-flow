import { useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';

/** Whether the weekly email is set up here (and, once the API sends it, whether the register has passed its checks). */
export function useDigestAvailability() {
  return useQuery({ queryKey: ['digest'], queryFn: api.digest, staleTime: 3600_000, retry: false });
}
