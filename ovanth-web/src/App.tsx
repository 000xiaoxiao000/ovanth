import { RouterProvider } from 'react-router-dom';
import { ConsoleProvider } from '@/context/ConsoleContext';
import { ListViewProvider } from '@/context/ListViewContext';
import { PageRefreshProvider } from '@/context/PageRefreshContext';
import { ToastProvider } from '@/context/ToastContext';
import { router } from '@/router';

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
            <RouterProvider router={router} />
          </PageRefreshProvider>
        </ListViewProvider>
      </ToastProvider>
    </ConsoleProvider>
  );
}

export default App;
