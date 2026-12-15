import { useQuery } from '@tanstack/react-query';
import { api } from '../../api/client';
import { useProfile } from './profile';

export function useView() {
  const { profile } = useProfile();
  return useQuery({ queryKey: ['view', profile], queryFn: () => api.view(profile) });
}
