/**
 * 留言反馈接口的 mock 开关（只管 /admin/feedback 这一组接口）。
 * - 默认开启：留言反馈接口尚未就绪，走本地 mock。
 * - 关闭：构建时设置 VITE_FEEDBACK_MOCK=false，改为请求真实后端。
 */
export const FEEDBACK_MOCK_ENABLED: boolean = (import.meta.env.VITE_FEEDBACK_MOCK ?? 'true') !== 'false'
