import { RouterProvider } from 'react-router-dom';
import { ConsoleProvider, useConsole } from '@/context/ConsoleContext';
import { ListViewProvider } from '@/context/ListViewContext';
import { PageRefreshProvider } from '@/context/PageRefreshContext';
import { PlatformDataProvider } from '@/context/PlatformDataContext';
import { ToastProvider } from '@/context/ToastContext';
import { router } from '@/router';

/**
 * 桥接层：PlatformDataProvider 需要 ConsoleContext 的 ctx，
 * 因此必须在 ConsoleProvider 内部挂载。
 */
function PlatformDataBridge() {
  const { ctx } = useConsole();
  return (
    <PlatformDataProvider ctx={ctx}>
      <RouterProvider router={router} />
    </PlatformDataProvider>
  );
}

/**
 * 应用根组件：只负责挂载全局 Provider 与路由。
 * 具体页面逻辑全部下沉到 src/pages/*。
 */
function App() {
  return (
    <ConsoleProvider>
      <ToastProvider>
        <ListViewProvider>
          <PageRefreshProvider>
            <PlatformDataBridge />
          </PageRefreshProvider>
        </ListViewProvider>
      </ToastProvider>
    </ConsoleProvider>
  );
}

export default App;
