/**
 * 未就绪接口的集中 mock 开关。
 * - 默认开启：后端尚未提供的接口（次数与邀请、次数流水、注销标记、二维码上传、礼品码、数据报表）走本地 mock。
 * - 关闭：构建时设置 VITE_ADMIN_MOCK=false，这些接口改为请求真实后端（接口契约见 README「待后端提供的接口」）。
 * 已上线的接口（登录、流量看板、用户列表、重置密码、解绑、封禁、站点公告配置、分享）始终走真实后端，不受此开关影响。
 */
export const ADMIN_MOCK_ENABLED: boolean = (import.meta.env.VITE_ADMIN_MOCK ?? 'true') !== 'false'

export const MOCK_LABEL = '接口未就绪（mock）'
