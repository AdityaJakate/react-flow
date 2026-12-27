import { queryOptions, useQuery } from '@tanstack/react-query';
import { adminApi } from '../../api/admin';
import { dependencyKeys } from './dependencies';

/** One query for the Dependencies card and the delete confirm, so pressing Delete doesn't load it twice. */
export const dependenciesQuery = (code: string) => queryOptions({ queryKey: dependencyKeys.of(code), queryFn: () => adminApi.dependencies(code) });

export const useDependencies = (code: string, enabled = true) => useQuery({ ...dependenciesQuery(code), enabled });
