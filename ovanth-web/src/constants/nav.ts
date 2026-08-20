export type NavIconKey =
  | 'layoutGrid'
  | 'listChecks'
  | 'messageSquare'
  | 'sparkles'
  | 'folder'
  | 'cpu'
  | 'settings'
  | 'layers';

export type NavItem = {
  key: string;
  label: string;
  path: string;
  desc: string;
  icon: NavIconKey;
};

export type NavGroup = {
  key: string;
  title: string;
  items: NavItem[];
};

export const NAV_GROUPS: NavGroup[] = [
  {
    key: 'workspace',
    title: '工作台',
    items: [
      {
        key: 'overview',
        label: '总览',
        path: '/overview',
        desc: '平台运行概况与关键指标',
        icon: 'layoutGrid',
      },
      {
        key: 'tasks',
        label: '任务记录',
        path: '/tasks',
        desc: '查看任务执行结果并进行人工确认',
        icon: 'listChecks',
      },
      {
        key: 'session',
        label: '会话历史',
        path: '/session',
        desc: '按会话编号追溯完整任务链路',
        icon: 'messageSquare',
      },
    ],
  },
  {
    key: 'assets',
    title: '能力资产',
    items: [
      {
        key: 'skills',
        label: '能力中心',
        path: '/skills',
        desc: '管理业务能力、版本发布与业务接入',
        icon: 'sparkles',
      },
      {
        key: 'files',
        label: '文件中心',
        path: '/files',
        desc: '上传文件并从文件导入业务能力',
        icon: 'folder',
      },
    ],
  },
  {
    key: 'platform',
    title: '平台设置',
    items: [
      {
        key: 'providers',
        label: '模型设置',
        path: '/providers',
        desc: '配置模型服务地址、密钥与生成参数',
        icon: 'cpu',
      },
      {
        key: 'config',
        label: '平台信息',
        path: '/config',
        desc: '查看当前生效配置与外部系统状态',
        icon: 'settings',
      },
      {
        key: 'applications',
        label: '业务线接入',
        path: '/applications',
        desc: '查看接入平台业务线及其模型使用情况',
        icon: 'layers',
      },
    ],
  },
];

export const NAV_ITEMS: NavItem[] = NAV_GROUPS.flatMap((group) => group.items);

export function findNavItemByPath(pathname: string): NavItem | undefined {
  return NAV_ITEMS.find((item) => item.path === pathname);
}
