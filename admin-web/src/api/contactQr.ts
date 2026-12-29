/** 联系作者微信二维码：后端尚无接口，默认 mock（mock 下图片以 data URL 保存在浏览器 localStorage）。 */
import { request } from './http'
import { ADMIN_MOCK_ENABLED } from './mockFlag'
import { contactQrMock } from './mock/contactQrMock'

export const CONTACT_QR_ENDPOINTS = {
  contactQr: '/admin/site-config/contact-qr',
} as const

export interface ContactQr {
  /** 二维码图片地址；未上传时为 null */
  url: string | null
  updatedAt: string | null
}

export const QR_ALLOWED_TYPES = ['image/png', 'image/jpeg', 'image/webp']
export const QR_MAX_BYTES = 2 * 1024 * 1024

export const contactQrApi = {
  get: (): Promise<ContactQr> =>
    ADMIN_MOCK_ENABLED ? contactQrMock.get() : request<ContactQr>({ method: 'GET', url: CONTACT_QR_ENDPOINTS.contactQr }),
  upload: (file: File): Promise<ContactQr> => {
    if (ADMIN_MOCK_ENABLED) return contactQrMock.upload(file)
    const form = new FormData()
    form.append('file', file)
    return request<ContactQr>({ method: 'POST', url: CONTACT_QR_ENDPOINTS.contactQr, data: form, headers: { 'Content-Type': 'multipart/form-data' } })
  },
  remove: (): Promise<ContactQr> =>
    ADMIN_MOCK_ENABLED ? contactQrMock.remove() : request<ContactQr>({ method: 'DELETE', url: CONTACT_QR_ENDPOINTS.contactQr }),
}
