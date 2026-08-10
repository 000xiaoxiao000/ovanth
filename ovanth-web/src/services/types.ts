/** 所有 service 函数的第一参数：请求上下文 */
export type RequestCtx = {
  apiBase: string;
  token: string;
  tenantId: string;
};
