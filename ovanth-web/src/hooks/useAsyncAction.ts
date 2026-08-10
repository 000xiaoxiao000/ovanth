import { useCallback, useRef, useState } from 'react';
import { useToast } from '@/context/ToastContext';
import { friendlyError } from '@/lib/format';

export type AsyncRunner = <T>(
  action: () => Promise<T>,
  options?: { onError?: (error: unknown) => void },
) => Promise<T | undefined>;

export type UseAsyncActionResult = {
  loading: boolean;
  run: AsyncRunner;
};

/**
 * 统一包裹异步动作：维护 loading，并在异常时 notify(friendlyError(err), 'err')。
 * 消灭原实现中 30 余处重复的 try/catch。
 */
export function useAsyncAction(): UseAsyncActionResult {
  const { notify } = useToast();
  const [loading, setLoading] = useState<boolean>(false);
  const pendingRef = useRef<number>(0);

  const run = useCallback<AsyncRunner>(
    async (action, options) => {
      pendingRef.current += 1;
      setLoading(true);
      try {
        return await action();
      } catch (error) {
        if (options?.onError) {
          options.onError(error);
        }
        notify(friendlyError(error), 'err');
        return undefined;
      } finally {
        pendingRef.current -= 1;
        if (pendingRef.current <= 0) {
          pendingRef.current = 0;
          setLoading(false);
        }
      }
    },
    [notify],
  );

  return { loading, run };
}
