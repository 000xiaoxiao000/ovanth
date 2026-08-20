import { createBrowserRouter, Navigate } from 'react-router-dom';
import { AppLayout } from '@/layout/AppLayout';
import { ApplicationsPage } from '@/pages/ApplicationsPage';
import { ConfigPage } from '@/pages/ConfigPage';
import { FilesPage } from '@/pages/FilesPage';
import { NotFoundPage } from '@/pages/NotFoundPage';
import { OverviewPage } from '@/pages/OverviewPage';
import { ProvidersPage } from '@/pages/ProvidersPage';
import { SessionPage } from '@/pages/SessionPage';
import { SkillsPage } from '@/pages/SkillsPage';
import { TasksPage } from '@/pages/TasksPage';

/**
 * 控制台路由表。原实现的 6 个 tab 全部升级为独立路由，
 * 并保留 ?taskId= / ?skillKey= / ?fileId= / ?sessionId= 深链参数。
 */
export const router = createBrowserRouter([
  {
    path: '/',
    element: <AppLayout />,
    children: [
      { index: true, element: <Navigate to="/tasks" replace /> },
      { path: 'overview', element: <OverviewPage /> },
      { path: 'tasks', element: <TasksPage /> },
      { path: 'session', element: <SessionPage /> },
      { path: 'skills', element: <SkillsPage /> },
      { path: 'files', element: <FilesPage /> },
      { path: 'providers', element: <ProvidersPage /> },
      { path: 'applications', element: <ApplicationsPage /> },
      { path: 'config', element: <ConfigPage /> },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
]);
