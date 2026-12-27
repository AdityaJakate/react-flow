import { useCallback, useState } from 'react';
import { api } from '../../api/client';
import { useAnnounce } from '../../components/ui';
import { exportErrorText, saveFile } from './export';

export type DownloadRequest = {
  /** Which file this is, so a page with several can say which one is being prepared. */
  key: string;
  path: string;
  /** The name to save under, given the one the server sent (if any). */
  filename: (fromServer?: string) => string;
  /** Said in the live region once the file is saved, such as "Calendar downloaded". */
  done: string;
};

/**
 * Fetches a file and saves it, one at a time: `busy` names the file being prepared, `error` says why the last one
 * failed (a 429 in its own words). Resolves true once the file is saved.
 */
export function useFileDownload() {
  const announce = useAnnounce();
  const [busy, setBusy] = useState<string>();
  const [error, setError] = useState<string>();
  const start = useCallback(async ({ key, path, filename, done }: DownloadRequest): Promise<boolean> => {
    setBusy(key);
    setError(undefined);
    try {
      const file = await api.download(path);
      saveFile(file.blob, filename(file.filename));
      announce(done);
      return true;
    } catch (e) {
      setError(exportErrorText(e));
      return false;
    } finally {
      setBusy(undefined);
    }
  }, [announce]);
  return { busy, error, start };
}
